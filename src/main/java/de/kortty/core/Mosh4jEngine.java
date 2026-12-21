package de.kortty.core;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.InetSocketAddress;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * One Mosh session of the built-in client (mosh4j): the UDP transport, its encryption and the state
 * synchronization, loaded from the mosh4j release JARs through reflection, plus the loop that hands the
 * server's output on, keeps the session alive with heartbeats and notices interruptions. Free of
 * JavaFX, so it runs in korTTY ({@link Mosh4jTtyConnector}) and in a session worker alike.
 *
 * <p>Threading: {@link #start()} spawns a protocol thread and an output thread; {@link #sendInput}, {@link #resize} and
 * {@link #setTerminalActive} may be called from any thread.
 */
public final class Mosh4jEngine {

    private static final Logger logger = LoggerFactory.getLogger(Mosh4jEngine.class);

    /** Mosh is UTF-8 only by protocol. */
    public static final Charset CHARSET = StandardCharsets.UTF_8;
    private static final long KEEPALIVE_INTERVAL_MS = 2500L;
    /** No host bytes for this long → "connection interrupted" (longer than the keepalive to avoid false positives). */
    private static final long NO_HOST_BYTES_INTERRUPTION_MS = 15_000L;
    private static final boolean DEBUG = Boolean.parseBoolean(System.getenv("KORTTY_MOSH_DEBUG"));

    /** How a session ended. */
    public enum End {
        /** The server ended the session. */
        ENDED,
        /** The session was stopped from this side. */
        STOPPED,
        /** The user logged out with Ctrl+D shortly before. */
        REMOTE_LOGOUT,
        /** The client failed; see the message. */
        FAILED
    }

    /** What the engine reports. Called on the engine's output thread. */
    public interface Listener {
        /** Output of the server for the terminal. */
        void output(String chunk) throws IOException;

        /** The network went quiet or the transport stalled. */
        void interrupted();

        /** Output arrived again after an interruption. */
        void recovered();

        /** The session ended; {@code message} is set for {@link End#FAILED}. */
        void ended(End end, String message);
    }

    private final List<Path> classpath;
    private final String host;
    private final int udpPort;
    private final String keyBase64;
    private final int columns;
    private final int rows;
    private final Listener listener;
    private final AtomicBoolean running = new AtomicBoolean();
    private final BlockingQueue<PendingSend> pendingSends = new ArrayBlockingQueue<>(1024);

    @FunctionalInterface
    private interface PendingSend {
        void send() throws ReflectiveOperationException;
    }

    private volatile URLClassLoader classLoader;
    private volatile Object frontend;
    private volatile Method frontendSendUserInput;
    private volatile Method frontendSendResize;
    private volatile Method frontendPollOnce;
    private volatile Method frontendTakeRenderedOutput;
    private volatile Method frontendTakeHostBytes;
    private volatile Method frontendSendHeartbeat;
    private volatile Method frontendClose;
    private volatile Thread protocolThread;
    private volatile Thread outputThread;
    private volatile Throwable protocolFailure;
    private volatile long interruptionStartedAtMs = -1L;
    private volatile long logoutRequestedAtMs = -1L;
    private volatile boolean terminalActive = true;
    private volatile long lastActivatedAtMs = System.currentTimeMillis();

    /**
     * @param classpath the mosh4j release JARs and their protobuf runtime
     * @param host      the server
     * @param udpPort   the port mosh-server reported
     * @param keyBase64 the session key mosh-server reported
     */
    public Mosh4jEngine(List<Path> classpath, String host, int udpPort, String keyBase64, int columns, int rows,
                        Listener listener) {
        this.classpath = List.copyOf(classpath);
        this.host = Objects.requireNonNull(host, "host");
        this.udpPort = udpPort;
        this.keyBase64 = Objects.requireNonNull(keyBase64, "keyBase64");
        this.columns = columns > 0 ? columns : 80;
        this.rows = rows > 0 ? rows : 24;
        this.listener = Objects.requireNonNull(listener, "listener");
    }

    /** Loads mosh4j, opens the session and starts handing output to the listener. */
    public synchronized void start() throws Exception {
        try {
            openFrontend();
        } catch (Exception error) {
            closeResources();
            throw error;
        }
        running.set(true);
        protocolThread = new Thread(this::protocolLoop, "MOSH4J-Protocol");
        protocolThread.setDaemon(true);
        outputThread = new Thread(this::outputLoop, "MOSH4J-Output");
        outputThread.setDaemon(true);
        protocolThread.start();
        outputThread.start();
    }

    private void openFrontend() throws Exception {
        URL[] urls = new URL[classpath.size()];
        for (int i = 0; i < classpath.size(); i++) {
            urls[i] = classpath.get(i).toUri().toURL();
        }
        classLoader = new URLClassLoader(urls, Mosh4jEngine.class.getClassLoader());

        Class<?> moshKeyClass = classLoader.loadClass("org.mosh4j.crypto.MoshKey");
        Object moshKey = moshKeyClass.getMethod("fromBase64", String.class).invoke(null, keyBase64);
        Class<?> sessionClass = classLoader.loadClass("org.mosh4j.core.MoshClientSession");
        Constructor<?> ctor = sessionClass.getConstructor(InetSocketAddress.class, moshKeyClass, int.class, int.class);
        Object session = ctor.newInstance(new InetSocketAddress(host, udpPort), moshKey, columns, rows);

        Class<?> frontendClass = classLoader.loadClass("org.mosh4j.core.MoshTerminalFrontend");
        frontend = frontendClass.getConstructor(sessionClass).newInstance(session);
        frontendSendUserInput = frontendClass.getMethod("sendUserInput", byte[].class);
        frontendSendResize = frontendClass.getMethod("sendResize", int.class, int.class);
        frontendPollOnce = frontendClass.getMethod("pollOnce");
        frontendTakeRenderedOutput = frontendClass.getMethod("takeRenderedOutput", long.class);
        try {
            frontendTakeHostBytes = frontendClass.getMethod("takeHostBytes", long.class);
        } catch (NoSuchMethodException ignored) {
            frontendTakeHostBytes = null;
        }
        Method sendInitialWakeUp = frontendClass.getMethod("sendInitialWakeUp");
        try {
            frontendSendHeartbeat = frontendClass.getMethod("sendHeartbeat");
        } catch (NoSuchMethodException ignored) {
            frontendSendHeartbeat = null;
        }
        frontendClose = frontendClass.getMethod("close");

        sendInitialWakeUp.invoke(frontend);
        // Native mosh-client sends an early resize; do the same so the server-side PTY is set up
        // before the first prompt is rendered.
        frontendSendResize.invoke(frontend, columns, rows);
    }

    /** Sends what the user typed; Ctrl+D is remembered so the end can be told apart from a failure. */
    public void sendInput(byte[] bytes) throws IOException {
        if (!running.get() || bytes == null || bytes.length == 0) {
            return;
        }
        byte[] input = bytes.clone();
        if (!pendingSends.offer(() -> sendUserInput(input))) {
            throw new IOException("The Mosh input queue is full");
        }
    }

    private void sendUserInput(byte[] input) throws ReflectiveOperationException {
        frontendSendUserInput.invoke(frontend, (Object) input);
        for (byte b : input) {
            if (b == 0x04) {
                logoutRequestedAtMs = System.currentTimeMillis();
                break;
            }
        }
    }

    public void resize(int newColumns, int newRows) {
        if (running.get() && !pendingSends.offer(() -> frontendSendResize.invoke(frontend, newColumns, newRows))) {
            logger.debug("The Mosh send queue is full, could not schedule a resize");
        }
    }

    private void sendPending() throws ReflectiveOperationException {
        // Bound each batch so sustained input still leaves time to receive acknowledgements.
        for (int i = 0; i < 64 && running.get(); i++) {
            PendingSend next = pendingSends.poll();
            if (next == null) {
                return;
            }
            next.send();
        }
    }

    /**
     * Whether the tab is the one the user looks at. While it is not, a quiet server is not taken for an
     * interruption; after it becomes active again a short grace period applies.
     */
    public void setTerminalActive(boolean active) {
        this.terminalActive = active;
        if (active) {
            this.lastActivatedAtMs = System.currentTimeMillis();
        }
    }

    public boolean isRunning() {
        return running.get();
    }

    public boolean isInterrupted() {
        return running.get() && interruptionStartedAtMs > 0;
    }

    public long interruptionStartedAtMs() {
        return interruptionStartedAtMs;
    }

    /** Stops the session; the listener hears {@link End#STOPPED} unless it ended already. */
    public synchronized void close() {
        running.set(false);
        Thread thread = protocolThread;
        if (thread != null) {
            thread.interrupt();
            outputThread.interrupt();
        } else {
            closeResources();
        }
    }

    private void closeResources() {
        pendingSends.clear();
        closeFrontend();
        URLClassLoader loader = classLoader;
        classLoader = null;
        if (loader != null) {
            try {
                loader.close();
            } catch (IOException ignored) {
                // Nothing left to release.
            }
        }
    }

    /** Waits for the terminal output to end. */
    public void join() throws InterruptedException {
        Thread thread = outputThread;
        if (thread != null) {
            thread.join();
        }
    }

    private void closeFrontend() {
        Object localFrontend = frontend;
        frontend = null;
        if (localFrontend != null && frontendClose != null) {
            try {
                frontendClose.invoke(localFrontend);
            } catch (Exception ignored) {
                // Closing anyway.
            }
        }
    }

    private void protocolLoop() {
        try {
            while (running.get()) {
                sendPending();
                if (running.get()) {
                    // pollOnce also sends protocol acknowledgements. Do not start mosh4j's own
                    // receive thread: it would encrypt ACKs concurrently with input and resize
                    // packets through the same mutable OCB cipher and client state.
                    frontendPollOnce.invoke(frontend);
                }
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            if (running.get()) {
                protocolFailure = error.getCause() != null ? error.getCause() : error;
                logger.warn("Mosh protocol loop failed", protocolFailure);
            }
        } finally {
            running.set(false);
            closeResources();
            outputThread.interrupt();
        }
    }

    private void outputLoop() {
        End end = End.STOPPED;
        String message = null;
        long lastHostBytesAt = System.currentTimeMillis();
        long lastKeepaliveAt = 0;
        boolean promptNudgeSent = false;
        Object localFrontend = frontend;
        try {
            while (running.get()) {
                String chunk;
                if (frontendTakeHostBytes != null) {
                    byte[] hostBytes = (byte[]) frontendTakeHostBytes.invoke(localFrontend, 250L);
                    chunk = hostBytes == null ? null : new String(hostBytes, CHARSET);
                } else {
                    chunk = (String) frontendTakeRenderedOutput.invoke(localFrontend, 250L);
                }
                long now = System.currentTimeMillis();
                if (chunk != null && !chunk.isEmpty()) {
                    listener.output(chunk);
                    lastHostBytesAt = now;
                    long wasInterrupted = interruptionStartedAtMs;
                    interruptionStartedAtMs = -1L;
                    if (wasInterrupted > 0) {
                        listener.recovered();
                    }
                    if (!promptNudgeSent && frontendTakeHostBytes != null) {
                        promptNudgeSent = pendingSends.offer(() -> frontendSendUserInput.invoke(frontend, (Object) new byte[]{'\r'}));
                    }
                    continue;
                }
                // Only report an interruption for the active tab, after its activation grace period.
                if (terminalActive && now - lastActivatedAtMs > 2_000L
                        && now - lastHostBytesAt >= NO_HOST_BYTES_INTERRUPTION_MS && interruptionStartedAtMs < 0) {
                    interruptionStartedAtMs = now;
                    listener.interrupted();
                }
                if (now - lastHostBytesAt >= KEEPALIVE_INTERVAL_MS
                        && now - lastKeepaliveAt >= KEEPALIVE_INTERVAL_MS && frontendSendHeartbeat != null
                        && pendingSends.offer(() -> frontendSendHeartbeat.invoke(frontend))) {
                    lastKeepaliveAt = now;
                }
            }
        } catch (IOException error) {
            // The listener could not take the output: the terminal side is gone.
            if (DEBUG) {
                logger.info("Mosh terminal output ended: {}", error.getMessage());
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            Throwable cause = error instanceof InvocationTargetException ? error.getCause() : error;
            // mosh4j reports remote shutdown after the final output has been drained.
            // The exception is loaded through the release classloader.
            if (cause.getClass().getName().equals("org.mosh4j.core.MoshTerminalFrontend$SessionEndedException")) {
                end = End.ENDED;
            } else if (!(cause instanceof InterruptedException) && running.get()) {
                end = End.FAILED;
                message = cause.toString();
                logger.warn("Mosh output loop failed", cause);
            }
        } finally {
            if (protocolFailure != null) {
                end = End.FAILED;
                message = protocolFailure.toString();
            } else if (end != End.FAILED && logoutRequestedAtMs > 0
                    && System.currentTimeMillis() - logoutRequestedAtMs <= 5000L) {
                end = End.REMOTE_LOGOUT;
            }
            running.set(false);
            protocolThread.interrupt();
            listener.ended(end, message);
        }
    }
}
