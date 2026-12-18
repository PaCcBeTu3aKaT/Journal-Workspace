package workspace;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class IconCatalogTest {
 @Test void completeCataloguesAndLicenses(){assertEquals(2185,Icons.names(Icons.Pack.LUCIDE,"regular").size());for(String w:Icons.WEIGHTS)assertEquals(1512,Icons.names(Icons.Pack.PHOSPHOR,w).size(),w);assertEquals(138,Icons.names(Icons.Pack.SOVIETWAVE,"regular").size());assertNotNull(Icons.class.getResource("iconpacks/LUCIDE-LICENSE.txt"));assertNotNull(Icons.class.getResource("iconpacks/PHOSPHOR-LICENSE.txt"));}
 @Test void everySemanticRoleExistsInAllPacks(){var roles=Icons.names(Icons.Pack.SOVIETWAVE,"regular");for(var p:Icons.Pack.values())for(String w:Icons.WEIGHTS)for(String r:roles)assertTrue(Icons.supports(p,w,r),p+" "+w+" "+r);}
 @Test void integrationControlsExistInAllPacks(){
    var roles=java.util.List.of("unlink","upload","download","star","file","file-text","folder","folder-plus","layout-grid","eye","history","check","arrow-left","refresh-cw","trash-2");
    for(var pack:Icons.Pack.values())for(String weight:Icons.WEIGHTS)for(String role:roles)
        assertTrue(Icons.supports(pack,weight,role),pack+" "+weight+" "+role);
 }
}
