package de.kortty.core;

import com.pty4j.PtyProcess;
import com.pty4j.PtyProcessBuilder;
import com.pty4j.WinSize;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * A PTY owned by a separate Windows process. The ordinary connector still owns its
 * tab, byte streams, resize events, and lifecycle; only the PTY is in another token.
 */
public final class WindowsPtyBridge extends PtyProcess {
    private static final int INPUT = 1;
    private static final int RESIZE = 2;
    private static final int QUERY_BUSY = 3;
    private static final int MAX_CHUNK = 65536;
    private static final int VERSION = 3;

    @FunctionalInterface
    interface WorkerStarter {
        WindowsLocalShellLauncher.NativeWorker start(List<String> argv) throws IOException;
    }

    private final WindowsNamedPipe commands;
    private final WindowsNamedPipe data;
    private final WindowsNamedPipe status;
    private final DataInputStream statusIn;
    private boolean statusAvailable = true;
    private final WindowsLocalShellLauncher.NativeWorker worker;
    private final DataOutputStream commandOut;
    private final DataInputStream terminalIn;
    private final long shellPid;
    private final long gitBashRuntimePid;
    private final String username;
    private final String startDirectory;
    private volatile WinSize size;

    private WindowsPtyBridge(WindowsNamedPipe commands, WindowsNamedPipe data, WindowsNamedPipe status,
                             WindowsLocalShellLauncher.NativeWorker worker, DataOutputStream commandOut,
                             DataInputStream terminalIn, long shellPid, long gitBashRuntimePid,
                             String username, String startDirectory,
                             WinSize size) {
        this.commands = commands;
        this.data = data;
        this.status = status;
        this.statusIn = new DataInputStream(status.input());
        this.worker = worker;
        this.commandOut = commandOut;
        this.terminalIn = terminalIn;
        this.shellPid = shellPid;
        this.gitBashRuntimePid = gitBashRuntimePid;
        this.username = username;
        this.startDirectory = startDirectory;
        this.size = size;
    }

    static WindowsPtyBridge start(List<String> workerCommand, List<String> shellCommand, String directory,
                                  String term, String encoding, int columns, int rows,
                                  WorkerStarter starter, java.util.function.BooleanSupplier cancelled) throws IOException {
        String name = "\\\\.\\pipe\\korTTY-pty-" + UUID.randomUUID();
        WindowsNamedPipe commands = WindowsNamedPipe.server(name + "-input");
        WindowsNamedPipe data = null;
        WindowsNamedPipe status = null;
        WindowsLocalShellLauncher.NativeWorker worker = null;
        boolean ready = false;
        try {
            data = WindowsNamedPipe.server(name + "-output");
            status = WindowsNamedPipe.server(name + "-status");
            List<String> argv = new ArrayList<>(workerCommand);
            argv.addAll(List.of("--local-pty", name, Long.toString(ProcessHandle.current().pid())));
            if (cancelled.getAsBoolean()) throw new IOException("Terminal launch cancelled");
            worker = starter.start(argv);
            WindowsLocalShellLauncher.NativeWorker started = worker;
            commands.awaitClient(worker.pid(), () -> started.alive() && !cancelled.getAsBoolean());
            data.awaitClient(worker.pid(), () -> started.alive() && !cancelled.getAsBoolean());
            status.awaitClient(worker.pid(), () -> started.alive() && !cancelled.getAsBoolean());
            if (cancelled.getAsBoolean()) throw new IOException("Terminal launch cancelled");
            DataOutputStream out = new DataOutputStream(commands.output());
            DataInputStream in = new DataInputStream(data.input());
            out.writeInt(VERSION);
            out.writeInt(shellCommand.size());
            for (String token : shellCommand) out.writeUTF(token);
            out.writeUTF(directory == null ? "" : directory);
            out.writeUTF(term);
            out.writeUTF(encoding);
            out.writeInt(columns);
            out.writeInt(rows);
            out.flush();
            data.setReadDeadline(System.nanoTime() + TimeUnit.SECONDS.toNanos(20));
            if (!in.readBoolean()) throw new IOException(in.readUTF());
            long pid = in.readLong();
            long gitBashRuntimePid = in.readLong();
            String username = in.readUTF();
            String start = in.readUTF();
            data.setReadDeadline(Long.MAX_VALUE);
            WindowsPtyBridge bridge = new WindowsPtyBridge(commands, data, status, worker, out, in, pid,
                gitBashRuntimePid, username, start, new WinSize(columns, rows));
            ready = true;
            return bridge;
        } finally {
            if (!ready) {
                commands.close();
                if (data != null) data.close();
                if (status != null) status.close();
                if (worker != null) {
                    // Let the broken control pipe end the child shell before forcing the worker.
                    java.util.concurrent.CompletableFuture.delayedExecutor(2, TimeUnit.SECONDS)
                        .execute(worker::terminate);
                }
            }
        }
    }

