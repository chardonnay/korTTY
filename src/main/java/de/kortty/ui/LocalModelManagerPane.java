package de.kortty.ui;

import de.kortty.KorTTYApplication;
import de.kortty.ai.huggingface.HuggingFaceClient;
import de.kortty.ai.huggingface.HuggingFaceDownloadPlan;
import de.kortty.ai.huggingface.HuggingFaceDownloadProgress;
import de.kortty.ai.huggingface.HuggingFaceDownloadResult;
import de.kortty.ai.huggingface.HuggingFaceDownloadTask;
import de.kortty.ai.huggingface.HuggingFaceHardwareEstimate;
import de.kortty.ai.huggingface.HuggingFaceHardwareEstimator;
import de.kortty.ai.huggingface.HuggingFaceModel;
import de.kortty.ai.huggingface.HuggingFaceModelCatalog;
import de.kortty.ai.huggingface.HuggingFaceModelDownloader;
import de.kortty.ai.huggingface.HuggingFaceModelFile;
import de.kortty.ai.huggingface.HuggingFaceModelFormat;
import de.kortty.ai.huggingface.HuggingFaceTokenProvider;
import de.kortty.ai.llama.EmbeddedLlamaAiService;
import de.kortty.ai.llama.EmbeddedLlamaEmbeddingService;
import de.kortty.ai.llama.GgufMetadataReader;
import de.kortty.ai.llama.LlamaBackend;
import de.kortty.ai.llama.LlamaModel;
import de.kortty.ai.llama.LlamaMemoryEstimator;
import de.kortty.ai.llama.LlamaModelPurpose;
import de.kortty.ai.llama.LlamaModelRegistry;
import de.kortty.ai.llama.LlamaRuntimeManager;
import de.kortty.ai.llama.LlamaRuntimeBackendCompatibility;
import de.kortty.ai.llama.LlamaRuntimeState;
import de.kortty.ai.mlx.EmbeddedMlxAiService;
import de.kortty.ai.mlx.MlxModel;
import de.kortty.ai.mlx.MlxModelRegistry;
import de.kortty.ai.mlx.MlxPlatform;
import de.kortty.ai.mlx.MlxRuntimeLocator;
import de.kortty.ai.mlx.MlxRuntimeManager;
import de.kortty.ai.mlx.MlxRuntimePackageDescriptor;
import de.kortty.ai.mlx.MlxRuntimePackageInstaller;
import de.kortty.ai.mlx.MlxRuntimeProvisioner;
import de.kortty.ai.mlx.MlxRuntimeState;
import de.kortty.ai.mlx.MlxRuntimeUpdateCoordinator;
import de.kortty.ai.runtimeupdate.LlamaRuntimeInstallation;
import de.kortty.ai.runtimeupdate.LlamaRuntimePackageDescriptor;
import de.kortty.ai.runtimeupdate.LlamaRuntimePackageInstaller;
import de.kortty.ai.runtimeupdate.LlamaRuntimePlatform;
import de.kortty.ai.runtimeupdate.LlamaRuntimeProvisioner;
import de.kortty.ai.runtimeupdate.LlamaRuntimeSelector;
import de.kortty.ai.runtimeupdate.LlamaRuntimeUpdateCoordinator;
import de.kortty.ai.runtimeupdate.LlamaRuntimeUpdateResult;
import de.kortty.core.AiSkillPromptSupport;
import de.kortty.model.AiConnectionMode;
import de.kortty.model.AiProfile;
import de.kortty.model.AiPromptPreset;
import de.kortty.model.AiReasoningEffort;
import de.kortty.model.GlobalSettings;
import de.kortty.rag.CancellationToken;
import de.kortty.security.EncryptionService;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.SimpleLongProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ChoiceDialog;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.Spinner;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.Tooltip;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputDialog;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import javafx.util.StringConverter;

import java.io.IOException;
import java.net.URI;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayDeque;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Installed-model table, Hugging Face browser and resumable download controls. */
final class LocalModelManagerPane extends VBox {

    private static final long GIB = 1024L * 1024L * 1024L;
    /** Concurrent Hugging Face detail requests while completing search results with sizes. */
    private static final int HUB_PREFETCH_PARALLELISM = 4;

    private final KorTTYApplication app;
    private final Window owner;
    private final Runnable modelsChanged;
    private final Path llmDirectory;
    private final LlamaModelRegistry registry;
    private final MlxModelRegistry mlxRegistry;
    private final MlxRuntimeLocator mlxRuntimeLocator;
    private final LlamaRuntimeUpdateCoordinator runtimeCoordinator;
    private final ObservableList<InstalledModel> installedModels = FXCollections.observableArrayList();
    private final ObservableList<HuggingFaceModel> hubModels = FXCollections.observableArrayList();
    // Only repositories that this machine can actually run are shown: the FilteredList hides
    // rows without a usable size or beyond the detected RAM, the SortedList follows the table's
    // header sort so clicking a column keeps working across background row updates.
    private final FilteredList<HuggingFaceModel> visibleHubModels =
        new FilteredList<>(hubModels, this::isUsableOnThisMachine);
    private final SortedList<HuggingFaceModel> sortedHubModels = new SortedList<>(visibleHubModels);
    private final Map<String, CompletableFuture<HuggingFaceModel>> hubDetailRequests = new ConcurrentHashMap<>();
    private final Set<String> hubDetailsLoading = ConcurrentHashMap.newKeySet();
    private final TableView<InstalledModel> installedTable = new TableView<>(installedModels);
    private final TableView<HuggingFaceModel> hubTable = new TableView<>(sortedHubModels);
    private final TextField hubQuery = new TextField();
    private final ComboBox<String> quantization = new ComboBox<>();
    private final ComboBox<HubFormatFilter> hubFormat = new ComboBox<>();
    private final Map<HuggingFaceModelFormat, URI> hubNextPages = new EnumMap<>(HuggingFaceModelFormat.class);
    private final ObservableList<RuntimeRow> runtimeRows = FXCollections.observableArrayList();
    private final TableView<RuntimeRow> runtimeTable = new TableView<>(runtimeRows);
    private final Button runtimeImport = new Button();
    private final Button runtimeVersions = new Button();
    private final Button runtimeRemove = new Button();
    private final Label status = new Label();
    /** Backend of the active llama.cpp package, refreshed with the runtime table; {@code null} without one. */
    private LlamaBackend activeLlamaBackend;
    private final VBox downloadStatusPanel = new VBox(6);
    private final Label downloadModelDetails = new Label();
    private final Label downloadFileDetails = new Label();
    private final Label downloadAmountDetails = new Label();
    private final Label downloadTimingDetails = new Label();
    private final ProgressBar downloadProgress = new ProgressBar(0);
    private final Button downloadModel = new Button();
    private final Button pauseDownload = new Button();
    private final Button cancelDownload = new Button();
    private final Button runtimeAction = new Button();
    private final Button loadMoreHubResults = new Button();
    private long hubSearchGeneration;
    private boolean hubSearchFailed;
    private HuggingFaceDownloadTask activeDownload;
    private final Workspace workspace;
    private record Transfer(HuggingFaceModel model, String quantization) {}
    private final List<Transfer> waiting = new ArrayList<>();
    private Transfer currentTransfer;
    private final LocalModelResources.History speedHistory = new LocalModelResources.History();
    private boolean hubDownloadPreparing;
    private boolean downloadPaused;
    private volatile boolean closed;
    private final AtomicReference<HuggingFaceDownloadProgress> pendingDownloadProgress = new AtomicReference<>();
    private final AtomicBoolean downloadProgressUpdateScheduled = new AtomicBoolean();
    private AutoCloseable runtimeStatusSubscription;
    private AutoCloseable mlxRuntimeStatusSubscription;

    LocalModelManagerPane(KorTTYApplication app, Window owner, Runnable modelsChanged) {
        this.app = app;
        this.owner = owner;
        this.modelsChanged = modelsChanged != null ? modelsChanged : () -> { };
        this.llmDirectory = KorTTYApplication.getConfigDirectory().resolve("llm");
        this.registry = LlamaModelRegistry.inDirectory(llmDirectory);
        this.mlxRegistry = MlxModelRegistry.inDirectory(llmDirectory);
        this.mlxRuntimeLocator = MlxRuntimeLocator.inLlmDirectory(llmDirectory);
        this.runtimeCoordinator = LlamaRuntimeUpdateCoordinator.getDefault();

        setSpacing(7);
        setPadding(new Insets(8));
        Label intro = new Label(I18n.get("ai.local.models.intro"));
        intro.setWrapText(true);
        // Never squeezed to one cut line by the tables below: it keeps the lines it wraps to.
        intro.setMinHeight(Region.USE_PREF_SIZE);
        status.setWrapText(true);
        status.setStyle(MutedTextStyle.HINT);

        configureInstalledTable();
        configureHubTable();
        VBox runtimes = buildRuntimeSection();
        VBox installed = buildInstalledSection();
        VBox hub = buildHubSection();
        buildDownloadStatusPanel();
        // Keep both tables usable when the tab scrolls, and let them grow in a taller window.
        installedTable.setPrefHeight(150);
        hubTable.setPrefHeight(150);
        VBox.setVgrow(installedTable, Priority.ALWAYS);
        VBox.setVgrow(hubTable, Priority.ALWAYS);
        workspace = new Workspace(installed, hub, runtimes, intro);
        getChildren().addAll(workspace, status, downloadStatusPanel);
        VBox.setVgrow(workspace, Priority.ALWAYS);
        runtimeStatusSubscription = runtimeCoordinator.addListener(update -> Platform.runLater(() -> {
            updateRuntimeLabel();
            renderRuntimeStatus(update);
            if (update.state() == LlamaRuntimeUpdateCoordinator.State.READY
                || update.state() == LlamaRuntimeUpdateCoordinator.State.PENDING_FIRST_LAUNCH
                || update.state() == LlamaRuntimeUpdateCoordinator.State.REVOKED) {
                try {
                    reloadInstalledModels();
                    installedTable.refresh();
                    modelsChanged.run();
                } catch (RuntimeException error) {
                    status.setText(message(error));
                }
            }
        }));
        if (MlxPlatform.isSupported()) {
            // The shared update policy can revoke or update the MLX runtime in the background;
            // reflect it in the Runtimes table exactly like the llama.cpp status.
            mlxRuntimeStatusSubscription = MlxRuntimeUpdateCoordinator.getDefault()
                .addListener(update -> Platform.runLater(() -> {
                    updateRuntimeLabel();
                    if (update.state() == MlxRuntimeUpdateCoordinator.State.READY
                        || update.state() == MlxRuntimeUpdateCoordinator.State.REVOKED) {
                        try {
                            reloadInstalledModels();
                            installedTable.refresh();
                            modelsChanged.run();
                        } catch (RuntimeException error) {
                            status.setText(message(error));
                        }
                    }
                }));
        }
        // Enterprise policy: disabling the whole section is robust against child buttons being
        // re-enabled by refresh()/status updates — a disabled parent always wins.
        de.kortty.policy.EffectivePolicy policy = de.kortty.policy.PolicyManager.effective();
        if (!policy.runtimeDownloadsAllowed()) {
            runtimes.setDisable(true);
            Tooltip.install(runtimes, new Tooltip(
                de.kortty.policy.PolicyUiSupport.managedByOrganizationText()));
        }
        if (!policy.modelDownloadsAllowed()) {
            hub.setDisable(true);
            Tooltip.install(hub, new Tooltip(
                de.kortty.policy.PolicyUiSupport.managedByOrganizationText()));
        }
        refresh();
    }

    void refresh() {
        try {
            reloadInstalledModels();
            updateRuntimeLabel();
            installedTable.refresh();
            renderRuntimeStatus(runtimeCoordinator.status());
        } catch (RuntimeException error) {
            status.setText(message(error));
        }
    }

    private void reloadInstalledModels() {
        registry.reload();
        List<InstalledModel> rows = new ArrayList<>(
            registry.list().stream().map(InstalledModel::of).toList());
        if (MlxPlatform.isSupported()) {
            mlxRegistry.reload();
            mlxRegistry.list().stream().map(InstalledModel::of).forEach(rows::add);
        }
        List<String> selected = installedTable.getSelectionModel().getSelectedItems().stream()
            .map(InstalledModel::id).toList();
        installedTable.getSelectionModel().clearSelection();
        installedModels.setAll(rows);
        rows.stream().filter(row -> selected.contains(row.id())).forEach(installedTable.getSelectionModel()::select);
        preselectDefaultModel();
        if (!rows.isEmpty() && installedTable.getSelectionModel().isEmpty()) {
            installedTable.getSelectionModel().selectFirst();
        }
        workspace.reload();

    }

    /**
     * Selects the default/start model when the table has no current selection, so the default row is
     * the one the Start/Configure/Stop actions target after the manager opens. A live selection is
     * left untouched so refreshes triggered by actions never steal the user's choice.
     */
    private void preselectDefaultModel() {
        if (installedTable.getSelectionModel().getSelectedItem() != null) {
            return;
        }
        String defaultId = defaultLocalModelId();
        if (defaultId == null) {
            return;
        }
        for (InstalledModel model : installedModels) {
            if (defaultId.equals(model.id())) {
                installedTable.getSelectionModel().select(model);
                return;
            }
        }
    }

    /** One embedded runtime kind with its installed version, backend and state. */
    record RuntimeRow(RuntimeKind kind, String version, String backend, String state) {
    }

    /**
     * The bare version out of a runtime package id, for the table's Version column.
     *
     * <p>Both runtimes name their packages {@code <runtime>-<version>-kortty<n>} with the MLX one
     * additionally carrying platform and architecture — {@code mlx-0.31.3-kortty2-macos-aarch64}
     * and {@code llama-b10103-kortty2}. Only the version segment is interesting at a glance; the
     * full id still appears in the runtime update prompts and the log.
     *
     * <p>An id that does not match is returned unchanged. If the naming ever changes, showing the
     * raw id is honest, whereas returning a guessed fragment would quietly display the wrong
     * version.
     */
    static String runtimeVersionLabel(String runtimeId) {
        if (runtimeId == null || runtimeId.isBlank()) {
            return "—";
        }
        java.util.regex.Matcher matcher = RUNTIME_VERSION.matcher(runtimeId.trim());
        return matcher.matches() ? matcher.group(1) : runtimeId.trim();
    }

    private static final java.util.regex.Pattern RUNTIME_VERSION =
        java.util.regex.Pattern.compile("^(?:llama|mlx)-(.+?)-kortty[0-9]+(?:-.*)?$");

    enum RuntimeKind {
        LLAMA("llama.cpp"),
        MLX("MLX");

        private final String label;

        RuntimeKind(String label) {
            this.label = label;
        }

        String label() {
            return label;
        }
    }

    private VBox buildRuntimeSection() {
        Label title = sectionTitle(I18n.get("ai.local.models.runtimes"));
        runtimeTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        runtimeTable.getSelectionModel().setSelectionMode(SelectionMode.SINGLE);
        TableColumn<RuntimeRow, String> runtime = column(I18n.get("ai.local.models.column.runtime"),
            row -> row.kind().label());
        TableColumn<RuntimeRow, String> version = column(I18n.get("ai.local.models.column.version"),
            RuntimeRow::version);
        TableColumn<RuntimeRow, String> backend = column(I18n.get("ai.local.models.column.backend"),
            RuntimeRow::backend);
        TableColumn<RuntimeRow, String> state = column(I18n.get("ai.local.models.column.state"),
            RuntimeRow::state);
        version.setMinWidth(110);
        version.setMaxWidth(160);
        runtimeTable.getColumns().addAll(List.of(runtime, version, backend, state));
        // One row per runtime kind, all of them visible; the table must not grab vertical space from
        // the model tables below. The height follows the rendered header and row heights, which grow
        // with the UI font scale, instead of a pixel constant that only fits the default font.
        fitHeightToRows(runtimeTable, MlxPlatform.isSupported() ? 2 : 1);
        runtimeTable.getSelectionModel().selectedItemProperty()
            .addListener((obs, oldValue, row) -> updateRuntimeActionState());

        runtimeAction.setText(I18n.get("ai.local.models.runtime.install"));
        runtimeAction.setOnAction(event -> installOrUpdateSelectedRuntime());
        ButtonIcons.apply(runtimeAction, ButtonIcons.DOWNLOAD);
        runtimeVersions.setText(I18n.get("ai.local.models.runtime.versions"));
        runtimeVersions.setOnAction(event -> chooseRuntimeVersion());
        ButtonIcons.apply(runtimeVersions, ButtonIcons.MORE);
        runtimeImport.setText(I18n.get("ai.local.models.runtime.importLocal"));
        runtimeImport.setOnAction(event -> importLocalRuntimePackage());
        ButtonIcons.apply(runtimeImport, ButtonIcons.FOLDER);
        runtimeRemove.setText(I18n.get("ai.local.models.runtime.remove"));
        runtimeRemove.setOnAction(event -> removeSelectedRuntime());
        ButtonIcons.apply(runtimeRemove, ButtonIcons.DELETE);
        FlowPane buttons = new FlowPane(8, 8, runtimeAction, runtimeVersions, runtimeImport, runtimeRemove);
        buttons.setAlignment(Pos.CENTER_LEFT);
        return new VBox(7, title, runtimeTable, buttons);
    }

    /**
     * Sizes a table to show exactly {@code rows} rows without a scroll bar. Header and row heights are
     * only known once the skin has laid them out, so the height is re-measured after every layout
     * pulse of the scene the table lives in; it only changes when the measured target does, so this
     * settles after one extra pulse.
     */
    static void fitHeightToRows(TableView<?> table, int rows) {
        double fallback = 28 + rows * 24 + 4;
        table.setPrefHeight(fallback);
        table.setMinHeight(fallback);
        table.setMaxHeight(fallback);
        Runnable refit = () -> {
            if (!(table.lookup(".column-header-background") instanceof Region header)
                || !(table.lookup(".table-row-cell") instanceof Region row)
                || header.getHeight() <= 0 || row.getHeight() <= 0) {
                return;
            }
            double target = Math.ceil(header.getHeight() + rows * row.getHeight()
                + table.snappedTopInset() + table.snappedBottomInset());
            if (Math.abs(target - table.getPrefHeight()) >= 1) {
                table.setPrefHeight(target);
                table.setMinHeight(target);
                table.setMaxHeight(target);
            }
        };
        table.sceneProperty().addListener((observable, oldScene, newScene) -> {
            if (oldScene != null) {
                oldScene.removePostLayoutPulseListener(refit);
            }
            if (newScene != null) {
                newScene.addPostLayoutPulseListener(refit);
            }
        });
        if (table.getScene() != null) {
            table.getScene().addPostLayoutPulseListener(refit);
        }
    }

    private RuntimeKind selectedRuntimeKind() {
        RuntimeRow row = runtimeTable.getSelectionModel().getSelectedItem();
        return row != null ? row.kind() : RuntimeKind.LLAMA;
    }

    private void installOrUpdateSelectedRuntime() {
        if (selectedRuntimeKind() == RuntimeKind.MLX) {
            installMlxRuntimeFromIndex();
            return;
        }
        installOrUpdateRuntime();
    }

