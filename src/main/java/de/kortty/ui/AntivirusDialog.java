package de.kortty.ui;

import de.kortty.antivirus.ScanAction;
import de.kortty.antivirus.ScanResult;
import de.kortty.antivirus.Scanners;
import de.kortty.model.AntivirusSettings;
import de.kortty.policy.AntivirusPolicy;
import de.kortty.policy.PolicyManager;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Window;
import javafx.util.StringConverter;
import java.util.EnumMap;
import java.util.List;

import static de.kortty.ui.I18n.get;

/** Two-step setup. No installation, signature download or test runs on the JavaFX thread. */
final class AntivirusDialog extends Dialog<AntivirusSettings> {
    private final AntivirusPolicy policy = PolicyManager.effective().antivirus();
    private final AntivirusSettings draft;
    private final ComboBox<String> scanner = new ComboBox<>();
    private final CheckBox enabled = new CheckBox(get("antivirus.enable"));
    private final CheckBox updates = new CheckBox(get("antivirus.update"));
    private final CheckBox abort = new CheckBox(get("antivirus.abort"));
    private final ComboBox<String> errors = new ComboBox<>();
    private final EnumMap<ScanAction, CheckBox> actions = new EnumMap<>(ScanAction.class);
    private final Label result = text("");
    private final Button test = new Button(get("antivirus.test"));
    private final Button install = new Button(get("antivirus.install"));
    private final Button next = new Button(get("antivirus.next"));
    private final VBox setup = new VBox(14);
    private final VBox rules = new VBox(12);
    private final ButtonType save = new ButtonType(get("settings.save"), ButtonBar.ButtonData.OK_DONE);
    private List<String> detected;
    private boolean passed;
    private boolean busy;

    AntivirusDialog(Window owner, AntivirusSettings settings) {
        this(owner, settings, Scanners.available());
    }

    AntivirusDialog(Window owner, AntivirusSettings settings, List<String> providers) {
        initOwner(owner);
        setTitle(get("antivirus.title"));
        setResizable(true);
        draft = new AntivirusSettings(settings);
        policy.apply(draft);
        var pane = getDialogPane();
        pane.getButtonTypes().setAll(save, ButtonType.CANCEL);
        pane.setPrefWidth(595);
        enabled.setId("av-enable");
        enabled.setSelected(!draft.isPromptDismissed() || draft.isEnabled());
        if (policy.disabled()) enabled.setSelected(false);
        lock(enabled, policy.required() || policy.disabled());
        updates.setSelected(draft.isAutoUpdate());
        lock(updates, policy.forceUpdate());
        abort.setSelected(draft.isAbortBatch());
        lock(abort, policy.batchManaged());
        scanner.setId("av-scanner");
        scanner.setMaxWidth(Double.MAX_VALUE);
        scanner.setConverter(new StringConverter<>() {
            public String fromString(String value) { return value; }
            public String toString(String value) {
                if (value == null) return "";
                return switch (value) {
                    case "auto" -> get("antivirus.auto");
                    case "amsi" -> "Windows AMSI";
                    case "eset" -> "ESET Endpoint";
                    case "sophos" -> "Sophos";
                    case "avast" -> "Avast Business";
                    case "withsecure" -> "WithSecure Elements";
                    default -> "ClamAV";
                };
            }
        });
        scanner.getItems().add("auto");
        detected = providers.stream().filter(policy::allowedScanner).toList();
        scanner.getItems().addAll(detected);
        // Keep a saved but currently unavailable selection until the user explicitly changes it.
        if (!scanner.getItems().contains(draft.getScanner())) scanner.getItems().add(draft.getScanner());
        scanner.setValue(draft.getScanner());
        result.setId("av-result");
        test.setId("av-test");
        next.setId("av-next");
        test.setOnAction(e -> run(false));
        install.setOnAction(e -> {
            var confirm = new Alert(Alert.AlertType.CONFIRMATION, get("antivirus.installInfo"),
                ButtonType.CANCEL, ButtonType.OK);
            confirm.initOwner(pane.getScene().getWindow());
            confirm.setHeaderText(get("antivirus.install"));
            DialogThemeHelper.applyTheme(confirm);
            if (confirm.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK) run(true);
        });
        next.setOnAction(e -> page(true));
        var back = new Button(get("antivirus.back"));
        back.setOnAction(e -> page(false));
        var tools = new FlowPane(10, 8, test, install);
        setup.getChildren().addAll(text(get("antivirus.intro")), scanner, tools, result, updates, next);
        for (var action : ScanAction.values()) {
            var check = new CheckBox(get("antivirus.action." + action.name()));
            check.setSelected(draft.isScanEnabled(action));
            check.setId("av-" + action.name());
            lock(check, policy.managed(action));
            actions.put(action, check);
            check.selectedProperty().addListener((o, old, val) -> refresh());
        }
        var grid = new GridPane(18, 8);
        int i = 0;
        for (CheckBox check : actions.values()) {
            check.setWrapText(true);
            grid.add(check, i % 2, i / 2);
            i++;
        }
        errors.getItems().setAll("block", "ask", "warn");
        errors.setConverter(new StringConverter<>() {
            public String fromString(String value) { return value; }
            public String toString(String value) { return value == null ? "" : get("antivirus." + value); }
        });
        errors.setValue(draft.getOnError());
        lock(errors, policy.forceBlock());
        rules.getChildren().addAll(grid, new Separator(), new Label(get("antivirus.errors")), errors,
            abort, text(get("antivirus.alwaysBlock")), back);
        var pages = new StackPane(setup, rules);
        pages.setAlignment(Pos.TOP_LEFT);
        pages.setMinHeight(288);
        var body = new VBox(14, enabled, pages);
        if (policy.required() || policy.disabled() || !policy.allowInstall() || policy.forceUpdate()
                || policy.batchManaged() || policy.forceBlock() || !policy.allowedScanners().equals(AntivirusSettings.SCANNERS)) {
            body.getChildren().add(text(get("policy.managedByOrg", "")));
        }
        body.setPadding(new Insets(8));
        pane.setContent(body);
        enabled.selectedProperty().addListener((o, old, val) -> refresh());
        scanner.valueProperty().addListener((o, old, val) -> reset());
        setOnCloseRequest(e -> { if (busy) e.consume(); });
        setResultConverter(choice -> {
            if (choice != save || busy || (enabled.isSelected() && !passed)) return null;
            draft.setEnabled(enabled.isSelected());
            draft.setPromptDismissed(true);
            draft.setScanner(scanner.getValue());
            draft.setAutoUpdate(updates.isSelected());
            draft.setAbortBatch(abort.isSelected());
            draft.setOnError(errors.getValue());
            actions.forEach((action, check) -> draft.setScanEnabled(action, check.isSelected()));
            policy.apply(draft);
            return draft;
        });
        page(false);
        reset();
    }

