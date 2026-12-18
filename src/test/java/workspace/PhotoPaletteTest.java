package workspace;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.awt.*;import java.awt.image.BufferedImage;import java.nio.file.*;import javax.imageio.ImageIO;
import static org.junit.jupiter.api.Assertions.*;
class PhotoPaletteTest {
 @TempDir Path temp;
 @Test void exactPaletteAndGeneratorContrast()throws Exception {BufferedImage img=new BufferedImage(120,80,BufferedImage.TYPE_INT_ARGB);var g=img.createGraphics();g.setColor(new Color(34,80,92));g.fillRect(0,0,90,80);g.setColor(new Color(211,147,74));g.fillRect(90,0,30,80);g.dispose();Path photo=temp.resolve("фото.png");ImageIO.write(img,"PNG",photo.toFile());var colors=PhotoPalette.extract(photo);assertEquals(2,colors.size());assertEquals("#22505c",colors.getFirst().hex());assertEquals(.75,colors.getFirst().fraction(),.01);assertEquals(colors,PhotoPalette.extract(photo));for(boolean dark:new boolean[]{false,true}){var theme=ThemeGenerator.generate(PhotoPalette.recommended(colors),dark,70,false,true,6,14);for(String fg:java.util.List.of(theme.text(),theme.muted(),theme.accent()))for(String bg:java.util.List.of(theme.background(),theme.sidebar(),theme.surface()))assertTrue(Theme.contrast(fg,bg)>=7);}}
 @Test void transparentImageRejected()throws Exception{var i=new BufferedImage(10,10,BufferedImage.TYPE_INT_ARGB);assertThrows(java.io.IOException.class,()->PhotoPalette.extract(i));}
 @Test void invalidImageRejected()throws Exception{Path p=Files.writeString(temp.resolve("bad.png"),"not an image");assertThrows(java.io.IOException.class,()->PhotoPalette.extract(p));}
}
