package de.kortty.ui;

import de.kortty.KorTTYApplication;
import de.kortty.core.GuideLocationResolver;
import de.kortty.core.LanguageManager;
import de.kortty.model.GlobalSettings;
import de.kortty.model.WindowGeometry;
import javafx.animation.Animation;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.SplitPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.web.WebEngine;
import javafx.scene.web.WebView;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.ref.WeakReference;
import java.net.URL;
import java.nio.file.Path;
import java.util.Locale;

/**
 * In-app documentation viewer ("Anleitung"). Hosts the bundled, fully offline
 * MkDocs guide site in a JavaFX {@link WebView}, loaded from the classpath
 * ({@code /guide/<lang>/index.html}) exactly like the bundled Monaco editor.
 *
 * <p>Design notes mirror the hard-won WebView lessons in {@link MonacoEditorPane}:
 * a {@code disposed} flag guards late load-worker callbacks, the page is dropped
 * on close, and no JS-&gt;Java bridge is used (the guide is read-only; the app
 * version already shows in the site footer and external links are intercepted by
 * URL, not by a bridge), so there is no weak-reference bridge to crash on.</p>
 */
public final class GuideViewer {

    private static final Logger logger = LoggerFactory.getLogger(GuideViewer.class);
    private static final String ONLINE_FALLBACK_URL = "https://chardonnay.github.io/korTTY/";
    private static final double DEFAULT_WIDTH = 1120;
    private static final double DEFAULT_HEIGHT = 820;
    /** Percentage points per A- / A+ press. Ten steps cover the whole 70-250% range. */
    private static final int FONT_SCALE_STEP = 10;

    // Single open instance: re-focus instead of opening a second window.
    private static WeakReference<GuideViewer> openInstance = new WeakReference<>(null);

    private final KorTTYApplication app;
    private final Stage stage = new Stage();
    private final WebView webView = new WebView();
    private final SplitPane splitPane = new SplitPane();
    private final GuideAskPanel askPanel;
    private final PauseTransition geometrySaveDelay = new PauseTransition(Duration.millis(500));

    private final Button fontSmallerButton = new Button("A-");
    private final Button fontResetButton = new Button();
    private final Button fontLargerButton = new Button("A+");

    private boolean disposed;
    private boolean geometryListenersInstalled;
    private String lastInternalLocation;
    private int fontScalePercent = GlobalSettings.GUIDE_FONT_SCALE_DEFAULT_PERCENT;

    /**
     * Builds the guide window — offline {@link WebView}, external-link handler,
     * icon and restored geometry — but does not show it. Use {@link #show}.
     */
    private GuideViewer(KorTTYApplication app, Window owner) {
        this.app = app;
        GlobalSettings settings = settings();
        if (settings != null) {
            fontScalePercent = settings.getGuideFontScalePercent();
        }

        WebEngine engine = webView.getEngine();
        installExternalLinkHandler(engine);
        engine.getLoadWorker().stateProperty().addListener((obs, previous, current) -> {
            if (!disposed && current == javafx.concurrent.Worker.State.SUCCEEDED) {
                GuideWalkthrough.attachIfMissing(engine, configDirectory());
                sizeDiagramViewer(webView, webView.getZoom());
            }
        });
        if (app != null) GuideFavorites.install(engine, configDirectory(), app.getMasterPasswordManager(), stage, app.getGuideFavoriteSync());

        splitPane.getItems().add(webView);
        splitPane.getStyleClass().add("guide-split");

        BorderPane root = new BorderPane(splitPane);
        // The toolbar is always present now that it carries the text-size buttons. The AI docs
        // search only joins it while AI features are enabled in the global settings.
        HBox toolbar = new HBox(buildFontScaleControls());
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        toolbar.getChildren().add(spacer);
        if (isAiSearchAvailable()) {
            askPanel = new GuideAskPanel(app, resolveGuideLanguage(), this::navigateToLocation);
            ToggleButton askToggle = new ToggleButton(I18n.get("guide.ask.toggle"));
            askToggle.setOnAction(event -> toggleAskPanel(askToggle.isSelected()));
            toolbar.getChildren().add(askToggle);
            // DOM events only. No Java object, profile or token is exposed to JavaScript.
            GuideQuestionLink.install(engine, question -> {
                if (disposed || !askPanel.acceptQuestion(question)) {
                    return;
                }
                askToggle.setSelected(true);
                toggleAskPanel(true);
            });
        } else {
            askPanel = null;
        }
        toolbar.setAlignment(Pos.CENTER_LEFT);
        toolbar.setPadding(new Insets(6));
        toolbar.getStyleClass().add("guide-toolbar");
        root.setTop(toolbar);

        root.getStyleClass().add("guide-root");
        Scene scene = new Scene(root, DEFAULT_WIDTH, DEFAULT_HEIGHT);
        scene.setFill(Color.web("#07111d"));
        applyGuideStylesheet(scene);
        installFontScaleShortcuts(scene);
        applyFontScale();

        stage.setScene(scene);
        stage.setTitle(I18n.get("menu.help.guide") + " — " + KorTTYApplication.getAppName());
        applyIcon();
        if (owner != null) {
            stage.initOwner(owner);
        }

        restoreGeometry();
        stage.setOnShown(event -> installGeometryPersistence());
        stage.setOnCloseRequest(event -> dispose());
        stage.setOnHidden(event -> dispose());

        loadGuide(engine);
    }

