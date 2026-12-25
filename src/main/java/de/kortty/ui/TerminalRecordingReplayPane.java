package de.kortty.ui;

import de.kortty.core.TerminalRecordingReplayFrame;
import de.kortty.core.TerminalRecordingReplayTimeline;
import de.kortty.core.TerminalRecordingTimeJumpParser;
import java.util.List;
import java.util.Locale;
import java.util.OptionalDouble;
import javafx.animation.AnimationTimer;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;

final class TerminalRecordingReplayPane extends VBox {

    private static final long NANOS_PER_SECOND = 1_000_000_000L;

    private final TerminalRecordingReplayTimeline timeline;
    private double inPoint;
    private double outPoint;

    void setCut(double start, double end, double position) {
        pausePlayback();
        inPoint = start;
        outPoint = end;
        setPlaybackPosition(position, true);
    }

    double positionSeconds() {
        return currentPositionSeconds;
    }
    private final javafx.scene.control.CheckBox skipPauses = new javafx.scene.control.CheckBox(I18n.get("recording.viewer.skipPauses"));
    private final TextArea screenArea = new TextArea();
    private final Label statusLabel = new Label();
    private final Label timeLabel = new Label();
    private final Slider timelineSlider = new Slider();
    private final TextField timeJumpField = new TextField();
    private final Spinner<Integer> playbackSpeedSpinner = new Spinner<>(1, 20, 1);
    private final Button playPauseButton = new Button(I18n.get("recording.viewer.play"));
    private final Button stopButton = new Button(I18n.get("recording.viewer.stop"));
    private final Button seekButton = new Button(I18n.get("recording.viewer.seek"));
    private final AnimationTimer timer = new AnimationTimer() {
        @Override
        public void handle(long now) {
            updatePlayback(now);
        }
    };
    private int frameIndex = -1;
    private long playbackStartedAtNanos;
    private double playbackStartPositionSeconds;
    private double currentPositionSeconds;
    private boolean playing;
    private boolean updatingTimeline;
    private boolean sliderSeeking;
    private boolean resumeAfterSliderSeek;

    TerminalRecordingReplayPane(List<TerminalRecordingReplayFrame> frames, boolean compact,
                                javafx.beans.property.BooleanProperty preference) {
        super(8);
        skipPauses.selectedProperty().bindBidirectional(preference);
        skipPauses.selectedProperty().addListener(obs -> restartPlaybackClockIfPlaying());
        timeline = new TerminalRecordingReplayTimeline(frames != null ? List.copyOf(frames) : List.of());
        outPoint = timeline.totalDurationSeconds();
        buildUi(compact);
        setPlaybackPosition(inPoint, true);
    }

