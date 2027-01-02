package de.kortty.policy;

import de.kortty.antivirus.ScanAction;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * One {@code [[rule]]} table from the policy file. Scope: a rule naming neither users nor groups
 * applies to every user; otherwise it applies to the union of the named users and the members of
 * the named groups (TOML-defined or OS/AD groups). All setting fields are nullable — null means
 * "not set at this tier", so lower-precedence tiers may still contribute the value.
 *
 * @param name                       optional rule name, used in log messages
 * @param users                      lowercased user names this rule targets (empty = not user-scoped)
 * @param groups                     lowercased group names this rule targets (empty = not group-scoped)
 * @param servers                    server allow/deny restriction, or null
 * @param features                   per-feature decisions from {@code [rule.features]}
 * @param agentExecution             agent execution mode, or null
 * @param requireMasterPassword      force the master-password startup gate
 * @param enforceHostKeyCheck        forbid disabling host key verification at any scope
 * @param clipboardMode              INTERNAL confines korTTY to its own in-memory clipboard
 * @param allowTelemetry             false forbids telemetry
 * @param allowTerminalRecording     false forbids terminal recording
 * @param allowPortForwarding        false forbids every SSH tunnel (local, remote and dynamic
 *                                   port forwarding) configured on a connection
 * @param allowCustomTeamworkSources false restricts teamwork to policy-provided sources
 * @param allowCustomScriptHeaders   false forbids creating own script headers
 * @param aiProfileAllowCreate       false forbids creating AI profiles
 * @param aiProfileAllowEdit         false forbids editing existing user AI profiles
 * @param aiProfileAllowInternet     false forbids every AI internet-access mode, so AI requests
 *                                   can never reach a web-search or MCP browsing backend
 * @param allowRuntimeDownloads      false forbids AI runtime downloads/updates
 * @param allowModelDownloads        false forbids LLM model downloads
 * @param allowUserModels            false restricts model selection to policy-provisioned models
 * @param updatesEnabled             false disables update checks and downloads entirely
 * @param updateFeedUrl              custom release feed replacing the GitHub endpoint, or null
 * @param loadIntoSnippetEditor      mode for the terminal "load into snippet editor" feature, or null
 * @param logging                    admin log configuration from {@code [rule.logging]}, or null
 * @param sessionJournal             session journal mandates from {@code [rule.session-journal]}, or null
 * @param snippetAnalysisMaxStoredContentBytes upper bound in bytes of UTF-8 for the script text
 *                                   stored with each Full-code analysis ({@code [rule.snippets]
 *                                   analysis-max-stored-content-bytes}); 0 forbids storing script
 *                                   text, null leaves it to the user
 * @param pasteWarningFloor          the least a terminal paste warning may ask ({@code [rule.terminal]
 *                                   paste-warning}); applied on top of Settings, the connection's own
 *                                   mode and a teamwork connection's mode, null leaves it to the user
 * @param allowOsc52ClipboardWrite   false forbids programs in a terminal to put text on the clipboard
 *                                   with OSC 52 ({@code [rule.security] allow-osc52-clipboard-write});
 *                                   true or null leaves the (default-off) choice to the user; it also
 *                                   governs writes with OSC 5522, kitty's clipboard protocol
 * @param allowOsc5522ClipboardRead  false forbids programs in a terminal to read the clipboard with
 *                                   OSC 5522 ({@code [rule.security] allow-osc5522-clipboard-read}),
 *                                   even after the user agreed; true or null leaves the (default-off)
 *                                   choice to the user, who is asked before every read
 * @param sessionRestoreMode         the startup session restore mode the policy sets and locks
 *                                   ({@code [rule.terminal] session-restore}), or null
 * @param sessionRestoreOutput       whether the output of each terminal pane is restored with the
 *                                   session; the policy sets and locks the switch ({@code [rule.terminal]
 *                                   session-restore-output}), null leaves it to the user
 * @param sftp                       file-transfer limits from {@code [rule.sftp]}, or null
 * @param webhookHostAllowlist       normalized host suffixes JobScheduler webhooks may reach
 *                                   ({@code [rule.job-scheduler] webhook-host-allowlist}); empty allows
 *                                   any host, null leaves it to a lower tier
 * @param aiMemory                   the korTTY memory mandates from {@code [rule.ai-memory]}, or null
 * @param antivirus                  scanner restrictions from {@code [rule.antivirus]}
 */
