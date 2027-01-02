package de.kortty.core.sftp.transfer;

import de.kortty.antivirus.ScanResult;
import de.kortty.ui.I18n;
import de.kortty.ui.sftp.SftpTransferRowModel;
import org.testng.annotations.Test;

import java.nio.file.Path;

import static com.google.common.truth.Truth.assertThat;

class TransferScanReportTest {
    @Test
    void distinguishesWarningFromRejectionAndClearsPriorVerdictOnRetry() {
        var batch = new TransferBatch(TransferDirection.UPLOAD, "/", ConflictAction.OVERWRITE);
        TransferItem clean = add(batch, "a.txt", ScanResult.Status.CLEAN);
        TransferItem blocked = add(batch, "b.txt", ScanResult.Status.INFECTED);
        TransferItem warned = add(batch, "c.txt", ScanResult.Status.UNCHECKED);
        clean.finish(TransferState.DONE, null);
        blocked.markScanBlocked();
        blocked.fail("blocked", false);
        warned.finish(TransferState.DONE, null);
        assertThat(SftpTransferRowModel.batchSummary(batch)).contains(I18n.get("antivirus.batch", 1, 1, 1, 0));

        blocked.resetForRun();
        assertThat(blocked.scanBlocked()).isFalse();
        assertThat(blocked.scanStatus()).isNull();
        blocked.noteScan(new ScanResult(ScanResult.Status.CLEAN, ""));
        blocked.finish(TransferState.DONE, null);
        assertThat(SftpTransferRowModel.batchFinished(batch)).isEqualTo(I18n.get("antivirus.batch", 2, 0, 1, 0));
    }

    private static TransferItem add(TransferBatch batch, String name, ScanResult.Status status) {
        var file = TransferItem.upload(batch, null, TransferItem.Kind.FILE, Path.of(name), "/", name, 5);
        batch.add(file);
        file.noteScan(new ScanResult(status, ""));
        return file;
    }
}
