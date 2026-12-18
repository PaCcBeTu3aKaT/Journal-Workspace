package workspace;
import java.io.*;
import java.nio.file.*;
import java.util.*;
/** Named local appearance profiles, each a validated portable WorkspaceArchive. */
final class AppearanceProfiles {
 private final Path dir;private final WorkspaceArchive engine;
 AppearanceProfiles(Path home,WorkspaceArchive engine)throws IOException{Path parent=home.resolve(".journal-workspace");if(Files.isSymbolicLink(parent))throw new IOException("Недопустимый каталог профилей");dir=parent.resolve("profiles");if(Files.isSymbolicLink(dir))throw new IOException("Недопустимый каталог профилей");Files.createDirectories(dir);this.engine=engine;}
 static String validate(String raw){String name=Objects.toString(raw,"").strip();if(name.isEmpty()||name.length()>64||!name.matches("[\\p{L}\\p{N} _.-]+")||name.endsWith(".")||name.equals(".")||name.equals("..")||name.matches("(?i)(CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9])(\\..*)?"))throw new IllegalArgumentException("Введите допустимое имя профиля (до 64 символов)");return name;}
 List<String> list()throws IOException{try(var files=Files.list(dir)){return files.filter(p->Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)&&p.getFileName().toString().endsWith(".zip")).map(p->p.getFileName().toString().replaceFirst("\\.zip$","")).sorted(String.CASE_INSENSITIVE_ORDER).toList();}}
 Path path(String name)throws IOException{String valid=validate(name);Path result=dir.resolve(valid+".zip");if(Files.isSymbolicLink(result))throw new IOException("Недопустимый профиль");return result;}
 synchronized void save(String name)throws Exception{String valid=validate(name);var existing=list();if(existing.size()>=30||existing.stream().anyMatch(x->x.equalsIgnoreCase(valid)))throw new IOException("Профиль уже существует или достигнут лимит 30 профилей");engine.create(path(valid),null,false);}
 void apply(String name)throws Exception{Path p=path(name);if(engine.verify(p))throw new IOException("Ожидался профиль оформления");engine.applyAppearance(p);}
 void export(String name,Path target)throws IOException{Path p=path(name);if(engine.verify(p))throw new IOException("Ожидался профиль оформления");Files.copy(p,target);}
 void delete(String name)throws IOException{Files.delete(path(name));}
}
