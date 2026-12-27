package de.kortty.ui;

import de.kortty.core.GuideFavoriteStore;
import de.kortty.security.MasterPasswordManager;
import javafx.application.Platform;
import javafx.stage.DirectoryChooser;
import javafx.stage.Stage;
import javafx.concurrent.Worker;
import javafx.scene.web.WebEngine;
import org.w3c.dom.events.EventTarget;

import java.nio.file.Path;
import java.util.ConcurrentModificationException;

/** Bind only bundled handbook pages to a profile-local store. Never expose a Java object to JS. */
final class GuideFavorites {
    private GuideFavorites() {}

    private static boolean bundled(String location) {
        if (location == null) return false;
        String url = location.split("#", 2)[0];
        var index = GuideViewer.class.getResource("/guide/de/index.html");
        if (index == null) return false;
        String base = index.toExternalForm().replaceFirst("index\\.html$", "");
        return url.startsWith(base) && url.substring(base.length()).matches("[a-zA-Z0-9_/-]+\\.html");
    }

    static void install(WebEngine engine, Path profile, MasterPasswordManager vault, Stage stage,
                        de.kortty.core.GuideFavoriteSync sync) {
        if (profile == null || vault == null) return;
        sync.start();
        stage.addEventHandler(javafx.stage.WindowEvent.WINDOW_HIDDEN, e -> sync.listen(null));
        engine.getLoadWorker().stateProperty().addListener((obs, previous, state) -> {
            if (state != Worker.State.SUCCEEDED || !bundled(engine.getLocation())) return;
            var doc = engine.getDocument();
            var dialog = doc == null ? null : doc.getElementById("favorites");
            if (dialog == null) return;
            var target = (EventTarget) dialog;
            class Session {
                String loaded;
                boolean active() {
                    return engine.getDocument() == doc && bundled(engine.getLocation());
                }
                void fire(String event) {
                    engine.executeScript("document.getElementById('favorites').dispatchEvent(new Event('" + event + "'))");
                }
                void refresh() {
                    loaded = null;
                    dialog.removeAttribute("data-error");
                    try {
                        loaded = GuideFavoriteStore.load(profile, vault);
                        dialog.setAttribute("data-items", loaded);
                    } catch (Exception e) {
                        dialog.setAttribute("data-error", vault.isUnlocked() ? "read" : "locked");
                    }
                    fire("korttyfavoritesready");
                }
                void status() {
                    if (!active()) return;
                    dialog.setAttribute("data-sync", sync.status());
                    dialog.setAttribute("data-enabled", Boolean.toString(sync.folder() != null));
                    fire("korttysyncresult");
                }
                void sync(boolean disable) {
                    if (!active() || loaded == null || !vault.isUnlocked()) return;
                    Path selected = null;
                    if (!disable) {
                        DirectoryChooser chooser = new DirectoryChooser();
                        chooser.setTitle("Privaten Ordner für automatischen Abgleich wählen");
                        var folder = chooser.showDialog(stage);
                        if (!active() || folder == null) return;
                        selected = folder.toPath();
                    }
                    try {
                        sync.configure(selected);
                    } catch (Exception ex) {
                        dialog.setAttribute("data-sync", "settings");
                        fire("korttysyncresult");
                    }
                }
            }
            Session session = new Session();
            sync.listen(() -> Platform.runLater(() -> {
                if (!session.active() || !stage.isShowing()) return;
                session.refresh();
                session.status();
            }));
            target.addEventListener("korttyunlockfavorites", event -> Platform.runLater(() -> {
                if (session.active() && VaultUnlockSupport.unlock(stage, vault) && session.active()) {
                    sync.start();
                    session.refresh();
                    session.status();
                }
            }), false);
            target.addEventListener("korttysyncfavorites", event -> Platform.runLater(() -> session.sync(false)), false);
            target.addEventListener("korttystopsync", event -> Platform.runLater(() -> session.sync(true)), false);
            target.addEventListener("korttysavefavorites", event -> {
                if (session.loaded == null || !session.active()) return;
                try {
                    session.loaded = GuideFavoriteStore.save(profile, vault, session.loaded,
                        dialog.getAttribute("data-items"));
                    dialog.setAttribute("data-result", "ok");
                    sync.request();
                } catch (ConcurrentModificationException e) {
                    dialog.setAttribute("data-result", "changed");
                } catch (Exception e) {
                    dialog.setAttribute("data-result", "error");
                }
            }, false);
            session.refresh();
            session.status();
        });
    }
}
