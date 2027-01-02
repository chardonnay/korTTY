package de.kortty.jobscheduler;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;

import de.kortty.policy.EffectivePolicy;
import de.kortty.antivirus.ScanAction;
import de.kortty.antivirus.ScanBlockedException;
import de.kortty.antivirus.ScanResult;
import de.kortty.antivirus.VirusGuard;
import de.kortty.antivirus.VirusGuardFixture;
import de.kortty.core.AutomationJournalRun;
import de.kortty.model.ServerConnection;
import de.kortty.policy.FileTransferGate;
import de.kortty.policy.PolicyDecision;
import de.kortty.policy.PolicyFeature;
import de.kortty.policy.PolicyFile;
import de.kortty.policy.PolicyIdentity;
import de.kortty.policy.PolicyRule;
import de.kortty.ui.I18n;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;
import static org.testng.Assert.expectThrows;

/**
 * The JobScheduler leg of the {@code file-transfer} policy (D6): SFTP upload, download and sync
 * jobs and rsync jobs fail with the policy message before anything is resolved or connected, and remote-only SFTP
 * actions are not affected.
 */
class JobSchedulerFileTransferPolicyTest {

    private Path dir;

    @Test
    void downloadingAnArchiveAfterCreationNeedsTransferPermission() {
        var archive = job(JobActionType.SFTP_ARCHIVE, dir);
        archive.getAction().setArchiveDownloadAfterCreate(true);
        var denied = runner(policy(PolicyDecision.DENY)).run(archive, "archive");
        assertThat(denied.status()).isEqualTo(JobRunStatus.FAILED);
        assertThat(denied.summary()).isEqualTo(FileTransferGate.check(policy(PolicyDecision.DENY),
            FileTransferGate.Route.JOB_SFTP_DOWNLOAD).reason());
        assertThat(runner(EffectivePolicy.unrestricted()).fileTransferRefusal(archive.getAction())).isEmpty();
    }

    @Test
    void batchStopsOnlyForAConfirmedThreatWhenConfigured() throws Exception {
        var job = job(JobActionType.SFTP_DOWNLOAD, dir);
        var runner = runner(EffectivePolicy.unrestricted());
        var targets = List.of(new ServerConnection(), new ServerConnection());
        for (boolean abort : new boolean[] {false, true}) {
            for (var status : List.of(ScanResult.Status.INFECTED, ScanResult.Status.UNCHECKED)) {
                try (var guard = VirusGuardFixture.scan(status, abort)) {
                    var attempted = new java.util.ArrayList<ServerConnection>();
                    var result = runner.runForTargets(job, targets, AutomationJournalRun.NONE, target -> {
                        attempted.add(target);
                        var blocked = blockedScan();
                        return JobExecutionOutcome.blocked(blocked.getMessage(), blocked.getMessage());
                    });
                    assertThat(result.status()).isEqualTo(JobRunStatus.BLOCKED);
                    if (abort && status == ScanResult.Status.INFECTED) {
                        assertThat(attempted).containsExactly(targets.getFirst());
                        assertThat(result.detail()).doesNotContain("rolling execution");
                    } else {
                        assertThat(attempted).containsExactlyElementsIn(targets);
                    }
                    if (status == ScanResult.Status.UNCHECKED) {
                        assertThat(result.summary()).contains(I18n.get("antivirus.jobWarning", 2));
                    }
                }
            }
        }
    }

    private static ScanBlockedException blockedScan() {
        return expectThrows(ScanBlockedException.class,
            () -> VirusGuard.check(ScanAction.JOB_DOWNLOAD, new byte[] {42}, "fixture"));
    }

