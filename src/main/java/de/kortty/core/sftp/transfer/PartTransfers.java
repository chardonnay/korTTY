package de.kortty.core.sftp.transfer;

import de.kortty.antivirus.ScanAction;
import de.kortty.antivirus.VirusGuard;
import de.kortty.ui.I18n;
import org.apache.sshd.sftp.client.SftpClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

/**
 * One file transfer through a part file: the bytes go to {@code <name>.kortty-part} and the part
 * replaces the target only when it is complete.
 *
 * <p>Uploads create the remote part with {@code Write+Create+Exclusive}, so a part that already
 * exists (another transfer, a leftover, a planted symbolic link) is refused with
 * {@link PartExistsException} and never truncated. When the existing target belongs to another
 * user, the upload writes it in place instead (see {@link RemoteFinalizer}).
 *
 * <p>Downloads create the local part exclusively and owner-only and move it onto the target with
 * the permissions described in {@link LocalFinalizer}.
 *
 * <p>On an explicit cancel the part is deleted. A scan rejection also removes the download. Otherwise an unfinished part is kept, so the transfer
 * can be resumed: with a {@link ResumeContext}, a later run asks {@link ResumePlanner} whether the
 * part can be continued, re-reads the last bytes before the offset on both sides, and either
 * continues at that offset or deletes the part and starts over. Without a context an existing part
 * stops the transfer with {@link PartExistsException}.
 */
public final class PartTransfers {

    private static final Logger logger = LoggerFactory.getLogger(PartTransfers.class);

    /** Open modes of a fresh remote part: the server refuses it if anything has that name. */
    public static final Set<SftpClient.OpenMode> FRESH_PART = java.util.Collections.unmodifiableSet(
        EnumSet.of(SftpClient.OpenMode.Write, SftpClient.OpenMode.Create, SftpClient.OpenMode.Exclusive));

    private PartTransfers() {
    }

    /** Open modes of a resumed remote part: read for the overlap check, write to continue; never created. */
    static final Set<SftpClient.OpenMode> RESUMED_PART = java.util.Collections.unmodifiableSet(
        EnumSet.of(SftpClient.OpenMode.Read, SftpClient.OpenMode.Write));

    /**
     * What a finished transfer did.
     *
     * @param bytes the bytes copied in this run
     * @param resumedFrom the offset an existing part was continued at, 0 for a full copy
     */
    public record Outcome(long bytes, FinalizeMethod method, long resumedFrom) {
        public Outcome(long bytes, FinalizeMethod method) {
            this(bytes, method, 0);
        }
    }

    /**
     * Uploads {@code localFile} to {@code remoteTarget} through a remote part.
     *
     * @param cleanupClient the client that deletes the part after a cancel (the primary one, since
     *     a cancel may have closed {@code client}); {@code null} uses {@code client}
     */
    public static Outcome upload(SftpClient client, SftpClient cleanupClient, Path localFile, String remoteTarget,
            TransferProgressListener listener, TransferCancellation cancel) throws IOException {
        return upload(client, cleanupClient, localFile, remoteTarget, null, listener, cancel);
    }

    /**
     * Uploads {@code localFile} to {@code remoteTarget} through a remote part, continuing a part an
     * interrupted run left when {@code resume} allows it (see {@link ResumePlanner}).
     *
     * @param resume where the transfer is recorded, or {@code null} to never resume
     */
    public static Outcome upload(SftpClient client, SftpClient cleanupClient, Path localFile, String remoteTarget,
            ResumeContext resume, TransferProgressListener listener, TransferCancellation cancel) throws IOException {
        return upload(client, cleanupClient, localFile, remoteTarget, resume, PartRetention.KEEP_ON_FAILURE,
            listener, cancel);
    }

