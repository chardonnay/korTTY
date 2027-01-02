package de.kortty.antivirus;

/** A scanner verdict. Diagnostics must never include file data, paths or tool output. */
public record ScanResult(Status status, String detail) {
    public enum Status { CLEAN, INFECTED, UNCHECKED }

    static ScanResult clean() {
        return new ScanResult(Status.CLEAN, "No threat detected");
    }

    static ScanResult infected() {
        return new ScanResult(Status.INFECTED, "Threat detected");
    }

    static ScanResult unchecked(String reason) {
        return new ScanResult(Status.UNCHECKED, reason);
    }
}
