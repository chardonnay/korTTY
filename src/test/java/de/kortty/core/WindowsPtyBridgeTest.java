package de.kortty.core;

import com.pty4j.WinSize;
import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.WinNT;
import de.kortty.core.worker.SessionWorkerMain;
import org.testng.SkipException;
import org.testng.annotations.Test;
import org.testng.annotations.DataProvider;

import java.io.File;
import java.io.IOException;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static com.google.common.truth.Truth.assertThat;

class WindowsPtyBridgeTest {
    @DataProvider
    Object[][] endings() {
        return "1".equals(System.getenv("KORTTY_TEST_ELEVATED_PTY"))
            ? new Object[][] {{false, true}} : new Object[][] {{true, false}, {false, false}};
    }

    @Test(dataProvider = "endings", timeOut = 120_000)
    void privateWorkerTransportsShellInputOutputResizeAndExit(boolean closeTab, boolean elevate) throws Exception {
        if (!LocalShellTtyConnector.isWindows()) throw new SkipException("Windows-only");
        String bash = LocalShellTtyConnector.findWindowsGitBashPath();
        if (bash == null) throw new SkipException("Git Bash is unavailable");
        Path args = Files.createTempFile("kortty-pty-worker-", ".args");
        Path log = Files.createTempFile("kortty-pty-worker-", ".log");
        java.util.concurrent.atomic.AtomicReference<Process> startedProcess = new java.util.concurrent.atomic.AtomicReference<>();
        try {
            // Exercise the identical bridge and worker in this user's token without a UAC prompt.
            Files.writeString(args, "-cp\n" + WindowsLocalShellLauncher.quoteJavaArgumentFile(classPath())
                + "\n" + SessionWorkerMain.class.getName() + "\n");
            List<String> worker = List.of(Path.of(System.getProperty("java.home"), "bin", "java.exe").toString(),
                "@" + args);
            WindowsPtyBridge bridge = WindowsPtyBridge.start(worker, List.of(bash, "--noprofile", "--norc", "-i"),
                null, "xterm", "UTF-8", 80, 24, argv -> {
                    if (elevate) {
                        return WindowsLocalShellLauncher.startWorker(argv,
                            WindowsLocalShellLauncher.Identity.ADMINISTRATOR, null);
                    }
                    Process process = new ProcessBuilder(argv).redirectErrorStream(true)
                        .redirectOutput(log.toFile()).start();
                    startedProcess.set(process);
                    WinNT.HANDLE handle = Kernel32.INSTANCE.OpenProcess(0x00101001, false, (int) process.pid());
                    if (handle == null) {
                        process.destroyForcibly();
                        throw WindowsNamedPipe.failure("Open test worker");
                    }
                    return new WindowsLocalShellLauncher.NativeWorker(handle, process.pid());
                }, () -> false);
            try {
                StringBuilder received = new StringBuilder();
                Thread reader = Thread.ofPlatform().daemon().start(() -> {
                    try {
                        byte[] bytes = new byte[4096];
                        int count;
                        while ((count = bridge.getInputStream().read(bytes)) != -1) {
                            synchronized (received) {
                                received.append(new String(bytes, 0, count, StandardCharsets.UTF_8));
                            }
                        }
                    } catch (IOException ignored) { }
                });
                awaitOutput(received, "bash-");
                assertThat(bridge.gitBashRuntimePid()).isGreaterThan(0);
                awaitBusy(bridge, false);
                if (elevate) {
                    String whoami = Path.of(System.getenv("SystemRoot"), "System32", "whoami.exe")
                        .toString().replace('\\', '/');
                    String integrityCommand = "MSYS2_ARG_CONV_EXCL=\"*\" \"" + whoami
                        + "\" /groups /fo csv /nh | grep -o 'S-1-16-[0-9]*'\r";
                    bridge.getOutputStream().write(integrityCommand.getBytes(StandardCharsets.UTF_8));
                    awaitOutput(received, "S-1-16-12288"); // High integrity, regardless of Windows UI language.
                } else {
                    assertThat(bridge.username()).isEqualTo(System.getProperty("user.name"));
                }
                // Read the new size from a foreground command already waiting in Bash.
                // This exercises busy detection on the worker-owned shell and avoids
                // racing an input frame with ConPTY's asynchronous resize event. The
                // nested command waits for explicit input, even on a slow test runner.
                bridge.getOutputStream().write("bash -c 'echo bridge-$((20+22)); read -r answer; stty size'\r"
                    .getBytes(StandardCharsets.UTF_8));
                awaitOutput(received, "bridge-42");
                awaitBusy(bridge, true);
                bridge.setWinSize(new WinSize(97, 35));
                // Windows delivers the resize asynchronously. An empty line releases
                // the waiting command even if another newline is consumed by that event.
                bridge.getOutputStream().write(new byte[] {13, 13});
                awaitOutput(received, "35 97");
                awaitBusy(bridge, false);
                if (closeTab) {
                    bridge.destroy();
                } else {
                    bridge.getOutputStream().write(new byte[] {4});
                }
                assertThat(bridge.waitFor(8, TimeUnit.SECONDS)).isTrue();
                if (!closeTab) assertThat(bridge.exitValue()).isEqualTo(0);
                assertThat(ProcessHandle.of(bridge.pid()).map(ProcessHandle::isAlive).orElse(false)).isFalse();
                reader.join(2000);
            } finally {
                bridge.destroyForcibly();
            }
        } finally {
            Process process = startedProcess.get();
            if (process != null && process.isAlive()) {
                process.destroyForcibly();
                process.waitFor(5, TimeUnit.SECONDS);
            }
            Files.deleteIfExists(args);
            try {
                Files.deleteIfExists(log);
            } catch (IOException e) {
                log.toFile().deleteOnExit();
            }
        }
    }

