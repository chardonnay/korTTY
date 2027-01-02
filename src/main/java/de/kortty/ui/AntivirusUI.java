package de.kortty.ui;

import de.kortty.KorTTYApplication;
import de.kortty.antivirus.ScanResult;
import de.kortty.antivirus.Scanners;
import de.kortty.antivirus.VirusGuard;
import de.kortty.model.AntivirusSettings;
import de.kortty.policy.PolicyManager;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.Tooltip;
import javafx.stage.Window;

import java.io.IOException;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static de.kortty.ui.I18n.get;

/** Application lifecycle, notifications and modal decisions for the virus scanner. */
public final class AntivirusUI {
    private static final StringProperty status = new SimpleStringProperty();
    private static final StringProperty detail = new SimpleStringProperty();
    private static final AtomicBoolean updating = new AtomicBoolean();

    private AntivirusUI() {}

    static Button statusButton(KorTTYApplication app) {
        Button button = new Button();
        button.setId("antivirus-status");
        button.setMnemonicParsing(false);
        button.getStyleClass().add("antivirus-status");
        button.setStyle("-fx-padding: 1 7;");
        var tooltip = new Tooltip();
        tooltip.textProperty().bind(detail);
        button.setTooltip(tooltip);
        button.setOnAction(e -> configure(app, button.getScene().getWindow()));
        if (status.get() == null) refresh(app);
        button.textProperty().bind(status);
        return button;
    }

    private static void refresh(KorTTYApplication app) {
        var settings = app.getGlobalSettingsManager().getSettings().getAntivirus();
        detail.set(get("antivirus.configure"));
        status.set(get(settings.isEnabled() ? "antivirus.pending"
            : settings.isPromptDismissed() || PolicyManager.effective().antivirus().disabled()
                ? "antivirus.off" : "antivirus.notSet"));
    }

    public static void startup(KorTTYApplication app, Window owner) {
        var av = app.getGlobalSettingsManager().getSettings().getAntivirus();
        var policy = PolicyManager.effective().antivirus();
        if (policy.required() && !av.isPromptDismissed()) {
            configure(app, owner);
            if (!app.getGlobalSettingsManager().getSettings().getAntivirus().isPromptDismissed()) maintain(app, true);
        } else if (!policy.disabled() && !av.isPromptDismissed() && !av.isEnabled()) {
            Alert prompt = new Alert(Alert.AlertType.CONFIRMATION);
            prompt.initOwner(owner);
            prompt.setTitle(get("antivirus.title"));
            prompt.setHeaderText(get("antivirus.prompt"));
            prompt.setContentText(get("antivirus.intro"));
            ButtonType now = new ButtonType(get("antivirus.configure"), ButtonBar.ButtonData.OK_DONE);
            ButtonType later = new ButtonType(get("antivirus.later"), ButtonBar.ButtonData.CANCEL_CLOSE);
            ButtonType off = new ButtonType(get("antivirus.disable"), ButtonBar.ButtonData.NO);
            prompt.getButtonTypes().setAll(now, later, off);
            prompt.getDialogPane().lookupButton(off).setId("antivirus-keep-disabled");
            DialogThemeHelper.applyTheme(prompt);
            var choice = prompt.showAndWait().orElse(later);
            if (choice == now) configure(app, owner);
            if (choice == off) {
                av.setPromptDismissed(true);
                app.getGlobalSettingsManager().scheduleSave();
                refresh(app);
            }
        } else if (av.isEnabled()) {
            maintain(app, true);
        }
        // Avoid keeping a window alive, and re-read settings before each update.
        Thread.startVirtualThread(() -> {
            try {
                while (!Thread.currentThread().isInterrupted()) {
                    TimeUnit.HOURS.sleep(4);
                    maintain(app, false);
                }
            } catch (InterruptedException stopped) {
                Thread.currentThread().interrupt();
            }
        });
    }

    private static void maintain(KorTTYApplication app, boolean probe) {
        var av = app.getGlobalSettingsManager().getSettings().getAntivirus();
        var policy = PolicyManager.effective().antivirus();
        if (!av.isEnabled() || policy.disabled()) return;
        Thread.startVirtualThread(() -> {
            String id = VirusGuard.provider(av, policy);
            if ("clamav".equals(id) && (av.isAutoUpdate() || policy.forceUpdate())
                    && updating.compareAndSet(false, true)) {
                try {
                    if (Scanners.updateClamAv() != null) {
                        Platform.runLater(() -> {
                            if (stillCurrent(app, av)) status.set(get("antivirus.updateFailed"));
                        });
                        return;
                    }
                } finally {
                    updating.set(false);
                }
            } else if (!probe) return;
            boolean ok = id != null && Scanners.test(id).status() == ScanResult.Status.CLEAN;
            Platform.runLater(() -> {
                if (stillCurrent(app, av)) status.set(get(ok ? "antivirus.active" : "antivirus.unavailable"));
            });
        });
    }

