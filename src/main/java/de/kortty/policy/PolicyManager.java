package de.kortty.policy;

import de.kortty.enterprise.ManagedProfiles;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Loads the enterprise policy once at startup and holds the {@link EffectivePolicy} for the
 * current OS identity. Constructed by {@code KorTTYApplication.init()} <b>before</b> the settings
 * managers so the {@link PolicyClamp} is in place for the very first settings load. The local
 * installation file is read at startup. Verified server profiles can further restrict it at runtime.
 */
public final class PolicyManager {

    private static final Logger logger = LoggerFactory.getLogger(PolicyManager.class);

    private static volatile PolicyManager instance;

    private final EffectivePolicy effective;
    private volatile ManagedView managed;
    private record ManagedView(EffectivePolicy current, EffectivePolicy expired, long blockAt) {}
    private final PolicyLoadResult loadResult;

    private PolicyManager(EffectivePolicy effective, PolicyLoadResult loadResult) {
        this.effective = effective;
        this.loadResult = loadResult;
    }

    /** Locates, loads and resolves the policy for the current OS user; installs the singleton. */
    public static synchronized PolicyManager initialize() {
        Optional<Path> located = PolicyLocator.locate();
        PolicyManager manager;
        if (located.isEmpty()) {
            manager = new PolicyManager(EffectivePolicy.unrestricted(), null);
        } else {
            Path path = located.get();
            if (PolicyLocator.isWritableByCurrentUser(path)) {
                logger.warn("Policy file {} is writable by the current user — the admin-only "
                    + "security model relies on restrictive install-directory permissions", path);
            }
            PolicyLoadResult result = PolicyLoader.load(path);
            result.warnings().forEach(warning -> logger.warn("Policy: {}", warning));
            if (result.isValid()) {
                PolicyIdentity identity = new OsUserIdentity();
                // resolve() consults identity.osGroups() only for rules that reference a group the
                // user is not a TOML member of; that first read spawns one short, time-boxed
                // subprocess (see OsUserIdentity). Policies without group rules incur no such cost.
                EffectivePolicy resolved = EffectivePolicy.resolve(result.file(), identity);
                logger.info("Enterprise policy active from {} (organization: {}, user: {})",
                    path, resolved.organization().orElse("-"), identity.userName());
                manager = new PolicyManager(resolved, result);
            } else {
                result.errors().forEach(error -> logger.error("Policy: {}", error));
                logger.error("Policy file {} is invalid — applying fail-safe lockdown", path);
                manager = new PolicyManager(EffectivePolicy.lockdown(), result);
            }
        }
        instance = manager;
        ManagedProfiles.initialize(manager);
        return manager;
    }

    /**
     * The effective policy. Falls back to {@link EffectivePolicy#unrestricted()} when the app (or a
     * unit test) never initialized a policy — same trick as
     * {@code HostKeyCheckPolicy.resolveFromSettings}, so feature gates can call this from anywhere.
     */
    public static EffectivePolicy effective() {
        PolicyManager manager = instance;
        return manager != null ? manager.getEffective() : EffectivePolicy.unrestricted();
    }

    /** The load result of the active policy file, or empty when none is installed. */
    public Optional<PolicyLoadResult> loadResult() {
        return Optional.ofNullable(loadResult);
    }

    /** State of the local installation policy at startup, as reported at a device contact. */
    public static String installationPolicyStatus() {
        PolicyManager manager = instance;
        if (manager == null) return "";
        if (manager.loadResult == null) return "none";
        return manager.hasLoadFailure() ? "error" : "active";
    }

    /** True when a policy file exists but was rejected (lockdown is active). */
    public boolean hasLoadFailure() {
        return loadResult != null && !loadResult.isValid();
    }

    public EffectivePolicy getEffective() {
        var view = managed;
        if (view == null) return effective;
        return System.currentTimeMillis() >= view.blockAt() ? view.expired() : view.current();
    }

    public void awaitManagedProfile() {
        managed = new ManagedView(EffectivePolicy.lockdown(), EffectivePolicy.lockdown(), Long.MAX_VALUE);
    }

    /** A signed heartbeat with identical rules renews the previously computed policies. */
    public void renewManagedDeadline(long blockAt) {
        var view = managed;
        managed = new ManagedView(view.current(), view.expired(), blockAt);
    }

    public void applyManaged(List<PolicyRule> rules, long blockAt) {
        if (hasLoadFailure()) {
            awaitManagedProfile();
            return;
        }
        var local = loadResult == null ? null : loadResult.file();
        var identity = new OsUserIdentity();
        var current = EffectivePolicy.resolve(local, identity, rules);
        EffectivePolicy expired = current;
        if (blockAt != Long.MAX_VALUE) {
            var guarded = new ArrayList<>(rules);
            // An empty internal allow-list is the unconditional offline connection gate.
            var blockConnections = new ServerRestriction(ServerRestriction.Mode.ALLOW, List.of());
            guarded.add(new PolicyRule.Builder().servers(blockConnections).build());
            expired = EffectivePolicy.resolve(local, identity, guarded);
        }
        managed = new ManagedView(current, expired, blockAt);
    }

    /** Test hook: clears the singleton so later tests see the unrestricted fallback. */
    static synchronized void resetForTests() {
        instance = null;
    }
}
