package de.kortty.model;

import jakarta.xml.bind.annotation.*;
import java.util.Objects;
import java.util.UUID;

/**
 * Represents a saved SSH server connection configuration.
 */
@XmlRootElement(name = "connection")
@XmlAccessorType(XmlAccessType.FIELD)
public class ServerConnection {
    
    @XmlAttribute
    private String id;
    
    @XmlElement
    private String name;
    
    @XmlElement
    private String host;
    
    @XmlElement
    private int port = 22;
    
    @XmlElement
    private String username;
    
    @XmlElement
    private String encryptedPassword;
    
    @XmlElement
    private String privateKeyPath;
    
    @XmlElement
    private String privateKeyPassphrase;
    
    @XmlElement
    private AuthMethod authMethod = AuthMethod.PASSWORD;

    @XmlElement
    private ConnectionProtocol protocol = ConnectionProtocol.SSH_TCP;

    /**
     * For LOCAL_SHELL connections: the shell executable/command to run
     * (e.g. "powershell.exe", "cmd.exe", "pwsh.exe", or a full path with arguments).
     * Null = auto-pick the OS default shell.
     */
    @XmlElement
    private String localShellCommand;

    /** For LOCAL_SHELL connections: optional starting directory. Null = process default / home. */
    @XmlElement
    private String localShellWorkingDirectory;

    /** Launch identity is session-only and must never be serialized or exported. */
    private transient de.kortty.core.WindowsLocalShellLauncher.Identity localShellIdentity;
    private transient String localShellAccount;

    /**
     * For LOCAL_SHELL connections: start bash, zsh or fish with korTTY's shell-integration wrapper,
     * which runs the user's own startup files and then the shell-integration snippet. Opt-in; null
     * (written as nothing) means off. Never applies to SSH, Mosh or Teamwork connections: see
     * {@link de.kortty.core.LocalShellTtyConnector#wantsShellIntegrationInjection}. Exports leave it
     * behind and Teamwork files never switch it on, so it is only ever set on the computer the
     * shell runs on.
     */
    @XmlElement
    private Boolean shellIntegrationAutoInject;

    /** For SERIAL connections: port and line settings. Null on every other protocol. */
    @XmlElement(name = "serial")
    private SerialSettings serialSettings;

    @XmlElement
    private ConnectionSettings settings;
    
    @XmlElement
    private WindowGeometry windowGeometry;

    /** Terminal effect plugin selected by default for this connection. */
    @XmlElement
    private String terminalEffectPluginId;

    /** Terminal effect animation speed multiplier for this connection. Null = default. */
    @XmlElement
    private Double terminalEffectAnimationSpeed;

    /**
     * Keyword highlighting rule set this connection's terminal panes show: the id of a built-in or user
     * set, {@code "none"} for explicitly no highlighting, or {@code null} to follow the global default.
     * A pane's own runtime choice still wins; an id that names no set (a set deleted since, or one from
     * a shared teamwork file) is skipped. See {@link de.kortty.core.highlight.TerminalHighlightService}.
     */
    @XmlElement
    private String highlightRuleSetId;

    /**
     * When a paste with line breaks into this connection's terminals asks for confirmation: the
     * {@link de.kortty.paste.PasteWarningMode#id()} {@code off}, {@code unless-bracketed} or {@code always},
     * or {@code null} to follow Settings → Terminal → Paste protection. A value this version does not know
     * also follows the global setting. Resolved by
     * {@link de.kortty.paste.PasteProtectionSettings#resolve}, which lets a teamwork connection only make
     * the warning stricter.
     */
    @XmlElement
    private String pasteWarningMode;

    /**
     * The pause in milliseconds after each line of a paste into this connection's terminals, {@code 0..1000}
     * ({@code 0} pastes at once), or {@code null} to follow Settings → Terminal → Paste protection.
     */
    @XmlElement
    private Integer pasteLineDelayMs;

    /**
     * How far this connection's terminal sessions are kept apart from korTTY and from other sessions: the
     * {@link de.kortty.isolation.IsolationLevel#id()} {@code none}, {@code process} or {@code sandbox}, or
     * {@code null} to follow its folder or Settings → Security → Session isolation. Resolved by
     * {@link de.kortty.isolation.IsolationSettings#resolve}, which lets a teamwork connection only make it
     * stricter and applies the organization's minimum on top.
     */
    @XmlElement
    private String isolationMode;

    /**
     * Whether this connection's sessions are incognito: nothing about them is written down (terminal log,
     * session journal, recording, history, recently closed, session restore). {@code null} or false is a
     * normal session. Ignored for a teamwork connection and when the organization's policy forbids
     * incognito sessions; a log or journal the policy enforces is written regardless.
     */
    @XmlElement
    private Boolean incognito;

    /**
     * Whether risky escape sequences (clipboard writes, non-web links, oversized titles, device control
     * strings) are dropped before the terminal sees them: {@code true} or {@code false}, or {@code null}
     * for automatic, which means on exactly when the session runs in a sandbox.
     */
    @XmlElement
    private Boolean strictTerminalMode;

    /** SithTermFX terminal emulation type stored as enum name. */
    @XmlElement
    private String terminalEmulationType = "XTERM";

