package de.kortty.core;

import org.apache.sshd.common.util.buffer.ByteArrayBuffer;
import org.testng.annotations.Test;
import java.security.KeyPairGenerator;
import static org.testng.Assert.expectThrows;

class SystemSshAgentTest {
    /** Run against an explicitly provisioned test SSH server and an already loaded local agent. */
    @Test(timeOut = 60_000)
    void authenticatesTerminalWorkerAndSftpUsingRealAgent() throws Exception {
        String port = System.getenv("KORTTY_AGENT_TEST_PORT");
        String knownHosts = System.getenv("KORTTY_AGENT_TEST_KNOWN_HOSTS");
        String kind = System.getenv("KORTTY_AGENT_TEST_KIND");
        if (port == null || knownHosts == null || kind == null) throw new org.testng.SkipException("No disposable real-agent fixture configured");
        var dir = java.nio.file.Files.createTempDirectory("kortty-agent-it");
        var trust = TemporaryKeyTestFixtures.acceptingTrustManager(dir.resolve("hostkeys.properties"));
        var hostKeys = OpenSshKnownHostsParser.read(java.nio.file.Path.of(knownHosts));
        trust.importKnownHosts(hostKeys, false);
        String username = System.getenv().getOrDefault("KORTTY_AGENT_TEST_USER", "root");
        var connection = new de.kortty.model.ServerConnection("test agent", "127.0.0.1", Integer.parseInt(port), username);
        connection.setPrivateKeyPath(kind);
        connection.setAuthMethod(de.kortty.model.AuthMethod.PUBLIC_KEY);
        var terminal = new SshTtyConnector(connection, null, trust);
        terminal.setIsolationRequest(new de.kortty.isolation.IsolationRequest(de.kortty.isolation.IsolationLevel.PROCESS, null));
        var sftp = new SFTPSession(connection, null, trust);
        try {
            org.testng.Assert.assertTrue(terminal.connect());
            org.testng.Assert.assertEquals(terminal.isolationReport().state(), de.kortty.isolation.IsolationState.PROCESS);
            org.testng.Assert.assertEquals(terminal.getSession().executeRemoteCommand("printf worker-agent-ok"), "worker-agent-ok");
            sftp.connect();
            org.testng.Assert.assertTrue(sftp.listFiles("/").stream().anyMatch(entry -> "etc".equals(entry.getFilename())));
            var known = hostKeys.entries().getFirst();
            var publicKey = org.apache.sshd.common.config.keys.PublicKeyEntry.parsePublicKeyEntry(known.publicKeyLine())
                .resolvePublicKey(null, java.util.Map.of(), org.apache.sshd.common.config.keys.PublicKeyEntryResolver.FAILING);
            var pin = new de.kortty.jobscheduler.PinnedHostKey();
            pin.setConnectionId(connection.getId()); pin.setHost(connection.getHost()); pin.setPort(connection.getPort());
            pin.setPublicKeyLine(known.publicKeyLine()); pin.setAlgorithm(publicKey.getAlgorithm());
            pin.setFingerprintSha256(de.kortty.jobscheduler.JobSchedulerRemoteSession.fingerprintSha256(publicKey));
            try (var scheduler = new de.kortty.jobscheduler.JobSchedulerRemoteSession(null, connection, pin, null)) {
                scheduler.connect();
                org.testng.Assert.assertEquals(scheduler.execute("printf scheduler-agent-ok").stdout(), "scheduler-agent-ok");
            }
        } finally {
            sftp.close(); terminal.close();
            java.nio.file.Files.deleteIfExists(dir.resolve("hostkeys.properties"));
            java.nio.file.Files.deleteIfExists(dir.resolve("hostkeys.properties.lock"));
            java.nio.file.Files.deleteIfExists(dir);
        }
    }

    @Test
    void pageantExternalSshConfigAcceptsOnlyLocalNamedPipe() throws Exception {
        var cfg = java.nio.file.Files.createTempFile("pageant-test", ".conf");
        try {
            String pipe = "//./pipe/pageant.test." + "a".repeat(64);
            java.nio.file.Files.writeString(cfg, "IdentityAgent \"" + pipe + "\"\n");
            org.testng.Assert.assertEquals(SystemSshAgent.pageantIdentityAgent(cfg), pipe);
            java.nio.file.Files.writeString(cfg, "IdentityAgent //remote/pipe/pageant.test." + "a".repeat(64));
            expectThrows(java.io.IOException.class, () -> SystemSshAgent.pageantIdentityAgent(cfg));
        } finally { java.nio.file.Files.deleteIfExists(cfg); }
    }

    @Test
    void sandboxedSigningPermitsOnlyMatchingPublicKeyUserAuthentication() throws Exception {
        var key = KeyPairGenerator.getInstance("RSA").generateKeyPair().getPublic();
        var packet = new ByteArrayBuffer();
        packet.putBytes(new byte[32]);
        packet.putByte((byte) 50);
        packet.putString("operator");
        packet.putString("ssh-connection");
        packet.putString("publickey");
        packet.putBoolean(true);
        packet.putString("rsa-sha2-256");
        packet.putPublicKey(key);
        byte[] data = packet.getCompactData();
        SystemSshAgent.validateUserAuth(data, "operator", key, "rsa-sha2-256", null);
        expectThrows(java.io.IOException.class, () -> SystemSshAgent.validateUserAuth(data, "other", key, "rsa-sha2-256", null));
        expectThrows(java.io.IOException.class, () -> SystemSshAgent.validateUserAuth(data, "operator", key, "ssh-rsa", null));
        expectThrows(java.io.IOException.class, () -> SystemSshAgent.validateUserAuth(new byte[]{1, 2, 3}, "operator", key, "rsa-sha2-256", null));
        var host = KeyPairGenerator.getInstance("RSA").generateKeyPair().getPublic();
        var bound = new ByteArrayBuffer();
        bound.putBytes(new byte[32]); bound.putByte((byte) 50); bound.putString("operator"); bound.putString("ssh-connection");
        bound.putString("publickey-hostbound-v00@openssh.com"); bound.putBoolean(true); bound.putString("rsa-sha2-256");
        bound.putPublicKey(key); bound.putPublicKey(host);
        SystemSshAgent.validateUserAuth(bound.getCompactData(), "operator", key, "rsa-sha2-256", host);
        expectThrows(java.io.IOException.class, () -> SystemSshAgent.validateUserAuth(bound.getCompactData(), "operator", key, "rsa-sha2-256", key));
    }
}
