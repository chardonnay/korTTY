package de.kortty.ui;

import de.kortty.antivirus.ScanAction;
import de.kortty.antivirus.VirusGuard;
import de.kortty.core.CodeFormatterService;
import de.kortty.core.SFTPSession;
import de.kortty.model.SessionState;
import de.kortty.policy.FileTransferGate;
import de.kortty.policy.PolicyUiSupport;
import de.kortty.ui.sftp.SftpEditGate;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.Collection;
import java.util.Collections;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Tab for editing text files with syntax highlighting.
 * Supports various file formats with appropriate syntax highlighting.
 *
 * <p>Every way of closing the tab asks about unsaved changes (Save / Discard / Cancel): its close
 * button and its own Close button / Cmd+W here, the main window's Close Tab, Close All, opening a
 * project, closing the window and quitting through {@link HostedCloseGuards}.
 */
public class FileEditorTab extends Tab implements HostedCloseGuard {
    
    private static final Logger logger = LoggerFactory.getLogger(FileEditorTab.class);
    
    private final MonacoEditorPane codeArea;
    private final Label statusLabel;
    private final SFTPSession sftpSession;
    private final String remotePath;
    private final boolean isRemoteFile;
    private Path localPath;
    private boolean isModified = false;
    private FileType fileType;
    
    // Search and replace
    private TextField searchField;
    private TextField replaceField;
    private CheckBox regexCheckBox;
    private CheckBox caseSensitiveCheckBox;
    private Label searchResultLabel;
    private int currentSearchIndex = -1;
    private java.util.List<Integer> searchMatches = new java.util.ArrayList<>();
    
    // Font size management
    private static final int MIN_FONT_SIZE = 8;
    private static final int MAX_FONT_SIZE = 48;
    private static final int DEFAULT_FONT_SIZE = 14;
    private int currentFontSize = DEFAULT_FONT_SIZE;
    private Label fontSizeLabel;
    private String editorFontFamily = "Monospaced";
    private String editorForegroundColor = "#000000";
    private String editorBackgroundColor = "#FFFFFF";
    private String editorCursorStyle = "BLOCK"; // BLOCK, LINE, UNDERSCORE
    private String editorCursorColor = "#FF0000"; // red for visibility
    
    // Whitespace visualization
    private boolean showWhitespace = false;
    private ToggleButton whitespaceToggle;
    
    // Line ending management
    private enum LineEnding { LF, CRLF, CR, MIXED }
    private LineEnding detectedLineEnding = LineEnding.LF;
    private Label lineEndingLabel;
    
    // Large file handling
    private static final long LARGE_FILE_THRESHOLD_BYTES = 5L * 1024 * 1024; // 5 MB
    private static final int CHUNK_SIZE_BYTES = 512 * 1024; // 512 KB
    private static final long HIGHLIGHT_LIMIT_BYTES = 2L * 1024 * 1024; // Highlight up to 2 MB in large mode
    private boolean largeFileMode = false;
    private Path largeFilePath;
    private long fileSizeBytes = 0;
    private long loadedBytes = 0;
    private Button loadMoreButton;
    
