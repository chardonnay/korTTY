package de.kortty.ui;

import com.sithtermfx.core.compatibility.Point;
import com.sithtermfx.core.model.LinesBuffer;
import com.sithtermfx.core.model.TerminalLine;
import com.sithtermfx.core.model.TerminalSelection;
import com.sithtermfx.core.model.TerminalTextBuffer;
import com.sithtermfx.core.util.CharUtils;
import de.kortty.core.DisplayTextSanitizer;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Searches the rendered text in one pane, including its retained scrollback. */
final class TerminalOutputSearch {

    private static final String WIDE_CELL = String.valueOf(CharUtils.DWC);
    private static final int NO_ROW = Integer.MIN_VALUE;

    private record LineAnchor(WeakReference<LinesBuffer> screen, WeakReference<TerminalLine> line,
                              int firstRow, int lineFromBottom, int width, int length, int hash) {
    }

    record Match(LineAnchor anchor, int offset, String text, String preview) {
    }

    private TerminalOutputSearch() {
    }

    static Pattern literalPattern(String query, boolean ignoreCase) {
        int flags = ignoreCase ? Pattern.LITERAL | Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE : Pattern.LITERAL;
        return Pattern.compile(query, flags);
    }

    /** Reads one pane on the search worker. Stops at {@code limit} so a busy pane cannot flood the results. */
    static List<Match> find(TerminalTextBuffer buffer, Pattern pattern, int limit) {
        if (pattern.pattern().isEmpty() || limit <= 0) {
            return List.of();
        }
        List<Match> matches = new ArrayList<>();
        buffer.lock();
        try {
            int oldest = -buffer.getHistoryLinesCount();
            var screen = new WeakReference<>(buffer.getScreenBuffer());
            Matcher matcher = pattern.matcher("");
            int lineFromBottom = 0;
            for (int last = lastRow(buffer); last >= oldest; lineFromBottom++) {
                if (Thread.currentThread().isInterrupted()) {
                    break;
                }
                int first = firstWrappedRow(buffer, oldest, last);
                String line = readLine(buffer, first, last);
                matcher.reset(line);
                if (matcher.find()) {
                    var anchor = new LineAnchor(screen, new WeakReference<>(buffer.getLine(first)), first,
                        lineFromBottom, buffer.getWidth(), line.length(), line.hashCode());
                    do {
                        matches.add(new Match(anchor, matcher.start(), matcher.group(),
                            preview(line, matcher.start(), matcher.end())));
                        if (matches.size() == limit) {
                            return matches;
                        }
                    } while (matcher.find());
                }
                last = first - 1;
            }
        } finally {
            buffer.unlock();
        }
        return matches;
    }

    /** Resolves a match under the caller's buffer lock, since output can move or overwrite its rows. */
    static @Nullable TerminalSelection resolve(TerminalTextBuffer buffer, Match match) {
        LineAnchor anchor = match.anchor();
        if (buffer.getScreenBuffer() != anchor.screen().get()) {
            return null;
        }
        int oldest = -buffer.getHistoryLinesCount();
        int newest = lastRow(buffer);
        int first = findRow(buffer, anchor, oldest, newest);
        if (first != NO_ROW) {
            int last = first;
            while (last < newest && buffer.getLine(last).isWrapped()) {
                last++;
            }
            return selection(buffer, match, first, last, readLine(buffer, first, last));
        }
        if (buffer.getWidth() == anchor.width()) {
            return null;
        }
        // A width change replaces the line objects. Recover the logical line at its previous
        // position only when its contents still agree with the snapshot.
        int last = newest;
        for (int index = 0; last >= oldest; index++) {
            first = firstWrappedRow(buffer, oldest, last);
            if (index == anchor.lineFromBottom()) {
                String line = readLine(buffer, first, last);
                return line.length() == anchor.length() && line.hashCode() == anchor.hash()
                    ? selection(buffer, match, first, last, line) : null;
            }
            last = first - 1;
        }
        return null;
    }

    private static int findRow(TerminalTextBuffer buffer, LineAnchor anchor, int oldest, int newest) {
        TerminalLine original = anchor.line().get();
        if (original == null) {
            return NO_ROW;
        }
        int hint = anchor.firstRow();
        if (hint >= oldest && hint <= newest && buffer.getLine(hint) == original) {
            return hint;
        }
        for (int row = newest; row >= oldest; row--) {
            if (buffer.getLine(row) == original) {
                return row;
            }
        }
        return NO_ROW;
    }

    private static int lastRow(TerminalTextBuffer buffer) {
        return Math.min(buffer.getHeight(), buffer.getScreenLinesCount()) - 1;
    }

    private static int firstWrappedRow(TerminalTextBuffer buffer, int oldest, int last) {
        int first = last;
        while (first > oldest && buffer.getLine(first - 1).isWrapped()) {
            first--;
        }
        return first;
    }

    private static String readLine(TerminalTextBuffer buffer, int first, int last) {
        if (first == last) {
            return buffer.getLine(first).getText().replace(WIDE_CELL, "");
        }
        StringBuilder text = new StringBuilder();
        for (int row = first; row <= last; row++) {
            // getText() also reads compressed rows without unpacking them into styled cells.
            text.append(buffer.getLine(row).getText().replace(WIDE_CELL, ""));
        }
        return text.toString();
    }

    private static @Nullable TerminalSelection selection(TerminalTextBuffer buffer, Match match, int first,
                                                          int last, String line) {
        if (!line.startsWith(match.text(), match.offset())) {
            return null;
        }
        int startOffset = match.offset();
        int endOffset = startOffset + match.text().length() - 1;
        Point start = null;
        int offset = 0;
        for (int row = first; row <= last; row++) {
            String cells = buffer.getLine(row).getText();
            for (int column = 0; column < cells.length(); column++) {
                if (cells.charAt(column) == CharUtils.DWC) {
                    continue;
                }
                if (offset == startOffset) {
                    start = new Point(column, row);
                }
                if (offset == endOffset) {
                    // The panel draws both cells of a wide glyph as one character.
                    int end = column;
                    while (end + 1 < cells.length() && cells.charAt(end + 1) == CharUtils.DWC) {
                        end++;
                    }
                    return new TerminalSelection(start, new Point(end, row));
                }
                offset++;
            }
        }
        return null;
    }

    private static String preview(String line, int start, int end) {
        int from = Math.max(0, start - 32);
        int to = Math.min(line.length(), Math.min(end + 56, start + 112));
        if (from > 0 && Character.isLowSurrogate(line.charAt(from))) {
            from--;
        }
        if (to < line.length() && Character.isLowSurrogate(line.charAt(to))) {
            to--;
        }
        return (from > 0 ? "…" : "") + DisplayTextSanitizer.toVisible(line.substring(from, to))
            + (to < line.length() ? "…" : "");
    }
}
