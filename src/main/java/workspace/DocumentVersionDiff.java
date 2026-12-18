package workspace;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;
import org.apache.poi.xwpf.usermodel.*;
import org.apache.poi.xssf.usermodel.*;
import org.apache.poi.xslf.usermodel.*;
import org.apache.poi.ss.usermodel.*;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.rendering.ImageType;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.nio.ByteBuffer;


/** Read-only, bounded content comparison; never modifies the historical objects. */
final class DocumentVersionDiff {
    private static final Set<String> EXT=Set.of("docx","xlsx","pptx","pdf","png","jpg","jpeg","bmp","gif");
    private static final long FILE_LIMIT=32L*1024*1024;
    private static final int TEXT_LIMIT=1024*1024, ROW_LIMIT=20000;
    static String extension(Path p){String n=p.getFileName().toString().toLowerCase(Locale.ROOT);return n.substring(n.lastIndexOf('.')+1);}
    static boolean supported(Path p){return EXT.contains(extension(p));}
    private static void interrupted()throws IOException{if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Сравнение отменено");}
    private static void add(Map<String,String> m,String k,String v)throws IOException{
        interrupted();if(m.size()>=ROW_LIMIT||v.length()>TEXT_LIMIT)throw new IOException("Документ превышает лимит сравнения");
        m.put(k,v);
    }
    /** Fixed 72 DPI, bounded raster fingerprint. This detects visible changes, not all PDF semantics. */
    private static String pageFingerprint(PDFRenderer renderer,org.apache.pdfbox.pdmodel.PDPage page,int index)throws IOException{
        var box=page.getCropBox();
        double width=box.getWidth(),height=box.getHeight();
        if(!Double.isFinite(width)||!Double.isFinite(height)||width<1||height<1||width>4096||height>4096||Math.ceil(width)*Math.ceil(height)>4_000_000)
            throw new IOException("Страница PDF превышает лимит визуального сравнения (4 млн пикселей)");
        interrupted();
        var img=renderer.renderImage(index,1f,ImageType.RGB);
        try{
            var digest=MessageDigest.getInstance("SHA-256");
            int w=img.getWidth(),h=img.getHeight();
            digest.update(ByteBuffer.allocate(8).putInt(w).putInt(h).array());
            var row=ByteBuffer.allocate(w*4);int[] pixels=new int[w];
            for(int y=0;y<h;y++){interrupted();img.getRGB(0,y,w,1,pixels,0,w);row.clear();for(int pixel:pixels)row.putInt(pixel);digest.update(row.array());}
            return w+" × "+h+"; SHA-256 "+HexFormat.of().formatHex(digest.digest());
        }catch(NoSuchAlgorithmException e){throw new IOException(e);}
        finally{img.flush();}
    }
    private static Map<String,String> snapshot(Path path,String ext)throws IOException{
        if(!Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS)||Files.size(path)>FILE_LIMIT)throw new IOException("Сравнение документов ограничено 32 МиБ");
        var m=new LinkedHashMap<String,String>(){
            private long total;
            @Override public String put(String k,String v){total+=v.length();if(total>4L*TEXT_LIMIT)throw new IllegalArgumentException("Лимит объёма текста");return super.put(k,v);}
        };
        try{
            switch(ext){
                case "docx" -> {try(var in=Files.newInputStream(path);var d=new XWPFDocument(in)){
                    int i=0;
                    for(var body:d.getBodyElements()){
                        String k="Блок "+(++i);
                        if(body instanceof XWPFParagraph p){
                            var b=new StringBuilder(p.getText());
                            for(var r:p.getRuns())b.append(" [").append(r.isBold()?"жирный ":"").append(r.isItalic()?"курсив ":"").append(r.isStrikeThrough()?"зачёркнутый ":"").append(r.getUnderline()).append("]");
                            add(m,k,b.toString());
                        }else if(body instanceof XWPFTable t){
                            int row=0;for(var r:t.getRows()){int cell=0;for(var c:r.getTableCells())add(m,k+" / строка "+(row+1)+" / ячейка "+(++cell),c.getText());row++;}
                        }
                    }
                }}
                case "xlsx" -> {try(var in=Files.newInputStream(path);var d=new XSSFWorkbook(in)){
                    for(var sheet:d){String name="Лист "+sheet.getSheetName();add(m,name,"Лист");
                        for(var row:sheet)for(var cell:row){
                            String value=cell.getCellType()==CellType.FORMULA?"="+cell.getCellFormula():cell.toString();
                            add(m,name+" / "+cell.getAddress(),value);
                        }
                    }
                }}
                case "pptx" -> {try(var in=Files.newInputStream(path);var d=new XMLSlideShow(in)){
                    int i=0;for(var slide:d.getSlides()){String name="Слайд "+(++i);add(m,name,"Слайд");int j=0;
                        for(var shape:slide.getShapes()){String key=name+" / элемент "+(++j);
                            String value=shape instanceof XSLFTextShape t?t.getText():shape.getClass().getSimpleName();
                            add(m,key,value);
                        }
                    }
                }}
                case "pdf" -> {try(var d=Loader.loadPDF(path.toFile())){
                    if(d.getNumberOfPages()>100)throw new IOException("Сравнение PDF ограничено 100 страницами");
                    var stripper=new PDFTextStripper();var renderer=new PDFRenderer(d);
                    renderer.setSubsamplingAllowed(true);
                    for(int i=1;i<=d.getNumberOfPages();i++){
                        interrupted();stripper.setStartPage(i);stripper.setEndPage(i);
                        add(m,"Страница "+i+" / текст",stripper.getText(d));
                        add(m,"Страница "+i+" / изображение (72 DPI)",pageFingerprint(renderer,d.getPage(i-1),i-1));
                    }
                }}
                default -> throw new IOException("Неподдерживаемый формат");
            }
        }catch(RuntimeException e){throw new IOException("Не удалось прочитать документ для сравнения",e);}
        long total=0;for(var v:m.values()){total+=v.length();if(total>4L*TEXT_LIMIT)throw new IOException("Слишком большой объём текста");}
        return m;
    }
    private static java.awt.image.BufferedImage image(Path p)throws IOException{
        if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)||Files.size(p)>FILE_LIMIT)throw new IOException("Изображение слишком велико");
        try(var in=ImageIO.createImageInputStream(p.toFile())){
            if(in==null)throw new IOException("Изображение недоступно");
            var readers=ImageIO.getImageReaders(in);if(!readers.hasNext())throw new IOException("Неизвестный формат изображения");
            var r=readers.next();try{r.setInput(in);if((long)r.getWidth(0)*r.getHeight(0)>8000000)throw new IOException("Лимит 8 млн пикселей");return r.read(0);}finally{r.dispose();}
        }
    }
    static String compare(Path file,Path old,Path next)throws IOException{
        String ext=extension(file);
        if(Set.of("png","jpg","jpeg","bmp","gif").contains(ext)){
            var a=image(old);var b=image(next);
            try{
                if(a.getWidth()!=b.getWidth()||a.getHeight()!=b.getHeight())return "Размер изменён: "+a.getWidth()+" × "+a.getHeight()+" -> "+b.getWidth()+" × "+b.getHeight();
                long count=0;int x0=a.getWidth(),y0=a.getHeight(),x1=-1,y1=-1;
                for(int y=0;y<a.getHeight();y++){interrupted();for(int x=0;x<a.getWidth();x++)if(a.getRGB(x,y)!=b.getRGB(x,y)){count++;x0=Math.min(x0,x);y0=Math.min(y0,y);x1=Math.max(x1,x);y1=Math.max(y1,y);}}
                return count==0?"Пиксели первого кадра одинаковы":"Изменено пикселей: "+count+"; область: "+x0+","+y0+" – "+x1+","+y1;
            }finally{a.flush();b.flush();}
        }
        var a=snapshot(old,ext);var b=snapshot(next,ext);
        var keys=new LinkedHashSet<>(a.keySet());keys.addAll(b.keySet());
        var out=new StringBuilder(ext.equals("pdf")?"Сравнение текста и отрисованных страниц PDF (72 DPI). Не является попиксельным просмотром рядом.\n":"Сравнение извлечённого содержимого. Не является полной визуальной проверкой.\n");int count=0;
        for(String k:keys){interrupted();String x=a.get(k),y=b.get(k);if(Objects.equals(x,y))continue;count++;
            if(x!=null)out.append("- ").append(k).append(": ").append(x).append('\n');
            if(y!=null)out.append("+ ").append(k).append(": ").append(y).append('\n');
            if(out.length()>TEXT_LIMIT)throw new IOException("Отчёт больше 1 МиБ");
        }
        if(count==0)out.append("Извлечённое содержимое одинаково");
        return out.toString();
    }
}
