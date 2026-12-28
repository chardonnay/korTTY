package de.kortty.ui;

import de.kortty.model.ConnectionProtocol;

import java.nio.file.Files;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

class SshPasswordGuiTest extends SshGuiTest {
    SshPasswordGuiTest() {
        super("testpassword", false);
    }
}

class SshKeyGuiTest extends SshGuiTest {
    SshKeyGuiTest() {
        super("testkey", true);
    }
}

abstract class SshGuiTest extends ConnectionGuiTest {
    SshGuiTest(String username, boolean useKey) {
        super(ConnectionProtocol.SSH_TCP, username, useKey);
    }

    @Override
    void exerciseSession(TerminalView view) throws Exception {
        robot.interact(() -> view.sendInputLine("mark=19; echo READY-$(id -un)-$((mark+23))-$$"));
        var ready = Pattern.compile("READY-" + username + "-42-(\\d+)");
        await("interactive SSH shell", () -> ready.matcher(screen(view)).find());
        robot.interact(() -> view.sendInputLine("test -t 0 && echo PTY-$((mark*2))"));
        await("second command on the same PTY", () -> screen(view).contains("PTY-38"));

        // Drop the transport without sending an SSH exit status. Leave the listener up.
        String container = Files.readString(fixture.resolve("container")).trim();
        var drop = new ProcessBuilder("docker", "exec", container, "pkill", "-KILL",
                "-u", username, "-x", "sshd").start();
        assertEquals(0, drop.waitFor(), "Terminate the session's sshd child");
        await("unexpected SSH disconnect", () -> !view.isConnected() && bannerVisible());
        robot.doubleClickOn("#terminal-disconnectedStatusBar");
        await("SSH reconnect", () -> view.isConnected() && !bannerVisible());
        robot.interact(() -> view.sendInputLine("test -z \"$mark\" && echo NEW-$(id -un)-$((7*6))"));
        await("fresh shell", () -> screen(view).contains("NEW-" + username + "-42"));
        robot.interact(() -> view.sendInputLine("exit"));
        await("clean SSH logout", () -> !view.isConnected() && terminal() != view);
    }
}
