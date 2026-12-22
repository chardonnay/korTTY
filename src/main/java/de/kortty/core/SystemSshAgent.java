package de.kortty.core;

import com.sun.jna.Memory;
import com.sun.jna.Pointer;
import com.sun.jna.Structure;
import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinBase;
import com.sun.jna.platform.win32.WinDef;
import org.apache.sshd.agent.SshAgent;
import org.apache.sshd.agent.SshAgentFactory;
import org.apache.sshd.agent.SshAgentServer;
import org.apache.sshd.agent.common.AbstractAgentProxy;
import org.apache.sshd.client.SshClient;
import org.apache.sshd.common.FactoryManager;
import org.apache.sshd.common.channel.ChannelFactory;
import org.apache.sshd.common.session.ConnectionService;
import org.apache.sshd.common.session.Session;
import org.apache.sshd.common.util.buffer.Buffer;
import org.apache.sshd.common.util.buffer.ByteArrayBuffer;
import java.io.DataInputStream;
import java.io.IOException;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.SocketChannel;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/** Read-only SSH authentication agent transport. Agents keep their private keys locally. */
public final class SystemSshAgent extends AbstractAgentProxy {
    public static final String OPENSSH = "AGENT:OPENSSH";
    public static final String PAGEANT = "AGENT:PAGEANT";
    private static final int MAX_PACKET = 1024 * 1024;
    private static final int PAGEANT_SIZE = 8192;
    private final String kind;
    private boolean open = true;

    private SystemSshAgent(String kind) { super(null); this.kind = kind; }
    public static boolean isAgent(String path) { return OPENSSH.equals(path) || PAGEANT.equals(path); }
    public static SystemSshAgent connect(String path) throws IOException {
        if (!isAgent(path)) throw new IOException("Unknown SSH agent type");
        return new SystemSshAgent(path);
    }
    public static void configure(SshClient client, String path) {
        if (!isAgent(path)) return;
        client.setKeyIdentityProvider(org.apache.sshd.common.keyprovider.KeyIdentityProvider.EMPTY_KEYS_PROVIDER);
        client.setHostConfigEntryResolver(org.apache.sshd.client.config.hosts.HostConfigEntryResolver.EMPTY);
        client.setAgentFactory(new SshAgentFactory() {
            public List<ChannelFactory> getChannelForwardingFactories(FactoryManager manager) { return List.of(); }
            public SshAgent createClient(Session session, FactoryManager manager) throws IOException { return connect(path); }
            public SshAgentServer createServer(ConnectionService service) throws IOException { throw new IOException("Agent forwarding is disabled"); }
        });
    }
    @Override public boolean isOpen() { return open; }
    @Override public void close() { open = false; }
    @Override protected Buffer request(Buffer request) throws IOException {
        if (!open) throw new IOException("SSH agent closed");
        byte[] packet = request.getCompactData();
        if (packet.length < 5 || packet.length > MAX_PACKET || (packet[4] != 11 && packet[4] != 13))
            throw new IOException("Only SSH agent identity listing and signing are supported");
        byte[] reply;
        if (PAGEANT.equals(kind)) reply = pageant(packet);
        else if (com.sun.jna.Platform.isWindows()) reply = windows(packet);
        else reply = unix(packet);
        return new ByteArrayBuffer(reply);
    }
    /** Reads the local pipe emitted by Pageant's --openssh-config option for external OpenSSH. */
    public static String pageantIdentityAgent(Path config) throws IOException {
        if (!java.nio.file.Files.isRegularFile(config) || java.nio.file.Files.size(config) > 4096)
            throw new IOException("Start Pageant with --openssh-config ~/.ssh/pageant.conf for external SSH");
        for (String line : java.nio.file.Files.readAllLines(config)) {
            String trimmed = line.strip();
            if (!trimmed.toLowerCase(java.util.Locale.ROOT).startsWith("identityagent ")) continue;
            String pipe = trimmed.substring("identityagent ".length()).strip();
            if (pipe.startsWith("\"") && pipe.endsWith("\"")) pipe = pipe.substring(1, pipe.length() - 1);
            if (pipe.matches("//\\./pipe/pageant\\.[a-zA-Z0-9._@-]+\\.[a-fA-F0-9]{64}")) return pipe;
            throw new IOException("Invalid local Pageant pipe");
        }
        throw new IOException("Pageant IdentityAgent is missing");
    }

    /** A sandboxed worker may only request an SSH public-key authentication signature. */
    static void validateUserAuth(byte[] data, String username, java.security.PublicKey key, String algorithm,
                                 java.security.PublicKey verifiedServerKey) throws IOException {
        try {
            if (data.length > MAX_PACKET) throw new IOException("Invalid SSH signature request");
            Buffer packet = new ByteArrayBuffer(data);
            byte[] sid = packet.getBytes();
            if (sid.length < 20 || sid.length > 128 || packet.getUByte() != 50 || !username.equals(packet.getString())
                || !"ssh-connection".equals(packet.getString())) throw new IOException("Invalid SSH signature request");
            String method = packet.getString();
            boolean hostbound = "publickey-hostbound-v00@openssh.com".equals(method);
            if (!hostbound && !"publickey".equals(method)) throw new IOException("Invalid SSH authentication method");
            if (!packet.getBoolean() || !algorithm.equals(packet.getString())
                || !org.apache.sshd.common.config.keys.KeyUtils.compareKeys(packet.getPublicKey(), key))
                throw new IOException("Invalid SSH signature identity");
            if (hostbound && (verifiedServerKey == null || !org.apache.sshd.common.config.keys.KeyUtils.compareKeys(packet.getPublicKey(), verifiedServerKey)))
                throw new IOException("Invalid host-bound SSH signature request");
            if (packet.available() != 0) throw new IOException("Unexpected SSH signature data");
        } catch (RuntimeException e) { throw new IOException("Invalid SSH signature request", e); }
    }

