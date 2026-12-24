package de.kortty.ui;

import de.kortty.KorTTYApplication;
import de.kortty.jobscheduler.ActiveJobSummary;
import de.kortty.jobscheduler.JobAction;
import de.kortty.jobscheduler.JobActionType;
import de.kortty.jobscheduler.JobArchiveFormat;
import de.kortty.jobscheduler.JobDependencyGraph;
import de.kortty.jobscheduler.JobDependencyMode;
import de.kortty.jobscheduler.JobJournalEntry;
import de.kortty.jobscheduler.JobNotificationFormModel;
import de.kortty.jobscheduler.JobNotificationTrigger;
import de.kortty.jobscheduler.JobSchedule;
import de.kortty.jobscheduler.JobScheduleCalculator;
import de.kortty.jobscheduler.JobSchedulerConnectionResolver;
import de.kortty.jobscheduler.JobSchedulerRemoteSession;
import de.kortty.jobscheduler.JobSchedulerService;
import de.kortty.jobscheduler.JobSchedulerSudoService;
import de.kortty.jobscheduler.JournalDetailMode;
import de.kortty.jobscheduler.PinnedHostKey;
import de.kortty.jobscheduler.RsyncDirection;
import de.kortty.jobscheduler.ScheduledJob;
import de.kortty.jobscheduler.SftpSyncDirection;
import de.kortty.model.GlobalSettings;
import de.kortty.model.ServerConnection;
import de.kortty.model.Snippet;
import de.kortty.security.EncryptionService;
import de.kortty.security.MasterPasswordManager;
import java.io.File;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.concurrent.Task;
import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.Spinner;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import javafx.stage.Modality;
import javafx.stage.Window;
import javafx.util.Duration;
import javafx.util.StringConverter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class JobSchedulerDialog extends ThemeAwareDialog<Void> {

    private static final Logger logger = LoggerFactory.getLogger(JobSchedulerDialog.class);
    private static final double DEFAULT_DIALOG_WIDTH = 1360;
    private static final double DEFAULT_DIALOG_HEIGHT = 800;
    private static final double FORM_LABEL_MIN_WIDTH = 170;
    private static final double DEFAULT_JOURNAL_DETAIL_DIVIDER_POSITION = 0.72;
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter JOURNAL_TIMESTAMP_FORMAT =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ROOT);
    private static final String I18N_PREFIX = "jobscheduler.dialog.";

    private final KorTTYApplication app;
    private final JobSchedulerService schedulerService;
    private final EncryptionService encryptionService = new EncryptionService();
    private final ObservableList<ScheduledJob> jobs = FXCollections.observableArrayList();
    private final ObservableList<JobJournalEntry> journal = FXCollections.observableArrayList();
    private final ObservableList<ServerConnection> connections = FXCollections.observableArrayList();
    private final ObservableList<SnippetChoice> snippetChoices = FXCollections.observableArrayList();
    private final FilteredList<SnippetChoice> filteredSnippetChoices = new FilteredList<>(snippetChoices, choice -> true);
    private final ListView<ScheduledJob> jobsList = new ListView<>();
    private final TextField search = new TextField();
    private final TabPane tabs = new TabPane();
    private final SplitPane workspace = new SplitPane();
    private final VBox sidebar = new VBox(10, search, jobsList);
    private final BorderPane editor = new BorderPane();
    private final Label preview = new Label();
    private final Label quickPreview = new Label();
    private final FlowPane actionTiles = new FlowPane(8, 8);
    private final Button save = new Button();
    private final Runnable schedulerListener = this::refreshLater;
    private final Set<String> running = new java.util.HashSet<>();
    private final Map<String, JobJournalEntry> latest = new java.util.HashMap<>();
    private final ToggleGroup views = new ToggleGroup();
    private final ToggleButton listView = new ToggleButton(text("view.list"));
    private final ToggleButton weekView = new ToggleButton(text("view.week"));
    private final ToggleButton graphView = new ToggleButton(text("dependencies.title"));
    private final JobSchedulerViews visual = new JobSchedulerViews();
    private final PauseTransition redraw = new PauseTransition(Duration.millis(120));
    private boolean loading;
    private boolean draft;
    private Tab scheduleTab;
    private Tab actionTab;
    private Tab targetsTab;
    private Tab securityTab;
    private Tab overviewTab;
    private final TableView<JobJournalEntry> journalTable = new TableView<>();
    private final Label statusLabel = new Label();
    private final CheckMenuItem menuBarStatusCheck = new CheckMenuItem(I18n.get("jobscheduler.menu.statusVisible"));
    private final Label hostKeyLabel = new Label();
    private final Label hostKeyVerificationWarningLabel = new Label(
        text("hostKey.warningUnsafe"));

    private final TextField nameField = new TextField();
    private final ObservableList<String> dependencyIds = FXCollections.observableArrayList();
    private final ListView<String> dependencyList = new ListView<>(dependencyIds);
    private final ComboBox<JobDependencyMode> dependencyModeCombo = new ComboBox<>();
    private final Spinner<Integer> dependencyMaxAgeSpinner = new Spinner<>(0, 525600, 0, 15);
    private javafx.scene.control.TitledPane dependenciesSection;
    private final Button chainToggleButton = new Button(text("button.chainDisable"));
    private final CheckBox enabledCheck = new CheckBox(text("enabled"));
    private final CheckBox rollingCheck = new CheckBox(text("rolling.enable"));
    private final Spinner<Integer> rollingBatchSize = new Spinner<>(1, 16, 5);
    private final TextField rollingHealthCommand = new TextField();
    private final TextField rollingRollbackCommand = new TextField();
    private final CheckBox hostKeyVerificationDisabledCheck = new CheckBox(text("hostKey.disableUnsafe"));
    private final TextField connectionSummaryField = new TextField();
    private final TextField targetTagExpression = new TextField();
    private final TextField workingDirectoryField = new TextField();
    private final ComboBox<JobActionType> actionTypeCombo = new ComboBox<>();
    private final ComboBox<JournalDetailMode> journalModeCombo = new ComboBox<>();
    private final CheckBox intervalEnabled = new CheckBox(text("job.intervalMinutes"));
    private final CheckBox fromEnabled = new CheckBox(text("job.activeFrom"));
    private final CheckBox untilEnabled = new CheckBox(text("job.activeUntil"));
    private final DatePicker activeFromPicker = new DatePicker();
    private final DatePicker activeUntilPicker = new DatePicker();
    private final ComboBox<String> windowStartCombo = new ComboBox<>();
    private final ComboBox<String> windowEndCombo = new ComboBox<>();
    private final ComboBox<String> fixedTimeCombo = new ComboBox<>();
    private final ObservableList<String> fixedTimes = FXCollections.observableArrayList();
    private final Spinner<Integer> intervalSpinner = new Spinner<>(0, 10080, 0, 5);
    private final CheckBox[] weekdayChecks = Arrays.stream(DayOfWeek.values())
        .map(day -> new CheckBox(text("weekday." + day.name().toLowerCase(Locale.ROOT))))
        .toArray(CheckBox[]::new);

    private final TextArea commandArea = new TextArea();
    private final TextField snippetSearchField = new TextField();
    private final ComboBox<SnippetChoice> snippetCombo = new ComboBox<>();
    private final TextArea snippetArgumentsArea = new TextArea();
    private final TextArea aiPromptArea = new TextArea();
    private final ComboBox<String> aiProfileCombo = new ComboBox<>();
    private final CheckBox aiAutoApproveCheck =
        new CheckBox(text("ai.autoApprove"));
    private final Spinner<Integer> swarmParallelismSpinner = new Spinner<>(1, 16, 4);
    private final CheckBox swarmReadOnlyCheck =
        new CheckBox(text("ai.swarmReadOnly"));
    private final CheckBox ptyCheck = new CheckBox(text("pty.enable"));
    private final Spinner<Integer> ptyColumnsSpinner = new Spinner<>(40, 400, 120);
    private final Spinner<Integer> ptyRowsSpinner = new Spinner<>(10, 200, 40);
    private final Spinner<Integer> screenshotIntervalSpinner = new Spinner<>(0, 3600, 10);
    private final CheckBox screenshotOnChangeCheck = new CheckBox(text("pty.onChange"));
    private final Spinner<Integer> maxScreenshotsSpinner = new Spinner<>(1, 500, 30);
    private final Spinner<Integer> runtimeLimitSpinner = new Spinner<>(0, 86_400, 0);
    private final CheckBox runtimeLimitSuccessCheck = new CheckBox(text("pty.limitSuccess"));
    private final TextField localPathField = new TextField();
    private final TextField remotePathField = new TextField();
    private final TextField remoteSourceField = new TextField();
    private final TextField remoteDestinationField = new TextField();
    private final TextField permissionsField = new TextField();
    private final TextField ownerField = new TextField();
    private final TextField groupField = new TextField();
    private final ComboBox<SftpSyncDirection> syncDirectionCombo = new ComboBox<>();
    private final CheckBox sudoCheck = new CheckBox(text("sudo.use"));
    private final CheckBox sudoStagingCheck = new CheckBox(text("sudo.staging"));
    private final TextArea archiveSourcesArea = new TextArea();
    private final TextArea archiveExcludesArea = new TextArea();
    private final TextField archivePathField = new TextField();
    private final ComboBox<JobArchiveFormat> archiveFormatCombo = new ComboBox<>();
    private final Spinner<Integer> archiveCompressionSpinner = new Spinner<>(0, 9, 6, 1);
    private final CheckBox archiveDownloadCheck = new CheckBox(text("archive.downloadAfterCreate"));
    private final TextField archiveDownloadPathField = new TextField();
    private final PasswordField archivePasswordField = new PasswordField();
    private final Label archivePasswordStatusLabel = new Label();
    private final Spinner<Integer> journalRetentionDaysSpinner = new Spinner<>(
        0,
        GlobalSettings.MAX_JOB_SCHEDULER_JOURNAL_RETENTION_DAYS,
        GlobalSettings.DEFAULT_JOB_SCHEDULER_JOURNAL_RETENTION_DAYS,
        1
    );
    private final ComboBox<RsyncDirection> rsyncDirectionCombo = new ComboBox<>();
    private final TextArea rsyncSourcesArea = new TextArea();
    private final TextField rsyncTargetRootField = new TextField();
    private final CheckBox rsyncDeleteCheck = new CheckBox(text("rsync.deleteMissing"));
    private final Map<ActionField, List<javafx.scene.Node>> actionFieldRows = new EnumMap<>(ActionField.class);
    private final TextField journalSearchField = new TextField();
    private final ComboBox<JournalSearchMode> journalSearchModeCombo = new ComboBox<>();
    private final MenuButton journalSearchColumnButton = new MenuButton(text("journal.columns"));
    private final Map<JournalSearchColumn, CheckMenuItem> journalSearchColumnItems = new EnumMap<>(JournalSearchColumn.class);
    private FilteredList<JobJournalEntry> filteredJournal;
    private final List<String> selectedConnectionIds = new ArrayList<>();
    private final List<String> selectedGroupNames = new ArrayList<>();
    private final PauseTransition journalDividerSaveDelay = new PauseTransition(Duration.millis(500));

    private ScheduledJob selectedJob;
    /** "Session journal per run" editor of the selected job; built in {@link #buildJobEditor()}. */
    private AutomationJournalConfigPane sessionJournalPane;
    private javafx.scene.control.TitledPane sessionJournalSection;
    private JobNotificationFormModel notificationModel = JobNotificationFormModel.load(null, List.of());
    private final Map<JobNotificationTrigger, CheckBox> notificationTriggerChecks = new EnumMap<>(JobNotificationTrigger.class);
    private final CheckBox notificationDesktopCheck = new CheckBox(text("notifications.desktop"));
    private final VBox notificationTargetsBox = new VBox(4);
    private final Label notificationWarningLabel = new Label();
    /** Automation journals of JobScheduler jobs, refreshed in the background; read on the FX thread. */
    private List<de.kortty.model.SessionJournalMeta> jobJournals = List.of();
    private final java.util.concurrent.atomic.AtomicBoolean journalMetaRefreshRunning =
        new java.util.concurrent.atomic.AtomicBoolean();
    private TextArea journalDetailArea;
    private Button openSessionJournalButton;
    private String loadedEncryptedArchivePassword;
    private boolean suppressJobSelectionLoad;

    private enum ActionField {
        ACTION,
        COMMAND,
        SNIPPET_SEARCH,
        SNIPPET_SCRIPT,
        SNIPPET_PARAMETERS,
        AI_PROFILE,
        AI_PROMPT,
        AI_AUTO_APPROVE,
        AI_SWARM_PARALLELISM,
        AI_SWARM_READ_ONLY,
        LOCAL_PATH,
        REMOTE_PATH,
        REMOTE_SOURCE,
        REMOTE_DESTINATION,
        PERMISSIONS,
        OWNER,
        GROUP,
        SYNC_DIRECTION,
        SUDO,
        SUDO_STAGING,
        ARCHIVE_SOURCES,
        ARCHIVE_EXCLUDES,
        ARCHIVE_PATH,
        ARCHIVE_FORMAT,
        ARCHIVE_PASSWORD,
        ARCHIVE_COMPRESSION,
        ARCHIVE_DOWNLOAD,
        ARCHIVE_DOWNLOAD_PATH,
        VIRTUAL_TERMINAL,
        RSYNC_DIRECTION,
        RSYNC_SOURCES,
        RSYNC_TARGET_ROOT,
        RSYNC_DELETE
    }

    private enum JournalSearchMode {
        ALL_FIELDS("journal.searchMode.allFields"),
        SELECTED_COLUMNS("journal.searchMode.selectedColumns");

        private final String key;

        JournalSearchMode(String key) {
            this.key = key;
        }

        @Override
        public String toString() {
            return text(key);
        }
    }

    private enum JournalSearchColumn {
        STARTED("journal.column.started", true),
        FINISHED("journal.column.finished", false),
        STATUS("journal.column.status", true),
        JOB("journal.column.job", true),
        SUMMARY("journal.column.summary", true),
        STDOUT("journal.column.stdout", false),
        STDERR("journal.column.stderr", false),
        DETAIL("journal.column.detail", false),
        TRIGGER("journal.column.trigger", false),
        RUN_ID("journal.column.runId", false),
        EXIT_CODE("journal.column.exitCode", false);

        private final String key;
        private final boolean defaultSelected;

        JournalSearchColumn(String key, boolean defaultSelected) {
            this.key = key;
            this.defaultSelected = defaultSelected;
        }

        boolean isDefaultSelected() {
            return defaultSelected;
        }

        @Override
        public String toString() {
            return text(key);
        }
    }

    public JobSchedulerDialog(KorTTYApplication app, Window owner) {
        this.app = app;
        this.schedulerService = app.getJobSchedulerService();
        initOwner(owner);
        initModality(Modality.NONE);
        setTitle(text("title"));
        setResizable(true);
        getDialogPane().setPrefSize(DEFAULT_DIALOG_WIDTH, DEFAULT_DIALOG_HEIGHT);
        getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        buildUi();
        DialogGeometrySupport.restoreWithSettledTracking(this, GlobalSettings::getJobSchedulerDialogGeometry,
            this::saveGeometry);
        schedulerService.addListener(schedulerListener);
        setOnHidden(event -> {
            redraw.stop();
            saveGeometry();
            schedulerService.removeListener(schedulerListener);
        });
        refresh();
    }

    private Button button(String key, Runnable action) {
        Button button = new Button(text(key));
        button.setOnAction(e -> action.run());
        return button;
    }

    // Give toggles the same skin colors as normal and primary buttons in each app design.
    private void styleToggle(ToggleButton toggle) {
        toggle.getStyleClass().add("button");
        toggle.selectedProperty().addListener((o, old, selected) ->
            toggle.pseudoClassStateChanged(PseudoClass.getPseudoClass("default"), selected));
    }

    private void buildUi() {
        redraw.setOnFinished(e -> updateWorkspace());
        listView.setGraphic(ToolbarIcons.create("viewList", listView.textFillProperty(), 17));
        weekView.setGraphic(ToolbarIcons.create("jobs", weekView.textFillProperty(), 17));
        graphView.setGraphic(ToolbarIcons.create("viewMap", graphView.textFillProperty(), 17));
        for (ToggleButton toggle : List.of(listView, weekView, graphView)) {
            styleToggle(toggle);
            toggle.setToggleGroup(views);
            toggle.setOnAction(e -> toggle.setSelected(true));
        }
        listView.setSelected(true);
        views.selectedToggleProperty().addListener((o, old, current) -> {
            if (current != null) updateWorkspace();
        });
        Button add = button("view.new", this::createNewJob);
        add.disableProperty().bind(actionTiles.visibleProperty());
        add.setGraphic(ToolbarIcons.create("add", add.textFillProperty(), 16));
        MenuButton settings = new MenuButton("⚙");
        settings.setAccessibleText(text("view.settings"));
        settings.setTooltip(new Tooltip(text("view.settings")));
        MenuItem hooks = new MenuItem(text("button.webhookTargets"));
        hooks.setOnAction(e -> openWebhookTargets());
        menuBarStatusCheck.setOnAction(e -> saveJobSchedulerMenuStatusPreference());
        MenuItem diagram = new MenuItem(text("button.dependencyDiagram"));
        diagram.setOnAction(e -> openDependencyDiagram());
        settings.getItems().addAll(hooks, menuBarStatusCheck, diagram);
        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        HBox toolbar = new HBox(6, listView, weekView, graphView, gap, add, settings);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        toolbar.setPadding(new Insets(8));

        Button table = button("view.table", this::openJobTable);
        table.setGraphic(ToolbarIcons.create("viewList", table.textFillProperty(), 16));
        table.setMaxWidth(Double.MAX_VALUE);
        sidebar.getChildren().add(table);
        FilteredList<ScheduledJob> filtered = new FilteredList<>(jobs);
        jobsList.setItems(filtered);
        search.setPromptText(text("view.search"));
        search.textProperty().addListener((o, old, value) -> {
            String query = value.strip().toLowerCase(Locale.ROOT);
            suppressJobSelectionLoad = true;
            try {
                filtered.setPredicate(job -> job.getName().toLowerCase(Locale.ROOT).contains(query));
                jobsList.getSelectionModel().clearSelection();
                if (filtered.contains(selectedJob)) jobsList.getSelectionModel().select(selectedJob);
            } finally {
                suppressJobSelectionLoad = false;
            }
        });
        jobsList.setCellFactory(view -> new ListCell<>() {
            @Override
            protected void updateItem(ScheduledJob job, boolean empty) {
                super.updateItem(job, empty);
                setGraphic(null);
                setTooltip(null);
                if (empty || job == null) return;
                Label state = new Label(stateText(job));
                var dot = new javafx.scene.shape.Circle(4, stateColor(job));
                state.setGraphic(dot);
                Label next = new Label(nextRun(job));
                Region space = new Region();
                HBox.setHgrow(space, Priority.ALWAYS);
                VBox row = new VBox(5, heading(job.getName()), new HBox(6, state, space, next));
                row.setPadding(new Insets(6));
                setGraphic(row);
                setTooltip(new Tooltip(job.getName() + "\n" + text("job.column.dependsOn") + "  "
                    + dependencySummary(job) + "\n" + text("job.column.journalTokens") + "  " + jobJournalTokens(job)));
            }
        });
        jobsList.getSelectionModel().selectedItemProperty().addListener((obs, old, job) -> {
            if (!suppressJobSelectionLoad && job != null && job != selectedJob) loadJob(job);
        });
        VBox.setVgrow(jobsList, Priority.ALWAYS);
        sidebar.setPadding(new Insets(10));
        sidebar.setMinWidth(165);
        editor.setMinWidth(340);
        editor.setCenter(buildDetails());
        Label title = heading("");
        title.textProperty().bind(nameField.textProperty());
        title.setStyle("-fx-font-size: 1.4em; -fx-font-weight: bold;");
        Button delete = button("button.delete", this::deleteSelectedJob);
        for (Button control : List.of(delete, chainToggleButton)) {
            control.visibleProperty().bind(actionTiles.visibleProperty().not());
            control.managedProperty().bind(control.visibleProperty());
        }
        chainToggleButton.setOnAction(event -> toggleSelectedChain());
        chainToggleButton.setTooltip(new Tooltip(text("button.chain.tooltip")));
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox header = new HBox(12, title, enabledCheck, spacer, chainToggleButton, delete);
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(10));
        editor.setTop(header);
        MenuItem successors = new MenuItem(text("button.runWithSuccessors"));
        successors.setOnAction(event -> runSelectedJobWithSuccessors());
        MenuButton more = new MenuButton("", null, successors);
        more.setAccessibleText(successors.getText());
        more.setTooltip(new Tooltip(text("button.runWithSuccessors.tooltip")));
        Button runNow = button("button.runNow", this::runSelectedJob);
        HBox run = new HBox(2, runNow, more);
        run.setAlignment(Pos.CENTER);
        save.pseudoClassStateChanged(PseudoClass.getPseudoClass("default"), true);
        save.getStyleClass().add("accent");
        save.setGraphic(ToolbarIcons.create("check", save.textFillProperty(), 16));
        save.setOnAction(event -> saveSelectedJob());
        Button cancel = button("view.cancel", this::discardChanges);
        statusLabel.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(statusLabel, Priority.ALWAYS);
        HBox footer = new HBox(10, statusLabel, run, cancel, save);
        footer.setAlignment(Pos.CENTER_RIGHT);
        footer.setPadding(new Insets(10));
        BorderPane root = new BorderPane(workspace, toolbar, null, footer, null);
        root.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, event -> {
            if (event.isShortcutDown() && event.getCode() == javafx.scene.input.KeyCode.F
                    && sidebar.getParent() != null && listView.isSelected()) {
                search.requestFocus();
                search.selectAll();
                event.consume();
            }
        });
        getDialogPane().setContent(root);
    }

    /** Keep the sortable, five-column comparison view available without widening the sidebar. */
    private void openJobTable() {
        TableView<ScheduledJob> jobsTable = new TableView<>(FXCollections.observableArrayList(jobsList.getItems()));
        jobsTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        TableColumn<ScheduledJob, String> nameColumn = new TableColumn<>(text("job.column.job"));
        nameColumn.setCellValueFactory(cell -> new ReadOnlyStringWrapper(cell.getValue().getName()));
        TableColumn<ScheduledJob, Boolean> enabledColumn = new TableColumn<>(text("job.column.enabled"));
        enabledColumn.setCellValueFactory(cell -> new javafx.beans.property.ReadOnlyObjectWrapper<>(cell.getValue().isEnabled()));
        TableColumn<ScheduledJob, String> nextRunColumn = new TableColumn<>(text("job.column.nextRun"));
        nextRunColumn.setCellValueFactory(cell -> new ReadOnlyStringWrapper(nonBlank(cell.getValue().getNextRunAt(), "")));
        TableColumn<ScheduledJob, String> dependsOnColumn = new TableColumn<>(text("job.column.dependsOn"));
        dependsOnColumn.setCellValueFactory(cell -> new ReadOnlyStringWrapper(dependencySummary(cell.getValue())));
        dependsOnColumn.setCellFactory(column -> new javafx.scene.control.TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item);
                setTooltip(empty || item == null || item.isBlank() ? null : new Tooltip(item));
            }
        });
        TableColumn<ScheduledJob, String> journalTokensColumn = new TableColumn<>(text("job.column.journalTokens"));
        journalTokensColumn.setCellValueFactory(cell -> new ReadOnlyStringWrapper(jobJournalTokens(cell.getValue())));
        jobsTable.getColumns().add(nameColumn);
        jobsTable.getColumns().add(enabledColumn);
        jobsTable.getColumns().add(nextRunColumn);
        jobsTable.getColumns().add(dependsOnColumn);
        jobsTable.getColumns().add(journalTokensColumn);
        if (jobsTable.getItems().contains(selectedJob)) jobsTable.getSelectionModel().select(selectedJob);
        ThemeAwareDialog<ScheduledJob> picker = new ThemeAwareDialog<>();
        picker.initOwner(dialogWindow());
        picker.setTitle(text("view.table"));
        picker.getDialogPane().setPrefSize(920, 480);
        picker.getDialogPane().setContent(jobsTable);
        picker.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        picker.setResultConverter(type -> type == ButtonType.OK ? jobsTable.getSelectionModel().getSelectedItem() : null);
        picker.showAndWait().ifPresent(job -> selectJob(job.getId()));
    }

    private String nextRun(ScheduledJob job) {
        if (job.getNextRunAt() == null) return "";
        try {
            return ZonedDateTime.parse(job.getNextRunAt()).format(DateTimeFormatter.ofPattern("dd.MM. HH:mm"));
        } catch (java.time.DateTimeException ignored) {
            return job.getNextRunAt();
        }
    }

    private String stateText(ScheduledJob job) {
        if (running.contains(job.getId())) return text("status.running");
        if (!job.isEnabled()) return text("view.inactive");
        var entry = latest.get(job.getId());
        if (entry != null && entry.getStatus() != null) {
            switch (entry.getStatus()) {
                case FAILED, BLOCKED, CANCELLED -> {
                    return text("status." + entry.getStatus().name().toLowerCase(Locale.ROOT));
                }
                default -> { }
            }
        }
        return text("enabled");
    }

    private javafx.scene.paint.Color stateColor(ScheduledJob job) {
        if (running.contains(job.getId())) return javafx.scene.paint.Color.DODGERBLUE;
        if (!job.isEnabled()) return javafx.scene.paint.Color.GRAY;
        var entry = latest.get(job.getId());
        return entry == null || entry.getStatus() == null || entry.getStatus() == de.kortty.jobscheduler.JobRunStatus.SUCCESS
            ? javafx.scene.paint.Color.MEDIUMSEAGREEN : javafx.scene.paint.Color.CORAL;
    }

    private void discardChanges() {
        if (!draft) {
            loadJob(selectedJob);
        } else if (schedulerService.getJobs().isEmpty()) {
            closeDialogOrHostTab();
        } else {
            jobs.remove(selectedJob);
            selectedJob = null;
            refresh();
        }
    }

    private void updateWorkspace() {
        redraw.stop();
        if (selectedJob == null || loading) return;
        draft = schedulerService.findJob(selectedJob.getId()).isEmpty();
        actionTiles.setVisible(draft);
        actionTiles.setManaged(draft);
        save.setText(text(draft ? "view.create" : "button.save"));
        updatePreview();
        Node left = listView.isSelected() ? sidebar : visual;
        if (left == visual) {
            if (weekView.isSelected()) {
                JobSchedule schedule = readSchedule();
                schedule.setEnabled(enabledCheck.isSelected());
                visual.week(jobs, selectedJob, schedule, this::selectJob, this::moveTime);
            } else {
                visual.graph(jobs, selectedJob, readSchedule(), dependencyIds, this::selectJob, this::stateText,
                    this::openDependencyDiagram);
            }
        }
        boolean first = draft && jobs.size() == 1 && left == sidebar;
        if (first) {
            workspace.getItems().setAll(editor);
        } else if (workspace.getItems().size() != 2 || workspace.getItems().getFirst() != left) {
            workspace.getItems().setAll(left, editor);
            workspace.setDividerPositions(left == sidebar ? 0.24 : 0.56);
        }
    }

    private void moveTime(String from, String to) {
        if (!JobSchedulerViews.canMove(readSchedule(), from, to)) return;
        if (fixedTimes.isEmpty()) {
            selectTime(windowStartCombo, to, "00:00");
        } else {
            fixedTimes.set(fixedTimes.indexOf(from), to);
            FXCollections.sort(fixedTimes);
        }
        updateWorkspace();
    }


    /** Journal AI tokens (and cost) of all kept runs of the job; empty when it has none. */
    private String jobJournalTokens(ScheduledJob job) {
        if (job == null || job.getId() == null) {
            return "";
        }
        de.kortty.core.AutomationJournalRetention.SourceStats stats = de.kortty.core.AutomationJournalRetention.statsFor(
            jobJournals, de.kortty.model.SessionJournalSourceKind.JOB, job.getId());
        if (stats.runs() == 0) {
            return job.getSessionJournal().isEnabled() ? "0" : "";
        }
        String tokens = de.kortty.core.AiTokenUsageManager.formatCompact(stats.totalTokens());
        return stats.cost() > 0.0
            ? tokens + " · ≈ " + de.kortty.core.AiCostCalculator.format(stats.cost(), stats.currency(), Locale.getDefault())
            : tokens;
    }

    private TabPane buildDetails() {
        actionTab = new Tab(text("tab.action"), buildActionEditor());
        overviewTab = page("view.overview", buildJobEditor());
        Tab journalTab = new Tab(text("tab.journal"), new BorderPane(buildJournalView(),
            new FlowPane(10, 8, new Label(text("job.journal")), journalModeCombo), null, null, null));
        tabs.getTabs().setAll(overviewTab, targetsTab, actionTab, scheduleTab, securityTab, journalTab);
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        return tabs;
    }

    private Tab page(String key, Node content) {
        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        return new Tab(text(key), scroll);
    }

    private Label heading(String title) {
        Label label = new Label(title);
        label.setStyle("-fx-font-weight: bold; -fx-font-size: 1.08em;");
        return label;
    }

    /** Measure and position both columns in the same pass, including during live divider drags. */
    private Region columns(VBox left, VBox right) {
        return new javafx.scene.layout.Pane(left, right) {
            private static final double BREAKPOINT = 710;
            private static final double GAP = 18;
            private static final double PAD = 12;

            @Override
            public javafx.geometry.Orientation getContentBias() {
                return Orientation.HORIZONTAL;
            }

            @Override
            protected double computePrefHeight(double width) {
                double inner = Math.max(240, width - 2 * PAD);
                if (width < BREAKPOINT) {
                    return 2 * PAD + left.prefHeight(inner) + GAP + right.prefHeight(inner);
                }
                double half = (inner - GAP) / 2;
                return 2 * PAD + Math.max(left.prefHeight(half), right.prefHeight(half));
            }

            @Override
            protected double computeMinHeight(double width) {
                return computePrefHeight(width);
            }

            @Override
            protected double computeMinWidth(double height) {
                return 264;
            }

            @Override
            protected void layoutChildren() {
                boolean stacked = getWidth() < BREAKPOINT;
                double inner = getWidth() - 2 * PAD;
                double width = stacked ? inner : (inner - GAP) / 2;
                double height = left.prefHeight(width);
                left.resizeRelocate(PAD, PAD, width, height);
                right.resizeRelocate(stacked ? PAD : PAD + width + GAP, stacked ? PAD + height + GAP : PAD,
                    width, right.prefHeight(width));
            }
        };
    }

    private TextField mirror(TextField original) {
        TextField field = new TextField();
        field.setEditable(original.isEditable());
        field.promptTextProperty().bind(original.promptTextProperty());
        field.textProperty().bindBidirectional(original.textProperty());
        return field;
    }

    private ComboBox<JobActionType> quickAction() {
        ComboBox<JobActionType> type = mirror(actionTypeCombo);
        ToggleGroup group = new ToggleGroup();
        for (JobActionType family : List.of(JobActionType.COMMAND, JobActionType.SNIPPET_SCRIPT,
                JobActionType.AI_AGENT, JobActionType.AI_SWARM, JobActionType.SFTP_DOWNLOAD, JobActionType.RSYNC_SYNC)) {
            String title = switch (family) {
                case SFTP_DOWNLOAD -> "SFTP";
                case RSYNC_SYNC -> "Rsync";
                default -> type.getConverter().toString(family);
            };
            ToggleButton tile = new ToggleButton(title);
            styleToggle(tile);
            String icon = switch (family) {
                case COMMAND -> "terminal";
                case SNIPPET_SCRIPT -> "snippetEditor";
                case AI_AGENT -> "ai";
                case AI_SWARM -> "teamwork";
                case SFTP_DOWNLOAD -> "sftp";
                default -> "sync";
            };
            tile.setGraphic(ToolbarIcons.create(icon, tile.textFillProperty(), 24));
            tile.setContentDisplay(javafx.scene.control.ContentDisplay.TOP);
            tile.setGraphicTextGap(8);
            tile.setMinWidth(105);
            tile.setPadding(new Insets(10, 12, 10, 12));
            tile.setToggleGroup(group);
            tile.setOnAction(e -> {
                tile.setSelected(true);
                if (family != JobActionType.SFTP_DOWNLOAD || !type.getValue().name().startsWith("SFTP_")) {
                    type.setValue(family);
                }
            });
            type.valueProperty().addListener((o, old, value) -> {
                if (value == family || (family == JobActionType.SFTP_DOWNLOAD && value != null
                        && value.name().startsWith("SFTP_"))) tile.setSelected(true);
            });
            tile.setSelected(type.getValue() == family);
            actionTiles.getChildren().add(tile);
        }
        actionTiles.setPadding(new Insets(12, 12, 0, 12));
        actionTiles.setVisible(false);
        actionTiles.setManaged(false);
        return type;
    }

    private TextArea mirror(TextArea original) {
        TextArea field = new TextArea();
        field.setPrefRowCount(2);
        field.textProperty().bindBidirectional(original.textProperty());
        return field;
    }

    private CheckBox mirror(CheckBox original) {
        CheckBox field = new CheckBox(original.getText());
        field.setWrapText(true);
        field.selectedProperty().bindBidirectional(original.selectedProperty());
        return field;
    }

    private <T> ComboBox<T> mirror(ComboBox<T> original) {
        ComboBox<T> field = new ComboBox<>();
        field.itemsProperty().bind(original.itemsProperty());
        field.converterProperty().bind(original.converterProperty());
        field.promptTextProperty().bind(original.promptTextProperty());
        field.valueProperty().bindBidirectional(original.valueProperty());
        field.setMaxWidth(Double.MAX_VALUE);
        return field;
    }

    private VBox quickFields() {
        VBox fields = new VBox(6);
        for (ActionField field : ActionField.values()) {
            Node input = switch (field) {
                case COMMAND -> mirror(commandArea);
                case SNIPPET_SCRIPT -> mirror(snippetCombo);
                case AI_PROFILE -> mirror(aiProfileCombo);
                case AI_PROMPT -> mirror(aiPromptArea);
                case AI_AUTO_APPROVE -> mirror(aiAutoApproveCheck);
                case AI_SWARM_READ_ONLY -> mirror(swarmReadOnlyCheck);
                case REMOTE_PATH -> mirror(remotePathField);
                case LOCAL_PATH -> mirror(localPathField);
                case REMOTE_SOURCE -> mirror(remoteSourceField);
                case REMOTE_DESTINATION -> mirror(remoteDestinationField);
                case SYNC_DIRECTION -> mirror(syncDirectionCombo);
                case RSYNC_DIRECTION -> mirror(rsyncDirectionCombo);
                case RSYNC_SOURCES -> mirror(rsyncSourcesArea);
                case RSYNC_TARGET_ROOT -> mirror(rsyncTargetRootField);
                case RSYNC_DELETE -> mirror(rsyncDeleteCheck);
                case ARCHIVE_SOURCES -> mirror(archiveSourcesArea);
                case ARCHIVE_PATH -> mirror(archivePathField);
                case OWNER -> mirror(ownerField);
                case GROUP -> mirror(groupField);
                case PERMISSIONS -> mirror(permissionsField);
                default -> null;
            };
            if (input == null) continue;
            var row = actionFieldRows.get(field);
            Label label = new Label();
            label.textProperty().bind(((Label) row.getFirst()).textProperty());
            label.setLabelFor(input);
            VBox pair = new VBox(4, label, input);
            pair.visibleProperty().bind(row.getFirst().visibleProperty());
            pair.managedProperty().bind(pair.visibleProperty());
            fields.getChildren().add(pair);
        }
        return fields;
    }

    private FlowPane weekdays() {
        FlowPane days = new FlowPane(4, 4);
        for (CheckBox check : weekdayChecks) {
            ToggleButton day = new ToggleButton(check.getText());
            styleToggle(day);
            day.selectedProperty().bindBidirectional(check.selectedProperty());
            days.getChildren().add(day);
        }
        CheckBox all = new CheckBox(text("weekday.all"));
        all.setOnAction(e -> {
            boolean selected = all.isSelected();
            for (CheckBox day : weekdayChecks) day.setSelected(selected);
        });
        for (CheckBox day : weekdayChecks) {
            day.selectedProperty().addListener((o, old, selected) ->
                all.setSelected(Arrays.stream(weekdayChecks).allMatch(CheckBox::isSelected)));
        }
        days.getChildren().add(all);
        return days;
    }

    private FlowPane quickTime() {
        ComboBox<String> time = new ComboBox<>(windowStartCombo.getItems());
        InvalidationListener sync = change -> {
            time.setDisable(fixedTimes.size() > 1 || intervalEnabled.isSelected());
            time.setValue(fixedTimes.isEmpty() ? windowStartCombo.getValue() : fixedTimes.getFirst());
        };
        windowStartCombo.valueProperty().addListener(sync);
        fixedTimes.addListener(sync);
        intervalEnabled.selectedProperty().addListener(sync);
        sync.invalidated(null);
        time.setOnAction(e -> {
            if (loading || time.isDisabled() || time.getValue() == null) return;
            if (fixedTimes.isEmpty()) windowStartCombo.setValue(time.getValue());
            else if (!time.getValue().equals(fixedTimes.getFirst())) fixedTimes.set(0, time.getValue());
        });
        Label summary = new Label();
        summary.setWrapText(true);
        InvalidationListener showTimes = change -> summary.setText(fixedTimes.size() > 1
            ? String.join(", ", fixedTimes) : "");
        fixedTimes.addListener(showTimes);
        return new FlowPane(8, 6, new Label(text("view.time")), time, summary);
    }

    private void updatePreview() {
        if (loading) return;
        JobSchedule schedule = readSchedule();
        schedule.setEnabled(enabledCheck.isSelected());
        JobScheduleCalculator calculator = new JobScheduleCalculator();
        ZonedDateTime cursor = ZonedDateTime.now();
        List<String> times = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            var next = calculator.nextRunAfter(schedule, cursor);
            if (next.isEmpty()) break;
            cursor = next.get();
            times.add(text("weekday." + cursor.getDayOfWeek().name().toLowerCase(Locale.ROOT))
                + "   " + cursor.format(DateTimeFormatter.ofPattern("dd.MM.yyyy   HH:mm")));
        }
        preview.setText(times.isEmpty() ? text("view.none") : String.join("\n\n", times));
        quickPreview.setText(preview.getText());
    }


    private VBox buildJobEditor() {
        intervalSpinner.setEditable(true);
        List<String> timeValues = timeValues();
        windowStartCombo.getItems().setAll(timeValues);
        windowEndCombo.getItems().setAll(timeValues);
        fixedTimeCombo.getItems().setAll(timeValues);
        configureCompactTimeCombo(windowStartCombo);
        configureCompactTimeCombo(windowEndCombo);
        windowStartCombo.getSelectionModel().select("00:00");
        windowEndCombo.getSelectionModel().select("23:59");
        fixedTimeCombo.getSelectionModel().select("00:00");
        connectionSummaryField.setEditable(false);
        connectionSummaryField.setPromptText(text("target.noneSelected"));
        journalModeCombo.getItems().setAll(JournalDetailMode.values());
        journalModeCombo.setConverter(localizedEnumConverter("journalMode."));
        journalModeCombo.getSelectionModel().select(JournalDetailMode.LIMITED_REDACTED);
        hostKeyVerificationWarningLabel.setWrapText(true);
        hostKeyVerificationWarningLabel.visibleProperty().bind(hostKeyVerificationDisabledCheck.selectedProperty());
        hostKeyVerificationWarningLabel.managedProperty().bind(hostKeyVerificationWarningLabel.visibleProperty());
        hostKeyVerificationDisabledCheck.selectedProperty().addListener((obs, oldValue, newValue) -> updateHostKeyLabel());
        Button selectTargetsButton = new Button(text("button.select"));
        selectTargetsButton.setGraphic(iconLabel("\uD83D\uDD0C", 16));
        selectTargetsButton.setOnAction(event -> selectTargets());
        HBox connectionBox = new HBox(8, connectionSummaryField, selectTargetsButton);
        HBox.setHgrow(connectionSummaryField, Priority.ALWAYS);
        Button workingDirectoryButton = new Button(text("button.browse"));
        workingDirectoryButton.setGraphic(iconLabel("\uD83D\uDCC1", 16));
        workingDirectoryButton.setOnAction(event -> selectRemoteDirectory(workingDirectoryField, true));
        HBox workingDirectoryBox = fieldButtonBox(workingDirectoryField, workingDirectoryButton);
        Button addFixedTimeButton = new Button(text("button.add"));
        addFixedTimeButton.setGraphic(iconLabel("\u2795", 16));
        addFixedTimeButton.setOnAction(event -> addFixedTime());
        FlowPane chips = new FlowPane(6, 6);
        fixedTimes.addListener((InvalidationListener) change -> {
            chips.getChildren().clear();
            for (String time : fixedTimes) {
                Button chip = new Button(time + "  ×");
                chip.setAccessibleText(text("button.remove") + " " + time);
                chip.setOnAction(e -> fixedTimes.remove(time));
                chips.getChildren().add(chip);
            }
        });
        targetTagExpression.setPromptText("production AND NOT maintenance");
        targetTagExpression.textProperty().addListener((observable, old, value) -> updateHostKeyLabel());
        targetsTab = page("view.targets", padded(new VBox(10, heading(text("job.connection")), connectionBox,
            new Label(text("job.tagExpression")), targetTagExpression, new Label(text("job.workingDirectory")),
            workingDirectoryBox, hostKeyLabel)));

        intervalSpinner.disableProperty().bind(intervalEnabled.selectedProperty().not());
        activeFromPicker.disableProperty().bind(fromEnabled.selectedProperty().not());
        activeUntilPicker.disableProperty().bind(untilEnabled.selectedProperty().not());
        intervalEnabled.setOnAction(e -> {
            if (intervalEnabled.isSelected() && intervalSpinner.getValue() == 0) {
                intervalSpinner.getValueFactory().setValue(30);
            }
        });
        VBox timing = new VBox(12, heading(text("view.schedule")), weekdays(),
            new Label(text("job.fixedTimes")), new HBox(8, fixedTimeCombo, addFixedTimeButton), chips,
            new FlowPane(10, 8, new Label(text("job.windowStart")), windowStartCombo,
                new Label(text("job.windowEnd")), windowEndCombo),
            new FlowPane(10, 8, intervalEnabled, intervalSpinner),
            new FlowPane(10, 8, fromEnabled, activeFromPicker),
            new FlowPane(10, 8, untilEnabled, activeUntilPicker));
        scheduleTab = page("view.schedule", columns(timing, new VBox(12, heading(text("view.preview")), preview)));
        InvalidationListener listener = change -> {
            updatePreview();
            if (!loading && !listView.isSelected()) redraw.playFromStart();
        };
        for (var check : weekdayChecks) check.selectedProperty().addListener(listener);
        for (javafx.beans.Observable source : List.<javafx.beans.Observable>of(fixedTimes, activeFromPicker.valueProperty(),
                activeUntilPicker.valueProperty(), windowStartCombo.valueProperty(), windowEndCombo.valueProperty(),
                intervalEnabled.selectedProperty(), fromEnabled.selectedProperty(), untilEnabled.selectedProperty(),
                intervalSpinner.valueProperty(), enabledCheck.selectedProperty())) {
            source.addListener(listener);
        }

        Button pinButton = new Button(text("hostKey.confirm"));
        pinButton.setGraphic(iconLabel("\uD83D\uDD12", 16));
        pinButton.setOnAction(event -> pinHostKey());
        Button serverSudoButton = new Button(text("sudo.setServer"));
        serverSudoButton.setGraphic(iconLabel("\uD83D\uDD11", 16));
        serverSudoButton.setOnAction(event -> setServerSudoPassword());
        Button groupSudoButton = new Button(text("sudo.setGroup"));
        groupSudoButton.setGraphic(iconLabel("\uD83D\uDD11", 16));
        groupSudoButton.setOnAction(event -> setGroupSudoPassword());
        FlowPane securityButtons = new FlowPane(8, 8, pinButton, serverSudoButton, groupSudoButton);

        sessionJournalPane = new AutomationJournalConfigPane(this::dialogWindow, this::estimateJournalCost);
        sessionJournalPane.setOnChange(this::updateSessionJournalSectionTitle);
        sessionJournalSection = new javafx.scene.control.TitledPane(text("sessionJournal.title"), sessionJournalPane);
        sessionJournalSection.setExpanded(false);
        // The state badge sits right of the title so it is visible while the section is collapsed.
        sessionJournalSection.setContentDisplay(javafx.scene.control.ContentDisplay.RIGHT);
        sessionJournalSection.setGraphicTextGap(10);
        updateSessionJournalSectionTitle();

        Label keyStatus = new Label();
        keyStatus.textProperty().bind(hostKeyLabel.textProperty());
        keyStatus.setWrapText(true);
        hostKeyVerificationDisabledCheck.setWrapText(true);
        securityTab = page("view.security", padded(new VBox(12, heading(text("view.security")), keyStatus,
            securityButtons, hostKeyVerificationDisabledCheck, hostKeyVerificationWarningLabel)));
        VBox general = new VBox(7, new Label(text("job.name")), nameField, new Label(text("job.connection")),
            fieldButtonBox(mirror(connectionSummaryField), button("button.select", this::selectTargets)),
            new Label(text("action.type")), quickAction());
        general.getChildren().addAll(quickFields(), button("view.editAction", () -> tabs.getSelectionModel().select(actionTab)));
        VBox times = new VBox(10, heading(text("view.schedule")), weekdays(), quickTime(),
            button("view.editSchedule", () -> tabs.getSelectionModel().select(scheduleTab)),
            heading(text("view.preview")), quickPreview);
        VBox advanced = new VBox(6, buildDependenciesSection(), buildRollingSection(),
            buildNotificationsSection(), sessionJournalSection);
        advanced.setPadding(new Insets(0, 12, 12, 12));
        var options = new javafx.scene.control.TitledPane(I18n.get("ai.rag.advanced"), advanced);
        options.setAnimated(false);
        options.setExpanded(true);
        actionTiles.visibleProperty().addListener((o, old, creating) -> options.setExpanded(!creating));
        return new VBox(6, actionTiles, columns(general, times), options);
    }

    private javafx.scene.control.TitledPane buildRollingSection() {
        GridPane grid = formGrid();
        addRow(grid, 0, text("rolling.batchSize"), rollingBatchSize);
        addRow(grid, 1, text("rolling.health"), rollingHealthCommand);
        addRow(grid, 2, text("rolling.rollback"), rollingRollbackCommand);
        grid.disableProperty().bind(rollingCheck.selectedProperty().not());
        Label explanation = new Label(text("rolling.help"));
        explanation.setWrapText(true);
        var section = new javafx.scene.control.TitledPane(text("rolling.title"),
            new VBox(8, rollingCheck, explanation, grid));
        section.setExpanded(false);
        return section;
    }

    /** The jobs this job depends on, how they gate it, and how old their success may be. */
    private javafx.scene.control.TitledPane buildDependenciesSection() {
        dependencyList.setPrefHeight(110);
        dependencyList.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        dependencyList.setPlaceholder(new Label(text("dependencies.none")));
        dependencyList.setCellFactory(list -> new javafx.scene.control.ListCell<>() {
            @Override
            protected void updateItem(String jobId, boolean empty) {
                super.updateItem(jobId, empty);
                setText(empty || jobId == null ? null : jobNameFor(jobId));
            }
        });
        dependencyIds.addListener((javafx.collections.ListChangeListener<String>) change -> {
            updateDependenciesSectionTitle();
            if (!loading && graphView.isSelected()) redraw.playFromStart();
        });
        Button addButton = new Button(text("button.addEllipsis"));
        addButton.setGraphic(iconLabel("\u2795", 16));
        addButton.setOnAction(event -> addDependencies());
        Button removeButton = new Button(text("button.remove"));
        removeButton.setGraphic(iconLabel("\u2715", 16));
        removeButton.setOnAction(event -> dependencyIds.removeAll(
            new ArrayList<>(dependencyList.getSelectionModel().getSelectedItems())));
        removeButton.disableProperty().bind(dependencyList.getSelectionModel().selectedItemProperty().isNull());
        VBox listButtons = new VBox(8, addButton, removeButton);
        HBox listBox = new HBox(8, dependencyList, listButtons);
        HBox.setHgrow(dependencyList, Priority.ALWAYS);

        dependencyModeCombo.getItems().setAll(JobDependencyMode.values());
        dependencyModeCombo.setConverter(localizedEnumConverter("dependencies.mode."));
        dependencyModeCombo.getSelectionModel().select(JobDependencyMode.GATE);
        Label modeHint = new Label();
        modeHint.setWrapText(true);
        modeHint.textProperty().bind(javafx.beans.binding.Bindings.createStringBinding(
            () -> text("dependencies.mode." + (dependencyModeCombo.getValue() == JobDependencyMode.CHAIN ? "chain" : "gate") + ".hint"),
            dependencyModeCombo.valueProperty()));
        dependencyMaxAgeSpinner.setEditable(true);
        dependencyMaxAgeSpinner.setTooltip(new Tooltip(text("dependencies.maxAge.tooltip")));

        GridPane grid = formGrid();
        int row = 0;
        addRow(grid, row++, text("dependencies.jobs"), listBox);
        addRow(grid, row++, text("dependencies.mode"), dependencyModeCombo);
        addRow(grid, row++, "", modeHint);
        addRow(grid, row++, text("dependencies.maxAge"), dependencyMaxAgeSpinner);

        dependenciesSection = new javafx.scene.control.TitledPane(text("dependencies.title"), grid);
        dependenciesSection.setExpanded(false);
        updateDependenciesSectionTitle();
        return dependenciesSection;
    }

    private void updateDependenciesSectionTitle() {
        if (dependenciesSection == null) {
            return;
        }
        dependenciesSection.setText(dependencyIds.isEmpty()
            ? text("dependencies.title")
            : text("dependencies.titleCount", dependencyIds.size()));
    }

    /** Lets the user pick further predecessors; jobs that would close a cycle are not offered. */
    private void addDependencies() {
        String jobId = selectedJob != null ? selectedJob.getId() : null;
        JobDependencyGraph graph = schedulerService.getDependencyGraph();
        List<ScheduledJob> candidates = graph.allowedPredecessors(jobId).stream()
            .filter(job -> !dependencyIds.contains(job.getId()))
            .toList();
        if (candidates.isEmpty()) {
            showInfo(text("dependencies.add.title"), text("dependencies.add.noCandidates"));
            return;
        }
        ListView<ScheduledJob> choices = new ListView<>(FXCollections.observableArrayList(candidates));
        choices.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        choices.setPrefSize(420, 280);
        choices.setCellFactory(list -> new javafx.scene.control.ListCell<>() {
            @Override
            protected void updateItem(ScheduledJob job, boolean empty) {
                super.updateItem(job, empty);
                setText(empty || job == null ? null : job.getName());
            }
        });
        Dialog<List<String>> picker = new Dialog<>();
        DialogThemeHelper.applyTheme(picker);
        picker.initOwner(dialogWindow());
        picker.setTitle(text("dependencies.add.title"));
        picker.setHeaderText(text("dependencies.add.header"));
        picker.getDialogPane().setContent(choices);
        picker.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        picker.setResultConverter(button -> button == ButtonType.OK
            ? choices.getSelectionModel().getSelectedItems().stream().map(ScheduledJob::getId).toList()
            : null);
        picker.showAndWait().ifPresent(selected -> selected.stream()
            .filter(id -> !dependencyIds.contains(id))
            .forEach(dependencyIds::add));
    }

    private String jobNameFor(String jobId) {
        return jobs.stream()
            .filter(job -> job.getId().equals(jobId))
            .map(ScheduledJob::getName)
            .findFirst()
            .orElse(jobId);
    }

    /** Table text: the predecessors' names, prefixed with the job's dependency mode. */
    private String dependencySummary(ScheduledJob job) {
        if (job == null || !job.hasDependencies()) {
            return "";
        }
        String names = String.join(", ", job.getDependsOnJobIds().stream().map(this::jobNameFor).toList());
        return (job.getDependencyMode() == JobDependencyMode.CHAIN ? "\u26D3 " : "\uD83D\uDD12 ") + names;
    }

    /** "Disable chain" while the selected job is enabled, "Enable chain" otherwise. */
    private void updateChainToggleButton() {
        boolean saved = selectedJob != null && schedulerService.findJob(selectedJob.getId()).isPresent();
        chainToggleButton.setDisable(!saved);
        chainToggleButton.setText(text(saved && !selectedJob.isEnabled() ? "button.chainEnable" : "button.chainDisable"));
    }

    /** Enables or disables the selected job together with every job that depends on it. */
    private void toggleSelectedChain() {
        if (!saveSelectedJob()) return;
        if (selectedJob == null || schedulerService.findJob(selectedJob.getId()).isEmpty()) {
            return;
        }
        boolean enable = !selectedJob.isEnabled();
        List<ScheduledJob> chain = schedulerService.getChain(selectedJob.getId());
        StringBuilder names = new StringBuilder();
        for (ScheduledJob job : chain) {
            names.append("\n\u2022 ").append(job.getName());
        }
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION, "", ButtonType.OK, ButtonType.CANCEL);
        DialogThemeHelper.applyTheme(confirm);
        confirm.initOwner(dialogWindow());
        confirm.setTitle(text(enable ? "chain.enable.title" : "chain.disable.title"));
        confirm.setHeaderText(null);
        confirm.setContentText(text(enable ? "chain.enable.message" : "chain.disable.message", names.toString()));
        if (confirm.showAndWait().filter(ButtonType.OK::equals).isEmpty()) {
            return;
        }
        try {
            schedulerService.setChainEnabled(selectedJob.getId(), enable);
            // The form shows the job being edited; keep it in step so the next Save does not undo this.
            enabledCheck.setSelected(selectedJob.isEnabled());
            refresh();
        } catch (Exception e) {
            showError(text("error.saveJob"), e.getMessage());
        }
    }

    private void openDependencyDiagram() {
        String focus = selectedJob != null && schedulerService.findJob(selectedJob.getId()).isPresent()
            ? selectedJob.getId()
            : null;
        new JobDependencyDiagramDialog(app, dialogWindow(), focus).show();
    }

    /** Asks before a manual start whose predecessors are not satisfied; true to go ahead. */
    private boolean confirmUnsatisfiedDependencies(ScheduledJob job) {
        JobDependencyGraph.DependencyCheck check = schedulerService.checkDependencies(job.getId());
        if (check.satisfied()) {
            return true;
        }
        StringBuilder reasons = new StringBuilder();
        for (JobDependencyGraph.Blocker blocker : check.blockers()) {
            reasons.append("\n\u2022 ").append(describeBlocker(blocker));
        }
        Alert confirm = new Alert(Alert.AlertType.WARNING, "", ButtonType.OK, ButtonType.CANCEL);
        DialogThemeHelper.applyTheme(confirm);
        confirm.initOwner(dialogWindow());
        confirm.setTitle(text("dependencies.unsatisfied.title"));
        confirm.setHeaderText(text("dependencies.unsatisfied.header", job.getName()));
        confirm.setContentText(text("dependencies.unsatisfied.message", reasons.toString()));
        return confirm.showAndWait().filter(ButtonType.OK::equals).isPresent();
    }

    private String describeBlocker(JobDependencyGraph.Blocker blocker) {
        String status = blocker.lastStatus() != null
            ? text("status." + blocker.lastStatus().name().toLowerCase(Locale.ROOT))
            : "";
        return text("dependencies.reason." + blocker.reason().name().toLowerCase(Locale.ROOT), blocker.jobName(), status);
    }

    /** The job's notification triggers, the desktop toggle and its webhook targets. */
    private javafx.scene.control.TitledPane buildNotificationsSection() {
        HBox triggerBox = new HBox(12);
        triggerBox.setAlignment(Pos.CENTER_LEFT);
        for (JobNotificationTrigger trigger : JobNotificationTrigger.values()) {
            CheckBox check = new CheckBox(text("notifications.trigger." + trigger.name().toLowerCase(Locale.ROOT)));
            check.setOnAction(event -> {
                notificationModel.setTrigger(trigger, check.isSelected());
                updateNotificationWarning();
            });
            notificationTriggerChecks.put(trigger, check);
            triggerBox.getChildren().add(check);
        }
        notificationDesktopCheck.setOnAction(event -> {
            notificationModel.setDesktop(notificationDesktopCheck.isSelected());
            updateNotificationWarning();
        });
        Button manageButton = new Button(text("button.webhookTargets"));
        manageButton.setOnAction(event -> openWebhookTargets());
        notificationWarningLabel.setWrapText(true);
        notificationWarningLabel.managedProperty().bind(notificationWarningLabel.visibleProperty());
        Label webhooksLabel = new Label(text("notifications.webhooks"));
        VBox content = new VBox(8,
            new Label(text("notifications.triggers")),
            triggerBox,
            notificationDesktopCheck,
            webhooksLabel,
            notificationTargetsBox,
            manageButton,
            notificationWarningLabel);
        javafx.scene.control.TitledPane section = new javafx.scene.control.TitledPane(text("notifications.title"), content);
        section.setExpanded(false);
        syncNotificationControls();
        return section;
    }

    /** Mirrors {@link #notificationModel} into the section's controls. */
    private void syncNotificationControls() {
        notificationTriggerChecks.forEach((trigger, check) -> check.setSelected(notificationModel.isTrigger(trigger)));
        notificationDesktopCheck.setSelected(notificationModel.isDesktop());
        notificationTargetsBox.getChildren().clear();
        List<JobNotificationFormModel.TargetOption> options = notificationModel.targets();
        if (options.isEmpty()) {
            notificationTargetsBox.getChildren().add(new Label(text("notifications.noTargets")));
        }
        for (JobNotificationFormModel.TargetOption option : options) {
            CheckBox check = new CheckBox(option.label() + " · "
                + text("webhook.format." + option.format().name().toLowerCase(Locale.ROOT))
                + (option.enabled() ? "" : " " + text("webhook.disabledSuffix")));
            check.setSelected(notificationModel.isTargetSelected(option.id()));
            check.setOnAction(event -> {
                notificationModel.setTargetSelected(option.id(), check.isSelected());
                updateNotificationWarning();
            });
            notificationTargetsBox.getChildren().add(check);
        }
        updateNotificationWarning();
    }

    private void updateNotificationWarning() {
        List<String> warnings = notificationModel.warningKeys(de.kortty.policy.PolicyManager.effective());
        notificationWarningLabel.setText(String.join("\n", warnings.stream().map(I18n::get).toList()));
        notificationWarningLabel.setVisible(!warnings.isEmpty());
    }

    private void openWebhookTargets() {
        String jobName = selectedJob != null ? selectedJob.getName() : nameField.getText();
        new WebhookTargetsDialog(app, dialogWindow(), jobName).showAndWait();
        notificationModel.setAvailableTargets(schedulerService.getWebhookTargets());
        syncNotificationControls();
    }

    private Window dialogWindow() {
        return getDialogPane().getScene() != null ? getDialogPane().getScene().getWindow() : getOwner();
    }

    private void updateSessionJournalSectionTitle() {
        if (sessionJournalSection == null) {
            return;
        }
        sessionJournalSection.setText(text("sessionJournal.title"));
        sessionJournalSection.setGraphic(sessionJournalStateBadge(sessionJournalPane.isJournalEnabled()));
    }

    /** "ACTIVE" in green or "DISABLED" in red — readable at a glance in every theme. */
    static Label sessionJournalStateBadge(boolean enabled) {
        return SessionJournalStateBadge.create(enabled);
    }

    private void loadSessionJournal(ScheduledJob job) {
        GlobalSettings settings = app.getGlobalSettingsManager() != null ? app.getGlobalSettingsManager().getSettings() : null;
        sessionJournalPane.setProfiles(settings != null ? settings.getAiProfiles() : List.of());
        sessionJournalPane.setPolicy(de.kortty.core.AutomationJournalPolicy.current());
        sessionJournalPane.load(job.getSessionJournal());
        sessionJournalSection.setExpanded(job.getSessionJournal().isEnabled());
        updateSessionJournalSectionTitle();
        updateSessionJournalStats();
    }

    /** "Last run: 3 journals · 8.2k tokens … · Kept: 11 runs · 96k tokens · 412 MB" for the selected job. */
    private void updateSessionJournalStats() {
        if (sessionJournalPane == null) {
            return;
        }
        if (selectedJob == null || selectedJob.getId() == null) {
            sessionJournalPane.setStatsText(null);
            return;
        }
        de.kortty.core.AutomationJournalRetention.SourceStats stats = de.kortty.core.AutomationJournalRetention.statsFor(
            jobJournals, de.kortty.model.SessionJournalSourceKind.JOB, selectedJob.getId());
        if (stats.runs() == 0) {
            sessionJournalPane.setStatsText(selectedJob.getSessionJournal().isEnabled() ? text("sessionJournal.stats.none") : null);
            return;
        }
        sessionJournalPane.setStatsText(text("sessionJournal.stats",
            stats.newestRunJournals(),
            tokensAndCost(stats.newestRunTokens(), stats.newestRunCost(), stats.currency()),
            stats.runs(),
            tokensAndCost(stats.totalTokens(), stats.cost(), stats.currency()),
            formatMegabytes(stats.bytes())));
    }

    private static String tokensAndCost(long tokens, double cost, String currency) {
        String text = text("sessionJournal.tokens", de.kortty.core.AiTokenUsageManager.formatCompact(tokens));
        if (cost > 0.0) {
            text += " · ≈ " + de.kortty.core.AiCostCalculator.format(cost, currency, Locale.getDefault());
        }
        return text;
    }

    private static String formatMegabytes(long bytes) {
        return String.format(Locale.getDefault(), "%.1f MB", bytes / (1024.0 * 1024.0));
    }

    /** Cost estimate for the warning: history of this job, its schedule and its targets. */
    private de.kortty.core.AutomationJournalCostEstimator.Estimate estimateJournalCost(
            de.kortty.model.AutomationJournalConfig config) {
        GlobalSettings settings = app.getGlobalSettingsManager() != null ? app.getGlobalSettingsManager().getSettings() : null;
        de.kortty.model.AiProfile profile = de.kortty.core.SessionJournalAiSupport.resolveAutomationProfile(
            settings, config.getAiProfileId());
        return de.kortty.core.AutomationJournalCostEstimator.estimate(
            jobJournals,
            de.kortty.model.SessionJournalSourceKind.JOB,
            selectedJob != null ? selectedJob.getId() : null,
            config,
            countSelectedTargets(),
            runsPerDay(readSchedule()),
            profile,
            settings,
            virtualTerminalScreenshotsPerRun());
    }

    /** Screenshots a run may take per server when the action runs in the virtual terminal. */
    private int virtualTerminalScreenshotsPerRun() {
        try {
            JobAction action = readAction(false);
            boolean terminalAction = action.getType() == JobActionType.COMMAND
                || action.getType() == JobActionType.SNIPPET_SCRIPT;
            return terminalAction && action.isPtyEnabled() ? action.effectiveMaxScreenshots() : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    private int countSelectedTargets() {
        ScheduledJob probe = new ScheduledJob();
        probe.setTargetConnectionIds(selectedConnectionIds);
        probe.setTargetTagExpression(targetTagExpression.getText());
        probe.setTargetGroupNames(selectedGroupNames);
        try {
            return Math.max(1, new de.kortty.jobscheduler.JobSchedulerConnectionResolver(app).resolveTargets(probe).size());
        } catch (Exception e) {
            return Math.max(1, selectedConnectionIds.size());
        }
    }

    /** Average runs per day of {@code schedule} over the coming week; null when it never runs. */
    static Double runsPerDay(JobSchedule schedule) {
        if (schedule == null) {
            return null;
        }
        de.kortty.jobscheduler.JobScheduleCalculator calculator = new de.kortty.jobscheduler.JobScheduleCalculator();
        java.time.ZonedDateTime now = java.time.ZonedDateTime.now();
        java.time.ZonedDateTime end = now.plusDays(7);
        java.time.ZonedDateTime cursor = now;
        int runs = 0;
        while (runs < 7 * 1440) {
            Optional<java.time.ZonedDateTime> next = calculator.nextRunAfter(schedule, cursor);
            if (next.isEmpty() || next.get().isAfter(end)) {
                break;
            }
            runs++;
            cursor = next.get();
        }
        return runs == 0 ? null : runs / 7.0;
    }

    /** Re-reads the job journals' metadata off the FX thread, then refreshes every view that shows it. */
    private void refreshJobJournals() {
        de.kortty.core.SessionJournalService service = app.getSessionJournalService();
        if (service == null || !journalMetaRefreshRunning.compareAndSet(false, true)) {
            return;
        }
        GlobalSettings settings = app.getGlobalSettingsManager() != null ? app.getGlobalSettingsManager().getSettings() : null;
        java.util.concurrent.CompletableFuture.supplyAsync(() -> {
            try {
                return service.listJournals(settings).stream()
                    .filter(meta -> meta.getEffectiveSourceKind() == de.kortty.model.SessionJournalSourceKind.JOB)
                    .toList();
            } catch (Exception e) {
                return List.<de.kortty.model.SessionJournalMeta>of();
            }
        }).whenComplete((metas, error) -> Platform.runLater(() -> {
            journalMetaRefreshRunning.set(false);
            jobJournals = metas != null ? metas : List.of();
            jobsList.refresh();
            journalTable.refresh();
            updateSessionJournalStats();
            showJournalEntryDetails(journalTable.getSelectionModel().getSelectedItem());
        }));
    }

    private de.kortty.model.SessionJournalMeta journalMeta(String directory) {
        if (directory == null) {
            return null;
        }
        java.nio.file.Path key = java.nio.file.Path.of(directory).toAbsolutePath().normalize();
        for (de.kortty.model.SessionJournalMeta meta : jobJournals) {
            if (meta.getDirectory() != null && meta.getDirectory().toAbsolutePath().normalize().equals(key)) {
                return meta;
            }
        }
        return null;
    }

    /** "2 · 8.2k tokens", "identical to an earlier run", "deleted" or empty for the run-history column. */
    private String sessionJournalCell(JobJournalEntry entry) {
        if (entry == null) {
            return "";
        }
        if (entry.getSessionJournalDirs().isEmpty()) {
            return entry.getDuplicateOfJournalDirs().isEmpty() ? "" : text("journal.sessionJournal.duplicate");
        }
        int existing = 0;
        long tokens = 0;
        double cost = 0.0;
        String currency = null;
        for (String dir : entry.getSessionJournalDirs()) {
            de.kortty.model.SessionJournalMeta meta = journalMeta(dir);
            if (meta != null) {
                existing++;
                tokens += meta.getAiTotalTokens();
                cost += meta.getAiCost();
                currency = currency != null ? currency : meta.getAiCostCurrency();
            }
        }
        if (existing == 0) {
            return text("journal.sessionJournal.deleted");
        }
        return existing + " · " + tokensAndCost(tokens, cost, currency);
    }

    private void showJournalEntryDetails(JobJournalEntry entry) {
        if (journalDetailArea == null) {
            return;
        }
        if (entry == null) {
            journalDetailArea.clear();
            if (openSessionJournalButton != null) {
                openSessionJournalButton.setDisable(true);
            }
            return;
        }
        StringBuilder text = new StringBuilder("stdout:\n" + nonBlank(entry.getStdoutText(), "")
            + "\n\nstderr:\n" + nonBlank(entry.getStderrText(), "")
            + "\n\ndetail:\n" + nonBlank(entry.getDetailText(), ""));
        boolean openable = false;
        if (!entry.getSessionJournalDirs().isEmpty() || !entry.getDuplicateOfJournalDirs().isEmpty()) {
            text.append("\n\n").append(text("journal.sessionJournal.heading")).append(":\n");
            for (String dir : entry.getSessionJournalDirs()) {
                openable |= appendJournalLine(text, dir, false);
            }
            for (String dir : entry.getDuplicateOfJournalDirs()) {
                openable |= appendJournalLine(text, dir, true);
            }
        }
        journalDetailArea.setText(text.toString());
        if (openSessionJournalButton != null) {
            openSessionJournalButton.setDisable(!openable);
        }
    }

    private boolean appendJournalLine(StringBuilder text, String dir, boolean duplicate) {
        de.kortty.model.SessionJournalMeta meta = journalMeta(dir);
        text.append("• ");
        if (meta == null) {
            text.append(text(duplicate ? "journal.sessionJournal.referenceDeleted" : "journal.sessionJournal.deleted"))
                .append(" (").append(java.nio.file.Path.of(dir).getFileName()).append(")\n");
            return false;
        }
        if (duplicate) {
            text.append(text("journal.sessionJournal.identicalTo",
                meta.getStartedAt() != null ? meta.getStartedAt().format(JOURNAL_META_TIME) : "?")).append(": ");
        }
        text.append(nonBlank(meta.getTitle(), String.valueOf(meta.getDirectory().getFileName())));
        if (meta.getRunStatus() != null) {
            text.append(" · ").append(localizedAutomationStatus(meta.getRunStatus()));
        }
        text.append(" · ").append(meta.getAiCallCount() > 0
            ? tokensAndCost(meta.getAiTotalTokens(), meta.getAiCost(), meta.getAiCostCurrency())
                + " (" + SessionJournalManagerDialog.aiUsageTooltip(meta) + ")"
            : text("journal.sessionJournal.noAi"));
        if (meta.isPinned()) {
            text.append(" · ").append(text("journal.sessionJournal.pinned"));
        } else if (meta.getExpiresAt() != null) {
            text.append(" · ").append(text("journal.sessionJournal.expires", meta.getExpiresAt().format(JOURNAL_META_TIME)));
        }
        text.append('\n');
        return true;
    }

    private static final java.time.format.DateTimeFormatter JOURNAL_META_TIME =
        java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    private static String localizedAutomationStatus(de.kortty.model.AutomationRunStatus status) {
        return text("status." + status.name().toLowerCase(Locale.ROOT));
    }

    /** Opens the kept journals of the selected run (or the identical earlier run it refers to). */
    private void openSelectedSessionJournals() {
        JobJournalEntry entry = journalTable.getSelectionModel().getSelectedItem();
        if (entry == null) {
            return;
        }
        MainWindow window = MainWindow.findByStage(dialogWindow());
        if (window == null) {
            window = MainWindow.getInstance();
        }
        if (window == null) {
            return;
        }
        List<String> dirs = new ArrayList<>(entry.getSessionJournalDirs());
        dirs.addAll(entry.getDuplicateOfJournalDirs());
        for (String dir : dirs) {
            de.kortty.model.SessionJournalMeta meta = journalMeta(dir);
            if (meta != null) {
                window.openSessionJournal(meta);
            }
        }
    }

    private VBox buildActionEditor() {
        actionTypeCombo.getItems().setAll(JobActionType.values());
        actionTypeCombo.setConverter(localizedEnumConverter("actionType."));
        actionTypeCombo.setVisibleRowCount(JobActionType.values().length);
        syncDirectionCombo.getItems().setAll(SftpSyncDirection.values());
        syncDirectionCombo.setConverter(localizedEnumConverter("direction."));
        archiveFormatCombo.getItems().setAll(JobArchiveFormat.values());
        archiveFormatCombo.setConverter(localizedEnumConverter("archiveFormat."));
        rsyncDirectionCombo.getItems().setAll(RsyncDirection.values());
        rsyncDirectionCombo.setConverter(localizedEnumConverter("direction."));
        actionTypeCombo.getSelectionModel().select(JobActionType.COMMAND);
        syncDirectionCombo.getSelectionModel().select(SftpSyncDirection.UPLOAD);
        archiveFormatCombo.getSelectionModel().select(JobArchiveFormat.ZIP);
        rsyncDirectionCombo.getSelectionModel().select(RsyncDirection.UPLOAD);
        actionTypeCombo.valueProperty().addListener((obs, oldValue, newValue) -> {
            if (newValue == JobActionType.AI_AGENT && oldValue != JobActionType.AI_AGENT) {
                aiAutoApproveCheck.setSelected(true);
            }
            if (newValue == JobActionType.AI_SWARM && oldValue != JobActionType.AI_SWARM) {
                // Safe defaults for unattended multi-server runs: observe only, never mutate.
                swarmReadOnlyCheck.setSelected(true);
                aiAutoApproveCheck.setSelected(false);
            }
            updateActionFieldVisibility();
        });
        archiveFormatCombo.valueProperty().addListener((obs, oldValue, newValue) -> {
            updateArchivePasswordState();
            updateActionFieldVisibility();
        });
        archiveDownloadCheck.selectedProperty().addListener((obs, oldValue, newValue) -> updateActionFieldVisibility());
        sudoCheck.selectedProperty().addListener((obs, oldValue, newValue) -> updateActionFieldVisibility());
        archiveCompressionSpinner.setEditable(true);
        commandArea.setPrefRowCount(4);
        snippetCombo.setItems(filteredSnippetChoices);
        snippetSearchField.setPromptText(text("snippet.searchPrompt"));
        snippetSearchField.textProperty().addListener((obs, oldValue, newValue) -> updateSnippetFilter());
        snippetCombo.getSelectionModel().selectedItemProperty().addListener((obs, oldValue, newValue) -> updateSnippetFilter());
        snippetCombo.setPromptText(text("snippet.selectPrompt"));
        snippetCombo.setMaxWidth(Double.MAX_VALUE);
        refreshSnippetChoices();
        snippetArgumentsArea.setPrefRowCount(3);
        snippetArgumentsArea.setPromptText(text("snippet.argumentsPrompt"));
        aiPromptArea.setPrefRowCount(4);
        archiveSourcesArea.setPrefRowCount(4);
        archiveExcludesArea.setPrefRowCount(3);
        rsyncSourcesArea.setPrefRowCount(4);
        permissionsField.setTooltip(new Tooltip(text("permissions.help")));
        permissionsField.setPromptText(text("permissions.prompt"));
        archivePasswordField.setPromptText(text("archive.passwordPrompt"));
        aiProfileCombo.getItems().setAll(app.getGlobalSettingsManager().getSettings().getAiProfiles().stream()
            .filter(profile -> profile != null)
            .map(profile -> profile.getId() + " - " + nonBlank(profile.getName(), profile.getModel()))
            .toList());

        Button localPathButton = new Button(text("button.browse"));
        localPathButton.setGraphic(iconLabel("\uD83D\uDCC1", 16));
        localPathButton.setOnAction(event -> selectLocalDirectory(localPathField));
        Button remotePathButton = new Button(text("button.browse"));
        remotePathButton.setGraphic(iconLabel("\uD83D\uDCC1", 16));
        remotePathButton.setOnAction(event -> selectRemoteDirectory(remotePathField, false));
        Button remoteSourceButton = new Button(text("button.browse"));
        remoteSourceButton.setGraphic(iconLabel("\uD83D\uDCC1", 16));
        remoteSourceButton.setOnAction(event -> selectRemoteDirectory(remoteSourceField, false));
        Button remoteDestinationButton = new Button(text("button.browse"));
        remoteDestinationButton.setGraphic(iconLabel("\uD83D\uDCC1", 16));
        remoteDestinationButton.setOnAction(event -> selectRemoteDirectory(remoteDestinationField, false));
        Button permissionsHelpButton = new Button("?");
        permissionsHelpButton.setOnAction(event -> showInfo(text("permissions.title"), text("permissions.help")));
        Button ownerButton = new Button(text("button.select"));
        ownerButton.setGraphic(iconLabel("\uD83D\uDC64", 16));
        ownerButton.setOnAction(event -> selectRemoteOwner());
        Button groupButton = new Button(text("button.select"));
        groupButton.setGraphic(iconLabel("\uD83D\uDC65", 16));
        groupButton.setOnAction(event -> selectRemoteGroup());
        Button archivePathButton = new Button(text("button.browse"));
        archivePathButton.setGraphic(iconLabel("\uD83D\uDCC1", 16));
        archivePathButton.setOnAction(event -> selectRemoteDirectory(archivePathField, false));
        Button rsyncSourceButton = new Button(text("button.addEllipsis"));
        rsyncSourceButton.setGraphic(iconLabel("\uD83D\uDCC1", 16));
        rsyncSourceButton.setOnAction(event -> selectRsyncSourcePath());
        Button rsyncTargetRootButton = new Button(text("button.browse"));
        rsyncTargetRootButton.setGraphic(iconLabel("\uD83D\uDCC1", 16));
        rsyncTargetRootButton.setOnAction(event -> selectRsyncTargetRoot());

        GridPane grid = formGrid();
        actionFieldRows.clear();
        int row = 0;
        addActionRow(grid, row++, ActionField.ACTION, text("action.type"), actionTypeCombo);
        addActionRow(grid, row++, ActionField.COMMAND, text("action.command"), commandArea);
        addActionRow(grid, row++, ActionField.SNIPPET_SEARCH, text("action.snippetSearch"), snippetSearchField);
        addActionRow(grid, row++, ActionField.SNIPPET_SCRIPT, text("action.snippetScript"), snippetCombo);
        addActionRow(grid, row++, ActionField.SNIPPET_PARAMETERS, text("action.snippetParameters"), snippetArgumentsArea);
        addActionRow(grid, row++, ActionField.AI_PROFILE, text("action.aiProfile"), aiProfileCombo);
        addActionRow(grid, row++, ActionField.AI_PROMPT, text("action.aiPrompt"), aiPromptArea);
        addActionRow(grid, row++, ActionField.AI_AUTO_APPROVE, text("action.aiServerChanges"), aiAutoApproveCheck);
        addActionRow(grid, row++, ActionField.AI_SWARM_PARALLELISM, text("action.swarmParallelism"), swarmParallelismSpinner);
        addActionRow(grid, row++, ActionField.AI_SWARM_READ_ONLY, text("action.swarmReadOnly"), swarmReadOnlyCheck);
        addActionRow(grid, row++, ActionField.LOCAL_PATH, text("action.localPath"), fieldButtonBox(localPathField, localPathButton));
        addActionRow(grid, row++, ActionField.REMOTE_PATH, text("action.remotePath"), fieldButtonBox(remotePathField, remotePathButton));
        addActionRow(grid, row++, ActionField.REMOTE_SOURCE, text("action.remoteSource"), fieldButtonBox(remoteSourceField, remoteSourceButton));
        addActionRow(grid, row++, ActionField.REMOTE_DESTINATION, text("action.remoteDestination"), fieldButtonBox(remoteDestinationField, remoteDestinationButton));
        addActionRow(grid, row++, ActionField.PERMISSIONS, text("action.permissions"), fieldButtonBox(permissionsField, permissionsHelpButton));
        addActionRow(grid, row++, ActionField.OWNER, text("action.owner"), fieldButtonBox(ownerField, ownerButton));
        addActionRow(grid, row++, ActionField.GROUP, text("action.group"), fieldButtonBox(groupField, groupButton));
        addActionRow(grid, row++, ActionField.SYNC_DIRECTION, text("action.syncDirection"), syncDirectionCombo);
        addActionRow(grid, row++, ActionField.VIRTUAL_TERMINAL, text("action.virtualTerminal"), buildVirtualTerminalBox());
        addActionRow(grid, row++, ActionField.SUDO, text("action.sudo"), sudoCheck);
        addActionRow(grid, row++, ActionField.SUDO_STAGING, text("action.sudoStaging"), sudoStagingCheck);
        addActionRow(grid, row++, ActionField.ARCHIVE_SOURCES, text("action.archiveSources"), archiveSourcesArea);
        addActionRow(grid, row++, ActionField.ARCHIVE_EXCLUDES, text("action.archiveExcludes"), archiveExcludesArea);
        addActionRow(grid, row++, ActionField.ARCHIVE_PATH, text("action.archivePath"), fieldButtonBox(archivePathField, archivePathButton));
        addActionRow(grid, row++, ActionField.ARCHIVE_FORMAT, text("action.archiveFormat"), archiveFormatCombo);
        addActionRow(grid, row++, ActionField.ARCHIVE_PASSWORD, text("action.archivePassword"), new VBox(4, archivePasswordField, archivePasswordStatusLabel));
        addActionRow(grid, row++, ActionField.ARCHIVE_COMPRESSION, text("action.compression"), archiveCompressionSpinner);
        addActionRow(grid, row++, ActionField.ARCHIVE_DOWNLOAD, text("action.archiveDownload"), archiveDownloadCheck);
        addActionRow(grid, row++, ActionField.ARCHIVE_DOWNLOAD_PATH, text("action.archiveDownloadPath"), archiveDownloadPathField);
        addActionRow(grid, row++, ActionField.RSYNC_DIRECTION, text("action.rsyncDirection"), rsyncDirectionCombo);
        addActionRow(grid, row++, ActionField.RSYNC_SOURCES, text("action.rsyncSources"), fieldButtonBox(rsyncSourcesArea, rsyncSourceButton));
        addActionRow(grid, row++, ActionField.RSYNC_TARGET_ROOT, text("action.rsyncTargetRoot"), fieldButtonBox(rsyncTargetRootField, rsyncTargetRootButton));
        addActionRow(grid, row++, ActionField.RSYNC_DELETE, text("action.rsync"), rsyncDeleteCheck);

        updateArchivePasswordState();
        updateActionFieldVisibility();
        ScrollPane scrollPane = new ScrollPane(grid);
        scrollPane.setFitToWidth(true);
        VBox.setVgrow(scrollPane, Priority.ALWAYS);
        return padded(new VBox(12, scrollPane));
    }

    private VBox buildJournalView() {
        filteredJournal = new FilteredList<>(journal, this::matchesJournalSearch);
        SortedList<JobJournalEntry> sortedJournal = new SortedList<>(filteredJournal);
        sortedJournal.comparatorProperty().bind(journalTable.comparatorProperty());
        journalTable.setItems(sortedJournal);
        journalTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        journalTable.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        TableColumn<JobJournalEntry, String> startedColumn = new TableColumn<>(text("journal.column.started"));
        startedColumn.setCellValueFactory(cell -> new ReadOnlyStringWrapper(formatJournalTimestamp(cell.getValue().getStartedAt())));
        startedColumn.setComparator(Comparator.nullsLast(Comparator.<String>naturalOrder()));
        TableColumn<JobJournalEntry, String> statusColumn = new TableColumn<>(text("journal.column.status"));
        statusColumn.setCellValueFactory(cell -> new ReadOnlyStringWrapper(localizedStatus(cell.getValue())));
        statusColumn.setComparator(Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER));
        TableColumn<JobJournalEntry, String> jobColumn = new TableColumn<>(text("journal.column.job"));
        jobColumn.setCellValueFactory(cell -> new ReadOnlyStringWrapper(nonBlank(cell.getValue().getJobName(), "")));
        jobColumn.setComparator(Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER));
        TableColumn<JobJournalEntry, String> summaryColumn = new TableColumn<>(text("journal.column.summary"));
        summaryColumn.setCellValueFactory(cell -> new ReadOnlyStringWrapper(nonBlank(cell.getValue().getSummary(), "")));
        summaryColumn.setComparator(Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER));
        TableColumn<JobJournalEntry, String> sessionJournalColumn = new TableColumn<>(text("journal.column.sessionJournal"));
        sessionJournalColumn.setCellValueFactory(cell -> new ReadOnlyStringWrapper(sessionJournalCell(cell.getValue())));
        sessionJournalColumn.setComparator(Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER));
        journalTable.getColumns().add(startedColumn);
        journalTable.getColumns().add(statusColumn);
        journalTable.getColumns().add(jobColumn);
        journalTable.getColumns().add(sessionJournalColumn);
        journalTable.getColumns().add(summaryColumn);
        startedColumn.setSortType(TableColumn.SortType.DESCENDING);
        journalTable.getSortOrder().clear();
        journalTable.getSortOrder().add(startedColumn);
        TextArea detailArea = new TextArea();
        detailArea.setEditable(false);
        detailArea.setPrefRowCount(8);
        detailArea.setMinHeight(80);
        installJournalDetailContextMenu(detailArea);
        journalDetailArea = detailArea;
        journalTable.getSelectionModel().selectedItemProperty().addListener(
            (obs, oldEntry, entry) -> showJournalEntryDetails(entry));
        Button refreshButton = new Button(text("button.refresh"));
        refreshButton.setGraphic(iconLabel("\u21BB", 16));
        refreshButton.setOnAction(event -> refresh());
        Button deleteButton = new Button(text("button.deleteSelected"));
        deleteButton.setGraphic(iconLabel("\u2715", 18));
        deleteButton.disableProperty().bind(journalTable.getSelectionModel().selectedItemProperty().isNull());
        deleteButton.setOnAction(event -> deleteSelectedJournalEntries(detailArea));
        openSessionJournalButton = new Button(text("button.openSessionJournal"));
        openSessionJournalButton.setGraphic(iconLabel("\uD83D\uDCD3", 16));
        openSessionJournalButton.setDisable(true);
        openSessionJournalButton.setOnAction(event -> openSelectedSessionJournals());
        HBox buttons = new HBox(8, refreshButton, deleteButton, openSessionJournalButton);
        HBox retentionControls = buildJournalRetentionControls();
        HBox searchControls = buildJournalSearchControls();
        SplitPane journalSplitPane = new SplitPane(journalTable, detailArea);
        journalSplitPane.setOrientation(Orientation.VERTICAL);
        journalSplitPane.setDividerPositions(getJournalDetailDividerPosition());
        journalDividerSaveDelay.setOnFinished(event -> saveJournalDetailDividerPosition(journalSplitPane));
        journalSplitPane.getDividers().get(0).positionProperty().addListener(
            (observable, oldValue, newValue) -> journalDividerSaveDelay.playFromStart());
        Platform.runLater(() -> journalSplitPane.setDividerPositions(getJournalDetailDividerPosition()));
        VBox box = padded(new VBox(10, retentionControls, searchControls, journalSplitPane, buttons));
        VBox.setVgrow(journalSplitPane, Priority.ALWAYS);
        return box;
    }

    private HBox buildJournalSearchControls() {
        journalSearchField.setPromptText(text("journal.searchPrompt"));
        journalSearchField.textProperty().addListener((obs, oldValue, newValue) -> updateJournalFilter());
        journalSearchModeCombo.getItems().setAll(JournalSearchMode.values());
        journalSearchModeCombo.getSelectionModel().select(JournalSearchMode.ALL_FIELDS);
        journalSearchModeCombo.valueProperty().addListener((obs, oldValue, newValue) -> updateJournalFilter());

        journalSearchColumnItems.clear();
        journalSearchColumnButton.getItems().clear();
        for (JournalSearchColumn column : JournalSearchColumn.values()) {
            CheckMenuItem item = new CheckMenuItem(column.toString());
            item.setSelected(column.isDefaultSelected());
            item.selectedProperty().addListener((obs, oldValue, newValue) -> updateJournalFilter());
            journalSearchColumnItems.put(column, item);
            journalSearchColumnButton.getItems().add(item);
        }
        updateJournalSearchColumnButton();

        HBox controls = new HBox(
            8,
            new Label(text("journal.search")),
            journalSearchField,
            journalSearchModeCombo,
            journalSearchColumnButton);
        controls.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(journalSearchField, Priority.ALWAYS);
        return controls;
    }

    private void updateJournalFilter() {
        updateJournalSearchColumnButton();
        if (filteredJournal == null) {
            return;
        }
        JobJournalEntry selected = journalTable.getSelectionModel().getSelectedItem();
        filteredJournal.setPredicate(this::matchesJournalSearch);
        if (selected != null && !journalTable.getItems().contains(selected)) {
            journalTable.getSelectionModel().clearSelection();
        }
    }

    private void updateJournalSearchColumnButton() {
        JournalSearchMode mode = journalSearchModeCombo.getSelectionModel().getSelectedItem();
        boolean selectedColumnsMode = mode == JournalSearchMode.SELECTED_COLUMNS;
        journalSearchColumnButton.setDisable(!selectedColumnsMode);
        long selectedCount = journalSearchColumnItems.values().stream()
            .filter(CheckMenuItem::isSelected)
            .count();
        journalSearchColumnButton.setText(selectedColumnsMode
            ? text("journal.selectedColumns", selectedCount)
            : text("journal.searchMode.allFields"));
    }

    private boolean matchesJournalSearch(JobJournalEntry entry) {
        List<String> terms = searchTerms(journalSearchField.getText());
        if (terms.isEmpty()) {
            return true;
        }
        List<String> values = journalSearchValues(entry);
        if (values.isEmpty()) {
            return false;
        }
        return terms.stream().allMatch(term ->
            values.stream().anyMatch(value -> matchesSearchTerm(value, term)));
    }

    private List<String> journalSearchValues(JobJournalEntry entry) {
        if (entry == null) {
            return List.of();
        }
        JournalSearchMode mode = journalSearchModeCombo.getSelectionModel().getSelectedItem();
        if (mode != JournalSearchMode.SELECTED_COLUMNS) {
            List<String> values = new ArrayList<>();
            values.add(entry.getId());
            values.add(entry.getJobId());
            values.add(entry.getJobName());
            values.add(entry.getRunId());
            values.add(entry.getStatus().name());
            values.add(entry.getTriggerType());
            values.add(entry.getStartedAt());
            values.add(formatJournalTimestamp(entry.getStartedAt()));
            values.add(entry.getFinishedAt());
            values.add(formatJournalTimestamp(entry.getFinishedAt()));
            values.add(entry.getExitCode() != null ? entry.getExitCode().toString() : null);
            values.add(entry.getSummary());
            values.add(entry.getStdoutText());
            values.add(entry.getStderrText());
            values.add(entry.getDetailText());
            return values;
        }
        List<String> values = new ArrayList<>();
        for (Map.Entry<JournalSearchColumn, CheckMenuItem> selectedColumn : journalSearchColumnItems.entrySet()) {
            if (selectedColumn.getValue().isSelected()) {
                values.add(journalSearchValue(entry, selectedColumn.getKey()));
            }
        }
        return values;
    }

    private String journalSearchValue(JobJournalEntry entry, JournalSearchColumn column) {
        return switch (column) {
            case STARTED -> formatJournalTimestamp(entry.getStartedAt());
            case FINISHED -> formatJournalTimestamp(entry.getFinishedAt());
            case STATUS -> entry.getStatus().name();
            case JOB -> entry.getJobName();
            case SUMMARY -> entry.getSummary();
            case STDOUT -> entry.getStdoutText();
            case STDERR -> entry.getStderrText();
            case DETAIL -> entry.getDetailText();
            case TRIGGER -> entry.getTriggerType();
            case RUN_ID -> entry.getRunId();
            case EXIT_CODE -> entry.getExitCode() != null ? entry.getExitCode().toString() : null;
        };
    }

    private HBox buildJournalRetentionControls() {
        journalRetentionDaysSpinner.setEditable(true);
        journalRetentionDaysSpinner.setPrefWidth(90);
        journalRetentionDaysSpinner.getValueFactory().setValue(getJournalRetentionDays());
        journalRetentionDaysSpinner.valueProperty().addListener(
            (observable, oldValue, newValue) -> saveJournalRetentionDays(newValue));
        journalRetentionDaysSpinner.getEditor().setOnAction(event -> commitJournalRetentionEditorValue());
        journalRetentionDaysSpinner.getEditor().focusedProperty().addListener((observable, oldValue, focused) -> {
            if (!focused) {
                commitJournalRetentionEditorValue();
            }
        });
        Label label = new Label(text("journal.retentionBefore"));
        Label suffix = new Label(text("journal.retentionAfter"));
        HBox controls = new HBox(8, label, journalRetentionDaysSpinner, suffix);
        controls.setAlignment(Pos.CENTER_LEFT);
        return controls;
    }

    private void installJournalDetailContextMenu(TextArea detailArea) {
        MenuItem copySelected = new MenuItem(text("journal.copySelected"));
        copySelected.setOnAction(event -> copySelectedJournalDetailText(detailArea));
        ContextMenu contextMenu = new ContextMenu(copySelected);
        contextMenu.setOnShowing(event -> copySelected.setDisable(detailArea.getSelectedText() == null
            || detailArea.getSelectedText().isEmpty()));
        detailArea.setContextMenu(contextMenu);
    }

    private void copySelectedJournalDetailText(TextArea detailArea) {
        String selectedText = detailArea.getSelectedText();
        if (selectedText == null || selectedText.isEmpty()) {
            return;
        }
        de.kortty.core.KorttyClipboard.setText(selectedText);
    }

    private void commitJournalRetentionEditorValue() {
        int current = journalRetentionDaysSpinner.getValue() != null ? journalRetentionDaysSpinner.getValue() : 0;
        String text = journalRetentionDaysSpinner.getEditor().getText();
        try {
            int parsed = Integer.parseInt(text != null ? text.trim() : "");
            int normalized = normalizeJournalRetentionDays(parsed);
            journalRetentionDaysSpinner.getValueFactory().setValue(normalized);
            journalRetentionDaysSpinner.getEditor().setText(Integer.toString(normalized));
        } catch (NumberFormatException e) {
            journalRetentionDaysSpinner.getValueFactory().setValue(current);
            journalRetentionDaysSpinner.getEditor().setText(Integer.toString(current));
        }
    }

    private int getJournalRetentionDays() {
        try {
            return app.getGlobalSettingsManager().getSettings().getJobSchedulerJournalRetentionDays();
        } catch (Exception e) {
            logger.debug("Could not read JobScheduler journal retention setting", e);
            return GlobalSettings.DEFAULT_JOB_SCHEDULER_JOURNAL_RETENTION_DAYS;
        }
    }

    private void saveJournalRetentionDays(Integer value) {
        int retentionDays = normalizeJournalRetentionDays(value);
        try {
            app.getGlobalSettingsManager().getSettings().setJobSchedulerJournalRetentionDays(retentionDays);
            app.getGlobalSettingsManager().save();
            int deleted = schedulerService.deleteJournalEntriesOlderThanDays(retentionDays);
            if (deleted > 0) {
                journal.setAll(schedulerService.getJournal());
        latest.clear();
        for (JobJournalEntry entry : journal) {
            latest.merge(entry.getJobId(), entry, (a, b) ->
                String.valueOf(a.getStartedAt()).compareTo(String.valueOf(b.getStartedAt())) >= 0 ? a : b);
        }
            }
        } catch (Exception e) {
            showError(text("error.saveJournalRetention"), e.getMessage());
        }
    }

    private int normalizeJournalRetentionDays(Integer value) {
        if (value == null || value <= 0) {
            return 0;
        }
        return Math.min(value, GlobalSettings.MAX_JOB_SCHEDULER_JOURNAL_RETENTION_DAYS);
    }

    private void refreshLater() {
        Platform.runLater(this::refresh);
    }

    private void refresh() {
        String selectedJobId = selectedJob != null
            ? selectedJob.getId()
            : jobsList.getSelectionModel().getSelectedItem() != null
                ? jobsList.getSelectionModel().getSelectedItem().getId()
                : null;
        List<ScheduledJob> refreshedJobs = new ArrayList<>(schedulerService.getJobs());
        boolean keepLocalDraft = selectedJob != null
            && refreshedJobs.stream().noneMatch(job -> job.getId().equals(selectedJob.getId()))
            && jobs.contains(selectedJob);
        if (keepLocalDraft) {
            refreshedJobs.add(0, selectedJob);
        }
        suppressJobSelectionLoad = true;
        try {
            jobs.setAll(refreshedJobs);
            restoreJobSelection(selectedJobId);
            jobsList.refresh();
        } finally {
            suppressJobSelectionLoad = false;
        }
        connections.setAll(app.getConfigManager().getConnections());
        menuBarStatusCheck.setSelected(isJobSchedulerMenuStatusEnabled());
        updateConnectionSummary();
        journal.setAll(schedulerService.getJournal());
        latest.clear();
        for (JobJournalEntry entry : journal) {
            latest.merge(entry.getJobId(), entry, (a, b) ->
                String.valueOf(a.getStartedAt()).compareTo(String.valueOf(b.getStartedAt())) >= 0 ? a : b);
        }
        refreshJobJournals();
        notificationModel.setAvailableTargets(schedulerService.getWebhookTargets());
        syncNotificationControls();
        List<ActiveJobSummary> active = schedulerService.getActiveJobSummaries();
        running.clear();
        active.forEach(run -> running.add(run.jobId()));
        statusLabel.setText(active.isEmpty()
            ? text("status.noJobsRunning")
            : text("status.jobsRunning", active.size(), active.stream().map(ActiveJobSummary::jobName).toList()));
        updateHostKeyLabel();
        updateChainToggleButton();
        if (selectedJob == null) {
            if (jobs.isEmpty()) createNewJob();
            else {
                search.clear();
                jobsList.getSelectionModel().selectFirst();
                if (selectedJob == null) loadJob(jobs.getFirst());
            }
        }
        updateWorkspace();
    }

    private void restoreJobSelection(String selectedJobId) {
        if (selectedJobId == null || selectedJobId.isBlank()) {
            jobsList.getSelectionModel().clearSelection();
            return;
        }
        Optional<ScheduledJob> refreshedSelection = jobs.stream()
            .filter(job -> selectedJobId.equals(job.getId()))
            .findFirst();
        if (refreshedSelection.isPresent()) {
            selectedJob = selectedJob != null && selectedJobId.equals(selectedJob.getId())
                ? selectedJob
                : refreshedSelection.get();
            if (jobsList.getItems().contains(refreshedSelection.get())) {
                jobsList.getSelectionModel().select(refreshedSelection.get());
            } else {
                jobsList.getSelectionModel().clearSelection();
            }
        } else {
            selectedJob = null;
            jobsList.getSelectionModel().clearSelection();
        }
    }

    private boolean isJobSchedulerMenuStatusEnabled() {
        var settings = app.getGlobalSettingsManager().getSettings();
        return settings == null || settings.isJobSchedulerMenuStatusEnabled();
    }

    private void saveJobSchedulerMenuStatusPreference() {
        boolean selected = menuBarStatusCheck.isSelected();
        try {
            app.getGlobalSettingsManager().getSettings().setJobSchedulerMenuStatusEnabled(selected);
            app.getGlobalSettingsManager().save();
        } catch (Exception e) {
            menuBarStatusCheck.setSelected(!selected);
            showError(text("error.saveSetting"), e.getMessage());
        }
    }

    private void createNewJob() {
        ScheduledJob job = new ScheduledJob();
        job.setName(text("view.new"));
        job.getSchedule().setWeekdaysFromDays(Arrays.asList(DayOfWeek.values()));
        prefillNewJob(job);
    }

    /** Selects the job with {@code jobId} in the list (no-op when it no longer exists). */
    public void selectJob(String jobId) {
        if (jobId == null) {
            return;
        }
        search.clear();
        jobs.stream().filter(job -> jobId.equals(job.getId())).findFirst()
            .ifPresent(job -> jobsList.getSelectionModel().select(job));
    }

    /** Adds a pre-populated draft, persisted only on Save. */
    public void prefillNewJob(ScheduledJob draft) {
        if (draft == null) {
            createNewJob();
            return;
        }
        search.clear();
        listView.setSelected(true);
        if (this.draft && selectedJob != null) {
            suppressJobSelectionLoad = true;
            try {
                jobs.remove(selectedJob);
            } finally {
                suppressJobSelectionLoad = false;
            }
        }
        tabs.getSelectionModel().select(overviewTab);
        jobs.add(draft);
        jobsList.getSelectionModel().select(draft);
    }

    private void loadJob(ScheduledJob job) {
        loading = true;
        try {
            populate(job);
        } finally {
            loading = false;
        }
        updateWorkspace();
    }

    private void populate(ScheduledJob job) {
        selectedJob = job;
        updateChainToggleButton();
        if (job == null) {
            if (sessionJournalPane != null) {
                sessionJournalPane.load(new de.kortty.model.AutomationJournalConfig());
                sessionJournalPane.setStatsText(null);
                updateSessionJournalSectionTitle();
            }
            targetTagExpression.clear();
            rollingCheck.setSelected(false);
            rollingBatchSize.getValueFactory().setValue(5);
            rollingHealthCommand.clear();
            rollingRollbackCommand.clear();
            // A job saved from an empty selection starts with the defaults, not the previous job's.
            notificationModel = JobNotificationFormModel.load(null, schedulerService.getWebhookTargets());
            syncNotificationControls();
            return;
        }
        nameField.setText(job.getName());
        dependencyIds.setAll(job.getDependsOnJobIds());
        dependencyModeCombo.getSelectionModel().select(job.getDependencyMode());
        dependencyMaxAgeSpinner.getValueFactory().setValue(
            job.getDependencyMaxAgeMinutes() != null ? job.getDependencyMaxAgeMinutes() : 0);
        enabledCheck.setSelected(job.isEnabled());
        rollingCheck.setSelected(job.isRollingExecution());
        rollingBatchSize.getValueFactory().setValue(job.getRollingBatchSize());
        rollingHealthCommand.setText(nonBlank(job.getRollingHealthCommand(), ""));
        rollingRollbackCommand.setText(nonBlank(job.getRollingRollbackCommand(), ""));
        hostKeyVerificationDisabledCheck.setSelected(job.isHostKeyVerificationDisabled());
        selectedConnectionIds.clear();
        selectedConnectionIds.addAll(job.getTargetConnectionIds());
        targetTagExpression.setText(nonBlank(job.getTargetTagExpression(), ""));
        selectedGroupNames.clear();
        selectedGroupNames.addAll(job.getTargetGroupNames());
        updateConnectionSummary();
        workingDirectoryField.setText(nonBlank(job.getWorkingDirectory(), ""));
        journalModeCombo.getSelectionModel().select(job.getJournalDetailMode());
        JobSchedule schedule = job.getSchedule();
        intervalEnabled.setSelected(schedule.getIntervalMinutes() != null);
        fromEnabled.setSelected(schedule.getActiveFromDate() != null);
        untilEnabled.setSelected(schedule.getActiveUntilDate() != null);
        activeFromPicker.setValue(parseDate(schedule.getActiveFromDate()));
        activeUntilPicker.setValue(parseDate(schedule.getActiveUntilDate()));
        selectTime(windowStartCombo, schedule.getWindowStartTime(), "00:00");
        selectTime(windowEndCombo, schedule.getWindowEndTime(), "23:59");
        intervalSpinner.getValueFactory().setValue(schedule.getIntervalMinutes() != null ? schedule.getIntervalMinutes() : 0);
        fixedTimes.setAll(schedule.getFixedTimes().stream()
            .filter(this::isValidTime)
            .sorted(Comparator.comparing(LocalTime::parse))
            .toList());
        for (int i = 0; i < weekdayChecks.length; i++) {
            weekdayChecks[i].setSelected(schedule.getWeekdays().contains(DayOfWeek.values()[i].name()));
        }
        loadAction(job.getAction());
        notificationModel = JobNotificationFormModel.load(job.getNotificationConfig(), schedulerService.getWebhookTargets());
        syncNotificationControls();
        loadSessionJournal(job);
        updateHostKeyLabel();
    }

    private void loadAction(JobAction action) {
        actionTypeCombo.getSelectionModel().select(action.getType());
        commandArea.setText(nonBlank(action.getCommand(), ""));
        selectSnippet(action.getSnippetId());
        snippetArgumentsArea.setText(String.join("\n", action.getSnippetArguments()));
        aiPromptArea.setText(nonBlank(action.getAiPrompt(), ""));
        selectAiProfile(action.getAiProfileId());
        aiAutoApproveCheck.setSelected(action.isAiAutoApproveCommands());
        swarmParallelismSpinner.getValueFactory().setValue(action.effectiveSwarmParallelism());
        swarmReadOnlyCheck.setSelected(action.isSwarmReadOnly());
        ptyCheck.setSelected(action.isPtyEnabled());
        ptyColumnsSpinner.getValueFactory().setValue(action.effectivePtyColumns());
        ptyRowsSpinner.getValueFactory().setValue(action.effectivePtyRows());
        screenshotIntervalSpinner.getValueFactory().setValue(action.effectiveScreenshotIntervalSeconds());
        screenshotOnChangeCheck.setSelected(action.isScreenshotOnChange());
        maxScreenshotsSpinner.getValueFactory().setValue(action.effectiveMaxScreenshots());
        runtimeLimitSpinner.getValueFactory().setValue(action.effectiveRuntimeLimitSeconds());
        runtimeLimitSuccessCheck.setSelected(action.isRuntimeLimitSuccess());
        localPathField.setText(nonBlank(action.getLocalPath(), ""));
        remotePathField.setText(nonBlank(action.getRemotePath(), ""));
        remoteSourceField.setText(nonBlank(action.getRemoteSourcePath(), ""));
        remoteDestinationField.setText(nonBlank(action.getRemoteDestinationPath(), ""));
        permissionsField.setText(nonBlank(action.getPermissions(), ""));
        ownerField.setText(nonBlank(action.getOwner(), ""));
        groupField.setText(nonBlank(action.getGroup(), ""));
        syncDirectionCombo.getSelectionModel().select(action.getSyncDirection());
        sudoCheck.setSelected(action.isUseSudo());
        sudoStagingCheck.setSelected(action.isSudoStagingEnabled());
        archiveSourcesArea.setText(String.join("\n", action.getArchiveSourcePaths()));
        archiveExcludesArea.setText(String.join("\n", action.getArchiveExcludePatterns()));
        archivePathField.setText(nonBlank(action.getArchivePath(), ""));
        archiveFormatCombo.getSelectionModel().select(action.getArchiveFormat());
        archiveCompressionSpinner.getValueFactory().setValue(action.getArchiveCompressionLevel());
        archiveDownloadCheck.setSelected(action.isArchiveDownloadAfterCreate());
        archiveDownloadPathField.setText(nonBlank(action.getArchiveDownloadLocalPath(), ""));
        loadedEncryptedArchivePassword = action.getEncryptedArchivePassword();
        archivePasswordField.clear();
        rsyncDirectionCombo.getSelectionModel().select(action.getRsyncDirection());
        rsyncSourcesArea.setText(String.join("\n", action.getRsyncSourcePaths()));
        rsyncTargetRootField.setText(nonBlank(action.getRsyncTargetRoot(), ""));
        rsyncDeleteCheck.setSelected(action.isRsyncDeleteEnabled());
        updateArchivePasswordState();
        updateActionFieldVisibility();
    }

    private boolean saveSelectedJob() {
        if (selectedJob == null) {
            selectedJob = jobsList.getSelectionModel().getSelectedItem();
        }
        if (selectedJob == null) {
            selectedJob = new ScheduledJob();
            jobs.add(selectedJob);
            suppressJobSelectionLoad = true;
            try {
                jobsList.getSelectionModel().select(selectedJob);
            } finally {
                suppressJobSelectionLoad = false;
            }
        }
        try {
            List<String> dependencies = new ArrayList<>(dependencyIds);
            if (schedulerService.getDependencyGraph().wouldCreateCycle(selectedJob.getId(), dependencies)) {
                showError(text("error.saveJob"), text("dependencies.error.cycle"));
                return false;
            }
            if (!targetTagExpression.getText().isBlank()) {
                de.kortty.model.ConnectionTagFilter.compile(targetTagExpression.getText());
            }
            if (rollingCheck.isSelected() && (rollingHealthCommand.getText().isBlank()
                    || (actionTypeCombo.getValue() != JobActionType.COMMAND
                        && actionTypeCombo.getValue() != JobActionType.SNIPPET_SCRIPT))) {
                showError(text("error.saveJob"), text("rolling.help"));
                return false;
            }
            JobAction action = readAction(true);
            selectedJob.setTargetTagExpression(targetTagExpression.getText());
            selectedJob.setName(nameField.getText());
            selectedJob.setDependsOnJobIds(dependencies);
            selectedJob.setDependencyMode(dependencyModeCombo.getValue());
            selectedJob.setDependencyMaxAgeMinutes(dependencyMaxAgeSpinner.getValue());
            selectedJob.setEnabled(enabledCheck.isSelected());
            selectedJob.setHostKeyVerificationDisabled(hostKeyVerificationDisabledCheck.isSelected());
            selectedJob.setRollingExecution(rollingCheck.isSelected());
            selectedJob.setRollingBatchSize(rollingBatchSize.getValue());
            selectedJob.setRollingHealthCommand(rollingHealthCommand.getText());
            selectedJob.setRollingRollbackCommand(rollingRollbackCommand.getText());
            selectedJob.setTargetConnectionIds(selectedConnectionIds);
            selectedJob.setTargetGroupNames(selectedGroupNames);
            selectedJob.setConnectionId(selectedGroupNames.isEmpty() && selectedConnectionIds.size() == 1
                ? selectedConnectionIds.get(0)
                : null);
            selectedJob.setConnectionDisplayName(targetSummary());
            selectedJob.setWorkingDirectory(workingDirectoryField.getText());
            selectedJob.setJournalDetailMode(journalModeCombo.getSelectionModel().getSelectedItem());
            if (intervalEnabled.isSelected()) committedValue(intervalSpinner);
            selectedJob.setSchedule(readSchedule());
            selectedJob.setAction(action);
            selectedJob.setSessionJournal(sessionJournalPane.read());
            selectedJob.setNotificationConfig(notificationModel.toConfig());
            schedulerService.saveJob(selectedJob);
            refresh();
            return true;
        } catch (VaultUnlockSupport.UnlockDeclinedException declined) {
            // The vault stayed locked; the user has seen why and the job stays unsaved.
        } catch (Exception e) {
            showError(text("error.saveJob"), e.getMessage());
        }
        return false;
    }

    private JobSchedule readSchedule() {
        JobSchedule schedule = new JobSchedule();
        schedule.setEnabled(true);
        schedule.setActiveFromDate(fromEnabled.isSelected() && activeFromPicker.getValue() != null ? activeFromPicker.getValue().toString() : null);
        schedule.setActiveUntilDate(untilEnabled.isSelected() && activeUntilPicker.getValue() != null ? activeUntilPicker.getValue().toString() : null);
        schedule.setWindowStartTime(windowStartCombo.getValue());
        schedule.setWindowEndTime(windowEndCombo.getValue());
        schedule.setIntervalMinutes(intervalEnabled.isSelected() ? intervalSpinner.getValue() : null);
        schedule.setFixedTimes(fixedTimes.stream().filter(this::isValidTime).toList());
        schedule.setWeekdays(Arrays.stream(weekdayChecks)
            .filter(CheckBox::isSelected)
            .map(check -> DayOfWeek.values()[Arrays.asList(weekdayChecks).indexOf(check)].name())
            .toList());
        return schedule;
    }

    /** @param offerVaultUnlock see {@link #requireMasterPassword(boolean)} */
    private JobAction readAction(boolean offerVaultUnlock) throws Exception {
        JobAction action = new JobAction();
        action.setType(actionTypeCombo.getSelectionModel().getSelectedItem());
        action.setCommand(commandArea.getText());
        action.setSnippetId(selectedSnippetId());
        action.setSnippetArguments(lines(snippetArgumentsArea.getText()));
        action.setAiPrompt(aiPromptArea.getText());
        action.setAiProfileId(selectedAiProfileId());
        action.setAiAutoApproveCommands(aiAutoApproveCheck.isSelected());
        action.setSwarmMaxParallelism(swarmParallelismSpinner.getValue());
        action.setSwarmReadOnly(swarmReadOnlyCheck.isSelected());
        action.setPtyEnabled(ptyCheck.isSelected());
        action.setPtyColumns(committedValue(ptyColumnsSpinner));
        action.setPtyRows(committedValue(ptyRowsSpinner));
        action.setScreenshotIntervalSeconds(committedValue(screenshotIntervalSpinner));
        action.setScreenshotOnChange(screenshotOnChangeCheck.isSelected());
        action.setMaxScreenshots(committedValue(maxScreenshotsSpinner));
        action.setRuntimeLimitSeconds(committedValue(runtimeLimitSpinner));
        action.setRuntimeLimitSuccess(runtimeLimitSuccessCheck.isSelected());
        action.setLocalPath(localPathField.getText());
        action.setRemotePath(remotePathField.getText());
        action.setRemoteSourcePath(remoteSourceField.getText());
        action.setRemoteDestinationPath(remoteDestinationField.getText());
        String permissions = permissionsField.getText();
        if (permissions != null && !permissions.isBlank() && !isValidPermissions(permissions.trim())) {
            throw new IllegalArgumentException(text("permissions.invalid"));
        }
        action.setPermissions(permissions);
        action.setOwner(ownerField.getText());
        action.setGroup(groupField.getText());
        action.setSyncDirection(syncDirectionCombo.getSelectionModel().getSelectedItem());
        action.setUseSudo(sudoCheck.isSelected());
        action.setSudoStagingEnabled(sudoStagingCheck.isSelected());
        action.setArchiveSourcePaths(lines(archiveSourcesArea.getText()));
        action.setArchiveExcludePatterns(lines(archiveExcludesArea.getText()));
        action.setArchivePath(archivePathField.getText());
        action.setArchiveFormat(archiveFormatCombo.getSelectionModel().getSelectedItem());
        action.setArchiveCompressionLevel(archiveCompressionSpinner.getValue());
        action.setArchiveDownloadAfterCreate(archiveDownloadCheck.isSelected());
        action.setArchiveDownloadLocalPath(archiveDownloadPathField.getText());
        action.setEncryptedArchivePassword(action.getType() == JobActionType.SFTP_ARCHIVE
            ? readEncryptedArchivePassword(action.getArchiveFormat(), offerVaultUnlock)
            : null);
        action.setRsyncDirection(rsyncDirectionCombo.getSelectionModel().getSelectedItem());
        action.setRsyncSourcePaths(lines(rsyncSourcesArea.getText()));
        action.setRsyncTargetRoot(rsyncTargetRootField.getText());
        action.setRsyncDeleteEnabled(rsyncDeleteCheck.isSelected());
        return action;
    }

    private void deleteSelectedJob() {
        if (selectedJob == null) {
            return;
        }
        List<ScheduledJob> dependents = schedulerService.findDependentJobs(selectedJob.getId());
        Alert confirm = new Alert(dependents.isEmpty() ? Alert.AlertType.CONFIRMATION : Alert.AlertType.WARNING,
            "", ButtonType.OK, ButtonType.CANCEL);
        DialogThemeHelper.applyTheme(confirm);
        confirm.initOwner(dialogWindow());
        confirm.setTitle(text("delete.title"));
        if (dependents.isEmpty()) {
            confirm.setHeaderText(null);
            confirm.setContentText(text("delete.confirm", selectedJob.getName()));
        } else {
            StringBuilder names = new StringBuilder();
            for (ScheduledJob dependent : dependents) {
                names.append("\n\u2022 ").append(dependent.getName());
            }
            confirm.setHeaderText(text("delete.dependents.header", selectedJob.getName()));
            confirm.setContentText(text("delete.dependents.message", names.toString()));
        }
        if (confirm.showAndWait().filter(ButtonType.OK::equals).isEmpty()) {
            return;
        }
        try {
            schedulerService.deleteJob(selectedJob.getId());
            selectedJob = null;
            refresh();
        } catch (Exception e) {
            showError(text("error.deleteJob"), e.getMessage());
        }
    }

    private void deleteSelectedJournalEntries(TextArea detailArea) {
        List<JobJournalEntry> selectedEntries = new ArrayList<>(journalTable.getSelectionModel().getSelectedItems());
        List<String> entryIds = selectedEntries.stream()
            .map(JobJournalEntry::getId)
            .filter(id -> id != null && !id.isBlank())
            .toList();
        if (entryIds.isEmpty()) {
            showInfo(text("journal.delete.title"), text("journal.delete.noneSelected"));
            return;
        }
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        DialogThemeHelper.applyTheme(confirm);
        confirm.initOwner(getDialogPane().getScene().getWindow());
        confirm.setTitle(text("journal.delete.title"));
        confirm.setHeaderText(null);
        confirm.setContentText(entryIds.size() == 1
            ? text("journal.delete.confirmOne")
            : text("journal.delete.confirmMany", entryIds.size()));
        boolean confirmed = confirm.showAndWait()
            .filter(ButtonType.OK::equals)
            .isPresent();
        if (!confirmed) {
            return;
        }
        try {
            schedulerService.deleteJournalEntries(entryIds);
            journalTable.getSelectionModel().clearSelection();
            detailArea.clear();
            refresh();
        } catch (Exception e) {
            showError(text("error.deleteJournal"), e.getMessage());
        }
    }

    private void runSelectedJob() {
        if (!saveSelectedJob()) return;
        if (selectedJob != null && schedulerService.findJob(selectedJob.getId()).isPresent()
            && confirmUnsatisfiedDependencies(selectedJob)) {
            schedulerService.runJobNow(selectedJob.getId());
            refresh();
        }
    }

    /** Runs the job, then every job depending on it once its predecessors have succeeded. */
    private void runSelectedJobWithSuccessors() {
        if (!saveSelectedJob()) return;
        if (selectedJob == null || schedulerService.findJob(selectedJob.getId()).isEmpty()
            || !confirmUnsatisfiedDependencies(selectedJob)) {
            return;
        }
        List<String> order = schedulerService.runJobWithSuccessors(selectedJob.getId());
        if (order.size() > 1) {
            statusLabel.setText(text("cascade.started", order.size() - 1,
                String.join(" \u2192 ", order.stream().map(this::jobNameFor).toList())));
        }
        refresh();
    }

    private void pinHostKey() {
        List<ServerConnection> targets = resolveSelectedTargetConnections();
        if (targets.isEmpty()) {
            showError(text("target.noneTitle"), text("target.selectAtLeastOne"));
            return;
        }
        ProgressIndicator progress = new ProgressIndicator();
        Alert progressAlert = new Alert(Alert.AlertType.INFORMATION);
        DialogThemeHelper.applyTheme(progressAlert);
        progressAlert.setTitle(text("hostKey.confirm"));
        progressAlert.setHeaderText(text("hostKey.reading"));
        progressAlert.getDialogPane().setContent(progress);
        progressAlert.getDialogPane().getButtonTypes().setAll(ButtonType.CANCEL);
        Thread worker = new Thread(() -> {
            try {
                List<String> failures = new ArrayList<>();
                int pinned = 0;
                for (ServerConnection target : targets) {
                    try {
                        schedulerService.probeAndPinHostKey(target.getId());
                        pinned++;
                    } catch (Exception e) {
                        logger.warn("JobScheduler host key confirmation failed for {}", target.getDisplayName(), e);
                        failures.add(target.getDisplayName() + ": " + safeThrowableMessage(e));
                    }
                }
                int pinnedCount = pinned;
                Platform.runLater(() -> {
                    progressAlert.close();
                    refresh();
                    if (failures.isEmpty()) {
                        hostKeyLabel.setText(text("hostKey.pinnedCount", pinnedCount));
                    } else {
                        showError(text("hostKey.failed"), String.join("\n", failures));
                    }
                });
            } catch (Exception e) {
                logger.warn("JobScheduler host key confirmation failed", e);
                Platform.runLater(() -> {
                    progressAlert.close();
                    showError(text("hostKey.failed"), safeThrowableMessage(e));
                });
            }
        }, "JobScheduler-HostKey-Probe");
        worker.setDaemon(true);
        worker.start();
        progressAlert.showAndWait();
    }

    private void setServerSudoPassword() {
        List<ServerConnection> targets = resolveSelectedTargetConnections();
        if (targets.size() != 1) {
            showError(text("target.selectOneTitle"), text("target.selectOneForSudo"));
            return;
        }
        ServerConnection connection = targets.get(0);
        promptPassword(text("sudo.setServerPassword"), connection.getDisplayName()).ifPresent(password -> {
            try {
                char[] master = requireMasterPassword(true);
                new JobSchedulerSudoService(schedulerService.getRepository())
                    .setServerSudoPassword(connection.getId(), password, master);
                schedulerService.getRepository().save();
            } catch (VaultUnlockSupport.UnlockDeclinedException declined) {
                // The vault stayed locked; the user has seen why.
            } catch (Exception e) {
                showError(text("error.saveSudoPassword"), e.getMessage());
            }
        });
    }

    private void setGroupSudoPassword() {
        List<ServerConnection> targets = resolveSelectedTargetConnections();
        String initialGroup = selectedGroupNames.size() == 1
            ? selectedGroupNames.get(0)
            : targets.size() == 1 ? targets.get(0).getGroup() : "";
        TextInputDialog groupDialog = new TextInputDialog(nonBlank(initialGroup, ""));
        DialogThemeHelper.applyTheme(groupDialog);
        groupDialog.setTitle(text("sudo.setGroupPassword"));
        groupDialog.setHeaderText(text("sudo.serverGroup"));
        Optional<String> group = groupDialog.showAndWait().map(String::trim).filter(value -> !value.isEmpty());
        if (group.isEmpty()) {
            return;
        }
        promptPassword(text("sudo.setGroupPassword"), group.get()).ifPresent(password -> {
            try {
                char[] master = requireMasterPassword(true);
                new JobSchedulerSudoService(schedulerService.getRepository())
                    .setGroupSudoPassword(group.get(), password, master);
                schedulerService.getRepository().save();
            } catch (VaultUnlockSupport.UnlockDeclinedException declined) {
                // The vault stayed locked; the user has seen why.
            } catch (Exception e) {
                showError(text("error.saveSudoPassword"), e.getMessage());
            }
        });
    }

    private Optional<String> promptPassword(String title, String header) {
        javafx.scene.control.Dialog<String> dialog = new javafx.scene.control.Dialog<>();
        DialogThemeHelper.applyTheme(dialog);
        dialog.setTitle(title);
        dialog.setHeaderText(header);
        PasswordField passwordField = new PasswordField();
        passwordField.setPromptText(text("sudo.passwordPrompt"));
        dialog.getDialogPane().setContent(new VBox(8, new Label(text("sudo.password")), passwordField));
        ButtonType save = new ButtonType(text("button.save"), ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(save, ButtonType.CANCEL);
        dialog.setResultConverter(buttonType -> buttonType == save ? passwordField.getText() : null);
        return dialog.showAndWait().filter(value -> !value.isBlank());
    }

    /**
     * The master password for encrypting a secret of this dialog.
     *
     * @param offerUnlock whether a locked vault may be unlocked right here — only on an explicit
     *                    save, never while reading the form for something else (the cost estimate)
     * @throws VaultUnlockSupport.UnlockDeclinedException when the user left the vault locked; the
     *                                                    reason was already shown
     * @throws IllegalStateException when the vault is locked and {@code offerUnlock} is false
     */
    private char[] requireMasterPassword(boolean offerUnlock) {
        MasterPasswordManager passwordManager = app.getMasterPasswordManager();
        char[] master = passwordManager != null ? passwordManager.getMasterPassword() : null;
        if (master != null) {
            return master;
        }
        if (!offerUnlock) {
            throw new IllegalStateException(text("error.masterPasswordLocked"));
        }
        master = VaultUnlockSupport.masterPasswordOrOfferUnlock(
            dialogWindow(), passwordManager, text("error.masterPasswordLocked"));
        if (master == null) {
            throw new VaultUnlockSupport.UnlockDeclinedException();
        }
        return master;
    }

    private void updateHostKeyLabel() {
        List<ServerConnection> targets = resolveSelectedTargetConnections();
        if (hostKeyVerificationDisabledCheck.isSelected()) {
            hostKeyLabel.setText(text("hostKey.disabled"));
            return;
        }
        if (targets.isEmpty()) {
            hostKeyLabel.setText(text("hostKey.noTarget"));
            return;
        }
        long pinned = targets.stream()
            .filter(connection -> schedulerService.findPinnedHostKey(connection.getId()).isPresent())
            .count();
        if (pinned == targets.size()) {
            hostKeyLabel.setText(text("hostKey.allPinned"));
        } else {
            hostKeyLabel.setText(text("hostKey.missing", targets.size() - pinned, targets.size()));
        }
    }

    private void selectLocalDirectory(TextField targetField) {
        selectLocalDirectoryPath(text("chooser.localDirectory"), targetField.getText())
            .ifPresent(targetField::setText);
    }

    private Optional<String> selectLocalDirectoryPath(String title, String currentPath) {
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle(title);
        String current = currentPath;
        if (current != null && !current.isBlank()) {
            File initial = new File(current);
            if (initial.isFile()) {
                initial = initial.getParentFile();
            }
            if (initial != null && initial.isDirectory()) {
                chooser.setInitialDirectory(initial);
            }
        }
        File selected = chooser.showDialog(getDialogPane().getScene().getWindow());
        return selected != null ? Optional.of(selected.getAbsolutePath()) : Optional.empty();
    }

    private void selectRemoteDirectory(TextField targetField, boolean useExactInitialPath) {
        selectRemoteDirectoryValue(targetField.getText(), useExactInitialPath)
            .ifPresent(targetField::setText);
    }

    private Optional<String> selectRemoteDirectoryValue(String currentPath, boolean useExactInitialPath) {
        ServerConnection target = requireSingleRemoteTarget();
        if (target == null) {
            return Optional.empty();
        }
        String initialPath = useExactInitialPath
            ? nonBlank(currentPath, ".")
            : initialRemoteDirectory(currentPath);
        JobSchedulerRemoteDirectoryDialog dialog = new JobSchedulerRemoteDirectoryDialog(
            app,
            schedulerService,
            getDialogPane().getScene().getWindow(),
            target.getId(),
            initialPath,
            hostKeyVerificationDisabledCheck.isSelected());
        return dialog.showAndWait();
    }

    private void selectRsyncSourcePath() {
        if (rsyncDirectionCombo.getSelectionModel().getSelectedItem() == RsyncDirection.DOWNLOAD) {
            selectRemoteDirectoryValue("", false).ifPresent(path -> appendLine(rsyncSourcesArea, path));
            return;
        }
        selectLocalDirectoryPath(text("chooser.rsyncSource"), "")
            .ifPresent(path -> appendLine(rsyncSourcesArea, path));
    }

    private void selectRsyncTargetRoot() {
        if (rsyncDirectionCombo.getSelectionModel().getSelectedItem() == RsyncDirection.DOWNLOAD) {
            selectLocalDirectoryPath(text("chooser.rsyncTarget"), rsyncTargetRootField.getText())
                .ifPresent(rsyncTargetRootField::setText);
            return;
        }
        selectRemoteDirectoryValue(rsyncTargetRootField.getText(), false)
            .ifPresent(rsyncTargetRootField::setText);
    }

    private void appendLine(TextArea area, String value) {
        if (value == null || value.isBlank()) {
            return;
        }
        String current = area.getText();
        if (current == null || current.isBlank()) {
            area.setText(value);
            return;
        }
        area.setText(current.stripTrailing() + "\n" + value);
    }

    private void selectRemoteOwner() {
        selectRemoteAccountValue(
            text("remoteOwners.title"),
            text("remoteOwners.header"),
            text("remoteOwners.listLabel"),
            text("remoteOwners.loadingNoun"),
            text("remoteOwners.empty"),
            text("remoteOwners.failed"),
            "if command -v getent >/dev/null 2>&1; then getent passwd | cut -d: -f1; else cut -d: -f1 /etc/passwd; fi",
            ownerField,
            "JobScheduler-RemoteOwners");
    }

    private void selectRemoteGroup() {
        selectRemoteAccountValue(
            text("remoteGroups.title"),
            text("remoteGroups.header"),
            text("remoteGroups.listLabel"),
            text("remoteGroups.loadingNoun"),
            text("remoteGroups.empty"),
            text("remoteGroups.failed"),
            "if command -v getent >/dev/null 2>&1; then getent group | cut -d: -f1; else cut -d: -f1 /etc/group; fi",
            groupField,
            "JobScheduler-RemoteGroups");
    }

    private void selectRemoteAccountValue(
        String title,
        String selectionHeader,
        String listLabel,
        String loadingNoun,
        String emptyMessage,
        String failureMessage,
        String remoteCommand,
        TextField targetField,
        String threadName) {

        ServerConnection target = requireSingleRemoteTarget();
        if (target == null) {
            return;
        }
        ProgressIndicator progress = new ProgressIndicator();
        progress.setPrefSize(42, 42);
        Label loadingLabel = new Label(text("remote.loadingFrom", loadingNoun, target.getDisplayName()));
        loadingLabel.setWrapText(true);
        VBox progressContent = new VBox(10, loadingLabel, progress);
        progressContent.setPadding(new Insets(10));
        Alert progressAlert = new Alert(Alert.AlertType.INFORMATION);
        DialogThemeHelper.applyTheme(progressAlert);
        progressAlert.initOwner(getDialogPane().getScene().getWindow());
        progressAlert.setTitle(title);
        progressAlert.setHeaderText(text("remote.loading", loadingNoun));
        progressAlert.getDialogPane().setContent(progressContent);
        progressAlert.getDialogPane().setPrefSize(420, 160);
        progressAlert.getDialogPane().getButtonTypes().setAll(ButtonType.CANCEL);

        Task<List<String>> task = new Task<>() {
            @Override
            protected List<String> call() throws Exception {
                try (JobSchedulerRemoteSession remote = openRemoteSession(target)) {
                    JobSchedulerRemoteSession.CommandResult result = remote.execute(
                        "sh -lc " + shellQuote(remoteCommand));
                    if (!result.isSuccess()) {
                        throw new IllegalStateException(result.stderr() != null && !result.stderr().isBlank()
                            ? result.stderr().trim()
                            : text("remote.listCommandFailed", title));
                    }
                    return Arrays.stream(result.stdout().split("\\R"))
                        .map(String::trim)
                        .filter(value -> !value.isEmpty())
                        .distinct()
                        .sorted(String.CASE_INSENSITIVE_ORDER)
                        .toList();
                }
            }
        };
        task.setOnSucceeded(event -> {
            progressAlert.close();
            List<String> values = task.getValue();
            if (values.isEmpty()) {
                showError(title, emptyMessage);
                return;
            }
            Platform.runLater(() -> showRemoteValueSelection(title, selectionHeader, listLabel, values, targetField));
        });
        task.setOnFailed(event -> {
            progressAlert.close();
            Throwable error = task.getException();
            showError(title, error != null && error.getMessage() != null ? error.getMessage() : failureMessage);
        });
        Thread worker = new Thread(task, threadName);
        worker.setDaemon(true);
        worker.start();
        progressAlert.show();
    }

    private void showRemoteValueSelection(
        String title,
        String header,
        String listLabel,
        List<String> values,
        TextField targetField) {

        Dialog<String> dialog = new Dialog<>();
        DialogThemeHelper.applyTheme(dialog);
        dialog.initOwner(getDialogPane().getScene().getWindow());
        dialog.setTitle(title);
        dialog.setHeaderText(header);
        dialog.setResizable(true);
        DialogGeometrySupport.installAutomatic(dialog, "jobscheduler.remoteAccountSelection");

        String initialValue = initialSelectedRemoteValue(values, targetField.getText());
        ComboBox<String> valueCombo = new ComboBox<>(FXCollections.observableArrayList(values));
        valueCombo.setMaxWidth(Double.MAX_VALUE);
        valueCombo.setPrefWidth(460);
        valueCombo.setVisibleRowCount(Math.min(18, Math.max(1, values.size())));
        valueCombo.getSelectionModel().select(initialValue);
        Label selectedLabel = new Label();
        selectedLabel.setWrapText(true);
        selectedLabel.setText(text("remote.selected", nonBlank(initialValue, "")));
        valueCombo.valueProperty().addListener((obs, oldValue, newValue) ->
            selectedLabel.setText(text("remote.selected", nonBlank(newValue, ""))));

        Label listTitleLabel = new Label(listLabel);
        VBox content = new VBox(8, listTitleLabel, valueCombo, selectedLabel);
        content.setPadding(new Insets(10));
        dialog.getDialogPane().setContent(content);
        dialog.getDialogPane().setPrefSize(540, 220);

        ButtonType selectType = new ButtonType(text("button.selectPlain"), ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().setAll(selectType, ButtonType.CANCEL);
        Button selectButton = (Button) dialog.getDialogPane().lookupButton(selectType);
        selectButton.disableProperty().bind(valueCombo.getSelectionModel().selectedItemProperty().isNull());
        dialog.setOnShown(event -> Platform.runLater(valueCombo::requestFocus));
        dialog.setResultConverter(buttonType -> buttonType == selectType
            ? valueCombo.getValue()
            : null);
        dialog.showAndWait().ifPresent(targetField::setText);
    }

    private String initialSelectedRemoteValue(List<String> values, String currentValue) {
        String trimmed = currentValue != null ? currentValue.trim() : "";
        if (!trimmed.isEmpty() && values.contains(trimmed)) {
            return trimmed;
        }
        return values.isEmpty() ? "" : values.get(0);
    }

    private ServerConnection requireSingleRemoteTarget() {
        List<ServerConnection> targets = resolveSelectedTargetConnections();
        if (targets.size() != 1) {
            showError(text("target.selectOneTitle"), text("target.selectOneForBrowse"));
            return null;
        }
        return targets.get(0);
    }

    private JobSchedulerRemoteSession openRemoteSession(ServerConnection selectedTarget) throws Exception {
        ServerConnection connection = new JobSchedulerConnectionResolver(app).resolve(selectedTarget.getId());
        Optional<PinnedHostKey> pinnedHostKey = schedulerService.findPinnedHostKey(connection.getId());
        boolean hostKeyVerificationDisabled = hostKeyVerificationDisabledCheck.isSelected();
        if (!hostKeyVerificationDisabled && pinnedHostKey.isEmpty()) {
            throw new IllegalStateException(text("hostKey.notPinned"));
        }
        char[] masterPassword = app.getMasterPasswordManager() != null
            ? app.getMasterPasswordManager().getMasterPassword()
            : null;
        JobSchedulerRemoteSession remote = new JobSchedulerRemoteSession(
            app,
            connection,
            pinnedHostKey.orElse(null),
            masterPassword,
            hostKeyVerificationDisabled);
        remote.connect();
        return remote;
    }

    private String initialRemoteDirectory(String value) {
        String path = value != null ? value.trim() : "";
        if (path.isEmpty()) {
            return ".";
        }
        if (path.endsWith("/") || !path.contains("/")) {
            return path;
        }
        int slash = path.lastIndexOf('/');
        return slash <= 0 ? "/" : path.substring(0, slash);
    }

    private void selectTargets() {
        JobSchedulerTargetSelectionDialog dialog = new JobSchedulerTargetSelectionDialog(
            getDialogPane().getScene().getWindow(),
            app.getConfigManager().getConnections(),
            selectedConnectionIds,
            selectedGroupNames);
        dialog.showAndWait().ifPresent(selection -> {
            selectedConnectionIds.clear();
            selectedConnectionIds.addAll(selection.connectionIds());
            selectedGroupNames.clear();
            selectedGroupNames.addAll(selection.groupNames());
            updateConnectionSummary();
            updateHostKeyLabel();
        });
    }

    private void updateConnectionSummary() {
        connectionSummaryField.setText(nonBlank(targetSummary(), ""));
    }

    private String targetSummary() {
        List<String> parts = new ArrayList<>();
        if (!selectedConnectionIds.isEmpty()) {
            List<String> names = selectedConnectionIds.stream()
                .map(id -> findConnectionById(id)
                    .map(ServerConnection::getDisplayName)
                    .orElse(id))
                .toList();
            parts.add(names.size() == 1 ? names.get(0) : text("target.servers", names.size()));
        }
        if (!selectedGroupNames.isEmpty()) {
            parts.add(selectedGroupNames.size() == 1
                ? text("target.group", selectedGroupNames.get(0))
                : text("target.groups", selectedGroupNames.size()));
        }
        if (!targetTagExpression.getText().isBlank()) {
            parts.add(targetTagExpression.getText().strip());
        }
        return parts.isEmpty() ? null : String.join(", ", parts);
    }

    private List<ServerConnection> resolveSelectedTargetConnections() {
        Map<String, ServerConnection> targets = new LinkedHashMap<>();
        for (String connectionId : selectedConnectionIds) {
            findConnectionById(connectionId).ifPresent(connection -> targets.put(connection.getId(), connection));
        }
        for (String groupName : selectedGroupNames) {
            for (ServerConnection connection : connections) {
                if (connectionMatchesGroup(connection, groupName)) {
                    if (connection.getId() == null || connection.getId().isBlank()) {
                        continue;
                    }
                    targets.putIfAbsent(connection.getId(), connection);
                }
            }
        }
        if (!targetTagExpression.getText().isBlank()) {
            try {
                var matches = de.kortty.model.ConnectionTagFilter.compile(targetTagExpression.getText());
                connections.stream().filter(matches)
                    .filter(connection -> connection.getProtocol() == de.kortty.model.ConnectionProtocol.SSH_TCP)
                    .forEach(connection -> targets.putIfAbsent(connection.getId(), connection));
            } catch (IllegalArgumentException invalid) {
                return List.of(); // Invalid input is rejected when saving.
            }
        }
        return new ArrayList<>(targets.values());
    }

    private Optional<ServerConnection> findConnectionById(String connectionId) {
        if (connectionId == null || connectionId.isBlank()) {
            return Optional.empty();
        }
        return connections.stream()
            .filter(connection -> connectionId.equals(connection.getId()))
            .findFirst();
    }

    private boolean connectionMatchesGroup(ServerConnection connection, String selectedGroup) {
        String connectionGroup = connection != null ? connection.getGroup() : null;
        String normalizedGroup = selectedGroup != null ? selectedGroup.trim() : "";
        return connectionGroup != null
            && !normalizedGroup.isBlank()
            && (connectionGroup.equals(normalizedGroup) || connectionGroup.startsWith(normalizedGroup + "/"));
    }

    private HBox fieldButtonBox(TextField field, Button button) {
        HBox box = new HBox(8, field, button);
        HBox.setHgrow(field, Priority.ALWAYS);
        field.setMaxWidth(Double.MAX_VALUE);
        return box;
    }

    private HBox fieldButtonBox(TextArea area, Button button) {
        HBox box = new HBox(8, area, button);
        HBox.setHgrow(area, Priority.ALWAYS);
        area.setMaxWidth(Double.MAX_VALUE);
        return box;
    }

    private void addFixedTime() {
        String selected = fixedTimeCombo.getValue();
        if (!isValidTime(selected) || fixedTimes.contains(selected)) {
            return;
        }
        fixedTimes.add(selected);
        FXCollections.sort(fixedTimes, Comparator.comparing(LocalTime::parse));
    }

    private void selectTime(ComboBox<String> combo, String value, String fallback) {
        String selected = isValidTime(value) ? value : fallback;
        if (selected != null && !combo.getItems().contains(selected)) {
            combo.getItems().add(selected);
            FXCollections.sort(combo.getItems(), Comparator.comparing(LocalTime::parse));
        }
        combo.getSelectionModel().select(selected);
    }

    private List<String> timeValues() {
        List<String> values = new ArrayList<>();
        for (int minutes = 0; minutes < 24 * 60; minutes += 5) {
            values.add(LocalTime.of(minutes / 60, minutes % 60).format(TIME_FORMATTER));
        }
        if (!values.contains("23:59")) {
            values.add("23:59");
        }
        return values;
    }

    private boolean isValidTime(String value) {
        if (value == null || !value.matches("\\d{2}:\\d{2}")) {
            return false;
        }
        try {
            LocalTime.parse(value, TIME_FORMATTER);
            return true;
        } catch (DateTimeParseException e) {
            return false;
        }
    }

    private boolean isValidPermissions(String permissions) {
        return permissions.matches("[0-7]{3,4}")
            || permissions.matches("([ugoa]*[+=-][rwxXstugo]+)(,([ugoa]*[+=-][rwxXstugo]+))*");
    }

    private String readEncryptedArchivePassword(JobArchiveFormat archiveFormat, boolean offerVaultUnlock) throws Exception {
        if (archiveFormat != JobArchiveFormat.ZIP_PASSWORD) {
            loadedEncryptedArchivePassword = null;
            return null;
        }
        String enteredPassword = archivePasswordField.getText();
        if (enteredPassword != null && !enteredPassword.isBlank()) {
            char[] master = requireMasterPassword(offerVaultUnlock);
            loadedEncryptedArchivePassword = encryptionService.encryptPassword(enteredPassword, master);
            archivePasswordField.clear();
            return loadedEncryptedArchivePassword;
        }
        if (loadedEncryptedArchivePassword != null && !loadedEncryptedArchivePassword.isBlank()) {
            return loadedEncryptedArchivePassword;
        }
        throw new IllegalArgumentException(text("archive.passwordRequired"));
    }

    private void updateArchivePasswordState() {
        boolean passwordZip = archiveFormatCombo.getSelectionModel().getSelectedItem() == JobArchiveFormat.ZIP_PASSWORD;
        archivePasswordField.setDisable(!passwordZip);
        archivePasswordStatusLabel.setDisable(!passwordZip);
        if (!passwordZip) {
            archivePasswordField.clear();
            archivePasswordStatusLabel.setText("");
            return;
        }
        archivePasswordStatusLabel.setText(loadedEncryptedArchivePassword != null && !loadedEncryptedArchivePassword.isBlank()
            ? text("archive.passwordStored")
            : text("archive.passwordNeeded"));
    }

    private String shellQuote(String value) {
        return "'" + value.replace("'", "'\"'\"'") + "'";
    }

    private void selectAiProfile(String profileId) {
        if (profileId == null) {
            aiProfileCombo.getSelectionModel().clearSelection();
            return;
        }
        for (String item : aiProfileCombo.getItems()) {
            if (item.startsWith(profileId + " -")) {
                aiProfileCombo.getSelectionModel().select(item);
                return;
            }
        }
        aiProfileCombo.getSelectionModel().clearSelection();
    }

    private void refreshSnippetChoices() {
        String selectedSnippetId = selectedSnippetId();
        List<SnippetChoice> choices = app.getSnippetManager().getAllSnippets().stream()
            .filter(snippet -> snippet != null && snippet.getContent() != null && !snippet.getContent().isBlank())
            .sorted(Comparator.comparing(this::snippetSortKey))
            .map(this::toSnippetChoice)
            .toList();
        snippetChoices.setAll(choices);
        selectSnippet(selectedSnippetId);
        updateSnippetFilter();
    }

    private SnippetChoice toSnippetChoice(Snippet snippet) {
        String name = nonBlank(snippet.getName(), snippet.getId());
        String category = snippet.getCategory() != null && !snippet.getCategory().isBlank()
            ? snippet.getCategory().trim() + " / "
            : "";
        String language = snippet.getLanguage() != null && !snippet.getLanguage().isBlank()
            ? " [" + snippet.getLanguage().trim() + "]"
            : "";
        return new SnippetChoice(snippet.getId(), category + name + language);
    }

    private String snippetSortKey(Snippet snippet) {
        String category = snippet.getCategory() != null ? snippet.getCategory() : "";
        String name = snippet.getName() != null ? snippet.getName() : "";
        return (category + "\n" + name).toLowerCase(Locale.ROOT);
    }

    private void selectSnippet(String snippetId) {
        if (snippetId == null || snippetId.isBlank()) {
            snippetCombo.getSelectionModel().clearSelection();
            updateSnippetFilter();
            return;
        }
        for (SnippetChoice choice : snippetChoices) {
            if (snippetId.equals(choice.id())) {
                if (!snippetMatchesSearch(choice, snippetSearchTerms())) {
                    snippetSearchField.clear();
                }
                updateSnippetFilter();
                snippetCombo.getSelectionModel().select(choice);
                return;
            }
        }
        SnippetChoice missing = new SnippetChoice(snippetId, text("snippet.missing", snippetId));
        snippetChoices.add(missing);
        snippetSearchField.clear();
        updateSnippetFilter();
        snippetCombo.getSelectionModel().select(missing);
    }

    private String selectedSnippetId() {
        SnippetChoice selected = snippetCombo.getSelectionModel().getSelectedItem();
        return selected != null ? selected.id() : null;
    }

    private void updateSnippetFilter() {
        String selectedId = selectedSnippetId();
        List<String> terms = snippetSearchTerms();
        filteredSnippetChoices.setPredicate(choice ->
            choice != null
                && (terms.isEmpty()
                    || (selectedId != null && selectedId.equals(choice.id()))
                    || snippetMatchesSearch(choice, terms)));
    }

    private List<String> snippetSearchTerms() {
        return searchTerms(snippetSearchField.getText());
    }

    private boolean snippetMatchesSearch(SnippetChoice choice, List<String> terms) {
        if (terms == null || terms.isEmpty()) {
            return true;
        }
        String searchable = nonBlank(choice.label(), "") + "\n" + nonBlank(choice.id(), "");
        return terms.stream().allMatch(term -> matchesSearchTerm(searchable, term));
    }

    private String selectedAiProfileId() {
        String value = aiProfileCombo.getSelectionModel().getSelectedItem();
        if (value == null || value.isBlank()) {
            return null;
        }
        int index = value.indexOf(" -");
        return index > 0 ? value.substring(0, index) : value;
    }

    private GridPane formGrid() {
        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(8);
        grid.setPadding(new Insets(8));
        return grid;
    }

    private void addRow(GridPane grid, int row, String label, javafx.scene.Node control) {
        Label labelNode = new Label(label);
        labelNode.setMinWidth(FORM_LABEL_MIN_WIDTH);
        grid.add(labelNode, 0, row);
        grid.add(control, 1, row);
        GridPane.setValignment(labelNode, VPos.TOP);
        GridPane.setValignment(control, VPos.TOP);
        GridPane.setHgrow(control, Priority.ALWAYS);
        if (control instanceof TextField textField) {
            textField.setMaxWidth(Double.MAX_VALUE);
        }
        if (control instanceof TextArea textArea) {
            textArea.setMaxWidth(Double.MAX_VALUE);
        }
        if (control instanceof ComboBox<?> comboBox) {
            if (comboBox.getMaxWidth() == Region.USE_COMPUTED_SIZE) {
                comboBox.setMaxWidth(Double.MAX_VALUE);
            }
        }
    }

    private void addActionRow(GridPane grid, int row, ActionField field, String label, javafx.scene.Node control) {
        Label labelNode = new Label(label);
        labelNode.setMinWidth(FORM_LABEL_MIN_WIDTH);
        grid.add(labelNode, 0, row);
        grid.add(control, 1, row);
        GridPane.setValignment(labelNode, VPos.TOP);
        GridPane.setValignment(control, VPos.TOP);
        GridPane.setHgrow(control, Priority.ALWAYS);
        if (control instanceof TextField textField) {
            textField.setMaxWidth(Double.MAX_VALUE);
        }
        if (control instanceof TextArea textArea) {
            textArea.setMaxWidth(Double.MAX_VALUE);
        }
        if (control instanceof ComboBox<?> comboBox && comboBox.getMaxWidth() == Region.USE_COMPUTED_SIZE) {
            comboBox.setMaxWidth(Double.MAX_VALUE);
        }
        actionFieldRows.put(field, List.of(labelNode, control));
    }

    private void updateActionFieldVisibility() {
        JobActionType actionType = actionTypeCombo.getSelectionModel().getSelectedItem();
        if (actionType == null) {
            actionType = JobActionType.COMMAND;
        }
        Set<ActionField> visibleFields = visibleActionFields(actionType);
        for (Map.Entry<ActionField, List<javafx.scene.Node>> entry : actionFieldRows.entrySet()) {
            boolean visible = visibleFields.contains(entry.getKey());
            for (javafx.scene.Node node : entry.getValue()) {
                node.setVisible(visible);
                node.setManaged(visible);
            }
        }
    }

    /** The virtual-terminal options of COMMAND and SNIPPET_SCRIPT actions. */
    private VBox buildVirtualTerminalBox() {
        for (Spinner<Integer> spinner : List.of(ptyColumnsSpinner, ptyRowsSpinner, screenshotIntervalSpinner,
                maxScreenshotsSpinner, runtimeLimitSpinner)) {
            spinner.setEditable(true);
            spinner.setPrefWidth(95);
        }
        HBox size = new HBox(6, new Label(text("pty.size")), ptyColumnsSpinner, new Label("×"), ptyRowsSpinner);
        HBox interval = new HBox(6, new Label(text("pty.interval")), screenshotIntervalSpinner,
            new Label(text("pty.intervalUnit")), screenshotOnChangeCheck);
        HBox max = new HBox(6, new Label(text("pty.maxScreenshots")), maxScreenshotsSpinner);
        HBox limit = new HBox(6, new Label(text("pty.limit")), runtimeLimitSpinner,
            new Label(text("pty.limitUnit")), runtimeLimitSuccessCheck);
        for (HBox box : List.of(size, interval, max, limit)) {
            box.setAlignment(Pos.CENTER_LEFT);
        }
        Label hint = new Label(text("pty.hint"));
        hint.setWrapText(true);
        hint.setStyle(MutedTextStyle.HINT);
        VBox options = new VBox(6, size, interval, max, limit);
        options.disableProperty().bind(ptyCheck.selectedProperty().not());
        return new VBox(6, ptyCheck, options, hint);
    }

    private static int committedValue(Spinner<Integer> spinner) {
        try {
            Integer parsed = spinner.getValueFactory().getConverter().fromString(spinner.getEditor().getText());
            if (parsed != null) {
                spinner.getValueFactory().setValue(parsed);
            }
        } catch (RuntimeException ignored) {
            // keep the last valid value
        }
        return spinner.getValue();
    }

    private Set<ActionField> visibleActionFields(JobActionType actionType) {
        Set<ActionField> fields = EnumSet.of(ActionField.ACTION);
        switch (actionType) {
            case COMMAND -> fields.addAll(EnumSet.of(
                ActionField.COMMAND,
                ActionField.VIRTUAL_TERMINAL,
                ActionField.SUDO));
            case SNIPPET_SCRIPT -> fields.addAll(EnumSet.of(
                ActionField.SNIPPET_SEARCH,
                ActionField.SNIPPET_SCRIPT,
                ActionField.SNIPPET_PARAMETERS,
                ActionField.VIRTUAL_TERMINAL,
                ActionField.SUDO));
            case AI_AGENT -> fields.addAll(EnumSet.of(
                ActionField.AI_PROFILE,
                ActionField.AI_PROMPT,
                ActionField.AI_AUTO_APPROVE,
                ActionField.SUDO));
            case AI_SWARM -> fields.addAll(EnumSet.of(
                ActionField.AI_PROFILE,
                ActionField.AI_PROMPT,
                ActionField.AI_AUTO_APPROVE,
                ActionField.AI_SWARM_PARALLELISM,
                ActionField.AI_SWARM_READ_ONLY));
            case SFTP_UPLOAD, SFTP_DOWNLOAD -> fields.addAll(EnumSet.of(
                ActionField.LOCAL_PATH,
                ActionField.REMOTE_PATH,
                ActionField.SUDO));
            case SFTP_SYNC -> fields.addAll(EnumSet.of(
                ActionField.LOCAL_PATH,
                ActionField.REMOTE_PATH,
                ActionField.SYNC_DIRECTION,
                ActionField.SUDO));
            case SFTP_DELETE, SFTP_MKDIR -> fields.addAll(EnumSet.of(
                ActionField.REMOTE_PATH,
                ActionField.SUDO));
            case SFTP_RENAME, SFTP_COPY_REMOTE -> fields.addAll(EnumSet.of(
                ActionField.REMOTE_SOURCE,
                ActionField.REMOTE_DESTINATION,
                ActionField.SUDO));
            case SFTP_CHMOD -> fields.addAll(EnumSet.of(
                ActionField.REMOTE_PATH,
                ActionField.PERMISSIONS,
                ActionField.SUDO));
            case SFTP_CHOWN -> fields.addAll(EnumSet.of(
                ActionField.REMOTE_PATH,
                ActionField.OWNER,
                ActionField.GROUP,
                ActionField.SUDO));
            case SFTP_ARCHIVE -> fields.addAll(visibleArchiveActionFields());
            case RSYNC_SYNC -> fields.addAll(EnumSet.of(
                ActionField.RSYNC_DIRECTION,
                ActionField.RSYNC_SOURCES,
                ActionField.RSYNC_TARGET_ROOT,
                ActionField.RSYNC_DELETE));
        }
        if (usesSudoStaging(actionType) && sudoCheck.isSelected()) {
            fields.add(ActionField.SUDO_STAGING);
        }
        return fields;
    }

    private Set<ActionField> visibleArchiveActionFields() {
        Set<ActionField> fields = EnumSet.of(
            ActionField.ARCHIVE_SOURCES,
            ActionField.ARCHIVE_EXCLUDES,
            ActionField.ARCHIVE_PATH,
            ActionField.ARCHIVE_FORMAT,
            ActionField.ARCHIVE_DOWNLOAD,
            ActionField.SUDO);
        JobArchiveFormat archiveFormat = archiveFormatCombo.getSelectionModel().getSelectedItem();
        if (archiveFormat == null) {
            archiveFormat = JobArchiveFormat.ZIP;
        }
        if (archiveFormat == JobArchiveFormat.ZIP_PASSWORD) {
            fields.add(ActionField.ARCHIVE_PASSWORD);
        }
        if (archiveFormat != JobArchiveFormat.TAR) {
            fields.add(ActionField.ARCHIVE_COMPRESSION);
        }
        if (archiveDownloadCheck.isSelected()) {
            fields.add(ActionField.ARCHIVE_DOWNLOAD_PATH);
        }
        return fields;
    }

    private boolean usesSudoStaging(JobActionType actionType) {
        return actionType == JobActionType.SFTP_UPLOAD
            || actionType == JobActionType.SFTP_DOWNLOAD
            || actionType == JobActionType.SFTP_SYNC;
    }

    private void configureCompactTimeCombo(ComboBox<String> comboBox) {
        // Size to the "HH:mm" content (like the fixed-time combo) so the value is never
        // elided under larger fonts or UI scaling, but keep the grid from stretching it.
        comboBox.setMinWidth(Region.USE_PREF_SIZE);
        comboBox.setPrefWidth(Region.USE_COMPUTED_SIZE);
        comboBox.setMaxWidth(Region.USE_PREF_SIZE);
    }

    private VBox padded(VBox box) {
        box.setPadding(new Insets(12));
        return box;
    }

    private void saveGeometry() {
        if (isHostedInTab()) {
            return; // the pane's window is the main window's stage, not this dialog's geometry
        }
        DialogGeometrySupport.persist(this, (settings, geometry) -> settings.setJobSchedulerDialogGeometry(geometry));
    }

    private double getJournalDetailDividerPosition() {
        try {
            return app.getGlobalSettingsManager().getSettings().getJobSchedulerJournalDetailDividerPosition();
        } catch (Exception e) {
            logger.debug("Could not read JobScheduler journal detail divider position", e);
            return DEFAULT_JOURNAL_DETAIL_DIVIDER_POSITION;
        }
    }

    private void saveJournalDetailDividerPosition(SplitPane journalSplitPane) {
        if (journalSplitPane == null || journalSplitPane.getDividers().isEmpty()) {
            return;
        }
        try {
            double position = journalSplitPane.getDividers().get(0).getPosition();
            app.getGlobalSettingsManager().getSettings().setJobSchedulerJournalDetailDividerPosition(position);
            app.getGlobalSettingsManager().save();
        } catch (Exception e) {
            logger.debug("Could not save JobScheduler journal detail divider position", e);
        }
    }

    private static Label iconLabel(String symbol, int fontSizePx) {
        Label label = new Label(symbol);
        label.setStyle("-fx-font-size: " + fontSizePx + "px;");
        label.setMinWidth(Region.USE_PREF_SIZE);
        return label;
    }

    private List<String> lines(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        return Arrays.stream(value.split("\\R"))
            .map(String::trim)
            .filter(line -> !line.isEmpty())
            .toList();
    }

    private static List<String> searchTerms(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        return Arrays.stream(value.trim().split("\\s+"))
            .map(String::trim)
            .filter(term -> !term.isEmpty())
            .toList();
    }

    private static boolean matchesSearchTerm(String text, String term) {
        if (term == null || term.isBlank()) {
            return true;
        }
        String safeText = text != null ? text : "";
        if (!term.contains("*")) {
            return safeText.toLowerCase(Locale.ROOT).contains(term.toLowerCase(Locale.ROOT));
        }
        Pattern pattern = Pattern.compile(globTermToRegex(term), Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
        return pattern.matcher(safeText).find();
    }

    private static String globTermToRegex(String term) {
        StringBuilder regex = new StringBuilder();
        StringBuilder literal = new StringBuilder();
        for (int i = 0; i < term.length(); i++) {
            char c = term.charAt(i);
            if (c == '*') {
                if (!literal.isEmpty()) {
                    regex.append(Pattern.quote(literal.toString()));
                    literal.setLength(0);
                }
                regex.append(".*");
            } else {
                literal.append(c);
            }
        }
        if (!literal.isEmpty()) {
            regex.append(Pattern.quote(literal.toString()));
        }
        return regex.toString();
    }

    private LocalDate parseDate(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(value);
        } catch (Exception e) {
            return null;
        }
    }

    private String nonBlank(String value, String fallback) {
        return value != null && !value.isBlank() ? value : fallback;
    }

    private String formatJournalTimestamp(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        try {
            return ZonedDateTime.parse(value)
                .withZoneSameInstant(ZoneId.systemDefault())
                .format(JOURNAL_TIMESTAMP_FORMAT);
        } catch (DateTimeParseException e) {
            try {
                return Instant.parse(value)
                    .atZone(ZoneId.systemDefault())
                    .format(JOURNAL_TIMESTAMP_FORMAT);
            } catch (DateTimeParseException ignored) {
                return value;
            }
        }
    }

    private static <T extends Enum<T>> StringConverter<T> localizedEnumConverter(String keyPrefix) {
        return new StringConverter<>() {
            @Override
            public String toString(T value) {
                return value == null ? "" : text(keyPrefix + value.name().toLowerCase(Locale.ROOT));
            }

            @Override
            public T fromString(String value) {
                return null;
            }
        };
    }

    private static String localizedStatus(JobJournalEntry entry) {
        return entry == null || entry.getStatus() == null
            ? ""
            : text("status." + entry.getStatus().name().toLowerCase(Locale.ROOT));
    }

    private static String text(String suffix, Object... args) {
        return I18n.get(I18N_PREFIX + suffix, args);
    }

    private void showError(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        DialogThemeHelper.applyTheme(alert);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message != null && !message.isBlank() ? message : text("error.unknown"));
        alert.showAndWait();
    }

    private void showInfo(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        DialogThemeHelper.applyTheme(alert);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message != null ? message : "");
        alert.showAndWait();
    }

    private String safeThrowableMessage(Throwable error) {
        if (error == null) {
            return text("error.unknown");
        }
        if (error.getMessage() != null && !error.getMessage().isBlank()) {
            return error.getMessage().trim();
        }
        Throwable cause = error.getCause();
        if (cause != null && cause.getMessage() != null && !cause.getMessage().isBlank()) {
            return cause.getMessage().trim();
        }
        return error.getClass().getSimpleName();
    }

    private record SnippetChoice(String id, String label) {

        @Override
        public String toString() {
            return label;
        }
    }
}
