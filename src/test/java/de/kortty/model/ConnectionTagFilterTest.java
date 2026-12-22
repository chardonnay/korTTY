package de.kortty.model;

import org.testng.annotations.Test;
import static com.google.common.truth.Truth.assertThat;
import static org.testng.Assert.expectThrows;

class ConnectionTagFilterTest {
    @Test
    void filtersMultipleTagsWithBooleanOperators() {
        var connection = new ServerConnection();
        connection.setTag("production, linux, frankfurt");
        assertThat(ConnectionTagFilter.compile("PRODUCTION AND linux AND NOT maintenance").test(connection)).isTrue();
        assertThat(ConnectionTagFilter.compile("windows OR frankfurt AND production").test(connection)).isTrue();
        assertThat(ConnectionTagFilter.compile("prod").test(connection)).isFalse();
        assertThat(ConnectionTagFilter.compile("production AND NOT linux").test(connection)).isFalse();
        assertThat(connection.getTags()).containsExactly("production", "linux", "frankfurt").inOrder();
    }

    @Test
    void refusesIncompleteExpressions() {
        expectThrows(IllegalArgumentException.class, () -> ConnectionTagFilter.compile("production AND"));
        expectThrows(IllegalArgumentException.class, () -> ConnectionTagFilter.compile("NOT"));
    }
}
