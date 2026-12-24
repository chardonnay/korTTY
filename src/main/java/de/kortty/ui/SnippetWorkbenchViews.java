package de.kortty.ui;

import de.kortty.core.SnippetAnalysisRecord;
import de.kortty.core.SnippetDiagramSupport;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/** Per-tab presentation state. The live Monaco page never changes parent. */
final class SnippetWorkbenchViews extends VBox {
    enum Mode { EDITOR, ANALYSIS, COMPARE, SEND, FLOW }

    final ToolBar navigation = new ToolBar();
    private final ToggleGroup group = new ToggleGroup();
    private final ToggleButton details = new ToggleButton();
    private final ToggleButton analysis;
    private final SnippetEditDialog editor;
    private final VBox code;
    private final ScrollPane inspector;
    private final HBox row;
    private Mode mode = Mode.EDITOR;
    private SnippetDiagramView graph;
    private SnippetAiDiffPane comparison;
    private boolean reviewing;
    private boolean full;
    private boolean manualDetails;
    private Runnable onChange = () -> {};

    SnippetWorkbenchViews(SnippetEditDialog editor, VBox code, VBox fields, Label placeholders) {
        this.editor = editor;
        this.code = code;
        navigation.setMinWidth(0);
        navigation.setStyle("-fx-background-color: transparent; -fx-padding: 3;");
        code.setPrefWidth(0);
        navigation.setId("snippet-views");
        add(Mode.EDITOR, "editor", "editor");
        analysis = add(Mode.ANALYSIS, "analysis", "sessionProcesses");
        add(Mode.COMPARE, "compare", "duplicate");
        add(Mode.SEND, "send", "terminal");
        add(Mode.FLOW, "flow", "viewMap");
        details.getStyleClass().add("button");
        details.setGraphic(ToolbarIcons.create("appearance", details.textFillProperty(), 17));
        details.setTooltip(new Tooltip(text("properties")));
        details.setAccessibleText(text("properties"));
        details.setId("snippet-properties-toggle");
        details.setSelected(true);
        details.setOnAction(e -> {
            manualDetails = true;
            if (!editing()) {
                details.setSelected(true);
                select(Mode.EDITOR);
            }
            updateInspector();
        });
        navigation.getItems().addAll(new Separator(), details);
        Label heading = new Label(text("properties"));
        heading.setStyle("-fx-font-weight: bold; -fx-font-size: 1.12em;");
        Region space = new Region();
        HBox.setHgrow(space, Priority.ALWAYS);
        Button close = new Button("×");
        close.setAccessibleText(I18n.get("dialog.close"));
        close.setOnAction(e -> details.fire());
        HBox header = new HBox(6, heading, space, close);
        header.setAlignment(Pos.CENTER_LEFT);
        fields.getChildren().addFirst(header);
        placeholders.setStyle("-fx-opacity: 0.85;");
        fields.getChildren().add(placeholders);
        inspector = scroll(fields);
        inspector.setId("snippet-properties");
        inspector.setPrefWidth(300);
        inspector.setMinWidth(190);
        inspector.setMaxWidth(340);
        row = new HBox(6, code, inspector);
        row.setMinSize(0, 0);
        VBox.setVgrow(row, Priority.ALWAYS);
        getChildren().add(row);
        setMinSize(0, 0);
        widthProperty().addListener((o, a, b) -> {
            if (!manualDetails && b.doubleValue() > 0 && editing()) {
                details.setSelected(b.doubleValue() >= 680);
                updateInspector();
            }
        });
        selectButton();
    }

    static String text(String key) { return I18n.get("snippets.workspace.view." + key); }

    static ScrollPane scroll(Region content) {
        ScrollPane pane = new ScrollPane(content);
        pane.setFitToWidth(true);
        pane.setMinSize(0, 0);
        return pane;
    }

    private ToggleButton add(Mode target, String key, String icon) {
        ToggleButton button = new ToggleButton(text(key));
        button.setId("snippet-view-" + key);
        button.getStyleClass().add("button");
        button.setGraphic(ToolbarIcons.create(icon, button.textFillProperty(), 16));
        button.setToggleGroup(group);
        button.setUserData(target);
        button.setOnAction(e -> select(target));
        navigation.getItems().add(button);
        return button;
    }

    boolean wantsWidth() { return !full && (reviewing || mode != Mode.EDITOR); }
    boolean editing() { return mode == Mode.EDITOR && !reviewing && !full; }
    void onChange(Runnable callback) { onChange = callback; }

    private void updateInspector() {
        boolean visible = editing() && details.isSelected();
        inspector.setManaged(visible);
        inspector.setVisible(visible);
    }

    private void selectButton() {
        Mode selected = reviewing ? Mode.COMPARE : full ? Mode.ANALYSIS : mode;
        for (Toggle toggle : group.getToggles()) {
            ToggleButton button = (ToggleButton) toggle;
            boolean active = button.getUserData() == selected;
            button.setSelected(active);
            button.setStyle(active ? "-fx-font-weight: bold; -fx-underline: true;" : "-fx-background-color: transparent;");
        }
        updateInspector();
        onChange.run();
    }