    private void buildUi(boolean compact) {
        screenArea.setEditable(false);
        screenArea.setWrapText(false);
        screenArea.setFont(Font.font("Monospaced", 13));
        screenArea.setPrefColumnCount(120);
        screenArea.setPrefRowCount(34);

        playPauseButton.setDisable(timeline.isEmpty());
        playPauseButton.setOnAction(event -> togglePlayback());
        stopButton.setDisable(timeline.isEmpty());
        stopButton.setOnAction(event -> stopPlayback(true));

        timelineSlider.setAccessibleText(I18n.get("recording.viewer.timeline"));
        timelineSlider.setMin(0.0);
        timelineSlider.setMax(timeline.isEmpty() ? 1.0 : timeline.totalDurationSeconds());
        timelineSlider.setBlockIncrement(timelineBlockIncrement());
        timelineSlider.setDisable(timeline.isEmpty());
        timelineSlider.valueChangingProperty().addListener((obs, wasChanging, changing) -> {
            if (changing) {
                beginSliderSeek();
            } else if (sliderSeeking) {
                finishSliderSeek();
            }
        });
        timelineSlider.valueProperty().addListener((obs, oldValue, newValue) -> {
            if (updatingTimeline || timeline.isEmpty()) {
                return;
            }
            if (sliderSeeking) {
                setPlaybackPosition(newValue.doubleValue(), false);
            } else {
                seekToSeconds(newValue.doubleValue(), playing);
            }
        });

        timeJumpField.setPrefColumnCount(9);
        timeJumpField.setPromptText("MM:SS");
        timeJumpField.setDisable(timeline.isEmpty());
        timeJumpField.setOnAction(event -> seekToTimeJumpInput());
        seekButton.setDisable(timeline.isEmpty());
        seekButton.setOnAction(event -> seekToTimeJumpInput());

        playbackSpeedSpinner.setEditable(false);
        playbackSpeedSpinner.setPrefWidth(72);
        playbackSpeedSpinner.setDisable(timeline.isEmpty());
        playbackSpeedSpinner.valueProperty().addListener((obs, oldValue, newValue) -> restartPlaybackClockIfPlaying());

        HBox timelineControls = new HBox(
            8,
            new Label(I18n.get("recording.viewer.timeline")),
            timelineSlider,
            timeLabel);
        HBox.setHgrow(timelineSlider, Priority.ALWAYS);
        FlowPane controls = new FlowPane(8, 6,
            playPauseButton,
            stopButton,
            new Label(I18n.get("recording.viewer.speed")),
            playbackSpeedSpinner,
            new Label(I18n.get("recording.viewer.speedSuffix")),
            skipPauses,
            statusLabel);
        HBox seekControls = new HBox(
            8,
            new Label(I18n.get("recording.viewer.timeJump")),
            timeJumpField,
            seekButton);
        getChildren().addAll(screenArea, timelineControls, controls);
        if (!compact) {
            getChildren().add(seekControls);
            setPadding(new Insets(8));
        }
        VBox.setVgrow(screenArea, Priority.ALWAYS);
    }

    private void togglePlayback() {
        if (playing) {
            pausePlayback();
        } else {
            startPlayback();
        }
    }

    void startPlayback() {
        if (timeline.isEmpty()) {
            return;
        }
        if (currentPositionSeconds >= outPoint || currentPositionSeconds < inPoint) {
            setPlaybackPosition(inPoint, true);
        }
        playing = true;
        restartPlaybackClock();
        playPauseButton.setText(I18n.get("recording.viewer.pause"));
        timer.start();
    }

    void pausePlayback() {
        playing = false;
        timer.stop();
        playPauseButton.setText(I18n.get("recording.viewer.play"));
    }

    private void stopPlayback(boolean reset) {
        playing = false;
        timer.stop();
        playPauseButton.setText(I18n.get("recording.viewer.play"));
        if (reset) {
            setPlaybackPosition(inPoint, true);
        }
    }

    private void updatePlayback(long now) {
        if (!playing || timeline.isEmpty()) {
            return;
        }
        double elapsedSeconds = ((now - playbackStartedAtNanos) / (double) NANOS_PER_SECOND)
            * playbackSpeedMultiplier();
        double targetSeconds = playbackStartPositionSeconds + elapsedSeconds;
        if (skipPauses.isSelected() && elapsedSeconds >= TerminalRecordingReplayTimeline.MAX_HOLD_SECONDS) {
            targetSeconds = Math.max(targetSeconds, timeline.frameEndSeconds(frameIndex));
        }
        if (targetSeconds >= outPoint) {
            stopPlayback(false);
            setPlaybackPosition(outPoint, true);
            return;
        }
        int previousFrame = frameIndex;
        setPlaybackPosition(targetSeconds, false);
        if (skipPauses.isSelected() && frameIndex != previousFrame) {
            restartPlaybackClock();
        }
    }

    private void beginSliderSeek() {
        sliderSeeking = true;
        resumeAfterSliderSeek = playing;
        if (playing) {
            pausePlayback();
        }
    }

