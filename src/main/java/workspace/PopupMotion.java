package workspace;

import javafx.application.Platform;
import javafx.animation.*;
import javafx.scene.control.ComboBoxBase;
import javafx.scene.control.MenuButton;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;
import javafx.collections.ListChangeListener;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ContextMenu;
import javafx.stage.*;
import javafx.geometry.*;
import java.util.*;
import java.util.function.Supplier;

/** Common styling/animation for popup windows, including native dropdown skins. */
final class PopupMotion implements AutoCloseable {
 static final String ENGINE="jw.popup.engine";private static final Set<Window> OWNERS=Collections.newSetFromMap(new WeakHashMap<>());
 private final javafx.beans.value.ChangeListener<Number> resize=(o,a,b)->dismiss();
 private final Window owner;private final Supplier<Theme> theme;private final MotionEngine motion;private final ListChangeListener<Window> listener;
 PopupMotion(Window owner,Supplier<Theme> theme,MotionEngine motion){this.owner=owner;this.theme=theme;this.motion=motion;OWNERS.add(owner);listener=change->{while(change.next())if(change.wasAdded())for(Window window:change.getAddedSubList())if(window instanceof PopupWindow popup&&belongs(popup,owner))Platform.runLater(()->apply(popup));};Window.getWindows().addListener(listener);owner.widthProperty().addListener(resize);owner.heightProperty().addListener(resize);}
 private static boolean belongs(Window window,Window root){for(Window p=window;p!=null;){if(p==root)return true;if(p instanceof Stage&&OWNERS.contains(p))return false;p=p instanceof PopupWindow popup?popup.getOwnerWindow():p instanceof Stage stage?stage.getOwner():null;}return false;}
 private void apply(PopupWindow popup){if(!popup.isShowing()||popup.getScene()==null||popup instanceof AnimatedContextMenu animated&&animated.closing())return;Theme t=theme.get();Parent root=popup.getScene().getRoot();paint(popup,t);if(popup instanceof ContextMenu menu&&menu.getOwnerWindow() instanceof ContextMenu parent)align(parent,menu);popup.getProperties().put(ENGINE,motion);root.setOpacity(1);if(!(popup.getOwnerWindow() instanceof ContextMenu))expandDropdown(popup,root,t);if(popup.getProperties().putIfAbsent("jw.popup.cleanup",Boolean.TRUE)==null)popup.addEventHandler(WindowEvent.WINDOW_HIDDEN,e->{Object engine=popup.getProperties().remove(ENGINE);if(engine instanceof MotionEngine m)m.reset(root);});}
 /** Refresh an already open native popup without replaying its opening animation. */
 void themeChanged(Theme t){for(Window w:Window.getWindows().stream().toList())if(w instanceof PopupWindow popup&&popup.isShowing()&&popup.getScene()!=null&&belongs(popup,owner))paint(popup,t);}
 private void paint(PopupWindow popup,Theme t){
  Parent root=popup.getScene().getRoot();popup.getScene().setFill(javafx.scene.paint.Color.TRANSPARENT);
  root.setStyle(t.css()+";-fx-background-color:transparent;-fx-background-insets:0;");
  Node origin=popup.getOwnerNode();if(origin==null&&popup.getOwnerWindow()!=null&&popup.getOwnerWindow().getScene()!=null)origin=popup.getOwnerWindow().getScene().getRoot();UiDensity.from(origin).apply(root);
  root.getStylesheets().setAll(PopupMotion.class.getResource("jw.css").toExternalForm(),t.radiusStylesheet(),motion.stylesheet());
  if(popup instanceof ContextMenu menu){menu.setStyle(t.css());for(var value:UiDensity.values())menu.getStyleClass().remove(value.css);menu.getStyleClass().add(UiDensity.from(origin).css);}
  root.applyCss();root.layout();
 }
 /** Only button-anchored dropdowns, never the existing right-click context menus. */
 private void expandDropdown(PopupWindow popup,Parent root,Theme theme){
  Node ownerNode=popup.getOwnerNode();while(ownerNode!=null&&!(ownerNode instanceof ComboBoxBase<?>)&&!(ownerNode instanceof MenuButton))ownerNode=ownerNode.getParent();
  if(ownerNode==null||popup instanceof AnimatedContextMenu)return;
  root.applyCss();root.layout();Bounds bounds=root.getLayoutBounds();if(bounds.getWidth()<=0||bounds.getHeight()<=0||root.getClip()!=null)return;
  Node arrow=ownerNode.lookup(".arrow");Bounds anchor=ownerNode.localToScreen(ownerNode.getBoundsInLocal());boolean above=anchor!=null&&popup.getY()<anchor.getMinY();
  Rectangle clip=new Rectangle(bounds.getMinX(),bounds.getMinY(),bounds.getWidth(),bounds.getHeight());clip.setArcWidth(theme.radius()*2.0);clip.setArcHeight(theme.radius()*2.0);root.setClip(clip);
  Timeline animation=new Timeline();if(motion.enabled()){
    clip.setHeight(Math.min(8,bounds.getHeight()));if(above)clip.setY(bounds.getMaxY()-clip.getHeight());root.setOpacity(.84);if(arrow!=null)arrow.setRotate(-90);
    animation.getKeyFrames().add(new KeyFrame(Duration.millis(200),new KeyValue(clip.heightProperty(),bounds.getHeight(),Interpolator.EASE_BOTH),new KeyValue(clip.yProperty(),bounds.getMinY(),Interpolator.EASE_BOTH),new KeyValue(root.opacityProperty(),1,Interpolator.EASE_BOTH)));
    if(arrow!=null)animation.getKeyFrames().add(new KeyFrame(Duration.millis(200),new KeyValue(arrow.rotateProperty(),0,Interpolator.EASE_BOTH)));animation.setOnFinished(e->{if(root.getClip()==clip)root.setClip(null);});animation.play();
  }else root.setClip(null);
  javafx.event.EventHandler<WindowEvent> hidden=new javafx.event.EventHandler<>(){public void handle(WindowEvent e){animation.stop();if(root.getClip()==clip)root.setClip(null);root.setOpacity(1);if(arrow!=null)arrow.setRotate(0);popup.removeEventHandler(WindowEvent.WINDOW_HIDDEN,this);}};popup.addEventHandler(WindowEvent.WINDOW_HIDDEN,hidden);
 }
 private static void align(ContextMenu parent,ContextMenu menu){
  Bounds owner=menu.getOwnerNode()==null?null:menu.getOwnerNode().localToScreen(menu.getOwnerNode().getBoundsInLocal());Node active=parent.getItems().stream().filter(i->i instanceof javafx.scene.control.Menu m&&m.isShowing()).map(javafx.scene.control.MenuItem::getStyleableNode).filter(Objects::nonNull).findFirst().orElse(parent.getScene().getRoot().lookup(".menu-item:focused"));if(active!=null){Bounds b=active.localToScreen(active.getBoundsInLocal());if(b!=null)owner=b;}if(owner==null)return;
  Rectangle2D screen=Screen.getScreensForRectangle(parent.getX(),parent.getY(),Math.max(1,parent.getWidth()),Math.max(1,parent.getHeight())).stream().findFirst().orElse(Screen.getPrimary()).getVisualBounds();double x=parent.getX()+parent.getWidth();if(x+menu.getWidth()>screen.getMaxX())x=parent.getX()-menu.getWidth();x=Math.max(screen.getMinX(),Math.min(x,screen.getMaxX()-menu.getWidth()));
  var first=menu.getScene().getRoot().lookupAll(".menu-item").stream().filter(Node::isVisible).map(n->n.localToScreen(n.getBoundsInLocal())).filter(Objects::nonNull).min(Comparator.comparingDouble(Bounds::getMinY)).orElse(null);double y=first==null?owner.getMinY():menu.getY()+(owner.getMinY()+owner.getHeight()/2)-(first.getMinY()+first.getHeight()/2);menu.setX(x);menu.setY(Math.max(screen.getMinY(),Math.min(y,screen.getMaxY()-menu.getHeight())));
 }
 void dismiss(){for(Window w:Window.getWindows().stream().toList())if(w instanceof PopupWindow popup&&belongs(popup,owner))popup.hide();}
 @Override public void close(){dismiss();owner.widthProperty().removeListener(resize);owner.heightProperty().removeListener(resize);Window.getWindows().removeListener(listener);OWNERS.remove(owner);}
}
