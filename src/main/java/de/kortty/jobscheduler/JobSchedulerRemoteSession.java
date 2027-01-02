package de.kortty.jobscheduler;

import de.kortty.KorTTYApplication;
import de.kortty.antivirus.ScanAction;
import de.kortty.antivirus.ScanBlockedException;
import de.kortty.antivirus.VirusGuard;
import de.kortty.core.remote.edit.RemoteEditTempDirs;
import de.kortty.core.SSHKeyManager;
import de.kortty.core.JumpHostSupport;
import de.kortty.core.SshHostKeyTrustManager;
import de.kortty.core.SshTransport;
import org.apache.sshd.client.config.hosts.HostConfigEntryResolver;
import de.kortty.core.TemporarySshKeyMaterial;
import de.kortty.core.agent.AgentSudoAuthentication;
import de.kortty.core.agent.AgentSudoPty;
import de.kortty.core.agent.SshAgentSudoPty;
import de.kortty.model.AuthMethod;
import de.kortty.model.ConnectionProtocol;
import de.kortty.model.ServerConnection;
import de.kortty.model.SSHKey;
import de.kortty.security.EncryptionService;
import de.kortty.security.PasswordVault;
import org.apache.sshd.client.SshClient;
import org.apache.sshd.client.auth.UserAuthFactory;
import org.apache.sshd.client.auth.keyboard.UserAuthKeyboardInteractiveFactory;
import org.apache.sshd.client.auth.password.UserAuthPasswordFactory;
import org.apache.sshd.client.auth.pubkey.UserAuthPublicKeyFactory;
import org.apache.sshd.client.channel.ChannelExec;
import org.apache.sshd.client.channel.ClientChannelEvent;
import org.apache.sshd.client.session.ClientSession;
import org.apache.sshd.client.session.ClientSession.ClientSessionEvent;
import org.apache.sshd.common.config.keys.FilePasswordProvider;
import org.apache.sshd.common.config.keys.PublicKeyEntry;
import org.apache.sshd.common.keyprovider.FileKeyPairProvider;
import org.apache.sshd.sftp.client.SftpClient;
import org.apache.sshd.sftp.client.SftpClientFactory;
import org.apache.sshd.sftp.common.SftpConstants;
import org.apache.sshd.sftp.common.SftpException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

public class JobSchedulerRemoteSession implements RemoteCommandExecutor, AutoCloseable {

    private static final Logger logger = LoggerFactory.getLogger(JobSchedulerRemoteSession.class);
    private static final Duration COMMAND_OPEN_TIMEOUT = Duration.ofSeconds(30);
    private static final Duration COMMAND_WAIT_TIMEOUT = Duration.ofHours(1);
    private static final long COMMAND_POLL_MILLIS = 250L;
    /** Name pattern also swept at startup by {@code LegacyTemporaryKeyFileCleanup}. */
    static final String TEMPORARY_KEY_FILE_PREFIX = "kortty_scheduler_key_";
    static final String TEMPORARY_KEY_FILE_SUFFIX = ".key";

    private final KorTTYApplication app;
    private final ServerConnection connection;
    private final PinnedHostKey pinnedHostKey;
    private final char[] masterPassword;
    private final boolean hostKeyVerificationDisabled;
    private final SshHostKeyTrustManager jumpTrust;

    private SshClient client;
    private volatile JumpHostSupport.JumpTunnel jumpTunnel;
    private ClientSession session;
    private volatile CommandObserver commandObserver;
    private volatile String nextCommandLabel;
    private SftpClient sftpClient;
    private String password;
    private Path authenticatedPrivateKeyPath;
    private String authenticatedPrivateKeyPassphrase;
    /**
     * The {@code TEMPORARY:} key path this session authenticated with, or {@code null}. The key
     * itself is parsed in memory; it is written to {@link #temporaryKeyFile} only when an Rsync job
     * asks {@link #externalSshAuthMaterial()} for a key file.
     */
    private volatile String authenticatedTemporaryKeyPath;
    /**
     * Owner-only file holding a {@code TEMPORARY:} key for the external {@code ssh} of Rsync jobs,
     * or {@code null}. Deleted by {@link #close()} and when {@link #connect()} fails. Atomic because
     * a swarm runner connects lazily on its worker thread and closes from a teardown thread.
     */
    private final AtomicReference<Path> temporaryKeyFile = new AtomicReference<>();
    /** Set by {@link #close()}: a closed session never connects again or writes a key file. */
    private volatile boolean closed;

    public JobSchedulerRemoteSession(
        KorTTYApplication app,
        ServerConnection connection,
        PinnedHostKey pinnedHostKey,
        char[] masterPassword) {

        this(app, connection, pinnedHostKey, masterPassword, false);
    }

    public JobSchedulerRemoteSession(
        KorTTYApplication app,
        ServerConnection connection,
        PinnedHostKey pinnedHostKey,
        char[] masterPassword,
        boolean hostKeyVerificationDisabled) {

        this(app, connection, pinnedHostKey, masterPassword, hostKeyVerificationDisabled, null);
    }

    JobSchedulerRemoteSession(KorTTYApplication app, ServerConnection connection, PinnedHostKey pinnedHostKey,
                              char[] masterPassword, boolean hostKeyVerificationDisabled,
                              SshHostKeyTrustManager jumpTrust) {
        this.app = app;
        this.jumpTrust = jumpTrust;
        this.connection = connection;
        this.pinnedHostKey = pinnedHostKey;
        this.masterPassword = masterPassword != null ? masterPassword.clone() : null;
        this.hostKeyVerificationDisabled = hostKeyVerificationDisabled;
    }

