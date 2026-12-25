package de.kortty.ui;

import atlantafx.base.theme.CupertinoDark;
import de.kortty.core.ConfigurationManager;
import de.kortty.core.CredentialManager;
import de.kortty.core.GPGKeyManager;
import de.kortty.core.GlobalSettingsManager;
import de.kortty.core.LanguageManager;
import de.kortty.model.GlobalSettings;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.scene.control.TitledPane;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.paint.Color;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Real SettingsDialog: types into the search line, checks the results, chooses one on a page that
 * was never opened and checks that the page is selected, the option scrolled into view, coloured and
 * focused; Enter and Esc in the search line must not close the dialog. Writes
 * {@code settings-search-results.png} and {@code settings-search-hit.png}.
 *
 * <p>{@code -Dkortty.smoke.design=normal} for the Normal design (guide screenshots), default
 * AtlantaFX Cupertino Dark; {@code -Dkortty.smoke.lang=de} for German; {@code -Dkortty.smoke.query}
 * for the query (default "scroll").</p>
 */
public final class SettingsSearchSmoke {
    private SettingsSearchSmoke() { }

    public static void main(String[] args) throws Exception {
        Path home = Files.createTempDirectory("kortty-settings-search-smoke");
        System.setProperty("user.home", home.toString());
        String lang = System.getProperty("kortty.smoke.lang", "en");
        Locale.setDefault(Locale.forLanguageTag(lang));
        Path output = Path.of(args.length > 0 ? args[0] : "build/smoke").toAbsolutePath();
        Files.createDirectories(output);
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.startup(() -> {
            Platform.setImplicitExit(false);
            if (!"normal".equalsIgnoreCase(System.getProperty("kortty.smoke.design", "cupertino-dark"))) {
                Application.setUserAgentStylesheet(new CupertinoDark().getUserAgentStylesheet());
            }
            try {
                run(home, output, lang, done, failure);
            } catch (Throwable problem) {
                failure.set(problem);
                done.countDown();
            }
        });
        boolean finished = done.await(90, TimeUnit.SECONDS);
        int code = 0;
        if (!finished) {
            System.err.println("SettingsSearchSmoke TIMEOUT");
            code = 2;
        } else if (failure.get() != null) {
            failure.get().printStackTrace();
            code = 1;
        } else {
            System.out.println("SettingsSearchSmoke OK");
        }
        int exit = code;
        new Thread(() -> Runtime.getRuntime().halt(exit)).start();
    }

