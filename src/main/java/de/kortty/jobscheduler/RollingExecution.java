package de.kortty.jobscheduler;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Function;

/** One canary, then bounded parallel batches, stopping before the next batch on any failure. */
final class RollingExecution {
    private RollingExecution() {}

    static <T> List<JobExecutionOutcome> run(List<T> targets, int batchSize,
                                             Function<T, JobExecutionOutcome> action) throws Exception {
        List<JobExecutionOutcome> outcomes = new ArrayList<>();
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            int offset = 0;
            while (offset < targets.size()) {
                int count = offset == 0 ? 1 : Math.min(Math.max(1, batchSize), targets.size() - offset);
                List<Future<JobExecutionOutcome>> batch = new ArrayList<>();
                for (T target : targets.subList(offset, offset + count)) {
                    batch.add(executor.submit(() -> action.apply(target)));
                }
                boolean passed = true;
                for (Future<JobExecutionOutcome> future : batch) {
                    JobExecutionOutcome result;
                    try {
                        result = future.get();
                    } catch (InterruptedException interrupted) {
                        executor.shutdownNow();
                        Thread.currentThread().interrupt();
                        throw interrupted;
                    }
                    outcomes.add(result);
                    passed &= result.status() == JobRunStatus.SUCCESS;
                }
                if (!passed) break;
                offset += count;
            }
        }
        return List.copyOf(outcomes);
    }
    @FunctionalInterface
    interface FollowUp {
        JobExecutionOutcome run() throws Exception;
    }

    /** Evaluate health after a successful action; a successful rollback never masks a failure. */
    static JobExecutionOutcome complete(JobExecutionOutcome action, FollowUp check, FollowUp rollback)
            throws Exception {
        JobExecutionOutcome result = action.status() == JobRunStatus.SUCCESS ? check.run() : action;
        String stdout = action.stdout();
        String stderr = action.stderr();
        String detail = action.detail();
        if (result != action) {
            stdout = join(stdout, result.stdout());
            stderr = join(stderr, result.stderr());
            detail = join(detail, result.summary());
        }
        if (result.status() != JobRunStatus.SUCCESS && rollback != null
                && !Thread.currentThread().isInterrupted()) {
            JobExecutionOutcome undone = rollback.run();
            stdout = join(stdout, undone.stdout());
            stderr = join(stderr, undone.stderr());
            detail = join(detail, undone.summary());
        }
        return new JobExecutionOutcome(result.status(), result.summary(), result.exitCode(), stdout, stderr, detail);
    }

    private static String join(String first, String second) {
        if (first == null || first.isBlank()) return second;
        if (second == null || second.isBlank()) return first;
        return first + "\n" + second;
    }
}
