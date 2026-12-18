package workspace;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;
/** Windows DPAPI CurrentUser. Never writes plaintext; other platforms are session-only. */
final class GitHubSessionStore {
 private static Path profileRoot;private static boolean guest;private static long epoch;private static GitHubDeviceAuth.Session active;private static boolean loaded;private static String storageWarning="";
 static synchronized void selectProfile(Path root,boolean temporary){Path next=root.toAbsolutePath().normalize();if(Objects.equals(profileRoot,next)&&guest==temporary)return;profileRoot=next;guest=temporary;epoch++;active=null;loaded=temporary;storageWarning="";}
 static synchronized long scope(){return epoch;}
 static synchronized String accept(GitHubDeviceAuth.Session session,long expected)throws IOException{if(epoch!=expected)throw new IOException("Профиль изменился");return accept(session);}
 static synchronized GitHubDeviceAuth.Session current()throws Exception{if(!loaded){active=load();loaded=true;}return active;}
 static synchronized String accept(GitHubDeviceAuth.Session session){epoch++;return persist(session);}
 static synchronized long bind(GitHubDeviceAuth.Session session){if(active!=session)throw new IllegalStateException("Аккаунт GitHub изменился");return epoch;}
 static synchronized boolean matches(long expected){return active!=null&&epoch==expected;}
 private static String persist(GitHubDeviceAuth.Session session){active=session;loaded=true;storageWarning="";try{save(session);}catch(Exception e){storageWarning="Сессия действует до закрытия JW: защищённое хранилище недоступно.";}return storageWarning;}
 static synchronized GitHubDeviceAuth.Session fresh(GitHubDeviceAuth oauth)throws Exception{var value=current();if(value==null)throw new IOException("Войдите в GitHub повторно");if(value.expired()){value=oauth.refresh(value);persist(value);}return value;}
 static synchronized GitHubDeviceAuth.Session fresh(GitHubDeviceAuth oauth,long expected)throws Exception{if(!matches(expected))throw new IOException("Аккаунт GitHub изменился");return fresh(oauth);}
 static synchronized String warning(){return storageWarning;}
 static boolean supported(){return System.getProperty("os.name").toLowerCase(Locale.ROOT).startsWith("windows");}
 private static Path file(){return profileRoot==null?Path.of(System.getProperty("user.home"),".journal-workspace","github-session.dpapi"):profileRoot.resolve(".journal/github-session.dpapi");}
 static String crypt(String input,boolean encrypt)throws IOException,InterruptedException{
  byte[] bytes=Base64.getDecoder().decode(input);byte[] result=null;
  try{result=WindowsDpapi.crypt(bytes,encrypt);return Base64.getEncoder().encodeToString(result);}finally{Arrays.fill(bytes,(byte)0);if(result!=null)Arrays.fill(result,(byte)0);}
 }
 static synchronized GitHubDeviceAuth.Session load()throws Exception{if(guest||!supported()||!Files.isRegularFile(file(),LinkOption.NOFOLLOW_LINKS))return null;return new ObjectMapper().readValue(Base64.getDecoder().decode(crypt(Files.readString(file()),false)),GitHubDeviceAuth.Session.class);}
 static synchronized void save(GitHubDeviceAuth.Session session)throws Exception{if(guest||!supported())return;String encrypted=crypt(Base64.getEncoder().encodeToString(new ObjectMapper().writeValueAsBytes(session)),true);Path target=file();Files.createDirectories(target.getParent());Path tmp=Files.createTempFile(target.getParent(),"github-",".part");try{Files.writeString(tmp,encrypted);Files.move(tmp,target,StandardCopyOption.REPLACE_EXISTING);}finally{Files.deleteIfExists(tmp);}}
 static synchronized void clear()throws IOException{epoch++;active=null;loaded=true;storageWarning="";if(supported()&&!guest)Files.deleteIfExists(file());}
}
