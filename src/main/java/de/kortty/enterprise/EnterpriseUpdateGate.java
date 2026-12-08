package de.kortty.enterprise;

import com.google.gson.Gson;

import de.kortty.KorTTYApplication;
import de.kortty.update.UpdateVersion;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.security.spec.X509EncodedKeySpec;
import java.util.*;

/**
 * Admission policy checked before runtime services start, including previously issued offline
 * deadlines.
 */
public final class EnterpriseUpdateGate {
    public record Rule(String minimum, String downloadUrl, long deadline) {}

    record Payload(
            String purpose, String device, String binding, String nonce, long issued, Rule rule) {}

    record Proof(String key, ManagedProfiles.Envelope envelope) {}

    private static final Gson JSON = new Gson();
    private final EnterpriseClient client;
    private final Path directory;

    public EnterpriseUpdateGate() {
        this(new EnterpriseClient(), KorTTYApplication.getConfigDirectory().resolve("enterprise"));
    }

    EnterpriseUpdateGate(EnterpriseClient client, Path directory) {
        this.client = client;
        this.directory = directory;
    }

    private volatile Payload latest;
    private volatile boolean verified;
    private volatile long clockAt, monotonicAt;

    private static String binding(String token) throws GeneralSecurityException {
        return HexFormat.of()
                .formatHex(
                        MessageDigest.getInstance("SHA-256")
                                .digest(token.getBytes(StandardCharsets.UTF_8)));
    }

    static Payload verify(Proof proof, String token, String nonce, long latestIssued, long now)
            throws GeneralSecurityException {
        if (proof == null
                || proof.key() == null
                || proof.envelope() == null
                || proof.envelope().data() == null
                || proof.envelope().data().length() > 12000) throw new SignatureException();
        var key =
                KeyFactory.getInstance("Ed25519")
                        .generatePublic(
                                new X509EncodedKeySpec(Base64.getDecoder().decode(proof.key())));
        byte[] bytes = Base64.getDecoder().decode(proof.envelope().data());
        Signature sig = Signature.getInstance("Ed25519");
        sig.initVerify(key);
        sig.update(bytes);
        if (!sig.verify(Base64.getDecoder().decode(proof.envelope().signature())))
            throw new SignatureException();
        Payload p = JSON.fromJson(new String(bytes, StandardCharsets.UTF_8), Payload.class);
        if (p == null
                || !"kortty-client-update-v1".equals(p.purpose())
                || p.device() == null
                || !ManagedProfiles.trustsUpdate(key, p.device())
                || !binding(token).equals(p.binding())
                || nonce != null && !nonce.equals(p.nonce())
                || p.issued() < Math.max(1, latestIssued)
                || p.issued() > now + 300000) throw new SignatureException();
        if (p.rule() != null) {
            Rule rule = p.rule();
            URI url = URI.create(rule.downloadUrl());
            if (UpdateVersion.parse(rule.minimum()).isEmpty()
                    || rule.deadline() <= 0
                    || !"https".equalsIgnoreCase(url.getScheme())
                    || url.getHost() == null
                    || url.getUserInfo() != null) throw new SignatureException();
        }
        return p;
    }

    private void use(Payload payload) {
        clockAt = Math.max(payload.issued(), System.currentTimeMillis());
        monotonicAt = System.nanoTime();
        latest = payload;
        verified = true;
    }

    public void refresh() {
        Path cache = null;
        try {
            var access = client.access();
            cache =
                    directory.resolve(
                            "update-"
                                    + binding(access.server().toString() + access.token())
                                    + ".json");
            var prior = latest;
            if (prior == null && Files.isRegularFile(cache) && Files.size(cache) <= 18000) {
                try {
                    use(
                            verify(
                                    JSON.fromJson(Files.readString(cache), Proof.class),
                                    access.token(),
                                    null,
                                    0,
                                    System.currentTimeMillis()));
                } catch (Exception invalidCache) {
                    verified = false;
                }
            }
            String nonce = UUID.randomUUID().toString();
            var proof = client.update(access, nonce);
            var current =
                    verify(
                            proof,
                            access.token(),
                            nonce,
                            latest == null ? 0 : latest.issued(),
                            System.currentTimeMillis());
            // A new deadline may only open the workspace once it is durable for offline restarts.
            try {
                Files.createDirectories(cache.getParent());
                Path temp = Files.createTempFile(cache.getParent(), "update-", ".tmp");
                try {
                    Files.writeString(temp, JSON.toJson(proof));
                    Files.move(
                            temp,
                            cache,
                            StandardCopyOption.ATOMIC_MOVE,
                            StandardCopyOption.REPLACE_EXISTING);
                } finally {
                    Files.deleteIfExists(temp);
                }
            } catch (IOException storageFailure) {
                latest = current;
                verified = false;
                Files.deleteIfExists(cache);
                return;
            }
            use(current);
        } catch (AccessDeniedException | GeneralSecurityException | RuntimeException invalid) {
            verified = false;
            if (cache != null)
                try {
                    Files.deleteIfExists(cache);
                } catch (IOException ignored) {
                }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException offline) {
            /* The last verified absolute deadline also applies offline. */
        }
    }

    static boolean needs(String installed, Rule rule) {
        if (rule == null) return false;
        var target = UpdateVersion.parse(rule.minimum()).orElseThrow();
        return UpdateVersion.parse(installed).map(v -> v.compareTo(target) < 0).orElse(true);
    }

    public Rule pending() {
        var value = latest;
        return value != null && needs(KorTTYApplication.getAppVersion(), value.rule())
                ? value.rule()
                : null;
    }

    static boolean blockedAt(boolean verified, Rule pending, long now) {
        return !verified || pending != null && now >= pending.deadline();
    }

    public boolean blocked() {
        long now =
                Math.max(
                        System.currentTimeMillis(),
                        clockAt
                                + java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(
                                        System.nanoTime() - monotonicAt));
        return blockedAt(verified, pending(), now);
    }
}
