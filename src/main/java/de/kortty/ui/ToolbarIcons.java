package de.kortty.ui;

import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.SVGPath;

/** Original 24-unit, two-layer glyphs: theme-aware contour and a small semantic colour core. */
final class ToolbarIcons {
    private record Glyph(String contour, String core, String color) { }
    private ToolbarIcons() { }

    static Node create(String name, javafx.beans.value.ObservableValue<? extends javafx.scene.paint.Paint> contourColor,
                       javafx.beans.value.ObservableDoubleValue size) {
        return create(name, contourColor, size, null);
    }

    /** A glyph of a fixed size, for rows and buttons whose icon does not follow the toolbar icon size. */
    static Node create(String name, javafx.beans.value.ObservableValue<? extends javafx.scene.paint.Paint> contourColor,
                       double size) {
        return create(name, contourColor, new javafx.beans.property.SimpleDoubleProperty(size), null);
    }

    /**
     * A glyph whose core takes {@code coreColor} ({@code #RRGGBB}) instead of its own, as a folder's
     * core shows the folder's tab color; null keeps the glyph's colour.
     */
    static Node create(String name, javafx.beans.value.ObservableValue<? extends javafx.scene.paint.Paint> contourColor,
                       double size, String coreColor) {
        return create(name, contourColor, new javafx.beans.property.SimpleDoubleProperty(size), coreColor);
    }

    private static Node create(String name, javafx.beans.value.ObservableValue<? extends javafx.scene.paint.Paint> contourColor,
                               javafx.beans.value.ObservableDoubleValue size, String coreColor) {
        Glyph glyph = glyph(name);
        SVGPath outline = path(glyph.contour());
        outline.getStyleClass().add("toolbar-icon-contour");
        // ToolBar overflow moves buttons into a popup, outside the toolbar CSS ancestor chain.
        outline.strokeProperty().bind(contourColor);
        SVGPath core = path(glyph.core());
        core.setStyle("-fx-stroke: " + (coreColor != null ? coreColor : glyph.color()) + ";");
        Group drawing = new Group(outline, core);
        // Invisible fixed bounds keep every glyph optically aligned without stretching its paths.
        javafx.scene.shape.Rectangle bounds = new javafx.scene.shape.Rectangle(24, 24);
        bounds.setFill(javafx.scene.paint.Color.TRANSPARENT);
        Group art = new Group(bounds, drawing);
        var scale = new javafx.scene.transform.Scale(1, 1, 0, 0);
        scale.xProperty().bind(javafx.beans.binding.Bindings.divide(size, 24));
        scale.yProperty().bind(scale.xProperty());
        art.getTransforms().add(scale);
        // The wrapper exposes the transformed bounds to StackPane's centering calculation.
        StackPane canvas = new StackPane(new Group(art));
        canvas.minWidthProperty().bind(size);
        canvas.minHeightProperty().bind(size);
        canvas.prefWidthProperty().bind(size);
        canvas.prefHeightProperty().bind(size);
        canvas.maxWidthProperty().bind(size);
        canvas.maxHeightProperty().bind(size);
        canvas.setMouseTransparent(true);
        return canvas;
    }

    private static SVGPath path(String data) {
        SVGPath path = new SVGPath();
        path.setContent(data);
        path.setFill(null);
        path.setStrokeWidth(1.8);
        path.setStrokeLineCap(javafx.scene.shape.StrokeLineCap.ROUND);
        path.setStrokeLineJoin(javafx.scene.shape.StrokeLineJoin.ROUND);
        return path;
    }

