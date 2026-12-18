package workspace;

import javax.imageio.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** Deterministic local image sampling and OKLab clustering. No network, no AI. */
final class PhotoPalette {
    record Swatch(String hex,double fraction) {}
    private record Point(double l,double a,double b) {
        double distance(Point p){double x=l-p.l,y=a-p.a,z=b-p.b;return x*x+y*y+z*z;}
        String hex(){return ColorScience.hex(l,Math.hypot(a,b),Math.atan2(b,a));}
    }
    private PhotoPalette(){}
    static BufferedImage decode(Path file,int maxSide)throws IOException {
        if(!Files.isRegularFile(file)||Files.size(file)>50L*1024*1024)throw new IOException("Изображение недоступно или больше 50 МБ");
        try(var in=ImageIO.createImageInputStream(file.toFile())){
            if(in==null)throw new IOException("Изображение недоступно");var readers=ImageIO.getImageReaders(in);if(!readers.hasNext())throw new IOException("Неизвестный формат изображения");var reader=readers.next();
            try{reader.setInput(in,true,true);int w=reader.getWidth(0),h=reader.getHeight(0);if(w<=0||h<=0||(long)w*h>200_000_000L)throw new IOException("Слишком большое изображение");var p=reader.getDefaultReadParam();int step=Math.max(1,(Math.max(w,h)+maxSide-1)/maxSide);p.setSourceSubsampling(step,step,0,0);return reader.read(0,p);}finally{reader.dispose();}
        }
    }
    static List<Swatch> extract(Path file)throws IOException{return extract(decode(file,128));}
    static List<Swatch> extract(BufferedImage image)throws IOException{
        int step=Math.max(1,(Math.max(image.getWidth(),image.getHeight())+127)/128);List<Point> pixels=new ArrayList<>();Map<Integer,Point> converted=new HashMap<>();
        for(int y=0;y<image.getHeight();y+=step)for(int x=0;x<image.getWidth();x+=step){if(Thread.currentThread().isInterrupted())throw new IOException("Анализ фотографии отменён");int argb=image.getRGB(x,y);if((argb>>>24)<128)continue;int rgb=argb&0xffffff;pixels.add(converted.computeIfAbsent(rgb,k->{var c=ColorScience.fromHex(String.format(Locale.ROOT,"#%06x",k));return new Point(c.lightness(),c.chroma()*Math.cos(c.hue()),c.chroma()*Math.sin(c.hue()));}));}
        if(pixels.isEmpty())throw new IOException("Нет непрозрачных пикселей");int k=Math.min(6,converted.size());List<Point> centers=new ArrayList<>();Point mean=new Point(pixels.stream().mapToDouble(Point::l).average().orElse(0),pixels.stream().mapToDouble(Point::a).average().orElse(0),pixels.stream().mapToDouble(Point::b).average().orElse(0));centers.add(pixels.stream().min(Comparator.comparingDouble(p->p.distance(mean))).orElseThrow());
        while(centers.size()<k){Point farthest=null;double far=-1;for(Point p:pixels){double d=centers.stream().mapToDouble(p::distance).min().orElse(0);if(d>far){far=d;farthest=p;}}if(far<1e-8)break;centers.add(farthest);}k=centers.size();int[] counts=new int[k];
        for(int round=0;round<18;round++){Arrays.fill(counts,0);double[][] sums=new double[k][3];for(Point p:pixels){int best=0;double distance=Double.POSITIVE_INFINITY;for(int j=0;j<k;j++){double d=p.distance(centers.get(j));if(d<distance){distance=d;best=j;}}counts[best]++;sums[best][0]+=p.l;sums[best][1]+=p.a;sums[best][2]+=p.b;}double movement=0;for(int j=0;j<k;j++)if(counts[j]>0){Point next=new Point(sums[j][0]/counts[j],sums[j][1]/counts[j],sums[j][2]/counts[j]);movement+=next.distance(centers.get(j));centers.set(j,next);}if(movement<1e-8)break;}
        List<Swatch> out=new ArrayList<>();for(int j=0;j<k;j++)if(counts[j]>0)out.add(new Swatch(centers.get(j).hex(),(double)counts[j]/pixels.size()));out.sort(Comparator.comparingDouble(Swatch::fraction).reversed().thenComparing(Swatch::hex));return List.copyOf(out);
    }
    static String recommended(List<Swatch> colors){return colors.stream().max(Comparator.comparingDouble(s->{var c=ColorScience.fromHex(s.hex());return Math.sqrt(s.fraction())*(.015+c.chroma())*(.45+Math.min(c.lightness(),1-c.lightness()));})).orElseThrow().hex();}
}
