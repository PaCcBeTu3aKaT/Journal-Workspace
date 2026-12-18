package workspace;
import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
/** Content-addressed attachments local to the academic profile; never execute an attachment. */
final class NoteAssets {
    record Asset(String hash,String name,long size){Asset{if(hash==null||!hash.matches("[0-9a-f]{64}")||name==null||name.isBlank()||name.contains("/")||name.contains("\\")||size<0||size>LIMIT)throw new IllegalArgumentException("Некорректное вложение");}}
    private static final long LIMIT=32L*1024*1024;
    private final Path dir;
    NoteAssets(Path root)throws IOException{Path meta=root.resolve(".journal");if(Files.isSymbolicLink(meta))throw new IOException("Служебный каталог недоступен");dir=meta.resolve("note-assets");if(Files.isSymbolicLink(dir))throw new IOException("Недопустимый каталог вложений");Files.createDirectories(dir);}
    synchronized Asset add(Path source)throws IOException{if(!Files.isRegularFile(source,LinkOption.NOFOLLOW_LINKS)||Files.size(source)>LIMIT)throw new IOException("Недоступный файл или размер больше 32 МиБ");Path temp=Files.createTempFile(dir,"asset-",".part");try{MessageDigest md=MessageDigest.getInstance("SHA-256");long total=0;try(var in=Files.newInputStream(source,LinkOption.NOFOLLOW_LINKS);var out=Files.newOutputStream(temp)){byte[] b=new byte[8192];for(int n;(n=in.read(b))!=-1;){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();if((total+=n)>LIMIT)throw new IOException("Лимит вложения 32 МиБ");md.update(b,0,n);out.write(b,0,n);}}String hash=HexFormat.of().formatHex(md.digest());Path dest=dir.resolve(hash);if(!Files.exists(dest,LinkOption.NOFOLLOW_LINKS))try{Files.move(temp,dest);}catch(FileAlreadyExistsException ignored){}if(!Files.isRegularFile(dest,LinkOption.NOFOLLOW_LINKS)||!Disk.hash(dest).equals(hash))throw new IOException("Повреждённое вложение");return new Asset(hash,WorkspaceRules.safeName(source.getFileName().toString()),total);}catch(NoSuchAlgorithmException e){throw new IOException(e);}finally{Files.deleteIfExists(temp);}}
    Path file(Asset asset)throws IOException{Path p=dir.resolve(asset.hash());if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)||Files.size(p)!=asset.size()||!Disk.hash(p).equals(asset.hash()))throw new IOException("Вложение отсутствует или повреждено");return p;}
    void export(Asset asset,Path target)throws IOException{Files.copy(file(asset),target);}
    void prune(Collection<AcademicStore.Note> retained)throws IOException{Set<String> live=new HashSet<>();for(var n:retained)for(var a:n.attachments())live.add(a.hash());try(var paths=Files.list(dir)){for(Path p:paths.toList())if(p.getFileName().toString().matches("[0-9a-f]{64}")&&!live.contains(p.getFileName().toString())&&Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS))Files.deleteIfExists(p);}}
}
