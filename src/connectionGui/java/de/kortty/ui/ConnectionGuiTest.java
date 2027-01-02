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

import static org.junit.jupiter.api.Assertions.*;

public abstract class ConnectionGuiTest {
    final Path fixture = Path.of(System.getenv("KORTTY_GUI_FIXTURE"));
    final String username;
    private final ConnectionProtocol protocol;
    private final boolean useKey;
    FxRobot robot;

    ConnectionGuiTest(ConnectionProtocol protocol, String username, boolean useKey) {
        this.protocol = protocol;
        this.username = username;
        this.useKey = useKey;
    }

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
    void connectInterruptRecoverAndLogout() throws Exception {
        try {
            runSession();
        } catch (Exception | AssertionError failure) {
            try {
                captureSession();
            } catch (Exception diagnosticFailure) {
                failure.addSuppressed(diagnosticFailure);
            }
            throw failure;
        }
    }

    // Capture only the test session tab. The connection dialog contains the private key.
    private void captureSession() throws Exception {
        if (robot == null) {
            return;
        }
        var image = fx(() -> {
            for (var pane : robot.lookup(".tab-pane").queryAllAs(TabPane.class)) {
                Tab tab = pane.getSelectionModel().getSelectedItem();
                if (tab instanceof SFTPManagerTab || tab instanceof TerminalTab) {
                    return tab.getContent().snapshot(null, null);
                }
            }
            return null;
        });
        if (image != null) {
            ImageIO.write(SwingFXUtils.fromFXImage(image, null), "png",
                    fixture.resolve(getClass().getSimpleName() + ".png").toFile());
        }
    }

    private void runSession() throws Exception {
        Path home = fixture.resolve(getClass().getSimpleName());
        System.setProperty("user.home", home.toString());
        var settings = new GlobalSettingsManager(Files.createDirectories(home.resolve(".kortty")));
        settings.getSettings().setTemporarySshKeyEnabled(useKey);
        settings.getSettings().setAutoReconnectEnabled(false);
        settings.getSettings().setUpdateChecksEnabled(false);
        // Exercise both the returning user and the first-launch opt-out.
        settings.getSettings().getAntivirus().setPromptDismissed(useKey);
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
        if (!useKey) {
            // TestFX can still target the password window while the owned alert is showing.
            // Inspect the live windows, as for the host key confirmation below.
            await("optional scanner setup", () -> {
                for (Window window : Window.getWindows()) {
                    if (window.getScene().getRoot() instanceof DialogPane dialog
                            && dialog.lookup("#antivirus-keep-disabled") instanceof Button keepDisabled) {
                        keepDisabled.fire();
                        return true;
                    }
                }
                return false;
            });
            await("scanner setup dismissed", () -> KorTTYApplication.getInstance()
                .getGlobalSettingsManager().getSettings().getAntivirus().isPromptDismissed());
        }
        await("main menu", () -> robot.lookup(".menu-bar").tryQuery().isPresent());
        robot.push(KeyCode.CONTROL, KeyCode.K);
        await("Quick Connect", () -> robot.lookup("#quickConnect-hostField").tryQuery().isPresent());
        String credential = Files.readString(fixture.resolve(useKey ? "client" : "password"));
        int port = Integer.parseInt(Files.readString(fixture.resolve("port")).trim());
        robot.interact(() -> {
            ComboBox<ConnectionProtocol> protocols = robot.lookup("#quickConnect-protocolCombo").queryComboBox();
            protocols.setValue(protocol);
            robot.lookup("#quickConnect-hostField").queryTextInputControl().setText("127.0.0.1");
            Spinner<Integer> spinner = robot.lookup("#quickConnect-portSpinner").query();
            spinner.getValueFactory().setValue(port);
            robot.lookup("#quickConnect-usernameField").queryTextInputControl().setText(username);
            if (useKey) {
                robot.lookup("#quickConnect-temporaryKeyAuthRadio").queryAs(RadioButton.class).fire();
                robot.lookup("#quickConnect-temporaryKeyArea").queryTextInputControl().setText(credential);
            } else {
                robot.lookup("#quickConnect-passwordAuthRadio").queryAs(RadioButton.class).fire();
                robot.lookup("#quickConnect-passwordField").queryTextInputControl().setText(credential);
            }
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
        await(protocol + " terminal", () -> terminal() != null && terminal().isConnected());
        TerminalView view = fx(this::terminal);
        exerciseSession(view);
    }

    abstract void exerciseSession(TerminalView view) throws Exception;

    TerminalView terminal() {
        for (var pane : robot.lookup(".tab-pane").queryAllAs(TabPane.class)) {
            if (pane.getSelectionModel().getSelectedItem() instanceof TerminalTab tab) {
                return tab.getTerminalView();
            }
        }
        return null;
    }

    void dropTransport() throws Exception {
        // Drop the transport without sending an SSH exit status. Leave the listener up.
        String container = Files.readString(fixture.resolve("container")).trim();
        var drop = new ProcessBuilder("/usr/bin/docker", "exec", container, "pkill", "-KILL",
                "-u", username, "-x", "sshd").start();
        assertEquals(0, drop.waitFor(), "Terminate the session's sshd child");
    }

    boolean bannerVisible() {
        return robot.lookup("#terminal-disconnectedStatusBar").queryAs(Label.class).isVisible();
    }

    static String screen(TerminalView view) {
        return view.getOrderedWidgets().getFirst().getTerminalTextBuffer().getScreenLines();
    }

    static <T> T fx(Callable<T> action) throws Exception {
        var task = new FutureTask<>(action);
        Platform.runLater(task);
        return task.get(10, TimeUnit.SECONDS);
    }

    static void await(String step, Callable<Boolean> condition) throws Exception {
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
