package workspace;

import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.zip.*;
import ru.javajournal.core.api.TopAcademySource;

/** Операции JVM с диском; политика каталогов и имён находится в WorkspaceRules. */
public final class Disk {
    private Disk() { }
    public static File directory(File root, File target) throws IOException {
        Path base = root.toPath().toAbsolutePath().normalize();
        Path path = target.toPath().toAbsolutePath().normalize();
        if (!path.startsWith(base)) throw new IOException("Путь вне рабочего пространства.");
        Files.createDirectories(base);
        if (Files.isSymbolicLink(base)) throw new IOException("Корень является символьной ссылкой.");
        Path cursor = base;
        for (Path part : base.relativize(path)) {
            cursor = cursor.resolve(part);
            if (Files.exists(cursor, LinkOption.NOFOLLOW_LINKS)) {
                if (!Files.isDirectory(cursor, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Недопустимый каталог: " + cursor);
            } else Files.createDirectory(cursor);
        }
        if (!path.toRealPath().startsWith(base.toRealPath())) throw new IOException("Путь вне рабочего пространства.");
        return path.toFile();
    }
    public static Path unique(Path dir, String name) throws IOException {
        if (name.isBlank() || name.equals(".") || name.equals("..") || name.contains("/") || name.contains("\\")) throw new IOException("Недопустимое имя файла.");
        int dot = name.lastIndexOf('.');
        String stem = dot > 0 ? name.substring(0,dot) : name;
        String ext = dot > 0 ? name.substring(dot) : "";
        for (int i=0; i<10000; i++) {
            Path p = dir.resolve(i == 0 ? name : stem + " (" + i + ")" + ext);
            if (!Files.exists(p, LinkOption.NOFOLLOW_LINKS)) return p;
        }
        throw new IOException("Слишком много совпадений имён.");
    }
    public static String hash(Path p) throws IOException {
        try (InputStream in = Files.newInputStream(p)) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[65536]; int n;
            while ((n=in.read(buf))>=0) {if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Хеширование отменено");if(n>0)digest.update(buf,0,n);}
            return HexFormat.of().formatHex(digest.digest());
        } catch(NoSuchAlgorithmException e) { throw new IOException(e); }
    }
    public static String key(String value) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8))); }
        catch(NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    public static void copy(Path source, Path target) throws IOException {
        Path s=source.toAbsolutePath().normalize(), t=target.toAbsolutePath().normalize();
        if(t.startsWith(s)||t.getParent().toRealPath().startsWith(s.toRealPath()))throw new IOException("Нельзя копировать папку в саму себя.");
        if(Files.exists(t,LinkOption.NOFOLLOW_LINKS))throw new FileAlreadyExistsException(t.toString());
        Path stage=Files.createTempDirectory(t.getParent(),".journal-copy-"), staged=stage.resolve("payload");
        try{copyTree(s,staged);Files.move(staged,t);}
        finally{try(var walk=Files.walk(stage)){for(Path child:walk.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(child);}}
    }
    private static void copyTree(Path source,Path target)throws IOException{
        if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Копирование отменено");
        if(Files.isSymbolicLink(source))throw new IOException("Символьные ссылки не импортируются.");
        if(Files.isDirectory(source,LinkOption.NOFOLLOW_LINKS)){
            Files.createDirectory(target);try(var stream=Files.list(source)){for(Path child:(Iterable<Path>)stream::iterator)copyTree(child,target.resolve(child.getFileName()));}
        }else if(Files.isRegularFile(source,LinkOption.NOFOLLOW_LINKS)){
            try(var in=Files.newInputStream(source);var out=Files.newOutputStream(target,StandardOpenOption.CREATE_NEW)){byte[] buffer=new byte[65536];int n;while((n=in.read(buffer))!=-1){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Копирование отменено");out.write(buffer,0,n);}}
            try{Files.setLastModifiedTime(target,Files.getLastModifiedTime(source,LinkOption.NOFOLLOW_LINKS));}catch(IOException ignored){}
        }else throw new IOException("Неподдерживаемый тип файла.");
    }
    public static Path zip(Path folder, Path target) throws IOException {
        folder = folder.toAbsolutePath().normalize();
        target = target.toAbsolutePath().normalize();
        if (!Files.isDirectory(folder,LinkOption.NOFOLLOW_LINKS)) throw new IOException("Выберите папку.");
        if (target.startsWith(folder) || target.getParent().toRealPath().startsWith(folder.toRealPath()))
            throw new IOException("Архив не должен находиться внутри архивируемой папки.");
        Path tmp=Files.createTempFile(target.getParent(),".journal-", ".part");
        try {
            try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(tmp)); var walk=Files.walk(folder)) {
                for(var it=walk.iterator();it.hasNext();) {
                    if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Архивирование отменено");Path p=it.next();
                    if(p.equals(folder)) continue;
                    if(Files.isSymbolicLink(p)) throw new IOException("Символьная ссылка в архиве: " + p);
                    Path relative = folder.relativize(p);
                    for (Path part : relative) {
                        if (part.toString().contains("\\") || part.toString().contains(":"))
                            throw new IOException("Непереносимое имя в ZIP: " + relative);
                    }
                    String name=relative.toString().replace(File.separatorChar,'/');
                    if (Files.isDirectory(p,LinkOption.NOFOLLOW_LINKS)) { zip.putNextEntry(new ZipEntry(name+"/")); zip.closeEntry(); }
                    else if(Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)) { zip.putNextEntry(new ZipEntry(name)); Files.copy(p,zip); zip.closeEntry(); }
                    else throw new IOException("Неподдерживаемый файл: " + p);
                }
            }
            Files.move(tmp,target); return target;
        } finally { Files.deleteIfExists(tmp); }
    }
    public static File fetch(TopAcademySource source, String url, String name, File stage) throws IOException {
        return source.downloadAttachmentToDirectory(url,stage.toPath(),name,DownloadCenter::report,DownloadCenter::stream).toFile();
    }
}
