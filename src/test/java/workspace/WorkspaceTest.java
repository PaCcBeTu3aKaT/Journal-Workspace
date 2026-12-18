package workspace;

import java.io.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.zip.*;
import ru.javajournal.core.model.*;

public final class WorkspaceTest {
    private static int count;
    private static void check(boolean b,String name){if(!b)throw new AssertionError(name);count++;System.out.println("PASS "+name);}
    private static Homework task(String id){return new Homework(id,"Python","Урок №27","",LocalDate.now(),"",HomeworkStatus.pending,null,"","","","","","",0,List.of(new Homework.Attachment("demo:"+id,"main.py")),List.of());}
    public static void main(String[] args)throws Exception{
        Path root=Files.createTempDirectory("journal-test-");try{
            check(WorkspaceRules.safeName("a/b:c?").equals("a_b_c_"),"Java: sanitize Windows name");
            check(WorkspaceRules.safeName("CON").equals("_CON"),"Java: Windows reserved name");
            check(WorkspaceRules.safeName("..").equals("Без названия"),"Java: no parent traversal");
            check(WorkspaceRules.matches("Python","Активно","Урок №27","Python","Активно","урок"),"Java: filter positive");
            check(!WorkspaceRules.matches("Python","Активно","Урок №27","История","Все статусы",""),"Java: filter negative");
            check(WorkspaceRules.type(1).equals("Лабораторная"),"Java: task type");
            check(WorkspaceRules.fileName("Тема","file.py",false).equals("file.py"),"Java: rename off");
            check(WorkspaceRules.fileName("Тема","file.py",true).equals("Тема - file.py"),"Java: independent switches");
            WorkspaceLayout.prepare(root.toFile(),"Python");
            check(Files.isDirectory(root.resolve("Python/Мои работы"))&&Files.isDirectory(root.resolve("Python/Материалы преподавателя")),"Java: two physical folders");
            WorkspaceStore store=new WorkspaceStore(root);Homework a=task("a"),b=task("b");
            check(store.download(null,a,a.teacherFiles().getFirst(),false,true,false).startsWith("Скачано"),"demo download");
            Path teacher=root.resolve("Python/Материалы преподавателя");Path f=teacher.resolve("Урок №27 - main.py");check(Files.isRegularFile(f),"target filename");
            check(store.download(null,a,a.teacherFiles().getFirst(),false,true,true).startsWith("Пропущено"),"group toggle does not duplicate");
            Files.writeString(f,"modified");check(store.download(null,a,a.teacherFiles().getFirst(),false,true,false).startsWith("Локально изменён"),"local changes protected");
            check(Files.readString(f).equals("modified"),"no overwrite");
            check(store.download(null,b,b.teacherFiles().getFirst(),false,false,true).startsWith("Скачано"),"grouped download");
            check(Files.exists(teacher.resolve("Урок №27/main.py")),"grouped path");
            WorkspaceStore reopened=new WorkspaceStore(root);check(reopened.download(null,b,b.teacherFiles().getFirst(),false,false,false).startsWith("Пропущено"),"persisted index");
            Path work=root.resolve("Python/Мои работы/Урок №27");Files.createDirectory(work);Files.writeString(work.resolve("main.py"),"print(12)\n");Files.createDirectory(work.resolve("sub"));Files.writeString(work.resolve("sub/note.txt"),"note");
            Path zip=work.resolveSibling("Урок №27.zip");Disk.zip(work,zip);try(ZipFile archive=new ZipFile(zip.toFile())){check(archive.getEntry("main.py")!=null&&archive.getEntry("sub/note.txt")!=null,"ZIP relative paths");}
            check(Files.exists(work.resolve("main.py")),"ZIP preserves sources");
            check(!Disk.unique(zip.getParent(),zip.getFileName().toString()).equals(zip),"no overwrite on collision");
            Path imported=root.resolve("Copy");Disk.copy(work,imported);check(Files.exists(imported.resolve("sub/note.txt")),"recursive import");
            try{Disk.directory(root.toFile(),root.resolve("../outside").toFile());throw new AssertionError("path traversal");}catch(IOException e){check(true,"reject path traversal");}
            try{Files.createSymbolicLink(root.resolve("link"),root.getParent());try{Disk.directory(root.toFile(),root.resolve("link/escape").toFile());throw new AssertionError("symlink traversal");}catch(IOException e){check(true,"reject symlink directory");}}catch(UnsupportedOperationException|FileSystemException e){System.out.println("SKIP symlink test: "+e);}
            System.out.println("Tests passed: "+count);
        }finally{try(var walk=Files.walk(root)){for(Path p:walk.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}}
    }
}
