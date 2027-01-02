package de.kortty.antivirus;

import java.io.IOException;

/** A refusal is final for these bytes. It must not be retried as a transport failure. */
public final class ScanBlockedException extends IOException {
    private final boolean infected;

    ScanBlockedException(String message, boolean infected) {
        super(message);
        this.infected = infected;
    }

    public boolean infected() {
        return infected;
    }
}
