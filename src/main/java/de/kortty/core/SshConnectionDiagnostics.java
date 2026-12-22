package de.kortty.core;

import de.kortty.KorTTYApplication;
import de.kortty.jobscheduler.JobSchedulerConnectionResolver;
import de.kortty.jobscheduler.JobSchedulerRemoteSession;
import de.kortty.model.ServerConnection;
import de.kortty.policy.ServerAccessPolicy;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** Read-only connection checks and the authenticated session used for optional Linux monitoring. */
public final class SshConnectionDiagnostics {
    public enum Stage { POLICY, DNS, TCP, SSH_HOST_KEY, AUTHENTICATION }

    public record Step(Stage stage, boolean success, long milliseconds, String detail) {}

    private SshConnectionDiagnostics() {}

    public static JobSchedulerRemoteSession connect(KorTTYApplication app, ServerConnection selected,
                                                     Consumer<Step> progress) throws Exception {
        ServerConnection connection = new JobSchedulerConnectionResolver(app).resolve(selected.getId());
        return connectResolved(app, connection, progress);
    }

    /** Diagnose the exact resolved connection used by the caller. */
    public static JobSchedulerRemoteSession connectResolved(KorTTYApplication app, ServerConnection connection,
                                                             Consumer<Step> progress) throws Exception {
        var blocked = ServerAccessPolicy.firstBlockedTarget(connection);
        if (blocked.isPresent()) {
            progress.accept(new Step(Stage.POLICY, false, 0, blocked.get().toString()));
            throw new IllegalStateException("Server access policy denied the connection.");
        }
        progress.accept(new Step(Stage.POLICY, true, 0, ""));
        String host = connection.getHost();
        int port = connection.getPort();
        if (JumpHostSupport.isActive(connection)) {
            host = connection.getJumpServer().getHost();
            port = connection.getJumpServer().getPort();
        }
        long start = System.nanoTime();
        Stage stage = Stage.DNS;
        JobSchedulerRemoteSession remote = null;
        char[] password = app.getMasterPasswordManager().getMasterPassword();
        try {
            InetAddress[] addresses = InetAddress.getAllByName(host);
            progress.accept(step(stage, start, addresses[0].getHostAddress()));
            stage = Stage.TCP;
            start = System.nanoTime();
            java.io.IOException lastFailure = null;
            boolean reachable = false;
            for (InetAddress address : addresses) {
                try (Socket socket = new Socket()) {
                    socket.connect(new InetSocketAddress(address, port),
                        Math.max(1, connection.getConnectionTimeoutSeconds()) * 1000);
                    reachable = true;
                    break;
                } catch (java.io.IOException failure) {
                    lastFailure = failure;
                }
            }
            if (!reachable) throw lastFailure == null ? new java.io.IOException("No address found.") : lastFailure;
            progress.accept(step(stage, start, host + ":" + port));
            stage = Stage.SSH_HOST_KEY;
            start = System.nanoTime();
            var pin = JobSchedulerRemoteSession.probeTrustedHostKey(connection, password);
            progress.accept(step(stage, start, pin.getAlgorithm()));
            stage = Stage.AUTHENTICATION;
            start = System.nanoTime();
            remote = new JobSchedulerRemoteSession(app, connection, pin, password);
            remote.connect();
            progress.accept(step(stage, start, ""));
            return remote;
        } catch (Exception failure) {
            if (remote != null) remote.close();
            progress.accept(new Step(stage, false, elapsed(start), failure.getClass().getSimpleName()));
            throw failure;
        }
    }

    private static Step step(Stage stage, long start, String detail) {
        return new Step(stage, true, elapsed(start), detail);
    }

    private static long elapsed(long start) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
    }
}
