package workspace;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.*;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;

/** Opt-in local rules on completed downloads. No commands, deletes, network actions or recursive triggers. */
final class AutomationRules {
    enum Action { COPY, NOTIFY }
    record Rule(String id,boolean enabled,String extension,Action action,String destination){
        Rule {if(id==null||!id.matches("[a-zA-Z0-9-]{1,60}")||extension==null||!extension.matches("(?:\\*|[a-z0-9]{1,12})")||action==null||destination==null||destination.length()>500)throw new IllegalArgumentException("Некорректное правило");if(action==Action.COPY&&(destination.isBlank()||Path.of(destination).isAbsolute()))throw new IllegalArgumentException("Нужен относительный каталог");}
        public String toString(){return (enabled?"Вкл. ":"Выкл. ")+"*."+extension+" → "+(action==Action.COPY?destination:"уведомление");}
    }
    record Result(int completed,List<String> lines){}
    private static final ObjectMapper JSON=new ObjectMapper();
    private final Path root,meta;
    AutomationRules(Path root)throws IOException{this.root=root.toRealPath();meta=this.root.resolve(".journal");if(Files.isSymbolicLink(meta)||!Files.isDirectory(meta,LinkOption.NOFOLLOW_LINKS))throw new IOException("Служебный каталог недоступен");}
    synchronized List<Rule> read()throws IOException{Path file=meta.resolve("automation.json");if(!Files.exists(file,LinkOption.NOFOLLOW_LINKS))return List.of();if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)||Files.size(file)>65536)throw new IOException("Недопустимый файл правил");List<Rule> rules=Arrays.asList(JSON.readValue(file.toFile(),Rule[].class));if(rules.size()>50||rules.stream().map(Rule::id).distinct().count()!=rules.size())throw new IOException("Некорректный список правил");return List.copyOf(rules);}
    synchronized void save(List<Rule> rules)throws IOException{if(rules.size()>50||rules.stream().map(Rule::id).distinct().count()!=rules.size())throw new IOException("Некорректный список правил");for(Rule r:rules)if(r.action==Action.COPY)directory(r.destination);Path t=Files.createTempFile(meta,"automation-",".part");try{JSON.writeValue(t.toFile(),rules);Files.move(t,meta.resolve("automation.json"),StandardCopyOption.REPLACE_EXISTING);}finally{Files.deleteIfExists(t);}}
    private Path directory(String rel)throws IOException{Path d=root.resolve(rel).normalize();if(!d.startsWith(root)||d.startsWith(meta)||!Files.isDirectory(d,LinkOption.NOFOLLOW_LINKS)||!d.toRealPath().startsWith(root))throw new IOException("Недопустимый каталог назначения");Path cursor=root;for(Path part:root.relativize(d)){cursor=cursor.resolve(part);if(Files.isSymbolicLink(cursor))throw new IOException("Символическая ссылка");}return d;}
    synchronized Result run(Path downloaded,boolean preview)throws IOException{Path f=downloaded.toAbsolutePath().normalize();if(!f.startsWith(root)||f.startsWith(meta)||!Files.isRegularFile(f,LinkOption.NOFOLLOW_LINKS)||!f.toRealPath().startsWith(root))return new Result(0,List.of());String name=f.getFileName().toString();int dot=name.lastIndexOf('.');String ext=dot<0?"":name.substring(dot+1).toLowerCase(Locale.ROOT);ArrayList<String> lines=new ArrayList<>();int done=0;for(Rule r:read()){if(!r.enabled||!(r.extension.equals("*")||r.extension.equals(ext)))continue;try{if(r.action==Action.NOTIFY){lines.add("Уведомление: "+name);done++;}else{Path target=directory(r.destination).resolve(name);if(target.equals(f)||Files.exists(target,LinkOption.NOFOLLOW_LINKS)){lines.add("Пропущено (существует): "+root.relativize(target));continue;}if(!preview)Files.copy(f,target);lines.add((preview?"Копировать: ":"Скопировано: ")+root.relativize(target));done++;}}catch(IOException e){lines.add("Ошибка: "+Objects.toString(e.getMessage(),"копирование"));}}if(!preview&&!lines.isEmpty())log(lines);return new Result(done,List.copyOf(lines));}
    synchronized List<String> history()throws IOException{Path p=meta.resolve("automation.log");if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)||Files.size(p)>512*1024)return List.of();return Files.readAllLines(p);}
    private void log(List<String> lines)throws IOException{var old=new ArrayList<>(history());for(String s:lines)old.add(Instant.now()+" "+s.replace('\n',' ').replace('\r',' '));if(old.size()>200)old=new ArrayList<>(old.subList(old.size()-200,old.size()));Path t=Files.createTempFile(meta,"automation-log-",".part");try{Files.write(t,old);Files.move(t,meta.resolve("automation.log"),StandardCopyOption.REPLACE_EXISTING);}finally{Files.deleteIfExists(t);}}
}
