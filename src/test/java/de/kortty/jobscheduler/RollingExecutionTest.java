package de.kortty.jobscheduler;

import org.testng.annotations.Test;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import static com.google.common.truth.Truth.assertThat;

class RollingExecutionTest {
    @Test
    void canaryFailurePreventsEveryOtherTarget() throws Exception {
        var visited = ConcurrentHashMap.<Integer>newKeySet();
        var outcomes = RollingExecution.run(List.of(1,2,3,4), 2, target -> {
            visited.add(target);
            return JobExecutionOutcome.failed("failed", 1, null, null, null);
        });
        assertThat(visited).containsExactly(1);
        assertThat(outcomes).hasSize(1);
    }

    @Test
    void completesCurrentBatchButDoesNotStartLaterBatches() throws Exception {
        Set<Integer> visited = ConcurrentHashMap.newKeySet();
        var outcomes = RollingExecution.run(List.of(1,2,3,4,5), 2, target -> {
            if (target != 1) assertThat(visited).contains(1);
            visited.add(target);
            return target == 2 ? JobExecutionOutcome.failed("failed", 1, null, null, null)
                : JobExecutionOutcome.success("ok", null, null, null);
        });
        assertThat(visited).containsExactly(1,2,3);
        assertThat(outcomes).hasSize(3);
        assertThat(outcomes.get(1).status()).isEqualTo(JobRunStatus.FAILED);
    }

    @Test
    void allHealthyBatchesRun() throws Exception {
        var results = RollingExecution.run(List.of(1,2,3,4,5), 2,
            target -> JobExecutionOutcome.success("ok", null, null, null));
        assertThat(results).hasSize(5);
    }
    @Test
    void failedHealthCheckRollsBackAndKeepsTheFailedStatus() throws Exception {
        var calls = new java.util.ArrayList<String>();
        var result = RollingExecution.complete(JobExecutionOutcome.success("updated", "update", null, null),
            () -> {
                calls.add("check");
                return JobExecutionOutcome.failed("health failed", 7, null, "health", null);
            }, () -> {
                calls.add("rollback");
                return JobExecutionOutcome.success("rolled back", "rollback output", null, null);
            });
        assertThat(calls).containsExactly("check", "rollback").inOrder();
        assertThat(result.status()).isEqualTo(JobRunStatus.FAILED);
        assertThat(result.exitCode()).isEqualTo(7);
        assertThat(result.stdout()).isEqualTo("update\nrollback output");
        assertThat(result.detail()).contains("rolled back");
    }
}
