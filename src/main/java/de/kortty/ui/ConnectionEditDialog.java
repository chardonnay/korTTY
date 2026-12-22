package de.kortty.ui;

import de.kortty.model.AiProfile;
import de.kortty.model.AiSkill;
import de.kortty.model.AiSkillTarget;
import de.kortty.model.AuthMethod;
import de.kortty.model.ConnectionProtocol;

import de.kortty.model.ServerConnection;
import de.kortty.model.StoredCredential;
import de.kortty.model.SSHKey;
import de.kortty.core.ConnectionColorSupport;
import de.kortty.core.ConnectionSettingsSupport;
import de.kortty.core.CredentialManager;
import de.kortty.core.SSHKeyManager;
import de.kortty.core.ThemeManager;
import de.kortty.security.EncryptionService;
import de.kortty.model.ConnectionSettings;
import de.kortty.model.GlobalSettings;
import de.kortty.model.Theme;
import de.kortty.model.WindowGeometry;
import de.kortty.plugin.terminaleffects.TerminalEffectAnimationSpeed;
import com.sithtermfx.core.emulator.EmulationType;
import de.kortty.core.TerminalEmulationSupport;
import de.kortty.core.TerminalEncodingSupport;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.control.Alert;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.scene.paint.Color;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;

/**
 * Dialog for editing a single connection.
 */
public class ConnectionEditDialog extends ThemeAwareDialog<ServerConnection> {
    
    private static final Logger logger = LoggerFactory.getLogger(ConnectionEditDialog.class);
    
    private final ServerConnection connection;
    private final CredentialManager credentialManager;
    private final SSHKeyManager sshKeyManager;
    private final char[] masterPassword;
    private ComboBox<StoredCredential> savedCredentialsCombo;
    /** Fills the password field from the selected credential; external commands run off the FX thread. */
    private final CredentialPasswordResolver credentialPasswordResolver = new CredentialPasswordResolver();
    /** Set while the host filter rebuilds the credential list, so restoring the selection does not re-run its command. */
    private boolean refreshingCredentialCombo;
    private ComboBox<SSHKey> savedSSHKeysCombo;
    private ComboBox<AiProfileOption> aiProfileCombo;
    private ComboBox<AgentDesignUiSupport.Choice> aiAgentDesignCombo;
    private CheckBox aiAgentDisabledCheck;
    /** Whether the connection exists in the configuration; a new one has no memory file to edit yet. */
    private boolean savedConnection;
    private java.util.Map<String, javafx.beans.property.BooleanProperty> aiSkillChecksById;
    private java.util.List<String> unavailableAssignedAiSkillIds = java.util.List.of();

    private final TextField nameField;
    private final TextField hostField;
    private final Spinner<Integer> portSpinner;
    private final TelnetFormSupport telnetForm;
    private final ComboBox<ConnectionProtocol> protocolCombo;
    private final ComboBox<EmulationType> terminalEmulationCombo;
    /** Per-connection terminal encoding; the first entry (value null) uses the default. */
    private final ComboBox<EncodingChoice> encodingCombo;
    /** Shown beside the locked encoding picker for Mosh: a disabled control shows no tooltip. */
    private final Label encodingMoshHint;
    private final TextField usernameField;
    private final PasswordField passwordField;
    private final TextField groupField;
    private final TextField tagField;
    /** The OS symbol shown with the connection in the Connection Manager. */
    private final ComboBox<OsBadgeSupport.Resolved> osBadgePicker;
    private final ToggleGroup authMethodGroup;
    private final RadioButton passwordAuthRadio;
    private final RadioButton keyAuthRadio;
    private RadioButton temporaryKeyAuthRadio; // null when global setting "temporary SSH key" is disabled
    private final TextField keyPathField;
    private final Button browseKeyButton;
    private final PasswordField keyPassphraseField;
    private TextArea temporaryKeyArea;
    private Spinner<Integer> temporaryKeyExpirationSpinner;
    private CheckBox temporaryKeyPermanentCheck;

    // Local shell (LOCAL_SHELL protocol) controls — preset ids live in LocalShellPresetSupport.
    /** Resolved launch commands for optional Windows shells, or null when not on Windows / not installed. */
    private final String gitBashCommand = de.kortty.core.LocalShellTtyConnector.findWindowsGitBashCommand();
    private final String cygwinCommand = de.kortty.core.LocalShellTtyConnector.findWindowsCygwinCommand();
    private final String wslCommand = de.kortty.core.LocalShellTtyConnector.findWindowsWslCommand();
    private ComboBox<String> shellPresetCombo;
    private TextField customShellCommandField;
    private TextField shellWorkingDirField;
    /** Add shell integration automatically; see {@link LocalShellIntegrationOption}. */
    private CheckBox shellIntegrationAutoInjectCheck;
    private Label shellIntegrationAutoInjectHint;
    /** Port and line settings (SERIAL protocol only). */
    private SerialSettingsEditor serialEditor;
    
    // Connection-specific settings
    /** "Use the global terminal settings" vs "Own settings for this connection"; one is always selected. */
    private RadioButton useGlobalSettingsRadio;
    private RadioButton ownSettingsRadio;
    /** The own values shown before switching to the global settings, restored when switching back. */
    private ConnectionSettings ownSettingsDraft;
    private ComboBox<Theme> themeCombo;
    
    // Tunnel and Jump Server
    private CheckBox enableTunnelsCheck;
    /** Working copies of the connection's tunnels, written back on Save. */
    private javafx.collections.ObservableList<de.kortty.model.SSHTunnel> editedTunnels;
    private CheckBox enableJumpCheck;
    private TextField jumpHostField;
    private ListView<de.kortty.model.JumpServer> additionalJumpList;
    private Spinner<Integer> jumpPortSpinner;
    private TextField jumpUserField;
    private PasswordField jumpPasswordField;
    private PasswordField jumpKeyPassphraseField;
    private CheckBox clearJumpKeyPassphrase;
    private ComboBox<de.kortty.model.AuthMethod> jumpAuthCombo;
    private TextField jumpKeyPathField;
    private ComboBox<String> fontFamilyCombo;
    private Spinner<Integer> fontSizeSpinner;
    private ColorPicker foregroundColorPicker;
    private ColorPicker backgroundColorPicker;
    private CheckBox terminalColorsEnabledCheck;
    private CheckBox closeWithoutConfirmCheck;
    private CheckBox commandTimestampsCheck;
    /** "Terminal behavior" section: the keyword highlighting rule set of this connection's panes. */
    private ComboBox<HighlightConnectionSupport.Choice> highlightRuleSetCombo;
    private ComboBox<TerminalEffectUiSupport.Option> terminalEffectCombo;
    private TerminalEffectUiSupport.AnimationSpeedControls terminalEffectSpeedControls;
    /** "Terminal behavior" section: whether this connection's tabs get a color dot, and its color. */
    private CheckBox tabColorCheck;
    private ColorPicker tabColorPicker;
    /** "Terminal behavior" section: when this connection's pastes with line breaks ask. */
    private ComboBox<PasteConnectionSupport.ModeChoice> pasteWarningModeCombo;
    /** "Terminal behavior" section: whether this connection has its own pause after each pasted line, and which. */
    private CheckBox pasteLineDelayCheck;
    private Spinner<Integer> pasteLineDelaySpinner;
    /** "Session isolation" rows: how far this connection's sessions are isolated, strict mode, incognito. */
    private ComboBox<IsolationConnectionSupport.LevelChoice> isolationLevelCombo;
    private ComboBox<IsolationConnectionSupport.StrictChoice> strictModeCombo;
    private CheckBox incognitoCheck;
    private Label isolationHint;
    private de.kortty.isolation.IsolationLevel isolationDefaultLevel = de.kortty.isolation.IsolationLevel.DEFAULT;
    
    // Terminal Logging
    private CheckBox enableLoggingCheck;
    private TextField logFilePathField;
    private Spinner<Integer> maxFileSizeMBSpinner;
    private ComboBox<de.kortty.model.TerminalLogConfig.LogFormat> logFormatCombo;
    private CheckBox logUsernameCheck;
    private ComboBox<de.kortty.model.TerminalLogConfig.DirectoryMode> logDirectoryModeCombo;
    private CheckBox logCompressCheck;
    private CheckBox logRotateDailyCheck;
    private Spinner<Integer> logRetentionDaysSpinner;
    private Label logNamePreviewLabel;

    // Session Journal
    private CheckBox enableJournalCheck;
    private CheckBox journalCaptureInputCheck;
    private Spinner<Integer> journalMaxSizeMBSpinner;
    private Spinner<Integer> journalMaxPartsSpinner;
    private CheckBox journalAiSummariesCheck;
    private Spinner<Integer> journalSummaryIntervalSpinner;

    // Connection timeout
    private Spinner<Integer> timeoutSpinner;
    private Spinner<Integer> retrySpinner;
    /** Tri-state host-key verification override: null=inherit, Boolean.FALSE=verify, Boolean.TRUE=don't verify. */
    private ComboBox<HostKeyChoice> hostKeyCheckCombo;
    
    // Window geometry (per connection)
    private CheckBox useCustomGeometryCheck;
    private Spinner<Integer> customWidthSpinner;
    private Spinner<Integer> customHeightSpinner;
    private Spinner<Integer> customXSpinner;
    private Spinner<Integer> customYSpinner;
    private CheckBox maximizedCheck;
    
