package de.kortty.core;

import com.google.gson.Gson;
import de.kortty.security.EncryptionService;
import de.kortty.security.MasterPasswordManager;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.*;

/** One authenticated document per profile. No titles, URLs or deletion markers outside the ciphertext. */
public final class GuideFavoriteStore {
    public static final String FILE_NAME = "guide-favorites.enc";
    private static final String LEGACY = "guide-favorites.json";
    private static final String FORMAT = "korTTY-guide-v1\n";
    private static final Gson JSON = new Gson();
    private static final int LIMIT = 4 * 1024 * 1024;
    private static final EncryptionService ENC = new EncryptionService();

    private record Favorite(String url, String title, String name, String note) {}
    // Null value marks a deletion, so an offline copy cannot silently resurrect it.
    private record Revision(String url, long time, Favorite value) {}
    private static final Comparator<Revision> ORDER = Comparator.comparingLong(Revision::time)
        .thenComparing(r -> r.value == null).thenComparing(r -> JSON.toJson(r.value));

    private GuideFavoriteStore() {}

    private static void validate(String url, Favorite f) {
        if (url == null || url.length() > 1024 || !url.matches("[\\w-]+(?:/[\\w-]+)*\\.html(?:#[^\\s#]+)?")
                || (f != null && (!url.equals(f.url) || f.title == null || f.title.length() > 1000
                || f.name == null || f.name.isBlank() || f.name.length() > 160
                || f.note == null || f.note.length() > 8000))) throw new IllegalArgumentException();
    }

    private static String visible(Map<String, Revision> state) {
        return JSON.toJson(state.values().stream().sorted(ORDER.reversed())
            .map(Revision::value).filter(Objects::nonNull).toList());
    }

    private static void update(Map<String, Revision> state, String raw, long now) {
        if (raw.length() > LIMIT) throw new IllegalArgumentException();
        var remaining = new HashSet<>(state.keySet());
        var seen = new HashSet<String>();
        for (var item : JSON.fromJson(raw, Favorite[].class)) {
            validate(item.url, item);
            if (!seen.add(item.url)) throw new IllegalArgumentException();
            remaining.remove(item.url);
            change(state, item.url, item, now);
        }
        for (String url : remaining) change(state, url, null, now);
    }

    private static void change(Map<String, Revision> state, String url, Favorite f, long now) {
        Revision old = state.get(url);
        if (old != null && Objects.equals(old.value, f)) return;
        state.put(url, new Revision(url, old == null ? now : Math.max(now, Math.incrementExact(old.time)), f));
    }

    private static Map<String, Revision> read(Path file, char[] password) throws Exception {
        Map<String, Revision> state = new TreeMap<>();
        if (Files.notExists(file)) return state;
        if (Files.isSymbolicLink(file) || Files.size(file) > LIMIT * 6L) throw new IOException();
        String data = ENC.decryptPassword(Files.readString(file), password);
        if (!data.startsWith(FORMAT) || data.length() > LIMIT + FORMAT.length()) throw new IOException();
        for (var r : JSON.fromJson(data.substring(FORMAT.length()), Revision[].class)) {
            validate(r.url, r.value);
            if (r.time < 0 || state.put(r.url, r) != null) throw new IOException();
        }
        return state;
    }

    private static void write(Path file, Map<String, Revision> state, char[] password) throws Exception {
        String data = JSON.toJson(state.values());
        if (data.length() > LIMIT) throw new IOException();
        AtomicFileWriter.writeStoreAtomically(file, ENC.encryptPassword(FORMAT + data, password),
            AtomicFileWriter.FileMode.OWNER_ONLY);
    }

    private static char[] key(MasterPasswordManager vault) {
        if (!vault.isUnlocked() || vault.getMasterPassword() == null) throw new IllegalStateException();
        return vault.getMasterPassword();
    }

    public static synchronized String load(Path profile, MasterPasswordManager vault) throws Exception {
        char[] password = key(vault);
        Path file = profile.resolve(FILE_NAME);
        var state = read(file, password);
        Path legacy = profile.resolve(LEGACY);
        if (!Files.notExists(legacy)) {
            if (Files.isSymbolicLink(legacy) || Files.size(legacy) > LIMIT * 4L) throw new IOException();
            var imported = new TreeMap<String, Revision>();
            update(imported, Files.readString(legacy), Files.getLastModifiedTime(legacy).toMillis());
            imported.forEach(state::putIfAbsent);
            write(file, state, password);
            if (!read(file, password).equals(state)) throw new IOException();
            Files.delete(legacy);
        }
        return visible(state);
    }

    public static synchronized String save(Path profile, MasterPasswordManager vault, String expected,
                                           String changes) throws Exception {
        char[] password = key(vault);
        Path file = profile.resolve(FILE_NAME);
        var state = read(file, password);
        if (!visible(state).equals(expected)) throw new ConcurrentModificationException();
        update(state, changes, System.currentTimeMillis());
        write(file, state, password);
        return visible(state);
    }

    public static String sync(Path profile, Path folder, MasterPasswordManager vault) throws Exception {
        return sync(profile, folder, vault, () -> true);
    }

    static String sync(Path profile, Path folder, MasterPasswordManager vault,
                       java.util.function.BooleanSupplier active) throws Exception {
        if (Files.isSameFile(profile, folder) || vault.usesBootstrapPassword()) throw new IOException();
        char[] password = key(vault);
        Path local = profile.resolve(FILE_NAME);
        Path remote = folder.resolve(FILE_NAME);
        try (var channel = FileChannel.open(folder.resolve(FILE_NAME + ".lock"), StandardOpenOption.CREATE,
                StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS); var lock = channel.tryLock()) {
            if (lock == null) throw new IOException();
            // Network I/O must never hold the local save lock. Read the latest local edits after the fetch.
            var incoming = read(remote, password);
            Map<String, Revision> merged;
            synchronized (GuideFavoriteStore.class) {
                if (!active.getAsBoolean() || password != key(vault)) throw new IOException();
                var state = read(local, password);
                merged = new TreeMap<>(state);
                incoming.forEach((url, r) -> merged.merge(url, r, (a, b) -> ORDER.compare(a, b) >= 0 ? a : b));
                if (!merged.equals(state)) write(local, merged, password);
            }
            if (!active.getAsBoolean() || password != key(vault)) throw new IOException();
            if (!merged.equals(incoming)) write(remote, merged, password);
            return visible(merged);
        }
    }

    public static synchronized void rekey(Path profile, char[] oldPassword, char[] newPassword) throws Exception {
        Path file = profile.resolve(FILE_NAME);
        if (!Files.notExists(file)) write(file, read(file, oldPassword), newPassword);
    }
}
