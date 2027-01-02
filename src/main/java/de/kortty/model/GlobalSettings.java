package de.kortty.model;

import de.kortty.ai.llama.LlamaBackend;
import de.kortty.paste.PastePacer;
import de.kortty.paste.PasteProtectionSettings;
import de.kortty.paste.PasteWarningMode;
import de.kortty.shellintegration.PaneActivityMonitor;
import de.kortty.shellintegration.TerminalNotificationPolicy;
import jakarta.xml.bind.annotation.*;

/**
 * Global application settings.
 */
@XmlRootElement(name = "globalSettings")
@XmlAccessorType(XmlAccessType.FIELD)
public class GlobalSettings {

    @XmlElement
    private AntivirusSettings antivirus = new AntivirusSettings();

    public AntivirusSettings getAntivirus() {
        if (antivirus == null) {
            antivirus = new AntivirusSettings();
        }
        return antivirus;
    }

    public void setAntivirus(AntivirusSettings value) {
        antivirus = value == null ? new AntivirusSettings() : new AntivirusSettings(value);
    }

    @XmlElement
    private IconToolbarSettings iconToolbar;

    public IconToolbarSettings getIconToolbar() {
        return iconToolbar == null ? IconToolbarSettings.defaults() : new IconToolbarSettings(iconToolbar);
    }

    public void setIconToolbar(IconToolbarSettings value) {
        iconToolbar = value == null ? null : new IconToolbarSettings(value);
    }

    private static final String DEFAULT_AI_API_URL = "https://api.openai.com/v1/chat/completions";
    public static final int DEFAULT_JOB_SCHEDULER_JOURNAL_RETENTION_DAYS = 14;
    public static final int MAX_JOB_SCHEDULER_JOURNAL_RETENTION_DAYS = 3650;
    public static final int DEFAULT_LOG_RETENTION_DAYS = 7;
    public static final int MAX_LOG_RETENTION_DAYS = 3650;
    public static final int DEFAULT_UPDATE_CHECK_INTERVAL_DAYS = 1;
    public static final int MIN_UPDATE_CHECK_INTERVAL_DAYS = 1;
    public static final int MAX_UPDATE_CHECK_INTERVAL_DAYS = 30;
    /**
     * UI font scale bounds. The upper bound is deliberately conservative: several dialogs size
     * themselves from hard-coded pixel widths, so text starts to crowd well before 200%.
     */
    public static final int UI_FONT_SCALE_DEFAULT_PERCENT = 100;
    public static final int MIN_UI_FONT_SCALE_PERCENT = 80;
    public static final int MAX_UI_FONT_SCALE_PERCENT = 160;
    /**
     * Guide (manual) text size bounds. Wider than the UI scale because the guide is a reflowing
     * document in a WebView, not a layout built from fixed pixel widths.
     */
    public static final int GUIDE_FONT_SCALE_DEFAULT_PERCENT = 100;
    public static final int MIN_GUIDE_FONT_SCALE_PERCENT = 70;
    public static final int MAX_GUIDE_FONT_SCALE_PERCENT = 250;

    @XmlElement
    private String logDirectoryPath; // Blank/null = ~/.kortty/logs

    @XmlElement
    private Integer logRetentionDays = DEFAULT_LOG_RETENTION_DAYS; // 0 = unlimited

    @XmlElement
    private boolean updateChecksEnabled = true;

    @XmlElement
    private Integer updateCheckIntervalDays = DEFAULT_UPDATE_CHECK_INTERVAL_DAYS;

    @XmlElement
    private Long lastSuccessfulUpdateCheckMillis;

    @XmlElement
    private String ignoredUpdateVersion;

    @XmlElement
    private String snoozedUpdateVersion;

    @XmlElement
    private String updateSnoozedUntilLocalDate;

    @XmlElement
    private String lastAutomaticUpdatePromptVersion;

    @XmlElement
    private String lastAutomaticUpdatePromptLocalDate;

    @XmlElement
    private boolean telemetryEnabled = false; // Anonymous usage statistics: opt-in, default OFF

    @XmlElement
    private Integer telemetryConsentVersion = 0; // 0 = never asked; >=1 = decided for that consent text version

    @XmlElement
    private String telemetryConsentDate; // ISO-8601 instant of the last consent decision (GDPR Art. 7 record)

    @XmlElement
    private int maxBackupCount = 10; // Default: 10 backups, 0 = unlimited
    
    @XmlElement
    private String lastBackupPath; // Remember last backup location
    
    @XmlElement
    private long lastBackupTime; // Timestamp of last backup
    
    @XmlElement
    private BackupEncryptionType backupEncryptionType = BackupEncryptionType.PASSWORD;

    /**
     * How often korTTY writes a backup on its own. WEEKLY by default, but nothing runs until
     * {@link #autoBackupDirectory} names an existing folder, so an update never starts writing
     * files to a place the user did not choose.
     */
    @XmlElement
    private AutoBackupInterval autoBackupInterval = AutoBackupInterval.WEEKLY;

    /** Folder the automatic backup is written to; null until the user (or a policy) picks one. */
    @XmlElement
    private String autoBackupDirectory;

    /** When the last automatic backup finished (epoch millis); 0 = never. */
    @XmlElement
    private long lastAutoBackupAt;
    
    @XmlElement
    private String backupCredentialId; // Selected credential for password encryption
    
    @XmlElement
    private String backupGpgKeyId; // Selected GPG key for GPG encryption
    
    @XmlElement
    private boolean rememberWindowGeometry = true; // Remember last window geometry

    public static final int MIN_TOOLBAR_ICON_SIZE = 16;
    public static final int MAX_TOOLBAR_ICON_SIZE = 64;
    public static final int DEFAULT_TOOLBAR_ICON_SIZE = 24;
    @XmlElement
    private int toolbarIconSize = DEFAULT_TOOLBAR_ICON_SIZE;

    // Terminal window background transparency in percent: 0 = fully opaque (default), 100 = fully
    // transparent (desktop shows through). > 0 makes the window borderless (StageStyle.TRANSPARENT)
    // with custom chrome; toggling between 0 and > 0 requires an app restart.
    @XmlElement
    private int terminalBackgroundTransparency = 0;

    @XmlElement
    private boolean useFixedWindowGeometry = false; // Use fixed geometry instead of last used
    
    @XmlElement
    private WindowGeometry fixedWindowGeometry; // Fixed window geometry (when useFixedWindowGeometry is true)
    
    @XmlElement
    private WindowGeometry lastWindowGeometry; // Last saved window geometry

    /** Geometry of application dialogs that do not need a dedicated settings field. */
    @XmlElementWrapper(name = "windowGeometries")
    @XmlElement(name = "window")
    private java.util.List<NamedWindowGeometry> windowGeometries = new java.util.ArrayList<>();
    
    @XmlElement
    private boolean rememberDashboardState = true; // Remember dashboard visibility
    
    @XmlElement
    private boolean dashboardVisible = false; // Last dashboard visibility state

    @XmlElement
    private boolean showMenuBar = true; // Show the main menu bar inside the window

    @XmlElement
    private boolean openToolWindowsAsTabs = false; // Open management tool windows as tabs in the main window

    @XmlElement
    private boolean tabGroupingEnabled = true;

    // A 3 px frame in the connection's tab color around its terminal. Only connections with a tab
    // color get one; the dot on the tab shows either way. A settings file without it keeps it on.
    @XmlElement
    private boolean connectionColorBorderEnabled = true;

    // A ring around the split pane the keyboard is in, while a tab has two or more panes. Off, the
    // active pane shows only by its cursor. A settings file without it keeps it on.
    @XmlElement
    private boolean splitPaneFocusRingEnabled = true;

    // Tab colors of connection groups, set from a group's context menu in the Connection Manager: a
    // connection without a tab color of its own takes its group's, or that of the nearest group above
    // it with one (see ConnectionGroupColors). No group has a color until the user picks one; null
    // while none has, so a settings file without colors keeps its old form.
    @XmlElementWrapper(name = "connectionGroupColors")
    @XmlElement(name = "group")
    private java.util.List<ConnectionGroupColor> connectionGroupColors;

    // Settings → Security → Session isolation: the isolation level of every connection that sets none of
    // its own and whose folders set none, as an IsolationLevel id. None by default, so nothing changes
    // until someone opts in; the organization's minimum is applied on top by PolicyClamp.
    @XmlElement
    private String connectionIsolationDefault = de.kortty.isolation.IsolationLevel.DEFAULT.id();

    // Isolation levels of connection groups, set from a folder's context menu in the Connection Manager:
    // a connection without a level of its own takes its folder's, or that of the nearest folder above
    // (see ConnectionGroupIsolation). Null while no folder has one, so the file keeps its old form.
    @XmlElementWrapper(name = "connectionGroupIsolation")
    @XmlElement(name = "group")
    private java.util.List<ConnectionGroupIsolationEntry> connectionGroupIsolation;

    // A terminal tab shows the title the program in its focused pane sets (OSC 0/2) in place of the
    // connection's name, unless the user renamed the tab. A settings file without it keeps it on.
    @XmlElement
    private boolean tabTitleFromShellEnabled = true;

    // Ctrl+Tab and Ctrl+Shift+Tab step through the tabs in the order they were last used instead of
    // their order in the tab bar. Off by default, as positional Ctrl+Tab is the documented behavior.
    @XmlElement
    private boolean tabSwitchMostRecentFirst = false;

    @XmlElement
    private boolean showMacMenuShortcuts;

    @XmlElement
    private boolean showTerminalContextMenuShortcuts;

    // The user's own shortcuts for korTTY's actions, one "actionId=chord" or "actionId=none" entry per
    // rebound action (the id is the action's menu i18n key). Parsed by KeymapOverrides, which skips
    // unusable entries and ignores unknown actions; a settings file without it keeps every default.
    @XmlElementWrapper(name = "keyBindingOverrides")
    @XmlElement(name = "binding")
    private java.util.List<String> keyBindingOverrides = new java.util.ArrayList<>();

    @XmlElement
    private boolean jobSchedulerMenuStatusEnabled = true; // Show JobScheduler status in the menu bar

    @XmlElement
    private boolean jobSchedulerDependencyDiagramHorizontal; // Dependency diagram left-to-right instead of top-down

    @XmlElement
    private String jobSchedulerDependencyDiagramColorMode = "auto"; // auto | light | dark

    @XmlElement
    private boolean preventSystemSleep = false; // Manual, persistent power-management override

    // 0 means keep journal entries indefinitely.
    @XmlElement
    private Integer jobSchedulerJournalRetentionDays = DEFAULT_JOB_SCHEDULER_JOURNAL_RETENTION_DAYS;

    @XmlElement
    private Double jobSchedulerJournalDetailDividerPosition; // Vertical journal/detail split position

    @XmlElement
    private String jobSchedulerRsyncBinaryPath; // Optional rsync binary path; blank means PATH lookup
    
    @XmlElement
    private double dashboardDividerPosition = 0.2; // Last dashboard divider position (0.0-1.0)
    
    @XmlElement
    private boolean showTerminalScrollbar = true; // Show scrollbar in terminal view

    @XmlElement
    private boolean hideTerminalScrollbarsInFullscreen = false; // Hide terminal scrollbars while the window is fullscreen
    
    @XmlElement
    private boolean commandTimestampsEnabled = false; // Show timestamp gutter in terminal

    @XmlElement
    private boolean terminalRecordingEnabled = false;

    @XmlElement
    private String terminalRecordingStoragePath; // Blank/null = ~/.kortty/recordings

    /** Kept for XML compatibility only: the recorder always writes KorTTY replay files. */
    @XmlElement
    private TerminalRecordingFormat terminalRecordingFormat = TerminalRecordingFormat.KORTTY_REPLAY;

    @XmlElement
    private TerminalRecordingScope terminalRecordingDefaultScope = TerminalRecordingScope.ACTIVE_SPLIT;

    @XmlElement
    private boolean terminalRecordingAutoPauseEnabled = true;

    @XmlElement
    private Integer terminalRecordingIdlePauseSeconds = 20;

    @XmlElement
    private String terminalRecordingFfmpegPath; // Blank/null = ffmpeg from PATH

    @XmlElement
    private boolean terminalRecordingSkipPauses;

    @XmlElement
    private boolean terminalRecordingCaptureColorsEnabled = false;

    @XmlElement
    private boolean codingAgentDetectionEnabled = true; // Detect Claude Code / Codex / Gemini CLI / MiniMax Code / Qwen Code / OpenCode / Cursor Agent / Aider / Amp / Goose / Crush / Kiro CLI / Continue / Grok CLI / Jules / GitHub Copilot CLI / Grok Build / Antigravity CLI / Cline / Kilo in local shell panes

    /** Desktop notification when a coding agent becomes BLOCKED or finishes in a pane the user is not looking at. */
    @XmlElement
    private boolean codingAgentNotificationsEnabled = true;

    /** App-icon badge with the number of coding agents waiting for a decision (window-title fallback). */
    @XmlElement
    private boolean codingAgentAppBadgeEnabled = true;

    /** Where the Coding Agents panel is docked: HIDDEN (default), LEFT or RIGHT (View-menu state, like the journal panel). */
    @XmlElement
    private String codingAgentPanelPlacement = "HIDDEN";

    /** Automatically show the panel on detection and hide it after the last agent exits. */
    @XmlElement
    private boolean codingAgentPanelAutoVisibility = true;

    /** Last chosen dock side, retained while the panel is hidden; null migrates from placement. */
    @XmlElement
    private String codingAgentPanelSide;

    /** Persisted width of the docked Coding Agents panel (null = default). */
    @XmlElement
    private Double codingAgentPanelWidth;

    /**
     * The local control API: a unix socket (loopback on Windows) that lets a local program read and
     * type into this korTTY. Default off — this field initialiser, not the policy layer, is what
     * keeps the API closed out of the box, because the clamp only runs when a policy file exists.
     */
    @XmlElement
    private boolean controlApiEnabled = false;

    /**
     * korTTY as an MCP server ({@code kortty-cli mcp}): whether a control-API client that declares
     * itself an MCP client is served at all. Default off; it also needs {@link #controlApiEnabled}.
     */
    @XmlElement
    private boolean mcpServerEnabled = false;

    /**
     * Whether an MCP client may also use the pane write verbs (send text, run a line, send keys).
     * Default off: without it the MCP surface is read-only.
     */
    @XmlElement
    private boolean mcpWriteToolsEnabled = false;

    @XmlElement
    private String sessionJournalStoragePath; // Blank/null = ~/.kortty/journals

    @XmlElement
    private String sessionJournalAiProfileId; // Null = TEXT-workload/default AI profile

    /** Profile for automation journals (JobScheduler / AI Swarm runs); null = the journal profile. */
    @XmlElement
    private String automationJournalAiProfileId;

    /** "Session journal per run" defaults of the interactive AI Swarm. */
    @XmlElement
    private AutomationJournalConfig swarmSessionJournal;

    @XmlElement
    private boolean sessionJournalAiSummariesEnabled = true;

    /** Web addresses in journal notes and AI summaries are clickable links (policy may forbid). */
    @XmlElement
    private boolean sessionJournalClickableLinks = true;

    @XmlElement
    private Integer sessionJournalSummarizeIntervalMinutes = 5;

    @XmlElement
    private SessionJournalLogFormat sessionJournalLogFormat = SessionJournalLogFormat.DEFAULT;

    @XmlElement
    private Integer sessionJournalAiMaxLines = 100; // 0 = fill the model context (token budget)

    @XmlElement
    private Integer sessionJournalAiTokenBudget = 130_000; // Used only when sessionJournalAiMaxLines == 0

    @XmlElement
    private boolean sessionJournalAiChunkingEnabled = false; // Process the whole backlog in multiple prompts

    @XmlElement
    private boolean sessionJournalAiTitleEnabled = false; // Let the AI title the journal on close

    /** Target language the note translation offers first; null = the interface language. */
    @XmlElement
    private String sessionJournalNoteTranslationLanguage;

    @XmlElement
    private boolean sessionJournalAiScreenshotAnalysisEnabled = true; // AI description + tags per screenshot

    /**
     * Opt-in semantic (embedding-based) ranking for the cross-journal AI search. Needs a
     * configured local embedding model (borrowed from the knowledge-store settings); BM25 stays
     * the default and the silent fallback.
     */
    @XmlElement
    private boolean sessionJournalSemanticSearchEnabled = false;

    @XmlElement
    private Integer sessionJournalFontScalePercent = 100; // Font size of the generated journal page

    /** Height of the journal page's live-log tail in vh (null = the page's CSS default). */
    @XmlElement
    private Integer sessionJournalLiveTailHeightVh;

    /** User-defined markers; the four built-ins are added by SessionJournalMarkers, not stored. */
    @XmlElementWrapper(name = "sessionJournalMarkers")
    @XmlElement(name = "marker")
    private java.util.List<SessionJournalMarkerDefinition> sessionJournalMarkers = new java.util.ArrayList<>();

    /** Auto-marker rules, in priority order: the first enabled match wins. */
    @XmlElementWrapper(name = "sessionJournalMarkerRules")
    @XmlElement(name = "rule")
    private java.util.List<SessionJournalMarkerRule> sessionJournalMarkerRules = new java.util.ArrayList<>();

    @XmlElement
    private boolean sessionJournalMarkerRulesEnabled = false; // Opt-in: rules touch every new entry

    @XmlElement
    private String sessionJournalPageSchemeId; // Null/"auto" = the page's own light/dark pair

    @XmlElement
    private String sessionJournalPageUiFont; // Null = the page's default sans stack

    @XmlElement
    private String sessionJournalPageMonoFont; // Null = the page's default monospace stack

    @XmlElement
    private String sessionJournalPageTheme; // auto (follow the OS) | light | dark

    // ---- Terminal keyword highlighting ----

    /**
     * User-defined highlight rule sets. The built-in sets come from
     * {@code de.kortty.core.highlight.HighlightBuiltinSets} and are not stored, so they can improve
     * between releases without a migration.
     */
    @XmlElementWrapper(name = "highlightRuleSets")
    @XmlElement(name = "ruleSet")
    private java.util.List<HighlightRuleSet> highlightRuleSets = new java.util.ArrayList<>();

    /** Master switch: off forces every pane to show its output unhighlighted, whatever is selected. */
    @XmlElement
    private boolean terminalHighlightingEnabled = true;

    /** Set used by panes whose connection has no choice of its own; null = none (opt-in). */
    @XmlElement
    private String defaultHighlightRuleSetId;

    /** Also highlight inside full-screen programs (vim, less, htop); off because they redraw constantly. */
    @XmlElement
    private boolean terminalHighlightAlternateScreen = false;

    /**
     * Whether highlight rules that are triggers (a desktop notification or a snippet run when their pattern
     * appears) act.
     * On: a trigger only exists once the user gives a rule an action. The enterprise policy key
     * {@code terminal-triggers} can force it off ({@code de.kortty.policy.PolicyClamp}).
     */
    @XmlElement
    private boolean terminalTriggersEnabled = true;

    // ---- PDF export branding (shared by session journal and AI chat exports) ----

    @XmlElement
    private boolean pdfWatermarkEnabled = false; // Off by default: mark documents deliberately

    @XmlElement
    private String pdfWatermarkText; // Null = the built-in korTTY watermark

    @XmlElement
    private String pdfWatermarkColor; // #rrggbb; null = default grey

    @XmlElement
    private boolean exportFooterEnabled = true;

    @XmlElement
    private String exportFooterText; // Null = the built-in brand line plus the repository link

    @XmlElement
    private boolean terminalDragDropEnabled = true; // Drag and drop into the terminal: files copy over SFTP, text is pasted

    @XmlElement
    private boolean terminalCopyOnSelectEnabled = true; // Copy selected text to clipboard automatically

    /**
     * Whether a program in a terminal may put text on the clipboard with OSC 52, as vim, Neovim and
     * tmux on a server do. Off by default (decision D4 a): any program whose output reaches the
     * terminal could replace what the user copied. Programs can only write, never read.
     */
    @XmlElement
    private boolean osc52ClipboardWriteEnabled = false;

    /**
     * Whether a program in a terminal may ask to read the clipboard with OSC 5522, kitty's clipboard
     * protocol. Off by default; even when on, korTTY asks before every read that does not come from a
     * paste. Writes with OSC 5522 follow {@link #osc52ClipboardWriteEnabled}.
     */
    @XmlElement
    private boolean osc5522ClipboardReadEnabled = false;

    @XmlElement
    private boolean terminalLinkDetectionEnabled = true; // Cmd/Ctrl+click opens web/e-mail addresses and file paths in plain text

    /**
     * The letters quick select labels its matches with, in the order it uses them; null for the
     * default ({@code de.kortty.core.QuickSelectLabels.DEFAULT_ALPHABET}). Checked by
     * {@code QuickSelectLabels.alphabetProblem}; a value broken by hand falls back to the default.
     */
    @XmlElement
    private String terminalQuickSelectAlphabet;

    /**
     * The user's own quick-select patterns: regular expressions whose matches quick select labels
     * too, such as ticket numbers. Checked by {@code de.kortty.core.QuickSelectPatterns}; a pattern
     * broken by hand is left out rather than breaking quick select. Empty by default.
     */
    @XmlElementWrapper(name = "terminalQuickSelectPatterns")
    @XmlElement(name = "pattern")
    private java.util.List<String> terminalQuickSelectPatterns = new java.util.ArrayList<>();

    @XmlElement
    private boolean closeActiveTerminalWindowsWithoutConfirmation = false; // Ask before closing active terminal windows by default

    /**
     * Shell integration: korTTY reads the OSC 133 command marks that a shell set up for shell integration sends, and offers
     * prompt navigation. On by default; nothing changes for a shell that sends no marks. While it is on, the AI Agent's
     * commands also use the marks to tell that the shell is at its prompt; it replaced {@link #defaultPromptHookEnabled}.
     */
    @XmlElement
    private boolean shellIntegrationEnabled = true;

    /**
     * Desktop notification when a program rings the bell in a terminal tab the user is not looking
     * at. Off by default: shells ring on every failed Tab completion. The tab's bell mark does not
     * depend on it.
     */
    @XmlElement
    private boolean terminalBellNotificationsEnabled = false;

    /**
     * Desktop notification when a command the shell marked with shell integration (OSC 133) ran at
     * least {@link #commandFinishedNotificationSeconds} and finished in a terminal tab the user is not
     * looking at. On by default (decision D4 a); it never names the command. The tab's mark does not
     * depend on it.
     */
    @XmlElement
    private boolean commandFinishedNotificationsEnabled = true;

    /**
     * How long a command has to run, in seconds, before its end marks its tab and notifies; boxed so
     * a settings file written before this setting existed falls back to the default of 30.
     */
    @XmlElement
    private Integer commandFinishedNotificationSeconds = TerminalNotificationPolicy.DEFAULT_COMMAND_FINISHED_SECONDS;

    /**
     * Desktop notification when a program in a terminal tab the user is not looking at asks for one
     * with OSC 9 or OSC 777, such as a coding agent on a server waiting for an answer. On by default
     * (decision D4 a): the text is cleaned, follows the tab's name and comes at most once per pane
     * every 5 seconds. The tab's mark does not depend on it.
     */
    @XmlElement
    private boolean remoteTerminalNotificationsEnabled = true;

    /**
     * Desktop notification when a korTTY AI run, a terminal-agent run or an AI swarm, in a tab the user
     * is not looking at finishes, fails or waits for an approval or a password. On by default
     * (decision D5): an approval in a window behind another one would otherwise block the run
     * silently. The text is fixed and never carries the prompt, a command or output; at most one per
     * tab and event every 10 seconds.
     */
    @XmlElement
    private boolean aiRunToastsEnabled = true;

    /**
     * How long a pane of a terminal tab watched for silence (<i>Monitor for Silence</i> in the tab's
     * right-click menu) has to stay without output after printing, in seconds, before the tab is
     * marked and notifies; 5 to 3600. Boxed so a settings file written before this setting existed
     * falls back to the default of 30. The watch itself is switched per tab and never saved.
     */
    @XmlElement
    private Integer terminalSilenceSeconds = PaneActivityMonitor.DEFAULT_SILENCE_SECONDS;

    /**
     * When a terminal paste with line breaks asks for confirmation: the {@link PasteWarningMode#id()}
     * {@code off}, {@code unless-bracketed} or {@code always}. Missing, blank or unknown values mean
     * {@code unless-bracketed}, so a damaged file never switches paste protection off.
     */
    @XmlElement
    private String pasteWarningMode = PasteWarningMode.DEFAULT.id();

    /**
     * Terminal pastes larger than this many KiB of UTF-8 ask for confirmation; 0 = off. Boxed so a
     * settings file written before this setting existed falls back to the default.
     */
    @XmlElement
    private Integer pasteLargeWarningKiB = PasteProtectionSettings.DEFAULT_LARGE_WARNING_KIB;

    /**
     * The pause in milliseconds after each line of a terminal paste, for devices that lose input
     * arriving too fast; 0 = paste at once. Boxed so a settings file written before this setting
     * existed falls back to 0.
     */
    @XmlElement
    private Integer pasteLineDelayMs = 0;

    @XmlElement
    private boolean applyThemeFonts = false; // Apply font family/size when applying themes

    @XmlElement
    private String appDesign = AppDesign.NORMAL.getId(); // App-level UI design, default: normal

    @XmlElement
    private boolean appDesignAnimationsEnabled = true; // Subtle design animations (glow pulse / blink); doubles as reduce-motion switch

    @XmlElement
    private String settingsFavorites = "appDesign,cursorBlink,scrollbackLines,autoBackupInterval";

    @XmlElement
    private String settingsLastView;

    public String getSettingsFavorites() { return settingsFavorites; }
    public void setSettingsFavorites(String favorites) { settingsFavorites = favorites; }
    public String getSettingsLastView() { return settingsLastView; }
    public void setSettingsLastView(String view) { settingsLastView = view; }

    /**
     * UI chrome font size in percent (menus, dialogs, labels). Boxed so a settings file written
     * before this setting existed deserializes to null and falls back to the default.
     */
    @XmlElement
    private Integer uiFontScalePercent = UI_FONT_SCALE_DEFAULT_PERCENT;

    /**
     * Derives the UI font size from the display resolution. The initializer is the value an
     * existing settings file falls back to when it predates this setting — a fresh installation
     * starts with it on, see {@link #forFreshInstall()}.
     */
    @XmlElement
    private boolean uiFontScaleAuto = false;

    /**
     * Text size of the manual, in percent. Separate from the UI font scale: the guide is a
     * document people read at length, and its window is resizable, so it earns its own control.
     */
    @XmlElement
    private Integer guideFontScalePercent = GUIDE_FONT_SCALE_DEFAULT_PERCENT;

    /**
     * The UI font scale that was in effect when dialog geometry was last stored. Remembered sizes
     * were measured against that scale, so a different one makes them the wrong size and they are
     * discarded in favour of a fresh layout. Null means "recorded before this was tracked".
     */
    @XmlElement
    private Integer uiFontScalePercentAtGeometrySave;

    @XmlElement
    private boolean requireMasterPasswordOnStartup = true; // Require master password on startup

    /**
     * When true, korTTY skips the master-password prompt on startup and unlocks the vault
     * automatically from a remembered password (see {@code de.kortty.security.MasterPasswordManager}).
     * INSECURE — the master password is stored obfuscated on disk; intended for throwaway/test
     * environments only. Default: false.
     */
    @XmlElement
    private boolean skipMasterPasswordPrompt = false;

    @XmlElement
    private boolean nativeAutoUnlock;

    public boolean isNativeAutoUnlock() { return nativeAutoUnlock; }
    public void setNativeAutoUnlock(boolean value) { nativeAutoUnlock = value; }

    /** When true, temporary SSH key option is shown in Connection Manager and Quick Connect. Default: false. */
    @XmlElement
    private boolean temporarySshKeyEnabled = false;
    
    @XmlElement
    private String language; // Language code (e.g., "en", "de", "fr") - null means auto-detect
    
    /** Translation API provider for dynamic i18n (Google Translate or DeepL). */
    @XmlElement
    private TranslationApiProvider translationApiProvider;

    /** Opt-in JVM heap/GC profile for the packaged app; applied via relaunch, needs a restart. */
    @XmlElement
    private JvmResourceProfile jvmResourceProfile = JvmResourceProfile.BALANCED;
    
    /** Encrypted API key for translation service (decrypted with master password). */
    @XmlElement
    private String encryptedTranslationApiKey;
    
    /** Optional custom API URL for translation service (null = use provider default). */
    @XmlElement
    private String translationApiUrl;

    /**
     * Azure region of the Microsoft Translator resource (null = the global resource).
     * A regional or custom-domain Translator resource rejects a request that does not carry its
     * region, so this is the only way to reach one; other providers ignore it.
     */
    @XmlElement
    private String translationApiRegion;

    /**
     * The translation profiles of Settings → Translation (an API with its key, or an AI profile).
     * The four {@code translationApi*} fields above are the pre-profile representation: on load an
     * empty list is seeded from them, and on every change the default profile is mirrored back into
     * them so an older build keeps translating with the same provider.
     */
    @XmlElementWrapper(name = "translationProfiles")
    @XmlElement(name = "translationProfile")
    private java.util.List<TranslationProfile> translationProfiles = new java.util.ArrayList<>();

    /** Id of the translation profile korTTY translates with; always one of {@link #translationProfiles}. */
    @XmlElement
    private String defaultTranslationProfileId;

