package de.kortty.antivirus;

import de.kortty.model.AntivirusSettings;
import de.kortty.policy.EffectivePolicy;

public final class VirusGuardFixture {
    private VirusGuardFixture() {}
    public static VirusGuard.Observation scan(ScanResult.Status status, boolean abort) {
        AntivirusSettings settings = new AntivirusSettings();
        settings.setEnabled(true);
        settings.setAbortBatch(abort);
        return VirusGuard.use(new VirusGuard.Context(settings, EffectivePolicy.unrestricted().antivirus(),
            () -> new ScanResult(status, "fixture")));
    }
}