    /** Opens the guide, or focuses the existing window if one is already open. */
    public static void show(KorTTYApplication app, Window owner) {
        de.kortty.telemetry.Telemetry.track(
            de.kortty.telemetry.TelemetryEvents.TOOL_OPENED, java.util.Map.of("tool", "manual"));
        GuideViewer existing = openInstance.get();
        if (existing != null && !existing.disposed && existing.stage.isShowing()) {
            existing.stage.toFront();
            existing.stage.requestFocus();
            return;
        }
        GuideViewer viewer = new GuideViewer(app, owner);
        openInstance = new WeakReference<>(viewer);
        viewer.stage.show();
    }

    /** Opens the guide directly at a documentation location (e.g. {@code "about/anonymous-data.html"}). */
    public static void show(KorTTYApplication app, Window owner, String location) {
        de.kortty.telemetry.Telemetry.track(
            de.kortty.telemetry.TelemetryEvents.TOOL_OPENED, java.util.Map.of("tool", "manual"));
        GuideViewer existing = openInstance.get();
        if (existing != null && !existing.disposed && existing.stage.isShowing()) {
            existing.navigateToLocation(location);
            existing.stage.toFront();
            existing.stage.requestFocus();
            return;
        }
        GuideViewer viewer = new GuideViewer(app, owner);
        openInstance = new WeakReference<>(viewer);
        viewer.navigateToLocation(location);
        viewer.stage.show();
    }

    /**
     * Loads the bundled {@code /guide/<lang>/index.html} from the classpath,
     * falling back to English and then to an offline-notice page if absent.
     */
    private void loadGuide(WebEngine engine) {
        String url = GuideLocationResolver.pageUrl(resolveGuideLanguage(), "index.html",
            configDirectory());
        if (url == null) {
            logger.warn("Bundled guide not found on classpath; showing online fallback notice");
            engine.loadContent(onlineFallbackHtml());
            return;
        }
        lastInternalLocation = url;
        engine.load(lastInternalLocation);
    }

    /**
     * Guide language for the current locale: the bundled English or German tree, or a language
     * translated locally into the config directory by {@code GuideTranslationGenerator}.
     */
    private String resolveGuideLanguage() {
        try {
            Locale locale = LanguageManager.getInstance().getCurrentLocale();
            return GuideLocationResolver.resolveLanguage(locale, configDirectory());
        } catch (RuntimeException e) {
            return "en";
        }
    }