    private static boolean stillCurrent(KorTTYApplication app, AntivirusSettings settings) {
        return app.getGlobalSettingsManager().getSettings().getAntivirus() == settings
            && !get("antivirus.alert").equals(status.get());
    }

    static void configure(KorTTYApplication app, Window owner) {
        var manager = app.getGlobalSettingsManager();
        var wizard = new AntivirusDialog(owner, manager.getSettings().getAntivirus());
        DialogThemeHelper.applyTheme(wizard);
        wizard.showAndWait().ifPresent(settings -> {
            var previous = manager.getSettings().getAntivirus();
            manager.getSettings().setAntivirus(settings);
            try {
                manager.save();
                refresh(app);
                if (settings.isEnabled()) status.set(get("antivirus.active"));
            } catch (Exception failure) {
                manager.getSettings().setAntivirus(previous);
                var alert = new Alert(Alert.AlertType.ERROR, get("antivirus.saveError"));
                alert.initOwner(owner);
                DialogThemeHelper.applyTheme(alert);
                alert.showAndWait();
            }
        });
    }

    public static void report(ScanResult result) {
        if (KorTTYApplication.getInstance() == null) return;
        Platform.runLater(() -> {
            if (get("antivirus.alert").equals(status.get())
                    || (get("antivirus.updateFailed").equals(status.get()) && result.status() == ScanResult.Status.CLEAN)) return;
            detail.set(result.status() == ScanResult.Status.UNCHECKED
                ? get("antivirus.warning") + " · " + result.detail() : get("antivirus.configure"));
            status.set(get(switch (result.status()) {
                case CLEAN -> "antivirus.active";
                case INFECTED -> "antivirus.alert";
                case UNCHECKED -> "antivirus.warning";
            }));
        });
    }

    public static boolean confirm(String reason) {
        if (KorTTYApplication.getInstance() == null) return false;
        FutureTask<Boolean> decision = new FutureTask<>(() -> {
            var alert = new Alert(Alert.AlertType.WARNING);
            alert.setTitle(get("antivirus.title"));
            alert.setHeaderText(get("antivirus.confirm"));
            alert.setContentText(reason);
            var proceed = new ButtonType(get("antivirus.proceed"), ButtonBar.ButtonData.YES);
            alert.getButtonTypes().setAll(ButtonType.CANCEL, proceed);
            DialogThemeHelper.applyTheme(alert);
            return alert.showAndWait().orElse(ButtonType.CANCEL) == proceed;
        });
        if (Platform.isFxApplicationThread()) decision.run();
        else Platform.runLater(decision);
        try {
            return decision.get();
        } catch (InterruptedException e) {
            decision.cancel(false);
            Thread.currentThread().interrupt();
            return false;
        } catch (ExecutionException e) {
            return false;
        }
    }

    /** Legacy synchronous editor callbacks still need a result before returning to their caller. */
    public static <T> T background(Callable<T> work) throws IOException {
        if (!Platform.isFxApplicationThread()) {
            try {
                return work.call();
            } catch (IOException e) {
                throw e;
            } catch (Exception e) {
                throw new IOException(e);
            }
        }
        Dialog<Void> progress = new Dialog<>();
        progress.setTitle(get("antivirus.title"));
        progress.setHeaderText(get("antivirus.working"));
        progress.getDialogPane().setContent(new ProgressIndicator());
        progress.getDialogPane().getButtonTypes().add(ButtonType.CANCEL);
        progress.getDialogPane().lookupButton(ButtonType.CANCEL).setVisible(false);
        DialogThemeHelper.applyTheme(progress);
        var task = new FutureTask<>(work);
        progress.setOnCloseRequest(e -> { if (!task.isDone()) e.consume(); });
        progress.setOnShown(e -> Thread.startVirtualThread(() -> {
            task.run();
            Platform.runLater(progress::close);
        }));
        progress.showAndWait();
        try {
            return task.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException(e);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof IOException io) throw io;
            throw new IOException(e.getCause());
        }
    }
}