    /**
     * Uploads {@code localFile} to {@code remoteTarget} through a remote part, keeping or removing
     * the part of an unfinished run as {@code retention} says. A kept part is only resumable with a
     * {@code resume} context, so {@link PartRetention#KEEP} without one removes it on cancel.
     */
    public static Outcome upload(SftpClient client, SftpClient cleanupClient, Path localFile, String remoteTarget,
            ResumeContext resume, PartRetention retention, TransferProgressListener listener,
            TransferCancellation cancel) throws IOException {
        return upload(ScanAction.UPLOAD, client, cleanupClient, localFile, remoteTarget, resume, retention, listener, cancel);
    }

    /** An external edit uses its own switch unless the underlying transfer is mandatory. */
    public static Outcome upload(ScanAction operation, SftpClient client,
            SftpClient cleanupClient, Path localFile, String remoteTarget, ResumeContext resume,
            PartRetention retention, TransferProgressListener listener, TransferCancellation cancel)
            throws IOException {
        ScanAction action = VirusGuard.forOperation(operation, ScanAction.UPLOAD);
        Objects.requireNonNull(client, "client");
        Objects.requireNonNull(retention, "retention");
        Objects.requireNonNull(localFile, "localFile");
        cancel.throwIfCancelled();
        try (var source = VirusGuard.prepare(action, localFile)) {
            return uploadPrepared(client, cleanupClient, source.path(), remoteTarget, resume, retention,
                listener, cancel, !source.path().equals(localFile));
        }
    }

    private static Outcome uploadPrepared(SftpClient client, SftpClient cleanupClient, Path localFile,
            String remoteTarget, ResumeContext resume, PartRetention retention, TransferProgressListener listener,
            TransferCancellation cancel, boolean scanned) throws IOException {
        cancel.throwIfCancelled();
        SftpClient cleanup = cleanupClient == null ? client : cleanupClient;
        String part = PartFiles.remotePart(remoteTarget);
        SftpClient.Attributes target = RemoteFinalizer.lstatOrNull(client, remoteTarget);
        if (target != null && target.isSymbolicLink()) {
            throw new IOException(I18n.get("sftp.error.targetIsSymlink", remoteTarget));
        }
        if (target != null && target.isDirectory()) {
            throw new IOException(I18n.get("sftp.error.targetIsDirectory", remoteTarget));
        }

        BasicFileAttributes local = Files.readAttributes(localFile, BasicFileAttributes.class);
        long resumeFrom = 0;
        SftpClient.CloseableHandle handle = null;
        if (resume != null) {
            ResumePlanner.SourceState source = new ResumePlanner.SourceState(local.size(),
                local.lastModifiedTime().toMillis());
            ResumeIndex.Entry entry = resume.entry();
            ResumePlanner.Decision decision = ResumePlanner.plan(entry, source, remotePartState(client, part), true);
            if (decision.kind() == ResumePlanner.Kind.RESUME) {
                handle = openResumedRemotePart(client, part, decision.offset(), entry);
                try {
                    if (handle != null && !remoteOverlapMatches(client, handle, localFile, decision.offset(), scanned, cancel)) {
                        closeQuietly(handle);
                        handle = null;
                        decision = new ResumePlanner.Decision(ResumePlanner.Kind.RESTART, 0,
                            ResumePlanner.Reason.OVERLAP_MISMATCH);
                    }
                } catch (IOException | RuntimeException e) {
                    closeQuietly(handle);
                    throw e;
                }
                if (handle == null && decision.kind() == ResumePlanner.Kind.RESUME) {
                    decision = new ResumePlanner.Decision(ResumePlanner.Kind.RESTART, 0,
                        ResumePlanner.Reason.PART_CHANGED);
                }
            }
            if (decision.kind() == ResumePlanner.Kind.RESUME) {
                resumeFrom = decision.offset();
                logger.debug("Resuming the upload to {} at byte {}", remoteTarget, resumeFrom);
            } else {
                if (decision.kind() == ResumePlanner.Kind.RESTART) {
                    logger.debug("Restarting the upload to {}: {}", remoteTarget, decision.reason());
                    ResumePlanner.PartState now = remotePartState(client, part);
                    if (now.exists()) {
                        requirePartOfOurs(entry, now, true, part);
                        client.remove(part);
                    }
                }
                if (entry != null) {
                    resume.forget();
                }
            }
        }

        boolean fresh = handle == null;
        if (fresh) {
            handle = openFreshRemotePart(client, part);
        }
        boolean handleOpen = true;
        boolean partPresent = true;
        try {
            SftpClient.Attributes partAttributes = client.stat(handle);
            if (target != null) {
                Boolean own = RemoteFinalizer.ownedByLogin(partAttributes, target);
                if (!Boolean.TRUE.equals(own)) {
                    // Another user's file (or unknown owner): a rename would take it over. Write in place.
                    handle.close();
                    handleOpen = false;
                    client.remove(part);
                    partPresent = false;
                    if (resume != null) {
                        resume.forget();
                    }
                    logger.debug("Writing {} in place: owner {}", remoteTarget, own == null ? "unknown" : "differs");
                    long bytes = SftpStreamCopier.upload(client, remoteTarget, localFile, 0,
                        SftpStreamCopier.REPLACE, listener, cancel);
                    return new Outcome(bytes, FinalizeMethod.IN_PLACE);
                }
            }
            if (resume != null && fresh) {
                resume.recordStart(local.size(), local.lastModifiedTime().toMillis(),
                    RemoteFinalizer.ownerKey(partAttributes));
            }
            long bytes = SftpStreamCopier.uploadToHandle(client, handle, part, localFile, resumeFrom, listener, cancel);
            RemoteFinalizer.applyTargetAttributes(client, handle, target);
            RemoteFinalizer.fsyncIfSupported(client, handle);
            handle.close();
            handleOpen = false;
            cancel.throwIfCancelled();
            FinalizeMethod method = RemoteFinalizer.finalizeUpload(client, part, remoteTarget, target != null);
            partPresent = false;
            if (resume != null) {
                resume.forget();
            }
            return new Outcome(bytes, method, resumeFrom);
        } catch (IOException | RuntimeException failure) {
            if (handleOpen) {
                closeQuietly(handle);
            }
            // Cancelling can close the channel during metadata or finalization as well as copying.
            boolean cancelled = failure instanceof TransferCancelledException || cancel.isCancelled();
            boolean keep = cancelled ? retention.keepOnCancel() && resume != null : retention.keepOnFailure();
            if (!keep) {
                if (partPresent) {
                    removeRemoteQuietly(cleanup, part);
                }
                if (resume != null) {
                    resume.forget();
                }
            } else if (resume != null && partPresent) {
                recordRemotePart(resume, cleanup, part);
            }
            if (cancelled && !(failure instanceof TransferCancelledException)) {
                throw new TransferCancelledException(failure);
            }
            throw failure;
        }
    }

