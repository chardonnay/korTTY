package de.kortty.ui;

import de.kortty.core.GlobalSettingsManager;
import de.kortty.core.TerminalRecordingExportFormat;
import de.kortty.core.TerminalRecordingExportOptions;
import de.kortty.core.TerminalRecordingReplayFrame;
import de.kortty.core.TerminalRecordingReplayTimeline;
import de.kortty.core.TerminalRecordingRuntimeState;
import de.kortty.core.TerminalRecordingService;
import de.kortty.core.SessionJournalExportProtection;
import de.kortty.core.SessionJournalExportProtection.Protection;
import de.kortty.model.StoredCredential;
import de.kortty.model.GPGKey;
import de.kortty.KorTTYApplication;
import de.kortty.core.TerminalRecordingService.ReplayMetadata;
import de.kortty.core.TerminalRecordingService.ReplaySection;
import javafx.scene.control.TextArea;
import de.kortty.core.TerminalRecordingService.ExportProgress;
import de.kortty.core.TerminalRecordingTimeJumpParser;
import de.kortty.core.TerminalRecordingTimeRange;
import de.kortty.model.GlobalSettings;
import de.kortty.model.TerminalRecordingScope;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.OptionalDouble;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TitledPane;
import javafx.scene.control.Tooltip;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputDialog;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.SVGPath;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.stage.Modality;

public class TerminalRecordingManagerDialog extends ThemeAwareDialog<Void> {

    private static final String ICON_BROWSE =
        "M10 4l2 2h8c.55 0 1 .45 1 1v11c0 .55-.45 1-1 1H4c-.55 0-1-.45-1-1V5c0-.55.45-1 1-1h6z";
    private static final String ICON_CHECK =
        "M9 16.2l-3.5-3.5L4 14.2 9 19 20 8l-1.5-1.5z";
    private static final String ICON_REFRESH =
        "M17.65 6.35C16.2 4.9 14.21 4 12 4c-4.42 0-8 3.58-8 8s3.58 8 8 8c3.73 0 6.84-2.55 7.73-6h-2.08c-.82 2.33-3.04 4-5.65 4-3.31 0-6-2.69-6-6s2.69-6 6-6c1.66 0 3.14.69 4.22 1.78L13 11h8V3z";
    private static final String ICON_PLAY =
        "M8 5v14l11-7z";
    private static final String ICON_RENAME =
        "M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04c.39-.39.39-1.02 0-1.41l-2.34-2.34c-.39-.39-1.02-.39-1.41 0l-1.83 1.83 3.75 3.75z";
    private static final String ICON_DELETE =
        "M6 19c0 1.1.9 2 2 2h8c1.1 0 2-.9 2-2V7H6v12zM8 9h8v10H8V9zm7.5-5l-1-1h-5l-1 1H5v2h14V4z";
    private static final String ICON_EXPORT =
        "M14 3h7v7h-2V6.41l-9.29 9.3-1.42-1.42 9.3-9.29H14V3zM5 5h7v2H7v10h10v-5h2v7H5z";
    private static final String ICON_SAVE =
        "M17 3H5c-1.11 0-2 .9-2 2v14c0 1.1.89 2 2 2h14c1.1 0 2-.9 2-2V7l-4-4zM12 19c-1.66 0-3-1.34-3-3s1.34-3 3-3 3 1.34 3 3-1.34 3-3 3zM15 9H5V5h10z";

    private final GlobalSettingsManager settingsManager;
    private final TerminalRecordingService recordingService;
    private final GlobalSettings settings;
    private final CheckBox recordingEnabledCheck = new CheckBox(I18n.get("recording.manager.enabled"));
    private final TextField storagePathField = new TextField();
    private final ComboBox<TerminalRecordingScope> scopeCombo = new ComboBox<>();
    private final CheckBox captureColorsCheck = new CheckBox(I18n.get("recording.manager.captureColors"));
    private final CheckBox autoPauseCheck = new CheckBox(I18n.get("recording.manager.autoPause"));
    private final Spinner<Integer> idleSecondsSpinner = new Spinner<>(1, 3600, 20);
    private final TextField ffmpegPathField = new TextField();
    private final Label ffmpegStatusLabel = new Label();
    private final ListView<Path> replayList = new ListView<>();
    private final java.util.Map<Path, ReplayMetadata> metadata = new java.util.HashMap<>();
    private final TextField recordingSearch = new TextField();
    private List<Path> allRecordings = List.of();
    private final Button metadataButton = new Button(I18n.get("recording.manager.metadata"));
    private final Button viewButton = new Button(I18n.get("recording.manager.view"));
    private final Button renameButton = new Button(I18n.get("recording.manager.rename"));
    private final Button deleteButton = new Button(I18n.get("recording.manager.delete"));
    private final Button exportButton = new Button(I18n.get("recording.manager.export"));
    private final StackPane preview = new StackPane();
    private final Label previewTitle = new Label(I18n.get("theme.previewSample"));
    private Task<List<TerminalRecordingReplayFrame>> previewTask;
    private TerminalRecordingReplayPane player;
    private boolean openViewerWhenReady;
    private final javafx.beans.property.BooleanProperty skipPauses = new javafx.beans.property.SimpleBooleanProperty();
    private boolean exporting;

    public TerminalRecordingManagerDialog(
        GlobalSettingsManager settingsManager,
        TerminalRecordingService recordingService) {
        this.settingsManager = settingsManager;
        this.recordingService = recordingService;
        this.settings = settingsManager.getSettings();
        skipPauses.set(settings.isTerminalRecordingSkipPauses());
        skipPauses.addListener((obs, previous, enabled) -> {
            if (settings.isTerminalRecordingSkipPauses() == enabled) {
                return;
            }
            settings.setTerminalRecordingSkipPauses(enabled);
            try {
                settingsManager.save();
            } catch (Exception failure) {
                settings.setTerminalRecordingSkipPauses(previous);
                skipPauses.set(previous);
                showError(I18n.get("recording.manager.saveFailed", failure.getMessage()));
            }
        });

        setTitle(I18n.get("recording.manager.title"));
        setHeaderText(I18n.get("recording.manager.header"));
        setResizable(true);
        initModality(Modality.NONE);
        buildUi();
        loadSettingsIntoControls();
        refreshRecordings();
        refreshFfmpegStatus();
    }

