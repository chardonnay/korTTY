package de.kortty.enterprise;

import com.google.gson.Gson;

import de.kortty.KorTTYApplication;
import de.kortty.policy.*;

import java.io.IOException;
import java.net.URI;
import java.nio.file.*;
import java.security.*;
import java.security.spec.X509EncodedKeySpec;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** Verified per-device rules, loaded before settings and checked on each enterprise heartbeat. */
public final class ManagedProfiles {
    public record Envelope(String data, String signature) {}

    public record Report(String revision, String status, String reason) {}

    record Lease(String id, long revision, int hours, String offline) {}

    record Content(String live, String startup, List<Lease> profiles) {}

    record Payload(
            int schema,
            String device,
            String nonce,
            long issued,
            String revision,
            Content content) {}

    private static final Gson JSON = new Gson();
    private static final String EMPTY = "[meta]\nschema-version = 1\n[[rule]]\n";
    private static ManagedProfiles instance;
    private final PolicyManager manager;
    private PublicKey key;
    private URI server;
    private String device;
    private Path cache;
    private Payload last;
    private String bootRules = EMPTY;
    private long overdue = Long.MAX_VALUE;
    private Report report = new Report("", "received", "");

    private ManagedProfiles(PolicyManager manager) {
        this.manager = manager;
    }

    public static synchronized void initialize(PolicyManager manager) {
        var trust = PolicyLocator.managedTrust();
        instance = null;
        if (trust.isEmpty()) return;
        manager.awaitManagedProfile();
        var managed = new ManagedProfiles(manager);
        instance = managed;
        try {
            Path path = trust.get();
            if (System.getProperty("jpackage.app-path") != null
                    && PolicyLocator.isWritableByCurrentUser(path))
                throw new IOException("Administrator-owned enterprise trust required");
            var p = new Properties();
            try (var in = Files.newBufferedReader(path)) {
                p.load(in);
            }
            managed.server = URI.create(p.getProperty("url"));
            managed.device = UUID.fromString(p.getProperty("device")).toString();
            managed.key =
                    KeyFactory.getInstance("Ed25519")
                            .generatePublic(
                                    new X509EncodedKeySpec(
                                            Base64.getDecoder()
                                                    .decode(p.getProperty("policyKey"))));
            managed.cache =
                    KorTTYApplication.getConfigDirectory()
                            .resolve("enterprise")
                            .resolve("policy-" + managed.device + ".json");
            if (Files.exists(managed.cache)) {
                if (Files.size(managed.cache) > 4_000_000)
                    throw new IOException("Policy cache size");
                var payload =
                        managed.verify(
                                JSON.fromJson(Files.readString(managed.cache), Envelope.class),
                                null);
                managed.bootRules = payload.content.startup;
                managed.install(payload, false);
            }
        } catch (Exception ex) {
            managed.fail("trust-or-cache");
        }
    }

    public static synchronized boolean configured() {
        return instance != null;
    }

    public static synchronized String status() {
        if (instance == null) return "";
        if ("error".equals(instance.report.status)) return "error";
        if (System.currentTimeMillis() >= instance.overdue) return "overdue";
        return instance.report.status;
    }

    static synchronized boolean trustsUpdate(PublicKey signer,String device) {
        return instance==null || signer.equals(instance.key) && device.equals(instance.device);
    }

    static synchronized void checkOrigin(URI uri) throws IOException {
        if (instance != null && !uri.equals(instance.server))
            throw new IOException("Enterprise trust origin mismatch");
    }

    static synchronized void request(Map<String, Object> contact, String nonce) {
        if (instance != null) {
            contact.put("schema", 1);
            contact.put("nonce", nonce);
            contact.put("policyReport", instance.report);
        }
    }

    static void accept(Envelope envelope, String nonce) throws IOException {
        accept(envelope, nonce, unused -> {});
    }

