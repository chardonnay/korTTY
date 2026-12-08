package de.kortty.enterprise;

import com.google.gson.Gson;

import de.kortty.KorTTYApplication;
import de.kortty.policy.PolicyManager;

import java.io.*;
import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.util.*;

/** Authenticated transport for this device. The master password never leaves the desktop. */
public final class EnterpriseClient {
    public record Item(
            String id, String kind, String name, long version, Map<String, String> values, String changedAt) {
        public Item(String id, String kind, String name, long version, Map<String, String> values) {
            this(id, kind, name, version, values, null);
        }

        @Override
        public String toString() {
            return name;
        }
    }

    public record Delivery(String receipt, String rollout, Item artifact) {}

    public record Bundle(
            String device,
            String login,
            List<Item> connections,
            List<Item> messages,
            List<Delivery> deliveries,
            ManagedProfiles.Envelope policy) {}

    public static final Path CONFIG =
            Path.of(
                    System.getenv()
                            .getOrDefault(
                                    "KORTTY_ENTERPRISE_CONFIG",
                                    Path.of(
                                                    System.getProperty("user.home"),
                                                    ".kortty-enterprise",
                                                    "client.properties")
                                            .toString()));
    private final Path configuration;
    public EnterpriseClient(){this(CONFIG);}
    EnterpriseClient(Path configuration){this.configuration=configuration;}