    /**
     * Character encoding of this connection's terminal session, e.g. {@code ISO-8859-1}.
     * Null = use the default (Settings → Terminal for SSH, UTF-8 for local shells); Mosh is always
     * UTF-8. See {@link de.kortty.core.TerminalEncodingSupport}.
     */
    @XmlElement
    private String encoding;
    
    @XmlElement
    private String group;

    /** Optional free-text label, independent of the group hierarchy. Null = untagged. */
    @XmlElement
    private String tag;

    /**
     * Color that marks this connection's terminal tabs, as {@code #RRGGBB}; {@code null} = no color
     * of its own. Read through {@link de.kortty.core.ConnectionColorSupport#normalizeHex}, which
     * ignores anything that is not a hex color (the value can come from a shared teamwork file).
     */
    @XmlElement
    private String tabColor;

    /**
     * Per-connection host-key verification override. {@code null} inherits from the group/global
     * setting; {@code true} relaxes to accept-new; {@code false} forces strict verification even if
     * the group or global setting disabled it. See {@link de.kortty.core.HostKeyCheckPolicy}.
     */
    @XmlElement
    private Boolean disableHostKeyCheck;

    @XmlElement
    private int usageCount = 0;
    
    @XmlElement
    private long lastUsed = 0;

    /**
     * Connections per day of the last {@value #USAGE_HISTORY_DAYS} days, {@code yyyy-MM-dd=count} entries
     * joined by {@code ;}: the Connection Manager's usage bars. Usage statistics: never duplicated or exported.
     */
    @XmlElement
    private String usageHistory;

    /** The OS badge shown with this connection: a built-in badge id or {@code custom:<id>}; null for none. */
    @XmlElement
    private String osBadge;
    
    @XmlElement
    private java.util.List<SSHTunnel> sshTunnels = new java.util.ArrayList<>();
    
    @XmlElement
    private JumpServer jumpServer;
    
    @XmlElement
    private String credentialId;  // Reference to StoredCredential
    
    @XmlElement
    private String sshKeyId;  // Reference to SSHKey
    
    @XmlElement
    private TerminalLogConfig logConfig;

    @XmlElement
    private SessionJournalConfig sessionJournalConfig;

    @XmlElement
    private int connectionTimeoutSeconds = 15;  // Default: 15 seconds
    
    @XmlElement
    private int retryCount = 4;  // Default: 4 retry attempts
    
    // Temporary SSH Key settings
    @XmlElement
    private String temporaryKeyContent;  // The SSH key content (not the path)
    
    @XmlElement
    private Long temporaryKeyExpirationMinutes;  // Expiration time in minutes
    
    @XmlElement
    private boolean temporaryKeyPermanent = false;  // Whether temporary key is permanently enabled
    
    // Teamwork: origin and metadata (only used when connection comes from shared source)
    @XmlElement
    private ConnectionSource connectionSource;
    
    @XmlElement
    private String teamworkSourceId;  // ID of TeamworkSourceConfig this connection came from
    
    @XmlElement
    private String teamworkVersionToken;  // ETag, commit hash, or file mtime for conflict detection
    
    /** Optional role from teamwork file: owner, maintainer, reader (for UI / protection). */
    @XmlElement
    private String teamworkRole;

    /** Fixed AI profile for this connection; null = use the default AI profile. */
    @XmlElement
    private String aiProfileId;

    /**
     * KI-Agent design combination agent runs on this connection are shown in (KI-Manager → KI-Agent Design);
     * null = the global default. Own combinations live in the global settings of this machine, so like
     * the AI profile it is not exported.
     */
    @XmlElement
    private String aiAgentDesignId;

    /**
     * Whether the KI-Agent may not execute commands on this connection (e.g. a production system).
     * {@code null} or false leaves the agent available as the global settings allow. Travels with an
     * export, so a shared production connection stays locked on the receiving machine.
     */
    @XmlElement
    private Boolean aiAgentDisabled;

    /** Connection-scoped AI skills (target CONNECTION) assigned to this connection. */
    @XmlElementWrapper(name = "aiSkillIds")
    @XmlElement(name = "skillId")
    private java.util.List<String> aiSkillIds = new java.util.ArrayList<>();

    public ServerConnection() {
        this.id = UUID.randomUUID().toString();
        this.settings = new ConnectionSettings();
        this.logConfig = new TerminalLogConfig();
    }
    
    public ServerConnection(String name, String host, int port, String username) {
        this();
        this.name = name;
        this.host = host;
        this.port = port;
        this.username = username;
    }
    
