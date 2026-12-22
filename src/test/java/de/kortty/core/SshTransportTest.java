package de.kortty.core;

import org.apache.sshd.client.SshClient;
import org.apache.sshd.common.io.nio2.Nio2ServiceFactoryFactory;
import org.apache.sshd.common.util.OsUtils;
import org.apache.sshd.core.CoreModuleProperties;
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
    void boundsPerClientSelectorsOnlyOnMinaAndHonorsExplicitWorkerCount() throws Exception {
        String key = "org.apache.sshd.config." + CoreModuleProperties.NIO_WORKERS.getName();
        String previous = System.clearProperty(key);
        try {
            try (var client = SshTransport.newClient()) {
                int expected = OsUtils.isWin32() ? 2 : CoreModuleProperties.NIO_WORKERS.getRequiredDefault();
                assertThat(CoreModuleProperties.NIO_WORKERS.getRequired(client)).isEqualTo(expected);
            }
            System.setProperty(key, "5");
            try (var client = SshTransport.newClient()) {
                assertThat(CoreModuleProperties.NIO_WORKERS.getRequired(client)).isEqualTo(5);
            }
        } finally {
            if (previous == null) System.clearProperty(key);
            else System.setProperty(key, previous);
        }
    }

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
