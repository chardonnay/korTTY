package de.kortty.antivirus;

import de.kortty.KorTTYApplication;
import de.kortty.core.remote.edit.RemoteEditTempDirs;
import de.kortty.model.AntivirusSettings;
import de.kortty.policy.AntivirusPolicy;
import de.kortty.policy.PolicyManager;
import de.kortty.ui.AntivirusUI;
import de.kortty.ui.I18n;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Central decision point shared by interactive file operations and unattended transfers. */
public final class VirusGuard {
    private static final ThreadLocal<Consumer<ScanResult>> OBSERVER = new ThreadLocal<>();
    private static final ThreadLocal<Context> OVERRIDE = new ThreadLocal<>();

    private VirusGuard() {}

    record Context(AntivirusSettings settings, AntivirusPolicy policy, Supplier<ScanResult> probe) {}

    static Observation use(Context context) {
        Context previous = OVERRIDE.get();
        OVERRIDE.set(context);
        return () -> OVERRIDE.set(previous);
    }

    private static Context current() {
        Context override = OVERRIDE.get();
        if (override != null) return override;
        var app = KorTTYApplication.getInstance();
        var manager = app == null ? null : app.getGlobalSettingsManager();
        var settings = manager == null ? new AntivirusSettings() : manager.getSettings().getAntivirus();
        return new Context(settings, PolicyManager.effective().antivirus(), null);
    }

    public interface Observation extends AutoCloseable {
        @Override void close();
    }

    /** Scoped to the worker doing the transfer. No filenames or contents are retained. */
    public static Observation observe(Consumer<ScanResult> listener) {
        var previous = OBSERVER.get();
        OBSERVER.set(previous == null ? listener : previous.andThen(listener));
        return () -> {
            if (previous == null) OBSERVER.remove();
            else OBSERVER.set(previous);
        };
    }

    public static boolean enabled(ScanAction action) {
        var ctx = current();
        return ctx.policy.shouldScan(ctx.settings, action);
    }

    /** A dedicated user switch controls the operation unless its underlying transfer is mandatory. */
    public static ScanAction forOperation(ScanAction operation, ScanAction transfer) {
        return current().policy.required(transfer) ? transfer : operation;
    }

    /** Copies across two endpoints are both an upload and a download. */
    public static ScanAction strongest(ScanAction first, ScanAction second) {
        var ctx = current();
        if (ctx.policy.required(first)) return first;
        if (ctx.policy.required(second)) return second;
        return ctx.policy.shouldScan(ctx.settings, first) ? first : second;
    }

    public static boolean abortBatch() {
        var ctx = current();
        return ctx.policy.abortBatch(ctx.settings);
    }

    /** Auto selection only picks an approved provider. Never fall back after an inconclusive scan. */
    public static String provider(AntivirusSettings settings, AntivirusPolicy policy) {
        String id = settings.getScanner();
        if ("auto".equals(id)) {
            return Scanners.available().stream().filter(policy::allowedScanner).findFirst().orElse(null);
        }
        return id != null && policy.allowedScanner(id) ? id : null;
    }

    public static void check(ScanAction action, byte[] bytes, String name) throws IOException {
        check(action, name, id -> Scanners.scan(id, bytes, name));
    }

    public static void check(ScanAction action, Path file) throws IOException {
        check(action, file, file.getFileName().toString());
    }

    /** Retain the original extension for scanners even when reading from a partial file. */
    public static void check(ScanAction action, Path file, String displayName) throws IOException {
        if (!enabled(action)) return;
        var before = Files.readAttributes(file, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
        if (!before.isRegularFile()) throw new IOException("Expected a regular file");
        check(action, displayName, id -> Scanners.scanFile(id, file, displayName));
        // Recheck even after a user accepted an incomplete scan. That decision only applies
        // to the original file, never to a replacement made while the prompt was open.
        var after = Files.readAttributes(file, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
        if (!after.isRegularFile() || before.size() != after.size()
                || !Objects.equals(before.fileKey(), after.fileKey())
                || !before.lastModifiedTime().equals(after.lastModifiedTime())) {
            throw new ScanBlockedException(I18n.get("antivirus.unchecked", file.getFileName(),
                "File changed during scan"), false);
        }
    }

    /** External transfer tools do not expose the individual bytes to the application. */
    public static void external(ScanAction action) throws ScanBlockedException {
        if (!enabled(action)) return;
        decide(current(), action, "rsync", new ScanResult(ScanResult.Status.UNCHECKED, I18n.get("antivirus.rsync")));
    }

    private static void check(ScanAction action, String name, java.util.function.Function<String,ScanResult> scan)
            throws IOException {
        Context ctx = current();
        if (!ctx.policy.shouldScan(ctx.settings, action)) return;
        ScanResult result = AntivirusUI.background(() -> {
            if (ctx.probe != null) return ctx.probe.get();
            try {
                String id = provider(ctx.settings, ctx.policy);
                if (id != null) return scan.apply(id);
            } catch (RuntimeException | LinkageError failure) {
                return new ScanResult(ScanResult.Status.UNCHECKED, failure.getClass().getSimpleName());
            }
            return new ScanResult(ScanResult.Status.UNCHECKED, I18n.get("antivirus.unavailable"));
        });
        decide(ctx, action, name, result);
    }

    private static void decide(Context ctx, ScanAction action, String name, ScanResult result)
            throws ScanBlockedException {
        var listener = OBSERVER.get();
        if (listener != null) listener.accept(result);
        if (ctx.probe == null) AntivirusUI.report(result);
        if (result.status() == ScanResult.Status.CLEAN) return;
        boolean infected = result.status() == ScanResult.Status.INFECTED;
        String subject = name.replaceAll("[\\p{Cntrl}\\p{Cf}]", "?");
        String reason = I18n.get(infected ? "antivirus.found" : "antivirus.unchecked",
            subject, result.detail());
        if (!infected && !ctx.policy.required(action) && !ctx.policy.forceBlock()
                && !Thread.currentThread().isInterrupted()) {
            if ("warn".equals(ctx.settings.getOnError())) return;
            if ("ask".equals(ctx.settings.getOnError()) && !action.unattended() && action != ScanAction.DRAG_OUT
                    && AntivirusUI.confirm(reason)) return;
        }
        throw new ScanBlockedException(reason, infected);
    }

    /** Keep the upload independent of edits to its original path after the scan. */
    public static Prepared prepare(ScanAction action, Path source) throws IOException {
        if (!enabled(action)) return new Prepared(source, null);
        return AntivirusUI.background(() -> {
            if (!Files.isRegularFile(source)) throw new IOException("Expected a regular file");
            Path dir = RemoteEditTempDirs.create(RemoteEditTempDirs.defaultRoot());
            try {
                Path file = dir.resolve(source.getFileName());
                Files.copy(source, file);
                Files.setLastModifiedTime(file, Files.getLastModifiedTime(source));
                check(action, file);
                return new Prepared(file, dir);
            } catch (IOException | RuntimeException | Error failure) {
                RemoteEditTempDirs.delete(dir);
                throw failure;
            }
        });
    }

    public static final class Prepared implements AutoCloseable {
        private final Path path;
        private final Path dir;

        private Prepared(Path path, Path dir) {
            this.path = path;
            this.dir = dir;
        }

        public Path path() { return path; }

        @Override public void close() {
            RemoteEditTempDirs.delete(dir);
        }
    }
}
