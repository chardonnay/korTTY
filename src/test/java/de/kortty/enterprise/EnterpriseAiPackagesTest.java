package de.kortty.enterprise;

import org.testng.annotations.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.testng.Assert.*;

public class EnterpriseAiPackagesTest {
    @Test
    public void selectsCompatibleRuntimeBeforeModelsAndUsesNewestRevision() {
        var mac = delivery("mac", "llama-runtime", "macos-arm64", 1);
        var winPrevious = delivery("win-old", "llama-runtime", "windows-x86_64", 1);
        var win = delivery("win", "llama-runtime", "windows-x86_64", 2);
        var mlx = delivery("mlx", "mlx-model", "macos-arm64", 1);
        var gguf = delivery("gguf", "gguf", "", 1);
        var items = List.of(mlx, gguf, winPrevious, mac, win);
        assertEquals(EnterpriseAiPackages.platform("Windows 11", "amd64"), "windows-x86_64");
        assertEquals(EnterpriseAiPackages.platform("Mac OS X", "aarch64"), "macos-arm64");
        assertEquals(EnterpriseClient.selectedAi(items, "windows-x86_64"), List.of(win, gguf));
        assertEquals(EnterpriseClient.selectedAi(items, "macos-arm64"), List.of(mac, mlx, gguf));
        assertEquals(EnterpriseClient.selectedAi(items, "macos-x86_64"), List.of(gguf));
        assertTrue(EnterpriseClient.selectedAi(items, EnterpriseAiPackages.platform("Linux", "amd64")).isEmpty());
    }

    @Test
    public void publishesAnEmbeddedProfileForEachReadyModel() {
        var gguf = delivery("gguf", "gguf", "", 1).artifact();
        var mlx = delivery("mlx", "mlx-model", "macos-arm64", 1).artifact();
        try {
            EnterpriseAiPackages.publish(List.of(gguf, mlx));
            var profiles = EnterpriseAiPackages.profiles();
            assertEquals(profiles.size(), 2);
            assertTrue(profiles.getFirst().isPolicyManaged());
            assertEquals(profiles.getFirst().getEmbeddedModelId(), EnterpriseAiPackages.modelId(gguf));
            assertEquals(profiles.getFirst().getConnectionMode().name(), "EMBEDDED_LLAMA_CPP");
            assertEquals(profiles.getLast().getConnectionMode().name(), "EMBEDDED_MLX");
        } finally {
            EnterpriseAiPackages.publish(List.of());
        }
    }

    @Test
    public void unpackMlxAcceptsARepositoryAndRejectsAnIncompleteModel() throws IOException {
        Path dir = Files.createTempDirectory("kortty-enterprise-mlx-test");
        try {
            var archive = dir.resolve("valid.zip");
            zip(archive, "model/config.json", "model/model.safetensors");
            Path result = EnterpriseAiPackages.unpackMlx(archive);
            assertTrue(Files.isRegularFile(result.resolve("config.json")));
            assertTrue(Files.isRegularFile(result.resolve("model.safetensors")));
            assertEquals(EnterpriseAiPackages.unpackMlx(archive), result);

            var incomplete = dir.resolve("incomplete.zip");
            zip(incomplete, "config.json", "tokenizer.json");
            expectThrows(IOException.class, () -> EnterpriseAiPackages.unpackMlx(incomplete));
            assertFalse(Files.exists(dir.resolve("incomplete.zip.model")));
        } finally {
            try (var files = Files.walk(dir)) {
                for (Path file : files.sorted(java.util.Comparator.reverseOrder()).toList()) Files.delete(file);
            }
        }
    }

    private static EnterpriseClient.Delivery delivery(String id, String type, String platform, long version) {
        return new EnterpriseClient.Delivery(id, id, new EnterpriseClient.Item(id, "models", id, version,
            Map.of("delivery", "client-download", "packageType", type, "targetPlatform", platform)));
    }

    private static void zip(Path archive, String... names) throws IOException {
        try (var zip = new ZipOutputStream(Files.newOutputStream(archive))) {
            for (String name : names) {
                zip.putNextEntry(new ZipEntry(name));
                zip.write(new byte[]{1, 2, 3});
                zip.closeEntry();
            }
        }
    }
}