    private static Path configDirectory() {
        try {
            return KorTTYApplication.getConfigDirectory();
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Builds the A- / percentage / A+ group that sets the manual's text size. */
    private HBox buildFontScaleControls() {
        fontSmallerButton.setTooltip(new Tooltip(I18n.get("guide.fontSize.decrease")));
        fontSmallerButton.setOnAction(event -> adjustFontScale(-FONT_SCALE_STEP));
        fontLargerButton.setTooltip(new Tooltip(I18n.get("guide.fontSize.increase")));
        fontLargerButton.setOnAction(event -> adjustFontScale(FONT_SCALE_STEP));
        // The current value doubles as the reset control — it has to be shown anyway, and a
        // fourth button for something people press rarely would only crowd the bar.
        fontResetButton.setTooltip(new Tooltip(I18n.get("guide.fontSize.reset")));
        fontResetButton.setOnAction(event -> setFontScale(GlobalSettings.GUIDE_FONT_SCALE_DEFAULT_PERCENT));
        for (Button button : new Button[] {fontSmallerButton, fontResetButton, fontLargerButton}) {
            button.getStyleClass().add("guide-font-button");
            button.setFocusTraversable(false);
        }
        HBox controls = new HBox(4, fontSmallerButton, fontResetButton, fontLargerButton);
        controls.setAlignment(Pos.CENTER_LEFT);
        return controls;
    }

    /**
     * The zoom shortcuts a document window is expected to answer to. Registered on the guide's own
     * scene, so they cannot collide with the main window's terminal zoom.
     */
    private void installFontScaleShortcuts(Scene scene) {
        var accelerators = scene.getAccelerators();
        Runnable larger = () -> adjustFontScale(FONT_SCALE_STEP);
        // PLUS and EQUALS both: the unshifted key is EQUALS on a US layout and PLUS on a German one.
        accelerators.put(new KeyCodeCombination(KeyCode.PLUS, KeyCombination.SHORTCUT_DOWN), larger);
        accelerators.put(new KeyCodeCombination(KeyCode.EQUALS, KeyCombination.SHORTCUT_DOWN), larger);
        accelerators.put(new KeyCodeCombination(KeyCode.ADD, KeyCombination.SHORTCUT_DOWN), larger);
        Runnable smaller = () -> adjustFontScale(-FONT_SCALE_STEP);
        accelerators.put(new KeyCodeCombination(KeyCode.MINUS, KeyCombination.SHORTCUT_DOWN), smaller);
        accelerators.put(new KeyCodeCombination(KeyCode.SUBTRACT, KeyCombination.SHORTCUT_DOWN), smaller);
        Runnable reset = () -> setFontScale(GlobalSettings.GUIDE_FONT_SCALE_DEFAULT_PERCENT);
        accelerators.put(new KeyCodeCombination(KeyCode.DIGIT0, KeyCombination.SHORTCUT_DOWN), reset);
        accelerators.put(new KeyCodeCombination(KeyCode.NUMPAD0, KeyCombination.SHORTCUT_DOWN), reset);
    }

    private void adjustFontScale(int delta) {
        setFontScale(fontScalePercent + delta);
    }

    /** Applies a new text size and remembers it. A no-op once the clamp is already reached. */
    private void setFontScale(int percent) {
        int clamped = GlobalSettings.clampGuideFontScalePercent(percent);
        if (clamped == fontScalePercent) {
            return;
        }
        fontScalePercent = clamped;
        applyFontScale();
        saveFontScale();
    }

    /**
     * Zooms the WebView rather than injecting CSS: zoom lives on the node, so it survives every
     * navigation inside the guide, whereas injected styles would have to be re-applied on each
     * page load — and the guide is generated MkDocs output, not a template korTTY controls.
     *
     * <p>The AI panel gets the same scale, chrome included — the setting is the help window's text
     * size, not the left half's.</p>
     */
    private void applyFontScale() {
        double zoom = fontScalePercent / 100.0;
        sizeDiagramViewer(webView, zoom);
        webView.setZoom(zoom);
        if (askPanel != null) {
            askPanel.setFontScale(fontScalePercent);
        }
        fontResetButton.setText(fontScalePercent + " %");
        fontSmallerButton.setDisable(fontScalePercent <= GlobalSettings.MIN_GUIDE_FONT_SCALE_PERCENT);
        fontLargerButton.setDisable(fontScalePercent >= GlobalSettings.MAX_GUIDE_FONT_SCALE_PERCENT);
    }

    // Keep the modal within the JavaFX WebKit rendering budget on ultrawide displays.
    // Page zoom also scales CSS pixels, so a CSS-only cap still exceeds that budget at A+.
    static void sizeDiagramViewer(WebView view, double zoom) {
        var document = view.getEngine().getDocument();
        if (document == null) return;
        var mock = document.getElementById("guide-mock-viewer");
        if (mock != null) mock.setAttribute("data-scale", Double.toString(zoom));
        var viewer = document.getElementById("guide-diagram-viewer");
        if (viewer == null) return;
        double scale = Math.max(1.0, zoom);
        viewer.setAttribute("style", "max-width:" + (int) (2450 / scale)
            + "px;max-height:" + (int) (1380 / scale) + "px");
    }

    /**
     * Written straight through rather than debounced like the geometry: a button press is one
     * discrete event, not the stream a window drag produces.
     */
    private void saveFontScale() {
        try {
            if (settings() == null) {
                return;
            }
            settings().setGuideFontScalePercent(fontScalePercent);
            app.getGlobalSettingsManager().save();
        } catch (Exception e) {
            logger.debug("Could not save the guide text size", e);
        }
    }

    /** Applies the dark guide stylesheet matching the bundled MkDocs site palette. */
    static void applyGuideStylesheet(Scene scene) {
        URL stylesheet = GuideViewer.class.getResource("/styles/guide-ask.css");
        if (stylesheet != null) {
            scene.getStylesheets().add(stylesheet.toExternalForm());
        } else {
            logger.warn("Guide stylesheet /styles/guide-ask.css not found on classpath");
        }
        // This window builds its own Scene and never goes through AppDesignStyleSupport, so the UI
        // font scale has to be applied here. Only the surrounding chrome is affected — the guide
        // itself renders in a WebView, which JavaFX CSS does not reach.
        UiFontScaleSupport.applyToScene(scene);
    }

    /** True when the AI docs search may be offered: AI features are enabled in the settings. */
    private boolean isAiSearchAvailable() {
        try {
            GlobalSettings settings = app != null ? settings() : null;
            return settings != null && settings.isAiFeaturesEnabled();
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Shows or hides the "ask the manual" AI side panel next to the guide. */
    private void toggleAskPanel(boolean show) {
        if (askPanel == null) {
            return;
        }
        if (show) {
            if (!splitPane.getItems().contains(askPanel)) {
                splitPane.getItems().add(askPanel);
                splitPane.setDividerPositions(0.66);
            }
            askPanel.focusQuestionField();
        } else {
            splitPane.getItems().remove(askPanel);
        }
    }

    /**
     * Navigates the main guide WebView to a documentation location ({@code page.html#anchor})
     * quoted verbatim from the bundled search index. Same-page anchor jumps go through
     * {@code window.location.hash} because a plain {@code load()} with only a fragment change
     * does not re-scroll reliably in WebKit.
     */
    private void navigateToLocation(String location) {
        if (disposed || location == null || location.isBlank()) {
            return;
        }
        String path = location;
        String anchor = null;
        int hash = location.indexOf('#');
        if (hash >= 0) {
            path = location.substring(0, hash);
            anchor = location.substring(hash + 1);
        }
        String pageUrl = GuideLocationResolver.pageUrl(resolveGuideLanguage(), path,
            configDirectory());
        if (pageUrl == null) {
            logger.warn("Guide citation points to a missing page: {}", location);
            return;
        }
        WebEngine engine = webView.getEngine();
        String target = anchor != null && !anchor.isBlank() ? pageUrl + "#" + anchor : pageUrl;
        String current = engine.getLocation();
        if (current != null && current.startsWith(pageUrl)) {
            String safeAnchor = anchor != null ? anchor.replaceAll("[^A-Za-z0-9._-]", "") : "";
            try {
                engine.executeScript("window.location.hash='" + safeAnchor + "'");
            } catch (RuntimeException e) {
                logger.debug("Guide anchor navigation failed for {}", location, e);
            }
        } else {
            engine.load(target);
        }
        lastInternalLocation = target;
    }

    /**
     * Keep navigation inside the bundled site; hand external links (http/https/
     * mailto/...) to the system browser instead of loading them in the WebView.
     */
    private void installExternalLinkHandler(WebEngine engine) {
        engine.locationProperty().addListener((obs, oldLoc, newLoc) -> {
            if (disposed || newLoc == null || newLoc.isBlank()) {
                return;
            }
            if (isExternal(newLoc)) {
                Platform.runLater(() -> {
                    if (disposed) {
                        return;
                    }
                    engine.getLoadWorker().cancel();
                    if (lastInternalLocation != null) {
                        engine.load(lastInternalLocation);
                    }
                    openExternal(newLoc);
                });
                return;
            }
            // A locally translated guide is built page by page and its language switcher links
            // into a sibling tree that is not there, so links into missing pages are routine.
            // Redirect them to the bundled page instead of showing an empty window.
            String fallback =
                GuideLocationResolver.fallbackForMissingGeneratedPage(newLoc, configDirectory());
            if (fallback != null) {
                Platform.runLater(() -> {
                    if (!disposed) {
                        engine.getLoadWorker().cancel();
                        engine.load(fallback);
                    }
                });
            } else {
                lastInternalLocation = newLoc;
                trackGuidePageView(newLoc);
            }
        });
    }

    private String lastTrackedGuidePage;

    /**
     * Counts internal guide page views. The raw location is a {@code jar:file:/...} URL
     * containing the install path (PII) — only the bare page filename is sent.
     */
    private void trackGuidePageView(String location) {
        String page = sanitizeGuidePage(location);
        if (page == null || page.equals(lastTrackedGuidePage)) {
            return;
        }
        lastTrackedGuidePage = page;
        de.kortty.telemetry.Telemetry.track(
            de.kortty.telemetry.TelemetryEvents.GUIDE_PAGE_VIEWED, java.util.Map.of("page", page));
    }

    /** Reduces a full location URL to just the page filename, dropping the path, query, and fragment. */
    static String sanitizeGuidePage(String location) {
        if (location == null || location.isBlank()) {
            return null;
        }
        String stripped = location;
        int fragment = stripped.indexOf('#');
        if (fragment >= 0) {
            stripped = stripped.substring(0, fragment);
        }
        int query = stripped.indexOf('?');
        if (query >= 0) {
            stripped = stripped.substring(0, query);
        }
        int lastSlash = stripped.lastIndexOf('/');
        String page = lastSlash >= 0 ? stripped.substring(lastSlash + 1) : stripped;
        return page.isBlank() ? null : page;
    }

    /** True if the location points outside the bundled site (http/https/mailto/ftp) and should open externally. */
    private static boolean isExternal(String location) {
        String lower = location.toLowerCase(Locale.ROOT);
        return lower.startsWith("http://") || lower.startsWith("https://")
            || lower.startsWith("mailto:") || lower.startsWith("ftp://") || lower.startsWith("ftps://");
    }

    /** Opens {@code url} in the system browser via the app's {@code HostServices}. */
    private void openExternal(String url) {
        try {
            app.getHostServices().showDocument(url);
        } catch (Exception e) {
            logger.warn("Could not open external link from guide: {}", url, e);
        }
    }

    /** Sets the window icon from the bundled app icon; failures are ignored. */
    private void applyIcon() {
        try {
            URL iconUrl = getClass().getResource("/icon/kortty_icon.png");
            if (iconUrl != null) {
                stage.getIcons().add(new Image(iconUrl.toExternalForm()));
            }
        } catch (RuntimeException e) {
            logger.debug("Could not set guide window icon", e);
        }
    }

    /** Returns a minimal offline notice page linking to the online guide, shown when the bundled site is missing. */
    private String onlineFallbackHtml() {
        return "<!doctype html><html><head><meta charset=\"utf-8\">"
            + "<style>body{background:#07111d;color:#e6f3ff;font-family:sans-serif;"
            + "display:flex;flex-direction:column;align-items:center;justify-content:center;"
            + "height:100vh;margin:0}a{color:#38bdf8}</style></head><body>"
            + "<h1>korTTY Guide</h1>"
            + "<p>The bundled guide is not available in this build.</p>"
            + "<p><a href=\"" + ONLINE_FALLBACK_URL + "\">Open the online guide</a></p>"
            + "</body></html>";
    }

    // ---- Geometry persistence (mirrors JobSchedulerDialog, adapted for a Stage) ----

    /** Restores the saved window position/size, or centers on screen when the stored geometry is missing, too small, or off-screen. */
    private void restoreGeometry() {
        try {
            WindowGeometry stored = settings() != null ? settings().getGuideViewerGeometry() : null;
            // Shares the dialogs' off-screen recovery: a window left on a monitor that is gone,
            // or dragged so far out that no edge is left to grab, comes back into reach.
            WindowGeometry geometry = DialogGeometrySupport.sanitize(
                stored, DialogGeometrySupport.visualScreenBounds());
            if (geometry == null) {
                stage.centerOnScreen();
                return;
            }
            // Like the dialogs: a size measured at another UI font scale is stale, keep the
            // position and let the window size itself afresh.
            if (DialogGeometrySupport.uiFontScaleMatchesStoredGeometry()) {
                stage.setWidth(geometry.getWidth());
                stage.setHeight(geometry.getHeight());
            }
            stage.setX(geometry.getX());
            stage.setY(geometry.getY());
            stage.setMaximized(stored.isMaximized());
        } catch (Exception e) {
            logger.debug("Could not restore guide viewer geometry", e);
        }
    }

    /** Installs debounced listeners (once, on first show) that persist the window geometry on move/resize/maximize. */
    private void installGeometryPersistence() {
        if (geometryListenersInstalled) {
            return;
        }
        geometryListenersInstalled = true;
        geometrySaveDelay.setOnFinished(event -> saveGeometry());
        ChangeListener<Number> numberListener = (obs, oldV, newV) -> geometrySaveDelay.playFromStart();
        ChangeListener<Boolean> booleanListener = (obs, oldV, newV) -> geometrySaveDelay.playFromStart();
        stage.xProperty().addListener(numberListener);
        stage.yProperty().addListener(numberListener);
        stage.widthProperty().addListener(numberListener);
        stage.heightProperty().addListener(numberListener);
        stage.maximizedProperty().addListener(booleanListener);
    }

    /** Persists the current window position, size and maximized state to the global settings. */
    private void saveGeometry() {
        try {
            if (settings() == null) {
                return;
            }
            WindowGeometry geometry = new WindowGeometry(stage.getX(), stage.getY(), stage.getWidth(), stage.getHeight());
            geometry.setMaximized(stage.isMaximized());
            // Through the helper, so the UI font scale stamp restoreGeometry() checks stays current.
            DialogGeometrySupport.store(geometry, settings(), GlobalSettings::setGuideViewerGeometry);
            app.getGlobalSettingsManager().save();
        } catch (Exception e) {
            logger.debug("Could not save guide viewer geometry", e);
        }
    }

    /** Returns the current {@link GlobalSettings}, or {@code null} if the settings manager is unavailable. */
    private GlobalSettings settings() {
        return app.getGlobalSettingsManager() != null ? app.getGlobalSettingsManager().getSettings() : null;
    }

    /**
     * Tears down the viewer on the FX thread: flushes any pending geometry save,
     * stops the WebView, and clears the singleton. Idempotent and thread-safe.
     */
    private void dispose() {
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(this::dispose);
            return;
        }
        if (disposed) {
            return;
        }
        // Mark disposed FIRST so any in-flight load-worker callback becomes a no-op.
        disposed = true;
        // Flush any pending debounced geometry save before cancelling the timer, so a
        // quick move/resize-then-close doesn't drop the final window geometry.
        boolean geometrySavePending = geometrySaveDelay.getStatus() == Animation.Status.RUNNING;
        geometrySaveDelay.stop();
        if (geometrySavePending) {
            saveGeometry();
        }
        if (askPanel != null) {
            askPanel.dispose();
        }
        try {
            // Drop the page so the native WebKit context is released promptly.
            webView.getEngine().loadContent("");
        } catch (RuntimeException e) {
            logger.debug("Guide viewer dispose cleanup failed", e);
        }
        if (openInstance.get() == this) {
            openInstance = new WeakReference<>(null);
        }
    }
}
