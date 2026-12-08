package de.kortty.ui;

import de.kortty.enterprise.EnterpriseClient;
import de.kortty.enterprise.EnterpriseClient.*;
import de.kortty.enterprise.ManagedProfiles;
import de.kortty.model.*;

import javafx.application.Platform;
import javafx.beans.property.*;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;

import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

final class EnterpriseWorkspace {
    private static final EnterpriseClient client = new EnterpriseClient();
    private static final ScheduledExecutorService io =
            Executors.newSingleThreadScheduledExecutor(
                    r -> {
                        Thread t = new Thread(r, "korTTY enterprise sync");
                        t.setDaemon(true);
                        return t;
                    });
    private static final ObjectProperty<Bundle> snapshot = new SimpleObjectProperty<>();
    private static final StringProperty error = new SimpleStringProperty("");
    private static boolean started;

    static boolean configured() {
        return Files.isRegularFile(EnterpriseClient.CONFIG) || ManagedProfiles.configured();
    }

    static synchronized void start() {
        if (!started && configured()) {
            started = true;
            io.scheduleWithFixedDelay(EnterpriseWorkspace::fetch, 0, 30, TimeUnit.SECONDS);
        }
    }

    private static void fetch() {
        try {
            var b = client.sync();
            Platform.runLater(
                    () -> {
                        refreshAiProfiles();
                        error.set("");
                        snapshot.set(b);
                    });
        } catch (Exception e) {
            ManagedProfiles.connectionFailed();
            if (e instanceof java.nio.file.AccessDeniedException) client.clearAi();
            Platform.runLater(
                    () -> {
                        refreshAiProfiles();
                        snapshot.set(null);
                        error.set(
                                I18n.get("enterprise.unavailable")
                                        + " ("
                                        + e.getClass().getSimpleName()
                                        + ")");
                    });
        }
    }

    private static void refreshAiProfiles() {
        var app = de.kortty.KorTTYApplication.getInstance();
        if (app != null && app.getGlobalSettingsManager() != null) {
            de.kortty.policy.PolicyClamp.refreshEnterpriseAiProfiles(app.getGlobalSettingsManager().getSettings());
        }
    }

    private static String profileStatus() {
        String state = ManagedProfiles.status();
        return state.isEmpty() ? "" : I18n.get("enterprise.profile." + state);
    }

    private static List<Item> messages(boolean menu) {
        var b = snapshot.get();
        return b == null
                ? List.of()
                : b.messages().stream()
                        .filter(
                                i ->
                                        !i.values()
                                                .get("channel")
                                                .equals(
                                                        menu
                                                                ? "sign-in-sign-out-window"
                                                                : "menu-bar"))
                        .toList();
    }

    private static void show(List<Item> notices) {
        if (notices.isEmpty()) return;
        var a = new Alert(Alert.AlertType.WARNING);
        a.setTitle(I18n.get("enterprise.notices"));
        a.setHeaderText(I18n.get("enterprise.notices"));
        var text =
                new TextArea(
                        String.join(
                                "\n\n",
                                notices.stream()
                                        .map(i -> i.name() + "\n" + i.values().get("body"))
                                        .toList()));
        text.setEditable(false);
        text.setWrapText(true);
        a.getDialogPane().setContent(text);
        a.showAndWait();
    }

    private static boolean signingOut;

    static void signOut() {
        if (!signingOut) {
            signingOut = true;
            show(messages(false));
        }
    }

    static void passwordNotice(VBox form) {
        if (!configured()) return;
        // This endpoint returns only notices explicitly approved for display before unlocking.
        io.execute(
                () -> {
                    try {
                        var rows =
                                client.publicNotices().stream()
                                        .filter(r -> !"menu-bar".equals(r.values().get("channel")))
                                        .toList();
                        if (!rows.isEmpty())
                            Platform.runLater(
                                    () -> {
                                        var link = new Hyperlink("⚠ " + rows.getFirst().name());
                                        link.setMaxWidth(290);
                                        link.setOnAction(e -> show(rows));
                                        form.getChildren().add(link);
                                        if (form.getScene() != null)
                                            form.getScene().getWindow().sizeToScene();
                                    });
                    } catch (Exception ignored) {
                        /* An unavailable server must not prevent local sign-in. */
                    }
                });
    }

    static Menu noticesMenu() {
        start();
        var menu = new Menu("⚠ " + I18n.get("enterprise.notices"));
        menu.setVisible(false);
        Runnable update =
                () -> {
                    menu.getItems().clear();
                    for (var item : messages(true)) {
                        var action = new MenuItem(item.name());
                        action.setOnAction(e -> show(List.of(item)));
                        menu.getItems().add(action);
                    }
                    menu.setVisible(!menu.getItems().isEmpty());
                };
        var listener = (javafx.beans.InvalidationListener) o -> update.run();
        snapshot.addListener(new javafx.beans.WeakInvalidationListener(listener));
        menu.getProperties().put("noticesListener", listener);
        update.run();
        return menu;
    }

