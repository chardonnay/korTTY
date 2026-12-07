package de.kortty.ui;

import de.kortty.isolation.IsolationState;
import javafx.geometry.Pos;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.shape.FillRule;
import javafx.scene.shape.SVGPath;
import javafx.scene.text.Text;

import java.util.StringJoiner;

/** Connection details and the actual isolation of a terminal tab's panes. */
final class TerminalTabTooltip extends Tooltip {
    private final VBox rows = new VBox(3);

    TerminalTabTooltip() {
        setGraphic(rows);
        setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
    }

    void update(String connection, String created, String panes, IsolationMarkers.Markers markers, String attention) {
        rows.getChildren().clear();
        StringJoiner summary = new StringJoiner("\n");
        addLine(summary, connection);
        addLine(summary, created);
        addLine(summary, panes);
        boolean incognito = markers.incognitoText() != null;
        addStatus(summary, TerminalTab.INCOGNITO_ICON_PATH, I18n.get("connectionManager.row.incognito"),
            I18n.get(incognito ? "dialog.yes" : "dialog.no"), incognito);
        boolean degraded = markers.shield() == IsolationState.DEGRADED;
        addStatus(summary, TerminalTab.shieldPath(degraded ? IsolationState.DEGRADED : IsolationState.SANDBOXED),
            I18n.get("sessionProcesses.state.sandboxed"), markers.sandboxStatus(), markers.sandboxCount() > 0 || degraded);
        addStatus(summary, TerminalTab.shieldPath(IsolationState.PROCESS), I18n.get("sessionProcesses.state.process"),
            markers.coverage(markers.processCount()), markers.processCount() > 0);
        addLine(summary, markers.tooltipLine());
        addLine(summary, attention);
        setText(summary.toString());
    }

    private void addLine(StringJoiner summary, String line) {
        if (line != null && !line.isBlank()) {
            rows.getChildren().add(text(line));
            summary.add(line);
        }
    }

    private void addStatus(StringJoiner summary, String path, String name, String value, boolean active) {
        String line = name + ": " + value;
        Text label = text(line);
        SVGPath icon = new SVGPath();
        icon.setContent(path);
        icon.setFillRule(FillRule.EVEN_ODD);
        icon.fillProperty().bind(label.fillProperty());
        icon.setOpacity(active ? 1 : 0.55);
        HBox row = new HBox(6, icon, label);
        row.setAlignment(Pos.CENTER_LEFT);
        rows.getChildren().add(row);
        summary.add(line);
    }

    private Text text(String value) {
        Text text = new Text(value);
        text.fontProperty().bind(fontProperty());
        text.setStyle("-fx-fill: -fx-text-fill;");
        return text;
    }
}
