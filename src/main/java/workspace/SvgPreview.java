package workspace;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import javax.xml.XMLConstants;
import javax.xml.parsers.*;
import org.w3c.dom.*;
import org.xml.sax.SAXException;

/** A data-only SVG subset; no browser, script, foreignObject, network, external CSS or entities. */
final class SvgPreview {
    private static final Set<String> ELEMENTS=Set.of("svg","g","path","rect","circle","ellipse","line","polygon","polyline");
    private static final Set<String> ATTRS=Set.of("x","y","width","height","rx","ry","cx","cy","r","x1","y1","x2","y2","d","points","transform","fill","stroke","stroke-width","fill-rule","stroke-linecap","stroke-linejoin","opacity","fill-opacity","stroke-opacity","style");
    record ElementData(String name,Map<String,String> attrs,List<ElementData> children){ElementData{attrs=Map.copyOf(attrs);children=List.copyOf(children);}}
    record Data(double x,double y,double width,double height,ElementData root,int omitted){}
    static Data read(Path path)throws IOException{
        if(Files.size(path)>2L*1024*1024)throw new IOException("SVG больше 2 МиБ");
        try(var in=Files.newInputStream(path)){byte[] bytes=in.readNBytes(2*1024*1024+1);if(bytes.length>2*1024*1024)throw new IOException("SVG слишком большой");DocumentBuilderFactory f=DocumentBuilderFactory.newInstance();f.setNamespaceAware(true);f.setXIncludeAware(false);f.setExpandEntityReferences(false);f.setFeature("http://apache.org/xml/features/disallow-doctype-decl",true);f.setFeature("http://xml.org/sax/features/external-general-entities",false);f.setFeature("http://xml.org/sax/features/external-parameter-entities",false);f.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD,"");f.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA,"");var b=f.newDocumentBuilder();b.setErrorHandler(new org.xml.sax.helpers.DefaultHandler());Element root=b.parse(new ByteArrayInputStream(bytes)).getDocumentElement();if(!"svg".equals(root.getLocalName()))throw new IOException("Не SVG");double x=0,y=0,w=number(root.getAttribute("width"),300),h=number(root.getAttribute("height"),150);String vb=root.getAttribute("viewBox").strip();if(!vb.isEmpty()){double[] v=numbers(vb);if(v.length!=4)throw new IOException("Некорректный viewBox");x=v[0];y=v[1];w=v[2];h=v[3];}if(w<=0||h<=0||w>100000||h>100000||Math.max(w,h)/Math.min(w,h)>10000)throw new IOException("Недопустимый размер SVG");int[] count={0,0};ElementData tree=parse(root,0,count);return new Data(x,y,w,h,tree,count[1]);}
        catch(ParserConfigurationException|SAXException|IllegalArgumentException ex){throw new IOException("Не удалось прочитать SVG",ex);}
    }
    private static ElementData parse(Element e,int depth,int[] count)throws IOException{
        if(depth>32||++count[0]>5000)throw new IOException("Слишком сложный SVG");String kind=e.getLocalName();if(!ELEMENTS.contains(kind)){count[1]++;return null;}
        Map<String,String> attrs=new HashMap<>();var list=e.getAttributes();for(int i=0;i<list.getLength();i++){Node a=list.item(i);String k=a.getNodeName(),v=a.getNodeValue();if(!ATTRS.contains(k))continue;if(v.length()>60000)throw new IOException("Слишком длинный атрибут SVG");if(v.toLowerCase(Locale.ROOT).contains("url(")){count[1]++;continue;}attrs.put(k,v);}
        var children=new ArrayList<ElementData>();for(Node c=e.getFirstChild();c!=null;c=c.getNextSibling())if(c instanceof Element child){ElementData node=parse(child,depth+1,count);if(node!=null)children.add(node);}return new ElementData(kind,attrs,children);
    }
    static double number(String value,double fallback){try{if(value==null||value.isBlank())return fallback;double d=Double.parseDouble(value.strip().replaceFirst("px$",""));if(!Double.isFinite(d)||Math.abs(d)>1e7)return fallback;return d;}catch(NumberFormatException ex){return fallback;}}
    static double[] numbers(String value){String[] s=value.strip().split("[\\s,]+");if(s.length>20000)throw new IllegalArgumentException();double[] result=new double[s.length];for(int i=0;i<s.length;i++){result[i]=Double.parseDouble(s[i]);if(!Double.isFinite(result[i])||Math.abs(result[i])>1e7)throw new IllegalArgumentException();}return result;}
}
