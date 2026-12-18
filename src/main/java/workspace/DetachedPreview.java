package workspace;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.layout.*;
/** Bounded read-only previews for remote and nested files; all temporary files removed before returning. */
final class DetachedPreview {
 static final int LIMIT=16*1024*1024;
 record Data(String name,Object content){}
 static String extension(String name){int n=name.lastIndexOf('.');return n<0?"":name.substring(n).toLowerCase(Locale.ROOT);}
 static boolean supports(String name){return Set.of(".pdf",".docx",".xlsx",".xls",".pptx",".png",".jpg",".jpeg",".gif",".bmp",".webp",".svg",".md",".txt",".csv",".py",".java",".js",".mjs",".json",".xml",".html",".css",".sql",".zip").contains(extension(name));}
 static Data read(String name,byte[] bytes)throws IOException{if(bytes.length>LIMIT)throw new IOException("Лимит предпросмотра 16 МиБ");String ext=extension(name);if(!supports(name))throw new IOException("Формат не поддерживается");if(Set.of(".png",".jpg",".jpeg",".gif",".bmp",".webp").contains(ext))return new Data(name,ImagePreviewData.inspect(bytes));Path path=Files.createTempFile("pw-detached-",ext);try{Files.write(path,bytes);Object content=switch(ext){case ".docx",".xlsx",".xls",".pptx"->OfficePreview.read(path,ext);case ".pdf"->PdfPreview.read(path,1);case ".svg"->SvgPreview.read(path);case ".md",".zip"->PreviewData.read(path,ext);default->TextPreviewView.Data.read(path);};return new Data(name,content);}finally{Files.deleteIfExists(path);}}
 static Node view(Data data){Object c=data.content();if(c instanceof OfficePreview.Document office)return OfficePreviewView.create(office);if(c instanceof SvgPreview.Data svg)return new SvgPreviewView(svg);if(c instanceof ImagePreviewData img)return new ImagePreviewView(new Image(new ByteArrayInputStream(img.bytes()),1600,1200,true,true));if(c instanceof PdfPreview.Page page){ImageViewport viewport=new ImageViewport();viewport.image(new Image(new ByteArrayInputStream(page.png())));BorderPane pane=new BorderPane(viewport);pane.setBottom(new VBox(4,PreviewControls.zoom(viewport),new Label("Страница 1 из "+page.count()+" • для полного просмотра извлеките или скачайте файл")));return pane;}if(c instanceof TextPreviewView.Data text)return new TextPreviewView(text);if(extension(data.name()).equals(".md")){ScrollPane scroll=new ScrollPane(MarkdownPreview.render((String)c));scroll.setFitToWidth(true);return scroll;}TextArea text=new TextArea((String)c);text.setEditable(false);return text;}
}
