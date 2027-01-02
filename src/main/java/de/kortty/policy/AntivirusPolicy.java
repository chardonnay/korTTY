package de.kortty.policy;

import de.kortty.antivirus.ScanAction;
import de.kortty.model.AntivirusSettings;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;

/** Immutable scanner restrictions. Apply them at the file boundary, even for headless jobs. */
public record AntivirusPolicy(boolean disabled, Set<ScanAction> mandatory, Set<String> allowedScanners,
                              boolean allowInstall, boolean forceUpdate, boolean forceBlock, Boolean batchAbort) {
    static final AntivirusPolicy NONE = new AntivirusPolicy(false, Set.of(), AntivirusSettings.SCANNERS,
        true, false, false, null);
    // Nothing may be handed to a scanner or released without a scan during lockdown.
    static final AntivirusPolicy LOCKDOWN = new AntivirusPolicy(false, EnumSet.allOf(ScanAction.class),
        Set.of(), false, false, true, true);

    public AntivirusPolicy {
        mandatory = Set.copyOf(mandatory);
        allowedScanners = Set.copyOf(allowedScanners);
    }

    public enum Mode {
        OPTIONAL, REQUIRED, DISABLED, CONFLICT;

        static Mode combine(Mode left, Mode right) {
            if (left == OPTIONAL || left == right) return right;
            if (right == OPTIONAL) return left;
            return CONFLICT;
        }
    }

    static AntivirusPolicy resolve(EffectivePolicy.Resolver resolver) {
        Mode mode = resolver.resolve(r -> r.antivirus().mode(), Mode::combine);
        if (mode == Mode.CONFLICT) return LOCKDOWN;
        boolean disabled = mode == Mode.DISABLED;
        EnumSet<ScanAction> mandatory = EnumSet.noneOf(ScanAction.class);
        for (ScanAction action : ScanAction.values()) {
            // Scheduled transfers inherit a general transfer requirement unless a higher
            // policy tier explicitly relaxes the scheduled action. A user preference never can.
            Boolean required = resolver.resolveRequire(r -> {
                var rules = r.antivirus().actions();
                ScanAction transfer = switch (action) {
                    case JOB_DOWNLOAD -> ScanAction.DOWNLOAD;
                    case JOB_UPLOAD -> ScanAction.UPLOAD;
                    default -> action;
                };
                if (Boolean.TRUE.equals(rules.get(transfer))) return Boolean.TRUE;
                return rules.get(action);
            });
            if (mode == Mode.REQUIRED || Boolean.TRUE.equals(required)) mandatory.add(action);
        }
        Set<String> scanners = resolver.resolve(r -> r.antivirus().allowedScanners(), (a, b) -> {
            Set<String> intersection = new HashSet<>(a);
            intersection.retainAll(b);
            return intersection;
        });
        if (scanners == null) scanners = AntivirusSettings.SCANNERS;
        // A disabled scanner must never be invoked, even as a fallback for a conflicting mandate.
        if (disabled) scanners = Set.of();
        boolean install = scanners.contains("clamav")
            && !Boolean.FALSE.equals(resolver.resolveAllow(r -> r.antivirus().allowInstall()));
        boolean update = scanners.contains("clamav")
            && Boolean.TRUE.equals(resolver.resolveRequire(r -> r.antivirus().forceUpdate()));
        boolean block = mandatory.size() == ScanAction.values().length
            || Boolean.TRUE.equals(resolver.resolveRequire(r -> r.antivirus().forceBlock()));
        Boolean abort = resolver.resolveRequire(r -> r.antivirus().abortBatch());
        return new AntivirusPolicy(disabled && mandatory.isEmpty(), mandatory, scanners, install, update, block, abort);
    }

    public boolean required() { return !mandatory.isEmpty(); }
    public boolean required(ScanAction action) { return mandatory.contains(action); }
    public boolean managed(ScanAction action) { return disabled || required(action); }
    public boolean allowedScanner(String id) { return id != null && allowedScanners.contains(id); }
    public boolean batchManaged() { return batchAbort != null; }

    public boolean shouldScan(AntivirusSettings settings, ScanAction action) {
        return required(action) || (!disabled && settings.isEnabled() && settings.isScanEnabled(action));
    }

    public boolean abortBatch(AntivirusSettings settings) {
        return batchManaged() ? batchAbort : settings.isAbortBatch();
    }

    /** Restrict local XML values on load/save and drafts before display. */
    public void apply(AntivirusSettings settings) {
        if (disabled || required()) settings.setEnabled(required());
        for (ScanAction action : mandatory) {
            if (!settings.isScanEnabled(action)) settings.setScanEnabled(action, true);
        }
        if (!allowedScanner(settings.getScanner())) settings.setScanner("auto");
        if (forceBlock) settings.setOnError("block");
        if (forceUpdate) settings.setAutoUpdate(true);
        if (batchManaged()) settings.setAbortBatch(batchAbort);
    }
}
