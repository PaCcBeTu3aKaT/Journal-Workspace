package workspace;
import java.util.*;
import javafx.scene.Node;
/** Shared file presentation roles for local, remote and archived entries. */
final class FileGlyphs {
 static String role(String name,boolean folder){if(folder)return "folder";int dot=name.lastIndexOf('.');String ext=dot<0?"":name.substring(dot).toLowerCase(Locale.ROOT);return switch(ext){case ".py",".java",".js",".mjs",".ts",".html",".css",".json",".xml",".cpp",".c",".sql",".kt",".rs",".go",".yaml",".yml"->"file-code";case ".png",".jpg",".jpeg",".gif",".bmp",".webp",".svg"->"file-image";case ".zip",".rar",".7z",".gz"->"file-archive";case ".csv",".xlsx",".xls"->"file-spreadsheet";case ".txt",".md",".pdf",".doc",".docx"->"file-text";case ".pptx",".ppt"->"presentation";case ".mp3",".wav",".ogg"->"file-audio";case ".mp4",".mkv",".avi"->"video";default->"file";};}
 static String color(String role,Theme theme){String candidate=switch(role){case "folder"->"#c6af82";case "file-code"->"#c99c78";case "file-spreadsheet"->"#81b996";case "file-image","file-archive"->"#b99dca";case "file-audio"->"#c6b1db";case "presentation","video"->"#d49b7b";case "file-text"->"#91aaca";default->theme.muted();};return Theme.contrast(candidate,theme.background())>=3?candidate:theme.accent();}
 static Node icon(String name,boolean folder,int size,Theme theme,boolean colored){String r=role(name,folder);Node icon=Icons.icon(r,size);if(colored){String c=color(r,theme);icon.setStyle("-jw-text:"+c+";-jw-accent:"+c+";");}return icon;}
}
