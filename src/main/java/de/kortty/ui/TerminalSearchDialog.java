package de.kortty.ui;

import com.sithtermfx.core.model.TerminalSelection;
import com.sithtermfx.core.model.TerminalTextBuffer;
import com.sithtermfx.ui.SithTermFxWidget;
import com.sithtermfx.ui.TerminalPanel;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.RejectedExecutionException;
import java.util.regex.Pattern;

/** A modeless search window that stays open when a result brings its terminal to the front. */
final class TerminalSearchDialog extends ThemeAwareDialog<Void> {

    private static final Logger logger = LoggerFactory.getLogger(TerminalSearchDialog.class);
    private static final int MATCHES_PER_PANE = 200;

    private record Target(TerminalPaneRef pane, String name, TerminalTextBuffer buffer) {
    }

    private record Result(TerminalPaneRef pane, String name, TerminalOutputSearch.Match match) {
    }

    private record SearchOutcome(List<Result> results, int matchingPanes, boolean limited) {
    }

    private final TextField query = new TextField();
    private final CheckBox ignoreCase = new CheckBox(TerminalFindBarText.INSTANCE.ignoreCase());
    private final TableView<Result> results = new TableView<>();
    private final Label placeholder = new Label();
    private final Label status = new Label();
    private String resultSummary = "";
    private Task<SearchOutcome> searchTask;
    private Result pendingJump;

    TerminalSearchDialog() {
        setTitle(I18n.get("terminal.find.all.title"));
        initModality(Modality.NONE);
        setResizable(true);

        query.setPromptText(I18n.get("terminal.find.all.prompt"));
        query.setAccessibleText(query.getPromptText());
        query.setOnAction(event -> search());
        query.textProperty().addListener((observable, oldValue, newValue) -> clearResults());
        HBox.setHgrow(query, Priority.ALWAYS);
        ignoreCase.setSelected(true);
        ignoreCase.selectedProperty().addListener((observable, oldValue, newValue) -> clearResults());
        Button search = new Button(I18n.get("terminal.find.all.search"));
        search.disableProperty().bind(query.textProperty().isEmpty());
        search.setOnAction(event -> search());
        HBox controls = new HBox(10, query, ignoreCase, search);
        controls.setAlignment(Pos.CENTER_LEFT);

        configureResults();
        VBox.setVgrow(results, Priority.ALWAYS);
        Button jump = new Button(I18n.get("terminal.find.all.jump"));
        jump.disableProperty().bind(results.getSelectionModel().selectedItemProperty().isNull());
        jump.setOnAction(event -> jumpTo(results.getSelectionModel().getSelectedItem()));
        status.setMaxWidth(Double.MAX_VALUE);
        status.setWrapText(true);
        HBox.setHgrow(status, Priority.ALWAYS);
        HBox footer = new HBox(10, status, jump);
        footer.setAlignment(Pos.CENTER_LEFT);

        VBox content = new VBox(10, controls, results, footer);
        content.setPadding(new Insets(8));
        getDialogPane().setContent(content);
        getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        getDialogPane().setPrefSize(840, 500);
        getDialogPane().setMinSize(560, 320);
        clearResults();
    }

    void open() {
        if (isShowing()) {
            revealDialogOrHost();
        } else {
            show();
        }
        query.requestFocus();
        query.selectAll();
    }

    void cancelSearch() {
        if (searchTask != null) {
            searchTask.cancel();
            searchTask = null;
        }
    }

