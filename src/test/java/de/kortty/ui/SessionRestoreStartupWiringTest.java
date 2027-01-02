package de.kortty.ui;

import org.testng.annotations.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;

/**
 * Where the startup restore hooks into korTTY. Starting korTTY, showing the bar and restoring need a
 * shown stage, so like {@link SessionSnapshotWiringTest} this test pins the sources, line-ending
 * agnostic; the decision is tested in {@code SessionRestoreDecisionTest}, the waiting in
 * {@link SessionRestoreCoordinatorTest} and the snapshot marks in {@link SessionRestoreSnapshotTest}.
 */
class SessionRestoreStartupWiringTest {

    private static final Path MAIN_WINDOW = Path.of("src/main/java/de/kortty/ui/MainWindow.java");
    private static final Path APPLICATION = Path.of("src/main/java/de/kortty/KorTTYApplication.java");
    private static final Path SETTINGS_DIALOG = Path.of("src/main/java/de/kortty/ui/SettingsDialog.java");

    @Test
    void restoredRemoteFilesCheckEditorPolicyBeforeOpeningTheirSftpSession() throws IOException {
        String restore = methodBody(read(MAIN_WINDOW), "private void restoreSavedTab(");
        for (String type : new String[] {"FILE_EDITOR", "IMAGE_VIEWER"}) {
            String branch = methodBody(restore, "case " + type + " -> {");
            String gate = type.equals("FILE_EDITOR") ? "remoteEditorAvailable" : "remoteImageAvailable";
            String denial = methodBody(branch, "if (!SftpEditGate.current()." + gate + "())");
            assertThat(denial).contains("return;");
            assertThat(branch.indexOf(denial)).isGreaterThan(branch.indexOf("if (remote)"));
            assertThat(branch.indexOf("restore.pending(index)")).isGreaterThan(branch.indexOf(denial));
            assertThat(branch.indexOf("openOwnedSftpSession(")).isGreaterThan(branch.indexOf(denial));
            assertThat(branch.indexOf("downloadFileBytes(")).isGreaterThan(branch.indexOf(denial));
        }
    }

    @Test
    void savingRestoredFilesChecksPermissionsBeforeScanningOrWriting() throws IOException {
        String editor = read(MAIN_WINDOW.resolveSibling("FileEditorTab.java"));
        String save = methodBody(editor, "private boolean save()");
        String remote = methodBody(save, "if (isRemoteFile)");
        int gate = remote.indexOf("SftpEditGate.current().requireRemoteWriteBack(");
        assertThat(gate).isAtLeast(0);
        assertThat(remote.indexOf("sftpSession.uploadFileBytes(")).isGreaterThan(gate);
        for (String tab : new String[] {editor, read(MAIN_WINDOW.resolveSibling("ImageViewerTab.java"))}) {
            String saveAs = methodBody(tab, "private void saveAs()");
            String check = methodBody(saveAs, "if (isRemoteFile)");
            assertThat(check).contains("FileTransferGate.current(FileTransferGate.Route.SFTP_DOWNLOAD)");
            assertThat(methodBody(check, "if (!download.allowed())")).contains("return;");
            assertThat(saveAs.indexOf("VirusGuard.check(")).isGreaterThan(saveAs.indexOf(check));
            assertThat(saveAs.indexOf("Files.write(")).isGreaterThan(saveAs.indexOf("VirusGuard.check("));
            assertThat(tab).contains("PolicyUiSupport.lockIf(saveAsBtn, isRemoteFile &&");
        }
    }

    @Test
    void restorationRunsAfterBothStartupDialogsHaveReturned() throws IOException {
        String application = read(APPLICATION);
        int consent = application.indexOf("de.kortty.ui.TelemetryConsentDialog.maybeShow(this, primaryStage);");
        int antivirus = application.indexOf("de.kortty.ui.AntivirusUI.startup(this, primaryStage);");
        int restore = application.indexOf("mainWindow.startSessionRestore(sessionRestoreMode);");
        int post = application.lastIndexOf("Platform.runLater(() -> {", consent);
        assertThat(post).isGreaterThan(application.indexOf("globalSettingsManager.getSettings().getSessionRestoreMode();"));
        assertThat(antivirus).isGreaterThan(consent);
        assertThat(restore).isGreaterThan(antivirus);
        assertThat(application.substring(post, consent)).contains("if (!testMode) {");
        assertThat(application.substring(antivirus, restore)).contains("}\n                try {");
        assertThat(application.substring(consent, restore)).doesNotContain("Platform.runLater");
        assertThat(application.substring(consent, restore)).doesNotContain("testMode");
        assertWithMessage("the snapshot is started before, so the restore finds what the last run left")
            .that(application.indexOf("sessionAutosave = MainWindow.startSessionAutosave(")).isLessThan(consent);
    }

