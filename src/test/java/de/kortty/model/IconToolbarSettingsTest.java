package de.kortty.model;

import de.kortty.model.IconToolbarSettings.Entry;
import de.kortty.model.IconToolbarSettings.Kind;
import de.kortty.model.IconToolbarSettings.Section;
import jakarta.xml.bind.JAXBContext;
import java.io.StringReader;
import java.io.StringWriter;
import java.util.List;
import org.testng.annotations.Test;
import static com.google.common.truth.Truth.assertThat;

public class IconToolbarSettingsTest {
    @Test
    void sectionWidthsSurviveCopyAndXmlReload() throws Exception {
        var settings = new GlobalSettings();
        var layout = settings.getIconToolbar();
        assertThat(layout.sectionWidth(Section.TOOLS)).isEqualTo(0);
        layout.setSectionWidth(Section.TOOLS, 430);
        layout.setSectionWidth(Section.SETTINGS, 185);
        settings.setIconToolbar(layout);
        layout.setSectionWidth(Section.TOOLS, 0);
        var restored = roundTrip(settings).getIconToolbar();
        assertThat(restored.sectionWidth(Section.TOOLS)).isEqualTo(430);
        assertThat(restored.sectionWidth(Section.SETTINGS)).isEqualTo(185);
        assertThat(restored.sectionWidth(Section.TERMINAL)).isEqualTo(0);
    }

    @Test
    void defaultLayoutMatchesApprovedGroupsAndOrder() {
        var entries = IconToolbarSettings.defaults(false).entries();
        assertThat(entries.stream().map(Entry::target).toList()).containsExactly(
            "menu.file.newTab", "toolbar.localShell",
            "menu.connections.manage", "menu.connections.sftpClient", "menu.tools.snippets", "menu.tools.sessionJournals",
            "menu.tools.logfileManager", "menu.tools.aiManager", "menu.tools.jobScheduler", "menu.tools.videoManager",
            "toolbar.settings.font", "toolbar.settings.colors", "toolbar.settings.keyboard",
            "toolbar.settings.logging", "toolbar.settings.window", "toolbar.settings.terminal").inOrder();
        assertThat(entries.subList(0, 2).stream().map(Entry::section).toList())
            .containsExactly(Section.TERMINAL, Section.TERMINAL);
        assertThat(entries.subList(2, 10).stream().map(Entry::section).distinct().toList())
            .containsExactly(Section.TOOLS);
        assertThat(entries.subList(10, 16).stream().map(Entry::section).distinct().toList())
            .containsExactly(Section.SETTINGS);
    }

    @Test
    void iconSizeUsesCompatibleDefaultsAndPersistsIndependentlyOfLayout() throws Exception {
        var context = JAXBContext.newInstance(GlobalSettings.class);
        var legacy = (GlobalSettings) context.createUnmarshaller().unmarshal(new StringReader("<globalSettings/>"));
        assertThat(legacy.getToolbarIconSize()).isEqualTo(24);
        for (int size : List.of(16, 24, 32, 64)) {
            legacy.setToolbarIconSize(size);
            assertThat(roundTrip(legacy).getToolbarIconSize()).isEqualTo(size);
            assertThat(legacy.getIconToolbar().entries()).hasSize(IconToolbarSettings.defaults().entries().size());
        }
        legacy.setToolbarIconSize(0);
        assertThat(legacy.getToolbarIconSize()).isEqualTo(16);
        legacy.setToolbarIconSize(1000);
        assertThat(legacy.getToolbarIconSize()).isEqualTo(64);
        var invalid = (GlobalSettings) context.createUnmarshaller().unmarshal(new StringReader(
            "<globalSettings><toolbarIconSize>999</toolbarIconSize></globalSettings>"));
        assertThat(invalid.getToolbarIconSize()).isEqualTo(24);
    }

