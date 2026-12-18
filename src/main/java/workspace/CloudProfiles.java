package workspace;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Stable provider IDs are never matched by display name or e-mail. */
final class CloudProfiles {
 static String key(CloudOAuth.Provider p,String id){return Disk.key(p.name()+":"+id).substring(0,32);}
 static Path defaultRoot(Path base,CloudOAuth.Provider p,String id){return base.resolve(key(p,id));}
 static boolean managed(Path base,Path root){return root!=null&&Objects.equals(root.getParent(),base)&&root.getFileName().toString().matches("[0-9a-f]{12}|[0-9a-f]{32}");}
 private static Path links(Path base)throws IOException{return Disk.directory(base.toFile(),base.resolve(".accounts").toFile()).toPath();}
 static synchronized Path resolve(Path base,CloudOAuth.Provider p,String id)throws IOException{Path file=links(base).resolve(key(p,id));if(!Files.exists(file,LinkOption.NOFOLLOW_LINKS))return defaultRoot(base,p,id);if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)||Files.size(file)>128)throw new IOException("Некорректная связь аккаунта");String name=Files.readString(file).strip();if(!name.matches("[0-9a-f]{12}|[0-9a-f]{32}"))throw new IOException("Некорректная связь аккаунта");return base.resolve(name);}
 static synchronized void link(Path base,Path root,CloudOAuth.Provider provider,String id)throws IOException{if(!managed(base,root))throw new IOException("Связывание доступно для постоянного профиля аккаунта");Path current=resolve(base,provider,id);Path file=links(base).resolve(key(provider,id));if(!current.equals(root)&&(Files.exists(file,LinkOption.NOFOLLOW_LINKS)||Files.exists(current,LinkOption.NOFOLLOW_LINKS)))throw new IOException("Этот аккаунт уже связан с другим профилем. Автоматическое объединение запрещено.");if(current.equals(root)&&Files.exists(file,LinkOption.NOFOLLOW_LINKS))return;Files.writeString(file,root.getFileName().toString(),StandardOpenOption.CREATE_NEW);}
 /** On a shared computer, identity metadata stays in the active in-memory profile.
  * No permanent .accounts mapping or saved provider token is created.
  */
 static OrbitaProfile attachIdentity(Path base,Path root,OrbitaProfile active,CloudOAuth.Provider provider,CloudOAuth.Identity identity,boolean temporary)throws IOException{
    if(temporary){
      if(active==null)throw new IOException("Гостевой профиль не готов");
      return active.bind(provider,identity.id(),identity.name());
    }
    link(base,root,provider,identity.id());
    OrbitaProfile linked=OrbitaProfile.open(root).bind(provider,identity.id(),identity.name());linked.save(root);return linked;
 }
 /** Only explicit secondary links can be removed; a canonical root must never be reassigned. */
 static synchronized void unlink(Path base,Path root,CloudOAuth.Provider provider,String id)throws IOException{
    if(!managed(base,root)||defaultRoot(base,provider,id).equals(root)||!resolve(base,provider,id).equals(root))throw new IOException("Эту связь нельзя безопасно удалить");
    Path file=links(base).resolve(key(provider,id));if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS))throw new IOException("Связь не найдена");
    OrbitaProfile previous=OrbitaProfile.open(root);OrbitaProfile updated=previous.unbind(provider,id);
    updated.save(root);
    try{Files.delete(file);}catch(IOException failure){try{previous.save(root);}catch(IOException rollback){failure.addSuppressed(rollback);}throw failure;}
 }
 static Path tokenFile(Path root,CloudOAuth.Provider provider){return root.resolve(".journal/cloud-"+provider.name().toLowerCase(Locale.ROOT)+".dpapi");}
 static void save(Path root,CloudOAuth.Provider provider,CloudOAuth.Token token,boolean temporary)throws Exception{if(temporary||!GitHubSessionStore.supported())return;String data=Base64.getEncoder().encodeToString(CloudOAuth.JSON.writeValueAsBytes(token));String cipher=GitHubSessionStore.crypt(data,true);Path path=tokenFile(root,provider),temp=Files.createTempFile(path.getParent(),"cloud-",".part");try{Files.writeString(temp,cipher);Files.move(temp,path,StandardCopyOption.REPLACE_EXISTING);}finally{Files.deleteIfExists(temp);}}
 static CloudOAuth.Token load(Path root,CloudOAuth.Provider provider,boolean temporary)throws Exception{Path path=tokenFile(root,provider);if(temporary||!GitHubSessionStore.supported()||!Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS))return null;if(Files.size(path)>65536)throw new IOException("Недоступна сохранённая сессия");return CloudOAuth.JSON.readValue(Base64.getDecoder().decode(GitHubSessionStore.crypt(Files.readString(path),false)),CloudOAuth.Token.class);}
 static void clear(Path root,CloudOAuth.Provider provider)throws IOException{Files.deleteIfExists(tokenFile(root,provider));}
}
