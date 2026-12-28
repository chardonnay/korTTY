package de.kortty.ui;

import de.kortty.model.ConnectionProtocol;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

class MoshGuiTest extends ConnectionGuiTest {
    MoshGuiTest() {
        super(ConnectionProtocol.MOSH, System.getProperty("user.name"), true);
    }

    @Override
    void exerciseSession(TerminalView view) throws Exception {
        robot.interact(() -> view.sendInputLine("mark=$$; echo READY-$((19+23))-$PPID"));
        var ready = Pattern.compile("READY-42-(\\d+)");
        await("shell response", () -> ready.matcher(screen(view)).find());
        var match = ready.matcher(fx(() -> screen(view)));
        assertTrue(match.find());
        long pid = Long.parseLong(match.group(1));
        Path command = Path.of("/proc", Long.toString(pid), "comm");
        assertEquals("mosh-server", Files.readString(command).trim());

        // Freeze only this session. The client must notice missing UDP replies and recover.
        signal(pid, "STOP");
        try {
            await("interruption banner", () -> view.isMoshNetworkInterrupted() && bannerVisible());
        } finally {
            signal(pid, "CONT");
        }
        robot.interact(() -> view.sendInputLine("test \"$mark\" = \"$$\" && echo BACK-$((21*2))"));
        await("same shell after recovery", () -> !view.isMoshNetworkInterrupted()
                && !bannerVisible() && screen(view).contains("BACK-42"));
        robot.interact(() -> view.sendInputLine("exit"));
        await("remote logout", () -> !view.isConnected() && !Files.exists(command));
    }

    private static void signal(long pid, String signal) throws Exception {
        assertEquals(0, new ProcessBuilder("kill", "-" + signal, Long.toString(pid)).start().waitFor());
    }

}
