package workspace;
import java.util.*;
import java.util.regex.*;
/** Logical selection and matching over PDFBox positions in page coordinates. */
final class PdfGlyphSelection {
    record Text(String value,List<Integer> indices){}
    static Text text(List<PdfPreview.Glyph> glyphs){StringBuilder text=new StringBuilder();List<Integer> indices=new ArrayList<>();PdfPreview.Glyph prev=null;for(int i=0;i<glyphs.size();i++){var g=glyphs.get(i);if(prev!=null){double dy=Math.abs(g.y()-prev.y());boolean newline=dy>Math.max(g.h(),prev.h())*.8;boolean gap=g.x()-(prev.x()+prev.w())>Math.max(.001,Math.min(g.w(),prev.w())*.28);if(newline||gap){text.append(newline?'\n':' ');indices.add(-1);}}text.append(g.text());for(int j=0;j<g.text().length();j++)indices.add(i);prev=g;}return new Text(text.toString(),List.copyOf(indices));}
    static String selected(List<PdfPreview.Glyph> glyphs,int a,int b){if(a<0||b<0||glyphs.isEmpty())return "";return text(glyphs.subList(Math.min(a,b),Math.min(glyphs.size(),Math.max(a,b)+1))).value();}
    static Set<Integer> matches(List<PdfPreview.Glyph> glyphs,String query){if(query==null||query.isBlank())return Set.of();var t=text(glyphs);var m=Pattern.compile(Pattern.quote(query),Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE).matcher(t.value());Set<Integer> hits=new HashSet<>();while(m.find())for(int i=m.start();i<m.end();i++){int n=t.indices().get(i);if(n>=0)hits.add(n);}return hits;}
    static int nearest(List<PdfPreview.Glyph> glyphs,double x,double y){int best=-1;double distance=Double.MAX_VALUE;for(int i=0;i<glyphs.size();i++){var g=glyphs.get(i);double dx=Math.max(0,Math.max(g.x()-x,x-g.x()-g.w())),dy=Math.max(0,Math.max(g.y()-y,y-g.y()-g.h()));double d=dx*dx+dy*dy*4;if(d<distance){distance=d;best=i;}}return best;}
}
