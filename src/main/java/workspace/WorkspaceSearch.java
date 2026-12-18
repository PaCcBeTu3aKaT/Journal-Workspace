package workspace;
import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;
import java.util.function.BooleanSupplier;
/** Bounded asynchronous callers can search file names across the local workspace. */
final class WorkspaceSearch {
 record Result(List<Path> paths,int visited,boolean limited) { Result {paths=List.copyOf(paths);} }
 static Result find(Path root,String query,int maxVisited,int maxResults,BooleanSupplier cancelled)throws IOException{
  var results=new ArrayList<Path>();int[] visited={0};boolean[] limited={false};String key=query.toLowerCase(Locale.ROOT).strip();if(key.isEmpty())return new Result(List.of(),0,false);
  Files.walkFileTree(root,EnumSet.noneOf(FileVisitOption.class),64,new SimpleFileVisitor<>(){
   private FileVisitResult record(Path path){if(cancelled.getAsBoolean())return FileVisitResult.TERMINATE;if(++visited[0]>maxVisited){limited[0]=true;return FileVisitResult.TERMINATE;}if(path.getFileName().toString().toLowerCase(Locale.ROOT).contains(key)){results.add(path);if(results.size()>=maxResults){limited[0]=true;return FileVisitResult.TERMINATE;}}return FileVisitResult.CONTINUE;}
   @Override public FileVisitResult preVisitDirectory(Path dir,BasicFileAttributes attrs){if(dir.equals(root))return FileVisitResult.CONTINUE;if(!DirectoryListing.visibleName(dir.getFileName().toString()))return FileVisitResult.SKIP_SUBTREE;return record(dir);}
   @Override public FileVisitResult visitFile(Path file,BasicFileAttributes attrs){return attrs.isRegularFile()&&DirectoryListing.visibleName(file.getFileName().toString())?record(file):FileVisitResult.CONTINUE;}
   @Override public FileVisitResult visitFileFailed(Path file,IOException e){return cancelled.getAsBoolean()?FileVisitResult.TERMINATE:FileVisitResult.CONTINUE;}
  });return new Result(results,Math.min(visited[0],maxVisited),limited[0]);
 }
}
