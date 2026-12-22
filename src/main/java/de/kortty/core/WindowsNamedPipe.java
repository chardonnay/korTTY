package de.kortty.core;

import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.WinBase;
import com.sun.jna.platform.win32.WinDef;
import com.sun.jna.platform.win32.WinNT;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.ptr.PointerByReference;
import com.sun.jna.win32.StdCallLibrary;
import com.sun.jna.win32.W32APIOptions;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/** Local-only pipe with peer process verification. Never permit the server to impersonate its client. */
final class WindowsNamedPipe implements AutoCloseable {
    private static final Kernel32 KERNEL = Kernel32.INSTANCE;
    private static final int PIPE_NOWAIT = 1;
    private static final int PIPE_REJECT_REMOTE_CLIENTS = 8;
    private static final int FIRST_INSTANCE = 0x80000;
    private static final int ERROR_PIPE_CONNECTED = 535;
    private static final int ERROR_PIPE_LISTENING = 536;
    private static final int ERROR_NO_DATA = 232;
    private static final int ERROR_BROKEN_PIPE = 109;
    private static final int ERROR_PIPE_NOT_CONNECTED = 233;
    private static final int SECURITY_IDENTIFICATION = 0x10000;
    private static final int SECURITY_SQOS_PRESENT = 0x100000;

    interface SecurityApi extends StdCallLibrary {
        SecurityApi INSTANCE = Native.load("Advapi32", SecurityApi.class, W32APIOptions.UNICODE_OPTIONS);
        boolean ConvertStringSecurityDescriptorToSecurityDescriptor(
            String descriptor, int revision, PointerByReference result, IntByReference size);
    }

    private WinNT.HANDLE handle;
    private volatile long readDeadline = Long.MAX_VALUE;

    private WindowsNamedPipe(WinNT.HANDLE handle) {
        this.handle = handle;
    }

    static WindowsNamedPipe server(String name) throws IOException {
        // The authorized peer may run under a different Windows account. The process IDs
        // are checked in both directions before any shell data is accepted.
        PointerByReference descriptor = new PointerByReference();
        if (!SecurityApi.INSTANCE.ConvertStringSecurityDescriptorToSecurityDescriptor(
                "D:P(A;;GA;;;SY)(A;;GA;;;BA)(A;;GRGW;;;AU)", 1, descriptor, null)) {
            throw failure("ConvertStringSecurityDescriptorToSecurityDescriptor");
        }
        try {
            WinBase.SECURITY_ATTRIBUTES attributes = new WinBase.SECURITY_ATTRIBUTES();
            attributes.dwLength = new WinDef.DWORD(attributes.size());
            attributes.lpSecurityDescriptor = descriptor.getValue();
            attributes.bInheritHandle = false;
            WinNT.HANDLE pipe = KERNEL.CreateNamedPipe(name, 3 | FIRST_INSTANCE,
                PIPE_NOWAIT | PIPE_REJECT_REMOTE_CLIENTS, 1, 65536, 65536, 0, attributes);
            if (WinBase.INVALID_HANDLE_VALUE.equals(pipe)) {
                throw failure("CreateNamedPipe");
            }
            return new WindowsNamedPipe(pipe);
        } finally {
            KERNEL.LocalFree(descriptor.getValue());
        }
    }

    static WindowsNamedPipe localAgent() throws IOException {
        String name = System.getenv("SSH_AUTH_SOCK");
        if (name == null || name.isBlank()) name = "//./pipe/openssh-ssh-agent";
        name = name.replace('\\', '/');
        if (!name.startsWith("//./pipe/") || name.length() <= "//./pipe/".length()
                || name.substring("//./pipe/".length()).contains("/")) throw new IOException("SSH agent must use a local named pipe");
        WinNT.HANDLE handle = KERNEL.CreateFile(name.replace('/', '\\'), WinNT.GENERIC_READ | WinNT.GENERIC_WRITE,
            0, null, WinNT.OPEN_EXISTING, SECURITY_SQOS_PRESENT | SECURITY_IDENTIFICATION, null);
        if (WinBase.INVALID_HANDLE_VALUE.equals(handle)) throw failure("OpenSSH agent pipe");
        WindowsNamedPipe pipe = new WindowsNamedPipe(handle);
        if (!KERNEL.SetNamedPipeHandleState(handle, new IntByReference(PIPE_NOWAIT), null, null)) {
            pipe.close();
            throw failure("Configure OpenSSH agent pipe");
        }
        return pipe;
    }

    static WindowsNamedPipe client(String name, long serverPid) throws IOException {
        WinNT.HANDLE pipe = KERNEL.CreateFile(name, WinNT.GENERIC_READ | WinNT.GENERIC_WRITE, 0, null,
            WinNT.OPEN_EXISTING, SECURITY_SQOS_PRESENT | SECURITY_IDENTIFICATION, null);
        if (WinBase.INVALID_HANDLE_VALUE.equals(pipe)) {
            throw failure("Open terminal pipe");
        }
        WindowsNamedPipe result = new WindowsNamedPipe(pipe);
        WinDef.ULONGByReference pid = new WinDef.ULONGByReference();
        if (!KERNEL.GetNamedPipeServerProcessId(pipe, pid) || pid.getValue().longValue() != serverPid) {
            result.close();
            throw new IOException("Terminal pipe server identity mismatch");
        }
        if (!KERNEL.SetNamedPipeHandleState(pipe, new IntByReference(PIPE_NOWAIT), null, null)) {
            result.close();
            throw failure("SetNamedPipeHandleState");
        }
        return result;
    }

