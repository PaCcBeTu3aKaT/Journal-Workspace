package workspace;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import javax.xml.stream.*;

/** Optional, explicit local conversion; no upload and no modification to the original. */
final class OfficeRender {
    record Result(Path directory,Path pdf,PdfPreview.Page first) implements AutoCloseable{public void close()throws IOException{PreviewProcess.removeTree(directory);}}
    static Result render(Path source)throws IOException{
        source=source.toAbsolutePath().normalize();String name=source.getFileName().toString();String ext=name.substring(name.lastIndexOf('.')+1).toLowerCase(Locale.ROOT);
        if(!Set.of("docx","pptx","xlsx","odt","odp","ods").contains(ext))throw new IOException("Точное отображение поддерживает только OOXML и ODF без макросов");
        if(!Files.isRegularFile(source)||Files.size(source)>80L*1024*1024)throw new IOException("Документ недоступен или больше 80 МБ");
        Path tmp=Files.createTempDirectory("jw-office-render-");boolean success=false;
        try{
            Path input=tmp.resolve("document."+ext);Files.copy(source,input);inspect(input);Path profile=tmp.resolve("profile"),user=Files.createDirectories(profile.resolve("user"));
            // High security profile, no default user extensions or trusted locations.
            Files.writeString(user.resolve("registrymodifications.xcu"),"""
                <?xml version="1.0" encoding="UTF-8"?>
                <oor:items xmlns:oor="http://openoffice.org/2001/registry">
                <item oor:path="/org.openoffice.Office.Common/Security/Scripting"><prop oor:name="MacroSecurityLevel" oor:op="fuse"><value>3</value></prop></item>
                <item oor:path="/org.openoffice.Office.Writer/Content/Update"><prop oor:name="Link" oor:op="fuse"><value>0</value></prop></item>
                </oor:items>
                """);
            PreviewProcess.run(List.of(executable(),"-env:UserInstallation="+profile.toUri(),"--headless","--nologo","--nodefault","--norestore","--convert-to","pdf","--outdir",tmp.toString(),input.toString()),45,tmp,tmp.resolve("document.pdf"),100L*1024*1024);
            Path pdf=tmp.resolve("document.pdf");if(!Files.isRegularFile(pdf)||Files.size(pdf)>100L*1024*1024)throw new IOException("LibreOffice не создал допустимый PDF");
            PdfPreview.Page first=PdfPreview.read(pdf,1);success=true;return new Result(tmp,pdf,first);
        }finally{if(!success)PreviewProcess.removeTree(tmp);}
    }
    static String executable(){String env=System.getenv("JW_SOFFICE");if(env!=null&&!env.isBlank())return env;if(System.getProperty("os.name").startsWith("Windows")){for(String key:List.of("ProgramFiles","ProgramFiles(x86)")){String root=System.getenv(key);if(root!=null){Path p=Path.of(root,"LibreOffice","program","soffice.com");if(Files.isRegularFile(p))return p.toString();}}return "soffice.com";}return "libreoffice";}
    static void inspect(Path source)throws IOException{
        long total=0;int count=0;try(var zip=new ZipFile(source.toFile())){var entries=zip.entries();while(entries.hasMoreElements()){
            ZipEntry e=entries.nextElement();String n=e.getName().toLowerCase(Locale.ROOT);if(++count>10000||e.getSize()<0||(total+=e.getSize())>256L*1024*1024)throw new IOException("Слишком большой контейнер Office");
            if(n.contains("vbaproject")||n.startsWith("basic/")||n.startsWith("scripts/")||n.contains("/embeddings/")||n.contains("/activex/")||n.startsWith("xl/externallinks/")||n.startsWith("xl/querytables/")||n.equals("xl/connections.xml"))throw new IOException("Документ содержит активные или внешние объекты. Используйте упрощённый просмотр");
            if(n.endsWith(".rels")||n.equals("content.xml")){if(e.getSize()>8L*1024*1024)throw new IOException("Слишком большая часть Office");try(var in=zip.getInputStream(e)){XMLInputFactory f=XMLInputFactory.newFactory();f.setProperty(XMLInputFactory.SUPPORT_DTD,false);f.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES,false);var reader=f.createXMLStreamReader(in);try{while(reader.hasNext()){if(reader.next()!=XMLStreamConstants.START_ELEMENT)continue;for(int a=0;a<reader.getAttributeCount();a++){String key=reader.getAttributeLocalName(a),value=reader.getAttributeValue(a);if((key.equals("TargetMode")&&value.equalsIgnoreCase("External"))||(key.equals("href")&&(value.contains(":")||value.startsWith("/")||value.startsWith(".."))))throw new IOException("Внешние ссылки не разрешены в режиме точного отображения");}}}finally{reader.close();}}catch(XMLStreamException ex){throw new IOException("Некорректный XML Office",ex);}}
        }}
    }
}
