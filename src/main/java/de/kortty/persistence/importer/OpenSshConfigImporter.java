package de.kortty.persistence.importer;

import de.kortty.model.AuthMethod;
import de.kortty.model.JumpServer;
import de.kortty.model.ServerConnection;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Imports static OpenSSH host aliases without executing commands from the configuration. */
public final class OpenSshConfigImporter implements ConnectionImporter {
    private static final long MAX_FILE_BYTES = 1024 * 1024;
    private static final int MAX_FILES = 128;
    private static final Set<String> OPTIONS = Set.of(
        "hostname", "user", "port", "identityfile", "identityagent", "proxyjump", "proxycommand");

    @Override public String getName() { return "OpenSSH"; }
    @Override public String[] getSupportedExtensions() { return new String[]{"sshconfig", "conf"}; }
    @Override public String getFileDescription() { return "OpenSSH config (config, *.sshconfig, *.conf)"; }

    @Override
    public boolean canImport(Path file) {
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        return Files.isRegularFile(file) && (name.equals("config") || name.endsWith(".sshconfig")
            || name.endsWith(".conf"));
    }

    @Override
    public List<ServerConnection> importConnections(Path file) throws IOException {
        List<List<String>> lines = new ArrayList<>();
        Path root = file.toAbsolutePath().normalize().getParent();
        read(file, root, new LinkedHashSet<>(), lines, new int[1]);
        Set<String> aliases = new LinkedHashSet<>();
        for (List<String> line : lines) {
            if (line.getFirst().equalsIgnoreCase("Host")) {
                line.subList(1, line.size()).stream().filter(OpenSshConfigImporter::concrete).forEach(aliases::add);
            }
        }
        List<ServerConnection> result = new ArrayList<>();
        for (String alias : aliases) {
            Map<String, String> options = resolve(alias, lines);
            ServerConnection connection = create(alias, options);
            String proxy = options.get("proxyjump");
            if (proxy != null && !proxy.equalsIgnoreCase("none")) {
                connection.setJumpServer(jump(proxy, lines, alias));
            }
            result.add(connection);
        }
        return result;
    }

    private static boolean concrete(String alias) {
        return !alias.isBlank() && !alias.startsWith("!") && !alias.contains("*") && !alias.contains("?");
    }

    private static void read(Path file, Path root, Set<Path> stack, List<List<String>> output,
                             int[] fileCount) throws IOException {
        Path resolved = file.toRealPath();
        if (++fileCount[0] > MAX_FILES || stack.size() >= 16 || !stack.add(resolved)
                || Files.size(resolved) > MAX_FILE_BYTES) {
            throw new IOException("OpenSSH config exceeds import limits or contains an Include cycle.");
        }
        try {
            boolean hostBlock = false;
            for (String raw : Files.readAllLines(resolved)) {
                List<String> tokens = tokenize(raw);
                if (tokens.isEmpty()) continue;
                String directive = tokens.getFirst().toLowerCase(Locale.ROOT);
                if (directive.equals("match")) {
                    throw new IOException("OpenSSH Match blocks require manual import.");
                }
                if (directive.equals("host")) hostBlock = true;
                if (directive.equals("include")) {
                    if (hostBlock) throw new IOException("Conditional OpenSSH Include requires manual import.");
                    for (String include : tokens.subList(1, tokens.size())) {
                        Path pattern = root.resolve(expandHome(include)).normalize();
                        Path directory = pattern.getParent();
                        if (directory != null && (directory.toString().contains("*") || directory.toString().contains("?"))) {
                            throw new IOException("OpenSSH Include wildcard directories require manual import.");
                        }
                        if (directory != null && Files.isDirectory(directory)) {
                            try (var files = Files.newDirectoryStream(directory, pattern.getFileName().toString())) {
                                List<Path> matches = new ArrayList<>();
                                for (Path match : files) if (Files.isRegularFile(match)) matches.add(match);
                                matches.sort(Path::compareTo);
                                for (Path match : matches) read(match, root, stack, output, fileCount);
                            }
                        }
                    }
                } else {
                    output.add(tokens);
                }
            }
        } finally {
            stack.remove(resolved);
        }
    }

