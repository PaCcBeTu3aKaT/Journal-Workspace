import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.GZIPInputStream;
import javax.imageio.ImageIO;

/** Verify generated resources without writing into src or packaging. */
public class VerifyAssets {
    private static final Path OUTPUT=Path.of("build/assets");
    private static final Path ORIGINAL=Path.of("src/main/resources/workspace");

    private static void compare(Path relative) throws IOException {
        boolean gzip=relative.toString().endsWith(".gz");
        try(var a=Files.newInputStream(OUTPUT.resolve(relative));
            var b=Files.newInputStream(ORIGINAL.resolve(relative));
            var left=gzip?new GZIPInputStream(a):a;
            var right=gzip?new GZIPInputStream(b):b) {
            if(!Arrays.equals(left.readAllBytes(),right.readAllBytes()))
                throw new IOException("Resource changed: "+relative);
        }
        System.out.println("OK "+relative);
    }

    private static void checkLogo(String name) throws IOException {
        Path dir=OUTPUT.resolve("brand");
        byte[] raw=Files.readAllBytes(dir.resolve("pw-"+name+".ico"));
        var index=ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
        if(index.getInt()!=65536 || index.getShort()!=7) throw new IOException("Invalid ICO header");
        for(int size:new int[]{16,24,32,48,64,128,256}) {
            if(index.get()!=(byte)size || index.get()!=(byte)size || index.getShort()!=0 ||
                index.getShort()!=1 || index.getShort()!=32) throw new IOException("Invalid ICO entry");
            int length=index.getInt(), offset=index.getInt();
            var png=Files.readAllBytes(dir.resolve(name+"-"+size+".png"));
            if(!Arrays.equals(raw,offset,offset+length,png,0,png.length)) throw new IOException("ICO mismatch");
            var image=ImageIO.read(new ByteArrayInputStream(png));
            if(image==null || image.getWidth()!=size || image.getHeight()!=size ||
                (image.getRGB(0,0)>>>24)!=0 || (image.getRGB(size/2,size/2)>>>24)!=255)
                throw new IOException("Invalid PNG "+name+" "+size);
        }
        System.out.println("OK "+name+" ICO + PNG");
    }

    public static void main(String[] args) throws IOException {
        compare(Path.of("fonts/OrbitaNoteMarkers.ttf"));
        compare(Path.of("iconpacks/sovietwave.tsv.gz"));
        try(var entries=Files.list(OUTPUT.resolve("iconpacks"))) {
            for(var p:entries.toList()) if(!p.endsWith("sovietwave.tsv.gz")) compare(OUTPUT.relativize(p));
        }
        checkLogo("classic");
        checkLogo("sovietwave");
    }
}
