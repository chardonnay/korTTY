package de.kortty.core;

import de.kortty.jobscheduler.RemoteCommandExecutor;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

/** Collects basic Linux metrics over an existing SSH session with read-only commands. */
public final class LinuxServerMetrics {
    private LinuxServerMetrics() {}

    static final String COMMAND = """
        set -e
        export LC_ALL=C
        cpu() { awk '/^cpu /{for(i=2;i<=9;i++) t+=$i; printf "%.0f %.0f\\n",t,$5+$6; exit}' /proc/stat; }
        set -- $(cpu); total=$1; idle=$2
        sleep 1
        set -- $(cpu)
        awk -v t="$(( $1 - total ))" -v i="$(( $2 - idle ))" 'BEGIN {if(t>0) printf "CPU %.1f\\n",100*(t-i)/t}'
        awk '/^MemTotal:/{t=$2} /^MemAvailable:/{a=$2} END{if(t>0) printf "RAM %.1f\\n",100*(t-a)/t}' /proc/meminfo
        df -P / | awk 'NR==2 {gsub(/%/,"",$5); print "DISK",$5}'
        awk '{print "LOAD",$1,$2,$3}' /proc/loadavg
        awk '{printf "UPTIME %.0f\\n",$1}' /proc/uptime
        awk 'NR>2 && $1!="lo:" {rx+=$2; tx+=$10} END {printf "NETWORK %.0f %.0f\\n",rx,tx}' /proc/net/dev
        """;

    public static Map<String, String> collect(RemoteCommandExecutor remote) throws Exception {
        var result = remote.execute(COMMAND);
        if (result.exitCode() != 0) throw new IOException("Linux metrics unavailable.");
        return parse(result.stdout());
    }

    /** Optional read-only inventory. Programs absent on the server are skipped. */
    public static String collectDetails(RemoteCommandExecutor remote) throws Exception {
        var result = remote.execute("""
            export LC_ALL=C
            printf '%s\\n' '--- Processes ---'
            ps -eo pid,comm,pcpu,pmem --sort=-pcpu | head -21
            if command -v systemctl >/dev/null 2>&1; then
              printf '%s\\n' '--- Failed system services ---'
              timeout 5s systemctl --failed --no-pager --plain 2>&1 | head -21
            fi
            if command -v docker >/dev/null 2>&1; then
              printf '%s\\n' '--- Docker containers ---'
              timeout 5s docker ps --format '{{.Names}} {{.Status}}' 2>&1 | head -21
            fi
            """);
        String text = result.stdout() == null ? "" : result.stdout();
        return text.length() <= 16000 ? text : text.substring(0, 16000);
    }

    /** Per-second receive and transmit byte rates; empty after a counter reset. */
    public static java.util.Optional<double[]> networkRate(String previous, String current, double elapsedSeconds) {
        if (previous == null || current == null || elapsedSeconds <= 0) return java.util.Optional.empty();
        try {
            String[] before = previous.strip().split("\\s+");
            String[] after = current.strip().split("\\s+");
            double receive = (Double.parseDouble(after[0]) - Double.parseDouble(before[0])) / elapsedSeconds;
            double transmit = (Double.parseDouble(after[1]) - Double.parseDouble(before[1])) / elapsedSeconds;
            if (receive < 0 || transmit < 0 || !Double.isFinite(receive) || !Double.isFinite(transmit)) {
                return java.util.Optional.empty();
            }
            return java.util.Optional.of(new double[]{receive, transmit});
        } catch (IllegalArgumentException | IndexOutOfBoundsException invalid) {
            return java.util.Optional.empty();
        }
    }

    static Map<String, String> parse(String output) throws IOException {
        Map<String, String> result = new LinkedHashMap<>();
        for (String line : output.lines().toList()) {
            String[] fields = line.strip().split("\\s+", 2);
            if (fields.length == 2 && fields[1].matches("[0-9. ]+")) {
                switch (fields[0]) {
                    case "CPU", "RAM", "DISK", "LOAD", "UPTIME", "NETWORK" ->
                        result.put(fields[0], fields[1]);
                    default -> { }
                }
            }
        }
        if (!result.keySet().containsAll(java.util.Set.of("CPU", "RAM", "DISK", "LOAD", "UPTIME", "NETWORK"))) {
            throw new IOException("Incomplete Linux metrics.");
        }
        try {
            for (String key : java.util.List.of("CPU", "RAM", "DISK")) {
                double percent = Double.parseDouble(result.get(key));
                if (!Double.isFinite(percent) || percent < 0 || percent > 100) {
                    throw new NumberFormatException(key);
                }
            }
        } catch (NumberFormatException invalid) {
            throw new IOException("Malformed Linux metrics.", invalid);
        }
        return result;
    }
}