    private void buildUi() {
        storagePathField.setPrefColumnCount(36);
        ffmpegPathField.setPrefColumnCount(36);
        idleSecondsSpinner.setEditable(true);
        scopeCombo.getItems().addAll(TerminalRecordingScope.ACTIVE_SPLIT, TerminalRecordingScope.WHOLE_TAB);

        Button browseStorage = new Button(I18n.get("recording.manager.browse"));
        browseStorage.setOnAction(event -> chooseRecordingDirectory());
        Button checkFfmpeg = new Button(I18n.get("recording.manager.checkFfmpeg"));
        checkFfmpeg.setOnAction(event -> refreshFfmpegStatus());
        Button refreshButton = new Button(I18n.get("recording.manager.refresh"));
        refreshButton.setOnAction(event -> refreshRecordings());
        setButtonIcon(browseStorage, ICON_BROWSE);
        setButtonIcon(checkFfmpeg, ICON_CHECK);
        setButtonIcon(refreshButton, ICON_REFRESH);
        setButtonIcon(viewButton, ICON_PLAY);
        setButtonIcon(renameButton, ICON_RENAME);
        setButtonIcon(deleteButton, ICON_DELETE);
        setButtonIcon(exportButton, ICON_EXPORT);
        metadataButton.setOnAction(event -> editMetadata());
        viewButton.setOnAction(event -> viewSelectedReplay());
        renameButton.setOnAction(event -> renameSelectedReplay());
        deleteButton.setOnAction(event -> deleteSelectedReplay());
        exportButton.setOnAction(event -> exportSelectedReplay());
        replayList.getSelectionModel().selectedItemProperty().addListener((obs, old, selected) -> {
            loadPreview(selected);
            updateActionButtons();
        });
        replayList.setCellFactory(list -> new ListCell<>() {
            {
                setOnMouseClicked(event -> {
                    if (!isEmpty() && event.getButton() == javafx.scene.input.MouseButton.PRIMARY
                            && event.getClickCount() == 2) {
                        viewSelectedReplay();
                        event.consume();
                    }
                });
            }

            @Override
            protected void updateItem(Path path, boolean empty) {
                super.updateItem(path, empty);
                setText(empty || path == null ? null : stripReplayExtension(path.getFileName().toString()));
                if (empty || path == null) {
                    setTooltip(null);
                    return;
                }
                ReplayMetadata data = metadata.get(path);
                if (data != null && !data.categories().isEmpty()) {
                    setText(getText() + "\n" + String.join(" · ", data.categories()));
                }
                setTooltip(new Tooltip(data == null || data.notes().isBlank()
                    ? path.toString() : path + "\n" + data.notes()));
            }
        });
        addEventHandler(javafx.scene.control.DialogEvent.DIALOG_HIDDEN, event -> clearPreview());

        GridPane form = new GridPane();
        form.setHgap(10);
        form.setVgap(10);
        form.setPadding(new Insets(12));
        int row = 0;
        form.add(recordingEnabledCheck, 1, row++);
        form.add(new Label(I18n.get("recording.manager.storagePath")), 0, row);
        HBox pathBox = new HBox(8, storagePathField, browseStorage);
        HBox.setHgrow(storagePathField, Priority.ALWAYS);
        form.add(pathBox, 1, row++);
        form.add(new Label(I18n.get("recording.manager.defaultScope")), 0, row);
        form.add(scopeCombo, 1, row++);
        form.add(captureColorsCheck, 1, row++);
        form.add(autoPauseCheck, 1, row++);
        form.add(new Label(I18n.get("recording.manager.idleSeconds")), 0, row);
        form.add(idleSecondsSpinner, 1, row++);
        form.add(new Label(I18n.get("recording.manager.ffmpegPath")), 0, row);
        HBox ffmpegBox = new HBox(8, ffmpegPathField, checkFfmpeg);
        HBox.setHgrow(ffmpegPathField, Priority.ALWAYS);
        form.add(ffmpegBox, 1, row++);
        form.add(ffmpegStatusLabel, 1, row);

        GridPane.setHgrow(pathBox, Priority.ALWAYS);
        ScrollPane options = new ScrollPane(form);
        options.setFitToWidth(true);
        options.setPrefViewportHeight(235);
        TitledPane preferences = new TitledPane(I18n.get("settings.title"), options);
        preferences.setAnimated(false);
        preferences.setExpanded(false);

        recordingSearch.setPromptText(I18n.get("recording.manager.search"));
        recordingSearch.setAccessibleText(recordingSearch.getPromptText());
        recordingSearch.textProperty().addListener(obs -> filterRecordings(selectedReplayFile()));
        recordingSearch.setOnKeyPressed(event -> {
            if (event.getCode() == javafx.scene.input.KeyCode.ESCAPE && !recordingSearch.getText().isEmpty()) {
                recordingSearch.clear();
                event.consume();
            }
        });
        VBox recordings = new VBox(8, new Label(I18n.get("recording.manager.recordings")), recordingSearch, replayList);
        VBox.setVgrow(replayList, Priority.ALWAYS);
        recordings.setPadding(new Insets(8));
        recordings.setMinWidth(165);
        previewTitle.setMaxWidth(Double.MAX_VALUE);
        VBox viewer = new VBox(8, previewTitle, preview);
        VBox.setVgrow(preview, Priority.ALWAYS);
        viewer.setPadding(new Insets(8));
        viewer.setMinWidth(340);
        SplitPane split = new SplitPane(recordings, viewer);
        split.setDividerPositions(0.32);
        VBox.setVgrow(split, Priority.ALWAYS);
        FlowPane replayActions = new FlowPane(8, 6, refreshButton, viewButton, metadataButton, renameButton, deleteButton, exportButton);
        VBox content = new VBox(10, preferences, split, replayActions);
        content.setPadding(new Insets(8));
        getDialogPane().setContent(content);
        getDialogPane().setPrefWidth(1100);
        getDialogPane().setPrefHeight(720);

        ButtonType saveButtonType = new ButtonType(I18n.get("recording.manager.save"), ButtonBar.ButtonData.OK_DONE);
        getDialogPane().getButtonTypes().addAll(saveButtonType, ButtonType.CLOSE);
        Button saveButton = (Button) getDialogPane().lookupButton(saveButtonType);
        setButtonIcon(saveButton, ICON_SAVE);
        saveButton.addEventFilter(javafx.event.ActionEvent.ACTION, event -> {
            if (!saveSettings()) {
                event.consume();
            }
        });
        setResultConverter(button -> null);
    }

    private void loadSettingsIntoControls() {
        recordingEnabledCheck.setSelected(TerminalRecordingRuntimeState.isSessionRecordingEnabled());
        storagePathField.setText(settings.getTerminalRecordingStoragePath() != null
            ? settings.getTerminalRecordingStoragePath()
            : TerminalRecordingService.resolveRecordingDirectory(settings).toString());
        scopeCombo.setValue(settings.getTerminalRecordingDefaultScope());
        captureColorsCheck.setSelected(settings.isTerminalRecordingCaptureColorsEnabled());
        autoPauseCheck.setSelected(settings.isTerminalRecordingAutoPauseEnabled());
        idleSecondsSpinner.getValueFactory().setValue(settings.getTerminalRecordingIdlePauseSeconds());
        ffmpegPathField.setText(settings.getTerminalRecordingFfmpegPath() != null
            ? settings.getTerminalRecordingFfmpegPath()
            : "");
    }

    private boolean saveSettings() {
        try {
            TerminalRecordingRuntimeState.setSessionRecordingEnabled(recordingEnabledCheck.isSelected());
            settings.setTerminalRecordingStoragePath(storagePathField.getText());
            settings.setTerminalRecordingDefaultScope(scopeCombo.getValue());
            settings.setTerminalRecordingCaptureColorsEnabled(captureColorsCheck.isSelected());
            settings.setTerminalRecordingAutoPauseEnabled(autoPauseCheck.isSelected());
            settings.setTerminalRecordingIdlePauseSeconds(idleSecondsSpinner.getValue());
            settings.setTerminalRecordingFfmpegPath(ffmpegPathField.getText());
            settingsManager.save();
            refreshRecordings();
            refreshFfmpegStatus();
            return true;
        } catch (Exception e) {
            showError(I18n.get("recording.manager.saveFailed", e.getMessage()));
            return false;
        }
    }

