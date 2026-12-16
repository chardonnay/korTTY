package de.kortty.ui;

import de.kortty.KorTTYApplication;
import de.kortty.core.GlobalSettingsManager;
import de.kortty.model.GlobalSettings;
import de.kortty.model.WindowGeometry;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.geometry.Rectangle2D;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogEvent;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Remembers where the user put a dialog and how big they made it.
 *
 * <p>Every dialog used to carry its own copy of this logic, and every copy shared three faults
 * this one fixes:</p>
 *
 * <ul>
 *   <li>The position was applied in {@code onShowing}. JavaFX centres a dialog over its owner
 *       <em>after</em> that, so only the size ever survived — the window came back the right size
 *       in the wrong place.</li>
 *   <li>The geometry was read off the stage at closing time. By then the stage has given up its
 *       position, so a dialog closed through {@code onHidden} stored {@code NaN} and silently
 *       remembered nothing. It is tracked live here instead.</li>
 *   <li>A position was restored unconditionally. Store a window on a second monitor, unplug it,
 *       and the dialog reopened off-screen with no way to reach it.</li>
 * </ul>
 *
 * <p>Handlers are attached with {@code addEventHandler} rather than {@code setOn…} so a dialog
 * that already handles shown or hidden itself keeps working.</p>
 */
public final class DialogGeometrySupport {

    private static final Logger logger = LoggerFactory.getLogger(DialogGeometrySupport.class);

    /** Below this a stored size is treated as junk rather than as a deliberately tiny window. */
    private static final double MIN_USABLE = 100;

    /** How much of the window must remain on a screen for the position to count as reachable. */
    private static final double MIN_VISIBLE = 80;

    /**
     * Where the live-tracked geometry is parked; the dialog pane owns it, so nothing leaks.
     * Package-private so a headless smoke harness can seed the geometry of a dialog it never shows.
     */
    static final String TRACKED_KEY = "kortty.dialogGeometry.tracked";

    /** Slack, in pixels, when deciding that a window fills a screen. */
    private static final double FILL_TOLERANCE = 2;

    /** How long window events must be quiet before the geometry is recorded. */
    private static final long SETTLE_MILLIS = 150;

    /** Explicit per-dialog geometry fields take precedence over automatic named persistence. */
    private static final String EXPLICIT_KEY = "kortty.dialogGeometry.explicit";

    /** Prevents repeated theme application from installing duplicate event handlers. */
    private static final String AUTOMATIC_INSTALLED_KEY = "kortty.dialogGeometry.automaticInstalled";

    /** Lets the dialog size itself to its contents while still remembering where it was placed. */
    private static final String RESTORE_POSITION_ONLY_KEY = "kortty.dialogGeometry.restorePositionOnly";

    /** Set when another party places the window: the stored geometry is then not applied on show. */
    private static final String SUPPRESS_RESTORE_KEY = "kortty.dialogGeometry.suppressRestore";

    private static final String SETTLED_TRACKING_KEY = "kortty.dialogGeometry.settledTracking";

    private DialogGeometrySupport() {
    }

    /**
     * Applies a stored geometry to a dialog that has not been shown yet, and starts tracking what
     * the user does with it. Safe to call with {@code null}: the tracking is installed either way,
     * so the first close of a never-positioned dialog still records something.
     */
    public static void restore(Dialog<?> dialog, WindowGeometry geometry) {
        restore(dialog, geometry, DialogGeometrySupport::track);
    }

