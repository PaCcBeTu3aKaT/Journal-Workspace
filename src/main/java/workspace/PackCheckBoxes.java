package workspace;

import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.control.skin.CheckBoxSkin;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import java.util.*;

/** Keep JavaFX checkbox semantics; replace only its visual mark with a live icon view. */
public final class PackCheckBoxes {
    static void install(Parent root){for(Node node:root.lookupAll(".check-box"))if(node instanceof CheckBox c&&!(c.getSkin() instanceof PackSkin))c.setSkin(new PackSkin(c));}
    public static final class PackSkin extends CheckBoxSkin {
        final CheckBox control;final StackPane mark=Icons.icon("check",13);final Region mixed=new Region();
        public PackSkin(CheckBox c){super(c);control=c;c.getStyleClass().add("pack-checkbox");mark.getStyleClass().add("pack-check-mark");mark.setManaged(false);mixed.setManaged(false);mixed.getStyleClass().add("pack-check-mixed");mixed.setMouseTransparent(true);getChildren().addAll(mark,mixed);mark.visibleProperty().bind(c.selectedProperty().and(c.indeterminateProperty().not()));mixed.visibleProperty().bind(c.indeterminateProperty());}
        @Override protected void layoutChildren(double x,double y,double w,double h){super.layoutChildren(x,y,w,h);Node box=control.lookup(".box");if(box==null)return;Node old=box.lookup(".mark");if(old!=null)old.setOpacity(0);mark.toFront();mixed.toFront();var b=box.getBoundsInParent();mark.resizeRelocate(b.getMinX()+(b.getWidth()-13)/2,b.getMinY()+(b.getHeight()-13)/2,13,13);mixed.resizeRelocate(b.getMinX()+(b.getWidth()-9)/2,b.getMinY()+(b.getHeight()-2)/2,9,2);}
    }
}