    @Test
    void oldConfigurationUsesVisibleDefaultsButExplicitEmptySurvivesRestart() throws Exception {
        var context = JAXBContext.newInstance(GlobalSettings.class);
        GlobalSettings old = (GlobalSettings) context.createUnmarshaller().unmarshal(new StringReader("<globalSettings/>"));
        assertThat(old.getIconToolbar().isVisible()).isTrue();
        assertThat(old.getIconToolbar().isConnectionsVisible()).isTrue();
        assertThat(old.getIconToolbar().entries()).hasSize(IconToolbarSettings.defaults().entries().size());
        assertThat(old.getIconToolbar().entries().stream().map(Entry::target).toList())
            .doesNotContain("menu.settings.global");
        old.setIconToolbar(new IconToolbarSettings());
        GlobalSettings restored = roundTrip(old);
        assertThat(restored.getIconToolbar().entries()).isEmpty();
        assertThat(restored.getIconToolbar().isVisible()).isTrue();
    }

    @Test
    void rowVisibilityIsIndependentAndSurvivesRoundTrip() throws Exception {
        for (boolean actions : List.of(false, true)) {
            for (boolean connections : List.of(false, true)) {
                var toolbar = IconToolbarSettings.defaults();
                toolbar.setVisible(actions);
                toolbar.setConnectionsVisible(connections);
                GlobalSettings global = new GlobalSettings();
                global.setIconToolbar(toolbar);
                var restored = roundTrip(global).getIconToolbar();
                assertThat(restored.isVisible()).isEqualTo(actions);
                assertThat(restored.isConnectionsVisible()).isEqualTo(connections);
            }
        }
    }

    @Test
    void legacyVisibilityAppliesToBothRowsUntilOneIsChanged() throws Exception {
        for (boolean visible : List.of(false, true)) {
            String xml = "<globalSettings><iconToolbar visible=\"" + visible + "\"/></globalSettings>";
            var global = (GlobalSettings) JAXBContext.newInstance(GlobalSettings.class)
                .createUnmarshaller().unmarshal(new StringReader(xml));
            var toolbar = global.getIconToolbar();
            assertThat(toolbar.isVisible()).isEqualTo(visible);
            assertThat(toolbar.isConnectionsVisible()).isEqualTo(visible);
            toolbar.setVisible(!visible);
            assertThat(toolbar.isConnectionsVisible()).isEqualTo(visible);
            toolbar.setConnectionsVisible(!visible);
            assertThat(toolbar.isVisible()).isEqualTo(!visible);
        }
    }

    @Test
    void referencesOrderingAndVisibilityRoundTripWithoutCredentials() throws Exception {
        var toolbar = new IconToolbarSettings();
        toolbar.setVisible(false);
        toolbar.setEntries(List.of(Entry.create(Kind.GROUP, Section.CONNECTIONS, "Work/Prod"),
            Entry.action("toolbar.localShell", Section.TERMINAL),
            Entry.create(Kind.CONNECTION, Section.CONNECTIONS, "server-id"),
            Entry.create(Kind.SEPARATOR, Section.SETTINGS, "")));
        GlobalSettings settings = new GlobalSettings();
        settings.setIconToolbar(toolbar);
        var restored = roundTrip(settings).getIconToolbar();
        assertThat(restored.isVisible()).isFalse();
        assertThat(restored.entries().stream().map(Entry::target).toList())
            .containsExactly("Work/Prod", "toolbar.localShell", "server-id", "").inOrder();
        assertThat(restored.entries().stream().map(Entry::id).toList())
            .containsExactlyElementsIn(toolbar.entries().stream().map(Entry::id).toList()).inOrder();
    }

    @Test
    void modifyingRetrievedSettingsDoesNotLeakIntoStoredSettings() {
        GlobalSettings global = new GlobalSettings();
        global.setIconToolbar(IconToolbarSettings.defaults());
        var editing = global.getIconToolbar();
        editing.setEntries(List.of());
        editing.setVisible(false);
        assertThat(global.getIconToolbar().entries()).hasSize(IconToolbarSettings.defaults().entries().size());
        assertThat(global.getIconToolbar().isVisible()).isTrue();
    }

