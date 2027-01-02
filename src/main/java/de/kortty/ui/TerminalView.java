package de.kortty.ui;

import de.kortty.antivirus.ScanAction;
import de.kortty.antivirus.ScanBlockedException;
import de.kortty.antivirus.VirusGuard;
import com.sithtermfx.core.CursorShape;
import com.sithtermfx.core.Terminal;
import com.sithtermfx.core.TerminalColor;
import com.sithtermfx.core.TextStyle;
import com.sithtermfx.core.model.SithTerminal;
import com.sithtermfx.core.model.TerminalApplicationTitleListener;
import com.sithtermfx.core.model.TerminalModelListener;
import com.sithtermfx.core.model.TerminalTextBuffer;
import com.sithtermfx.core.TtyConnector;
import com.sithtermfx.ui.SithTermFxWidget;
import com.sithtermfx.ui.settings.DynamicFontSizeSettingsProvider;
import com.sithtermfx.ui.split.PaneLayout;
import com.sithtermfx.ui.split.SplitConnectorFactory;
import com.sithtermfx.ui.split.SplitRequest;
import com.sithtermfx.ui.split.TerminalSplitPane;
import de.kortty.KorTTYApplication;
import de.kortty.codingagent.BracketedPasteTracker;
import de.kortty.codingagent.CodingAgentMonitor;
import de.kortty.codingagent.CodingAgentService;
import de.kortty.codingagent.CodingAgentState;
import de.kortty.codingagent.DetectionResult;
import de.kortty.codingagent.LocalProcessInspector;
import de.kortty.codingagent.PaneRef;
import de.kortty.codingagent.TerminalScreenCapture;
import de.kortty.core.AiAction;
import de.kortty.core.AiTokenUsageManager;
import de.kortty.core.AiTokenWarningLevel;
import de.kortty.core.ConnectionSettingsSupport;
import de.kortty.core.ActiveConnectionRegistry;
import de.kortty.core.Mosh4jTtyConnector;
import de.kortty.core.SshTtyConnector;
import de.kortty.core.SshTunnelApprovals;
import de.kortty.core.SshTunnelManager;
import de.kortty.core.ObservableTtyConnector;
import de.kortty.core.DisplayTextSanitizer;
import de.kortty.core.SessionJournalSession;
import de.kortty.core.RemoteDirectoryChange;
import de.kortty.core.KorttyClipboard;
import de.kortty.core.LocalShellTtyConnector;
import de.kortty.core.SerialTtyConnector;
import de.kortty.core.TelnetTtyConnector;
import de.kortty.core.QuickSelectSettings;
import de.kortty.core.agent.AgentCommandRunner;
import de.kortty.core.agent.AgentCommandRunners;
import de.kortty.core.NativeMoshTtyConnector;
import de.kortty.core.DisconnectListener;
import de.kortty.core.TerminalEmulationSupport;
import de.kortty.core.TerminalAgentCommandSupport;
import de.kortty.core.TerminalAgentCompletionSupport;
import de.kortty.core.TerminalRecordingScreenSnapshot;
import de.kortty.core.TerminalRecordingSession;
import de.kortty.core.TerminalRecordingStyleRun;
import de.kortty.core.TerminalColorControlSequenceFilter;
import de.kortty.core.TerminalPaletteSupport;
import de.kortty.core.sftp.LocalUploadTree;
import de.kortty.core.sftp.TerminalSftpLease;
import de.kortty.core.highlight.HighlightTelemetry;
import de.kortty.core.highlight.HighlightToggle;
import de.kortty.core.highlight.TerminalHighlightService;
import de.kortty.core.highlight.TerminalOutputHighlighter;
import de.kortty.model.AiProfile;
import de.kortty.model.ConnectionProtocol;
import de.kortty.model.ConnectionSettings;
import de.kortty.model.GlobalSettings;
import de.kortty.model.SSHTunnel;
import de.kortty.model.ServerConnection;
import de.kortty.model.TerminalRecordingScope;
import de.kortty.model.Theme;
import de.kortty.paste.PasteDecision;
import de.kortty.paste.PasteGuard;
import de.kortty.paste.PastePacer;
import de.kortty.paste.PasteProtectionSettings;
import de.kortty.paste.PasteRules;
import de.kortty.paste.PasteSource;
import de.kortty.paste.PasteTarget;
import de.kortty.paste.PasteWarningMode;
import de.kortty.plugin.terminaleffects.TerminalEffectAnimationSpeed;
import de.kortty.plugin.terminaleffects.TerminalEffectAppearance;
import de.kortty.plugin.terminaleffects.TerminalEffectConnectorWrapper;
import de.kortty.plugin.terminaleffects.TerminalEffectContext;
import de.kortty.plugin.terminaleffects.TerminalEffectPlugin;
import de.kortty.plugin.terminaleffects.TerminalEffectSession;
import de.kortty.shellintegration.BellCoalescer;
import de.kortty.shellintegration.CommandStatus;
import de.kortty.shellintegration.PaneOutputClock;
import de.kortty.shellintegration.PromptNavigator;
import de.kortty.shellintegration.RemoteNotificationText;
import de.kortty.shellintegration.ShellIntegrationEvent;
import de.kortty.shellintegration.ShellIntegrationSnippet;
import javafx.application.Platform;
import javafx.animation.KeyFrame;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.geometry.Insets;
import javafx.util.Duration;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollBar;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.input.Dragboard;
import javafx.scene.input.DragEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.TransferMode;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.UUID;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javafx.scene.control.ProgressIndicator;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;
import javafx.scene.layout.VBox;
import javafx.scene.Scene;
import org.apache.sshd.sftp.client.SftpClient;
import org.apache.sshd.sftp.common.SftpConstants;
import org.apache.sshd.sftp.common.SftpException;

/**
 * Terminal view component using SithTermFX for professional terminal emulation.
 */
public class TerminalView extends BorderPane {
    
    private static final Logger logger = LoggerFactory.getLogger(TerminalView.class);
    private static final String AGENT_SHORTCUT_DISPATCHER_INSTALLED_KEY = "kortty.agentShortcutDispatcherInstalled";
    private static final Duration AGENT_SHELL_KEEPALIVE_INTERVAL = Duration.minutes(4);
    
    /**
     * Callback interface for creating new connections (e.g., via QuickConnect dialog).
     * Used when user requests a split with a new connection to a different server.
     */
    @FunctionalInterface
    public interface NewConnectionCallback {
        /**
         * Called when user requests a split with a new connection.
         * Implementation should show a connection dialog and return the result.
         * @return ConnectionResult with connection details, or null if cancelled
         */
        @Nullable ConnectionResult requestNewConnection();
    }
    
    /**
     * Result of a new connection request.
     */
    public static class ConnectionResult {
        public final ServerConnection connection;
        public final String password;
        /** The temporary SSH key the connection signs in with, or null. */
        public final de.kortty.model.TemporarySSHKey temporarySSHKey;

        public ConnectionResult(ServerConnection connection, String password) {
            this(connection, password, null);
        }

        public ConnectionResult(ServerConnection connection, String password,
                                de.kortty.model.TemporarySSHKey temporarySSHKey) {
            this.connection = connection;
            this.password = password;
            this.temporarySSHKey = temporarySSHKey;
        }
    }

    /**
     * Handler for the Summarize / Solve / Ask context-menu entries. {@code runContext} identifies
     * the pane the menu was opened on (connector + tracked working directory) so the handler can
     * offer the selected file name's content as a chat attachment; it is {@code null} when the
     * pane has no connected session.
     */
    @FunctionalInterface
    public interface AiSelectionHandler {
        void handle(
            AiAction action,
            @Nullable AiProfile profile,
            String selectedText,
            @Nullable TerminalAgentRunContext runContext);
    }

    /**
     * Handles "Summarize Recent Output": {@code output} is what the pane printed last (see
     * {@link TerminalRecentOutputSource}), read on the FX thread when the item was picked. While
     * none is set (the policy does not allow AI chats) the item is shown greyed out.
     */
    @FunctionalInterface
    interface AiRecentOutputHandler {
        void handle(
            @Nullable AiProfile profile,
            TerminalRecentOutputSource.RecentOutput output,
            @Nullable TerminalAgentRunContext runContext);
    }

    @FunctionalInterface
    public interface TerminalTextFileLoadHandler {
        void handle(@Nullable TerminalAgentRunContext runContext, String selectedText);
    }

    /**
     * Opens the file a link in a pane points to, a path printed as plain text or an OSC 8
     * {@code file:} target, read as text into the Snippet Editor. {@code runContext} is the pane's,
     * or {@code null} when its session is not connected.
     */
    @FunctionalInterface
    public interface TerminalPathOpenHandler {
        void handle(@Nullable TerminalAgentRunContext runContext, TerminalFileLink link);
    }

    @FunctionalInterface
    public interface TerminalAgentShortcutHandler {
        void handle(String rawCommand, @Nullable TerminalAgentRunContext runContext);
    }

    @FunctionalInterface
    public interface TerminalAgentContextHandler {
        void handle(@Nullable TerminalAgentRunContext runContext);
    }

    /**
     * Handler for the AI-agent "Ask" context-menu entry. Receives the terminal text that was
     * selected when the menu was opened, so the question can be answered about that selection.
     */
    @FunctionalInterface
    public interface TerminalAgentAskHandler {
        void handle(@Nullable TerminalAgentRunContext runContext, String selectedText);
    }

    public record TerminalAgentRunContext(
        @Nullable SithTermFxWidget widget,
        ObservableTtyConnector connector,
        @Nullable String workingDirectory) {

        public TerminalAgentRunContext(@Nullable SithTermFxWidget widget, ObservableTtyConnector connector) {
            this(widget, connector, null);
        }
    }

    private static final class TerminalAgentRunState {
        private final String runId;
        private final TerminalAgentRunContext runContext;
        private final Runnable cancelHandler;
        private final Runnable toggleDetailsHandler;
        private Timeline shellKeepAliveTimeline;

        private TerminalAgentRunState(
            String runId,
            TerminalAgentRunContext runContext,
            @Nullable Runnable cancelHandler,
            @Nullable Runnable toggleDetailsHandler) {
            this.runId = runId;
            this.runContext = runContext;
            this.cancelHandler = cancelHandler;
            this.toggleDetailsHandler = toggleDetailsHandler;
        }
    }

    private record TerminalAgentShortcutInputFilterRegistration(
        @Nullable SithTermFxWidget widget,
        TerminalAgentShortcutInputFilter filter) {
    }

    /**
     * Immutable per-pane appearance override contributed by an active terminal effect.
     * Any {@code null} field means "inherit the tab baseline" (the connection settings).
     */
    private record PaneAppearanceOverride(
            String foregroundColor,
            String backgroundColor,
            String cursorColor,
            String cursorStyle,
            String fontFamily,
            Float fontSize) {

        /** Builds an override from an effect appearance, blank-to-null normalized, preserving cursor-blink preference. */
        static PaneAppearanceOverride from(TerminalEffectAppearance a, ConnectionSettings baseline) {
            if (a == null) {
                return null;
            }
            String cursorStyle = blankToNull(a.cursorStyle());
            if (cursorStyle != null && baseline != null) {
                boolean blinking = TerminalCursorStyleSupport.isBlinkingStyle(baseline.getCursorStyle());
                cursorStyle = TerminalCursorStyleSupport.withBlinkingPreference(cursorStyle, blinking);
            }
            Float fontSize = (a.fontSize() != null && a.fontSize() > 0) ? a.fontSize().floatValue() : null;
            return new PaneAppearanceOverride(
                    blankToNull(a.foregroundColor()),
                    blankToNull(a.backgroundColor()),
                    blankToNull(a.cursorColor()),
                    cursorStyle,
                    blankToNull(a.fontFamily()),
                    fontSize);
        }

        private static String blankToNull(String s) {
            return (s == null || s.isBlank()) ? null : s;
        }
    }

    /**
     * Runtime state of a terminal effect active on a single pane (widget). Replaces the former
     * tab-wide single-effect holder: effects are now owned per pane via {@link #paneEffects}.
     */
    private static final class PaneEffect {
        private final String pluginId;
        private TerminalEffectSession session;
        private ConnectionSettings baselineSettings;
        private double animationSpeed;
        private PaneAppearanceOverride override;

        private PaneEffect(String pluginId, double animationSpeed, ConnectionSettings baselineSettings) {
            this.pluginId = pluginId;
            this.animationSpeed = animationSpeed;
            this.baselineSettings = baselineSettings;
        }
    }
    
    private final ServerConnection connection;
    private final ConnectionSettings settings;
    // The theme picked from the context menu: this tab only, for the session, never saved. FX thread.
    private final RuntimeThemeOverride runtimeThemeOverride = new RuntimeThemeOverride();
    private final String password;
    private de.kortty.model.TemporarySSHKey temporarySSHKey;  // For split connections with temporary key
    // The connection each split pane runs when it is not the tab's (a "new connection" split and
    // the same-server splits made from it), so a same-server split opens on the pane's own server.
    private final PaneOrigins<SithTermFxWidget, TtyConnector> paneOrigins = new PaneOrigins<>();
    // The tab's color, the frame switch and the color resolver the window last applied, so a pane
    // whose own connection has another color can be framed in it; null until then and after cleanup.
    // FX thread.
    private PaneConnectionColors.Scheme paneColorScheme;
    // Told the tab tooltip's line about such panes (null for none) whenever it may have changed. FX thread.
    private Consumer<String> paneConnectionsListener;
    /** Told what the tab's isolation shield and incognito spy show; FX thread. */
    private Consumer<IsolationMarkers.Markers> isolationMarkersListener;

    /** Set once {@link #cleanup()} ran: the tab is closed, and a split layout restore stops. */
    private volatile boolean cleanedUp;

    private TerminalSplitPane splitPane;
    // Quick select (Edit > Quick Select): its key filters are the split pane's first.
    private TerminalQuickSelectController quickSelect;
    private StackPane terminalContainer;
    private String terminalAgentBusyStylesheetUrl;
    private SithTermFxWidget terminalWidget;  // Primary widget (first terminal in split)
    // Written by the connect thread, read by disconnect/session-end callbacks on other threads.
    private volatile TtyConnector ttyConnector;
    // True when the last connect attempt failed permanently (auth/host-key/configuration/policy).
    private volatile boolean lastConnectFailurePermanent;
    // Screen text a project saved for this tab, shown locally once the first connect succeeds.
    // Set on the FX thread before connect(), consumed (getAndSet(null)) on the FX thread.
    private final AtomicReference<PendingRestoredHistory> pendingRestoredHistory = new AtomicReference<>();
    /**
     * The directory the session snapshot saved for this tab's local shell: the primary pane's shell
     * starts there on its first successful connect, while the directory still exists.
     */
    private final AtomicReference<String> restoredWorkingDirectory = new AtomicReference<>();
    /**
     * The saved output (session snapshot, Settings › Window › Session Restore) the primary pane shows
     * on its first successful connect: the file name, until it was loaded on the connect thread.
     */
    private final AtomicReference<String> pendingScrollbackRef = new AtomicReference<>();
    /** The file name of the primary pane's saved output; a split pane never shows the same file. */
    private volatile @Nullable String restoredPrimaryScrollbackRef;
    /** Loads a pane's saved output by its file name, off the FX thread; null while none is restored. */
    private volatile java.util.function.@Nullable Function<String, Optional<de.kortty.core.ScrollbackSnapshotCodec.Decoded>>
        restoredScrollbackLoader;
    /** The working directory each local-shell pane is saved with in the session snapshot. */
    private final PaneWorkingDirectoryTracker<SithTermFxWidget> paneWorkingDirectories =
        new PaneWorkingDirectoryTracker<>(TerminalView::scheduleWorkingDirectoryRead, this::fireSessionStateChanged);
    /** Told on the FX thread when something only the session snapshot keeps changed (a pane's directory). */
    private volatile Runnable onSessionStateChanged;
    private Runnable onAgentTabClosed;
    private volatile Consumer<ObservableTtyConnector> onAgentConnectorDisconnected;
    // Single tab-wide font-size source. Every per-pane provider delegates its font-size reads/writes
    // here, so Cmd/Ctrl +/- zoom and reset stay global across all splits.
    private DynamicFontSizeSettingsProvider sharedFontSource;
    // One settings provider per pane (widget). Each carries a nullable per-pane appearance override so
    // an effect can recolor / re-font a single pane without touching its siblings.
    private final Map<SithTermFxWidget, KorTTYSettingsProvider> paneProviders = new ConcurrentHashMap<>();
    // Terminal background transparency as a percentage: 0 = fully opaque (default), 100 = fully
    // transparent. Applied to the window/default background alpha only; glyph colours stay opaque.
    // Read live by each pane's settings provider and by applyStyleStateColors.
    private volatile int backgroundTransparencyPercent = 0;
    private final int defaultFontSize;
    /** Font size and family at tab open (from connection settings before theme/global). Reset uses these so zoom reset matches what user saw. */
    private final int connectionSavedFontSize;
    private final String connectionSavedFontFamily;
    
    private DisconnectListener externalDisconnectListener;
    private Runnable onConnectedCallback;
    private Runnable onMoshInterruptedCallback;
    private de.kortty.core.TerminalLogger terminalLogger;
    /** Opened with File › New Incognito Session: incognito whatever the connection says. */
    private volatile boolean incognitoRequested;
    /** The isolation this tab was opened with ({@code kortty-cli tab create --isolation}), or null. */
    private volatile de.kortty.isolation.IsolationLevel isolationRequested;
    private NewConnectionCallback newConnectionCallback;
    
    // Timestamp gutter support: maps each widget to its gutter
    private final Map<SithTermFxWidget, TimestampGutter> gutterMap = new ConcurrentHashMap<>();
    // Last absolute line we added a timestamp for (per widget), to detect new prompt lines from server
    private final Map<SithTermFxWidget, Integer> lastTimestampLineByWidget = new ConcurrentHashMap<>();
    // Timestamp history per widget, independent from gutter visibility/UI state
    private final Map<SithTermFxWidget, TreeMap<Integer, LocalDateTime>> timestampHistoryByWidget = new ConcurrentHashMap<>();
    // Tracks whether we are waiting for "command finished" timestamp after user pressed Enter.
    private final Map<SithTermFxWidget, Boolean> awaitingCommandCompletionByWidget = new ConcurrentHashMap<>();
    // Debounce timer per widget: a short quiet period marks command completion.
    private final Map<SithTermFxWidget, PauseTransition> commandCompletionTimerByWidget = new ConcurrentHashMap<>();
    // Absolute line where the current command started (Enter pressed).
    private final Map<SithTermFxWidget, Integer> commandStartLineByWidget = new ConcurrentHashMap<>();
    // System.nanoTime() of that Enter, to tell whether the shell marked the command (OSC 133;C).
    private final Map<SithTermFxWidget, Long> commandEnterNanosByWidget = new ConcurrentHashMap<>();
    // Counts the lines a full scrollback drops from its top, so the absolute-line keys above can
    // follow their command lines instead of drifting (and colliding on the bottom row).
    private final Map<SithTermFxWidget, ScrollbackTrimTracker> scrollbackTrimTrackerByWidget = new ConcurrentHashMap<>();
    // OSC 133 command marks per pane and prompt navigation; marks are runtime-only.
    private final ShellIntegrationController shellIntegration = new ShellIntegrationController(
        TerminalView::isShellIntegrationEnabled, MainWindow.previousPromptAccelerator(), MainWindow.nextPromptAccelerator());

    // Optional listener called when timestamp gutter visibility is toggled (e.g. from context menu)
    private Runnable timestampToggleListener;
    private Runnable onReconnectRequested;
    private final Map<SithTermFxWidget, SplitReconnect> splitReconnects = new java.util.IdentityHashMap<>();

    private static final class SplitReconnect {
        final TtyConnector lostConnector;
        final PauseTransition timer = new PauseTransition();
        int attempts;
        boolean connecting;

        SplitReconnect(TtyConnector connector) { lostConnector = connector; }
    }
    private AiSelectionHandler aiSelectionHandler;
    private @Nullable AiRecentOutputHandler aiRecentOutputHandler;
    private java.util.function.BooleanSupplier menuBarHiddenSupplier;
    private Runnable menuBarRestoreHandler;
    private TerminalTextFileLoadHandler terminalTextFileLoadHandler;
    /** Opens SFTP on a pane's session in its folder ("Open SFTP here"); null hides the pane item. */
    private java.util.function.@Nullable Consumer<SithTermFxWidget> sftpHereHandler;
    /** Opens the SFTP manager on a pane's session in a given folder (the remote files sidebar). */
    private java.util.function.@Nullable BiConsumer<SithTermFxWidget, String> sftpOpenAtHandler;
    /** The remote files sidebar and the slot it is docked in; null while hidden. */
    private @Nullable TerminalRemoteSidebar remoteSidebar;
    private volatile javafx.scene.layout.@Nullable HBox remoteSidebarDock;
    private de.kortty.model.TerminalRemoteSidebarPosition remoteSidebarPosition =
        de.kortty.model.TerminalRemoteSidebarPosition.HIDDEN;
    /** Told on the emulator thread of each OSC 133 prompt-start mark of a pane. */
    private final List<Consumer<SithTermFxWidget>> promptMarkListeners = new CopyOnWriteArrayList<>();
    /** Told on the FX thread when a pane's connector connected or disconnected. */
    private final List<Runnable> paneSessionListeners = new CopyOnWriteArrayList<>();
    // Read on the emulator thread too, when an OSC 8 file: link arrives.
    private volatile TerminalPathOpenHandler terminalPathOpenHandler;
    private TerminalAgentContextHandler aiAgentHandler;
    private TerminalAgentAskHandler aiAgentAskHandler;
    private TerminalAgentContextHandler aiPlanningHandler;
    private TerminalAgentShortcutHandler terminalAgentShortcutHandler;
    private final Map<SithTermFxWidget, AgentDesignHost> terminalAgentActivityPanels = new ConcurrentHashMap<>();
    // Fired when the set of terminal widgets changes (split opened/closed) so a side dock can rebuild.
    private Runnable onWidgetSetChanged;
    // Fired when the user requests closing the tab from within the terminal (e.g. Ctrl+D on a local cmd/PowerShell).
    private Runnable onCloseTabRequest;
    // One terminal/split widget can host several concurrent agent runs, keyed by runId.
    private final Map<SithTermFxWidget, Map<String, TerminalAgentRunState>> terminalAgentRunStates = new ConcurrentHashMap<>();
    private ObservableTtyConnector.DataListener terminalLoggerDataListener;
    // The tab owns one journal. Each selected pane has an independent terminal stream in it.
    private final Map<SithTermFxWidget, JournalCapture> paneJournals = new ConcurrentHashMap<>();
    private int nextJournalSource = 1;
    private volatile boolean journalAllPanes;
    private volatile boolean journalScopeChosen;

    private static final class JournalCapture {
        private final SessionJournalSession session;
        private final SessionJournalSession.TerminalCapture stream;
        private volatile ObservableTtyConnector connector;
        private ObservableTtyConnector.DataListener listener;
        private volatile boolean ready;

        private JournalCapture(SessionJournalSession session,
                SessionJournalSession.TerminalCapture stream, boolean ready) {
            this.session = session;
            this.stream = stream;
            this.ready = ready;
        }

        private synchronized void bind(ObservableTtyConnector next) {
            detach(connector);
            connector = next;
            attachWhenReady();
        }

        private synchronized void seedFinished() {
            ready = true;
            attachWhenReady();
        }

        private void attachWhenReady() {
            if (ready && connector != null && connector.isConnected() && session.isActive()) {
                listener = stream::appendOutputChunk;
                connector.addDataListener(listener);
            }
        }

        private synchronized void detach(TtyConnector expected) {
            if (connector != null && connector == expected) {
                if (listener != null) {
                    connector.removeDataListener(listener);
                }
                connector = null;
                listener = null;
            }
        }

        private synchronized void detach() {
            detach(connector);
        }
    }
    private volatile java.util.function.Consumer<de.kortty.core.SessionJournalAiPreflight.Result> journalAiPreflightListener;
    private String journalTabSessionId;
    private java.util.function.Consumer<SithTermFxWidget> journalScreenshotHandler;
    private Consumer<SithTermFxWidget> journalNoteHandler;
    private Runnable paneJournalStateListener;
    private final Map<SshTtyConnector, ObservableTtyConnector.DataListener> terminalAgentPromptDataListeners = new ConcurrentHashMap<>();
    private final Map<ObservableTtyConnector, TerminalAgentShortcutInputFilterRegistration>
        terminalAgentShortcutInputFilters = new ConcurrentHashMap<>();
    private final Map<SithTermFxWidget, TerminalModelListener> terminalRecordingModelListeners = new ConcurrentHashMap<>();
    /** Stable identity of this tab for coding-agent {@link PaneRef}s (one UUID per TerminalView lifetime). */
    private final String terminalViewId = UUID.randomUUID().toString();
    private final Map<SithTermFxWidget, CodingAgentMonitor> codingAgentMonitors = new ConcurrentHashMap<>();
    private final Map<SithTermFxWidget, TerminalModelListener> codingAgentModelListeners = new ConcurrentHashMap<>();
    /** Keyword highlighting engine per pane; attached for every pane, dormant while no rule set is active. */
    private final Map<SithTermFxWidget, TerminalOutputHighlighter> terminalHighlighters = new ConcurrentHashMap<>();
    /**
     * The pane's runtime highlight rule-set choice (a set id or {@code "none"}); absent = inherit the
     * connection's and then the global default. Never persisted; a new split inherits its parent's.
     */
    private final Map<SithTermFxWidget, String> paneHighlightOverride = new ConcurrentHashMap<>();
    /** The rule set each pane showed last in this session, which the highlighting toggle switches back on. */
    private final Map<SithTermFxWidget, String> paneLastHighlightSet = new ConcurrentHashMap<>();
    /**
     * Panes attached but not yet set up: the set a pane starts with is reported once its setup is done —
     * a split only knows its own connection and its parent's choice after the split hook, and a split
     * that fails to connect is released without ever counting as an activation.
     */
    private final java.util.Set<SithTermFxWidget> pendingHighlightReports = ConcurrentHashMap.newKeySet();
    /** Canvas focus observers per pane (Stage 2): feed the focused-widget listeners and done-until-seen. */
    private final Map<SithTermFxWidget, javafx.beans.value.ChangeListener<Boolean>> paneFocusListeners =
        new ConcurrentHashMap<>();
    /** DECSET 2004 trackers per pane, registered on the pane's base connector data stream. */
    private final Map<SithTermFxWidget, PasteTracking> codingAgentPasteTrackers = new ConcurrentHashMap<>();
    /**
     * When each pane last received output, stamped by its colour filter on the emulator thread
     * (output only, never what is typed); read by the activity and silence monitoring of the tab
     * ({@link TerminalActivityWatcher}). One clock per pane, kept across re-decorations of its
     * connector, so a Mosh recovery that re-decorates a live pane keeps its quiet spell.
     */
    private final Map<SithTermFxWidget, PaneOutputClock> paneOutputClocks = new ConcurrentHashMap<>();
    /**
     * Sends a paste line by line when Settings → Terminal → Paste protection sets a line delay. While
     * a pane is pacing a paste, {@link #pasteInputHold} holds its keys (Esc stops the paste), broadcast
     * mode skips it, and its corner shows the progress.
     */
    private final PastePacer pastePacer = new PastePacer(PastePacer.Scheduler.sharedTimer(Platform::runLater),
        new PastePacingIndicators(this::pastePacingIndicatorHost));
    private final PasteInputHold pasteInputHold = new PasteInputHold(pastePacer);
    /**
     * Every paste into a pane of this tab: the paste shortcut, Edit → Paste, the context menu, a
     * middle-click and text dropped onto a pane. It asks first when Settings → Terminal → Paste
     * protection says so (line breaks, control characters, a large paste), removes bracketed-paste
     * markers from the text, brackets the paste itself when the program in the pane has bracketed
     * paste enabled, and paces it when a line delay is set. A pane whose connection sets its own
     * paste warning or line delay follows that instead ({@link #pasteConnectionOf}).
     */
    private final PasteGuard pasteGuard = new PasteGuard(
        target -> pasteRules(TerminalView::readGlobalSettings, pasteConnectionOf(target)),
        new PasteConfirmationDialog(this::pasteConfirmationOwner), pastePacer,
        target -> pasteLineDelayMs(TerminalView::readGlobalSettings, pasteConnectionOf(target)));
    private final List<Consumer<SithTermFxWidget>> focusedWidgetListeners = new CopyOnWriteArrayList<>();
    /** The pane whose canvas most recently gained keyboard focus (null before the first focus). */
    private volatile SithTermFxWidget lastFocusedWidget;
    /**
     * The titles the programs in the panes set (OSC 0/2), cleaned and reduced to the focused pane's;
     * handed to the tab on the FX thread. Never touches a color: the title is text only.
     */
    private final ShellTitleTracker<SithTermFxWidget> shellTitles =
        new ShellTitleTracker<>(Platform::runLater, this::getFocusedWidget, TerminalView::isTabTitleFromShellEnabled);
    /** Each pane's title listener on its terminal, so a closing pane can take it off again. */
    private final Map<SithTermFxWidget, TerminalApplicationTitleListener> shellTitleListeners = new ConcurrentHashMap<>();
    /** Told on the FX thread which pane rang the bell; set by the tab, null once the tab is cleaned up. */
    private volatile Consumer<SithTermFxWidget> bellListener;
    /**
     * Told on the FX thread which pane finished a command the shell marked, and how; set by the tab,
     * null once the tab is cleaned up.
     */
    private volatile BiConsumer<SithTermFxWidget, CommandStatus> commandFinishedListener;
    /**
     * Told on the FX thread which pane's program asked for a desktop notification (OSC 9, OSC 777),
     * and its cleaned text; set by the tab, null once the tab is cleaned up.
     */
    private volatile BiConsumer<SithTermFxWidget, RemoteNotificationText> remoteNotificationListener;
    /**
     * Told on the FX thread which pane's program asked to put text on the clipboard (OSC 52), with
     * the still undecoded write; set by the tab, null once the tab is cleaned up.
     */
    private volatile BiConsumer<SithTermFxWidget, ShellIntegrationEvent.ClipboardWrite> clipboardWriteListener;
    /**
     * What the programs in this tab's panes may do with the clipboard through OSC 5522, set on every pane
     * that does not run in the strict terminal mode; set by the tab, null once the tab is cleaned up.
     */
    private volatile TerminalClipboardAccess clipboardAccess;
    /**
     * Told on the FX thread which pane's highlight rules with an action matched new output (one pass's
     * worth, at most one per rule); set by the tab, null once the tab is cleaned up.
     */
    private volatile BiConsumer<SithTermFxWidget, List<TerminalOutputHighlighter.LineMatch>> highlightTriggerListener;

    /** A bracketed-paste tracker together with the connector it listens on, so a rebind can detach it. */
    private record PasteTracking(BracketedPasteTracker tracker, ObservableTtyConnector connector) {}
    private final LocalProcessInspector codingAgentProcessInspector = new LocalProcessInspector();
    private final Map<ObservableTtyConnector, ObservableTtyConnector.InputActivityListener> terminalRecordingInputListeners = new ConcurrentHashMap<>();
    private final Map<SithTermFxWidget, StringBuilder> agentShortcutBuffers = new ConcurrentHashMap<>();
    private final StringBuilder agentShortcutPromptTail = new StringBuilder();
    private final Map<SshTtyConnector, StringBuilder> terminalAgentOscBuffers = new ConcurrentHashMap<>();
    /** The start of an OSC 133 shell-integration mark in raw output, before its letter (A, B, C, D). */
    private static final String OSC_133_PREFIX = "\u001B]133;";
    // At a shell prompt: from the OSC 133 marks while shell integration is on, else from the prompt's text.
    private volatile boolean agentShortcutPromptReady;
    private TerminalAgentCompletionPopup agentCompletionPopup;
    private volatile boolean timestampGuttersVisibleState;
    private volatile boolean terminalScrollbarsVisible = true;
    // Seed speed for panes that don't yet have an effect (used when a pane inherits/gains one).
    private double defaultEffectAnimationSpeed = TerminalEffectAnimationSpeed.DEFAULT;
    // One active effect per pane (widget). Absent key = no effect on that pane.
    private final Map<SithTermFxWidget, PaneEffect> paneEffects = new ConcurrentHashMap<>();
    // Access reasons answered in this tab. A CyberArk-style host asks again on every
    // authentication, so a split would re-open a dialog the user already answered for this tab;
    // every connector this view builds replays that answer instead.
    private final de.kortty.core.AccessReasonMemory accessReasonMemory =
        new de.kortty.core.AccessReasonMemory();
    // The tab's SSH tunnels. Owned once per tab, not per pane: they are attached to the first SSH
    // session after login, stopped before every reconnect and re-attached afterwards, and moved to
    // a same-server split when the pane carrying them goes away. Split connectors never open any.
    private final SshTunnelManager tunnelManager = new SshTunnelManager();
    // The connector whose session carries the tunnels right now (primary pane or re-homed split).
    private volatile SshTtyConnector tunnelOwnerConnector;
    // Deep copies of the tunnel set last attached, reused when the tunnels move to another pane.
    private volatile List<SSHTunnel> attachedTunnels = List.of();
    private volatile boolean attachedTunnelsShared;
    // Deep copies of the tunnel set last read for this tab, whether it opened, was refused or was
    // declined: a saved connection whose tunnels still match it leaves the tab alone.
    private volatile List<SSHTunnel> evaluatedTunnels = List.of();
    // The primary connector a successful connect has queued startTunnelsAfterConnect for, until
    // that has run: that start reads the saved tunnels itself, so a save in between leaves it alone.
    private volatile TtyConnector pendingTunnelStartConnector;
    // The one-time confirmation of the tab's tunnel sets; it also remembers this tab's answers, so
    // reconnects of the same tab do not ask again. FX thread only.
    private final de.kortty.core.SshTunnelApprovalGate tunnelApprovals =
        new de.kortty.core.SshTunnelApprovalGate(SshTunnelApprovals::shared);
    private volatile TerminalRecordingSession terminalRecordingSession;
    private volatile TerminalRecordingScope terminalRecordingScope = TerminalRecordingScope.ACTIVE_SPLIT;
    private volatile List<SithTermFxWidget> terminalRecordingTargetWidgets = List.of();
    
    public TerminalView(ServerConnection connection, String password) {
        this(connection, password, null);
    }
    
    public TerminalView(ServerConnection connection, String password, de.kortty.model.TemporarySSHKey temporarySSHKey) {
        if (connection == null) {
            throw new IllegalArgumentException("connection must not be null");
        }
        this.connection = connection;
        this.password = password;
        this.temporarySSHKey = temporarySSHKey;
        // Capture the connection's own font size and family at open (before theme resolution) for
        // zoom reset. A connection that follows the global settings has none of its own: its stored
        // values are not what the tab shows, so the reset falls back to the global defaults.
        ConnectionSettings connSettingsForReset =
                ConnectionSettingsSupport.usesOwnTerminalSettings(connection.getSettings())
                        ? connection.getSettings() : null;
        int savedSize = 0;
        String savedFamily = null;
        if (connSettingsForReset != null) {
            if (connSettingsForReset.getFontSize() > 0) savedSize = connSettingsForReset.getFontSize();
            if (connSettingsForReset.getFontFamily() != null && !connSettingsForReset.getFontFamily().isEmpty()) {
                savedFamily = connSettingsForReset.getFontFamily();
            }
        }
        this.connectionSavedFontSize = savedSize;
        this.connectionSavedFontFamily = savedFamily;
        
        ConnectionSettings connSettings = resolveInitialSettings(connection);
        if (connection.getSettings() == null) {
            connection.setSettings(new ConnectionSettings());
            logger.warn("Connection '{}' had no settings, using effective terminal defaults", connection.getName());
        }
        // Resolve theme if themeId is set
        ConnectionSettings effective = connSettings;
        String themeId = connSettings.getThemeId();
        if (themeId != null && !themeId.isEmpty()) {
            try {
                var tm = KorTTYApplication.getInstance().getThemeManager();
                if (tm != null) {
                    effective = tm.resolveSettings(connSettings, themeId, isThemeFontApplyEnabled());
                }
            } catch (Exception e) {
                // Use connection settings
            }
        }
        this.settings = effective;
        this.defaultFontSize = settings.getFontSize();
        this.timestampGuttersVisibleState = isCommandTimestampsEnabled();
        // A pane's OSC 133 marks changed a command's status: show it in the pane's gutter.
        shellIntegration.setStatusesChangedListener(widget -> Platform.runLater(() -> updateCommandStatuses(widget)));
        // A command the shell marked finished after at least a second: the tab decides whether to tell.
        shellIntegration.setCommandFinishedListener(
            (widget, status) -> Platform.runLater(() -> onPaneCommandFinished(widget, status)));
        // A program asked for a desktop notification (OSC 9/777): the tab decides whether to show it.
        shellIntegration.setRemoteNotificationListener(widget -> Platform.runLater(() -> onPaneRemoteNotification(widget)));
        // A program asked to put text on the clipboard (OSC 52): the tab's setting decides.
        shellIntegration.setClipboardWriteListener(widget -> Platform.runLater(() -> onPaneClipboardWrite(widget)));
        // OSC 133 prompt marks, for the remote files sidebar (emulator thread; listeners hand off).
        shellIntegration.setPromptMarkListener(widget -> {
            for (Consumer<SithTermFxWidget> listener : promptMarkListeners) {
                listener.accept(widget);
            }
        });
        // The session carrying the tunnels closed while it still owned them: if its pane is gone
        // (the user closed it or typed exit there), move them to another pane of the same server.
        tunnelManager.setOwnerClosedListener(session -> Platform.runLater(this::rehomeTunnelsIfOwnerGone));
        
        initializeTerminal();
    }

    private static ConnectionSettings resolveInitialSettings(ServerConnection connection) {
        return resolveEffectiveSettings(connection != null ? connection.getSettings() : null);
    }

    private static ConnectionSettings resolveEffectiveSettings(ConnectionSettings connectionSettings) {
        try {
            var app = KorTTYApplication.getInstance();
            var globalSettings = app != null && app.getGlobalSettingsManager() != null
                    ? app.getGlobalSettingsManager().getSettings()
                    : null;
            var globalDefaults = globalSettings != null ? globalSettings.getDefaultTerminalSettings() : null;
            // The blink flag comes from its own setting, not from whichever style a profile or a
            // per-connection override happens to carry.
            Boolean cursorBlink = globalSettings != null ? globalSettings.isTerminalCursorBlink() : null;
            return ConnectionSettingsSupport.effectiveTerminalSettings(connectionSettings, globalDefaults, cursorBlink);
        } catch (Exception e) {
            return ConnectionSettingsSupport.effectiveTerminalSettings(
                    connectionSettings,
                    null);
        }
    }
    
    private void initializeTerminal() {
        // Single tab-wide font-size source (enables Cmd/Ctrl+Plus/Minus zoom). Every per-pane provider
        // delegates its font size here, so zoom/reset stay global across all splits.
        sharedFontSource = new DynamicFontSizeSettingsProvider(defaultFontSize);

        // Re-render every terminal when the shared font size changes.
        sharedFontSource.addFontSizeListener(this::updateAllTerminalFonts);

        // Create SplitConnectorFactory that creates new SSH connections for splits
        SplitConnectorFactory connectorFactory = this::createSplitConnector;

        // Each pane gets its OWN settings provider (carrying a nullable per-pane appearance override),
        // all sharing the single font-size source above.
        java.util.function.Supplier<com.sithtermfx.ui.settings.SettingsProvider> providerFactory =
                () -> new KorTTYSettingsProvider(settings, sharedFontSource, () -> backgroundTransparencyPercent);

        // Create TerminalSplitPane with split support
        // Right-click context menu will show: Font size options + Split right/down + Close split
        splitPane = new TerminalSplitPane(providerFactory, connectorFactory, widget -> {
            registerPaneProvider(widget);
            // Multi-exec can take in every pane; the supplier reads the field, because the first
            // pane is set up inside the constructor, before splitPane is assigned.
            MultiExecCoordinator.shared().register(widget, () -> splitPane);
            setupWidgetEventHandlers(widget);
            configurePlainTextLinks(widget);
            applyCursorShape(widget);
            setupTimestampGutter(widget);
            applyTerminalScrollbarVisibility(widget);
            // Colours and scroll bar at the pane's alpha: a split or restored pane is never reached by
            // the theme pass that styles the first one, and its unstyled scroll bar showed as a fully
            // clear strip in a see-through window.
            applyStyleStateColors(widget);
        }, widget -> gutterMap.get(widget), this::createTerminalAgentActivityPanel, this::decorateTerminalConnector); // Left panel factory: returns the gutter created in setupTimestampGutter
        splitPane.setOnWidgetClosed(this::onPaneClosed); // Stop the pane's effect + release its provider/agent runs when its split closes
        splitPane.setOnWidgetSplitCreated((widget, request) -> { // New split panes inherit the source pane's highlight choice and effect
            inheritHighlightOnSplit(widget, request);
            inheritEffectOnSplit(widget, request);
            // Its origin is bound by now: a pane of another connection with another color gets its frame.
            refreshPaneConnectionColors(null);
            refreshIsolationMarkers(null);
            notifyPaneJournalStateChanged();
        });
        // The first pane is set up now (it was configured inside the constructor above): report the
        // rule set it starts with, if any.
        reportPendingHighlightActivations();
        splitPane.setPreserveEndedPane(this::preserveDisconnectedSplit);
        splitPane.setOnLastWidgetSessionEnded(() -> { // Only the LAST pane's exit closes the tab (splits close just their pane)
            if (wasConnectionLost()) {
                // The session ended because the transport died, not through a remote exit:
                // keep the tab open so the disconnect listener can show the reconnect UI.
                logger.info("Last pane session ended after connection loss - keeping tab open for reconnect");
                return;
            }
            if (onCloseTabRequest != null) {
                onCloseTabRequest.run();
            }
        });
        // Telemetry: count broadcast toggles (never keystrokes — the data path stays uninstrumented).
        splitPane.setOnBroadcastModeChanged(enabled -> {
            de.kortty.telemetry.Telemetry.track(de.kortty.telemetry.TelemetryEvents.BROADCAST_TOGGLED, Map.of(
                "enabled", enabled,
                "split_count", splitPane != null ? splitPane.getWidgetCount() : 0));
            // The tab marker and the status bars show broadcast mode next to multi-exec.
            MultiExecCoordinator.shared().refreshMarkers();
        });
        splitPane.setResetZoomCallback(this::resetZoom); // Reset zoom to connection or global default (not hardcoded 14)
        refreshPaneFocusRing();
        
        splitPane.setContextMenuLabel(this::terminalContextMenuLabel);
        // Register extra context menu items: Theme, Reconnect, Timestamp toggle
        splitPane.setExtraMenuItemsFactory(widget -> {
            java.util.List<javafx.scene.control.MenuItem> items = new java.util.ArrayList<>();
            if (menuBarRestoreHandler != null && menuBarHiddenSupplier != null && menuBarHiddenSupplier.getAsBoolean()) {
                javafx.scene.control.MenuItem showMenuBarItem =
                    new javafx.scene.control.MenuItem(terminalContextMenuLabel(widget, "menu.view.menuBar"));
                showMenuBarItem.setOnAction(e -> Platform.runLater(menuBarRestoreHandler));
                items.add(showMenuBarItem);
                items.add(new javafx.scene.control.SeparatorMenuItem());
            }
            String selectedText = getSelectedText(widget);
            List<AiProfile> aiProfiles = getConfiguredAiProfiles();
            boolean hasSelectedText = selectedText != null && !selectedText.isBlank();
            boolean hasExecutableAgentAction = aiAgentHandler != null && isTerminalAgentExecutionEnabled()
                && !isAiAgentDisabledForConnection();
            boolean hasAgentActions = hasExecutableAgentAction || aiAgentAskHandler != null || aiPlanningHandler != null;
            if (shouldShowLoadAsTextFileContextItem(selectedText, terminalTextFileLoadHandler != null)) {
                javafx.scene.control.MenuItem loadTextFileItem =
                    new javafx.scene.control.MenuItem(I18n.get("terminal.contextMenu.loadAsTextFile"));
                loadTextFileItem.setOnAction(e -> terminalTextFileLoadHandler.handle(
                    createTerminalAgentRunContext(widget),
                    selectedText));
                // After su/ssh inside the session the tab's tracked paths belong to the wrong
                // identity; the menu is rebuilt per show, so this re-enables on its own.
                TtyConnector menuBaseConnector = unwrapTerminalEffectConnector(widget.getTtyConnector());
                if (menuBaseConnector instanceof ObservableTtyConnector observableConnector
                    && isForeignSessionActive(widget, observableConnector)) {
                    loadTextFileItem.setDisable(true);
                }
                items.add(loadTextFileItem);
                items.add(new javafx.scene.control.SeparatorMenuItem());
            }
            // SFTP on this pane's own SSH session, in its folder; SSH panes only (not Mosh or local).
            if (sftpHereHandler != null && fileDropConnector(widget) != null) {
                javafx.scene.control.MenuItem sftpHereItem =
                    new javafx.scene.control.MenuItem(I18n.get("terminal.contextMenu.sftpHere"));
                java.util.function.Consumer<SithTermFxWidget> handler = sftpHereHandler;
                sftpHereItem.setOnAction(e -> handler.accept(widget));
                items.add(sftpHereItem);
                items.add(new javafx.scene.control.SeparatorMenuItem());
            }
            // A serial pane's line break condition (Cisco ROMMON, Linux SysRq).
            if (unwrapTerminalEffectConnector(widget.getTtyConnector()) instanceof SerialTtyConnector serial
                    && serial.isConnected()) {
                javafx.scene.control.MenuItem sendBreakItem =
                    new javafx.scene.control.MenuItem(I18n.get("terminal.contextMenu.sendBreak"));
                sendBreakItem.setOnAction(e -> sendSerialBreak(widget, null));
                items.add(sendBreakItem);
                items.add(new javafx.scene.control.SeparatorMenuItem());
            }
            // Without a selection the menu offers the pane's recent output instead.
            boolean offersRecentOutput = !hasSelectedText;
            if (shouldShowAiContextMenu(aiProfiles, hasSelectedText, hasAgentActions, offersRecentOutput)) {
                javafx.scene.control.Menu aiMenu = new javafx.scene.control.Menu(I18n.get("terminal.contextMenu.ai"));
                if (hasExecutableAgentAction) {
                    javafx.scene.control.MenuItem agentItem = new javafx.scene.control.MenuItem(I18n.get("terminal.contextMenu.ai.agent"));
                    agentItem.setOnAction(e -> aiAgentHandler.handle(createTerminalAgentRunContext(widget)));
                    aiMenu.getItems().add(agentItem);
                }
                if (aiAgentAskHandler != null) {
                    javafx.scene.control.MenuItem agentAskItem = new javafx.scene.control.MenuItem(I18n.get("terminal.contextMenu.ai.agentAsk"));
                    // Capture the selection at menu time so the question is answered about it.
                    agentAskItem.setOnAction(e -> aiAgentAskHandler.handle(createTerminalAgentRunContext(widget), selectedText));
                    aiMenu.getItems().add(agentAskItem);
                }
                if (aiPlanningHandler != null) {
                    javafx.scene.control.MenuItem planningItem = new javafx.scene.control.MenuItem(I18n.get("terminal.contextMenu.ai.plan"));
                    planningItem.setOnAction(e -> aiPlanningHandler.handle(createTerminalAgentRunContext(widget)));
                    aiMenu.getItems().add(planningItem);
                }
                // The newest run a KI-Agent design shows: designs drawn into the terminal have no button for it.
                AgentDesignHost designHost = terminalAgentActivityPanels.get(widget);
                javafx.scene.control.Menu lastRunMenu = designHost != null ? designHost.lastRunMenu(widget.getPane()) : null;
                if (lastRunMenu != null) {
                    aiMenu.getItems().add(lastRunMenu);
                }
                if (!aiMenu.getItems().isEmpty() && (hasSelectedText || offersRecentOutput)) {
                    aiMenu.getItems().add(new javafx.scene.control.SeparatorMenuItem());
                }
                if (offersRecentOutput) {
                    aiMenu.getItems().add(createAiRecentOutputMenu(aiProfiles, widget));
                }
                if (hasSelectedText) {
                    aiMenu.getItems().addAll(
                        createAiProfileMenu(I18n.get("terminal.contextMenu.ai.summarize"), AiAction.SUMMARIZE, aiProfiles, selectedText, widget),
                        createAiProfileMenu(I18n.get("terminal.contextMenu.ai.solve"), AiAction.SOLVE_PROBLEM, aiProfiles, selectedText, widget),
                        createAiProfileMenu(I18n.get("terminal.contextMenu.ai.ask"), AiAction.ASK, aiProfiles, selectedText, widget)
                    );
                }
                items.add(aiMenu);
                items.add(new javafx.scene.control.SeparatorMenuItem());
            }
            if (getSessionJournalSession(widget) != null) {
                if (journalScreenshotHandler != null) {
                    javafx.scene.control.MenuItem journalShotItem =
                        new javafx.scene.control.MenuItem(terminalContextMenuLabel(widget, "terminal.contextMenu.journalScreenshot"));
                    journalShotItem.setOnAction(e -> journalScreenshotHandler.accept(widget));
                    items.add(journalShotItem);
                }
                if (journalNoteHandler != null) {
                    javafx.scene.control.MenuItem journalNoteItem =
                        new javafx.scene.control.MenuItem(I18n.get("terminal.contextMenu.journalNote"));
                    journalNoteItem.setOnAction(e -> journalNoteHandler.accept(widget));
                    items.add(journalNoteItem);
                }
                if (journalScreenshotHandler != null || journalNoteHandler != null) {
                    items.add(new javafx.scene.control.SeparatorMenuItem());
                }
            }
            // Shell integration: the prompt entries while the pane has OSC 133 marks, else how to set it up.
            List<javafx.scene.control.MenuItem> shellIntegrationItems = buildShellIntegrationMenuItems(widget);
            if (!shellIntegrationItems.isEmpty()) {
                items.addAll(shellIntegrationItems);
                items.add(new javafx.scene.control.SeparatorMenuItem());
            }
            javafx.scene.control.Menu themeMenu = new javafx.scene.control.Menu(I18n.get("theme.menu"));
            try {
                var tm = KorTTYApplication.getInstance().getThemeManager();
                if (tm != null) {
                    for (Theme t : tm.getThemes()) {
                        javafx.scene.control.MenuItem mi = new javafx.scene.control.MenuItem(t.getName());
                        Theme theme = t;
                        mi.setOnAction(e -> applyThemeAtRuntime(theme));
                        themeMenu.getItems().add(mi);
                    }
                }
            } catch (Exception e) {
                // Theme manager not available
            }
            if (!themeMenu.getItems().isEmpty()) {
                items.add(themeMenu);
                items.add(new javafx.scene.control.SeparatorMenuItem());
            }
            // Keyword highlighting does not depend on the effect plugins, so it sits outside their block.
            javafx.scene.control.Menu highlightMenu = buildPaneHighlightMenu(widget);
            if (highlightMenu != null) {
                items.add(highlightMenu);
                items.add(new javafx.scene.control.SeparatorMenuItem());
            }
            if (TerminalEffectUiSupport.isTerminalEffectsEnabled()) {
                items.add(buildPaneEffectMenu(widget));
                items.add(new javafx.scene.control.SeparatorMenuItem());
            }
            javafx.scene.control.MenuItem reconnectItem = new javafx.scene.control.MenuItem(I18n.get("dashboard.reconnect"));
            reconnectItem.setOnAction(e -> {
                SplitReconnect reconnect = splitReconnects.get(widget);
                if (reconnect != null) {
                    reconnect.timer.stop();
                    reconnectSplit(widget, reconnect);
                } else if (onReconnectRequested != null) Platform.runLater(onReconnectRequested);
            });
            items.add(reconnectItem);
            items.add(new javafx.scene.control.SeparatorMenuItem());
            javafx.scene.control.CheckMenuItem timestampToggle =
                new javafx.scene.control.CheckMenuItem(terminalContextMenuLabel(widget, "menu.view.timestamps"));
            timestampToggle.setSelected(isTimestampGuttersVisible());
            timestampToggle.setOnAction(e -> {
                toggleTimestampGutters();
                if (timestampToggleListener != null) timestampToggleListener.run();
            });
            items.add(timestampToggle);
            return items;
        });
        
        terminalWidget = splitPane.getFocusedWidget();
        if (terminalWidget != null) applyCursorShape(terminalWidget);

        // Quick select's key filters go first: while it runs, every key, its typed character and any
        // input-method text stay out of the panes (agent lock, broadcast mirror and shell included).
        // The chord is the one in effect, which the user may rebind while the tab is open; the label
        // letters and the user's own patterns are read each time it starts, so a change applies at once.
        quickSelect = TerminalQuickSelectController.install(splitPane, MainWindow::effectiveQuickSelectAccelerator,
            () -> quickSelectSettings(TerminalView::readGlobalSettings));

        // Key handling at split-pane level runs before every pane: the agent input lock, the agent
        // shortcut and Ctrl+D come first. Navigation keys are encoded below, in each pane's own
        // filter (TerminalSplitPane.routeKeyPressed), which needs the real connector type.
        splitPane.setConnectorUnwrapper(TerminalView::unwrapTerminalEffectConnector);
        // A pane that is pacing a paste takes no keys, not even mirrored ones from broadcast mode,
        // so none lands between two pasted lines; Esc stops the paste (PasteInputHold). Broadcast
        // mode also leaves out a pane an AI agent run drives and one whose coding agent waits for a
        // decision, where a mirrored "y" and Enter would answer it (MirrorTargetGuard), and sends a
        // key typed at a password prompt only to the panes at one too (MirrorPasswordRule).
        splitPane.setMirrorTargetGuard(MirrorTargetGuard.accepting(
            pastePacer::isPacing, this::hasTerminalAgentRuns, this::codingAgentStateOf));
        splitPane.setMirrorInputRule(source -> MirrorPasswordRule.receiversOf(
            cursorLineOf(source), TerminalView::cursorLineOf));
        // Multi-exec: the keys typed in a member pane go to the other members of every tab and
        // window too, through the same guard (of the tab holding each target), password rule and
        // per-pane encoding; Extras in a pane's context menu lets the pane join or leave.
        splitPane.setInputMirror(MultiExecCoordinator.shared());
        splitPane.setMirrorMenuItemsFactory(this::multiExecMenuItems);
        splitPane.addEventFilter(KeyEvent.KEY_TYPED, this::holdKeyWhilePacingPaste);
        splitPane.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.isConsumed() || holdKeyWhilePacingPaste(event)) {
                return;
            }
            if (isEventTargetWithinAgentActivityPanel(event)) {
                // Keys typed into the agent's own UI (e.g. the sudo password prompt) must reach that
                // control's handlers instead of being swallowed by the terminal input lock below, so
                // ENTER can confirm the password just like the OK button does.
                return;
            }
            SithTermFxWidget eventWidget = resolveWidgetForKeyEvent(event);
            if (handleTerminalAgentInputLock(eventWidget, event)) {
                return;
            }
            if (eventWidget != null) {
                handleAgentShortcutKeyPressed(eventWidget, event);
                if (event.isConsumed()) {
                    return;
                }
            }
            // Ctrl+D closes the tab for local cmd.exe/PowerShell shells, which (unlike bash and SSH)
            // do not exit on EOF. Elsewhere Ctrl+D stays EOF so it reaches the shell/program normally.
            if (event.getCode() == KeyCode.D && event.isControlDown()
                && !event.isAltDown() && !event.isShiftDown() && !event.isMetaDown()) {
                SithTermFxWidget focused = eventWidget != null ? eventWidget : splitPane.getFocusedWidget();
                TtyConnector focusedConnector = focused != null ? focused.getTtyConnector() : null;
                if (ctrlDShouldCloseTab(focusedConnector)) {
                    event.consume();
                    if (onCloseTabRequest != null) {
                        onCloseTabRequest.run();
                    }
                    return;
                }
            }
            // Navigation keys (Tab, arrows, Home/End, F-keys, ...) continue to the split pane's
            // per-pane filter, which encodes them for that pane's mode (TerminalNavigationKeys).
        });
        
        // Require Shift+Alt/Option for pane-move drag; otherwise consume so terminal gets text selection
        splitPane.addEventFilter(MouseEvent.DRAG_DETECTED, e -> {
            if (splitPane.getWidgetCount() > 1 && !(e.isShiftDown() && e.isAltDown())) {
                logger.debug("TerminalView DnD gate: consume DRAG_DETECTED (shift={}, alt={}, ctrl={}, meta={})",
                        e.isShiftDown(), e.isAltDown(), e.isControlDown(), e.isMetaDown());
                e.consume();
            }
        });

        // Ctrl + mouse wheel (Cmd on macOS) zooms the terminal font instead of scrolling the buffer.
        // Filter runs before the terminal panel's own scroll handling, so we consume to suppress scrollback.
        splitPane.addEventFilter(javafx.scene.input.ScrollEvent.SCROLL, e -> {
            if (!(e.isControlDown() || e.isShortcutDown())) {
                return;
            }
            double dy = e.getDeltaY();
            if (dy == 0) {
                dy = e.getDeltaX();
            }
            if (dy > 0) {
                zoom(1);
                e.consume();
            } else if (dy < 0) {
                zoom(-1);
                e.consume();
            }
        });

        terminalContainer = new StackPane(splitPane);
        setCenter(terminalContainer);

        setupDragDrop();

        // Request focus on the terminal
        Platform.runLater(() -> {
            SithTermFxWidget focused = splitPane.getFocusedWidget();
            if (focused != null) {
                getPrimaryKeyEventTarget(focused).requestFocus();
            }
        });
    }

    public void setAiSelectionHandler(@Nullable AiSelectionHandler aiSelectionHandler) {
        this.aiSelectionHandler = aiSelectionHandler;
    }

    /** Sets what "Summarize Recent Output" does; {@code null} greys the item out. */
    void setAiRecentOutputHandler(@Nullable AiRecentOutputHandler aiRecentOutputHandler) {
        this.aiRecentOutputHandler = aiRecentOutputHandler;
    }

    /** Adds a "show menu bar" entry to the terminal context menu while the menu bar is hidden. */
    public void setMenuBarRestoreHandler(java.util.function.BooleanSupplier menuBarHidden, Runnable restoreHandler) {
        this.menuBarHiddenSupplier = menuBarHidden;
        this.menuBarRestoreHandler = restoreHandler;
    }

    public void setTerminalTextFileLoadHandler(@Nullable TerminalTextFileLoadHandler terminalTextFileLoadHandler) {
        this.terminalTextFileLoadHandler = terminalTextFileLoadHandler;
    }

    /** Adds "Open SFTP here" to the context menu of every SSH pane; null removes it. */
    public void setSftpHereHandler(java.util.function.@Nullable Consumer<SithTermFxWidget> handler) {
        this.sftpHereHandler = handler;
    }

    /**
     * Sets what opens the files that links in this tab's panes point to; while none is set (the
     * policy denies loading files into the Snippet Editor), no pane finds paths in plain text and
     * OSC 8 {@code file:} links stay plain text.
     */
    public void setTerminalPathOpenHandler(@Nullable TerminalPathOpenHandler terminalPathOpenHandler) {
        this.terminalPathOpenHandler = terminalPathOpenHandler;
    }

    public void setAiAgentHandler(TerminalAgentContextHandler aiAgentHandler) {
        this.aiAgentHandler = aiAgentHandler;
    }

    public void setAiAgentAskHandler(TerminalAgentAskHandler aiAgentAskHandler) {
        this.aiAgentAskHandler = aiAgentAskHandler;
    }

    public void setAiPlanningHandler(TerminalAgentContextHandler aiPlanningHandler) {
        this.aiPlanningHandler = aiPlanningHandler;
    }

    public void setTerminalAgentShortcutHandler(TerminalAgentShortcutHandler terminalAgentShortcutHandler) {
        this.terminalAgentShortcutHandler = terminalAgentShortcutHandler;
        logger.debug("Terminal AI shortcut handler {}", terminalAgentShortcutHandler != null ? "installed" : "cleared");
    }

    public void setTerminalAgentInputLocked(
        @Nullable TerminalAgentRunContext runContext,
        String runId,
        boolean locked,
        @Nullable Runnable cancelHandler,
        @Nullable Runnable toggleDetailsHandler) {
        TerminalAgentRunContext resolvedContext = runContext != null ? runContext : captureTerminalAgentRunContext();
        SithTermFxWidget widget = resolvedContext != null ? resolvedContext.widget() : null;
        if (runId == null || runId.isBlank()) {
            return;
        }
        if (locked && resolvedContext != null && widget != null) {
            Map<String, TerminalAgentRunState> runs =
                terminalAgentRunStates.computeIfAbsent(widget, ignored -> new ConcurrentHashMap<>());
            TerminalAgentRunState previousState = runs.get(runId);
            stopTerminalAgentShellKeepAlive(previousState);
            TerminalAgentRunState state = new TerminalAgentRunState(runId, resolvedContext, cancelHandler, toggleDetailsHandler);
            runs.put(runId, state);
            startTerminalAgentShellKeepAlive(state);
        } else if (!locked && widget != null) {
            Map<String, TerminalAgentRunState> runs = terminalAgentRunStates.get(widget);
            if (runs != null) {
                TerminalAgentRunState previousState = runs.remove(runId);
                stopTerminalAgentShellKeepAlive(previousState);
                if (runs.isEmpty()) {
                    terminalAgentRunStates.remove(widget);
                }
            }
        }
        // Keep the cursor visible even while locked: the user may keep typing the next command
        // during an active run, so the terminal must not look frozen.
        Platform.runLater(() -> setCursorVisible(widget, true));
    }

    public @Nullable TerminalAgentRunContext captureTerminalAgentRunContext() {
        SithTermFxWidget focused = splitPane != null ? splitPane.getFocusedWidget() : terminalWidget;
        return createTerminalAgentRunContext(focused);
    }

    private @Nullable TerminalAgentRunContext createTerminalAgentRunContext(@Nullable SithTermFxWidget widget) {
        if (widget == null) {
            return null;
        }
        TtyConnector connector = unwrapTerminalEffectConnector(widget.getTtyConnector());
        if (connector instanceof ObservableTtyConnector agentConnector && agentConnector.isConnected()) {
            return createTerminalAgentRunContext(widget, agentConnector, null);
        }
        return null;
    }

    private @Nullable TerminalAgentRunContext createTerminalAgentRunContext(ObservableTtyConnector connector) {
        return createTerminalAgentRunContext(connector, null);
    }

    private @Nullable TerminalAgentRunContext createTerminalAgentRunContext(ObservableTtyConnector connector, @Nullable String workingDirectory) {
        if (connector == null || !connector.isConnected()) {
            return null;
        }
        return createTerminalAgentRunContext(findWidgetForConnector(connector), connector, workingDirectory);
    }

    private TerminalAgentRunContext createTerminalAgentRunContext(
        @Nullable SithTermFxWidget widget,
        ObservableTtyConnector connector,
        @Nullable String workingDirectory) {

        String promptDirectory = resolveWorkingDirectoryFromPrompt(widget, connector);
        String cachedDirectory = connector.getCurrentWorkingDirectory();
        if (connector instanceof LocalShellTtyConnector local
            && local.reportsNativeWorkingDirectory() && cachedDirectory != null) {
            // Git Bash's prompt renders a POSIX path, while the shell report names the same
            // directory in the Windows filesystem namespace used by the snippet editor.
            promptDirectory = cachedDirectory;
        }
        if (connector instanceof LocalShellTtyConnector localConnector
            && localConnector.hasUnresolvedWorkingDirectoryChange()
            && workingDirectory == null
            && promptDirectory == null) {
            // After a submitted cd/pushd/popd there is no safe JAT-side fallback until either the
            // OS or a new absolute prompt confirms the current directory.
            cachedDirectory = null;
        }
        String directory = firstAbsoluteWorkingDirectory(
            workingDirectory,
            promptDirectory,
            cachedDirectory);
        return new TerminalAgentRunContext(widget, connector, directory);
    }

    private @Nullable String resolveWorkingDirectoryFromPrompt(@Nullable SithTermFxWidget widget, ObservableTtyConnector connector) {
        try {
            String screenLines = widget != null && widget.getTerminalTextBuffer() != null
                ? widget.getTerminalTextBuffer().getScreenLines()
                : "";
            return extractWorkingDirectoryFromVisibleScreen(
                screenLines,
                connector != null ? connector.getHomeRemoteDirectory() : null);
        } catch (Exception e) {
            logger.debug("Failed to resolve working directory from terminal prompt: {}", e.getMessage());
            return null;
        }
    }

    /**
     * True when the tab's session is (suspected to be) running as a different identity than it was
     * opened with — after {@code su}, an inner {@code ssh}, or in a local-shell tab whose command
     * itself is a remote client. Features resolving file paths against the original identity must
     * back off then. Must be called on the JavaFX thread (reads the screen buffer).
     */
    public boolean isForeignSessionActive(@Nullable TerminalAgentRunContext runContext) {
        if (runContext == null || runContext.connector() == null) {
            return false;
        }
        return isForeignSessionActive(runContext.widget(), runContext.connector());
    }

    private boolean isForeignSessionActive(@Nullable SithTermFxWidget widget, ObservableTtyConnector connector) {
        try {
            String screenLines = widget != null && widget.getTerminalTextBuffer() != null
                ? widget.getTerminalTextBuffer().getScreenLines()
                : "";
            SessionIdentityVerdict verdict = evaluatePromptSessionIdentity(
                screenLines, connector.getExpectedSessionUser(), connector.getExpectedSessionHost());
            if (verdict == SessionIdentityVerdict.FOREIGN) {
                return true;
            }
            if (verdict == SessionIdentityVerdict.NATIVE_CONFIRMED) {
                // Heals false suspicion from e.g. a failed su. A local-shell tab whose command is
                // a remote client stays suspected regardless of the confirmation.
                connector.confirmNativeSessionIdentity();
            }
            return connector.isForeignSessionSuspected();
        } catch (Exception e) {
            logger.debug("Failed to evaluate prompt session identity: {}", e.getMessage());
            return connector.isForeignSessionSuspected();
        }
    }

    private static String firstAbsoluteWorkingDirectory(String... candidates) {
        if (candidates == null) {
            return null;
        }
        for (String candidate : candidates) {
            if (isAbsoluteWorkingDirectorySyntax(candidate)) {
                return candidate;
            }
        }
        return null;
    }

    static boolean isAbsoluteWorkingDirectorySyntax(String candidate) {
        if (candidate == null || candidate.isBlank()) {
            return false;
        }
        String value = candidate.strip();
        return value.startsWith("/")
            || value.matches("^[A-Za-z]:[\\\\/].*")
            || value.startsWith("\\\\");
    }

    private @Nullable SithTermFxWidget findWidgetForConnector(TtyConnector connector) {
        if (connector == null || splitPane == null) {
            return null;
        }
        for (SithTermFxWidget widget : splitPane.getAllWidgets()) {
            if (widget != null && unwrapTerminalEffectConnector(widget.getTtyConnector()) == connector) {
                return widget;
            }
        }
        return null;
    }

    public @Nullable AgentDesignHost getTerminalAgentActivityPanel(@Nullable TerminalAgentRunContext runContext) {
        TerminalAgentRunContext resolvedContext = runContext != null ? runContext : captureTerminalAgentRunContext();
        SithTermFxWidget widget = resolvedContext != null ? resolvedContext.widget() : null;
        return widget != null ? terminalAgentActivityPanels.get(widget) : null;
    }

    public boolean isTerminalAgentRunActive(@Nullable TerminalAgentRunContext runContext) {
        TerminalAgentRunContext resolvedContext = runContext != null ? runContext : captureTerminalAgentRunContext();
        SithTermFxWidget widget = resolvedContext != null ? resolvedContext.widget() : null;
        return widget != null && hasTerminalAgentRuns(widget);
    }

    /** All terminal widgets of this view in split order (base terminal + any splits). */
    public java.util.List<SithTermFxWidget> getOrderedWidgets() {
        if (splitPane != null) {
            return splitPane.getAllWidgets();
        }
        return terminalWidget != null ? java.util.List.of(terminalWidget) : java.util.List.of();
    }

    /**
     * Whether {@code node} is the canvas of one of this view's terminal panes — the keyboard is in
     * a terminal itself, not in the agent panel or another field hosted in the tab.
     */
    public boolean isTerminalCanvas(@Nullable Node node) {
        if (node == null) {
            return false;
        }
        for (SithTermFxWidget widget : getOrderedWidgets()) {
            com.sithtermfx.ui.TerminalPanel panel = widget.getTerminalPanel();
            if (panel != null && panel.getCanvas() == node) {
                return true;
            }
        }
        return false;
    }

    /**
     * The output clocks of this view's panes in split order, for the tab's activity and silence
     * monitoring ({@link TerminalActivityWatcher}); a pane that never had a session has none yet.
     * JavaFX thread.
     */
    Map<SithTermFxWidget, PaneOutputClock> paneOutputClocks() {
        Map<SithTermFxWidget, PaneOutputClock> clocks = new java.util.LinkedHashMap<>();
        for (SithTermFxWidget widget : getOrderedWidgets()) {
            PaneOutputClock clock = widget != null ? paneOutputClocks.get(widget) : null;
            if (clock != null) {
                clocks.put(widget, clock);
            }
        }
        return clocks;
    }

    /**
     * All agent-capable connectors across this view's split widgets (terminal-effect wrappers
     * unwrapped). Used by the AI swarm to enumerate every open server in this tab.
     */
    public java.util.List<ObservableTtyConnector> getAllAgentConnectors() {
        java.util.List<ObservableTtyConnector> result = new java.util.ArrayList<>();
        for (SithTermFxWidget widget : getOrderedWidgets()) {
            if (widget == null) {
                continue;
            }
            TtyConnector base = unwrapTerminalEffectConnector(widget.getTtyConnector());
            if (base instanceof ObservableTtyConnector agentConnector) {
                result.add(agentConnector);
            }
        }
        if (result.isEmpty() && ttyConnector instanceof ObservableTtyConnector agentConnector) {
            result.add(agentConnector);
        }
        return result;
    }

    /** The agent activity panel hosted by the given widget, or null. */
    public @Nullable AgentDesignHost getAgentPanelForWidget(@Nullable SithTermFxWidget widget) {
        return widget != null ? terminalAgentActivityPanels.get(widget) : null;
    }

    /** Detaches (true) / re-attaches (false) all bottom agent panels so they can be docked elsewhere. */
    public void setBottomPanelsDetached(boolean detached) {
        if (splitPane != null) {
            splitPane.setBottomPanelsDetached(detached);
        }
    }

    /** Re-inserts a widget's agent panel into its split's bottom slot (used when leaving side-dock). */
    public void reattachAgentBottomPanel(@Nullable SithTermFxWidget widget) {
        if (splitPane != null && widget != null) {
            splitPane.reattachBottomPanel(widget, terminalAgentActivityPanels.get(widget));
        }
    }

    /** Aggregated run-state counts [awaitingInput, working, paused, done] across all widgets' panels. */
    public int[] aggregateTerminalAgentRunCounts() {
        int[] total = new int[4];
        for (AgentDesignHost panel : terminalAgentActivityPanels.values()) {
            if (panel == null) {
                continue;
            }
            int[] counts = panel.runCounts();
            for (int i = 0; i < total.length && i < counts.length; i++) {
                total[i] += counts[i];
            }
        }
        return total;
    }

    /**
     * Registers the callback told on the FX thread when something only the session snapshot keeps
     * changed, such as the working directory of a local-shell pane after a {@code cd}.
     */
    public void setOnSessionStateChanged(@Nullable Runnable onSessionStateChanged) {
        this.onSessionStateChanged = onSessionStateChanged;
    }

    private void fireSessionStateChanged() {
        Runnable callback = onSessionStateChanged;
        if (callback != null && !cleanedUp) {
            Platform.runLater(callback);
        }
    }

    /** One background thread for every tab's live working-directory reads ({@code lsof} on macOS). */
    private static final class WorkingDirectoryReader {
        static final java.util.concurrent.ScheduledExecutorService EXECUTOR =
            java.util.concurrent.Executors.newSingleThreadScheduledExecutor(runnable -> {
                Thread thread = new Thread(runnable, "kortty-pane-cwd");
                thread.setDaemon(true);
                return thread;
            });
    }

    private static void scheduleWorkingDirectoryRead(Runnable task, long delayMillis) {
        WorkingDirectoryReader.EXECUTOR.schedule(task, delayMillis, java.util.concurrent.TimeUnit.MILLISECONDS);
    }

    /** Reads a local shell's directory from the operating system; blocking, never on the FX thread. */
    private static java.util.function.Supplier<String> liveWorkingDirectoryRead(LocalShellTtyConnector local) {
        return () -> local.isForeignSessionSuspected() ? null : local.readLiveWorkingDirectory();
    }

    /** Registers a callback fired (on the FX thread) when the set of terminal widgets changes. */
    public void setOnWidgetSetChanged(@Nullable Runnable onWidgetSetChanged) {
        this.onWidgetSetChanged = onWidgetSetChanged;
    }

    private void fireWidgetSetChanged() {
        Runnable callback = onWidgetSetChanged;
        if (callback != null) {
            Platform.runLater(callback);
        }
    }

    /** Number of active (locked) agent runs hosted by the widget for the given run context. */
    public int terminalAgentRunCount(@Nullable SithTermFxWidget widget) {
        Map<String, TerminalAgentRunState> runs = widget != null ? terminalAgentRunStates.get(widget) : null;
        return runs != null ? runs.size() : 0;
    }

    private boolean hasTerminalAgentRuns(@Nullable SithTermFxWidget widget) {
        Map<String, TerminalAgentRunState> runs = widget != null ? terminalAgentRunStates.get(widget) : null;
        return runs != null && !runs.isEmpty();
    }

    /** Whether another concurrent terminal-agent run may start given the active count and cap. */
    static boolean canStartTerminalAgentRun(int active, int max) {
        return max > 0 && active < max;
    }

    static String buildTerminalAgentScopedSessionId(String sessionId, ObservableTtyConnector connector) {
        return sessionId + ":" + Integer.toHexString(System.identityHashCode(connector));
    }

    void setOnAgentTabClosed(Runnable listener) {
        onAgentTabClosed = listener;
    }

    /** The callback can run on the connector's reader thread. */
    void setOnAgentConnectorDisconnected(Consumer<ObservableTtyConnector> listener) {
        onAgentConnectorDisconnected = listener;
    }

    /** The theme picked from the context menu for this tab, or null while it follows its connection. */
    public @Nullable Theme getRuntimeThemeOverride() {
        return runtimeThemeOverride.theme();
    }

    public void applyTerminalAgentActivityTheme(@Nullable Theme theme) {
        if (terminalContainer == null) {
            return;
        }
        if (terminalAgentBusyStylesheetUrl != null) {
            terminalContainer.getStylesheets().remove(terminalAgentBusyStylesheetUrl);
            terminalAgentBusyStylesheetUrl = null;
        }
        String stylesheetUrl = ThemeCssSupport.getAgentActivityStylesheetUrl(theme);
        if (stylesheetUrl != null) {
            terminalContainer.getStylesheets().add(stylesheetUrl);
            terminalAgentBusyStylesheetUrl = stylesheetUrl;
        }
        for (AgentDesignHost panel : terminalAgentActivityPanels.values()) {
            if (panel != null) {
                panel.applyTheme(theme);
            }
        }
    }

    /** The pane the tab-level (no-arg) effect API acts on: the focused split, else the first, else the primary. */
    private @Nullable SithTermFxWidget getPrimaryPane() {
        if (splitPane != null) {
            SithTermFxWidget focused = splitPane.getFocusedWidget();
            if (focused != null) {
                return focused;
            }
            List<SithTermFxWidget> all = splitPane.getAllWidgets();
            if (!all.isEmpty()) {
                return all.get(0);
            }
        }
        return terminalWidget;
    }

    /** Registers a pane's settings provider so its per-pane appearance override can be resolved later. */
    private void registerPaneProvider(SithTermFxWidget widget) {
        if (widget != null && widget.getSettingsProvider() instanceof KorTTYSettingsProvider provider) {
            paneProviders.put(widget, provider);
        }
    }

    /** Called when a split pane is closed: stop its effect and release its per-pane state. */
    private void onPaneClosed(SithTermFxWidget widget) {
        TtyConnector closingConnector = widget != null ? unwrapTerminalEffectConnector(widget.getTtyConnector()) : null;
        SplitReconnect reconnect = splitReconnects.remove(widget);
        if (reconnect != null) reconnect.timer.stop();
        stopPaneJournal(widget);
        Platform.runLater(this::notifyPaneJournalStateChanged);
        cancelPastePacing(widget);
        pasteInputHold.release(widget);
        stopPaneEffect(widget);
        paneProviders.remove(widget);
        discardTerminalAgentRunsForWidget(widget);
        releasePaneState(widget);
        // The pane is still in the split pane while this runs: leave it out of the tab's tooltip.
        refreshPaneConnectionColors(widget);
        refreshIsolationMarkers(widget);
        if (closingConnector != null && closingConnector == tunnelOwnerConnector) {
            // The pane is still part of the split pane while this hook runs; look for a new
            // owner once it is gone.
            Platform.runLater(this::rehomeTunnelsIfOwnerGone);
        }
    }

    /**
     * Drops every per-pane map entry that would otherwise keep the closed widget — and through
     * it its canvas and scrollback buffer — strongly reachable for the life of the tab. The
     * consumers of these maps tolerate missing entries, so removal degrades to no-ops for any
     * late callbacks.
     */
    private void releasePaneState(SithTermFxWidget widget) {
        if (widget == null) {
            return;
        }
        gutterMap.remove(widget);
        paneOrigins.forget(widget);
        paneWorkingDirectories.forget(widget);
        paneOutputClocks.remove(widget);
        // A closed pane leaves multi-exec and is never mirrored into again.
        MultiExecCoordinator.shared().forget(widget);
        lastTimestampLineByWidget.remove(widget);
        timestampHistoryByWidget.remove(widget);
        awaitingCommandCompletionByWidget.remove(widget);
        PauseTransition completionTimer = commandCompletionTimerByWidget.remove(widget);
        if (completionTimer != null) {
            // A running transition is pinned by the FX master timer and its onFinished holds the widget.
            completionTimer.stop();
        }
        commandStartLineByWidget.remove(widget);
        commandEnterNanosByWidget.remove(widget);
        scrollbackTrimTrackerByWidget.remove(widget);
        agentShortcutBuffers.remove(widget);
        TerminalModelListener recordingListener = terminalRecordingModelListeners.remove(widget);
        if (recordingListener != null && widget.getTerminalTextBuffer() != null) {
            widget.getTerminalTextBuffer().removeModelListener(recordingListener);
        }
        releaseCodingAgentMonitor(widget);
        releaseTerminalHighlighter(widget);
        releasePaneFocusObserver(widget);
        releaseShellTitleListener(widget);
        if (widget instanceof KorttyTermWidget korttyWidget) {
            korttyWidget.setBellListener(null);
        }
        shellIntegration.detach(widget);
        releaseBracketedPasteTracker(widget);
        if (terminalRecordingTargetWidgets.contains(widget)) {
            terminalRecordingTargetWidgets = terminalRecordingTargetWidgets.stream()
                .filter(target -> target != widget)
                .toList();
        }
        // Connector-keyed state: splits normally own their connector, but only release it when
        // no surviving pane still runs on the same one.
        TtyConnector baseConnector = unwrapTerminalEffectConnector(widget.getTtyConnector());
        if (baseConnector == null || connectorInUseByOtherPane(widget, baseConnector)) {
            return;
        }
        reportTerminalDisconnected(baseConnector);
        if (baseConnector instanceof ObservableTtyConnector observableConnector) {
            releaseAgentShortcutInputInterceptor(observableConnector);
            ObservableTtyConnector.InputActivityListener inputListener =
                terminalRecordingInputListeners.remove(observableConnector);
            if (inputListener != null) {
                observableConnector.removeInputActivityListener(inputListener);
            }
        }
    }

    private boolean connectorInUseByOtherPane(SithTermFxWidget closingWidget, TtyConnector baseConnector) {
        if (splitPane == null) {
            return false;
        }
        for (SithTermFxWidget widget : splitPane.getAllWidgets()) {
            if (widget != null && widget != closingWidget
                && unwrapTerminalEffectConnector(widget.getTtyConnector()) == baseConnector) {
                return true;
            }
        }
        return false;
    }

    /** New split panes inherit the source pane's effect (id + speed), per the feature design. */
    private void inheritEffectOnSplit(SithTermFxWidget newWidget, SplitRequest request) {
        if (newWidget == null || request == null) {
            return;
        }
        SithTermFxWidget source = request.getParentWidget();
        if (source == null) {
            return;
        }
        String effectId = getTerminalEffectPluginId(source);
        if (effectId == null) {
            return;
        }
        setTerminalEffectAnimationSpeed(newWidget, getTerminalEffectAnimationSpeed(source));
        setTerminalEffectPluginId(newWidget, effectId);
    }

    /**
     * New split panes inherit the source pane's runtime highlight choice. Without one, the pane follows
     * its own connection, which is only known now: a split to another server was attached before its
     * connector existed and so first resolved against the tab's connection. Only then is the set the
     * pane starts with reported, and only when it comes from the connection or the default — a choice
     * taken over from the parent pane was reported when it was made.
     */
    private void inheritHighlightOnSplit(SithTermFxWidget newWidget, SplitRequest request) {
        if (newWidget == null) {
            return;
        }
        String choice = request != null && request.getParentWidget() != null
            ? paneHighlightOverride.get(request.getParentWidget())
            : null;
        if (choice != null) {
            setPaneHighlightOverride(newWidget, choice);
        } else {
            refreshInheritedHighlightSet(newWidget);
        }
        reportPendingHighlightActivation(newWidget);
    }

    // ---- Tab-level (no-arg) API: forwards to the primary/focused pane so MainWindow and the
    // connection-default tab-open path keep working unchanged. ----

    public @Nullable String getTerminalEffectPluginId() {
        return getTerminalEffectPluginId(getPrimaryPane());
    }

    public double getTerminalEffectAnimationSpeed() {
        return getTerminalEffectAnimationSpeed(getPrimaryPane());
    }

    public void setTerminalEffectAnimationSpeed(double speed) {
        setTerminalEffectAnimationSpeed(getPrimaryPane(), speed);
    }

    public void setTerminalEffectPluginId(@Nullable String pluginId) {
        setTerminalEffectPluginId(getPrimaryPane(), pluginId);
    }

    // ---- Per-pane API. ----

    public @Nullable String getTerminalEffectPluginId(@Nullable SithTermFxWidget pane) {
        PaneEffect effect = pane != null ? paneEffects.get(pane) : null;
        return effect != null ? effect.pluginId : null;
    }

    public double getTerminalEffectAnimationSpeed(@Nullable SithTermFxWidget pane) {
        PaneEffect effect = pane != null ? paneEffects.get(pane) : null;
        return effect != null ? effect.animationSpeed : defaultEffectAnimationSpeed;
    }

    public void setTerminalEffectAnimationSpeed(@Nullable SithTermFxWidget pane, double speed) {
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(() -> setTerminalEffectAnimationSpeed(pane, speed));
            return;
        }
        double normalized = TerminalEffectAnimationSpeed.normalize(speed);
        defaultEffectAnimationSpeed = normalized; // seed panes that gain an effect later (incl. inherit-on-split)
        PaneEffect effect = pane != null ? paneEffects.get(pane) : null;
        if (effect != null) {
            effect.animationSpeed = normalized;
        }
    }

    public void setTerminalEffectPluginId(@Nullable SithTermFxWidget pane, @Nullable String pluginId) {
        if (pane == null) {
            return;
        }
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(() -> setTerminalEffectPluginId(pane, pluginId));
            return;
        }
        if (!TerminalEffectUiSupport.isTerminalEffectsEnabled()) {
            stopPaneEffect(pane);
            return;
        }
        String normalizedPluginId = normalizeTerminalEffectPluginId(pluginId);
        if (Objects.equals(getTerminalEffectPluginId(pane), normalizedPluginId)) {
            return;
        }

        stopPaneEffect(pane);
        if (normalizedPluginId == null) {
            return;
        }

        KorTTYApplication app = KorTTYApplication.getInstance();
        if (app == null || app.getTerminalEffectPluginManager() == null) {
            logger.warn("Terminal effect plugin manager is not available");
            return;
        }
        TerminalEffectPlugin plugin = app.getTerminalEffectPluginManager()
                .findPlugin(normalizedPluginId)
                .orElse(null);
        if (plugin == null) {
            logger.warn("Terminal effect plugin '{}' is not available", normalizedPluginId);
            return;
        }

        ConnectionSettings baselineSettings = new ConnectionSettings(settings);
        // Build the holder first so the context callbacks can capture it; the session is set once created.
        PaneEffect effect = new PaneEffect(
                normalizedPluginId,
                getTerminalEffectAnimationSpeed(pane),
                baselineSettings);
        paneEffects.put(pane, effect);

        StackPane overlayHost = resolveOverlayHost(pane);
        TerminalEffectContext context = new TerminalEffectContext(
                normalizedPluginId,
                this,
                overlayHost,
                () -> List.of(pane),
                () -> effect.animationSpeed,
                appearance -> applyPaneEffectAppearance(pane, normalizedPluginId, appearance),
                () -> restorePaneAppearance(pane, normalizedPluginId));

        try {
            TerminalEffectSession session = plugin.createSession(context);
            if (session == null) {
                throw new IllegalStateException("Plugin returned no terminal effect session");
            }
            effect.session = session;
            // Plugin id only — resolved successfully, so this counts real on-screen usage.
            de.kortty.telemetry.Telemetry.track(de.kortty.telemetry.TelemetryEvents.TERMINAL_EFFECT_APPLIED,
                Map.of("effect", normalizedPluginId));
            session.start();
            logger.info("Activated terminal effect plugin '{}' on a pane", normalizedPluginId);
        } catch (Exception e) {
            logger.warn("Could not activate terminal effect plugin '{}': {}", normalizedPluginId, e.getMessage(), e);
            paneEffects.remove(pane);
            clearPaneOverride(pane);
        }
    }

    /** Stops and removes the effect on a single pane, restoring that pane's baseline appearance. */
    private void stopPaneEffect(@Nullable SithTermFxWidget pane) {
        if (pane == null) {
            return;
        }
        PaneEffect effect = paneEffects.remove(pane);
        if (effect == null) {
            return;
        }
        try {
            if (effect.session != null) {
                effect.session.stop();
            }
        } catch (Exception e) {
            logger.warn("Terminal effect plugin '{}' failed to stop: {}", effect.pluginId, e.getMessage(), e);
        } finally {
            clearPaneOverride(pane);
            logger.info("Deactivated terminal effect plugin '{}'", effect.pluginId);
        }
    }

    /** Stops every pane's effect (used on tab dispose). */
    private void stopAllEffects() {
        for (SithTermFxWidget pane : List.copyOf(paneEffects.keySet())) {
            stopPaneEffect(pane);
        }
    }

    /**
     * Where a pane's effect overlay is mounted: that pane's own StackPane wrapper, so the overlay is
     * confined to the pane. Prefers the split pane's map; if that misses, walks up from the pane's node
     * to its wrapper (the StackPane whose userData is the widget). Only a widget-less view uses the tab
     * container as a last resort — never a real split pane, which would bleed across siblings.
     */
    private StackPane resolveOverlayHost(SithTermFxWidget pane) {
        StackPane host = splitPane != null ? splitPane.getWidgetOverlayHost(pane) : null;
        if (host == null && pane != null && pane.getPane() != null) {
            javafx.scene.Node node = pane.getPane().getParent();
            while (node != null) {
                if (node instanceof StackPane sp && sp.getUserData() == pane) {
                    host = sp;
                    break;
                }
                node = node.getParent();
            }
        }
        if (host == null) {
            logger.warn("No per-pane overlay host found for a terminal pane; "
                    + "the effect overlay will fall back to the whole tab container");
        }
        return host != null ? host : terminalContainer;
    }

    /** Applies an effect's appearance to a SINGLE pane via its provider override — never touches siblings. */
    private void applyPaneEffectAppearance(SithTermFxWidget pane, String pluginId, TerminalEffectAppearance appearance) {
        PaneEffect effect = paneEffects.get(pane);
        if (effect == null || !effect.pluginId.equals(pluginId) || appearance == null) {
            return;
        }
        PaneAppearanceOverride override = PaneAppearanceOverride.from(appearance, effect.baselineSettings);
        effect.override = override;
        KorTTYSettingsProvider provider = paneProviders.get(pane);
        if (provider != null) {
            provider.setOverride(override);
        }
        refreshPaneAppearance(pane);
    }

    /** Restore callback a plugin may invoke; clears the pane's override if this plugin still owns the pane. */
    private void restorePaneAppearance(SithTermFxWidget pane, String pluginId) {
        PaneEffect effect = paneEffects.get(pane);
        if (effect != null && !effect.pluginId.equals(pluginId)) {
            return; // a different effect owns this pane now
        }
        clearPaneOverride(pane);
    }

    /** Drops a pane's appearance override and re-renders that pane at the baseline settings. */
    private void clearPaneOverride(SithTermFxWidget pane) {
        KorTTYSettingsProvider provider = paneProviders.get(pane);
        if (provider != null) {
            provider.setOverride(null);
        }
        refreshPaneAppearance(pane);
    }

    /** Re-applies colors, cursor shape and font to a single pane from its current (override-or-baseline) source. */
    private void refreshPaneAppearance(SithTermFxWidget pane) {
        if (pane == null) {
            return;
        }
        applyStyleStateColors(pane);
        applyCursorShape(pane);
        setCursorVisible(pane, true);
        reinitPaneFont(pane);
    }

    /**
     * Builds the per-pane "Terminal Effect" submenu for the given pane's right-click menu. Selecting an
     * effect here is runtime-only (never persisted to the connection), by design.
     */
    private javafx.scene.control.Menu buildPaneEffectMenu(SithTermFxWidget widget) {
        javafx.scene.control.Menu menu = new javafx.scene.control.Menu(I18n.get("plugin.terminalEffect"));
        if (!TerminalEffectUiSupport.isTerminalEffectsEnabled()) {
            menu.setDisable(true);
            return menu;
        }
        javafx.scene.control.ToggleGroup group = new javafx.scene.control.ToggleGroup();
        String activePluginId = getTerminalEffectPluginId(widget);

        javafx.scene.control.RadioMenuItem noneItem =
                new javafx.scene.control.RadioMenuItem(I18n.get("plugin.none"));
        noneItem.setToggleGroup(group);
        noneItem.setSelected(activePluginId == null);
        noneItem.setOnAction(e -> setTerminalEffectPluginId(widget, null));
        menu.getItems().add(noneItem);

        KorTTYApplication app = KorTTYApplication.getInstance();
        var manager = app != null ? app.getTerminalEffectPluginManager() : null;
        if (manager == null || manager.getPlugins().isEmpty()) {
            return menu;
        }
        menu.getItems().add(new javafx.scene.control.SeparatorMenuItem());
        for (var plugin : manager.getPlugins()) {
            javafx.scene.control.RadioMenuItem pluginItem =
                    new javafx.scene.control.RadioMenuItem(plugin.displayName());
            pluginItem.setToggleGroup(group);
            pluginItem.setSelected(plugin.id().equals(activePluginId));
            String id = plugin.id();
            pluginItem.setOnAction(e -> setTerminalEffectPluginId(widget, id));
            menu.getItems().add(pluginItem);
        }
        menu.getItems().add(new javafx.scene.control.SeparatorMenuItem());
        menu.getItems().add(buildPaneEffectSpeedItem(widget, activePluginId != null));
        return menu;
    }

    private javafx.scene.control.CustomMenuItem buildPaneEffectSpeedItem(SithTermFxWidget widget, boolean enabled) {
        TerminalEffectUiSupport.AnimationSpeedControls speedControls =
                TerminalEffectUiSupport.createAnimationSpeedControls(getTerminalEffectAnimationSpeed(widget));
        speedControls.valueProperty().addListener((obs, oldValue, newValue) ->
                setTerminalEffectAnimationSpeed(widget, newValue.doubleValue()));
        javafx.scene.layout.VBox content = speedControls.root();
        content.setPadding(new javafx.geometry.Insets(4, 8, 6, 8));
        javafx.scene.control.CustomMenuItem item = new javafx.scene.control.CustomMenuItem(content);
        item.setHideOnClick(false);
        item.setDisable(!enabled);
        return item;
    }

    private static @Nullable String normalizeTerminalEffectPluginId(@Nullable String pluginId) {
        if (pluginId == null || pluginId.isBlank()) {
            return null;
        }
        return pluginId.trim();
    }

    private Region createTerminalAgentActivityPanel(SithTermFxWidget widget) {
        AgentDesignHost panel = new AgentDesignHost(new PaneAgentSurface(widget));
        terminalAgentActivityPanels.put(widget, panel);
        fireWidgetSetChanged();
        return panel;
    }

    /** A pane's terminal as the KI-Agent designs that draw into it (design 03) see it. */
    private final class PaneAgentSurface implements AgentTerminalSurface {
        private final SithTermFxWidget widget;

        private PaneAgentSurface(SithTermFxWidget widget) {
            this.widget = widget;
        }

        @Override
        public @Nullable AgentTerminalBlockWriter blockWriter() {
            Terminal terminal = widget.getTerminal();
            com.sithtermfx.core.model.TerminalTextBuffer buffer = widget.getTerminalTextBuffer();
            if (terminal == null || buffer == null || cleanedUp) {
                return null;
            }
            return new AgentTerminalBlockWriter(terminal, buffer, terminal.getStyleState());
        }

        @Override
        public boolean darkBackground() {
            try {
                Color background = Color.web(effectiveBackground(widget));
                return 0.299 * background.getRed() + 0.587 * background.getGreen() + 0.114 * background.getBlue() < 0.55;
            } catch (RuntimeException e) {
                return true;
            }
        }

        @Override
        public void localTextWritten() {
            markHighlightBaseline(widget);
        }

        @Override
        public void journalLocalOutput(String text) {
            forwardLocalOutputToJournal(widget, text);
        }

        @Override
        public @Nullable javafx.scene.layout.Pane overlayLayer() {
            return splitPane != null
                ? splitPane.paneOverlay(widget, com.sithtermfx.ui.split.TerminalSplitPane.PaneOverlayLayer.AGENT)
                : null;
        }

        @Override
        public @Nullable javafx.scene.layout.Pane controlLayer() {
            return splitPane != null
                ? splitPane.paneOverlay(widget, com.sithtermfx.ui.split.TerminalSplitPane.PaneOverlayLayer.AGENT_CONTROLS)
                : null;
        }

        @Override
        public @Nullable Node canvas() {
            return widget instanceof KorttyTermWidget korttyWidget && korttyWidget.getTerminalPanel() != null
                ? korttyWidget.getTerminalPanel().getCanvas()
                : null;
        }

        @Override
        public @Nullable TerminalCellGeometry cellGeometry() {
            return widget instanceof KorttyTermWidget korttyWidget
                && korttyWidget.getTerminalPanel() instanceof KorttyTermWidget.KorttyTerminalPanel panel
                ? panel.cellGeometry()
                : null;
        }

        @Override
        public com.sithtermfx.core.compatibility.@Nullable Point cursorCell() {
            Terminal terminal = widget.getTerminal();
            return terminal != null
                ? new com.sithtermfx.core.compatibility.Point(terminal.getCursorX() - 1, terminal.getCursorY() - 1)
                : null;
        }

        @Override
        public void insertAtPrompt(String text) {
            if (widget instanceof KorttyTermWidget korttyWidget && text != null && !text.isBlank()) {
                pasteIntoPane(korttyWidget, text, PasteSource.AI);
            }
        }

        @Override
        public boolean canStartRuns() {
            return !cleanedUp && terminalAgentShortcutHandler != null && isTerminalAgentShortcutEnabled()
                && createTerminalAgentRunContext(widget) != null;
        }

        @Override
        public boolean startRun(String prompt, @Nullable String profileName) {
            String trimmed = prompt != null ? prompt.strip() : "";
            TerminalAgentShortcutHandler handler = terminalAgentShortcutHandler;
            if (trimmed.isEmpty() || handler == null || !canStartRuns()) {
                return false;
            }
            String commandName = getTerminalAgentCommandName();
            String options = profileName != null && !profileName.isBlank() ? "(profile=" + profileName.strip() + ")" : "";
            String rawCommand = commandName + options + " " + trimmed;
            recordAgentInputHistory(rawCommand, commandName, isTerminalAgentCommandNameCaseInsensitive());
            handler.handle(rawCommand, createTerminalAgentRunContext(widget));
            return true;
        }
    }

    /** Cancels and discards all agent runs (and the activity wrapper) hosted by the given widget. */
    private void discardTerminalAgentRunsForWidget(@Nullable SithTermFxWidget widget) {
        if (widget == null) {
            return;
        }
        Map<String, TerminalAgentRunState> runs = terminalAgentRunStates.remove(widget);
        if (runs != null) {
            for (TerminalAgentRunState state : runs.values()) {
                stopTerminalAgentShellKeepAlive(state);
                Runnable handler = state != null ? state.cancelHandler : null;
                if (handler != null) {
                    Platform.runLater(handler);
                }
            }
        }
        AgentDesignHost panel = terminalAgentActivityPanels.remove(widget);
        if (panel != null) {
            panel.cancelAllRuns();
        }
        fireWidgetSetChanged();
    }

    /** Cancels every active agent run across all widgets (used during full cleanup). */
    private void cancelAllTerminalAgentRuns() {
        for (Map<String, TerminalAgentRunState> runs : terminalAgentRunStates.values()) {
            if (runs == null) {
                continue;
            }
            for (TerminalAgentRunState state : runs.values()) {
                Runnable handler = state != null ? state.cancelHandler : null;
                if (handler != null) {
                    try {
                        handler.run();
                    } catch (Exception e) {
                        logger.debug("Failed to cancel terminal agent run during cleanup: {}", e.getMessage());
                    }
                }
            }
        }
    }

    private void startTerminalAgentShellKeepAlive(TerminalAgentRunState state) {
        if (state == null) {
            return;
        }
        if (state.shellKeepAliveTimeline == null) {
            state.shellKeepAliveTimeline = new Timeline(new KeyFrame(
                AGENT_SHELL_KEEPALIVE_INTERVAL,
                event -> sendTerminalAgentShellKeepAlive(state)));
            state.shellKeepAliveTimeline.setCycleCount(Timeline.INDEFINITE);
        }
        state.shellKeepAliveTimeline.playFromStart();
    }

    private void stopTerminalAgentShellKeepAlive(@Nullable TerminalAgentRunState state) {
        if (state != null && state.shellKeepAliveTimeline != null) {
            state.shellKeepAliveTimeline.stop();
            state.shellKeepAliveTimeline = null;
        }
    }

    private void stopAllTerminalAgentShellKeepAlives() {
        for (Map<String, TerminalAgentRunState> runs : terminalAgentRunStates.values()) {
            if (runs == null) {
                continue;
            }
            for (TerminalAgentRunState state : runs.values()) {
                stopTerminalAgentShellKeepAlive(state);
            }
        }
        terminalAgentRunStates.clear();
    }

    private void sendTerminalAgentShellKeepAlive(TerminalAgentRunState state) {
        ObservableTtyConnector agentConnector = state != null && state.runContext != null ? state.runContext.connector() : null;
        if (agentConnector == null) {
            stopTerminalAgentShellKeepAlive(state);
            return;
        }
        // Shell keep-alive only applies to SSH channels; local shells need none.
        if (!(agentConnector instanceof SshTtyConnector sshConnector)) {
            stopTerminalAgentShellKeepAlive(state);
            return;
        }
        if (!sshConnector.isConnected()) {
            return;
        }
        Thread keepAliveThread = new Thread(() -> {
            try {
                sshConnector.sendShellKeepAliveBlankLine();
                logger.debug("Sent terminal-agent shell keepalive blank line");
            } catch (IOException e) {
                logger.debug("Failed to send terminal-agent shell keepalive: {}", e.getMessage());
            }
        }, "terminal-agent-shell-keepalive");
        keepAliveThread.setDaemon(true);
        keepAliveThread.start();
    }

    private javafx.scene.control.Menu createAiProfileMenu(
        String title,
        AiAction action,
        List<AiProfile> profiles,
        String selectedText,
        SithTermFxWidget widget) {
        javafx.scene.control.Menu actionMenu = new javafx.scene.control.Menu(title);
        for (AiProfile profile : profiles) {
            javafx.scene.control.MenuItem profileItem = new javafx.scene.control.MenuItem();
            javafx.scene.control.Label profileLabel = new javafx.scene.control.Label(buildAiProfileMenuLabel(profile));
            AiTokenWarningLevel warningLevel = AiTokenUsageManager.refreshUsage(profile).warningLevel();
            if (warningLevel == AiTokenWarningLevel.YELLOW) {
                profileLabel.setTextFill(Color.web("#b7791f"));
            } else if (warningLevel == AiTokenWarningLevel.RED) {
                profileLabel.setTextFill(Color.web("#c53030"));
            }
            profileItem.setGraphic(profileLabel);
            profileItem.setOnAction(e -> {
                if (aiSelectionHandler != null) {
                    // Resolved at click time like the agent entries: the run context carries the
                    // pane's connector and tracked directory for the optional file attachment.
                    aiSelectionHandler.handle(action, profile, selectedText, createTerminalAgentRunContext(widget));
                }
            });
            actionMenu.getItems().add(profileItem);
        }
        return actionMenu;
    }

    /**
     * "Summarize Recent Output", one entry per profile: reads the pane's recent output on the FX
     * thread when picked (bounded, see {@link TerminalRecentOutputSource}) and hands it on; the
     * AI call runs off the FX thread. Greyed out while the policy leaves no handler.
     */
    private javafx.scene.control.Menu createAiRecentOutputMenu(List<AiProfile> profiles, SithTermFxWidget widget) {
        javafx.scene.control.Menu menu = new javafx.scene.control.Menu(
            I18n.get("terminal.contextMenu.ai.summarizeRecent"));
        AiRecentOutputHandler handler = aiRecentOutputHandler;
        if (handler == null) {
            menu.setDisable(true);
            return menu;
        }
        for (AiProfile profile : profiles) {
            javafx.scene.control.MenuItem profileItem = new javafx.scene.control.MenuItem(buildAiProfileMenuLabel(profile));
            profileItem.setOnAction(e -> {
                TerminalRecentOutputSource.RecentOutput output = readRecentOutput(widget);
                if (output == null) {
                    showStatusInWindow(I18n.get("ai.recentOutput.none"));
                    return;
                }
                handler.handle(profile, output, createTerminalAgentRunContext(widget));
            });
            menu.getItems().add(profileItem);
        }
        return menu;
    }

    /** The recent output of {@code widget}: its last command's output, else its last lines. FX thread. */
    private TerminalRecentOutputSource.@Nullable RecentOutput readRecentOutput(SithTermFxWidget widget) {
        return TerminalRecentOutputSource.read(new TerminalRecentOutputSource.Reader() {
            @Override
            public @Nullable String lastCommandOutput() {
                return shellIntegration.lastOutputText(widget);
            }

            @Override
            public @Nullable List<String> tail(int maxLines) {
                return PaneTailReader.readTail(widget.getTerminalTextBuffer(), maxLines);
            }
        });
    }

    private void showStatusInWindow(String message) {
        javafx.stage.Window window = getScene() != null ? getScene().getWindow() : null;
        MainWindow mainWindow = MainWindow.findByStage(window);
        if (mainWindow != null) {
            mainWindow.showStatusMessage(message);
        }
    }

    private List<AiProfile> getConfiguredAiProfiles() {
        try {
            GlobalSettings globalSettings = KorTTYApplication.getInstance().getGlobalSettingsManager().getSettings();
            if (globalSettings == null) {
                return Collections.emptyList();
            }
            List<AiProfile> profiles = new ArrayList<>();
            for (AiProfile profile : globalSettings.getAiProfiles()) {
                if (profile != null) {
                    profiles.add(new AiProfile(profile));
                }
            }
            return profiles;
        } catch (Exception e) {
            logger.warn("Could not load AI profiles for context menu", e);
            return Collections.emptyList();
        }
    }

    static boolean shouldShowAiContextMenu(List<AiProfile> profiles, boolean hasSelectedText, boolean hasAgentActions) {
        return shouldShowAiContextMenu(profiles, hasSelectedText, hasAgentActions, false);
    }

    /**
     * Whether the terminal context menu shows its AI submenu: with AI features on and a profile,
     * when there is a selection, an agent action, or the recent output to summarize.
     */
    static boolean shouldShowAiContextMenu(List<AiProfile> profiles, boolean hasSelectedText, boolean hasAgentActions,
                                           boolean offersRecentOutput) {
        try {
            var gs = KorTTYApplication.getInstance().getGlobalSettingsManager().getSettings();
            if (gs != null && !gs.isAiFeaturesEnabled()) {
                return false;
            }
        } catch (Exception ignored) {
            // Fall through: if settings unavailable, keep previous visibility rules
        }
        if (profiles == null || profiles.isEmpty()) {
            return false;
        }
        return hasSelectedText || hasAgentActions || offersRecentOutput;
    }

    static boolean shouldShowLoadAsTextFileContextItem(@Nullable String selectedText, boolean hasHandler) {
        return hasHandler && selectedText != null && !selectedText.isBlank();
    }

    private String getAiProfileDisplayName(@Nullable AiProfile profile) {
        if (profile == null || profile.getName() == null || profile.getName().isBlank()) {
            return I18n.get("settings.ai.profile.unnamed");
        }
        return profile.getName().trim();
    }

    private String buildAiProfileMenuLabel(@Nullable AiProfile profile) {
        if (profile == null) {
            return "";
        }
        var snapshot = AiTokenUsageManager.refreshUsage(profile);
        if (snapshot.unlimited()) {
            return getAiProfileDisplayName(profile);
        }
        return getAiProfileDisplayName(profile)
            + " ("
            + AiTokenUsageManager.formatCompact(snapshot.remainingTokens())
            + " "
            + I18n.get("settings.ai.token.remaining.short")
            + ")";
    }

    private @Nullable String getSelectedText(@NotNull SithTermFxWidget widget) {
        try {
            String selectedText = readSelectedTextDirectly(widget.getTerminalPanel());
            if (selectedText == null || selectedText.isBlank()) {
                selectedText = widget.getTerminalPanel().selectedTextProperty().get();
            }
            if (selectedText == null) {
                return null;
            }
            String trimmed = selectedText.trim();
            return trimmed.isEmpty() ? null : selectedText;
        } catch (Exception e) {
            logger.debug("Could not read selected terminal text: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Reads the live selection, which {@code selectedTextProperty()} only reflects once the selection
     * gesture has ended. {@code getSelectedText()} is private to SithTermFX's {@code TerminalPanel};
     * korTTY's panel is a subclass, so the lookup names the declaring class.
     */
    private @Nullable String readSelectedTextDirectly(@NotNull com.sithtermfx.ui.TerminalPanel terminalPanel) {
        try {
            var method = com.sithtermfx.ui.TerminalPanel.class.getDeclaredMethod("getSelectedText");
            method.setAccessible(true);
            Object value = method.invoke(terminalPanel);
            return value instanceof String str ? str : null;
        } catch (Exception e) {
            logger.debug("Could not read selected text directly from TerminalPanel: {}", e.getMessage());
            return null;
        }
    }

    private boolean isTerminalDragDropEnabled() {
        try {
            var gsm = KorTTYApplication.getInstance().getGlobalSettingsManager();
            var gs = gsm != null ? gsm.getSettings() : null;
            return gs != null && gs.isTerminalDragDropEnabled();
        } catch (Exception e) {
            return true;
        }
    }

    /** MIME type used by TerminalSplitPane for internal pane-move DnD. */
    private static final String SPLIT_DRAG_MIME = "application/x-sithtermfx-terminal-widget";

    /** Check whether a dragboard carries an internal split-pane move payload. */
    private static boolean isSplitPaneDrag(javafx.scene.input.Dragboard db) {
        javafx.scene.input.DataFormat fmt = javafx.scene.input.DataFormat.lookupMimeType(SPLIT_DRAG_MIME);
        return fmt != null && db.hasContent(fmt);
    }

    /**
     * Drops onto the terminal: files are copied to the server over SFTP, text is pasted into the pane
     * under the pointer through {@link #pasteGuard}. {@link TerminalTextDropDecision} decides which,
     * and leaves split-pane moves and every other drag alone.
     */
    private void setupDragDrop() {
        // Handlers on this BorderPane (used when drag is over empty area; rarely with terminal in center)
        setOnDragOver(event -> handleTerminalDragOver(event));
        setOnDragDropped(event -> handleTerminalDragDropped(event));
        // Capture-phase filters on split pane so we get drops before cell filters; terminal content is in center so drag target is usually a cell node
        if (splitPane != null) {
            splitPane.addEventFilter(DragEvent.DRAG_OVER, event -> {
                if (handleTerminalDragOver(event)) {
                    event.consume();
                }
            });
            splitPane.addEventFilter(DragEvent.DRAG_DROPPED, event -> {
                logger.debug("splitPane DRAG_DROPPED filter: hasFiles={}, hasString={}",
                    event.getDragboard().hasFiles(), event.getDragboard().hasString());
                if (handleTerminalDragDropped(event)) {
                    logger.debug("splitPane DRAG_DROPPED filter: handling, consuming event");
                    event.consume();
                }
            });
        }
    }

    /** What a drag over this tab does: see {@link TerminalTextDropDecision}. */
    private TerminalTextDropDecision.Action terminalDropAction(DragEvent event) {
        Dragboard db = event.getDragboard();
        TerminalTextDropDecision.Drag drag = new TerminalTextDropDecision.Drag(isSplitPaneDrag(db), db.hasFiles(),
            db.hasString(), db.getTransferModes().contains(TransferMode.COPY), event.getGestureSource() != null);
        return TerminalTextDropDecision.decide(drag, isTerminalDragDropEnabled(), KorttyClipboard.isInternalMode());
    }

    /** Returns true if the event was handled (caller should consume). */
    private boolean handleTerminalDragOver(DragEvent event) {
        return switch (terminalDropAction(event)) {
            case COPY_FILES -> handleFileDragOver(event);
            case PASTE_TEXT -> handleTextDragOver(event);
            // Accepts nothing; over a pane nothing below it may take the text either.
            case REFUSE -> textDropPane(event) != null;
            case IGNORE -> false;
        };
    }

    /** Returns true if the event was handled (caller should consume). */
    private boolean handleTerminalDragDropped(DragEvent event) {
        return switch (terminalDropAction(event)) {
            case COPY_FILES -> handleFileDragDropped(event);
            case PASTE_TEXT -> handleTextDragDropped(event);
            case REFUSE -> refuseTextDrop(event);
            case IGNORE -> false;
        };
    }

    /**
     * A text drag over a pane is accepted as a copy, never a move, when the pane under the pointer can
     * take a paste now. Returns whether the pointer is over a pane at all.
     */
    private boolean handleTextDragOver(DragEvent event) {
        KorttyTermWidget pane = textDropPane(event);
        if (pane == null) {
            return false;
        }
        if (pane.pasteTarget().canReceive() && !pastePacer.isPacing(pane)) {
            event.acceptTransferModes(TransferMode.COPY);
        }
        return true;
    }

    /**
     * Pastes dropped text into the pane under the pointer. The paste runs once the drag has ended,
     * because its confirmation is a window and should not open inside the platform's drag loop; the
     * dragboard is read now, while it still holds the text.
     */
    private boolean handleTextDragDropped(DragEvent event) {
        KorttyTermWidget pane = textDropPane(event);
        if (pane == null) {
            return false;
        }
        String text = event.getDragboard().getString();
        boolean pasting = text != null && !text.isEmpty() && pane.pasteTarget().canReceive();
        event.setDropCompleted(pasting);
        if (pasting) {
            Platform.runLater(() -> pasteIntoPane(pane, text, PasteSource.DROP));
        }
        return true;
    }

    /** A text drop the clipboard policy keeps out: nothing is pasted, and nothing below takes it. */
    private boolean refuseTextDrop(DragEvent event) {
        event.setDropCompleted(false);
        logger.debug("Text drop refused: internal clipboard mode keeps out text from other applications");
        return textDropPane(event) != null;
    }

    /**
     * Makes {@code pane} the focused pane and pastes {@code text} into exactly that pane, through
     * paste protection like every other paste: a drop, or text the AI assistant wrote
     * ({@link PasteSource#AI}), which {@link PasteGuard} confirms more strictly and never sends into a
     * pane whose input broadcast or multi-exec mirrors. Nothing happens for a pane that is no longer
     * open in this tab. JavaFX thread.
     *
     * @param pane the pane to paste into
     * @param text the text to paste
     * @param source where the text came from
     */
    public void pasteIntoPane(KorttyTermWidget pane, String text, PasteSource source) {
        pasteIntoPane(pane, text, source, null);
    }

    /**
     * {@link #pasteIntoPane(KorttyTermWidget, String, PasteSource)}, telling {@code outcome} how the paste
     * ended: at once, or when its confirmation is answered ({@link PasteGuard.Outcome}). JavaFX thread.
     */
    public void pasteIntoPane(KorttyTermWidget pane, String text, PasteSource source,
                              java.util.function.@Nullable Consumer<PasteGuard.Outcome> outcome) {
        java.util.function.Consumer<PasteGuard.Outcome> report = outcome != null ? outcome : unused -> { };
        if (pane == null || text == null || text.isEmpty()) {
            report.accept(PasteGuard.Outcome.REFUSED);
            return;
        }
        if (!terminalPanes().contains(pane)) {
            logger.debug("Text not pasted: the pane closed first ({} chars, {})", text.length(), source);
            report.accept(PasteGuard.Outcome.REFUSED);
            return;
        }
        if (splitPane != null) {
            splitPane.focusWidget(pane);
        } else {
            Node focusTarget = getPrimaryKeyEventTarget(pane);
            if (focusTarget != null) {
                focusTarget.requestFocus();
            }
        }
        pasteGuard.paste(pane.pasteTarget(), text, source, report);
    }

    /**
     * The pane a text drop lands on: the one under the pointer, which need not be the focused pane.
     * Null over anything else, such as the panels beside or below a pane, and over a text field
     * inside a pane, such as the find bar.
     */
    private @Nullable KorttyTermWidget textDropPane(DragEvent event) {
        if (event.getTarget() instanceof Node target && isInsideTextInput(target)) {
            return null;
        }
        for (SithTermFxWidget widget : terminalPanes()) {
            if (widget instanceof KorttyTermWidget pane
                    && isUnderPointer(pane.getPane(), event.getSceneX(), event.getSceneY())) {
                return pane;
            }
        }
        return null;
    }

    private List<SithTermFxWidget> terminalPanes() {
        if (splitPane != null) {
            return splitPane.getAllWidgets();
        }
        return terminalWidget != null ? List.of(terminalWidget) : List.of();
    }

    private static boolean isInsideTextInput(Node node) {
        for (Node current = node; current != null; current = current.getParent()) {
            if (current instanceof javafx.scene.control.TextInputControl) {
                return true;
            }
        }
        return false;
    }

    /** Whether the scene point lies on {@code node}, which is shown: in a scene and visible up to the root. */
    private static boolean isUnderPointer(@Nullable Node node, double sceneX, double sceneY) {
        if (node == null || node.getScene() == null) {
            return false;
        }
        for (Node current = node; current != null; current = current.getParent()) {
            if (!current.isVisible()) {
                return false;
            }
        }
        javafx.geometry.Bounds bounds = node.localToScene(node.getLayoutBounds());
        return bounds != null && bounds.contains(sceneX, sceneY);
    }

    /** Returns true if the event was handled (caller should consume). */
    private boolean handleFileDragOver(DragEvent event) {
        if (fileDropConnector(fileDropPane(event)) != null) {
            // A policy that denies file transfer rejects the drag while it is still over the pane
            // (no copy cursor), and nothing below the pane takes the files either.
            if (TerminalTransferGuard.allowedByPolicy(TerminalTransferGuard.Transfer.DROP)) {
                event.acceptTransferModes(TransferMode.COPY);
            }
            return true;
        }
        return false;
    }

    /**
     * Copies dropped files to the server of the pane under the drop point, which becomes the
     * focused pane. The copy starts once the drag has ended (its dialogs are windows and should not
     * open inside the platform's drag loop), and only while that pane still runs as the identity it
     * was opened with: after su or a nested ssh the target directory belongs to another user or
     * host, so the drop is refused with a message. Returns true if the event was handled.
     */
    private boolean handleFileDragDropped(DragEvent event) {
        Dragboard db = event.getDragboard();
        SithTermFxWidget pane = fileDropPane(event);
        if (fileDropConnector(pane) == null) {
            event.setDropCompleted(false);
            return false;
        }
        if (!TerminalTransferGuard.allowedByPolicy(TerminalTransferGuard.Transfer.DROP)) {
            event.setDropCompleted(false);
            return true;
        }
        List<java.io.File> dropped = db.getFiles();
        if (dropped == null || dropped.isEmpty()) {
            event.setDropCompleted(false);
            return false;
        }
        event.setDropCompleted(true);
        List<Path> paths = dropped.stream().map(java.io.File::toPath).toList();
        Platform.runLater(() -> startDroppedFileCopy(pane, paths));
        return true;
    }

    /** FX thread: focuses the drop pane, checks the session identity there, then starts the upload. */
    private void startDroppedFileCopy(SithTermFxWidget pane, List<Path> paths) {
        if (!terminalPanes().contains(pane)) {
            logger.debug("Dropped files not copied: the pane closed first ({} items)", paths.size());
            return;
        }
        SshTtyConnector ssh = fileDropConnector(pane);
        if (ssh == null) {
            return;
        }
        if (splitPane != null) {
            splitPane.focusWidget(pane);
        }
        Optional<String> denied = TerminalTransferGuard.policyRefusal(
            TerminalTransferGuard.Transfer.DROP, de.kortty.policy.PolicyManager.effective());
        if (denied.isPresent()) {
            logger.info("Dropped files not copied: file transfer is disabled by policy");
            showDropRefusal(denied.get());
            return;
        }
        boolean foreignSession = isForeignSessionActive(createTerminalAgentRunContext(pane));
        Optional<String> refusal = TerminalTransferGuard.refusalKey(
            TerminalTransferGuard.Transfer.DROP, foreignSession);
        if (refusal.isPresent()) {
            logger.info("Dropped files not copied: a different session is active in the pane");
            showDropRefusal(I18n.get(refusal.get()));
            return;
        }
        copyDroppedFilesToServer(ssh, paths);
    }

    private void showDropRefusal(String message) {
        javafx.scene.control.Alert alert = new javafx.scene.control.Alert(
            javafx.scene.control.Alert.AlertType.WARNING, message, javafx.scene.control.ButtonType.OK);
        alert.setTitle(I18n.get("terminal.dragDrop.title"));
        alert.setHeaderText(null);
        if (getScene() != null && getScene().getWindow() != null) {
            alert.initOwner(getScene().getWindow());
        }
        alert.show();
    }

    /**
     * The pane a file drop lands on: the one under the pointer, else the focused pane (a drop next
     * to the panes, for example on the tab's border).
     */
    private @Nullable SithTermFxWidget fileDropPane(DragEvent event) {
        if (isInsideRemoteSidebarDock(event.getTarget())) {
            // The sidebar (and its divider) takes its own drops into the folder it shows; never the shell's.
            return null;
        }
        for (SithTermFxWidget widget : terminalPanes()) {
            if (widget != null && isUnderPointer(widget.getPane(), event.getSceneX(), event.getSceneY())) {
                return widget;
            }
        }
        return splitPane != null ? splitPane.getFocusedWidget() : terminalWidget;
    }

    private boolean isInsideRemoteSidebarDock(@Nullable Object target) {
        javafx.scene.layout.HBox dock = remoteSidebarDock;
        if (dock == null || !(target instanceof Node node)) {
            return false;
        }
        for (Node current = node; current != null; current = current.getParent()) {
            if (current == dock) {
                return true;
            }
        }
        return false;
    }

    /** The pane's connected SSH connector with an open session, or null (local, Mosh, Telnet, closed). */
    private @Nullable SshTtyConnector fileDropConnector(@Nullable SithTermFxWidget pane) {
        if (pane == null) {
            return null;
        }
        TtyConnector connector = unwrapTerminalEffectConnector(pane.getTtyConnector());
        return connector instanceof SshTtyConnector ssh && ssh.isConnected() && ssh.getSession() != null
            ? ssh : null;
    }

    /**
     * A supplier of {@code pane}'s SSH session for SFTP that borrows it ({@code SFTPSession.attach}),
     * or null when the pane runs no connected SSH session (local shell, Mosh, Telnet, closed). The
     * supplier holds this view and the pane weakly, remembers the pane's {@link PaneOrigin}
     * identity as it is now, and returns the pane's current session only while that identity
     * still matches. Call it on the FX thread; the supplier itself may be used from any thread.
     */
    public de.kortty.core.sftp.@Nullable BorrowedSessionSupplier borrowedSessionSupplier(@Nullable SithTermFxWidget pane) {
        if (pane == null || fileDropConnector(pane) == null) {
            return null;
        }
        PaneOrigin origin = paneOrigins.resolve(pane, tabOrigin());
        return new PaneSessionSupplier<>(this, pane, PaneSessionSupplier.Identity.of(origin.connection()),
            TerminalView::currentPaneSession);
    }

    /**
     * What "Open SFTP here" needs from {@code pane}, gathered on the FX thread: a supplier of its
     * SSH session, the connection it runs, its dedupe key and where the SFTP tab starts. Null for a
     * pane without a connected SSH session (local shell, Mosh, Telnet, closed).
     */
    public @Nullable SftpOpenRequest captureSftpOpenRequest(@Nullable SithTermFxWidget pane) {
        de.kortty.core.sftp.BorrowedSessionSupplier supplier = borrowedSessionSupplier(pane);
        SshTtyConnector ssh = fileDropConnector(pane);
        if (supplier == null || ssh == null) {
            return null;
        }
        ServerConnection connection = paneConnection(pane);
        // FX thread: the verdict reads the screen; only plain values leave this method.
        boolean foreign = isForeignSessionActive(pane, ssh);
        String promptDirectory = resolveWorkingDirectoryFromPrompt(pane, ssh);
        de.kortty.ui.sftp.SftpOpenTargetResolver.OpenTarget target = de.kortty.ui.sftp.SftpOpenTargetResolver.resolve(
            new de.kortty.ui.sftp.SftpOpenTargetResolver.Inputs(foreign, ssh.getCurrentRemoteDirectory(),
                ssh.getCurrentRemoteDirectorySource(), promptDirectory, ssh.getHomeRemoteDirectory(),
                ssh.hasShellStartupCommandConfigured()));
        String key = de.kortty.ui.sftp.SftpTabKeys.borrowed(terminalViewId,
            de.kortty.codingagent.TerminalScreenCapture.paneIdOf(pane));
        String label = connection != null ? connection.getHost() + ":" + connection.getPort() : "terminal";
        return new SftpOpenRequest(supplier, connection, key, target, label);
    }

    /**
     * "Open SFTP here" for one pane, see {@link #captureSftpOpenRequest}.
     *
     * @param supplier       resolves the pane's current SSH session, identity-checked
     * @param paneConnection the connection the pane runs (for the attach and the fallback login)
     * @param dedupeKey      one SFTP tab per pane ({@link de.kortty.ui.sftp.SftpTabKeys#borrowed})
     * @param target         where the SFTP tab starts
     * @param label          a log label ({@code host:port}), never a secret
     */
    public record SftpOpenRequest(de.kortty.core.sftp.BorrowedSessionSupplier supplier, ServerConnection paneConnection,
            String dedupeKey, de.kortty.ui.sftp.SftpOpenTargetResolver.OpenTarget target, String label) {
    }

    // ---- Remote files sidebar (SFTP-15) -------------------------------------------------------------

    /**
     * Docks the remote files sidebar at {@code position} (or removes it for HIDDEN). Its SFTP
     * session opens lazily, once the tab is shown; hiding closes it. FX thread.
     *
     * @param width          the width to start with
     * @param onWidthChanged told of the width the user dragged to (for the settings)
     * @param onHideRequested the sidebar's own close button
     */
    public void setRemoteSidebar(de.kortty.model.TerminalRemoteSidebarPosition position, double width,
            java.util.function.@Nullable DoubleConsumer onWidthChanged, @Nullable Runnable onHideRequested) {
        de.kortty.model.TerminalRemoteSidebarPosition target = position != null
            ? position : de.kortty.model.TerminalRemoteSidebarPosition.HIDDEN;
        if (cleanedUp) {
            return;
        }
        if (target == de.kortty.model.TerminalRemoteSidebarPosition.HIDDEN) {
            disposeRemoteSidebar();
            return;
        }
        if (remoteSidebar == null) {
            remoteSidebar = new TerminalRemoteSidebar(this);
        }
        remoteSidebar.setOnHideRequested(onHideRequested);
        remoteSidebar.setPrefWidth(de.kortty.model.GlobalSettings.clampTerminalRemoteSidebarWidth(width));
        remoteSidebar.setMinWidth(de.kortty.model.GlobalSettings.TERMINAL_REMOTE_SIDEBAR_MIN_WIDTH);
        remoteSidebar.setMaxWidth(de.kortty.model.GlobalSettings.TERMINAL_REMOTE_SIDEBAR_MAX_WIDTH);
        if (target == remoteSidebarPosition && remoteSidebarDock != null) {
            return;
        }
        unmountRemoteSidebar();
        ResizableDivider divider = new ResizableDivider(javafx.geometry.Orientation.VERTICAL);
        TerminalRemoteSidebar sidebar = remoteSidebar;
        boolean right = target == de.kortty.model.TerminalRemoteSidebarPosition.RIGHT;
        divider.setResizeListener(delta -> {
            double next = de.kortty.model.GlobalSettings.clampTerminalRemoteSidebarWidth(
                sidebar.getPrefWidth() + (right ? -delta : delta));
            sidebar.setPrefWidth(next);
            if (onWidthChanged != null) {
                onWidthChanged.accept(next);
            }
            return next;
        });
        javafx.scene.layout.HBox dock = right
            ? new javafx.scene.layout.HBox(divider, sidebar)
            : new javafx.scene.layout.HBox(sidebar, divider);
        dock.setFillHeight(true);
        remoteSidebarDock = dock;
        remoteSidebarPosition = target;
        if (right) {
            setRight(dock);
        } else {
            setLeft(dock);
        }
        updateRemoteSidebarDockVisibility();
        sidebar.mounted();
    }

    /** A tab without a connected SSH pane (local shell, Mosh, not yet connected) shows no sidebar. */
    private void updateRemoteSidebarDockVisibility() {
        javafx.scene.layout.HBox dock = remoteSidebarDock;
        if (dock == null) {
            return;
        }
        boolean shown = hasRemoteSidebarPane();
        dock.setVisible(shown);
        dock.setManaged(shown);
    }

    /** Where the remote files sidebar is docked in this tab. */
    public de.kortty.model.TerminalRemoteSidebarPosition getRemoteSidebarPosition() {
        return remoteSidebarPosition;
    }

    /** The docked sidebar, or null. */
    @Nullable TerminalRemoteSidebar remoteSidebar() {
        return remoteSidebar;
    }

    /** Hides the sidebar for good (the tab closes or the position is HIDDEN); closes its SFTP session. */
    private void disposeRemoteSidebar() {
        unmountRemoteSidebar();
        TerminalRemoteSidebar sidebar = remoteSidebar;
        remoteSidebar = null;
        remoteSidebarPosition = de.kortty.model.TerminalRemoteSidebarPosition.HIDDEN;
        if (sidebar != null) {
            sidebar.dispose();
        }
    }

    private void unmountRemoteSidebar() {
        javafx.scene.layout.HBox dock = remoteSidebarDock;
        remoteSidebarDock = null;
        if (dock == null) {
            return;
        }
        if (getRight() == dock) {
            setRight(null);
        }
        if (getLeft() == dock) {
            setLeft(null);
        }
        dock.getChildren().clear();
    }

    /** Whether any pane of this tab runs a connected SSH session the sidebar can follow. FX thread. */
    public boolean hasRemoteSidebarPane() {
        for (SithTermFxWidget pane : terminalPanes()) {
            if (fileDropConnector(pane) != null) {
                return true;
            }
        }
        return false;
    }

    /** The panes of this tab, in layout order. */
    List<SithTermFxWidget> remoteSidebarPanes() {
        return terminalPanes();
    }

    /** A stable key of {@code pane} within this tab, for the sidebar's follow state. */
    static String remoteSidebarPaneKey(SithTermFxWidget pane) {
        return de.kortty.codingagent.TerminalScreenCapture.paneIdOf(pane);
    }

    /**
     * The identity the pane's prompt shows now, and its last visible line (to tell a new prompt
     * from the line a {@code cd} was typed on). Reads the screen: FX thread only.
     */
    RemoteSidebarProbe probeRemoteSidebarPrompt(@Nullable SithTermFxWidget pane) {
        SshTtyConnector ssh = fileDropConnector(pane);
        if (ssh == null) {
            return new RemoteSidebarProbe(de.kortty.ui.sftp.RemoteFollowController.Verdict.UNKNOWN, "");
        }
        String screenLines;
        try {
            screenLines = pane.getTerminalTextBuffer() != null ? pane.getTerminalTextBuffer().getScreenLines() : "";
        } catch (RuntimeException e) {
            screenLines = "";
        }
        String lastLine = lastNonBlankVisibleLine(screenLines);
        if (isForeignSessionActive(pane, ssh)) {
            return new RemoteSidebarProbe(de.kortty.ui.sftp.RemoteFollowController.Verdict.FOREIGN,
                lastLine != null ? lastLine : "");
        }
        SessionIdentityVerdict verdict = evaluatePromptSessionIdentity(
            screenLines, ssh.getExpectedSessionUser(), ssh.getExpectedSessionHost());
        return new RemoteSidebarProbe(verdict == SessionIdentityVerdict.NATIVE_CONFIRMED
            ? de.kortty.ui.sftp.RemoteFollowController.Verdict.NATIVE
            : de.kortty.ui.sftp.RemoteFollowController.Verdict.UNKNOWN, lastLine != null ? lastLine : "");
    }

    /** The pane's last non-blank visible line, without judging it. FX thread only. */
    String remoteSidebarLastLine(@Nullable SithTermFxWidget pane) {
        try {
            String screenLines = pane != null && pane.getTerminalTextBuffer() != null
                ? pane.getTerminalTextBuffer().getScreenLines() : "";
            String lastLine = lastNonBlankVisibleLine(screenLines);
            return lastLine != null ? lastLine : "";
        } catch (RuntimeException e) {
            return "";
        }
    }

    /** What {@link #probeRemoteSidebarPrompt} saw. */
    record RemoteSidebarProbe(de.kortty.ui.sftp.RemoteFollowController.Verdict verdict, String lastLine) {
    }

    /** Subscribes to the OSC 133 prompt-start marks of every pane (emulator thread; hand off). */
    RemoteDirectoryChange.Subscription promptMarks(Consumer<SithTermFxWidget> listener) {
        if (listener == null) {
            return RemoteDirectoryChange.Subscription.NONE;
        }
        Consumer<SithTermFxWidget> registered = listener::accept;
        promptMarkListeners.add(registered);
        return () -> promptMarkListeners.remove(registered);
    }

    /** Subscribes to pane connects and disconnects (FX thread). */
    RemoteDirectoryChange.Subscription paneSessionChanges(Runnable listener) {
        if (listener == null) {
            return RemoteDirectoryChange.Subscription.NONE;
        }
        Runnable registered = listener::run;
        paneSessionListeners.add(registered);
        return () -> paneSessionListeners.remove(registered);
    }

    private void firePaneSessionChanged() {
        if (paneSessionListeners.isEmpty() && remoteSidebarDock == null) {
            return;
        }
        Platform.runLater(() -> {
            updateRemoteSidebarDockVisibility();
            for (Runnable listener : paneSessionListeners) {
                try {
                    listener.run();
                } catch (RuntimeException e) {
                    logger.debug("Pane session listener failed: {}", e.toString());
                }
            }
        });
    }

    /** Sets who opens the SFTP manager on a pane's session in a given folder; null hides the sidebar's button. */
    public void setSftpOpenAtHandler(java.util.function.@Nullable BiConsumer<SithTermFxWidget, String> handler) {
        this.sftpOpenAtHandler = handler;
    }

    java.util.function.@Nullable BiConsumer<SithTermFxWidget, String> sftpOpenAtHandler() {
        return sftpOpenAtHandler;
    }

    /** The pane that has the keyboard focus, or the only pane. */
    public @Nullable SithTermFxWidget focusedPane() {
        return splitPane != null ? splitPane.getFocusedWidget() : terminalWidget;
    }

    /** The connection {@code pane} runs: its own {@link PaneOrigin}'s, else the tab's. */
    public ServerConnection paneConnection(@Nullable SithTermFxWidget pane) {
        return paneOrigins.resolve(pane, tabOrigin()).connection();
    }

    /**
     * What {@code pane} runs right now, for {@link PaneSessionSupplier}. Static, so the supplier's
     * resolver does not hold the view; touches no scene graph, so it is safe off the FX thread.
     */
    private static PaneSessionSupplier.@Nullable PaneSession currentPaneSession(TerminalView view, SithTermFxWidget pane) {
        PaneOrigin origin = view.paneOrigins.resolve(pane, view.tabOrigin());
        TtyConnector connector = unwrapTerminalEffectConnector(pane.getTtyConnector());
        if (!(connector instanceof SshTtyConnector ssh)) {
            return null;
        }
        ServerConnection running = ssh.getConnection();
        return new PaneSessionSupplier.PaneSession(
            PaneSessionSupplier.Identity.of(origin.connection()),
            running != null ? PaneSessionSupplier.Identity.of(running) : null,
            ssh.isConnected() ? ssh.getSession() : null);
    }

    private TtyConnector getFocusedConnector() {
        SithTermFxWidget focused = splitPane != null ? splitPane.getFocusedWidget() : null;
        return focused != null ? unwrapTerminalEffectConnector(focused.getTtyConnector()) : null;
    }

    public SshTtyConnector getActiveSshConnector() {
        TtyConnector focusedConnector = getFocusedConnector();
        if (focusedConnector instanceof SshTtyConnector sshConnector) {
            return sshConnector;
        }
        return ttyConnector instanceof SshTtyConnector sshConnector ? sshConnector : null;
    }

    /**
     * The active connector usable by the AI agent (SSH or local shell). Unlike
     * {@link #getActiveSshConnector()} this also returns local-shell connectors.
     */
    public ObservableTtyConnector getActiveAgentConnector() {
        TtyConnector focusedConnector = getFocusedConnector();
        if (focusedConnector instanceof ObservableTtyConnector agentConnector) {
            return agentConnector;
        }
        return ttyConnector instanceof ObservableTtyConnector agentConnector ? agentConnector : null;
    }

    /** Builds an {@link AgentCommandRunner} for the active connector (SSH or local), or null. */
    public AgentCommandRunner createActiveAgentRunner() {
        TerminalAgentRunContext runContext = captureTerminalAgentRunContext();
        if (runContext != null) {
            return AgentCommandRunners.forConnector(
                runContext.connector(),
                runContext.workingDirectory());
        }
        return AgentCommandRunners.forConnector(getActiveAgentConnector());
    }

    /** Sets the handler invoked when the terminal requests its tab be closed (e.g. Ctrl+D on cmd/PowerShell). */
    public void setOnCloseTabRequest(Runnable onCloseTabRequest) {
        this.onCloseTabRequest = onCloseTabRequest;
    }

    /** Number of terminal panes (splits) in this tab; 1 when there is no split. */
    public int getTerminalPaneCount() {
        return splitPane != null ? splitPane.getWidgetCount() : 1;
    }

    /**
     * Moves the keyboard focus to the pane on {@code direction}'s side of the focused pane
     * (Cmd+Option / Ctrl+Alt with an arrow key, <i>View → Panes</i>). FX thread.
     *
     * @return true when the focus moved; false at the edge or with a single pane
     */
    public boolean focusPane(PaneNavigator.PaneDirection direction) {
        return splitPane != null && direction != null && splitPane.focusNeighbor(direction);
    }

    /**
     * Moves the keyboard focus to the next ({@code forward}) or the previous pane of this tab,
     * wrapping around (<i>View → Panes → Next Pane / Previous Pane</i>). FX thread.
     *
     * @return true when the focus moved; false with a single pane
     */
    public boolean focusNextPane(boolean forward) {
        return splitPane != null && splitPane.focusNext(forward);
    }

    /**
     * Zooms the focused pane so it fills the tab alone, or shows every pane again while one is zoomed
     * (Cmd/Ctrl+Shift+Enter, <i>View → Panes → Zoom Pane</i>). Needs two or more panes. Splitting,
     * closing or moving a pane and moving the focus to another pane show every pane again. FX thread.
     *
     * @return whether a pane is zoomed afterwards
     */
    public boolean toggleZoomPane() {
        return splitPane != null && splitPane.toggleZoom();
    }

    /** Whether a pane of this tab is zoomed, filling the tab while the others are hidden. */
    public boolean isPaneZoomed() {
        return splitPane != null && splitPane.isZoomed();
    }

    /**
     * Splits the focused pane on that pane's own server (Cmd/Ctrl+Shift+O, <i>View → Panes → Split
     * Pane / Split Right / Split Down</i>), the same way as <i>Split Right (same server)</i> in its
     * context menu: through the split connector factory, with its connect dialog and the tab's
     * access-reason memory, to the server {@link PaneOrigins} recorded for the pane, else the tab's.
     * The new pane gets the keyboard focus. FX thread; the connect dialog runs a nested event loop.
     *
     * @param side where the new pane goes, or null to choose from the focused pane's columns and rows
     *     ({@link SplitOrientationChooser})
     * @return the new pane, or empty when nothing was split (the connect failed or was cancelled)
     */
    Optional<SithTermFxWidget> splitFocusedPane(@Nullable SplitOrientationChooser.SplitSide side) {
        SithTermFxWidget focused = getFocusedWidget();
        if (splitPane == null || focused == null) {
            return Optional.empty();
        }
        SplitOrientationChooser.SplitSide chosen = side != null ? side : automaticSplitSide(focused);
        SithTermFxWidget created = splitPane.splitWidget(focused, SplitRequest.SplitMode.SAME_SERVER_NEW_SHELL,
            chosen.orientation(), null);
        if (created != null) {
            splitPane.focusWidget(created);
        }
        return Optional.ofNullable(created);
    }

    /** The side the automatic split puts a new pane on, from the pane's size in cells. */
    private static SplitOrientationChooser.SplitSide automaticSplitSide(SithTermFxWidget pane) {
        com.sithtermfx.core.model.TerminalTextBuffer buffer = pane.getTerminalTextBuffer();
        return buffer != null
            ? SplitOrientationChooser.choose(buffer.getWidth(), buffer.getHeight())
            : SplitOrientationChooser.SplitSide.DOWN;
    }

    /**
     * Closes the focused pane (<i>View → Panes → Close Pane</i>) as its × does, and gives the keyboard
     * focus to the pane that is the focused one afterwards. FX thread.
     *
     * @return false when the tab has a single pane, which is never closed this way
     */
    boolean closeFocusedPane() {
        if (!closePane(getFocusedWidget())) {
            return false;
        }
        SithTermFxWidget next = getFocusedWidget();
        if (next != null) {
            splitPane.focusWidget(next);
        }
        return true;
    }

    /** Whether this tab's broadcast mode is on: keys typed in one pane go to its other panes too. */
    public boolean isBroadcastMode() {
        return splitPane != null && splitPane.isBroadcastMode();
    }

    /** Switches this tab's broadcast mode, as <i>Extras → Broadcast Mode</i> in a pane's context menu does. */
    public void setBroadcastMode(boolean enabled) {
        if (splitPane != null) {
            splitPane.setBroadcastMode(enabled);
        }
    }

    /** Whether {@code pane} is this tab's split pane; multi-exec counts the windows its members are in. */
    boolean holdsSplitPane(@Nullable TerminalSplitPane pane) {
        return pane != null && pane == splitPane;
    }

    /** How many of this tab's panes take part in {@link MultiExecCoordinator multi-exec}. */
    public int multiExecMemberCount() {
        return MultiExecCoordinator.shared().countIn(getOrderedWidgets());
    }

    /**
     * <i>Extras → Multi-exec: Include This Pane</i> in a pane's context menu, below <b>Broadcast
     * Mode</b>: its check mark shows whether the pane takes part, and choosing it lets the pane join or
     * leave, decided from the members, not from the item, which JavaFX has already flipped.
     */
    private List<javafx.scene.control.MenuItem> multiExecMenuItems(SithTermFxWidget widget) {
        MultiExecCoordinator multiExec = MultiExecCoordinator.shared();
        javafx.scene.control.CheckMenuItem include =
            new javafx.scene.control.CheckMenuItem(terminalContextMenuLabel(widget, MultiExecMarkers.PANE_TOGGLE_KEY));
        include.setSelected(multiExec.isMember(widget));
        include.setOnAction(event -> multiExec.togglePane(widget));
        // Denied by the organization's policy: a pane can leave, never join.
        include.setDisable(!multiExec.isMember(widget) && !multiExec.joinAllowed());
        return List.of(include);
    }

    /** Retains the exact widget and its scrollback when a split SSH transport is lost. */
    private boolean preserveDisconnectedSplit(SithTermFxWidget widget) {
        TtyConnector base = unwrapTerminalEffectConnector(widget.getTtyConnector());
        if (cleanedUp || !(base instanceof SshTtyConnector ssh) || !ssh.wasConnectionLost()) return false;
        if (splitReconnects.containsKey(widget)) return true;
        SplitReconnect reconnect = new SplitReconnect(base);
        splitReconnects.put(widget, reconnect);
        reportTerminalDisconnected(base);
        releaseAgentShortcutInputInterceptor(base);
        if (base instanceof ObservableTtyConnector observable) {
            var listener = terminalRecordingInputListeners.remove(observable);
            if (listener != null) observable.removeInputActivityListener(listener);
        }
        JournalCapture capture = paneJournal(widget);
        if (capture != null) capture.detach(base);
        cancelPastePacing(widget);
        MultiExecCoordinator.shared().forget(widget);
        setCursorVisible(widget, false);
        writeLocalMessageToTerminal(widget, I18n.get("terminal.pane.reconnectLost"));
        scheduleSplitReconnect(widget, reconnect);
        return true;
    }

    private void scheduleSplitReconnect(SithTermFxWidget widget, SplitReconnect reconnect) {
        GlobalSettings global = readOrNull(TerminalView::readGlobalSettings);
        if (global == null || !global.isAutoReconnectEnabled() || paneJournal(widget) != null) return;
        reconnect.timer.setDuration(javafx.util.Duration.seconds(TerminalTab.autoReconnectDelaySeconds(reconnect.attempts++)));
        reconnect.timer.setOnFinished(event -> reconnectSplit(widget, reconnect));
        reconnect.timer.playFromStart();
    }

    private void reconnectSplit(SithTermFxWidget widget, SplitReconnect reconnect) {
        if (cleanedUp || splitReconnects.get(widget) != reconnect || reconnect.connecting) return;
        PaneOrigin origin = paneOrigins.resolve(widget, tabOrigin());
        if (SplitConnectionPolicy.blockedTarget(origin.connection()).isPresent()
                || (origin.temporaryKey() != null && !origin.temporaryKey().isValid())) {
            writeLocalMessageToTerminal(widget, I18n.get("terminal.pane.reconnectSignIn"));
            return;
        }
        reconnect.connecting = true;
        Thread.startVirtualThread(() -> {
            TtyConnector replacement = null;
            boolean connected = false;
            boolean permanentFailure = false;
            try {
                replacement = createConnectorForConnection(origin.connection(), origin.password());
                connected = connectConnector(replacement);
            } catch (SshTtyConnector.AuthenticationException | de.kortty.policy.PolicyRestrictionException e) {
                permanentFailure = true;
            } catch (Exception e) {
                logger.debug("Split reconnect failed", e);
            }
            TtyConnector newConnector = replacement;
            boolean success = connected;
            boolean permanent = permanentFailure;
            Platform.runLater(() -> {
                reconnect.connecting = false;
                if (cleanedUp || splitReconnects.get(widget) != reconnect
                        || !splitPane.getAllWidgets().contains(widget)) {
                    closeSplitReplacement(newConnector);
                    return;
                }
                if (!success) {
                    closeSplitReplacement(newConnector);
                    if (permanent) writeLocalMessageToTerminal(widget, I18n.get("terminal.pane.reconnectSignIn"));
                    else scheduleSplitReconnect(widget, reconnect);
                    return;
                }
                splitReconnects.remove(widget);
                MultiExecCoordinator.shared().register(widget, () -> splitPane);
                if (widget == terminalWidget) {
                    ttyConnector = newConnector;
                    monitorPrimaryConnector(newConnector);
                    startLogger();
                    startSessionJournal();
                } else if (newConnector instanceof ObservableTtyConnector observable) {
                    if (paneJournal(widget) != null) startAutomaticPaneJournal(widget, observable, false);
                }
                closeSplitReplacement(reconnect.lostConnector);
                shellTitles.paneReset(widget);
                widget.setTtyConnector(decorateTerminalConnector(widget, newConnector));
                widget.start();
                applyCursorShape(widget);
                setCursorVisible(widget, true);
                if (widget == terminalWidget) startTunnelsAfterConnect(newConnector);
                firePaneSessionChanged();
            });
        });
    }

    private void closeSplitReplacement(TtyConnector connector) {
        if (connector != null) {
            reportTerminalDisconnected(connector);
            Thread.startVirtualThread(connector::close);
        }
    }

    private void monitorPrimaryConnector(TtyConnector monitoredConnector) {
        setConnectorDisconnectListener(monitoredConnector, (reason, wasError) -> {
            if (monitoredConnector != ttyConnector) return;
            stopLogger();
            JournalCapture capture = paneJournal(terminalWidget);
            if (capture != null) capture.detach(monitoredConnector);
            if (wasError && splitPane != null && splitPane.getWidgetCount() > 1
                    && monitoredConnector instanceof SshTtyConnector ssh && ssh.wasConnectionLost()) {
                return; // the split-specific session-ended callback retains and reconnects the pane
            }
            if (externalDisconnectListener != null) externalDisconnectListener.onDisconnect(reason, wasError);
        });
    }

    /**
     * Whether the current session's transport died (network drop, server gone) rather than ending
     * through a normal remote exit. Drives keeping the tab open and the auto-reconnect trigger.
     */
    public boolean wasConnectionLost() {
        TtyConnector connector = ttyConnector;
        return connector instanceof de.kortty.core.ObservableTtyConnector observable
            && observable.wasConnectionLost();
    }

    /**
     * Whether the most recent connect attempt failed for a reason retrying cannot fix
     * (authentication, host-key verification, configuration or policy refusal). Auto-reconnect
     * stops then.
     */
    public boolean isLastConnectFailurePermanent() {
        return lastConnectFailurePermanent;
    }

    /**
     * Whether closing this tab warrants a confirmation prompt. It does when there is more than one
     * split pane (closing them all at once), or when the single active pane looks busy — a foreground
     * command is running. An idle single-pane terminal sitting at its shell prompt closes without a
     * prompt.
     *
     * <p>Busy detection is per connector: a local shell checks the OS process tree; SSH uses the shell
     * prompt marker (there is no remote-process access). Mosh and anything unknown are treated as not
     * busy — a Mosh session survives a client disconnect anyway.
     */
    public boolean shouldConfirmClose() {
        if (getTerminalPaneCount() > 1) {
            return true;
        }
        SithTermFxWidget widget = splitPane != null ? splitPane.getFocusedWidget() : null;
        if (widget == null) {
            widget = terminalWidget;
        }
        if (widget == null) {
            return false;
        }
        TtyConnector base = unwrapTerminalEffectConnector(widget.getTtyConnector());
        if (base instanceof LocalShellTtyConnector local) {
            return local.hasRunningChildProcess();
        }
        if (base instanceof SshTtyConnector) {
            // No remote-process visibility over SSH: "busy" means not currently at a shell prompt.
            return !agentShortcutPromptReady;
        }
        return false;
    }

    /**
     * True when Ctrl+D should close the tab instead of sending EOF: only for local cmd.exe/PowerShell
     * shells, which do not exit on EOF. Bash-family local shells (Git Bash/Cygwin/WSL), $SHELL, custom
     * commands, and SSH/Mosh keep Ctrl+D as the normal EOF control character.
     */
    private boolean ctrlDShouldCloseTab(TtyConnector connector) {
        TtyConnector base = unwrapTerminalEffectConnector(connector);
        if (!(base instanceof LocalShellTtyConnector local) || !local.isConnected()) {
            return false;
        }
        String command = local.getConnection() != null ? local.getConnection().getLocalShellCommand() : null;
        String exe;
        if (command == null || command.isBlank()) {
            // Default local shell: PowerShell on Windows, $SHELL (EOF-honoring) elsewhere.
            exe = LocalShellTtyConnector.isWindows() ? "powershell.exe" : "";
        } else {
            java.util.List<String> tokens = de.kortty.model.ServerConnection.tokenizeLocalShellCommand(command);
            exe = tokens.isEmpty() ? "" : tokens.get(0)
                .replace('\\', '/').replaceAll(".*/", "").toLowerCase(java.util.Locale.ROOT);
        }
        return exe.contains("cmd") || exe.contains("powershell") || exe.contains("pwsh");
    }

    public int getRecordingWidgetCount() {
        if (splitPane != null) {
            return splitPane.getWidgetCount();
        }
        return terminalWidget != null ? 1 : 0;
    }

    public synchronized void attachTerminalRecordingSession(
        TerminalRecordingSession session,
        TerminalRecordingScope scope) {
        detachTerminalRecordingSession();
        if (session == null) {
            return;
        }
        terminalRecordingSession = session;
        terminalRecordingScope = scope != null ? scope : TerminalRecordingScope.ACTIVE_SPLIT;
        List<SithTermFxWidget> targetWidgets = resolveRecordingWidgets(terminalRecordingScope);
        terminalRecordingTargetWidgets = List.copyOf(targetWidgets);
        for (SithTermFxWidget widget : targetWidgets) {
            installTerminalRecordingModelListener(widget);
            installTerminalRecordingInputListener(widget != null ? widget.getTtyConnector() : null);
            recordTerminalRecordingSnapshot(widget);
        }
    }

    public synchronized void detachTerminalRecordingSession() {
        for (Map.Entry<SithTermFxWidget, TerminalModelListener> entry : terminalRecordingModelListeners.entrySet()) {
            SithTermFxWidget widget = entry.getKey();
            if (widget != null && widget.getTerminalTextBuffer() != null) {
                widget.getTerminalTextBuffer().removeModelListener(entry.getValue());
            }
        }
        terminalRecordingModelListeners.clear();
        for (Map.Entry<ObservableTtyConnector, ObservableTtyConnector.InputActivityListener> entry : terminalRecordingInputListeners.entrySet()) {
            entry.getKey().removeInputActivityListener(entry.getValue());
        }
        terminalRecordingInputListeners.clear();
        terminalRecordingSession = null;
        terminalRecordingTargetWidgets = List.of();
    }

    private List<SithTermFxWidget> resolveRecordingWidgets(TerminalRecordingScope scope) {
        if (scope == TerminalRecordingScope.WHOLE_TAB && splitPane != null) {
            return splitPane.getAllWidgets();
        }
        SithTermFxWidget focused = splitPane != null ? splitPane.getFocusedWidget() : terminalWidget;
        return focused != null ? List.of(focused) : List.of();
    }

    private void installTerminalRecordingModelListener(SithTermFxWidget widget) {
        TerminalRecordingSession session = terminalRecordingSession;
        if (session == null || widget == null || widget.getTerminalTextBuffer() == null) {
            return;
        }
        if (!isTerminalRecordingWidgetInScope(widget)) {
            return;
        }
        terminalRecordingModelListeners.computeIfAbsent(widget, key -> {
            TerminalModelListener listener = () -> recordTerminalRecordingSnapshot(key);
            key.getTerminalTextBuffer().addModelListener(listener);
            return listener;
        });
    }

    private void installTerminalRecordingInputListener(TtyConnector connector) {
        TerminalRecordingSession session = terminalRecordingSession;
        TtyConnector baseConnector = unwrapTerminalEffectConnector(connector);
        if (session == null || !(baseConnector instanceof ObservableTtyConnector observableConnector)) {
            return;
        }
        if (!isTerminalRecordingConnectorInScope(observableConnector)) {
            return;
        }
        terminalRecordingInputListeners.computeIfAbsent(observableConnector, key -> {
            ObservableTtyConnector.InputActivityListener listener = byteCount -> {
                if (terminalRecordingSession == session && isTerminalRecordingConnectorInScope(key)) {
                    session.recordUserInputActivity();
                }
            };
            key.addInputActivityListener(listener);
            return listener;
        });
    }

    private boolean isTerminalRecordingWidgetInScope(SithTermFxWidget widget) {
        if (widget == null || terminalRecordingSession == null) {
            return false;
        }
        return terminalRecordingScope == TerminalRecordingScope.WHOLE_TAB
            || terminalRecordingTargetWidgets.contains(widget);
    }

    private boolean isTerminalRecordingConnectorInScope(ObservableTtyConnector connector) {
        if (connector == null || terminalRecordingSession == null) {
            return false;
        }
        if (terminalRecordingScope == TerminalRecordingScope.WHOLE_TAB) {
            return true;
        }
        for (SithTermFxWidget widget : terminalRecordingTargetWidgets) {
            if (widget != null && unwrapTerminalEffectConnector(widget.getTtyConnector()) == connector) {
                return true;
            }
        }
        return false;
    }

    private void recordTerminalRecordingSnapshot(SithTermFxWidget widget) {
        TerminalRecordingSession session = terminalRecordingSession;
        if (session == null || widget == null || widget.getTerminalTextBuffer() == null) {
            return;
        }
        try {
            session.recordScreenSnapshot(
                "terminal-" + Integer.toHexString(System.identityHashCode(widget)),
                captureTerminalRecordingSnapshot(widget));
        } catch (IllegalStateException e) {
            logger.warn("Could not record terminal screen snapshot: {}", e.getMessage());
        }
    }

    private TerminalRecordingScreenSnapshot captureTerminalRecordingSnapshot(SithTermFxWidget widget) {
        var textBuffer = widget.getTerminalTextBuffer();
        int pixelWidth = widget.getTerminalPanel() != null ? Math.max(0, widget.getTerminalPanel().getPixelWidth()) : 0;
        int pixelHeight = widget.getTerminalPanel() != null ? Math.max(0, widget.getTerminalPanel().getPixelHeight()) : 0;
        boolean captureColors = isTerminalRecordingColorCaptureEnabled();

        textBuffer.lock();
        try {
            List<TerminalRecordingStyleRun> styleRuns = captureColors
                ? captureTerminalStyleRuns(textBuffer, settings)
                : List.of();
            return new TerminalRecordingScreenSnapshot(
                textBuffer.getScreenLines(),
                textBuffer.getWidth(),
                textBuffer.getHeight(),
                pixelWidth,
                pixelHeight,
                styleRuns);
        } finally {
            textBuffer.unlock();
        }
    }

    private boolean isTerminalRecordingColorCaptureEnabled() {
        try {
            GlobalSettings globalSettings = KorTTYApplication.getInstance()
                .getGlobalSettingsManager()
                .getSettings();
            return globalSettings != null && globalSettings.isTerminalRecordingCaptureColorsEnabled();
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static List<TerminalRecordingStyleRun> captureTerminalStyleRuns(
        com.sithtermfx.core.model.TerminalTextBuffer textBuffer,
        ConnectionSettings settings) {
        // The palette and bold text mode the live terminal draws (built-in palette until customised),
        // so recordings match the screen.
        return de.kortty.core.TerminalScreenRenderer.styleRuns(textBuffer,
            TerminalPaletteSupport.recordingPalette(settings));
    }

    private TtyConnector decorateTerminalConnector(SithTermFxWidget widget, TtyConnector connector) {
        if (connector == null) {
            return null;
        }
        TtyConnector baseConnector = unwrapTerminalEffectConnector(connector);
        // A connector built for a split on another server than the tab's brings that origin along;
        // keyed by the base connector, so a later re-decoration of the same session keeps it.
        paneOrigins.bind(widget, baseConnector);
        applyTerminalEmulation(widget, baseConnector);
        installAgentShortcutInputInterceptor(widget, baseConnector);
        if (widget != terminalWidget && baseConnector instanceof ObservableTtyConnector observable
                && paneJournal(widget) == null) {
            startAutomaticPaneJournal(widget, observable, false);
        }
        installTerminalRecordingInputListener(baseConnector);
        bindCodingAgentMonitor(widget, baseConnector);
        trackLocalWorkingDirectory(widget, baseConnector);
        // A paced paste belongs to the session it started in; the rest of it never reaches the next one.
        cancelPastePacing(widget);
        resetBracketedPasteModeForNewSession(widget, baseConnector);
        attachBracketedPasteTracker(widget, baseConnector);
        PaneEffect effect = paneEffects.get(widget);
        TtyConnector decorated = baseConnector;
        ServerConnection paneConnection = connectionOf(baseConnector);
        boolean strict = strictTerminalModeFor(paneConnection != null ? paneConnection : connection, baseConnector);
        if (strict) {
            // Innermost, so the shell integration, effects and emulator all see only the filtered stream.
            decorated = new de.kortty.isolation.StrictEscapeFilterTtyConnector(baseConnector);
        }
        // OSC 5522 per session: the strict mode drops its sequences and, as a second line, sets no handler, so
        // SithTermFX ignores them and reports the protocol as unsupported.
        applyClipboardAccess(widget, strict ? null : clipboardAccess);
        if (effect != null && effect.session != null) {
            try {
                decorated = effect.session.wrapConnector(widget, baseConnector);
            } catch (Exception e) {
                logger.warn("Terminal effect '{}' failed to wrap connector: {}", effect.pluginId, e.getMessage());
                decorated = baseConnector;
            }
        }
        PaneOutputClock outputClock = widget != null
            ? paneOutputClocks.computeIfAbsent(widget, unused -> new PaneOutputClock())
            : new PaneOutputClock();
        // After the widget took the decorated connector: the tab's shield then counts this pane's session.
        Platform.runLater(() -> refreshIsolationMarkers(null));
        return withShellIntegration(widget, new TerminalColorFilteringTtyConnector(
            decorated,
            () -> settings == null || settings.isTerminalColorsEnabled(),
            this::reportTerminalActivity,
            outputClock::outputArrived));
    }

    /**
     * Opens this tab's sessions with {@code level} in place of the connection's own isolation choice
     * ({@code kortty-cli tab create --isolation}). It applies to every pane of the tab's connection, for the
     * tab's life; a teamwork connection can only be made stricter and the organization's minimum stays.
     * Call before it connects.
     */
    public void setIsolationRequested(de.kortty.isolation.IsolationLevel level) {
        this.isolationRequested = level;
    }

    /**
     * {@link #isolationRequestFor(ServerConnection)} with the level this tab was opened with, when
     * {@code target} is the tab's own connection.
     */
    private de.kortty.isolation.IsolationRequest isolationRequestForPane(ServerConnection target) {
        de.kortty.isolation.IsolationLevel requested = isolationRequested;
        ServerConnection own = connection;
        boolean ownConnection = target != null && own != null
            && (target == own || (target.getId() != null && target.getId().equals(own.getId())));
        return isolationRequestFor(target, ownConnection ? requested : null);
    }

    /**
     * Makes this tab incognito whatever its connection says (File › New Incognito Session). Call before
     * it connects; the organization's policy can still forbid it.
     */
    public void setIncognitoRequested(boolean requested) {
        this.incognitoRequested = requested;
        refreshIsolationMarkers(null);
    }

    /**
     * Whether this tab is incognito: opened as one, or its connection (one of your own, not a teamwork
     * connection) is marked incognito, and the organization's policy allows incognito sessions. Nothing
     * about an incognito tab is written down: no terminal log, no session journal unless the policy
     * enforces one, no recording, no entry in Recently Closed and no place in the restored session.
     */
    public boolean isIncognito() {
        return incognito(incognitoRequested, connection, incognitoPolicyAllows());
    }

    /** {@link #isIncognito()} from its parts; for tests. */
    static boolean incognito(boolean requested, @Nullable ServerConnection target, boolean policyAllows) {
        if (!policyAllows) {
            return false;
        }
        return requested || (target != null && target.isIncognito() && !target.isTeamworkConnection());
    }

    private static boolean incognitoPolicyAllows() {
        try {
            return de.kortty.policy.PolicyManager.effective().incognitoSessionsAllowed();
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * Whether the pane's session runs in the strict terminal mode: as the connection says, or, when it
     * leaves it automatic, exactly when the session was asked to run in a sandbox. A teamwork connection
     * can switch it on but never off.
     */
    static boolean strictTerminalModeFor(@Nullable ServerConnection target, @Nullable TtyConnector baseConnector) {
        boolean automatic = false;
        if (baseConnector instanceof de.kortty.isolation.IsolationAware aware) {
            de.kortty.isolation.IsolationReport report = aware.isolationReport();
            automatic = report.state() == de.kortty.isolation.IsolationState.SANDBOXED
                || report.requested() == de.kortty.isolation.IsolationLevel.SANDBOX;
        }
        Boolean own = target != null ? target.getStrictTerminalMode() : null;
        if (own == null || (target.isTeamworkConnection() && !own)) {
            return automatic;
        }
        return own;
    }

    /**
     * A local shell tells the pane's working-directory tracker when a submitted {@code cd} may have
     * moved it, so the session snapshot follows. A new session in the pane starts afresh.
     */
    private void trackLocalWorkingDirectory(@Nullable SithTermFxWidget widget, TtyConnector baseConnector) {
        if (widget == null || !(baseConnector instanceof LocalShellTtyConnector local)) {
            return;
        }
        paneWorkingDirectories.forget(widget);
        java.util.function.Supplier<String> liveRead = liveWorkingDirectoryRead(local);
        local.setWorkingDirectoryChangeListener(() -> paneWorkingDirectories.directoryMayHaveChanged(widget, liveRead));
    }

    /**
     * Makes {@link ShellIntegrationTtyConnector} the outermost connector, so it sees exactly what the
     * emulator reads, for the emulations that read OSC the way it expects. The emulation is the one
     * {@link #applyTerminalEmulation} just set, which the widget's next emulator is created with.
     */
    private TtyConnector withShellIntegration(SithTermFxWidget widget, TtyConnector decorated) {
        if (widget == null || !ShellIntegrationTtyConnector.appliesTo(widget.getEmulationType())) {
            return decorated;
        }
        return new ShellIntegrationTtyConnector(decorated, event -> onShellIntegrationEvent(widget, event));
    }

    /**
     * Receives a pane's OSC 133/9/777/52 events on its emulator thread, at the point of the output
     * where they stood: the OSC 133 marks, the notifications programs ask for (OSC 9/777) and their
     * clipboard writes (OSC 52) go to {@link #shellIntegration}.
     */
    private void onShellIntegrationEvent(SithTermFxWidget widget, ShellIntegrationEvent event) {
        if (logger.isTraceEnabled()) {
            logger.trace("Shell integration event in pane {}: {}", System.identityHashCode(widget), event.summary());
        }
        shellIntegration.onEvent(widget, event);
    }

    /** {@code GlobalSettings.shellIntegrationEnabled}; on when the settings cannot be read, as by default. */
    private static boolean isShellIntegrationEnabled() {
        try {
            var gsm = KorTTYApplication.getInstance().getGlobalSettingsManager();
            var gs = gsm != null ? gsm.getSettings() : null;
            return gs == null || gs.isShellIntegrationEnabled();
        } catch (Exception e) {
            return true;
        }
    }

    /**
     * A widget keeps its emulator across a reconnect, and with it the bracketed-paste flag the old
     * session's program set; a terminal paste would then be bracketed for a program that may not
     * handle it. So a new session on the widget starts unbracketed until its program enables the
     * mode. A rebind to the same connector, as after a Mosh network interruption, continues the same
     * session and keeps the flag.
     */
    private void resetBracketedPasteModeForNewSession(SithTermFxWidget widget, TtyConnector baseConnector) {
        if (widget instanceof KorttyTermWidget korttyWidget
                && startsNewTerminalSession(unwrapTerminalEffectConnector(widget.getTtyConnector()), baseConnector)) {
            korttyWidget.resetBracketedPasteMode();
        }
    }

    /**
     * Whether binding {@code next} gives the pane a new session rather than continuing the one on
     * {@code bound}; both are base connectors, without korTTY's wrappers.
     */
    static boolean startsNewTerminalSession(TtyConnector bound, TtyConnector next) {
        return bound != next;
    }

    /**
     * The base connector of a pane, with every wrapper korTTY puts around it taken off, in whatever
     * order they are stacked: {@link ShellIntegrationTtyConnector}, the colour filter and the
     * terminal effects' wrappers. Per-pane state is keyed by this connector, never by a wrapper: a
     * Mosh recovery re-decorates a live pane while its emulator still reads the old chain.
     */
    static TtyConnector unwrapTerminalEffectConnector(TtyConnector connector) {
        TtyConnector current = connector;
        while (true) {
            if (current instanceof ShellIntegrationTtyConnector wrapper) {
                current = wrapper.delegate();
                continue;
            }
            if (current instanceof TerminalColorFilteringTtyConnector wrapper) {
                current = wrapper.delegate();
                continue;
            }
            if (current instanceof TerminalEffectConnectorWrapper wrapper) {
                current = wrapper.delegate();
                continue;
            }
            if (current instanceof de.kortty.isolation.StrictEscapeFilterTtyConnector wrapper) {
                current = wrapper.delegate();
                continue;
            }
            return current;
        }
    }

    private void applyTerminalEmulation(SithTermFxWidget widget, TtyConnector connector) {
        if (widget == null || connector == null) {
            return;
        }
        ServerConnection targetConnection = connection;
        if (connector instanceof SshTtyConnector sshConnector) {
            targetConnection = sshConnector.getConnection();
        } else if (connector instanceof Mosh4jTtyConnector moshConnector) {
            targetConnection = moshConnector.getConnection();
        } else if (connector instanceof NativeMoshTtyConnector nativeMoshConnector) {
            targetConnection = nativeMoshConnector.getConnection();
        } else if (connector instanceof SerialTtyConnector serialConnector) {
            targetConnection = serialConnector.getConnection();
        } else if (connector instanceof TelnetTtyConnector telnetConnector) {
            targetConnection = telnetConnector.getConnection();
        }
        widget.setEmulationType(TerminalEmulationSupport.fromConnection(targetConnection));
    }

    private void installAgentShortcutInputInterceptor(SithTermFxWidget widget, TtyConnector connector) {
        if (!(connector instanceof ObservableTtyConnector observableConnector)) {
            return;
        }
        boolean preferRemoteShortcut = false;
        if (observableConnector instanceof SshTtyConnector sshConnector) {
            sshConnector.addDataListener(getTerminalAgentPromptDataListener(sshConnector));
            preferRemoteShortcut = sshConnector.hasShellStartupCommandConfigured();
        }

        TerminalAgentShortcutInputFilterRegistration existing =
            terminalAgentShortcutInputFilters.get(observableConnector);
        if (existing != null && existing.widget() == widget) {
            observableConnector.setInputInterceptor(existing.filter()::filter);
            return;
        }

        boolean shellHandlesRecognizedShortcut = preferRemoteShortcut;
        TerminalAgentShortcutInputFilter inputFilter = new TerminalAgentShortcutInputFilter(
            bufferedCommand -> bufferedCommand != null ? bufferedCommand.trim() : "",
            rawCommand -> shouldLetRemoteShellHandleAgentShortcut(
                shellHandlesRecognizedShortcut,
                rawCommand,
                getTerminalAgentCommandName(),
                isTerminalAgentCommandNameCaseInsensitive()),
            rawCommand -> shouldInterceptFilteredAgentShortcut(widget, rawCommand),
            rawCommand -> dispatchFilteredTerminalAgentShortcut(widget, rawCommand),
            line -> forwardJournalInputLine(widget, observableConnector, line),
            observableConnector.getCharset(),
            () -> clearInputLineSequence(observableConnector));
        terminalAgentShortcutInputFilters.put(
            observableConnector,
            new TerminalAgentShortcutInputFilterRegistration(widget, inputFilter));
        observableConnector.setInputInterceptor(inputFilter::filter);
        logger.debug(
            "Installed terminal AI input interceptor for {} (widgetBound={}, preferRemote={})",
            observableConnector.getClass().getSimpleName(),
            widget != null,
            preferRemoteShortcut);
    }

    private void releaseAgentShortcutInputInterceptor(TtyConnector connector) {
        TtyConnector baseConnector = unwrapTerminalEffectConnector(connector);
        if (!(baseConnector instanceof ObservableTtyConnector observableConnector)) {
            return;
        }
        TerminalAgentShortcutInputFilterRegistration registration =
            terminalAgentShortcutInputFilters.remove(observableConnector);
        if (registration != null) {
            observableConnector.setInputInterceptor(null);
            if (registration.widget() != null) {
                agentShortcutBuffers.remove(registration.widget());
            }
        }
        if (observableConnector instanceof SshTtyConnector sshConnector) {
            ObservableTtyConnector.DataListener promptListener =
                terminalAgentPromptDataListeners.remove(sshConnector);
            if (promptListener != null) {
                sshConnector.removeDataListener(promptListener);
            }
            terminalAgentOscBuffers.remove(sshConnector);
        }
    }

    private void releaseAllAgentShortcutInputInterceptors() {
        for (ObservableTtyConnector connector : List.copyOf(terminalAgentShortcutInputFilters.keySet())) {
            releaseAgentShortcutInputInterceptor(connector);
        }
    }

    private ObservableTtyConnector.DataListener getTerminalAgentPromptDataListener(SshTtyConnector connector) {
        return terminalAgentPromptDataListeners.computeIfAbsent(
            connector,
            sourceConnector -> data -> recordAgentShortcutPromptSignal(sourceConnector, data));
    }

    private boolean usesTerminalConnector(TtyConnector candidate, TtyConnector expected) {
        return expected != null && unwrapTerminalEffectConnector(candidate) == expected;
    }

    private boolean shouldPreferRemoteAgentShortcut(TtyConnector connector) {
        TtyConnector baseConnector = unwrapTerminalEffectConnector(connector);
        return baseConnector instanceof SshTtyConnector sshConnector
            && sshConnector.hasShellStartupCommandConfigured();
    }

    /**
     * Uploads dropped files and folders into the pane's tracked remote directory over one SFTP
     * channel leased from the terminal's session ({@link TerminalSftpLease}), closed when the copy
     * ends, fails or is aborted. The local tree is listed on the worker thread without following
     * links into folders ({@link LocalUploadTree}); skipped linked folders are reported.
     */
    private void copyDroppedFilesToServer(SshTtyConnector sshConnector, List<Path> dropped) {
        AtomicBoolean aborted = new AtomicBoolean(false);
        AtomicLong startTime = new AtomicLong(System.currentTimeMillis());
        javafx.scene.control.ProgressBar progressBar = new javafx.scene.control.ProgressBar(0);
        progressBar.setPrefWidth(300);
        progressBar.setProgress(0);
        javafx.scene.control.Label targetLabel = new javafx.scene.control.Label("");
        targetLabel.setStyle("-fx-font-size: 0.8462em; -fx-text-fill: #888888;");
        javafx.scene.control.Label timeLabel = new javafx.scene.control.Label("0s");
        timeLabel.setStyle("-fx-font-size: 0.8462em;");
        javafx.scene.control.Label statusLabel = new javafx.scene.control.Label("");
        javafx.scene.control.Label currentFileLabel = new javafx.scene.control.Label("");
        currentFileLabel.setStyle("-fx-font-size: 0.7692em; -fx-text-fill: #aaaaaa;");
        javafx.scene.control.Label skippedLabel = new javafx.scene.control.Label("");
        skippedLabel.setWrapText(true);
        skippedLabel.setManaged(false);
        skippedLabel.setVisible(false);
        javafx.scene.control.Button abortButton = new javafx.scene.control.Button(I18n.get("terminal.dragDrop.abort"));
        javafx.scene.layout.VBox vbox = new javafx.scene.layout.VBox(8,
            targetLabel, timeLabel, statusLabel, currentFileLabel, skippedLabel, progressBar, abortButton);
        vbox.setPadding(new javafx.geometry.Insets(15));
        javafx.scene.control.Dialog<Void> dialog = new javafx.scene.control.Dialog<>();
        dialog.setTitle(I18n.get("terminal.dragDrop.title"));
        dialog.getDialogPane().setContent(vbox);
        dialog.getDialogPane().getButtonTypes().add(javafx.scene.control.ButtonType.CLOSE);
        dialog.setOnShown(e -> abortButton.requestFocus());
        abortButton.setOnAction(e -> {
            aborted.set(true);
            dialog.close();
        });
        Thread worker = new Thread(() -> {
            LocalUploadTree.Result tree = LocalUploadTree.collect(dropped);
            List<LocalUploadTree.Entry> toUpload = tree.entries();
            int total = toUpload.size();
            int skippedLinks = tree.skippedLinkedFolders().size();
            if (!tree.skippedLinkedFolders().isEmpty()) {
                logger.info("Drag-drop skips {} linked folder(s)", skippedLinks);
            }
            Platform.runLater(() -> {
                statusLabel.setText(I18n.get("terminal.dragDrop.count", 0, total));
                if (skippedLinks > 0) {
                    skippedLabel.setText(I18n.get("terminal.dragDrop.skippedLinks", skippedLinks));
                    skippedLabel.setManaged(true);
                    skippedLabel.setVisible(true);
                }
            });
            if (toUpload.isEmpty()) {
                Platform.runLater(() -> {
                    statusLabel.setText(I18n.get("terminal.dragDrop.done"));
                    progressBar.setProgress(1.0);
                });
                return;
            }
            try (TerminalSftpLease lease = TerminalSftpLease.open(sshConnector.getSession())) {
                SftpClient sftp = lease.client();
                String trackedDir = sshConnector.getCurrentRemoteDirectory();
                String sftpStartDir = needsSftpStartDirectory(trackedDir) ? resolveSftpStartDirectory(sftp) : null;
                String remoteTargetDir = resolveDragDropRemoteDirectory(trackedDir, sftpStartDir);
                logger.debug(
                    "Using drag-drop remote directory: {} (tracked={}, sftpStart={})",
                    remoteTargetDir,
                    trackedDir,
                    sftpStartDir);
                final String remoteHome = remoteTargetDir;
                Platform.runLater(() -> targetLabel.setText(I18n.get("terminal.dragDrop.target", remoteHome)));
                int copied = 0;
                int blocked = 0;
                for (int i = 0; i < toUpload.size() && !aborted.get(); i++) {
                    LocalUploadTree.Entry entry = toUpload.get(i);
                    String fullRemote = appendRemotePath(remoteHome, entry.remoteRelative());
                    final String fileName = entry.remoteRelative();
                    Platform.runLater(() -> {
                        long elapsed = (System.currentTimeMillis() - startTime.get()) / 1000;
                        timeLabel.setText(elapsed + "s");
                    });
                    try {
                        uploadOne(sftp, entry, fullRemote);
                    } catch (ScanBlockedException e) {
                        if (e.infected() && VirusGuard.abortBatch()) {
                            throw e;
                        }
                        blocked++;
                        continue;
                    }
                    if (aborted.get()) break;
                    copied++;
                    final int done = copied;
                    Platform.runLater(() -> {
                        statusLabel.setText(I18n.get("terminal.dragDrop.count", done, total));
                        currentFileLabel.setText(fileName);
                        progressBar.setProgress((double) done / total);
                    });
                }
                if (!aborted.get() && blocked > 0) {
                    int refused = blocked;
                    Platform.runLater(() -> statusLabel.setText(I18n.get("antivirus.blockedCount", refused)));
                } else if (!aborted.get()) {
                    Platform.runLater(() -> {
                        statusLabel.setText(I18n.get("terminal.dragDrop.done"));
                        progressBar.setProgress(1.0);
                        if (skippedLinks == 0) {
                            // Leave the dialog open when it reports skipped folders, so the note can be read.
                            javafx.animation.PauseTransition pause = new javafx.animation.PauseTransition(javafx.util.Duration.seconds(1.2));
                            pause.setOnFinished(e -> dialog.close());
                            pause.play();
                        }
                    });
                }
            } catch (Exception ex) {
                logger.warn("Drag-drop copy failed", ex);
                String msg = ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName();
                Platform.runLater(() -> {
                    statusLabel.setText(I18n.get("terminal.dragDrop.error", msg));
                });
            }
        }, "TerminalDragDrop");
        worker.setDaemon(true);
        worker.start();
        dialog.show();
    }

    private void uploadOne(SftpClient sftp, LocalUploadTree.Entry entry, String fullRemotePath) throws java.io.IOException {
        if (entry.directory()) {
            mkdirsRemote(sftp, fullRemotePath);
            return;
        }
        mkdirsRemote(sftp, parentRemotePath(fullRemotePath));
        try (var source = VirusGuard.prepare(ScanAction.UPLOAD, entry.local());
             InputStream in = Files.newInputStream(source.path());
             OutputStream out = sftp.write(fullRemotePath, java.util.EnumSet.of(
                 SftpClient.OpenMode.Write, SftpClient.OpenMode.Create, SftpClient.OpenMode.Truncate))) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
        }
    }

    static String appendRemotePath(String basePath, String relativePath) {
        return de.kortty.core.RemotePathSupport.appendRemotePath(basePath, relativePath);
    }

    private String resolveSftpStartDirectory(SftpClient sftp) {
        return de.kortty.core.RemotePathSupport.sftpStartDirectory(sftp);
    }

    private static boolean needsSftpStartDirectory(String trackedDirectory) {
        return de.kortty.core.RemotePathSupport.needsSftpStartDirectory(trackedDirectory);
    }

    static String resolveDragDropRemoteDirectory(String trackedDirectory, String sftpStartDirectory) {
        return de.kortty.core.RemotePathSupport.resolveTargetDirectory(trackedDirectory, sftpStartDirectory);
    }

    static String parentRemotePath(String remotePath) {
        return de.kortty.core.RemotePathSupport.parentRemotePath(remotePath);
    }

    private void mkdirsRemote(SftpClient sftp, String remoteDirectory) throws IOException {
        de.kortty.core.RemotePathSupport.mkdirs(sftp, remoteDirectory);
    }
    
    /**
     * Updates the font rendering for all terminal widgets when font size changes.
     */
    private void updateAllTerminalFonts() {
        if (splitPane == null) return;

        Platform.runLater(() -> {
            for (SithTermFxWidget widget : splitPane.getAllWidgets()) {
                reinitPaneFont(widget);
            }
        });
    }

    /**
     * Re-reads the font from a single pane's settings provider and re-renders it. Must run on the FX
     * thread. Used both by {@link #updateAllTerminalFonts()} and the per-pane effect appearance path.
     */
    private void reinitPaneFont(SithTermFxWidget widget) {
        if (widget == null || widget.getTerminalPanel() == null) return;
        if (quickSelect != null) {
            // The cells move under quick select's labels.
            quickSelect.cancel();
        }
        try {
            widget.getTerminalPanel().requestFontResize();
        } catch (Exception e) {
            logger.warn("Failed to update font for terminal widget: {}", e.getMessage());
        }
    }
    
    /**
     * Sets the callback for requesting new connections (for "Split with new connection" feature).
     */
    public void setNewConnectionCallback(NewConnectionCallback callback) {
        this.newConnectionCallback = callback;
    }
    
    /**
     * Creates a new TtyConnector for a split terminal.
     * Each split gets its own independent session: NEW_CONNECTION to a connection the user picks,
     * SAME_SERVER_NEW_SHELL to the server of the pane being split, which for a pane opened with
     * "new connection" is that pane's server rather than the tab's.
     * For the initial terminal (request == null), returns null - connection is made later via connect().
     */
    private @Nullable TtyConnector createSplitConnector(@Nullable SplitRequest request) {
        // Initial terminal: return null, will be connected later via connect()
        if (request == null) {
            return null;
        }

        // NEW_CONNECTION asks the user for a new connection; SAME_SERVER_NEW_SHELL
        // opens a new session to the server of the pane being split.
        TtyConnector connector;
        if (request.getSplitMode() == SplitRequest.SplitMode.NEW_CONNECTION) {
            connector = createNewConnectionForSplit();
        } else {
            // The new pane inherits the parent's origin: null (the tab's) records nothing, so it
            // follows the tab like its parent.
            PaneOrigin inherited = paneOrigins.recorded(request.getParentWidget());
            connector = createSameServerConnection(PaneOrigin.resolve(inherited, tabOrigin()));
            if (connector != null) {
                paneOrigins.expect(connector, inherited);
            }
        }
        if (connector != null) {
            de.kortty.telemetry.Telemetry.track(de.kortty.telemetry.TelemetryEvents.TERMINAL_SPLIT_CREATED, Map.of(
                "mode", request.getSplitMode().name().toLowerCase(Locale.ROOT),
                "split_count", (splitPane != null ? splitPane.getWidgetCount() : 0) + 1));
        }
        return connector;
    }

    /**
     * The origin of every pane without one of its own: the tab's connection, password and temporary
     * key as they are now.
     */
    private PaneOrigin tabOrigin() {
        return new PaneOrigin(connection, password, temporarySSHKey);
    }

    private TtyConnector createConnectorForConnection(ServerConnection targetConnection, String targetPassword) {
        TtyConnector connector;
        if (targetConnection.getProtocol() == ConnectionProtocol.MOSH) {
            de.kortty.isolation.IsolationRequest moshIsolation = isolationRequestForPane(targetConnection);
            if (moshIsolation.level() != de.kortty.isolation.IsolationLevel.NONE
                    && !de.kortty.core.worker.SessionWorkerProcess.available()
                    && NativeMoshTtyConnector.isNativeMoshAvailable()) {
                // The built-in client runs inside korTTY and cannot be isolated yet; the native
                // mosh-client can, so it stands in for this session.
                logger.info("{}:{} asks for {} isolation: running it with the native mosh-client",
                    targetConnection.getHost(), targetConnection.getPort(), moshIsolation.level().id());
                NativeMoshTtyConnector standIn = new NativeMoshTtyConnector(targetConnection, targetPassword);
                de.kortty.KorTTYApplication app = de.kortty.KorTTYApplication.getInstance();
                if (app != null && app.getSSHKeyManager() != null) {
                    standIn.setSSHKeyManager(app.getSSHKeyManager(), app.getMasterPasswordManager().getMasterPassword());
                }
                standIn.setAccessReasonMemory(accessReasonMemory);
                standIn.runAsIsolatedStandInForBuiltInMosh();
                standIn.setIsolationRequest(moshIsolation);
                return standIn;
            }
            if (Mosh4jTtyConnector.isReleaseSupported()) {
                Mosh4jTtyConnector mosh4jConnector = new Mosh4jTtyConnector(targetConnection, targetPassword);
                de.kortty.KorTTYApplication app = de.kortty.KorTTYApplication.getInstance();
                if (app != null && app.getSSHKeyManager() != null) {
                    mosh4jConnector.setSSHKeyManager(
                            app.getSSHKeyManager(),
                            app.getMasterPasswordManager().getMasterPassword()
                    );
                }
                mosh4jConnector.setAccessReasonMemory(accessReasonMemory);
                mosh4jConnector.setIsolationRequest(moshIsolation);
                connector = mosh4jConnector;
                return connector;
            }
            throw new IllegalStateException(
                    I18n.get("mosh.mosh4j.releaseUnavailable", de.kortty.core.Mosh4jTtyConnector.getMosh4jVersion()));
        } else if (targetConnection.getProtocol() == ConnectionProtocol.MOSH_CLIENT) {
            if (!NativeMoshTtyConnector.isNativeMoshAvailable()) {
                throw new IllegalStateException(I18n.get("mosh.native.binaryMissingInstallHint"));
            }
            NativeMoshTtyConnector nativeMosh = new NativeMoshTtyConnector(targetConnection, targetPassword);
            de.kortty.KorTTYApplication app = de.kortty.KorTTYApplication.getInstance();
            if (app != null && app.getSSHKeyManager() != null) {
                nativeMosh.setSSHKeyManager(
                        app.getSSHKeyManager(),
                        app.getMasterPasswordManager().getMasterPassword()
                );
            }
            nativeMosh.setAccessReasonMemory(accessReasonMemory);
            nativeMosh.setIsolationRequest(isolationRequestForPane(targetConnection));
            connector = nativeMosh;
        } else if (targetConnection.getProtocol() == ConnectionProtocol.LOCAL_SHELL) {
            LocalShellTtyConnector localShell = new LocalShellTtyConnector(targetConnection);
            localShell.setIsolationRequest(isolationRequestForPane(targetConnection));
            connector = localShell;
        } else if (targetConnection.getProtocol() == ConnectionProtocol.SERIAL) {
            // Runs in korTTY's own process: the isolation check still refuses the session when the
            // organization demands more than that (IsolationSettings caps SERIAL at NONE).
            isolationRequestForPane(targetConnection);
            connector = new SerialTtyConnector(targetConnection);
        } else if (targetConnection.isTelnet()) {
            isolationRequestForPane(targetConnection);
            connector = new TelnetTtyConnector(targetConnection);
        } else {
            de.kortty.isolation.IsolationRequest sshIsolation = isolationRequestForPane(targetConnection);
            de.kortty.KorTTYApplication app = de.kortty.KorTTYApplication.getInstance();
            SshTtyConnector sshConnector = sshConnectorWithVault(targetConnection, targetPassword,
                    app != null ? app.getSSHKeyManager() : null, masterPasswordOf(app));
            sshConnector.setAccessReasonMemory(accessReasonMemory);
            // The user opened this tab and sees its dialogs, so a changed host key may be reviewed
            // and replaced here; background connections keep the plain warning.
            sshConnector.setHostKeyReplacePolicy(de.kortty.core.SshHostKeyTrustManager.ReplacePolicy.INTERACTIVE);
            sshConnector.setIsolationRequest(sshIsolation);
            connector = sshConnector;
        }
        return connector;
    }

    /**
     * The isolation a session of {@code target} asks for: its own level, its folder's or Settings', with the
     * organization's minimum on top, limited to what this version can give a session of its protocol.
     *
     * @throws IllegalStateException when the organization demands more isolation than the protocol can get,
     *     so the session is not opened at all
     */
    static de.kortty.isolation.IsolationRequest isolationRequestFor(ServerConnection target) {
        return isolationRequestFor(target, null);
    }

    /** {@link #isolationRequestFor(ServerConnection)} for a session opened with {@code requested} (or null). */
    static de.kortty.isolation.IsolationRequest isolationRequestFor(ServerConnection target,
            @Nullable de.kortty.isolation.IsolationLevel requested) {
        de.kortty.isolation.IsolationLevel floor;
        try {
            floor = de.kortty.policy.PolicyManager.effective().isolationFloor();
        } catch (RuntimeException e) {
            floor = null;
        }
        return isolationRequestFor(readOrNull(TerminalView::readGlobalSettings), target, floor, requested);
    }

    /** {@link #isolationRequestFor(ServerConnection)} from its parts; for tests. */
    static de.kortty.isolation.IsolationRequest isolationRequestFor(@Nullable GlobalSettings global,
            ServerConnection target, @Nullable de.kortty.isolation.IsolationLevel floor) {
        return isolationRequestFor(global, target, floor, null);
    }

    /** {@link #isolationRequestFor(ServerConnection, de.kortty.isolation.IsolationLevel)} from its parts; for tests. */
    static de.kortty.isolation.IsolationRequest isolationRequestFor(@Nullable GlobalSettings global,
            ServerConnection target, @Nullable de.kortty.isolation.IsolationLevel floor,
            @Nullable de.kortty.isolation.IsolationLevel requested) {
        if (target == null) {
            return de.kortty.isolation.IsolationRequest.NONE;
        }
        de.kortty.isolation.IsolationSettings.Resolution resolution =
            de.kortty.isolation.IsolationSettings.resolve(global, target, floor, requested);
        boolean workers = de.kortty.core.worker.SessionWorkerProcess.available();
        // Only asked for a built-in Mosh connection that wants isolation: it starts a process.
        boolean nativeMosh = target.getProtocol() == ConnectionProtocol.MOSH && !workers
            && resolution.level() != de.kortty.isolation.IsolationLevel.NONE
            && NativeMoshTtyConnector.isNativeMoshAvailable();
        de.kortty.isolation.IsolationLevel supported = de.kortty.isolation.IsolationSettings.strongestSupported(
            target.getProtocol(), workers, workers, nativeMosh);
        if (resolution.level().ordinal() <= supported.ordinal()) {
            return de.kortty.isolation.IsolationRequest.of(resolution, floor);
        }
        if (floor != null && floor.ordinal() > supported.ordinal()) {
            throw new IllegalStateException(I18n.get("isolation.error.protocolUnsupported",
                I18n.get("isolation.level." + floor.id())));
        }
        // Host and port only, never the display name: see the CodeQL note in SshTtyConnector.connect.
        logger.info("{}:{} asks for {} isolation, which its protocol {} cannot get yet; running with {}",
            target.getHost(), target.getPort(), resolution.level().id(), target.getProtocol(), supported.id());
        return new de.kortty.isolation.IsolationRequest(supported, floor);
    }

    /**
     * Builds the SSH terminal connector for {@code target} and hands it the vault, whatever the
     * target's own authentication: a jump server's stored password is decrypted with the master
     * password, so a password or keyboard-interactive target needs it as much as a key-based one.
     * Only a {@code PUBLIC_KEY} target keeps the key manager. A new connector is built for every
     * attempt, so a reconnect after unlocking the vault picks the master password up.
     */
    static SshTtyConnector sshConnectorWithVault(
            ServerConnection target,
            String password,
            de.kortty.core.SSHKeyManager keyManager,
            char[] masterPassword) {
        SshTtyConnector connector = new SshTtyConnector(target, password);
        connector.configureVault(keyManager, masterPassword);
        return connector;
    }

    /** The open vault's master password, or {@code null} while it is locked or not set up. */
    private static char[] masterPasswordOf(de.kortty.KorTTYApplication app) {
        if (app == null || app.getMasterPasswordManager() == null) {
            return null;
        }
        return app.getMasterPasswordManager().getMasterPassword();
    }

    private boolean connectConnector(TtyConnector connector) throws Exception {
        boolean connected;
        if (connector instanceof Mosh4jTtyConnector mosh4jConnector) {
            connected = mosh4jConnector.connect();
        } else if (connector instanceof NativeMoshTtyConnector nativeMoshConnector) {
            connected = nativeMoshConnector.connect();
        } else if (connector instanceof LocalShellTtyConnector localShellConnector) {
            connected = localShellConnector.connect();
        } else if (connector instanceof SerialTtyConnector serialConnector) {
            connected = serialConnector.connect();
        } else if (connector instanceof TelnetTtyConnector telnetConnector) {
            connected = telnetConnector.connect();
        } else if (connector instanceof SshTtyConnector sshConnector) {
            connected = sshConnector.connect();
        } else {
            throw new IllegalStateException("Unsupported connector type: " + connector.getClass().getName());
        }
        if (connected) {
            reportTerminalConnected(connector);
        }
        return connected;
    }

    private void setConnectorDisconnectListener(TtyConnector connector, DisconnectListener listener) {
        DisconnectListener powerAwareListener = (reason, wasError) -> {
            releaseAgentShortcutInputInterceptor(connector);
            reportTerminalDisconnected(connector);
            listener.onDisconnect(reason, wasError);
        };
        if (connector instanceof Mosh4jTtyConnector mosh4jConnector) {
            mosh4jConnector.setDisconnectListener(powerAwareListener);
            mosh4jConnector.setOnRecoveredCallback(() ->
                    Platform.runLater(this::requestTerminalFocusAfterRecovery));
            mosh4jConnector.setOnInterruptedCallback(() ->
                    Platform.runLater(() -> {
                        if (onMoshInterruptedCallback != null) {
                            onMoshInterruptedCallback.run();
                        }
                    }));
            return;
        }
        if (connector instanceof NativeMoshTtyConnector nativeMoshConnector) {
            nativeMoshConnector.setDisconnectListener(powerAwareListener);
            return;
        }
        if (connector instanceof LocalShellTtyConnector localShellConnector) {
            localShellConnector.setDisconnectListener(powerAwareListener);
            return;
        }
        if (connector instanceof ObservableTtyConnector observable) {
            observable.setDisconnectListener(powerAwareListener);
        }
    }

    /**
     * Reports a connector that has just connected, to power management and to the live
     * {@link ActiveConnectionRegistry} behind the JMX MBean (which ignores local shells). Paired
     * with {@link #reportTerminalDisconnected}; both are idempotent per connector.
     */
    private void reportTerminalConnected(TtyConnector connector) {
        firePaneSessionChanged();
        ActiveConnectionRegistry.shared().terminalConnected(connector);
        var app = KorTTYApplication.getInstance();
        if (app != null && app.getPowerManagementCoordinator() != null) {
            app.getPowerManagementCoordinator().terminalConnected(connector);
        }
    }

    private void reportTerminalDisconnected(TtyConnector connector) {
        Consumer<ObservableTtyConnector> listener = onAgentConnectorDisconnected;
        if (listener != null && connector instanceof ObservableTtyConnector agentConnector) {
            listener.accept(agentConnector);
        }
        firePaneSessionChanged();
        ActiveConnectionRegistry.shared().terminalDisconnected(connector);
        var app = KorTTYApplication.getInstance();
        if (app != null && app.getPowerManagementCoordinator() != null) {
            app.getPowerManagementCoordinator().terminalDisconnected(connector);
        }
    }

    private void reportTerminalActivity() {
        var app = KorTTYApplication.getInstance();
        if (app != null && app.getPowerManagementCoordinator() != null) {
            app.getPowerManagementCoordinator().recordTerminalActivity();
        }
    }

    /**
     * Called after mosh recovers from a network interruption. Re-applies the connector to the
     * terminal widget(s) that use it so the write path is re-bound (Ctrl+C and other keys work again).
     */
    private void requestTerminalFocusAfterRecovery() {
        if (ttyConnector == null) {
            return;
        }
        // Re-set connector on the focused widget if it uses this connector (e.g. single tab or focused split).
        SithTermFxWidget focused = splitPane != null ? splitPane.getFocusedWidget() : terminalWidget;
        if (focused != null && usesTerminalConnector(focused.getTtyConnector(), ttyConnector)) {
            focused.setTtyConnector(decorateTerminalConnector(focused, ttyConnector));
            getPrimaryKeyEventTarget(focused).requestFocus();
            return;
        }
        // If there are multiple widgets (splits), re-apply to any widget that uses this connector.
        if (splitPane != null) {
            for (SithTermFxWidget w : splitPane.getAllWidgets()) {
                if (usesTerminalConnector(w.getTtyConnector(), ttyConnector)) {
                    w.setTtyConnector(decorateTerminalConnector(w, ttyConnector));
                }
            }
            if (focused != null) {
                getPrimaryKeyEventTarget(focused).requestFocus();
            }
        }
    }
    
    /**
     * Creates a new connection to the server of the pane being split (for same-server splits):
     * {@code origin} is that pane's, which is the tab's unless the pane was split to another server.
     * Runs connect() in a background thread so the JavaFX thread stays responsive for
     * keyboard-interactive auth dialogs (e.g. CyberArk "reason for operation").
     * Ensures Stage/Label/ProgressIndicator and showAndWait() run on the FX Application Thread.
     */
    private @Nullable TtyConnector createSameServerConnection(PaneOrigin origin) {
        if (Platform.isFxApplicationThread()) {
            return doCreateSameServerConnection(origin);
        }
        final TtyConnector[] result = new TtyConnector[1];
        try {
            java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
            Platform.runLater(() -> {
                result[0] = doCreateSameServerConnection(origin);
                latch.countDown();
            });
            latch.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
        return result[0];
    }
    
    /**
     * Must be called on the JavaFX Application Thread. Creates UI (Stage, progress dialog),
     * starts connect() in a background thread, shows the dialog and waits for completion.
     */
    private @Nullable TtyConnector doCreateSameServerConnection(PaneOrigin origin) {
        ServerConnection target = origin.connection();
        de.kortty.model.TemporarySSHKey targetKey = origin.temporaryKey();
        try {
            logger.info("Creating new SSH connection for split to {}@{}:{}",
                    target.getUsername(), target.getHost(), target.getPort());

            // Enterprise server policy. The pane passed it when it opened, but the connection
            // editor changes a saved connection in place, so the host or jump server this pane now
            // points at may have been edited to a blocked one since.
            java.util.Optional<String> blocked = SplitConnectionPolicy.blockedTarget(target);
            if (blocked.isPresent()) {
                de.kortty.policy.PolicyUiSupport.showBlockedServerDialog(blocked.get());
                return null;
            }

            // Check if using temporary SSH key and if it's still valid
            if (targetKey != null) {
                if (!targetKey.isValid()) {
                    logger.error("Temporary SSH key has expired - cannot create split connection");
                    javafx.scene.control.Alert alert = new javafx.scene.control.Alert(
                        javafx.scene.control.Alert.AlertType.ERROR);
                    alert.setTitle(I18n.get("error.title"));
                    alert.setHeaderText(I18n.get("sftp.tempKeyExpired"));
                    alert.setContentText(I18n.get("split.tempKeyExpiredMessage"));
                    alert.showAndWait();
                    return null;
                }
                logger.debug("Using temporary SSH key for split (valid for {} more seconds)",
                    targetKey.getRemainingSeconds());
            }

            TtyConnector newConnector = createConnectorForConnection(target, origin.password());
            
            // Run connect() in background thread so JavaFX can show keyboard-interactive dialogs
            AtomicReference<Boolean> connectSuccess = new AtomicReference<>(false);
            java.util.concurrent.CountDownLatch done = new java.util.concurrent.CountDownLatch(1);
            Stage connectingStage = new Stage(StageStyle.UTILITY);
            connectingStage.initModality(Modality.APPLICATION_MODAL);
            connectingStage.setTitle(I18n.get("split.connecting"));
            javafx.scene.control.Label label = new javafx.scene.control.Label(I18n.get("split.connecting"));
            ProgressIndicator progress = new ProgressIndicator(-1);
            VBox root = new VBox(15, progress, label);
            root.setStyle("-fx-padding: 20; -fx-alignment: center;");
            Scene scene = new Scene(root);
            AppDesignStyleSupport.applyToScene(scene);
            connectingStage.setScene(scene);
            connectingStage.setResizable(false);
            connectingStage.setOnCloseRequest(event -> {
                if (done.getCount() > 0) {
                    event.consume();
                }
            });
            
            Thread connectThread = new Thread(() -> {
                try {
                    boolean ok = connectConnector(newConnector);
                    connectSuccess.set(ok);
                } catch (Throwable t) {
                    logger.error("Split connect error: {}", t.getMessage(), t);
                    connectSuccess.set(false);
                } finally {
                    done.countDown();
                    Platform.runLater(() -> connectingStage.close());
                }
            }, "SSH-Split-Connect");
            connectThread.setDaemon(true);
            connectThread.start();
            
            connectingStage.showAndWait();
            try {
                done.await(2, TimeUnit.MINUTES);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return null;
            }
            
            if (!Boolean.TRUE.equals(connectSuccess.get())) {
                logger.error("Failed to connect split SSH session");
                return null;
            }
            return newConnector;
        } catch (Exception e) {
            logger.error("Failed to create split SSH connection: {}", e.getMessage(), e);
            javafx.scene.control.Alert alert = new javafx.scene.control.Alert(
                javafx.scene.control.Alert.AlertType.ERROR);
            alert.setTitle(I18n.get("error.title"));
            alert.setHeaderText(I18n.get("split.connectionFailed"));
            alert.setContentText(e.getMessage());
            alert.showAndWait();
            return null;
        }
    }
    
    /**
     * Sets the temporary SSH key for this terminal view.
     * Used for split connections that need to reuse the same temporary key.
     */
    public void setTemporarySSHKey(de.kortty.model.TemporarySSHKey temporarySSHKey) {
        this.temporarySSHKey = temporarySSHKey;
    }
    
    /**
     * Gets the temporary SSH key if this terminal was connected with one.
     */
    public de.kortty.model.TemporarySSHKey getTemporarySSHKey() {
        return temporarySSHKey;
    }
    
    /**
     * Creates a new SSH connection to a different server (via QuickConnect dialog).
     */
    private @Nullable TtyConnector createNewConnectionForSplit() {
        if (newConnectionCallback == null) {
            logger.warn("No new connection callback set - cannot create new connection for split");
            return null;
        }
        
        // Call the callback on JavaFX thread and wait for result
        final TtyConnector[] result = new TtyConnector[1];
        if (Platform.isFxApplicationThread()) {
            result[0] = doCreateNewConnectionForSplit();
        } else {
            try {
                java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
                Platform.runLater(() -> {
                    result[0] = doCreateNewConnectionForSplit();
                    latch.countDown();
                });
                latch.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return null;
            }
        }
        return result[0];
    }
    
    private @Nullable TtyConnector doCreateNewConnectionForSplit() {
        ConnectionResult connResult = newConnectionCallback.requestNewConnection();
        if (connResult == null) {
            logger.info("User cancelled new connection for split");
            return null;
        }

        TtyConnector newConnector = null;
        try {
            logger.info("Creating new SSH connection for split to {}@{}:{}",
                    connResult.connection.getUsername(),
                    connResult.connection.getHost(),
                    connResult.connection.getPort());

            newConnector = createConnectorForConnection(connResult.connection, connResult.password);

            // Host-key confirmation and keyboard-interactive authentication both need a responsive
            // FX thread. Run the network handshake in a worker and keep processing FX events via the
            // nested progress-dialog event loop, just like the same-server split path above.
            AtomicReference<Boolean> connectSuccess = new AtomicReference<>(false);
            AtomicReference<Throwable> connectFailure = new AtomicReference<>();
            java.util.concurrent.CountDownLatch done = new java.util.concurrent.CountDownLatch(1);
            Stage connectingStage = new Stage(StageStyle.UTILITY);
            connectingStage.initModality(Modality.APPLICATION_MODAL);
            connectingStage.setTitle(I18n.get("split.connecting"));
            javafx.scene.control.Label label = new javafx.scene.control.Label(I18n.get("split.connecting"));
            ProgressIndicator progress = new ProgressIndicator(-1);
            VBox root = new VBox(15, progress, label);
            root.setStyle("-fx-padding: 20; -fx-alignment: center;");
            Scene scene = new Scene(root);
            AppDesignStyleSupport.applyToScene(scene);
            connectingStage.setScene(scene);
            connectingStage.setResizable(false);
            connectingStage.setOnCloseRequest(event -> {
                if (done.getCount() > 0) {
                    event.consume();
                }
            });

            TtyConnector connectorToConnect = newConnector;
            Thread connectThread = new Thread(() -> {
                try {
                    connectSuccess.set(connectConnector(connectorToConnect));
                } catch (Throwable failure) {
                    connectFailure.set(failure);
                    logger.error("Split new-connection error: {}", failure.getMessage(), failure);
                } finally {
                    done.countDown();
                    Platform.runLater(connectingStage::close);
                }
            }, "SSH-Split-New-Connection");
            connectThread.setDaemon(true);
            connectThread.start();

            connectingStage.showAndWait();
            Throwable failure = connectFailure.get();
            if (failure != null) {
                if (failure instanceof Exception exception) {
                    throw exception;
                }
                throw new RuntimeException(failure);
            }

            boolean connected = Boolean.TRUE.equals(connectSuccess.get());
            if (!connected) {
                logger.warn("Split new-connection failed for {}@{}:{}",
                        connResult.connection.getUsername(),
                        connResult.connection.getHost(),
                        connResult.connection.getPort());
                showSplitConnectionErrorDialog(
                        connResult,
                        I18n.get("split.connectionNoDetails"));
                try {
                    newConnector.close();
                } catch (Exception ignored) {
                }
                return null;
            }
            // The new pane runs this connection, not the tab's: a same-server split of it opens here.
            paneOrigins.expect(newConnector,
                    new PaneOrigin(connResult.connection, connResult.password, connResult.temporarySSHKey));
            return newConnector;
        } catch (Exception e) {
            logger.error("Failed to create new connection for split: {}", e.getMessage(), e);
            if (newConnector != null) {
                try {
                    newConnector.close();
                } catch (Exception closeError) {
                    logger.debug("Failed to close split new-connection connector after error: {}", closeError.getMessage());
                }
            }
            String errorDetail = e.getMessage();
            if (errorDetail == null || errorDetail.isBlank()) {
                errorDetail = e.getClass().getSimpleName();
            }
            showSplitConnectionErrorDialog(connResult, errorDetail);
            return null;
        }
    }

    private void showSplitConnectionErrorDialog(ConnectionResult connResult, String detail) {
        String identity = connResult.connection.getUsername() + "@"
                + connResult.connection.getHost() + ":"
                + connResult.connection.getPort();
        javafx.scene.control.Alert alert = new javafx.scene.control.Alert(
                javafx.scene.control.Alert.AlertType.ERROR);
        alert.setTitle(I18n.get("error.title"));
        alert.setHeaderText(I18n.get("split.connectionFailed"));
        alert.setContentText(I18n.get("split.connectionFailedWithDetails", identity, detail));
        alert.showAndWait();
    }
    
    /**
     * Sets up event handlers for a terminal widget (used for each widget in split).
     */
    private void applyThemeAtRuntime(Theme theme) {
        if (theme == null || settings == null) return;
        // Session-only and tab-local: only the tab's own settings copy changes. The connection's
        // settings are shared with the stored connection (copyForAuth) and must stay untouched.
        runtimeThemeOverride.select(theme, settings, isThemeFontApplyEnabled());
        if (splitPane != null) {
            for (SithTermFxWidget w : splitPane.getAllWidgets()) {
                applyStyleStateColors(w);
                applyCursorShape(w);
                setCursorVisible(w, true);
            }
        }
        applyTerminalAgentActivityTheme(theme);
        updateAllTerminalFonts();
        // Effect panes keep their own appearance override automatically (applyStyleStateColors /
        // getTerminalFont resolve per pane), so a theme change never clobbers a pane running an effect.
    }

    /** The appearance override active on a pane (from its effect), or null when the pane has none. */
    private PaneAppearanceOverride paneOverride(SithTermFxWidget widget) {
        KorTTYSettingsProvider provider = widget != null ? paneProviders.get(widget) : null;
        return provider != null ? provider.getOverride() : null;
    }

    /** Effective foreground for a pane: its effect override if set, else the shared connection baseline. */
    private String effectiveForeground(SithTermFxWidget widget) {
        PaneAppearanceOverride o = paneOverride(widget);
        return (o != null && o.foregroundColor() != null) ? o.foregroundColor() : settings.getForegroundColor();
    }

    private String effectiveBackground(SithTermFxWidget widget) {
        PaneAppearanceOverride o = paneOverride(widget);
        return (o != null && o.backgroundColor() != null) ? o.backgroundColor() : settings.getBackgroundColor();
    }

    private String effectiveCursorStyle(SithTermFxWidget widget) {
        PaneAppearanceOverride o = paneOverride(widget);
        return (o != null && o.cursorStyle() != null) ? o.cursorStyle() : settings.getCursorStyle();
    }

    private void applyStyleStateColors(SithTermFxWidget widget) {
        if (widget == null || settings == null) return;
        var terminal = widget.getTerminal();
        if (!(terminal instanceof SithTerminal sithTerminal)) return;
        var styleState = sithTerminal.getStyleState();
        String fgWeb = effectiveForeground(widget);
        String bgWeb = effectiveBackground(widget);
        Color fg;
        Color bg;
        try {
            fg = Color.web(fgWeb);
        } catch (IllegalArgumentException e) {
            logger.warn("Invalid foreground color '{}', using white", fgWeb, e);
            fg = Color.WHITE;
        }
        try {
            bg = Color.web(bgWeb);
        } catch (IllegalArgumentException e) {
            logger.warn("Invalid background color '{}', using black", bgWeb, e);
            bg = Color.BLACK;
        }
        TerminalColor fgTc = TerminalColor.rgb(
                (int) (fg.getRed() * 255),
                (int) (fg.getGreen() * 255),
                (int) (fg.getBlue() * 255));
        // The default background carries the transparency alpha so plain cells match the translucent
        // window background painted by doRepaint (which keeps the terminal see-through uniformly).
        int bgAlpha = alphaForTransparencyPercent(backgroundTransparencyPercent);
        int bgR = (int) (bg.getRed() * 255);
        int bgG = (int) (bg.getGreen() * 255);
        int bgB = (int) (bg.getBlue() * 255);
        TerminalColor bgTc = bgAlpha >= 255
                ? TerminalColor.rgb(bgR, bgG, bgB)
                : TerminalColor.rgba(bgR, bgG, bgB, bgAlpha);
        TextStyle newStyle = new TextStyle(fgTc, bgTc);
        styleState.setDefaultStyle(newStyle);
        styleState.reset();
        applyScrollBarBackground(widget, bgR, bgG, bgB, bgAlpha);
        applySplitDividerColor();
        Platform.runLater(() -> widget.getTerminalPanel().repaint());
    }

    /**
     * Paints the pane's scroll bar with the terminal background at the same alpha as the cells, so
     * in a see-through window it is exactly as translucent as the user set (never fully clear) and
     * otherwise opaque. Inline styles win over the theme's scroll-bar rules, which some designs
     * leave transparent. The track is a skin child, so it is styled once the skin exists.
     */
    private void applyScrollBarBackground(SithTermFxWidget widget, int r, int g, int b, int alpha) {
        if (widget.getTerminalPanel() == null) {
            return;
        }
        ScrollBar scrollBar = widget.getTerminalPanel().getScrollBar();
        if (scrollBar == null) {
            return;
        }
        String barStyle = terminalScrollBarStyle(r, g, b, alpha);
        String trackStyle = "-fx-background-color: " + terminalTrackColor(r, g, b, alpha) + ";";
        Runnable apply = () -> {
            scrollBar.setStyle(barStyle);
            javafx.scene.Node track = scrollBar.lookup(".track");
            if (track != null) {
                track.setStyle(trackStyle + " -fx-background-radius: 0.35em;");
            }
        };
        apply.run();
        if (scrollBar.getSkin() == null) {
            scrollBar.skinProperty().addListener((obs, o, n) -> {
                if (n != null) {
                    Platform.runLater(apply);
                }
            });
        }
    }

    /**
     * The inline style of a pane's scroll bar: the terminal background at the cells' alpha, and
     * always full opacity. The AtlantaFX designs dim every {@code .scroll-bar} to half opacity and
     * only bring it back on hover, which left the terminal scroll bar half faded until the mouse
     * touched it; the inline value wins over that rule, so the bar always shows fully.
     */
    static String terminalScrollBarStyle(int r, int g, int b, int alpha) {
        double a = Math.max(0.0, Math.min(1.0, alpha / 255.0));
        return String.format(java.util.Locale.ROOT,
                "-fx-background-color: rgba(%d,%d,%d,%.3f); -fx-opacity: 1;", r, g, b, a);
    }

    /**
     * The scroll-bar track's colour, also used for the dividers between split panes in a see-through
     * window: the terminal background lightened slightly so it stays readable at any alpha, and never
     * more transparent than 0.35 so it is never fully clear.
     */
    static String terminalTrackColor(int r, int g, int b, int alpha) {
        double a = Math.max(0.0, Math.min(1.0, alpha / 255.0));
        return String.format(java.util.Locale.ROOT, "rgba(%d,%d,%d,%.3f)",
                Math.min(255, r + 24), Math.min(255, g + 24), Math.min(255, b + 24), Math.max(a, 0.35));
    }

    /**
     * Maps a background-transparency percentage (0 = opaque, 100 = fully transparent) to an alpha
     * value in 0..255. Shared by the per-pane settings provider and applyStyleStateColors so the
     * window background and the default cell background use exactly the same alpha.
     */
    static int alphaForTransparencyPercent(int percent) {
        if (percent <= 0) return 255;
        if (percent >= 100) return 0;
        return (int) Math.round(255.0 * (100 - percent) / 100.0);
    }

    /**
     * Makes this terminal view's own container chain (the view itself, the terminal content stack and
     * the split pane) transparent so the desktop shows through the translucent terminal canvas. Needed
     * because the split pane otherwise carries an opaque {@code .split-pane} background from the CSS.
     * Only used in the borderless transparent-window mode.
     */
    public void setBackgroundTransparent(boolean transparent) {
        String style = transparent ? "-fx-background-color: transparent;" : null;
        setStyle(style);
        if (terminalContainer != null) {
            terminalContainer.setStyle(style);
        }
        if (splitPane != null) {
            // TerminalSplitPane also propagates this state to every current and future nested
            // JavaFX SplitPane. Otherwise the first split reinstates the theme's opaque background.
            splitPane.setBackgroundTransparent(transparent);
        }
        applySplitDividerColor();
    }

    /**
     * Gives the dividers between split panes the scroll-bar track's colour (the tab's terminal
     * background at its alpha) while the window is see-through. Only matters in that mode: the split
     * pane ignores the colour while its background is opaque.
     */
    private void applySplitDividerColor() {
        if (splitPane == null || settings == null) {
            return;
        }
        Color bg;
        try {
            bg = Color.web(settings.getBackgroundColor());
        } catch (IllegalArgumentException | NullPointerException e) {
            bg = Color.BLACK;
        }
        splitPane.setTransparentDividerColor(terminalTrackColor(
                (int) (bg.getRed() * 255), (int) (bg.getGreen() * 255), (int) (bg.getBlue() * 255),
                alphaForTransparencyPercent(backgroundTransparencyPercent)));
    }

    /** Current terminal background transparency (0 = opaque, 100 = fully transparent). */
    public int getBackgroundTransparency() {
        return backgroundTransparencyPercent;
    }

    /**
     * Sets the terminal background transparency (0 = opaque, 100 = fully transparent) and repaints
     * every pane live. Only the background alpha changes; glyphs stay fully opaque.
     */
    public void setBackgroundTransparency(int percent) {
        int clamped = Math.max(0, Math.min(100, percent));
        if (clamped == backgroundTransparencyPercent) {
            return;
        }
        backgroundTransparencyPercent = clamped;
        // Re-apply colours (updates each pane's default-style alpha) and force a repaint.
        for (SithTermFxWidget widget : paneProviders.keySet()) {
            applyStyleStateColors(widget);
        }
    }

    private void applyCursorShape(SithTermFxWidget widget) {
        if (widget == null || settings == null) return;
        String style = effectiveCursorStyle(widget);
        if (style == null || style.isEmpty()) return;
        String styleUpper = style.toUpperCase();
        try {
            CursorShape shape = CursorShape.valueOf(styleUpper);
            widget.getTerminalPanel().setCursorShape(shape);
        } catch (IllegalArgumentException e) {
            logger.debug("Cursor shape not supported: {}", styleUpper);
        }
    }

    private void setCursorVisible(SithTermFxWidget widget, boolean visible) {
        if (widget == null) return;
        var terminal = widget.getTerminal();
        if (terminal != null) {
            terminal.setCursorVisible(visible);
        }
    }

    /** Changes the primary pane cursor without affecting independently connected split panes. FX thread. */
    public void setPrimaryCursorVisible(boolean visible) {
        setCursorVisible(terminalWidget, visible);
    }

    private void setupWidgetEventHandlers(SithTermFxWidget widget) {
        installAgentShortcutEventDispatcher(widget);
        installPasteHandler(widget);
        Node keyEventTarget = getPrimaryKeyEventTarget(widget);
        javafx.event.EventHandler<KeyEvent> keyPressedHandler = event -> {
            if (event.isConsumed()) {
                return;
            }
            if (handleTerminalAgentInputLock(widget, event)) {
                return;
            }
            if (event.getCode() == javafx.scene.input.KeyCode.ESCAPE) {
                TtyConnector connector = widget.getTtyConnector();
                if (connector != null && connector.isConnected()) {
                    try {
                        connector.write("\u001B");
                    } catch (java.io.IOException e) {
                        logger.error("Failed to send ESCAPE character", e);
                    }
                } else if (widget.getTerminal() != null) {
                    widget.getTerminal().writeCharacters("\u001B");
                }
                event.consume();
                return;
            }
        };
        keyEventTarget.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, keyPressedHandler);

        // While a terminal agent run is active the user may keep typing the next command; KEY_TYPED
        // events are no longer swallowed here (only stray run-control characters are dropped in the
        // canvas dispatcher), so the full command reaches the shell and the shortcut buffer.

        // Navigation keys (arrows, Tab, etc.) are encoded per pane by TerminalSplitPane.routeKeyPressed,
        // a filter on the pane that runs before the canvas; see TerminalNavigationKeys.

        // Copy-on-select: when user finishes selecting text, copy to clipboard if enabled
        var panel = widget.getTerminalPanel();
        if (panel != null) {
            panel.selectedTextProperty().addListener((obs, oldVal, newVal) -> {
                if (isTerminalCopyOnSelectEnabled() && newVal != null && !newVal.isEmpty()) {
                    panel.handleCopy(false, false);
                    if (shouldMirrorToPrimarySelection(com.sithtermfx.core.util.Platform.current())) {
                        // X11: middle-click pastes PRIMARY, so the selection must land there too.
                        // PolicyAwareCopyPasteHandler keeps the internal-clipboard mode sealed.
                        panel.handleCopy(false, true);
                    }
                }
            });
        }
        installTerminalRecordingModelListener(widget);
        attachCodingAgentMonitor(widget);
        attachTerminalHighlighter(widget);
        installPaneFocusObserver(widget);
        installShellTitleListener(widget);
        installBellListener(widget);
        shellIntegration.attach(widget);
    }

    /**
     * Reports the bells of {@code widget} to {@link #setBellListener the tab}. The pane rings on its
     * emulator thread, for every BEL; a {@link BellCoalescer} counts them there and hands them to the
     * FX thread in one task, so a flood of bells never floods the FX queue. Removed in
     * {@link #releasePaneState}.
     */
    private void installBellListener(SithTermFxWidget widget) {
        if (widget instanceof KorttyTermWidget korttyWidget) {
            BellCoalescer bells = new BellCoalescer(Platform::runLater, count -> onPaneBell(widget));
            korttyWidget.setBellListener(bells::ring);
        }
    }

    /** A pane rang the bell; FX thread. A pane closed or a tab cleaned up since then is ignored. */
    private void onPaneBell(SithTermFxWidget widget) {
        Consumer<SithTermFxWidget> listener = bellListener;
        if (listener == null || !getOrderedWidgets().contains(widget)) {
            return;
        }
        try {
            listener.accept(widget);
        } catch (RuntimeException e) {
            logger.debug("Bell handling failed: {}", e.toString());
        }
    }

    /**
     * Sets who is told, on the FX thread, that a program in one of this tab's panes rang the bell.
     * Bells that arrive in quick succession are reported once.
     */
    public void setBellListener(Consumer<SithTermFxWidget> listener) {
        bellListener = listener;
    }

    /**
     * A command the shell marked with OSC 133 finished in {@code widget} after running at least a
     * second (see {@link ShellIntegrationController#setCommandFinishedListener}); FX thread. A pane
     * closed or a tab cleaned up since then is ignored.
     */
    private void onPaneCommandFinished(SithTermFxWidget widget, CommandStatus status) {
        BiConsumer<SithTermFxWidget, CommandStatus> listener = commandFinishedListener;
        if (listener == null || !getOrderedWidgets().contains(widget)) {
            return;
        }
        try {
            listener.accept(widget, status);
        } catch (RuntimeException e) {
            logger.debug("Handling a finished command failed: {}", e.toString());
        }
    }

    /**
     * Sets who is told, on the FX thread, that a command the shell marked finished in one of this
     * tab's panes after running at least a second, with its exit status and runtime but never its
     * text.
     */
    public void setCommandFinishedListener(BiConsumer<SithTermFxWidget, CommandStatus> listener) {
        commandFinishedListener = listener;
    }

    /**
     * A program in {@code widget} asked for a desktop notification with OSC 9 or OSC 777 (see
     * {@link ShellIntegrationController#setRemoteNotificationListener}); FX thread. The notification
     * is taken in any case, which frees the pane for its next one; a pane closed or a tab cleaned up
     * since then is ignored.
     */
    private void onPaneRemoteNotification(SithTermFxWidget widget) {
        RemoteNotificationText notification = shellIntegration.takeRemoteNotification(widget);
        BiConsumer<SithTermFxWidget, RemoteNotificationText> listener = remoteNotificationListener;
        if (notification == null || listener == null || !getOrderedWidgets().contains(widget)) {
            return;
        }
        try {
            listener.accept(widget, notification);
        } catch (RuntimeException e) {
            logger.debug("Handling a program's notification failed: {}", e.toString());
        }
    }

    /**
     * Sets who is told, on the FX thread, that a program in one of this tab's panes asked for a
     * desktop notification, with its text already cleaned of control and bidi characters and cut to
     * length. A pane hands on one at a time; what it asks for meanwhile is dropped.
     */
    public void setRemoteNotificationListener(BiConsumer<SithTermFxWidget, RemoteNotificationText> listener) {
        remoteNotificationListener = listener;
    }

    /**
     * A program in {@code widget} asked to put text on the clipboard with OSC 52 (see
     * {@link ShellIntegrationController#setClipboardWriteListener}); FX thread. The write is taken in
     * any case, which frees the pane for its next one; a pane closed or a tab cleaned up since then
     * is ignored, so a closed tab never changes the clipboard.
     */
    private void onPaneClipboardWrite(SithTermFxWidget widget) {
        ShellIntegrationEvent.ClipboardWrite write = shellIntegration.takeClipboardWrite(widget);
        BiConsumer<SithTermFxWidget, ShellIntegrationEvent.ClipboardWrite> listener = clipboardWriteListener;
        if (write == null || listener == null || !getOrderedWidgets().contains(widget)) {
            return;
        }
        try {
            listener.accept(widget, write);
        } catch (RuntimeException e) {
            logger.debug("Handling a program's clipboard write failed: {}", e.toString());
        }
    }

    /**
     * Sets who is told, on the FX thread, that a program in one of this tab's panes asked to put
     * text on the clipboard (OSC 52). The write comes as the program sent it, base64 and unchecked;
     * a pane hands on one at a time, and a newer write replaces one still waiting.
     */
    public void setClipboardWriteListener(BiConsumer<SithTermFxWidget, ShellIntegrationEvent.ClipboardWrite> listener) {
        clipboardWriteListener = listener;
    }

    /**
     * Sets what the programs in this tab's panes may do with the clipboard through OSC 5522 (kitty's clipboard
     * protocol). Applied to each pane when its session starts, unless it runs in the strict terminal mode.
     */
    void setClipboardAccess(TerminalClipboardAccess access) {
        clipboardAccess = access;
    }

    /** Gives {@code widget}'s session OSC 5522 through {@code access}, or takes it away with {@code null}. */
    static void applyClipboardAccess(@Nullable SithTermFxWidget widget, @Nullable TerminalClipboardAccess access) {
        if (widget instanceof KorttyTermWidget kortty) {
            kortty.setClipboardAccess(access);
        } else if (widget != null) {
            widget.setClipboardHandler(access);
        }
    }

    /**
     * Follows the title the program in {@code widget} sets (OSC 0/2). The terminal reports it on the
     * pane's emulator thread; {@link ShellTitleTracker} cleans it there and hands it to the tab on the
     * FX thread. The terminal outlives a reconnect, so this is registered once per pane and removed in
     * {@link #releasePaneState}.
     */
    private void installShellTitleListener(SithTermFxWidget widget) {
        Terminal terminal = widget.getTerminal();
        if (terminal == null) {
            return;
        }
        TerminalApplicationTitleListener listener = title -> shellTitles.titleChanged(widget, title);
        shellTitleListeners.put(widget, listener);
        terminal.addApplicationTitleListener(listener);
    }

    private void releaseShellTitleListener(SithTermFxWidget widget) {
        TerminalApplicationTitleListener listener = shellTitleListeners.remove(widget);
        if (listener != null && widget.getTerminal() != null) {
            widget.getTerminal().removeApplicationTitleListener(listener);
        }
        shellTitles.paneClosed(widget);
    }

    /** The tab closes: every pane stops reporting titles, and late ones are ignored. */
    private void releaseAllShellTitleListeners() {
        shellTitles.dispose();
        for (SithTermFxWidget widget : new ArrayList<>(shellTitleListeners.keySet())) {
            TerminalApplicationTitleListener listener = shellTitleListeners.remove(widget);
            if (listener != null && widget.getTerminal() != null) {
                widget.getTerminal().removeApplicationTitleListener(listener);
            }
        }
    }

    /**
     * Sets who is told, on the FX thread, when the title the tab should take from its programs
     * changes: the focused pane's title, cleaned, or {@code null} for none (no title set, or the
     * Window setting is off).
     */
    public void setShellTitleListener(Consumer<String> listener) {
        shellTitles.setListener(listener);
    }

    /** Hands the current title to the listener again, after the Window setting changed. FX thread. */
    public void refreshShellTitle() {
        shellTitles.publish();
    }

    /** Whether tabs show the title the program in them sets (Window settings); on when unknown. */
    static boolean isTabTitleFromShellEnabled() {
        try {
            var app = KorTTYApplication.getInstance();
            var gsm = app != null ? app.getGlobalSettingsManager() : null;
            var gs = gsm != null ? gsm.getSettings() : null;
            return gs == null || gs.isTabTitleFromShellEnabled();
        } catch (Exception e) {
            return true;
        }
    }

    /** Sends the pane's pastes through {@link #pasteGuard} instead of SithTermFX's own paste code. */
    private void installPasteHandler(SithTermFxWidget widget) {
        if (!(widget instanceof KorttyTermWidget korttyWidget)) {
            return;
        }
        korttyWidget.describePasteTarget(() -> pasteTargetLabel(korttyWidget), () -> connectorCharset(korttyWidget),
            () -> splitPane != null && splitPane.isBroadcastMode(),
            () -> MultiExecCoordinator.shared().isMember(korttyWidget));
        korttyWidget.setPasteHandler(pasteGuard::paste);
    }

    /**
     * How a paste confirmation names the pane: the connection the pane runs. A pane opened with
     * Split (new connection) runs a connection of its own, maybe to another server, so the tab's
     * connection would name the wrong host.
     */
    private String pasteTargetLabel(SithTermFxWidget widget) {
        TtyConnector bound = widget != null ? unwrapTerminalEffectConnector(widget.getTtyConnector()) : null;
        return paneConnectionLabel(connectionOf(bound), connection);
    }

    /**
     * The name of the pane's own connection, or of the tab's while the pane has none (before it is
     * connected, or for a connector that does not say); "" when neither is known.
     */
    static String paneConnectionLabel(@Nullable ServerConnection pane, @Nullable ServerConnection tab) {
        ServerConnection shown = pane != null ? pane : tab;
        String label = shown != null ? shown.getDisplayName() : null;
        return label != null ? label : "";
    }

    /**
     * Shows or hides the ring around the split pane the keyboard is in, as the Window settings say.
     * FX thread.
     */
    void refreshPaneFocusRing() {
        if (splitPane != null) {
            splitPane.setFocusRingEnabled(paneFocusRingEnabled());
        }
    }

    /** Whether split panes show the focus ring: on unless switched off in the Window settings. */
    private static boolean paneFocusRingEnabled() {
        try {
            var app = KorTTYApplication.getInstance();
            GlobalSettings settings = app != null && app.getGlobalSettingsManager() != null
                    ? app.getGlobalSettingsManager().getSettings() : null;
            return settings == null || settings.isSplitPaneFocusRingEnabled();
        } catch (RuntimeException e) {
            return true;
        }
    }

    /**
     * Marks the panes of this tab that run a connection of their own whose tab color differs from
     * the tab's ({@link PaneConnectionColors}): a frame in that color over the pane's edge while
     * {@code frameEnabled} (Window settings), and the connection and its color for screen readers and
     * in the tab's tooltip. Kept for the panes split or closed later. FX thread.
     *
     * @param tabHex the tab's color ({@code #RRGGBB}), or {@code null} without one
     * @param colorOf the color of another connection, as the tab's would be resolved, or {@code null}
     */
    void applyPaneConnectionColors(@Nullable String tabHex, boolean frameEnabled,
                                   @Nullable java.util.function.Function<ServerConnection, String> colorOf) {
        paneColorScheme = new PaneConnectionColors.Scheme(tabHex, frameEnabled, colorOf);
        refreshPaneConnectionColors(null);
    }

    /** Tells {@code listener} what the tab's isolation shield and incognito spy show. FX thread. */
    void setIsolationMarkersListener(@Nullable Consumer<IsolationMarkers.Markers> listener) {
        this.isolationMarkersListener = listener;
        refreshIsolationMarkers(null);
    }

    /**
     * Reports the isolation of every pane's session and whether the tab is incognito to the tab's
     * markers. Any thread.
     *
     * @param closing a pane that is closing but still in the split pane, left out; or {@code null}
     */
    void refreshIsolationMarkers(@Nullable SithTermFxWidget closing) {
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(() -> refreshIsolationMarkers(closing));
            return;
        }
        Consumer<IsolationMarkers.Markers> listener = isolationMarkersListener;
        if (listener == null) {
            return;
        }
        try {
            listener.accept(IsolationMarkers.of(paneIsolationReports(closing), isIncognito()));
        } catch (RuntimeException e) {
            logger.debug("Updating the isolation markers failed: {}", e.toString());
        }
    }

    /** The isolation of every pane that has a session, leaving {@code closing} out. FX thread. */
    List<de.kortty.isolation.IsolationReport> paneIsolationReports(@Nullable SithTermFxWidget closing) {
        List<de.kortty.isolation.IsolationReport> reports = new ArrayList<>();
        TerminalSplitPane split = splitPane;
        List<TtyConnector> connectors = new ArrayList<>();
        if (split != null) {
            for (SithTermFxWidget pane : split.getAllWidgets()) {
                if (pane != closing && pane.getTtyConnector() != null) {
                    connectors.add(unwrapTerminalEffectConnector(pane.getTtyConnector()));
                }
            }
        } else if (ttyConnector != null) {
            connectors.add(ttyConnector);
        }
        for (TtyConnector connector : connectors) {
            reports.add(connector instanceof de.kortty.isolation.IsolationAware aware
                ? aware.isolationReport() : de.kortty.isolation.IsolationReport.NONE);
        }
        return reports;
    }

    /** Tells {@code listener} the tab tooltip's line about panes of other colors, {@code null} for none. FX thread. */
    void setPaneConnectionsListener(@Nullable Consumer<String> listener) {
        this.paneConnectionsListener = listener;
    }

    /**
     * Brings the connection marks of every pane up to date with the scheme the window applied: a pane
     * with an origin of its own ({@link PaneOrigins}) whose connection's color differs from the tab's
     * is marked, every other pane is not. Does nothing before the window applied a scheme and after
     * {@link #cleanup}.
     *
     * @param closing a pane that is closing but still in the split pane, left out; or {@code null}
     */
    private void refreshPaneConnectionColors(@Nullable SithTermFxWidget closing) {
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(() -> refreshPaneConnectionColors(closing));
            return;
        }
        PaneConnectionColors.Scheme scheme = paneColorScheme;
        TerminalSplitPane split = splitPane;
        if (scheme == null || split == null) {
            return;
        }
        try {
            List<PaneConnectionColors.PaneInput<SithTermFxWidget>> panes = new ArrayList<>();
            for (SithTermFxWidget pane : split.getAllWidgets()) {
                if (pane == closing) {
                    continue;
                }
                PaneOrigin recorded = paneOrigins.recorded(pane);
                panes.add(PaneConnectionColors.input(pane, recorded != null ? recorded.connection() : null, scheme));
            }
            List<PaneConnectionColors.MixedPane<SithTermFxWidget>> mixed =
                PaneConnectionColors.mixedPanes(scheme.tabHex(), panes, scheme.frameEnabled());
            Map<SithTermFxWidget, TerminalSplitPane.PaneConnectionMark> marks = new java.util.HashMap<>();
            for (PaneConnectionColors.MixedPane<SithTermFxWidget> pane : mixed) {
                marks.put(pane.pane(), new TerminalSplitPane.PaneConnectionMark(
                    pane.frameHex() != null ? javafx.scene.paint.Color.web(pane.frameHex()) : null,
                    PaneConnectionColors.accessibleText(pane)));
            }
            split.setPaneConnectionMarks(marks);
            Consumer<String> listener = paneConnectionsListener;
            if (listener != null) {
                listener.accept(PaneConnectionColors.tooltipLine(mixed));
            }
        } catch (RuntimeException e) {
            logger.debug("Marking the panes of other connections failed: {}", e.toString());
        }
    }

    /** The connection a base connector (without korTTY's wrappers) runs, or null when it does not say. */
    static @Nullable ServerConnection connectionOf(@Nullable TtyConnector connector) {
        if (connector instanceof SshTtyConnector ssh) {
            return ssh.getConnection();
        }
        if (connector instanceof Mosh4jTtyConnector mosh) {
            return mosh.getConnection();
        }
        if (connector instanceof NativeMoshTtyConnector nativeMosh) {
            return nativeMosh.getConnection();
        }
        if (connector instanceof LocalShellTtyConnector localShell) {
            return localShell.getConnection();
        }
        if (connector instanceof SerialTtyConnector serial) {
            return serial.getConnection();
        }
        if (connector instanceof TelnetTtyConnector telnet) {
            return telnet.getConnection();
        }
        return null;
    }

    /**
     * Observes the pane's canvas focus (the real focus owner, which TerminalSplitPane follows as
     * well) and forwards every gained focus to the focused-widget listeners. Removed in
     * {@link #releasePaneState}.
     */
    private void installPaneFocusObserver(SithTermFxWidget widget) {
        if (widget == null || paneFocusListeners.containsKey(widget)) {
            return;
        }
        Node target = getPrimaryKeyEventTarget(widget);
        if (target == null) {
            return;
        }
        javafx.beans.value.ChangeListener<Boolean> listener = (obs, wasFocused, focused) -> {
            if (Boolean.TRUE.equals(focused)) {
                onPaneFocused(widget);
            }
        };
        paneFocusListeners.put(widget, listener);
        target.focusedProperty().addListener(listener);
        if (target.isFocused()) {
            onPaneFocused(widget);
        }
    }

    private void onPaneFocused(SithTermFxWidget widget) {
        lastFocusedWidget = widget;
        // The tab shows the title of the pane the user works in.
        shellTitles.publish();
        for (Consumer<SithTermFxWidget> listener : focusedWidgetListeners) {
            try {
                listener.accept(widget);
            } catch (RuntimeException e) {
                logger.debug("Focused-widget listener failed: {}", e.toString());
            }
        }
    }

    private void releasePaneFocusObserver(SithTermFxWidget widget) {
        javafx.beans.value.ChangeListener<Boolean> listener = paneFocusListeners.remove(widget);
        if (listener != null) {
            Node target = getPrimaryKeyEventTarget(widget);
            if (target != null) {
                target.focusedProperty().removeListener(listener);
            }
        }
        if (lastFocusedWidget == widget) {
            lastFocusedWidget = null;
        }
    }

    // ---- Coding-agent UI ports (Stage 2) ------------------------------------------------------------

    /**
     * Focuses a specific pane of this tab (its canvas), marshalled to the FX thread. Unlike
     * {@link #focusTerminal()} it does not depend on the split pane's notion of the focused widget,
     * so the navigator can land on the exact pane a coding agent runs in.
     *
     * <p>It does update that notion, though: {@link TerminalSplitPane#focusWidget} sets the split
     * pane's focused widget before requesting focus, so {@link #getFocusedWidget()} — and with it
     * Copy/Paste, file drops, the AI run context, recording scope and the tab-selection
     * {@code focusTerminal()} — follow the pane the user was sent to instead of the one last
     * clicked. Focusing the canvas alone would not while the window is unfocused: the split pane
     * follows the canvas's {@code focused} property, which stays false until the window has focus.
     */
    public void focusWidget(SithTermFxWidget widget) {
        if (widget == null) {
            focusTerminal();
            return;
        }
        Runnable focusTask = () -> {
            if (splitPane != null && splitPane.getAllWidgets().contains(widget)) {
                splitPane.focusWidget(widget);
                return;
            }
            Node target = getPrimaryKeyEventTarget(widget);
            if (target != null) {
                target.requestFocus();
            }
        };
        if (Platform.isFxApplicationThread()) {
            focusTask.run();
        } else {
            Platform.runLater(focusTask);
        }
    }

    /**
     * The pane that currently has (or most recently had) keyboard focus in this tab: the last widget
     * whose canvas gained focus while it is still open, otherwise the split pane's focused widget.
     */
    /**
     * Sends a break on {@code widget}'s serial port ({@code null}: the focused pane). The break holds
     * the line for a quarter second, so it runs off the JavaFX thread; {@code onDone} then gets
     * whether the driver sent it, on the JavaFX thread.
     *
     * @return false, without calling {@code onDone}, when the pane is no connected serial pane
     */
    public boolean sendSerialBreak(@Nullable SithTermFxWidget widget,
                                   java.util.function.@Nullable Consumer<Boolean> onDone) {
        SithTermFxWidget target = widget != null ? widget : getFocusedWidget();
        if (target == null
                || !(unwrapTerminalEffectConnector(target.getTtyConnector()) instanceof SerialTtyConnector serial)
                || !serial.isConnected()) {
            return false;
        }
        Thread sender = new Thread(() -> {
            boolean sent = serial.sendBreak();
            if (!sent) {
                logger.info("Serial break was not sent: the port or its driver refused it");
            }
            if (onDone != null) {
                Platform.runLater(() -> onDone.accept(sent));
            }
        }, "kortty-serial-break");
        sender.setDaemon(true);
        sender.start();
        return true;
    }

    public SithTermFxWidget getFocusedWidget() {
        SithTermFxWidget last = lastFocusedWidget;
        if (last != null) {
            if (splitPane == null) {
                if (last == terminalWidget) {
                    return last;
                }
            } else if (splitPane.getAllWidgets().contains(last)) {
                return last;
            }
        }
        return splitPane != null ? splitPane.getFocusedWidget() : terminalWidget;
    }

    /** Registers a listener called on the FX thread whenever a pane of this tab gains keyboard focus. */
    public void addFocusedWidgetListener(Consumer<SithTermFxWidget> listener) {
        if (listener != null && !focusedWidgetListeners.contains(listener)) {
            focusedWidgetListeners.add(listener);
        }
    }

    public void removeFocusedWidgetListener(Consumer<SithTermFxWidget> listener) {
        if (listener != null) {
            focusedWidgetListeners.remove(listener);
        }
    }

    /**
     * Follows the pane focus of this tab's split pane: {@code listener} runs on the FX thread with
     * the pane that gained keyboard focus. Closing the returned subscription stops it.
     */
    public RemoteDirectoryChange.Subscription focusedPaneChanges(Consumer<SithTermFxWidget> listener) {
        if (listener == null) {
            return RemoteDirectoryChange.Subscription.NONE;
        }
        Consumer<SithTermFxWidget> registered = listener::accept; // a fresh identity per subscription
        focusedWidgetListeners.add(registered);
        return () -> focusedWidgetListeners.remove(registered);
    }

    /**
     * Subscribes to the tracked working-directory changes of {@code widget}'s connector (terminal
     * effect wrappers unwrapped). The listener runs on the connector's reader or input thread and
     * must hand off (see {@link RemoteDirectoryChange.Listener}). The subscription is bound to the
     * connector the pane holds now; a reconnect brings a new connector, so callers resubscribe.
     * Panes whose connector does not track a directory return
     * {@link RemoteDirectoryChange.Subscription#NONE}.
     */
    public RemoteDirectoryChange.Subscription paneRemoteDirectoryChanges(
            @Nullable SithTermFxWidget widget, RemoteDirectoryChange.Listener listener) {
        if (widget == null || listener == null) {
            return RemoteDirectoryChange.Subscription.NONE;
        }
        TtyConnector base = unwrapTerminalEffectConnector(widget.getTtyConnector());
        if (base instanceof ObservableTtyConnector observable) {
            return observable.addRemoteDirectoryListener(listener);
        }
        return RemoteDirectoryChange.Subscription.NONE;
    }

    /** The coding-agent pane reference of {@code widget}, empty when it has no monitor in this tab. */
    public Optional<PaneRef> paneRefOf(SithTermFxWidget widget) {
        if (widget == null) {
            return Optional.empty();
        }
        CodingAgentMonitor monitor = codingAgentMonitors.get(widget);
        if (monitor != null) {
            return Optional.of(monitor.pane());
        }
        if (getOrderedWidgets().contains(widget)) {
            return Optional.of(new PaneRef(terminalViewId, TerminalScreenCapture.paneIdOf(widget)));
        }
        return Optional.empty();
    }

    /** True while the application inside {@code widget} has enabled bracketed paste (DECSET 2004). */
    public boolean isBracketedPasteEnabled(SithTermFxWidget widget) {
        if (widget == null) {
            return false;
        }
        PasteTracking tracking = codingAgentPasteTrackers.get(widget);
        return tracking != null && tracking.tracker().isEnabled();
    }

    /**
     * The character encoding the pane's connector types text in (see
     * {@link de.kortty.core.TerminalEncodingSupport}); UTF-8 without a pane or for a connector that
     * does not resolve one.
     */
    public java.nio.charset.Charset connectorCharset(SithTermFxWidget widget) {
        TtyConnector connector = widget != null ? unwrapTerminalEffectConnector(widget.getTtyConnector()) : null;
        return connector instanceof ObservableTtyConnector observable && observable.getCharset() != null
            ? observable.getCharset()
            : StandardCharsets.UTF_8;
    }

    /**
     * The pane's shell working directory when it runs a local shell: the cached directory, or the
     * start directory while a {@code cd} is unresolved; {@code null} for remote panes. Never blocks.
     */
    public String workingDirectoryOf(SithTermFxWidget widget) {
        if (widget == null) {
            return null;
        }
        TtyConnector base = unwrapTerminalEffectConnector(widget.getTtyConnector());
        if (base instanceof LocalShellTtyConnector local) {
            String cwd = local.getCurrentWorkingDirectory();
            return cwd != null ? cwd : local.getStartDirectory();
        }
        return null;
    }

    /**
     * True when korTTY's own AI shortcut filter would swallow a line starting like {@code firstLine}
     * instead of passing it to the pane (the coding-agent prompt box refuses such prompts).
     */
    public boolean wouldAgentShortcutIntercept(String firstLine) {
        if (firstLine == null || firstLine.isBlank()) {
            return false;
        }
        if (!isTerminalAgentShortcutEnabled() || terminalAgentShortcutHandler == null) {
            return false;
        }
        return canInterceptBufferedAgentShortcut(firstLine, getTerminalAgentCommandName(),
            isTerminalAgentCommandNameCaseInsensitive());
    }

    // ---- Control API (de.kortty.control) ------------------------------------------------------

    /**
     * The pane of this tab whose {@link TerminalScreenCapture#paneIdOf} is {@code widgetPaneId}.
     *
     * <p>This scans every open pane, unlike {@link #codingAgentWidgetFor(PaneRef)}, which only sees
     * panes that own a {@code CodingAgentMonitor} and would therefore report a perfectly valid pane
     * as missing whenever coding-agent detection is switched off.
     *
     * @param widgetPaneId a widget pane id, i.e. with its {@code terminal-} prefix
     */
    public Optional<SithTermFxWidget> widgetForPaneId(String widgetPaneId) {
        if (widgetPaneId == null || widgetPaneId.isBlank()) {
            return Optional.empty();
        }
        for (SithTermFxWidget widget : getOrderedWidgets()) {
            if (widgetPaneId.equals(TerminalScreenCapture.paneIdOf(widget))) {
                return Optional.of(widget);
            }
        }
        return Optional.empty();
    }

    /**
     * The scrollback plus the visible screen of one pane, right-trimmed, oldest row first.
     *
     * <p>Deliberately not {@link #getTerminalHistory()}: that reads the primary widget only, returns
     * the visible screen only and takes no buffer lock. This is the per-widget form of the private
     * journal seed read — history buffer and screen under a single lock, so a reader on a background
     * thread can never observe half of a scroll.
     *
     * <p>Safe off the JavaFX thread: it touches the text buffer under its own lock and no scene node.
     *
     * @param widget the pane to read
     * @param maxLines the newest rows to keep; zero or less keeps everything
     */
    public List<String> readPaneScrollback(SithTermFxWidget widget, int maxLines) {
        List<String> lines = new ArrayList<>();
        if (widget == null || widget.getTerminalTextBuffer() == null) {
            return lines;
        }
        com.sithtermfx.core.model.TerminalTextBuffer textBuffer = widget.getTerminalTextBuffer();
        textBuffer.lock();
        try {
            if (textBuffer.getHistoryBuffer() != null) {
                collectSeedLines(textBuffer.getHistoryBuffer().getLines(), lines);
            }
            collectSeedLines(textBuffer.getScreenLines(), lines);
        } finally {
            textBuffer.unlock();
        }
        // The screen is padded to its full height; trailing blank rows are noise, not content.
        while (!lines.isEmpty() && lines.get(lines.size() - 1).isBlank()) {
            lines.remove(lines.size() - 1);
        }
        if (maxLines > 0 && lines.size() > maxLines) {
            return new ArrayList<>(lines.subList(lines.size() - maxLines, lines.size()));
        }
        return lines;
    }

    /**
     * The operating-system pid of the pane's local shell, empty for a remote pane, a disconnected one
     * or a Flatpak shell that runs on the host. This is what lets a script identify the pane it is
     * itself running in, by matching its own process ancestry.
     *
     * <p>Safe off the JavaFX thread.
     */
    public OptionalLong shellPidOf(SithTermFxWidget widget) {
        if (widget == null) {
            return OptionalLong.empty();
        }
        TtyConnector base = unwrapTerminalEffectConnector(widget.getTtyConnector());
        if (base instanceof LocalShellTtyConnector local) {
            return local.getShellPid();
        }
        return OptionalLong.empty();
    }

    /**
     * Builds and connects a second local shell for this tab, without any user interaction.
     *
     * <p>This is the non-modal half of a programmatic split. The menu path goes through
     * {@code createSameServerConnection}, which opens an {@code APPLICATION_MODAL} progress stage and
     * runs a nested JavaFX event loop with a two-minute await — a caller that is waiting for the
     * split to finish would be waiting inside that loop. Here the pty is spawned on the calling
     * thread and only the attach needs the FX thread.
     *
     * <p>Call it off the JavaFX application thread: spawning a process is not something the UI thread
     * should wait for, however briefly.
     *
     * @return a connected connector, ready to be handed to
     *     {@link #attachSplitPane(SithTermFxWidget, Orientation, TtyConnector)}
     * @throws IllegalStateException when this tab is not a {@code LOCAL_SHELL} connection; every
     *     other protocol needs the interactive path
     * @throws IOException when the shell could not be started
     */
    public TtyConnector createLocalShellSplitConnector() throws IOException {
        ServerConnection target = connection;
        if (target == null || target.getProtocol() != ConnectionProtocol.LOCAL_SHELL) {
            throw new IllegalStateException(
                "Only a LOCAL_SHELL tab can be split without a dialog, this tab is "
                    + (target == null ? "unconnected" : String.valueOf(target.getProtocol())));
        }
        LocalShellTtyConnector connector = new LocalShellTtyConnector(target);
        connector.setIsolationRequest(isolationRequestForPane(target));
        boolean connected;
        try {
            connected = connector.connect();
        } catch (IOException | RuntimeException e) {
            closeSplitConnectorQuietly(connector);
            throw e instanceof IOException io ? io : new IOException(e.getMessage(), e);
        }
        if (!connected) {
            closeSplitConnectorQuietly(connector);
            throw new IOException("The local shell for the new pane did not start");
        }
        reportTerminalConnected(connector);
        return connector;
    }

    /** Never lets a failed connect leak the half-built pty behind the exception that reports it. */
    private void closeSplitConnectorQuietly(LocalShellTtyConnector connector) {
        try {
            connector.close();
        } catch (RuntimeException e) {
            logger.debug("Split connector could not be closed after a failed connect: {}", e.toString());
        }
    }

    /**
     * Attaches an already-connected connector as a new pane beside {@code source}; JavaFX thread.
     *
     * <p>The mode is always {@link SplitRequest.SplitMode#SAME_SERVER_NEW_SHELL} and the connector is
     * passed in, so the split connector factory — and with it the modal connect dialog and
     * QuickConnect — is never consulted.
     *
     * @return the new pane, or empty when the split did not happen
     */
    public Optional<SithTermFxWidget> attachSplitPane(SithTermFxWidget source, Orientation orientation,
                                                      TtyConnector connected) {
        if (splitPane == null || source == null || orientation == null || connected == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(splitPane.splitWidget(source,
            SplitRequest.SplitMode.SAME_SERVER_NEW_SHELL, orientation, connected));
    }

    /**
     * Closes one split pane of this tab; JavaFX thread.
     *
     * @return false when {@code widget} is this tab's last pane — closing it would leave an empty
     *     terminal area inside a still-open tab — or does not belong to this tab
     */
    public boolean closePane(SithTermFxWidget widget) {
        return splitPane != null && widget != null && splitPane.closeSplitPane(widget);
    }

    /**
     * (Re)attaches the pane's bracketed-paste tracker to its base connector's data stream. A rebind
     * (mosh recovery, reconnect) detaches the tracker from the old connector and resets it, so a
     * stale DECSET 2004 flag never survives a new session.
     */
    private void attachBracketedPasteTracker(SithTermFxWidget widget, TtyConnector baseConnector) {
        if (widget == null) {
            return;
        }
        PasteTracking previous = codingAgentPasteTrackers.remove(widget);
        if (previous != null) {
            detachPasteTracking(previous);
        }
        if (baseConnector instanceof ObservableTtyConnector observable) {
            BracketedPasteTracker tracker = previous != null ? previous.tracker() : new BracketedPasteTracker();
            try {
                observable.addDataListener(tracker);
                codingAgentPasteTrackers.put(widget, new PasteTracking(tracker, observable));
            } catch (RuntimeException e) {
                logger.debug("Bracketed-paste tracker could not be attached: {}", e.toString());
            }
        }
    }

    private void detachPasteTracking(PasteTracking tracking) {
        try {
            tracking.connector().removeDataListener(tracking.tracker());
        } catch (RuntimeException e) {
            logger.debug("Bracketed-paste tracker could not be detached: {}", e.toString());
        }
        tracking.tracker().reset();
    }

    private void releaseBracketedPasteTracker(SithTermFxWidget widget) {
        PasteTracking tracking = codingAgentPasteTrackers.remove(widget);
        if (tracking != null) {
            detachPasteTracking(tracking);
        }
    }

    private void releaseAllCodingAgentPaneState() {
        for (SithTermFxWidget widget : new ArrayList<>(paneFocusListeners.keySet())) {
            releasePaneFocusObserver(widget);
        }
        for (SithTermFxWidget widget : new ArrayList<>(codingAgentPasteTrackers.keySet())) {
            releaseBracketedPasteTracker(widget);
        }
        focusedWidgetListeners.clear();
        lastFocusedWidget = null;
    }

    // ---- Coding-agent detection (de.kortty.codingagent) -------------------------------------------

    /** Identity of this tab for coding-agent pane references; stable for the lifetime of the view. */
    public String getTerminalViewId() {
        return terminalViewId;
    }

    /** The coding-agent monitor attached to {@code widget}, if detection was available when it was created. */
    public Optional<CodingAgentMonitor> codingAgentMonitorFor(SithTermFxWidget widget) {
        if (widget == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(codingAgentMonitors.get(widget));
    }

    /**
     * The state of the coding agent {@code widget} shows, from its monitor's latest detection, or
     * null when it shows none. The monitor publishes before the registry hears of it, so a pane is
     * known to be blocked as early as possible.
     */
    private @Nullable CodingAgentState codingAgentStateOf(@Nullable SithTermFxWidget widget) {
        CodingAgentMonitor monitor = widget != null ? codingAgentMonitors.get(widget) : null;
        if (monitor == null) {
            return null;
        }
        DetectionResult detection = monitor.current();
        return detection != null && detection.agentDetected() ? detection.state() : null;
    }

    /** The widget whose monitor is identified by {@code pane}, if it belongs to this tab. */
    public Optional<SithTermFxWidget> codingAgentWidgetFor(PaneRef pane) {
        if (pane == null) {
            return Optional.empty();
        }
        for (Map.Entry<SithTermFxWidget, CodingAgentMonitor> entry : codingAgentMonitors.entrySet()) {
            if (pane.equals(entry.getValue().pane())) {
                return Optional.of(entry.getKey());
            }
        }
        return Optional.empty();
    }

    /** Every coding-agent monitor of this tab (dormant or bound), in no particular order. */
    public List<CodingAgentMonitor> codingAgentMonitors() {
        return List.copyOf(codingAgentMonitors.values());
    }

    /**
     * Creates the dormant monitor for a freshly configured widget and installs the O(1) model listener
     * that only flags the screen as dirty. Runs inside the widget configurator — for the first widget
     * before {@code splitPane} is assigned, so it must not touch it — and must never break widget
     * creation, hence the blanket catch. The connector is not known yet; {@link #bindCodingAgentMonitor}
     * binds it from {@link #decorateTerminalConnector}.
     */
    private void attachCodingAgentMonitor(SithTermFxWidget widget) {
        if (widget == null) {
            return;
        }
        try {
            KorTTYApplication app = KorTTYApplication.getInstance();
            CodingAgentService service = app == null ? null : app.getCodingAgentService();
            if (service == null || service.isClosed()) {
                return;
            }
            codingAgentMonitors.computeIfAbsent(widget, w -> service.attach(
                new PaneRef(terminalViewId, TerminalScreenCapture.paneIdOf(w)),
                TerminalScreenCapture.sourceFor(w)));
            codingAgentModelListeners.computeIfAbsent(widget, key -> {
                TerminalModelListener listener = () -> {
                    CodingAgentMonitor monitor = codingAgentMonitors.get(key);
                    if (monitor != null) {
                        monitor.markDirty();
                    }
                };
                key.getTerminalTextBuffer().addModelListener(listener);
                return listener;
            });
        } catch (RuntimeException e) {
            logger.warn("Coding agent detection could not be attached to a terminal pane: {}", e.toString());
        }
    }

    /**
     * Binds (or re-binds after a reconnect) the pane's monitor to the base connector it now runs on.
     * Only a local shell exposes a process tree; every other connector leaves the monitor dormant.
     */
    private void bindCodingAgentMonitor(SithTermFxWidget widget, TtyConnector baseConnector) {
        CodingAgentMonitor monitor = codingAgentMonitors.get(widget);
        if (monitor == null) {
            return;
        }
        try {
            if (baseConnector instanceof LocalShellTtyConnector local) {
                monitor.bind(
                    codingAgentProcessInspector.sourceFor(local::getShellPid, local::isForeignSessionSuspected,
                        local::gitBashChildPids),
                    local::isConnected);
            } else {
                monitor.unbind();
            }
        } catch (RuntimeException e) {
            logger.warn("Coding agent detection could not be bound to a terminal connector: {}", e.toString());
        }
    }

    /** Detaches the pane's monitor (publishing PANE_DETACHED if an agent was detected) and its model listener. */
    private void releaseCodingAgentMonitor(SithTermFxWidget widget) {
        if (widget == null) {
            return;
        }
        TerminalModelListener listener = codingAgentModelListeners.remove(widget);
        if (listener != null && widget.getTerminalTextBuffer() != null) {
            widget.getTerminalTextBuffer().removeModelListener(listener);
        }
        CodingAgentMonitor monitor = codingAgentMonitors.remove(widget);
        if (monitor == null) {
            return;
        }
        try {
            KorTTYApplication app = KorTTYApplication.getInstance();
            CodingAgentService service = app == null ? null : app.getCodingAgentService();
            if (service != null) {
                service.detach(monitor);
            } else {
                monitor.close();
            }
        } catch (RuntimeException e) {
            logger.warn("Coding agent monitor for {} could not be released: {}", monitor.pane(), e.toString());
        }
    }

    private void releaseAllCodingAgentMonitors() {
        for (SithTermFxWidget widget : new ArrayList<>(codingAgentMonitors.keySet())) {
            releaseCodingAgentMonitor(widget);
        }
        codingAgentModelListeners.clear();
    }

    // ---- Keyword highlighting (per pane) ----

    private static TerminalHighlightService terminalHighlightService() {
        KorTTYApplication app = KorTTYApplication.getInstance();
        return app == null ? null : app.getTerminalHighlightService();
    }

    /**
     * Attaches the pane's highlighter. Runs inside the widget configurator — for the first widget
     * before {@code splitPane} is assigned, so it must not touch it — and must never break widget
     * creation, hence the blanket catch. With no rule set active the highlighter's model listener
     * returns at once, so a pane without highlighting pays nothing.
     */
    private void attachTerminalHighlighter(SithTermFxWidget widget) {
        if (widget == null) {
            return;
        }
        try {
            TerminalHighlightService service = terminalHighlightService();
            if (service == null || service.isClosed() || widget.getTerminalTextBuffer() == null) {
                return;
            }
            boolean[] attached = {false};
            terminalHighlighters.computeIfAbsent(widget, pane -> {
                com.sithtermfx.ui.TerminalPanel panel = pane.getTerminalPanel();
                TerminalOutputHighlighter highlighter = service.attach(pane.getTerminalTextBuffer(),
                    highlightSelection(pane),
                    panel != null ? panel::repaint : () -> { },
                    () -> recordRestyledTerminalRecordingSnapshot(pane),
                    () -> panel != null && panel.getFindResult() != null,
                    TerminalOutputHighlighter.TriggerSink.of(
                        matches -> Platform.runLater(() -> onPaneHighlightTrigger(pane, matches)),
                        () -> cursorRowOf(pane)));
                attached[0] = highlighter != null;
                return highlighter;
            });
            if (attached[0]) {
                // Reported once the pane is set up: the tab's first pane right after the split pane is
                // built, a split from the split hook (see reportPendingHighlightActivation).
                pendingHighlightReports.add(widget);
            }
        } catch (RuntimeException e) {
            logger.warn("Keyword highlighting could not be attached to a terminal pane: {}", e.toString());
        }
    }

    /** Reports every pane still waiting for its first report (the tab's first pane). */
    private void reportPendingHighlightActivations() {
        for (SithTermFxWidget pane : new ArrayList<>(pendingHighlightReports)) {
            reportPendingHighlightActivation(pane);
        }
    }

    /**
     * Reports the set a newly set-up pane starts with, once: only while it has no choice of its own (a
     * split that took over its parent's choice is not a new activation) and only when it shows a set.
     */
    private void reportPendingHighlightActivation(SithTermFxWidget pane) {
        if (pane == null || !pendingHighlightReports.remove(pane)) {
            return;
        }
        TerminalHighlightService service = terminalHighlightService();
        if (service == null || service.isClosed() || !terminalHighlighters.containsKey(pane)
            || paneHighlightOverride.containsKey(pane)) {
            return;
        }
        try {
            reportInheritedHighlightSet(service, pane);
        } catch (RuntimeException e) {
            logger.debug("Keyword highlighting activation could not be reported: {}", e.toString());
        }
    }

    /**
     * A new pane that starts out showing a set got it from its connection or the global default (it has
     * no choice of its own yet), which counts as one activation for the anonymous statistics: class and
     * source only.
     */
    private void reportInheritedHighlightSet(TerminalHighlightService service, SithTermFxWidget pane) {
        TerminalHighlightService.PaneSelection selection = highlightSelection(pane);
        String shown = service.resolveSetId(selection);
        if (shown != null) {
            de.kortty.telemetry.Telemetry.track(de.kortty.telemetry.TelemetryEvents.TERMINAL_HIGHLIGHT_APPLIED,
                HighlightTelemetry.props(shown, HighlightTelemetry.inheritedSource(service.decidingLevel(selection))));
        }
    }

    /**
     * Moves a pane without a choice of its own to the set it inherits now (a split to a server whose
     * connection has a set of its own). The caller reports the pane's set afterwards.
     */
    private void refreshInheritedHighlightSet(SithTermFxWidget pane) {
        TerminalHighlightService service = terminalHighlightService();
        TerminalOutputHighlighter highlighter = terminalHighlighters.get(pane);
        if (service == null || service.isClosed() || highlighter == null) {
            return;
        }
        try {
            service.refresh(highlighter);
        } catch (RuntimeException e) {
            logger.warn("Keyword highlighting could not follow a new pane's connection: {}", e.toString());
        }
    }

    /**
     * Where a pane's choice of rule set comes from: its runtime choice, then its connection. Read on the
     * FX thread whenever the pane's set is resolved.
     */
    private TerminalHighlightService.PaneSelection highlightSelection(SithTermFxWidget pane) {
        return new TerminalHighlightService.PaneSelection() {
            @Override
            public String paneOverride() {
                return paneHighlightOverride.get(pane);
            }

            @Override
            public String connectionSetId() {
                return connectionHighlightSetId(pane);
            }
        };
    }

    /** The pane's connection level alone, as if the pane had no runtime choice. */
    private TerminalHighlightService.PaneSelection inheritedHighlightSelection(SithTermFxWidget pane) {
        return new TerminalHighlightService.PaneSelection() {
            @Override
            public String paneOverride() {
                return null;
            }

            @Override
            public String connectionSetId() {
                return connectionHighlightSetId(pane);
            }
        };
    }

    /**
     * The rule set of the pane's connection, preferring the saved connection with the same id so a change
     * saved in the Connection Manager applies to open panes (see
     * {@link TerminalHighlightService#connectionSetId}).
     */
    private @Nullable String connectionHighlightSetId(SithTermFxWidget pane) {
        ServerConnection paneConnection = highlightConnectionOf(pane);
        try {
            KorTTYApplication app = KorTTYApplication.getInstance();
            de.kortty.core.ConfigurationManager configManager = app != null ? app.getConfigManager() : null;
            return TerminalHighlightService.connectionSetId(paneConnection,
                configManager != null ? configManager::getConnectionById : null);
        } catch (RuntimeException e) {
            return paneConnection != null ? paneConnection.getHighlightRuleSetId() : null;
        }
    }

    /**
     * The connection a pane's session was opened for: a split to another server has its own, every
     * other pane (and one whose connector is not there yet) belongs to the tab's connection.
     */
    private ServerConnection highlightConnectionOf(@Nullable SithTermFxWidget pane) {
        TtyConnector connector = pane != null ? unwrapTerminalEffectConnector(pane.getTtyConnector()) : null;
        ServerConnection paneConnection = null;
        if (connector instanceof SshTtyConnector ssh) {
            paneConnection = ssh.getConnection();
        } else if (connector instanceof Mosh4jTtyConnector mosh) {
            paneConnection = mosh.getConnection();
        } else if (connector instanceof NativeMoshTtyConnector nativeMosh) {
            paneConnection = nativeMosh.getConnection();
        } else if (connector instanceof LocalShellTtyConnector local) {
            paneConnection = local.getConnection();
        } else if (connector instanceof SerialTtyConnector serial) {
            paneConnection = serial.getConnection();
        } else if (connector instanceof TelnetTtyConnector telnet) {
            paneConnection = telnet.getConnection();
        }
        return paneConnection != null ? paneConnection : connection;
    }

    /**
     * Highlight rules with an action matched new output in {@code widget} (see
     * {@link TerminalOutputHighlighter.TriggerSink}); FX thread. A pane closed or a tab cleaned up since
     * then is ignored.
     */
    private void onPaneHighlightTrigger(SithTermFxWidget widget, List<TerminalOutputHighlighter.LineMatch> matches) {
        BiConsumer<SithTermFxWidget, List<TerminalOutputHighlighter.LineMatch>> listener = highlightTriggerListener;
        if (listener == null || matches == null || matches.isEmpty() || !getOrderedWidgets().contains(widget)) {
            return;
        }
        try {
            listener.accept(widget, matches);
        } catch (RuntimeException e) {
            logger.debug("Handling a highlight trigger failed: {}", e.toString());
        }
    }

    /**
     * The screen row of {@code pane}'s cursor, 0 for the top row, or -1 when it is not known. The pane's
     * highlighter calls it while it holds the buffer lock, which is where the cursor may be read.
     */
    private static int cursorRowOf(SithTermFxWidget pane) {
        try {
            Terminal terminal = pane.getTerminal();
            return terminal != null ? terminal.getCursorY() - 1 : -1; // the cursor is 1-based
        } catch (RuntimeException e) {
            return -1;
        }
    }

    /**
     * Sets who is told, on the FX thread, that highlight rules with an action (a desktop notification or a
     * snippet to run) matched output that arrived in one of this tab's panes — never output written
     * locally, such as a project's restored screen or korTTY's own messages.
     */
    public void setHighlightTriggerListener(
            BiConsumer<SithTermFxWidget, List<TerminalOutputHighlighter.LineMatch>> listener) {
        highlightTriggerListener = listener;
    }

    /**
     * Makes everything {@code widget} shows now old output for the highlight triggers, after korTTY wrote
     * something into it that did not come from the session.
     */
    private void markHighlightBaseline(SithTermFxWidget widget) {
        TerminalOutputHighlighter highlighter = widget != null ? terminalHighlighters.get(widget) : null;
        if (highlighter == null) {
            return;
        }
        try {
            highlighter.markBaseline();
        } catch (RuntimeException e) {
            logger.warn("Keyword highlighting could not mark restored output as old: {}", e.toString());
        }
    }

    /**
     * Highlighting restyles cells without a model event, so a recording would only see the change
     * with the next output; take the frame now when a recording targets the pane.
     */
    private void recordRestyledTerminalRecordingSnapshot(SithTermFxWidget widget) {
        if (widget != null && terminalRecordingModelListeners.containsKey(widget)) {
            recordTerminalRecordingSnapshot(widget);
        }
    }

    private void releaseTerminalHighlighter(SithTermFxWidget widget) {
        if (widget == null) {
            return;
        }
        paneHighlightOverride.remove(widget);
        paneLastHighlightSet.remove(widget);
        pendingHighlightReports.remove(widget);
        TerminalOutputHighlighter highlighter = terminalHighlighters.remove(widget);
        if (highlighter == null) {
            return;
        }
        try {
            TerminalHighlightService service = terminalHighlightService();
            if (service != null) {
                service.detach(highlighter);
            } else {
                highlighter.close();
            }
        } catch (RuntimeException e) {
            logger.warn("Keyword highlighting could not be released from a terminal pane: {}", e.toString());
        }
    }

    private void releaseAllTerminalHighlighters() {
        for (SithTermFxWidget widget : new ArrayList<>(terminalHighlighters.keySet())) {
            releaseTerminalHighlighter(widget);
        }
        paneHighlightOverride.clear();
        paneLastHighlightSet.clear();
        pendingHighlightReports.clear();
    }

    /** The pane's runtime highlight choice: a set id, {@code "none"}, or {@code null} when it inherits. */
    public @Nullable String getPaneHighlightOverride(@Nullable SithTermFxWidget pane) {
        return pane != null ? paneHighlightOverride.get(pane) : null;
    }

    /**
     * Sets the pane's runtime highlight choice ({@code null} or blank = inherit) and moves the pane to
     * the set it now resolves to. Not persisted.
     */
    public void setPaneHighlightOverride(@Nullable SithTermFxWidget pane, @Nullable String setId) {
        if (pane == null) {
            return;
        }
        rememberShownHighlightSet(pane);
        if (setId == null || setId.isBlank()) {
            paneHighlightOverride.remove(pane);
        } else {
            paneHighlightOverride.put(pane, setId.trim());
        }
        TerminalHighlightService service = terminalHighlightService();
        TerminalOutputHighlighter highlighter = terminalHighlighters.get(pane);
        if (service != null && highlighter != null) {
            service.refresh(highlighter);
        }
        rememberShownHighlightSet(pane);
    }

    /** The id of the rule set the pane shows now, or {@code null} when it shows none. */
    public @Nullable String getEffectiveHighlightSetId(@Nullable SithTermFxWidget pane) {
        TerminalHighlightService service = terminalHighlightService();
        if (pane == null || service == null) {
            return null;
        }
        return service.resolveSetId(highlightSelection(pane));
    }

    /**
     * The id of the rule set the pane would show without a runtime choice of its own — its connection's,
     * else the global default — or {@code null}.
     */
    private @Nullable String getInheritedHighlightSetId(@Nullable SithTermFxWidget pane) {
        TerminalHighlightService service = terminalHighlightService();
        if (pane == null || service == null) {
            return null;
        }
        return service.resolveSetId(inheritedHighlightSelection(pane));
    }

    /** Keeps the set the pane shows now as the one the toggle switches back on. */
    private void rememberShownHighlightSet(SithTermFxWidget pane) {
        String shown = getEffectiveHighlightSetId(pane);
        if (shown != null) {
            paneLastHighlightSet.put(pane, shown);
        }
    }

    /** What the highlighting menus show for the pane: the master switch, the sets and the pane's set. */
    HighlightMenuSupport.State getHighlightMenuState(@Nullable SithTermFxWidget pane) {
        TerminalHighlightService service = terminalHighlightService();
        boolean paneAvailable = pane != null && terminalHighlighters.containsKey(pane);
        return HighlightMenuSupport.state(service, paneAvailable, paneAvailable ? getEffectiveHighlightSetId(pane) : null);
    }

    /**
     * Shows {@code setId} on the pane ({@value TerminalHighlightService#NONE_ID} for none), as picked in a
     * highlighting menu. Runtime only: neither the connection nor the settings change.
     */
    public void chooseHighlightSet(@Nullable SithTermFxWidget pane, @Nullable String setId, String source) {
        if (pane == null || setId == null || setId.isBlank() || !terminalHighlighters.containsKey(pane)) {
            return;
        }
        applyHighlightChoice(pane, setId, source);
    }

    /**
     * Switches the pane's highlighting off, or back on (see {@link HighlightToggle}), from the pane's
     * real state; empty when nothing changed (no pane, or the master switch is off).
     */
    public Optional<HighlightToggle.Choice> toggleHighlighting(@Nullable SithTermFxWidget pane, String source) {
        TerminalHighlightService service = terminalHighlightService();
        if (pane == null || service == null || service.isClosed() || !terminalHighlighters.containsKey(pane)) {
            return Optional.empty();
        }
        Optional<HighlightToggle.Choice> choice = HighlightToggle.toggle(service.isEnabled(),
            getEffectiveHighlightSetId(pane), paneLastHighlightSet.get(pane), getInheritedHighlightSetId(pane),
            service::isKnownSet);
        choice.ifPresent(decided -> applyHighlightChoice(pane, decided.paneOverride(), source));
        return choice;
    }

    /** Applies a runtime choice and reports the pane's new set once when it changed (class and source only). */
    private void applyHighlightChoice(SithTermFxWidget pane, @Nullable String paneOverride, String source) {
        String before = getEffectiveHighlightSetId(pane);
        setPaneHighlightOverride(pane, paneOverride);
        String after = getEffectiveHighlightSetId(pane);
        if (!Objects.equals(before, after)) {
            de.kortty.telemetry.Telemetry.track(de.kortty.telemetry.TelemetryEvents.TERMINAL_HIGHLIGHT_APPLIED,
                HighlightTelemetry.props(after, source));
        }
    }

    /** The pane's Highlighting submenu, or {@code null} while the highlighting service is not running. */
    private javafx.scene.control.Menu buildPaneHighlightMenu(SithTermFxWidget widget) {
        TerminalHighlightService service = terminalHighlightService();
        if (widget == null || service == null || service.isClosed()) {
            return null;
        }
        return HighlightMenuSupport.createPaneMenu(getHighlightMenuState(widget),
            () -> toggleHighlighting(widget, HighlightTelemetry.SOURCE_MENU),
            setId -> chooseHighlightSet(widget, setId, HighlightTelemetry.SOURCE_MENU),
            () -> Platform.runLater(() -> openHighlightRulesEditor(widget)));
    }

    /**
     * The pane menu's Manage Rule Sets…: the rule-set editor, opened on the set this pane shows. Saving
     * writes the settings and reloads the highlighting, so every pane follows at once.
     */
    private void openHighlightRulesEditor(SithTermFxWidget widget) {
        javafx.stage.Window owner = getScene() != null ? getScene().getWindow() : null;
        HighlightRulesDialog.showAndSave(owner, KorTTYApplication.getInstance(), getEffectiveHighlightSetId(widget));
    }

    private void installAgentShortcutEventDispatcher(SithTermFxWidget widget) {
        if (widget == null || widget.getTerminalPanel() == null || widget.getTerminalPanel().getCanvas() == null) {
            return;
        }
        Node canvas = widget.getTerminalPanel().getCanvas();
        if (Boolean.TRUE.equals(canvas.getProperties().get(AGENT_SHORTCUT_DISPATCHER_INSTALLED_KEY))) {
            return;
        }
        javafx.event.EventDispatcher originalDispatcher = canvas.getEventDispatcher();
        canvas.setEventDispatcher((event, tail) -> {
            if (event instanceof KeyEvent keyEvent) {
                if (keyEvent.isConsumed()) {
                    return keyEvent;
                }
                if (keyEvent.getEventType() == KeyEvent.KEY_PRESSED) {
                    if (handleTerminalAgentInputLock(widget, keyEvent)) {
                        return keyEvent;
                    }
                } else if (keyEvent.getEventType() == KeyEvent.KEY_TYPED) {
                    if (isTerminalAgentInputLockedFor(widget)
                        && (isAgentRunControlCharacter(keyEvent.getCharacter())
                            || isAgentPromptCharacter(widget, keyEvent.getCharacter()))) {
                        // Swallow stray run-control characters (Ctrl+C / Ctrl+R / Esc) so they do not
                        // reach the shell; ordinary typed text is buffered and forwarded as usual.
                        keyEvent.consume();
                        return keyEvent;
                    }
                    handleAgentShortcutKeyTyped(widget, keyEvent);
                }
            }
            return originalDispatcher.dispatchEvent(event, tail);
        });
        canvas.getProperties().put(AGENT_SHORTCUT_DISPATCHER_INSTALLED_KEY, Boolean.TRUE);
        logger.debug("Installed terminal AI canvas event dispatcher");
    }

    /**
     * Holds a key aimed at a pane that is pacing a paste (see {@link PasteInputHold}). Only keys whose
     * target lies inside a pane count; keys for the agent panel or other controls pass, and so do
     * keys for a text field inside the pane, such as the find bar: they never reach the session, and
     * Esc there closes the find bar instead of stopping the paste.
     *
     * @return whether the key was consumed
     */
    private boolean holdKeyWhilePacingPaste(KeyEvent event) {
        if (pasteInputHold.isIdle() || !(event.getTarget() instanceof Node target) || isInsideTextInput(target)) {
            return false;
        }
        return pasteInputHold.filter(findWidgetContainingNode(target), event);
    }

    private @Nullable SithTermFxWidget resolveWidgetForKeyEvent(@Nullable KeyEvent event) {
        if (event != null && event.getTarget() instanceof Node targetNode) {
            SithTermFxWidget widget = findWidgetContainingNode(targetNode);
            if (widget != null) {
                return widget;
            }
        }
        return splitPane != null ? splitPane.getFocusedWidget() : terminalWidget;
    }

    private @Nullable SithTermFxWidget findWidgetContainingNode(@Nullable Node targetNode) {
        if (targetNode == null || splitPane == null) {
            return null;
        }
        for (SithTermFxWidget widget : splitPane.getAllWidgets()) {
            if (isNodeWithin(targetNode, widget.getPane())) {
                return widget;
            }
            Node focusTarget = getPrimaryKeyEventTarget(widget);
            if (focusTarget != widget.getPane() && isNodeWithin(targetNode, focusTarget)) {
                return widget;
            }
            if (widget.getTerminalPanel() != null
                && isNodeWithin(targetNode, widget.getTerminalPanel().getCanvas())) {
                return widget;
            }
        }
        return null;
    }

    private boolean isNodeWithin(@Nullable Node targetNode, @Nullable Node ancestorNode) {
        Node current = targetNode;
        while (current != null && ancestorNode != null) {
            if (current == ancestorNode) {
                return true;
            }
            current = current.getParent();
        }
        return false;
    }

    private boolean isEventTargetWithinAgentActivityPanel(@Nullable KeyEvent event) {
        if (event == null || !(event.getTarget() instanceof Node targetNode)) {
            return false;
        }
        for (AgentDesignHost panel : terminalAgentActivityPanels.values()) {
            // Also the designs outside the panel itself: a chat column beside the terminal, the Spotlight.
            if (panel.ownsNode(targetNode)) {
                return true;
            }
        }
        return false;
    }

    private boolean handleTerminalAgentInputLock(@Nullable SithTermFxWidget widget, KeyEvent event) {
        if (event == null || event.isConsumed()) {
            return event != null && event.isConsumed();
        }
        if (!isTerminalAgentInputLockedFor(widget)) {
            return false;
        }
        if (event.getEventType() != KeyEvent.KEY_PRESSED) {
            return false;
        }
        // A design that draws into the terminal takes an open approval's answer (1, 2, 3) from here.
        AgentDesignHost designHost = widget != null ? terminalAgentActivityPanels.get(widget) : null;
        if (designHost != null && designHost.handlePromptKey(event)) {
            event.consume();
            return true;
        }
        if (!isAgentRunControlKey(event.getCode(), event.isControlDown(), event.isAltDown(), event.isMetaDown())) {
            // A run is active, but the user may keep composing the next command. Only the run-control
            // shortcuts are intercepted here; every other keystroke flows on to the shell and the
            // shortcut buffer so nothing the user types is silently dropped.
            return false;
        }
        TerminalAgentRunState state = resolveSelectedTerminalAgentRunState(widget);
        if (state == null) {
            // No run selected in the wrapper: nothing to control, let the key flow through.
            return false;
        }
        if (isAgentInputCancelShortcut(event.getCode(), event.isControlDown(), event.isAltDown(), event.isMetaDown())) {
            Runnable handler = state.cancelHandler;
            if (handler != null) {
                Platform.runLater(handler);
            }
        } else {
            Runnable handler = state.toggleDetailsHandler;
            if (handler != null) {
                Platform.runLater(handler);
            }
        }
        event.consume();
        return true;
    }

    /** Resolves the run state for the run currently selected in the widget's activity wrapper. */
    private @Nullable TerminalAgentRunState resolveSelectedTerminalAgentRunState(@Nullable SithTermFxWidget widget) {
        Map<String, TerminalAgentRunState> runs = widget != null ? terminalAgentRunStates.get(widget) : null;
        if (runs == null || runs.isEmpty()) {
            return null;
        }
        AgentDesignHost panel = terminalAgentActivityPanels.get(widget);
        String selectedRunId = panel != null ? panel.selectedRunId() : null;
        if (selectedRunId != null) {
            TerminalAgentRunState selected = runs.get(selectedRunId);
            if (selected != null) {
                return selected;
            }
        }
        return null;
    }

    private boolean isTerminalAgentInputLockedFor(@Nullable SithTermFxWidget widget) {
        return widget != null && hasTerminalAgentRuns(widget);
    }

    static boolean isAgentInputCancelShortcut(KeyCode code, boolean controlDown, boolean altDown, boolean metaDown) {
        return code == KeyCode.ESCAPE || (code == KeyCode.C && controlDown && !altDown && !metaDown);
    }

    /**
     * Run-control keys recognised while a terminal agent run is active: cancel (Esc / Ctrl+C) and
     * toggle-details (Ctrl+R). These are intercepted; every other key is passed through so the user
     * can keep typing the next command during a run without losing keystrokes.
     */
    static boolean isAgentRunControlKey(KeyCode code, boolean controlDown, boolean altDown, boolean metaDown) {
        return isAgentInputCancelShortcut(code, controlDown, altDown, metaDown)
            || (code == KeyCode.R && controlDown && !altDown && !metaDown);
    }

    /** Whether {@code character} answered an open approval of the pane's agent run (see AgentDesignHost). */
    private boolean isAgentPromptCharacter(@Nullable SithTermFxWidget widget, String character) {
        AgentDesignHost host = widget != null ? terminalAgentActivityPanels.get(widget) : null;
        return host != null && host.isPromptKeyCharacter(character);
    }

    /** Control characters used for run control that must not leak to the shell while a run is active. */
    static boolean isAgentRunControlCharacter(String character) {
        if (character == null || character.isEmpty()) {
            return false;
        }
        char c = character.charAt(0);
        return c == 3 || c == 18 || c == 27; // Ctrl+C, Ctrl+R, Esc
    }

    private void handleAgentShortcutKeyPressed(SithTermFxWidget widget, KeyEvent event) {
        if (event == null || event.isConsumed()) {
            return;
        }
        if (!isTerminalAgentShortcutEnabled() || terminalAgentShortcutHandler == null) {
            return;
        }

        StringBuilder buffer = agentShortcutBuffers.computeIfAbsent(widget, ignored -> new StringBuilder());
        if (event.getCode() == KeyCode.BACK_SPACE) {
            if (!buffer.isEmpty()) {
                buffer.setLength(buffer.length() - 1);
            }
            return;
        }
        if (event.getCode() == KeyCode.DELETE) {
            return;
        }
        if (event.getCode() == KeyCode.U && event.isControlDown() && !event.isAltDown() && !event.isMetaDown()) {
            buffer.setLength(0);
            return;
        }
        if (event.getCode() == KeyCode.TAB
            && !event.isControlDown() && !event.isAltDown() && !event.isMetaDown() && !event.isShiftDown()) {
            if (agentShortcutPromptReady && showAgentCompletion(widget, buffer)) {
                event.consume();
            }
            return;
        }
        if (event.getCode() != KeyCode.ENTER) {
            return;
        }
        if (hasAgentShortcutInputFilter(widget)) {
            // The connector byte stream contains keyboard input and clipboard paste. Let its filter
            // be the sole Enter/dispatch authority; this key path only resets the TAB/history buffer.
            buffer.setLength(0);
            agentShortcutPromptReady = false;
            return;
        }
        // Concurrent runs are supported: a new `agent ...` command must still be intercepted and
        // launched as an additional run (a new tab) even while another run is active. The per-widget
        // concurrency cap is enforced when the run is dispatched.

        String typedCommand = buffer.toString();
        String rawCommand = resolveAgentShortcutCommand(widget, typedCommand);
        buffer.setLength(0);
        agentShortcutPromptReady = false;
        String commandName = getTerminalAgentCommandName();
        boolean caseInsensitiveCommandName = isTerminalAgentCommandNameCaseInsensitive();
        if (!canInterceptBufferedAgentShortcut(rawCommand, commandName, caseInsensitiveCommandName)) {
            return;
        }

        TtyConnector connector = widget.getTtyConnector();
        if (connector == null || !connector.isConnected()) {
            return;
        }
        if (shouldLetRemoteShellHandleAgentShortcut(
            shouldPreferRemoteAgentShortcut(connector),
            rawCommand,
            commandName,
            caseInsensitiveCommandName)) {
            return;
        }
        logger.debug("Intercepting terminal AI shortcut from key event before shell execution");

        try {
            connector.write(clearInputLineSequence(unwrapTerminalEffectConnector(connector)));
        } catch (Exception e) {
            logger.debug("Failed to clear terminal line before AI shortcut interception: {}", e.getMessage());
        }
        event.consume();
        recordAgentInputHistory(typedCommand, commandName, caseInsensitiveCommandName);
        TerminalAgentRunContext runContext = createTerminalAgentRunContext(widget);
        Platform.runLater(() -> {
            TerminalAgentShortcutHandler handler = terminalAgentShortcutHandler;
            if (handler != null) {
                handler.handle(rawCommand, runContext);
            }
        });
    }

    /** The bytes that discard the shell's pending input line: Ctrl+U, or Escape for PowerShell/cmd.exe. */
    private static byte[] clearInputLineSequence(@Nullable TtyConnector connector) {
        if (connector instanceof LocalShellTtyConnector localShell) {
            return localShell.clearInputLineSequence();
        }
        return new byte[] {TerminalAgentShortcutInputFilter.CLEAR_INPUT_LINE};
    }

    private boolean hasAgentShortcutInputFilter(@Nullable SithTermFxWidget widget) {
        if (widget == null) {
            return false;
        }
        TtyConnector connector = unwrapTerminalEffectConnector(widget.getTtyConnector());
        return connector instanceof ObservableTtyConnector observableConnector
            && terminalAgentShortcutInputFilters.containsKey(observableConnector);
    }

    private boolean shouldInterceptFilteredAgentShortcut(
        @Nullable SithTermFxWidget widget,
        String rawCommand) {

        if (!isTerminalAgentShortcutEnabled() || terminalAgentShortcutHandler == null) {
            return false;
        }
        String commandName = getTerminalAgentCommandName();
        if (!canInterceptBufferedAgentShortcut(
            rawCommand,
            commandName,
            isTerminalAgentCommandNameCaseInsensitive())) {
            return false;
        }
        logger.debug("Intercepting terminal AI shortcut before shell execution");
        agentShortcutPromptReady = false;
        if (widget != null) {
            StringBuilder keyEventBuffer = agentShortcutBuffers.get(widget);
            if (keyEventBuffer != null) {
                keyEventBuffer.setLength(0);
            }
        }
        return true;
    }

    private void dispatchFilteredTerminalAgentShortcut(
        @Nullable SithTermFxWidget widget,
        String rawCommand) {

        String command = rawCommand != null ? rawCommand.trim() : "";
        Platform.runLater(() -> {
            TerminalAgentRunContext runContext = createTerminalAgentRunContext(widget);
            recordAgentInputHistory(
                command,
                getTerminalAgentCommandName(),
                isTerminalAgentCommandNameCaseInsensitive());
            TerminalAgentShortcutHandler handler = terminalAgentShortcutHandler;
            if (handler != null) {
                handler.handle(command, runContext);
            }
        });
    }

    /** Records the prompt part of an intercepted agent command into the persistent input history. */
    private void recordAgentInputHistory(String typedCommand, String commandName, boolean caseInsensitive) {
        try {
            // Record from the connector-filtered command. Unlike visible-screen reconstruction it has
            // no soft-wrap artifacts, and unlike KEY_TYPED it includes clipboard-pasted text.
            String prompt = TerminalAgentCompletionSupport.promptFromRaw(typedCommand, commandName, caseInsensitive);
            prompt = TerminalAgentCompletionSupport.sanitizeHistoryPrompt(prompt);
            if (prompt == null || prompt.isBlank()) {
                return;
            }
            var gsm = KorTTYApplication.getInstance().getGlobalSettingsManager();
            var gs = gsm != null ? gsm.getSettings() : null;
            if (gs == null) {
                return;
            }
            gs.addTerminalAgentInput(prompt);
            gsm.save();
        } catch (Exception e) {
            logger.debug("Could not record terminal agent input history: {}", e.getMessage());
        }
    }

    /** Shows the TAB-completion popup (command variants or prompt history). Returns true if handled. */
    private boolean showAgentCompletion(SithTermFxWidget widget, StringBuilder buffer) {
        if (agentCompletionPopup != null && agentCompletionPopup.isShowing()) {
            return true;
        }
        String commandName = getTerminalAgentCommandName();
        boolean caseInsensitive = isTerminalAgentCommandNameCaseInsensitive();
        String raw = buffer.toString();
        TerminalAgentCompletionSupport.TabContext context =
            TerminalAgentCompletionSupport.classify(raw, commandName, caseInsensitive);
        if (context == TerminalAgentCompletionSupport.TabContext.NONE) {
            return false;
        }
        TtyConnector connector = widget.getTtyConnector();
        if (connector == null || !connector.isConnected()) {
            return false;
        }
        Node canvas = widget.getTerminalPanel() != null ? widget.getTerminalPanel().getCanvas() : null;
        if (canvas == null) {
            return false;
        }
        boolean commandMode = context == TerminalAgentCompletionSupport.TabContext.COMMAND;
        java.util.List<TerminalAgentCompletionPopup.CompletionEntry> items = commandMode
            ? commandCompletionEntries(commandName)
            : terminalAgentInputHistoryEntries();
        if (items.isEmpty()) {
            return true; // consume TAB even when there is nothing to offer yet
        }
        if (agentCompletionPopup == null) {
            agentCompletionPopup = new TerminalAgentCompletionPopup();
        }
        if (!commandMode) {
            // History mode is user-resizable; restore the persisted size and persist changes.
            var gs = resolveGlobalSettings();
            int width = gs != null ? gs.getTerminalAgentHistoryPopupWidth() : 460;
            int height = gs != null ? gs.getTerminalAgentHistoryPopupHeight() : 260;
            agentCompletionPopup.setHistoryGeometry(width, height, this::saveAgentHistoryPopupGeometry);
        }
        agentCompletionPopup.show(
            canvas,
            items,
            selected -> applyAgentCompletion(widget, buffer, commandMode, raw, selected),
            () -> Platform.runLater(canvas::requestFocus),
            commandMode ? null : this::removeAgentInputHistoryEntry,
            commandMode ? null : this::clearAgentInputHistory);
        return true;
    }

    private static de.kortty.model.GlobalSettings resolveGlobalSettings() {
        try {
            var gsm = KorTTYApplication.getInstance().getGlobalSettingsManager();
            return gsm != null ? gsm.getSettings() : null;
        } catch (Exception e) {
            return null;
        }
    }

    /** Persists a user-chosen TAB history popup size so it survives restarts. */
    private void saveAgentHistoryPopupGeometry(double width, double height) {
        try {
            var gsm = KorTTYApplication.getInstance().getGlobalSettingsManager();
            var gs = gsm != null ? gsm.getSettings() : null;
            if (gs == null) {
                return;
            }
            gs.setTerminalAgentHistoryPopupWidth((int) Math.round(width));
            gs.setTerminalAgentHistoryPopupHeight((int) Math.round(height));
            gsm.save();
        } catch (Exception e) {
            logger.debug("Could not persist terminal agent history popup geometry: {}", e.getMessage());
        }
    }

    /** Removes a single prompt from the persistent terminal agent input history. */
    private void removeAgentInputHistoryEntry(String prompt) {
        try {
            var gsm = KorTTYApplication.getInstance().getGlobalSettingsManager();
            var gs = gsm != null ? gsm.getSettings() : null;
            if (gs == null) {
                return;
            }
            if (gs.removeTerminalAgentInput(prompt)) {
                gsm.save();
            }
        } catch (Exception e) {
            logger.debug("Could not remove terminal agent input history entry: {}", e.getMessage());
        }
    }

    /** Clears the entire persistent terminal agent input history. */
    private void clearAgentInputHistory() {
        try {
            var gsm = KorTTYApplication.getInstance().getGlobalSettingsManager();
            var gs = gsm != null ? gsm.getSettings() : null;
            if (gs == null) {
                return;
            }
            gs.clearTerminalAgentInputHistory();
            gsm.save();
        } catch (Exception e) {
            logger.debug("Could not clear terminal agent input history: {}", e.getMessage());
        }
    }

    private void applyAgentCompletion(SithTermFxWidget widget, StringBuilder buffer,
                                      boolean commandMode, String raw, String selected) {
        if (selected == null) {
            return;
        }
        TtyConnector connector = widget.getTtyConnector();
        if (connector == null || !connector.isConnected()) {
            return;
        }
        String toSend;
        if (commandMode) {
            String suffix = TerminalAgentCompletionSupport.completionSuffix(raw.strip(), selected);
            toSend = suffix.isEmpty() ? " " : suffix;
        } else {
            toSend = selected;
        }
        try {
            connector.write(toSend);
            buffer.append(toSend);
        } catch (Exception e) {
            logger.debug("Failed to send AI completion to terminal: {}", e.getMessage());
        }
    }

    private java.util.List<TerminalAgentCompletionPopup.CompletionEntry> commandCompletionEntries(String commandName) {
        java.util.List<TerminalAgentCompletionPopup.CompletionEntry> entries = new java.util.ArrayList<>();
        for (String option : TerminalAgentCompletionSupport.commandOptions(commandName)) {
            entries.add(TerminalAgentCompletionPopup.CompletionEntry.of(option));
        }
        return entries;
    }

    private java.util.List<TerminalAgentCompletionPopup.CompletionEntry> terminalAgentInputHistoryEntries() {
        try {
            var gsm = KorTTYApplication.getInstance().getGlobalSettingsManager();
            var gs = gsm != null ? gsm.getSettings() : null;
            if (gs == null) {
                return java.util.List.of();
            }
            // Migrate the stored history in place: sanitize each prompt (dropping shell noise) and
            // collapse whitespace-only duplicates into the cleanest variant. This removes terminal
            // line-wrap corruption ("nur" stored as "nu r") whenever a clean copy exists, and is
            // self-healing once the command is re-run cleanly. Persist the cleaned list once so the
            // stored value matches what is displayed/inserted and junk is gone for good.
            java.util.List<de.kortty.model.TerminalAgentInputHistoryEntry> stored =
                gs.getTerminalAgentInputHistoryEntries();
            java.util.List<de.kortty.model.TerminalAgentInputHistoryEntry> cleaned =
                TerminalAgentCompletionSupport.dedupHistoryEntries(stored);
            if (!TerminalAgentCompletionSupport.sameHistoryEntries(stored, cleaned)) {
                gs.setTerminalAgentInputHistory(cleaned);
                try {
                    gsm.save();
                } catch (Exception ignored) {
                    // best-effort migration; the cleaned list is still used for this popup
                }
            }
            java.util.List<TerminalAgentCompletionPopup.CompletionEntry> entries = new java.util.ArrayList<>();
            for (de.kortty.model.TerminalAgentInputHistoryEntry entry : cleaned) {
                entries.add(new TerminalAgentCompletionPopup.CompletionEntry(
                    entry.getPrompt(),                                  // value: full prompt inserted/run on selection
                    shortenAgentHistoryDisplay(entry.getPrompt()),      // primary: shortened for the row
                    formatAgentHistoryTimestamp(entry.getLastUsedEpochMillis())));
            }
            return entries;
        } catch (Exception e) {
            return java.util.List.of();
        }
    }

    /** Max characters of a history prompt shown in the TAB popup before it is shortened with an ellipsis. */
    static final int AGENT_HISTORY_DISPLAY_MAX_CHARS = 60;

    /**
     * Shortens a history prompt for display in the TAB popup: prompts longer than
     * {@link #AGENT_HISTORY_DISPLAY_MAX_CHARS} characters are cut and an ellipsis is appended, so a row
     * never runs off the popup. The full prompt is still stored and inserted on selection.
     */
    static String shortenAgentHistoryDisplay(String prompt) {
        if (prompt == null) {
            return "";
        }
        String text = prompt.strip();
        if (text.length() <= AGENT_HISTORY_DISPLAY_MAX_CHARS) {
            return text;
        }
        return text.substring(0, AGENT_HISTORY_DISPLAY_MAX_CHARS).stripTrailing() + "…";
    }

    private static final java.time.format.DateTimeFormatter AGENT_HISTORY_TIMESTAMP_FORMAT =
        java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    /** Formats a last-used epoch-millis timestamp for display next to a history entry, or "" if unset. */
    static String formatAgentHistoryTimestamp(long epochMillis) {
        if (epochMillis <= 0) {
            return "";
        }
        return java.time.Instant.ofEpochMilli(epochMillis)
            .atZone(java.time.ZoneId.systemDefault())
            .format(AGENT_HISTORY_TIMESTAMP_FORMAT);
    }

    private String resolveAgentShortcutCommand(SithTermFxWidget widget, String bufferedCommand) {
        String trimmed = bufferedCommand != null ? bufferedCommand.trim() : "";
        String commandName = getTerminalAgentCommandName();
        boolean caseInsensitiveCommandName = isTerminalAgentCommandNameCaseInsensitive();
        TerminalAgentCommandSupport.Invocation bufferedInvocation =
            TerminalAgentCommandSupport.parseShortcut(trimmed, commandName, caseInsensitiveCommandName);
        try {
            String screenLines = widget != null && widget.getTerminalTextBuffer() != null
                ? widget.getTerminalTextBuffer().getScreenLines()
                : "";
            String visibleCommand = extractAgentShortcutFromVisibleScreen(
                screenLines,
                commandName,
                caseInsensitiveCommandName);
            if (visibleCommand != null && shouldUseVisibleAgentShortcut(
                visibleCommand,
                trimmed,
                bufferedInvocation,
                commandName,
                caseInsensitiveCommandName)) {
                return visibleCommand;
            }
        } catch (Exception e) {
            logger.debug("Failed to resolve visible AI shortcut command: {}", e.getMessage());
        }
        return trimmed;
    }

    private void handleAgentShortcutKeyTyped(SithTermFxWidget widget, KeyEvent event) {
        if (event == null || event.isConsumed()) {
            return;
        }
        if (!isTerminalAgentShortcutEnabled() || terminalAgentShortcutHandler == null) {
            return;
        }
        if (!shouldBufferAgentShortcutKeyTyped(
            event.getCharacter(),
            event.isControlDown(),
            event.isAltDown(),
            event.isMetaDown())) {
            return;
        }
        agentShortcutBuffers.computeIfAbsent(widget, ignored -> new StringBuilder()).append(event.getCharacter());
    }

    static boolean shouldBufferAgentShortcutKeyTyped(
        String character,
        boolean controlDown,
        boolean altDown,
        boolean metaDown) {

        if (controlDown || altDown || metaDown || character == null || character.isEmpty()) {
            return false;
        }
        char first = character.charAt(0);
        return first != '\r'
            && first != '\n'
            && first != '\b'
            && first != 127
            && first >= 32;
    }

    private boolean canInterceptAgentShortcut(String rawCommand) {
        return canInterceptAgentShortcut(rawCommand, agentShortcutPromptReady);
    }

    private boolean canInterceptAgentShortcut(String rawCommand, boolean promptReady) {
        if (rawCommand == null || rawCommand.isBlank()) {
            return false;
        }
        String commandName = getTerminalAgentCommandName();
        return canInterceptAgentShortcut(
            rawCommand,
            promptReady,
            commandName,
            isTerminalAgentCommandNameCaseInsensitive());
    }

    static boolean canInterceptAgentShortcut(String rawCommand, boolean promptReady, String commandName) {
        return canInterceptAgentShortcut(rawCommand, promptReady, commandName, false);
    }

    static boolean canInterceptAgentShortcut(
        String rawCommand,
        boolean promptReady,
        String commandName,
        boolean caseInsensitiveCommandName) {
        if (rawCommand == null || rawCommand.isBlank() || !promptReady) {
            return false;
        }
        return canInterceptBufferedAgentShortcut(rawCommand, commandName, caseInsensitiveCommandName);
    }

    static boolean canInterceptBufferedAgentShortcut(String rawCommand, String commandName) {
        return canInterceptBufferedAgentShortcut(rawCommand, commandName, false);
    }

    static boolean canInterceptBufferedAgentShortcut(
        String rawCommand,
        String commandName,
        boolean caseInsensitiveCommandName) {
        if (rawCommand == null || rawCommand.isBlank()) {
            return false;
        }
        return TerminalAgentCommandSupport.parseShortcut(rawCommand, commandName, caseInsensitiveCommandName) != null;
    }

    static boolean shouldLetRemoteShellHandleAgentShortcut(
        boolean remoteShortcutConfigured,
        String rawCommand,
        String commandName) {
        return shouldLetRemoteShellHandleAgentShortcut(remoteShortcutConfigured, rawCommand, commandName, false);
    }

    static boolean shouldLetRemoteShellHandleAgentShortcut(
        boolean remoteShortcutConfigured,
        String rawCommand,
        String commandName,
        boolean caseInsensitiveCommandName) {
        if (!remoteShortcutConfigured || !canInterceptBufferedAgentShortcut(rawCommand, commandName, caseInsensitiveCommandName)) {
            return false;
        }
        return !caseInsensitiveCommandName || canInterceptBufferedAgentShortcut(rawCommand, commandName, false);
    }

    private boolean isTerminalAgentShortcutEnabled() {
        try {
            var gsm = KorTTYApplication.getInstance().getGlobalSettingsManager();
            var gs = gsm != null ? gsm.getSettings() : null;
            return gs == null || gs.isAiFeaturesEnabled();
        } catch (Exception e) {
            return true;
        }
    }

    /** Whether the KI-Agent is switched off for this view's connection (Connection Manager → AI). */
    private boolean isAiAgentDisabledForConnection() {
        try {
            var configManager = KorTTYApplication.getInstance().getConfigManager();
            return configManager != null ? configManager.isAiAgentDisabled(connection)
                : connection != null && connection.isAiAgentDisabled();
        } catch (Exception e) {
            return connection != null && connection.isAiAgentDisabled();
        }
    }

    private boolean isTerminalAgentExecutionEnabled() {
        try {
            var gsm = KorTTYApplication.getInstance().getGlobalSettingsManager();
            var gs = gsm != null ? gsm.getSettings() : null;
            return gs == null || gs.isTerminalAgentExecutionEnabled();
        } catch (Exception e) {
            return true;
        }
    }

    private String getTerminalAgentCommandName() {
        try {
            var gsm = KorTTYApplication.getInstance().getGlobalSettingsManager();
            var gs = gsm != null ? gsm.getSettings() : null;
            return TerminalAgentCommandSupport.normalizeCommandName(
                gs != null ? gs.getTerminalAgentCommandName() : null);
        } catch (Exception e) {
            return TerminalAgentCommandSupport.DEFAULT_COMMAND_NAME;
        }
    }

    private boolean isTerminalAgentCommandNameCaseInsensitive() {
        try {
            var gsm = KorTTYApplication.getInstance().getGlobalSettingsManager();
            var gs = gsm != null ? gsm.getSettings() : null;
            return gs != null && gs.isTerminalAgentCommandNameCaseInsensitive();
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Clears the local agent-shortcut input buffer for the widget owning {@code sourceConnector} once
     * a bare shell prompt (no typed input) is on screen, so a stale "agent ..." entry from a finished
     * command cannot make a later TAB falsely offer the prompt history.
     */
    private void clearAgentShortcutBufferForFreshPrompt(SshTtyConnector sourceConnector) {
        SithTermFxWidget widget = findWidgetForConnector(sourceConnector);
        if (widget == null) {
            return;
        }
        Platform.runLater(() -> {
            StringBuilder buffer = agentShortcutBuffers.get(widget);
            if (buffer != null && !buffer.isEmpty()) {
                buffer.setLength(0);
            }
        });
    }

    private void recordAgentShortcutPromptSignal(SshTtyConnector sourceConnector, String data) {
        if (data == null || data.isEmpty()) {
            return;
        }
        processTerminalAgentOscSignal(
            terminalAgentOscBuffers,
            sourceConnector,
            data,
            payload -> dispatchTerminalAgentOscPayload(sourceConnector, payload));
        Boolean markedPromptReady = promptReadinessFromOsc133(data, TerminalView::isShellIntegrationEnabled);
        if (markedPromptReady != null) {
            agentShortcutPromptReady = markedPromptReady;
        }

        synchronized (agentShortcutPromptTail) {
            agentShortcutPromptTail.append(data);
            int overflow = agentShortcutPromptTail.length() - 2048;
            if (overflow > 0) {
                agentShortcutPromptTail.delete(0, overflow);
            }
            String lastLine = extractLastVisibleLine(agentShortcutPromptTail.toString());
            if (!lastLine.isBlank()) {
                if (looksLikeShellPrompt(lastLine)) {
                    agentShortcutPromptReady = true;
                    // A bare shell prompt with no typed input is showing: drop any stale local input
                    // buffer so a TAB here cannot resurrect a previous "agent ..." line and wrongly
                    // offer the history. The buffer refills as the user types the next command.
                    clearAgentShortcutBufferForFreshPrompt(sourceConnector);
                } else if (shouldResetPromptReady(lastLine, hasPendingAgentShortcutInput())) {
                    agentShortcutPromptReady = false;
                }
            }
        }
    }

    /**
     * What the OSC 133 marks in a chunk of raw SSH output say about the shell's prompt, for the AI
     * Agent's commands and the close question: {@code true} when the chunk's last mark is a prompt
     * mark (A or B), {@code false} when it is a command start (C), and {@code null} when the chunk
     * has neither or shell integration is off. Then only the prompt's text tells ({@link
     * #looksLikeShellPrompt}). The last mark decides because a short command's start, output, end
     * and the next prompt often arrive in one chunk. The setting is read only for a chunk with a
     * mark in it, so plain output never touches the settings.
     */
    static @Nullable Boolean promptReadinessFromOsc133(@Nullable String data, BooleanSupplier shellIntegrationEnabled) {
        if (data == null || !data.contains(OSC_133_PREFIX)) {
            return null;
        }
        int prompt = Math.max(data.lastIndexOf(OSC_133_PREFIX + 'A'), data.lastIndexOf(OSC_133_PREFIX + 'B'));
        int command = data.lastIndexOf(OSC_133_PREFIX + 'C');
        if ((prompt < 0 && command < 0) || !shellIntegrationEnabled.getAsBoolean()) {
            return null;
        }
        return prompt > command;
    }

    /**
     * Receives the {@code ESC ] 777 ; korTTY-agent ; kind ; cwd ; prompt} sequences that the shell
     * startup hook ({@link #buildTerminalAgentShellStartupCommand}) prints for the agent aliases, and
     * hands each complete payload to {@code dispatcher}, which starts an AI agent run.
     *
     * <p>These sequences arrive in the same stream as everything else the server sends. On a
     * connector without that hook they can only be remote output (a file shown with {@code cat}, a
     * login banner, a hostile server) and would start an agent run with a prompt and inline options
     * such as {@code root=true} chosen by the remote side. They are therefore honoured only while the
     * hook is configured, and otherwise not even buffered.
     */
    static void processTerminalAgentOscSignal(
            Map<SshTtyConnector, StringBuilder> buffers,
            SshTtyConnector sourceConnector,
            String data,
            Consumer<String> dispatcher) {
        if (sourceConnector == null || !sourceConnector.hasShellStartupCommandConfigured()) {
            return;
        }
        StringBuilder terminalAgentOscBuffer = buffers.computeIfAbsent(
            sourceConnector,
            ignored -> new StringBuilder());
        synchronized (terminalAgentOscBuffer) {
            terminalAgentOscBuffer.append(data);
            while (true) {
                String prefix = "\u001B]777;korTTY-agent;";
                int start = terminalAgentOscBuffer.indexOf(prefix);
                if (start < 0) {
                    trimTerminalAgentOscBuffer(terminalAgentOscBuffer);
                    return;
                }
                int bellEnd = terminalAgentOscBuffer.indexOf("\u0007", start);
                int stEnd = terminalAgentOscBuffer.indexOf("\u001B\\", start);
                int end = -1;
                int terminatorLength = 0;
                if (bellEnd >= 0 && (stEnd < 0 || bellEnd < stEnd)) {
                    end = bellEnd;
                    terminatorLength = 1;
                } else if (stEnd >= 0) {
                    end = stEnd;
                    terminatorLength = 2;
                }
                if (end < 0) {
                    if (start > 0) {
                        terminalAgentOscBuffer.delete(0, start);
                    }
                    trimTerminalAgentOscBuffer(terminalAgentOscBuffer);
                    return;
                }
                String payload = terminalAgentOscBuffer.substring(start + prefix.length(), end);
                terminalAgentOscBuffer.delete(0, end + terminatorLength);
                dispatcher.accept(payload);
            }
        }
    }

    private static void trimTerminalAgentOscBuffer(StringBuilder terminalAgentOscBuffer) {
        int maxLength = 4096;
        if (terminalAgentOscBuffer.length() > maxLength) {
            terminalAgentOscBuffer.delete(0, terminalAgentOscBuffer.length() - maxLength);
        }
    }

    private void dispatchTerminalAgentOscPayload(SshTtyConnector sourceConnector, String payload) {
        int separator = payload.indexOf(';');
        if (separator <= 0 || separator >= payload.length() - 1) {
            logger.debug("Ignoring malformed terminal AI OSC payload");
            return;
        }
        String kind = payload.substring(0, separator);
        int cwdSeparator = payload.indexOf(';', separator + 1);
        String encodedPrompt = cwdSeparator > separator
            ? payload.substring(cwdSeparator + 1)
            : payload.substring(separator + 1);
        String rawCommand = buildTerminalAgentRawCommandFromOscPayload(kind, encodedPrompt, getTerminalAgentCommandName());
        if (rawCommand == null) {
            logger.debug("Ignoring unsupported terminal AI OSC payload kind='{}'", kind);
            return;
        }
        String workingDirectory = SshTtyConnector.extractWorkingDirectoryFromAgentOscPayload(payload);
        sourceConnector.updateCurrentRemoteDirectoryHint(workingDirectory);
        logger.debug("Received terminal AI OSC shortcut kind='{}'", kind);
        TerminalAgentRunContext runContext = createTerminalAgentRunContext(sourceConnector, workingDirectory);
        Platform.runLater(() -> {
            recordAgentInputHistory(
                rawCommand,
                getTerminalAgentCommandName(),
                isTerminalAgentCommandNameCaseInsensitive());
            TerminalAgentShortcutHandler handler = terminalAgentShortcutHandler;
            if (handler != null) {
                handler.handle(rawCommand, runContext);
            }
        });
    }

    private boolean hasPendingAgentShortcutInput() {
        return agentShortcutBuffers.values().stream()
            .anyMatch(buffer -> buffer != null && !buffer.isEmpty());
    }

    private Node getPrimaryKeyEventTarget(SithTermFxWidget widget) {
        if (widget.getTerminalPanel() != null && widget.getTerminalPanel().getCanvas() != null) {
            return widget.getTerminalPanel().getCanvas();
        }
        Node preferred = widget.getPreferredFocusableNode();
        return preferred != null ? preferred : widget.getPane();
    }

    private boolean hasVisiblePromptForCommand(SithTermFxWidget widget, String rawCommand) {
        if (widget == null || rawCommand == null || rawCommand.isBlank()) {
            return false;
        }
        try {
            String screenLines = widget.getTerminalTextBuffer() != null
                ? widget.getTerminalTextBuffer().getScreenLines()
                : "";
            String lastVisibleLine = extractLastVisibleLine(screenLines);
            return hasVisiblePromptForCommand(lastVisibleLine, rawCommand);
        } catch (Exception e) {
            logger.debug("Failed to inspect visible terminal prompt for AI shortcut interception: {}", e.getMessage());
            return false;
        }
    }

    static boolean hasVisiblePromptForCommand(String lastVisibleLine, String rawCommand) {
        if (lastVisibleLine == null || lastVisibleLine.isBlank()) {
            return false;
        }
        if (looksLikeShellPrompt(lastVisibleLine)) {
            return true;
        }
        if (rawCommand == null || rawCommand.isBlank()) {
            return false;
        }

        String normalizedLine = lastVisibleLine.stripTrailing();
        String normalizedCommand = rawCommand.trim();
        if (!normalizedLine.endsWith(normalizedCommand)) {
            return false;
        }

        String promptPrefix = normalizedLine.substring(0, normalizedLine.length() - normalizedCommand.length())
            .stripTrailing();
        return looksLikeShellPrompt(promptPrefix);
    }

    static String extractAgentShortcutFromVisibleLine(String lastVisibleLine, String commandName) {
        return extractAgentShortcutFromVisibleLine(lastVisibleLine, commandName, false);
    }

    static String extractAgentShortcutFromVisibleLine(
        String lastVisibleLine,
        String commandName,
        boolean caseInsensitiveCommandName) {
        if (lastVisibleLine == null || lastVisibleLine.isBlank()) {
            return null;
        }
        String normalizedLine = lastVisibleLine.stripTrailing();
        String normalizedCommandName = TerminalAgentCommandSupport.normalizeCommandName(commandName);
        for (int index = 0; index < normalizedLine.length(); index++) {
            if (index > 0 && !Character.isWhitespace(normalizedLine.charAt(index - 1))) {
                continue;
            }
            String candidate = normalizedLine.substring(index).trim();
            if (!startsWithAgentShortcut(candidate, normalizedCommandName, caseInsensitiveCommandName)) {
                continue;
            }
            if (TerminalAgentCommandSupport.parseShortcut(candidate, normalizedCommandName, caseInsensitiveCommandName) == null) {
                continue;
            }
            if (index == 0 || looksLikeShellPrompt(normalizedLine.substring(0, index).stripTrailing())) {
                return candidate;
            }
        }
        return null;
    }

    static String extractAgentShortcutFromVisibleScreen(
        String screenLines,
        String commandName,
        boolean caseInsensitiveCommandName) {

        String normalized = screenLines != null
            ? stripTerminalControlSequences(screenLines).replace("\r\n", "\n").replace('\r', '\n')
            : "";
        String[] lines = normalized.split("\n", -1);
        for (int start = lines.length - 1; start >= 0; start--) {
            StringBuilder candidate = new StringBuilder();
            for (int index = start; index < lines.length; index++) {
                String line = lines[index] != null ? lines[index].strip() : "";
                if (line.isBlank()) {
                    continue;
                }
                if (!candidate.isEmpty()) {
                    candidate.append(' ');
                }
                candidate.append(line);
            }
            String command = extractAgentShortcutFromVisibleLine(
                candidate.toString(),
                commandName,
                caseInsensitiveCommandName);
            if (command != null) {
                return command;
            }
        }
        return null;
    }

    private static boolean shouldUseVisibleAgentShortcut(
        String visibleCommand,
        String bufferedCommand,
        TerminalAgentCommandSupport.Invocation bufferedInvocation,
        String commandName,
        boolean caseInsensitiveCommandName) {

        TerminalAgentCommandSupport.Invocation visibleInvocation =
            TerminalAgentCommandSupport.parseShortcut(visibleCommand, commandName, caseInsensitiveCommandName);
        if (visibleInvocation == null) {
            return false;
        }
        if (bufferedInvocation == null) {
            return true;
        }
        if (visibleCommand.trim().length() <= (bufferedCommand != null ? bufferedCommand.trim().length() : 0)) {
            return false;
        }
        return visibleInvocation.kind() == bufferedInvocation.kind()
            && Objects.equals(visibleInvocation.profileName(), bufferedInvocation.profileName())
            && visibleInvocation.askConfirmationBeforeEveryCommand() == bufferedInvocation.askConfirmationBeforeEveryCommand()
            && visibleInvocation.autoApproveRootCommands() == bufferedInvocation.autoApproveRootCommands();
    }

    private static boolean startsWithAgentShortcut(
        String candidate,
        String commandName,
        boolean caseInsensitiveCommandName) {
        if (candidate == null || candidate.isBlank()) {
            return false;
        }
        String normalizedCandidate = caseInsensitiveCommandName
            ? candidate.toLowerCase(java.util.Locale.ROOT)
            : candidate;
        String normalizedCommandName = TerminalAgentCommandSupport.normalizeCommandName(commandName);
        if (caseInsensitiveCommandName) {
            normalizedCommandName = normalizedCommandName.toLowerCase(java.util.Locale.ROOT);
        }
        return normalizedCandidate.equals(normalizedCommandName)
            || normalizedCandidate.startsWith(normalizedCommandName + " ")
            || normalizedCandidate.startsWith(normalizedCommandName + ":")
            || normalizedCandidate.startsWith(normalizedCommandName + "(")
            || normalizedCandidate.startsWith(normalizedCommandName + "-ask ")
            || normalizedCandidate.startsWith(normalizedCommandName + "-ask:")
            || normalizedCandidate.startsWith(normalizedCommandName + "-plan ")
            || normalizedCandidate.startsWith(normalizedCommandName + "-plan:")
            || normalizedCandidate.startsWith(normalizedCommandName + "-plan(");
    }

    static String extractLastVisibleLine(String value) {
        String normalized = stripTerminalControlSequences(value)
            .replace("\r\n", "\n")
            .replace('\r', '\n');
        int index = normalized.lastIndexOf('\n');
        return index >= 0 ? normalized.substring(index + 1).trim() : normalized.trim();
    }

    private static String stripTerminalControlSequences(String value) {
        return (value != null ? value : "")
            .replaceAll("\\u001B\\[[;?0-9]*[ -/]*[@-~]", "")
            .replaceAll("\\u001B\\].*?(\\u0007|\\u001B\\\\)", "");
    }

    static @Nullable String extractWorkingDirectoryFromPromptLine(String line, String homeDirectory) {
        String normalized = line != null ? line.stripTrailing() : "";
        String prompt = extractPromptPrefixFromVisibleLine(normalized);
        if (prompt.isBlank()) {
            return null;
        }
        String beforePrompt = prompt.substring(0, prompt.length() - 1).stripTrailing();
        String windowsDirectory = extractNativeWindowsWorkingDirectory(beforePrompt);
        if (windowsDirectory != null) {
            return windowsDirectory;
        }
        String candidate = extractWorkingDirectoryCandidate(beforePrompt);
        if (candidate.isBlank()) {
            return null;
        }
        if (isAbsoluteWorkingDirectorySyntax(candidate)) {
            return candidate;
        }
        if ("~".equals(candidate)) {
            return homeDirectory != null && homeDirectory.startsWith("/") ? homeDirectory : null;
        }
        if (candidate.startsWith("~/")) {
            return homeDirectory != null && homeDirectory.startsWith("/")
                ? homeDirectory + candidate.substring(1)
                : null;
        }
        return null;
    }

    private static @Nullable String extractNativeWindowsWorkingDirectory(String beforePrompt) {
        String candidate = beforePrompt != null ? beforePrompt.strip() : "";
        if (candidate.regionMatches(true, 0, "PS ", 0, 3)) {
            candidate = candidate.substring(3).stripLeading();
        }
        return isAbsoluteWorkingDirectorySyntax(candidate) && !candidate.startsWith("/")
            ? candidate
            : null;
    }

    private static String extractWorkingDirectoryCandidate(String beforePrompt) {
        String normalized = beforePrompt != null ? beforePrompt.strip() : "";
        if (normalized.isBlank()) {
            return "";
        }
        int separator = normalized.lastIndexOf(':');
        if (separator >= 0 && separator + 1 < normalized.length()) {
            return stripPromptDirectoryDecorations(normalized.substring(separator + 1).strip());
        }
        if (normalized.endsWith("]") || normalized.endsWith(")")) {
            normalized = normalized.substring(0, normalized.length() - 1).stripTrailing();
        }
        int whitespace = lastWhitespaceIndex(normalized);
        if (whitespace < 0 || whitespace + 1 >= normalized.length()) {
            return "";
        }
        return stripPromptDirectoryDecorations(normalized.substring(whitespace + 1).strip());
    }

    private static int lastWhitespaceIndex(String value) {
        for (int i = value.length() - 1; i >= 0; i--) {
            if (Character.isWhitespace(value.charAt(i))) {
                return i;
            }
        }
        return -1;
    }

    private static String stripPromptDirectoryDecorations(String candidate) {
        String stripped = candidate != null ? candidate.strip() : "";
        while (!stripped.isEmpty() && (stripped.endsWith("]") || stripped.endsWith(")"))) {
            stripped = stripped.substring(0, stripped.length() - 1).stripTrailing();
        }
        return stripped;
    }

    static @Nullable String extractWorkingDirectoryFromVisibleScreen(String screenLines, String homeDirectory) {
        String normalized = screenLines != null
            ? screenLines.replace("\r\n", "\n").replace('\r', '\n')
            : "";
        String[] lines = normalized.split("\n", -1);
        for (int i = lines.length - 1; i >= 0; i--) {
            String directory = extractWorkingDirectoryFromPromptLine(lines[i], homeDirectory);
            if (directory != null) {
                return directory;
            }
        }
        return null;
    }

    /** Result of comparing the visible prompt's identity against the tab's original identity. */
    enum SessionIdentityVerdict { NATIVE_CONFIRMED, FOREIGN, UNKNOWN }

    // Matches the leading user@host of common prompts, tolerating a "(venv) " decoration and a
    // leading "[": daniel@fedora:~$, [root@host ~]#, (venv) daniel@fedora:~$, daniel@MacBook ~ %.
    private static final java.util.regex.Pattern PROMPT_USER_HOST_PATTERN =
        java.util.regex.Pattern.compile(
            "^(?:\\([^)]*\\)\\s*)?\\[?([A-Za-z_][A-Za-z0-9._-]*)@([A-Za-z0-9][A-Za-z0-9.-]*)");

    /**
     * Judges from the LAST non-blank visible line whether the session still runs as the expected
     * identity. Only the last line is inspected on purpose: lines above may show the pre-{@code su}
     * prompt of the original user and must not confirm the native identity.
     */
    static SessionIdentityVerdict evaluatePromptSessionIdentity(
        String screenLines, @Nullable String expectedUser, @Nullable String expectedHost) {

        String lastLine = lastNonBlankVisibleLine(screenLines);
        if (lastLine == null) {
            return SessionIdentityVerdict.UNKNOWN;
        }
        String prompt = extractPromptPrefixFromVisibleLine(lastLine);
        if (prompt.isBlank()) {
            return SessionIdentityVerdict.UNKNOWN;
        }
        String promptUser = extractPromptUserFromPromptLine(prompt);
        if (promptUser != null) {
            if (expectedUser == null || expectedUser.isBlank()) {
                return SessionIdentityVerdict.UNKNOWN;
            }
            if (!promptUser.equalsIgnoreCase(expectedUser)) {
                return SessionIdentityVerdict.FOREIGN;
            }
            // A host mismatch stays UNKNOWN, not FOREIGN: connections configured by IP address
            // show a DNS host name in the prompt, and that must not permanently disable features.
            return hostLabelsMatchLeniently(extractPromptHostFromPromptLine(prompt), expectedHost)
                ? SessionIdentityVerdict.NATIVE_CONFIRMED
                : SessionIdentityVerdict.UNKNOWN;
        }
        // No user@host in the prompt: a root prompt while the expected user is not root indicates
        // a switched identity (covers "sh-4.4#" and a bare "#" after su).
        if (prompt.endsWith("#")
            && expectedUser != null && !expectedUser.isBlank()
            && !expectedUser.equalsIgnoreCase("root")) {
            return SessionIdentityVerdict.FOREIGN;
        }
        return SessionIdentityVerdict.UNKNOWN;
    }

    private static @Nullable String lastNonBlankVisibleLine(String screenLines) {
        String normalized = stripTerminalControlSequences(screenLines)
            .replace("\r\n", "\n")
            .replace('\r', '\n');
        String[] lines = normalized.split("\n", -1);
        for (int i = lines.length - 1; i >= 0; i--) {
            String line = lines[i].stripTrailing();
            if (!line.isBlank()) {
                return line;
            }
        }
        return null;
    }

    static @Nullable String extractPromptUserFromPromptLine(String promptPrefix) {
        if (promptPrefix == null) {
            return null;
        }
        java.util.regex.Matcher matcher = PROMPT_USER_HOST_PATTERN.matcher(promptPrefix.strip());
        return matcher.find() ? matcher.group(1) : null;
    }

    static @Nullable String extractPromptHostFromPromptLine(String promptPrefix) {
        if (promptPrefix == null) {
            return null;
        }
        java.util.regex.Matcher matcher = PROMPT_USER_HOST_PATTERN.matcher(promptPrefix.strip());
        return matcher.find() ? matcher.group(2) : null;
    }

    /**
     * Compares only the first DNS label, case-insensitively. A missing value on either side counts
     * as a match — absence of evidence must not turn into a FOREIGN verdict.
     */
    static boolean hostLabelsMatchLeniently(@Nullable String promptHost, @Nullable String expectedHost) {
        if (promptHost == null || promptHost.isBlank() || expectedHost == null || expectedHost.isBlank()) {
            return true;
        }
        if (looksLikeIpv4Address(promptHost) || looksLikeIpv4Address(expectedHost)) {
            // First-label comparison would equate 192.168.1.5 with 192.168.2.7.
            return promptHost.strip().equals(expectedHost.strip());
        }
        return firstHostLabel(promptHost).equalsIgnoreCase(firstHostLabel(expectedHost));
    }

    private static boolean looksLikeIpv4Address(String host) {
        return host.strip().matches("\\d{1,3}(\\.\\d{1,3}){3}");
    }

    private static String firstHostLabel(String host) {
        String trimmed = host.strip();
        int dot = trimmed.indexOf('.');
        return dot > 0 ? trimmed.substring(0, dot) : trimmed;
    }

    private static String extractPromptPrefixFromVisibleLine(String normalizedLine) {
        if (normalizedLine == null || normalizedLine.isBlank()) {
            return "";
        }
        // cmd.exe's default prompt has no space between '>' and the typed command.
        if (normalizedLine.matches("^[A-Za-z]:[\\\\/].*") && normalizedLine.indexOf('>') >= 0) {
            return normalizedLine.substring(0, normalizedLine.indexOf('>') + 1);
        }
        if (looksLikeShellPrompt(normalizedLine)) {
            return normalizedLine;
        }
        for (int i = normalizedLine.length() - 2; i >= 0; i--) {
            char ch = normalizedLine.charAt(i);
            if ((ch == '$' || ch == '#' || ch == '%' || ch == '>') && Character.isWhitespace(normalizedLine.charAt(i + 1))) {
                String candidate = normalizedLine.substring(0, i + 1).stripTrailing();
                if (looksLikeShellPrompt(candidate)) {
                    return candidate;
                }
            }
        }
        return "";
    }

    private static boolean looksLikeShellPrompt(String line) {
        String normalized = line == null ? "" : line.stripTrailing();
        return normalized.endsWith("$")
            || normalized.endsWith("#")
            || normalized.endsWith("%")
            || normalized.endsWith(">")
            || normalized.matches(".*\\[[^\\]]+\\]\\$");
    }

    static boolean shouldResetPromptReady(String lastVisibleLine, boolean localCommandEntryInProgress) {
        if (lastVisibleLine == null || lastVisibleLine.isBlank()) {
            return false;
        }
        if (looksLikeShellPrompt(lastVisibleLine)) {
            return false;
        }
        if (localCommandEntryInProgress) {
            return false;
        }
        return !lastVisibleLine.endsWith(" ");
    }

    static String buildTerminalAgentShellStartupCommand(String commandName) {
        String normalizedCommand = TerminalAgentCommandSupport.normalizeCommandName(commandName);
        if (TerminalAgentCommandSupport.validateCommandName(normalizedCommand) != null) {
            return "";
        }
        String askCommand = TerminalAgentCommandSupport.getAskCommandName(normalizedCommand);
        String planCommand = TerminalAgentCommandSupport.getPlanCommandName(normalizedCommand);
        return "__kortty_agent_b64(){ if command -v base64 >/dev/null 2>&1; then "
            + "printf '%s' \"$*\" | base64 | tr -d '\\r\\n'; "
            + "elif command -v python3 >/dev/null 2>&1; then "
            + "python3 -c 'import base64,sys;print(base64.b64encode(\" \".join(sys.argv[1:]).encode()).decode(), end=\"\")' \"$@\"; "
            + "else printf ''; fi; }; "
            + "__kortty_agent_emit(){ __kortty_kind=$1; shift; "
            + "case ${PWD-} in /*) __kortty_cwd=$PWD;; *) __kortty_cwd=$(pwd -P 2>/dev/null || pwd 2>/dev/null || printf '');; esac; "
            + "__kortty_cwd_payload=$(__kortty_agent_b64 \"$__kortty_cwd\"); "
            + "__kortty_payload=$(__kortty_agent_b64 \"$@\"); "
            + "printf '\\033]777;korTTY-agent;%s;%s;%s\\007' \"$__kortty_kind\" \"$__kortty_cwd_payload\" \"$__kortty_payload\"; }; "
            + "alias " + normalizedCommand + "='__kortty_agent_emit execute'; "
            + "alias " + askCommand + "='__kortty_agent_emit ask'; "
            + "alias " + planCommand + "='__kortty_agent_emit plan'; "
            + "__kortty_agent_clean_history(){ if [ -n \"${BASH_VERSION-}\" ]; then "
            + "if command -v awk >/dev/null 2>&1 && command -v sort >/dev/null 2>&1; then "
            + "for __kortty_h in $(history | awk '/__kortty_agent_b64\\(\\)/ {print $1}' | sort -rn); do "
            + "history -d \"$__kortty_h\" 2>/dev/null || true; done; "
            + "else history -d $((HISTCMD-1)) 2>/dev/null || true; fi; "
            + "if [ -n \"${HISTFILE-}\" ] && [ -f \"$HISTFILE\" ] && [ -w \"$HISTFILE\" ] && command -v awk >/dev/null 2>&1; then "
            + "__kortty_hist_tmp=\"${HISTFILE}.kortty.$$\"; "
            + "awk 'index($0,\"__kortty_agent_b64(){\")==0' \"$HISTFILE\" > \"$__kortty_hist_tmp\" "
            + "&& cat \"$__kortty_hist_tmp\" > \"$HISTFILE\"; rm -f \"$__kortty_hist_tmp\"; fi; "
            + "fi; }; "
            + "__kortty_agent_clean_history; unset -f __kortty_agent_clean_history; "
            + "printf '" + SshTtyConnector.SHELL_STARTUP_CLEANUP_MARKER_SHELL_LITERAL + "\\r\\033[K'; "
            + "stty echo\n";
    }

    static @Nullable String buildTerminalAgentRawCommandFromOscPayload(
        String kind,
        String encodedPrompt,
        String commandName) {
        if (kind == null || encodedPrompt == null) {
            return null;
        }
        String prompt;
        try {
            prompt = new String(Base64.getDecoder().decode(encodedPrompt), StandardCharsets.UTF_8).trim();
        } catch (IllegalArgumentException e) {
            return null;
        }
        if (prompt.isBlank()) {
            return null;
        }
        String normalizedCommand = TerminalAgentCommandSupport.normalizeCommandName(commandName);
        return switch (kind) {
            case "execute" -> normalizedCommand + " " + prompt;
            case "ask" -> TerminalAgentCommandSupport.getAskCommandName(normalizedCommand) + " " + prompt;
            case "plan" -> TerminalAgentCommandSupport.getPlanCommandName(normalizedCommand) + " " + prompt;
            default -> null;
        };
    }

    /**
     * The paste protection rules for the next paste, from the global settings as they are now, so a
     * change in Settings applies at once. Without readable settings the defaults apply, never "off".
     *
     * @param settings reads the global settings; may return null or throw
     */
    static PasteRules pasteRules(Supplier<GlobalSettings> settings) {
        return pasteRules(settings, null);
    }

    /**
     * The paste protection rules for the next paste into a pane of {@code connection}: its own warning
     * mode when it sets one that applies ({@link PasteProtectionSettings#resolve}), else the global
     * settings as they are now. Without readable settings the defaults stand in for them, never "off".
     *
     * @param settings reads the global settings; may return null or throw
     * @param connection the connection whose paste protection applies; null follows the global settings
     */
    static PasteRules pasteRules(Supplier<GlobalSettings> settings, @Nullable ServerConnection connection) {
        PasteWarningMode floor;
        try {
            floor = de.kortty.policy.PolicyManager.effective().pasteWarningFloor();
        } catch (RuntimeException e) {
            floor = null;
        }
        return pasteRules(settings, connection, floor);
    }

    /**
     * {@link #pasteRules(Supplier, ServerConnection)} with the organization's paste warning floor on top
     * ({@link PasteProtectionSettings#resolve(GlobalSettings, ServerConnection, PasteWarningMode)}).
     * The connection counts as the one that chose the warning only while its own mode is the one that
     * applies, not when the floor raised it.
     *
     * @param floor the least the policy lets a paste warning ask; null when it sets none
     */
    static PasteRules pasteRules(Supplier<GlobalSettings> settings, @Nullable ServerConnection connection,
                                 @Nullable PasteWarningMode floor) {
        GlobalSettings global = readOrNull(settings);
        try {
            PasteProtectionSettings protection = PasteProtectionSettings.resolve(global, connection, floor);
            PasteWarningMode own = PasteProtectionSettings.connectionWarningMode(
                PasteProtectionSettings.from(global).mode(), connection);
            return new PasteDecision(protection, own != null && own == protection.mode());
        } catch (RuntimeException e) {
            PasteProtectionSettings defaults = PasteProtectionSettings.DEFAULTS;
            PasteWarningMode mode = PasteWarningMode.mostRestrictive(defaults.mode(), floor);
            return new PasteDecision(new PasteProtectionSettings(mode, defaults.largeWarningKiB()));
        }
    }

    /**
     * The pause after each pasted line, from the global settings as they are now; 0, which pastes at
     * once, when they cannot be read.
     *
     * @param settings reads the global settings; may return null or throw
     */
    static int pasteLineDelayMs(Supplier<GlobalSettings> settings) {
        return pasteLineDelayMs(settings, null);
    }

    /**
     * The pause after each line pasted into a pane of {@code connection}: its own pause when it sets one,
     * else the global settings as they are now; 0, which pastes at once, when neither can be read.
     *
     * @param settings reads the global settings; may return null or throw
     * @param connection the connection whose line delay applies; null follows the global settings
     */
    static int pasteLineDelayMs(Supplier<GlobalSettings> settings, @Nullable ServerConnection connection) {
        try {
            return PasteProtectionSettings.resolveLineDelayMs(readOrNull(settings), connection);
        } catch (RuntimeException e) {
            return 0;
        }
    }

    private static @Nullable GlobalSettings readOrNull(Supplier<GlobalSettings> settings) {
        try {
            return settings.get();
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * The connection whose paste protection applies to a paste into this pane: the pane's own
     * connection (a split to another server has its own, every other pane runs the tab's), and of that
     * the saved connection with the same id when there is one, so a change saved in the Connection
     * Manager applies to the next paste into an open pane. A teamwork connection is not among the saved
     * ones and keeps the values it connected with.
     */
    private @Nullable ServerConnection pasteConnectionOf(@Nullable PasteTarget target) {
        SithTermFxWidget pane = target != null && target.key() instanceof SithTermFxWidget widget ? widget : null;
        ServerConnection own = pane != null ? connectionOf(unwrapTerminalEffectConnector(pane.getTtyConnector())) : null;
        ServerConnection paneConnection = own != null ? own : connection;
        try {
            KorTTYApplication app = KorTTYApplication.getInstance();
            de.kortty.core.ConfigurationManager configManager = app != null ? app.getConfigManager() : null;
            return savedConnectionOr(paneConnection, configManager != null ? configManager::getConnectionById : null);
        } catch (RuntimeException e) {
            return paneConnection;
        }
    }

    /**
     * The saved connection with {@code connection}'s id, or {@code connection} itself when none is saved
     * (a teamwork or Quick Connect connection) or there is nothing to look in.
     *
     * @param savedById looks up a saved connection by id; may be null
     */
    static @Nullable ServerConnection savedConnectionOr(@Nullable ServerConnection connection,
            @Nullable java.util.function.Function<String, ServerConnection> savedById) {
        if (connection == null || connection.getId() == null || savedById == null) {
            return connection;
        }
        ServerConnection saved = savedById.apply(connection.getId());
        return saved != null ? saved : connection;
    }

    /** Where a pane shows the progress of a paced paste: the pane's own wrapper in the split pane. */
    private StackPane pastePacingIndicatorHost(Object paneKey) {
        return paneKey instanceof SithTermFxWidget widget && splitPane != null
            ? splitPane.getWidgetOverlayHost(widget) : null;
    }

    /** Stops the pane's paced paste, if it is pacing one; on the JavaFX thread, where the pacer lives. */
    private void cancelPastePacing(SithTermFxWidget widget) {
        if (widget == null) {
            return;
        }
        if (Platform.isFxApplicationThread()) {
            pastePacer.cancel(widget);
        } else {
            Platform.runLater(() -> pastePacer.cancel(widget));
        }
    }

    /**
     * Quick select's label letters and the user's own patterns from {@code settings}; the defaults
     * while there are no settings or they cannot be read.
     */
    static QuickSelectSettings quickSelectSettings(Supplier<GlobalSettings> settings) {
        try {
            GlobalSettings current = settings.get();
            return current != null
                ? QuickSelectSettings.from(current.getTerminalQuickSelectAlphabet(), current.getTerminalQuickSelectPatterns())
                : QuickSelectSettings.DEFAULTS;
        } catch (RuntimeException e) {
            return QuickSelectSettings.DEFAULTS;
        }
    }

    private String terminalContextMenuLabel(SithTermFxWidget widget, String key) {
        String label = I18n.get(key);
        KorTTYApplication app = KorTTYApplication.getInstance();
        if (app == null || app.getGlobalSettingsManager() == null
                || !app.getGlobalSettingsManager().getSettings().isShowTerminalContextMenuShortcuts()) {
            return label;
        }

        var provider = widget.getSettingsProvider();
        KeyCombination shortcut = switch (key) {
            case "terminal.contextMenu.copy" -> firstShortcut(provider.getCopyActionPresentation());
            case "terminal.contextMenu.paste" -> firstShortcut(provider.getPasteActionPresentation());
            case "terminal.contextMenu.clearBuffer" -> firstShortcut(provider.getClearBufferActionPresentation());
            case "terminal.contextMenu.find" -> {
                KeyCombination menuBinding = MainWindow.effectiveAccelerator("menu.edit.find", null);
                KeyCombination defaultBinding = new KeyCodeCombination(KeyCode.F, KeyCombination.SHORTCUT_DOWN);
                // The default menu binding on Windows and Linux belongs to the shell in a terminal.
                yield menuBinding != null && !menuBinding.equals(defaultBinding)
                    ? menuBinding : firstShortcut(provider.getFindActionPresentation());
            }
            case "terminal.contextMenu.increase" -> new KeyCodeCombination(KeyCode.PLUS, KeyCombination.SHORTCUT_DOWN);
            case "terminal.contextMenu.decrease" -> new KeyCodeCombination(KeyCode.MINUS, KeyCombination.SHORTCUT_DOWN);
            case "terminal.contextMenu.reset" -> new KeyCodeCombination(KeyCode.DIGIT0, KeyCombination.SHORTCUT_DOWN);
            case "terminal.contextMenu.shellIntegration.previousPrompt" -> MainWindow.previousPromptAccelerator();
            case "terminal.contextMenu.shellIntegration.nextPrompt" -> MainWindow.nextPromptAccelerator();
            case "terminal.contextMenu.splitRightSame" -> MainWindow.effectiveAccelerator(PaneMenuSupport.SPLIT_RIGHT_KEY, null);
            case "terminal.contextMenu.splitDownSame" -> MainWindow.effectiveAccelerator(PaneMenuSupport.SPLIT_DOWN_KEY, null);
            case "terminal.contextMenu.closeSplit" -> MainWindow.effectiveAccelerator(PaneMenuSupport.CLOSE_KEY, null);
            case "terminal.contextMenu.broadcastMode" -> MainWindow.effectiveAccelerator(PaneMenuSupport.BROADCAST_KEY, null);
            case MultiExecMarkers.PANE_TOGGLE_KEY -> MainWindow.effectiveAccelerator(MultiExecMenuSupport.INCLUDE_PANE_KEY, null);
            case "terminal.contextMenu.journalScreenshot" -> MainWindow.effectiveAccelerator("menu.tools.journalScreenshot", null);
            case "menu.view.menuBar", "menu.view.timestamps" -> MainWindow.effectiveAccelerator(key, null);
            default -> null;
        };
        return KeymapSupport.shortcutLabel(label, shortcut);
    }

    private static @Nullable KeyCombination firstShortcut(com.sithtermfx.ui.TerminalActionPresentation action) {
        return action.getKeyCombinations().stream().findFirst().orElse(null);
    }

    /** The application's global settings; null (or an exception) while there is no application. */
    private static GlobalSettings readGlobalSettings() {
        var gsm = KorTTYApplication.getInstance().getGlobalSettingsManager();
        return gsm != null ? gsm.getSettings() : null;
    }

    /** The window a paste confirmation belongs to: this tab's window, once it has one. */
    private Window pasteConfirmationOwner() {
        return getScene() != null ? getScene().getWindow() : null;
    }

    private boolean isTerminalCopyOnSelectEnabled() {
        try {
            var gsm = KorTTYApplication.getInstance().getGlobalSettingsManager();
            var gs = gsm != null ? gsm.getSettings() : null;
            return gs != null && gs.isTerminalCopyOnSelectEnabled();
        } catch (Exception e) {
            return true;
        }
    }

    /**
     * Lets a Cmd/Ctrl+click in the pane open web and e-mail addresses printed as plain text while
     * {@link #isTerminalLinkDetectionEnabled()}, and file paths too in a pane that
     * {@linkplain #opensFileLinks opens files}; the setting is read on every click, so no pane has
     * to be reopened after a change. The pane's file links, plain-text paths and OSC 8
     * {@code file:} targets, go to the {@link TerminalPathOpenHandler}.
     */
    private void configurePlainTextLinks(SithTermFxWidget widget) {
        if (widget instanceof KorttyTermWidget korttyWidget) {
            korttyWidget.setPlainTextLinkKinds(() -> !isTerminalLinkDetectionEnabled() ? Set.of()
                : opensFileLinks(widget) ? TerminalLinkResolver.WEB_AND_PATH_LINK_KINDS
                : TerminalLinkResolver.WEB_LINK_KINDS);
            korttyWidget.setFileLinkHandler(new TerminalFileLinkHandler() {
                @Override
                public boolean enabled() {
                    return opensFileLinks(widget);
                }

                @Override
                public boolean accepts(TerminalFileLink link) {
                    // The session's host names are looked up only for an OSC 8 link that names a host.
                    return opensFileLinks(widget) && (link.host() == null || link.hostAccepted(fileLinkHosts(widget)));
                }

                @Override
                public void open(TerminalFileLink link) {
                    TerminalPathOpenHandler handler = terminalPathOpenHandler;
                    if (handler != null && accepts(link)) {
                        handler.handle(createTerminalAgentRunContext(widget), link);
                    }
                }
            });
        }
    }

    /**
     * Whether links in {@code widget} open files: a {@link TerminalPathOpenHandler} is set and the
     * pane runs an SSH session (read over SFTP) or a local shell (read from disk). Mosh panes have no
     * way to read a file. Cheap and safe on any thread.
     */
    private boolean opensFileLinks(SithTermFxWidget widget) {
        if (terminalPathOpenHandler == null) {
            return false;
        }
        TtyConnector connector = unwrapTerminalEffectConnector(widget.getTtyConnector());
        return connector instanceof SshTtyConnector || connector instanceof LocalShellTtyConnector;
    }

    /**
     * The names of the host {@code widget}'s session runs on, which an OSC 8 {@code file:} link may
     * name: the host the session connected to and the host its prompt shows (a server reached by IP
     * address names itself in both the prompt and its {@code file:} links); for a local shell the
     * local host name. Reads the screen, so call it on the JavaFX thread.
     */
    private List<String> fileLinkHosts(SithTermFxWidget widget) {
        TtyConnector connector = unwrapTerminalEffectConnector(widget.getTtyConnector());
        List<String> hosts = new ArrayList<>();
        if (connector instanceof ObservableTtyConnector observable) {
            hosts.add(observable.getExpectedSessionHost());
        }
        if (connector instanceof LocalShellTtyConnector) {
            hosts.add(System.getenv("HOSTNAME"));
            hosts.add(System.getenv("COMPUTERNAME"));
        }
        try {
            String screenLines = widget.getTerminalTextBuffer() != null ? widget.getTerminalTextBuffer().getScreenLines() : "";
            String lastLine = lastNonBlankVisibleLine(screenLines);
            if (lastLine != null) {
                hosts.add(extractPromptHostFromPromptLine(extractPromptPrefixFromVisibleLine(lastLine)));
            }
        } catch (RuntimeException e) {
            logger.debug("Could not read the prompt host for a file link: {}", e.getMessage());
        }
        return hosts;
    }

    /** {@code GlobalSettings.terminalLinkDetectionEnabled}; on when the settings cannot be read, as by default. */
    private boolean isTerminalLinkDetectionEnabled() {
        try {
            var gsm = KorTTYApplication.getInstance().getGlobalSettingsManager();
            var gs = gsm != null ? gsm.getSettings() : null;
            return gs == null || gs.isTerminalLinkDetectionEnabled();
        } catch (Exception e) {
            return true;
        }
    }
    
    /**
     * Sets up a timestamp gutter for the given widget.
     * The gutter is always created and Enter key timestamps are always recorded,
     * but the gutter is only visible if command timestamps are enabled.
     * This allows instant toggling without losing recorded timestamps.
     */
    private void setupTimestampGutter(SithTermFxWidget widget) {
        TimestampGutter gutter = new TimestampGutter();
        gutterMap.put(widget, gutter);
        timestampHistoryByWidget.computeIfAbsent(widget, w -> new TreeMap<>());
        
        // Configure gutter colors and font to match terminal
        gutter.setGutterBackgroundColor(Color.web(settings.getBackgroundColor()));
        gutter.setGutterTextColor(Color.web(settings.getForegroundColor()));
        gutter.setTimestampFont(settings.getFontFamily(), settings.getFontSize());
        // Exit statuses of shell-integration commands hide while shell integration is switched off.
        gutter.setCommandStatusesShown(shellIntegration::isEnabled);
        
        // Set initial visibility based on current runtime state (important for new split widgets
        // created after user toggled timestamps in the active tab).
        boolean visible = timestampGuttersVisibleState;
        gutter.setVisible(visible);
        gutter.setManaged(visible);
        
        // Note: gutter is registered with the split pane via the leftPanelFactory
        // (passed in the TerminalSplitPane constructor), not here - because this method
        // runs during the TerminalSplitPane constructor when splitPane is not yet assigned.
        syncGutterFromHistory(widget, gutter);
        
        var terminalPanel = widget.getTerminalPanel();
        var textBuffer = terminalPanel.getTerminalTextBuffer();
        scrollbackTrimTrackerByWidget.put(widget, ScrollbackTrimTracker.forBuffer(textBuffer));

        // Always listen for Enter key to record timestamps (even when gutter is hidden).
        // Register on the primary focusable target only; attaching to parent + child duplicates the event.
        javafx.event.EventHandler<KeyEvent> enterHandler = event -> {
            if (event.getCode() == KeyCode.ENTER) {
                int startAbsoluteLine = resolveCursorLineAfterScrollbackTrim(widget);
                if (startAbsoluteLine >= 0) {
                    recordTimestampForLine(widget, startAbsoluteLine, LocalDateTime.now());
                    commandStartLineByWidget.put(widget, startAbsoluteLine);
                }
                commandEnterNanosByWidget.put(widget, System.nanoTime());
                awaitingCommandCompletionByWidget.put(widget, true);
            }
        };
        getPrimaryKeyEventTarget(widget).addEventFilter(KeyEvent.KEY_PRESSED, enterHandler);
        
        // Synchronize gutter with terminal scrollbar
        ScrollBar scrollBar = terminalPanel.getScrollBar();
        
        // Update gutter on scroll changes
        scrollBar.valueProperty().addListener((obs, oldV, newV) -> {
            updateGutterScrollState(gutter, scrollBar, textBuffer, terminalPanel);
        });

        // Keep timestamp line mapping aligned when terminal geometry changes
        // (window resize, split resize, divider moves).
        terminalPanel.getPane().widthProperty().addListener((obs, oldV, newV) -> {
            handleTerminalGeometryChanged(widget, gutter, scrollBar, textBuffer, terminalPanel);
        });
        terminalPanel.getPane().heightProperty().addListener((obs, oldV, newV) -> {
            handleTerminalGeometryChanged(widget, gutter, scrollBar, textBuffer, terminalPanel);
        });
        
        // Update gutter when terminal content changes (new output, resize)
        textBuffer.addModelListener(() -> {
            // Runs where the change happened - usually the emulator thread, holding the buffer
            // lock - so every scroll step is counted, even a burst longer than the whole
            // scrollback that the FX thread only gets to see after the fact.
            ScrollbackTrimTracker trimTracker = scrollbackTrimTrackerByWidget.get(widget);
            if (trimTracker != null) {
                trimTracker.observe();
            }
            Platform.runLater(() -> {
                drainScrollbackTrim(widget);
                updateGutterScrollState(gutter, scrollBar, textBuffer, terminalPanel);
                // Add timestamp when prompt appears (cursor at start of new line from server output).
                // For command end tracking, use a short quiet-time debounce after Enter:
                // this avoids creating timestamps for every output line.
                try {
                    var terminal = widget.getTerminal();
                    if (terminal == null) return;
                    if (Boolean.TRUE.equals(awaitingCommandCompletionByWidget.get(widget))) {
                        scheduleCommandCompletionDetection(widget);
                    }
                } catch (Exception e) {
                    logger.trace("Timestamp on prompt: {}", e.getMessage());
                }
            });
        });
        
        // Initial update
        Platform.runLater(() -> updateGutterScrollState(gutter, scrollBar, textBuffer, terminalPanel));
    }
    
    /**
     * Records a timestamp in persistent per-widget history and mirrors it to the gutter.
     * This keeps data even when gutters are hidden or recreated later.
     */
    private void recordTimestampForLine(SithTermFxWidget widget, int absoluteLine, LocalDateTime timestamp) {
        if (absoluteLine < 0 || timestamp == null) return;
        TreeMap<Integer, LocalDateTime> history =
                timestampHistoryByWidget.computeIfAbsent(widget, w -> new TreeMap<>());
        if (!history.containsKey(absoluteLine)) {
            history.put(absoluteLine, timestamp);
        }
        TimestampGutter widgetGutter = gutterMap.get(widget);
        if (widgetGutter != null && !widgetGutter.hasTimestampForLine(absoluteLine)) {
            widgetGutter.addTimestamp(absoluteLine, history.get(absoluteLine));
        }
        int last = lastTimestampLineByWidget.getOrDefault(widget, -1);
        if (absoluteLine > last) {
            lastTimestampLineByWidget.put(widget, absoluteLine);
        }
    }

    private void syncGutterFromHistory(SithTermFxWidget widget, TimestampGutter gutter) {
        TreeMap<Integer, LocalDateTime> history = timestampHistoryByWidget.get(widget);
        if (history == null || history.isEmpty()) {
            return;
        }
        gutter.setAllTimestamps(new TreeMap<>(history));
    }

    private void handleTerminalGeometryChanged(SithTermFxWidget widget, TimestampGutter gutter, ScrollBar scrollBar,
                                               com.sithtermfx.core.model.TerminalTextBuffer textBuffer,
                                               com.sithtermfx.ui.TerminalPanel terminalPanel) {
        Platform.runLater(() -> {
            syncGutterFromHistory(widget, gutter);
            updateGutterScrollState(gutter, scrollBar, textBuffer, terminalPanel);
        });
    }

    private void scheduleCommandCompletionDetection(SithTermFxWidget widget) {
        PauseTransition timer = commandCompletionTimerByWidget.computeIfAbsent(widget, w -> {
            PauseTransition pt = new PauseTransition(Duration.millis(500));
            pt.setOnFinished(e -> recordCommandCompletionTimestamp(w));
            return pt;
        });
        timer.playFromStart();
    }

    private void recordCommandCompletionTimestamp(SithTermFxWidget widget) {
        if (!Boolean.TRUE.equals(awaitingCommandCompletionByWidget.get(widget))) {
            return;
        }
        Long enterNanos = commandEnterNanosByWidget.get(widget);
        if (enterNanos != null && shellIntegration.awaitsCompletionMark(widget, enterNanos)) {
            // The shell marked this command as running (OSC 133;C): a pause in its output is not its
            // end. Its D mark records the completion, see updateCommandStatuses.
            return;
        }
        try {
            int absoluteLine = resolveCursorLineAfterScrollbackTrim(widget);
            if (absoluteLine < 0) {
                return;
            }
            int startLine = commandStartLineByWidget.getOrDefault(widget, -1);
            // Ensure completion marker is never above the command start line.
            if (startLine >= 0 && absoluteLine < startLine) {
                absoluteLine = startLine;
            }
            recordTimestampForLine(widget, absoluteLine, LocalDateTime.now());
            awaitingCommandCompletionByWidget.put(widget, false);
        } catch (Exception e) {
            logger.debug("Failed to record command completion timestamp: {}", e.getMessage());
        }
    }

    /**
     * Applies any pending scrollback trim to the recorded marks, then returns the absolute cursor
     * line. Both are read under the buffer lock so no trim can slip in between: the new mark's key
     * and the shift already applied to the older marks describe the same buffer state, and any
     * later trim moves all of them together.
     */
    private int resolveCursorLineAfterScrollbackTrim(SithTermFxWidget widget) {
        ScrollbackTrimTracker tracker = scrollbackTrimTrackerByWidget.get(widget);
        var textBuffer = widget.getTerminalTextBuffer();
        if (tracker == null || textBuffer == null) {
            return getCurrentAbsoluteCursorLine(widget);
        }
        ScrollbackTrimTracker.Trim trim;
        int absoluteLine;
        textBuffer.lock();
        try {
            trim = tracker.poll();
            absoluteLine = getCurrentAbsoluteCursorLine(widget);
        } finally {
            textBuffer.unlock();
        }
        applyScrollbackTrim(widget, trim);
        return absoluteLine;
    }

    /**
     * Applies what the widget's scrollback dropped since the last look to its marks (FX thread).
     * Runs in the model listener's deferred half, after its synchronous half already observed the
     * change, so it drains without taking the buffer lock once per output event.
     */
    private void drainScrollbackTrim(SithTermFxWidget widget) {
        ScrollbackTrimTracker tracker = scrollbackTrimTrackerByWidget.get(widget);
        if (tracker == null) {
            return;
        }
        try {
            applyScrollbackTrim(widget, tracker.drain());
        } catch (RuntimeException e) {
            logger.debug("Could not track scrollback trim: {}", e.getMessage());
        }
    }

    private void applyScrollbackTrim(SithTermFxWidget widget, ScrollbackTrimTracker.Trim trim) {
        if (!scrollbackTrimMovesMarks(trim)) {
            return;
        }
        TimestampGutter gutter = gutterMap.get(widget);
        if (trim.kind() == ScrollbackTrimTracker.Trim.Kind.CLEARED) {
            clearTimestampMarks(widget);
            if (gutter != null) {
                gutter.clearCommandStatuses();
            }
        } else {
            shiftTimestampMarks(widget, trim.lines());
            if (gutter != null) {
                gutter.shiftCommandStatuses(trim.lines());
            }
        }
    }

    /**
     * Shows the OSC 133 command statuses of {@code widget} in its gutter and records the completion
     * timestamps of the commands that finished since the last call, at the line of their D mark and
     * the time it arrived (FX thread). Scheduled by {@link ShellIntegrationController}, at most once
     * at a time per pane, whenever a mark changed a status.
     *
     * <p>The gutter's trim tracker is polled under the same buffer lock as the marks are read, so the
     * statuses, the completions and the gutter's shifted timestamps all name the same lines. A D mark
     * that came after the latest Enter ends the wait for that command's completion, so the 500 ms
     * guess in {@link #recordCommandCompletionTimestamp} no longer fires for it.
     */
    private void updateCommandStatuses(SithTermFxWidget widget) {
        ScrollbackTrimTracker tracker = scrollbackTrimTrackerByWidget.get(widget);
        var buffer = widget.getTerminalTextBuffer();
        ScrollbackTrimTracker.Trim trim = null;
        PaneCommandMarks.GutterUpdate update;
        if (buffer != null) {
            buffer.lock();
        }
        try {
            if (tracker != null && buffer != null) {
                trim = tracker.poll();
            }
            update = shellIntegration.gutterUpdate(widget);
        } finally {
            if (buffer != null) {
                buffer.unlock();
            }
        }
        if (trim != null) {
            applyScrollbackTrim(widget, trim);
        }
        TimestampGutter gutter = gutterMap.get(widget);
        if (update == null || gutter == null) {
            return;
        }
        if (!update.completions().isEmpty()) {
            LocalDateTime now = LocalDateTime.now();
            long nowNanos = System.nanoTime();
            Long enterNanos = commandEnterNanosByWidget.get(widget);
            for (PaneCommandMarks.Completion completion : update.completions()) {
                recordTimestampForLine(widget, completion.absoluteLine(), completion.time(now, nowNanos));
                if (enterNanos == null || completion.nanos() - enterNanos >= 0) {
                    awaitingCommandCompletionByWidget.put(widget, false);
                    PauseTransition timer = commandCompletionTimerByWidget.get(widget);
                    if (timer != null) {
                        timer.stop();
                    }
                }
            }
        }
        gutter.setCommandStatuses(update.statuses());
    }

    /**
     * Whether a scrollback trim changes the recorded marks: a clear drops them and a real shift
     * moves them, while an unknown trim (width reflow) or the alternate screen leaves them alone.
     * A restored project's screen is replayed locally before the session starts and clears
     * nothing, so restored marks need no extra protection.
     */
    static boolean scrollbackTrimMovesMarks(ScrollbackTrimTracker.Trim trim) {
        if (trim == null) {
            return false;
        }
        return switch (trim.kind()) {
            case CLEARED -> true;
            case SHIFT -> trim.lines() > 0;
            case UNKNOWN, SUSPENDED -> false;
        };
    }

    /** Moves every mark of the widget up by {@code lines}; marks that left the scrollback go. */
    private void shiftTimestampMarks(SithTermFxWidget widget, int lines) {
        TreeMap<Integer, LocalDateTime> history = timestampHistoryByWidget.get(widget);
        if (history != null && !history.isEmpty()) {
            TreeMap<Integer, LocalDateTime> shifted = TimestampHistory.shift(history, lines);
            // replace(), not put(): a pane released meanwhile must not get its entry back.
            if (timestampHistoryByWidget.replace(widget, history, shifted)) {
                TimestampGutter gutter = gutterMap.get(widget);
                if (gutter != null) {
                    gutter.setAllTimestamps(shifted);
                }
            }
        }
        commandStartLineByWidget.computeIfPresent(widget, (w, line) -> {
            int shiftedLine = TimestampHistory.shiftLine(line, lines);
            return shiftedLine >= 0 ? shiftedLine : null;
        });
        lastTimestampLineByWidget.computeIfPresent(widget,
            (w, line) -> TimestampHistory.shiftLine(line, lines));
    }

    /** Drops every mark of the widget: its scrollback was cleared (Clear Buffer, ESC[3J, reset). */
    private void clearTimestampMarks(SithTermFxWidget widget) {
        timestampHistoryByWidget.computeIfPresent(widget, (w, history) -> new TreeMap<>());
        commandStartLineByWidget.remove(widget);
        lastTimestampLineByWidget.computeIfPresent(widget, (w, line) -> -1);
        TimestampGutter gutter = gutterMap.get(widget);
        if (gutter != null) {
            gutter.clearTimestamps();
        }
    }

    /**
     * The text of the screen line the cursor of {@code widget} is on, read under the buffer lock, or
     * null when there is none to read. Broadcast mode reads it per key to tell a password prompt
     * ({@link MirrorPasswordRule}); it is one line, so the lock is held only briefly.
     */
    static @Nullable String cursorLineOf(@Nullable SithTermFxWidget widget) {
        try {
            Terminal terminal = widget != null ? widget.getTerminal() : null;
            com.sithtermfx.core.model.TerminalTextBuffer buffer = widget != null ? widget.getTerminalTextBuffer() : null;
            if (terminal == null || buffer == null) {
                return null;
            }
            buffer.lock();
            try {
                int row = terminal.getCursorY() - 1; // the cursor is 1-based
                return row >= 0 && row < buffer.getHeight() ? buffer.getLine(row).getText() : null;
            } finally {
                buffer.unlock();
            }
        } catch (RuntimeException e) {
            logger.trace("Could not read the cursor line: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Returns the current absolute cursor line (0-based over full history+screen buffer),
     * with bounds clamped to valid terminal rows to avoid transient out-of-bounds states.
     */
    private int getCurrentAbsoluteCursorLine(SithTermFxWidget widget) {
        try {
            var terminal = widget.getTerminal();
            var textBuffer = widget.getTerminalTextBuffer();
            if (terminal == null || textBuffer == null) return -1;
            int screenHeight = Math.max(1, textBuffer.getHeight());
            int cursorY = terminal.getCursorY() - 1; // cursor is 1-based
            int clampedCursorY = Math.min(Math.max(cursorY, 0), screenHeight - 1);
            return textBuffer.getHistoryLinesCount() + clampedCursorY;
        } catch (Exception e) {
            logger.trace("Could not resolve current cursor line: {}", e.getMessage());
            return -1;
        }
    }

    /**
     * Returns a snapshot of recorded timestamps for the primary terminal widget.
     * Used by project save/export.
     */
    public java.util.List<de.kortty.model.TerminalTimestampEntry> getPrimaryTimestampEntries() {
        SithTermFxWidget primary = terminalWidget;
        if (primary == null) {
            return java.util.Collections.emptyList();
        }
        TreeMap<Integer, LocalDateTime> history = timestampHistoryByWidget.get(primary);
        if (history == null || history.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        java.util.List<de.kortty.model.TerminalTimestampEntry> entries = new java.util.ArrayList<>(history.size());
        for (Map.Entry<Integer, LocalDateTime> entry : history.entrySet()) {
            if (entry.getValue() != null) {
                entries.add(new de.kortty.model.TerminalTimestampEntry(entry.getKey(), entry.getValue()));
            }
        }
        return entries;
    }

    /**
     * Restores recorded timestamps for the primary terminal widget from project import.
     */
    public void restorePrimaryTimestampEntries(java.util.List<de.kortty.model.TerminalTimestampEntry> entries) {
        SithTermFxWidget primary = terminalWidget;
        if (primary == null) {
            return;
        }
        TreeMap<Integer, LocalDateTime> restored = new TreeMap<>();
        if (entries != null) {
            for (de.kortty.model.TerminalTimestampEntry entry : entries) {
                if (entry == null || entry.getTimestamp() == null) continue;
                int absoluteLine = entry.getAbsoluteLine();
                if (absoluteLine < 0) continue;
                restored.putIfAbsent(absoluteLine, entry.getTimestamp());
            }
        }
        timestampHistoryByWidget.put(primary, restored);
        TimestampGutter gutter = gutterMap.get(primary);
        if (gutter != null) {
            gutter.setAllTimestamps(new TreeMap<>(restored));
        }
        int lastLine = restored.isEmpty() ? -1 : restored.lastKey();
        lastTimestampLineByWidget.put(primary, lastLine);
        // Trims counted before the restore refer to the replaced marks, not to these.
        ScrollbackTrimTracker tracker = scrollbackTrimTrackerByWidget.get(primary);
        if (tracker != null) {
            tracker.reset();
        }
    }
    
    /**
     * Updates the gutter's scroll state to match the terminal panel's current state.
     * Computes the scroll origin from the scrollbar value using the same formula
     * as TerminalPanel.resolveSwingScrollBarValue().
     */
    private void updateGutterScrollState(TimestampGutter gutter, ScrollBar scrollBar,
                                          com.sithtermfx.core.model.TerminalTextBuffer textBuffer,
                                          com.sithtermfx.ui.TerminalPanel terminalPanel) {
        try {
            int historyLines = textBuffer.getHistoryLinesCount();
            int visibleRows = textBuffer.getHeight();
            // During resize/reflow the buffer can transiently report invalid geometry.
            // Ignore those intermediate states to avoid "empty" gutter redraws.
            if (visibleRows <= 0) {
                return;
            }
            double charHeight = resolveCellHeightPixels(terminalPanel, visibleRows);
            if (charHeight <= 0) {
                return;
            }
            int scrollOrigin = resolveScrollOrigin(terminalPanel, scrollBar, historyLines);
            int minOrigin = -Math.max(0, historyLines);
            if (scrollOrigin < minOrigin) scrollOrigin = minOrigin;
            if (scrollOrigin > 0) scrollOrigin = 0;
            double baselineOffset = resolveCellBaselineOffsetPixels(terminalPanel, charHeight);
            if (baselineOffset <= 0 || baselineOffset > charHeight * 2.0) {
                baselineOffset = charHeight * 0.78;
            }
            gutter.updateScrollState(scrollOrigin, historyLines, charHeight, visibleRows, baselineOffset);
        } catch (Exception e) {
            logger.debug("Failed to update gutter scroll state: {}", e.getMessage());
        }
    }

    private double resolveCellHeightPixels(com.sithtermfx.ui.TerminalPanel terminalPanel, int visibleRows) {
        Double fromMethod = invokeTerminalPanelDoubleMethod(terminalPanel, "getCellHeightPixels");
        if (fromMethod != null && fromMethod > 0) {
            return fromMethod;
        }
        double pixelHeight = terminalPanel.getPixelHeight();
        if (pixelHeight > 0 && visibleRows > 0) {
            return pixelHeight / visibleRows;
        }
        return 16.0;
    }

    private int resolveScrollOrigin(com.sithtermfx.ui.TerminalPanel terminalPanel, ScrollBar scrollBar, int historyLines) {
        Integer fromMethod = invokeTerminalPanelIntMethod(terminalPanel, "getScrollOrigin");
        if (fromMethod != null) {
            return fromMethod;
        }
        // Fallback for upstream builds that don't expose getScrollOrigin().
        // ScrollBar value maps to "lines scrolled into history".
        if (scrollBar != null) {
            int fromScroll = -(int) Math.round(scrollBar.getValue());
            int min = -Math.max(0, historyLines);
            if (fromScroll < min) return min;
            if (fromScroll > 0) return 0;
            return fromScroll;
        }
        return 0;
    }

    private double resolveCellBaselineOffsetPixels(com.sithtermfx.ui.TerminalPanel terminalPanel, double charHeight) {
        Double fromMethod = invokeTerminalPanelDoubleMethod(terminalPanel, "getCellBaselineOffsetPixels");
        if (fromMethod != null && fromMethod > 0 && fromMethod <= charHeight * 2.0) {
            return fromMethod;
        }
        return charHeight * 0.78;
    }

    private Double invokeTerminalPanelDoubleMethod(com.sithtermfx.ui.TerminalPanel terminalPanel, String methodName) {
        try {
            var method = terminalPanel.getClass().getMethod(methodName);
            Object result = method.invoke(terminalPanel);
            if (result instanceof Number number) {
                return number.doubleValue();
            }
        } catch (NoSuchMethodException ignored) {
            // Method not available in this SithTermFX build.
        } catch (Exception e) {
            logger.debug("Failed to call {} on TerminalPanel: {}", methodName, e.getMessage());
        }
        return null;
    }

    private Integer invokeTerminalPanelIntMethod(com.sithtermfx.ui.TerminalPanel terminalPanel, String methodName) {
        try {
            var method = terminalPanel.getClass().getMethod(methodName);
            Object result = method.invoke(terminalPanel);
            if (result instanceof Number number) {
                return number.intValue();
            }
        } catch (NoSuchMethodException ignored) {
            // Method not available in this SithTermFX build.
        } catch (Exception e) {
            logger.debug("Failed to call {} on TerminalPanel: {}", methodName, e.getMessage());
        }
        return null;
    }
    
    /**
     * Checks whether command timestamps are enabled, considering both connection-specific
     * and global settings. If the connection uses global settings, the global setting is checked.
     */
    private boolean isCommandTimestampsEnabled() {
        // Connection-specific setting takes priority
        if (!settings.isUseGlobalSettings()) {
            return settings.isCommandTimestampsEnabled();
        }
        // Check global setting
        try {
            var gsm = de.kortty.KorTTYApplication.getInstance().getGlobalSettingsManager();
            var gs = gsm.getSettings();
            return gs != null && gs.isCommandTimestampsEnabled();
        } catch (Exception e) {
            return settings.isCommandTimestampsEnabled();
        }
    }
    
    /**
     * Gets the current font size from the settings provider (includes zoom level).
     */
    public int getCurrentFontSize() {
        return (int) sharedFontSource.getFontSize();
    }
    
    /**
     * Focuses the terminal input, making it ready for keyboard input.
     * Should be called when switching to this terminal tab.
     */
    public void focusTerminal() {
        Runnable focusTask = () -> {
            SithTermFxWidget focused = splitPane != null ? splitPane.getFocusedWidget() : terminalWidget;
            if (focused != null) {
                getPrimaryKeyEventTarget(focused).requestFocus();
                return;
            }
            requestFocus();
        };
        if (Platform.isFxApplicationThread()) {
            focusTask.run();
        } else {
            Platform.runLater(focusTask);
        }
    }
    
    /**
     * Sets a listener to be notified when the SSH connection is disconnected.
     */
    public void setDisconnectListener(DisconnectListener listener) {
        this.externalDisconnectListener = listener;
    }
    
    /**
     * Sets a callback to be notified when the SSH connection is successfully established.
     */
    public void setOnConnectedCallback(Runnable callback) {
        this.onConnectedCallback = callback;
    }

    /**
     * Sets a callback run when a mosh4j session enters a transient network interruption,
     * so the tab can show the status bar immediately.
     */
    public void setOnMoshInterruptedCallback(Runnable callback) {
        this.onMoshInterruptedCallback = callback;
    }
    
    public void setOnReconnectRequested(Runnable r) {
        this.onReconnectRequested = r;
    }
    
    /**
     * Connects to the SSH server and starts the terminal session.
     * Implements retry logic with configurable timeout and retry count.
     * Runs asynchronously to prevent UI blocking.
     */
    public void connect() {
        // Run connection in background thread to prevent UI blocking
        Thread connectThread = new Thread(() -> {
            lastConnectFailurePermanent = false;
            // Check if retries are enabled globally
            boolean retriesEnabled = true;
            try {
                de.kortty.KorTTYApplication app = de.kortty.KorTTYApplication.getInstance();
                if (app != null && app.getGlobalSettingsManager() != null) {
                    de.kortty.model.GlobalSettings globalSettings = app.getGlobalSettingsManager().getSettings();
                    if (globalSettings != null) {
                        retriesEnabled = globalSettings.isConnectionRetriesEnabled();
                    }
                }
            } catch (Exception e) {
                logger.warn("Could not check global retry setting: {}", e.getMessage());
            }
            
            // A Windows elevation or alternate-account login requires interactive consent.
            // Never reopen the OS sign-in prompt automatically when that attempt fails.
            int retryCount = retriesEnabled && !connection.hasAlternateLocalShellIdentity()
                ? connection.getRetryCount() : 1;
            if (retryCount <= 0) {
                retryCount = retriesEnabled ? 4 : 1; // Default fallback
            }
            
            int attempt = 0;
            boolean connected = false;
            String lastError = null;
            boolean authenticationFailed = false;
            boolean hostKeyVerificationFailed = false;
            boolean configurationRefused = false;

            // Clear terminal before first attempt
            clearTerminal();
            if (retryCount == 1) {
                showPrimaryConnectionMessage(I18n.get("terminal.connecting"));
            }

            while (attempt < retryCount && !connected && !authenticationFailed && !configurationRefused) {
                attempt++;
                
                try {
                    // The tunnels belong to the session this attempt replaces: release them
                    // before it closes, so its close does not count as the owner going away and
                    // the next session can bind the same ports.
                    tunnelManager.stop();
                    // Clean up previous attempt if any. Report the replaced connector as gone
                    // here rather than relying on a disconnect event for a deliberate close; a
                    // no-op when it was already reported.
                    if (ttyConnector != null) {
                        reportTerminalDisconnected(ttyConnector);
                        try {
                            ttyConnector.close();
                        } catch (Exception e) {
                            // Ignore cleanup errors
                        }
                    }
                    
                    // Clear terminal before each retry attempt
                    if (attempt > 1) {
                        clearTerminal();
                        showPrimaryConnectionMessage(I18n.get("terminal.connectionAttempt", attempt, retryCount));
                    }
                    
                    // Enterprise server policy, before anything is contacted. The tab passed the
                    // gate when it opened, but the connection editor changes a saved connection in
                    // place, so a reconnect may now point at a blocked server or jump server.
                    java.util.Optional<String> policyBlocked =
                        de.kortty.policy.ServerAccessPolicy.firstBlockedTarget(connection);
                    if (policyBlocked.isPresent()) {
                        throw new de.kortty.policy.PolicyRestrictionException(
                            I18n.get("policy.server.blocked.message", policyBlocked.get()));
                    }

                    // Create TtyConnector
                    final TtyConnector monitoredConnector = createConnectorForConnection(connection, password);
                    ttyConnector = monitoredConnector;
                    if (cleanedUp) {
                        monitoredConnector.close();
                        if (ttyConnector == monitoredConnector) ttyConnector = null;
                        return;
                    }
                    if (monitoredConnector instanceof LocalShellTtyConnector localShell) {
                        // A restored session's local shell starts in its saved directory, if it
                        // still exists (checked when the shell starts). Nothing is typed into it.
                        localShell.setRestoredStartDirectory(restoredWorkingDirectory.get());
                    }
                    
                    // Register disconnect listener. It captures the connector it was registered
                    // for: a reconnect (or tab close) replaces/clears the connector, and the old
                    // session's teardown events must not repaint the tab as disconnected.
                    monitorPrimaryConnector(monitoredConnector);
                    
                    // Connect based on selected protocol
                    connected = connectConnector(monitoredConnector);

                    if (cleanedUp || monitoredConnector != ttyConnector) {
                        monitoredConnector.close();
                        return;
                    }
                    if (connected) {
                        // Used once: a later reconnect starts where the connection says.
                        restoredWorkingDirectory.set(null);
                        // Decrypted here, off the FX thread: the replay below shows it before the first byte.
                        loadPendingRestoredScrollback();
                        if (ttyConnector instanceof SshTtyConnector sshConnector) {
                            sshConnector.addDataListener(getTerminalAgentPromptDataListener(sshConnector));
                        }
                        trackSessionIsolation(ttyConnector);
                        // Start terminal logger if enabled
                        startLogger();
                        // Start (or re-attach after reconnect) the session journal if enabled
                        startSessionJournal();
                        
                        // Set the connector and start the terminal on JavaFX thread
                        Platform.runLater(() -> {
                            try {
                                if (terminalWidget == null) return; // Tab was closed during connect
                                // Before start(): the emulator reads no remote byte yet, so the
                                // restored block lands before the first live output — no race
                                // with the MOTD, and nothing reaches the server.
                                replayPendingRestoredHistory(terminalWidget);
                                // A new session: the title the old one's shell set no longer applies.
                                shellTitles.paneReset(terminalWidget);
                                terminalWidget.setTtyConnector(decorateTerminalConnector(terminalWidget, ttyConnector));
                                terminalWidget.start();
                                applyCursorShape(terminalWidget);
                                if (splitPane != null) {
                                    for (SithTermFxWidget w : splitPane.getAllWidgets()) {
                                        applyCursorShape(w);
                                        setCursorVisible(w, true);
                                    }
                                }
                                setCursorVisible(terminalWidget, true);
                                if (onConnectedCallback != null) {
                                    onConnectedCallback.run();
                                }
                            } catch (RejectedExecutionException e) {
                                // Widget was already closed (e.g. tab closed) and its executor terminated
                                logger.debug("Terminal widget already closed, skipping start: {}", e.getMessage());
                            }
                        });
                        
                        // The tunnels open on the primary session only, after the terminal is up
                        // (they may ask once for confirmation) and off the connect retry path: a
                        // tunnel that cannot open must never turn into a reconnect.
                        final TtyConnector tunnelHostConnector = ttyConnector;
                        pendingTunnelStartConnector = tunnelHostConnector;
                        Platform.runLater(() -> startTunnelsAfterConnect(tunnelHostConnector));

                        logger.info("Terminal session started for {} (attempt {}/{})", 
                                   connection.getDisplayName(), attempt, retryCount);
                        return; // Success!
                    } else {
                        // Prefer the connector's own diagnosis: a failure that returns false rather
                        // than throwing (e.g. "No route to host", which on macOS may really be a
                        // denied Local Network permission) would otherwise reach the user as a bare
                        // "SSH connection failed" with the actual cause buried in the log.
                        String reason = ttyConnector instanceof SshTtyConnector failed
                            ? failed.getLastFailureMessage().orElse(null)
                            : null;
                        lastError = reason != null
                            ? I18n.get("terminal.sshConnectionFailed") + ": " + reason
                            : I18n.get("terminal.sshConnectionFailed");
                        logger.warn("Connection attempt {}/{} failed for {}",
                                   attempt, retryCount, connection.getDisplayName());

                        // Show failure message
                        showPrimaryConnectionMessage(I18n.get("terminal.attemptFailed", attempt));
                        if (reason != null) {
                            showPrimaryConnectionMessage(reason);
                        }
                        
                        // Wait a bit before retry (except on last attempt)
                        if (attempt < retryCount) {
                            try {
                                Thread.sleep(1000); // 1 second delay between retries
                            } catch (InterruptedException e) {
                                Thread.currentThread().interrupt();
                                break;
                            }
                        }
                    }
                    
                } catch (SshTtyConnector.HostKeyVerificationException e) {
                    authenticationFailed = true; // Stops retries; this is not a user-authentication failure.
                    hostKeyVerificationFailed = true;
                    lastError = e.getMessage();
                    logger.error("Host-key verification failed for {} - NOT retrying: {}",
                        connection.getDisplayName(), e.getMessage());

                    clearTerminal();
                    showPrimaryConnectionMessage(e.getMessage());
                } catch (SshTtyConnector.ConnectionConfigurationException e) {
                    // The connection's own setup cannot work (e.g. the jump server password needs
                    // the locked vault): retrying cannot change the outcome. Must precede the
                    // AuthenticationException catch, which it extends.
                    configurationRefused = true;
                    lastError = e.getMessage();
                    // Host/port only, for the CodeQL reason given at the IllegalStateException branch.
                    logger.error("Connection setup unusable for {}:{} - NOT retrying: {}",
                            connection.getHost(), connection.getPort(), e.getMessage());

                    clearTerminal();
                    showPrimaryConnectionMessage(e.getMessage());
                } catch (SshTtyConnector.AuthenticationException e) {
                    // Authentication failed - do NOT retry
                    authenticationFailed = true;
                    lastError = e.getMessage();
                    logger.error("Authentication failed for {} - NOT retrying: {}", 
                                connection.getDisplayName(), e.getMessage());
                    
                    // Show clear error message
                    clearTerminal();
                    showPrimaryConnectionMessage(I18n.get("terminal.authFailed"));
                    if (connection.getAuthMethod() == de.kortty.model.AuthMethod.PUBLIC_KEY) {
                        showPrimaryConnectionMessage("");
                        showPrimaryConnectionMessage(I18n.get("terminal.possibleCauses"));
                        showPrimaryConnectionMessage("  - " + I18n.get("terminal.noSSHKeySelected"));
                        showPrimaryConnectionMessage("  - " + I18n.get("terminal.sshKeyNotAuthorized"));
                        showPrimaryConnectionMessage("  - " + I18n.get("terminal.wrongUsername"));
                    }
                    showPrimaryConnectionMessage("");
                    showPrimaryConnectionMessage(I18n.get("error.title") + ": " + e.getMessage());

                } catch (IllegalStateException e) {
                    // Deterministic configuration/environment refusal (e.g. Mosh with a jump
                    // server, or a missing mosh runtime): retrying cannot change the outcome.
                    configurationRefused = true;
                    lastError = e.getMessage();
                    // Log raw host:port rather than connection.getDisplayName(): the latter can fall
                    // back to "username@host", and CodeQL's coarse sensitive-data heuristic treats any
                    // getter on ServerConnection as tainted once the class holds an encryptedPassword
                    // field. Host/port carry no credential and give the same diagnostic value.
                    logger.error("Connection refused for {}:{} - NOT retrying: {}",
                            connection.getHost(), connection.getPort(), e.getMessage());

                    clearTerminal();
                    showPrimaryConnectionMessage(e.getMessage());
                } catch (de.kortty.policy.PolicyRestrictionException e) {
                    // The organization's policy refuses this connection (e.g. its server or jump
                    // server is blocked): no retry or automatic reconnect can change that.
                    configurationRefused = true;
                    lastError = e.getMessage();
                    // Host/port only, for the CodeQL reason given at the IllegalStateException branch.
                    logger.error("Connection to {}:{} refused by the enterprise policy - NOT retrying: {}",
                            connection.getHost(), connection.getPort(), e.getMessage());

                    clearTerminal();
                    showPrimaryConnectionMessage(e.getMessage());
                    showPrimaryConnectionMessage(de.kortty.policy.PolicyUiSupport.managedByOrganizationText());
                } catch (Exception e) {
                    lastError = I18n.get("terminal.connectionFailed") + ": " + e.getMessage();
                    logger.error("Failed to start terminal session (attempt {}/{}): {}", 
                                attempt, retryCount, e.getMessage(), e);
                    
                    // Show failure message
                    showPrimaryConnectionMessage(I18n.get("terminal.attemptFailed", attempt) + ": " + e.getMessage());
                    
                    // Wait before retry (except on last attempt)
                    if (attempt < retryCount && !authenticationFailed) {
                        try {
                            Thread.sleep(1000);
                        } catch (InterruptedException ie) {
                            Thread.currentThread().interrupt();
                            break;
                        }
                    }
                }
            }
            
            // All retries failed (or auth failed / configuration refused)
            if (!authenticationFailed && !configurationRefused) {
                clearTerminal();
                if (retryCount > 1) {
                    showPrimaryConnectionMessage(I18n.get("terminal.allAttemptsFailed", attempt));
                } else {
                    showPrimaryConnectionMessage(I18n.get("terminal.connectionFailed"));
                }
                showPrimaryConnectionMessage(I18n.get("terminal.timeout", connection.getConnectionTimeoutSeconds()));
                String finalError = lastError != null && !lastError.isEmpty() ? lastError : I18n.get("terminal.unknownError");
                showPrimaryConnectionMessage(finalError);
            }
            logger.error("All connection attempts failed for {}", connection.getDisplayName());
            // Record permanence before notifying, so the listener's auto-reconnect check sees it.
            lastConnectFailurePermanent = authenticationFailed || configurationRefused;

            // Notify disconnect listener about failure
            String errorMessage;
            if (hostKeyVerificationFailed || configurationRefused) {
                errorMessage = lastError != null && !lastError.isEmpty()
                    ? lastError : I18n.get("terminal.connectionFailed");
            } else if (authenticationFailed) {
                errorMessage = I18n.get("terminal.authFailed");
            } else {
                errorMessage = retryCount > 1
                    ? I18n.get("terminal.allAttemptsFailed", attempt)
                    : I18n.get("terminal.connectionFailed");
            }
            if (externalDisconnectListener != null) {
                Platform.runLater(() -> {
                    externalDisconnectListener.onDisconnect(errorMessage, true);
                });
            }
        }, "SSH-Connect-" + connection.getDisplayName());
        connectThread.setDaemon(true);
        connectThread.start();
    }
    
    /**
     * Starts the terminal logger if logging is enabled for this connection.
     */
    /**
     * The redaction applied to captured output: the connection's own password plus whatever the
     * organisation's policy mandates. Same construction the session journal gets — a log file the
     * user keeps for thirty days should not be the one place a password survives in the clear.
     */
    private de.kortty.core.SessionJournalRedactor buildCaptureRedactor() {
        de.kortty.core.SessionJournalRedactor redactor = new de.kortty.core.SessionJournalRedactor();
        if (password != null && !password.isBlank()) {
            redactor.addSecret(password);
        }
        redactor.setReplacements(de.kortty.core.SessionJournalService.policyReplacements());
        return redactor;
    }

    /**
     * A fresh redactor with this tab's known secrets — the same one captured output gets — for
     * masking terminal text before it leaves for an AI profile. The password itself stays private.
     */
    public de.kortty.core.SessionJournalRedactor createSecretRedactor() {
        return buildCaptureRedactor();
    }

    private void startLogger() {
        de.kortty.model.TerminalLogConfig logConfig = connection.getLogConfig();
        if (logConfig == null || !logConfig.isEnabled()) {
            return;
        }
        if (isIncognito()) {
            logger.info("Terminal log not started: incognito session");
            return;
        }
        
        try {
            terminalLogger = new de.kortty.core.TerminalLogger(
                logConfig, connection.getDisplayName(), buildCaptureRedactor());
            terminalLogger.setHost(connection.getHost());
            // Logging can give up on its own (disk full, volume unmounted); say so once instead of
            // leaving the user to discover an empty file later.
            terminalLogger.setWarningListener(reason ->
                showError(I18n.get("terminal.log.error.start", reason != null ? reason : "")));
            terminalLogger.start();
            // The Logfile Manager lists every folder a logger ever wrote into — Quick Connect
            // sessions and connections deleted later have no other trace.
            de.kortty.KorTTYApplication app = de.kortty.KorTTYApplication.getInstance();
            if (app != null && app.getGlobalSettingsManager() != null) {
                de.kortty.core.TerminalLogCatalog.rememberFolder(app.getGlobalSettingsManager(),
                    terminalLogger.directory(), logConfig.getRetentionDays());
            }
            if (logConfig.getFormat() != null) {
                // Measures actual logging sessions, not just configuration.
                de.kortty.telemetry.Telemetry.track(de.kortty.telemetry.TelemetryEvents.TERMINAL_LOG_STARTED,
                    Map.of("format", logConfig.getFormat().name().toLowerCase(Locale.ROOT)));
            }
            
            // Register data listener to capture terminal output (SSH or local shell)
            if (ttyConnector instanceof ObservableTtyConnector observableConnector) {
                terminalLoggerDataListener = data -> {
                    if (terminalLogger != null) {
                        terminalLogger.log(data, connection.getUsername(), observableConnector.getCurrentWorkingDirectory());
                    }
                };
                observableConnector.addDataListener(terminalLoggerDataListener);
            }
            
            logger.info("Terminal logging started");
        } catch (Exception e) {
            logger.error("Failed to start terminal logger: {}", e.getMessage(), e);
            showError(I18n.get("terminal.log.error.start", e.getMessage()));
        }
    }
    
    /**
     * Stops the terminal logger.
     */
    private void stopLogger() {
        if (terminalLogger != null) {
            terminalLogger.stop();
            terminalLogger = null;
            logger.info("Terminal logging stopped for {}", connection.getDisplayName());
        }
        if (ttyConnector instanceof ObservableTtyConnector observableConnector) {
            if (terminalLoggerDataListener != null) {
                observableConnector.removeDataListener(terminalLoggerDataListener);
                terminalLoggerDataListener = null;
            }
        }
    }

    // ==== Session journal ====

    /** The tab's session id, used for journal directory naming; set by TerminalTab. */
    public void setJournalTabSessionId(String tabSessionId) {
        this.journalTabSessionId = tabSessionId;
    }

    /** Handler the terminal-pane context menu "screenshot to journal" item calls; set by TerminalTab. */
    public void setJournalScreenshotHandler(java.util.function.Consumer<SithTermFxWidget> handler) {
        this.journalScreenshotHandler = handler;
    }

    /** Handler the terminal-pane context menu "note to journal" item calls; set by TerminalTab. */
    public void setJournalNoteHandler(Consumer<SithTermFxWidget> handler) {
        this.journalNoteHandler = handler;
    }

    void setPaneJournalStateListener(Runnable listener) {
        paneJournalStateListener = listener;
    }

    private void notifyPaneJournalStateChanged() {
        if (paneJournalStateListener != null) {
            paneJournalStateListener.run();
        }
    }

    private JournalCapture paneJournal(@Nullable SithTermFxWidget widget) {
        return widget != null ? paneJournals.get(widget) : null;
    }

    boolean hasPaneJournal() {
        return !paneJournals.isEmpty();
    }

    public boolean isSessionJournalActive() {
        return hasPaneJournal();
    }

    boolean journalsAllPanes() {
        return journalAllPanes;
    }

    void setJournalAllPanes(boolean all) {
        journalAllPanes = all;
        journalScopeChosen = true;
    }

    @Nullable SithTermFxWidget journalPane() {
        SithTermFxWidget focused = getFocusedWidget();
        return paneJournal(focused) != null ? focused
            : getOrderedWidgets().stream().filter(pane -> paneJournal(pane) != null).findFirst().orElse(null);
    }

    SessionJournalSession tabJournal() {
        return paneJournals.values().stream().findFirst().map(capture -> capture.session).orElse(null);
    }

    String journalSource(@Nullable SithTermFxWidget widget) {
        JournalCapture capture = paneJournal(widget);
        return capture != null ? capture.stream.source() : null;
    }

    public SessionJournalSession getSessionJournalSession() {
        return getSessionJournalSession(getFocusedWidget());
    }

    public SessionJournalSession getSessionJournalSession(@Nullable SithTermFxWidget widget) {
        JournalCapture capture = paneJournal(widget);
        return capture != null && capture.session.isActive() ? capture.session : null;
    }

    boolean hasPrimaryJournal() {
        return getSessionJournalSession(terminalWidget) != null;
    }

    boolean canStartPaneJournal(SithTermFxWidget widget) {
        return getOrderedWidgets().contains(widget) && journalConnector(widget) != null
            && de.kortty.policy.PolicyManager.effective().sessionJournalAllowed() && !isIncognito();
    }

    private @Nullable ObservableTtyConnector journalConnector(SithTermFxWidget widget) {
        TtyConnector base = unwrapTerminalEffectConnector(widget.getTtyConnector());
        return base instanceof ObservableTtyConnector observable && observable.isConnected() ? observable : null;
    }

    /** Receives the result of the AI connection test of an automatically started journal (FX thread). */
    public void setJournalAiPreflightListener(
            java.util.function.Consumer<de.kortty.core.SessionJournalAiPreflight.Result> listener) {
        this.journalAiPreflightListener = listener;
    }

    /** True when the running journal is configured to call the AI (so a connection test matters). */
    boolean sessionJournalWouldUseAi(SithTermFxWidget widget) {
        de.kortty.KorTTYApplication app = de.kortty.KorTTYApplication.getInstance();
        de.kortty.model.GlobalSettings settings = app != null && app.getGlobalSettingsManager() != null
            ? app.getGlobalSettingsManager().getSettings() : null;
        return de.kortty.core.SessionJournalAiPreflight.aiWouldRun(paneConnection(widget).getSessionJournalConfig(), settings);
    }

    /**
     * Tests the AI connection of the journal that just started automatically on connect. Capture
     * runs meanwhile, so nothing is lost; the tab shows a bar when the AI is not reachable.
     */
    public void runJournalAiPreflight() {
        if (!sessionJournalWouldUseAi(terminalWidget)) {
            return;
        }
        de.kortty.core.SessionJournalAiPreflight.checkAsync(de.kortty.core.SessionJournalAiSupport.applicationInvoker())
            .thenAccept(result -> {
                if (!result.ok()) {
                    logger.warn("Session journal AI connection test failed for {}: {}", connection.getHost(), result.message());
                }
                java.util.function.Consumer<de.kortty.core.SessionJournalAiPreflight.Result> listener = journalAiPreflightListener;
                if (listener != null) {
                    javafx.application.Platform.runLater(() -> listener.accept(result));
                }
            });
    }

    /** "Record without AI": the running journal keeps capturing but no longer calls the AI. */
    public void disableSessionJournalAi() {
        var session = tabJournal();
        if (session != null) {
            session.setAiSummariesEnabled(false);
        }
    }

    /**
     * Called from the connect success path. First connect with journaling enabled creates the
     * journal; after a reconnect the existing journal continues and only the data listener is
     * re-attached to the new connector.
     */
    private void startSessionJournal() {
        SithTermFxWidget widget = terminalWidget;
        if (widget != null && ttyConnector instanceof ObservableTtyConnector connector
                && startAutomaticPaneJournal(widget, connector, true)) {
            runJournalAiPreflight();
        }
    }

    private synchronized boolean startAutomaticPaneJournal(SithTermFxWidget widget,
            ObservableTtyConnector connector, boolean useConnectionSetting) {
        de.kortty.policy.EffectivePolicy policy = de.kortty.policy.PolicyManager.effective();
        if (cleanedUp || !policy.sessionJournalAllowed()) {
            return false;
        }
        JournalCapture current = paneJournal(widget);
        if (current != null) {
            current.session.noteReconnect();
            noteJournalIsolation(current.session, connector);
            current.bind(connector);
            return false;
        }
        ServerConnection paneConnection = paneConnection(widget);
        boolean requested = journalAllPanes || !journalScopeChosen && useConnectionSetting
            && paneConnection.getSessionJournalConfig().isEnabled();
        if (!policy.sessionJournalEnforced() && (!requested || isIncognito())) {
            return false;
        }
        try {
            boolean starting = tabJournal() == null;
            JournalCapture capture = createPaneCapture(widget, false, false);
            noteJournalIsolation(capture.session, connector);
            paneJournals.put(widget, capture);
            capture.bind(connector);
            return starting;
        } catch (java.io.IOException e) {
            logger.error("Failed to start session journal for {}: {}", paneConnection.getHost(), e.getMessage(), e);
            return false;
        }
    }

    /**
     * Counts an isolated or incognito session in the anonymous statistics (when the user allowed them):
     * the level asked for, the state reached, the OS family and whether the tab is incognito. Nothing
     * about the connection itself.
     */
    private void trackSessionIsolation(TtyConnector connector) {
        de.kortty.isolation.IsolationReport report = connector instanceof de.kortty.isolation.IsolationAware aware
            ? aware.isolationReport() : de.kortty.isolation.IsolationReport.NONE;
        boolean incognito = isIncognito();
        if (report.requested() == de.kortty.isolation.IsolationLevel.NONE && !incognito) {
            return;
        }
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        de.kortty.telemetry.Telemetry.track(de.kortty.telemetry.TelemetryEvents.SESSION_ISOLATION, Map.of(
            "level", report.requested().id(),
            "state", report.state().name().toLowerCase(Locale.ROOT),
            "os", os.contains("mac") ? "macos" : os.contains("win") ? "windows" : "linux",
            "incognito", incognito));
    }

    /** Writes the session's isolation into its journal, once per (re)connect. */
    private void noteJournalIsolation(SessionJournalSession journal, TtyConnector connector) {
        if (connector instanceof de.kortty.isolation.IsolationAware aware) {
            var report = aware.isolationReport();
            String state = report.state().name().toLowerCase(Locale.ROOT);
            journal.noteIsolation(report.backendId() != null ? state + " (" + report.backendId() + ")" : state);
        }
    }

    /** Enables capture mid-session, using only the selected pane's scrollback. FX thread. */
    synchronized boolean enablePaneJournal(SithTermFxWidget widget, boolean withoutAi) {
        if (getSessionJournalSession(widget) != null) {
            return true;
        }
        ObservableTtyConnector connector = journalConnector(widget);
        if (cleanedUp || connector == null || !canStartPaneJournal(widget)) {
            return false;
        }
        try {
            List<String> seedLines = readScrollbackForSeed(widget);
            JournalCapture capture = createPaneCapture(widget, true, withoutAi);
            capture.bind(connector);
            paneJournals.put(widget, capture);
            Thread seeder = new Thread(() -> {
                try {
                    capture.stream.appendSeedLines(seedLines);
                } catch (Exception e) {
                    logger.warn("Session journal seeding failed: {}", e.getMessage());
                } finally {
                    noteJournalIsolation(capture.session, connector);
                    capture.seedFinished();
                }
            }, "SessionJournal-Seed");
            seeder.setDaemon(true);
            seeder.start();
            return true;
        } catch (java.io.IOException e) {
            logger.error("Failed to enable session journal: {}", e.getMessage(), e);
            return false;
        }
    }

    /** Ends the shared journal through a tab-wide action, leaving its terminals open. */
    public void stopSessionJournal() {
        setJournalAllPanes(false);
        SessionJournalSession session = detachPaneJournals();
        if (session != null) {
            Thread worker = new Thread(() -> finishJournal(session), "SessionJournal-Stop");
            worker.setDaemon(true);
            worker.start();
        }
    }

    synchronized void stopPaneJournal(@Nullable SithTermFxWidget widget) {
        JournalCapture capture = widget != null ? paneJournals.remove(widget) : null;
        if (capture != null) {
            capture.detach();
            boolean last = paneJournals.isEmpty();
            Thread worker = new Thread(() -> {
                if (last) {
                    finishJournal(capture.session);
                } else {
                    capture.stream.close();
                }
            }, "SessionJournal-Stop");
            worker.setDaemon(true);
            worker.start();
        }
    }

    private synchronized SessionJournalSession detachPaneJournals() {
        List<JournalCapture> captures = List.copyOf(paneJournals.values());
        paneJournals.clear();
        for (JournalCapture capture : captures) {
            capture.detach();
        }
        return !captures.isEmpty() ? captures.getFirst().session : null;
    }

    private void closePaneJournals() {
        SessionJournalSession session = detachPaneJournals();
        if (session != null) {
            finishJournal(session);
        }
    }

    private void finishJournal(SessionJournalSession session) {
        // The KI-chats linked to this journal get their final copy now, frozen, before the journal closes. The
        // sync records the directory as stopped here, so a chat linked after this point is frozen as well. Its
        // own guard: a failing summary below must not leave a chat that is still followed.
        try {
            de.kortty.KorTTYApplication app = de.kortty.KorTTYApplication.getInstance();
            if (app != null && app.getSessionJournalChatSync() != null) {
                app.getSessionJournalChatSync().journalStopped(session.getDirectory());
            }
        } catch (Exception e) {
            logger.warn("Could not freeze the KI-chat copies of the closing journal: {}", e.getMessage());
        }
        try {
            de.kortty.KorTTYApplication app = de.kortty.KorTTYApplication.getInstance();
            if (app != null && app.getSessionJournalSummarizer() != null) {
                app.getSessionJournalSummarizer().onSessionClosing(session);
            }
        } catch (Exception e) {
            logger.warn("Session journal close summarization failed: {}", e.getMessage());
        }
        try {
            session.close();
        } catch (Exception e) {
            logger.warn("Error closing session journal: {}", e.getMessage());
        }
    }

    /**
     * Captures a PNG of the given split widget (or the whole terminal view) for the journal.
     * Must be called on the FX thread.
     */
    public byte[] captureJournalScreenshotPng(SithTermFxWidget widgetOrNull) throws java.io.IOException {
        javafx.scene.Node node = null;
        if (widgetOrNull != null && widgetOrNull.getTerminalPanel() != null) {
            node = widgetOrNull.getTerminalPanel().getPane();
        }
        if (node == null) {
            node = this;
        }
        javafx.scene.image.WritableImage image = node.snapshot(new javafx.scene.SnapshotParameters(), null);
        java.awt.image.BufferedImage buffered = javafx.embed.swing.SwingFXUtils.fromFXImage(image, null);
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(buffered, "png", out);
        return out.toByteArray();
    }

    private JournalCapture createPaneCapture(SithTermFxWidget widget, boolean seeded, boolean withoutAi)
            throws java.io.IOException {
        PaneOrigin origin = paneOrigins.resolve(widget, tabOrigin());
        var session = tabJournal();
        if (session == null) {
            session = createSessionJournal(origin, seeded, withoutAi);
            nextJournalSource = 1;
        } else if (origin.password() != null) {
            session.addKnownSecret(origin.password());
        }
        String source = I18n.get("terminal.journal.scope.source", nextJournalSource++,
            DisplayTextSanitizer.sanitize(origin.connection().getDisplayName(), 80));
        var stream = session.addTerminalCapture(session.redact(source),
            origin.connection().getSessionJournalConfig().isCaptureInput());
        return new JournalCapture(session, stream, !seeded);
    }

    private SessionJournalSession createSessionJournal(PaneOrigin origin, boolean seeded, boolean withoutAi)
            throws java.io.IOException {
        de.kortty.KorTTYApplication app = de.kortty.KorTTYApplication.getInstance();
        if (app == null || app.getSessionJournalService() == null) {
            throw new java.io.IOException("Session journal service not available");
        }
        GlobalSettings globalSettings = app.getGlobalSettingsManager() != null
            ? app.getGlobalSettingsManager().getSettings() : null;
        List<String> knownSecrets = origin.password() != null && !origin.password().isBlank()
            ? List.of(origin.password()) : List.of();
        String tabSessionId = journalTabSessionId != null ? journalTabSessionId : origin.connection().getId();
        var session = app.getSessionJournalService()
            .createSession(origin.connection(), tabSessionId, globalSettings, knownSecrets, seeded);
        session.start();
        if (withoutAi) {
            session.setAiSummariesEnabled(false);
        }
        var summarizer = app.getSessionJournalSummarizer();
        if (summarizer != null) {
            summarizer.register(session);
        }
        return session;
    }

    private void forwardJournalInputLine(@Nullable SithTermFxWidget widget, ObservableTtyConnector connector,
            String line) {
        JournalCapture capture = paneJournal(widget);
        if (capture != null && capture.ready && capture.connector == connector) {
            capture.stream.appendInputLine(line);
        }
    }

    /** Reads history + screen lines under the buffer lock for the retroactive seed. */
    private List<String> readScrollbackForSeed(SithTermFxWidget widget) {
        List<String> lines = new ArrayList<>();
        if (widget.getTerminalTextBuffer() == null) {
            return lines;
        }
        var textBuffer = widget.getTerminalTextBuffer();
        textBuffer.lock();
        try {
            if (textBuffer.getHistoryBuffer() != null) {
                collectSeedLines(textBuffer.getHistoryBuffer().getLines(), lines);
            }
            collectSeedLines(textBuffer.getScreenLines(), lines);
        } finally {
            textBuffer.unlock();
        }
        // Trailing blank screen padding is noise in the journal.
        while (!lines.isEmpty() && lines.get(lines.size() - 1).isBlank()) {
            lines.remove(lines.size() - 1);
        }
        return lines;
    }

    private static void collectSeedLines(String block, java.util.List<String> target) {
        if (block == null || block.isEmpty()) {
            return;
        }
        for (String line : block.split("\n", -1)) {
            target.add(line.stripTrailing());
        }
    }

    /**
     * Clears the terminal screen.
     */
    public void clearTerminal() {
        Platform.runLater(() -> {
            if (terminalWidget != null && terminalWidget.getTerminal() != null) {
                // Clear screen using ANSI escape sequence
                terminalWidget.getTerminal().writeCharacters("\033[2J\033[H");
            }
        });
    }
    
    /**
     * Shows an error message in the terminal.
     */
    public void showError(String message) {
        Platform.runLater(() -> {
            // Display error in terminal if possible
            SithTermFxWidget targetWidget = splitPane != null ? splitPane.getFocusedWidget() : terminalWidget;
            if (targetWidget != null && targetWidget.getTerminal() != null) {
                targetWidget.getTerminal().writeCharacters("\r\n*** " + message + " ***\r\n");
                forwardLocalOutputToJournal(targetWidget, "\r\n*** " + message + " ***\r\n");
                // korTTY's own text, not the session's: a highlight trigger must not fire on it.
                markHighlightBaseline(targetWidget);
            }
        });
    }
    
    /** Connection progress and errors belong to the primary pane even if a sibling has focus. */
    private void showPrimaryConnectionMessage(String message) {
        Platform.runLater(() -> showMessageInPane(terminalWidget, message));
    }

    /** Shows a message in the terminal (on new line). */
    public void showMessage(String message) {
        Platform.runLater(() -> {
            SithTermFxWidget targetWidget = splitPane != null ? splitPane.getFocusedWidget() : terminalWidget;
            if (targetWidget != null && targetWidget.getTerminal() != null) {
                writeLocalMessageToTerminal(targetWidget, message);
                markHighlightBaseline(targetWidget);
            }
        });
    }

    public void showAgentMessage(String message) {
        showAgentMessage(null, message);
    }

    public void showAgentMessage(@Nullable TerminalAgentRunContext runContext, String message) {
        Platform.runLater(() -> {
            SithTermFxWidget targetWidget = runContext != null && runContext.widget() != null
                ? runContext.widget()
                : (splitPane != null ? splitPane.getFocusedWidget() : terminalWidget);
            if (targetWidget != null && targetWidget.getTerminal() != null) {
                String prompt = resolvePromptForLocalRedisplay(targetWidget);
                writeLocalMessageToTerminal(targetWidget, message);
                writePromptForLocalRedisplay(targetWidget.getTerminal(), prompt);
                markHighlightBaseline(targetWidget);
            }
        });
    }

    /**
     * Writes korTTY's own {@code message} on a new line of {@code widget}, a pane of this tab, as
     * {@link #showMessage} does for the focused pane; a highlight trigger does not fire on it. FX thread.
     */
    public void showMessageInPane(SithTermFxWidget widget, String message) {
        if (widget == null || widget.getTerminal() == null || !getOrderedWidgets().contains(widget)) {
            return;
        }
        writeLocalMessageToTerminal(widget, message);
        markHighlightBaseline(widget);
    }

    private void writeLocalMessageToTerminal(SithTermFxWidget widget, String message) {
        Terminal terminal = widget.getTerminal();
        if (terminal == null || message == null || message.isBlank()) {
            return;
        }
        writeTerminalNewLine(terminal);
        StringBuilder journalChunk = new StringBuilder("\r\n");
        for (String line : normalizeTerminalMessageLines(message)) {
            terminal.writeUnwrappedString(line);
            writeTerminalNewLine(terminal);
            journalChunk.append(line).append("\r\n");
        }
        forwardLocalOutputToJournal(widget, journalChunk.toString());
    }

    /**
     * Locally rendered terminal text (AI-agent replies, app messages) never passes the connector
     * stream the journal taps, so it is fed into the capture pipeline here — through the same
     * ANSI/redaction path as remote output, and thus into the live log too. The leading newline
     * a caller includes flushes any half-received remote line first, mirroring what the screen
     * shows.
     */
    private void forwardLocalOutputToJournal(SithTermFxWidget widget, String text) {
        JournalCapture capture = paneJournal(widget);
        if (capture != null && capture.ready && text != null && !text.isBlank()) {
            capture.stream.appendOutputChunk(text);
        }
    }

    private void writeTerminalNewLine(Terminal terminal) {
        terminal.carriageReturn();
        terminal.newLine();
    }

    static List<String> normalizeTerminalMessageLines(String message) {
        if (message == null || message.isBlank()) {
            return List.of();
        }
        return message
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .lines()
            .map(String::stripTrailing)
            .toList();
    }

    private String resolvePromptForLocalRedisplay(SithTermFxWidget widget) {
        try {
            String screenLines = widget != null && widget.getTerminalTextBuffer() != null
                ? widget.getTerminalTextBuffer().getScreenLines()
                : "";
            return extractPromptForLocalRedisplay(
                screenLines,
                getTerminalAgentCommandName(),
                isTerminalAgentCommandNameCaseInsensitive());
        } catch (Exception e) {
            logger.debug("Failed to resolve terminal prompt for AI response redisplay: {}", e.getMessage());
            return "";
        }
    }

    static String extractPromptForLocalRedisplay(String screenLines, String commandName) {
        return extractPromptForLocalRedisplay(screenLines, commandName, false);
    }

    static String extractPromptForLocalRedisplay(
        String screenLines,
        String commandName,
        boolean caseInsensitiveCommandName) {
        if (screenLines == null || screenLines.isBlank()) {
            return "";
        }
        String normalized = screenLines
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .replaceAll("\\u001B\\[[;?0-9]*[ -/]*[@-~]", "")
            .replaceAll("\\u001B\\].*?(\\u0007|\\u001B\\\\)", "");
        String[] lines = normalized.split("\n", -1);
        for (int i = lines.length - 1; i >= 0; i--) {
            String line = lines[i].stripTrailing();
            if (line.isBlank()) {
                continue;
            }
            String prompt = extractPromptFromVisibleLine(line, commandName, caseInsensitiveCommandName);
            if (!prompt.isBlank()) {
                return prompt;
            }
        }
        return "";
    }

    private static String extractPromptFromVisibleLine(String line, String commandName) {
        return extractPromptFromVisibleLine(line, commandName, false);
    }

    private static String extractPromptFromVisibleLine(
        String line,
        String commandName,
        boolean caseInsensitiveCommandName) {
        if (looksLikeShellPrompt(line)) {
            return ensurePromptInputSpacing(line);
        }
        String command = extractAgentShortcutFromVisibleLine(line, commandName, caseInsensitiveCommandName);
        if (command == null || !line.stripTrailing().endsWith(command)) {
            return "";
        }
        String prompt = line.substring(0, line.length() - command.length()).stripTrailing();
        return looksLikeShellPrompt(prompt) ? ensurePromptInputSpacing(prompt) : "";
    }

    private static String ensurePromptInputSpacing(String prompt) {
        if (prompt == null || prompt.isBlank()) {
            return "";
        }
        return Character.isWhitespace(prompt.charAt(prompt.length() - 1)) ? prompt : prompt + " ";
    }

    private void writePromptForLocalRedisplay(Terminal terminal, String prompt) {
        if (terminal == null || prompt == null || prompt.isBlank()) {
            return;
        }
        terminal.writeUnwrappedString(prompt);
    }
    
    /**
     * Disconnects without destroying the UI. Use for reconnect - keeps terminal widget and split pane.
     */
    public void disconnectOnly() {
        stopAllTerminalAgentShellKeepAlives();
        stopLogger();
        JournalCapture capture = paneJournal(terminalWidget);
        if (capture != null) {
            capture.detach(ttyConnector);
        }
        // Released before the session closes; the reconnect that follows opens them again.
        tunnelManager.stop();
        if (ttyConnector != null) {
            reportTerminalDisconnected(ttyConnector);
            releaseAgentShortcutInputInterceptor(ttyConnector);
            try {
                ttyConnector.close();
            } catch (Exception e) {
                logger.warn("Error closing TtyConnector: {}", e.getMessage());
            }
            ttyConnector = null;
        }
    }

    /**
     * Cleans up resources (closes connection and destroys UI). Use when closing the tab.
     */
    public void cleanup() {
        // A split layout still being restored stops before its next pane and attaches nothing more.
        cleanedUp = true;
        splitReconnects.values().forEach(reconnect -> reconnect.timer.stop());
        splitReconnects.clear();
        disposeRemoteSidebar();
        onSessionStateChanged = null;
        paneWorkingDirectories.clear();
        // A bell, a finished command or a program's notification still on its way to the FX thread
        // must not mark or announce a closed tab, nor may a program's clipboard write still change
        // the clipboard.
        bellListener = null;
        // Closing the panes below must not recolor them one by one, nor update the closed tab's tooltip.
        paneColorScheme = null;
        paneConnectionsListener = null;
        isolationMarkersListener = null;
        commandFinishedListener = null;
        remoteNotificationListener = null;
        clipboardWriteListener = null;
        TerminalClipboardAccess access = clipboardAccess;
        clipboardAccess = null;
        if (access != null) {
            access.close();
        }
        highlightTriggerListener = null;
        pastePacer.cancelAll();
        releaseAllShellTitleListeners();
        cancelAllTerminalAgentRuns();
        stopAllTerminalAgentShellKeepAlives();
        detachTerminalRecordingSession();
        releaseAllCodingAgentMonitors();
        releaseAllTerminalHighlighters();
        releaseAllCodingAgentPaneState();
        shellIntegration.detachAll();
        stopLogger();
        closePaneJournals();
        stopAllEffects();
        closeTunnels();
        if (ttyConnector != null) {
            reportTerminalDisconnected(ttyConnector);
            releaseAgentShortcutInputInterceptor(ttyConnector);
            try {
                ttyConnector.close();
            } catch (Exception e) {
                logger.warn("Error closing TtyConnector: {}", e.getMessage());
            }
            ttyConnector = null;
        }
        if (splitPane != null) {
            try {
                splitPane.closeAll();
            } catch (Exception e) {
                logger.debug("Ignoring split pane cleanup exception: {}", e.getMessage());
            }
            splitPane = null;
        }
        onAgentConnectorDisconnected = null;
        Runnable agentTabClosed = onAgentTabClosed;
        onAgentTabClosed = null;
        if (agentTabClosed != null) {
            agentTabClosed.run();
        }
        releaseAllAgentShortcutInputInterceptors();
        terminalContainer = null;
        terminalAgentBusyStylesheetUrl = null;
        terminalAgentActivityPanels.clear();
        terminalAgentPromptDataListeners.clear();
        terminalAgentOscBuffers.clear();
        terminalAgentRunStates.clear();
        // Per-widget state: a still-running completion timer would pin the whole discarded
        // view graph via the FX master timer until it fires; the rest is reference hygiene so
        // a leaked TerminalView cannot keep every widget's scrollback buffer alive.
        for (PauseTransition completionTimer : commandCompletionTimerByWidget.values()) {
            completionTimer.stop();
        }
        commandCompletionTimerByWidget.clear();
        gutterMap.clear();
        lastTimestampLineByWidget.clear();
        timestampHistoryByWidget.clear();
        awaitingCommandCompletionByWidget.clear();
        commandStartLineByWidget.clear();
        commandEnterNanosByWidget.clear();
        scrollbackTrimTrackerByWidget.clear();
        agentShortcutBuffers.clear();
        paneOutputClocks.clear();
        terminalWidget = null;
    }
    
    // ---- SSH tunnels ----------------------------------------------------------------------

    /**
     * Opens the connection's enabled SSH tunnels on the primary pane's freshly connected session.
     * Runs on the JavaFX thread, see {@link #openTunnels}.
     */
    private void startTunnelsAfterConnect(TtyConnector connector) {
        if (pendingTunnelStartConnector == connector) {
            pendingTunnelStartConnector = null;
        }
        if (!tunnelHostIsCurrent(connector)) {
            return;
        }
        openTunnels(connector);
    }

    /**
     * Opens the connection's enabled SSH tunnels on {@code connector}'s session, replacing what the
     * tab ran before. Runs on the JavaFX thread: the tunnel list is copied here, where the
     * connection editor changes it, and a tunnel set the user has not confirmed yet is asked about
     * once. The forwards themselves open on a background thread.
     */
    private void openTunnels(TtyConnector connector) {
        // The previous owner's session is gone or is being replaced; until the attach below, no
        // pane of this tab carries tunnels a pane close could move.
        tunnelOwnerConnector = null;
        attachedTunnels = List.of();
        List<SSHTunnel> tunnels = SshTunnelManager.enabledTunnels(connection);
        evaluatedTunnels = tunnels;
        if (tunnels.isEmpty()) {
            tunnelManager.clear();
            return;
        }
        if (!(connector instanceof SshTtyConnector sshConnector)) {
            // Mosh carries the terminal over UDP; there is no SSH session left to forward over.
            // Say so in the status bar instead of ignoring the tunnels silently.
            logger.info("SSH tunnels not started for {}:{}: the connection does not use the SSH protocol",
                connection.getHost(), connection.getPort());
            tunnelManager.markNotStarted(tunnels, SshTunnelManager.Failure.UNSUPPORTED_PROTOCOL);
            return;
        }
        if (!SshTunnelManager.portForwardingAllowedByPolicy()) {
            logger.info("SSH tunnels not started for {}:{}: port forwarding is disabled by policy",
                connection.getHost(), connection.getPort());
            tunnelManager.markNotStarted(tunnels, SshTunnelManager.Failure.POLICY_DENIED);
            return;
        }
        boolean shared = connection.isTeamworkConnection();
        // Asked once per connection and tunnel set, remembered across restarts, asked again when
        // the tunnels or the server change; tunnels that would be refused anyway are not part of
        // the question.
        if (!tunnelApprovals.allows(connection, tunnels, startable -> confirmTunnelSet(startable, shared))) {
            tunnelManager.markNotStarted(tunnels, SshTunnelManager.Failure.NOT_CONFIRMED);
            return;
        }
        // The question may have been open for a while: the tab may be closed or reconnected now,
        // or the pane may be gone.
        if (!tunnelHostIsLive(connector)) {
            return;
        }
        org.apache.sshd.client.session.ClientSession session = sshConnector.getSession();
        if (session == null || !session.isOpen()) {
            return;
        }
        attachedTunnels = tunnels;
        attachedTunnelsShared = shared;
        tunnelOwnerConnector = sshConnector;
        attachTunnelsInBackground(session, tunnels, shared);
    }

    private boolean tunnelHostIsCurrent(TtyConnector connector) {
        return connector != null && connector == ttyConnector && terminalWidget != null && !tunnelManager.isClosed();
    }

    /** True while {@code connector} is the primary connector or still backs a pane of this tab. */
    private boolean tunnelHostIsLive(TtyConnector connector) {
        if (tunnelHostIsCurrent(connector)) {
            return true;
        }
        if (connector == null || terminalWidget == null || tunnelManager.isClosed() || splitPane == null) {
            return false;
        }
        for (SithTermFxWidget widget : splitPane.getAllWidgets()) {
            if (widget != null && unwrapTerminalEffectConnector(widget.getTtyConnector()) == connector) {
                return true;
            }
        }
        return false;
    }

    /**
     * Applies the connection's saved SSH tunnels to this tab right away, after the connection
     * editor stored them: switched-off or removed tunnels stop, a changed set replaces the running
     * one on the session that carries it (asking first if that set was never confirmed), and an
     * unchanged set keeps running untouched. While the tab is not connected nothing opens (only
     * switched-off tunnels leave the status bar); the next connect reads the saved tunnels anyway.
     * FX thread only.
     */
    public void applyTunnelSettings() {
        if (tunnelManager.isClosed() || terminalWidget == null) {
            return;
        }
        List<SSHTunnel> tunnels = SshTunnelManager.enabledTunnels(connection);
        if (tunnels.isEmpty()) {
            if (!tunnelManager.snapshot().isEmpty()) {
                logger.info("SSH tunnels to {}:{} stopped: they were switched off in the connection editor",
                    connection.getHost(), connection.getPort());
            }
            tunnelOwnerConnector = null;
            attachedTunnels = List.of();
            evaluatedTunnels = List.of();
            tunnelManager.clear();
            return;
        }
        // Disconnected (nothing can open now), or a connect that just succeeded is about to open
        // the saved tunnels itself: applying them here as well would attach or ask twice.
        TtyConnector primary = ttyConnector;
        if (primary == null || pendingTunnelStartConnector == primary) {
            return;
        }
        // Unchanged: running, refused, declined or failed as before; saving again retries nothing.
        if (SshTunnelManager.sameForwards(tunnels, evaluatedTunnels)) {
            return;
        }
        TtyConnector host = tunnelHostForSavedSettings();
        if (host == null) {
            return;
        }
        logger.info("Applying changed SSH tunnels to {}:{}", connection.getHost(), connection.getPort());
        tunnelManager.stop();
        openTunnels(host);
    }

    /**
     * The connector to open changed tunnels on: the pane that carries them now, else the primary
     * one, as long as it is connected. A Mosh primary counts too, so its status bar lists the new
     * tunnels as not started. Null while the tab is not connected, including the whole login of a
     * connect: its session is already open then, but not authenticated yet.
     */
    private TtyConnector tunnelHostForSavedSettings() {
        SshTtyConnector owner = tunnelOwnerConnector;
        if (owner != null && owner.getSession() != null && owner.getSession().isOpen() && tunnelHostIsLive(owner)) {
            return owner;
        }
        TtyConnector primary = ttyConnector;
        if (!tunnelHostIsCurrent(primary)) {
            return null;
        }
        if (primary instanceof SshTtyConnector sshPrimary) {
            return sshPrimary.isConnected() && sshPrimary.getSession() != null ? sshPrimary : null;
        }
        return primary.isConnected() ? primary : null;
    }

    /**
     * Shows the one-time question. It pops up right after login, while the user may still be
     * typing into the terminal, so type-ahead must never answer it with yes: "Not Now" is the
     * default and focused button (Enter, Space and Escape decline for this tab only), and
     * "Open Tunnels" has to be chosen on purpose.
     */
    private boolean confirmTunnelSet(List<SSHTunnel> startable, boolean shared) {
        javafx.scene.control.Alert alert = new javafx.scene.control.Alert(javafx.scene.control.Alert.AlertType.CONFIRMATION);
        DialogThemeHelper.applyTheme(alert);
        if (getScene() != null && getScene().getWindow() != null) {
            alert.initOwner(getScene().getWindow());
        }
        alert.setTitle(I18n.get("tunnel.approval.title"));
        alert.setHeaderText(I18n.get("tunnel.approval.header"));
        Label content = new Label(TunnelStatusSupport.approvalText(connection.getDisplayName(), startable, shared));
        content.setWrapText(true);
        content.setMaxWidth(560);
        alert.getDialogPane().setContent(content);
        javafx.scene.control.ButtonType open = new javafx.scene.control.ButtonType(
            I18n.get("tunnel.approval.open"), javafx.scene.control.ButtonBar.ButtonData.OK_DONE);
        javafx.scene.control.ButtonType skip = new javafx.scene.control.ButtonType(
            I18n.get("tunnel.approval.skip"), javafx.scene.control.ButtonBar.ButtonData.CANCEL_CLOSE);
        alert.getButtonTypes().setAll(skip, open);
        if (alert.getDialogPane().lookupButton(open) instanceof javafx.scene.control.Button openButton) {
            openButton.setDefaultButton(false);
        }
        if (alert.getDialogPane().lookupButton(skip) instanceof javafx.scene.control.Button skipButton) {
            skipButton.setDefaultButton(true);
            alert.setOnShown(event -> skipButton.requestFocus());
        }
        return alert.showAndWait().filter(open::equals).isPresent();
    }

    private void attachTunnelsInBackground(
            org.apache.sshd.client.session.ClientSession session, List<SSHTunnel> tunnels, boolean shared) {
        Thread attachThread = new Thread(() -> {
            try {
                tunnelManager.attach(session, tunnels, shared);
            } catch (RuntimeException e) {
                logger.warn("Opening SSH tunnels to {}:{} failed: {}",
                    connection.getHost(), connection.getPort(), e.getMessage());
            }
        }, "SSH-Tunnels-" + connection.getHost());
        attachThread.setDaemon(true);
        attachThread.start();
    }

    /**
     * Moves the tunnels to another pane of the same server once the pane that carried them is
     * gone. Skipped while that pane is still there — then its transport died and the reconnect
     * re-attaches. Splits to a different server never qualify. FX thread only.
     */
    private void rehomeTunnelsIfOwnerGone() {
        if (tunnelManager.isClosed() || splitPane == null || terminalWidget == null) {
            return;
        }
        SshTtyConnector owner = tunnelOwnerConnector;
        List<SSHTunnel> tunnels = attachedTunnels;
        if (owner == null || tunnels.isEmpty()) {
            return;
        }
        SshTtyConnector candidate = null;
        for (SithTermFxWidget widget : splitPane.getAllWidgets()) {
            TtyConnector base = widget != null ? unwrapTerminalEffectConnector(widget.getTtyConnector()) : null;
            if (base == owner) {
                return;
            }
            if (candidate == null && base instanceof SshTtyConnector sshConnector
                    && sshConnector.getConnection() == connection && sshConnector.getSession() != null) {
                candidate = sshConnector;
            }
        }
        if (candidate == null) {
            logger.info("SSH tunnels to {}:{} stopped: no pane of the tab is connected to that server any more",
                connection.getHost(), connection.getPort());
            tunnelOwnerConnector = null;
            tunnelManager.stop();
            return;
        }
        org.apache.sshd.client.session.ClientSession session = candidate.getSession();
        if (session == null) {
            return;
        }
        logger.info("Moving SSH tunnels to {}:{} to another pane of the tab", connection.getHost(), connection.getPort());
        tunnelOwnerConnector = candidate;
        attachTunnelsInBackground(session, tunnels, attachedTunnelsShared);
    }

    /** Closes the tab's tunnels for good. Idempotent and non-blocking; part of {@link #cleanup()}. */
    public void closeTunnels() {
        tunnelManager.close();
        tunnelOwnerConnector = null;
        attachedTunnels = List.of();
        evaluatedTunnels = List.of();
    }

    /** The status of every configured tunnel of this tab, for the status bar. Never blocks. */
    public List<SshTunnelManager.TunnelStatus> getTunnelStatuses() {
        return tunnelManager.snapshot();
    }

    /**
     * Checks if connected.
     */
    public boolean isConnected() {
        return ttyConnector != null && ttyConnector.isConnected();
    }

    /**
     * Returns true when a connected mosh4j session currently has no host traffic
     * for a while and is in transient network interruption mode.
     */
    public boolean isMoshNetworkInterrupted() {
        if (ttyConnector instanceof Mosh4jTtyConnector mosh4j) {
            return mosh4j.isNetworkInterrupted();
        }
        return false;
    }

    /**
     * Returns interruption start timestamp (epoch millis) for mosh4j sessions,
     * or -1 when no interruption is active.
     */
    public long getMoshInterruptionStartedAtMs() {
        if (ttyConnector instanceof Mosh4jTtyConnector mosh4j) {
            return mosh4j.getInterruptionStartedAtMs();
        }
        return -1L;
    }
    
    /**
     * Sends input to the terminal (for broadcast mode).
     */
    public void sendInput(String text) {
        if (ttyConnector != null && ttyConnector.isConnected()) {
            try {
                ttyConnector.write(text);
            } catch (java.io.IOException e) {
                logger.error("Failed to send input to terminal", e);
            }
        }
    }

    /**
     * Sends {@code text} followed by a Unix newline ({@code \n}) so an interactive POSIX shell
     * accepts the buffer as a complete line and executes it (same effect as pressing Enter).
     */
    public void sendInputLine(String text) {
        if (text == null) {
            return;
        }
        sendInput(text + "\n");
    }

    /**
     * Sends a generated command without letting the remote PTY echo the command text back to the terminal.
     * Falls back to normal sending for non-SSH connectors.
     */
    public void sendGeneratedInputLineHidden(String text) {
        if (text == null) {
            return;
        }
        TtyConnector connector = ttyConnector;
        if (!(connector instanceof SshTtyConnector) || !connector.isConnected()) {
            sendInputLine(text);
            return;
        }
        Thread sender = new Thread(() -> sendGeneratedInputLineHidden(connector, text), "terminal-hidden-input-sender");
        sender.setDaemon(true);
        sender.start();
    }

    /**
     * Runs {@code line} in {@code widget}, a pane of this tab, as Send to Terminal does for the tab: the
     * text plus a newline, written to that pane's session only (broadcast and multi-exec never mirror
     * it). A generated one-liner ({@code generatedOneLiner}) goes to an SSH session without the remote
     * echo of its base64 text. FX thread.
     *
     * @return whether the line was handed to a connected session; false for a pane that is gone or not
     *         connected
     */
    public boolean sendInputLineToPane(SithTermFxWidget widget, String line, boolean generatedOneLiner) {
        if (widget == null || line == null || !getOrderedWidgets().contains(widget)) {
            return false;
        }
        if (pastePacer.isPacing(widget)) {
            // The line would land between the lines of the paste the pane is still sending.
            return false;
        }
        TtyConnector connector = unwrapTerminalEffectConnector(widget.getTtyConnector());
        if (connector == null || !connector.isConnected()) {
            return false;
        }
        if (generatedOneLiner && connector instanceof SshTtyConnector) {
            Thread sender = new Thread(() -> sendGeneratedInputLineHidden(connector, line),
                "terminal-hidden-input-sender");
            sender.setDaemon(true);
            sender.start();
            return true;
        }
        try {
            connector.write(line + "\n");
            return true;
        } catch (IOException | RuntimeException e) {
            logger.warn("Failed to send a line to a terminal pane: {}", e.toString());
            return false;
        }
    }

    /**
     * Whether {@code widget}, a pane of this tab, is busy with input korTTY must not type into on its own: a
     * full-screen program such as {@code vim} or {@code less} has it (the alternate screen), which would take a
     * line as keystrokes, or it is still sending a paste line by line. FX thread.
     */
    public boolean isPaneBusyWithInput(SithTermFxWidget widget) {
        if (widget == null) {
            return false;
        }
        if (pastePacer.isPacing(widget)) {
            return true;
        }
        com.sithtermfx.core.model.TerminalTextBuffer buffer = widget.getTerminalTextBuffer();
        if (buffer == null) {
            return false;
        }
        buffer.lock();
        try {
            return buffer.isUsingAlternateBuffer();
        } finally {
            buffer.unlock();
        }
    }

    /** Whether {@code widget} is one of this tab's open panes. FX thread. */
    public boolean hasPane(@Nullable SithTermFxWidget widget) {
        return widget != null && terminalPanes().contains(widget);
    }

    /** Whether {@code widget}, a pane of this tab, has a connected session that can take input. FX thread. */
    public boolean isPaneConnected(@Nullable SithTermFxWidget widget) {
        if (!hasPane(widget)) {
            return false;
        }
        TtyConnector connector = unwrapTerminalEffectConnector(widget.getTtyConnector());
        return connector != null && connector.isConnected();
    }

    /**
     * Whether the shell of {@code widget}, a pane of this tab, is (suspected to be) running as another user or
     * host than the tab was opened with ({@link #isForeignSessionActive(TerminalAgentRunContext)}). False for a
     * pane without a connected session. FX thread (reads the screen buffer).
     */
    public boolean isPaneInForeignSession(@Nullable SithTermFxWidget widget) {
        if (!hasPane(widget)) {
            return false;
        }
        TerminalAgentRunContext context = createTerminalAgentRunContext(widget);
        return context != null && isForeignSessionActive(context);
    }

    /**
     * What the shell-integration marks of {@code widget}, a pane of this tab, say about its prompt: whether
     * its shell waits for a command, runs one, or cannot tell (no marks). Any thread.
     */
    ShellIntegrationController.PromptState panePromptState(@Nullable SithTermFxWidget widget) {
        return shellIntegration.promptState(widget);
    }

    /**
     * Whether {@code widget}, a pane of this tab, is still sending a paste line by line. FX thread.
     */
    public boolean isPanePastePacing(@Nullable SithTermFxWidget widget) {
        return widget != null && pastePacer.isPacing(widget);
    }

    /**
     * Whether a coding agent is detected in {@code widget} or a korTTY agent run drives it, so its
     * input belongs to that agent. FX thread.
     */
    public boolean isPaneDrivenByAgent(@Nullable SithTermFxWidget widget) {
        return widget != null && (hasTerminalAgentRuns(widget) || codingAgentStateOf(widget) != null);
    }

    /**
     * The connection {@code widget}'s session was opened for: a split to another server has its own,
     * every other pane belongs to the tab's connection. {@code null} only for a tab without one.
     */
    public @Nullable ServerConnection connectionOfPane(@Nullable SithTermFxWidget widget) {
        return highlightConnectionOf(widget);
    }

    private void sendGeneratedInputLineHidden(TtyConnector connector, String text) {
        try {
            connector.write("stty -echo\n");
            TimeUnit.MILLISECONDS.sleep(80);
            connector.write(buildEchoSuppressedGeneratedInput(text));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            restoreTerminalEcho(connector);
        } catch (IOException e) {
            logger.error("Failed to send generated input to terminal without echo", e);
            restoreTerminalEcho(connector);
        }
    }

    private void restoreTerminalEcho(TtyConnector connector) {
        if (connector == null || !connector.isConnected()) {
            return;
        }
        try {
            connector.write("stty echo\n");
        } catch (IOException e) {
            logger.debug("Failed to restore terminal echo after hidden generated input: {}", e.getMessage());
        }
    }

    static String buildEchoSuppressedGeneratedInput(String text) {
        String command = text != null ? text.stripTrailing() : "";
        if (command.isBlank()) {
            return "stty echo\n";
        }
        return "printf '\\033[1A\\r\\033[K\\033[1B\\r\\033[K\\033[1A\\r'; "
            + appendEchoRestore(command)
            + "\n";
    }

    private static String appendEchoRestore(String command) {
        int firstNewline = command.indexOf('\n');
        if (firstNewline >= 0) {
            return command.substring(0, firstNewline)
                + "; stty echo"
                + command.substring(firstNewline);
        }
        return command + "; stty echo";
    }
    
    /**
     * Copies selected text to clipboard.
     */
    public void copyToClipboard() {
        SithTermFxWidget focused = splitPane != null ? splitPane.getFocusedWidget() : terminalWidget;
        if (focused != null && focused.getTerminalPanel() != null) {
            // handleCopy(withCustomSelectors, byKeyStroke)
            focused.getTerminalPanel().handleCopy(false, false);
        }
    }
    
    /**
     * Toggles the visibility of all timestamp gutters in this terminal view.
     * When shown, previously recorded timestamps become visible immediately.
     *
     * @return true if gutters are now visible, false if hidden
     */
    public boolean toggleTimestampGutters() {
        boolean newVisible = !timestampGuttersVisibleState;
        setTimestampGuttersVisible(newVisible);
        return newVisible;
    }
    
    /**
     * Sets the visibility of all timestamp gutters in this terminal view.
     */
    public void setTimestampGuttersVisible(boolean visible) {
        boolean oldVisible = timestampGuttersVisibleState;
        timestampGuttersVisibleState = visible;
        for (Map.Entry<SithTermFxWidget, TimestampGutter> entry : gutterMap.entrySet()) {
            syncGutterFromHistory(entry.getKey(), entry.getValue());
            TimestampGutter gutter = entry.getValue();
            gutter.setVisible(visible);
            gutter.setManaged(visible);
        }
        if (oldVisible != visible) {
            adjustWindowWidthForTimestampToggle(oldVisible, visible);
        }
    }

    private void adjustWindowWidthForTimestampToggle(boolean oldVisible, boolean newVisible) {
        if (oldVisible == newVisible) return;
        Platform.runLater(() -> {
            Window window = getScene() != null ? getScene().getWindow() : null;
            if (!(window instanceof Stage stage)) return;
            if (stage.isMaximized() || stage.isFullScreen()) return;
            double delta = TimestampGutter.GUTTER_WIDTH;
            double targetWidth = stage.getWidth() + (newVisible ? delta : -delta);
            stage.setWidth(Math.max(640, targetWidth));
        });
        }
    
    /**
     * Sets a listener that is called whenever timestamp gutter visibility is toggled
     * from the context menu. Used by MainWindow to update the CheckMenuItem state.
     */
    public void setTimestampToggleListener(Runnable listener) {
        this.timestampToggleListener = listener;
    }
    
    /**
     * Returns whether timestamp gutters are currently visible.
     */
    public boolean isTimestampGuttersVisible() {
        return timestampGuttersVisibleState;
    }

    public void setTerminalScrollbarsVisible(boolean visible) {
        terminalScrollbarsVisible = visible;
        Runnable task = () -> {
            if (splitPane != null) {
                for (SithTermFxWidget widget : splitPane.getAllWidgets()) {
                    applyTerminalScrollbarVisibility(widget);
                }
                return;
            }
            applyTerminalScrollbarVisibility(terminalWidget);
        };
        if (Platform.isFxApplicationThread()) {
            task.run();
        } else {
            Platform.runLater(task);
        }
    }

    private void applyTerminalScrollbarVisibility(@Nullable SithTermFxWidget widget) {
        if (widget == null || widget.getTerminalPanel() == null) {
            return;
        }
        ScrollBar scrollBar = widget.getTerminalPanel().getScrollBar();
        if (scrollBar == null) {
            return;
        }
        scrollBar.setVisible(terminalScrollbarsVisible);
        scrollBar.setManaged(terminalScrollbarsVisible);
    }
    
    /**
     * Shows the find bar in the terminal.
     */
    public void showFind() {
        SithTermFxWidget focused = splitPane != null ? splitPane.getFocusedWidget() : terminalWidget;
        if (focused instanceof TerminalPaneActions actions) {
            actions.showFind();
        }
    }

    /**
     * Clears the scrollback and the screen of the focused pane but keeps the prompt line, as
     * <b>Clear Buffer</b> in the terminal's right-click menu does; while a full-screen program runs it
     * does nothing (see {@link TerminalPaneActions#clearBuffer()}). The command palette runs it.
     */
    public void clearFocusedBuffer() {
        if (getFocusedWidget() instanceof TerminalPaneActions actions) {
            actions.clearBuffer();
        }
    }

    /**
     * Starts quick select in the focused pane: every URL, path, address, hash and long number on
     * screen gets a label to copy it with, or to open it with Shift. See
     * {@link TerminalQuickSelectController}.
     */
    public void startQuickSelect() {
        SithTermFxWidget focused = splitPane != null ? splitPane.getFocusedWidget() : terminalWidget;
        if (quickSelect != null && focused instanceof KorttyTermWidget widget) {
            quickSelect.start(widget);
        }
    }
    
    /**
     * Scrolls the focused pane to its previous or next prompt (Edit &gt; Previous Prompt / Next
     * Prompt), see {@link ShellIntegrationController#jump}.
     */
    ShellIntegrationController.JumpResult jumpToPrompt(PromptNavigator.Direction direction) {
        SithTermFxWidget focused = splitPane != null ? splitPane.getFocusedWidget() : terminalWidget;
        if (focused == null) {
            return ShellIntegrationController.JumpResult.NO_PROMPTS;
        }
        return shellIntegration.jump(focused, direction);
    }

    /**
     * Selects or copies what the focused pane's newest finished command printed (Edit &gt; Select
     * Last Output / Copy Last Output), see {@link ShellIntegrationController#lastOutput}.
     */
    ShellIntegrationController.LastOutputResult lastOutput(ShellIntegrationController.LastOutputAction action) {
        SithTermFxWidget focused = splitPane != null ? splitPane.getFocusedWidget() : terminalWidget;
        if (focused == null) {
            return ShellIntegrationController.LastOutputResult.NO_PROMPTS;
        }
        return shellIntegration.lastOutput(focused, action);
    }

    /**
     * The shell-integration entries of {@code widget}'s context menu: Previous Prompt, Next Prompt,
     * Select Last Output and Copy Last Output while the pane has prompt marks (the jumps greyed out
     * while a full-screen program runs, the output entries also until a command finished),
     * otherwise Set Up Shell Integration…, which opens the guide page with the shell snippets. None
     * while shell integration is off or the pane's emulation cannot carry the marks.
     */
    private List<javafx.scene.control.MenuItem> buildShellIntegrationMenuItems(SithTermFxWidget widget) {
        return switch (shellIntegration.contextMenuEntries(widget)) {
            case NONE -> List.of();
            case NAVIGATION -> {
                boolean available = shellIntegration.canNavigate(widget);
                javafx.scene.control.MenuItem previous = new javafx.scene.control.MenuItem(
                    terminalContextMenuLabel(widget, "terminal.contextMenu.shellIntegration.previousPrompt"));
                previous.setOnAction(e -> shellIntegration.jump(widget, PromptNavigator.Direction.PREVIOUS));
                previous.setDisable(!available);
                javafx.scene.control.MenuItem next = new javafx.scene.control.MenuItem(
                    terminalContextMenuLabel(widget, "terminal.contextMenu.shellIntegration.nextPrompt"));
                next.setOnAction(e -> shellIntegration.jump(widget, PromptNavigator.Direction.NEXT));
                next.setDisable(!available);
                boolean outputAvailable = available && shellIntegration.hasFinishedCommand(widget);
                javafx.scene.control.MenuItem selectOutput = new javafx.scene.control.MenuItem(
                    I18n.get("terminal.contextMenu.shellIntegration.selectLastOutput"));
                selectOutput.setOnAction(e -> showShellIntegrationStatus(
                    shellIntegration.lastOutput(widget, ShellIntegrationController.LastOutputAction.SELECT)));
                selectOutput.setDisable(!outputAvailable);
                javafx.scene.control.MenuItem copyOutput = new javafx.scene.control.MenuItem(
                    I18n.get("terminal.contextMenu.shellIntegration.copyLastOutput"));
                copyOutput.setOnAction(e -> showShellIntegrationStatus(
                    shellIntegration.lastOutput(widget, ShellIntegrationController.LastOutputAction.COPY)));
                copyOutput.setDisable(!outputAvailable);
                yield List.of(previous, next, selectOutput, copyOutput);
            }
            case SETUP -> {
                javafx.scene.control.MenuItem setup = new javafx.scene.control.MenuItem(
                    I18n.get("terminal.contextMenu.shellIntegration.setup"));
                setup.setOnAction(e -> openShellIntegrationSetup(widget));
                yield List.of(setup);
            }
        };
    }

    /** Shows what Select or Copy Last Output did in the status bar of this view's window. */
    private void showShellIntegrationStatus(ShellIntegrationController.LastOutputResult result) {
        javafx.stage.Window window = getScene() != null ? getScene().getWindow() : null;
        MainWindow mainWindow = MainWindow.findByStage(window);
        if (mainWindow != null) {
            mainWindow.showStatusMessage(I18n.get(result.statusKey()));
        }
    }

    /**
     * Set Up Shell Integration…: the window with the shell snippets, on the tab of {@code widget}'s
     * local shell when korTTY knows it.
     */
    private void openShellIntegrationSetup(SithTermFxWidget widget) {
        try {
            javafx.stage.Window window = getScene() != null ? getScene().getWindow() : null;
            ShellIntegrationSetupDialog.open(window, localShellSnippet(widget));
        } catch (RuntimeException e) {
            logger.warn("Could not open the shell integration setup", e);
        }
    }

    /**
     * The snippet for the shell of {@code widget}'s local shell tab, or null: for SSH and Mosh, whose
     * remote shell korTTY does not know, for the default shell on Windows, and for a command that
     * starts no bash, zsh or fish directly.
     */
    private static @Nullable ShellIntegrationSnippet localShellSnippet(SithTermFxWidget widget) {
        TtyConnector base = unwrapTerminalEffectConnector(widget.getTtyConnector());
        if (!(base instanceof LocalShellTtyConnector local)) {
            return null;
        }
        String command = local.getConnection() != null ? local.getConnection().getLocalShellCommand() : null;
        if (command == null || command.isBlank()) {
            return LocalShellTtyConnector.isWindows() ? null : ShellIntegrationSnippet.forShell(System.getenv("SHELL"));
        }
        java.util.List<String> tokens = ServerConnection.tokenizeLocalShellCommand(command);
        return tokens.isEmpty() ? null : ShellIntegrationSnippet.forShell(tokens.get(0));
    }

    /**
     * Pastes the clipboard into the focused pane, through {@link #pasteGuard} like every terminal paste.
     */
    public void pasteFromClipboard() {
        SithTermFxWidget focused = splitPane != null ? splitPane.getFocusedWidget() : terminalWidget;
        if (focused != null && focused.getTerminalPanel() != null) {
            focused.getTerminalPanel().handlePaste();
        }
    }
    
    /**
     * Zooms the terminal font.
     * Uses SithTermFX 1.2.0's native dynamic font size support.
     */
    public void zoom(int delta) {
        if (delta > 0) {
            sharedFontSource.increaseFontSize(delta);
        } else if (delta < 0) {
            sharedFontSource.decreaseFontSize(-delta);
        }
        logger.debug("Zoom changed to font size: {}", sharedFontSource.getFontSize());
    }
    
    /**
     * Applies font family and size from the given connection settings to this terminal view.
     * Use this to refresh the display when connection settings were changed (e.g. in Connection Manager).
     */
    public void applyConnectionSettings(ConnectionSettings s) {
        if (s == null) return;
        // A theme picked from the context menu stays on this tab across refreshes.
        ConnectionSettings resolved = runtimeThemeOverride.applyOver(resolveEffectiveSettings(s), isThemeFontApplyEnabled());
        ConnectionSettings effective = resolved;
        String themeId = resolved.getThemeId();
        if (themeId != null && !themeId.isEmpty()) {
            try {
                var tm = KorTTYApplication.getInstance().getThemeManager();
                if (tm != null) {
                    effective = tm.resolveSettings(resolved, themeId, isThemeFontApplyEnabled());
                }
            } catch (Exception e) {
                logger.debug("Could not resolve theme '{}' while applying settings: {}", themeId, e.getMessage());
            }
        }

        String family = effective.getFontFamily();
        if (family == null || family.isEmpty()) family = "Monospaced";
        int size = effective.getFontSize();
        if (size <= 0) size = defaultFontSize;
        settings.setFontFamily(family);
        settings.setFontSize(size);
        settings.setForegroundColor(effective.getForegroundColor());
        settings.setBackgroundColor(effective.getBackgroundColor());
        settings.setCursorColor(effective.getCursorColor());
        settings.setCursorStyle(effective.getCursorStyle());
        settings.setTerminalColorsEnabled(effective.isTerminalColorsEnabled());
        // ANSI palette, selection colour and bold text mode: every pane provider reads this
        // settings object, but caches the resolved palette, so refresh them before the repaint below.
        settings.copyTerminalPaletteFrom(effective);
        refreshPanePalettes();
        sharedFontSource.setFontSize(size);
        settings.setScrollbackMemoryMb(effective.getScrollbackMemoryMb());
        settings.setScrollbackCompression(effective.isScrollbackCompression());
        applyScrollbackMemory();

        if (splitPane != null) {
            for (SithTermFxWidget w : splitPane.getAllWidgets()) {
                applyStyleStateColors(w);
                applyCursorShape(w);
                setCursorVisible(w, true);
            }
        } else if (terminalWidget != null) {
            applyStyleStateColors(terminalWidget);
            applyCursorShape(terminalWidget);
            setCursorVisible(terminalWidget, true);
        }

        // Keep timestamp gutter colors in sync with applied theme/colors.
        try {
            for (var entry : gutterMap.entrySet()) {
                var gutter = entry.getValue();
                if (gutter != null) {
                    gutter.setGutterBackgroundColor(Color.web(settings.getBackgroundColor()));
                    gutter.setGutterTextColor(Color.web(settings.getForegroundColor()));
                    gutter.setTimestampFont(settings.getFontFamily(), sharedFontSource.getFontSize());
                }
            }
        } catch (Exception e) {
            logger.debug("Could not refresh timestamp gutter colors: {}", e.getMessage());
        }

        logger.debug("Applied connection settings: {} {}pt", family, size);
        // Effect panes keep their per-pane override (resolved in applyStyleStateColors / getTerminalFont),
        // so applying connection settings tab-wide never overwrites a pane that is running an effect.
    }

    /**
     * Gives every open pane the scrollback memory limit and compression setting from
     * {@link #settings}. Unlike the line limit, both apply to running terminals: lowering the limit
     * drops the oldest lines at once.
     */
    void applyScrollbackMemory() {
        for (SithTermFxWidget widget : getOrderedWidgets()) {
            applyScrollbackMemory(widget.getTerminalTextBuffer(), settings);
        }
    }

    /** Gives one pane's buffer the scrollback memory limit and compression setting of {@code settings}. */
    static void applyScrollbackMemory(TerminalTextBuffer buffer, ConnectionSettings settings) {
        long limit = settings.getScrollbackMemoryBytes();
        if (buffer.getHistoryMemoryLimit() != limit) {
            buffer.setHistoryMemoryLimit(limit);
        }
        if (buffer.isScrollbackCompressionEnabled() != settings.isScrollbackCompression()) {
            buffer.setScrollbackCompressionEnabled(settings.isScrollbackCompression());
        }
    }

    /** Lets every pane re-read the ANSI palette and selection colour from {@link #settings}. */
    private void refreshPanePalettes() {
        paneProviders.values().forEach(KorTTYSettingsProvider::refreshPalette);
        // The single-terminal fallback has no split pane that would have registered its provider.
        if (terminalWidget != null && terminalWidget.getSettingsProvider() instanceof KorTTYSettingsProvider provider) {
            provider.refreshPalette();
        }
    }

    private boolean isThemeFontApplyEnabled() {
        try {
            var gs = KorTTYApplication.getInstance().getGlobalSettingsManager().getSettings();
            return gs != null && gs.isApplyThemeFonts();
        } catch (Exception e) {
            return false;
        }
    }
    
    /**
     * Resets the terminal font size and family to the baseline: what this tab had at open (connectionSaved*),
     * then config manager, then global. Using the tab-open baseline ensures reset matches what the user saw when connecting.
     */
    public void resetZoom() {
        // 1) Prefer the font we had at tab open (user connected with this size/family)
        if (connectionSavedFontSize > 0) {
            String family = (connectionSavedFontFamily != null && !connectionSavedFontFamily.isEmpty())
                    ? connectionSavedFontFamily : "Monospaced";
            settings.setFontFamily(family);
            settings.setFontSize(connectionSavedFontSize);
            sharedFontSource.setFontSize(connectionSavedFontSize);
            logger.debug("Zoom reset to tab-open baseline: {} {}pt", family, connectionSavedFontSize);
            return;
        }
        // 2) Fallback: config manager or tab connection or global
        ConnectionSettings toApply = null;
        try {
            if (connection != null && connection.getId() != null) {
                ServerConnection stored = KorTTYApplication.getInstance().getConfigManager().getConnectionById(connection.getId());
                if (stored != null && stored.getSettings() != null) toApply = stored.getSettings();
            }
            if (toApply == null && connection != null && connection.getSettings() != null && connection.getSettings().getFontSize() > 0) {
                toApply = connection.getSettings();
            }
            if (toApply == null || toApply.getFontSize() <= 0) {
                var gs = KorTTYApplication.getInstance().getGlobalSettingsManager().getSettings();
                if (gs != null && gs.getDefaultTerminalSettings() != null) toApply = gs.getDefaultTerminalSettings();
            }
            if (toApply != null && toApply.getFontSize() > 0) {
                applyConnectionSettings(toApply);
                return;
            }
        } catch (Exception e) {
            logger.debug("Could not get stored font for reset: {}", e.getMessage());
        }
        sharedFontSource.setFontSize(defaultFontSize);
    }
    
    /**
     * Sets the terminal font size (e.g. when restoring project zoom level).
     */
    public void setFontSize(int fontSize) {
        sharedFontSource.setFontSize(fontSize);
        logger.debug("Font size set to: {}", fontSize);
    }
    
    /**
     * The tab's split layout for saving in a project, or {@code null} with a single pane. The panes
     * are numbered from left to right and top to bottom; a pane that runs another saved connection
     * than the tab's (one split to another server, and the panes split from it on the same server)
     * names that connection, so a restore opens it there and not on the tab's server. While a pane is
     * zoomed, the layout without the zoom is saved. JavaFX thread.
     */
    public de.kortty.model.SplitPaneState getSplitState() {
        if (splitPane == null || splitPane.getWidgetCount() <= 1) {
            return null;
        }
        return SplitLayoutRestorePlan.capture(splitPane.snapshotLayout(), this::savedConnectionIdOf);
    }

    /**
     * {@link #getSplitState()} for the session snapshot: each pane that runs a local shell also names
     * its working directory, a field only the session snapshot keeps ({@link PaneWorkingDirectoryTracker});
     * a remote pane names none. Never blocks. JavaFX thread.
     */
    public de.kortty.model.SplitPaneState getSessionSplitState() {
        if (splitPane == null || splitPane.getWidgetCount() <= 1) {
            return null;
        }
        return getSessionSplitState(pane -> null);
    }

    /**
     * {@link #getSessionSplitState()} with each pane's saved-output file, as {@code scrollbackRefOf}
     * names it (Settings › Window › Session Restore). Never blocks. JavaFX thread.
     */
    public de.kortty.model.SplitPaneState getSessionSplitState(
            java.util.function.Function<SithTermFxWidget, String> scrollbackRefOf) {
        if (splitPane == null || splitPane.getWidgetCount() <= 1) {
            return null;
        }
        return SplitLayoutRestorePlan.capture(splitPane.snapshotLayout(), this::savedConnectionIdOf,
            this::sessionWorkingDirectoryOf, scrollbackRefOf::apply);
    }

    /**
     * The working directory the session snapshot keeps for this tab's first pane: the directory its
     * local shell is in, or the one it is still waiting to start in after a restore; {@code null} for
     * a remote tab. Never blocks. JavaFX thread.
     */
    public @Nullable String getSessionWorkingDirectory() {
        String waiting = restoredWorkingDirectory.get();
        if (waiting != null) {
            return waiting;
        }
        return sessionWorkingDirectoryOf(terminalWidget);
    }

    /**
     * The directory the session snapshot restarts this tab's local shell in, set before
     * {@link #connect()}; used once, by the first successful connect, and only while it still exists.
     * A remote tab ignores it: a restore never types {@code cd} into a remote shell.
     */
    public void setRestoredWorkingDirectory(@Nullable String directory) {
        restoredWorkingDirectory.set(de.kortty.core.SessionWorkingDirectory.forSnapshot(directory));
    }

    /** A pane's local-shell directory for the session snapshot, or null for a remote pane. */
    private @Nullable String sessionWorkingDirectoryOf(@Nullable SithTermFxWidget pane) {
        if (pane == null) {
            return null;
        }
        TtyConnector base = unwrapTerminalEffectConnector(pane.getTtyConnector());
        if (!(base instanceof LocalShellTtyConnector local) || !local.isConnected()
            || local.isForeignSessionSuspected()) {
            return null;
        }
        return paneWorkingDirectories.snapshotDirectory(pane, local.getCurrentWorkingDirectory(),
            liveWorkingDirectoryRead(local));
    }

    /** The saved connection a pane runs when it is not the tab's, or null for the tab's own. */
    private @Nullable String savedConnectionIdOf(SithTermFxWidget pane) {
        PaneOrigin own = paneOrigins.recorded(pane);
        return own != null ? own.connection().getId() : null;
    }
    
    /**
     * The visible screen of the primary pane only, padded to the full width — what a saved project
     * stores for this tab. Not the scrollback, not the cursor position, not the other split panes.
     */
    public String getTerminalHistory() {
        if (terminalWidget != null && terminalWidget.getTerminalTextBuffer() != null) {
            return terminalWidget.getTerminalTextBuffer().getScreenLines();
        }
        return "";
    }
    
    private volatile boolean hasReplayedOutput;

    /** Sanitized rows of a project's saved screen, waiting for the first successful connect. */
    private record PendingRestoredHistory(List<String> lines, @Nullable LocalDateTime savedAt) {
    }

    /**
     * Queues the screen text a project saved for this tab. It is shown dimmed, between two marker
     * rows, in the primary pane when the next connect succeeds — written straight into the emulator
     * before it starts reading the connection, so it is never sent to the server, never reaches the
     * remote shell or its history, and is not fed to a session journal that starts with the
     * connection (a journal enabled later seeds itself from the scrollback, block included).
     *
     * <p>Call it on the FX thread before {@link #connect()}. If every attempt fails, the block stays
     * queued and is shown on the next successful reconnect, exactly once.
     *
     * @param raw the saved text; blank or control-only text queues nothing
     * @param savedAt when the project was saved, {@code null} when unknown
     */
    public void setPendingRestoredHistory(@Nullable String raw, @Nullable LocalDateTime savedAt) {
        List<String> lines = RestoredHistoryReplay.sanitize(raw);
        pendingRestoredHistory.set(lines.isEmpty() ? null : new PendingRestoredHistory(lines, savedAt));
    }

    /** Writes the queued restored block into {@code widget}; FX thread, before {@code start()}. */
    private void replayPendingRestoredHistory(SithTermFxWidget widget) {
        if (widget == null || widget.getTerminal() == null) {
            return;
        }
        PendingRestoredHistory pending = pendingRestoredHistory.getAndSet(null);
        if (pending == null) {
            return;
        }
        replayRestoredOutput(widget, pending);
    }

    /**
     * Writes restored rows into {@code widget} through {@link RestoredHistoryReplay}: sanitized, dimmed,
     * between two marker rows, into the emulator only — never to the connection. Then marks the
     * highlight baseline, so a trigger does not fire on old output. FX thread, before {@code start()}.
     */
    private void replayRestoredOutput(SithTermFxWidget widget, PendingRestoredHistory pending) {
        hasReplayedOutput = true;
        try {
            String header = pending.savedAt() != null
                ? I18n.get("terminal.restoredHistory.header",
                    RestoredHistoryReplay.formatSavedAt(pending.savedAt(), currentUiLocale()))
                : I18n.get("terminal.restoredHistory.headerUndated");
            RestoredHistoryReplay.replay(widget.getTerminal(), pending.lines(), header,
                I18n.get("terminal.restoredHistory.footer"));
            logger.info("Showed {} restored rows locally", pending.lines().size());
        } catch (RuntimeException e) {
            // Old output is a convenience; it must never keep the live session from starting.
            logger.warn("Could not show the restored output: {}", e.getMessage());
        } finally {
            // The restored rows are old output: a highlight trigger must not fire on them.
            markHighlightBaseline(widget);
        }
    }

    /**
     * Restores the output the session snapshot saved for this tab's panes (Settings › Window ›
     * Session Restore). Call it on the FX thread before {@link #connect()}.
     *
     * <p>{@code loader} runs off the FX thread only: the primary pane's file ({@code primaryRef}) is
     * read on the connect thread once the connection is up and shown like a project's saved screen
     * ({@link #setPendingRestoredHistory}); each split pane's file is read while its pane is prepared
     * and shown right before the pane starts. Either way the rows go into the emulator only,
     * sanitized and dimmed, and never to the server.
     *
     * @param primaryRef the primary pane's file name, or null
     * @param loader     reads and decrypts a file by its name; null restores nothing
     */
    public void setRestoredScrollback(@Nullable String primaryRef,
            java.util.function.@Nullable Function<String, Optional<de.kortty.core.ScrollbackSnapshotCodec.Decoded>> loader) {
        restoredScrollbackLoader = loader;
        restoredPrimaryScrollbackRef = loader != null ? primaryRef : null;
        pendingScrollbackRef.set(loader != null ? primaryRef : null);
    }

    /** Loads the primary pane's saved output into the pending restored block; connect thread. */
    private void loadPendingRestoredScrollback() {
        String ref = pendingScrollbackRef.getAndSet(null);
        PendingRestoredHistory loaded = ref != null ? loadRestoredScrollback(ref) : null;
        if (loaded != null) {
            // A project's saved screen, if there is one, stays: a session snapshot has none.
            pendingRestoredHistory.compareAndSet(null, loaded);
        }
    }

    /** One file of saved output as rows to replay, or null; never on the FX thread. */
    private @Nullable PendingRestoredHistory loadRestoredScrollback(@Nullable String ref) {
        java.util.function.Function<String, Optional<de.kortty.core.ScrollbackSnapshotCodec.Decoded>> loader =
            restoredScrollbackLoader;
        if (ref == null || loader == null) {
            return null;
        }
        try {
            Optional<de.kortty.core.ScrollbackSnapshotCodec.Decoded> decoded = loader.apply(ref);
            if (decoded.isEmpty()) {
                return null;
            }
            List<String> lines = RestoredHistoryReplay.sanitize(String.join("\n", decoded.get().lines()));
            if (lines.isEmpty()) {
                return null;
            }
            LocalDateTime savedAt = decoded.get().savedAtMillis() > 0
                ? LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(decoded.get().savedAtMillis()),
                    java.time.ZoneId.systemDefault())
                : null;
            return new PendingRestoredHistory(lines, savedAt);
        } catch (RuntimeException e) {
            logger.warn("Saved terminal output could not be loaded: {}", e.toString());
            return null;
        }
    }

    /**
     * The file name the session snapshot names for this tab's primary pane's saved output: the one it
     * is still waiting to show, else {@code refOf}'s. JavaFX thread.
     */
    public @Nullable String getSessionScrollbackRef(java.util.function.Function<SithTermFxWidget, String> refOf) {
        String waiting = pendingScrollbackRef.get();
        if (waiting != null) {
            return waiting;
        }
        return terminalWidget != null ? refOf.apply(terminalWidget) : null;
    }

    /** Every open pane of this tab: the split panes, or the single pane. JavaFX thread. */
    public List<SithTermFxWidget> getOpenPanes() {
        if (splitPane != null) {
            return splitPane.getAllWidgets();
        }
        return terminalWidget != null ? List.of(terminalWidget) : List.of();
    }

    /** When {@code pane} last received output ({@link PaneOutputClock#NEVER} for never). Any thread. */
    public long lastPaneOutputNanos(@Nullable SithTermFxWidget pane) {
        PaneOutputClock clock = pane != null ? paneOutputClocks.get(pane) : null;
        return clock != null ? clock.lastOutputNanos() : PaneOutputClock.NEVER;
    }

    /**
     * The newest {@code maxLines} lines of {@code pane}, read under its buffer lock and bounded
     * ({@link PaneTailReader}); null while the pane shows the alternate screen. Any thread.
     */
    public @Nullable List<String> readPaneTail(@Nullable SithTermFxWidget pane, int maxLines) {
        return pane != null ? PaneTailReader.readTail(pane.getTerminalTextBuffer(), maxLines, hasReplayedOutput) : List.of();
    }

    private static @Nullable Locale currentUiLocale() {
        try {
            return de.kortty.core.LanguageManager.getInstance().getCurrentLocale();
        } catch (RuntimeException e) {
            return null;
        }
    }
    
    public ServerConnection getConnection() {
        return connection;
    }
    
    public SshTtyConnector getTtyConnector() {
        return ttyConnector instanceof SshTtyConnector ssh ? ssh : null;
    }

    /**
     * Informs the connector whether this terminal tab is the active (focused) one.
     * Used by Mosh4j to avoid showing a false "connection interrupted" when the user switched to another tab.
     */
    public void setTerminalActive(boolean active) {
        if (ttyConnector instanceof Mosh4jTtyConnector mosh) {
            mosh.setTerminalActive(active);
        }
    }

    /**
     * Rebuilds a saved split layout around this tab's first pane, as opening a project does once the
     * tab's first session is up ({@link TerminalTab#addOnFirstConnected}); JavaFX thread.
     *
     * <p>The panes open one after the other on a background thread, so the window stays responsive
     * and nothing waits on the JavaFX thread: each new pane's connector is built and connected there
     * and then attached beside its pane in one hop to the JavaFX thread
     * ({@link #attachSplitPane}), without the modal "Connecting" stage of an interactive split. A
     * host-key question and keyboard-interactive prompts still appear, because the SSH connector
     * shows them on the JavaFX thread itself, and an access reason this tab was already asked for
     * (a CyberArk-style server) is replayed from the tab's {@link de.kortty.core.AccessReasonMemory}.
     * A pane on the tab's connection signs in like the tab; a pane that ran another saved
     * connection opens on that one when it can sign in without asking ({@link ConnectionAuthResolver},
     * never interactive). Both pass the enterprise server policy ({@link SplitConnectionPolicy}). A
     * pane that cannot open leaves out the panes split from it; {@code onDone} hears how many and
     * why. The saved dividers are applied two pulses after the last split.
     *
     * @param state  the saved layout; nothing happens for a single pane
     * @param onDone called on the JavaFX thread once every pane was tried, unless the tab closed
     *     first; may be null
     */
    public void restoreSplitLayout(@Nullable de.kortty.model.SplitPaneState state,
                                   @Nullable Consumer<SplitLayoutRestorePlan.Summary> onDone) {
        SplitLayoutRestorePlan plan = SplitLayoutRestorePlan.plan(state);
        if (plan.steps().isEmpty() || splitPane == null) {
            return;
        }
        if (plan.truncated()) {
            logger.warn("The saved split layout has more than {} panes or {} levels; only that much is restored",
                SplitLayoutRestorePlan.MAX_PANES, SplitLayoutRestorePlan.MAX_DEPTH);
        }
        List<SithTermFxWidget> panes = splitPane.getAllWidgets();
        SithTermFxWidget firstPane = panes.contains(terminalWidget) ? terminalWidget : panes.isEmpty() ? null : panes.get(0);
        if (firstPane == null) {
            return;
        }
        logger.info("Restoring a split layout of {} panes", plan.paneCount());
        // Read on the JavaFX thread now: the tab's connection, password and key as the panes inherit them.
        PaneOrigin tab = tabOrigin();
        String tabConnectionId = connection != null ? connection.getId() : null;
        Map<Integer, SithTermFxWidget> opened = new ConcurrentHashMap<>();
        opened.put(0, firstPane);
        Map<Integer, SplitLayoutRestorePlan.SkipReason> skipped = new ConcurrentHashMap<>();
        Thread worker = new Thread(() -> {
            try {
                for (SplitLayoutRestorePlan.SplitStep step : plan.steps()) {
                    if (cleanedUp) {
                        return;
                    }
                    SithTermFxWidget source = opened.get(step.sourceLeafId());
                    if (source == null) {
                        // The pane it splits did not open: the step's reason is already recorded there.
                        continue;
                    }
                    PreparedSplitPane prepared;
                    // Where the pane's local shell was, from the session snapshot; a project has none.
                    String directory = plan.directoryOf(step.newLeafId());
                    try {
                        prepared = prepareRestoredSplitPane(step, directory, tab, tabConnectionId);
                    } catch (RuntimeException e) {
                        // One pane that fails unexpectedly (the saved connections changing under the
                        // sign-in lookup, for instance) costs that pane, not the panes after it.
                        logger.warn("A restored split pane could not be prepared: {}", e.toString());
                        prepared = PreparedSplitPane.skipped(SplitLayoutRestorePlan.SkipReason.FAILED);
                    }
                    if (prepared.connector() == null) {
                        skipped.put(step.newLeafId(), prepared.skipReason());
                        continue;
                    }
                    // The pane's saved output from the session snapshot, decrypted here off the FX
                    // thread; the primary pane's own file is never shown a second time.
                    String scrollbackRef = plan.scrollbackRefOf(step.newLeafId());
                    PendingRestoredHistory restoredOutput = scrollbackRef != null
                        && !scrollbackRef.equals(restoredPrimaryScrollbackRef)
                        ? loadRestoredScrollback(scrollbackRef) : null;
                    SithTermFxWidget pane = attachRestoredSplitPane(source, step.orientation(), prepared,
                        restoredOutput);
                    if (pane == null) {
                        skipped.put(step.newLeafId(), SplitLayoutRestorePlan.SkipReason.FAILED);
                        continue;
                    }
                    opened.put(step.newLeafId(), pane);
                }
            } finally {
                // Always: the tab stops waiting for its layout (a later save keeps what it has) and the
                // status bar hears about the panes that stayed out. Nothing happens for a closed tab.
                runOnFxThread(() -> finishSplitLayoutRestore(plan, opened, skipped, onDone));
            }
        }, "Split-Layout-Restore");
        worker.setDaemon(true);
        worker.start();
    }

    /** Opens the other members of a newly opened group tab independently, then lays out the successful panes. */
    void openGroupSplitPanes(List<ConnectionAuthResolver.Resolution> members, MapGroupOpenRequest.Layout layout,
                             Consumer<List<ServerConnection>> onOpened, Consumer<List<String>> onFailed) {
        if (members.isEmpty() || splitPane == null || terminalWidget == null) return;
        SithTermFxWidget first = terminalWidget;
        List<ConnectionAuthResolver.Resolution> targets = List.copyOf(members);
        Thread.startVirtualThread(() -> {
            Map<Integer, PreparedSplitPane> prepared = new java.util.LinkedHashMap<>();
            List<String> failed = new ArrayList<>();
            List<ServerConnection> successful = new ArrayList<>();
            try (var executor = java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor()) {
                List<CompletableFuture<PreparedSplitPane>> futures = new ArrayList<>();
                for (var auth : targets) {
                    futures.add(CompletableFuture.supplyAsync(() -> {
                        if (cleanedUp) return PreparedSplitPane.skipped(SplitLayoutRestorePlan.SkipReason.FAILED);
                        PaneOrigin origin = new PaneOrigin(auth.connection(), auth.password(), auth.temporaryKey());
                        return prepareSplitPane(origin, origin, null);
                    }, executor));
                }
                List<String> ids = new ArrayList<>();
                ids.add(connection.getId());
                for (int i = 0; i < targets.size(); i++) {
                    var auth = targets.get(i);
                    PreparedSplitPane pane;
                    try { pane = futures.get(i).join(); }
                    catch (java.util.concurrent.CompletionException failure) {
                        logger.warn("Group split connection could not be prepared", failure);
                        pane = PreparedSplitPane.skipped(SplitLayoutRestorePlan.SkipReason.FAILED);
                    }
                    if (pane.connector() == null) {
                        failed.add(auth.connection().getDisplayName());
                    } else {
                        prepared.put(ids.size(), pane);
                        ids.add(auth.connection().getId());
                    }
                }
                var plan = SplitLayoutRestorePlan.plan(MapGroupOpenRequest.splitState(ids, layout));
                Map<Integer, SithTermFxWidget> opened = new java.util.HashMap<>();
                opened.put(0, first);
                for (var step : plan.steps()) {
                    if (cleanedUp) break;
                    SithTermFxWidget source = opened.get(step.sourceLeafId());
                    if (source == null) continue;
                    PreparedSplitPane candidate = prepared.remove(step.newLeafId());
                    SithTermFxWidget pane = attachRestoredSplitPane(source, step.orientation(), candidate, null);
                    if (pane != null) {
                        opened.put(step.newLeafId(), pane);
                        successful.add(candidate.ownOrigin().connection());
                    } else failed.add(candidate.ownOrigin().connection().getDisplayName());
                }
                runOnFxThread(() -> finishSplitLayoutRestore(plan, opened, Map.of(), null));
            } finally {
                for (PreparedSplitPane remainder : prepared.values()) {
                    failed.add(remainder.ownOrigin().connection().getDisplayName());
                    discardRestoredSplitConnector(remainder.connector());
                }
                runOnFxThread(() -> {
                    if (!cleanedUp) {
                        onOpened.accept(List.copyOf(successful));
                        onFailed.accept(List.copyOf(failed));
                    }
                });
            }
        });
    }

    /**
     * A connected connector for one restored pane, or why there is none.
     *
     * @param connector  the connected connector, or null
     * @param ownOrigin  the pane's origin when it is not the tab's, recorded once it is attached
     * @param skipReason why there is no connector, or null
     */
    private record PreparedSplitPane(@Nullable TtyConnector connector, @Nullable PaneOrigin ownOrigin,
                                     SplitLayoutRestorePlan.SkipReason skipReason) {

        static PreparedSplitPane skipped(SplitLayoutRestorePlan.SkipReason reason) {
            return new PreparedSplitPane(null, null, reason);
        }
    }

    /**
     * Builds and connects the connector of one restored pane, off the JavaFX thread and without
     * asking anything: no password prompt, no vault unlock and no new temporary key.
     */
    private PreparedSplitPane prepareRestoredSplitPane(SplitLayoutRestorePlan.SplitStep step,
                                                       @Nullable String directory, PaneOrigin tab,
                                                       @Nullable String tabConnectionId) {
        PaneOrigin origin = tab;
        PaneOrigin ownOrigin = null;
        String connectionId = step.connectionId();
        if (connectionId != null && !connectionId.equals(tabConnectionId)) {
            KorTTYApplication app = KorTTYApplication.getInstance();
            if (app == null) {
                return PreparedSplitPane.skipped(SplitLayoutRestorePlan.SkipReason.MISSING);
            }
            ConnectionAuthResolver.Resolution auth = new ConnectionAuthResolver(
                ConnectionAuthResolver.forApplication(app), ConnectionAuthResolver.NO_PROMPTS)
                .resolveById(connectionId, false);
            if (!auth.isReady()) {
                logger.info("A restored split pane stays closed: {}", auth.status());
                return PreparedSplitPane.skipped(SplitLayoutRestorePlan.reasonFor(auth.status()));
            }
            ownOrigin = new PaneOrigin(auth.connection(), auth.password(), auth.temporaryKey());
            origin = ownOrigin;
        }
        return prepareSplitPane(origin, ownOrigin, directory);
    }

    /** Prepares one independent pane using the same policy, isolation and connector path as a restore. */
    private PreparedSplitPane prepareSplitPane(PaneOrigin origin, @Nullable PaneOrigin ownOrigin, @Nullable String directory) {
        if (SplitConnectionPolicy.blockedTarget(origin.connection()).isPresent()) {
            return PreparedSplitPane.skipped(SplitLayoutRestorePlan.SkipReason.BLOCKED);
        }
        // A temporary SSH key that expired is never renewed here; that needs the user.
        if (origin.temporaryKey() != null && !origin.temporaryKey().isValid()) {
            return PreparedSplitPane.skipped(SplitLayoutRestorePlan.SkipReason.SIGN_IN);
        }
        TtyConnector connector;
        try {
            connector = createConnectorForConnection(origin.connection(), origin.password());
        } catch (RuntimeException e) {
            logger.warn("A restored split pane could not be prepared: {}", e.getMessage());
            return PreparedSplitPane.skipped(SplitLayoutRestorePlan.SkipReason.FAILED);
        }
        if (connector instanceof LocalShellTtyConnector localShell) {
            // The pane's local shell starts in the directory the session snapshot saved for it, if
            // it still exists; a project file has none. A remote pane never gets a cd.
            localShell.setRestoredStartDirectory(directory);
        }
        try {
            if (connectConnector(connector)) {
                return new PreparedSplitPane(connector, ownOrigin, null);
            }
            logger.warn("A restored split pane did not connect");
        } catch (Exception e) {
            logger.warn("A restored split pane did not connect: {}", e.getMessage());
        }
        discardRestoredSplitConnector(connector);
        return PreparedSplitPane.skipped(SplitLayoutRestorePlan.SkipReason.FAILED);
    }

    /**
     * Attaches a prepared connector as a new pane beside {@code source} in one hop to the JavaFX
     * thread and waits for it there; the worker thread only. A tab that closed, or a source pane the
     * user closed meanwhile, attaches nothing, and the connector is closed.
     *
     * @return the new pane, or null
     */
    private @Nullable SithTermFxWidget attachRestoredSplitPane(SithTermFxWidget source, Orientation orientation,
                                                               PreparedSplitPane prepared,
                                                               @Nullable PendingRestoredHistory restoredOutput) {
        TtyConnector connector = prepared.connector();
        CompletableFuture<SithTermFxWidget> attached = new CompletableFuture<>();
        boolean posted = runOnFxThread(() -> {
            try {
                SithTermFxWidget pane = null;
                if (!cleanedUp && splitPane != null && splitPane.getAllWidgets().contains(source)) {
                    // Recorded against the base connector first, so the decorator binds it to the new pane.
                    paneOrigins.expect(connector, prepared.ownOrigin());
                    // The saved output goes in right before the pane starts reading its session.
                    pane = splitPane.splitWidget(source, SplitRequest.SplitMode.SAME_SERVER_NEW_SHELL, orientation,
                        connector, restoredOutput == null ? null : widget -> {
                            if (widget.getTerminal() != null) {
                                replayRestoredOutput(widget, restoredOutput);
                            }
                        });
                }
                attached.complete(pane);
            } catch (RuntimeException e) {
                attached.completeExceptionally(e);
            }
        });
        SithTermFxWidget pane = null;
        if (posted) {
            try {
                pane = attached.get();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (ExecutionException e) {
                logger.warn("A restored split pane could not be attached: {}", e.getCause() != null
                    ? e.getCause().toString() : e.toString());
            }
        }
        if (pane == null) {
            paneOrigins.expect(connector, null);
            discardRestoredSplitConnector(connector);
        }
        return pane;
    }

    /** Applies the saved dividers to the panes that opened and reports the outcome; JavaFX thread. */
    private void finishSplitLayoutRestore(SplitLayoutRestorePlan plan, Map<Integer, SithTermFxWidget> opened,
                                          Map<Integer, SplitLayoutRestorePlan.SkipReason> skipped,
                                          @Nullable Consumer<SplitLayoutRestorePlan.Summary> onDone) {
        TerminalSplitPane tree = splitPane;
        if (cleanedUp || tree == null) {
            return;
        }
        PaneLayout<SithTermFxWidget> target = plan.realized(opened::containsKey).map(opened::get);
        // Every split rebuilt the split controls above its new pane, and each new control resets its
        // divider to the middle in a runLater of its own: set the saved positions after those.
        Platform.runLater(() -> Platform.runLater(() -> {
            if (!cleanedUp && splitPane == tree) {
                int applied = tree.applyDividerPositions(target);
                logger.debug("Applied {} saved divider positions", applied);
            }
        }));
        keepFocusedPaneAfterRestore(tree);
        SplitLayoutRestorePlan.Summary summary = plan.summarize(opened::containsKey, skipped);
        logger.info("Split layout restored: {} of {} panes{}", summary.restoredPanes(), summary.plannedPanes(),
            summary.reasons().isEmpty() ? "" : ", left out: " + summary.reasons());
        if (onDone != null) {
            onDone.accept(summary);
        }
    }

    /**
     * Every restored pane became the split pane's focused pane as it joined, without the keyboard,
     * so the focus ring and the menu commands would follow the last one. When the keyboard is in a
     * pane of this tab, that pane is the focused one again; the keyboard itself does not move.
     */
    private void keepFocusedPaneAfterRestore(TerminalSplitPane tree) {
        Node owner = tree.getScene() != null ? tree.getScene().getFocusOwner() : null;
        if (owner == null) {
            return;
        }
        for (SithTermFxWidget pane : tree.getAllWidgets()) {
            com.sithtermfx.ui.TerminalPanel panel = pane.getTerminalPanel();
            if (panel != null && panel.getCanvas() == owner) {
                tree.focusWidget(pane);
                return;
            }
        }
    }

    /** Closes a connector that never became a pane and takes it off the connected count. */
    private void discardRestoredSplitConnector(@Nullable TtyConnector connector) {
        if (connector == null) {
            return;
        }
        try {
            connector.close();
        } catch (RuntimeException e) {
            logger.debug("A restored split connector could not be closed: {}", e.toString());
        }
        reportTerminalDisconnected(connector);
    }

    /** Posts {@code action} to the JavaFX thread; false once the toolkit has exited. */
    private static boolean runOnFxThread(Runnable action) {
        try {
            Platform.runLater(action);
            return true;
        } catch (IllegalStateException e) {
            return false;
        }
    }
    
    /**
     * Custom settings provider for KorTTY with dynamic font size support.
     * Extends DynamicFontSizeSettingsProvider to enable:
     * - Font zoom via Cmd+Plus/Minus (or Ctrl+Plus/Minus)
     * - Font zoom via right-click context menu
     */
    static final class TerminalColorFilteringTtyConnector implements TtyConnector {

        private final TtyConnector delegate;
        private final BooleanSupplier terminalColorsEnabled;
        private final Runnable activityCallback;
        private final Runnable outputCallback;
        private final TerminalColorControlSequenceFilter filter = new TerminalColorControlSequenceFilter();
        private final StringBuilder pendingOutput = new StringBuilder();

        /**
         * @param activityCallback runs for every read that returned output and every write, on the
         *                         thread doing it (power management's activity)
         * @param outputCallback   runs for every read that returned output only, on the emulator
         *                         thread; never for a write (the tab's activity and silence monitoring)
         */
        TerminalColorFilteringTtyConnector(
                TtyConnector delegate,
                BooleanSupplier terminalColorsEnabled,
                Runnable activityCallback,
                Runnable outputCallback) {
            this.delegate = Objects.requireNonNull(delegate, "delegate");
            this.terminalColorsEnabled = Objects.requireNonNull(terminalColorsEnabled, "terminalColorsEnabled");
            this.activityCallback = Objects.requireNonNull(activityCallback, "activityCallback");
            this.outputCallback = Objects.requireNonNull(outputCallback, "outputCallback");
        }

        /** Output arrived from the session. */
        private void outputArrived() {
            activityCallback.run();
            outputCallback.run();
        }

        TtyConnector delegate() {
            return delegate;
        }

        @Override
        public int read(char[] buf, int offset, int length) throws IOException {
            if (length <= 0) {
                return 0;
            }
            if (terminalColorsEnabled.getAsBoolean()) {
                filter.reset();
                pendingOutput.setLength(0);
                int count = delegate.read(buf, offset, length);
                if (count > 0) {
                    outputArrived();
                }
                return count;
            }
            while (pendingOutput.length() == 0) {
                char[] source = new char[Math.max(length, 256)];
                int count = delegate.read(source, 0, source.length);
                if (count <= 0) {
                    return count;
                }
                outputArrived();
                pendingOutput.append(filter.filter(source, 0, count));
            }

            int count = Math.min(length, pendingOutput.length());
            pendingOutput.getChars(0, count, buf, offset);
            pendingOutput.delete(0, count);
            return count;
        }

        @Override
        public void write(byte[] bytes) throws IOException {
            delegate.write(bytes);
            if (bytes != null && bytes.length > 0) {
                activityCallback.run();
            }
        }

        @Override
        public void write(String string) throws IOException {
            delegate.write(string);
            if (string != null && !string.isEmpty()) {
                activityCallback.run();
            }
        }

        @Override
        public boolean isConnected() {
            return delegate.isConnected();
        }

        @Override
        public void resize(@NotNull com.sithtermfx.core.util.TermSize termSize) {
            delegate.resize(termSize);
        }

        @Override
        public void resize(@NotNull com.sithtermfx.core.util.TermSize termSize, @NotNull com.sithtermfx.core.util.PixelSize pixelSize) {
            delegate.resize(termSize, pixelSize);
        }

        @Override
        public int waitFor() throws InterruptedException {
            return delegate.waitFor();
        }

        @Override
        public boolean ready() throws IOException {
            return delegate.ready();
        }

        @Override
        public String getName() {
            return delegate.getName();
        }

        @Override
        public void close() {
            delegate.close();
        }

        @SuppressWarnings({"removal", "DeprecatedIsStillUsed"})
        @Override
        public boolean init(com.sithtermfx.core.Questioner questioner) {
            return delegate.init(questioner);
        }

        @SuppressWarnings("deprecation")
        @Override
        public void resize(@NotNull java.awt.Dimension termWinSize) {
            delegate.resize(termWinSize);
        }

        @SuppressWarnings({"deprecation", "removal"})
        @Override
        public void resize(java.awt.Dimension termWinSize, java.awt.Dimension pixelSize) {
            delegate.resize(termWinSize, pixelSize);
        }
    }

    /**
     * Key binding of the terminal's own "Clear Buffer" action. On macOS it stays the vendor's
     * Cmd+K. On Windows/Linux the vendor binds it to Ctrl+L and consumes the key before the shell
     * sees it, so bash/psql/REPLs never get their ^L (redraw/clear screen) and the local scrollback
     * is wiped instead. There it has no key binding at all, so Ctrl+L reaches the shell; the action
     * stays reachable via the terminal's context menu. No Ctrl+Shift+K fallback: MainWindow already
     * owns SHORTCUT+SHIFT+K (file browser left dock), and a canvas action would shadow it.
     */
    static com.sithtermfx.ui.TerminalActionPresentation clearBufferActionPresentation(boolean macOs) {
        String name = I18n.get("terminal.contextMenu.clearBuffer");
        if (macOs) {
            return new com.sithtermfx.ui.TerminalActionPresentation(name,
                    new javafx.scene.input.KeyCodeCombination(KeyCode.K, javafx.scene.input.KeyCombination.META_DOWN));
        }
        return new com.sithtermfx.ui.TerminalActionPresentation(name, Collections.emptyList());
    }

    /**
     * Key binding of the terminal's own "Find" action. On macOS it stays the vendor's Cmd+F. On
     * Windows/Linux the vendor binds Ctrl+F, which steals readline's forward-char and less/vim's
     * page-forward from the shell, so there it has no key binding and ^F goes to the shell; Find
     * stays reachable via the terminal's context menu and Edit &gt; Find. No Ctrl+Shift+F fallback:
     * that is MainWindow's terminal-only fullscreen accelerator.
     */
    static com.sithtermfx.ui.TerminalActionPresentation findActionPresentation(boolean macOs) {
        String name = I18n.get("terminal.contextMenu.find");
        if (macOs) {
            return new com.sithtermfx.ui.TerminalActionPresentation(name,
                    new javafx.scene.input.KeyCodeCombination(KeyCode.F, javafx.scene.input.KeyCombination.META_DOWN));
        }
        return new com.sithtermfx.ui.TerminalActionPresentation(name, Collections.emptyList());
    }

    /**
     * Whether copy-on-select also writes the X11 PRIMARY selection, so that a middle-click pastes
     * the terminal selection in other applications (the X11 convention). Only Linux has one; on
     * other platforms the vendor copy handler would fall back to the regular clipboard.
     */
    static boolean shouldMirrorToPrimarySelection(com.sithtermfx.core.util.Platform platform) {
        return platform == com.sithtermfx.core.util.Platform.Linux;
    }

    static class KorTTYSettingsProvider extends DynamicFontSizeSettingsProvider {

        private final ConnectionSettings settings;
        // Single tab-wide font size. May be null during super() construction (guarded below).
        private final DynamicFontSizeSettingsProvider sharedFontSource;
        // Live source (0..100) for the terminal background transparency; see TerminalView.backgroundTransparencyPercent.
        private final java.util.function.IntSupplier backgroundTransparencySupplier;
        // Per-pane appearance override contributed by an active effect; null = inherit the baseline settings.
        private volatile PaneAppearanceOverride override;
        // ANSI palette + selection resolved from the settings. Cached because the vendor asks for the
        // palette once per drawn cell (TerminalPanel.getPalette); null until the constructor body ran.
        private volatile PaletteColors paletteColors;

        /**
         * What {@link #refreshPalette()} resolved: {@code customized == false} keeps the built-in palette
         * and inverse-video selection; a null {@code selection} falls back to the vendor default colour.
         */
        private record PaletteColors(boolean customized, com.sithtermfx.core.emulator.ColorPalette palette,
                                     TextStyle selection) {
        }

        public KorTTYSettingsProvider(ConnectionSettings settings, DynamicFontSizeSettingsProvider sharedFontSource,
                                      java.util.function.IntSupplier backgroundTransparencySupplier) {
            super(sharedFontSource.getFontSize());
            this.settings = settings;
            this.sharedFontSource = sharedFontSource;
            this.backgroundTransparencySupplier = backgroundTransparencySupplier;
            refreshPalette();
        }

        /** Re-reads the ANSI palette and the selection colour; call after they changed in the settings. */
        void refreshPalette() {
            ConnectionSettings s = settings;
            if (s == null || !s.isAnsiPaletteCustomized()) {
                paletteColors = new PaletteColors(false, null, null);
                return;
            }
            paletteColors = new PaletteColors(true,
                    TerminalPaletteSupport.toColorPalette(s),
                    TerminalPaletteSupport.selectionStyle(s.getSelectionColor()));
        }

        void setOverride(PaneAppearanceOverride override) {
            this.override = override;
        }

        PaneAppearanceOverride getOverride() {
            return override;
        }

        // ---- Font size delegates to the single shared source so zoom/reset stay tab-wide. A pane may
        // pin its own size via the override (mother leaves it null, so it keeps tracking the shared size). ----
        @Override
        public float getFontSize() {
            if (sharedFontSource == null) {
                return super.getFontSize();
            }
            PaneAppearanceOverride o = override;
            if (o != null && o.fontSize() != null) {
                return o.fontSize();
            }
            return sharedFontSource.getFontSize();
        }

        @Override
        public float getTerminalFontSize() {
            return getFontSize();
        }

        @Override
        public void setFontSize(float size) {
            if (sharedFontSource == null) {
                super.setFontSize(size);
                return;
            }
            sharedFontSource.setFontSize(size);
        }

        // The context menu's Increase/Decrease and SithTermFX's own zoom keys step through the pane's
        // provider. Step the shared size itself, so a pane whose effect pins its own size does not
        // move every other pane of the tab to that pinned size plus one step.
        @Override
        public void increaseFontSize(float delta) {
            if (sharedFontSource == null) {
                super.increaseFontSize(delta);
                return;
            }
            sharedFontSource.increaseFontSize(delta);
        }

        @Override
        public void decreaseFontSize(float delta) {
            if (sharedFontSource == null) {
                super.decreaseFontSize(delta);
                return;
            }
            sharedFontSource.decreaseFontSize(delta);
        }

        @Override
        public void addFontSizeListener(Runnable listener) {
            if (sharedFontSource == null) {
                super.addFontSizeListener(listener);
                return;
            }
            sharedFontSource.addFontSizeListener(listener);
        }

        @Override
        public void removeFontSizeListener(Runnable listener) {
            if (sharedFontSource == null) {
                super.removeFontSizeListener(listener);
                return;
            }
            sharedFontSource.removeFontSizeListener(listener);
        }

        @Override
        public @NotNull Font getTerminalFont() {
            PaneAppearanceOverride o = override;
            String family = (o != null && o.fontFamily() != null) ? o.fontFamily() : settings.getFontFamily();
            if (family == null || family.isEmpty()) family = "Monospaced";
            if ("Monaco".equals(family) && !Font.getFamilies().contains("Monaco")) {
                family = "Monospaced";
            }
            return Font.font(family, getFontSize());
        }

        @Override
        public @NotNull TerminalColor getDefaultForeground() {
            PaneAppearanceOverride o = override;
            String color = (o != null && o.foregroundColor() != null) ? o.foregroundColor() : settings.getForegroundColor();
            return webToTerminalColor(color, Color.WHITE);
        }

        @Override
        public @NotNull TerminalColor getDefaultBackground() {
            PaneAppearanceOverride o = override;
            String color = (o != null && o.backgroundColor() != null) ? o.backgroundColor() : settings.getBackgroundColor();
            int alpha = backgroundTransparencySupplier != null
                    ? alphaForTransparencyPercent(backgroundTransparencySupplier.getAsInt())
                    : 255;
            return webToTerminalColor(color, Color.BLACK, alpha);
        }

        private static TerminalColor webToTerminalColor(String web, Color fallback) {
            return webToTerminalColor(web, fallback, 255);
        }

        private static TerminalColor webToTerminalColor(String web, Color fallback, int alpha) {
            Color c;
            try {
                c = Color.web(web);
            } catch (RuntimeException e) {
                c = fallback;
            }
            int r = (int) (c.getRed() * 255);
            int g = (int) (c.getGreen() * 255);
            int b = (int) (c.getBlue() * 255);
            if (alpha >= 255) {
                return TerminalColor.rgb(r, g, b);
            }
            return TerminalColor.rgba(r, g, b, Math.max(0, alpha));
        }
        
        @Override
        public boolean altSendsEscape() {
            // On macOS, Option+key produces special characters (e.g. Option+7 = |, Option+5 = [,
            // Option+8 = {, Option+L = @, Option+N = ~). Returning false lets the OS handle these
            // combinations natively instead of sending ESC+key sequences.
            String os = System.getProperty("os.name", "").toLowerCase();
            return !os.contains("mac");
        }
        
        @Override
        public boolean audibleBell() {
            return false; // Disable bell sound!
        }

        /**
         * Links follow only on Cmd+click (macOS) or Ctrl+click (Windows, Linux), never with Alt,
         * which Windows also reports for AltGr (user decision D2). SithTermFX asks this for every
         * click on and hover over an OSC 8 link: a plain click, double click or drag acts as on other
         * text, and the hover underline shows while the modifier is held. The vendor's default
         * highlight mode keeps OSC 8 link text in the colours the program gave it (since SithTermFX
         * 1.2.3), so korTTY no longer overrides it. Links in plain text are found on demand with
         * {@code TerminalLinkDetector}, never through a vendor filter (NoHyperlinkFilterGuardTest).
         */
        @Override
        public boolean isFollowLinkGesture(@NotNull com.sithtermfx.ui.settings.ModifierKeys modifiers) {
            return TerminalLinkClickPolicy.isFollowLinkGesture(modifiers);
        }

        // On Windows/Linux Ctrl+L and Ctrl+F belong to the shell; see clearBufferActionPresentation.
        @Override
        public @NotNull com.sithtermfx.ui.TerminalActionPresentation getClearBufferActionPresentation() {
            return clearBufferActionPresentation(com.sithtermfx.core.util.Platform.isMacOS());
        }

        @Override
        public @NotNull com.sithtermfx.ui.TerminalActionPresentation getFindActionPresentation() {
            return findActionPresentation(com.sithtermfx.core.util.Platform.isMacOS());
        }

        @Override
        public int caretBlinkingMs() {
            PaneAppearanceOverride o = override;
            String cursorStyle = (o != null && o.cursorStyle() != null) ? o.cursorStyle() : settings.getCursorStyle();
            return TerminalCursorStyleSupport.caretBlinkingPeriodMs(
                    cursorStyle,
                    super.caretBlinkingMs());
        }
        
        @Override
        public boolean enableMouseReporting() {
            return true;
        }
        
        @Override
        public boolean copyOnSelect() {
            return false;
        }
        
        @Override
        public boolean pasteOnMiddleMouseClick() {
            return true;
        }
        
        @Override
        public boolean emulateX11CopyPaste() {
            return false;
        }
        
        // ---- Colors tab: untouched settings keep the built-in palette and inverse-video selection, so
        // nothing changes for anyone who never customised them (ConnectionSettings.ansiPaletteCustomized). ----
        @Override
        public com.sithtermfx.core.emulator.ColorPalette getTerminalColorPalette() {
            PaletteColors colors = paletteColors;
            return colors != null && colors.palette() != null ? colors.palette() : super.getTerminalColorPalette();
        }

        /**
         * Settings → Terminal → Bold text. SithTermFX asks on every repaint, so a saved change shows
         * at once; the bright colour is entry 8–15 of {@link #getTerminalColorPalette()}, so a
         * customised palette applies. Effects do not override it.
         */
        @Override
        public @NotNull com.sithtermfx.ui.settings.BoldTextMode getBoldTextMode() {
            return TerminalPaletteSupport.boldTextMode(settings);
        }

        /** The find bar in the UI language; SithTermFX reads the texts each time the bar opens. */
        @Override
        public @NotNull com.sithtermfx.ui.settings.SearchBarText getSearchBarText() {
            return TerminalFindBarText.INSTANCE;
        }

        @Override
        public @NotNull TextStyle getSelectionColor() {
            PaletteColors colors = paletteColors;
            return colors != null && colors.selection() != null ? colors.selection() : super.getSelectionColor();
        }

        @Override
        public boolean useInverseSelectionColor() {
            PaletteColors colors = paletteColors;
            return colors == null || !colors.customized();
        }

        @Override
        public int getBufferMaxLinesCount() {
            // Honors the connection's scrollback setting (Settings > Terminal); the widget reads
            // this once in its constructor, so it applies to newly opened tabs/split panes.
            int lines = settings != null ? settings.getScrollbackLines() : 10000;
            if (lines <= 0) {
                // Legacy/corrupt persisted XML: fall back to the model default.
                lines = 10000;
            }
            // Mirror the settings spinner's range so the buffer stays within sane bounds.
            return Math.max(100, Math.min(100_000, lines));
        }

        /**
         * Settings → Terminal → Scrollback memory. Read when the pane is created;
         * {@link TerminalView#applyScrollbackMemory} changes it for open panes.
         */
        @Override
        public long getBufferMaxMemoryBytes() {
            return settings != null ? settings.getScrollbackMemoryBytes()
                : ConnectionSettings.DEFAULT_SCROLLBACK_MEMORY_MB * 1024L * 1024L;
        }

        /** Settings → Terminal → Compress scrollback while idle; as {@link #getBufferMaxMemoryBytes()}. */
        @Override
        public boolean isScrollbackCompressionEnabled() {
            return settings == null || settings.isScrollbackCompression();
        }
    }
}