    private final HttpClient http =
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final Gson json = new Gson();
    private List<String> received = List.of();
    private String priorToken = "";
    private final java.util.concurrent.ExecutorService downloads =
            java.util.concurrent.Executors.newSingleThreadExecutor(
                    r -> {
                        var t = new Thread(r, "korTTY content download");
                        t.setDaemon(true);
                        return t;
                    });
    private final Set<String> fetching = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private final Set<Path> verified = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private boolean received(Access access, Path dir, Delivery delivery) {
        Item item = delivery.artifact();
        boolean binary =
                "plugins".equals(item.kind())
                        || ("models".equals(item.kind())
                                && "client-download".equals(item.values().get("delivery")));
        if (!binary) return true;
        String sha = item.values().getOrDefault("sha256", "");
        if (!sha.matches("[0-9a-f]{64}")) return false;
        Path target = dir.resolve(sha + ("plugins".equals(item.kind()) ? ".jar" : ".gguf"));
        if (verified.contains(target) && Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS))
            return true;
        if (fetching.add(sha))
            downloads.execute(() -> {
                try {
                    download(access, sha, target);
                } catch (Exception ex) {
                    logger.warn("Enterprise content download failed ({})", ex.getClass().getSimpleName());
                } finally {
                    fetching.remove(sha);
                }
            });
        return false;
    }

    private void download(Access access, String sha, Path target) throws Exception {
        if (verified.contains(target) && Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS)) return;
        Files.createDirectories(target.getParent());
        if (!Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS) || !sha.equals(digest(target))) {
            Path temp = Files.createTempFile(target.getParent(), "content-", ".part");
            try {
                var request = HttpRequest.newBuilder(access.server.resolve("/client/v1/content/" + sha))
                    .header("X-KorTTY-Version", KorTTYApplication.getAppVersion())
                    .header("Authorization", "Bearer " + access.token)
                    .timeout(Duration.ofHours(2)).GET();
                contactHeader(request, "X-KorTTY-Local-AI", EnterpriseAiPackages.platform());
                var response = http.send(request.build(), HttpResponse.BodyHandlers.ofFile(temp));
                if (response.statusCode() != 200) throw new IOException("Package download HTTP " + response.statusCode());
                if (!sha.equals(digest(temp))) throw new IOException("Package SHA-256 mismatch");
                try {
                    Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException unsupported) {
                    Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(temp);
            }
        }
        verified.add(target);
    }

    private static final org.slf4j.Logger logger = org.slf4j.LoggerFactory.getLogger(EnterpriseClient.class);
    private static final long AI_RETRY_NANOS = Duration.ofMinutes(1).toNanos();
    private final Map<String, String> readyAi = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<String, Long> aiFailures = new java.util.concurrent.ConcurrentHashMap<>();
    private volatile List<Delivery> desiredAi = List.of();
    private final java.util.concurrent.atomic.AtomicBoolean aiWorking = new java.util.concurrent.atomic.AtomicBoolean();

    static List<Delivery> selectedAi(List<Delivery> deliveries, String platform) {
        var selected = new LinkedHashMap<String, Delivery>();
        Comparator<Delivery> newest = Comparator
            .comparing((Delivery d) -> d.artifact().changedAt() == null
                ? java.time.Instant.EPOCH : java.time.Instant.parse(d.artifact().changedAt()))
            .thenComparingLong(d -> d.artifact().version()).thenComparing(Delivery::receipt);
        for (var delivery : deliveries) {
            Item item = delivery.artifact();
            if (!EnterpriseAiPackages.supports(item, platform)) continue;
            String key = EnterpriseAiPackages.isRuntime(item)
                ? EnterpriseAiPackages.type(item) : item.id();
            selected.merge(key, delivery, (a, b) -> newest.compare(a, b) >= 0 ? a : b);
        }
        return selected.values().stream().sorted(
            Comparator.comparing(d -> !EnterpriseAiPackages.isRuntime(d.artifact()))).toList();
    }

    private void reconcileAi(Access access, Path dir, List<Delivery> deliveries) {
        var desired = PolicyManager.effective().aiAllowed()
            ? selectedAi(deliveries, EnterpriseAiPackages.platform()) : List.<Delivery>of();
        desiredAi = desired;
        var receipts = desired.stream().map(Delivery::receipt).collect(java.util.stream.Collectors.toSet());
        readyAi.keySet().retainAll(receipts);
        aiFailures.keySet().retainAll(receipts);
        if (desired.isEmpty() || !aiWorking.compareAndSet(false, true)) return;
        downloads.execute(() -> {
            var failedRuntimes = new HashSet<String>();
            try {
                for (var delivery : desired) {
                    if (!desiredAi.contains(delivery) || !PolicyManager.effective().aiAllowed()) continue;
                    Item item = delivery.artifact();
                    String type = EnterpriseAiPackages.type(item);
                    boolean mlx = type.startsWith("mlx-");
                    String engine = mlx ? "mlx-runtime" : "llama-runtime";
                    try {
                        String active = EnterpriseAiPackages.activeRuntime(mlx);
                        if (!active.isEmpty() && active.equals(readyAi.get(delivery.receipt()))) continue;
                        readyAi.remove(delivery.receipt());
                        Long lastFailure = aiFailures.get(delivery.receipt());
                        if (lastFailure != null && System.nanoTime() - lastFailure < AI_RETRY_NANOS) {
                            if (EnterpriseAiPackages.isRuntime(item)) failedRuntimes.add(engine);
                            continue;
                        }
                        if (EnterpriseAiPackages.isRuntime(item)
                                && !PolicyManager.effective().runtimeDownloadsAllowed()) {
                            failedRuntimes.add(engine);
                            continue;
                        }
                        String sha = item.values().getOrDefault("sha256", "");
                        if (!sha.matches("[0-9a-f]{64}")) throw new IOException("Missing package SHA-256");
                        Path target = dir.resolve(sha + ("gguf".equals(type) ? ".gguf" : ".zip"));
                        download(access, sha, target);
                        if (!desiredAi.contains(delivery)) continue;
                        String runtime = active;
                        if (EnterpriseAiPackages.isRuntime(item)) {
                            runtime = EnterpriseAiPackages.installRuntime(item, target);
                        } else {
                            if (active.isEmpty() || failedRuntimes.contains(engine)) continue;
                            EnterpriseAiPackages.registerAndStart(item, target);
                        }
                        if (desiredAi.contains(delivery)) {
                            aiFailures.remove(delivery.receipt());
                            readyAi.put(delivery.receipt(), runtime);
                        }
                    } catch (Exception ex) {
                        if (EnterpriseAiPackages.isRuntime(item)) failedRuntimes.add(engine);
                        if (desiredAi.contains(delivery)) aiFailures.put(delivery.receipt(), System.nanoTime());
                        logger.warn("Enterprise AI package '{}' is pending ({})", item.name(),
                            ex.toString().lines().findFirst().orElse(""));
                        if (ex instanceof InterruptedException) {
                            Thread.currentThread().interrupt();
                            break;
                        }
                    }
                }
            } finally {
                aiWorking.set(false);
            }
        });
    }

    static String hashText(String value) {
        try {
            return HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String digest(Path file) throws Exception {
        var hash = java.security.MessageDigest.getInstance("SHA-256");
        try (var input = new java.security.DigestInputStream(Files.newInputStream(file), hash)) {
            input.transferTo(OutputStream.nullOutputStream());
        }
        return HexFormat.of().formatHex(hash.digest());
    }

    record Access(URI server, String token) {}

    Access access() throws IOException {
        var properties = new Properties();
        try (var reader = Files.newBufferedReader(configuration)) {
            properties.load(reader);
        }
        String token = properties.getProperty("token", "");
        URI uri = URI.create(properties.getProperty("url", ""));
        boolean local =
                "http".equals(uri.getScheme())
                        && Set.of("127.0.0.1", "[::1]")
                                .contains(Objects.toString(uri.getHost(), ""));
        if (!(local || "https".equals(uri.getScheme()))
                || uri.getHost() == null
                || uri.getUserInfo() != null
                || uri.getQuery() != null
                || uri.getFragment() != null
                || !Set.of("", "/").contains(uri.getPath())
                || !token.matches("[A-Za-z0-9_-]{43}"))
            throw new IOException("Invalid enterprise configuration");
        ManagedProfiles.checkOrigin(uri);
        return new Access(uri, token);
    }

    private <T> T request(Access a, String method, String path, Object data, Class<T> type)
            throws IOException, InterruptedException {
        var req =
                HttpRequest.newBuilder(a.server.resolve("/client/v1/" + path))
                        .timeout(Duration.ofSeconds(12))
                        .header("Authorization", "Bearer " + a.token)
                        .header("Content-Type", "application/json")
                        .method(
                                method,
                                data == null
                                        ? HttpRequest.BodyPublishers.noBody()
                                        : HttpRequest.BodyPublishers.ofString(json.toJson(data)));
        contactHeader(req, "X-KorTTY-Version", KorTTYApplication.getAppVersion());
        if ("sync".equals(path)) {
            contactHeader(req, "X-KorTTY-Local-AI", EnterpriseAiPackages.platform());
            // Optional headers keep the contact JSON compatible with earlier strict server schemas.
            String modelUsage = EnterpriseModelUsage.header();
            if (modelUsage != null) req.header("X-KorTTY-Model-Usage", modelUsage);
            contactHeader(req, "X-KorTTY-OS-Version", System.getProperty("os.version"));
            contactHeader(req, "X-KorTTY-Installation-Policy", PolicyManager.installationPolicyStatus());
        }
        var res = http.send(req.build(), HttpResponse.BodyHandlers.ofString());
        if ("sync".equals(path) && (res.statusCode() == 401 || res.statusCode() == 403))
            ManagedProfiles.denied();
        if (res.statusCode() == 401 || res.statusCode() == 403) throw new AccessDeniedException("Enterprise access denied");
        if (res.statusCode() != 200) throw new IOException("HTTP " + res.statusCode());
        return json.fromJson(res.body(), type);
    }

    EnterpriseUpdateGate.Proof update(Access access,String nonce) throws IOException,InterruptedException {
        return request(access,"GET","update?nonce="+nonce,null,EnterpriseUpdateGate.Proof.class);
    }

    private static void contactHeader(HttpRequest.Builder request, String name, String value) {
        if (value != null && !value.isBlank() && value.length() <= 128
                && value.chars().allMatch(c -> c >= 32 && c <= 126)) {
            request.header(name, value.strip());
        }
    }

    public synchronized Bundle sync() throws IOException, InterruptedException {
        Access a = access();
        if (!priorToken.equals(a.token)) {
            clearAi();
            received = List.of();
            priorToken = a.token;
        }
        String nonce = UUID.randomUUID().toString();
        var contact = new HashMap<String, Object>();
        contact.put("os", System.getProperty("os.name"));
        contact.put("received", received);
        ManagedProfiles.request(contact, nonce);
        Bundle b = request(a, "POST", "sync", contact, Bundle.class);
        ManagedProfiles.accept(
                b.policy(),
                nonce,
                revision -> {
                    try {
                        request(
                                a,
                                "POST",
                                "profile-received",
                                Map.of("revision", revision),
                                Map.class);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                    } catch (IOException unavailable) {
                        /* The next authenticated heartbeat confirms storage too. */
                    }
                });
        Path dir = KorTTYApplication.getConfigDirectory().resolve("enterprise");
        Files.createDirectories(dir);
        Path tmp = Files.createTempFile(dir, "sync-", ".tmp");
        try {
            if (Files.getFileStore(tmp).supportsFileAttributeView("posix"))
                Files.setPosixFilePermissions(tmp, PosixFilePermissions.fromString("rw-------"));
            Files.writeString(tmp, json.toJson(b.deliveries()));
            Files.move(
                    tmp,
                    dir.resolve("deliveries.json"),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(tmp);
        }
        Path artifacts = dir.resolve("artifacts");
        reconcileAi(a, artifacts, b.deliveries());
        EnterpriseAiPackages.publish(desiredAi.stream()
            .filter(d -> readyAi.containsKey(d.receipt()) && !EnterpriseAiPackages.isRuntime(d.artifact()))
            .map(Delivery::artifact).toList());
        received =
                b.deliveries().stream()
                        .filter(d -> EnterpriseAiPackages.type(d.artifact()).isEmpty()
                            ? received(a, artifacts, d) : readyAi.containsKey(d.receipt()))
                        .map(Delivery::receipt)
                        .toList();
        return b;
    }

    public void clearAi() {
        desiredAi = List.of();
        readyAi.clear();
        aiFailures.clear();
        EnterpriseAiPackages.publish(List.of());
    }

    public List<Item> publicNotices() throws IOException, InterruptedException {
        return List.of(request(access(), "GET", "notices", null, Item[].class));
    }

    public void edit(Item item, String name, String host, int port)
            throws IOException, InterruptedException {
        request(
                access(),
                "PUT",
                "connections/"
                        + java.net.URLEncoder.encode(
                                item.id(), java.nio.charset.StandardCharsets.UTF_8),
                Map.of("name", name, "host", host, "port", port, "version", item.version()),
                Item.class);
    }
}
