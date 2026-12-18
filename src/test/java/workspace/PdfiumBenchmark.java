package workspace;

import java.lang.foreign.*;
import java.lang.invoke.MethodHandle;
import java.nio.file.Path;
import java.util.Arrays;
import static java.lang.foreign.ValueLayout.*;

/** Linux x64 experiment, never loaded by the production UI. */
public final class PdfiumBenchmark {
    private final Linker linker=Linker.nativeLinker();
    private final SymbolLookup symbols;
    private PdfiumBenchmark(Path library,Arena arena){symbols=SymbolLookup.libraryLookup(library.toAbsolutePath(),arena);}
    private MethodHandle fn(String name,MemoryLayout result,MemoryLayout... args){return linker.downcallHandle(symbols.find(name).orElseThrow(),FunctionDescriptor.of(result,args));}
    private MethodHandle action(String name,MemoryLayout... args){return linker.downcallHandle(symbols.find(name).orElseThrow(),FunctionDescriptor.ofVoid(args));}
    public static void main(String[] args)throws Throwable {
        if(!System.getProperty("os.name").equals("Linux")||!System.getProperty("os.arch").equals("amd64"))throw new UnsupportedOperationException("Linux amd64 probe only");
        long start=System.nanoTime();
        try(Arena arena=Arena.ofConfined()){
            var p=new PdfiumBenchmark(Path.of(args[0]),arena);
            p.action("FPDF_InitLibrary").invoke();
            try {
                var file=arena.allocateFrom(Path.of(args[1]).toAbsolutePath().toString());
                var load=p.fn("FPDF_LoadDocument",ADDRESS,ADDRESS,ADDRESS);
                var close=p.action("FPDF_CloseDocument",ADDRESS);
                var pageLoad=p.fn("FPDF_LoadPage",ADDRESS,ADDRESS,JAVA_INT);
                var pageClose=p.action("FPDF_ClosePage",ADDRESS);
                var create=p.fn("FPDFBitmap_Create",ADDRESS,JAVA_INT,JAVA_INT,JAVA_INT);
                var destroy=p.action("FPDFBitmap_Destroy",ADDRESS);
                var fill=p.fn("FPDFBitmap_FillRect",JAVA_INT,ADDRESS,JAVA_INT,JAVA_INT,JAVA_INT,JAVA_INT,JAVA_LONG);
                var render=p.action("FPDF_RenderPageBitmap",ADDRESS,ADDRESS,JAVA_INT,JAVA_INT,JAVA_INT,JAVA_INT,JAVA_INT,JAVA_INT);
                var width=p.fn("FPDF_GetPageWidthF",JAVA_FLOAT,ADDRESS);
                var height=p.fn("FPDF_GetPageHeightF",JAVA_FLOAT,ADDRESS);
                var textLoad=p.fn("FPDFText_LoadPage",ADDRESS,ADDRESS);
                var textCount=p.fn("FPDFText_CountChars",JAVA_INT,ADDRESS);
                var textClose=p.action("FPDFText_ClosePage",ADDRESS);
                var buffer=p.fn("FPDFBitmap_GetBuffer",ADDRESS,ADDRESS);
                var stride=p.fn("FPDFBitmap_GetStride",JAVA_INT,ADDRESS);
                System.out.printf("PDFIUM init_and_bind_ms %.2f%n",(System.nanoTime()-start)/1e6);
                long[] samples=new long[20];int chars=0;long sum=0;
                for(int i=0;i<samples.length;i++){
                    long t=System.nanoTime();MemorySegment doc=(MemorySegment)load.invoke(file,MemorySegment.NULL);if(doc.equals(MemorySegment.NULL))throw new IllegalStateException("load failed");
                    try{MemorySegment page=(MemorySegment)pageLoad.invoke(doc,0);if(page.equals(MemorySegment.NULL))throw new IllegalStateException("page failed");
                        try{int w=1400,h=Math.round(w*(float)height.invoke(page)/(float)width.invoke(page));MemorySegment bitmap=(MemorySegment)create.invoke(w,h,1);if(bitmap.equals(MemorySegment.NULL))throw new IllegalStateException("bitmap failed");
                            try{if((int)fill.invoke(bitmap,0,0,w,h,0xffffffffL)==0)throw new IllegalStateException("fill failed");render.invoke(bitmap,page,0,0,w,h,0,0);MemorySegment pixels=((MemorySegment)buffer.invoke(bitmap)).reinterpret((long)(int)stride.invoke(bitmap)*h);for(long pos=0;pos<pixels.byteSize();pos+=4096)sum+=Byte.toUnsignedInt(pixels.get(JAVA_BYTE,pos));
                                MemorySegment text=(MemorySegment)textLoad.invoke(page);if(text.equals(MemorySegment.NULL))throw new IllegalStateException("text load failed");try{chars=(int)textCount.invoke(text);}finally{textClose.invoke(text);}
                            }finally{destroy.invoke(bitmap);}
                        }finally{pageClose.invoke(page);}
                    }finally{close.invoke(doc);}samples[i]=System.nanoTime()-t;
                }
                System.out.printf("PDFIUM first_ms %.2f chars %d checksum %d%n",samples[0]/1e6,chars,sum);long[] warm=Arrays.copyOfRange(samples,1,samples.length);Arrays.sort(warm);System.out.printf("PDFIUM warm_median_ms %.2f%n",warm[warm.length/2]/1e6);System.out.println(Arrays.toString(Arrays.stream(samples).mapToDouble(x->x/1e6).toArray()));
            }finally{p.action("FPDF_DestroyLibrary").invoke();}
        }
    }
}
