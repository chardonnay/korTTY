package de.kortty.codingagent;

import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.WinNT;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.win32.StdCallLibrary;

final class WindowsCommandLine {
    private static final int PROCESS_COMMAND_LINE_INFORMATION = 60;

    private interface NtApi extends StdCallLibrary {
        int NtQueryInformationProcess(WinNT.HANDLE process, int infoClass, Memory buffer,
                                      int size, IntByReference returned);
    }

    private static final NtApi API = Native.load("ntdll", NtApi.class);

    private WindowsCommandLine() {}

    static String read(long pid) {
        WinNT.HANDLE process = Kernel32.INSTANCE.OpenProcess(
            WinNT.PROCESS_QUERY_LIMITED_INFORMATION, false, (int) pid);
        if (process == null) {
            return null;
        }
        // A UNICODE_STRING header followed by at most 32767 UTF-16 code units.
        try (Memory buffer = new Memory(65536 + 16)) {
            int status = API.NtQueryInformationProcess(process, PROCESS_COMMAND_LINE_INFORMATION,
                buffer, (int) buffer.size(), new IntByReference());
            if (status != 0) {
                return null;
            }
            int bytes = Short.toUnsignedInt(buffer.getShort(0));
            int offset = 2 * Native.POINTER_SIZE;
            return new String(buffer.getCharArray(offset, bytes / 2));
        } finally {
            Kernel32.INSTANCE.CloseHandle(process);
        }
    }
}
