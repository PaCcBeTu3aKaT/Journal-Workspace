package workspace;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** Transactional ZIP mutation. Never modifies the original until the replacement is verified. */
final class ArchiveEditing {
    private static final long LIMIT=512L*1024*1024;
    record Input(Path path,String name){}
    static void rewrite(Path archive,Map<String,String> renamed,Set<String> removed,List<Input> additions)throws IOException {rewrite(archive,renamed,removed,additions,null);}
    static void rewrite(Path archive,Map<String,String> renamed,Set<String> removed,List<Input> additions,String expected)throws IOException {
        if(Files.isSymbolicLink(archive)||!Files.isRegularFile(archive,LinkOption.NOFOLLOW_LINKS)||Files.size(archive)>LIMIT)throw new IOException("Архив недоступен");
        String fingerprint=Disk.hash(archive);if(expected!=null&&!expected.equals(fingerprint))throw new IOException("Архив изменился вне PW");Path temp=Files.createTempFile(archive.getParent(),".pw-archive-",".part");
        Set<String> names=new HashSet<>();long[] bytes={0};
        try {
            try(ZipFile original=new ZipFile(archive.toFile());ZipOutputStream out=new ZipOutputStream(Files.newOutputStream(temp))) {
                var entries=original.entries();while(entries.hasMoreElements()) {ZipEntry e=entries.nextElement();String name=e.getName();ArchivePreview.validate(name);if(matches(removed,name))continue;String mapped=name;for(var r:renamed.entrySet())if(name.equals(r.getKey())||r.getKey().endsWith("/")&&name.startsWith(r.getKey())){mapped=r.getValue()+name.substring(r.getKey().length());break;}
                    try(InputStream in=original.getInputStream(e)){write(out,mapped,e.isDirectory(),in,names,bytes);}
                }
                for(Input a:additions) {if(a.path()==null){write(out,a.name(),true,InputStream.nullInputStream(),names,bytes);continue;}Path base=a.path().toAbsolutePath().normalize();if(Files.isSymbolicLink(base)||base.equals(archive)||Files.isSameFile(base,archive))throw new IOException("Небезопасный источник");if(Files.isDirectory(base,LinkOption.NOFOLLOW_LINKS)){try(var paths=Files.walk(base)){for(Path child:paths.toList()){if(Files.isSymbolicLink(child)||!Files.isDirectory(child,LinkOption.NOFOLLOW_LINKS)&&!Files.isRegularFile(child,LinkOption.NOFOLLOW_LINKS))throw new IOException("Небезопасный источник");String rel=base.relativize(child).toString().replace('\\','/');String name=a.name().replaceFirst("/$","")+(rel.isEmpty()?"":"/"+rel);boolean dir=Files.isDirectory(child);if(Files.isSameFile(child,archive)||Files.isSameFile(child,temp))throw new IOException("Архив нельзя добавить в себя");try(InputStream in=dir?InputStream.nullInputStream():Files.newInputStream(child)){write(out,name+(dir?"/":""),dir,in,names,bytes);}}}}else {try(InputStream in=Files.newInputStream(base)){write(out,a.name(),false,in,names,bytes);}}}
            }
            // Validate CRC of the complete replacement within the same expansion budget.
            long verified=0;var tree=new ArchivePaths();try(ZipInputStream in=new ZipInputStream(Files.newInputStream(temp))){byte[] buffer=new byte[65536];for(ZipEntry entry;(entry=in.getNextEntry())!=null;){tree.add(entry.getName(),entry.isDirectory());int n;while((n=in.read(buffer))!=-1){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Отмена");if((verified+=n)>LIMIT)throw new IOException("Лимит ZIP");}}}
            if(!fingerprint.equals(Disk.hash(archive)))throw new IOException("Архив изменился вне PW");
            // If atomic replacement is unsupported, leave original untouched rather than risking loss.
            Files.move(temp,archive,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        }finally{Files.deleteIfExists(temp);}
    }
    private static boolean matches(Set<String> selected,String name){return selected.stream().anyMatch(x->name.equals(x)||x.endsWith("/")&&name.startsWith(x));}
    private static void write(ZipOutputStream out,String name,boolean folder,InputStream in,Set<String> names,long[] total)throws IOException{
        ArchivePreview.validate(name);String key=name.replaceFirst("/$","").toLowerCase(Locale.ROOT);if(!names.add(key)||names.size()>10000)throw new IOException("Повтор или лимит записей: "+name);out.putNextEntry(new ZipEntry(name));if(!folder){byte[] buffer=new byte[65536];int n;while((n=in.read(buffer))!=-1){if(Thread.currentThread().isInterrupted())throw new IOException("Отмена");if((total[0]+=n)>LIMIT)throw new IOException("Лимит ZIP 512 МиБ");out.write(buffer,0,n);}}out.closeEntry();
    }
}
