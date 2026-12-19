import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import javax.imageio.ImageIO;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Element;

/** Rasterize the two checked-in Orbita SVG logos, preserving the original artwork. */
public class BrandAssets {
    private static final int[] SIZES={16,24,32,48,64,128,256};
    private static int n(Element e,String attr) { return Integer.parseInt(e.getAttribute(attr)); }

    // Only the geometry in the two brand SVGs is supported. Fail loudly on new artwork.
    private static Shape shape(Element e) {
        return switch(e.getTagName()) {
            case "rect" -> new RoundRectangle2D.Double(n(e,"x"),n(e,"y"),n(e,"width"),n(e,"height"),2*n(e,"rx"),2*n(e,"rx"));
            case "circle","ellipse" -> {
                int x=n(e,"cx"), y=n(e,"cy");
                int a=n(e,e.hasAttribute("r")?"r":"rx"), b=n(e,e.hasAttribute("r")?"r":"ry");
                yield new Ellipse2D.Double(x-a,y-b,2*a,2*b);
            }
            case "path" -> {
                var path=new Path2D.Double();
                var m=java.util.regex.Pattern.compile("M(\\d+) (\\d+)H(\\d+)M(\\d+) (\\d+)V(\\d+)").matcher(e.getAttribute("d"));
                if(!m.matches()) throw new IllegalArgumentException(e.getAttribute("d"));
                path.moveTo(Integer.parseInt(m.group(1)),Integer.parseInt(m.group(2)));
                path.lineTo(Integer.parseInt(m.group(3)),Integer.parseInt(m.group(2)));
                path.moveTo(Integer.parseInt(m.group(4)),Integer.parseInt(m.group(5)));
                path.lineTo(Integer.parseInt(m.group(4)),Integer.parseInt(m.group(6)));
                yield path;
            }
            default -> throw new IllegalArgumentException(e.getTagName());
        };
    }

    private static BufferedImage render(Path svg) throws Exception {
        var f=DocumentBuilderFactory.newInstance();
        f.setFeature("http://apache.org/xml/features/disallow-doctype-decl",true);
        var nodes=f.newDocumentBuilder().parse(svg.toFile()).getDocumentElement().getChildNodes();
        var image=new BufferedImage(1024,1024,BufferedImage.TYPE_INT_ARGB);
        var g=image.createGraphics();
        try {
            g.scale(4,4);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            for(int i=0;i<nodes.getLength();i++) if(nodes.item(i) instanceof Element e) {
                Shape s=shape(e);
                if(e.hasAttribute("transform")) {
                    if(!e.getAttribute("transform").equals("rotate(-45 128 128)")) throw new IllegalArgumentException("Unexpected rotation");
                    s=AffineTransform.getRotateInstance(-Math.PI/4,128,128).createTransformedShape(s);
                }
                if(e.hasAttribute("fill") && !"none".equals(e.getAttribute("fill"))) {
                    g.setColor(Color.decode(e.getAttribute("fill")));
                    g.fill(s);
                }
                if(e.hasAttribute("stroke")) {
                    g.setColor(Color.decode(e.getAttribute("stroke")));
                    g.setStroke(new BasicStroke(n(e,"stroke-width"),BasicStroke.CAP_BUTT,BasicStroke.JOIN_MITER));
                    g.draw(s);
                }
            }
        } finally { g.dispose(); }
        return image;
    }

    public static void main(String[] args) throws Exception {
        Path dir=Files.createDirectories(Path.of("build/assets/brand"));
        for(String name:new String[]{"classic","sovietwave"}) {
            var image=render(Path.of("src/main/resources/workspace/brand",name+".svg"));
            var index=ByteBuffer.allocate(6+16*SIZES.length).order(ByteOrder.LITTLE_ENDIAN);
            index.putShort((short)0).putShort((short)1).putShort((short)SIZES.length);
            var data=new ByteArrayOutputStream();
            for(int size:SIZES) {
                var icon=new BufferedImage(size,size,BufferedImage.TYPE_INT_ARGB);
                var g=icon.createGraphics();
                try { g.drawImage(image.getScaledInstance(size,size,Image.SCALE_AREA_AVERAGING),0,0,null); }
                finally { g.dispose(); }
                var path=dir.resolve(name+"-"+size+".png");
                ImageIO.write(icon,"png",path.toFile());
                byte[] png=Files.readAllBytes(path);
                index.put((byte)size).put((byte)size).putShort((short)0).putShort((short)1).putShort((short)32)
                    .putInt(png.length).putInt(index.capacity()+data.size());
                data.write(png);
            }
            try(var out=Files.newOutputStream(dir.resolve("pw-"+name+".ico"))) {
                out.write(index.array());
                data.writeTo(out);
            }
        }
    }
}
