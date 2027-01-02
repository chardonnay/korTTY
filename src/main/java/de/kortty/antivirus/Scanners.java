package de.kortty.antivirus;

import de.kortty.core.remote.edit.RemoteEditTempDirs;
import de.kortty.update.PlatformProfile;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/** Synchronous local scanner adapters. Call scan, test and setup operations on a worker thread. */
public final class Scanners {
    static final Duration TIMEOUT = Duration.ofMinutes(2);
    static final long CLAM_MAX_BYTES = 512L * 1024 * 1024;
    // Keep an SFTP batch from loading many copies of the antivirus engine into memory.
    private static final Semaphore SLOTS = new Semaphore(2, true);
    // Sophos Protection for Linux rejects overlapping on-demand scans.
    private static final Semaphore SOPHOS_LINUX = new Semaphore(1, true);

    private Scanners() {}

    /** Candidates, not a health check. No subprocesses, installations or network access. */
    public static List<String> available() {
        try {
            var os = PlatformProfile.current().operatingSystem();
            return ScannerTool.IDS.stream().filter(id -> ScannerTool.find(id, os) != null).toList();
        } catch (RuntimeException | LinkageError unavailable) {
            return List.of();
        }
    }

    public static ScanResult test(String id) {
        return scan(id, "korTTY scanner readiness check\n".getBytes(StandardCharsets.US_ASCII), "test.txt");
    }

    public static ScanResult scan(String id, byte[] bytes, String name) {
        if (bytes == null) return ScanResult.unchecked("Missing scan data");
        return run(id, bytes, null, name);
    }

    /** Callers must retain the scanned version (e.g. the private upload snapshot or download part). */
    public static ScanResult scan(String id, Path file) {
        if (file == null || file.getFileName() == null) return ScanResult.unchecked("Missing scan file");
        return scanFile(id, file, file.getFileName().toString());
    }

    static ScanResult scanFile(String id, Path file, String displayName) {
        return run(id, null, file, displayName);
    }

    private static ScanResult run(String id, byte[] bytes, Path file, String name) {
        try {
            ScannerTool tool = ScannerTool.find(id, PlatformProfile.current().operatingSystem());
            if (tool == null) return ScanResult.unchecked("Scanner unavailable");
            var slots = tool.id().equals("sophos") && tool.os() == de.kortty.update.OperatingSystem.LINUX
                ? SOPHOS_LINUX : SLOTS;
            if (!slots.tryAcquire(TIMEOUT.toSeconds(), TimeUnit.SECONDS)) {
                return ScanResult.unchecked("Scanner busy");
            }
            try {
                if (file == null) {
                    return inspect(tool, new ByteArrayInputStream(bytes), bytes.length, name);
                }
                BasicFileAttributes before = attributes(file);
                if (!before.isRegularFile()) return ScanResult.unchecked("Expected a regular file");
                try (InputStream input = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
                    ScanResult result = inspect(tool, input, before.size(), name);
                    if (result.status() != ScanResult.Status.CLEAN) return result;
                    BasicFileAttributes after = attributes(file);
                    if (!after.isRegularFile() || before.size() != after.size()
                            || !Objects.equals(before.fileKey(), after.fileKey())
                            || !before.lastModifiedTime().equals(after.lastModifiedTime())) {
                        return ScanResult.unchecked("File changed during scan");
                    }
                    return result;
                }
            } finally {
                slots.release();
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return ScanResult.unchecked("Scan cancelled");
        } catch (InterruptedIOException timeout) {
            return ScanResult.unchecked("Scan timed out");
        } catch (IOException | RuntimeException | LinkageError failure) {
            return ScanResult.unchecked("Scan failed (" + failure.getClass().getSimpleName() + ")");
        }
    }

    private static BasicFileAttributes attributes(Path file) throws IOException {
        return Files.readAttributes(file, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
    }

    static ScanResult inspect(ScannerTool tool, InputStream input, long size, String name)
            throws IOException, InterruptedException {
        String safeName = targetName(name);
        if (tool.id().equals("amsi")) {
            if (size > WindowsAmsi.MAX_BYTES) return ScanResult.unchecked("AMSI limit is 64 MiB");
            byte[] data = input.readNBytes((int) size + 1);
            if (data.length != size) return ScanResult.unchecked("File changed during scan");
            return WindowsAmsi.scan(tool.executable(), data, safeName);
        }
        if (tool.id().equals("clamav") && size > CLAM_MAX_BYTES) {
            return ScanResult.unchecked("ClamAV limit is 512 MiB");
        }
        // Even clamscan can spool stdin. Direct its scratch files to the same private,
        // crash-swept directory used for products that require a filename.
        Path dir = RemoteEditTempDirs.create(RemoteEditTempDirs.defaultRoot());
        try {
            if (!dir.getFileSystem().supportedFileAttributeViews().contains("posix")
                    && !dir.getFileSystem().supportedFileAttributeViews().contains("acl")) {
                return ScanResult.unchecked("Private scan directory unavailable");
            }
            Path target = dir.resolve(safeName);
            if (!tool.readsStdin() && Files.copy(input, target) != size) {
                return ScanResult.unchecked("File changed during scan");
            }
            var report = ScannerProcess.run(tool.command(target), tool.readsStdin() ? input : null, TIMEOUT);
            return tool.verdict(report, target);
        } finally {
            RemoteEditTempDirs.delete(dir);
        }
    }

    // Never pass terminal-supplied path components, wildcards or options to a scanner.
    static String targetName(String name) {
        int dot = name == null ? -1 : name.lastIndexOf('.');
        if (dot >= 0 && name.length() - dot <= 17 && name.substring(dot + 1).matches("[a-zA-Z0-9]+")) {
            return "sample" + name.substring(dot);
        }
        return "sample.bin";
    }

    /** Called only after the user has accepted installation and policy has authorized it. */
    public static String installClamAv() {
        return ClamAvSetup.configure(true);
    }

    public static String updateClamAv() {
        return ClamAvSetup.configure(false);
    }
}
