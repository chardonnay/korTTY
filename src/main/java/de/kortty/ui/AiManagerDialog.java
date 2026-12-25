package de.kortty.ui;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import de.kortty.KorTTYApplication;
import de.kortty.core.AiCostCalculator;
import de.kortty.core.AiInternetAccessConfiguration;
import de.kortty.core.AiOutboundRedaction;
import de.kortty.core.AiCliArgumentPreset;
import de.kortty.core.AiCliArgumentTemplate;
import de.kortty.core.AiCliProviderDescriptor;
import de.kortty.core.AiCliProviderRegistry;
import de.kortty.core.AiService;
import de.kortty.core.AiServiceFactory;
import de.kortty.core.AiSkillPromptSupport;
import de.kortty.core.AiReasoningDiscoveryService;
import de.kortty.core.AiReasoningSupport;
import de.kortty.core.AiRequestTimeoutSupport;
import de.kortty.core.AiTokenUsageManager;
import de.kortty.core.AiTokenUsageSnapshot;
import de.kortty.core.AiTokenWarningLevel;
import de.kortty.core.FailingAiService;
import de.kortty.core.AiModelComboSupport;
import de.kortty.core.LocalLmModelResolver;
import de.kortty.model.AiInternetAccessMode;
import de.kortty.model.AiConnectionMode;
import de.kortty.model.AiModelSelectionMode;
import de.kortty.model.AiProfile;
import de.kortty.model.AiPromptPreset;
import de.kortty.model.AiReasoningEffort;
import de.kortty.model.AiTokenLimitUnit;
import de.kortty.model.AiTokenizerType;
import de.kortty.model.GlobalSettings;
import de.kortty.security.EncryptionService;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.layout.StackPane;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ListCell;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.PasswordField;
import javafx.scene.control.Spinner;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import javafx.scene.control.TextArea;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.Duration;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Dialog for managing AI profiles, local models, knowledge stores and local preferences.
 * Saved AI chats and swarm chats now live in their own {@link SavedChatsDialog}.
 */
public class AiManagerDialog extends ThemeAwareDialog<Void> {

    private static final Logger logger = LoggerFactory.getLogger(AiManagerDialog.class);
    private static final String DEFAULT_AI_API_URL = "https://api.openai.com/v1/chat/completions";
    private static final String AI_MODEL_DEFAULT_LABEL = I18n.get("ai.model.default");
    private static final String AI_MODEL_AUTO_LABEL = I18n.get("ai.model.auto");
    private static final String AI_MODEL_CUSTOM_LABEL = I18n.get("settings.ai.cli.model.custom");
    private static final DateTimeFormatter UPDATED_AT_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    private final MainWindow ownerWindow;
    private final KorTTYApplication app;
    private final ObservableList<AiProfile> profiles;
    private final ComboBox<AiProfile> profileSelector;
    /** The primary section tabs; the search line below the header finds the options on all of them. */
    private final TabPane tabPane;
    private TabPane profileSections;
    private final VBox profileInspector = new VBox(10);
    private final VBox connectionSlot = new VBox();
    private Workspace workspace;
    private final Tab knowledgeTab;
    private SettingsSearchBar aiManagerSearch;
    // Built on first selection of their tab (LazyTabContent): each constructor scans registries,
    // starts watchers or holds a WebView, none of which should be paid for merely opening the
    // dialog. Null until then — every access goes through the null-safe helpers below.
    private AiLocalPreferencesPane localPreferencesPane;
    private AiGeneralSettingsPane generalPane;
    private LocalModelManagerPane localModelManagerPane;
    private RagKnowledgeStorePane knowledgeStorePane;
    private AiSkillsPane aiSkillsPane;
    private AiMemoryPane aiMemoryPane;
    private AgentDesignPane agentDesignPane;
    private final Tab agentDesignTab;
    private boolean agentDesignHostActive = true;
    private Tab aiSkillsTab;
    private final javafx.stage.Window paneOwner;
    private Tab localModelsTab;
    /** "Use as default profile" for the selected profile; a default always exists, so it can only move. */
    private final CheckBox defaultProfileCheck;
    private final TextField profileNameField;
    private final ComboBox<AiConnectionMode> connectionModeCombo;
    private final TextField apiUrlField;
    /** Opt-out from masking secrets; enabled only for an HTTP profile with a loopback URL. */
    private final CheckBox trustedLocalEndpointCheck;
    private final ComboBox<String> modelCombo;
    private final TextField cliCustomModelField;
    private final Button refreshModelsButton;
    private Object modelListRequest;
    private final ComboBox<AiReasoningEffort> reasoningCombo;
    private final ComboBox<de.kortty.model.AiVisionMode> visionCombo;
    private final ComboBox<AiPromptPreset> promptPresetCombo;
    private final Button refreshReasoningButton;
    private final ComboBox<AiInternetAccessMode> internetAccessModeCombo;
    /** Shown below the internet combo while a native Anthropic Messages URL locks it to Disabled. */
    private final Label internetUnsupportedHintLabel;
    private final PasswordField apiKeyField;
    private final CheckBox clearApiKeyCheck;
    private final ComboBox<AiCliProviderDescriptor> cliProviderCombo;
    private final TextField cliExecutableField;
    private final TextArea cliArgumentsTemplateArea;
    private final Button refreshCliStatusButton;
    private final Label cliStatusLabel;
    private final Spinner<Integer> maxSelectionCharsSpinner;
    private final Spinner<Integer> globalRequestTimeoutSpinner;
    private final CheckBox profileRequestTimeoutOverrideCheck;
    private final Spinner<Integer> profileRequestTimeoutSpinner;
    private final CheckBox profileMaxOutputTokensOverrideCheck;
    private final Spinner<Integer> profileMaxOutputTokensSpinner;
    private final LocalModelContextControl contextSizeControl = new LocalModelContextControl();
    /** The embedded llama.cpp model the context control shows, or null for any other profile. */
    private String contextSizeModelId;
    /** Context sizes chosen in the editor, by model id, written to the models on save. */
    private final Map<String, Integer> pendingContextSizes = new LinkedHashMap<>();
    private final Map<java.nio.file.Path, Integer> trainedContextByModelFile = new HashMap<>();
    /** The slider's upper end for a GGUF file that does not declare the context it was trained for. */
    private static final int UNKNOWN_TRAINED_CONTEXT = 131_072;
    private final ComboBox<AiTokenizerType> tokenizerCombo;
    private final Spinner<Integer> tokenLimitAmountSpinner;
    private final ComboBox<AiTokenLimitUnit> tokenLimitUnitCombo;
    private final Spinner<Integer> tokenWarningYellowSpinner;
    private final Spinner<Integer> tokenWarningRedSpinner;
    private final Spinner<Integer> tokenResetDaysSpinner;
    private final DatePicker tokenResetAnchorPicker;
    private final AiQuotaBar tokenUsageBar;
    private final Label tokenUsageLabel;
    private final TextField pricePromptField;
    private final TextField priceCompletionField;
    private final ComboBox<String> priceCurrencyCombo;
    private final Label statusLabel;
    private final BooleanProperty profileTestRunning = new SimpleBooleanProperty(false);
    /** The connection test's result above the editor sections: green, red or neutral while it runs. */
    private HBox profileTestResultBox;
    private Label profileTestResultLabel;
    private ProgressIndicator profileTestProgress;
    private static final List<String> PROFILE_TEST_RESULT_STYLES = List.of(
        "ai-wizard-result-neutral", "ai-wizard-result-ok", "ai-wizard-result-failed");
    /**
     * The editor's sections. The connection and model grids are rebuilt for the connection mode in
     * the editor (see {@link #updateConnectionModeUi()}): rows of the other modes are left out.
     */
    private final GridPane connectionGrid = AiManagerSections.formGrid();
    private final GridPane modelGrid = AiManagerSections.formGrid();
    private final HBox apiKeyBox;
    private final HBox cliProviderBox;
    private final HBox modelBox;
    private final HBox reasoningBox;
    /** Stands in for the URL and key rows while an integrated (llama.cpp or MLX) profile is edited. */
    private final Label embeddedConnectionHintLabel;

    private final Map<String, String> plainApiKeysByProfileId = new HashMap<>();
    private final Set<String> clearedApiKeysByProfileId = new HashSet<>();
    private AiProfile selectedProfile;
    private String defaultProfileId;
    private boolean updatingDefaultProfileSelection;
    /** Set while the editor form is being populated; suppresses form-driven writes back into the profile. */
    private boolean loadingProfile;
    /** Set while an internet-mode selection is rolled back because its global secret is missing. */
    private boolean revertingInternetMode;
    /** Discovery key of the automatic metadata lookup that is scheduled or running, or {@code null}. */
    private String pendingReasoningDiscoveryKey;
    /** Keys already looked up automatically, so an endpoint that cannot answer is asked only once. */
    private final java.util.Set<String> attemptedReasoningDiscoveryKeys = new java.util.HashSet<>();
    /**
     * Holds the automatic lookup back until the editor settles. The model field rebuilds the picker
     * on every keystroke, and each half-typed model name is a key of its own — without this, typing
     * one name would send a request per character.
     */
    private final PauseTransition reasoningDiscoveryDelay = new PauseTransition(Duration.millis(400));
    /** Set while {@link #refreshReasoningOptions} repopulates the picker; its own select() is not a user pick. */
    private boolean rebuildingReasoningOptions;

    public AiManagerDialog(MainWindow ownerWindow) {
        this.ownerWindow = ownerWindow;
        this.app = KorTTYApplication.getInstance();
        initModality(Modality.NONE);
        setTitle(I18n.get("ai.manager.title"));

        setResizable(true);
        getDialogPane().getButtonTypes().addAll(ButtonType.CLOSE);

        profiles = FXCollections.observableArrayList();
        paneOwner = ownerWindow != null ? ownerWindow.getStage() : null;

        profileSelector = buildProfileSelector();
        defaultProfileCheck = new CheckBox(I18n.get("ai.wizard.name.makeDefault"));
        profileNameField = new TextField();
        connectionModeCombo = new ComboBox<>();
        apiUrlField = new TextField();
        trustedLocalEndpointCheck = new CheckBox(I18n.get("settings.ai.trustedLocalEndpoint"));
        trustedLocalEndpointCheck.setTooltip(new Tooltip(I18n.get("settings.ai.trustedLocalEndpoint.tooltip")));
        modelCombo = new ComboBox<>();
        modelCombo.setEditable(true);
        ComboBoxEditorSync.install(modelCombo);
        modelCombo.getItems().addAll(AI_MODEL_DEFAULT_LABEL, AI_MODEL_AUTO_LABEL);
        cliCustomModelField = new TextField();
        refreshModelsButton = new Button("↻");
        refreshModelsButton.setTooltip(new Tooltip(I18n.get("ai.model.refresh.tooltip")));
        refreshModelsButton.setAccessibleText(I18n.get("ai.model.refresh.accessible"));
        reasoningCombo = new ComboBox<>();
        Tooltip reasoningTooltip = new Tooltip(I18n.get("settings.ai.reasoning.tooltip"));
        reasoningTooltip.setWrapText(true);
        reasoningTooltip.setMaxWidth(480);
        reasoningCombo.setTooltip(reasoningTooltip);
        visionCombo = new ComboBox<>();
        promptPresetCombo = new ComboBox<>();
        refreshReasoningButton = new Button("↻");
        refreshReasoningButton.setTooltip(new Tooltip(I18n.get("settings.ai.reasoning.refresh")));
        refreshReasoningButton.setAccessibleText(I18n.get("settings.ai.reasoning.refresh"));
        internetAccessModeCombo = new ComboBox<>();
        internetUnsupportedHintLabel = new Label(I18n.get("settings.ai.internet.anthropicUnsupported"));
        apiKeyField = new PasswordField();
        apiKeyField.setTooltip(new Tooltip(I18n.get("ai.manager.profile.apiKey.tooltip")));
        clearApiKeyCheck = new CheckBox(I18n.get("settings.ai.clearApiKey"));
        cliProviderCombo = new ComboBox<>();
        cliExecutableField = new TextField();
        cliArgumentsTemplateArea = new TextArea();
        refreshCliStatusButton = new Button("↻");
        refreshCliStatusButton.setTooltip(new Tooltip(I18n.get("settings.ai.cli.status.refresh")));
        refreshCliStatusButton.setAccessibleText(I18n.get("settings.ai.cli.status.refresh"));
        cliStatusLabel = new Label();
        maxSelectionCharsSpinner = new Spinner<>(1, 50_000_000, AiProfile.DEFAULT_MAX_SELECTION_CHARS);
        globalRequestTimeoutSpinner = new Spinner<>(0, AiRequestTimeoutSupport.MAX_TIMEOUT_MINUTES, 0);
        profileRequestTimeoutOverrideCheck = new CheckBox(I18n.get("settings.ai.timeout.profile.override"));
        profileRequestTimeoutSpinner = new Spinner<>(0, AiRequestTimeoutSupport.MAX_TIMEOUT_MINUTES, 0);
        profileMaxOutputTokensOverrideCheck = new CheckBox(I18n.get("settings.ai.maxOutput.override"));
        profileMaxOutputTokensSpinner = new Spinner<>(
            AiProfile.MIN_MAX_OUTPUT_TOKENS, AiProfile.MAX_MAX_OUTPUT_TOKENS, AiProfile.DEFAULT_MAX_OUTPUT_TOKENS, 1024);
        tokenizerCombo = new ComboBox<>();
        tokenLimitAmountSpinner = new Spinner<>(0, 1_000_000, 0);
        tokenLimitUnitCombo = new ComboBox<>();
        tokenWarningYellowSpinner = new Spinner<>(0, 100, 75);
        tokenWarningRedSpinner = new Spinner<>(0, 100, 90);
        tokenResetDaysSpinner = new Spinner<>(1, 3650, 30);
        tokenResetAnchorPicker = new DatePicker(LocalDate.now());
        tokenUsageBar = new AiQuotaBar();
        tokenUsageLabel = new Label();
        pricePromptField = new TextField();
        priceCompletionField = new TextField();
        priceCurrencyCombo = new ComboBox<>();
        statusLabel = new Label();
        apiKeyBox = new HBox(10, apiKeyField, clearApiKeyCheck);
        apiKeyBox.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(apiKeyField, Priority.ALWAYS);
        cliProviderBox = new HBox(6, cliProviderCombo, refreshCliStatusButton);
        HBox.setHgrow(cliProviderCombo, Priority.ALWAYS);
        modelBox = new HBox(6, modelCombo, refreshModelsButton);
        HBox.setHgrow(modelCombo, Priority.ALWAYS);
        reasoningBox = new HBox(6, reasoningCombo, refreshReasoningButton);
        HBox.setHgrow(reasoningCombo, Priority.ALWAYS);
        embeddedConnectionHintLabel = new Label(I18n.get("ai.manager.profile.embedded.hint"));
        embeddedConnectionHintLabel.setWrapText(true);
        embeddedConnectionHintLabel.setStyle(MutedTextStyle.HINT);

        tabPane = new TabPane();
        tabPane.getStyleClass().add("ai-manager-primary-navigation");
        tabPane.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        agentDesignTab = buildAgentDesignTab();
        Tab general = buildGeneralTab();
        Tab profile = buildProfilesTab();
        Tab models = buildLocalModelsTab();
        knowledgeTab = buildKnowledgeStoresTab();
        List<Tab> side = List.of(knowledgeTab, buildAiSkillsTab(), buildAiMemoryTab(),
            agentDesignTab, general, buildLocalPreferencesTab());
        workspace = new Workspace(profile);
        List<Tab> primaryTabs = List.of(workspace.overview, profile, workspace.roles, workspace.compare,
            models, workspace.route, workspace.diagnostics);
        String[] glyphs = {"group", "gear", "connectionManager", "sessionProcesses", "server", "jobs", "check"};
        for (int i = 0; i < primaryTabs.size(); i++) {
            Tab tab = primaryTabs.get(i);
            tab.getStyleClass().add("ai-manager-primary-tab");
            tab.setGraphic(ToolbarIcons.create(glyphs[i], statusLabel.textFillProperty(), 16));
            tab.setTooltip(new Tooltip(tab.getText()));
        }
        tabPane.getTabs().addAll(primaryTabs);
        tabPane.getTabs().addAll(side);
        tabPane.getStylesheets().add(Objects.requireNonNull(
            getClass().getResource("/styles/ai-workspace.css")).toExternalForm());
        VBox body = new VBox(8, tabPane, statusLabel);
        body.setPadding(new Insets(8, 0, 0, 0));
        VBox.setVgrow(tabPane, Priority.ALWAYS);

        statusLabel.setWrapText(true);
        statusLabel.setStyle(MutedTextStyle.HINT);

        // The same search line as the settings dialog, over the tabs; it finds pages that are not opened yet by their keywords.
        aiManagerSearch = new SettingsSearchBar(tabPane, body, "ai.manager.search.prompt", "ai.manager.search.tooltip");
        aiManagerSearch.setShortcuts(workspace::shortcuts);
        Label brand = Workspace.heading("korTTY   /   " + getTitle());
        brand.setGraphic(ToolbarIcons.create("terminal", brand.textFillProperty(), 24));
        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        aiManagerSearch.node().setPrefWidth(340);
        aiManagerSearch.node().setMinWidth(100);
        profileSelector.setAccessibleText(profile.getText());
        profileSelector.setPromptText(profile.getText());
        Label shortcut = new Label(System.getProperty("os.name", "").startsWith("Mac") ? "⌘F" : "Ctrl+F");
        HBox searchRow = new HBox(8, brand, profileSelector, workspace.addProfileButton(), workspace.contextMenu(side), gap, aiManagerSearch.node(), shortcut);
        HBox.setHgrow(aiManagerSearch.node(), Priority.ALWAYS);
        searchRow.setAlignment(Pos.CENTER);
        searchRow.setPadding(new Insets(4, 8, 0, 8));
        searchRow.getStyleClass().add("settings-search-row");
        BorderPane content = new BorderPane(aiManagerSearch.host());
        content.setTop(new VBox(6, searchRow, workspace.quickSettings()));

        getDialogPane().setContent(content);
        getDialogPane().setPrefSize(1240, 800);
        getDialogPane().setMinSize(760, 480);
        restoreGeometry();

        // Persist pending profile edits (model, URL, …) when the dialog is closed, so changes are
        // saved even when the user does not click the explicit "Save" button. saveProfiles() is
        // silent on success and only surfaces genuine save failures (missing name, locked vault).
        // The user-adjusted window size/position is remembered the same way, via saveGeometry().
        setOnCloseRequest(event -> {
            if (aiMemoryPane != null && !aiMemoryPane.confirmClose()) {
                event.consume();
                return;
            }
            // A skill edit the store would refuse keeps the dialog open on the Skills tab, as the Save button does.
            if (aiSkillsPane != null && !aiSkillsPane.confirmClose()) {
                if (aiSkillsTab != null) {
                    tabPane.getSelectionModel().select(aiSkillsTab);
                }
                event.consume();
                return;
            }
            saveGeometry();
        });
        setOnShown(event -> setAgentDesignHostActive(true));
        setOnHidden(event -> {
            setAgentDesignHostActive(false);
            saveGeometry();
            if (localModelManagerPane != null) {
                localModelManagerPane.close();
            }
            if (knowledgeStorePane != null) {
                knowledgeStorePane.close();
            }
            try {
                if (app != null && app.getGlobalSettingsManager() != null) {
                    if (aiSkillsPane != null) {
                        aiSkillsPane.save(true); // quiet: no status/alerts while the dialog is closing
                    }
                    if (aiMemoryPane != null) {
                        aiMemoryPane.save(true);
                    }
                    saveProfiles(true); // quiet: no modal alerts while the dialog is closing
                    if (generalPane != null) {
                        generalPane.save(true);
                    }
                }
            } catch (Exception ignored) {
                // Best-effort persistence on close.
            }
            if (aiSkillsPane != null) {
                aiSkillsPane.close();
            }
            if (aiMemoryPane != null) {
                aiMemoryPane.close();
            }
        });

        refreshAll();
        workspace.start();
    }

