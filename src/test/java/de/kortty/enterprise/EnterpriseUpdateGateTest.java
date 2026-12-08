package de.kortty.enterprise;

import static org.testng.Assert.*;

import com.google.gson.Gson;
import com.sun.net.httpserver.HttpServer;

import org.testng.annotations.AfterMethod;
import org.testng.annotations.Test;

import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.atomic.*;

public class EnterpriseUpdateGateTest {
    private Path dir;

    @AfterMethod(alwaysRun = true)
    public void removeFixture() throws Exception {
        if (dir != null)
            try (var paths = Files.walk(dir)) {
                for (var path : paths.sorted(Comparator.reverseOrder()).toList())
                    Files.deleteIfExists(path);
            }
    }

    @Test
    public void absoluteDeadlineSurvivesDisconnectRestartAndRequiresAnInstalledVersion()
            throws Exception {
        dir = Files.createTempDirectory("kortty-update-test-");
        String token = "a".repeat(43), device = UUID.randomUUID().toString();
        String binding =
                HexFormat.of()
                        .formatHex(
                                MessageDigest.getInstance("SHA-256")
                                        .digest(token.getBytes(StandardCharsets.UTF_8)));
        var key = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var codec = new Gson();
        var rule =
                new AtomicReference<>(
                        new EnterpriseUpdateGate.Rule(
                                "999.2.0",
                                "https://updates.example.test/approved",
                                System.currentTimeMillis() + 3600000));
        var wrongNonce = new AtomicBoolean();
        server.createContext(
                "/client/v1/update",
                exchange -> {
                    try {
                        assertEquals(
                                "Bearer " + token,
                                exchange.getRequestHeaders().getFirst("Authorization"));
                        String nonce = exchange.getRequestURI().getQuery().substring(6);
                        var payload =
                                new EnterpriseUpdateGate.Payload(
                                        "kortty-client-update-v1",
                                        device,
                                        binding,
                                        wrongNonce.get() ? "other" : nonce,
                                        System.currentTimeMillis(),
                                        rule.get());
                        byte[] data = codec.toJson(payload).getBytes(StandardCharsets.UTF_8);
                        var sig = Signature.getInstance("Ed25519");
                        sig.initSign(key.getPrivate());
                        sig.update(data);
                        var b64 = Base64.getEncoder();
                        var proof =
                                new EnterpriseUpdateGate.Proof(
                                        b64.encodeToString(key.getPublic().getEncoded()),
                                        new ManagedProfiles.Envelope(
                                                b64.encodeToString(data),
                                                b64.encodeToString(sig.sign())));
                        var wire = codec.toJson(proof).getBytes(StandardCharsets.UTF_8);
                        exchange.sendResponseHeaders(200, wire.length);
                        exchange.getResponseBody().write(wire);
                    } catch (GeneralSecurityException ex) {
                        throw new AssertionError(ex);
                    } finally {
                        exchange.close();
                    }
                });
        server.start();
        var config = dir.resolve("client.properties");
        Files.writeString(
                config,
                "url=http://127.0.0.1:" + server.getAddress().getPort() + "\ntoken=" + token);
        var client = new EnterpriseClient(config);
        try {
            var gate = new EnterpriseUpdateGate(client, dir);
            gate.refresh();
            assertFalse(gate.blocked());
            assertEquals(rule.get(), gate.pending());
            assertFalse(
                    EnterpriseUpdateGate.blockedAt(
                            true, gate.pending(), rule.get().deadline() - 1));
            assertTrue(EnterpriseUpdateGate.blockedAt(true, gate.pending(), rule.get().deadline()));
            wrongNonce.set(true);
            gate.refresh();
            assertTrue(gate.blocked());
            wrongNonce.set(false);
            rule.set(
                    new EnterpriseUpdateGate.Rule(
                            "999.2.0",
                            "https://updates.example.test/approved",
                            System.currentTimeMillis() - 1000));
            gate.refresh();
            assertTrue(gate.blocked());
            assertFalse(EnterpriseUpdateGate.needs("999.2.10", rule.get()));
            assertTrue(EnterpriseUpdateGate.needs("999.2.0-rc.1", rule.get()));
        } finally {
            server.stop(0);
        }
        var offline = new EnterpriseUpdateGate(client, dir);
        offline.refresh();
        assertTrue(offline.blocked());
        assertEquals(rule.get(), offline.pending());
        var unset = new EnterpriseUpdateGate(client, dir.resolve("empty"));
        unset.refresh();
        assertTrue(unset.blocked());
    }
}
