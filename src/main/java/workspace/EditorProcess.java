package workspace;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;

/** One local child process; bounded output and ordered input, with startup cancellation. */
final class EditorProcess {
    private static final int LIMIT=100_000;
    private final StringBuilder output=new StringBuilder();
    private final ArrayBlockingQueue<String> input=new ArrayBlockingQueue<>(128);
    private volatile Process process;private volatile Path temporary;
    private volatile boolean cancelled,done; private volatile Integer compileExit,runExit;private volatile boolean failed;private boolean compiling;
    Integer compileExit(){return compileExit;} Integer runExit(){return runExit;} boolean cancelled(){return cancelled;} boolean failed(){return failed;} boolean compiling(){return compiling;}
    synchronized void append(String s){output.append(s);if(output.length()>LIMIT)output.delete(0,output.length()-LIMIT);}
    synchronized String drain(){String s=output.toString();output.setLength(0);return s;}
    boolean done(){return done;}
    void start(List<String> cmd,Path dir){start(cmd,dir,()->{});}
    @FunctionalInterface interface Check{void run()throws IOException;}
    void start(List<String> cmd,Path dir,Check check){
        // Keep JVM alive only during the start/stop handoff, so exiting the window cannot orphan a just-started child.
        Thread.ofPlatform().name("jw-editor-launch").daemon(false).start(()->{
            try{
                if(cancelled){done=true;return;}check.run();if(cancelled){done=true;return;}
                ProcessBuilder builder=new ProcessBuilder(cmd).directory(dir.toFile()).redirectErrorStream(true);
                builder.environment().put("PYTHONIOENCODING","utf-8");Process p=builder.start();process=p;
                if(cancelled)kill(p);
                Thread.ofVirtual().start(()->read(p));Thread.ofVirtual().start(()->write(p));
            }catch(Exception e){append("\nОшибка запуска: "+e.getMessage()+"\n");failed=true;done=true;}
        });
    }
    void startCompiled(List<String> compiler,Path source,Check check){compiling=true;
        Thread.ofPlatform().name("jw-compiler-launch").daemon(false).start(()->{
            try{if(cancelled){done=true;return;}check.run();if(cancelled){done=true;return;}temporary=Files.createTempDirectory("jw-native-");Path bin=temporary.resolve(System.getProperty("os.name").toLowerCase(java.util.Locale.ROOT).startsWith("win")?"program.exe":"program");List<String> cmd=new ArrayList<>(compiler);cmd.add(source.toString());cmd.add("-o");cmd.add(bin.toString());append("$ "+String.join(" ",cmd)+"\n");Process compilerProcess=new ProcessBuilder(cmd).directory(source.getParent().toFile()).redirectErrorStream(true).start();process=compilerProcess;if(cancelled)kill(compilerProcess);try(var r=new InputStreamReader(compilerProcess.getInputStream(),StandardCharsets.UTF_8)){char[] buf=new char[4096];int n;while((n=r.read(buf))!=-1)if(n>0)append(new String(buf,0,n));}int exit=compilerProcess.waitFor();compileExit=exit;if(exit!=0||cancelled){append("\nКомпиляция завершена: "+exit+"\n");done=true;cleanup();return;}check.run();if(cancelled){done=true;cleanup();return;}append("\nЗапуск программы…\n");Process child=new ProcessBuilder(bin.toString()).directory(source.getParent().toFile()).redirectErrorStream(true).start();process=child;if(cancelled)kill(child);Thread.ofVirtual().start(()->read(child));Thread.ofVirtual().start(()->write(child));}
            catch(Exception e){append("\nОшибка компиляции или запуска: "+e.getMessage()+"\n");failed=true;done=true;cleanup();}
        });
    }
    private void cleanup(){Path dir=temporary;if(dir==null)return;try(var stream=Files.walk(dir)){for(Path p:stream.sorted(java.util.Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}catch(IOException ignored){}}
    private void read(Process p){
        try(var r=new InputStreamReader(p.getInputStream(),StandardCharsets.UTF_8)){char[] buf=new char[4096];int n;while((n=r.read(buf))!=-1)if(n>0)append(new String(buf,0,n));runExit=p.waitFor();append("\nКод завершения: "+runExit+"\n");}
        catch(Exception e){if(!cancelled){failed=true;append("\nОшибка выполнения: "+e.getMessage()+"\n");}kill(p);}finally{done=true;input.clear();cleanup();}
    }
    private void write(Process p){try{while(!cancelled&&!done&&p.isAlive()){String line=input.poll(200,TimeUnit.MILLISECONDS);if(line!=null){p.getOutputStream().write((line+"\n").getBytes(StandardCharsets.UTF_8));p.getOutputStream().flush();}}}
        catch(Exception e){if(!cancelled&&p.isAlive())append("\nОшибка ввода: "+e.getMessage()+"\n");}}
    void send(String line){if(cancelled||done)return;if(line.length()>16_384||!input.offer(line))append("\nВвод слишком длинный или очередь ввода заполнена.\n");}
    void stop(){cancelled=true;input.clear();Process p=process;if(p!=null)kill(p);}
    private static void kill(Process p){try{p.descendants().forEach(ProcessHandle::destroyForcibly);}finally{p.destroyForcibly();}}
}