    private static void restore(Dialog<?> dialog, WindowGeometry geometry, BiConsumer<Dialog<?>, Stage> tracker) {
        manageExplicitly(dialog);
        WindowGeometry usable = sanitize(geometry, visualScreenBounds());
        // A remembered size was measured against the UI font scale in effect at the time. After a
        // scale change it is the wrong size — too tight for larger text, needlessly roomy for
        // smaller — so keep where the user put the dialog but let it size itself afresh.
        boolean sizeStillValid = uiFontScaleMatchesStoredGeometry();
        if (usable != null && sizeStillValid) {
            dialog.getDialogPane().setPrefWidth(usable.getWidth());
            dialog.getDialogPane().setPrefHeight(usable.getHeight());
            dialog.getDialogPane().getProperties().put(DialogContentFit.SIZE_RESTORED_KEY, Boolean.TRUE);
        }
        dialog.addEventHandler(DialogEvent.DIALOG_SHOWN, event -> {
            if (isHostedInTab(dialog)) {
                return;
            }
            Window window = dialog.getDialogPane().getScene() != null
                ? dialog.getDialogPane().getScene().getWindow() : null;
            if (!(window instanceof Stage stage)) {
                return;
            }
            whenShowing(stage, () -> {
                if (usable != null && !isRestoreSuppressed(dialog)) {
                    if (sizeStillValid) {
                        stage.setWidth(usable.getWidth());
                        stage.setHeight(usable.getHeight());
                    }
                    stage.setX(usable.getX());
                    stage.setY(usable.getY());
                }
                tracker.accept(dialog, stage);
            });
        });
    }

    static void manageExplicitly(Dialog<?> dialog) {
        dialog.getDialogPane().getProperties().put(EXPLICIT_KEY, Boolean.TRUE);
    }

    /**
     * Keeps a stored geometry from being applied when the dialog is shown, while the tracking that
     * {@link #capture} and {@link #persist} rely on stays in place. For a dialog that a dock places
     * the moment it opens: the stored free geometry and the dock's placement are two sizes written
     * to one window in the same pulse, and the docked window only needs the dock's.
     */
    public static void suppressRestore(Dialog<?> dialog) {
        dialog.getDialogPane().getProperties().put(SUPPRESS_RESTORE_KEY, Boolean.TRUE);
    }

    private static boolean isRestoreSuppressed(Dialog<?> dialog) {
        return Boolean.TRUE.equals(dialog.getDialogPane().getProperties().get(SUPPRESS_RESTORE_KEY));
    }

    /**
     * @return whether stored window sizes were captured at the UI font scale that is active now.
     *     True when nothing was ever recorded, so pre-existing geometry keeps working unchanged.
     *     Package-private for windows that restore a plain {@link Stage} themselves.
     */
    static boolean uiFontScaleMatchesStoredGeometry() {
        GlobalSettings settings = settings();
        if (settings == null) {
            return true;
        }
        Integer storedAt = settings.getUiFontScalePercentAtGeometrySave();
        return storedAt == null || storedAt == UiFontScaleSupport.effectivePercent();
    }

    /**
     * Restores the geometry the given accessor reads out of the global settings. Nothing happens
     * when the settings are not available yet — a dialog opened that early simply starts at its
     * designed size.
     */
    public static void restore(Dialog<?> dialog, Function<GlobalSettings, WindowGeometry> getter) {
        restore(dialog, configuredGeometry(getter));
    }

    /** Restores the stored bounds and runs {@code onSettled} after a normal move or resize. */
    static void restoreWithSettledTracking(Dialog<?> dialog, Function<GlobalSettings, WindowGeometry> getter,
                                           Runnable onSettled) {
        restore(dialog, configuredGeometry(getter), (shownDialog, stage) -> {
            if (Boolean.TRUE.equals(stage.getProperties().put(SETTLED_TRACKING_KEY, Boolean.TRUE))) {
                recordNormalBounds(shownDialog, stage);
            } else {
                trackSettledBounds(shownDialog, stage, onSettled);
            }
        });
    }

    private static WindowGeometry configuredGeometry(Function<GlobalSettings, WindowGeometry> getter) {
        GlobalSettings settings = settings();
        return settings != null ? getter.apply(settings) : null;
    }

    /**
     * Adds automatic named persistence to a real application dialog class. Generic JavaFX
     * {@link Dialog} instances are intentionally skipped: many unrelated confirmation prompts use
     * that same runtime class and must not overwrite one another's geometry.
     */
    public static void installAutomatic(Dialog<?> dialog) {
        if (dialog == null || dialog.getClass().getName().startsWith("javafx.")) {
            return;
        }
        installAutomatic(dialog, automaticKey(dialog.getClass()));
    }

    static void restorePositionOnly(Dialog<?> dialog) {
        dialog.getDialogPane().getProperties().put(RESTORE_POSITION_ONLY_KEY, Boolean.TRUE);
    }

