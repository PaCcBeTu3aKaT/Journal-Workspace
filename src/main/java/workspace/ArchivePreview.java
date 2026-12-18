package workspace;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** Read ZIP metadata, extract only explicit selections into a new workspace folder. */
final class ArchivePreview {
    record Entry(String name,long size,long packed,boolean folder){}
    record Data(List<Entry> entries,boolean limited){Data{entries=List.copyOf(entries);}}
    static Data read(Path path)throws IOException{
        if(Files.size(path)>512L*1024*1024)throw new IOException("ZIP больше 512 МБ");var entries=new ArrayList<Entry>();boolean limited=false;
        try(var zip=new ZipFile(path.toFile())){var all=zip.entries();while(all.hasMoreElements()){if(entries.size()>=10000){limited=true;break;}var e=all.nextElement();entries.add(new Entry(e.getName(),e.getSize(),e.getCompressedSize(),e.isDirectory()));}}return new Data(entries,limited);
    }
    static Path unpack(Path root,Path source,List<String> names)throws IOException{
        root=root.toAbsolutePath().normalize();source=source.toAbsolutePath().normalize();if(names.isEmpty()||names.size()>10000)throw new IOException("Выберите записи архива");if(FileOperations.protectedPath(root,source)||Files.isSymbolicLink(source)||!source.toRealPath().startsWith(root.toRealPath()))throw new IOException("Недопустимый архив");
        var selected=Set.copyOf(names);for(String n:selected)validate(n);Path directory=source.getParent();Disk.directory(root.toFile(),directory.toFile());Path dest=Disk.unique(directory,WorkspaceRules.safeName(source.getFileName().toString().replaceFirst("(?i)\\.zip$","")+" — извлечено"));Path temp=Files.createTempDirectory(Disk.directory(root.toFile(),root.resolve(".journal").toFile()).toPath(),"unpack-selected-");
        long total=0;int scanned=0,extracted=0;Set<String> matched=new HashSet<>();Set<String> seen=new HashSet<>();var tree=new ArchivePaths();
        try{try(var zip=new ZipFile(source.toFile())){var entries=zip.entries();byte[] buffer=new byte[65536];while(entries.hasMoreElements()){
            var entry=entries.nextElement();if(++scanned>10000)throw new IOException("Слишком много записей ZIP");String name=entry.getName();boolean match=selected.contains(name);if(match)matched.add(name);if(!match)for(String selectedName:selected)if(selectedName.endsWith("/")&&name.startsWith(selectedName)){match=true;matched.add(selectedName);break;}if(!match)continue;
            tree.add(name,entry.isDirectory());Path out=temp.resolve(name).normalize();if(!out.startsWith(temp)||out.equals(temp)||!seen.add(out.toString()))throw new IOException("Небезопасный или повторный путь ZIP");if(entry.isDirectory())Files.createDirectories(out);else{Files.createDirectories(out.getParent());try(var in=zip.getInputStream(entry);var os=Files.newOutputStream(out,StandardOpenOption.CREATE_NEW)){int n;while((n=in.read(buffer))!=-1){if(Thread.currentThread().isInterrupted())throw new IOException("Распаковка отменена");total+=n;if(total>512L*1024*1024)throw new IOException("Лимит распаковки 512 МБ");os.write(buffer,0,n);}}}extracted++;
        }}if(extracted==0||!matched.containsAll(selected))throw new IOException("Запись архива больше недоступна");Files.move(temp,dest);return dest;}finally{PreviewProcess.removeTree(temp);}
    }
    /** Stage a bounded copy for system clipboard / drag-and-drop, never the original archive. */
    static List<Path> stage(Path source,List<String> names,Path target)throws IOException{
        if(names.isEmpty()||names.size()>10000||Files.isSymbolicLink(source)||Files.size(source)>512L*1024*1024)throw new IOException("Недопустимый архив");
        List<String> selected=names.stream().distinct().filter(n->names.stream().noneMatch(parent->!parent.equals(n)&&parent.endsWith("/")&&n.startsWith(parent))).toList();for(String n:selected)validate(n);
        Map<String,Path> roots=new LinkedHashMap<>();Set<String> unique=new HashSet<>();for(String n:selected){String raw=n.replaceFirst("/$","");String leaf=raw.substring(raw.lastIndexOf('/')+1);if(!unique.add(leaf.toLowerCase(Locale.ROOT)))throw new IOException("Совпадающие имена выбранных записей");roots.put(n,target.resolve(leaf));}
        long total=0;int scanned=0;Set<String> found=new HashSet<>(),paths=new HashSet<>();try(var zip=new ZipFile(source.toFile())){var entries=zip.entries();byte[] buffer=new byte[65536];while(entries.hasMoreElements()){
            var entry=entries.nextElement();if(++scanned>10000)throw new IOException("Лимит ZIP");String name=entry.getName();String key=selected.stream().filter(n->name.equals(n)||n.endsWith("/")&&name.startsWith(n)).findFirst().orElse(null);if(key==null)continue;validate(name);found.add(key);Path out=roots.get(key);if(!name.equals(key))out=out.resolve(name.substring(key.length())).normalize();if(!out.startsWith(target)||!paths.add(out.toString().toLowerCase(Locale.ROOT)))throw new IOException("Повтор или небезопасный путь ZIP");if(entry.isDirectory())Files.createDirectories(out);else{Files.createDirectories(out.getParent());try(var in=zip.getInputStream(entry);var os=Files.newOutputStream(out,StandardOpenOption.CREATE_NEW)){int n;while((n=in.read(buffer))!=-1){if(Thread.currentThread().isInterrupted())throw new IOException("Отмена");if((total+=n)>512L*1024*1024)throw new IOException("Лимит ZIP 512 МиБ");os.write(buffer,0,n);}}}
        }}if(!found.containsAll(selected))throw new IOException("Запись недоступна");return List.copyOf(roots.values());
    }
    static byte[] previewBytes(Path source,String name)throws IOException{validate(name);if(Files.isSymbolicLink(source)||Files.size(source)>512L*1024*1024)throw new IOException("Недопустимый архив");try(var zip=new ZipFile(source.toFile())){var entry=zip.getEntry(name);if(entry==null||entry.isDirectory()||entry.getSize()>DetachedPreview.LIMIT)throw new IOException("Файл недоступен или больше 16 МиБ");try(var in=zip.getInputStream(entry)){byte[] bytes=in.readNBytes(DetachedPreview.LIMIT+1);if(bytes.length>DetachedPreview.LIMIT)throw new IOException("Лимит предпросмотра 16 МиБ");CRC32 crc=new CRC32();crc.update(bytes);if(entry.getCrc()!=crc.getValue())throw new IOException("Запись повреждена");return bytes;}}}
    static void validate(String name)throws IOException{if(name==null||name.isBlank()||name.startsWith("/")||name.contains("\\")||name.contains(":")||name.indexOf('\0')>=0||name.length()>2048)throw new IOException("Недопустимое имя ZIP");for(String segment:name.split("/")){if(segment.isEmpty()||segment.equals(".")||segment.equals("..")||segment.endsWith(".")||segment.endsWith(" "))throw new IOException("Небезопасный путь ZIP");if(segment.matches("(?i)(CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9])(\\..*)?"))throw new IOException("Зарезервированное имя Windows");}}
}
