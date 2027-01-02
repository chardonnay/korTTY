package de.kortty.model;

import de.kortty.antivirus.ScanAction;
import jakarta.xml.bind.annotation.XmlAccessType;
import jakarta.xml.bind.annotation.XmlAccessorType;
import jakarta.xml.bind.annotation.XmlElement;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Persistent local choices. Absent settings leave scanning off until setup. */
@XmlAccessorType(XmlAccessType.FIELD)
public final class AntivirusSettings {
    public static final Set<String> SCANNERS = Set.of("amsi", "clamav", "eset", "sophos", "avast", "withsecure");

    private boolean enabled;
    private String scanner = "auto";
    private String onError = "block";
    private boolean abortBatch;
    private boolean autoUpdate = true;
    private boolean promptDismissed;

    // Store only exceptions. Future actions start protected on an already configured machine.
    @XmlElement(name = "disabledAction")
    private List<String> disabledActions = new ArrayList<>();

    public AntivirusSettings() { }

    public AntivirusSettings(AntivirusSettings source) {
        enabled = source.enabled;
        scanner = source.getScanner();
        onError = source.getOnError();
        abortBatch = source.abortBatch;
        autoUpdate = source.autoUpdate;
        promptDismissed = source.promptDismissed;
        disabledActions = new ArrayList<>(source.disabledActions);
    }

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }

    public String getScanner() {
        return scanner != null && SCANNERS.contains(scanner) ? scanner : "auto";
    }

    public void setScanner(String scanner) { this.scanner = scanner; }

    public String getOnError() {
        return "ask".equals(onError) || "warn".equals(onError) ? onError : "block";
    }

    public void setOnError(String onError) { this.onError = onError; }
    public boolean isAbortBatch() { return abortBatch; }
    public void setAbortBatch(boolean abortBatch) { this.abortBatch = abortBatch; }
    public boolean isAutoUpdate() { return autoUpdate; }
    public void setAutoUpdate(boolean autoUpdate) { this.autoUpdate = autoUpdate; }
    public boolean isPromptDismissed() { return promptDismissed; }
    public void setPromptDismissed(boolean promptDismissed) { this.promptDismissed = promptDismissed; }

    public boolean isScanEnabled(ScanAction action) {
        return !disabledActions.contains(action.name());
    }

    public void setScanEnabled(ScanAction action, boolean enabled) {
        if (enabled) {
            disabledActions.removeIf(action.name()::equals);
        } else if (isScanEnabled(action)) {
            disabledActions.add(action.name());
        }
    }
}
