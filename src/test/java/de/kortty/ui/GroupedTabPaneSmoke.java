package de.kortty.ui;

import de.kortty.codingagent.CodingAgentTestHarness;
import de.kortty.isolation.IsolationLevel;
import de.kortty.isolation.IsolationReport;
import de.kortty.isolation.IsolationState;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.css.PseudoClass;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Button;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.Tab;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.layout.Region;
import javafx.scene.transform.Transform;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static com.google.common.truth.Truth.assertThat;

/** Exercises the real JavaFX header geometry, then captures the tab bar for the guide. */
public final class GroupedTabPaneSmoke {
    private static Throwable failure;

    public static void main(String[] args) throws Exception {
        System.setProperty("user.home", Files.createTempDirectory("kortty-grouped-tabs").toString());
        Locale.setDefault(Locale.ENGLISH);
        Application.launch(Demo.class, args);
        if (failure != null) {
            throw new AssertionError(failure);
        }
    }

    public static final class Demo extends Application {
        @Override
        public void start(Stage stage) throws Exception {
            CodingAgentSmokeFixture.initI18n();
            var harness = new CodingAgentTestHarness();
            var fixture = new CodingAgentSmokeFixture(harness);
            var grouping = new SimpleBooleanProperty(true);
            var pane = new GroupedTabPane(true, grouping::set);
            grouping.addListener((observable, before, enabled) -> pane.setGroupingEnabled(enabled));
            pane.setStyle("-fx-open-tab-animation: NONE; -fx-close-tab-animation: NONE;");
            pane.setTabClosingPolicy(javafx.scene.control.TabPane.TabClosingPolicy.ALL_TABS);
            var beforeCreation = java.time.LocalDateTime.now().withNano(0);
            TerminalTab web = fixture.addTab(pane, "web-01");
            List<String> tooltip = web.getTooltip().getText().lines().toList();
            assertThat(tooltip).hasSize(5);
            assertThat(tooltip.subList(2, 5)).containsExactly("Incognito: No", "Sandbox: —", "Own process: —").inOrder();
            assertThat(tooltip.getFirst()).isEqualTo(I18n.get("tab.tooltip.connection", "web-01"));
            String createdLabel = I18n.get("tab.tooltip.createdAt", "");
            assertThat(tooltip.get(1)).startsWith(createdLabel);
            var format = java.time.format.DateTimeFormatter.ofLocalizedDateTime(java.time.format.FormatStyle.MEDIUM)
                    .withLocale(Locale.ENGLISH);
            var created = java.time.LocalDateTime.parse(tooltip.get(1).substring(createdLabel.length()), format);
            assertThat(created).isAtLeast(beforeCreation);
            assertThat(created).isAtMost(java.time.LocalDateTime.now());
            web.applyConnectionColor("#D32F2F", null, null, false);
            web.setCustomTitle("Renamed");
            assertThat(web.getTooltip().getText().lines().toList()).isEqualTo(tooltip);
            web.setCustomTitle(null);
            web.applyConnectionColor(null, null, null, false);
            TerminalTab db = fixture.addTab(pane, "db-01");
            TerminalTab test = fixture.addTab(pane, "test-01");
            TerminalTab build = fixture.addTab(pane, "build-01");
            TerminalTab local = fixture.addTab(pane, "Local");
            web.setGroup("Production");
            db.setGroup("Production");
            test.setGroup("Lab");
            build.setGroup("Lab");
            var scene = new Scene(pane, 570, 160);
            AppDesignStyleSupport.registerApplicationBaseStyles(scene);
            stage.setScene(scene);
            pane.getSelectionModel().select(web);
            Platform.runLater(() -> {
                try {
                    scene.snapshot(null);
                    assertThat(groupNames(pane)).containsExactly("Production", "Lab");
                    Region header = (Region) pane.lookup(".tab-header-area");
                    double groupedHeight = header.getLayoutY();
                    assertThat(groupedHeight).isGreaterThan(0);
                    Region first = (Region) pane.lookup(".headers-region > .tab");
                    Region bracket = (Region) pane.lookup(".tab-group-name").getParent();
                    assertThat(bracket.getWidth()).isGreaterThan(first.getWidth());

                    var params = new SnapshotParameters();
                    params.setTransform(Transform.scale(2, 2));
                    params.setViewport(new Rectangle2D(0, 0, 2 * pane.getWidth(),
                            2 * (groupedHeight + header.getHeight())));
                    CodingAgentSmokeFixture.writePng(pane.snapshot(params, null),
                            new File("app-docs/screenshots/main/tab-groups.png"));

                    List<TerminalTab> closeRequests = new ArrayList<>();
                    DashboardView dashboard = new DashboardView(pane, (tab, action) -> {
                        assertThat(action).isEqualTo(DashboardView.DashboardAction.CLOSE);
                        closeRequests.add(tab);
                    }, conn -> null);
                    Scene treeScene = new Scene(dashboard, 320, 320);
                    AppDesignStyleSupport.registerApplicationBaseStyles(treeScene);
                    CodingAgentSmokeFixture.stageFor(treeScene);
                    CodingAgentSmokeFixture.writePng(CodingAgentSmokeFixture.snapshot(treeScene, 2, null),
                            new File("app-docs/screenshots/main/dashboard-groups.png"));
                    pane.getSelectionModel().select(test);
                    treeScene.snapshot(null);
                    var currentRows = dashboard.lookupAll(".tree-cell").stream()
                            .filter(node -> node.getPseudoClassStates().contains(PseudoClass.getPseudoClass("current-session")))
                            .toList();
                    assertThat(currentRows).hasSize(1);
                    var currentRow = currentRows.getFirst();
                    assertThat(((Label) currentRow.lookup(".dashboard-node-name")).getText()).isEqualTo("test-01");
                    ((Button) currentRow.lookup(".dashboard-icon-button")).fire();
                    assertThat(closeRequests).containsExactly(test);
                    dashboard.dispose();
                    pane.getSelectionModel().select(web);

                    stage.show();
                    var sandbox = new IsolationReport(IsolationState.SANDBOXED, IsolationLevel.SANDBOX, "sandbox-exec", null);
                    web.setIsolationMarkers(IsolationMarkers.of(List.of(sandbox), true));
                    var popup = web.getTooltip();
                    assertThat(popup.getText().lines().skip(2).toList())
                            .containsExactly("Incognito: Yes", "Sandbox: Yes (sandbox-exec)", "Own process: Yes").inOrder();
                    web.markAttention("The bell rang");
                    assertThat(popup.getText()).endsWith("\nThe bell rang");
                    web.clearAttention();
                    popup.show(stage, stage.getX() + 40, stage.getY() + 80);
                    Node popupRoot = popup.getSkin().getNode();
                    popupRoot.applyCss();
                    assertThat(popup.getGraphic().lookupAll("SVGPath")).hasSize(3);
                    if (!getParameters().getRaw().isEmpty()) {
                        var capture = new SnapshotParameters();
                        capture.setTransform(Transform.scale(2, 2));
                        CodingAgentSmokeFixture.writePng(popupRoot.snapshot(capture, null),
                                new File(getParameters().getRaw().getFirst()));
                    }
                    popup.hide();
                    web.setIsolationMarkers(IsolationMarkers.of(List.of(IsolationReport.NONE), false));
                    assertThat(popup.getText().lines().skip(2).toList())
                            .containsExactly("Incognito: No", "Sandbox: No", "Own process: No").inOrder();

                    var tabMenu = new ContextMenu(new MenuItem("Tab action"));
                    pane.addGroupingMenuItem(tabMenu);
                    web.setContextMenu(tabMenu);
                    Node webHeader = pane.lookupAll(".headers-region > .tab").stream()
                            .filter(node -> node.getProperties().get(Tab.class) == web).findFirst().orElseThrow();
                    assertThat(openMenu(webHeader)).isSameInstanceAs(tabMenu);
                    toggleGrouping(tabMenu, true);
                    scene.snapshot(null);
                    assertThat(groupNames(pane)).isEmpty();
                    assertThat(header.getLayoutY()).isLessThan(groupedHeight);
                    assertThat(db.getGroup()).isEqualTo("Production");
                    assertThat(pane.getSelectionModel().getSelectedItem()).isSameInstanceAs(web);
                    toggleGrouping(openMenu(header.lookup(".tab-header-background")), false);
                    scene.snapshot(null);
                    toggleGrouping(openMenu(pane.lookup(".tab-group-name")), true);
                    toggleGrouping(openMenu(header), false);
                    Tab editor = new Tab("Editor");
                    pane.getTabs().add(1, editor);
                    scene.snapshot(null);
                    assertThat(groupNames(pane)).containsExactly("Production", "Production", "Lab");
                    db.setGroup(null);
                    pane.getTabs().remove(editor);
                    scene.snapshot(null);
                    assertThat(groupNames(pane)).containsExactly("Production", "Lab");
                    assertThat(local.getGroup()).isNull();

                    // Push the Production tab outside the native header viewport.
                    db.setText("wide-title-".repeat(30));
                    pane.getSelectionModel().select(local);
                    scene.snapshot(null);
                    Label production = pane.lookupAll(".tab-group-name").stream().map(Label.class::cast)
                            .filter(label -> label.getText().equals("Production")).findFirst().orElseThrow();
                    assertThat(production.getParent().isVisible()).isFalse();
                    pane.getSelectionModel().select(web);
                    scene.snapshot(null);
                    assertThat(production.getParent().isVisible()).isTrue();
                } catch (Throwable error) {
                    failure = error;
                } finally {
                    for (TerminalTab tab : List.of(web, db, test, build, local)) {
                        tab.getTerminalView().cleanup();
                    }
                    harness.close();
                    Platform.exit();
                }
            });
        }
    }

    private static ContextMenu openMenu(Node target) {
        var point = target.localToScreen(2, 2);
        target.fireEvent(new ContextMenuEvent(ContextMenuEvent.CONTEXT_MENU_REQUESTED,
                2, 2, point.getX(), point.getY(), false, null));
        return Window.getWindows().stream().filter(ContextMenu.class::isInstance)
                .map(ContextMenu.class::cast).filter(ContextMenu::isShowing).findFirst().orElseThrow();
    }

    private static void toggleGrouping(ContextMenu menu, boolean expectedState) {
        CheckMenuItem item = menu.getItems().stream().filter(CheckMenuItem.class::isInstance)
                .map(CheckMenuItem.class::cast).filter(entry -> entry.getText().equals(I18n.get("settings.window.tabGrouping")))
                .findFirst().orElseThrow();
        assertThat(item.isSelected()).isEqualTo(expectedState);
        item.fire();
        menu.hide();
    }

    private static List<String> groupNames(GroupedTabPane pane) {
        return pane.lookupAll(".tab-group-name").stream().map(node -> ((Label) node).getText()).toList();
    }
}
