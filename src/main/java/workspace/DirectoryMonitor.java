package workspace;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import static java.nio.file.StandardWatchEventKinds.*;

/** Watch only displayed directories. Overflow and registration races request a complete rescan. */
final class DirectoryMonitor implements AutoCloseable {
    private final WatchService service;
    private final BiConsumer<Path,Set<Path>> changed;
    private volatile Set<Path> requested=Set.of();
    private volatile boolean closed;
    private final Thread thread;
    DirectoryMonitor(BiConsumer<Path,Set<Path>> changed)throws IOException{this.changed=changed;service=FileSystems.getDefault().newWatchService();thread=Thread.ofVirtual().name("jw-directory-watch").start(this::loop);}
    void watch(Path... dirs){Set<Path> paths=new HashSet<>();for(Path p:dirs)if(p!=null)paths.add(p);requested=Set.copyOf(paths);}
    private void loop(){Map<Path,WatchKey> keys=new HashMap<>();try{while(!closed){
        Set<Path> desired=requested;
        for(var it=keys.entrySet().iterator();it.hasNext();){var e=it.next();if(!desired.contains(e.getKey())||!e.getValue().isValid()){e.getValue().cancel();it.remove();}}
        for(Path p:desired)if(!keys.containsKey(p)&&Files.isDirectory(p,LinkOption.NOFOLLOW_LINKS))try{keys.put(p,p.register(service,ENTRY_CREATE,ENTRY_DELETE,ENTRY_MODIFY));changed.accept(p,null);}catch(IOException ignored){/* Periodic full scan remains available. */}
        WatchKey k=service.poll(250,TimeUnit.MILLISECONDS);if(k!=null){Path dir=(Path)k.watchable();boolean overflow=false;Set<Path> paths=new HashSet<>();for(var event:k.pollEvents()){if(event.kind()==OVERFLOW){overflow=true;break;}if(event.context() instanceof Path relative)paths.add(dir.resolve(relative));else overflow=true;}if(!k.reset())overflow=true;if(overflow||!paths.isEmpty())changed.accept(dir,overflow?null:paths);}
    }}catch(InterruptedException e){Thread.currentThread().interrupt();}catch(ClosedWatchServiceException ignored){}finally{try{keys.values().forEach(WatchKey::cancel);}catch(ClosedWatchServiceException ignored){}}}
    @Override public void close(){closed=true;try{service.close();}catch(IOException ignored){}thread.interrupt();}
}
