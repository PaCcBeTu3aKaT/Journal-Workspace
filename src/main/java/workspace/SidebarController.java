package workspace;

import javafx.animation.*;
import javafx.geometry.*;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.input.*;
import javafx.scene.layout.*;
import javafx.util.Duration;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.prefs.Preferences;

/** Resizable navigation. Reordering moves the actual control and animates neighbours. */
final class SidebarController {
    final HBox host;
    final SidebarState state;
    private final VBox side, buttons;
    private final Label brand, pinTitle;
    private final VBox pins;
    private final MenuButton profile;
    private final Map<String,ToggleButton> nav;
    private final Preferences prefs;
    private final MotionEngine motion;
    private final Map<Node,TranslateTransition> shifts=new IdentityHashMap<>();
    private ToggleButton pressed;
    private List<String> originalOrder;
    private double pressY, pressOffset, resizeX, originalWidth;
    private boolean dragging, resizing, cancelledRelease;
    private final Region edge=new Region();
    private final ScrollPane navigationScroll;
    private final javafx.beans.property.DoubleProperty reveal=new javafx.beans.property.SimpleDoubleProperty(1);
    private Timeline slide;
    private final javafx.scene.shape.Rectangle clip=new javafx.scene.shape.Rectangle();
    SidebarController(VBox side,VBox buttons,Label brand,Label pinTitle,VBox pins,MenuButton profile,Map<String,ToggleButton> nav,Preferences prefs,MotionEngine motion){
        this.side=side;this.buttons=buttons;this.brand=brand;this.pinTitle=pinTitle;this.pins=pins;this.profile=profile;this.nav=nav;this.prefs=prefs;this.motion=motion;
        state=new SidebarState(new ArrayList<>(nav.keySet()),prefs);
        // Keep the account control anchored at the bottom, even with many pins or spacious rows.
        side.getChildren().removeAll(buttons,pinTitle,pins);side.getChildren().removeIf(n->n instanceof Region&&n.getClass()==Region.class);
        VBox navigationContent=new VBox(5,buttons,pinTitle,pins);navigationContent.setMinWidth(0);
        navigationScroll=new ScrollPane(navigationContent);navigationScroll.setId("sidebar-navigation-scroll");
        navigationScroll.getStyleClass().add("sidebar-navigation-scroll");navigationScroll.setFitToWidth(true);
        navigationScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        navigationScroll.setMinHeight(0);navigationScroll.setMinWidth(0);navigationScroll.setFocusTraversable(false);
        VBox.setVgrow(navigationScroll,Priority.ALWAYS);side.getChildren().add(1,navigationScroll);
        for(ToggleButton button:nav.values())button.focusedProperty().addListener((o,a,b)->{if(b)revealFocused(button,navigationContent);});
        edge.setId("sidebar-resize");edge.setMinWidth(5);edge.setPrefWidth(5);edge.setMaxWidth(5);edge.getStyleClass().add("sidebar-resize");edge.setCursor(Cursor.H_RESIZE);
        host=new HBox(side,edge);host.setId("sidebar-host");host.getStyleClass().add("sidebar-host");
        edge.addEventFilter(MouseEvent.MOUSE_PRESSED,e->{if(e.getButton()==MouseButton.PRIMARY){resizing=true;resizeX=e.getScreenX();originalWidth=state.width;e.consume();}});
        edge.addEventFilter(MouseEvent.MOUSE_DRAGGED,e->{if(resizing){state.width=SidebarState.clamp(originalWidth+e.getScreenX()-resizeX,e.isShiftDown());layoutWidth();e.consume();}});
        edge.addEventFilter(MouseEvent.MOUSE_RELEASED,e->{if(resizing){resizing=false;state.save(prefs);e.consume();}});
        for(var entry:nav.entrySet())install(entry.getKey(),entry.getValue());
        rebuild();layoutWidth();host.setClip(clip);clip.heightProperty().bind(host.heightProperty());clip.widthProperty().bind(host.widthProperty());reveal.addListener((o,a,b)->layoutReveal());reveal.set(state.collapsed?0:1);layoutReveal();
    }
    private void revealFocused(Node button,VBox content){
        if(button.getScene()==null)return;
        var b=content.sceneToLocal(button.localToScene(button.getBoundsInLocal()));
        double view=navigationScroll.getViewportBounds().getHeight(),travel=content.getHeight()-view;
        if(travel<=0)return;double start=navigationScroll.getVvalue()*travel;
        if(b.getMinY()<start)navigationScroll.setVvalue(Math.clamp(b.getMinY()/travel,0,1));
        else if(b.getMaxY()>start+view)navigationScroll.setVvalue(Math.clamp((b.getMaxY()-view)/travel,0,1));
    }
    void reload(){cancel();if(slide!=null)slide.stop();var loaded=new SidebarState(state.defaults,prefs);state.order.clear();state.order.addAll(loaded.order);state.hidden.clear();state.hidden.addAll(loaded.hidden);state.width=loaded.width;state.collapsed=loaded.collapsed;rebuild();layoutWidth();reveal.set(state.collapsed?0:1);layoutReveal();}
    void toggle(){setCollapsed(!state.collapsed);}
    void setCollapsed(boolean value){cancel();state.collapsed=value;if(slide!=null)slide.stop();double target=value?0:1;if(!motion.enabled()){reveal.set(target);layoutReveal();}else{host.setManaged(true);host.setVisible(true);slide=new Timeline(new KeyFrame(Duration.millis(Math.max(1,220*Math.abs(reveal.get()-target))),new KeyValue(reveal,target,Interpolator.EASE_BOTH)));slide.play();}state.save(prefs);}
    private void layoutReveal(){double f=reveal.get(),w=state.width+5,shown=w*f;host.setMinWidth(shown);host.setPrefWidth(shown);host.setMaxWidth(shown);side.setTranslateX(shown-w);edge.setTranslateX(shown-w);host.setVisible(f>0||!state.collapsed);host.setManaged(host.isVisible());}
    void setWidth(double width){cancel();state.width=SidebarState.clamp(width,false);layoutWidth();setCollapsed(false);}
    private void layoutWidth(){
        double w=state.width;boolean compact=w<100;side.setMinWidth(w);side.setPrefWidth(w);side.setMaxWidth(w);
        side.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("compact"),compact);
        for(var entry:nav.entrySet()){ToggleButton b=entry.getValue();b.setContentDisplay(compact?ContentDisplay.GRAPHIC_ONLY:ContentDisplay.LEFT);b.setAlignment(compact?Pos.CENTER:Pos.CENTER_LEFT);b.setMinWidth(0);}
        brand.setContentDisplay(compact?ContentDisplay.GRAPHIC_ONLY:ContentDisplay.LEFT);brand.setAlignment(compact?Pos.CENTER:Pos.CENTER_LEFT);
        profile.setContentDisplay(compact?ContentDisplay.GRAPHIC_ONLY:ContentDisplay.LEFT);if(!profile.getStyleClass().contains("profile-menu"))profile.getStyleClass().add("profile-menu");profile.setAlignment(compact?Pos.CENTER:Pos.CENTER_LEFT);
        for(Node n:List.of(pinTitle,pins)){n.setVisible(!compact);n.setManaged(!compact);}layoutReveal();
    }
    private void rebuild(){buttons.getChildren().setAll(state.visible().stream().map(nav::get).toList());}
    private void install(String key,ToggleButton b){
        b.setId("nav-"+state.defaults.indexOf(key));b.setTooltip(UiLanguage.tooltip(key));
        b.addEventFilter(MouseEvent.MOUSE_PRESSED,e->{if(e.getButton()!=MouseButton.PRIMARY)return;cancelledRelease=false;pressed=b;pressY=e.getScreenY();pressOffset=e.getScreenY()-b.localToScreen(b.getBoundsInLocal()).getMinY();originalOrder=List.copyOf(state.order);dragging=false;});
        b.addEventFilter(MouseEvent.MOUSE_DRAGGED,e->{if(pressed!=b||cancelledRelease)return;if(!dragging&&Math.abs(e.getScreenY()-pressY)<6)return;if(!dragging){dragging=true;b.disarm();b.setViewOrder(-1);b.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("reordering"),true);}
            var visible=state.visible();int old=visible.indexOf(key);double y=buttons.screenToLocal(e.getScreenX(),e.getScreenY()).getY();String target=null;boolean after=false;
            if(old>0){ToggleButton candidate=nav.get(visible.get(old-1));if(y<candidate.getLayoutY()+candidate.getHeight()/2){target=visible.get(old-1);}}
            if(target==null&&old<visible.size()-1){ToggleButton candidate=nav.get(visible.get(old+1));if(y>candidate.getLayoutY()+candidate.getHeight()/2){target=visible.get(old+1);after=true;}}
            if(target!=null){Map<Node,Double> positions=new IdentityHashMap<>();for(Node n:buttons.getChildren())positions.put(n,n.getLayoutY()+n.getTranslateY());state.move(key,target,after);rebuild();buttons.layout();for(Node n:buttons.getChildren())if(n!=b)animate(n,positions.getOrDefault(n,n.getLayoutY())-n.getLayoutY());}
            b.setTranslateY(y-pressOffset-b.getLayoutY());e.consume();});
        b.addEventFilter(MouseEvent.MOUSE_RELEASED,e->{if(pressed==b&&dragging){b.disarm();finishDrag(true);e.consume();}else if(cancelledRelease){b.disarm();cancelledRelease=false;e.consume();}else pressed=null;});
    }
    private void animate(Node n,double start){TranslateTransition old=shifts.remove(n);if(old!=null)old.stop();n.setTranslateY(0);if(!motion.enabled())return;n.setTranslateY(start);TranslateTransition t=new TranslateTransition(Duration.millis(140),n);t.setToY(0);t.setInterpolator(Interpolator.EASE_BOTH);shifts.put(n,t);t.setOnFinished(e->shifts.remove(n,t));t.play();}
    private void finishDrag(boolean commit){if(pressed==null)return;ToggleButton b=pressed;if(!commit&&originalOrder!=null){state.order.clear();state.order.addAll(originalOrder);rebuild();buttons.layout();}for(var entry:shifts.entrySet()){entry.getValue().stop();entry.getKey().setTranslateY(0);}shifts.clear();b.setTranslateY(0);b.setViewOrder(0);b.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("reordering"),false);pressed=null;dragging=false;if(commit)state.save(prefs);}
    boolean cancel(){if(resizing){resizing=false;state.width=originalWidth;layoutWidth();return true;}if(dragging){pressed.disarm();finishDrag(false);cancelledRelease=true;return true;}return false;}
    Node settings(java.util.function.Supplier<Theme> theme){MenuButton options=UiLanguage.localized(new MenuButton(),"Разделы боковой панели");options.setId("nav-settings");MorphMenuSkin.install(options,theme,motion);options.setOnShowing(e->{options.getItems().clear();for(String key:state.order){CheckMenuItem item=UiLanguage.localized(new CheckMenuItem(),key);item.setSelected(!state.hidden.contains(key));item.setOnAction(a->{if(item.isSelected())state.hidden.remove(key);else state.hidden.add(key);rebuild();state.save(prefs);});options.getItems().add(item);}options.getItems().add(new SeparatorMenuItem());MenuItem reset=UiLanguage.localized(new MenuItem(),"Восстановить боковую панель");reset.setOnAction(a->{cancel();state.reset();rebuild();layoutWidth();setCollapsed(false);});options.getItems().add(reset);});
        Button standard=UiLanguage.localized(new Button(),"Стандартное меню"),compact=UiLanguage.localized(new Button(),"Компактное меню");standard.setOnAction(e->setWidth(SidebarState.STANDARD));compact.setOnAction(e->setWidth(SidebarState.COMPACT));return new FlowPane(8,8,standard,compact,options);}
}
