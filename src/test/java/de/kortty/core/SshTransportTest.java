package de.kortty.core;

import org.apache.sshd.client.SshClient;
import org.apache.sshd.common.io.nio2.Nio2ServiceFactoryFactory;
import org.apache.sshd.common.util.OsUtils;
import org.apache.sshd.mina.MinaServiceFactoryFactory;
import org.apache.sshd.server.SshServer;
import org.apache.sshd.server.keyprovider.SimpleGeneratorHostKeyProvider;
import org.testng.annotations.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static com.google.common.truth.Truth.assertThat;

class SshTransportTest {
    @Test
    void selectsTheTransportExplicitlyForClientsAndServers() {
        assertThat(SshTransport.factory(true)).isInstanceOf(MinaServiceFactoryFactory.class);
        assertThat(SshTransport.factory(false)).isInstanceOf(Nio2ServiceFactoryFactory.class);
        Class<?> expected = OsUtils.isWin32() ? MinaServiceFactoryFactory.class : Nio2ServiceFactoryFactory.class;
        assertThat(SshTransport.newClient().getIoServiceFactoryFactory().getClass()).isEqualTo(expected);
        assertThat(SshTransport.newServer().getIoServiceFactoryFactory().getClass()).isEqualTo(expected);
    }

    @Test(timeOut = 60_000)
    void parallelSessionShutdownDoesNotThrowOnAnIoThread() throws Exception {
        Queue<Throwable> uncaught = new ConcurrentLinkedQueue<>();
        Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            uncaught.add(error);
            if (previous != null) previous.uncaughtException(thread, error);
        });
        SshServer server = SshTransport.newServer();
        server.setHost("127.0.0.1");
        server.setPort(0);
        server.setKeyPairProvider(new SimpleGeneratorHostKeyProvider());
        server.setPasswordAuthenticator((username, password, session) -> "test-password".equals(password));
        try {
            server.start();
            try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
                for (int wave = 0; wave < 3; wave++) {
                    List<Future<?>> shutdowns = new ArrayList<>();
                    for (int i = 0; i < 4; i++) {
                        shutdowns.add(executor.submit(() -> {
                            connectAndClose(server.getPort());
                            return null;
                        }));
                    }
                    for (Future<?> shutdown : shutdowns) shutdown.get();
                }
            }
        } finally {
            try {
                server.stop(true);
                // Allow asynchronous completion handlers to run after the socket has closed.
                Thread.sleep(500);
            } finally {
                Thread.setDefaultUncaughtExceptionHandler(previous);
            }
        }
        assertThat(uncaught).isEmpty();
    }

    private static void connectAndClose(int port) throws Exception {
        SshClient client = SshTransport.newClient();
        client.setServerKeyVerifier((session, address, key) -> true);
        client.setKeyIdentityProvider(null);
        client.start();
        try {
            var session = client.connect("tester", "127.0.0.1", port).verify(Duration.ofSeconds(10)).getSession();
            session.addPasswordIdentity("test-password");
            session.auth().verify(Duration.ofSeconds(10));
            assertThat(session.isAuthenticated()).isTrue();
            // An authenticated idle connection is waiting on a socket read when it is closed.
            session.close();
        } finally {
            client.stop();
        }
    }
}
