package workspace;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** System pseudo terminal transport. Ordinary program execution remains an independent pipe console. */
interface TerminalTransport extends AutoCloseable {
    InputStream input(); OutputStream output(); int waitFor() throws Exception; void stop();
    default void finish() throws Exception {} // release the PTY after the child exits, while reader is alive
    @Override void close() throws Exception;
    static boolean windows(){return System.getProperty("os.name","").toLowerCase(Locale.ROOT).startsWith("win");}
    static TerminalTransport open(List<String> cmd,Path dir,int cols,int rows)throws Exception{
        if(windows()){
            try{return WindowsPty.open(cmd,dir,cols,rows);}
            catch(IOException|LinkageError|RuntimeException failure){
                String exe=Path.of(cmd.getFirst()).getFileName().toString().toLowerCase(Locale.ROOT);
                if(!Set.of("powershell.exe","cmd.exe").contains(exe))throw failure;
                try{return pipes(cmd,dir);}
                catch(IOException ex){ex.addSuppressed(failure);throw ex;}
            }
        }
        if(!System.getProperty("os.name","").toLowerCase(Locale.ROOT).contains("linux"))throw new IOException("PTY is not supported on this OS");
        Path script=Path.of("/usr/bin/script");if(!Files.isExecutable(script))throw new IOException("util-linux script is not installed");
        List<String> quoted=cmd.stream().map(TerminalTransport::quote).toList();String command="stty rows "+rows+" cols "+cols+"; exec "+String.join(" ",quoted);
        ProcessBuilder b=new ProcessBuilder(script.toString(),"-qefc",command,"/dev/null").directory(dir.toFile()).redirectErrorStream(true);b.environment().put("TERM","xterm-256color");b.environment().put("COLORTERM","truecolor");b.environment().put("SHELL","/bin/sh");return start(b);
    }
    default boolean lineMode(){return false;}
    static TerminalTransport pipes(List<String> cmd,Path dir)throws IOException{
        if(windows()&&System.getenv("SystemRoot")!=null){
            Path system=Path.of(System.getenv("SystemRoot"),"System32");
            if(cmd.getFirst().equalsIgnoreCase("cmd.exe")&&cmd.contains("chcp 65001"))
                cmd=List.of(system.resolve("cmd.exe").toString(),"/D","/Q","/K","chcp 65001");
            if(cmd.getFirst().equalsIgnoreCase("powershell.exe")&&cmd.contains("-NoExit")&&cmd.getLast().startsWith("[Console]::OutputEncoding"))
                cmd=List.of(system.resolve("WindowsPowerShell/v1.0/powershell.exe").toString(),"-NoLogo","-NoProfile","-NonInteractive","-Command","-");
        }
        return start(new ProcessBuilder(cmd).directory(dir.toFile()).redirectErrorStream(true),true);
    }
    private static TerminalTransport start(ProcessBuilder b)throws IOException{return start(b,false);}
    private static TerminalTransport start(ProcessBuilder b,boolean lines)throws IOException{
        Process p=b.start();
        return new TerminalTransport(){public boolean lineMode(){return lines;}public InputStream input(){return p.getInputStream();}public OutputStream output(){return p.getOutputStream();}public int waitFor()throws InterruptedException{return p.waitFor();}public void stop(){p.descendants().forEach(ProcessHandle::destroyForcibly);p.destroyForcibly();}public void close()throws IOException{if(p.isAlive())stop();p.getOutputStream().close();p.getInputStream().close();}};
    }
    static String quote(String s){return "'"+s.replace("'","'\\''")+"'";}
}