    /**
     * Creates a shallow copy of the given connection (same id; references to settings, tunnels, etc. are shared).
     * Used when resolving default auth for teamwork connections so the original is not modified.
     * The shared {@link ConnectionSettings} still belong to the stored connection: runtime-only
     * changes (a theme picked from the terminal context menu, zoom) must go to a tab-owned copy,
     * never into {@code getSettings()}, or they reach connections.xml on the next save.
     */
    public static ServerConnection copyForAuth(ServerConnection source) {
        ServerConnection c = new ServerConnection();
        c.localShellIdentity = source.localShellIdentity;
        c.localShellAccount = source.localShellAccount;
        c.id = source.id;
        c.name = source.name;
        c.host = source.host;
        c.port = source.port;
        c.username = source.username;
        c.encryptedPassword = source.encryptedPassword;
        c.privateKeyPath = source.privateKeyPath;
        c.privateKeyPassphrase = source.privateKeyPassphrase;
        c.authMethod = source.authMethod;
        c.protocol = source.protocol;
        c.localShellCommand = source.localShellCommand;
        c.localShellWorkingDirectory = source.localShellWorkingDirectory;
        c.serialSettings = source.serialSettings != null ? new SerialSettings(source.serialSettings) : null;
        c.shellIntegrationAutoInject = source.shellIntegrationAutoInject;
        c.settings = source.settings;
        c.windowGeometry = source.windowGeometry;
        c.terminalEffectPluginId = source.terminalEffectPluginId;
        c.terminalEffectAnimationSpeed = source.terminalEffectAnimationSpeed;
        c.highlightRuleSetId = source.highlightRuleSetId;
        c.pasteWarningMode = source.pasteWarningMode;
        c.pasteLineDelayMs = source.pasteLineDelayMs;
        c.isolationMode = source.isolationMode;
        c.incognito = source.incognito;
        c.aiAgentDisabled = source.aiAgentDisabled;
        c.strictTerminalMode = source.strictTerminalMode;
        c.terminalEmulationType = source.getTerminalEmulationType();
        c.encoding = source.encoding;
        c.group = source.group;
        c.tag = source.tag;
        c.tabColor = source.tabColor;
        c.disableHostKeyCheck = source.disableHostKeyCheck;
        c.usageCount = source.usageCount;
        c.lastUsed = source.lastUsed;
        c.usageHistory = source.usageHistory;
        c.osBadge = source.osBadge;
        c.sshTunnels = source.sshTunnels;
        c.jumpServer = source.jumpServer;
        c.credentialId = source.credentialId;
        c.sshKeyId = source.sshKeyId;
        // Per-connection capture settings are copied rather than shared: editing them on a copy
        // used to reach straight back into the stored connection.
        c.logConfig = source.logConfig != null ? new TerminalLogConfig(source.logConfig) : null;
        c.sessionJournalConfig = source.sessionJournalConfig;
        c.connectionTimeoutSeconds = source.connectionTimeoutSeconds;
        c.retryCount = source.retryCount;
        c.temporaryKeyContent = source.temporaryKeyContent;
        c.temporaryKeyExpirationMinutes = source.temporaryKeyExpirationMinutes;
        c.temporaryKeyPermanent = source.temporaryKeyPermanent;
        c.connectionSource = source.connectionSource;
        c.teamworkSourceId = source.teamworkSourceId;
        c.teamworkVersionToken = source.teamworkVersionToken;
        c.teamworkRole = source.teamworkRole;
        c.aiProfileId = source.aiProfileId;
        c.aiAgentDesignId = source.aiAgentDesignId;
        c.aiSkillIds = source.aiSkillIds;
        return c;
    }

    /**
     * Copy behind the connection manager's Duplicate action: configuration is carried over,
     * while identity (fresh id, name set by the caller), credentials, usage statistics, capture
     * configs, tunnels and teamwork provenance stay behind. Every persisted field must be
     * classified as carried or excluded in ServerConnectionCopyPolicyTest.
     */
    public static ServerConnection copyForDuplicate(ServerConnection source) {
        ServerConnection c = new ServerConnection();
        c.host = source.host;
        c.port = source.port;
        c.username = source.username;
        c.protocol = source.protocol;
        c.localShellCommand = source.localShellCommand;
        c.localShellWorkingDirectory = source.localShellWorkingDirectory;
        c.serialSettings = source.serialSettings != null ? new SerialSettings(source.serialSettings) : null;
        c.shellIntegrationAutoInject = source.shellIntegrationAutoInject;
        c.authMethod = source.authMethod;
        c.privateKeyPath = source.privateKeyPath;
        c.terminalEffectPluginId = source.terminalEffectPluginId;
        c.terminalEffectAnimationSpeed = source.terminalEffectAnimationSpeed;
        c.highlightRuleSetId = source.highlightRuleSetId;
        c.pasteWarningMode = source.pasteWarningMode;
        c.pasteLineDelayMs = source.pasteLineDelayMs;
        c.isolationMode = source.isolationMode;
        c.incognito = source.incognito;
        c.aiAgentDisabled = source.aiAgentDisabled;
        c.strictTerminalMode = source.strictTerminalMode;
        c.terminalEmulationType = source.getTerminalEmulationType();
        c.encoding = source.encoding;
        c.group = source.group;
        c.tag = source.tag;
        c.tabColor = source.tabColor;
        c.osBadge = source.osBadge;
        c.disableHostKeyCheck = source.disableHostKeyCheck;
        c.aiProfileId = source.aiProfileId;
        c.aiAgentDesignId = source.aiAgentDesignId;
        c.setAiSkillIds(source.getAiSkillIds());
        if (source.settings != null) {
            c.settings = new ConnectionSettings(source.settings);
        }
        return c;
    }

