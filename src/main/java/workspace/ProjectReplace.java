package workspace;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;

/** A bounded plan. Closed files are revalidated before writing; open buffers stay unsaved. */
final class ProjectReplace {
    record Options(boolean matchCase,boolean wholeWord,boolean regex){static final Options LITERAL=new Options(true,false,false);}
    record Edit(Path file, EditorFiles.Snapshot original, String replacement, int count,boolean open) {
        @Override public String toString(){return file.getFileName()+" — "+count+(open?"    редактор":"");}
        String diff(){String[] a=original.text().split("\n",-1),b=replacement.split("\n",-1);StringBuilder out=new StringBuilder();int shown=0;for(int i=0;i<Math.max(a.length,b.length)&&shown<35;i++){String before=i<a.length?a[i]:null,after=i<b.length?b[i]:null;if(Objects.equals(before,after))continue;if(before!=null)out.append("− ").append(i+1).append("  ").append(before.substring(0,Math.min(300,before.length()))).append('\n');if(after!=null)out.append("+ ").append(i+1).append("  ").append(after.substring(0,Math.min(300,after.length()))).append('\n');shown++;}if(shown==35)out.append("…\n");return out.toString();}
    }
    record Result(int changed, List<String> failed) {}
    static List<Edit> preview(Path base,Path project,String query,String replacement,Set<Path> excluded)throws IOException {
        return preview(base,project,query,replacement,excluded,Map.of(),Options.LITERAL);
    }
    static List<Edit> preview(Path base,Path project,String query,String replacement,Set<Path> excluded,Map<Path,EditorFiles.Snapshot> buffers,Options options)throws IOException {
        if(query.isEmpty())return List.of();if(query.length()>512||replacement.length()>8192)throw new IOException("Слишком длинное выражение");List<Edit> edits=new ArrayList<>();long bytes=0;
        String expr=options.regex()?query:Pattern.quote(query);if(options.wholeWord())expr="(?<![\\p{L}\\p{N}_$])(?:"+expr+")(?![\\p{L}\\p{N}_$])";Pattern pattern=Pattern.compile(expr,options.matchCase()?0:Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE);
        Set<Path> paths=new TreeSet<>(DeveloperTools.files(project));for(Path path:buffers.keySet())if(path.startsWith(project))paths.add(path);
        for(Path p:paths) {
            if(Thread.currentThread().isInterrupted())throw new IOException("Отмена");
            if(excluded.contains(p)||p.toString().contains(java.io.File.separator+"Материалы преподавателя"+java.io.File.separator))continue;
            EditorFiles.Snapshot snap;boolean open=buffers.containsKey(p);try{EditorFiles.checked(base,p);snap=open?buffers.get(p):EditorFiles.read(base,p);}catch(IOException e){continue;}
            bytes+=snap.raw().length()*2L;if(bytes>32_000_000)throw new IOException("Проект слишком велик для безопасного предварительного просмотра");
            String text=snap.text();var matcher=pattern.matcher(text);StringBuilder out=new StringBuilder();int last=0,count=0;while(matcher.find()){if(++count>200000||out.length()+(long)matcher.start()-last+replacement.length()>EditorFiles.LIMIT)throw new IOException("Слишком много замен: "+p.getFileName());out.append(text,last,matcher.start()).append(replacement);last=matcher.end();}
            if(count==0)continue;out.append(text,last,text.length());String changed=out.toString();if(changed.equals(text))continue;if(snap.encode(changed).getBytes(StandardCharsets.UTF_8).length>EditorFiles.LIMIT)throw new IOException("Результат больше 2 МБ: "+p.getFileName());
            edits.add(new Edit(p,snap,changed,count,open));
        }return List.copyOf(edits);
    }
    static Result apply(Path base,List<Edit> edits)throws IOException {
        for(var e:edits){if(e.open())throw new IOException("Открытый файл необходимо изменить в редакторе");if(!EditorFiles.read(base,e.file()).raw().equals(e.original().raw()))throw new EditorFiles.Conflict();}
        int changed=0;List<String> errors=new ArrayList<>();for(var e:edits){try{EditorFiles.save(base,e.file(),e.original(),e.replacement());changed++;}catch(IOException ex){errors.add(e.file().getFileName()+": "+ex.getMessage());}}
        return new Result(changed,List.copyOf(errors));
    }
}
