package de.kortty.ui;

import de.kortty.model.ConnectionProtocol;
import de.kortty.ui.sftp.SftpFileItem;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.stage.Window;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class SftpPasswordGuiTest extends SftpGuiTest {
    SftpPasswordGuiTest() {
        super("testpassword", false);
    }
}

class SftpKeyGuiTest extends SftpGuiTest {
    SftpKeyGuiTest() {
        super("testkey", true);
    }
}

abstract class SftpGuiTest extends ConnectionGuiTest {
    private static final String FILE = "binary sample.dat";
    private static final String REMOTE = "#sftp-remoteTable";
    private static final String LOCAL = "#sftp-localTable";

    SftpGuiTest(String username, boolean useKey) {
        super(ConnectionProtocol.SSH_TCP, username, useKey);
    }

    @Override
    void exerciseSession(TerminalView view) throws Exception {
        Path home = Path.of(System.getProperty("user.home"));
        Path source = Files.createDirectory(home.resolve("source"));
        Path download = Files.createDirectory(home.resolve("download"));
        byte[] bytes = new byte[262_147];
        new Random(42).nextBytes(bytes);
        Files.write(source.resolve(FILE), bytes);
        String remoteHome = "/home/" + username;

        TerminalTab shell = fx(() -> selected(TerminalTab.class));
        robot.push(KeyCode.CONTROL, KeyCode.SHIFT, KeyCode.U);
        await("SFTP manager", () -> selected(SFTPManagerTab.class) != null
                && !button("newFolderRemote").isDisabled());
        SFTPManagerTab manager = fx(() -> selected(SFTPManagerTab.class));
        assertTrue(fx(manager::isBorrowed));
        navigate("remote", remoteHome);
        navigate("local", source.toString());
        await("local source", () -> contains(LOCAL, FILE));

        // The folder and delete actions open modal dialogs on the JavaFX thread.
        Platform.runLater(() -> button("newFolderRemote").fire());
        confirm("incoming");
        await("created folder", () -> contains(REMOTE, "incoming"));
        selectEntry(REMOTE, "incoming");
        robot.push(KeyCode.F2);
        confirm("roundtrip");
        await("renamed folder", () -> contains(REMOTE, "roundtrip") && !contains(REMOTE, "incoming"));
        navigate("remote", remoteHome + "/roundtrip");
        selectEntry(LOCAL, FILE);
        fire("upload");
        await("uploaded file", () -> contains(REMOTE, FILE));

        dropTransport();
        await("SFTP disconnect", () -> button("reconnect").isVisible()
                && button("upload").isDisabled() && button("download").isDisabled());
        robot.interact(() -> shell.getTabPane().getSelectionModel().select(shell));
        await("SSH disconnect", () -> !view.isConnected() && bannerVisible());
        robot.doubleClickOn("#terminal-disconnectedStatusBar");
        await("SSH reconnect", () -> view.isConnected() && !bannerVisible());
        robot.interact(() -> manager.getTabPane().getSelectionModel().select(manager));
        fire("reconnect");
        await("SFTP reconnect", () -> !button("reconnect").isVisible()
                && !button("newFolderRemote").isDisabled());

        navigate("local", download.toString());
        navigate("remote", remoteHome + "/roundtrip");
        await("remote file after reconnect", () -> contains(REMOTE, FILE));
        selectEntry(REMOTE, FILE);
        fire("download");
        await("download complete", () -> Files.isRegularFile(download.resolve(FILE)));
        assertArrayEquals(bytes, Files.readAllBytes(download.resolve(FILE)));

        navigate("remote", remoteHome);
        await("folder in parent", () -> contains(REMOTE, "roundtrip"));
        selectEntry(REMOTE, "roundtrip");
        Platform.runLater(() -> button("deleteRemote").fire());
        confirm(null);
        await("recursive folder deletion", () -> !contains(REMOTE, "roundtrip"));
        robot.push(KeyCode.CONTROL, KeyCode.W);
        await("SFTP closed without closing SSH", () -> terminal() == view && view.isConnected());
        robot.interact(() -> view.sendInputLine("exit"));
        await("SSH logout", () -> !view.isConnected() && terminal() != view);
    }

    private <T extends Tab> T selected(Class<T> type) {
        for (var pane : robot.lookup(".tab-pane").queryAllAs(TabPane.class)) {
            var tab = pane.getSelectionModel().getSelectedItem();
            if (type.isInstance(tab)) {
                return type.cast(tab);
            }
        }
        return null;
    }

    private Button button(String name) {
        return robot.lookup("#sftp-" + name + "Button").queryButton();
    }

    private void fire(String name) {
        robot.interact(() -> {
            Button action = button(name);
            assertFalse(action.isDisabled(), name);
            action.fire();
        });
    }

    private void navigate(String side, String path) throws Exception {
        TextField field = fx(() -> robot.lookup("#sftp-" + side + "PathField").queryAs(TextField.class));
        robot.interact(() -> {
            // Only a completed listing writes the canonical path back without the slash.
            field.setText(path + "/");
            field.fireEvent(new ActionEvent());
        });
        await(side + " directory " + path, () -> field.getText().equals(path));
    }

    private TableView<SftpFileItem> table(String selector) {
        return robot.lookup(selector).query();
    }

    private boolean contains(String selector, String name) {
        return table(selector).getItems().stream().anyMatch(item -> name.equals(item.getName()));
    }

    private void selectEntry(String selector, String name) {
        robot.interact(() -> {
            var table = table(selector);
            var entry = table.getItems().stream().filter(item -> name.equals(item.getName())).findFirst().orElseThrow();
            table.getSelectionModel().clearSelection();
            table.getSelectionModel().select(entry);
            table.requestFocus();
        });
    }

    private void confirm(String name) throws Exception {
        await(name == null ? "delete confirmation" : "folder name dialog", () -> {
            for (Window window : Window.getWindows()) {
                if (window.getScene().getRoot() instanceof DialogPane dialog
                        && dialog.getButtonTypes().contains(ButtonType.OK)) {
                    if (name != null) {
                        ((TextField) dialog.lookup(".text-field")).setText(name);
                    }
                    ((Button) dialog.lookupButton(ButtonType.OK)).fire();
                    return true;
                }
            }
            return false;
        });
    }
}
