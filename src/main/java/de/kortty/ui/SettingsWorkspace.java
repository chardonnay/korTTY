package de.kortty.ui;

import static de.kortty.ui.SettingsSection.*;

import de.kortty.model.GlobalSettings;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;

import java.util.*;
import java.util.function.IntSupplier;

/**
 * All navigation paths share one set of section editors. Only the dialog's Save action commits the
 * draft.
 */
final class SettingsWorkspace extends BorderPane {
    enum Page {
        HOME,
        AREAS,
        FAVORITES,
        CHANGES,
        TREE,
        CONFLICTS,
        LIST,
        ASSISTANT
    }

    private static final List<List<SettingsSection>> GROUPS =
            List.of(
                    List.of(APPEARANCE, FONT, COLORS, THEMES), List.of(TERMINAL, WINDOW, KEYBOARD),
                    List.of(SFTP, EDITOR, SNIPPET_EDITOR),
                            List.of(SECURITY, PRIVACY, BACKUP, EXPORT),
                    List.of(LANGUAGE, TRANSLATION, MESSAGING),
                            List.of(RESOURCES, LOGGING, VIDEO, UPDATES));
    private static final String[] GLYPHS = {
        "group", "connectionManager", "flag", "jobs", "sessionProcesses", "check", "journal", "ai"
    };
    private static final String[] GROUP_ICONS = {
        "gear", "terminal", "journal", "check", "ai", "server"
    };
    final SettingsSearchBar search;
    private final TabPane tabs;
    private final HBox navigation;
    private final BorderPane center = new BorderPane();
    private final BorderPane reader = new BorderPane();
    private final Map<Page, Button> buttons = new EnumMap<>(Page.class);
    private final Map<String, SettingsEntry> entries = new LinkedHashMap<>();
    private final Set<String> favorites = new LinkedHashSet<>();
    private final IntSupplier conflicts;
    private final Runnable resolve;
    private KeyboardSettingsPage keyboard;
    private Label alphabetError, patternsError;

    void validation(Label alphabet, Label patterns) {
        alphabetError = alphabet;
        patternsError = patterns;
    }

    void keyboard(KeyboardSettingsPage page) {
        keyboard = page;
        page.onRefresh(this::updateCounts);
        updateCounts();
    }

    private final Map<SettingsSection, Button> treeButtons = new EnumMap<>(SettingsSection.class);
    private final VBox quick = new VBox(4);
    private final Hyperlink status = new Hyperlink();
    private Page page = Page.HOME;
    private SettingsSection filter;
    private boolean deviations;
    private boolean editor;
    private TextFlow preview;
    private Label sampleDetails;
    private RadioButton password, gpg;
    private ComboBox<?> credentials, keys;
    private int step;
    private BackupDraft assistant;
    private final CheckBox remember = new CheckBox(text("remember"));
    private final GlobalSettings settings;
    private Page lastView = Page.HOME;

    SettingsWorkspace(
            TabPane tabs,
            HBox navigation,
            IntSupplier conflicts,
            Runnable resolve,
            GlobalSettings settings) {
        this.tabs = tabs;
        this.navigation = navigation;
        this.conflicts = conflicts;
        this.resolve = resolve;
        search = new SettingsSearchBar(tabs, center);
        search.revealSection =
                tab -> {
                    quick.setVisible(false);
                    open((SettingsSection) tab.getUserData());
                };
        this.settings = settings;
        favorites.addAll(
                Arrays.asList(Objects.toString(settings.getSettingsFavorites(), "").split(",")));
        for (Page option : List.of(Page.HOME, Page.AREAS, Page.TREE, Page.LIST, Page.FAVORITES)) {
            if (option.name().equals(settings.getSettingsLastView())) {
                lastView = option;
                remember.setSelected(true);
            }
        }
        favorites.remove("");
    }

    void add(SettingsSection section, String key, String label, Control source, Object standard) {
        if (source == null) return;
        String name = I18n.get("settings." + label);
        if (key.startsWith("ansi")) name += " " + Integer.parseInt(key.substring(4)) % 8;
        if (standard != null
                && source instanceof ComboBox<?> combo
                && !combo.getItems().contains(standard)) standard = null;
        register(new SettingsEntry(section, key, name, source, standard));
    }

    private void register(SettingsEntry entry) {
        entries.put(entry.key, entry);
        entry.value.addListener((o, a, b) -> {
            updateCounts();
            if (preview != null) paint();
        });
    }

    void backup(RadioButton password, RadioButton gpg, ComboBox<?> credentials, ComboBox<?> keys) {
        this.password = password;
        this.gpg = gpg;
        this.credentials = credentials;
        this.keys = keys;
    }

    static String text(String key) {
        return I18n.get("settings.nav.workspace." + key);
    }

    private static String label(SettingsSection section) {
        return I18n.get(section.labelKey());
    }

