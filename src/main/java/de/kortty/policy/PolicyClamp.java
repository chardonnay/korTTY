package de.kortty.policy;

import de.kortty.model.AiProfile;
import de.kortty.model.GlobalSettings;
import de.kortty.model.TeamworkSourceConfig;

import java.util.ArrayList;
import java.util.List;

/**
 * Forces policy-managed values onto a {@link GlobalSettings} instance. Called by
 * {@link de.kortty.core.GlobalSettingsManager} after every load (including
 * {@code reloadIfChanged()}, so hand-edits to {@code global-settings.xml} are re-clamped) and again
 * before every save (defense in depth — a locked control can never persist a diverging value).
 *
 * <p>Only settings that already exist in {@code GlobalSettings} are clamped here; policy dimensions
 * without a settings field (per-AI-subfeature switches, server access, load-into-editor mode, …)
 * are enforced at their feature gates via {@link PolicyManager#effective()}.
 */
public final class PolicyClamp {

    private final EffectivePolicy policy;

    public PolicyClamp(EffectivePolicy policy) {
        this.policy = policy;
    }

    /**
     * The list references temporarily swapped out for a marshal, so {@link #afterSave} can restore
     * the live lists without any in-place mutation of the settings a concurrent reader may hold.
     */
    public record MarshalScope(GlobalSettings settings,
                               List<AiProfile> savedAiProfiles,
                               List<TeamworkSourceConfig> savedTeamworkSources) {
        static final MarshalScope NONE = new MarshalScope(null, null, null);
    }

    /** Applies every forced scalar value and (re)injects policy-managed objects. */
    public void apply(GlobalSettings settings) {
        if (policy.fromPolicyFile()) {
            applyScalars(settings);
            applyAiInternetMode(settings);
            applyManagedAiProfiles(settings);
            applyManagedTeamworkSources(settings);
        }
        refreshEnterpriseAiProfiles(settings);
    }

    /**
     * Resets every profile's internet-access mode when the policy forbids AI web access.
     *
     * <p>Separate from {@link #applyScalars}: this reaches into the AI profiles rather than a
     * settings scalar. Only the enum field of each profile is overwritten — the list itself is
     * never touched, so a concurrent reader iterating {@code getAiProfiles()} is unaffected.
     * Policy-provided profiles are clamped too: they never declare a mode, but a stale value from
     * an earlier policy revision must not survive.</p>
     */
    private void applyAiInternetMode(GlobalSettings settings) {
        if (policy.aiInternetAllowed()) {
            return;
        }
        List<AiProfile> profiles = settings.getAiProfiles();
        if (profiles == null) {
            return;
        }
        for (AiProfile profile : profiles) {
            if (profile != null && profile.getInternetAccessMode().isEnabled()) {
                profile.setInternetAccessMode(de.kortty.model.AiInternetAccessMode.DISABLED);
            }
        }
    }

