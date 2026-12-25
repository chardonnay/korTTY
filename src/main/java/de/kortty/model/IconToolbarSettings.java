package de.kortty.model;

import jakarta.xml.bind.Unmarshaller;
import jakarta.xml.bind.annotation.XmlAccessType;
import jakarta.xml.bind.annotation.XmlAccessorType;
import jakarta.xml.bind.annotation.XmlAttribute;
import jakarta.xml.bind.annotation.XmlElement;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Persisted toolbar references, never connection credentials. Missing settings use defaults. */
@XmlAccessorType(XmlAccessType.FIELD)
public final class IconToolbarSettings {
    public enum Section { TERMINAL, TOOLS, SETTINGS, CONNECTIONS }
    public enum Kind { ACTION, CONNECTION, GROUP, SEPARATOR }
    private static final String CONNECTION_MANAGER = "menu.connections.manage";
    private static final String LOCAL_SHELL = "toolbar.localShell";
    /** The Windows shells that get their own Terminal buttons, in toolbar order. */
    static final List<String> WINDOWS_SHELLS = List.of("toolbar.powershell", "toolbar.cmd");
    private static final boolean WINDOWS =
        System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("win");

    @XmlAttribute
    private boolean visible = true;
    @XmlAttribute
    private Boolean connectionsVisible;
    @XmlAttribute
    private boolean beginnerMode;
    @XmlAttribute private int terminalWidth;
    @XmlAttribute private int toolsWidth;
    @XmlAttribute private int settingsWidth;

    /** Logical pixels. Zero lets the toolbar choose its own width. */
    public int sectionWidth(Section section) {
        return switch (section) {
            case TERMINAL -> terminalWidth;
            case TOOLS -> toolsWidth;
            case SETTINGS -> settingsWidth;
            case CONNECTIONS -> 0;
        };
    }

    public void setSectionWidth(Section section, int width) {
        int value = Math.max(0, width);
        switch (section) {
            case TERMINAL -> terminalWidth = value;
            case TOOLS -> toolsWidth = value;
            case SETTINGS -> settingsWidth = value;
            case CONNECTIONS -> { /* The separate connection row fills the window. */ }
        }
    }

    @XmlAttribute
    private boolean logfileManagerMigrated = true;
    @XmlAttribute
    private boolean connectionManagerMigrated = true;
    @XmlAttribute
    private boolean windowsShellsMigrated = true;
    @XmlElement(name = "entry")
    private List<Entry> entries = new ArrayList<>();

    public IconToolbarSettings() { }

    public IconToolbarSettings(IconToolbarSettings source) {
        terminalWidth = source.terminalWidth;
        toolsWidth = source.toolsWidth;
        settingsWidth = source.settingsWidth;
        visible = source.visible;
        connectionsVisible = source.isConnectionsVisible();
        beginnerMode = source.beginnerMode;
        logfileManagerMigrated = source.logfileManagerMigrated;
        connectionManagerMigrated = source.connectionManagerMigrated;
        windowsShellsMigrated = source.windowsShellsMigrated;
        entries = new ArrayList<>(source.entries());
    }

    /**
     * Missing XML markers identify layouts saved before the logfile-manager, connection-manager and
     * Windows shell defaults.
     */
    private void beforeUnmarshal(Unmarshaller unmarshaller, Object parent) {
        logfileManagerMigrated = false;
        connectionManagerMigrated = false;
        windowsShellsMigrated = false;
    }

    private void afterUnmarshal(Unmarshaller unmarshaller, Object parent) {
        if (!logfileManagerMigrated) {
            logfileManagerMigrated = true;
            entries = new ArrayList<>(entries());
            if (!containsAction("menu.tools.logfileManager")) {
                int insertionIndex = entries.size();
                for (int index = 0; index < entries.size(); index++) {
                    Entry entry = entries.get(index);
                    if (entry.section != Section.TOOLS) continue;
                    insertionIndex = index + 1;
                    if (entry.kind == Kind.ACTION && "menu.tools.sessionJournals".equals(entry.target)) break;
                }
                entries.add(insertionIndex, Entry.action("menu.tools.logfileManager", Section.TOOLS));
            }
        }
        if (!connectionManagerMigrated) {
            connectionManagerMigrated = true;
            entries = new ArrayList<>(entries());
            if (!containsAction(CONNECTION_MANAGER)) {
                // Leads the Tools section, as in the default layout; without Tools it starts a new one.
                int insertionIndex = entries.size();
                for (int index = 0; index < entries.size(); index++) {
                    if (entries.get(index).section == Section.TOOLS) { insertionIndex = index; break; }
                }
                entries.add(insertionIndex, Entry.action(CONNECTION_MANAGER, Section.TOOLS));
            }
        }
        // Only a Windows host has these shells; elsewhere the marker stays unset until the layout reaches one.
        if (!windowsShellsMigrated && WINDOWS) migrateWindowsShells();
    }

    /**
     * Adds the PowerShell and Command Prompt buttons once: after New local shell, else at the end of
     * Terminal, else as a new Terminal group at the start. A button already placed keeps its place.
     */
    void migrateWindowsShells() {
        windowsShellsMigrated = true;
        entries = new ArrayList<>(entries());
        int insertionIndex = -1;
        for (int index = 0; index < entries.size(); index++) {
            Entry entry = entries.get(index);
            if (entry.section != Section.TERMINAL) continue;
            insertionIndex = index + 1;
            if (entry.kind == Kind.ACTION && LOCAL_SHELL.equals(entry.target)) break;
        }
        if (insertionIndex < 0) insertionIndex = 0;
        for (String shell : WINDOWS_SHELLS) {
            if (containsAction(shell)) continue;
            entries.add(insertionIndex++, Entry.action(shell, Section.TERMINAL));
        }
    }