public record PolicyRule(
    String name,
    Set<String> users,
    Set<String> groups,
    ServerRestriction servers,
    Map<PolicyFeature, PolicyDecision> features,
    AgentExecutionMode agentExecution,
    Boolean requireMasterPassword,
    Boolean enforceHostKeyCheck,
    ClipboardMode clipboardMode,
    Boolean allowTelemetry,
    Boolean allowTerminalRecording,
    Boolean allowPortForwarding,
    Boolean allowCustomTeamworkSources,
    Boolean allowCustomScriptHeaders,
    Boolean aiProfileAllowCreate,
    Boolean aiProfileAllowEdit,
    Boolean aiProfileAllowInternet,
    Boolean allowRuntimeDownloads,
    Boolean allowModelDownloads,
    Boolean allowUserModels,
    Boolean updatesEnabled,
    String updateFeedUrl,
    LoadIntoEditorMode loadIntoSnippetEditor,
    LoggingRule logging,
    SessionJournalRule sessionJournal,
    Long snippetAnalysisMaxStoredContentBytes,
    de.kortty.paste.PasteWarningMode pasteWarningFloor,
    Boolean allowOsc52ClipboardWrite,
    Boolean allowOsc5522ClipboardRead,
    de.kortty.model.SessionRestoreMode sessionRestoreMode,
    Boolean sessionRestoreOutput,
    SftpRule sftp,
    List<String> webhookHostAllowlist,
    de.kortty.isolation.IsolationLevel isolationFloor,
    BackupRule backup,
    AiMemoryRule aiMemory,
    AntivirusRule antivirus) {

    public PolicyRule {
        webhookHostAllowlist = webhookHostAllowlist == null ? null : List.copyOf(webhookHostAllowlist);
        users = Set.copyOf(users);
        groups = Set.copyOf(groups);
        features = Map.copyOf(features);
        antivirus = antivirus == null ? AntivirusRule.NONE : antivirus;
    }

    /** Null leaves a key for the next tier. An empty scanner set deliberately allows no scanner. */
    public record AntivirusRule(AntivirusPolicy.Mode mode, Set<String> allowedScanners,
                                Boolean allowInstall, Boolean forceUpdate, Boolean forceBlock,
                                Boolean abortBatch, Map<ScanAction, Boolean> actions) {
        static final AntivirusRule NONE = new AntivirusRule(null, null, null, null, null, null, Map.of());

        public AntivirusRule {
            allowedScanners = allowedScanners == null ? null : Set.copyOf(allowedScanners);
            actions = Map.copyOf(actions);
        }
    }

    /** True when the rule names neither users nor groups and therefore applies to everyone. */
    public boolean appliesToAll() {
        return users.isEmpty() && groups.isEmpty();
    }

    /**
     * The {@code [rule.sftp]} table: limits for the SFTP manager's transfers. All fields nullable =
     * "not set at this tier".
     *
     * @param maxParallelTransfers the most files copied at once (1..8); merged by the minimum
     * @param conflictDefault      what happens when a target exists; merged by the most restrictive
     *                             value, ask before skip before overwrite
     */
    public record SftpRule(Integer maxParallelTransfers, de.kortty.model.SftpConflictDefault conflictDefault) {

        public boolean isEmpty() {
            return maxParallelTransfers == null && conflictDefault == null;
        }
    }

    /**
     * The {@code [rule.backup]} table: the automatic backup's schedule and folder. Each value forces
     * and locks the matching setting in Settings → Backup; {@code interval} OFF switches the automatic
     * backup off for the user.
     *
     * @param interval  off, daily, weekly or monthly, or null
     * @param directory the folder automatic backups are written to (absolute or {@code ~/}-relative), or null
     */
    public record BackupRule(de.kortty.model.GlobalSettings.AutoBackupInterval interval, String directory) {
        public boolean isEmpty() {
            return interval == null && directory == null;
        }
    }

    /**
     * The {@code [rule.ai-memory]} table: mandates for the korTTY memory and the skill learning. All fields
     * nullable = "not set at this tier".
     *
     * @param userMemory        how the user's own memory files may be used, or null
     * @param learning          the learning mode, or null
     * @param skillCreation     false forbids creating skills for learned rules, or null
     * @param externalFiles     false forbids reference files of other tools, or null
     * @param externalFileRoots folders external files must lie in (absolute or {@code ~/}-relative), or null;
     *                          an empty list allows any folder
     * @param maxTokens         the cap on the memory budget in tokens (300..4000), or null
     * @param triage            the agent's triage mode, or null
     * @param statistics        false forbids recording skill statistics, or null
     */
    public record AiMemoryRule(
        de.kortty.policy.UserMemoryMode userMemory,
        de.kortty.model.AiMemoryLearningMode learning,
        Boolean skillCreation,
        Boolean externalFiles,
        List<String> externalFileRoots,
        Integer maxTokens,
        de.kortty.model.AiAgentTriageMode triage,
        Boolean statistics) {

        public AiMemoryRule {
            externalFileRoots = externalFileRoots == null ? null : List.copyOf(externalFileRoots);
        }

        public boolean isEmpty() {
            return userMemory == null && learning == null && skillCreation == null && externalFiles == null
                && externalFileRoots == null && maxTokens == null && triage == null && statistics == null;
        }
    }

    /**
     * The {@code [rule.logging]} table: where and how log files are written. All fields nullable =
     * "not set at this tier".
     *
     * @param directory          log directory (absolute or {@code ~/}-relative), or null
     * @param retentionDays      days rotated logs are kept (0 = unlimited), or null
     * @param compress           whether rotated logs are gzip-compressed after a day, or null
     * @param format             file log format, or null
     * @param rotationMaxFiles   maximum number of rotated daily files kept by logback (0 = unlimited), or null
     * @param rotationTotalSizeMb total size cap over all rotated files in MB (0 = uncapped), or null
     */
    public record LoggingRule(
        String directory,
        Integer retentionDays,
        Boolean compress,
        LogFormat format,
        Integer rotationMaxFiles,
        Integer rotationTotalSizeMb,
        Boolean terminalIncludeUsername,
        de.kortty.model.TerminalLogConfig.DirectoryMode terminalDirectoryMode) {

        public LoggingRule(String directory, Integer retentionDays, Boolean compress, LogFormat format,
                           Integer rotationMaxFiles, Integer rotationTotalSizeMb) {
            this(directory, retentionDays, compress, format, rotationMaxFiles, rotationTotalSizeMb, null, null);
        }

        public boolean isEmpty() {
            return directory == null && retentionDays == null && compress == null
                && format == null && rotationMaxFiles == null && rotationTotalSizeMb == null
                && terminalIncludeUsername == null && terminalDirectoryMode == null;
        }
    }

    /**
     * The {@code [rule.session-journal]} table: admin mandates for the session journal. All fields
     * nullable = "not set at this tier".
     *
     * @param enforced      true forces a journal for every connection (users cannot stop it)
     * @param logFormat     capture-log format mandate: "xml", "json" or "yaml", or null
     * @param aiMaxLines    forced max terminal lines per AI evaluation (0 = context fill), or null
     * @param storagePath   forced journal storage directory, or null
     * @param allowRename   false forbids renaming journals in the manager
     * @param allowDelete   false forbids deleting journals in the manager
     * @param nameTemplate  initial journal title template with {connection}/{host}/{user}/{date}/{time}, or null
     * @param aiTitle       true forces the closing AI title regardless of the user setting
     * @param aiScreenshotAnalysis  true forces AI screenshot analysis on, false forbids it —
     *                      including manual per-screenshot runs; null leaves it to the user
     * @param aiAsk         false forbids on-demand AI over journal content (the viewer's Q&amp;A
     *                      panel and the manager's cross-journal AI search); null allows it
     * @param replacements  {@code [[rule.session-journal.replace]]} search-and-replace rules applied
     *                      to every captured line and every journal entry; never null, empty = none
     * @param clickableLinks false keeps web addresses on journal pages plain text (no links in notes
     *                      or AI summaries); null leaves it to the user's setting
     */
    public record SessionJournalRule(
        Boolean enforced,
        String logFormat,
        Integer aiMaxLines,
        String storagePath,
        Boolean allowRename,
        Boolean allowDelete,
        String nameTemplate,
        Boolean aiTitle,
        Boolean aiScreenshotAnalysis,
        Boolean aiAsk,
        Integer maxLogParts,
        List<de.kortty.model.SessionJournalReplacement> replacements,
        Boolean automationAllowed,
        Integer automationMaxRetentionDays,
        Integer automationMaxStorageMb,
        Integer automationMaxJournals,
        Boolean clickableLinks) {

        public SessionJournalRule {
            replacements = replacements == null ? List.of() : List.copyOf(replacements);
        }

        /** A rule without the link mandate. */
        public SessionJournalRule(
            Boolean enforced,
            String logFormat,
            Integer aiMaxLines,
            String storagePath,
            Boolean allowRename,
            Boolean allowDelete,
            String nameTemplate,
            Boolean aiTitle,
            Boolean aiScreenshotAnalysis,
            Boolean aiAsk,
            Integer maxLogParts,
            List<de.kortty.model.SessionJournalReplacement> replacements,
            Boolean automationAllowed,
            Integer automationMaxRetentionDays,
            Integer automationMaxStorageMb,
            Integer automationMaxJournals) {
            this(enforced, logFormat, aiMaxLines, storagePath, allowRename, allowDelete, nameTemplate,
                aiTitle, aiScreenshotAnalysis, aiAsk, maxLogParts, replacements, automationAllowed,
                automationMaxRetentionDays, automationMaxStorageMb, automationMaxJournals, null);
        }

        /** A rule without automation-journal mandates. */
        public SessionJournalRule(
            Boolean enforced,
            String logFormat,
            Integer aiMaxLines,
            String storagePath,
            Boolean allowRename,
            Boolean allowDelete,
            String nameTemplate,
            Boolean aiTitle,
            Boolean aiScreenshotAnalysis,
            Boolean aiAsk,
            Integer maxLogParts,
            List<de.kortty.model.SessionJournalReplacement> replacements) {
            this(enforced, logFormat, aiMaxLines, storagePath, allowRename, allowDelete, nameTemplate,
                aiTitle, aiScreenshotAnalysis, aiAsk, maxLogParts, replacements, null, null, null, null, null);
        }

        public boolean isEmpty() {
            return enforced == null && logFormat == null && aiMaxLines == null && storagePath == null
                && allowRename == null && allowDelete == null && nameTemplate == null && aiTitle == null
                && aiScreenshotAnalysis == null && aiAsk == null && maxLogParts == null
                && replacements.isEmpty() && automationAllowed == null && automationMaxRetentionDays == null
                && automationMaxStorageMb == null && automationMaxJournals == null && clickableLinks == null;
        }
    }

    /** Builder for tests and the loader — every field defaults to "not set". */
    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private String name;
        private Set<String> users = Set.of();
        private Set<String> groups = Set.of();
        private ServerRestriction servers;
        private Map<PolicyFeature, PolicyDecision> features = Map.of();
        private AgentExecutionMode agentExecution;
        private Boolean requireMasterPassword;
        private Boolean enforceHostKeyCheck;
        private ClipboardMode clipboardMode;
        private Boolean allowTelemetry;
        private Boolean allowTerminalRecording;
        private Boolean allowPortForwarding;
        private Boolean allowCustomTeamworkSources;
        private Boolean allowCustomScriptHeaders;
        private Boolean aiProfileAllowCreate;
        private Boolean aiProfileAllowEdit;
        private Boolean aiProfileAllowInternet;
        private Boolean allowRuntimeDownloads;
        private Boolean allowModelDownloads;
        private Boolean allowUserModels;
        private Boolean updatesEnabled;
        private String updateFeedUrl;
        private LoadIntoEditorMode loadIntoSnippetEditor;
        private LoggingRule logging;
        private SessionJournalRule sessionJournal;
        private Long snippetAnalysisMaxStoredContentBytes;
        private de.kortty.paste.PasteWarningMode pasteWarningFloor;
        private Boolean allowOsc52ClipboardWrite;
        private Boolean allowOsc5522ClipboardRead;
        private de.kortty.model.SessionRestoreMode sessionRestoreMode;
        private Boolean sessionRestoreOutput;
        private SftpRule sftp;
        private List<String> webhookHostAllowlist;
        private de.kortty.isolation.IsolationLevel isolationFloor;
        private BackupRule backup;
        private AiMemoryRule aiMemory;
        private AntivirusRule antivirus;

        public Builder name(String value) { this.name = value; return this; }
        public Builder users(Set<String> value) { this.users = value; return this; }
        public Builder groups(Set<String> value) { this.groups = value; return this; }
        public Builder servers(ServerRestriction value) { this.servers = value; return this; }
        public Builder features(Map<PolicyFeature, PolicyDecision> value) { this.features = value; return this; }
        public Builder agentExecution(AgentExecutionMode value) { this.agentExecution = value; return this; }
        public Builder requireMasterPassword(Boolean value) { this.requireMasterPassword = value; return this; }
        public Builder enforceHostKeyCheck(Boolean value) { this.enforceHostKeyCheck = value; return this; }
        public Builder clipboardMode(ClipboardMode value) { this.clipboardMode = value; return this; }
        public Builder allowTelemetry(Boolean value) { this.allowTelemetry = value; return this; }
        public Builder allowTerminalRecording(Boolean value) { this.allowTerminalRecording = value; return this; }
        public Builder allowPortForwarding(Boolean value) { this.allowPortForwarding = value; return this; }
        public Builder allowCustomTeamworkSources(Boolean value) { this.allowCustomTeamworkSources = value; return this; }
        public Builder allowCustomScriptHeaders(Boolean value) { this.allowCustomScriptHeaders = value; return this; }
        public Builder aiProfileAllowCreate(Boolean value) { this.aiProfileAllowCreate = value; return this; }
        public Builder aiProfileAllowEdit(Boolean value) { this.aiProfileAllowEdit = value; return this; }
        public Builder aiProfileAllowInternet(Boolean value) { this.aiProfileAllowInternet = value; return this; }
        public Builder allowRuntimeDownloads(Boolean value) { this.allowRuntimeDownloads = value; return this; }
        public Builder allowModelDownloads(Boolean value) { this.allowModelDownloads = value; return this; }
        public Builder allowUserModels(Boolean value) { this.allowUserModels = value; return this; }
        public Builder updatesEnabled(Boolean value) { this.updatesEnabled = value; return this; }
        public Builder updateFeedUrl(String value) { this.updateFeedUrl = value; return this; }
        public Builder loadIntoSnippetEditor(LoadIntoEditorMode value) { this.loadIntoSnippetEditor = value; return this; }
        public Builder logging(LoggingRule value) { this.logging = value; return this; }
        public Builder sessionJournal(SessionJournalRule value) { this.sessionJournal = value; return this; }
        public Builder snippetAnalysisMaxStoredContentBytes(Long value) {
            this.snippetAnalysisMaxStoredContentBytes = value;
            return this;
        }
        public Builder pasteWarningFloor(de.kortty.paste.PasteWarningMode value) {
            this.pasteWarningFloor = value;
            return this;
        }
        public Builder allowOsc52ClipboardWrite(Boolean value) { this.allowOsc52ClipboardWrite = value; return this; }
        public Builder allowOsc5522ClipboardRead(Boolean value) { this.allowOsc5522ClipboardRead = value; return this; }
        public Builder sessionRestoreMode(de.kortty.model.SessionRestoreMode value) {
            this.sessionRestoreMode = value;
            return this;
        }
        public Builder sessionRestoreOutput(Boolean value) { this.sessionRestoreOutput = value; return this; }
        public Builder sftp(SftpRule value) { this.sftp = value; return this; }
        public Builder webhookHostAllowlist(List<String> value) { this.webhookHostAllowlist = value; return this; }
        public Builder isolationFloor(de.kortty.isolation.IsolationLevel value) { this.isolationFloor = value; return this; }
        public Builder backup(BackupRule value) { this.backup = value; return this; }
        public Builder aiMemory(AiMemoryRule value) { this.aiMemory = value; return this; }
        public Builder antivirus(AntivirusRule value) { this.antivirus = value; return this; }

        public PolicyRule build() {
            return new PolicyRule(name, users, groups, servers, features, agentExecution,
                requireMasterPassword, enforceHostKeyCheck, clipboardMode, allowTelemetry, allowTerminalRecording,
                allowPortForwarding, allowCustomTeamworkSources, allowCustomScriptHeaders, aiProfileAllowCreate,
                aiProfileAllowEdit, aiProfileAllowInternet, allowRuntimeDownloads, allowModelDownloads, allowUserModels,
                updatesEnabled, updateFeedUrl, loadIntoSnippetEditor, logging, sessionJournal,
                snippetAnalysisMaxStoredContentBytes, pasteWarningFloor, allowOsc52ClipboardWrite,
                allowOsc5522ClipboardRead, sessionRestoreMode, sessionRestoreOutput, sftp, webhookHostAllowlist,
                isolationFloor, backup, aiMemory, antivirus);
        }
    }
}