    /** Forces every policy-controlled scalar value; never touches the managed-object lists. */
    private void applyScalars(GlobalSettings settings) {
        if (!policy.aiAllowed()) {
            settings.setAiFeaturesEnabled(false);
        }
        if (policy.agentExecution() == AgentExecutionMode.READ_ONLY || !policy.aiAgentAllowed()) {
            settings.setTerminalAgentExecutionEnabled(false);
        }
        if (policy.agentExecution() == AgentExecutionMode.CONFIRM) {
            settings.setTerminalAgentConfirmMutatingCommandSets(true);
        }
        if (policy.aiMemoryFeatureDenied() || policy.userMemoryMode() == UserMemoryMode.DISABLED) {
            // The user's own memory files switch off with the feature or with user-memory = "disabled". Organisation
            // memory is not switched by this setting: the memory service sends it on its own gate.
            settings.setAiMemoryEnabled(false);
        }
        if (policy.isManaged(ManagedSetting.AI_MEMORY_LEARNING) && policy.aiMemoryLearningMode() != null) {
            settings.setAiMemoryLearningMode(policy.aiMemoryLearningMode());
        }
        if (policy.isManaged(ManagedSetting.AI_SKILL_CREATION)) {
            settings.setAiSkillAutoCreate(policy.aiSkillCreationAllowed());
        }
        if (policy.isManaged(ManagedSetting.AI_AGENT_TRIAGE) && policy.aiAgentTriageMode() != null) {
            settings.setAiAgentTriageMode(policy.aiAgentTriageMode());
        }
        if (policy.isManaged(ManagedSetting.AI_SKILL_STATISTICS)) {
            settings.setAiSkillStatisticsEnabled(policy.aiSkillStatisticsAllowed());
        }
        if (!policy.updatesEnabled()) {
            settings.setUpdateChecksEnabled(false);
        }
        if (!policy.telemetryAllowed()) {
            settings.setTelemetryEnabled(false);
        }
        if (!policy.terminalRecordingAllowed()) {
            settings.setTerminalRecordingEnabled(false);
        }
        if (!policy.controlApiAllowed()) {
            settings.setControlApiEnabled(false);
        } else if (policy.isManaged(ManagedSetting.CONTROL_API)) {
            // The only default-OFF setting in this group, and the only one where "locked at whatever
            // the user left it" is not what the policy said. A managed control is disabled, never
            // assigned, so an administrator who writes control-api = "allow" to turn the API on for
            // the fleet would otherwise lock every fresh profile's checkbox in the OFF position —
            // with no way for the user to correct it. Both reference pages promise the opposite.
            settings.setControlApiEnabled(true);
        }
        if (!policy.mcpServerAllowed()) {
            // Default off and never forced on: an administrator's "allow" only leaves the choice with
            // the user, because an MCP client is usually driven by a cloud model.
            settings.setMcpServerEnabled(false);
            settings.setMcpWriteToolsEnabled(false);
        }
        if (!policy.terminalTriggersAllowed()) {
            settings.setTerminalTriggersEnabled(false);
        } else if (policy.isManaged(ManagedSetting.TERMINAL_TRIGGERS)) {
            // terminal-triggers = "allow" locks the switch: on, as the policy said, even when the user had
            // switched it off before.
            settings.setTerminalTriggersEnabled(true);
        }
        if (!policy.desktopNotificationsAllowed()) {
            // Denied: every notification switch is forced off, so Settings shows what korTTY does. An
            // allow changes nothing here — it leaves each switch with the user.
            settings.setCodingAgentNotificationsEnabled(false);
            settings.setTerminalBellNotificationsEnabled(false);
            settings.setCommandFinishedNotificationsEnabled(false);
            settings.setRemoteTerminalNotificationsEnabled(false);
            settings.setAiRunToastsEnabled(false);
        }
        if (policy.pasteWarningFloor() != null) {
            // A floor, not a fixed value: a user who asks more often than the policy demands keeps it.
            settings.setPasteWarningMode(de.kortty.paste.PasteWarningMode.mostRestrictive(
                settings.getPasteWarningMode(), policy.pasteWarningFloor()));
        }
        if (policy.isolationFloor() != null) {
            // A floor, like the paste warning: a user who isolates more than the policy demands keeps it.
            settings.setConnectionIsolationDefault(de.kortty.isolation.IsolationLevel.mostRestrictive(
                settings.getConnectionIsolationDefault(), policy.isolationFloor()));
        }
        if (!policy.osc52ClipboardWriteAllowed()) {
            settings.setOsc52ClipboardWriteEnabled(false);
        }
        if (!policy.osc5522ClipboardReadAllowed()) {
            settings.setOsc5522ClipboardReadEnabled(false);
        }
        if (policy.sessionRestoreMode() != null) {
            settings.setSessionRestoreMode(policy.sessionRestoreMode());
        }
        if (policy.sessionRestoreOutput() != null) {
            settings.setSessionRestoreScrollback(policy.sessionRestoreOutput());
        }
        if (policy.sftpMaxParallelTransfers() != null) {
            // A cap, not a fixed value: a user who copies fewer files at once keeps that.
            settings.setSftpParallelTransfers(
                policy.sftp().capParallel(settings.getSftpParallelTransfers()));
        }
        if (policy.sftpConflictDefault() != null) {
            settings.setSftpConflictDefault(policy.sftpConflictDefault());
        }
        if (policy.requireMasterPassword()) {
            settings.setRequireMasterPasswordOnStartup(true);
            // A forced master password rules out the insecure auto-unlock path.
            settings.setSkipMasterPasswordPrompt(false);
        }
        if (policy.enforceHostKeyCheck()) {
            settings.setHostKeyCheckDisabledForAllConnections(false);
            settings.setHostKeyCheckDisabledGroups(java.util.List.of());
        }
        if (policy.logging().directory() != null) {
            settings.setLogDirectoryPath(policy.logging().directory());
        }
        if (policy.logging().retentionDays() != null) {
            settings.setLogRetentionDays(policy.logging().retentionDays());
        }
        if (policy.backup().interval() != null) {
            settings.setAutoBackupInterval(policy.backup().interval());
        }
        if (policy.backup().directory() != null) {
            settings.setAutoBackupDirectory(policy.backup().directory());
        }
        PolicyRule.SessionJournalRule sessionJournal = policy.sessionJournal();
        if (sessionJournal.logFormat() != null) {
            de.kortty.model.SessionJournalLogFormat format =
                de.kortty.model.SessionJournalLogFormat.fromKey(sessionJournal.logFormat());
            if (format != null) {
                settings.setSessionJournalLogFormat(format);
            }
        }
        if (sessionJournal.aiMaxLines() != null) {
            settings.setSessionJournalAiMaxLines(sessionJournal.aiMaxLines());
        }
        if (sessionJournal.storagePath() != null) {
            settings.setSessionJournalStoragePath(sessionJournal.storagePath());
        }
        if (Boolean.TRUE.equals(sessionJournal.aiTitle())) {
            settings.setSessionJournalAiTitleEnabled(true);
        }
        if (sessionJournal.aiScreenshotAnalysis() != null) {
            settings.setSessionJournalAiScreenshotAnalysisEnabled(sessionJournal.aiScreenshotAnalysis());
        }
    }