    /**
     * Reads a local file with encoding fallback.
     * Tries UTF-8 first, then falls back to ISO-8859-1 (which can decode any byte).
     */
    private String readFileWithFallback(Path path) throws Exception {
        byte[] bytes = Files.readAllBytes(path);
        VirusGuard.check(ScanAction.EDITOR, bytes, path.toString());
        try {
            // Try strict UTF-8 decoding first
            java.nio.charset.CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                    .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT);
            return decoder.decode(java.nio.ByteBuffer.wrap(bytes)).toString();
        } catch (java.nio.charset.CharacterCodingException e) {
            logger.warn("File {} is not valid UTF-8, falling back to ISO-8859-1", path.getFileName());
            return new String(bytes, StandardCharsets.ISO_8859_1);
        }
    }
    
    private void loadEditorSettings() {
        try {
            de.kortty.core.GlobalSettingsManager gsm = de.kortty.KorTTYApplication.getInstance().getGlobalSettingsManager();
            de.kortty.model.GlobalSettings gs = gsm.getSettings();
            if (gs != null) {
                // Prefer terminal default settings if present
                de.kortty.model.ConnectionSettings term = gs.getDefaultTerminalSettings();
                if (term != null) {
                    if (term.getFontFamily() != null) {
                        editorFontFamily = term.getFontFamily();
                    }
                    if (term.getForegroundColor() != null) {
                        editorForegroundColor = term.getForegroundColor();
                    }
                    if (term.getBackgroundColor() != null) {
                        editorBackgroundColor = term.getBackgroundColor();
                    }
                    currentFontSize = term.getFontSize() > 0 ? term.getFontSize() : DEFAULT_FONT_SIZE;
                }
                // Load cursor style and color from global settings
                String loadedStyle = gs.getEditorCursorStyle();
                String loadedColor = gs.getEditorCursorColor();
                
                logger.info("Loading editor cursor settings - style: '{}', color: '{}'", loadedStyle, loadedColor);
                
                if (loadedStyle != null && !loadedStyle.isEmpty()) {
                    editorCursorStyle = loadedStyle;
                }
                if (loadedColor != null && !loadedColor.isEmpty()) {
                    editorCursorColor = loadedColor;
                }
                
                logger.info("Final editor cursor settings - style: '{}', color: '{}'", editorCursorStyle, editorCursorColor);
            }
        } catch (Exception e) {
            logger.warn("Could not load editor settings, using defaults", e);
        }
    }
    
    public enum FileType {
        PLAIN_TEXT,
        XML,
        JSON,
        YAML,
        TOML,
        MARKDOWN,
        INI,
        CFG,
        JINJA2,
        ANSIBLE_YAML,
        PYTHON,
        PERL,
        RUBY,
        LUA,
        SHELL,
        HTML,
        CSS,
        JAVASCRIPT,
        JAVA,
        GO,
        RUST,
        SQL,
        DOCKERFILE,
        TERRAFORM,
        PUPPET,
        CFENGINE3
    }
    
    /**
     * Constructor for remote file editing.
     */
    public FileEditorTab(String filename, String remotePath, SFTPSession sftpSession, byte[] content) {
        this.remotePath = remotePath;
        this.sftpSession = sftpSession;
        this.isRemoteFile = true;
        this.fileType = detectFileType(filename);
        
        setText(filename + " (Remote)");
        setClosable(true);
        setOnClosed(event -> dispose());
        UnsavedChangesClose.guardCloseRequest(this, this);

        // Create code area (MonacoEditorPane for reliable syntax highlighting)
        codeArea = new MonacoEditorPane();
        codeArea.getStyleClass().add("code-area");
        codeArea.setLineNumbers(true);
        // Font size will be applied after UI setup
        
        loadEditorSettings();
        
        // Detect line endings before normalizing
        String rawText = new String(content, StandardCharsets.UTF_8);
        detectedLineEnding = detectLineEnding(rawText);
        
        // Load content (MonacoEditorPane normalizes to \n internally)
        codeArea.replaceText(0, 0, rawText);
        codeArea.getUndoManager().forgetHistory();
        
        // Track modifications
        codeArea.textProperty().addListener((obs, oldText, newText) -> {
            if (!isModified) {
                isModified = true;
                updateTitle();
            }
        });
        
        // Apply syntax highlighting
        codeArea.textProperty().addListener((obs, oldText, newText) -> {
            codeArea.setLanguage(fileTypeToLanguage(fileType));
        });
        
        // Initial highlighting
            codeArea.setLanguage(fileTypeToLanguage(fileType));
        
        // Context menu for right-click
        codeArea.setContextMenu(createContextMenu());
        
        // Status bar
        statusLabel = new Label(I18n.get("editor.status.ready"));
        statusLabel.setStyle("-fx-padding: 5px;");
        
        // Create UI
        BorderPane rootContent = createContent();
        setContent(rootContent);
        
        // Keyboard shortcuts
        setupKeyboardShortcuts();
        
        // Apply initial font size and colors
        applyFontAndColors();
        
        logger.info("Opened remote file for editing: {}", remotePath);
    }
    
    /**
     * Constructor for local file editing.
     */
    public FileEditorTab(Path localPath) throws Exception {
        this.localPath = localPath;
        this.remotePath = null;
        this.sftpSession = null;
        this.isRemoteFile = false;
        this.fileType = detectFileType(localPath.getFileName().toString());
        
        setText(localPath.getFileName().toString());
        setClosable(true);
        setOnClosed(event -> dispose());
        UnsavedChangesClose.guardCloseRequest(this, this);

        // Create code area (MonacoEditorPane for reliable syntax highlighting)
        codeArea = new MonacoEditorPane();
        codeArea.getStyleClass().add("code-area");
        codeArea.setLineNumbers(true);
        // Font size will be applied after UI setup
        
        loadEditorSettings();
        
        // Detect line endings before normalizing
        String rawText = readFileWithFallback(localPath);
        detectedLineEnding = detectLineEnding(rawText);
        
        // Load content (MonacoEditorPane normalizes to \n internally)
        codeArea.replaceText(0, 0, rawText);
        codeArea.getUndoManager().forgetHistory();
        
        // Track modifications
        codeArea.textProperty().addListener((obs, oldText, newText) -> {
            if (!isModified) {
                isModified = true;
                updateTitle();
            }
        });
        
        // Apply syntax highlighting
        codeArea.textProperty().addListener((obs, oldText, newText) -> {
            codeArea.setLanguage(fileTypeToLanguage(fileType));
        });
        
        // Initial highlighting
            codeArea.setLanguage(fileTypeToLanguage(fileType));
        
        // Context menu for right-click
        codeArea.setContextMenu(createContextMenu());
        
        // Status bar
        statusLabel = new Label(I18n.get("editor.status.ready"));
        statusLabel.setStyle("-fx-padding: 5px;");
        
        // Create UI
        BorderPane rootContent = createContent();
        setContent(rootContent);
        
        // Keyboard shortcuts
        setupKeyboardShortcuts();
        
        // Apply initial font size and colors
        applyFontAndColors();
        
        logger.info("Opened local file for editing: {}", localPath);
    }

    /**
     * Releases the Monaco WebView's native WebKit engine. Idempotent; runs from onClosed for
     * user closes and from MainWindow's programmatic close paths (Cmd+W, close-all).
     */
    public void dispose() {
        codeArea.dispose();
    }

    private BorderPane createContent() {
        BorderPane root = new BorderPane();
        
        // Toolbar
        ToolBar toolBar = createToolBar();
        
        // Search/Replace panel (initially hidden)
        VBox searchPanel = createSearchPanel();
        searchPanel.setVisible(false);
        searchPanel.setManaged(false);
        
        // Top area with toolbar and search
        VBox topArea = new VBox(toolBar, searchPanel);
        root.setTop(topArea);
        
        // Code editor
        root.setCenter(codeArea);
        
        // Status bar with line ending indicator
        lineEndingLabel = new Label(getLineEndingDisplayName());
        lineEndingLabel.setStyle("-fx-padding: 5px; -fx-cursor: hand; -fx-font-weight: bold;");
        lineEndingLabel.setTooltip(new Tooltip(I18n.get("editor.lineEnding.tooltip")));
        lineEndingLabel.setOnMouseClicked(e -> showLineEndingMenu());
        
        javafx.scene.layout.Region spacer = new javafx.scene.layout.Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        
        HBox statusBar = new HBox(statusLabel, spacer, lineEndingLabel);
        statusBar.setStyle("-fx-background-color: #f0f0f0; -fx-border-color: #cccccc; -fx-border-width: 1 0 0 0;");
        root.setBottom(statusBar);
        
        return root;
    }
    
    private ToolBar createToolBar() {
        Button saveBtn = new Button(I18n.get("editor.save"));
        PolicyUiSupport.lockIf(saveBtn, isRemoteFile && !SftpEditGate.current().remoteWriteBackAllowed());
        saveBtn.setOnAction(e -> save());
        
        Button saveAsBtn = new Button(I18n.get("editor.saveAs"));
        PolicyUiSupport.lockIf(saveAsBtn, isRemoteFile && !FileTransferGate.current(FileTransferGate.Route.SFTP_DOWNLOAD).allowed());
        saveAsBtn.setOnAction(e -> saveAs());
        
        Button closeBtn = new Button(I18n.get("editor.close"));
        closeBtn.setOnAction(e -> closeTab());
        
        Button findBtn = new Button(I18n.get("editor.find"));
        findBtn.setOnAction(e -> toggleSearchPanel());
        
        Button replaceBtn = new Button(I18n.get("editor.replace"));
        replaceBtn.setOnAction(e -> toggleSearchPanel());
        
        Button lintBtn = new Button(I18n.get("editor.lint"));
        lintBtn.setOnAction(e -> runLinter());
        
        Button formatBtn = new Button(I18n.get("editor.format"));
        formatBtn.setOnAction(e -> runFormatter());
        // Disable format button if no formatter is known for this file type.
        formatBtn.setDisable(getFormatterInfo() == null);
        if (getFormatterInfo() != null) {
            formatBtn.setTooltip(new Tooltip(I18n.get("editor.format.tooltip", getFormatterInfo().displayName())));
        }
        
        // Font size controls
        Button zoomInBtn = new Button(I18n.get("editor.zoomIn"));
        zoomInBtn.setOnAction(e -> increaseFontSize());
        
        Button zoomOutBtn = new Button(I18n.get("editor.zoomOut"));
        zoomOutBtn.setOnAction(e -> decreaseFontSize());
        
        Button zoomResetBtn = new Button(I18n.get("editor.zoomReset"));
        zoomResetBtn.setOnAction(e -> resetFontSize());
        
        fontSizeLabel = new Label(currentFontSize + "pt");
        fontSizeLabel.setStyle("-fx-min-width: 40; -fx-alignment: center;");
        
        // Whitespace visualization toggle
        whitespaceToggle = new ToggleButton(I18n.get("editor.whitespace"));
        whitespaceToggle.setTooltip(new Tooltip(I18n.get("editor.whitespace.tooltip")));
        whitespaceToggle.setSelected(false);
        whitespaceToggle.setOnAction(e -> toggleWhitespaceVisualization());
        
        return new ToolBar(saveBtn, saveAsBtn, closeBtn, new Separator(), 
                          findBtn, replaceBtn, new Separator(), 
                          zoomOutBtn, fontSizeLabel, zoomInBtn, zoomResetBtn, new Separator(),
                          lintBtn, formatBtn, new Separator(),
                          whitespaceToggle);
    }
    
    private VBox createSearchPanel() {
        VBox panel = new VBox(5);
        panel.setPadding(new Insets(10));
        panel.setStyle("-fx-background-color: #f9f9f9; -fx-border-color: #cccccc; -fx-border-width: 0 0 1 0;");
        
        // Search row
        Label searchLabel = new Label(I18n.get("editor.search.find"));
        searchField = new TextField();
        searchField.setPromptText(I18n.get("editor.search.findPrompt"));
        HBox.setHgrow(searchField, Priority.ALWAYS);
        
        Button findNextBtn = new Button(I18n.get("editor.search.next"));
        findNextBtn.setOnAction(e -> findNext());
        
        Button findPrevBtn = new Button(I18n.get("editor.search.previous"));
        findPrevBtn.setOnAction(e -> findPrevious());
        
        searchResultLabel = new Label("");
        
        HBox searchRow = new HBox(5, searchLabel, searchField, findNextBtn, findPrevBtn, searchResultLabel);
        searchRow.setStyle("-fx-alignment: center-left;");
        
        // Replace row
        Label replaceLabel = new Label(I18n.get("editor.search.replace"));
        replaceField = new TextField();
        replaceField.setPromptText(I18n.get("editor.search.replacePrompt"));
        HBox.setHgrow(replaceField, Priority.ALWAYS);
        
        Button replaceOneBtn = new Button(I18n.get("editor.search.replaceOne"));
        replaceOneBtn.setOnAction(e -> replaceOne());
        
        Button replaceAllBtn = new Button(I18n.get("editor.search.replaceAll"));
        replaceAllBtn.setOnAction(e -> replaceAll());
        
        HBox replaceRow = new HBox(5, replaceLabel, replaceField, replaceOneBtn, replaceAllBtn);
        replaceRow.setStyle("-fx-alignment: center-left;");
        
        // Options row
        regexCheckBox = new CheckBox(I18n.get("editor.search.regex"));
        caseSensitiveCheckBox = new CheckBox(I18n.get("editor.search.caseSensitive"));
        CheckBox selectionOnlyCheckBox = new CheckBox(I18n.get("editor.search.selectionOnly"));
        
        Button closeBtn = new Button(I18n.get("editor.search.close"));
        closeBtn.setOnAction(e -> toggleSearchPanel());
        
        HBox optionsRow = new HBox(10, regexCheckBox, caseSensitiveCheckBox, selectionOnlyCheckBox, closeBtn);
        optionsRow.setStyle("-fx-alignment: center-left;");
        
        // Search on text change
        searchField.textProperty().addListener((obs, oldVal, newVal) -> {
            performSearch(selectionOnlyCheckBox.isSelected());
        });
        regexCheckBox.selectedProperty().addListener((obs, oldVal, newVal) -> {
            performSearch(selectionOnlyCheckBox.isSelected());
        });
        caseSensitiveCheckBox.selectedProperty().addListener((obs, oldVal, newVal) -> {
            performSearch(selectionOnlyCheckBox.isSelected());
        });
        selectionOnlyCheckBox.selectedProperty().addListener((obs, oldVal, newVal) -> {
            performSearch(newVal);
        });
        
        panel.getChildren().addAll(searchRow, replaceRow, optionsRow);
        return panel;
    }
    
    private void setupKeyboardShortcuts() {
        codeArea.setOnKeyPressed(event -> {
            if (new KeyCodeCombination(KeyCode.S, KeyCombination.SHORTCUT_DOWN).match(event)) {
                save();
                event.consume();
            } else if (new KeyCodeCombination(KeyCode.F, KeyCombination.SHORTCUT_DOWN).match(event)) {
                toggleSearchPanel();
                event.consume();
            } else if (new KeyCodeCombination(KeyCode.H, KeyCombination.SHORTCUT_DOWN).match(event)) {
                toggleSearchPanel();
                event.consume();
            } else if (new KeyCodeCombination(KeyCode.F, KeyCombination.SHORTCUT_DOWN, KeyCombination.SHIFT_DOWN).match(event)) {
                runFormatter();
                event.consume();
            } else if (new KeyCodeCombination(KeyCode.I, KeyCombination.SHORTCUT_DOWN, KeyCombination.SHIFT_DOWN).match(event)) {
                whitespaceToggle.setSelected(!whitespaceToggle.isSelected());
                toggleWhitespaceVisualization();
                event.consume();
            } else if (new KeyCodeCombination(KeyCode.W, KeyCombination.SHORTCUT_DOWN).match(event)) {
                closeTab();
                event.consume();
            } else if (new KeyCodeCombination(KeyCode.PLUS, KeyCombination.SHORTCUT_DOWN).match(event) ||
                       new KeyCodeCombination(KeyCode.EQUALS, KeyCombination.SHORTCUT_DOWN).match(event) ||
                       new KeyCodeCombination(KeyCode.ADD, KeyCombination.SHORTCUT_DOWN).match(event)) {
                increaseFontSize();
                event.consume();
            } else if (new KeyCodeCombination(KeyCode.MINUS, KeyCombination.SHORTCUT_DOWN).match(event) ||
                       new KeyCodeCombination(KeyCode.SUBTRACT, KeyCombination.SHORTCUT_DOWN).match(event)) {
                decreaseFontSize();
                event.consume();
            } else if (new KeyCodeCombination(KeyCode.DIGIT0, KeyCombination.SHORTCUT_DOWN).match(event) ||
                       new KeyCodeCombination(KeyCode.NUMPAD0, KeyCombination.SHORTCUT_DOWN).match(event)) {
                resetFontSize();
                event.consume();
            }
        });
    }
    
    private void increaseFontSize() {
        if (currentFontSize < MAX_FONT_SIZE) {
            currentFontSize += 2;
            applyFontAndColors();
        }
    }
    
    private void decreaseFontSize() {
        if (currentFontSize > MIN_FONT_SIZE) {
            currentFontSize -= 2;
            applyFontAndColors();
        }
    }
    
    private void resetFontSize() {
        currentFontSize = DEFAULT_FONT_SIZE;
        applyFontAndColors();
    }
    
    private void applyFontAndColors() {
        logger.debug("Applying editor settings - font: {}, size: {}, fg: {}, bg: {}", 
                editorFontFamily, currentFontSize, editorForegroundColor, editorBackgroundColor);
        
        codeArea.setFont(editorFontFamily, currentFontSize);
        codeArea.setThemeColors(editorForegroundColor, editorBackgroundColor);
        codeArea.setCursorStyle(editorCursorStyle, editorCursorColor);
        codeArea.setLanguage(fileTypeToLanguage(fileType));
        
        if (fontSizeLabel != null) {
            fontSizeLabel.setText(currentFontSize + "pt");
        }
        statusLabel.setText(I18n.get("editor.status.fontSize", currentFontSize));
    }
    
    /**
     * Loads the next chunk of a large file and appends it to the editor.
     */
    private void loadNextChunk() {
        if (!largeFileMode || largeFilePath == null) {
            return;
        }
        long remaining = fileSizeBytes - loadedBytes;
        if (remaining <= 0) {
            if (loadMoreButton != null) {
                loadMoreButton.setDisable(true);
                loadMoreButton.setText(I18n.get("editor.status.ready"));
            }
            return;
        }
        int toRead = (int) Math.min(CHUNK_SIZE_BYTES, remaining);
        try (java.io.RandomAccessFile raf = new java.io.RandomAccessFile(largeFilePath.toFile(), "r")) {
            raf.seek(loadedBytes);
            byte[] buffer = new byte[toRead];
            int read = raf.read(buffer);
            if (read > 0) {
                String chunk = new String(buffer, 0, read, StandardCharsets.UTF_8);
                codeArea.appendText(chunk);
                loadedBytes += read;
                if (loadedBytes <= HIGHLIGHT_LIMIT_BYTES) {
            codeArea.setLanguage(fileTypeToLanguage(fileType));
                }
                updateLargeFileStatus();
            }
        } catch (Exception ex) {
            logger.error("Failed to load next chunk", ex);
            showError("Load error", ex.getMessage());
        }
    }
    
    private void updateLargeFileStatus() {
        double percent = fileSizeBytes == 0 ? 0 : (loadedBytes * 100.0 / fileSizeBytes);
        statusLabel.setText(String.format("Large file mode (read-only) - Loaded %.1f%% (%s / %s)", 
                percent, humanReadableBytes(loadedBytes), humanReadableBytes(fileSizeBytes)));
        if (loadMoreButton != null) {
            loadMoreButton.setDisable(loadedBytes >= fileSizeBytes);
        }
    }
    
    private String humanReadableBytes(long bytes) {
        if (bytes < 1024) return bytes + " B";
        int exp = (int) (Math.log(bytes) / Math.log(1024));
        String pre = "KMGTPE".charAt(exp - 1) + "";
        return String.format("%.1f %sB", bytes / Math.pow(1024, exp), pre);
    }
    
    private ContextMenu createContextMenu() {
        ContextMenu contextMenu = new ContextMenu();
        
        MenuItem cutItem = new MenuItem(I18n.get("editor.context.cut"));
        cutItem.setOnAction(e -> codeArea.cut());
        
        MenuItem copyItem = new MenuItem(I18n.get("editor.context.copy"));
        copyItem.setOnAction(e -> codeArea.copy());
        
        MenuItem pasteItem = new MenuItem(I18n.get("editor.context.paste"));
        pasteItem.setOnAction(e -> codeArea.paste());
        
        MenuItem deleteItem = new MenuItem(I18n.get("editor.context.delete"));
        deleteItem.setOnAction(e -> codeArea.replaceSelection(""));
        
        contextMenu.getItems().addAll(cutItem, copyItem, pasteItem, deleteItem);
        
        MenuItem findItem = new MenuItem(I18n.get("editor.context.find"));
        findItem.setOnAction(e -> showFind());
        contextMenu.getItems().add(new SeparatorMenuItem());
        contextMenu.getItems().add(findItem);
        
        MenuItem selectAllItem = new MenuItem(I18n.get("editor.context.selectAll"));
        selectAllItem.setOnAction(e -> codeArea.selectAll());
        contextMenu.getItems().add(new SeparatorMenuItem());
        contextMenu.getItems().add(selectAllItem);
        
        // Whitespace visualization
        CheckMenuItem whitespaceItem = new CheckMenuItem(I18n.get("editor.whitespace"));
        whitespaceItem.setSelected(showWhitespace);
        whitespaceItem.setOnAction(e -> {
            if (whitespaceToggle != null) {
                whitespaceToggle.setSelected(!whitespaceToggle.isSelected());
                toggleWhitespaceVisualization();
            }
        });
        contextMenu.getItems().add(new SeparatorMenuItem());
        contextMenu.getItems().add(whitespaceItem);
        
        // Line ending submenu
        Menu lineEndingMenu = new Menu(I18n.get("editor.lineEnding.menu"));
        MenuItem lfItem = new MenuItem("LF - " + I18n.get("editor.lineEnding.unix"));
        lfItem.setOnAction(e -> convertLineEndings(LineEnding.LF));
        MenuItem crlfItem = new MenuItem("CRLF - " + I18n.get("editor.lineEnding.windows"));
        crlfItem.setOnAction(e -> convertLineEndings(LineEnding.CRLF));
        lineEndingMenu.getItems().addAll(lfItem, crlfItem);
        contextMenu.getItems().add(lineEndingMenu);
        
        // Enable/disable based on selection; keep whitespace checkbox in sync
        contextMenu.setOnShowing(e -> {
            boolean hasSelection = codeArea.getSelection().getLength() > 0;
            cutItem.setDisable(!hasSelection);
            copyItem.setDisable(!hasSelection);
            deleteItem.setDisable(!hasSelection);
            if (whitespaceItem != null) {
                whitespaceItem.setSelected(showWhitespace);
            }
        });
        
        return contextMenu;
    }
    
    private void closeTab() {
        if (confirmHostedClose()) {
            removeTabSafely();
        }
    }

    /**
     * Asks about unsaved changes (Save / Discard / Cancel) and saves on Save, but never closes the
     * tab: {@code true} means the caller may close it now. A clean editor closes without a question,
     * and a failed save keeps it open.
     */
    @Override
    public boolean confirmHostedClose() {
        return UnsavedChangesClose.mayClose(isModified, this::askAboutUnsavedChanges, this::save);
    }

    @Override
    public boolean needsCloseConfirmation() {
        return isModified;
    }

    private UnsavedChangesClose.Choice askAboutUnsavedChanges() {
        // The tab's close button also works on a tab in the background: show what the question is about.
        TabPane tabPane = getTabPane();
        if (tabPane != null) {
            tabPane.getSelectionModel().select(this);
        }
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        DialogThemeHelper.applyTheme(alert);
        if (tabPane != null && tabPane.getScene() != null && tabPane.getScene().getWindow() != null) {
            alert.initOwner(tabPane.getScene().getWindow());
        }
        alert.setTitle(I18n.get("editor.close.title"));
        alert.setHeaderText(I18n.get("editor.close.header"));
        alert.setContentText(I18n.get("editor.close.unsaved"));

        ButtonType saveBtn = new ButtonType(I18n.get("editor.close.save"));
        ButtonType discardBtn = new ButtonType(I18n.get("editor.close.discard"));
        ButtonType cancelBtn = new ButtonType(I18n.get("editor.close.cancel"), ButtonBar.ButtonData.CANCEL_CLOSE);

        if (isRemoteFile && !SftpEditGate.current().remoteWriteBackAllowed()) {
            alert.getButtonTypes().setAll(discardBtn, cancelBtn);
        } else {
            alert.getButtonTypes().setAll(saveBtn, discardBtn, cancelBtn);
        }

        Optional<ButtonType> result = alert.showAndWait();
        if (result.isEmpty()) {
            return UnsavedChangesClose.Choice.CANCEL;
        }
        if (result.get() == saveBtn) {
            return UnsavedChangesClose.Choice.SAVE;
        }
        return result.get() == discardBtn ? UnsavedChangesClose.Choice.DISCARD : UnsavedChangesClose.Choice.CANCEL;
    }

    private void removeTabSafely() {
        TabPane tabPane = getTabPane();
        int currentIndex = tabPane.getTabs().indexOf(this);
        
        // Suppress QuickConnect if + tab might be selected
        de.kortty.ui.MainWindow.suppressNextQuickConnect();
        
        // Select a different tab before removing this one to avoid selecting the "+" tab
        if (currentIndex > 0) {
            // Select previous tab
            tabPane.getSelectionModel().select(currentIndex - 1);
        } else if (tabPane.getTabs().size() > 1) {
            // We're at index 0, select next tab (if it's not the "+" tab)
            Tab nextTab = tabPane.getTabs().get(1);
            if (nextTab.getText() != null && !nextTab.getText().equals("+")) {
                tabPane.getSelectionModel().select(1);
            }
        }
        
        // Now remove this tab
        tabPane.getTabs().remove(this);
        // Closed like with the tab's close button, which a plain removal is not: onClosed disposes
        // the editor, and a tab restored from a project closes the SFTP session it opened for itself.
        if (getOnClosed() != null) {
            javafx.event.Event.fireEvent(this, new javafx.event.Event(Tab.CLOSED_EVENT));
        }
    }

    /**
     * Shows the find/replace panel.
     */
    public void showFind() {
        BorderPane root = (BorderPane) getContent();
        VBox topArea = (VBox) root.getTop();
        VBox searchPanel = (VBox) topArea.getChildren().get(1);
        
        if (!searchPanel.isVisible()) {
            searchPanel.setVisible(true);
            searchPanel.setManaged(true);
        }
        searchField.requestFocus();
    }

    public void cut() {
        codeArea.cut();
    }
    
    private void toggleSearchPanel() {
        BorderPane root = (BorderPane) getContent();
        VBox topArea = (VBox) root.getTop();
        VBox searchPanel = (VBox) topArea.getChildren().get(1);
        
        boolean isVisible = searchPanel.isVisible();
        searchPanel.setVisible(!isVisible);
        searchPanel.setManaged(!isVisible);
        
        if (!isVisible) {
            searchField.requestFocus();
        }
    }
    
    private void performSearch(boolean selectionOnly) {
        String searchText = searchField.getText();
        if (searchText == null || searchText.isEmpty()) {
            searchMatches.clear();
            searchResultLabel.setText("");
            return;
        }
        
        searchMatches.clear();
        String content;
        int searchOffset = 0;
        
        if (selectionOnly && codeArea.getSelection().getLength() > 0) {
            // Search only in selection
            content = codeArea.getSelectedText();
            searchOffset = codeArea.getSelection().getStart();
        } else {
            content = codeArea.getText();
        }
        
        try {
            if (regexCheckBox.isSelected()) {
                int flags = caseSensitiveCheckBox.isSelected() ? 0 : Pattern.CASE_INSENSITIVE;
                Pattern pattern = Pattern.compile(searchText, flags);
                Matcher matcher = pattern.matcher(content);
                while (matcher.find()) {
                    searchMatches.add(matcher.start() + searchOffset);
                }
            } else {
                String searchLower = caseSensitiveCheckBox.isSelected() ? searchText : searchText.toLowerCase();
                String contentLower = caseSensitiveCheckBox.isSelected() ? content : content.toLowerCase();
                int index = 0;
                while ((index = contentLower.indexOf(searchLower, index)) != -1) {
                    searchMatches.add(index + searchOffset);
                    index += searchText.length();
                }
            }
            
            if (!searchMatches.isEmpty()) {
                currentSearchIndex = 0;
                highlightMatch(currentSearchIndex);
                searchResultLabel.setText(String.format("%d/%d", currentSearchIndex + 1, searchMatches.size()));
            } else {
                searchResultLabel.setText(I18n.get("editor.search.noMatches"));
            }
        } catch (Exception e) {
            searchResultLabel.setText(I18n.get("editor.search.invalidRegex"));
        }
    }
    
    private void findNext() {
        if (searchMatches.isEmpty()) {
            performSearch(false);
            return;
        }
        
        currentSearchIndex = (currentSearchIndex + 1) % searchMatches.size();
        highlightMatch(currentSearchIndex);
        searchResultLabel.setText(String.format("%d/%d", currentSearchIndex + 1, searchMatches.size()));
    }
    
    private void findPrevious() {
        if (searchMatches.isEmpty()) {
            performSearch(false);
            return;
        }
        
        currentSearchIndex = (currentSearchIndex - 1 + searchMatches.size()) % searchMatches.size();
        highlightMatch(currentSearchIndex);
        searchResultLabel.setText(String.format("%d/%d", currentSearchIndex + 1, searchMatches.size()));
    }
    
    private void highlightMatch(int index) {
        if (index < 0 || index >= searchMatches.size()) return;
        
        int start = searchMatches.get(index);
        String searchText = searchField.getText();
        int length = searchText.length();
        
        codeArea.selectRange(start, start + length);
        codeArea.requestFollowCaret();
    }
    
    private void replaceOne() {
        if (searchMatches.isEmpty() || currentSearchIndex < 0) {
            performSearch(false);
            return;
        }
        
        int start = searchMatches.get(currentSearchIndex);
        String searchText = searchField.getText();
        String replaceText = replaceField.getText();
        
        codeArea.replaceText(start, start + searchText.length(), replaceText);
        
        // Re-search after replacement
        performSearch(false);
    }
    
    private void replaceAll() {
        String replaceText = replaceField.getText();
        if (searchMatches.isEmpty()) {
            performSearch(false);
            return;
        }
        
        int replacedCount = searchMatches.size();
        
        // Replace from end to start to maintain indices
        for (int i = searchMatches.size() - 1; i >= 0; i--) {
            int start = searchMatches.get(i);
            String searchText = searchField.getText();
            codeArea.replaceText(start, start + searchText.length(), replaceText);
        }
        
        statusLabel.setText(I18n.get("editor.status.replaced", replacedCount));
        performSearch(false);
    }
    
    /** Saves the file; {@code true} when it was written (on failure the error is shown). */
    private boolean save() {
        try {
            // If whitespace visualization is active, use the stored original text
            String content = showWhitespace && originalText != null ? originalText : codeArea.getText();
            
            // Apply the correct line endings for saving
            if (detectedLineEnding == LineEnding.CRLF) {
                // Normalize to LF first, then convert to CRLF
                content = content.replace("\r\n", "\n").replace("\r", "\n").replace("\n", "\r\n");
            }
            
            if (isRemoteFile) {
                // Save to remote server
                SftpEditGate.current().requireRemoteWriteBack(I18n.get("policy.terminal.loadReadOnly"));
                byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
                sftpSession.uploadFileBytes(bytes, remotePath);
                isModified = false;
                updateTitle();
                statusLabel.setText(I18n.get("editor.status.saved", remotePath));
                logger.info("Saved remote file: {}", remotePath);
            } else {
                // Save to local file
                byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
                VirusGuard.check(ScanAction.WRITE_BACK, bytes, localPath.toString());
                Files.write(localPath, bytes);
                isModified = false;
                updateTitle();
                statusLabel.setText(I18n.get("editor.status.saved", localPath.toString()));
                logger.info("Saved local file: {}", localPath);
            }
            return true;
        } catch (Exception e) {
            logger.error("Failed to save file", e);
            showError(I18n.get("error.title"), I18n.get("editor.error.save", e.getMessage()));
            return false;
        }
    }
    
    private void saveAs() {
        if (isRemoteFile) {
            var download = FileTransferGate.current(FileTransferGate.Route.SFTP_DOWNLOAD);
            if (!download.allowed()) {
                statusLabel.setText(download.reason());
                return;
            }
        }
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle(I18n.get("editor.saveAs.title"));
        
        if (isRemoteFile) {
            // For remote files, save locally
            fileChooser.setInitialFileName(Paths.get(remotePath).getFileName().toString());
        } else {
            fileChooser.setInitialFileName(localPath.getFileName().toString());
            fileChooser.setInitialDirectory(localPath.getParent().toFile());
        }
        
        File file = fileChooser.showSaveDialog(getTabPane().getScene().getWindow());
        if (file != null) {
            try {
                String content = codeArea.getText();
                byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
                ScanAction action = isRemoteFile ? VirusGuard.strongest(ScanAction.WRITE_BACK, ScanAction.DOWNLOAD)
                    : ScanAction.WRITE_BACK;
                VirusGuard.check(action, bytes, file.toString());
                Files.write(file.toPath(), bytes);
                
                if (!isRemoteFile) {
                    // Update local path
                    localPath = file.toPath();
                    setText(localPath.getFileName().toString());
                }
                
                isModified = false;
                updateTitle();
                statusLabel.setText(I18n.get("editor.status.saved", file.getAbsolutePath()));
                logger.info("Saved file as: {}", file.getAbsolutePath());
            } catch (Exception e) {
                logger.error("Failed to save file", e);
                showError(I18n.get("error.title"), I18n.get("editor.error.save", e.getMessage()));
            }
        }
    }
    
    // ==================== Whitespace Visualization ====================
    
    /**
     * Unicode symbols used to represent invisible characters.
     */
    private static final char VISIBLE_SPACE = '\u00B7';     // middle dot ·
    private static final char VISIBLE_TAB = '\u2192';       // rightwards arrow →
    private static final char VISIBLE_CR = '\u240D';        // symbol for carriage return ␍
    private static final char VISIBLE_LF = '\u2193';        // downwards arrow ↓ (shown at line end)
    private static final char VISIBLE_NBSP = '\u2423';      // open box ␣ (non-breaking space)
    
    /**
     * Toggles the visibility of whitespace and special characters.
     * When enabled, the text is replaced with a visual representation.
     * When disabled, the original text is restored.
     */
    private String originalText = null;
    
    private void toggleWhitespaceVisualization() {
        showWhitespace = whitespaceToggle.isSelected();
        
        if (showWhitespace) {
            // Store original text and replace with visible version
            originalText = codeArea.getText();
            String visible = makeWhitespaceVisible(originalText);
            
            // Temporarily suppress modification tracking
            boolean wasModified = isModified;
            codeArea.replaceText(visible);
            isModified = wasModified;
            updateTitle();
            
            codeArea.setEditable(false); // Prevent editing while visualized
            statusLabel.setText(I18n.get("editor.whitespace.active"));
        } else {
            // Restore original text
            if (originalText != null) {
                boolean wasModified = isModified;
                codeArea.replaceText(originalText);
                isModified = wasModified;
                updateTitle();
                originalText = null;
            }
            codeArea.setEditable(true);
            statusLabel.setText(I18n.get("editor.status.ready"));
        }
    }
    
    /**
     * Replaces invisible characters with their visible Unicode equivalents.
     */
    private String makeWhitespaceVisible(String text) {
        StringBuilder sb = new StringBuilder(text.length() + text.length() / 10);
        
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case ' ':
                    sb.append(VISIBLE_SPACE);
                    break;
                case '\t':
                    sb.append(VISIBLE_TAB);
                    // Pad with spaces to approximate tab width
                    sb.append("   ");
                    break;
                case '\r':
                    if (i + 1 < text.length() && text.charAt(i + 1) == '\n') {
                        sb.append(VISIBLE_CR).append(VISIBLE_LF);
                        i++; // skip the \n
                        sb.append('\n');
                    } else {
                        sb.append(VISIBLE_CR).append('\n');
                    }
                    break;
                case '\n':
                    sb.append(VISIBLE_LF).append('\n');
                    break;
                case '\u00A0': // non-breaking space
                    sb.append(VISIBLE_NBSP);
                    break;
                case '\u200B': // zero-width space
                    sb.append("[ZWS]");
                    break;
                case '\u200C': // zero-width non-joiner
                    sb.append("[ZWNJ]");
                    break;
                case '\u200D': // zero-width joiner
                    sb.append("[ZWJ]");
                    break;
                case '\uFEFF': // BOM / zero-width no-break space
                    sb.append("[BOM]");
                    break;
                default:
                    if (Character.isISOControl(c) && c != '\n' && c != '\r' && c != '\t') {
                        // Show control characters as [0xNN]
                        sb.append(String.format("[0x%02X]", (int) c));
                    } else {
                        sb.append(c);
                    }
            }
        }
        return sb.toString();
    }
    
    // ==================== Line Ending Detection & Conversion ====================
    
    /**
     * Detects the line ending style of the given text.
     */
    private LineEnding detectLineEnding(String text) {
        int crlfCount = 0;
        int lfCount = 0;
        int crCount = 0;
        
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\r') {
                if (i + 1 < text.length() && text.charAt(i + 1) == '\n') {
                    crlfCount++;
                    i++; // skip the \n
                } else {
                    crCount++;
                }
            } else if (c == '\n') {
                lfCount++;
            }
        }
        
        int total = crlfCount + lfCount + crCount;
        if (total == 0) return LineEnding.LF; // default for new/empty files
        
        if (crlfCount > 0 && lfCount == 0 && crCount == 0) return LineEnding.CRLF;
        if (lfCount > 0 && crlfCount == 0 && crCount == 0) return LineEnding.LF;
        if (crCount > 0 && crlfCount == 0 && lfCount == 0) return LineEnding.CR;
        return LineEnding.MIXED;
    }
    
    /**
     * Returns a display name for the current line ending style.
     */
    private String getLineEndingDisplayName() {
        return switch (detectedLineEnding) {
            case LF -> "LF (Unix/macOS)";
            case CRLF -> "CRLF (Windows)";
            case CR -> "CR (Classic Mac)";
            case MIXED -> I18n.get("editor.lineEnding.mixed");
        };
    }
    
    /**
     * Shows a context menu for choosing the line ending format.
     */
    private void showLineEndingMenu() {
        ContextMenu menu = new ContextMenu();
        
        MenuItem lfItem = new MenuItem("LF - Unix/macOS/Linux");
        lfItem.setOnAction(e -> convertLineEndings(LineEnding.LF));
        if (detectedLineEnding == LineEnding.LF) {
            lfItem.setStyle("-fx-font-weight: bold;");
        }
        
        MenuItem crlfItem = new MenuItem("CRLF - Windows");
        crlfItem.setOnAction(e -> convertLineEndings(LineEnding.CRLF));
        if (detectedLineEnding == LineEnding.CRLF) {
            crlfItem.setStyle("-fx-font-weight: bold;");
        }
        
        menu.getItems().addAll(lfItem, crlfItem);
        
        // Show below the label
        javafx.geometry.Bounds bounds = lineEndingLabel.localToScreen(lineEndingLabel.getBoundsInLocal());
        if (bounds != null) {
            menu.show(lineEndingLabel, bounds.getMinX(), bounds.getMinY() - 50);
        } else {
            menu.show(lineEndingLabel, javafx.geometry.Side.TOP, 0, 0);
        }
    }
    
    /**
     * Converts all line endings in the editor to the specified format.
     */
    private void convertLineEndings(LineEnding target) {
        if (target == detectedLineEnding && detectedLineEnding != LineEnding.MIXED) {
            return; // Already in the target format
        }
        
        // Disable whitespace visualization during conversion
        if (showWhitespace) {
            whitespaceToggle.setSelected(false);
            toggleWhitespaceVisualization();
        }
        
        String text = codeArea.getText();
        
        // First normalize all line endings to LF
        String normalized = text.replace("\r\n", "\n").replace("\r", "\n");
        
        // Then convert to target
        String converted = switch (target) {
            case CRLF -> normalized.replace("\n", "\r\n");
            case CR -> normalized.replace("\n", "\r");
            default -> normalized; // LF is already normalized
        };
        
        int caretPos = Math.min(codeArea.getCaretPosition(), converted.length());
        codeArea.replaceText(converted);
        codeArea.moveTo(caretPos);
        
        detectedLineEnding = target;
        lineEndingLabel.setText(getLineEndingDisplayName());
        statusLabel.setText(I18n.get("editor.lineEnding.converted", getLineEndingDisplayName()));
        
        logger.info("Converted line endings to {}", target);
    }
    
    // ==================== Code Formatter ====================
    
    /**
     * Returns formatter information for the current file type, or null if no formatter is known.
     */
    private CodeFormatterService.FormatterInfo getFormatterInfo() {
        String language = formatterLanguageKey();
        return language == null ? null : CodeFormatterService.getFormatterInfo(language);
    }

    private String formatterLanguageKey() {
        return switch (fileType) {
            case JSON -> "json";
            case XML -> "xml";
            case YAML, ANSIBLE_YAML -> "yaml";
            case TOML -> "toml";
            case INI -> "ini";
            case PYTHON -> "python";
            case PERL -> "perl";
            case RUBY -> "ruby";
            case LUA -> "lua";
            case SHELL -> "bash";
            case HTML -> "html";
            case CSS -> "css";
            case JAVASCRIPT -> "javascript";
            case JAVA -> "java";
            case GO -> "go";
            case RUST -> "rust";
            case SQL -> "sql";
            case TERRAFORM -> "terraform";
            default -> null;
        };
    }
    
    /**
     * Formats the current editor content using the shared formatter service.
     * Preserves cursor position and undo history.
     */
    private void runFormatter() {
        CodeFormatterService.FormatterInfo info = getFormatterInfo();
        
        if (info == null) {
            showInfo(I18n.get("editor.format.title"), 
                I18n.get("editor.format.notSupported", fileType.name()));
            return;
        }
        
        if (!CodeFormatterService.isFormatterAvailable(info)) {
            Alert alert = new Alert(Alert.AlertType.WARNING);
            alert.setTitle(I18n.get("editor.format.title"));
            alert.setHeaderText(I18n.get("editor.format.unavailable", info.displayName()));
            alert.setContentText(info.unavailableReason() != null
                ? info.unavailableReason()
                : I18n.get("editor.format.installHint", info.installHint()));
            alert.showAndWait();
            return;
        }
        
        statusLabel.setText(I18n.get("editor.format.running"));
        
        // Run in background to not block UI
        Thread formatThread = new Thread(() -> {
            try {
                String originalText = codeArea.getText();
                String formattedText = CodeFormatterService.formatOrThrow(originalText, info.language());
                
                if (formattedText != null && !formattedText.equals(originalText)) {
                    final String result = formattedText;
                    Platform.runLater(() -> {
                        int caretPos = Math.min(codeArea.getCaretPosition(), result.length());
                        codeArea.replaceText(result);
                        codeArea.moveTo(caretPos);
                        statusLabel.setText(I18n.get("editor.format.success"));
                    });
                } else {
                    Platform.runLater(() -> statusLabel.setText(I18n.get("editor.format.noChanges")));
                }
            } catch (Exception e) {
                logger.error("Formatter failed", e);
                Platform.runLater(() -> {
                    statusLabel.setText(I18n.get("editor.format.failed"));
                    showError(I18n.get("editor.format.title"), 
                        I18n.get("editor.format.error", e.getMessage()));
                });
            }
        }, "CodeFormatter");
        formatThread.setDaemon(true);
        formatThread.start();
    }
    
    private void runLinter() {
        // Check if linter is available for this file type
        Optional<String> linterCommand = getLinterCommand();
        
        if (linterCommand.isEmpty()) {
            showInfo(I18n.get("editor.lint.title"), I18n.get("editor.lint.notAvailable", fileType.name()));
            return;
        }
        
        try {
            // Save to temporary file
            Path tempFile = Files.createTempFile("kortty_lint_", getFileExtension());
            Files.writeString(tempFile, codeArea.getText(), StandardCharsets.UTF_8);
            
            // Run linter
            ProcessBuilder pb = new ProcessBuilder(linterCommand.get().split(" "));
            pb.command().add(tempFile.toString());
            pb.redirectErrorStream(true);
            
            Process process = pb.start();
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            process.getInputStream().transferTo(output);
            int exitCode = process.waitFor();
            
            String lintOutput = output.toString(StandardCharsets.UTF_8);
            
            // Clean up
            Files.deleteIfExists(tempFile);
            
            if (exitCode == 0) {
                showInfo(I18n.get("editor.lint.title"), I18n.get("editor.lint.success"));
            } else {
                showError(I18n.get("editor.lint.title"), I18n.get("editor.lint.errors") + "\n\n" + lintOutput);
            }
            
        } catch (Exception e) {
            logger.error("Failed to run linter", e);
            showError(I18n.get("error.title"), I18n.get("editor.lint.error", e.getMessage()));
        }
    }
    
    private Optional<String> getLinterCommand() {
        return switch (fileType) {
            case ANSIBLE_YAML -> checkCommandAvailable("ansible-lint") ? Optional.of("ansible-lint")
                : (checkCommandAvailable("yamllint") ? Optional.of("yamllint") : Optional.empty());
            case YAML -> checkCommandAvailable("yamllint") ? Optional.of("yamllint") : Optional.empty();
            case JSON -> checkCommandAvailable("jsonlint") ? Optional.of("jsonlint") : Optional.empty();
            case XML -> checkCommandAvailable("xmllint") ? Optional.of("xmllint --noout") : Optional.empty();
            case MARKDOWN -> checkCommandAvailable("markdownlint") ? Optional.of("markdownlint") : Optional.empty();
            case PYTHON -> checkCommandAvailable("pylint") ? Optional.of("pylint --output-format=text") 
                : (checkCommandAvailable("flake8") ? Optional.of("flake8") : Optional.empty());
            case PERL -> checkCommandAvailable("perl") ? Optional.of("perl -c") : Optional.empty();
            case RUBY -> checkCommandAvailable("ruby") ? Optional.of("ruby -c") : Optional.empty();
            case LUA -> checkCommandAvailable("luac") ? Optional.of("luac -p") : Optional.empty();
            case SHELL -> checkCommandAvailable("shellcheck") ? Optional.of("shellcheck") : Optional.empty();
            case JAVASCRIPT -> checkCommandAvailable("eslint") ? Optional.of("eslint") : Optional.empty();
            case GO -> checkCommandAvailable("go") ? Optional.of("go vet") : Optional.empty();
            case RUST -> checkCommandAvailable("rustc") ? Optional.of("rustc --edition 2021 --crate-type lib") : Optional.empty();
            case TERRAFORM -> checkCommandAvailable("terraform") ? Optional.of("terraform validate") : Optional.empty();
            case DOCKERFILE -> checkCommandAvailable("hadolint") ? Optional.of("hadolint") : Optional.empty();
            case PUPPET -> checkCommandAvailable("puppet") ? Optional.of("puppet parser validate") : Optional.empty();
            case CFENGINE3 -> checkCommandAvailable("cf-promises") ? Optional.of("cf-promises --full-check") : Optional.empty();
            case JINJA2 -> checkCommandAvailable("j2lint") ? Optional.of("j2lint")
                : (checkCommandAvailable("djlint") ? Optional.of("djlint --lint") : Optional.empty());
            default -> Optional.empty();
        };
    }
    
    private boolean checkCommandAvailable(String command) {
        try {
            ProcessBuilder pb = new ProcessBuilder("command", "-v", command);
            Process process = pb.start();
            return process.waitFor() == 0;
        } catch (Exception e) {
            return false;
        }
    }
    
    private String getFileExtension() {
        return switch (fileType) {
            case XML -> ".xml";
            case JSON -> ".json";
            case YAML, ANSIBLE_YAML -> ".yml";
            case TOML -> ".toml";
            case MARKDOWN -> ".md";
            case INI -> ".ini";
            case CFG -> ".cfg";
            case JINJA2 -> ".j2";
            case PYTHON -> ".py";
            case PERL -> ".pl";
            case RUBY -> ".rb";
            case LUA -> ".lua";
            case SHELL -> ".sh";
            case HTML -> ".html";
            case CSS -> ".css";
            case JAVASCRIPT -> ".js";
            case JAVA -> ".java";
            case GO -> ".go";
            case RUST -> ".rs";
            case SQL -> ".sql";
            case DOCKERFILE -> ".dockerfile";
            case TERRAFORM -> ".tf";
            case PUPPET -> ".pp";
            case CFENGINE3 -> ".cf";
            default -> ".txt";
        };
    }
    
    private void updateTitle() {
        String title = getText();
        if (title.endsWith(" *")) {
            title = title.substring(0, title.length() - 2);
        }
        if (isModified) {
            setText(title + " *");
        } else {
            setText(title);
        }
    }
    
    private FileType detectFileType(String filename) {
        String lower = filename.toLowerCase();
        
        if (lower.endsWith(".xml")) return FileType.XML;
        if (lower.endsWith(".json")) return FileType.JSON;
        if (lower.endsWith(".yml") || lower.endsWith(".yaml")) {
            // Check if it's an Ansible file (playbook, role, task, handler, etc.)
            if (lower.contains("playbook") || lower.contains("ansible") 
                    || lower.contains("tasks") || lower.contains("handlers") 
                    || lower.contains("roles") || lower.contains("vars")
                    || lower.contains("defaults") || lower.contains("inventory")) {
                return FileType.ANSIBLE_YAML;
            }
            return FileType.YAML;
        }
        if (lower.endsWith(".toml")) return FileType.TOML;
        if (lower.endsWith(".md") || lower.endsWith(".markdown")) return FileType.MARKDOWN;
        if (lower.endsWith(".ini")) return FileType.INI;
        if (lower.endsWith(".cfg") || lower.endsWith(".conf")) return FileType.CFG;
        if (lower.endsWith(".j2") || lower.endsWith(".jinja") || lower.endsWith(".jinja2")) return FileType.JINJA2;
        if (lower.endsWith(".py") || lower.endsWith(".pyw")) return FileType.PYTHON;
        if (lower.endsWith(".pl") || lower.endsWith(".pm") || lower.endsWith(".perl")) return FileType.PERL;
        if (lower.endsWith(".rb") || lower.endsWith(".rake") || lower.endsWith(".gemspec")) return FileType.RUBY;
        if (lower.endsWith(".lua")) return FileType.LUA;
        if (lower.endsWith(".sh") || lower.endsWith(".bash") || lower.endsWith(".zsh") || lower.endsWith(".ksh") || lower.endsWith(".fish")) return FileType.SHELL;
        if (lower.endsWith(".html") || lower.endsWith(".htm") || lower.endsWith(".xhtml")) return FileType.HTML;
        if (lower.endsWith(".css") || lower.endsWith(".scss") || lower.endsWith(".less")) return FileType.CSS;
        if (lower.endsWith(".js") || lower.endsWith(".mjs") || lower.endsWith(".ts") || lower.endsWith(".tsx") || lower.endsWith(".jsx")) return FileType.JAVASCRIPT;
        if (lower.endsWith(".java")) return FileType.JAVA;
        if (lower.endsWith(".go")) return FileType.GO;
        if (lower.endsWith(".rs")) return FileType.RUST;
        if (lower.endsWith(".sql")) return FileType.SQL;
        if (lower.equals("dockerfile") || lower.endsWith(".dockerfile")) return FileType.DOCKERFILE;
        if (lower.endsWith(".tf") || lower.endsWith(".tfvars")) return FileType.TERRAFORM;
        if (lower.endsWith(".pp")) return FileType.PUPPET;
        if (lower.endsWith(".cf")) return FileType.CFENGINE3;
        
        return FileType.PLAIN_TEXT;
    }
    
    // Syntax highlighting colors (inline CSS)
    private static final String STYLE_XML_ELEMENT = "-fx-fill: #0000cc; -fx-font-weight: bold;";
    private static final String STYLE_STRING = "-fx-fill: #008800;";
    private static final String STYLE_NUMBER = "-fx-fill: #0066cc;";
    private static final String STYLE_BOOLEAN = "-fx-fill: #cc00cc; -fx-font-weight: bold;";
    private static final String STYLE_BRACE = "-fx-fill: #cc6600; -fx-font-weight: bold;";
    private static final String STYLE_PUNCTUATION = "-fx-fill: #666666;";
    private static final String STYLE_KEY = "-fx-fill: #cc0000; -fx-font-weight: bold;";
    private static final String STYLE_SECTION = "-fx-fill: #9900cc; -fx-font-weight: bold;";
    private static final String STYLE_HEADER = "-fx-fill: #0066cc; -fx-font-weight: bold;";
    private static final String STYLE_BOLD = "-fx-font-weight: bold;";
    private static final String STYLE_ITALIC = "-fx-font-style: italic;";
    private static final String STYLE_CODE = "-fx-fill: #cc0066;";
    private static final String STYLE_LINK = "-fx-fill: #0066cc; -fx-underline: true;";
    private static final String STYLE_LIST = "-fx-fill: #cc6600;";
    private static final String STYLE_JINJA = "-fx-fill: #9900cc;";
    private static final String STYLE_COMMENT = "-fx-fill: #888888; -fx-font-style: italic;";
    private static final String STYLE_KEYWORD = "-fx-fill: #7700bb; -fx-font-weight: bold;";
    private static final String STYLE_BUILTIN = "-fx-fill: #0077aa;";
    private static final String STYLE_DECORATOR = "-fx-fill: #aa5500;";
    private static final String STYLE_VARIABLE = "-fx-fill: #bb0066;";
    private static final String STYLE_OPERATOR = "-fx-fill: #444444; -fx-font-weight: bold;";
    private static final String STYLE_FUNCTION = "-fx-fill: #0055aa;";
    
    private String fileTypeToLanguage(FileType type) {
        if (type == null) {
            return "plain";
        }
        return switch (type) {
            case PLAIN_TEXT -> "plain";
            case XML -> "xml";
            case JSON -> "json";
            case YAML, ANSIBLE_YAML -> "yaml";
            case TOML -> "toml";
            case MARKDOWN -> "markdown";
            case INI, CFG -> "ini";
            case JINJA2 -> "jinja2";
            case PYTHON -> "python";
            case PERL -> "perl";
            case RUBY -> "ruby";
            case LUA -> "lua";
            case SHELL -> "shell";
            case HTML -> "html";
            case CSS -> "css";
            case JAVASCRIPT -> "javascript";
            case JAVA -> "java";
            case GO -> "go";
            case RUST -> "rust";
            case SQL -> "sql";
            case DOCKERFILE -> "dockerfile";
            case TERRAFORM -> "terraform";
            case PUPPET -> "puppet";
            case CFENGINE3 -> "cfengine3";
        };
    }

    private void showError(String title, String message) {
        Platform.runLater(() -> {
            Alert alert = new Alert(Alert.AlertType.ERROR);
            alert.setTitle(title);
            alert.setHeaderText(null);
            alert.setContentText(message);
            alert.showAndWait();
        });
    }
    
    private void showInfo(String title, String message) {
        Platform.runLater(() -> {
            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            alert.setTitle(title);
            alert.setHeaderText(null);
            alert.setContentText(message);
            alert.showAndWait();
        });
    }
    
    public boolean isModified() {
        return isModified;
    }
    
    public String getFilePath() {
        return isRemoteFile ? remotePath : localPath.toString();
    }
    
    public boolean isRemote() {
        return isRemoteFile;
    }
    
    /**
     * Creates a SessionState for saving this editor tab.
     */
    public SessionState createSessionState() {
        SessionState state = new SessionState();
        state.setTabType(SessionState.TabType.FILE_EDITOR);
        state.setEditorFilePath(isRemoteFile ? remotePath : localPath.toString());
        state.setEditorIsRemote(isRemoteFile);
        state.setEditorFileType(fileType.name());
        state.setTabTitle(getText());
        
        if (isRemoteFile && sftpSession != null) {
            // Store connection info
            state.setConnectionId(null); // Will be set by caller if needed
        }
        
        return state;
    }
    
    /**
     * Sets the connection ID for this editor tab (used during project save).
     */
    public void setConnectionIdForState(SessionState state, String connectionId) {
        if (state != null && isRemoteFile) {
            state.setConnectionId(connectionId);
        }
    }
    
    public SFTPSession getSftpSession() {
        return sftpSession;
    }
    
    /**
     * Inserts text at the current cursor position in the code editor.
     * Used by snippet management to insert code snippets.
     */
    public void insertTextAtCursor(String text) {
        insertTextAtCursor(text, -1);
    }

    /**
     * Inserts text at the current cursor position and, when {@code caretOffset} is not negative,
     * moves the caret to that offset within the inserted text (a snippet's {@code ${cursor}}).
     */
    public void insertTextAtCursor(String text, int caretOffset) {
        if (text == null || text.isEmpty()) return;
        int caretPos = codeArea.getCaretPosition();
        codeArea.insertText(caretPos, text);
        if (caretOffset >= 0) {
            codeArea.moveTo(caretPos + Math.min(caretOffset, text.length()));
        }
    }
}
