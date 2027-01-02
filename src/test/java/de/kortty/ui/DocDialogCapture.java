package de.kortty.ui;

import de.kortty.KorTTYApplication;
import de.kortty.core.*;
import de.kortty.model.*;

import javafx.application.Platform;
import javafx.geometry.*;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.*;
import javafx.scene.shape.*;
import javafx.stage.*;

import java.io.*;
import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;

public class DocDialogCapture extends DocSceneExport {
    static int pos = 0;
    static String[] ids = {
        "first-launch",
        "antivirus",
        "projects",
        "tunnels",
        "teamwork",
        "serial",
        "recording",
        "jobscheduler",
        "main",
        "command-palette",
        "terminal-notifications",
        "installation"
    };
    static String id;
    static int state;

    public static void main(String[] args) throws Exception {
        Files.createDirectories(out);
        System.setProperty("TEST_MODE_KORTTY", "1");
        Locale.setDefault(Locale.forLanguageTag(LANGUAGE));
        Thread.ofPlatform()
                .daemon()
                .start(() -> {
                    try {
                        Thread.sleep(120000);
                    } catch (Exception e) {
                    }
                    Runtime.getRuntime().halt(8);
                });
        Platform.startup(() -> {
            try {
                Platform.setImplicitExit(false);
                app = new KorTTYApplication();
                app.init();
                var settings = app.getGlobalSettingsManager().getSettings();
                settings.setLanguage(LANGUAGE);
                LanguageManager.getInstance().initialize(settings);
                AppDesign design = AppDesign.fromId("normal");
                settings.setAppDesign(design);
                AppDesignStyleSupport.initializeGlobalStyling(design);
                ServerConnection c = new ServerConnection();
                c.setName("web-01");
                c.setHost("web-01.example");
                c.setUsername("demo");
                app.getConfigManager().addConnection(c);
                owner = new Stage();
                owner.setScene(new Scene(new Pane(), 1100, 720));
                off(owner);
                next();
            } catch (Throwable e) {
                e.printStackTrace();
                Runtime.getRuntime().halt(1);
            }
        });
    }

    static void off(Window w) {
        w.setX(-5500);
        w.setY(-4200);
    }

    static void next() {
        if (pos == ids.length) {
            System.out.println("COMPLETE");
            Runtime.getRuntime().halt(0);
        }
        state = 0;
        id = ids[pos++];
        System.out.println("START " + id);
        dialog = null;
        try {
            switch (id) {
                case "antivirus" -> {
                    var av = new AntivirusSettings();
                    av.setScanner("clamav");
                    dialog = new AntivirusDialog(owner, av, List.of("clamav"));
                }
                case "first-launch" -> {
                    var m = new MasterPasswordDialog(owner, app.getMasterPasswordManager());
                    Stage w = (Stage) get(m, "dialog");
                    off(w);
                    w.show();
                    off(w);
                    capture(w, w.getScene().getRoot());
                    return;
                }
                case "projects" -> {
                    Project p = new Project(demo("Betrieb", "Operations"));
                    dialog = new ProjectSettingsDialog(owner, p);
                }
                case "tunnels" -> {
                    SSHTunnel t = new SSHTunnel();
                    t.setType(TunnelType.LOCAL);
                    t.setLocalHost("127.0.0.1");
                    t.setLocalPort(8081);
                    t.setRemoteHost("web.example");
                    t.setRemotePort(8080);
                    dialog = new TunnelEditDialog(owner, t);
                }
                case "teamwork" -> {
                    dialog = new TeamworkSourceEditDialog(owner, null);
                }
                case "serial" -> {
                    dialog =
                            new QuickConnectDialog(
                                    owner,
                                    List.of(),
                                    null,
                                    app.getCredentialManager(),
                                    app.getSSHKeyManager(),
                                    null,
                                    10);
                    ((ComboBox) get(dialog, "protocolCombo")).setValue(ConnectionProtocol.SERIAL);
                    ((ComboBox) get(get(dialog, "serialEditor"), "portCombo"))
                            .getEditor()
                            .setText("COM3");
                }
                case "recording" -> {
                    dialog =
                            new TerminalRecordingManagerDialog(
                                    app.getGlobalSettingsManager(), new TerminalRecordingService());
                    ((Dialog) dialog).initOwner(owner);
                    ((TextField) get(dialog, "storagePathField")).setText(demo("C:/Demo/Aufnahmen", "C:/Demo/Recordings"));
                }
                case "jobscheduler" -> {
                    var scheduler =
                            new de.kortty.jobscheduler.JobSchedulerService(
                                    app, KorTTYApplication.getConfigDirectory());
                    scheduler.load();
                    var f = KorTTYApplication.class.getDeclaredField("jobSchedulerService");
                    f.setAccessible(true);
                    f.set(app, scheduler);
                    dialog = new JobSchedulerDialog(app, owner);
                    ((TextField) get(dialog, "nameField")).setText(demo("Speicherbericht", "Disk space report"));
                }
                case "main" -> {
                    owner = new Stage();
                    off(owner);
                    main = new MainWindow(owner);
                    owner.setWidth(1200);
                    owner.setHeight(760);
                    off(owner);
                    owner.show();
                    off(owner);
                    capture(owner, owner.getScene().getRoot());
                    return;
                }
                case "command-palette" -> {
                    call(main, "showCommandPalette");
                    var picker = get(get(main, "commandPalette"), "picker");
                    ((TextField) get(picker, "field")).setText("sftp");
                    Popup popup = (Popup) get(picker, "popup");
                    off(popup);
                    capture(popup, popup.getContent().get(0));
                    return;
                }
                case "terminal-notifications" -> {
                    TerminalTab tab =
                            new TerminalTab(app.getConfigManager().getConnections().get(0), null);
                    call(main, "setupTabContextMenu", tab);
                    var popup = tab.getContextMenu();
                    popup.setAutoFix(false);
                    popup.show(owner, -4700, -4200);
                    off(popup);
                    capture(popup, popup.getScene().getRoot());
                    return;
                }
                case "installation" -> {
                    later(
                            500,
                            () -> {
                                for (Window w : Window.getWindows())
                                    if (w instanceof Stage st && st != owner && st.isShowing()) {
                                        off(st);
                                        capture(st, st.getScene().getRoot());
                                        return;
                                    }
                                System.err.println("No About stage");
                                later(100, DocDialogCapture::next);
                            });
                    Platform.runLater(() -> {
                        try {
                            call(main, "showAbout");
                        } catch (Exception ex) {
                            ex.printStackTrace();
                        }
                    });
                    return;
                }
            }
            Dialog<?> d = (Dialog<?>) dialog;
            DialogThemeHelper.applyTheme(d);
            var pane = d.getDialogPane();
            d.setX(-4700);
            d.setY(-4200);
            d.show();
            var w = pane.getScene().getWindow();
            off(w);
            capture(w, pane);
        } catch (Throwable e) {
            e.printStackTrace();
            later(200, DocDialogCapture::next);
        }
    }

