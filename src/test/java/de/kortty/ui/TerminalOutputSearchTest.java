package de.kortty.ui;

import com.sithtermfx.core.RequestOrigin;
import com.sithtermfx.core.compatibility.Point;
import com.sithtermfx.core.model.TerminalSelection;
import com.sithtermfx.core.util.TermSize;
import org.testng.annotations.Test;

import java.util.List;

import static com.google.common.truth.Truth.assertThat;

class TerminalOutputSearchTest {

    @Test
    void findsLiteralTextAcrossSoftWrapsAndKeepsItsCellCoordinates() {
        EmulatorTextBufferFixture fixture = fixture(12, 4, 20);
        fixture.write("prefix-界 ");
        fixture.writeWrapping("[ERR] tail");

        assertThat(find(fixture, "[err]", false)).isEmpty();
        List<TerminalOutputSearch.Match> matches = find(fixture, "[err]", true);
        assertThat(matches).hasSize(1);
        assertThat(matches.getFirst().preview()).isEqualTo("prefix-界 [ERR] tail");
        TerminalSelection selection = resolve(fixture, matches.getFirst());
        assertThat(selection.getStart()).isEqualTo(new Point(10, 0));
        assertThat(selection.getEnd()).isEqualTo(new Point(2, 1));

        var wide = resolve(fixture, find(fixture, "界", false).getFirst());
        assertThat(wide.getStart()).isEqualTo(new Point(7, 0));
        assertThat(wide.getEnd()).isEqualTo(new Point(8, 0));
    }

    @Test
    void searchesWithinEachOutputLineAndReturnsEachOccurrence() {
        EmulatorTextBufferFixture fixture = fixture(30, 4, 20);
        fixture.write("error error\r\nmessage");

        assertThat(find(fixture, "errormessage", true)).isEmpty();
        List<TerminalOutputSearch.Match> matches = find(fixture, "error", true);
        assertThat(matches).hasSize(2);
        assertThat(resolve(fixture, matches.get(0)).getStart()).isEqualTo(new Point(0, 0));
        assertThat(resolve(fixture, matches.get(1)).getStart()).isEqualTo(new Point(6, 0));
    }

    @Test
    void followsTheOriginalRowIntoScrollbackAndRejectsAnEvictedRow() {
        EmulatorTextBufferFixture fixture = fixture(40, 3, 5);
        fixture.write("marker");
        var match = find(fixture, "marker", false).getFirst();
        fixture.write("\r\none\r\ntwo\r\nthree\r\nfour");
        assertThat(resolve(fixture, match).getStart()).isEqualTo(new Point(0, -2));

        fixture.write("\r\nmore".repeat(8) + "\r\nmarker");
        assertThat(find(fixture, "marker", false)).hasSize(1);
        assertThat(resolve(fixture, match)).isNull();
    }

    @Test
    void findsPackedHistoryWithoutUnpackingItsRows() {
        EmulatorTextBufferFixture fixture = fixture(40, 3, 500);
        fixture.write("marker\r\n" + "another row\r\n".repeat(350));
        fixture.buffer.setScrollbackCompressionEnabled(true);
        assertThat(fixture.buffer.compressHistoryNow()).isGreaterThan(300);
        int packed = fixture.buffer.getCompressedHistoryLinesCount();

        var match = find(fixture, "marker", false).getFirst();
        assertThat(resolve(fixture, match).getStart()).isEqualTo(new Point(0, -349));
        assertThat(fixture.buffer.getCompressedHistoryLinesCount()).isEqualTo(packed);
    }

    @Test
    void resolvesTheSameLogicalLineAfterReflowAndRejectsAnAlternateScreen() {
        EmulatorTextBufferFixture fixture = fixture(24, 5, 20);
        fixture.write("prefix with marker\r\nother output");
        var match = find(fixture, "marker", false).getFirst();

        fixture.terminal.resize(new TermSize(14, 5), RequestOrigin.User);
        TerminalSelection selection = resolve(fixture, match);
        assertThat(selection.getStart()).isEqualTo(new Point(12, 0));
        assertThat(selection.getEnd()).isEqualTo(new Point(3, 1));

        fixture.buffer.useAlternateBuffer(true);
        assertThat(resolve(fixture, match)).isNull();
    }

    private static EmulatorTextBufferFixture fixture(int width, int height, int history) {
        return new EmulatorTextBufferFixture(width, height, history, target -> null);
    }

    private static List<TerminalOutputSearch.Match> find(EmulatorTextBufferFixture fixture, String query,
                                                         boolean ignoreCase) {
        return TerminalOutputSearch.find(fixture.buffer, TerminalOutputSearch.literalPattern(query, ignoreCase), 200);
    }

    private static TerminalSelection resolve(EmulatorTextBufferFixture fixture, TerminalOutputSearch.Match match) {
        fixture.buffer.lock();
        try {
            return TerminalOutputSearch.resolve(fixture.buffer, match);
        } finally {
            fixture.buffer.unlock();
        }
    }
}