    private static void run(Path home, Path output, String lang, CountDownLatch done,
                            AtomicReference<Throwable> failure) throws Exception {
        GlobalSettingsManager manager = new GlobalSettingsManager(home.resolve(".kortty"));
        GlobalSettings settings = manager.getSettings();
        settings.setLanguage(lang);
        LanguageManager.getInstance().initialize(settings);
        if (Boolean.getBoolean("kortty.smoke.screens")) {
            settings.setLogDirectoryPath("C:/Demo/korTTY/logs");
        }
        var application = Boolean.getBoolean("kortty.smoke.screens")
            ? SettingsTabScreenshotStage.applicationWithThemes(home.resolve(".kortty")) : null;
        SettingsDialog dialog = new SettingsDialog(null, application, new ConfigurationManager(home), settings,
            new CredentialManager(home), new GPGKeyManager(home));
        dialog.setKeymapCatalogSource(() -> KeymapSupport.catalog(
            KeyboardTabScreenshotGenerator.demoMenus(), de.kortty.core.KeyChord.Os.current()));
        DialogThemeHelper.applyTheme(dialog);
        // Without a running application the helper falls back to the Normal design's terminal.css;
        // give the dark run the AtlantaFX components sheet korTTY loads for that design.
        if (!"normal".equalsIgnoreCase(System.getProperty("kortty.smoke.design", "cupertino-dark"))) {
            AppDesignStyleSupport.syncApplicationBaseStylesheets(dialog.getDialogPane().getStylesheets(),
                de.kortty.model.AppDesign.ATLANTAFX_CUPERTINO_DARK);
        }
        TabPane tabs = field(dialog, "mainTabPane", TabPane.class);
        SettingsSearchBar search = dialog.settingsSearch();
        require(search != null, "the dialog has a search line");

        long pendingBefore = tabs.getTabs().stream().filter(LazyTabContent::isPending).count();
        // Every page but the keyboard one (built on first selection) offers options before it is opened.
        List<String> empty = new ArrayList<>();
        for (Tab tab : tabs.getTabs()) {
            long options = search.candidates().stream()
                .filter(candidate -> !candidate.tab() && candidate.target().section() == tab).count();
            if (options == 0 && tab.getUserData() != SettingsSection.KEYBOARD) {
                empty.add(tab.getText());
            }
        }
        require(empty.isEmpty(), "pages without searchable options: " + empty);
        long pendingAfter = tabs.getTabs().stream().filter(LazyTabContent::isPending).count();
        System.out.println("candidates=" + search.candidates().size() + " pendingTabs=" + pendingAfter);
        require(pendingAfter == pendingBefore, "searching attaches no page");

        dialog.getDialogPane().setPrefSize(1160, 850);
        dialog.show();
        Scene scene = dialog.getDialogPane().getScene();

        SettingsWorkspace workspace = field(dialog, "workspace", SettingsWorkspace.class);
        if (Boolean.getBoolean("kortty.smoke.workspace")) {
            for (var design : de.kortty.model.AppDesign.values()) {
                AppDesignStyleSupport.applyUserAgentStylesheet(design);
                AppDesignStyleSupport.applyToOpenWindows(design);
                for (var page : SettingsWorkspace.Page.values()) {
                    workspace.show(page);
                    scene.getRoot().applyCss();
                    scene.getRoot().layout();
                    var button = (javafx.scene.control.Button) workspace.lookup("#settings-view-" + page);
                    require(button != null && button.getBorder() != null
                        && button.getBorder().getStrokes().stream().anyMatch(stroke ->
                            stroke.getWidths().getBottom() >= 2 && !Color.TRANSPARENT.equals(stroke.getBottomStroke())),
                        design + " missing navigation marker on " + page);
                }
                workspace.show(SettingsWorkspace.Page.AREAS);
                layout(scene);
                ((Button) workspace.lookup("#settings-open-terminal")).fire();
                layout(scene);
                require(workspace.lookup("#settings-topic-TERMINAL") != null
                    && workspace.lookup(".settings-block") != null && workspace.lookup("#settings-preview-panel") != null,
                    design + " opens integrated terminal settings");
                System.out.println("Workspace OK " + design);
            }
            AppDesignStyleSupport.applyUserAgentStylesheet(de.kortty.model.AppDesign.NORMAL);
            AppDesignStyleSupport.applyToOpenWindows(de.kortty.model.AppDesign.NORMAL);
        }
        for (var page : java.util.List.of(SettingsWorkspace.Page.AREAS, SettingsWorkspace.Page.HOME)) {
            workspace.show(page);
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            CodingAgentSmokeFixture.writePng(CodingAgentSmokeFixture.snapshot(scene, 2, Color.web("#1e1e1e")),
                output.resolve("settings-" + page.name().toLowerCase(Locale.ROOT) + ".png").toFile());
        }

        for (int i = 0; i < 6; i++) {
            workspace.show(SettingsWorkspace.Page.HOME);
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            ((javafx.scene.control.Button) workspace.lookup("#settings-group-" + i)).fire();
            scene.getRoot().applyCss();
            scene.getRoot().layout();
        }
        workspace.show(SettingsWorkspace.Page.HOME);
        scene.getRoot().applyCss();
        scene.getRoot().layout();
        var size = (javafx.scene.control.Spinner<?>) workspace.lookup("#workspace-fontSize");
        Object initial = size.getValue();
        size.increment();
        require(!initial.equals(size.getValue()), "Quick access changes the font size");
        workspace.show(SettingsWorkspace.Page.AREAS);
        scene.getRoot().applyCss();
        scene.getRoot().layout();
        var shared = (javafx.scene.control.Spinner<?>) workspace.lookup("#workspace-fontSize");
        require(shared.getValue().equals(size.getValue()), "The preview shares the draft");
        workspace.show(SettingsWorkspace.Page.CHANGES);
        scene.getRoot().applyCss();
        scene.getRoot().layout();
        var undo = workspace.lookupAll(".button").stream()
            .filter(node -> node instanceof javafx.scene.control.Button b && "↶".equals(b.getText()))
            .map(javafx.scene.control.Button.class::cast).findFirst().orElseThrow();
        undo.fire();
        require(initial.equals(size.getValue()), "Undo restores the original value");
        workspace.show(SettingsWorkspace.Page.HOME);
        String query = System.getProperty("kortty.smoke.query", "scroll");
        search.field().requestFocus();
        search.field().setText(query);
        require(search.results().isVisible(), "results show while typing");
        require(!search.results().getItems().isEmpty(), "\"" + query + "\" finds something");
        search.results().getItems().forEach(match -> System.out.println("  hit: " + match.candidate().label()
            + " — " + match.candidate().context() + " (" + match.score() + ")"));
        CodingAgentSmokeFixture.writePng(CodingAgentSmokeFixture.snapshot(scene, 2, Color.web("#1e1e1e")),
            output.resolve("settings-search-results.png").toFile());

        // Enter picks the selected result — not the dialog's Save button.
        SettingsSearchMatcher.Match<SettingsSearchBar.Target> chosen = search.results().getItems().stream()
            .filter(match -> match.candidate().target().node() != null
                && LazyTabContent.isPending(match.candidate().target().section()))
            .findFirst().orElse(search.results().getItems().getFirst());
        search.results().getSelectionModel().select(chosen);
        press(search.field(), KeyCode.ENTER);
        require(dialog.isShowing(), "Enter in the search line keeps the dialog open");
        require(!search.results().isVisible(), "choosing hides the results");
        SettingsSearchBar.Target target = chosen.candidate().target();
        require(tabs.getSelectionModel().getSelectedItem() == target.section(), "the option's page is selected");

        Platform.runLater(() -> Platform.runLater(() -> {
            try {
                Node node = target.node();
                if (node != null) {
                    require(search.highlighted().contains(node), "the option is coloured");
                    require(node.getStyleClass().contains(SettingsSearchBar.HIT_STYLE_CLASS)
                        || node.getStyleClass().contains(SettingsSearchBar.HIT_CONTROL_STYLE_CLASS), "hit style class set");
                    for (Object step : target.path()) {
                        if (step instanceof ScrollPane scroll) {
                            Bounds viewport = scroll.localToScene(scroll.getLayoutBounds());
                            Bounds hit = node.localToScene(node.getBoundsInLocal());
                            require(viewport.intersects(hit), "the option is scrolled into view");
                        }
                    }
                    Node focus = scene.getFocusOwner();
                    System.out.println("chosen=" + chosen.candidate().label() + " on " + target.section().getText()
                        + " highlighted=" + search.highlighted().size() + " focus=" + (focus != null ? focus.getClass().getSimpleName() : null));
                }
                CodingAgentSmokeFixture.writePng(CodingAgentSmokeFixture.snapshot(scene, 2, Color.web("#1e1e1e")),
                    output.resolve("settings-search-hit.png").toFile());

                // Esc clears a search first instead of closing the dialog.
                search.field().requestFocus();
                search.field().setText("zzzz-nothing");
                require(search.results().isVisible() && search.results().getItems().isEmpty(), "no match shows the empty list");
                press(search.field(), KeyCode.ESCAPE);
                require(dialog.isShowing(), "Esc in a filled search line keeps the dialog open");
                require(search.field().getText().isEmpty(), "Esc clears the search");

                // The ✕ button: hidden on an empty line, shown with text, one click empties the search.
                require(!search.clearButton().isVisible(), "no clear button on an empty search line");
                search.field().setText("backup");
                require(search.clearButton().isVisible(), "the clear button shows while there is text");
                CodingAgentSmokeFixture.writePng(CodingAgentSmokeFixture.snapshot(scene, 2, Color.web("#1e1e1e")),
                    output.resolve("settings-search-clear.png").toFile());
                search.clearButton().fire();
                require(search.field().getText().isEmpty(), "the clear button empties the search");
                require(!search.results().isVisible(), "clearing hides the results");
                require(!search.clearButton().isVisible(), "the clear button hides again");

                Hyperlink guide = (Hyperlink) scene.lookup("#settings-guide-link");
                require(guide != null && guide.isVisible(), "the manual link is shown");
                require(guide.getTooltip().getText().contains(target.section().getText()), "the link names the page");
                verifyAssistant(dialog, workspace, home);
                verifySectionEditors(dialog, workspace, tabs, scene);
                if (Boolean.getBoolean("kortty.smoke.screens")) {
                    for (SettingsSection section : SettingsSection.values()) {
                        dialog.selectSection(section);
                        scene.getRoot().applyCss();
                        scene.getRoot().layout();
                        require(tabs.getSelectionModel().getSelectedItem().getUserData() == section,
                            "Shortcut opens " + section);
                        CodingAgentSmokeFixture.writePng(CodingAgentSmokeFixture.snapshot(scene, 2, Color.web("#1e1e1e")),
                            output.resolve("global-" + section.name().toLowerCase(Locale.ROOT) + ".png").toFile());
                    }
                }
            } catch (Throwable problem) {
                failure.set(problem);
            } finally {
                done.countDown();
            }
        }));
    }

