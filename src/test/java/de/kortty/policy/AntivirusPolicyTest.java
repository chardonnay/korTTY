package de.kortty.policy;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;

import de.kortty.antivirus.ScanAction;
import de.kortty.core.GlobalSettingsManager;
import de.kortty.model.AntivirusSettings;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Set;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

class AntivirusPolicyTest {
    private static final PolicyIdentity USER = new PolicyIdentity() {
        @Override public String userName() { return "alice"; }
        @Override public Set<String> osGroups() { return Set.of("ops"); }
    };

    private Path dir;

    @BeforeMethod
    void setUp() throws IOException {
        dir = Files.createTempDirectory("kortty-av-policy-");
    }

    @AfterMethod(alwaysRun = true)
    void cleanUp() throws IOException {
        try (var paths = Files.walk(dir)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        }
    }

    private PolicyLoadResult load(String rules) throws IOException {
        Path file = dir.resolve("kortty-policy.toml");
        Files.writeString(file, "[meta]\nschema-version = 1\norganization = \"Test\"\n" + rules);
        return PolicyLoader.load(file);
    }

    private EffectivePolicy resolve(String rules) throws IOException {
        PolicyLoadResult loaded = load(rules);
        assertWithMessage("Errors: %s", loaded.errors()).that(loaded.isValid()).isTrue();
        assertThat(loaded.warnings()).isEmpty();
        return EffectivePolicy.resolve(loaded.file(), USER);
    }

    @Test
    void defaultIsOptInAndChoicesRoundTrip() throws Exception {
        GlobalSettingsManager manager = new GlobalSettingsManager(dir);
        manager.load();
        AntivirusSettings settings = manager.getSettings().getAntivirus();
        AntivirusPolicy policy = EffectivePolicy.unrestricted().antivirus();
        assertThat(settings.isEnabled()).isFalse();
        assertThat(settings.isPromptDismissed()).isFalse();
        assertThat(settings.getScanner()).isEqualTo("auto");
        assertThat(settings.getOnError()).isEqualTo("block");
        assertThat(settings.isAutoUpdate()).isTrue();
        assertThat(policy.abortBatch(settings)).isFalse();
        for (ScanAction action : ScanAction.values()) {
            assertThat(settings.isScanEnabled(action)).isTrue();
            assertThat(policy.shouldScan(settings, action)).isFalse();
        }
        settings.setEnabled(true);
        settings.setPromptDismissed(true);
        settings.setScanner("clamav");
        settings.setOnError("ask");
        settings.setScanEnabled(ScanAction.PREVIEW, false);
        settings.setScanEnabled(ScanAction.JOB_UPLOAD, false);
        manager.save();
        GlobalSettingsManager reloaded = new GlobalSettingsManager(dir);
        reloaded.load();
        AntivirusSettings saved = reloaded.getSettings().getAntivirus();
        assertThat(saved.getScanner()).isEqualTo("clamav");
        assertThat(saved.isPromptDismissed()).isTrue();
        assertThat(saved.getOnError()).isEqualTo("ask");
        assertThat(policy.shouldScan(saved, ScanAction.PREVIEW)).isFalse();
        assertThat(policy.shouldScan(saved, ScanAction.JOB_UPLOAD)).isFalse();
        assertThat(policy.shouldScan(saved, ScanAction.JOB_DOWNLOAD)).isTrue();
        AntivirusSettings draft = new AntivirusSettings(saved);
        draft.setScanEnabled(ScanAction.PREVIEW, true);
        assertThat(saved.isScanEnabled(ScanAction.PREVIEW)).isFalse();
    }

    @Test
    void highestTierWinsPerKeyAndSameTierCanOnlyNarrowScannerChoice() throws IOException {
        EffectivePolicy active = resolve("""
            [[rule]]
            [rule.antivirus]
            mode = "required"
            allowed-scanners = ["avast"]
            allow-install = false
            on-error = "block"
            [[rule]]
            groups = ["ops"]
            [rule.antivirus]
            allowed-scanners = ["Sophos", "clamav"]
            on-detection = "continue"
            [rule.antivirus.actions]
            download = "required"
            job-download = "required"
            [[rule]]
            groups = ["ops"]
            [rule.antivirus]
            allowed-scanners = ["eset", "clamav"]
            on-detection = "abort"
            [rule.antivirus.actions]
            download = "optional"
            [[rule]]
            users = ["alice"]
            [rule.antivirus]
            mode = "optional"
            [rule.antivirus.actions]
            job-download = "optional"
            """);
        AntivirusPolicy policy = active.antivirus();
        assertThat(active.isManaged(ManagedSetting.ANTIVIRUS)).isTrue();
        assertThat(policy.required()).isTrue();
        assertThat(policy.mandatory()).containsExactly(ScanAction.DOWNLOAD);
        assertThat(policy.allowedScanners()).containsExactly("clamav");
        assertThat(policy.allowInstall()).isFalse();
        assertThat(policy.forceBlock()).isTrue();
        assertThat(policy.abortBatch(new AntivirusSettings())).isTrue();
        assertThat(policy.managed(ScanAction.DOWNLOAD)).isTrue();
        assertThat(policy.managed(ScanAction.JOB_DOWNLOAD)).isFalse();
    }

