package de.kortty.ui;

import de.kortty.model.ServerConnection;
import de.kortty.model.SplitPaneState;
import javafx.geometry.Orientation;
import java.util.ArrayList;
import java.util.List;

/** A snapshot of one map zone and the chosen arrangement for opening its terminals. */
record MapGroupOpenRequest(String title, List<ServerConnection> connections, Layout layout) {
    enum Layout { TABS, HORIZONTAL, VERTICAL, GRID }

    MapGroupOpenRequest {
        connections = List.copyOf(connections);
    }

    /** Builds a balanced split tree with equal-size rows/columns and no empty grid cells. */
    static SplitPaneState splitState(List<String> connectionIds, Layout layout) {
        if (connectionIds.isEmpty() || layout == Layout.TABS) throw new IllegalArgumentException("Split layout requires panes");
        if (connectionIds.size() > SplitLayoutRestorePlan.MAX_PANES) throw new IllegalArgumentException("Too many panes");
        List<SplitPaneState> leaves = new ArrayList<>();
        for (int i = 0; i < connectionIds.size(); i++) {
            leaves.add(SplitPaneState.createLeaf(i, connectionIds.get(i)));
        }
        if (layout == Layout.HORIZONTAL) return arrange(leaves, Orientation.HORIZONTAL);
        if (layout == Layout.VERTICAL) return arrange(leaves, Orientation.VERTICAL);
        int columns = (int) Math.ceil(Math.sqrt(leaves.size()));
        int rows = (leaves.size() + columns - 1) / columns;
        List<SplitPaneState> rowLayouts = new ArrayList<>();
        int offset = 0;
        for (int row = 0; row < rows; row++) {
            int count = leaves.size() / rows + (row < leaves.size() % rows ? 1 : 0);
            rowLayouts.add(arrange(leaves.subList(offset, offset + count), Orientation.HORIZONTAL));
            offset += count;
        }
        return arrange(rowLayouts, Orientation.VERTICAL);
    }

    private static SplitPaneState arrange(List<SplitPaneState> nodes, Orientation orientation) {
        if (nodes.size() == 1) return nodes.getFirst();
        int midpoint = (nodes.size() + 1) / 2;
        return SplitPaneState.createSplit(orientation, (double) midpoint / nodes.size(),
            arrange(nodes.subList(0, midpoint), orientation), arrange(nodes.subList(midpoint, nodes.size()), orientation));
    }
}
