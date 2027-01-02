package de.kortty.ui;

import de.kortty.core.SessionScrollbackStore;
import de.kortty.core.SessionSnapshotStore;
import de.kortty.model.GlobalSettings;
import de.kortty.model.Project;
import de.kortty.model.SessionSnapshot;
import de.kortty.model.SessionState;
import de.kortty.model.WindowState;
import org.testng.annotations.Test;

import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static com.google.common.truth.Truth.assertWithMessage;

/**
 * The clean-up of the saved terminal output belongs to the korTTY that writes the session snapshot:
 * a second korTTY started meanwhile, which only reads the snapshot, deletes none of the first one's
 * files. Runs without JavaFX: no terminal view is open, so a round only cleans up.
 */
class SessionScrollbackCoordinatorTest {

    private static SecretKey newKey() throws Exception {
        KeyGenerator generator = KeyGenerator.getInstance("AES");
        generator.init(256);
        return generator.generateKey();
    }

    private static SessionScrollbackCoordinator coordinator(SessionScrollbackStore store, AtomicBoolean enabled,
                                                            AtomicBoolean writesAllowed, SecretKey key,
                                                            Set<String> startupRefs) {
        return new SessionScrollbackCoordinator(store, new SessionScrollbackCoordinator.Environment(
            enabled::get, () -> 1000, () -> key, writesAllowed::get, List::of, Set::of, () -> { }, Runnable::run),
            startupRefs);
    }

    private static Path file(Path configDir, String ref) throws Exception {
        Path dir = Files.createDirectories(SessionScrollbackStore.directoryOf(configDir));
        return Files.writeString(dir.resolve(ref + SessionScrollbackStore.FILE_SUFFIX), "KSB1:x");
    }

    private static void awaitRound(SessionScrollbackCoordinator coordinator) throws Exception {
        Future<?> round = coordinator.writeChangedPanes();
        assertWithMessage("a round ran").that(round).isNotNull();
        round.get(10, TimeUnit.SECONDS);
    }

    @Test
    void startupCanLoadTheEncryptedPaneNamedByThePreviousSessionByDefault() throws Exception {
        SecretKey key = newKey();
        GlobalSettings settings = new GlobalSettings();
        for (boolean clean : List.of(false, true)) {
            Path dir = Files.createTempDirectory("kortty-output-restart-");
            SessionScrollbackStore output = new SessionScrollbackStore(dir);
            Project project = new Project("Last session");
            WindowState window = new WindowState();
            SessionState tab = new SessionState("tab", "connection");
            tab.setScrollbackRef("pane");
            window.addTab(tab);
            project.addWindow(window);
            SessionSnapshot snapshot = new SessionSnapshot();
            snapshot.setProject(project);
            snapshot.setCleanExit(clean);
            try (var writer = SessionSnapshotStore.open(dir)) {
                writer.startUp();
                writer.write(snapshot);
                output.write("pane", List.of("previous output"), 1, 100, key);
                if (clean) {
                    var saving = new SessionScrollbackCoordinator(output,
                        new SessionScrollbackCoordinator.Environment(() -> true, () -> 100, () -> key, () -> true,
                            List::of, () -> SessionScrollbackStore.referencedBy(project), () -> { }, Runnable::run),
                        Set.of());
                    saving.flushForExit(true, settings.isSessionRestoreScrollback());
                }
            }
            try (var reader = SessionSnapshotStore.open(dir)) {
                var startup = reader.startUp();
                var restoring = coordinator(output, new AtomicBoolean(true), new AtomicBoolean(true), key,
                    SessionScrollbackCoordinator.restorableRefs(startup.last(), settings.isSessionRestoreScrollback()));
                restoring.start();
                try {
                    awaitRound(restoring);
                    var restored = reader.loadPrevious().orElseThrow().getProject().getWindows().getFirst()
                        .getTabs().getFirst();
                    assertWithMessage("output after clean exit = " + clean)
                        .that(restoring.loader().apply(restored.getScrollbackRef()).orElseThrow().lines())
                        .containsExactly("previous output");
                } finally {
                    restoring.flushForExit(false, false);
                }
            }
        }
    }