    /**
     * Downloads {@code remoteSource} to {@code localTarget} through a local part next to it. The
     * caller validated {@code localTarget} with {@link LocalNames#localChild(Path, String)}.
     */
    public static Outcome download(SftpClient client, String remoteSource, Path localTarget,
            TransferProgressListener listener, TransferCancellation cancel) throws IOException {
        return download(client, remoteSource, localTarget, null, listener, cancel);
    }

    /**
     * Downloads {@code remoteSource} to {@code localTarget} through a local part, continuing a part
     * an interrupted run left when {@code resume} allows it (see {@link ResumePlanner}).
     *
     * @param resume where the transfer is recorded, or {@code null} to never resume
     */
    public static Outcome download(SftpClient client, String remoteSource, Path localTarget, ResumeContext resume,
            TransferProgressListener listener, TransferCancellation cancel) throws IOException {
        return download(client, remoteSource, localTarget, resume, PartRetention.KEEP_ON_FAILURE, listener, cancel);
    }

    /**
     * Downloads {@code remoteSource} to {@code localTarget} through a local part, keeping or
     * removing the part of an unfinished run as {@code retention} says (see
     * {@link #upload(SftpClient, SftpClient, Path, String, ResumeContext, PartRetention, TransferProgressListener, TransferCancellation)}).
     */
    public static Outcome download(SftpClient client, String remoteSource, Path localTarget, ResumeContext resume,
            PartRetention retention, TransferProgressListener listener, TransferCancellation cancel)
            throws IOException {
        return download(ScanAction.DOWNLOAD, client, remoteSource, localTarget, resume, retention, listener, cancel);
    }