    @Test
    void renameMovesGroupAndDescendantsButNeverSimilarlyNamedSiblingOrServerId() {
        var toolbar = new IconToolbarSettings();
        toolbar.setEntries(List.of(Entry.create(Kind.GROUP, Section.CONNECTIONS, "Work/Prod"),
            Entry.create(Kind.GROUP, Section.CONNECTIONS, "Work/Prod/Web"),
            Entry.create(Kind.GROUP, Section.CONNECTIONS, "Work/Production"),
            Entry.create(Kind.CONNECTION, Section.CONNECTIONS, "Work/Prod")));
        var changed = toolbar.renameGroup("Work/Prod", "Work/Live", "/");
        assertThat(changed.entries().stream().map(Entry::target).toList())
            .containsExactly("Work/Live", "Work/Live/Web", "Work/Production", "Work/Prod").inOrder();
        assertThat(toolbar.entries().getFirst().target()).isEqualTo("Work/Prod");
    }

    @Test
    void malformedEntriesAreDiscardedAndUnknownActionsPreservedForRepair() throws Exception {
        String xml = "<globalSettings><iconToolbar visible=\"false\" connectionManagerMigrated=\"true\" windowsShellsMigrated=\"true\">"
            + "<entry id=\"bad\" kind=\"CONNECTION\" section=\"TOOLS\" target=\"host\"/>"
            + "<entry id=\"future\" kind=\"ACTION\" section=\"TOOLS\" target=\"unknown.action\"/>"
            + "<entry kind=\"GROUP\" section=\"CONNECTIONS\" target=\"Work\"/>"
            + "</iconToolbar></globalSettings>";
        GlobalSettings restored = (GlobalSettings) JAXBContext.newInstance(GlobalSettings.class)
            .createUnmarshaller().unmarshal(new StringReader(xml));
        assertThat(restored.getIconToolbar().entries()).hasSize(2);
        assertThat(restored.getIconToolbar().entries().getFirst().target()).isEqualTo("unknown.action");
    }

    @Test
    void legacyCustomizedLayoutGainsLogfileManagerWithoutMovingExistingEntries() throws Exception {
        String xml = "<globalSettings><iconToolbar visible=\"false\" connectionsVisible=\"true\" connectionManagerMigrated=\"true\" windowsShellsMigrated=\"true\">"
            + "<entry id=\"font\" kind=\"ACTION\" section=\"SETTINGS\" target=\"toolbar.settings.font\"/>"
            + "<entry id=\"video\" kind=\"ACTION\" section=\"TOOLS\" target=\"menu.tools.videoManager\"/>"
            + "<entry id=\"journal\" kind=\"ACTION\" section=\"TOOLS\" target=\"menu.tools.sessionJournals\"/>"
            + "<entry id=\"gap\" kind=\"SEPARATOR\" section=\"TOOLS\"/>"
            + "<entry id=\"server\" kind=\"CONNECTION\" section=\"CONNECTIONS\" target=\"demo\"/>"
            + "</iconToolbar></globalSettings>";
        var settings = (GlobalSettings) JAXBContext.newInstance(GlobalSettings.class)
            .createUnmarshaller().unmarshal(new StringReader(xml));
        var migrated = settings.getIconToolbar();
        var logfile = migrated.entries().get(3);
        assertThat(logfile.target()).isEqualTo("menu.tools.logfileManager");
        assertThat(logfile.section()).isEqualTo(Section.TOOLS);
        assertThat(migrated.entries().stream().filter(entry -> !entry.id().equals(logfile.id())).map(Entry::id).toList())
            .containsExactly("font", "video", "journal", "gap", "server").inOrder();
        assertThat(migrated.isVisible()).isFalse();
        assertThat(migrated.isConnectionsVisible()).isTrue();
        assertThat(roundTrip(settings).getIconToolbar().entries().stream().map(Entry::id).toList())
            .containsExactlyElementsIn(migrated.entries().stream().map(Entry::id).toList()).inOrder();

        migrated.setEntries(migrated.entries().stream().filter(entry -> !entry.id().equals(logfile.id())).toList());
        settings.setIconToolbar(migrated);
        assertThat(roundTrip(settings).getIconToolbar().entries().stream().map(Entry::id).toList())
            .containsExactly("font", "video", "journal", "gap", "server").inOrder();
    }

