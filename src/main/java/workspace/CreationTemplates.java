package workspace;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.prefs.Preferences;

/** Data-only creation templates; never execute template contents. */
final class CreationTemplates {
 record Type(String name,String ext,String icon,boolean directory,boolean enabled) {}
 static final List<Type> DEFAULTS=List.of(new Type("Папка","","folder-plus",true,true),new Type("Текстовый документ","txt","file-text",false,true),new Type("Документ Word","docx","file-text",false,true),new Type("Таблица Excel","xlsx","file-spreadsheet",false,true),new Type("Презентация PowerPoint","pptx","file-text",false,true),new Type("Java","java","file-code",false,false),new Type("Python","py","file-code",false,false),new Type("JavaScript","js","file-code",false,false),new Type("Markdown","md","file-text",false,false),new Type("HTML","html","file-code",false,false),new Type("CSS","css","file-code",false,false),new Type("JSON","json","file-code",false,false),new Type("CSV","csv","file-spreadsheet",false,false),new Type("XML","xml","file-code",false,false));
 static List<Type> load(Preferences p){var keys=p.get("creationOrder","");List<Type> result=new ArrayList<>();for(String k:keys.split(",")) DEFAULTS.stream().filter(t->t.ext.equals(k.equals("folder")?"":k)&&!result.contains(t)).findFirst().ifPresent(result::add);for(Type t:DEFAULTS)if(!result.contains(t))result.add(t);return result;}
 static boolean enabled(Preferences p,Type t){return p.getBoolean("create."+t.ext,t.enabled);}
 static void save(Preferences p,List<Type> order,Set<Type> enabled){p.put("creationOrder",String.join(",",order.stream().map(t->t.directory?"folder":t.ext).toList()));for(Type t:order)p.putBoolean("create."+t.ext,enabled.contains(t));}
 static Path create(Path root,Path dir,Type type)throws IOException{Disk.directory(root.toFile(),dir.toFile());if(dir.startsWith(root.resolve(".journal")))throw new IOException("Служебный каталог");Path p=Disk.unique(dir,type.directory?"Новая папка":WorkspaceRules.safeName(type.name)+"."+type.ext);if(type.directory)Files.createDirectory(p);else if(Set.of("docx","xlsx","pptx").contains(type.ext)){try(var in=CreationTemplates.class.getResourceAsStream("templates/blank."+type.ext)){if(in==null)throw new IOException("Нет шаблона");Files.copy(in,p);}}else Files.createFile(p);return p;}
 static Path fromTemplate(Path root,Path dir,Path template)throws IOException{Disk.directory(root.toFile(),dir.toFile());if(dir.startsWith(root.resolve(".journal")))throw new IOException("Служебный каталог");Path dest=Disk.unique(dir,WorkspaceRules.safeName(template.getFileName().toString()));Disk.copy(template,dest);return dest;}
 static boolean supportsVariables(Path template){String name=template.getFileName().toString().toLowerCase(Locale.ROOT);int dot=name.lastIndexOf('.');return Files.isRegularFile(template,LinkOption.NOFOLLOW_LINKS)&&dot>=0&&Set.of("txt","md","java","py","js","ts","html","css","json","xml","csv","c","cpp","h","hpp","kt","gradle","properties","sh","bat","ps1").contains(name.substring(dot+1));}
 static Path fromTextTemplate(Path root,Path dir,Path template,Map<String,String> values)throws IOException{
   if(!supportsVariables(template)||Files.size(template)>1024*1024)throw new IOException("Текстовый шаблон должен быть файлом UTF-8 до 1 МиБ");
   Disk.directory(root.toFile(),dir.toFile());if(dir.startsWith(root.resolve(".journal")))throw new IOException("Служебный каталог");
   String source=Files.readString(template,java.nio.charset.StandardCharsets.UTF_8);var matcher=java.util.regex.Pattern.compile("\\$\\{(project|author|subject|date)\\}").matcher(source);String result=matcher.replaceAll(m->java.util.regex.Matcher.quoteReplacement(values.getOrDefault(m.group(1),m.group())));
   Path dest=Disk.unique(dir,WorkspaceRules.safeName(template.getFileName().toString()));Files.writeString(dest,result,java.nio.charset.StandardCharsets.UTF_8,StandardOpenOption.CREATE_NEW);return dest;
 }
}