    private static void verifySectionEditors(SettingsDialog dialog, SettingsWorkspace workspace, TabPane tabs,
                                             Scene scene) throws Exception {
        workspace.show(SettingsWorkspace.Page.AREAS);
        layout(scene);
        ((Button) workspace.lookup("#settings-preview-snippet")).fire();
        ((Button) workspace.lookup("#settings-preview-terminal")).fire();
        require(workspace.lookup("#workspace-fontSize") != null, "Switching samples keeps the design controls");
        ((Button) workspace.lookup("#settings-open-terminal")).fire();
        layout(scene);
        require(workspace.lookup("#settings-topic-TERMINAL") != null
            && workspace.lookup("#settings-preview-panel") != null, "Terminal opens beside the live preview");
        require(tabs.getScene() == null, "The legacy tab strip is not mounted");
        var columns = field(dialog, "columnsSpinner", Spinner.class);
        Object previous = columns.getValue();
        columns.increment();
        require(((javafx.scene.control.Label) workspace.lookup("#settings-preview-details")).getText()
            .startsWith(columns.getValue() + " × "), "Preview responds to the actual terminal field");
        ((Button) workspace.lookup("#settings-topic-WINDOW")).fire();
        layout(scene);
        ((Button) workspace.lookup("#settings-topic-TERMINAL")).fire();
        layout(scene);
        require(columns.getScene() == scene && !previous.equals(columns.getValue()), "Draft survives section switches");
        workspace.show(SettingsWorkspace.Page.TREE);
        layout(scene);
        require(columns.getScene() == scene && !previous.equals(columns.getValue()), "Tree uses the same editor");
        columns.decrement();
        for (SettingsSection section : SettingsSection.values()) {
            workspace.show(SettingsWorkspace.Page.HOME);
            dialog.selectSection(section);
            layout(scene);
            Node content = tabs.getSelectionModel().getSelectedItem().getContent();
            require(content != null && content.getScene() == scene
                    && workspace.lookup("#settings-topic-" + section) != null,
                section + " attached in the workspace");
            Node editor = content instanceof ScrollPane pane ? pane.getContent() : content;
            require(editor instanceof SettingsForm form && form.getChildren().stream().anyMatch(TitledPane.class::isInstance),
                section + " uses groups");
        }
        dialog.selectSection(SettingsSection.TERMINAL);
        layout(scene);
        var alphabet = field(dialog, "quickSelectAlphabetField", TextField.class);
        var search = dialog.settingsSearch();
        var target = search.candidates().stream().map(SettingsSearchMatcher.Candidate::target)
            .filter(t -> t.node() != null && SettingsSearchBar.rowOf(t.node()).contains(alphabet))
            .findFirst().orElseThrow(() -> new AssertionError("Closed quick selection group not indexed"));
        var block = target.path().stream().filter(TitledPane.class::isInstance).map(TitledPane.class::cast)
            .findFirst().orElseThrow();
        block.setExpanded(false);
        workspace.show(SettingsWorkspace.Page.HOME);
        search.reveal(target);
        layout(scene);
        require(block.isExpanded() && alphabet.getScene() == scene, "Search expands the destination group");
        block.setExpanded(false);
        String original = alphabet.getText();
        alphabet.setText("aaaa");
        workspace.show(SettingsWorkspace.Page.HOME);
        var pane = dialog.getDialogPane();
        var save = pane.getButtonTypes().stream().filter(t -> t.getButtonData().isDefaultButton()).findFirst().orElseThrow();
        ((Button) pane.lookupButton(save)).fire();
        layout(scene);
        require(dialog.isShowing() && block.isExpanded() && alphabet.getScene() == scene,
            "Validation reveals the invalid field inside a closed group");
        alphabet.setText(original);
        block.setExpanded(false);
        ((ScrollPane) target.section().getContent()).setVvalue(0);
        System.out.println("Section editors OK");
    }