    /** Entry point of the packaged session worker, before its SSH bootstrap. */
    public static int runWorker(String[] args) {
        if (args.length != 3 || !LocalShellTtyConnector.isWindows()) return 1;
        try (WindowsNamedPipe commands = WindowsNamedPipe.client(args[1] + "-input", Long.parseLong(args[2]));
             WindowsNamedPipe data = WindowsNamedPipe.client(args[1] + "-output", Long.parseLong(args[2]));
             WindowsNamedPipe status = WindowsNamedPipe.client(args[1] + "-status", Long.parseLong(args[2]))) {
            commands.setReadDeadline(System.nanoTime() + TimeUnit.SECONDS.toNanos(20));
            DataInputStream in = new DataInputStream(commands.input());
            DataOutputStream out = new DataOutputStream(data.output());
            DataOutputStream statusOut = new DataOutputStream(status.output());
            PtyProcess shell;
            String directory;
            try {
                if (in.readInt() != VERSION) throw new IOException("Unsupported terminal worker protocol");
                int count = in.readInt();
                if (count < 1 || count > 1024) throw new IOException("Invalid terminal command");
                List<String> argv = new ArrayList<>(count);
                for (int i = 0; i < count; i++) argv.add(in.readUTF());
                String requestedDirectory = in.readUTF();
                String term = in.readUTF();
                Charset charset = Charset.forName(in.readUTF());
                int columns = in.readInt();
                int rows = in.readInt();
                if (columns <= 0 || rows <= 0) throw new IOException("Invalid terminal size");
                directory = effectiveDirectory(requestedDirectory);
                var environment = LocalShellTtyConnector.shellEnvironment(System.getenv(), term, charset);
                LocalShellTtyConnector.configureWindowsDirectoryReport(argv, environment);
                PtyProcessBuilder builder = new PtyProcessBuilder(argv.toArray(String[]::new))
                    .setEnvironment(environment)
                    .setDirectory(directory).setInitialColumns(columns).setInitialRows(rows)
                    .setConsole(false).setUseWinConPty(true);
                shell = builder.start();
            } catch (Exception e) {
                out.writeBoolean(false);
                // Never echo the configured command or any of its arguments.
                out.writeUTF("Could not start the Windows terminal (" + e.getClass().getSimpleName() + ")");
                out.flush();
                return 1;
            }
            try {
                long gitBashRuntimePid = LocalShellTtyConnector.findGitBashRuntimePid(shell.pid());
                out.writeBoolean(true);
                out.writeLong(shell.pid());
                out.writeLong(gitBashRuntimePid);
                out.writeUTF(System.getProperty("user.name", ""));
                out.writeUTF(directory);
                out.flush();
                commands.setReadDeadline(Long.MAX_VALUE);
                Thread control = Thread.ofPlatform().daemon().name("Local terminal input").start(() -> {
                    try {
                        long lastResize = 0;
                        while (shell.isAlive()) {
                            int type = in.readUnsignedByte();
                            if (type == INPUT) {
                                int length = in.readInt();
                                if (length < 0 || length > MAX_CHUNK) throw new IOException("Invalid input frame");
                                byte[] bytes = in.readNBytes(length);
                                if (bytes.length != length) throw new IOException("Incomplete input frame");
                                // ConPTY propagates the size change asynchronously to the console
                                // application. Give it time to process that event before sending text.
                                if (lastResize != 0) {
                                    long remaining = lastResize + TimeUnit.MILLISECONDS.toNanos(100) - System.nanoTime();
                                    if (remaining > 0) TimeUnit.NANOSECONDS.sleep(remaining);
                                    lastResize = 0;
                                }
                                shell.getOutputStream().write(bytes);
                                shell.getOutputStream().flush();
                            } else if (type == RESIZE) {
                                shell.setWinSize(new WinSize(in.readInt(), in.readInt()));
                                lastResize = System.nanoTime();
                            } else if (type == QUERY_BUSY) {
                                // A credential-changing worker can inspect its own MSYS process
                                // table even if the unprivileged application cannot.
                                boolean busy = busyFromProcessTree(shell.pid(), gitBashRuntimePid);
                                try {
                                    statusOut.writeBoolean(busy);
                                    statusOut.flush();
                                } catch (IOException ignored) {
                                    // Losing the status channel must not close the terminal.
                                }
                            } else {
                                throw new IOException("Invalid terminal command frame");
                            }
                        }
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    } catch (IOException | RuntimeException e) {
                        // Closing the parent tab or the app closes the pipe. End the shell.
                    } finally {
                        if (shell.isAlive()) shell.destroyForcibly();
                    }
                });
                Thread output = Thread.ofPlatform().daemon().name("Local terminal output").start(() -> {
                    try {
                        shell.getInputStream().transferTo(out);
                    } catch (IOException e) {
                        if (shell.isAlive()) shell.destroyForcibly();
                    }
                });
                int code = shell.waitFor();
                output.join(2000);
                control.interrupt();
                return code;
            } finally {
                if (shell.isAlive()) {
                    shell.destroyForcibly();
                    shell.waitFor(2, TimeUnit.SECONDS);
                }
            }
        } catch (Exception e) {
            return 1;
        }
    }

