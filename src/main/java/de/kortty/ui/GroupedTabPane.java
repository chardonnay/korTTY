package de.kortty.ui;

import javafx.beans.InvalidationListener;
import javafx.beans.Observable;
import javafx.collections.ListChangeListener;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.Skin;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.skin.TabPaneSkin;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.stage.WindowEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** The main window's native tab pane, with a bracket above each contiguous run of a named group. */
final class GroupedTabPane extends TabPane {
    private final Consumer<Boolean> changeGrouping;
    private boolean groupingEnabled;

    GroupedTabPane(boolean groupingEnabled, Consumer<Boolean> changeGrouping) {
        this.changeGrouping = changeGrouping;
        this.groupingEnabled = groupingEnabled;
        getStyleClass().add("main-tab-pane");
        getStylesheets().add(GroupedTabPane.class.getResource("/styles/session-tabs.css").toExternalForm());
    }

    void addGroupingMenuItem(ContextMenu menu) {
        CheckMenuItem item = new CheckMenuItem(I18n.get("settings.window.tabGrouping"));
        menu.addEventHandler(WindowEvent.WINDOW_SHOWING, event -> item.setSelected(groupingEnabled));
        item.setOnAction(event -> changeGrouping.accept(!groupingEnabled));
        menu.getItems().add(item);
    }

    boolean isGroupingEnabled() {
        return groupingEnabled;
    }

    boolean isTabHeaderAt(double sceneX, double sceneY) {
        return getSkin() instanceof GroupSkin skin && skin.headerArea.isVisible()
                && skin.headerArea.contains(skin.headerArea.sceneToLocal(sceneX, sceneY));
    }

    void setGroupingEnabled(boolean enabled) {
        groupingEnabled = enabled;
        groupsChanged();
    }

    void groupsChanged() {
        if (getSkin() instanceof GroupSkin skin) {
            skin.rebuild();
        }
    }

    @Override
    protected Skin<?> createDefaultSkin() {
        return new GroupSkin(this);
    }

    private static final class GroupSkin extends TabPaneSkin {
        private final GroupedTabPane pane;
        private final Region headerArea;
        private final Pane headers;
        private final Pane strip = new Pane() {
            @Override
            protected void layoutChildren() {
                positionBrackets();
            }
        };
        private final List<Observable> watchedBounds = new ArrayList<>();
        private final InvalidationListener reposition = observable -> strip.requestLayout();
        private final ListChangeListener<Node> headersChanged = change -> rebuild();

        GroupSkin(GroupedTabPane pane) {
            super(pane);
            this.pane = pane;
            // These are the standard TabPaneSkin header and overflow viewport. Use the actual
            // headers so icons, title changes, animated closing and horizontal scrolling all count.
            headerArea = (Region) pane.lookup(".main-tab-pane > .tab-header-area");
            headers = (Pane) headerArea.lookup(".headers-region");
            strip.backgroundProperty().bind(((Region) headerArea.lookup(".tab-header-background")).backgroundProperty());
            strip.setManaged(false);
            headerArea.setOnContextMenuRequested(this::showGroupingMenu);
            strip.setOnContextMenuRequested(this::showGroupingMenu);
            strip.getStyleClass().add("tab-group-strip");
            getChildren().add(strip);
            headers.getChildrenUnmodifiable().addListener(headersChanged);
            headers.layoutXProperty().addListener(reposition);
            headers.getClip().boundsInLocalProperty().addListener(reposition);
            rebuild();
        }

        private void showGroupingMenu(ContextMenuEvent event) {
            ContextMenu menu = new ContextMenu();
            pane.addGroupingMenuItem(menu);
            menu.show(pane, event.getScreenX(), event.getScreenY());
            event.consume();
        }

        private void rebuild() {
            watchedBounds.forEach(bounds -> bounds.removeListener(reposition));
            watchedBounds.clear();
            strip.getChildren().clear();
            if (pane.groupingEnabled) {
                Map<String, Integer> colors = new HashMap<>();
                Bracket run = null;
                for (Node header : headers.getChildrenUnmodifiable()) {
                    Object tab = header.getProperties().get(Tab.class);
                    String group = tab instanceof TerminalTab terminal ? terminal.getGroup() : null;
                    if (group == null) {
                        run = null;
                        continue;
                    }
                    if (run == null || !group.equals(run.name.getText())) {
                        int color = colors.computeIfAbsent(group, key -> colors.size() % 4);
                        run = new Bracket(header, group, color);
                        strip.getChildren().add(run);
                    }
                    run.last = header;
                }
                for (Node node : strip.getChildren()) {
                    Bracket bracket = (Bracket) node;
                    watchedBounds.add(bracket.first.boundsInParentProperty());
                    if (bracket.last != bracket.first) {
                        watchedBounds.add(bracket.last.boundsInParentProperty());
                    }
                }
                watchedBounds.forEach(bounds -> bounds.addListener(reposition));
            }
            strip.setVisible(!strip.getChildren().isEmpty());
            pane.requestLayout();
        }

        @Override
        protected void layoutChildren(double x, double y, double w, double h) {
            double bandHeight = strip.isVisible() ? snapSizeY(strip.prefHeight(-1)) : 0;
            super.layoutChildren(x, y + bandHeight, w, Math.max(0, h - bandHeight));
            strip.resizeRelocate(x, y, w, bandHeight);
            strip.requestLayout();
        }

        private void positionBrackets() {
            double origin = headerArea.getLayoutX() - strip.getLayoutX() + headers.getLayoutX();
            double limit = Math.min(strip.getWidth(), origin + headers.getClip().getBoundsInLocal().getMaxX());
            for (Node node : strip.getChildren()) {
                Bracket run = (Bracket) node;
                double left = Math.max(0, origin + run.first.getBoundsInParent().getMinX()) + 3;
                double right = Math.min(limit, origin + run.last.getBoundsInParent().getMaxX()) - 3;
                run.setVisible(right - left >= 12);
                run.resizeRelocate(left, 0, Math.max(0, right - left), strip.getHeight());
            }
        }

        @Override
        public void dispose() {
            headerArea.setOnContextMenuRequested(null);
            headers.getChildrenUnmodifiable().removeListener(headersChanged);
            headers.layoutXProperty().removeListener(reposition);
            headers.getClip().boundsInLocalProperty().removeListener(reposition);
            watchedBounds.forEach(bounds -> bounds.removeListener(reposition));
            getChildren().remove(strip);
            super.dispose();
        }
    }

    private static final class Bracket extends HBox {
        final Node first;
        Node last;
        final Label name;

        Bracket(Node first, String group, int color) {
            this.first = first;
            name = new Label(group);
            Label tabLabel = (Label) first.lookup(".tab-label");
            name.textFillProperty().bind(tabLabel.textFillProperty());
            name.setMinWidth(0);
            name.getStyleClass().add("tab-group-name");
            setManaged(false);
            setAlignment(Pos.CENTER);
            getStyleClass().add("tab-group-" + color);
            getChildren().addAll(arm("left"), name, arm("right"));
        }

        private static Region arm(String side) {
            Region arm = new Region();
            arm.getStyleClass().add("tab-group-arm-" + side);
            arm.setMinWidth(3);
            HBox.setHgrow(arm, Priority.ALWAYS);
            return arm;
        }
    }
}