    /** An external edit uses its own switch unless the underlying transfer is mandatory. */
    public static Outcome download(ScanAction operation, SftpClient client,
            String remoteSource, Path localTarget, ResumeContext resume,
            PartRetention retention, TransferProgressListener listener, TransferCancellation cancel)
            throws IOException {
        ScanAction action = VirusGuard.forOperation(operation, ScanAction.DOWNLOAD);
        Objects.requireNonNull(client, "client");
        Objects.requireNonNull(retention, "retention");
        Objects.requireNonNull(localTarget, "localTarget");
        cancel.throwIfCancelled();
        SftpClient.Attributes source = client.stat(remoteSource);
        if (source.isDirectory()) {
            throw new IOException(I18n.get("sftp.error.targetIsDirectory", remoteSource));
        }
        LocalFinalizer.requireReplaceableTarget(localTarget);
        Path part = PartFiles.localPart(localTarget);
        Long sourceMtime = source.getModifyTime() == null ? null : source.getModifyTime().toMillis();

        long resumeFrom = 0;
        LocalFinalizer.LocalPart localPart = null;
        if (resume != null) {
            ResumeIndex.Entry entry = resume.entry();
            ResumePlanner.Decision decision = ResumePlanner.plan(entry,
                new ResumePlanner.SourceState(source.getSize(), sourceMtime), LocalFinalizer.partState(part), false);
            if (decision.kind() == ResumePlanner.Kind.RESUME
                    && !localOverlapMatches(client, remoteSource, part, decision.offset())) {
                decision = new ResumePlanner.Decision(ResumePlanner.Kind.RESTART, 0,
                    ResumePlanner.Reason.OVERLAP_MISMATCH);
            }
            if (decision.kind() == ResumePlanner.Kind.RESUME) {
                localPart = LocalFinalizer.openPartForResume(part, decision.offset());
                resumeFrom = decision.offset();
                logger.debug("Resuming the download to {} at byte {}", localTarget, resumeFrom);
            } else {
                if (decision.kind() == ResumePlanner.Kind.RESTART) {
                    logger.debug("Restarting the download to {}: {}", localTarget, decision.reason());
                    ResumePlanner.PartState now = LocalFinalizer.partState(part);
                    if (now.exists()) {
                        requirePartOfOurs(entry, now, false, part.toString());
                        Files.deleteIfExists(part);
                    }
                }
                if (entry != null) {
                    resume.forget();
                }
            }
        }
        if (localPart == null) {
            localPart = LocalFinalizer.createPart(part);
            if (resume != null && sourceMtime != null) {
                resume.recordStart(source.getSize(), sourceMtime, null);
            }
        }

        long bytes;
        try (LocalFinalizer.LocalPart open = localPart) {
            bytes = SftpStreamCopier.download(client, remoteSource, Channels.newOutputStream(open.channel()),
                resumeFrom, listener, cancel);
            open.channel().force(true);
        } catch (TransferCancelledException cancelled) {
            stopLocalPart(part, resume, retention.keepOnCancel() && resume != null);
            throw cancelled;
        } catch (IOException | RuntimeException failure) {
            stopLocalPart(part, resume, retention.keepOnFailure());
            throw failure;
        }
        if (cancel.isCancelled()) {
            stopLocalPart(part, resume, retention.keepOnCancel() && resume != null);
            throw new TransferCancelledException();
        }
        // Check the entire file (including any resumed prefix) before replacing the target.
        try {
            VirusGuard.check(action, part, localTarget.getFileName().toString());
            cancel.throwIfCancelled();
        } catch (IOException | RuntimeException rejected) {
            stopLocalPart(part, resume, false);
            throw rejected;
        }
        Integer mode = source.getFlags().contains(SftpClient.Attribute.Perms)
            ? source.getPermissions() & 07777
            : null;
        FinalizeMethod method = LocalFinalizer.finalizePart(part, localTarget, mode, localPart.inheritedAcl());
        if (resume != null) {
            resume.forget();
        }
        return new Outcome(bytes, method, resumeFrom);
    }

