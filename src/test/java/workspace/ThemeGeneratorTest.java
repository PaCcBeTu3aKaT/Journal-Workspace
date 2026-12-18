package workspace;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import java.util.prefs.Preferences;
class ThemeGeneratorTest {
    private static void contrast(Theme t,double min){for(String fg:List.of(t.text(),t.muted(),t.accent()))for(String bg:List.of(t.background(),t.sidebar(),t.surface()))assertTrue(Theme.contrast(fg,bg)>=min,t.name()+" "+fg+" / "+bg);}
    @Test void allPresets(){assertEquals(11,BuiltInThemes.ALL.size());for(var t:BuiltInThemes.ALL)contrast(t,4.5);assertEquals(Theme.GRAPHITE,BuiltInThemes.ALL.getFirst());}
    @Test void extremeAndRandomColors()throws Exception{
        List<String> seeds=new ArrayList<>(List.of("#000000","#ffffff","#ff0000","#00ff00","#0000ff","#ffff00","#00ffff","#ff00ff","#d89c65","#a3d65c","#888888"));Random r=new Random(731);for(int i=0;i<64;i++)seeds.add(String.format("#%06x",r.nextInt(0x1000000)));
        for(String seed:seeds)for(boolean dark:new boolean[]{false,true})for(boolean high:new boolean[]{false,true})for(boolean accentOnly:new boolean[]{false,true})for(int strength:new int[]{0,35,100}){Theme t=ThemeGenerator.generate(seed,dark,strength,accentOnly,high,6,14);contrast(t,high?7:4.5);assertEquals(t,Theme.parse(t.json()));if(accentOnly){Theme base=dark?Theme.GRAPHITE:Theme.LIGHT;assertEquals(base.background(),t.background());assertEquals(base.sidebar(),t.sidebar());assertEquals(base.surface(),t.surface());}}
    }
    @Test void hueAndIntensityMatter(){Theme a=ThemeGenerator.generate("#ff0000",true,90,false,false,6,14),b=ThemeGenerator.generate("#00ff00",true,90,false,false,6,14);assertNotEquals(a.background(),b.background());assertNotEquals(a.accent(),b.accent());assertNotEquals(a.surface(),ThemeGenerator.generate("#ff0000",true,10,false,false,6,14).surface());}
    @Test void colorRoundTrip(){for(String s:List.of("#000000","#ffffff","#ff0000","#00ff00","#0000ff","#d89c65","#a3d65c","#888888")){var c=ColorScience.fromHex(s);assertEquals(s,ColorScience.hex(c.lightness(),c.chroma(),c.hue()));}}
    @Test void invalidSeed(){assertThrows(IllegalArgumentException.class,()->ThemeGenerator.generate("red",true,35,false,false,6,14));assertThrows(IllegalArgumentException.class,()->ThemeGenerator.generate("#00ff00",true,-1,false,false,6,14));}
    @Test void personalCollection()throws Exception{Preferences p=Preferences.userRoot().node("jw-test-"+UUID.randomUUID());try{var r=new ThemeRepository(p);var t=r.save("Мой цвет",Theme.GRAPHITE);assertEquals(t,new ThemeRepository(p).all().get("Мой цвет"));r.save("мой цвет",Theme.LIGHT);assertEquals(1,r.all().size());r.remove("МОЙ ЦВЕТ");assertTrue(r.all().isEmpty());}finally{p.removeNode();}}
}
