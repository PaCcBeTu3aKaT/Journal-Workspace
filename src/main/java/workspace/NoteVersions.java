package workspace;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.*;
import java.nio.file.*;
import java.util.*;
/** Bounded history/trash beside existing notes; original academic.json schema is unchanged. */
final class NoteVersions {
    record Version(AcademicStore.Note note,boolean deleted,String time){}
    private static final ObjectMapper JSON=new ObjectMapper();
    private final Path file;
    NoteVersions(Path root){file=root.resolve(".journal/note-versions.json");}
    synchronized List<Version> read() throws IOException {if(!Files.exists(file,LinkOption.NOFOLLOW_LINKS))return List.of();if(Files.isSymbolicLink(file)||Files.size(file)>12*1024*1024)throw new IOException("Недоступна история заметок");return List.of(JSON.readValue(file.toFile(),Version[].class));}
    synchronized void record(AcademicStore.Note note,boolean deleted)throws IOException{List<Version> history=new ArrayList<>(read());history.addFirst(new Version(note,deleted,java.time.Instant.now().toString()));while(history.size()>160)history.removeLast();write(history);}
    private void write(List<Version> history)throws IOException{Files.createDirectories(file.getParent());Path temp=Files.createTempFile(file.getParent(),"note-versions-",".part");try{JSON.writeValue(temp.toFile(),history);while(Files.size(temp)>12*1024*1024&&history.size()>1){history.removeLast();JSON.writeValue(temp.toFile(),history);}if(Files.size(temp)>12*1024*1024)throw new IOException("Заметка слишком велика для истории");try{Files.move(temp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}catch(AtomicMoveNotSupportedException e){Files.move(temp,file,StandardCopyOption.REPLACE_EXISTING);}}finally{Files.deleteIfExists(temp);}}
    synchronized void purge(Set<String> ids,List<AcademicStore.Note> current)throws IOException{Set<String> allowed=new HashSet<>();trash(current).forEach(v->allowed.add(v.note().id()));allowed.retainAll(ids);if(allowed.isEmpty())return;List<Version> history=new ArrayList<>(read());history.removeIf(v->allowed.contains(v.note().id()));write(history);List<AcademicStore.Note> retained=new ArrayList<>(current);history.forEach(v->retained.add(v.note()));new NoteAssets(file.getParent().getParent()).prune(retained);ChangeJournal.add(file.getParent().getParent(),"Корзина заметок очищена","Удалено: "+allowed.size());}
    List<Version> forNote(String id)throws IOException{return read().stream().filter(v->v.note().id().equals(id)).toList();}
    List<Version> trash(List<AcademicStore.Note> current)throws IOException{Set<String> live=new HashSet<>();current.forEach(n->live.add(n.id()));Map<String,Version> latest=new LinkedHashMap<>();for(var v:read())latest.putIfAbsent(v.note().id(),v);return latest.values().stream().filter(v->v.deleted()&&!live.contains(v.note().id())).toList();}
}
