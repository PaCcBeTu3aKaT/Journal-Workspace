package workspace;

import java.io.*;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.EnumSet;

/** Find an identical existing attachment even if the old index has no entry. */
final class AttachmentDuplicates {
    private AttachmentDuplicates() {}
    static Path find(Path section,Path incoming,String hash)throws IOException {
        if(!Files.isDirectory(section,LinkOption.NOFOLLOW_LINKS)||Files.isSymbolicLink(section.getParent()))return null;
        long size=Files.size(incoming);
        Path[] result={null};int[] visited={0};
        Files.walkFileTree(section,EnumSet.noneOf(FileVisitOption.class),12,new SimpleFileVisitor<>(){
            @Override public FileVisitResult preVisitDirectory(Path dir,BasicFileAttributes attrs)throws IOException{
                check();return !dir.equals(section)&&AssignmentMatcher.excluded(dir)?FileVisitResult.SKIP_SUBTREE:FileVisitResult.CONTINUE;
            }
            @Override public FileVisitResult visitFile(Path path,BasicFileAttributes attrs)throws IOException{
                check();if(++visited[0]>10000)return FileVisitResult.TERMINATE;
                if(attrs.isRegularFile()&&attrs.size()==size&&!AssignmentMatcher.excluded(path)&&hash.equals(Disk.hash(path))){result[0]=path;return FileVisitResult.TERMINATE;}
                return FileVisitResult.CONTINUE;
            }
            @Override public FileVisitResult visitFileFailed(Path path,IOException ex)throws IOException{check();return FileVisitResult.CONTINUE;}
            private void check()throws InterruptedIOException{if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Скачивание отменено");}
        });
        return result[0];
    }
}