    @Test
    void recursiveTransfersKeepTheFirstDetectionAndAbortOnlyForThreats() throws Exception {
        ScanBlockedException detected;
        try (var guard = VirusGuardFixture.scan(ScanResult.Status.INFECTED, false)) {
            detected = JobSchedulerRemoteSession.recordBlocked(null, blockedScan());
        }
        try (var guard = VirusGuardFixture.scan(ScanResult.Status.UNCHECKED, true)) {
            var failure = blockedScan();
            assertThat(JobSchedulerRemoteSession.recordBlocked(null, failure)).isSameInstanceAs(failure);
            assertThat(JobSchedulerRemoteSession.recordBlocked(detected, failure)).isSameInstanceAs(detected);
            expectThrows(ScanBlockedException.class,
                () -> JobSchedulerRemoteSession.recordBlocked(failure, detected));
        }
    }

    @Test
    void aggregateKeepsWarningsForPermittedExternalTransfers() throws Exception {
        var job = job(JobActionType.RSYNC_SYNC, dir);
        try (var guard = VirusGuardFixture.scan(ScanResult.Status.CLEAN, false)) {
            var result = runner(EffectivePolicy.unrestricted()).runForTargets(job,
                List.of(new ServerConnection(), new ServerConnection()), AutomationJournalRun.NONE,
                target -> JobExecutionOutcome.success("Done", null, null, null));
            assertThat(result.status()).isEqualTo(JobRunStatus.SUCCESS);
            assertThat(result.summary()).contains(I18n.get("antivirus.jobWarning", 2));
        }
    }

    @Test
    void interruptedStagedUploadCleansOnlyTheJobsTemporaryPath() {
        var action = job(JobActionType.SFTP_UPLOAD, dir).getAction();
        action.setUseSudo(true);
        action.setSudoStagingEnabled(true);
        var remote = new JobSchedulerRemoteSession(null, null, null, null) {
            String staging;
            String cleanup;

            @Override public void upload(Path local, String path) throws Exception {
                staging = path;
                VirusGuard.check(ScanAction.JOB_UPLOAD, new byte[] {42}, "fixture");
            }

            @Override public CommandResult execute(String command, String stdin) throws IOException {
                cleanup = command;
                throw new IOException("unavailable");
            }
        };
        try (var guard = VirusGuardFixture.scan(ScanResult.Status.INFECTED, false)) {
            var blocked = expectThrows(ScanBlockedException.class, () ->
                runner(EffectivePolicy.unrestricted()).executeUpload(action, "upload", remote, null));
            assertThat(blocked.infected()).isTrue();
            assertThat(blocked.getSuppressed()).hasLength(1);
            assertThat(remote.staging).startsWith("/tmp/kortty-job-");
            assertThat(remote.cleanup).isEqualTo("rm -rf -- " + ShellEscaper.quote(remote.staging));
        }
    }

    @Test
    void externalSyncIsBlockedBeforeResolvingTargetsWhenScanningIsRequired() {
        try (var guard = VirusGuardFixture.scan(ScanResult.Status.CLEAN, false)) {
            var sync = job(JobActionType.RSYNC_SYNC, dir);
            for (var direction : RsyncDirection.values()) {
                sync.getAction().setRsyncDirection(direction);
                var outcome = runner(EffectivePolicy.unrestricted()).run(sync, "scan");
                assertThat(outcome.status()).isEqualTo(JobRunStatus.BLOCKED);
                assertThat(outcome.summary()).contains("rsync");
            }
        }
    }

    @Test
    void scanPrecedesReplacingTheDownloadTarget() throws Exception {
        Path file = Files.writeString(dir.resolve("old.txt"), "old");
        for (var status : ScanResult.Status.values()) {
            try (var guard = VirusGuardFixture.scan(status, false)) {
                Files.writeString(file, "old");
                var in = new java.io.ByteArrayInputStream(new byte[] {42});
                if (status == ScanResult.Status.CLEAN) {
                    JobSchedulerRemoteSession.receive(in, file);
                    assertThat(Files.readString(file)).isEqualTo("*");
                } else {
                    org.testng.Assert.assertThrows(ScanBlockedException.class,
                        () -> JobSchedulerRemoteSession.receive(in, file));
                    assertThat(Files.readString(file)).isEqualTo("old");
                }
            }
        }
    }