    private static byte[] windows(byte[] packet) throws IOException {
        try (WindowsNamedPipe pipe = WindowsNamedPipe.localAgent()) {
            pipe.setReadDeadline(System.nanoTime() + TimeUnit.SECONDS.toNanos(30));
            pipe.output().write(packet);
            DataInputStream input = new DataInputStream(pipe.input());
            int length = validLength(input.readInt(), MAX_PACKET);
            byte[] result = input.readNBytes(length);
            if (result.length != length) throw new IOException("Truncated SSH agent reply");
            return result;
        }
    }
    private static byte[] unix(byte[] packet) throws IOException {
        String socket = System.getenv("SSH_AUTH_SOCK");
        if (socket == null || socket.isBlank()) throw new IOException("SSH_AUTH_SOCK is not configured");
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        try (SocketChannel channel = SocketChannel.open(StandardProtocolFamily.UNIX)) {
            channel.configureBlocking(false);
            if (!channel.connect(UnixDomainSocketAddress.of(Path.of(socket)))) {
                while (!channel.finishConnect()) pause(deadline);
            }
            ByteBuffer outgoing = ByteBuffer.wrap(packet);
            while (outgoing.hasRemaining()) if (channel.write(outgoing) == 0) pause(deadline);
            ByteBuffer header = ByteBuffer.allocate(4);
            read(channel, header, deadline);
            ByteBuffer reply = ByteBuffer.allocate(validLength(header.flip().getInt(), MAX_PACKET));
            read(channel, reply, deadline);
            return reply.array();
        }
    }
    private static void read(SocketChannel channel, ByteBuffer buffer, long deadline) throws IOException {
        while (buffer.hasRemaining()) {
            int count = channel.read(buffer);
            if (count < 0) throw new IOException("Truncated SSH agent reply");
            if (count == 0) pause(deadline);
        }
    }
    private static void pause(long deadline) throws IOException {
        if (System.nanoTime() >= deadline) throw new IOException("SSH agent timed out");
        try { Thread.sleep(10); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IOException("SSH agent interrupted", e); }
    }
    private static int validLength(int length, int limit) throws IOException {
        if (length < 1 || length > limit) throw new IOException("Invalid SSH agent packet length");
        return length;
    }
    @Structure.FieldOrder({"dataId", "size", "data"})
    public static final class CopyData extends Structure {
        public com.sun.jna.platform.win32.BaseTSD.ULONG_PTR dataId;
        public int size;
        public Pointer data;
    }
    private static byte[] pageant(byte[] packet) throws IOException {
        if (!com.sun.jna.Platform.isWindows()) throw new IOException("Pageant is available only on Windows");
        if (packet.length > PAGEANT_SIZE) throw new IOException("Pageant request is too large");
        var window = User32.INSTANCE.FindWindow("Pageant", "Pageant");
        if (window == null) throw new IOException("Pageant is not running");
        String name = "PageantRequest" + UUID.randomUUID();
        var mapping = Kernel32.INSTANCE.CreateFileMapping(WinBase.INVALID_HANDLE_VALUE, null, 4, 0, PAGEANT_SIZE, name);
        if (mapping == null || WinBase.INVALID_HANDLE_VALUE.equals(mapping)) throw new IOException("Cannot create Pageant request mapping");
        try {
            Pointer view = Kernel32.INSTANCE.MapViewOfFile(mapping, 2 | 4, 0, 0, PAGEANT_SIZE);
            if (view == null) throw new IOException("Cannot map Pageant request");
            try (Memory label = new Memory(name.length() + 1L)) {
                view.write(0, packet, 0, packet.length);
                label.setString(0, name);
                CopyData data = new CopyData();
                data.dataId = new com.sun.jna.platform.win32.BaseTSD.ULONG_PTR(0x804e50baL);
                data.size = (int) label.size();
                data.data = label;
                data.write();
                WinDef.DWORDByReference result = new WinDef.DWORDByReference();
                var sent = User32.INSTANCE.SendMessageTimeout(window, 0x004a, new WinDef.WPARAM(0),
                    new WinDef.LPARAM(Pointer.nativeValue(data.getPointer())), 2, 30000, result);
                if (sent.longValue() == 0 || result.getValue().longValue() == 0) throw new IOException("Pageant rejected the request");
                int length = validLength(ByteBuffer.wrap(view.getByteArray(0, 4)).getInt(), PAGEANT_SIZE - 4);
                return view.getByteArray(4, length);
            } finally { Kernel32.INSTANCE.UnmapViewOfFile(view); }
        } finally { Kernel32.INSTANCE.CloseHandle(mapping); }
    }
}
