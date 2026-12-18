package workspace;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/** A provider returns opaque IDs, not local paths. All calls run off the UI thread. */
interface FileProvider {
    record Entry(String id,String name,boolean folder,long size,String modified,String mime,boolean protectedEntry) {
        @Override public String toString(){return name;}
    }
    record Page(List<Entry> entries,String next){public Page {entries=List.copyOf(entries);}}
    String rootId();
    String label();
    Page list(String parent,String cursor,boolean trash)throws IOException;
    Entry mkdir(String parent,String name)throws IOException;
    void rename(Entry entry,String name)throws IOException;
    void upload(Path file,String parent,String name)throws IOException;
    void download(Entry entry,Path destination)throws IOException;
    void trash(Entry entry)throws IOException;
    void restore(Entry entry)throws IOException;
    void copy(Entry entry,String parent,String name)throws IOException;
    void move(Entry entry,String parent,String name)throws IOException;
}