    private void installMlxRuntimeFromIndex() {
        if (!confirm(I18n.get("ai.local.models.runtime.install.confirm"))) {
            return;
        }
        status.setText(I18n.get("ai.local.models.runtime.mlx.installing"));
        setRuntimeActionsDisabled(true);
        // Route through the coordinator so the install shares the same status, dedupe, and
        // background-revocation handling as the shared update policy.
        MlxRuntimeUpdateCoordinator.getDefault().installStable()
            .whenComplete((result, error) -> Platform.runLater(() -> {
                setRuntimeActionsDisabled(false);
                if (error != null) {
                    status.setText(I18n.get("ai.local.models.runtime.install.failed")
                        + ": " + message(rootCause(error)));
                } else if (result.state() == MlxRuntimeUpdateCoordinator.State.READY) {
                    status.setText(I18n.get("ai.local.models.runtime.import.success",
                        RuntimeKind.MLX.label(),
                        result.activeInstallation() != null ? result.activeInstallation().id() : ""));
                } else if (result.state() == MlxRuntimeUpdateCoordinator.State.FAILED
                    || result.state() == MlxRuntimeUpdateCoordinator.State.OFFLINE) {
                    // OFFLINE is silent for the background check, but an install the user asked for
                    // must say why nothing happened.
                    status.setText(I18n.get("ai.local.models.runtime.install.failed")
                        + (result.detail() != null ? ": " + result.detail() : ""));
                }
                refresh();
                modelsChanged.run();
            }));
    }

    /** One runtime version the signed index offers, with what the user needs to tell them apart. */
    record RuntimeVersionChoice(String runtimeId, boolean newest, boolean active, boolean pinned) {

        String label() {
            List<String> markers = new ArrayList<>();
            if (newest) {
                markers.add(I18n.get("ai.local.models.runtime.versions.newest"));
            }
            if (active) {
                markers.add(I18n.get("ai.local.models.runtime.versions.active"));
            }
            if (pinned) {
                markers.add(I18n.get("ai.local.models.runtime.versions.pinned"));
            }
            String version = runtimeVersionLabel(runtimeId) + "  (" + runtimeId + ")";
            return markers.isEmpty() ? version : version + "  —  " + String.join(" · ", markers);
        }
    }

    private record RuntimeVersionListing(List<String> runtimeIds, String activeRuntimeId, String pinnedRuntimeId) {
    }

