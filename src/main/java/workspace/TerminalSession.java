package workspace;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

/** Owns exactly one PTY and its reader/writer, never blocks the JavaFX thread. */
final class TerminalSession implements AutoCloseable {
    record Snapshot(List<TerminalBuffer.Cell[]> rows,int screenStart,int cursorX,int cursorY,boolean cursor,boolean done,String error,long revision){}
    static final int COLS=100,ROWS=24;
    private final TerminalBuffer buffer=new TerminalBuffer(COLS,ROWS);
    private final BlockingQueue<String> pending=new ArrayBlockingQueue<>(128);
    private final AtomicLong revision=new AtomicLong();
    private final java.util.concurrent.atomic.AtomicBoolean submitted=new java.util.concurrent.atomic.AtomicBoolean();
    private volatile boolean closing,done;private volatile String error="";private volatile TerminalTransport transport;
    private final Thread shutdownHook;
    private final boolean compatibility;
    TerminalSession(List<String> cmd,Path cwd){this(cmd,cwd,false);}
    TerminalSession(List<String> cmd,Path cwd,boolean compatibility){
        this.compatibility=compatibility;
        shutdownHook=Thread.ofPlatform().name("jw-pty-shutdown").unstarted(()->{closing=true;pending.clear();
            // A shutdown may race with native process creation. Give the owner a bounded handoff.
            long until=System.nanoTime()+TimeUnit.SECONDS.toNanos(2);
            while(!done&&transport==null&&System.nanoTime()<until){try{Thread.sleep(20);}catch(InterruptedException e){Thread.currentThread().interrupt();break;}}
            TerminalTransport t=transport;if(t!=null)t.stop();
        });
        Runtime.getRuntime().addShutdownHook(shutdownHook);
        Thread.ofPlatform().daemon().name("jw-pty-session").start(()->run(List.copyOf(cmd),cwd));
    }
    private volatile boolean lineMode;
    boolean lineMode(){return lineMode;}
    private record Exit(int code,boolean lineMode,long elapsedNanos){}
    static boolean retryStartup(boolean windows,boolean standardShell,boolean compatibility,boolean usedLines,
                                boolean closing,boolean submitted,long elapsedNanos){
        return windows&&standardShell&&!compatibility&&!usedLines&&!closing&&!submitted
            &&elapsedNanos<TimeUnit.SECONDS.toNanos(3);
    }
    private Exit runAttempt(List<String> cmd,Path cwd,boolean lines)throws Exception{
        long start=System.nanoTime();
        try(TerminalTransport t=lines?TerminalTransport.pipes(cmd,cwd):TerminalTransport.open(cmd,cwd,COLS,ROWS)){
            transport=t;lineMode=t.lineMode();if(closing)t.stop();
            if(lineMode)echo("[Построчный ввод команд]\r\n");
            var ended=new java.util.concurrent.atomic.AtomicBoolean();
            Thread reader=Thread.ofPlatform().daemon().name("jw-pty-reader").start(()->read(t,ended));
            Thread writer=Thread.ofPlatform().daemon().name("jw-pty-writer").start(()->write(t,ended));
            int code;long elapsed;
            try{code=t.waitFor();elapsed=System.nanoTime()-start;}
            finally{ended.set(true);writer.interrupt();t.finish();}
            reader.join(3000);if(reader.isAlive())reader.interrupt();
            writer.join(500);
            return new Exit(code,t.lineMode(),elapsed);
        }finally{transport=null;}
    }
    private void run(List<String> cmd,Path cwd){
        try{
            Exit exit=runAttempt(cmd,cwd,compatibility);
            if(retryStartup(TerminalTransport.windows(),TerminalTransport.windowsShell(cmd),compatibility,
                    exit.lineMode(),closing,submitted.get(),exit.elapsedNanos())){
                error="";
                echo("\r\n[ConPTY завершился при запуске. Повтор в построчном режиме]\r\n");
                exit=runAttempt(cmd,cwd,true);
            }
            echo("\r\n\u001b[0m[exit "+exit.code()+"]\r\n");
        }catch(LinkageError e){if(!closing)fail(new IOException(e));}catch(Exception e){if(!closing)fail(e);}
        finally{closing=true;done=true;pending.clear();transport=null;revision.incrementAndGet();try{Runtime.getRuntime().removeShutdownHook(shutdownHook);}catch(IllegalStateException ignored){}}
    }
    private void read(TerminalTransport t,java.util.concurrent.atomic.AtomicBoolean ended){
        try(var r=new InputStreamReader(t.input(),StandardCharsets.UTF_8)){
            char[] chars=new char[4096];int n;String tail="";boolean previousCR=false;
            while((n=r.read(chars))!=-1){
                if(n==0)continue;String text=tail+new String(chars,0,n);tail="";
                if(Character.isHighSurrogate(text.charAt(text.length()-1))){tail=text.substring(text.length()-1);text=text.substring(0,text.length()-1);}
                if(t.lineMode()){StringBuilder normalized=new StringBuilder();for(int i=0;i<text.length();i++){char c=text.charAt(i);if(c=='\n'&&!previousCR)normalized.append('\r');normalized.append(c);previousCR=c=='\r';}text=normalized.toString();}
                synchronized(buffer){buffer.accept(text);if(buffer.takeBell())NotificationSounds.fire(NotificationSounds.Event.TERMINAL_BELL);revision.incrementAndGet();}
            }
        }catch(IOException e){if(!closing&&!ended.get())fail(e);}
    }
    private void echo(String value){
        synchronized(buffer){buffer.accept(value);revision.incrementAndGet();}
    }
    private void lines(OutputStream out)throws IOException,InterruptedException{
        StringBuilder input=new StringBuilder();
        boolean cr=false;
        while(!closing){
            String keys=pending.take();
            if(keys.startsWith("\033"))continue;
            for(int i=0;i<keys.length();){
                int c=keys.codePointAt(i);i+=Character.charCount(c);
                if(c=='\n'&&cr){cr=false;continue;}
                cr=c=='\r';
                if(cr||c=='\n'){
                    echo("\r\n");
                    out.write((input+(TerminalTransport.windows()?"\r\n":"\n")).getBytes(StandardCharsets.UTF_8));out.flush();input.setLength(0);
                }else if(c==8||c==127){
                    if(!input.isEmpty()){input.setLength(input.offsetByCodePoints(input.length(),-1));echo("\b \b");}
                }else if(c==3){input.setLength(0);echo("^C\r\n");}
                else if(c>=32&&input.length()<32768){input.appendCodePoint(c);echo(Character.toString(c));}
            }
        }
    }
    private void write(TerminalTransport t,java.util.concurrent.atomic.AtomicBoolean ended){try{OutputStream out=t.output();if(t.lineMode()){lines(out);return;}while(!closing&&!ended.get()){String item=pending.poll(200,TimeUnit.MILLISECONDS);if(item!=null){out.write(item.getBytes(StandardCharsets.UTF_8));out.flush();}}}catch(InterruptedException ignored){}catch(IOException e){if(!closing&&!ended.get()){fail(e);t.stop();}}}
    private void fail(Exception e){error=Objects.toString(e.getMessage(),e.getClass().getSimpleName());revision.incrementAndGet();}
    boolean send(String text){if(closing||done||text.length()>16384)return false;submitted.set(true);return pending.offer(text);}
    long revision(){return revision.get();}
    Snapshot snapshot(int scrollBack){synchronized(buffer){List<TerminalBuffer.Cell[]> all=buffer.lines();int screenStart=all.size()-ROWS;int start=Math.max(0,screenStart-scrollBack);List<TerminalBuffer.Cell[]> copy=all.subList(start,start+ROWS).stream().map(TerminalBuffer.Cell[]::clone).toList();return new Snapshot(copy,screenStart,buffer.x(),buffer.y(),buffer.cursor()&&scrollBack==0,done,error,revision.get());}}
    String text(){synchronized(buffer){return buffer.text();}}
    @Override public void close(){closing=true;pending.clear();TerminalTransport t=transport;if(t!=null)Thread.ofPlatform().daemon().start(t::stop);}
}
