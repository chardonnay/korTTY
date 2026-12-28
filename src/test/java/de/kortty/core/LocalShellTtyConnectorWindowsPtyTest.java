package de.kortty.core;

import com.sithtermfx.core.TerminalDisplay;
import com.sithtermfx.core.TerminalOutputStream;
import com.sithtermfx.core.TtyBasedArrayDataStream;
import com.sithtermfx.core.emulator.SithEmulator;
import com.sithtermfx.core.model.SithTerminal;
import com.sithtermfx.core.model.StyleState;
import com.sithtermfx.core.model.TerminalTextBuffer;
import de.kortty.model.ConnectionProtocol;
import de.kortty.model.ServerConnection;
import org.testng.SkipException;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Array;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

import static com.google.common.truth.Truth.assertThat;
import static org.testng.Assert.fail;

/**
 * Live Windows check that local shells run under ConPTY, not pty4j's default winpty: the winpty
 * agent drives a hidden console window with window messages, which interfered with typing in
 * other applications while korTTY was running.
 */
class LocalShellTtyConnectorWindowsPtyTest {

    @Test(timeOut = 60_000)
    void cmdReportsNativeDirectoryAndResolvesSelectedFile() throws Exception {
        verifyDirectoryReport("cmd.exe", false, false);
    }

    @Test(timeOut = 60_000)
    void gitBashReportsNativeDirectoryAndResolvesSelectedFile() throws Exception {
        String gitBash = LocalShellTtyConnector.findWindowsGitBashCommand();
        if (gitBash == null) throw new SkipException("Git Bash is unavailable");
        verifyDirectoryReport(gitBash, true, false);
    }

    @Test(timeOut = 60_000)
    void gitBashDirectoryReportsCoexistWithShellIntegration() throws Exception {
        String gitBash = LocalShellTtyConnector.findWindowsGitBashCommand();
        if (gitBash == null) throw new SkipException("Git Bash is unavailable");
        verifyDirectoryReport(gitBash, true, true);
    }

    private static void verifyDirectoryReport(String shell, boolean bash, boolean integration) throws Exception {
        if (!LocalShellTtyConnector.isWindows()) throw new SkipException("Windows-only directory reports");
        Path root = Files.createTempDirectory("kortty cwd ");
        Path other = Files.createDirectory(root.resolve("another folder"));
        Path file = Files.writeString(other.resolve("selected.txt"), "selected file content");
        ServerConnection connection = new ServerConnection();
        connection.setProtocol(ConnectionProtocol.LOCAL_SHELL);
        connection.setLocalShellCommand(shell);
        connection.setLocalShellWorkingDirectory(root.toString());
        connection.setShellIntegrationAutoInject(integration);
        LocalShellTtyConnector connector = new LocalShellTtyConnector(connection);
        Path wrapperRoot = root.resolve("integration");
        connector.setShellIntegrationRoot(wrapperRoot);
        Thread reader = null;
        try {
            assertThat(connector.connect()).isTrue();
            reader = Thread.ofVirtual().start(() -> {
                char[] buffer = new char[2048];
                try {
                    while (connector.read(buffer, 0, buffer.length) >= 0) {}
                } catch (IOException ended) {
                    // Closing the connector ends the reader.
                }
            });
            awaitDirectory(connector, root);
            String target = other.toString().replace('\\', '/');
            connector.write((bash ? "cd \"" + target + "\"" : "cd /d \"" + other + "\"") + "\r");
            awaitDirectory(connector, other);
            String name = RemoteTextFileSelectionSupport.normalizeWindowsListingFileName(
                bash ? "selected.txt*" : "selected.txt");
            Path selected = RemoteTextFileSelectionSupport.resolveLocalFilePath(
                connector.refreshCurrentWorkingDirectory(), name, root.toString(), null);
            assertThat(Files.isSameFile(selected, file)).isTrue();
            assertThat(Files.readString(selected)).isEqualTo("selected file content");
            connector.write((bash ? "cd -" : "cd /d \"" + root + "\"") + "\r");
            awaitDirectory(connector, root);
        } finally {
            connector.close();
            if (reader != null) reader.join(5000);
            Files.deleteIfExists(file);
            Files.deleteIfExists(other);
            Files.deleteIfExists(wrapperRoot);
            Files.deleteIfExists(root);
        }
    }