    /** OpenAI-compatible AI API URL used for terminal selection analysis. */
    @XmlElement
    private String aiApiUrl = DEFAULT_AI_API_URL;

    /** Model name for the configured OpenAI-compatible AI API. */
    @XmlElement
    private String aiModel;

    /** Encrypted API key for the configured AI service. */
    @XmlElement
    private String encryptedAiApiKey;

    /** Named AI profiles for OpenAI-compatible endpoints. */
    @XmlElementWrapper(name = "aiProfiles")
    @XmlElement(name = "profile")
    private java.util.List<AiProfile> aiProfiles = new java.util.ArrayList<>();

    /** Global switch for sending user-defined AI skills with prompts. */
    @XmlElement
    private boolean aiSkillsEnabled = true;

    /** When enabled, KorTTY sends only active AI skills that match the current request. */
    @XmlElement
    private boolean aiSkillAutoDetectionEnabled = true;

    /** Whether the korTTY memory (global and per-connection MEMORY.md files) is read into AI prompts. */
    @XmlElement
    private boolean aiMemoryEnabled = true;

    /** Token budget of the memory block in one AI request; {@link #getAiMemoryMaxTokens()} keeps it in range. */
    @XmlElement
    private int aiMemoryMaxTokens = AI_MEMORY_TOKENS_DEFAULT;

    /** Whether korTTY proposes rules it found in the conversation; {@link AiMemoryLearningMode#OFF} finds none. */
    @XmlElement
    private AiMemoryLearningMode aiMemoryLearningMode = AiMemoryLearningMode.PROPOSE;

    /** Whether korTTY may create an AI skill for a learned rule, after the user confirmed it. */
    @XmlElement
    private boolean aiSkillAutoCreate = true;

    /** When the AI agent offers solution options before it runs; see {@link AiAgentTriageMode}. */
    @XmlElement
    private AiAgentTriageMode aiAgentTriageMode = AiAgentTriageMode.AUTO;

    /** Whether the use of AI skills is recorded for the skill statistics. */
    @XmlElement
    private boolean aiSkillStatisticsEnabled = true;

    /** User-defined AI skills appended to AI prompts. */
    @XmlElementWrapper(name = "aiSkills")
    @XmlElement(name = "skill")
    private java.util.List<AiSkill> aiSkills = new java.util.ArrayList<>();

    /**
     * Profiles of the external AI-skill providers (AI Skills → External → Providers…). Null until first
     * read, which seeds {@link AiSkillProvider#defaults()}; a list the user emptied stays empty.
     */
    @XmlElementWrapper(name = "aiSkillProviders")
    @XmlElement(name = "provider")
    private java.util.List<AiSkillProvider> aiSkillProviders;

    /** AI skill ids pre-selected for every new Quick-Connect connection. The "Save" button in the
     *  connection-skills picker persists the current selection here. */
    @XmlElementWrapper(name = "defaultConnectionAiSkillIds")
    @XmlElement(name = "skillId")
    private java.util.List<String> defaultConnectionAiSkillIds = new java.util.ArrayList<>();

    /** Stable keys of the Quick-Connect collapsible sections the user last left expanded
     *  (e.g. "terminalAppearance"); toggling a section persists immediately. Empty = all collapsed. */
    @XmlElementWrapper(name = "quickConnectExpandedSections")
    @XmlElement(name = "section")
    private java.util.List<String> quickConnectExpandedSections = new java.util.ArrayList<>();

    /** Folders terminal logs were ever written into, for the Logfile Manager (see TerminalLogKnownFolder). */
    @XmlElementWrapper(name = "terminalLogKnownFolders")
    @XmlElement(name = "folder")
    private java.util.List<TerminalLogKnownFolder> terminalLogKnownFolders = new java.util.ArrayList<>();

    /** Logfile viewer: underline web links and paths so they can be copied with a click. */
    @XmlElement
    private boolean logfileViewerHighlightLinks = true;

    /** Logfile viewer: colour keywords (ERROR, WARN, …) with a highlight rule set. */
    @XmlElement
    private boolean logfileViewerHighlightKeywords = true;

    /** Logfile viewer: the highlight rule set used for keywords. */
    @XmlElement
    private String logfileViewerKeywordSetId = "builtin.errors";

    /** Code languages the user added to the snippet editor's built-in list, normalized and lowercased. */
    @XmlElementWrapper(name = "customSnippetCodeLanguages")
    @XmlElement(name = "language")
    private java.util.List<String> customSnippetCodeLanguages = new java.util.ArrayList<>();

    /** Preferred AI profile used when no explicit profile is selected by the user. */
    @XmlElement
    private String defaultAiProfileId;

    /** Installed local model marked as the default/start model in the Local Models manager. */
    @XmlElement
    private String defaultLocalModelId;

    /** AI profile dedicated to snippet security checks. When null the default profile is used. */
    @XmlElement
    private String securityCheckAiProfileId;

    /** Preferred AI profile for translation, summarization, and general text generation. */
    @XmlElement
    private String textAiProfileId;

    /** Preferred AI profile for programming and code-related actions. */
    @XmlElement
    private String codingAiProfileId;

    /** Preferred AI profile for terminal agent runs (KI-Agent role); null = the Coding profile, then the default. */
    @XmlElement
    private String terminalAgentAiProfileId;

    /** Local model id used to create embeddings for RAG knowledge stores. */
    @XmlElement
    private String ragEmbeddingModelId;

    /** Encrypted optional Hugging Face access token for gated/private repositories. */
    @XmlElement
    private String encryptedHuggingFaceToken;

    /** Update behavior for the separately installed llama.cpp runtime. */
    @XmlElement
    private LlamaRuntimeUpdatePolicy llamaRuntimeUpdatePolicy = LlamaRuntimeUpdatePolicy.NOTIFY;

    /** Preferred separately installed runtime backend (AUTO keeps the active backend on updates). */
    @XmlElement
    private LlamaBackend preferredLlamaRuntimeBackend = LlamaBackend.AUTO;

    /** Encrypted Tavily API key used by KorTTY's direct web-search tool and Tavily MCP. */
    @XmlElement
    private String encryptedAiTavilyApiKey;

    /** Encrypted Bright Data API token used by Bright Data Web MCP. */
    @XmlElement
    private String encryptedAiBrightDataApiToken;

    /** Encrypted Brave Search API key used by Brave Search MCP. */
    @XmlElement
    private String encryptedAiBraveSearchApiKey;

    /**
     * Global AI request timeout in minutes. {@code 0} — the default — lets every AI request run to
     * completion; long analyses such as the snippet editor's full code analysis must not be cut
     * off unless the user asked for a limit. Individual profiles may override this.
     */
    @XmlElement
    private Integer aiRequestTimeoutMinutes = 0;

    /** Optional SearXNG instance URL used by SearXNG MCP setups. */
    @XmlElement
    private String aiSearxngUrl;

    /** Hosts the AI setup wizard's quick start probes besides localhost: host, host:port or http URL, comma-separated. */
    @XmlElement
    private String aiWizardScanHosts;

    /**
     * Offer KorTTY's web tools (Tavily search/extract) on every KI-agent step instead of only when
     * the task contains a web signal word or a URL.
     */
    @XmlElement
    private boolean aiAgentAlwaysOfferWebTools;

    /** LM Studio server label for the ephemeral Tavily MCP integration. */
    @XmlElement
    private String aiTavilyMcpServerLabel = "tavily";

    /** LM Studio server label for the ephemeral Bright Data MCP integration. */
    @XmlElement
    private String aiBrightDataMcpServerLabel = "bright-data";

    /** LM Studio plugin id for Brave Search MCP. */
    @XmlElement
    private String aiBraveSearchMcpPluginId;

    /** LM Studio plugin id for SearXNG MCP. */
    @XmlElement
    private String aiSearxngMcpPluginId;

    /** LM Studio plugin id for the community LM Studio Toolpack web-search server. */
    @XmlElement
    private String aiLmStudioToolpackMcpPluginId;

    /** Preferred natural language for AI-generated text inside program code comments and descriptions. */
    @XmlElement
    private String aiCodeTextDefaultLanguage;

    /**
     * Last target language chosen for "Translate selection" in the snippet editor. Holds either a
     * language code from the dropdown or a name the user typed, because the value is handed to the
     * model as prompt text rather than parsed as a locale.
     */
    @XmlElement
    private String snippetTranslationTargetLanguage;

    /** Selected color profile id for the AI chat surfaces; null/blank = follow the terminal theme. */
    @XmlElement
    private String chatColorProfileId;

    /**
     * Settings → AI: which terminal actions the code blocks of an AI chat offer, the
     * {@link AiChatTerminalActions#id()} {@code off}, {@code insert_only} or {@code insert_and_run}. Missing,
     * blank or unknown values mean {@code insert_and_run}.
     */
    @XmlElement
    private String aiChatTerminalActions = AiChatTerminalActions.DEFAULT.id();

    /** Font size used in temporary AI result tabs. */
    @XmlElement
    private Integer aiResultFontSize = 13;

    /** Font size used in the snippet security-check findings window. */
    @XmlElement
    private Integer securityReportFontSize = 13;

    /** Font size used in the AI diff / "review changes" windows. */
    @XmlElement
    private Integer aiDiffFontSize = 14;

    /** Font size used in the AI code-review / syntax-check findings window. */
    @XmlElement
    private Integer aiReviewFontSize = 14;

    /** Font size used in the AI technical-description window. */
    @XmlElement
    private Integer aiDescribeFontSize = 14;

    /** Font size of the AI panel beside the SFTP manager's file comparison (question and answers). */
    @XmlElement
    private Integer sftpDiffAiFontSize = 13;

    /** Font size used in the AI alternative-solutions previews. */
    @XmlElement
    private Integer aiAlternativesFontSize = 14;

    /** Font size used in the AI code-analysis window (left analysis pane). */
    @XmlElement
    private Integer codeAnalysisFontSize = 14;

    /** Whether the "Hardening options" panel in the AI code-analysis window is expanded. Default: collapsed. */
    @XmlElement
    private Boolean codeAnalysisHardeningExpanded = false;

    /** Whether the AI code-analysis window generates the flow diagram automatically on open. Default: enabled. */
    @XmlElement
    private Boolean codeAnalysisDiagramAutoGenerate = true;

    /** Whether a Full code analysis also asks the AI for a modularization proposal. Default: off. */
    @XmlElement
    private Boolean codeAnalysisProposeModularization = false;

    /** Whether the folder analysis tab shows the flow diagram beside the report. Default: shown. */
    @XmlElement
    private Boolean codeAnalysisProjectDiagramVisible = true;

    /** Whether the diagram options (toolbar) in the code-analysis panel are expanded. Default: collapsed. */
    @XmlElement
    private Boolean codeAnalysisDiagramOptionsExpanded = false;

    /** Font size used in the Workflow script-generation window's editors. */
    @XmlElement
    private Integer workflowScriptFontSize = 14;

    /** When false, AI menu entries and terminal AI context actions are disabled. Default: enabled. */
    @XmlElement
    private boolean aiFeaturesEnabled = true;

    /** Show a confirmation dialog before sending selected terminal text to AI. */
    @XmlElement
    private boolean aiConfirmBeforeSend = true;

    /** When false, executable terminal-agent runs are disabled while AI planning and agent-ask remain available. */
    @XmlElement
    private boolean terminalAgentExecutionEnabled = true;

    /** When true, mutating terminal-agent command sets require confirmation before they run. */
    @XmlElement
    private boolean terminalAgentConfirmMutatingCommandSets = false;

    /**
     * The former AI setting "Use OSC 133 prompt markers when the shell already provides them". It
     * never changed anything and is no longer shown: the OSC 133 marks follow
     * {@link #shellIntegrationEnabled} alone, also for the AI Agent's prompt detection. The value is
     * still read and written, so settings files of older versions load as before and an older
     * version started again finds the choice it saved.
     */
    @XmlElement
    private boolean defaultPromptHookEnabled = true;

    /** Show verbose AI agent debug messages by default. */
    @XmlElement
    private boolean terminalAgentShowDebugMessages = false;

    /** Show AI agent runtime notices by default. */
    @XmlElement
    private boolean terminalAgentShowRuntimeMessages = false;

    /** Also print the terminal agent's final answer into the terminal (not only the AI agent panel). */
    @XmlElement
    private boolean terminalAgentMirrorFinalAnswerToTerminal = true;

    /** Show the terminal-agent setup dialog before starting prompt-based terminal commands. */
    @XmlElement
    private boolean terminalAgentShowRunDialog = true;

    /** Base command name for terminal-agent shortcuts like agent, agent-ask and agent-plan. */
    @XmlElement
    private String terminalAgentCommandName = "agent";

    /** When true, terminal-agent shortcut names are matched without case sensitivity. */
    @XmlElement
    private boolean terminalAgentCommandNameCaseInsensitive = false;

    /** Preferred presentation target for AI agent runs. */
    @XmlElement
    private TerminalAgentExecutionTarget terminalAgentExecutionTarget = TerminalAgentExecutionTarget.TERMINAL_WINDOW;

    /** Remember the inline terminal-agent panel height and font size across application restarts. */
    @XmlElement
    private boolean terminalAgentRememberPanelLayout = false;

    /** Last saved inline terminal-agent panel height, used only when layout remembering is enabled. */
    @XmlElement
    private Double terminalAgentPanelHeight;

    /** Last saved inline terminal-agent panel font size, used only when layout remembering is enabled. */
    @XmlElement
    private Double terminalAgentPanelFontSize;

    /** Last saved AI planning tab font size. */
    @XmlElement
    private Double terminalAgentPlanFontSize;

    /** When true, inline terminal-agent panels start collapsed and stay collapsed unless manually expanded. */
    @XmlElement
    private boolean terminalAgentPanelKeepCollapsed = false;

    /** Where the AI-agent activity panel is shown: BOTTOM (default), LEFT or RIGHT (docked side panel). */
    @XmlElement
    private String aiAgentPanelPlacement = "BOTTOM";

    /** Persisted width of the docked AI-agent side panel (null = default). */
    @XmlElement
    private Double aiAgentPanelSideWidth;

    // KI-Manager → KI-Agent Design: the combination agent runs are shown in unless a connection picks its
    // own. Null means the built-in standard combination, so a settings file without it gets the standard.
    @XmlElement
    private String aiAgentDesignDefaultId;

    // The user's own KI-Agent design combinations; built-in ones are never stored. Null while there are
    // none, so a settings file without them keeps its old form.
    @XmlElementWrapper(name = "aiAgentDesignCombinations")
    @XmlElement(name = "combination")
    private java.util.List<AgentDesignCombinationEntry> aiAgentDesignCombinations;

    // Seconds the KI-Agent status bar stays after a run ends before it fades out; null = default, 0 = never.
    @XmlElement
    private Integer aiAgentDesignAutoHideSeconds;

    // Turns off the decorative motion of the KI-Agent designs (pulses, moving dots, fades).
    @XmlElement
    private boolean aiAgentDesignReducedAnimations = false;

    /** Where the live session-journal panel is docked: HIDDEN (default), LEFT or RIGHT. */
    @XmlElement
    private String journalLivePanelPlacement = "HIDDEN";

    /** Persisted width of the docked live session-journal panel (null = default). */
    @XmlElement
    private Double journalLivePanelWidth;

    /** Where the file-browser sidebar is docked: HIDDEN (default), LEFT or RIGHT. */
    @XmlElement
    private String fileBrowserPosition = "HIDDEN";

    /** Persisted width of the docked file-browser sidebar (null = default). */
    @XmlElement
    private Double fileBrowserWidth;

    /** Whether the file browser shows dotfiles/hidden entries. */
    @XmlElement
    private boolean fileBrowserShowHidden = false;

    /** Last directory the file-browser tree was rooted at (null/blank = home). */
    @XmlElement
    private String fileBrowserLastRoot;

    /** Persisted state of the inline terminal-agent "Expand all" activity detail option. */
    @XmlElement
    private boolean terminalAgentPanelExpandAll = false;

    /** Show optional additional instruction text area for snippet-editor AI actions. */
    @XmlElement
    private boolean aiSnippetEditorAdditionalInstructionsEnabled = false;

    /** Maximum number of alternative snippet solutions generated per request. */
    @XmlElement
    private Integer aiSnippetAlternativeSolutionCount = 3;
    
    // Default terminal settings for new connections
    @XmlElement
    private ConnectionSettings defaultTerminalSettings;

    /**
     * The "Cursor blinks" choice of the Colors settings, stored in a field of its own.
     *
     * <p>The terminal consumes the flag as part of {@code cursorStyle} ({@code BLINK_BLOCK} vs
     * {@code STEADY_BLOCK}), but that string is also owned by color profiles and themes, and every
     * built-in one ships a {@code BLINK_*} style — so a profile copy could quietly turn blinking back
     * on and the saved "off" was gone after the next start. This field is the user's actual choice;
     * {@code null} means a settings file written before it existed, where the flag is read out of
     * {@link #getDefaultTerminalSettings()} instead.</p>
     */
    @XmlElement
    private Boolean terminalCursorBlink;

    /**
     * Whether the global terminal encoding ({@code defaultTerminalSettings.encoding}) applies.
     *
     * <p>Before korTTY honoured the setting it had no effect, so a value picked back then was stored
     * without anyone noticing it did nothing. Such a file has no element here, which reads as
     * {@code false}, and SSH sessions stay UTF-8 until the Terminal page of the settings is saved
     * again; see {@link de.kortty.core.TerminalEncodingSupport#globalEncoding(GlobalSettings)}.</p>
     */
    @XmlElement
    private boolean terminalEncodingConfirmed = false;
    
    // Last terminal settings used in QuickConnect dialog
    @XmlElement
    private ConnectionSettings lastQuickConnectTerminalSettings;

    // Last terminal effect animation speed used in QuickConnect dialog. Null = default.
    @XmlElement
    private Double lastQuickConnectTerminalEffectAnimationSpeed;

    // Master switch for terminal effect plugin functionality.
    @XmlElement
    private boolean terminalEffectsEnabled = true;
    
    // Last connection timeout and retries used in QuickConnect dialog
    @XmlElement
    private Integer lastQuickConnectTimeout;
    
    @XmlElement
    private Integer lastQuickConnectRetries;
    
    // Enable/disable connection retries globally
    @XmlElement
    private boolean connectionRetriesEnabled = true;

    // Automatically reconnect a tab whose established connection was lost (transport death)
    @XmlElement
    private boolean autoReconnectEnabled = true;
    
    // History of access reasons for CyberArk (max 5 entries)
    @XmlElementWrapper(name = "accessReasonHistory")
    @XmlElement(name = "reason")
    private java.util.List<String> accessReasonHistory;

    /** When true, SSH host-key verification relaxes to accept-new for every connection that inherits
     * (i.e. does not set its own or its group's override). Insecure; off by default. */
    @XmlElement
    private boolean hostKeyCheckDisabledForAllConnections = false;

    /** The OS badges the user added to the Connection Manager's built-in ones. */
    @XmlElementWrapper(name = "customOsBadges")
    @XmlElement(name = "badge")
    private java.util.List<CustomOsBadge> customOsBadges;

    /** Ids of the saved and teamwork connections marked as favorites in the Connection Manager. */
    @XmlElementWrapper(name = "favoriteConnections")
    @XmlElement(name = "connection")
    private java.util.List<String> favoriteConnectionIds;

    /** Names of connection groups whose SSH host-key verification is relaxed to accept-new. */
    @XmlElementWrapper(name = "hostKeyCheckDisabledGroups")
    @XmlElement(name = "group")
    private java.util.List<String> hostKeyCheckDisabledGroups;

    @XmlElementWrapper(name = "aiPromptHistory")
    @XmlElement(name = "prompt")
    private java.util.List<String> aiPromptHistory;

    /** Recent questions asked in the guide's AI docs search (max 10, newest first). */
    @XmlElementWrapper(name = "guideAskHistory")
    @XmlElement(name = "question")
    private java.util.List<String> guideAskHistory;

    /**
     * File → Open Recent → Projects: the project files opened or saved last, as absolute paths, newest
     * first (at most 10, see {@code de.kortty.core.RecentProjects}). Part of configuration backups.
     */
    @XmlElementWrapper(name = "recentProjectPaths")
    @XmlElement(name = "path")
    private java.util.List<String> recentProjectPaths;

    /**
     * When File → Open Recent → Clear List was chosen last, in epoch milliseconds; 0 for never.
     * Connections used and project-folder files changed before then stay out of File → Open Recent.
     */
    @XmlElement
    private long openRecentClearedAt = 0L;

    /**
     * Settings → Window → Session Restore: what korTTY does at startup with the session before this
     * start, the {@link SessionRestoreMode#id()} {@code ask}, {@code auto} or {@code off}. Missing,
     * blank or unknown values mean {@code ask}, so a damaged file never opens connections by itself.
     */
    @XmlElement
    private String sessionRestoreMode = SessionRestoreMode.DEFAULT.id();

    /**
     * Settings → Window → Session Restore: also keep the newest output after a clean exit.
     * Crash recovery always checkpoints eligible panes. Output is written only encrypted
     * with the master-password key ({@code de.kortty.core.SessionScrollbackStore}).
     */
    @XmlElement
    private boolean sessionRestoreScrollback = false;

    /** The lines of output kept per pane (100 to 5000). */
    @XmlElement
    private Integer sessionRestoreScrollbackLines;

    /** Recent extra instructions from the workflow-script generator (max 10, newest first). */
    @XmlElementWrapper(name = "workflowInstructionsHistory")
    @XmlElement(name = "entry")
    private java.util.List<String> workflowInstructionsHistory;

    /** Recent terminal AI-agent prompts, offered via TAB after the agent command + space. */
    @XmlElementWrapper(name = "terminalAgentInputHistory")
    @XmlElement(name = "input")
    private java.util.List<TerminalAgentInputHistoryEntry> terminalAgentInputHistory;

    /** How many terminal agent prompts to remember (configurable in AI settings). */
    @XmlElement
    private Integer terminalAgentInputHistorySize = 20;

    /** User-adjusted size of the terminal agent TAB history popup (persisted across restarts). */
    @XmlElement
    private Integer terminalAgentHistoryPopupWidth;
    @XmlElement
    private Integer terminalAgentHistoryPopupHeight;
    
    // SFTP Manager settings
    @XmlElement
    private Integer sftpAutoCloseMinutes; // Auto-close SFTP tab after N minutes (null/0 = disabled)
    
    @XmlElement
    private String sftpDefaultZipPath = "/tmp"; // Default path for remote ZIP creation
    
    @XmlElement
    private Integer sftpDefaultZipCompression = 6; // Default compression level (0-9)

    /** Whether the SFTP manager's local panel lists hidden entries; null = yes (the old behaviour). */
    @XmlElement
    private Boolean sftpShowHiddenLocal;

    /** Whether the SFTP manager's server panel lists hidden entries; null = yes (the old behaviour). */
    @XmlElement
    private Boolean sftpShowHiddenRemote;

    /** Files the SFTP manager copies at once (1..8, default 3); null = default. */
    @XmlElement
    private Integer sftpParallelTransfers;

    /** {@link SftpConflictDefault#id()} when a transfer target exists; null = ask. */
    @XmlElement
    private String sftpConflictDefault;

    /** Whether interrupted SFTP transfers continue from their partial file; null = on. */
    @XmlElement
    private Boolean sftpResumePartialTransfers;

    /** Whether a cancelled SFTP transfer keeps its partial file for a later resume; null = off. */
    @XmlElement
    private Boolean sftpKeepPartialOnCancel;

    /**
     * The editor command the SFTP manager opens remote files with, such as {@code code --wait {file}};
     * null or blank = open as text through the operating system.
     */
    @XmlElement
    private String sftpExternalEditorCommand;

    /**
     * Ids of the connections whose "Edit as root" may use the JobScheduler's saved sudo password
     * (D15: only after the user opted in per server); null = none.
     */
    @XmlElement(name = "sftpSudoEditStoredPasswordConnection")
    private java.util.List<String> sftpSudoEditStoredPasswordConnections;

    /** {@link TerminalRemoteSidebarPosition#name()} of the terminal's remote files sidebar; null = hidden. */
    @XmlElement
    private String terminalRemoteSidebarPosition;

    /** Width of the terminal's remote files sidebar; null = default. */
    @XmlElement
    private Double terminalRemoteSidebarWidth;
    
    // Editor defaults (FileEditor)
    @XmlElement
    private String editorForegroundColor = "#000000"; // black text
    
    @XmlElement
    private String editorBackgroundColor = "#FFFFFF"; // white background
    
    @XmlElement
    private String editorCursorStyle = "BLOCK"; // BLOCK, LINE, UNDERSCORE
    
    @XmlElement
    private String editorCursorColor = "#FF0000"; // red cursor for visibility
    
    // Snippet Editor dedicated settings
    @XmlElement
    private String snippetFontFamily; // null = use terminal default
    
    @XmlElement
    private Integer snippetFontSize; // null = use terminal default
    
    @XmlElement
    private String snippetForegroundColor; // null = use terminal default
    
    @XmlElement
    private String snippetBackgroundColor; // null = use terminal default
    
    @XmlElement
    private String snippetCursorStyle; // null = use editor default
    
    @XmlElement
    private String snippetCursorColor; // null = use editor default

    @XmlElement
    private String snippetDiagramBackgroundColor = "#FFFFFF";

    /** Diagram light/dark appearance: "auto" (follow OS), "light" or "dark". */
    @XmlElement
    private String snippetDiagramColorMode = "auto";

    /** Flowchart direction in the diagram viewer: "vertical" (top to bottom) or "horizontal" (left to right). */
    @XmlElement
    private String snippetDiagramLayout = "vertical";

    /** Persisted hardening-option selection (comma-separated enum names); null = never saved → use defaults. */
    @XmlElement
    private String snippetHardeningOptions;

    /** Whether the per-run "Input hardening" master toggle starts ticked. Null/absent = off (strictly opt-in). */
    @XmlElement
    private Boolean snippetInputHardeningEnabled;

    /** Persisted input-hardening sub-option selection (comma-separated enum names); null = never saved → use defaults. */
    @XmlElement
    private String snippetInputHardeningOptions;

    /** Default for the generated MAX_FILE_SIZE variable, in MB. Null/absent = 10; 0 = unlimited (clamped 0..1024). */
    @XmlElement
    private Integer snippetInputHardeningMaxFileSizeMb;

    /** Whether the language-migration master toggle starts ticked. Null/absent = off (strictly opt-in). */
    @XmlElement
    private Boolean snippetLanguageMigrationEnabled;

    /**
     * Persisted language-migration target ({@code ScriptLanguage} enum name); null = never saved →
     * use the language detected in the snippet. The target <em>platform</em> is deliberately not
     * persisted: a saved platform choice would silently convert the next snippet that is opened.
     */
    @XmlElement
    private String snippetLanguageMigrationTarget;

    /** Whether the workflow-script generator forbids embedded foreign-language parts. Null/absent = off. */
    @XmlElement
    private Boolean workflowSingleLanguageEnforced;

    /** Remembered geometry of the language-migration dialog. */
    @XmlElement
    private WindowGeometry languageMigrationDialogGeometry;

    @XmlElement
    private String selectedSnippetEditorProfileId; // null = use explicit snippet editor colors

    @XmlElementWrapper(name = "snippetEditorProfiles")
    @XmlElement(name = "profile")
    private java.util.List<SnippetEditorProfile> snippetEditorProfiles = new java.util.ArrayList<>();
    
    @XmlElement
    private boolean snippetWordWrap = false; // Word wrap in snippet preview & editor (default: off)
    
    @XmlElement
    private boolean snippetLineNumbers = false; // line-number gutter in snippet editor & manager preview (default: off)

    /**
     * Keyboard shortcut that opens the snippet editor's AI completion list, as a canonical chord
     * ("Shift+Tab", "Ctrl+Space", "Ctrl+Alt+K"). Parsed by SnippetCompletionShortcut, which falls
     * back to its default when a hand-edited value names no usable chord.
     */
    @XmlElement
    private String snippetCompletionShortcut = "Shift+Tab";
    // Keep one pre-booted Monaco editor in reserve after the first snippet editor of the session
    // (see MonacoEditorWarmup); off saves the idle WebKit page's memory at the cost of a boot per open.
    private boolean snippetEditorPrewarmEnabled = true;

    @XmlElement
    private Double snippetManagerPreviewDividerPosition; // Deprecated: the preview moved into the snippet workspace

    @XmlElement
    private Double snippetWorkspaceLibraryDividerPosition; // Library | editor-tabs divider of the snippet workspace

    /** Snippet ids of the workspace's editor tabs when it was last closed (reopened next time). */
    @XmlElementWrapper(name = "snippetWorkspaceOpenTabs")
    @XmlElement(name = "snippetId")
    private java.util.List<String> snippetWorkspaceOpenTabs = new java.util.ArrayList<>();

    @XmlElement
    private String snippetWorkspaceActiveTab; // Snippet id of the workspace's active editor tab at close

    @XmlElement
    private String snippetManagerColumnWidths; // "columnId=width;..." of user-resized snippet table columns

    @XmlElement
    private Integer snippetHistoryMaxSize = 30; // Max number of history entries per snippet (default: 30, max: 99)

    @XmlElement
    private Integer snippetAnalysisHistoryMaxSize = 5; // Stored Full-code analyses kept per snippet (default: 5, 1..20)

    /** Bytes of UTF-8 per stored content field of a Full-code analysis; unset = 1 MiB, 0 = store no script text, max 5 MiB. */
    @XmlElement
    private Long snippetAnalysisMaxStoredContentBytes;

