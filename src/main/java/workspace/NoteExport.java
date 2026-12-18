package workspace;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import javafx.scene.control.Label;
import javafx.scene.image.ImageView;
import javafx.scene.input.DataFormat;

/** Export the document separately from its immutable local source. No attachment is executed. */
final class NoteExport {
    private NoteExport(){}
    static void export(NoteEditor editor,AcademicStore.Note note,Path profile,Path requested)throws IOException{
        Path target=requested.toAbsolutePath().normalize();Path parent=target.getParent();if(parent==null)throw new IOException("Выберите каталог экспорта");String file=target.getFileName().toString().toLowerCase(Locale.ROOT);
        Path temp=Files.createTempFile(parent,".orbita-note-",".part");Path resources=null;boolean success=false;
        try{
            if(file.endsWith(".html")||file.endsWith(".rtf")){try(var out=Files.newOutputStream(temp)){editor.getModel().write(new jfx.incubator.scene.control.richtext.StyleResolver(){
                    public jfx.incubator.scene.control.richtext.model.StyleAttributeMap resolveStyles(jfx.incubator.scene.control.richtext.model.StyleAttributeMap attrs){return attrs;}
                    public javafx.scene.image.WritableImage snapshot(javafx.scene.Node node){
                        // Export detached source content, not a skin snapshot of a hidden control.
                        if(node instanceof Label label&&label.getGraphic() instanceof ImageView view){var im=view.getImage();int w=(int)im.getWidth(),h=(int)im.getHeight();if(w<1||h<1||(long)w*h>4_000_000||im.getPixelReader()==null)throw new IllegalArgumentException("Изображение превышает лимит HTML-экспорта или недоступно");return new javafx.scene.image.WritableImage(im.getPixelReader(),w,h);}
                        throw new IllegalArgumentException("Неподдерживаемый встроенный объект HTML-экспорта");
                    }
                },file.endsWith(".html")?DataFormat.HTML:DataFormat.RTF,out);}}
            else if(file.endsWith(".md")){
                final Path[] folder={null};final int[] index={0};
                String body;
                try{body=editor.markdown(im->{try{if(folder[0]==null)folder[0]=Files.createTempDirectory(parent,"orbita-note-resources-");String name="image-"+(++index[0])+".png";if(im.getWidth()*im.getHeight()>4_000_000)throw new IOException("Изображение больше лимита безопасного экспорта PNG");var node=im.createNode();if(!(node instanceof Label label&&label.getGraphic() instanceof ImageView view))throw new IOException("Не удалось прочитать встроенное изображение");Files.write(folder[0].resolve(name),NoteEditor.png(view.getImage()),StandardOpenOption.CREATE_NEW);return "![Изображение]("+folder[0].getFileName()+"/"+name+")";}catch(IOException ex){throw new UncheckedIOException(ex);}});}catch(UncheckedIOException ex){resources=folder[0];throw ex.getCause();}
                resources=folder[0];StringBuilder output=new StringBuilder(body);if(!note.attachments().isEmpty()){if(resources==null)resources=Files.createTempDirectory(parent,"orbita-note-resources-");var assets=new NoteAssets(profile);output.append("\n\n## Вложения\n");int n=0;for(var asset:note.attachments()){String safeName="attachment-"+(++n)+"-"+WorkspaceRules.safeName(asset.name());Path dest=resources.resolve(safeName);assets.export(asset,dest);String relative=resources.getFileName()+"/"+safeName;output.append("- [").append(asset.name().replace("[","\\[").replace("]","\\]")).append("](").append(relative.replace(" ","%20").replace("(","%28").replace(")","%29")).append(")\n");}}Files.writeString(temp,output);
            }else Files.writeString(temp,editor.getText());
            try{Files.move(temp,target,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}catch(AtomicMoveNotSupportedException ex){Files.move(temp,target,StandardCopyOption.REPLACE_EXISTING);}success=true;
        }finally{Files.deleteIfExists(temp);if(!success&&resources!=null)try(var files=Files.walk(resources)){for(Path p:files.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}}
    }
}
