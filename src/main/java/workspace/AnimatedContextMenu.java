package workspace;

import javafx.animation.FadeTransition;
import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.stage.Window;
import javafx.util.Duration;

/** JW-owned context menus fade on dismiss; native menu-button/dropdown skins retain their close contract. */
final class AnimatedContextMenu extends ContextMenu {
    private FadeTransition fade;
    private static AnimatedContextMenu active;
    private void claim(){if(active!=null&&active!=this)active.hide();active=this;setAutoHide(true);setHideOnEscape(true);}
    AnimatedContextMenu(MenuItem... items){super(items);setConsumeAutoHidingEvents(false);}
    @Override public void hide(){if(active==this)active=null;super.hide();}
    private void finish(){if(fade!=null){fade.stop();fade=null;}Parent root=getScene()==null?null:getScene().getRoot();super.hide();if(root!=null){root.setMouseTransparent(false);root.setOpacity(1);}}
    boolean closing(){return fade!=null;}
    @Override public void show(Node anchor,double x,double y){if(fade!=null)finish();claim();super.show(anchor,x,y);}
    @Override public void show(Node anchor,Side side,double dx,double dy){if(fade!=null)finish();claim();super.show(anchor,side,dx,dy);}
}
