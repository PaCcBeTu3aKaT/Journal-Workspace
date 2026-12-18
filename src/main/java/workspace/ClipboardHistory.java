package workspace;
import java.nio.file.Path;
import java.util.*;
/** Explicit in-app clipboard history; no polling of the OS clipboard. */
final class ClipboardHistory {
 record Entry(List<Path> files,String text,boolean cut,boolean pinned){Entry{files=List.copyOf(files);}String title(){return files.isEmpty()?text.replace('\n',' '):(cut?"Вырезано: ":"Скопировано: ")+String.join(", ",files.stream().map(p->p.getFileName().toString()).toList());}}
 private final List<Entry> entries=new ArrayList<>();
 void addFiles(List<Path> files,boolean cut){if(!files.isEmpty())add(new Entry(files,"",cut,false));}
 void addText(String text){if(text!=null&&!text.isBlank())add(new Entry(List.of(),text,false,false));}
 private void add(Entry e){boolean pinned=entries.stream().anyMatch(a->a.files.equals(e.files)&&a.text.equals(e.text)&&a.pinned);entries.removeIf(a->a.files.equals(e.files)&&a.text.equals(e.text));entries.addFirst(new Entry(e.files,e.text,e.cut,pinned));while(entries.size()>50){int i=entries.size()-1;while(i>=0&&entries.get(i).pinned)i--;if(i<0){entries.removeFirst();break;}entries.remove(i);}}
 List<Entry> search(String q){String key=q.toLowerCase(Locale.ROOT);return entries.stream().filter(e->e.title().toLowerCase(Locale.ROOT).contains(key)).toList();}
 void pin(Entry e){int i=entries.indexOf(e);if(i>=0)entries.set(i,new Entry(e.files,e.text,e.cut,!e.pinned));}
 void remove(Entry e){entries.remove(e);}void clear(){entries.removeIf(e->!e.pinned);}
}