    /**
     * Prepares {@code settings} for marshaling: re-forces the scalar clamps (defense in depth) and
     * swaps the managed-object lists for filtered copies that exclude policy-managed entries, so
     * they never reach the user XML. Crucially the live lists are <b>not mutated in place</b> — a
     * concurrent reader iterating {@code getAiProfiles()} on another thread can never see a
     * {@link java.util.ConcurrentModificationException}. Always pair with
     * {@link #afterSave(MarshalScope)} in a {@code finally} block.
     */
    public MarshalScope beforeSave(GlobalSettings settings) {
        if (policy.fromPolicyFile()) {
            applyScalars(settings);
            applyAiInternetMode(settings);
        }
        List<AiProfile> savedProfiles = settings.exchangeAiProfilesForMarshal(
            withoutManaged(settings.getAiProfiles(),
                profile -> profile != null && profile.isPolicyManaged()));
        List<TeamworkSourceConfig> savedSources = settings.exchangeTeamworkSourcesForMarshal(
            withoutManaged(settings.getTeamworkSources(),
                source -> source != null && source.isPolicyManaged()));
        return new MarshalScope(settings, savedProfiles, savedSources);
    }

    /** Restores the live lists swapped out by {@link #beforeSave(GlobalSettings)}. */
    public void afterSave(MarshalScope scope) {
        if (scope == null || scope.settings() == null) {
            return;
        }
        scope.settings().exchangeAiProfilesForMarshal(scope.savedAiProfiles());
        scope.settings().exchangeTeamworkSourcesForMarshal(scope.savedTeamworkSources());
    }

    // ---- managed objects: rebuilt from the policy on every load ----

    private void applyManagedAiProfiles(GlobalSettings settings) {
        List<AiProfile> profiles = settings.getAiProfiles();
        profiles.removeIf(profile -> profile != null
            && (profile.isPolicyManaged()
                || (profile.getId() != null
                    && profile.getId().startsWith(PolicyFile.AI_PROFILE_ID_PREFIX))));
        for (PolicyFile.AiProfileDef def : policy.aiProfiles()) {
            profiles.add(PolicyAiProfileSupport.toAiProfile(def));
        }
    }

    public static void refreshEnterpriseAiProfiles(GlobalSettings settings) {
        var existing = settings.getAiProfiles();
        var managed = de.kortty.enterprise.EnterpriseAiPackages.profiles();
        if (managed.isEmpty() && existing.stream().noneMatch(PolicyClamp::isEnterpriseAiProfile)) return;
        var profiles = new java.util.ArrayList<>(existing);
        profiles.removeIf(PolicyClamp::isEnterpriseAiProfile);
        profiles.addAll(managed);
        settings.exchangeAiProfilesForMarshal(profiles);
    }

    private static boolean isEnterpriseAiProfile(AiProfile profile) {
        return profile != null && profile.getId() != null
            && profile.getId().startsWith(de.kortty.enterprise.EnterpriseAiPackages.PROFILE_PREFIX);
    }

    private void applyManagedTeamworkSources(GlobalSettings settings) {
        List<TeamworkSourceConfig> sources = settings.getTeamworkSources();
        sources.removeIf(source -> source != null
            && (source.isPolicyManaged()
                || (source.getId() != null && source.getId().startsWith("policy-teamwork-"))));
        int index = 0;
        for (PolicyFile.TeamworkSourceDef def : policy.teamworkSources()) {
            sources.add(PolicyAiProfileSupport.toTeamworkSource(def, ++index));
        }
    }

    /** A new list with the managed entries removed; the source list is only read, never mutated. */
    private static <T> List<T> withoutManaged(List<T> source, java.util.function.Predicate<T> managed) {
        List<T> filtered = new ArrayList<>(source.size());
        for (T element : source) {
            if (!managed.test(element)) {
                filtered.add(element);
            }
        }
        return filtered;
    }
}