    void selectAgentDesign() {
        if (!agentDesignTab.isDisable()) {
            tabPane.getSelectionModel().select(agentDesignTab);
        }
    }

    void setAgentDesignHostActive(boolean active) {
        agentDesignHostActive = active;
        if (agentDesignPane != null) {
            agentDesignPane.setActive(active && agentDesignTab.isSelected());
        }
    }

    /** The search line over the tabs; for tests and smokes. */
    SettingsSearchBar aiManagerSearch() {
        return aiManagerSearch;
    }

    /** Restore the user's last size/position for this dialog (mirrors other korTTY dialogs). */
    private void restoreGeometry() {
        DialogGeometrySupport.restore(this, settings -> settings.getAiManagerDialogGeometry());
    }

    /** Persist the current size/position so it is restored next time the dialog opens. */
    private void saveGeometry() {
        if (isHostedInTab()) {
            return; // the pane's window is the main window's stage, not this dialog's geometry
        }
        DialogGeometrySupport.persist(this, (settings, geometry) -> settings.setAiManagerDialogGeometry(geometry));
    }

    private ComboBox<AiProfile> buildProfileSelector() {
        ComboBox<AiProfile> selector = new ComboBox<>(profiles);
        selector.setPrefWidth(220);
        selector.setMinWidth(100);
        selector.setCellFactory(view -> profileCell(false));
        selector.setButtonCell(profileCell(true));
        selector.setOnShowing(event -> {
            if (selector.getSkin() instanceof javafx.scene.control.skin.ComboBoxListViewSkin<?> skin
                    && skin.getPopupContent() instanceof javafx.scene.control.ListView<?> popup) {
                popup.refresh();
            }
        });
        selector.getSelectionModel().selectedItemProperty().addListener((obs, oldValue, newValue) -> {
            snapshotSelectedProfileState();
            selectedProfile = newValue;
            hideProfileTestResult();
            loadSelectedProfile(newValue);
        });
        return selector;
    }

    private void refreshProfileSelector() {
        // Profile properties are mutable, so renaming or changing the default does not change selection.
        profileSelector.setButtonCell(profileCell(true));
    }