    private static boolean shouldRestoreSize(Dialog<?> dialog) {
        return !restoresPositionOnly(dialog) && uiFontScaleMatchesStoredGeometry();
    }

    private static boolean restoresPositionOnly(Dialog<?> dialog) {
        return Boolean.TRUE.equals(dialog.getDialogPane().getProperties().get(RESTORE_POSITION_ONLY_KEY));
    }

    /** Adds automatic persistence to an ad-hoc JavaFX dialog under an explicit stable key. */
    public static void installAutomatic(Dialog<?> dialog, String key) {
        if (dialog == null || key == null || key.isBlank()) {
            return;
        }
        var properties = dialog.getDialogPane().getProperties();
        if (Boolean.TRUE.equals(properties.put(AUTOMATIC_INSTALLED_KEY, Boolean.TRUE))) {
            return;
        }
        // Size before the window is mapped: with an explicit width and height the show() no
        // longer sizes to the scene first, so the dialog appears at its stored size instead of
        // being laid out at its preferred size and then resized on screen. The position is still
        // applied after show, where JavaFX's own centering would otherwise override it.
        dialog.addEventHandler(DialogEvent.DIALOG_SHOWING, event -> {
            if (isExplicit(dialog) || isHostedInTab(dialog)) {
                return;
            }
            WindowGeometry usable = storedUsableGeometry(key);
            if (usable != null && shouldRestoreSize(dialog)) {
                dialog.setWidth(usable.getWidth());
                dialog.setHeight(usable.getHeight());
            }
        });
        dialog.addEventHandler(DialogEvent.DIALOG_SHOWN, event -> {
            if (isExplicit(dialog) || isHostedInTab(dialog)) {
                return;
            }
            WindowGeometry usable = storedUsableGeometry(key);
            Window window = dialog.getDialogPane().getScene() != null
                ? dialog.getDialogPane().getScene().getWindow() : null;
            if (!(window instanceof Stage stage)) {
                return;
            }
            boolean applySize = usable != null && shouldRestoreSize(dialog);
            whenShowing(stage, () -> {
                if (usable != null) {
                    WindowGeometry placement = usable;
                    if (applySize) {
                        stage.setWidth(usable.getWidth());
                        stage.setHeight(usable.getHeight());
                    } else if (restoresPositionOnly(dialog)
                        && stage.getWidth() >= MIN_USABLE && stage.getHeight() >= MIN_USABLE) {
                        placement = sanitize(new WindowGeometry(usable.getX(), usable.getY(),
                            stage.getWidth(), stage.getHeight()), visualScreenBounds());
                    }
                    stage.setX(placement.getX());
                    stage.setY(placement.getY());
                }
                track(dialog, stage);
            });
        });
        dialog.addEventHandler(DialogEvent.DIALOG_HIDDEN, event -> {
            if (isExplicit(dialog) || isHostedInTab(dialog)) {
                return;
            }
            GlobalSettingsManager manager = settingsManager();
            GlobalSettings currentSettings = manager != null ? manager.getSettings() : null;
            WindowGeometry captured = capture(dialog);
            if (currentSettings == null || !currentSettings.isRememberWindowGeometry() || captured == null) {
                return;
            }
            currentSettings.setWindowGeometry(key, captured);
            currentSettings.setUiFontScalePercentAtGeometrySave(UiFontScaleSupport.effectivePercent());
            // Bookkeeping, not a user action: written off the FX thread, merged with other saves.
            manager.scheduleSave();
        });
    }

    /**
     * Runs {@code action} once the stage is really on screen. For {@code showAndWait()} JavaFX
     * fires DIALOG_SHOWN <em>before</em> the window is shown and then centres it, which would undo
     * a restored position (and, depending on the platform, the size) — the Connection Manager
     * reopened centred at its default size although its geometry had been stored.
     */
    static void whenShowing(Stage stage, Runnable action) {
        if (stage.isShowing()) {
            action.run();
            return;
        }
        stage.showingProperty().addListener(new javafx.beans.value.ChangeListener<>() {
            @Override
            public void changed(javafx.beans.value.ObservableValue<? extends Boolean> observable,
                                Boolean wasShowing, Boolean showing) {
                if (Boolean.TRUE.equals(showing)) {
                    observable.removeListener(this);
                    action.run();
                }
            }
        });
    }

