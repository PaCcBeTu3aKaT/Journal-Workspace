package workspace;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import com.fasterxml.jackson.databind.ObjectMapper;
/** Explicit nested logical folders, independent of subject names and disk paths. */
final class NoteFolders {
 private final Path file;private static final ObjectMapper JSON=new ObjectMapper();
 NoteFolders(Path root){file=root.resolve(".journal/note-folders.json");}
 static String validate(String raw){String s=Objects.toString(raw,"").strip();if(s.isEmpty())return "";if(s.length()>240||s.contains("\\")||s.chars().anyMatch(Character::isISOControl))throw new IllegalArgumentException("Недопустимое имя папки");for(String p:s.split("/",-1))if(p.isBlank()||!p.equals(p.strip())||p.equals(".")||p.equals(".."))throw new IllegalArgumentException("Недопустимый путь папки");return s;}
 List<String> all()throws IOException{if(!Files.exists(file,LinkOption.NOFOLLOW_LINKS))return List.of();if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)||Files.size(file)>128*1024)throw new IOException("Недоступны папки заметок");return Arrays.stream(JSON.readValue(file.toFile(),String[].class)).map(NoteFolders::validate).filter(s->!s.isEmpty()).distinct().sorted().toList();}
 void add(String raw)throws IOException{synchronized(NoteFolders.class){addLocked(raw);}}
 private void addLocked(String raw)throws IOException{String path=validate(raw);if(path.isEmpty())throw new IllegalArgumentException("Введите имя папки");Set<String> next=new TreeSet<>(all());StringBuilder prefix=new StringBuilder();for(String p:path.split("/")){if(!prefix.isEmpty())prefix.append('/');prefix.append(p);next.add(prefix.toString());}if(next.size()>300)throw new IOException("Лимит папок");Path tmp=Files.createTempFile(file.getParent(),"folders-",".part");try{JSON.writeValue(tmp.toFile(),next);try{Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}catch(AtomicMoveNotSupportedException e){Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING);}}finally{Files.deleteIfExists(tmp);}}
 void removeTree(String raw)throws IOException{synchronized(NoteFolders.class){removeTreeLocked(raw);}}
 private void removeTreeLocked(String raw)throws IOException{String path=validate(raw);if(path.isBlank())throw new IllegalArgumentException("Нельзя удалить корень");var next=new TreeSet<>(all());next.removeIf(p->p.equals(path)||p.startsWith(path+"/"));Path tmp=Files.createTempFile(file.getParent(),"folders-",".part");try{JSON.writeValue(tmp.toFile(),next);try{Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}catch(AtomicMoveNotSupportedException e){Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING);}}finally{Files.deleteIfExists(tmp);}}
}
