package workspace;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import static workspace.CloudOAuth.*;

/** App registration only. No account credentials or tokens are written by this picker. */
final class DesktopRegistration {
    private static final Map<Provider,Map<Purpose,Config>> session=new EnumMap<>(Provider.class);

    static Path sidecar(String launcher) {
        if(launcher==null || launcher.isBlank()) return null;
        return Path.of(launcher).toAbsolutePath().resolveSibling("orbita-oauth.properties");
    }

    static synchronized void select(Path file,Provider provider) throws IOException {
        session.put(provider,read(file,provider));
    }

    static synchronized Config fallback(Config original) {
        if(original.configured()) return original;
        return session.getOrDefault(original.provider(),Map.of()).getOrDefault(original.purpose(),original);
    }

    static synchronized void clear(){session.clear();}

    static Map<Purpose,Config> read(Path file,Provider provider) throws IOException {
        try {
            if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)) throw new IOException();
            byte[] data;
            try(var in=Files.newInputStream(file,LinkOption.NOFOLLOW_LINKS)){data=in.readNBytes(65537);}
            if(data.length>65536) throw new IOException();
            Properties props=new Properties();
            String base="ORBITA_"+provider.name()+"_";
            if(provider==Provider.GOOGLE && file.toString().toLowerCase(Locale.ROOT).endsWith(".json")){
                var client=JSON.readTree(data).path("installed");
                for(String key:List.of("client_id","client_secret")){
                    if(!client.path(key).isTextual()) throw new IOException();
                    props.setProperty(base+key.toUpperCase(Locale.ROOT),client.path(key).textValue());
                }
            }else props.load(new ByteArrayInputStream(data));
            var clients=new EnumMap<Purpose,Config>(Purpose.class);
            for(Purpose purpose:Purpose.values()){
                String prefix=purpose==Purpose.DRIVE && props.containsKey(base+"DRIVE_CLIENT_ID")?base+"DRIVE_":base;
                String id=props.getProperty(prefix+"CLIENT_ID","").strip();
                String secret=props.getProperty(prefix+"CLIENT_SECRET","").strip();
                Config value=new Config(provider,purpose,id,secret,provider==Provider.GOOGLE?0:53682);
                if(!value.configured() || id.length()>1024 || secret.length()>1024 ||
                    (id+secret).chars().anyMatch(c->c<=32||c>=127)) throw new IOException();
                clients.put(purpose,value);
            }
            return Map.copyOf(clients);
        } catch(IOException|RuntimeException invalid) {
            throw new IOException("Не удалось прочитать регистрацию "+provider.identity+". Выберите файл приложения с полными данными для входа.");
        }
    }
}