    private static void awaitDirectory(LocalShellTtyConnector connector, Path expected) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        do {
            String reported = connector.getCurrentWorkingDirectory();
            // The Windows runner may give java.io.tmpdir an 8.3 alias (RUNNER~1);
            // Git Bash can report the long spelling of the very same directory.
            if (reported != null && Files.isSameFile(Path.of(reported), expected)) {
                return;
            }
            Thread.sleep(25);
        } while (System.nanoTime() < deadline);
        fail("Expected directory " + expected + ", got " + connector.getCurrentWorkingDirectory());
    }

    @DataProvider
    Object[][] shells() {
        // Each command echoes the unexpanded variable; only the shell's own output expands it.
        Object[][] consoleShells = new Object[][] {
            {"cmd.exe", "echo kortty-%NUMBER_OF_PROCESSORS%-ok"},
            {"powershell.exe -NoLogo -NoProfile", "Write-Output ('kortty-' + $env:NUMBER_OF_PROCESSORS + '-ok')"},
        };
        String gitBash = LocalShellTtyConnector.findWindowsGitBashPath();
        if (gitBash == null) {
            return consoleShells;
        }
        return new Object[][] {
            consoleShells[0], consoleShells[1],
            {"\"" + gitBash + "\" --noprofile --norc -i", "echo kortty-$((20+22))-ok"}
        };
    }

    @Test(dataProvider = "shells", timeOut = 60_000)
    void windowsLocalShellRunsUnderConPty(String shell, String echoCommand) throws Exception {
        if (!System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")) {
            throw new SkipException("ConPTY is Windows-only");
        }
        ServerConnection connection = new ServerConnection();
        connection.setProtocol(ConnectionProtocol.LOCAL_SHELL);
        connection.setLocalShellCommand(shell);
        LocalShellTtyConnector connector = new LocalShellTtyConnector(connection);
        try {
            if (!connector.connect()) {
                throw new SkipException("No pty available for a live local shell in this environment");
            }
        } catch (Exception e) {
            throw new SkipException("No pty available for a live local shell in this environment", e);
        }
        StyleState style = new StyleState();
        TerminalTextBuffer screen = new TerminalTextBuffer(80, 24, style);
        SithTerminal terminal = new SithTerminal(silentDisplay(), screen, style);
        terminal.setTerminalOutput(new TerminalOutputStream() {
            @Override
            public void sendBytes(byte[] bytes, boolean userInput) {
                try {
                    connector.write(bytes);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }

            @Override
            public void sendString(String text, boolean userInput) {
                sendBytes(text.getBytes(StandardCharsets.UTF_8), userInput);
            }
        });
        Thread reader = new Thread(() -> {
            SithEmulator emulator = new SithEmulator(new TtyBasedArrayDataStream(connector), terminal);
            try {
                while (emulator.hasNext()) {
                    emulator.next();
                }
            } catch (IOException ended) {
                // Closing the connector ends the terminal reader.
            }
        }, "test-windows-pty-reader");
        reader.setDaemon(true);
        reader.start();
        try {
            long shellPid = connector.getShellPid().orElseThrow();
            Optional<String> parent = ProcessHandle.of(shellPid)
                .flatMap(ProcessHandle::parent)
                .flatMap(handle -> handle.info().command());
            assertThat(parent.orElse("").toLowerCase(Locale.ROOT)).doesNotContain("winpty-agent");
            assertThat(ProcessHandle.current().descendants()
                .map(handle -> handle.info().command().orElse("").toLowerCase(Locale.ROOT))
                .noneMatch(command -> command.endsWith("winpty-agent.exe"))).isTrue();

            boolean bash = shell.contains("bash.exe");
            if (shell.startsWith("powershell.exe")) {
                // Drive a full input cycle even if ConPTY hasn't painted the first prompt.
                // The echoed command cannot match the expanded marker.
                connector.write("Write-Output ('kortty-' + 'ready')\r");
                awaitScreen(screen, text -> {
                    int marker = text.indexOf("kortty-ready");
                    return marker >= 0 && text.indexOf('>', marker) >= 0;
                }, "PowerShell readiness response and next prompt");
            } else {
                awaitScreen(screen, text -> bash
                    ? text.lines().anyMatch(line -> line.strip().matches("bash-[0-9.]+[$#]"))
                    : text.contains(">"), "shell prompt");
            }
            awaitBusy(connector, false);
            // Typed junk must be discarded by clearInputLineSequence(), or the command would not run.
            String junk = "korttyDiscardMe";
            connector.write(junk.getBytes(StandardCharsets.UTF_8));
            awaitScreen(screen, text -> text.contains(junk), "echoed input");
            connector.write(connector.clearInputLineSequence());
            awaitScreen(screen, text -> !text.contains(junk), "cleared input");
            connector.write((echoCommand + "\r").getBytes(StandardCharsets.UTF_8));
            String expected = bash ? "kortty-42-ok" : "kortty-" + System.getenv("NUMBER_OF_PROCESSORS") + "-ok";
            awaitScreen(screen, text -> text.contains(expected), "expanded command output");
            if (bash) {
                // Wait for a new prompt after the successful echo before starting a nested
                // Bash. The nested process confirms it is running before we inspect its tree.
                awaitScreen(screen, text -> {
                    int output = text.indexOf(expected);
                    return output >= 0 && text.indexOf("bash-", output + expected.length()) >= 0;
                }, "shell prompt after echo");
                awaitBusy(connector, false);
                connector.write("bash -c 'echo kortty-busy-$((20+22)); read -r answer'; echo kortty-idle-$((20+22))\r");
                awaitScreen(screen, text -> text.contains("kortty-busy-42"), "nested command running");
                awaitBusy(connector, true);
                connector.write("\r");
                awaitScreen(screen, text -> text.contains("kortty-idle-42"), "command finished");
                awaitBusy(connector, false);
                connector.write(new byte[] {12});
                awaitScreen(screen, text -> !text.contains("kortty-idle-42") && text.contains("bash-"), "Ctrl+L clear screen");
                connector.write(new byte[] {4});
                assertThat(connector.waitFor()).isEqualTo(0);
            }
        } finally {
            connector.close();
            reader.join(5_000);
        }
    }

    private static void awaitBusy(LocalShellTtyConnector connector, boolean expected) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(8);
        do {
            if (connector.hasRunningChildProcess() == expected) {
                return;
            }
            Thread.sleep(25);
        } while (System.nanoTime() < deadline);
        assertThat(connector.hasRunningChildProcess()).isEqualTo(expected);
    }

    private static void awaitScreen(TerminalTextBuffer buffer, Predicate<String> expected, String description)
            throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        String screen;
        do {
            buffer.lock();
            try {
                screen = buffer.getScreenLines();
            } finally {
                buffer.unlock();
            }
            if (expected.test(screen)) {
                return;
            }
            Thread.sleep(50);
        } while (System.nanoTime() < deadline);
        fail("Timed out waiting for " + description + ". Terminal screen:\n" + screen);
    }

    private static TerminalDisplay silentDisplay() {
        return (TerminalDisplay) Proxy.newProxyInstance(TerminalDisplay.class.getClassLoader(),
            new Class<?>[] {TerminalDisplay.class}, (proxy, method, args) -> {
                Class<?> type = method.getReturnType();
                if (type.isPrimitive() && type != void.class) {
                    return Array.get(Array.newInstance(type, 1), 0);
                }
                return type == String.class ? "" : null;
            });
    }
}