    private static WindowGeometry storedUsableGeometry(String key) {
        GlobalSettings currentSettings = settings();
        WindowGeometry stored = currentSettings != null && currentSettings.isRememberWindowGeometry()
            ? currentSettings.getWindowGeometry(key)
            : null;
        return sanitize(stored, visualScreenBounds());
    }

    static String automaticKey(Class<?> dialogClass) {
        return dialogClass != null ? dialogClass.getName() : "";
    }

    private static boolean isExplicit(Dialog<?> dialog) {
        return Boolean.TRUE.equals(dialog.getDialogPane().getProperties().get(EXPLICIT_KEY));
    }

    private static boolean isHostedInTab(Dialog<?> dialog) {
        return dialog instanceof ThemeAwareDialog<?> themed && themed.isHostedInTab();
    }

    /**
     * Hands the dialog's current geometry to the given setter and writes the settings out. Does
     * nothing when there is no geometry worth storing, and reports a failed write rather than
     * letting it escape into a closing handler.
     */
    public static void persist(Dialog<?> dialog, BiConsumer<GlobalSettings, WindowGeometry> setter) {
        GlobalSettingsManager manager = settingsManager();
        if (manager == null || !store(dialog, manager.getSettings(), setter)) {
            return;
        }
        manager.scheduleSave();
    }

    /**
     * Hands the dialog's current geometry to the given setter without writing the settings file —
     * for a dialog that stores several values and wants a single write for all of them. Stamps the
     * UI font scale the size was measured at, exactly as {@link #persist} does: a dialog that sets
     * its geometry field directly and skips the stamp keeps a stale stamp alive for good, and
     * {@link #restore} then drops its stored size on every open.
     *
     * @return whether a geometry was stored; false when the dialog was never shown or there are no
     *     settings to store it in
     */
    public static boolean store(Dialog<?> dialog, GlobalSettings settings,
                                BiConsumer<GlobalSettings, WindowGeometry> setter) {
        return store(capture(dialog), settings, setter);
    }

    /**
     * Stores an already captured geometry — a plain {@link Stage}'s, or the one {@link #install}
     * hands to its close callback — with the UI font scale stamp, without writing the settings
     * file. See {@link #store(Dialog, GlobalSettings, BiConsumer)}.
     */
    public static boolean store(WindowGeometry geometry, GlobalSettings settings,
                                BiConsumer<GlobalSettings, WindowGeometry> setter) {
        if (geometry == null || settings == null) {
            return false;
        }
        setter.accept(settings, geometry);
        // Stamp the scale this size was measured at, so restore() can tell a stale size apart from
        // one that still fits.
        settings.setUiFontScalePercentAtGeometrySave(UiFontScaleSupport.effectivePercent());
        return true;
    }

    private static GlobalSettingsManager settingsManager() {
        KorTTYApplication app = KorTTYApplication.getInstance();
        return app != null ? app.getGlobalSettingsManager() : null;
    }

    private static GlobalSettings settings() {
        GlobalSettingsManager manager = settingsManager();
        return manager != null ? manager.getSettings() : null;
    }

    /**
     * Records every move and resize, so closing never has to ask a stage that already forgot.
     *
     * <p>The recording is debounced: maximizing reports the new bounds a moment <em>before</em> the
     * stage flags itself maximized, so recording each event as it arrives would store the maximized
     * bounds as if the user had chosen them (on macOS the flag even flips back to false while the
     * zoom animation runs). Waiting until the events settle lets the state be judged on the final
     * picture, and a maximized, full-screen or minimized window keeps the last normal bounds. A
     * pending recording is deliberately not forced at capture time: it would judge a mid-animation
     * state.</p>
     */
    private static void track(Dialog<?> dialog, Stage stage) {
        recordNormalBounds(dialog, stage);
        javafx.animation.PauseTransition settle =
            new javafx.animation.PauseTransition(javafx.util.Duration.millis(SETTLE_MILLIS));
        settle.setOnFinished(event -> recordNormalBounds(dialog, stage));
        javafx.beans.InvalidationListener changed = obs -> settle.playFromStart();
        stage.xProperty().addListener(changed);
        stage.yProperty().addListener(changed);
        stage.widthProperty().addListener(changed);
        stage.heightProperty().addListener(changed);
        stage.maximizedProperty().addListener(changed);
        stage.iconifiedProperty().addListener(changed);
        stage.fullScreenProperty().addListener(changed);
    }