    static void job(String time) {
        var job = new de.kortty.jobscheduler.ScheduledJob();
        var c = app.getConfigManager().getConnections().get(0);
        job.setName(demo("Speicherbericht", "Disk space report"));
        job.setTargetConnectionIds(List.of(c.getId()));
        job.setConnectionId(c.getId());
        job.setConnectionDisplayName(c.getDisplayName());
        job.getAction().setCommand("df -h /");
        job.getSchedule().setWeekdaysFromDays(Arrays.asList(java.time.DayOfWeek.values()));
        job.getSchedule().setFixedTimes(List.of(time));
        ((JobSchedulerDialog) dialog).prefillNewJob(job);
    }

    static void capture(Window win, Node node) {
        later(
                550,
                () -> {
                    try {
                        shot(id + (state == 0 ? "" : "-" + state), node);
                    } catch (Throwable e) {
                        e.printStackTrace();
                    }
                    try {
                        if (state == 0) {
                            boolean repeat = true;
                            switch (id) {
                                case "antivirus" -> ((AntivirusDialog) dialog).completed(
                                        new de.kortty.antivirus.ScanResult(
                                                de.kortty.antivirus.ScanResult.Status.CLEAN, "demo"));
                                case "jobscheduler" -> job("00:00");
                                case "first-launch" -> {
                                    for (Node f : node.lookupAll(".password-field"))
                                        if (f instanceof PasswordField pf)
                                            pf.setText("Example-Demo!9");
                                }
                                case "tunnels" ->
                                        ((CheckBox) get(dialog, "enabledCheck")).setSelected(true);
                                case "projects" ->
                                        ((TextArea) get(dialog, "descriptionField"))
                                                .setText(demo("Webserver und Monitoring", "Web server and monitoring"));
                                case "teamwork" ->
                                        ((TextField) get(dialog, "locationField"))
                                                .setText("https://git.example/ops/team.git");
                                case "serial" -> {
                                    ((ComboBox<String>)
                                                    get(get(dialog, "serialEditor"), "baudCombo"))
                                            .getEditor()
                                            .setText("115200");
                                    for (Node a : node.lookupAll(".scroll-pane"))
                                        if (a instanceof ScrollPane sp) sp.setVvalue(1);
                                }
                                case "recording" -> {
                                    for (Node a : node.lookupAll(".titled-pane"))
                                        if (a instanceof TitledPane tp) tp.setExpanded(true);
                                }
                                case "command-palette" ->
                                        ((TextField)
                                                        get(
                                                                get(
                                                                        get(main, "commandPalette"),
                                                                        "picker"),
                                                                "field"))
                                                .clear();
                                case "terminal-notifications" -> {
                                    var menu = (ContextMenu) win;
                                    for (var item : menu.getItems())
                                        if (item instanceof CheckMenuItem ck
                                                && ck.getText().equals(I18n.get("tab.contextMenu.monitorActivity")))
                                            ck.setSelected(true);
                                }
                                default -> repeat = false;
                            }
                            if (repeat) {
                                state++;
                                capture(win, node);
                                return;
                            }
                        }
                        if (state == 1
                                && List.of("jobscheduler", "projects", "teamwork", "antivirus").contains(id)) {
                            if (id.equals("antivirus")) ((Button) node.lookup("#av-next")).fire();
                            if (id.equals("jobscheduler")) job("08:00");
                            if (id.equals("projects"))
                                ((CheckBox) get(dialog, "autoReconnectCheck")).setSelected(true);
                            if (id.equals("teamwork"))
                                ((Spinner<Integer>) get(dialog, "intervalSpinner"))
                                        .getValueFactory()
                                        .setValue(30);
                            state++;
                            capture(win, node);
                            return;
                        }
                        if (id.equals("first-launch") && state == 1) {
                            for (Node f : node.lookupAll(".check-box"))
                                if (f instanceof CheckBox cb) cb.setSelected(false);
                            state++;
                            capture(win, node);
                            return;
                        }
                        if (id.equals("recording") && state == 1) {
                            ((CheckBox) get(dialog, "recordingEnabledCheck")).setSelected(true);
                            state++;
                            capture(win, node);
                            return;
                        }
                    } catch (Throwable ex) {
                        ex.printStackTrace();
                    }
                    if (win != owner) win.hide();
                    later(140, DocDialogCapture::next);
                });
    }
}
