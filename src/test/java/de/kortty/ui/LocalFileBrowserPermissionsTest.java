package de.kortty.ui;

import de.kortty.antivirus.ScanBlockedException;
import de.kortty.antivirus.ScanResult;
import de.kortty.antivirus.VirusGuard;
import de.kortty.antivirus.VirusGuardFixture;
import java.io.IOException;
import javafx.scene.input.TransferMode;
import org.testng.annotations.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.util.Comparator;
import java.util.EnumSet;

import static com.google.common.truth.Truth.assertThat;
import static org.testng.Assert.expectThrows;

class LocalFileBrowserPermissionsTest {

    @Test
    void convertsOctalPermissionsToPosixString() {
        assertThat(LocalFileBrowser.octalToPosix("755")).isEqualTo("rwxr-xr-x");
        assertThat(LocalFileBrowser.octalToPosix("640")).isEqualTo("rw-r-----");
    }

    @Test
    void validatesOnlyThreeOctalPermissionDigits() {
        assertThat(LocalFileBrowser.isValidOctalPermissions("755")).isTrue();
        assertThat(LocalFileBrowser.isValidOctalPermissions("0755")).isFalse();
        assertThat(LocalFileBrowser.isValidOctalPermissions("888")).isFalse();
        assertThat(LocalFileBrowser.isValidOctalPermissions("rw-r--r--")).isFalse();
    }

    @Test
    void convertsPosixPermissionsToOctal() {
        var permissions = EnumSet.of(
            PosixFilePermission.OWNER_READ,
            PosixFilePermission.OWNER_WRITE,
            PosixFilePermission.OWNER_EXECUTE,
            PosixFilePermission.GROUP_READ,
            PosixFilePermission.GROUP_EXECUTE,
            PosixFilePermission.OTHERS_READ,
            PosixFilePermission.OTHERS_EXECUTE);

        assertThat(LocalFileBrowser.permissionsToOctal(permissions)).isEqualTo("755");
    }

