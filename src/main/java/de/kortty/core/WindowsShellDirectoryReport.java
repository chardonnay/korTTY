package de.kortty.core;

import java.util.Map;
import java.util.function.Consumer;

/**
 * Windows has no public process-directory lookup. Ask cmd and Git Bash to report their
 * native directory alongside their prompt using the terminal OSC 9;9 cwd convention.
 * The environment change is confined to the launched shell.
 */
final class WindowsShellDirectoryReport {
    private static final String PREFIX = "\u001b]9;9;";
    private static final String CMD_REPORT = "$E]9;9;$P$E\\";
    private static final int MAX_REPORT = 32768;
    private final StringBuilder pending = new StringBuilder();

    static void configure(Map<String, String> environment, boolean cmd, boolean gitBash) {
        if (cmd) {
            String key = environment.keySet().stream().filter(k -> k.equalsIgnoreCase("PROMPT"))
                .findFirst().orElse("PROMPT");
            String prompt = environment.getOrDefault(key, "$P$G");
            if (!prompt.contains(CMD_REPORT)) {
                environment.put(key, CMD_REPORT + prompt);
            }
        } else if (gitBash) {
            String existing = environment.getOrDefault("PROMPT_COMMAND", "");
            // pwd -W is a Git for Windows Bash builtin, including the native drive and mount path.
            // Keep the command's status for any pre-existing prompt hook.
            String hook = "__kortty_cwd_status=$?; "
                + "__kortty_cwd_report() { printf '\\033]9;9;%s\\007' \"$(pwd -W)\"; return \"$1\"; }; "
                + "__kortty_cwd_report \"$__kortty_cwd_status\"";
            if (!existing.contains("__kortty_cwd_report")) {
                environment.put("PROMPT_COMMAND", hook + (existing.isBlank() ? "" : "\n" + existing));
            }
        }
    }

    synchronized void reset() {
        pending.setLength(0);
    }

    /** Handles reports split across reads, accepting only native drive-absolute directories. */
    synchronized void accept(String data, Consumer<String> consumer) {
        pending.append(data);
        while (true) {
            int start = pending.indexOf(PREFIX);
            if (start < 0) {
                pending.delete(0, Math.max(0, pending.length() - PREFIX.length() + 1));
                return;
            }
            if (start > 0) pending.delete(0, start);
            int bell = pending.indexOf("\u0007", PREFIX.length());
            int st = pending.indexOf("\u001b\\", PREFIX.length());
            int end = bell < 0 ? st : st < 0 ? bell : Math.min(bell, st);
            if (end < 0) {
                if (pending.length() > MAX_REPORT) reset();
                return;
            }
            String directory = end <= MAX_REPORT ? pending.substring(PREFIX.length(), end) : "";
            pending.delete(0, end + (end == st ? 2 : 1));
            if (directory.matches("^[A-Za-z]:[\\\\/][^\\p{Cntrl}]*$")) {
                consumer.accept(directory);
            }
        }
    }
}
