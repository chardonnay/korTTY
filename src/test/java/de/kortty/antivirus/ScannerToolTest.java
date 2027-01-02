package de.kortty.antivirus;

import com.google.gson.Gson;
import com.sun.jna.Native;
import com.sun.jna.WString;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.ptr.PointerByReference;
import de.kortty.update.OperatingSystem;
import de.kortty.update.PlatformProfile;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import org.testng.SkipException;
import org.testng.annotations.Test;

import static de.kortty.antivirus.ScanResult.Status.*;
import static de.kortty.update.OperatingSystem.*;
import static com.google.common.truth.Truth.assertThat;

class ScannerToolTest {
    private static final Path FILE = Path.of("sample.txt").toAbsolutePath();

    @Test(timeOut = 30000)
    void realAmsiReadinessProbeUsesOnlyOrdinaryText() throws Exception {
        if (PlatformProfile.current().operatingSystem() != WINDOWS || !Scanners.available().contains("amsi")) {
            throw new SkipException("No registered Windows AMSI provider");
        }
        // A registered provider can be inactive on a Windows Server image. Check the
        // host's native response independently before asserting the adapter's verdict.
        var api = Native.load(WindowsAmsi.library().toString(), WindowsAmsi.Api.class);
        var context = new PointerByReference();
        int init = api.AmsiInitialize(new WString("korTTY"), context);
        boolean available = init == 0 && context.getValue() != null;
        if (available) {
            try {
                byte[] sample = "korTTY scanner readiness check\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
                var verdict = new IntByReference(-1);
                int hr = api.AmsiScanBuffer(context.getValue(), sample, sample.length, new WString("sample.txt"),
                    null, verdict);
                available = hr == 0 && verdict.getValue() >= 0;
                if (available) assertThat(verdict.getValue()).isAnyOf(0, 1);
            } finally {
                api.AmsiUninitialize(context.getValue());
            }
        }
        ScanResult result = Scanners.test("amsi");
        assertThat(result.status()).isEqualTo(available ? CLEAN : UNCHECKED);
        if (!available) {
            try (var ignored = VirusGuardFixture.scan(result.status(), false)) {
                org.testng.Assert.assertThrows(ScanBlockedException.class,
                    () -> VirusGuard.check(ScanAction.EDITOR, new byte[]{1}, "sample.txt"));
            }
        }
    }

    @Test
    void rejectedInputsDoNotStartAnArbitraryProgram() {
        assertThat(Scanners.test("not-a-provider").status()).isEqualTo(UNCHECKED);
        assertThat(Scanners.test(null).status()).isEqualTo(UNCHECKED);
        assertThat(Scanners.scan("clamav", null, "data").status()).isEqualTo(UNCHECKED);
        assertThat(Scanners.scan("clamav", (Path) null).status()).isEqualTo(UNCHECKED);
        assertThat(Scanners.targetName("../../--help *.txt")).isEqualTo("sample.txt");
        assertThat(Scanners.targetName("test.*/secret")).isEqualTo("sample.bin");
        assertThat(Scanners.targetName("test.txt\n--command")).isEqualTo("sample.bin");
        assertThat(Scanners.targetName(null)).isEqualTo("sample.bin");
    }

    @Test
    void amsiSeparatesCallFailureFromProviderDecision() {
        assertThat(WindowsAmsi.verdict(-1, 0).status()).isEqualTo(UNCHECKED);
        assertThat(WindowsAmsi.verdict(0, -1).status()).isEqualTo(UNCHECKED);
        assertThat(WindowsAmsi.verdict(0, 100).status()).isEqualTo(UNCHECKED);
        assertThat(WindowsAmsi.verdict(0, 0).status()).isEqualTo(CLEAN);
        assertThat(WindowsAmsi.verdict(0, 1).status()).isEqualTo(CLEAN);
        assertThat(WindowsAmsi.verdict(0, 0x4000).status()).isEqualTo(INFECTED);
        assertThat(WindowsAmsi.verdict(0, 0x4fff).status()).isEqualTo(INFECTED);
        assertThat(WindowsAmsi.verdict(0, 0x8000).status()).isEqualTo(INFECTED);
    }

    @Test
    void fileSizeLimitsNeverApprovePartialResults() throws Exception {
        var empty = new ByteArrayInputStream(new byte[0]);
        assertThat(Scanners.inspect(tool("amsi", WINDOWS), empty, WindowsAmsi.MAX_BYTES + 1, "x").status()).isEqualTo(UNCHECKED);
        assertThat(Scanners.inspect(tool("clamav", LINUX), empty, Scanners.CLAM_MAX_BYTES + 1, "x").status()).isEqualTo(UNCHECKED);
    }

