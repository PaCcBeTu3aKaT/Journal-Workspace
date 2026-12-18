package workspace;

import javafx.scene.control.ComboBox;
import javafx.scene.control.ListView;
import javafx.scene.control.skin.ComboBoxListViewSkin;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.event.EventHandler;
import java.util.function.Supplier;

/** Keep JavaFX's real ComboBox, cell factories, keyboard behavior and selection model. */
final class MorphComboSkin<T> extends ComboBoxListViewSkin<T> {
    private final MorphSurface surface;
    private final ComboBox<T> combo;
    private boolean nativePopup;
    private final Supplier<Theme> theme;
    private KeyCode suppressRelease;
    private final EventHandler<KeyEvent> keyPressed=this::keyPressed;
    private final EventHandler<KeyEvent> keyReleased=e->{if(e.getCode()==suppressRelease){suppressRelease=null;e.consume();}};
    MorphComboSkin(ComboBox<T> combo,Supplier<Theme> theme,MotionEngine motion){
        super(combo);this.combo=combo;this.theme=theme;surface=new MorphSurface(combo,theme,motion,combo::hide);combo.addEventFilter(KeyEvent.KEY_PRESSED,keyPressed);combo.addEventFilter(KeyEvent.KEY_RELEASED,keyReleased);
    }
    @Override protected double computePrefWidth(double height,double top,double right,double bottom,double left){
        // JavaFX normally includes the popup ListView's preferred width in the anchor's width.
        // Our list changes CSS parent on open; measuring it would move neighbouring controls.
        if(combo==null||theme==null)return super.computePrefWidth(height,top,right,bottom,left);
        var text=new javafx.scene.text.Text();text.setFont(javafx.scene.text.Font.font("PT Sans",theme.get().fontSize()));
        double best=0;var converter=combo.getConverter();
        for(int i=0;i<Math.min(120,combo.getItems().size());i++){
            T item=combo.getItems().get(i);String label=converter==null?java.util.Objects.toString(item,""):converter.toString(item);
            text.setText(java.util.Objects.toString(label,""));best=Math.max(best,text.getLayoutBounds().getWidth());
        }
        var display=getDisplayNode();if(display!=null)best=Math.max(best,display.prefWidth(height));
        return Math.max(100,Math.min(440,Math.ceil(best+30+left+right)));
    }
    @Override public void show(){
        var list=(ListView<?>)getPopupContent();list.setManaged(true);list.setVisible(true);list.setFocusTraversable(false);
        double width=Math.max(combo.getWidth(),Math.min(520,Math.max(list.prefWidth(-1)+6,computePrefWidth(-1,0,6,0,6)+22)));
        double rowHeight=UiDensity.from(combo).popupRow(theme.get().fontSize());
        list.setFixedCellSize(rowHeight);
        double height=Math.max(rowHeight+14,Math.min(combo.getItems().size(),Math.max(1,combo.getVisibleRowCount()))*rowHeight+14);
        nativePopup=!surface.open(list,width,height,false,combo.lookup(".arrow"));if(nativePopup)super.show();else if(!combo.getItems().isEmpty()){int i=Math.max(0,combo.getSelectionModel().getSelectedIndex());list.getFocusModel().focus(i);reveal(list,i);}
    }
    private void reveal(ListView<?> list,int index){
        // VirtualFlow.scrollTo(last) can place the last item at the top even when all items fit.
        // Keep short lists at the start; scroll longer lists only when the focused row is not visible.
        double available=Math.max(0,list.getHeight()-4);
        if(combo.getItems().size()*list.getFixedCellSize()<=available+1){list.scrollTo(0);return;}
        var cell=list.lookupAll(".list-cell").stream().filter(n->n instanceof javafx.scene.control.ListCell<?> c&&c.getIndex()==index&&!c.isEmpty()).findFirst().orElse(null);
        if(cell!=null){var b=list.sceneToLocal(cell.localToScene(cell.getLayoutBounds()));if(b.getMinY()>=0&&b.getMaxY()<=list.getHeight())return;}
        list.scrollTo(index);
    }
    private void keyPressed(KeyEvent e){
        if(!combo.isShowing()||nativePopup)return;
        ListView<?> list=(ListView<?>)getPopupContent();int size=combo.getItems().size();
        if(size==0)return;
        int i=Math.max(0,list.getFocusModel().getFocusedIndex()),next=i;
        switch(e.getCode()){
            case UP->next=i-1;case DOWN->next=i+1;case HOME->next=0;case END->next=size-1;
            case PAGE_UP->next=i-Math.max(1,combo.getVisibleRowCount()-1);
            case PAGE_DOWN->next=i+Math.max(1,combo.getVisibleRowCount()-1);
            case ENTER,SPACE->{suppressRelease=e.getCode();e.consume();combo.hide();combo.getSelectionModel().select(i);return;}
            default->{return;}
        }
        next=Math.clamp(next,0,size-1);list.getFocusModel().focus(next);reveal(list,next);e.consume();
    }
    @Override public void hide(){if(surface==null)return;if(nativePopup){super.hide();nativePopup=false;}else surface.close();}
    @Override public void dispose(){if(surface!=null)surface.finish();combo.removeEventFilter(KeyEvent.KEY_PRESSED,keyPressed);combo.removeEventFilter(KeyEvent.KEY_RELEASED,keyReleased);super.dispose();}
    static <T> void install(ComboBox<T> combo,Supplier<Theme> theme,MotionEngine motion){if(!combo.isEditable()&&!(combo.getSkin() instanceof MorphComboSkin<?>))combo.setSkin(new MorphComboSkin<>(combo,theme,motion));}
}
