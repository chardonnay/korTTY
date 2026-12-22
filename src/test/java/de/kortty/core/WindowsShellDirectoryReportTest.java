package de.kortty.core;

import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.google.common.truth.Truth.assertThat;

class WindowsShellDirectoryReportTest {
    @Test
    void preservesExistingPromptAndDoesNotInstallTwice() {
        var env = new HashMap<>(Map.of("Prompt", "custom $P$G"));
        WindowsShellDirectoryReport.configure(env, true, false);
        assertThat(env.get("Prompt")).endsWith("custom $P$G");
        String prompt = env.get("Prompt");
        WindowsShellDirectoryReport.configure(env, true, false);
        assertThat(env).containsExactly("Prompt", prompt);

        var bashEnv = new HashMap<>(Map.of("PROMPT_COMMAND", "existing_hook"));
        WindowsShellDirectoryReport.configure(bashEnv, false, true);
        String hook = bashEnv.get("PROMPT_COMMAND");
        assertThat(hook).contains("pwd -W");
        assertThat(hook).endsWith("\nexisting_hook");
        WindowsShellDirectoryReport.configure(bashEnv, false, true);
        assertThat(bashEnv.get("PROMPT_COMMAND")).isEqualTo(hook);
    }

    @Test
    void decodesFragmentedNativeReportsAndRejectsForeignPaths() {
        var reports = new WindowsShellDirectoryReport();
        List<String> paths = new ArrayList<>();
        reports.accept("output\u001b]9;", paths::add);
        reports.accept("9;C:\\folder with spaces\u001b", paths::add);
        reports.accept("\\C:\\folder>\u001b]9;9;D:/andere/Übung\u0007", paths::add);
        reports.accept("\u001b]9;9;/home/shell\u0007\u001b]9;9;\\\\host\\share\u0007", paths::add);
        reports.accept("\u001b]9;9;C:relative\u0007", paths::add);
        assertThat(paths).containsExactly("C:\\folder with spaces", "D:/andere/Übung").inOrder();
    }
}
