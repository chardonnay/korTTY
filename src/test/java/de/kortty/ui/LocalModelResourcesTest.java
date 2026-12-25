package de.kortty.ui;

import org.testng.annotations.Test;

import static com.google.common.truth.Truth.assertThat;

class LocalModelResourcesTest {
    @Test
    void aggregatesMultipleAdaptersInBytes() {
        var reading = LocalModelResources.Usage.parseGpu("128, 4096\r\n256, 8192\r\n");
        assertThat(reading.used()).isEqualTo(384L << 20);
        assertThat(reading.total()).isEqualTo(12288L << 20);
    }

    @Test
    void missingOrInvalidValuesNeverShowAsFreeVram() {
        for (String value : new String[] {"", "N/A, 4096", "12", "30, 20", "-1, 100", "3, 5\nN/A, 2"}) {
            assertThat(LocalModelResources.Usage.parseGpu(value).label()).isEqualTo("—");
        }
    }
}
