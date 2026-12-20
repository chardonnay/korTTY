package de.kortty.core;

import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.Ole32;
import com.sun.jna.platform.win32.Shell32;
import com.sun.jna.platform.win32.ShellAPI;
import com.sun.jna.platform.win32.WinBase;
import com.sun.jna.platform.win32.WinNT;
import com.sun.jna.platform.win32.WinUser;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.win32.StdCallLibrary;
import com.sun.jna.win32.W32APIOptions;
import de.kortty.core.worker.SessionWorkerProcess;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

/** Starts a private PTY worker with a Windows identity selected for one terminal. */
public final class WindowsLocalShellLauncher {
    public enum Identity {
        CURRENT_USER, ADMINISTRATOR, OTHER_USER
    }

    private WindowsLocalShellLauncher() {
    }

    public static WindowsPtyBridge launch(List<String> command, String directory, Identity identity,
                                          String account, String term, String encoding,
                                          int columns, int rows, java.util.function.BooleanSupplier cancelled) throws IOException {
        if (!LocalShellTtyConnector.isWindows() || identity == Identity.CURRENT_USER) {
            throw new IllegalArgumentException("Windows alternate identity required");
        }
        List<String> worker = SessionWorkerProcess.defaultCommand();
        if (worker == null) throw new IOException("korTTY terminal worker is unavailable");
        // The packaged worker has its own short launcher command. A development JVM may
        // have a class path longer than the Windows process creation command-line limit.
        Path arguments = null;
        try {
            if (System.getProperty("jpackage.app-path") == null) {
                arguments = Files.createTempFile("kortty-pty-", ".args");
                Files.writeString(arguments, worker.subList(1, worker.size()).stream()
                    .map(WindowsLocalShellLauncher::quoteJavaArgumentFile).collect(Collectors.joining("\n")));
                worker = List.of(worker.getFirst(), "@" + arguments);
            }
            return WindowsPtyBridge.start(worker, command, directory, term, encoding, columns, rows,
                argv -> startWorker(argv, identity, account), cancelled);
        } finally {
            // The child JVM has already expanded its argument file before opening the pipes.
            if (arguments != null) {
                try { Files.deleteIfExists(arguments); } catch (IOException e) { arguments.toFile().deleteOnExit(); }
            }
        }
    }

    static NativeWorker startWorker(List<String> argv, Identity identity, String account) throws IOException {
        if (identity == Identity.ADMINISTRATOR) {
            ShellAPI.SHELLEXECUTEINFO info = new ShellAPI.SHELLEXECUTEINFO();
            info.fMask = 0x40 | 0x100 | 0x400; // NOCLOSEPROCESS, NOASYNC, FLAG_NO_UI
            info.lpVerb = "runas";
            info.lpFile = argv.getFirst();
            info.lpParameters = commandLine(argv.subList(1, argv.size()));
            info.lpDirectory = Path.of(System.getenv("SystemRoot"), "System32").toString();
            info.nShow = WinUser.SW_HIDE;
            boolean comInitialized = Ole32.INSTANCE.CoInitializeEx(null,
                Ole32.COINIT_APARTMENTTHREADED | Ole32.COINIT_DISABLE_OLE1DDE).intValue() >= 0;
            try {
                if (!Shell32.INSTANCE.ShellExecuteEx(info) || info.hProcess == null) {
                    throw WindowsNamedPipe.failure("Administrator terminal launch");
                }
                long pid = Integer.toUnsignedLong(Kernel32.INSTANCE.GetProcessId(info.hProcess));
                if (pid == 0) {
                    Kernel32.INSTANCE.CloseHandle(info.hProcess);
                    throw new IOException("Cannot verify the administrator worker identity");
                }
                return new NativeWorker(info.hProcess, pid);
            } finally {
                if (comInitialized) Ole32.INSTANCE.CoUninitialize();
            }
        }
        if (identity == Identity.OTHER_USER) {
            return startAsUser(argv, account);
        }
        throw new IllegalArgumentException("Alternate identity required");
    }

    interface CredentialsApi extends StdCallLibrary {
        CredentialsApi INSTANCE = Native.load("Credui", CredentialsApi.class, W32APIOptions.UNICODE_OPTIONS);
        int CredUIPromptForCredentials(Pointer uiInfo, String target, Pointer reserved, int authError,
            Pointer user, int userSize, Pointer password, int passwordSize, IntByReference save, int flags);
    }

    interface LogonApi extends StdCallLibrary {
        LogonApi INSTANCE = Native.load("Advapi32", LogonApi.class, W32APIOptions.UNICODE_OPTIONS);
        boolean CreateProcessWithLogonW(String user, String domain, Pointer password, int logonFlags,
            String application, Pointer commandLine, int creationFlags, Pointer environment,
            String directory, WinBase.STARTUPINFO startup, WinBase.PROCESS_INFORMATION process);
    }

