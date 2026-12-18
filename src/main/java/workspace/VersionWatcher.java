package workspace;

import java.io.*;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import static java.nio.file.StandardWatchEventKinds.*;

/** External-save history with optional document discovery.
 * One worker per profile, stable metadata/debounce, no writes to working documents. */
final class VersionWatcher implements AutoCloseable {
    private static final long DEBOUNCE=TimeUnit.SECONDS.toNanos(2);
    private static final long MIN_INTERVAL=TimeUnit.SECONDS.toNanos(10);
    private static final long REFRESH=TimeUnit.SECONDS.toNanos(30);
    private record Stamp(long size,java.nio.file.attribute.FileTime time,Object key){}
    private record Pending(Stamp stamp,long since){}
    private final Path root;
    private final WatchService watch;
    private final Thread worker;
    private final Consumer<IOException> error;
    private volatile boolean closed;
    private final boolean discover;
    VersionWatcher(Path root,Consumer<IOException> error)throws IOException {this(root,error,false);}
    VersionWatcher(Path root,Consumer<IOException> error,boolean discover)throws IOException {
        this.discover=discover;
        this.root=root.toAbsolutePath().normalize();this.error=error;
        watch=FileSystems.getDefault().newWatchService();
        worker=Thread.ofVirtual().name("orbita-version-watch").start(this::loop);
    }
    private Stamp stamp(Path p)throws IOException{
        if(!p.startsWith(root)||Files.isSymbolicLink(root))return null;
        Path current=root;for(Path part:root.relativize(p)){current=current.resolve(part);if(Files.isSymbolicLink(current))return null;}
        try{
            var a=Files.readAttributes(p,BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);
            return a.isRegularFile()&&a.size()<=128L*1024*1024?new Stamp(a.size(),a.lastModifiedTime(),a.fileKey()):null;
        }catch(NoSuchFileException e){return null;}
    }
    private void discoverDocuments(Set<Path> tracked,Set<Path> dirs)throws IOException{
        Files.walkFileTree(root,Set.of(),12,new SimpleFileVisitor<Path>(){
            int seen;
            long bytes;
            private boolean allowed(Path p){
                String name=p.getFileName().toString().toLowerCase(Locale.ROOT);
                return !name.startsWith(".")&&!name.startsWith("~")&&SyncPaths.allowed(root.relativize(p).toString().replace('\\','/'));
            }
            public FileVisitResult preVisitDirectory(Path p,BasicFileAttributes a){
                if(closed||++seen>5000||dirs.size()>=256)return FileVisitResult.TERMINATE;
                if(!p.equals(root)&&(!allowed(p)||Set.of("node_modules","build","target","out","venv","dist").contains(p.getFileName().toString())||Files.exists(p.resolve(".git"),LinkOption.NOFOLLOW_LINKS)))return FileVisitResult.SKIP_SUBTREE;
                dirs.add(p);
                return FileVisitResult.CONTINUE;
            }
            public FileVisitResult visitFile(Path p,BasicFileAttributes a){
                if(closed||++seen>5000||tracked.size()>=2000)return FileVisitResult.TERMINATE;
                if(a.isRegularFile()&&a.size()>0&&a.size()<=8L*1024*1024&&allowed(p)&&!tracked.contains(p)
                    &&p.getFileName().toString().toLowerCase(Locale.ROOT).matches(".+\\.(docx|xlsx|pptx|odt|ods|odp|rtf|md|txt|py|java|cpp|html|css)")
                    &&bytes+a.size()<=64L*1024*1024){
                    bytes+=a.size();tracked.add(p);
                }
                return FileVisitResult.CONTINUE;
            }
            public FileVisitResult visitFileFailed(Path file,IOException ex){return FileVisitResult.CONTINUE;}
        });
    }
    private void loop(){
        Map<Path,WatchKey> keys=new HashMap<>();
        Map<Path,Stamp> observed=new HashMap<>();
        Map<Path,Pending> pending=new HashMap<>();
        Map<Path,Long> lastSave=new HashMap<>();
        Set<Path> tracked=new HashSet<>();
        long refresh=0;boolean reported=false;
        try{
            var store=new VersionStore(root);
            while(!closed&&!Thread.currentThread().isInterrupted()){
                long now=System.nanoTime();
                if(now>=refresh){
                    refresh=now+REFRESH;
                    try{
                        tracked=new HashSet<>(store.trackedPaths());
                        Set<Path> dirs=new HashSet<>();
                        if(discover)discoverDocuments(tracked,dirs);
                        observed.keySet().retainAll(tracked);pending.keySet().retainAll(tracked);lastSave.keySet().retainAll(tracked);
                        for(Path p:tracked){
                            Stamp current=stamp(p);
                            if(current==null){observed.remove(p);pending.remove(p);continue;}
                            dirs.add(p.getParent());
                            if(!Objects.equals(current,observed.put(p,current)))pending.put(p,new Pending(current,now));
                        }
                        for(var it=keys.entrySet().iterator();it.hasNext();){var e=it.next();if(!dirs.contains(e.getKey())||!e.getValue().isValid()){e.getValue().cancel();it.remove();}}
                        for(Path dir:dirs)if(!keys.containsKey(dir))keys.put(dir,dir.register(watch,ENTRY_CREATE,ENTRY_MODIFY,ENTRY_DELETE));
                        reported=false;
                    }catch(IOException ex){if(!reported){error.accept(ex);reported=true;}}
                }
                WatchKey k=watch.poll(250,TimeUnit.MILLISECONDS);
                if(k!=null){
                    Path dir=(Path)k.watchable();
                    for(var e:k.pollEvents()){
                        if(e.kind()==OVERFLOW){refresh=0;continue;}
                        if(e.context() instanceof Path relative){
                            Path file=dir.resolve(relative);
                            if(!tracked.contains(file))continue;
                            try{Stamp current=stamp(file);if(current==null){observed.remove(file);pending.remove(file);}
                                else{observed.put(file,current);pending.put(file,new Pending(current,System.nanoTime()));}}
                            catch(IOException ex){error.accept(ex);}
                        }
                    }
                    if(!k.reset())refresh=0;
                }
                now=System.nanoTime();
                for(var it=pending.entrySet().iterator();it.hasNext();){
                    if(closed||Thread.currentThread().isInterrupted())return;
                    var e=it.next();Path file=e.getKey();Pending candidate=e.getValue();
                    if(now-candidate.since()<DEBOUNCE||lastSave.containsKey(file)&&now-lastSave.get(file)<MIN_INTERVAL)continue;
                    try{
                        Stamp current=stamp(file);
                        if(current==null){it.remove();continue;}
                        if(!current.equals(candidate.stamp())){e.setValue(new Pending(current,now));continue;}
                        if(discover&&current.size()>0&&current.size()<=8L*1024*1024&&store.list(file).isEmpty()){
                            store.save(file,"Исходная версия");
                        }else if(store.saveAutomatic(file))lastSave.put(file,System.nanoTime());
                        it.remove();
                    }catch(IOException ex){if(closed||Thread.currentThread().isInterrupted())return;it.remove();error.accept(ex);}
                }
            }
        }catch(InterruptedException ex){Thread.currentThread().interrupt();}
        catch(ClosedWatchServiceException ignored){}
        catch(IOException ex){if(!closed)error.accept(ex);}
        finally{try{keys.values().forEach(WatchKey::cancel);}catch(ClosedWatchServiceException ignored){}try{watch.close();}catch(IOException ignored){}}
    }
    @Override public void close(){closed=true;worker.interrupt();try{watch.close();}catch(IOException ignored){}}
}