    @Test
    void theStartupRestoreDecidesFromWhatTheStoreFoundAndWaitsForModalDialogs() throws IOException {
        String start = methodBody(read(MAIN_WINDOW), "public void startSessionRestore(de.kortty.model.SessionRestoreMode mode) {");

        assertThat(start).contains("SessionRestoreDecision.Facts facts = SessionRestoreDecision.Facts.of(startup);");
        assertThat(start).contains("SessionRestoreDecision.decide(mode, facts);");
        assertThat(start).contains("return isModalDialogShowing();");
        assertThat(start).contains("sessionAutosave.carryForward(previous);");
        assertThat(start).contains("showSessionRestoreOffer(text);");
        assertThat(start).contains("restorePreviousSession(RestoreTrigger.AUTO);");
        assertThat(start).contains("}, decision, facts, I18n::get).start();");

        String modal = methodBody(read(MAIN_WINDOW), "private static boolean isModalDialogShowing() {");
        assertThat(modal).contains("stage.getModality() != javafx.stage.Modality.NONE");
        assertThat(modal).contains("window.isShowing()");
    }

    @Test
    void theOfferIsANonModalBarAboveTheStatusLineAndDismissDropsTheSession() throws IOException {
        String offer = methodBody(read(MAIN_WINDOW), "private void showSessionRestoreOffer(String text) {");

        assertThat(offer).contains("statusBar.getChildren().add(0, sessionRestoreOfferBar);");
        assertThat(offer).contains("sessionAutosave.dropCarriedForward();");
        assertThat(offer).doesNotContain("showAndWait");
        assertThat(offer.indexOf("sessionRestoreOfferBar.hideOffer();")).isLessThan(offer.indexOf("restorePreviousSession(RestoreTrigger.OFFER);"));
    }

    @Test
    void everyRestoreOfThePreviousSessionLeavesItsMarkFirstAndBecomesStableAfterAMinute() throws IOException {
        String restore = methodBody(read(MAIN_WINDOW), "private void restorePreviousSession(RestoreTrigger trigger) {");

        int once = restore.indexOf("sessionAutosave.markPreviousRestored();");
        int mark = restore.indexOf("sessionAutosave.beginSessionRestore();");
        int opens = restore.indexOf("restoreProject(project, target);");
        assertThat(once).isAtLeast(0);
        assertWithMessage("the mark is on disk before the first tab opens").that(mark).isGreaterThan(once);
        assertThat(mark).isLessThan(opens);
        assertThat(restore.indexOf("hideSessionRestoreOffers();")).isLessThan(opens);
        assertThat(restore.indexOf("markSessionStableLater();")).isGreaterThan(opens);

        String stable = methodBody(read(MAIN_WINDOW), "private static void markSessionStableLater() {");
        assertThat(stable).contains("SessionAutosaveCoordinator.STABLE_AFTER_MILLIS");
        assertThat(stable).contains("sessionAutosave.markStable();");
    }

    @Test
    void theWindowTabLoadsAndSavesTheModeInItsOwnSection() throws IOException {
        String dialog = read(SETTINGS_DIALOG);

        assertThat(dialog).contains("sessionRestoreModeCombo.getItems().setAll(SessionRestoreMode.values());");
        assertThat(dialog).contains("? globalSettings.getSessionRestoreMode() : SessionRestoreMode.DEFAULT);");
        assertThat(dialog).contains("globalSettings.setSessionRestoreMode(sessionRestoreModeCombo.getValue());");
        assertThat(dialog).contains("windowGrid.section(\"settings.window.restore.header\")");
        assertWithMessage("after the Tabs section, before the fixed geometry")
            .that(dialog.indexOf("settings.window.restore.header\""))
            .isGreaterThan(dialog.indexOf("settings.window.tabSwitchMostRecentFirst.info\""));
        assertThat(dialog.indexOf("settings.window.restore.header\""))
            .isLessThan(dialog.indexOf("settings.window.fixedGeometry.header\""));
        String keys = methodBody(dialog, "private static String sessionRestoreModeKey(SessionRestoreMode mode) {");
        assertThat(keys).contains("case ASK -> \"settings.window.restore.mode.ask\";");
        assertThat(keys).contains("case AUTO -> \"settings.window.restore.mode.auto\";");
        assertThat(keys).contains("case OFF -> \"settings.window.restore.mode.off\";");
    }

    private static String read(Path path) throws IOException {
        // Windows CI checks the sources out with CRLF line endings.
        return Files.readString(path, StandardCharsets.UTF_8).replace("\r\n", "\n");
    }

    /** The text from {@code signature} to the brace closing its body. */
    private static String methodBody(String source, String signature) {
        int start = source.indexOf(signature);
        assertWithMessage("method not found: " + signature).that(start).isAtLeast(0);
        int open = source.indexOf('{', start);
        int depth = 0;
        for (int i = open; i < source.length(); i++) {
            char c = source.charAt(i);
            if (c == '{') {
                depth++;
            } else if (c == '}' && --depth == 0) {
                return source.substring(start, i + 1);
            }
        }
        throw new AssertionError("unbalanced method: " + signature);
    }
}