    private void chooseRecordingDirectory() {
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle(I18n.get("recording.manager.chooseDirectory"));
        java.io.File selected = chooser.showDialog(getDialogPane().getScene().getWindow());
        if (selected != null) {
            storagePathField.setText(selected.toPath().toString());
        }
    }

    private void refreshRecordings() {
        try {
            List<Path> files = recordingService.listReplayFiles(settings);
            Path selected = selectedReplayFile();
            replayList.getSelectionModel().clearSelection();
            metadata.clear();
            for (Path file : files) {
                try {
                    metadata.put(file, recordingService.readMetadata(file));
                } catch (IOException ignored) {
                    // Retry on edit and report the error before allowing changes.
                }
            }
            allRecordings = files;
            filterRecordings(selected);
        } catch (IOException e) {
            showError(I18n.get("recording.manager.refreshFailed", e.getMessage()));
        }
    }

    private void filterRecordings(Path selected) {
        String query = recordingSearch.getText().strip().toLowerCase(java.util.Locale.ROOT);
        List<Path> files = query.isEmpty() ? allRecordings : allRecordings.stream()
            .filter(file -> matchesRecording(file, metadata.get(file), query))
            .toList();
        if (!files.equals(replayList.getItems())) {
            replayList.getItems().setAll(files);
            if (!files.isEmpty()) {
                replayList.getSelectionModel().select(selected != null && files.contains(selected) ? selected : files.getFirst());
            }
        } else if (selectedReplayFile() == null && !files.isEmpty()) {
            replayList.getSelectionModel().select(selected != null && files.contains(selected) ? selected : files.getFirst());
        }
        updateActionButtons();
    }

    static boolean matchesRecording(Path file, ReplayMetadata data, String query) {
        if (file.getFileName().toString().toLowerCase(java.util.Locale.ROOT).contains(query)) {
            return true;
        }
        return data != null && (data.notes().toLowerCase(java.util.Locale.ROOT).contains(query)
            || data.categories().stream().anyMatch(name -> name.toLowerCase(java.util.Locale.ROOT).contains(query)));
    }

    private void refreshFfmpegStatus() {
        boolean available = recordingService.isFfmpegAvailable(ffmpegPathField.getText());

        ffmpegStatusLabel.setText(available
            ? I18n.get("recording.manager.ffmpeg.available")
            : I18n.get("recording.manager.ffmpeg.missing"));
        updateActionButtons();
    }

    private void updateActionButtons() {
        boolean hasSelection = replayList.getSelectionModel().getSelectedItem() != null;
        metadataButton.setDisable(!hasSelection);
        viewButton.setDisable(!hasSelection || openViewerWhenReady);
        renameButton.setDisable(!hasSelection);
        deleteButton.setDisable(!hasSelection);
        exportButton.setDisable(exporting || !hasSelection);
    }

    private void clearPreview() {
        openViewerWhenReady = false;
        if (previewTask != null) {
            previewTask.cancel();
            previewTask = null;
        }
        if (player != null) {
            player.pausePlayback();
            player = null;
        }
        preview.getChildren().clear();
        previewTitle.setText(I18n.get("theme.previewSample"));
    }

    private void loadPreview(Path replayFile) {
        clearPreview();
        if (replayFile == null) {
            return;
        }
        previewTitle.setText(I18n.get("theme.previewSample") + " · " + replayFile.getFileName());
        preview.getChildren().setAll(new Label(I18n.get("filebrowser.loading")));
        Task<List<TerminalRecordingReplayFrame>> task = new Task<>() {
            @Override
            protected List<TerminalRecordingReplayFrame> call() throws Exception {
                return recordingService.loadReplayFrames(replayFile);
            }
        };
        previewTask = task;
        task.setOnSucceeded(event -> {
            if (task != previewTask) {
                return;
            }
            player = new TerminalRecordingReplayPane(task.getValue(), true, skipPauses);
            VBox playback = new VBox(6, player);
            VBox.setVgrow(player, Priority.ALWAYS);
            ReplayMetadata info = metadata.get(replayFile);
            if (info != null && !task.getValue().isEmpty()) {
                double duration = new TerminalRecordingReplayTimeline(task.getValue()).totalDurationSeconds();
                playback.getChildren().add(sectionEditor(replayFile, duration, player, info));
            }
            preview.getChildren().setAll(playback);
            if (openViewerWhenReady) {
                viewSelectedReplay();
            }
        });
        task.setOnFailed(event -> {
            if (task != previewTask) {
                return;
            }
            previewTask = null;
            openViewerWhenReady = false;
            updateActionButtons();
            Label error = new Label(I18n.get("recording.manager.viewFailed", task.getException().getMessage()));
            error.setWrapText(true);
            preview.getChildren().setAll(error);
        });
        Thread.ofVirtual().name("TerminalRecordingPreview").start(task);
    }

    private void viewSelectedReplay() {
        Path replayFile = selectedReplayFile();
        if (replayFile == null) {
            return;
        }
        if (player == null) {
            if (previewTask == null) {
                loadPreview(replayFile);
            }
            openViewerWhenReady = true;
            updateActionButtons();
            return;
        }
        openViewerWhenReady = false;
        updateActionButtons();
        player.pausePlayback();
        TerminalRecordingReplayDialog dialog = new TerminalRecordingReplayDialog(replayFile, previewTask.getValue(), skipPauses);
        dialog.initOwner(getDialogPane().getScene().getWindow());
        dialog.showAndWait();
    }

    private void renameSelectedReplay() {
        Path replayFile = selectedReplayFile();
        if (replayFile == null) {
            return;
        }
        TextInputDialog dialog = new TextInputDialog(stripReplayExtension(replayFile.getFileName().toString()));
        DialogThemeHelper.applyTheme(dialog);
        dialog.initOwner(getDialogPane().getScene().getWindow());
        dialog.setTitle(I18n.get("recording.manager.rename.title"));
        dialog.setHeaderText(I18n.get("recording.manager.rename.header"));
        dialog.setContentText(I18n.get("recording.manager.rename.content"));
        dialog.showAndWait().ifPresent(name -> {
            try {
                Path renamed = recordingService.renameReplayFile(replayFile, name);
                refreshRecordings();
                if (replayList.getItems().contains(renamed)) {
                    replayList.getSelectionModel().select(renamed);
                }
                showInfo(I18n.get("recording.manager.renameSuccess", renamed.getFileName()));
            } catch (IOException e) {
                showError(I18n.get("recording.manager.renameFailed", e.getMessage()));
            }
        });
    }

