package workspace;

import java.io.IOException;
import java.nio.file.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import static workspace.CloudOAuth.Provider.*;
import static workspace.CloudOAuth.Purpose.*;

class DesktopRegistrationTest {
    @TempDir Path temp;

    @Test void registrationCanBeSelectedWithoutRebuildingOrCopyingCredentials() throws Exception {
        Path input=temp.resolve("orbita-oauth.properties");
        Files.writeString(input,"ORBITA_GOOGLE_CLIENT_ID=fixture\nORBITA_GOOGLE_CLIENT_SECRET=private-value\n"+
            "ORBITA_GOOGLE_DRIVE_CLIENT_ID=drive\nORBITA_GOOGLE_DRIVE_CLIENT_SECRET=another-value\n");
        var clients=DesktopRegistration.read(input,GOOGLE);
        assertEquals("fixture",clients.get(IDENTITY).clientId());
        assertEquals("drive",clients.get(DRIVE).clientId());
        assertFalse(clients.toString().contains("private-value"));
        Files.delete(input);
        assertTrue(clients.get(DRIVE).configured());
    }

    @Test void installedJsonWorksForBothFlowsButWebRegistrationIsRejected() throws Exception {
        Path input=temp.resolve("desktop.json");
        String pair="{\"client_id\":\"desktop\",\"client_secret\":\"test-only\"}";
        Files.writeString(input,"{\"installed\":"+pair+"}");
        for(var c:DesktopRegistration.read(input,GOOGLE).values()) assertTrue(c.configured());
        Files.writeString(input,"{\"web\":"+pair+"}");
        assertThrows(IOException.class,()->DesktopRegistration.read(input,GOOGLE));
    }

    @Test void invalidRegistrationNeverLeaksInputOrCombinesTwoClients() throws Exception {
        Path input=temp.resolve("orbita-oauth.properties");
        for(String bad:new String[]{"ORBITA_GOOGLE_CLIENT_ID=private-value","x".repeat(65537),
            "ORBITA_GOOGLE_CLIENT_ID=fixture\nORBITA_GOOGLE_CLIENT_SECRET=private-value\nORBITA_GOOGLE_DRIVE_CLIENT_ID=other"}){
            Files.writeString(input,bad);
            IOException ex=assertThrows(IOException.class,()->DesktopRegistration.read(input,GOOGLE));
            assertFalse(ex.toString().contains("private-value"));
        }
    }

    @Test void desktopLauncherUsesSidecarRegardlessOfCurrentDirectory() throws Exception {
        Path config=temp.resolve("orbita-oauth.properties");
        Files.writeString(config,"ORBITA_YANDEX_CLIENT_ID=fixture\n");
        assertEquals(config,DesktopRegistration.sidecar(temp.resolve("Orbita.exe").toString()));
        assertTrue(DesktopRegistration.read(config,YANDEX).get(DRIVE).configured());
    }
}
