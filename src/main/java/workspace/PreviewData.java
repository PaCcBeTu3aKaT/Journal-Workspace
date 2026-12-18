package workspace;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
import javax.xml.stream.*;
final class PreviewData {
 static String read(Path p,String ext)throws IOException{
  if(Files.isDirectory(p,LinkOption.NOFOLLOW_LINKS)){try(var s=Files.list(p)){return String.join("\n",s.limit(500).map(x->x.getFileName().toString()).toList());}}
  if(Set.of(".txt",".md",".csv",".py",".java",".js",".json",".xml",".html",".css",".sql",".c",".cpp").contains(ext)){try(var in=Files.newInputStream(p)){return new String(in.readNBytes(65536),StandardCharsets.UTF_8);}}
  if(Set.of(".zip",".docx",".xlsx",".pptx").contains(ext)){try(var zip=new ZipFile(p.toFile())){StringBuilder out=new StringBuilder();int count=0;var entries=zip.entries();while(entries.hasMoreElements()&&count++<1000&&out.length()<65000){var e=entries.nextElement();String n=e.getName();if(ext.equals(".zip")){out.append(n).append("\n");continue;}boolean match=switch(ext){case ".docx"->n.equals("word/document.xml");case ".xlsx"->n.equals("xl/sharedStrings.xml")||n.matches("xl/worksheets/sheet[0-9]+\\.xml");case ".pptx"->n.matches("ppt/slides/slide[0-9]+\\.xml");default->false;};if(!match)continue;out.append(n).append("\n");try(var in=zip.getInputStream(e)){byte[] bytes=in.readNBytes(1_000_001);if(bytes.length>1_000_000){out.append("[часть слишком большая]\n");continue;}XMLInputFactory f=XMLInputFactory.newFactory();f.setProperty(XMLInputFactory.SUPPORT_DTD,false);f.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES,false);var reader=f.createXMLStreamReader(new ByteArrayInputStream(bytes));while(reader.hasNext()&&out.length()<65000){if(reader.next()==XMLStreamConstants.START_ELEMENT&&Set.of("t","v").contains(reader.getLocalName()))out.append(reader.getElementText()).append(' ');if(reader.getEventType()==XMLStreamConstants.END_ELEMENT&&Set.of("p","row").contains(reader.getLocalName()))out.append('\n');}reader.close();}catch(XMLStreamException ex){throw new IOException("Не удалось прочитать XML документа",ex);}out.append("\n");}return out.toString();}}
  return "Имя: "+p.getFileName()+"\nРазмер: "+Files.size(p)+" Б\nИзменён: "+Files.getLastModifiedTime(p)+"\nВизуальный просмотр формата пока недоступен.";
 }
}