    /**
     * Captures and persists together after native bounds notifications settle, without keeping
     * the JavaFX animation pulse running during a drag. There is at most one pending check.
     */
    static void trackSettledBounds(Dialog<?> dialog, Stage stage, Runnable onSettled) {
        class SettledBounds {
            private long lastChange;
            private boolean pending;

            void changed() {
                lastChange = System.nanoTime();
                if (!pending) {
                    pending = true;
                    schedule(TimeUnit.MILLISECONDS.toNanos(SETTLE_MILLIS));
                }
            }

            private void schedule(long delayNanos) {
                CompletableFuture.delayedExecutor(delayNanos, TimeUnit.NANOSECONDS)
                    .execute(() -> Platform.runLater(this::check));
            }

            private void check() {
                if (!stage.isShowing()) {
                    pending = false;
                    return;
                }
                long remaining = TimeUnit.MILLISECONDS.toNanos(SETTLE_MILLIS) - (System.nanoTime() - lastChange);
                if (remaining > 0) {
                    schedule(remaining);
                    return;
                }
                pending = false;
                if (recordNormalBounds(dialog, stage)) {
                    onSettled.run();
                }
            }
        }

        recordNormalBounds(dialog, stage);
        SettledBounds settle = new SettledBounds();
        ChangeListener<Object> changed = (obs, oldValue, newValue) -> settle.changed();
        stage.xProperty().addListener(changed);
        stage.yProperty().addListener(changed);
        stage.widthProperty().addListener(changed);
        stage.heightProperty().addListener(changed);
        stage.maximizedProperty().addListener(changed);
        stage.iconifiedProperty().addListener(changed);
        stage.fullScreenProperty().addListener(changed);
    }

    private static boolean recordNormalBounds(Dialog<?> dialog, Stage stage) {
        if (!isNormalState(stage.isMaximized(), stage.isFullScreen(), stage.isIconified())) {
            return false;
        }
        WindowGeometry current = read(stage);
        if (current == null) {
            return false;
        }
        // macOS may clear the maximized flag during zoom. Keep the last normal bounds if the
        // current bounds fill the screen even though the window reports a normal state.
        if (dialog.getDialogPane().getProperties().get(TRACKED_KEY) instanceof WindowGeometry
            && fillsScreen(current, visualScreenBounds())) {
            return false;
        }
        dialog.getDialogPane().getProperties().put(TRACKED_KEY, current);
        return true;
    }

    /**
     * The geometry worth storing for this dialog, or {@code null} when there is none — it was
     * never shown, or it is hosted in a tab where the window belongs to the main stage.
     *
     * <p>Callers may invoke this before or after the window is gone; the tracked value survives
     * either way.</p>
     */
    public static WindowGeometry capture(Dialog<?> dialog) {
        Object tracked = dialog.getDialogPane().getProperties().get(TRACKED_KEY);
        if (tracked instanceof WindowGeometry geometry) {
            return geometry;
        }
        Window window = dialog.getDialogPane().getScene() != null
            ? dialog.getDialogPane().getScene().getWindow() : null;
        return window instanceof Stage stage ? read(stage) : null;
    }

    /**
     * Wires both halves onto a dialog: restores {@code stored} and hands the final geometry to
     * {@code onClose} when the dialog goes away. {@code skip} suppresses saving — a dialog hosted
     * in a tool tab would otherwise store the main window's geometry as its own.
     */
    public static void install(Dialog<?> dialog, WindowGeometry stored,
                               Consumer<WindowGeometry> onClose, Supplier<Boolean> skip) {
        restore(dialog, stored);
        dialog.addEventHandler(DialogEvent.DIALOG_HIDDEN, event -> {
            if (skip != null && Boolean.TRUE.equals(skip.get())) {
                return;
            }
            WindowGeometry captured = capture(dialog);
            if (captured != null) {
                onClose.accept(captured);
            }
        });
    }

