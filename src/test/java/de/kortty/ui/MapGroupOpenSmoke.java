package de.kortty.ui;

import de.kortty.KorTTYApplication;
import de.kortty.core.LanguageManager;
import de.kortty.core.OpenSshKnownHostsParser;
import de.kortty.core.SshHostKeyTrustManager;
import de.kortty.model.*;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.event.Event;
import javafx.geometry.Bounds;
import javafx.scene.control.*;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.scene.Node;
import javafx.scene.robot.Robot;
import javafx.stage.Stage;
import javafx.stage.Window;
import javax.imageio.ImageIO;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;

/**
 * Exercises real map context-menu actions against a disposable SSH server and captures the UI.
 * The server must accept the supplied private key for web01, web02, db01 and worker01, and the
 * known_hosts file must contain the trusted key for its loopback address and forwarded port.
 */
public final class MapGroupOpenSmoke {
    private static MainWindow window;
    private static Stage stage;
    private static KorTTYApplication app;
    private static TabPane tabs;
    private static Path output;
    private static final List<ServerConnection> production = new ArrayList<>();
    private static String groupName;

    public static void main(String[] args) throws Exception {
        if (args.length != 5) throw new IllegalArgumentException("port, private key, known_hosts, output, language required");
        System.setProperty("user.home", Files.createTempDirectory("kortty-map-group-smoke").toString());
        Locale.setDefault(Locale.forLanguageTag(args[4]));
        output = Files.createDirectories(Path.of(args[3]));
        Queue<Throwable> uncaught = new ConcurrentLinkedQueue<>();
        Platform.startup(() -> Platform.setImplicitExit(false));
        try {
            fx(() -> {
                app = new KorTTYApplication(); app.init();
                Thread.UncaughtExceptionHandler appHandler = Thread.getDefaultUncaughtExceptionHandler();
                Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
                    uncaught.add(error);
                    if (appHandler != null) appHandler.uncaughtException(thread, error);
                });
                var settings = app.getGlobalSettingsManager().getSettings();
                settings.setLanguage(args[4]); settings.setAppDesign(AppDesign.NORMAL);
                LanguageManager.getInstance().initialize(settings);
                AppDesignStyleSupport.initializeGlobalStyling(settings.getAppDesign());
                char[] temporaryMasterPassword = UUID.randomUUID().toString().toCharArray();
                try {
                    app.getMasterPasswordManager().setupPassword(temporaryMasterPassword);
                } finally {
                    Arrays.fill(temporaryMasterPassword, '\0');
                }
                SshHostKeyTrustManager.shared().importKnownHosts(OpenSshKnownHostsParser.read(Path.of(args[2])), false);
                groupName = "de".equals(args[4]) ? "Produktion" : "Production";
                for (String user : List.of("web01", "web02", "db01", "worker01")) {
                    ServerConnection connection = new ServerConnection(user, "127.0.0.1", Integer.parseInt(args[0]), user);
                    connection.setAuthMethod(AuthMethod.PUBLIC_KEY); connection.setPrivateKeyPath(Path.of(args[1]).toAbsolutePath().toString());
                    connection.setGroup(groupName); app.getConfigManager().addConnection(connection); production.add(connection);
                }
                ServerConnection unrelated = new ServerConnection("staging", "staging.example.invalid", 22, "test");
                unrelated.setGroup("Staging"); app.getConfigManager().addConnection(unrelated);
                stage = new Stage(); window = new MainWindow(stage); window.show();
                stage.setX(35); stage.setY(35); stage.setWidth(1250); stage.setHeight(820);
                tabs = (TabPane) field(window, "tabPane");
                return null;
            });
            // Every option originates from the real map menu; the request is handed to the same
            // MainWindow entry point used after the Connection Manager dialog closes.
            exercise(MapGroupOpenRequest.Layout.TABS, false, "map-group-tabs.png", true);
            exercise(MapGroupOpenRequest.Layout.GRID, false, "map-group-grid.png", false);
            exercise(MapGroupOpenRequest.Layout.HORIZONTAL, true, "map-group-horizontal.png", false);
            exercise(MapGroupOpenRequest.Layout.VERTICAL, true, "map-group-vertical.png", false);
            exercise(MapGroupOpenRequest.Layout.GRID, true, null, false);
            // Both a failed secondary and a failed primary leave healthy sessions usable.
            ServerConnection bad = new ServerConnection("unreachable", "127.0.0.1", 1, "demo");
            bad.setAuthMethod(AuthMethod.PUBLIC_KEY); bad.setPrivateKeyPath(production.getFirst().getPrivateKeyPath());
            bad.setConnectionTimeoutSeconds(1); bad.setRetryCount(1);
            for (List<ServerConnection> group : List.of(
                List.of(production.get(0), bad, production.get(1), production.get(2)),
                List.of(bad, production.get(0), production.get(1), production.get(2)))) {
                fx(() -> { window.openMapGroup(new MapGroupOpenRequest(groupName, group, MapGroupOpenRequest.Layout.GRID)); return null; });
                await(() -> connectedPanes() == 3 && terminalTabs().size() == 1, "remaining group members after failed pane");
                if (group.getFirst() == bad) {
                    await(() -> terminalTabs().getFirst().getText().contains("(DISCONNECT)") && connectedPanes() == 3,
                        "primary connection failure does not close the connected sibling panes");
                }
                fx(() -> { closeTerminals(); return null; });
            }
        } finally {
            fx(() -> { closeTerminals(); if (stage != null) stage.hide(); return null; });
            Platform.exit();
        }
        // Windows I/O cancellation can report a late exception after the last SSH session closes.
        Thread.sleep(1000);
        if (!uncaught.isEmpty()) throw new AssertionError("Uncaught exception during the live SSH smoke", uncaught.peek());
        System.out.println("Map group actions, all layouts, independent SSH sessions, partial failure and clean shutdown OK");
        System.exit(0);
    }

    private static void exercise(MapGroupOpenRequest.Layout requested, boolean chooseLayout, String screenshot, boolean captureMenu) throws Exception {
        ConnectionManagerDialog manager = fx(() -> {
            ConnectionManagerDialog dialog = new ConnectionManagerDialog(stage, app);
            dialog.getDialogPane().setPrefSize(1200, 735); dialog.show();
            dialog.getDialogPane().getScene().getWindow().setX(50); dialog.getDialogPane().getScene().getWindow().setY(50);
            var setMapMode = ConnectionManagerDialog.class.getDeclaredMethod("setMapMode", boolean.class);
            setMapMode.setAccessible(true); setMapMode.invoke(dialog, true);
            return dialog;
        });
        Thread.sleep(400);
        ContextMenu menu = fx(() -> {
            ConnectionMapView map = (ConnectionMapView) field(manager, "mapView");
            check(map.zoneConnections(groupName).size() == 4, "exact map zone has four members");
            TextField search = (TextField) field(manager, "searchField");
            search.setText("web*");
            check(map.zoneConnections(groupName).size() == 2, "map group respects search filters");
            search.clear();
            check(map.zoneConnections(groupName).size() == 4, "clearing the search restores the group");
            Label heading = map.lookupAll(".label").stream().filter(Label.class::isInstance).map(Label.class::cast)
                .filter(label -> groupName.equals(label.getText())).findFirst().orElseThrow();
            Bounds screen = heading.localToScreen(heading.getBoundsInLocal());
            Event.fireEvent(heading, new ContextMenuEvent(ContextMenuEvent.CONTEXT_MENU_REQUESTED, 1, 1,
                screen.getMinX()+8, screen.getMaxY(), false, new PickResult(heading, 1, 1)));
            ConnectionManagerTreeView tree = (ConnectionManagerTreeView) field(manager, "treeView");
            check(tree.getSelectedConnections().size() == 4, "zone selection selects all four connections");
            return Window.getWindows().stream().filter(ContextMenu.class::isInstance).map(ContextMenu.class::cast)
                .filter(Window::isShowing).findFirst().orElseThrow();
        });
        Thread.sleep(350);
        if (captureMenu) fx(() -> { captureWindow(manager.getDialogPane().getScene().getWindow(), "map-group-menu.png"); return null; });
        if (chooseLayout) {
            fx(() -> {
                Menu submenu = (Menu) menu.getItems().get(2);
                Node item = menu.getSkin().getNode().lookupAll(".menu-item").stream()
                    .filter(node -> node.lookupAll(".label").stream().anyMatch(label ->
                        label instanceof Label text && submenu.getText().equals(text.getText())))
                    .findFirst().orElseThrow();
                Bounds bounds = item.getBoundsInLocal();
                double x = bounds.getCenterX();
                double y = bounds.getCenterY();
                var screen = item.localToScreen(x, y);
                // Exercise the menu's hover handler without depending on the physical mouse position.
                Event.fireEvent(item, new MouseEvent(MouseEvent.MOUSE_ENTERED,
                    x, y, screen.getX(), screen.getY(), MouseButton.NONE, 0,
                    false, false, false, false, false, false, false, true, false, false,
                    new PickResult(item, x, y)));
                return null;
            });
            await(() -> ((Menu) menu.getItems().get(2)).isShowing(), "layout submenu is visible");
            if (requested == MapGroupOpenRequest.Layout.HORIZONTAL) fx(() -> { captureWindow(manager.getDialogPane().getScene().getWindow(), "map-group-layout-menu.png"); return null; });
        }
        fx(() -> {
            check(menu.getItems().size() == 3, "three group options");
            MenuItem action = chooseLayout ? ((Menu)menu.getItems().get(2)).getItems().get(switch (requested) {
                case HORIZONTAL -> 0; case VERTICAL -> 1; case GRID -> 2; default -> throw new AssertionError();
            }) : menu.getItems().get(requested == MapGroupOpenRequest.Layout.TABS ? 0 : 1);
            action.fire(); menu.hide();
            MapGroupOpenRequest request = manager.getGroupOpenRequest();
            check(request != null && request.layout() == requested && request.connections().size() == 4, "menu delivers the requested arrangement");
            check(!manager.isShowing(), "manager closes before connections open");
            window.openMapGroup(request);
            return null;
        });
        await(() -> terminalTabs().size() == (requested == MapGroupOpenRequest.Layout.TABS ? 4 : 1)
            && connectedPanes() == 4, "four connected terminals for " + requested);
        fx(() -> {
            if (requested != MapGroupOpenRequest.Layout.TABS) {
                var plan = SplitLayoutRestorePlan.plan(terminalTabs().getFirst().getTerminalView().getSplitState());
                check(plan.paneCount() == 4, "four actual panes");
                check(plan.layout().orientation() == (requested == MapGroupOpenRequest.Layout.HORIZONTAL
                    ? javafx.geometry.Orientation.HORIZONTAL : javafx.geometry.Orientation.VERTICAL), "layout orientation");
                Set<String> paneIds = new HashSet<>();
                paneIds.add(terminalTabs().getFirst().getConnection().getId());
                for (var step : plan.steps()) paneIds.add(step.connectionId());
                check(paneIds.equals(new HashSet<>(production.stream().map(ServerConnection::getId).toList())), "every terminal has its own connection identity");
            }
            for (TerminalTab tab : terminalTabs()) {
                for (var pane : tab.getTerminalView().getOpenPanes()) {
                    pane.getTtyConnector().write("clear; printf '\\nProduction server: '; whoami; hostname; uptime\r");
                }
            }
            return null;
        });
        Thread.sleep(1000);
        if (screenshot != null) fx(() -> {
            var root = stage.getScene().getRoot(); root.applyCss(); root.layout();
            ImageIO.write(SwingFXUtils.fromFXImage(root.snapshot(null,null),null), "png", output.resolve(screenshot).toFile());
            return null;
        });
        fx(() -> { closeTerminals(); return null; });
    }

    private static void captureWindow(Window target, String file) throws Exception {
        var screen = javafx.stage.Screen.getPrimary().getBounds();
        double x = Math.max(screen.getMinX(), target.getX());
        double y = Math.max(screen.getMinY(), target.getY());
        double w = Math.min(target.getWidth(), screen.getMaxX()-x);
        double h = Math.min(target.getHeight(), screen.getMaxY()-y);
        ImageIO.write(SwingFXUtils.fromFXImage(new Robot().getScreenCapture(null, x, y, w, h), null), "png", output.resolve(file).toFile());
    }
    private static List<TerminalTab> terminalTabs() { return tabs.getTabs().stream().filter(TerminalTab.class::isInstance).map(TerminalTab.class::cast).toList(); }
    private static long connectedPanes() { return terminalTabs().stream().flatMap(tab -> tab.getTerminalView().getOpenPanes().stream()).filter(p -> p.getTtyConnector()!=null && p.getTtyConnector().isConnected()).count(); }
    private static void closeTerminals() { if (tabs == null) return; var current = terminalTabs(); current.forEach(TerminalTab::releaseResources); MainWindow.suppressNextQuickConnect(); tabs.getTabs().removeAll(current); }
    private static void await(BooleanSupplier predicate, String message) throws Exception {
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(30);
        while (System.nanoTime()<deadline) { if (fx(predicate::getAsBoolean)) return; Thread.sleep(100); }
        throw new AssertionError("Timed out waiting for " + message);
    }
    private static Object field(Object target,String name) throws Exception { var f=target.getClass().getDeclaredField(name); f.setAccessible(true); return f.get(target); }
    private static void check(boolean condition,String message) { if (!condition) throw new AssertionError(message); }
    private static <T> T fx(Callable<T> action) throws Exception {
        var future=new FutureTask<T>(action); Platform.runLater(future); return future.get(30,TimeUnit.SECONDS);
    }
}