    @Test
    void mandatoryTransfersAlsoProtectUnattendedJobs() throws IOException {
        var policy = resolve("""
            [[rule]]
            [rule.antivirus.actions]
            upload = "required"
            download = "required"
            job-upload = "optional"
            """).antivirus();
        assertThat(policy.required(ScanAction.JOB_UPLOAD)).isTrue();
        assertThat(policy.required(ScanAction.JOB_DOWNLOAD)).isTrue();
    }

    @Test
    void mandatoryActionsCannotBeWeakenedByLocalSettings() throws Exception {
        EffectivePolicy active = resolve("""
            [[rule]]
            [rule.antivirus]
            allowed-scanners = ["clamav"]
            force-update = true
            on-error = "block"
            on-detection = "abort"
            [rule.antivirus.actions]
            editor = "required"
            write-back = "required"
            job-upload = "required"
            """);
        GlobalSettingsManager manager = new GlobalSettingsManager(dir);
        manager.setPolicyClamp(new PolicyClamp(active));
        manager.load();
        AntivirusSettings settings = manager.getSettings().getAntivirus();
        assertThat(settings.isEnabled()).isTrue();
        settings.setScanner("avast");
        settings.setEnabled(false);
        settings.setOnError("warn");
        settings.setAutoUpdate(false);
        settings.setAbortBatch(false);
        for (ScanAction action : ScanAction.values()) {
            settings.setScanEnabled(action, false);
            assertThat(active.antivirus().shouldScan(settings, action))
                .isEqualTo(Set.of(ScanAction.EDITOR, ScanAction.WRITE_BACK, ScanAction.JOB_UPLOAD).contains(action));
        }
        assertThat(active.antivirus().abortBatch(settings)).isTrue();
        manager.save();
        GlobalSettingsManager plain = new GlobalSettingsManager(dir);
        plain.load();
        AntivirusSettings saved = plain.getSettings().getAntivirus();
        assertThat(saved.getScanner()).isEqualTo("auto");
        assertThat(saved.isEnabled()).isTrue();
        assertThat(saved.isAutoUpdate()).isTrue();
        assertThat(saved.isAbortBatch()).isTrue();
        assertThat(saved.getOnError()).isEqualTo("block");
        assertThat(saved.isScanEnabled(ScanAction.JOB_UPLOAD)).isTrue();
        assertThat(saved.isScanEnabled(ScanAction.DOWNLOAD)).isFalse();
    }

    @Test
    void disabledForbidsEvenAnInstalledProviderAndLockdownNeverReleasesFiles() throws IOException {
        AntivirusPolicy disabled = resolve("[[rule]]\n[rule.antivirus]\nmode = 'disabled'").antivirus();
        AntivirusSettings settings = new AntivirusSettings();
        settings.setEnabled(true);
        assertThat(disabled.allowInstall()).isFalse();
        assertThat(disabled.allowedScanner("clamav")).isFalse();
        assertThat(disabled.shouldScan(settings, ScanAction.EDITOR)).isFalse();
        disabled.apply(settings);
        assertThat(settings.isEnabled()).isFalse();
        AntivirusPolicy lockdown = EffectivePolicy.lockdown().antivirus();
        assertThat(lockdown.allowedScanners()).isEmpty();
        for (ScanAction action : ScanAction.values()) {
            assertThat(lockdown.required(action)).isTrue();
        }
    }

    @Test
    void emptyListAndConflictsDoNotFallBackToAnyProvider() throws IOException {
        String header = "[[rule]]\n[rule.antivirus]\nmode = 'required'\n";
        for (String restrictions : new String[] {
            "allowed-scanners = []",
            "allowed-scanners = ['amsi']\n[[rule]]\n[rule.antivirus]\nallowed-scanners = ['eset']",
            "[[rule]]\n[rule.antivirus]\nmode = 'disabled'"
        }) {
            AntivirusPolicy policy = resolve(header + restrictions).antivirus();
            assertThat(policy.allowedScanners()).isEmpty();
            assertThat(policy.allowInstall()).isFalse();
            assertThat(policy.forceBlock()).isTrue();
            for (ScanAction action : ScanAction.values()) assertThat(policy.required(action)).isTrue();
        }
    }

    @Test
    void badValuesRejectTheEntireFileAndUnknownKeysOnlyWarn() throws IOException {
        String header = "[[rule]]\n[rule.antivirus]\n";
        for (String invalid : new String[] {
            "mode = 'bad'", "mode = ''", "allowed-scanners = ['auto']", "allowed-scanners = 'clamav'",
            "on-error = 'warn'", "on-detection = true", "actions.download = false", "allow-install = 1",
            "force-update = 'no'", "actions = []"
        }) {
            assertWithMessage(invalid).that(load(header + invalid).isValid()).isFalse();
        }
        PolicyLoadResult future = load(header + "actions.new-feature = 'required'");
        assertThat(future.isValid()).isTrue();
        assertThat(future.warnings()).hasSize(1);
    }
}
