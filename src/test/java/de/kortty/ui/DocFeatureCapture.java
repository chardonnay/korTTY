package de.kortty.ui;

import de.kortty.KorTTYApplication;
import de.kortty.codingagent.CodingAgentTestHarness;
import de.kortty.core.*;
import de.kortty.isolation.IsolationState;
import de.kortty.model.*;
import de.kortty.rag.*;
import de.kortty.shellintegration.ShellIntegrationSnippet;

import javafx.application.Platform;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.stage.*;

import java.nio.file.*;
import java.util.*;
import java.util.List;

public class DocFeatureCapture extends DocSceneExport {
    static List<String> names;
    static String name;
    static int phase;
    static Window window;
    static Parent root;
    static GlobalSettings settings;
    static AiProfile profile;
    static ServerConnection web;
    static Map<String, SettingsSection> sections =
            Map.of(
                    "backup",
                    SettingsSection.BACKUP,
                    "security",
                    SettingsSection.SECURITY,
                    "colors",
                    SettingsSection.COLORS,
                    "i18n",
                    SettingsSection.LANGUAGE,
                    "keyboard-shortcuts",
                    SettingsSection.KEYBOARD);

    static void off(Window w) {
        w.setX(-5600);
        w.setY(-4700);
    }

    public static void main(String[] args) throws Exception {
        Locale.setDefault(Locale.forLanguageTag(LANGUAGE));
        System.setProperty("TEST_MODE_KORTTY", "1");
        names = new ArrayList<>(List.of(args));
        Thread.ofPlatform()
                .daemon()
                .start(() -> {
                    try {
                        Thread.sleep(150000);
                    } catch (Exception e) {
                    }
                    Runtime.getRuntime().halt(8);
                });
        Platform.startup(() -> {
            try {
                Platform.setImplicitExit(false);
                app = new KorTTYApplication();
                app.init();
                settings = app.getGlobalSettingsManager().getSettings();
                settings.setLanguage(LANGUAGE);
                settings.setAiFeaturesEnabled(true);
                settings.setAiMemoryEnabled(true);
                settings.setOpenToolWindowsAsTabs(false);
                LanguageManager.getInstance().initialize(settings);
                settings.setAppDesign(AppDesign.NORMAL);
                AppDesignStyleSupport.initializeGlobalStyling(AppDesign.NORMAL);
                profile = new AiProfile();
                profile.setId("demo-profile");
                profile.setName("Workstation LLM");
                profile.setConnectionMode(AiConnectionMode.HTTP_API);
                profile.setApiUrl("http://127.0.0.1:1234/v1/chat/completions");
                profile.setModel("qwen3-8b");
                profile.setModelSelectionMode(AiModelSelectionMode.MANUAL);
                settings.setAiProfiles(new ArrayList<>(List.of(profile)));
                settings.setDefaultAiProfileId(profile.getId());
                owner = new Stage();
                off(owner);
                main = new MainWindow(owner);
                owner.setWidth(1250);
                owner.setHeight(800);
                off(owner);
                owner.show();
                off(owner);
                Window.getWindows()
                        .addListener(
                                (javafx.collections.ListChangeListener<Window>)
                                        change -> {
                                            while (change.next())
                                                for (Window w : change.getAddedSubList()) off(w);
                                        });
                var list =
                        (List<ServerConnection>)
                                invoke(
                                        ConnectionManagerScreenshotGenerator.class,
                                        "seedDemoConnections",
                                        settings);
                for (ServerConnection c : list) {
                    app.getConfigManager().addConnection(c);
                    if ("web-01".equals(c.getName())) web = c;
                }
                next();
            } catch (Throwable e) {
                e.printStackTrace();
                Runtime.getRuntime().halt(1);
            }
        });
    }

