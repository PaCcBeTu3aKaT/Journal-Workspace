package workspace;
import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;
/** One stat per entry; shared directory enumerator for both views. */
final class DirectoryListing {
 static boolean visibleName(String name){return !name.equals(".journal")&&!name.endsWith(".part")&&!name.startsWith(".journal-copy-");}
 static List<FxWorkspace.FileEntry> read(Path directory,String query,Comparator<FxWorkspace.FileEntry> order)throws IOException{
  List<FxWorkspace.FileEntry> result=new ArrayList<>();String key=query.toLowerCase(Locale.ROOT);
  try(DirectoryStream<Path> stream=Files.newDirectoryStream(directory)){for(Path p:stream){String name=p.getFileName().toString();if(!visibleName(name)||(!key.isEmpty()&&!name.toLowerCase(Locale.ROOT).contains(key)))continue;try{var a=Files.readAttributes(p,BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);if(a.isSymbolicLink()||!(a.isDirectory()||a.isRegularFile()))continue;result.add(new FxWorkspace.FileEntry(p,a.isDirectory(),a.isDirectory()?0:a.size(),a.lastModifiedTime().toMillis()));}catch(NoSuchFileException ignored){/* File removed while scanning. */}catch(AccessDeniedException ignored){/* Unreadable entry. */}}}
  result.sort(order);return result;
 }
}