    @Test
    void aCrashRestoresEncryptedOutputWithCleanExitRetentionOff() throws Exception {
        Path configDir = Files.createTempDirectory("kortty-crash-recovery-");
        SessionScrollbackStore store = new SessionScrollbackStore(configDir);
        SecretKey key = newKey();
        store.write("last-pane", List.of("last session"), 1, 100, key);
        store.write("older-pane", List.of("older session"), 1, 100, key);
        SessionSnapshot snapshot = new SessionSnapshot();
        Project project = new Project("Last session");
        WindowState window = new WindowState();
        SessionState tab = new SessionState();
        tab.setScrollbackRef("last-pane");
        window.addTab(tab);
        project.addWindow(window);
        snapshot.setProject(project);

        var coordinator = coordinator(store, new AtomicBoolean(true), new AtomicBoolean(true), key,
            SessionScrollbackCoordinator.restorableRefs(snapshot, false));
        coordinator.start();
        awaitRound(coordinator);
        var loader = coordinator.loader();
        assertWithMessage("last session output").that(loader.apply("last-pane").orElseThrow().lines())
            .containsExactly("last session");
        assertWithMessage("older output deleted").that(store.read("older-pane", key).isEmpty()).isTrue();
        snapshot.setCleanExit(true);
        assertWithMessage("clean exit respects preference")
            .that(SessionScrollbackCoordinator.restorableRefs(snapshot, false)).isEmpty();
        assertWithMessage("opted-in clean exit").that(SessionScrollbackCoordinator.restorableRefs(snapshot, true))
            .containsExactly("last-pane");
        coordinator.flushForExit(true, false);
        assertWithMessage("a clean exit drops the checkpoint").that(store.read("last-pane", key).isEmpty()).isTrue();
    }

    @Test
    void keepingOutputAfterACleanExitRetainsOnlyTheFinalSnapshot() throws Exception {
        Path configDir = Files.createTempDirectory("kortty-clean-retention-");
        Path older = file(configDir, "previous");
        Path current = file(configDir, "current");
        SecretKey key = newKey();
        var coordinator = new SessionScrollbackCoordinator(new SessionScrollbackStore(configDir),
            new SessionScrollbackCoordinator.Environment(() -> true, () -> 1000, () -> key, () -> true,
                List::of, () -> Set.of("current"), () -> { }, Runnable::run), Set.of("previous"));

        coordinator.flushForExit(true, true);

        assertWithMessage("output of the sealed session survives").that(Files.exists(current)).isTrue();
        assertWithMessage("older output is gone").that(Files.exists(older)).isFalse();
    }

    @Test
    void aKorttyThatDoesNotWriteTheSnapshotDeletesNoFileAtStartup() throws Exception {
        Path configDir = Files.createTempDirectory("kortty-scrollback-coordinator-");
        Path kept = file(configDir, "kept");
        AtomicBoolean enabled = new AtomicBoolean(false);
        AtomicBoolean writesAllowed = new AtomicBoolean(false);
        SessionScrollbackCoordinator coordinator = coordinator(new SessionScrollbackStore(configDir), enabled,
            writesAllowed, newKey(), Set.of("kept"));

        // With output forbidden by policy, the writer would delete every file at startup.
        coordinator.start();
        // A round of the same single worker runs after anything start() queued.
        enabled.set(true);
        writesAllowed.set(true);
        awaitRound(coordinator);

        assertWithMessage("the other korTTY's file survived the start of a reading korTTY")
            .that(Files.exists(kept)).isTrue();
    }

    @Test
    void theWritingKorttyCleansUpAtStartupAndAfterEachRound() throws Exception {
        Path configDir = Files.createTempDirectory("kortty-scrollback-coordinator-");
        Path named = file(configDir, "named");
        Path orphan = file(configDir, "orphan");
        AtomicBoolean enabled = new AtomicBoolean(true);
        AtomicBoolean writesAllowed = new AtomicBoolean(true);
        SessionScrollbackCoordinator coordinator = coordinator(new SessionScrollbackStore(configDir), enabled,
            writesAllowed, newKey(), Set.of("named"));

        coordinator.start();
        awaitRound(coordinator);

        assertWithMessage("a file a saved session names is kept").that(Files.exists(named)).isTrue();
        assertWithMessage("a file no saved session names is deleted").that(Files.exists(orphan)).isFalse();
    }

    @Test
    void noRoundRunsWhileAnotherKorttyWritesTheSnapshot() throws Exception {
        Path configDir = Files.createTempDirectory("kortty-scrollback-coordinator-");
        Path orphan = file(configDir, "orphan");
        SessionScrollbackCoordinator coordinator = coordinator(new SessionScrollbackStore(configDir),
            new AtomicBoolean(true), new AtomicBoolean(false), newKey(), Set.of());

        coordinator.start();

        assertWithMessage("no round while this korTTY does not write the snapshot")
            .that(coordinator.writeChangedPanes()).isNull();
        assertWithMessage("its files are left alone").that(Files.exists(orphan)).isTrue();
    }
}