    /**
     * Copy written to a connection export: configuration is exported unconditionally, while
     * username, password/credential reference, tunnels and jump server follow the export dialog's
     * checkboxes. Usage statistics, capture configs, temporary keys, AI assignments, teamwork
     * provenance and the local shell's shell-integration wrapper choice never leave the machine.
     * Every persisted field must be classified as carried, conditional or excluded in
     * ServerConnectionCopyPolicyTest.
     */
    public static ServerConnection copyForExport(ServerConnection source, boolean includeUsername,
            boolean includePassword, boolean includeTunnels, boolean includeJumpServer) {
        ServerConnection c = new ServerConnection();
        c.name = source.name;
        c.host = source.host;
        c.port = source.port;
        c.group = source.group;
        c.tag = source.tag;
        c.tabColor = source.tabColor;
        c.osBadge = source.osBadge;
        c.protocol = source.protocol;
        c.localShellCommand = source.localShellCommand;
        c.localShellWorkingDirectory = source.localShellWorkingDirectory;
        c.serialSettings = source.serialSettings != null ? new SerialSettings(source.serialSettings) : null;
        c.authMethod = source.authMethod;
        c.privateKeyPath = source.privateKeyPath;
        c.sshKeyId = source.sshKeyId;
        c.disableHostKeyCheck = source.disableHostKeyCheck;
        c.terminalEffectPluginId = source.terminalEffectPluginId;
        c.terminalEffectAnimationSpeed = source.terminalEffectAnimationSpeed;
        c.highlightRuleSetId = source.highlightRuleSetId;
        c.pasteWarningMode = source.pasteWarningMode;
        c.pasteLineDelayMs = source.pasteLineDelayMs;
        c.isolationMode = source.isolationMode;
        c.incognito = source.incognito;
        c.aiAgentDisabled = source.aiAgentDisabled;
        c.strictTerminalMode = source.strictTerminalMode;
        c.terminalEmulationType = source.getTerminalEmulationType();
        c.encoding = source.encoding;
        c.username = includeUsername ? source.username : "";
        if (includePassword) {
            c.encryptedPassword = source.encryptedPassword;
            c.credentialId = source.credentialId;
        }
        if (includeTunnels && source.sshTunnels != null) {
            c.sshTunnels = new java.util.ArrayList<>(source.sshTunnels);
        }
        if (includeJumpServer && source.jumpServer != null) {
            c.jumpServer = source.jumpServer;
        }
        if (source.settings != null) {
            c.settings = new ConnectionSettings(source.settings);
        }
        return c;
    }

    /**
     * Copy made from a connection read out of an imported korTTY file: it reads back what
     * {@link #copyForExport} writes, so an exported Local Shell or Mosh connection comes back as
     * one, while username, password/credential reference, tunnels and jump server follow the import
     * dialog's checkboxes. The host-key check override is not taken over, and nothing copyForExport
     * leaves behind is read back, even when a file carries it. Every persisted field must be
     * classified as carried, conditional or excluded in ServerConnectionCopyPolicyTest.
     */
    public static ServerConnection copyForImport(ServerConnection source, boolean includeUsername,
            boolean includePassword, boolean includeTunnels, boolean includeJumpServer) {
        ServerConnection c = new ServerConnection();
        c.name = source.name;
        c.host = source.host;
        c.port = source.port;
        c.group = source.group;
        c.tag = source.tag;
        c.tabColor = source.tabColor;
        c.osBadge = source.osBadge;
        c.protocol = source.protocol;
        c.localShellCommand = source.localShellCommand;
        c.localShellWorkingDirectory = source.localShellWorkingDirectory;
        c.serialSettings = source.serialSettings != null ? new SerialSettings(source.serialSettings) : null;
        c.authMethod = source.authMethod;
        c.privateKeyPath = source.privateKeyPath;
        c.sshKeyId = source.sshKeyId;
        c.terminalEffectPluginId = source.terminalEffectPluginId;
        c.terminalEffectAnimationSpeed = source.terminalEffectAnimationSpeed;
        c.highlightRuleSetId = source.highlightRuleSetId;
        c.pasteWarningMode = source.pasteWarningMode;
        c.pasteLineDelayMs = source.pasteLineDelayMs;
        c.isolationMode = source.isolationMode;
        c.incognito = source.incognito;
        c.aiAgentDisabled = source.aiAgentDisabled;
        c.strictTerminalMode = source.strictTerminalMode;
        c.terminalEmulationType = source.getTerminalEmulationType();
        c.encoding = source.encoding;
        c.username = includeUsername ? source.username : "";
        if (includePassword) {
            c.encryptedPassword = source.encryptedPassword;
            c.credentialId = source.credentialId;
        }
        if (includeTunnels && source.sshTunnels != null) {
            c.sshTunnels = new java.util.ArrayList<>(source.sshTunnels);
        }
        if (includeJumpServer && source.jumpServer != null) {
            c.jumpServer = source.jumpServer;
        }
        if (source.settings != null) {
            c.settings = new ConnectionSettings(source.settings);
        }
        return c;
    }

    // Getters and Setters

    public String getId() {
        return id;
    }

    public String getAiProfileId() {
        return aiProfileId;
    }

    public void setAiProfileId(String aiProfileId) {
        this.aiProfileId = aiProfileId;
    }

    /** The connection's own KI-Agent design combination, or {@code null} for the global default. */
    public String getAiAgentDesignId() {
        return aiAgentDesignId;
    }

    public void setAiAgentDesignId(String aiAgentDesignId) {
        this.aiAgentDesignId = aiAgentDesignId != null && !aiAgentDesignId.isBlank() ? aiAgentDesignId.trim() : null;
    }

