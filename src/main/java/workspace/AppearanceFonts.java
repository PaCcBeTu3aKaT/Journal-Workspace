package workspace;
import javafx.scene.text.Font;
import java.io.*;
import java.util.List;
/** Fonts are packaged with the application. No platform install is required. */
final class AppearanceFonts {
 private static boolean loaded;
 static String codeFamily(){return Font.getFamilies().contains("JetBrains Mono")?"JetBrains Mono":"Monospaced";}
 static void load(){if(loaded)return;for(String face:List.of("PTS55F.ttf","PTS56F.ttf","PTS75F.ttf","PTS76F.ttf","Tektur-Regular.ttf","Tektur-Medium.ttf","Tektur-SemiBold.ttf","Tektur-Bold.ttf","JetBrainsMono-Regular.otf","JetBrainsMono-Bold.otf","JetBrainsMono-Italic.otf","JetBrainsMono-BoldItalic.otf")){try(var in=AppearanceFonts.class.getResourceAsStream("fonts/"+face)){if(in==null||Font.loadFont(in,14)==null)throw new IOException("Font unavailable: "+face);}catch(IOException e){throw new UncheckedIOException(e);}}loaded=true;}
}