    public ConnectionEditDialog(Stage owner, ServerConnection existingConnection, CredentialManager credentialManager, 
                               SSHKeyManager sshKeyManager, char[] masterPassword) {
        // For new connections, apply default terminal settings
        if (existingConnection == null) {
            ServerConnection newConnection = new ServerConnection();
            // Try to load default settings from global settings
            try {
                de.kortty.core.GlobalSettingsManager gsm = 
                    de.kortty.KorTTYApplication.getInstance().getGlobalSettingsManager();
                GlobalSettings globalSettings = gsm.getSettings();
                if (globalSettings != null && globalSettings.getDefaultTerminalSettings() != null) {
                    ConnectionSettings seeded = new ConnectionSettings(globalSettings.getDefaultTerminalSettings());
                    // A new connection follows the global settings until the user picks own ones.
                    seeded.setUseGlobalSettings(true);
                    newConnection.setSettings(seeded);
                }
            } catch (Exception e) {
                // Ignore, use default settings
            }
            this.connection = newConnection;
        } else {
            this.connection = existingConnection;
            this.savedConnection = true;
        }
        
        this.credentialManager = credentialManager;
        this.sshKeyManager = sshKeyManager;
        this.masterPassword = masterPassword;
        
        boolean temporarySshKeyEnabled = false;
        try {
            de.kortty.core.GlobalSettingsManager gsm = de.kortty.KorTTYApplication.getInstance().getGlobalSettingsManager();
            if (gsm != null && gsm.getSettings() != null) {
                temporarySshKeyEnabled = gsm.getSettings().isTemporarySshKeyEnabled();
            }
        } catch (Exception e) {
            // use default false
        }
        
        setTitle(existingConnection == null ? I18n.get("connEdit.newTitle") : I18n.get("connEdit.editTitle"));
        setHeaderText(null);
        initOwner(owner);
        initModality(Modality.WINDOW_MODAL);
        
        // Create form
        TabPane tabPane = new TabPane();
        tabPane.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        
        // Tab 1: Connection settings
        Tab connectionTab = new Tab(I18n.get("connEdit.tab.connection"));
        connectionTab.setClosable(false);
        GridPane connectionGrid = new GridPane();
        connectionGrid.setHgap(10);
        connectionGrid.setVgap(10);
        connectionGrid.setPadding(new Insets(20));
        
        // Basic fields
        nameField = new TextField(connection.getName());
        nameField.setPromptText(I18n.get("connEdit.displayName"));
        nameField.setPrefWidth(250);
        
        hostField = new TextField(connection.getHost());
        hostField.setPromptText(I18n.get("connEdit.hostPrompt"));
        
        portSpinner = new Spinner<>(1, 65535, connection.getPort());
        portSpinner.setEditable(true);
        portSpinner.setPrefWidth(80);
        telnetForm = new TelnetFormSupport(portSpinner, connection.getProtocol());

        protocolCombo = new ComboBox<>();
        protocolCombo.getItems().addAll(ConnectionProtocol.SSH_TCP, ConnectionProtocol.MOSH, ConnectionProtocol.MOSH_CLIENT, ConnectionProtocol.LOCAL_SHELL);
        // serial-connections = "deny": not offered for new connections; a saved serial one keeps showing
        // what it is, and refuses to connect.
        if (de.kortty.policy.PolicyManager.effective().serialConnectionsAllowed() || connection.isSerial()) {
            protocolCombo.getItems().add(ConnectionProtocol.SERIAL);
        }
        if (de.kortty.policy.PolicyManager.effective().telnetConnectionsAllowed() || connection.isTelnet()) {
            protocolCombo.getItems().add(ConnectionProtocol.TELNET);
        }
        protocolCombo.setValue(connection.getProtocol());
        protocolCombo.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(ConnectionProtocol item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                } else {
                    setText(protocolDisplayName(item));
                }
            }
        });
        protocolCombo.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(ConnectionProtocol item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(I18n.get("protocol.sshTcp"));
                } else {
                    setText(protocolDisplayName(item));
                }
            }
        });

        terminalEmulationCombo = new ComboBox<>();
        TerminalEmulationComboBoxSupport.configureComboBox(terminalEmulationCombo);
        TerminalEmulationComboBoxSupport.select(terminalEmulationCombo, connection.getTerminalEmulationType());
        terminalEmulationCombo.setPrefWidth(300);

        encodingCombo = new ComboBox<>();
        encodingCombo.getItems().add(new EncodingChoice(null, I18n.get("connEdit.encoding.inherit")));
        for (String encoding : TerminalEncodingSupport.offeredEncodings(connection.getEncoding())) {
            encodingCombo.getItems().add(new EncodingChoice(encoding, encoding));
        }
        String storedEncoding = TerminalEncodingSupport.displayName(connection.getEncoding());
        encodingCombo.setValue(encodingCombo.getItems().stream()
            .filter(choice -> java.util.Objects.equals(choice.value(), storedEncoding))
            .findFirst().orElse(encodingCombo.getItems().get(0)));
        encodingCombo.setPrefWidth(300);
        encodingCombo.setTooltip(new Tooltip(I18n.get("connEdit.encoding.tooltip")));
        encodingMoshHint = new Label(I18n.get("connEdit.encoding.moshUtf8Only"));
        encodingMoshHint.setStyle(MutedTextStyle.HINT);
        
        usernameField = new TextField(connection.getUsername());
        usernameField.setPromptText("root");
        
        passwordField = new PasswordField();
        // Don't show encrypted password
        
        // Saved credentials ComboBox
        savedCredentialsCombo = new ComboBox<>();
        savedCredentialsCombo.setPromptText(I18n.get("connEdit.selectCredential"));
        savedCredentialsCombo.setPrefWidth(300);
        savedCredentialsCombo.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(StoredCredential c) { return c != null ? credentialLabel(c) : ""; }
            @Override public StoredCredential fromString(String s) { return null; }
        });
        updateCredentialCombo(connection.getHost());
        
        // Restore previously selected credential
        if (connection.getCredentialId() != null && credentialManager != null) {
            credentialManager.findCredentialById(connection.getCredentialId()).ifPresent(cred -> {
                savedCredentialsCombo.setValue(cred);
            });
        }
        savedCredentialsCombo.setOnAction(e -> {
            if (!refreshingCredentialCombo) {
                onSavedCredentialSelected(savedCredentialsCombo.getValue());
            }
        });
        
        groupField = new TextField(connection.getGroup());
        groupField.setPromptText(I18n.get("connEdit.groupPrompt"));

        tagField = new TextField(connection.getTag());
        tagField.setPromptText(I18n.get("connEdit.tagPrompt"));
        var globalSettingsManager = de.kortty.KorTTYApplication.getInstance() != null
            ? de.kortty.KorTTYApplication.getInstance().getGlobalSettingsManager() : null;
        osBadgePicker = OsBadgeSupport.picker(connection.getOsBadge(),
            globalSettingsManager != null ? globalSettingsManager.getSettings() : null);

        // Connection timeout and retry
        timeoutSpinner = new Spinner<>(1, 300, connection.getConnectionTimeoutSeconds());
        timeoutSpinner.setEditable(true);
        timeoutSpinner.setPrefWidth(80);
        
        retrySpinner = new Spinner<>(1, 20, connection.getRetryCount());
        retrySpinner.setEditable(true);
        retrySpinner.setPrefWidth(80);
        
        // Authentication method
        authMethodGroup = new ToggleGroup();
        passwordAuthRadio = new RadioButton(I18n.get("common.password"));
        passwordAuthRadio.setToggleGroup(authMethodGroup);
        
        keyAuthRadio = new RadioButton(I18n.get("connEdit.authKey"));
        keyAuthRadio.setToggleGroup(authMethodGroup);
        
        if (temporarySshKeyEnabled) {
            temporaryKeyAuthRadio = new RadioButton(I18n.get("connEdit.authTempKey"));
            temporaryKeyAuthRadio.setToggleGroup(authMethodGroup);
        } else {
            temporaryKeyAuthRadio = null;
        }
        
        // Determine initial selection
        if (temporaryKeyAuthRadio != null && connection.getTemporaryKeyContent() != null && !connection.getTemporaryKeyContent().trim().isEmpty()) {
            temporaryKeyAuthRadio.setSelected(true);
        } else if (connection.getAuthMethod() == AuthMethod.PUBLIC_KEY) {
            keyAuthRadio.setSelected(true);
        } else {
            passwordAuthRadio.setSelected(true);
        }
        
        // Key authentication fields
        keyPathField = new TextField(connection.getPrivateKeyPath());
        keyPathField.setPromptText(I18n.get("connEdit.keyPathPrompt"));
        
        browseKeyButton = new Button("...");
        browseKeyButton.setOnAction(e -> browseForKey());
        
        keyPassphraseField = new PasswordField();
        keyPassphraseField.setPromptText(I18n.get("connEdit.passphrasePrompt"));
        
        savedSSHKeysCombo = new ComboBox<>();
        savedSSHKeysCombo.setPromptText(I18n.get("connEdit.selectSSHKey"));
        savedSSHKeysCombo.setPrefWidth(300);
        if (sshKeyManager != null) {
            savedSSHKeysCombo.getItems().addAll(sshKeyManager.getAllKeys());
        }
        
        // Restore previously selected SSH key and load its passphrase into the field
        if (!connection.isTelnet() && connection.getSshKeyId() != null && sshKeyManager != null) {
            sshKeyManager.findKeyById(connection.getSshKeyId()).ifPresent(key -> {
                savedSSHKeysCombo.setValue(key);
                keyPathField.setText(sshKeyManager.getEffectiveKeyPath(key));
                loadPassphraseForSelectedKey();
            });
        }
        
        savedSSHKeysCombo.setOnAction(e -> {
            SSHKey selected = savedSSHKeysCombo.getValue();
            if (selected != null && sshKeyManager != null) {
                keyPathField.setText(sshKeyManager.getEffectiveKeyPath(selected));
                loadPassphraseForSelectedKey();
            } else {
                keyPathField.clear();
                keyPassphraseField.clear();
                keyPassphraseField.setPromptText(I18n.get("connEdit.passphrasePrompt"));
            }
        });
        
        // Temporary SSH Key fields (only when global setting is enabled)
        if (temporarySshKeyEnabled) {
            temporaryKeyArea = new TextArea();
            temporaryKeyArea.setPromptText(I18n.get("connEdit.tempKeyPrompt"));
            temporaryKeyArea.setPrefRowCount(5);
            temporaryKeyArea.setWrapText(true);
            if (connection.getTemporaryKeyContent() != null && !connection.getTemporaryKeyContent().trim().isEmpty()) {
                temporaryKeyArea.setText(connection.getTemporaryKeyContent());
            }
            temporaryKeyExpirationSpinner = new Spinner<>(1, 1440,
                connection.getTemporaryKeyExpirationMinutes() != null ?
                    connection.getTemporaryKeyExpirationMinutes().intValue() : 60);
            temporaryKeyExpirationSpinner.setEditable(true);
            temporaryKeyExpirationSpinner.setPrefWidth(100);
            temporaryKeyPermanentCheck = new CheckBox(I18n.get("connEdit.tempKeyPermanent"));
            temporaryKeyPermanentCheck.setSelected(connection.isTemporaryKeyPermanent());
            temporaryKeyPermanentCheck.setTooltip(new Tooltip(I18n.get("connEdit.tempKeyPermanentTooltip")));
        } else {
            temporaryKeyArea = null;
            temporaryKeyExpirationSpinner = null;
            temporaryKeyPermanentCheck = null;
        }
        
        HBox keyPathBox = new HBox(5, keyPathField, browseKeyButton, agentMenu(keyPathField));
        
        // Update field states based on auth method
        updateAuthFields();
        authMethodGroup.selectedToggleProperty().addListener((obs, old, newVal) -> updateAuthFields());
        
        // Layout
        int row = 0;
        connectionGrid.add(new Label(I18n.get("common.name") + ":"), 0, row);
        connectionGrid.add(nameField, 1, row++);
        
        connectionGrid.add(new Label(I18n.get("common.host") + ":"), 0, row);
        HBox hostBox = new HBox(10, hostField, new Label(I18n.get("common.port") + ":"), portSpinner);
        connectionGrid.add(hostBox, 1, row++);
        
        int usernameRow = row;
        connectionGrid.add(new Label(I18n.get("common.username") + ":"), 0, row);
        connectionGrid.add(usernameField, 1, row++);

        connectionGrid.add(new Label(I18n.get("connEdit.protocol")), 0, row);
        var telnetSelected = protocolCombo.valueProperty().isEqualTo(ConnectionProtocol.TELNET);
        Label telnetWarning = TelnetFormSupport.warning();
        telnetWarning.visibleProperty().bind(telnetSelected);
        telnetWarning.managedProperty().bind(telnetSelected);
        connectionGrid.add(new VBox(4, protocolCombo, telnetWarning), 1, row++);
        TelnetFormSupport.hideForTelnet(connectionGrid, usernameRow, usernameRow, telnetSelected);

        int shellRowsStart = row;
        // Local shell controls (only relevant for LOCAL_SHELL protocol) — OS-appropriate shells only.
        shellPresetCombo = new ComboBox<>();
        LocalShellPresetSupport.configure(shellPresetCombo, gitBashCommand, cygwinCommand, wslCommand);
        customShellCommandField = new TextField();
        customShellCommandField.setPromptText(I18n.get("connEdit.shellCommandPrompt"));
        shellWorkingDirField = new TextField();
        shellWorkingDirField.setPromptText(I18n.get("connEdit.shellWorkingDirPrompt"));
        loadLocalShellSelection();
        shellPresetCombo.valueProperty().addListener((obs, oldVal, newVal) -> updateLocalShellFields());

        connectionGrid.add(new Label(I18n.get("connEdit.shell")), 0, row);
        connectionGrid.add(shellPresetCombo, 1, row++);
        connectionGrid.add(new Label(I18n.get("connEdit.shellCommand")), 0, row);
        connectionGrid.add(customShellCommandField, 1, row++);
        connectionGrid.add(new Label(I18n.get("connEdit.shellWorkingDir")), 0, row);
        connectionGrid.add(shellWorkingDirField, 1, row++);

        shellIntegrationAutoInjectCheck = new CheckBox(I18n.get("connEdit.shellIntegration.autoInject"));
        shellIntegrationAutoInjectCheck.setSelected(connection.isShellIntegrationAutoInject());
        shellIntegrationAutoInjectCheck.setTooltip(new Tooltip(I18n.get("connEdit.shellIntegration.autoInject.tooltip")));
        shellIntegrationAutoInjectHint = new Label();
        shellIntegrationAutoInjectHint.setStyle(MutedTextStyle.HINT);
        shellIntegrationAutoInjectHint.setWrapText(true);
        shellIntegrationAutoInjectHint.setMaxWidth(UiFontScaleSupport.scaleDimension(420, true));
        shellIntegrationAutoInjectHint.setMinHeight(Region.USE_PREF_SIZE);
        customShellCommandField.textProperty().addListener((obs, oldVal, newVal) -> updateShellIntegrationOption());
        Label shellIntegrationLabel = new Label(I18n.get("connEdit.shellIntegration"));
        shellIntegrationLabel.setLabelFor(shellIntegrationAutoInjectCheck);
        connectionGrid.add(shellIntegrationLabel, 0, row);
        connectionGrid.add(new VBox(4, shellIntegrationAutoInjectCheck, shellIntegrationAutoInjectHint), 1, row++);

        TelnetFormSupport.hideForTelnet(connectionGrid, shellRowsStart, row - 1, telnetSelected);
        serialEditor = new SerialSettingsEditor(connection.serialSettingsOrNull());
        row = serialEditor.addTo(connectionGrid, row);

        connectionGrid.add(new Label(I18n.get("connEdit.terminalEmulation")), 0, row);
        connectionGrid.add(terminalEmulationCombo, 1, row++);

        connectionGrid.add(new Label(I18n.get("connEdit.encoding")), 0, row);
        HBox encodingBox = new HBox(10, encodingCombo, encodingMoshHint);
        encodingBox.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        connectionGrid.add(encodingBox, 1, row++);
        
        connectionGrid.add(new Label(I18n.get("connEdit.group")), 0, row);
        connectionGrid.add(groupField, 1, row++);

        connectionGrid.add(new Label(I18n.get("connEdit.tag")), 0, row);
        connectionGrid.add(tagField, 1, row++);
        connectionGrid.add(new Label(I18n.get("connEdit.osBadge")), 0, row);
        connectionGrid.add(osBadgePicker, 1, row++);

        connectionGrid.add(new Separator(), 0, row++, 2, 1);
        
        connectionGrid.add(new Label(I18n.get("connEdit.timeout")), 0, row);
        HBox timeoutBox = new HBox(10);
        timeoutBox.getChildren().addAll(timeoutSpinner, new Label(I18n.get("common.seconds")));
        connectionGrid.add(timeoutBox, 1, row++);
        
        connectionGrid.add(new Label(I18n.get("connEdit.retries")), 0, row);
        HBox retryBox = new HBox(10);
        retryBox.getChildren().addAll(retrySpinner, new Label(I18n.get("connEdit.attempts")));
        connectionGrid.add(retryBox, 1, row++);

        int sshRowsStart = row;
        hostKeyCheckCombo = new ComboBox<>();
        hostKeyCheckCombo.getItems().addAll(
            new HostKeyChoice(null, I18n.get("connEdit.hostKeyCheck.inherit")),
            new HostKeyChoice(Boolean.FALSE, I18n.get("connEdit.hostKeyCheck.verify")),
            new HostKeyChoice(Boolean.TRUE, I18n.get("connEdit.hostKeyCheck.disable")));
        Boolean stored = connection.getDisableHostKeyCheck();
        hostKeyCheckCombo.setValue(hostKeyCheckCombo.getItems().stream()
            .filter(c -> java.util.Objects.equals(c.value(), stored))
            .findFirst().orElse(hostKeyCheckCombo.getItems().get(0)));
        hostKeyCheckCombo.setTooltip(new Tooltip(I18n.get("connEdit.hostKeyCheck.tooltip")));
        de.kortty.policy.PolicyUiSupport.lockIfManaged(
            hostKeyCheckCombo, de.kortty.policy.ManagedSetting.HOST_KEY_CHECK);
        connectionGrid.add(new Label(I18n.get("connEdit.hostKeyCheck")), 0, row);
        connectionGrid.add(hostKeyCheckCombo, 1, row++);

        connectionGrid.add(new Separator(), 0, row++, 2, 1);
        
        connectionGrid.add(new Label(I18n.get("connEdit.authentication")), 0, row);
        HBox authBox = new HBox(15);
        authBox.getChildren().addAll(passwordAuthRadio, keyAuthRadio);
        if (temporaryKeyAuthRadio != null) {
            authBox.getChildren().add(temporaryKeyAuthRadio);
        }
        connectionGrid.add(authBox, 1, row++);
        
        
        // Saved credentials
        connectionGrid.add(new Label(I18n.get("connEdit.savedCredentials")), 0, row);
        connectionGrid.add(savedCredentialsCombo, 1, row++);
        
        connectionGrid.add(new Label(I18n.get("common.password") + ":"), 0, row);
        connectionGrid.add(passwordField, 1, row++);
        
        connectionGrid.add(new Label(I18n.get("connEdit.savedSSHKeys")), 0, row);
        connectionGrid.add(savedSSHKeysCombo, 1, row++);
        
        connectionGrid.add(new Label(I18n.get("connEdit.keyFile")), 0, row);
        connectionGrid.add(keyPathBox, 1, row++);
        
        connectionGrid.add(new Label(I18n.get("connEdit.passphrase")), 0, row);
        connectionGrid.add(keyPassphraseField, 1, row++);
        
        // Temporary SSH Key section (only when global setting is enabled)
        if (temporaryKeyAuthRadio != null && temporaryKeyArea != null) {
            connectionGrid.add(new Separator(), 0, row++, 2, 1);
            connectionGrid.add(new Label(I18n.get("connEdit.tempKey")), 0, row);
            VBox tempKeyBox = new VBox(5);
            tempKeyBox.getChildren().add(temporaryKeyArea);
            Button updateTempKeyButton = new Button(I18n.get("quickConnect.updateTempKey"));
            updateTempKeyButton.setTooltip(new Tooltip(I18n.get("quickConnect.updateTempKey.tooltip")));
            updateTempKeyButton.setOnAction(e -> {
                if (temporaryKeyAuthRadio.isSelected() && temporaryKeyArea.getText() != null && !temporaryKeyArea.getText().trim().isEmpty()) {
                    long expirationMinutes = temporaryKeyExpirationSpinner.getValue();
                    de.kortty.core.TemporarySSHKeyManager.getInstance().storeTemporaryKey(
                        temporaryKeyArea.getText().trim(), expirationMinutes);
                }
            });
            tempKeyBox.getChildren().add(updateTempKeyButton);
            connectionGrid.add(tempKeyBox, 1, row++);
            connectionGrid.add(new Label(I18n.get("connEdit.expiration")), 0, row);
            HBox expirationBox = new HBox(10);
            expirationBox.getChildren().addAll(temporaryKeyExpirationSpinner, new Label(I18n.get("quickConnect.expirationMinutes")));
            connectionGrid.add(expirationBox, 1, row++);
            connectionGrid.add(new Label(""), 0, row);
            connectionGrid.add(temporaryKeyPermanentCheck, 1, row++);
        }
        
        connectionTab.setContent(connectionGrid);
        
        TelnetFormSupport.hideForTelnet(connectionGrid, sshRowsStart, row, telnetSelected);

        // Tab 2: Terminal settings
        Tab settingsTab = createSettingsTab();
        
        // Tab 3: SSH Tunnels
        Tab tunnelsTab = createTunnelsTab();
        
        // Tab 4: Jump Server
        Tab jumpServerTab = createJumpServerTab();
        
        // Tab 5: Terminal Logging
        Tab loggingTab = createLoggingTab();

        // Tab 6: Session Journal
        Tab journalTab = createJournalTab();

        // Tab 7: Window Geometry
        Tab geometryTab = createGeometryTab();

        // Tab 8: AI profile and connection-scoped skills
        Tab aiTab = createAiTab();

        tabPane.getTabs().addAll(connectionTab, settingsTab, tunnelsTab, jumpServerTab, loggingTab, journalTab,
            geometryTab, aiTab);
        // The tallest tab sets the dialog's height, which used to exceed a laptop screen: every tab
        // scrolls instead, so the dialog can be held to the screen height (DialogContentFit).
        for (Tab tab : tabPane.getTabs()) {
            tab.setContent(scrollable(tab.getContent()));
        }
        // Eight tabs no longer fit in one row: arrows step through them besides the overflow menu.
        getDialogPane().setContent(TabPaneArrowNavigation.wrap(tabPane));
        
        // Buttons
        ButtonType saveButtonType = new ButtonType(I18n.get("dialog.save"), ButtonBar.ButtonData.OK_DONE);
        getDialogPane().getButtonTypes().addAll(saveButtonType, ButtonType.CANCEL);
        
        // Validation
        Button saveButton = (Button) getDialogPane().lookupButton(saveButtonType);
        saveButton.setDisable(true);
        
        hostField.textProperty().addListener((obs, old, newVal) -> { validateForm(saveButton); updateCredentialCombo(newVal); });
        if (savedCredentialsCombo != null) {
            savedCredentialsCombo.valueProperty().addListener((obs, oldVal, newVal) -> validateForm(saveButton));
        }
        if (savedSSHKeysCombo != null) {
            savedSSHKeysCombo.valueProperty().addListener((obs, oldVal, newVal) -> validateForm(saveButton));
        }
        if (passwordAuthRadio != null) passwordAuthRadio.selectedProperty().addListener((obs, oldVal, newVal) -> validateForm(saveButton));
        if (keyAuthRadio != null) keyAuthRadio.selectedProperty().addListener((obs, oldVal, newVal) -> validateForm(saveButton));
        if (temporaryKeyAuthRadio != null) temporaryKeyAuthRadio.selectedProperty().addListener((obs, oldVal, newVal) -> validateForm(saveButton));
        if (temporaryKeyArea != null) temporaryKeyArea.textProperty().addListener((obs, oldVal, newVal) -> validateForm(saveButton));
        serialEditor.setOnChange(() -> validateForm(saveButton));
        protocolCombo.valueProperty().addListener((obs, oldVal, newVal) -> {
            telnetForm.protocolChanged(oldVal, newVal);
            if (newVal == ConnectionProtocol.TELNET) {
                tabPane.getTabs().removeAll(tunnelsTab, jumpServerTab);
            } else if (oldVal == ConnectionProtocol.TELNET) {
                tabPane.getTabs().addAll(2, java.util.List.of(tunnelsTab, jumpServerTab));
            }
            updateLocalShellFields();
            updateEncodingField();
            validateForm(saveButton);
        });
        if (connection.isTelnet()) {
            tabPane.getTabs().removeAll(tunnelsTab, jumpServerTab);
        }
        portSpinner.getEditor().textProperty().addListener((obs, old, value) -> validateForm(saveButton));
        updateLocalShellFields();
        updateEncodingField();
        validateForm(saveButton);
        // A password command still running when the dialog closes must not report back afterwards
        // (for example with a timeout alert about a dialog that is gone).
        addEventHandler(DialogEvent.DIALOG_HIDDEN, event -> credentialPasswordResolver.cancel());
        
        // Result converter
        setResultConverter(dialogButton -> {
            if (dialogButton == saveButtonType) {
                // Helper method to safely get text from TextField
                String getNameText = nameField != null && nameField.getText() != null ? nameField.getText().trim() : "";
                String getHostText = hostField != null && hostField.getText() != null ? hostField.getText().trim() : "";
                String getUsernameText = usernameField != null && usernameField.getText() != null ? usernameField.getText().trim() : "";
                String getGroupText = groupField != null && groupField.getText() != null ? groupField.getText().trim() : "";
                String getTagText = tagField != null && tagField.getText() != null ? tagField.getText().trim() : "";
                
                connection.setName(getNameText);
                connection.setHost(getHostText);
                connection.setProtocol(protocolCombo.getValue());
                connection.setPort(connection.isTelnet() ? telnetForm.enteredPort() : portSpinner.getValue());
                connection.setUsername(connection.isTelnet() ? null
                    : getUsernameText.isEmpty() ? "root" : getUsernameText);
                if (connection.getProtocol() == ConnectionProtocol.LOCAL_SHELL) {
                    connection.setLocalShellCommand(effectiveShellCommand());
                    String workingDir = shellWorkingDirField.getText() != null ? shellWorkingDirField.getText().trim() : "";
                    connection.setLocalShellWorkingDirectory(workingDir.isEmpty() ? null : workingDir);
                    connection.setShellIntegrationAutoInject(shellIntegrationAutoInjectCheck.isSelected());
                }
                if (connection.getProtocol() == ConnectionProtocol.SERIAL) {
                    connection.setSerialSettings(serialEditor.toSettings());
                }
                connection.setTerminalEmulationType(TerminalEmulationSupport.storedValue(
                    TerminalEmulationComboBoxSupport.selectedEmulation(terminalEmulationCombo)));
                connection.setEncoding(encodingCombo.getValue() != null ? encodingCombo.getValue().value() : null);
                connection.setGroup(getGroupText.isEmpty() ? null : getGroupText);
                connection.setTag(getTagText.isEmpty() ? null : getTagText);
                connection.setOsBadge(osBadgePicker.getValue() != null ? osBadgePicker.getValue().id() : null);
                connection.setTabColor(tabColorCheck != null && tabColorCheck.isSelected() && tabColorPicker.getValue() != null
                    ? TabColorPresentation.hexOf(tabColorPicker.getValue()) : null);
                connection.setConnectionTimeoutSeconds(timeoutSpinner.getValue());
                connection.setRetryCount(retrySpinner.getValue());
                connection.setDisableHostKeyCheck(
                    hostKeyCheckCombo.getValue() != null ? hostKeyCheckCombo.getValue().value() : null);
                
                // Only SSH-based sessions use the saved authentication controls.
                if (connection.isTelnet()) {
                    connection.setCredentialId(null);
                    connection.setSshKeyId(null);
                    connection.setEncryptedPassword(null);
                    connection.setPrivateKeyPath(null);
                    connection.setPrivateKeyPassphrase(null);
                    connection.setTemporaryKeyContent(null);
                    connection.setTemporaryKeyExpirationMinutes(null);
                    connection.setTemporaryKeyPermanent(false);
                    connection.setAuthMethod(AuthMethod.PASSWORD);
                    connection.setDisableHostKeyCheck(null);
                } else {
                    if (savedCredentialsCombo.getValue() != null) {
                        connection.setCredentialId(savedCredentialsCombo.getValue().getId());
                    } else {
                        connection.setCredentialId(null);
                    }

                    if (temporaryKeyAuthRadio != null && temporaryKeyAuthRadio.isSelected()) {
                        // Temporary SSH Key authentication
                        connection.setAuthMethod(AuthMethod.PUBLIC_KEY);
                        connection.setSshKeyId(null);

                        String tempKeyContent = temporaryKeyArea != null && temporaryKeyArea.getText() != null ?
                            temporaryKeyArea.getText().trim() : "";

                        if (!tempKeyContent.isEmpty()) {
                            connection.setTemporaryKeyContent(tempKeyContent);
                            connection.setTemporaryKeyExpirationMinutes(
                                temporaryKeyExpirationSpinner != null ?
                                    (long) temporaryKeyExpirationSpinner.getValue() : 60L);
                            connection.setTemporaryKeyPermanent(
                                temporaryKeyPermanentCheck != null && temporaryKeyPermanentCheck.isSelected());

                            // Set privateKeyPath to TEMPORARY: prefix for compatibility
                            connection.setPrivateKeyPath("TEMPORARY:" + tempKeyContent);
                        } else {
                            // Clear temporary key if empty
                            connection.setTemporaryKeyContent(null);
                            connection.setTemporaryKeyExpirationMinutes(null);
                            connection.setTemporaryKeyPermanent(false);
                            connection.setPrivateKeyPath(null);
                        }
                    } else if (keyAuthRadio != null && keyAuthRadio.isSelected()) {
                        connection.setAuthMethod(AuthMethod.PUBLIC_KEY);
                        // Clear temporary key fields
                        connection.setTemporaryKeyContent(null);
                        connection.setTemporaryKeyExpirationMinutes(null);
                        connection.setTemporaryKeyPermanent(false);

                        // Use key from combo if selected, otherwise use path field
                        if (de.kortty.core.SystemSshAgent.isAgent(keyPathField.getText())) {
                            connection.setSshKeyId(null);
                            connection.setPrivateKeyPath(keyPathField.getText());
                        } else if (savedSSHKeysCombo != null && savedSSHKeysCombo.getValue() != null) {
                            connection.setSshKeyId(savedSSHKeysCombo.getValue().getId());
                            connection.setPrivateKeyPath(sshKeyManager != null ?
                                sshKeyManager.getEffectiveKeyPath(savedSSHKeysCombo.getValue()) :
                                (keyPathField != null && keyPathField.getText() != null ? keyPathField.getText().trim() : ""));
                        } else {
                            connection.setSshKeyId(null);
                            connection.setPrivateKeyPath(keyPathField != null && keyPathField.getText() != null ? keyPathField.getText().trim() : "");
                        }
                        // Persist key passphrase only when encrypted (never store plain text)
                        String passphraseToSave = keyPassphraseField != null ? keyPassphraseField.getText() : null;
                        if (passphraseToSave != null && !passphraseToSave.trim().isEmpty() && masterPassword != null) {
                            try {
                                EncryptionService encryptionService = new EncryptionService();
                                connection.setPrivateKeyPassphrase(encryptionService.encryptPassword(passphraseToSave.trim(), masterPassword));
                            } catch (Exception ex) {
                                logger.error("Failed to encrypt key passphrase for saving", ex);
                                connection.setPrivateKeyPassphrase(null);
                            }
                        } else {
                            connection.setPrivateKeyPassphrase(null);
                        }
                    } else {
                        connection.setAuthMethod(AuthMethod.PASSWORD);
                        connection.setSshKeyId(null);
                        // Clear temporary key fields
                        connection.setTemporaryKeyContent(null);
                        connection.setTemporaryKeyExpirationMinutes(null);
                        connection.setTemporaryKeyPermanent(false);
                        // Note: Password should be encrypted before saving
                    }


                }

                // Terminal settings: "own" stores the edited values with useGlobalSettings=false, so
                // new and reconnected tabs draw with them; "global" keeps the stored values but
                // follows the global settings again.
                boolean ownSettings = ownSettingsRadio != null && ownSettingsRadio.isSelected();
                connection.setSettings(ConnectionSettingsSupport.settingsToSave(
                    ownSettings, connection.getSettings(), globalTerminalDefaults(), this::writeEditedTerminalSettings));
                saveTerminalEffectSettings();
                if (highlightRuleSetCombo != null) {
                    connection.setHighlightRuleSetId(HighlightConnectionSupport.storedValue(highlightRuleSetCombo.getValue()));
                }
                if (pasteWarningModeCombo != null) {
                    connection.setPasteWarningMode(PasteConnectionSupport.storedMode(pasteWarningModeCombo.getValue()));
                }
                if (pasteLineDelayCheck != null && pasteLineDelaySpinner != null) {
                    connection.setPasteLineDelayMs(PasteConnectionSupport.storedLineDelay(
                        pasteLineDelayCheck.isSelected(), pasteLineDelaySpinner.getValue()));
                }
                if (isolationLevelCombo != null) {
                    connection.setIsolationLevel(IsolationConnectionSupport.storedLevel(isolationLevelCombo.getValue()));
                }
                if (strictModeCombo != null && strictModeCombo.getValue() != null) {
                    connection.setStrictTerminalMode(strictModeCombo.getValue().storedValue());
                }
                if (incognitoCheck != null && !incognitoCheck.isDisabled()) {
                    connection.setIncognito(incognitoCheck.isSelected());
                }
                
                // Store the edited tunnels; an open tab of this connection applies them when the
                // connection manager has saved (MainWindow#refreshAllTerminalTabsConnectionSettings).
                if (!connection.isTelnet()) {
                    TunnelEditSupport.writeBack(connection, editedTunnels);
                }
                
                // Save jump server settings
                if (!connection.isTelnet() && enableJumpCheck != null && enableJumpCheck.isSelected()) {
                    if (connection.getJumpServer() == null) {
                        connection.setJumpServer(new de.kortty.model.JumpServer());
                    }
                    de.kortty.model.JumpServer jump = connection.getJumpServer();
                    jump.setEnabled(true);
                    jump.setAdditionalHops(additionalJumpList.getItems());
                    jump.setHost(jumpHostField.getText() != null ? jumpHostField.getText().trim() : null);
                    jump.setPort(jumpPortSpinner.getValue() != null ? jumpPortSpinner.getValue() : 22);
                    jump.setUsername(jumpUserField.getText() != null ? jumpUserField.getText().trim() : null);
                    jump.setAuthMethod(jumpAuthCombo.getValue() != null
                        ? jumpAuthCombo.getValue() : de.kortty.model.AuthMethod.PASSWORD);
                    String keyPath = jumpKeyPathField.getText();
                    String newKeyPath = keyPath != null && !keyPath.isBlank() ? keyPath.trim() : null;
                    if (!java.util.Objects.equals(jump.getPrivateKeyPath(), newKeyPath)
                            || clearJumpKeyPassphrase.isSelected()) {
                        jump.setEncryptedKeyPassphrase(null);
                    }
                    jump.setPrivateKeyPath(newKeyPath);
                    if (jump.getAuthMethod() == AuthMethod.PUBLIC_KEY && !clearJumpKeyPassphrase.isSelected()
                            && !jumpKeyPassphraseField.getText().isEmpty()) {
                        char[] vaultPassword = masterPassword != null ? masterPassword
                            : VaultUnlockSupport.masterPasswordOrOfferUnlock(
                                getDialogPane().getScene() != null ? getDialogPane().getScene().getWindow() : null,
                                I18n.get("connEdit.jumpPasswordVaultLocked"));
                        if (vaultPassword != null) {
                            try {
                                jump.setEncryptedKeyPassphrase(new EncryptionService().encryptPassword(
                                    jumpKeyPassphraseField.getText(), vaultPassword));
                            } catch (Exception ex) {
                                Alert alert = new Alert(Alert.AlertType.WARNING,
                                    I18n.get("connEdit.jumpPasswordSaveFailed", ""), ButtonType.OK);
                                DialogThemeHelper.applyTheme(alert);
                                alert.showAndWait();
                            }
                        }
                    }
                    // An empty password field means "keep the stored password" — the stored value is
                    // never displayed, so an untouched field must not wipe it. This runs inside the
                    // result converter, which has no catch: a throw here would abort the whole save
                    // silently, so failures surface as an alert and leave the stored password as is.
                    String jumpPassword = jumpPasswordField.getText();
                    if (jumpPassword != null && !jumpPassword.isEmpty()) {
                        // Opened while the vault was locked: offer Unlock Vault… now. If it stays
                        // locked the user has seen why, and the stored password is kept as is.
                        char[] jumpMasterPassword = masterPassword != null
                            ? masterPassword
                            : VaultUnlockSupport.masterPasswordOrOfferUnlock(
                                getDialogPane().getScene() != null ? getDialogPane().getScene().getWindow() : null,
                                I18n.get("connEdit.jumpPasswordVaultLocked"));
                        if (jumpMasterPassword != null) {
                            try {
                                EncryptionService encryptionService = new EncryptionService();
                                jump.setEncryptedPassword(encryptionService.encryptPassword(jumpPassword, jumpMasterPassword));
                            } catch (Exception ex) {
                                logger.error("Could not encrypt the jump server password", ex);
                                Alert alert = new Alert(Alert.AlertType.WARNING,
                                    I18n.get("connEdit.jumpPasswordSaveFailed", String.valueOf(ex.getMessage())),
                                    ButtonType.OK);
                                DialogThemeHelper.applyTheme(alert);
                                alert.setHeaderText(null);
                                alert.showAndWait();
                            }
                        }
                    }
                } else if (connection.getJumpServer() != null) {
                    connection.getJumpServer().setEnabled(false);
                }
                
                // Save logging settings
                de.kortty.model.TerminalLogConfig logConfig = connection.getLogConfig();
                if (enableLoggingCheck != null) {
                    logConfig.setEnabled(enableLoggingCheck.isSelected());
                    logConfig.setIncludeUsername(logUsernameCheck.isSelected());
                    logConfig.setDirectoryMode(logDirectoryModeCombo.getValue());
                    if (enableLoggingCheck.isSelected()) {
                        logConfig.setLogDirectoryPath(logFilePathField != null && logFilePathField.getText() != null
                            ? logFilePathField.getText().trim() : "");
                        if (maxFileSizeMBSpinner != null) {
                            logConfig.setMaxFileSizeMB(maxFileSizeMBSpinner.getValue());
                        }
                        if (logFormatCombo != null) {
                            logConfig.setFormat(logFormatCombo.getValue());
                        }
                        if (logCompressCheck != null) {
                            logConfig.setCompress(logCompressCheck.isSelected());
                        }
                        if (logRotateDailyCheck != null) {
                            logConfig.setRotateDaily(logRotateDailyCheck.isSelected());
                        }
                        if (logRetentionDaysSpinner != null) {
                            logConfig.setRetentionDays(logRetentionDaysSpinner.getValue());
                        }
                    }
                }
                
                // Save session journal settings
                if (enableJournalCheck != null) {
                    de.kortty.model.SessionJournalConfig journalConfig = connection.getSessionJournalConfig();
                    journalConfig.setEnabled(enableJournalCheck.isSelected());
                    if (journalCaptureInputCheck != null) {
                        journalConfig.setCaptureInput(journalCaptureInputCheck.isSelected());
                    }
                    if (journalAiSummariesCheck != null && !journalAiSummariesCheck.isDisabled()) {
                        journalConfig.setAiSummariesEnabled(journalAiSummariesCheck.isSelected());
                    }
                    if (journalSummaryIntervalSpinner != null) {
                        journalConfig.setSummaryIntervalMinutes(journalSummaryIntervalSpinner.getValue());
                    }
                    if (journalMaxSizeMBSpinner != null) {
                        journalConfig.setMaxLogSizeMB(journalMaxSizeMBSpinner.getValue());
                    }
                    if (journalMaxPartsSpinner != null) {
                        journalConfig.setMaxLogParts(journalMaxPartsSpinner.getValue());
                    }
                }

                // Save window geometry settings
                if (useCustomGeometryCheck != null && useCustomGeometryCheck.isSelected()) {
                    WindowGeometry customGeo = new WindowGeometry();
                    customGeo.setWidth(customWidthSpinner.getValue());
                    customGeo.setHeight(customHeightSpinner.getValue());
                    customGeo.setX(customXSpinner.getValue());
                    customGeo.setY(customYSpinner.getValue());
                    customGeo.setMaximized(maximizedCheck.isSelected());
                    connection.setWindowGeometry(customGeo);
                } else {
                    connection.setWindowGeometry(null); // Use global settings
                }
                
                // Save AI profile and connection-scoped skills
                applyAiSelections();

                // Teamwork connections must not persist inline secrets; only credentialId/sshKeyId
                if (connection.isTeamworkConnection()) {
                    connection.setEncryptedPassword(null);
                    connection.setPrivateKeyPath(null);
                    connection.setPrivateKeyPassphrase(null);
                    connection.setTemporaryKeyContent(null);
                    connection.setTemporaryKeyExpirationMinutes(null);
                    connection.setTemporaryKeyPermanent(false);
                }
                
                return connection;
            }
            return null;
        });
    }
    
    /** Combo entry for the per-connection AI profile; profileId == null means "use default". */
    private record AiProfileOption(String profileId, String label) {
    }

    /** Tri-state host-key override entry; value null=inherit, FALSE=verify, TRUE=don't verify. */
    private record HostKeyChoice(Boolean value, String label) {
        @Override
        public String toString() {
            return label;
        }
    }

    /** Terminal encoding entry; value null = use the default (Settings → Terminal, UTF-8 for local shells). */
    private record EncodingChoice(String value, String label) {
        @Override
        public String toString() {
            return label;
        }
    }

    private Tab createAiTab() {
        Tab tab = new Tab(I18n.get("connEdit.tab.ai"));
        tab.setClosable(false);

        GlobalSettings globalSettings = null;
        try {
            de.kortty.core.GlobalSettingsManager gsm = de.kortty.KorTTYApplication.getInstance().getGlobalSettingsManager();
            globalSettings = gsm != null ? gsm.getSettings() : null;
        } catch (Exception e) {
            logger.debug("Could not load global settings for AI tab: {}", e.getMessage());
        }

        aiProfileCombo = new ComboBox<>();
        aiProfileCombo.setPrefWidth(340);
        // Same width policy as the design combo below, so the two AI choices in this section line up.
        aiProfileCombo.setMaxWidth(Double.MAX_VALUE);
        aiProfileCombo.setConverter(new javafx.util.StringConverter<>() {
            @Override
            public String toString(AiProfileOption option) {
                return option != null ? option.label() : "";
            }

            @Override
            public AiProfileOption fromString(String string) {
                return null;
            }
        });
        AiProfileOption defaultOption = new AiProfileOption(null, I18n.get("connEdit.ai.profile.default"));
        aiProfileCombo.getItems().add(defaultOption);
        if (globalSettings != null && globalSettings.getAiProfiles() != null) {
            globalSettings.getAiProfiles().stream()
                .filter(profile -> profile != null && profile.getId() != null && !profile.getId().isBlank())
                .sorted((left, right) -> aiProfileLabel(left).compareToIgnoreCase(aiProfileLabel(right)))
                .forEach(profile -> aiProfileCombo.getItems().add(
                    new AiProfileOption(profile.getId(), aiProfileLabel(profile))));
        }
        String storedProfileId = connection.getAiProfileId();
        AiProfileOption selection = defaultOption;
        if (storedProfileId != null && !storedProfileId.isBlank()) {
            selection = aiProfileCombo.getItems().stream()
                .filter(option -> storedProfileId.equals(option.profileId()))
                .findFirst()
                .orElse(null);
            if (selection == null) {
                // Keep the stored id so the fixed profile is used again once it is available;
                // until then the default profile acts as fallback at runtime.
                selection = new AiProfileOption(storedProfileId, I18n.get("connEdit.ai.profile.missing"));
                aiProfileCombo.getItems().add(selection);
            }
        }
        aiProfileCombo.getSelectionModel().select(selection);

        Label profileHint = new Label(I18n.get("connEdit.ai.profile.hint"));
        profileHint.setWrapText(true);
        profileHint.setStyle(MutedTextStyle.HINT);

        // How agent runs in this connection are shown (KI-Manager → KI-Agent Design); null = the default.
        java.util.List<AgentDesignUiSupport.Choice> designChoices =
            AgentDesignUiSupport.connectionChoices(globalSettings, connection.getAiAgentDesignId());
        aiAgentDesignCombo = new ComboBox<>(javafx.collections.FXCollections.observableArrayList(designChoices));
        aiAgentDesignCombo.setPrefWidth(340);
        aiAgentDesignCombo.setMaxWidth(Double.MAX_VALUE);
        aiAgentDesignCombo.getSelectionModel().select(
            AgentDesignUiSupport.selectedChoice(designChoices, connection.getAiAgentDesignId()));
        Label designHint = new Label(I18n.get("connEdit.aiAgentDesign.hint"));
        designHint.setWrapText(true);
        designHint.setStyle(MutedTextStyle.HINT);

        // Production systems: the agent may not run commands here, whatever the global settings allow.
        aiAgentDisabledCheck = new CheckBox(I18n.get("connEdit.ai.agentDisabled"));
        aiAgentDisabledCheck.setSelected(connection.isAiAgentDisabled());
        Label agentDisabledHint = new Label(I18n.get("connEdit.ai.agentDisabled.hint"));
        agentDisabledHint.setWrapText(true);
        agentDisabledHint.setStyle(MutedTextStyle.HINT);
        aiAgentDesignCombo.disableProperty().bind(aiAgentDisabledCheck.selectedProperty());

        // The memory of this connection: a file of its own, so it needs a saved connection.
        Button memoryButton = new Button(I18n.get("connEdit.ai.memory"));
        memoryButton.setOnAction(event -> openConnectionMemory());
        memoryButton.setDisable(!savedConnection);
        if (!savedConnection) {
            memoryButton.setTooltip(new Tooltip(I18n.get("connEdit.ai.memory.unsaved")));
        }
        Label memoryHint = new Label(I18n.get("connEdit.ai.memory.hint"));
        memoryHint.setWrapText(true);
        memoryHint.setStyle(MutedTextStyle.HINT);

        java.util.Set<String> assignedSkillIds = new java.util.LinkedHashSet<>(connection.getAiSkillIds());
        java.util.List<AiSkill> connectionSkills = new java.util.ArrayList<>();
        if (globalSettings != null && globalSettings.getAiSkills() != null) {
            for (AiSkill skill : globalSettings.getAiSkills()) {
                // Hidden built-ins never appear in assignment UIs; assigned-but-hidden ids
                // survive via unavailableAssignedAiSkillIds below.
                if (skill != null && skill.getId() != null && !skill.isHidden()) {
                    connectionSkills.add(skill);
                }
            }
        }
        connectionSkills.sort(java.util.Comparator
            .comparing((AiSkill skill) -> skill.getTarget() != AiSkillTarget.CONNECTION)
            .thenComparing(ConnectionEditDialog::aiSkillLabel, String.CASE_INSENSITIVE_ORDER));

        aiSkillChecksById = new java.util.LinkedHashMap<>();
        for (AiSkill skill : connectionSkills) {
            aiSkillChecksById.put(skill.getId(),
                new javafx.beans.property.SimpleBooleanProperty(assignedSkillIds.contains(skill.getId())));
        }
        java.util.List<String> unavailableIds = new java.util.ArrayList<>(assignedSkillIds);
        unavailableIds.removeAll(aiSkillChecksById.keySet());
        unavailableAssignedAiSkillIds = unavailableIds;

        Label skillsHint = new Label(I18n.get("connEdit.ai.skills.hint"));
        skillsHint.setWrapText(true);
        skillsHint.setStyle(MutedTextStyle.HINT);

        VBox content = new VBox(10);
        content.setPadding(new Insets(20));
        content.getChildren().addAll(
            new Label(I18n.get("connEdit.ai.profile")),
            aiProfileCombo,
            profileHint,
            aiAgentDisabledCheck,
            agentDisabledHint,
            memoryButton,
            memoryHint,
            new Label(I18n.get("connEdit.aiAgentDesign")),
            aiAgentDesignCombo,
            designHint,
            new Label(I18n.get("connEdit.ai.skills")),
            skillsHint);
        if (connectionSkills.isEmpty()) {
            Label noSkillsLabel = new Label(I18n.get("connEdit.ai.skills.none"));
            noSkillsLabel.setWrapText(true);
            content.getChildren().add(noSkillsLabel);
        } else {
            javafx.collections.transformation.FilteredList<AiSkill> filteredSkills =
                new javafx.collections.transformation.FilteredList<>(
                    javafx.collections.FXCollections.observableArrayList(connectionSkills));
            TextField skillSearchField = new TextField();
            skillSearchField.setPromptText(I18n.get("connEdit.ai.skills.search"));
            skillSearchField.textProperty().addListener((obs, oldValue, query) ->
                filteredSkills.setPredicate(skill -> aiSkillMatchesSearch(skill, query)));
            ListView<AiSkill> skillsListView = new ListView<>(filteredSkills);
            skillsListView.setPlaceholder(new Label(I18n.get("connEdit.ai.skills.searchEmpty")));
            skillsListView.setPrefHeight(200);
            skillsListView.setCellFactory(javafx.scene.control.cell.CheckBoxListCell.forListView(
                skill -> aiSkillChecksById.get(skill.getId()),
                new javafx.util.StringConverter<>() {
                    @Override
                    public String toString(AiSkill skill) {
                        return aiSkillListLabel(skill);
                    }

                    @Override
                    public AiSkill fromString(String string) {
                        return null;
                    }
                }));
            VBox.setVgrow(skillsListView, Priority.ALWAYS);
            content.getChildren().addAll(skillSearchField, skillsListView);
        }

        tab.setContent(content);
        return tab;
    }

    /** Opens this connection's memory in its own window. The connection is saved, so it has an id that names its file. */
    private void openConnectionMemory() {
        javafx.stage.Window window = getDialogPane().getScene() != null ? getDialogPane().getScene().getWindow() : null;
        new AiMemoryDialog(window, connection.getId(), java.util.Objects.toString(connection.getDisplayName(), ""))
            .show();
    }

    private static String aiProfileLabel(AiProfile profile) {
        if (profile == null) {
            return "";
        }
        String name = profile.getName();
        return name != null && !name.isBlank() ? name.trim() : profile.getId();
    }

    private static String aiSkillLabel(AiSkill skill) {
        if (skill == null) {
            return "";
        }
        String name = skill.getName();
        return name != null && !name.isBlank() ? name.trim() : I18n.get("settings.aiSkills.defaultName");
    }

    static String aiSkillListLabel(AiSkill skill) {
        if (skill == null) {
            return "";
        }
        AiSkillTarget target = skill.getTarget() != null ? skill.getTarget() : AiSkillTarget.BOTH;
        String targetLabel = I18n.get("settings.aiSkills.target." + target.name().toLowerCase(java.util.Locale.ROOT));
        return aiSkillLabel(skill) + " (" + targetLabel + ")";
    }

    /** Search over the skill's name, description, tags and target label; blank matches every skill. */
    static boolean aiSkillMatchesSearch(AiSkill skill, String query) {
        if (query == null || query.isBlank()) {
            return true;
        }
        if (skill == null) {
            return false;
        }
        String needle = query.trim().toLowerCase(java.util.Locale.ROOT);
        return java.util.stream.Stream.of(aiSkillListLabel(skill), skill.getDescription(), skill.getTagsAsString())
            .anyMatch(value -> value != null && value.toLowerCase(java.util.Locale.ROOT).contains(needle));
    }

    private void applyAiSelections() {
        AiProfileOption selectedOption = aiProfileCombo != null ? aiProfileCombo.getValue() : null;
        connection.setAiProfileId(selectedOption != null ? selectedOption.profileId() : null);
        if (aiAgentDisabledCheck != null) {
            connection.setAiAgentDisabled(aiAgentDisabledCheck.isSelected());
        }
        if (aiAgentDesignCombo != null) {
            AgentDesignUiSupport.Choice design = aiAgentDesignCombo.getValue();
            connection.setAiAgentDesignId(design != null ? design.storedId() : null);
        }
        if (aiSkillChecksById == null) {
            return;
        }
        java.util.List<String> selectedSkillIds = new java.util.ArrayList<>();
        aiSkillChecksById.forEach((skillId, checked) -> {
            if (checked != null && checked.get()) {
                selectedSkillIds.add(skillId);
            }
        });
        // Assignments to skills that are currently not stored (e.g. deleted and re-imported later)
        // are preserved instead of being dropped silently.
        selectedSkillIds.addAll(unavailableAssignedAiSkillIds);
        connection.setAiSkillIds(selectedSkillIds);
    }

    /**
     * Loads the passphrase for the currently selected SSH key into the passphrase field.
     * Tries key manager first, then connection's stored (encrypted) passphrase.
     */
    private void loadPassphraseForSelectedKey() {
        SSHKey selected = savedSSHKeysCombo.getValue();
        if (selected == null || sshKeyManager == null) {
            keyPassphraseField.clear();
            keyPassphraseField.setPromptText(I18n.get("connEdit.passphrasePrompt"));
            return;
        }
        try {
            String passphrase = sshKeyManager.getPassphrase(selected, masterPassword);
            if (passphrase != null) {
                keyPassphraseField.setText(passphrase);
                keyPassphraseField.setPromptText(I18n.get("connEdit.fromSSHKey") + ": " + selected.getName());
                return;
            }
        } catch (Exception ex) {
            logger.error("Could not decrypt stored key passphrase for key '{}': {}", selected.getName(), ex.getMessage(), ex);
            showPassphraseDecryptFailedAlert();
            keyPassphraseField.clear();
            keyPassphraseField.setPromptText(I18n.get("connEdit.passphrasePrompt"));
            return;
        }
        // Fallback: connection may have stored encrypted passphrase (e.g. from previous save)
        String stored = connection.getPrivateKeyPassphrase();
        if (stored != null && !stored.isBlank() && masterPassword != null) {
            try {
                EncryptionService encryptionService = new EncryptionService();
                String decrypted = encryptionService.decryptPassword(stored, masterPassword);
                if (decrypted != null) {
                    keyPassphraseField.setText(decrypted);
                    keyPassphraseField.setPromptText(I18n.get("connEdit.fromSSHKey") + ": " + selected.getName());
                    return;
                }
            } catch (Exception ex) {
                logger.error("Could not decrypt stored connection passphrase: {}", ex.getMessage(), ex);
                showPassphraseDecryptFailedAlert();
            }
        }
        keyPassphraseField.clear();
        keyPassphraseField.setPromptText(I18n.get("connEdit.passphrasePrompt"));
    }
    
    private void showPassphraseDecryptFailedAlert() {
        Alert alert = new Alert(Alert.AlertType.WARNING);
        alert.setTitle(I18n.get("error.title"));
        alert.setHeaderText(I18n.get("error.passphraseDecryptFailed"));
        if (getDialogPane().getScene() != null && getDialogPane().getScene().getWindow() != null) {
            alert.initOwner(getDialogPane().getScene().getWindow());
        }
        alert.showAndWait();
    }
    
    /**
     * Fills username and password from the selected credential. An external password command runs
     * in the background: the password field is disabled and shows a progress prompt meanwhile, and
     * only the result for the still-selected credential is applied.
     */
    private void onSavedCredentialSelected(StoredCredential selected) {
        if (selected == null) {
            credentialPasswordResolver.cancel();
            updatePasswordFieldEnablement();
            passwordField.setPromptText("");
            return;
        }
        usernameField.setText(selected.getUsername());
        if (credentialManager == null || masterPassword == null) {
            credentialPasswordResolver.cancel();
            updatePasswordFieldEnablement();
            return;
        }
        credentialPasswordResolver.resolve(credentialManager, selected, masterPassword,
            new CredentialPasswordResolver.Listener() {
                @Override
                public void started(StoredCredential credential) {
                    passwordField.clear();
                    passwordField.setPromptText(I18n.get("credential.externalCommand.running"));
                    updatePasswordFieldEnablement();
                }

                @Override
                public void resolved(StoredCredential credential, String password) {
                    updatePasswordFieldEnablement();
                    if (password != null) {
                        passwordField.setText(password);
                        // Mark that password comes from credential store
                        passwordField.setPromptText(I18n.get("connEdit.fromCredential") + ": " + credential.getName());
                    } else {
                        passwordField.setPromptText("");
                    }
                }

                @Override
                public void failed(StoredCredential credential, Exception error) {
                    updatePasswordFieldEnablement();
                    passwordField.setPromptText("");
                    showCredentialPasswordFailedAlert(error);
                }
            });
    }

    private void showCredentialPasswordFailedAlert(Exception error) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle(I18n.get("error.title"));
        alert.setHeaderText(I18n.get("connEdit.decryptFailed"));
        alert.setContentText(error.getMessage());
        if (getDialogPane().getScene() != null && getDialogPane().getScene().getWindow() != null) {
            alert.initOwner(getDialogPane().getScene().getWindow());
        }
        alert.showAndWait();
    }

    /** The password field is editable only for SSH password auth with no credential lookup running. */
    private void updatePasswordFieldEnablement() {
        boolean terminalCredentials = protocolCombo.getValue() != null
            && !protocolCombo.getValue().usesSshAuthentication();
        boolean useKey = keyAuthRadio.isSelected();
        boolean useTemporaryKey = temporaryKeyAuthRadio != null && temporaryKeyAuthRadio.isSelected();
        passwordField.setDisable(terminalCredentials || useKey || useTemporaryKey || credentialPasswordResolver.isPending());
    }

    private void updateAuthFields() {
        boolean useKey = keyAuthRadio.isSelected();
        boolean useTemporaryKey = temporaryKeyAuthRadio != null && temporaryKeyAuthRadio.isSelected();

        passwordField.setDisable(useKey || useTemporaryKey || credentialPasswordResolver.isPending());
        savedCredentialsCombo.setDisable(useKey || useTemporaryKey);
        savedSSHKeysCombo.setDisable(!useKey || useTemporaryKey);
        keyPathField.setDisable(!useKey || useTemporaryKey);
        browseKeyButton.setDisable(!useKey || useTemporaryKey);
        keyPassphraseField.setDisable(!useKey || useTemporaryKey);
        
        if (temporaryKeyArea != null) {
            temporaryKeyArea.setDisable(!useTemporaryKey);
            temporaryKeyExpirationSpinner.setDisable(!useTemporaryKey);
            temporaryKeyPermanentCheck.setDisable(!useTemporaryKey);
        }
    }
    
    private void validateForm(Button saveButton) {
        boolean localShell = protocolCombo.getValue() == ConnectionProtocol.LOCAL_SHELL;
        boolean serial = protocolCombo.getValue() == ConnectionProtocol.SERIAL;
        String hostText = hostField.getText();
        // Local shells have no host and serial connections need a port instead; everything else
        // requires a non-empty host.
        boolean valid = serial ? serialEditor.validationErrorKey() == null
            : localShell || (hostText != null && !hostText.trim().isEmpty());
        boolean telnet = protocolCombo.getValue() == ConnectionProtocol.TELNET;
        if (telnet) {
            valid = valid && telnetForm.enteredPort() > 0;
        }
        if (valid && !localShell && !serial && !telnet && connection.isTeamworkConnection()) {
            boolean hasCred = passwordAuthRadio != null && passwordAuthRadio.isSelected()
                && savedCredentialsCombo != null && savedCredentialsCombo.getValue() != null;
            boolean hasKey = keyAuthRadio != null && keyAuthRadio.isSelected() && savedSSHKeysCombo != null && savedSSHKeysCombo.getValue() != null;
            boolean hasTempKey = temporaryKeyAuthRadio != null && temporaryKeyAuthRadio.isSelected()
                && temporaryKeyArea != null && temporaryKeyArea.getText() != null && !temporaryKeyArea.getText().trim().isEmpty();
            valid = hasCred || hasKey || hasTempKey;
        }
        saveButton.setDisable(!valid);
        String serialError = serial ? serialEditor.validationErrorKey() : null;
        if (serialError != null) {
            saveButton.setTooltip(new Tooltip(I18n.get(serialError)));
        } else if (saveButton.isDisabled() && connection.isTeamworkConnection()) {
            saveButton.setTooltip(new Tooltip(I18n.get("connEdit.teamworkAuthRequired")));
        } else {
            saveButton.setTooltip(null);
        }
    }
    
    private Tab createSettingsTab() {
        Tab tab = new Tab(I18n.get("connEdit.tab.settings"));
        tab.setClosable(false);
        
        VBox vbox = new VBox(15);
        vbox.setPadding(new Insets(20));
        
        // Global vs own terminal settings: only an explicit choice of "own" switches the flag off.
        boolean ownSettings = ConnectionSettingsSupport.usesOwnTerminalSettings(connection.getSettings());
        ToggleGroup settingsChoiceGroup = new ToggleGroup();
        useGlobalSettingsRadio = new RadioButton(I18n.get("connEdit.terminalSettings.useGlobal"));
        useGlobalSettingsRadio.setToggleGroup(settingsChoiceGroup);
        ownSettingsRadio = new RadioButton(I18n.get("connEdit.terminalSettings.own"));
        ownSettingsRadio.setToggleGroup(settingsChoiceGroup);
        (ownSettings ? ownSettingsRadio : useGlobalSettingsRadio).setSelected(true);
        // The fields show what applies now: the connection's own values, or the global defaults.
        ConnectionSettings connSettings = ConnectionSettingsSupport.editorSeed(
            connection.getSettings(), globalTerminalDefaults());
        
        // Settings grid
        GridPane settingsGrid = new GridPane();
        settingsGrid.setHgap(10);
        settingsGrid.setVgap(10);
        settingsGrid.setPadding(new Insets(10));
        settingsGrid.setDisable(!ownSettings);
        
        // Font settings
        fontFamilyCombo = new ComboBox<>();
        fontFamilyCombo.getItems().addAll("Monospaced", "Courier New", "Consolas", "Monaco", "DejaVu Sans Mono");
        fontFamilyCombo.setValue(connSettings != null ? connSettings.getFontFamily() : "Monospaced");
        fontFamilyCombo.setPrefWidth(200);
        
        fontSizeSpinner = new Spinner<>(8, 72, connSettings != null ? connSettings.getFontSize() : 14);
        fontSizeSpinner.setEditable(true);
        fontSizeSpinner.setPrefWidth(80);
        
        // Colors
        foregroundColorPicker = new ColorPicker(connSettings != null ? 
                Color.web(connSettings.getForegroundColor()) : Color.WHITE);
        backgroundColorPicker = new ColorPicker(connSettings != null ? 
                Color.web(connSettings.getBackgroundColor()) : Color.BLACK);

        terminalColorsEnabledCheck = new CheckBox(I18n.get("settings.colors.terminalColors"));
        terminalColorsEnabledCheck.setSelected(connSettings == null || connSettings.isTerminalColorsEnabled());
        terminalColorsEnabledCheck.setTooltip(new javafx.scene.control.Tooltip(I18n.get("settings.colors.terminalColors.tooltip")));
        
        // Close without confirmation
        closeWithoutConfirmCheck = new CheckBox(I18n.get("connEdit.closeWithoutConfirm"));
        closeWithoutConfirmCheck.setSelected(connSettings != null && connSettings.isCloseWithoutConfirmation());
        
        // Command timestamps
        commandTimestampsCheck = new CheckBox(I18n.get("settings.terminal.commandTimestamps"));
        commandTimestampsCheck.setSelected(connSettings != null && connSettings.isCommandTimestampsEnabled());
        commandTimestampsCheck.setTooltip(new javafx.scene.control.Tooltip(I18n.get("settings.terminal.commandTimestamps.tooltip")));

        terminalEffectCombo = new ComboBox<>();
        terminalEffectCombo.setPrefWidth(220);
        TerminalEffectUiSupport.configureComboBox(terminalEffectCombo);
        TerminalEffectUiSupport.selectPlugin(terminalEffectCombo, connection.getTerminalEffectPluginId());

        terminalEffectSpeedControls = TerminalEffectUiSupport.createAnimationSpeedControls(
                connection.getTerminalEffectAnimationSpeed() != null
                        ? connection.getTerminalEffectAnimationSpeed()
                        : TerminalEffectAnimationSpeed.DEFAULT);
        terminalEffectCombo.valueProperty().addListener((obs, oldValue, newValue) -> updateTerminalEffectSpeedState());
        updateTerminalEffectSpeedState();
        
        // Theme selector
        themeCombo = new ComboBox<>();
        themeCombo.setPromptText(I18n.get("connEdit.theme"));
        themeCombo.setPrefWidth(200);
        try {
            ThemeManager tm = de.kortty.KorTTYApplication.getInstance().getThemeManager();
            if (tm != null) {
                themeCombo.getItems().add(null); // Custom
                themeCombo.getItems().addAll(tm.getThemes());
                if (connSettings != null && connSettings.getThemeId() != null) {
                    tm.getTheme(connSettings.getThemeId()).ifPresent(themeCombo::setValue);
                } else {
                    themeCombo.setValue(null);
                }
            }
        } catch (Exception e) {
            // Theme manager not available
        }
        themeCombo.setCellFactory(lv -> new javafx.scene.control.ListCell<>() {
            @Override
            protected void updateItem(Theme item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? I18n.get("theme.custom") : item.getName());
            }
        });
        themeCombo.setButtonCell(new javafx.scene.control.ListCell<>() {
            @Override
            protected void updateItem(Theme item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? I18n.get("theme.custom") : item.getName());
            }
        });
        themeCombo.valueProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal != null) {
                fontFamilyCombo.setValue(newVal.getFontFamily());
                fontSizeSpinner.getValueFactory().setValue(newVal.getFontSize());
                foregroundColorPicker.setValue(Color.web(newVal.getForegroundColor()));
                backgroundColorPicker.setValue(Color.web(newVal.getBackgroundColor()));
            }
        });
        
        // Layout
        int row = 0;
        settingsGrid.add(new Label(I18n.get("connEdit.theme")), 0, row);
        settingsGrid.add(themeCombo, 1, row++);
        
        settingsGrid.add(new Label(I18n.get("settings.font.family")), 0, row);
        settingsGrid.add(fontFamilyCombo, 1, row++);
        
        settingsGrid.add(new Label(I18n.get("settings.font.size")), 0, row);
        settingsGrid.add(fontSizeSpinner, 1, row++);
        
        settingsGrid.add(new Separator(), 0, row++, 2, 1);
        
        settingsGrid.add(new Label(I18n.get("settings.colors.foreground")), 0, row);
        settingsGrid.add(foregroundColorPicker, 1, row++);
        
        settingsGrid.add(new Label(I18n.get("connEdit.backgroundColor")), 0, row);
        settingsGrid.add(backgroundColorPicker, 1, row++);
        settingsGrid.add(terminalColorsEnabledCheck, 0, row++, 2, 1);
        
        settingsGrid.add(new Separator(), 0, row++, 2, 1);
        
        settingsGrid.add(closeWithoutConfirmCheck, 0, row++, 2, 1);
        settingsGrid.add(commandTimestampsCheck, 0, row++, 2, 1);
        
        // The fields are editable only with own settings, and always show what applies: switching to
        // the global settings shows the global values and keeps the own values typed so far, which
        // come back when switching to own settings again in this dialog.
        ownSettingsRadio.selectedProperty().addListener((obs, oldVal, newVal) -> {
            settingsGrid.setDisable(!newVal);
            if (newVal) {
                if (ownSettingsDraft != null) {
                    loadTerminalFields(ownSettingsDraft);
                }
            } else {
                ownSettingsDraft = new ConnectionSettings(connSettings);
                writeEditedTerminalSettings(ownSettingsDraft);
                loadTerminalFields(ConnectionSettingsSupport.editorSeed(null, globalTerminalDefaults()));
            }
        });

        GridPane terminalEffectGrid = new GridPane();
        terminalEffectGrid.setHgap(10);
        terminalEffectGrid.setVgap(10);
        terminalEffectGrid.setPadding(new Insets(10));
        int effectRow = 0;
        terminalEffectGrid.add(new Label(I18n.get("connection.terminalEffect")), 0, effectRow);
        terminalEffectGrid.add(terminalEffectCombo, 1, effectRow++);
        terminalEffectGrid.add(new Label(I18n.get("connection.animationSpeed")), 0, effectRow);
        terminalEffectGrid.add(terminalEffectSpeedControls.root(), 1, effectRow);

        Label terminalEffectLabel = new Label(I18n.get("connection.terminalEffect"));
        terminalEffectLabel.setStyle("-fx-font-weight: bold;");

        Label terminalBehaviorLabel = new Label(I18n.get(HighlightConnectionSupport.SECTION_KEY));
        terminalBehaviorLabel.setStyle("-fx-font-weight: bold;");
        
        vbox.getChildren().addAll(
                useGlobalSettingsRadio,
                ownSettingsRadio,
                new Label(I18n.get("connEdit.customSettingsInfo")),
                settingsGrid,
                new Separator(),
                terminalBehaviorLabel,
                createTerminalBehaviorGrid()
        );
        if (TerminalEffectUiSupport.isTerminalEffectsEnabled()) {
            vbox.getChildren().addAll(
                    new Separator(),
                    terminalEffectLabel,
                    terminalEffectGrid
            );
        }
        
        tab.setContent(vbox);
        return tab;
    }

    /** Shows {@code source}'s values in the terminal settings grid (theme first: it sets font and colors). */
    private void loadTerminalFields(ConnectionSettings source) {
        if (source == null) {
            return;
        }
        if (themeCombo != null) {
            Theme theme = null;
            try {
                ThemeManager tm = de.kortty.KorTTYApplication.getInstance().getThemeManager();
                if (tm != null && source.getThemeId() != null) {
                    theme = tm.getTheme(source.getThemeId()).orElse(null);
                }
            } catch (Exception e) {
                // Theme manager not available
            }
            themeCombo.setValue(theme);
        }
        if (fontFamilyCombo != null) fontFamilyCombo.setValue(source.getFontFamily());
        if (fontSizeSpinner != null) fontSizeSpinner.getValueFactory().setValue(source.getFontSize());
        if (foregroundColorPicker != null) foregroundColorPicker.setValue(Color.web(source.getForegroundColor()));
        if (backgroundColorPicker != null) backgroundColorPicker.setValue(Color.web(source.getBackgroundColor()));
        if (terminalColorsEnabledCheck != null) terminalColorsEnabledCheck.setSelected(source.isTerminalColorsEnabled());
        if (closeWithoutConfirmCheck != null) closeWithoutConfirmCheck.setSelected(source.isCloseWithoutConfirmation());
        if (commandTimestampsCheck != null) commandTimestampsCheck.setSelected(source.isCommandTimestampsEnabled());
    }

    /** Writes the fields of the terminal settings grid into {@code target} (own settings only). */
    private void writeEditedTerminalSettings(ConnectionSettings target) {
        Theme selTheme = themeCombo != null ? themeCombo.getValue() : null;
        if (selTheme != null) {
            selTheme.applyTo(target, isThemeFontApplyEnabled());
            target.setThemeId(selTheme.getId());
        } else {
            target.setThemeId(null);
        }
        if (fontFamilyCombo != null) target.setFontFamily(fontFamilyCombo.getValue());
        if (fontSizeSpinner != null) target.setFontSize(fontSizeSpinner.getValue());
        if (foregroundColorPicker != null) target.setForegroundColor(toHex(foregroundColorPicker.getValue()));
        if (backgroundColorPicker != null) target.setBackgroundColor(toHex(backgroundColorPicker.getValue()));
        if (terminalColorsEnabledCheck != null) target.setTerminalColorsEnabled(terminalColorsEnabledCheck.isSelected());
        if (closeWithoutConfirmCheck != null) target.setCloseWithoutConfirmation(closeWithoutConfirmCheck.isSelected());
        if (commandTimestampsCheck != null) target.setCommandTimestampsEnabled(commandTimestampsCheck.isSelected());
    }

    /** The global default terminal settings, or null when they cannot be read (tests, capture stages). */
    private static ConnectionSettings globalTerminalDefaults() {
        try {
            de.kortty.core.GlobalSettingsManager gsm = de.kortty.KorTTYApplication.getInstance().getGlobalSettingsManager();
            GlobalSettings settings = gsm != null ? gsm.getSettings() : null;
            return settings != null ? settings.getDefaultTerminalSettings() : null;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * The "Terminal behavior" section: settings of the connection's tabs and terminals that apply whether
     * or not the connection uses its own terminal settings, and also while terminal effects are switched
     * off. Holds the tab colour, the keyword highlighting rule set of the connection's panes and their
     * paste protection (warning mode and line delay).
     */
    private GridPane createTerminalBehaviorGrid() {
        String storedColor = ConnectionColorSupport.normalizeHex(connection.getTabColor());
        tabColorCheck = new CheckBox(I18n.get("connEdit.tabColor.enable"));
        tabColorCheck.setSelected(storedColor != null);
        tabColorCheck.setTooltip(new Tooltip(I18n.get("connEdit.tabColor.tooltip")));
        tabColorPicker = new ColorPicker(Color.web(
                storedColor != null ? storedColor : ConnectionColorSupport.PRESETS.get(0)));
        for (String preset : ConnectionColorSupport.PRESETS) {
            tabColorPicker.getCustomColors().add(Color.web(preset));
        }
        tabColorPicker.disableProperty().bind(tabColorCheck.selectedProperty().not());
        HBox tabColorBox = new HBox(10, tabColorCheck, tabColorPicker);
        tabColorBox.setAlignment(javafx.geometry.Pos.CENTER_LEFT);

        de.kortty.core.highlight.TerminalHighlightService service = terminalHighlightService();
        GlobalSettings globalSettings = null;
        try {
            globalSettings = de.kortty.KorTTYApplication.getInstance().getGlobalSettingsManager().getSettings();
        } catch (RuntimeException e) {
            // No settings (a test or capture stage): the default entries then name no set and the
            // paste protection a fresh installation uses.
        }
        String storedDefault = globalSettings != null ? globalSettings.getDefaultHighlightRuleSetId() : null;
        java.util.List<HighlightConnectionSupport.Choice> choices = HighlightConnectionSupport.choices(
                HighlightSettingsSupport.selectableSetIds(service),
                service != null && !service.isClosed() ? service::userSetName : null,
                HighlightConnectionSupport.defaultSetId(storedDefault, HighlightConnectionSupport.knownSets(service)),
                connection.getHighlightRuleSetId());
        highlightRuleSetCombo = new ComboBox<>();
        highlightRuleSetCombo.getItems().setAll(choices);
        highlightRuleSetCombo.setValue(HighlightConnectionSupport.selected(choices, connection.getHighlightRuleSetId()));
        highlightRuleSetCombo.setPrefWidth(280);
        highlightRuleSetCombo.setTooltip(new Tooltip(I18n.get(HighlightConnectionSupport.TOOLTIP_KEY)));

        Label highlightLabel = new Label(I18n.get(HighlightConnectionSupport.LABEL_KEY));
        highlightLabel.setTooltip(new Tooltip(I18n.get(HighlightConnectionSupport.TOOLTIP_KEY)));
        highlightLabel.setLabelFor(highlightRuleSetCombo);

        de.kortty.paste.PasteWarningMode globalPasteMode = globalSettings != null
                ? globalSettings.getPasteWarningMode() : de.kortty.paste.PasteWarningMode.DEFAULT;
        int globalLineDelay = globalSettings != null ? globalSettings.getPasteLineDelayMs() : 0;
        java.util.List<PasteConnectionSupport.ModeChoice> pasteModeChoices =
                PasteConnectionSupport.modeChoices(globalPasteMode);
        pasteWarningModeCombo = new ComboBox<>();
        pasteWarningModeCombo.getItems().setAll(pasteModeChoices);
        pasteWarningModeCombo.setValue(PasteConnectionSupport.selectedMode(pasteModeChoices, connection.getPasteWarningMode()));
        pasteWarningModeCombo.setPrefWidth(280);
        pasteWarningModeCombo.setTooltip(new Tooltip(I18n.get(PasteConnectionSupport.MODE_TOOLTIP_KEY)));
        Label pasteModeLabel = new Label(I18n.get(PasteConnectionSupport.MODE_LABEL_KEY));
        pasteModeLabel.setTooltip(new Tooltip(I18n.get(PasteConnectionSupport.MODE_TOOLTIP_KEY)));
        pasteModeLabel.setLabelFor(pasteWarningModeCombo);

        Integer storedLineDelay = connection.getPasteLineDelayMs();
        pasteLineDelayCheck = new CheckBox(I18n.get(PasteConnectionSupport.DELAY_OVERRIDE_KEY, globalLineDelay));
        pasteLineDelayCheck.setSelected(storedLineDelay != null);
        pasteLineDelayCheck.setTooltip(new Tooltip(I18n.get(PasteConnectionSupport.DELAY_TOOLTIP_KEY)));
        pasteLineDelaySpinner = new Spinner<>(0, de.kortty.paste.PastePacer.MAX_LINE_DELAY_MS,
                PasteConnectionSupport.initialLineDelay(storedLineDelay, globalLineDelay), 10);
        pasteLineDelaySpinner.setEditable(true);
        pasteLineDelaySpinner.setPrefWidth(100);
        pasteLineDelaySpinner.setTooltip(new Tooltip(I18n.get(PasteConnectionSupport.DELAY_TOOLTIP_KEY)));
        pasteLineDelaySpinner.disableProperty().bind(pasteLineDelayCheck.selectedProperty().not());
        HBox pasteLineDelayBox = new HBox(10, pasteLineDelayCheck, pasteLineDelaySpinner,
                new Label(I18n.get(PasteConnectionSupport.DELAY_UNIT_KEY)));
        pasteLineDelayBox.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        Label pasteLineDelayLabel = new Label(I18n.get(PasteConnectionSupport.DELAY_LABEL_KEY));
        pasteLineDelayLabel.setTooltip(new Tooltip(I18n.get(PasteConnectionSupport.DELAY_TOOLTIP_KEY)));
        pasteLineDelayLabel.setLabelFor(pasteLineDelaySpinner);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(10));
        int row = 0;
        Label tabColorLabel = new Label(I18n.get("connEdit.tabColor"));
        tabColorLabel.setTooltip(new Tooltip(I18n.get("connEdit.tabColor.tooltip")));
        grid.add(tabColorLabel, 0, row);
        grid.add(tabColorBox, 1, row++);
        grid.add(highlightLabel, 0, row);
        grid.add(highlightRuleSetCombo, 1, row++);
        if (service != null && !service.isClosed() && !service.isEnabled()) {
            Label disabledHint = new Label(I18n.get(HighlightConnectionSupport.DISABLED_KEY));
            disabledHint.setWrapText(true);
            disabledHint.setMaxWidth(520);
            grid.add(disabledHint, 0, row++, 2, 1);
        }
        grid.add(pasteModeLabel, 0, row);
        grid.add(pasteWarningModeCombo, 1, row++);
        grid.add(pasteLineDelayLabel, 0, row);
        grid.add(pasteLineDelayBox, 1, row++);
        if (connection.isTeamworkConnection()) {
            Label teamworkHint = new Label(I18n.get(PasteConnectionSupport.TEAMWORK_KEY));
            teamworkHint.setWrapText(true);
            teamworkHint.setMaxWidth(520);
            grid.add(teamworkHint, 0, row++, 2, 1);
        }
        row = addIsolationRows(grid, row, globalSettings);
        return grid;
    }

    /**
     * The "Session isolation" rows below the paste protection: the isolation level, the strict terminal
     * mode and the incognito switch, with a hint when the chosen level cannot be had here.
     *
     * @return the next free row
     */
    private int addIsolationRows(GridPane grid, int row, GlobalSettings globalSettings) {
        de.kortty.policy.EffectivePolicy policy = de.kortty.policy.PolicyManager.effective();
        de.kortty.isolation.IsolationLevel floor = policy.isolationFloor();
        isolationDefaultLevel = de.kortty.isolation.IsolationSettings.resolve(
            globalSettings, isolationDefaultsProbe(), floor).level();

        Label section = new Label(I18n.get(IsolationConnectionSupport.SECTION_KEY));
        section.setStyle("-fx-font-weight: bold;");
        grid.add(section, 0, row++, 2, 1);

        java.util.List<IsolationConnectionSupport.LevelChoice> levelChoices = IsolationConnectionSupport.levelChoices(
            globalSettings != null ? globalSettings.getConnectionIsolationDefault() : null,
            connection.getGroup(),
            globalSettings != null ? globalSettings::getConnectionGroupIsolationLevel : null,
            floor);
        isolationLevelCombo = new ComboBox<>();
        isolationLevelCombo.getItems().setAll(levelChoices);
        isolationLevelCombo.setValue(IsolationConnectionSupport.selectedLevel(levelChoices, connection.getIsolationLevel()));
        isolationLevelCombo.setPrefWidth(280);
        isolationLevelCombo.setTooltip(new Tooltip(I18n.get(IsolationConnectionSupport.LEVEL_TOOLTIP_KEY)));
        de.kortty.policy.PolicyUiSupport.lockIf(isolationLevelCombo, levelChoices.size() <= 1);
        Label levelLabel = new Label(I18n.get(IsolationConnectionSupport.LEVEL_LABEL_KEY));
        levelLabel.setTooltip(new Tooltip(I18n.get(IsolationConnectionSupport.LEVEL_TOOLTIP_KEY)));
        levelLabel.setLabelFor(isolationLevelCombo);
        grid.add(levelLabel, 0, row);
        grid.add(isolationLevelCombo, 1, row++);

        isolationHint = new Label();
        isolationHint.setWrapText(true);
        isolationHint.setMaxWidth(520);
        isolationHint.setStyle("-fx-text-fill: #d97706;");
        isolationHint.managedProperty().bind(isolationHint.visibleProperty());
        grid.add(isolationHint, 1, row++);
        isolationLevelCombo.valueProperty().addListener((obs, old, value) -> updateIsolationHint());
        protocolCombo.valueProperty().addListener((obs, old, value) -> updateIsolationHint());
        updateIsolationHint();

        java.util.List<IsolationConnectionSupport.StrictChoice> strictChoices = IsolationConnectionSupport.strictChoices();
        strictModeCombo = new ComboBox<>();
        strictModeCombo.getItems().setAll(strictChoices);
        strictModeCombo.setValue(IsolationConnectionSupport.selectedStrict(strictChoices, connection.getStrictTerminalMode()));
        strictModeCombo.setPrefWidth(280);
        strictModeCombo.setTooltip(new Tooltip(I18n.get(IsolationConnectionSupport.STRICT_TOOLTIP_KEY)));
        Label strictLabel = new Label(I18n.get(IsolationConnectionSupport.STRICT_LABEL_KEY));
        strictLabel.setTooltip(new Tooltip(I18n.get(IsolationConnectionSupport.STRICT_TOOLTIP_KEY)));
        strictLabel.setLabelFor(strictModeCombo);
        grid.add(strictLabel, 0, row);
        grid.add(strictModeCombo, 1, row++);

        incognitoCheck = new CheckBox(I18n.get(IsolationConnectionSupport.INCOGNITO_KEY));
        incognitoCheck.setTooltip(new Tooltip(I18n.get(policy.incognitoSessionsAllowed()
            ? IsolationConnectionSupport.INCOGNITO_TOOLTIP_KEY : IsolationConnectionSupport.INCOGNITO_DENIED_KEY)));
        incognitoCheck.setSelected(connection.isIncognito() && policy.incognitoSessionsAllowed());
        if (!de.kortty.policy.PolicyUiSupport.lockIf(incognitoCheck, !policy.incognitoSessionsAllowed())
                && connection.isTeamworkConnection()) {
            // A shared file cannot make your sessions incognito; the note below says so.
            incognitoCheck.setDisable(true);
        }
        grid.add(incognitoCheck, 1, row++);

        if (connection.isTeamworkConnection()) {
            Label teamworkHint = new Label(I18n.get(IsolationConnectionSupport.TEAMWORK_KEY));
            teamworkHint.setWrapText(true);
            teamworkHint.setMaxWidth(520);
            grid.add(teamworkHint, 0, row++, 2, 1);
        }
        return row;
    }

    /** A stand-in for the edited connection without a level of its own, to name what the default gives. */
    private ServerConnection isolationDefaultsProbe() {
        ServerConnection probe = ServerConnection.copyForAuth(connection);
        probe.setIsolationLevel(null);
        return probe;
    }

    /** Says under the isolation dropdown when the chosen level cannot be had for the chosen protocol or here. */
    private void updateIsolationHint() {
        if (isolationHint == null || isolationLevelCombo == null) {
            return;
        }
        de.kortty.isolation.IsolationLevel chosen = IsolationConnectionSupport.storedLevel(isolationLevelCombo.getValue());
        de.kortty.isolation.IsolationLevel effective = chosen != null ? chosen : isolationDefaultLevel;
        de.kortty.isolation.sandbox.SandboxSupport.Availability availability =
            de.kortty.isolation.sandbox.SandboxSupport.cachedAvailability();
        String reason = availability != null && !availability.available()
            ? de.kortty.isolation.sandbox.LocalProcessSandbox.reason(availability) : null;
        String text = IsolationConnectionSupport.hint(protocolCombo.getValue(), effective, reason);
        isolationHint.setText(text != null ? text : "");
        isolationHint.setVisible(text != null);
        if (availability == null && effective == de.kortty.isolation.IsolationLevel.SANDBOX) {
            // The sandbox self-test has not run in this session yet: run it off the FX thread, then say.
            Thread probe = new Thread(() -> {
                de.kortty.isolation.sandbox.SandboxSupport.availability();
                javafx.application.Platform.runLater(this::updateIsolationHint);
            }, "Sandbox-SelfTest");
            probe.setDaemon(true);
            probe.start();
        }
    }

    private static de.kortty.core.highlight.TerminalHighlightService terminalHighlightService() {
        try {
            de.kortty.KorTTYApplication app = de.kortty.KorTTYApplication.getInstance();
            return app != null ? app.getTerminalHighlightService() : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private void updateTerminalEffectSpeedState() {
        String pluginId = TerminalEffectUiSupport.selectedPluginId(terminalEffectCombo);
        boolean enabled = pluginId != null;
        if (terminalEffectSpeedControls != null) {
            terminalEffectSpeedControls.setDisable(!enabled);
        }
    }

    private void saveTerminalEffectSettings() {
        if (!TerminalEffectUiSupport.isTerminalEffectsEnabled()) {
            return;
        }
        String pluginId = TerminalEffectUiSupport.selectedPluginId(terminalEffectCombo);
        connection.setTerminalEffectPluginId(pluginId);
        connection.setTerminalEffectAnimationSpeed(TerminalEffectUiSupport.animationSpeedForStorage(
                pluginId,
                terminalEffectSpeedControls != null
                        ? terminalEffectSpeedControls.getValue()
                        : TerminalEffectAnimationSpeed.DEFAULT));
    }
    
    private void browseForKey() {
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle(I18n.get("connEdit.selectPrivateKey"));
        
        // Start in .ssh directory if it exists
        File sshDir = new File(System.getProperty("user.home"), ".ssh");
        if (sshDir.exists()) {
            fileChooser.setInitialDirectory(sshDir);
        }
        
        fileChooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter(I18n.get("connEdit.allFiles"), "*.*"),
                new FileChooser.ExtensionFilter(I18n.get("connEdit.pemFiles"), "*.pem"),
                new FileChooser.ExtensionFilter(I18n.get("connEdit.privateKeys"), "id_rsa", "id_ed25519", "id_ecdsa")
        );
        
        File file = fileChooser.showOpenDialog(getDialogPane().getScene().getWindow());
        if (file != null) {
            keyPathField.setText(file.getAbsolutePath());
        }
    }

    
    private String toHex(Color color) {
        return String.format("#%02X%02X%02X",
                (int) (color.getRed() * 255),
                (int) (color.getGreen() * 255),
                (int) (color.getBlue() * 255));
    }

    private boolean isThemeFontApplyEnabled() {
        try {
            var gs = de.kortty.KorTTYApplication.getInstance().getGlobalSettingsManager().getSettings();
            return gs != null && gs.isApplyThemeFonts();
        } catch (Exception e) {
            return false;
        }
    }

    
    private Tab createTunnelsTab() {
        Tab tab = new Tab(I18n.get("connEdit.tab.tunnels"));
        tab.setClosable(false);
        
        VBox vbox = new VBox(15);
        vbox.setPadding(new Insets(20));
        
        // The tunnels are edited on copies and stored on Save; Cancel leaves them as they were.
        editedTunnels = javafx.collections.FXCollections.observableArrayList(
            TunnelEditSupport.workingCopies(connection.getSshTunnels()));

        // Switches every tunnel of the connection at once; a dash means only some are enabled.
        enableTunnelsCheck = new CheckBox(I18n.get("connEdit.enableTunnels"));
        enableTunnelsCheck.setTooltip(new Tooltip(I18n.get("connEdit.enableTunnelsTooltip")));
        
        // Tunnel list with better display
        Label label = new Label(I18n.get("connEdit.configuredTunnels"));
        ListView<de.kortty.model.SSHTunnel> tunnelList = new ListView<>(editedTunnels);
        tunnelList.setCellFactory(lv -> new ListCell<de.kortty.model.SSHTunnel>() {
            @Override
            protected void updateItem(de.kortty.model.SSHTunnel tunnel, boolean empty) {
                super.updateItem(tunnel, empty);
                setText(empty || tunnel == null ? null : TunnelEditSupport.listText(tunnel));
            }
        });

        Runnable syncEnableTunnels = () -> {
            TunnelEditSupport.SwitchState state = TunnelEditSupport.switchState(editedTunnels);
            enableTunnelsCheck.setDisable(editedTunnels.isEmpty());
            enableTunnelsCheck.setIndeterminate(state == TunnelEditSupport.SwitchState.SOME);
            enableTunnelsCheck.setSelected(state == TunnelEditSupport.SwitchState.ALL);
        };
        editedTunnels.addListener((javafx.collections.ListChangeListener<de.kortty.model.SSHTunnel>) change ->
            syncEnableTunnels.run());
        enableTunnelsCheck.setOnAction(e -> {
            // A click leaves the box ticked or unticked (from the dash it ticks); every tunnel follows.
            TunnelEditSupport.setAllEnabled(editedTunnels, enableTunnelsCheck.isSelected());
            tunnelList.refresh();
            syncEnableTunnels.run();
        });
        syncEnableTunnels.run();
        
        // Buttons for add/edit/remove
        HBox buttonBox = new HBox(10);
        Button addButton = new Button(I18n.get("dialog.add"));
        Button editButton = new Button(I18n.get("dialog.edit"));
        Button removeButton = new Button(I18n.get("connEdit.remove"));
        
        addButton.setOnAction(e -> {
            TunnelEditDialog dialog = new TunnelEditDialog((Stage) getDialogPane().getScene().getWindow(), null);
            dialog.showAndWait().ifPresent(editedTunnels::add);
        });
        
        editButton.setDisable(true);
        removeButton.setDisable(true);
        
        tunnelList.getSelectionModel().selectedItemProperty().addListener((obs, old, newVal) -> {
            boolean selected = newVal != null;
            editButton.setDisable(!selected);
            removeButton.setDisable(!selected);
        });
        
        editButton.setOnAction(e -> {
            int index = tunnelList.getSelectionModel().getSelectedIndex();
            if (index >= 0) {
                de.kortty.model.SSHTunnel copy = de.kortty.core.SshTunnelManager.copyOf(editedTunnels.get(index));
                TunnelEditDialog dialog = new TunnelEditDialog((Stage) getDialogPane().getScene().getWindow(), copy);
                dialog.showAndWait().ifPresent(editedTunnel -> editedTunnels.set(index, editedTunnel));
            }
        });
        
        removeButton.setOnAction(e -> {
            int index = tunnelList.getSelectionModel().getSelectedIndex();
            if (index >= 0) {
                Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
                confirm.setTitle(I18n.get("connEdit.removeTunnel.title"));
                confirm.setHeaderText(I18n.get("connEdit.removeTunnel.header"));
                confirm.setContentText(I18n.get("connEdit.removeTunnel.content"));
                
                confirm.showAndWait().ifPresent(buttonType -> {
                    if (buttonType == ButtonType.OK) {
                        editedTunnels.remove(index);
                    }
                });
            }
        });
        
        buttonBox.getChildren().addAll(addButton, editButton, removeButton);
        
        Label infoLabel = new Label(I18n.get("connEdit.tunnelInfo"));
        infoLabel.setStyle("-fx-font-size: 0.7692em; -fx-text-fill: gray;");
        infoLabel.setWrapText(true);
        
        vbox.getChildren().addAll(enableTunnelsCheck, new Separator(), label, tunnelList, buttonBox, infoLabel);
        VBox.setVgrow(tunnelList, Priority.ALWAYS);
        
        tab.setContent(vbox);
        return tab;
    }
    
    private MenuButton agentMenu(TextField field) {
        MenuButton menu = new MenuButton(I18n.get("connEdit.sshAgent"));
        MenuItem openssh = new MenuItem("OpenSSH");
        openssh.setOnAction(event -> field.setText(de.kortty.core.SystemSshAgent.OPENSSH));
        menu.getItems().add(openssh);
        if (com.sun.jna.Platform.isWindows()) {
            MenuItem pageant = new MenuItem("Pageant");
            pageant.setOnAction(event -> field.setText(de.kortty.core.SystemSshAgent.PAGEANT));
            menu.getItems().add(pageant);
        }
        menu.disableProperty().bind(field.disabledProperty());
        return menu;
    }

    private void moveAdditionalHop(int direction) {
        int index = additionalJumpList.getSelectionModel().getSelectedIndex();
        int destination = index + direction;
        if (index >= 0 && destination >= 0 && destination < additionalJumpList.getItems().size()) {
            var hop = additionalJumpList.getItems().remove(index);
            additionalJumpList.getItems().add(destination, hop);
            additionalJumpList.getSelectionModel().select(destination);
        }
    }

    private java.util.Optional<de.kortty.model.JumpServer> editAdditionalHop(de.kortty.model.JumpServer original) {
        var hop = original.copyHop();
        Dialog<de.kortty.model.JumpServer> editor = new Dialog<>();
        editor.initOwner(getDialogPane().getScene().getWindow());
        editor.setTitle(I18n.get("connEdit.jumpAdditionalHops"));
        TextField host = new TextField(hop.getHost());
        Spinner<Integer> port = new Spinner<>(1, 65535, hop.getPort());
        port.setEditable(true);
        TextField user = new TextField(hop.getUsername());
        ComboBox<AuthMethod> auth = new ComboBox<>();
        auth.getItems().setAll(AuthMethod.PASSWORD, AuthMethod.PUBLIC_KEY);
        auth.setValue(hop.getAuthMethod());
        TextField key = new TextField(hop.getPrivateKeyPath());
        PasswordField secret = new PasswordField();
        secret.setPromptText(I18n.get("connEdit.jumpPasswordStored"));
        CheckBox clear = new CheckBox(I18n.get("connEdit.jumpClearPassphrase"));
        clear.disableProperty().bind(auth.valueProperty().isNotEqualTo(AuthMethod.PUBLIC_KEY));
        key.disableProperty().bind(auth.valueProperty().isNotEqualTo(AuthMethod.PUBLIC_KEY));
        GridPane fields = new GridPane();
        fields.setHgap(10); fields.setVgap(8);
        fields.addRow(0, new Label(I18n.get("connEdit.jumpHost")), host);
        fields.addRow(1, new Label(I18n.get("common.port")), port);
        fields.addRow(2, new Label(I18n.get("common.username")), user);
        fields.addRow(3, new Label(I18n.get("connEdit.jumpAuthMethod")), auth);
        fields.addRow(4, new Label(I18n.get("connEdit.jumpKeyPath")), new HBox(5, key, agentMenu(key)));
        fields.addRow(5, new Label(I18n.get("connEdit.jumpPasswordOrPassphrase")), secret);
        fields.add(clear, 1, 6);
        editor.getDialogPane().setContent(fields);
        editor.getDialogPane().getButtonTypes().setAll(ButtonType.OK, ButtonType.CANCEL);
        editor.getDialogPane().lookupButton(ButtonType.OK).disableProperty().bind(
            host.textProperty().isEmpty().or(user.textProperty().isEmpty()));
        editor.getDialogPane().lookupButton(ButtonType.OK).addEventFilter(javafx.event.ActionEvent.ACTION, event -> {
            try {
                port.commitValue();
                hop.setHost(host.getText().strip()); hop.setPort(port.getValue()); hop.setUsername(user.getText().strip());
                if (hop.getHost().isEmpty() || hop.getUsername().isEmpty()) { event.consume(); return; }
                hop.setAuthMethod(auth.getValue());
                if (!java.util.Objects.equals(hop.getPrivateKeyPath(), key.getText()) || clear.isSelected()) hop.setEncryptedKeyPassphrase(null);
                hop.setPrivateKeyPath(key.getText());
                if (!secret.getText().isEmpty()) {
                    char[] vault = masterPassword != null ? masterPassword : VaultUnlockSupport.masterPasswordOrOfferUnlock(
                        editor.getDialogPane().getScene().getWindow(), I18n.get("connEdit.jumpPasswordVaultLocked"));
                    if (vault == null) { event.consume(); return; }
                    String encrypted = new EncryptionService().encryptPassword(secret.getText(), vault);
                    if (auth.getValue() == AuthMethod.PUBLIC_KEY) hop.setEncryptedKeyPassphrase(encrypted);
                    else hop.setEncryptedPassword(encrypted);
                }
            } catch (Exception ex) {
                event.consume();
                new Alert(Alert.AlertType.WARNING, I18n.get("connEdit.jumpPasswordSaveFailed", ""), ButtonType.OK).showAndWait();
            }
        });
        editor.setResultConverter(button -> button == ButtonType.OK ? hop : null);
        DialogThemeHelper.applyTheme(editor);
        return editor.showAndWait();
    }

    private Tab createJumpServerTab() {
        Tab tab = new Tab(I18n.get("connEdit.tab.jumpServer"));
        tab.setClosable(false);
        
        VBox vbox = new VBox(15);
        vbox.setPadding(new Insets(20));
        
        // Enable jump server checkbox
        enableJumpCheck = new CheckBox(I18n.get("connEdit.enableJump"));
        de.kortty.model.JumpServer jumpServer = connection.getJumpServer();
        enableJumpCheck.setSelected(jumpServer != null && jumpServer.isEnabled());
        
        // Jump server configuration
        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setDisable(jumpServer == null || !jumpServer.isEnabled());
        
        jumpHostField = new TextField();
        jumpHostField.setPromptText(I18n.get("connEdit.jumpHostPrompt"));
        if (jumpServer != null) jumpHostField.setText(jumpServer.getHost());

        jumpPortSpinner = new Spinner<>(1, 65535, jumpServer != null ? jumpServer.getPort() : 22);
        jumpPortSpinner.setEditable(true);
        jumpPortSpinner.setPrefWidth(80);

        jumpUserField = new TextField();
        jumpUserField.setPromptText(I18n.get("common.username"));
        if (jumpServer != null) jumpUserField.setText(jumpServer.getUsername());

        // Auth method: password, or an unencrypted key file. The stored password is never shown
        // back; an empty password field on save means "keep the stored one".
        jumpAuthCombo = new ComboBox<>();
        jumpAuthCombo.getItems().addAll(de.kortty.model.AuthMethod.PASSWORD, de.kortty.model.AuthMethod.PUBLIC_KEY);
        jumpAuthCombo.setValue(jumpServer != null && jumpServer.getAuthMethod() == de.kortty.model.AuthMethod.PUBLIC_KEY
            ? de.kortty.model.AuthMethod.PUBLIC_KEY : de.kortty.model.AuthMethod.PASSWORD);
        jumpAuthCombo.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(de.kortty.model.AuthMethod m) {
                if (m == null) return "";
                return m == de.kortty.model.AuthMethod.PUBLIC_KEY
                    ? I18n.get("connEdit.jumpAuth.key") : I18n.get("connEdit.jumpAuth.password");
            }
            @Override public de.kortty.model.AuthMethod fromString(String s) { return null; }
        });

        jumpPasswordField = new PasswordField();
        jumpPasswordField.setPromptText(jumpServer != null && jumpServer.getEncryptedPassword() != null
            && !jumpServer.getEncryptedPassword().isBlank()
            ? I18n.get("connEdit.jumpPasswordStored") : I18n.get("connEdit.passwordOptional"));

        jumpKeyPassphraseField = new PasswordField();
        jumpKeyPassphraseField.setPromptText(jumpServer != null && jumpServer.getEncryptedKeyPassphrase() != null
            ? I18n.get("connEdit.jumpPasswordStored") : I18n.get("connEdit.passwordOptional"));
        clearJumpKeyPassphrase = new CheckBox(I18n.get("connEdit.jumpClearPassphrase"));
        jumpKeyPassphraseField.disableProperty().bind(clearJumpKeyPassphrase.selectedProperty());
        jumpKeyPathField = new TextField();
        jumpKeyPathField.setPromptText(I18n.get("connEdit.jumpKeyPathPrompt"));
        if (jumpServer != null && jumpServer.getPrivateKeyPath() != null) {
            jumpKeyPathField.setText(jumpServer.getPrivateKeyPath());
        }
        Button jumpKeyBrowse = new Button(I18n.get("connEdit.browse"));
        jumpKeyBrowse.setOnAction(e -> {
            javafx.stage.FileChooser chooser = new javafx.stage.FileChooser();
            chooser.setTitle(I18n.get("connEdit.jumpKeyPathPrompt"));
            java.io.File sshDir = new java.io.File(System.getProperty("user.home"), ".ssh");
            if (sshDir.isDirectory()) chooser.setInitialDirectory(sshDir);
            java.io.File chosen = chooser.showOpenDialog(getDialogPane().getScene().getWindow());
            if (chosen != null) jumpKeyPathField.setText(chosen.getAbsolutePath());
        });
        HBox jumpKeyBox = new HBox(10, jumpKeyPathField, jumpKeyBrowse, agentMenu(jumpKeyPathField));
        HBox.setHgrow(jumpKeyPathField, Priority.ALWAYS);

        // Only the fields of the selected method are enabled.
        Runnable syncAuthFields = () -> {
            boolean key = jumpAuthCombo.getValue() == de.kortty.model.AuthMethod.PUBLIC_KEY;
            jumpPasswordField.setDisable(key);
            jumpKeyPathField.setDisable(!key);
            jumpKeyBrowse.setDisable(!key);
            jumpKeyPassphraseField.setVisible(key);
            clearJumpKeyPassphrase.setDisable(!key);
        };
        jumpAuthCombo.valueProperty().addListener((obs, o, n) -> syncAuthFields.run());
        syncAuthFields.run();
        
        int row = 0;
        grid.add(new Label(I18n.get("connEdit.jumpHost")), 0, row);
        HBox hostBox = new HBox(10);
        hostBox.getChildren().addAll(jumpHostField, new Label(I18n.get("common.port") + ":"), jumpPortSpinner);
        grid.add(hostBox, 1, row++);
        
        grid.add(new Label(I18n.get("common.username") + ":"), 0, row);
        grid.add(jumpUserField, 1, row++);
        
        grid.add(new Label(I18n.get("connEdit.jumpAuthMethod")), 0, row);
        grid.add(jumpAuthCombo, 1, row++);

        grid.add(new Label(I18n.get("common.password") + ":"), 0, row);
        grid.add(jumpPasswordField, 1, row++);

        grid.add(new Label(I18n.get("connEdit.jumpKeyPath")), 0, row);
        grid.add(jumpKeyBox, 1, row++);
        grid.add(new Label(I18n.get("connEdit.jumpKeyPassphrase")), 0, row);
        grid.add(new VBox(4, jumpKeyPassphraseField, clearJumpKeyPassphrase), 1, row++);

        enableJumpCheck.selectedProperty().addListener((obs, old, newVal) -> {
            grid.setDisable(!newVal);
        });

        Label infoLabel = new Label(I18n.get("connEdit.jumpInfo"));
        infoLabel.setStyle("-fx-font-size: 0.7692em; -fx-text-fill: gray;");
        infoLabel.setWrapText(true);

        // Mosh sessions are UDP and cannot ride the bastion's TCP tunnel; the connectors refuse
        // the combination at connect time. Surface that here as soon as it is configured.
        Label moshWarningLabel = new Label(I18n.get("connEdit.jumpMoshWarning"));
        moshWarningLabel.setStyle("-fx-font-size: 0.7692em; -fx-text-fill: #e67e22;");
        moshWarningLabel.setWrapText(true);
        Runnable syncMoshWarning = () -> {
            ConnectionProtocol protocol = protocolCombo.getValue();
            boolean mosh = protocol == ConnectionProtocol.MOSH || protocol == ConnectionProtocol.MOSH_CLIENT;
            boolean show = mosh && enableJumpCheck.isSelected();
            moshWarningLabel.setVisible(show);
            moshWarningLabel.setManaged(show);
        };
        protocolCombo.valueProperty().addListener((obs, old, newVal) -> syncMoshWarning.run());
        enableJumpCheck.selectedProperty().addListener((obs, old, newVal) -> syncMoshWarning.run());
        syncMoshWarning.run();

        additionalJumpList = new ListView<>();
        additionalJumpList.setPrefHeight(105);
        if (jumpServer != null) additionalJumpList.getItems().setAll(jumpServer.getAdditionalHops().stream()
            .map(de.kortty.model.JumpServer::copyHop).toList());
        Button addHop = new Button(I18n.get("dialog.add"));
        Button editHop = new Button(I18n.get("dialog.edit"));
        Button removeHop = new Button(I18n.get("connEdit.remove"));
        Button upHop = new Button("↑");
        Button downHop = new Button("↓");
        addHop.setOnAction(event -> {
            if (additionalJumpList.getItems().size() < de.kortty.model.JumpServer.MAX_HOPS - 1)
                editAdditionalHop(new de.kortty.model.JumpServer()).ifPresent(additionalJumpList.getItems()::add);
        });
        editHop.setOnAction(event -> {
            int index = additionalJumpList.getSelectionModel().getSelectedIndex();
            if (index >= 0) editAdditionalHop(additionalJumpList.getItems().get(index))
                .ifPresent(hop -> additionalJumpList.getItems().set(index, hop));
        });
        removeHop.setOnAction(event -> {
            int index = additionalJumpList.getSelectionModel().getSelectedIndex();
            if (index >= 0) additionalJumpList.getItems().remove(index);
        });
        upHop.setOnAction(event -> moveAdditionalHop(-1));
        downHop.setOnAction(event -> moveAdditionalHop(1));
        VBox routeBox = new VBox(5, new Label(I18n.get("connEdit.jumpAdditionalHops")), additionalJumpList,
            new HBox(6, addHop, editHop, removeHop, upHop, downHop));
        routeBox.disableProperty().bind(enableJumpCheck.selectedProperty().not());
        vbox.getChildren().addAll(enableJumpCheck, new Separator(), grid, routeBox, moshWarningLabel, infoLabel);

        tab.setContent(vbox);
        return tab;
    }
    
    private Tab createLoggingTab() {
        Tab tab = new Tab(I18n.get("connEdit.tab.logging"));
        tab.setClosable(false);
        
        VBox vbox = new VBox(15);
        vbox.setPadding(new Insets(20));
        
        // Enable logging checkbox
        enableLoggingCheck = new CheckBox(I18n.get("connEdit.enableLogging"));
        de.kortty.model.TerminalLogConfig logConfig = connection.getLogConfig();
        enableLoggingCheck.setSelected(logConfig != null && logConfig.isEnabled());
        
        // Logging configuration
        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setDisable(logConfig == null || !logConfig.isEnabled());
        
        // Target directory — the file names themselves are generated, not configured.
        logFilePathField = new TextField();
        logFilePathField.setPromptText(de.kortty.core.TerminalLogger.defaultDirectory().toString());
        logFilePathField.setPrefWidth(300);
        if (logConfig != null) {
            logFilePathField.setText(logConfig.getLogDirectoryPath());
        }

        Button browseLogButton = new Button(I18n.get("connEdit.browse"));
        browseLogButton.setOnAction(e -> browseForLogDirectory());

        // Max file size
        maxFileSizeMBSpinner = new Spinner<>(1, 1000, logConfig != null ? logConfig.getMaxFileSizeMB() : 10);
        maxFileSizeMBSpinner.setEditable(true);
        maxFileSizeMBSpinner.setPrefWidth(100);

        // Log format
        logFormatCombo = new ComboBox<>();
        logFormatCombo.getItems().addAll(de.kortty.model.TerminalLogConfig.LogFormat.values());
        logFormatCombo.setValue(logConfig != null ? logConfig.getFormat() : de.kortty.model.TerminalLogConfig.LogFormat.PLAIN_TEXT);
        logFormatCombo.setPrefWidth(200);

        logUsernameCheck = new CheckBox(I18n.get("connEdit.log.username"));
        logUsernameCheck.setSelected(logConfig != null && logConfig.isIncludeUsername());
        logDirectoryModeCombo = new ComboBox<>();
        logDirectoryModeCombo.getItems().setAll(de.kortty.model.TerminalLogConfig.DirectoryMode.values());
        logDirectoryModeCombo.setValue(logConfig != null ? logConfig.getDirectoryMode()
            : de.kortty.model.TerminalLogConfig.DirectoryMode.NONE);
        logDirectoryModeCombo.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(de.kortty.model.TerminalLogConfig.DirectoryMode mode) {
                return mode == null ? "" : I18n.get("connEdit.log.directoryMode." + mode.name());
            }
            @Override public de.kortty.model.TerminalLogConfig.DirectoryMode fromString(String text) { return null; }
        });
        var loggingPolicy = de.kortty.policy.PolicyManager.effective().logging();
        if (loggingPolicy.terminalIncludeUsername() != null) {
            logUsernameCheck.setSelected(loggingPolicy.terminalIncludeUsername());
            logUsernameCheck.setDisable(true);
            logUsernameCheck.setTooltip(new Tooltip(I18n.get("journal.options.managed")));
        }
        if (loggingPolicy.terminalDirectoryMode() != null) {
            logDirectoryModeCombo.setValue(loggingPolicy.terminalDirectoryMode());
            logDirectoryModeCombo.setDisable(true);
            logDirectoryModeCombo.setTooltip(new Tooltip(I18n.get("journal.options.managed")));
        }

        logCompressCheck = new CheckBox(I18n.get("connEdit.log.compress"));
        logCompressCheck.setSelected(logConfig == null || logConfig.isCompress());
        logCompressCheck.setTooltip(new Tooltip(I18n.get("connEdit.log.compress.hint")));

        logRotateDailyCheck = new CheckBox(I18n.get("connEdit.log.rotateDaily"));
        logRotateDailyCheck.setSelected(logConfig == null || logConfig.isRotateDaily());

        logRetentionDaysSpinner = new Spinner<>(0, 3650, logConfig != null
            ? logConfig.getRetentionDays() : de.kortty.model.TerminalLogConfig.DEFAULT_RETENTION_DAYS);
        logRetentionDaysSpinner.setEditable(true);
        logRetentionDaysSpinner.setPrefWidth(100);
        logRetentionDaysSpinner.setTooltip(new Tooltip(I18n.get("connEdit.log.retention.hint")));

        // The naming scheme is not guessable from the controls, so show a real example.
        logNamePreviewLabel = new Label();
        logNamePreviewLabel.setStyle("-fx-font-family: monospace; -fx-text-fill: gray;");
        Runnable refreshPreview = () -> logNamePreviewLabel.setText(previewLogFileName());
        refreshPreview.run();
        logFormatCombo.valueProperty().addListener((obs, old, value) -> refreshPreview.run());
        logCompressCheck.selectedProperty().addListener((obs, old, value) -> refreshPreview.run());

        // Layout
        int row = 0;
        grid.add(new Label(I18n.get("connEdit.log.directory")), 0, row);
        HBox logPathBox = new HBox(10);
        logPathBox.getChildren().addAll(logFilePathField, browseLogButton);
        grid.add(logPathBox, 1, row++);

        grid.add(new Label(I18n.get("connEdit.format")), 0, row);
        grid.add(logFormatCombo, 1, row++);

        grid.add(new Label(I18n.get("connEdit.log.namePreview")), 0, row);
        grid.add(logNamePreviewLabel, 1, row++);

        grid.add(new Label(I18n.get("connEdit.maxFileSize")), 0, row);
        HBox sizeBox = new HBox(10);
        sizeBox.getChildren().addAll(maxFileSizeMBSpinner, new Label("MB"));
        grid.add(sizeBox, 1, row++);

        grid.add(new Label(I18n.get("connEdit.log.retention")), 0, row);
        HBox retentionBox = new HBox(10);
        retentionBox.getChildren().addAll(logRetentionDaysSpinner,
            new Label(I18n.get("connEdit.log.retention.unit")));
        grid.add(retentionBox, 1, row++);

        grid.add(logUsernameCheck, 1, row++);
        grid.add(new Label(I18n.get("connEdit.log.directoryMode")), 0, row);
        grid.add(logDirectoryModeCombo, 1, row++);
        grid.add(logRotateDailyCheck, 1, row++);
        grid.add(logCompressCheck, 1, row++);

        // Enable/disable grid based on checkbox
        enableLoggingCheck.selectedProperty().addListener((obs, old, newVal) -> {
            grid.setDisable(!newVal);
        });
        
        Label infoLabel = new Label(I18n.get("connEdit.loggingInfo"));
        infoLabel.setStyle("-fx-font-size: 0.7692em; -fx-text-fill: gray;");
        infoLabel.setWrapText(true);
        
        vbox.getChildren().addAll(enableLoggingCheck, new Separator(), grid, infoLabel);
        
        tab.setContent(vbox);
        return tab;
    }
    
    private Tab createJournalTab() {
        Tab tab = new Tab(I18n.get("connEdit.tab.journal"));
        tab.setClosable(false);

        VBox vbox = new VBox(15);
        vbox.setPadding(new Insets(20));

        de.kortty.model.SessionJournalConfig journalConfig = connection.getSessionJournalConfig();
        de.kortty.policy.EffectivePolicy policy = de.kortty.policy.PolicyManager.effective();
        boolean enforced = policy.sessionJournalEnforced();

        enableJournalCheck = new CheckBox(I18n.get("connEdit.journal.enable"));
        enableJournalCheck.setSelected((journalConfig != null && journalConfig.isEnabled()) || enforced);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setDisable(!enableJournalCheck.isSelected());

        journalCaptureInputCheck = new CheckBox(I18n.get("connEdit.journal.captureInput"));
        journalCaptureInputCheck.setSelected(journalConfig == null || journalConfig.isCaptureInput());

        journalAiSummariesCheck = new CheckBox(I18n.get("connEdit.journal.aiSummaries"));
        journalAiSummariesCheck.setSelected(journalConfig == null || journalConfig.isAiSummariesEnabled());

        journalSummaryIntervalSpinner = new Spinner<>(0, 240,
            journalConfig != null ? journalConfig.getSummaryIntervalMinutes() : 0);
        journalSummaryIntervalSpinner.setEditable(true);
        journalSummaryIntervalSpinner.setPrefWidth(100);
        journalSummaryIntervalSpinner.disableProperty().bind(
            journalAiSummariesCheck.selectedProperty().not());

        journalMaxSizeMBSpinner = new Spinner<>(1, 1000,
            journalConfig != null ? journalConfig.getMaxLogSizeMB() : 25);
        journalMaxSizeMBSpinner.setEditable(true);
        journalMaxSizeMBSpinner.setPrefWidth(100);

        // The rotated-part cap pairs with the part size: size × count = the total capture cap.
        Integer policyPartsCap = policy.sessionJournalMaxLogParts();
        int configuredParts = journalConfig != null ? journalConfig.getMaxLogParts() : 20;
        int partsMax = policyPartsCap != null ? policyPartsCap : 500;
        journalMaxPartsSpinner = new Spinner<>(1, partsMax, Math.min(configuredParts, partsMax));
        journalMaxPartsSpinner.setEditable(true);
        journalMaxPartsSpinner.setPrefWidth(100);

        int row = 0;
        grid.add(journalCaptureInputCheck, 0, row++, 2, 1);
        grid.add(journalAiSummariesCheck, 0, row++, 2, 1);
        grid.add(new Label(I18n.get("connEdit.journal.summaryInterval")), 0, row);
        grid.add(journalSummaryIntervalSpinner, 1, row++);
        grid.add(new Label(I18n.get("connEdit.journal.maxSizeMB")), 0, row);
        grid.add(journalMaxSizeMBSpinner, 1, row++);
        grid.add(new Label(I18n.get("connEdit.journal.maxParts")), 0, row);
        grid.add(journalMaxPartsSpinner, 1, row++);
        Label maxPartsHint = new Label(I18n.get("connEdit.journal.maxParts.hint"));
        maxPartsHint.setStyle("-fx-font-size: 0.7692em; -fx-text-fill: gray;");
        maxPartsHint.setWrapText(true);
        grid.add(maxPartsHint, 0, row++, 2, 1);

        enableJournalCheck.selectedProperty().addListener((obs, old, newVal) -> grid.setDisable(!newVal));

        Label infoLabel = new Label(I18n.get("connEdit.journal.info"));
        infoLabel.setStyle("-fx-font-size: 0.7692em; -fx-text-fill: gray;");
        infoLabel.setWrapText(true);

        vbox.getChildren().addAll(enableJournalCheck, new Separator(), grid, infoLabel);

        if (!policy.sessionJournalAllowed()) {
            vbox.setDisable(true);
        } else if (enforced) {
            // Mandated journals: the enable switch is locked on.
            enableJournalCheck.setDisable(true);
            Label managedLabel = new Label(I18n.get("journal.options.managed"));
            managedLabel.setStyle("-fx-font-size: 0.7692em; -fx-text-fill: gray;");
            managedLabel.setWrapText(true);
            vbox.getChildren().add(managedLabel);
        } else if (policyPartsCap != null) {
            // Only the part cap is mandated: the spinner range is already clamped to it.
            Label managedLabel = new Label(I18n.get("journal.options.managed"));
            managedLabel.setStyle("-fx-font-size: 0.7692em; -fx-text-fill: gray;");
            managedLabel.setWrapText(true);
            vbox.getChildren().add(managedLabel);
        }
        if (!policy.sessionJournalAiSummariesAllowed()) {
            journalAiSummariesCheck.setSelected(false);
            journalAiSummariesCheck.setDisable(true);
        }

        tab.setContent(vbox);
        return tab;
    }

    /** Picks the folder the generated log files land in; the names are korTTY's to choose. */
    private void browseForLogDirectory() {
        javafx.stage.DirectoryChooser chooser = new javafx.stage.DirectoryChooser();
        chooser.setTitle(I18n.get("connEdit.log.selectDirectory"));

        String current = logFilePathField.getText() != null ? logFilePathField.getText().trim() : "";
        File start = current.isEmpty() ? null : new File(current);
        chooser.setInitialDirectory(start != null && start.isDirectory()
            ? start : new File(System.getProperty("user.home")));

        File directory = chooser.showDialog(getDialogPane().getScene().getWindow());
        if (directory != null) {
            logFilePathField.setText(directory.getAbsolutePath());
        }
    }

    /** A real example of the name the current settings produce, using today's date and time. */
    private String previewLogFileName() {
        var format = logFormatCombo.getValue() != null
            ? logFormatCombo.getValue() : de.kortty.model.TerminalLogConfig.LogFormat.PLAIN_TEXT;
        String name = de.kortty.core.TerminalLogNaming.fileName(
            de.kortty.core.TerminalLogNaming.slug(connection.getDisplayName()),
            java.time.LocalDateTime.now(), format.getExtension(), 1, 1);
        return logCompressCheck.isSelected()
            ? name + de.kortty.core.SessionJournalLogCompressor.GZIP_SUFFIX : name;
    }
    
    
    private void updateCredentialCombo(String hostname) {
        if (savedCredentialsCombo == null || credentialManager == null) return;
        
        // Remember current selection
        StoredCredential currentSelection = savedCredentialsCombo.getValue();

        // Rebuilding the list clears and restores the value, which would otherwise re-run the
        // credential's password command on every keystroke in the host field.
        refreshingCredentialCombo = true;
        try {
            savedCredentialsCombo.getItems().clear();
            if (hostname != null && !hostname.trim().isEmpty()) {
                java.util.List<StoredCredential> matchingCredentials = credentialManager.getAllCredentials().stream()
                    .filter(c -> c.matchesServer(hostname)).collect(java.util.stream.Collectors.toList());
                savedCredentialsCombo.getItems().addAll(matchingCredentials);

                // Restore selection if it still matches
                if (currentSelection != null && matchingCredentials.contains(currentSelection)) {
                    savedCredentialsCombo.setValue(currentSelection);
                }
            }
        } finally {
            refreshingCredentialCombo = false;
        }
        if (savedCredentialsCombo.getValue() != currentSelection) {
            onSavedCredentialSelected(savedCredentialsCombo.getValue());
        }
    }

    /** "name (user@environment)" with the environment's localized label. */
    private static String credentialLabel(StoredCredential credential) {
        de.kortty.KorTTYApplication app = de.kortty.KorTTYApplication.getInstance();
        String environment;
        if (app != null && app.getEnvironmentManager() != null) {
            environment = app.getEnvironmentManager().getDisplayName(credential.getEnvironmentId());
        } else if (credential.getEnvironment() != null) {
            environment = de.kortty.core.EnvironmentManager.builtInDisplayName(credential.getEnvironment());
        } else {
            environment = credential.getEnvironmentId();
        }
        return credential.getName() + " (" + credential.getUsername() + "@" + environment + ")";
    }

    private String protocolDisplayName(ConnectionProtocol protocol) {
        if (protocol == ConnectionProtocol.MOSH) {
            return I18n.get("protocol.mosh");
        }
        if (protocol == ConnectionProtocol.MOSH_CLIENT) {
            return I18n.get("protocol.moshClient");
        }
        if (protocol == ConnectionProtocol.LOCAL_SHELL) {
            return I18n.get("protocol.localShell");
        }
        if (protocol == ConnectionProtocol.SERIAL) {
            return I18n.get("protocol.serial");
        }
        if (protocol == ConnectionProtocol.TELNET) {
            return I18n.get("protocol.telnet");
        }
        return I18n.get("protocol.sshTcp");
    }

    /** Initializes the shell controls from the connection's stored localShellCommand. */
    private void loadLocalShellSelection() {
        LocalShellPresetSupport.Selection shown = LocalShellPresetSupport.selectionFor(
            connection.getLocalShellCommand(), connection.getLocalShellWorkingDirectory(),
            gitBashCommand, cygwinCommand, wslCommand);
        shellPresetCombo.setValue(shown.preset());
        customShellCommandField.setText(shown.customCommand());
        shellWorkingDirField.setText(shown.workingDirectory());
    }

    /** The shell command to persist: the selected preset, or the custom field when "custom". */
    private String effectiveShellCommand() {
        return LocalShellPresetSupport.commandFor(
            shellPresetCombo.getValue(),
            customShellCommandField.getText(),
            gitBashCommand, cygwinCommand, wslCommand);
    }

    /**
     * Mosh is always UTF-8, so the encoding picker is locked for it and the hint beside it says why.
     * Only the hint's visibility changes: it keeps its place, so the grid needs no relayout.
     */
    private void updateEncodingField() {
        boolean utf8Only = TerminalEncodingSupport.isUtf8Only(protocolCombo.getValue());
        encodingCombo.setDisable(utf8Only);
        encodingMoshHint.setVisible(utf8Only);
    }

    /**
     * Enables shell fields for LOCAL_SHELL and the serial rows for SERIAL, and disables the SSH
     * fields for both, and vice-versa.
     */
    private void updateLocalShellFields() {
        boolean shell = protocolCombo.getValue() == ConnectionProtocol.LOCAL_SHELL;
        boolean serial = protocolCombo.getValue() == ConnectionProtocol.SERIAL;
        // "local" from here on: no host, no user, no credentials.
        boolean local = shell || serial;
        serialEditor.setActive(serial);

        shellPresetCombo.setDisable(!shell);
        shellWorkingDirField.setDisable(!shell);
        customShellCommandField.setDisable(!shell || !LocalShellPresetSupport.CUSTOM.equals(shellPresetCombo.getValue()));

        updateShellIntegrationOption();

        hostField.setDisable(local);
        portSpinner.setDisable(local);
        usernameField.setDisable(local);
        passwordAuthRadio.setDisable(local);
        keyAuthRadio.setDisable(local);
        if (temporaryKeyAuthRadio != null) {
            temporaryKeyAuthRadio.setDisable(local);
        }
        if (local) {
            passwordField.setDisable(true);
            savedCredentialsCombo.setDisable(true);
            savedSSHKeysCombo.setDisable(true);
            keyPathField.setDisable(true);
            browseKeyButton.setDisable(true);
            keyPassphraseField.setDisable(true);
            if (temporaryKeyArea != null) {
                temporaryKeyArea.setDisable(true);
                temporaryKeyExpirationSpinner.setDisable(true);
                temporaryKeyPermanentCheck.setDisable(true);
            }
        } else {
            // Restore auth-driven enablement of the credential/key fields.
            updateAuthFields();
        }
    }
    
    /**
     * Whether <b>Add shell integration automatically</b> can be ticked for the protocol and shell the
     * editor shows, and the line under it; the choice itself stays as ticked.
     */
    private void updateShellIntegrationOption() {
        if (shellIntegrationAutoInjectCheck == null || protocolCombo == null || shellPresetCombo == null) {
            return;
        }
        boolean local = protocolCombo.getValue() == ConnectionProtocol.LOCAL_SHELL;
        LocalShellIntegrationOption.State state = LocalShellIntegrationOption.state(
            local,
            connection.isTeamworkConnection(),
            local ? de.kortty.core.LocalShellTtyConnector.shellIntegrationSupport(effectiveShellCommand()) : null,
            isShellIntegrationSwitchedOn());
        shellIntegrationAutoInjectCheck.setDisable(!state.editable());
        shellIntegrationAutoInjectHint.setText(I18n.get(state.hintKey()));
    }

    /** Settings → Terminal → Shell integration; on, its default, when the settings cannot be read. */
    private static boolean isShellIntegrationSwitchedOn() {
        try {
            de.kortty.core.GlobalSettingsManager gsm = de.kortty.KorTTYApplication.getInstance().getGlobalSettingsManager();
            GlobalSettings settings = gsm != null ? gsm.getSettings() : null;
            return settings == null || settings.isShellIntegrationEnabled();
        } catch (RuntimeException e) {
            return true;
        }
    }

    /** Wraps a tab's content so it scrolls when the dialog is shorter than the content. */
    private static ScrollPane scrollable(javafx.scene.Node content) {
        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scroll.getStyleClass().add("edge-to-edge");
        return scroll;
    }

    private Tab createGeometryTab() {
        Tab tab = new Tab(I18n.get("connEdit.tab.geometry"));
        tab.setClosable(false);
        
        VBox vbox = new VBox(15);
        vbox.setPadding(new Insets(20));
        
        // Use custom geometry checkbox
        useCustomGeometryCheck = new CheckBox(I18n.get("connEdit.useCustomGeometry"));
        WindowGeometry connGeo = connection.getWindowGeometry();
        useCustomGeometryCheck.setSelected(connGeo != null);
        
        Label infoLabel = new Label(
            I18n.get("connEdit.geometryInfo")
        );
        infoLabel.setWrapText(true);
        infoLabel.setStyle("-fx-font-size: 0.8462em; -fx-text-fill: gray;");
        
        // Get current or default values
        int currentWidth = connGeo != null ? (int)connGeo.getWidth() : 1200;
        int currentHeight = connGeo != null ? (int)connGeo.getHeight() : 800;
        int currentX = connGeo != null ? (int)connGeo.getX() : 100;
        int currentY = connGeo != null ? (int)connGeo.getY() : 100;
        boolean isMaximized = connGeo != null && connGeo.isMaximized();
        
        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(10));
        
        int row = 0;
        
        // Width and Height
        Label sizeLabel = new Label(I18n.get("connEdit.windowSize"));
        customWidthSpinner = new Spinner<>(400, 4000, currentWidth);
        customWidthSpinner.setEditable(true);
        customWidthSpinner.setPrefWidth(100);
        customWidthSpinner.setDisable(!useCustomGeometryCheck.isSelected());
        
        customHeightSpinner = new Spinner<>(300, 3000, currentHeight);
        customHeightSpinner.setEditable(true);
        customHeightSpinner.setPrefWidth(100);
        customHeightSpinner.setDisable(!useCustomGeometryCheck.isSelected());
        
        HBox sizeBox = new HBox(10);
        sizeBox.getChildren().addAll(new Label(I18n.get("settings.window.fixedWidth")), customWidthSpinner, new Label(I18n.get("settings.window.fixedHeight")), customHeightSpinner, new Label("px"));
        
        grid.add(sizeLabel, 0, row);
        grid.add(sizeBox, 1, row++);
        
        // Position
        Label posLabel = new Label(I18n.get("connEdit.windowPosition"));
        customXSpinner = new Spinner<>(0, 5000, currentX);
        customXSpinner.setEditable(true);
        customXSpinner.setPrefWidth(100);
        customXSpinner.setDisable(!useCustomGeometryCheck.isSelected());
        
        customYSpinner = new Spinner<>(0, 3000, currentY);
        customYSpinner.setEditable(true);
        customYSpinner.setPrefWidth(100);
        customYSpinner.setDisable(!useCustomGeometryCheck.isSelected());
        
        HBox posBox = new HBox(10);
        posBox.getChildren().addAll(new Label("X:"), customXSpinner, new Label("Y:"), customYSpinner, new Label("px"));
        
        grid.add(posLabel, 0, row);
        grid.add(posBox, 1, row++);
        
        // Maximized checkbox
        maximizedCheck = new CheckBox(I18n.get("connEdit.openMaximized"));
        maximizedCheck.setSelected(isMaximized);
        maximizedCheck.setDisable(!useCustomGeometryCheck.isSelected());
        grid.add(maximizedCheck, 1, row++);
        
        // Enable/disable fields based on checkbox
        useCustomGeometryCheck.selectedProperty().addListener((obs, old, newVal) -> {
            customWidthSpinner.setDisable(!newVal);
            customHeightSpinner.setDisable(!newVal);
            customXSpinner.setDisable(!newVal);
            customYSpinner.setDisable(!newVal);
            maximizedCheck.setDisable(!newVal);
        });
        
        vbox.getChildren().addAll(useCustomGeometryCheck, infoLabel, new Separator(), grid);
        
        tab.setContent(vbox);
        return tab;
    }

}
