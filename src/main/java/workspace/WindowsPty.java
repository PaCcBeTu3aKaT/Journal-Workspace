package workspace;

import java.io.*;
import java.lang.foreign.*;
import java.lang.invoke.MethodHandle;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import static java.lang.foreign.ValueLayout.*;

/** Windows x64 ConPTY backend. All blocking I/O is performed outside the FX thread. */
final class WindowsPty implements TerminalTransport {
    private static final class API {
        static final Linker LINK=Linker.nativeLinker();static final SymbolLookup K=SymbolLookup.libraryLookup("Kernel32.dll",Arena.global());
        static MethodHandle fn(String name,MemoryLayout ret,MemoryLayout... args){return LINK.downcallHandle(K.findOrThrow(name),ret==null?FunctionDescriptor.ofVoid(args):FunctionDescriptor.of(ret,args));}
        static final MethodHandle PIPE=fn("CreatePipe",JAVA_INT,ADDRESS,ADDRESS,ADDRESS,JAVA_INT), CLOSE=fn("CloseHandle",JAVA_INT,ADDRESS), LAST=fn("GetLastError",JAVA_INT), CREATE=fn("CreatePseudoConsole",JAVA_INT,JAVA_INT,ADDRESS,ADDRESS,JAVA_INT,ADDRESS), PCLOSE=fn("ClosePseudoConsole",null,ADDRESS), INIT=fn("InitializeProcThreadAttributeList",JAVA_INT,ADDRESS,JAVA_INT,JAVA_INT,ADDRESS), UPDATE=fn("UpdateProcThreadAttribute",JAVA_INT,ADDRESS,JAVA_INT,JAVA_LONG,ADDRESS,JAVA_LONG,ADDRESS,ADDRESS), DELETE=fn("DeleteProcThreadAttributeList",null,ADDRESS), START=fn("CreateProcessW",JAVA_INT,ADDRESS,ADDRESS,ADDRESS,ADDRESS,JAVA_INT,JAVA_INT,ADDRESS,ADDRESS,ADDRESS,ADDRESS), READ=fn("ReadFile",JAVA_INT,ADDRESS,ADDRESS,JAVA_INT,ADDRESS,ADDRESS), WRITE=fn("WriteFile",JAVA_INT,ADDRESS,ADDRESS,JAVA_INT,ADDRESS,ADDRESS), WAIT=fn("WaitForSingleObject",JAVA_INT,ADDRESS,JAVA_INT), EXIT=fn("GetExitCodeProcess",JAVA_INT,ADDRESS,ADDRESS), KILL=fn("TerminateProcess",JAVA_INT,ADDRESS,JAVA_INT);
    }
    private static final MemorySegment NIL=MemorySegment.NULL;
    private final MemorySegment input,output,process,console;private final AtomicBoolean finished=new AtomicBoolean(),closed=new AtomicBoolean(),stopping=new AtomicBoolean();
    private WindowsPty(MemorySegment input,MemorySegment output,MemorySegment process,MemorySegment console){this.input=MemorySegment.ofAddress(input.address());this.output=MemorySegment.ofAddress(output.address());this.process=MemorySegment.ofAddress(process.address());this.console=MemorySegment.ofAddress(console.address());}
    static WindowsPty open(List<String> cmd,Path cwd,int cols,int rows)throws IOException{
        if(ADDRESS.byteSize()!=8||!TerminalTransport.windows())throw new IOException("ConPTY requires 64-bit Windows 10/11");
        MemorySegment readIn=NIL,writeIn=NIL,readOut=NIL,writeOut=NIL,pc=NIL,process=NIL,thread=NIL;boolean success=false;
        try(Arena a=Arena.ofConfined()){
            var r=a.allocate(ADDRESS);var w=a.allocate(ADDRESS);check((int)API.PIPE.invokeExact(r,w,NIL,0),"CreatePipe input");readIn=r.get(ADDRESS,0);writeIn=w.get(ADDRESS,0);
            check((int)API.PIPE.invokeExact(r,w,NIL,0),"CreatePipe output");readOut=r.get(ADDRESS,0);writeOut=w.get(ADDRESS,0);
            var h=a.allocate(ADDRESS);int hr=(int)API.CREATE.invokeExact((rows<<16)|cols,readIn,writeOut,0,h);if(hr<0)throw new IOException("CreatePseudoConsole HRESULT 0x"+Integer.toHexString(hr));pc=h.get(ADDRESS,0);closeHandle(readIn);readIn=NIL;closeHandle(writeOut);writeOut=NIL;
            var bytes=a.allocate(JAVA_LONG);int ignored=(int)API.INIT.invokeExact(NIL,1,0,bytes);long size=bytes.get(JAVA_LONG,0);if(size<1||size>1_048_576)throw new IOException("Invalid attribute list size");var attributes=a.allocate(size,8);check((int)API.INIT.invokeExact(attributes,1,0,bytes),"InitializeProcThreadAttributeList");
            try{check((int)API.UPDATE.invokeExact(attributes,0,0x00020016L,pc,8L,NIL,NIL),"UpdateProcThreadAttribute");var startup=a.allocate(112,8);startup.fill((byte)0);startup.set(JAVA_INT,0,112);startup.set(ADDRESS,104,attributes);var info=a.allocate(24,8);info.fill((byte)0);
                var command=wide(a,cmd.stream().map(WindowsPty::quote).collect(java.util.stream.Collectors.joining(" ")));check((int)API.START.invokeExact(NIL,command,NIL,NIL,0,0x00080000,NIL,wide(a,cwd.toAbsolutePath().toString()),startup,info),"CreateProcessW");process=info.get(ADDRESS,0);thread=info.get(ADDRESS,8);
            }finally{API.DELETE.invokeExact(attributes);}
            success=true;return new WindowsPty(writeIn,readOut,process,pc);
        }catch(Throwable e){throw failure(e);}finally{closeHandle(readIn);closeHandle(writeOut);closeHandle(thread);if(!success){closeHandle(writeIn);closeHandle(readOut);if(process.address()!=0){try{int ignored=(int)API.KILL.invokeExact(process,1);}catch(Throwable ignored){}closeHandle(process);}closeConsole(pc);}}
    }
    private static void check(int ok,String what)throws Throwable{if(ok==0){int err=(int)API.LAST.invokeExact();throw new IOException(what+": Win32 "+err);}}
    private static IOException failure(Throwable t){return t instanceof IOException io?io:new IOException("ConPTY: "+t.getMessage(),t);}
    private static MemorySegment wide(Arena a,String s){byte[] b=(s+"\0").getBytes(StandardCharsets.UTF_16LE);var m=a.allocate(b.length,2);m.copyFrom(MemorySegment.ofArray(b));return m;}
    static String quote(String s){StringBuilder b=new StringBuilder("\"");int slash=0;for(char c:s.toCharArray()){if(c=='\\'){slash++;continue;}if(c=='"'){b.append("\\".repeat(slash*2+1)).append(c);}else b.append("\\".repeat(slash)).append(c);slash=0;}return b.append("\\".repeat(slash*2)).append('"').toString();}
    private static void closeHandle(MemorySegment h){if(h.address()!=0)try{int ignored=(int)API.CLOSE.invokeExact(h);}catch(Throwable ignored){}}
    private static void closeConsole(MemorySegment h){if(h.address()!=0)try{API.PCLOSE.invokeExact(h);}catch(Throwable ignored){}}
    @Override public InputStream input(){return new InputStream(){public int read()throws IOException{byte[] b=new byte[1];return read(b,0,1)<0?-1:b[0]&255;}public int read(byte[] b,int off,int len)throws IOException{Objects.checkFromIndexSize(off,len,b.length);if(len==0)return 0;try(Arena a=Arena.ofConfined()){var data=a.allocate(Math.min(8192,len));var count=a.allocate(JAVA_INT);int ok=(int)API.READ.invokeExact(output,data,(int)data.byteSize(),count,NIL);if(ok==0){int e=(int)API.LAST.invokeExact();if(e==109||e==232||e==6)return -1;throw new IOException("ReadFile: "+e);}int n=count.get(JAVA_INT,0);if(n==0)return -1;MemorySegment.copy(data,0,MemorySegment.ofArray(b),off,n);return n;}catch(Throwable e){throw failure(e);}}};}
    @Override public OutputStream output(){return new OutputStream(){public void write(int v)throws IOException{write(new byte[]{(byte)v});}public void write(byte[] b,int off,int len)throws IOException{Objects.checkFromIndexSize(off,len,b.length);try(Arena a=Arena.ofConfined()){var count=a.allocate(JAVA_INT);while(len>0){int n=Math.min(8192,len);var data=a.allocate(n);MemorySegment.copy(MemorySegment.ofArray(b),off,data,0,n);check((int)API.WRITE.invokeExact(input,data,n,count,NIL),"WriteFile");int wrote=count.get(JAVA_INT,0);if(wrote<=0)throw new IOException("Empty write");off+=wrote;len-=wrote;}}catch(Throwable e){throw failure(e);}}};}
    @Override public int waitFor()throws IOException{try(Arena a=Arena.ofConfined()){int result=(int)API.WAIT.invokeExact(process,-1);if(result!=0)throw new IOException("WaitForSingleObject: "+result);var exit=a.allocate(JAVA_INT);check((int)API.EXIT.invokeExact(process,exit),"GetExitCodeProcess");return exit.get(JAVA_INT,0);}catch(Throwable e){throw failure(e);}}
    @Override public void stop(){if(!closed.get()&&stopping.compareAndSet(false,true))try{int ignored=(int)API.KILL.invokeExact(process,1);}catch(Throwable ignored){}}
    @Override public void finish(){if(finished.compareAndSet(false,true))closeConsole(console);}
    @Override public void close(){if(closed.compareAndSet(false,true)){finish();closeHandle(input);closeHandle(output);closeHandle(process);}}
}