    static void next() {
        if (names.isEmpty()) {
            System.out.println("COMPLETE");
            Runtime.getRuntime().halt(0);
        }
        name = names.remove(0);
        phase = 0;
        dialog = null;
        root = null;
        window = null;
        System.out.println("START " + name);
        try {
            int w = 1280, h = 840;
            if (sections.containsKey(name) || name.equals("index")) {
                dialog =
                        new SettingsDialog(
                                owner,
                                app,
                                app.getConfigManager(),
                                settings,
                                app.getCredentialManager(),
                                app.getGpgKeyManager());
                ((SettingsDialog) dialog).setKeymapCatalogSource(main::keymapCatalog);
                h = 915;
            } else
                switch (name) {
                    case "connections", "jump-server" -> {
                        dialog = new ConnectionManagerDialog(owner, app);
                        h = 760;
                    }
                    case "ai-assistant",
                            "ai",
                            "ai-memory",
                            "local-models",
                            "ai-agent-designs",
                            "rag" -> {
                        if (name.equals("ai-memory"))
                            invoke(AiMemoryScreenshotGenerator.class, "installMemory", settings);
                        dialog = new AiManagerDialog(main);
                        w = 1360;
                        h = 900;
                    }
                    case "ai-tools" -> {
                        dialog =
                                new AiAgentDialog(
                                        owner,
                                        List.of(profile),
                                        "web-01",
                                        web,
                                        TerminalAgentExecutionTarget.TERMINAL_WINDOW,
                                        false,
                                        true,
                                        false,
                                        true,
                                        demo("Wie viel Speicher ist noch frei?", "How much disk space is free?"));
                        w = 970;
                        h = 690;
                    }
                    case "ascii-art" -> {
                        dialog = new AsciiArtBannerDialog(main);
                        w = 1110;
                        h = 802;
                    }
                    case "shell-integration" -> {
                        dialog =
                                new ShellIntegrationSetupDialog(
                                        owner, ShellIntegrationSnippet.BASH);
                        w = 950;
                        h = 740;
                    }
                    case "session-journal" -> {
                        invoke(
                                SessionJournalManagerScreenshotGenerator.class,
                                "seedDemoJournals",
                                app.getSessionJournalService(),
                                settings);
                        dialog = new SessionJournalManagerDialog(main);
                        w = 1480;
                        h = 800;
                    }
                    case "highlighting" -> {
                        var demo = HighlightRulesScreenshotGenerator.class;
                        dialog =
                                HighlightRulesDialog.buildForCapture(
                                        (GlobalSettings) invoke(demo, "demoSettings"),
                                        (List) field(demo, "DEMO_SNIPPETS"),
                                        (String) field(demo, "DEMO_SET_ID"),
                                        4,
                                        HighlightRulesDialog.DEFAULT_SAMPLE);
                        w = 1220;
                        h = 990;
                    }
                    case "terminal-effect-plugins" -> {
                        var m = app.getTerminalEffectPluginManager();
                        if (m.getPluginEntries().isEmpty()) m.load();
                        System.out.println("EFFECTS " + m.getPluginEntries().size());
                        dialog = new TerminalEffectPluginManagerDialog(owner, m);
                        w = 1280;
                        h = 665;
                    }
                    case "snippets" -> {
                        settings.setSnippetWorkspaceLibraryDividerPosition(.26);
                        settings.setSnippetManagerGeometry(
                                new WindowGeometry(-5000, -4300, 1450, 905));
                        var snippet =
                                (String)
                                        invoke(
                                                SnippetManagerScreenshotStage.class,
                                                "seedLibrary",
                                                app.getSnippetManager());
                        main.showSnippetWorkspace(snippet);
                        dialog = invoke(SnippetManagerScreenshotStage.class, "workspaceOf", main);
                        w = 1450;
                        h = 905;
                    }
                    case "ai-swarm" -> {
                        var tab = new SwarmAgentTab(main, demo("KI-Schwarm", "AI swarm"), profile, LANGUAGE, null, false);
                        dialog = tab;
                        stage(new TabPane(tab), 1320, 800);
                    }
                    case "coding-agents" -> {
                        var harness = new CodingAgentTestHarness();
                        var fixture = new CodingAgentSmokeFixture(harness);
                        TabPane tabs = new TabPane();
                        var api = fixture.addTab(tabs, CodingAgentSmokeFixture.TAB_API);
                        var webTab = fixture.addTab(tabs, CodingAgentSmokeFixture.TAB_WEB);
                        fixture.populate(
                                new CodingAgentSmokeFixture.PaneIds(
                                        CodingAgentSmokeFixture.paneOf(api, 0),
                                        CodingAgentSmokeFixture.paneOf(api, 1),
                                        CodingAgentSmokeFixture.paneOf(webTab, 0)));
                        var dash = new DashboardView(tabs, (tab, action) -> {}, connection -> null);
                        dash.setCodingAgentRegistry(fixture.registry());
                        dash.setPaneLocator(fixture);
                        dash.setPaneActionHandler((tab, widget, pane, action) -> {});
                        stage(dash, 494, 346);
                        dash.refresh();
                        dialog = dash;
                    }
                    case "session-isolation", "terminal" -> {
                        TabPane tabs = new TabPane();
                        for (int i = 0; i < 3; i++) {
                            var label =
                                    name.equals("terminal")
                                            ? List.of("web-01", "db-primary", "bastion").get(i)
                                            : List.of("sandboxed", "process", "plain").get(i);
                            var c = new ServerConnection(label, label + ".example", 22, "demo");
                            var tab = new TerminalTab(c, null);
                            tabs.getTabs().add(tab);
                            var widget =
                                    new KorttyTermWidget(
                                            80,
                                            24,
                                            RemoteSidebarScreenshotGenerator
                                                    .terminalSettingsProvider(
                                                            settings.getDefaultTerminalSettings()));
                            widget.setTtyConnector(
                                    new RemoteSidebarScreenshotGenerator.DemoConnector(
                                            RemoteSidebarScreenshotGenerator.transcript()
                                                            .replace("web01", label)
                                                    + "\033[?25l"));
                            tab.setContent(widget.getPane());
                            widget.start();
                            if (name.equals("session-isolation"))
                                tab.setIsolationMarkers(
                                        new IsolationMarkers.Markers(
                                                List.of(
                                                                IsolationState.SANDBOXED,
                                                                IsolationState.PROCESS,
                                                                IsolationState.NONE)
                                                        .get(i),
                                                null,
                                                null,
                                                i == 0 ? "Inkognito" : null,
                                                1,
                                                i == 0 ? 1 : 0,
                                                i == 1 ? 1 : 0,
                                                null));
                        }
                        dialog = tabs;
                        stage(tabs, 1020, 340);
                    }
                    default -> throw new RuntimeException(name);
                }
            if (dialog instanceof Dialog<?> d) {
                if (!d.isShowing()) DialogThemeHelper.applyTheme(d);
                var pane = d.getDialogPane();
                pane.setMinSize(w, h);
                pane.setPrefSize(w, h);
                pane.setMaxSize(w, h);
                d.setX(-5000);
                d.setY(-4200);
                if (!d.isShowing()) d.show();
                window = pane.getScene().getWindow();
                off(window);
                window.sizeToScene();
                off(window);
                root = pane;
            }
            later(700, DocFeatureCapture::advance);
        } catch (Throwable e) {
            fail(e);
        }
    }

