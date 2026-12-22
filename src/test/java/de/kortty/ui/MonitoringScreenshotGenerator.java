package de.kortty.ui;

import de.kortty.KorTTYApplication;
import de.kortty.core.LanguageManager;
import de.kortty.core.OpenSshKnownHostsParser;
import de.kortty.core.SshHostKeyTrustManager;
import de.kortty.model.AppDesign;
import de.kortty.model.AuthMethod;
import de.kortty.model.ServerConnection;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.scene.chart.LineChart;
import javafx.scene.control.CheckBox;
import javafx.scene.control.DialogPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.util.Duration;
import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Captures the real monitoring dialog after receiving multiple SSH metric samples. */
public final class MonitoringScreenshotGenerator {
    public static void main(String[] args) throws Exception {
        java.util.Locale.setDefault(java.util.Locale.ENGLISH);
        System.setProperty("user.home", Files.createTempDirectory("kortty-monitor-screenshot").toString());
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.startup(() -> {
            try {
                KorTTYApplication app = new KorTTYApplication();
                app.init();
                var settings = app.getGlobalSettingsManager().getSettings();
                settings.setLanguage("en");
                LanguageManager.getInstance().initialize(settings);
                settings.setAppDesign(AppDesign.fromId("normal"));
                AppDesignStyleSupport.initializeGlobalStyling(settings.getAppDesign());
                SshHostKeyTrustManager.shared().importKnownHosts(OpenSshKnownHostsParser.read(Path.of(args[2])), false);
                ServerConnection connection = new ServerConnection("Linux demo server", "127.0.0.1", Integer.parseInt(args[0]), "root");
                connection.setAuthMethod(AuthMethod.PUBLIC_KEY);
                connection.setPrivateKeyPath(Path.of(args[1]).toAbsolutePath().toString());
                app.getConfigManager().addConnection(connection);
                Stage owner = new Stage();
                owner.setScene(new javafx.scene.Scene(new javafx.scene.layout.Pane(), 10, 10));
                SshDiagnosticsDialog dialog = new SshDiagnosticsDialog(owner, app, connection, true);
                DialogThemeHelper.applyTheme(dialog);
                DialogPane pane = dialog.getDialogPane();
                pane.setPrefSize(850, 820);
                dialog.show();
                pane.getScene().getWindow().setX(-4000);
                VBox content = (VBox) pane.getContent();
                ((CheckBox) content.getChildren().get(3)).setSelected(true);
                PauseTransition wait = new PauseTransition(Duration.seconds(25));
                wait.setOnFinished(event -> {
                    try {
                        LineChart<?, ?> chart = (LineChart<?, ?>) content.getChildren().get(1);
                        if (chart.getData().getFirst().getData().size() < 2) throw new IllegalStateException("No live metric samples: " + ((javafx.scene.control.TextArea) content.getChildren().getLast()).getText());
                        pane.applyCss();
                        pane.layout();
                        Path output = Path.of(args[3]);
                        Files.createDirectories(output.toAbsolutePath().getParent());
                        ImageIO.write(SwingFXUtils.fromFXImage(pane.snapshot(null, null), null), "png", output.toFile());
                        dialog.close();
                    } catch (Throwable t) { failure.set(t); }
                    finally { done.countDown(); }
                });
                wait.play();
            } catch (Throwable t) { failure.set(t); done.countDown(); }
        });
        if (!done.await(90, TimeUnit.SECONDS)) throw new IllegalStateException("Monitoring screenshot timed out");
        Platform.exit();
        if (failure.get() != null) throw new IllegalStateException(failure.get());
        System.exit(0);
    }
}
