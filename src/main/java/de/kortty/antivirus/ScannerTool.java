package de.kortty.antivirus;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.jna.platform.win32.Shell32Util;
import com.sun.jna.platform.win32.ShlObj;
import de.kortty.update.OperatingSystem;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static de.kortty.update.OperatingSystem.*;

/** One synchronous, single-target protocol per product. Never look up a scanner on the shell PATH. */
record ScannerTool(String id, OperatingSystem os, Path executable) {
    static final List<String> IDS = List.of("amsi", "clamav", "eset", "sophos", "avast", "withsecure");

    static ScannerTool find(String id, OperatingSystem os) {
        if (id == null || !IDS.contains(id)) return null;
        try {
            Path binary = switch (os) {
                case WINDOWS -> windows(id);
                case MACOS -> switch (id) {
                    case "clamav" -> first("/opt/homebrew/bin/clamscan", "/usr/local/bin/clamscan",
                        "/opt/local/bin/clamscan", "/usr/local/clamav/bin/clamscan");
                    case "eset" -> first("/Applications/ESET Endpoint Security.app/Contents/MacOS/odscan",
                        "/Applications/ESET Endpoint Antivirus.app/Contents/MacOS/odscan");
                    case "avast" -> first("/Applications/Avast.app/Contents/Backend/utils/scan");
                    default -> null;
                };
                case LINUX -> switch (id) {
                    case "clamav" -> first("/usr/bin/clamscan", "/usr/local/bin/clamscan",
                        "/usr/local/clamav/bin/clamscan");
                    case "eset" -> first("/opt/eset/eea/bin/odscan", "/opt/eset/efs/bin/odscan");
                    case "sophos" -> first("/opt/sophos-spl/plugins/av/bin/avscanner");
                    // 'scan' is not a unique program name. Require the Avast service installation too.
                    case "avast" -> Files.isDirectory(Path.of("/etc/avast"))
                        || Files.isDirectory(Path.of("/var/lib/avast")) ? first("/usr/bin/scan") : null;
                    case "withsecure" -> first("/opt/f-secure/linuxsecurity/bin/fsanalyze");
                    default -> null;
                };
                default -> null;
            };
            return binary == null ? null : new ScannerTool(id, os, binary);
        } catch (RuntimeException | LinkageError unavailable) {
            return null;
        }
    }

    private static Path windows(String id) {
        if ("amsi".equals(id)) return WindowsAmsi.library();
        String programFiles = Shell32Util.getFolderPath(ShlObj.CSIDL_PROGRAM_FILES);
        return switch (id) {
            case "clamav" -> first(programFiles + "/ClamAV/clamscan.exe");
            case "eset" -> first(programFiles + "/ESET/ESET Security/ecls.exe",
                programFiles + "/ESET/ESET Endpoint Antivirus/ecls.exe",
                programFiles + "/ESET/ESET Endpoint Security/ecls.exe");
            case "sophos" -> first(programFiles + "/Sophos/Endpoint Defense/SophosInterceptXCLI.exe");
            case "avast" -> first(programFiles + "/AVAST Software/Avast/ashCmd.exe");
            default -> null;
        };
    }

    static Path first(String... candidates) {
        for (String candidate : candidates) {
            Path path = Path.of(candidate);
            if (path.isAbsolute() && Files.isRegularFile(path) && Files.isExecutable(path)) return path;
        }
        return null;
    }

    boolean readsStdin() {
        // Avoid CRT text-mode stdin on Windows (CRLF and embedded Ctrl+Z).
        return (id.equals("clamav") && os != WINDOWS) || id.equals("withsecure");
    }

    List<String> command(Path target) {
        String tool = executable.toString();
        String file = target.toString();
        return switch (id) {
            case "clamav" -> {
                var args = new ArrayList<>(List.of(tool, "--no-summary", "--stdout",
                    "--tempdir=" + target.getParent(), "--max-filesize=512M", "--max-scansize=1024M",
                    "--alert-exceeds-max=yes", "--alert-encrypted=yes", "--fail-if-cvd-older-than=7"));
                Path database = ClamAvSetup.privateDatabase(os);
                if (ClamAvSetup.usePrivateDatabase(database)) {
                    args.add("--official-db-only=yes");
                    args.add("--database=" + database);
                }
                args.add(readsStdin() ? "-" : file);
                yield args;
            }
            case "eset" -> os == WINDOWS
                ? List.of(tool, "/clean-mode=none", "/no-quarantine", "/log-all", file)
                : List.of(tool, "--scan", "--readonly", "--ignore-exclusions", file);
            case "sophos" -> os == WINDOWS
                ? List.of(tool, "scan", "--noui", "--json", "--expand_archives", file)
                : List.of(tool, file, "--scan-archives", "--detect-puas");
            case "avast" -> os == WINDOWS
                // * includes clean files in the report. Deliberately omit ~ (skipped files).
                ? List.of(tool, file, "/_", "/a", "/c", "/p=4", "/r=*" + target.resolveSibling("report.txt"))
                : List.of(tool, "-a", "-f", "-u", file);
            case "withsecure" -> List.of(tool, "--malware=none", "--pua=none", "--suspected=none",
                "--scan-archives=yes", "--detect-max-nested=yes", "--detect-encrypted-archives=yes",
                "--ignore-exclude-paths");
            default -> throw new IllegalStateException("Unknown scanner protocol");
        };
    }

