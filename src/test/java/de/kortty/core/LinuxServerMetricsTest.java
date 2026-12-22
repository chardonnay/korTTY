package de.kortty.core;

import org.testng.annotations.Test;
import java.io.IOException;
import static com.google.common.truth.Truth.assertThat;
import static org.testng.Assert.expectThrows;

class LinuxServerMetricsTest {
    @Test
    void parsesOnlyRecognizedNumericFields() throws Exception {
        var metrics = LinuxServerMetrics.parse("""
            CPU 10.1
            RAM 30.0
            DISK 45
            LOAD 0.1 0.2 0.3
            UPTIME 3600
            NETWORK 10000 20000
            UNKNOWN 123
            """);
        assertThat(metrics).hasSize(6);
        assertThat(metrics.get("CPU")).isEqualTo("10.1");
        assertThat(metrics.get("NETWORK")).isEqualTo("10000 20000");
    }

    @Test
    void computesRatesAndRejectsCounterResets() {
        assertThat(LinuxServerMetrics.networkRate("1000 2000", "3048 6096", 2).orElseThrow())
            .isEqualTo(new double[]{1024, 2048});
        assertThat(LinuxServerMetrics.networkRate("1000 2000", "1 5", 2)).isEmpty();
    }

    @Test
    void refusesIncompleteMetrics() {
        expectThrows(IOException.class, () -> LinuxServerMetrics.parse("CPU 0.0"));
    }
}
