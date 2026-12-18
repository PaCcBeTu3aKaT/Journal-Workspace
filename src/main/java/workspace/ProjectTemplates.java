package workspace;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** Built-in starter files. No downloads or build execution on creation. */
final class ProjectTemplates {
 enum Type { FOLDER("Пустая папка"),JAVA("Java"),GRADLE("Gradle (Java)"),MAVEN("Maven (Java)"),PYTHON("Python"),WEB("HTML / CSS / JS"),CPP("C++"); final String label; Type(String label){this.label=label;} public String toString(){return label;} }
 static Path create(Path base,Path parent,String name,Type type)throws IOException{
  Path root=base.toAbsolutePath().normalize(),dir=parent.toAbsolutePath().normalize();
  if(!dir.startsWith(root)||dir.startsWith(root.resolve(".journal"))||!Files.isDirectory(dir,LinkOption.NOFOLLOW_LINKS))throw new IOException("Недоступный каталог проекта");
  Disk.directory(root.toFile(),dir.toFile());
  String safe=WorkspaceRules.safeName(name);if(safe.equals(".journal"))throw new IOException("Зарезервированное имя");
  Path dest=dir.resolve(safe);if(Files.exists(dest,LinkOption.NOFOLLOW_LINKS))throw new FileAlreadyExistsException(dest.toString());
  Path stage=Files.createTempDirectory(dir,".journal-project-");
  try{for(var entry:contents(type).entrySet()){Path p=stage.resolve(entry.getKey());Files.createDirectories(p.getParent());Files.writeString(p,entry.getValue(),StandardOpenOption.CREATE_NEW);}Files.move(stage,dest);return dest;}finally{if(Files.exists(stage))try(var paths=Files.walk(stage)){for(Path p:paths.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}}
 }
 static Map<String,String> contents(Type t){String java="public class Main {\n    public static void main(String[] args) {\n        System.out.println(\"Hello, world!\");\n    }\n}\n";return switch(t){
  case FOLDER->Map.of();case JAVA->Map.of("Main.java",java);case PYTHON->Map.of("main.py","def main():\n    print(\"Hello, world!\")\n\nif __name__ == \"__main__\":\n    main()\n","pyproject.toml","[project]\nname = \"student-project\"\nversion = \"0.1.0\"\nrequires-python = \">=3.10\"\n");
  case WEB->Map.of("index.html","<!doctype html>\n<html lang=\"ru\">\n<head>\n    <meta charset=\"utf-8\">\n    <title>Project</title>\n    <link rel=\"stylesheet\" href=\"style.css\">\n</head>\n<body>\n    <h1>Hello!</h1>\n    <script src=\"main.js\"></script>\n</body>\n</html>\n","style.css","body { font-family: system-ui; }\n","main.js","console.log('Hello!');\n");
  case CPP->Map.of("main.cpp","#include <iostream>\nint main() {\n    std::cout << \"Hello, world!\\n\";\n    return 0;\n}\n");
  case GRADLE->Map.of("src/main/java/Main.java",java,"settings.gradle","rootProject.name = 'student-project'\n","build.gradle","plugins { id 'application' }\napplication { mainClass = 'Main' }\n");
  case MAVEN->Map.of("src/main/java/Main.java",java,"pom.xml","<project xmlns=\"http://maven.apache.org/POM/4.0.0\">\n  <modelVersion>4.0.0</modelVersion>\n  <groupId>student</groupId>\n  <artifactId>student-project</artifactId>\n  <version>1.0-SNAPSHOT</version>\n  <properties>\n    <maven.compiler.release>21</maven.compiler.release>\n    <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>\n  </properties>\n</project>\n");};}
}