    private static Label heading(String title) {
        Label l = new Label(title);
        l.setWrapText(true);
        l.setStyle("-fx-font-weight:bold; -fx-font-size:1.13em;");
        return l;
    }

    private static Button button(String name, String icon, Runnable action) {
        Button b = button(name, icon);
        b.setOnAction(e -> action.run());
        return b;
    }

    private static Button button(String name, String icon) {
        Button b = new Button(name);
        if (icon != null) b.setGraphic(ToolbarIcons.create(icon, b.textFillProperty(), 17));
        b.setMinWidth(Region.USE_PREF_SIZE);
        b.setPadding(new Insets(8, 12, 8, 12));
        return b;
    }

    private static HBox row(Node... nodes) {
        HBox line = new HBox(10, nodes);
        line.setAlignment(Pos.CENTER_LEFT);
        return line;
    }

    private static Region space() {
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        return spacer;
    }

    private static ScrollPane scroll(Node node) {
        ScrollPane pane = new ScrollPane(node);
        pane.setFitToWidth(true);
        pane.setMinSize(0, 0);
        return pane;
    }

    SettingsWorkspace build() {
        getStylesheets()
                .add(
                        Objects.requireNonNull(
                                        getClass().getResource("/styles/settings-workspace.css"))
                                .toExternalForm());
        // The tab model supplies stable destinations, lazy builders and the search index. Only the
        // selected editor goes into the scene, never the old TabPane or a second set of controls.
        tabs.getSelectionModel()
                .selectedItemProperty()
                .addListener((o, previous, current) -> {
                    if (current != null) display(current);
                });
        reader.setId("settings-reader");
        navigation.managedProperty().bind(navigation.visibleProperty());
        Button help = button("?", null, this::toggleHelp);
        help.setAccessibleText(I18n.get("settings.nav.guide"));
        navigation.getChildren().add(help);
        installPins();
        Label brand =
                heading(
                        "korTTY   /   "
                                + I18n.get("menu.settings.global")
                                        .replace("...", "")
                                        .replace("…", ""));
        brand.setGraphic(ToolbarIcons.create("terminal", brand.textFillProperty(), 23));
        FlowPane nav = new FlowPane(5, 5);
        for (Page p : Page.values()) {
            Button b =
                    button(
                            text(p.name().toLowerCase(Locale.ROOT)),
                            GLYPHS[p.ordinal()],
                            () -> show(p));
            b.setId("settings-view-" + p.name());
            // Allow for the graphic, padding and the selected theme's border at any font scale.
            Text measure = new Text();
            measure.textProperty().bind(b.textProperty());
            measure.fontProperty().bind(b.fontProperty());
            b.prefWidthProperty()
                    .bind(
                            javafx.beans.binding.Bindings.createDoubleBinding(
                                    () -> Math.ceil(measure.getLayoutBounds().getWidth()) + 64,
                                    measure.layoutBoundsProperty()));
            buttons.put(p, b);
            if (p != Page.ASSISTANT) nav.getChildren().add(b);
        }
        search.node().setMinWidth(130);
        search.node().setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(search.node(), Priority.ALWAYS);
        quick.managedProperty().bind(quick.visibleProperty());
        quick.setVisible(false);
        search.results()
                .getSelectionModel()
                .selectedItemProperty()
                .addListener((o, a, hit) -> {
                    quick.getChildren().clear();
                    if (hit != null) {
                        var target = hit.candidate().target();
                        if (target.node() != null) {
                            var controls = SettingsSearchBar.rowOf(target.node());
                            entries.values().stream()
                                    .filter(en -> controls.contains(en.source))
                                    .findFirst()
                                    .ifPresent(en -> quick.getChildren().add(line(en, false)));
                        }
                    }
                    quick.setVisible(!quick.getChildren().isEmpty());
                });
        search.field()
                .textProperty()
                .addListener((o, a, b) -> {
                    if (b.isBlank()) quick.setVisible(false);
                });
        setTop(
                new VBox(
                        9,
                        row(brand, search.node(), buttons.get(Page.ASSISTANT)),
                        nav,
                        quick,
                        new Separator()));
        setCenter(search.host());
        status.setOnAction(event -> show(Page.CHANGES));
        HBox footer = row(status, space(), navigation, space(), remember);
        footer.getStyleClass().add("settings-footer");
        setBottom(footer);
        setPadding(new Insets(8));
        setMinSize(0, 0);
        show(lastView);
        return this;
    }

    void applyPreferences() {
        settings.setSettingsFavorites(String.join(",", favorites));
        settings.setSettingsLastView(remember.isSelected() ? lastView.name() : null);
    }

    private void select(Page current) {
        if (current != Page.ASSISTANT && current != Page.CHANGES && current != Page.CONFLICTS)
            lastView = current;
        page = current;
        preview = null;
        sampleDetails = null;
        navigation.setVisible(false);
        reader.setBottom(null);
        reader.setRight(null);
        reader.setCenter(null);
        if (current != Page.TREE) {
            reader.setLeft(null);
            treeButtons.clear();
        }
        buttons.forEach((p, b) -> mark(b, p == current));
        updateCounts();
    }