    @Test
    void clamscanRequiresPositiveCompletionAndHandlesLimits() {
        var clam = tool("clamav", LINUX);
        assertThat(status(clam, 0, "")).isEqualTo(UNCHECKED);
        assertThat(status(clam, 0, "stdin: OK\r\n")).isEqualTo(CLEAN);
        assertThat(status(clam, 0, "WARNING: skipped\nstdin: OK")).isEqualTo(UNCHECKED);
        assertThat(status(clam, 1, "stdin: Heuristics.Limits.Exceeded.MaxFiles FOUND")).isEqualTo(UNCHECKED);
        assertThat(status(clam, 1, "stdin: Heuristics.Encrypted.Zip FOUND")).isEqualTo(UNCHECKED);
        assertThat(status(clam, 1, "stdin: Test.Signature FOUND\nstdin: Heuristics.Encrypted.Zip FOUND"))
            .isEqualTo(INFECTED);
        assertThat(status(clam, 1, "stdin: Test.Detection FOUND")).isEqualTo(INFECTED);
        assertThat(status(clam, 2, "stdin: OK")).isEqualTo(UNCHECKED);
        assertThat(clam.verdict(new ScannerProcess.Report(0, "stdin: OK", true), FILE).status()).isEqualTo(UNCHECKED);
    }

    @Test
    void returnCodesAreSpecificToTheProduct() {
        for (OperatingSystem os : List.of(WINDOWS, MACOS, LINUX)) {
            var eset = tool("eset", os);
            assertThat(status(eset, 0, "name=\"sample.txt\", result=\"is OK\"")).isEqualTo(CLEAN);
            assertThat(status(eset, 1, "")).isEqualTo(INFECTED);
            assertThat(status(eset, 50, "")).isEqualTo(INFECTED);
            assertThat(status(eset, 10, "")).isEqualTo(UNCHECKED);
            assertThat(status(eset, 100, "")).isEqualTo(UNCHECKED);
            var avast = tool("avast", os);
            if (os != WINDOWS) assertThat(status(avast, 0, "sample.txt [OK]")).isEqualTo(CLEAN);
            assertThat(status(avast, 1, "")).isEqualTo(INFECTED);
            assertThat(status(avast, 2, "")).isEqualTo(UNCHECKED);
        }
        assertThat(status(tool("avast", LINUX), 0, "sample.txt [EXCLUDED]")).isEqualTo(UNCHECKED);
        assertThat(status(tool("avast", LINUX), 0, "other.txt [OK]")).isEqualTo(UNCHECKED);
        assertThat(status(tool("eset", WINDOWS), 0, "Command: sample.txt")).isEqualTo(UNCHECKED);
        var sophos = tool("sophos", LINUX);
        assertThat(status(sophos, 0, "")).isEqualTo(CLEAN);
        assertThat(status(sophos, 16, "")).isEqualTo(UNCHECKED);
        assertThat(status(sophos, 24, "")).isEqualTo(INFECTED);
        var withsecure = tool("withsecure", LINUX);
        assertThat(status(withsecure, 0, "")).isEqualTo(CLEAN);
        assertThat(status(withsecure, 1, "")).isEqualTo(UNCHECKED);
        assertThat(status(withsecure, 2, "")).isEqualTo(INFECTED);
        assertThat(withsecure.readsStdin()).isTrue();
        assertThat(withsecure.command(FILE).contains(FILE.toString())).isFalse();
    }

    @Test
    void windowsScansOnlyAcceptMatchingReports() throws IOException {
        var clam = tool("clamav", WINDOWS);
        assertThat(clam.readsStdin()).isFalse();
        assertThat(status(clam, 0, "C:\\scan\\sample.txt: OK")).isEqualTo(CLEAN);
        assertThat(status(clam, 0, "C:\\scan\\sample.txt: Empty file")).isEqualTo(UNCHECKED);
        var avast = tool("avast", WINDOWS);
        Path directory = Files.createTempDirectory("kortty-av-report-test");
        Path sample = directory.resolve("sample.txt");
        Path report = directory.resolve("report.txt");
        var success = new ScannerProcess.Report(0, "", false);
        try {
            assertThat(avast.verdict(success, sample).status()).isEqualTo(UNCHECKED);
            Files.writeString(report, "other.txt [OK]\nsample.txt [EXCLUDED]");
            assertThat(avast.verdict(success, sample).status()).isEqualTo(UNCHECKED);
            Files.writeString(report, "sample.txt [OK]");
            assertThat(avast.verdict(success, sample).status()).isEqualTo(CLEAN);
        } finally {
            Files.deleteIfExists(report);
            Files.deleteIfExists(directory);
        }
    }

