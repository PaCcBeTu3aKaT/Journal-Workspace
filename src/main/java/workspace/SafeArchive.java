package workspace;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
final class SafeArchive {
 static Path pack(Path root,Path dir,List<Path> paths)throws IOException{
   return pack(root,dir,paths,paths.size()==1?WorkspaceRules.safeName(paths.getFirst().getFileName().toString())+".zip":"Архив.zip",false);
 }
 /** In submission mode keep the project structure, but omit known build output and secrets. */
 static Path pack(Path root,Path dir,List<Path> paths,String name,boolean submission)throws IOException{
   if(paths.isEmpty())throw new IOException("Нет файлов");Disk.directory(root.toFile(),dir.toFile());if(dir.startsWith(root.resolve(".journal")))throw new IOException("Служебный каталог");
   if(!name.toLowerCase(Locale.ROOT).endsWith(".zip")||!WorkspaceRules.safeName(name.substring(0,name.length()-4)).equals(name.substring(0,name.length()-4)))throw new IOException("Недопустимое имя архива");
   Path target=Disk.unique(dir,name),tmp=Files.createTempFile(dir,".journal-",".part");
   try{try(var zip=new ZipOutputStream(Files.newOutputStream(tmp))){Set<String> names=new HashSet<>();int[] written={0};for(Path p:paths){if(FileOperations.protectedPath(root,p)||!p.toRealPath().startsWith(root.toRealPath())||p.equals(dir)||dir.startsWith(p))throw new IOException("Недопустимый путь");
     Files.walkFileTree(p,new SimpleFileVisitor<>(){
       private void entry(Path child,boolean folder)throws IOException{if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Архивация отменена");if(Files.isSymbolicLink(child))throw new IOException("Символьная ссылка");String n=p.getParent().relativize(child).toString().replace(File.separatorChar,'/');if(n.contains("\\")||n.contains(":"))throw new IOException("Недопустимое имя ZIP");if(folder)n+="/";if(!names.add(n))throw new IOException("Повторяющийся путь в архиве: "+n);if(++written[0]>10000)throw new IOException("Лимит 10000 записей ZIP");zip.putNextEntry(new ZipEntry(n));if(!folder)Files.copy(child,zip);zip.closeEntry();}
       @Override public FileVisitResult preVisitDirectory(Path child,java.nio.file.attribute.BasicFileAttributes a)throws IOException{if(submission&&AssignmentMatcher.excluded(child))return FileVisitResult.SKIP_SUBTREE;entry(child,true);return FileVisitResult.CONTINUE;}
       @Override public FileVisitResult visitFile(Path child,java.nio.file.attribute.BasicFileAttributes a)throws IOException{if(submission&&AssignmentMatcher.excluded(child))return FileVisitResult.CONTINUE;if(!a.isRegularFile())throw new IOException("Неподдерживаемый тип файла");entry(child,false);return FileVisitResult.CONTINUE;}
     });}if(written[0]==0)throw new IOException("Нет подходящих файлов для архива");}Files.move(tmp,target);return target;}finally{Files.deleteIfExists(tmp);}
 }
 static Path unpack(Path root,Path zipFile)throws IOException{
   if(FileOperations.protectedPath(root,zipFile)||Files.isSymbolicLink(zipFile)||!zipFile.toRealPath().startsWith(root.toRealPath()))throw new IOException("Недопустимый архив");Path dir=zipFile.getParent();Disk.directory(root.toFile(),dir.toFile());String name=zipFile.getFileName().toString();Path dest=Disk.unique(dir,WorkspaceRules.safeName(name.substring(0,name.length()-4))),tmp=Files.createTempDirectory(Disk.directory(root.toFile(),root.resolve(".journal").toFile()).toPath(),"unpack-");long total=0;int count=0;
   try{try(var zip=new ZipInputStream(Files.newInputStream(zipFile))){ZipEntry entry;byte[] buf=new byte[65536];while((entry=zip.getNextEntry())!=null){if(++count>10000)throw new IOException("Слишком много записей ZIP");String n=entry.getName();if(n.startsWith("/")||n.contains("\\")||n.contains(":")||Arrays.asList(n.split("/")).contains(".."))throw new IOException("Небезопасный путь ZIP");Path out=tmp.resolve(n).normalize();if(!out.startsWith(tmp)||out.equals(tmp))throw new IOException("Небезопасный путь ZIP");if(entry.isDirectory())Files.createDirectories(out);else{Files.createDirectories(out.getParent());try(var os=Files.newOutputStream(out,StandardOpenOption.CREATE_NEW)){int read;while((read=zip.read(buf))!=-1){total+=read;if(total>512L*1024*1024)throw new IOException("Лимит распаковки 512 МБ");os.write(buf,0,read);}}}zip.closeEntry();}}Files.move(tmp,dest);return dest;}finally{if(Files.exists(tmp))try(var walk=Files.walk(tmp)){for(Path p:walk.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}}
 }
}