    /** Whether the KI-Agent is switched off for this connection; see {@link #aiAgentDisabled}. */
    public boolean isAiAgentDisabled() {
        return Boolean.TRUE.equals(aiAgentDisabled);
    }

    /** Switches the KI-Agent off for this connection; false stores nothing, so the file keeps its old form. */
    public void setAiAgentDisabled(boolean aiAgentDisabled) {
        this.aiAgentDisabled = aiAgentDisabled ? Boolean.TRUE : null;
    }

    public java.util.List<String> getAiSkillIds() {
        if (aiSkillIds == null) {
            aiSkillIds = new java.util.ArrayList<>();
        }
        return aiSkillIds;
    }

    public void setAiSkillIds(java.util.List<String> aiSkillIds) {
        this.aiSkillIds = aiSkillIds != null ? new java.util.ArrayList<>(aiSkillIds) : new java.util.ArrayList<>();
    }
    
    public void setId(String id) {
        this.id = id;
    }
    
    public String getName() {
        return name;
    }
    
    public void setName(String name) {
        this.name = name;
    }
    
    public String getHost() {
        return host;
    }
    
    public void setHost(String host) {
        this.host = host;
    }
    
    public int getPort() {
        return port;
    }
    
    public void setPort(int port) {
        this.port = port;
    }
    
    public String getUsername() {
        return username;
    }
    
    public void setUsername(String username) {
        this.username = username;
    }
    
    public String getEncryptedPassword() {
        return encryptedPassword;
    }
    
    public void setEncryptedPassword(String encryptedPassword) {
        this.encryptedPassword = encryptedPassword;
    }
    
    public String getPrivateKeyPath() {
        return privateKeyPath;
    }
    
    public void setPrivateKeyPath(String privateKeyPath) {
        this.privateKeyPath = privateKeyPath;
    }
    
    public String getPrivateKeyPassphrase() {
        return privateKeyPassphrase;
    }
    
    public void setPrivateKeyPassphrase(String privateKeyPassphrase) {
        this.privateKeyPassphrase = privateKeyPassphrase;
    }
    
    public AuthMethod getAuthMethod() {
        return authMethod;
    }
    
    public void setAuthMethod(AuthMethod authMethod) {
        this.authMethod = authMethod;
    }

    public ConnectionProtocol getProtocol() {
        return protocol != null ? protocol : ConnectionProtocol.SSH_TCP;
    }

    public void setProtocol(ConnectionProtocol protocol) {
        this.protocol = protocol != null ? protocol : ConnectionProtocol.SSH_TCP;
    }

    /** True when this connection runs a local shell (no network) instead of SSH/Mosh. */
    public boolean isLocalShell() {
        return getProtocol() == ConnectionProtocol.LOCAL_SHELL;
    }

    /** True when this connection talks to a serial port instead of a host. */
    public boolean isSerial() {
        return getProtocol() == ConnectionProtocol.SERIAL;
    }

    public boolean isTelnet() {
        return getProtocol() == ConnectionProtocol.TELNET;
    }

    public boolean usesSshAuthentication() {
        return getProtocol().usesSshAuthentication();
    }

    /** Whether the connection has a network endpoint governed by server policy. */
    public boolean isNetworkConnection() {
        return !isLocalShell() && !isSerial();
    }

    /** The serial line settings; created on first access so editors can bind to it. */
    public SerialSettings getSerialSettings() {
        if (serialSettings == null) {
            serialSettings = new SerialSettings();
        }
        return serialSettings;
    }

    /** The stored serial settings, or {@code null} when none were ever set (no lazy creation). */
    public SerialSettings serialSettingsOrNull() {
        return serialSettings;
    }

    public void setSerialSettings(SerialSettings serialSettings) {
        this.serialSettings = serialSettings;
    }

    public String getLocalShellCommand() {
        return localShellCommand;
    }

    public void setLocalShellCommand(String localShellCommand) {
        this.localShellCommand = localShellCommand;
    }

    public de.kortty.core.WindowsLocalShellLauncher.Identity getLocalShellIdentity() {
        return localShellIdentity != null ? localShellIdentity
            : de.kortty.core.WindowsLocalShellLauncher.Identity.CURRENT_USER;
    }

    public boolean hasAlternateLocalShellIdentity() {
        return isLocalShell() && getLocalShellIdentity()
            != de.kortty.core.WindowsLocalShellLauncher.Identity.CURRENT_USER;
    }

    public String getLocalShellAccount() {
        return localShellAccount;
    }

    public void setLocalShellIdentity(de.kortty.core.WindowsLocalShellLauncher.Identity identity, String account) {
        this.localShellIdentity = identity;
        this.localShellAccount = account;
    }

    public String getLocalShellWorkingDirectory() {
        return localShellWorkingDirectory;
    }

    public void setLocalShellWorkingDirectory(String localShellWorkingDirectory) {
        this.localShellWorkingDirectory = localShellWorkingDirectory;
    }

    /**
     * Whether this local shell connection starts its shell with korTTY's shell-integration wrapper;
     * the stored choice only. Whether a shell actually gets it is decided at its start.
     */
    public boolean isShellIntegrationAutoInject() {
        return Boolean.TRUE.equals(shellIntegrationAutoInject);
    }