    @Test
    void sophosWindowsBindsTheStructuredVerdictToTheTarget() {
        var tool = tool("sophos", WINDOWS);
        String report = """
            {"type":"user","targets":[%s],"summary":{"detections":0,"cleanFiles":1,
             "filesWithScanningErrors":0,"filesWithUnsupportedFormats":0,"inaccessibleFiles":0,
             "encryptedFiles":0,"corruptedFiles":0},"detections":[]}
            """.formatted(new Gson().toJson(FILE.toString()));
        assertThat(status(tool, 0, report)).isEqualTo(CLEAN);
        assertThat(status(tool, 0, report.replace("sample.txt", "other.txt"))).isEqualTo(UNCHECKED);
        assertThat(status(tool, 0, report.replace("encryptedFiles\":0", "encryptedFiles\":1"))).isEqualTo(UNCHECKED);
        assertThat(status(tool, 0, "{}")).isEqualTo(UNCHECKED);
        assertThat(status(tool, 3, "")).isEqualTo(INFECTED);
        assertThat(status(tool, 5, report.replace("detections\":0", "detections\":1"))).isEqualTo(INFECTED);
    }

    @Test
    void installerIsConstrainedToKnownPackageManagers() {
        var ubuntu = new PlatformProfile(LINUX, "amd64", "ubuntu", Set.of("debian"));
        assertThat(ClamAvSetup.linuxInstaller(ubuntu)).containsExactly("/usr/bin/pkexec", "/usr/bin/apt-get",
            "install", "-y", "clamav", "clamav-freshclam").inOrder();
        assertThat(ClamAvSetup.installer(new PlatformProfile(LINUX, "amd64", "ubuntu", Set.of(), true)).isEmpty()).isTrue();
        assertThat(ClamAvSetup.installer(new PlatformProfile(LINUX, "amd64", "unknown", Set.of())).isEmpty()).isTrue();
    }

    @Test
    void signatureDatabaseMustContainMainAndDaily() throws Exception {
        Path directory = Files.createTempDirectory("kortty-av-test");
        try {
            assertThat(ClamAvSetup.hasDatabase(directory)).isFalse();
            Files.createFile(directory.resolve("daily.cld"));
            assertThat(ClamAvSetup.hasDatabase(directory)).isFalse();
            Files.createFile(directory.resolve("main.cvd"));
            assertThat(ClamAvSetup.hasDatabase(directory)).isTrue();
        } finally {
            Files.deleteIfExists(directory.resolve("daily.cld"));
            Files.deleteIfExists(directory.resolve("main.cvd"));
            Files.deleteIfExists(directory);
        }
    }

    @Test
    void processUsesSeparateArgumentsAndBoundsOutputAndRuntime() throws Exception {
        var java = Path.of(System.getProperty("java.home"), "bin", "java" +
            (PlatformProfile.current().operatingSystem() == WINDOWS ? ".exe" : ""));
        var classes = Path.of(Probe.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        var cmd = List.of(java.toString(), "-cp", classes.toString(), Probe.class.getName(), "one ; $argument");
        var report = ScannerProcess.run(cmd, new ByteArrayInputStream(new byte[100]), Duration.ofSeconds(15));
        assertThat(report.exit()).isEqualTo(0);
        assertThat(report.truncated()).isTrue();
        assertThat(report.output().length()).isEqualTo(ScannerProcess.OUTPUT_LIMIT + 1);
        try {
            ScannerProcess.run(cmd, null, Duration.ofMillis(200));
            throw new AssertionError("Expected scanner timeout");
        } catch (InterruptedIOException expected) {
            assertThat(expected).hasMessageThat().contains("timed out");
        }
        try {
            ScannerProcess.run(List.of("untrusted"), null, Duration.ofSeconds(1));
            throw new AssertionError("Expected rejection of a relative path");
        } catch (IOException expected) {
            assertThat(expected).hasMessageThat().contains("absolute path");
        }
    }

    public static class Probe {
        public static void main(String[] args) throws Exception {
            if (System.in.readAllBytes().length == 0) Thread.sleep(10000);
            if (args.length != 1 || !"one ; $argument".equals(args[0])) System.exit(2);
            System.out.print("x".repeat(256 * 1024));
        }
    }

    private static ScannerTool tool(String id, OperatingSystem os) {
        return new ScannerTool(id, os, Path.of("unused").toAbsolutePath());
    }

    private static ScanResult.Status status(ScannerTool tool, int exit, String output) {
        return tool.verdict(new ScannerProcess.Report(exit, output, false), FILE).status();
    }
}
