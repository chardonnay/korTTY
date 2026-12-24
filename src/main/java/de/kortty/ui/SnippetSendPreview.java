package de.kortty.ui;

import de.kortty.core.SnippetOneLiner;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;
import java.util.LinkedHashMap;
import java.util.Map;

/** Resolve once per input change, then deliver exactly that snapshot to the chosen tab. */
final class SnippetSendPreview extends ScrollPane {
    private final ComboBox<TerminalTab> target = new ComboBox<>();
    private final Map<String, TextField> variables = new LinkedHashMap<>();
    private final TextArea arguments = new TextArea();
    private final TextArea preview = new TextArea();
    private final Label status = new Label();
    private final Button send = new Button(I18n.get("snippets.insertTerminal"));
    private final SnippetEditDialog editor;
    private final String source;
    private final MainWindow window;
    private String resolved;

    SnippetSendPreview(SnippetEditDialog editor) {
        this.editor = editor;
        source = editor.viewSource();
        window = editor.viewWindow();
        setId("snippet-send-preview");
        setFitToWidth(true);
        setFitToHeight(true);
        VBox fields = new VBox(7);
        fields.setPadding(new Insets(12));
        setContent(fields);
        var manager = editor.viewManager();
        if (manager == null) {
            fields.getChildren().add(new Label(SnippetWorkbenchViews.text("unavailable")));
            return;
        }
        target.setMaxWidth(Double.MAX_VALUE);
        target.setPromptText(I18n.get("snippets.noTerminalOpen"));
        target.setConverter(new StringConverter<>() {
            @Override public String toString(TerminalTab tab) { return tab == null ? "" : tab.getText(); }
            @Override public TerminalTab fromString(String value) { return null; }
        });
        if (window != null) {
            target.getItems().setAll(window.getOpenTerminalTabs());
            TerminalTab active = window.snippetInsertTarget(TerminalTab.class);
            if (target.getItems().contains(active)) target.setValue(active);
        }
        fields.getChildren().addAll(new Label(SnippetWorkbenchViews.text("target")), target);
        var store = SnippetTerminalSend.variableManager();
        for (String name : manager.declaredVariables(source, store)) {
            TextField field = new TextField(store.getValue(name));
            variables.put(name, field);
            Label label = new Label("${" + name + "}");
            label.setLabelFor(field);
            fields.getChildren().addAll(label, field);
            field.textProperty().addListener((o, a, b) -> refresh());
        }
        arguments.setPrefRowCount(2);
        arguments.setPromptText(I18n.get("snippets.insertTerminal.parameters.argumentsPrompt"));
        preview.setEditable(false);
        preview.setStyle("-fx-font-family: monospace;");
        preview.setWrapText(true);
        preview.setPrefRowCount(16);
        VBox.setVgrow(preview, javafx.scene.layout.Priority.ALWAYS);
        send.getStyleClass().add("accent");
        send.setMaxWidth(Double.MAX_VALUE);
        status.setWrapText(true);
        fields.getChildren().addAll(new Label(I18n.get("snippets.insertTerminal.parameters.arguments")), arguments,
            new Label(I18n.get("snippets.preview")), preview, status, send);
        target.valueProperty().addListener((o, a, b) -> updateTarget());
        send.setOnAction(e -> deliver());
        refresh();
    }

    private void refresh() {
        Map<String, String> values = new LinkedHashMap<>();
        variables.forEach((key, field) -> values.put(key, field.getText() == null ? "" : field.getText()));
        resolved = editor.viewManager().resolve(source, SnippetTerminalSend.variableManager(), values).text();
        preview.setText(resolved);
        updateTarget();
    }

    private void updateTarget() {
        send.setDisable(target.getValue() == null || resolved == null || resolved.isBlank());
        status.setText(target.getItems().isEmpty() ? I18n.get("snippets.noTerminalOpen") : "");
    }

    private void deliver() {
        TerminalTab tab = target.getValue();
        if (window == null || tab == null || window != editor.viewWindow() || !source.equals(editor.viewSource())) {
            status.setText(SnippetWorkbenchViews.text("unavailable"));
            send.setDisable(true);
            return;
        }
        var args = SnippetTerminalSend.parseArgumentLines(arguments.getText());
        String language = editor.viewLanguage();
        String payload = SnippetTerminalSend.buildOneLinerPayloadForTerminal(resolved, language,
            SnippetTerminalSend.bannerForName(editor.viewName()), args);
        if (payload == null) {
            status.setText(I18n.get(!args.isEmpty() && !SnippetOneLiner.isEmbeddedSupported(language)
                ? "snippets.insertTerminal.parameters.unsupported" : "snippets.insertTerminal.onelinerFailed"));
            return;
        }
        if (!SnippetTerminalSend.deliverPreview(window, tab, payload, language)) {
            status.setText(SnippetWorkbenchViews.text("unavailable"));
            send.setDisable(true);
        }
    }
}
