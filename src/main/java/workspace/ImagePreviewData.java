package workspace;
import java.io.*;
import java.nio.file.*;
import javax.imageio.ImageIO;
import javax.imageio.stream.ImageInputStream;
/** Bounded image metadata inspection before JavaFX decodes the image. */
record ImagePreviewData(byte[] bytes,int width,int height,String format){
    static ImagePreviewData read(Path path)throws IOException{
        if(Files.size(path)>32L*1024*1024)throw new IOException("Изображение больше 32 МБ");
        byte[] bytes;try(var in=Files.newInputStream(path)){bytes=in.readNBytes(32*1024*1024+1);}if(bytes.length>32*1024*1024)throw new IOException("Изображение слишком большое");
        return inspect(bytes);
    }
    static ImagePreviewData inspect(byte[] bytes)throws IOException{
        if(bytes.length>32*1024*1024)throw new IOException("Изображение слишком большое");
        try(ImageInputStream stream=ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))){if(stream==null)throw new IOException("Изображение не распознано");var readers=ImageIO.getImageReaders(stream);if(!readers.hasNext())throw new IOException("Формат изображения не поддерживается");var reader=readers.next();try{reader.setInput(stream,true,true);int w=reader.getWidth(0),h=reader.getHeight(0);if(w<1||h<1||(long)w*h>40_000_000L)throw new IOException("Превышен лимит 40 мегапикселей");return new ImagePreviewData(bytes,w,h,reader.getFormatName());}finally{reader.dispose();}}
    }
}
