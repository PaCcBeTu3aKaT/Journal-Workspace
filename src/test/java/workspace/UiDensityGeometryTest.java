package workspace;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class UiDensityGeometryTest {
    @Test void densityScalesWithLogicalFont(){
        for(int font:new int[]{12,14,16,20}){
            assertTrue(UiDensity.COMPACT.controlHeight(font)<=UiDensity.STANDARD.controlHeight(font));
            assertTrue(UiDensity.STANDARD.controlHeight(font)<UiDensity.SPACIOUS.controlHeight(font));
            assertTrue(UiDensity.SPACIOUS.popupRow(font)>=UiDensity.SPACIOUS.controlHeight(font));
        }
        assertEquals(36,UiDensity.STANDARD.controlHeight(14));assertEquals(UiDensity.STANDARD,UiDensity.of("invalid"));
    }
    @Test void popupAtEverySceneEdgeAndNarrowWindow(){
        for(double width:new double[]{320,600,1920})for(double height:new double[]{200,560,1080})for(double x:new double[]{0,width/2,width-100})for(double y:new double[]{2,height/2,height-42}){
            var p=PopupPlacement.fit(width,height,x,y,100,36,480,600,false);
            assertNotNull(p);assertTrue(p.x()>=0);assertTrue(p.y()>=0);assertTrue(p.x()+p.width()<=width+.01);assertTrue(p.y()+p.height()<=height+.01);assertTrue(p.width()>=100);
            if(p.above())assertTrue(p.y()+p.height()<=y+.01);else assertTrue(p.y()>=y+36-.01);
        }
        assertNull(PopupPlacement.fit(20,20,0,0,20,20,100,100,false));
        assertNull(PopupPlacement.fit(500,500,700,400,40,40,100,100,false));
    }
}
