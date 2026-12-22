package de.kortty.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

/** Boolean filters for exact comma-separated connection tags. AND binds more tightly than OR. */
public final class ConnectionTagFilter {
    private ConnectionTagFilter() {}

    public static List<String> tags(String value) {
        if (value == null || value.isBlank()) return List.of();
        return java.util.Arrays.stream(value.split(",")).map(String::strip)
            .filter(part -> !part.isEmpty()).distinct().toList();
    }

    public static Predicate<ServerConnection> compile(String expression) {
        if (expression == null || expression.isBlank()) {
            throw new IllegalArgumentException("A tag expression is required.");
        }
        List<Predicate<ServerConnection>> alternatives = new ArrayList<>();
        for (String alternative : expression.strip().split("(?i)\\s+OR\\s+", -1)) {
            Predicate<ServerConnection> conjunction = connection -> true;
            for (String term : alternative.split("(?i)\\s+AND\\s+", -1)) {
                String name = term.strip();
                boolean negative = name.toUpperCase(Locale.ROOT).startsWith("NOT ");
                if (negative) name = name.substring(4).strip();
                if (name.isEmpty() || name.contains(",") || name.matches("(?i)(AND|OR|NOT)")
                        || name.matches("(?i).*(\\s+(AND|OR|NOT)|(AND|OR|NOT)\\s+).*")) {
                    throw new IllegalArgumentException("Invalid tag expression.");
                }
                String tag = name;
                Predicate<ServerConnection> test = connection ->
                    tags(connection.getTag()).stream().anyMatch(tag::equalsIgnoreCase);
                conjunction = conjunction.and(negative ? test.negate() : test);
            }
            alternatives.add(conjunction);
        }
        return connection -> !connection.isPlaceholder()
            && alternatives.stream().anyMatch(predicate -> predicate.test(connection));
    }
}