    private static void layout(Scene scene) {
        scene.getRoot().applyCss();
        scene.getRoot().layout();
    }

    private static void press(Node node, KeyCode code) {
        Event.fireEvent(node, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    @SuppressWarnings("unchecked")
    private static void verifyAssistant(SettingsDialog dialog, SettingsWorkspace workspace, Path home) throws Exception {
        var folder = field(dialog, "autoBackupDirectoryField", javafx.scene.control.TextField.class);
        var credentials = (javafx.scene.control.ComboBox<de.kortty.model.StoredCredential>)
            field(dialog, "backupCredentialCombo", javafx.scene.control.ComboBox.class);
        var demo = new de.kortty.model.StoredCredential();
        demo.setName("Demo");
        demo.setUsername("demo");
        credentials.getItems().add(demo);
        String previous = folder.getText();
        workspace.show(SettingsWorkspace.Page.ASSISTANT);
        workspace.applyCss();
        ((javafx.scene.control.TextField) workspace.lookup("#settings-assistant-folder")).setText(home.toString());
        for (int step = 0; step < 4; step++) {
            workspace.applyCss();
            if (step == 1) {
                var choice = (javafx.scene.control.ComboBox<?>) workspace.lookup("#settings-assistant-credential");
                choice.getSelectionModel().selectFirst();
            }
            require(previous.equals(folder.getText()), "Wizard edits are staged");
            var next = (javafx.scene.control.Button) workspace.lookup("#settings-assistant-next");
            require(!next.isDisabled(), "Valid assistant step " + step);
            next.fire();
        }
        require(folder.getText().equals(home.toString()) && credentials.getValue() == demo,
            "Assistant transfers the choices to Backup");
        folder.setText(previous);
        credentials.getSelectionModel().clearSelection();
        credentials.getItems().remove(demo);
    }

    private static <T> T field(Object owner, String name, Class<T> type) throws ReflectiveOperationException {
        Field field = owner.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return type.cast(field.get(owner));
    }
}
