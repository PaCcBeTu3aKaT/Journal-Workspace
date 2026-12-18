package workspace;

import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.text.Text;
import jfx.incubator.scene.control.richtext.*;
import jfx.incubator.scene.control.richtext.model.*;
import java.util.*;
import java.util.function.Supplier;

/** View-only folding using public paragraph/decorator API. Export delegates the original segments. */
final class CodeFolding {
    private final CodeArea area;private final String extension;private final Runnable refresh;private final NavigableMap<Integer,FoldRegions.Range> ranges=new TreeMap<>();private final Set<Integer> collapsed=new HashSet<>();private final BitSet hidden=new BitSet();
    private boolean stale=true;
    CodeFolding(CodeArea area,String extension,Runnable refresh){this.area=area;this.extension=extension;this.refresh=refresh;}
    void rebuild(){ranges.clear();for(var r:FoldRegions.scan(area.getText(),extension))ranges.putIfAbsent(r.start(),r);stale=false;}
    void edit(){stale=true;collapsed.clear();hidden.clear();}
    boolean hasFolds(){return !collapsed.isEmpty();}
    boolean hidden(int line){return hidden.get(line);}
    private void update(){hidden.clear();for(int start:collapsed){var r=ranges.get(start);if(r!=null)hidden.set(start+1,r.end()+1);}refresh.run();}
    void toggleAtCaret(){TextPos p=area.getCaretPosition();if(p==null)return;if(stale)rebuild();int line=p.index();var range=ranges.get(line);if(range==null)range=ranges.headMap(line,true).descendingMap().values().stream().filter(r->r.hides(line)).findFirst().orElse(null);if(range!=null)toggle(range.start());}
    void toggle(int line){if(stale)rebuild();var r=ranges.get(line);if(r==null)return;if(!collapsed.remove(line)){collapsed.add(line);TextPos p=area.getCaretPosition(),a=area.getAnchorPosition();if(p!=null&&a!=null&&(r.hides(p.index())||r.hides(a.index())))area.select(TextPos.ofLeading(line,0));}update();}
    void expandAll(){if(!collapsed.isEmpty()){collapsed.clear();update();}}
    void reveal(int line){if(hidden.get(line)){collapsed.removeIf(n->{var r=ranges.get(n);return r!=null&&r.hides(line);});update();}}
    SyntaxDecorator decorate(SyntaxDecorator original){return new SyntaxDecorator(){public RichParagraph createRichParagraph(CodeTextModel model,int index){var base=original.createRichParagraph(model,index);return hidden(index)?new HiddenParagraph(base):base;}public void handleChange(CodeTextModel model,TextPos start,TextPos end,int charsTop,int lines,int charsBottom){original.handleChange(model,start,end,charsTop,lines,charsBottom);}};}
    SideDecorator gutter(){return new SideDecorator(){public double getPrefWidth(double available){Text t=new Text("0".repeat(Math.max(2,Integer.toString(area.getParagraphCount()).length())));t.setFont(area.getFont());return Math.ceil(t.getLayoutBounds().getWidth())+30;}public Node getMeasurementNode(int i){return number(i);}public Node getNode(int line){if(hidden(line))return zero();return number(line);}};}
    private Node number(int line){Label num=new Label(Integer.toString(line+1));num.fontProperty().bind(area.fontProperty());num.getStyleClass().add("line-number");num.setAlignment(Pos.CENTER_RIGHT);num.setMaxWidth(Double.MAX_VALUE);HBox.setHgrow(num,Priority.ALWAYS);Region mark=new Region();mark.setMinWidth(16);mark.setPrefWidth(16);HBox row=new HBox(4,num,mark);row.setAlignment(Pos.CENTER_RIGHT);row.getStyleClass().add("fold-gutter");if(ranges.containsKey(line)){Node glyph=Icons.icon(collapsed.contains(line)?"chevron-right":"chevron-down",12);StackPane click=new StackPane(glyph);click.setMinWidth(16);click.setPrefWidth(16);click.setCursor(javafx.scene.Cursor.HAND);click.setId("fold-line-"+line);Tooltip.install(click,new Tooltip(UiLanguage.text(collapsed.contains(line)?"Развернуть блок":"Свернуть блок")+" ("+(ranges.get(line).end()-line)+")"));click.setOnMousePressed(e->e.consume());click.setOnMouseClicked(e->{toggle(line);area.requestFocus();e.consume();});row.getChildren().set(1,click);}return row;}
    private static Region zero(){Region r=new Region();r.setMinSize(0,0);r.setPrefSize(0,0);r.setMaxSize(0,0);r.setMouseTransparent(true);return r;}
    /** Unlike RichParagraph.of(), this preserves all segments during export, copy, save and undo. */
    private static final class HiddenParagraph extends RichParagraph {private final RichParagraph base;HiddenParagraph(RichParagraph base){this.base=base;}@Override public Supplier<Region> getParagraphRegion(){return CodeFolding::zero;}@Override public String getPlainText(){return base.getPlainText();}@Override public int getSegmentCount(){return base.getSegmentCount();}@Override public StyledSegment getSegment(int i){return base.getSegment(i);}@Override public StyleAttributeMap getParagraphAttributes(){return base.getParagraphAttributes();}}
}
