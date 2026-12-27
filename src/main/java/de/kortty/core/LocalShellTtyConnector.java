package de.kortty.core;

import com.pty4j.PtyProcess;
import com.pty4j.PtyProcessBuilder;
import com.pty4j.WinSize;
import com.sithtermfx.core.util.TermSize;
import de.kortty.model.ConnectionProtocol;
import de.kortty.model.ServerConnection;
import de.kortty.platform.FlatpakSupport;
import de.kortty.shellintegration.ShellIntegrationInjection;
import de.kortty.shellintegration.ShellIntegrationWrapperDirectory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalLong;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Connector that runs a LOCAL shell (no network) inside a pty4j PTY: Windows cmd.exe/PowerShell
 * or, on macOS/Linux, the user's {@code $SHELL}. There is no SSH bootstrap; the process is spawned
 * directly. Mirrors {@link NativeMoshTtyConnector}'s PTY mechanics and additionally implements the
 * shared {@link ObservableTtyConnector} hooks so terminal recording and the AI-agent prompt
 * detection work for local shells just like they do for SSH.
 */
public class LocalShellTtyConnector implements ObservableTtyConnector, de.kortty.isolation.IsolationAware {

    private static final Logger logger = LoggerFactory.getLogger(LocalShellTtyConnector.class);

    private final ServerConnection connection;
    /** UTF-8 unless the connection sets its own encoding; resolved once per connector. */
    private final Charset charset;
    private final AtomicBoolean connected = new AtomicBoolean(false);

    private DisconnectListener disconnectListener;
    private final CopyOnWriteArrayList<DataListener> dataListeners = new CopyOnWriteArrayList<>();
    private final CopyOnWriteArrayList<InputActivityListener> inputActivityListeners = new CopyOnWriteArrayList<>();
    private volatile InputInterceptor inputInterceptor;

    private volatile String startDirectory;
    private volatile PtyProcess ptyProcess;
    private final java.util.concurrent.atomic.AtomicLong closeGeneration = new java.util.concurrent.atomic.AtomicLong();
    private volatile InputStream inputStream;
    private volatile OutputStream outputStream;
    private volatile InputStreamReader reader;
    private volatile Thread monitorThread;

    // Last OS- or prompt-confirmed local path. It deliberately does not expire: on platforms where
    // no live OS query is available (notably Windows), a native directory report or absolute prompt
    // path remains useful until submitted input indicates that the shell may have changed directory.
    private volatile String cachedWorkingDirectory;
    private final AtomicBoolean unresolvedWorkingDirectoryChange = new AtomicBoolean(false);
    private final LocalShellDirectoryChangeTracker directoryChangeTracker =
        new LocalShellDirectoryChangeTracker();
    private final ShellSessionChangeTracker sessionChangeTracker = new ShellSessionChangeTracker();
    // The configured command itself is a remote client (e.g. "ssh user@host"): the shell never
    // runs locally, so local path resolution is wrong for the tab's whole lifetime.
    private volatile boolean remoteClientShell;
    // PowerShell or cmd.exe on Windows: their line editors clear the input line on Escape and
    // know nothing of readline's Ctrl+U, which PSReadLine echoes as a literal "^U".
    private volatile boolean windowsConsoleShell;
    private volatile boolean windowsDirectoryReportEnabled;
    private final WindowsShellDirectoryReport windowsDirectoryReport = new WindowsShellDirectoryReport();
    // The directory a restored session saved for this pane (SessionWorkingDirectory): used by the
    // next connect() instead of the connection's start directory while it still exists.
    private volatile String restoredStartDirectory;
    // Told when a submitted line may have changed the directory (cd, pushd, popd).
    private volatile Runnable workingDirectoryChangeListener;

    private static volatile String cachedLocalHostName;
    private static final AtomicBoolean localHostNameRequested = new AtomicBoolean(false);

    /** Wrapper folders a crash left behind are deleted once they are this old; a shell needs them only to start. */
    private static final Duration STALE_SHELL_INTEGRATION_WRAPPER_AGE = Duration.ofDays(1);
    private static final AtomicBoolean staleShellIntegrationWrappersSwept = new AtomicBoolean(false);

    /** The startup files of korTTY's shell-integration wrapper for this shell; deleted with the connector. */
    private final AtomicReference<ShellIntegrationWrapperDirectory> shellIntegrationWrapper = new AtomicReference<>();
    /** Where wrapper folders are created; null for {@code ~/.kortty/shell-integration}. Tests set their own. */
    private volatile Path shellIntegrationRoot;

    /** The isolation this shell is asked for; set before {@link #connect()}. */
    private volatile de.kortty.isolation.IsolationRequest isolationRequest = de.kortty.isolation.IsolationRequest.NONE;
    /** The isolation the running shell has. */
    private volatile de.kortty.isolation.IsolationReport isolationReport = de.kortty.isolation.IsolationReport.NONE;
    /** The sandboxed shell's own folder (history, temp files); deleted with the connector. */
    private final AtomicReference<Path> sandboxSessionDirectory = new AtomicReference<>();

    public LocalShellTtyConnector(ServerConnection connection) {
        this.connection = connection;
        this.charset = TerminalEncodingSupport.resolveFromSettings(connection);
        directoryChangeTracker.setSubmittedLineListener(
            new LocalShellDirectoryChangeTracker.SubmittedLineListener() {
                @Override
                public void onSubmittedLine(String line) {
                    sessionChangeTracker.onSubmittedLine(line);
                }

                @Override
                public void onEndOfFileOnEmptyLine() {
                    sessionChangeTracker.onEndOfFileOnEmptyLine();
                }
            });
    }

    public ServerConnection getConnection() {
        return connection;
    }

    @Override
    public Charset getCharset() {
        return charset;
    }