    private VBox categoryPicker(Path file, java.util.Set<String> selected) throws IOException {
        var names = new java.util.TreeSet<String>();
        names.addAll(recordingService.recordingCategories(file.toAbsolutePath().getParent()));
        metadata.values().forEach(item -> names.addAll(item.categories()));
        names.addAll(selected);
        TextField search = new TextField();
        search.setPromptText(I18n.get("recording.manager.categorySearch"));
        HBox.setHgrow(search, Priority.ALWAYS);
        Button add = new Button(I18n.get("dialog.add"));
        VBox rows = new VBox(5);
        rows.setPadding(new Insets(6));
        ScrollPane scroll = new ScrollPane(rows);
        scroll.setFitToWidth(true);
        scroll.setPrefViewportHeight(150);
        Label summary = new Label();
        summary.setWrapText(true);
        Runnable update = () -> summary.setText(String.join(" · ", selected));
        update.run();
        Runnable filter = () -> {
            String query = search.getText().strip();
            add.setDisable(query.isEmpty() || names.stream().anyMatch(query::equalsIgnoreCase));
            rows.getChildren().clear();
            for (String name : names) {
                if (!name.toLowerCase(java.util.Locale.ROOT).contains(query.toLowerCase(java.util.Locale.ROOT))) {
                    continue;
                }
                CheckBox check = new CheckBox(name);
                check.setSelected(selected.contains(name));
                check.setMaxWidth(Double.MAX_VALUE);
                HBox.setHgrow(check, Priority.ALWAYS);
                check.setOnAction(event -> {
                    if (check.isSelected()) {
                        selected.add(name);
                    } else {
                        selected.remove(name);
                    }
                    update.run();
                });
                Button remove = new Button(I18n.get("dialog.delete"));
                remove.setOnAction(event -> {
                    try {
                        recordingService.deleteCategory(settings, name);
                        names.remove(name);
                        selected.remove(name);
                        rows.getChildren().remove(remove.getParent());
                        update.run();
                        search.clear();
                    } catch (TerminalRecordingService.CategoryInUseException used) {
                        var info = new javafx.scene.control.Alert(javafx.scene.control.Alert.AlertType.INFORMATION);
                        DialogThemeHelper.applyTheme(info);
                        info.initOwner(search.getScene().getWindow());
                        info.setTitle(I18n.get("recording.manager.metadata"));
                        info.setHeaderText(I18n.get("recording.manager.categoryUsed", name));
                        TextArea files = new TextArea(String.join("\n", used.recordings().stream()
                            .map(path -> stripReplayExtension(path.getFileName().toString())).toList()));
                        files.setEditable(false);
                        files.setPrefRowCount(Math.min(10, used.recordings().size() + 1));
                        info.getDialogPane().setContent(files);
                        info.showAndWait();
                    } catch (IOException failure) {
                        showError(I18n.get("recording.manager.saveFailed", failure.getMessage()));
                    }
                });
                rows.getChildren().add(new HBox(8, check, remove));
            }
        };
        search.textProperty().addListener(obs -> filter.run());
        add.setOnAction(event -> {
            String name = search.getText().strip();
            names.add(name);
            selected.add(name);
            update.run();
            search.clear();
        });
        search.setOnAction(event -> add.fire());
        filter.run();
        return new VBox(6, new HBox(8, search, add), summary, scroll);
    }

    private void editMetadata() {
        Path file = selectedReplayFile();
        if (file == null) {
            return;
        }
        try {
            ReplayMetadata data = recordingService.readMetadata(file);
            ThemeAwareDialog<Void> editor = new ThemeAwareDialog<>();
            editor.initOwner(getDialogPane().getScene().getWindow());
            editor.setTitle(I18n.get("recording.manager.metadata"));
            editor.setHeaderText(stripReplayExtension(file.getFileName().toString()));
            editor.setResizable(true);
            var selected = new java.util.LinkedHashSet<>(data.categories());
            VBox categories = categoryPicker(file, selected);
            TextArea notes = new TextArea(data.notes());
            notes.setWrapText(true);
            notes.setPrefRowCount(8);
            VBox.setVgrow(notes, Priority.ALWAYS);
            VBox content = new VBox(8, new Label(I18n.get("recording.manager.categories")), categories,
                new Label(I18n.get("recording.manager.notes")), notes);
            content.setPadding(new Insets(10));
            editor.getDialogPane().setContent(content);
            ButtonType save = new ButtonType(I18n.get("dialog.save"), ButtonBar.ButtonData.OK_DONE);
            editor.getDialogPane().getButtonTypes().addAll(save, ButtonType.CANCEL);
            editor.getDialogPane().lookupButton(save).addEventFilter(javafx.event.ActionEvent.ACTION, event -> {
                ReplayMetadata updated = new ReplayMetadata(notes.getText(), List.copyOf(selected), data.sections());
                try {
                    recordingService.saveMetadata(file, updated);
                    metadata.put(file, updated);
                    filterRecordings(file);
                    replayList.refresh();
                } catch (IOException failure) {
                    event.consume();
                    showError(I18n.get("recording.manager.saveFailed", failure.getMessage()));
                }
            });
            editor.showAndWait();
        } catch (IOException failure) {
            showError(I18n.get("recording.manager.refreshFailed", failure.getMessage()));
        }
    }

    private void deleteSelectedReplay() {
        Path replayFile = selectedReplayFile();
        if (replayFile == null) {
            return;
        }
        javafx.scene.control.Alert alert =
            new javafx.scene.control.Alert(javafx.scene.control.Alert.AlertType.CONFIRMATION);
        DialogThemeHelper.applyTheme(alert);
        alert.initOwner(getDialogPane().getScene().getWindow());
        alert.setTitle(I18n.get("recording.manager.delete.title"));
        alert.setHeaderText(I18n.get("recording.manager.delete.header"));
        alert.setContentText(I18n.get("recording.manager.delete.content", replayFile.getFileName()));
        if (alert.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) {
            return;
        }
        try {
            recordingService.deleteReplayFile(replayFile);
            refreshRecordings();
            showInfo(I18n.get("recording.manager.deleteSuccess", replayFile.getFileName()));
        } catch (IOException e) {
            showError(I18n.get("recording.manager.deleteFailed", e.getMessage()));
        }
    }

    private void exportSelectedReplay() {
        Path replayFile = selectedReplayFile();
        if (replayFile == null) {
            return;
        }
        exporting = true;
        updateActionButtons();
        Task<List<TerminalRecordingReplayFrame>> task = new Task<>() {
            @Override
            protected List<TerminalRecordingReplayFrame> call() throws Exception {
                updateProgress(-1.0, 1.0);
                updateMessage(I18n.get("recording.manager.exportProgress.preparing"));
                return recordingService.loadReplayFrames(replayFile);
            }
        };
        Dialog<Void> progressDialog = createExportProgressDialog(task);
        task.setOnSucceeded(event -> {
            exporting = false;
            closeExportProgressDialog(progressDialog);
            updateActionButtons();
            continueExportSelectedReplay(replayFile, task.getValue());
        });
        task.setOnFailed(event -> {
            exporting = false;
            closeExportProgressDialog(progressDialog);
            updateActionButtons();
            Throwable failure = task.getException();
            showError(I18n.get("recording.manager.exportFailed", failure != null ? failure.getMessage() : ""));
        });
        task.setOnCancelled(event -> {
            exporting = false;
            closeExportProgressDialog(progressDialog);
            updateActionButtons();
        });
        Thread thread = new Thread(task, "TerminalRecordingExportLoad");
        thread.setDaemon(true);
        progressDialog.show();
        thread.start();
    }

