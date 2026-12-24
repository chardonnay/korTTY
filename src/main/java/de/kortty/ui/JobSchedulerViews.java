package de.kortty.ui;

import de.kortty.jobscheduler.JobSchedule;
import de.kortty.jobscheduler.JobScheduleCalculator;
import de.kortty.jobscheduler.ScheduledJob;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

/** Alternate selectors for the same editor. Neither view persists changes. */
final class JobSchedulerViews extends BorderPane {
    private final ScrollPane scroll = new ScrollPane();
    private LocalDate monday = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    private double zoom = 1;

    JobSchedulerViews() {
        setMinWidth(220);
        scroll.setFitToWidth(true);
        setCenter(scroll);
    }

    private static String text(String key) {
        return I18n.get("jobscheduler.dialog." + key);
    }

    private static Button button(String name, Runnable action) {
        Button button = new Button(name);
        button.setOnAction(e -> action.run());
        return button;
    }

    private static void highlight(Button button) {
        button.getStyleClass().add("accent");
        button.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("default"), true);
        button.setStyle(button.getStyle() + "-fx-font-weight: bold;");
    }

    private static HBox bar(javafx.scene.Node... nodes) {
        HBox bar = new HBox(8, nodes);
        bar.setAlignment(Pos.CENTER);
        bar.setPadding(new Insets(8));
        return bar;
    }

    void graph(List<ScheduledJob> jobs, ScheduledJob focus, JobSchedule draft, List<String> predecessors,
               Consumer<String> select, Function<ScheduledJob, String> state, Runnable export) {
        VBox chain = new VBox(10);
        chain.setPadding(new Insets(16));
        chain.setAlignment(Pos.TOP_CENTER);
        Runnable resize = () -> chain.setStyle("-fx-font-size: " + zoom + "em;");
        resize.run();
        setTop(bar(button("−", () -> { zoom = Math.max(.7, zoom - .1); resize.run(); }),
            button("+", () -> { zoom = Math.min(1.7, zoom + .1); resize.run(); }),
            button(text("button.dependencyDiagram"), export)));
        List<ScheduledJob> parents = jobs.stream().filter(j -> predecessors.contains(j.getId())).toList();
        List<ScheduledJob> children = jobs.stream().filter(j -> j.getDependsOnJobIds().contains(focus.getId())).toList();
        if (!parents.isEmpty()) chain.getChildren().add(new Label(text("dependencies.jobs")));
        for (ScheduledJob parent : parents) chain.getChildren().add(node(parent, null, select, state));
        if (!parents.isEmpty()) chain.getChildren().add(new Label("↓"));
        chain.getChildren().add(node(focus, draft, select, state));
        if (!children.isEmpty()) chain.getChildren().add(new Label("↓  " + text("view.successors")));
        for (ScheduledJob child : children) chain.getChildren().add(node(child, null, select, state));
        if (parents.isEmpty() && children.isEmpty()) chain.getChildren().add(new Label(text("dependencies.none")));
        scroll.setContent(chain);
    }

    private Button node(ScheduledJob job, JobSchedule draft, Consumer<String> select, Function<ScheduledJob, String> state) {
        JobSchedule schedule = draft == null ? job.getSchedule() : draft;
        String times = String.join(", ", schedule.getFixedTimes());
        Button node = button(job.getName() + "\n" + state.apply(job) + "   " + times, () -> select.accept(job.getId()));
        node.setGraphic(ToolbarIcons.create("jobs", node.textFillProperty(), 25));
        node.setGraphicTextGap(14);
        node.setPadding(new Insets(14));
        node.setMaxWidth(340);
        node.setWrapText(true);
        if (draft != null) highlight(node);
        return node;
    }

    private record Slot(int day, int halfHour) {}
    private record Drag(int day, String time) {}

    void week(List<ScheduledJob> jobs, ScheduledJob focus, JobSchedule draft, Consumer<String> select,
              BiConsumer<String, String> move) {
        Runnable redraw = () -> week(jobs, focus, draft, select, move);
        var date = DateTimeFormatter.ofPattern("dd.MM.yyyy");
        Label range = new Label(monday.format(date) + " – " + monday.plusDays(6).format(date));
        Label hint = new Label(text("view.drag"));
        hint.setWrapText(true);
        setTop(new VBox(bar(button("‹", () -> { monday = monday.minusWeeks(1); redraw.run(); }), range,
            button("›", () -> { monday = monday.plusWeeks(1); redraw.run(); })), bar(hint)));
        GridPane grid = new GridPane();
        grid.setPadding(new Insets(6));
        grid.setHgap(3);
        grid.setVgap(2);

        var calculator = new JobScheduleCalculator();
        Map<Slot, Map<ScheduledJob, List<LocalTime>>> slots = new LinkedHashMap<>();
        for (ScheduledJob job : jobs) {
            boolean selected = job.getId().equals(focus.getId());
            if (!selected && !job.isEnabled()) continue;
            JobSchedule schedule = selected ? draft : job.getSchedule();
            for (var run : calculator.weekRuns(schedule, monday.atStartOfDay(ZoneId.systemDefault()))) {
                Slot slot = new Slot(run.getDayOfWeek().getValue(), run.getHour() * 2 + run.getMinute() / 30);
                slots.computeIfAbsent(slot, k -> new LinkedHashMap<>())
                    .computeIfAbsent(job, k -> new ArrayList<>()).add(run.toLocalTime());
            }
        }
        for (int day = 1; day <= 7; day++) {
            Label header = new Label(text("weekday." + DayOfWeek.of(day).name().toLowerCase(Locale.ROOT)));
            grid.add(bar(header), day, 0);
        }
        for (int row = 0; row < 48; row++) {
            String time = LocalTime.MIDNIGHT.plusMinutes(row * 30L).toString();
            grid.add(new Label(time), 0, row + 1);
            for (int day = 1; day <= 7; day++) {
                Slot slot = new Slot(day, row);
                VBox cell = new VBox(2);
                cell.setMinSize(86, 34);
                cell.setPickOnBounds(true);
                if (row % 2 == 0) cell.setStyle("-fx-background-color: rgba(128,128,128,0.10);");
                GridPane.setHgrow(cell, Priority.ALWAYS);
                grid.add(cell, day, row + 1);
                slots.getOrDefault(slot, Map.of()).forEach((job, starts) -> {
                    String first = starts.getFirst().toString();
                    String count = starts.size() > 1 ? "  ×" + starts.size() : "";
                    Button event = button(job.getName() + "\n" + first + count, () -> select.accept(job.getId()));
                    event.setMaxWidth(Double.MAX_VALUE);
                    event.setPrefWidth(100);
                    event.setPadding(new Insets(6, 3, 6, 3));
                    event.setStyle("-fx-font-size: 0.92em;");
                    event.setTooltip(new Tooltip(job.getName() + "\n" + starts));
                    cell.getChildren().add(event);
                    if (job.getId().equals(focus.getId())) {
                        highlight(event);
                        if (starts.size() == 1 && canMove(draft, first, first)) {
                            event.setUserData(new Drag(slot.day(), first));
                            event.setOnDragDetected(e -> {
                                var board = event.startDragAndDrop(TransferMode.MOVE);
                                ClipboardContent content = new ClipboardContent();
                                content.putString(first);
                                board.setContent(content);
                                e.consume();
                            });
                        }
                    }
                });
                cell.setOnDragOver(e -> {
                    if (e.getGestureSource() instanceof Button source && source.getUserData() instanceof Drag drag
                        && drag.day() == slot.day() && canMove(draft, drag.time(), time)) {
                        e.acceptTransferModes(TransferMode.MOVE);
                        e.consume();
                    }
                });
                cell.setOnDragDropped(e -> {
                    if (e.getGestureSource() instanceof Button source && source.getUserData() instanceof Drag drag
                            && drag.day() == slot.day() && canMove(draft, drag.time(), time)) {
                        e.setDropCompleted(true);
                        e.consume();
                        move.accept(drag.time(), time);
                    }
                });
            }
        }
        scroll.setContent(grid);
    }

    static boolean canMove(JobSchedule schedule, String from, String to) {
        if (schedule.getIntervalMinutes() != null) return false;
        String start = schedule.getWindowStartTime() == null ? "00:00" : schedule.getWindowStartTime();
        String end = schedule.getWindowEndTime() == null ? "23:59" : schedule.getWindowEndTime();
        var times = schedule.getFixedTimes();
        if (times.isEmpty()) return start.equals(from);
        if (!times.contains(from) || (!from.equals(to) && times.contains(to))) return false;
        boolean after = to.compareTo(start) >= 0;
        boolean before = to.compareTo(end) <= 0;
        return start.compareTo(end) <= 0 ? after && before : after || before;
    }
}
