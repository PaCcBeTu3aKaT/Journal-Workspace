package workspace;

import javafx.geometry.*;
import javafx.scene.Group;
import javafx.scene.image.*;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.StackPane;

/** A bounded viewport. Image dimensions never dictate window dimensions. */
final class ImageViewport extends ScrollPane {
    private final ImageView view=new ImageView();
    private final javafx.scene.canvas.Canvas overlay=new javafx.scene.canvas.Canvas();
    private final StackPane layers=new StackPane(view,overlay);
    private final Group picture=new Group(layers);
    private java.util.List<PdfPreview.Glyph> glyphs=java.util.List.of();private java.util.Set<Integer> matches=java.util.Set.of();private int anchor=-1,end=-1;
    private final StackPane surface=new StackPane(picture);
    private double zoom=1;private int rotation;private boolean fit=true,limitFit;
    ImageViewport(){
        setId("preview-viewport");setPannable(true);setFitToHeight(false);setFitToWidth(false);setMinSize(0,0);setPrefViewportWidth(640);setPrefViewportHeight(440);
        overlay.setMouseTransparent(true);overlay.setFocusTraversable(true);overlay.setOnMousePressed(e->{if(!glyphs.isEmpty()&&e.getButton()==javafx.scene.input.MouseButton.PRIMARY){overlay.requestFocus();anchor=end=nearest(e.getX(),e.getY());paint();e.consume();}});overlay.setOnMouseDragged(e->{if(anchor>=0){end=nearest(e.getX(),e.getY());paint();e.consume();}});overlay.setOnKeyPressed(e->{if(e.isShortcutDown()&&e.getCode()==javafx.scene.input.KeyCode.C){copySelection();e.consume();}});
        view.setPreserveRatio(true);view.setSmooth(true);surface.setAlignment(Pos.CENTER);surface.setPadding(new Insets(8));setContent(surface);
        viewportBoundsProperty().addListener((o,a,b)->resizeImage());
        addEventFilter(javafx.scene.input.ScrollEvent.SCROLL,e->{if(e.isControlDown()){zoom(e.getDeltaY()>0?1.15:1/1.15);e.consume();}});
    }
    void image(Image image){view.setImage(image);resizeImage();}
    Image image(){return view.getImage();}
    void limitFitToOriginal(){limitFit=true;resizeImage();}
    void fit(){fit=true;zoom=1;resizeImage();}
    void actual(){fit=false;zoom=1;resizeImage();}
    void zoom(double factor){double current=scale();fit=false;zoom=Math.max(.08,Math.min(5,current*factor));resizeImage();}
    void rotate(int direction){rotation=Math.floorMod(rotation+direction*90,360);layers.setRotate(rotation);resizeImage();}
    int rotation(){return rotation;}
    int percent(){return (int)Math.round(scale()*100);}
    void glyphs(java.util.List<PdfPreview.Glyph> list){glyphs=java.util.List.copyOf(list);anchor=end=-1;matches=java.util.Set.of();overlay.setMouseTransparent(glyphs.isEmpty());overlay.setCursor(glyphs.isEmpty()?javafx.scene.Cursor.DEFAULT:javafx.scene.Cursor.TEXT);setPannable(glyphs.isEmpty());paint();}
    void highlight(String query){matches=PdfGlyphSelection.matches(glyphs,query);paint();}
    String selectedText(){return PdfGlyphSelection.selected(glyphs,anchor,end);}
    void copySelection(){String text=selectedText();if(!text.isEmpty()){var content=new javafx.scene.input.ClipboardContent();content.putString(text);javafx.scene.input.Clipboard.getSystemClipboard().setContent(content);}}
    private int nearest(double x,double y){return PdfGlyphSelection.nearest(glyphs,x/Math.max(1,overlay.getWidth()),y/Math.max(1,overlay.getHeight()));}
    private void paint(){var gc=overlay.getGraphicsContext2D();double w=overlay.getWidth(),h=overlay.getHeight();gc.clearRect(0,0,w,h);for(int i=0;i<glyphs.size();i++){boolean selected=anchor>=0&&i>=Math.min(anchor,end)&&i<=Math.max(anchor,end);if(!selected&&!matches.contains(i))continue;var g=glyphs.get(i);gc.setFill(selected?javafx.scene.paint.Color.rgb(72,135,222,.43):javafx.scene.paint.Color.rgb(248,191,40,.44));gc.fillRect(g.x()*w,g.y()*h,g.w()*w,g.h()*h);}}
    private double scale(){Image img=image();if(img==null)return 1;if(!fit)return zoom;double w=img.getWidth(),h=img.getHeight();if(rotation%180!=0){double t=w;w=h;h=t;}Bounds b=getViewportBounds();double scale=Math.max(.02,Math.min((Math.max(32,b.getWidth()-18))/w,(Math.max(32,b.getHeight()-18))/h));return limitFit?Math.min(1,scale):scale;}
    private void resizeImage(){Image img=image();if(img==null)return;double s=scale();double w=img.getWidth()*s,h=img.getHeight()*s;view.setFitWidth(w);view.setFitHeight(h);overlay.setWidth(w);overlay.setHeight(h);paint();if(rotation%180!=0){double t=w;w=h;h=t;}Bounds b=getViewportBounds();double sw=Math.max(b.getWidth(),w+16),sh=Math.max(b.getHeight(),h+16);surface.setMinSize(sw,sh);surface.setPrefSize(sw,sh);}
}
