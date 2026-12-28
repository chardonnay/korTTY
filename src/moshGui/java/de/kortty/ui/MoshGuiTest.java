package de.kortty.ui;

import de.kortty.KorTTYApplication;
import de.kortty.core.GlobalSettingsManager;
import de.kortty.model.ConnectionProtocol;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.testfx.api.FxRobot;

import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

public class MoshGuiTest {
    private FxRobot robot;

    public static class TestApplication extends KorTTYApplication {
        static final CountDownLatch started = new CountDownLatch(1);

        @Override
        public void start(Stage stage) {
            started.countDown();
            super.start(stage);
        }
    }

    @Test
    @Timeout(150)
    void sshBootstrapInterruptionRecoveryAndLogout() throws Exception {
        try {
            runSession();
        } catch (Exception | AssertionError failure) {
            try {
                captureTerminal();
            } catch (Exception diagnosticFailure) {
                failure.addSuppressed(diagnosticFailure);
            }
            throw failure;
        }
    }

    // Capture only the test terminal. The connection dialog contains the private key.
    private void captureTerminal() throws Exception {
        if (robot == null) {
            return;
        }
        var image = fx(() -> {
            var view = terminal();
            return view == null ? null : view.snapshot(null, null);
        });
        if (image != null) {
            ImageIO.write(SwingFXUtils.fromFXImage(image, null), "png",
                    Path.of(System.getenv("KORTTY_MOSH_FIXTURE"), "terminal.png").toFile());
        }
    }

    private void runSession() throws Exception {
        Path fixture = Path.of(System.getenv("KORTTY_MOSH_FIXTURE"));
        Path home = fixture.resolve("home");
        System.setProperty("user.home", home.toString());
        var settings = new GlobalSettingsManager(Files.createDirectories(home.resolve(".kortty")));
        settings.getSettings().setTemporarySshKeyEnabled(true);
        settings.getSettings().setUpdateChecksEnabled(false);
        settings.save();

        Thread.ofPlatform().daemon().start(() -> Application.launch(TestApplication.class));
        assertTrue(TestApplication.started.await(30, TimeUnit.SECONDS), "JavaFX startup");
        robot = new FxRobot();
        await("first launch", () -> robot.lookup(".password-field").queryAll().size() == 2);
        String password = UUID.randomUUID() + "Xt9!";
        robot.interact(() -> {
            for (var field : robot.lookup(".password-field").queryAllAs(PasswordField.class)) {
                field.setText(password);
            }
        });
        robot.push(KeyCode.ENTER);
        await("main menu", () -> robot.lookup(".menu-bar").tryQuery().isPresent());
        robot.push(KeyCode.CONTROL, KeyCode.K);
        await("Quick Connect", () -> robot.lookup("#quickConnect-hostField").tryQuery().isPresent());
        String key = Files.readString(fixture.resolve("client"));
        int port = Integer.parseInt(Files.readString(fixture.resolve("port")).trim());
        robot.interact(() -> {
            ComboBox<ConnectionProtocol> protocol = robot.lookup("#quickConnect-protocolCombo").queryComboBox();
            protocol.setValue(ConnectionProtocol.MOSH);
            robot.lookup("#quickConnect-hostField").queryTextInputControl().setText("127.0.0.1");
            Spinner<Integer> spinner = robot.lookup("#quickConnect-portSpinner").query();
            spinner.getValueFactory().setValue(port);
            robot.lookup("#quickConnect-usernameField").queryTextInputControl().setText(System.getProperty("user.name"));
            robot.lookup("#quickConnect-temporaryKeyAuthRadio").queryAs(RadioButton.class).fire();
            robot.lookup("#quickConnect-temporaryKeyArea").queryTextInputControl().setText(key);
        });
        robot.interact(() -> {
            Button connect = robot.lookup("#quickConnect-connectButton").queryButton();
            assertFalse(connect.isDisabled(), "Connect button");
            connect.fire();
        });
        await("dialog closed", () -> robot.lookup("#quickConnect-connectButton").tryQuery().isEmpty());
        String fingerprint = Files.readString(fixture.resolve("fingerprint")).trim();
        assertTrue(fingerprint.startsWith("SHA256:"));
        await("SSH host key confirmation", () -> {
            for (Window window : Window.getWindows()) {
                if (window.getScene().getRoot() instanceof DialogPane dialog
                        && dialog.getButtonTypes().contains(ButtonType.YES)
                        && dialog.getContentText() != null && dialog.getContentText().contains(fingerprint)) {
                    ((Button) dialog.lookupButton(ButtonType.YES)).fire();
                    return true;
                }
            }
            return false;
        });
        await("Mosh terminal", () -> terminal() != null && terminal().isConnected());
        TerminalView view = fx(this::terminal);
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

    private TerminalView terminal() {
        for (var pane : robot.lookup(".tab-pane").queryAllAs(TabPane.class)) {
            if (pane.getSelectionModel().getSelectedItem() instanceof TerminalTab tab) {
                return tab.getTerminalView();
            }
        }
        return null;
    }

    private boolean bannerVisible() {
        return robot.lookup("#terminal-disconnectedStatusBar").queryAs(Label.class).isVisible();
    }

    private static String screen(TerminalView view) {
        return view.getOrderedWidgets().getFirst().getTerminalTextBuffer().getScreenLines();
    }

    private static void signal(long pid, String signal) throws Exception {
        assertEquals(0, new ProcessBuilder("kill", "-" + signal, Long.toString(pid)).start().waitFor());
    }

    private static <T> T fx(Callable<T> action) throws Exception {
        var task = new FutureTask<>(action);
        Platform.runLater(task);
        return task.get(10, TimeUnit.SECONDS);
    }

    private static void await(String step, Callable<Boolean> condition) throws Exception {
        System.out.println("Waiting for " + step);
        long deadline = System.nanoTime() + Duration.ofSeconds(40).toNanos();
        while (System.nanoTime() < deadline) {
            if (fx(condition)) {
                return;
            }
            Thread.sleep(100);
        }
        fail("Timed out waiting for " + step);
    }
}
