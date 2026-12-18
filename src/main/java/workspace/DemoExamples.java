package workspace;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Optional demo resources: stable ASCII classpath names, localized output names. */
final class DemoExamples {
    record Sample(String name, String resource) {}
    private static final List<Sample> SAMPLES=List.of(
        new Sample("Прочитай меня.txt", "readme.txt"),
        new Sample("Пример.java", "example.java"),
        new Sample("example.py", "example.py"),
        new Sample("example.js", "example.js"),
        new Sample("Конспект.md", "notes.md"),
        new Sample("Таблица.csv", "table.csv"),
        new Sample("Отчёт.docx", "report.docx"),
        new Sample("Таблица.xlsx", "table.xlsx"),
        new Sample("Презентация.pptx", "presentation.pptx"),
        new Sample("Схема.png", "diagram.png"),
        new Sample("Материалы.zip", "materials.zip"),
        new Sample("Звук.wav", "sound.wav"),
        new Sample("Пример.pdf", "example.pdf"));
    static final List<String> NAMES=SAMPLES.stream().map(Sample::name).toList();
    static synchronized void seed(Path root) throws IOException {
        Path marker=root.resolve(".journal/demo-examples-v1");
        if(Files.exists(marker,LinkOption.NOFOLLOW_LINKS)) return;
        Path base=root.resolve("Введение в Python/Мои работы/Примеры файлов");
        Disk.directory(root.toFile(),base.toFile());
        for(Sample sample:SAMPLES){
            Path p=base.resolve(sample.name());
            if(Files.exists(p,LinkOption.NOFOLLOW_LINKS)) continue;
            try(var in=DemoExamples.class.getResourceAsStream("/workspace/examples/"+sample.resource())){
                if(in==null) throw new IOException("Отсутствует пример "+sample.name());
                // Stage locally; a failed write cannot leave an incomplete example behind.
                Path temp=Files.createTempFile(base,".jw-example-",".part");
                try {
                    Files.copy(in,temp,StandardCopyOption.REPLACE_EXISTING);
                    try { Files.move(temp,p); } catch(FileAlreadyExistsException ignored) {}
                } finally { Files.deleteIfExists(temp); }
            }
        }
        try { Files.createFile(marker); } catch(FileAlreadyExistsException ignored) {}
    }
    /** Optional examples may fail, but the workspace and its tasks must still open. */
    static Optional<String> trySeed(Path root) {
        try { seed(root); return Optional.empty(); }
        catch(IOException | SecurityException ex) {
            System.getLogger(DemoExamples.class.getName()).log(System.Logger.Level.WARNING,"Cannot install demo examples",ex);
            return Optional.of(Objects.toString(ex.getMessage(),ex.getClass().getSimpleName()));
        }
    }
}
