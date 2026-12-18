package workspace;

import ru.javajournal.core.service.WorkSubmission;
import java.io.IOException;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;

/** An immutable snapshot of the exact upload and the server receipt, separate from a draft. */
final class SubmissionHistory {
    record Snapshot(String homeworkId, int type, String answer, int hours, int minutes, int rating,
                    List<Integer> tags, String comment, String filename, String sha256, String createdAt) {}
    record Receipt(String serverId, boolean reviewSaved, String acceptedAt) {}
    record Attempt(Path directory) {
        void accepted(WorkSubmission.Result result) throws IOException {
            write(directory.resolve("receipt.json"), new Receipt(result.submissionId(), result.reviewSaved(), Instant.now().toString()));
        }
    }

    static Attempt capture(Path root, WorkSubmission.Form form, WorkSubmission.Prepared prepared) throws IOException {
        Path target = Disk.directory(root.toFile(), root.resolve(".journal/submission-history").toFile()).toPath();
        Path task = Disk.directory(root.toFile(), target.resolve(Disk.key(form.homeworkId())).toFile()).toPath();
        Path staging = Files.createTempDirectory(task, ".attempt-");
        Path destination = task.resolve(UUID.randomUUID().toString());
        boolean complete = false;
        try {
            String hash = "";
            if (prepared.path() != null) {
                Path copy = staging.resolve("upload.bin");
                Files.copy(prepared.path(), copy);
                hash = Disk.hash(copy);
                if (!hash.equals(Disk.hash(prepared.path()))) throw new IOException("Содержимое отправки изменилось");
            }
            write(staging.resolve("snapshot.json"), new Snapshot(form.homeworkId(), form.type(), form.answer(),
                    form.hours(), form.minutes(), form.rating(), form.tags(), form.comment(), prepared.filename(), hash, Instant.now().toString()));
            try { Files.move(staging, destination, StandardCopyOption.ATOMIC_MOVE); }
            catch (AtomicMoveNotSupportedException e) { Files.move(staging, destination); }
            complete = true;
            return new Attempt(destination);
        } finally { if (!complete) PreviewProcess.removeTree(staging); }
    }

    /** A confirmed create request remains protected until the journal reflects it. */
    static List<Path> unobserved(Path root, String homeworkId) throws IOException {
        Path history=root.resolve(".journal/submission-history").resolve(Disk.key(homeworkId));
        if(!Files.exists(history,LinkOption.NOFOLLOW_LINKS))return List.of();
        if(!Files.isDirectory(history,LinkOption.NOFOLLOW_LINKS)||Files.isSymbolicLink(history.getParent()))throw new IOException("Недоступна история сдачи");
        try(var entries=Files.list(history)){
            return entries.filter(path->Files.isDirectory(path,LinkOption.NOFOLLOW_LINKS))
                .filter(path->Files.isRegularFile(path.resolve("receipt.json"),LinkOption.NOFOLLOW_LINKS))
                .filter(path->!Files.isRegularFile(path.resolve("observed.json"),LinkOption.NOFOLLOW_LINKS)).toList();
        }
    }

    static void observe(Path root,String homeworkId)throws IOException{
        for(Path path:unobserved(root,homeworkId))write(path.resolve("observed.json"),Map.of("observedAt",Instant.now().toString()));
    }

    private static void write(Path path, Object value) throws IOException {
        Path tmp = Files.createTempFile(path.getParent(), ".submission-", ".part");
        try {
            CloudOAuth.JSON.writeValue(tmp.toFile(), value);
            try { Files.move(tmp, path, StandardCopyOption.ATOMIC_MOVE); }
            catch (AtomicMoveNotSupportedException e) { Files.move(tmp, path); }
        } finally { Files.deleteIfExists(tmp); }
    }
}
