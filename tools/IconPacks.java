import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import javax.xml.parsers.*;
import org.w3c.dom.*;
import static java.nio.charset.StandardCharsets.UTF_8;

/** Compile the supported Lucide and Phosphor SVG subsets into Orbita's vector catalogues. */
public class IconPacks {
    private static final DocumentBuilder XML = parser();
    private static DocumentBuilder parser() {
        try {
            var f = DocumentBuilderFactory.newInstance();
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            f.setAttribute(javax.xml.XMLConstants.ACCESS_EXTERNAL_DTD, "");
            f.setAttribute(javax.xml.XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            return f.newDocumentBuilder();
        } catch (ParserConfigurationException ex) { throw new IllegalStateException(ex); }
    }

    private static double number(Element e, String name) {
        return e.hasAttribute(name) ? Double.parseDouble(e.getAttribute(name)) : 0;
    }

    private static String path(Element e) {
        return switch (e.getTagName()) {
            case "path" -> e.getAttribute("d");
            case "line" -> "M%s %s L%s %s".formatted(number(e,"x1"),number(e,"y1"),number(e,"x2"),number(e,"y2"));
            case "polygon", "polyline" -> "M"+e.getAttribute("points")+(e.getTagName().equals("polygon") ? " Z" : "");
            case "circle", "ellipse" -> {
                boolean circle = e.getTagName().equals("circle");
                double x=number(e,"cx"), y=number(e,"cy"), r=number(e,circle?"r":"rx"), s=number(e,circle?"r":"ry");
                String arc=" A"+r+" "+s+" 0 1 0 ";
                yield "M"+(x-r)+" "+y+arc+(x+r)+" "+y+arc+(x-r)+" "+y+" Z";
            }
            case "rect" -> {
                double x=number(e,"x"), y=number(e,"y"), w=number(e,"width"), h=number(e,"height");
                double r=Math.min(number(e,e.hasAttribute("rx")?"rx":"ry"),w/2);
                double s=Math.min(e.hasAttribute("ry")?number(e,"ry"):r,h/2);
                if (r==0 || s==0) yield "M"+x+" "+y+" H"+(x+w)+" V"+(y+h)+" H"+x+" Z";
                String arc=" A"+r+" "+s+" 0 0 1 ";
                yield "M"+(x+r)+" "+y+" H"+(x+w-r)+arc+(x+w)+" "+(y+s)+" V"+(y+h-s)
                    +arc+(x+w-r)+" "+(y+h)+" H"+(x+r)+arc+x+" "+(y+h-s)+" V"+(y+s)+arc+(x+r)+" "+y+" Z";
            }
            default -> throw new IllegalArgumentException("Unsupported SVG element "+e.getTagName());
        };
    }

    private static void walk(Element e, Map<String,String> parent, String transform, double opacity, List<String> parts) {
        var style=new HashMap<>(parent);
        var attrs=e.getAttributes();
        for(int i=0;i<attrs.getLength();i++) {
            var a=attrs.item(i);
            style.put(a.getNodeName(),a.getNodeValue());
        }
        transform=(transform+" "+e.getAttribute("transform")).strip();
        if(e.hasAttribute("opacity")) opacity*=number(e,"opacity");
        if(e.getTagName().equals("svg") || e.getTagName().equals("g")) {
            for(Node n=e.getFirstChild();n!=null;n=n.getNextSibling())
                if(n instanceof Element child) walk(child,style,transform,opacity,parts);
            return;
        }
        boolean fill=!"none".equals(style.get("fill")), stroke=!"none".equals(style.getOrDefault("stroke","none"));
        if(!fill && !stroke) return;
        String data=path(e).replaceAll("\\s+"," ").strip();
        if(data.isEmpty()) throw new IllegalArgumentException("Empty path");
        parts.add(String.join("~",fill?"1":"0",stroke?style.getOrDefault("stroke-width","1"):"0",
            style.getOrDefault("stroke-linecap","butt"),style.getOrDefault("stroke-linejoin","miter"),
            Double.toString(opacity),transform,data));
    }

    private static void compile(Path input, Path output) throws Exception {
        var tables=new TreeMap<String,TreeMap<String,String>>();
        try(var zip=new ZipFile(input.toFile())) {
            boolean lucide=zip.getEntry("lucide-main/LICENSE")!=null;
            var pattern=java.util.regex.Pattern.compile(lucide?"lucide-main/(icons)/([^/]+)\\.svg":"SVGs/([a-z-]+)/([^/]+)\\.svg");
            for(var entry:Collections.list(zip.entries())) {
                var m=pattern.matcher(entry.getName());
                if(!m.matches()) continue;
                String style=m.group(1), key=m.group(2);
                if(!lucide && !style.equals("regular") && key.endsWith("-"+style)) key=key.substring(0,key.length()-style.length()-1);
                var table=tables.computeIfAbsent(lucide?"lucide":"phosphor-"+style,k->new TreeMap<>());
                try(var in=zip.getInputStream(entry)) {
                    byte[] raw=in.readNBytes(1_048_577);
                    if(raw.length>1_048_576) throw new IOException("Oversized SVG");
                    var root=XML.parse(new ByteArrayInputStream(raw)).getDocumentElement();
                    var parts=new ArrayList<String>();
                    walk(root,Map.of(),"",1,parts);
                    String size=root.getAttribute("viewBox").strip().split("\\s+")[3];
                    if(parts.isEmpty() || table.put(key,key+"\t"+size+"\t"+String.join("|",parts))!=null)
                        throw new IOException("Empty or duplicate icon");
                } catch(Exception ex) { throw new IOException(entry.getName(),ex); }
            }
            if(tables.isEmpty()) throw new IOException("No icons in "+input);
            if(lucide) for(String row:Files.readAllLines(Path.of("tools/lucide-extra.tsv")))
                tables.get("lucide").putIfAbsent(row.split("\t",2)[0],row);
            var license=zip.getEntry(lucide?"lucide-main/LICENSE":"LICENSE");
            if(license==null) throw new IOException("Missing license");
            try(var in=zip.getInputStream(license)) {
                Files.copy(in,output.resolve((lucide?"LUCIDE":"PHOSPHOR")+"-LICENSE.txt"),StandardCopyOption.REPLACE_EXISTING);
            }
        }
        for(var t:tables.entrySet()) write(output,t.getKey(),t.getValue().values());
    }

    private static void write(Path dir, String name, Collection<String> lines) throws IOException {
        try(var out=new GZIPOutputStream(Files.newOutputStream(dir.resolve(name+".tsv.gz")))) {
            for(String line:lines) out.write((line+"\n").getBytes(UTF_8));
        }
        System.out.println(name+" "+lines.size());
    }

    public static void main(String[] args) throws Exception {
        Path out=Files.createDirectories(Path.of("build/assets/iconpacks"));
        write(out,"sovietwave",Files.readAllLines(Path.of("tools/sovietwave.tsv")));
        for(String arg:args) compile(Path.of(arg),out);
    }
}