    @Test
    void legacyLayoutWithLogfileManagerPreservesItsPositionWithoutDuplicates() throws Exception {
        String xml = "<globalSettings><iconToolbar connectionManagerMigrated=\"true\" windowsShellsMigrated=\"true\">"
            + "<entry id=\"logfile\" kind=\"ACTION\" section=\"SETTINGS\" target=\"menu.tools.logfileManager\"/>"
            + "<entry id=\"journal\" kind=\"ACTION\" section=\"TOOLS\" target=\"menu.tools.sessionJournals\"/>"
            + "</iconToolbar></globalSettings>";
        var settings = (GlobalSettings) JAXBContext.newInstance(GlobalSettings.class)
            .createUnmarshaller().unmarshal(new StringReader(xml));
        var migrated = roundTrip(settings).getIconToolbar();
        assertThat(migrated.entries().stream().map(Entry::id).toList()).containsExactly("logfile", "journal").inOrder();
        assertThat(migrated.entries().getFirst().section()).isEqualTo(Section.SETTINGS);
    }

    @Test
    void legacyLayoutWithoutJournalsAppendsToToolsAndWithoutToolsCreatesTheGroup() throws Exception {
        for (boolean withTools : List.of(false, true)) {
            String xml = "<globalSettings><iconToolbar connectionManagerMigrated=\"true\" windowsShellsMigrated=\"true\">"
                + "<entry id=\"shell\" kind=\"ACTION\" section=\"TERMINAL\" target=\"toolbar.localShell\"/>"
                + (withTools ? "<entry id=\"video\" kind=\"ACTION\" section=\"TOOLS\" target=\"menu.tools.videoManager\"/>" : "")
                + "<entry id=\"font\" kind=\"ACTION\" section=\"SETTINGS\" target=\"toolbar.settings.font\"/>"
                + "</iconToolbar></globalSettings>";
            var settings = (GlobalSettings) JAXBContext.newInstance(GlobalSettings.class)
                .createUnmarshaller().unmarshal(new StringReader(xml));
            var entries = settings.getIconToolbar().entries();
            assertThat(entries.stream().filter(entry -> entry.section() == Section.TOOLS).map(Entry::target).toList())
                .containsExactlyElementsIn(withTools
                    ? List.of("menu.tools.videoManager", "menu.tools.logfileManager")
                    : List.of("menu.tools.logfileManager")).inOrder();
            assertThat(entries.stream().filter(entry -> !"menu.tools.logfileManager".equals(entry.target())).map(Entry::id).toList())
                .containsExactlyElementsIn(withTools ? List.of("shell", "video", "font") : List.of("shell", "font")).inOrder();
        }
    }

