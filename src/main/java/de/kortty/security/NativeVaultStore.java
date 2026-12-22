package de.kortty.security;

import com.sun.jna.Library;
import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.NativeLibrary;
import com.sun.jna.NativeLong;
import com.sun.jna.Pointer;
import com.sun.jna.Structure;
import com.sun.jna.WString;
import com.sun.jna.ptr.PointerByReference;
import com.sun.jna.win32.StdCallLibrary;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.concurrent.TimeUnit;

/** A per-profile credential stored by the logged-in operating-system user. */
final class NativeVaultStore {
    private static final String SERVICE = "korTTY vault";
    private final String account;

    NativeVaultStore(Path profile) {
        try {
            account = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(
                profile.toAbsolutePath().normalize().toString().getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) { throw new IllegalStateException(e); }
    }

    void save(char[] password) throws IOException {
        byte[] bytes = new String(password).getBytes(StandardCharsets.UTF_8);
        try {
            if (com.sun.jna.Platform.isWindows()) windowsSave(bytes);
            else if (com.sun.jna.Platform.isMac()) macSave(bytes);
            else if (com.sun.jna.Platform.isLinux()) linux("store", bytes);
            else throw new IOException("Native credential storage is unavailable on this system.");
        } catch (LinkageError unavailable) {
            throw new IOException("Native credential storage is unavailable", unavailable);
        } finally { Arrays.fill(bytes, (byte) 0); }
    }

    char[] load() throws IOException {
        byte[] bytes;
        try {
            bytes = com.sun.jna.Platform.isWindows() ? windowsLoad()
                : com.sun.jna.Platform.isMac() ? macLoad() : linux("lookup", null);
        } catch (LinkageError unavailable) {
            throw new IOException("Native credential storage is unavailable", unavailable);
        }
        if (bytes == null || bytes.length == 0) return null;
        try { return new String(bytes, StandardCharsets.UTF_8).toCharArray(); }
        finally { Arrays.fill(bytes, (byte) 0); }
    }

    void delete() throws IOException {
        try {
            if (com.sun.jna.Platform.isWindows()) {
                if (!Win.INSTANCE.CredDeleteW(target(), 1, 0) && Native.getLastError() != 1168) throw new IOException("Credential deletion failed");
            } else if (com.sun.jna.Platform.isMac()) {
                try (MacQuery query = macQuery()) {
                    int status = Security.INSTANCE.SecItemDelete(query.dictionary);
                    if (status != -25300) check(status);
                }
            } else linux("clear", null);
        } catch (LinkageError unavailable) {
            throw new IOException("Native credential storage is unavailable", unavailable);
        }
    }

    private WString target() { return new WString(SERVICE + "/" + account); }

    @Structure.FieldOrder({"flags", "type", "targetName", "comment", "lastWrittenLow", "lastWrittenHigh", "blobSize", "blob", "persist", "attributeCount", "attributes", "targetAlias", "userName"})
    public static final class Credential extends Structure {
        public int flags, type;
        public Pointer targetName, comment;
        public int lastWrittenLow, lastWrittenHigh, blobSize;
        public Pointer blob;
        public int persist, attributeCount;
        public Pointer attributes, targetAlias, userName;
        public Credential() {}
        public Credential(Pointer pointer) { super(pointer); read(); }
    }
    private interface Win extends StdCallLibrary {
        Win INSTANCE = Native.load("Advapi32", Win.class);
        boolean CredWriteW(Credential credential, int flags);
        boolean CredReadW(WString target, int type, int flags, PointerByReference credential);
        boolean CredDeleteW(WString target, int type, int flags);
        void CredFree(Pointer credential);
    }
    private void windowsSave(byte[] bytes) throws IOException {
        try (Memory name = new Memory((target().length() + 1L) * Native.WCHAR_SIZE);
             Memory blob = new Memory(bytes.length)) {
            name.setWideString(0, target().toString());
            blob.write(0, bytes, 0, bytes.length);
            try {
                Credential credential = new Credential();
                credential.type = 1;
                credential.targetName = name;
                credential.persist = 2;
                credential.blobSize = bytes.length;
                credential.blob = blob;
                if (!Win.INSTANCE.CredWriteW(credential, 0)) throw new IOException("Credential Manager write failed (" + Native.getLastError() + ")");
            } finally { blob.clear(); }
        }
    }
    private byte[] windowsLoad() throws IOException {
        PointerByReference result = new PointerByReference();
        if (!Win.INSTANCE.CredReadW(target(), 1, 0, result)) {
            if (Native.getLastError() == 1168) return null;
            throw new IOException("Credential Manager read failed");
        }
        try {
            Credential credential = new Credential(result.getValue());
            return credential.blob.getByteArray(0, credential.blobSize);
        } finally { Win.INSTANCE.CredFree(result.getValue()); }
    }

    private interface Security extends Library {
        Security INSTANCE = Native.load("Security", Security.class);
        int SecItemAdd(Pointer attributes, PointerByReference result);
        int SecItemUpdate(Pointer query, Pointer attributes);
        int SecItemCopyMatching(Pointer query, PointerByReference result);
        int SecItemDelete(Pointer query);
    }
    private interface CoreFoundation extends Library {
        CoreFoundation INSTANCE = Native.load("CoreFoundation", CoreFoundation.class);
        Pointer CFDictionaryCreateMutable(Pointer allocator, NativeLong capacity, Pointer keyCallbacks, Pointer valueCallbacks);
        void CFDictionarySetValue(Pointer dictionary, Pointer key, Pointer value);
        Pointer CFStringCreateWithCString(Pointer allocator, String string, int encoding);
        Pointer CFDataCreate(Pointer allocator, byte[] bytes, NativeLong length);
        NativeLong CFDataGetLength(Pointer data);
        Pointer CFDataGetBytePtr(Pointer data);
        void CFRelease(Pointer item);
    }
    private static final class MacQuery implements AutoCloseable {
        private static final NativeLibrary CF = NativeLibrary.getInstance("CoreFoundation");
        private static final NativeLibrary SEC = NativeLibrary.getInstance("Security");
        private final Pointer dictionary = CoreFoundation.INSTANCE.CFDictionaryCreateMutable(null, new NativeLong(0),
            CF.getGlobalVariableAddress("kCFTypeDictionaryKeyCallBacks"), CF.getGlobalVariableAddress("kCFTypeDictionaryValueCallBacks"));

        void constant(String key, String value) {
            set(key, SEC.getGlobalVariableAddress(value).getPointer(0));
        }
        void text(String key, String value) {
            putOwned(key, CoreFoundation.INSTANCE.CFStringCreateWithCString(null, value, 0x08000100));
        }
        void data(byte[] value) {
            putOwned("kSecValueData", CoreFoundation.INSTANCE.CFDataCreate(null, value, new NativeLong(value.length)));
        }
        void returnData() {
            set("kSecReturnData", CF.getGlobalVariableAddress("kCFBooleanTrue").getPointer(0));
        }
        private void putOwned(String key, Pointer value) {
            if (value == null) throw new IllegalStateException("Keychain value allocation failed");
            try { set(key, value); }
            finally { CoreFoundation.INSTANCE.CFRelease(value); }
        }
        private void set(String key, Pointer value) {
            CoreFoundation.INSTANCE.CFDictionarySetValue(dictionary, SEC.getGlobalVariableAddress(key).getPointer(0), value);
        }
        @Override public void close() { CoreFoundation.INSTANCE.CFRelease(dictionary); }
    }
    private MacQuery macQuery() {
        MacQuery query = new MacQuery();
        query.constant("kSecClass", "kSecClassGenericPassword");
        query.text("kSecAttrService", SERVICE);
        query.text("kSecAttrAccount", account);
        return query;
    }
    private void macSave(byte[] bytes) throws IOException {
        try (MacQuery attributes = macQuery()) {
            attributes.data(bytes);
            int status = Security.INSTANCE.SecItemAdd(attributes.dictionary, null);
            if (status == -25299) {
                try (MacQuery query = macQuery(); MacQuery changed = new MacQuery()) {
                    changed.data(bytes);
                    check(Security.INSTANCE.SecItemUpdate(query.dictionary, changed.dictionary));
                }
            } else check(status);
        }
    }
    private byte[] macLoad() throws IOException {
        try (MacQuery query = macQuery()) {
            query.returnData();
            query.constant("kSecMatchLimit", "kSecMatchLimitOne");
            PointerByReference result = new PointerByReference();
            int status = Security.INSTANCE.SecItemCopyMatching(query.dictionary, result);
            if (status == -25300) return null;
            check(status);
            Pointer data = result.getValue();
            try {
                long length = CoreFoundation.INSTANCE.CFDataGetLength(data).longValue();
                if (length < 0 || length > 65536) throw new IOException("Invalid Keychain data size");
                return CoreFoundation.INSTANCE.CFDataGetBytePtr(data).getByteArray(0, (int) length);
            } finally { CoreFoundation.INSTANCE.CFRelease(data); }
        }
    }
    private static void check(int status) throws IOException {
        if (status != 0) throw new IOException("Keychain operation failed (" + status + ")");
    }
    private byte[] linux(String action, byte[] bytes) throws IOException {
        if (!com.sun.jna.Platform.isLinux()) throw new IOException("Native credential storage is unavailable.");
        var command = new java.util.ArrayList<>(java.util.List.of("secret-tool", action));
        if ("store".equals(action)) command.add("--label=" + SERVICE);
        command.addAll(java.util.List.of("application", "korTTY", "profile", account));
        Process process = new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.DISCARD).start();
        try {
            try (var input = process.getOutputStream()) {
                if (bytes != null) input.write(java.util.Base64.getEncoder().encode(bytes));
            }
            if (!process.waitFor(15, TimeUnit.SECONDS)) throw new IOException("Secret Service timed out");
            if (process.exitValue() != 0) {
                if ("lookup".equals(action)) return null;
                throw new IOException("Secret Service operation failed");
            }
            if ("lookup".equals(action)) return java.util.Base64.getDecoder().decode(new String(process.getInputStream().readNBytes(65536), StandardCharsets.UTF_8).strip());
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Secret Service interrupted", e);
        } finally { process.destroyForcibly(); }
    }
}
