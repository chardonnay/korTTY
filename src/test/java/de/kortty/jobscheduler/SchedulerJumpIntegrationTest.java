package de.kortty.jobscheduler;

import de.kortty.core.SshHostKeyTrustManager;
import de.kortty.model.JumpServer;
import de.kortty.model.ServerConnection;
import de.kortty.security.EncryptionService;
import org.apache.sshd.server.SshServer;
import org.apache.sshd.server.forward.AcceptAllForwardingFilter;
import org.apache.sshd.server.keyprovider.SimpleGeneratorHostKeyProvider;
import org.testng.annotations.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static com.google.common.truth.Truth.assertThat;

class SchedulerJumpIntegrationTest {
    private static SshServer server(Path key, Set<String> passwords) throws Exception {
        SshServer server = SshServer.setUpDefaultServer();
        server.setHost("127.0.0.1");
        server.setPort(0);
        server.setKeyPairProvider(new SimpleGeneratorHostKeyProvider(key));
        server.setForwardingFilter(AcceptAllForwardingFilter.INSTANCE);
        server.setPasswordAuthenticator((user, password, session) -> {
            passwords.add(password);
            return true;
        });
        server.start();
        return server;
    }

    @Test
    void schedulerProbeAndAuthenticationUseTheBastionAndSeparateCredentials() throws Exception {
        Path dir = Files.createTempDirectory("kortty-scheduler-hop");
        Set<String> bastionPasswords = ConcurrentHashMap.newKeySet();
        Set<String> targetPasswords = ConcurrentHashMap.newKeySet();
        Set<String> secondPasswords = ConcurrentHashMap.newKeySet();
        try (SshServer bastion = server(dir.resolve("bastion.ser"), bastionPasswords);
             SshServer second = server(dir.resolve("second.ser"), secondPasswords);
             SshServer target = server(dir.resolve("target.ser"), targetPasswords)) {
            char[] master = "test-master".toCharArray();
            EncryptionService encryption = new EncryptionService();
            ServerConnection connection = new ServerConnection("target", "127.0.0.1", target.getPort(), "target");
            connection.setEncryptedPassword(encryption.encryptPassword("target-secret", master));
            JumpServer jump = new JumpServer("127.0.0.1", bastion.getPort(), "jump");
            jump.setEnabled(true);
            jump.setEncryptedPassword(encryption.encryptPassword("bastion-secret", master));
            JumpServer next = new JumpServer("127.0.0.1", second.getPort(), "second");
            next.setEncryptedPassword(encryption.encryptPassword("second-secret", master));
            jump.setAdditionalHops(java.util.List.of(next));
            connection.setJumpServer(jump);
            SshHostKeyTrustManager trust = new SshHostKeyTrustManager(dir.resolve("known.properties"),
                new SshHostKeyTrustManager.HostKeyPrompt() {
                    @Override public boolean confirmFirstUse(SshHostKeyTrustManager.HostKeyDetails key) { return true; }
                    @Override public void warnMismatch(SshHostKeyTrustManager.HostKeyMismatch mismatch) {}
                    @Override public void warnVerificationFailure(SshHostKeyTrustManager.HostKeyVerificationFailure failure) {}
                });
            PinnedHostKey pin = JobSchedulerRemoteSession.probeHostKey(connection, master, false, trust);
            assertThat(pin.getHost()).isEqualTo(connection.getHost());
            assertThat(pin.getPort()).isEqualTo(target.getPort());
            try (var remote = new JobSchedulerRemoteSession(null, connection, pin, master, false, trust)) {
                remote.connect();
                assertThat(remote.isConnected()).isTrue();
                var endpoint = remote.externalSshEndpoint();
                assertThat(endpoint.getPort()).isNotEqualTo(target.getPort());
                assertThat(endpoint.getHost()).isEqualTo("127.0.0.1");
                assertThat(connection.getJumpServer()).isSameInstanceAs(jump);
            }
            assertThat(bastionPasswords).containsExactly("bastion-secret");
            assertThat(targetPasswords).containsExactly("target-secret");
            assertThat(secondPasswords).containsExactly("second-secret");
        } finally {
            try (var files = Files.walk(dir)) {
                for (Path path : files.sorted(java.util.Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
        }
    }
}