    void select(Mode target) {
        if (reviewing) return;
        if (full) editor.closeFullAnalysis();
        clearExtra();
        mode = target;
        editor.showViewTools(editing());
        selectButton();
        switch (mode) {
            case EDITOR -> { }
            case ANALYSIS -> showFindings();
            case COMPARE -> {
                comparison = new SnippetAiDiffPane(text("baseline"), editor.viewBaseline(),
                    editor.viewSource(), editor.viewLanguage(), null, false);
                comparison.setHeading(text("compare"));
                comparison.setMinSize(0, 0);
                VBox.setVgrow(comparison, Priority.ALWAYS);
                row.setVisible(false);
                row.setManaged(false);
                getChildren().add(comparison);
                javafx.application.Platform.runLater(() -> {
                    if (comparison != null) comparison.fitSummaryHeight();
                });
            }
            case SEND -> side(new SnippetSendPreview(editor));
            case FLOW -> showFlow();
        }
    }

    private void side(Region panel) {
        panel.setMinSize(0, 0);
        panel.prefWidthProperty().bind(row.widthProperty().multiply(0.43));
        row.getChildren().add(panel);
    }

    void refreshAnalysis() {
        var record = editor.viewRecord();
        int count = record == null ? 0 : record.improvements().size();
        analysis.setText(text("analysis") + (count > 0 ? "  " + count : ""));
        if (mode == Mode.ANALYSIS) showFindings();
    }

    private void showFindings() {
        var record = editor.viewRecord();
        Button open = new Button(I18n.get("snippets.ai.code.review"));
        open.setOnAction(e -> editor.openFullAnalysis());
        Label title = new Label(I18n.get("snippets.ai.analysis.title"));
        title.setStyle("-fx-font-weight: bold;");
        FlowPane header = new FlowPane(12, 4, title, open);
        VBox drawer = new VBox(6, header);
        drawer.setPadding(new Insets(8));
        drawer.setId("snippet-findings");
        if (record == null || record.improvements().isEmpty()) {
            drawer.getChildren().add(new Label(record == null ? text("empty") : I18n.get("snippets.ai.analysis.improvements.empty")));
        } else {
            boolean stale = !record.source().sha256().equals(SnippetDiagramSupport.contentHash(editor.viewSource()));
            ListView<SnippetAnalysisRecord.Finding> list = new ListView<>();
            list.setPrefHeight(110);
            list.setMinHeight(42);
            list.getItems().setAll(record.improvements());
            list.setCellFactory(v -> new ListCell<>() {
                @Override protected void updateItem(SnippetAnalysisRecord.Finding item, boolean empty) {
                    super.updateItem(item, empty);
                    setText(empty || item == null ? null : item.severity() + "    " + item.title()
                        + (item.line() == null ? "" : "    " + I18n.get("snippets.structure.line", item.line())));
                }
            });
            Label hint = new Label();
            hint.setWrapText(true);
            hint.setMaxHeight(58);
            list.getSelectionModel().selectedItemProperty().addListener((o, old, finding) -> {
                if (finding == null) return;
                hint.setText(stale ? I18n.get("snippets.ai.analysis.report.meta.stale") : finding.recommendation());
                hint.setTooltip(new Tooltip(finding.detail() + System.lineSeparator() + finding.recommendation()));
                if (!stale && finding.line() != null && finding.line() > 0) editor.viewLine(finding.line(), finding.line());
            });
            drawer.getChildren().addAll(list, hint);
        }
        if (getChildren().size() == 1) getChildren().add(drawer);
        else getChildren().set(1, drawer);
    }

    private void showFlow() {
        var record = editor.viewRecord();
        var diagram = record == null ? null : record.diagram();
        String source = editor.viewSource();
        String language = editor.viewLanguage();
        graph = new SnippetDiagramView(() -> CompletableFuture.supplyAsync(() -> {
            if (diagram != null && !diagram.mermaid().isBlank() && !diagram.isStale(source) && record.source().sha256().equals(SnippetDiagramSupport.contentHash(source))) {
                return new SnippetDiagramView.DiagramSource(diagram.mermaid(), source,
                    diagram.codeReferences().stream().map(r -> new SnippetDiagramSupport.SourceCodeReference(
                        r.nodeId(), r.label(), r.startLine(), r.endLine())).toList());
            }
            return new SnippetDiagramView.DiagramSource(
                SnippetDiagramSupport.buildFallbackLogicalStructureMermaid(source, language), source, List.of());
        }), false, target -> editor.viewLine(target.startLine(), target.endLine()));
        graph.makeOptionsCollapsible(false, ignored -> {});
        side(graph);
        graph.loadIfNeeded();
    }

    void fullAnalysis(boolean shown) {
        full = shown;
        if (shown) {
            clearExtra();
            mode = Mode.EDITOR;
        }
        editor.showViewTools(editing());
        selectButton();
    }

    void review(boolean shown) {
        reviewing = shown;
        navigation.setDisable(shown);
        if (shown) {
            clearExtra();
            mode = Mode.EDITOR;
        }
        editor.showViewTools(editing());
        selectButton();
    }

    void contentChanged() {
        if (mode == Mode.FLOW || mode == Mode.SEND || mode == Mode.COMPARE) select(Mode.EDITOR);
    }

    private void clearExtra() {
        if (graph != null) { graph.dispose(); graph = null; }
        if (comparison != null) { comparison.dispose(); comparison = null; }
        if (row.getChildren().size() > 2) {
            Region extra = (Region) row.getChildren().remove(2);
            extra.prefWidthProperty().unbind();
        }
        getChildren().remove(1, getChildren().size());
        row.setManaged(true);
        row.setVisible(true);
    }

    void dispose() {
        onChange = () -> {};
        clearExtra();
    }
}
