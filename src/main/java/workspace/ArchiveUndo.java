package workspace;
import java.io.*;
import java.nio.file.*;
import java.util.*;
/** One reversible archive edit per open preview; checks current hash before replacing. */
final class ArchiveUndo implements AutoCloseable {
 private static final long LIMIT=64L*1024*1024;
 private final Path archive;private Path snapshot;private String expected;private boolean undone,closed;
 ArchiveUndo(Path archive){this.archive=archive;}
 synchronized boolean edit(Map<String,String> renamed,Set<String> removed,List<ArchiveEditing.Input> additions)throws IOException{if(closed)throw new IOException("Архив закрыт");Path before=null;String fingerprint=null;try{if(Files.size(archive)<=LIMIT){fingerprint=Disk.hash(archive);before=Files.createTempFile("pw-zip-history-",".zip");Files.copy(archive,before,StandardCopyOption.REPLACE_EXISTING);if(!fingerprint.equals(Disk.hash(before))||!fingerprint.equals(Disk.hash(archive)))throw new IOException("Архив изменился вне PW");}ArchiveEditing.rewrite(archive,renamed,removed,additions,fingerprint);clear();if(before!=null&&Files.size(archive)<=LIMIT){snapshot=before;before=null;expected=Disk.hash(archive);undone=false;}return snapshot!=null;}finally{remove(before);}}
 synchronized void swap(boolean redo)throws IOException{if(closed||snapshot==null||undone!=redo)throw new IOException("Нет операции для отмены/повтора");if(Files.isSymbolicLink(archive)||!Files.isRegularFile(archive,LinkOption.NOFOLLOW_LINKS)||!expected.equals(Disk.hash(archive)))throw new IOException("Архив изменился вне PW");Path current=Files.createTempFile("pw-zip-history-",".zip"),replacement=null;try{Files.copy(archive,current,StandardCopyOption.REPLACE_EXISTING);replacement=Files.createTempFile(archive.getParent(),".pw-archive-undo-",".part");Files.copy(snapshot,replacement,StandardCopyOption.REPLACE_EXISTING);String next=Disk.hash(replacement);if(!expected.equals(Disk.hash(current))||!expected.equals(Disk.hash(archive)))throw new IOException("Архив изменился вне PW");Files.move(replacement,archive,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);remove(snapshot);snapshot=current;current=null;expected=next;undone=!undone;}finally{remove(current);remove(replacement);}}
 private static void remove(Path p){if(p!=null)try{Files.deleteIfExists(p);}catch(IOException e){p.toFile().deleteOnExit();}}
 private void clear(){remove(snapshot);snapshot=null;expected=null;}
 @Override public synchronized void close(){closed=true;clear();}
}
