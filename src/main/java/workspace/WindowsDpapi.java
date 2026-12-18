package workspace;

import java.io.IOException;
import java.lang.foreign.*;
import java.nio.file.Path;
import java.util.Arrays;
import static java.lang.foreign.ValueLayout.*;

/** Win64 DATA_BLOB and CurrentUser DPAPI, no subprocess or plaintext on disk. */
final class WindowsDpapi {
    private static final long LIMIT=1024*1024;
    static boolean supported(){return System.getProperty("os.name","").startsWith("Windows")&&ADDRESS.byteSize()==8;}
    private static SymbolLookup dll(String name,Arena arena){return SymbolLookup.libraryLookup(Path.of(System.getenv().getOrDefault("SystemRoot","C:\\Windows"),"System32",name),arena);}
    static byte[] crypt(byte[] input,boolean protect)throws IOException {
        if(!supported())throw new IOException("DPAPI недоступен на этой платформе");
        if(input.length>LIMIT)throw new IOException("Слишком большой объём данных DPAPI");
        try(Arena arena=Arena.ofConfined()){
            var linker=Linker.nativeLinker();var crypt=dll("crypt32.dll",arena);var kernel=dll("kernel32.dll",arena);
            var fn=linker.downcallHandle(crypt.find(protect?"CryptProtectData":"CryptUnprotectData").orElseThrow(),FunctionDescriptor.of(JAVA_INT,ADDRESS,ADDRESS,ADDRESS,ADDRESS,ADDRESS,JAVA_INT,ADDRESS));
            var free=linker.downcallHandle(kernel.find("LocalFree").orElseThrow(),FunctionDescriptor.of(ADDRESS,ADDRESS));
            var in=arena.allocate(16,8);var out=arena.allocate(16,8);in.fill((byte)0);out.fill((byte)0);
            var data=arena.allocate(Math.max(1,input.length));MemorySegment.copy(MemorySegment.ofArray(input),0,data,0,input.length);in.set(JAVA_INT,0,input.length);in.set(ADDRESS,8,data);
            try {
                int ok=(int)fn.invokeExact(in,MemorySegment.NULL,MemorySegment.NULL,MemorySegment.NULL,MemorySegment.NULL,1,out);
                var ptr=out.get(ADDRESS,8);long size=Integer.toUnsignedLong(out.get(JAVA_INT,0));
                try{if(ok==0||ptr.address()==0||size>LIMIT)throw new IOException("DPAPI: данные недоступны");return ptr.reinterpret(size).toArray(JAVA_BYTE);}
                finally{if(ptr.address()!=0){if(size<=LIMIT)ptr.reinterpret(size).fill((byte)0);MemorySegment ignored=(MemorySegment)free.invokeExact(ptr);}}
            }finally{data.fill((byte)0);}
        }catch(IOException e){throw e;}catch(Throwable e){throw new IOException("Не удалось вызвать DPAPI",e);}
    }
}