    public boolean connect() throws IOException {
        if (connection.getProtocol() != ConnectionProtocol.LOCAL_SHELL) {
            throw new IllegalStateException(
                i18n("localShell.protocolMismatch", i18n("protocol.localShell")));
        }
        long generation = closeGeneration.get();
        try {
            String configuredCommand = connection.getLocalShellCommand();
            List<String> shellCommand = resolveShellCommand(configuredCommand);
            int cols = terminalColumns();
            int rows = terminalRows();

            Map<String, String> env = shellEnvironment(
                System.getenv(), TerminalEmulationSupport.termName(connection), charset);
            windowsDirectoryReportEnabled = configureWindowsDirectoryReport(shellCommand, env);
            windowsDirectoryReport.reset();

            String workingDirectory = restoredOrConfiguredDirectory();
            List<String> launchCommand = shellCommand;
            List<String> forwardedVariables = List.of();
            boolean alternateIdentity = connection.hasAlternateLocalShellIdentity();
            if (alternateIdentity && !isWindows()) {
                throw new IOException("Windows user identity is only available on Windows");
            }
            ShellIntegrationInjection.Plan injection = alternateIdentity ? null
                : prepareShellIntegration(shellCommand, env,
                    (configuredCommand == null || configuredCommand.isBlank()) && FlatpakSupport.isRunningInFlatpak());
            if (injection != null) {
                launchCommand = injection.command();
                env = new HashMap<>(injection.environment());
                forwardedVariables = injection.forwardedVariables();
            }
            List<String> command = FlatpakSupport.hostCommand(launchCommand, workingDirectory, env, forwardedVariables);
            Path wrapperPath = shellIntegrationWrapperPath();
            de.kortty.isolation.sandbox.LocalProcessSandbox.Prepared isolated =
                de.kortty.isolation.sandbox.LocalProcessSandbox.prepare(isolationRequest, command, env,
                    workingDirectory != null ? Path.of(workingDirectory) : Path.of(System.getProperty("user.home")),
                    wrapperPath != null ? List.of(wrapperPath) : List.of());
            command = isolated.command();
            env = isolated.environment();
            isolationReport = isolated.report();
            sandboxSessionDirectory.set(isolated.sessionDirectory());

            // Windows: ConPTY instead of pty4j's default winpty, whose agent drives a hidden console
            // window with window messages; pty4j falls back to winpty if ConPTY cannot start.
            PtyProcessBuilder builder = new PtyProcessBuilder(command.toArray(new String[0]))
                .setEnvironment(env)
                .setInitialColumns(cols)
                .setInitialRows(rows)
                .setConsole(false)
                .setUseWinConPty(true);

            if (workingDirectory != null && !FlatpakSupport.isRunningInFlatpak()) {
                builder.setDirectory(workingDirectory);
            }
            // Freeze the effective spawn directory: the live ServerConnection can be edited while
            // this tab is open, and the existence check above can flip later.
            this.startDirectory = workingDirectory != null ? workingDirectory : System.getProperty("user.dir");
            cachedWorkingDirectory = null;
            unresolvedWorkingDirectoryChange.set(false);
            directoryChangeTracker.reset();
            sessionChangeTracker.reset();
            remoteClientShell = launchesRemoteClient(shellCommand);
            windowsConsoleShell = isWindows() && launchesWindowsConsoleShell(shellCommand);
            directoryChangeTracker.setEscapeClearsLine(windowsConsoleShell);
            requestLocalHostName();

            // Do not log any part of the user-configured command line: it is free-form and may
            // embed credentials in its arguments (e.g. sshpass -p, mysql -p) — CodeQL
            // java/sensitive-log. The argument count is diagnostic enough alongside the
            // display-name log below.
            logger.info("Starting local shell ({}x{}), {} command token(s)", cols, rows, command.size());
            PtyProcess started;
            if (alternateIdentity) {
                // Resolve the default home directory in the worker, under the selected account.
                String requestedDirectory = restoredStartDirectory != null ? restoredStartDirectory
                    : connection.getLocalShellWorkingDirectory();
                WindowsPtyBridge bridge = WindowsLocalShellLauncher.launch(command, requestedDirectory,
                    connection.getLocalShellIdentity(), connection.getLocalShellAccount(),
                    TerminalEmulationSupport.termName(connection), charset.name(), cols, rows,
                    () -> generation != closeGeneration.get());
                started = bridge;
                startDirectory = bridge.startDirectory();
            } else {
                started = builder.start();
            }
            synchronized (this) {
                if (generation != closeGeneration.get()) {
                    started.destroy();
                    throw new IOException("Terminal was closed during connection");
                }
                ptyProcess = started;
                inputStream = started.getInputStream();
                outputStream = started.getOutputStream();
                reader = new InputStreamReader(inputStream, charset);
                connected.set(true);
                startMonitorThread();
            }
            logger.info("Local shell started for {}", connection.getDisplayName());
            return true;
        } catch (de.kortty.isolation.IsolationUnavailableException e) {
            // No connection getter in the log line: see the CodeQL note in SshTtyConnector.connect.
            logger.warn("Local shell not started: {}", e.getMessage());
            close();
            throw e;
        } catch (Exception e) {
            logger.error("Failed to start local shell for {}: {}",
                connection.getDisplayName(), e.getMessage(), e);
            close();
            throw new IOException(i18n("localShell.startFailed", String.valueOf(e.getMessage())), e);
        }
    }

    /**
     * The environment the shell starts with: {@code base} plus {@code TERM}, and a UTF-8
     * {@code LANG} when none is set and the session is UTF-8. With another encoding a missing
     * {@code LANG} stays missing rather than announcing a UTF-8 locale the terminal does not decode.
     */
    static Map<String, String> shellEnvironment(Map<String, String> base, String term, Charset charset) {
        Map<String, String> env = new HashMap<>(base != null ? base : Map.of());
        env.put("TERM", term);
        String lang = env.get("LANG");
        if ((lang == null || lang.isBlank()) && StandardCharsets.UTF_8.equals(charset)) {
            env.put("LANG", "en_US.UTF-8");
        }
        return env;
    }

    static boolean configureWindowsDirectoryReport(List<String> command, Map<String, String> env) {
        if (!isWindows() || command.isEmpty()) return false;
        boolean cmd = "cmd".equals(programName(command));
        boolean gitBash = gitBashRuntimeOfLauncher(command.getFirst()) != null
            || isDirectGitBashRuntime(command.getFirst());
        WindowsShellDirectoryReport.configure(env, cmd, gitBash);
        return cmd || gitBash;
    }

    private static boolean isDirectGitBashRuntime(String executable) {
        try {
            Path runtime = Path.of(executable).toAbsolutePath().normalize();
            Path bin = runtime.getParent();
            Path usr = bin != null ? bin.getParent() : null;
            Path root = usr != null ? usr.getParent() : null;
            return root != null && "bash.exe".equalsIgnoreCase(runtime.getFileName().toString())
                && "bin".equalsIgnoreCase(bin.getFileName().toString())
                && "usr".equalsIgnoreCase(usr.getFileName().toString())
                && Files.isRegularFile(root.resolve("cmd").resolve("git.exe"));
        } catch (InvalidPathException | SecurityException e) {
            return false;
        }
    }

