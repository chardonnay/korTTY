package de.kortty.ui;

import de.kortty.KorTTYApplication;
import de.kortty.enterprise.EnterpriseUpdateGate;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import java.time.*;
import java.time.format.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** The update-only launch has no terminal windows, local API or background jobs. */
public final class EnterpriseUpdateWindow {
    private EnterpriseUpdateWindow() {}

    private static String detail(EnterpriseUpdateGate.Rule rule) {
        return I18n.get(
                "enterprise.update.detail",
                rule.minimum(),
                DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM)
                        .withZone(ZoneId.systemDefault())
                        .format(Instant.ofEpochMilli(rule.deadline())));
    }

    public static void blocked(KorTTYApplication app, Stage stage, EnterpriseUpdateGate gate) {
        stage.setTitle(I18n.get("enterprise.update.title"));
        var rule = gate.pending();
        var label =
                new Label(
                        rule == null
                                ? I18n.get("enterprise.update.unverified")
                                : detail(rule) + "\n" + I18n.get("enterprise.update.restart"));
        label.setWrapText(true);
        var box = new VBox(14, label);
        box.setPadding(new Insets(24));
        if (rule != null) {
            var open = new Button(I18n.get("enterprise.update.download"));
            open.setOnAction(e -> app.getHostServices().showDocument(rule.downloadUrl()));
            box.getChildren().add(open);
        }
        var quit = new Button(I18n.get("enterprise.update.quit"));
        quit.setOnAction(e -> app.shutdownAndExit());
        box.getChildren().add(quit);
        stage.setOnCloseRequest(
                e -> {
                    e.consume();
                    app.shutdownAndExit();
                });
        stage.setScene(new Scene(box, 490, 210));
        stage.show();
    }

    public static void monitor(KorTTYApplication app, EnterpriseUpdateGate gate) {
        var workers =
                Executors.newScheduledThreadPool(
                        2,
                        r -> {
                            var t = new Thread(r, "korTTY update deadline");
                            t.setDaemon(true);
                            return t;
                        });
        workers.scheduleWithFixedDelay(gate::refresh, 30, 30, TimeUnit.SECONDS);
        var ending = new AtomicBoolean();
        var shown = new java.util.concurrent.atomic.AtomicReference<EnterpriseUpdateGate.Rule>();
        workers.scheduleAtFixedRate(
                () -> {
                    if (gate.blocked()) {
                        if (ending.compareAndSet(false, true))
                            Platform.runLater(app::shutdownAndExit);
                        return;
                    }
                    var rule = gate.pending();
                    if (!java.util.Objects.equals(shown.getAndSet(rule), rule) && rule != null)
                        Platform.runLater(
                                () -> {
                                    if (gate.blocked() || !rule.equals(gate.pending())) return;
                                    var alert = new Alert(Alert.AlertType.WARNING);
                                    alert.initModality(javafx.stage.Modality.NONE);
                                    alert.setTitle(I18n.get("enterprise.update.title"));
                                    alert.setHeaderText(I18n.get("enterprise.update.title"));
                                    alert.setContentText(detail(rule));
                                    var download =
                                            new ButtonType(I18n.get("enterprise.update.download"));
                                    alert.getButtonTypes().setAll(download, ButtonType.CLOSE);
                                    alert.setOnHidden(
                                            e -> {
                                                if (alert.getResult() == download)
                                                    app.getHostServices()
                                                            .showDocument(rule.downloadUrl());
                                            });
                                    alert.show();
                                });
                },
                0,
                1,
                TimeUnit.SECONDS);
    }
}
