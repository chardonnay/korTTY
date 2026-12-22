package de.kortty.security;

import org.testng.SkipException;
import org.testng.annotations.Test;
import java.nio.file.Files;
import static com.google.common.truth.Truth.assertThat;

class NativeVaultStoreTest {
    @Test
    void windowsCredentialManagerRoundTripAndRestart() throws Exception {
        if (!com.sun.jna.Platform.isWindows()) throw new SkipException("Windows Credential Manager required");
        nativeCredentialRoundTripAndRestart();
    }

    @Test
    void macKeychainRoundTripAndRestart() throws Exception {
        if (!com.sun.jna.Platform.isMac() || !"1".equals(System.getenv("KORTTY_KEYCHAIN_TEST"))) {
            throw new SkipException("Unlocked macOS login Keychain and KORTTY_KEYCHAIN_TEST=1 required");
        }
        nativeCredentialRoundTripAndRestart();
    }

    private void nativeCredentialRoundTripAndRestart() throws Exception {
        var profile = Files.createTempDirectory("kortty-native-vault-test");
        var manager = new MasterPasswordManager(profile);
        var nativeStore = new NativeVaultStore(profile);
        manager.setNativeAutoUnlock(true);
        try {
            assertThat(manager.tryAutoUnlock()).isFalse();
            manager.setupPassword("demo-native-password".toCharArray());
            manager.saveAutoUnlockPassword("stale-native-password".toCharArray());
            var stale = new MasterPasswordManager(profile);
            stale.setNativeAutoUnlock(true);
            assertThat(stale.tryAutoUnlock()).isFalse();
            manager.saveAutoUnlockPassword("demo-native-password".toCharArray());
            assertThat(Files.readString(profile.resolve("master.autounlock"))).isEqualTo("native-vault-v1");
            var restarted = new MasterPasswordManager(profile);
            restarted.setNativeAutoUnlock(true);
            assertThat(restarted.tryAutoUnlock()).isTrue();
            assertThat(new String(restarted.getMasterPassword())).isEqualTo("demo-native-password");
            restarted.clearAutoUnlockPassword();
            assertThat(nativeStore.load()).isNull();
            assertThat(restarted.hasAutoUnlockPassword()).isFalse();
        } finally {
            nativeStore.delete();
            manager.clear();
            try (var files = Files.walk(profile)) {
                for (var file : files.sorted(java.util.Comparator.reverseOrder()).toList()) {
                    Files.deleteIfExists(file);
                }
            }
        }
    }
}
