package workspace;

import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.zip.*;

/** Read-only ZIP comparison by names, actual uncompressed sizes and SHA-256. No extraction. */
final class ArchiveVersionDiff {
    private static final long LIMIT=256L*1024*1024;
    private static final int COUNT=10000;
    private record Entry(boolean directory,long size,String hash){}
    private static Map<String,Entry> read(Path file)throws IOException{
        var result=new TreeMap<String,Entry>();long total=0;
        try(ZipFile zip=new ZipFile(file.toFile())){
            if(zip.size()>COUNT)throw new IOException("Сравнение ограничено 10 000 записями ZIP");
            var entries=zip.entries();
            while(entries.hasMoreElements()){
                var e=entries.nextElement();
                if(e.getName().length()>1024||e.getName().chars().anyMatch(Character::isISOControl))throw new IOException("Недопустимое имя ZIP");
                if(result.containsKey(e.getName()))throw new IOException("Повтор записи ZIP");
                if(e.isDirectory()){result.put(e.getName(),new Entry(true,0,""));continue;}
                if(e.getSize()<0||e.getSize()>LIMIT-total)throw new IOException("Сравнение ограничено 256 МиБ распакованных данных");
                MessageDigest digest;
                try{digest=MessageDigest.getInstance("SHA-256");}catch(NoSuchAlgorithmException ex){throw new IOException(ex);}
                long size=0;byte[] b=new byte[65536];int n;
                try(var in=zip.getInputStream(e)){while((n=in.read(b))!=-1){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Сравнение отменено");size+=n;if(size>e.getSize()||size>LIMIT-total)throw new IOException("Лимит ZIP");digest.update(b,0,n);}}
                if(size!=e.getSize())throw new IOException("Размер записи ZIP не совпадает");
                total+=size;result.put(e.getName(),new Entry(false,size,HexFormat.of().formatHex(digest.digest())));
            }
        }
        return result;
    }
    static String compare(Path old,Path next)throws IOException{
        var a=read(old);var b=read(next);var names=new TreeSet<>(a.keySet());names.addAll(b.keySet());
        var out=new StringBuilder("Сравнение состава ZIP (имена, размер, SHA-256)\n");
        int count=0;
        for(String name:names){
            Entry before=a.get(name),after=b.get(name);
            if(Objects.equals(before,after))continue;
            count++;
            if(before==null)out.append("+ ").append(name).append(" (").append(after.size()).append(" Б)\n");
            else if(after==null)out.append("- ").append(name).append(" (").append(before.size()).append(" Б)\n");
            else out.append("~ ").append(name).append(" (").append(before.size()).append(" -> ").append(after.size()).append(" Б)\n");
            if(out.length()>1024*1024)throw new IOException("Отчёт сравнения больше 1 МиБ");
        }
        if(count==0)out.append("Состав и содержимое одинаковы");
        return out.toString();
    }
}
