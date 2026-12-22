package de.kortty.core;

import org.apache.sshd.client.SshClient;
import org.apache.sshd.common.io.IoServiceFactoryFactory;
import org.apache.sshd.common.io.nio2.Nio2ServiceFactoryFactory;
import org.apache.sshd.common.util.OsUtils;
import org.apache.sshd.core.CoreModuleProperties;
import org.apache.sshd.mina.MinaServiceFactoryFactory;
import org.apache.sshd.server.SshServer;

/** Selects the network transport for both remote SSH sessions and the session worker's SSH endpoint. */
public final class SshTransport {
    private SshTransport() { }

    public static SshClient newClient() {
        SshClient client = SshClient.setUpDefaultClient();
        boolean windows = OsUtils.isWin32();
        client.setIoServiceFactoryFactory(factory(windows));
        // Each client owns one SSH connection. MINA eagerly opens a selector per I/O worker,
        // even for idle tabs. Keep a second worker for forwarding and respect explicit tuning.
        if (windows) {
            var workers = CoreModuleProperties.NIO_WORKERS;
            workers.set(client, workers.getOrCustomDefault(client, 2));
        }
        return client;
    }

    public static SshServer newServer() {
        SshServer server = SshServer.setUpDefaultServer();
        server.setIoServiceFactoryFactory(factory(OsUtils.isWin32()));
        return server;
    }

    static IoServiceFactoryFactory factory(boolean windows) {
        // Windows asynchronous socket cancellation can deliver a read completion after NIO2 has
        // already shut down its executor. MINA's selector transport avoids this completion race.
        return windows ? new MinaServiceFactoryFactory() : new Nio2ServiceFactoryFactory();
    }
}
