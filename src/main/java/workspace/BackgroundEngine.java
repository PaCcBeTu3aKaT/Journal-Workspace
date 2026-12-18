package workspace;

import java.awt.*;
import java.awt.image.*;
import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.prefs.Preferences;
import javax.imageio.ImageIO;
import com.fasterxml.jackson.databind.ObjectMapper;

/** Bounded, local image assets; the rendered background retains readable theme colors. */
final class BackgroundEngine {
    enum Area { WINDOW, TITLE, SIDEBAR, TOOLBAR, WORKSPACE, STATUS, PLAN, TASKS, CALENDAR, NOTES, FILES, RECENT, GITHUB, DOWNLOADS, SETTINGS, EDITOR, TERMINAL, DIALOG, LOGIN }
    record Spec(String asset,int blur,int darkness,int saturation,int photoOpacity,int zoom,int x,int y){
        Spec {if(asset==null||!asset.matches("[0-9a-f]{64}")||blur<0||blur>20||darkness<0||darkness>90||saturation<0||saturation>150||photoOpacity<0||photoOpacity>100||zoom<100||zoom>200||x<0||x>100||y<0||y>100)throw new IllegalArgumentException("Некорректные параметры фона");}
    }
    record Snapshot(boolean unified,Map<Area,Spec> specs,Map<Area,Integer> controls,Boolean autoContrast){
        Snapshot(boolean unified,Map<Area,Spec> specs,Map<Area,Integer> controls){this(unified,specs,controls,true);}
        Snapshot{specs=Map.copyOf(specs);controls=Map.copyOf(controls);if(controls.values().stream().anyMatch(v->v<0||v>100))throw new IllegalArgumentException("Некорректная прозрачность");}
    }
    Snapshot snapshot(){Map<Area,Integer> controls=new EnumMap<>(Area.class);for(Area a:Area.values())controls.put(a,controlsOpacity(a));return new Snapshot(unified(),settings(),controls,autoContrast());}
    void restore(Snapshot s)throws IOException{for(Spec spec:s.specs().values())if(!Files.isRegularFile(asset(spec.asset()),LinkOption.NOFOLLOW_LINKS))throw new IOException("Фотография сохранённой темы недоступна");for(Area a:Area.values()){save(a,s.specs().get(a));controlsOpacity(a,s.controls().getOrDefault(a,100));}unified(s.unified());autoContrast(!Boolean.FALSE.equals(s.autoContrast()));}
    private static final ObjectMapper JSON=new ObjectMapper();
    private final Path assets;
    private final Preferences prefs;
    BackgroundEngine(Path home,Preferences prefs){assets=home.resolve(".journal-workspace").resolve("appearance-backgrounds");this.prefs=prefs.node("backgrounds.v1");}
    String importImage(Path source)throws IOException {
        BufferedImage image=PhotoPalette.decode(source,1400);BufferedImage rgb=new BufferedImage(image.getWidth(),image.getHeight(),BufferedImage.TYPE_INT_RGB);Graphics2D g=rgb.createGraphics();g.setColor(Color.BLACK);g.fillRect(0,0,rgb.getWidth(),rgb.getHeight());g.drawImage(image,0,0,null);g.dispose();ByteArrayOutputStream bytes=new ByteArrayOutputStream();if(!ImageIO.write(rgb,"png",bytes))throw new IOException("PNG encoder unavailable");byte[] data=bytes.toByteArray();String hash;
        try{hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));}catch(java.security.NoSuchAlgorithmException e){throw new AssertionError(e);}
        Files.createDirectories(assets);Path out=asset(hash);if(!Files.exists(out,LinkOption.NOFOLLOW_LINKS)){Path temp=Files.createTempFile(assets,"image-",".tmp");try{Files.write(temp,data);try{Files.move(temp,out,StandardCopyOption.ATOMIC_MOVE);}catch(AtomicMoveNotSupportedException ex){Files.move(temp,out);}catch(FileAlreadyExistsException ignored){}}finally{Files.deleteIfExists(temp);}}return hash;
    }
    Path asset(String hash)throws IOException{if(hash==null||!hash.matches("[0-9a-f]{64}"))throw new IOException("Недопустимый идентификатор изображения");return assets.resolve(hash+".png");}
    Map<Area,Spec> settings(){Map<Area,Spec> map=new EnumMap<>(Area.class);for(Area a:Area.values())try{String value=prefs.get(a.name(),"");if(!value.isBlank())map.put(a,JSON.readValue(value,Spec.class));}catch(Exception ignored){}return map;}
    boolean autoContrast(){return prefs.getBoolean("autoContrast",true);}
    void autoContrast(boolean value){prefs.putBoolean("autoContrast",value);}
    boolean unified(){return prefs.getBoolean("unified",settings().size()==1&&settings().containsKey(Area.WINDOW));}
    void unified(boolean value){prefs.putBoolean("unified",value);}
    Map<Area,Spec> activeSettings(){Map<Area,Spec> result=settings();if(unified())result.keySet().removeIf(a->a!=Area.WINDOW);else result.remove(Area.WINDOW);return result;}
    int controlsOpacity(Area area){return Math.clamp(prefs.getInt("controls."+area.name(),100),0,100);}
    void controlsOpacity(Area area,int value){prefs.putInt("controls."+area.name(),Math.clamp(value,0,100));}
    void save(Area area,Spec spec)throws IOException{if(spec==null)prefs.remove(area.name());else{if(!Files.isRegularFile(asset(spec.asset()),LinkOption.NOFOLLOW_LINKS))throw new IOException("Фотография недоступна");prefs.put(area.name(),JSON.writeValueAsString(spec));}}
    BufferedImage render(Spec spec,Theme theme,String base)throws IOException{return render(spec,theme,base,autoContrast());}
    BufferedImage render(Spec spec,Theme theme,String base,boolean correct)throws IOException{return render(PhotoPalette.decode(asset(spec.asset()),1400),spec,theme,base,correct);}
    static BufferedImage render(BufferedImage source,Spec spec,Theme theme,String base)throws IOException {return render(source,spec,theme,base,true);}
    static BufferedImage render(BufferedImage source,Spec spec,Theme theme,String base,boolean autoContrast)throws IOException {
        int w=source.getWidth(),h=source.getHeight();int cw=Math.max(1,w*100/spec.zoom()),ch=Math.max(1,h*100/spec.zoom());int sx=(w-cw)*spec.x()/100,sy=(h-ch)*spec.y()/100;
        BufferedImage out=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);Graphics2D g=out.createGraphics();g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);g.drawImage(source,0,0,w,h,sx,sy,sx+cw,sy+ch,null);g.dispose();
        if(spec.blur()>0){int radius=Math.min(20,Math.min(w,h)/4);radius=Math.min(radius,spec.blur());if(radius>0){float[] kernel=new float[2*radius+1];Arrays.fill(kernel,1f/kernel.length);out=new ConvolveOp(new Kernel(kernel.length,1,kernel),ConvolveOp.EDGE_NO_OP,null).filter(out,null);out=new ConvolveOp(new Kernel(1,kernel.length,kernel),ConvolveOp.EDGE_NO_OP,null).filter(out,null);}}
        int br=Integer.parseInt(base.substring(1,3),16),bg=Integer.parseInt(base.substring(3,5),16),bb=Integer.parseInt(base.substring(5,7),16);double text=lum(Integer.parseInt(theme.text().substring(1),16)),muted=lum(Integer.parseInt(theme.muted().substring(1),16));double strength=spec.photoOpacity()/100.,saturation=spec.saturation()/100.,dark=1-spec.darkness()/100.;
        // A single contrast correction for the entire image. Per-pixel opacity thresholds
        // produce visible bands and stains when the photo has areas of different brightness.
        int[] pixels=out.getRGB(0,0,w,h,null,0,w);int[] lo={255,255,255},hi={0,0,0};
        for(int i=0;i<pixels.length;i++){if((i&8191)==0&&Thread.currentThread().isInterrupted())throw new IOException("Обработка фона отменена");int p=pixels[i];double r=(p>>16)&255,gg=(p>>8)&255,b=p&255,gray=.2126*r+.7152*gg+.0722*b;int rr=(int)Math.round(Math.clamp((gray+(r-gray)*saturation)*dark,0,255)),g2=(int)Math.round(Math.clamp((gray+(gg-gray)*saturation)*dark,0,255)),bb2=(int)Math.round(Math.clamp((gray+(b-gray)*saturation)*dark,0,255));lo[0]=Math.min(lo[0],rr);lo[1]=Math.min(lo[1],g2);lo[2]=Math.min(lo[2],bb2);hi[0]=Math.max(hi[0],rr);hi[1]=Math.max(hi[1],g2);hi[2]=Math.max(hi[2],bb2);pixels[i]=(rr<<16)|(g2<<8)|bb2;}
        int lower=(lo[0]<<16)|(lo[1]<<8)|lo[2],upper=(hi[0]<<16)|(hi[1]<<8)|hi[2],baseRgb=(br<<16)|(bg<<8)|bb;
        double alpha=strength;if(autoContrast&&!safeRange(lower,upper,baseRgb,alpha,text,muted)){double low=0,high=alpha;for(int j=0;j<20;j++){double middle=(low+high)/2;if(safeRange(lower,upper,baseRgb,middle,text,muted))low=middle;else high=middle;}alpha=low;}
        for(int i=0;i<pixels.length;i++){if((i&8191)==0&&Thread.currentThread().isInterrupted())throw new IOException("Обработка фона отменена");pixels[i]=0xff000000|blend(baseRgb,pixels[i],alpha);}out.setRGB(0,0,w,h,pixels,0,w);return out;
    }
    private static int blend(int base,int photo,double alpha){int out=0;for(int shift=16;shift>=0;shift-=8){int a=(base>>shift)&255,b=(photo>>shift)&255;out|=((int)Math.round(a+(b-a)*alpha))<<shift;}return out;}
    private static boolean safeRange(int lower,int upper,int base,double alpha,double text,double muted){double a=lum(blend(base,lower,alpha)),b=lum(blend(base,upper,alpha));return rangeContrast(a,b,text)>=4.5&&rangeContrast(a,b,muted)>=4.5;}
    private static double rangeContrast(double a,double b,double text){return a<=text&&text<=b?1:Math.min(ratio(a,text),ratio(b,text));}
    private static final double[] LINEAR=new double[256];static{for(int i=0;i<256;i++){double v=i/255.;LINEAR[i]=v<=.04045?v/12.92:Math.pow((v+.055)/1.055,2.4);}}
    private static double lum(int p){return .2126*LINEAR[(p>>16)&255]+.7152*LINEAR[(p>>8)&255]+.0722*LINEAR[p&255];}
    private static double ratio(double a,double b){return (Math.max(a,b)+.05)/(Math.min(a,b)+.05);}
    static byte[] png(BufferedImage image)throws IOException{ByteArrayOutputStream out=new ByteArrayOutputStream();if(!ImageIO.write(image,"png",out))throw new IOException("PNG encoder unavailable");return out.toByteArray();}
}
