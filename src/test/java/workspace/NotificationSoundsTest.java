package workspace;
import org.junit.jupiter.api.Test;
import java.io.*;
import java.util.*;
import java.util.prefs.Preferences;
import static org.junit.jupiter.api.Assertions.*;
import static workspace.NotificationSounds.*;
class NotificationSoundsTest {
 @Test void allAssetsDecodeAndDiffer()throws Exception {assertEquals(49,Event.values().length);assertEquals(9,Category.values().length);Set<String> hashes=new HashSet<>();for(Event e:Event.values())for(Variant v:Variant.values()){byte[] raw=read(resource(e,v));assertTrue(raw.length>0);assertTrue(hashes.add(HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(raw))),e+" "+v);}}
 @Test void zeroVolumeIsSilent()throws Exception{byte[] p=scaled(read(resource(Event.DOWNLOAD,Variant.CLASSIC)),0);assertTrue(p.length>0);for(byte b:p)assertEquals(0,b);}
 @Test void fullVolumePreservesBytes()throws Exception{byte[] p=read(resource(Event.STARTUP,Variant.AMBIENT));assertArrayEquals(p,scaled(p,1));}
 @Test void legacyMuteAndPerSoundPersistence()throws Exception{Preferences p=Preferences.userRoot().node("pw-audio-test/"+UUID.randomUUID());try{p.putBoolean("sounds",false);p.putBoolean("soundDownload",false);p.putDouble("volume",34.7);SoundSettings s=new SoundSettings(p);assertTrue(s.quiet());assertEquals(35,s.master());assertEquals(0,s.volume(Event.DOWNLOAD));s.quiet(false);s.volume(Event.DOWNLOAD,51);s.category(Category.NETWORK,80);s.master(50);s.pack(Variant.AMBIENT);s.variant(Event.DOWNLOAD,Variant.SYNTHPOP);SoundSettings r=new SoundSettings(p);assertEquals(.204,r.gain(Event.DOWNLOAD),.000001);assertEquals(Variant.SYNTHPOP,r.variant(Event.DOWNLOAD));assertEquals(Variant.AMBIENT,r.variant(Event.STARTUP));Properties profile=r.snapshot();r.reset();r.restore(profile);assertEquals(.204,r.gain(Event.DOWNLOAD),.000001);profile.setProperty("master","101");assertThrows(IllegalArgumentException.class,()->r.restore(profile));assertEquals(50,r.master());}finally{p.removeNode();}}
 @Test void rejectsInvalidAudio(){assertThrows(Exception.class,()->read(new ByteArrayInputStream(new byte[64])));}
 @Test void terminalBellDoesNotConfuseOscTerminator(){TerminalBuffer b=new TerminalBuffer(20,5);b.accept("\033]title\007");assertFalse(b.takeBell());b.accept("\007");assertTrue(b.takeBell());assertFalse(b.takeBell());}
}
