package workspace;
import javafx.scene.image.Image;
import javafx.scene.layout.*;
import javafx.scene.control.*;
import javafx.geometry.*;
import javafx.scene.input.*;
final class ImagePreviewView extends BorderPane {
    ImagePreviewView(Image image){this(image,null,null,"");}
    ImagePreviewView(Image image,Runnable previous,Runnable next,String position){setMinSize(0,0);setPrefSize(720,520);ImageViewport v=new ImageViewport();v.limitFitToOriginal();v.image(image);setCenter(v);Label details=new Label((int)image.getWidth()+" × "+(int)image.getHeight()+" px");details.getStyleClass().add("muted");Button back=PreviewControls.icon("chevron-left","Предыдущее изображение",()->{if(previous!=null)previous.run();}),forward=PreviewControls.icon("chevron-right","Следующее изображение",()->{if(next!=null)next.run();});back.setDisable(previous==null);forward.setDisable(next==null);Region space=new Region();HBox top=new HBox(8,back,new Label(position),forward,details,space,PreviewControls.icon("printer","Печать",()->PreviewControls.print(v,this)));if(previous==null&&next==null)top.getChildren().remove(0,3);top.setAlignment(Pos.CENTER_LEFT);HBox.setHgrow(space,Priority.ALWAYS);setTop(top);setBottom(PreviewControls.zoom(v));BorderPane.setMargin(top,new Insets(0,0,8,0));BorderPane.setMargin(getBottom(),new Insets(8,0,0,0));addEventFilter(KeyEvent.KEY_PRESSED,e->{if(e.getCode()==KeyCode.LEFT&&previous!=null){previous.run();e.consume();}else if(e.getCode()==KeyCode.RIGHT&&next!=null){next.run();e.consume();}});}
}