    void awaitClient(long workerPid, BooleanSupplier alive) throws IOException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (alive.getAsBoolean() && System.nanoTime() < deadline) {
            synchronized (this) {
                if (handle == null) throw new IOException("Terminal pipe closed");
                if (!KERNEL.ConnectNamedPipe(handle, null)) {
                    int error = KERNEL.GetLastError();
                    if (error != ERROR_PIPE_CONNECTED && error != ERROR_PIPE_LISTENING
                            && error != ERROR_NO_DATA) {
                        throw failure("ConnectNamedPipe");
                    }
                    if (error == ERROR_NO_DATA) KERNEL.DisconnectNamedPipe(handle);
                }
                WinDef.ULONGByReference pid = new WinDef.ULONGByReference();
                if (KERNEL.GetNamedPipeClientProcessId(handle, pid)) {
                    if (pid.getValue().longValue() != workerPid) {
                        throw new IOException("Terminal pipe client identity mismatch");
                    }
                    return;
                }
            }
            pause();
        }
        throw new IOException("Windows terminal worker did not connect");
    }

    void setReadDeadline(long deadline) {
        readDeadline = deadline;
    }

    InputStream input() {
        return new InputStream() {
            @Override
            public int read() throws IOException {
                byte[] one = new byte[1];
                return read(one, 0, 1) < 0 ? -1 : one[0] & 0xff;
            }

            @Override
            public int read(byte[] bytes, int offset, int length) throws IOException {
                if (length == 0) return 0;
                byte[] buffer = new byte[Math.min(length, 65536)];
                while (true) {
                    if (System.nanoTime() >= readDeadline) throw new IOException("Terminal worker timed out");
                    synchronized (WindowsNamedPipe.this) {
                        if (handle == null) return -1;
                        IntByReference count = new IntByReference();
                        if (KERNEL.ReadFile(handle, buffer, buffer.length, count, null)) {
                            if (count.getValue() > 0) {
                                System.arraycopy(buffer, 0, bytes, offset, count.getValue());
                                return count.getValue();
                            }
                        } else {
                            int error = KERNEL.GetLastError();
                            if (error == ERROR_BROKEN_PIPE || error == ERROR_PIPE_NOT_CONNECTED) return -1;
                            if (error != ERROR_NO_DATA) throw failure("Read terminal pipe");
                            // ERROR_NO_DATA also signals a closed peer. Peek distinguishes it
                            // from a connected, currently empty non-blocking pipe.
                            if (availableBytes() < 0) return -1;
                        }
                    }
                    pause();
                }
            }

            private int availableBytes() throws IOException {
                synchronized (WindowsNamedPipe.this) {
                    if (handle == null) return -1;
                    IntByReference count = new IntByReference();
                    if (!KERNEL.PeekNamedPipe(handle, null, 0, null, count, null)) {
                        int error = KERNEL.GetLastError();
                        if (error == ERROR_BROKEN_PIPE || error == ERROR_NO_DATA || error == ERROR_PIPE_NOT_CONNECTED) return -1;
                        throw failure("Peek terminal pipe");
                    }
                    return count.getValue();
                }
            }

            @Override
            public int available() throws IOException {
                return Math.max(0, availableBytes());
            }

            @Override
            public void close() {
                WindowsNamedPipe.this.close();
            }
        };
    }

    OutputStream output() {
        return new OutputStream() {
            @Override
            public void write(int value) throws IOException {
                write(new byte[] {(byte) value}, 0, 1);
            }

            @Override
            public void write(byte[] bytes, int offset, int length) throws IOException {
                int end = offset + length;
                while (offset < end) {
                    byte[] chunk = Arrays.copyOfRange(bytes, offset, Math.min(end, offset + 65536));
                    int written;
                    synchronized (WindowsNamedPipe.this) {
                        if (handle == null) throw new IOException("Terminal pipe closed");
                        IntByReference count = new IntByReference();
                        if (!KERNEL.WriteFile(handle, chunk, chunk.length, count, null)) {
                            throw failure("Write terminal pipe");
                        }
                        written = count.getValue();
                    }
                    offset += written;
                    if (written == 0) pause();
                }
            }

            @Override
            public void close() {
                WindowsNamedPipe.this.close();
            }
        };
    }

    static IOException failure(String operation) {
        return new IOException(operation + " failed (Windows error " + KERNEL.GetLastError() + ")");
    }

    private static void pause() throws IOException {
        try {
            Thread.sleep(10);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted waiting for terminal pipe", e);
        }
    }

    @Override
    public synchronized void close() {
        if (handle != null) {
            KERNEL.CloseHandle(handle);
            handle = null;
        }
    }
}
