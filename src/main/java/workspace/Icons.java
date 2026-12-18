package workspace;

import javafx.beans.InvalidationListener;
import javafx.beans.WeakInvalidationListener;
import javafx.beans.property.*;
import javafx.scene.Group;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.*;
import javafx.scene.transform.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

/** Data-only SVG geometry. A view keeps its identity and changes pack in place. */
final class Icons {
    enum Pack { LUCIDE("Lucide"), PHOSPHOR("Phosphor"), SOVIETWAVE("Вектор"); final String label; Pack(String s){label=s;}public String toString(){return label;} }
    private static final ObjectProperty<Pack> pack=new SimpleObjectProperty<>(Pack.LUCIDE);
    private static final StringProperty weight=new SimpleStringProperty("regular");
    static final List<String> WEIGHTS=List.of("thin","light","regular","bold","fill","duotone");
    static ObjectProperty<Pack> packProperty(){return pack;}
    static StringProperty weightProperty(){return weight;}
    static void select(Pack p){pack.set(Objects.requireNonNull(p));}
    static void weight(String s){if(WEIGHTS.contains(s))weight.set(s);}
    private record Part(boolean filled,double stroke,String cap,String join,double opacity,String transforms,String path){}
    private record Drawing(double size,List<Part> parts){}
    private static final Map<String,Map<String,Drawing>> CATALOGUES=new HashMap<>();
    private static final Map<String,String> PH=Map.ofEntries(
      Map.entry("unlink","link-break"),Map.entry("ellipsis","dots-three"),Map.entry("chevron-up","caret-up"),Map.entry("chevron-left","caret-left"),Map.entry("chevron-right","caret-right"),Map.entry("chevron-down","caret-down"),Map.entry("external-link","arrow-square-out"),Map.entry("file-spreadsheet","file-xls"),Map.entry("file-up","upload-simple"),Map.entry("layout-grid","grid-four"),Map.entry("log-in","sign-in"),Map.entry("redo-2","arrow-u-up-right"),Map.entry("undo-2","arrow-u-up-left"),Map.entry("refresh-cw","arrows-clockwise"),Map.entry("save","floppy-disk"),Map.entry("search","magnifying-glass"),Map.entry("settings","gear"),Map.entry("trash-2","trash"),Map.entry("pin","push-pin"),Map.entry("history","clock-counter-clockwise"),Map.entry("columns-2","columns"),Map.entry("video","video-camera"),Map.entry("github","github-logo"),Map.entry("grip-vertical","dots-six-vertical"),Map.entry("circle-user","user-circle"),Map.entry("arrow-down-up","sort-ascending"),Map.entry("panel-left","sidebar"),Map.entry("flask-conical","flask"),Map.entry("gamepad-2","game-controller"),Map.entry("zoom-in","magnifying-glass-plus"),Map.entry("zoom-out","magnifying-glass-minus"),Map.entry("maximize","arrows-out"),Map.entry("minimize","arrows-in"),Map.entry("rotate-cw","arrows-clockwise"),Map.entry("rotate-ccw","arrows-counter-clockwise"),Map.entry("volume-2","speaker-high"),Map.entry("volume-x","speaker-x"),Map.entry("panel-right","sidebar-simple"),Map.entry("list-tree","tree-structure"),Map.entry("grid-3x3","grid-nine"),Map.entry("chart-column","chart-bar"),Map.entry("file-down","file-arrow-down"),Map.entry("file-search","file-magnifying-glass"),Map.entry("file-check","file-text"),Map.entry("folder-search","folder-open"),Map.entry("archive-restore","archive"),Map.entry("audio-lines","waveform"),Map.entry("bell-off","bell-slash"),Map.entry("database-backup","database"),Map.entry("music","music-notes"),Map.entry("orbit","circles-three"),Map.entry("speaker","speaker-hifi"),Map.entry("workflow","flow-arrow"),Map.entry("bold","text-b"),Map.entry("italic","text-italic"),Map.entry("underline","text-underline"),Map.entry("strikethrough","text-strikethrough"),Map.entry("heading-1","text-h-one"),Map.entry("heading-2","text-h-two"),Map.entry("list-ordered","list-numbers"),Map.entry("quote","quotes"));
    private static final Map<String,String> LC=Map.of("unlink","link-broken","trash-2","trash","history","clock","file-audio","file-music","github","git-fork","archive-restore","archive-arrow-up","music","file-music","waveform","audio-waveform");
    static String catalogue(Pack p,String w){return switch(p){case LUCIDE->"lucide";case PHOSPHOR->"phosphor-"+w;case SOVIETWAVE->"sovietwave";};}
    static Set<String> names(Pack p,String w){return load(catalogue(p,w)).keySet();}
    static boolean supports(Pack p,String w,String role){return load(catalogue(p,w)).containsKey(resolve(p,role));}
    static String customRole(Pack source,String name){return "custom:"+source.name()+":"+name;}
    static String chosenRole(Pack source,String raw){Map<String,String> aliases=source==Pack.PHOSPHOR?PH:source==Pack.LUCIDE?LC:Map.of();String role=aliases.entrySet().stream().filter(e->e.getValue().equals(raw)).map(Map.Entry::getKey).findFirst().orElse(raw);return Arrays.stream(Pack.values()).allMatch(p->supports(p,"regular",role))?role:customRole(source,raw);}
    private static String drawingName(Pack selected,String w,String role){if(!role.startsWith("custom:"))return resolve(selected,role);String[] a=role.split(":",3);if(a.length==3&&a[2].matches("[a-z0-9-]+")){try{Pack source=Pack.valueOf(a[1]);String raw=a[2];if(source==selected&&load(catalogue(selected,w)).containsKey(raw))return raw;Map<String,String> alias=source==Pack.PHOSPHOR?PH:source==Pack.LUCIDE?LC:Map.of();String equivalent=alias.entrySet().stream().filter(e->e.getValue().equals(raw)).map(Map.Entry::getKey).findFirst().orElse(raw);String name=resolve(selected,equivalent);if(load(catalogue(selected,w)).containsKey(name))return name;}catch(IllegalArgumentException ignored){}}return resolve(selected,"calendar");}
    private static final Map<String,String> VECTOR=Map.of("unlink","x","upload","arrow-up");
    private static String resolve(Pack p,String role){return (p==Pack.PHOSPHOR?PH:p==Pack.LUCIDE?LC:VECTOR).getOrDefault(role,role);}
    private static synchronized Map<String,Drawing> load(String id){return CATALOGUES.computeIfAbsent(id,k->{Map<String,Drawing> map=new HashMap<>();try(var in=Icons.class.getResourceAsStream("iconpacks/"+id+".tsv.gz")){if(in==null)throw new IOException("Missing icon pack "+id);try(var r=new BufferedReader(new InputStreamReader(new GZIPInputStream(in),StandardCharsets.UTF_8))){for(String line;(line=r.readLine())!=null;){String[] a=line.split("\t",3);List<Part> parts=new ArrayList<>();for(String part:a[2].split("\\|")){String[] b=part.split("~",7);parts.add(new Part(b[0].equals("1"),Double.parseDouble(b[1]),b[2],b[3],Double.parseDouble(b[4]),b[5],b[6]));}map.put(a[0],new Drawing(Double.parseDouble(a[1]),List.copyOf(parts)));}}}catch(IOException e){throw new UncheckedIOException(e);}return Map.copyOf(map);});}
    static StackPane icon(String name){return icon(name,22);}
    static StackPane icon(String name,double size){return new IconView(name,size);}
    private static final Pattern TRANSFORM=Pattern.compile("(translate|rotate)\\(([^)]*)\\)");
    private static void transform(SVGPath p,String value){var m=TRANSFORM.matcher(value);while(m.find()){String[] a=m.group(2).trim().split("[ ,]+");double x=Double.parseDouble(a[0]);double y=a.length>1?Double.parseDouble(a[1]):0;switch(m.group(1)){case "translate"->p.getTransforms().add(new Translate(x,y));case "rotate"->p.getTransforms().add(a.length==3?new Rotate(x,y,Double.parseDouble(a[2])):new Rotate(x));}}}
    private static final class IconView extends StackPane {
        final String role;final double size;final InvalidationListener listener=o->render();
        final WeakInvalidationListener weak=new WeakInvalidationListener(listener);
        IconView(String role,double size){this.role=role;this.size=size;setMinSize(size,size);setPrefSize(size,size);setMaxSize(size,size);setMouseTransparent(true);getStyleClass().add("icon-view");pack.addListener(weak);weight.addListener(weak);render();}
        void render(){Pack selected=pack.get();String style=weight.get();Drawing d=load(catalogue(selected,style)).get(drawingName(selected,style,role));if(d==null)throw new IllegalArgumentException("Missing "+selected+" icon: "+role);Group g=new Group();g.setManaged(false);for(Part part:d.parts()){SVGPath path=new SVGPath();path.setContent(part.path());path.setFill(null);path.setStroke(null);path.setFillRule(FillRule.EVEN_ODD);if(part.filled())path.getStyleClass().add("jw-icon-fill");if(part.stroke()>0){path.getStyleClass().add("jw-icon-stroke");path.setStrokeWidth(part.stroke());path.setStrokeLineCap(switch(part.cap()){case "round"->StrokeLineCap.ROUND;case "square"->StrokeLineCap.SQUARE;default->StrokeLineCap.BUTT;});path.setStrokeLineJoin(switch(part.join()){case "round"->StrokeLineJoin.ROUND;case "bevel"->StrokeLineJoin.BEVEL;default->StrokeLineJoin.MITER;});}path.setOpacity(part.opacity());transform(path,part.transforms());g.getChildren().add(path);}g.getTransforms().add(new Scale(size/d.size(),size/d.size(),0,0));Pane viewport=new Pane(g);viewport.setMinSize(size,size);viewport.setPrefSize(size,size);viewport.setMaxSize(size,size);getChildren().setAll(viewport);}
    }
}