    @Test
    void readsUnixPrincipalNamesFromColonSeparatedFile() throws Exception {
        Path file = Files.createTempFile("kortty-principals", ".txt");
        try {
            Files.writeString(file, """
                # comment
                root:x:0:0:root:/root:/bin/sh
                daniel:x:1000:1000:Daniel:/home/daniel:/bin/zsh

                """);

            assertThat(LocalFileBrowser.readUnixPrincipalNames(file)).containsExactly("daniel", "root").inOrder();
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @Test
    void writesTarOctalWithTrailingNull() {
        byte[] header = new byte[8];

        LocalFileBrowser.writeTarOctal(header, 0, 8, 0755);

        assertThat(new String(header, 0, 7, StandardCharsets.US_ASCII)).isEqualTo("0000755");
        assertThat(header[7]).isEqualTo((byte) 0);
    }

    @Test
    void rejectsTarOctalOverflowInsteadOfTruncating() {
        byte[] header = new byte[8];
        long valueNeedingEightOctalDigits = Long.parseLong("10000000", 8);

        IllegalArgumentException exception = expectThrows(
            IllegalArgumentException.class,
            () -> LocalFileBrowser.writeTarOctal(header, 0, 8, valueNeedingEightOctalDigits));

        assertThat(exception).hasMessageThat().contains("GNU/POSIX extended TAR headers are not supported");
    }

    @Test
    void movesDirectoryIntoExistingDirectoryWithFallback() throws Exception {
        Path root = Files.createTempDirectory("kortty-move-directory");
        try {
            Path source = root.resolve("source");
            Path destination = root.resolve("destination");
            Files.createDirectories(source);
            Files.createDirectories(destination);
            Files.writeString(source.resolve("new.txt"), "new");
            Files.writeString(destination.resolve("existing.txt"), "existing");

            LocalFileBrowser.moveDirectory(source, destination);

            assertThat(Files.exists(source)).isFalse();
            assertThat(Files.readString(destination.resolve("new.txt"))).isEqualTo("new");
            assertThat(Files.readString(destination.resolve("existing.txt"))).isEqualTo("existing");
        } finally {
            deleteTree(root);
        }
    }

    @Test
    void blockedPasteAndDropNeverReplaceOrRemoveOriginals() throws Exception {
        Path root = Files.createTempDirectory("kortty-copy-scan");
        try {
            Path source = Files.createDirectory(root.resolve("source"));
            Path target = Files.createDirectory(root.resolve("target"));
            Path first = Files.writeString(source.resolve("a.txt"), "a");
            Path second = Files.writeString(Files.createDirectory(source.resolve("folder")).resolve("b.txt"), "b");
            Path existing = Files.writeString(target.resolve("a.txt"), "original");
            for (var status : new ScanResult.Status[] { ScanResult.Status.INFECTED, ScanResult.Status.UNCHECKED }) {
                try (var ignored = VirusGuardFixture.scan(status, false)) {
                    assertThat(LocalFileBrowser.dropModes()).asList().containsExactly(TransferMode.COPY);
                    expectThrows(ScanBlockedException.class, () -> LocalFileBrowser.transferLocal(first, existing, false, true));
                    expectThrows(ScanBlockedException.class, () -> LocalFileBrowser.moveDirectory(source, target));
                }
                assertThat(Files.readString(first)).isEqualTo("a");
                assertThat(Files.readString(second)).isEqualTo("b");
                assertThat(Files.readString(existing)).isEqualTo("original");
                assertThat(Files.exists(target.resolve("folder/b.txt"))).isFalse();
            }
            try (var ignored = VirusGuardFixture.scan(ScanResult.Status.CLEAN, false)) {
                LocalFileBrowser.moveDirectory(source, target);
            }
            assertThat(Files.exists(source)).isFalse();
            assertThat(Files.readString(existing)).isEqualTo("a");
            assertThat(Files.readString(target.resolve("folder/b.txt"))).isEqualTo("b");
        } finally {
            deleteTree(root);
        }
    }

    @Test
    void moveRefusesOverlapsAndChangedSourceFiles() throws Exception {
        Path root = Files.createTempDirectory("kortty-copy-overlap");
        try (var ignored = VirusGuardFixture.scan(ScanResult.Status.CLEAN, false)) {
            Path source = Files.createDirectory(root.resolve("source"));
            Path file = Files.writeString(source.resolve("input.txt"), "before");
            expectThrows(IOException.class, () -> LocalFileBrowser.moveDirectory(source, source));
            expectThrows(IOException.class, () -> LocalFileBrowser.moveDirectory(source, source.resolve("child")));
            Path target = root.resolve("dest");
            try (var observer = VirusGuard.observe(result -> {
                try {
                    Files.writeString(file, "changed");
                } catch (IOException e) {
                    throw new java.io.UncheckedIOException(e);
                }
            })) {
                expectThrows(IOException.class, () -> LocalFileBrowser.moveDirectory(source, target));
            }
            assertThat(Files.readString(file)).isEqualTo("changed");
            assertThat(Files.readString(target.resolve("input.txt"))).isEqualTo("before");
        } finally {
            deleteTree(root);
        }
    }

    @Test
    void guardedMoveDoesNotFollowLinksInsideTheDestination() throws Exception {
        Path root = Files.createTempDirectory("kortty-copy-links");
        try (var ignored = VirusGuardFixture.scan(ScanResult.Status.CLEAN, false)) {
            Path source = Files.createDirectory(root.resolve("source"));
            Path target = Files.createDirectory(root.resolve("dest"));
            Path file = Files.writeString(Files.createDirectory(source.resolve("nested")).resolve("input.txt"), "before");
            Path other = Files.createDirectory(root.resolve("other"));
            try {
                Files.createSymbolicLink(target.resolve("nested"), other);
            } catch (IOException | UnsupportedOperationException e) {
                throw new org.testng.SkipException("Symbolic links unavailable", e);
            }
            expectThrows(IOException.class, () -> LocalFileBrowser.moveDirectory(source, target));
            assertThat(Files.readString(file)).isEqualTo("before");
            assertThat(Files.exists(other.resolve("input.txt"))).isFalse();
        } finally {
            deleteTree(root);
        }
    }

    private static void deleteTree(Path root) throws Exception {
        if (!Files.exists(root)) {
            return;
        }
        try (var stream = Files.walk(root)) {
            for (Path path : stream.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        }
    }
}
