package workspace;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.security.*;
import javax.crypto.*;
import javax.crypto.spec.*;
import java.nio.charset.StandardCharsets;
import ru.javajournal.core.api.TopAcademySource;

/** Opt-in portable login. The primary disk receives only an authenticated encrypted envelope. */
final class CloudAcademyCredentials {
    static final String NAME="academy-credentials.json";
    record Saved(String profile,String primaryProvider,String primaryId,String username,String password){
        @Override public String toString(){return "Cloud Academy credentials [redacted]";}
    }
    interface Storage {
        byte[] read()throws IOException;
        void write(byte[] value)throws IOException;
        void delete()throws IOException;
    }
    static Storage cloud(CloudDrive drive,String system){return cloud(drive,system,true);}
    static Storage cloud(CloudDrive drive,String system,boolean replace){return new Storage(){
        public byte[] read()throws IOException{return drive.readAcademySecret(system);}
        public void write(byte[] value)throws IOException{drive.writeAcademySecret(system,value,replace);}
        public void delete()throws IOException{drive.deleteAcademySecret(system);}
    };}
    static void validate(Saved saved,OrbitaProfile profile,Path root)throws IOException{
        if(saved==null||!profile.id().equals(saved.profile())||!profile.primaryProvider().equals(saved.primaryProvider())||!profile.primaryId().equals(saved.primaryId())||saved.username()==null||saved.username().isBlank()||saved.username().length()>512||saved.password()==null||saved.password().isBlank()||saved.password().length()>4096)throw new IOException("Некорректные данные облачной авторизации");
        Path binding=root.resolve(".journal/academy-account");if(Files.exists(binding,LinkOption.NOFOLLOW_LINKS)&&(!Files.isRegularFile(binding,LinkOption.NOFOLLOW_LINKS)||Files.size(binding)>128||!Files.readString(binding).equals(Disk.key(saved.username().strip()))))throw new IOException("Облачный журнал не соответствует локальной привязке");
    }
    private static final int VERSION=1, ITERATIONS=600_000;
    private static final SecureRandom RANDOM=new SecureRandom();
    record Envelope(int version,byte[] salt,byte[] nonce,byte[] ciphertext){}
    private record DeviceKey(String profile,byte[] salt,byte[] key){}
    private static Path deviceKey(Path root){return root.resolve(".journal/academy-cloud-key.dpapi");}
    private static byte[] derive(char[] passphrase,byte[] salt)throws GeneralSecurityException,IOException{
        if(passphrase==null||passphrase.length<12||passphrase.length>256)throw new IOException("Введите отдельную парольную фразу от 12 до 256 символов");
        PBEKeySpec spec=new PBEKeySpec(passphrase,salt,ITERATIONS,256);
        try{return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();}
        finally{spec.clearPassword();}
    }
    private static byte[] aad(OrbitaProfile p)throws IOException{
        return CloudOAuth.JSON.writeValueAsBytes(List.of("orbita-academy-vault",VERSION,p.id(),p.primaryProvider(),p.primaryId()));
    }
    private static byte[] crypt(int mode,byte[] key,byte[] nonce,byte[] input,OrbitaProfile p)throws GeneralSecurityException,IOException{
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,nonce));
        cipher.updateAAD(aad(p));return cipher.doFinal(input);
    }
    private static Envelope parse(byte[] value)throws IOException{
        if(value==null||value.length==0||value.length>65536)throw new IOException("Нет доступного зашифрованного входа");
        Envelope e;
        try{e=CloudOAuth.JSON.readValue(value,Envelope.class);}catch(Exception ex){throw new IOException("Старый или повреждённый файл входа. Сохраните вход повторно.",ex);}
        if(e.version()!=VERSION||e.salt()==null||e.salt().length!=16||e.nonce()==null||e.nonce().length!=12||e.ciphertext()==null||e.ciphertext().length<16||e.ciphertext().length>48*1024)throw new IOException("Неподдерживаемый формат облачного входа");
        return e;
    }
    private static Saved decode(Envelope envelope,byte[] key,OrbitaProfile profile,Path root)throws IOException{
        byte[] plain=null;
        try{
            plain=crypt(Cipher.DECRYPT_MODE,key,envelope.nonce(),envelope.ciphertext(),profile);
            Saved saved=CloudOAuth.JSON.readValue(plain,Saved.class);validate(saved,profile,root);return saved;
        }catch(GeneralSecurityException ex){throw new IOException("Не удалось разблокировать облачный вход: неверная фраза или повреждённые данные");}
        finally{if(plain!=null)Arrays.fill(plain,(byte)0);}
    }
    static Saved readSaved(Storage remote,OrbitaProfile profile,Path root,char[] passphrase)throws Exception{
        byte[] raw=remote.read();Envelope envelope=parse(raw);
        byte[] key=derive(passphrase,envelope.salt());
        try{return decode(envelope,key,profile,root);}finally{Arrays.fill(key,(byte)0);}
    }
    static boolean save(Storage remote,OrbitaProfile profile,Path root,String username,String password,char[] passphrase)throws Exception{
        var saved=new Saved(profile.id(),profile.primaryProvider(),profile.primaryId(),username,password);validate(saved,profile,root);
        byte[] salt=new byte[16],nonce=new byte[12];RANDOM.nextBytes(salt);RANDOM.nextBytes(nonce);
        byte[] key=derive(passphrase,salt),plain=CloudOAuth.JSON.writeValueAsBytes(saved);
        try{
            byte[] encrypted=crypt(Cipher.ENCRYPT_MODE,key,nonce,plain,profile);
            remote.write(CloudOAuth.JSON.writeValueAsBytes(new Envelope(VERSION,salt,nonce,encrypted)));
            return rememberKey(root,profile,salt,key);
        }finally{Arrays.fill(key,(byte)0);Arrays.fill(plain,(byte)0);}
    }
    /** A key for a personal Windows session. Never send it alongside the ciphertext. */
    static boolean hasDeviceKey(Path root){
        return Files.isRegularFile(deviceKey(root),LinkOption.NOFOLLOW_LINKS);
    }
    enum Enrollment { ENABLED, EXISTS, UNAVAILABLE }
    static Enrollment enrollIfAbsent(Storage remote,OrbitaProfile profile,Path root,String username,String password){
        try{
            if(remote.read()!=null)return Enrollment.EXISTS;
            return saveForDevice(remote,profile,root,username,password)?Enrollment.ENABLED:Enrollment.UNAVAILABLE;
        }catch(FileAlreadyExistsException e){return Enrollment.EXISTS;}catch(Exception ignored){return Enrollment.UNAVAILABLE;}
    }
    static boolean saveForDevice(Storage remote,OrbitaProfile profile,Path root,String username,String password)throws Exception{
        if(!GitHubSessionStore.supported())throw new IOException("Хранилище ключей Windows недоступно");
        var saved=new Saved(profile.id(),profile.primaryProvider(),profile.primaryId(),username,password);
        validate(saved,profile,root);
        byte[] key=new byte[32],salt=new byte[16],nonce=new byte[12],plain=CloudOAuth.JSON.writeValueAsBytes(saved);
        RANDOM.nextBytes(key);RANDOM.nextBytes(salt);RANDOM.nextBytes(nonce);
        Path file=deviceKey(root);
        try{
            byte[] encrypted=crypt(Cipher.ENCRYPT_MODE,key,nonce,plain,profile);
            if(Files.isSymbolicLink(file)||Files.exists(file)&&Files.size(file)>65536)throw new IOException("Проверьте хранилище устройства");
            byte[] previous=Files.exists(file)?Files.readAllBytes(file):null;
            if(!rememberKey(root,profile,salt,key))throw new IOException("Не удалось сохранить ключ на компьютере");
            try{remote.write(CloudOAuth.JSON.writeValueAsBytes(new Envelope(VERSION,salt,nonce,encrypted)));}
            catch(IOException ex){if(previous==null)clearDeviceKey(root);else Files.write(file,previous);throw ex;}
            return true;
        }finally{Arrays.fill(key,(byte)0);Arrays.fill(plain,(byte)0);}
    }
    private static boolean rememberKey(Path root,OrbitaProfile profile,byte[] salt,byte[] key){
        if(!GitHubSessionStore.supported())return false;
        byte[] json=null;Path temp=null;
        try{
            json=CloudOAuth.JSON.writeValueAsBytes(new DeviceKey(profile.id(),salt,key));
            String cipher=GitHubSessionStore.crypt(Base64.getEncoder().encodeToString(json),true);
            Path target=deviceKey(root);temp=Files.createTempFile(target.getParent(),"academy-cloud-key-",".part");
            Files.writeString(temp,cipher,StandardCharsets.US_ASCII);
            try{Files.move(temp,target,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}catch(AtomicMoveNotSupportedException ex){Files.move(temp,target,StandardCopyOption.REPLACE_EXISTING);}
            return true;
        }catch(Exception ex){return false;}
        finally{if(json!=null)Arrays.fill(json,(byte)0);if(temp!=null)try{Files.deleteIfExists(temp);}catch(IOException ignored){}}
    }
    private static byte[] cachedKey(Path root,OrbitaProfile profile,byte[] salt)throws Exception{
        Path file=deviceKey(root);
        if(!GitHubSessionStore.supported()||!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)||Files.size(file)>65536)return null;
        byte[] raw=Base64.getDecoder().decode(GitHubSessionStore.crypt(Files.readString(file),false));
        try{
            DeviceKey saved=CloudOAuth.JSON.readValue(raw,DeviceKey.class);
            if(!profile.id().equals(saved.profile())||!Arrays.equals(salt,saved.salt())||saved.key()==null||saved.key().length!=32){if(saved.key()!=null)Arrays.fill(saved.key(),(byte)0);return null;}
            return saved.key();
        }finally{Arrays.fill(raw,(byte)0);}
    }
    static void clearDeviceKey(Path root)throws IOException{Files.deleteIfExists(deviceKey(root));}
    static TopAcademySource restore(Storage remote,OrbitaProfile profile,Path root,boolean temporary)throws Exception{
        return restore(remote,profile,root,temporary,null);
    }
    static TopAcademySource restore(Storage remote,OrbitaProfile profile,Path root,boolean temporary,char[] passphrase)throws Exception{
        byte[] bytes=remote.read();if(bytes==null)return null;
        Envelope envelope=parse(bytes);
        byte[] key=passphrase==null?(temporary?null:cachedKey(root,profile,envelope.salt())):derive(passphrase,envelope.salt());
        if(key==null)throw new IOException("Облачный вход заблокирован. Введите парольную фразу в настройках.");
        try{
            Saved saved=decode(envelope,key,profile,root);
            TopAcademySource source=TopAcademySource.login(saved.username(),saved.password());
            Path binding=root.resolve(".journal/academy-account");if(!Files.exists(binding,LinkOption.NOFOLLOW_LINKS))Files.writeString(binding,Disk.key(saved.username().strip()),StandardOpenOption.CREATE_NEW);
            if(passphrase!=null&&!temporary)rememberKey(root,profile,envelope.salt(),key);
            try{AcademySessionStore.attach(root,source,saved.username(),saved.password(),!temporary&&GitHubSessionStore.supported(),temporary);}catch(Exception ex){java.util.logging.Logger.getLogger(CloudAcademyCredentials.class.getName()).warning("Сессия восстановлена, но локальное защищённое хранилище недоступно");}
            return source;
        }finally{Arrays.fill(key,(byte)0);}
    }
}