    static void stage(Parent p, int w, int h) {
        Stage st = new Stage();
        off(st);
        st.setScene(new Scene(p, w, h));
        AppDesignStyleSupport.registerApplicationBaseStyles(st.getScene());
        st.show();
        off(st);
        AppDesignStyleSupport.applyToWindow(st, AppDesign.NORMAL, true);
        root = p;
        window = st;
    }

    static void fail(Throwable e) {
        System.err.println("FAILED " + name);
        e.printStackTrace();
        finish();
    }

    static void finish() {
        if (window != null && window != owner) window.hide();
        later(200, () -> Platform.runLater(DocFeatureCapture::next));
    }

    static void advance() {
        try {
            change();
            later(
                    phase == 0 ? 800 : 430,
                    () -> {
                        try {
                            shot(name + (phase == 0 ? "" : "-" + phase), root);
                            if (++phase == 3) finish();
                            else later(90, DocFeatureCapture::advance);
                        } catch (Throwable e) {
                            fail(e);
                        }
                    });
        } catch (Throwable e) {
            fail(e);
        }
    }

    static void change() throws Exception {
        int i = phase;
        if (sections.containsKey(name) && i == 0)
            ((SettingsDialog) dialog).selectSection(sections.get(name));
        switch (name) {
            case "connections", "jump-server" -> {
                var tree = (ConnectionManagerTreeView) get(dialog, "treeView");
                if (i == 0)
                    invoke(ConnectionManagerScreenshotGenerator.class, "addTeamwork", dialog);
                String server =
                        name.equals("jump-server")
                                ? List.of("bastion", "web-01", "db-primary").get(i)
                                : i == 0 ? "db-primary" : "web-01";
                tree.selectConnection(
                        (ServerConnection)
                                invoke(
                                        ConnectionManagerScreenshotGenerator.class,
                                        "local",
                                        dialog,
                                        server));
                if (i == 2 || name.equals("jump-server")) invoke(dialog, "setMapMode", true);
            }
            case "index" -> {
                if (i > 0)
                    ((SettingsDialog) dialog)
                            .selectSection(
                                    i == 1 ? SettingsSection.APPEARANCE : SettingsSection.FONT);
            }
            case "colors" -> {
                if (i > 0)
                    ((ColorPicker)
                                    get(
                                            dialog,
                                            i == 1 ? "foregroundColorPicker" : "cursorColorPicker"))
                            .setValue(Color.web("#54e4c2"));
            }
            case "security" -> {
                if (i == 1)
                    ((CheckBox) get(dialog, "temporarySshKeyEnabledCheck")).setSelected(true);
            }
            case "backup" -> {
                if (i == 1)
                    ((Spinner<Integer>) get(dialog, "maxBackupSpinner"))
                            .getValueFactory()
                            .setValue(15);
            }
            case "keyboard-shortcuts" -> {
                if (i > 0)
                    ((TextField) get(get(dialog, "keyboardPage"), "filterField"))
                            .setText(i == 1 ? "Tab" : demo("Kopieren", "Copy"));
            }
            case "i18n" -> {
                if (i > 0)
                    ((ComboBox) get(dialog, "languageCombo"))
                            .getSelectionModel()
                            .select(i == 1 ? 0 : 1);
            }
            case "ai-assistant", "ai", "local-models", "ai-memory", "rag", "ai-agent-designs" -> {
                var d = (AiManagerDialog) dialog;
                var tabs = (TabPane) get(d, "tabPane");
                if (i == 0)
                    System.out.println(
                            "TABS " + tabs.getTabs().stream().map(Tab::getText).toList());
                if (name.equals("ai-agent-designs")) d.selectAgentDesign();
                if (name.equals("ai")) {
                    invoke(AiProfilesTabScreenshotGenerator.class, "selectProfilesTab", d);
                    if (i == 0)
                        invoke(AiProfilesTabScreenshotGenerator.class, "fillDemoProfile", d);
                }
                if (name.equals("ai-memory"))
                    for (Tab t : tabs.getTabs())
                        if (t.getText().equals(I18n.get("settings.tab.aiMemory")))
                            tabs.getSelectionModel().select(t);
                if (name.equals("rag"))
                    tabs.getSelectionModel().select((Tab) get(d, "knowledgeTab"));
                if (name.equals("rag") && i > 0) {
                    Object store = get(d, "knowledgeStorePane");
                    var cfg = (RagConfigurationManager) get(store, "configuration");
                    if (i == 1)
                        cfg.create(
                                new RagStore(
                                        "manual",
                                        demo("Handbuch", "Manual"),
                                        RagStoreType.LOCAL_HNSW,
                                        Path.of("C:/Demo/Index"),
                                        null,
                                        null,
                                        null));
                    if (i == 2)
                        cfg.setSources(
                                "manual",
                                List.of(
                                        new RagSource(
                                                "docs",
                                                "Dokumentation",
                                                Path.of("C:/Demo/docs"),
                                                RagSourceType.DIRECTORY,
                                                RagSyncMode.MANUAL,
                                                true,
                                                List.of("*.md"),
                                                List.of())));
                    ((RagKnowledgeStorePane) store).refresh();
                }
                if (name.equals("local-models")) {
                    tabs.getSelectionModel().select((Tab) get(d, "localModelsTab"));
                    var pane = (LocalModelManagerPane) get(d, "localModelManagerPane");
                    if (i == 0) LocalModelsTabScreenshotGenerator.fillInstalled(pane);
                    pane.selectPage(
                            i == 1
                                    ? LocalModelManagerPane.Page.LIBRARY
                                    : LocalModelManagerPane.Page.MINE);
                    if (i == 1)
                        invoke(LocalModelsTabScreenshotGenerator.class, "fillDemoHubResults", pane);
                }
                if (name.equals("ai-assistant"))
                    tabs.getSelectionModel().select(i == 0 ? 0 : i == 1 ? 2 : 5);
            }
            case "ai-tools" -> {
                if (i == 1)
                    ((TextArea) get(dialog, "promptArea"))
                            .setText(
                                    demo("Zeige den freien Speicherplatz auf dem Server. Ändere keine Dateien.", "Show free disk space on the server. Do not change any files."));
                if (i == 2) ((CheckBox) get(dialog, "mirrorFinalAnswerCheck")).setSelected(true);
            }
            case "ai-swarm" -> {
                if (i > 0)
                    ((TextArea) get(dialog, "promptInputArea"))
                            .setText(
                                    i == 1
                                            ? demo("Vergleiche den freien Speicher.", "Compare free disk space.")
                                            : demo("Vergleiche den freien Speicher und fasse die Ergebnisse als Tabelle zusammen.", "Compare free disk space and summarize the results in a table."));
            }
            case "terminal-effect-plugins" ->
                    ((TableView) get(dialog, "table"))
                            .getSelectionModel()
                            .select(i == 0 ? 0 : i == 1 ? 3 : 6);
            case "ascii-art" -> {
                ((TextField) get(dialog, "inputField")).setText(i == 0 ? "HI" : "korTTY");
                if (i == 2) ((ComboBox) get(dialog, "styleCombo")).getSelectionModel().select(2);
            }
            case "shell-integration" -> {
                if (i > 0) ((TabPane) root.lookup(".tab-pane")).getSelectionModel().select(i);
            }
            case "highlighting" -> {
                if (i > 0)
                    for (Node n : root.lookupAll(".table-view"))
                        if (n instanceof TableView t && t.getItems().size() >= 5)
                            t.getSelectionModel().select(i == 1 ? 1 : 4);
            }
            case "session-journal" -> {
                var t = (TreeTableView) get(dialog, "table");
                invoke(SessionJournalManagerScreenshotGenerator.class, "expandAll", t.getRoot());
                t.getSelectionModel().select(i);
            }
            case "terminal", "session-isolation" ->
                    ((TabPane) dialog).getSelectionModel().select(i);
        }
    }
}