    /** Width of the Full-code-analysis side panel inside the snippet editor; unset = default. */
    @XmlElement
    private Double snippetAnalysisPanelWidth;

    /** Whether the analysis side panel was left open, so an editor with a stored analysis reopens it. */
    @XmlElement
    private Boolean snippetAnalysisPanelVisible;

    /** Whether the snippet editor shows its structure panel (outline, variables, placeholders); unset = no. */
    @XmlElement
    private Boolean snippetStructurePanelVisible;

    /** Width of the snippet editor's structure panel left of the code; unset = default. */
    @XmlElement
    private Double snippetStructurePanelWidth;

    /**
     * Whether a Full-code-analysis apply shows its progress in the "AI processing" column docked at
     * the snippet editor's right edge (unset = yes); {@code false} keeps it at the analysis panel's bottom.
     */
    @XmlElement
    private Boolean snippetAiProgressDockVisible;

    /**
     * The AI profile the user last started a Full code analysis with; preselected in the next "New
     * analysis" chooser. Unset, or an id that no longer exists, falls back to the default profile.
     */
    @XmlElement
    private String snippetAnalysisLastProfileId;

    /** The folder the last code-analysis report was exported to; unset = the chooser's default. */
    @XmlElement
    private String snippetAnalysisExportDirectory;

    /** Whether code-analysis report exports append the full script (default: off). */
    @XmlElement
    private Boolean snippetAnalysisExportIncludeCode;

    // Snippet dialog geometries
    @XmlElement
    private WindowGeometry snippetManagerGeometry;
    
    @XmlElement
    private WindowGeometry snippetEditGeometry;
    
    /** Last window geometry of the ASCII Art Banner dialog. */
    @XmlElement
    private WindowGeometry asciiArtDialogGeometry;

    /** Last preview zoom level of the ASCII Art dialog, in px. */
    @XmlElement
    private double asciiArtPreviewFontSize = 12.0;

    /** Character grid the AI picture is fitted into; the ASCII Art dialog's Size dropdown. */
    @XmlElement
    private AsciiArtPictureSize asciiArtPictureSize = AsciiArtPictureSize.MEDIUM;

    /** Character grid an opened image file is fitted into; the ASCII Art dialog's Image File tab. */
    @XmlElement
    private AsciiArtPictureSize asciiArtImageSize = AsciiArtPictureSize.MEDIUM;

    /** Comment style applied when copying from the ASCII Art dialog; NONE copies the bare picture. */
    @XmlElement
    private AsciiArtCommentStyle asciiArtCopyCommentStyle = AsciiArtCommentStyle.NONE;

    /** Output-code style applied when copying from the ASCII Art dialog; NONE copies the bare picture. */
    @XmlElement
    private AsciiArtPrintStyle asciiArtCopyPrintStyle = AsciiArtPrintStyle.NONE;

    /** Spaces placed before every picture line when copying from the ASCII Art dialog. */
    @XmlElement
    private int asciiArtCopyGap = 1;

    /** Last window geometry of the alternative snippet solutions dialog. */
    @XmlElement
    private WindowGeometry alternativeSnippetSolutionsDialogGeometry;

    /** Last window geometry of the AI change-review (diff) window. */
    @XmlElement
    private WindowGeometry aiDiffDialogGeometry;

    /**
     * Divider between the summary and the diff in the AI change-review window, stored only once the
     * reviewer moved it themselves. While it is unset, the divider follows the summary's own height.
     */
    @XmlElement
    private Double aiDiffDialogSummaryDividerPosition;

    /** Last window geometry of the Generate Workflow Script dialog. */
    @XmlElement
    private WindowGeometry workflowScriptDialogGeometry;

    /** Last window geometry of the snippet editor's "Custom AI improvement" instruction dialog. */
    @XmlElement
    private WindowGeometry customAiImprovementDialogGeometry;

    /** Per-language default "Script-Header" snippet for the Generate Workflow Script dialog. */
    @XmlElementWrapper(name = "workflowHeaderDefaults")
    @XmlElement(name = "headerDefault")
    private java.util.List<WorkflowHeaderDefault> workflowHeaderDefaults = new java.util.ArrayList<>();

    /** Last window geometry of the JobScheduler dialog. */
    @XmlElement
    private WindowGeometry jobSchedulerDialogGeometry;

    /** Last window geometry of the in-app guide viewer ("Anleitung"). */
    @XmlElement
    private WindowGeometry guideViewerGeometry;

    /** Last window geometry of the AI manager dialog ("AI-Manager"). */
    @XmlElement
    private WindowGeometry aiManagerDialogGeometry;

    /** Last window geometry of the saved chats dialog (saved AI and swarm chats). */
    @XmlElement
    private WindowGeometry savedChatsDialogGeometry;

    /** Last window geometry of the session journal manager dialog. */
    @XmlElement
    private WindowGeometry sessionJournalManagerGeometry;

    /** Last window geometry of the session journal viewer dialog. */
    @XmlElement
    private WindowGeometry sessionJournalViewerGeometry;

    @XmlElement
    private WindowGeometry sessionJournalScreenshotEditorGeometry;

    /** Persisted divider position of the session journal viewer's edit split pane. */
    @XmlElement
    private Double sessionJournalViewerEditDividerPosition;

    // Teamwork: shared connection sources (Git or shared file)
    @XmlElementWrapper(name = "teamworkSources")
    @XmlElement(name = "source")
    private java.util.List<TeamworkSourceConfig> teamworkSources;
    
    /** Default check interval in minutes for teamwork source updates (used when adding new source). */
    @XmlElement
    private int teamworkDefaultCheckIntervalMinutes = 15;
    
    /** Default credential for all teamwork connections (ID from credential management). Passwords must not be in teamwork file. */
    @XmlElement
    private String teamworkDefaultCredentialId;
    
    /** Default SSH key for all teamwork connections (ID from SSH key management). Keys must not be in teamwork file. */
    @XmlElement
    private String teamworkDefaultSshKeyId;
    
    /** Default username when using default SSH key for teamwork (optional; otherwise use connection's username from file). */
    @XmlElement
    private String teamworkDefaultUsername;
    
    /** When true, use temporary SSH key flow for teamwork connections that have no credential/key. */
    @XmlElement
    private boolean teamworkUseTemporaryKey;
    
    @XmlEnum
    public enum BackupEncryptionType {
        @XmlEnumValue("PASSWORD") PASSWORD,
        @XmlEnumValue("GPG") GPG
    }

    /** Schedule of the automatic backup; the order matters: a smaller ordinal is the stricter policy value. */
    @XmlEnum
    public enum AutoBackupInterval {
        @XmlEnumValue("OFF") OFF,
        @XmlEnumValue("DAILY") DAILY,
        @XmlEnumValue("WEEKLY") WEEKLY,
        @XmlEnumValue("MONTHLY") MONTHLY;

        /** The TOML / command-line spelling: {@code off}, {@code daily}, {@code weekly}, {@code monthly}. */
        public String id() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }

