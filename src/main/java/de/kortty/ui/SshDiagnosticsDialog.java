package de.kortty.ui;

import de.kortty.KorTTYApplication;
import de.kortty.core.LinuxServerMetrics;
import de.kortty.core.SshConnectionDiagnostics;
import de.kortty.jobscheduler.JobSchedulerRemoteSession;
import de.kortty.model.ServerConnection;
import javafx.application.Platform;
import javafx.scene.control.ButtonType;
import javafx.scene.control.TextArea;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.stage.Window;

import java.util.concurrent.atomic.AtomicBoolean;

/** Asynchronous diagnostics with optional periodic metrics on the same connection. */
final class SshDiagnosticsDialog extends ThemeAwareDialog<Void> {
    private final AtomicBoolean stopped = new AtomicBoolean();
    private volatile JobSchedulerRemoteSession active;
    private volatile boolean detailsRequested;
    private volatile int warningPercent = 90;
    private long sampleNumber;

    SshDiagnosticsDialog(Window owner, KorTTYApplication app, ServerConnection connection, boolean monitor) {
        initOwner(owner);
        setTitle(I18n.get(monitor ? "sshDiagnostics.monitor" : "sshDiagnostics.title"));
        setHeaderText(connection.getDisplayName());
        setResizable(true);
        TextArea output = new TextArea();
        output.setEditable(false);
        output.setPrefColumnCount(56);
        output.setPrefRowCount(12);
        LineChart<Number, Number> chart = null;
        XYChart.Series<Number, Number> cpu = new XYChart.Series<>();
        XYChart.Series<Number, Number> ram = new XYChart.Series<>();
        XYChart.Series<Number, Number> disk = new XYChart.Series<>();
        Label warning = new Label();
        Label current = new Label();
        NumberAxis samples = new NumberAxis(0, 3, 1);
        samples.setLabel(I18n.get("sshDiagnostics.samples"));
        TextArea details = new TextArea();
        details.setEditable(false);
        details.setPrefRowCount(6);
        if (monitor) {
            chart = new LineChart<>(samples, new NumberAxis(0, 100, 20));
            chart.getStyleClass().add("monitoring-chart");
            if (!AppDesignStyleSupport.isCustomAppDesignActive()) {
                var colors = ThemeCssSupport.resolveThemeColors(app);
                if (colors != null) chart.setStyle("-monitor-background: " + colors.backgroundColor() + "; -monitor-foreground: " + colors.foregroundColor() + ";");
            }
            chart.getStylesheets().add(SshDiagnosticsDialog.class.getResource("/styles/ssh-monitoring.css").toExternalForm());
            chart.setAnimated(false);
            chart.setCreateSymbols(false);
            chart.setPrefHeight(260);
            chart.setMinHeight(240);
            cpu.setName("CPU"); ram.setName("RAM"); disk.setName("Disk");
            chart.getData().setAll(java.util.List.of(cpu, ram, disk));
            Spinner<Integer> threshold = new Spinner<>(1, 100, warningPercent);
            threshold.valueProperty().addListener((o, old, value) -> warningPercent = value);
            CheckBox inventory = new CheckBox(I18n.get("sshDiagnostics.inventory"));
            inventory.selectedProperty().addListener((o, old, value) -> {
                detailsRequested = value;
                if (!value) details.clear();
            });
            details.visibleProperty().bind(inventory.selectedProperty());
            details.managedProperty().bind(inventory.selectedProperty());
            getDialogPane().setContent(new javafx.scene.layout.VBox(8, current, chart,
                new javafx.scene.layout.HBox(8, new Label(I18n.get("sshDiagnostics.warningThreshold")), threshold, warning),
                inventory, details, output));
        } else {
            getDialogPane().setContent(output);
        }
        getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        setOnHidden(event -> {
            stopped.set(true);
            JobSchedulerRemoteSession remote = active;
            if (remote != null) Thread.startVirtualThread(remote::close);
        });
        setOnShown(event -> Thread.startVirtualThread(() -> {
            try (var remote = SshConnectionDiagnostics.connect(app, connection, step -> {
                String label = I18n.get("sshDiagnostics.stage." + step.stage().name().toLowerCase(java.util.Locale.ROOT));
                append(output, (step.success() ? "✓ " : "✗ ") + label + " · " + step.milliseconds()
                    + " ms " + step.detail() + "\n");
            })) {
                active = remote;
                String previousNetwork = null;
                long previousTime = 0;
                while (monitor && !stopped.get()) {
                    var metrics = LinuxServerMetrics.collect(remote);
                    long now = System.nanoTime();
                    var rate = LinuxServerMetrics.networkRate(previousNetwork, metrics.get("NETWORK"),
                        (now - previousTime) / 1_000_000_000.0);
                    previousNetwork = metrics.get("NETWORK");
                    previousTime = now;
                    Platform.runLater(() -> {
                        if (stopped.get()) return;
                        long x = sampleNumber++;
                        double cpuValue = Double.parseDouble(metrics.get("CPU"));
                        double ramValue = Double.parseDouble(metrics.get("RAM"));
                        double diskValue = Double.parseDouble(metrics.get("DISK"));
                        samples.setLowerBound(Math.max(0, x - 119));
                        samples.setUpperBound(Math.max(3, x));
                        samples.setTickUnit(Math.max(1, Math.ceil((samples.getUpperBound() - samples.getLowerBound()) / 10)));
                        current.setText(String.format(java.util.Locale.ROOT, "CPU %.1f%%     RAM %.1f%%     Disk %.1f%%", cpuValue, ramValue, diskValue));
                        updateSeries(cpu, x, cpuValue);
                        updateSeries(ram, x, ramValue);
                        updateSeries(disk, x, diskValue);
                        warning.setText(Math.max(cpuValue, Math.max(ramValue, diskValue)) >= warningPercent
                            ? I18n.get("sshDiagnostics.warningReached") : "");
                    });
                    StringBuilder frame = new StringBuilder("\n" + java.time.LocalTime.now().withNano(0) + "\n");
                    metrics.forEach((key, value) -> frame.append(key).append("  ").append(value)
                        .append(switch (key) {
                            case "CPU", "RAM", "DISK" -> " %";
                            case "UPTIME" -> " s";
                            case "NETWORK" -> " B (RX/TX total)";
                            default -> "";
                        }).append("\n"));
                    rate.ifPresent(bytes -> frame.append(String.format(java.util.Locale.ROOT,
                        "Network RX/TX: %.1f / %.1f KiB/s%n", bytes[0] / 1024, bytes[1] / 1024)));
                    append(output, frame.toString());
                    if (detailsRequested) {
                        String data = LinuxServerMetrics.collectDetails(remote);
                        Platform.runLater(() -> { if (!stopped.get() && detailsRequested) details.setText(data); });
                    }
                    for (int i = 0; i < 10 && !stopped.get(); i++) Thread.sleep(1000);
                }
            } catch (Exception failure) {
                append(output, I18n.get("sshDiagnostics.failed", failure.getClass().getSimpleName()) + "\n");
            } finally {
                active = null;
            }
        }));
    }

    private static void updateSeries(XYChart.Series<Number, Number> series, long sample, double value) {
        series.getData().add(new XYChart.Data<>(sample, value));
        if (series.getData().size() > 120) series.getData().removeFirst();
    }

    private void append(TextArea output, String text) {
        Platform.runLater(() -> {
            if (!stopped.get()) {
                if (output.getLength() > 32000) output.deleteText(0, output.getLength() - 16000);
                output.appendText(text);
            }
        });
    }
}