    /** Whether a window's current bounds are its user-chosen ones (not maximized, full screen or minimized). */
    static boolean isNormalState(boolean maximized, boolean fullScreen, boolean iconified) {
        return !maximized && !fullScreen && !iconified;
    }

    /**
     * Whether the window covers a whole screen's usable area (what maximizing produces). Pure, so
     * it is testable without a display.
     */
    static boolean fillsScreen(WindowGeometry geometry, List<Rectangle2D> screens) {
        if (geometry == null || screens == null) {
            return false;
        }
        for (Rectangle2D screen : screens) {
            if (geometry.getWidth() >= screen.getWidth() - FILL_TOLERANCE
                && geometry.getHeight() >= screen.getHeight() - FILL_TOLERANCE) {
                return true;
            }
        }
        return false;
    }

    /** A stage's bounds, or {@code null} when it never had usable ones. */
    private static WindowGeometry read(Stage stage) {
        double width = stage.getWidth();
        double height = stage.getHeight();
        double x = stage.getX();
        double y = stage.getY();
        if (Double.isNaN(width) || Double.isNaN(height) || Double.isNaN(x) || Double.isNaN(y)
            || width < MIN_USABLE || height < MIN_USABLE) {
            return null;
        }
        return new WindowGeometry(x, y, width, height);
    }

    /**
     * A stored geometry reduced to something that will actually be visible, or {@code null} when
     * nothing usable remains. Pure, so the screen arithmetic is testable without a display.
     */
    static WindowGeometry sanitize(WindowGeometry geometry, List<Rectangle2D> screens) {
        if (geometry == null
            || geometry.getWidth() < MIN_USABLE || geometry.getHeight() < MIN_USABLE) {
            return null;
        }
        if (screens == null || screens.isEmpty()) {
            return geometry;
        }
        double width = geometry.getWidth();
        double height = geometry.getHeight();
        for (Rectangle2D screen : screens) {
            // Enough of the title bar and one edge left to grab it with the mouse.
            boolean horizontallyReachable = geometry.getX() + width - MIN_VISIBLE > screen.getMinX()
                && geometry.getX() + MIN_VISIBLE < screen.getMaxX();
            boolean verticallyReachable = geometry.getY() + MIN_VISIBLE < screen.getMaxY()
                && geometry.getY() >= screen.getMinY() - 1;
            if (horizontallyReachable && verticallyReachable) {
                return fitHeight(geometry, screen);
            }
        }
        // The screen it was stored on is gone: keep the size, centre it on the primary screen.
        Rectangle2D primary = screens.get(0);
        double clampedWidth = Math.min(width, primary.getWidth());
        double clampedHeight = Math.min(height, primary.getHeight());
        return new WindowGeometry(
            primary.getMinX() + (primary.getWidth() - clampedWidth) / 2,
            primary.getMinY() + (primary.getHeight() - clampedHeight) / 2,
            clampedWidth, clampedHeight);
    }

    /**
     * A geometry no taller than its screen: a window stored taller than the screen (a dialog that
     * once opened at a designed height beyond a laptop screen) would come back with its buttons
     * below the edge. Moved up as far as needed, then shortened. Returns the same instance when it
     * already fits.
     */
    static WindowGeometry fitHeight(WindowGeometry geometry, Rectangle2D screen) {
        if (geometry.getY() + geometry.getHeight() <= screen.getMaxY() + 1) {
            return geometry;
        }
        double height = Math.min(geometry.getHeight(), screen.getHeight());
        double y = Math.max(screen.getMinY(), Math.min(geometry.getY(), screen.getMaxY() - height));
        return new WindowGeometry(geometry.getX(), y, geometry.getWidth(), height);
    }

    /** The usable area of every attached screen, primary first; empty when there is no toolkit. */
    static List<Rectangle2D> visualScreenBounds() {
        try {
            List<Rectangle2D> bounds = new java.util.ArrayList<>();
            bounds.add(Screen.getPrimary().getVisualBounds());
            for (Screen screen : Screen.getScreens()) {
                if (!screen.equals(Screen.getPrimary())) {
                    bounds.add(screen.getVisualBounds());
                }
            }
            return bounds;
        } catch (Exception e) {
            // No toolkit (headless tooling): treat every stored position as acceptable.
            return List.of();
        }
    }
}