    private static String effectiveDirectory(String requested) {
        if (!requested.isBlank() && Files.isDirectory(Path.of(requested))) {
            return Path.of(requested).toAbsolutePath().toString();
        }
        String home = System.getProperty("user.home");
        if (home != null && Files.isDirectory(Path.of(home))) return home;
        return System.getProperty("user.dir");
    }

    long gitBashRuntimePid() { return gitBashRuntimePid; }
    String username() { return username; }

    boolean hasRunningChildProcess() {
        synchronized (commandOut) {
            if (isAlive() && statusAvailable) {
                try {
                    status.setReadDeadline(System.nanoTime() + TimeUnit.SECONDS.toNanos(2));
                    commandOut.writeByte(QUERY_BUSY);
                    commandOut.flush();
                    return statusIn.readBoolean();
                } catch (IOException e) {
                    // Do not reuse a status channel with a potentially delayed reply.
                    statusAvailable = false;
                    status.close();
                }
            }
        }
        return busyFromProcessTree(shellPid, gitBashRuntimePid);
    }

    private static boolean busyFromProcessTree(long pid, long runtimePid) {
        try {
            return ProcessHandle.of(pid)
                .map(process -> LocalShellTtyConnector.hasRunningShellChild(process, runtimePid))
                .orElse(false);
        } catch (UnsupportedOperationException | SecurityException e) {
            return false;
        }
    }
    String startDirectory() { return startDirectory; }

    @Override public long pid() { return shellPid; }
    @Override public boolean isAlive() { return worker.alive(); }

    @Override
    public InputStream getInputStream() { return terminalIn; }

    @Override
    public InputStream getErrorStream() { return InputStream.nullInputStream(); }

    @Override
    public OutputStream getOutputStream() {
        return new OutputStream() {
            @Override
            public void write(int value) throws IOException {
                write(new byte[] {(byte) value}, 0, 1);
            }

            @Override
            public void write(byte[] bytes, int offset, int length) throws IOException {
                synchronized (commandOut) {
                    int end = offset + length;
                    while (offset < end) {
                        int count = Math.min(end - offset, MAX_CHUNK);
                        commandOut.writeByte(INPUT);
                        commandOut.writeInt(count);
                        commandOut.write(bytes, offset, count);
                        offset += count;
                    }
                    commandOut.flush();
                }
            }
        };
    }

    @Override
    public void setWinSize(WinSize newSize) {
        synchronized (commandOut) {
            try {
                commandOut.writeByte(RESIZE);
                commandOut.writeInt(newSize.getColumns());
                commandOut.writeInt(newSize.getRows());
                commandOut.flush();
                size = newSize;
            } catch (IOException ignored) {
                // A resize can race with tab closure.
            }
        }
    }

    @Override public WinSize getWinSize() { return size; }

    @Override
    public int waitFor() throws InterruptedException {
        try {
            return worker.exit().get();
        } catch (ExecutionException e) {
            return 1;
        }
    }

    @Override
    public boolean waitFor(long timeout, TimeUnit unit) throws InterruptedException {
        try {
            worker.exit().get(timeout, unit);
            return true;
        } catch (TimeoutException e) {
            return false;
        } catch (ExecutionException e) {
            return true;
        }
    }

    @Override
    public int exitValue() {
        if (isAlive()) throw new IllegalThreadStateException("Terminal is running");
        return worker.exit().join();
    }

    @Override
    public void destroy() {
        commands.close();
        data.close();
        status.close();
    }

    @Override
    public Process destroyForcibly() {
        destroy();
        worker.terminate();
        return this;
    }
}
