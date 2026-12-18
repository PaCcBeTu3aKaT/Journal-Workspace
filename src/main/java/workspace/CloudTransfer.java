package workspace;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Explicit copy between two cloud providers. No source deletion and no implicit overwrite. */
final class CloudTransfer {
    private static final long LIMIT=512L*1024*1024;
    private static Optional<FileProvider.Entry> exact(FileProvider provider,String parent,String name)throws IOException{
        if(provider instanceof CloudDrive drive)return drive.find(parent,name);
        var matches=CloudDrive.collectPages(cursor->provider.list(parent,cursor,false)).stream().filter(e->name.equals(e.name())).toList();
        if(matches.size()>1)throw new IOException("Несколько объектов с одинаковым именем");
        return matches.stream().findFirst();
    }
    static void copy(FileProvider source,FileProvider.Entry entry,FileProvider target,String parent)throws IOException{
        if(source==target||entry.folder()||entry.protectedEntry()||entry.size()<0||entry.size()>LIMIT||
            Objects.toString(entry.mime(),"").startsWith("application/vnd.google-apps."))
            throw new IOException("Выберите обычный файл до 512 МиБ для другого диска");
        String name=entry.name();CloudDrive.validateName(name);
        if(exact(target,parent,name).isPresent())throw new IOException("Файл с таким именем уже существует на другом диске");
        Path dir=Files.createTempDirectory("orbita-cloud-copy-");
        try{
            Path payload=dir.resolve("payload"),check=dir.resolve("verified");
            source.download(entry,payload);
            if(!Files.isRegularFile(payload,LinkOption.NOFOLLOW_LINKS)||Files.size(payload)!=entry.size())throw new IOException("Исходная копия не подтверждена");
            String hash=Disk.hash(payload);
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Копирование отменено");
            if(exact(target,parent,name).isPresent())throw new IOException("Файл с таким именем появился на другом диске");
            target.upload(payload,parent,name);
            var copy=exact(target,parent,name).orElseThrow(()->new IOException("Копия не найдена. Проверьте другой диск; исходник сохранён"));
            if(copy.folder()||copy.protectedEntry()||copy.size()!=entry.size())throw new IOException("Размер копии не подтверждён; исходник сохранён");
            target.download(copy,check);
            if(!Files.isRegularFile(check,LinkOption.NOFOLLOW_LINKS)||Files.size(check)!=entry.size()||!hash.equals(Disk.hash(check)))throw new IOException("Контрольная сумма копии не подтверждена; исходник сохранён");
        }finally{PreviewProcess.removeTree(dir);}
    }
}
