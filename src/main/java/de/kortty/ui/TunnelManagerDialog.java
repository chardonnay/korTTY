package de.kortty.ui;

import de.kortty.KorTTYApplication;
import de.kortty.core.SshConnectionDiagnostics;
import de.kortty.core.SshTunnelApprovals;
import de.kortty.core.SshTunnelManager;
import de.kortty.jobscheduler.JobSchedulerConnectionResolver;
import de.kortty.jobscheduler.JobSchedulerRemoteSession;
import de.kortty.jobscheduler.PinnedHostKey;
import de.kortty.model.ConnectionProtocol;
import de.kortty.model.ServerConnection;
import de.kortty.model.SSHTunnel;
import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Window;
import javafx.util.StringConverter;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/** Dedicated SSH session for approved tunnels, independent of terminal tabs. */
final class TunnelManagerDialog extends ThemeAwareDialog<Void> {
    private final ComboBox<ServerConnection> connections = new ComboBox<>();
    private final TextArea status = new TextArea();
    private final Button start = new Button(I18n.get("tunnel.manager.start"));
    private final Button stop = new Button(I18n.get("tunnel.manager.stop"));
    private Run run;

    TunnelManagerDialog(Window owner, KorTTYApplication app) {
        initOwner(owner);
        initModality(Modality.NONE);
        setTitle(I18n.get("tunnel.manager.title"));
        setResizable(true);
        connections.getItems().setAll(app.getConfigManager().getConnections().stream()
            .filter(connection -> connection.getProtocol() == ConnectionProtocol.SSH_TCP)
            .filter(connection -> !SshTunnelManager.enabledTunnels(connection).isEmpty()).toList());
        connections.setConverter(new StringConverter<>() {
            @Override public String toString(ServerConnection connection) {
                return connection == null ? "" : connection.getDisplayName();
            }
            @Override public ServerConnection fromString(String value) { return null; }
        });
        connections.setMaxWidth(Double.MAX_VALUE);
        status.setEditable(false);
        status.setPrefRowCount(12);
        status.setPrefColumnCount(58);
        stop.setDisable(true);
        start.disableProperty().bind(connections.valueProperty().isNull().or(stop.disableProperty().not()));
        start.setOnAction(event -> begin(app));
        stop.setOnAction(event -> stop());
        getDialogPane().setContent(new VBox(8, connections, new ToolBar(start, stop), status));
        getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        setOnHidden(event -> stop());
    }

    private void begin(KorTTYApplication app) {
        ServerConnection connection = connections.getValue();
        List<SSHTunnel> tunnels = SshTunnelManager.enabledTunnels(connection);
        if (tunnels.isEmpty()) return;
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION,
            TunnelStatusSupport.approvalText(connection.getDisplayName(), tunnels, connection.isTeamworkConnection()),
            ButtonType.OK, ButtonType.CANCEL);
        alert.initOwner(getDialogPane().getScene().getWindow());
        ((Button) alert.getDialogPane().lookupButton(ButtonType.OK)).setDefaultButton(false);
        ((Button) alert.getDialogPane().lookupButton(ButtonType.CANCEL)).setDefaultButton(true);
        if (alert.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) return;
        Run task = new Run();
        run = task;
        connections.setDisable(true);
        stop.setDisable(false);
        status.setText(I18n.get("tunnel.manager.connecting"));
        String approvedHash = SshTunnelApprovals.tunnelSetHash(connection, tunnels);
        String approvedRoute = route(connection);
        Thread.startVirtualThread(() -> operate(app, connection, tunnels, approvedHash, approvedRoute, task));
    }

    private static String route(ServerConnection connection) {
        var jump = connection.getJumpServer();
        return connection.getHost() + "|" + connection.getPort() + "|" + connection.getUsername()
            + "|" + (jump != null && jump.isEnabled() ? jump.getRouteDisplayName() : "");
    }

    private void operate(KorTTYApplication app, ServerConnection selected, List<SSHTunnel> tunnels,
                         String approvedHash, String approvedRoute, Run task) {
        PinnedHostKey pin = null;
        try {
            while (!task.stopped.get()) {
                ServerConnection connection = new JobSchedulerConnectionResolver(app).resolve(selected.getId());
                if (!approvedHash.equals(SshTunnelApprovals.tunnelSetHash(connection, SshTunnelManager.enabledTunnels(connection)))
                        || !approvedRoute.equals(route(connection)) || !SshTunnelManager.portForwardingAllowedByPolicy()) {
                    publish(task, I18n.get("tunnel.manager.changed"));
                    break;
                }
                try (JobSchedulerRemoteSession remote = pin == null
                        ? SshConnectionDiagnostics.connectResolved(app, connection, step -> {})
                        : new JobSchedulerRemoteSession(app, connection, pin,
                            app.getMasterPasswordManager().getMasterPassword())) {
                    task.remote = remote;
                    if (pin != null) remote.connect();
                    pin = remote.getPinnedHostKey();
                    if (task.stopped.get()) break;
                    if (!approvedHash.equals(SshTunnelApprovals.tunnelSetHash(connection, SshTunnelManager.enabledTunnels(connection)))
                            || !approvedRoute.equals(route(connection))) {
                        publish(task, I18n.get("tunnel.manager.changed"));
                        break;
                    }
                    remote.attachTunnels(task.manager, tunnels);
                    publish(task, TunnelStatusSupport.tooltip(task.manager.snapshot()));
                    while (!task.stopped.get() && remote.probeTransport()) {
                        if (!SshTunnelManager.portForwardingAllowedByPolicy()) {
                            task.stopped.set(true);
                            break;
                        }
                        publish(task, TunnelStatusSupport.tooltip(task.manager.snapshot()));
                        for (int i = 0; i < 10 && !task.stopped.get(); i++) Thread.sleep(1000);
                    }
                } finally {
                    task.manager.stop();
                    task.remote = null;
                }
                if (!task.stopped.get()) {
                    publish(task, I18n.get("tunnel.manager.reconnecting"));
                    Thread.sleep(5000);
                }
            }
        } catch (Exception failure) {
            publish(task, I18n.get("tunnel.manager.failed", failure.getClass().getSimpleName()));
        } finally {
            task.manager.close();
            Platform.runLater(() -> {
                if (run == task) {
                    run = null;
                    connections.setDisable(false);
                    stop.setDisable(true);
                }
            });
        }
    }

    private void publish(Run task, String message) {
        Platform.runLater(() -> {
            if (run == task && !task.stopped.get()) status.setText(message == null ? "" : message);
        });
    }

    private void stop() {
        Run task = run;
        if (task == null) return;
        task.stopped.set(true);
        task.manager.stop();
        JobSchedulerRemoteSession remote = task.remote;
        if (remote != null) Thread.startVirtualThread(remote::close);
        status.setText(I18n.get("tunnel.manager.stopped"));
        // Keep Start disabled until the worker has released its session and all listeners.
    }

    private static final class Run {
        final AtomicBoolean stopped = new AtomicBoolean();
        final SshTunnelManager manager = new SshTunnelManager();
        volatile JobSchedulerRemoteSession remote;
    }
}