    private void continueExportSelectedReplay(Path replayFile, List<TerminalRecordingReplayFrame> frames) {
        TerminalRecordingReplayTimeline timeline = new TerminalRecordingReplayTimeline(frames);
        ExportChoice choice = showExportOptionsDialog(
            replayFile, frames, timeline.totalDurationSeconds(),
            frames.stream().anyMatch(TerminalRecordingReplayFrame::hasColorData));
        if (choice == null) {
            return;
        }
        TerminalRecordingExportOptions options = choice.options();
        if (options.format() != TerminalRecordingExportFormat.HTML && !recordingService.isFfmpegAvailable(ffmpegPathField.getText())) {
            refreshFfmpegStatus();
            FileChooser chooser = new FileChooser();
            chooser.setTitle(I18n.get("recording.manager.chooseEncoder"));
            java.io.File executable = chooser.showOpenDialog(getDialogPane().getScene().getWindow());
            if (executable == null) {
                return;
            }
            ffmpegPathField.setText(executable.getAbsolutePath());
            refreshFfmpegStatus();
            if (!recordingService.isFfmpegAvailable(ffmpegPathField.getText())) {
                showError(I18n.get("recording.manager.ffmpeg.missing"));
                return;
            }
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle(I18n.get("recording.manager.export"));
        String plainName = exportFileName(replayFile, options.format());
        String extension = choice.key() != null ? "." + options.format().getExtension() + ".gpg"
            : choice.credential() != null ? ".zip" : "." + options.format().getExtension();
        chooser.setInitialFileName(stripReplayExtension(replayFile.getFileName().toString()) + extension);
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(
            options.format().getDisplayName() + " (*" + extension + ")", "*" + extension));
        java.io.File selected = chooser.showSaveDialog(getDialogPane().getScene().getWindow());
        if (selected == null) {
            return;
        }
        String ffmpegPath = ffmpegPathField.getText();
        exporting = true;
        updateActionButtons();
        Task<Path> task = new Task<>() {
            private final long startedAtNanos = System.nanoTime();

            @Override
            protected Path call() throws Exception {
                Path target = selected.toPath();
                if (!target.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(extension)) {
                    target = target.resolveSibling(target.getFileName() + extension);
                }
                Protection protection = choice.resolve();
                try {
                    if (!protection.usesPassword() && !protection.usesGpg()) {
                        return render(target);
                    }
                    Path work = java.nio.file.Files.createTempDirectory(target.toAbsolutePath().getParent(), ".kortty-export-");
                    Path encrypted = work.resolve("output" + extension);
                    try {
                        SessionJournalExportProtection.export(encrypted, false, plainName, protection,
                            (plain, ignored) -> {
                                try {
                                    return render(plain);
                                } catch (InterruptedException interrupted) {
                                    Thread.currentThread().interrupt();
                                    throw new java.io.InterruptedIOException();
                                }
                            }, SessionJournalExportProtection.SYSTEM_GPG);
                        if (isCancelled()) {
                            throw new java.io.InterruptedIOException();
                        }
                        return java.nio.file.Files.move(encrypted, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    } finally {
                        java.nio.file.Files.deleteIfExists(encrypted);
                        java.nio.file.Files.deleteIfExists(work);
                    }
                } finally {
                    protection.wipe();
                }
            }

            private Path render(Path output) throws IOException, InterruptedException {
                if (options.format() == TerminalRecordingExportFormat.HTML) {
                    return recordingService.exportHtml(replayFile, frames,
                        output, options,
                        progress -> updateProgress(progress.fraction(), 1.0));
                }
                return recordingService.exportReplay(
                    replayFile,
                    output,
                    ffmpegPath,
                    options,
                    progress -> {
                        updateProgress(progress.fraction(), 1.0);
                        updateMessage(exportProgressMessage(progress, startedAtNanos));
                    });
            }
        };
        Dialog<Void> progressDialog = createExportProgressDialog(task);
        task.setOnSucceeded(event -> {
            exporting = false;
            closeExportProgressDialog(progressDialog);
            updateActionButtons();
            showInfo(I18n.get("recording.manager.exportSuccess", task.getValue()));
        });
        task.setOnFailed(event -> {
            exporting = false;
            closeExportProgressDialog(progressDialog);
            updateActionButtons();
            Throwable failure = task.getException();
            showError(I18n.get("recording.manager.exportFailed", failure != null ? failure.getMessage() : ""));
        });
        task.setOnCancelled(event -> {
            exporting = false;
            closeExportProgressDialog(progressDialog);
            updateActionButtons();
        });
        Thread thread = new Thread(task, "TerminalRecordingExport");
        thread.setDaemon(true);
        progressDialog.show();
        thread.start();
    }

    private record ExportChoice(TerminalRecordingExportOptions options, StoredCredential credential, GPGKey key) {
        Protection resolve() throws Exception {
            if (key != null) {
                if (key.getKeyId() == null || key.getKeyId().isBlank()) {
                    throw new IOException(I18n.get("journal.export.protection.gpgKey"));
                }
                return Protection.gpg(key.getKeyId(), key.getPublicKeyPath());
            }
            if (credential == null) {
                return Protection.NONE;
            }
            var app = KorTTYApplication.getInstance();
            var current = app.getCredentialManager().findCredentialById(credential.getId()).orElseThrow();
            if (current.getPasswordType() != StoredCredential.PasswordType.STORED) {
                throw new IOException(I18n.get("recording.manager.savedPassword"));
            }
            String password = app.getCredentialManager().getPassword(current, app.getMasterPasswordManager().getMasterPassword());
            if (password == null || password.isEmpty()) {
                throw new IOException(I18n.get("recording.manager.savedPassword"));
            }
            return Protection.password(password.toCharArray());
        }
    }

    private ExportChoice showExportOptionsDialog(Path replayFile, List<TerminalRecordingReplayFrame> frames, double totalDurationSeconds, boolean hasColorData) {
        Dialog<ExportChoice> dialog = new ThemeAwareDialog<>();
        DialogThemeHelper.applyTheme(dialog);
        dialog.initOwner(getDialogPane().getScene().getWindow());
        dialog.setTitle(I18n.get("recording.manager.exportOptions.title"));
        dialog.setHeaderText(I18n.get("recording.manager.exportOptions.header"));

        ComboBox<TerminalRecordingExportFormat> exportFormatCombo = new ComboBox<>();
        exportFormatCombo.getItems().addAll(TerminalRecordingExportFormat.WEBM, TerminalRecordingExportFormat.MKV, TerminalRecordingExportFormat.HTML);
        exportFormatCombo.setValue(TerminalRecordingExportFormat.HTML);

        dialog.setResizable(true);
        var skip = new javafx.beans.property.SimpleBooleanProperty(skipPauses.get());
        TerminalRecordingReplayPane player = new TerminalRecordingReplayPane(frames, true, skip);
        dialog.setOnHidden(event -> player.pausePlayback());
        CheckBox allRangeCheck = new CheckBox(I18n.get("recording.manager.exportOptions.all"));
        allRangeCheck.setSelected(true);
        TextField startField = new TextField("0:00");
        TextField endField = new TextField(cutTime(totalDurationSeconds));
        startField.setPrefColumnCount(8);
        endField.setPrefColumnCount(8);
        var cut = new RecordingCutBar(totalDurationSeconds, player, startField, endField, allRangeCheck);

        CheckBox includeColorCheck = new CheckBox(I18n.get("recording.manager.exportOptions.includeColor"));
        includeColorCheck.setSelected(hasColorData);
        includeColorCheck.setDisable(!hasColorData);

        Label durationLabel = new Label(I18n.get(
            "recording.manager.exportOptions.duration",
            formatDuration((int) Math.round(totalDurationSeconds))));
        Label errorLabel = new Label();
        errorLabel.setWrapText(true);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(12));
        grid.addRow(0, new Label(I18n.get("recording.manager.exportOptions.format")), exportFormatCombo,
            includeColorCheck, durationLabel);
        grid.addRow(1, cut.start, startField, cut.end, endField, allRangeCheck);
        ReplayMetadata info = metadata.get(replayFile);
        if (info != null && !info.sections().isEmpty()) {
            ComboBox<ReplaySection> sections = sectionList(info);
            sections.setOnAction(event -> {
                if (sections.getValue() != null) {
                    cut.selectSection(sections.getValue(), player, startField, endField, allRangeCheck);
                }
            });
            grid.add(sections, 0, 2, 5, 1);
        }
        ComboBox<String> protection = new ComboBox<>();
        protection.getItems().addAll(I18n.get("journal.export.protection.none"),
            I18n.get("journal.export.protection.passwordZip"), I18n.get("journal.export.protection.gpg"));
        protection.getSelectionModel().selectFirst();
        ComboBox<String> saved = new ComboBox<>();
        saved.setMaxWidth(Double.MAX_VALUE);
        var app = KorTTYApplication.getInstance();
        List<StoredCredential> credentials = app == null || app.getCredentialManager() == null
                || app.getMasterPasswordManager() == null || app.getMasterPasswordManager().getMasterPassword() == null
            ? List.of() : app.getCredentialManager().getAllCredentials().stream()
                .filter(item -> item.getPasswordType() == StoredCredential.PasswordType.STORED
                    && item.getEncryptedPassword() != null && !item.getEncryptedPassword().isBlank()).toList();
        List<GPGKey> keys = app == null || app.getGpgKeyManager() == null ? List.of()
            : app.getGpgKeyManager().getAllKeys().stream()
                .filter(key -> key.getKeyId() != null && !key.getKeyId().isBlank()).toList();
        grid.add(new Label(I18n.get("journal.export.protection")), 0, 3);
        grid.add(protection, 1, 3, 2, 1);
        grid.add(saved, 3, 3, 2, 1);
        saved.setVisible(false);
        grid.add(errorLabel, 0, 4, 5, 1);

        ButtonType exportButtonType = new ButtonType(I18n.get("recording.manager.export"), ButtonBar.ButtonData.OK_DONE);
        VBox layout = new VBox(8, player, cut, grid);
        VBox.setVgrow(player, Priority.ALWAYS);
        layout.setPadding(new Insets(10));
        dialog.getDialogPane().setContent(layout);
        dialog.getDialogPane().setPrefSize(1000, 740);
        dialog.getDialogPane().getButtonTypes().addAll(exportButtonType, ButtonType.CANCEL);
        TerminalRecordingExportOptions[] selectedOptions = new TerminalRecordingExportOptions[1];
        Button exportDialogButton = (Button) dialog.getDialogPane().lookupButton(exportButtonType);
        setButtonIcon(exportDialogButton, ICON_EXPORT);
        protection.setOnAction(event -> {
            int mode = protection.getSelectionModel().getSelectedIndex();
            saved.setVisible(mode != 0);
            saved.getSelectionModel().clearSelection();
            saved.setValue(null);
            saved.getItems().clear();
            errorLabel.setText("");
            if (mode == 1) {
                saved.setPromptText(I18n.get("recording.manager.savedPassword"));
                credentials.forEach(item -> saved.getItems().add(item.getName() + " · " + item.getUsername()));
                if (credentials.isEmpty()) {
                    errorLabel.setText(I18n.get("recording.manager.savedPassword"));
                }
            } else if (mode == 2) {
                saved.setPromptText(I18n.get("journal.export.protection.gpgKey"));
                if (keys.isEmpty()) {
                    errorLabel.setText(I18n.get("journal.export.protection.gpgNoKeys"));
                } else if (!SessionJournalExportProtection.isGpgAvailable()) {
                    errorLabel.setText(I18n.get("journal.export.protection.gpgHint"));
                } else {
                    keys.forEach(key -> saved.getItems().add(key.getName() + " · " + key.getKeyId()));
                }
            }
        });
        exportDialogButton.disableProperty().bind(saved.visibleProperty()
            .and(saved.getSelectionModel().selectedIndexProperty().lessThan(0)));
        exportDialogButton.addEventFilter(javafx.event.ActionEvent.ACTION, event -> {
            TerminalRecordingExportOptions parsed = parseExportOptions(
                exportFormatCombo.getValue(),
                allRangeCheck.isSelected(),
                startField.getText(),
                endField.getText(),
                includeColorCheck.isSelected(),
                totalDurationSeconds,
                errorLabel);
            if (parsed == null) {
                event.consume();
                return;
            }
            selectedOptions[0] = new TerminalRecordingExportOptions(parsed.format(), parsed.timeRange(),
                parsed.includeColor(), skip.get());
        });
        dialog.setResultConverter(button -> {
            if (button != exportButtonType) {
                return null;
            }
            int index = saved.getSelectionModel().getSelectedIndex();
            return switch (protection.getSelectionModel().getSelectedIndex()) {
                case 0 -> new ExportChoice(selectedOptions[0], null, null);
                case 1 -> new ExportChoice(selectedOptions[0], credentials.get(index), null);
                case 2 -> new ExportChoice(selectedOptions[0], null, keys.get(index));
                default -> throw new IllegalStateException();
            };
        });
        return dialog.showAndWait().orElse(null);
    }

