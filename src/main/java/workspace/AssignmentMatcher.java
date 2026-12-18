package workspace;

import ru.javajournal.core.model.Homework;
import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;
import java.util.regex.*;

/** Recommendations only: no automatic submission and scan limited to the subject and explicit task bindings. */
final class AssignmentMatcher {
    record Match(Path path,int score,String reason){public String toString(){return path.getFileName()+"  ("+reason+")";}}
    private static final Pattern NUMBER=Pattern.compile("(?iu)(?:урок|задание|дз|hw|homework|lesson|lab|лабораторная)\\s*[-_№#.: ]*([0-9]+)");
    private static final Pattern FILE=Pattern.compile("(?iu)[\\p{L}\\p{N}_-]+\\.(?:py|java|cpp|c|docx|xlsx|pdf|pptx|zip|html|css|js|png|jpg|psd|svg|txt|csv)");
    private static final Set<String> SKIP=Set.of(".git",".idea",".gradle",".journal",".venv","venv","node_modules","__pycache__","build","target","out","материалы преподавателя");
    private static String normalize(String s){return Objects.toString(s,"").toLowerCase(Locale.ROOT).replace('ё','е').replaceAll("[^\\p{L}\\p{N}]+"," ").strip();}
    private static Set<String> numbers(String s){Set<String> out=new HashSet<>();var m=NUMBER.matcher(s);while(m.find())out.add(m.group(1).replaceFirst("^0+(?!$)",""));return out;}
    static boolean excluded(Path p){String n=p.getFileName().toString().toLowerCase(Locale.ROOT);return n.startsWith(".")||SKIP.contains(n)||n.matches(".*(?:secret|credential|password|token|private[_-]?key).*|.*\\.(?:pem|key|pfx|p12|jks|tmp|part)|id_rsa(?:\\..*)?");}
    static List<Match> find(Path root,Homework task,List<Path> bound)throws IOException{
        Path profile=root.toAbsolutePath().normalize();
        if(!Files.isDirectory(profile,LinkOption.NOFOLLOW_LINKS))return List.of();
        Path subject=WorkspaceRules.subject(profile.toFile(),task.subject()).toPath();
        List<Path> bindings=bound.stream().map(p->p.toAbsolutePath().normalize()).filter(p->safePath(profile,p)).toList();
        // Scan the subject itself, not just its predefined "Мои работы" folder.
        // Other directories are searched only when explicitly bound to this task.
        var roots=new LinkedHashSet<Path>();if(safePath(profile,subject))roots.add(subject);roots.addAll(bindings);
        Set<String> numbers=numbers(task.title()),reference=new HashSet<>();
        var matcher=FILE.matcher(Objects.toString(task.description(),""));while(matcher.find())reference.add(matcher.group().toLowerCase(Locale.ROOT));
        String title=normalize(task.title());Map<Path,Match> out=new HashMap<>();int[] count={0};
        for(Path base:roots){
            if(count[0]>=10000||Thread.currentThread().isInterrupted())break;
            Files.walkFileTree(base,EnumSet.noneOf(FileVisitOption.class),12,new SimpleFileVisitor<>(){
                @Override public FileVisitResult preVisitDirectory(Path dir,BasicFileAttributes attr){return excluded(dir)?FileVisitResult.SKIP_SUBTREE:FileVisitResult.CONTINUE;}
                @Override public FileVisitResult visitFile(Path file,BasicFileAttributes attr){
                    if(++count[0]>10000||Thread.currentThread().isInterrupted())return FileVisitResult.TERMINATE;
                    if(!attr.isRegularFile()||excluded(file))return FileVisitResult.CONTINUE;
                    String name=file.getFileName().toString(),normalized=normalize(name);int score=0;String reason="";
                    if(bindings.stream().anyMatch(file::startsWith)){score=100;reason="связано с заданием";}
                    else if(reference.contains(name.toLowerCase(Locale.ROOT))){score=90;reason="имя в описании";}
                    else if(!title.isBlank()&&normalized.contains(title)&& (numbers.isEmpty()||!Collections.disjoint(numbers,numbers(name)))){score=80;reason="название задания";}
                    else if(!Collections.disjoint(numbers,numbers(name))){score=60;reason="номер задания";}
                    if(score>0)out.put(file,new Match(file,score,reason));return FileVisitResult.CONTINUE;
                }
                @Override public FileVisitResult visitFileFailed(Path file,IOException error){return FileVisitResult.CONTINUE;}
            });
        }
        if(Thread.currentThread().isInterrupted())throw new java.io.InterruptedIOException("Поиск отменён");
        return out.values().stream().sorted(Comparator.comparingInt(Match::score).reversed().thenComparing(m->m.path().toString())).limit(100).toList();
    }
    private static boolean safePath(Path root,Path path){
        if(!path.startsWith(root)||path.equals(root))return false;
        Path current=root;
        for(Path part:root.relativize(path)){
            current=current.resolve(part);
            if(excluded(current)||Files.isSymbolicLink(current)||!Files.exists(current,LinkOption.NOFOLLOW_LINKS))return false;
        }
        return true;
    }
}
