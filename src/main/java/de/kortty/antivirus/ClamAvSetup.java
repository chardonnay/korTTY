package de.kortty.antivirus;

import com.sun.jna.platform.win32.Shell32Util;
import com.sun.jna.platform.win32.ShlObj;
import de.kortty.core.remote.edit.RemoteEditTempDirs;
import de.kortty.update.OperatingSystem;
import de.kortty.update.PlatformProfile;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static de.kortty.update.OperatingSystem.*;

/** Provision through the platform package manager. Neither korTTY nor the scanner runs elevated. */
final class ClamAvSetup {
    private static final Duration SETUP_TIMEOUT = Duration.ofMinutes(10);
    private static volatile boolean systemUpdater;

    private ClamAvSetup() {}

    static synchronized String configure(boolean install) {
        try {
            PlatformProfile profile = PlatformProfile.current();
            OperatingSystem os = profile.operatingSystem();
            ScannerTool tool = ScannerTool.find("clamav", os);
            if (tool == null && install) {
                if (profile.flatpak()) return "ClamAV installation on the Flatpak host is unavailable";
                List<String> command = installer(profile);
                if (command.isEmpty()) return "No supported ClamAV package manager found";
                int code = ScannerProcess.run(command, null, SETUP_TIMEOUT).exit();
                if (code != 0) return "ClamAV installation cancelled or failed (exit " + code + ")";
                tool = ScannerTool.find("clamav", os);
            }
            if (tool == null) return "ClamAV scanner not found";
            Path database = privateDatabase(os);
            systemUpdater = serviceActive(os);
            if (systemUpdater) {
                // A just-installed service may still be fetching its first databases.
                long deadline = System.nanoTime() + (install ? TimeUnit.MINUTES.toNanos(2) : 0L);
                do {
                    if (Scanners.test("clamav").status() == ScanResult.Status.CLEAN) return null;
                    if (System.nanoTime() >= deadline) return "FreshClam service has no usable signatures yet";
                    Thread.sleep(5000);
                } while (true);
            }
            Path updater = tool.executable().resolveSibling(os == WINDOWS ? "freshclam.exe" : "freshclam");
            if (!Files.isRegularFile(updater) || !Files.isExecutable(updater)) return "FreshClam not found";
            Files.createDirectories(database);
            if (!Files.isDirectory(database, LinkOption.NOFOLLOW_LINKS)) return "Invalid ClamAV database directory";
            Path work = RemoteEditTempDirs.create(RemoteEditTempDirs.defaultRoot());
            try {
                // Never alter system configuration or start another daemon. FreshClam verifies
                // the signed databases itself and maintains its own retry/backoff state.
                Path config = Files.writeString(work.resolve("freshclam.conf"), "DatabaseMirror database.clamav.net\n");
                int code = ScannerProcess.run(List.of(updater.toString(), "--config-file=" + config,
                    "--datadir=" + database), null, SETUP_TIMEOUT).exit();
                if (code != 0) return "FreshClam update failed (exit " + code + ")";
            } finally {
                RemoteEditTempDirs.delete(work);
            }
            if (!hasDatabase(database)) return "FreshClam did not install the signature databases";
            ScanResult test = Scanners.test("clamav");
            return test.status() == ScanResult.Status.CLEAN ? null : "ClamAV test failed: " + test.detail();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return "ClamAV setup cancelled";
        } catch (InterruptedIOException timeout) {
            return "ClamAV setup timed out";
        } catch (IOException | RuntimeException | LinkageError failure) {
            return "ClamAV setup failed (" + failure.getClass().getSimpleName() + ")";
        }
    }

    static List<String> installer(PlatformProfile profile) {
        if (profile.flatpak()) return List.of();
        return switch (profile.operatingSystem()) {
            case WINDOWS -> {
                Path winget = Path.of(Shell32Util.getFolderPath(ShlObj.CSIDL_LOCAL_APPDATA),
                    "Microsoft", "WindowsApps", "winget.exe");
                // WindowsApps is user-writable. Require the system's app execution alias
                // rather than invoking a regular executable or symlink dropped in its place.
                try {
                    var alias = Files.readAttributes(winget, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
                    if (!alias.isOther() || alias.isSymbolicLink() || alias.size() != 0) yield List.of();
                } catch (IOException missing) {
                    yield List.of();
                }
                yield List.of(winget.toString(), "install", "--id", "Cisco.ClamAV", "--exact",
                    "--source", "winget", "--disable-interactivity");
            }
            case MACOS -> {
                Path brew = ScannerTool.first("/opt/homebrew/bin/brew", "/usr/local/bin/brew");
                yield brew == null ? List.of() : List.of(brew.toString(), "install", "clamav");
            }
            case LINUX -> linuxInstaller(profile);
            default -> List.of();
        };
    }

    static List<String> linuxInstaller(PlatformProfile profile) {
        if (profile.flatpak()) return List.of();
        // pkexec uses the desktop authentication agent. No password is passed through korTTY.
        String pkexec = "/usr/bin/pkexec";
        if (profile.linuxMatches("debian", "ubuntu")) {
            return List.of(pkexec, "/usr/bin/apt-get", "install", "-y", "clamav", "clamav-freshclam");
        }
        if (profile.linuxMatches("fedora", "rhel", "centos")) {
            return List.of(pkexec, "/usr/bin/dnf", "install", "-y", "clamav", "clamav-freshclam");
        }
        if (profile.linuxMatches("arch")) {
            return List.of(pkexec, "/usr/bin/pacman", "-S", "--needed", "--noconfirm", "clamav");
        }
        if (profile.linuxMatches("suse", "opensuse", "opensuse-tumbleweed", "opensuse-leap")) {
            return List.of(pkexec, "/usr/bin/zypper", "--non-interactive", "install", "clamav");
        }
        return List.of();
    }

    static Path privateDatabase(OperatingSystem os) {
        String home = System.getProperty("user.home");
        Path cache = switch (os) {
            case WINDOWS -> Path.of(Shell32Util.getFolderPath(ShlObj.CSIDL_LOCAL_APPDATA));
            case MACOS -> Path.of(home, "Library", "Caches");
            default -> Path.of(home, ".cache");
        };
        return cache.resolve("korTTY").resolve("clamav");
    }

    static boolean hasDatabase(Path dir) {
        return hasData(dir, "daily") && hasData(dir, "main");
    }

    static boolean usePrivateDatabase(Path dir) {
        return !systemUpdater && hasDatabase(dir);
    }

    private static boolean hasData(Path dir, String base) {
        return Files.isRegularFile(dir.resolve(base + ".cvd"), LinkOption.NOFOLLOW_LINKS)
            || Files.isRegularFile(dir.resolve(base + ".cld"), LinkOption.NOFOLLOW_LINKS);
    }

    private static boolean serviceActive(OperatingSystem os) throws InterruptedException {
        if (os == LINUX && Files.isExecutable(Path.of("/usr/bin/systemctl"))) {
            try {
                if (ScannerProcess.run(List.of("/usr/bin/systemctl", "is-active", "--quiet",
                    "clamav-freshclam.service", "freshclam.service"), null, Duration.ofSeconds(5)).exit() == 0) {
                    return true;
                }
            } catch (IOException unavailable) {
                // Not every distribution runs systemd.
            }
        }
        try (var processes = ProcessHandle.allProcesses()) {
            return processes.anyMatch(p -> p.info().command().map(command -> {
                String name = Path.of(command).getFileName().toString();
                return name.equalsIgnoreCase("freshclam") || name.equalsIgnoreCase("freshclam.exe");
            }).orElse(false));
        }
    }
}