    private void finishSliderSeek() {
        boolean resumePlayback = resumeAfterSliderSeek;
        sliderSeeking = false;
        resumeAfterSliderSeek = false;
        seekToSeconds(timelineSlider.getValue(), resumePlayback);
    }

    private void seekToTimeJumpInput() {
        if (timeline.isEmpty()) {
            return;
        }
        OptionalDouble seconds = TerminalRecordingTimeJumpParser.parseSeconds(
            timeJumpField.getText(),
            timeline.totalDurationSeconds());
        if (seconds.isEmpty()) {
            statusLabel.setText(I18n.get(
                "recording.viewer.seek.invalid",
                formatDuration(timeline.totalDurationSeconds())));
            return;
        }
        seekToSeconds(seconds.getAsDouble(), playing);
    }

    private void seekToSeconds(double seconds, boolean resumePlayback) {
        boolean shouldResume = resumePlayback && !timeline.isEmpty();
        playing = false;
        timer.stop();
        playPauseButton.setText(I18n.get("recording.viewer.play"));
        setPlaybackPosition(seconds, true);
        if (shouldResume && currentPositionSeconds < timeline.totalDurationSeconds()) {
            startPlayback();
        }
    }

    private void setPlaybackPosition(double seconds, boolean forceFrameUpdate) {
        if (timeline.isEmpty()) {
            screenArea.setText(I18n.get("recording.viewer.empty"));
            currentPositionSeconds = 0.0;
            frameIndex = 0;
            updatePlaybackIndicators();
            return;
        }

        double clampedSeconds = timeline.clampSeconds(seconds);
        int nextFrameIndex = timeline.frameIndexAt(clampedSeconds);
        boolean frameChanged = forceFrameUpdate || nextFrameIndex != frameIndex;
        currentPositionSeconds = clampedSeconds;
        frameIndex = nextFrameIndex;
        if (frameChanged) {
            screenArea.setText(timeline.frame(frameIndex).content());
            screenArea.positionCaret(0);
        }
        updatePlaybackIndicators();
    }

    private void updatePlaybackIndicators() {
        int visibleFrame = timeline.isEmpty() ? 0 : Math.min(frameIndex + 1, timeline.frameCount());
        statusLabel.setText(I18n.get("recording.viewer.status", visibleFrame, timeline.frameCount()));
        timeLabel.setText(I18n.get(
            "recording.viewer.time",
            formatDuration(currentPositionSeconds),
            formatDuration(timeline.totalDurationSeconds())));
        if (!sliderSeeking) {
            updatingTimeline = true;
            try {
                timelineSlider.setValue(timeline.clampSeconds(currentPositionSeconds));
            } finally {
                updatingTimeline = false;
            }
        }
    }

    private double timelineBlockIncrement() {
        double totalSeconds = timeline.totalDurationSeconds();
        if (totalSeconds <= 0.0) {
            return 1.0;
        }
        return Math.max(1.0, Math.min(30.0, totalSeconds / 20.0));
    }

    private void restartPlaybackClockIfPlaying() {
        if (playing) {
            restartPlaybackClock();
        }
    }

    private void restartPlaybackClock() {
        playbackStartPositionSeconds = currentPositionSeconds;
        playbackStartedAtNanos = System.nanoTime();
    }

    private int playbackSpeedMultiplier() {
        Integer value = playbackSpeedSpinner.getValue();
        if (value == null) {
            return 1;
        }
        return Math.max(1, Math.min(20, value));
    }

    private static String formatDuration(double seconds) {
        long roundedSeconds = Math.max(0L, Math.round(seconds));
        long hours = roundedSeconds / 3600L;
        long minutes = (roundedSeconds % 3600L) / 60L;
        long remainingSeconds = roundedSeconds % 60L;
        if (hours > 0L) {
            return String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, remainingSeconds);
        }
        return String.format(Locale.ROOT, "%d:%02d", minutes, remainingSeconds);
    }

}
