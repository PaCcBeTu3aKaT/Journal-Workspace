package workspace;

import java.io.IOException;
import java.lang.foreign.*;
import java.nio.file.Path;
import static java.lang.foreign.ValueLayout.*;

/** Windows Shell integration. No deletion of $Recycle.Bin paths by the application. */
final class WindowsRecycleBin {
    record Info(long bytes,long items) {}
    private WindowsRecycleBin() {}
    static boolean supported(){return System.getProperty("os.name", "").startsWith("Windows")&&ADDRESS.byteSize()==8;}
    private static void requireWindows()throws IOException{if(!supported())throw new IOException("Корзина Windows недоступна на этой платформе");}
    private static SymbolLookup shell(Arena arena){return SymbolLookup.libraryLookup(Path.of(System.getenv().getOrDefault("SystemRoot","C:\\Windows"),"System32","shell32.dll"),arena);}
    static Info query()throws IOException {
        requireWindows();
        try(Arena arena=Arena.ofConfined()){
            var call=Linker.nativeLinker().downcallHandle(shell(arena).find("SHQueryRecycleBinW").orElseThrow(),FunctionDescriptor.of(JAVA_INT,ADDRESS,ADDRESS));
            // Win64 ABI: DWORD, four bytes of padding, two signed 64-bit integers.
            var info=arena.allocate(24,8);info.fill((byte)0);info.set(JAVA_INT,0,24);
            check((int)call.invokeExact(MemorySegment.NULL,info));
            long bytes=info.get(JAVA_LONG,8),items=info.get(JAVA_LONG,16);if(bytes<0||items<0)throw new IOException("Некорректный ответ Windows Shell");return new Info(bytes,items);
        }catch(IOException e){throw e;}catch(Throwable e){throw new IOException("Не удалось получить сведения о корзине Windows",e);}
    }
    static void empty(Info confirmed)throws IOException {
        requireWindows();if(confirmed.items()==0)return;
        if(!query().equals(confirmed))throw new IOException("Содержимое корзины изменилось. Повторите проверку перед очисткой.");
        try(Arena arena=Arena.ofConfined()){
            var call=Linker.nativeLinker().downcallHandle(shell(arena).find("SHEmptyRecycleBinW").orElseThrow(),FunctionDescriptor.of(JAVA_INT,ADDRESS,ADDRESS,JAVA_INT));
            // Keep the native confirmation as a second safeguard. Suppress only the sound.
            check((int)call.invokeExact(MemorySegment.NULL,MemorySegment.NULL,4));
        }catch(IOException e){throw e;}catch(Throwable e){throw new IOException("Не удалось очистить корзину Windows",e);}
    }
    static void open()throws IOException{requireWindows();new ProcessBuilder(Path.of(System.getenv().getOrDefault("SystemRoot","C:\\Windows"),"explorer.exe").toString(),"shell:RecycleBinFolder").start();}
    private static void check(int result)throws IOException{if(result!=0)throw new IOException("Windows Shell: HRESULT 0x"+Integer.toHexString(result));}
}