    /**
     * Throws {@link PartExistsException} unless the existing part is provably one this korTTY left
     * for this very transfer: it has an index entry, is a plain file and (on the server) still has
     * the owner recorded when it was created. Anything else may be another transfer writing it right
     * now (another tab, another computer, another user in a shared folder); deleting it would make
     * that transfer move this one's incomplete part onto its target. A planted link is refused the
     * same way. The user removes real leftovers with "Remove leftover partial files".
     *
     * <p>When an owner was recorded, the part must still report that very owner: a server that no
     * longer reports one (an owner-less file store, a changed server) cannot prove it, so the part
     * is kept. A part created on a server that never reported owners has no recorded owner and is
     * judged by the entry and its file type alone.
     */
    private static void requirePartOfOurs(ResumeIndex.Entry entry, ResumePlanner.PartState part, boolean remote,
            String partPath) throws PartExistsException {
        boolean ours = entry != null && part.regularFile()
            && !(remote && entry.partOwner() != null && !entry.partOwner().equals(part.ownerKey()));
        if (!ours) {
            throw new PartExistsException(partPath, null);
        }
    }

    /** {@code lstat} of a remote part as the {@link ResumePlanner} needs it. */
    static ResumePlanner.PartState remotePartState(SftpClient client, String part) throws IOException {
        SftpClient.Attributes attributes = RemoteFinalizer.lstatOrNull(client, part);
        if (attributes == null) {
            return ResumePlanner.PartState.ABSENT;
        }
        return new ResumePlanner.PartState(true, attributes.isRegularFile(), attributes.getSize(),
            mtimeMillis(attributes), RemoteFinalizer.ownerKey(attributes));
    }

    /**
     * Opens the remote part to continue it, re-checking after the open what the plan saw before it:
     * still a regular file, still the recorded owner, still {@code offset} bytes. {@code null} when
     * anything changed in between, so the caller restarts.
     */
    private static SftpClient.CloseableHandle openResumedRemotePart(SftpClient client, String part, long offset,
            ResumeIndex.Entry entry) throws IOException {
        SftpClient.CloseableHandle handle;
        try {
            handle = client.open(part, RESUMED_PART);
        } catch (IOException e) {
            logger.debug("Could not reopen the partial file {}: {}", part, e.toString());
            return null;
        }
        try {
            SftpClient.Attributes opened = client.stat(handle);
            SftpClient.Attributes linked = RemoteFinalizer.lstatOrNull(client, part);
            if (opened.isRegularFile() && linked != null && linked.isRegularFile()
                    && opened.getSize() == offset
                    && entry.partOwner() != null && entry.partOwner().equals(RemoteFinalizer.ownerKey(opened))) {
                return handle;
            }
        } catch (IOException | RuntimeException e) {
            logger.debug("Could not check the reopened partial file {}: {}", part, e.toString());
        }
        closeQuietly(handle);
        return null;
    }

    /** Compares the last bytes before {@code offset} of the remote part with the local source. */
    private static boolean remoteOverlapMatches(SftpClient client, SftpClient.Handle partHandle, Path localFile,
            long offset, boolean scanned, TransferCancellation cancel) throws IOException {
        // A resumed upload must not prepend unverified data to the scanned snapshot.
        long from = scanned ? 0 : offset - ResumePlanner.overlapLength(offset);
        while (from < offset) {
            cancel.throwIfCancelled();
            int length = (int) Math.min(offset - from, 128 * 1024);
            byte[] remote = readRemote(client, partHandle, from, length);
            byte[] local = readLocal(localFile, from, length, false);
            if (remote == null || !Arrays.equals(remote, local)) {
                return false;
            }
            from += length;
        }
        return true;
    }

