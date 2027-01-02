package de.kortty.antivirus;

import de.kortty.model.AntivirusSettings;
import de.kortty.policy.AntivirusPolicy;
import de.kortty.policy.EffectivePolicy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Set;
import org.testng.annotations.Test;
import static org.testng.Assert.*;

public class VirusGuardTest {
    private static final byte[] CONTENT = {1, 2, 3};
    private static final AntivirusPolicy FREE = EffectivePolicy.unrestricted().antivirus();

    @Test
    public void noUserExceptionCanReleaseAnInfectedFile() throws Exception {
        var settings = new AntivirusSettings();
        settings.setEnabled(true);
        settings.setOnError("warn");
        var seen = new ArrayList<ScanResult>();
        try (var context = VirusGuard.use(new VirusGuard.Context(settings, FREE, ScanResult::infected));
             var observer = VirusGuard.observe(seen::add)) {
            for (var action : ScanAction.values()) {
                var failure = expectThrows(ScanBlockedException.class,
                    () -> VirusGuard.check(action, CONTENT, "demo"));
                assertTrue(failure.infected());
            }
            assertEquals(seen.size(), ScanAction.values().length);
        }
    }

    @Test
    public void mandatoryWinsWhenSettingsAndScannerDisagree() throws Exception {
        var settings = new AntivirusSettings();
        settings.setEnabled(true);
        settings.setOnError("warn");
        settings.setScanEnabled(ScanAction.DOWNLOAD, false);
        var strict = new AntivirusPolicy(false, Set.of(ScanAction.DOWNLOAD), Set.of(), false, false, false, true);
        try (var context = VirusGuard.use(new VirusGuard.Context(settings, strict, () -> ScanResult.unchecked("timeout")))) {
            assertTrue(VirusGuard.abortBatch());
            assertEquals(VirusGuard.strongest(ScanAction.UPLOAD, ScanAction.DOWNLOAD), ScanAction.DOWNLOAD);
            VirusGuard.check(ScanAction.UPLOAD, CONTENT, "demo");
            assertThrows(ScanBlockedException.class, () -> VirusGuard.check(ScanAction.DOWNLOAD, CONTENT, "demo"));
            settings.setEnabled(false);
            assertTrue(VirusGuard.enabled(ScanAction.DOWNLOAD));
            assertFalse(VirusGuard.enabled(ScanAction.UPLOAD));
        }
    }

    @Test
    public void unattendedAskDoesNotOpenAnyDialog() throws Exception {
        var settings = new AntivirusSettings();
        settings.setEnabled(true);
        settings.setOnError("ask");
        try (var context = VirusGuard.use(new VirusGuard.Context(settings, FREE, () -> ScanResult.unchecked("offline")))) {
            assertThrows(ScanBlockedException.class, () -> VirusGuard.check(ScanAction.JOB_UPLOAD, CONTENT, "demo"));
            assertThrows(ScanBlockedException.class, () -> VirusGuard.external(ScanAction.JOB_DOWNLOAD));
        }
    }

    @Test
    public void dedicatedActionCanBeDisabledUnlessTheTransferIsMandatory() throws Exception {
        var settings = new AntivirusSettings();
        settings.setEnabled(true);
        settings.setScanEnabled(ScanAction.EDITOR, false);
        try (var context = VirusGuard.use(new VirusGuard.Context(settings, FREE, ScanResult::infected))) {
            VirusGuard.check(VirusGuard.forOperation(ScanAction.EDITOR, ScanAction.DOWNLOAD), CONTENT, "demo");
            assertThrows(ScanBlockedException.class, () -> VirusGuard.check(ScanAction.DOWNLOAD, CONTENT, "demo"));
        }
        var strict = new AntivirusPolicy(false, Set.of(ScanAction.DOWNLOAD), Set.of(), false, false, false, null);
        try (var context = VirusGuard.use(new VirusGuard.Context(settings, strict, ScanResult::infected))) {
            assertThrows(ScanBlockedException.class, () ->
                VirusGuard.check(VirusGuard.forOperation(ScanAction.EDITOR, ScanAction.DOWNLOAD), CONTENT, "demo"));
        }
    }

    @Test
    public void cannotReleaseAChangedFileEvenOnWarning() throws Exception {
        var settings = new AntivirusSettings();
        settings.setEnabled(true);
        settings.setOnError("warn");
        Path file = Files.createTempFile("kortty-changing-", ".dat");
        try (var context = VirusGuard.use(new VirusGuard.Context(settings, FREE, () -> {
            try {
                Files.write(file, CONTENT);
            } catch (java.io.IOException error) {
                throw new AssertionError(error);
            }
            return ScanResult.unchecked("offline");
        }))) {
            assertThrows(ScanBlockedException.class, () -> VirusGuard.check(ScanAction.DOWNLOAD, file));
            assertThrows(java.io.IOException.class, () -> VirusGuard.prepare(ScanAction.UPLOAD, file.getParent()));
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @Test
    public void uploadsKeepTheTestedBytesAndCleanUp() throws Exception {
        var file = Files.createTempFile("kortty-upload-test-", ".txt");
        try (var context = VirusGuardFixture.scan(ScanResult.Status.CLEAN, false)) {
            Files.write(file, CONTENT);
            Path copy;
            try (var prepared = VirusGuard.prepare(ScanAction.UPLOAD, file)) {
                copy = prepared.path();
                Files.writeString(file, "later");
                assertEquals(Files.readAllBytes(copy), CONTENT);
            }
            assertFalse(Files.exists(copy));
        } finally {
            Files.deleteIfExists(file);
        }
    }
}
