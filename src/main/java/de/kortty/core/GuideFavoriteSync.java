package de.kortty.core;

import de.kortty.security.MasterPasswordManager;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Profile lifetime, including periods when the guide window is closed. */
public final class GuideFavoriteSync implements AutoCloseable {
    private final Path profile;
    private final Path preference;
    private final MasterPasswordManager vault;
    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread = new Thread(r, "GuideFavoriteSync");
        thread.setDaemon(true);
        return thread;
    });
    private final AtomicBoolean queued = new AtomicBoolean();
    private volatile Path folder;
    private volatile String status = "off";
    private volatile Runnable listener;
    private volatile boolean closed;
    private boolean started;
    private final long interval;

    public GuideFavoriteSync(Path profile, MasterPasswordManager vault) {
        this(profile, vault, 60_000);
    }

    GuideFavoriteSync(Path profile, MasterPasswordManager vault, long interval) {
        this.profile = profile;
        this.preference = profile.resolve("guide-sync-folder.txt");
        this.vault = vault;
        this.interval = interval;
    }

    public synchronized void start() {
        if (closed || started || !vault.isUnlocked()) return;
        started = true;
        try {
            if (!Files.notExists(preference)) {
                if (Files.isSymbolicLink(preference) || Files.size(preference) > 32768) throw new IOException();
                Path saved = Path.of(Files.readString(preference));
                if (!saved.isAbsolute()) throw new IOException();
                folder = saved;
            }
        } catch (Exception e) {
            status = "settings";
        }
        worker.scheduleWithFixedDelay(this::request, interval, interval, TimeUnit.MILLISECONDS);
        request();
    }

    public Path folder() { return folder; }
    public String status() { return status; }
    public void listen(Runnable callback) { listener = callback; }

    public synchronized void configure(Path selected) throws IOException {
        if (closed || !vault.isUnlocked()) throw new IOException();
        if (selected == null) {
            Files.deleteIfExists(preference);
            folder = null;
            publish("off");
        } else {
            Path path = selected.toAbsolutePath().normalize();
            if (path.equals(profile.toAbsolutePath().normalize())) throw new IOException();
            AtomicFileWriter.writeStoreAtomically(preference, path.toString(), AtomicFileWriter.FileMode.OWNER_ONLY);
            folder = path;
            publish("busy");
            request();
        }
    }

    private void publish(String value) {
        status = value;
        Runnable notify = listener;
        if (notify != null) notify.run();
    }

    public synchronized void request() {
        if (closed || folder == null || !queued.compareAndSet(false, true)) return;
        worker.execute(() -> {
            queued.set(false);
            Path destination = folder;
            if (destination == null || closed || !vault.isUnlocked()) return;
            String result;
            try {
                GuideFavoriteStore.load(profile, vault);
                GuideFavoriteStore.sync(profile, destination, vault, () -> !closed && folder == destination);
                result = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"));
            } catch (Exception e) {
                result = vault.usesBootstrapPassword() ? "password" : "retry";
            }
            if (!closed && folder == destination) publish(result);
        });
    }

    @Override public synchronized void close() {
        closed = true;
        listener = null;
        worker.shutdownNow();
    }
}
