package workspace;

import java.util.Locale;

/** sRGB / OKLab conversion; gamut mapping reduces chroma at fixed hue and lightness.
 * Reference: https://www.w3.org/TR/css-color-4/#color-conversion-code */
final class ColorScience {
    private ColorScience() {}
    record Lch(double lightness, double chroma, double hue) {}
    static Lch fromHex(String hex) {
        if (hex == null || !hex.matches("#[0-9a-fA-F]{6}")) throw new IllegalArgumentException("Ожидается цвет #RRGGBB");
        double r=linear(Integer.parseInt(hex.substring(1,3),16)/255.0), g=linear(Integer.parseInt(hex.substring(3,5),16)/255.0), b=linear(Integer.parseInt(hex.substring(5,7),16)/255.0);
        double l=Math.cbrt(.4122214708*r+.5363325363*g+.0514459929*b), m=Math.cbrt(.2119034982*r+.6806995451*g+.1073969566*b), s=Math.cbrt(.0883024619*r+.2817188376*g+.6299787005*b);
        double L=.2104542553*l+.7936177850*m-.0040720468*s, a=1.9779984951*l-2.4285922050*m+.4505937099*s, z=.0259040371*l+.7827717662*m-.8086757660*s;
        return new Lch(L,Math.hypot(a,z),Math.atan2(z,a));
    }
    private static double linear(double v){return v<=.04045?v/12.92:Math.pow((v+.055)/1.055,2.4);}
    private static double gamma(double v){return v<=.0031308?12.92*v:1.055*Math.pow(v,1/2.4)-.055;}
    private static double cube(double v){return v*v*v;}
    private static double[] rgb(double L,double C,double h){
        double a=C*Math.cos(h), b=C*Math.sin(h);
        double l=cube(L+.3963377774*a+.2158037573*b), m=cube(L-.1055613458*a-.0638541728*b), s=cube(L-.0894841775*a-1.2914855480*b);
        return new double[]{4.0767416621*l-3.3077115913*m+.2309699292*s,-1.2684380046*l+2.6097574011*m-.3413193965*s,-.0041960863*l-.7034186147*m+1.7076147010*s};
    }
    private static boolean inGamut(double[] a){for(double v:a)if(v< -1e-8||v>1+1e-8)return false;return true;}
    static String hex(double L,double C,double h){
        if(L<=0)return "#000000";if(L>=1)return "#ffffff";
        double[] a=rgb(L,C,h);
        if(!inGamut(a)){double lo=0,hi=C;for(int i=0;i<24;i++){double mid=(lo+hi)/2;if(inGamut(rgb(L,mid,h)))lo=mid;else hi=mid;}a=rgb(L,lo,h);}
        return String.format(Locale.ROOT,"#%02x%02x%02x",channel(a[0]),channel(a[1]),channel(a[2]));
    }
    private static int channel(double v){return (int)Math.round(255*gamma(Math.clamp(v,0,1)));}
    static String readable(double L,double C,double hue,boolean dark,double minimum,String... backgrounds){
        for(int i=0;i<=100;i++){
            double candidate=Math.clamp(L+(dark?1:-1)*i*.01,0,1);
            String result=hex(candidate,C,hue);
            boolean good=true;for(String bg:backgrounds)if(Theme.contrast(result,bg)<minimum){good=false;break;}
            if(good)return result;
        }
        throw new IllegalArgumentException("Невозможно обеспечить контраст палитры");
    }
}
