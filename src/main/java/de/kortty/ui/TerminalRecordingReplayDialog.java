package de.kortty.ui;

import de.kortty.core.TerminalRecordingReplayFrame;
import java.nio.file.Path;
import java.util.List;
import javafx.scene.control.ButtonType;

public class TerminalRecordingReplayDialog extends ThemeAwareDialog<Void> {

    public TerminalRecordingReplayDialog(Path replayFile, List<TerminalRecordingReplayFrame> frames) {
        this(replayFile, frames, new javafx.beans.property.SimpleBooleanProperty());
    }

    TerminalRecordingReplayDialog(Path replayFile, List<TerminalRecordingReplayFrame> frames,
                                  javafx.beans.property.BooleanProperty skipPauses) {
        setTitle(I18n.get("recording.viewer.title"));
        setHeaderText(I18n.get("recording.viewer.header", replayFile != null ? replayFile.getFileName() : ""));
        setResizable(true);
        TerminalRecordingReplayPane player = new TerminalRecordingReplayPane(frames, false, skipPauses);
        getDialogPane().setContent(player);
        getDialogPane().setPrefWidth(1040);
        getDialogPane().setPrefHeight(720);
        getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        setOnShown(event -> player.startPlayback());
        setOnHidden(event -> player.pausePlayback());
    }
}