    @BeforeMethod
    void createDir() throws IOException {
        dir = Files.createTempDirectory("kortty-job-ftpolicy");
    }

    @AfterMethod(alwaysRun = true)
    void cleanup() throws IOException {
        try (Stream<Path> paths = Files.walk(dir)) {
            paths.sorted(Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
        }
    }

    private static EffectivePolicy policy(PolicyDecision fileTransfer) {
        PolicyRule rule = PolicyRule.builder()
            .features(Map.of(PolicyFeature.FILE_TRANSFER, fileTransfer)).build();
        return EffectivePolicy.resolve(new PolicyFile(1, "ACME", Map.of(), List.of(rule),
            List.of(), List.of(), List.of(), List.of()), new PolicyIdentity() {
                @Override
                public String userName() {
                    return "u";
                }

                @Override
                public Set<String> osGroups() {
                    return Set.of();
                }
            });
    }

    private JobSchedulerJobRunner runner(EffectivePolicy policy) {
        // No app: a job that got past the policy gate would fail while resolving its targets instead.
        return new JobSchedulerJobRunner(null, new JobSchedulerRepository(dir), new JobSchedulerRsyncSupport(null),
            () -> policy);
    }

    private ScheduledJob job(JobActionType type, Path local) {
        JobAction action = new JobAction();
        action.setType(type);
        action.setLocalPath(local.toString());
        action.setRemotePath("/srv/data/report.csv");
        ScheduledJob job = new ScheduledJob();
        job.setName("transfer");
        job.setAction(action);
        return job;
    }

    @Test
    void eachSftpTransferJobFailsWithThePolicyErrorAndTransfersNothing() {
        JobSchedulerJobRunner runner = runner(policy(PolicyDecision.DENY));
        String expected = FileTransferGate.check(policy(PolicyDecision.DENY),
            FileTransferGate.Route.JOB_SFTP_UPLOAD).reason();
        for (JobActionType type : List.of(JobActionType.SFTP_UPLOAD, JobActionType.SFTP_DOWNLOAD,
                JobActionType.SFTP_SYNC, JobActionType.RSYNC_SYNC)) {
            Path local = dir.resolve(type.name().toLowerCase() + ".csv");

            JobExecutionOutcome outcome = runner.run(job(type, local), "run-1");

            assertWithMessage(type.name()).that(outcome.status()).isEqualTo(JobRunStatus.FAILED);
            assertWithMessage(type.name() + ": refused by the gate, not by a later failure")
                .that(outcome.summary()).isEqualTo(expected);
            assertWithMessage(type.name()).that(outcome.stderr()).isEqualTo(expected);
            assertWithMessage(type.name() + " must not write anything locally")
                .that(Files.exists(local)).isFalse();
        }
    }

    @Test
    void remoteOnlySftpActionsAndOtherJobsAreNotRefused() {
        JobSchedulerJobRunner runner = runner(policy(PolicyDecision.DENY));
        for (JobActionType type : List.of(JobActionType.SFTP_DELETE, JobActionType.SFTP_RENAME,
                JobActionType.SFTP_MKDIR, JobActionType.SFTP_CHMOD, JobActionType.SFTP_CHOWN,
                JobActionType.SFTP_COPY_REMOTE, JobActionType.SFTP_ARCHIVE, JobActionType.COMMAND)) {
            JobAction action = new JobAction();
            action.setType(type);
            assertWithMessage(type.name()).that(runner.fileTransferRefusal(action)).isEmpty();
        }
    }

    @Test
    void anAllowingPolicyOrNoPolicyLetsTransferJobsThrough() {
        JobAction upload = new JobAction();
        upload.setType(JobActionType.SFTP_UPLOAD);
        assertThat(runner(policy(PolicyDecision.ALLOW)).fileTransferRefusal(upload)).isEmpty();
        assertThat(runner(EffectivePolicy.unrestricted()).fileTransferRefusal(upload)).isEmpty();
        assertThat(runner(EffectivePolicy.lockdown()).fileTransferRefusal(upload)).isPresent();
    }
}
