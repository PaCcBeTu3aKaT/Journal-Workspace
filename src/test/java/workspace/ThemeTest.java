package workspace;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class ThemeTest {
 @Test void roundTrip()throws Exception {assertEquals(Theme.GRAPHITE,Theme.parse(Theme.GRAPHITE.json()));}
 @Test void rejectsCssInjection(){assertThrows(IllegalArgumentException.class,()->new Theme(1,"x","#123456; -fx-background-color:red", "#111111","#222222","#eeeeee","#aaaaaa","#dddddd",6,14));}
 @Test void rejectsLowContrast(){assertThrows(IllegalArgumentException.class,()->new Theme(1,"x","#111111","#111111","#222222","#333333","#444444","#dddddd",6,14));}
 @Test void rejectsUnsupportedVersion(){assertThrows(IllegalArgumentException.class,()->new Theme(2,"x","#111111","#111111","#222222","#eeeeee","#aaaaaa","#dddddd",6,14));}
 @Test void rejectsInvalidFontSize(){assertThrows(IllegalArgumentException.class,()->new Theme(1,"x","#111111","#111111","#222222","#eeeeee","#aaaaaa","#dddddd",6,100));}
}
