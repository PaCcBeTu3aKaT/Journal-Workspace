package workspace;

import java.util.*;
import java.util.function.*;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.input.*;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;

/** Drag in viewport coordinates, including when a paged grid starts at a nonzero index. */
final class RangeSelection {
    private final Rectangle frame=new Rectangle();
    private Point2D start;
    private final Set<Integer> previous=new HashSet<>();
    static void install(StackPane parent,Node view,MultipleSelectionModel<?> model,Supplier<Map<Integer,? extends Node>> cells){
        new RangeSelection(parent,view,model,cells);
    }
    static void table(StackPane parent,TableView<?> table){
        install(parent,table,table.getSelectionModel(),()->{
            Map<Integer,Node> rows=new HashMap<>();
            for(Node n:table.lookupAll(".table-row-cell"))if(n instanceof TableRow<?> row&&!row.isEmpty()&&row.isVisible())rows.put(row.getIndex(),row);
            return rows;
        });
    }
    private RangeSelection(StackPane parent,Node view,MultipleSelectionModel<?> model,Supplier<Map<Integer,? extends Node>> cells){
        frame.setManaged(false);frame.setMouseTransparent(true);frame.setVisible(false);
        frame.getStyleClass().add("marquee");parent.getChildren().add(frame);
        view.addEventFilter(MouseEvent.MOUSE_PRESSED,e->{
            start=null;frame.setVisible(false);
            if(e.getButton()!=MouseButton.PRIMARY)return;
            for(Node n=e.getPickResult().getIntersectedNode();n!=null&&n!=view;n=n.getParent())
                if(n instanceof ScrollBar||n instanceof ButtonBase||n instanceof TextInputControl||n.getStyleClass().contains("column-header"))return;
            previous.clear();if(e.isShortcutDown()||e.isShiftDown())previous.addAll(model.getSelectedIndices());
            start=parent.sceneToLocal(e.getSceneX(),e.getSceneY());
        });
        view.addEventFilter(MouseEvent.MOUSE_DRAGGED,e->{
            if(start==null||!e.isPrimaryButtonDown())return;
            Point2D point=parent.sceneToLocal(e.getSceneX(),e.getSceneY());
            if(!frame.isVisible()&&start.distance(point)<6)return;
            double x=Math.clamp(point.getX(),0,parent.getWidth()),y=Math.clamp(point.getY(),0,parent.getHeight());
            frame.setX(Math.min(start.getX(),x));frame.setY(Math.min(start.getY(),y));
            frame.setWidth(Math.max(1,Math.abs(start.getX()-x)));frame.setHeight(Math.max(1,Math.abs(start.getY()-y)));
            frame.setVisible(true);frame.toFront();
            var selection=new LinkedHashSet<>(previous);
            cells.get().forEach((i,n)->{if(n.isVisible()&&parent.sceneToLocal(n.localToScene(n.getLayoutBounds())).intersects(frame.getBoundsInParent()))selection.add(i);});
            if(!selection.equals(new HashSet<>(model.getSelectedIndices()))){
                model.clearSelection();selection.forEach(i->model.select(i));
            }
            e.consume();
        });
        view.addEventFilter(MouseEvent.MOUSE_RELEASED,e->{start=null;if(frame.isVisible()){frame.setVisible(false);e.consume();}});
        view.addEventFilter(MouseEvent.MOUSE_CLICKED,e->{if(!e.isStillSincePress())e.consume();});
    }
}