    /**
     * Lets the user switch the selected runtime to any version the signed index still offers —
     * mostly back to an older one after a problem. Any version but the newest stays pinned.
     */
    private void chooseRuntimeVersion() {
        RuntimeKind kind = selectedRuntimeKind();
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(owner);
        DialogThemeHelper.applyTheme(dialog);
        dialog.setTitle(I18n.get("ai.local.models.runtime.versions.title", kind.label()));
        dialog.setHeaderText(null);
        ButtonType install = new ButtonType(I18n.get("ai.local.models.runtime.versions.install"),
            ButtonBar.ButtonData.OK_DONE);
        ButtonType unpin = new ButtonType(I18n.get("ai.local.models.runtime.versions.unpin"),
            ButtonBar.ButtonData.LEFT);
        dialog.getDialogPane().getButtonTypes().addAll(install, unpin, ButtonType.CANCEL);

        Label explanation = new Label(I18n.get("ai.local.models.runtime.versions.header"));
        explanation.setWrapText(true);
        explanation.setMaxWidth(560);
        Label loading = new Label(I18n.get("ai.local.models.runtime.versions.loading"));
        loading.setWrapText(true);
        loading.setMaxWidth(560);
        loading.setStyle(MutedTextStyle.HINT);
        ListView<RuntimeVersionChoice> versions = new ListView<>();
        versions.setPrefSize(560, 220);
        versions.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(RuntimeVersionChoice item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.label());
            }
        });
        VBox content = new VBox(10, explanation, loading, versions);
        content.setPadding(new Insets(8));
        dialog.getDialogPane().setContent(content);

        Node installButton = dialog.getDialogPane().lookupButton(install);
        installButton.disableProperty().bind(Bindings.createBooleanBinding(
            () -> {
                RuntimeVersionChoice choice = versions.getSelectionModel().getSelectedItem();
                return choice == null || (choice.active() && (choice.pinned() || choice.newest()));
            },
            versions.getSelectionModel().selectedItemProperty()));
        Node unpinButton = dialog.getDialogPane().lookupButton(unpin);
        unpinButton.setDisable(true);

        CompletableFuture.supplyAsync(() -> {
            try {
                return loadRuntimeVersions(kind);
            } catch (Exception error) {
                throw new CompletionException(error);
            }
        }).whenComplete((listing, error) -> Platform.runLater(() -> {
            if (error != null) {
                loading.setText(I18n.get("ai.local.models.runtime.versions.failed")
                    + ": " + message(rootCause(error)));
                return;
            }
            List<RuntimeVersionChoice> choices = new ArrayList<>();
            for (int i = 0; i < listing.runtimeIds().size(); i++) {
                String runtimeId = listing.runtimeIds().get(i);
                choices.add(new RuntimeVersionChoice(
                    runtimeId,
                    i == 0,
                    runtimeId.equals(listing.activeRuntimeId()),
                    runtimeId.equals(listing.pinnedRuntimeId())));
            }
            versions.getItems().setAll(choices);
            loading.setVisible(choices.isEmpty());
            loading.setManaged(choices.isEmpty());
            loading.setText(I18n.get("ai.local.models.runtime.versions.empty"));
            unpinButton.setDisable(listing.pinnedRuntimeId() == null);
            choices.stream().filter(RuntimeVersionChoice::active).findFirst()
                .ifPresent(choice -> versions.getSelectionModel().select(choice));
        }));

        ButtonType result = dialog.showAndWait().orElse(ButtonType.CANCEL);
        if (result == unpin) {
            unpinRuntime(kind);
        } else if (result == install) {
            RuntimeVersionChoice choice = versions.getSelectionModel().getSelectedItem();
            if (choice != null) {
                installRuntimeVersion(kind, choice.runtimeId());
            }
        }
    }

    private RuntimeVersionListing loadRuntimeVersions(RuntimeKind kind) throws Exception {
        if (kind == RuntimeKind.MLX) {
            MlxRuntimeProvisioner provisioner = MlxRuntimeProvisioner.createDefault();
            List<MlxRuntimePackageDescriptor> available = provisioner.availableVersions();
            String activeInstallationId = provisioner.activeInstallation()
                .map(MlxRuntimeLocator.MlxRuntimeInstallation::id)
                .orElse(null);
            return new RuntimeVersionListing(
                available.stream().map(MlxRuntimePackageDescriptor::runtimeId).toList(),
                available.stream()
                    .filter(descriptor -> descriptor.installationId().equals(activeInstallationId))
                    .map(MlxRuntimePackageDescriptor::runtimeId)
                    .findFirst()
                    .orElse(null),
                provisioner.pinnedRuntimeId().orElse(null));
        }
        LlamaRuntimeProvisioner provisioner = LlamaRuntimeProvisioner.createDefault();
        return new RuntimeVersionListing(
            provisioner.availableVersions(preferredRuntimeBackend()).stream()
                .map(LlamaRuntimePackageDescriptor::runtimeId).toList(),
            provisioner.activeInstallation().map(active -> active.descriptor().runtimeId()).orElse(null),
            provisioner.pinnedRuntimeId().orElse(null));
    }

    private void installRuntimeVersion(RuntimeKind kind, String runtimeId) {
        status.setText(I18n.get("ai.local.models.runtime.versions.installing", kind.label(), runtimeId));
        setRuntimeActionsDisabled(true);
        CompletableFuture<?> install = kind == RuntimeKind.MLX
            ? MlxRuntimeUpdateCoordinator.getDefault().installVersion(runtimeId)
            : runtimeCoordinator.installVersion(runtimeId, preferredRuntimeBackend());
        install.whenComplete((result, error) -> Platform.runLater(() -> {
            setRuntimeActionsDisabled(false);
            if (closed) {
                return;
            }
            boolean succeeded;
            if (error != null) {
                status.setText(I18n.get("ai.local.models.runtime.install.failed")
                    + ": " + message(rootCause(error)));
                succeeded = false;
            } else if (result instanceof MlxRuntimeUpdateCoordinator.Status mlxStatus) {
                succeeded = mlxStatus.state() == MlxRuntimeUpdateCoordinator.State.READY;
                if (!succeeded) {
                    status.setText(I18n.get("ai.local.models.runtime.install.failed")
                        + (mlxStatus.detail() != null ? ": " + mlxStatus.detail() : ""));
                }
            } else {
                LlamaRuntimeUpdateCoordinator.Status llamaStatus = (LlamaRuntimeUpdateCoordinator.Status) result;
                succeeded = llamaStatus.state() == LlamaRuntimeUpdateCoordinator.State.READY
                    || llamaStatus.state() == LlamaRuntimeUpdateCoordinator.State.PENDING_FIRST_LAUNCH;
                if (!succeeded) {
                    renderRuntimeStatus(llamaStatus);
                    reportFailedRuntimeInstall(llamaStatus);
                }
            }
            if (succeeded) {
                status.setText(I18n.get(
                    runtimeId.equals(pinnedRuntimeId(kind).orElse(null))
                        ? "ai.local.models.runtime.versions.success.pinned"
                        : "ai.local.models.runtime.versions.success.latest",
                    kind.label(), runtimeId));
            }
            refresh();
            modelsChanged.run();
        }));
    }

    private void unpinRuntime(RuntimeKind kind) {
        try {
            if (kind == RuntimeKind.MLX) {
                MlxRuntimePackageInstaller.createDefault().unpinRuntime();
            } else {
                llamaRuntimeInstaller().unpinRuntime();
            }
            status.setText(I18n.get("ai.local.models.runtime.versions.unpinned", kind.label()));
        } catch (IOException error) {
            status.setText(I18n.get("ai.local.models.runtime.versions.failed") + ": " + message(error));
        }
        updateRuntimeLabel();
    }

    private Optional<String> pinnedRuntimeId(RuntimeKind kind) {
        try {
            return kind == RuntimeKind.MLX
                ? MlxRuntimePackageInstaller.createDefault().pinnedRuntimeId()
                : llamaRuntimeInstaller().pinnedRuntimeId();
        } catch (IOException error) {
            return Optional.empty();
        }
    }

    private LlamaRuntimePackageInstaller llamaRuntimeInstaller() {
        return new LlamaRuntimePackageInstaller(llmDirectory.resolve("runtime"));
    }

    private void importLocalRuntimePackage() {
        RuntimeKind kind = selectedRuntimeKind();
        FileChooser chooser = new FileChooser();
        chooser.setTitle(I18n.get("ai.local.models.runtime.import.title"));
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Runtime (*.zip)", "*.zip"));
        java.io.File selected = chooser.showOpenDialog(owner);
        if (selected == null) {
            return;
        }
        Path archive = selected.toPath();
        status.setText(I18n.get("ai.local.models.runtime.import.running"));
        setRuntimeActionsDisabled(true);
        CompletableFuture.supplyAsync(() -> {
            try {
                if (kind == RuntimeKind.MLX) {
                    return MlxRuntimePackageInstaller.createDefault()
                        .installFromLocalPackage(MlxRuntimeManager.getDefault(), archive)
                        .id();
                }
                LlamaRuntimeUpdateResult result =
                    LlamaRuntimeProvisioner.createDefault().installFromLocalPackage(archive);
                return result.availablePackage() != null
                    ? result.availablePackage().runtimeId()
                    : "";
            } catch (Exception error) {
                throw new CompletionException(error);
            }
        }).whenComplete((runtimeId, error) -> Platform.runLater(() -> {
            setRuntimeActionsDisabled(false);
            if (error != null) {
                status.setText(I18n.get("ai.local.models.runtime.import.failed")
                    + ": " + message(rootCause(error)));
            } else {
                status.setText(I18n.get("ai.local.models.runtime.import.success",
                    kind.label(), runtimeId));
            }
            refresh();
            modelsChanged.run();
        }));
    }

    private void removeSelectedRuntime() {
        RuntimeKind kind = selectedRuntimeKind();
        if (!confirm(I18n.get("ai.local.models.runtime.remove.confirm", kind.label()))) {
            return;
        }
        status.setText(I18n.get("ai.local.models.search.running"));
        setRuntimeActionsDisabled(true);
        CompletableFuture.runAsync(() -> {
            try {
                if (kind == RuntimeKind.MLX) {
                    MlxRuntimePackageInstaller.createDefault().uninstall(MlxRuntimeManager.getDefault());
                } else {
                    LlamaRuntimeProvisioner.createDefault().uninstall();
                }
            } catch (Exception error) {
                throw new CompletionException(error);
            }
        }).whenComplete((ignored, error) -> Platform.runLater(() -> {
            setRuntimeActionsDisabled(false);
            if (error != null) {
                Throwable cause = rootCause(error);
                boolean busy = cause instanceof LlamaRuntimeProvisioner.LlamaRuntimeBusyException
                    || cause instanceof MlxRuntimePackageInstaller.MlxRuntimeBusyException;
                status.setText(busy
                    ? I18n.get("ai.local.models.runtime.busy")
                    : I18n.get("ai.local.models.runtime.remove.failed") + ": " + message(cause));
            } else {
                status.setText(I18n.get("ai.local.models.runtime.removed", kind.label()));
            }
            refresh();
            modelsChanged.run();
        }));
    }

    private void setRuntimeActionsDisabled(boolean disabled) {
        runtimeAction.setDisable(disabled);
        runtimeVersions.setDisable(disabled);
        runtimeImport.setDisable(disabled);
        runtimeRemove.setDisable(disabled);
    }

    private VBox buildInstalledSection() {
        Label title = sectionTitle(I18n.get("ai.local.models.installed"));
        Button importModel = new Button(I18n.get("ai.local.models.import"));
        importModel.setOnAction(event -> importGguf());
        ButtonIcons.apply(importModel, ButtonIcons.FOLDER);
        Button configure = new Button(I18n.get("ai.local.models.configure"));
        configure.setOnAction(event -> configureSelected());
        ButtonIcons.apply(configure, ButtonIcons.GEAR);
        Button makeDefault = new Button(I18n.get("ai.local.models.setDefault"));
        makeDefault.setOnAction(event -> markSelectedAsDefault());
        ButtonIcons.apply(makeDefault, ButtonIcons.STAR);
        Button start = new Button(I18n.get("ai.local.models.start"));
        start.setOnAction(event -> startSelected());
        ButtonIcons.apply(start, ButtonIcons.PLAY);
        Button stop = new Button(I18n.get("ai.local.models.stop"));
        stop.setOnAction(event -> stopSelected());
        ButtonIcons.apply(stop, ButtonIcons.STOP);
        Button remove = new Button(I18n.get("ai.local.models.remove"));
        remove.setOnAction(event -> removeSelected());
        ButtonIcons.apply(remove, ButtonIcons.DELETE);
        Button refreshButton = new Button(I18n.get("ai.manager.refresh"));
        refreshButton.setOnAction(event -> refresh());
        ButtonIcons.apply(refreshButton, ButtonIcons.REFRESH);
        // Wraps onto a second row when the window is too narrow, instead of cutting the labels.
        FlowPane buttons = new FlowPane(8, 8, importModel, configure, makeDefault, start, stop, remove,
            refreshButton);
        buttons.setAlignment(Pos.CENTER_LEFT);
        return new VBox(7, title, installedTable, buttons);
    }

    private VBox buildHubSection() {
        Label title = sectionTitle(I18n.get("ai.local.models.hub"));
        hubQuery.setPromptText(I18n.get("ai.local.models.search.prompt"));
        hubQuery.setOnAction(event -> searchHub());
        Button search = new Button(I18n.get("ai.local.models.search"));
        search.setOnAction(event -> searchHub());
        ButtonIcons.apply(search, ButtonIcons.SEARCH);
        loadMoreHubResults.setText(I18n.get("ai.local.models.search.more"));
        loadMoreHubResults.setDisable(true);
        loadMoreHubResults.setOnAction(event -> loadHubPage(true));
        ButtonIcons.apply(loadMoreHubResults, ButtonIcons.MORE);
        hubFormat.getItems().setAll(HubFormatFilter.values());
        hubFormat.setValue(HubFormatFilter.ALL);
        hubFormat.setConverter(new StringConverter<>() {
            @Override
            public String toString(HubFormatFilter value) {
                return value == null ? "" : I18n.get("ai.local.models.format." + value.name().toLowerCase(Locale.ROOT));
            }

            @Override
            public HubFormatFilter fromString(String value) {
                return null;
            }
        });
        hubFormat.setOnAction(event -> searchHub());
        // MLX repositories only run on Apple Silicon; everywhere else the search stays GGUF-only.
        hubFormat.setVisible(MlxPlatform.isSupported());
        hubFormat.setManaged(MlxPlatform.isSupported());
        HBox searchBox = new HBox(8, hubQuery, hubFormat, search, loadMoreHubResults);
        HBox.setHgrow(hubQuery, Priority.ALWAYS);

        quantization.setPromptText(I18n.get("ai.local.models.quantization"));
        quantization.setPrefWidth(160);
        downloadModel.setText(I18n.get("ai.local.models.download"));
        downloadModel.setOnAction(event -> downloadSelected());
        ButtonIcons.apply(downloadModel, ButtonIcons.DOWNLOAD);
        updatePauseButton(false);
        pauseDownload.setDisable(true);
        pauseDownload.setOnAction(event -> togglePause());
        cancelDownload.setText(I18n.get("ai.local.models.cancel"));
        cancelDownload.setDisable(true);
        cancelDownload.setOnAction(event -> cancelDownload());
        ButtonIcons.apply(cancelDownload, ButtonIcons.CANCEL);
        HBox actions = new HBox(8, new Label(I18n.get("ai.local.models.quantization")), quantization,
            downloadModel);
        actions.setAlignment(Pos.CENTER_LEFT);

        return new VBox(7, title, searchBox, hubTable, actions);
    }

    private void buildDownloadStatusPanel() {
        Label title = sectionTitle(I18n.get("ai.local.models.download.panel.title"));
        downloadModelDetails.setWrapText(true);
        downloadModelDetails.setStyle("-fx-font-weight: bold;");
        downloadFileDetails.setWrapText(true);
        downloadAmountDetails.setWrapText(true);
        downloadTimingDetails.setWrapText(true);
        downloadProgress.setMaxWidth(Double.MAX_VALUE);
        downloadProgress.setPrefWidth(640);
        downloadProgress.setMinHeight(10);
        downloadProgress.setPrefHeight(10);
        HBox controls = new HBox(8, pauseDownload, cancelDownload);
        controls.setAlignment(Pos.CENTER_LEFT);
        downloadStatusPanel.setSpacing(5);
        downloadStatusPanel.setPadding(new Insets(8));
        downloadStatusPanel.getStyleClass().add("kortty-box-border");
        downloadStatusPanel.setStyle("-fx-border-radius: 4; -fx-background-radius: 4;");
        HBox.setHgrow(downloadProgress, Priority.ALWAYS);
        downloadProgress.setMinWidth(64);
        downloadAmountDetails.setMinWidth(Region.USE_PREF_SIZE);
        controls.setMinWidth(Region.USE_PREF_SIZE);
        downloadStatusPanel.getChildren().addAll(title, downloadModelDetails, downloadFileDetails,
            row(downloadProgress, downloadAmountDetails, controls), downloadTimingDetails);
        downloadStatusPanel.setVisible(false);
        downloadStatusPanel.managedProperty().bind(downloadStatusPanel.visibleProperty());
    }

    /**
     * The model's backend, plus the active runtime package's backend when that package cannot give
     * the model the GPU acceleration it is configured for (a VULKAN model on the CPU package).
     */
    private String backendCell(InstalledModel model) {
        if (model.isMlx()) {
            return backendLabel(LlamaBackend.METAL);
        }
        LlamaBackend configured = model.llama().getBackend();
        LlamaBackend active = activeLlamaBackend;
        if (active != null && LlamaRuntimeBackendCompatibility.evaluate(active, List.of(model.llama())).status()
            == LlamaRuntimeBackendCompatibility.Status.REQUIRES_DIFFERENT_RUNTIME) {
            return I18n.get("ai.local.models.backend.runtimeMismatch", backendLabel(configured), backendLabel(active));
        }
        return backendLabel(configured);
    }

    /** The display name of a backend: CPU, Metal or Vulkan, and Auto for a model that follows the runtime. */
    static String backendLabel(LlamaBackend backend) {
        return backend == null || backend == LlamaBackend.AUTO
            ? I18n.get("ai.local.models.backend.auto")
            : I18n.get("ai.local.runtime.backend." + backend.name().toLowerCase(Locale.ROOT));
    }

    /**
     * A runtime row's Backend cell: the installed package's backend, or before an install the backend an install
     * would bring, marked as such. For llama.cpp that is the preferred backend, with Auto resolved the way the
     * installer resolves it on this platform; MLX always runs on Metal. {@code planned} is {@code null} when no
     * install is possible here.
     */
    static String runtimeBackendCell(LlamaBackend installed, LlamaBackend planned) {
        if (installed != null) {
            return backendLabel(installed);
        }
        return planned != null ? I18n.get("ai.local.models.runtime.backend.planned", backendLabel(planned)) : "—";
    }

    /** The llama.cpp backend an install would bring on {@code platform}; {@code null} without a platform. */
    static LlamaBackend plannedLlamaBackend(LlamaBackend preferred, LlamaRuntimePlatform platform) {
        if (preferred != null && preferred != LlamaBackend.AUTO) {
            return preferred;
        }
        return platform != null ? LlamaRuntimeSelector.automaticBackend(platform) : null;
    }

    private static LlamaRuntimePlatform currentRuntimePlatform() {
        try {
            return LlamaRuntimePlatform.current();
        } catch (IllegalStateException unsupported) {
            return null;
        }
    }

    private void configureInstalledTable() {
        // ALL_COLUMNS (not FLEX_LAST) so the long Name/GGUF-file columns absorb the free width; the
        // short metadata columns below are capped so they no longer stretch across the whole row.
        installedTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        installedTable.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        installedTable.setPlaceholder(new Label(I18n.get("ai.local.models.empty")));

        TableColumn<InstalledModel, String> name = column(I18n.get("ai.local.models.column.name"),
            model -> installedDisplayLabel(model, defaultLocalModelId()));
        TableColumn<InstalledModel, String> file = column(I18n.get("ai.local.models.column.file"),
            InstalledModel::fileName);
        TableColumn<InstalledModel, String> backend = column(I18n.get("ai.local.models.column.backend"),
            this::backendCell);
        TableColumn<InstalledModel, String> purpose = column(I18n.get("ai.local.models.column.purpose"),
            model -> I18n.get("ai.local.models.purpose." + (model.isMlx()
                ? LlamaModelPurpose.CHAT
                : model.llama().getPurpose()).name().toLowerCase(Locale.ROOT)));
        TableColumn<InstalledModel, String> idle = column(I18n.get("ai.local.models.column.idle"),
            model -> model.idleTimeoutMinutes() == 0
                ? I18n.get("ai.local.models.never")
                : I18n.get("ai.local.models.minutes", model.idleTimeoutMinutes()));
        TableColumn<InstalledModel, String> age = column(I18n.get("ai.local.models.column.age"),
            model -> formatAgeInDays(model.ageInDays(Instant.now())));
        TableColumn<InstalledModel, String> state = column(I18n.get("ai.local.models.column.state"), this::runtimeState);
        name.setMinWidth(170);
        name.setPrefWidth(260);
        file.setMinWidth(180);
        file.setPrefWidth(260);
        // Short metadata columns size to their content and never exceed ~30 characters, so they stop
        // eating horizontal space; anything longer is revealed by the hover tooltip.
        purpose.setMaxWidth(190);
        // Wide enough for the "VULKAN (runtime: CPU)" mismatch marker.
        backend.setMaxWidth(190);
        idle.setMaxWidth(130);
        age.setMaxWidth(110);
        state.setMaxWidth(120);
        installedTable.getColumns().addAll(List.of(name, file, purpose, backend, idle, age, state));
        installDefaultContextMenu();
    }

    /** Right-click menu on the installed-models table to mark or clear the default/start model. */
    private void installDefaultContextMenu() {
        MenuItem setDefault = new MenuItem(I18n.get("ai.local.models.setDefault"));
        setDefault.setOnAction(event -> markSelectedAsDefault());
        MenuItem clearDefault = new MenuItem(I18n.get("ai.local.models.clearDefault"));
        clearDefault.setOnAction(event -> clearDefaultModel());
        ContextMenu menu = new ContextMenu(setDefault, clearDefault);
        menu.setOnShowing(event -> {
            InstalledModel selected = installedTable.getSelectionModel().getSelectedItem();
            setDefault.setDisable(selected == null || isDefaultModel(selected));
            clearDefault.setDisable(defaultLocalModelId() == null);
        });
        installedTable.setContextMenu(menu);
    }

    /** One installed local model row; exactly one of the two embedded runtimes backs it. */
    record InstalledModel(LlamaModel llama, MlxModel mlx) {

        static InstalledModel of(LlamaModel model) {
            return new InstalledModel(model, null);
        }

        static InstalledModel of(MlxModel model) {
            return new InstalledModel(null, model);
        }

        boolean isMlx() {
            return mlx != null;
        }

        String id() {
            return isMlx() ? mlx.getId() : llama.getId();
        }

        String displayName() {
            return isMlx() ? mlx.getDisplayName() : llama.getDisplayName();
        }

        String fileName() {
            return isMlx()
                ? mlx.getModelDirectory().getFileName().toString()
                : llama.getModelPath().getFileName().toString();
        }

        int idleTimeoutMinutes() {
            return isMlx() ? mlx.getIdleTimeoutMinutes() : llama.getIdleTimeoutMinutes();
        }

        /**
         * Whole days since the upstream repository was published, or {@code -1} when no date was
         * recorded — the case for every model installed before this was tracked and for manually
         * imported files. Deliberately not derived from the file's own timestamp, which would
         * report when this machine downloaded it rather than when it was released.
         */
        long ageInDays(Instant now) {
            String published = isMlx() ? mlx.getPublishedAt() : llama.getPublishedAt();
            if (published == null || published.isBlank() || now == null) {
                return -1;
            }
            try {
                Instant instant = Instant.parse(published.trim());
                return instant.isAfter(now) ? -1 : java.time.Duration.between(instant, now).toDays();
            } catch (java.time.format.DateTimeParseException ignored) {
                return -1;
            }
        }
    }

    private void configureHubTable() {
        hubTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        hubTable.getSelectionModel().setSelectionMode(SelectionMode.SINGLE);
        hubTable.setPlaceholder(new Label(I18n.get("ai.local.models.search.empty")));
        // Header clicks sort the view; the bound comparator keeps the order (and the header's
        // ascending/descending arrow) intact while background detail loads replace rows.
        sortedHubModels.comparatorProperty().bind(hubTable.comparatorProperty());
        sortedHubModels.addListener((ListChangeListener<HuggingFaceModel>) change -> {
            if (hubTable.getSelectionModel().getSelectedItem() == null && !sortedHubModels.isEmpty()) {
                hubTable.getSelectionModel().selectFirst();
            }
        });
        hubTable.getSelectionModel().selectedItemProperty().addListener((obs, oldValue, model) -> {
            String preferred = sameHubModel(oldValue, model) ? quantization.getValue() : null;
            updateHubQuantizations(model, preferred);
            hubTable.refresh();
            loadSelectedHubDetails(model);
        });
        quantization.valueProperty().addListener((obs, oldValue, value) -> hubTable.refresh());

        TableColumn<HuggingFaceModel, String> model = column(I18n.get("ai.local.models.column.model"), HuggingFaceModel::id);
        model.setComparator(String.CASE_INSENSITIVE_ORDER);
        TableColumn<HuggingFaceModel, String> format = column(I18n.get("ai.local.models.column.format"),
            value -> value.format().name());
        TableColumn<HuggingFaceModel, String> architecture = column(I18n.get("ai.local.models.column.architecture"),
            value -> fallback(value.architecture()));
        architecture.setComparator(String.CASE_INSENSITIVE_ORDER);
        TableColumn<HuggingFaceModel, String> quants = column(I18n.get("ai.local.models.column.quantizations"),
            value -> String.join(", ", value.quantizations()));
        TableColumn<HuggingFaceModel, String> license = column(I18n.get("ai.local.models.column.license"),
            value -> fallback(value.license()));
        license.setComparator(String.CASE_INSENSITIVE_ORDER);
        TableColumn<HuggingFaceModel, Number> size = new TableColumn<>(I18n.get("ai.local.models.column.size"));
        size.setCellValueFactory(data -> new SimpleLongProperty(displayQuantizationBytes(data.getValue())));
        size.setCellFactory(ignored -> hubCell(bytes -> formatBytes(bytes.longValue())));
        TableColumn<HuggingFaceModel, Number> context = new TableColumn<>(I18n.get("ai.local.models.column.context"));
        context.setCellValueFactory(data -> new SimpleLongProperty(data.getValue().contextLength()));
        context.setCellFactory(ignored -> hubCell(length ->
            length.longValue() > 0 ? Long.toString(length.longValue()) : "—"));
        // Numeric, not a preformatted string: the column sorts by actual age, and a repository
        // whose creation date the Hub withheld sorts as -1 rather than between two real ages.
        TableColumn<HuggingFaceModel, Number> age = new TableColumn<>(I18n.get("ai.local.models.column.age"));
        age.setCellValueFactory(data -> new SimpleLongProperty(data.getValue().ageInDays(Instant.now())));
        age.setCellFactory(ignored -> hubCell(days -> formatAgeInDays(days.longValue())));
        TableColumn<HuggingFaceModel, HuggingFaceHardwareEstimate.Suitability> fit =
            new TableColumn<>(I18n.get("ai.local.models.column.hardware"));
        fit.setCellValueFactory(data -> new SimpleObjectProperty<>(HuggingFaceHardwareEstimator
            .estimate(displayQuantizationBytes(data.getValue()), detectedMemory()).suitability()));
        fit.setCellFactory(ignored -> hubCell(suitability ->
            I18n.get("ai.local.models.hardware." + suitability.name().toLowerCase(Locale.ROOT))));
        model.setMinWidth(235);
        quants.setMinWidth(150);
        age.setMaxWidth(110);
        hubTable.getColumns().add(model);
        if (MlxPlatform.isSupported()) {
            hubTable.getColumns().add(format);
        }
        hubTable.getColumns().addAll(List.of(architecture, quants, license, size, context, age, fit));
    }

    /** Which repository formats the Hugging Face search fetches. */
    enum HubFormatFilter {
        ALL(EnumSet.allOf(HuggingFaceModelFormat.class)),
        GGUF(EnumSet.of(HuggingFaceModelFormat.GGUF)),
        MLX(EnumSet.of(HuggingFaceModelFormat.MLX));

        private final Set<HuggingFaceModelFormat> formats;

        HubFormatFilter(Set<HuggingFaceModelFormat> formats) {
            this.formats = formats;
        }

        Set<HuggingFaceModelFormat> formats() {
            return formats;
        }
    }

    /** Cell that shows the per-row loading hint while its repository details are being fetched. */
    private <T> TableCell<HuggingFaceModel, T> hubCell(Function<T, String> format) {
        Tooltip tooltip = new Tooltip();
        tooltip.setWrapText(true);
        tooltip.setMaxWidth(520);
        TableCell<HuggingFaceModel, T> cell = new TableCell<>() {
            @Override
            protected void updateItem(T value, boolean empty) {
                super.updateItem(value, empty);
                if (empty || value == null) {
                    setText(null);
                    refreshOverflowTooltip(this, tooltip);
                    return;
                }
                HuggingFaceModel row = getTableRow() != null ? getTableRow().getItem() : null;
                setText(row != null && hubDetailsLoading.contains(hubModelKey(row))
                    ? I18n.get("ai.local.models.details.loading")
                    : format.apply(value));
                refreshOverflowTooltip(this, tooltip);
            }
        };
        cell.widthProperty().addListener((obs, old, width) -> refreshOverflowTooltip(cell, tooltip));
        return cell;
    }

    /**
     * A repository earns a row only when its metadata proves it fits this machine: at least one
     * quantization with a known size that the detected RAM can hold. Rows without any usable size
     * stay hidden — background detail loads reveal them as soon as their sizes arrive.
     */
    private boolean isUsableOnThisMachine(HuggingFaceModel model) {
        return usableOnThisMachine(model, detectedMemory());
    }

    static boolean usableOnThisMachine(HuggingFaceModel model, long availableMemoryBytes) {
        long smallest = model.smallestQuantizationBytes();
        if (smallest <= 0) {
            return false;
        }
        return HuggingFaceHardwareEstimator.estimate(smallest, availableMemoryBytes).suitability()
            != HuggingFaceHardwareEstimate.Suitability.TOO_LARGE;
    }

    private void searchHub() {
        if (hubDownloadPreparing) {
            return;
        }
        hubSearchGeneration++;
        hubNextPages.clear();
        hubModels.clear();
        loadHubPage(false);
    }

    private Set<HuggingFaceModelFormat> enabledHubFormats() {
        if (!MlxPlatform.isSupported() || hubFormat.getValue() == null) {
            return EnumSet.of(HuggingFaceModelFormat.GGUF);
        }
        return hubFormat.getValue().formats();
    }

    private record HubPage(HuggingFaceModelFormat format, HuggingFaceClient.SearchPage page) {
    }

    private void loadHubPage(boolean continuation) {
        long generation = hubSearchGeneration;
        Set<HuggingFaceModelFormat> formats = enabledHubFormats();
        if (continuation && formats.stream().allMatch(format -> hubNextPages.get(format) == null)) {
            return;
        }
        hubSearchFailed = false;
        status.setText(I18n.get("ai.local.models.search.running"));
        hubTable.setDisable(true);
        loadMoreHubResults.setDisable(true);
        HuggingFaceClient client = new HuggingFaceClient(tokenProvider());
        String query = hubQuery.getText();
        List<CompletableFuture<HubPage>> requests = new ArrayList<>();
        for (HuggingFaceModelFormat format : formats) {
            URI next = continuation ? hubNextPages.get(format) : null;
            if (continuation && next == null) {
                continue;
            }
            requests.add(CompletableFuture.supplyAsync(() -> {
                try {
                    HuggingFaceClient.SearchPage page = next != null
                        ? client.continueGgufModelSearch(next)
                        : format == HuggingFaceModelFormat.MLX
                            ? client.searchMlxModelsPage(query, 50)
                            : client.searchGgufModelsPage(query, 50);
                    return new HubPage(format, page);
                } catch (Exception error) {
                    throw new CompletionException(error);
                }
            }));
        }
        CompletableFuture.allOf(requests.toArray(CompletableFuture[]::new))
            .handle((ignored, ignoredError) -> null)
            .thenRun(() -> Platform.runLater(() -> {
                if (generation != hubSearchGeneration) {
                    return;
                }
                hubTable.setDisable(false);
                Throwable failure = null;
                LinkedHashMap<String, HuggingFaceModel> merged = new LinkedHashMap<>();
                hubModels.forEach(model -> merged.put(model.id(), model));
                for (CompletableFuture<HubPage> request : requests) {
                    if (request.isCompletedExceptionally()) {
                        failure = request.exceptionNow();
                        continue;
                    }
                    HubPage result = request.resultNow();
                    result.page().models().forEach(model -> merged.putIfAbsent(model.id(), model));
                    hubNextPages.put(result.format(), result.page().nextPage().orElse(null));
                }
                hubModels.setAll(merged.values());
                loadMoreHubResults.setDisable(
                    formats.stream().allMatch(format -> hubNextPages.get(format) == null));
                if (failure != null) {
                    hubSearchFailed = true;
                    status.setText(I18n.get("ai.local.models.search.failed") + ": " + message(rootCause(failure)));
                } else {
                    updateHubResultCount();
                }
                if (!continuation && !sortedHubModels.isEmpty()) {
                    hubTable.getSelectionModel().selectFirst();
                }
                prefetchHubDetails(generation);
            }));
    }

    /**
     * The lightweight search listing omits per-file sizes for most multi-quantization
     * repositories, but the usability filter needs sizes to decide. Fetch the missing repository
     * details in the background with bounded parallelism; each resolved row either appears in the
     * table (fits this machine) or stays hidden. Repositories whose details are already cached
     * must still be queued: a new search (e.g. after switching the format filter) starts from
     * fresh size-less rows, and only the completed cached future re-applies the known details —
     * skipping them would hide previously visible repositories forever.
     */
    private void prefetchHubDetails(long generation) {
        Deque<HuggingFaceModel> queue = hubModels.stream()
            .filter(model -> model.smallestQuantizationBytes() <= 0)
            .collect(Collectors.toCollection(ArrayDeque::new));
        for (int worker = 0; worker < HUB_PREFETCH_PARALLELISM && !queue.isEmpty(); worker++) {
            prefetchNextHubDetail(queue, generation);
        }
    }

    /** Runs on the FX thread only; the queue is drained one head per free worker slot. */
    private void prefetchNextHubDetail(Deque<HuggingFaceModel> queue, long generation) {
        if (closed || generation != hubSearchGeneration) {
            return;
        }
        HuggingFaceModel next = queue.poll();
        if (next == null) {
            updateHubResultCount();
            return;
        }
        String key = hubModelKey(next);
        CompletableFuture<HuggingFaceModel> request = hubDetailsFuture(next);
        request.whenComplete((detailed, error) -> Platform.runLater(() -> {
            hubDetailsLoading.remove(key);
            // A stale completion from a superseded search must not touch rows or the status line.
            if (closed || generation != hubSearchGeneration) {
                hubDetailRequests.remove(key, request);
                return;
            }
            if (error != null) {
                hubDetailRequests.remove(key, request);
            } else {
                applyHubDetails(next, detailed, generation, null);
            }
            updateHubResultCount();
            prefetchNextHubDetail(queue, generation);
        }));
    }

    private void updateHubResultCount() {
        // A partial page failure stays visible; the count would silently swallow it.
        if (hubSearchFailed) {
            return;
        }
        int visible = visibleHubModels.size();
        int hidden = hubModels.size() - visible;
        status.setText(hidden > 0 && workspace != null && workspace.sizeFilterActive
            ? I18n.get("ai.local.models.search.results", visible) : hidden > 0
            ? I18n.get("ai.local.models.search.filtered", visible, hidden)
            : I18n.get("ai.local.models.search.results", visible));
    }

    private void updateHubQuantizations(HuggingFaceModel model, String preferred) {
        List<String> values = model != null
            ? model.quantizations().stream().sorted(Comparator.naturalOrder()).toList()
            : List.of();
        quantization.getItems().setAll(values);
        quantization.setValue(preferredQuantization(model, preferred));
    }

    private void loadSelectedHubDetails(HuggingFaceModel summary) {
        if (summary == null || !sameHubModel(summary, hubTable.getSelectionModel().getSelectedItem())) {
            return;
        }
        String selectedQuantization = quantization.getValue();
        if (selectedQuantization == null || summary.hasExactFileSizes(selectedQuantization)) {
            return;
        }
        long generation = hubSearchGeneration;
        String key = hubModelKey(summary);
        CompletableFuture<HuggingFaceModel> request = hubDetailsFuture(summary);
        hubTable.refresh();
        request.whenComplete((detailed, error) -> Platform.runLater(() -> {
            hubDetailsLoading.remove(key);
            if (error != null) {
                hubDetailRequests.remove(key, request);
                if (generation == hubSearchGeneration
                    && sameHubModel(summary, hubTable.getSelectionModel().getSelectedItem())) {
                    status.setText(I18n.get("ai.local.models.details.failed", summary.id(),
                        message(rootCause(error))));
                }
                hubTable.refresh();
                return;
            }
            applyHubDetails(summary, detailed, generation, selectedQuantization);
        }));
    }

    private CompletableFuture<HuggingFaceModel> hubDetailsFuture(HuggingFaceModel summary) {
        String key = hubModelKey(summary);
        return hubDetailRequests.computeIfAbsent(key, ignored -> {
            hubDetailsLoading.add(key);
            return CompletableFuture.supplyAsync(() -> {
                try {
                    HuggingFaceClient client = new HuggingFaceClient(tokenProvider());
                    return summary.hasPinnedRevision()
                        ? client.getModel(summary.id(), summary.revision())
                        : client.getModel(summary.id());
                } catch (Exception error) {
                    throw new CompletionException(error);
                }
            });
        });
    }

    private void applyHubDetails(
        HuggingFaceModel summary,
        HuggingFaceModel detailed,
        long generation,
        String preferredQuantization
    ) {
        if (generation != hubSearchGeneration || detailed == null || !sameHubModel(summary, detailed)) {
            return;
        }
        int index = -1;
        for (int candidate = 0; candidate < hubModels.size(); candidate++) {
            if (sameHubModel(summary, hubModels.get(candidate))) {
                index = candidate;
                break;
            }
        }
        if (index < 0) {
            return;
        }
        boolean selected = sameHubModel(summary, hubTable.getSelectionModel().getSelectedItem());
        String quantizationToKeep = selected && quantization.getValue() != null
            ? quantization.getValue()
            : preferredQuantization;
        hubModels.set(index, detailed);
        if (selected) {
            // Select by item, not by index: the table shows a filtered and sorted view whose row
            // positions do not match the source list.
            hubTable.getSelectionModel().select(detailed);
            updateHubQuantizations(detailed, quantizationToKeep);
        }
        hubTable.refresh();
    }

    private void downloadSelected() {
        HuggingFaceModel selected = hubTable.getSelectionModel().getSelectedItem();
        String selectedQuantization = quantization.getValue();
        if (selected == null || selectedQuantization == null) {
            show(Alert.AlertType.WARNING, I18n.get("ai.local.models.download.select"));
            return;
        }
        if (hubDownloadPreparing || hubTable.isDisabled()) {
            return;
        }
        hubDownloadPreparing = true;
        downloadModel.setDisable(true);
        hubTable.setDisable(true);
        quantization.setDisable(true);
        status.setText(I18n.get("ai.local.models.search.running"));
        long generation = hubSearchGeneration;
        CompletableFuture<HuggingFaceModel> details = hasVerifiedDownloadMetadata(selected, selectedQuantization)
            ? CompletableFuture.completedFuture(selected)
            : hubDetailsFuture(selected);
        details.whenComplete((detailed, error) -> Platform.runLater(() -> {
            if (closed || generation != hubSearchGeneration) {
                return;
            }
            hubDownloadPreparing = false;
            downloadModel.setDisable(false);
            hubDetailsLoading.remove(hubModelKey(selected));
            hubTable.setDisable(false);
            quantization.setDisable(false);
            if (error != null) {
                hubDetailRequests.remove(hubModelKey(selected), details);
                status.setText(I18n.get("ai.local.models.search.failed") + ": " + message(rootCause(error)));
                hubTable.refresh();
                return;
            }
            applyHubDetails(selected, detailed, generation, selectedQuantization);
            beginVerifiedDownload(detailed, selectedQuantization);
        }));
    }

    private void beginVerifiedDownload(HuggingFaceModel selected, String selectedQuantization) {
        if (closed) {
            return;
        }
        if (!selected.hasPinnedRevision()) {
            show(Alert.AlertType.ERROR, I18n.get("ai.local.models.download.unpinned"));
            return;
        }
        long downloadBytes = selected.bytesForQuantization(selectedQuantization);
        if (downloadBytes <= 0 || !hasVerifiedDownloadMetadata(selected, selectedQuantization)) {
            show(Alert.AlertType.ERROR, I18n.get("ai.local.models.download.metadataMissing"));
            return;
        }
        if (selected.license() == null || selected.license().isBlank()) {
            if (!confirm(I18n.get("ai.local.models.license.unknown"))) {
                return;
            }
        } else if (!confirm(I18n.get("ai.local.models.license.confirm", selected.license(),
            formatBytes(downloadBytes)))) {
            return;
        }
        if (selected.format() == HuggingFaceModelFormat.MLX) {
            // The MLX runtime package cannot be auto-installed yet; a missing runtime only blocks
            // starting the model, so the verified download may proceed after an explicit choice.
            if (mlxRuntimeLocator.locateActive().isEmpty()
                && !confirm(I18n.get("ai.local.models.mlx.runtime.confirmDownload"))) {
                return;
            }
            startVerifiedDownload(selected, selectedQuantization);
            return;
        }
        ensureRuntimeAvailable(() -> startVerifiedDownload(selected, selectedQuantization));
    }

    private void startVerifiedDownload(HuggingFaceModel selected, String selectedQuantization) {
        if (closed || !de.kortty.policy.PolicyManager.effective().modelDownloadsAllowed()) {
            return;
        }
        Transfer requested = new Transfer(selected, selectedQuantization);
        if (currentTransfer != null) {
            if (!sameTransfer(currentTransfer, requested) && waiting.stream().noneMatch(t -> sameTransfer(t, requested))) {
                waiting.add(requested);
            }
            workspace.show(Page.DOWNLOADS);
            return;
        }
        boolean mlxDownload = selected.format() == HuggingFaceModelFormat.MLX;
        Path target = (mlxDownload ? llmDirectory.resolve("mlx").resolve("models") : llmDirectory.resolve("models"))
            .resolve(safeId(selected.id() + "-" + selectedQuantization + "-" + selected.revision().substring(0, 12)));
        HuggingFaceDownloadPlan plan;
        try {
            plan = HuggingFaceDownloadPlan.forQuantization(selected, selectedQuantization, target);
        } catch (RuntimeException error) {
            show(Alert.AlertType.ERROR, message(error));
            return;
        }
        try {
            activeDownload = new HuggingFaceModelDownloader(tokenProvider()).downloadAsync(plan,
                this::queueDownloadProgress);
        } catch (RuntimeException error) {
            show(Alert.AlertType.ERROR, message(error));
            return;
        }
        currentTransfer = requested;
        prepareDownloadStatus(selected, selectedQuantization, plan.totalBytes());
        pauseDownload.setDisable(false);
        cancelDownload.setDisable(false);
        downloadPaused = false;
        activeDownload.completion().whenComplete((result, error) -> Platform.runLater(() -> {
            HuggingFaceDownloadProgress latest = pendingDownloadProgress.getAndSet(null);
            if (latest != null) {
                showDownloadProgress(latest);
            }
            pauseDownload.setDisable(true);
            cancelDownload.setDisable(true);
            downloadPaused = false;
            activeDownload = null;
            currentTransfer = null;
            if (closed) {
                return;
            }
            Platform.runLater(this::nextTransfer);
            if (error != null) {
                Throwable cause = rootCause(error);
                if (cause instanceof CancellationException) {
                    downloadFileDetails.setText(I18n.get("ai.local.models.download.cancelled"));
                    status.setText(I18n.get("ai.local.models.download.cancelled"));
                } else {
                    String failure = I18n.get("ai.local.models.download.failed") + ": " + message(cause);
                    downloadFileDetails.setText(failure);
                    status.setText(failure);
                }
                return;
            }
            try {
                if (mlxDownload) {
                    MlxModel model = registerDownloadedMlxModel(selected, selectedQuantization, target);
                    refresh();
                    modelsChanged.run();
                    runMlxFunctionTest(model);
                    return;
                }
                Path server = requireRuntimeExecutable();
                LlamaModel model = registerDownloadedModel(
                    selected, selectedQuantization, result, server, Set.of());
                refresh();
                modelsChanged.run();
                runFunctionTest(model);
            } catch (Exception registrationError) {
                status.setText(I18n.get("ai.local.models.download.registerFailed") + ": " + message(registrationError));
            }
        }));
    }

    private static boolean sameTransfer(Transfer a, Transfer b) {
        return a.model().id().equals(b.model().id()) && a.model().revision().equals(b.model().revision())
            && a.model().format() == b.model().format() && a.quantization().equals(b.quantization());
    }

    private void nextTransfer() {
        if (closed || currentTransfer != null) {
            return;
        }
        if (!de.kortty.policy.PolicyManager.effective().modelDownloadsAllowed()) {
            waiting.clear();
        }
        if (!waiting.isEmpty()) {
            Transfer next = waiting.removeFirst();
            startVerifiedDownload(next.model(), next.quantization());
            if (currentTransfer == null && !waiting.isEmpty()) {
                Platform.runLater(this::nextTransfer);
            }
        }
        workspace.transfers();
    }

    private MlxModel registerDownloadedMlxModel(
        HuggingFaceModel selected,
        String quantizationLabel,
        Path modelDirectory
    ) {
        // Re-downloading the same repository revision resolves to the same verified directory;
        // reuse its registration instead of accumulating duplicate rows over one directory.
        Path normalizedDirectory = modelDirectory.toAbsolutePath().normalize();
        Optional<MlxModel> existing = mlxRegistry.list().stream()
            .filter(model -> model.getModelDirectory().toAbsolutePath().normalize().equals(normalizedDirectory))
            .findFirst();
        if (existing.isPresent()) {
            return existing.get();
        }
        String id = uniqueMlxModelId(safeId(selected.id() + "-" + quantizationLabel));
        MlxModel model = new MlxModel(
            id,
            selected.id() + " " + quantizationLabel,
            modelDirectory,
            0,
            10,
            quantizationLabel)
            // Captured now or never: nothing on disk reveals when the model was released.
            .withPublishedAt(selected.createdAt());
        mlxRegistry.register(model);
        return model;
    }

    private String uniqueMlxModelId(String suggested) {
        String candidate = suggested;
        int suffix = 2;
        while (mlxRegistry.find(candidate).isPresent()) {
            candidate = suggested + "-" + suffix++;
        }
        return candidate;
    }

    /** The MLX function test needs the runtime; without it the model stays registered but idle. */
    private void runMlxFunctionTest(MlxModel model) {
        if (mlxRuntimeLocator.locateActive().isEmpty()) {
            status.setText(I18n.get("ai.local.models.mlx.runtime.missing"));
            return;
        }
        status.setText(I18n.get("ai.local.models.functionTest.running", model.getDisplayName()));
        CompletableFuture.runAsync(() -> {
            try {
                EmbeddedMlxAiService service = new EmbeddedMlxAiService(
                    model.getId(),
                    AiReasoningEffort.DISABLED,
                    null,
                    AiSkillPromptSupport.disabled(),
                    MlxRuntimeManager.getDefault());
                var reply = service.executePrompt(
                    "You are a concise assistant.",
                    "Reply with the single word OK.");
                if (reply == null || reply.content() == null || reply.content().isBlank()) {
                    throw new IllegalStateException("The MLX model returned an empty reply.");
                }
            } catch (Exception error) {
                throw new RuntimeException(error);
            }
        }).whenComplete((ignored, error) -> Platform.runLater(() -> {
            installedTable.refresh();
            if (error == null) {
                status.setText(I18n.get("ai.local.models.functionTest.passed", model.getDisplayName()));
            } else {
                status.setText(I18n.get("ai.local.models.functionTest.failed",
                    model.getDisplayName(), message(rootCause(error))));
            }
        }));
    }

    private void prepareDownloadStatus(
        HuggingFaceModel model,
        String selectedQuantization,
        long totalBytes
    ) {
        prepareDownloadStatus(model.id(), selectedQuantization, totalBytes);
    }

    void prepareDownloadStatus(String modelId, String selectedQuantization, long totalBytes) {
        pendingDownloadProgress.set(null);
        speedHistory.clear();
        downloadPaused = false;
        pauseDownload.setDisable(false);
        cancelDownload.setDisable(false);
        updatePauseButton(false);
        downloadModelDetails.setText(I18n.get(
            "ai.local.models.download.panel.model",
            modelId, selectedQuantization));
        downloadFileDetails.setText(I18n.get("ai.local.models.download.panel.preparing"));
        downloadProgress.setProgress(0);
        downloadAmountDetails.setText(I18n.get(
            "ai.local.models.download.panel.amount", formatBytes(0), formatBytes(totalBytes)));
        downloadTimingDetails.setText(I18n.get(
            "ai.local.models.download.panel.metrics", formatDuration(Duration.ZERO), "—", "—"));
        downloadStatusPanel.setVisible(true);
        workspace.transfers();
    }

    /** Runs the final assistant step against the actual local chat or embedding route. */
    private void runFunctionTest(LlamaModel model) {
        status.setText(I18n.get("ai.local.models.functionTest.running", model.getDisplayName()));
        CompletableFuture.runAsync(() -> {
            try {
                functionTest(model);
            } catch (Exception error) {
                throw new RuntimeException(error);
            }
        }).whenComplete((ignored, error) -> Platform.runLater(() -> {
            installedTable.refresh();
            if (error == null) {
                status.setText(I18n.get("ai.local.models.functionTest.passed", model.getDisplayName()));
            } else {
                status.setText(I18n.get("ai.local.models.functionTest.failed",
                    model.getDisplayName(), message(rootCause(error))));
            }
        }));
    }

    private LlamaModel registerDownloadedModel(
        HuggingFaceModel selected,
        String selectedQuantization,
        HuggingFaceDownloadResult result,
        Path server,
        Set<HuggingFaceModelCatalog.Role> roles
    ) {
        Path primary = result.files().stream().min(Comparator.comparing(Path::toString)).orElseThrow()
            .toAbsolutePath().normalize();
        LlamaModelPurpose expectedPurpose = purposeForRoles(roles);
        Optional<LlamaModel> existing = reusableModelForPurpose(
            registry.list(), primary, expectedPurpose);
        if (existing.isPresent()) {
            return existing.get();
        }
        // A GGUF downloaded earlier through the generic browser may have a CHAT registry entry.
        // Reuse the verified weight file, but create a purpose-specific EMBEDDING entry instead of
        // testing the wrong endpoint or mutating profiles that still rely on the chat entry.
        LlamaModel model = new LlamaModel(
            uniqueModelId(safeId(selected.id() + "-" + selectedQuantization)),
            selected.id() + " " + selectedQuantization,
            primary,
            server,
            LlamaBackend.AUTO,
            expectedPurpose,
            expectedPurpose == LlamaModelPurpose.EMBEDDING
                ? LlamaModel.DEFAULT_EMBEDDING_CONTEXT_SIZE
                : LlamaModel.DEFAULT_CONTEXT_SIZE,
            LlamaModel.AUTO_THREADS,
            LlamaModel.AUTO_GPU_LAYERS,
            LlamaModel.DEFAULT_IDLE_TIMEOUT_MINUTES);
        registry.register(model);
        return model;
    }

    static LlamaModelPurpose purposeForRoles(Set<HuggingFaceModelCatalog.Role> roles) {
        boolean embeddingOnly = roles != null
            && roles.contains(HuggingFaceModelCatalog.Role.EMBEDDING)
            && !roles.contains(HuggingFaceModelCatalog.Role.TEXT)
            && !roles.contains(HuggingFaceModelCatalog.Role.CODING);
        return embeddingOnly ? LlamaModelPurpose.EMBEDDING : LlamaModelPurpose.CHAT;
    }

    static Optional<LlamaModel> reusableModelForPurpose(
        List<LlamaModel> models,
        Path modelPath,
        LlamaModelPurpose purpose
    ) {
        Path normalized = modelPath.toAbsolutePath().normalize();
        return (models != null ? models : List.<LlamaModel>of()).stream()
            .filter(value -> value.getModelPath().toAbsolutePath().normalize().equals(normalized))
            .filter(value -> value.getPurpose() == purpose)
            .findFirst();
    }

    static String preferredQuantization(HuggingFaceModel model, String preferred) {
        if (model == null || model.quantizations().isEmpty()) {
            return null;
        }
        if (preferred != null && model.quantizations().contains(preferred)) {
            return preferred;
        }
        return model.quantizations().contains("Q4_K_M")
            ? "Q4_K_M"
            : model.quantizations().stream().sorted().findFirst().orElse(null);
    }

    static boolean sameHubModel(HuggingFaceModel first, HuggingFaceModel second) {
        if (first == null || second == null || !first.id().equals(second.id())) {
            return false;
        }
        return java.util.Objects.equals(first.revision(), second.revision());
    }

    static boolean hasVerifiedDownloadMetadata(HuggingFaceModel model, String quantization) {
        if (model == null || !model.hasPinnedRevision()) {
            return false;
        }
        List<HuggingFaceModelFile> files = model.filesForQuantization(quantization);
        return !files.isEmpty()
            && files.stream().allMatch(HuggingFaceModelFile::downloadableAndVerifiable);
    }

    private static String hubModelKey(HuggingFaceModel model) {
        if (model == null) {
            return "";
        }
        return model.id() + "\n" + (model.revision() != null ? model.revision() : "<head>");
    }

    private long displayQuantizationBytes(HuggingFaceModel model) {
        if (model == null || model.quantizations().isEmpty()) {
            return -1;
        }
        String selected = model.equals(hubTable.getSelectionModel().getSelectedItem())
            ? quantization.getValue()
            : null;
        if (selected == null || !model.quantizations().contains(selected)) {
            selected = model.quantizations().contains("Q4_K_M")
                ? "Q4_K_M"
                : model.quantizations().stream().sorted().findFirst().orElse(null);
        }
        return model.bytesForQuantization(selected);
    }

    private void functionTest(LlamaModel model) throws Exception {
        if (model.getPurpose() == LlamaModelPurpose.EMBEDDING) {
            int dimensions = GgufMetadataReader.embeddingDimensions(model.getModelPath())
                .orElseThrow(() -> new IOException("GGUF embedding dimensions are unavailable."));
            new EmbeddedLlamaEmbeddingService(model.getId(), dimensions)
                .embedQuery("korTTY local embedding function test", CancellationToken.NONE);
        } else {
            new EmbeddedLlamaAiService(
                model.getId(),
                AiReasoningEffort.DISABLED,
                null,
                AiSkillPromptSupport.disabled())
                .executePrompt(
                    "Answer with a single short word.",
                    "Confirm that the local model is ready.");
        }
    }

    private void queueDownloadProgress(HuggingFaceDownloadProgress progress) {
        if (closed) {
            return;
        }
        pendingDownloadProgress.set(progress);
        scheduleDownloadProgressUpdate();
    }

    private void scheduleDownloadProgressUpdate() {
        if (!downloadProgressUpdateScheduled.compareAndSet(false, true)) {
            return;
        }
        CompletableFuture.delayedExecutor(125, TimeUnit.MILLISECONDS).execute(() -> {
            if (closed) {
                downloadProgressUpdateScheduled.set(false);
                pendingDownloadProgress.set(null);
                return;
            }
            try {
                Platform.runLater(() -> {
                    downloadProgressUpdateScheduled.set(false);
                    HuggingFaceDownloadProgress latest = pendingDownloadProgress.getAndSet(null);
                    if (latest != null) {
                        showDownloadProgress(latest);
                    }
                    if (pendingDownloadProgress.get() != null) {
                        scheduleDownloadProgressUpdate();
                    }
                });
            } catch (IllegalStateException ignored) {
                downloadProgressUpdateScheduled.set(false);
                pendingDownloadProgress.set(null);
            }
        });
    }

    void showDownloadProgress(HuggingFaceDownloadProgress progress) {
        downloadStatusPanel.setVisible(true);
        downloadProgress.setProgress(progress.fraction());
        speedHistory.add(progress.bytesPerSecond());
        String phase = I18n.get("ai.local.models.download.phase."
            + progress.phase().name().toLowerCase(Locale.ROOT));
        String speed = formatTransferRate(progress.bytesPerSecond());
        String elapsed = progress.elapsed() != null ? formatDuration(progress.elapsed()) : "—";
        String eta = progress.estimatedRemaining() != null ? formatDuration(progress.estimatedRemaining()) : "—";
        String file = progress.file() != null && !progress.file().isBlank() ? progress.file() : "—";
        downloadFileDetails.setText(I18n.get(
            "ai.local.models.download.panel.file",
            phase, file, progress.fileIndex(), progress.fileCount()));
        downloadAmountDetails.setText(I18n.get(
            "ai.local.models.download.panel.amount",
            formatBytes(progress.downloadedBytes()), formatBytes(progress.totalBytes())));
        downloadTimingDetails.setText(I18n.get(
            "ai.local.models.download.panel.metrics", elapsed, speed, eta));
        if (progress.phase() == HuggingFaceDownloadProgress.Phase.PAUSED) {
            downloadPaused = true;
            updatePauseButton(true);
        } else if (progress.phase() == HuggingFaceDownloadProgress.Phase.DOWNLOADING) {
            downloadPaused = false;
            updatePauseButton(false);
        }
    }

    private void togglePause() {
        if (activeDownload == null) {
            return;
        }
        downloadPaused = !downloadPaused;
        if (downloadPaused) {
            activeDownload.pause();
        } else {
            activeDownload.resume();
        }
        updatePauseButton(downloadPaused);
    }

    /** Keeps the pause button's label and glyph in lockstep with the paused state. */
    private void updatePauseButton(boolean paused) {
        pauseDownload.setText(I18n.get(paused ? "ai.local.models.resume" : "ai.local.models.pause"));
        ButtonIcons.apply(pauseDownload, paused ? ButtonIcons.PLAY : ButtonIcons.PAUSE);
    }

    private void cancelDownload() {
        if (activeDownload != null && confirm(I18n.get("ai.local.models.cancel.confirm"))) {
            activeDownload.cancel();
        }
    }

    private void importGguf() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(I18n.get("ai.local.models.import"));
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(
            I18n.get("ai.local.models.ggufFiles"), "*.gguf", "*.GGUF"));
        List<java.io.File> selected = chooser.showOpenMultipleDialog(owner);
        if (selected == null || selected.isEmpty()) {
            return;
        }
        ChoiceDialog<String> mode = new ChoiceDialog<>(I18n.get("ai.local.models.import.copy"),
            I18n.get("ai.local.models.import.copy"), I18n.get("ai.local.models.import.reference"));
        mode.initOwner(owner);
        DialogThemeHelper.applyTheme(mode);
        mode.setTitle(I18n.get("ai.local.models.import"));
        mode.setHeaderText(I18n.get("ai.local.models.import.mode"));
        Optional<String> choice = mode.showAndWait();
        if (choice.isEmpty()) {
            return;
        }
        boolean managedCopy = choice.get().equals(I18n.get("ai.local.models.import.copy"));
        ensureRuntimeAvailable(() -> completeImport(selected, managedCopy));
    }

    private void completeImport(List<java.io.File> selected, boolean managedCopy) {
        List<java.io.File> files = List.copyOf(selected);
        status.setText(I18n.get("ai.local.models.import.preparing", files.size()));
        CompletableFuture.supplyAsync(() -> {
            List<PreparedImport> prepared = new ArrayList<>();
            try {
                Path server = requireRuntimeExecutable();
                for (java.io.File file : files) {
                    Path source = file.toPath().toRealPath();
                    Path modelPath = managedCopy ? copyIntoManagedStorage(source) : source;
                    prepared.add(new PreparedImport(
                        modelPath,
                        stripGguf(modelPath.getFileName().toString()),
                        server,
                        managedCopy));
                }
                return List.copyOf(prepared);
            } catch (Exception error) {
                if (managedCopy) {
                    cleanupPreparedImports(prepared);
                }
                throw new CompletionException(error);
            }
        }).whenComplete((prepared, error) -> Platform.runLater(() -> {
            if (error != null) {
                String detail = message(rootCause(error));
                status.setText(I18n.get("ai.local.models.import.failed", detail));
                show(Alert.AlertType.ERROR, detail);
                return;
            }
            int registered = 0;
            try {
                for (PreparedImport item : prepared) {
                    LlamaModel model = editModel(new LlamaModel(
                        uniqueModelId(safeId(item.baseName())),
                        item.baseName(),
                        item.modelPath(),
                        item.server()));
                    if (model != null) {
                        registry.register(model);
                        registered++;
                    }
                }
                refresh();
                modelsChanged.run();
                status.setText(I18n.get("ai.local.models.import.complete", registered));
            } catch (RuntimeException registrationError) {
                status.setText(I18n.get("ai.local.models.import.failed", message(registrationError)));
                show(Alert.AlertType.ERROR, message(registrationError));
            }
        }));
    }

    private static void cleanupPreparedImports(List<PreparedImport> prepared) {
        for (PreparedImport item : prepared) {
            if (!item.managedCopy()) {
                continue;
            }
            try {
                Files.deleteIfExists(item.modelPath());
                Files.deleteIfExists(item.modelPath().getParent());
            } catch (IOException ignored) {
                // A verified orphaned copy is harmless and can be imported or removed manually later.
            }
        }
    }

    private record PreparedImport(Path modelPath, String baseName, Path server, boolean managedCopy) {
    }

    /** The installed-model id marked as the default/start model, or {@code null} when none is set. */
    private String defaultLocalModelId() {
        GlobalSettings settings = app != null && app.getGlobalSettingsManager() != null
            ? app.getGlobalSettingsManager().getSettings()
            : null;
        return settings != null ? settings.getDefaultLocalModelId() : null;
    }

    private boolean isDefaultModel(InstalledModel model) {
        return isDefaultModel(model, defaultLocalModelId());
    }

    /** True when {@code model} is the installed model marked as default. */
    static boolean isDefaultModel(InstalledModel model, String defaultModelId) {
        return model != null && defaultModelId != null && defaultModelId.equals(model.id());
    }

    /** The name-column label: the default model is prefixed with a star so it is visible at a glance. */
    static String installedDisplayLabel(InstalledModel model, String defaultModelId) {
        if (model == null) {
            return "";
        }
        return isDefaultModel(model, defaultModelId) ? "★ " + model.displayName() : model.displayName();
    }

    private void markSelectedAsDefault() {
        InstalledModel selected = installedTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            show(Alert.AlertType.INFORMATION, I18n.get("ai.local.models.setDefault.none"));
            return;
        }
        persistDefaultLocalModelId(selected.id());
    }

    private void clearDefaultModel() {
        persistDefaultLocalModelId(null);
    }

    private void persistDefaultLocalModelId(String modelId) {
        GlobalSettings settings = app != null && app.getGlobalSettingsManager() != null
            ? app.getGlobalSettingsManager().getSettings()
            : null;
        if (settings == null) {
            return;
        }
        settings.setDefaultLocalModelId(modelId);
        try {
            app.getGlobalSettingsManager().save();
        } catch (Exception error) {
            show(Alert.AlertType.ERROR, message(error));
            return;
        }
        installedTable.refresh();
        workspace.reload();
    }

    private static Instant publication(String date) {
        try {
            return date == null || date.isBlank() ? null : Instant.parse(date);
        } catch (java.time.format.DateTimeParseException invalid) {
            return null;
        }
    }

    private void configureSelected() {
        InstalledModel selected = installedTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        if (selected.isMlx()) {
            configureMlxModel(selected.mlx());
            return;
        }
        saveLlama(selected, editModel(selected.llama()));
    }

    private void saveLlama(InstalledModel selected, LlamaModel edited) {
        if (edited != null) {
            try {
                if (!LlamaRuntimeManager.getDefault().stop(selected.id())) {
                    throw new IllegalStateException(
                        I18n.get("ai.local.models.configure.busy", selected.displayName()));
                }
                registry.register(edited.withPublishedAt(publication(selected.llama().getPublishedAt())));
                refresh();
                modelsChanged.run();
            } catch (RuntimeException error) {
                show(Alert.AlertType.ERROR, message(error));
                return;
            }
            // A GPU backend on the model alone changes nothing while the CPU package is active:
            // offer the matching package right away instead of letting the model run on the CPU.
            // Asked on every save while the mismatch lasts, so re-saving is how to get the offer back.
            runtimeCoordinator.activeInstallation().ifPresent(active -> offerMatchingRuntime(
                active, List.of(edited), null, "ai.local.models.runtime.backend.mismatch.saved"));
        }
    }

    private void configureMlxModel(MlxModel original) {
        Dialog<MlxModel> dialog = new Dialog<>();
        dialog.initOwner(owner);
        DialogThemeHelper.applyTheme(dialog);
        dialog.setTitle(I18n.get("ai.local.models.configure"));
        dialog.setHeaderText(I18n.get("ai.local.models.configure.header"));
        ButtonType save = new ButtonType(I18n.get("settings.save"), ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(save, ButtonType.CANCEL);

        TextField name = new TextField(original.getDisplayName());
        CheckBox never = new CheckBox(I18n.get("ai.local.models.never"));
        never.setSelected(original.getIdleTimeoutMinutes() == 0);
        Spinner<Integer> idleMinutes = new Spinner<>(1, 1440,
            original.getIdleTimeoutMinutes() > 0 ? original.getIdleTimeoutMinutes() : 10);
        idleMinutes.setEditable(true);
        idleMinutes.disableProperty().bind(never.selectedProperty());

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(9);
        grid.setPadding(new Insets(8));
        int row = 0;
        grid.add(new Label(I18n.get("ai.local.models.column.name")), 0, row);
        grid.add(name, 1, row++);
        grid.add(new Label(I18n.get("ai.local.models.column.file")), 0, row);
        grid.add(new Label(original.getModelDirectory().toString()), 1, row++);
        grid.add(new Label(I18n.get("ai.local.models.column.backend")), 0, row);
        grid.add(new Label("MLX"), 1, row++);
        grid.add(new Label(I18n.get("ai.local.models.unloadAfter")), 0, row);
        grid.add(new HBox(8, idleMinutes, new Label(I18n.get("ai.local.models.minuteUnit")), never), 1, row);
        dialog.getDialogPane().setContent(grid);
        dialog.setResultConverter(button -> button == save ? new MlxModel(
            original.getId(), name.getText(), original.getModelDirectory(), original.getContextSize(),
            never.isSelected() ? 0 : idleMinutes.getValue(), original.getQuantizationLabel()) : null);
        saveMlx(original, dialog.showAndWait().orElse(null));
    }

    private void saveMlx(MlxModel original, MlxModel edited) {
        if (edited != null) {
            try {
                if (!MlxRuntimeManager.getDefault().stop(original.getId())) {
                    throw new IllegalStateException(
                        I18n.get("ai.local.models.configure.busy", original.getDisplayName()));
                }
                mlxRegistry.register(edited.withPublishedAt(publication(original.getPublishedAt())));
                refresh();
                modelsChanged.run();
            } catch (RuntimeException error) {
                show(Alert.AlertType.ERROR, message(error));
            }
        }
    }

    private LlamaModel editModel(LlamaModel original) {
        Dialog<LlamaModel> dialog = new Dialog<>();
        dialog.initOwner(owner);
        DialogThemeHelper.applyTheme(dialog);
        dialog.setTitle(I18n.get("ai.local.models.configure"));
        dialog.setHeaderText(I18n.get("ai.local.models.configure.header"));
        ButtonType save = new ButtonType(I18n.get("settings.save"), ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(save, ButtonType.CANCEL);

        TextField name = new TextField(original.getDisplayName());
        ComboBox<LlamaBackend> backend = new ComboBox<>(FXCollections.observableArrayList(LlamaBackend.values()));
        backend.setValue(original.getBackend());
        ComboBox<LlamaModelPurpose> purpose = new ComboBox<>(FXCollections.observableArrayList(LlamaModelPurpose.values()));
        purpose.setValue(original.getPurpose());
        Spinner<Integer> context = new Spinner<>(512, 2_097_152,
            original.getContextSize() > 0 ? original.getContextSize() : LlamaModel.DEFAULT_CONTEXT_SIZE, 512);
        context.setEditable(true);
        Spinner<Integer> threads = new Spinner<>(0, 1024, original.getThreadCount());
        threads.setEditable(true);
        Spinner<Integer> gpuLayers = new Spinner<>(-1, 10_000, original.getGpuLayers());
        gpuLayers.setEditable(true);
        CheckBox never = new CheckBox(I18n.get("ai.local.models.never"));
        never.setSelected(original.getIdleTimeoutMinutes() == 0);
        Spinner<Integer> idleMinutes = new Spinner<>(1, 1440,
            original.getIdleTimeoutMinutes() > 0 ? original.getIdleTimeoutMinutes() : 10);
        idleMinutes.setEditable(true);
        idleMinutes.disableProperty().bind(never.selectedProperty());

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(9);
        grid.setPadding(new Insets(8));
        int row = 0;
        grid.add(new Label(I18n.get("ai.local.models.column.name")), 0, row);
        grid.add(name, 1, row++);
        grid.add(new Label(I18n.get("ai.local.models.column.file")), 0, row);
        grid.add(new Label(original.getModelPath().toString()), 1, row++);
        grid.add(new Label(I18n.get("ai.local.models.column.backend")), 0, row);
        grid.add(backend, 1, row++);
        grid.add(new Label(I18n.get("ai.local.models.column.purpose")), 0, row);
        grid.add(purpose, 1, row++);
        grid.add(new Label(I18n.get("ai.local.models.context")), 0, row);
        grid.add(context, 1, row++);
        grid.add(new Label(I18n.get("ai.local.models.threads")), 0, row);
        grid.add(threads, 1, row++);
        grid.add(new Label(I18n.get("ai.local.models.gpuLayers")), 0, row);
        grid.add(gpuLayers, 1, row++);
        grid.add(new Label(I18n.get("ai.local.models.unloadAfter")), 0, row);
        grid.add(new HBox(8, idleMinutes, new Label(I18n.get("ai.local.models.minuteUnit")), never), 1, row);
        dialog.getDialogPane().setContent(grid);
        dialog.setResultConverter(button -> button == save ? new LlamaModel(
            original.getId(), name.getText(), original.getModelPath(), original.getServerExecutable(),
            backend.getValue(), purpose.getValue(), context.getValue(), threads.getValue(), gpuLayers.getValue(),
            never.isSelected() ? 0 : idleMinutes.getValue()) : null);
        return dialog.showAndWait().orElse(null);
    }

    private void startSelected() {
        List<InstalledModel> selectedRows = List.copyOf(installedTable.getSelectionModel().getSelectedItems());
        List<MlxModel> selectedMlx = selectedRows.stream()
            .filter(InstalledModel::isMlx).map(InstalledModel::mlx).toList();
        if (!selectedMlx.isEmpty()) {
            startMlxModels(selectedMlx);
        }
        List<LlamaModel> selected = selectedRows.stream()
            .filter(row -> !row.isMlx()).map(InstalledModel::llama).toList();
        if (selected.isEmpty()) {
            return;
        }
        List<String> selectedIds = selected.stream().map(LlamaModel::getId).toList();
        Optional<LlamaRuntimeInstallation> activeRuntime = runtimeCoordinator.activeInstallation();
        if (activeRuntime.isEmpty()) {
            if (confirm(I18n.get("ai.local.models.runtime.required.confirm"))) {
                installRuntime(preferredRuntimeBackend(), () -> startModels(selectedIds));
            }
            return;
        }
        if (!offerMatchingRuntime(activeRuntime.get(), selected, () -> startModels(selectedIds),
                "ai.local.models.runtime.backend.mismatch")) {
            startModels(selectedIds);
        }
    }

    /**
     * When the models ask for a GPU backend the active runtime package was not built for, asks to
     * install the matching package and runs {@code continuation} once it is active.
     *
     * @return {@code false} when the runtime already fits, so the caller goes on itself; {@code true}
     *         when the mismatch was handled (switch started, declined, or the models conflict)
     */
    private boolean offerMatchingRuntime(
        LlamaRuntimeInstallation activeRuntime,
        List<LlamaModel> models,
        Runnable continuation,
        String questionKey
    ) {
        LlamaBackend activeBackend = activeRuntime.descriptor().backend();
        LlamaRuntimeBackendCompatibility.Result compatibility =
            LlamaRuntimeBackendCompatibility.evaluate(activeBackend, models);
        if (compatibility.status()
            == LlamaRuntimeBackendCompatibility.Status.CONFLICTING_MODEL_BACKENDS) {
            show(Alert.AlertType.ERROR, I18n.get("ai.local.models.runtime.backend.conflict"));
            return true;
        }
        if (compatibility.status()
            != LlamaRuntimeBackendCompatibility.Status.REQUIRES_DIFFERENT_RUNTIME) {
            return false;
        }
        LlamaBackend required = compatibility.requiredBackend();
        if (confirm(I18n.get(questionKey, backendLabel(required), backendLabel(activeBackend)))) {
            persistPreferredRuntimeBackend(required);
            installRuntime(required, continuation);
        } else {
            status.setText(I18n.get("ai.local.models.runtime.backend.mismatch.kept",
                backendLabel(required), backendLabel(activeBackend)));
        }
        return true;
    }

    private void startModels(List<String> selectedIds) {
        registry.reload();
        List<LlamaModel> selected = selectedIds.stream()
            .map(registry::find)
            .flatMap(Optional::stream)
            .toList();
        if (selected.isEmpty()) {
            status.setText(I18n.get("ai.local.models.start.failed"));
            return;
        }
        LlamaRuntimeManager manager = LlamaRuntimeManager.getDefault();
        LlamaMemoryEstimator.Estimate memory = new LlamaMemoryEstimator().estimate(
            selected, registry.list(), manager.statuses(), detectedMemory());
        if (memory.warningRecommended()) {
            int percent = (int) Math.min(999, Math.round(memory.systemMemoryFraction() * 100d));
            if (!confirm(I18n.get("ai.local.models.memory.warning",
                formatBytes(memory.estimatedRuntimeBytes()),
                formatBytes(memory.systemMemoryBytes()),
                percent,
                memory.runtimeCount()))) {
                status.setText(I18n.get("ai.local.models.memory.cancelled"));
                return;
            }
        }
        status.setText(I18n.get("ai.local.models.starting", selected.size()));
        CompletableFuture.allOf(selected.stream().map(model -> CompletableFuture.runAsync(() -> {
            try (LlamaRuntimeManager.RuntimeLease ignored = LlamaRuntimeManager.getDefault().acquire(model.getId())) {
                // Releasing after readiness starts the configured idle countdown without killing the sidecar.
            }
        })).toArray(CompletableFuture[]::new)).whenComplete((ignored, error) -> Platform.runLater(() -> {
            installedTable.refresh();
            status.setText(error == null
                ? I18n.get("ai.local.models.started", selected.size())
                : I18n.get("ai.local.models.start.failed") + ": " + message(rootCause(error)));
        }));
    }

    /** Warm-starts MLX sidecars; releasing the readiness lease begins the idle countdown. */
    private void startMlxModels(List<MlxModel> selected) {
        if (mlxRuntimeLocator.locateActive().isEmpty()) {
            show(Alert.AlertType.WARNING, I18n.get("ai.local.models.mlx.runtime.missing"));
            return;
        }
        status.setText(I18n.get("ai.local.models.starting", selected.size()));
        CompletableFuture.allOf(selected.stream().map(model -> CompletableFuture.runAsync(() -> {
            try (MlxRuntimeManager.RuntimeLease ignored = MlxRuntimeManager.getDefault().acquire(model.getId())) {
                // Releasing after readiness starts the configured idle countdown without killing the sidecar.
            }
        })).toArray(CompletableFuture[]::new)).whenComplete((ignored, error) -> Platform.runLater(() -> {
            installedTable.refresh();
            status.setText(error == null
                ? I18n.get("ai.local.models.started", selected.size())
                : I18n.get("ai.local.models.start.failed") + ": " + message(rootCause(error)));
        }));
    }

    private void stopSelected() {
        int stopped = 0;
        for (InstalledModel model : List.copyOf(installedTable.getSelectionModel().getSelectedItems())) {
            boolean result = model.isMlx()
                ? MlxRuntimeManager.getDefault().stop(model.id())
                : LlamaRuntimeManager.getDefault().stop(model.id());
            if (result) {
                stopped++;
            }
        }
        installedTable.refresh();
        status.setText(I18n.get("ai.local.models.stopped", stopped));
    }

    private void removeSelected() {
        List<InstalledModel> selected = List.copyOf(installedTable.getSelectionModel().getSelectedItems());
        if (selected.isEmpty() || !confirm(I18n.get("ai.local.models.remove.confirm", selected.size()))) {
            return;
        }
        try {
            for (InstalledModel model : selected) {
                boolean idle = model.isMlx()
                    ? MlxRuntimeManager.getDefault().stop(model.id())
                    : LlamaRuntimeManager.getDefault().stop(model.id());
                if (!idle) {
                    throw new IllegalStateException(I18n.get("ai.local.models.remove.busy", model.displayName()));
                }
                if (model.isMlx()) {
                    mlxRegistry.remove(model.id());
                } else {
                    registry.remove(model.id());
                }
            }
            refresh();
            modelsChanged.run();
        } catch (RuntimeException error) {
            show(Alert.AlertType.ERROR, message(error));
        }
    }

    void openSetupWizard() {
        if (isLocalAiSetupForbidden()) {
            return;
        }
        LocalAiSetupWizardDialog wizard = new LocalAiSetupWizardDialog(
            owner,
            detectedMemory(),
            setupWorkflow());
        wizard.showAndWait();
        refresh();
        modelsChanged.run();
    }

    /** The guided setup downloads a runtime and a model — both must be policy-allowed. */
    private static boolean isLocalAiSetupForbidden() {
        de.kortty.policy.EffectivePolicy policy = de.kortty.policy.PolicyManager.effective();
        return !policy.runtimeDownloadsAllowed() || !policy.modelDownloadsAllowed();
    }

    void openEmbeddingSetupWizard() {
        if (isLocalAiSetupForbidden()) {
            return;
        }
        LocalAiSetupWizardDialog wizard = new LocalAiSetupWizardDialog(
            owner,
            detectedMemory(),
            setupWorkflow(),
            HuggingFaceModelCatalog.Role.EMBEDDING);
        wizard.showAndWait();
        refresh();
        modelsChanged.run();
    }

    private LocalAiSetupWorkflow setupWorkflow() {
        return new LocalAiSetupWorkflow() {
            @Override
            public CompletableFuture<List<ModelDetails>> inspect(
                Map<HuggingFaceModelCatalog.Role, HuggingFaceModelCatalog.Recommendation> selections
            ) {
                return inspectSetupModels(selections);
            }

            @Override
            public Installation install(
                Map<HuggingFaceModelCatalog.Role, HuggingFaceModelCatalog.Recommendation> selections,
                List<ModelDetails> details,
                Consumer<Progress> progressListener
            ) {
                return new SetupInstallation(selections, details, progressListener);
            }
        };
    }

    private CompletableFuture<List<LocalAiSetupWorkflow.ModelDetails>> inspectSetupModels(
        Map<HuggingFaceModelCatalog.Role, HuggingFaceModelCatalog.Recommendation> selections
    ) {
        Map<HuggingFaceModelCatalog.Role, HuggingFaceModelCatalog.Recommendation> snapshot =
            selections != null ? Map.copyOf(selections) : Map.of();
        return CompletableFuture.supplyAsync(() -> {
            HuggingFaceClient client = new HuggingFaceClient(tokenProvider());
            List<LocalAiSetupWorkflow.ModelDetails> result = new ArrayList<>();
            for (HuggingFaceModelCatalog.Recommendation recommendation : uniqueRecommendations(snapshot)) {
                try {
                    HuggingFaceModel detailed = recommendation.fixedRevision().isPresent()
                        ? client.getModel(recommendation.modelId(), recommendation.fixedRevision().orElseThrow())
                        : client.getModel(recommendation.modelId());
                    if (!detailed.hasPinnedRevision()) {
                        throw new IOException(I18n.get("ai.local.models.download.unpinned"));
                    }
                    List<de.kortty.ai.huggingface.HuggingFaceModelFile> files =
                        detailed.filesForQuantization(recommendation.quantization());
                    if (files.isEmpty()) {
                        throw new IOException(I18n.get(
                            "ai.local.wizard.license.quantizationMissing",
                            recommendation.quantization(), recommendation.modelId()));
                    }
                    long bytes = 0;
                    for (de.kortty.ai.huggingface.HuggingFaceModelFile file : files) {
                        bytes = Math.addExact(bytes, file.size());
                    }
                    result.add(new LocalAiSetupWorkflow.ModelDetails(recommendation, detailed, bytes));
                } catch (Exception error) {
                    throw new CompletionException(error);
                }
            }
            return List.copyOf(result);
        });
    }

    private static List<HuggingFaceModelCatalog.Recommendation> uniqueRecommendations(
        Map<HuggingFaceModelCatalog.Role, HuggingFaceModelCatalog.Recommendation> selections
    ) {
        LinkedHashSet<HuggingFaceModelCatalog.Recommendation> unique = new LinkedHashSet<>();
        for (HuggingFaceModelCatalog.Role role : HuggingFaceModelCatalog.Role.values()) {
            HuggingFaceModelCatalog.Recommendation recommendation = selections.get(role);
            if (recommendation != null) {
                if (!recommendation.roles().contains(role)) {
                    throw new IllegalArgumentException("Recommendation does not support role " + role + ".");
                }
                unique.add(recommendation);
            }
        }
        return List.copyOf(unique);
    }

    private final class SetupInstallation implements LocalAiSetupWorkflow.Installation {

        private final Map<HuggingFaceModelCatalog.Role, HuggingFaceModelCatalog.Recommendation> selections;
        private final List<LocalAiSetupWorkflow.ModelDetails> details;
        private final Consumer<LocalAiSetupWorkflow.Progress> progressListener;
        private final AtomicBoolean cancelled = new AtomicBoolean();
        private final CompletableFuture<List<LlamaModel>> completion;
        private volatile HuggingFaceDownloadTask currentDownload;

        private SetupInstallation(
            Map<HuggingFaceModelCatalog.Role, HuggingFaceModelCatalog.Recommendation> selections,
            List<LocalAiSetupWorkflow.ModelDetails> details,
            Consumer<LocalAiSetupWorkflow.Progress> progressListener
        ) {
            this.selections = selections != null ? Map.copyOf(selections) : Map.of();
            this.details = details != null ? List.copyOf(details) : List.of();
            this.progressListener = progressListener != null ? progressListener : ignored -> { };
            validateInspectionMatchesSelections();
            this.completion = CompletableFuture.supplyAsync(this::run);
        }

        @Override
        public CompletableFuture<List<LlamaModel>> completion() {
            return completion;
        }

        @Override
        public void cancel() {
            cancelled.set(true);
            HuggingFaceDownloadTask download = currentDownload;
            if (download != null) {
                download.cancel();
            }
        }

        private List<LlamaModel> run() {
            try {
                checkCancelled();
                ensureSetupRuntime(details.size());
                Path server = requireRuntimeExecutable();
                Map<HuggingFaceModelCatalog.Recommendation, LlamaModel> installed = new LinkedHashMap<>();
                for (int index = 0; index < details.size(); index++) {
                    checkCancelled();
                    LocalAiSetupWorkflow.ModelDetails detail = details.get(index);
                    LlamaModel model = installAndTest(detail, server, index, details.size());
                    installed.put(detail.recommendation(), model);
                }
                checkCancelled();
                publish(LocalAiSetupWorkflow.Phase.SAVING_ROLES, null,
                    details.size(), details.size(), 0.99d, "");
                GlobalSettings settings = requireRoleSettings();
                for (Map.Entry<HuggingFaceModelCatalog.Recommendation, LlamaModel> entry : installed.entrySet()) {
                    assignRoles(settings, entry.getValue(), selectedRoles(entry.getKey()));
                }
                app.getGlobalSettingsManager().save();
                publish(LocalAiSetupWorkflow.Phase.COMPLETE, null,
                    details.size(), details.size(), 1d, "");
                return List.copyOf(new LinkedHashSet<>(installed.values()));
            } catch (CancellationException error) {
                throw error;
            } catch (Exception error) {
                throw new CompletionException(error);
            }
        }

        private void validateInspectionMatchesSelections() {
            List<HuggingFaceModelCatalog.Recommendation> expected = uniqueRecommendations(selections);
            List<HuggingFaceModelCatalog.Recommendation> actual = details.stream()
                .map(LocalAiSetupWorkflow.ModelDetails::recommendation).toList();
            if (!expected.equals(actual) || expected.isEmpty()) {
                throw new IllegalArgumentException("Verified model metadata no longer matches the wizard selection.");
            }
        }

        private void ensureSetupRuntime(int totalModels) throws IOException {
            if (findRuntimeExecutable().isPresent()) {
                return;
            }
            publish(LocalAiSetupWorkflow.Phase.RUNTIME, null, 0, totalModels, 0d, "");
            LlamaRuntimeUpdateCoordinator.Status runtime;
            try {
                runtime = runtimeCoordinator.installStable(preferredRuntimeBackend()).join();
            } catch (CompletionException error) {
                Throwable cause = rootCause(error);
                if (cause instanceof CancellationException cancellation) {
                    throw cancellation;
                }
                throw new IOException(message(cause), cause);
            }
            checkCancelled();
            if (runtime.state() != LlamaRuntimeUpdateCoordinator.State.READY
                && findRuntimeExecutable().isEmpty()) {
                String detail = runtime.detail() != null ? runtime.detail() : runtime.state().name();
                throw new IOException(I18n.get("ai.local.models.runtime.install.failed") + ": " + detail);
            }
        }

        private LlamaModel installAndTest(
            LocalAiSetupWorkflow.ModelDetails detail,
            Path server,
            int index,
            int totalModels
        ) throws Exception {
            HuggingFaceModelCatalog.Recommendation recommendation = detail.recommendation();
            HuggingFaceModel selected = detail.model();
            Path target = llmDirectory.resolve("models")
                .resolve(safeId(selected.id() + "-" + recommendation.quantization()
                    + "-" + selected.revision().substring(0, 12)));
            HuggingFaceDownloadPlan plan = HuggingFaceDownloadPlan.forQuantization(
                selected, recommendation.quantization(), target);
            HuggingFaceDownloadTask download = new HuggingFaceModelDownloader(tokenProvider()).downloadAsync(
                plan,
                progress -> publishDownload(progress, recommendation, index, totalModels));
            currentDownload = download;
            HuggingFaceDownloadResult result;
            try {
                result = download.completion().join();
            } catch (CompletionException error) {
                Throwable cause = rootCause(error);
                if (cause instanceof CancellationException) {
                    throw new CancellationException("Local AI setup was cancelled.");
                }
                throw new IOException(message(cause), cause);
            } finally {
                currentDownload = null;
            }
            checkCancelled();
            publish(LocalAiSetupWorkflow.Phase.REGISTERING, recommendation.modelId(),
                index, totalModels, aggregateFraction(index, totalModels, 0.96d), "");
            LlamaModel model = registerDownloadedModel(
                selected,
                recommendation.quantization(),
                result,
                server,
                selectedRoles(recommendation));
            checkCancelled();
            publish(LocalAiSetupWorkflow.Phase.TESTING, recommendation.modelId(),
                index, totalModels, aggregateFraction(index, totalModels, 0.98d), "");
            functionTest(model);
            return model;
        }

        private Set<HuggingFaceModelCatalog.Role> selectedRoles(
            HuggingFaceModelCatalog.Recommendation recommendation
        ) {
            java.util.EnumSet<HuggingFaceModelCatalog.Role> roles =
                java.util.EnumSet.noneOf(HuggingFaceModelCatalog.Role.class);
            selections.forEach((role, selected) -> {
                if (recommendation.equals(selected)) {
                    roles.add(role);
                }
            });
            return Set.copyOf(roles);
        }

        private void publishDownload(
            HuggingFaceDownloadProgress progress,
            HuggingFaceModelCatalog.Recommendation recommendation,
            int index,
            int totalModels
        ) {
            String detail = formatBytes(progress.downloadedBytes()) + " / "
                + formatBytes(progress.totalBytes());
            publish(LocalAiSetupWorkflow.Phase.DOWNLOADING, recommendation.modelId(),
                index, totalModels, aggregateFraction(index, totalModels, progress.fraction()), detail);
        }

        private void publish(
            LocalAiSetupWorkflow.Phase phase,
            String modelId,
            int completedModels,
            int totalModels,
            double fraction,
            String detail
        ) {
            progressListener.accept(new LocalAiSetupWorkflow.Progress(
                phase, modelId, completedModels, totalModels, fraction, detail));
        }

        private void checkCancelled() {
            if (cancelled.get()) {
                throw new CancellationException("Local AI setup was cancelled.");
            }
        }

        private double aggregateFraction(int index, int totalModels, double currentFraction) {
            return totalModels <= 0 ? 0d : (index + currentFraction) / totalModels;
        }
    }

    private GlobalSettings requireRoleSettings() throws IOException {
        if (app == null || app.getGlobalSettingsManager() == null
            || app.getGlobalSettingsManager().getSettings() == null) {
            throw new IOException(I18n.get("ai.local.preferences.save.failed"));
        }
        return app.getGlobalSettingsManager().getSettings();
    }

    private static void assignRoles(
        GlobalSettings settings,
        LlamaModel model,
        Set<HuggingFaceModelCatalog.Role> roles) {

        if (settings == null || model == null || roles == null || roles.isEmpty()) {
            return;
        }
        if (roles.contains(HuggingFaceModelCatalog.Role.EMBEDDING)) {
            settings.setRagEmbeddingModelId(model.getId());
        }
        if (roles.contains(HuggingFaceModelCatalog.Role.TEXT)
            || roles.contains(HuggingFaceModelCatalog.Role.CODING)) {
            AiProfile profile = settings.getAiProfiles().stream()
                .filter(value -> value != null
                    && value.getConnectionMode() == AiConnectionMode.EMBEDDED_LLAMA_CPP
                    && model.getId().equals(value.getEmbeddedModelId()))
                .findFirst()
                .orElseGet(() -> {
                    AiProfile created = new AiProfile();
                    created.setId(UUID.randomUUID().toString());
                    created.setName(I18n.get("ai.local.models.profileName", model.getDisplayName()));
                    created.setConnectionMode(AiConnectionMode.EMBEDDED_LLAMA_CPP);
                    created.setEmbeddedModelId(model.getId());
                    created.setPromptPreset(AiPromptPreset.AUTO);
                    settings.getAiProfiles().add(created);
                    return created;
                });
            if (roles.contains(HuggingFaceModelCatalog.Role.TEXT)) {
                settings.setTextAiProfileId(profile.getId());
            }
            if (roles.contains(HuggingFaceModelCatalog.Role.CODING)) {
                settings.setCodingAiProfileId(profile.getId());
            }
            if (settings.getDefaultAiProfileId() == null) {
                settings.setDefaultAiProfileId(profile.getId());
            }
        }
    }

    private Path copyIntoManagedStorage(Path source) throws IOException {
        Path targetDirectory = llmDirectory.resolve("models").resolve(UUID.randomUUID().toString());
        Files.createDirectories(targetDirectory);
        Path target = targetDirectory.resolve(source.getFileName());
        Path partial = target.resolveSibling(target.getFileName() + ".part");
        try {
            Files.copy(source, partial, StandardCopyOption.REPLACE_EXISTING);
            try {
                Files.move(partial, target, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(partial, target);
            }
            return target;
        } finally {
            Files.deleteIfExists(partial);
        }
    }

    private Path requireRuntimeExecutable() throws IOException {
        return findRuntimeExecutable().orElseThrow(() -> new IOException(
            I18n.get("ai.local.models.runtime.missing.install")));
    }

    private Optional<Path> findRuntimeExecutable() {
        return runtimeCoordinator.activeInstallation()
            .map(LlamaRuntimeInstallation::executable)
            .filter(Files::isRegularFile)
            .filter(path -> isWindows() || Files.isExecutable(path));
    }

    private void updateRuntimeLabel() {
        Optional<LlamaRuntimeInstallation> llama = runtimeCoordinator.activeInstallation();
        LlamaBackend previousBackend = activeLlamaBackend;
        activeLlamaBackend = llama.map(installation -> installation.descriptor().backend()).orElse(null);
        if (activeLlamaBackend != previousBackend) {
            installedTable.refresh();
        }
        LlamaRuntimeUpdateCoordinator.State llamaCoordinatorState = runtimeCoordinator.status().state();
        String llamaState = llama.isPresent()
            ? I18n.get("ai.local.models.runtime.state.ready")
            : llamaCoordinatorState == LlamaRuntimeUpdateCoordinator.State.REVOKED
                ? I18n.get("ai.local.models.runtime.state.revoked")
                : I18n.get("ai.local.models.runtime.state.missing");
        List<RuntimeRow> rows = new ArrayList<>();
        rows.add(new RuntimeRow(
            RuntimeKind.LLAMA,
            llama.map(installation -> runtimeVersionLabel(installation.descriptor().runtimeId())).orElse("—"),
            runtimeBackendCell(activeLlamaBackend,
                plannedLlamaBackend(preferredRuntimeBackend(), currentRuntimePlatform())),
            withPinnedMarker(llamaState, RuntimeKind.LLAMA)));
        if (MlxPlatform.isSupported()) {
            Optional<MlxRuntimeLocator.MlxRuntimeInstallation> mlx = mlxRuntimeLocator.locateActive();
            boolean mlxRevoked = !mlx.isPresent()
                && MlxRuntimeUpdateCoordinator.getDefault().status().state()
                    == MlxRuntimeUpdateCoordinator.State.REVOKED;
            rows.add(new RuntimeRow(
                RuntimeKind.MLX,
                mlx.map(installation -> runtimeVersionLabel(installation.id())).orElse("—"),
                runtimeBackendCell(mlx.isPresent() ? LlamaBackend.METAL : null, LlamaBackend.METAL),
                withPinnedMarker(mlx.isPresent()
                    ? I18n.get("ai.local.models.runtime.state.ready")
                    : mlxRevoked
                        ? I18n.get("ai.local.models.runtime.state.revoked")
                        : I18n.get("ai.local.models.runtime.state.missing"), RuntimeKind.MLX)));
        }
        RuntimeKind selectedKind = selectedRuntimeKind();
        runtimeRows.setAll(rows);
        runtimeRows.stream().filter(row -> row.kind() == selectedKind).findFirst()
            .ifPresentOrElse(
                row -> runtimeTable.getSelectionModel().select(row),
                () -> runtimeTable.getSelectionModel().selectFirst());
        updateRuntimeActionState();
    }

    private String withPinnedMarker(String state, RuntimeKind kind) {
        return pinnedRuntimeId(kind)
            .map(runtimeId -> state + " · " + I18n.get("ai.local.models.runtime.state.pinned")
                + " (" + runtimeVersionLabel(runtimeId) + ")")
            .orElse(state);
    }

    private void updateRuntimeActionState() {
        RuntimeRow row = runtimeTable.getSelectionModel().getSelectedItem();
        boolean installed = row != null && !"—".equals(row.version());
        runtimeAction.setText(installed
            ? I18n.get("ai.local.models.runtime.update")
            : I18n.get("ai.local.models.runtime.install"));
        LlamaRuntimeUpdateCoordinator.State state = runtimeCoordinator.status().state();
        boolean llamaBusy = state == LlamaRuntimeUpdateCoordinator.State.CHECKING
            || state == LlamaRuntimeUpdateCoordinator.State.INSTALLING;
        runtimeAction.setDisable(row != null && row.kind() == RuntimeKind.LLAMA && llamaBusy);
        runtimeRemove.setDisable(!installed);
        runtimeVersions.setDisable(row == null
            || (row.kind() == RuntimeKind.LLAMA && llamaBusy));
    }

    private void installOrUpdateRuntime() {
        boolean missing = runtimeCoordinator.activeInstallation().isEmpty();
        String confirmation = missing
            ? I18n.get("ai.local.models.runtime.install.confirm")
            : I18n.get("ai.local.models.runtime.update.confirm");
        if (!confirm(confirmation)) {
            return;
        }
        installRuntime(preferredRuntimeBackend(), null);
    }

    private void ensureRuntimeAvailable(Runnable continuation) {
        if (runtimeCoordinator.activeInstallation().isPresent()) {
            if (!closed) {
                continuation.run();
            }
            return;
        }
        if (!confirm(I18n.get("ai.local.models.runtime.required.confirm"))) {
            status.setText(I18n.get("ai.local.models.runtime.required"));
            return;
        }
        installRuntime(preferredRuntimeBackend(), continuation);
    }

    private void installRuntime(LlamaBackend backend, Runnable continuation) {
        status.setText(I18n.get("ai.local.models.runtime.installing"));
        runtimeAction.setDisable(true);
        runtimeCoordinator.installStable(backend != null ? backend : preferredRuntimeBackend())
            .whenComplete((result, error) -> Platform.runLater(() -> {
            if (closed) {
                return;
            }
            updateRuntimeLabel();
            if (error != null) {
                status.setText(I18n.get("ai.local.models.runtime.install.failed") + ": " + message(rootCause(error)));
                show(Alert.AlertType.ERROR, status.getText());
                return;
            }
            renderRuntimeStatus(result);
            reportFailedRuntimeInstall(result);
            if ((result.state() == LlamaRuntimeUpdateCoordinator.State.READY
                    || result.state() == LlamaRuntimeUpdateCoordinator.State.PENDING_FIRST_LAUNCH)
                && continuation != null) {
                continuation.run();
            }
            }));
    }

    private LlamaBackend preferredRuntimeBackend() {
        GlobalSettings settings = app != null && app.getGlobalSettingsManager() != null
            ? app.getGlobalSettingsManager().getSettings() : null;
        return settings != null ? settings.getPreferredLlamaRuntimeBackend() : LlamaBackend.AUTO;
    }

    private void persistPreferredRuntimeBackend(LlamaBackend backend) {
        if (app == null || app.getGlobalSettingsManager() == null || backend == null) {
            return;
        }
        try {
            app.getGlobalSettingsManager().getSettings().setPreferredLlamaRuntimeBackend(backend);
            app.getGlobalSettingsManager().save();
        } catch (Exception error) {
            status.setText(I18n.get("ai.local.preferences.save.failed") + ": " + message(error));
        }
    }

    /**
     * An install the user asked for that ends without a usable runtime says so in a dialog: the
     * muted status line under the tables alone was easy to miss, so a failed install looked as if
     * the button had done nothing.
     */
    private void reportFailedRuntimeInstall(LlamaRuntimeUpdateCoordinator.Status result) {
        boolean failed = result != null && switch (result.state()) {
            // CURRENT without an active runtime: the signed index has no package for this machine.
            case ROLLED_BACK, FAILED, OFFLINE, REVOKED, CURRENT -> true;
            default -> false;
        };
        if (failed) {
            show(Alert.AlertType.ERROR,
                I18n.get("ai.local.models.runtime.install.failed") + "\n\n" + status.getText());
        }
    }

    private void renderRuntimeStatus(LlamaRuntimeUpdateCoordinator.Status update) {
        if (update == null) {
            return;
        }
        String key = "ai.local.models.runtime.status." + update.state().name().toLowerCase(Locale.ROOT);
        String text = I18n.get(key);
        if (update.availablePackage() != null) {
            text = I18n.get("ai.local.models.runtime.status.withId", text,
                update.availablePackage().runtimeId());
        }
        if (update.detail() != null && !update.detail().isBlank()) {
            text = text + ": " + update.detail();
        }
        status.setText(text);
    }

    private HuggingFaceTokenProvider tokenProvider() {
        return () -> {
            GlobalSettings settings = app != null && app.getGlobalSettingsManager() != null
                ? app.getGlobalSettingsManager().getSettings() : null;
            String encrypted = settings != null ? settings.getEncryptedHuggingFaceToken() : null;
            char[] master = app != null && app.getMasterPasswordManager() != null
                ? app.getMasterPasswordManager().getMasterPassword() : null;
            if (encrypted == null || encrypted.isBlank() || master == null) {
                return Optional.empty();
            }
            try {
                return Optional.ofNullable(new EncryptionService().decryptPassword(encrypted, master));
            } catch (Exception error) {
                throw new IllegalStateException(I18n.get("ai.local.models.token.failed"), error);
            }
        };
    }

    enum Page { MINE, LIBRARY, COMPARE, DOWNLOADS, RUNTIMES }

    /** Move the persistent transfer controls outside the scrolling portion of this tab. */
    VBox detachDownloadBar() {
        getChildren().remove(downloadStatusPanel);
        return downloadStatusPanel;
    }

    void selectPage(Page page) {
        workspace.show(page);
    }

    private static String text(String key) {
        return I18n.get("ai.local.workspace." + key);
    }

    private static String modelText(String key) {
        return I18n.get("ai.local.models." + key);
    }

    private static HBox row(Node... children) {
        HBox row = new HBox(10, children);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private static Region space() {
        Region region = new Region();
        HBox.setHgrow(region, Priority.ALWAYS);
        return region;
    }

    private static Button action(String title, String glyph, Runnable run) {
        Button button = new Button(title);
        button.setGraphic(ToolbarIcons.create(glyph, button.textFillProperty(), 16));
        button.setGraphicTextGap(7);
        button.setOnAction(event -> run.run());
        button.setMinWidth(Region.USE_PREF_SIZE);
        return button;
    }

    private static Label heading(String title) {
        Label label = new Label(title);
        label.setStyle("-fx-font-weight: bold; -fx-font-size: 1.25em;");
        label.setWrapText(true);
        return label;
    }

    private static void visible(Node node, boolean value) {
        node.setManaged(value);
        node.setVisible(value);
    }

    private static void selected(Node node, boolean value) {
        node.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("selected"), value);
    }

    private static String purpose(InstalledModel model) {
        return modelText("purpose." + (model.isMlx() ? LlamaModelPurpose.CHAT : model.llama().getPurpose())
            .name().toLowerCase(Locale.ROOT));
    }

    private static int context(InstalledModel model) {
        return model.isMlx() ? model.mlx().getContextSize() : model.llama().getContextSize();
    }

    private static String format(InstalledModel model) {
        if (model.isMlx()) {
            return "MLX · " + fallback(model.mlx().getQuantizationLabel());
        }
        var quant = java.util.regex.Pattern.compile("(?i)(?:^|[-.])(I?Q[0-9]+(?:_[A-Z0-9]+)*)(?=[.-])")
            .matcher(model.fileName());
        return quant.find() ? "GGUF · " + quant.group(1).toUpperCase(Locale.ROOT) : "GGUF";
    }

    /** The original tables remain the single selection models for all views and actions. */
    private final class Workspace extends VBox {
        private final LocalModelResources resources = new LocalModelResources(llmDirectory);
        private final Map<Page, Button> navigation = new EnumMap<>(Page.class);
        private final Map<Page, VBox> pages = new EnumMap<>(Page.class);
        private final GridPane gallery = new GridPane();
        private final VBox inspector = new VBox(12);
        private final HBox cards = row(gallery, inspector);
        private final VBox list;
        private final VBox comparison = new VBox(12);
        private final VBox queue = new VBox(10);
        private final VBox downloads = new VBox(12);
        private final FlowPane runtimeCards = new FlowPane(12, 12);
        private final CheckBox differences = new CheckBox(I18n.get("ai.manager.workspace.differences"));
        private final Button tilesButton = action(text("tiles"), "group", () -> switchList(false));
        private final Button listButton = action(text("list"), "connectionManager", () -> switchList(true));
        private final Map<InstalledModel, Long> sizes = new LinkedHashMap<>();
        private final javafx.animation.Timeline timer = new javafx.animation.Timeline(
            new javafx.animation.KeyFrame(javafx.util.Duration.seconds(2), e -> updateStates()));
        private final Deque<String> events = new ArrayDeque<>();
        private final Label log = new Label();
        private List<String> states = List.of();
        private Page page = Page.MINE;
        private int generation;
        private boolean sizeFilterActive;

        Workspace(VBox installed, VBox hub, VBox runtimes, Label intro) {
            super(12);
            list = installed;
            FlowPane bar = new FlowPane(6, 6);
            String[] labels = {text("mine"), text("library"), I18n.get("ai.manager.workspace.compare"),
                text("downloads"), modelText("runtimes")};
            String[] icons = {"server", "journal", "sessionProcesses", "sftp", "gear"};
            for (Page target : Page.values()) {
                Button button = action(labels[target.ordinal()], icons[target.ordinal()], () -> show(target));
                button.getStyleClass().add("ai-manager-primary-tab");
                button.setId("local-" + target.name().toLowerCase(Locale.ROOT));
                navigation.put(target, button);
                bar.getChildren().add(button);
            }
            Button assistant = action(modelText("setupWizard"), "ai", LocalModelManagerPane.this::openSetupWizard);
            assistant.setDisable(isLocalAiSetupForbidden());
            assistant.setId("local-assistant");
            bar.getChildren().add(assistant);
            HBox.setHgrow(gallery, Priority.ALWAYS);
            gallery.setHgap(12);
            gallery.setVgap(12);
            gallery.setMinWidth(240);
            gallery.setPrefWidth(670);
            gallery.widthProperty().addListener((o, before, now) -> {
                if ((before.doubleValue() < 505) != (now.doubleValue() < 505)) {
                    drawGallery();
                }
            });
            inspector.setPrefWidth(305);
            inspector.setMinWidth(275);
            inspector.setPadding(new Insets(10));
            cards.setAlignment(Pos.TOP_LEFT);
            installed.getChildren().removeFirst();
            installedTable.setPrefHeight(280);
            installedTable.getSelectionModel().selectedItemProperty().addListener((o, was, item) -> {
                inspect(item);
                drawGallery();
            });
            installedTable.setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && !installedTable.getSelectionModel().isEmpty()) {
                    switchList(false);
                }
            });
            log.setWrapText(true);
            javafx.scene.control.TitledPane eventLog = new javafx.scene.control.TitledPane(text("log"), log);
            eventLog.setExpanded(false);
            installed.getChildren().add(eventLog);
            status.textProperty().addListener((o, old, message) -> {
                if (message != null && !message.isBlank()) {
                    events.addFirst(java.time.LocalTime.now().withNano(0) + "   " + message);
                    if (events.size() > 8) {
                        events.removeLast();
                    }
                    log.setText(String.join(System.lineSeparator(), events));
                }
            });
            VBox mine = new VBox(14, row(heading(text("mine")), space(), tilesButton, listButton),
                cards, installed);
            VBox.setVgrow(installed, Priority.ALWAYS);
            pages.put(Page.MINE, mine);
            enhanceLibrary(hub);
            pages.put(Page.LIBRARY, hub);
            differences.setOnAction(e -> compare());
            pages.put(Page.COMPARE, new VBox(15, row(heading(text("compare")), space(), differences), comparison));
            speedHistory.setPrefHeight(70);
            downloads.getChildren().addAll(heading(text("downloads")), speedHistory, queue);
            pages.put(Page.DOWNLOADS, downloads);
            runtimeTable.setVisible(false);
            runtimeTable.setManaged(false);
            runtimes.getChildren().add(1, runtimeCards);
            runtimes.getChildren().add(intro);
            runtimeRows.addListener((ListChangeListener<RuntimeRow>) change -> drawRuntimes());
            runtimeTable.getSelectionModel().selectedItemProperty().addListener((o, old, item) -> drawRuntimes());
            pages.put(Page.RUNTIMES, runtimes);
            getChildren().addAll(bar, resources);
            for (VBox content : pages.values()) {
                VBox.setVgrow(content, Priority.ALWAYS);
                getChildren().add(content);
            }
            tilesButton.getStyleClass().add("ai-manager-primary-tab");
            listButton.getStyleClass().add("ai-manager-primary-tab");
            switchList(false);
            show(Page.MINE);
            timer.setCycleCount(javafx.animation.Animation.INDEFINITE);
            timer.play();
        }

        void close() {
            resources.close();
            timer.stop();
        }

        private void show(Page target) {
            page = target;
            pages.forEach((key, content) -> visible(content, key == target));
            navigation.forEach((key, button) -> selected(button, key == target));
            visible(resources, target == Page.MINE || target == Page.COMPARE);
            if (target == Page.COMPARE) {
                compare();
            }
            if (target == Page.DOWNLOADS) {
                transfers();
            }
            if (target == Page.MINE) {
                drawGallery();
            }
            if (target == Page.MINE || target == Page.COMPARE) {
                Platform.runLater(resources::sample);
            }
            // Keep pause and cancel accessible in every view; full file details live in Downloads.
            visible(downloadStatusPanel.getChildren().getFirst(), target == Page.DOWNLOADS);
            visible(downloadFileDetails, target == Page.DOWNLOADS);
        }

        private void switchList(boolean value) {
            visible(list, value);
            visible(cards, !value);
            selected(listButton, value);
            selected(tilesButton, !value);

        }

        private void enhanceLibrary(VBox hub) {
            CheckBox fit = new CheckBox(text("fit"));
            fit.setSelected(true);
            ComboBox<String> size = new ComboBox<>();
            size.getItems().addAll(I18n.get("ai.workflow.options.all"), "≤ 4 GiB", "4 – 8 GiB", "> 8 GiB");
            size.getSelectionModel().selectFirst();
            Runnable filter = () -> {
                int group = size.getSelectionModel().getSelectedIndex();
                sizeFilterActive = group != 0;
                long memory = detectedMemory();
                visibleHubModels.setPredicate(model -> {
                    long bytes = model.smallestQuantizationBytes();
                    return (!fit.isSelected() || usableOnThisMachine(model, memory)) && switch (group) {
                        case 1 -> bytes > 0 && bytes <= (4L << 30);
                        case 2 -> bytes > (4L << 30) && bytes <= (8L << 30);
                        case 3 -> bytes > (8L << 30);
                        default -> true;
                    };
                });
                updateHubResultCount();
            };
            fit.setOnAction(event -> filter.run());
            size.setOnAction(event -> filter.run());
            hub.getChildren().add(2, row(new Label(modelText("column.size")), size, fit));
            hubTable.setPrefHeight(265);
            Label summary = new Label();
            summary.setWrapText(true);
            Runnable update = () -> {
                HuggingFaceModel model = hubTable.getSelectionModel().getSelectedItem();
                if (model == null || quantization.getValue() == null) {
                    summary.setText("");
                    return;
                }
                long bytes = model.bytesForQuantization(quantization.getValue());
                var estimate = HuggingFaceHardwareEstimator.estimate(bytes, detectedMemory());
                summary.setText(model.id() + "  ·  " + formatBytes(bytes) + "  ·  RAM ≈ "
                    + formatBytes(estimate.estimatedWorkingSetBytes()) + "  ·  "
                    + modelText("hardware." + estimate.suitability().name().toLowerCase(Locale.ROOT)));
            };
            hubTable.getSelectionModel().selectedItemProperty().addListener((o, old, model) -> update.run());
            quantization.valueProperty().addListener((o, old, value) -> update.run());
            hub.getChildren().add(hub.getChildren().size() - 1, summary);
        }

        private void drawRuntimes() {
            runtimeCards.getChildren().clear();
            for (RuntimeRow runtime : runtimeRows) {
                Button card = action(runtime.kind().label(), "gear",
                    () -> runtimeTable.getSelectionModel().select(runtime));
                card.setText(runtime.kind().label() + "   " + runtime.version() + System.lineSeparator()
                    + runtime.backend() + "  ·  " + runtime.state());
                card.setPadding(new Insets(16));
                card.getStyleClass().add("ai-manager-primary-tab");
                selected(card, runtime.equals(runtimeTable.getSelectionModel().getSelectedItem()));
                runtimeCards.getChildren().add(card);
            }
        }

        private void updateStates() {
            if (closed || getScene() == null || !isVisible() || (page != Page.MINE && page != Page.COMPARE)) {
                return;
            }
            List<String> next = installedModels.stream().map(LocalModelManagerPane.this::runtimeState).toList();
            if (!next.equals(states)) {
                states = next;
                installedTable.refresh();
                drawGallery();
                if (page == Page.COMPARE) {
                    compare();
                }
            }
        }

        private void reload() {
            sizes.clear();
            drawGallery();
            inspect(installedTable.getSelectionModel().getSelectedItem());
            if (page == Page.COMPARE) {
                compare();
            }
            int request = ++generation;
            List<InstalledModel> snapshot = List.copyOf(installedModels);
            if (snapshot.isEmpty()) {
                return;
            }
            CompletableFuture.supplyAsync(() -> {
                Map<InstalledModel, Long> result = new LinkedHashMap<>();
                for (InstalledModel model : snapshot) {
                    try {
                        if (model.isMlx()) {
                            try (var files = Files.list(model.mlx().getModelDirectory())) {
                                result.put(model, files.filter(Files::isRegularFile).mapToLong(f -> f.toFile().length()).sum());
                            }
                        } else {
                            result.put(model, Files.size(model.llama().getModelPath()));
                        }
                    } catch (IOException | RuntimeException ignored) {
                        // An external file may have moved. Its size remains unknown.
                    }
                }
                return result;
            }).thenAccept(result -> Platform.runLater(() -> {
                if (!closed && request == generation) {
                    sizes.putAll(result);
                    drawGallery();
                    if (page == Page.COMPARE) {
                        compare();
                    }
                }
            }));
        }

        private String fileSize(InstalledModel model) {
            long bytes = sizes.getOrDefault(model, 0L);
            return bytes > 0 ? formatBytes(bytes) : "—";
        }

        private void choose(InstalledModel model) {
            if (model.equals(installedTable.getSelectionModel().getSelectedItem())
                && installedTable.getSelectionModel().getSelectedIndices().size() == 1) {
                return;
            }
            installedTable.getSelectionModel().clearAndSelect(installedModels.indexOf(model));
        }

        private void drawGallery() {
            gallery.getChildren().clear();
            gallery.getColumnConstraints().clear();
            int cols = gallery.getWidth() > 0 && gallery.getWidth() < 505 ? 1 : 2;
            for (int c = 0; c < cols; c++) {
                var column = new javafx.scene.layout.ColumnConstraints();
                column.setPercentWidth(100.0 / cols);
                gallery.getColumnConstraints().add(column);
            }
            int index = 0;
            for (InstalledModel item : installedModels) {
                String state = runtimeState(item);
                boolean running = switch (state) {
                    case "READY", "BUSY", "LOADING", "STARTING", "SLEEPING" -> true;
                    default -> false;
                };
                Button title = action(installedDisplayLabel(item, defaultLocalModelId()), item.isMlx() ? "ai" : "server",
                    () -> choose(item));
                title.setWrapText(true);
                title.setMinWidth(0);
                title.setMaxWidth(Double.MAX_VALUE);
                title.setAlignment(Pos.CENTER_LEFT);
                title.setStyle("-fx-font-weight: bold; -fx-font-size: 1.15em; -fx-background-color: transparent;");
                String icon = item.isMlx() ? "ai" : item.llama().getPurpose() == LlamaModelPurpose.EMBEDDING
                    ? "group" : "terminal";
                title.setGraphic(ToolbarIcons.create(icon, title.textFillProperty(), 26));
                title.setTooltip(new Tooltip(item.fileName()));
                Label detail = new Label(fileSize(item) + "  ·  " + format(item) + "  ·  " + backendCell(item));
                detail.setWrapText(true);
                Label badge = new Label(switch (state) {
                    case "READY" -> I18n.get("ai.agent.collapsed.running");
                    case "STOPPED" -> modelText("runtime.state.ready");
                    default -> state;
                });
                badge.setGraphic(ToolbarIcons.create(running ? "check" : "clock", badge.textFillProperty(), 15));
                Button power = action(I18n.get(running ? "ai.agent.run.stop" : "ai.agent.start"),
                    running ? "sessionProcesses" : "terminal", () -> {
                        choose(item);
                        if (running) {
                            stopSelected();
                        } else {
                            startSelected();
                        }
                        updateStates();
                    });
                VBox tile = new VBox(12, title, detail, row(badge, space(), power));
                tile.setPadding(new Insets(12));
                tile.getStyleClass().addAll("kortty-box-border", "local-model-tile");
                tile.setOnMouseClicked(event -> {
                    if (event.isStillSincePress()) {
                        choose(item);
                    }
                });
                selected(tile, item.equals(installedTable.getSelectionModel().getSelectedItem()));
                gallery.add(tile, index % cols, index / cols);
                index++;
            }
            if (downloadStatusPanel.isVisible() && !cancelDownload.isDisabled()) {
                Label transfer = new Label();
                transfer.setWrapText(true);
                transfer.textProperty().bind(downloadModelDetails.textProperty());
                ProgressBar progress = new ProgressBar();
                progress.progressProperty().bind(downloadProgress.progressProperty());
                progress.setMaxWidth(Double.MAX_VALUE);
                VBox tile = new VBox(10, transfer, progress, action(text("downloads"), "sftp", () -> show(Page.DOWNLOADS)));
                tile.setPadding(new Insets(12));
                tile.getStyleClass().addAll("kortty-box-border", "local-model-tile");
                gallery.add(tile, index % cols, index / cols);
                index++;
            }
            if (index == 0) {
                Label empty = heading(modelText("empty"));
                gallery.add(new VBox(14, empty, action(text("library"), "journal", () -> show(Page.LIBRARY))),
                    0, 0, cols, 1);
            }
        }

        private Spinner<Integer> slider(String label, int min, int max, int value, int range, int step) {
            Spinner<Integer> input = new Spinner<>(min, max, value, step);
            input.setPrefWidth(113);
            input.setEditable(true);
            javafx.scene.control.Slider slider = new javafx.scene.control.Slider(min, Math.max(value, range), value);
            slider.setAccessibleText(label);
            input.setAccessibleText(label);
            slider.setBlockIncrement(step);
            slider.valueProperty().addListener((o, old, updated) -> {
                int next = (int) Math.round(updated.doubleValue() / step) * step;
                if (next != input.getValue()) {
                    input.getValueFactory().setValue(next);
                }
            });
            input.valueProperty().addListener((o, old, next) -> {
                slider.setMax(Math.max(range, next));
                slider.setValue(next);
            });
            Label caption = new Label(label);
            caption.setWrapText(true);
            HBox.setHgrow(caption, Priority.ALWAYS);
            inspector.getChildren().addAll(row(caption, space(), input), slider);
            return input;
        }

        private void inspect(InstalledModel item) {
            inspector.getChildren().clear();
            FlowPane tools = new FlowPane(8, 8,
                action(modelText("import"), "sftp", LocalModelManagerPane.this::importGguf),
                action(I18n.get("ai.manager.refresh"), "clock", LocalModelManagerPane.this::refresh));
            if (item == null) {
                inspector.getChildren().add(tools);
                return;
            }
            Label metadata = new Label(format(item) + "  ·  " + purpose(item));
            inspector.getChildren().addAll(heading(item.displayName()), metadata, new javafx.scene.control.Separator());
            Spinner<Integer> context = item.isMlx() ? null : slider(modelText("context"), 512, 2097152,
                context(item) > 0 ? context(item) : LlamaModel.DEFAULT_CONTEXT_SIZE, 65536, 512);
            Spinner<Integer> gpu = item.isMlx() ? null : slider(modelText("gpuLayers"), -1, 10000,
                item.llama().getGpuLayers(), 128, 1);
            Spinner<Integer> idle = slider(modelText("unloadAfter") + " (" + modelText("minuteUnit")
                + ", 0 = " + modelText("never") + ")", 0, 1440, item.idleTimeoutMinutes(), 60, 1);
            Button save = action(I18n.get("settings.save"), "check", () -> {
                try {
                    idle.commitValue();
                    if (item.isMlx()) {
                        MlxModel m = item.mlx();
                        saveMlx(m, new MlxModel(m.getId(), m.getDisplayName(), m.getModelDirectory(),
                            m.getContextSize(), idle.getValue(), m.getQuantizationLabel()));
                    } else {
                        context.commitValue();
                        gpu.commitValue();
                        LlamaModel m = item.llama();
                        saveLlama(item, new LlamaModel(m.getId(), m.getDisplayName(), m.getModelPath(),
                            m.getServerExecutable(), m.getBackend(), m.getPurpose(), context.getValue(),
                            m.getThreadCount(), gpu.getValue(), idle.getValue()));
                    }
                } catch (IllegalArgumentException error) {
                    status.setText(message(error));
                }
            });
            Button more = action(modelText("configure"), "gear", LocalModelManagerPane.this::configureSelected);
            Button star = action(modelText(isDefaultModel(item) ? "clearDefault" : "setDefault"), "star", () -> {
                if (isDefaultModel(item)) {
                    clearDefaultModel();
                } else {
                    markSelectedAsDefault();
                }
            });
            inspector.getChildren().addAll(new FlowPane(8, 8, more, save, star), new javafx.scene.control.Separator(), tools);
        }

        private void compare() {
            comparison.getChildren().clear();
            var selection = installedTable.getSelectionModel().getSelectedItems();
            List<InstalledModel> models = List.copyOf(selection.size() > 1 ? selection : installedModels);
            if (models.isEmpty()) {
                comparison.getChildren().add(new Label(modelText("empty")));
                return;
            }
            GridPane grid = new GridPane();
            grid.setHgap(20);
            grid.setVgap(16);
            Map<String, Function<InstalledModel, String>> rows = new LinkedHashMap<>();
            rows.put("state", LocalModelManagerPane.this::runtimeState);
            rows.put("backend", LocalModelManagerPane.this::backendCell);
            rows.put("format", LocalModelManagerPane::format);
            rows.put("size", this::fileSize);
            rows.put("hardware", item -> {
                long bytes = sizes.getOrDefault(item, 0L);
                return bytes <= 0 ? "—" : "RAM ≈ " + formatBytes(HuggingFaceHardwareEstimator
                    .estimate(bytes, detectedMemory()).estimatedWorkingSetBytes());
            });
            rows.put("context", item -> String.valueOf(context(item)));
            rows.put("purpose", LocalModelManagerPane::purpose);
            rows.put("idle", item -> item.idleTimeoutMinutes() == 0 ? modelText("never")
                : I18n.get("ai.local.models.minutes", item.idleTimeoutMinutes()));
            int col = 1;
            for (InstalledModel item : models) {
                Button name = action(item.displayName(), "server", () -> {
                    choose(item);
                    switchList(false);
                    show(Page.MINE);
                });
                name.setTooltip(new Tooltip(item.fileName()));
                name.setMinWidth(165);
                name.setMaxWidth(230);
                name.setWrapText(true);
                grid.add(name, col++, 0);
            }
            int line = 1;
            for (var entry : rows.entrySet()) {
                List<String> values = models.stream().map(entry.getValue()).toList();
                if (differences.isSelected() && values.stream().distinct().count() == 1) {
                    continue;
                }
                grid.add(sectionTitle(modelText("column." + entry.getKey())), 0, line);
                for (int i = 0; i < values.size(); i++) {
                    grid.add(new Label(values.get(i)), i + 1, line);
                }
                line++;
            }
            col = 1;
            for (InstalledModel item : models) {
                Button star = action(modelText("setDefault"), "star", () -> persistDefaultLocalModelId(item.id()));
                star.setDisable(isDefaultModel(item));
                grid.add(star, col++, line);
            }
            var scroll = new javafx.scene.control.ScrollPane(grid);
            scroll.setFitToHeight(true);
            scroll.setMinHeight(Region.USE_PREF_SIZE);
            comparison.getChildren().add(scroll);
        }

        private void transfers() {
            int count = waiting.size() + (cancelDownload.isDisabled() ? 0 : 1);
            navigation.get(Page.DOWNLOADS).setText(text("downloads") + (count > 0 ? " (" + count + ")" : ""));
            visible(speedHistory, downloadStatusPanel.isVisible());
            queue.getChildren().clear();
            if (count == 0 && !downloadStatusPanel.isVisible()) {
                queue.getChildren().add(action(text("library"), "journal", () -> show(Page.LIBRARY)));
            }
            if (!waiting.isEmpty()) {
                queue.getChildren().add(sectionTitle(text("queue")));
            }
            for (Transfer transfer : waiting) {
                Label name = new Label(transfer.model().id() + "  ·  " + transfer.quantization());
                name.setWrapText(true);
                Button first = action(text("first"), "flag", () -> {
                    waiting.remove(transfer);
                    waiting.addFirst(transfer);
                    transfers();
                });
                first.setDisable(transfer == waiting.getFirst());
                Button remove = action(modelText("cancel"), "tab", () -> {
                    waiting.remove(transfer);
                    transfers();
                });
                queue.getChildren().add(row(name, space(), first, remove));
            }
            drawGallery();
        }
    }

    private String runtimeState(InstalledModel model) {
        if (model.isMlx()) {
            return MlxRuntimeManager.getDefault().status(model.id())
                .map(MlxRuntimeManager.RuntimeStatus::state)
                .orElse(MlxRuntimeState.STOPPED)
                .name();
        }
        return LlamaRuntimeManager.getDefault().status(model.id())
            .map(LlamaRuntimeManager.RuntimeStatus::state)
            .orElse(LlamaRuntimeState.STOPPED)
            .name();
    }

    void close() {
        closed = true;
        workspace.close();
        waiting.clear();
        hubSearchGeneration++;
        HuggingFaceDownloadTask download = activeDownload;
        if (download != null) {
            download.cancel();
        }
        pendingDownloadProgress.set(null);
        if (runtimeStatusSubscription != null) {
            try {
                runtimeStatusSubscription.close();
            } catch (Exception ignored) {
                // The coordinator owns no pane resources; listener removal is best effort.
            }
            runtimeStatusSubscription = null;
        }
        if (mlxRuntimeStatusSubscription != null) {
            try {
                mlxRuntimeStatusSubscription.close();
            } catch (Exception ignored) {
                // Best effort, like the llama.cpp subscription above.
            }
            mlxRuntimeStatusSubscription = null;
        }
    }

    private String uniqueModelId(String suggested) {
        String candidate = suggested;
        int suffix = 2;
        while (registry.find(candidate).isPresent()) {
            candidate = suggested + "-" + suffix++;
        }
        return candidate;
    }

    /**
     * Publication age for the table: days while that stays readable, then months and years.
     *
     * <p>A bare day count is what the number means, but "847 days" forces the reader to do the
     * division themselves — and telling a two-year-old architecture from a two-month-old one is
     * the entire point of the column.
     */
    static String formatAgeInDays(long days) {
        if (days < 0) {
            return "—";
        }
        if (days == 0) {
            return I18n.get("ai.local.models.age.today");
        }
        if (days < 90) {
            return I18n.get("ai.local.models.age.days", days);
        }
        if (days < 730) {
            return I18n.get("ai.local.models.age.months", days / 30);
        }
        return I18n.get("ai.local.models.age.years", days / 365);
    }

    private static <T> TableColumn<T, String> column(String title, java.util.function.Function<T, String> value) {
        TableColumn<T, String> column = new TableColumn<>(title);
        column.setCellValueFactory(cell -> new SimpleStringProperty(value.apply(cell.getValue())));
        column.setCellFactory(ignored -> overflowTooltipCell());
        return column;
    }

    /** A text cell that reveals the full value in a tooltip on hover only when the column clips it. */
    private static <T> TableCell<T, String> overflowTooltipCell() {
        Tooltip tooltip = new Tooltip();
        tooltip.setWrapText(true);
        tooltip.setMaxWidth(520);
        TableCell<T, String> cell = new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty ? null : item);
                refreshOverflowTooltip(this, tooltip);
            }
        };
        cell.widthProperty().addListener((obs, old, width) -> refreshOverflowTooltip(cell, tooltip));
        return cell;
    }

    /**
     * Shows {@code tooltip} with the cell's full text only when that text is wider than the cell, so a
     * hover reveals values the column truncates while readable cells stay tooltip-free.
     */
    private static void refreshOverflowTooltip(TableCell<?, ?> cell, Tooltip tooltip) {
        String text = cell.getText();
        if (text == null || text.isBlank()) {
            cell.setTooltip(null);
            return;
        }
        double available = cell.getWidth() - cell.getInsets().getLeft() - cell.getInsets().getRight();
        javafx.scene.text.Text measure = new javafx.scene.text.Text(text);
        measure.setFont(cell.getFont());
        if (available > 0 && measure.getLayoutBounds().getWidth() > available + 1) {
            tooltip.setText(text);
            cell.setTooltip(tooltip);
        } else {
            cell.setTooltip(null);
        }
    }

    private static Label sectionTitle(String text) {
        Label label = new Label(text);
        label.setStyle("-fx-font-weight: bold; -fx-font-size: 1em;");
        return label;
    }

    private boolean confirm(String text) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, text, ButtonType.OK, ButtonType.CANCEL);
        alert.initOwner(owner);
        DialogThemeHelper.applyTheme(alert);
        alert.setHeaderText(null);
        return alert.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK;
    }

    private void show(Alert.AlertType type, String text) {
        Alert alert = new Alert(type, text, ButtonType.OK);
        alert.initOwner(owner);
        DialogThemeHelper.applyTheme(alert);
        alert.setHeaderText(null);
        alert.showAndWait();
    }

    private static long detectedMemory() {
        try {
            return ((com.sun.management.OperatingSystemMXBean) java.lang.management.ManagementFactory
                .getOperatingSystemMXBean()).getTotalMemorySize();
        } catch (RuntimeException error) {
            return Runtime.getRuntime().maxMemory();
        }
    }

    private static String safeId(String value) {
        String normalized = value != null ? value.replaceAll("[^A-Za-z0-9._-]+", "-") : "model";
        normalized = normalized.replaceAll("^-+|-+$", "");
        if (normalized.isBlank()) {
            normalized = "model";
        }
        return normalized.length() > 100 ? normalized.substring(0, 100) : normalized;
    }

    private static String stripGguf(String name) {
        return name.toLowerCase(Locale.ROOT).endsWith(".gguf") ? name.substring(0, name.length() - 5) : name;
    }

    private static String formatBytes(long bytes) {
        if (bytes < 0) {
            return "—";
        }
        if (bytes >= GIB) {
            return String.format(Locale.ROOT, "%.1f GiB", (double) bytes / GIB);
        }
        return String.format(Locale.ROOT, "%.1f MiB", (double) bytes / (1024 * 1024));
    }

    static String formatTransferRate(long bytesPerSecond) {
        if (bytesPerSecond <= 0) {
            return "—";
        }
        if (bytesPerSecond >= GIB) {
            return String.format(Locale.ROOT, "%.1f GiB/s", (double) bytesPerSecond / GIB);
        }
        if (bytesPerSecond >= 1024L * 1024L) {
            return String.format(Locale.ROOT, "%.1f MiB/s", (double) bytesPerSecond / (1024L * 1024L));
        }
        if (bytesPerSecond >= 1024L) {
            return String.format(Locale.ROOT, "%.1f KiB/s", (double) bytesPerSecond / 1024L);
        }
        return bytesPerSecond + " B/s";
    }

    static String formatDuration(Duration duration) {
        long seconds = Math.max(0, duration.toSeconds());
        long hours = seconds / 3600;
        long minutes = seconds % 3600 / 60;
        if (hours > 0) {
            return String.format(Locale.ROOT, "%02d:%02d:%02d", hours, minutes, seconds % 60);
        }
        return String.format(Locale.ROOT, "%02d:%02d", minutes, seconds % 60);
    }

    private static String fallback(String value) {
        return value != null && !value.isBlank() ? value : "—";
    }

    private static Throwable rootCause(Throwable error) {
        Throwable current = error;
        while (current.getCause() != null && current.getCause() != current) {
            current = current.getCause();
        }
        return current;
    }

    private static String message(Throwable error) {
        return error.getMessage() != null && !error.getMessage().isBlank()
            ? error.getMessage() : error.getClass().getSimpleName();
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    }
}
