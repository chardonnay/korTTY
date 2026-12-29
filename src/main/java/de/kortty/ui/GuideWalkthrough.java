package de.kortty.ui;

import de.kortty.core.GuideLocationResolver;
import javafx.scene.web.WebEngine;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Properties;
import java.util.regex.Pattern;

/** Adds the English player to local translations made before the player was bundled. */
final class GuideWalkthrough {
    private static final Logger LOG = LoggerFactory.getLogger(GuideWalkthrough.class);
    private static final Pattern IMAGE = Pattern.compile("__ui__/([a-zA-Z0-9_-]+\\.(png|bmp))");

    private GuideWalkthrough() {}

    static void attachIfMissing(WebEngine engine, Path config) {
        String url = engine.getLocation();
        if (config == null || url == null || !url.startsWith("file:")) return;
        try {
            Path root = GuideLocationResolver.generatedRoot(config).toAbsolutePath().normalize();
            Path file = Path.of(URI.create(url.split("[?#]", 2)[0])).normalize();
            if (!file.startsWith(root)) return;
            Path relative = root.relativize(file);
            Document doc = engine.getDocument();
            if (relative.getNameCount() < 2 || doc == null || doc.getElementById("demo") != null) return;
            String page = relative.subpath(1, relative.getNameCount()).toString().replace('\\', '/');
            Properties scenes = new Properties();
            try (var in = resource("walkthroughs.properties")) {
                scenes.load(in);
            }
            String scene = scenes.getProperty(page);
            if (scene == null) return;

            // A file: page cannot load jar: assets. Inline only the current scene,
            // without modifying the translated files or exposing a Java bridge.
            String data = text("ui/" + scene + ".js");
            var images = IMAGE.matcher(data);
            StringBuilder inline = new StringBuilder();
            while (images.find()) {
                try (var in = resource("ui/" + images.group(1))) {
                    images.appendReplacement(inline, "data:image/" + images.group(2) + ";base64,"
                        + Base64.getEncoder().encodeToString(in.readAllBytes()));
                }
            }
            images.appendTail(inline);
            Element head = (Element) doc.getElementsByTagName("head").item(0);
            Element style = doc.createElement("style");
            style.setTextContent(text("walkthrough.css") + "\n" + text("english.css"));
            head.appendChild(style);
            Element script = doc.createElement("script");
            script.setAttribute("data-topic", page);
            script.setTextContent("(()=>{\n" + text("ui/flows.js") + "\n" + inline + "\n"
                + text("walkthrough.js") + "\n})();");
            head.appendChild(script);
        } catch (IOException | RuntimeException e) {
            LOG.warn("Cannot display the English walkthrough for a local guide", e);
        }
    }

    private static java.io.InputStream resource(String name) throws IOException {
        var in = GuideWalkthrough.class.getResourceAsStream("/guide/en/assets/" + name);
        if (in == null) throw new IOException("Missing walkthrough asset " + name);
        return in;
    }

    private static String text(String name) throws IOException {
        try (var in = resource(name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