    public static PinnedHostKey probeHostKey(ServerConnection connection) throws Exception {
        return probeHostKey(connection, null);
    }

    public static PinnedHostKey probeHostKey(ServerConnection connection, char[] masterPassword) throws Exception {
        return probeHostKey(connection, masterPassword, false, null);
    }

    /** Explicitly verifies the target against interactive host-key trust before using its key. */
    public static PinnedHostKey probeTrustedHostKey(ServerConnection connection, char[] masterPassword) throws Exception {
        return probeHostKey(connection, masterPassword, true, null);
    }

    static PinnedHostKey probeHostKey(ServerConnection connection, char[] masterPassword,
                                     boolean verifyTrustedKey, SshHostKeyTrustManager jumpTrust) throws Exception {
        if (connection == null) {
            throw new IllegalArgumentException("Connection is required.");
        }
        if (connection.getProtocol() != ConnectionProtocol.SSH_TCP) {
            throw new JobBlockedException("JobScheduler supports only SSH TCP connections.");
        }
        if (connection.getHost() == null || connection.getHost().isBlank()) {
            throw new JobBlockedException("Server host is missing.");
        }
        if (connection.getUsername() == null || connection.getUsername().isBlank()) {
            throw new JobBlockedException("Server username is missing.");
        }
        de.kortty.policy.ServerAccessPolicy.firstBlockedTarget(connection).ifPresent(target -> {
            throw new de.kortty.policy.PolicyRestrictionException(
                "Connection to " + target + " is blocked by your organization's policy");
        });
        HostKeyCapture capture = new HostKeyCapture();
        SshClient probeClient = SshTransport.newClient();
        probeClient.setHostConfigEntryResolver(HostConfigEntryResolver.EMPTY);
        var verifier = verifyTrustedKey ? SshHostKeyTrustManager.shared().verifierFor(connection) : null;
        probeClient.setServerKeyVerifier((clientSession, remoteAddress, serverKey) -> {
            if (verifier != null && !verifier.verifyServerKey(clientSession, remoteAddress, serverKey)) {
                return false;
            }
            try {
                capture.capture(serverKey);
            } catch (Exception e) {
                throw new IllegalStateException("Could not calculate host key fingerprint.", e);
            }
            return true;
        });
        int timeoutSeconds = Math.max(1, connection.getConnectionTimeoutSeconds());
        try (JumpHostSupport.JumpTunnel hop = openJump(connection, masterPassword, timeoutSeconds, jumpTrust)) {
            probeClient.start();
            try {
                try (ClientSession probeSession = probeClient
                    .connect(connection.getUsername(), hop == null ? connection.getHost() : hop.localHost(),
                        hop == null ? connection.getPort() : hop.localPort())
                    .verify(Duration.ofSeconds(timeoutSeconds))
                    .getSession()) {
                    var events = probeSession.waitFor(
                        EnumSet.of(ClientSessionEvent.WAIT_AUTH, ClientSessionEvent.AUTHED, ClientSessionEvent.CLOSED),
                        Duration.ofSeconds(timeoutSeconds));
                    if (events.contains(ClientSessionEvent.TIMEOUT)) {
                        throw new IOException("Timed out while waiting for SSH key exchange.");
                    }
                    if (events.contains(ClientSessionEvent.CLOSED)
                            || (verifier != null && verifier.wasRejected()) || capture.fingerprint == null) {
                        throw new IOException("SSH host key exchange was not completed.");
                    }
                }
            } catch (Exception e) {
                logger.warn("Could not probe scheduler host key for {}:{}",
                    connection.getHost(), connection.getPort(), e);
                throw new IOException(
                    "Could not read SSH host key from " + connection.getHost() + ":" + connection.getPort()
                        + " (" + safeThrowableMessage(e) + ")",
                    e);
            }
        } finally {
            probeClient.stop();
        }
        if (capture.fingerprint == null) {
            throw new IOException("Could not read SSH host key fingerprint from "
                + connection.getHost() + ":" + connection.getPort() + ".");
        }
        PinnedHostKey hostKey = new PinnedHostKey();
        hostKey.setConnectionId(connection.getId());
        hostKey.setHost(connection.getHost());
        hostKey.setPort(connection.getPort());
        hostKey.setAlgorithm(capture.algorithm);
        hostKey.setFingerprintSha256(capture.fingerprint);
        hostKey.setPublicKeyLine(capture.publicKeyLine);
        return hostKey;
    }

    private static String safeThrowableMessage(Throwable error) {
        if (error == null) {
            return "unknown error";
        }
        if (error.getMessage() != null && !error.getMessage().isBlank()) {
            return error.getMessage().trim();
        }
        Throwable cause = error.getCause();
        if (cause != null && cause.getMessage() != null && !cause.getMessage().isBlank()) {
            return cause.getMessage().trim();
        }
        return error.getClass().getSimpleName();
    }