    void updateCounts() {
        if (buttons.isEmpty()) return;
        long count = entries.values().stream().filter(SettingsEntry::changed).count();
        if (keyboard != null && keyboard.hasChanges()) count++;
        status.setText(text("changes") + "  ·  " + count);
        buttons.get(Page.CHANGES).setText(text("changes") + " (" + count + ")");
        int n = conflicts.getAsInt();
        buttons.get(Page.CONFLICTS).setText(text("conflicts") + (n == 0 ? "" : " (" + n + ")"));
    }

    void open(SettingsSection section) {
        Tab target =
                tabs.getTabs().stream()
                        .filter(tab -> tab.getUserData() == section)
                        .findFirst()
                        .orElseThrow();
        if (target == tabs.getSelectionModel().getSelectedItem()) display(target);
        else tabs.getSelectionModel().select(target);
    }

    private void display(Tab target) {
        SettingsSection section = (SettingsSection) target.getUserData();
        select(page == Page.TREE ? Page.TREE : Page.AREAS);
        navigation.setVisible(true);
        if (page == Page.TREE) {
            reader.setTop(null);
            treeButtons.forEach((s, b) -> {
                mark(b, s == section);
                if (s == section && b.getUserData() instanceof TitledPane group)
                    group.setExpanded(true);
            });
        } else {
            reader.setTop(
                    sectionNav(
                            GROUPS.stream()
                                    .filter(g -> g.contains(section))
                                    .findFirst()
                                    .orElseThrow(),
                            section));
        }
        reader.setCenter(LazyTabContent.ensureContent(target));
        if (page == Page.AREAS
                && Set.of(TERMINAL, FONT, COLORS, SNIPPET_EDITOR).contains(section)) {
            editor = section == SNIPPET_EDITOR;
            reader.setRight(previewPanel(section));
        }
        center.setCenter(reader);
    }

    /** Validation may point to a field inside a collapsed block, even on the current page. */
    void reveal(Node field) {
        Tab tab = tabs.getSelectionModel().getSelectedItem();
        for (var candidate : search.candidates()) {
            var target = candidate.target();
            if (target.section() == tab
                    && target.node() != null
                    && SettingsSearchBar.rowOf(target.node()).contains(field)) {
                search.reveal(target);
                return;
            }
        }
        Platform.runLater(field::requestFocus);
    }

