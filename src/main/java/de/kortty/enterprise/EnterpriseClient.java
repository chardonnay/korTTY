package de.kortty.enterprise;

import com.google.gson.Gson;

import de.kortty.KorTTYApplication;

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
            String id, String kind, String name, long version, Map<String, String> values) {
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
            downloads.execute(
                    () -> {
                        try {
                            Files.createDirectories(dir);
                            if (!Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS)
                                    || !sha.equals(digest(target))) {
                                Path temp = Files.createTempFile(dir, "content-", ".part");
                                try {
                                    var req =
                                            HttpRequest.newBuilder(
                                                            access.server.resolve(
                                                                    "/client/v1/content/" + sha))
                                                    .timeout(Duration.ofHours(2))
                                                    .header(
                                                            "Authorization",
                                                            "Bearer " + access.token)
                                                    .GET()
                                                    .build();
                                    var response =
                                            http.send(req, HttpResponse.BodyHandlers.ofFile(temp));
                                    if (response.statusCode() != 200 || !sha.equals(digest(temp)))
                                        return;
                                    Files.move(
                                            temp,
                                            target,
                                            StandardCopyOption.REPLACE_EXISTING,
                                            StandardCopyOption.ATOMIC_MOVE);
                                } finally {
                                    Files.deleteIfExists(temp);
                                }
                            }
                            verified.add(target);
                        } catch (Exception ex) {
                            org.slf4j.LoggerFactory.getLogger(EnterpriseClient.class)
                                    .warn(
                                            "Enterprise content download failed ({})",
                                            ex.getClass().getSimpleName());
                        } finally {
                            fetching.remove(sha);
                        }
                    });
        return false;
    }

    private static String digest(Path file) throws Exception {
        var hash = java.security.MessageDigest.getInstance("SHA-256");
        try (var input = new java.security.DigestInputStream(Files.newInputStream(file), hash)) {
            input.transferTo(OutputStream.nullOutputStream());
        }
        return HexFormat.of().formatHex(hash.digest());
    }

    private record Access(URI server, String token) {}

    private Access access() throws IOException {
        var properties = new Properties();
        try (var reader = Files.newBufferedReader(CONFIG)) {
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
                                        : HttpRequest.BodyPublishers.ofString(json.toJson(data)))
                        .build();
        var res = http.send(req, HttpResponse.BodyHandlers.ofString());
        if ("sync".equals(path) && (res.statusCode() == 401 || res.statusCode() == 403))
            ManagedProfiles.denied();
        if (res.statusCode() != 200) throw new IOException("HTTP " + res.statusCode());
        return json.fromJson(res.body(), type);
    }

    public synchronized Bundle sync() throws IOException, InterruptedException {
        Access a = access();
        if (!priorToken.equals(a.token)) {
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
        received =
                b.deliveries().stream()
                        .filter(d -> received(a, dir.resolve("artifacts"), d))
                        .map(Delivery::receipt)
                        .toList();
        return b;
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