    /** Switches the shell-integration wrapper on or off; off is stored as nothing. */
    public void setShellIntegrationAutoInject(boolean shellIntegrationAutoInject) {
        this.shellIntegrationAutoInject = shellIntegrationAutoInject ? Boolean.TRUE : null;
    }

    public ConnectionSettings getSettings() {
        return settings;
    }
    
    public void setSettings(ConnectionSettings settings) {
        this.settings = settings;
    }
    
    public WindowGeometry getWindowGeometry() {
        return windowGeometry;
    }
    
    public void setWindowGeometry(WindowGeometry windowGeometry) {
        this.windowGeometry = windowGeometry;
    }

    public String getTerminalEffectPluginId() {
        return terminalEffectPluginId;
    }

    public void setTerminalEffectPluginId(String terminalEffectPluginId) {
        this.terminalEffectPluginId = terminalEffectPluginId;
    }

    public Double getTerminalEffectAnimationSpeed() {
        return terminalEffectAnimationSpeed;
    }

    public void setTerminalEffectAnimationSpeed(Double terminalEffectAnimationSpeed) {
        this.terminalEffectAnimationSpeed = terminalEffectAnimationSpeed;
    }

    /**
     * The connection's keyword highlighting rule set as stored: a set id, {@code "none"} for no
     * highlighting, or {@code null} to follow the global default rule set.
     */
    public String getHighlightRuleSetId() {
        return highlightRuleSetId;
    }

    /** Sets the connection's rule set; {@code null} or blank follows the global default. */
    public void setHighlightRuleSetId(String highlightRuleSetId) {
        this.highlightRuleSetId = highlightRuleSetId != null && !highlightRuleSetId.isBlank()
                ? highlightRuleSetId.trim() : null;
    }

    /**
     * When a paste with line breaks into this connection's terminals asks for confirmation, or {@code null}
     * to follow the global paste protection (also for a stored value this version does not know). Read it
     * through {@link de.kortty.paste.PasteProtectionSettings#resolve}, not on its own.
     */
    public de.kortty.paste.PasteWarningMode getPasteWarningMode() {
        return de.kortty.paste.PasteWarningMode.parseId(pasteWarningMode);
    }

    /** Sets when this connection's pastes with line breaks ask; {@code null} follows the global setting. */
    public void setPasteWarningMode(de.kortty.paste.PasteWarningMode pasteWarningMode) {
        this.pasteWarningMode = pasteWarningMode != null ? pasteWarningMode.id() : null;
    }

    /**
     * The pause in milliseconds after each line of a paste into this connection's terminals, clamped to
     * {@code 0..1000} ({@code 0} pastes at once), or {@code null} to follow the global paste protection.
     */
    public Integer getPasteLineDelayMs() {
        return pasteLineDelayMs != null ? de.kortty.paste.PastePacer.clampLineDelayMs(pasteLineDelayMs) : null;
    }

    /** Sets the pause after each pasted line, clamped to {@code 0..1000}; {@code null} follows the global setting. */
    public void setPasteLineDelayMs(Integer pasteLineDelayMs) {
        this.pasteLineDelayMs = pasteLineDelayMs != null
                ? de.kortty.paste.PastePacer.clampLineDelayMs(pasteLineDelayMs) : null;
    }

    /**
     * The isolation level this connection sets for itself, or {@code null} to follow its folder or the
     * global setting; a stored value this version does not know counts as {@code null}.
     */
    public de.kortty.isolation.IsolationLevel getIsolationLevel() {
        return de.kortty.isolation.IsolationLevel.parseId(isolationMode);
    }

    /** Sets this connection's own isolation level; {@code null} follows its folder or the global setting. */
    public void setIsolationLevel(de.kortty.isolation.IsolationLevel level) {
        this.isolationMode = level != null ? level.id() : null;
    }

    /** Whether this connection is marked incognito; see {@link #incognito}. */
    public boolean isIncognito() {
        return Boolean.TRUE.equals(incognito);
    }

    /** Marks this connection incognito; false stores nothing, so the file keeps its old form. */
    public void setIncognito(boolean incognito) {
        this.incognito = incognito ? Boolean.TRUE : null;
    }

    /** This connection's strict terminal mode: true, false, or {@code null} for automatic (on in a sandbox). */
    public Boolean getStrictTerminalMode() {
        return strictTerminalMode;
    }

    /** Sets the strict terminal mode; {@code null} is automatic. */
    public void setStrictTerminalMode(Boolean strictTerminalMode) {
        this.strictTerminalMode = strictTerminalMode;
    }

    public String getTerminalEmulationType() {
        return terminalEmulationType != null && !terminalEmulationType.isBlank()
                ? terminalEmulationType
                : "XTERM";
    }

    public void setTerminalEmulationType(String terminalEmulationType) {
        this.terminalEmulationType = terminalEmulationType;
    }

    /** The per-connection terminal encoding, or {@code null} to use the default. */
    public String getEncoding() {
        return encoding;
    }

    /** Sets the per-connection terminal encoding; {@code null} or blank uses the default. */
    public void setEncoding(String encoding) {
        this.encoding = encoding != null && !encoding.isBlank() ? encoding.trim() : null;
    }
    
    public String getGroup() {
        return group;
    }
    
    public void setGroup(String group) {
        this.group = group;
    }