    static Tab pane(Consumer<ServerConnection> connect, Consumer<ServerConnection> sftp) {
        start();
        var tab = new Tab("Enterprise");
        tab.setClosable(false);
        var list = new ListView<Item>();
        var find = new TextField();
        find.setPromptText(I18n.get("enterprise.search"));
        var status = new Label();
        var refresh = new Button(I18n.get("enterprise.refresh"));
        var open = new Button(I18n.get("quickConnect.connect"));
        var edit = new Button(I18n.get("connectionManager.edit"));
        open.disableProperty().bind(list.getSelectionModel().selectedItemProperty().isNull());
        list.getSelectionModel()
                .selectedItemProperty()
                .addListener(
                        (o, a, r) ->
                                edit.setDisable(
                                        r == null || "read".equals(r.values().get("rights"))));
        edit.setDisable(true);
        Runnable update =
                () -> {
                    var b = snapshot.get();
                    var previous = list.getSelectionModel().getSelectedItem();
                    var q = find.getText().toLowerCase(Locale.ROOT);
                    list.getItems()
                            .setAll(
                                    b == null
                                            ? List.of()
                                            : b.connections().stream()
                                                    .filter(
                                                            i ->
                                                                    (i.name()
                                                                                    + " "
                                                                                    + i.values()
                                                                                            .get(
                                                                                                    "host"))
                                                                            .toLowerCase(
                                                                                    Locale.ROOT)
                                                                            .contains(q))
                                                    .toList());
                    if (previous != null)
                        list.getItems().stream()
                                .filter(i -> i.id().equals(previous.id()))
                                .findFirst()
                                .ifPresent(list.getSelectionModel()::select);
                    status.setText(
                            !configured()
                                    ? I18n.get("enterprise.setup") + " " + EnterpriseClient.CONFIG
                                    : String.join(
                                            " · ",
                                            List.of(error.get(), profileStatus()).stream()
                                                    .filter(v -> !v.isBlank())
                                                    .toList()));
                };
        var listener = (javafx.beans.InvalidationListener) o -> update.run();
        snapshot.addListener(new javafx.beans.WeakInvalidationListener(listener));
        error.addListener(new javafx.beans.WeakInvalidationListener(listener));
        tab.getProperties().put("listener", listener);
        find.textProperty().addListener(listener);
        update.run();
        refresh.setOnAction(
                e -> {
                    if (configured()) {
                        start();
                        io.execute(EnterpriseWorkspace::fetch);
                    } else update.run();
                });
        open.setOnAction(
                e -> {
                    var i = list.getSelectionModel().getSelectedItem();
                    if (i == null || snapshot.get() == null) return;
                    var c = new ServerConnection();
                    c.setId("enterprise-" + i.id());
                    c.setName(i.name());
                    c.setHost(i.values().get("host"));
                    c.setPort(Integer.parseInt(i.values().get("port")));
                    c.setUsername(snapshot.get().login());
                    String protocol = i.values().get("protocol");
                    c.setProtocol(
                            "telnet".equals(protocol)
                                    ? ConnectionProtocol.TELNET
                                    : ConnectionProtocol.SSH_TCP);
                    if (!"telnet".equals(protocol)) {
                        String auth = i.values().get("auth");
                        if ("ssh-key".equals(auth)) {
                            var chooser = new javafx.stage.FileChooser();
                            chooser.setTitle(I18n.get("enterprise.key"));
                            var key = chooser.showOpenDialog(list.getScene().getWindow());
                            if (key == null) return;
                            c.setAuthMethod(AuthMethod.PUBLIC_KEY);
                            c.setPrivateKeyPath(key.getAbsolutePath());
                        } else if (!"password-reference".equals(auth)) {
                            new Alert(
                                            Alert.AlertType.WARNING,
                                            I18n.get("enterprise.authUnavailable") + " " + auth)
                                    .showAndWait();
                            return;
                        }
                    }
                    if ("sftp".equals(protocol)) sftp.accept(c);
                    else connect.accept(c);
                });
        list.setOnMouseClicked(
                e -> {
                    if (e.getClickCount() == 2 && !open.isDisabled()) open.fire();
                });
        edit.setOnAction(
                e -> {
                    var i = list.getSelectionModel().getSelectedItem();
                    if (i == null) return;
                    var dialog = new Dialog<ButtonType>();
                    dialog.initOwner(list.getScene().getWindow());
                    dialog.setTitle(I18n.get("connectionManager.edit"));
                    var name = new TextField(i.name());
                    var host = new TextField(i.values().get("host"));
                    var port =
                            new Spinner<Integer>(
                                    1, 65535, Integer.parseInt(i.values().get("port")));
                    port.setEditable(true);
                    var fields =
                            new VBox(
                                    6,
                                    new Label(I18n.get("enterprise.name")),
                                    name,
                                    new Label("Host"),
                                    host,
                                    new Label("Port"),
                                    port);
                    dialog.getDialogPane().setContent(fields);
                    dialog.getDialogPane()
                            .getButtonTypes()
                            .addAll(ButtonType.OK, ButtonType.CANCEL);
                    if (dialog.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) return;
                    String n = name.getText(), h = host.getText(), p = port.getEditor().getText();
                    io.execute(
                            () -> {
                                try {
                                    client.edit(i, n, h, Integer.parseInt(p));
                                    fetch();
                                } catch (Exception ex) {
                                    Platform.runLater(
                                            () ->
                                                    new Alert(
                                                                    Alert.AlertType.ERROR,
                                                                    I18n.get("enterprise.saveError")
                                                                            + " "
                                                                            + Objects.toString(
                                                                                    ex.getMessage(),
                                                                                    ""))
                                                            .showAndWait());
                                }
                            });
                });
        var panel = new VBox(10, find, list, new HBox(8, open, edit, refresh), status);
        VBox.setVgrow(list, Priority.ALWAYS);
        panel.setPadding(new Insets(12));
        tab.setContent(panel);
        return tab;
    }
}