    ScanResult verdict(ScannerProcess.Report report, Path target) {
        int code = report.exit();
        String output = report.output();
        if (id.equals("sophos") && os == WINDOWS) return sophosWindows(report, target);
        boolean found = switch (id) {
            case "eset" -> code == 1 || code == 50;
            case "sophos" -> code == 24;
            case "avast", "clamav" -> code == 1;
            case "withsecure" -> code == 2;
            default -> false;
        };
        if (found) {
            if (id.equals("clamav") && !report.truncated() && output.lines().anyMatch(line -> line.endsWith(" FOUND"))
                    && output.lines().filter(line -> line.endsWith(" FOUND")).allMatch(line ->
                        line.contains(": Heuristics.Limits.Exceeded") || line.contains(": Heuristics.Encrypted"))) {
                return ScanResult.unchecked("ClamAV could not inspect the full content");
            }
            return ScanResult.infected();
        }
        if (code != 0 || report.truncated()) {
            return ScanResult.unchecked("Incomplete " + id + " scan (exit " + code + ")");
        }
        // The CLIs below can skip files without returning an error. Verify the per-file response.
        String file = target.getFileName().toString();
        boolean complete = switch (id) {
            case "clamav" -> output.lines().anyMatch(line -> readsStdin() ? line.equals("stdin: OK")
                    : line.endsWith("\\" + file + ": OK") || line.endsWith("/" + file + ": OK"))
                && !output.contains("ERROR") && !output.contains("WARNING:");
            case "avast" -> os == WINDOWS ? avastReport(target) : output.lines().anyMatch(
                line -> line.contains(file) && line.contains("[OK]"))
                && !output.contains("[ERROR]") && !output.contains("[EXCLUDED]");
            case "eset" -> os != WINDOWS || output.lines().anyMatch(line ->
                line.contains(file + "\", result=\"is OK\"") || line.contains(file + "\", result=\"OK\""));
            case "sophos", "withsecure" -> true;
            default -> false;
        };
        return complete ? ScanResult.clean() : ScanResult.unchecked("No complete single-file verdict");
    }

    private static boolean avastReport(Path target) {
        Path report = target.resolveSibling("report.txt");
        if (!Files.isRegularFile(report, LinkOption.NOFOLLOW_LINKS)) return false;
        try (InputStream input = Files.newInputStream(report, LinkOption.NOFOLLOW_LINKS)) {
            byte[] data = input.readNBytes(ScannerProcess.OUTPUT_LIMIT + 1);
            if (data.length > ScannerProcess.OUTPUT_LIMIT) return false;
            var encoding = data.length >= 2 && data[0] == (byte) 0xff && data[1] == (byte) 0xfe
                ? StandardCharsets.UTF_16LE : StandardCharsets.UTF_8;
            return new String(data, encoding).lines().anyMatch(line ->
                line.contains(target.getFileName().toString()) && line.matches(".*\\bOK\\b.*"));
        } catch (IOException unavailable) {
            return false;
        }
    }

    // Intercept X can report an error code higher than 3 *alongside* a detection.
    private static ScanResult sophosWindows(ScannerProcess.Report report, Path target) {
        if (report.exit() == 3) return ScanResult.infected();
        try {
            JsonObject json = JsonParser.parseString(report.output()).getAsJsonObject();
            JsonObject counts = json.getAsJsonObject("summary");
            if (counts.get("detections").getAsInt() > 0 || !json.getAsJsonArray("detections").isEmpty()) {
                return ScanResult.infected();
            }
            var targets = json.getAsJsonArray("targets");
            if (report.exit() == 0 && !report.truncated() && "user".equals(json.get("type").getAsString())
                    && targets.size() == 1 && target.equals(Path.of(targets.get(0).getAsString()))
                    && counts.get("cleanFiles").getAsInt() > 0
                    && Set.of("detections", "filesWithScanningErrors", "filesWithUnsupportedFormats",
                        "inaccessibleFiles", "encryptedFiles", "corruptedFiles").stream()
                        .allMatch(key -> counts.get(key).getAsInt() == 0)) {
                return ScanResult.clean();
            }
        } catch (RuntimeException invalidReport) {
            // Unrecognized, incomplete or localized output must never authorize the transfer.
        }
        return ScanResult.unchecked("Incomplete Sophos scan (exit " + report.exit() + ")");
    }
}
