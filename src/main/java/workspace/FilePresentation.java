package workspace;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.scene.image.Image;

/** Bounded decoded-image cache, coalesced requests, and cancellable visible-cell jobs. */
final class FilePresentation implements AutoCloseable {
    record Key(Path path,long modified,long size,boolean folder,boolean thumbnail){}
    record Details(String count,Image thumbnail){}
    private final Object lock=new Object();
    private final ThreadPoolExecutor executor=new ThreadPoolExecutor(2,2,10,TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(96),r->{Thread t=new Thread(r,"jw-file-presentation");t.setDaemon(true);return t;});
    private final LinkedHashMap<Key,Details> cache=new LinkedHashMap<>(128,.75f,true);
    private final Map<Key,Job> jobs=new HashMap<>();
    private long bytes, generation;
    private boolean closed;
    FilePresentation(){executor.allowCoreThreadTimeOut(true);configure();}
    void configure(){int workers=PerformancePolicy.mode().thumbnailWorkers;if(workers>executor.getMaximumPoolSize()){executor.setMaximumPoolSize(workers);executor.setCorePoolSize(workers);}else{executor.setCorePoolSize(workers);executor.setMaximumPoolSize(workers);}synchronized(lock){trim();}}
    private static long weight(Details d){Image im=d.thumbnail();return 192+(d.count()==null?0:d.count().length()*2L)+(im==null?0:4L*(long)Math.ceil(im.getWidth())*(long)Math.ceil(im.getHeight()));}
    private void trim(){while(cache.size()>1024||bytes>PerformancePolicy.mode().thumbnailBytes){var it=cache.values().iterator();bytes-=weight(it.next());it.remove();}}
    final class Ticket implements AutoCloseable {
        private final Job job;private final long epoch;private final Consumer<Details> done;private volatile boolean cancelled;
        Ticket(Job job,long epoch,Consumer<Details> done){this.job=job;this.epoch=epoch;this.done=done;}
        void deliver(Details value){synchronized(lock){if(cancelled||closed||epoch!=generation)return;}done.accept(value);}
        @Override public void close(){cancelled=true;if(job!=null)synchronized(lock){job.tickets.remove(this);if(job.tickets.isEmpty()&&jobs.remove(job.key,job)){job.task.cancel(true);executor.remove(job.task);}}}
    }
    private final class Job {
        final Key key;final long epoch;final List<Ticket> tickets=new ArrayList<>();final FutureTask<Void> task;
        Job(Key key,long epoch){this.key=key;this.epoch=epoch;task=new FutureTask<>(()->{load(this);return null;});}
    }
    Ticket request(Path path,long modified,long size,boolean folder,boolean thumbnail,Consumer<Details> done){
        Key key=new Key(path,modified,size,folder,thumbnail);
        synchronized(lock){
            Ticket empty=new Ticket(null,generation,done);if(closed)return empty;
            Details hit=cache.get(key);if(hit!=null){Platform.runLater(()->empty.deliver(hit));return empty;}
            Job job=jobs.get(key);boolean created=job==null;if(created){job=new Job(key,generation);jobs.put(key,job);}
            Ticket ticket=new Ticket(job,generation,done);job.tickets.add(ticket);
            if(created)try{executor.execute(job.task);}catch(RejectedExecutionException ex){jobs.remove(key);ticket.cancelled=true;}
            return ticket;
        }
    }
    private void load(Job job){
        Details value=null;Key k=job.key;
        try{
            if(!Files.isSymbolicLink(k.path())&&!Thread.currentThread().isInterrupted()){
                if(k.folder()){
                    long n;try(var stream=Files.list(k.path())){n=stream.filter(p->!p.getFileName().toString().equals(".journal")).limit(1001).count();}
                    value=new Details(n>1000?"1000+ элементов":n+" эл.",null);
                }else if(k.thumbnail()&&k.size()<=8*1024*1024){try(var in=Files.newInputStream(k.path())){Image image=new Image(in,160,100,true,true);value=new Details(null,image.isError()?null:image);}}
            }
        }catch(IOException|RuntimeException ignored){/* Unreadable decoration does not invalidate a file. */}
        List<Ticket> listeners;
        synchronized(lock){
            if(!jobs.remove(k,job)||closed||job.epoch!=generation)return;
            if(value==null)return;
            Details old=cache.put(k,value);if(old!=null)bytes-=weight(old);bytes+=weight(value);trim();listeners=List.copyOf(job.tickets);job.tickets.clear();
        }
        Details result=value;Platform.runLater(()->listeners.forEach(t->t.deliver(result)));
    }
    void clearCache(){synchronized(lock){generation++;for(Job j:jobs.values())j.task.cancel(true);jobs.clear();executor.purge();cache.clear();bytes=0;}}
    long cacheBytes(){synchronized(lock){return bytes;}}
    int pending(){synchronized(lock){return jobs.size();}}
    @Override public void close(){synchronized(lock){closed=true;clearCache();}executor.shutdownNow();}
}
