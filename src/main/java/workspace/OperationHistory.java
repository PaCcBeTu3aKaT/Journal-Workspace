package workspace;
import java.io.*;
import java.nio.file.*;
import java.util.*;
/** Conservative, session-scoped undo/redo. Never deletes modified files. */
final class OperationHistory {
 private record Change(Path from,Path to,String fingerprint,boolean created){}
 private long revision; synchronized long revision(){return revision;}
 private final Deque<Change> undo=new ArrayDeque<>(),redo=new ArrayDeque<>();
 synchronized void reset(){undo.clear();redo.clear();}
 private static String fingerprint(Path p)throws IOException {if(Files.isSymbolicLink(p))throw new IOException("Символьная ссылка");if(Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS))return "F:"+Disk.hash(p);if(Files.isDirectory(p,LinkOption.NOFOLLOW_LINKS)){StringBuilder b=new StringBuilder("D:");try(var stream=Files.walk(p)){for(Path child:stream.sorted().toList()){if(child.equals(p))continue;if(Files.isSymbolicLink(child))throw new IOException("Символьная ссылка");b.append(p.relativize(child)).append(':').append(Files.isDirectory(child,LinkOption.NOFOLLOW_LINKS)?"D":Disk.hash(child)).append('\n');}}return Disk.key(b.toString());}throw new IOException("Файл недоступен");}
 synchronized void moved(Path from,Path to)throws IOException{if(!from.equals(to))add(new Change(from,to,fingerprint(to),false));}
 synchronized void created(Path p)throws IOException{add(new Change(null,p,fingerprint(p),true));}
 private void add(Change c){revision++;undo.push(c);while(undo.size()>50)undo.removeLast();redo.clear();}
 synchronized String undoDescription(){Change c=undo.peek();return c==null?"":(c.created?"Создание: ":"Перемещение или переименование: ")+c.to.getFileName();}
 synchronized boolean canUndo(){return !undo.isEmpty();} synchronized boolean canRedo(){return !redo.isEmpty();}
 private static void validate(WorkspaceStore ws,Path p)throws IOException{if(FileOperations.protectedPath(ws.root,p))throw new IOException("Защищённый путь");if(!Files.isDirectory(p.getParent(),LinkOption.NOFOLLOW_LINKS)||!p.getParent().toRealPath().startsWith(ws.root.toRealPath()))throw new IOException("Каталог недоступен");Path cursor=ws.root;for(Path part:ws.root.relativize(p)){cursor=cursor.resolve(part);if(Files.isSymbolicLink(cursor))throw new IOException("Символьная ссылка");}}
 synchronized void undo(WorkspaceStore ws)throws IOException{if(undo.isEmpty())return;Change c=undo.peek();validate(ws,c.to);if(!fingerprint(c.to).equals(c.fingerprint))throw new IOException("Содержимое изменилось; отмена небезопасна");if(c.created){ Path stash=Disk.unique(ws.root.resolve(".journal"),"undo-"+UUID.randomUUID());Files.move(c.to,stash);ws.removed(c.to);undo.pop();redo.push(new Change(stash,c.to,c.fingerprint,true));return;}
 validate(ws,c.from);if(Files.exists(c.from,LinkOption.NOFOLLOW_LINKS))throw new IOException("Исходный путь занят");Files.move(c.to,c.from);ws.moved(c.to,c.from);undo.pop();redo.push(c);}
 synchronized void redo(WorkspaceStore ws)throws IOException{if(redo.isEmpty())return;Change c=redo.peek();validate(ws,c.to);if(Files.exists(c.to,LinkOption.NOFOLLOW_LINKS))throw new IOException("Путь занят");if(!c.created)validate(ws,c.from);if(!fingerprint(c.from).equals(c.fingerprint))throw new IOException("Содержимое изменилось");Files.move(c.from,c.to);if(!c.created)ws.moved(c.from,c.to);redo.pop();undo.push(new Change(c.created?null:c.from,c.to,c.fingerprint,c.created));}
}
