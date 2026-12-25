package de.kortty.ui;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Polyline;
import javafx.util.Duration;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** Poll only while the resource strip is on screen. Hardware discovery never blocks JavaFX. */
final class LocalModelResources extends HBox {
    record Usage(long used, long total) {
        static final Usage UNKNOWN = new Usage(0, 0);

        static Usage parseGpu(String output) {
            long used = 0;
            long total = 0;
            try {
                for (String line : output.strip().lines().toList()) {
                    String[] fields = line.split(",");
                    if (fields.length != 2) {
                        return UNKNOWN;
                    }
                    long current = Long.parseLong(fields[0].strip());
                    long capacity = Long.parseLong(fields[1].strip());
                    if (current < 0 || current > capacity) {
                        return UNKNOWN;
                    }
                    used += current;
                    total += capacity;
                }
                return new Usage(used << 20, total << 20);
            } catch (NumberFormatException ignored) {
                return UNKNOWN;
            }
        }

        String label() {
            return total <= 0 ? "—" : String.format(Locale.getDefault(), "%.1f / %.1f GiB",
                used / 1073741824d, total / 1073741824d);
        }
    }

    static final class History extends javafx.scene.layout.Pane {
        private final Polyline line = new Polyline();
        private final ArrayDeque<Double> samples = new ArrayDeque<>();

        History() {
            setPrefSize(100, 25);
            setMinWidth(0);
            line.getStyleClass().add("ai-budget-arc");
            line.setStrokeWidth(2);
            line.setManaged(false);
            getChildren().add(line);
        }

        void add(double value) {
            if (samples.size() == 40) {
                samples.removeFirst();
            }
            samples.add(value);
            requestLayout();
        }

        void clear() {
            samples.clear();
            line.getPoints().clear();
        }

        @Override protected void layoutChildren() {
            double max = Math.max(1, samples.stream().mapToDouble(Double::doubleValue).max().orElse(1));
            int index = 0;
            line.getPoints().clear();
            for (double sample : samples) {
                line.getPoints().addAll(getWidth() * index++ / Math.max(1, samples.size() - 1),
                    2 + (getHeight() - 4) * (1 - sample / max));
            }
        }
    }

    private static final class Meter extends VBox {
        final Label value = new Label("—");
        final History history = new History();
        final ProgressBar level = new ProgressBar();

        Meter(String name) {
            Label title = new Label(name);
            title.setStyle("-fx-font-weight: bold;");
            setPadding(new Insets(8, 12, 8, 12));
            setSpacing(5);
            setPrefWidth(220);
            setMinWidth(155);
            HBox.setHgrow(this, Priority.ALWAYS);
            level.setMaxWidth(Double.MAX_VALUE);
            level.setPrefHeight(6);
            level.setVisible(false);
            HBox.setHgrow(history, Priority.ALWAYS);
            getChildren().addAll(new HBox(9, title, value, history), level);
        }

        void show(Usage usage) {
            value.setText(usage.label());
            level.setVisible(usage.total() > 0);
            if (usage.total() > 0) {
                level.setProgress((double) usage.used() / usage.total());
                history.add(level.getProgress());
            } else {
                history.clear();
            }
        }
    }

    private final Meter ram = new Meter("RAM");
    private final Meter gpu = new Meter("VRAM");
    private final Meter disk = new Meter(I18n.get("ai.local.workspace.disk"));
    private final Timeline timer = new Timeline(new KeyFrame(Duration.seconds(3), e -> sample()));
    private final Path directory;
    private boolean sampling;
    private boolean closed;

    LocalModelResources(Path directory) {
        this.directory = directory;
        getStyleClass().add("kortty-box-border");
        getChildren().addAll(List.of(ram, gpu, disk));
        timer.setCycleCount(Timeline.INDEFINITE);
        timer.play();
        sample();
    }

    void close() {
        closed = true;
        timer.stop();
    }

    void sample() {
        if (closed || sampling || getScene() == null || getScene().getWindow() == null
            || !getScene().getWindow().isShowing()) {
            return;
        }
        for (javafx.scene.Node n = this; n != null; n = n.getParent()) {
            if (!n.isVisible()) {
                return;
            }
        }
        sampling = true;
        CompletableFuture.supplyAsync(() -> {
            Usage memory = Usage.UNKNOWN;
            if (ManagementFactory.getOperatingSystemMXBean() instanceof com.sun.management.OperatingSystemMXBean os) {
                long total = os.getTotalMemorySize();
                memory = new Usage(total - os.getFreeMemorySize(), total);
            }
            Path root = directory.toAbsolutePath();
            while (root != null && !Files.exists(root)) {
                root = root.getParent();
            }
            long total = root == null ? 0 : root.toFile().getTotalSpace();
            return List.of(memory, gpuUsage(), total == 0 ? Usage.UNKNOWN
                : new Usage(total - root.toFile().getFreeSpace(), total));
        }).whenComplete((values, error) -> Platform.runLater(() -> {
            sampling = false;
            if (!closed && error == null) {
                ram.show(values.get(0));
                gpu.show(values.get(1));
                disk.show(values.get(2));
            }
        }));
    }

    private static Usage gpuUsage() {
        Path executable = java.io.File.separatorChar == '\\'
            ? Path.of(System.getenv().getOrDefault("SystemRoot", "C:/Windows"), "System32", "nvidia-smi.exe")
            : Path.of("/usr/bin/nvidia-smi");
        if (!Files.isExecutable(executable)) {
            return Usage.UNKNOWN;
        }
        Process process = null;
        try {
            process = new ProcessBuilder(executable.toString(), "--query-gpu=memory.used,memory.total",
                "--format=csv,noheader,nounits").redirectError(ProcessBuilder.Redirect.DISCARD).start();
            if (process.waitFor(2, TimeUnit.SECONDS) && process.exitValue() == 0) {
                try (var input = process.getInputStream()) {
                    return Usage.parseGpu(new String(input.readNBytes(4096), java.nio.charset.StandardCharsets.US_ASCII));
                }
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (IOException ignored) {
            // Optional driver utility.
        } finally {
            if (process != null && process.isAlive()) {
                process.destroyForcibly();
            }
        }
        return Usage.UNKNOWN;
    }
}
