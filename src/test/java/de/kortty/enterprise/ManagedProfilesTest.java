package de.kortty.enterprise;

import static org.testng.Assert.*;

import com.google.gson.Gson;

import de.kortty.model.JumpServer;
import de.kortty.model.ServerConnection;
import de.kortty.policy.*;

import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import java.nio.file.*;
import java.security.*;
import java.util.*;

public class ManagedProfilesTest {
    private static final String EMPTY = "[meta]\nschema-version=1\n[[rule]]\n";
    private static final String NONCE = "a-local-request-with-a-fresh-nonce";
    private static final Gson JSON = new Gson();
    private final Map<String, String> previous = new HashMap<>();
    private Path home;
    private KeyPair signer;
    private String device;

    @BeforeMethod
    public void setup() throws Exception {
        home = Files.createTempDirectory("kortty-policy-client-");
        signer = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        device = UUID.randomUUID().toString();
        Path trust = home.resolve("enterprise-trust.properties");
        Files.writeString(
                trust,
                "url=https://enterprise.example\ndevice="
                        + device
                        + "\npolicyKey="
                        + Base64.getEncoder().encodeToString(signer.getPublic().getEncoded()));
        for (var key :
                List.of("user.home", "kortty.enterprise.trust", PolicyLocator.OVERRIDE_PROPERTY))
            previous.put(key, System.getProperty(key));
        System.setProperty("user.home", home.toString());
        System.setProperty("kortty.enterprise.trust", trust.toString());
        Path local = home.resolve("local.toml");
        Files.writeString(local, EMPTY + "security.enforce-host-key-check = true\n");
        System.setProperty(PolicyLocator.OVERRIDE_PROPERTY, local.toString());
        PolicyManager.initialize();
    }

    @AfterMethod
    public void teardown() throws Exception {
        previous.forEach(
                (k, v) -> {
                    if (v == null) System.clearProperty(k);
                    else System.setProperty(k, v);
                });
        PolicyManager.initialize();
        if (home != null)
            try (var files = Files.walk(home)) {
                for (Path p : files.sorted(Comparator.reverseOrder()).toList())
                    Files.deleteIfExists(p);
            }
    }

    private ManagedProfiles.Envelope envelope(
            String live, String startup, String action, int hours, long issued, String boundDevice)
            throws Exception {
        var content =
                new ManagedProfiles.Content(
                        live,
                        startup,
                        List.of(new ManagedProfiles.Lease("support", 3, hours, action)));
        var payload =
                new ManagedProfiles.Payload(
                        1, boundDevice, NONCE, issued, "ab".repeat(32), content);
        byte[] bytes = JSON.toJson(payload).getBytes(java.nio.charset.StandardCharsets.UTF_8);
        var sig = Signature.getInstance("Ed25519");
        sig.initSign(signer.getPrivate());
        sig.update(bytes);
        return new ManagedProfiles.Envelope(
                Base64.getEncoder().encodeToString(bytes),
                Base64.getEncoder().encodeToString(sig.sign()));
    }

    static ServerConnection connection(String host) {
        var c = new ServerConnection();
        c.setHost(host);
        c.setPort(22);
        return c;
    }

    @Test
    public void signedRulesReachAllGatesAndLocalFloorSurvivesRestart() throws Exception {
        assertFalse(ServerAccessPolicy.isAllowed(connection("allowed.example")));
        String live =
                EMPTY
                        + "features.file-transfer = \"deny\"\n"
                        + "[rule.servers]\n"
                        + "mode=\"allow\"\n"
                        + "hosts=[\"allowed.example:22\"]\n";
        String startup = EMPTY + "security.enforce-host-key-check = false\n";
        var signed = envelope(live, startup, "keep", 24, System.currentTimeMillis(), device);
        ManagedProfiles.accept(signed, NONCE);
        assertTrue(ServerAccessPolicy.isAllowed(connection("allowed.example")));
        assertFalse(ServerAccessPolicy.isAllowed(connection("unknown.example")));
        var via = connection("allowed.example");
        var jump = new JumpServer("jump.example", 22, "demo");
        jump.setEnabled(true);
        via.setJumpServer(jump);
        assertTrue(
                ServerAccessPolicy.firstBlockedTarget(via).orElseThrow().contains("jump.example"));
        assertFalse(PolicyManager.effective().fileTransferAllowed());
        assertTrue(PolicyManager.effective().enforceHostKeyCheck());
        assertEquals(ManagedProfiles.status(), "restart");
        PolicyManager.initialize();
        assertEquals(ManagedProfiles.status(), "applied");
        assertFalse(PolicyManager.effective().fileTransferAllowed());
        assertThrows(java.io.IOException.class, () -> ManagedProfiles.accept(signed, "old-nonce"));
        assertThrows(
                java.io.IOException.class,
                () ->
                        ManagedProfiles.accept(
                                envelope(
                                        live,
                                        startup,
                                        "keep",
                                        24,
                                        System.currentTimeMillis(),
                                        UUID.randomUUID().toString()),
                                NONCE));
        assertThrows(
                java.io.IOException.class,
                () ->
                        ManagedProfiles.accept(
                                new ManagedProfiles.Envelope(
                                        signed.data(),
                                        Base64.getEncoder().encodeToString(new byte[64])),
                                NONCE));
        assertFalse(ServerAccessPolicy.isAllowed(connection("unknown.example")));
        Path cache = home.resolve(".kortty/enterprise/policy-" + device + ".json");
        Files.writeString(cache, "{}");
        PolicyManager.initialize();
        assertFalse(ServerAccessPolicy.isAllowed(connection("allowed.example")));
    }

    @Test
    public void eachExpiredProfileSelectsItsOwnOfflineActionEvenAfterRestart() throws Exception {
        long old = System.currentTimeMillis() - 7_200_000;
        ManagedProfiles.accept(envelope(EMPTY, EMPTY, "keep", 1, old, device), NONCE);
        assertTrue(ServerAccessPolicy.isAllowed(connection("allowed.example")));
        assertEquals(ManagedProfiles.status(), "overdue");
        ManagedProfiles.accept(envelope(EMPTY, EMPTY, "block", 1, old + 1, device), NONCE);
        PolicyManager.initialize();
        assertFalse(ServerAccessPolicy.isAllowed(connection("allowed.example")));
        ManagedProfiles.accept(
                envelope(EMPTY, EMPTY, "block", 1, System.currentTimeMillis(), device), NONCE);
        assertTrue(ServerAccessPolicy.isAllowed(connection("allowed.example")));
    }
}
