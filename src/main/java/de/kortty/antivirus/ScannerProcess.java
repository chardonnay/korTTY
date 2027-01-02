package de.kortty.antivirus;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** No shell, no prompts, bounded diagnostics. Keep draining even when the report exceeds the cap. */
final class ScannerProcess {
    static final int OUTPUT_LIMIT = 128 * 1024;
    record Report(int exit, String output, boolean truncated) {}

    private ScannerProcess() {}

    static Report run(List<String> command, InputStream input, Duration timeout)
            throws IOException, InterruptedException {
        if (!Path.of(command.getFirst()).isAbsolute()) {
            throw new IOException("Scanner must have an absolute path");
        }
        ProcessBuilder builder = new ProcessBuilder(command).redirectErrorStream(true);
        // Avoid resolving DLLs or relative configuration files in a user's current project.
        builder.directory(Path.of(command.getFirst()).getParent().toFile());
        builder.environment().put("LC_ALL", "C");
        Process process = builder.start();
        long deadline = System.nanoTime() + timeout.toNanos();
        FutureTask<byte[]> reader = new FutureTask<>(() -> {
            try (InputStream stdout = process.getInputStream()) {
                return capture(stdout);
            }
        });
        FutureTask<Void> writer = new FutureTask<>(() -> {
            try (OutputStream stdin = process.getOutputStream()) {
                if (input != null) {
                    input.transferTo(stdin);
                }
            }
            return null;
        });
        try {
            Thread.startVirtualThread(reader);
            Thread.startVirtualThread(writer);
            if (!process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                throw new TimeoutException();
            }
            byte[] bytes = reader.get(deadline - System.nanoTime(), TimeUnit.NANOSECONDS);
            // A scanner may stop reading on detection. Don't discard a positive verdict
            // because the remaining bytes could no longer be sent.
            if (process.exitValue() == 0) {
                writer.get(deadline - System.nanoTime(), TimeUnit.NANOSECONDS);
            }
            return new Report(process.exitValue(), new String(bytes, StandardCharsets.UTF_8),
                bytes.length > OUTPUT_LIMIT);
        } catch (TimeoutException e) {
            throw new java.io.InterruptedIOException("Scanner timed out");
        } catch (ExecutionException e) {
            throw new IOException("Scanner communication failed", e);
        } finally {
            if (process.isAlive()) {
                process.descendants().forEach(ProcessHandle::destroyForcibly);
                process.destroyForcibly();
            }
            writer.cancel(true);
            reader.cancel(true);
        }
    }

    static byte[] capture(InputStream stream) throws IOException {
        ByteArrayOutputStream retained = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int n;
        while ((n = stream.read(buffer)) != -1) {
            retained.write(buffer, 0, Math.min(n, OUTPUT_LIMIT + 1 - retained.size()));
        }
        return retained.toByteArray();
    }
}
