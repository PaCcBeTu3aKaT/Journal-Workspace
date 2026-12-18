package workspace;
import java.io.IOException;
import java.lang.foreign.*;
import java.lang.invoke.MethodHandle;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.FutureTask;
import static java.lang.foreign.ValueLayout.*;

/** Native Windows Shell property sheet; no transient PowerShell process. */
final class WindowsProperties {
    static boolean supported(){return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");}
    static void open(Path path)throws IOException,InterruptedException{
        if(!supported())throw new IOException("Системные свойства Windows недоступны");
        FutureTask<Void> task=new FutureTask<>(()->{invoke(path);return null;});Thread.ofPlatform().daemon().name("jw-shell-properties").start(task);
        try{task.get();}catch(java.util.concurrent.ExecutionException ex){throw new IOException("Не удалось открыть свойства Windows: "+ex.getCause().getMessage(),ex.getCause());}
    }
    private static MemorySegment wide(Arena a,String s){byte[] b=(s+"\0").getBytes(StandardCharsets.UTF_16LE);MemorySegment m=a.allocate(b.length,2);m.copyFrom(MemorySegment.ofArray(b));return m;}
    private static void invoke(Path path)throws Exception{
        if(ADDRESS.byteSize()!=8)throw new IOException("Требуется 64-разрядная Windows");
        try(Arena arena=Arena.ofConfined()){
            Linker linker=Linker.nativeLinker();var shell=SymbolLookup.libraryLookup("Shell32.dll",arena);var ole=SymbolLookup.libraryLookup("Ole32.dll",arena);var kernel=SymbolLookup.libraryLookup("Kernel32.dll",arena);
            MethodHandle init=linker.downcallHandle(ole.findOrThrow("CoInitializeEx"),FunctionDescriptor.of(JAVA_INT,ADDRESS,JAVA_INT));MethodHandle uninit=linker.downcallHandle(ole.findOrThrow("CoUninitialize"),FunctionDescriptor.ofVoid());MethodHandle run=linker.downcallHandle(shell.findOrThrow("ShellExecuteExW"),FunctionDescriptor.of(JAVA_INT,ADDRESS));MethodHandle lastError=linker.downcallHandle(kernel.findOrThrow("GetLastError"),FunctionDescriptor.of(JAVA_INT));
            int hr=(int)init.invokeExact(MemorySegment.NULL,2|4);if(hr<0)throw new IOException("COM: 0x"+Integer.toHexString(hr));
            try{MemorySegment info=arena.allocate(112,8);info.fill((byte)0);info.set(JAVA_INT,0,112);info.set(JAVA_INT,4,0x0000000C|0x00000100|0x00004000);info.set(ADDRESS,16,wide(arena,"properties"));info.set(ADDRESS,24,wide(arena,path.toAbsolutePath().normalize().toString()));info.set(JAVA_INT,48,1);int result=(int)run.invokeExact(info);if(result==0){int code=(int)lastError.invokeExact();throw new IOException("ShellExecuteExW: "+code);}}finally{uninit.invokeExact();}
        }catch(Throwable ex){if(ex instanceof Exception e)throw e;throw new IOException(ex);}
    }
}
