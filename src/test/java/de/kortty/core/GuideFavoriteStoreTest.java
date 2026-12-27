package de.kortty.core;

import de.kortty.security.MasterPasswordManager;
import de.kortty.model.GlobalSettings;
import de.kortty.model.StoredCredential;
import org.testng.annotations.Test;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static com.google.common.truth.Truth.assertThat;
import static org.testng.Assert.expectThrows;

public class GuideFavoriteStoreTest {
    private static final String ONE = "[{\"url\":\"index.html#start\",\"title\":\"Start\",\"name\":\"MyName\",\"note\":\"PrivateText\"}]";
    private static final String TWO = ONE.replace("index.html#start", "features/sftp.html");

    private MasterPasswordManager vault(Path path, String password) throws Exception {
        var vault = new MasterPasswordManager(path);
        vault.setupPassword(password.toCharArray());
        return vault;
    }

    @Test
    public void migratesOnlyWhenUnlockedAndSurvivesPasswordChange() throws Exception {
        Path dir = Files.createTempDirectory("guide-profile");
        var vault = vault(dir, "test-password");
        Path legacy = Files.writeString(dir.resolve("guide-favorites.json"), ONE);
        var locked = new MasterPasswordManager(dir);
        expectThrows(IllegalStateException.class, () -> GuideFavoriteStore.load(dir, locked));
        assertThat(Files.exists(legacy)).isTrue();
        assertThat(GuideFavoriteStore.load(dir, vault)).isEqualTo(ONE);
        assertThat(Files.exists(legacy)).isFalse();
        String cipher = Files.readString(dir.resolve(GuideFavoriteStore.FILE_NAME));
        for (String token : List.of("index.html", "MyName", "PrivateText")) assertThat(cipher).doesNotContain(token);
        vault.changePassword("test-password".toCharArray(), "new-password".toCharArray());
        assertThat(locked.verifyPassword("new-password".toCharArray())).isTrue();
        assertThat(GuideFavoriteStore.load(dir, locked)).isEqualTo(ONE);
        var settings = new GlobalSettings();
        var credentials = new CredentialManager(dir);
        var login = new StoredCredential("backup", "user", StoredCredential.Environment.PRODUCTION);
        credentials.setPassword(login, "zip-password", locked.getMasterPassword());
        credentials.addCredential(login);
        settings.setBackupEncryptionType(GlobalSettings.BackupEncryptionType.PASSWORD);
        settings.setBackupCredentialId(login.getId());
        var archive = new BackupManager(dir, settings).createBackup(Files.createTempDirectory("guide-archive"),
            credentials, null, locked.getMasterPassword());
        Path target = Files.createTempDirectory("guide-target");
        var other = vault(target, "other-password");
        var result = new BackupManager(target, new GlobalSettings()).restoreBackup(archive, "zip-password", false,
            other.getMasterPassword().clone(), (attempt, names) -> "new-password".toCharArray());
        assertThat(result.skippedSecretFiles()).isEmpty();
        assertThat(GuideFavoriteStore.load(target, other)).isEqualTo(ONE);
    }

    @Test
    public void mergesIndependentEditsAndDeletionsAndPreservesUnreadableCopies() throws Exception {
        Path a = Files.createTempDirectory("guide-a");
        Path b = Files.createTempDirectory("guide-b");
        Path shared = Files.createTempDirectory("guide-shared");
        var first = vault(a, "test-password");
        var second = vault(b, "test-password");
        GuideFavoriteStore.save(a, first, "[]", ONE);
        GuideFavoriteStore.save(b, second, "[]", TWO);
        GuideFavoriteStore.sync(a, shared, first);
        var both = GuideFavoriteStore.sync(b, shared, second);
        assertThat(both).contains("index.html");
        assertThat(both).contains("features/sftp.html");
        GuideFavoriteStore.save(b, second, both, TWO);
        GuideFavoriteStore.sync(b, shared, second);
        assertThat(GuideFavoriteStore.sync(a, shared, first)).isEqualTo(TWO);
        expectThrows(java.util.ConcurrentModificationException.class, () -> GuideFavoriteStore.save(a, first, ONE, "[]"));
        Path remote = shared.resolve(GuideFavoriteStore.FILE_NAME);
        String before = Files.readString(remote);
        assertThat(before).doesNotContain("PrivateText");
        first.changePassword("test-password".toCharArray(), "different".toCharArray());
        expectThrows(Exception.class, () -> GuideFavoriteStore.sync(a, shared, first));
        assertThat(Files.readString(remote)).isEqualTo(before);
        Files.writeString(remote, "invalid");
        expectThrows(Exception.class, () -> GuideFavoriteStore.sync(b, shared, second));
        assertThat(GuideFavoriteStore.load(b, second)).isEqualTo(TWO);
        assertThat(Files.readString(remote)).isEqualTo("invalid");
    }

    private void await(java.util.concurrent.Callable<Boolean> condition) throws Exception {
        long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(12);
        while (!condition.call()) {
            if (System.nanoTime() > deadline) throw new AssertionError("Automatic sync timed out");
            Thread.sleep(25);
        }
    }

    @Test
    public void automaticallyMergesAfterRestartAndReconnectAndCanBeDisabled() throws Exception {
        Path first = Files.createTempDirectory("guide-auto-a");
        Path second = Files.createTempDirectory("guide-auto-b");
        Path shared = Files.createTempDirectory("guide-auto").resolve("offline");
        var a = vault(first, "test-password");
        var b = vault(second, "test-password");
        try (var sync = new GuideFavoriteSync(first, a, 200)) {
            sync.start();
            assertThat(sync.folder()).isNull();
            sync.configure(shared);
            await(() -> sync.status().equals("retry"));
            GuideFavoriteStore.save(first, a, "[]", ONE);
            assertThat(Files.notExists(shared)).isTrue();
            Files.createDirectory(shared);
            await(() -> sync.status().contains(":"));
            assertThat(Files.readString(shared.resolve(GuideFavoriteStore.FILE_NAME))).doesNotContain("PrivateText");
        }
        try (var sync = new GuideFavoriteSync(second, b, 200)) {
            sync.start();
            sync.configure(shared);
            await(() -> GuideFavoriteStore.load(second, b).equals(ONE));
            await(() -> sync.status().contains(":"));
            String previous = Files.readString(shared.resolve(GuideFavoriteStore.FILE_NAME));
            GuideFavoriteStore.save(second, b, ONE, TWO);
            sync.request();
            await(() -> GuideFavoriteStore.load(second, b).equals(TWO) &&
                !Files.readString(shared.resolve(GuideFavoriteStore.FILE_NAME)).equals(previous) && sync.status().contains(":"));

        }
        try (var sync = new GuideFavoriteSync(first, a, 200)) {
            sync.start();
            assertThat(sync.folder()).isEqualTo(shared);
            await(() -> GuideFavoriteStore.load(first, a).equals(TWO));
            await(() -> sync.status().contains(":"));
            sync.configure(null);
            assertThat(sync.folder()).isNull();
            assertThat(sync.status()).isEqualTo("off");
            assertThat(GuideFavoriteStore.load(first, a)).isEqualTo(TWO);
        }
        try (var sync = new GuideFavoriteSync(first, a)) {
            sync.start();
            assertThat(sync.folder()).isNull();
        }
    }
}