        /** Parses {@link #id()} case-insensitively; null for anything else. */
        public static AutoBackupInterval parseId(String value) {
            if (value == null) {
                return null;
            }
            for (AutoBackupInterval interval : values()) {
                if (interval.id().equalsIgnoreCase(value.trim())) {
                    return interval;
                }
            }
            return null;
        }
    }
    
    public GlobalSettings() {}

    /**
     * Settings for a first installation — the state korTTY starts from when no
     * {@code global-settings.xml} exists yet.
     *
     * <p>Deliberately separate from the constructor, because the constructor is also the
     * deserialization target for an existing settings file: a field the file does not carry keeps
     * its initializer value there, so turning a default "on" in the initializer would silently flip
     * the setting for everyone who updates from a version that predates it. Defaults that should
     * only greet new installations belong here.</p>
     */
    public static GlobalSettings forFreshInstall() {
        GlobalSettings settings = new GlobalSettings();
        settings.setAppDesign(AppDesign.ATLANTAFX_PRIMER_DARK);
        // Fresh installs adapt the UI font size to the display; an existing installation keeps
        // whatever it had (which, for files written before this setting existed, is off).
        settings.setUiFontScaleAuto(true);
        return settings;
    }

    public String getLogDirectoryPath() {
        return logDirectoryPath;
    }

    public void setLogDirectoryPath(String logDirectoryPath) {
        String normalized = logDirectoryPath != null ? logDirectoryPath.trim() : "";
        this.logDirectoryPath = normalized.isBlank() ? null : normalized;
    }

    public int getLogRetentionDays() {
        if (logRetentionDays == null) {
            return DEFAULT_LOG_RETENTION_DAYS;
        }
        return Math.max(0, Math.min(logRetentionDays, MAX_LOG_RETENTION_DAYS));
    }

    public void setLogRetentionDays(Integer logRetentionDays) {
        if (logRetentionDays == null) {
            this.logRetentionDays = DEFAULT_LOG_RETENTION_DAYS;
        } else {
            this.logRetentionDays = Math.max(0, Math.min(logRetentionDays, MAX_LOG_RETENTION_DAYS));
        }
    }

    public boolean isUpdateChecksEnabled() {
        return updateChecksEnabled;
    }

    public void setUpdateChecksEnabled(boolean updateChecksEnabled) {
        this.updateChecksEnabled = updateChecksEnabled;
    }

    public boolean isTelemetryEnabled() {
        return telemetryEnabled;
    }

    public void setTelemetryEnabled(boolean telemetryEnabled) {
        this.telemetryEnabled = telemetryEnabled;
    }

    public int getTelemetryConsentVersion() {
        return telemetryConsentVersion != null ? Math.max(0, telemetryConsentVersion) : 0;
    }

    public void setTelemetryConsentVersion(Integer telemetryConsentVersion) {
        this.telemetryConsentVersion = telemetryConsentVersion != null ? Math.max(0, telemetryConsentVersion) : 0;
    }

    public String getTelemetryConsentDate() {
        return telemetryConsentDate;
    }

    public void setTelemetryConsentDate(String telemetryConsentDate) {
        this.telemetryConsentDate = telemetryConsentDate != null && !telemetryConsentDate.isBlank()
            ? telemetryConsentDate
            : null;
    }

    public int getUpdateCheckIntervalDays() {
        if (updateCheckIntervalDays == null) {
            return DEFAULT_UPDATE_CHECK_INTERVAL_DAYS;
        }
        return Math.max(
            MIN_UPDATE_CHECK_INTERVAL_DAYS,
            Math.min(updateCheckIntervalDays, MAX_UPDATE_CHECK_INTERVAL_DAYS)
        );
    }

    public void setUpdateCheckIntervalDays(Integer updateCheckIntervalDays) {
        if (updateCheckIntervalDays == null) {
            this.updateCheckIntervalDays = DEFAULT_UPDATE_CHECK_INTERVAL_DAYS;
            return;
        }
        this.updateCheckIntervalDays = Math.max(
            MIN_UPDATE_CHECK_INTERVAL_DAYS,
            Math.min(updateCheckIntervalDays, MAX_UPDATE_CHECK_INTERVAL_DAYS)
        );
    }

    public long getLastSuccessfulUpdateCheckMillis() {
        return lastSuccessfulUpdateCheckMillis != null ? Math.max(0L, lastSuccessfulUpdateCheckMillis) : 0L;
    }

    public void setLastSuccessfulUpdateCheckMillis(Long lastSuccessfulUpdateCheckMillis) {
        this.lastSuccessfulUpdateCheckMillis = lastSuccessfulUpdateCheckMillis != null
            ? Math.max(0L, lastSuccessfulUpdateCheckMillis)
            : null;
    }

    public String getIgnoredUpdateVersion() {
        return ignoredUpdateVersion;
    }

    public void setIgnoredUpdateVersion(String ignoredUpdateVersion) {
        this.ignoredUpdateVersion = trimToNull(ignoredUpdateVersion);
    }

    public String getSnoozedUpdateVersion() {
        return snoozedUpdateVersion;
    }

    public void setSnoozedUpdateVersion(String snoozedUpdateVersion) {
        this.snoozedUpdateVersion = trimToNull(snoozedUpdateVersion);
    }

    public String getUpdateSnoozedUntilLocalDate() {
        return updateSnoozedUntilLocalDate;
    }

    public void setUpdateSnoozedUntilLocalDate(String updateSnoozedUntilLocalDate) {
        this.updateSnoozedUntilLocalDate = trimToNull(updateSnoozedUntilLocalDate);
    }

    public String getLastAutomaticUpdatePromptVersion() {
        return lastAutomaticUpdatePromptVersion;
    }

    public void setLastAutomaticUpdatePromptVersion(String lastAutomaticUpdatePromptVersion) {
        this.lastAutomaticUpdatePromptVersion = trimToNull(lastAutomaticUpdatePromptVersion);
    }

    public String getLastAutomaticUpdatePromptLocalDate() {
        return lastAutomaticUpdatePromptLocalDate;
    }

    public void setLastAutomaticUpdatePromptLocalDate(String lastAutomaticUpdatePromptLocalDate) {
        this.lastAutomaticUpdatePromptLocalDate = trimToNull(lastAutomaticUpdatePromptLocalDate);
    }
    
    public int getMaxBackupCount() {
        return maxBackupCount;
    }
    
    public void setMaxBackupCount(int maxBackupCount) {
        this.maxBackupCount = maxBackupCount;
    }
    
    public String getLastBackupPath() {
        return lastBackupPath;
    }
    
    public void setLastBackupPath(String lastBackupPath) {
        this.lastBackupPath = lastBackupPath;
    }
    
    public long getLastBackupTime() {
        return lastBackupTime;
    }
    
    public void setLastBackupTime(long lastBackupTime) {
        this.lastBackupTime = lastBackupTime;
    }
    
    public BackupEncryptionType getBackupEncryptionType() {
        return backupEncryptionType;
    }
    
    public void setBackupEncryptionType(BackupEncryptionType backupEncryptionType) {
        this.backupEncryptionType = backupEncryptionType;
    }

    public AutoBackupInterval getAutoBackupInterval() {
        return autoBackupInterval != null ? autoBackupInterval : AutoBackupInterval.WEEKLY;
    }

    public void setAutoBackupInterval(AutoBackupInterval autoBackupInterval) {
        this.autoBackupInterval = autoBackupInterval != null ? autoBackupInterval : AutoBackupInterval.WEEKLY;
    }

    public String getAutoBackupDirectory() {
        return autoBackupDirectory;
    }

    public void setAutoBackupDirectory(String autoBackupDirectory) {
        this.autoBackupDirectory = autoBackupDirectory == null || autoBackupDirectory.isBlank()
            ? null : autoBackupDirectory.trim();
    }

    public long getLastAutoBackupAt() {
        return lastAutoBackupAt;
    }

    public void setLastAutoBackupAt(long lastAutoBackupAt) {
        this.lastAutoBackupAt = lastAutoBackupAt;
    }
    
    public String getBackupCredentialId() {
        return backupCredentialId;
    }
    
    public void setBackupCredentialId(String backupCredentialId) {
        this.backupCredentialId = backupCredentialId;
    }
    
    public String getBackupGpgKeyId() {
        return backupGpgKeyId;
    }
    
    public void setBackupGpgKeyId(String backupGpgKeyId) {
        this.backupGpgKeyId = backupGpgKeyId;
    }
    
    public boolean isRememberWindowGeometry() {
        return rememberWindowGeometry;
    }

    public int getToolbarIconSize() {
        return toolbarIconSize >= MIN_TOOLBAR_ICON_SIZE && toolbarIconSize <= MAX_TOOLBAR_ICON_SIZE
            ? toolbarIconSize : DEFAULT_TOOLBAR_ICON_SIZE;
    }

    public void setToolbarIconSize(int size) {
        toolbarIconSize = Math.max(MIN_TOOLBAR_ICON_SIZE, Math.min(MAX_TOOLBAR_ICON_SIZE, size));
    }

    public void setRememberWindowGeometry(boolean rememberWindowGeometry) {
        this.rememberWindowGeometry = rememberWindowGeometry;
    }

    /** Terminal background transparency in percent (0 = opaque, 100 = fully transparent). */
    public int getTerminalBackgroundTransparency() {
        return terminalBackgroundTransparency;
    }

    public void setTerminalBackgroundTransparency(int terminalBackgroundTransparency) {
        this.terminalBackgroundTransparency = Math.max(0, Math.min(100, terminalBackgroundTransparency));
    }
    
    public boolean isUseFixedWindowGeometry() {
        return useFixedWindowGeometry;
    }
    
    public void setUseFixedWindowGeometry(boolean useFixedWindowGeometry) {
        this.useFixedWindowGeometry = useFixedWindowGeometry;
    }
    
    public WindowGeometry getFixedWindowGeometry() {
        return fixedWindowGeometry;
    }
    
    public void setFixedWindowGeometry(WindowGeometry fixedWindowGeometry) {
        this.fixedWindowGeometry = fixedWindowGeometry;
    }
    
    public WindowGeometry getLastWindowGeometry() {
        return lastWindowGeometry;
    }
    
    public void setLastWindowGeometry(WindowGeometry lastWindowGeometry) {
        this.lastWindowGeometry = lastWindowGeometry;
    }

    public WindowGeometry getWindowGeometry(String key) {
        if (key == null || key.isBlank() || windowGeometries == null) {
            return null;
        }
        return windowGeometries.stream()
            .filter(entry -> entry != null && key.equals(entry.getKey()))
            .map(NamedWindowGeometry::getGeometry)
            .filter(java.util.Objects::nonNull)
            .findFirst()
            .orElse(null);
    }

    public void setWindowGeometry(String key, WindowGeometry geometry) {
        if (key == null || key.isBlank()) {
            return;
        }
        if (windowGeometries == null) {
            windowGeometries = new java.util.ArrayList<>();
        }
        windowGeometries.removeIf(entry -> entry == null || key.equals(entry.getKey()));
        if (geometry != null) {
            windowGeometries.add(new NamedWindowGeometry(key, geometry));
        }
    }

    public java.util.List<NamedWindowGeometry> getWindowGeometries() {
        if (windowGeometries == null) {
            windowGeometries = new java.util.ArrayList<>();
        }
        return windowGeometries;
    }
    
    public boolean isRememberDashboardState() {
        return rememberDashboardState;
    }
    
    public void setRememberDashboardState(boolean rememberDashboardState) {
        this.rememberDashboardState = rememberDashboardState;
    }
    
    public boolean isDashboardVisible() {
        return dashboardVisible;
    }
    
    public void setDashboardVisible(boolean dashboardVisible) {
        this.dashboardVisible = dashboardVisible;
    }

    public boolean isShowMenuBar() {
        return showMenuBar;
    }

    public void setShowMenuBar(boolean showMenuBar) {
        this.showMenuBar = showMenuBar;
    }

    public boolean isOpenToolWindowsAsTabs() {
        return openToolWindowsAsTabs;
    }

    public void setOpenToolWindowsAsTabs(boolean openToolWindowsAsTabs) {
        this.openToolWindowsAsTabs = openToolWindowsAsTabs;
    }

    public boolean isTabGroupingEnabled() {
        return tabGroupingEnabled;
    }

    public void setTabGroupingEnabled(boolean enabled) {
        tabGroupingEnabled = enabled;
    }

    /** Whether the terminal of a connection with a tab color is framed in that color (Window settings). */
    public boolean isConnectionColorBorderEnabled() {
        return connectionColorBorderEnabled;
    }

    public void setConnectionColorBorderEnabled(boolean connectionColorBorderEnabled) {
        this.connectionColorBorderEnabled = connectionColorBorderEnabled;
    }

    /** Whether the split pane the keyboard is in is framed by the focus ring (Window settings). */
    public boolean isSplitPaneFocusRingEnabled() {
        return splitPaneFocusRingEnabled;
    }

    public void setSplitPaneFocusRingEnabled(boolean splitPaneFocusRingEnabled) {
        this.splitPaneFocusRingEnabled = splitPaneFocusRingEnabled;
    }

    /**
     * The tab colors of connection groups, as a copy: {@code #RRGGBB} by group path
     * ({@code Work/Production}). Groups without a color are absent, and so are stored entries
     * without a group or with a value that is not a hex color (a hand-edited file).
     */
    public java.util.Map<String, String> getConnectionGroupColors() {
        java.util.Map<String, String> colors = new java.util.LinkedHashMap<>();
        if (connectionGroupColors != null) {
            for (ConnectionGroupColor entry : connectionGroupColors) {
                if (entry != null) {
                    colors.putIfAbsent(entry.getPath(), entry.getColor());
                }
            }
        }
        return de.kortty.core.ConnectionGroupColors.copyOf(colors);
    }

    /**
     * Gives the groups the colors {@code colors} names ({@code #RRGGBB} by group path) and removes
     * the colors of all other groups. Entries without a group or with a value that is not a hex color
     * are ignored.
     */
    public void setConnectionGroupColors(java.util.Map<String, String> colors) {
        java.util.Map<String, String> valid = de.kortty.core.ConnectionGroupColors.copyOf(colors);
        if (valid.isEmpty()) {
            connectionGroupColors = null;
            return;
        }
        java.util.List<ConnectionGroupColor> entries = new java.util.ArrayList<>();
        valid.forEach((path, color) -> entries.add(new ConnectionGroupColor(path, color)));
        connectionGroupColors = entries;
    }

    /**
     * The tab color the group {@code groupPath} has of its own, as {@code #RRGGBB}, or {@code null};
     * a color the group takes from a group above it does not count here.
     */
    /** The isolation level of Settings → Security → Session isolation; never null. */
    public de.kortty.isolation.IsolationLevel getConnectionIsolationDefault() {
        return de.kortty.isolation.IsolationLevel.fromId(connectionIsolationDefault);
    }

    /** @param level the level to store; null stores the default (none) */
    public void setConnectionIsolationDefault(de.kortty.isolation.IsolationLevel level) {
        this.connectionIsolationDefault = (level != null ? level : de.kortty.isolation.IsolationLevel.DEFAULT).id();
    }

    /** The isolation levels of folders by path, as a copy; folders without one are absent. */
    public java.util.Map<String, de.kortty.isolation.IsolationLevel> getConnectionGroupIsolation() {
        java.util.Map<String, de.kortty.isolation.IsolationLevel> levels = new java.util.LinkedHashMap<>();
        if (connectionGroupIsolation != null) {
            for (ConnectionGroupIsolationEntry entry : connectionGroupIsolation) {
                if (entry != null) {
                    levels.putIfAbsent(entry.getPath(), de.kortty.isolation.IsolationLevel.parseId(entry.getLevel()));
                }
            }
        }
        return de.kortty.isolation.ConnectionGroupIsolation.copyOf(levels);
    }

    /** Gives the folders the levels {@code levels} names and removes the levels of all other folders. */
    public void setConnectionGroupIsolation(java.util.Map<String, de.kortty.isolation.IsolationLevel> levels) {
        java.util.Map<String, de.kortty.isolation.IsolationLevel> valid =
            de.kortty.isolation.ConnectionGroupIsolation.copyOf(levels);
        if (valid.isEmpty()) {
            connectionGroupIsolation = null;
            return;
        }
        java.util.List<ConnectionGroupIsolationEntry> entries = new java.util.ArrayList<>();
        valid.forEach((path, level) -> entries.add(new ConnectionGroupIsolationEntry(path, level.id())));
        connectionGroupIsolation = entries;
    }

    /** The isolation level folder {@code groupPath} sets itself, or null; one taken from above does not count. */
    public de.kortty.isolation.IsolationLevel getConnectionGroupIsolationLevel(String groupPath) {
        String key = de.kortty.isolation.ConnectionGroupIsolation.key(groupPath);
        return key != null ? getConnectionGroupIsolation().get(key) : null;
    }

    public String getConnectionGroupColor(String groupPath) {
        String key = de.kortty.core.ConnectionGroupColors.key(groupPath);
        return key != null ? getConnectionGroupColors().get(key) : null;
    }

    /**
     * Sets or, with {@code null} or a value that is not a hex color, removes the tab color of the
     * group {@code groupPath}. A blank path (no group) is ignored.
     */
    public void setConnectionGroupColor(String groupPath, String color) {
        String key = de.kortty.core.ConnectionGroupColors.key(groupPath);
        if (key == null) {
            return;
        }
        java.util.Map<String, String> colors = getConnectionGroupColors();
        String hex = de.kortty.core.ConnectionColorSupport.normalizeHex(color);
        if (hex != null) {
            colors.put(key, hex);
        } else {
            colors.remove(key);
        }
        setConnectionGroupColors(colors);
    }

    /** Whether a terminal tab shows the title the program in it sets (OSC 0/2) in place of the connection's name (Window settings). */
    public boolean isTabTitleFromShellEnabled() {
        return tabTitleFromShellEnabled;
    }

    public void setTabTitleFromShellEnabled(boolean tabTitleFromShellEnabled) {
        this.tabTitleFromShellEnabled = tabTitleFromShellEnabled;
    }

    /** Whether Ctrl+Tab switches tabs in the order they were last used rather than by position (Window settings). */
    public boolean isTabSwitchMostRecentFirst() {
        return tabSwitchMostRecentFirst;
    }

    public void setTabSwitchMostRecentFirst(boolean tabSwitchMostRecentFirst) {
        this.tabSwitchMostRecentFirst = tabSwitchMostRecentFirst;
    }

    public boolean isShowTerminalContextMenuShortcuts() {
        return showTerminalContextMenuShortcuts;
    }

    public void setShowTerminalContextMenuShortcuts(boolean showTerminalContextMenuShortcuts) {
        this.showTerminalContextMenuShortcuts = showTerminalContextMenuShortcuts;
    }

    public boolean isShowMacMenuShortcuts() {
        return showMacMenuShortcuts;
    }

    public void setShowMacMenuShortcuts(boolean showMacMenuShortcuts) {
        this.showMacMenuShortcuts = showMacMenuShortcuts;
    }

    /**
     * The user's shortcut overrides as stored, {@code actionId=chord} or {@code actionId=none}
     * (never null). Read them through {@code KeymapOverrides.parse}.
     */
    public java.util.List<String> getKeyBindingOverrides() {
        if (keyBindingOverrides == null) {
            keyBindingOverrides = new java.util.ArrayList<>();
        }
        return keyBindingOverrides;
    }

    public void setKeyBindingOverrides(java.util.List<String> keyBindingOverrides) {
        this.keyBindingOverrides = keyBindingOverrides != null
            ? new java.util.ArrayList<>(keyBindingOverrides)
            : new java.util.ArrayList<>();
    }

    public boolean isJobSchedulerMenuStatusEnabled() {
        return jobSchedulerMenuStatusEnabled;
    }

    public void setJobSchedulerMenuStatusEnabled(boolean jobSchedulerMenuStatusEnabled) {
        this.jobSchedulerMenuStatusEnabled = jobSchedulerMenuStatusEnabled;
    }

    public boolean isJobSchedulerDependencyDiagramHorizontal() {
        return jobSchedulerDependencyDiagramHorizontal;
    }

    public void setJobSchedulerDependencyDiagramHorizontal(boolean jobSchedulerDependencyDiagramHorizontal) {
        this.jobSchedulerDependencyDiagramHorizontal = jobSchedulerDependencyDiagramHorizontal;
    }

    public String getJobSchedulerDependencyDiagramColorMode() {
        return jobSchedulerDependencyDiagramColorMode != null ? jobSchedulerDependencyDiagramColorMode : "auto";
    }

    public void setJobSchedulerDependencyDiagramColorMode(String jobSchedulerDependencyDiagramColorMode) {
        this.jobSchedulerDependencyDiagramColorMode = jobSchedulerDependencyDiagramColorMode;
    }

    public boolean isPreventSystemSleep() {
        return preventSystemSleep;
    }

    public void setPreventSystemSleep(boolean preventSystemSleep) {
        this.preventSystemSleep = preventSystemSleep;
    }

    public int getJobSchedulerJournalRetentionDays() {
        if (jobSchedulerJournalRetentionDays == null) {
            return DEFAULT_JOB_SCHEDULER_JOURNAL_RETENTION_DAYS;
        }
        return Math.max(
            0,
            Math.min(jobSchedulerJournalRetentionDays, MAX_JOB_SCHEDULER_JOURNAL_RETENTION_DAYS)
        );
    }

    public void setJobSchedulerJournalRetentionDays(Integer jobSchedulerJournalRetentionDays) {
        if (jobSchedulerJournalRetentionDays == null) {
            this.jobSchedulerJournalRetentionDays = DEFAULT_JOB_SCHEDULER_JOURNAL_RETENTION_DAYS;
        } else {
            this.jobSchedulerJournalRetentionDays = Math.max(
                0,
                Math.min(jobSchedulerJournalRetentionDays, MAX_JOB_SCHEDULER_JOURNAL_RETENTION_DAYS)
            );
        }
    }

    public double getJobSchedulerJournalDetailDividerPosition() {
        if (jobSchedulerJournalDetailDividerPosition == null
            || jobSchedulerJournalDetailDividerPosition <= 0.0
            || jobSchedulerJournalDetailDividerPosition >= 1.0) {
            return 0.72;
        }
        return jobSchedulerJournalDetailDividerPosition;
    }

    public void setJobSchedulerJournalDetailDividerPosition(Double jobSchedulerJournalDetailDividerPosition) {
        if (jobSchedulerJournalDetailDividerPosition == null) {
            this.jobSchedulerJournalDetailDividerPosition = null;
            return;
        }
        this.jobSchedulerJournalDetailDividerPosition = Math.max(0.2, Math.min(0.9, jobSchedulerJournalDetailDividerPosition));
    }

    public String getJobSchedulerRsyncBinaryPath() {
        return jobSchedulerRsyncBinaryPath;
    }

    public void setJobSchedulerRsyncBinaryPath(String jobSchedulerRsyncBinaryPath) {
        String trimmed = jobSchedulerRsyncBinaryPath != null ? jobSchedulerRsyncBinaryPath.trim() : "";
        this.jobSchedulerRsyncBinaryPath = trimmed.isEmpty() ? null : trimmed;
    }
    
    public double getDashboardDividerPosition() {
        return dashboardDividerPosition;
    }
    
    public void setDashboardDividerPosition(double dashboardDividerPosition) {
        this.dashboardDividerPosition = dashboardDividerPosition;
    }
    
    public boolean isShowTerminalScrollbar() {
        return showTerminalScrollbar;
    }
    
    public void setShowTerminalScrollbar(boolean showTerminalScrollbar) {
        this.showTerminalScrollbar = showTerminalScrollbar;
    }

    public boolean isHideTerminalScrollbarsInFullscreen() {
        return hideTerminalScrollbarsInFullscreen;
    }

    public void setHideTerminalScrollbarsInFullscreen(boolean hideTerminalScrollbarsInFullscreen) {
        this.hideTerminalScrollbarsInFullscreen = hideTerminalScrollbarsInFullscreen;
    }
    
    public boolean isCommandTimestampsEnabled() {
        return commandTimestampsEnabled;
    }
    
    public void setCommandTimestampsEnabled(boolean commandTimestampsEnabled) {
        this.commandTimestampsEnabled = commandTimestampsEnabled;
    }

    public boolean isTerminalRecordingEnabled() {
        return terminalRecordingEnabled;
    }

    public void setTerminalRecordingEnabled(boolean terminalRecordingEnabled) {
        this.terminalRecordingEnabled = terminalRecordingEnabled;
    }

    public String getTerminalRecordingStoragePath() {
        return terminalRecordingStoragePath;
    }

    public void setTerminalRecordingStoragePath(String terminalRecordingStoragePath) {
        String trimmed = terminalRecordingStoragePath != null ? terminalRecordingStoragePath.trim() : "";
        this.terminalRecordingStoragePath = trimmed.isEmpty() ? null : trimmed;
    }

    public TerminalRecordingFormat getTerminalRecordingFormat() {
        return terminalRecordingFormat != null
            ? terminalRecordingFormat
            : TerminalRecordingFormat.KORTTY_REPLAY;
    }

    public void setTerminalRecordingFormat(TerminalRecordingFormat terminalRecordingFormat) {
        this.terminalRecordingFormat = terminalRecordingFormat != null
            ? terminalRecordingFormat
            : TerminalRecordingFormat.KORTTY_REPLAY;
    }

    public TerminalRecordingScope getTerminalRecordingDefaultScope() {
        return terminalRecordingDefaultScope != null
            ? terminalRecordingDefaultScope
            : TerminalRecordingScope.ACTIVE_SPLIT;
    }

    public void setTerminalRecordingDefaultScope(TerminalRecordingScope terminalRecordingDefaultScope) {
        this.terminalRecordingDefaultScope = terminalRecordingDefaultScope != null
            ? terminalRecordingDefaultScope
            : TerminalRecordingScope.ACTIVE_SPLIT;
    }

    public boolean isTerminalRecordingAutoPauseEnabled() {
        return terminalRecordingAutoPauseEnabled;
    }

    public void setTerminalRecordingAutoPauseEnabled(boolean terminalRecordingAutoPauseEnabled) {
        this.terminalRecordingAutoPauseEnabled = terminalRecordingAutoPauseEnabled;
    }

    public int getTerminalRecordingIdlePauseSeconds() {
        if (terminalRecordingIdlePauseSeconds == null) {
            return 20;
        }
        return Math.max(1, Math.min(terminalRecordingIdlePauseSeconds, 3600));
    }

    public void setTerminalRecordingIdlePauseSeconds(Integer terminalRecordingIdlePauseSeconds) {
        if (terminalRecordingIdlePauseSeconds == null) {
            this.terminalRecordingIdlePauseSeconds = 20;
        } else {
            this.terminalRecordingIdlePauseSeconds = Math.max(1, Math.min(terminalRecordingIdlePauseSeconds, 3600));
        }
    }

    public String getTerminalRecordingFfmpegPath() {
        return terminalRecordingFfmpegPath;
    }

    public void setTerminalRecordingFfmpegPath(String terminalRecordingFfmpegPath) {
        String trimmed = terminalRecordingFfmpegPath != null ? terminalRecordingFfmpegPath.trim() : "";
        this.terminalRecordingFfmpegPath = trimmed.isEmpty() ? null : trimmed;
    }

    public boolean isTerminalRecordingSkipPauses() {
        return terminalRecordingSkipPauses;
    }

    public void setTerminalRecordingSkipPauses(boolean skip) {
        terminalRecordingSkipPauses = skip;
    }

    public boolean isTerminalRecordingCaptureColorsEnabled() {
        return terminalRecordingCaptureColorsEnabled;
    }

    public void setTerminalRecordingCaptureColorsEnabled(boolean terminalRecordingCaptureColorsEnabled) {
        this.terminalRecordingCaptureColorsEnabled = terminalRecordingCaptureColorsEnabled;
    }

    public boolean isCodingAgentDetectionEnabled() {
        return codingAgentDetectionEnabled;
    }

    public void setCodingAgentDetectionEnabled(boolean codingAgentDetectionEnabled) {
        this.codingAgentDetectionEnabled = codingAgentDetectionEnabled;
    }

    public boolean isCodingAgentNotificationsEnabled() {
        return codingAgentNotificationsEnabled;
    }

    public void setCodingAgentNotificationsEnabled(boolean enabled) {
        this.codingAgentNotificationsEnabled = enabled;
    }

    public boolean isCodingAgentAppBadgeEnabled() {
        return codingAgentAppBadgeEnabled;
    }

    public void setCodingAgentAppBadgeEnabled(boolean enabled) {
        this.codingAgentAppBadgeEnabled = enabled;
    }

    /**
     * Whether the local control API may listen. The only default-off switch in this group: it hands a
     * local program the ability to read and type into every open pane, so it is opted into, never out
     * of.
     */
    public boolean isControlApiEnabled() {
        return controlApiEnabled;
    }

    public void setControlApiEnabled(boolean controlApiEnabled) {
        this.controlApiEnabled = controlApiEnabled;
    }

    /** Whether MCP clients are served (default off); the control API has to be on as well. */
    public boolean isMcpServerEnabled() {
        return mcpServerEnabled;
    }

    public void setMcpServerEnabled(boolean mcpServerEnabled) {
        this.mcpServerEnabled = mcpServerEnabled;
    }

    /** Whether MCP clients may use the pane write verbs (default off: the MCP surface is read-only). */
    public boolean isMcpWriteToolsEnabled() {
        return mcpWriteToolsEnabled;
    }

    public void setMcpWriteToolsEnabled(boolean mcpWriteToolsEnabled) {
        this.mcpWriteToolsEnabled = mcpWriteToolsEnabled;
    }

    /**
     * Allowed range and default for the docked Coding Agents panel width; aliases of
     * {@link de.kortty.codingagent.CodingAgentPanelDefaults} so the dock manager, the settings
     * model and the panel agree on one source of truth.
     */
    public static final double CODING_AGENT_PANEL_MIN_WIDTH = de.kortty.codingagent.CodingAgentPanelDefaults.MIN_WIDTH;
    public static final double CODING_AGENT_PANEL_MAX_WIDTH = de.kortty.codingagent.CodingAgentPanelDefaults.MAX_WIDTH;
    public static final double CODING_AGENT_PANEL_DEFAULT_WIDTH =
        de.kortty.codingagent.CodingAgentPanelDefaults.DEFAULT_WIDTH;

    /** Coding Agents panel placement: "HIDDEN" (default), "LEFT" or "RIGHT". */
    public String getCodingAgentPanelPlacement() {
        return codingAgentPanelPlacement != null ? codingAgentPanelPlacement : "HIDDEN";
    }

    public void setCodingAgentPanelPlacement(String placement) {
        this.codingAgentPanelPlacement = placement;
    }

    public boolean isCodingAgentPanelAutoVisibility() {
        return codingAgentPanelAutoVisibility;
    }

    public void setCodingAgentPanelAutoVisibility(boolean enabled) {
        codingAgentPanelAutoVisibility = enabled;
    }

    public String getCodingAgentPanelSide() {
        String side = codingAgentPanelSide != null ? codingAgentPanelSide : getCodingAgentPanelPlacement();
        return "LEFT".equalsIgnoreCase(side.trim()) ? "LEFT" : "RIGHT";
    }

    public void setCodingAgentPanelSide(String side) {
        codingAgentPanelSide = side;
    }

    /** Docked Coding Agents panel width, clamped to the allowed range. */
    public double getCodingAgentPanelWidth() {
        double value = codingAgentPanelWidth != null ? codingAgentPanelWidth : CODING_AGENT_PANEL_DEFAULT_WIDTH;
        if (Double.isNaN(value)) {
            value = CODING_AGENT_PANEL_DEFAULT_WIDTH;
        }
        return Math.max(CODING_AGENT_PANEL_MIN_WIDTH, Math.min(value, CODING_AGENT_PANEL_MAX_WIDTH));
    }

    public void setCodingAgentPanelWidth(double width) {
        double value = Double.isNaN(width) ? CODING_AGENT_PANEL_DEFAULT_WIDTH : width;
        this.codingAgentPanelWidth = Math.max(CODING_AGENT_PANEL_MIN_WIDTH,
            Math.min(value, CODING_AGENT_PANEL_MAX_WIDTH));
    }

    public String getSessionJournalStoragePath() {
        return sessionJournalStoragePath;
    }

    public void setSessionJournalStoragePath(String sessionJournalStoragePath) {
        String trimmed = sessionJournalStoragePath != null ? sessionJournalStoragePath.trim() : "";
        this.sessionJournalStoragePath = trimmed.isEmpty() ? null : trimmed;
    }

    public String getSessionJournalAiProfileId() {
        return sessionJournalAiProfileId;
    }

    public void setSessionJournalAiProfileId(String sessionJournalAiProfileId) {
        String trimmed = sessionJournalAiProfileId != null ? sessionJournalAiProfileId.trim() : "";
        this.sessionJournalAiProfileId = trimmed.isEmpty() ? null : trimmed;
    }

    public String getAutomationJournalAiProfileId() {
        return automationJournalAiProfileId;
    }

    public void setAutomationJournalAiProfileId(String automationJournalAiProfileId) {
        String trimmed = automationJournalAiProfileId != null ? automationJournalAiProfileId.trim() : "";
        this.automationJournalAiProfileId = trimmed.isEmpty() ? null : trimmed;
    }

    public AutomationJournalConfig getSwarmSessionJournal() {
        if (swarmSessionJournal == null) {
            swarmSessionJournal = new AutomationJournalConfig();
        }
        return swarmSessionJournal;
    }

    public void setSwarmSessionJournal(AutomationJournalConfig swarmSessionJournal) {
        this.swarmSessionJournal = swarmSessionJournal;
    }

    public boolean isSessionJournalClickableLinks() {
        return sessionJournalClickableLinks;
    }

    public void setSessionJournalClickableLinks(boolean sessionJournalClickableLinks) {
        this.sessionJournalClickableLinks = sessionJournalClickableLinks;
    }

    public boolean isSessionJournalAiSummariesEnabled() {
        return sessionJournalAiSummariesEnabled;
    }

    public void setSessionJournalAiSummariesEnabled(boolean sessionJournalAiSummariesEnabled) {
        this.sessionJournalAiSummariesEnabled = sessionJournalAiSummariesEnabled;
    }

    public int getSessionJournalSummarizeIntervalMinutes() {
        if (sessionJournalSummarizeIntervalMinutes == null) {
            return 5;
        }
        return Math.max(1, Math.min(sessionJournalSummarizeIntervalMinutes, 240));
    }

    public void setSessionJournalSummarizeIntervalMinutes(Integer sessionJournalSummarizeIntervalMinutes) {
        if (sessionJournalSummarizeIntervalMinutes == null) {
            this.sessionJournalSummarizeIntervalMinutes = 5;
        } else {
            this.sessionJournalSummarizeIntervalMinutes = Math.max(1, Math.min(sessionJournalSummarizeIntervalMinutes, 240));
        }
    }

    public SessionJournalLogFormat getSessionJournalLogFormat() {
        return sessionJournalLogFormat != null ? sessionJournalLogFormat : SessionJournalLogFormat.DEFAULT;
    }

    public void setSessionJournalLogFormat(SessionJournalLogFormat sessionJournalLogFormat) {
        this.sessionJournalLogFormat = sessionJournalLogFormat != null ? sessionJournalLogFormat : SessionJournalLogFormat.DEFAULT;
    }

    /** Max terminal lines per AI evaluation window; 0 = fill the model context using the token budget. */
    public int getSessionJournalAiMaxLines() {
        if (sessionJournalAiMaxLines == null) {
            return 100;
        }
        return Math.max(0, sessionJournalAiMaxLines);
    }

    public void setSessionJournalAiMaxLines(Integer sessionJournalAiMaxLines) {
        this.sessionJournalAiMaxLines = sessionJournalAiMaxLines == null ? 100 : Math.max(0, sessionJournalAiMaxLines);
    }

    public int getSessionJournalAiTokenBudget() {
        if (sessionJournalAiTokenBudget == null) {
            return 130_000;
        }
        return Math.max(1_000, sessionJournalAiTokenBudget);
    }

    public void setSessionJournalAiTokenBudget(Integer sessionJournalAiTokenBudget) {
        this.sessionJournalAiTokenBudget = sessionJournalAiTokenBudget == null
            ? 130_000
            : Math.max(1_000, sessionJournalAiTokenBudget);
    }

    public boolean isSessionJournalAiChunkingEnabled() {
        return sessionJournalAiChunkingEnabled;
    }

    public void setSessionJournalAiChunkingEnabled(boolean sessionJournalAiChunkingEnabled) {
        this.sessionJournalAiChunkingEnabled = sessionJournalAiChunkingEnabled;
    }

    public boolean isSessionJournalAiTitleEnabled() {
        return sessionJournalAiTitleEnabled;
    }

    public void setSessionJournalAiTitleEnabled(boolean sessionJournalAiTitleEnabled) {
        this.sessionJournalAiTitleEnabled = sessionJournalAiTitleEnabled;
    }

    public boolean isSessionJournalSemanticSearchEnabled() {
        return sessionJournalSemanticSearchEnabled;
    }

    public void setSessionJournalSemanticSearchEnabled(boolean sessionJournalSemanticSearchEnabled) {
        this.sessionJournalSemanticSearchEnabled = sessionJournalSemanticSearchEnabled;
    }

    /** Gates only the automatic analysis on capture; the context-menu run is a deliberate action. */
    public boolean isSessionJournalAiScreenshotAnalysisEnabled() {
        return sessionJournalAiScreenshotAnalysisEnabled;
    }

    public void setSessionJournalAiScreenshotAnalysisEnabled(boolean sessionJournalAiScreenshotAnalysisEnabled) {
        this.sessionJournalAiScreenshotAnalysisEnabled = sessionJournalAiScreenshotAnalysisEnabled;
    }

    /** Font size of the generated journal page in percent; the page's A-/A+ buttons write it back. */
    public int getSessionJournalFontScalePercent() {
        if (sessionJournalFontScalePercent == null) {
            return 100;
        }
        return Math.max(70, Math.min(sessionJournalFontScalePercent, 250));
    }

    public void setSessionJournalFontScalePercent(Integer sessionJournalFontScalePercent) {
        this.sessionJournalFontScalePercent = sessionJournalFontScalePercent == null
            ? 100
            : Math.max(70, Math.min(sessionJournalFontScalePercent, 250));
    }

    /** Live-log tail height in vh (15–85), or null for the page's CSS default. */
    public Integer getSessionJournalLiveTailHeightVh() {
        return sessionJournalLiveTailHeightVh == null
            ? null
            : Math.max(15, Math.min(sessionJournalLiveTailHeightVh, 85));
    }

    public void setSessionJournalLiveTailHeightVh(Integer sessionJournalLiveTailHeightVh) {
        this.sessionJournalLiveTailHeightVh = sessionJournalLiveTailHeightVh == null
            ? null
            : Math.max(15, Math.min(sessionJournalLiveTailHeightVh, 85));
    }

    /** User-defined markers only; {@code SessionJournalMarkers.registry} adds the built-ins. */
    public java.util.List<SessionJournalMarkerDefinition> getSessionJournalMarkers() {
        if (sessionJournalMarkers == null) {
            sessionJournalMarkers = new java.util.ArrayList<>();
        }
        return sessionJournalMarkers;
    }

    public void setSessionJournalMarkers(java.util.List<SessionJournalMarkerDefinition> markers) {
        this.sessionJournalMarkers = markers != null
            ? new java.util.ArrayList<>(markers) : new java.util.ArrayList<>();
    }

    /** Auto-marker rules in priority order; the first enabled match wins. */
    public java.util.List<SessionJournalMarkerRule> getSessionJournalMarkerRules() {
        if (sessionJournalMarkerRules == null) {
            sessionJournalMarkerRules = new java.util.ArrayList<>();
        }
        return sessionJournalMarkerRules;
    }

    public void setSessionJournalMarkerRules(java.util.List<SessionJournalMarkerRule> rules) {
        this.sessionJournalMarkerRules = rules != null
            ? new java.util.ArrayList<>(rules) : new java.util.ArrayList<>();
    }

    public boolean isSessionJournalMarkerRulesEnabled() {
        return sessionJournalMarkerRulesEnabled;
    }

    public void setSessionJournalMarkerRulesEnabled(boolean sessionJournalMarkerRulesEnabled) {
        this.sessionJournalMarkerRulesEnabled = sessionJournalMarkerRulesEnabled;
    }

    /** Colour scheme of the generated journal page; "auto" follows the operating system. */
    public String getSessionJournalPageSchemeId() {
        return sessionJournalPageSchemeId != null ? sessionJournalPageSchemeId : "auto";
    }

    public void setSessionJournalPageSchemeId(String sessionJournalPageSchemeId) {
        String trimmed = sessionJournalPageSchemeId != null ? sessionJournalPageSchemeId.trim() : "";
        this.sessionJournalPageSchemeId = trimmed.isEmpty() ? null : trimmed;
    }

    public String getSessionJournalPageUiFont() {
        return sessionJournalPageUiFont;
    }

    public void setSessionJournalPageUiFont(String sessionJournalPageUiFont) {
        String trimmed = sessionJournalPageUiFont != null ? sessionJournalPageUiFont.trim() : "";
        this.sessionJournalPageUiFont = trimmed.isEmpty() ? null : trimmed;
    }

    /** The journal page's light/dark choice; "auto" follows the operating system. */
    public String getSessionJournalPageTheme() {
        return sessionJournalPageTheme != null ? sessionJournalPageTheme : "auto";
    }

    public void setSessionJournalPageTheme(String sessionJournalPageTheme) {
        String trimmed = sessionJournalPageTheme != null ? sessionJournalPageTheme.trim() : "";
        this.sessionJournalPageTheme = trimmed.isEmpty() ? null : trimmed;
    }

    public String getSessionJournalPageMonoFont() {
        return sessionJournalPageMonoFont;
    }

    public void setSessionJournalPageMonoFont(String sessionJournalPageMonoFont) {
        String trimmed = sessionJournalPageMonoFont != null ? sessionJournalPageMonoFont.trim() : "";
        this.sessionJournalPageMonoFont = trimmed.isEmpty() ? null : trimmed;
    }

    /** User-defined highlight rule sets only; the built-ins are added by {@code HighlightBuiltinSets}. */
    public java.util.List<HighlightRuleSet> getHighlightRuleSets() {
        if (highlightRuleSets == null) {
            highlightRuleSets = new java.util.ArrayList<>();
        }
        return highlightRuleSets;
    }

    /**
     * Stores the user's sets in order, each as this file can hold it ({@link HighlightRuleSet#storable()}):
     * a rule whose pattern holds a character the file cannot store ({@link XmlStorableText}) is left out,
     * and such a name is not kept. Written anyway, one such character would keep every setting from loading.
     */
    public void setHighlightRuleSets(java.util.List<HighlightRuleSet> sets) {
        this.highlightRuleSets = storableHighlightRuleSets(sets);
    }

    private static java.util.List<HighlightRuleSet> storableHighlightRuleSets(java.util.List<HighlightRuleSet> sets) {
        java.util.List<HighlightRuleSet> kept = new java.util.ArrayList<>();
        if (sets != null) {
            for (HighlightRuleSet set : sets) {
                kept.add(set != null ? set.storable() : null);
            }
        }
        return kept;
    }

    /**
     * Applies {@link #setHighlightRuleSets}' guard once more right before the file is written: the list
     * {@link #getHighlightRuleSets()} returns is live, so a set can reach it without the setter. The list
     * is replaced only when something had to go, so a reader iterating it is not disturbed.
     */
    @SuppressWarnings("unused")
    private void beforeMarshal(jakarta.xml.bind.Marshaller marshaller) {
        if (highlightRuleSets != null
                && highlightRuleSets.stream().anyMatch(set -> set != null && !set.isStorable())) {
            highlightRuleSets = storableHighlightRuleSets(highlightRuleSets);
        }
    }

    public boolean isTerminalHighlightingEnabled() {
        return terminalHighlightingEnabled;
    }

    public void setTerminalHighlightingEnabled(boolean terminalHighlightingEnabled) {
        this.terminalHighlightingEnabled = terminalHighlightingEnabled;
    }

    /** Id of the default highlight rule set, or {@code null} when panes start without one. */
    public String getDefaultHighlightRuleSetId() {
        return defaultHighlightRuleSetId != null && !defaultHighlightRuleSetId.isBlank()
            ? defaultHighlightRuleSetId.trim() : null;
    }

    public void setDefaultHighlightRuleSetId(String defaultHighlightRuleSetId) {
        String trimmed = defaultHighlightRuleSetId != null ? defaultHighlightRuleSetId.trim() : "";
        this.defaultHighlightRuleSetId = trimmed.isEmpty() ? null : trimmed;
    }

    public boolean isTerminalHighlightAlternateScreen() {
        return terminalHighlightAlternateScreen;
    }

    public void setTerminalHighlightAlternateScreen(boolean terminalHighlightAlternateScreen) {
        this.terminalHighlightAlternateScreen = terminalHighlightAlternateScreen;
    }

    public boolean isTerminalTriggersEnabled() {
        return terminalTriggersEnabled;
    }

    public void setTerminalTriggersEnabled(boolean terminalTriggersEnabled) {
        this.terminalTriggersEnabled = terminalTriggersEnabled;
    }

    public boolean isPdfWatermarkEnabled() {
        return pdfWatermarkEnabled;
    }

    public void setPdfWatermarkEnabled(boolean pdfWatermarkEnabled) {
        this.pdfWatermarkEnabled = pdfWatermarkEnabled;
    }

    /** Custom watermark text; null means the built-in korTTY watermark. */
    public String getPdfWatermarkText() {
        return pdfWatermarkText;
    }

    public void setPdfWatermarkText(String pdfWatermarkText) {
        String trimmed = pdfWatermarkText != null ? pdfWatermarkText.trim() : "";
        this.pdfWatermarkText = trimmed.isEmpty() ? null : trimmed;
    }

    /** Watermark colour as {@code #rrggbb}; null means the default grey. */
    public String getPdfWatermarkColor() {
        return pdfWatermarkColor;
    }

    public void setPdfWatermarkColor(String pdfWatermarkColor) {
        String trimmed = pdfWatermarkColor != null ? pdfWatermarkColor.trim() : "";
        this.pdfWatermarkColor = trimmed.isEmpty() ? null : trimmed;
    }

    public boolean isExportFooterEnabled() {
        return exportFooterEnabled;
    }

    public void setExportFooterEnabled(boolean exportFooterEnabled) {
        this.exportFooterEnabled = exportFooterEnabled;
    }

    /** Custom footer text; null means the built-in brand line plus the repository link. */
    public String getExportFooterText() {
        return exportFooterText;
    }

    public void setExportFooterText(String exportFooterText) {
        String trimmed = exportFooterText != null ? exportFooterText.trim() : "";
        this.exportFooterText = trimmed.isEmpty() ? null : trimmed;
    }

    public boolean isTerminalDragDropEnabled() {
        return terminalDragDropEnabled;
    }

    public void setTerminalDragDropEnabled(boolean terminalDragDropEnabled) {
        this.terminalDragDropEnabled = terminalDragDropEnabled;
    }

    public boolean isTerminalCopyOnSelectEnabled() {
        return terminalCopyOnSelectEnabled;
    }

    public void setTerminalCopyOnSelectEnabled(boolean terminalCopyOnSelectEnabled) {
        this.terminalCopyOnSelectEnabled = terminalCopyOnSelectEnabled;
    }

    /**
     * Whether programs in a terminal may put text on the clipboard with OSC 52, at most 256 KiB at a
     * time. Read on every write, so a change applies at once.
     */
    public boolean isOsc52ClipboardWriteEnabled() {
        return osc52ClipboardWriteEnabled;
    }

    public void setOsc52ClipboardWriteEnabled(boolean osc52ClipboardWriteEnabled) {
        this.osc52ClipboardWriteEnabled = osc52ClipboardWriteEnabled;
    }

    /**
     * Whether programs in a terminal may ask to read the clipboard with OSC 5522; each read is asked
     * for first unless it follows a paste. Read on every request, so a change applies at once.
     */
    public boolean isOsc5522ClipboardReadEnabled() {
        return osc5522ClipboardReadEnabled;
    }

    public void setOsc5522ClipboardReadEnabled(boolean osc5522ClipboardReadEnabled) {
        this.osc5522ClipboardReadEnabled = osc5522ClipboardReadEnabled;
    }

    /**
     * Whether a Cmd/Ctrl+click in a terminal also opens web and e-mail addresses that a program
     * printed as plain text, and in SSH and local-shell panes file paths, not only OSC 8 links. Read
     * on every click, so a change applies to open terminals at once.
     */
    public boolean isTerminalLinkDetectionEnabled() {
        return terminalLinkDetectionEnabled;
    }

    public void setTerminalLinkDetectionEnabled(boolean terminalLinkDetectionEnabled) {
        this.terminalLinkDetectionEnabled = terminalLinkDetectionEnabled;
    }

    /**
     * The quick-select label letters as stored; {@code null} for the default. Quick select itself
     * uses {@code QuickSelectLabels.effectiveAlphabet} of it.
     */
    public String getTerminalQuickSelectAlphabet() {
        return terminalQuickSelectAlphabet;
    }

    /**
     * Stores the label letters, trimmed; blank means the default and is stored as {@code null}, and
     * so is text this file cannot hold ({@link XmlStorableText}).
     */
    public void setTerminalQuickSelectAlphabet(String terminalQuickSelectAlphabet) {
        String trimmed = terminalQuickSelectAlphabet != null ? terminalQuickSelectAlphabet.strip() : null;
        this.terminalQuickSelectAlphabet = trimmed == null || trimmed.isEmpty() || !XmlStorableText.isStorable(trimmed)
            ? null : trimmed;
    }

    /** The user's own quick-select patterns, in order; never {@code null}. */
    public java.util.List<String> getTerminalQuickSelectPatterns() {
        if (terminalQuickSelectPatterns == null) {
            terminalQuickSelectPatterns = new java.util.ArrayList<>();
        }
        return terminalQuickSelectPatterns;
    }

    /**
     * Stores the patterns in order, without blank or {@code null} entries and without one this file
     * cannot hold ({@link XmlStorableText}): written anyway, it would keep every setting from loading.
     */
    public void setTerminalQuickSelectPatterns(java.util.List<String> terminalQuickSelectPatterns) {
        java.util.List<String> kept = new java.util.ArrayList<>();
        if (terminalQuickSelectPatterns != null) {
            for (String pattern : terminalQuickSelectPatterns) {
                if (pattern != null && !pattern.isBlank() && XmlStorableText.isStorable(pattern)) {
                    kept.add(pattern);
                }
            }
        }
        this.terminalQuickSelectPatterns = kept;
    }

    public boolean isCloseActiveTerminalWindowsWithoutConfirmation() {
        return closeActiveTerminalWindowsWithoutConfirmation;
    }

    public void setCloseActiveTerminalWindowsWithoutConfirmation(boolean closeActiveTerminalWindowsWithoutConfirmation) {
        this.closeActiveTerminalWindowsWithoutConfirmation = closeActiveTerminalWindowsWithoutConfirmation;
    }

    /**
     * Whether korTTY reads the OSC 133 command marks of the terminal panes (prompt navigation). Read
     * on every mark and key press, so a change applies to open tabs at once.
     */
    public boolean isShellIntegrationEnabled() {
        return shellIntegrationEnabled;
    }

    public void setShellIntegrationEnabled(boolean shellIntegrationEnabled) {
        this.shellIntegrationEnabled = shellIntegrationEnabled;
    }

    /**
     * Whether a bell in a terminal tab the user is not looking at also shows a desktop notification,
     * at most one per pane every 10 seconds. Read on every bell, so a change applies at once.
     */
    public boolean isTerminalBellNotificationsEnabled() {
        return terminalBellNotificationsEnabled;
    }

    public void setTerminalBellNotificationsEnabled(boolean terminalBellNotificationsEnabled) {
        this.terminalBellNotificationsEnabled = terminalBellNotificationsEnabled;
    }

    /**
     * Whether a long command that finishes in a terminal tab the user is not looking at also shows a
     * desktop notification. Read on every finished command, so a change applies at once.
     */
    public boolean isCommandFinishedNotificationsEnabled() {
        return commandFinishedNotificationsEnabled;
    }

    public void setCommandFinishedNotificationsEnabled(boolean commandFinishedNotificationsEnabled) {
        this.commandFinishedNotificationsEnabled = commandFinishedNotificationsEnabled;
    }

    /** How long a command has to run before its end counts, in seconds, {@code 1..3600}. */
    public int getCommandFinishedNotificationSeconds() {
        return commandFinishedNotificationSeconds != null
            ? TerminalNotificationPolicy.clampCommandFinishedSeconds(commandFinishedNotificationSeconds)
            : TerminalNotificationPolicy.DEFAULT_COMMAND_FINISHED_SECONDS;
    }

    /** @param commandFinishedNotificationSeconds the threshold in seconds, clamped to {@code 1..3600} */
    public void setCommandFinishedNotificationSeconds(int commandFinishedNotificationSeconds) {
        this.commandFinishedNotificationSeconds =
            TerminalNotificationPolicy.clampCommandFinishedSeconds(commandFinishedNotificationSeconds);
    }

    /**
     * Whether a program's request for a desktop notification (OSC 9, OSC 777) in a terminal tab the
     * user is not looking at is shown. Read on every request, so a change applies at once.
     */
    public boolean isRemoteTerminalNotificationsEnabled() {
        return remoteTerminalNotificationsEnabled;
    }

    public void setRemoteTerminalNotificationsEnabled(boolean remoteTerminalNotificationsEnabled) {
        this.remoteTerminalNotificationsEnabled = remoteTerminalNotificationsEnabled;
    }

    /**
     * Whether a korTTY AI run (terminal agent, swarm) in a tab the user is not looking at shows a
     * desktop notification when it finishes, fails or waits for the user. Read on every event.
     */
    public boolean isAiRunToastsEnabled() {
        return aiRunToastsEnabled;
    }

    public void setAiRunToastsEnabled(boolean aiRunToastsEnabled) {
        this.aiRunToastsEnabled = aiRunToastsEnabled;
    }

    /**
     * How long a pane of a tab watched for silence has to stay without output before it counts, in
     * seconds, {@code 5..3600}. Read on every poll, so a change applies to the watched tabs at once.
     */
    public int getTerminalSilenceSeconds() {
        return terminalSilenceSeconds != null
            ? PaneActivityMonitor.clampSilenceSeconds(terminalSilenceSeconds)
            : PaneActivityMonitor.DEFAULT_SILENCE_SECONDS;
    }

    /** @param terminalSilenceSeconds the silence threshold in seconds, clamped to {@code 5..3600} */
    public void setTerminalSilenceSeconds(int terminalSilenceSeconds) {
        this.terminalSilenceSeconds = PaneActivityMonitor.clampSilenceSeconds(terminalSilenceSeconds);
    }

    /** When a terminal paste with line breaks asks for confirmation; never null. */
    public PasteWarningMode getPasteWarningMode() {
        return PasteWarningMode.fromId(pasteWarningMode);
    }

    /** @param pasteWarningMode the mode to store; null stores the default */
    public void setPasteWarningMode(PasteWarningMode pasteWarningMode) {
        this.pasteWarningMode = (pasteWarningMode != null ? pasteWarningMode : PasteWarningMode.DEFAULT).id();
    }

    /** The size in KiB above which a terminal paste asks for confirmation, {@code 0..10240}; 0 = off. */
    public int getPasteLargeWarningKiB() {
        return pasteLargeWarningKiB != null
            ? PasteProtectionSettings.clampLargeWarningKiB(pasteLargeWarningKiB)
            : PasteProtectionSettings.DEFAULT_LARGE_WARNING_KIB;
    }

    /** @param pasteLargeWarningKiB the threshold in KiB, clamped to {@code 0..10240}; 0 turns the check off */
    public void setPasteLargeWarningKiB(int pasteLargeWarningKiB) {
        this.pasteLargeWarningKiB = PasteProtectionSettings.clampLargeWarningKiB(pasteLargeWarningKiB);
    }

    /** The pause after each line of a terminal paste in milliseconds, {@code 0..1000}; 0 = paste at once. */
    public int getPasteLineDelayMs() {
        return pasteLineDelayMs != null ? PastePacer.clampLineDelayMs(pasteLineDelayMs) : 0;
    }

    /** @param pasteLineDelayMs the pause in milliseconds, clamped to {@code 0..1000}; 0 pastes at once */
    public void setPasteLineDelayMs(int pasteLineDelayMs) {
        this.pasteLineDelayMs = PastePacer.clampLineDelayMs(pasteLineDelayMs);
    }

    public boolean isApplyThemeFonts() {
        return applyThemeFonts;
    }

    public void setApplyThemeFonts(boolean applyThemeFonts) {
        this.applyThemeFonts = applyThemeFonts;
    }

    public AppDesign getAppDesign() {
        return AppDesign.fromId(appDesign);
    }

    public void setAppDesign(AppDesign appDesign) {
        this.appDesign = (appDesign != null ? appDesign : AppDesign.NORMAL).getId();
    }

    public boolean isAppDesignAnimationsEnabled() {
        return appDesignAnimationsEnabled;
    }

    public void setAppDesignAnimationsEnabled(boolean appDesignAnimationsEnabled) {
        this.appDesignAnimationsEnabled = appDesignAnimationsEnabled;
    }

    /** @return the UI chrome font size in percent, clamped to the supported range (100 = built-in size). */
    public int getUiFontScalePercent() {
        return uiFontScalePercent != null
            ? clampUiFontScalePercent(uiFontScalePercent)
            : UI_FONT_SCALE_DEFAULT_PERCENT;
    }

    public void setUiFontScalePercent(Integer uiFontScalePercent) {
        this.uiFontScalePercent = uiFontScalePercent != null
            ? clampUiFontScalePercent(uiFontScalePercent)
            : UI_FONT_SCALE_DEFAULT_PERCENT;
    }

    /** Clamps a UI font scale to the supported range. */
    public static int clampUiFontScalePercent(int percent) {
        return Math.max(MIN_UI_FONT_SCALE_PERCENT, Math.min(MAX_UI_FONT_SCALE_PERCENT, percent));
    }

    /** @return whether the UI font size follows the display resolution instead of the stored percent. */
    public boolean isUiFontScaleAuto() {
        return uiFontScaleAuto;
    }

    public void setUiFontScaleAuto(boolean uiFontScaleAuto) {
        this.uiFontScaleAuto = uiFontScaleAuto;
    }

    /** @return the manual's text size in percent, clamped to the supported range. */
    public int getGuideFontScalePercent() {
        return guideFontScalePercent != null
            ? clampGuideFontScalePercent(guideFontScalePercent)
            : GUIDE_FONT_SCALE_DEFAULT_PERCENT;
    }

    public void setGuideFontScalePercent(Integer guideFontScalePercent) {
        this.guideFontScalePercent = guideFontScalePercent != null
            ? clampGuideFontScalePercent(guideFontScalePercent)
            : GUIDE_FONT_SCALE_DEFAULT_PERCENT;
    }

    /** Clamps a guide text size to the supported range. */
    public static int clampGuideFontScalePercent(int percent) {
        return Math.max(MIN_GUIDE_FONT_SCALE_PERCENT, Math.min(MAX_GUIDE_FONT_SCALE_PERCENT, percent));
    }

    /** @return the UI font scale stored dialog sizes were measured at, or null if never recorded. */
    public Integer getUiFontScalePercentAtGeometrySave() {
        return uiFontScalePercentAtGeometrySave;
    }

    public void setUiFontScalePercentAtGeometrySave(Integer uiFontScalePercentAtGeometrySave) {
        this.uiFontScalePercentAtGeometrySave = uiFontScalePercentAtGeometrySave;
    }

    public boolean isRequireMasterPasswordOnStartup() {
        return requireMasterPasswordOnStartup;
    }
    
    public void setRequireMasterPasswordOnStartup(boolean requireMasterPasswordOnStartup) {
        this.requireMasterPasswordOnStartup = requireMasterPasswordOnStartup;
    }

    public boolean isSkipMasterPasswordPrompt() {
        return skipMasterPasswordPrompt;
    }

    public void setSkipMasterPasswordPrompt(boolean skipMasterPasswordPrompt) {
        this.skipMasterPasswordPrompt = skipMasterPasswordPrompt;
    }

    public boolean isTemporarySshKeyEnabled() {
        return temporarySshKeyEnabled;
    }
    
    public void setTemporarySshKeyEnabled(boolean temporarySshKeyEnabled) {
        this.temporarySshKeyEnabled = temporarySshKeyEnabled;
    }
    
    public String getLanguage() {
        return language;
    }
    
    public void setLanguage(String language) {
        this.language = language;
    }
    
    public TranslationApiProvider getTranslationApiProvider() {
        return translationApiProvider;
    }
    
    public void setTranslationApiProvider(TranslationApiProvider translationApiProvider) {
        this.translationApiProvider = translationApiProvider;
    }
    
    public String getEncryptedTranslationApiKey() {
        return encryptedTranslationApiKey;
    }
    
    public void setEncryptedTranslationApiKey(String encryptedTranslationApiKey) {
        this.encryptedTranslationApiKey = encryptedTranslationApiKey;
    }
    
    public String getTranslationApiUrl() {
        return translationApiUrl;
    }
    
    public void setTranslationApiUrl(String translationApiUrl) {
        this.translationApiUrl = translationApiUrl;
    }

    public String getTranslationApiRegion() {
        return translationApiRegion;
    }

    public void setTranslationApiRegion(String translationApiRegion) {
        this.translationApiRegion = translationApiRegion;
    }

    /** The translation profiles, migrated from the legacy single-provider fields when the list is empty. */
    public java.util.List<TranslationProfile> getTranslationProfiles() {
        normalizeTranslationProfiles();
        return translationProfiles;
    }

    public void setTranslationProfiles(java.util.List<TranslationProfile> profiles) {
        this.translationProfiles = profiles != null ? new java.util.ArrayList<>(profiles) : new java.util.ArrayList<>();
        normalizeTranslationProfiles();
    }

    public String getDefaultTranslationProfileId() {
        normalizeTranslationProfiles();
        return defaultTranslationProfileId;
    }

    public void setDefaultTranslationProfileId(String id) {
        this.defaultTranslationProfileId = id;
        normalizeTranslationProfiles();
    }

    /** The profile korTTY translates with, or null when none is configured. */
    public TranslationProfile getDefaultTranslationProfile() {
        normalizeTranslationProfiles();
        if (defaultTranslationProfileId == null) {
            return null;
        }
        for (TranslationProfile profile : translationProfiles) {
            if (defaultTranslationProfileId.equals(profile.getId())) {
                return profile;
            }
        }
        return null;
    }

    /** Id used for the profile seeded from the legacy single-provider fields. */
    public static final String MIGRATED_TRANSLATION_PROFILE_ID = "migrated-default";

    /**
     * Keeps the list consistent: seeds it from the legacy fields once, gives every profile an id and
     * a name, drops duplicates, makes sure exactly one default exists, and mirrors that default
     * into the legacy fields for older builds.
     */
    private void normalizeTranslationProfiles() {
        if (translationProfiles == null) {
            translationProfiles = new java.util.ArrayList<>();
        }
        translationProfiles.removeIf(java.util.Objects::isNull);
        if (translationProfiles.isEmpty() && (translationApiProvider != null
            || (encryptedTranslationApiKey != null && !encryptedTranslationApiKey.isBlank()))) {
            TranslationProfile migrated = new TranslationProfile();
            migrated.setId(MIGRATED_TRANSLATION_PROFILE_ID);
            migrated.setProvider(translationApiProvider != null ? translationApiProvider : TranslationApiProvider.GOOGLE_TRANSLATE);
            migrated.setName(defaultTranslationProfileName(migrated.getProvider()));
            migrated.setEncryptedApiKey(encryptedTranslationApiKey);
            migrated.setApiUrl(translationApiUrl);
            migrated.setApiRegion(translationApiRegion);
            translationProfiles.add(migrated);
            defaultTranslationProfileId = migrated.getId();
        }
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (TranslationProfile profile : translationProfiles) {
            if (profile.getId() == null || profile.getId().isBlank() || !ids.add(profile.getId())) {
                profile.setId(java.util.UUID.randomUUID().toString());
                ids.add(profile.getId());
            }
            if (profile.getName() == null || profile.getName().isBlank()) {
                profile.setName(defaultTranslationProfileName(profile.getProvider()));
            }
        }
        if (translationProfiles.isEmpty()) {
            defaultTranslationProfileId = null;
        } else if (defaultTranslationProfileId == null || !ids.contains(defaultTranslationProfileId)) {
            defaultTranslationProfileId = translationProfiles.get(0).getId();
        }
        TranslationProfile current = null;
        for (TranslationProfile profile : translationProfiles) {
            if (profile.getId().equals(defaultTranslationProfileId)) {
                current = profile;
            }
        }
        if (current != null) {
            translationApiProvider = current.getProvider();
            encryptedTranslationApiKey = current.getEncryptedApiKey();
            translationApiUrl = current.getApiUrl();
            translationApiRegion = current.getApiRegion();
        }
    }

    /** A readable default name for a profile that has none: the provider's product name. */
    public static String defaultTranslationProfileName(TranslationApiProvider provider) {
        return switch (provider != null ? provider : TranslationApiProvider.GOOGLE_TRANSLATE) {
            case GOOGLE_TRANSLATE -> "Google Translate";
            case DEEPL -> "DeepL";
            case LIBRETRANSLATE -> "LibreTranslate";
            case MICROSOFT -> "Microsoft Translator";
            case YANDEX -> "Yandex Translate";
            case LOCAL_AI_PROFILE -> "AI translation";
        };
    }

    public String getAiApiUrl() {
        return aiApiUrl;
    }

    public void setAiApiUrl(String aiApiUrl) {
        this.aiApiUrl = aiApiUrl;
    }

    public String getAiModel() {
        return aiModel;
    }

    public void setAiModel(String aiModel) {
        this.aiModel = aiModel;
    }

    public String getEncryptedAiApiKey() {
        return encryptedAiApiKey;
    }

    public void setEncryptedAiApiKey(String encryptedAiApiKey) {
        this.encryptedAiApiKey = encryptedAiApiKey;
    }

    public java.util.List<AiProfile> getAiProfiles() {
        return aiProfiles;
    }

    public void setAiProfiles(java.util.List<AiProfile> aiProfiles) {
        this.aiProfiles = aiProfiles != null ? aiProfiles : new java.util.ArrayList<>();
        normalizeAiProfiles();
    }

    /**
     * Swaps the AI-profile list reference and returns the previous one, <b>without</b> running
     * {@link #normalizeAiProfiles()}. Used only by the enterprise-policy marshal path
     * ({@code PolicyClamp}) to persist a filtered list — policy-managed profiles excluded — while
     * leaving the live list untouched for concurrent readers, and without letting normalization
     * null out default-profile ids that point at a (temporarily absent) policy-managed profile.
     */
    public java.util.List<AiProfile> exchangeAiProfilesForMarshal(java.util.List<AiProfile> replacement) {
        java.util.List<AiProfile> previous = this.aiProfiles;
        this.aiProfiles = replacement;
        return previous;
    }

    public boolean isAiSkillsEnabled() {
        return aiSkillsEnabled;
    }

    public void setAiSkillsEnabled(boolean aiSkillsEnabled) {
        this.aiSkillsEnabled = aiSkillsEnabled;
    }

    public boolean isAiSkillAutoDetectionEnabled() {
        return aiSkillAutoDetectionEnabled;
    }

    public void setAiSkillAutoDetectionEnabled(boolean aiSkillAutoDetectionEnabled) {
        this.aiSkillAutoDetectionEnabled = aiSkillAutoDetectionEnabled;
    }

    /** Default token budget of the memory block in one AI request. */
    public static final int AI_MEMORY_TOKENS_DEFAULT = 1500;
    /** Smallest memory budget a setting can hold: a few short rules. */
    public static final int AI_MEMORY_TOKENS_MIN = 500;
    /** Largest memory budget a setting can hold. */
    public static final int AI_MEMORY_TOKENS_MAX = 4000;

    public boolean isAiMemoryEnabled() {
        return aiMemoryEnabled;
    }

    public void setAiMemoryEnabled(boolean aiMemoryEnabled) {
        this.aiMemoryEnabled = aiMemoryEnabled;
    }

    /** Token budget of the memory block, clamped to {@value #AI_MEMORY_TOKENS_MIN} to {@value #AI_MEMORY_TOKENS_MAX}. */
    public int getAiMemoryMaxTokens() {
        return Math.max(AI_MEMORY_TOKENS_MIN, Math.min(aiMemoryMaxTokens, AI_MEMORY_TOKENS_MAX));
    }

    public void setAiMemoryMaxTokens(int aiMemoryMaxTokens) {
        this.aiMemoryMaxTokens = Math.max(AI_MEMORY_TOKENS_MIN, Math.min(aiMemoryMaxTokens, AI_MEMORY_TOKENS_MAX));
    }

    public AiMemoryLearningMode getAiMemoryLearningMode() {
        return aiMemoryLearningMode != null ? aiMemoryLearningMode : AiMemoryLearningMode.PROPOSE;
    }

    public void setAiMemoryLearningMode(AiMemoryLearningMode aiMemoryLearningMode) {
        this.aiMemoryLearningMode = aiMemoryLearningMode != null ? aiMemoryLearningMode : AiMemoryLearningMode.PROPOSE;
    }

    public boolean isAiSkillAutoCreate() {
        return aiSkillAutoCreate;
    }

    public void setAiSkillAutoCreate(boolean aiSkillAutoCreate) {
        this.aiSkillAutoCreate = aiSkillAutoCreate;
    }

    public AiAgentTriageMode getAiAgentTriageMode() {
        return aiAgentTriageMode != null ? aiAgentTriageMode : AiAgentTriageMode.AUTO;
    }

    public void setAiAgentTriageMode(AiAgentTriageMode aiAgentTriageMode) {
        this.aiAgentTriageMode = aiAgentTriageMode != null ? aiAgentTriageMode : AiAgentTriageMode.AUTO;
    }

    public boolean isAiSkillStatisticsEnabled() {
        return aiSkillStatisticsEnabled;
    }

    public void setAiSkillStatisticsEnabled(boolean aiSkillStatisticsEnabled) {
        this.aiSkillStatisticsEnabled = aiSkillStatisticsEnabled;
    }

    public java.util.List<AiSkill> getAiSkills() {
        if (aiSkills == null) {
            aiSkills = new java.util.ArrayList<>();
        }
        normalizeAiSkills();
        return aiSkills;
    }

    /**
     * Stores the user's skills, normalized: among other repairs, every character {@code global-settings.xml}
     * cannot hold ({@link XmlStorableText}) is removed from their text ({@link AiSkill#stripUnstorableText()}).
     * The AI-skills editor refuses such text with a message; this keeps every other way in from writing a
     * file that no longer loads, which would put every setting back to its default.
     */
    public void setAiSkills(java.util.List<AiSkill> aiSkills) {
        this.aiSkills = aiSkills != null ? aiSkills : new java.util.ArrayList<>();
        normalizeAiSkills();
    }

    /** AI skill ids pre-selected for every new Quick-Connect connection (never null). */
    /** The external AI-skill provider profiles; the GitHub and SkillsMP defaults on first use. */
    public java.util.List<AiSkillProvider> getAiSkillProviders() {
        if (aiSkillProviders == null) {
            aiSkillProviders = new java.util.ArrayList<>(AiSkillProvider.defaults());
        }
        normalizeAiSkillProviders();
        return aiSkillProviders;
    }

    public void setAiSkillProviders(java.util.List<AiSkillProvider> aiSkillProviders) {
        this.aiSkillProviders = aiSkillProviders != null
            ? new java.util.ArrayList<>(aiSkillProviders)
            : new java.util.ArrayList<>();
        normalizeAiSkillProviders();
    }

    /** The provider profile with {@code id}, or {@code null}. */
    public AiSkillProvider findAiSkillProvider(String id) {
        if (id == null) {
            return null;
        }
        for (AiSkillProvider provider : getAiSkillProviders()) {
            if (id.equals(provider.getId())) {
                return provider;
            }
        }
        return null;
    }

    public java.util.List<String> getDefaultConnectionAiSkillIds() {
        if (defaultConnectionAiSkillIds == null) {
            defaultConnectionAiSkillIds = new java.util.ArrayList<>();
        }
        return defaultConnectionAiSkillIds;
    }

    public void setDefaultConnectionAiSkillIds(java.util.List<String> defaultConnectionAiSkillIds) {
        this.defaultConnectionAiSkillIds = defaultConnectionAiSkillIds != null
            ? new java.util.ArrayList<>(defaultConnectionAiSkillIds)
            : new java.util.ArrayList<>();
    }

    /** Quick-Connect collapsible sections last left expanded, by stable key (never null). */
    public java.util.List<String> getQuickConnectExpandedSections() {
        if (quickConnectExpandedSections == null) {
            quickConnectExpandedSections = new java.util.ArrayList<>();
        }
        return quickConnectExpandedSections;
    }

    public void setQuickConnectExpandedSections(java.util.List<String> quickConnectExpandedSections) {
        this.quickConnectExpandedSections = quickConnectExpandedSections != null
            ? new java.util.ArrayList<>(quickConnectExpandedSections)
            : new java.util.ArrayList<>();
    }

    /** Folders terminal logs were written into, oldest first (never null). */
    public java.util.List<TerminalLogKnownFolder> getTerminalLogKnownFolders() {
        if (terminalLogKnownFolders == null) {
            terminalLogKnownFolders = new java.util.ArrayList<>();
        }
        return terminalLogKnownFolders;
    }

    public void setTerminalLogKnownFolders(java.util.List<TerminalLogKnownFolder> terminalLogKnownFolders) {
        this.terminalLogKnownFolders = terminalLogKnownFolders != null
            ? new java.util.ArrayList<>(terminalLogKnownFolders)
            : new java.util.ArrayList<>();
    }

    public boolean isLogfileViewerHighlightLinks() {
        return logfileViewerHighlightLinks;
    }

    public void setLogfileViewerHighlightLinks(boolean logfileViewerHighlightLinks) {
        this.logfileViewerHighlightLinks = logfileViewerHighlightLinks;
    }

    public boolean isLogfileViewerHighlightKeywords() {
        return logfileViewerHighlightKeywords;
    }

    public void setLogfileViewerHighlightKeywords(boolean logfileViewerHighlightKeywords) {
        this.logfileViewerHighlightKeywords = logfileViewerHighlightKeywords;
    }

    public String getLogfileViewerKeywordSetId() {
        return logfileViewerKeywordSetId != null && !logfileViewerKeywordSetId.isBlank()
            ? logfileViewerKeywordSetId : "builtin.errors";
    }

    public void setLogfileViewerKeywordSetId(String logfileViewerKeywordSetId) {
        this.logfileViewerKeywordSetId = logfileViewerKeywordSetId;
    }

    /** User-added snippet code languages, in the order they were added (never null). */
    public java.util.List<String> getCustomSnippetCodeLanguages() {
        if (customSnippetCodeLanguages == null) {
            customSnippetCodeLanguages = new java.util.ArrayList<>();
        }
        return customSnippetCodeLanguages;
    }

    public void setCustomSnippetCodeLanguages(java.util.List<String> customSnippetCodeLanguages) {
        this.customSnippetCodeLanguages = customSnippetCodeLanguages != null
            ? new java.util.ArrayList<>(customSnippetCodeLanguages)
            : new java.util.ArrayList<>();
    }

    public String getDefaultAiProfileId() {
        return defaultAiProfileId;
    }

    public void setDefaultAiProfileId(String defaultAiProfileId) {
        this.defaultAiProfileId = defaultAiProfileId != null && !defaultAiProfileId.isBlank()
            ? defaultAiProfileId.trim()
            : null;
        normalizeAiProfiles();
    }

    public String getDefaultLocalModelId() {
        return defaultLocalModelId;
    }

    public void setDefaultLocalModelId(String defaultLocalModelId) {
        this.defaultLocalModelId = defaultLocalModelId != null && !defaultLocalModelId.isBlank()
            ? defaultLocalModelId.trim()
            : null;
    }

    public String getSecurityCheckAiProfileId() {
        return securityCheckAiProfileId;
    }

    public void setSecurityCheckAiProfileId(String securityCheckAiProfileId) {
        this.securityCheckAiProfileId = securityCheckAiProfileId != null && !securityCheckAiProfileId.isBlank()
            ? securityCheckAiProfileId.trim()
            : null;
        normalizeAiProfiles();
    }

    public String getTextAiProfileId() {
        return textAiProfileId;
    }

    public void setTextAiProfileId(String textAiProfileId) {
        this.textAiProfileId = normalizeOptionalString(textAiProfileId);
        normalizeAiProfiles();
    }

    public String getCodingAiProfileId() {
        return codingAiProfileId;
    }

    public void setCodingAiProfileId(String codingAiProfileId) {
        this.codingAiProfileId = normalizeOptionalString(codingAiProfileId);
        normalizeAiProfiles();
    }

    public String getTerminalAgentAiProfileId() {
        return terminalAgentAiProfileId;
    }

    public void setTerminalAgentAiProfileId(String terminalAgentAiProfileId) {
        this.terminalAgentAiProfileId = normalizeOptionalString(terminalAgentAiProfileId);
    }

    public String getRagEmbeddingModelId() {
        return ragEmbeddingModelId;
    }

    public void setRagEmbeddingModelId(String ragEmbeddingModelId) {
        this.ragEmbeddingModelId = normalizeOptionalString(ragEmbeddingModelId);
    }

    public String getEncryptedHuggingFaceToken() {
        return encryptedHuggingFaceToken;
    }

    public void setEncryptedHuggingFaceToken(String encryptedHuggingFaceToken) {
        this.encryptedHuggingFaceToken = normalizeOptionalString(encryptedHuggingFaceToken);
    }

    public LlamaRuntimeUpdatePolicy getLlamaRuntimeUpdatePolicy() {
        return llamaRuntimeUpdatePolicy != null ? llamaRuntimeUpdatePolicy : LlamaRuntimeUpdatePolicy.NOTIFY;
    }

    public void setLlamaRuntimeUpdatePolicy(LlamaRuntimeUpdatePolicy llamaRuntimeUpdatePolicy) {
        this.llamaRuntimeUpdatePolicy = llamaRuntimeUpdatePolicy != null
            ? llamaRuntimeUpdatePolicy
            : LlamaRuntimeUpdatePolicy.NOTIFY;
    }

    public LlamaBackend getPreferredLlamaRuntimeBackend() {
        return preferredLlamaRuntimeBackend != null ? preferredLlamaRuntimeBackend : LlamaBackend.AUTO;
    }

    public void setPreferredLlamaRuntimeBackend(LlamaBackend preferredLlamaRuntimeBackend) {
        this.preferredLlamaRuntimeBackend = preferredLlamaRuntimeBackend != null
            ? preferredLlamaRuntimeBackend
            : LlamaBackend.AUTO;
    }

    public String getEncryptedAiTavilyApiKey() {
        return encryptedAiTavilyApiKey;
    }

    public void setEncryptedAiTavilyApiKey(String encryptedAiTavilyApiKey) {
        this.encryptedAiTavilyApiKey = normalizeOptionalString(encryptedAiTavilyApiKey);
    }

    public String getEncryptedAiBrightDataApiToken() {
        return encryptedAiBrightDataApiToken;
    }

    public void setEncryptedAiBrightDataApiToken(String encryptedAiBrightDataApiToken) {
        this.encryptedAiBrightDataApiToken = normalizeOptionalString(encryptedAiBrightDataApiToken);
    }

    public String getEncryptedAiBraveSearchApiKey() {
        return encryptedAiBraveSearchApiKey;
    }

    public void setEncryptedAiBraveSearchApiKey(String encryptedAiBraveSearchApiKey) {
        this.encryptedAiBraveSearchApiKey = normalizeOptionalString(encryptedAiBraveSearchApiKey);
    }

    /** @return the global AI request timeout in minutes; {@code 0} means requests never time out. */
    public int getAiRequestTimeoutMinutes() {
        return aiRequestTimeoutMinutes != null && aiRequestTimeoutMinutes > 0 ? aiRequestTimeoutMinutes : 0;
    }

    public void setAiRequestTimeoutMinutes(int aiRequestTimeoutMinutes) {
        this.aiRequestTimeoutMinutes = Math.max(0, aiRequestTimeoutMinutes);
    }

    public String getAiSearxngUrl() {
        return aiSearxngUrl;
    }

    public String getAiWizardScanHosts() {
        return aiWizardScanHosts;
    }

    public void setAiWizardScanHosts(String aiWizardScanHosts) {
        this.aiWizardScanHosts = normalizeOptionalString(aiWizardScanHosts);
    }

    public boolean isAiAgentAlwaysOfferWebTools() {
        return aiAgentAlwaysOfferWebTools;
    }

    public void setAiAgentAlwaysOfferWebTools(boolean aiAgentAlwaysOfferWebTools) {
        this.aiAgentAlwaysOfferWebTools = aiAgentAlwaysOfferWebTools;
    }

    public void setAiSearxngUrl(String aiSearxngUrl) {
        this.aiSearxngUrl = normalizeOptionalString(aiSearxngUrl);
    }

    public String getAiTavilyMcpServerLabel() {
        return nonBlank(aiTavilyMcpServerLabel, "tavily");
    }

    public void setAiTavilyMcpServerLabel(String aiTavilyMcpServerLabel) {
        this.aiTavilyMcpServerLabel = nonBlank(aiTavilyMcpServerLabel, "tavily");
    }

    public String getAiBrightDataMcpServerLabel() {
        return nonBlank(aiBrightDataMcpServerLabel, "bright-data");
    }

    public void setAiBrightDataMcpServerLabel(String aiBrightDataMcpServerLabel) {
        this.aiBrightDataMcpServerLabel = nonBlank(aiBrightDataMcpServerLabel, "bright-data");
    }

    public String getAiBraveSearchMcpPluginId() {
        return aiBraveSearchMcpPluginId;
    }

    public void setAiBraveSearchMcpPluginId(String aiBraveSearchMcpPluginId) {
        this.aiBraveSearchMcpPluginId = normalizeOptionalString(aiBraveSearchMcpPluginId);
    }

    public String getAiSearxngMcpPluginId() {
        return aiSearxngMcpPluginId;
    }

    public void setAiSearxngMcpPluginId(String aiSearxngMcpPluginId) {
        this.aiSearxngMcpPluginId = normalizeOptionalString(aiSearxngMcpPluginId);
    }

    public String getAiLmStudioToolpackMcpPluginId() {
        return aiLmStudioToolpackMcpPluginId;
    }

    public void setAiLmStudioToolpackMcpPluginId(String aiLmStudioToolpackMcpPluginId) {
        this.aiLmStudioToolpackMcpPluginId = normalizeOptionalString(aiLmStudioToolpackMcpPluginId);
    }

    public Integer getAiResultFontSize() {
        return aiResultFontSize;
    }

    public void setAiResultFontSize(Integer aiResultFontSize) {
        this.aiResultFontSize = aiResultFontSize;
    }

    public JvmResourceProfile getJvmResourceProfile() {
        return jvmResourceProfile != null ? jvmResourceProfile : JvmResourceProfile.BALANCED;
    }

    public void setJvmResourceProfile(JvmResourceProfile jvmResourceProfile) {
        this.jvmResourceProfile = jvmResourceProfile != null ? jvmResourceProfile : JvmResourceProfile.BALANCED;
    }

    public Integer getSecurityReportFontSize() {
        return securityReportFontSize;
    }

    public void setSecurityReportFontSize(Integer securityReportFontSize) {
        this.securityReportFontSize = securityReportFontSize;
    }

    public Integer getAiDiffFontSize() {
        return aiDiffFontSize;
    }

    public void setAiDiffFontSize(Integer aiDiffFontSize) {
        this.aiDiffFontSize = aiDiffFontSize;
    }

    public Integer getAiReviewFontSize() {
        return aiReviewFontSize;
    }

    public void setAiReviewFontSize(Integer aiReviewFontSize) {
        this.aiReviewFontSize = aiReviewFontSize;
    }

    public Integer getAiDescribeFontSize() {
        return aiDescribeFontSize;
    }

    public void setAiDescribeFontSize(Integer aiDescribeFontSize) {
        this.aiDescribeFontSize = aiDescribeFontSize;
    }

    public Integer getSftpDiffAiFontSize() {
        return sftpDiffAiFontSize;
    }

    public void setSftpDiffAiFontSize(Integer sftpDiffAiFontSize) {
        this.sftpDiffAiFontSize = sftpDiffAiFontSize;
    }

    public Integer getAiAlternativesFontSize() {
        return aiAlternativesFontSize;
    }

    public void setAiAlternativesFontSize(Integer aiAlternativesFontSize) {
        this.aiAlternativesFontSize = aiAlternativesFontSize;
    }

    public Integer getCodeAnalysisFontSize() {
        return codeAnalysisFontSize;
    }

    public void setCodeAnalysisFontSize(Integer codeAnalysisFontSize) {
        this.codeAnalysisFontSize = codeAnalysisFontSize;
    }

    public Boolean getCodeAnalysisHardeningExpanded() {
        return codeAnalysisHardeningExpanded;
    }

    public void setCodeAnalysisHardeningExpanded(Boolean codeAnalysisHardeningExpanded) {
        this.codeAnalysisHardeningExpanded = codeAnalysisHardeningExpanded;
    }

    public Boolean getCodeAnalysisDiagramAutoGenerate() {
        return codeAnalysisDiagramAutoGenerate;
    }

    public void setCodeAnalysisDiagramAutoGenerate(Boolean codeAnalysisDiagramAutoGenerate) {
        this.codeAnalysisDiagramAutoGenerate = codeAnalysisDiagramAutoGenerate;
    }

    public Boolean getCodeAnalysisDiagramOptionsExpanded() {
        return codeAnalysisDiagramOptionsExpanded;
    }

    public void setCodeAnalysisDiagramOptionsExpanded(Boolean codeAnalysisDiagramOptionsExpanded) {
        this.codeAnalysisDiagramOptionsExpanded = codeAnalysisDiagramOptionsExpanded;
    }

    public Boolean getCodeAnalysisProjectDiagramVisible() {
        return codeAnalysisProjectDiagramVisible;
    }

    public void setCodeAnalysisProjectDiagramVisible(Boolean codeAnalysisProjectDiagramVisible) {
        this.codeAnalysisProjectDiagramVisible = codeAnalysisProjectDiagramVisible;
    }

    public Boolean getCodeAnalysisProposeModularization() {
        return codeAnalysisProposeModularization;
    }

    public void setCodeAnalysisProposeModularization(Boolean codeAnalysisProposeModularization) {
        this.codeAnalysisProposeModularization = codeAnalysisProposeModularization;
    }

    public Integer getWorkflowScriptFontSize() {
        return workflowScriptFontSize;
    }

    public void setWorkflowScriptFontSize(Integer workflowScriptFontSize) {
        this.workflowScriptFontSize = workflowScriptFontSize;
    }

    public String getAiCodeTextDefaultLanguage() {
        return aiCodeTextDefaultLanguage;
    }

    public void setAiCodeTextDefaultLanguage(String aiCodeTextDefaultLanguage) {
        this.aiCodeTextDefaultLanguage =
            aiCodeTextDefaultLanguage != null && !aiCodeTextDefaultLanguage.isBlank()
                ? aiCodeTextDefaultLanguage.trim()
                : null;
    }

    /** Last target language of the journal note translation; remembered across dialogs. */
    public String getSessionJournalNoteTranslationLanguage() {
        return sessionJournalNoteTranslationLanguage;
    }

    public void setSessionJournalNoteTranslationLanguage(String sessionJournalNoteTranslationLanguage) {
        this.sessionJournalNoteTranslationLanguage =
            sessionJournalNoteTranslationLanguage != null && !sessionJournalNoteTranslationLanguage.isBlank()
                ? sessionJournalNoteTranslationLanguage.trim()
                : null;
    }

    public String getSnippetTranslationTargetLanguage() {
        return snippetTranslationTargetLanguage;
    }

    public void setSnippetTranslationTargetLanguage(String snippetTranslationTargetLanguage) {
        this.snippetTranslationTargetLanguage =
            snippetTranslationTargetLanguage != null && !snippetTranslationTargetLanguage.isBlank()
                ? snippetTranslationTargetLanguage.trim()
                : null;
    }

    /** Settings → AI: which terminal actions AI chat code blocks offer. */
    public AiChatTerminalActions getAiChatTerminalActions() {
        return AiChatTerminalActions.fromId(aiChatTerminalActions);
    }

    /** @param actions the actions to store; null stores the default ({@code insert_and_run}) */
    public void setAiChatTerminalActions(AiChatTerminalActions actions) {
        this.aiChatTerminalActions = (actions != null ? actions : AiChatTerminalActions.DEFAULT).id();
    }

    public String getChatColorProfileId() {
        return chatColorProfileId;
    }

    public void setChatColorProfileId(String chatColorProfileId) {
        this.chatColorProfileId =
            chatColorProfileId != null && !chatColorProfileId.isBlank()
                ? chatColorProfileId.trim()
                : null;
    }

    public boolean isAiConfirmBeforeSend() {
        return aiConfirmBeforeSend;
    }

    public void setAiConfirmBeforeSend(boolean aiConfirmBeforeSend) {
        this.aiConfirmBeforeSend = aiConfirmBeforeSend;
    }

    public boolean isAiFeaturesEnabled() {
        return aiFeaturesEnabled;
    }

    public void setAiFeaturesEnabled(boolean aiFeaturesEnabled) {
        this.aiFeaturesEnabled = aiFeaturesEnabled;
    }

    public boolean isTerminalAgentExecutionEnabled() {
        return terminalAgentExecutionEnabled;
    }

    public void setTerminalAgentExecutionEnabled(boolean terminalAgentExecutionEnabled) {
        this.terminalAgentExecutionEnabled = terminalAgentExecutionEnabled;
    }

    public boolean isTerminalAgentConfirmMutatingCommandSets() {
        return terminalAgentConfirmMutatingCommandSets;
    }

    public void setTerminalAgentConfirmMutatingCommandSets(boolean terminalAgentConfirmMutatingCommandSets) {
        this.terminalAgentConfirmMutatingCommandSets = terminalAgentConfirmMutatingCommandSets;
    }

    /** The former AI prompt-marker setting, kept for settings files only; see {@link #defaultPromptHookEnabled}. */
    public boolean isDefaultPromptHookEnabled() {
        return defaultPromptHookEnabled;
    }

    public void setDefaultPromptHookEnabled(boolean defaultPromptHookEnabled) {
        this.defaultPromptHookEnabled = defaultPromptHookEnabled;
    }

    public boolean isTerminalAgentShowDebugMessages() {
        return terminalAgentShowDebugMessages;
    }

    public void setTerminalAgentShowDebugMessages(boolean terminalAgentShowDebugMessages) {
        this.terminalAgentShowDebugMessages = terminalAgentShowDebugMessages;
    }

    public boolean isTerminalAgentShowRuntimeMessages() {
        return terminalAgentShowRuntimeMessages;
    }

    public boolean isTerminalAgentMirrorFinalAnswerToTerminal() {
        return terminalAgentMirrorFinalAnswerToTerminal;
    }

    public void setTerminalAgentMirrorFinalAnswerToTerminal(boolean terminalAgentMirrorFinalAnswerToTerminal) {
        this.terminalAgentMirrorFinalAnswerToTerminal = terminalAgentMirrorFinalAnswerToTerminal;
    }

    public void setTerminalAgentShowRuntimeMessages(boolean terminalAgentShowRuntimeMessages) {
        this.terminalAgentShowRuntimeMessages = terminalAgentShowRuntimeMessages;
    }

    public boolean isTerminalAgentShowRunDialog() {
        return terminalAgentShowRunDialog;
    }

    public void setTerminalAgentShowRunDialog(boolean terminalAgentShowRunDialog) {
        this.terminalAgentShowRunDialog = terminalAgentShowRunDialog;
    }

    public String getTerminalAgentCommandName() {
        return terminalAgentCommandName;
    }

    public void setTerminalAgentCommandName(String terminalAgentCommandName) {
        this.terminalAgentCommandName =
            terminalAgentCommandName != null && !terminalAgentCommandName.isBlank()
                ? terminalAgentCommandName.trim()
                : "agent";
    }

    public boolean isTerminalAgentCommandNameCaseInsensitive() {
        return terminalAgentCommandNameCaseInsensitive;
    }

    public void setTerminalAgentCommandNameCaseInsensitive(boolean terminalAgentCommandNameCaseInsensitive) {
        this.terminalAgentCommandNameCaseInsensitive = terminalAgentCommandNameCaseInsensitive;
    }

    public TerminalAgentExecutionTarget getTerminalAgentExecutionTarget() {
        return terminalAgentExecutionTarget != null
            ? terminalAgentExecutionTarget
            : TerminalAgentExecutionTarget.TERMINAL_WINDOW;
    }

    public void setTerminalAgentExecutionTarget(TerminalAgentExecutionTarget terminalAgentExecutionTarget) {
        this.terminalAgentExecutionTarget = terminalAgentExecutionTarget != null
            ? terminalAgentExecutionTarget
            : TerminalAgentExecutionTarget.TERMINAL_WINDOW;
    }

    public boolean isTerminalAgentRememberPanelLayout() {
        return terminalAgentRememberPanelLayout;
    }

    public void setTerminalAgentRememberPanelLayout(boolean terminalAgentRememberPanelLayout) {
        this.terminalAgentRememberPanelLayout = terminalAgentRememberPanelLayout;
    }

    public Double getTerminalAgentPanelHeight() {
        return terminalAgentPanelHeight;
    }

    public void setTerminalAgentPanelHeight(Double terminalAgentPanelHeight) {
        this.terminalAgentPanelHeight = isPositiveFinite(terminalAgentPanelHeight)
            ? terminalAgentPanelHeight
            : null;
    }

    public Double getTerminalAgentPanelFontSize() {
        return terminalAgentPanelFontSize;
    }

    public void setTerminalAgentPanelFontSize(Double terminalAgentPanelFontSize) {
        this.terminalAgentPanelFontSize = isPositiveFinite(terminalAgentPanelFontSize)
            ? terminalAgentPanelFontSize
            : null;
    }

    public Double getTerminalAgentPlanFontSize() {
        return terminalAgentPlanFontSize;
    }

    public void setTerminalAgentPlanFontSize(Double terminalAgentPlanFontSize) {
        this.terminalAgentPlanFontSize = isPositiveFinite(terminalAgentPlanFontSize)
            ? terminalAgentPlanFontSize
            : null;
    }

    public boolean isTerminalAgentPanelKeepCollapsed() {
        return terminalAgentPanelKeepCollapsed;
    }

    public void setTerminalAgentPanelKeepCollapsed(boolean terminalAgentPanelKeepCollapsed) {
        this.terminalAgentPanelKeepCollapsed = terminalAgentPanelKeepCollapsed;
    }

    /** Placement of the AI-agent activity panel: "BOTTOM" (default), "LEFT" or "RIGHT". */
    public String getAiAgentPanelPlacement() {
        return aiAgentPanelPlacement != null ? aiAgentPanelPlacement : "BOTTOM";
    }

    public void setAiAgentPanelPlacement(String aiAgentPanelPlacement) {
        this.aiAgentPanelPlacement = aiAgentPanelPlacement;
    }

    /**
     * Allowed range and default for the docked AI-agent side-panel width. This is the single source
     * of truth for the bounds; {@code AiAgentPanelDockManager} derives its constants from these so the
     * two cannot drift apart.
     */
    public static final double AI_AGENT_PANEL_MIN_WIDTH = 200.0;
    public static final double AI_AGENT_PANEL_MAX_WIDTH = 600.0;
    public static final double AI_AGENT_PANEL_DEFAULT_WIDTH = 320.0;

    /** Docked AI-agent side-panel width, clamped to the allowed range (default 320). */
    public double getAiAgentPanelSideWidth() {
        double value = aiAgentPanelSideWidth != null ? aiAgentPanelSideWidth : AI_AGENT_PANEL_DEFAULT_WIDTH;
        return Math.max(AI_AGENT_PANEL_MIN_WIDTH, Math.min(value, AI_AGENT_PANEL_MAX_WIDTH));
    }

    public void setAiAgentPanelSideWidth(double width) {
        this.aiAgentPanelSideWidth = Math.max(AI_AGENT_PANEL_MIN_WIDTH, Math.min(width, AI_AGENT_PANEL_MAX_WIDTH));
    }

    /** Id of the default KI-Agent design combination, or {@code null} for the built-in standard. */
    public String getAiAgentDesignDefaultId() {
        return aiAgentDesignDefaultId != null && !aiAgentDesignDefaultId.isBlank()
            ? aiAgentDesignDefaultId.trim() : null;
    }

    public void setAiAgentDesignDefaultId(String aiAgentDesignDefaultId) {
        String trimmed = aiAgentDesignDefaultId != null ? aiAgentDesignDefaultId.trim() : "";
        this.aiAgentDesignDefaultId = trimmed.isEmpty() ? null : trimmed;
    }

    /**
     * The user's own KI-Agent design combinations, as a copy in stored order. Entries without an id are
     * skipped, and of two entries with the same id the first wins.
     */
    public java.util.List<de.kortty.agentdesign.AgentDesignCombination> getAiAgentDesignCombinations() {
        java.util.List<de.kortty.agentdesign.AgentDesignCombination> result = new java.util.ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        if (aiAgentDesignCombinations != null) {
            for (AgentDesignCombinationEntry entry : aiAgentDesignCombinations) {
                de.kortty.agentdesign.AgentDesignCombination combination = entry != null ? entry.toCombination() : null;
                if (combination != null && seen.add(combination.id())) {
                    result.add(combination);
                }
            }
        }
        return result;
    }

    /** Replaces the user's own combinations; built-in ones in {@code combinations} are not stored. */
    public void setAiAgentDesignCombinations(java.util.List<de.kortty.agentdesign.AgentDesignCombination> combinations) {
        java.util.List<AgentDesignCombinationEntry> entries = new java.util.ArrayList<>();
        if (combinations != null) {
            for (de.kortty.agentdesign.AgentDesignCombination combination : combinations) {
                if (combination != null && !combination.builtIn()) {
                    entries.add(new AgentDesignCombinationEntry(combination));
                }
            }
        }
        aiAgentDesignCombinations = entries.isEmpty() ? null : entries;
    }

    public static final int AI_AGENT_DESIGN_AUTO_HIDE_DEFAULT_SECONDS = 6;
    public static final int AI_AGENT_DESIGN_AUTO_HIDE_MAX_SECONDS = 60;

    /** Seconds the KI-Agent status bar stays after a run ends; 0 keeps it until the next run. */
    public int getAiAgentDesignAutoHideSeconds() {
        int value = aiAgentDesignAutoHideSeconds != null
            ? aiAgentDesignAutoHideSeconds : AI_AGENT_DESIGN_AUTO_HIDE_DEFAULT_SECONDS;
        return Math.max(0, Math.min(value, AI_AGENT_DESIGN_AUTO_HIDE_MAX_SECONDS));
    }

    public void setAiAgentDesignAutoHideSeconds(int seconds) {
        int clamped = Math.max(0, Math.min(seconds, AI_AGENT_DESIGN_AUTO_HIDE_MAX_SECONDS));
        this.aiAgentDesignAutoHideSeconds = clamped == AI_AGENT_DESIGN_AUTO_HIDE_DEFAULT_SECONDS ? null : clamped;
    }

    public boolean isAiAgentDesignReducedAnimations() {
        return aiAgentDesignReducedAnimations;
    }

    public void setAiAgentDesignReducedAnimations(boolean aiAgentDesignReducedAnimations) {
        this.aiAgentDesignReducedAnimations = aiAgentDesignReducedAnimations;
    }

    /**
     * Allowed range and default for the docked live session-journal panel width. Single source of
     * truth; {@code SessionJournalLivePanelDockManager} derives its constants from these.
     * These are plain String/Double fields on this class, so no JAXBContext change in
     * {@code GlobalSettingsManager} is needed.
     */
    public static final double JOURNAL_LIVE_PANEL_MIN_WIDTH = 240.0;
    // Generous: the panel shows a full journal page with timeline cards and log excerpts, and on
    // a wide display a reader may well want it larger than the terminal beside it.
    public static final double JOURNAL_LIVE_PANEL_MAX_WIDTH = 1600.0;
    public static final double JOURNAL_LIVE_PANEL_DEFAULT_WIDTH = 380.0;

    /** Live session-journal panel placement: "HIDDEN" (default), "LEFT" or "RIGHT". */
    public String getJournalLivePanelPlacement() {
        return journalLivePanelPlacement != null ? journalLivePanelPlacement : "HIDDEN";
    }

    public void setJournalLivePanelPlacement(String journalLivePanelPlacement) {
        this.journalLivePanelPlacement = journalLivePanelPlacement;
    }

    /** Docked live session-journal panel width, clamped to the allowed range (default 380). */
    public double getJournalLivePanelWidth() {
        double value = journalLivePanelWidth != null ? journalLivePanelWidth : JOURNAL_LIVE_PANEL_DEFAULT_WIDTH;
        return Math.max(JOURNAL_LIVE_PANEL_MIN_WIDTH, Math.min(value, JOURNAL_LIVE_PANEL_MAX_WIDTH));
    }

    public void setJournalLivePanelWidth(double width) {
        this.journalLivePanelWidth = Math.max(JOURNAL_LIVE_PANEL_MIN_WIDTH, Math.min(width, JOURNAL_LIVE_PANEL_MAX_WIDTH));
    }

    /**
     * Allowed range and default for the docked file-browser sidebar width. Kept in sync with
     * {@code LocalFileBrowserManager}'s clamp and {@code MainWindow}'s FILE_BROWSER_* constants
     * so the persisted value never diverges from what the UI enforces.
     */
    public static final double FILE_BROWSER_MIN_WIDTH = 280.0;
    public static final double FILE_BROWSER_MAX_WIDTH = 900.0;
    public static final double FILE_BROWSER_DEFAULT_WIDTH = 380.0;

    /** File-browser sidebar placement: "HIDDEN" (default), "LEFT" or "RIGHT". */
    public String getFileBrowserPosition() {
        return fileBrowserPosition != null ? fileBrowserPosition : "HIDDEN";
    }

    public void setFileBrowserPosition(String fileBrowserPosition) {
        this.fileBrowserPosition = fileBrowserPosition;
    }

    /** Docked file-browser sidebar width, clamped to the allowed range (default 380). */
    public double getFileBrowserWidth() {
        double value = fileBrowserWidth != null ? fileBrowserWidth : FILE_BROWSER_DEFAULT_WIDTH;
        return Math.max(FILE_BROWSER_MIN_WIDTH, Math.min(value, FILE_BROWSER_MAX_WIDTH));
    }

    public void setFileBrowserWidth(double width) {
        this.fileBrowserWidth = Math.max(FILE_BROWSER_MIN_WIDTH, Math.min(width, FILE_BROWSER_MAX_WIDTH));
    }

    public boolean isFileBrowserShowHidden() {
        return fileBrowserShowHidden;
    }

    public void setFileBrowserShowHidden(boolean fileBrowserShowHidden) {
        this.fileBrowserShowHidden = fileBrowserShowHidden;
    }

    /** Last directory the file browser was rooted at; null or blank means the user's home. */
    public String getFileBrowserLastRoot() {
        return fileBrowserLastRoot;
    }

    public void setFileBrowserLastRoot(String fileBrowserLastRoot) {
        this.fileBrowserLastRoot = fileBrowserLastRoot;
    }

    public boolean isTerminalAgentPanelExpandAll() {
        return terminalAgentPanelExpandAll;
    }

    public void setTerminalAgentPanelExpandAll(boolean terminalAgentPanelExpandAll) {
        this.terminalAgentPanelExpandAll = terminalAgentPanelExpandAll;
    }

    public boolean isAiSnippetEditorAdditionalInstructionsEnabled() {
        return aiSnippetEditorAdditionalInstructionsEnabled;
    }

    public void setAiSnippetEditorAdditionalInstructionsEnabled(boolean aiSnippetEditorAdditionalInstructionsEnabled) {
        this.aiSnippetEditorAdditionalInstructionsEnabled = aiSnippetEditorAdditionalInstructionsEnabled;
    }

    public int getAiSnippetAlternativeSolutionCount() {
        return aiSnippetAlternativeSolutionCount != null && aiSnippetAlternativeSolutionCount > 0
            ? Math.min(aiSnippetAlternativeSolutionCount, 10)
            : 3;
    }

    public void setAiSnippetAlternativeSolutionCount(Integer aiSnippetAlternativeSolutionCount) {
        if (aiSnippetAlternativeSolutionCount == null) {
            this.aiSnippetAlternativeSolutionCount = 3;
            return;
        }
        this.aiSnippetAlternativeSolutionCount = Math.max(1, Math.min(aiSnippetAlternativeSolutionCount, 10));
    }

    public void initializeAiConfiguration() {
        if (aiProfiles == null) {
            aiProfiles = new java.util.ArrayList<>();
        }
        if (aiSkills == null) {
            aiSkills = new java.util.ArrayList<>();
        }
        migrateFromLegacyAiConfiguration();
        normalizeAiProfiles();
        normalizeAiSkills();
        normalizeAiInternetConfiguration();
        if (terminalAgentCommandName == null || terminalAgentCommandName.isBlank()) {
            terminalAgentCommandName = "agent";
        }
        if (terminalAgentExecutionTarget == null) {
            terminalAgentExecutionTarget = TerminalAgentExecutionTarget.TERMINAL_WINDOW;
        }
        if (!isPositiveFinite(terminalAgentPanelHeight)) {
            terminalAgentPanelHeight = null;
        }
        if (!isPositiveFinite(terminalAgentPanelFontSize)) {
            terminalAgentPanelFontSize = null;
        }
        if (!isPositiveFinite(terminalAgentPlanFontSize)) {
            terminalAgentPlanFontSize = null;
        }
        if (aiSnippetAlternativeSolutionCount == null || aiSnippetAlternativeSolutionCount <= 0) {
            aiSnippetAlternativeSolutionCount = 3;
        } else if (aiSnippetAlternativeSolutionCount > 10) {
            aiSnippetAlternativeSolutionCount = 10;
        }
    }

    public void migrateFromLegacyAiConfiguration() {
        if ((aiProfiles == null || aiProfiles.isEmpty()) && hasLegacyAiConfiguration()) {
            AiProfile legacyProfile = new AiProfile();
            legacyProfile.setId("legacy-default");
            legacyProfile.setName("Default");
            legacyProfile.setApiUrl(aiApiUrl);
            legacyProfile.setModel(aiModel);
            legacyProfile.setEncryptedApiKey(encryptedAiApiKey);
            legacyProfile.setMaxSelectionChars(AiProfile.DEFAULT_MAX_SELECTION_CHARS);
            aiProfiles = new java.util.ArrayList<>();
            aiProfiles.add(legacyProfile);
            aiApiUrl = null;
            aiModel = null;
            encryptedAiApiKey = null;
        }
    }

    private void normalizeAiProfiles() {
        if (aiProfiles == null) {
            defaultAiProfileId = null;
            return;
        }
        for (AiProfile profile : aiProfiles) {
            if (profile != null && (profile.getMaxSelectionChars() == null || profile.getMaxSelectionChars() <= 0)) {
                profile.setMaxSelectionChars(AiProfile.DEFAULT_MAX_SELECTION_CHARS);
            }
            if (profile != null && profile.getInternetAccessMode() == null) {
                profile.setInternetAccessMode(AiInternetAccessMode.DISABLED);
            }
            if (profile != null) {
                profile.setModelSelectionMode(profile.getModelSelectionMode());
                profile.setDiscoveredReasoningEfforts(profile.getDiscoveredReasoningEfforts());
            }
        }
        if (defaultAiProfileId != null && aiProfiles.stream()
            .filter(profile -> profile != null && profile.getId() != null && !profile.getId().isBlank())
            .noneMatch(profile -> defaultAiProfileId.equals(profile.getId()))) {
            defaultAiProfileId = null;
        }
        if (securityCheckAiProfileId != null && aiProfiles.stream()
            .filter(profile -> profile != null && profile.getId() != null && !profile.getId().isBlank())
            .noneMatch(profile -> securityCheckAiProfileId.equals(profile.getId()))) {
            securityCheckAiProfileId = null;
        }
        if (textAiProfileId != null && aiProfiles.stream()
            .filter(profile -> profile != null && profile.getId() != null && !profile.getId().isBlank())
            .noneMatch(profile -> textAiProfileId.equals(profile.getId()))) {
            textAiProfileId = null;
        }
        if (codingAiProfileId != null && aiProfiles.stream()
            .filter(profile -> profile != null && profile.getId() != null && !profile.getId().isBlank())
            .noneMatch(profile -> codingAiProfileId.equals(profile.getId()))) {
            codingAiProfileId = null;
        }
        ragEmbeddingModelId = normalizeOptionalString(ragEmbeddingModelId);
        encryptedHuggingFaceToken = normalizeOptionalString(encryptedHuggingFaceToken);
        if (llamaRuntimeUpdatePolicy == null) {
            llamaRuntimeUpdatePolicy = LlamaRuntimeUpdatePolicy.NOTIFY;
        }
        if (preferredLlamaRuntimeBackend == null) {
            preferredLlamaRuntimeBackend = LlamaBackend.AUTO;
        }
    }

    private void normalizeAiSkills() {
        if (aiSkills == null) {
            aiSkills = new java.util.ArrayList<>();
            return;
        }
        java.util.List<AiSkill> normalized = new java.util.ArrayList<>();
        for (AiSkill skill : aiSkills) {
            if (skill == null) {
                continue;
            }
            skill.stripUnstorableText();
            skill.ensureId();
            AiSkillTarget target = skill.getTarget();
            skill.setTarget(target != null ? target : AiSkillTarget.BOTH);
            skill.setTags(skill.getTags());
            skill.setBuiltinId(skill.getBuiltinId());
            if (!skill.isBuiltin()) {
                // User skills can never be hidden or carry delivery metadata; repairs hand-edited XML.
                skill.setHidden(false);
                skill.setBuiltinBaseline(null);
                skill.setBuiltinTopics(java.util.List.of());
            } else if (skill.getBuiltinBaseline() != null) {
                AiSkillBuiltinBaseline baseline = skill.getBuiltinBaseline();
                baseline.setTarget(baseline.getTarget());
                baseline.setVersion(baseline.getVersion());
            }
            if (skill.isBuiltin()) {
                // A built-in is delivered by korTTY, never imported; repairs hand-edited XML.
                skill.setExternalSource(null);
            }
            normalized.add(skill);
        }
        aiSkills = normalized;
    }

    private void normalizeAiSkillProviders() {
        java.util.List<AiSkillProvider> normalized = new java.util.ArrayList<>();
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (AiSkillProvider provider : aiSkillProviders) {
            if (provider == null) {
                continue;
            }
            provider.stripUnstorableText();
            provider.setId(provider.getId());
            if (!ids.add(provider.getId())) {
                provider.setId(null);
                ids.add(provider.getId());
            }
            provider.setType(provider.getType());
            provider.setAuth(provider.getAuth());
            normalized.add(provider);
        }
        aiSkillProviders = normalized;
    }

    private void normalizeAiInternetConfiguration() {
        aiRequestTimeoutMinutes = aiRequestTimeoutMinutes != null && aiRequestTimeoutMinutes > 0
            ? aiRequestTimeoutMinutes
            : 0;
        aiSearxngUrl = normalizeOptionalString(aiSearxngUrl);
        aiWizardScanHosts = normalizeOptionalString(aiWizardScanHosts);
        aiTavilyMcpServerLabel = nonBlank(aiTavilyMcpServerLabel, "tavily");
        aiBrightDataMcpServerLabel = nonBlank(aiBrightDataMcpServerLabel, "bright-data");
        aiBraveSearchMcpPluginId = normalizeOptionalString(aiBraveSearchMcpPluginId);
        aiSearxngMcpPluginId = normalizeOptionalString(aiSearxngMcpPluginId);
        aiLmStudioToolpackMcpPluginId = normalizeOptionalString(aiLmStudioToolpackMcpPluginId);
    }

    private boolean hasLegacyAiConfiguration() {
        return (aiApiUrl != null && !aiApiUrl.isBlank() && !DEFAULT_AI_API_URL.equals(aiApiUrl.trim()))
            || (aiModel != null && !aiModel.isBlank())
            || (encryptedAiApiKey != null && !encryptedAiApiKey.isBlank());
    }

    private boolean isPositiveFinite(Double value) {
        return value != null && Double.isFinite(value) && value > 0.0;
    }

    private String normalizeOptionalString(String value) {
        return value != null && !value.isBlank() ? value.trim() : null;
    }

    private String nonBlank(String value, String fallback) {
        return value != null && !value.isBlank() ? value.trim() : fallback;
    }
    
    public ConnectionSettings getDefaultTerminalSettings() {
        if (defaultTerminalSettings == null) {
            defaultTerminalSettings = new ConnectionSettings();
        }
        return defaultTerminalSettings;
    }
    
    public void setDefaultTerminalSettings(ConnectionSettings defaultTerminalSettings) {
        this.defaultTerminalSettings = defaultTerminalSettings;
    }

    /**
     * Whether the terminal cursor blinks. Falls back to the flag encoded in the stored terminal
     * settings for a file written before this field existed, so an old "off" choice survives the
     * upgrade.
     */
    public boolean isTerminalCursorBlink() {
        if (terminalCursorBlink != null) {
            return terminalCursorBlink;
        }
        return de.kortty.core.TerminalCursorBlink.isBlinking(getDefaultTerminalSettings().getCursorStyle());
    }

    /** The raw stored choice; {@code null} when this settings file predates the field. */
    public Boolean getTerminalCursorBlink() {
        return terminalCursorBlink;
    }

    public void setTerminalCursorBlink(Boolean terminalCursorBlink) {
        this.terminalCursorBlink = terminalCursorBlink;
    }

    /** Whether the stored global terminal encoding applies; {@code false} for older settings files. */
    public boolean isTerminalEncodingConfirmed() {
        return terminalEncodingConfirmed;
    }

    public void setTerminalEncodingConfirmed(boolean terminalEncodingConfirmed) {
        this.terminalEncodingConfirmed = terminalEncodingConfirmed;
    }
    
    public ConnectionSettings getLastQuickConnectTerminalSettings() {
        return lastQuickConnectTerminalSettings;
    }
    
    public void setLastQuickConnectTerminalSettings(ConnectionSettings lastQuickConnectTerminalSettings) {
        this.lastQuickConnectTerminalSettings = lastQuickConnectTerminalSettings;
    }

    public Double getLastQuickConnectTerminalEffectAnimationSpeed() {
        return lastQuickConnectTerminalEffectAnimationSpeed;
    }

    public void setLastQuickConnectTerminalEffectAnimationSpeed(Double lastQuickConnectTerminalEffectAnimationSpeed) {
        this.lastQuickConnectTerminalEffectAnimationSpeed = lastQuickConnectTerminalEffectAnimationSpeed;
    }

    public boolean isTerminalEffectsEnabled() {
        return terminalEffectsEnabled;
    }

    public void setTerminalEffectsEnabled(boolean terminalEffectsEnabled) {
        this.terminalEffectsEnabled = terminalEffectsEnabled;
    }
    
    public Integer getLastQuickConnectTimeout() {
        return lastQuickConnectTimeout;
    }
    
    public void setLastQuickConnectTimeout(Integer lastQuickConnectTimeout) {
        this.lastQuickConnectTimeout = lastQuickConnectTimeout;
    }
    
    public Integer getLastQuickConnectRetries() {
        return lastQuickConnectRetries;
    }
    
    public void setLastQuickConnectRetries(Integer lastQuickConnectRetries) {
        this.lastQuickConnectRetries = lastQuickConnectRetries;
    }
    
    public boolean isConnectionRetriesEnabled() {
        return connectionRetriesEnabled;
    }
    
    public void setConnectionRetriesEnabled(boolean connectionRetriesEnabled) {
        this.connectionRetriesEnabled = connectionRetriesEnabled;
    }

    public boolean isAutoReconnectEnabled() {
        return autoReconnectEnabled;
    }

    public void setAutoReconnectEnabled(boolean autoReconnectEnabled) {
        this.autoReconnectEnabled = autoReconnectEnabled;
    }
    
    public boolean isHostKeyCheckDisabledForAllConnections() {
        return hostKeyCheckDisabledForAllConnections;
    }

    public void setHostKeyCheckDisabledForAllConnections(boolean value) {
        this.hostKeyCheckDisabledForAllConnections = value;
    }

    public java.util.List<CustomOsBadge> getCustomOsBadges() {
        if (customOsBadges == null) {
            customOsBadges = new java.util.ArrayList<>();
        }
        return customOsBadges;
    }

    public void setCustomOsBadges(java.util.List<CustomOsBadge> badges) {
        this.customOsBadges = badges;
    }

    public java.util.List<String> getFavoriteConnectionIds() {
        if (favoriteConnectionIds == null) {
            favoriteConnectionIds = new java.util.ArrayList<>();
        }
        return favoriteConnectionIds;
    }

    public void setFavoriteConnectionIds(java.util.List<String> ids) {
        this.favoriteConnectionIds = ids;
    }

    /** Whether the connection with {@code id} is a favorite. */
    public boolean isFavoriteConnection(String id) {
        return id != null && favoriteConnectionIds != null && favoriteConnectionIds.contains(id);
    }

    public java.util.List<String> getHostKeyCheckDisabledGroups() {
        if (hostKeyCheckDisabledGroups == null) {
            hostKeyCheckDisabledGroups = new java.util.ArrayList<>();
        }
        return hostKeyCheckDisabledGroups;
    }

    public void setHostKeyCheckDisabledGroups(java.util.List<String> groups) {
        this.hostKeyCheckDisabledGroups = groups;
    }

    /** Whether {@code group}'s host-key verification is relaxed (exact-name match). */
    public boolean isHostKeyCheckDisabledForGroup(String group) {
        return group != null && !group.isBlank() && getHostKeyCheckDisabledGroups().contains(group);
    }

    public void setHostKeyCheckDisabledForGroup(String group, boolean disabled) {
        if (group == null || group.isBlank()) {
            return;
        }
        java.util.List<String> groups = getHostKeyCheckDisabledGroups();
        if (disabled) {
            if (!groups.contains(group)) {
                groups.add(group);
            }
        } else {
            groups.remove(group);
        }
    }

    public java.util.List<String> getAccessReasonHistory() {
        if (accessReasonHistory == null) {
            accessReasonHistory = new java.util.ArrayList<>();
        }
        return accessReasonHistory;
    }
    
    public void setAccessReasonHistory(java.util.List<String> accessReasonHistory) {
        this.accessReasonHistory = accessReasonHistory;
    }
    
    /**
     * Adds a new access reason to the history (keeps max 5 entries). Like every history adder, it skips
     * text this file cannot hold ({@link XmlStorableText}): the entry is merely not remembered, where
     * written it would keep every setting from loading.
     */
    public void addAccessReason(String reason) {
        if (reason == null || reason.trim().isEmpty() || !XmlStorableText.isStorable(reason)) {
            return;
        }
        java.util.List<String> history = getAccessReasonHistory();
        // Remove if already exists (to move to front)
        history.remove(reason);
        // Add at front
        history.add(0, reason);
        // Keep only last 5
        while (history.size() > 5) {
            history.remove(history.size() - 1);
        }
    }

    public java.util.List<String> getAiPromptHistory() {
        if (aiPromptHistory == null) {
            aiPromptHistory = new java.util.ArrayList<>();
        }
        return aiPromptHistory;
    }

    public void setAiPromptHistory(java.util.List<String> aiPromptHistory) {
        this.aiPromptHistory = aiPromptHistory;
    }

    /** Records an AI prompt: deduplicated, newest first, capped at 10; text this file cannot hold is skipped. */
    public void addAiPromptHistoryEntry(String prompt) {
        if (prompt == null || prompt.trim().isEmpty() || !XmlStorableText.isStorable(prompt)) {
            return;
        }
        java.util.List<String> history = getAiPromptHistory();
        String normalized = prompt.trim();
        history.remove(normalized);
        history.add(0, normalized);
        while (history.size() > 10) {
            history.remove(history.size() - 1);
        }
    }

    public void clearAiPromptHistory() {
        getAiPromptHistory().clear();
    }

    public java.util.List<String> getGuideAskHistory() {
        if (guideAskHistory == null) {
            guideAskHistory = new java.util.ArrayList<>();
        }
        return guideAskHistory;
    }

    public void setGuideAskHistory(java.util.List<String> guideAskHistory) {
        this.guideAskHistory = guideAskHistory;
    }

    /**
     * Records a guide AI-search question: deduplicated, newest first, capped at 10 entries; text this
     * file cannot hold ({@link XmlStorableText}) is skipped.
     */
    public void addGuideAskHistoryEntry(String question) {
        if (question == null || question.trim().isEmpty() || !XmlStorableText.isStorable(question)) {
            return;
        }
        java.util.List<String> history = getGuideAskHistory();
        String normalized = question.trim();
        history.remove(normalized);
        history.add(0, normalized);
        while (history.size() > 10) {
            history.remove(history.size() - 1);
        }
    }

    /** The project files File → Open Recent remembers, newest first; never {@code null}, a copy. */
    public java.util.List<String> getRecentProjectPaths() {
        return recentProjectPaths == null ? java.util.List.of()
                : recentProjectPaths.stream().filter(java.util.Objects::nonNull).toList();
    }

    public void setRecentProjectPaths(java.util.List<String> recentProjectPaths) {
        this.recentProjectPaths = recentProjectPaths == null ? null : new java.util.ArrayList<>(recentProjectPaths);
    }

    public long getOpenRecentClearedAt() {
        return openRecentClearedAt;
    }

    public void setOpenRecentClearedAt(long openRecentClearedAt) {
        this.openRecentClearedAt = Math.max(0L, openRecentClearedAt);
    }

    /** What korTTY does at startup with the previous session; never null. */
    public SessionRestoreMode getSessionRestoreMode() {
        return SessionRestoreMode.fromId(sessionRestoreMode);
    }

    /** @param sessionRestoreMode the mode to store; null stores the default ({@code ask}) */
    public void setSessionRestoreMode(SessionRestoreMode sessionRestoreMode) {
        this.sessionRestoreMode = (sessionRestoreMode != null ? sessionRestoreMode : SessionRestoreMode.DEFAULT).id();
    }

    /** Whether a clean exit keeps the saved output of each terminal pane. Off by default. */
    public boolean isSessionRestoreScrollback() {
        return sessionRestoreScrollback;
    }

    public void setSessionRestoreScrollback(boolean sessionRestoreScrollback) {
        this.sessionRestoreScrollback = sessionRestoreScrollback;
    }

    /** The lines of output kept per pane, within 100 to 5000; 1000 when never set. */
    public int getSessionRestoreScrollbackLines() {
        return de.kortty.core.ScrollbackSnapshotCodec.clampLines(sessionRestoreScrollbackLines != null
            ? sessionRestoreScrollbackLines : de.kortty.core.ScrollbackSnapshotCodec.DEFAULT_LINES);
    }

    public void setSessionRestoreScrollbackLines(int lines) {
        this.sessionRestoreScrollbackLines = de.kortty.core.ScrollbackSnapshotCodec.clampLines(lines);
    }

    public java.util.List<String> getWorkflowInstructionsHistory() {
        if (workflowInstructionsHistory == null) {
            workflowInstructionsHistory = new java.util.ArrayList<>();
        }
        return workflowInstructionsHistory;
    }

    public void setWorkflowInstructionsHistory(java.util.List<String> workflowInstructionsHistory) {
        this.workflowInstructionsHistory = workflowInstructionsHistory;
    }

    /**
     * Records a workflow-generator instruction: deduplicated, newest first, capped at 10 entries; text
     * this file cannot hold ({@link XmlStorableText}) is skipped.
     */
    public void addWorkflowInstructionsHistoryEntry(String instructions) {
        if (instructions == null || instructions.trim().isEmpty() || !XmlStorableText.isStorable(instructions)) {
            return;
        }
        java.util.List<String> history = getWorkflowInstructionsHistory();
        String normalized = instructions.trim();
        history.remove(normalized);
        history.add(0, normalized);
        while (history.size() > 10) {
            history.remove(history.size() - 1);
        }
    }

    public int getTerminalAgentInputHistorySize() {
        return terminalAgentInputHistorySize != null && terminalAgentInputHistorySize > 0
            ? Math.max(5, Math.min(terminalAgentInputHistorySize, 100))
            : 20;
    }

    public void setTerminalAgentInputHistorySize(Integer terminalAgentInputHistorySize) {
        if (terminalAgentInputHistorySize == null) {
            this.terminalAgentInputHistorySize = 20;
            return;
        }
        this.terminalAgentInputHistorySize = Math.max(5, Math.min(terminalAgentInputHistorySize, 100));
    }

    /** Returns the remembered prompts, newest first (without timestamps). */
    public java.util.List<String> getTerminalAgentInputHistory() {
        java.util.List<String> prompts = new java.util.ArrayList<>();
        for (TerminalAgentInputHistoryEntry entry : getTerminalAgentInputHistoryEntries()) {
            if (entry != null && entry.getPrompt() != null) {
                prompts.add(entry.getPrompt());
            }
        }
        return prompts;
    }

    /** Returns the remembered prompt entries (prompt + last-used timestamp), newest first. */
    public java.util.List<TerminalAgentInputHistoryEntry> getTerminalAgentInputHistoryEntries() {
        if (terminalAgentInputHistory == null) {
            terminalAgentInputHistory = new java.util.ArrayList<>();
        }
        return terminalAgentInputHistory;
    }

    public void setTerminalAgentInputHistory(java.util.List<TerminalAgentInputHistoryEntry> terminalAgentInputHistory) {
        this.terminalAgentInputHistory = terminalAgentInputHistory;
    }

    /** Adds a terminal agent prompt to the front of the history (deduped), capped at the configured size. */
    public void addTerminalAgentInput(String prompt) {
        addTerminalAgentInput(prompt, System.currentTimeMillis());
    }

    /**
     * Adds a terminal agent prompt to the front of the history, recording {@code whenMillis} as its
     * last-used time. Entries are de-duplicated by prompt text only: running the same prompt again
     * moves it to the front and refreshes its timestamp instead of creating a duplicate. The list is
     * capped at the configured size. A prompt this file cannot hold ({@link XmlStorableText}) is not
     * remembered: unlike a text field, a bracketed paste or the shell hook's OSC sequence (which a remote
     * host can print) hands over control characters as they are.
     */
    public void addTerminalAgentInput(String prompt, long whenMillis) {
        if (prompt == null || prompt.trim().isEmpty() || !XmlStorableText.isStorable(prompt)) {
            return;
        }
        String normalized = prompt.trim();
        java.util.List<TerminalAgentInputHistoryEntry> history = getTerminalAgentInputHistoryEntries();
        history.removeIf(entry -> entry == null || normalized.equals(promptKey(entry)));
        history.add(0, new TerminalAgentInputHistoryEntry(normalized, whenMillis));
        int max = getTerminalAgentInputHistorySize();
        while (history.size() > max) {
            history.remove(history.size() - 1);
        }
    }

    /**
     * Removes the terminal agent prompt-history entry whose prompt text matches {@code prompt}
     * (compared trimmed). Returns {@code true} if an entry was removed.
     */
    public boolean removeTerminalAgentInput(String prompt) {
        if (prompt == null) {
            return false;
        }
        String normalized = prompt.trim();
        if (normalized.isEmpty()) {
            return false;
        }
        return getTerminalAgentInputHistoryEntries()
            .removeIf(entry -> entry == null || normalized.equals(promptKey(entry)));
    }

    /** Removes every remembered terminal agent prompt from the input history. */
    public void clearTerminalAgentInputHistory() {
        getTerminalAgentInputHistoryEntries().clear();
    }

    /** Persisted width of the TAB history popup, clamped to a sane range (default 460). */
    public int getTerminalAgentHistoryPopupWidth() {
        int v = terminalAgentHistoryPopupWidth != null ? terminalAgentHistoryPopupWidth : 460;
        return Math.max(280, Math.min(v, 1400));
    }

    public void setTerminalAgentHistoryPopupWidth(Integer width) {
        this.terminalAgentHistoryPopupWidth = width == null ? null : Math.max(280, Math.min(width, 1400));
    }

    /** Persisted height of the TAB history popup, clamped to a sane range (default 260). */
    public int getTerminalAgentHistoryPopupHeight() {
        int v = terminalAgentHistoryPopupHeight != null ? terminalAgentHistoryPopupHeight : 260;
        return Math.max(120, Math.min(v, 900));
    }

    public void setTerminalAgentHistoryPopupHeight(Integer height) {
        this.terminalAgentHistoryPopupHeight = height == null ? null : Math.max(120, Math.min(height, 900));
    }

    /**
     * Dedup/match key for a history entry: the trimmed prompt text (or {@code null}). Comparing on the
     * trimmed value keeps add and remove symmetric even for legacy/externally-edited entries whose
     * stored prompt carries surrounding whitespace.
     */
    private static String promptKey(TerminalAgentInputHistoryEntry entry) {
        if (entry == null || entry.getPrompt() == null) {
            return null;
        }
        return entry.getPrompt().trim();
    }

    /**
     * Gets the SFTP Manager auto-close timeout in minutes.
     * @return Timeout in minutes, or null/0 if disabled
     */
    public Integer getSftpAutoCloseMinutes() {
        return sftpAutoCloseMinutes;
    }
    
    /**
     * Sets the SFTP Manager auto-close timeout in minutes.
     * @param sftpAutoCloseMinutes Timeout in minutes, or null/0 to disable
     */
    public void setSftpAutoCloseMinutes(Integer sftpAutoCloseMinutes) {
        this.sftpAutoCloseMinutes = sftpAutoCloseMinutes;
    }
    
    /**
     * Gets the default path for remote ZIP creation.
     * @return Default path (default: /tmp)
     */
    public String getSftpDefaultZipPath() {
        return sftpDefaultZipPath != null ? sftpDefaultZipPath : "/tmp";
    }
    
    /**
     * Sets the default path for remote ZIP creation.
     * @param sftpDefaultZipPath Default path for ZIP files
     */
    public void setSftpDefaultZipPath(String sftpDefaultZipPath) {
        this.sftpDefaultZipPath = sftpDefaultZipPath;
    }
    
    /**
     * Gets the default compression level for ZIP creation (0-9).
     * @return Compression level (default: 6)
     */
    public Integer getSftpDefaultZipCompression() {
        return sftpDefaultZipCompression != null ? sftpDefaultZipCompression : 6;
    }
    
    /**
     * Sets the default compression level for ZIP creation.
     * @param sftpDefaultZipCompression Compression level (0-9)
     */
    public void setSftpDefaultZipCompression(Integer sftpDefaultZipCompression) {
        this.sftpDefaultZipCompression = sftpDefaultZipCompression;
    }

    /** Whether the SFTP manager's local panel lists hidden entries (default: yes). */
    public boolean isSftpShowHiddenLocal() {
        return sftpShowHiddenLocal == null || sftpShowHiddenLocal;
    }

    public void setSftpShowHiddenLocal(boolean show) {
        this.sftpShowHiddenLocal = show;
    }

    /** Whether the SFTP manager's server panel lists hidden entries (default: yes). */
    public boolean isSftpShowHiddenRemote() {
        return sftpShowHiddenRemote == null || sftpShowHiddenRemote;
    }

    public void setSftpShowHiddenRemote(boolean show) {
        this.sftpShowHiddenRemote = show;
    }

    /** Default number of files the SFTP manager copies at once. */
    public static final int DEFAULT_SFTP_PARALLEL_TRANSFERS = 3;
    /** Smallest and largest number of parallel SFTP transfers. */
    public static final int MIN_SFTP_PARALLEL_TRANSFERS = 1;
    public static final int MAX_SFTP_PARALLEL_TRANSFERS = 8;

    /**
     * How many files the SFTP manager copies at once, clamped to
     * {@value #MIN_SFTP_PARALLEL_TRANSFERS}..{@value #MAX_SFTP_PARALLEL_TRANSFERS}; default
     * {@value #DEFAULT_SFTP_PARALLEL_TRANSFERS}.
     */
    public int getSftpParallelTransfers() {
        if (sftpParallelTransfers == null) {
            return DEFAULT_SFTP_PARALLEL_TRANSFERS;
        }
        return Math.max(MIN_SFTP_PARALLEL_TRANSFERS, Math.min(MAX_SFTP_PARALLEL_TRANSFERS, sftpParallelTransfers));
    }

    /** @param sftpParallelTransfers the number to store (clamped when read); null stores the default */
    public void setSftpParallelTransfers(Integer sftpParallelTransfers) {
        this.sftpParallelTransfers = sftpParallelTransfers;
    }

    /** What a transfer does when its target exists and nobody answered yet; default {@code ask}. */
    public SftpConflictDefault getSftpConflictDefault() {
        return SftpConflictDefault.fromId(sftpConflictDefault);
    }

    /** @param value the value to store; null stores the default ({@code ask}) */
    public void setSftpConflictDefault(SftpConflictDefault value) {
        this.sftpConflictDefault = (value != null ? value : SftpConflictDefault.DEFAULT).id();
    }

    /** Whether interrupted SFTP transfers continue from their partial file; default on. */
    public boolean isSftpResumePartialTransfers() {
        return sftpResumePartialTransfers == null || sftpResumePartialTransfers;
    }

    public void setSftpResumePartialTransfers(boolean value) {
        this.sftpResumePartialTransfers = value;
    }

    /**
     * Whether a cancelled SFTP transfer keeps its partial file so it can be resumed; default off (a
     * cancel means "I don't want it"). Only takes effect while resuming is on.
     */
    public boolean isSftpKeepPartialOnCancel() {
        return Boolean.TRUE.equals(sftpKeepPartialOnCancel);
    }

    public void setSftpKeepPartialOnCancel(boolean value) {
        this.sftpKeepPartialOnCancel = value;
    }

    /** The external editor command for remote files; empty = the system's text editor. */
    public String getSftpExternalEditorCommand() {
        return sftpExternalEditorCommand != null ? sftpExternalEditorCommand : "";
    }

    /** @param value the editor command template; null or blank stores none */
    public void setSftpExternalEditorCommand(String value) {
        this.sftpExternalEditorCommand = value == null || value.isBlank() ? null : value.strip();
    }

    /** Whether "Edit as root" on {@code connectionId} may use the JobScheduler's saved sudo password. */
    public boolean isSftpSudoEditStoredPasswordAllowed(String connectionId) {
        return connectionId != null && sftpSudoEditStoredPasswordConnections != null
            && sftpSudoEditStoredPasswordConnections.contains(connectionId);
    }

    /** Opts {@code connectionId} in or out of using the saved sudo password for "Edit as root". */
    public void setSftpSudoEditStoredPasswordAllowed(String connectionId, boolean allowed) {
        if (connectionId == null || connectionId.isBlank()) {
            return;
        }
        if (allowed) {
            if (sftpSudoEditStoredPasswordConnections == null) {
                sftpSudoEditStoredPasswordConnections = new java.util.ArrayList<>();
            }
            if (!sftpSudoEditStoredPasswordConnections.contains(connectionId)) {
                sftpSudoEditStoredPasswordConnections.add(connectionId);
            }
        } else if (sftpSudoEditStoredPasswordConnections != null) {
            sftpSudoEditStoredPasswordConnections.remove(connectionId);
            if (sftpSudoEditStoredPasswordConnections.isEmpty()) {
                sftpSudoEditStoredPasswordConnections = null;
            }
        }
    }

    /** Allowed range and default of the terminal's remote files sidebar width. */
    public static final double TERMINAL_REMOTE_SIDEBAR_MIN_WIDTH = 200.0;
    public static final double TERMINAL_REMOTE_SIDEBAR_MAX_WIDTH = 1200.0;
    public static final double TERMINAL_REMOTE_SIDEBAR_DEFAULT_WIDTH = 300.0;

    /** Where terminal tabs show the remote files sidebar; hidden by default (D10). */
    public TerminalRemoteSidebarPosition getTerminalRemoteSidebarPosition() {
        return TerminalRemoteSidebarPosition.parse(terminalRemoteSidebarPosition);
    }

    public void setTerminalRemoteSidebarPosition(TerminalRemoteSidebarPosition position) {
        this.terminalRemoteSidebarPosition = position == null || position == TerminalRemoteSidebarPosition.HIDDEN
            ? null : position.name();
    }

    /** The remote files sidebar width, clamped to the allowed range (default 300). */
    public double getTerminalRemoteSidebarWidth() {
        double value = terminalRemoteSidebarWidth != null && !terminalRemoteSidebarWidth.isNaN()
            ? terminalRemoteSidebarWidth : TERMINAL_REMOTE_SIDEBAR_DEFAULT_WIDTH;
        return clampTerminalRemoteSidebarWidth(value);
    }

    public void setTerminalRemoteSidebarWidth(double width) {
        this.terminalRemoteSidebarWidth = Double.isNaN(width) ? null : clampTerminalRemoteSidebarWidth(width);
    }

    /** {@code width} within the allowed range of the remote files sidebar. */
    public static double clampTerminalRemoteSidebarWidth(double width) {
        return Math.max(TERMINAL_REMOTE_SIDEBAR_MIN_WIDTH, Math.min(width, TERMINAL_REMOTE_SIDEBAR_MAX_WIDTH));
    }
    
    /**
     * Gets the default foreground color for the embedded editor.
     * @return Hex color string (default: #000000)
     */
    public String getEditorForegroundColor() {
        return editorForegroundColor != null ? editorForegroundColor : "#000000";
    }
    
    /**
     * Sets the default foreground color for the embedded editor.
     * @param editorForegroundColor Hex color string
     */
    public void setEditorForegroundColor(String editorForegroundColor) {
        this.editorForegroundColor = editorForegroundColor;
    }
    
    /**
     * Gets the default background color for the embedded editor.
     * @return Hex color string (default: #FFFFFF)
     */
    public String getEditorBackgroundColor() {
        return editorBackgroundColor != null ? editorBackgroundColor : "#FFFFFF";
    }
    
    /**
     * Sets the default background color for the embedded editor.
     * @param editorBackgroundColor Hex color string
     */
    public void setEditorBackgroundColor(String editorBackgroundColor) {
        this.editorBackgroundColor = editorBackgroundColor;
    }
    
    /**
     * Gets the cursor style for the embedded editor.
     * @return Cursor style (BLOCK, LINE, UNDERSCORE)
     */
    public String getEditorCursorStyle() {
        if (editorCursorStyle == null || editorCursorStyle.isEmpty()) {
            return "BLOCK";
        }
        return editorCursorStyle;
    }
    
    /**
     * Sets the cursor style for the embedded editor.
     * @param editorCursorStyle Cursor style (BLOCK, LINE, UNDERSCORE)
     */
    public void setEditorCursorStyle(String editorCursorStyle) {
        this.editorCursorStyle = editorCursorStyle;
    }
    
    /**
     * Gets the cursor color for the embedded editor.
     * @return Hex color string
     */
    public String getEditorCursorColor() {
        if (editorCursorColor == null || editorCursorColor.isEmpty()) {
            return "#FF0000";
        }
        return editorCursorColor;
    }
    
    /**
     * Sets the cursor color for the embedded editor.
     * @param editorCursorColor Hex color string
     */
    public void setEditorCursorColor(String editorCursorColor) {
        this.editorCursorColor = editorCursorColor;
    }
    
    // ---- Snippet Editor Settings ----
    
    public String getSnippetFontFamily() { return snippetFontFamily; }
    public void setSnippetFontFamily(String snippetFontFamily) { this.snippetFontFamily = snippetFontFamily; }
    
    public Integer getSnippetFontSize() { return snippetFontSize; }
    public void setSnippetFontSize(Integer snippetFontSize) { this.snippetFontSize = snippetFontSize; }
    
    public String getSnippetForegroundColor() { return snippetForegroundColor; }
    public void setSnippetForegroundColor(String snippetForegroundColor) { this.snippetForegroundColor = snippetForegroundColor; }
    
    public String getSnippetBackgroundColor() { return snippetBackgroundColor; }
    public void setSnippetBackgroundColor(String snippetBackgroundColor) { this.snippetBackgroundColor = snippetBackgroundColor; }
    
    public String getSnippetCursorStyle() { return snippetCursorStyle; }
    public void setSnippetCursorStyle(String snippetCursorStyle) { this.snippetCursorStyle = snippetCursorStyle; }
    
    public String getSnippetCursorColor() { return snippetCursorColor; }
    public void setSnippetCursorColor(String snippetCursorColor) { this.snippetCursorColor = snippetCursorColor; }

    public String getSnippetDiagramBackgroundColor() {
        return snippetDiagramBackgroundColor != null && !snippetDiagramBackgroundColor.isBlank()
            ? snippetDiagramBackgroundColor
            : "#FFFFFF";
    }

    public void setSnippetDiagramBackgroundColor(String snippetDiagramBackgroundColor) {
        this.snippetDiagramBackgroundColor = snippetDiagramBackgroundColor != null && !snippetDiagramBackgroundColor.isBlank()
            ? snippetDiagramBackgroundColor.trim()
            : "#FFFFFF";
    }

    public String getSnippetDiagramColorMode() {
        return snippetDiagramColorMode != null && !snippetDiagramColorMode.isBlank()
            ? snippetDiagramColorMode
            : "auto";
    }

    public void setSnippetDiagramColorMode(String snippetDiagramColorMode) {
        this.snippetDiagramColorMode = snippetDiagramColorMode != null && !snippetDiagramColorMode.isBlank()
            ? snippetDiagramColorMode.trim().toLowerCase(java.util.Locale.ROOT)
            : "auto";
    }

    public String getSnippetDiagramLayout() {
        return snippetDiagramLayout != null && !snippetDiagramLayout.isBlank()
            ? snippetDiagramLayout
            : "vertical";
    }

    public void setSnippetDiagramLayout(String snippetDiagramLayout) {
        this.snippetDiagramLayout = snippetDiagramLayout != null && !snippetDiagramLayout.isBlank()
            ? snippetDiagramLayout.trim().toLowerCase(java.util.Locale.ROOT)
            : "vertical";
    }

    /** Raw persisted hardening selection (may be null = never saved, or "" = saved empty). */
    public String getSnippetHardeningOptions() {
        return snippetHardeningOptions;
    }

    public void setSnippetHardeningOptions(String snippetHardeningOptions) {
        this.snippetHardeningOptions = snippetHardeningOptions;
    }

    /** Whether the per-run "Input hardening" master toggle starts ticked (default: off). */
    public boolean isSnippetInputHardeningEnabled() {
        return Boolean.TRUE.equals(snippetInputHardeningEnabled);
    }

    public void setSnippetInputHardeningEnabled(Boolean snippetInputHardeningEnabled) {
        this.snippetInputHardeningEnabled = snippetInputHardeningEnabled;
    }

    /** Raw persisted input-hardening sub-option selection (may be null = never saved, or "" = saved empty). */
    public String getSnippetInputHardeningOptions() {
        return snippetInputHardeningOptions;
    }

    public void setSnippetInputHardeningOptions(String snippetInputHardeningOptions) {
        this.snippetInputHardeningOptions = snippetInputHardeningOptions;
    }

    /** Whether the language-migration master toggle starts ticked (default: off). */
    public boolean isSnippetLanguageMigrationEnabled() {
        return Boolean.TRUE.equals(snippetLanguageMigrationEnabled);
    }

    public void setSnippetLanguageMigrationEnabled(Boolean snippetLanguageMigrationEnabled) {
        this.snippetLanguageMigrationEnabled = snippetLanguageMigrationEnabled;
    }

    /** Persisted language-migration target (ScriptLanguage enum name), or null when never saved. */
    public String getSnippetLanguageMigrationTarget() {
        return snippetLanguageMigrationTarget;
    }

    public void setSnippetLanguageMigrationTarget(String snippetLanguageMigrationTarget) {
        this.snippetLanguageMigrationTarget = snippetLanguageMigrationTarget;
    }

    /** Whether generated workflow scripts must avoid embedded foreign languages (default: off). */
    public boolean isWorkflowSingleLanguageEnforced() {
        return Boolean.TRUE.equals(workflowSingleLanguageEnforced);
    }

    public void setWorkflowSingleLanguageEnforced(Boolean workflowSingleLanguageEnforced) {
        this.workflowSingleLanguageEnforced = workflowSingleLanguageEnforced;
    }

    public WindowGeometry getLanguageMigrationDialogGeometry() {
        return languageMigrationDialogGeometry;
    }

    public void setLanguageMigrationDialogGeometry(WindowGeometry languageMigrationDialogGeometry) {
        this.languageMigrationDialogGeometry = languageMigrationDialogGeometry;
    }

    /** Default for the generated MAX_FILE_SIZE variable, in MB (10 when unset; 0 = unlimited; clamped 0..1024). */
    public int getSnippetInputHardeningMaxFileSizeMb() {
        if (snippetInputHardeningMaxFileSizeMb == null || snippetInputHardeningMaxFileSizeMb < 0) {
            return 10;
        }
        return Math.min(1024, snippetInputHardeningMaxFileSizeMb);
    }

    public void setSnippetInputHardeningMaxFileSizeMb(Integer snippetInputHardeningMaxFileSizeMb) {
        if (snippetInputHardeningMaxFileSizeMb == null) {
            this.snippetInputHardeningMaxFileSizeMb = 10;
            return;
        }
        this.snippetInputHardeningMaxFileSizeMb = Math.max(0, Math.min(1024, snippetInputHardeningMaxFileSizeMb));
    }

    public String getSelectedSnippetEditorProfileId() { return selectedSnippetEditorProfileId; }
    public void setSelectedSnippetEditorProfileId(String selectedSnippetEditorProfileId) {
        this.selectedSnippetEditorProfileId = selectedSnippetEditorProfileId != null && !selectedSnippetEditorProfileId.isBlank()
            ? selectedSnippetEditorProfileId.trim()
            : null;
    }

    public java.util.List<SnippetEditorProfile> getSnippetEditorProfiles() {
        if (snippetEditorProfiles == null) {
            snippetEditorProfiles = new java.util.ArrayList<>();
        }
        return snippetEditorProfiles;
    }

    public void setSnippetEditorProfiles(java.util.List<SnippetEditorProfile> snippetEditorProfiles) {
        this.snippetEditorProfiles = snippetEditorProfiles != null
            ? new java.util.ArrayList<>(snippetEditorProfiles)
            : new java.util.ArrayList<>();
    }
    
    public boolean isSnippetWordWrap() { return snippetWordWrap; }
    public void setSnippetWordWrap(boolean snippetWordWrap) { this.snippetWordWrap = snippetWordWrap; }
    
    public boolean isSnippetLineNumbers() { return snippetLineNumbers; }
    public void setSnippetLineNumbers(boolean snippetLineNumbers) { this.snippetLineNumbers = snippetLineNumbers; }

    public boolean isSnippetEditorPrewarmEnabled() { return snippetEditorPrewarmEnabled; }
    public void setSnippetEditorPrewarmEnabled(boolean snippetEditorPrewarmEnabled) {
        this.snippetEditorPrewarmEnabled = snippetEditorPrewarmEnabled;
    }

    public String getSnippetCompletionShortcut() { return snippetCompletionShortcut; }
    public void setSnippetCompletionShortcut(String snippetCompletionShortcut) {
        this.snippetCompletionShortcut = snippetCompletionShortcut;
    }

    public double getSnippetManagerPreviewDividerPosition() {
        if (snippetManagerPreviewDividerPosition == null
            || snippetManagerPreviewDividerPosition <= 0.0
            || snippetManagerPreviewDividerPosition >= 1.0) {
            return 0.68;
        }
        return snippetManagerPreviewDividerPosition;
    }

    public void setSnippetManagerPreviewDividerPosition(Double snippetManagerPreviewDividerPosition) {
        if (snippetManagerPreviewDividerPosition == null) {
            this.snippetManagerPreviewDividerPosition = null;
            return;
        }
        this.snippetManagerPreviewDividerPosition = Math.max(0.35, Math.min(0.9, snippetManagerPreviewDividerPosition));
    }

    /** Snippet workspace: the snippet ids of the editor tabs open at the last close, in tab order. */
    public java.util.List<String> getSnippetWorkspaceOpenTabs() {
        if (snippetWorkspaceOpenTabs == null) {
            snippetWorkspaceOpenTabs = new java.util.ArrayList<>();
        }
        return snippetWorkspaceOpenTabs;
    }

    public void setSnippetWorkspaceOpenTabs(java.util.List<String> snippetIds) {
        this.snippetWorkspaceOpenTabs = snippetIds != null
            ? new java.util.ArrayList<>(snippetIds)
            : new java.util.ArrayList<>();
    }

    /** Snippet workspace: the snippet id of the active editor tab at the last close, or {@code null}. */
    public String getSnippetWorkspaceActiveTab() {
        return snippetWorkspaceActiveTab;
    }

    public void setSnippetWorkspaceActiveTab(String snippetId) {
        this.snippetWorkspaceActiveTab = snippetId == null || snippetId.isBlank() ? null : snippetId;
    }

    /** Snippet workspace: share of the width given to the library column (0.15..0.6, default 0.28). */
    public double getSnippetWorkspaceLibraryDividerPosition() {
        if (snippetWorkspaceLibraryDividerPosition == null
            || snippetWorkspaceLibraryDividerPosition <= 0.0
            || snippetWorkspaceLibraryDividerPosition >= 1.0) {
            return 0.28;
        }
        return Math.max(0.15, Math.min(0.6, snippetWorkspaceLibraryDividerPosition));
    }

    public void setSnippetWorkspaceLibraryDividerPosition(Double position) {
        if (position == null || position.isNaN()) {
            this.snippetWorkspaceLibraryDividerPosition = null;
            return;
        }
        this.snippetWorkspaceLibraryDividerPosition = Math.max(0.15, Math.min(0.6, position));
    }

    /** User-resized snippet table column widths by column id (empty when never resized). */
    public java.util.Map<String, Double> getSnippetManagerColumnWidths() {
        java.util.Map<String, Double> widths = new java.util.LinkedHashMap<>();
        if (snippetManagerColumnWidths == null || snippetManagerColumnWidths.isBlank()) {
            return widths;
        }
        for (String entry : snippetManagerColumnWidths.split(";")) {
            int separator = entry.indexOf('=');
            if (separator <= 0) {
                continue;
            }
            try {
                double width = Double.parseDouble(entry.substring(separator + 1).trim());
                if (width > 0 && Double.isFinite(width)) {
                    widths.put(entry.substring(0, separator).trim(), width);
                }
            } catch (NumberFormatException ignored) {
                // skip a corrupt entry, keep the rest
            }
        }
        return widths;
    }

    public void setSnippetManagerColumnWidths(java.util.Map<String, Double> widths) {
        if (widths == null || widths.isEmpty()) {
            this.snippetManagerColumnWidths = null;
            return;
        }
        StringBuilder encoded = new StringBuilder();
        widths.forEach((id, width) -> {
            if (id == null || id.isBlank() || id.contains("=") || id.contains(";")
                || width == null || width <= 0 || !Double.isFinite(width)) {
                return;
            }
            if (encoded.length() > 0) {
                encoded.append(';');
            }
            encoded.append(id.trim()).append('=').append(Math.round(width));
        });
        this.snippetManagerColumnWidths = encoded.length() > 0 ? encoded.toString() : null;
    }

    public int getSnippetHistoryMaxSize() {
        if (snippetHistoryMaxSize == null || snippetHistoryMaxSize <= 0) {
            return 30;
        }
        return Math.min(99, snippetHistoryMaxSize);
    }

    public void setSnippetHistoryMaxSize(Integer snippetHistoryMaxSize) {
        if (snippetHistoryMaxSize == null) {
            this.snippetHistoryMaxSize = 30;
            return;
        }
        this.snippetHistoryMaxSize = Math.max(1, Math.min(99, snippetHistoryMaxSize));
    }

    /**
     * How many stored Full-code analyses a snippet keeps. Trimming only happens when a new analysis
     * arrives and never removes pinned, running, pending or resumable records.
     */
    public int getSnippetAnalysisHistoryMaxSize() {
        if (snippetAnalysisHistoryMaxSize == null || snippetAnalysisHistoryMaxSize <= 0) {
            return 5;
        }
        return Math.min(20, snippetAnalysisHistoryMaxSize);
    }

    public void setSnippetAnalysisHistoryMaxSize(Integer snippetAnalysisHistoryMaxSize) {
        if (snippetAnalysisHistoryMaxSize == null) {
            this.snippetAnalysisHistoryMaxSize = 5;
            return;
        }
        this.snippetAnalysisHistoryMaxSize = Math.max(1, Math.min(20, snippetAnalysisHistoryMaxSize));
    }

    /**
     * The user's limit for the script text stored with each Full-code analysis, in bytes of UTF-8:
     * 1 MiB when unset, {@code 0} = do not store script text, otherwise 256 KiB..5 MiB. This is the
     * user's own value; the effective limit also honours the enterprise policy maximum
     * ({@link de.kortty.core.SnippetAnalysisContentLimit#compute}).
     */
    public long getSnippetAnalysisMaxStoredContentBytes() {
        return de.kortty.core.SnippetAnalysisContentLimit.normalizeUser(snippetAnalysisMaxStoredContentBytes);
    }

    /** {@code null} resets to the default; other values are normalised like the getter reads them. */
    public void setSnippetAnalysisMaxStoredContentBytes(Long bytes) {
        this.snippetAnalysisMaxStoredContentBytes = bytes == null
            ? null
            : de.kortty.core.SnippetAnalysisContentLimit.normalizeUser(bytes);
    }

    /** The analysis side panel width, or {@code null} for the default; junk values read as unset. */
    public Double getSnippetAnalysisPanelWidth() {
        if (snippetAnalysisPanelWidth == null || snippetAnalysisPanelWidth.isNaN() || snippetAnalysisPanelWidth <= 0) {
            return null;
        }
        return Math.max(360.0, Math.min(1600.0, snippetAnalysisPanelWidth));
    }

    public void setSnippetAnalysisPanelWidth(Double snippetAnalysisPanelWidth) {
        this.snippetAnalysisPanelWidth = snippetAnalysisPanelWidth == null || snippetAnalysisPanelWidth.isNaN()
            || snippetAnalysisPanelWidth <= 0
            ? null
            : Math.max(360.0, Math.min(1600.0, snippetAnalysisPanelWidth));
    }

    public boolean isSnippetAnalysisPanelVisible() {
        return Boolean.TRUE.equals(snippetAnalysisPanelVisible);
    }

    public void setSnippetAnalysisPanelVisible(boolean snippetAnalysisPanelVisible) {
        this.snippetAnalysisPanelVisible = snippetAnalysisPanelVisible;
    }

    public boolean hasSnippetStructurePanelPreference() {
        return snippetStructurePanelVisible != null;
    }

    public boolean isSnippetStructurePanelVisible() {
        return Boolean.TRUE.equals(snippetStructurePanelVisible);
    }

    public void setSnippetStructurePanelVisible(boolean snippetStructurePanelVisible) {
        this.snippetStructurePanelVisible = snippetStructurePanelVisible;
    }

    /** The structure panel width, or {@code null} for the default; junk values read as unset. */
    public Double getSnippetStructurePanelWidth() {
        return normalizeStructurePanelWidth(snippetStructurePanelWidth);
    }

    public void setSnippetStructurePanelWidth(Double snippetStructurePanelWidth) {
        this.snippetStructurePanelWidth = normalizeStructurePanelWidth(snippetStructurePanelWidth);
    }

    private static Double normalizeStructurePanelWidth(Double width) {
        if (width == null || width.isNaN() || width <= 0) {
            return null;
        }
        return Math.max(160.0, Math.min(800.0, width));
    }

    public boolean isSnippetAiProgressDockVisible() {
        return !Boolean.FALSE.equals(snippetAiProgressDockVisible);
    }

    public void setSnippetAiProgressDockVisible(boolean snippetAiProgressDockVisible) {
        this.snippetAiProgressDockVisible = snippetAiProgressDockVisible;
    }

    public String getSnippetAnalysisLastProfileId() {
        return snippetAnalysisLastProfileId != null && !snippetAnalysisLastProfileId.isBlank()
            ? snippetAnalysisLastProfileId : null;
    }

    public void setSnippetAnalysisLastProfileId(String snippetAnalysisLastProfileId) {
        this.snippetAnalysisLastProfileId = snippetAnalysisLastProfileId != null
            && !snippetAnalysisLastProfileId.isBlank() ? snippetAnalysisLastProfileId.trim() : null;
    }

    public String getSnippetAnalysisExportDirectory() {
        return snippetAnalysisExportDirectory != null && !snippetAnalysisExportDirectory.isBlank()
            ? snippetAnalysisExportDirectory : null;
    }

    public void setSnippetAnalysisExportDirectory(String snippetAnalysisExportDirectory) {
        this.snippetAnalysisExportDirectory = snippetAnalysisExportDirectory != null
            && !snippetAnalysisExportDirectory.isBlank() ? snippetAnalysisExportDirectory : null;
    }

    public boolean isSnippetAnalysisExportIncludeCode() {
        return Boolean.TRUE.equals(snippetAnalysisExportIncludeCode);
    }

    public void setSnippetAnalysisExportIncludeCode(boolean snippetAnalysisExportIncludeCode) {
        this.snippetAnalysisExportIncludeCode = snippetAnalysisExportIncludeCode;
    }

    // ---- Snippet Dialog Geometries ----
    
    public WindowGeometry getSnippetManagerGeometry() { return snippetManagerGeometry; }
    public void setSnippetManagerGeometry(WindowGeometry snippetManagerGeometry) { this.snippetManagerGeometry = snippetManagerGeometry; }
    
    public WindowGeometry getSnippetEditGeometry() { return snippetEditGeometry; }
    public void setSnippetEditGeometry(WindowGeometry snippetEditGeometry) { this.snippetEditGeometry = snippetEditGeometry; }
    
    public WindowGeometry getAsciiArtDialogGeometry() { return asciiArtDialogGeometry; }
    public void setAsciiArtDialogGeometry(WindowGeometry asciiArtDialogGeometry) { this.asciiArtDialogGeometry = asciiArtDialogGeometry; }

    public double getAsciiArtPreviewFontSize() { return asciiArtPreviewFontSize; }
    public void setAsciiArtPreviewFontSize(double asciiArtPreviewFontSize) { this.asciiArtPreviewFontSize = asciiArtPreviewFontSize; }

    // JAXB unmarshals an enum name it does not know (a newer or older korTTY wrote it) as null;
    // the getters fall back to the defaults so the dialog never restores a null choice.
    public AsciiArtPictureSize getAsciiArtPictureSize() {
        return asciiArtPictureSize != null ? asciiArtPictureSize : AsciiArtPictureSize.MEDIUM;
    }
    public void setAsciiArtPictureSize(AsciiArtPictureSize asciiArtPictureSize) { this.asciiArtPictureSize = asciiArtPictureSize; }

    public AsciiArtPictureSize getAsciiArtImageSize() {
        return asciiArtImageSize != null ? asciiArtImageSize : AsciiArtPictureSize.MEDIUM;
    }
    public void setAsciiArtImageSize(AsciiArtPictureSize asciiArtImageSize) { this.asciiArtImageSize = asciiArtImageSize; }

    public AsciiArtCommentStyle getAsciiArtCopyCommentStyle() {
        return asciiArtCopyCommentStyle != null ? asciiArtCopyCommentStyle : AsciiArtCommentStyle.NONE;
    }
    public void setAsciiArtCopyCommentStyle(AsciiArtCommentStyle asciiArtCopyCommentStyle) { this.asciiArtCopyCommentStyle = asciiArtCopyCommentStyle; }

    public AsciiArtPrintStyle getAsciiArtCopyPrintStyle() {
        return asciiArtCopyPrintStyle != null ? asciiArtCopyPrintStyle : AsciiArtPrintStyle.NONE;
    }
    public void setAsciiArtCopyPrintStyle(AsciiArtPrintStyle asciiArtCopyPrintStyle) { this.asciiArtCopyPrintStyle = asciiArtCopyPrintStyle; }

    /** The copy gap clamped to the range the dialog's spinner offers, whatever the file holds. */
    public int getAsciiArtCopyGap() { return Math.max(0, Math.min(20, asciiArtCopyGap)); }
    public void setAsciiArtCopyGap(int asciiArtCopyGap) { this.asciiArtCopyGap = asciiArtCopyGap; }

    public WindowGeometry getAlternativeSnippetSolutionsDialogGeometry() { return alternativeSnippetSolutionsDialogGeometry; }
    public void setAlternativeSnippetSolutionsDialogGeometry(WindowGeometry alternativeSnippetSolutionsDialogGeometry) {
        this.alternativeSnippetSolutionsDialogGeometry = alternativeSnippetSolutionsDialogGeometry;
    }

    public WindowGeometry getAiDiffDialogGeometry() { return aiDiffDialogGeometry; }
    public void setAiDiffDialogGeometry(WindowGeometry aiDiffDialogGeometry) {
        this.aiDiffDialogGeometry = aiDiffDialogGeometry;
    }

    public Double getAiDiffDialogSummaryDividerPosition() { return aiDiffDialogSummaryDividerPosition; }
    public void setAiDiffDialogSummaryDividerPosition(Double aiDiffDialogSummaryDividerPosition) {
        this.aiDiffDialogSummaryDividerPosition = aiDiffDialogSummaryDividerPosition;
    }

    public WindowGeometry getWorkflowScriptDialogGeometry() { return workflowScriptDialogGeometry; }
    public void setWorkflowScriptDialogGeometry(WindowGeometry workflowScriptDialogGeometry) {
        this.workflowScriptDialogGeometry = workflowScriptDialogGeometry;
    }

    public WindowGeometry getCustomAiImprovementDialogGeometry() { return customAiImprovementDialogGeometry; }
    public void setCustomAiImprovementDialogGeometry(WindowGeometry customAiImprovementDialogGeometry) {
        this.customAiImprovementDialogGeometry = customAiImprovementDialogGeometry;
    }

    public java.util.List<WorkflowHeaderDefault> getWorkflowHeaderDefaults() {
        if (workflowHeaderDefaults == null) {
            workflowHeaderDefaults = new java.util.ArrayList<>();
        }
        return workflowHeaderDefaults;
    }

    public void setWorkflowHeaderDefaults(java.util.List<WorkflowHeaderDefault> workflowHeaderDefaults) {
        this.workflowHeaderDefaults = workflowHeaderDefaults != null ? workflowHeaderDefaults : new java.util.ArrayList<>();
    }

    /** Header-snippet id configured as default for the given language ({@code ScriptLanguage.name()}), or null. */
    public String getWorkflowHeaderDefault(String language) {
        if (language == null) {
            return null;
        }
        for (WorkflowHeaderDefault entry : getWorkflowHeaderDefaults()) {
            if (language.equals(entry.getLanguage())) {
                return entry.getHeaderSnippetId();
            }
        }
        return null;
    }

    /** Sets (or, when headerSnippetId is null, clears) the default header snippet for a language. */
    public void setWorkflowHeaderDefault(String language, String headerSnippetId) {
        if (language == null) {
            return;
        }
        java.util.List<WorkflowHeaderDefault> list = getWorkflowHeaderDefaults();
        list.removeIf(entry -> language.equals(entry.getLanguage()));
        if (headerSnippetId != null && !headerSnippetId.isBlank()) {
            list.add(new WorkflowHeaderDefault(language, headerSnippetId));
        }
    }

    public WindowGeometry getJobSchedulerDialogGeometry() { return jobSchedulerDialogGeometry; }
    public void setJobSchedulerDialogGeometry(WindowGeometry jobSchedulerDialogGeometry) {
        this.jobSchedulerDialogGeometry = jobSchedulerDialogGeometry;
    }

    /** Saved position/size of the in-app guide viewer window, or {@code null} if never stored. */
    public WindowGeometry getGuideViewerGeometry() { return guideViewerGeometry; }

    /** Stores the in-app guide viewer window position/size. */
    public void setGuideViewerGeometry(WindowGeometry guideViewerGeometry) {
        this.guideViewerGeometry = guideViewerGeometry;
    }

    public WindowGeometry getAiManagerDialogGeometry() { return aiManagerDialogGeometry; }

    /** Stores the AI manager dialog window position/size. */
    public void setAiManagerDialogGeometry(WindowGeometry aiManagerDialogGeometry) {
        this.aiManagerDialogGeometry = aiManagerDialogGeometry;
    }

    public WindowGeometry getSavedChatsDialogGeometry() { return savedChatsDialogGeometry; }

    /** Stores the saved chats dialog window position/size. */
    public void setSavedChatsDialogGeometry(WindowGeometry savedChatsDialogGeometry) {
        this.savedChatsDialogGeometry = savedChatsDialogGeometry;
    }

    public WindowGeometry getSessionJournalManagerGeometry() { return sessionJournalManagerGeometry; }

    /** Stores the session journal manager dialog window position/size. */
    public void setSessionJournalManagerGeometry(WindowGeometry sessionJournalManagerGeometry) {
        this.sessionJournalManagerGeometry = sessionJournalManagerGeometry;
    }

    public WindowGeometry getSessionJournalViewerGeometry() { return sessionJournalViewerGeometry; }

    /** Stores the session journal viewer dialog window position/size. */
    public void setSessionJournalViewerGeometry(WindowGeometry sessionJournalViewerGeometry) {
        this.sessionJournalViewerGeometry = sessionJournalViewerGeometry;
    }

    public WindowGeometry getSessionJournalScreenshotEditorGeometry() {
        return sessionJournalScreenshotEditorGeometry;
    }

    /** Stores the screenshot edit window position/size. */
    public void setSessionJournalScreenshotEditorGeometry(WindowGeometry geometry) {
        this.sessionJournalScreenshotEditorGeometry = geometry;
    }

    public Double getSessionJournalViewerEditDividerPosition() { return sessionJournalViewerEditDividerPosition; }

    public void setSessionJournalViewerEditDividerPosition(Double sessionJournalViewerEditDividerPosition) {
        this.sessionJournalViewerEditDividerPosition = sessionJournalViewerEditDividerPosition;
    }

    // ---- Teamwork ----
    
    public java.util.List<TeamworkSourceConfig> getTeamworkSources() {
        if (teamworkSources == null) {
            teamworkSources = new java.util.ArrayList<>();
        }
        return teamworkSources;
    }
    
    public void setTeamworkSources(java.util.List<TeamworkSourceConfig> teamworkSources) {
        this.teamworkSources = teamworkSources;
    }

    /**
     * Swaps the teamwork-source list reference and returns the previous one. Counterpart of
     * {@link #exchangeAiProfilesForMarshal} for the enterprise-policy marshal path.
     */
    public java.util.List<TeamworkSourceConfig> exchangeTeamworkSourcesForMarshal(
            java.util.List<TeamworkSourceConfig> replacement) {
        java.util.List<TeamworkSourceConfig> previous = this.teamworkSources;
        this.teamworkSources = replacement;
        return previous;
    }
    
    public int getTeamworkDefaultCheckIntervalMinutes() {
        return teamworkDefaultCheckIntervalMinutes;
    }
    
    public void setTeamworkDefaultCheckIntervalMinutes(int teamworkDefaultCheckIntervalMinutes) {
        this.teamworkDefaultCheckIntervalMinutes = teamworkDefaultCheckIntervalMinutes;
    }
    
    public String getTeamworkDefaultCredentialId() {
        return teamworkDefaultCredentialId;
    }
    
    public void setTeamworkDefaultCredentialId(String teamworkDefaultCredentialId) {
        this.teamworkDefaultCredentialId = teamworkDefaultCredentialId;
    }
    
    public String getTeamworkDefaultSshKeyId() {
        return teamworkDefaultSshKeyId;
    }
    
    public void setTeamworkDefaultSshKeyId(String teamworkDefaultSshKeyId) {
        this.teamworkDefaultSshKeyId = teamworkDefaultSshKeyId;
    }
    
    public String getTeamworkDefaultUsername() {
        return teamworkDefaultUsername;
    }
    
    public void setTeamworkDefaultUsername(String teamworkDefaultUsername) {
        this.teamworkDefaultUsername = teamworkDefaultUsername;
    }
    
    public boolean getTeamworkUseTemporaryKey() {
        return teamworkUseTemporaryKey;
    }
    
    public void setTeamworkUseTemporaryKey(boolean teamworkUseTemporaryKey) {
        this.teamworkUseTemporaryKey = teamworkUseTemporaryKey;
    }

    private static String trimToNull(String value) {
        String trimmed = value != null ? value.trim() : "";
        return trimmed.isBlank() ? null : trimmed;
    }
}