    private static void mark(Button b, boolean selected) {
        if (!b.getStyleClass().contains("ai-manager-primary-tab"))
            b.getStyleClass().add("ai-manager-primary-tab");
        b.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("selected"), selected);
    }

    private static Button topic(String title, String icon, boolean selected, Runnable action) {
        Button b = new Button(title);
        b.setGraphic(ToolbarIcons.create(icon, b.textFillProperty(), 21));
        b.setMinWidth(Region.USE_PREF_SIZE);
        b.setOnAction(event -> action.run());
        mark(b, selected);
        return b;
    }

    private FlowPane sectionNav(List<SettingsSection> group, SettingsSection current) {
        int id = GROUPS.indexOf(group);
        MenuButton categories = new MenuButton(text("group" + id));
        categories.setGraphic(
                ToolbarIcons.create(GROUP_ICONS[id], categories.textFillProperty(), 21));
        for (int i = 0; i < GROUPS.size(); i++) {
            int destination = i;
            MenuItem item = new MenuItem(text("group" + i));
            item.setOnAction(e -> group(destination));
            categories.getItems().add(item);
        }
        FlowPane nav = new FlowPane(8, 8, categories);
        nav.getStyleClass().add("settings-topics");
        if (id == 0) {
            nav.getChildren().add(topic(text("preview"), "terminal", current == null, () -> show(Page.AREAS)));
        }
        for (SettingsSection section : group) {
            String icon = section == MESSAGING ? "teamwork" : section.key();
            Button b = topic(label(section), icon, current == section, () -> open(section));
            b.setId("settings-topic-" + section);
            nav.getChildren().add(b);
        }
        return nav;
    }

    void show(Page p) {
        search.field().clear();
        select(p);
        if (p == Page.TREE) {
            VBox branches = new VBox(6);
            branches.setPadding(new Insets(4));
            for (int i = 0; i < GROUPS.size(); i++) {
                VBox leaves = new VBox(5);
                TitledPane branch = fold(text("group" + i), leaves, false);
                for (var section : GROUPS.get(i)) {
                    Button b = button(label(section), null, () -> open(section));
                    b.setMaxWidth(Double.MAX_VALUE);
                    b.setAlignment(Pos.CENTER_LEFT);
                    leaves.getChildren().add(b);
                    b.setUserData(branch);
                    treeButtons.put(section, b);
                }
                branches.getChildren().add(branch);
            }
            ScrollPane tree = scroll(branches);
            tree.setPrefWidth(218);
            reader.setLeft(tree);
            display(tabs.getSelectionModel().getSelectedItem());
            return;
        }
        VBox view = new VBox(12);
        view.setPadding(new Insets(14, 12, 16, 12));
        if (p != Page.AREAS) center.setCenter(scroll(view));
        switch (p) {
            case HOME -> home(view);
            case AREAS -> {
                design(view);
                reader.setTop(sectionNav(GROUPS.getFirst(), null));
                reader.setCenter(scroll(view));
                reader.setRight(previewPanel(null));
                center.setCenter(reader);
            }
            case FAVORITES -> {
                view.getChildren()
                        .add(
                                row(
                                        heading(text("favorites")),
                                        space(),
                                        button("+ " + text("list"), null, () -> show(Page.LIST))));
                List<String> order = favorites.stream().filter(entries::containsKey).toList();
                for (String id : order) {
                    HBox item = line(entries.get(id), false);
                    Button up =
                            button(
                                    "↑",
                                    null,
                                    () -> {
                                        List<String> sorted = new ArrayList<>(order);
                                        int i = sorted.indexOf(id);
                                        Collections.swap(sorted, i, i - 1);
                                        favorites.clear();
                                        favorites.addAll(sorted);
                                        show(Page.FAVORITES);
                                    });
                    up.setDisable(id.equals(order.getFirst()));
                    up.setAccessibleText(I18n.get("ai.local.workspace.first"));
                    item.getChildren().add(up);
                    view.getChildren().add(item);
                }
            }
            case LIST -> list(view);
            case CHANGES -> {
                view.getChildren().add(heading(text("changes")));
                for (var e : entries.values())
                    if (e.changed()) {
                        Label before =
                                new Label(
                                        e.format(e.original)
                                                + "   →   "
                                                + e.format(e.value.getValue()));
                        before.setWrapText(true);
                        Button undo =
                                button(
                                        "↶",
                                        null,
                                        () -> {
                                            e.set(e.original);
                                            show(Page.CHANGES);
                                        });
                        undo.setAccessibleText(I18n.get("terminal.contextMenu.reset"));
                        undo.disableProperty().bind(e.source.disabledProperty());
                        view.getChildren().add(row(title(e), space(), before, undo));
                    }
                if (keyboard != null && keyboard.hasChanges()) {
                    view.getChildren()
                            .add(
                                    button(
                                            I18n.get("settings.keyboard.header"),
                                            "gear",
                                            () -> open(KEYBOARD)));
                }
                if (view.getChildren().size() == 1)
                    view.getChildren().add(new Label(text("empty")));
            }
            case CONFLICTS -> {
                view.getChildren().add(heading(text("conflicts")));
                if (conflicts.getAsInt() == 0) view.getChildren().add(new Label(text("empty")));
                for (Label error : List.of(alphabetError, patternsError)) {
                    if (error.isVisible()) view.getChildren().add(heading(error.getText()));
                }
                if (keyboard != null) {
                    var model = keyboard.model();
                    for (var ids : model.conflicts().values()) {
                        view.getChildren()
                                .add(heading(model.chordText(model.row(ids.getFirst()).chord())));
                        for (var id : ids) {
                            Button edit =
                                    button(
                                            model.actionLabel(id),
                                            "gear",
                                            () -> {
                                                open(KEYBOARD);
                                                keyboard.revealConflicts();
                                                keyboard.select(id);
                                                Platform.runLater(keyboard::focusRecorder);
                                            });
                            view.getChildren().add(edit);
                        }
                    }
                }
                view.getChildren()
                        .add(
                                button(
                                        conflicts.getAsInt() == 0
                                                ? label(KEYBOARD)
                                                : text("resolve"),
                                        "gear",
                                        resolve));
            }
            case ASSISTANT -> {
                assistant = new BackupDraft();
                step = 0;
                wizard(view);
            }
            default -> throw new IllegalStateException();
        }
    }

    private void toggleHelp() {
        if (reader.getBottom() != null) {
            reader.setBottom(null);
            return;
        }
        SettingsSection section =
                (SettingsSection) tabs.getSelectionModel().getSelectedItem().getUserData();
        VBox tips = new VBox(6);
        tips.setPadding(new Insets(10));
        for (var e : entries.values()) {
            if (e.section == section
                    && e.source.getTooltip() != null
                    && !e.source.getTooltip().getText().isBlank()) {
                Label info = new Label(e.source.getTooltip().getText());
                info.setWrapText(true);
                info.setMinHeight(Region.USE_PREF_SIZE);
                tips.getChildren().addAll(heading(e.title), info);
            }
        }
        if (tips.getChildren().isEmpty()) {
            ((Hyperlink) navigation.lookup("#settings-guide-link")).fire();
            return;
        }
        var help = scroll(tips);
        help.setPrefHeight(155);
        reader.setBottom(help);
    }

    private void home(VBox view) {
        GridPane grid = new GridPane(12, 12);
        for (int i = 0; i < 3; i++) {
            ColumnConstraints c = new ColumnConstraints();
            c.setPercentWidth(100d / 3);
            grid.getColumnConstraints().add(c);
        }
        for (int i = 0; i < GROUPS.size(); i++) {
            int id = i;
            Label h = heading(text("group" + i));
            h.setGraphic(ToolbarIcons.create(GROUP_ICONS[i], h.textFillProperty(), 24));
            Label desc =
                    new Label(
                            String.join(
                                    "  ·  ",
                                    GROUPS.get(i).stream().map(SettingsWorkspace::label).toList()));
            desc.setWrapText(true);
            desc.setMinHeight(Region.USE_PREF_SIZE);
            Button tile = button("", null, () -> group(id));
            VBox tileContent = new VBox(10, h, desc);
            tileContent.setAlignment(Pos.CENTER_LEFT);
            tile.setGraphic(tileContent);
            tile.setAccessibleText(h.getText() + " " + desc.getText());
            tile.setAlignment(Pos.CENTER_LEFT);
            tile.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
            tile.setMinSize(0, 115);
            tile.setPrefHeight(UiFontScaleSupport.scaleDimension(130, false));
            tile.setPadding(new Insets(15));
            tile.setId("settings-group-" + i);
            grid.add(tile, i % 3, i / 3);
        }
        view.getChildren().addAll(grid, new Separator(), heading(text("quick")));
        FlowPane shortcuts = new FlowPane(10, 8);
        for (String k : List.of("appDesign", "fontSize", "scrollbackLines")) {
            SettingsEntry e = entries.get(k);
            shortcuts.getChildren().add(new VBox(5, title(e), e.editor()));
        }
        view.getChildren().add(shortcuts);
    }

    private void group(int id) {
        if (id == 0) show(Page.AREAS);
        else open(GROUPS.get(id).getFirst());
    }

    private static TitledPane fold(String name, Node content, boolean expanded) {
        TitledPane p = new TitledPane(SettingsSearchBar.displayText(name), content);
        p.setAnimated(false);
        p.setExpanded(expanded);
        return p;
    }

    private Label title(SettingsEntry e) {
        Label l = new Label(e.title);
        l.setWrapText(true);
        l.setMinHeight(Region.USE_PREF_SIZE);
        l.setTooltip(new Tooltip(label(e.section) + " · " + e.key));
        return l;
    }

    private final Map<String, Button> formPins = new HashMap<>();

    private void installPins() {
        Map<GridPane, Map<Integer, List<SettingsEntry>>> rows = new LinkedHashMap<>();
        for (var entry : entries.values()) {
            Node cell = entry.source;
            while (cell.getParent() != null && !(cell.getParent() instanceof GridPane))
                cell = cell.getParent();
            if (!(cell.getParent() instanceof GridPane grid)
                    || !grid.getStyleClass().contains("settings-fields")) continue;
            rows.computeIfAbsent(grid, ignored -> new LinkedHashMap<>())
                    .computeIfAbsent(GridPane.getRowIndex(cell), ignored -> new ArrayList<>())
                    .add(entry);
        }
        // Composite rows such as the ANSI palettes can be pinned individually in List.
        rows.forEach((grid, fields) ->
                fields.forEach((index, items) -> {
                    if (items.size() != 1) return;
                    SettingsEntry entry = items.getFirst();
                    Button b = pin(entry);
                    grid.add(b, 0, index);
                    formPins.put(entry.key, b);
                }));
    }

    private Button pin(SettingsEntry e) {
        Button pin = new Button(favorites.contains(e.key) ? "★" : "☆");
        pin.getStyleClass().add("settings-pin");
        pin.setAccessibleText(text("favorites") + " " + e.title);
        pin.setTooltip(new Tooltip(pin.getAccessibleText()));
        pin.setOnAction(ev -> {
            if (!favorites.remove(e.key)) favorites.add(e.key);
            pin.setText(favorites.contains(e.key) ? "★" : "☆");
            if (formPins.containsKey(e.key)) formPins.get(e.key).setText(pin.getText());
            if (page == Page.FAVORITES) show(page);
        });
        return pin;
    }

    private HBox line(SettingsEntry e, boolean advanced) {
        HBox line = row(pin(e), title(e), space(), e.editor());
        if (e.source instanceof Slider) line.getChildren().add(new Label(e.unit()));
        if (advanced) {
            Label d = new Label(e.standard == null ? "—" : e.format(e.standard));
            d.setPrefWidth(105);
            Button reset =
                    button(
                            "↶",
                            null,
                            () -> {
                                e.set(e.standard);
                                show(Page.LIST);
                            });
            reset.setAccessibleText(I18n.get("settings.keyboard.reset"));
            reset.setDisable(e.standard == null || e.source.isDisabled());
            line.getChildren().addAll(d, reset);
        }
        return line;
    }

    private void list(VBox view) {
        TextField query = new TextField();
        query.setPromptText(text("filter"));
        HBox.setHgrow(query, Priority.ALWAYS);
        ComboBox<String> group = new ComboBox<>();
        group.getItems().add(text("areas"));
        for (var section : SettingsSection.values()) group.getItems().add(label(section));
        group.getSelectionModel().select(filter == null ? 0 : filter.ordinal() + 1);
        CheckBox changed = new CheckBox(text("deviations"));
        changed.setSelected(deviations);
        Button openSection = button("", "gear", () -> open(filter));
        openSection.managedProperty().bind(openSection.visibleProperty());
        VBox items = new VBox(7);
        Runnable refresh =
                () -> {
                    items.getChildren().clear();
                    openSection.setVisible(filter != null);
                    if (filter != null) openSection.setText(label(filter) + "  →");
                    String needle = SettingsSearchMatcher.normalize(query.getText());
                    for (var e : entries.values()) {
                        if (filter != null && filter != e.section) continue;
                        if (deviations
                                && (e.standard == null
                                        || Objects.equals(e.standard, e.value.getValue())))
                            continue;
                        if (!SettingsSearchMatcher.normalize(
                                        label(e.section) + " " + e.title + " " + e.key)
                                .contains(needle)) continue;
                        HBox line = line(e, true);
                        Label key = new Label(label(e.section) + "  ·  " + e.key);
                        key.setStyle("-fx-font-size:0.88em;");
                        items.getChildren().addAll(line, key, new Separator());
                    }
                };
        group.setOnAction(ev -> {
            int index = group.getSelectionModel().getSelectedIndex();
            filter = index > 0 ? SettingsSection.values()[index - 1] : null;
            refresh.run();
        });
        query.textProperty().addListener(obs -> refresh.run());
        changed.setOnAction(ev -> {
            deviations = changed.isSelected();
            refresh.run();
        });
        refresh.run();
        view.getChildren()
                .addAll(
                        row(group, query, changed),
                        row(
                                heading(text("list")),
                                openSection,
                                space(),
                                new Label(I18n.get("ai.model.default"))),
                        items);
    }

    private void design(VBox view) {
        VBox options = new VBox(9);
        GridPane palette = new GridPane(4, 4);
        for (int i = 0; i < 16; i++) {
            ColorPicker chip = (ColorPicker) entries.get("ansi" + i).editor();
            chip.setStyle("-fx-color-label-visible:false;");
            chip.setPrefWidth(44);
            palette.add(chip, i % 8, i / 8);
        }
        options.getChildren()
                .addAll(
                        fold(label(FONT), fields("fontFamily", "fontSize"), true),
                        fold(
                                label(COLORS),
                                new VBox(
                                        8,
                                        fields("foregroundColor", "backgroundColor"),
                                        new Label(I18n.get("settings.colors.ansi")),
                                        palette),
                                true),
                        fold(
                                I18n.get("settings.colors.cursor"),
                                fields("cursorBlink", "cursorColor", "selectionColor"),
                                false),
                        fold(
                                label(APPEARANCE),
                                fields("appDesign", "uiFontScaleAuto", "uiFontScalePercent"),
                                false),
                        fold(
                                label(SNIPPET_EDITOR),
                                fields(
                                        "snippetFontFamily",
                                        "snippetFontSize",
                                        "snippetForeground",
                                        "snippetBackground"),
                                false));
        view.getChildren().add(options);
    }

    private ScrollPane previewPanel(SettingsSection section) {
        preview = new TextFlow();
        preview.setPadding(new Insets(20));
        preview.setMinHeight(270);
        preview.setBorder(
                new Border(
                        new BorderStroke(
                                Color.GRAY,
                                BorderStrokeStyle.SOLID,
                                new CornerRadii(6),
                                BorderWidths.DEFAULT)));
        sampleDetails = new Label();
        sampleDetails.setId("settings-preview-details");
        sampleDetails.setWrapText(true);
        sampleDetails.setMinHeight(Region.USE_PREF_SIZE);
        Button terminal = button(label(TERMINAL), "terminal");
        Button code = button(label(SNIPPET_EDITOR), "journal");
        terminal.setId("settings-preview-terminal");
        code.setId("settings-preview-snippet");
        Runnable refresh =
                () -> {
                    mark(terminal, !editor);
                    mark(code, editor);
                    paint();
                };
        terminal.setOnAction(e -> {
            editor = false;
            refresh.run();
        });
        code.setOnAction(e -> {
            editor = true;
            refresh.run();
        });
        refresh.run();
        FlowPane shortcuts = new FlowPane(8, 8);
        if (section != TERMINAL) {
            Button settings = button(text("terminalSettings"), "gear", () -> open(TERMINAL));
            settings.setId("settings-open-terminal");
            shortcuts.getChildren().add(settings);
        } else {
            shortcuts
                    .getChildren()
                    .add(
                            button(
                                    label(FONT) + " · " + label(COLORS),
                                    "group",
                                    () -> show(Page.AREAS)));
        }
        shortcuts.getChildren().add(button(text("shortcuts"), "keyboard", () -> open(KEYBOARD)));
        VBox right =
                new VBox(
                        12,
                        heading(text("preview")),
                        new FlowPane(6, 6, terminal, code),
                        preview,
                        sampleDetails,
                        shortcuts);
        right.setPadding(new Insets(12));
        right.setMinWidth(0);
        ScrollPane pane = scroll(right);
        pane.setId("settings-preview-panel");
        pane.prefWidthProperty().bind(reader.widthProperty().multiply(section == null ? .47 : .35));
        pane.setMaxWidth(620);
        return pane;
    }

    private VBox fields(String... keys) {
        VBox fields = new VBox(6);
        for (String key : keys)
            fields.getChildren().add(line(Objects.requireNonNull(entries.get(key), key), false));
        return fields;
    }

    private Object get(String key) {
        return entries.get(key).value.getValue();
    }

    private void paint() {
        String family = (String) get(editor ? "snippetFontFamily" : "fontFamily");
        int size = (int) get(editor ? "snippetFontSize" : "fontSize");
        Font font =
                Font.font(
                        family == null || family.isBlank() ? (String) get("fontFamily") : family,
                        size == 0 ? (int) get("fontSize") : size);
        String metrics = font.getFamily() + "  ·  " + (int) font.getSize() + " pt";
        sampleDetails.setText(
                editor
                        ? metrics
                        : get("terminalColumns")
                                + " × "
                                + get("terminalRows")
                                + "  ·  "
                                + metrics
                                + "  ·  "
                                + I18n.get(
                                        "settings.terminal.scrollbackMemory.value",
                                        Math.round((double) get("scrollbackMemoryMb"))));
        Color bg = (Color) get(editor ? "snippetBackground" : "backgroundColor");
        Color fg = (Color) get(editor ? "snippetForeground" : "foregroundColor");
        preview.setBackground(
                new Background(new BackgroundFill(bg, new CornerRadii(6), Insets.EMPTY)));
        preview.getChildren().clear();
        String[] parts =
                editor
                        ? new String[] {
                            "def ",
                            "hello(name):\n    ",
                            "print",
                            "(name)\n\n",
                            "hello",
                            "('korTTY')",
                            switch (Objects.toString(get("snippetCursorStyle"), "")) {
                                case "UNDERSCORE" -> "_";
                                case "LINE" -> "│";
                                default -> "▌";
                            }
                        }
                        : new String[] {
                            "alex@dev  ",
                            "~/projekt  ",
                            "(main)\n",
                            ((boolean) get("commandTimestampsEnabled") ? "12:04:36  " : "")
                                    + "$ git status\n",
                            "main ✓\n",
                            "$ ",
                            "▌"
                        };
        int[] colors = {14, 12, 11, -1, 10, -1, -2};
        for (int i = 0; i < parts.length; i++) {
            Text t = new Text(parts[i]);
            t.setFont(font);
            t.setFill(
                    colors[i] == -2
                            ? (Color) get(editor ? "snippetCursorColor" : "cursorColor")
                            : colors[i] < 0 || !(boolean) get("terminalColorsEnabled")
                                    ? fg
                                    : (Color) get("ansi" + colors[i]));
            preview.getChildren().add(t);
        }
    }

    private final class BackupDraft {
        final TextField folder = new TextField((String) get("autoBackupDirectory"));
        final ComboBox<String> mode = new ComboBox<>();
        final ComboBox<Object> credential = choices(credentials);
        final ComboBox<Object> key = choices(keys);
        final ComboBox<Object> interval =
                choices((ComboBox<?>) entries.get("autoBackupInterval").source);
        final Spinner<Integer> maximum = new Spinner<>(0, 100, (int) get("maxBackupCount"));

        BackupDraft() {
            mode.getItems().addAll(password.getText(), gpg.getText());
            mode.getSelectionModel().select(gpg.isSelected() ? 1 : 0);
            mode.setDisable(password.isDisabled() || gpg.isDisabled());
            folder.setDisable(entries.get("autoBackupDirectory").source.isDisabled());
            interval.setDisable(entries.get("autoBackupInterval").source.isDisabled());
            maximum.setDisable(entries.get("maxBackupCount").source.isDisabled());
        }

        boolean useGpg() {
            return mode.getSelectionModel().getSelectedIndex() == 1;
        }
    }

    @SuppressWarnings("unchecked")
    private static ComboBox<Object> choices(ComboBox<?> original) {
        ComboBox<Object> source = (ComboBox<Object>) original;
        ComboBox<Object> copy = new ComboBox<>();
        copy.getItems().addAll(source.getItems());
        copy.setValue(source.getValue());
        copy.setConverter(source.getConverter());
        copy.setCellFactory(source.getCellFactory());
        if (source.getCellFactory() != null)
            copy.setButtonCell(source.getCellFactory().call(new ListView<>()));
        return copy;
    }

    @SuppressWarnings("unchecked")
    private void wizard(VBox view) {
        BackupDraft a = assistant;
        view.getChildren().clear();
        List<String> stages =
                List.of(
                        I18n.get("settings.backup.auto.directory"),
                        I18n.get("settings.backup.encryption"),
                        I18n.get("settings.backup.auto.interval"),
                        text("review"));
        view.getChildren()
                .addAll(
                        heading(I18n.get("settings.backup.auto.header")),
                        new Label(String.join("   ›   ", stages)),
                        new Separator(),
                        heading((step + 1) + " / 4   " + stages.get(step)));
        switch (step) {
            case 0 -> {
                Button browse =
                        button(
                                I18n.get("connEdit.browse"),
                                "journal",
                                () -> {
                                    var selected =
                                            new javafx.stage.DirectoryChooser()
                                                    .showDialog(getScene().getWindow());
                                    if (selected != null)
                                        a.folder.setText(selected.getAbsolutePath());
                                });
                browse.setDisable(a.folder.isDisabled());
                HBox.setHgrow(a.folder, Priority.ALWAYS);
                view.getChildren().add(row(a.folder, browse));
            }
            case 1 -> {
                VBox options = new VBox(8);
                Runnable update =
                        () -> options.getChildren().setAll(a.useGpg() ? a.key : a.credential);
                a.mode.setOnAction(ev -> update.run());
                update.run();
                a.credential.setId("settings-assistant-credential");
                a.credential.setPromptText(I18n.get("settings.backup.credential.select"));
                a.key.setPromptText(I18n.get("settings.backup.gpgKey.select"));
                view.getChildren()
                        .addAll(a.mode, options, button(label(BACKUP), "gear", () -> open(BACKUP)));
            }
            case 2 ->
                    view.getChildren()
                            .addAll(
                                    a.interval,
                                    row(title(entries.get("maxBackupCount")), a.maximum));
            case 3 -> {
                Label summary =
                        new Label(
                                a.folder.getText()
                                        + "\n"
                                        + a.mode.getValue()
                                        + "\n"
                                        + entries.get("autoBackupInterval")
                                                .format(a.interval.getValue())
                                        + "\n"
                                        + entries.get("maxBackupCount").title
                                        + "  "
                                        + a.maximum.getValue());
                summary.setWrapText(true);
                view.getChildren().add(summary);
            }
        }
        Label error = new Label();
        error.setWrapText(true);
        view.getChildren().add(error);
        Button next =
                button(
                        step == 3 ? text("apply") : I18n.get("ai.wizard.next"),
                        "check",
                        () -> {
                            if (step == 0 && !new java.io.File(a.folder.getText()).isDirectory()) {
                                error.setText(
                                        I18n.get(
                                                "settings.backup.auto.status.directoryMissing",
                                                a.folder.getText()));
                                a.folder.requestFocus();
                                a.folder.selectAll();
                                return;
                            }
                            if (step < 3) {
                                step++;
                                wizard(view);
                                return;
                            }
                            entries.get("autoBackupDirectory").set(a.folder.getText());
                            entries.get("autoBackupInterval").set(a.interval.getValue());
                            entries.get("maxBackupCount").set(a.maximum.getValue());
                            RadioButton radio = a.useGpg() ? gpg : password;
                            if (!radio.isDisabled()) radio.setSelected(true);
                            ComboBox<Object> dest =
                                    (ComboBox<Object>) (a.useGpg() ? keys : credentials);
                            if (!dest.isDisabled())
                                dest.setValue((a.useGpg() ? a.key : a.credential).getValue());
                            open(BACKUP);
                        });
        next.setId("settings-assistant-next");
        if (step == 0) {
            a.folder.setId("settings-assistant-folder");
            Label hint = new Label(I18n.get("settings.backup.auto.directory.prompt"));
            hint.setWrapText(true);
            view.getChildren().add(hint);
            next.disableProperty()
                    .bind(
                            javafx.beans.binding.Bindings.createBooleanBinding(
                                    () -> a.folder.getText().isBlank(), a.folder.textProperty()));
        }
        if (step == 1)
            next.disableProperty()
                    .bind(
                            javafx.beans.binding.Bindings.createBooleanBinding(
                                    () -> (a.useGpg() ? a.key : a.credential).getValue() == null,
                                    a.mode.valueProperty(),
                                    a.key.valueProperty(),
                                    a.credential.valueProperty()));
        view.getChildren()
                .addAll(
                        new Separator(),
                        row(
                                button(
                                        I18n.get("ai.wizard.back"),
                                        null,
                                        () -> {
                                            if (step == 0) show(Page.HOME);
                                            else {
                                                step--;
                                                wizard(view);
                                            }
                                        }),
                                space(),
                                next));
    }
}