    private static ComboBox<ReplaySection> sectionList(ReplayMetadata data) {
        ComboBox<ReplaySection> list = new ComboBox<>();
        list.setPromptText(I18n.get("recording.manager.sections"));
        list.setMaxWidth(Double.MAX_VALUE);
        list.setConverter(new javafx.util.StringConverter<>() {
            @Override
            public String toString(ReplaySection item) {
                return item == null ? "" : cutTime(item.start()) + " – " + cutTime(item.end()) + "   " + item.text();
            }

            @Override
            public ReplaySection fromString(String value) {
                throw new UnsupportedOperationException();
            }
        });
        list.getItems().setAll(data.sections());
        return list;
    }

    private TitledPane sectionEditor(Path file, double total, TerminalRecordingReplayPane player, ReplayMetadata data) {
        ComboBox<ReplaySection> sections = sectionList(data);
        TextField text = new TextField();
        text.setPromptText(I18n.get("recording.manager.notes"));
        HBox.setHgrow(text, Priority.ALWAYS);
        TextField left = new TextField(cutTime(0));
        TextField right = new TextField(cutTime(total));
        left.setPrefColumnCount(8);
        right.setPrefColumnCount(8);
        CheckBox all = new CheckBox();
        RecordingCutBar cut = new RecordingCutBar(total, player, left, right, all);
        Button add = new Button(I18n.get("dialog.add"));
        Button save = new Button(I18n.get("dialog.save"));
        Button remove = new Button(I18n.get("dialog.delete"));
        save.disableProperty().bind(sections.valueProperty().isNull());
        remove.disableProperty().bind(sections.valueProperty().isNull());
        sections.setOnAction(event -> {
            ReplaySection current = sections.getValue();
            if (current != null) {
                text.setText(current.text());
                cut.selectSection(current, player, left, right, all);
            }
        });
        for (Button action : List.of(add, save, remove)) {
            action.setOnAction(event -> {
                try {
                    ReplayMetadata latest = recordingService.readMetadata(file);
                    var items = new java.util.ArrayList<>(latest.sections());
                    if (action != add && !items.remove(sections.getValue())) {
                        refreshRecordings();
                        return;
                    }
                    ReplaySection next = null;
                    if (action != remove) {
                        var begin = cutSeconds(left.getText(), total);
                        var finish = cutSeconds(right.getText(), total);
                        if (begin.isEmpty() || finish.isEmpty() || begin.getAsDouble() >= finish.getAsDouble()) {
                            showError(I18n.get("recording.manager.exportOptions.invalidRange", cutTime(total)));
                            return;
                        }
                        next = new ReplaySection(begin.getAsDouble(), finish.getAsDouble(), text.getText());
                        if (!items.contains(next)) {
                            items.add(next);
                        }
                    }
                    ReplayMetadata updated = new ReplayMetadata(latest.notes(), latest.categories(), items);
                    recordingService.saveMetadata(file, updated);
                    metadata.put(file, updated);
                    sections.getSelectionModel().clearSelection();
                    sections.getItems().setAll(updated.sections());
                    if (next != null) {
                        sections.setValue(next);
                    } else {
                        text.clear();
                        player.setCut(0, total, 0);
                        left.setText(cutTime(0));
                        right.setText(cutTime(total));
                        cut.from = 0;
                        cut.to = total;
                        cut.requestLayout();
                    }
                } catch (IOException failure) {
                    showError(I18n.get("recording.manager.saveFailed", failure.getMessage()));
                }
            });
        }
        VBox content = new VBox(6, sections, cut, new HBox(6, cut.start, left, cut.end, right),
            new HBox(6, text, add, save, remove));
        TitledPane pane = new TitledPane(I18n.get("recording.manager.sections"), content);
        pane.setExpanded(false);
        pane.setAnimated(false);
        pane.expandedProperty().addListener(obs -> {
            if (!pane.isExpanded()) {
                player.setCut(0, total, player.positionSeconds());
            } else {
                player.setCut(cut.from, cut.to, cut.from);
            }
        });
        return pane;
    }

