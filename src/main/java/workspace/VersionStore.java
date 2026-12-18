package workspace;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.*;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;

/** Local, content-addressed file history. Objects are immutable; the index is atomically replaced. */
final class VersionStore {
    private static final ObjectMapper JSON = new ObjectMapper();
    record Version(String id, String hash, long size, String date, String description, boolean pinned) {
        Version(String id,String hash,long size,String date,String description){this(id,hash,size,date,description,false);}
        String localDate(){
            try{return java.time.Instant.parse(date).atZone(java.time.ZoneId.systemDefault())
                .format(java.time.format.DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm",java.util.Locale.forLanguageTag("ru-RU")));}
            catch(java.time.DateTimeException ignored){return date;}
        }
        @Override public String toString() { return (pinned?"[Закреплена] ":"")+localDate() + " - " + description + " (" + DownloadCenter.format(size) + ")"; }
    }
    record History(Map<String,List<Version>> files) {}
    private final Path root, directory, objects, index;
    // Bounded lock table shared by every VersionStore instance in this JVM.
    private static final Object[] LOCKS = java.util.stream.IntStream.range(0,64)
        .mapToObj(i -> new Object()).toArray();
    private final Object lock;
    VersionStore(Path root) throws IOException {
        this.root = root.toAbsolutePath().normalize();
        lock=LOCKS[Math.floorMod(this.root.hashCode(),LOCKS.length)];
        synchronized(lock){
            directory = Disk.directory(this.root.toFile(), this.root.resolve(".journal/versions").toFile()).toPath();
            objects = Disk.directory(this.root.toFile(), directory.resolve("objects").toFile()).toPath();
            index = directory.resolve("index.json");
        }
    }
    private String key(Path file) throws IOException {
        Path p = file.toAbsolutePath().normalize();
        if(FileOperations.protectedPath(root,p))throw new IOException("Служебный путь или путь вне рабочей среды");
        Path cursor=root;for(Path part:root.relativize(p)){cursor=cursor.resolve(part);if(Files.isSymbolicLink(cursor))throw new IOException("Символическая ссылка");}
        return root.relativize(p).toString().replace(File.separatorChar,'/');
    }
    private void checkStorage() throws IOException {
        for(Path p:List.of(root,root.resolve(".journal"),directory,objects))
            if(!Files.isDirectory(p,LinkOption.NOFOLLOW_LINKS))throw new IOException("Хранилище версий недоступно");
    }
    private Map<String,List<Version>> read() throws IOException {
        checkStorage();
        if (!Files.exists(index,LinkOption.NOFOLLOW_LINKS)) return new LinkedHashMap<>();
        if (!Files.isRegularFile(index,LinkOption.NOFOLLOW_LINKS) || Files.size(index)>32L*1024*1024) throw new IOException("История версий недоступна");
        return new LinkedHashMap<>(JSON.readValue(index.toFile(),History.class).files());
    }
    private void write(Map<String,List<Version>> data) throws IOException {
        Path temp=Files.createTempFile(directory,"index-",".part");
        try { JSON.writeValue(temp.toFile(),new History(data)); if(Files.size(temp)>32L*1024*1024)throw new IOException("Лимит индекса истории"); Files.move(temp,index,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING); }
        finally { Files.deleteIfExists(temp); }
    }
    private Path object(String hash) throws IOException {
        if(hash==null||!hash.matches("[0-9a-f]{64}"))throw new IOException("Некорректная контрольная сумма версии");
        return objects.resolve(hash);
    }
    List<Version> list(Path file) throws IOException { synchronized(lock){ return List.copyOf(read().getOrDefault(key(file),List.of())); }}
    Version save(Path file,String description) throws IOException { synchronized(lock){
        checkStorage(); String key=key(file); if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS))throw new IOException("Выберите обычный файл");
        Path temp=Files.createTempFile(objects,"object-",".part");
        try {
            try(var in=Files.newInputStream(file,LinkOption.NOFOLLOW_LINKS);var out=Files.newOutputStream(temp)){
                byte[] buffer=new byte[65536];int n;
                while((n=in.read(buffer))!=-1){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Сохранение версии отменено");out.write(buffer,0,n);}
            }
            String hash=Disk.hash(temp); if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)||!Disk.hash(file).equals(hash))throw new IOException("Файл изменился во время сохранения версии");
            Path obj=object(hash); if(!Files.exists(obj,LinkOption.NOFOLLOW_LINKS))Files.move(temp,obj); else if(!Files.isRegularFile(obj,LinkOption.NOFOLLOW_LINKS)||!Disk.hash(obj).equals(hash))throw new IOException("Объект истории повреждён");
            var data=read();var history=new ArrayList<>(data.getOrDefault(key,List.of()));
            if(!history.isEmpty()&&history.getFirst().hash().equals(hash))return history.getFirst();
            Version v=new Version(UUID.randomUUID().toString(),hash,Files.size(obj),Instant.now().toString(),description==null||description.isBlank()?"Сохранённая версия":description.strip());
            history.addFirst(v);data.put(key,List.copyOf(history));write(data);return v;
        } finally {Files.deleteIfExists(temp);}
    }}
    private Path verified(Version v) throws IOException {checkStorage();Path p=object(v.hash());if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)||Files.size(p)!=v.size()||!Disk.hash(p).equals(v.hash()))throw new IOException("Версия повреждена");return p;}
    void restore(Path file,Version version) throws IOException { synchronized(lock){
        if(!list(file).contains(version))throw new IOException("Версия не принадлежит файлу");
        Path source=verified(version);String before=null;
        if(Files.exists(file,LinkOption.NOFOLLOW_LINKS))before=save(file,"Перед восстановлением").hash();
        Path tmp=Files.createTempFile(file.getParent(),".orbita-version-",".part");
        try{Files.copy(source,tmp,StandardCopyOption.REPLACE_EXISTING);if(before!=null){if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)||!before.equals(Disk.hash(file)))throw new IOException("Файл изменился перед восстановлением");Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}else Files.move(tmp,file);save(file,"Восстановление версии от "+version.date());}finally{Files.deleteIfExists(tmp);}
    }}
    void export(Path file,Version version,Path destination)throws IOException { synchronized(lock){if(!list(file).contains(version))throw new IOException("Версия не принадлежит файлу");Files.copy(verified(version),destination);}}
    List<Path> trackedPaths() throws IOException {
        synchronized(lock){
            var paths=new ArrayList<Path>();
            for(String name:read().keySet()){
                if(!SyncPaths.allowed(name))continue;
                Path p=root.resolve(name).normalize();
                if(!p.startsWith(root)||p.equals(root))throw new IOException("Недопустимый путь истории");
                paths.add(p);
            }
            if(paths.size()>2000)throw new IOException("Автоматические версии: больше 2000 отслеживаемых файлов");
            return List.copyOf(paths);
        }
    }
    boolean saveAutomatic(Path file) throws IOException {
        synchronized(lock){
            String name=key(file);
            if(!SyncPaths.allowed(name)||!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)||Files.size(file)>128L*1024*1024)return false;
            var versions=list(file);
            if(versions.isEmpty()||Disk.hash(file).equals(versions.getFirst().hash()))return false;
            save(file,"Автоматическая версия");
            return true;
        }
    }
    String compareText(Path file,Version old,Version next)throws IOException {
        synchronized(lock){
            var versions=list(file);
            if(!versions.contains(old)||!versions.contains(next))throw new IOException("Версия не принадлежит файлу");
            return VersionDiff.compare(file,verified(old),verified(next));
        }
    }
    Version pin(Path file,Version version,boolean pinned)throws IOException { synchronized(lock){
        var data=read();String name=key(file);var history=new ArrayList<>(data.getOrDefault(name,List.of()));
        int i=history.indexOf(version);if(i<0)throw new IOException("Версия не принадлежит файлу или уже изменена");
        var updated=new Version(version.id(),version.hash(),version.size(),version.date(),version.description(),pinned);
        history.set(i,updated);data.put(name,List.copyOf(history));write(data);return updated;
    }}
    void remove(Path file,Version version)throws IOException { synchronized(lock){
        var data=read();String name=key(file);var history=new ArrayList<>(data.getOrDefault(name,List.of()));
        int i=history.indexOf(version);
        if(i<=0||history.get(i).pinned())throw new IOException("Нельзя удалить последнюю, закреплённую или отсутствующую версию");
        history.remove(i);data.put(name,List.copyOf(history));write(data);
        // Objects may be shared by other histories or active exports. Do not delete them here.
    }}
    record StorageUsage(long referencedBytes,long reclaimableBytes,int referencedObjects,int unreferencedObjects) {}
    /** Read-only quota audit. An orphan is not deleted: another process or backup may still use it. */
    StorageUsage storageUsage()throws IOException { synchronized(lock){
        var data=read();var refs=new HashMap<String,Long>();
        for(var history:data.values()){
            if(history==null)throw new IOException("Повреждён индекс версий");
            for(var v:history){
                object(v.hash());
                if(v.size()<0)throw new IOException("Некорректный размер версии");
                Long previous=refs.putIfAbsent(v.hash(),v.size());
                if(previous!=null&&previous.longValue()!=v.size())throw new IOException("Конфликт размеров объекта истории");
            }
        }
        long used=0,unused=0;int orphanCount=0;
        for(var entry:refs.entrySet()){
            Path path=object(entry.getKey());
            if(!Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS)||Files.size(path)!=entry.getValue())
                throw new IOException("Объект истории отсутствует или повреждён");
            used=Math.addExact(used,entry.getValue());
        }
        try(var stream=Files.newDirectoryStream(objects)){
            for(Path path:stream){
                if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Подсчёт отменён");
                String hash=path.getFileName().toString();
                if(!hash.matches("[0-9a-f]{64}")||refs.containsKey(hash)||!Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS))continue;
                unused=Math.addExact(unused,Files.size(path));orphanCount++;
            }
        }
        return new StorageUsage(used,unused,refs.size(),orphanCount);
    }}

    record BackupSnapshot(byte[] index,Map<String,Path> objects){}
    private static void validateHistoryName(String name)throws IOException{
        if(name==null||name.isBlank()||name.startsWith("/")||name.contains("\\")||name.contains(":")
            ||Arrays.stream(name.split("/",-1)).anyMatch(p->p.isBlank()||p.equals(".")||p.equals(".."))
            ||name.equals(".journal")||name.startsWith(".journal/"))
            throw new IOException("Недопустимый путь в индексе версий");
    }
    /** Read one immutable index revision, and export only referenced, permitted objects. */
    BackupSnapshot backupSnapshot(java.util.function.Predicate<String> include)throws IOException{ synchronized(lock){
        var source=read();var selected=new LinkedHashMap<String,List<Version>>();
        var refs=new LinkedHashMap<String,Path>();
        var sizes=new HashMap<String,Long>();
        for(var entry:source.entrySet()){
            validateHistoryName(entry.getKey());
            if(!include.test(entry.getKey()))continue;
            var history=entry.getValue();
            if(history==null)throw new IOException("Повреждён индекс версий");
            for(var version:history){
                if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Резервирование отменено");
                if(version==null||version.size()<0)throw new IOException("Повреждён индекс версий");
                if(refs.containsKey(version.hash())){
                    if(sizes.get(version.hash())!=version.size())throw new IOException("Конфликт размеров объекта истории");
                }else{refs.put(version.hash(),verified(version));sizes.put(version.hash(),version.size());}
            }
            selected.put(entry.getKey(),List.copyOf(history));
        }
        byte[] manifest=JSON.writeValueAsBytes(new History(selected));
        if(manifest.length>32L*1024*1024)throw new IOException("Лимит индекса истории");
        return new BackupSnapshot(manifest,Collections.unmodifiableMap(refs));
    }}
    /** Restore/verify must reject incomplete history, even with a valid ZIP checksum manifest. */
    static void validateBackup(Path directory)throws IOException{
        Path index=directory.resolve("index.json"),objects=directory.resolve("objects");
        if(!Files.exists(index,LinkOption.NOFOLLOW_LINKS)){
            if(Files.exists(objects,LinkOption.NOFOLLOW_LINKS))throw new IOException("Объекты истории без индекса");
            return;
        }
        if(!Files.isRegularFile(index,LinkOption.NOFOLLOW_LINKS)||Files.size(index)>32L*1024*1024)
            throw new IOException("Недопустимый индекс истории");
        var history=JSON.readValue(index.toFile(),History.class);
        if(history==null||history.files()==null)throw new IOException("Повреждён индекс истории");
        var checked=new HashMap<String,Long>();
        for(var entry:history.files().entrySet()){
            validateHistoryName(entry.getKey());
            if(entry.getValue()==null)throw new IOException("Повреждён индекс истории");
            for(var version:entry.getValue()){
                if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Проверка отменена");
                if(version==null||version.hash()==null||!version.hash().matches("[0-9a-f]{64}")||version.size()<0)
                    throw new IOException("Недопустимый объект истории");
                Long previous=checked.putIfAbsent(version.hash(),version.size());
                if(previous!=null){
                    if(previous.longValue()!=version.size())throw new IOException("Конфликт размеров объекта истории");
                    continue;
                }
                Path object=objects.resolve(version.hash());
                if(!Files.isDirectory(objects,LinkOption.NOFOLLOW_LINKS)||!Files.isRegularFile(object,LinkOption.NOFOLLOW_LINKS)
                    ||Files.size(object)!=version.size()||!Disk.hash(object).equals(version.hash()))
                    throw new IOException("Резервная история неполна или повреждена");
            }
        }
    }
    void moved(Path from,Path to)throws IOException { synchronized(lock){
        String old=key(from),next=key(to);var data=read();boolean changed=false;
        for(String k:List.copyOf(data.keySet()))if(k.equals(old)||k.startsWith(old+"/")){String target=next+k.substring(old.length());var combined=new ArrayList<>(data.getOrDefault(target,List.of()));combined.addAll(data.remove(k));combined.sort(Comparator.comparing(Version::date).reversed());data.put(target,List.copyOf(combined));changed=true;}
        if(changed)write(data);
    }}
}
