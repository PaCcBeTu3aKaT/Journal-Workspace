package workspace;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.prefs.Preferences;

/** Explicit executable paths, never parsed as shell commands. */
final class ToolPaths {
    private static final Preferences prefs=Preferences.userNodeForPackage(ToolPaths.class);
    static final List<String> NAMES=List.of("java","python","node","cc","c++","gradle","mvn","bash","powershell","cmd");
    static String configured(String name){return prefs.get("tools.path."+name,"");}
    static void set(String name,String value)throws IOException {if(!NAMES.contains(name))throw new IOException("Неизвестный инструмент");if(value.isBlank()){prefs.remove("tools.path."+name);return;}Path p=Path.of(value).toAbsolutePath().normalize();if(!Files.isRegularFile(p)||!Files.isExecutable(p))throw new IOException("Недоступный исполняемый файл: "+name);prefs.put("tools.path."+name,p.toString());}
    static List<String> override(String name,List<String> args){String value=configured(name);if(value.isBlank()||args.isEmpty())return args;ArrayList<String> out=new ArrayList<>(args);out.set(0,value);if(name.equals("python")&&out.size()>1&&out.get(1).equals("-3"))out.remove(1);return List.copyOf(out);}
}
