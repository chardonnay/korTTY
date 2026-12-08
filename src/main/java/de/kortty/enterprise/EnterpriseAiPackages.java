package de.kortty.enterprise;

import de.kortty.KorTTYApplication;
import de.kortty.ai.llama.*;
import de.kortty.ai.mlx.*;
import de.kortty.ai.runtimeupdate.*;
import de.kortty.model.AiProfile;
import de.kortty.policy.PolicyAiProfileSupport;
import de.kortty.policy.PolicyFile;
import de.kortty.policy.PolicyManager;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.zip.ZipFile;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/** Installs the packages selected by the authenticated enterprise sync. */
public final class EnterpriseAiPackages {
    public static final String PROFILE_PREFIX = "policy-enterprise-model-";
    private static volatile List<PolicyFile.AiProfileDef> profiles = List.of();
    private static final long MODEL_LIMIT_BYTES = 256L * 1024 * 1024 * 1024;

    private EnterpriseAiPackages() {}

    static String platform(String os, String arch) {
        String system = os.toLowerCase(Locale.ROOT);
        String cpu = arch.toLowerCase(Locale.ROOT);
        boolean x64 = Set.of("amd64", "x86_64").contains(cpu);
        if (system.contains("mac")) {
            if (Set.of("aarch64", "arm64").contains(cpu)) return "macos-arm64";
            if (x64) return "macos-x86_64";
        }
        return system.startsWith("windows") && x64 ? "windows-x86_64" : "";
    }

    static String platform() {
        return platform(System.getProperty("os.name", ""), System.getProperty("os.arch", ""));
    }

    static String type(EnterpriseClient.Item item) {
        return "models".equals(item.kind()) && "client-download".equals(item.values().get("delivery"))
            ? item.values().getOrDefault("packageType", "") : "";
    }

    static boolean supports(EnterpriseClient.Item item, String platform) {
        String target = item.values().getOrDefault("targetPlatform", "");
        return switch (type(item)) {
            case "gguf" -> !platform.isEmpty() && (target.isEmpty() || target.equals(platform));
            case "llama-runtime" -> !platform.isEmpty() && target.equals(platform);
            case "mlx-model", "mlx-runtime" -> "macos-arm64".equals(platform) && target.equals(platform);
            default -> false;
        };
    }

    static boolean isRuntime(EnterpriseClient.Item item) {
        return type(item).endsWith("-runtime");
    }

    static String modelId(EnterpriseClient.Item item) {
        return PROFILE_PREFIX + EnterpriseClient.hashText(item.id());
    }

    static void publish(List<EnterpriseClient.Item> available) {
        profiles = available.stream().map(item -> {
            String id = modelId(item);
            String provider = "gguf".equals(type(item)) ? "embedded-llama" : "embedded-mlx";
            return new PolicyFile.AiProfileDef(id, item.name(), provider, null, id, null);
        }).toList();
    }

    public static List<AiProfile> profiles() {
        return profiles.stream().map(PolicyAiProfileSupport::toAiProfile).toList();
    }

    public static boolean permitsModel(String id) {
        return !id.startsWith(PROFILE_PREFIX)
            || profiles.stream().anyMatch(profile -> profile.id().equals(id));
    }

    /** Updates the executable and verifies it through the same installer as the desktop UI. */
    static String installRuntime(EnterpriseClient.Item item, Path archive)
            throws IOException, InterruptedException {
        if (!PolicyManager.effective().runtimeDownloadsAllowed())
            throw new IOException("AI runtime downloads are disabled by policy.");
        if ("mlx-runtime".equals(type(item))) {
            return MlxRuntimePackageInstaller.createDefault()
                .installFromLocalPackage(MlxRuntimeManager.getDefault(), archive).id();
        }
        var result = LlamaRuntimeProvisioner.createDefault().installFromLocalPackage(archive);
        if (result.status() != LlamaRuntimeUpdateResult.Status.ACTIVATED
                && result.status() != LlamaRuntimeUpdateResult.Status.PENDING_FIRST_LAUNCH) {
            throw new IOException("Runtime activation: " + result.status());
        }
        return result.availablePackage().sha256();
    }

    static String activeRuntime(boolean mlx) throws IOException {
        return mlx
            ? MlxRuntimePackageInstaller.createDefault().active().map(MlxRuntimeLocator.MlxRuntimeInstallation::id).orElse("")
            : new LlamaRuntimePackageInstaller().active().map(r -> r.descriptor().sha256()).orElse("");
    }