    private void configureResults() {
        TableColumn<Result, String> terminal = new TableColumn<>(I18n.get("terminal.find.all.terminal"));
        terminal.setCellValueFactory(cell -> new ReadOnlyStringWrapper(cell.getValue().name()));
        terminal.setCellFactory(TerminalSearchDialog::resultCell);
        terminal.setMinWidth(180);
        terminal.setPrefWidth(280);
        terminal.setMaxWidth(440);
        terminal.setSortable(false);
        TableColumn<Result, String> text = new TableColumn<>(I18n.get("terminal.find.all.output"));
        text.setCellValueFactory(cell -> new ReadOnlyStringWrapper(cell.getValue().match().preview()));
        text.setCellFactory(TerminalSearchDialog::resultCell);
        text.setMinWidth(250);
        text.setPrefWidth(520);
        text.setSortable(false);
        results.getColumns().setAll(List.of(terminal, text));
        results.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        results.setPlaceholder(placeholder);
        results.setRowFactory(table -> {
            TableRow<Result> row = new TableRow<>();
            row.setOnMouseClicked(event -> {
                if (event.getButton() == MouseButton.PRIMARY && event.getClickCount() == 2 && !row.isEmpty()) {
                    jumpTo(row.getItem());
                }
            });
            return row;
        });
        results.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ENTER && results.getSelectionModel().getSelectedItem() != null) {
                jumpTo(results.getSelectionModel().getSelectedItem());
                event.consume();
            }
        });
        query.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.DOWN && !results.getItems().isEmpty()) {
                results.requestFocus();
                event.consume();
            }
        });
    }

    private static TableCell<Result, String> resultCell(TableColumn<Result, String> column) {
        return new TableCell<>() {
            private final Tooltip detail = new Tooltip();

            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty ? null : item);
                detail.setText(item);
                setTooltip(empty ? null : detail);
            }
        };
    }

    private void clearResults() {
        cancelSearch();
        pendingJump = null;
        results.getItems().clear();
        resultSummary = "";
        status.setText("");
        placeholder.setText(I18n.get("terminal.find.all.empty"));
    }

    private void search() {
        clearResults();
        String text = query.getText();
        if (text.isEmpty()) {
            return;
        }
        List<Target> targets = openTerminals();
        if (targets.isEmpty()) {
            placeholder.setText(I18n.get("terminal.find.all.noTerminals"));
            return;
        }
        Pattern pattern = TerminalOutputSearch.literalPattern(text, ignoreCase.isSelected());
        Task<SearchOutcome> task = new Task<>() {
            @Override
            protected SearchOutcome call() {
                List<Result> found = new ArrayList<>();
                int matchingPanes = 0;
                boolean limited = false;
                for (Target target : targets) {
                    if (isCancelled()) {
                        break;
                    }
                    List<TerminalOutputSearch.Match> matches = TerminalOutputSearch.find(target.buffer(), pattern,
                        MATCHES_PER_PANE + 1);
                    if (!matches.isEmpty()) {
                        matchingPanes++;
                        limited |= matches.size() > MATCHES_PER_PANE;
                        for (int i = 0; i < Math.min(matches.size(), MATCHES_PER_PANE); i++) {
                            found.add(new Result(target.pane(), target.name(), matches.get(i)));
                        }
                    }
                }
                return new SearchOutcome(found, matchingPanes, limited);
            }
        };
        searchTask = task;
        placeholder.setText(I18n.get("terminal.find.all.searching"));
        task.setOnSucceeded(event -> {
            if (searchTask == task) {
                searchTask = null;
                showResults(task.getValue());
            }
        });
        task.setOnFailed(event -> {
            if (searchTask == task) {
                searchTask = null;
                logger.warn("Terminal output search failed", task.getException());
                placeholder.setText(I18n.get("terminal.find.all.failed"));
            }
        });
        Thread.ofVirtual().name("terminal-output-search").start(task);
    }

    private void showResults(SearchOutcome outcome) {
        placeholder.setText(I18n.get(TerminalFindBarText.NO_MATCHES_KEY));
        if (outcome.results().isEmpty()) {
            return;
        }
        results.getItems().setAll(outcome.results());
        results.getSelectionModel().selectFirst();
        resultSummary = I18n.get("terminal.find.all.summary", outcome.results().size(), outcome.matchingPanes());
        if (outcome.limited()) {
            resultSummary = I18n.get("terminal.find.all.limited", resultSummary, MATCHES_PER_PANE);
        }
        status.setText(resultSummary);
    }

    private static List<Target> openTerminals() {
        List<Target> targets = new ArrayList<>();
        List<MainWindow> windows = List.copyOf(MainWindow.getOpenWindows());
        for (int windowIndex = 0; windowIndex < windows.size(); windowIndex++) {
            for (TerminalTab tab : windows.get(windowIndex).getOpenTerminalTabs()) {
                int tabNumber = tab.getTabPane().getTabs().indexOf(tab) + 1;
                for (SithTermFxWidget widget : tab.getTerminalView().getOrderedWidgets()) {
                    TerminalPaneRef pane = TerminalPaneRef.of(tab, widget);
                    if (pane != null) {
                        String name = I18n.get("terminal.find.all.tabLocation", tabNumber, pane.displayName());
                        if (windows.size() > 1) {
                            name = I18n.get("terminal.find.all.windowLocation", windowIndex + 1, name);
                        }
                        targets.add(new Target(pane, name, widget.getTerminalTextBuffer()));
                    }
                }
            }
        }
        return targets;
    }

    private void jumpTo(Result result) {
        if (result == null) {
            return;
        }
        pendingJump = null;
        TerminalTab tab = result.pane().tab();
        KorttyTermWidget pane = result.pane().pane();
        TabPane tabs = tab != null ? tab.getTabPane() : null;
        if (pane == null || tabs == null || tabs.getScene() == null
                || !(tabs.getScene().getWindow() instanceof Stage window) || !result.pane().isOpen()) {
            status.setText(I18n.get("terminal.find.all.stale"));
            return;
        }
        pendingJump = result;
        window.setIconified(false);
        tabs.getSelectionModel().select(tab);
        // Let normal tab activation focus its current terminal before focusing the matched split.
        Platform.runLater(() -> {
            if (!canJump(result, tabs, window, tab)) {
                return;
            }
            WindowRaiser.raise(window);
            tab.getTerminalView().focusWidget(pane);
            // Focusing a hidden split unzooms the tab. The saved dividers are restored two turns later.
            Platform.runLater(() -> Platform.runLater(() -> finishJump(result, tabs, window, tab, pane)));
        });
    }

    private void finishJump(Result result, TabPane tabs, Stage window, TerminalTab tab, KorttyTermWidget pane) {
        if (!canJump(result, tabs, window, tab)) {
            return;
        }
        var root = window.getScene().getRoot();
        root.applyCss();
        root.layout();
        afterTerminalResize(pane, () -> {
            if (!canJump(result, tabs, window, tab)) {
                return;
            }
            pendingJump = null;
            if (revealMatch(pane, result.match())) {
                status.setText(resultSummary);
            } else {
                status.setText(I18n.get("terminal.find.all.stale"));
                revealDialogOrHost();
            }
        });
    }

    private boolean canJump(Result result, TabPane tabs, Stage window, TerminalTab tab) {
        if (!isShowing() || pendingJump != result) {
            return false;
        }
        if (tab.getTabPane() != tabs || tabs.getSelectionModel().getSelectedItem() != tab
                || !window.isShowing() || !result.pane().isOpen()) {
            pendingJump = null;
            status.setText(I18n.get("terminal.find.all.stale"));
            return false;
        }
        return true;
    }

    private static void afterTerminalResize(KorttyTermWidget pane, Runnable action) {
        if (pane.getTtyConnector() != null) {
            try {
                // SithTermFX queues the size change from layout on this executor. Resolve rows
                // after the emulator has reflowed them and posted its scrollbar update to JavaFX.
                pane.getExecutorServiceManager().getSingleThreadScheduledExecutor()
                    .execute(() -> Platform.runLater(action));
                return;
            } catch (RejectedExecutionException closed) {
                // The session ended during layout. Its retained buffer may still be visible.
            }
        }
        action.run();
    }

    private static boolean revealMatch(KorttyTermWidget pane, TerminalOutputSearch.Match match) {
        TerminalPanel panel = pane.getTerminalPanel();
        TerminalTextBuffer buffer = pane.getTerminalTextBuffer();
        buffer.lock();
        try {
            TerminalSelection selection = TerminalOutputSearch.resolve(buffer, match);
            if (selection == null) {
                return false;
            }
            int row = selection.getStart().y;
            int matchRows = selection.getEnd().y - row + 1;
            int context = Math.max(0, (buffer.getHeight() - matchRows) / 2);
            int origin = row < 0 ? row - context : 0;
            ScrollBar bar = panel.getScrollBar();
            bar.setValue(TerminalScrollSupport.scrollValueForOrigin(origin, bar.getMin(), bar.getMax(),
                bar.getVisibleAmount()).orElse(bar.getMax()));
            panel.selectionProperty().set(selection);
            panel.repaint();
            return true;
        } finally {
            buffer.unlock();
        }
    }
}
