package workspace;

/** Deterministic local palette generation. No JavaFX or network dependency. */
final class ThemeGenerator {
    private ThemeGenerator() {}
    static Theme generate(String seed, boolean dark, int intensity, boolean accentOnly, boolean highContrast, int radius, int fontSize) {
        if(intensity<0||intensity>100)throw new IllegalArgumentException("Интенсивность: 0–100");
        var c=ColorScience.fromHex(seed);
        double hue=c.hue(), chroma=Math.min(.25,c.chroma()), strength=intensity/100.0;
        double tint=accentOnly?0:chroma*strength;
        Theme base=dark?Theme.GRAPHITE:Theme.LIGHT;
        String bg=accentOnly||intensity==0?base.background():ColorScience.hex(dark?.217:.978,tint*.28,hue);
        String side=accentOnly||intensity==0?base.sidebar():ColorScience.hex(dark?.18:.938,tint*.32,hue);
        String surface=accentOnly||intensity==0?base.surface():ColorScience.hex(dark?.30:.897,tint*.50,hue);
        double minimum=highContrast?7:4.5;
        String text=accentOnly&&!highContrast?base.text():ColorScience.readable(dark?.96:.22,tint*.07,hue,dark,minimum,bg,side,surface);
        String muted=accentOnly&&!highContrast?base.muted():ColorScience.readable(dark?.78:.43,tint*.15,hue,dark,minimum,bg,side,surface);
        String accent=ColorScience.readable(dark?.84:.40,chroma*(.35+.65*strength),hue,dark,minimum,bg,side,surface);
        return new Theme(1,"Цвет "+seed.toUpperCase(java.util.Locale.ROOT),bg,side,surface,text,muted,accent,radius,fontSize);
    }
}
