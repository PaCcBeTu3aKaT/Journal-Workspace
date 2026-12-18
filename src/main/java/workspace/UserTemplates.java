package workspace;
import java.io.*;
import java.nio.file.*;
import java.util.*;
/** Profile-local templates. Stored copies are independent of their source. */
final class UserTemplates {
 static Path directory(WorkspaceStore store)throws IOException{return Disk.directory(store.root.toFile(),store.root.resolve(".journal/templates").toFile()).toPath();}
 static List<Path> list(WorkspaceStore store)throws IOException{Path d=directory(store);try(var stream=Files.list(d)){return stream.filter(p->!Files.isSymbolicLink(p)&&!p.getFileName().toString().startsWith(".journal-copy-")).sorted().limit(100).toList();}}
 static Path add(WorkspaceStore store,Path source)throws IOException{Path d=directory(store);if(list(store).size()>=100)throw new IOException("Лимит: 100 шаблонов");Path dst=Disk.unique(d,WorkspaceRules.safeName(source.getFileName().toString()));Disk.copy(source,dst);return dst;}
 static void remove(WorkspaceStore store,Path path)throws IOException{Path d=directory(store);if(!d.equals(path.getParent())||Files.isSymbolicLink(path)||!path.toRealPath().startsWith(d.toRealPath()))throw new IOException("Недопустимый шаблон");Path archive=Disk.directory(store.root.toFile(),store.root.resolve(".journal/removed-templates").toFile()).toPath();Files.move(path,Disk.unique(archive,path.getFileName().toString()));}
}
