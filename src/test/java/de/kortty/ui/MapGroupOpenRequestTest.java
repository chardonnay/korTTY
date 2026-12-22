package de.kortty.ui;

import javafx.geometry.Orientation;
import org.testng.annotations.Test;
import java.util.List;
import static com.google.common.truth.Truth.assertThat;
import static org.testng.Assert.expectThrows;

class MapGroupOpenRequestTest {
    private static final List<String> IDS = List.of("a", "b", "c", "d");

    @Test
    void horizontalAndVerticalLayoutsKeepEveryTerminalInOrder() {
        for (var layout : List.of(MapGroupOpenRequest.Layout.HORIZONTAL, MapGroupOpenRequest.Layout.VERTICAL)) {
            var plan = SplitLayoutRestorePlan.plan(MapGroupOpenRequest.splitState(IDS, layout));
            Orientation orientation = layout == MapGroupOpenRequest.Layout.HORIZONTAL ? Orientation.HORIZONTAL : Orientation.VERTICAL;
            assertThat(plan.steps().stream().map(SplitLayoutRestorePlan.SplitStep::orientation).toList())
                .containsExactly(orientation, orientation, orientation);
            assertThat(java.util.stream.IntStream.range(0, 4).mapToObj(plan::connectionIdOf).toList()).containsExactlyElementsIn(IDS).inOrder();
            assertThat(plan.layout().divider()).isEqualTo(0.5);
        }
    }

    @Test
    void gridMakesTwoRowsOfTwoAndBalancesUnevenRows() {
        var grid = MapGroupOpenRequest.splitState(IDS, MapGroupOpenRequest.Layout.GRID);
        assertThat(grid.getOrientationEnum()).isEqualTo(Orientation.VERTICAL);
        assertThat(grid.getLeftChild().getOrientationEnum()).isEqualTo(Orientation.HORIZONTAL);
        assertThat(grid.getRightChild().getOrientationEnum()).isEqualTo(Orientation.HORIZONTAL);
        var uneven = SplitLayoutRestorePlan.plan(MapGroupOpenRequest.splitState(List.of("a","b","c","d","e"), MapGroupOpenRequest.Layout.GRID));
        assertThat(uneven.layout().first().paneCount()).isEqualTo(3);
        assertThat(uneven.layout().second().paneCount()).isEqualTo(2);
    }

    @Test
    void singlePaneAndLimitAreHandled() {
        assertThat(MapGroupOpenRequest.splitState(List.of("only"), MapGroupOpenRequest.Layout.GRID).isSplit()).isFalse();
        List<String> tooMany = java.util.stream.IntStream.range(0, 33).mapToObj(Integer::toString).toList();
        expectThrows(IllegalArgumentException.class, () -> MapGroupOpenRequest.splitState(tooMany, MapGroupOpenRequest.Layout.GRID));
        expectThrows(IllegalArgumentException.class, () -> MapGroupOpenRequest.splitState(List.of(), MapGroupOpenRequest.Layout.GRID));
    }
}
