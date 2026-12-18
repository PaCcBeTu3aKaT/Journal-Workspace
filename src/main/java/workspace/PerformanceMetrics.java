package workspace;

import java.util.*;

/** Observed local timings, not predictions or synthetic mode rankings. */
final class PerformanceMetrics {
    private static long start;
    private static PerformancePolicy.Mode startupMode;
    private static final Map<PerformancePolicy.Mode, Map<String,Double>> samples = new EnumMap<>(PerformancePolicy.Mode.class);
    private static final Set<javafx.scene.control.Label> observers=Collections.newSetFromMap(new WeakHashMap<>());
    static synchronized void observe(javafx.scene.control.Label view){observers.add(view);}
    private PerformanceMetrics() {}
    static synchronized void begin(){start=System.nanoTime();startupMode=null;}
    static synchronized void startup(String key){if(start!=0){if(startupMode==null)startupMode=PerformancePolicy.mode();var values=samples.computeIfAbsent(startupMode, m->new LinkedHashMap<>());values.putIfAbsent(key,(System.nanoTime()-start)/1e9);}}
    static synchronized void preview(PerformancePolicy.Mode mode,String ext,long startNanos){
        var measurements=samples.computeIfAbsent(mode,m->new LinkedHashMap<>());
        double seconds=seconds(startNanos,System.nanoTime());
        if(ext.startsWith("."))measurements.putIfAbsent("first"+ext,seconds);
        measurements.put(ext,seconds);
        publish(mode);
    }
    /** Called after a successful document has been installed and its layout performed. */
    static synchronized void document(PerformancePolicy.Mode mode,String ext,long started,long prepared,long placed){
        if(prepared<started||placed<prepared)return;
        if(ext.equals(".xls"))ext=".xlsx"; // both formats are one user-facing Excel preview
        var measurements=samples.computeIfAbsent(mode,m->new LinkedHashMap<>());
        double total=seconds(started,placed);
        measurements.putIfAbsent("first"+ext,total);
        measurements.put(ext,total);
        measurements.put("prepare"+ext,seconds(started,prepared));
        measurements.put("place"+ext,seconds(prepared,placed));
        publish(mode);
    }
    static synchronized void textLayer(PerformancePolicy.Mode mode,long started,long displayed){
        if(displayed<started)return;
        samples.computeIfAbsent(mode,m->new LinkedHashMap<>()).put("pdfText",seconds(started,displayed));
        publish(mode);
    }
    private static double seconds(long started,long ended){return (ended-started)/1e9;}
    private static void publish(PerformancePolicy.Mode mode){
        if(!observers.isEmpty()&&javafx.application.Platform.isFxApplicationThread()&&mode==PerformancePolicy.mode())
            for(var label:List.copyOf(observers))label.setText(summary(mode));
    }
    static synchronized String summary(PerformancePolicy.Mode mode){
        var v=samples.getOrDefault(mode,Map.of());var b=new StringBuilder();
        line(b,"Появление окна",v.get("window"));line(b,"Подготовка профиля",v.get("profile"));line(b,"Переключение раздела",v.get("section"));line(b,"Чтение директории",v.get("folder"));
        documentLines(b,v,"PDF",".pdf");
        Double layer=v.get("pdfText");line(b,"  Текстовый слой PDF (последний отдельный замер)",layer);
        documentLines(b,v,"Excel",".xlsx");
        documentLines(b,v,"Word",".docx");documentLines(b,v,"PowerPoint",".pptx");
        return b.toString().stripTrailing();
    }
    private static void documentLines(StringBuilder b,Map<String,Double> values,String name,String ext){
        line(b,"Первое открытие "+name+" в сеансе",values.get("first"+ext));
        line(b,"Последнее открытие "+name,values.get(ext));
        if(values.containsKey("prepare"+ext)){line(b,"  Подготовка документа",values.get("prepare"+ext));line(b,"  Размещение в окне",values.get("place"+ext));}
    }
    private static void line(StringBuilder b,String name,Double value){b.append(name).append(": ").append(value==null?"нет замера":String.format(Locale.ROOT,"%.3f с",value)).append('\n');}
}