    @Test
    void bothPipeEndsRejectUnexpectedProcessIdentities() throws IOException {
        if (!LocalShellTtyConnector.isWindows()) throw new SkipException("Windows-only");
        String name = "\\\\.\\pipe\\korTTY-test-" + java.util.UUID.randomUUID();
        long unexpectedPid = ProcessHandle.current().pid() + 1;
        try (WindowsNamedPipe server = WindowsNamedPipe.server(name + "-server")) {
            try {
                WindowsNamedPipe.client(name + "-server", unexpectedPid).close();
                org.testng.Assert.fail("Client accepted a mismatched server identity");
            } catch (IOException expected) {
                assertThat(expected.getMessage()).contains("identity mismatch");
            }
        }
        try (WindowsNamedPipe server = WindowsNamedPipe.server(name + "-client");
             WindowsNamedPipe client = WindowsNamedPipe.client(name + "-client", ProcessHandle.current().pid())) {
            try {
                server.awaitClient(unexpectedPid, () -> true);
                org.testng.Assert.fail("Server accepted a mismatched client identity");
            } catch (IOException expected) {
                assertThat(expected.getMessage()).contains("identity mismatch");
            }
        }
    }

    private static void awaitBusy(WindowsPtyBridge bridge, boolean expected) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(8);
        do {
            if (bridge.hasRunningChildProcess() == expected) {
                return;
            }
            Thread.sleep(25);
        } while (System.nanoTime() < deadline);
        assertThat(bridge.hasRunningChildProcess()).isEqualTo(expected);
    }

    private static void awaitOutput(StringBuilder received, String marker) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(8);
        do {
            synchronized (received) {
                if (received.indexOf(marker) >= 0) return;
            }
            Thread.sleep(25);
        } while (System.nanoTime() < deadline);
        synchronized (received) {
            assertThat(received.toString()).contains(marker);
        }
    }

    private static String classPath() throws Exception {
        LinkedHashSet<String> paths = new LinkedHashSet<>(List.of(System.getProperty("java.class.path").split(File.pathSeparator)));
        for (ClassLoader loader = WindowsPtyBridgeTest.class.getClassLoader(); loader != null; loader = loader.getParent()) {
            if (loader instanceof URLClassLoader urls) {
                for (var url : urls.getURLs()) {
                    if ("file".equals(url.getProtocol())) paths.add(Path.of(url.toURI()).toString());
                }
            }
        }
        return String.join(File.pathSeparator, paths);
    }

}
