package de.kortty.ui;

import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.TitledPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * One settings page. Each group owns its actual controls, including compound editors and hints. The
 * row counter may run across groups, but each group sizes its columns independently.
 */
final class SettingsForm extends VBox {
    private GridPane fields;
    private int firstRow;

    SettingsForm() {
        super(10);
        setPadding(new Insets(10));
        getStyleClass().add("settings-form");
    }

    /** Table and list editors use the remaining height for their own scrollable viewport. */
    static SettingsForm expanding(String titleKey, Node content, Node badge) {
        SettingsForm form = new SettingsForm();
        TitledPane group = form.block(titleKey, content);
        group.setCollapsible(false);
        group.setMaxHeight(Double.MAX_VALUE);
        VBox.setVgrow(group, Priority.ALWAYS);
        if (badge != null) group.setGraphic(badge);
        return form;
    }

    private TitledPane block(String titleKey, Node content) {
        TitledPane group =
                new TitledPane(SettingsSearchBar.displayText(I18n.get(titleKey)), content);
        group.getStyleClass().add("settings-block");
        group.setContentDisplay(ContentDisplay.RIGHT);
        group.setAnimated(false);
        group.setMaxWidth(Double.MAX_VALUE);
        getChildren().add(group);
        return group;
    }

    void section(String titleKey) {
        section(titleKey, true);
    }

    void section(String titleKey, boolean expanded) {
        newFields(titleKey).setExpanded(expanded);
    }

    void section(String titleKey, Hyperlink guide) {
        newFields(titleKey).setGraphic(guide);
    }

    private TitledPane newFields(String titleKey) {
        fields = new GridPane(12, 10);
        fields.getStyleClass().add("settings-fields");
        firstRow = -1;
        return block(titleKey, fields);
    }

    void add(Node control, int column, int row) {
        add(control, column, row, 1, 1);
    }

    void add(Node control, int column, int row, int width, int height) {
        if (firstRow < 0) firstRow = row;
        if (control instanceof CheckBox check) {
            check.setWrapText(true);
            check.setMinHeight(Region.USE_PREF_SIZE);
        } else if (control instanceof Label label) {
            label.setWrapText(true);
            label.setMinHeight(Region.USE_PREF_SIZE);
        }
        if (column == 1) GridPane.setHgrow(control, Priority.ALWAYS);
        // Keep the first column for opt-in favorite buttons, outside any disabled editor.
        fields.add(control, column + 1, row - firstRow, width, height);
    }
}