    @Test
    void legacyLayoutGainsConnectionManagerAtTheStartOfToolsOnceAndRemovalIsRemembered() throws Exception {
        String xml = "<globalSettings><iconToolbar windowsShellsMigrated=\"true\">"
            + "<entry id=\"shell\" kind=\"ACTION\" section=\"TERMINAL\" target=\"toolbar.localShell\"/>"
            + "<entry id=\"sftp\" kind=\"ACTION\" section=\"TOOLS\" target=\"menu.connections.sftpClient\"/>"
            + "<entry id=\"logfile\" kind=\"ACTION\" section=\"TOOLS\" target=\"menu.tools.logfileManager\"/>"
            + "<entry id=\"font\" kind=\"ACTION\" section=\"SETTINGS\" target=\"toolbar.settings.font\"/>"
            + "</iconToolbar></globalSettings>";
        var settings = (GlobalSettings) JAXBContext.newInstance(GlobalSettings.class)
            .createUnmarshaller().unmarshal(new StringReader(xml));
        var migrated = settings.getIconToolbar();
        assertThat(migrated.entries().stream().map(Entry::target).toList()).containsExactly("toolbar.localShell",
            "menu.connections.manage", "menu.connections.sftpClient", "menu.tools.logfileManager",
            "toolbar.settings.font").inOrder();
        assertThat(migrated.entries().get(1).section()).isEqualTo(Section.TOOLS);
        assertThat(roundTrip(settings).getIconToolbar().entries().stream().map(Entry::id).toList())
            .containsExactlyElementsIn(migrated.entries().stream().map(Entry::id).toList()).inOrder();

        migrated.setEntries(migrated.entries().stream()
            .filter(entry -> !"menu.connections.manage".equals(entry.target())).toList());
        settings.setIconToolbar(migrated);
        assertThat(roundTrip(settings).getIconToolbar().entries().stream().map(Entry::id).toList())
            .containsExactly("shell", "sftp", "logfile", "font").inOrder();
    }

    @Test
    void legacyLayoutWithConnectionManagerKeepsItsPositionAndWithoutToolsAppendsIt() throws Exception {
        String placed = "<globalSettings><iconToolbar windowsShellsMigrated=\"true\">"
            + "<entry id=\"manage\" kind=\"ACTION\" section=\"SETTINGS\" target=\"menu.connections.manage\"/>"
            + "<entry id=\"logfile\" kind=\"ACTION\" section=\"TOOLS\" target=\"menu.tools.logfileManager\"/>"
            + "</iconToolbar></globalSettings>";
        var settings = (GlobalSettings) JAXBContext.newInstance(GlobalSettings.class)
            .createUnmarshaller().unmarshal(new StringReader(placed));
        assertThat(settings.getIconToolbar().entries().stream().map(Entry::id).toList())
            .containsExactly("manage", "logfile").inOrder();

        String withoutTools = "<globalSettings><iconToolbar logfileManagerMigrated=\"true\" windowsShellsMigrated=\"true\">"
            + "<entry id=\"shell\" kind=\"ACTION\" section=\"TERMINAL\" target=\"toolbar.localShell\"/>"
            + "</iconToolbar></globalSettings>";
        var entries = ((GlobalSettings) JAXBContext.newInstance(GlobalSettings.class)
            .createUnmarshaller().unmarshal(new StringReader(withoutTools))).getIconToolbar().entries();
        assertThat(entries.stream().map(Entry::target).toList())
            .containsExactly("toolbar.localShell", "menu.connections.manage").inOrder();
        assertThat(entries.getLast().section()).isEqualTo(Section.TOOLS);
    }

    @Test
    void windowsDefaultsPlacePowerShellAndCommandPromptAfterLocalShell() {
        var entries = IconToolbarSettings.defaults(true).entries();
        assertThat(entries.subList(0, 4).stream().map(Entry::target).toList()).containsExactly(
            "menu.file.newTab", "toolbar.localShell", "toolbar.powershell", "toolbar.cmd").inOrder();
        assertThat(entries.subList(0, 4).stream().map(Entry::section).distinct().toList())
            .containsExactly(Section.TERMINAL);
        assertThat(entries).hasSize(IconToolbarSettings.defaults(false).entries().size() + 2);
    }

