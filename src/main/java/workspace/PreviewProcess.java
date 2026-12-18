package workspace;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** Local, bounded helper execution. No shell, no remote URLs, no inherited output stream. */
final class PreviewProcess {
    static String run(List<String> command, int timeout, Path cwd) throws IOException {
        return run(command,timeout,cwd,null,0);
    }
    static String run(List<String> command,int timeout,Path cwd,Path monitored,long limit)throws IOException {
        return run(command,timeout,cwd,monitored,limit,null);
    }
    static String run(List<String> command,int timeout,Path cwd,Path monitored,long limit,byte[] input)throws IOException {
        Path log=Files.createTempFile("jw-preview-", ".log"); Process process=null;
        try {
            ProcessBuilder builder=new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(log.toFile());
            if(cwd!=null)builder.directory(cwd.toFile());
            builder.environment().put("LC_ALL","C.UTF-8");
            process=builder.start();
            long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(timeout);
            Process child=process;
            var sender=new java.util.concurrent.FutureTask<Void>(()->{
                try(OutputStream stdin=child.getOutputStream()){if(input!=null)stdin.write(input);}
                return null;
            });
            Thread.ofVirtual().start(sender);
            while(!process.waitFor(100,TimeUnit.MILLISECONDS)) {
                if(System.nanoTime()>deadline || Files.size(log)>2*1024*1024||(monitored!=null&&Files.exists(monitored)&&Files.size(monitored)>limit))throw new IOException("Превышен лимит времени или вывода просмотрщика");
            }
            if(Files.size(log)>2*1024*1024||(monitored!=null&&Files.exists(monitored)&&Files.size(monitored)>limit))throw new IOException("Превышен лимит вывода просмотрщика");
            try{sender.get(Math.max(1,deadline-System.nanoTime()),TimeUnit.NANOSECONDS);}
            catch(java.util.concurrent.TimeoutException e){throw new IOException("Превышен лимит времени ввода просмотрщика",e);}
            catch(java.util.concurrent.ExecutionException e){if(process.exitValue()==0)throw new IOException("Ошибка ввода просмотрщика",e.getCause());}
            String result;
            try(var in=Files.newInputStream(log)){result=new String(in.readNBytes(65536),StandardCharsets.UTF_8);}
            if(process.exitValue()!=0)throw new IOException("Просмотрщик завершился с кодом "+process.exitValue()+": "+result.strip().substring(0,Math.min(500,result.strip().length())));
            return result;
        }catch(InterruptedException e){Thread.currentThread().interrupt();throw new IOException("Просмотр отменён",e);}
        finally {if(process!=null&&process.isAlive()){process.descendants().forEach(ProcessHandle::destroyForcibly);process.destroyForcibly();}Files.deleteIfExists(log);}
    }
    static void removeTree(Path dir)throws IOException {if(Files.exists(dir))try(var paths=Files.walk(dir)){for(Path p:paths.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}}
    static String command(String env,String executable) {String dir=System.getenv(env);if(dir==null||dir.isBlank())return executable;return Path.of(dir,executable+(System.getProperty("os.name").startsWith("Windows")?".exe":"")).toString();}
}
