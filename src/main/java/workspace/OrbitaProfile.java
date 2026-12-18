package workspace;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import com.fasterxml.jackson.databind.ObjectMapper;

/** Profile identity is independent of provider identifiers and display names. */
record OrbitaProfile(String id,String firstName,String lastName,String displayName,String primaryProvider,String primaryId,Map<String,String> accounts) {
    private static final ObjectMapper JSON=new ObjectMapper();
    OrbitaProfile {UUID.fromString(id);firstName=clean(firstName);lastName=clean(lastName);displayName=clean(displayName);primaryProvider=Objects.toString(primaryProvider,"");primaryId=Objects.toString(primaryId,"");accounts=accounts==null?Map.of():Map.copyOf(accounts);}
    private static String clean(String s){return Objects.toString(s,"").strip().substring(0,Math.min(120,Objects.toString(s,"").strip().length()));}
    String name(){return displayName.isBlank()?(firstName+" "+lastName).strip():displayName;}
    static Path file(Path root){return root.resolve(".journal/profile.json");}
    static Path avatar(Path root){return root.resolve(".journal/avatar.png");}
    static synchronized OrbitaProfile open(Path root)throws IOException{
        Path path=file(root);if(Files.exists(path,LinkOption.NOFOLLOW_LINKS)){if(!Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS)||Files.size(path)>65536)throw new IOException("Некорректный профиль");return JSON.readValue(path.toFile(),OrbitaProfile.class);}
        var p=new OrbitaProfile(UUID.randomUUID().toString(),"","","","","",Map.of());p.save(root);return p;
    }
    synchronized void save(Path root)throws IOException{Path path=file(root);if(Files.isSymbolicLink(path)||Files.isSymbolicLink(path.getParent()))throw new IOException("Служебный путь недоступен");Path temp=Files.createTempFile(path.getParent(),"profile-",".part");try{JSON.writeValue(temp.toFile(),this);try{Files.move(temp,path,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}catch(AtomicMoveNotSupportedException e){Files.move(temp,path,StandardCopyOption.REPLACE_EXISTING);}}finally{Files.deleteIfExists(temp);}}
    OrbitaProfile edit(String first,String last,String display){return new OrbitaProfile(id,first,last,display,primaryProvider,primaryId,accounts);}
    OrbitaProfile bind(CloudOAuth.Provider provider,String identity,String name){Map<String,String> values=new LinkedHashMap<>(accounts);values.put(provider.name()+":"+identity,clean(name));return new OrbitaProfile(id,firstName,lastName,displayName.isBlank()&&firstName.isBlank()&&lastName.isBlank()?clean(name):displayName,primaryProvider.isBlank()?provider.name():primaryProvider,primaryId.isBlank()?identity:primaryId,values);}
    OrbitaProfile primary(CloudOAuth.Provider provider,String identity){if(!accounts.containsKey(provider.name()+":"+identity))throw new IllegalArgumentException("Аккаунт не привязан");return new OrbitaProfile(id,firstName,lastName,displayName,provider.name(),identity,accounts);}
    OrbitaProfile unbind(CloudOAuth.Provider provider,String identity){
        if(primaryProvider.equals(provider.name())&&primaryId.equals(identity))throw new IllegalArgumentException("Основной аккаунт нельзя отвязать");
        Map<String,String> values=new LinkedHashMap<>(accounts);values.remove(provider.name()+":"+identity);
        return new OrbitaProfile(id,firstName,lastName,displayName,primaryProvider,primaryId,values);
    }
    static void saveAvatar(Path root,Path source,double zoom)throws IOException{if(!Files.isRegularFile(source,LinkOption.NOFOLLOW_LINKS)||Files.size(source)>20*1024*1024)throw new IOException("Изображение слишком велико или недоступно");try(var in=ImageIO.createImageInputStream(source.toFile())){var readers=ImageIO.getImageReaders(in);if(!readers.hasNext())throw new IOException("Неизвестный формат изображения");var reader=readers.next();try{reader.setInput(in);int w=reader.getWidth(0),h=reader.getHeight(0);if((long)w*h>25_000_000L)throw new IOException("Изображение слишком велико");var image=reader.read(0);int side=Math.max(1,(int)(Math.min(w,h)/Math.clamp(zoom,1,3)));BufferedImage output=new BufferedImage(256,256,BufferedImage.TYPE_INT_ARGB);var g=output.createGraphics();try{g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC);g.drawImage(image,0,0,256,256,(w-side)/2,(h-side)/2,(w+side)/2,(h+side)/2,null);}finally{g.dispose();}Path temp=Files.createTempFile(root.resolve(".journal"),"avatar-",".png");try{ImageIO.write(output,"png",temp.toFile());Files.move(temp,avatar(root),StandardCopyOption.REPLACE_EXISTING);}finally{Files.deleteIfExists(temp);}}finally{reader.dispose();}}}
}
