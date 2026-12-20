package de.kortty.core;

import org.testng.annotations.Test;

import java.util.List;

import static com.google.common.truth.Truth.assertThat;

class WindowsGitBashProcessTreeTest {
    @Test
    void logicalParentRetainsTheChildWhenItsWindowsParentHasExited() {
        List<String> rows = List.of(
            "      PID    PPID    PGID     WINPID   TTY         UID    STIME COMMAND",
            "     1601       1    1601      54688  cons0     197609 23:13:53 /usr/bin/bash",
            "I    1603    1601    1603      55700  cons0     197609 23:13:53 /usr/bin/bash");
        assertThat(WindowsGitBashProcessTree.hasChildProcess(rows, 54688)).isTrue();
        assertThat(WindowsGitBashProcessTree.hasChildProcess(rows, 55700)).isFalse();
    }

    @Test
    void unrelatedProcessesAndDefunctChildrenDoNotMakeThePromptBusy() {
        List<String> rows = List.of(
            "  1601  1     1601  54688  cons0  197609 23:13:53 /usr/bin/bash",
            "Z 1603  1601  1603  55700  cons0  197609 23:13:53 <defunct>",
            "  1754  1     1754  45532  ?      197609 23:13:53 /usr/bin/ps");
        assertThat(WindowsGitBashProcessTree.hasChildProcess(rows, 54688)).isFalse();
        assertThat(WindowsGitBashProcessTree.hasChildProcess(rows, 12345)).isFalse();
    }
}