    /**
     * Whether {@code connection} starts its shell with korTTY's shell-integration wrapper: only a
     * local shell connection that opted in, never one shared through Teamwork, and only while
     * <i>Settings → Terminal → Shell integration</i> is on. SSH and Mosh connections never get it;
     * their connectors do not call this at all (commit 05f5a138: an SSH bootstrap caused a duplicate
     * login prompt, and korTTY types nothing into a remote session to set anything up).
     */
    public static boolean wantsShellIntegrationInjection(ServerConnection connection, boolean shellIntegrationEnabled) {
        return shellIntegrationEnabled
            && connection != null
            && connection.getProtocol() == ConnectionProtocol.LOCAL_SHELL
            && !connection.isTeamworkConnection()
            && connection.isShellIntegrationAutoInject();
    }

    /**
     * Whether the local shell {@code configuredCommand} starts (blank for the default shell) can be
     * given korTTY's shell-integration wrapper, for the connection editor. In a Flatpak sandbox the
     * default shell is the host's, which is decided on the host when the shell starts.
     */
    public static ShellIntegrationInjection.Support shellIntegrationSupport(String configuredCommand) {
        if ((configuredCommand == null || configuredCommand.isBlank()) && FlatpakSupport.isRunningInFlatpak()) {
            return ShellIntegrationInjection.Support.SUPPORTED;
        }
        return ShellIntegrationInjection.support(resolveShellCommand(configuredCommand), isWindows());
    }

    /**
     * Writes the shell-integration wrapper for this shell when the connection wants it and the shell
     * supports it, and returns what to start instead; null to start the shell as configured. Never
     * fails the start: when the files cannot be written, the shell starts without them.
     */
    private ShellIntegrationInjection.Plan prepareShellIntegration(List<String> shellCommand,
                                                                   Map<String, String> env,
                                                                   boolean hostDefaultShell) {
        if (!wantsShellIntegrationInjection(connection, globalShellIntegrationEnabled())) {
            return null;
        }
        if (!hostDefaultShell) {
            ShellIntegrationInjection.Support support = ShellIntegrationInjection.support(shellCommand, isWindows());
            if (support != ShellIntegrationInjection.Support.SUPPORTED) {
                // The command line itself is never logged: it may carry credentials.
                logger.info("Starting the local shell without korTTY's shell integration: {}",
                    support == ShellIntegrationInjection.Support.OTHER_SHELL
                        ? "it is not bash, zsh or fish named by a usable path"
                        : "it is started with arguments other than -i, -l and --login");
                return null;
            }
        }
        ShellIntegrationWrapperDirectory directory = null;
        try {
            Path root = shellIntegrationRoot != null
                ? shellIntegrationRoot
                : de.kortty.KorTTYApplication.getConfigDirectory().resolve(ShellIntegrationWrapperDirectory.ROOT_NAME);
            if (staleShellIntegrationWrappersSwept.compareAndSet(false, true)) {
                int stale = ShellIntegrationWrapperDirectory.deleteStale(root, STALE_SHELL_INTEGRATION_WRAPPER_AGE, Instant.now());
                if (stale > 0) {
                    logger.info("Deleted {} shell-integration folder(s) left behind by an earlier run", stale);
                }
            }
            directory = ShellIntegrationWrapperDirectory.create(root);
            java.util.Optional<ShellIntegrationInjection.Plan> plan = hostDefaultShell
                ? ShellIntegrationInjection.planForHostLoginShell(env, directory.shellPath())
                : ShellIntegrationInjection.plan(shellCommand, env, directory.shellPath(), isWindows());
            if (plan.isEmpty()) {
                logger.info("Starting the local shell without korTTY's shell integration: "
                    + "its folder cannot be named in a startup file");
                directory.delete();
                return null;
            }
            directory.write(plan.get().files());
            shellIntegrationWrapper.set(directory);
            logger.info("Starting the local {} with korTTY's shell-integration wrapper",
                plan.get().shell() != null ? plan.get().shell().shellName() + " shell" : "login shell of the host");
            return plan.get();
        } catch (IOException | RuntimeException e) {
            logger.warn("Could not write korTTY's shell-integration wrapper; starting the local shell without it", e);
            if (directory != null) {
                directory.delete();
            }
            return null;
        }
    }

    /** Settings → Terminal → Shell integration; on when the settings cannot be read, its default. */
    private static boolean globalShellIntegrationEnabled() {
        try {
            GlobalSettingsManager gsm = de.kortty.KorTTYApplication.getInstance().getGlobalSettingsManager();
            de.kortty.model.GlobalSettings settings = gsm != null ? gsm.getSettings() : null;
            return settings == null || settings.isShellIntegrationEnabled();
        } catch (RuntimeException e) {
            return true;
        }
    }

    /** Deletes this shell's wrapper folder, if it has one; the shell read it while it started. */
    private void deleteShellIntegrationWrapper() {
        ShellIntegrationWrapperDirectory directory = shellIntegrationWrapper.get();
        if (directory != null && directory.delete()) {
            shellIntegrationWrapper.compareAndSet(directory, null);
        }
    }

    /**
     * Asks for {@code request}'s isolation when the shell next starts: {@link de.kortty.isolation.IsolationLevel#SANDBOX}
     * starts it in the operating-system sandbox. Call before {@link #connect()}.
     */
    public void setIsolationRequest(de.kortty.isolation.IsolationRequest request) {
        this.isolationRequest = request != null ? request : de.kortty.isolation.IsolationRequest.NONE;
    }

    @Override
    public de.kortty.isolation.IsolationReport isolationReport() {
        return isolationReport;
    }

    /** Tests: create wrapper folders in {@code root} instead of {@code ~/.kortty/shell-integration}. */
    void setShellIntegrationRoot(Path root) {
        this.shellIntegrationRoot = root;
    }

    /** Tests: the folder of this shell's wrapper, or null without one. */
    Path shellIntegrationWrapperPath() {
        ShellIntegrationWrapperDirectory directory = shellIntegrationWrapper.get();
        return directory != null ? directory.path() : null;
    }

    /**
     * Resolves the command line to launch. When {@code configuredCommand} is set it is used
     * (quote-aware split into program + args, so paths with spaces survive); otherwise an
     * OS-appropriate default shell is chosen.
     */
    static List<String> resolveShellCommand(String configuredCommand) {
        if (configuredCommand != null && !configuredCommand.isBlank()) {
            List<String> tokens = ServerConnection.tokenizeLocalShellCommand(configuredCommand);
            if (!tokens.isEmpty()) {
                return tokens;
            }
        }
        return defaultShellCommand();
    }