    private static Glyph glyph(String name) {
        return switch (name) {
            case "pin" -> blue("M8 3 H16 M9 3 V10 L6 15 H18 L15 10 V3", "M12 15 V22");
            case "check" -> teal("M12 3 A9 9 0 1 0 12.01 3", "M7 12 L10 15 L17 8");
            case "warning" -> new Glyph("M12 3 L22 21 H2 Z", "M12 9 V14 M12 18 H12.1", "#dc9825");
            case "star" -> blue("M12 2 L15 8 L22 9 L17 14 L18 21 L12 18 L6 21 L7 14 L2 9 L9 8 Z", "M12 9 V14");
            case "flag" -> blue("M5 22 V3 H13 L15 5 H21 V15 H13 L11 13 H5", "M8 7 H11");
            case "search" -> blue("M10 3 A7 7 0 1 0 10.01 3 M15 15 L22 22", "M7 10 H13");
            case "clock" -> blue("M12 2 A10 10 0 1 0 12.01 2", "M12 6 V12 L16 15");
            case "tab" -> blue("M3 20 V6 Q3 3 6 3 H18 Q21 3 21 6 V20", "M8 12 H16 M12 8 V16");
            case "shell", "terminal" -> blue("M5 3 H19 Q21 3 21 5 V19 Q21 21 19 21 H5 Q3 21 3 19 V5 Q3 3 5 3", "M7 8 L11 12 L7 16 M13 16 H17");
            // The local shell's terminal with its prompt in Git's orange: a Git Bash tab.
            // PowerShell's slanted logo panel around its prompt.
            case "powershell" -> new Glyph("M7 4 H22 L17 20 H2 Z", "M8 8.5 L12 12 L7 15.5 M11.5 15.5 H15", "#5391fe");
            // A classic console window showing the C:\ drive prompt: the Command Prompt.
            case "cmd" -> teal("M3 4 H21 V20 H3 Z M3 8 H21", "M10 11.5 Q6.5 11 6.5 14 Q6.5 17 10 16.5 M12.5 12.5 V12.6 M12.5 16 V16.1 M15 11 L18 17");
            case "gitBash" -> new Glyph("M5 3 H19 Q21 3 21 5 V19 Q21 21 19 21 H5 Q3 21 3 19 V5 Q3 3 5 3", "M7 8 L11 12 L7 16 M13 16 H17", "#f05133");
            case "sftp" -> teal("M3 7 V5 Q3 3 5 3 H10 L13 6 H19 Q21 6 21 8 V19 Q21 21 19 21 H5 Q3 21 3 19 Z", "M7 11 H17 L14 8 M17 16 H7 L10 19");
            case "ai" -> new Glyph("M9 4 Q5 2 5 7 Q1 8 4 12 Q1 16 5 18 Q5 23 10 20 M15 4 Q19 2 19 7 Q23 8 20 12 Q23 16 19 18 Q19 23 14 20", "M12 3 V21 M8 8 H12 M12 15 H17 M8 17 V13 H12 M16 6 V10 H12", "#a56ae6");
            case "jobs" -> new Glyph("M12 21 H5 Q3 21 3 19 V6 Q3 4 5 4 H18 Q20 4 20 6 V10 M3 9 H20 M7 2 V6 M16 2 V6 M7 13 H9 M7 17 H9 M16 12 A5 5 0 1 0 16.01 12", "M17 15 V18 H20", "#dc9825");
            case "sessionProcesses" -> teal("M3 4 H21 V18 H3 Z M9 21 H15 M12 18 V21", "M6 11 H9 L11 8 L14 14 L16 11 H18");
            case "journal", "logging" -> teal("M7 3 H20 V21 H7 Q4 21 4 18 V6 Q4 3 7 3 Z M8 3 V21 M2 7 H5 M2 12 H5 M2 17 H5", "M13 3 V11 L16 9 L19 11 V3");
            case "gear" -> blue("M9 3 H15 L16 6 L19 5 L22 10 L19 12 L22 14 L19 19 L16 18 L15 21 H9 L8 18 L5 19 L2 14 L5 12 L2 10 L5 5 L8 6 Z", "M12 8 A4 4 0 1 0 12.01 8");
            case "server" -> blue("M5 3 H19 Q21 3 21 5 V9 Q21 11 19 11 H5 Q3 11 3 9 V5 Q3 3 5 3 M5 13 H19 Q21 13 21 15 V19 Q21 21 19 21 H5 Q3 21 3 19 V15 Q3 13 5 13", "M16 7 H17 M16 17 H17");
            // Two linked servers with a list of saved entries: the Connection Manager.
            case "connectionManager" -> blue("M3 3 H13 V9 H3 Z M3 15 H13 V21 H3 Z M8 9 V15", "M6 6 H7 M6 18 H7 M16 5 H21 M16 12 H21 M16 19 H21");
            case "group" -> blue("M8 2 H19 V10 H8 Z M2 12 H12 V21 H2 Z M15 13 H23 V21 H15 Z", "M15 6 H16 M8 16 H9 M19 17 H20");
            case "font" -> blue("M3 17 L8 4 L13 17 M5 12 H11 M16 10 Q22 7 22 12 V17 M22 13 Q15 11 16 16 Q18 19 22 15", "M4 21 H20");
            case "colors" -> blue("M12 3 C1 3 0 17 8 20 C13 23 11 17 16 17 C24 18 24 3 12 3 Z M7 8 H7.1 M13 6 H13.1 M18 9 H18.1", "M7 14 A1 1 0 1 0 7.01 14");
            case "keyboard" -> blue("M3 5 H21 V19 H3 Z M6 9 H7 M10 9 H11 M14 9 H15 M18 9 H18.1 M6 13 H7 M10 13 H11 M6 16 H14", "M15 13 H18 V16 H15 Z");
            case "security" -> blue("M12 2 L21 6 V12 Q21 18 12 22 Q3 18 3 12 V6 Z", "M9 12 V10 A3 3 0 0 1 15 10 V12 M8 12 H16 V17 H8 Z");
            case "privacy" -> new Glyph("M2 12 Q12 1 22 12 Q12 23 2 12 Z", "M12 8 A4 4 0 1 0 12.01 8 M4 21 L21 3", "#a56ae6");
            case "language" -> blue("M12 2 A10 10 0 1 0 12.01 2 M2 12 H22 M12 2 C5 7 5 17 12 22 C19 17 19 7 12 2", "M8 7 H16 M8 17 H16");
            case "translation" -> teal("M2 4 H13 V15 H5 L2 18 Z M15 9 H22 V21 H12 V17", "M5 8 H10 M7 6 V8 M6 8 Q6 11 10 12 M10 8 Q10 11 5 12 M15 18 L17 12 L19 18 M16 16 H18");
            case "themes" -> new Glyph("M12 2 A10 10 0 1 0 12.01 2 M12 2 V22", "M16 6 V18 M19 9 V15", "#a56ae6");
            case "appearance" -> blue("M3 4 H21 V20 H3 Z M3 9 H21 M9 9 V20", "M13 13 H18 M13 16 H17");
            case "window" -> blue("M3 4 H21 V20 H3 Z M3 9 H21", "M6 7 H7 M10 7 H11 M14 7 H15");
            case "video" -> new Glyph("M3 4 H21 V20 H3 Z M7 4 V20 M17 4 V20 M3 9 H7 M3 15 H7 M17 9 H21 M17 15 H21", "M10 9 L14 12 L10 15 Z", "#a56ae6");
            // A document with text lines and a folded corner: the terminal log files.
            case "logfile" -> teal("M6 3 H14 L19 8 V21 H6 Z M14 3 V8 H19", "M9 12 H16 M9 15 H16 M9 18 H13");
            case "backup" -> teal("M3 8 H21 V21 H3 Z M2 3 H22 V8 H2 Z", "M8 13 H16 M12 10 V18 M9 15 L12 18 L15 15");
            case "export" -> teal("M13 3 H5 V21 H19 V13", "M10 14 L21 3 M15 3 H21 V9");
            case "updates" -> blue("M20 9 A8 8 0 0 0 6 5 L3 8 M3 15 A8 8 0 0 0 17 19 L21 16", "M3 3 V8 H8 M16 16 H21 V21");
            case "resources" -> teal("M6 6 H18 V18 H6 Z M3 8 H6 M3 12 H6 M3 16 H6 M18 8 H21 M18 12 H21 M18 16 H21 M8 3 V6 M12 3 V6 M16 3 V6 M8 18 V21 M12 18 V21 M16 18 V21", "M10 10 H14 V14 H10 Z");
            case "editor" -> blue("M3 3 H17 L21 7 V21 H3 Z M17 3 V7 H21", "M8 10 L5 13 L8 16 M16 10 L19 13 L16 16 M13 9 L11 18");
            case "snippetEditor" -> teal("M6 2 H20 V18 M3 6 H16 V22 H3 Z", "M8 10 L5 14 L8 18 M11 10 L14 14 L11 18");
            case "separator" -> blue("M12 3 V21", "M12 10 V14");
            case "add" -> blue("M12 3 A9 9 0 1 0 12.01 3", "M7 12 H17 M12 7 V17");
            // Connection Manager: a plug with its cable, to connect.
            case "connect" -> blue("M9 2 V7 M15 2 V7 M6 7 H18 V11 Q18 16 12 16 Q6 16 6 11 Z", "M12 16 V18.5 Q12 21.5 15 21.5 H19");
            // A server with a plus at its lower half: a new connection.
            case "addServer" -> teal("M5 3 H19 Q21 3 21 5 V9 Q21 11 19 11 H5 Q3 11 3 9 V5 Q3 3 5 3 M12 21 H5 Q3 21 3 19 V15 Q3 13 5 13 H12 M16 7 H17", "M18 14 V22 M14 18 H22");
            case "edit" -> blue("M4 20 L5 15 L15.5 4.5 Q17 3 18.5 4.5 L19.5 5.5 Q21 7 19.5 8.5 L9 19 Z", "M13.5 6.5 L17.5 10.5 M14 20.5 H20");
            case "duplicate" -> teal("M8 8 H20 V20 H8 Z M16 8 V4 H4 V16 H8", "M14 11 V17 M11 14 H17");
            case "delete" -> new Glyph("M4 6 H20 M9 6 V3.5 H15 V6 M6 6 L7 21 H17 L18 6", "M10 10 V17 M14 10 V17", "#e5534b");
            // A bin with an arrow coming out: the teamwork recycle bin.
            case "restore" -> teal("M4 6 H20 M9 6 V3.5 H15 V6 M6 6 L7 21 H17 L18 6", "M9 14.5 L12 11.5 L15 14.5 M12 11.5 V18");
            case "folder" -> new Glyph(FOLDER, "M3 10 H21", "#dc9825");
            case "folderAdd" -> teal(FOLDER, "M12 10.5 V17.5 M8.5 14 H15.5");
            // A text field split by a text cursor.
            case "rename" -> blue("M14 7 H20 Q21 7 21 8 V16 Q21 17 20 17 H14 M10 17 H4 Q3 17 3 16 V8 Q3 7 4 7 H10", "M12 3 V21 M9.5 3 H14.5 M9.5 21 H14.5");
            case "importData" -> teal(TRAY, "M12 3 V15 M7.5 10.5 L12 15 L16.5 10.5");
            case "exportData" -> teal(TRAY, "M12 15 V3 M7.5 7.5 L12 3 L16.5 7.5");
            case "undo" -> blue("M5 9 H15 A5.5 5.5 0 0 1 15 20 H9", "M9 4.5 L4.5 9 L9 13.5");
            case "teamwork" -> teal("M9 4 A3.5 3.5 0 1 0 9.01 4 M2.5 20 Q2.5 14 9 14 Q15.5 14 15.5 20", "M15.5 4.5 A3 3 0 0 1 15.5 10.5 M18 14.3 Q21.5 15.5 21.5 20");
            case "sync" -> teal("M20 9 A8 8 0 0 0 6 5 L3 8 M3 15 A8 8 0 0 0 17 19 L21 16", "M3 3 V8 H8 M16 16 H21 V21");
            case "tag" -> new Glyph("M3 4 Q3 3 4 3 H11 L21 13 L13 21 L3 11 Z", "M7.5 6 A1.5 1.5 0 1 0 7.51 6", "#dc9825");
            // A server below roaming waves: Mosh.
            case "mosh" -> new Glyph("M5 12 H19 Q21 12 21 14 V19 Q21 21 19 21 H5 Q3 21 3 19 V14 Q3 12 5 12 M16 16.5 H17", "M6.5 6.5 Q12 1.5 17.5 6.5 M9 9 Q12 6.5 15 9", "#a56ae6");
            // A laptop showing a prompt: a shell on this computer.
            // The face of a DE-9 plug, five pins over four: a serial-port connection.
            case "serial" -> new Glyph("M2.5 8 Q2.5 6.5 4 6.5 H20 Q21.5 6.5 21.5 8 L19.5 16.5 Q19.2 17.5 18 17.5 H6 Q4.8 17.5 4.5 16.5 Z",
                "M6.6 10.5 H7.4 M9.1 10.5 H9.9 M11.6 10.5 H12.4 M14.1 10.5 H14.9 M16.6 10.5 H17.4 M7.85 13.5 H8.65 M10.35 13.5 H11.15 M12.85 13.5 H13.65 M15.35 13.5 H16.15", "#dc9825");
            case "localShell" -> teal("M5 5 Q5 4 6 4 H18 Q19 4 19 5 V16 H5 Z M2.5 19.5 H21.5", "M8.5 8 L11 10 L8.5 12 M12.5 12 H15.5");
            // Two hosts bridged over a third: the hop through a jump server.
            case "jump" -> new Glyph("M2 16 H7 V21 H2 Z M17 16 H22 V21 H17 Z M9.5 3 H14.5 V8 H9.5 Z", "M4.5 16 Q4.5 5.5 9.5 5.5 M14.5 5.5 Q19.5 5.5 19.5 13.5 M18 12 L19.5 14 L21 12", "#dc9825");
            case "tunnel" -> teal("M2 21 H22 M3.5 21 V12 A8.5 8.5 0 0 1 20.5 12 V21", "M8 21 V15 A4 4 0 0 1 16 15 V21");
            // A shield around a sealed box: session isolation.
            case "isolation" -> new Glyph("M12 2 L20 5.5 V12 Q20 18 12 22 Q4 18 4 12 V5.5 Z", "M8.5 9.5 H15.5 V15.5 H8.5 Z", "#a56ae6");
            case "incognito" -> new Glyph("M3 11 H21 M6 11 L8.5 4 H15.5 L18 11", "M4.5 16.5 A2.75 2.75 0 1 0 10 16.5 A2.75 2.75 0 1 0 4.5 16.5 M14 16.5 A2.75 2.75 0 1 0 19.5 16.5 A2.75 2.75 0 1 0 14 16.5 M10 16.5 Q12 15 14 16.5", "#a56ae6");
            case "hostKey" -> new Glyph("M7 10 A5 5 0 1 0 7.01 10 M10.5 11.5 L20 2", "M17 5 L19.5 7.5 M14 8 L16 10", "#dc9825");
            // A document with curly braces: the structured overview export (JSON, YAML, TOML, XML).
            case "exportOverview" -> teal(DOCUMENT, "M10.5 11 Q9 11 9 12.5 V13.2 Q9 14 8 14 Q9 14 9 14.8 V15.5 Q9 17 10.5 17 M14.5 11 Q16 11 16 12.5 V13.2 Q16 14 17 14 Q16 14 16 14.8 V15.5 Q16 17 14.5 17");
            // A document with a red arrow into it: export as PDF.
            case "exportPdf" -> new Glyph(DOCUMENT, "M12.5 10.5 V17.5 M9.5 14.5 L12.5 17.5 L15.5 14.5", "#e5534b");
            // A crossed-out circle: a connection the organization's server policy blocks.
            case "blocked" -> new Glyph("M12 3 A9 9 0 1 0 12.01 3", "M5.6 5.6 L18.4 18.4", "#e5534b");
            case "viewList" -> blue("M8.5 6 H21 M8.5 12 H21 M8.5 18 H21", "M3.5 6 H4.5 M3.5 12 H4.5 M3.5 18 H4.5");
            // Three linked nodes: the connection map.
            case "viewMap" -> blue("M6 3.5 A2.5 2.5 0 1 0 6.01 3.5 M18 9.5 A2.5 2.5 0 1 0 18.01 9.5 M7 15.5 A2.5 2.5 0 1 0 7.01 15.5", "M8.3 7.1 L15.7 10.9 M15.8 13.1 L9.3 16.9 M6.2 8.5 L6.8 15.5");
            default -> blue("M4 4 H20 V20 H4 Z", "M8 12 H16 M12 8 V16");
        };
    }

    private static final String FOLDER = "M3 7 V5 Q3 3 5 3 H10 L13 6 H19 Q21 6 21 8 V19 Q21 21 19 21 H5 Q3 21 3 19 Z";
    private static final String TRAY = "M4 14 V19 Q4 20 5 20 H19 Q20 20 20 19 V14";
    private static final String DOCUMENT = "M6 3 H14 L19 8 V21 H6 Z M14 3 V8 H19";

    private static Glyph blue(String outline, String core) { return new Glyph(outline, core, "#368af5"); }
    private static Glyph teal(String outline, String core) { return new Glyph(outline, core, "#13a8ad"); }
}
