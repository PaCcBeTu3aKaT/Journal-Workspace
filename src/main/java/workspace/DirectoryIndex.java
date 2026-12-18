package workspace;

import java.io.*;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

/** An in-memory index only for opened folders. Watch events update affected entries;
 * explicit refresh and overflow re-enumerate the directory. All disk work is on workers. */
final class DirectoryIndex {
    private static final int MAX_CHANGES=2048;
    record SortKey(String group,String order,boolean descending){}
    private record QueryKey(String query,SortKey sort){}
    private static final class State {
        final ReentrantLock read=new ReentrantLock();
        Map<Path,FxWorkspace.FileEntry> entries;
        QueryKey lastQuery;List<FxWorkspace.FileEntry> lastResult;
        final Set<Path> dirty=new HashSet<>();boolean full=true;
        synchronized void mark(Set<Path> changed){if(changed==null||dirty.size()+changed.size()>MAX_CHANGES){full=true;dirty.clear();}else if(!full)dirty.addAll(changed);}
        synchronized Changes take(){var changes=new Changes(full,Set.copyOf(dirty));full=false;dirty.clear();return changes;}
    }
    private record Changes(boolean full,Set<Path> paths){}
    private final Map<Path,State> states=new ConcurrentHashMap<>();
    void keep(Path... dirs){Set<Path> wanted=new HashSet<>();for(Path d:dirs)if(d!=null)wanted.add(d);states.keySet().removeIf(p->!wanted.contains(p));}
    void clear(){states.clear();}
    void changed(Path directory,Set<Path> paths){State s=states.get(directory);if(s!=null)s.mark(paths);}
    List<FxWorkspace.FileEntry> read(Path directory,String query,Comparator<FxWorkspace.FileEntry> order,boolean force)throws IOException{
        return read(directory,query,order,force,null);
    }
    List<FxWorkspace.FileEntry> read(Path directory,String query,Comparator<FxWorkspace.FileEntry> order,boolean force,SortKey sortKey)throws IOException{
        State state=states.computeIfAbsent(directory,p->new State());
        try{state.read.lockInterruptibly();}catch(InterruptedException e){Thread.currentThread().interrupt();throw new InterruptedIOException("Чтение папки отменено");}
        try{
            Changes changes=state.take();
            String key=query.toLowerCase(Locale.ROOT);
            QueryKey requested=sortKey==null?null:new QueryKey(key,sortKey);
            if(!force&&!changes.full()&&changes.paths().isEmpty()&&requested!=null&&requested.equals(state.lastQuery)&&state.lastResult!=null)return state.lastResult;
            if(force||changes.full()||!changes.paths().isEmpty()){state.lastQuery=null;state.lastResult=null;}
            if(force||changes.full()||state.entries==null){Map<Path,FxWorkspace.FileEntry> fresh=new HashMap<>();try(var stream=Files.newDirectoryStream(directory)){for(Path p:stream){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Чтение папки отменено");var entry=entry(p);if(entry!=null)fresh.put(p,entry);}}state.entries=fresh;}
            else for(Path p:changes.paths()){if(!Objects.equals(p.getParent(),directory))continue;var e=entry(p);if(e==null)state.entries.remove(p);else state.entries.put(p,e);}
            List<FxWorkspace.FileEntry> result=new ArrayList<>(state.entries.size());for(var e:state.entries.values())if(key.isEmpty()||e.name().toLowerCase(Locale.ROOT).contains(key))result.add(e);result.sort(order);
            if(requested!=null){state.lastQuery=requested;state.lastResult=List.copyOf(result);return state.lastResult;}
            return result;
        }catch(IOException|RuntimeException e){state.lastQuery=null;state.lastResult=null;state.mark(null);throw e;}finally{state.read.unlock();}
    }
    private static FxWorkspace.FileEntry entry(Path p)throws IOException{
        String name=p.getFileName().toString();if(!DirectoryListing.visibleName(name))return null;
        try{var a=Files.readAttributes(p,BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);if(a.isSymbolicLink()||!(a.isDirectory()||a.isRegularFile()))return null;return new FxWorkspace.FileEntry(p,a.isDirectory(),a.isDirectory()?0:a.size(),a.lastModifiedTime().toMillis());}catch(NoSuchFileException|AccessDeniedException e){return null;}
    }
}
