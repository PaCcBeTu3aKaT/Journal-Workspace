package workspace;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.font.*;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;

class StageTenTest {
    @TempDir Path root;
    private Path doc(String n,String text)throws Exception{
        Path p=root.resolve(n);try(var d=new XWPFDocument();var out=Files.newOutputStream(p)){d.createParagraph().createRun().setText(text);d.write(out);}return p;
    }
    private Path book(String n,String formula)throws Exception{
        Path p=root.resolve(n);try(var d=new XSSFWorkbook();var out=Files.newOutputStream(p)){var s=d.createSheet("Лист");s.createRow(0).createCell(0).setCellFormula(formula);d.write(out);}return p;
    }
    private Path slides(String n,String text)throws Exception{
        Path p=root.resolve(n);try(var d=new XMLSlideShow();var out=Files.newOutputStream(p)){d.createSlide().createTextBox().setText(text);d.write(out);}return p;
    }
    private Path pdf(String n,String text)throws Exception{
        Path p=root.resolve(n);try(var d=new PDDocument()){var page=new PDPage();d.addPage(page);
            try(var c=new PDPageContentStream(d,page)){c.beginText();c.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA),12);c.newLineAtOffset(40,700);c.showText(text);c.endText();}
            d.save(p.toFile());}return p;
    }
    @Test void docxComparison()throws Exception{
        var a=doc("a.docx","Старый");var b=doc("b.docx","Новый");String hash=Disk.hash(a);
        String diff=VersionDiff.compare(a,a,b);assertTrue(diff.contains("Старый"));assertTrue(diff.contains("Новый"));assertEquals(hash,Disk.hash(a));
    }
    @Test void excelFormulaComparison()throws Exception{
        var a=book("a.xlsx","1+1");var b=book("b.xlsx","2*1");String diff=VersionDiff.compare(a,a,b);assertTrue(diff.contains("=1+1"));assertTrue(diff.contains("=2*1"));
    }
    @Test void slideComparison()throws Exception{
        var a=slides("a.pptx","old");var b=slides("b.pptx","new");String diff=VersionDiff.compare(a,a,b);assertTrue(diff.contains("old"));assertTrue(diff.contains("new"));
    }
    @Test void pdfComparison()throws Exception{
        var a=pdf("a.pdf","old");var b=pdf("b.pdf","new");String diff=VersionDiff.compare(a,a,b);assertTrue(diff.contains("old"));assertTrue(diff.contains("new"));
    }
    @Test void imageComparison()throws Exception{
        var a=new BufferedImage(10,10,BufferedImage.TYPE_INT_ARGB);var b=new BufferedImage(10,10,BufferedImage.TYPE_INT_ARGB);b.setRGB(2,3,0xffff0000);
        Path x=root.resolve("a.png"),y=root.resolve("b.png");ImageIO.write(a,"png",x.toFile());ImageIO.write(b,"png",y.toFile());assertTrue(VersionDiff.compare(x,x,y).contains("Изменено пикселей: 1"));
    }
    @Test void removeProtectsCurrentAndPinned()throws Exception{
        Path f=Files.writeString(root.resolve("work.txt"),"one");var v=new VersionStore(root);var a=v.save(f,"one");Files.writeString(f,"two");var b=v.save(f,"two");
        assertThrows(IOException.class,()->v.remove(f,b));var pin=v.pin(f,a,true);assertThrows(IOException.class,()->v.remove(f,pin));var unpin=v.pin(f,pin,false);v.remove(f,unpin);
        assertEquals(List.of(b),v.list(f));assertEquals("two",Files.readString(f));assertEquals(List.of(b),new VersionStore(root).list(f));
    }
    @Test void gitRevertPreservesHistoryAndRefusesDirty()throws Exception{
        var r=Files.createDirectory(root.resolve("repo"));var f=Files.writeString(r.resolve("a.txt"),"old");
        try(var g=LocalGit.init(r)){var a=g.commit(List.of("a.txt"),"First","User","u@example.test");Files.writeString(f,"new");var b=g.commit(List.of("a.txt"),"Second","User","u@example.test");
            Files.writeString(f,"unsaved");assertThrows(IOException.class,()->g.revertLast(b.id(),"User","u@example.test"));assertEquals("unsaved",Files.readString(f));
            Files.writeString(f,"new");assertThrows(IOException.class,()->g.revertLast(a.id(),"User","u@example.test"));g.revertLast(b.id(),"User","u@example.test");assertEquals("old",Files.readString(f));assertEquals(3,g.history().size());}
    }
    @Test void backupExcludesKnownSecretsAndGit()throws Exception{
        var ws=Files.createDirectory(root.resolve("workspace"));Files.writeString(ws.resolve("work.txt"),"work");Files.writeString(ws.resolve(".env"),"secret");Files.writeString(ws.resolve("secret.pem"),"secret");Files.createDirectories(ws.resolve(".git"));Files.writeString(ws.resolve(".git/config"),"git");
        var prefs=java.util.prefs.Preferences.userRoot().node("orbita-stage10-"+UUID.randomUUID());
        try{var engine=new WorkspaceArchive(prefs,root);Path archive=root.resolve("backup.zip");engine.create(archive,ws,true);assertTrue(engine.verify(archive));try(var z=new java.util.zip.ZipFile(archive.toFile())){assertNotNull(z.getEntry("workspace/work.txt"));assertNull(z.getEntry("workspace/.env"));assertNull(z.getEntry("workspace/secret.pem"));assertNull(z.getEntry("workspace/.git/config"));}assertTrue(Files.exists(ws.resolve(".env")));}finally{prefs.removeNode();}
    }
}