    public static String fingerprintSha256(PublicKey publicKey) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] hash = digest.digest(publicKey.getEncoded());
        return "SHA256:" + Base64.getEncoder().withoutPadding().encodeToString(hash);
    }

    public void connect() throws Exception {
        if (closed) {
            throw new IllegalStateException("The scheduler SSH session is closed.");
        }
        // Headless job runs must respect the enterprise server policy like interactive connects.
        de.kortty.policy.ServerAccessPolicy.firstBlockedTarget(connection).ifPresent(target -> {
            throw new de.kortty.policy.PolicyRestrictionException(
                "Connection to " + target + " is blocked by your organization's policy");
        });
        validateConnection();
        boolean authenticated = false;
        try {
            connectAndAuthenticate();
            authenticated = true;
        } finally {
            if (!authenticated) {
                // Not every caller closes a session whose connect failed; never leave the key behind.
                close();
            }
        }
    }

    private static JumpHostSupport.JumpTunnel openJump(ServerConnection connection, char[] password,
                                                       int timeoutSeconds, SshHostKeyTrustManager trust) throws IOException {
        return JumpHostSupport.isActive(connection)
            ? JumpHostSupport.open(connection, trust == null ? SshHostKeyTrustManager.unattended() : trust, password,
                Duration.ofSeconds(timeoutSeconds))
            : null;
    }

    private void connectAndAuthenticate() throws Exception {
        client = SshTransport.newClient();
        if (connection.getAuthMethod() == AuthMethod.PUBLIC_KEY && connection.getSshKeyId() == null) de.kortty.core.SystemSshAgent.configure(client, connection.getPrivateKeyPath());
        client.setHostConfigEntryResolver(HostConfigEntryResolver.EMPTY);
        client.setUserAuthFactories(buildUserAuthFactories(connection));
        client.setServerKeyVerifier((clientSession, remoteAddress, serverKey) -> {
            if (hostKeyVerificationDisabled) {
                logger.warn("Scheduler host key verification disabled for {}:{}",
                    connection.getHost(), connection.getPort());
                return true;
            }
            try {
                String actual = fingerprintSha256(serverKey);
                boolean matched = pinnedHostKey.getFingerprintSha256() != null
                    && pinnedHostKey.getFingerprintSha256().equals(actual);
                if (!matched) {
                    logger.warn("Scheduler host key mismatch for {}:{} expected={} actual={}",
                        connection.getHost(), connection.getPort(), pinnedHostKey.getFingerprintSha256(), actual);
                }
                return matched;
            } catch (Exception e) {
                logger.warn("Could not verify scheduler host key", e);
                return false;
            }
        });
        client.setUserInteraction(new SchedulerUserInteraction());
        client.setForwardingFilter(de.kortty.core.SshTunnelManager.clientForwardingFilter());
        client.setKeyIdentityProvider(null);
        client.start();

        int timeoutSeconds = Math.max(1, connection.getConnectionTimeoutSeconds());
        JumpHostSupport.JumpTunnel hop = openJump(connection, masterPassword, timeoutSeconds, jumpTrust);
        jumpTunnel = hop;
        if (closed) {
            close();
            throw new IOException("The scheduler SSH session was closed during connection.");
        }
        session = client.connect(connection.getUsername(), hop == null ? connection.getHost() : hop.localHost(),
                hop == null ? connection.getPort() : hop.localPort())
            .verify(Duration.ofSeconds(timeoutSeconds))
            .getSession();
        session.setKeyIdentityProvider(null);

        if (connection.getAuthMethod() == AuthMethod.PUBLIC_KEY) {
            authenticateWithKey();
        } else {
            password = resolveConnectionPassword();
            session.addPasswordIdentity(password != null ? password : "");
        }
        session.auth().verify(Duration.ofSeconds(timeoutSeconds));
        if (closed) {
            close();
            throw new IOException("The scheduler SSH session was closed during authentication.");
        }
    }

    @Override
    public CommandResult execute(String command) throws Exception {
        return execute(command, null);
    }

    @Override
    public CommandResult execute(String command, String stdin) throws Exception {
        return execute(command, stdin, null);
    }

    /**
     * Executes one command with an optional cooperative cancellation check (polled alongside the
     * thread-interrupt check). Used by headless AI-swarm agents whose cancellation is flag-driven.
     */
    public CommandResult execute(String command, String stdin, java.util.function.BooleanSupplier cancelled)
        throws Exception {
        return execute(command, stdin, null, cancelled);
    }

    CommandResult executeWithSudo(
        String command, AgentSudoAuthentication auth, java.util.function.BooleanSupplier cancelled) throws Exception {
        return execute(command, null, auth, cancelled);
    }

    AgentSudoPty openSudoPty(java.util.function.Supplier<String> directory, AgentSudoAuthentication auth,
                             java.util.function.BooleanSupplier cancelled) throws Exception {
        ensureConnected();
        AgentSudoPty terminal = SshAgentSudoPty.open(session, directory, auth, cancelled);
        return new AgentSudoPty() {
            @Override
            public de.kortty.core.agent.AgentCommandRunner.ExecResult exec(
                String command, java.util.function.Consumer<String> output, java.util.function.BooleanSupplier stop)
                throws Exception {
                CommandResult recorded = null;
                try {
                    var result = terminal.exec(command, output, stop);
                    recorded = new CommandResult(result.exitCode(), auth.redact(result.stdout()), auth.redact(result.stderr()));
                    return result;
                } finally {
                    notifyCommandObserver(command, recorded);
                }
            }

            @Override
            public void close() {
                terminal.close();
            }
        };
    }

    private CommandResult execute(
        String command, String stdin, AgentSudoAuthentication auth, java.util.function.BooleanSupplier cancelled)
        throws Exception {
        String label = nextCommandLabel;
        nextCommandLabel = null;
        CommandResult result = null;
        try {
            result = executeUnobserved(command, stdin, auth, cancelled);
            return result;
        } finally {
            String displayCommand = auth != null ? auth.displayCommand() : command;
            if (auth != null && result != null) {
                result = new CommandResult(result.exitCode(), auth.redact(result.stdout()), auth.redact(result.stderr()));
            }
            notifyCommandObserver(label != null ? label : displayCommand, result);
        }
    }

    private void notifyCommandObserver(String command, CommandResult result) {
        CommandObserver observer = commandObserver;
        if (observer != null) {
            try {
                observer.onCommand(command, result);
            } catch (RuntimeException e) {
                logger.debug("JobScheduler command observer failed: {}", e.getMessage());
            }
        }
    }

    /**
     * Receives every command this session executes and its result (null when it failed or was
     * cancelled) — the hook the session journal of a job run records through.
     */
    public interface CommandObserver {
        void onCommand(String label, CommandResult result);
    }

    public void setCommandObserver(CommandObserver commandObserver) {
        this.commandObserver = commandObserver;
    }

    /**
     * How the next command should be shown to an observer, e.g. the user's command without the
     * {@code sh -lc} / sudo wrapper. Applies to exactly one {@link #execute} call.
     */
    public void labelNextCommand(String label) {
        this.nextCommandLabel = label;
    }

    private CommandResult executeUnobserved(
        String command, String stdin, AgentSudoAuthentication auth, java.util.function.BooleanSupplier cancelled)
        throws Exception {
        ensureConnected();
        try (ChannelExec channel = session.createExecChannel(command)) {
            ByteArrayOutputStream stdout = new ByteArrayOutputStream();
            ByteArrayOutputStream stderr = new ByteArrayOutputStream();
            channel.setOut(stdout);
            channel.setErr(auth == null ? stderr : auth.monitor(channel::getInvertedIn, stderr));
            if (stdin != null) {
                channel.setIn(new ByteArrayInputStream(stdin.getBytes(StandardCharsets.UTF_8)));
            }
            channel.open().verify(COMMAND_OPEN_TIMEOUT);
            boolean timedOut = waitForCommand(channel, cancelled);
            int exitCode = !timedOut && channel.getExitStatus() != null ? channel.getExitStatus() : -1;
            return new CommandResult(
                exitCode,
                stdout.toString(StandardCharsets.UTF_8),
                stderr.toString(StandardCharsets.UTF_8));
        }
    }

    /** Outcome of {@link #executeInPty}: the exit code, and whether the runtime limit stopped the command. */
    public record PtyResult(int exitCode, boolean limitReached) {
    }

    /**
     * Runs one command in a pseudo terminal of {@code columns}×{@code rows}, so full-screen
     * programs draw as they would in a terminal tab. The output (stdout and stderr merged, escape
     * sequences included) streams to {@code output} as it arrives. When {@code limit} elapses the
     * command gets Ctrl+C, then the channel is closed. Nothing is ever typed into the program
     * besides {@code stdin} — a job cannot operate an interactive program.
     */
    public PtyResult executeInPty(
            String command,
            String stdin,
            int columns,
            int rows,
            String terminalType,
            Duration limit,
            java.util.function.Consumer<String> output,
            java.util.function.BooleanSupplier cancelled) throws Exception {
        ensureConnected();
        try (ChannelExec channel = session.createExecChannel(command)) {
            channel.setUsePty(true);
            channel.setPtyType(terminalType != null && !terminalType.isBlank() ? terminalType : "xterm-256color");
            channel.setPtyColumns(columns);
            channel.setPtyLines(rows);
            java.io.OutputStream sink = new Utf8StreamingOutput(output);
            channel.setOut(sink);
            channel.setErr(sink);
            channel.open().verify(COMMAND_OPEN_TIMEOUT);
            java.io.OutputStream in = channel.getInvertedIn();
            if (stdin != null && !stdin.isEmpty()) {
                in.write(stdin.getBytes(StandardCharsets.UTF_8));
                in.flush();
            }
            Duration effectiveLimit = limit != null && !limit.isZero() && !limit.isNegative()
                && limit.compareTo(COMMAND_WAIT_TIMEOUT) < 0 ? limit : COMMAND_WAIT_TIMEOUT;
            boolean limitReached = waitForCommand(channel, cancelled, effectiveLimit, () -> {
                try {
                    in.write(3); // Ctrl+C
                    in.flush();
                    channel.waitFor(EnumSet.of(ClientChannelEvent.CLOSED), 2_000L);
                } catch (Exception ignored) {
                    // the channel is closed below anyway
                }
            });
            sink.flush();
            int exitCode = !limitReached && channel.getExitStatus() != null ? channel.getExitStatus() : -1;
            return new PtyResult(exitCode, limitReached);
        }
    }

    /** Decodes UTF-8 bytes into text as they arrive, keeping a multi-byte character split across writes intact. */
    private static final class Utf8StreamingOutput extends java.io.OutputStream {
        private final java.util.function.Consumer<String> target;
        private final java.nio.charset.CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder()
            .onMalformedInput(java.nio.charset.CodingErrorAction.REPLACE)
            .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPLACE);
        private java.nio.ByteBuffer pending = java.nio.ByteBuffer.allocate(0);

        Utf8StreamingOutput(java.util.function.Consumer<String> target) {
            this.target = target != null ? target : text -> { };
        }

        @Override
        public void write(int b) {
            write(new byte[] {(byte) b}, 0, 1);
        }

        @Override
        public synchronized void write(byte[] bytes, int offset, int length) {
            java.nio.ByteBuffer input = java.nio.ByteBuffer.allocate(pending.remaining() + length);
            input.put(pending).put(bytes, offset, length).flip();
            java.nio.CharBuffer chars = java.nio.CharBuffer.allocate(input.remaining() + 1);
            decoder.decode(input, chars, false);
            pending = input.slice();
            chars.flip();
            if (chars.hasRemaining()) {
                try {
                    target.accept(chars.toString());
                } catch (RuntimeException e) {
                    // a failing consumer must not break the channel
                }
            }
        }
    }

    private boolean waitForCommand(ChannelExec channel, java.util.function.BooleanSupplier cancelled) throws Exception {
        return waitForCommand(channel, cancelled, COMMAND_WAIT_TIMEOUT, () -> { });
    }

    private boolean waitForCommand(ChannelExec channel, java.util.function.BooleanSupplier cancelled,
                                   Duration timeout, Runnable beforeTimeoutClose) throws Exception {
        long deadlineNanos = System.nanoTime() + timeout.toNanos();
        while (true) {
            if (Thread.currentThread().isInterrupted() || (cancelled != null && cancelled.getAsBoolean())) {
                channel.close(false);
                throw new IOException("JobScheduler command cancelled.");
            }
            long remainingNanos = deadlineNanos - System.nanoTime();
            if (remainingNanos <= 0L) {
                beforeTimeoutClose.run();
                channel.close(false);
                return true;
            }
            long waitMillis = Math.min(
                COMMAND_POLL_MILLIS,
                Math.max(1L, TimeUnit.NANOSECONDS.toMillis(remainingNanos)));
            Set<ClientChannelEvent> events = channel.waitFor(EnumSet.of(ClientChannelEvent.CLOSED), waitMillis);
            if (events.contains(ClientChannelEvent.CLOSED)) {
                return false;
            }
        }
    }

    public void connectSftp() throws Exception {
        ensureConnected();
        if (sftpClient == null) {
            sftpClient = SftpClientFactory.instance().createSftpClient(session);
        }
    }

    /** A blocked incomplete check is not a detection. Retain the first threat across nested folders. */
    static ScanBlockedException recordBlocked(ScanBlockedException previous, ScanBlockedException blocked)
            throws ScanBlockedException {
        if (blocked.infected() && VirusGuard.abortBatch()) throw blocked;
        return previous != null && previous.infected() ? previous : blocked;
    }

    public void upload(Path localPath, String remotePath) throws Exception {
        connectSftp();
        if (Files.isDirectory(localPath)) {
            mkdirs(remotePath);
            try (var stream = Files.list(localPath)) {
                ScanBlockedException blocked = null;
                for (Path child : stream.toList()) {
                    try {
                        upload(child, appendRemote(remotePath, child.getFileName().toString()));
                    } catch (ScanBlockedException e) {
                        blocked = recordBlocked(blocked, e);
                    }
                }
                if (blocked != null) throw blocked;
            }
            return;
        }
        mkdirs(parentRemote(remotePath));
        try (var prepared = VirusGuard.prepare(ScanAction.JOB_UPLOAD, localPath);
             var in = Files.newInputStream(prepared.path());
             var out = sftpClient.write(remotePath, EnumSet.of(
                 SftpClient.OpenMode.Write,
                 SftpClient.OpenMode.Create,
                 SftpClient.OpenMode.Truncate))) {
            in.transferTo(out);
        }
    }

    public void download(String remotePath, Path localPath) throws Exception {
        connectSftp();
        SftpClient.Attributes attrs = sftpClient.stat(remotePath);
        if (attrs.isDirectory()) {
            Files.createDirectories(localPath);
            ScanBlockedException blocked = null;
            for (SftpClient.DirEntry entry : sftpClient.readDir(remotePath)) {
                String name = entry.getFilename();
                if (".".equals(name) || "..".equals(name)) {
                    continue;
                }
                Path child = localPath.resolve(name);
                if (!localPath.toAbsolutePath().normalize().equals(child.toAbsolutePath().normalize().getParent())) {
                    throw new IOException("Invalid download entry");
                }
                try {
                    download(appendRemote(remotePath, name), child);
                } catch (ScanBlockedException e) {
                    blocked = recordBlocked(blocked, e);
                }
            }
            if (blocked != null) throw blocked;
            return;
        }
        if (localPath.getParent() != null) {
            Files.createDirectories(localPath.getParent());
        }
        try (var in = sftpClient.read(remotePath)) {
            receive(in, localPath);
        }
    }

    /** Do not open an existing target for writing until its replacement has passed the scan. */
    static void receive(java.io.InputStream in, Path localPath) throws IOException {
        if (!VirusGuard.enabled(ScanAction.JOB_DOWNLOAD)) {
            try (var out = Files.newOutputStream(localPath)) {
                in.transferTo(out);
            }
            return;
        }
        Path dir = RemoteEditTempDirs.create(RemoteEditTempDirs.defaultRoot());
        try {
            Path staged = dir.resolve(localPath.getFileName());
            Files.copy(in, staged);
            VirusGuard.check(ScanAction.JOB_DOWNLOAD, staged);
            try (var out = Files.newOutputStream(localPath, StandardOpenOption.WRITE, StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING, LinkOption.NOFOLLOW_LINKS)) {
                Files.copy(staged, out);
            }
        } finally {
            RemoteEditTempDirs.delete(dir);
        }
    }

    public void deleteRemote(String remotePath) throws Exception {
        connectSftp();
        SftpClient.Attributes attrs = sftpClient.stat(remotePath);
        if (attrs.isDirectory()) {
            for (SftpClient.DirEntry entry : sftpClient.readDir(remotePath)) {
                String name = entry.getFilename();
                if (".".equals(name) || "..".equals(name)) {
                    continue;
                }
                deleteRemote(appendRemote(remotePath, name));
            }
            sftpClient.rmdir(remotePath);
            return;
        }
        sftpClient.remove(remotePath);
    }

    public void renameRemote(String source, String destination) throws Exception {
        connectSftp();
        sftpClient.rename(source, destination);
    }

    public void mkdirs(String remotePath) throws Exception {
        connectSftp();
        if (remotePath == null || remotePath.isBlank() || "/".equals(remotePath)) {
            return;
        }
        String normalized = remotePath.startsWith("/") ? remotePath : "/" + remotePath;
        StringBuilder current = new StringBuilder();
        for (String part : normalized.split("/")) {
            if (part == null || part.isBlank()) {
                continue;
            }
            current.append('/').append(part);
            try {
                sftpClient.stat(current.toString());
            } catch (SftpException e) {
                if (e.getStatus() != SftpConstants.SSH_FX_NO_SUCH_FILE) {
                    throw e;
                }
                try {
                    sftpClient.mkdir(current.toString());
                } catch (SftpException mkdirException) {
                    if (mkdirException.getStatus() != SftpConstants.SSH_FX_FILE_ALREADY_EXISTS) {
                        throw mkdirException;
                    }
                }
            }
        }
    }

    public void chmodRemote(String remotePath, String permissions) throws Exception {
        connectSftp();
        int parsed = Integer.parseInt(permissions, 8);
        SftpClient.Attributes attrs = sftpClient.stat(remotePath);
        attrs.setPermissions(parsed);
        sftpClient.setStat(remotePath, attrs);
    }

    public String canonicalPath(String remotePath) throws Exception {
        connectSftp();
        return sftpClient.canonicalPath(remotePath == null || remotePath.isBlank() ? "." : remotePath);
    }

    public List<RemoteDirectoryEntry> listDirectories(String remotePath) throws Exception {
        connectSftp();
        String basePath = canonicalPath(remotePath);
        List<RemoteDirectoryEntry> directories = new ArrayList<>();
        for (SftpClient.DirEntry entry : sftpClient.readDir(basePath)) {
            String name = entry != null ? entry.getFilename() : null;
            if (name == null || ".".equals(name) || "..".equals(name)) {
                continue;
            }
            if (entry.getAttributes() != null && entry.getAttributes().isDirectory()) {
                directories.add(new RemoteDirectoryEntry(name, appendRemote(basePath, name)));
            }
        }
        directories.sort(Comparator.comparing(RemoteDirectoryEntry::name, String.CASE_INSENSITIVE_ORDER));
        return directories;
    }

    public String tempRemotePath(String suffix) {
        String safeSuffix = suffix != null && !suffix.isBlank() ? suffix.replaceAll("[^A-Za-z0-9_.-]", "_") : "file";
        return "/tmp/kortty-job-" + UUID.randomUUID() + "-" + safeSuffix;
    }

    public Optional<String> getPassword() {
        return Optional.ofNullable(password);
    }

    /**
     * The credentials for an external {@code ssh}, which Rsync jobs start. A {@code TEMPORARY:}
     * key has no file of its own, so the first call writes it to an owner-only temp file, which
     * {@link #close()} deletes; call this only when an external {@code ssh} really needs the key.
     */
    public ExternalSshAuthMaterial externalSshAuthMaterial() throws IOException {
        Path keyFile = authenticatedPrivateKeyPath;
        String temporaryKeyPath = authenticatedTemporaryKeyPath;
        if (keyFile == null && temporaryKeyPath != null) {
            keyFile = writeTemporaryKeyFile(temporaryKeyPath);
        }
        return new ExternalSshAuthMaterial(
            connection.getAuthMethod(),
            Optional.ofNullable(password),
            Optional.ofNullable(keyFile),
            Optional.ofNullable(authenticatedPrivateKeyPassphrase));
    }

    public record ExternalSshAuthMaterial(
        AuthMethod authMethod,
        Optional<String> password,
        Optional<Path> privateKeyPath,
        Optional<String> privateKeyPassphrase) {
    }

    public record RemoteDirectoryEntry(String name, String path) {
        @Override
        public String toString() {
            return name;
        }
    }

    /** The external rsync SSH process must travel through the very same verified bastion. */
    ServerConnection externalSshEndpoint() {
        JumpHostSupport.JumpTunnel hop = jumpTunnel;
        if (hop == null) {
            return connection;
        }
        ServerConnection endpoint = ServerConnection.copyForAuth(connection);
        endpoint.setHost(hop.localHost());
        endpoint.setPort(hop.localPort());
        endpoint.setJumpServer(null);
        return endpoint;
    }

    @Override
    public void close() {
        // Before the key file is taken: a thread writing the file checks this flag after it
        // publishes the file, so one of the two always sees the file and deletes it.
        closed = true;
        closeQuietly(sftpClient);
        closeQuietly(session);
        if (client != null) {
            try {
                client.stop();
            } catch (Exception e) {
                logger.debug("Could not stop scheduler SSH client", e);
            }
        }
        closeQuietly(jumpTunnel);
        jumpTunnel = null;
        forgetTemporaryKey();
    }

    private void forgetTemporaryKey() {
        authenticatedTemporaryKeyPath = null;
        deleteTemporaryKeyFile();
    }

    /**
     * Deletes the file holding a temporary key, if one was written. korTTY quits through
     * {@code Runtime.halt}, which skips {@code deleteOnExit}, so this is the only cleanup besides
     * the startup sweep in {@code LegacyTemporaryKeyFileCleanup}.
     */
    private void deleteTemporaryKeyFile() {
        Path file = temporaryKeyFile.getAndSet(null);
        if (file == null) {
            return;
        }
        try {
            Files.deleteIfExists(file);
        } catch (IOException | SecurityException e) {
            logger.warn("Could not delete the scheduler's temporary SSH key file", e);
        }
    }

    private void validateConnection() throws JobBlockedException {
        if (connection == null) {
            throw new JobBlockedException("No server connection is configured for this job.");
        }
        if (connection.getProtocol() != ConnectionProtocol.SSH_TCP) {
            throw new JobBlockedException("JobScheduler supports only SSH TCP connections.");
        }
        if (!hostKeyVerificationDisabled
            && (pinnedHostKey == null || pinnedHostKey.getFingerprintSha256() == null)) {
            throw new JobBlockedException("Host key pinning is required before this job can run.");
        }
        if (masterPassword == null && jobNeedsConnectionSecret()) {
            throw new JobBlockedException("Master password is locked; required connection secrets are unavailable.");
        }
    }

    private boolean jobNeedsConnectionSecret() {
        return connection.getAuthMethod() != AuthMethod.PUBLIC_KEY
            || connection.getSshKeyId() != null
            || connection.getPrivateKeyPassphrase() != null;
    }

    public boolean isConnected() {
        return session != null && session.isOpen();
    }

    /** Opens the already approved forwarding configuration on this authenticated session. */
    public void attachTunnels(de.kortty.core.SshTunnelManager manager, List<de.kortty.model.SSHTunnel> tunnels) {
        ensureConnected();
        manager.attach(session, tunnels, connection.isTeamworkConnection());
    }

    public PinnedHostKey getPinnedHostKey() { return pinnedHostKey; }

    /** A reply (including request-failure) shows that the SSH transport is still alive. */
    public boolean probeTransport() {
        ClientSession current = session;
        if (current == null || !current.isOpen()) return false;
        try {
            var buffer = current.createBuffer(org.apache.sshd.common.SshConstants.SSH_MSG_GLOBAL_REQUEST);
            buffer.putString("keepalive@openssh.com");
            buffer.putBoolean(true);
            current.request("keepalive@openssh.com", buffer, Duration.ofSeconds(5));
            return true;
        } catch (Exception failure) {
            return false;
        }
    }

    private void ensureConnected() {
        if (session == null || !session.isOpen()) {
            throw new IllegalStateException("SSH session is not connected.");
        }
    }

    private String resolveConnectionPassword() throws Exception {
        if (connection.getCredentialId() != null && app.getCredentialManager() != null) {
            var credential = app.getCredentialManager().findCredentialById(connection.getCredentialId());
            if (credential.isPresent()) {
                return app.getCredentialManager().getPassword(credential.get(), masterPassword);
            }
        }
        PasswordVault vault = new PasswordVault(new EncryptionService(), masterPassword);
        return vault.retrievePassword(connection);
    }

    private void authenticateWithKey() throws Exception {
        String keyPath = null;
        String passphrase = null;
        SSHKeyManager keyManager = app != null ? app.getSSHKeyManager() : null;
        if (connection.getSshKeyId() != null && keyManager != null) {
            Optional<SSHKey> key = keyManager.findKeyById(connection.getSshKeyId());
            if (key.isPresent()) {
                keyPath = keyManager.getEffectiveKeyPath(key.get());
                passphrase = masterPassword != null ? keyManager.getPassphrase(key.get(), masterPassword) : null;
            }
        }
        if (keyPath == null || keyPath.isBlank()) {
            keyPath = connection.getPrivateKeyPath();
        }
        if (keyPath == null || keyPath.isBlank()) {
            throw new JobBlockedException("No SSH key path is configured for this job target.");
        }
        if (de.kortty.core.SystemSshAgent.isAgent(keyPath)) return;
        if (passphrase == null && connection.getPrivateKeyPassphrase() != null && masterPassword != null) {
            passphrase = new EncryptionService().decryptPassword(connection.getPrivateKeyPassphrase(), masterPassword);
        }

        forgetTemporaryKey();
        authenticatedPrivateKeyPath = null;
        authenticatedPrivateKeyPassphrase = passphrase;
        if (TemporarySshKeyMaterial.isTemporaryKeyPath(keyPath)) {
            // Parsed in memory: the key reaches the disk only if an Rsync job asks for a key file.
            FilePasswordProvider passwordProvider = passphrase != null && !passphrase.isEmpty()
                ? FilePasswordProvider.of(passphrase)
                : null;
            for (java.security.KeyPair keyPair : TemporarySshKeyMaterial.load(session, keyPath, passwordProvider)) {
                session.addPublicKeyIdentity(keyPair);
            }
            authenticatedTemporaryKeyPath = keyPath;
            return;
        }
        Path effectiveKeyPath = Path.of(keyPath);
        if (!Files.exists(effectiveKeyPath)) {
            throw new JobBlockedException("SSH key file does not exist: " + keyPath);
        }
        authenticatedPrivateKeyPath = effectiveKeyPath;
        FileKeyPairProvider keyPairProvider = new FileKeyPairProvider(effectiveKeyPath);
        if (passphrase != null && !passphrase.isEmpty()) {
            String finalPassphrase = passphrase;
            keyPairProvider.setPasswordFinder((sess, path, retryIndex) -> finalPassphrase);
        }
        Iterable<java.security.KeyPair> keyPairs = keyPairProvider.loadKeys(session);
        int count = 0;
        for (java.security.KeyPair keyPair : keyPairs) {
            session.addPublicKeyIdentity(keyPair);
            count++;
        }
        if (count == 0) {
            throw new JobBlockedException("No key pairs were found in the configured SSH key.");
        }
    }

    /**
     * Returns the owner-only temp file holding the {@code TEMPORARY:} key, writing it on the first
     * call; the file lives only as long as this session.
     */
    private synchronized Path writeTemporaryKeyFile(String keyPath) throws IOException {
        Path existing = temporaryKeyFile.get();
        if (existing != null) {
            return existing;
        }
        if (closed) {
            throw new IOException("The scheduler SSH session is closed.");
        }
        String content = keyPath.substring(TemporarySshKeyMaterial.PREFIX.length());
        if (!content.endsWith("\n")) {
            content = content + "\n";
        }
        Path tempFile = createOwnerOnlyTempFile();
        temporaryKeyFile.set(tempFile);
        if (closed) {
            // close() ran on another thread while the file was being created.
            deleteTemporaryKeyFile();
            throw new IOException("The scheduler SSH session is closed.");
        }
        writeKeyIntoExistingFile(tempFile, content);
        return tempFile;
    }

    /**
     * Writes the key into the owner-only file {@link #createOwnerOnlyTempFile()} made. Never
     * creates the file: if a concurrent {@link #close()} already deleted it, a plain write would
     * re-create it with default permissions and nobody left to delete it.
     */
    static void writeKeyIntoExistingFile(Path file, String content) throws IOException {
        Files.writeString(file, content, StandardCharsets.UTF_8,
            StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING, LinkOption.NOFOLLOW_LINKS);
    }

    /** Creates the key file with owner-only permissions from the start, never widened later. */
    static Path createOwnerOnlyTempFile() throws IOException {
        if (FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            return Files.createTempFile(TEMPORARY_KEY_FILE_PREFIX, TEMPORARY_KEY_FILE_SUFFIX,
                PosixFilePermissions.asFileAttribute(
                    Set.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE)));
        }
        // Windows: the temp folder is per user; also drop the access of everybody but the owner.
        Path tempFile = Files.createTempFile(TEMPORARY_KEY_FILE_PREFIX, TEMPORARY_KEY_FILE_SUFFIX);
        tempFile.toFile().setReadable(false, false);
        tempFile.toFile().setReadable(true, true);
        tempFile.toFile().setWritable(false, false);
        tempFile.toFile().setWritable(true, true);
        return tempFile;
    }

    private List<UserAuthFactory> buildUserAuthFactories(ServerConnection connection) {
        if (connection.getAuthMethod() == AuthMethod.PUBLIC_KEY) {
            return List.of(
                new UserAuthPublicKeyFactory(),
                new UserAuthKeyboardInteractiveFactory(),
                new UserAuthPasswordFactory()
            );
        }
        return List.of(
            new UserAuthPasswordFactory(),
            new UserAuthKeyboardInteractiveFactory(),
            new UserAuthPublicKeyFactory()
        );
    }

    private String appendRemote(String base, String name) {
        if (base == null || base.isBlank() || "/".equals(base)) {
            return "/" + name;
        }
        return base.endsWith("/") ? base + name : base + "/" + name;
    }

    private String parentRemote(String remotePath) {
        if (remotePath == null || remotePath.isBlank()) {
            return "/";
        }
        int index = remotePath.lastIndexOf('/');
        if (index <= 0) {
            return "/";
        }
        return remotePath.substring(0, index);
    }

    private void closeQuietly(AutoCloseable closeable) {
        if (closeable == null) {
            return;
        }
        try {
            closeable.close();
        } catch (Exception e) {
            logger.debug("Could not close scheduler resource", e);
        }
    }

    public record CommandResult(int exitCode, String stdout, String stderr) {
        public boolean isSuccess() {
            return exitCode == 0;
        }
    }

    private static final class HostKeyCapture {
        private volatile String algorithm;
        private volatile String fingerprint;
        private volatile String publicKeyLine;

        private void capture(PublicKey serverKey) throws Exception {
            if (serverKey == null) {
                return;
            }
            algorithm = serverKey.getAlgorithm();
            fingerprint = fingerprintSha256(serverKey);
            publicKeyLine = PublicKeyEntry.toString(serverKey);
        }
    }

    private final class SchedulerUserInteraction implements org.apache.sshd.client.auth.keyboard.UserInteraction {
        @Override
        public boolean isInteractionAllowed(org.apache.sshd.client.session.ClientSession session) {
            return true;
        }

        @Override
        public String[] interactive(
            org.apache.sshd.client.session.ClientSession session,
            String name,
            String instruction,
            String lang,
            String[] prompt,
            boolean[] echo) {

            if (prompt == null) {
                return new String[0];
            }
            String[] responses = new String[prompt.length];
            for (int i = 0; i < prompt.length; i++) {
                String promptText = prompt[i] != null ? prompt[i].toLowerCase() : "";
                if (promptText.contains("password")) {
                    responses[i] = password != null ? password : "";
                } else if (promptText.contains("reason")) {
                    responses[i] = getLastAccessReason();
                } else {
                    responses[i] = "";
                }
            }
            return responses;
        }

        @Override
        public String getUpdatedPassword(org.apache.sshd.client.session.ClientSession session, String prompt, String lang) {
            return null;
        }

        private String getLastAccessReason() {
            try {
                if (app.getGlobalSettingsManager() != null && app.getGlobalSettingsManager().getSettings() != null) {
                    List<String> history = app.getGlobalSettingsManager().getSettings().getAccessReasonHistory();
                    if (history != null && !history.isEmpty()) {
                        return history.get(0);
                    }
                }
            } catch (Exception e) {
                logger.debug("Could not read scheduler access-reason history", e);
            }
            return "";
        }
    }
}