    private static String cutTime(double seconds) {
        long millis = Math.round(seconds * 1000);
        return String.format(Locale.ROOT, "%d:%02d.%03d", millis / 60000, millis / 1000 % 60, millis % 1000);
    }

    private static OptionalDouble cutSeconds(String text, double total) {
        if (text.matches("[0-9]+:[0-5][0-9][.][0-9]{1,3}")) {
            String[] parts = text.split(":");
            double value = Double.parseDouble(parts[0]) * 60 + Double.parseDouble(parts[1]);
            return value <= total + 0.0005 ? OptionalDouble.of(Math.min(total, value)) : OptionalDouble.empty();
        }
        return TerminalRecordingTimeJumpParser.parseSeconds(text, total);
    }

    private static final class RecordingCutBar extends javafx.scene.layout.Pane {
        private final Button start = new Button(I18n.get("recording.manager.exportOptions.start"));
        private final Button end = new Button(I18n.get("recording.manager.exportOptions.end"));
        private final ProgressBar selection = new ProgressBar(1.0);
        private final double total;
        private double from;
        private double to;

        void selectSection(ReplaySection section, TerminalRecordingReplayPane player,
                           TextField left, TextField right, CheckBox all) {
            from = Math.min(section.start(), total);
            to = Math.min(section.end(), total);
            left.setText(cutTime(from));
            right.setText(cutTime(to));
            all.setSelected(false);
            player.setCut(from, to, from);
            requestLayout();
        }

        RecordingCutBar(double total, TerminalRecordingReplayPane player, TextField left, TextField right, CheckBox all) {
            this.total = total;
            to = total;
            setMinHeight(34);
            selection.setMinSize(0, 0);
            selection.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
            selection.setMouseTransparent(true);
            selection.setOpacity(0.65);
            Button low = new Button("▶");
            Button high = new Button("◀");
            low.setAccessibleText(start.getText());
            high.setAccessibleText(end.getText());
            getChildren().addAll(selection, low, high);
            java.util.function.BiConsumer<Boolean, Double> mark = (first, value) -> {
                if (first) {
                    from = Math.clamp(value, 0.0, Math.max(0, to - 0.001));
                } else {
                    to = Math.clamp(value, Math.min(total, from + 0.001), total);
                }
                left.setText(cutTime(from));
                right.setText(cutTime(to));
                all.setSelected(from == 0 && to == total);
                player.setCut(from, to, first ? from : Math.max(from, to - 0.000001));
                requestLayout();
            };
            for (Button handle : List.of(low, high)) {
                boolean first = handle == low;
                handle.setOnMouseDragged(event -> {
                    double x = sceneToLocal(event.getSceneX(), event.getSceneY()).getX();
                    mark.accept(first, total * (x - 26) / Math.max(1, getWidth() - 52));
                });
                handle.setOnKeyPressed(event -> {
                    if (event.getCode() == javafx.scene.input.KeyCode.LEFT
                            || event.getCode() == javafx.scene.input.KeyCode.RIGHT) {
                        double step = event.getCode() == javafx.scene.input.KeyCode.LEFT ? -0.1 : 0.1;
                        mark.accept(first, (first ? from : to) + step);
                        event.consume();
                    }
                });
            }
            start.setOnAction(event -> mark.accept(true, player.positionSeconds()));
            end.setOnAction(event -> mark.accept(false, player.positionSeconds()));
            all.setOnAction(event -> {
                if (all.isSelected()) {
                    from = 0;
                    mark.accept(false, total);
                    player.setCut(0, total, 0);
                }
            });
            for (TextField field : List.of(left, right)) {
                field.textProperty().addListener(obs -> all.setSelected(false));
                Runnable apply = () -> {
                    OptionalDouble begin = cutSeconds(left.getText(), total);
                    OptionalDouble finish = cutSeconds(right.getText(), total);
                    if (begin.isPresent() && finish.isPresent() && begin.getAsDouble() < finish.getAsDouble()) {
                        from = begin.getAsDouble();
                        to = finish.getAsDouble();
                        player.setCut(from, to, field == left ? from : Math.max(from, to - 0.000001));
                        requestLayout();
                    }
                };
                field.setOnAction(event -> {
                    apply.run();
                    event.consume();
                });
                field.focusedProperty().addListener((obs, old, focused) -> {
                    if (!focused) {
                        apply.run();
                    }
                });
            }
        }