    private ListCell<AiProfile> profileCell(boolean compact) {
        return new ListCell<>() {
            @Override
            protected void updateItem(AiProfile item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setTooltip(null);
                    setStyle("");
                    return;
                }
                String managedSuffix = item.isPolicyManaged()
                    ? " 🔒 " + I18n.get("policy.aiProfile.managed")
                    : "";
                setText((isDefaultProfile(item) ? "★  " : "") + displayName(item) + managedSuffix + (compact ? "" : "\n" + modelName(item)));
                setTooltip(new Tooltip(profileListDisplayName(item) + "\n" + buildAiProfileUsageInline(item)));
                AiTokenWarningLevel warningLevel = AiTokenUsageManager.refreshUsage(item).warningLevel();
                // Only a budget warning overrides the colour; an unremarkable profile keeps the
                // theme's own cell text fill, which stays readable on dark and light chrome alike.
                setStyle(AiTokenWarningStyle.listCellStyle(warningLevel));
            }
        };
    }

    private void configureDefaultProfileCheck() {
        defaultProfileCheck.setTooltip(new Tooltip(I18n.get("settings.ai.defaultProfile.hint")));
        defaultProfileCheck.selectedProperty().addListener((obs, oldValue, newValue) -> {
            if (updatingDefaultProfileSelection || loadingProfile || selectedProfile == null) {
                return;
            }
            if (!newValue) {
                // There is always a default profile; it moves by ticking the box on another one.
                refreshDefaultProfileCheck();
                statusLabel.setText(I18n.get("ai.manager.profile.defaultRequired"));
                return;
            }
            defaultProfileId = ensureProfileId(selectedProfile);
            refreshProfileSelector();
            persistDefaultProfileSelection();
        });
    }

    /** Mirrors whether the profile in the editor is the default; never a user action. */
    private void refreshDefaultProfileCheck() {
        updatingDefaultProfileSelection = true;
        try {
            defaultProfileCheck.setSelected(isDefaultProfile(selectedProfile));
            defaultProfileCheck.setDisable(selectedProfile == null);
        } finally {
            updatingDefaultProfileSelection = false;
        }
    }

    private Tab buildProfilesTab() {
        tokenizerCombo.getItems().addAll(AiTokenizerType.values());
        tokenizerCombo.setConverter(new javafx.util.StringConverter<>() {
            @Override
            public String toString(AiTokenizerType object) {
                return object == null ? "" : I18n.get("settings.ai.tokenizer." + object.name().toLowerCase(Locale.ROOT));
            }

            @Override
            public AiTokenizerType fromString(String string) {
                return null;
            }
        });

        tokenLimitUnitCombo.getItems().addAll(AiTokenLimitUnit.values());
        tokenLimitUnitCombo.setConverter(new javafx.util.StringConverter<>() {
            @Override
            public String toString(AiTokenLimitUnit object) {
                return object == null ? "" : I18n.get("settings.ai.token.unit." + object.name().toLowerCase(Locale.ROOT));
            }

            @Override
            public AiTokenLimitUnit fromString(String string) {
                return null;
            }
        });

        reasoningDiscoveryDelay.setOnFinished(event -> runPendingReasoningDiscovery());
        reasoningCombo.setConverter(createReasoningConverter());
        reasoningCombo.setPrefWidth(220);
        reasoningCombo.valueProperty().addListener((obs, oldValue, newValue) -> {
            // Rebuilding the item list transiently nulls the value and then re-selects a normalized
            // one; only a real user pick counts. refreshReasoningOptions writes its own result back.
            if (selectedProfile != null && !loadingProfile && !rebuildingReasoningOptions && newValue != null) {
                selectedProfile.setReasoningEffort(newValue);
            }
        });

        visionCombo.getItems().setAll(de.kortty.model.AiVisionMode.values());
        visionCombo.setPrefWidth(220);
        visionCombo.setConverter(new javafx.util.StringConverter<>() {
            @Override
            public String toString(de.kortty.model.AiVisionMode mode) {
                return mode == null ? "" : I18n.get("settings.ai.vision." + mode.name().toLowerCase(Locale.ROOT));
            }

            @Override
            public de.kortty.model.AiVisionMode fromString(String value) {
                return null;
            }
        });
        visionCombo.valueProperty().addListener((obs, oldValue, newValue) -> {
            // Same guard as reasoningCombo: populating the form must never write into the profile.
            if (selectedProfile != null && !loadingProfile && newValue != null) {
                selectedProfile.setVisionSupport(newValue);
            }
        });

        promptPresetCombo.getItems().setAll(AiPromptPreset.values());
        promptPresetCombo.setPrefWidth(220);
        promptPresetCombo.setConverter(new javafx.util.StringConverter<>() {
            @Override
            public String toString(AiPromptPreset preset) {
                return preset == null ? "" : I18n.get("settings.ai.promptPreset." + preset.name().toLowerCase(Locale.ROOT));
            }

            @Override
            public AiPromptPreset fromString(String value) {
                return null;
            }
        });
        promptPresetCombo.valueProperty().addListener((obs, oldValue, newValue) -> {
            if (selectedProfile != null) {
                selectedProfile.setPromptPreset(newValue);
            }
        });

        connectionModeCombo.getItems().setAll(AiConnectionMode.values());
        if (!de.kortty.ai.mlx.MlxPlatform.isSupported()) {
            // MLX runs exclusively on Apple-Silicon macOS; do not offer the mode elsewhere.
            // Existing EMBEDDED_MLX profiles still render via the converter's unavailable hint.
            connectionModeCombo.getItems().remove(AiConnectionMode.EMBEDDED_MLX);
        }
        connectionModeCombo.setConverter(createConnectionModeConverter());
        connectionModeCombo.valueProperty().addListener((obs, oldValue, newValue) -> {
            if (selectedProfile != null) {
                selectedProfile.setConnectionMode(newValue);
                ensureCliDefaults(selectedProfile);
                loadModelSelection(selectedProfile);
                modelListRequest = null;
                refreshReasoningOptions(reasoningCombo.getValue());
                updateConnectionModeUi();
                refreshProfileSelector();
            }
        });

        cliProviderCombo.getItems().setAll(AiCliProviderRegistry.providers());
        cliProviderCombo.setConverter(createCliProviderConverter());
        cliProviderCombo.valueProperty().addListener((obs, oldValue, newValue) -> {
            if (selectedProfile != null && newValue != null) {
                String previousProviderId = oldValue != null ? oldValue.id() : selectedProfile.getCliProviderId();
                boolean replaceArgumentTemplate = shouldReplaceCliArgumentsTemplateOnProviderChange(
                    previousProviderId,
                    selectedProfile.getCliArgumentsTemplate(),
                    cliArgumentsTemplateArea.getText());
                selectedProfile.setCliProviderId(newValue.id());
                ensureCliDefaults(selectedProfile);
                if (replaceArgumentTemplate) {
                    cliArgumentsTemplateArea.setText(selectedProfile.getCliArgumentsTemplate() != null
                        ? selectedProfile.getCliArgumentsTemplate()
                        : "");
                }
                loadModelSelection(selectedProfile);
                refreshReasoningOptions(reasoningCombo.getValue());
                refreshCliStatus();
            }
        });
        refreshCliStatusButton.setMinWidth(36);
        refreshCliStatusButton.setOnAction(event -> refreshCliStatus());
        cliExecutableField.setPromptText(I18n.get("settings.ai.cli.executable.prompt"));
        cliArgumentsTemplateArea.setPromptText(I18n.get("settings.ai.cli.arguments.prompt"));
        cliArgumentsTemplateArea.setPrefRowCount(4);
        cliArgumentsTemplateArea.setWrapText(false);
        cliCustomModelField.setPromptText(I18n.get("settings.ai.cli.customModel.prompt"));
        cliCustomModelField.textProperty().addListener((obs, oldValue, newValue) ->
            refreshReasoningOptions(reasoningCombo.getValue()));
        cliStatusLabel.setWrapText(true);
        cliStatusLabel.setStyle(MutedTextStyle.HINT);
        configureDefaultProfileCheck();

        profileNameField.textProperty().addListener((obs, oldValue, newValue) -> {
            if (selectedProfile != null) {
                selectedProfile.setName(newValue);
                refreshProfileSelector();
                refreshDefaultProfileSelection(defaultProfileId);
            }
        });

        apiKeyField.textProperty().addListener((obs, oldValue, newValue) -> {
            boolean hasReplacementKey = newValue != null && !newValue.isBlank();
            clearApiKeyCheck.setDisable(isCliModeSelected() || hasReplacementKey);
            if (hasReplacementKey) {
                clearApiKeyCheck.setSelected(false);
            }
            resetHttpModelList();
        });
        clearApiKeyCheck.selectedProperty().addListener((obs, oldValue, newValue) -> {
            updateApiKeyPromptText();
            resetHttpModelList();
        });

        globalRequestTimeoutSpinner.setEditable(true);
        globalRequestTimeoutSpinner.setPrefWidth(110);
        globalRequestTimeoutSpinner.setTooltip(new Tooltip(I18n.get("settings.ai.timeout.global.tooltip")));
        connectionModeCombo.setPrefWidth(220);
        apiUrlField.setPrefWidth(360);
        trustedLocalEndpointCheck.setWrapText(true);
        cliProviderCombo.setPrefWidth(260);
        modelCombo.setPrefWidth(260);
        refreshModelsButton.setMinWidth(36);
        refreshModelsButton.setOnAction(e -> refreshModels(true));
        refreshReasoningButton.setMinWidth(36);
        refreshReasoningButton.setOnAction(e -> refreshReasoningFromConnection(refreshReasoningButton));

        internetAccessModeCombo.getItems().addAll(AiInternetAccessMode.values());
        internetAccessModeCombo.setPrefWidth(260);
        internetAccessModeCombo.setConverter(createInternetModeConverter());
        de.kortty.policy.PolicyUiSupport.lockIfManaged(
            internetAccessModeCombo, de.kortty.policy.ManagedSetting.AI_INTERNET);
        internetAccessModeCombo.valueProperty().addListener((obs, oldValue, newValue) -> {
            if (selectedProfile != null && !loadingProfile && !revertingInternetMode
                && rejectInternetModeWithoutGlobalSetting(oldValue, newValue)) {
                return;
            }
            if (selectedProfile != null) {
                selectedProfile.setInternetAccessMode(newValue);
                refreshProfileSelector();
            }
        });
        internetUnsupportedHintLabel.setWrapText(true);
        internetUnsupportedHintLabel.setStyle(MutedTextStyle.HINT);
        internetUnsupportedHintLabel.setVisible(false);
        internetUnsupportedHintLabel.setManaged(false);

        apiUrlField.textProperty().addListener((obs, oldValue, newValue) -> {
            refreshReasoningOptions(reasoningCombo.getValue());
            resetHttpModelList();
            // Typing or pasting an Anthropic Messages URL locks the internet mode at once.
            updateInternetAccessUi();
            updateTrustedLocalEndpointUi();
        });
        modelCombo.getEditor().textProperty().addListener((obs, oldValue, newValue) -> {
            refreshReasoningOptions(reasoningCombo.getValue());
            refreshContextSizeControl();
        });

        // The editor header stays visible on every section: the name and the default-profile switch.
        GridPane headerGrid = AiManagerSections.formGrid();
        HBox nameBox = new HBox(12, profileNameField, defaultProfileCheck);
        nameBox.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(profileNameField, Priority.ALWAYS);
        AiManagerSections.addRow(headerGrid, "settings.ai.profile.name", nameBox);

        // The last connection test's result sits right under the header, coloured like the wizard's
        // result bar, so it is not missed in the status line at the bottom. Hidden until a test runs.
        profileTestProgress = new ProgressIndicator();
        profileTestProgress.setPrefSize(20, 20);
        profileTestProgress.setVisible(false);
        profileTestProgress.setManaged(false);
        profileTestResultLabel = new Label();
        profileTestResultLabel.setWrapText(true);
        profileTestResultLabel.setMaxWidth(Double.MAX_VALUE);
        profileTestResultLabel.setStyle("-fx-font-weight: bold;");
        HBox.setHgrow(profileTestResultLabel, Priority.ALWAYS);
        profileTestResultBox = new HBox(10, profileTestProgress, profileTestResultLabel);
        profileTestResultBox.setAlignment(Pos.CENTER_LEFT);
        profileTestResultBox.getStyleClass().add("ai-wizard-result-neutral");
        profileTestResultBox.setVisible(false);
        profileTestResultBox.setManaged(false);

        // One section per topic, each small enough to show without scrolling. The connection and
        // model grids are (re)built for the connection mode in updateConnectionModeUi(), so the
        // rows of the other modes are left out rather than greyed.
        connectionSlot.getChildren().add(connectionGrid);
        TabPane sections = profileSections = AiManagerSections.tabPane(
            AiManagerSections.tab("ai.manager.profile.section.connection", connectionSlot),
            AiManagerSections.tab("ai.manager.profile.section.model", modelGrid),
            AiManagerSections.tab("ai.manager.profile.section.limits", buildLimitsSection()),
            AiManagerSections.tab("ai.manager.profile.section.budget", buildBudgetSection()));

        de.kortty.policy.EffectivePolicy policy = de.kortty.policy.PolicyManager.effective();
        var selectedProfileProperty = profileSelector.getSelectionModel().selectedItemProperty();

        Button testButton = new Button(I18n.get("settings.ai.testConnection"));
        testButton.disableProperty().bind(selectedProfileProperty.isNull().or(profileTestRunning));
        testButton.setOnAction(event -> testSelectedProfile());
        applyButtonIcon(testButton, ICON_TEST);

        Button deleteButton = new Button(I18n.get("ai.manager.delete"));
        // Policy-managed profiles are read-only: never deletable, never editable.
        deleteButton.disableProperty().bind(javafx.beans.binding.Bindings.createBooleanBinding(
            () -> selectedProfileProperty.get() == null
                || selectedProfileProperty.get().isPolicyManaged(),
            selectedProfileProperty));
        deleteButton.setOnAction(event -> deleteSelectedProfile());
        applyButtonIcon(deleteButton, ICON_DELETE);

        Button saveButton = new Button(I18n.get("settings.save"));
        saveButton.disableProperty().bind(javafx.beans.binding.Bindings.createBooleanBinding(
            () -> selectedProfileProperty.get() == null
                || selectedProfileProperty.get().isPolicyManaged()
                || !policy.aiProfileEditAllowed(),
            selectedProfileProperty));
        saveButton.setOnAction(event -> saveProfiles());
        applyButtonIcon(saveButton, ICON_SAVE);

        Region editorSpacer = new Region();
        HBox.setHgrow(editorSpacer, Priority.ALWAYS);
        HBox editorActions = new HBox(8, testButton, editorSpacer, deleteButton, saveButton);
        editorActions.setAlignment(Pos.CENTER_LEFT);

        profileInspector.setPrefWidth(215);
        profileInspector.setPadding(new Insets(10));
        profileInspector.setMinWidth(185);
        HBox sectionBody = new HBox(10, sections, profileInspector);
        HBox.setHgrow(sections, Priority.ALWAYS);
        sections.setMinWidth(480);
        VBox editor = new VBox(10, headerGrid, profileTestResultBox, sectionBody, editorActions);
        editor.setMinWidth(480);
        VBox.setVgrow(sectionBody, Priority.ALWAYS);
        profileInspector.visibleProperty().bind(sectionBody.widthProperty().greaterThan(800)
            .and(selectedProfileProperty.isNotNull()));
        profileInspector.managedProperty().bind(profileInspector.visibleProperty());
        // The editor form follows the same rule as the save button.
        editor.disableProperty().bind(javafx.beans.binding.Bindings.createBooleanBinding(
            () -> selectedProfileProperty.get() != null
                && (selectedProfileProperty.get().isPolicyManaged() || !policy.aiProfileEditAllowed()),
            selectedProfileProperty));

        HBox content = new HBox(16, editor);
        HBox.setHgrow(editor, Priority.ALWAYS);
        VBox.setVgrow(content, Priority.ALWAYS);

        Button wizardButton = new Button(I18n.get("ai.wizard.button"));
        wizardButton.setOnAction(event -> openProfileWizard());
        applyButtonIcon(wizardButton, ICON_WIZARD);

        // The label carries its own "+" for the icon-less Settings dialog; here the icon says it.
        Button addButton = new Button(I18n.get("settings.ai.profile.add").replaceFirst("^\\+\\s*", ""));
        addButton.setOnAction(event -> addProfile());
        applyButtonIcon(addButton, ICON_ADD);

        Button refreshButton = new Button(I18n.get("ai.manager.refresh"));
        refreshButton.setOnAction(event -> refreshAll());
        applyButtonIcon(refreshButton, ICON_REFRESH);

        if (!policy.aiProfileCreateAllowed()) {
            addButton.setDisable(true);
            addButton.setTooltip(new Tooltip(I18n.get("policy.aiProfile.createForbidden")));
            wizardButton.setDisable(true);
            wizardButton.setTooltip(new Tooltip(I18n.get("policy.aiProfile.createForbidden")));
        }

        HBox listActions = new HBox(8, wizardButton, addButton, refreshButton);
        listActions.setAlignment(Pos.CENTER_LEFT);
        for (Button button : List.of(wizardButton, addButton, refreshButton, testButton, deleteButton, saveButton)) {
            javafx.scene.text.Text caption = new javafx.scene.text.Text(button.getText());
            caption.fontProperty().bind(button.fontProperty());
            button.minWidthProperty().bind(javafx.beans.binding.Bindings.createDoubleBinding(
                () -> Math.ceil(caption.getLayoutBounds().getWidth() + button.getInsets().getLeft()
                    + button.getInsets().getRight() + button.getGraphic().getLayoutBounds().getWidth()
                    + button.getGraphicTextGap() + 8), caption.layoutBoundsProperty(), button.insetsProperty()));
        }

        VBox root = new VBox(10, listActions, content);
        root.setPadding(new Insets(6));
        VBox.setVgrow(content, Priority.ALWAYS);

        Tab tab = new Tab(I18n.get("ai.manager.tab.profiles"));
        tab.setContent(AiManagerSections.fillingScroller(root));
        SettingsSearchBar.setKeywords(tab, I18n.get("ai.manager.search.keywords.profiles"));
        return tab;
    }

    /** Limits & timeouts: the global timeout first, visibly apart from the per-profile rows. */
    private GridPane buildLimitsSection() {
        GridPane grid = AiManagerSections.formGrid();
        Label globalTimeoutHint = new Label(I18n.get("settings.ai.timeout.hint"));
        globalTimeoutHint.setStyle(MutedTextStyle.HINT);
        HBox globalTimeoutBox = new HBox(6, globalRequestTimeoutSpinner, globalTimeoutHint);
        globalTimeoutBox.setAlignment(Pos.CENTER_LEFT);
        AiManagerSections.addRow(grid, "settings.ai.timeout.global", globalTimeoutBox);
        Label globalTimeoutNote = new Label(I18n.get("ai.manager.profile.limits.globalNote"));
        globalTimeoutNote.setWrapText(true);
        globalTimeoutNote.setStyle(MutedTextStyle.HINT);
        AiManagerSections.addFieldRow(grid, globalTimeoutNote);
        AiManagerSections.addSeparator(grid);

        maxSelectionCharsSpinner.setEditable(true);
        AiManagerSections.addRow(grid, "settings.ai.maxChars", maxSelectionCharsSpinner);

        profileRequestTimeoutSpinner.setEditable(true);
        profileRequestTimeoutSpinner.setPrefWidth(110);
        // Without the override the profile follows the global value, so the spinner would only
        // show a number that has no effect; disabling it keeps the two states distinguishable.
        profileRequestTimeoutSpinner.disableProperty().bind(
            profileRequestTimeoutOverrideCheck.selectedProperty().not());
        Label profileTimeoutHint = new Label(I18n.get("settings.ai.timeout.hint"));
        profileTimeoutHint.setStyle(MutedTextStyle.HINT);
        Tooltip profileTimeoutTooltip = new Tooltip(I18n.get("settings.ai.timeout.profile.tooltip"));
        profileRequestTimeoutOverrideCheck.setTooltip(profileTimeoutTooltip);
        profileRequestTimeoutSpinner.setTooltip(profileTimeoutTooltip);
        HBox profileTimeoutBox = new HBox(
            6, profileRequestTimeoutOverrideCheck, profileRequestTimeoutSpinner, profileTimeoutHint);
        profileTimeoutBox.setAlignment(Pos.CENTER_LEFT);
        AiManagerSections.addRow(grid, "settings.ai.timeout.profile", profileTimeoutBox);

        profileMaxOutputTokensSpinner.setEditable(true);
        profileMaxOutputTokensSpinner.setPrefWidth(110);
        // Without the override korTTY resolves the limit per model and action, so an enabled spinner
        // would only show a number that has no effect.
        profileMaxOutputTokensSpinner.disableProperty().bind(profileMaxOutputTokensOverrideCheck.selectedProperty().not());
        Tooltip maxOutputTooltip = new Tooltip(I18n.get("settings.ai.maxOutput.tooltip"));
        maxOutputTooltip.setWrapText(true);
        maxOutputTooltip.setMaxWidth(480);
        profileMaxOutputTokensOverrideCheck.setTooltip(maxOutputTooltip);
        profileMaxOutputTokensSpinner.setTooltip(maxOutputTooltip);
        Label maxOutputHint = new Label(I18n.get("settings.ai.maxOutput.hint"));
        maxOutputHint.setStyle(MutedTextStyle.HINT);
        HBox maxOutputBox = new HBox(6, profileMaxOutputTokensOverrideCheck, profileMaxOutputTokensSpinner, maxOutputHint);
        maxOutputBox.setAlignment(Pos.CENTER_LEFT);
        AiManagerSections.addRow(grid, "settings.ai.maxOutput", maxOutputBox);
        return grid;
    }

    /** Budget & usage: tokenizer, quota, warning thresholds, reset cycle, prices, and the usage bar. */
    private GridPane buildBudgetSection() {
        GridPane grid = AiManagerSections.formGrid();
        AiManagerSections.addRow(grid, "settings.ai.tokenizer", tokenizerCombo);

        tokenLimitAmountSpinner.setEditable(true);
        HBox tokenLimitBox = new HBox(8, tokenLimitAmountSpinner, tokenLimitUnitCombo);
        AiManagerSections.addRow(grid, "settings.ai.token.limit", tokenLimitBox);

        tokenWarningYellowSpinner.setEditable(true);
        tokenWarningRedSpinner.setEditable(true);
        HBox warningBox = new HBox(
            8,
            new Label(I18n.get("settings.ai.token.warn.yellow")),
            tokenWarningYellowSpinner,
            new Label(I18n.get("settings.ai.token.warn.red")),
            tokenWarningRedSpinner);
        warningBox.setAlignment(Pos.CENTER_LEFT);
        AiManagerSections.addRow(grid, "settings.ai.token.warn", warningBox);

        tokenResetDaysSpinner.setEditable(true);
        HBox resetBox = new HBox(
            8,
            tokenResetDaysSpinner,
            new Label(I18n.get("settings.ai.token.reset.days")),
            new Label(I18n.get("settings.ai.token.reset.anchor")),
            tokenResetAnchorPicker);
        resetBox.setAlignment(Pos.CENTER_LEFT);
        AiManagerSections.addRow(grid, "settings.ai.token.reset", resetBox);

        pricePromptField.setPrefColumnCount(7);
        pricePromptField.setPromptText("0.00");
        priceCompletionField.setPrefColumnCount(7);
        priceCompletionField.setPromptText("0.00");
        priceCurrencyCombo.getItems().setAll("EUR", "USD", "CHF", "GBP");
        priceCurrencyCombo.setEditable(true);
        priceCurrencyCombo.setPrefWidth(90);
        HBox priceBox = new HBox(
            8,
            new Label(I18n.get("settings.ai.price.prompt")),
            pricePromptField,
            new Label(I18n.get("settings.ai.price.completion")),
            priceCompletionField,
            priceCurrencyCombo);
        priceBox.setAlignment(Pos.CENTER_LEFT);
        AiManagerSections.addRow(grid, "settings.ai.price", priceBox);
        Label priceHint = new Label(I18n.get("settings.ai.price.hint"));
        priceHint.setWrapText(true);
        priceHint.setStyle(MutedTextStyle.HINT);
        AiManagerSections.addFieldRow(grid, priceHint);
        AiManagerSections.addSeparator(grid);

        tokenUsageBar.setPrefWidth(360);
        tokenUsageLabel.setWrapText(true);
        tokenUsageLabel.setStyle(MutedTextStyle.HINT);
        VBox usageBox = new VBox(4, tokenUsageBar, tokenUsageLabel);
        AiManagerSections.addRow(grid, "ai.manager.profile.usage", usageBox);
        return grid;
    }

    /** Lays out the connection section for the connection mode in the editor. */
    private void rebuildConnectionSection() {
        AiConnectionMode mode = selectedConnectionMode();
        connectionGrid.getChildren().clear();
        AiManagerSections.addRow(connectionGrid, "settings.ai.connectionMode", connectionModeCombo);
        if (mode == AiConnectionMode.LOCAL_CLI) {
            AiManagerSections.addRow(connectionGrid, "settings.ai.cli.provider", cliProviderBox);
            AiManagerSections.addRow(connectionGrid, "settings.ai.cli.status", cliStatusLabel);
            AiManagerSections.addRow(connectionGrid, "settings.ai.cli.executable", cliExecutableField);
            AiManagerSections.addRow(connectionGrid, "settings.ai.cli.arguments", cliArgumentsTemplateArea);
        } else if (mode != null && mode.isEmbedded()) {
            AiManagerSections.addFieldRow(connectionGrid, embeddedConnectionHintLabel);
        } else {
            AiManagerSections.addRow(connectionGrid, "settings.ai.apiUrl", apiUrlField);
            AiManagerSections.addRow(connectionGrid, "settings.ai.apiKey", apiKeyBox);
            AiManagerSections.addFieldRow(connectionGrid, trustedLocalEndpointCheck);
        }
    }

    /** Lays out the model section; only a CLI profile has the custom-model row. */
    private void rebuildModelSection() {
        modelGrid.getChildren().clear();
        AiManagerSections.addRow(modelGrid, "settings.ai.model", modelBox);
        if (selectedConnectionMode() == AiConnectionMode.LOCAL_CLI) {
            AiManagerSections.addRow(modelGrid, "settings.ai.cli.customModel", cliCustomModelField);
        }
        if (selectedConnectionMode() == AiConnectionMode.EMBEDDED_LLAMA_CPP) {
            AiManagerSections.addRow(modelGrid, "settings.ai.contextSize", contextSizeControl.node());
        }
        AiManagerSections.addRow(modelGrid, "settings.ai.reasoning", reasoningBox);
        AiManagerSections.addRow(modelGrid, "settings.ai.vision", visionCombo);
        AiManagerSections.addRow(modelGrid, "settings.ai.promptPreset", promptPresetCombo);
        AiManagerSections.addRow(modelGrid, "settings.ai.internet.mode", internetAccessModeCombo);
        AiManagerSections.addFieldRow(modelGrid, internetUnsupportedHintLabel);
    }

    private Tab buildAiSkillsTab() {
        Tab tab = new Tab(I18n.get("settings.tab.aiSkills"));
        aiSkillsTab = tab;
        SettingsSearchBar.setKeywords(tab, I18n.get("ai.manager.search.keywords.skills"));
        // The pane (and with it the Monaco WebView: native WebKit + JS bridge + web workers) is
        // built and activated on the first visit, so merely opening the AI Manager never spins up
        // that path.
        LazyTabContent.defer(tab, () -> {
            aiSkillsPane = new AiSkillsPane(app, paneOwner);
            aiSkillsPane.activateEditor();
            // The list and the editor take the dialog's height; a small dialog scrolls and the list keeps its rows.
            return AiManagerSections.fillingScroller(aiSkillsPane);
        });
        return tab;
    }

    /** The korTTY memory: the global and per-connection MEMORY.md files. Built on the first visit, like the skills tab. */
    private Tab buildAiMemoryTab() {
        Tab tab = new Tab(I18n.get("settings.tab.aiMemory"));
        SettingsSearchBar.setKeywords(tab, I18n.get("ai.manager.search.keywords.memory"));
        LazyTabContent.defer(tab, () -> {
            aiMemoryPane = new AiMemoryPane(app, paneOwner, null);
            // The entries and the Markdown editor take the dialog's height; a small dialog scrolls the lower sections
            // (save row, cleanup, external files) instead of squeezing them.
            return AiManagerSections.fillingScroller(aiMemoryPane);
        });
        return tab;
    }

    private Tab buildAgentDesignTab() {
        Tab tab = new Tab(I18n.get("aiAgentDesign.title"));
        if (!de.kortty.policy.PolicyManager.effective().pluginsAllowed()) {
            tab.setDisable(true);
            tab.setTooltip(new Tooltip(de.kortty.policy.PolicyUiSupport.managedByOrganizationText()));
            return tab;
        }
        LazyTabContent.defer(tab, () -> {
            agentDesignPane = new AgentDesignPane(app != null ? app.getGlobalSettingsManager() : null);
            return AiManagerSections.fillingScroller(agentDesignPane);
        });
        tab.selectedProperty().addListener((obs, wasSelected, selected) -> {
            if (selected) {
                de.kortty.telemetry.Telemetry.track(de.kortty.telemetry.TelemetryEvents.TOOL_OPENED,
                    Map.of("tool", "ai_agent_design"));
            }
            if (agentDesignPane != null) {
                agentDesignPane.setActive(selected && agentDesignHostActive);
            }
        });
        return tab;
    }

    /**
     * The options that are not part of a profile — the former Settings → AI tab. Built now rather than on the first
     * visit, so the search line finds its options before the page is opened; it attaches on its first selection.
     * The profile list reaches it through {@link #refreshProfiles()}, which runs after the constructor loads them.
     */
    private Tab buildGeneralTab() {
        Tab tab = new Tab(I18n.get("ai.manager.tab.general"));
        generalPane = new AiGeneralSettingsPane(app);
        LazyTabContent.defer(tab, generalPane);
        SettingsSearchBar.setKeywords(tab, I18n.get("ai.manager.search.keywords.general"));
        return tab;
    }

    /** Built now for the same reason as the General page; the profile list arrives with {@link #refreshProfiles()}. */
    private Tab buildLocalPreferencesTab() {
        Tab tab = new Tab(I18n.get("ai.local.preferences.tab"));
        localPreferencesPane = new AiLocalPreferencesPane(app);
        LazyTabContent.defer(tab, localPreferencesPane);
        SettingsSearchBar.setKeywords(tab, I18n.get("ai.manager.search.keywords.localAi"));
        return tab;
    }

    private Tab buildLocalModelsTab() {
        Tab tab = new Tab(I18n.get("ai.local.models.tab"));
        localModelsTab = tab;
        SettingsSearchBar.setKeywords(tab, I18n.get("ai.manager.search.keywords.localModels"));
        // The constructor ends with refresh(): registry reload, runtime status, table refresh.
        LazyTabContent.defer(tab, () -> {
            localModelManagerPane = new LocalModelManagerPane(app, paneOwner, this::mergeExternalProfileChanges);
            BorderPane browser = new BorderPane(AiManagerSections.fillingScroller(localModelManagerPane));
            browser.setBottom(localModelManagerPane.detachDownloadBar());
            return browser;
        });
        return tab;
    }

    /** The Local Models pane, built now if its tab was never visited (the RAG wizard needs it). */
    private LocalModelManagerPane ensureLocalModelManagerPane() {
        if (localModelManagerPane == null && localModelsTab != null) {
            LazyTabContent.ensureContent(localModelsTab);
        }
        return localModelManagerPane;
    }

    private Tab buildKnowledgeStoresTab() {
        Tab tab = new Tab(I18n.get("ai.rag.tab"));
        SettingsSearchBar.setKeywords(tab, I18n.get("ai.manager.search.keywords.knowledge"));
        if (ownerWindow == null) {
            // Headless UI harnesses intentionally have no application owner or configuration
            // lifecycle. Avoid starting file watchers against the real user directory there.
            tab.setContent(new Label(I18n.get("ai.rag.unavailable")));
            return tab;
        }
        // The constructor starts the source watch service and ends with refresh().
        LazyTabContent.defer(tab, () -> {
            try {
                knowledgeStorePane = new RagKnowledgeStorePane(app, paneOwner, this::mergeExternalProfileChanges,
                    () -> {
                        LocalModelManagerPane models = ensureLocalModelManagerPane();
                        if (models != null) {
                            models.openEmbeddingSetupWizard();
                        }
                    });
                return knowledgeStorePane;
            } catch (java.io.IOException error) {
                logger.warn("Could not initialize knowledge-store manager", error);
                return new Label(I18n.get("ai.rag.unavailable"));
            }
        });
        return tab;
    }

    private void refreshAll() {
        refreshProfiles();
        // Panes that were never visited refresh themselves when they are built.
        if (localModelManagerPane != null) {
            localModelManagerPane.refresh();
        }
        if (knowledgeStorePane != null) {
            knowledgeStorePane.refresh();
        }
    }

    private void refreshProfiles() {
        List<AiProfile> loadedProfiles = loadProfiles();
        String selectedProfileId = selectedProfile != null ? selectedProfile.getId() : null;
        defaultProfileId = getConfiguredDefaultProfileId();
        globalRequestTimeoutSpinner.getValueFactory().setValue(configuredGlobalRequestTimeoutMinutes());
        profiles.setAll(loadedProfiles);
        if (generalPane != null) {
            generalPane.refreshProfiles(profiles);
        }
        if (localPreferencesPane != null) {
            localPreferencesPane.refresh(profiles);
        }
        refreshDefaultProfileSelection(defaultProfileId);
        if (selectedProfileId != null) {
            for (AiProfile profile : profiles) {
                if (selectedProfileId.equals(profile.getId())) {
                    profileSelector.getSelectionModel().select(profile);
                    return;
                }
            }
        }
        if (!profiles.isEmpty()) {
            profileSelector.getSelectionModel().selectFirst();
        } else {
            selectedProfile = null;
            loadSelectedProfile(null);
        }
    }

    private void mergeExternalProfileChanges() {
        String selectedProfileId = selectedProfile != null ? selectedProfile.getId() : null;
        defaultProfileId = getConfiguredDefaultProfileId();
        profiles.setAll(mergeExternalProfiles(profiles, loadProfiles()));
        if (generalPane != null) {
            generalPane.refreshProfiles(profiles);
        }
        if (localPreferencesPane != null) {
            localPreferencesPane.refresh(profiles);
        }
        refreshDefaultProfileSelection(defaultProfileId);
        if (selectedProfileId != null) {
            profiles.stream().filter(profile -> selectedProfileId.equals(profile.getId())).findFirst()
                .ifPresent(profileSelector.getSelectionModel()::select);
        }
    }

    static List<AiProfile> mergeExternalProfiles(
        List<AiProfile> drafts,
        List<AiProfile> persisted
    ) {
        java.util.LinkedHashMap<String, AiProfile> draftById = new java.util.LinkedHashMap<>();
        for (AiProfile draft : drafts != null ? drafts : List.<AiProfile>of()) {
            if (draft != null && draft.getId() != null) {
                draftById.put(draft.getId(), draft);
            }
        }
        List<AiProfile> merged = new ArrayList<>();
        for (AiProfile stored : persisted != null ? persisted : List.<AiProfile>of()) {
            if (stored == null) {
                continue;
            }
            AiProfile draft = stored.getId() != null ? draftById.remove(stored.getId()) : null;
            if (draft == null) {
                merged.add(new AiProfile(stored));
            } else {
                // Local-model and knowledge-store callbacks only own role/store assignments.
                // Preserve every unsaved form field while merging the externally persisted list.
                draft.setRagStoreIds(stored.getRagStoreIds());
                merged.add(draft);
            }
        }
        merged.addAll(draftById.values());
        return List.copyOf(merged);
    }

    /** @return the persisted global AI timeout in minutes; 0 means AI requests never time out. */
    private int configuredGlobalRequestTimeoutMinutes() {
        GlobalSettings settings = app != null && app.getGlobalSettingsManager() != null
            ? app.getGlobalSettingsManager().getSettings()
            : null;
        return settings != null ? settings.getAiRequestTimeoutMinutes() : 0;
    }

    private List<AiProfile> loadProfiles() {
        GlobalSettings settings = app != null && app.getGlobalSettingsManager() != null
            ? app.getGlobalSettingsManager().getSettings()
            : null;
        if (settings == null || settings.getAiProfiles() == null) {
            return List.of();
        }
        List<AiProfile> copies = new ArrayList<>();
        for (AiProfile profile : settings.getAiProfiles()) {
            if (profile != null) {
                copies.add(new AiProfile(profile));
            }
        }
        return copies;
    }

    private String getConfiguredDefaultProfileId() {
        GlobalSettings settings = app != null && app.getGlobalSettingsManager() != null
            ? app.getGlobalSettingsManager().getSettings()
            : null;
        return settings != null ? settings.getDefaultAiProfileId() : null;
    }

    private void persistDefaultProfileSelection() {
        GlobalSettings settings = app != null && app.getGlobalSettingsManager() != null
            ? app.getGlobalSettingsManager().getSettings()
            : null;
        if (settings == null || Objects.equals(settings.getDefaultAiProfileId(), defaultProfileId)) {
            return;
        }
        if (defaultProfileId != null && !isPersistedProfileId(settings, defaultProfileId)) {
            // A brand-new profile is not in the stored settings yet; the default selection is
            // persisted together with the profile by the explicit save.
            return;
        }
        settings.setDefaultAiProfileId(defaultProfileId);
        try {
            app.getGlobalSettingsManager().save();
            statusLabel.setText(I18n.get("settings.ai.defaultProfile.saved"));
        } catch (Exception e) {
            statusLabel.setText(e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
        }
    }

    private boolean isPersistedProfileId(GlobalSettings settings, String profileId) {
        if (settings.getAiProfiles() == null) {
            return false;
        }
        for (AiProfile profile : settings.getAiProfiles()) {
            if (profile != null && profileId.equals(profile.getId())) {
                return true;
            }
        }
        return false;
    }

    private void refreshDefaultProfileSelection(String preferredProfileId) {
        AiProfile selection = findProfileById(preferredProfileId);
        if (selection == null) {
            selection = findProfileById(defaultProfileId);
        }
        if (selection == null && !profiles.isEmpty()) {
            selection = profiles.getFirst();
        }
        defaultProfileId = selection != null ? ensureProfileId(selection) : null;
        refreshDefaultProfileCheck();
        refreshProfileSelector();
    }

    private AiProfile findProfileById(String profileId) {
        if (profileId == null || profileId.isBlank()) {
            return null;
        }
        for (AiProfile profile : profiles) {
            if (profile != null && profileId.equals(profile.getId())) {
                return profile;
            }
        }
        return null;
    }

    // Shared inline-SVG button glyphs live in ButtonIcons; the aliases keep call sites short.
    private static final String ICON_WIZARD = ButtonIcons.WIZARD;
    private static final String ICON_ADD = ButtonIcons.ADD;
    private static final String ICON_TEST = ButtonIcons.TEST;
    private static final String ICON_DELETE = ButtonIcons.DELETE;
    private static final String ICON_REFRESH = ButtonIcons.REFRESH;
    private static final String ICON_SAVE = ButtonIcons.SAVE;

    private static void applyButtonIcon(Button button, String svgPathData) {
        // Use the transformed bounds for layout, otherwise the scaled SVG clips button captions.
        javafx.scene.shape.SVGPath glyph = new javafx.scene.shape.SVGPath();
        glyph.setContent(svgPathData);
        glyph.setScaleX(0.6);
        glyph.setScaleY(0.6);
        glyph.fillProperty().bind(button.textFillProperty());
        button.setGraphic(new javafx.scene.Group(glyph));
        button.setGraphicTextGap(6);
    }

    private void openProfileWizard() {
        if (!de.kortty.policy.PolicyManager.effective().aiProfileCreateAllowed()) {
            return;
        }
        AiProfileWizardDialog wizard = new AiProfileWizardDialog(ownerWindow);
        wizard.initOwner(ownerWindow.getStage());
        wizard.showAndWait().ifPresent(created -> {
            refreshProfiles();
            String createdId = created.getId();
            if (createdId != null) {
                for (AiProfile profile : profiles) {
                    if (createdId.equals(profile.getId())) {
                        profileSelector.getSelectionModel().select(profile);
                        break;
                    }
                }
            }
        });
    }

    private void addProfile() {
        if (!de.kortty.policy.PolicyManager.effective().aiProfileCreateAllowed()) {
            return;
        }
        snapshotSelectedProfileState();
        AiProfile profile = new AiProfile();
        profile.setId(UUID.randomUUID().toString());
        profile.setName(createDefaultProfileName());
        profile.setConnectionMode(AiConnectionMode.HTTP_API);
        profile.setApiUrl(DEFAULT_AI_API_URL);
        profile.setModelSelectionMode(AiModelSelectionMode.MANUAL);
        profile.setMaxSelectionChars(AiProfile.DEFAULT_MAX_SELECTION_CHARS);
        profile.setTokenizerType(AiTokenizerType.ESTIMATE);
        profile.setTokenLimitUnit(AiTokenLimitUnit.THOUSANDS);
        profile.setTokenResetPeriodDays(30);
        profile.setTokenResetAnchorDate(LocalDate.now().toString());
        profile.setTokenUsageCycleStartDate(LocalDate.now().toString());
        profiles.add(0, profile);
        refreshDefaultProfileSelection(defaultProfileId != null ? defaultProfileId : profile.getId());
        profileSelector.getSelectionModel().select(profile);
        refreshProfileSelector();
    }

    private String createDefaultProfileName() {
        String baseName = I18n.get("settings.ai.profile.newDefault");
        int suffix = 1;
        String candidate = baseName;
        while (containsProfileName(candidate)) {
            suffix++;
            candidate = baseName + " " + suffix;
        }
        return candidate;
    }

    private boolean containsProfileName(String candidate) {
        for (AiProfile profile : profiles) {
            if (profile != null && candidate.equalsIgnoreCase(displayName(profile))) {
                return true;
            }
        }
        return false;
    }

    private void deleteSelectedProfile() {
        AiProfile profile = profileSelector.getSelectionModel().getSelectedItem();
        if (profile == null) {
            return;
        }
        boolean removedDefaultProfile = profile.getId() != null && profile.getId().equals(defaultProfileId);
        profiles.remove(profile);
        if (profile.getId() != null) {
            plainApiKeysByProfileId.remove(profile.getId());
            clearedApiKeysByProfileId.remove(profile.getId());
        }
        if (removedDefaultProfile) {
            defaultProfileId = profiles.isEmpty() ? null : ensureProfileId(profiles.getFirst());
        }
        refreshDefaultProfileSelection(defaultProfileId);
        if (profiles.isEmpty()) {
            selectedProfile = null;
            loadSelectedProfile(null);
        } else {
            profileSelector.getSelectionModel().selectFirst();
        }
        if (saveProfiles()) {
            refreshProfileSelector();
        }
    }

    private javafx.util.StringConverter<AiReasoningEffort> createReasoningConverter() {
        return new javafx.util.StringConverter<>() {
            @Override
            public String toString(AiReasoningEffort object) {
                return object == null
                    ? ""
                    : I18n.get("settings.ai.reasoning." + object.messageKeySuffix());
            }

            @Override
            public AiReasoningEffort fromString(String string) {
                return null;
            }
        };
    }

    private javafx.util.StringConverter<AiInternetAccessMode> createInternetModeConverter() {
        return new javafx.util.StringConverter<>() {
            @Override
            public String toString(AiInternetAccessMode object) {
                return object == null
                    ? ""
                    : I18n.get("settings.ai.internet.mode." + object.messageKeySuffix());
            }

            @Override
            public AiInternetAccessMode fromString(String string) {
                return null;
            }
        };
    }

    private javafx.util.StringConverter<AiConnectionMode> createConnectionModeConverter() {
        return new javafx.util.StringConverter<>() {
            @Override
            public String toString(AiConnectionMode object) {
                if (object == null) {
                    return "";
                }
                if (object == AiConnectionMode.EMBEDDED_MLX && !de.kortty.ai.mlx.MlxPlatform.isSupported()) {
                    return I18n.get("settings.ai.connectionMode.embedded_mlx.unavailable");
                }
                return I18n.get("settings.ai.connectionMode." + object.name().toLowerCase(Locale.ROOT));
            }

            @Override
            public AiConnectionMode fromString(String string) {
                return null;
            }
        };
    }

    private javafx.util.StringConverter<AiCliProviderDescriptor> createCliProviderConverter() {
        return new javafx.util.StringConverter<>() {
            @Override
            public String toString(AiCliProviderDescriptor object) {
                return object != null ? object.displayName() : "";
            }

            @Override
            public AiCliProviderDescriptor fromString(String string) {
                return null;
            }
        };
    }

    private String modelEditorText() {
        return modelCombo != null && modelCombo.getEditor() != null
            ? modelCombo.getEditor().getText()
            : null;
    }

    private String modelTextForReasoning() {
        if (isEmbeddedModeSelected()) {
            return selectedProfile != null ? trimToNull(selectedProfile.getEmbeddedModelId()) : trimToNull(modelEditorText());
        }
        if (isCliModeSelected()) {
            String editorText = trimToNull(modelEditorText());
            if (AI_MODEL_DEFAULT_LABEL.equals(editorText)) {
                return null;
            }
            if (AI_MODEL_CUSTOM_LABEL.equals(editorText)) {
                return trimToNull(cliCustomModelField.getText());
            }
            return editorText != null ? editorText : trimToNull(cliCustomModelField.getText());
        }
        String editorText = trimToNull(modelEditorText());
        if (AI_MODEL_DEFAULT_LABEL.equals(editorText)) {
            return null;
        }
        if (AI_MODEL_AUTO_LABEL.equals(editorText) && selectedProfile != null) {
            return selectedProfile.getModel();
        }
        return editorText;
    }

    private void loadModelSelection(AiProfile profile) {
        if (profile != null && profile.getConnectionMode().isEmbedded()) {
            List<String> ids = localEmbeddedModelIds(profile.getConnectionMode());
            String configured = trimToNull(profile.getEmbeddedModelId());
            if (configured != null && !ids.contains(configured)) {
                ids = new ArrayList<>(ids);
                ids.add(configured);
            }
            modelCombo.getItems().setAll(ids);
            modelCombo.getEditor().setText(configured != null ? configured : "");
            return;
        }
        if (profile != null && profile.getConnectionMode() == AiConnectionMode.LOCAL_CLI) {
            loadCliModelSelection(profile);
            return;
        }
        String apiUrl = trimToNull(profile.getApiUrl());
        String model = trimToNull(profile.getModel());
        modelCombo.getItems().setAll(AiModelComboSupport.buildModelItems(
            AI_MODEL_DEFAULT_LABEL, AI_MODEL_AUTO_LABEL, apiUrl, List.of(), model));
        AiModelSelectionMode mode = profile.getModelSelectionMode();
        if (mode == AiModelSelectionMode.DEFAULT) {
            modelCombo.getSelectionModel().select(AI_MODEL_DEFAULT_LABEL);
        } else if (mode == AiModelSelectionMode.AUTO && AiModelComboSupport.supportsAutoModel(apiUrl)) {
            modelCombo.getSelectionModel().select(AI_MODEL_AUTO_LABEL);
        } else if (mode == AiModelSelectionMode.AUTO) {
            // Auto cannot resolve a model for a remote/cloud endpoint: show nothing so the user
            // picks a concrete model instead of hitting a runtime error.
            modelCombo.getEditor().setText("");
        } else {
            modelCombo.getEditor().setText(model != null ? model : "");
        }
    }

    private void snapshotModelSelection(AiProfile profile) {
        if (profile.getConnectionMode().isEmbedded()) {
            profile.setEmbeddedModelId(trimToNull(modelEditorText()));
            profile.setModelSelectionMode(AiModelSelectionMode.MANUAL);
            profile.setModel(null);
            return;
        }
        if (profile.getConnectionMode() == AiConnectionMode.LOCAL_CLI) {
            String editorText = trimToNull(modelEditorText());
            if (AI_MODEL_DEFAULT_LABEL.equals(editorText)) {
                profile.setModelSelectionMode(AiModelSelectionMode.DEFAULT);
                profile.setModel(null);
                return;
            }
            String customModel = trimToNull(cliCustomModelField.getText());
            profile.setModelSelectionMode(AiModelSelectionMode.MANUAL);
            profile.setModel(AI_MODEL_CUSTOM_LABEL.equals(editorText)
                ? customModel
                : editorText != null ? editorText : customModel);
            return;
        }
        String editorText = trimToNull(modelEditorText());
        if (AI_MODEL_DEFAULT_LABEL.equals(editorText)) {
            profile.setModelSelectionMode(AiModelSelectionMode.DEFAULT);
            profile.setModel(null);
            return;
        }
        if (AI_MODEL_AUTO_LABEL.equals(editorText)) {
            profile.setModelSelectionMode(AiModelSelectionMode.AUTO);
            return;
        }
        profile.setModelSelectionMode(AiModelSelectionMode.MANUAL);
        profile.setModel(editorText);
    }

    private void resetHttpModelList() {
        if (loadingProfile || selectedProfile == null || isCliModeSelected() || isEmbeddedModeSelected()) {
            return;
        }
        modelListRequest = null;
        preserveModelItems(List.of());
        updateModelRefreshButton();
    }

    private void updateModelRefreshButton() {
        refreshModelsButton.setDisable(modelListRequest != null || selectedProfile == null || isCliModeSelected()
            || (!isEmbeddedModeSelected() && !LocalLmModelResolver.canListModels(trimToNull(apiUrlField.getText()))));
    }

    private void refreshModels(boolean showErrors) {
        if (isEmbeddedModeSelected()) {
            List<String> ids = localEmbeddedModelIds(selectedConnectionMode());
            String selected = trimToNull(modelEditorText());
            modelCombo.getItems().setAll(ids);
            if (selected != null) {
                modelCombo.getEditor().setText(selected);
            }
            return;
        }
        String apiUrl = trimToNull(apiUrlField.getText());
        if (modelListRequest != null || selectedProfile == null || isCliModeSelected()
            || !LocalLmModelResolver.canListModels(apiUrl)) {
            return;
        }
        String enteredKey = trimToNull(apiKeyField.getText());
        String apiKey = enteredKey != null || clearApiKeyCheck.isSelected()
            ? enteredKey : getPlainApiKey(selectedProfile);
        Object request = new Object();
        modelListRequest = request;
        updateModelRefreshButton();
        CompletableFuture
            .supplyAsync(() -> {
                try {
                    return LocalLmModelResolver.loadAvailableModelNames(apiUrl, apiKey);
                } catch (Exception ex) {
                    throw new RuntimeException(ex);
                }
            })
            .whenComplete((models, throwable) -> Platform.runLater(() -> {
                if (modelListRequest != request) {
                    return;
                }
                modelListRequest = null;
                updateModelRefreshButton();
                if (throwable != null) {
                    if (showErrors) {
                        Throwable cause = throwable.getCause() != null ? throwable.getCause() : throwable;
                        showSimpleAlert(Alert.AlertType.ERROR, I18n.get("ai.wizard.server.model.loadFailed",
                            cause.getMessage() != null ? cause.getMessage() : cause.getClass().getSimpleName()));
                    }
                    return;
                }
                preserveModelItems(models);
                if (models.isEmpty() && showErrors) {
                    showSimpleAlert(Alert.AlertType.INFORMATION, I18n.get("ai.model.list.empty"));
                }
            }));
    }

    private void preserveModelItems(List<String> loadedModels) {
        String currentText = modelEditorText();
        String apiUrl = apiUrlField != null ? trimToNull(apiUrlField.getText()) : null;
        modelCombo.getItems().setAll(AiModelComboSupport.buildModelItems(
            AI_MODEL_DEFAULT_LABEL, AI_MODEL_AUTO_LABEL, apiUrl, loadedModels, trimToNull(currentText)));
        if (currentText != null) {
            modelCombo.getEditor().setText(currentText);
        }
    }

    private void refreshReasoningOptions(AiReasoningEffort requestedEffort) {
        AiProfile editorProfile = buildReasoningEditorProfile();
        boolean discoveryPending = startReasoningDiscoveryIfStale(editorProfile);
        List<AiReasoningEffort> options = editorProfile != null
            ? AiReasoningSupport.availableEfforts(editorProfile)
            : List.of(AiReasoningEffort.DISABLED);
        AiReasoningEffort selected = AiReasoningSupport.normalize(requestedEffort, options);
        rebuildingReasoningOptions = true;
        try {
            reasoningCombo.getItems().setAll(options);
            reasoningCombo.getSelectionModel().select(selected);
        } finally {
            rebuildingReasoningOptions = false;
        }
        // While the endpoint is still being asked, the list above is only the model-name fallback.
        // Showing it is fine, writing it into the profile is not: it would replace the stored level
        // with Disabled a moment before the answer restores the levels that level belongs to.
        if (selectedProfile != null && !loadingProfile && !discoveryPending) {
            selectedProfile.setReasoningEffort(selected);
        }
    }

    /**
     * Asks the endpoint for the reasoning levels of the model now in the editor when the stored
     * result belongs to a different endpoint or model. Without this the picker falls back to the
     * model-name defaults on every model change — and those know nothing about locally served
     * models, so the list collapses to Disabled until the user presses the refresh button again.
     *
     * @return {@code true} while a lookup for the editor's current key is in flight
     */
    private boolean startReasoningDiscoveryIfStale(AiProfile editorProfile) {
        if (editorProfile == null || !AiReasoningDiscoveryService.canDiscoverFromMetadata(editorProfile)) {
            return false;
        }
        String key = AiReasoningSupport.discoveryKey(editorProfile);
        if (key.equals(editorProfile.getReasoningDiscoveryKey())) {
            return false;
        }
        if (attemptedReasoningDiscoveryKeys.contains(key)) {
            // Asked before and the endpoint could not identify that model; the refresh button stays
            // available for a deliberate retry.
            return false;
        }
        if (key.equals(pendingReasoningDiscoveryKey)) {
            return true;
        }
        pendingReasoningDiscoveryKey = key;
        reasoningDiscoveryDelay.playFromStart();
        return true;
    }

    /** Runs the delayed lookup for whatever the editor settled on. */
    private void runPendingReasoningDiscovery() {
        String key = pendingReasoningDiscoveryKey;
        AiProfile editorProfile = buildReasoningEditorProfile();
        if (key == null || editorProfile == null
            || !key.equals(AiReasoningSupport.discoveryKey(editorProfile))) {
            pendingReasoningDiscoveryKey = null;
            return;
        }
        attemptedReasoningDiscoveryKeys.add(key);
        AiProfile snapshot = new AiProfile(editorProfile);
        String profileId = selectedProfile != null ? selectedProfile.getId() : null;
        String apiKey = selectedProfile != null ? getPlainApiKey(selectedProfile) : null;
        CompletableFuture
            .supplyAsync(() -> AiReasoningDiscoveryService.discoverFromMetadata(snapshot, apiKey))
            .whenComplete((result, throwable) -> Platform.runLater(() -> {
                if (!key.equals(pendingReasoningDiscoveryKey)) {
                    return;
                }
                pendingReasoningDiscoveryKey = null;
                if (throwable != null || result == null || result.isEmpty()) {
                    return;
                }
                if (selectedProfile == null
                    || (profileId != null && !profileId.equals(selectedProfile.getId()))
                    || !key.equals(AiReasoningSupport.discoveryKey(buildReasoningEditorProfile()))) {
                    return;
                }
                selectedProfile.setReasoningDiscoveryKey(key);
                selectedProfile.setDiscoveredReasoningEfforts(result.get().reasoningEfforts());
                selectedProfile.setDiscoveredVisionCapable(result.get().visionCapable());
                refreshReasoningOptions(selectedProfile.getReasoningEffort());
            }));
    }

    private AiProfile buildReasoningEditorProfile() {
        if (selectedProfile == null) {
            return null;
        }
        AiProfile profile = new AiProfile(selectedProfile);
        profile.setConnectionMode(connectionModeCombo != null ? connectionModeCombo.getValue() : profile.getConnectionMode());
        profile.setApiUrl(apiUrlField != null ? trimToNull(apiUrlField.getText()) : profile.getApiUrl());
        profile.setCliProviderId(selectedCliProviderId());
        profile.setCliExecutablePath(cliExecutableField != null ? trimToNull(cliExecutableField.getText()) : profile.getCliExecutablePath());
        profile.setCliArgumentsTemplate(cliArgumentsTemplateArea != null
            ? trimToNull(cliArgumentsTemplateArea.getText())
            : profile.getCliArgumentsTemplate());
        applyModelEditorSelection(profile);
        return profile;
    }

    private void applyModelEditorSelection(AiProfile profile) {
        String editorText = trimToNull(modelEditorText());
        if (profile.getConnectionMode().isEmbedded()) {
            profile.setEmbeddedModelId(editorText);
            profile.setModelSelectionMode(AiModelSelectionMode.MANUAL);
            profile.setModel(null);
            return;
        }
        if (profile.getConnectionMode() == AiConnectionMode.LOCAL_CLI) {
            if (AI_MODEL_DEFAULT_LABEL.equals(editorText)) {
                profile.setModelSelectionMode(AiModelSelectionMode.DEFAULT);
                profile.setModel(null);
                return;
            }
            String customModel = cliCustomModelField != null ? trimToNull(cliCustomModelField.getText()) : null;
            profile.setModelSelectionMode(AiModelSelectionMode.MANUAL);
            profile.setModel(AI_MODEL_CUSTOM_LABEL.equals(editorText)
                ? customModel
                : editorText != null ? editorText : customModel);
            return;
        }
        if (AI_MODEL_DEFAULT_LABEL.equals(editorText)) {
            profile.setModelSelectionMode(AiModelSelectionMode.DEFAULT);
            profile.setModel(null);
            return;
        }
        if (AI_MODEL_AUTO_LABEL.equals(editorText)) {
            profile.setModelSelectionMode(AiModelSelectionMode.AUTO);
            return;
        }
        profile.setModelSelectionMode(AiModelSelectionMode.MANUAL);
        profile.setModel(editorText);
    }

    private void refreshReasoningFromConnection(Button refreshButton) {
        snapshotSelectedProfileState();
        if (selectedProfile == null || profileTestRunning.get()) {
            return;
        }
        if (selectedProfile.getConnectionMode() != AiConnectionMode.LOCAL_CLI
            && !selectedProfile.getConnectionMode().isEmbedded()
            && trimToNull(selectedProfile.getApiUrl()) == null) {
            showSimpleAlert(Alert.AlertType.WARNING, I18n.get("settings.ai.error.noUrl"));
            return;
        }
        if (requiresModelForTest(selectedProfile) && !hasConfiguredTestModel(selectedProfile)) {
            showSimpleAlert(Alert.AlertType.WARNING, I18n.get("settings.ai.error.noModel"));
            return;
        }
        String internetProblem = internetConfigurationProblem(selectedProfile);
        if (internetProblem != null) {
            statusLabel.setText(I18n.get("settings.ai.error.testFailed"));
            showSimpleAlert(Alert.AlertType.ERROR, internetProblem);
            return;
        }
        AiProfile profileSnapshot = new AiProfile(selectedProfile);
        String profileId = profileSnapshot.getId();
        String discoveryKey = AiReasoningSupport.discoveryKey(profileSnapshot);
        String apiKey = getPlainApiKey(selectedProfile);
        AiInternetAccessConfiguration internetConfig = buildInternetAccessConfiguration(selectedProfile);
        GlobalSettings settings = app != null && app.getGlobalSettingsManager() != null
            ? app.getGlobalSettingsManager().getSettings()
            : null;
        AiSkillPromptSupport skillPromptSupport = AiSkillPromptSupport.fromSettings(settings);
        AiProfile tested = selectedProfile;
        profileTestRunning.set(true);
        refreshButton.setDisable(true);
        statusLabel.setText(I18n.get("settings.ai.reasoning.refresh"));
        CompletableFuture
            .supplyAsync(() -> {
                try {
                    return AiReasoningDiscoveryService.discover(
                        profileSnapshot,
                        apiKey,
                        internetConfig,
                        skillPromptSupport);
                } catch (Exception ex) {
                    // Not a RuntimeException: its message would be ex.toString(), and the alert
                    // below would show "java.lang.IllegalStateException: ..." instead of the reason.
                    throw new java.util.concurrent.CompletionException(ex);
                }
            })
            .whenComplete((result, throwable) -> Platform.runLater(() -> {
                profileTestRunning.set(false);
                if (selectedProfile != tested) {
                    return;
                }
                refreshButton.setDisable(false);
                if (isStaleReasoningRefresh(profileId, discoveryKey)) {
                    return;
                }
                if (throwable != null) {
                    statusLabel.setText(I18n.get("settings.ai.reasoning.refresh.failed"));
                    Throwable cause = throwable.getCause() != null ? throwable.getCause() : throwable;
                    showSimpleAlert(Alert.AlertType.ERROR,
                        cause.getMessage() != null ? cause.getMessage() : cause.toString());
                    return;
                }
                List<AiReasoningEffort> discovered = AiReasoningSupport.normalizeOptions(result.reasoningEfforts());
                selectedProfile.setReasoningDiscoveryKey(discoveryKey);
                selectedProfile.setDiscoveredReasoningEfforts(discovered);
                selectedProfile.setDiscoveredVisionCapable(result.visionCapable());
                refreshReasoningOptions(reasoningCombo.getValue());
                statusLabel.setText(discovered.size() > 1
                    ? I18n.get("settings.ai.reasoning.refresh.success", formatReasoningOptions(discovered))
                    : I18n.get("settings.ai.reasoning.refresh.none"));
            }));
    }

    private boolean isStaleReasoningRefresh(String profileId, String discoveryKey) {
        return selectedProfile == null
            || (profileId != null && !profileId.equals(selectedProfile.getId()))
            || !discoveryKey.equals(AiReasoningSupport.discoveryKey(selectedProfile));
    }

    private String formatReasoningOptions(List<AiReasoningEffort> options) {
        return AiReasoningSupport.normalizeOptions(options).stream()
            .map(effort -> I18n.get("settings.ai.reasoning." + effort.messageKeySuffix()))
            .collect(java.util.stream.Collectors.joining(", "));
    }

    private void loadCliModelSelection(AiProfile profile) {
        List<String> items = new ArrayList<>();
        items.add(AI_MODEL_DEFAULT_LABEL);
        items.add(AI_MODEL_CUSTOM_LABEL);
        AiCliProviderRegistry.find(profile.getCliProviderId())
            .ifPresent(provider -> provider.modelPresets().forEach(preset -> {
                if (!preset.modelName().isBlank() && !items.contains(preset.modelName())) {
                    items.add(preset.modelName());
                }
            }));
        String model = trimToNull(profile.getModel());
        if (model != null && !items.contains(model)) {
            items.add(model);
        }
        modelCombo.getItems().setAll(items);
        if (profile.getModelSelectionMode() == AiModelSelectionMode.DEFAULT) {
            modelCombo.getSelectionModel().select(AI_MODEL_DEFAULT_LABEL);
            cliCustomModelField.clear();
        } else if (model == null) {
            modelCombo.getSelectionModel().select(AI_MODEL_CUSTOM_LABEL);
            cliCustomModelField.clear();
        } else if (items.indexOf(model) > 0 && AiCliProviderRegistry.find(profile.getCliProviderId())
            .map(provider -> provider.modelPresets().stream().anyMatch(preset -> model.equalsIgnoreCase(preset.modelName())))
            .orElse(false)) {
            modelCombo.getSelectionModel().select(model);
            cliCustomModelField.clear();
        } else {
            modelCombo.getSelectionModel().select(AI_MODEL_CUSTOM_LABEL);
            cliCustomModelField.setText(model);
        }
    }

    private boolean isCliModeSelected() {
        return selectedConnectionMode() == AiConnectionMode.LOCAL_CLI;
    }

    private boolean isEmbeddedModeSelected() {
        AiConnectionMode mode = selectedConnectionMode();
        return mode != null && mode.isEmbedded();
    }

    /** Mode from the editor combo, falling back to the selected profile while no editor value exists. */
    private AiConnectionMode selectedConnectionMode() {
        AiConnectionMode mode = connectionModeCombo != null ? connectionModeCombo.getValue() : null;
        if (mode != null) {
            return mode;
        }
        return selectedProfile != null ? selectedProfile.getConnectionMode() : null;
    }

    private List<String> localEmbeddedModelIds(AiConnectionMode mode) {
        try {
            if (mode == AiConnectionMode.EMBEDDED_MLX) {
                return de.kortty.ai.mlx.MlxModelRegistry
                    .inDirectory(KorTTYApplication.getConfigDirectory().resolve("llm"))
                    .list().stream()
                    .map(de.kortty.ai.mlx.MlxModel::getId)
                    .sorted(String.CASE_INSENSITIVE_ORDER)
                    .toList();
            }
            return de.kortty.ai.llama.LlamaModelRegistry
                .inDirectory(KorTTYApplication.getConfigDirectory().resolve("llm"))
                .list().stream()
                .filter(model -> model.getPurpose() == de.kortty.ai.llama.LlamaModelPurpose.CHAT)
                .map(de.kortty.ai.llama.LlamaModel::getId)
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
        } catch (RuntimeException error) {
            statusLabel.setText(error.getMessage() != null ? error.getMessage() : error.getClass().getSimpleName());
            return List.of();
        }
    }

    private String selectedCliProviderId() {
        AiCliProviderDescriptor provider = cliProviderCombo != null ? cliProviderCombo.getValue() : null;
        if (provider != null) {
            return provider.id();
        }
        return selectedProfile != null ? selectedProfile.getCliProviderId() : null;
    }

    private void ensureCliDefaults(AiProfile profile) {
        if (profile == null || profile.getConnectionMode() != AiConnectionMode.LOCAL_CLI) {
            return;
        }
        if (trimToNull(profile.getCliProviderId()) == null) {
            profile.setCliProviderId(AiCliProviderRegistry.defaultProvider().id());
        }
        String currentTemplate = trimToNull(profile.getCliArgumentsTemplate());
        if (currentTemplate == null
            || AiCliProviderRegistry.isDeprecatedDefaultArgumentTemplate(profile.getCliProviderId(), currentTemplate)) {
            AiCliProviderRegistry.defaultArgumentPreset(profile.getCliProviderId())
                .ifPresent(preset -> {
                    String template = preset.argumentsTemplate();
                    if (template.isBlank()) {
                        return;
                    }
                    profile.setCliArgumentsTemplate(template);
                    if (!AiCliArgumentTemplate.requiresModel(template)) {
                        profile.setModelSelectionMode(AiModelSelectionMode.DEFAULT);
                        profile.setModel(null);
                    }
                });
        }
    }

    private boolean shouldReplaceCliArgumentsTemplateOnProviderChange(
        String previousProviderId,
        String previousProfileTemplate,
        String editorTemplate) {

        String currentTemplate = trimToNull(editorTemplate);
        if (currentTemplate == null) {
            return true;
        }
        String previousTemplate = trimToNull(previousProfileTemplate);
        if (previousTemplate != null && currentTemplate.equals(previousTemplate)) {
            return true;
        }
        return AiCliProviderRegistry.isKnownDefaultArgumentTemplate(previousProviderId, currentTemplate);
    }

    /**
     * Shows the context size for the selected embedded llama.cpp model, up to the context the model
     * was trained for and pre-set to the default chat context (less when the model was trained for
     * less). Done again only when the model changes, so typing elsewhere keeps an edited value.
     */
    private void refreshContextSizeControl() {
        String modelId = selectedConnectionMode() == AiConnectionMode.EMBEDDED_LLAMA_CPP
            ? trimToNull(modelEditorText())
            : null;
        if (Objects.equals(modelId, contextSizeModelId)) {
            return;
        }
        contextSizeModelId = null;
        if (modelId == null) {
            return;
        }
        try {
            de.kortty.ai.llama.LlamaModelRegistry
                .inDirectory(KorTTYApplication.getConfigDirectory().resolve("llm"))
                .find(modelId)
                .ifPresent(model -> {
                    int trained = trainedContextLength(model);
                    contextSizeControl.show(trained, de.kortty.ai.llama.LlamaModel.defaultContextSizeFor(trained));
                    contextSizeModelId = model.getId();
                });
        } catch (RuntimeException error) {
            logger.debug("Could not read local model {} for its context size: {}", modelId, error.getMessage());
        }
    }

    /**
     * The context the model was trained for, or {@value #UNKNOWN_TRAINED_CONTEXT} tokens when the
     * file does not say (and its configured size if that is larger).
     */
    private int trainedContextLength(de.kortty.ai.llama.LlamaModel model) {
        int fallback = Math.max(model.getContextSize(), UNKNOWN_TRAINED_CONTEXT);
        return trainedContextByModelFile.computeIfAbsent(model.getModelPath(), path -> {
            try {
                return de.kortty.ai.llama.GgufMetadataReader.contextLength(path).orElse(fallback);
            } catch (java.io.IOException error) {
                logger.debug("Could not read the context length of {}: {}", path, error.getMessage());
                return fallback;
            }
        });
    }

    /**
     * Writes the context sizes chosen in the editor to their models. A loaded model is stopped first
     * so its next request starts it with the new size; one that is answering a request keeps its size.
     */
    private void applyPendingContextSizes(boolean quiet) {
        if (pendingContextSizes.isEmpty()) {
            return;
        }
        Map<String, Integer> pending = new LinkedHashMap<>(pendingContextSizes);
        pendingContextSizes.clear();
        de.kortty.ai.llama.LlamaModelRegistry registry = de.kortty.ai.llama.LlamaModelRegistry
            .inDirectory(KorTTYApplication.getConfigDirectory().resolve("llm"));
        pending.forEach((modelId, contextSize) -> {
            try {
                de.kortty.ai.llama.LlamaModel model = registry.find(modelId).orElse(null);
                if (model == null || model.getContextSize() == contextSize) {
                    return;
                }
                if (!de.kortty.ai.llama.LlamaRuntimeManager.getDefault().stop(modelId)) {
                    String message = I18n.get("settings.ai.contextSize.busy", model.getDisplayName());
                    if (quiet) {
                        logger.warn(message);
                    } else {
                        showSimpleAlert(Alert.AlertType.WARNING, message);
                    }
                    return;
                }
                registry.register(new de.kortty.ai.llama.LlamaModel(
                    model.getId(), model.getDisplayName(), model.getModelPath(), model.getServerExecutable(),
                    model.getBackend(), model.getPurpose(), contextSize, model.getThreadCount(),
                    model.getGpuLayers(), model.getIdleTimeoutMinutes()));
            } catch (RuntimeException error) {
                String message = error.getMessage() != null ? error.getMessage() : error.getClass().getSimpleName();
                if (quiet) {
                    logger.warn("Could not change the context size of {}: {}", modelId, message);
                } else {
                    showSimpleAlert(Alert.AlertType.ERROR, message);
                }
            }
        });
    }

    private void updateConnectionModeUi() {
        refreshContextSizeControl();
        rebuildConnectionSection();
        rebuildModelSection();
        boolean cliMode = isCliModeSelected();
        boolean embeddedMode = isEmbeddedModeSelected();
        boolean managedLocalMode = cliMode || embeddedMode;
        apiUrlField.setDisable(managedLocalMode);
        apiKeyField.setDisable(managedLocalMode);
        clearApiKeyCheck.setDisable(managedLocalMode || (apiKeyField.getText() != null && !apiKeyField.getText().isBlank()));
        updateInternetAccessUi();
        updateTrustedLocalEndpointUi();
        updateModelRefreshButton();
        refreshReasoningButton.setDisable(selectedProfile == null || profileTestRunning.get());
        cliProviderCombo.setDisable(!cliMode);
        cliExecutableField.setDisable(!cliMode);
        cliArgumentsTemplateArea.setDisable(!cliMode);
        cliCustomModelField.setDisable(!cliMode);
        refreshCliStatusButton.setDisable(!cliMode);
        if (cliMode) {
            refreshCliStatus();
        } else {
            cliStatusLabel.setText("");
        }
    }

    /**
     * Enables the internet combo only for profiles whose backend can use a mode, and locks a native
     * Anthropic Messages profile to Disabled with a hint: {@code AnthropicAiService} sends no
     * tools, so any other value would be ignored without a word.
     */
    private void updateInternetAccessUi() {
        AiConnectionMode mode = connectionModeCombo.getValue();
        String apiUrl = apiUrlField.getText();
        // Never re-enable what the policy locked: this refresh runs on every connection-mode change.
        internetAccessModeCombo.setDisable(!supportsInternetAccess(mode, apiUrl)
            || de.kortty.policy.PolicyManager.effective().isManaged(de.kortty.policy.ManagedSetting.AI_INTERNET));
        boolean lockedToDisabled = internetAccessLockedToDisabled(mode, apiUrl);
        AiInternetAccessMode current = internetAccessModeCombo.getValue();
        // Not while a profile is being loaded: mid-load the combo still holds the previous profile's
        // mode and the URL may still be the previous one, so forcing here could overwrite another
        // profile's stored mode. loadSelectedProfile applies the lock once the form is complete.
        if (lockedToDisabled && !loadingProfile && current != null && current.isEnabled()) {
            revertingInternetMode = true;
            try {
                internetAccessModeCombo.setValue(AiInternetAccessMode.DISABLED);
            } finally {
                revertingInternetMode = false;
            }
        }
        internetUnsupportedHintLabel.setVisible(lockedToDisabled);
        internetUnsupportedHintLabel.setManaged(lockedToDisabled);
    }

    /**
     * The "trusted local endpoint" option only means something for an HTTP profile on a loopback
     * URL; otherwise it is greyed out and not stored (see {@link #snapshotSelectedProfileState}).
     */
    private void updateTrustedLocalEndpointUi() {
        trustedLocalEndpointCheck.setDisable(!AiOutboundRedaction.canTrustLocalEndpoint(
            connectionModeCombo.getValue(), trimToNull(apiUrlField.getText())));
    }

    /**
     * Whether a profile with this connection mode and API URL can use any internet mode at all.
     * Local CLI providers bring their own tools, and korTTY's native Anthropic Messages service
     * sends no tools; every other backend (OpenAI-compatible HTTP, LM Studio, the embedded
     * runtimes) handles at least one mode.
     */
    static boolean supportsInternetAccess(AiConnectionMode mode, String apiUrl) {
        if (mode == AiConnectionMode.LOCAL_CLI) {
            return false;
        }
        return !internetAccessLockedToDisabled(mode, apiUrl);
    }

    /**
     * True for an HTTP profile on a native Anthropic Messages endpoint: its internet mode is forced
     * to Disabled and the hint explains why. CLI profiles only get a disabled combo, as before.
     */
    static boolean internetAccessLockedToDisabled(AiConnectionMode mode, String apiUrl) {
        boolean httpProfile = mode == null || mode == AiConnectionMode.HTTP_API;
        return httpProfile && AiServiceFactory.isAnthropicMessagesEndpoint(apiUrl);
    }

    private void refreshCliStatus() {
        if (!isCliModeSelected()) {
            cliStatusLabel.setText("");
            return;
        }
        String customExecutable = trimToNull(cliExecutableField.getText());
        if (customExecutable != null) {
            boolean executableKnown = AiCliProviderRegistry.findExecutable(customExecutable).isPresent()
                || java.nio.file.Files.isExecutable(java.nio.file.Path.of(customExecutable));
            cliStatusLabel.setText(executableKnown
                ? I18n.get("settings.ai.cli.status.custom", customExecutable)
                : I18n.get("settings.ai.cli.status.customUnverified", customExecutable));
            return;
        }
        String providerId = selectedCliProviderId();
        AiCliProviderRegistry.findProviderExecutable(providerId)
            .ifPresentOrElse(
                path -> cliStatusLabel.setText(I18n.get("settings.ai.cli.status.installed", path)),
                () -> cliStatusLabel.setText(I18n.get("settings.ai.cli.status.notInstalled")));
    }

    private void snapshotSelectedProfileState() {
        if (selectedProfile == null) {
            return;
        }
        ensureProfileId(selectedProfile);
        selectedProfile.setName(trimToNull(profileNameField.getText()));
        selectedProfile.setConnectionMode(connectionModeCombo.getValue());
        selectedProfile.setApiUrl(trimToNull(apiUrlField.getText()));
        selectedProfile.setTrustedLocalEndpoint(trustedLocalEndpointCheck.isSelected()
            && AiOutboundRedaction.canTrustLocalEndpoint(selectedProfile.getConnectionMode(), selectedProfile.getApiUrl()));
        selectedProfile.setCliProviderId(selectedCliProviderId());
        selectedProfile.setCliExecutablePath(trimToNull(cliExecutableField.getText()));
        selectedProfile.setCliArgumentsTemplate(trimToNull(cliArgumentsTemplateArea.getText()));
        snapshotModelSelection(selectedProfile);
        // While the endpoint is still being asked, the picker only shows the model-name fallback;
        // normalizing against it here would persist Disabled over a level the answer still covers.
        if (pendingReasoningDiscoveryKey == null) {
            selectedProfile.setReasoningEffort(AiReasoningSupport.normalize(
                reasoningCombo.getValue(),
                AiReasoningSupport.availableEfforts(selectedProfile)));
        }
        if (visionCombo.getValue() != null) {
            selectedProfile.setVisionSupport(visionCombo.getValue());
        }
        selectedProfile.setPromptPreset(promptPresetCombo.getValue());
        selectedProfile.setInternetAccessMode(internetAccessModeCombo.getValue());
        selectedProfile.setMaxSelectionChars(maxSelectionCharsSpinner.getValue());
        selectedProfile.setRequestTimeoutMinutes(profileRequestTimeoutOverrideCheck.isSelected()
            ? profileRequestTimeoutSpinner.getValue()
            : null);
        selectedProfile.setMaxOutputTokens(profileMaxOutputTokensOverrideCheck.isSelected() ? profileMaxOutputTokensSpinner.getValue() : null);
        if (contextSizeModelId != null && selectedProfile.getConnectionMode() == AiConnectionMode.EMBEDDED_LLAMA_CPP) {
            pendingContextSizes.put(contextSizeModelId, contextSizeControl.value());
        }
        selectedProfile.setTokenizerType(tokenizerCombo.getValue());
        selectedProfile.setTokenLimitAmount(tokenLimitAmountSpinner.getValue() != null ? tokenLimitAmountSpinner.getValue().longValue() : 0L);
        selectedProfile.setTokenLimitUnit(tokenLimitUnitCombo.getValue());
        selectedProfile.setTokenWarningYellowPercent(tokenWarningYellowSpinner.getValue());
        selectedProfile.setTokenWarningRedPercent(tokenWarningRedSpinner.getValue());
        selectedProfile.setTokenResetPeriodDays(tokenResetDaysSpinner.getValue());
        selectedProfile.setTokenResetAnchorDate(tokenResetAnchorPicker.getValue() != null ? tokenResetAnchorPicker.getValue().toString() : null);
        selectedProfile.setPricePerMillionPromptTokens(AiCostCalculator.parsePrice(pricePromptField.getText()));
        selectedProfile.setPricePerMillionCompletionTokens(AiCostCalculator.parsePrice(priceCompletionField.getText()));
        String currency = priceCurrencyCombo.getEditor() != null && priceCurrencyCombo.isEditable()
            ? priceCurrencyCombo.getEditor().getText()
            : priceCurrencyCombo.getValue();
        selectedProfile.setPriceCurrency(currency != null && !currency.isBlank()
            ? currency.trim().toUpperCase(Locale.ROOT)
            : null);

        String profileId = selectedProfile.getId();
        String plainApiKey = apiKeyField.getText();
        if (plainApiKey != null && !plainApiKey.isBlank()) {
            plainApiKeysByProfileId.put(profileId, plainApiKey);
            clearedApiKeysByProfileId.remove(profileId);
        } else {
            plainApiKeysByProfileId.remove(profileId);
            if (clearApiKeyCheck.isSelected()) {
                clearedApiKeysByProfileId.add(profileId);
            } else {
                clearedApiKeysByProfileId.remove(profileId);
            }
        }
        refreshProfileSelector();
        updateTokenUsagePreview();
    }

    /**
     * Populates the editor form from a profile. Filling the connection-mode, URL, CLI and model
     * widgets fires their change listeners, which rebuild the reasoning options from the widget
     * state that is still mid-update. Those rebuilds must not write back into the profile, or the
     * persisted reasoning level is replaced by whatever the half-populated form implies (typically
     * Disabled) before this method gets to apply the stored one.
     */
    private void loadSelectedProfile(AiProfile profile) {
        modelListRequest = null;
        loadingProfile = true;
        try {
            applySelectedProfileToForm(profile);
        } finally {
            loadingProfile = false;
        }
        // A stored native Anthropic profile with an internet mode (from before the lock) shows
        // Disabled; the profile keeps that value when it is saved.
        updateInternetAccessUi();
        if (profile != null && LocalLmModelResolver.isLoopbackHttpUrl(profile.getApiUrl())
            && !isEmbeddedModeSelected() && !isCliModeSelected()) {
            refreshModels(false);
        }
    }

    private void applySelectedProfileToForm(AiProfile profile) {
        if (profile == null) {
            profileNameField.clear();
            connectionModeCombo.setValue(AiConnectionMode.HTTP_API);
            apiUrlField.clear();
            trustedLocalEndpointCheck.setSelected(false);
            cliProviderCombo.getSelectionModel().select(AiCliProviderRegistry.defaultProvider());
            cliExecutableField.clear();
            cliArgumentsTemplateArea.clear();
            cliCustomModelField.clear();
            cliStatusLabel.setText("");
            modelCombo.getItems().setAll(AI_MODEL_DEFAULT_LABEL, AI_MODEL_AUTO_LABEL);
            modelCombo.getSelectionModel().select(AI_MODEL_AUTO_LABEL);
            refreshReasoningOptions(AiReasoningEffort.DISABLED);
            visionCombo.setValue(de.kortty.model.AiVisionMode.AUTO);
            promptPresetCombo.setValue(AiPromptPreset.AUTO);
            internetAccessModeCombo.setValue(AiInternetAccessMode.DISABLED);
            apiKeyField.clear();
            clearApiKeyCheck.setDisable(false);
            clearApiKeyCheck.setSelected(false);
            updateApiKeyPromptText();
            maxSelectionCharsSpinner.getValueFactory().setValue(AiProfile.DEFAULT_MAX_SELECTION_CHARS);
            profileRequestTimeoutOverrideCheck.setSelected(false);
            profileRequestTimeoutSpinner.getValueFactory().setValue(0);
            profileMaxOutputTokensOverrideCheck.setSelected(false);
            profileMaxOutputTokensSpinner.getValueFactory().setValue(AiProfile.DEFAULT_MAX_OUTPUT_TOKENS);
            tokenizerCombo.setValue(AiTokenizerType.ESTIMATE);
            tokenLimitAmountSpinner.getValueFactory().setValue(0);
            tokenLimitUnitCombo.setValue(AiTokenLimitUnit.THOUSANDS);
            tokenWarningYellowSpinner.getValueFactory().setValue(75);
            tokenWarningRedSpinner.getValueFactory().setValue(90);
            tokenResetDaysSpinner.getValueFactory().setValue(30);
            tokenResetAnchorPicker.setValue(LocalDate.now());
            tokenUsageBar.update(0.0, 75, 90, AiTokenWarningLevel.NONE, true);
            tokenUsageLabel.setText("");
            pricePromptField.setText("");
            priceCompletionField.setText("");
            priceCurrencyCombo.setValue(AiCostCalculator.DEFAULT_CURRENCY);
            refreshDefaultProfileCheck();
            updateConnectionModeUi();
            return;
        }

        ensureCliDefaults(profile);
        profileNameField.setText(profile.getName() != null ? profile.getName() : "");
        connectionModeCombo.setValue(profile.getConnectionMode());
        apiUrlField.setText(profile.getApiUrl() != null ? profile.getApiUrl() : "");
        trustedLocalEndpointCheck.setSelected(profile.isTrustedLocalEndpoint());
        cliProviderCombo.getSelectionModel().select(
            AiCliProviderRegistry.find(profile.getCliProviderId()).orElse(AiCliProviderRegistry.defaultProvider()));
        cliExecutableField.setText(profile.getCliExecutablePath() != null ? profile.getCliExecutablePath() : "");
        cliArgumentsTemplateArea.setText(profile.getCliArgumentsTemplate() != null ? profile.getCliArgumentsTemplate() : "");
        loadModelSelection(profile);
        refreshReasoningOptions(profile.getReasoningEffort());
        visionCombo.setValue(profile.getVisionSupport());
        promptPresetCombo.setValue(profile.getPromptPreset());
        internetAccessModeCombo.setValue(profile.getInternetAccessMode());
        maxSelectionCharsSpinner.getValueFactory().setValue(
            profile.getMaxSelectionChars() != null && profile.getMaxSelectionChars() > 0
                ? profile.getMaxSelectionChars()
                : AiProfile.DEFAULT_MAX_SELECTION_CHARS);
        Integer profileTimeoutMinutes = profile.getRequestTimeoutMinutes();
        profileRequestTimeoutOverrideCheck.setSelected(profileTimeoutMinutes != null);
        profileRequestTimeoutSpinner.getValueFactory().setValue(
            profileTimeoutMinutes != null ? profileTimeoutMinutes : 0);
        Integer profileMaxOutputTokens = profile.getMaxOutputTokens();
        profileMaxOutputTokensOverrideCheck.setSelected(profileMaxOutputTokens != null);
        profileMaxOutputTokensSpinner.getValueFactory().setValue(
            profileMaxOutputTokens != null ? profileMaxOutputTokens : AiProfile.DEFAULT_MAX_OUTPUT_TOKENS);
        tokenizerCombo.setValue(profile.getTokenizerType() != null ? profile.getTokenizerType() : AiTokenizerType.ESTIMATE);
        tokenLimitAmountSpinner.getValueFactory().setValue(profile.getTokenLimitAmount() != null ? profile.getTokenLimitAmount().intValue() : 0);
        tokenLimitUnitCombo.setValue(profile.getTokenLimitUnit() != null ? profile.getTokenLimitUnit() : AiTokenLimitUnit.THOUSANDS);
        tokenWarningYellowSpinner.getValueFactory().setValue(profile.getTokenWarningYellowPercent() != null ? profile.getTokenWarningYellowPercent() : 75);
        tokenWarningRedSpinner.getValueFactory().setValue(profile.getTokenWarningRedPercent() != null ? profile.getTokenWarningRedPercent() : 90);
        tokenResetDaysSpinner.getValueFactory().setValue(profile.getTokenResetPeriodDays() != null ? profile.getTokenResetPeriodDays() : 30);
        tokenResetAnchorPicker.setValue(parseLocalDate(profile.getTokenResetAnchorDate(), LocalDate.now()));
        pricePromptField.setText(AiCostCalculator.formatPrice(profile.getPricePerMillionPromptTokens(), Locale.getDefault()));
        priceCompletionField.setText(
            AiCostCalculator.formatPrice(profile.getPricePerMillionCompletionTokens(), Locale.getDefault()));
        priceCurrencyCombo.setValue(AiCostCalculator.currency(profile));

        String plainApiKey = profile.getId() != null ? plainApiKeysByProfileId.get(profile.getId()) : null;
        apiKeyField.setText(plainApiKey != null ? plainApiKey : "");
        boolean cleared = profile.getId() != null && clearedApiKeysByProfileId.contains(profile.getId());
        clearApiKeyCheck.setSelected(cleared);
        clearApiKeyCheck.setDisable(plainApiKey != null && !plainApiKey.isBlank());
        updateApiKeyPromptText();
        refreshDefaultProfileCheck();
        updateConnectionModeUi();
        updateTokenUsagePreview();
    }

    /**
     * The stored key is never decrypted into the field, so without a hint an empty field
     * reads as "no key". Say so via the prompt text while the stored key is still in effect.
     */
    private void updateApiKeyPromptText() {
        String promptKey = apiKeyPromptKey(
            selectedProfile != null ? selectedProfile.getEncryptedApiKey() : null,
            clearApiKeyCheck.isSelected());
        apiKeyField.setPromptText(promptKey != null ? I18n.get(promptKey) : null);
    }

    static String apiKeyPromptKey(String encryptedApiKey, boolean clearRequested) {
        return storedSecretKept(encryptedApiKey, clearRequested) ? "ai.manager.profile.apiKey.stored" : null;
    }

    /** Whether a stored (encrypted) secret stays in effect when its field is left empty. */
    static boolean storedSecretKept(String encryptedValue, boolean clearRequested) {
        return encryptedValue != null && !encryptedValue.isBlank() && !clearRequested;
    }

    private boolean saveProfiles() {
        return saveProfiles(false);
    }

    /**
     * Persists all profiles. When {@code quiet} (close-time autosave), failures are logged silently
     * instead of shown as modal alerts, and the UI status/refresh is skipped — appropriate while the
     * dialog is closing.
     */
    private boolean saveProfiles(boolean quiet) {
        return saveProfiles(quiet, false);
    }

    private boolean saveProfiles(boolean quiet, boolean includeRoles) {
        GlobalSettings settings = app != null && app.getGlobalSettingsManager() != null
            ? app.getGlobalSettingsManager().getSettings()
            : null;
        if (settings == null) {
            return false;
        }

        snapshotSelectedProfileState();
        List<AiProfile> profilesToSave = new ArrayList<>();
        EncryptionService encryptionService = new EncryptionService();

        for (AiProfile profile : profiles) {
            if (profile == null) {
                continue;
            }
            ensureProfileId(profile);
            AiProfile copy = new AiProfile(profile);
            String name = trimToNull(copy.getName());
            if (name == null) {
                if (!quiet) {
                    showSimpleAlert(Alert.AlertType.WARNING, I18n.get("settings.ai.error.noProfileName"));
                }
                return false;
            }
            copy.setName(name);
            ensureCliDefaults(copy);
            copy.setApiUrl(trimToNull(copy.getApiUrl()));
            copy.setModel(trimToNull(copy.getModel()));
            copy.setCliExecutablePath(trimToNull(copy.getCliExecutablePath()));
            copy.setCliArgumentsTemplate(trimToNull(copy.getCliArgumentsTemplate()));
            copy.setReasoningEffort(AiReasoningSupport.normalizeForProfile(copy));

            String plainApiKey = plainApiKeysByProfileId.get(copy.getId());
            if (plainApiKey != null && !plainApiKey.isBlank()) {
                char[] masterPassword = app.getMasterPasswordManager() != null ? app.getMasterPasswordManager().getMasterPassword() : null;
                if (masterPassword == null && !quiet) {
                    // Offers Unlock Vault…; null means the user has seen the locked message already.
                    masterPassword = VaultUnlockSupport.masterPasswordOrOfferUnlock(
                        vaultPromptOwner(), app.getMasterPasswordManager(), I18n.get("settings.ai.error.vaultLocked"));
                }
                if (masterPassword == null) {
                    return false;
                }
                try {
                    copy.setEncryptedApiKey(encryptionService.encryptPassword(plainApiKey, masterPassword));
                } catch (Exception e) {
                    if (!quiet) {
                        showSimpleAlert(Alert.AlertType.ERROR, I18n.get("settings.ai.error.testFailed") + ": "
                            + (e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName()));
                    }
                    return false;
                }
            } else if (clearedApiKeysByProfileId.contains(copy.getId())) {
                copy.setEncryptedApiKey(null);
            }
            profilesToSave.add(copy);
        }

        String effectiveDefaultProfileId = normalizeDefaultProfileId(defaultProfileId, profilesToSave);
        settings.setAiProfiles(profilesToSave);
        settings.setDefaultAiProfileId(effectiveDefaultProfileId);
        settings.setAiRequestTimeoutMinutes(
            globalRequestTimeoutSpinner.getValue() != null ? globalRequestTimeoutSpinner.getValue() : 0);
        if (includeRoles) {
            localPreferencesPane.applyRoles(settings);
        }
        try {
            app.getGlobalSettingsManager().save();
            if (includeRoles) {
                localPreferencesPane.markRolesSaved();
            }
            applyPendingContextSizes(quiet);
            defaultProfileId = effectiveDefaultProfileId;
            if (!quiet) {
                // The saved profile may differ from the one tested; the old verdict no longer applies.
                hideProfileTestResult();
                statusLabel.setText(I18n.get("ai.manager.profile.saved"));
                refreshProfiles();
            }
            return true;
        } catch (Exception e) {
            if (!quiet) {
                statusLabel.setText(e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
            } else {
                logger.warn("Quiet AI profile autosave on close failed", e);
            }
            return false;
        }
    }

    private void testSelectedProfile() {
        snapshotSelectedProfileState();
        if (selectedProfile == null || profileTestRunning.get()) {
            return;
        }
        // Everything that stops the test before it starts is shown in the result bar as well.
        if (selectedProfile.getConnectionMode() != AiConnectionMode.LOCAL_CLI
            && !selectedProfile.getConnectionMode().isEmbedded()
            && trimToNull(selectedProfile.getApiUrl()) == null) {
            showProfileTestResult("ai-wizard-result-failed", I18n.get("settings.ai.error.noUrl"), false);
            return;
        }
        if (requiresModelForTest(selectedProfile) && !hasConfiguredTestModel(selectedProfile)) {
            showProfileTestResult("ai-wizard-result-failed", I18n.get("settings.ai.error.noModel"), false);
            return;
        }
        String internetProblem = internetConfigurationProblem(selectedProfile);
        if (internetProblem != null) {
            showProfileTestFailed(internetProblem);
            return;
        }
        AiService aiService = createAiService(selectedProfile);
        if (aiService == null) {
            showProfileTestFailed(null);
            return;
        }
        if (aiService instanceof FailingAiService failingService) {
            showProfileTestFailed(failingService.message());
            return;
        }

        AiProfile tested = selectedProfile;
        profileTestRunning.set(true);
        showProfileTestResult("ai-wizard-result-neutral", I18n.get("ai.manager.profile.test.running"), true);
        CompletableFuture
            .supplyAsync(aiService::testConnection)
            .whenComplete((success, error) -> Platform.runLater(() -> {
                profileTestRunning.set(false);
                if (selectedProfile != tested) {
                    return;
                }
                if (error != null) {
                    Throwable cause = error.getCause() != null ? error.getCause() : error;
                    showProfileTestFailed(cause.getMessage() != null ? cause.getMessage() : cause.toString());
                } else if (Boolean.TRUE.equals(success)) {
                    showProfileTestResult("ai-wizard-result-ok", I18n.get("ai.manager.profile.test.success"), false);
                } else {
                    showProfileTestFailed(null);
                }
            }));
    }

    /** Shows the test's state in the bar above the sections and mirrors it in the status line. */
    private void showProfileTestResult(String styleClass, String text, boolean running) {
        statusLabel.setText(text);
        if (profileTestResultBox == null) {
            return;
        }
        profileTestResultBox.getStyleClass().removeAll(PROFILE_TEST_RESULT_STYLES);
        profileTestResultBox.getStyleClass().add(styleClass);
        profileTestResultLabel.setText(text);
        workspace.report(styleClass, text);
        profileTestProgress.setVisible(running);
        profileTestProgress.setManaged(running);
        profileTestResultBox.setVisible(true);
        profileTestResultBox.setManaged(true);
    }

    /** A failed test: the generic message, with the cause appended when there is one. */
    private void showProfileTestFailed(String detail) {
        String trimmedDetail = trimToNull(detail);
        showProfileTestResult("ai-wizard-result-failed", trimmedDetail == null
            ? I18n.get("settings.ai.error.testFailed")
            : I18n.get("ai.manager.profile.test.failed", trimmedDetail), false);
    }

    private void hideProfileTestResult() {
        if (profileTestResultBox == null) {
            return;
        }
        profileTestResultBox.setVisible(false);
        profileTestResultBox.setManaged(false);
    }

    /**
     * Why the profile's internet access keeps a test (or a reasoning refresh) from running, or
     * {@code null} when it is disabled or complete. The caller decides how to show it.
     */
    private String internetConfigurationProblem(AiProfile profile) {
        if (profile == null || !profile.getInternetAccessMode().isEnabled()) {
            return null;
        }
        AiInternetAccessConfiguration config = buildInternetAccessConfiguration(profile);
        String missingSettingKey = missingInternetSettingLabelKey(config);
        if (missingSettingKey != null) {
            return missingInternetSettingMessage(
                "ai.manager.internet.missingGlobalSetting", config.mode(), missingSettingKey);
        }
        try {
            config.validate();
            return null;
        } catch (IllegalStateException ex) {
            return ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName();
        }
    }

    /**
     * The internet-tool secrets live in the global settings, not in the profile's
     * API-key field, so point the user at the exact settings row that is empty.
     */
    static String missingInternetSettingLabelKey(AiInternetAccessConfiguration config) {
        return switch (config.mode()) {
            case DISABLED -> null;
            case KORTTY_TAVILY_TOOL, LM_STUDIO_TAVILY_MCP ->
                config.tavilyApiKey() == null ? "settings.ai.internet.tavilyKey" : null;
            case BRIGHT_DATA_WEB_MCP ->
                config.brightDataApiToken() == null ? "settings.ai.internet.brightDataToken" : null;
            case BRAVE_SEARCH_MCP ->
                config.braveSearchMcpPluginId() == null ? "settings.ai.internet.bravePluginId" : null;
            case SEARXNG_MCP -> config.searxngMcpPluginId() == null
                ? "settings.ai.internet.searxngPluginId"
                : (config.searxngUrl() == null ? "settings.ai.internet.searxngUrl" : null);
            case LM_STUDIO_TOOLPACK ->
                config.lmStudioToolpackMcpPluginId() == null ? "settings.ai.internet.toolpackPluginId" : null;
        };
    }

    /**
     * An internet mode is only selectable once its global secret is stored in the settings;
     * otherwise every AI request of the profile would fail. Rolls the combo back and tells the
     * user where the value belongs. Returns true when the selection was rejected.
     */
    private boolean rejectInternetModeWithoutGlobalSetting(
        AiInternetAccessMode oldValue, AiInternetAccessMode newValue) {

        if (newValue == null || !newValue.isEnabled()) {
            return false;
        }
        String missingSettingKey = missingInternetSettingLabelKey(buildInternetAccessConfiguration(newValue));
        if (missingSettingKey == null) {
            return false;
        }
        AiInternetAccessMode fallback = oldValue != null
            && missingInternetSettingLabelKey(buildInternetAccessConfiguration(oldValue)) == null
                ? oldValue
                : AiInternetAccessMode.DISABLED;
        // Changing the value from inside its own change listener is not reliable in JavaFX.
        Platform.runLater(() -> {
            revertingInternetMode = true;
            try {
                internetAccessModeCombo.setValue(fallback);
            } finally {
                revertingInternetMode = false;
            }
            showSimpleAlert(Alert.AlertType.WARNING, missingInternetSettingMessage(
                "ai.manager.internet.missingGlobalSettingForSelection", newValue, missingSettingKey));
        });
        return true;
    }

    private static String missingInternetSettingMessage(
        String templateKey, AiInternetAccessMode mode, String missingSettingKey) {

        return I18n.get(
            templateKey,
            stripTrailingColon(I18n.get(missingSettingKey)),
            I18n.get("settings.ai.internet.mode." + mode.messageKeySuffix()),
            I18n.get("settings.title") + " → " + I18n.get("settings.tab.ai")
                + " → " + I18n.get("settings.ai.internet.configuration"));
    }

    private static String stripTrailingColon(String label) {
        return label.replaceFirst("\\s*:\\s*$", "");
    }

    private boolean requiresModelForTest(AiProfile profile) {
        if (profile == null) {
            return false;
        }
        if (profile.getModelSelectionMode() == AiModelSelectionMode.DEFAULT) {
            return false;
        }
        if (profile.getConnectionMode() == AiConnectionMode.LOCAL_CLI) {
            return AiCliArgumentTemplate.requiresModel(profile.getCliArgumentsTemplate());
        }
        if (profile.getConnectionMode().isEmbedded()) {
            return true;
        }
        return profile.getModelSelectionMode() == AiModelSelectionMode.MANUAL;
    }

    private boolean hasConfiguredTestModel(AiProfile profile) {
        return profile.getConnectionMode().isEmbedded()
            ? trimToNull(profile.getEmbeddedModelId()) != null
            : trimToNull(profile.getModel()) != null;
    }

    private AiService createAiService(AiProfile profile) {
        if (profile.getConnectionMode() != AiConnectionMode.LOCAL_CLI
            && !profile.getConnectionMode().isEmbedded()
            && trimToNull(profile.getApiUrl()) == null) {
            return null;
        }
        String apiKey = getPlainApiKey(profile);
        try {
            GlobalSettings settings = app != null && app.getGlobalSettingsManager() != null
                ? app.getGlobalSettingsManager().getSettings()
                : null;
            return AiServiceFactory.create(
                profile,
                apiKey,
                buildInternetAccessConfiguration(profile),
                AiSkillPromptSupport.fromSettings(settings));
        } catch (IllegalStateException e) {
            return new FailingAiService(e.getMessage());
        }
    }

    private String getPlainApiKey(AiProfile profile) {
        if (profile == null) {
            return null;
        }
        String policyKey = de.kortty.policy.PolicyAiProfileSupport.apiKeyOverride(profile);
        if (policyKey != null) {
            return policyKey;
        }
        if (profile.getId() != null) {
            String plain = plainApiKeysByProfileId.get(profile.getId());
            if (plain != null && !plain.isBlank()) {
                return plain;
            }
            if (clearedApiKeysByProfileId.contains(profile.getId())) {
                return null;
            }
        }
        String encrypted = profile.getEncryptedApiKey();
        if (encrypted == null || encrypted.isBlank()) {
            return null;
        }
        try {
            char[] masterPassword = app.getMasterPasswordManager() != null ? app.getMasterPasswordManager().getMasterPassword() : null;
            if (masterPassword == null) {
                return null;
            }
            EncryptionService encryptionService = new EncryptionService();
            return encryptionService.decryptPassword(encrypted, masterPassword);
        } catch (Exception e) {
            return null;
        }
    }

    private AiInternetAccessConfiguration buildInternetAccessConfiguration(AiProfile profile) {
        return profile == null
            ? AiInternetAccessConfiguration.disabled()
            : buildInternetAccessConfiguration(profile.getInternetAccessMode());
    }

    private AiInternetAccessConfiguration buildInternetAccessConfiguration(AiInternetAccessMode mode) {
        GlobalSettings settings = app != null && app.getGlobalSettingsManager() != null
            ? app.getGlobalSettingsManager().getSettings()
            : null;
        if (settings == null || mode == null || !mode.isEnabled()) {
            return AiInternetAccessConfiguration.disabled();
        }
        return new AiInternetAccessConfiguration(
            mode,
            decryptGlobalSecret(settings.getEncryptedAiTavilyApiKey()),
            decryptGlobalSecret(settings.getEncryptedAiBrightDataApiToken()),
            decryptGlobalSecret(settings.getEncryptedAiBraveSearchApiKey()),
            settings.getAiSearxngUrl(),
            settings.getAiTavilyMcpServerLabel(),
            settings.getAiBrightDataMcpServerLabel(),
            settings.getAiBraveSearchMcpPluginId(),
            settings.getAiSearxngMcpPluginId(),
            settings.getAiLmStudioToolpackMcpPluginId(),
            settings.isAiAgentAlwaysOfferWebTools());
    }

    private String decryptGlobalSecret(String encryptedValue) {
        if (encryptedValue == null || encryptedValue.isBlank()) {
            return null;
        }
        try {
            char[] master = app.getMasterPasswordManager() != null ? app.getMasterPasswordManager().getMasterPassword() : null;
            if (master == null) {
                return null;
            }
            EncryptionService encryptionService = new EncryptionService();
            String decrypted = encryptionService.decryptPassword(encryptedValue, master);
            return decrypted != null && !decrypted.isBlank() ? decrypted : null;
        } catch (Exception e) {
            return null;
        }
    }

    private void updateTokenUsagePreview() {
        if (selectedProfile == null) {
            return;
        }
        AiTokenUsageSnapshot snapshot = AiTokenUsageManager.refreshUsage(selectedProfile);
        double percentUsed = snapshot.unlimited() || snapshot.maxTokens() <= 0
            ? 0.0
            : (snapshot.usedTotalTokens() * 100.0) / snapshot.maxTokens();
        tokenUsageBar.update(
            percentUsed,
            selectedProfile.getTokenWarningYellowPercent() != null ? selectedProfile.getTokenWarningYellowPercent() : 75,
            selectedProfile.getTokenWarningRedPercent() != null ? selectedProfile.getTokenWarningRedPercent() : 90,
            snapshot.warningLevel(),
            snapshot.unlimited());
        tokenUsageLabel.setText(buildAiProfileUsageInline(selectedProfile) + buildAiProfileCostSuffix(selectedProfile));
        refreshProfileSelector();
    }

    private String buildAiProfileUsageInline(AiProfile profile) {
        AiTokenUsageSnapshot snapshot = AiTokenUsageManager.refreshUsage(profile);
        if (snapshot.unlimited()) {
            return I18n.get("settings.ai.token.preview.unlimited", formatCompact(snapshot.usedTotalTokens()));
        }
        double percentUsed = snapshot.maxTokens() <= 0 ? 0.0 : (snapshot.usedTotalTokens() * 100.0) / snapshot.maxTokens();
        return I18n.get(
            "settings.ai.token.preview",
            formatCompact(snapshot.usedTotalTokens()),
            formatCompact(snapshot.maxTokens()),
            formatPercent(percentUsed));
    }

    /** " · ≈ 3,42 € in this period", " · local · 0 €", or empty when no price is known. */
    private String buildAiProfileCostSuffix(AiProfile profile) {
        if (AiCostCalculator.isLocal(profile)) {
            return " · " + I18n.get("settings.ai.price.local");
        }
        if (!AiCostCalculator.hasPrice(profile)) {
            return "";
        }
        AiTokenUsageSnapshot snapshot = AiTokenUsageManager.refreshUsage(profile);
        double cost = AiCostCalculator.cost(profile, snapshot.usedPromptTokens(), snapshot.usedCompletionTokens());
        return " · " + I18n.get("settings.ai.price.periodCost",
            AiCostCalculator.format(cost, AiCostCalculator.currency(profile), Locale.getDefault()));
    }

    private String profileListDisplayName(AiProfile profile) {
        String name = displayName(profile);
        if (!isDefaultProfile(profile)) {
            return name;
        }
        return name + " (" + defaultProfileLabel() + ")";
    }

    private boolean isDefaultProfile(AiProfile profile) {
        return profile != null
            && profile.getId() != null
            && !profile.getId().isBlank()
            && profile.getId().equals(defaultProfileId);
    }

    private String defaultProfileLabel() {
        String label = I18n.get("settings.ai.defaultProfile").trim();
        return label.endsWith(":") ? label.substring(0, label.length() - 1).trim() : label;
    }

    private String displayName(AiProfile profile) {
        if (profile == null || profile.getName() == null || profile.getName().isBlank()) {
            return I18n.get("settings.ai.profile.unnamed");
        }
        return profile.getName().trim();
    }

    private String ensureProfileId(AiProfile profile) {
        if (profile == null) {
            return null;
        }
        if (profile.getId() == null || profile.getId().isBlank()) {
            profile.setId(UUID.randomUUID().toString());
        }
        return profile.getId();
    }

    private String normalizeDefaultProfileId(String preferredProfileId, List<AiProfile> availableProfiles) {
        if (preferredProfileId != null && !preferredProfileId.isBlank()) {
            for (AiProfile profile : availableProfiles) {
                if (profile != null && preferredProfileId.equals(profile.getId())) {
                    return preferredProfileId;
                }
            }
        }
        for (AiProfile profile : availableProfiles) {
            String profileId = ensureProfileId(profile);
            if (profileId != null) {
                return profileId;
            }
        }
        return null;
    }

    private String formatCompact(long value) {
        if (value >= 1_000_000L) {
            return String.format(Locale.ROOT, "%.1fM", value / 1_000_000.0);
        }
        if (value >= 1_000L) {
            return String.format(Locale.ROOT, "%.1fk", value / 1_000.0);
        }
        return Long.toString(value);
    }

    private String formatPercent(double value) {
        return String.format(Locale.ROOT, "%.1f%%", value);
    }

    private LocalDate parseLocalDate(String value, LocalDate fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return LocalDate.parse(value);
        } catch (Exception e) {
            return fallback;
        }
    }

    private javafx.stage.Window vaultPromptOwner() {
        return getDialogPane().getScene() != null && getDialogPane().getScene().getWindow() != null
            ? getDialogPane().getScene().getWindow()
            : ownerWindow.getStage();
    }

    private void showSimpleAlert(Alert.AlertType type, String message) {
        Alert alert = new Alert(type, message);
        DialogThemeHelper.applyTheme(alert);
        alert.initOwner(ownerWindow.getStage());
        alert.setHeaderText(null);
        alert.showAndWait();
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String formatUpdatedAt(long epochMillis) {
        if (epochMillis <= 0L) {
            return "";
        }
        return Instant.ofEpochMilli(epochMillis)
            .atZone(ZoneId.systemDefault())
            .format(UPDATED_AT_FORMAT);
    }

    private String modelName(AiProfile profile) {
        if (profile == null) {
            return "—";
        }
        String model = profile.getConnectionMode().isEmbedded() ? profile.getEmbeddedModelId() : profile.getModel();
        return trimToNull(model) == null ? AI_MODEL_DEFAULT_LABEL : model;
    }

    /** Navigation and summaries over the same editor state used by the detailed settings. */
    private final class Workspace {
        private final Tab overview = page("overview");
        private final Tab roles = page("roles");
        private final Tab compare = page("compare");
        private final Tab route = page("route");
        private final Tab diagnostics = page("diagnostics");
        private final Tab profile;
        private final List<String> roleKeys = List.of("text", "coding", "agent", "journal");
        private boolean differences;
        private int workload;
        private Choice connectionOverride;
        private final Label verdict = new Label();
        private final Map<SettingsSearchBar.Target, AiProfile> timeoutTargets = new HashMap<>();

        Workspace(Tab profile) {
            this.profile = profile;
        }

        private String title(String key) {
            return I18n.get("ai.manager.workspace." + key);
        }

        private Tab page(String key) {
            return new Tab(title(key));
        }

        private static Label heading(String text) {
            Label label = new Label(text);
            label.setStyle("-fx-font-size: 1.28em; -fx-font-weight: bold;");
            return label;
        }

        private static Button button(String text, String icon, Runnable action) {
            Button button = new Button(text);
            button.setGraphic(ToolbarIcons.create(icon, button.textFillProperty(), 16));
            button.setOnAction(event -> action.run());
            return button;
        }

        private static HBox row(Node... nodes) {
            HBox line = new HBox(12, nodes);
            line.setAlignment(Pos.CENTER_LEFT);
            return line;
        }

        private static Region space() {
            Region gap = new Region();
            HBox.setHgrow(gap, Priority.ALWAYS);
            return gap;
        }

        private void open(Tab tab) {
            tabPane.getSelectionModel().select(tab);
        }

        private Button addProfileButton() {
            Button add = new Button();
            applyButtonIcon(add, ICON_ADD);
            add.setMinSize(32, 30);
            add.setTooltip(new Tooltip(I18n.get("settings.ai.profile.add")));
            add.setAccessibleText(add.getTooltip().getText());
            add.setDisable(!de.kortty.policy.PolicyManager.effective().aiProfileCreateAllowed());
            add.setOnAction(event -> {
                open(profile);
                addProfile();
            });
            return add;
        }

        private MenuButton contextMenu(List<Tab> tabs) {
            MenuButton menu = new MenuButton(title("context"));
            menu.setId("ai-manager-context");
            menu.setMinWidth(Region.USE_PREF_SIZE);
            String[] icons = {"server", "terminal", "ai", "group", "gear", "powershell"};
            for (int i = 0; i < tabs.size(); i++) {
                Tab tab = tabs.get(i);
                tab.getStyleClass().add("ai-side-tab");
                MenuItem link = new MenuItem(tab.getText(), ToolbarIcons.create(icons[i], menu.textFillProperty(), 16));
                link.setOnAction(event -> open(tab));
                if (i == 3) {
                    menu.getItems().add(new javafx.scene.control.SeparatorMenuItem());
                }
                menu.getItems().add(link);
            }
            return menu;
        }

        void start() {
            defaultProfileCheck.selectedProperty().addListener((obs, old, selected) -> updateInspector());
            apiUrlField.focusedProperty().addListener((obs, old, focused) -> updateInspector());
            trustedLocalEndpointCheck.selectedProperty().addListener((obs, old, selected) -> updateInspector());
            connectionModeCombo.valueProperty().addListener((obs, old, mode) -> updateInspector());
            tabPane.getSelectionModel().selectedItemProperty().addListener((obs, old, next) -> {
                if (old != null && List.of(overview, roles, compare, route, diagnostics).contains(old)) {
                    old.setContent(null);
                }
                if (old == diagnostics) {
                    connectionSlot.getChildren().setAll(connectionGrid);
                }
                if (old == profile || old == diagnostics) {
                    snapshotSelectedProfileState();
                    refreshProfileSelector();
                    localPreferencesPane.refresh(profiles);
                }
                render();
            });
            profileSelector.getSelectionModel().selectedItemProperty().addListener((obs, old, next) -> {
                verdict.setText("");
                render();
            });
            render();
        }

        private void render() {
            Tab tab = tabPane.getSelectionModel().getSelectedItem();
            if (tab == profile) {
                updateInspector();
                return;
            }
            if (tab == null || !List.of(overview, roles, compare, route, diagnostics).contains(tab)) {
                return;
            }
            VBox panel = new VBox(16);
            panel.setMinWidth(Region.USE_PREF_SIZE);
            panel.setPadding(new Insets(18));
            HBox header = row(heading(tab.getText()), space());
            panel.getChildren().add(header);
            if (profiles.isEmpty()) {
                Label hint = new Label(I18n.get("ai.manager.header"));
                hint.setWrapText(true);
                panel.getChildren().add(hint);
            } else if (tab == overview || tab == roles) {
                assignments(panel, header, tab == roles);
            } else if (tab == compare) {
                comparison(panel, header);
            } else if (tab == route) {
                requestRoute(panel);
            } else {
                diagnose(panel);
            }
            if (profiles.isEmpty()) {
                panel.getChildren().add(button(I18n.get("ai.wizard.button"), "star", () -> {
                    open(profile);
                    openProfileWizard();
                }));
                panel.getChildren().getLast().setDisable(!de.kortty.policy.PolicyManager.effective().aiProfileCreateAllowed());
            }
            tab.setContent(AiManagerSections.fillingScroller(panel));
        }

        private record Choice(String id, String label) {
            @Override public String toString() { return label; }
        }

        private ComboBox<Choice> choices(String current, String fallback) {
            ComboBox<Choice> box = new ComboBox<>();
            if (fallback != null) {
                box.getItems().add(new Choice(null, fallback));
            }
            for (AiProfile item : profiles) {
                box.getItems().add(new Choice(item.getId(), displayName(item)));
            }
            box.getSelectionModel().selectFirst();
            box.getItems().stream().filter(c -> Objects.equals(current, c.id())).findFirst().ifPresent(box::setValue);
            box.setPrefWidth(200);
            return box;
        }

        private AiProfile effective(int role, String override) {
            String id = localPreferencesPane.roleId(role);
            if (role == 2) {
                return de.kortty.core.AiProfileSelectionSupport.terminalAgentProfile(profiles, null, override,
                    id, localPreferencesPane.roleId(1), defaultProfileId);
            }
            if (role == 3) {
                return de.kortty.core.AiProfileSelectionSupport.defaultProfile(profiles,
                    findProfileById(id) == null ? defaultProfileId : id);
            }
            return de.kortty.core.AiProfileSelectionSupport.actionProfile(profiles, null, false, null, override,
                role == 1 ? de.kortty.model.AiWorkload.CODING : de.kortty.model.AiWorkload.TEXT,
                localPreferencesPane.roleId(0), localPreferencesPane.roleId(1), defaultProfileId);
        }

        private void makeDefault(String id) {
            if (findProfileById(id) != null) {
                defaultProfileId = id;
                refreshDefaultProfileCheck();
                refreshProfileSelector();
                persistDefaultProfileSelection();
                render();
            }
        }

        private void assignments(VBox panel, HBox header, boolean detailed) {
            ComboBox<Choice> defaults = choices(defaultProfileId, null);
            defaults.setOnAction(event -> makeDefault(defaults.getValue().id()));
            header.getChildren().addAll(new Label(defaultProfileLabel()), defaults);
            if (!verdict.getText().isEmpty()) {
                Label notice = new Label(displayName(selectedProfile) + " · " + verdict.getText());
                notice.setWrapText(true);
                panel.getChildren().add(row(notice, space(), button(diagnostics.getText(), "sessionProcesses", () -> open(diagnostics))));
            }
            VBox matrix = new VBox(14, heading(I18n.get("ai.local.preferences.section.roles")));
            HBox.setHgrow(matrix, Priority.ALWAYS);
            String[] icons = {"font", "cmd", "terminal", "journal"};
            List<Label> summaries = new ArrayList<>();
            Runnable update = () -> {
                for (int i = 0; i < summaries.size(); i++) {
                    AiProfile target = effective(i, null);
                    summaries.get(i).setText(target == null ? "—" : (detailed ? displayName(target) + "  ·  "
                        + connection(target) + "\n" : "") + modelName(target));
                }
            };
            for (int i = 0; i < roleKeys.size(); i++) {
                int index = i;
                Label name = new Label(title(roleKeys.get(i)));
                name.setStyle("-fx-font-weight: bold;");
                Label summary = new Label();
                summary.setStyle(MutedTextStyle.HINT);
                summaries.add(summary);
                ComboBox<Choice> choice = choices(localPreferencesPane.roleId(i),
                    i == 2 ? title("inherit") : defaultProfileLabel());
                choice.setAccessibleText(name.getText());
                choice.setOnAction(event -> {
                    localPreferencesPane.assignRole(index, choice.getValue().id());
                    update.run();
                });
                HBox line = row(ToolbarIcons.create(icons[i], name.textFillProperty(), 24),
                    new VBox(4, name, summary), space(), choice);
                if (detailed) {
                    line.getChildren().add(button(route.getText(), "connectionManager", () -> {
                        workload = index;
                        connectionOverride = null;
                        open(route);
                    }));
                }
                matrix.getChildren().addAll(new Separator(), line);
            }
            update.run();
            Button save = button(I18n.get("settings.save"), "check", () -> {
                if (saveProfiles(false, true)) {
                    statusLabel.setText(I18n.get("ai.local.preferences.save.success"));
                    render();
                }
            });
            matrix.getChildren().add(row(button(route.getText(), "connectionManager", () -> open(route)), space(), save));
            matrix.setMinWidth(360);
            HBox columns = row(matrix);
            columns.setAlignment(Pos.TOP_LEFT);
            columns.setSpacing(22);
            if (!detailed && selectedProfile != null) {
                columns.getChildren().addAll(new Separator(javafx.geometry.Orientation.VERTICAL), budget());
            }
            panel.getChildren().add(columns);
        }

        private VBox budget() {
            AiTokenUsageSnapshot usage = AiTokenUsageManager.refreshUsage(selectedProfile);
            double fraction = usage.maxTokens() > 0 ? (double) usage.usedTotalTokens() / usage.maxTokens() : 0;
            javafx.scene.shape.Circle track = new javafx.scene.shape.Circle(64);
            track.setFill(null);
            Label percent = heading(usage.unlimited() ? "∞" : Math.round(fraction * 100) + " %");
            track.strokeProperty().bind(percent.textFillProperty());
            track.setOpacity(0.18);
            track.setStrokeWidth(12);
            javafx.scene.shape.Arc arc = new javafx.scene.shape.Arc(0, 0, 64, 64, 90, -360 * Math.min(fraction, 1));
            arc.setFill(null);
            arc.setStrokeWidth(12);
            arc.getStyleClass().add("ai-budget-arc");
            arc.setStrokeLineCap(javafx.scene.shape.StrokeLineCap.ROUND);
            StackPane ring = new StackPane(track, arc, percent);
            arc.setManaged(false);
            arc.centerXProperty().bind(ring.widthProperty().divide(2));
            arc.centerYProperty().bind(ring.heightProperty().divide(2));
            Label usageText = new Label(buildAiProfileUsageInline(selectedProfile));
            usageText.setWrapText(true);
            VBox box = new VBox(18, heading(title("budget")), new Label(displayName(selectedProfile)), ring,
                usageText, button(title("adjust"), "gear", () -> edit(selectedProfile, 3)));
            box.setPrefWidth(248);
            box.setMinWidth(190);
            box.setAlignment(Pos.TOP_CENTER);
            return box;
        }

        private String connection(AiProfile item) {
            String mode = createConnectionModeConverter().toString(item.getConnectionMode());
            if (item.getConnectionMode() == AiConnectionMode.HTTP_API && item.getApiUrl() != null) {
                try {
                    String host = java.net.URI.create(item.getApiUrl()).getHost();
                    if (host != null) {
                        return mode + " · " + host;
                    }
                } catch (IllegalArgumentException ignored) {
                    // A draft URL can still be incomplete. Never display credentials or query strings.
                }
            }
            return mode;
        }

        private void edit(AiProfile item, int section) {
            profileSelector.getSelectionModel().select(item);
            open(profile);
            profileSections.getSelectionModel().select(section);
        }

        private Map<String, String> details(AiProfile item) {
            Map<String, String> fields = new LinkedHashMap<>();
            fields.put(I18n.get("settings.ai.model"), modelName(item));
            fields.put(I18n.get("settings.ai.connectionMode"), connection(item));
            fields.put(I18n.get("settings.ai.internet.mode"), createInternetModeConverter().toString(item.getInternetAccessMode()));
            fields.put(I18n.get("settings.ai.vision"), visionCombo.getConverter().toString(item.getVisionSupport()));
            fields.put(I18n.get("settings.ai.timeout.profile"), item.getRequestTimeoutMinutes() == null
                ? globalRequestTimeoutSpinner.getValue() + " min · " + I18n.get("ai.manager.tab.general")
                : item.getRequestTimeoutMinutes() + " min");
            fields.put(I18n.get("ai.rag.tab"), Integer.toString(item.getRagStoreIds().size()));
            fields.put(title("budget"), buildAiProfileUsageInline(item));
            List<String> assigned = new ArrayList<>();
            for (int i = 0; i < roleKeys.size(); i++) {
                if (effective(i, null) == item) {
                    assigned.add(title(roleKeys.get(i)));
                }
            }
            fields.put(roles.getText(), assigned.isEmpty() ? "—" : String.join(", ", assigned));
            return fields;
        }

        private void comparison(VBox panel, HBox header) {
            CheckBox filter = new CheckBox(title("differences"));
            filter.setSelected(differences);
            filter.setOnAction(event -> {
                differences = filter.isSelected();
                render();
            });
            header.getChildren().add(filter);
            GridPane grid = new GridPane();
            grid.setHgap(20);
            grid.setVgap(18);
            List<Map<String, String>> columns = profiles.stream().map(this::details).toList();
            int col = 1;
            for (AiProfile item : profiles) {
                Button select = button(displayName(item), isDefaultProfile(item) ? "star" : "gear", () -> edit(item, 0));
                Button star = button(defaultProfileLabel(), "star", () -> makeDefault(item.getId()));
                star.setDisable(isDefaultProfile(item));
                grid.add(new VBox(8, select, star), col++, 0);
            }
            int index = 1;
            if (!columns.isEmpty()) {
                for (String key : columns.getFirst().keySet()) {
                    if (differences && columns.stream().map(c -> c.get(key)).distinct().count() == 1) {
                        continue;
                    }
                    grid.add(new Label(key), 0, index);
                    col = 1;
                    for (var column : columns) {
                        Label value = new Label(column.get(key));
                        value.setWrapText(true);
                        value.setMinWidth(165);
                        value.setMaxWidth(240);
                        grid.add(value, col++, index);
                    }
                    index++;
                }
            }
            grid.setMinWidth(Region.USE_PREF_SIZE);
            panel.getChildren().add(grid);
        }

        private void requestRoute(VBox panel) {
            ComboBox<String> tasks = new ComboBox<>();
            tasks.getItems().addAll(roleKeys.stream().map(this::title).toList());
            tasks.getSelectionModel().select(workload);
            tasks.setOnAction(event -> {
                workload = tasks.getSelectionModel().getSelectedIndex();
                render();
            });
            ComboBox<Choice> connections = new ComboBox<>();
            connections.getItems().add(new Choice(null, "—"));
            if (app != null && app.getConfigManager() != null) {
                for (var server : app.getConfigManager().getConnections()) {
                    if (findProfileById(server.getAiProfileId()) != null) {
                        connections.getItems().add(new Choice(server.getAiProfileId(), server.getName()));
                    }
                }
            }
            connections.getSelectionModel().selectFirst();
            connections.getItems().stream().filter(c -> Objects.equals(connectionOverride, c)).findFirst()
                .ifPresent(connections::setValue);
            connections.setPrefWidth(200);
            connections.setDisable(workload == 3 || connections.getItems().size() == 1);
            if (workload == 3) {
                connections.getSelectionModel().selectFirst();
            }
            connections.setOnAction(event -> {
                connectionOverride = connections.getValue();
                render();
            });
            panel.getChildren().addAll(row(tasks, new Label(title("override")), connections), new Separator());
            AiProfile target = effective(workload, connections.isDisabled() ? null : connections.getValue().id());
            if (target != null) {
                panel.getChildren().addAll(row(heading("01"), button(tasks.getValue(), "connectionManager", () -> open(roles))),
                    row(heading("02"), button(displayName(target), "gear", () -> edit(target, 0)),
                        new Label(I18n.get("ai.rag.tab") + " · " + target.getRagStoreIds().size())),
                    row(heading("03"), heading(modelName(target)), new Label(connection(target))),
                    new Label(I18n.get("settings.ai.internet.mode") + " "
                        + createInternetModeConverter().toString(target.getInternetAccessMode())));
            }
            if (target != null) {
                panel.getChildren().add(new Label(title(AiOutboundRedaction.appliesTo(target) ? "masked" : "unmasked")));
                if (!target.getRagStoreIds().isEmpty()) {
                    try {
                        var configuration = new de.kortty.rag.RagConfigurationManager();
                        for (String id : target.getRagStoreIds()) {
                            configuration.findStore(id).ifPresent(store ->
                                panel.getChildren().add(new Label("•  " + store.displayName())));
                        }
                    } catch (java.io.IOException unavailable) {
                        panel.getChildren().add(new Label(I18n.get("ai.rag.unavailable")));
                    }
                }
                panel.getChildren().add(button(I18n.get("ai.rag.tab"), "server", () -> open(knowledgeTab)));
            }
            panel.getChildren().add(new Label(title("preview")));
        }

        private void updateInspector() {
            if (!profile.isSelected() || selectedProfile == null) {
                return;
            }
            profileInspector.getChildren().setAll(heading(roles.getText()));
            for (int i = 0; i < roleKeys.size(); i++) {
                if (effective(i, null) == selectedProfile) {
                    profileInspector.getChildren().add(new Label(title(roleKeys.get(i))));
                }
            }
            boolean masked = !selectedConnectionMode().isEmbedded()
                && !(trustedLocalEndpointCheck.isSelected()
                    && AiOutboundRedaction.canTrustLocalEndpoint(selectedConnectionMode(), apiUrlField.getText()));
            Label privacy = new Label(title(masked ? "masked" : "unmasked"));
            privacy.setWrapText(true);
            privacy.setGraphic(ToolbarIcons.create(masked ? "privacy" : "warning", privacy.textFillProperty(), 18));
            profileInspector.getChildren().addAll(button(roles.getText(), "connectionManager", () -> open(roles)),
                new Separator(), heading(I18n.get("settings.tab.privacy")), privacy);
        }

        private void diagnose(VBox panel) {
            if (selectedProfile == null) {
                return;
            }
            Button test = button(I18n.get("settings.ai.testConnection"), "check", AiManagerDialog.this::testSelectedProfile);
            panel.getChildren().addAll(row(heading(displayName(selectedProfile)), space(),
                button(profile.getText(), "gear", () -> edit(selectedProfile, 0)), test), new Separator());
            // Reuse the connection form so a test includes the current unsaved URL, key and CLI options.
            VBox form = new VBox(12, heading(I18n.get("ai.manager.profile.section.connection")), connectionGrid);
            form.setMinWidth(420);
            HBox.setHgrow(form, Priority.ALWAYS);
            boolean locked = selectedProfile.isPolicyManaged()
                || !de.kortty.policy.PolicyManager.effective().aiProfileEditAllowed();
            form.setDisable(locked);
            test.disableProperty().bind(profileTestRunning.or(form.disableProperty()));
            Button save = button(I18n.get("settings.save"), "check", AiManagerDialog.this::saveProfiles);
            save.setDisable(locked);
            form.getChildren().add(save);
            VBox result = new VBox(12, heading(title("diagnostics")), new Label(modelName(selectedProfile)), verdict);
            result.setPrefWidth(300);
            result.setMinWidth(210);
            HBox columns = row(form, new Separator(javafx.geometry.Orientation.VERTICAL), result);
            columns.setAlignment(Pos.TOP_LEFT);
            panel.getChildren().add(columns);
        }

        void report(String style, String message) {
            verdict.setWrapText(true);
            verdict.setText(message);
            verdict.getStyleClass().removeAll(PROFILE_TEST_RESULT_STYLES);
            verdict.getStyleClass().add(style);
            if (overview.isSelected() || roles.isSelected()) {
                render();
            }
        }

        private HBox quickSettings() {
            HBox bar = row();
            bar.setId("ai-timeout-quick-edit");
            bar.setVisible(false);
            bar.managedProperty().bind(bar.visibleProperty());
            var results = aiManagerSearch.results();
            results.getSelectionModel().selectedItemProperty().addListener((obs, previous, hit) -> {
                bar.setVisible(false);
                if (hit == null || !timeoutTargets.containsKey(hit.candidate().target())) {
                    return;
                }
                AiProfile item = timeoutTargets.get(hit.candidate().target());
                boolean global = item == null;
                Integer value = global ? globalRequestTimeoutSpinner.getValue() : item.getRequestTimeoutMinutes();
                if (item != null && item == selectedProfile) {
                    value = profileRequestTimeoutOverrideCheck.isSelected() ? profileRequestTimeoutSpinner.getValue() : null;
                }
                CheckBox own = new CheckBox(I18n.get("settings.ai.timeout.profile.override"));
                own.setSelected(value != null);
                Spinner<Integer> minutes = new Spinner<>(0, AiRequestTimeoutSupport.MAX_TIMEOUT_MINUTES,
                    value == null ? globalRequestTimeoutSpinner.getValue() : value);
                minutes.setEditable(true);
                minutes.setPrefWidth(110);
                minutes.disableProperty().bind(own.selectedProperty().not());
                Button apply = button(I18n.get("settings.save"), "check", () -> {
                    try {
                        minutes.commitValue();
                    } catch (NumberFormatException invalid) {
                        minutes.cancelEdit();
                        return;
                    }
                    if (global) {
                        globalRequestTimeoutSpinner.getValueFactory().setValue(minutes.getValue());
                    } else if (profiles.contains(item)) {
                        profileSelector.getSelectionModel().select(item);
                        profileRequestTimeoutOverrideCheck.setSelected(own.isSelected());
                        profileRequestTimeoutSpinner.getValueFactory().setValue(minutes.getValue());
                    } else {
                        return;
                    }
                    if (saveProfiles()) {
                        aiManagerSearch.field().clear();
                        render();
                    }
                });
                apply.setDisable(!de.kortty.policy.PolicyManager.effective().aiProfileEditAllowed()
                    || (!global && item.isPolicyManaged()));
                bar.getChildren().setAll(new Label(global ? I18n.get("settings.ai.timeout.global") : displayName(item)));
                if (!global) {
                    bar.getChildren().add(own);
                }
                bar.getChildren().addAll(minutes, new Label(I18n.get("settings.ai.timeout.hint")), apply);
                bar.setVisible(true);
            });
            results.visibleProperty().addListener((obs, was, visible) -> {
                if (!visible) {
                    Node focus = bar.getScene() == null ? null : bar.getScene().getFocusOwner();
                    while (focus != null && focus != bar) {
                        focus = focus.getParent();
                    }
                    bar.setVisible(focus == bar || bar.isHover());
                }
            });
            aiManagerSearch.field().textProperty().addListener((obs, old, text) -> {
                if (text.isBlank()) {
                    bar.setVisible(false);
                }
            });
            return bar;
        }

        private List<SettingsSearchMatcher.Candidate<SettingsSearchBar.Target>> shortcuts() {
            List<SettingsSearchMatcher.Candidate<SettingsSearchBar.Target>> hits = new ArrayList<>();
            timeoutTargets.clear();
            Tab limits = profileSections.getTabs().get(2);
            SettingsSearchBar.Target global = new SettingsSearchBar.Target(profile, globalRequestTimeoutSpinner, List.of(limits));
            timeoutTargets.put(global, null);
            hits.add(new SettingsSearchMatcher.Candidate<>(I18n.get("settings.ai.timeout.global"),
                I18n.get("settings.ai.timeout.hint"), I18n.get("ai.manager.tab.general"), false, global));
            for (AiProfile item : profiles) {
                String name = displayName(item);
                Runnable select = () -> profileSelector.getSelectionModel().select(item);
                hits.add(new SettingsSearchMatcher.Candidate<>(name, modelName(item), profile.getText(), false,
                    new SettingsSearchBar.Target(profile, profileNameField, List.of(select))));
                SettingsSearchBar.Target timeout = new SettingsSearchBar.Target(profile, profileRequestTimeoutOverrideCheck,
                    List.of(select, limits));
                timeoutTargets.put(timeout, item);
                hits.add(new SettingsSearchMatcher.Candidate<>(I18n.get("settings.ai.timeout.profile") + " " + name,
                    I18n.get("settings.ai.timeout.global"), name, false, timeout));
                hits.add(new SettingsSearchMatcher.Candidate<>(title("budget") + " · " + name, "", name, false,
                    new SettingsSearchBar.Target(profile, null, List.of(select, profileSections.getTabs().get(3)))));
            }
            return hits;
        }
    }
}
