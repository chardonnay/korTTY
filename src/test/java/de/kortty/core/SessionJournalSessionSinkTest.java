package de.kortty.core;

import de.kortty.model.GlobalSettings;
import de.kortty.model.ServerConnection;
import de.kortty.model.SessionJournalLogFormat;
import de.kortty.model.SessionJournalMeta;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import static com.google.common.truth.Truth.assertThat;

/** The live-entry sink must mirror exactly what the writer thread persisted — nothing more, nothing less. */
class SessionJournalSessionSinkTest {

    private Path tempDir;
    private GlobalSettings settings;
    private SessionJournalService service;

    @BeforeMethod
    void setUp() throws IOException {
        tempDir = Files.createTempDirectory("kortty-session-journal-sink-test");
        settings = new GlobalSettings();
        settings.setSessionJournalStoragePath(tempDir.resolve("journals").toString());
        service = new SessionJournalService();
    }

    @AfterMethod
    void tearDown() throws IOException {
        if (tempDir == null || !Files.exists(tempDir)) {
            return;
        }
        try (var paths = Files.walk(tempDir)) {
            paths.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException e) {
                    throw new IllegalStateException("Failed to delete temp path " + path, e);
                }
            });
        }
    }

    private ServerConnection sampleConnection() {
        ServerConnection connection = new ServerConnection("Sink Test", "192.168.1.9", 22, "daniel");
        connection.getSessionJournalConfig().setEnabled(true);
        return connection;
    }

    private SessionJournalSession sessionWithTinyParts(long maxLogSizeBytes, int maxLogParts) throws IOException {
        Path directory = tempDir.resolve("tiny-journal");
        Files.createDirectories(directory);
        SessionJournalMeta meta = new SessionJournalMeta();
        meta.setConnectionName("Sink Test");
        meta.setHost("192.168.1.9");
        meta.setPort(22);
        meta.setUsername("daniel");
        meta.setStartedAt(OffsetDateTime.now());
        return new SessionJournalSession(
            service, directory, "journal-sink-test", SessionJournalLogFormat.JSON, meta,
            "tab-1234567890ab", true, false, 0, maxLogSizeBytes, maxLogParts, new SessionJournalRedactor());
    }

    @Test
    void deliversPersistedEntriesInSequenceToRegisteredSinks() throws IOException {
        SessionJournalSession session = service.createSession(
            sampleConnection(), "tab-1234567890ab", settings, List.of(), false);
        List<SessionJournalLogEntry> received = new CopyOnWriteArrayList<>();
        session.addLiveEntrySink(received::add);
        session.start();

        session.appendOutputChunk("Welcome to web01\r\n");
        session.appendInputLine("uptime");
        session.noteReconnect();
        waitUntil(() -> received.size() >= 3);
        session.close();

        assertThat(received.stream().map(SessionJournalLogEntry::kind).toList()).containsExactly(
            SessionJournalLogEntry.Kind.OUT,
            SessionJournalLogEntry.Kind.IN,
            SessionJournalLogEntry.Kind.NOTE).inOrder();
        assertThat(received.get(0).text()).isEqualTo("Welcome to web01");
        assertThat(received.get(1).text()).isEqualTo("uptime");
        assertThat(received.get(2).text()).isEqualTo("session reconnected");
        assertThat(received.stream().map(SessionJournalLogEntry::seq).toList()).isInOrder();
    }

    @Test
    void sharesOneJournalWithoutMixingTerminalStreams() throws IOException {
        for (SessionJournalLogFormat format : SessionJournalLogFormat.values()) {
            settings.setSessionJournalLogFormat(format);
            SessionJournalSession session = service.createSession(
                sampleConnection(), "shared-tab", settings, List.of("foreign-secret"), true);
            try (session) {
                session.start();
                var first = session.addTerminalCapture("Terminal 1", true);
                var second = session.addTerminalCapture("Terminal 2", false);
                first.appendOutputChunk("one-");
                second.appendOutputChunk("second\r\n");
                first.appendOutputChunk("foreign-secret\r\n");
                second.appendSeedLines(List.of("second history"));
                second.appendInputLine("excluded");
                first.close();
                second.appendOutputChunk("still recording\r\n");
            }

            var log = service.readLogAfter(session.getDirectory(), 0);
            assertThat(log.stream().filter(entry -> "Terminal 1".equals(entry.source()))
                .map(SessionJournalLogEntry::text).toList()).hasSize(1);
            assertThat(log.stream().filter(entry -> "Terminal 1".equals(entry.source()))
                .findFirst().orElseThrow().text()).startsWith("one-");
            assertThat(log.stream().filter(entry -> "Terminal 2".equals(entry.source()))
                .map(SessionJournalLogEntry::text).toList())
                .containsAtLeast("second", "second history", "still recording").inOrder();
            assertThat(log.stream().map(SessionJournalLogEntry::text).toList()).doesNotContain("excluded");
            assertThat(log.stream().noneMatch(entry -> entry.text() != null
                && entry.text().contains("foreign-secret"))).isTrue();
        }
    }

    @Test
    void aPasswordPromptOnlySuppressesInputFromItsOwnTerminal() throws Exception {
        try (SessionJournalSession session = service.createSession(
                sampleConnection(), "shared-password", settings, List.of(), false)) {
            session.start();
            var first = session.addTerminalCapture("first", true);
            var second = session.addTerminalCapture("second", true);
            first.appendOutputChunk("[sudo] password for demo:");
            waitUntil(session::isInputSuppressed);
            second.appendInputLine("uptime");
            second.appendOutputChunk("second output\r\n");
            first.appendInputLine("never-write-this-password");
        }
        var journal = service.listJournals(settings).getFirst();
        var log = service.readLogAfter(journal.getDirectory(), 0);
        assertThat(log.stream().filter(entry -> entry.kind() == SessionJournalLogEntry.Kind.IN)
            .map(SessionJournalLogEntry::text).toList()).containsExactly("uptime", "").inOrder();
        assertThat(log.stream().filter(SessionJournalLogEntry::redacted)
            .map(SessionJournalLogEntry::source).toList()).containsExactly("first");
    }

    @Test
    void concurrentTerminalOutputsArePersistedInUniqueSequenceOrder() throws Exception {
        SessionJournalSession session = service.createSession(
            sampleConnection(), "shared-concurrent", settings, List.of(), false);
        try (session; var workers = java.util.concurrent.Executors.newFixedThreadPool(3)) {
            session.start();
            List<java.util.concurrent.Future<?>> tasks = new java.util.ArrayList<>();
            for (int terminal = 0; terminal < 3; terminal++) {
                var stream = session.addTerminalCapture("source-" + terminal, true);
                tasks.add(workers.submit(() -> {
                    for (int line = 0; line < 200; line++) {
                        stream.appendOutputChunk("line-" + line + "\r\n");
                    }
                }));
            }
            for (var task : tasks) {
                task.get(10, java.util.concurrent.TimeUnit.SECONDS);
            }
        }
        var log = service.readLogAfter(session.getDirectory(), 0);
        assertThat(log.stream().filter(entry -> entry.kind() == SessionJournalLogEntry.Kind.OUT).count())
            .isEqualTo(600);
        assertThat(log.stream().map(SessionJournalLogEntry::seq).toList()).isInStrictOrder();
    }

    @Test
    void failingSinkNeverStopsWritingOrStarvesOtherSinks() throws IOException {
        SessionJournalSession session = service.createSession(
            sampleConnection(), "tab-1234567890ab", settings, List.of(), false);
        List<SessionJournalLogEntry> received = new CopyOnWriteArrayList<>();
        session.addLiveEntrySink(entry -> {
            throw new IllegalStateException("boom");
        });
        session.addLiveEntrySink(received::add);
        session.start();

        session.appendInputLine("ls -la");
        session.appendInputLine("pwd");
        waitUntil(() -> received.size() >= 2);
        session.close();

        assertThat(received.stream().map(SessionJournalLogEntry::text).toList())
            .containsExactly("ls -la", "pwd").inOrder();
        List<SessionJournalLogEntry> persisted =
            SessionJournalLogReader.readAfter(session.getDirectory(), 0);
        assertThat(persisted.stream().map(SessionJournalLogEntry::text).toList())
            .containsAtLeast("ls -la", "pwd").inOrder();
    }

    @Test
    void userNotesReachTheSinkAndTheLog() throws IOException {
        SessionJournalSession session = service.createSession(
            sampleConnection(), "tab-1234567890ab", settings, List.of("vault-secret-pw"), false);
        List<SessionJournalLogEntry> received = new CopyOnWriteArrayList<>();
        session.addLiveEntrySink(received::add);
        session.start();

        session.appendUserNote("checkpoint before restart of vault-secret-pw");
        waitUntil(() -> received.size() >= 1);
        session.close();

        assertThat(received.get(0).kind()).isEqualTo(SessionJournalLogEntry.Kind.NOTE);
        assertThat(received.get(0).text()).doesNotContain("vault-secret-pw");
        assertThat(received.get(0).text()).contains("checkpoint before restart");
        List<SessionJournalLogEntry> persisted =
            SessionJournalLogReader.readAfter(session.getDirectory(), 0);
        assertThat(persisted.stream().anyMatch(e ->
            e.kind() == SessionJournalLogEntry.Kind.NOTE
                && e.text().startsWith("checkpoint before restart"))).isTrue();
    }

    @Test
    void removedSinkReceivesNothingFurther() throws IOException {
        SessionJournalSession session = service.createSession(
            sampleConnection(), "tab-1234567890ab", settings, List.of(), false);
        List<SessionJournalLogEntry> received = new CopyOnWriteArrayList<>();
        Consumer<SessionJournalLogEntry> sink = received::add;
        session.addLiveEntrySink(sink);
        session.start();

        session.appendInputLine("first");
        waitUntil(() -> received.size() >= 1);
        session.removeLiveEntrySink(sink);
        session.appendInputLine("second");
        session.close();

        assertThat(received.stream().map(SessionJournalLogEntry::text).toList())
            .containsExactly("first");
    }

    @Test
    void rotationNotesReachTheSinkAndOutputStopsAfterCaptureStop() throws IOException, InterruptedException {
        List<SessionJournalLogEntry> received = new CopyOnWriteArrayList<>();
        CountDownLatch stopped = new CountDownLatch(1);
        int sizeAtStop;
        try (SessionJournalSession session = sessionWithTinyParts(700, 2)) {
            session.addLiveEntrySink(entry -> {
                received.add(entry);
                if (entry.kind() == SessionJournalLogEntry.Kind.NOTE
                        && entry.text().startsWith("output capture stopped")) {
                    stopped.countDown();
                }
            });
            session.start();

            // Each distinct line takes more than half a part. Three lines force rotation and stop.
            for (int i = 0; i < 3; i++) {
                session.appendOutputChunk("line-" + i + " " + "x".repeat(400) + "\r\n");
            }
            assertThat(stopped.await(5, TimeUnit.SECONDS)).isTrue();
            assertThat(received.stream().anyMatch(e ->
                e.kind() == SessionJournalLogEntry.Kind.NOTE
                    && e.text().equals("continued in part 2"))).isTrue();

            sizeAtStop = received.size();
            session.appendOutputChunk("after-stop output\r\n");
            session.appendInputLine("input still captured");
        } // close drains the writer queue before checking the sink.

        List<SessionJournalLogEntry> afterStop = received.subList(sizeAtStop, received.size());
        assertThat(afterStop.stream().noneMatch(e ->
            e.kind() == SessionJournalLogEntry.Kind.OUT
                || e.kind() == SessionJournalLogEntry.Kind.SEED)).isTrue();
        assertThat(afterStop.stream().anyMatch(e ->
            e.kind() == SessionJournalLogEntry.Kind.IN
                && e.text().equals("input still captured"))).isTrue();
    }

    private static void waitUntil(java.util.function.BooleanSupplier condition) {
        long deadline = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < deadline) {
            if (condition.getAsBoolean()) {
                return;
            }
            try {
                Thread.sleep(20);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }
}
