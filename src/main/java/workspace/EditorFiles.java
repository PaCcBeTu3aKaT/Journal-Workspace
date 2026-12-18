package workspace;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** Disk operations for the editor; never called from the FX thread. */
final class EditorFiles {
    static final int LIMIT = 2_000_000;
    record Snapshot(String raw, String text, String newline, boolean bom) {
        static Snapshot parse(String raw) {
            boolean bom=raw.startsWith("\ufeff"); String body=bom?raw.substring(1):raw;
            String ending=body.contains("\r\n")?"\r\n":body.contains("\r")?"\r":"\n";
            return new Snapshot(raw, body.replace("\r\n","\n").replace('\r','\n'),ending,bom);
        }
        String encode(String text){return (bom?"\ufeff":"")+text.replace("\n",newline);}
    }
    static Path checked(Path root, Path file) throws IOException {
        Path base=root.toAbsolutePath().normalize(), p=file.toAbsolutePath().normalize();
        if(!p.startsWith(base)||p.equals(base)||base.relativize(p).getName(0).toString().equals(".journal")||Files.isSymbolicLink(base)) throw new IOException("Путь вне доступной рабочей среды");
        Path cursor=base; for(Path part:base.relativize(p)){cursor=cursor.resolve(part);if(Files.isSymbolicLink(cursor))throw new IOException("Символьные ссылки не поддерживаются");}
        if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)||!p.toRealPath().startsWith(base.toRealPath()))throw new IOException("Файл перемещён или удалён");
        return p;
    }
    static Snapshot read(Path root, Path file)throws IOException {
        Path p=checked(root,file); if(Files.size(p)>LIMIT)throw new IOException("Файл больше 2 МБ");
        String raw=Files.readString(p);if(raw.indexOf('\0')>=0)throw new IOException("Двоичный файл нельзя редактировать как текст");return Snapshot.parse(raw);
    }
    static Snapshot save(Path root,Path file,Snapshot expected,String text)throws IOException {
        Path p=checked(root,file);if(!read(root,p).raw.equals(expected.raw))throw new Conflict();
        String raw=expected.encode(text);if(raw.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>LIMIT)throw new IOException("Файл больше 2 МБ");
        Path tmp=Files.createTempFile(p.getParent(),".journal-edit-",".part");
        try{Files.writeString(tmp,raw);try{Files.setPosixFilePermissions(tmp,Files.getPosixFilePermissions(p));}catch(UnsupportedOperationException ignored){}
            if(!read(root,p).raw.equals(expected.raw))throw new Conflict();
            try{Files.move(tmp,p,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}catch(AtomicMoveNotSupportedException e){Files.move(tmp,p,StandardCopyOption.REPLACE_EXISTING);}
        }finally{Files.deleteIfExists(tmp);}if(!raw.equals(expected.raw))ChangeJournal.add(root,"Файл сохранён",root.relativize(p).toString());return Snapshot.parse(raw);
    }
    static final class Conflict extends IOException{Conflict(){super("Файл изменён вне Орбиты. Изменения не перезаписаны.");}}
    static boolean editable(Path p){return Set.of("py","js","mjs","txt","md","json","csv","html","css","java","xml","c","h","cpp","hpp","ts","kt","kts","sh","cmd","bat","ps1","sql","gradle","toml","yml","yaml","properties").contains(extension(p));}
    static String extension(Path p){String n=p.getFileName().toString();return n.substring(n.lastIndexOf('.')+1).toLowerCase(Locale.ROOT);}
    static boolean runnable(Path p){return Set.of("py","js","mjs","java","sh","cmd","bat","ps1","c","cpp").contains(extension(p));}
    static List<String> command(Path p){boolean win=System.getProperty("os.name").toLowerCase(Locale.ROOT).contains("win");List<String> cmd=new ArrayList<>(switch(extension(p)){case "py"->win?List.of("py","-3","-u"):List.of("python3","-u");case "js","mjs"->List.of("node");case "sh"->List.of("bash");case "cmd","bat"->List.of("cmd.exe","/d","/c");case "ps1"->List.of("powershell.exe","-NoProfile","-File");case "java"->List.of(Path.of(System.getProperty("java.home"),"bin",win?"java.exe":"java").toString());default->throw new IllegalArgumentException("Неподдерживаемый язык");});cmd.add(p.toAbsolutePath().toString());String tool=switch(extension(p)){case "py"->"python";case "js","mjs"->"node";case "java"->"java";case "sh"->"bash";case "cmd","bat"->"cmd";case "ps1"->"powershell";default->"";};return ToolPaths.override(tool,cmd);}
}
