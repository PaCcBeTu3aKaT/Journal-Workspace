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
    static synchronized void preview(PerformancePolicy.Mode mode,String ext,long startNanos){var measurements=samples.computeIfAbsent(mode,m->new LinkedHashMap<>());
        double seconds=(System.nanoTime()-startNanos)/1e9;
        if(ext.startsWith("."))measurements.putIfAbsent("first"+ext,seconds);
        measurements.put(ext,seconds);
        if(!observers.isEmpty()&&javafx.application.Platform.isFxApplicationThread()&&mode==PerformancePolicy.mode())
            for(var label:List.copyOf(observers))label.setText(summary(mode));}
    static synchronized String summary(PerformancePolicy.Mode mode){var v=samples.getOrDefault(mode,Map.of());var b=new StringBuilder();line(b,"Появление окна",v.get("window"));line(b,"Подготовка профиля",v.get("profile"));line(b,"Переключение раздела",v.get("section"));line(b,"Чтение директории",v.get("folder"));line(b,"Первое открытие PDF в сеансе",v.get("first.pdf"));line(b,"Первое открытие Excel в сеансе",v.getOrDefault("first.xlsx",v.get("first.xls")));line(b,"Подготовка PDF и размещение в окне",v.get(".pdf"));line(b,"Подготовка Excel и размещение в окне",v.getOrDefault(".xlsx",v.get(".xls")));line(b,"Подготовка Word и размещение в окне",v.get(".docx"));line(b,"Подготовка PowerPoint и размещение в окне",v.get(".pptx"));return b.toString().stripTrailing();}
    private static void line(StringBuilder b,String name,Double value){b.append(name).append(": ").append(value==null?"нет замера":String.format(Locale.ROOT,"%.3f с",value)).append('\n');}
}
