package workspace;
import java.util.*;
import java.util.prefs.*;
import java.io.IOException;

/** Personal presets are local preferences; the existing JSON format is unchanged. */
final class ThemeRepository {
    private final Preferences node;
    ThemeRepository(Preferences prefs){node=prefs.node("personalThemes");}
    Map<String,Theme> all(){
        Map<String,Theme> result=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        try{for(String key:node.keys())try{Theme t=Theme.parse(node.get(key,""));result.put(t.name(),t);}catch(Exception ignored){}}
        catch(BackingStoreException e){throw new IllegalStateException("Не удалось прочитать личные темы",e);}
        return result;
    }
    Theme save(String name,Theme t)throws IOException{
        Theme named=new Theme(t.version(),name.strip(),t.background(),t.sidebar(),t.surface(),t.text(),t.muted(),t.accent(),t.radius(),t.fontSize());
        var existing=all();if(existing.size()>=100&&!existing.containsKey(named.name()))throw new IOException("Достигнут лимит в 100 личных тем");
        String key=key(name);node.put(key,named.json());return named;
    }
    private final static com.fasterxml.jackson.databind.ObjectMapper JSON=new com.fasterxml.jackson.databind.ObjectMapper();
    void saveBackground(String name,BackgroundEngine.Snapshot s)throws IOException{String encoded=JSON.writeValueAsString(s);if(encoded.length()>Preferences.MAX_VALUE_LENGTH)throw new IOException("Слишком много параметров фотофона");node.node("photoPresets").put(key(name),encoded);}
    Optional<BackgroundEngine.Snapshot> background(String name)throws IOException{String value=node.node("photoPresets").get(key(name),"");return value.isEmpty()?Optional.empty():Optional.of(JSON.readValue(value,BackgroundEngine.Snapshot.class));}
    void remove(String name){node.remove(key(name));node.node("photoPresets").remove(key(name));}
    private static String key(String name){return Disk.key(name.strip().toLowerCase(Locale.ROOT));}
}
