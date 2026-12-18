package workspace;

import org.eclipse.jgit.diff.*;
import java.io.*;
import java.nio.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;

/** Bounded, read-only UTF-8 comparison. No binary document is presented as text. */
final class VersionDiff {
    private static final int LIMIT=512*1024;
    private static final Set<String> EXT=Set.of("txt","md","markdown","java","py","js","mjs","ts","json","xml","html","css","csv","yaml","yml","toml","ini","properties","sql","c","cpp","h","hpp","sh","bat","ps1","log","gradle","kt","rs","go");
    static boolean supported(Path file){
        String name=file.getFileName().toString().toLowerCase(Locale.ROOT);
        int dot=name.lastIndexOf('.');
        return dot>=0&&(EXT.contains(name.substring(dot+1))||name.endsWith(".zip")||DocumentVersionDiff.supported(file));
    }
    private static RawText read(Path path)throws IOException{
        if(Files.size(path)>LIMIT)throw new IOException("Сравнение текста ограничено 512 КиБ");
        byte[] bytes;
        try(var in=Files.newInputStream(path,LinkOption.NOFOLLOW_LINKS)){bytes=in.readNBytes(LIMIT+1);}
        if(bytes.length>LIMIT||RawText.isBinary(bytes))throw new IOException("Файл не является поддерживаемым текстом");
        StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes));
        var text=new RawText(bytes);
        if(text.size()>10000)throw new IOException("Сравнение ограничено 10 000 строк");
        return text;
    }
    static String compare(Path file,Path old,Path next)throws IOException{
        if(file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".zip"))return ArchiveVersionDiff.compare(old,next);
        if(DocumentVersionDiff.supported(file))return DocumentVersionDiff.compare(file,old,next);
        if(!supported(file))throw new IOException("Для этого формата содержательное сравнение пока недоступно");
        RawText a=read(old),b=read(next);
        var edits=new HistogramDiff().diff(RawTextComparator.DEFAULT,a,b);
        if(edits.isEmpty())return "Текст одинаковый";
        var out=new StringBuilder();
        for(Edit e:edits){
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Сравнение отменено");
            out.append("@@ -").append(e.getBeginA()+1).append(",").append(e.getLengthA())
                .append(" +").append(e.getBeginB()+1).append(",").append(e.getLengthB()).append(" @@\n");
            for(int i=e.getBeginA();i<e.getEndA();i++)out.append("- ").append(a.getString(i)).append('\n');
            for(int i=e.getBeginB();i<e.getEndB();i++)out.append("+ ").append(b.getString(i)).append('\n');
        }
        return out.toString();
    }
}