    public String getTag() {
        return tag;
    }

    public java.util.List<String> getTags() {
        return ConnectionTagFilter.tags(tag);
    }

    public void setTag(String tag) {
        this.tag = tag;
    }

    /** The color that marks this connection's terminal tabs as stored; {@code null} when it has none. */
    public String getTabColor() {
        return tabColor;
    }

    public void setTabColor(String tabColor) {
        this.tabColor = tabColor;
    }

    /** {@code null} = inherit, {@code true} = don't verify (accept-new), {@code false} = force strict. */
    public Boolean getDisableHostKeyCheck() {
        return disableHostKeyCheck;
    }

    public void setDisableHostKeyCheck(Boolean disableHostKeyCheck) {
        this.disableHostKeyCheck = disableHostKeyCheck;
    }
    
    public String getDisplayName() {
        if (name != null && !name.isBlank()) {
            return name;
        }
        if (isLocalShell()) {
            return localShellDisplayLabel();
        }
        if (isSerial()) {
            return serialDisplayLabel();
        }
        return isTelnet() ? telnetEndpoint() : username + "@" + host;
    }

    public String telnetEndpoint() {
        String address = java.util.Objects.toString(host, "");
        if (address.contains(":") && !address.startsWith("[")) {
            address = "[" + address + "]";
        }
        return address + ":" + port;
    }

    /** {@code COM3 @ 115200} for a serial connection without a name; the bare rate when no port is set. */
    public String serialDisplayLabel() {
        SerialSettings serial = serialSettings != null ? serialSettings : new SerialSettings();
        String port = serial.getPortName();
        return (port != null ? port : "Serial") + " @ " + serial.getBaudRate();
    }

    /**
     * Human-readable label for a local-shell connection with no explicit name:
     * the configured shell's base name, or a generic fallback.
     */
    public String localShellDisplayLabel() {
        java.util.List<String> commandWords = tokenizeLocalShellCommand(localShellCommand);
        if (!commandWords.isEmpty()) {
            String baseName = commandWords.get(0)
                .replace('\\', '/')
                .replaceAll(".*/", "");
            if (!baseName.isBlank()) {
                return baseName;
            }
        }
        return "Local Shell";
    }

    /**
     * Splits a local-shell command line into program + arguments, honoring double quotes so that
     * executable paths containing spaces (e.g. {@code "C:\Program Files\Git\bin\bash.exe" --login -i})
     * are kept intact. Unquoted runs of non-space characters become individual tokens.
     */
    public static java.util.List<String> tokenizeLocalShellCommand(String command) {
        java.util.List<String> words = new java.util.ArrayList<>();
        if (command == null || command.isBlank()) {
            return words;
        }
        java.util.regex.Matcher matcher =
            java.util.regex.Pattern.compile("\"([^\"]*)\"|(\\S+)").matcher(command.trim());
        while (matcher.find()) {
            String word = matcher.group(1) != null ? matcher.group(1) : matcher.group(2);
            if (word != null && !word.isEmpty()) {
                words.add(word);
            }
        }
        return words;
    }
    
    /**
     * Checks if this is a placeholder connection for an empty group.
     * Placeholder connections are used to make empty groups visible in the tree view.
     */
    public boolean isPlaceholder() {
        return "placeholder".equals(host) &&
               name != null &&
               name.startsWith("(Ordner:");
    }
    
    /**
     * Returns true if this connection comes from a teamwork (shared) source.
     * Teamwork connections must use credentialId/sshKeyId only; no inline secrets.
     */
    public boolean isTeamworkConnection() {
        return connectionSource == ConnectionSource.TEAMWORK;
    }
    
    public ConnectionSource getConnectionSource() {
        return connectionSource;
    }
    
    public void setConnectionSource(ConnectionSource connectionSource) {
        this.connectionSource = connectionSource;
    }
    
    public String getTeamworkSourceId() {
        return teamworkSourceId;
    }
    
    public void setTeamworkSourceId(String teamworkSourceId) {
        this.teamworkSourceId = teamworkSourceId;
    }
    
    public String getTeamworkVersionToken() {
        return teamworkVersionToken;
    }
    
    public void setTeamworkVersionToken(String teamworkVersionToken) {
        this.teamworkVersionToken = teamworkVersionToken;
    }
    
    public String getTeamworkRole() {
        return teamworkRole;
    }
    
