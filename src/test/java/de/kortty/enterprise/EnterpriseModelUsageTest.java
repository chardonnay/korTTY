package de.kortty.enterprise;

import com.google.gson.JsonParser;
import de.kortty.model.AiConnectionMode;
import de.kortty.model.AiProfile;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.testng.annotations.Test;
import static com.google.common.truth.Truth.assertThat;

public class EnterpriseModelUsageTest {
    @Test
    public void reportsOnlyRecognisedModelIdentifiersAndCapsTheSnapshot() {
        var p = new AiProfile();
        p.setApiUrl("https://private.example.invalid/v1");
        p.setEncryptedApiKey("private-demo-test-key");
        for (int i = 0; i < 18; i++) {
            p.setModel("demo/model-" + i);
            EnterpriseModelUsage.record(p);
        }
        p.setConnectionMode(AiConnectionMode.EMBEDDED_LLAMA_CPP);
        p.setEmbeddedModelId("installed-gguf");
        EnterpriseModelUsage.record(p);
        p.setEmbeddedModelId("/Users/sample/private-name/model.gguf");
        EnterpriseModelUsage.record(p);
        String snapshot = new String(Base64.getUrlDecoder().decode(EnterpriseModelUsage.header()), StandardCharsets.UTF_8);
        var models = JsonParser.parseString(snapshot).getAsJsonObject();
        assertThat(models.size()).isEqualTo(16);
        assertThat(models.has("installed-gguf")).isTrue();
        assertThat(models.has("demo/model-0")).isFalse();
        assertThat(snapshot).doesNotContain("private");
    }
}
