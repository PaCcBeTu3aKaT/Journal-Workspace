package workspace;

import java.lang.management.ManagementFactory;
import java.lang.foreign.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import static java.lang.foreign.ValueLayout.*;

/** An interval measurement, not an instantaneous guess and not committed virtual memory. */
final class ProcessStatistics {
    private long previousWall,previousCpu=-1;
    record Sample(Instant time,double seconds,double cpuPercent,long heapUsed,long heapCommitted,long heapMax,long rss,long childrenRss,int children,int measuredChildren,int threads) {
        String describe(){String cpu=cpuPercent<0?"нет предыдущего замера":String.format(Locale.ROOT,"%.1f%% за %.1f с (от доступных процессоров)",cpuPercent,seconds);return "Измерено: "+time.atZone(ZoneId.systemDefault()).toLocalTime().withNano(0)+"\nCPU процесса: "+cpu+"\nПамять JVM heap: занято "+mib(heapUsed)+", выделено "+mib(heapCommitted)+", предел "+mib(heapMax)+"\nПамять процесса (RSS / working set): "+mib(rss)+"\nДочерние процессы: "+children+", измерено "+measuredChildren+", память "+(measuredChildren==children?mib(childrenRss):"частично: "+mib(childrenRss))+"\nПотоки JVM: "+threads;}
        private static String mib(long n){return n<0?"недоступно":(n/(1024*1024))+" МиБ";}
    }
    synchronized Sample sample(){long wall=System.nanoTime();var self=ProcessHandle.current();long cpu=self.info().totalCpuDuration().map(Duration::toNanos).orElse(-1L);double seconds=previousWall==0?0:(wall-previousWall)/1e9;double percent=seconds<=0||cpu<0||previousCpu<0?-1:Math.max(0,(cpu-previousCpu)/1e9/seconds/Runtime.getRuntime().availableProcessors()*100);previousWall=wall;previousCpu=cpu;var runtime=Runtime.getRuntime();var kids=self.descendants().toList();long child=0;int measured=0;for(var k:kids){long bytes=resident(k.pid());if(bytes>=0){child+=bytes;measured++;}}return new Sample(Instant.now(),seconds,percent,runtime.totalMemory()-runtime.freeMemory(),runtime.totalMemory(),runtime.maxMemory(),resident(self.pid()),kids.isEmpty()?0:measured==0?-1:child,kids.size(),measured,ManagementFactory.getThreadMXBean().getThreadCount());}
    synchronized void reset(){previousWall=0;previousCpu=-1;}
    static long resident(long pid){String os=System.getProperty("os.name","").toLowerCase(Locale.ROOT);if(os.contains("linux"))try(var lines=Files.lines(Path.of("/proc",Long.toString(pid),"status"))){return lines.filter(x->x.startsWith("VmRSS:")).mapToLong(x->Long.parseLong(x.replaceAll("[^0-9]",""))*1024).findFirst().orElse(-1);}catch(Exception ex){return -1;}if(os.contains("windows")&&ADDRESS.byteSize()==8)return windowsWorkingSet(pid);return -1;}
    private static long windowsWorkingSet(long pid){try(Arena arena=Arena.ofConfined()){
        var k=SymbolLookup.libraryLookup("Kernel32.dll",arena);var ps=SymbolLookup.libraryLookup("Psapi.dll",arena);var linker=Linker.nativeLinker();
        var open=linker.downcallHandle(k.find("OpenProcess").orElseThrow(),FunctionDescriptor.of(ADDRESS,JAVA_INT,JAVA_INT,JAVA_INT));var close=linker.downcallHandle(k.find("CloseHandle").orElseThrow(),FunctionDescriptor.of(JAVA_INT,ADDRESS));var read=linker.downcallHandle(ps.find("GetProcessMemoryInfo").orElseThrow(),FunctionDescriptor.of(JAVA_INT,ADDRESS,ADDRESS,JAVA_INT));
        MemorySegment handle=(MemorySegment)open.invokeExact(0x1000,0,(int)pid);if(handle.address()==0)return -1;try{MemorySegment counters=arena.allocate(80,8);counters.fill((byte)0);counters.set(JAVA_INT,0,80);int ok=(int)read.invokeExact(handle,counters,80);return ok==0?-1:counters.get(JAVA_LONG,16);}finally{int ignored=(int)close.invokeExact(handle);}
    }catch(Throwable ex){return -1;}}
}
