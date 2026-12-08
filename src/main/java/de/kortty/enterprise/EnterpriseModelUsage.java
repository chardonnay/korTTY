package de.kortty.enterprise;

import com.google.gson.Gson;
import de.kortty.model.AiProfile;
import de.kortty.policy.PolicyManager;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.LinkedHashMap;

/** Recent model IDs from completed, metered calls. Prompts and provider credentials are never collected. */
public final class EnterpriseModelUsage {
    private static final long DAY = Duration.ofDays(1).toMillis();
    private static final LinkedHashMap<String, Long> recent = new LinkedHashMap<>();
    private static final Gson JSON = new Gson();

    private EnterpriseModelUsage() {}

    public static synchronized void record(AiProfile profile) {
        if (!PolicyManager.effective().telemetryAllowed()) {
            recent.clear();
            return;
        }
        String id = profile.getConnectionMode().isEmbedded() ? profile.getEmbeddedModelId() : profile.getModel();
        if (id == null || id.length() > 128 || id.equalsIgnoreCase("auto") || id.equalsIgnoreCase("default")
                || !id.matches("(?![a-zA-Z]:/)[a-zA-Z0-9][a-zA-Z0-9_.:+-]{0,95}(?:/[a-zA-Z0-9][a-zA-Z0-9_.:+-]{0,95})?")) return;
        recent.remove(id);
        recent.put(id, System.currentTimeMillis());
        while (recent.size() > 16) recent.pollFirstEntry();
    }

    static synchronized String header() {
        if (!PolicyManager.effective().telemetryAllowed()) {
            recent.clear();
            return null;
        }
        long oldest = System.currentTimeMillis() - DAY;
        recent.values().removeIf(time -> time < oldest);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(JSON.toJson(recent).getBytes(StandardCharsets.UTF_8));
    }
}
