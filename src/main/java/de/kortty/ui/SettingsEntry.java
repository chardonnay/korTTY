package de.kortty.ui;

import javafx.beans.property.Property;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.ObservableValue;
import javafx.beans.value.WeakChangeListener;
import javafx.scene.control.*;
import javafx.scene.paint.Color;

import java.util.Objects;
import java.util.function.Consumer;

/** Additional editors share the existing form's draft. No second persistence path. */
final class SettingsEntry {
    final SettingsSection section;
    final String key;
    final String title;
    final Control source;
    final ObservableValue<?> value;
    final Object original;
    final Object standard;
    private final Consumer<Object> write;

    SettingsEntry(
            SettingsSection section, String key, String title, Control source, Object standard) {
        this.section = section;
        this.key = key;
        this.title = SettingsSearchBar.displayText(title);
        this.source = source;
        this.standard = standard;
        if (source instanceof Spinner<?> spinner) {
            value = spinner.valueProperty();
            write = setter(spinner.getValueFactory().valueProperty());
        } else if (source instanceof ComboBoxBase<?> combo) {
            value = combo.valueProperty();
            write = setter(combo.valueProperty());
        } else if (source instanceof Slider slider) {
            value = slider.valueProperty();
            write = setter(slider.valueProperty());
        } else if (source instanceof CheckBox check) {
            value = check.selectedProperty();
            write =
                    v -> {
                        if (!Objects.equals(check.isSelected(), v)) check.fire();
                    };
        } else if (source instanceof TextField field && !(field instanceof PasswordField)) {
            value = field.textProperty();
            write = setter(field.textProperty());
        } else {
            throw new IllegalArgumentException(key);
        }
        original = value.getValue();
    }

    // Only values captured from the same control or its typed defaults are restored.
    @SuppressWarnings("unchecked")
    private static <T> Consumer<Object> setter(Property<T> property) {
        return v -> {
            if (!property.isBound()) property.setValue((T) v);
        };
    }

    void set(Object v) {
        if (!source.isDisabled()) write.accept(v);
    }

    String unit() {
        return key.equals("toolbarIconSize") ? "px" : "MB";
    }

    boolean changed() {
        return !Objects.equals(original, value.getValue());
    }

    String format(Object v) {
        if (v == null) return "—";
        if (v instanceof Color c)
            return "#" + c.toString().substring(2, 8).toUpperCase(java.util.Locale.ROOT);
        if (v instanceof Boolean b) return b ? "✓" : "–";
        if (source instanceof ComboBox<?> box && box.getConverter() != null) return convert(box, v);
        if (source instanceof Slider && v instanceof Number n)
            return Math.round(n.doubleValue()) + " " + unit();
        return v.toString();
    }

    @SuppressWarnings("unchecked")
    private static <T> String convert(ComboBox<T> box, Object value) {
        return box.getConverter().toString((T) value);
    }

    private static <T> ComboBox<T> combo(ComboBox<T> source) {
        ComboBox<T> copy = new ComboBox<>(source.getItems());
        copy.setConverter(source.getConverter());
        copy.valueProperty().bindBidirectional(source.valueProperty());
        return copy;
    }

    // Search and the underlying view can display the same setting simultaneously.
    // The short-lived editor owns the listener, not the long-lived settings form.
    private static <T> void mirror(
            Control editor, ObservableValue<T> value, ChangeListener<T> listener) {
        editor.getProperties().put(SettingsEntry.class, listener);
        value.addListener(new WeakChangeListener<>(listener));
    }

    Control editor() {
        Control copy;
        if (source instanceof Spinner<?> spinner) {
            Spinner<?> number = new Spinner<>(spinner.getValueFactory());
            number.setEditable(spinner.isEditable());
            number.setPrefWidth(104);
            copy = number;
        } else if (source instanceof CheckBox check) {
            CheckBox toggle = new CheckBox();
            toggle.setSelected(check.isSelected());
            mirror(toggle, check.selectedProperty(), (o, a, b) -> toggle.setSelected(b));
            toggle.setOnAction(e -> {
                set(toggle.isSelected());
                toggle.setSelected(check.isSelected());
            });
            copy = toggle;
        } else if (source instanceof ColorPicker picker) {
            ColorPicker chip = new ColorPicker();
            chip.valueProperty().bindBidirectional(picker.valueProperty());
            copy = chip;
        } else if (source instanceof ComboBox<?> box) {
            copy = combo(box);
            copy.setPrefWidth(204);
        } else if (source instanceof Slider slider) {
            Spinner<Integer> number =
                    new Spinner<>(
                            (int) slider.getMin(), (int) slider.getMax(), (int) slider.getValue());
            mirror(
                    number,
                    slider.valueProperty(),
                    (o, a, b) -> number.getValueFactory().setValue(b.intValue()));
            number.valueProperty().addListener((o, a, b) -> slider.setValue(b));
            number.setPrefWidth(104);
            copy = number;
        } else {
            TextField field = new TextField();
            field.textProperty().bindBidirectional(((TextField) source).textProperty());
            copy = field;
        }
        copy.setAccessibleText(title);
        copy.setId("workspace-" + key);
        copy.disableProperty().bind(source.disabledProperty());
        if (source.getTooltip() != null)
            copy.setTooltip(new Tooltip(source.getTooltip().getText()));
        return copy;
    }
}