        @Override
        protected void layoutChildren() {
            double scale = (getWidth() - 52) / Math.max(0.001, total);
            double x = 26 + from * scale;
            double y = 26 + to * scale;
            selection.resizeRelocate(x, 10, y - x, 12);
            getChildren().get(1).resizeRelocate(x - 26, 0, 26, 32);
            getChildren().get(2).resizeRelocate(y, 0, 26, 32);
        }
    }

    private static TerminalRecordingExportOptions parseExportOptions(
        TerminalRecordingExportFormat format,
        boolean allRange,
        String startText,
        String endText,
        boolean includeColor,
        double totalDurationSeconds,
        Label errorLabel) {
        TerminalRecordingTimeRange range = TerminalRecordingTimeRange.all();
        if (!allRange) {
            OptionalDouble start = cutSeconds(startText, totalDurationSeconds);
            OptionalDouble end = cutSeconds(endText, totalDurationSeconds);
            if (start.isEmpty() || end.isEmpty() || end.getAsDouble() <= start.getAsDouble()) {
                errorLabel.setText(I18n.get(
                    "recording.manager.exportOptions.invalidRange",
                    formatDuration((int) Math.round(totalDurationSeconds))));
                return null;
            }
            range = TerminalRecordingTimeRange.custom(start.getAsDouble(), end.getAsDouble());
        }
        return new TerminalRecordingExportOptions(format, range, includeColor);
    }

    private static String exportFileName(Path replayFile, TerminalRecordingExportFormat format) {
        String baseName = stripReplayExtension(replayFile.getFileName().toString());
        return baseName + "." + format.getExtension();
    }

    private Dialog<Void> createExportProgressDialog(Task<?> task) {
        Dialog<Void> dialog = new ThemeAwareDialog<>();
        DialogThemeHelper.applyTheme(dialog);
        dialog.initOwner(getDialogPane().getScene().getWindow());
        dialog.setTitle(I18n.get("recording.manager.exportProgress.title"));
        dialog.setHeaderText(I18n.get("recording.manager.exportProgress.header"));

        ProgressBar progressBar = new ProgressBar(0.0);
        progressBar.setMaxWidth(Double.MAX_VALUE);
        progressBar.progressProperty().bind(task.progressProperty());
        Label messageLabel = new Label(I18n.get("recording.manager.exportProgress.preparing"));
        task.messageProperty().addListener((obs, oldMessage, newMessage) -> {
            if (newMessage != null && !newMessage.isBlank()) {
                messageLabel.setText(newMessage);
            }
        });

        VBox content = new VBox(10, progressBar, messageLabel);
        content.setPadding(new Insets(8));
        dialog.getDialogPane().setPrefWidth(460);
        dialog.getDialogPane().setContent(content);
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CANCEL);
        Button cancelButton = (Button) dialog.getDialogPane().lookupButton(ButtonType.CANCEL);
        cancelButton.setVisible(false);
        cancelButton.setManaged(false);
        dialog.setOnCloseRequest(event -> {
            if (task.isRunning()) {
                event.consume();
            }
        });
        return dialog;
    }

    private void closeExportProgressDialog(Dialog<Void> dialog) {
        if (dialog != null && dialog.isShowing()) {
            dialog.setResult(null);
            dialog.close();
        }
    }

    private static String exportProgressMessage(ExportProgress progress, long startedAtNanos) {
        String phaseMessage = switch (progress.phase()) {
            case PREPARING -> I18n.get("recording.manager.exportProgress.preparing");
            case RENDERING -> I18n.get(
                "recording.manager.exportProgress.rendering",
                progress.current(),
                progress.total());
            case ENCODING -> I18n.get(
                "recording.manager.exportProgress.encoding",
                formatDuration(progress.current()),
                formatDuration(progress.total()));
            case FINALIZING -> I18n.get("recording.manager.exportProgress.finalizing");
        };
        return I18n.get(
            "recording.manager.exportProgress.message",
            phaseMessage,
            estimatedRemaining(startedAtNanos, progress.fraction()));
    }

    private static String estimatedRemaining(long startedAtNanos, double fraction) {
        if (!Double.isFinite(fraction) || fraction <= 0.01) {
            return I18n.get("recording.manager.exportProgress.remaining.calculating");
        }
        if (fraction >= 1.0) {
            return formatDuration(0);
        }
        double elapsedSeconds = (System.nanoTime() - startedAtNanos) / 1_000_000_000.0;
        double remainingSeconds = elapsedSeconds * ((1.0 - fraction) / fraction);
        return formatDuration((int) Math.max(0, Math.round(remainingSeconds)));
    }

    private static String formatDuration(int seconds) {
        int safeSeconds = Math.max(0, seconds);
        int hours = safeSeconds / 3600;
        int minutes = (safeSeconds % 3600) / 60;
        int remainingSeconds = safeSeconds % 60;
        if (hours > 0) {
            return String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, remainingSeconds);
        }
        return String.format(Locale.ROOT, "%d:%02d", minutes, remainingSeconds);
    }

    private Path selectedReplayFile() {
        return replayList.getSelectionModel().getSelectedItem();
    }

    private static String stripReplayExtension(String fileName) {
        String extension = TerminalRecordingService.replayExtension(fileName);
        return extension != null ? fileName.substring(0, fileName.length() - extension.length()) : fileName;
    }

    private static void setButtonIcon(Button button, String iconPath) {
        button.setGraphic(icon(button, iconPath));
        button.setGraphicTextGap(6);
    }

    private static Node icon(Labeled owner, String path) {
        SVGPath icon = new SVGPath();
        icon.setContent(path);
        // Follow the button's text colour: -fx-text-base-color only exists in Modena.
        icon.fillProperty().bind(owner.textFillProperty());
        icon.setScaleX(0.72);
        icon.setScaleY(0.72);
        return icon;
    }

    private void showError(String message) {
        Platform.runLater(() -> {
            javafx.scene.control.Alert alert = new javafx.scene.control.Alert(javafx.scene.control.Alert.AlertType.ERROR);
            DialogThemeHelper.applyTheme(alert);
            alert.initOwner(getDialogPane().getScene().getWindow());
            alert.setTitle(I18n.get("error.title"));
            alert.setHeaderText(I18n.get("recording.manager.error"));
            alert.setContentText(message);
            alert.showAndWait();
        });
    }

    private void showInfo(String message) {
        Platform.runLater(() -> {
            javafx.scene.control.Alert alert = new javafx.scene.control.Alert(javafx.scene.control.Alert.AlertType.INFORMATION);
            DialogThemeHelper.applyTheme(alert);
            alert.initOwner(getDialogPane().getScene().getWindow());
            alert.setTitle(I18n.get("recording.manager.title"));
            alert.setHeaderText(I18n.get("recording.manager.done"));
            alert.setContentText(message);
            alert.showAndWait();
        });
    }
}
