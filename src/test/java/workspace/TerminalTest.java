package workspace;

import org.junit.jupiter.api.Test;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class TerminalTest {
    @Test void splitAnsiAndColors(){var t=new TerminalBuffer(12,4);t.accept("A\u001b[3");t.accept("1mB\u001b[38;2;1;2;3mC\u001b[0mD");assertEquals("A",t.cell(0,0).text());assertEquals(0xcd5555,t.cell(1,0).fg());assertEquals(0x010203,t.cell(2,0).fg());assertEquals(-1,t.cell(3,0).fg());t.accept("\r\u001b[2KZ");assertEquals("Z",t.cell(0,0).text());assertEquals(" ",t.cell(2,0).text());}
    @Test void alternateScreenAndScrollback(){var t=new TerminalBuffer(12,3);t.accept("one\r\ntwo\r\nthree\r\nfour");assertTrue(t.text().contains("one"));assertEquals("t",t.cell(0,0).text());t.accept("\u001b[?1049h\u001b[2Jnew");assertFalse(t.text().contains("one"));assertEquals("n",t.cell(0,0).text());t.accept("\u001b[?1049l");assertTrue(t.text().contains("one"));assertTrue(t.text().contains("four"));}
    @Test void ignoresClipboardOscAndControlStrings(){var t=new TerminalBuffer(12,3);t.accept("\u001b]52;c;secret\u0007a\u001bPignored\u001b\\b");assertEquals("a",t.cell(0,0).text());assertEquals("b",t.cell(1,0).text());assertFalse(t.text().contains("secret"));}
    @Test void windowsQuoting(){assertEquals("\"a b\"",WindowsPty.quote("a b"));assertEquals("\"a\\\"b\"",WindowsPty.quote("a\"b"));assertEquals("\"C:\\folder\\\\\"",WindowsPty.quote("C:\\folder\\"));}
    @Test void realLinuxPty()throws Exception{assumeTrue(Files.isExecutable(Path.of("/usr/bin/script"))&&System.getProperty("os.name").contains("Linux"));try(var session=new TerminalSession(List.of("/bin/sh","-c","test -t 0 && test -t 1 || exit 9; printf '\\033[31mRED\\033[0m\\n'; stty size; read x; printf 'got:%s\\n' \"$x\""),Path.of("/tmp"))){waitUntil(()->session.text().contains("24 100"));assertTrue(session.snapshot(0).rows().stream().flatMap(Arrays::stream).anyMatch(c->c.text().equals("R")&&c.fg()==0xcd5555));assertTrue(session.send("sample\r"));waitUntil(()->session.snapshot(0).done());assertTrue(session.text().contains("got:sample"),session.text());assertTrue(session.text().contains("[exit 0]"));}}
    @Test void stockWindowsShellResolutionAndUtf8Fallback(){
        var ps=List.of("powershell.exe","-NoLogo","-NoProfile","-NoExit","-Command","[Console]::OutputEncoding = [System.Text.Encoding]::UTF8");
        var p=TerminalTransport.windowsCommand(ps,"C:\\Windows",true);
        assertEquals("C:\\Windows\\System32\\WindowsPowerShell\\v1.0\\powershell.exe",p.getFirst());
        String script=new String(Base64.getDecoder().decode(p.getLast()),java.nio.charset.StandardCharsets.UTF_16LE);
        assertTrue(script.contains("InputEncoding"));assertTrue(script.contains("OutputEncoding"));assertTrue(script.contains("ReadLine()"));
        var cmd=TerminalTransport.windowsCommand(List.of("D:\\Tools\\cmd.exe","/Q","/K","chcp 65001"),"C:\\Windows",true);
        assertEquals("D:\\Tools\\cmd.exe",cmd.getFirst());assertTrue(cmd.contains("/D"));
        assertTrue(TerminalSession.retryStartup(true,true,false,false,false,false,1));
        assertFalse(TerminalSession.retryStartup(true,true,false,false,false,true,1));
        assertFalse(TerminalSession.retryStartup(true,true,false,true,false,false,1));
        assertFalse(TerminalSession.retryStartup(false,true,false,false,false,false,1));
    }
    @Test void persistentLineModeWithUnicodeAndState()throws Exception{
        assumeTrue(System.getProperty("os.name").contains("Linux")&&Files.isExecutable(Path.of("/bin/sh")));
        try(var session=new TerminalSession(List.of("/bin/sh"),Path.of("/tmp"),true)){
            waitUntil(()->session.lineMode());
            assertTrue(session.send("value=Привет\r"));assertTrue(session.send("printf '%s\\n' \"$value\"\r"));
            waitUntil(()->session.text().contains("Привет")&&session.text().lines().anyMatch(x->x.strip().equals("Привет")));
            assertTrue(session.send("exit\r"));waitUntil(()->session.snapshot(0).done());
            assertTrue(session.text().contains("[exit 0]"),session.text());
        }
    }
    private static void waitUntil(java.util.function.BooleanSupplier f)throws InterruptedException{long until=System.nanoTime()+java.util.concurrent.TimeUnit.SECONDS.toNanos(8);while(!f.getAsBoolean()&&System.nanoTime()<until)Thread.sleep(25);assertTrue(f.getAsBoolean(),"PTY timed out");}
}
