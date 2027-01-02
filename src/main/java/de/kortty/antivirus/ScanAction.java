package de.kortty.antivirus;

/** Policy scopes shared by all entry points, independent of which pane starts a transfer. */
public enum ScanAction {
    EDITOR, PREVIEW, COMPARE, DOWNLOAD, DRAG_OUT, UPLOAD, WRITE_BACK, JOB_UPLOAD, JOB_DOWNLOAD;

    public boolean unattended() {
        return this == JOB_UPLOAD || this == JOB_DOWNLOAD;
    }
}