    private static NativeWorker startAsUser(List<String> argv, String account) throws IOException {
        if (account == null || account.isBlank()) throw new IOException("Windows account required");
        int capacity = 512;
        try (Memory user = new Memory((long) capacity * Native.WCHAR_SIZE);
             Memory password = new Memory((long) capacity * Native.WCHAR_SIZE)) {
            user.clear();
            password.clear();
            if (account.length() >= capacity) throw new IOException("Windows account name is too long");
            user.setWideString(0, account);
            try {
                // Native credential UI, no saved credentials and no password on the command line.
                int result = CredentialsApi.INSTANCE.CredUIPromptForCredentials(null,
                    "korTTY", null, 0, user, capacity, password, capacity, new IntByReference(),
                    0x2 | 0x80 | 0x40000 | 0x100000); // DO_NOT_PERSIST, ALWAYS_SHOW_UI, GENERIC, KEEP_USERNAME
                if (result != 0) throw new IOException("Windows sign-in cancelled or failed (" + result + ")");
                String principal = user.getWideString(0);
                String username = principal;
                String domain = principal.contains("@") ? null : ".";
                int separator = principal.indexOf('\\');
                if (separator >= 0) {
                    domain = principal.substring(0, separator);
                    username = principal.substring(separator + 1);
                }
                String line = commandLine(argv);
                try (Memory mutableLine = new Memory((long) (line.length() + 1) * Native.WCHAR_SIZE)) {
                    mutableLine.setWideString(0, line);
                    WinBase.STARTUPINFO startup = new WinBase.STARTUPINFO();
                    startup.cb = new com.sun.jna.platform.win32.WinDef.DWORD(startup.size());
                    WinBase.PROCESS_INFORMATION process = new WinBase.PROCESS_INFORMATION();
                    if (!LogonApi.INSTANCE.CreateProcessWithLogonW(username, domain, password, 1,
                            argv.getFirst(), mutableLine, 0x08000000, null,
                            Path.of(System.getenv("SystemRoot"), "System32").toString(), startup, process)) {
                        throw WindowsNamedPipe.failure("Windows user sign-in");
                    }
                    Kernel32.INSTANCE.CloseHandle(process.hThread);
                    return new NativeWorker(process.hProcess, process.dwProcessId.longValue());
                }
            } finally {
                password.clear();
                user.clear();
            }
        }
    }

    /** Retains the exact Windows process handle until it exits (PID cannot be reused meanwhile). */
    static final class NativeWorker {
        private final WinNT.HANDLE handle;
        private final long pid;
        private final CompletableFuture<Integer> exit = new CompletableFuture<>();

        NativeWorker(WinNT.HANDLE handle, long pid) {
            this.handle = handle;
            this.pid = pid;
            Thread.ofPlatform().daemon().name("Windows terminal worker monitor").start(() -> {
                Kernel32.INSTANCE.WaitForSingleObject(handle, -1);
                IntByReference code = new IntByReference();
                int value = Kernel32.INSTANCE.GetExitCodeProcess(handle, code) ? code.getValue() : 1;
                synchronized (this) {
                    exit.complete(value);
                    Kernel32.INSTANCE.CloseHandle(handle);
                }
            });
        }

        long pid() { return pid; }
        boolean alive() { return !exit.isDone(); }
        CompletableFuture<Integer> exit() { return exit; }

        synchronized void terminate() {
            if (alive()) Kernel32.INSTANCE.TerminateProcess(handle, 1);
        }
    }

    static String quoteJavaArgumentFile(String argument) {
        return "\"" + argument.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    static String commandLine(List<String> arguments) {
        return arguments.stream().map(WindowsLocalShellLauncher::quoteArgument).collect(Collectors.joining(" "));
    }

    /** Encode one argument for the Windows command-line parser, including quotes and backslashes. */
    static String quoteArgument(String argument) {
        if (!argument.isEmpty() && argument.chars().noneMatch(c -> Character.isWhitespace(c) || c == '"')) {
            return argument;
        }
        StringBuilder quoted = new StringBuilder("\"");
        int backslashes = 0;
        for (char c : argument.toCharArray()) {
            if (c == '\\') {
                backslashes++;
                continue;
            }
            quoted.append("\\".repeat(c == '"' ? backslashes * 2 + 1 : backslashes));
            quoted.append(c);
            backslashes = 0;
        }
        return quoted.append("\\".repeat(backslashes * 2)).append('"').toString();
    }
}