    /** True when running on Windows. */
    public static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    }

    /** Returns the quoted executable path for PowerShell on Linux or macOS when installed. */
    public static String findUnixPowerShellCommand() {
        return findUnixPowerShellCommand(System.getProperty("os.name", ""),
            AiCliProviderRegistry.executableSearchDirectories());
    }

    static String findUnixPowerShellCommand(String osName, List<String> searchDirectories) {
        String os = osName.toLowerCase(Locale.ROOT);
        if (!os.startsWith("linux") && !os.startsWith("mac") && !os.equals("darwin")) {
            return null;
        }
        for (String directory : searchDirectories) {
            try {
                Path candidate = Path.of(directory).resolve("pwsh").toAbsolutePath();
                if (Files.isRegularFile(candidate) && Files.isExecutable(candidate)) {
                    return "\"" + candidate + "\"";
                }
            } catch (InvalidPathException ignored) {
                // Skip malformed PATH entries just as for the Windows shell searches.
            }
        }
        return null;
    }

    /**
     * Returns a ready-to-store command that launches Git Bash as a login shell, or {@code null} when
     * not on Windows or Git Bash is not installed. The path is quoted so spaces are preserved.
     */
    public static String findWindowsGitBashCommand() {
        String path = findWindowsGitBashPath();
        return path != null ? "\"" + path + "\" --login -i" : null;
    }

    /** Locates the Git for Windows {@code bash.exe} in the common install locations, or {@code null}. */
    static String findWindowsGitBashPath() {
        if (!isWindows()) {
            return null;
        }
        List<String> candidates = new ArrayList<>();
        addGitBashCandidate(candidates, System.getenv("ProgramFiles"));
        addGitBashCandidate(candidates, System.getenv("ProgramW6432"));
        addGitBashCandidate(candidates, System.getenv("ProgramFiles(x86)"));
        String localAppData = System.getenv("LOCALAPPDATA");
        if (localAppData != null && !localAppData.isBlank()) {
            candidates.add(localAppData + "\\Programs\\Git\\bin\\bash.exe");
        }
        // Derive from a Git installation already on PATH (…\Git\cmd → …\Git\bin\bash.exe).
        String pathEnv = System.getenv("PATH");
        if (pathEnv != null) {
            for (String dir : pathEnv.split(";")) {
                if (dir == null || dir.isBlank()) {
                    continue;
                }
                File d = new File(dir.trim());
                File sibling = new File(d.getParentFile(), "bin\\bash.exe");
                candidates.add(sibling.getPath());
                candidates.add(new File(d, "bash.exe").getPath());
            }
        }
        for (String candidate : candidates) {
            if (candidate != null && new File(candidate).isFile()) {
                return candidate;
            }
        }
        return null;
    }

    private static void addGitBashCandidate(List<String> candidates, String programDir) {
        if (programDir != null && !programDir.isBlank()) {
            candidates.add(programDir + "\\Git\\bin\\bash.exe");
        }
    }

    /**
     * Returns a ready-to-store command that launches the Cygwin login shell, or {@code null} when not
     * on Windows or Cygwin is not installed. The path is quoted so spaces are preserved.
     */
    public static String findWindowsCygwinCommand() {
        String path = findWindowsCygwinPath();
        return path != null ? "\"" + path + "\" --login -i" : null;
    }

    /** Locates the Cygwin {@code bash.exe} in the common install locations, or {@code null}. */
    static String findWindowsCygwinPath() {
        if (!isWindows()) {
            return null;
        }
        List<String> candidates = new ArrayList<>();
        candidates.add("C:\\cygwin64\\bin\\bash.exe");
        candidates.add("C:\\cygwin\\bin\\bash.exe");
        String sysDrive = System.getenv("SystemDrive");
        if (sysDrive != null && !sysDrive.isBlank()) {
            candidates.add(sysDrive + "\\cygwin64\\bin\\bash.exe");
            candidates.add(sysDrive + "\\cygwin\\bin\\bash.exe");
        }
        for (String candidate : candidates) {
            if (new File(candidate).isFile()) {
                return candidate;
            }
        }
        return null;
    }

    private static volatile Boolean wslDistroAvailable;

    /**
     * Returns the command that launches the default WSL distribution, or {@code null} when not on
     * Windows, {@code wsl.exe} is missing, or no WSL distribution is installed.
     */
    public static String findWindowsWslCommand() {
        if (!isWindows()) {
            return null;
        }
        String wslExe = findWslExe();
        if (wslExe == null || !hasInstalledWslDistro(wslExe)) {
            return null;
        }
        return wslExe;
    }

    static String findWslExe() {
        String systemRoot = System.getenv("SystemRoot");
        if (systemRoot != null && !systemRoot.isBlank()) {
            File f = new File(systemRoot, "System32\\wsl.exe");
            if (f.isFile()) {
                return f.getPath();
            }
        }
        String pathEnv = System.getenv("PATH");
        if (pathEnv != null) {
            for (String dir : pathEnv.split(";")) {
                if (dir == null || dir.isBlank()) {
                    continue;
                }
                File f = new File(dir.trim(), "wsl.exe");
                if (f.isFile()) {
                    return f.getPath();
                }
            }
        }
        return null;
    }

    /**
     * Checks (once, cached) whether at least one WSL distribution is installed by running
     * {@code wsl.exe -l -q} with a short timeout. {@code wsl.exe} ships with Windows even when the
     * feature is unused, so mere presence is not enough — a distribution must actually exist.
     */
    private static boolean hasInstalledWslDistro(String wslExe) {
        Boolean cached = wslDistroAvailable;
        if (cached != null) {
            return cached;
        }
        boolean result = false;
        try {
            Process process = new ProcessBuilder(wslExe, "-l", "-q").start();
            process.getOutputStream().close();
            if (process.waitFor(1200, TimeUnit.MILLISECONDS)) {
                byte[] out = process.getInputStream().readAllBytes();
                // `wsl -l -q` prints distro names in UTF-16LE; strip NULs and check for any content.
                String text = new String(out, java.nio.charset.StandardCharsets.UTF_16LE)
                    .replace("\0", "").trim();
                result = process.exitValue() == 0 && !text.isBlank();
            } else {
                process.destroyForcibly();
            }
        } catch (Exception ignored) {
            // Treat any failure as "no WSL".
        }
        wslDistroAvailable = result;
        return result;
    }

    static List<String> defaultShellCommand() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (os.contains("win")) {
            // PowerShell is the chosen default on Windows.
            return List.of("powershell.exe");
        }
        if (FlatpakSupport.isRunningInFlatpak()) {
            // Resolve $SHELL in the host environment, not in the Freedesktop runtime sandbox.
            return List.of("/bin/sh", "-lc", "exec \"${SHELL:-/bin/sh}\" -l");
        }
        String shell = System.getenv("SHELL");
        if (shell != null && !shell.isBlank()) {
            return List.of(shell);
        }
        if (new File("/bin/zsh").exists()) {
            return List.of("/bin/zsh");
        }
        return List.of("/bin/bash");
    }

    /**
     * Lets the next {@link #connect()} start the shell in {@code directory}, the directory the session
     * snapshot saved for this pane, instead of the connection's start directory. It is checked when
     * the shell starts: a directory that no longer exists is ignored and the shell starts where the
     * connection says. Nothing is typed into the shell. {@code null} clears it.
     */
    public void setRestoredStartDirectory(String directory) {
        this.restoredStartDirectory = directory;
    }

    /**
     * Registers the callback told, on the thread that writes to the shell, when a submitted line may
     * have changed the shell's directory ({@code cd}, {@code pushd}, {@code popd}). It must return at
     * once; {@code null} removes it.
     */
    public void setWorkingDirectoryChangeListener(Runnable listener) {
        this.workingDirectoryChangeListener = listener;
    }

    /** The directory the next shell starts in: the restored one while it exists, else the connection's. */
    String restoredOrConfiguredDirectory() {
        String restored = restoredStartDirectory;
        if (restored != null) {
            String usable = SessionWorkingDirectory.startDirectory(
                ConnectionProtocol.LOCAL_SHELL, restored, java.nio.file.Files::isDirectory);
            if (usable != null) {
                return new File(usable).getAbsolutePath();
            }
            logger.info("The restored working directory of the local shell no longer exists; "
                + "starting in the connection's directory");
        }
        return resolveWorkingDirectory(connection.getLocalShellWorkingDirectory());
    }

    private static String resolveWorkingDirectory(String configured) {
        if (configured != null && !configured.isBlank()) {
            File dir = new File(configured.trim());
            if (dir.isDirectory()) {
                return dir.getAbsolutePath();
            }
            logger.warn("Configured local shell working directory does not exist, "
                + "falling back to the home directory: {}", configured);
        }
        // No usable configured directory: default to the user's home directory so the shell never
        // spawns in "/" (the JVM cwd when the app is launched from the macOS Finder/Dock). A fresh
        // local terminal is expected to open in the user's home, not the filesystem root.
        String home = System.getProperty("user.home");
        if (home != null && !home.isBlank()) {
            File homeDir = new File(home);
            if (homeDir.isDirectory()) {
                return homeDir.getAbsolutePath();
            }
        }
        return null;
    }

    /**
     * The directory the local shell actually started in: the configured start directory when it
     * existed at spawn time, otherwise the JVM's working directory — pty4j spawns the child there
     * when no directory is set on the builder. Captured once in {@link #connect()} so later edits
     * to the connection cannot make it drift; before connect it reflects the current
     * configuration. Used by features that resolve terminal selections against the shell's
     * filesystem (e.g. "Load as text file").
     */
    public String getStartDirectory() {
        String captured = startDirectory;
        if (captured != null) {
            return captured;
        }
        String resolved = resolveWorkingDirectory(connection.getLocalShellWorkingDirectory());
        return resolved != null ? resolved : System.getProperty("user.dir");
    }

    /**
     * The last trusted shell working directory. Deliberately NON-BLOCKING: it never invokes the OS
     * query itself, because run-context capture occurs on the JavaFX application thread. Once a
     * submitted command may have changed directory, the retained cache is hidden until a live
     * refresh or trusted absolute hint confirms the new value.
     */
    @Override
    public String getCurrentWorkingDirectory() {
        return connected.get() && !unresolvedWorkingDirectoryChange.get()
            ? cachedWorkingDirectory
            : null;
    }

    /** Legacy compatibility for existing remote-directory callers. */
    @Override
    public String getCurrentRemoteDirectory() {
        return getCurrentWorkingDirectory();
    }

    /** Performs the potentially blocking OS lookup and refreshes the trusted local-directory cache. */
    @Override
    public String refreshCurrentWorkingDirectory() {
        return readLiveWorkingDirectory();
    }

    /**
     * Reads the shell's live working directory straight from the OS (its PTY process' cwd), so it
     * reflects every {@code cd} the user has run, and refreshes the short cache read by
     * {@link #getCurrentRemoteDirectory()}. This is the ground truth that
     * {@link RemoteTextFileSelectionSupport#resolveLocalFilePath} needs: unlike SSH there is no
     * OSC-7 stream to track, and prompt parsing alone fails whenever the prompt shows only the
     * directory's basename (the macOS zsh default).
     *
     * <p>BLOCKING — on macOS this forks {@code lsof}; call it OFF the JavaFX thread (e.g. from a
     * background load task). CMD and Git Bash on Windows use their last confirmed native prompt
     * report. Returns {@code null} when no current directory is available.</p>
     */
    public String readLiveWorkingDirectory() {
        if (windowsDirectoryReportEnabled) {
            return isForeignSessionSuspected() ? null : getCurrentWorkingDirectory();
        }
        // pty4j owns the sandbox-side flatpak-spawn process; its PID is not the host shell PID.
        // Prompt-derived absolute paths remain available through updateCurrentWorkingDirectoryHint.
        if (FlatpakSupport.isRunningInFlatpak()) {
            return null;
        }
        PtyProcess localPty = ptyProcess;
        if (localPty == null || !connected.get()) {
            return null;
        }
        long pid;
        try {
            pid = localPty.pid();
        } catch (UnsupportedOperationException e) {
            return null;
        }
        String live = normalizeTrustedLocalDirectory(LocalProcessDirectory.read(pid));
        if (live != null) {
            cachedWorkingDirectory = live;
            unresolvedWorkingDirectoryChange.set(false);
        }
        return live;
    }

    /**
     * Accepts a prompt/probe-derived hint only when it names an existing absolute directory in the
     * JVM's local filesystem namespace. This rejects relative prompt fragments and foreign paths
     * such as WSL/Git-Bash POSIX paths on Windows.
     */
    @Override
    public void updateCurrentWorkingDirectoryHint(String directory) {
        String trusted = normalizeTrustedLocalDirectory(directory);
        if (trusted != null) {
            cachedWorkingDirectory = trusted;
            unresolvedWorkingDirectoryChange.set(false);
        }
    }

    /** Legacy compatibility for callers that still use the SSH-oriented method name. */
    @Override
    public void updateCurrentRemoteDirectoryHint(String directory) {
        updateCurrentWorkingDirectoryHint(directory);
    }

    /**
     * True after a submitted command may have changed the shell directory and neither a live OS
     * refresh nor a trusted absolute prompt hint has confirmed the new one yet.
     */
    public boolean hasUnresolvedWorkingDirectoryChange() {
        return unresolvedWorkingDirectoryChange.get();
    }

    /** True for the Windows shells that report a native directory with every prompt. */
    public boolean reportsNativeWorkingDirectory() {
        return windowsDirectoryReportEnabled;
    }

    /** Shared by local agent execution so every local feature applies the same path trust policy. */
    public static String normalizeTrustedLocalDirectory(String directory) {
        if (directory == null || directory.isBlank()) {
            return null;
        }
        try {
            Path path = Path.of(directory.trim());
            if (!path.isAbsolute() || !Files.isDirectory(path)) {
                return null;
            }
            return path.toAbsolutePath().normalize().toString();
        } catch (InvalidPathException | SecurityException e) {
            return null;
        }
    }

    /**
     * On POSIX systems the local shell's home is the user home, which lets the terminal's
     * prompt-based working-directory tracking expand {@code ~}-prefixed prompt paths. On Windows
     * this stays {@code null}: the POSIX-path presets (Git Bash, Cygwin, WSL) have shell-private
     * home directories that do not map onto {@code user.home}.
     */
    @Override
    public String getHomeRemoteDirectory() {
        return isWindows() ? null : System.getProperty("user.home");
    }

    /**
     * True when the local shell has a live command or background job, excluding a persistent
     * shell launcher. Used to decide
     * whether closing the tab needs a confirmation. Best-effort: returns {@code false} if the process
     * tree can't be read.
     */
    public boolean hasRunningChildProcess() {
        PtyProcess localPty = ptyProcess;
        if (localPty == null || !isConnected()) {
            return false;
        }
        try {
            long pid = localPty.pid();
            if (localPty instanceof WindowsPtyBridge bridge) {
                return bridge.hasRunningChildProcess();
            }
            return ProcessHandle.of(pid)
                .map(process -> hasRunningShellChild(process, 0))
                .orElse(false);
        } catch (UnsupportedOperationException | SecurityException e) {
            return false;
        }
    }

    /**
     * Git for Windows starts bin/bash.exe as a persistent launcher of usr/bin/bash.exe.
     * The latter is the interactive shell, so only its own running children (or other
     * children of the launcher) count as commands. A Bash started from inside that shell
     * is still a running child, just like any other process.
     */
    static boolean hasRunningShellChild(ProcessHandle launchedShell, long gitBashRuntimePid) {
        Path gitBashRuntime = isWindows()
            ? gitBashRuntimeOfLauncher(launchedShell.info().command().orElse(null)) : null;
        long runtimePid = gitBashRuntimePid;
        for (ProcessHandle child : launchedShell.children().filter(ProcessHandle::isAlive).toList()) {
            if (child.pid() == gitBashRuntimePid || isGitBashRuntime(child, gitBashRuntime)) {
                runtimePid = child.pid();
                if (child.children().anyMatch(ProcessHandle::isAlive)) {
                    return true;
                }
            } else {
                return true;
            }
        }
        // MSYS may replace a process during exec, leaving the Win32 PPID pointing
        // at a short-lived, already exited intermediary. Its own PPID remains valid.
        return gitBashRuntime != null && runtimePid != 0
            && WindowsGitBashProcessTree.hasChild(gitBashRuntime, runtimePid);
    }

    private static boolean isGitBashRuntime(ProcessHandle child, Path runtime) {
        if (runtime == null) {
            return false;
        }
        try {
            return child.info().command()
                .map(command -> runtime.equals(Path.of(command).toAbsolutePath().normalize()))
                .orElse(false);
        } catch (InvalidPathException | SecurityException e) {
            return false;
        }
    }

    /**
     * Resolve the real Bash PID inside the Windows worker, where the launched account
     * can read its own process images even when korTTY cannot inspect those images.
     * Only wait for a verified Git for Windows launcher to spawn its runtime.
     */
    static long findGitBashRuntimePid(long launcherPid) throws InterruptedException {
        if (!isWindows()) {
            return 0;
        }
        try {
            ProcessHandle launcher = ProcessHandle.of(launcherPid).orElse(null);
            Path runtime = launcher != null
                ? gitBashRuntimeOfLauncher(launcher.info().command().orElse(null)) : null;
            if (runtime == null) {
                return 0;
            }
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(1);
            do {
                long pid = launcher.children().filter(ProcessHandle::isAlive)
                    .filter(child -> isGitBashRuntime(child, runtime))
                    .mapToLong(ProcessHandle::pid).findFirst().orElse(0);
                if (pid != 0) {
                    return pid;
                }
                Thread.sleep(25);
            } while (launcher.isAlive() && System.nanoTime() < deadline);
        } catch (UnsupportedOperationException | SecurityException ignored) {
            // Process inspection is best-effort; do not prevent the terminal from starting.
        }
        return 0;
    }

    private static Path gitBashRuntimeOfLauncher(String executable) {
        if (executable == null || executable.isBlank()) {
            return null;
        }
        try {
            Path launcher = Path.of(executable).toAbsolutePath().normalize();
            Path bin = launcher.getParent();
            if (bin == null || bin.getParent() == null || bin.getFileName() == null
                    || !"bash.exe".equalsIgnoreCase(launcher.getFileName().toString())
                    || !"bin".equalsIgnoreCase(bin.getFileName().toString())) {
                return null;
            }
            Path gitRoot = bin.getParent();
            if (!Files.isRegularFile(gitRoot.resolve("cmd").resolve("git.exe"))) {
                return null;
            }
            return gitRoot.resolve("usr").resolve("bin").resolve("bash.exe");
        } catch (InvalidPathException | SecurityException e) {
            return null;
        }
    }

    /** MSYS exec can orphan a Windows process while retaining its logical Bash parent. */
    public List<Long> gitBashChildPids(long shellPid) {
        PtyProcess local = ptyProcess;
        if (!isWindows() || local == null || local.pid() != shellPid) {
            return List.of();
        }
        ProcessHandle launcher = ProcessHandle.of(shellPid).orElse(null);
        Path runtime = launcher == null ? null : gitBashRuntimeOfLauncher(launcher.info().command().orElse(null));
        if (runtime == null) {
            return List.of();
        }
        long runtimePid = local instanceof WindowsPtyBridge bridge ? bridge.gitBashRuntimePid()
            : launcher.children().filter(child -> isGitBashRuntime(child, runtime))
                .mapToLong(ProcessHandle::pid).findFirst().orElse(0);
        return runtimePid > 0 ? WindowsGitBashProcessTree.childPids(runtime, runtimePid) : List.of();
    }

    /**
     * The process ID of the local shell this connector spawned, for callers that inspect its process
     * tree (coding-agent detection). Non-blocking. Empty under Flatpak (pty4j owns the sandbox-side
     * flatpak-spawn client, whose PID is not the host shell), for tabs whose shell command launches a
     * remote client such as ssh or mosh (the descendants live on another machine), when not connected,
     * or when the platform does not expose the PID. Never exposes the PtyProcess itself.
     */
    public OptionalLong getShellPid() {
        if (FlatpakSupport.isRunningInFlatpak() || remoteClientShell) {
            return OptionalLong.empty();
        }
        PtyProcess localPty = ptyProcess;
        if (localPty == null || !isConnected()) {
            return OptionalLong.empty();
        }
        try {
            return OptionalLong.of(localPty.pid());
        } catch (UnsupportedOperationException | SecurityException e) {
            return OptionalLong.empty();
        }
    }

    @Override
    public boolean isForeignSessionSuspected() {
        return remoteClientShell || sessionChangeTracker.isForeignSessionSuspected();
    }

    @Override
    public void confirmNativeSessionIdentity() {
        // Deliberately does not clear remoteClientShell: a tab whose command IS a remote client
        // never becomes a local session, no matter what the prompt shows.
        sessionChangeTracker.confirmNativeIdentity();
    }

    @Override
    public String getExpectedSessionUser() {
        PtyProcess localPty = ptyProcess;
        return localPty instanceof WindowsPtyBridge bridge ? bridge.username() : System.getProperty("user.name");
    }

    @Override
    public String getExpectedSessionHost() {
        return cachedLocalHostName;
    }

    /**
     * True when the resolved command line launches a remote client (ssh, mosh, telnet, ...) instead
     * of a local shell. Matches the basename of the first token with a {@code .exe} suffix stripped.
     */
    static boolean launchesRemoteClient(List<String> commandTokens) {
        return switch (programName(commandTokens)) {
            case "ssh", "slogin", "sshpass", "autossh", "mosh", "mosh-client", "telnet", "rlogin",
                "plink" -> true;
            default -> false;
        };
    }

    /** True when the resolved command line starts PowerShell or cmd.exe (matched like {@link #launchesRemoteClient}). */
    static boolean launchesWindowsConsoleShell(List<String> commandTokens) {
        return switch (programName(commandTokens)) {
            case "powershell", "pwsh", "cmd" -> true;
            default -> false;
        };
    }

    private static String programName(List<String> commandTokens) {
        if (commandTokens == null || commandTokens.isEmpty()) {
            return "";
        }
        String name = commandTokens.get(0).trim().toLowerCase(Locale.ROOT);
        int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        if (name.endsWith(".exe")) {
            name = name.substring(0, name.length() - ".exe".length());
        }
        return name;
    }

    /**
     * The bytes that discard the shell's pending input line: Escape for PowerShell and cmd.exe on
     * Windows, Ctrl+U (readline's unix-line-discard) for every other shell.
     */
    public byte[] clearInputLineSequence() {
        return windowsConsoleShell ? new byte[] {0x1B} : new byte[] {0x15};
    }

    /** Resolves the local host name once, off the hot path; the getter returns the cached value. */
    private static void requestLocalHostName() {
        if (localHostNameRequested.compareAndSet(false, true)) {
            Thread resolver = new Thread(() -> {
                try {
                    cachedLocalHostName = java.net.InetAddress.getLocalHost().getHostName();
                } catch (Exception e) {
                    cachedLocalHostName = null;
                }
            }, "kortty-local-hostname-resolver");
            resolver.setDaemon(true);
            resolver.start();
        }
    }

    private int terminalColumns() {
        int cols = connection.getSettings() != null ? connection.getSettings().getTerminalColumns() : 0;
        return cols > 0 ? cols : 80;
    }

    private int terminalRows() {
        int rows = connection.getSettings() != null ? connection.getSettings().getTerminalRows() : 0;
        return rows > 0 ? rows : 24;
    }

    public void setDisconnectListener(DisconnectListener disconnectListener) {
        this.disconnectListener = disconnectListener;
    }

    @Override
    public void setDataListener(DataListener listener) {
        dataListeners.clear();
        if (listener != null) {
            dataListeners.add(listener);
        }
    }

    @Override
    public void addDataListener(DataListener listener) {
        if (listener != null) {
            dataListeners.addIfAbsent(listener);
        }
    }

    @Override
    public void removeDataListener(DataListener listener) {
        if (listener != null) {
            dataListeners.remove(listener);
        }
    }

    @Override
    public void addInputActivityListener(InputActivityListener listener) {
        if (listener != null) {
            inputActivityListeners.addIfAbsent(listener);
        }
    }

    @Override
    public void removeInputActivityListener(InputActivityListener listener) {
        if (listener != null) {
            inputActivityListeners.remove(listener);
        }
    }

    @Override
    public void setInputInterceptor(InputInterceptor inputInterceptor) {
        this.inputInterceptor = inputInterceptor;
    }

    private void startMonitorThread() {
        final PtyProcess localPty = ptyProcess;
        if (localPty == null) {
            connected.set(false);
            return;
        }
        monitorThread = new Thread(() -> {
            try {
                int exitCode = localPty.waitFor();
                connected.set(false);
                deleteShellIntegrationWrapper();
                if (disconnectListener != null) {
                    boolean wasError = exitCode != 0;
                    String reason = wasError
                        ? i18n("localShell.disconnectExitCode", exitCode)
                        : i18n("localShell.disconnectNormal");
                    disconnectListener.onDisconnect(reason, wasError);
                }
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            } catch (Throwable t) {
                logger.warn("Local shell monitor thread error, notifying disconnect", t);
                connected.set(false);
                if (disconnectListener != null) {
                    String detail = t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName();
                    disconnectListener.onDisconnect(safeI18nFallback("localShell.disconnectError", detail), true);
                }
            }
        }, "LocalShell-Monitor-" + connection.getDisplayName());
        monitorThread.setDaemon(true);
        monitorThread.start();
    }

    @Override
    public int read(char[] buf, int offset, int length) throws IOException {
        InputStreamReader localReader = reader;
        if (!connected.get() || localReader == null) {
            return -1;
        }
        int count = localReader.read(buf, offset, length);
        if (count > 0) {
            notifyDataRead(new String(buf, offset, count));
        }
        return count;
    }

    private void notifyDataRead(String data) {
        if (windowsDirectoryReportEnabled && !isForeignSessionSuspected()) {
            windowsDirectoryReport.accept(data, directory -> {
                String trusted = normalizeTrustedLocalDirectory(directory);
                if (trusted != null) {
                    boolean changed = !trusted.equals(cachedWorkingDirectory) || unresolvedWorkingDirectoryChange.get();
                    cachedWorkingDirectory = trusted;
                    unresolvedWorkingDirectoryChange.set(false);
                    if (changed) notifyWorkingDirectoryMayHaveChanged();
                }
            });
        }
        for (DataListener dataListener : dataListeners) {
            try {
                dataListener.onData(data);
            } catch (Exception e) {
                logger.warn("Data listener error: {}", e.getMessage());
            }
        }
    }

    @Override
    public void write(byte[] bytes) throws IOException {
        OutputStream localOut = outputStream;
        if (connected.get() && localOut != null) {
            byte[] bytesToWrite = applyInputInterceptor(bytes);
            if (bytesToWrite == null || bytesToWrite.length == 0) {
                return;
            }
            notifyInputActivity(bytesToWrite.length);
            if (directoryChangeTracker.accept(bytesToWrite)) {
                unresolvedWorkingDirectoryChange.set(true);
                notifyWorkingDirectoryMayHaveChanged();
            }
            localOut.write(bytesToWrite);
            localOut.flush();
        }
    }

    private void notifyWorkingDirectoryMayHaveChanged() {
        Runnable listener = workingDirectoryChangeListener;
        if (listener == null) {
            return;
        }
        try {
            listener.run();
        } catch (RuntimeException e) {
            logger.debug("Working directory listener failed: {}", e.getMessage());
        }
    }

    @Override
    public void write(String string) throws IOException {
        if (string == null) {
            return;
        }
        write(string.getBytes(charset));
    }

    private byte[] applyInputInterceptor(byte[] bytes) throws IOException {
        InputInterceptor interceptor = inputInterceptor;
        if (interceptor == null || bytes == null || bytes.length == 0) {
            return bytes;
        }
        return interceptor.intercept(bytes);
    }

    private void notifyInputActivity(int byteCount) {
        for (InputActivityListener listener : inputActivityListeners) {
            try {
                listener.onInputActivity(byteCount);
            } catch (Exception e) {
                logger.warn("Input activity listener error: {}", e.getMessage());
            }
        }
    }

    @Override
    public boolean isConnected() {
        PtyProcess localPty = ptyProcess;
        return connected.get() && localPty != null && localPty.isAlive();
    }

    @Override
    public int waitFor() throws InterruptedException {
        PtyProcess p = ptyProcess;
        if (p == null) {
            return 0;
        }
        return p.waitFor();
    }

    @Override
    public boolean ready() throws IOException {
        InputStream localIn = inputStream;
        return connected.get() && localIn != null && localIn.available() > 0;
    }

    /**
     * Sets the pty's size in cells only. There is no {@code resize(TermSize, PixelSize)}: pty4j
     * 0.12.25 (pinned for notarization) cannot set the pixel size, as its four-argument
     * {@code WinSize} constructor ignores the pixels and the native window-size struct copies only
     * columns and rows.
     */
    @Override
    public void resize(TermSize termSize) {
        PtyProcess localPty = ptyProcess;
        if (connected.get() && localPty != null && localPty.isAlive()) {
            localPty.setWinSize(new WinSize(termSize.getColumns(), termSize.getRows()));
        }
    }

    @Override
    public String getName() {
        return connection.getDisplayName();
    }

    @Override
    public void close() {
        PtyProcess localPty;
        Thread localMonitor;
        synchronized (this) {
            closeGeneration.incrementAndGet();
            connected.set(false);
            localMonitor = monitorThread;
            monitorThread = null;
            localPty = ptyProcess;
            ptyProcess = null;
        }
        directoryChangeTracker.reset();

        // Destroy the shell process FIRST. A terminal reader thread is typically blocked inside a
        // pty read(); closing the input stream before the process exits deadlocks, because the
        // stream's close() waits for that in-flight read, which only returns once the process dies.
        // Killing the process makes the blocked read() return EOF, so the stream closes below (and
        // the caller — possibly the JavaFX thread during tab/window close) never hang.
        if (localPty != null) {
            localPty.destroy();
            try {
                if (!localPty.waitFor(2, TimeUnit.SECONDS)) {
                    localPty.destroyForcibly();
                    localPty.waitFor(2, TimeUnit.SECONDS);
                }
            } catch (InterruptedException e) {
                localPty.destroyForcibly();
                Thread.currentThread().interrupt();
            }
        }
        if (localMonitor != null) {
            localMonitor.interrupt();
        }
        deleteShellIntegrationWrapper();
        de.kortty.isolation.sandbox.SandboxSupport.deleteSessionDirectory(sandboxSessionDirectory.getAndSet(null));

        InputStreamReader localReader = reader;
        InputStream localIn = inputStream;
        OutputStream localOut = outputStream;
        reader = null;
        inputStream = null;
        outputStream = null;

        if (localReader != null) {
            try { localReader.close(); } catch (IOException ignored) {}
        }
        if (localIn != null) {
            try { localIn.close(); } catch (IOException ignored) {}
        }
        if (localOut != null) {
            try { localOut.close(); } catch (IOException ignored) {}
        }
    }

    private static String i18n(String key, Object... args) {
        LanguageManager lm = LanguageManager.getInstance();
        if (lm == null) {
            return formatFallback(key, args);
        }
        String s = lm.getString(key, args);
        if (s != null && !s.isEmpty()) {
            return s;
        }
        return formatFallback(key, args);
    }

    private static String formatFallback(String key, Object... args) {
        if (args == null || args.length == 0) {
            return key;
        }
        StringBuilder sb = new StringBuilder(key);
        for (Object arg : args) {
            sb.append(" ").append(arg);
        }
        return sb.toString();
    }

    /** Null-safe i18n for use in catch blocks where i18n might throw. */
    private static String safeI18nFallback(String key, Object... args) {
        try {
            LanguageManager lm = LanguageManager.getInstance();
            if (lm != null) {
                String s = args == null || args.length == 0 ? lm.getString(key) : lm.getString(key, args);
                if (s != null && !s.isEmpty()) {
                    return s;
                }
            }
        } catch (Throwable ignored) {
        }
        return "Connection ended";
    }
}