    static List<String> tokenize(String line) throws IOException {
        List<String> tokens = new ArrayList<>();
        StringBuilder token = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                quoted = !quoted;
            } else if (c == '#' && !quoted) {
                break;
            } else if (!quoted && (Character.isWhitespace(c) || (c == '=' && tokens.isEmpty()))) {
                if (!token.isEmpty()) {
                    tokens.add(token.toString());
                    token.setLength(0);
                }
            } else {
                token.append(c);
            }
        }
        if (quoted) throw new IOException("Unterminated quote in OpenSSH config.");
        if (!token.isEmpty()) tokens.add(token.toString());
        if (tokens.size() > 1 && tokens.get(1).equals("=")) tokens.remove(1);
        return tokens;
    }

    private static Map<String, String> resolve(String alias, List<List<String>> lines) throws IOException {
        Map<String, String> options = new LinkedHashMap<>();
        boolean active = true;
        for (List<String> line : lines) {
            String key = line.getFirst().toLowerCase(Locale.ROOT);
            if (key.equals("host")) {
                active = matches(alias, line.subList(1, line.size()));
            } else if (active && OPTIONS.contains(key)) {
                if (line.size() < 2) throw new IOException("Missing OpenSSH option: " + key);
                options.putIfAbsent(key, line.get(1));
            }
        }
        if (options.containsKey("proxycommand") && !options.get("proxycommand").equalsIgnoreCase("none")) {
            throw new IOException("OpenSSH ProxyCommand must be configured manually for " + alias);
        }
        return options;
    }

    private static boolean matches(String alias, List<String> patterns) {
        boolean positive = false;
        for (String pattern : patterns) {
            boolean negative = pattern.startsWith("!");
            String value = negative ? pattern.substring(1) : pattern;
            StringBuilder regex = new StringBuilder();
            for (char c : value.toCharArray()) {
                regex.append(c == '*' ? ".*" : c == '?' ? "." : Pattern.quote(String.valueOf(c)));
            }
            if (Pattern.compile(regex.toString(), Pattern.CASE_INSENSITIVE).matcher(alias).matches()) {
                if (negative) return false;
                positive = true;
            }
        }
        return positive;
    }

    private static ServerConnection create(String alias, Map<String, String> options) throws IOException {
        String host = options.getOrDefault("hostname", alias).replace("%h", alias);
        String user = options.getOrDefault("user", System.getProperty("user.name"));
        int port = port(options.getOrDefault("port", "22"));
        ServerConnection connection = new ServerConnection(alias, host, port, user);
        String identity = options.get("identityfile");
        if (identity != null && !identity.equalsIgnoreCase("none")) {
            identity = expandHome(identity).replace("%h", host).replace("%n", alias)
                .replace("%r", user).replace("%p", Integer.toString(port))
                .replace("%d", System.getProperty("user.home"));
            if (identity.contains("%")) throw new IOException("Unsupported IdentityFile token for " + alias);
            connection.setPrivateKeyPath(identity);
            connection.setAuthMethod(AuthMethod.PUBLIC_KEY);
        } else if (options.containsKey("identityagent") && !"none".equalsIgnoreCase(options.get("identityagent"))) {
            String agent = options.get("identityagent");
            if (!agent.equals("SSH_AUTH_SOCK") && !agent.equals("$SSH_AUTH_SOCK"))
                throw new IOException("Custom IdentityAgent sockets require manual configuration.");
            connection.setAuthMethod(AuthMethod.PUBLIC_KEY);
            connection.setPrivateKeyPath(de.kortty.core.SystemSshAgent.OPENSSH);
        }
        return connection;
    }

    private static JumpServer jump(String value, List<List<String>> lines, String targetAlias) throws IOException {
        List<JumpServer> route = new ArrayList<>();
        Set<String> visited = new LinkedHashSet<>();
        visited.add(targetAlias.toLowerCase(Locale.ROOT));
        appendRoute(value, lines, visited, route);
        if (route.size() > JumpServer.MAX_HOPS) throw new IOException("Too many ProxyJump hops.");
        JumpServer first = route.getFirst();
        first.setAdditionalHops(route.subList(1, route.size()));
        return first;
    }

    private static void appendRoute(String value, List<List<String>> lines, Set<String> visited,
                                    List<JumpServer> route) throws IOException {
        boolean first = true;
        for (String endpoint : value.split(",", -1)) {
            if (endpoint.isBlank()) throw new IOException("Empty ProxyJump endpoint.");
            route.add(jumpHop(endpoint.strip(), lines, visited, route, first));
            first = false;
        }
    }

    private static JumpServer jumpHop(String value, List<List<String>> lines, Set<String> visited,
                                      List<JumpServer> route, boolean first) throws IOException {
        if (value.contains("%")) {
            throw new IOException("Token-based ProxyJump requires manual configuration.");
        }
        String user = null;
        int at = value.lastIndexOf('@');
        if (at >= 0) {
            user = value.substring(0, at);
            value = value.substring(at + 1);
        }
        String explicitPort = null;
        if (value.startsWith("[")) {
            int end = value.indexOf(']');
            if (end < 0) throw new IOException("Invalid ProxyJump address.");
            if (end + 1 < value.length()) {
                if (value.charAt(end + 1) != ':') throw new IOException("Invalid ProxyJump address.");
                explicitPort = value.substring(end + 2);
            }
            value = value.substring(1, end);
        } else if (value.indexOf(':') == value.lastIndexOf(':') && value.contains(":")) {
            int colon = value.indexOf(':');
            explicitPort = value.substring(colon + 1);
            value = value.substring(0, colon);
        }
        Map<String, String> options = resolve(value, lines);
        if (visited.size() > JumpServer.MAX_HOPS || !visited.add(value.toLowerCase(Locale.ROOT)))
            throw new IOException("ProxyJump contains a cycle or too many hops.");
        String nested = options.getOrDefault("proxyjump", "none");
        if (first && !nested.equalsIgnoreCase("none")) appendRoute(nested, lines, visited, route);
        if (user != null) options.put("user", user);
        if (explicitPort != null) options.put("port", explicitPort);
        ServerConnection endpoint = create(value, options);
        JumpServer jump = new JumpServer(endpoint.getHost(), endpoint.getPort(), endpoint.getUsername());
        jump.setEnabled(true);
        jump.setAuthMethod(endpoint.getAuthMethod());
        jump.setPrivateKeyPath(endpoint.getPrivateKeyPath());
        return jump;
    }

    private static int port(String value) throws IOException {
        try {
            int port = Integer.parseInt(value);
            if (port > 0 && port <= 65535) return port;
        } catch (NumberFormatException ignored) {
            // Report the same configuration error for every invalid port.
        }
        throw new IOException("Invalid OpenSSH port.");
    }

    private static String expandHome(String path) {
        return path.startsWith("~/") ? System.getProperty("user.home") + path.substring(1) : path;
    }
}
