package de.kortty.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Logical MSYS process ancestry, which survives the native Windows fork/exec replacement. */
final class WindowsGitBashProcessTree {
    private static final Pattern PROCESS_ROW = Pattern.compile(
        "^\\s*(?:([A-Za-z?])\\s+)?(\\d+)\\s+(\\d+)\\s+\\d+\\s+(\\d+)\\s+.*$");

    private WindowsGitBashProcessTree() {
    }

    static boolean hasChild(Path bashRuntime, long windowsPid) {
        return !childPids(bashRuntime, windowsPid).isEmpty();
    }

    static List<Long> childPids(Path bashRuntime, long windowsPid) {
        Path ps = bashRuntime.resolveSibling("ps.exe");
        if (!Files.isRegularFile(ps)) {
            return List.of();
        }
        Process process;
        try {
            process = new ProcessBuilder(ps.toString(), "-el").redirectErrorStream(true).start();
        } catch (IOException | SecurityException e) {
            return List.of();
        }

        CompletableFuture<List<Long>> result = new CompletableFuture<>();
        Thread.ofVirtual().start(() -> {
            try (var reader = process.inputReader(StandardCharsets.UTF_8)) {
                result.complete(childPids(reader.lines().toList(), windowsPid));
            } catch (IOException | RuntimeException e) {
                result.complete(List.of());
            }
        });
        try {
            if (!process.waitFor(750, TimeUnit.MILLISECONDS) || process.exitValue() != 0) {
                return List.of();
            }
            return result.get(250, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return List.of();
        } catch (ExecutionException | TimeoutException e) {
            return List.of();
        } finally {
            if (process.isAlive()) {
                process.destroyForcibly();
            }
        }
    }

    static List<Long> childPids(List<String> rows, long windowsPid) {
        record ProcessRow(long pid, long parentPid, long winPid, boolean zombie) {}
        List<ProcessRow> processes = new ArrayList<>();
        long shellPid = -1;
        for (String line : rows) {
            Matcher match = PROCESS_ROW.matcher(line);
            if (!match.matches()) continue;
            ProcessRow process = new ProcessRow(Long.parseLong(match.group(2)), Long.parseLong(match.group(3)),
                Long.parseLong(match.group(4)), "Z".equalsIgnoreCase(match.group(1)) || line.contains("<defunct>"));
            processes.add(process);
            if (!process.zombie() && process.winPid() == windowsPid) shellPid = process.pid();
        }
        if (shellPid < 0) return List.of();
        long parent = shellPid;
        return processes.stream()
            .filter(process -> process.parentPid() == parent && !process.zombie() && process.winPid() > 0)
            .map(ProcessRow::winPid)
            .toList();
    }
}
