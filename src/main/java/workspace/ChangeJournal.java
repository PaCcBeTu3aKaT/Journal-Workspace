package workspace;
import java.io.*;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import java.util.logging.Logger;
/** Profile-local audit trail, separate from undo/redo; records only successful mutations. */
final class ChangeJournal {
    private static final Logger LOG=Logger.getLogger(ChangeJournal.class.getName());
    static synchronized void add(Path root,String action,String detail){if(root==null)return;try{Path dir=root.resolve(".journal");if(Files.isSymbolicLink(dir))throw new IOException("Symlink");Files.createDirectories(dir);Path log=dir.resolve("changes.tsv");if(Files.isSymbolicLink(log))throw new IOException("Symlink");if(Files.exists(log)&&Files.size(log)>4*1024*1024){Files.move(log,dir.resolve("changes.previous.tsv"),StandardCopyOption.REPLACE_EXISTING);}Files.writeString(log,Instant.now()+"\t"+clean(action)+"\t"+clean(detail)+"\n",StandardOpenOption.CREATE,StandardOpenOption.APPEND);}catch(IOException e){LOG.warning("Change history: "+e.getMessage());}}
    private static String clean(String s){return Objects.toString(s,"").replaceAll("[\\r\\n\\t]"," ");}
    static synchronized List<String> read(Path root){try{List<String> result=new ArrayList<>();for(String name:List.of("changes.previous.tsv","changes.tsv")){Path file=root.resolve(".journal").resolve(name);if(Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)&&Files.size(file)<=5*1024*1024)result.addAll(Files.readAllLines(file));}Collections.reverse(result);return result.stream().limit(1000).toList();}catch(IOException e){LOG.warning(e.getMessage());return List.of();}}
}
