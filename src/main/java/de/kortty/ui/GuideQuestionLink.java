package de.kortty.ui;

import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.concurrent.Worker;
import javafx.scene.web.WebEngine;
import org.w3c.dom.events.EventTarget;

/** Receive a draft from the local manual without a JS-to-Java object bridge. */
final class GuideQuestionLink {
    private GuideQuestionLink() {}

    static void install(WebEngine engine, Consumer<String> receive) {
        engine.getLoadWorker().stateProperty().addListener((o, previous, state) -> {
            if (state != Worker.State.SUCCEEDED) {
                return;
            }
            String url = engine.getLocation();
            if (url == null || !(url.startsWith("jar:file:") || url.startsWith("file:"))
                    || !url.contains("/guide/de/")) {
                return;
            }
            var doc = engine.getDocument();
            var button = doc == null ? null : doc.getElementById("askAI");
            if (button == null) {
                return;
            }
            ((EventTarget) button).addEventListener("korttydraft", event -> {
                String draft = button.getAttribute("data-question");
                if (draft != null && !draft.isBlank() && draft.length() <= 1500) {
                    Platform.runLater(() -> {
                        if (doc.equals(engine.getDocument())) {
                            receive.accept(draft.strip());
                        }
                    });
                }
            }, false);
            button.setAttribute("data-native", "yes");
            doc.getElementById("hint").setTextContent("korTTY · Frage übernehmen und im KI-Panel mit Enter senden");
        });
    }
}