    /** Compares the last bytes before {@code offset} of the local part with the remote source. */
    private static boolean localOverlapMatches(SftpClient client, String remoteSource, Path part, long offset)
            throws IOException {
        int length = ResumePlanner.overlapLength(offset);
        long from = offset - length;
        byte[] local = readLocal(part, from, length, true);
        byte[] remote;
        try (SftpClient.CloseableHandle handle = client.open(remoteSource, SftpClient.OpenMode.Read)) {
            remote = readRemote(client, handle, from, length);
        }
        return remote != null && local != null && Arrays.equals(remote, local);
    }

    /** Exactly {@code length} bytes at {@code from}, or {@code null} when the file ends earlier. */
    private static byte[] readRemote(SftpClient client, SftpClient.Handle handle, long from, int length)
            throws IOException {
        byte[] buffer = new byte[length];
        int done = 0;
        while (done < length) {
            int read = client.read(handle, from + done, buffer, done, length - done);
            if (read < 0) {
                return null;
            }
            done += read;
        }
        return buffer;
    }

    private static byte[] readLocal(Path file, long from, int length, boolean noFollow) throws IOException {
        ByteBuffer buffer = ByteBuffer.allocate(length);
        try (FileChannel channel = noFollow
                ? FileChannel.open(file, StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS)
                : FileChannel.open(file, StandardOpenOption.READ)) {
            while (buffer.hasRemaining()) {
                if (channel.read(buffer, from + buffer.position()) < 0) {
                    return null;
                }
            }
        }
        return buffer.array();
    }

    private static void recordRemotePart(ResumeContext resume, SftpClient client, String part) {
        try {
            SftpClient.Attributes attributes = RemoteFinalizer.lstatOrNull(client, part);
            if (attributes != null && attributes.isRegularFile()) {
                resume.recordStopped(attributes.getSize(), mtimeMillis(attributes));
            }
        } catch (IOException | RuntimeException e) {
            // The connection is gone: the entry keeps "part state unknown", the overlap check still runs.
            logger.debug("Could not look at the partial file {} after a failure: {}", part, e.toString());
        }
    }

    private static void recordLocalPart(ResumeContext resume, Path part) {
        try {
            ResumePlanner.PartState state = LocalFinalizer.partState(part);
            if (state.exists() && state.regularFile()) {
                resume.recordStopped(state.size(), state.mtimeMillis());
            }
        } catch (IOException | RuntimeException e) {
            logger.debug("Could not look at the partial file {} after a failure: {}", part, e.toString());
        }
    }

    /** Keeps the part (recording it when there is a resume context), or removes it and its record. */
    private static void stopLocalPart(Path part, ResumeContext resume, boolean keep) {
        if (!keep) {
            discardLocalPart(part, resume);
        } else if (resume != null) {
            recordLocalPart(resume, part);
        }
    }

    private static void discardLocalPart(Path part, ResumeContext resume) {
        LocalFinalizer.deleteQuietly(part);
        if (resume != null) {
            resume.forget();
        }
    }

    private static long mtimeMillis(SftpClient.Attributes attributes) {
        FileTime time = attributes.getModifyTime();
        return time == null ? 0 : time.toMillis();
    }

    private static SftpClient.CloseableHandle openFreshRemotePart(SftpClient client, String part) throws IOException {
        try {
            return client.open(part, FRESH_PART);
        } catch (IOException e) {
            SftpClient.Attributes existing;
            try {
                existing = RemoteFinalizer.lstatOrNull(client, part);
            } catch (IOException statFailure) {
                e.addSuppressed(statFailure);
                throw e;
            }
            if (existing != null) {
                throw new PartExistsException(part, e);
            }
            throw e;
        }
    }

    private static void removeRemoteQuietly(SftpClient client, String path) {
        try {
            client.remove(path);
        } catch (IOException | RuntimeException e) {
            logger.warn("Could not delete the partial file {} after a cancel: {}", path, e.toString());
        }
    }

    private static void closeQuietly(AutoCloseable closeable) {
        try {
            closeable.close();
        } catch (Exception e) {
            logger.debug("Closing a part handle failed: {}", e.toString());
        }
    }
}
