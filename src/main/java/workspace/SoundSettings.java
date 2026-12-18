package workspace;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.prefs.Preferences;
import static workspace.NotificationSounds.*;

/** Persistent integer controls; old JW switches remain readable until explicitly changed. */
final class SoundSettings {
    private final Preferences p;
    SoundSettings(Preferences p){this.p=p;if(!p.getBoolean("audio.migrated",false)){if(!p.getBoolean("sounds",true))p.putBoolean("audio.quiet",true);p.putBoolean("sounds",true);p.putBoolean("audio.migrated",true);}}
    static int clamp(int n){return Math.clamp(n,0,100);}
    boolean enabled(){return p.getBoolean("sounds",true)&&!p.getBoolean("audio.quiet",false);}
    boolean quiet(){return p.getBoolean("audio.quiet",false);}
    void quiet(boolean value){p.putBoolean("audio.quiet",value);}
    int master(){return clamp((int)Math.round(p.getDouble("volume",35)));}
    void master(int n){p.putInt("volume",clamp(n));if(n>0)p.putBoolean("sounds",true);}
    int category(Category c){return clamp(p.getInt("audio.category."+c.name(),100));}
    void category(Category c,int n){p.putInt("audio.category."+c.name(),clamp(n));}
    int volume(Event e){int fallback=e.defaultVolume;String legacy=switch(e){case DOWNLOAD_COMPLETE->"soundDownload";case OPERATION_ERROR->"soundError";case COPY,ARCHIVE,NEW_TASK,REMINDER,NOTIFICATION->"sound."+e.name();default->null;};if(legacy!=null&&!p.getBoolean(legacy,true))fallback=0;return clamp(p.getInt("audio.volume."+e.id(),fallback));}
    void volume(Event e,int n){p.putInt("audio.volume."+e.id(),clamp(n));}
    Variant pack(){return parse(p.get("audio.pack","CLASSIC"));}
    Variant variant(Event e){return parse(p.get("audio.variant."+e.id(),pack().name()));}
    boolean hasOverride(Event e){return p.get("audio.variant."+e.id(),null)!=null;}
    private static Variant parse(String s){try{return Variant.valueOf(s);}catch(IllegalArgumentException ex){return Variant.CLASSIC;}}
    void pack(Variant v){p.put("audio.pack",v.name());}
    void variant(Event e,Variant v){if(v==null)p.remove("audio.variant."+e.id());else p.put("audio.variant."+e.id(),v.name());}
    double gain(Event e){return enabled()?master()*category(e.category)*volume(e)/1_000_000d:0;}
    private Path assets(){return Path.of(System.getProperty("user.home"),".personal-workspace-audio").toAbsolutePath().normalize();}
    Path custom(Event e){String file=p.get("audio.custom."+e.id(),"");if(!file.matches("[a-f0-9]{64}\\.wav"))return null;Path path=assets().resolve(file);return Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS)?path:null;}
    void importWav(Event e,Path from)throws Exception{if(Files.size(from)>3_000_000)throw new IOException("WAV слишком большой");byte[] bytes=Files.readAllBytes(from);NotificationSounds.read(new ByteArrayInputStream(bytes));String hash=HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));Path dir=assets();Files.createDirectories(dir);Path target=dir.resolve(hash+".wav");Path temp=Files.createTempFile(dir,"import-",".tmp");try{Files.write(temp,bytes);Files.move(temp,target,StandardCopyOption.REPLACE_EXISTING);p.put("audio.custom."+e.id(),target.getFileName().toString());}finally{Files.deleteIfExists(temp);}}
    void clearCustom(Event e){p.remove("audio.custom."+e.id());}
    void reset(){master(35);quiet(false);pack(Variant.CLASSIC);for(Category c:Category.values())category(c,100);for(Event e:Event.values()){volume(e,e.defaultVolume);variant(e,null);clearCustom(e);}}
    Properties snapshot(){Properties out=new Properties();out.setProperty("master",Integer.toString(master()));out.setProperty("pack",pack().name());out.setProperty("quiet",Boolean.toString(quiet()));for(Category c:Category.values())out.setProperty("category."+c.name(),Integer.toString(category(c)));for(Event e:Event.values()){out.setProperty("volume."+e.id(),Integer.toString(volume(e)));out.setProperty("variant."+e.id(),hasOverride(e)?variant(e).name():"INHERIT");}return out;}
    void restore(Properties values){int m=number(values,"master");Variant v=Variant.valueOf(values.getProperty("pack"));String q=values.getProperty("quiet");if(!Set.of("true","false").contains(q))throw new IllegalArgumentException("quiet");EnumMap<Category,Integer> cats=new EnumMap<>(Category.class);EnumMap<Event,Integer> volumes=new EnumMap<>(Event.class);EnumMap<Event,Variant> variants=new EnumMap<>(Event.class);for(Category c:Category.values())cats.put(c,number(values,"category."+c.name()));for(Event e:Event.values()){volumes.put(e,number(values,"volume."+e.id()));String choice=values.getProperty("variant."+e.id());variants.put(e,"INHERIT".equals(choice)?null:Variant.valueOf(choice));}master(m);pack(v);quiet(Boolean.parseBoolean(q));cats.forEach(this::category);volumes.forEach(this::volume);variants.forEach(this::variant);}
    private static int number(Properties p,String key){int n=Integer.parseInt(p.getProperty(key));if(n<0||n>100)throw new IllegalArgumentException(key);return n;}
}
