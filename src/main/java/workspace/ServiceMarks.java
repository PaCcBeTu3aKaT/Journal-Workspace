package workspace;
import javafx.scene.Node;
import javafx.scene.image.*;
import javafx.scene.layout.*;
import javafx.scene.shape.*;
import javafx.scene.paint.Color;
import javafx.scene.transform.Affine;
import java.util.*;
import java.util.regex.Pattern;
import java.nio.charset.StandardCharsets;

final class ServiceMarks {
    private static final Map<String,Image> images=new HashMap<>();
    private static final Map<String,List<String>> shapes=new HashMap<>();
    static Node mark(CloudOAuth.Provider p,boolean disk,int size){
        String key=(p==CloudOAuth.Provider.GOOGLE?"google":"yandex")+(disk?"-drive":"");
        String path="brand/"+key;
        if(p==CloudOAuth.Provider.GOOGLE){
            var image=images.computeIfAbsent(key,k->new Image(ServiceMarks.class.getResource(path+".png").toExternalForm(),96,96,true,true));
            ImageView v=new ImageView(image);v.setFitWidth(size);v.setFitHeight(size);v.setPreserveRatio(true);return v;
        }
        // Only path data from the two fixed, bundled SVG assets is accepted.
        var data=shapes.computeIfAbsent(key,k->{
            try(var in=ServiceMarks.class.getResourceAsStream(path+".svg")){
                return Pattern.compile("<path[^>]*?\\sd=\"([^\"]+)\"").matcher(new String(in.readAllBytes(),StandardCharsets.UTF_8)).results().map(m->m.group(1)).toList();
            }catch(Exception e){throw new IllegalStateException(e);}
        });
        Pane pane=new Pane();pane.setMinSize(size,size);pane.setPrefSize(size,size);pane.setMaxSize(size,size);
        for(String d:data){
            SVGPath shape=new SVGPath();shape.setContent(d);shape.setManaged(false);
            if(disk){
                double k=size/192.0;shape.getTransforms().add(new Affine(3.22807*k,0,18.297*k,0,3.22807*k,14.818*k));
                shape.setFill(null);shape.setStrokeWidth(3.7174);shape.setStrokeLineCap(StrokeLineCap.ROUND);shape.setStrokeLineJoin(StrokeLineJoin.ROUND);shape.setStyle("-fx-stroke:-jw-text;");
            }else{shape.setFill(Color.web("#D7143A"));shape.getTransforms().add(new javafx.scene.transform.Scale(size/512.,size/512.));}
            pane.getChildren().add(shape);
        }
        return pane;
    }
}
