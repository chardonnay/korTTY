package de.kortty.antivirus;

import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.WString;
import com.sun.jna.platform.win32.Advapi32Util;
import com.sun.jna.platform.win32.Shell32Util;
import com.sun.jna.platform.win32.ShlObj;
import com.sun.jna.platform.win32.WinReg;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.ptr.PointerByReference;
import com.sun.jna.win32.StdCallLibrary;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** Windows Antimalware Scan Interface. Only pass whole buffers, never approve a file chunk by chunk. */
final class WindowsAmsi {
    static final int MAX_BYTES = 64 * 1024 * 1024;
    private static final String PROVIDERS = "SOFTWARE\\Microsoft\\AMSI\\Providers";

    private WindowsAmsi() {}

    interface Api extends StdCallLibrary {
        int AmsiInitialize(WString application, PointerByReference context);
        int AmsiScanBuffer(Pointer context, byte[] buffer, int length, WString name,
                           Pointer session, IntByReference result);
        void AmsiUninitialize(Pointer context);
    }

    static Path library() {
        Path dll = Path.of(Shell32Util.getFolderPath(ShlObj.CSIDL_SYSTEM), "amsi.dll");
        return Files.isRegularFile(dll) && Advapi32Util.registryKeyExists(WinReg.HKEY_LOCAL_MACHINE, PROVIDERS)
            && Advapi32Util.registryGetKeys(WinReg.HKEY_LOCAL_MACHINE, PROVIDERS).length > 0 ? dll : null;
    }

    static ScanResult scan(Path dll, byte[] bytes, String name) throws InterruptedException {
        if (bytes.length > MAX_BYTES || bytes.length == 0) {
            return ScanResult.unchecked("AMSI requires a nonempty buffer of at most 64 MiB");
        }
        FutureTask<ScanResult> call = new FutureTask<>(() -> {
            Api api = Native.load(dll.toString(), Api.class);
            PointerByReference context = new PointerByReference();
            if (api.AmsiInitialize(new WString("korTTY"), context) != 0 || context.getValue() == null) {
                return ScanResult.unchecked("AMSI initialization failed");
            }
            try {
                IntByReference result = new IntByReference(-1);
                int hr = api.AmsiScanBuffer(context.getValue(), bytes, bytes.length,
                    new WString(name), null, result);
                return verdict(hr, result.getValue());
            } finally {
                api.AmsiUninitialize(context.getValue());
            }
        });
        Thread.ofPlatform().daemon().name("kortty-amsi").start(call);
        try {
            return call.get(Scanners.TIMEOUT.toSeconds(), TimeUnit.SECONDS);
        } catch (ExecutionException e) {
            return ScanResult.unchecked("AMSI unavailable");
        } catch (TimeoutException e) {
            return ScanResult.unchecked("AMSI timed out");
        } finally {
            call.cancel(true);
        }
    }

    static ScanResult verdict(int hresult, int result) {
        if (hresult != 0 || result < 0) {
            return ScanResult.unchecked("AMSI scan failed");
        }
        if (result >= 0x4000 && result <= 0x4fff) {
            // Policy blocks must never offer the technical-error override.
            return new ScanResult(ScanResult.Status.INFECTED, "Blocked by the Windows administrator");
        }
        if (result >= 0x8000) {
            return ScanResult.infected();
        }
        return result <= 1 ? ScanResult.clean() : ScanResult.unchecked("Inconclusive AMSI result");
    }
}
