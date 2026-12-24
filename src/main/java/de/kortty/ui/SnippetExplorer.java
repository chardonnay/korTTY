package de.kortty.ui;

import de.kortty.core.SnippetManager;
import de.kortty.model.Snippet;
import javafx.collections.ListChangeListener;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import java.util.LinkedHashMap;
import java.util.Map;

/** Compact, grouped projection of the library. One filtered source and one authoritative selection. */
final class SnippetExplorer extends TreeView<SnippetExplorer.Entry> {
    record Entry(String label, String icon, Snippet snippet) {}

    private final TableView<Snippet> table;
    private final SnippetManager manager;
    private final Map<String, TreeItem<Entry>> byId = new LinkedHashMap<>();
    private boolean syncing;

    SnippetExplorer(TableView<Snippet> table, SnippetManager manager, Runnable open) {
        this.table = table;
        this.manager = manager;
        setId("snippet-explorer");
        setMinSize(0, 0);
        setShowRoot(false);
        setContextMenu(table.getContextMenu());
        setCellFactory(view -> new TreeCell<>() {
            @Override protected void updateItem(Entry entry, boolean empty) {
                super.updateItem(entry, empty);
                if (entry == null || empty) {
                    setGraphic(null);
                    setText(null);
                    setStyle("");
                    return;
                }
                setText(entry.label());
                setGraphic(ToolbarIcons.create(entry.icon(), textFillProperty(), 16));
                setStyle(entry.snippet() == null ? "-fx-font-weight: bold;" : "");
            }
        });
        getSelectionModel().selectedItemProperty().addListener((o, old, selected) -> {
            if (syncing || selected == null || selected.getValue() == null) return;
            Snippet item = selected.getValue().snippet();
            syncing = true;
            try {
                if (item == null) table.getSelectionModel().clearSelection();
                else table.getSelectionModel().clearAndSelect(table.getItems().indexOf(item));
            } finally { syncing = false; }
        });
        table.getSelectionModel().selectedItemProperty().addListener((o, old, selected) -> follow(selected));
        table.getItems().addListener((ListChangeListener<Snippet>) change -> rebuild());
        setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ENTER && hasFile()) {
                open.run();
                event.consume();
            }
        });
        setOnMouseClicked(event -> {
            if (event.getClickCount() == 2 && event.getButton() == MouseButton.PRIMARY && hasFile()) open.run();
        });
        rebuild();
    }

    private boolean hasFile() {
        var selection = getSelectionModel().getSelectedItem();
        return selection != null && selection.getValue() != null && selection.getValue().snippet() != null;
    }

    private void follow(Snippet snippet) {
        if (syncing || !isVisible()) return;
        syncing = true;
        try {
            var item = snippet == null ? null : byId.get(snippet.getId());
            if (item == null) getSelectionModel().clearSelection();
            else {
                for (var parent = item.getParent(); parent != null; parent = parent.getParent()) parent.setExpanded(true);
                getSelectionModel().select(item);
                scrollTo(getRow(item));
            }
        } finally { syncing = false; }
    }

    void rebuild() {
        if (!isVisible()) return;
        TreeItem<Entry> root = new TreeItem<>();
        root.setExpanded(true);
        Map<String, TreeItem<Entry>> folders = new LinkedHashMap<>();
        var favorites = new TreeItem<>(new Entry(SnippetWorkbenchViews.text("favorites"), "star", null));
        favorites.setExpanded(true);
        byId.clear();
        for (Snippet snippet : table.getItems()) {
            TreeItem<Entry> parent = root;
            String folder = manager.folderPath(snippet.getFolderId());
            String path = "";
            if (folder != null && !folder.isBlank()) {
                for (String part : folder.split("/")) {
                    path += "/" + part;
                    var child = folders.get(path);
                    if (child == null) {
                        child = new TreeItem<>(new Entry(part, "folder", null));
                        child.setExpanded(true);
                        parent.getChildren().add(child);
                        folders.put(path, child);
                    }
                    parent = child;
                }
            }
            Entry entry = new Entry(snippet.getName(), "editor", snippet);
            TreeItem<Entry> leaf = new TreeItem<>(entry);
            parent.getChildren().add(leaf);
            byId.put(snippet.getId(), leaf);
            if (snippet.isFavorite()) favorites.getChildren().add(new TreeItem<>(entry));
        }
        if (!favorites.isLeaf()) root.getChildren().addFirst(favorites);
        syncing = true;
        try { setRoot(root); } finally { syncing = false; }
        follow(table.getSelectionModel().getSelectedItem());
    }
}
