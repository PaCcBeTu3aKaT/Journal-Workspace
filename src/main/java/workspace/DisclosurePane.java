package workspace;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.VBox;

/** Small branded disclosure; normal JavaFX toggle accessibility and keyboard activation. */
final class DisclosurePane extends VBox {
    private final ToggleButton header;
    void headerId(String id){header.setId(id);}
    boolean expanded(){return header.isSelected();}
    javafx.beans.property.BooleanProperty expandedProperty(){return header.selectedProperty();}
    DisclosurePane(String title,Node content,MotionEngine motion){
        super(6);
        getStyleClass().add("orbita-disclosure");
        header=UiLanguage.localized(new ToggleButton(),title);
        header.setId("technical-disclosure");
        header.getStyleClass().add("disclosure-toggle");
        header.setMaxWidth(Double.MAX_VALUE);header.setWrapText(true);
        header.setAlignment(Pos.CENTER_LEFT);
        Node arrow=Icons.icon("chevron-right",16);
        header.setGraphic(arrow);
        var wrap=new javafx.scene.layout.StackPane(content);wrap.setMinHeight(0);
        var clip=new javafx.scene.shape.Rectangle();clip.widthProperty().bind(wrap.widthProperty());clip.heightProperty().bind(wrap.heightProperty());wrap.setClip(clip);
        wrap.setVisible(false);wrap.setManaged(false);wrap.setMaxHeight(0);
        var timeline=new javafx.animation.Timeline();
        header.selectedProperty().addListener((o,old,open)->{
            double start=wrap.isManaged()?wrap.getHeight():0;
            timeline.stop();wrap.setVisible(true);wrap.setManaged(true);wrap.setMaxHeight(start);
            wrap.applyCss();double target=open?content.prefHeight(Math.max(100,getWidth())):0;
            Runnable end=()->{wrap.setManaged(open);wrap.setVisible(open);wrap.setMaxHeight(open?Double.MAX_VALUE:0);arrow.setRotate(open?90:0);};
            if(!motion.enabled()){end.run();return;}
            timeline.getKeyFrames().setAll(new javafx.animation.KeyFrame(javafx.util.Duration.millis(185/motion.speed()),
                new javafx.animation.KeyValue(wrap.maxHeightProperty(),target,javafx.animation.Interpolator.EASE_BOTH),
                new javafx.animation.KeyValue(arrow.rotateProperty(),open?90:0,javafx.animation.Interpolator.EASE_BOTH)));
            timeline.setOnFinished(e->end.run());timeline.play();
        });
        getChildren().addAll(header,wrap);
        setMinWidth(0);
    }
}
