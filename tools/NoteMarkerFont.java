import java.io.IOException;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import static java.nio.charset.StandardCharsets.*;

/**
 * Minimal TrueType writer for Orbita's two inline Lucide markers (ISC,
 * src/main/resources/workspace/iconpacks/LUCIDE-LICENSE.txt).
 * Fixed metrics and character map for space, U+2610 and U+2611 only.
 */
public class NoteMarkerFont {
    private record Point(int x,int y,boolean onCurve) {}
    private static Point point(double x,double y,boolean onCurve) {
        return new Point((int)Math.round(x*48),(int)Math.round((20-y)*48),onCurve);
    }

    private static void square(List<Point> points,int a,int b,int r,boolean inner) {
        int[][] coords={{a+r,a},{b-r,a},{b,a},{b,a+r},{b,b-r},{b,b},
            {b-r,b},{a+r,b},{a,b},{a,b-r},{a,a+r},{a,a}};
        for(int i=0;i<12;i++) {
            int j=inner?(12-i)%12:i;
            points.add(point(coords[j][0],coords[j][1],j%3!=2));
        }
    }

    // Quadratic round caps around a single segment, in Lucide's 24-unit grid.
    private static void segment(List<Point> points,double x,double y,double endX,double endY) {
        double len=Math.hypot(endX-x,endY-y), ux=(endX-x)/len, uy=(endY-y)/len;
        double[][] coords={{0,-1},{len,-1},{len+1,-1},{len+1,0},{len+1,1},
            {len,1},{0,1},{-1,1},{-1,0},{-1,-1}};
        for(int i=0;i<coords.length;i++) {
            double u=coords[i][0], v=coords[i][1];
            points.add(point(x+u*ux-v*uy,y+u*uy+v*ux,i!=2 && i!=4 && i!=7 && i!=9));
        }
    }

    private static void words(ByteBuffer b,int... values) {
        for(int v:values) b.putShort((short)v);
    }

    private static int delta(ByteBuffer stream,int d) {
        if(d==0) return 16;
        if(Math.abs(d)<256) {
            stream.put((byte)Math.abs(d));
            return d>0?18:2;
        }
        stream.putShort((short)d);
        return 0;
    }

    private static void glyph(ByteBuffer b,boolean checked) {
        List<Point> points=new ArrayList<>();
        square(points,2,22,3,false);
        square(points,4,20,1,true);
        words(b,checked?4:2,96,-96,1056,864,11,23);
        if(checked) {
            segment(points,8,12,10.5,14.5);
            segment(points,10.5,14.5,16,9);
            words(b,33,43);
        }
        words(b,0); // No hint instructions
        var xs=ByteBuffer.allocate(128);
        var ys=ByteBuffer.allocate(128);
        int x=0,y=0;
        for(var p:points) {
            int flags=(p.onCurve?1:0) | delta(xs,p.x-x) | (delta(ys,p.y-y)<<1);
            b.put((byte)flags);
            x=p.x; y=p.y;
        }
        b.put(xs.flip()).put(ys.flip());
        if(b.position()%2!=0) b.put((byte)0);
    }

    private static void names(ByteBuffer b) {
        String[] labels={"Orbita Note Markers","Regular","OrbitaNoteMarkers-1","Orbita Note Markers",
            "Version 1.0","OrbitaNoteMarkers-Regular","ISC; icon geometry derived from Lucide"};
        var data=ByteBuffer.allocate(512);
        words(b,0,14,6+12*14);
        for(boolean win:new boolean[]{false,true}) {
            int base=data.position();
            for(int i=0;i<labels.length;i++) {
                byte[] value=labels[i].getBytes(win?UTF_16BE:US_ASCII);
                words(b,win?3:1,win?1:0,win?0x409:0,i==6?13:i+1,value.length,i==3?base:data.position());
                if(i!=3) data.put(value);
            }
        }
        b.put(data.flip());
    }

    private static int sum(ByteBuffer b,int start,int end) {
        int sum=0;
        for(int i=start;i<end;i+=4) sum+=b.getInt(i);
        return sum;
    }

    private static byte[] font() {
        var b=ByteBuffer.allocate(4096);
        words(b,1,0,10,128,3,32);
        var directory=new TreeMap<String,int[]>();
        int head=12+10*16;
        b.position(head);
        for(String tag:List.of("head","hhea","maxp","OS/2","hmtx","cmap","loca","glyf","name","post")) {
            int start=b.position();
            switch(tag) {
                case "head" -> {
                    words(b,1,0,1,0,0,0,0x5f0f,0x3cf5,3,1200);
                    b.putLong(3786912000L).putLong(3786912000L);
                    words(b,96,-96,1056,864,0,3,2,0,0);
                }
                case "hhea" -> words(b,1,0,960,-240,0,1200,96,96,1056,1,0,0,0,0,0,0,0,3);
                case "maxp" -> words(b,1,0,4,44,4,0,0,2,0,0,0,0,0,0,0,0);
                case "OS/2" -> {
                    words(b,3,951,400,5,4);
                    b.position(start+42);
                    b.putInt(1).putInt(0x4000).putLong(0).putInt(0x3f3f3f3f);
                    words(b,0,32,0x2611,960,-240,0,960,240,0,0,0,0,0,0,0,32,0);
                }
                case "hmtx" -> words(b,1200,0,300,0,1152,96,96);
                case "cmap" -> words(b,0,2,0,3,0,20,3,1,0,20,4,40,0,6,4,1,2,
                    32,0x2611,0xffff,0,32,0x2610,0xffff,1-32,2-0x2610,1,0,0,0);
                case "loca" -> words(b,0,0,0,0,0);
                case "glyf" -> {
                    int offsets=directory.get("loca")[0];
                    glyph(b,false);
                    b.putShort(offsets+6,(short)((b.position()-start)/2));
                    glyph(b,true);
                    b.putShort(offsets+8,(short)((b.position()-start)/2));
                }
                case "name" -> names(b);
                case "post" -> {
                    words(b,2,0);
                    b.position(start+32);
                    words(b,4,0,3,258,259);
                    b.put((byte)9).put("unchecked".getBytes(US_ASCII)).put((byte)7).put("checked".getBytes(US_ASCII));
                }
            }
            directory.put(tag,new int[]{start,b.position()-start});
            b.position((b.position()+3)&~3);
        }
        int end=b.position();
        b.position(12);
        directory.forEach((tag,entry)->{
            int offset=entry[0], length=entry[1];
            b.put(tag.getBytes(US_ASCII)).putInt(sum(b,offset,offset+length)).putInt(offset).putInt(length);
        });
        b.putInt(head+8,0xb1b0afba-sum(b,0,end));
        return Arrays.copyOf(b.array(),end);
    }

    public static void main(String[] args) throws Exception {
        Path path=Files.createDirectories(Path.of("build/assets/fonts")).resolve("OrbitaNoteMarkers.ttf");
        Files.write(path,font());
        var font=java.awt.Font.createFont(java.awt.Font.TRUETYPE_FONT,path.toFile());
        if(!font.canDisplay(0x2610) || !font.canDisplay(0x2611)) throw new IOException("Missing marker");
    }
}