    static synchronized void accept(
            Envelope envelope, String nonce, java.util.function.Consumer<String> received)
            throws IOException {
        var managed = instance;
        if (managed == null) return;
        try {
            Payload payload = managed.verify(envelope, nonce);
            // Parse both rule blocks before replacing the last usable, signed cache.
            if (managed.last == null || !managed.last.content.equals(payload.content)) {
                rules(payload.content.live);
                rules(payload.content.startup);
            }
            Files.createDirectories(managed.cache.getParent());
            var temp = Files.createTempFile(managed.cache.getParent(), "policy-", ".part");
            try {
                Files.writeString(temp, JSON.toJson(envelope));
                Files.move(
                        temp,
                        managed.cache,
                        StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temp);
            }
            if (managed.last == null || !payload.revision.equals(managed.last.revision)) {
                managed.report = new Report(payload.revision, "received", "");
                received.accept(payload.revision);
            }
            managed.install(payload, true);
        } catch (Exception ex) {
            managed.fail(
                    ex instanceof SignatureException
                            ? "signature"
                            : ex instanceof GeneralSecurityException
                                    ? "device-or-freshness"
                                    : ex instanceof IOException
                                            ? "local-storage"
                                            : "invalid-rules");
            throw new IOException("Managed profile verification or storage failed", ex);
        }
    }

    static synchronized void denied() throws IOException {
        if (instance == null) return;
        instance.manager.awaitManagedProfile();
        instance.last = null;
        instance.fail("device-access-revoked");
        if (instance.cache != null) Files.deleteIfExists(instance.cache);
    }

    public static synchronized void connectionFailed() {
        if (instance != null && instance.last != null) {
            Report previous = instance.report;
            instance.install(instance.last, false);
            if ("error".equals(previous.status)) instance.report = previous;
        }
    }

    private void fail(String reason) {
        report = new Report("", "error", reason);
    }

    private Payload verify(Envelope envelope, String nonce) throws Exception {
        if (key == null
                || envelope == null
                || envelope.data == null
                || envelope.data.length() > 4_000_000)
            throw new GeneralSecurityException("Missing signed profile");
        byte[] bytes = Base64.getDecoder().decode(envelope.data);
        var verifier = Signature.getInstance("Ed25519");
        verifier.initVerify(key);
        verifier.update(bytes);
        if (!verifier.verify(Base64.getDecoder().decode(envelope.signature)))
            throw new SignatureException();
        var p =
                JSON.fromJson(
                        new String(bytes, java.nio.charset.StandardCharsets.UTF_8), Payload.class);
        if (p == null
                || p.schema != 1
                || !device.equals(p.device)
                || p.content == null
                || p.content.profiles == null
                || p.issued <= 0
                || p.issued > System.currentTimeMillis() + 300_000
                || p.revision == null
                || !p.revision.matches("[0-9a-f]{64}")
                || nonce != null && !nonce.equals(p.nonce)
                || last != null && p.issued < last.issued)
            throw new GeneralSecurityException("Profile identity or freshness");
        for (var lease : p.content.profiles)
            if (lease.hours < 0 || !Set.of("keep", "block").contains(lease.offline))
                throw new GeneralSecurityException("Invalid offline policy");
        return p;
    }

    private static List<PolicyRule> rules(String text) {
        if (text == null) throw new IllegalArgumentException("Missing rules");
        var loaded = PolicyLoader.loadManaged(text);
        if (!loaded.isValid() || !loaded.warnings().isEmpty())
            throw new IllegalArgumentException("Unsupported managed rule");
        return loaded.file().rules();
    }

    private void install(Payload p, boolean online) {
        long blockAt = Long.MAX_VALUE, warnAt = Long.MAX_VALUE;
        for (var lease : p.content.profiles) {
            long validity = TimeUnit.HOURS.toMillis(lease.hours);
            if (validity == 0 && online)
                validity = 35_000; // one normal polling interval plus transport time
            long end = p.issued + validity;
            warnAt = Math.min(warnAt, end);
            if (lease.offline.equals("block")) blockAt = Math.min(blockAt, end);
        }
        boolean restart = !p.content.startup.equals(bootRules);
        if (last != null && last.content.equals(p.content)) {
            manager.renewManagedDeadline(blockAt);
        } else {
            var effective = new ArrayList<>(rules(p.content.live));
            effective.addAll(rules(p.content.startup));
            if (restart) effective.addAll(rules(bootRules));
            manager.applyManaged(effective, blockAt);
        }
        overdue = warnAt;
        last = p;
        report =
                manager.hasLoadFailure()
                        ? new Report(p.revision, "error", "local-installation-policy")
                        : new Report(p.revision, restart ? "restart" : "applied", "");
    }
}