    /** A profile is published only after the actual model reaches the local runtime's readiness check. */
    static void registerAndStart(EnterpriseClient.Item item, Path file) throws IOException {
        String id = modelId(item);
        Path llm = KorTTYApplication.getConfigDirectory().resolve("llm");
        if ("gguf".equals(type(item))) {
            // Validate the model before a malformed file can trigger runtime first-launch recovery.
            int context = GgufMetadataReader.contextLength(file).orElse(LlamaModel.DEFAULT_CONTEXT_SIZE);
            var runtime = new LlamaRuntimePackageInstaller().active()
                .orElseThrow(() -> new IOException("Install a compatible llama.cpp runtime first."));
            var registry = LlamaModelRegistry.inDirectory(llm);
            var previous = registry.find(id);
            registry.register(new LlamaModel(id, item.name(), file, runtime.executable(),
                runtime.descriptor().backend(), Math.min(context, LlamaModel.DEFAULT_CONTEXT_SIZE),
                LlamaModel.AUTO_THREADS, LlamaModel.AUTO_GPU_LAYERS, LlamaModel.DEFAULT_IDLE_TIMEOUT_MINUTES));
            try (var lease = LlamaRuntimeManager.getDefault().acquire(id)) {
                lease.endpoint();
            } catch (RuntimeException failure) {
                previous.ifPresentOrElse(registry::register, () -> registry.remove(id));
                throw failure;
            }
        } else {
            Path directory = unpackMlx(file);
            var registry = MlxModelRegistry.inDirectory(llm);
            var previous = registry.find(id);
            registry.register(new MlxModel(id, item.name(), directory));
            try (var lease = MlxRuntimeManager.getDefault().acquire(id)) {
                lease.endpoint();
            } catch (RuntimeException failure) {
                previous.ifPresentOrElse(registry::register, () -> registry.remove(id));
                throw failure;
            }
        }
    }

    /** Accept a flat Hugging Face model directory or the same directory inside one ZIP wrapper. */
    static Path unpackMlx(Path archive) throws IOException {
        Path destination = archive.resolveSibling(archive.getFileName() + ".model");
        if (Files.isDirectory(destination, NOFOLLOW_LINKS)) return destination;
        Path staging = Files.createTempDirectory(archive.getParent(), ".mlx-model-");
        try (ZipFile zip = new ZipFile(archive.toFile())) {
            if (zip.size() > 10_000) throw new IOException("Too many files in the MLX model.");
            var files = zip.stream().filter(entry -> !entry.isDirectory()).toList();
            String wrapper = files.stream().anyMatch(e -> e.getName().equals("config.json")) ? ""
                : files.stream().map(e -> e.getName().split("/", -1)).filter(p -> p.length == 2
                    && p[1].equals("config.json")).map(p -> p[0] + "/").findFirst()
                    .orElseThrow(() -> new IOException("MLX model archive needs config.json."));
            long bytes = 0;
            boolean weights = false;
            for (var entry : files) {
                String name = entry.getName();
                if (!name.startsWith(wrapper)) throw new IOException("Invalid MLX model layout.");
                String basename = name.substring(wrapper.length());
                if (!basename.matches("[A-Za-z0-9][A-Za-z0-9._-]*"))
                    throw new IOException("Invalid MLX model path.");
                if (!basename.matches(".*\\.(safetensors|json|model|txt|tiktoken|jinja|md)"))
                    throw new IOException("Unsupported MLX model file: " + basename);
                if (entry.getSize() < 0 || entry.getSize() > MODEL_LIMIT_BYTES - bytes)
                    throw new IOException("MLX model archive exceeds the extraction limit.");
                bytes += entry.getSize();
                weights |= basename.endsWith(".safetensors");
                try (var in = zip.getInputStream(entry); var out = Files.newOutputStream(
                        staging.resolve(basename), StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
                    byte[] buffer = new byte[128 * 1024];
                    long remaining = entry.getSize();
                    for (int read; (read = in.read(buffer)) != -1;) {
                        remaining -= read;
                        if (remaining < 0) throw new IOException("Invalid MLX model entry size.");
                        out.write(buffer, 0, read);
                    }
                    if (remaining != 0) throw new IOException("Incomplete MLX model entry.");
                }
            }
            if (!weights) throw new IOException("MLX model archive needs safetensors weights.");
            try {
                return Files.move(staging, destination, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException unsupported) {
                return Files.move(staging, destination);
            }
        } finally {
            if (Files.isDirectory(staging, NOFOLLOW_LINKS)) {
                try (var files = Files.list(staging)) {
                    for (var file : files.toList()) Files.deleteIfExists(file);
                }
                Files.deleteIfExists(staging);
            }
        }
    }
}