    public void setTeamworkRole(String teamworkRole) {
        this.teamworkRole = teamworkRole;
    }
    
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        ServerConnection that = (ServerConnection) o;
        return Objects.equals(id, that.id);
    }
    
    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
    
    @Override
    public String toString() {
        return "ServerConnection{" +
                "id='" + id + '\'' +
                ", name='" + name + '\'' +
                ", host='" + host + '\'' +
                ", port=" + port +
                ", username='" + username + '\'' +
                '}';
    }

    
    public int getUsageCount() {
        return usageCount;
    }
    
    public void setUsageCount(int usageCount) {
        this.usageCount = usageCount;
    }
    
    public String getCredentialId() {
        return credentialId;
    }
    
    public void setCredentialId(String credentialId) {
        this.credentialId = credentialId;
    }
    
    public String getSshKeyId() {
        return sshKeyId;
    }
    
    public void setSshKeyId(String sshKeyId) {
        this.sshKeyId = sshKeyId;
    }
    
    public void incrementUsageCount() {
        this.usageCount++;
        this.lastUsed = System.currentTimeMillis();
        this.usageHistory = withUsageOn(usageHistory, java.time.LocalDate.now(), USAGE_HISTORY_DAYS);
    }

    /** How many days {@link #usageHistory} keeps. */
    public static final int USAGE_HISTORY_DAYS = 30;

    /** Connections on each of the {@code days} days up to and including {@code today}, oldest first. */
    public int[] getUsageByDay(java.time.LocalDate today, int days) {
        java.util.Map<java.time.LocalDate, Integer> counts = parseUsageHistory(usageHistory);
        int[] result = new int[Math.max(0, days)];
        for (int i = 0; i < result.length; i++) {
            result[i] = counts.getOrDefault(today.minusDays(result.length - 1 - i), 0);
        }
        return result;
    }

    public String getUsageHistory() {
        return usageHistory;
    }

    public void setUsageHistory(String usageHistory) {
        this.usageHistory = usageHistory;
    }

    /** {@code history} with one more connection on {@code day}, without the days older than {@code keepDays}. */
    static String withUsageOn(String history, java.time.LocalDate day, int keepDays) {
        java.util.Map<java.time.LocalDate, Integer> counts = parseUsageHistory(history);
        counts.merge(day, 1, Integer::sum);
        java.time.LocalDate oldest = day.minusDays(keepDays - 1L);
        StringBuilder out = new StringBuilder();
        for (java.util.Map.Entry<java.time.LocalDate, Integer> entry : counts.entrySet()) {
            if (!entry.getKey().isBefore(oldest)) {
                out.append(out.length() > 0 ? ";" : "").append(entry.getKey()).append('=').append(entry.getValue());
            }
        }
        return out.toString();
    }

    /** The day counts of a stored history; entries this version cannot read are skipped. */
    static java.util.SortedMap<java.time.LocalDate, Integer> parseUsageHistory(String history) {
        java.util.SortedMap<java.time.LocalDate, Integer> counts = new java.util.TreeMap<>();
        if (history == null || history.isBlank()) {
            return counts;
        }
        for (String part : history.split(";")) {
            int equals = part.indexOf('=');
            if (equals <= 0) {
                continue;
            }
            try {
                counts.merge(java.time.LocalDate.parse(part.substring(0, equals).trim()),
                    Math.max(0, Integer.parseInt(part.substring(equals + 1).trim())), Integer::sum);
            } catch (RuntimeException e) {
                // a damaged entry costs only its own day
            }
        }
        return counts;
    }

    public String getOsBadge() {
        return osBadge;
    }

    public void setOsBadge(String osBadge) {
        this.osBadge = osBadge != null && !osBadge.isBlank() ? osBadge : null;
    }
    
    public long getLastUsed() {
        return lastUsed;
    }
    
    public void setLastUsed(long lastUsed) {
        this.lastUsed = lastUsed;
    }
    
    public java.util.List<SSHTunnel> getSshTunnels() {
        return sshTunnels;
    }
    
    public void setSshTunnels(java.util.List<SSHTunnel> sshTunnels) {
        this.sshTunnels = sshTunnels;
    }
    
    public JumpServer getJumpServer() {
        return jumpServer;
    }
    
    public void setJumpServer(JumpServer jumpServer) {
        this.jumpServer = jumpServer;
    }
    
    public TerminalLogConfig getLogConfig() {
        if (logConfig == null) {
            logConfig = new TerminalLogConfig();
        }
        return logConfig;
    }
    
    public void setLogConfig(TerminalLogConfig logConfig) {
        this.logConfig = logConfig;
    }

    public SessionJournalConfig getSessionJournalConfig() {
        if (sessionJournalConfig == null) {
            sessionJournalConfig = new SessionJournalConfig();
        }
        return sessionJournalConfig;
    }

    public void setSessionJournalConfig(SessionJournalConfig sessionJournalConfig) {
        this.sessionJournalConfig = sessionJournalConfig;
    }
    
    public int getConnectionTimeoutSeconds() {
        return connectionTimeoutSeconds;
    }
    
    public void setConnectionTimeoutSeconds(int connectionTimeoutSeconds) {
        this.connectionTimeoutSeconds = connectionTimeoutSeconds;
    }
    
    public int getRetryCount() {
        return retryCount;
    }
    
    public void setRetryCount(int retryCount) {
        this.retryCount = retryCount;
    }
    
    public String getTemporaryKeyContent() {
        return temporaryKeyContent;
    }
    
    public void setTemporaryKeyContent(String temporaryKeyContent) {
        this.temporaryKeyContent = temporaryKeyContent;
    }
    
    public Long getTemporaryKeyExpirationMinutes() {
        return temporaryKeyExpirationMinutes;
    }
    
    public void setTemporaryKeyExpirationMinutes(Long temporaryKeyExpirationMinutes) {
        this.temporaryKeyExpirationMinutes = temporaryKeyExpirationMinutes;
    }
    
    public boolean isTemporaryKeyPermanent() {
        return temporaryKeyPermanent;
    }
    
    public void setTemporaryKeyPermanent(boolean temporaryKeyPermanent) {
        this.temporaryKeyPermanent = temporaryKeyPermanent;
    }
}
