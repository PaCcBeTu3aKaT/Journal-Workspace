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
            try{return WindowsPty.open(windowsCommand(cmd,System.getenv("SystemRoot"),false),dir,cols,rows);}
            catch(IOException|LinkageError|RuntimeException failure){
                if(!windowsShell(cmd))throw failure;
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
        if(windows())cmd=windowsCommand(cmd,System.getenv("SystemRoot"),true);
        return start(new ProcessBuilder(cmd).directory(dir.toFile()).redirectErrorStream(true),true);
    }
    static String executableName(List<String> command){
        String executable=command.getFirst().replace('\\','/');
        return executable.substring(executable.lastIndexOf('/')+1).toLowerCase(Locale.ROOT);
    }
    static boolean windowsShell(List<String> command){return Set.of("powershell.exe","pwsh.exe","cmd.exe").contains(executableName(command));}
    /** Resolve stock Windows shells for both backends. Explicit tool paths stay untouched. */
    static List<String> windowsCommand(List<String> command,String systemRoot,boolean lineMode){
        if(!windowsShell(command))return List.copyOf(command);
        String kind=executableName(command),exe=command.getFirst();
        if(exe.equalsIgnoreCase(kind)&&systemRoot!=null&&!systemRoot.isBlank()&&!kind.equals("pwsh.exe")){
            String root=systemRoot;while(root.endsWith("/")||root.endsWith("\\"))root=root.substring(0,root.length()-1);String system=root+"\\System32\\";
            exe=system+(kind.equals("cmd.exe")?"cmd.exe":"WindowsPowerShell\\v1.0\\powershell.exe");
        }
        if(kind.equals("cmd.exe")&&command.contains("chcp 65001"))
            return List.of(exe,"/D","/Q","/K","chcp 65001");
        if(lineMode&&(kind.equals("powershell.exe")||kind.equals("pwsh.exe"))&&command.contains("-NoExit")){
            // Keep one PowerShell process and its variables/location for the entire terminal.
            // -Command - otherwise inherits OEM input encoding and can unexpectedly exit.
            String script="[Console]::InputEncoding = [System.Text.UTF8Encoding]::new($false); "
                +"[Console]::OutputEncoding = [System.Text.UTF8Encoding]::new($false); "
                +"$OutputEncoding = [Console]::OutputEncoding; "
                +"while ($null -ne ($orbitaLine = [Console]::ReadLine())) { "
                +"try { if ($orbitaLine.Trim().Length -gt 0) { Invoke-Expression $orbitaLine | Out-Default } } "
                +"catch { $_ | Out-Default } }";
            return List.of(exe,"-NoLogo","-NoProfile","-NonInteractive","-EncodedCommand",
                Base64.getEncoder().encodeToString(script.getBytes(java.nio.charset.StandardCharsets.UTF_16LE)));
        }
        var result=new ArrayList<>(command);result.set(0,exe);return List.copyOf(result);
    }
    private static TerminalTransport start(ProcessBuilder b)throws IOException{return start(b,false);}
    private static TerminalTransport start(ProcessBuilder b,boolean lines)throws IOException{
        Process p=b.start();
        return new TerminalTransport(){public boolean lineMode(){return lines;}public InputStream input(){return p.getInputStream();}public OutputStream output(){return p.getOutputStream();}public int waitFor()throws InterruptedException{return p.waitFor();}public void stop(){p.descendants().forEach(ProcessHandle::destroyForcibly);p.destroyForcibly();}public void close()throws IOException{if(p.isAlive())stop();p.getOutputStream().close();p.getInputStream().close();}};
    }
    static String quote(String s){return "'"+s.replace("'","'\\''")+"'";}
}