    private boolean containsAction(String target) {
        return entries.stream().anyMatch(entry -> entry.kind == Kind.ACTION && target.equals(entry.target));
    }

    public boolean isVisible() { return visible; }
    /** Visibility of the action row. Preserve the other row when upgrading an older layout. */
    public void setVisible(boolean value) {
        if (connectionsVisible == null) connectionsVisible = visible;
        visible = value;
    }
    /** Old layouts had a single switch, which applies to both rows until separately changed. */
    public boolean isConnectionsVisible() { return connectionsVisible == null ? visible : connectionsVisible; }
    public void setConnectionsVisible(boolean value) { connectionsVisible = value; }

    public boolean isBeginnerMode() { return beginnerMode; }
    public void setBeginnerMode(boolean value) { beginnerMode = value; }

    /** The reduced toolbar retains the complete saved layout for switching back. */
    public List<Entry> displayedEntries() {
        if (!beginnerMode) return entries();
        return entries().stream().filter(entry -> entry.section() == Section.TERMINAL
            || entry.section() == Section.CONNECTIONS
            || (entry.kind() == Kind.ACTION && (CONNECTION_MANAGER.equals(entry.target())
                || "menu.connections.sftpClient".equals(entry.target())))).toList();
    }

    public List<Entry> entries() {
        if (entries == null) return List.of();
        return entries.stream().filter(Objects::nonNull).filter(Entry::valid).map(Entry::copy).toList();
    }

    public void setEntries(List<Entry> value) {
        entries = value.stream().filter(Objects::nonNull).filter(Entry::valid).map(Entry::copy)
            .collect(java.util.stream.Collectors.toCollection(ArrayList::new));
    }

    /** The default layout for this host: on Windows it includes the PowerShell and Command Prompt buttons. */
    public static IconToolbarSettings defaults() { return defaults(WINDOWS); }

    public static IconToolbarSettings defaults(boolean windows) {
        IconToolbarSettings settings = new IconToolbarSettings();
        settings.entries.add(Entry.action("menu.file.newTab", Section.TERMINAL));
        settings.entries.add(Entry.action(LOCAL_SHELL, Section.TERMINAL));
        if (windows) {
            for (String shell : WINDOWS_SHELLS) settings.entries.add(Entry.action(shell, Section.TERMINAL));
        }
        for (String id : List.of(CONNECTION_MANAGER, "menu.connections.sftpClient", "menu.tools.snippets",
                "menu.tools.sessionJournals", "menu.tools.logfileManager", "menu.tools.aiManager",
                "menu.tools.jobScheduler", "menu.tools.videoManager")) {
            settings.entries.add(Entry.action(id, Section.TOOLS));
        }
        for (String id : List.of("toolbar.settings.font",
                "toolbar.settings.colors", "toolbar.settings.keyboard", "toolbar.settings.logging",
                "toolbar.settings.window", "toolbar.settings.terminal")) {
            settings.entries.add(Entry.action(id, Section.SETTINGS));
        }
        return settings;
    }

    /** Renames exact paths and descendants; similarly prefixed sibling folders are untouched. */
    public IconToolbarSettings renameGroup(String oldPath, String newPath, String separator) {
        IconToolbarSettings result = new IconToolbarSettings(this);
        result.entries.replaceAll(entry -> {
            if (entry.kind != Kind.GROUP) return entry;
            if (entry.target.equals(oldPath) || entry.target.startsWith(oldPath + separator)) {
                return new Entry(entry.id, entry.kind, entry.section, newPath + entry.target.substring(oldPath.length()));
            }
            return entry;
        });
        return result;
    }

    @XmlAccessorType(XmlAccessType.FIELD)
    public static final class Entry {
        @XmlAttribute private String id;
        @XmlAttribute private Kind kind;
        @XmlAttribute private Section section;
        @XmlAttribute private String target;

        public Entry() { }

        private Entry(String id, Kind kind, Section section, String target) {
            this.id = id;
            this.kind = kind;
            this.section = section;
            this.target = target;
        }

        public static Entry create(Kind kind, Section section, String target) {
            Entry entry = new Entry(UUID.randomUUID().toString(), kind, section, target);
            if (!entry.valid()) throw new IllegalArgumentException("Invalid toolbar entry");
            return entry;
        }

        public static Entry action(String target, Section section) {
            return create(Kind.ACTION, section, target);
        }

        public String id() { return id; }
        public Kind kind() { return kind; }
        public Section section() { return section; }
        public String target() { return target; }
        public Entry copy() { return new Entry(id, kind, section, target); }
        public Entry inSection(Section value) { return new Entry(id, kind, value, target); }

        private boolean valid() {
            return id != null && !id.isBlank() && kind != null && section != null
                && (kind == Kind.SEPARATOR || target != null && !target.isBlank())
                && (kind != Kind.CONNECTION && kind != Kind.GROUP || section == Section.CONNECTIONS)
                && (kind != Kind.ACTION || section != Section.CONNECTIONS);
        }
    }
}
