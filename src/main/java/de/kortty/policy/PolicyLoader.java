package de.kortty.policy;

import de.kortty.antivirus.ScanAction;
import de.kortty.core.AiSecretGuard;
import de.kortty.model.AiAgentTriageMode;
import de.kortty.model.AiMemoryLearningMode;
import de.kortty.model.AntivirusSettings;
import org.tomlj.Toml;
import org.tomlj.TomlArray;
import org.tomlj.TomlInvalidTypeException;
import org.tomlj.TomlParseResult;
import org.tomlj.TomlTable;

import java.io.IOException;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Parses and validates {@code kortty-policy.toml} into a {@link PolicyFile}. Pure (no JavaFX, no
 * app state) so every validation rule is unit-testable. Any error rejects the entire file — the
 * caller then applies {@link EffectivePolicy#lockdown()}; unknown keys are warnings only, so a
 * newer policy written for a later korTTY does not brick an older installation outright.
 */
public final class PolicyLoader {

    static final Set<String> KNOWN_PROVIDERS =
        Set.of("anthropic", "openai-compatible", "lm-studio", "embedded-llama", "embedded-mlx");
    static final Set<String> KNOWN_RUNTIMES = Set.of("llama", "mlx");
    static final Set<String> KNOWN_TEAMWORK_TYPES = Set.of("git", "shared-file");

    /** Lower and upper bound of {@code [rule.ai-memory] max-tokens}, the memory budget in tokens. */
    public static final int AI_MEMORY_MIN_MAX_TOKENS = 300;
    public static final int AI_MEMORY_MAX_MAX_TOKENS = 4000;

    private static final Set<String> TOP_LEVEL_KEYS = Set.of(
        "meta", "groups", "rule", "script-header", "ai-profile", "ai-runtime", "teamwork-source",
        "organization-memory");
    private static final Set<String> META_KEYS = Set.of("schema-version", "organization");
    private static final Set<String> RULE_KEYS = Set.of("name", "users", "groups", "servers",
        "features", "security", "teamwork", "snippets", "ai-profiles", "ai-runtime", "updates",
        "terminal", "logging", "session-journal", "sftp", "job-scheduler", "isolation", "backup", "ai-memory",
        "antivirus");
    private static final Set<String> ANTIVIRUS_KEYS = Set.of("mode", "allowed-scanners", "allow-install",
        "force-update", "on-error", "on-detection", "actions");
    private static final Set<String> AI_MEMORY_KEYS = Set.of("user-memory", "learning", "skill-creation",
        "external-files", "external-file-roots", "max-tokens", "triage", "statistics");
    private static final Set<String> ORGANIZATION_MEMORY_KEYS = Set.of("title", "content");
    private static final Set<String> SERVERS_KEYS = Set.of("mode", "hosts");
    private static final Set<String> SECURITY_KEYS = Set.of("require-master-password",
        "enforce-host-key-check", "allow-telemetry", "allow-terminal-recording", "allow-port-forwarding",
        "clipboard-mode", "allow-osc52-clipboard-write", "allow-osc5522-clipboard-read");
    private static final Set<String> RULE_TEAMWORK_KEYS = Set.of("allow-custom-sources");
    private static final Set<String> SNIPPETS_KEYS =
        Set.of("allow-custom-script-headers", "analysis-max-stored-content-bytes");
    private static final Set<String> AI_PROFILES_KEYS =
        Set.of("allow-create", "allow-edit", "allow-internet");
    private static final Set<String> RULE_AI_RUNTIME_KEYS =
        Set.of("allow-runtime-downloads", "allow-model-downloads", "allow-user-models");
    private static final Set<String> UPDATES_KEYS = Set.of("enabled", "feed-url");
    private static final Set<String> BACKUP_KEYS = Set.of("auto-interval", "auto-directory");
    private static final Set<String> TERMINAL_KEYS = Set.of("load-into-snippet-editor", "paste-warning",
        "session-restore", "session-restore-output");
    private static final Set<String> JOB_SCHEDULER_KEYS = Set.of("webhook-host-allowlist");
    private static final Set<String> ISOLATION_KEYS = Set.of("minimum");
    private static final Set<String> SFTP_KEYS = Set.of("max-parallel-transfers", "conflict-default");
    private static final Set<String> LOGGING_KEYS = Set.of("directory", "retention-days",
        "compress", "format", "rotation-max-files", "rotation-total-size-mb",
        "terminal-include-username", "terminal-directory-mode");
    private static final Set<String> SESSION_JOURNAL_KEYS = Set.of("enforced", "log-format",
        "ai-max-lines", "storage-path", "allow-rename", "allow-delete", "name-template", "ai-title",
        "ai-screenshot-analysis", "ai-ask", "max-log-parts", "replace", "automation-allowed",
        "automation-max-retention-days", "automation-max-storage-mb", "automation-max-journals",
        "clickable-links");
    private static final Set<String> SESSION_JOURNAL_REPLACE_KEYS = Set.of("pattern", "replacement",
        "regex", "ignore-case", "label");
    private static final Set<String> SESSION_JOURNAL_LOG_FORMATS = Set.of("xml", "json", "yaml");
    private static final Set<String> SCRIPT_HEADER_KEYS = Set.of("name", "content");
    private static final Set<String> AI_PROFILE_KEYS =
        Set.of("id", "name", "provider", "endpoint", "model", "api-key-encrypted");
    private static final Set<String> RUNTIME_MODEL_KEYS = Set.of("name", "runtime", "source");
    private static final Set<String> TEAMWORK_SOURCE_KEYS = Set.of("name", "type", "url");

    private final List<String> errors = new ArrayList<>();
    private final List<String> warnings = new ArrayList<>();

    private PolicyLoader() {
    }

    /** Loads and validates {@code path}. Never throws — I/O and parse failures become errors. */
    public static PolicyLoadResult load(Path path) {
        PolicyLoader loader = new PolicyLoader();
        PolicyFile file = loader.parse(path);
        return new PolicyLoadResult(loader.errors.isEmpty() ? file : null,
            loader.errors, loader.warnings, path);
    }

    private PolicyFile parse(Path path) {
        TomlParseResult toml;
        try {
            toml = Toml.parse(path);
        } catch (IOException e) {
            errors.add("cannot read policy file: " + e.getMessage());
            return null;
        }
        toml.errors().forEach(error -> errors.add(error.toString()));
        if (!errors.isEmpty()) {
            return null;
        }
        warnUnknownKeys(toml, TOP_LEVEL_KEYS, "");

        int schemaVersion = parseMeta(toml);
        String organization = null;
        TomlTable meta = getTable(toml, "meta", "");
        if (meta != null) {
            organization = getString(meta, "organization", "[meta]");
        }

        Map<String, Set<String>> groups = parseGroups(toml);
        List<PolicyRule> rules = parseRules(toml);
        List<PolicyFile.ScriptHeader> scriptHeaders = parseScriptHeaders(toml);
        List<PolicyFile.AiProfileDef> aiProfiles = parseAiProfiles(toml);
        List<PolicyFile.RuntimeModel> runtimeModels = parseRuntimeModels(toml);
        List<PolicyFile.TeamworkSourceDef> teamworkSources = parseTeamworkSources(toml);
        List<PolicyFile.OrganizationMemoryBlock> organizationMemory = parseOrganizationMemory(toml);

        if (!errors.isEmpty()) {
            return null;
        }
        return new PolicyFile(schemaVersion, organization, groups, rules,
            scriptHeaders, aiProfiles, runtimeModels, teamworkSources, organizationMemory);
    }

    private int parseMeta(TomlParseResult toml) {
        TomlTable meta = getTable(toml, "meta", "");
        if (meta == null) {
            errors.add("missing required [meta] table");
            return -1;
        }
        warnUnknownKeys(meta, META_KEYS, "[meta]");
        Long version = getLong(meta, "schema-version", "[meta]");
        if (version == null) {
            errors.add("[meta] schema-version is required");
            return -1;
        }
        if (version != PolicyFile.SUPPORTED_SCHEMA_VERSION) {
            errors.add("[meta] schema-version " + version + " is not supported by this korTTY (expected "
                + PolicyFile.SUPPORTED_SCHEMA_VERSION + ")");
            return -1;
        }
        return version.intValue();
    }

    private Map<String, Set<String>> parseGroups(TomlParseResult toml) {
        TomlTable table = getTable(toml, "groups", "");
        if (table == null) {
            return Map.of();
        }
        Map<String, Set<String>> groups = new HashMap<>();
        for (String key : table.keySet()) {
            List<String> members = getStringArray(table, key, "[groups]");
            if (members == null) {
                continue;
            }
            Set<String> normalized = new HashSet<>();
            members.forEach(member -> normalized.add(member.trim().toLowerCase(Locale.ROOT)));
            groups.put(key.trim().toLowerCase(Locale.ROOT), Set.copyOf(normalized));
        }
        return groups;
    }

    private List<PolicyRule> parseRules(TomlParseResult toml) {
        TomlArray ruleArray = getTableArray(toml, "rule", "");
        if (ruleArray == null) {
            return List.of();
        }
        List<PolicyRule> rules = new ArrayList<>();
        for (int i = 0; i < ruleArray.size(); i++) {
            TomlTable table = ruleArray.getTable(i);
            String context = "[[rule]] #" + (i + 1);
            warnUnknownKeys(table, RULE_KEYS, context);
            PolicyRule.Builder builder = PolicyRule.builder();
            builder.name(getString(table, "name", context));
            builder.users(lowercasedSet(getStringArray(table, "users", context)));
            builder.groups(lowercasedSet(getStringArray(table, "groups", context)));
            parseRuleServers(table, context, builder);
            parseRuleFeatures(table, context, builder);
            parseRuleSecurity(table, context, builder);
            parseRuleFlag(table, "teamwork", RULE_TEAMWORK_KEYS, context,
                (key, value) -> builder.allowCustomTeamworkSources(value));
            parseRuleSnippets(table, context, builder);
            parseRuleAiProfiles(table, context, builder);
            parseRuleAiRuntime(table, context, builder);
            parseRuleUpdates(table, context, builder);
            parseRuleBackup(table, context, builder);
            parseRuleAiMemory(table, context, builder);
            parseRuleTerminal(table, context, builder);
            parseRuleLogging(table, context, builder);
            parseRuleSessionJournal(table, context, builder);
            parseRuleSftp(table, context, builder);
            parseRuleAntivirus(table, context, builder);
            parseRuleIsolation(table, context, builder);
            parseRuleJobScheduler(table, context, builder);
            rules.add(builder.build());
        }
        return rules;
    }

    private void parseRuleServers(TomlTable rule, String context, PolicyRule.Builder builder) {
        TomlTable servers = getTable(rule, "servers", context);
        if (servers == null) {
            return;
        }
        String serversContext = context + " [rule.servers]";
        warnUnknownKeys(servers, SERVERS_KEYS, serversContext);
        String mode = getString(servers, "mode", serversContext);
        ServerRestriction.Mode restrictionMode = switch (mode == null ? "" : mode.toLowerCase(Locale.ROOT)) {
            case "allow" -> ServerRestriction.Mode.ALLOW;
            case "deny" -> ServerRestriction.Mode.DENY;
            default -> {
                errors.add(serversContext + ": mode must be \"allow\" or \"deny\"");
                yield null;
            }
        };
        List<String> hosts = getStringArray(servers, "hosts", serversContext);
        if (hosts == null || hosts.isEmpty()) {
            errors.add(serversContext + ": hosts must be a non-empty array of patterns");
            return;
        }
        List<ServerMatcher> patterns = new ArrayList<>();
        boolean patternsValid = true;
        for (String host : hosts) {
            try {
                patterns.add(ServerMatcher.parse(host));
            } catch (IllegalArgumentException e) {
                errors.add(serversContext + ": " + e.getMessage());
                patternsValid = false;
            }
        }
        if (restrictionMode != null && patternsValid) {
            builder.servers(new ServerRestriction(restrictionMode, patterns));
        }
    }

    private void parseRuleFeatures(TomlTable rule, String context, PolicyRule.Builder builder) {
        TomlTable features = getTable(rule, "features", context);
        if (features == null) {
            return;
        }
        String featuresContext = context + " [rule.features]";
        Map<PolicyFeature, PolicyDecision> decisions = new EnumMap<>(PolicyFeature.class);
        for (String key : features.keySet()) {
            String value = getString(features, key, featuresContext);
            if ("ai-agent-execution".equals(key)) {
                AgentExecutionMode mode = AgentExecutionMode.fromToml(value);
                if (mode == null) {
                    errors.add(featuresContext
                        + ": ai-agent-execution must be \"allow\", \"confirm\" or \"read-only\"");
                } else {
                    builder.agentExecution(mode);
                }
                continue;
            }
            PolicyFeature feature = PolicyFeature.fromTomlKey(key);
            if (feature == null) {
                warnings.add(featuresContext + ": unknown feature \"" + key + "\" (ignored)");
                continue;
            }
            PolicyDecision decision = PolicyDecision.fromToml(value);
            if (decision == null) {
                errors.add(featuresContext + ": " + key + " must be \"allow\" or \"deny\"");
            } else {
                decisions.put(feature, decision);
            }
        }
        builder.features(decisions);
    }

    private void parseRuleSecurity(TomlTable rule, String context, PolicyRule.Builder builder) {
        TomlTable security = getTable(rule, "security", context);
        if (security == null) {
            return;
        }
        String securityContext = context + " [rule.security]";
        warnUnknownKeys(security, SECURITY_KEYS, securityContext);
        builder.requireMasterPassword(getBoolean(security, "require-master-password", securityContext));
        builder.enforceHostKeyCheck(getBoolean(security, "enforce-host-key-check", securityContext));
        builder.allowTelemetry(getBoolean(security, "allow-telemetry", securityContext));
        builder.allowTerminalRecording(getBoolean(security, "allow-terminal-recording", securityContext));
        builder.allowPortForwarding(getBoolean(security, "allow-port-forwarding", securityContext));
        builder.allowOsc52ClipboardWrite(getBoolean(security, "allow-osc52-clipboard-write", securityContext));
        builder.allowOsc5522ClipboardRead(getBoolean(security, "allow-osc5522-clipboard-read", securityContext));
        String clipboardMode = getString(security, "clipboard-mode", securityContext);
        if (clipboardMode != null) {
            ClipboardMode mode = ClipboardMode.fromToml(clipboardMode);
            if (mode == null) {
                errors.add(securityContext + ": clipboard-mode must be \"system\" or \"internal\"");
            } else {
                builder.clipboardMode(mode);
            }
        }
    }

    private void parseRuleFlag(TomlTable rule, String tableKey, Set<String> knownKeys, String context,
                               java.util.function.BiConsumer<String, Boolean> sink) {
        TomlTable table = getTable(rule, tableKey, context);
        if (table == null) {
            return;
        }
        String tableContext = context + " [rule." + tableKey + "]";
        warnUnknownKeys(table, knownKeys, tableContext);
        for (String key : knownKeys) {
            Boolean value = getBoolean(table, key, tableContext);
            if (value != null) {
                sink.accept(key, value);
            }
        }
    }

    private void parseRuleSnippets(TomlTable rule, String context, PolicyRule.Builder builder) {
        TomlTable table = getTable(rule, "snippets", context);
        if (table == null) {
            return;
        }
        String tableContext = context + " [rule.snippets]";
        warnUnknownKeys(table, SNIPPETS_KEYS, tableContext);
        builder.allowCustomScriptHeaders(getBoolean(table, "allow-custom-script-headers", tableContext));
        Long maxBytes = getLong(table, "analysis-max-stored-content-bytes", tableContext);
        if (maxBytes != null) {
            if (maxBytes < 0) {
                errors.add(tableContext + ": analysis-max-stored-content-bytes must be 0 (store no script text) "
                    + "or a positive number of bytes");
            } else {
                builder.snippetAnalysisMaxStoredContentBytes(maxBytes);
            }
        }
    }

    private void parseRuleAiProfiles(TomlTable rule, String context, PolicyRule.Builder builder) {
        TomlTable table = getTable(rule, "ai-profiles", context);
        if (table == null) {
            return;
        }
        String tableContext = context + " [rule.ai-profiles]";
        warnUnknownKeys(table, AI_PROFILES_KEYS, tableContext);
        builder.aiProfileAllowCreate(getBoolean(table, "allow-create", tableContext));
        builder.aiProfileAllowEdit(getBoolean(table, "allow-edit", tableContext));
        builder.aiProfileAllowInternet(getBoolean(table, "allow-internet", tableContext));
    }

    private void parseRuleAiRuntime(TomlTable rule, String context, PolicyRule.Builder builder) {
        TomlTable table = getTable(rule, "ai-runtime", context);
        if (table == null) {
            return;
        }
        String tableContext = context + " [rule.ai-runtime]";
        warnUnknownKeys(table, RULE_AI_RUNTIME_KEYS, tableContext);
        builder.allowRuntimeDownloads(getBoolean(table, "allow-runtime-downloads", tableContext));
        builder.allowModelDownloads(getBoolean(table, "allow-model-downloads", tableContext));
        builder.allowUserModels(getBoolean(table, "allow-user-models", tableContext));
    }

    /** The {@code [rule.backup]} table: the automatic backup's interval and folder. */
    private void parseRuleBackup(TomlTable rule, String context, PolicyRule.Builder builder) {
        TomlTable table = getTable(rule, "backup", context);
        if (table == null) {
            return;
        }
        String tableContext = context + " [rule.backup]";
        warnUnknownKeys(table, BACKUP_KEYS, tableContext);
        de.kortty.model.GlobalSettings.AutoBackupInterval interval = null;
        String intervalValue = getString(table, "auto-interval", tableContext);
        if (intervalValue != null) {
            interval = de.kortty.model.GlobalSettings.AutoBackupInterval.parseId(intervalValue);
            if (interval == null) {
                errors.add(tableContext + ": auto-interval must be \"off\", \"daily\", \"weekly\" or \"monthly\"");
            }
        }
        String directory = getString(table, "auto-directory", tableContext);
        if (directory != null) {
            directory = directory.trim();
            boolean homeRelative = "~".equals(directory) || directory.startsWith("~/");
            if (directory.isEmpty() || (!homeRelative && !java.nio.file.Path.of(directory).isAbsolute())) {
                errors.add(tableContext + ": auto-directory must be an absolute or ~/-relative path");
                directory = null;
            }
        }
        PolicyRule.BackupRule backup = new PolicyRule.BackupRule(interval, directory);
        if (!backup.isEmpty()) {
            builder.backup(backup);
        }
    }

    /**
     * The {@code [rule.ai-memory]} table: how the user's memory files may be used, the learning of rules and
     * the limits of the memory. Every value is validated like the other keys: a value the policy does not know
     * is an error and the whole file is rejected. An unknown key is a warning, as in every other table, so a newer
     * korTTY may add a key without locking down an older one.
     */
    private void parseRuleAiMemory(TomlTable rule, String context, PolicyRule.Builder builder) {
        TomlTable table = getTable(rule, "ai-memory", context);
        if (table == null) {
            return;
        }
        String tableContext = context + " [rule.ai-memory]";
        warnUnknownKeys(table, AI_MEMORY_KEYS, tableContext);
        UserMemoryMode userMemory = null;
        String userMemoryValue = getString(table, "user-memory", tableContext);
        if (userMemoryValue != null) {
            userMemory = UserMemoryMode.fromToml(userMemoryValue);
            if (userMemory == null) {
                errors.add(tableContext + ": user-memory must be \"editable\", \"read-only\" or \"disabled\"");
            }
        }
        AiMemoryLearningMode learning = null;
        String learningValue = getString(table, "learning", tableContext);
        if (learningValue != null) {
            learning = switch (learningValue.toLowerCase(Locale.ROOT)) {
                case "propose" -> AiMemoryLearningMode.PROPOSE;
                case "off" -> AiMemoryLearningMode.OFF;
                default -> null;
            };
            if (learning == null) {
                errors.add(tableContext + ": learning must be \"propose\" or \"off\"");
            }
        }
        Boolean skillCreation = getBoolean(table, "skill-creation", tableContext);
        Boolean externalFiles = null;
        String externalValue = getString(table, "external-files", tableContext);
        if (externalValue != null) {
            PolicyDecision decision = PolicyDecision.fromToml(externalValue);
            if (decision == null) {
                errors.add(tableContext + ": external-files must be \"allow\" or \"deny\"");
            } else {
                externalFiles = decision == PolicyDecision.ALLOW;
            }
        }
        List<String> externalFileRoots = parseExternalFileRoots(table, tableContext);
        Integer maxTokens = null;
        Long tokens = getLong(table, "max-tokens", tableContext);
        if (tokens != null) {
            if (tokens < AI_MEMORY_MIN_MAX_TOKENS || tokens > AI_MEMORY_MAX_MAX_TOKENS) {
                errors.add(tableContext + ": max-tokens must be between " + AI_MEMORY_MIN_MAX_TOKENS + " and "
                    + AI_MEMORY_MAX_MAX_TOKENS);
            } else {
                maxTokens = tokens.intValue();
            }
        }
        AiAgentTriageMode triage = null;
        String triageValue = getString(table, "triage", tableContext);
        if (triageValue != null) {
            triage = switch (triageValue.toLowerCase(Locale.ROOT)) {
                case "auto" -> AiAgentTriageMode.AUTO;
                case "always" -> AiAgentTriageMode.ALWAYS;
                case "never" -> AiAgentTriageMode.NEVER;
                default -> null;
            };
            if (triage == null) {
                errors.add(tableContext + ": triage must be \"auto\", \"always\" or \"never\"");
            }
        }
        Boolean statistics = getBoolean(table, "statistics", tableContext);
        PolicyRule.AiMemoryRule aiMemory = new PolicyRule.AiMemoryRule(userMemory, learning, skillCreation,
            externalFiles, externalFileRoots, maxTokens, triage, statistics);
        if (!aiMemory.isEmpty()) {
            builder.aiMemory(aiMemory);
        }
    }

    /**
     * The {@code external-file-roots} list: absolute or {@code ~/}-relative folders, checked like
     * {@code [rule.backup] auto-directory}. Null when the key is not set.
     */
    private List<String> parseExternalFileRoots(TomlTable table, String tableContext) {
        List<String> roots = getStringArray(table, "external-file-roots", tableContext);
        if (roots == null) {
            return null;
        }
        List<String> valid = new ArrayList<>();
        for (String root : roots) {
            boolean homeRelative = "~".equals(root) || root.startsWith("~/");
            if (!homeRelative && !isAbsolutePath(root)) {
                errors.add(tableContext + ": external-file-roots entry \"" + root
                    + "\" must be an absolute or ~/-relative path");
            } else {
                valid.add(root);
            }
        }
        return valid;
    }

    private static boolean isAbsolutePath(String value) {
        try {
            return Path.of(value).isAbsolute();
        } catch (InvalidPathException e) {
            return false;
        }
    }

    private void parseRuleUpdates(TomlTable rule, String context, PolicyRule.Builder builder) {
        TomlTable table = getTable(rule, "updates", context);
        if (table == null) {
            return;
        }
        String tableContext = context + " [rule.updates]";
        warnUnknownKeys(table, UPDATES_KEYS, tableContext);
        builder.updatesEnabled(getBoolean(table, "enabled", tableContext));
        String feedUrl = getString(table, "feed-url", tableContext);
        if (feedUrl != null) {
            if (!feedUrl.startsWith("https://") && !feedUrl.startsWith("http://")) {
                errors.add(tableContext + ": feed-url must be an http(s) URL");
            } else {
                builder.updateFeedUrl(feedUrl);
            }
        }
    }

    private void parseRuleTerminal(TomlTable rule, String context, PolicyRule.Builder builder) {
        TomlTable table = getTable(rule, "terminal", context);
        if (table == null) {
            return;
        }
        String tableContext = context + " [rule.terminal]";
        warnUnknownKeys(table, TERMINAL_KEYS, tableContext);
        String value = getString(table, "load-into-snippet-editor", tableContext);
        if (value != null) {
            LoadIntoEditorMode mode = LoadIntoEditorMode.fromToml(value);
            if (mode == null) {
                errors.add(tableContext
                    + ": load-into-snippet-editor must be \"allow\", \"read-only\" or \"deny\"");
            } else {
                builder.loadIntoSnippetEditor(mode);
            }
        }
        String pasteWarning = getString(table, "paste-warning", tableContext);
        if (pasteWarning != null) {
            de.kortty.paste.PasteWarningMode floor = de.kortty.paste.PasteWarningMode.parseId(pasteWarning);
            if (floor == null) {
                errors.add(tableContext + ": paste-warning must be \"off\", \"unless-bracketed\" or \"always\"");
            } else {
                builder.pasteWarningFloor(floor);
            }
        }
        String sessionRestore = getString(table, "session-restore", tableContext);
        if (sessionRestore != null) {
            de.kortty.model.SessionRestoreMode mode = de.kortty.model.SessionRestoreMode.parseId(sessionRestore);
            if (mode == null) {
                errors.add(tableContext + ": session-restore must be \"off\", \"ask\" or \"auto\"");
            } else {
                builder.sessionRestoreMode(mode);
            }
        }
        builder.sessionRestoreOutput(getBoolean(table, "session-restore-output", tableContext));
    }

    private void parseRuleLogging(TomlTable rule, String context, PolicyRule.Builder builder) {
        TomlTable table = getTable(rule, "logging", context);
        if (table == null) {
            return;
        }
        String tableContext = context + " [rule.logging]";
        warnUnknownKeys(table, LOGGING_KEYS, tableContext);
        String directory = getString(table, "directory", tableContext);
        Integer retentionDays = getNonNegativeInt(table, "retention-days", tableContext);
        Boolean compress = getBoolean(table, "compress", tableContext);
        LogFormat format = null;
        String formatValue = getString(table, "format", tableContext);
        if (formatValue != null) {
            format = LogFormat.fromToml(formatValue);
            if (format == null) {
                errors.add(tableContext + ": format must be \"text\" or \"json\"");
            }
        }
        Integer rotationMaxFiles = getNonNegativeInt(table, "rotation-max-files", tableContext);
        Integer rotationTotalSizeMb = getNonNegativeInt(table, "rotation-total-size-mb", tableContext);
        Boolean username = getBoolean(table, "terminal-include-username", tableContext);
        de.kortty.model.TerminalLogConfig.DirectoryMode directoryMode = null;
        String mode = getString(table, "terminal-directory-mode", tableContext);
        if (mode != null) {
            try {
                directoryMode = de.kortty.model.TerminalLogConfig.DirectoryMode.valueOf(mode.toUpperCase(java.util.Locale.ROOT));
            } catch (IllegalArgumentException e) {
                errors.add(tableContext + ": terminal-directory-mode must be none, full or relative");
            }
        }
        PolicyRule.LoggingRule logging = new PolicyRule.LoggingRule(
            directory, retentionDays, compress, format, rotationMaxFiles, rotationTotalSizeMb, username, directoryMode);
        if (!logging.isEmpty()) {
            builder.logging(logging);
        }
    }

    /** The {@code [rule.isolation]} table: the least isolation every terminal session must have. */
    private void parseRuleIsolation(TomlTable rule, String context, PolicyRule.Builder builder) {
        TomlTable table = getTable(rule, "isolation", context);
        if (table == null) {
            return;
        }
        String tableContext = context + " [rule.isolation]";
        warnUnknownKeys(table, ISOLATION_KEYS, tableContext);
        String minimum = getString(table, "minimum", tableContext);
        if (minimum != null) {
            de.kortty.isolation.IsolationLevel floor = de.kortty.isolation.IsolationLevel.parseId(minimum);
            if (floor == null) {
                errors.add(tableContext + ": minimum must be \"none\", \"process\" or \"sandbox\"");
            } else {
                builder.isolationFloor(floor);
            }
        }
    }

    private void parseRuleAntivirus(TomlTable rule, String context, PolicyRule.Builder builder) {
        TomlTable table = getTable(rule, "antivirus", context);
        if (table == null) return;
        String scope = context + " [rule.antivirus]";
        warnUnknownKeys(table, ANTIVIRUS_KEYS, scope);
        AntivirusPolicy.Mode mode = null;
        if (table.contains("mode")) {
            String value = requireString(table, "mode", scope);
            if (value != null) {
                mode = switch (value.toLowerCase(Locale.ROOT)) {
                    case "required" -> AntivirusPolicy.Mode.REQUIRED;
                    case "optional" -> AntivirusPolicy.Mode.OPTIONAL;
                    case "disabled" -> AntivirusPolicy.Mode.DISABLED;
                    default -> null;
                };
                if (mode == null) errors.add(scope + ": mode must be required, optional or disabled");
            }
        }
        List<String> providers = getStringArray(table, "allowed-scanners", scope);
        Set<String> scanners = providers == null ? null : lowercasedSet(providers);
        if (scanners != null && !AntivirusSettings.SCANNERS.containsAll(scanners)) {
            errors.add(scope + ": allowed-scanners contains an unknown scanner");
        }
        Map<ScanAction, Boolean> actions = new EnumMap<>(ScanAction.class);
        TomlTable perAction = getTable(table, "actions", scope);
        if (perAction != null) {
            String actionScope = context + " [rule.antivirus.actions]";
            Set<String> keys = new HashSet<>();
            for (ScanAction action : ScanAction.values()) {
                String key = action.name().toLowerCase(Locale.ROOT).replace('_', '-');
                keys.add(key);
                Boolean required = antivirusChoice(perAction, key, actionScope, "required", "optional");
                if (required != null) actions.put(action, required);
            }
            warnUnknownKeys(perAction, keys, actionScope);
        }
        builder.antivirus(new PolicyRule.AntivirusRule(mode, scanners,
            getBoolean(table, "allow-install", scope), getBoolean(table, "force-update", scope),
            antivirusChoice(table, "on-error", scope, "block", "user"),
            antivirusChoice(table, "on-detection", scope, "abort", "continue"), actions));
    }

    private Boolean antivirusChoice(TomlTable table, String key, String context, String yes, String no) {
        if (!table.contains(key)) return null;
        String value = requireString(table, key, context);
        if (value == null) return null;
        if (yes.equalsIgnoreCase(value)) return true;
        if (no.equalsIgnoreCase(value)) return false;
        errors.add(context + ": " + key + " must be " + yes + " or " + no);
        return null;
    }

    /** The {@code [rule.sftp]} table: parallel transfers cap and the conflict default. */
    private void parseRuleSftp(TomlTable rule, String context, PolicyRule.Builder builder) {
        TomlTable table = getTable(rule, "sftp", context);
        if (table == null) {
            return;
        }
        String tableContext = context + " [rule.sftp]";
        warnUnknownKeys(table, SFTP_KEYS, tableContext);
        Integer maxParallel = null;
        Long parallel = getLong(table, "max-parallel-transfers", tableContext);
        if (parallel != null) {
            if (parallel < de.kortty.model.GlobalSettings.MIN_SFTP_PARALLEL_TRANSFERS
                    || parallel > de.kortty.model.GlobalSettings.MAX_SFTP_PARALLEL_TRANSFERS) {
                errors.add(tableContext + ": max-parallel-transfers must be between "
                    + de.kortty.model.GlobalSettings.MIN_SFTP_PARALLEL_TRANSFERS + " and "
                    + de.kortty.model.GlobalSettings.MAX_SFTP_PARALLEL_TRANSFERS);
            } else {
                maxParallel = parallel.intValue();
            }
        }
        de.kortty.model.SftpConflictDefault conflictDefault = null;
        String conflict = getString(table, "conflict-default", tableContext);
        if (conflict != null) {
            conflictDefault = de.kortty.model.SftpConflictDefault.parseId(conflict);
            if (conflictDefault == null) {
                errors.add(tableContext + ": conflict-default must be \"ask\", \"skip\" or \"overwrite\"");
            }
        }
        PolicyRule.SftpRule sftp = new PolicyRule.SftpRule(maxParallel, conflictDefault);
        if (!sftp.isEmpty()) {
            builder.sftp(sftp);
        }
    }

    /**
     * The {@code [rule.job-scheduler]} table: the hosts JobScheduler webhooks may reach. Each entry is
     * a bare host name ({@code hooks.slack.com}, optionally written {@code *.example.com}); it allows
     * that host and every host below it. An empty array allows any host.
     */
    private void parseRuleJobScheduler(TomlTable rule, String context, PolicyRule.Builder builder) {
        TomlTable table = getTable(rule, "job-scheduler", context);
        if (table == null) {
            return;
        }
        String tableContext = context + " [rule.job-scheduler]";
        warnUnknownKeys(table, JOB_SCHEDULER_KEYS, tableContext);
        boolean empty;
        try {
            TomlArray array = table.getArray("webhook-host-allowlist");
            if (array == null) {
                return;
            }
            empty = array.isEmpty();
        } catch (TomlInvalidTypeException e) {
            errors.add(tableContext + ": webhook-host-allowlist must be an array of host names");
            return;
        }
        if (empty) {
            builder.webhookHostAllowlist(List.of());
            return;
        }
        List<String> raw = getStringArray(table, "webhook-host-allowlist", tableContext);
        if (raw == null) {
            return;
        }
        List<String> hosts = new ArrayList<>();
        boolean valid = true;
        for (String entry : raw) {
            String normalized = WebhookHostAllowlist.normalizeEntry(entry);
            if (normalized == null) {
                errors.add(tableContext + ": webhook-host-allowlist entry \"" + entry
                    + "\" must be a host name such as \"hooks.slack.com\" (no scheme, path, port or user)");
                valid = false;
            } else if (!hosts.contains(normalized)) {
                hosts.add(normalized);
            }
        }
        if (valid) {
            builder.webhookHostAllowlist(hosts);
        }
    }

    /** A cap of 0 would forbid everything and is almost certainly a typo: reject it. */
    private Integer positiveOrNull(Integer value, String key, String context) {
        if (value != null && value == 0) {
            errors.add(context + ": " + key + " must be at least 1");
            return null;
        }
        return value;
    }

    private void parseRuleSessionJournal(TomlTable rule, String context, PolicyRule.Builder builder) {
        TomlTable table = getTable(rule, "session-journal", context);
        if (table == null) {
            return;
        }
        String tableContext = context + " [rule.session-journal]";
        warnUnknownKeys(table, SESSION_JOURNAL_KEYS, tableContext);
        Boolean enforced = getBoolean(table, "enforced", tableContext);
        String logFormat = getString(table, "log-format", tableContext);
        if (logFormat != null) {
            logFormat = logFormat.trim().toLowerCase(java.util.Locale.ROOT);
            if (!SESSION_JOURNAL_LOG_FORMATS.contains(logFormat)) {
                errors.add(tableContext + ": log-format must be \"xml\", \"json\" or \"yaml\"");
                logFormat = null;
            }
        }
        Integer aiMaxLines = getNonNegativeInt(table, "ai-max-lines", tableContext);
        String storagePath = getString(table, "storage-path", tableContext);
        Boolean allowRename = getBoolean(table, "allow-rename", tableContext);
        Boolean allowDelete = getBoolean(table, "allow-delete", tableContext);
        String nameTemplate = getString(table, "name-template", tableContext);
        Boolean aiTitle = getBoolean(table, "ai-title", tableContext);
        Boolean aiScreenshotAnalysis = getBoolean(table, "ai-screenshot-analysis", tableContext);
        Boolean aiAsk = getBoolean(table, "ai-ask", tableContext);
        Integer maxLogParts = getNonNegativeInt(table, "max-log-parts", tableContext);
        if (maxLogParts != null && maxLogParts == 0) {
            errors.add(tableContext + ": max-log-parts must be at least 1");
            maxLogParts = null;
        }
        List<de.kortty.model.SessionJournalReplacement> replacements =
            parseSessionJournalReplacements(table, tableContext);
        Boolean automationAllowed = getBoolean(table, "automation-allowed", tableContext);
        Integer automationMaxRetentionDays = positiveOrNull(
            getNonNegativeInt(table, "automation-max-retention-days", tableContext),
            "automation-max-retention-days", tableContext);
        Integer automationMaxStorageMb = positiveOrNull(
            getNonNegativeInt(table, "automation-max-storage-mb", tableContext),
            "automation-max-storage-mb", tableContext);
        Integer automationMaxJournals = positiveOrNull(
            getNonNegativeInt(table, "automation-max-journals", tableContext),
            "automation-max-journals", tableContext);
        Boolean clickableLinks = getBoolean(table, "clickable-links", tableContext);
        PolicyRule.SessionJournalRule sessionJournal = new PolicyRule.SessionJournalRule(
            enforced, logFormat, aiMaxLines, storagePath, allowRename, allowDelete, nameTemplate,
            aiTitle, aiScreenshotAnalysis, aiAsk, maxLogParts, replacements, automationAllowed,
            automationMaxRetentionDays, automationMaxStorageMb, automationMaxJournals, clickableLinks);
        if (!sessionJournal.isEmpty()) {
            builder.sessionJournal(sessionJournal);
        }
    }

    /**
     * The {@code [[rule.session-journal.replace]]} array: automatic search-and-replace rules.
     *
     * <p>A pattern that does not compile is a hard error rather than a warning. The rules exist to
     * keep secrets out of the journal, and a rule that silently does nothing is worse than a policy
     * file the admin has to fix — they would believe the redaction is in place.</p>
     */
    private List<de.kortty.model.SessionJournalReplacement> parseSessionJournalReplacements(
            TomlTable table, String tableContext) {
        TomlArray array = getTableArray(table, "replace", tableContext);
        if (array == null) {
            return List.of();
        }
        List<de.kortty.model.SessionJournalReplacement> replacements = new ArrayList<>();
        for (int i = 0; i < array.size(); i++) {
            TomlTable entry = array.getTable(i);
            String context = tableContext + " [[replace]] #" + (i + 1);
            warnUnknownKeys(entry, SESSION_JOURNAL_REPLACE_KEYS, context);
            String pattern = requireString(entry, "pattern", context);
            if (pattern == null || pattern.isEmpty()) {
                if (pattern != null) {
                    errors.add(context + ": pattern must not be empty");
                }
                continue;
            }
            String replacement = getString(entry, "replacement", context);
            Boolean regex = getBoolean(entry, "regex", context);
            Boolean ignoreCase = getBoolean(entry, "ignore-case", context);
            String label = getString(entry, "label", context);
            de.kortty.model.SessionJournalReplacement rule = new de.kortty.model.SessionJournalReplacement(
                pattern,
                replacement,
                Boolean.TRUE.equals(regex),
                Boolean.TRUE.equals(ignoreCase),
                label);
            if (Boolean.TRUE.equals(regex)) {
                try {
                    java.util.regex.Pattern.compile(pattern);
                } catch (java.util.regex.PatternSyntaxException e) {
                    errors.add(context + ": pattern is not a valid regular expression: "
                        + e.getDescription());
                    continue;
                }
            }
            replacements.add(rule);
        }
        return replacements;
    }

    private Integer getNonNegativeInt(TomlTable table, String key, String context) {
        Long value = getLong(table, key, context);
        if (value == null) {
            return null;
        }
        if (value < 0 || value > Integer.MAX_VALUE) {
            errors.add(prefix(context) + key + " must be a non-negative integer");
            return null;
        }
        return value.intValue();
    }

    private List<PolicyFile.ScriptHeader> parseScriptHeaders(TomlParseResult toml) {
        TomlArray array = getTableArray(toml, "script-header", "");
        if (array == null) {
            return List.of();
        }
        List<PolicyFile.ScriptHeader> headers = new ArrayList<>();
        for (int i = 0; i < array.size(); i++) {
            TomlTable table = array.getTable(i);
            String context = "[[script-header]] #" + (i + 1);
            warnUnknownKeys(table, SCRIPT_HEADER_KEYS, context);
            String name = requireString(table, "name", context);
            String content = requireString(table, "content", context);
            if (name != null && content != null) {
                headers.add(new PolicyFile.ScriptHeader(name, content));
            }
        }
        return headers;
    }

    private List<PolicyFile.AiProfileDef> parseAiProfiles(TomlParseResult toml) {
        TomlArray array = getTableArray(toml, "ai-profile", "");
        if (array == null) {
            return List.of();
        }
        List<PolicyFile.AiProfileDef> profiles = new ArrayList<>();
        Set<String> seenIds = new HashSet<>();
        for (int i = 0; i < array.size(); i++) {
            TomlTable table = array.getTable(i);
            String context = "[[ai-profile]] #" + (i + 1);
            warnUnknownKeys(table, AI_PROFILE_KEYS, context);
            String id = requireString(table, "id", context);
            String name = requireString(table, "name", context);
            String provider = requireString(table, "provider", context);
            String endpoint = getString(table, "endpoint", context);
            String model = getString(table, "model", context);
            String apiKeyEncrypted = getString(table, "api-key-encrypted", context);
            if (id != null && !id.startsWith(PolicyFile.AI_PROFILE_ID_PREFIX)) {
                errors.add(context + ": id must start with \"" + PolicyFile.AI_PROFILE_ID_PREFIX + "\"");
            }
            if (id != null && !seenIds.add(id)) {
                errors.add(context + ": duplicate id \"" + id + "\"");
            }
            if (provider != null && !KNOWN_PROVIDERS.contains(provider.toLowerCase(Locale.ROOT))) {
                errors.add(context + ": unknown provider \"" + provider + "\" (known: "
                    + String.join(", ", KNOWN_PROVIDERS.stream().sorted().toList()) + ")");
            }
            if (apiKeyEncrypted != null && !PolicyValueCipher.isEncryptedValue(apiKeyEncrypted)) {
                errors.add(context + ": api-key-encrypted must be a " + PolicyValueCipher.PREFIX
                    + " value (create it with: korTTY --encrypt-policy-value)");
            }
            if (id != null && name != null && provider != null) {
                profiles.add(new PolicyFile.AiProfileDef(id, name,
                    provider.toLowerCase(Locale.ROOT), endpoint, model, apiKeyEncrypted));
            }
        }
        return profiles;
    }

    private List<PolicyFile.RuntimeModel> parseRuntimeModels(TomlParseResult toml) {
        TomlTable aiRuntime = getTable(toml, "ai-runtime", "");
        if (aiRuntime == null) {
            return List.of();
        }
        warnUnknownKeys(aiRuntime, Set.of("model"), "[ai-runtime]");
        TomlArray array = getTableArray(aiRuntime, "model", "[ai-runtime]");
        if (array == null) {
            return List.of();
        }
        List<PolicyFile.RuntimeModel> models = new ArrayList<>();
        for (int i = 0; i < array.size(); i++) {
            TomlTable table = array.getTable(i);
            String context = "[[ai-runtime.model]] #" + (i + 1);
            warnUnknownKeys(table, RUNTIME_MODEL_KEYS, context);
            String name = requireString(table, "name", context);
            String runtime = requireString(table, "runtime", context);
            String source = requireString(table, "source", context);
            if (runtime != null && !KNOWN_RUNTIMES.contains(runtime.toLowerCase(Locale.ROOT))) {
                errors.add(context + ": runtime must be one of "
                    + String.join(", ", KNOWN_RUNTIMES.stream().sorted().toList()));
            }
            if (name != null && runtime != null && source != null) {
                models.add(new PolicyFile.RuntimeModel(name, runtime.toLowerCase(Locale.ROOT), source));
            }
        }
        return models;
    }

    private List<PolicyFile.TeamworkSourceDef> parseTeamworkSources(TomlParseResult toml) {
        TomlArray array = getTableArray(toml, "teamwork-source", "");
        if (array == null) {
            return List.of();
        }
        List<PolicyFile.TeamworkSourceDef> sources = new ArrayList<>();
        for (int i = 0; i < array.size(); i++) {
            TomlTable table = array.getTable(i);
            String context = "[[teamwork-source]] #" + (i + 1);
            warnUnknownKeys(table, TEAMWORK_SOURCE_KEYS, context);
            String name = requireString(table, "name", context);
            String type = requireString(table, "type", context);
            String url = requireString(table, "url", context);
            if (type != null && !KNOWN_TEAMWORK_TYPES.contains(type.toLowerCase(Locale.ROOT))) {
                errors.add(context + ": type must be one of "
                    + String.join(", ", KNOWN_TEAMWORK_TYPES.stream().sorted().toList()));
            }
            if (name != null && type != null && url != null) {
                sources.add(new PolicyFile.TeamworkSourceDef(name, type.toLowerCase(Locale.ROOT), url));
            }
        }
        return sources;
    }

    /**
     * The {@code [[organization-memory]]} array. Type and presence errors reject the whole file like every other
     * key. A text problem only drops that block, with a warning: the title or the content over
     * {@value PolicyFile#ORGANIZATION_MEMORY_MAX_CHARS} characters, or one the secret guard refuses. The warning
     * names the field, the category and the line, never the value.
     */
    private List<PolicyFile.OrganizationMemoryBlock> parseOrganizationMemory(TomlParseResult toml) {
        TomlArray array = getTableArray(toml, "organization-memory", "");
        if (array == null) {
            return List.of();
        }
        List<PolicyFile.OrganizationMemoryBlock> blocks = new ArrayList<>();
        int totalCharacters = 0;
        for (int i = 0; i < array.size(); i++) {
            TomlTable table = array.getTable(i);
            String context = "[[organization-memory]] #" + (i + 1);
            warnUnknownKeys(table, ORGANIZATION_MEMORY_KEYS, context);
            String title = requireString(table, "title", context);
            String content = requireString(table, "content", context);
            if (title == null || content == null) {
                continue;
            }
            if (blocks.size() >= PolicyFile.ORGANIZATION_MEMORY_MAX_BLOCKS) {
                warnings.add(context + ": more than " + PolicyFile.ORGANIZATION_MEMORY_MAX_BLOCKS
                    + " organisation memory blocks; this block is ignored");
                continue;
            }
            boolean titleAccepted = organizationTextAccepted(title, "title", context);
            boolean contentAccepted = organizationTextAccepted(content, "content", context);
            if (!titleAccepted || !contentAccepted) {
                continue;
            }
            int characters = title.codePointCount(0, title.length()) + content.codePointCount(0, content.length());
            if (totalCharacters + characters > PolicyFile.ORGANIZATION_MEMORY_MAX_TOTAL_CHARS) {
                warnings.add(context + ": the organisation memory would exceed "
                    + PolicyFile.ORGANIZATION_MEMORY_MAX_TOTAL_CHARS + " characters in all; this block is ignored");
                continue;
            }
            totalCharacters += characters;
            blocks.add(new PolicyFile.OrganizationMemoryBlock(title, content));
        }
        return blocks;
    }

    /** Whether one text of an organisation memory block passes the length limit and the secret guard. */
    private boolean organizationTextAccepted(String text, String field, String context) {
        int length = text.codePointCount(0, text.length());
        if (length > PolicyFile.ORGANIZATION_MEMORY_MAX_CHARS) {
            warnings.add(context + ": " + field + " has " + length + " characters, the limit is "
                + PolicyFile.ORGANIZATION_MEMORY_MAX_CHARS + "; the block is ignored");
            return false;
        }
        // The text is checked as the other write paths check it: invisible characters are removed first, so a zero-width
        // space inside a keyword cannot hide the secret.
        AiSecretGuard.Result check = AiSecretGuard.check(
            de.kortty.memory.external.ExternalMemoryReader.sanitize(text).text(), List.of());
        if (!check.ok()) {
            AiSecretGuard.Finding first = check.first().orElseThrow();
            warnings.add(context + ": " + field + " looks like a secret (" + first.category() + " on line "
                + first.line() + "); the block is ignored");
            return false;
        }
        return true;
    }

    // ---- typed getters that convert tomlj type mismatches into admin-readable errors ----------

    private TomlTable getTable(TomlTable parent, String key, String context) {
        try {
            return parent.getTable(key);
        } catch (TomlInvalidTypeException e) {
            errors.add(prefix(context) + key + " must be a table");
            return null;
        }
    }

    private TomlArray getTableArray(TomlTable parent, String key, String context) {
        try {
            TomlArray array = parent.getArray(key);
            if (array == null) {
                return null;
            }
            for (int i = 0; i < array.size(); i++) {
                if (!(array.get(i) instanceof TomlTable)) {
                    errors.add(prefix(context) + key + " must be an array of tables ([[" + key + "]])");
                    return null;
                }
            }
            return array;
        } catch (TomlInvalidTypeException e) {
            errors.add(prefix(context) + key + " must be an array of tables ([[" + key + "]])");
            return null;
        }
    }

    private String getString(TomlTable table, String key, String context) {
        try {
            String value = table.getString(key);
            return value == null || value.isBlank() ? null : value.trim();
        } catch (TomlInvalidTypeException e) {
            errors.add(prefix(context) + key + " must be a string");
            return null;
        }
    }

    private String requireString(TomlTable table, String key, String context) {
        String value = getString(table, key, context);
        if (value == null && !table.contains(key)) {
            errors.add(prefix(context) + key + " is required");
        } else if (value == null) {
            errors.add(prefix(context) + key + " must be a non-empty string");
        }
        return value;
    }

    private Boolean getBoolean(TomlTable table, String key, String context) {
        try {
            return table.getBoolean(key);
        } catch (TomlInvalidTypeException e) {
            errors.add(prefix(context) + key + " must be true or false");
            return null;
        }
    }

    private Long getLong(TomlTable table, String key, String context) {
        try {
            return table.getLong(key);
        } catch (TomlInvalidTypeException e) {
            errors.add(prefix(context) + key + " must be an integer");
            return null;
        }
    }

    private List<String> getStringArray(TomlTable table, String key, String context) {
        try {
            TomlArray array = table.getArray(key);
            if (array == null) {
                return null;
            }
            List<String> values = new ArrayList<>();
            for (int i = 0; i < array.size(); i++) {
                Object element = array.get(i);
                if (!(element instanceof String s) || s.isBlank()) {
                    errors.add(prefix(context) + key + " must be an array of non-empty strings");
                    return null;
                }
                values.add(s.trim());
            }
            return values;
        } catch (TomlInvalidTypeException e) {
            errors.add(prefix(context) + key + " must be an array of strings");
            return null;
        }
    }

    private void warnUnknownKeys(TomlTable table, Set<String> known, String context) {
        for (String key : table.keySet()) {
            if (!known.contains(key)) {
                warnings.add(prefix(context) + "unknown key \"" + key + "\" (ignored)");
            }
        }
    }

    private static Set<String> lowercasedSet(List<String> values) {
        if (values == null) {
            return Set.of();
        }
        Set<String> normalized = new HashSet<>();
        values.forEach(value -> normalized.add(value.toLowerCase(Locale.ROOT)));
        return normalized;
    }

    private static String prefix(String context) {
        return context.isEmpty() ? "" : context + ": ";
    }
}