    private static Label text(String value) {
        Label label = new Label(value);
        label.setWrapText(true);
        label.setMinHeight(Region.USE_PREF_SIZE);
        return label;
    }

    private static void lock(Control control, boolean managed) {
        if (managed) {
            control.setDisable(true);
            control.setTooltip(new Tooltip(get("policy.managedByOrg", "")));
        }
    }

    private String selected() {
        return "auto".equals(scanner.getValue())
            ? detected.stream().findFirst().orElse(null)
            : detected.contains(scanner.getValue()) ? scanner.getValue() : null;
    }

    private void page(boolean second) {
        setHeaderText(get(second ? "antivirus.step2" : "antivirus.step1"));
        setup.setVisible(!second);
        rules.setVisible(second);
        refresh();
    }

    private void reset() {
        passed = false;
        String id = selected();
        result.setText(id == null ? get("antivirus.unavailable")
            : get("antivirus.selected", scanner.getConverter().toString(id)));
        refresh();
    }

    private void refresh() {
        boolean off = !enabled.isSelected();
        enabled.setDisable(busy || policy.required() || policy.disabled());
        setup.setDisable(busy || off);
        rules.setDisable(off);
        scanner.setDisable(detected.isEmpty());
        test.setDisable(selected() == null);
        install.setVisible(policy.allowInstall() && !detected.contains("clamav"));
        install.setManaged(install.isVisible());
        updates.setDisable(policy.forceUpdate() || !"clamav".equals(selected()));
        next.setDisable(!passed);
        boolean noSelection = actions.values().stream().noneMatch(CheckBox::isSelected);
        getDialogPane().lookupButton(save).setDisable(busy || (!off && (!passed || setup.isVisible() || noSelection)));
        getDialogPane().lookupButton(ButtonType.CANCEL).setDisable(busy);
    }

    private void run(boolean installing) {
        String id = installing ? "clamav" : selected();
        if (busy || !policy.allowedScanner(id) || (installing && !policy.allowInstall())) return;
        busy = true;
        result.setText(get("antivirus.working"));
        refresh();
        boolean update = "clamav".equals(id) && (installing || updates.isSelected());
        Thread.startVirtualThread(() -> {
            try {
                String error = installing ? Scanners.installClamAv() : null;
                if (!installing && update) error = Scanners.updateClamAv();
                ScanResult outcome = error == null ? Scanners.test(id)
                    : new ScanResult(ScanResult.Status.UNCHECKED, error);
                var found = installing ? Scanners.available().stream().filter(policy::allowedScanner).toList() : null;
                Platform.runLater(() -> {
                    if (installing && found.contains(id)) {
                        detected = found;
                        if (!scanner.getItems().contains(id)) scanner.getItems().add(id);
                        scanner.setValue(id);
                    }
                    completed(installing && !found.contains(id) && outcome.status() == ScanResult.Status.CLEAN
                        ? new ScanResult(ScanResult.Status.UNCHECKED, get("antivirus.unavailable")) : outcome);
                });
            } catch (RuntimeException | LinkageError failure) {
                Platform.runLater(() -> completed(new ScanResult(ScanResult.Status.UNCHECKED,
                    failure.getClass().getSimpleName())));
            }
        });
    }

    void completed(ScanResult outcome) {
        busy = false;
        passed = outcome.status() == ScanResult.Status.CLEAN;
        result.setText(passed ? get("antivirus.passed") : get("antivirus.testFailed", outcome.detail()));
        refresh();
    }
}