    @Test
    void windowsShellMigrationInsertsAfterLocalShellOnceAndRemovalIsRemembered() throws Exception {
        String xml = "<globalSettings><iconToolbar logfileManagerMigrated=\"true\" connectionManagerMigrated=\"true\">"
            + "<entry id=\"tab\" kind=\"ACTION\" section=\"TERMINAL\" target=\"menu.file.newTab\"/>"
            + "<entry id=\"shell\" kind=\"ACTION\" section=\"TERMINAL\" target=\"toolbar.localShell\"/>"
            + "<entry id=\"gap\" kind=\"SEPARATOR\" section=\"TERMINAL\" target=\"\"/>"
            + "<entry id=\"font\" kind=\"ACTION\" section=\"SETTINGS\" target=\"toolbar.settings.font\"/>"
            + "</iconToolbar></globalSettings>";
        var settings = (GlobalSettings) JAXBContext.newInstance(GlobalSettings.class)
            .createUnmarshaller().unmarshal(new StringReader(xml));
        var toolbar = settings.getIconToolbar();
        toolbar.migrateWindowsShells();
        assertThat(toolbar.entries().stream().map(Entry::target).toList()).containsExactly("menu.file.newTab",
            "toolbar.localShell", "toolbar.powershell", "toolbar.cmd", "", "toolbar.settings.font").inOrder();
        settings.setIconToolbar(toolbar);
        var restored = roundTrip(settings).getIconToolbar();
        assertThat(restored.entries().stream().map(Entry::target).toList())
            .containsExactlyElementsIn(toolbar.entries().stream().map(Entry::target).toList()).inOrder();

        toolbar.setEntries(toolbar.entries().stream().filter(entry -> !"toolbar.cmd".equals(entry.target())).toList());
        settings.setIconToolbar(toolbar);
        assertThat(roundTrip(settings).getIconToolbar().entries().stream().map(Entry::target).toList())
            .doesNotContain("toolbar.cmd");
    }

    @Test
    void windowsShellMigrationKeepsPlacedButtonsAndWithoutTerminalStartsTheGroup() {
        var placed = new IconToolbarSettings();
        placed.setEntries(List.of(Entry.action("toolbar.localShell", Section.TERMINAL),
            Entry.action("toolbar.cmd", Section.TOOLS)));
        placed.migrateWindowsShells();
        assertThat(placed.entries().stream().map(Entry::target).toList())
            .containsExactly("toolbar.localShell", "toolbar.powershell", "toolbar.cmd").inOrder();
        assertThat(placed.entries().getLast().section()).isEqualTo(Section.TOOLS);

        var withoutTerminal = new IconToolbarSettings();
        withoutTerminal.setEntries(List.of(Entry.action("toolbar.settings.font", Section.SETTINGS)));
        withoutTerminal.migrateWindowsShells();
        assertThat(withoutTerminal.entries().stream().map(Entry::target).toList())
            .containsExactly("toolbar.powershell", "toolbar.cmd", "toolbar.settings.font").inOrder();
    }

    private static GlobalSettings roundTrip(GlobalSettings settings) throws Exception {
        var context = JAXBContext.newInstance(GlobalSettings.class);
        var output = new StringWriter();
        context.createMarshaller().marshal(settings, output);
        return (GlobalSettings) context.createUnmarshaller().unmarshal(new StringReader(output.toString()));
    }
    @Test
    void beginnerModeKeepsTheCustomizedFullLayout() {
        var toolbar = IconToolbarSettings.defaults(false);
        var original = toolbar.entries().stream().map(Entry::target).toList();
        toolbar.setBeginnerMode(true);
        assertThat(toolbar.displayedEntries().stream().map(Entry::target).toList())
            .containsAtLeast("menu.file.newTab", "menu.connections.manage", "menu.connections.sftpClient");
        assertThat(toolbar.displayedEntries().stream().map(Entry::target).toList()).doesNotContain("menu.tools.aiManager");
        var copy = new IconToolbarSettings(toolbar);
        assertThat(copy.isBeginnerMode()).isTrue();
        copy.setBeginnerMode(false);
        assertThat(copy.displayedEntries().stream().map(Entry::target).toList()).containsExactlyElementsIn(original).inOrder();
    }
}
