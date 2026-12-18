package workspace;

import javafx.geometry.*;
import javafx.scene.control.*;
import javafx.scene.image.*;
import javafx.scene.input.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.text.TextAlignment;
import jfx.incubator.scene.control.richtext.*;
import jfx.incubator.scene.control.richtext.model.*;
import java.io.*;
import java.util.*;

/** Selectable native Word view; actual paginated fidelity is an optional separate engine. */
final class WordPreviewView extends BorderPane {
    private final OfficePreview.Word data;private final RichTextArea area=new RichTextArea();private final TextField search=new TextField();private final Label status=new Label(),zoomText=new Label("100%");private double zoom=1;
    WordPreviewView(OfficePreview.Word data){this.data=data;setMinSize(0,0);setPrefSize(760,600);area.setEditable(false);area.setWrapText(true);area.setId("word-selectable");area.getStyleClass().add("office-word");area.setPrefSize(740,550);area.setMaxWidth(780);area.setMinHeight(80);StackPane pages=new StackPane(area);pages.setMinSize(0,0);pages.setAlignment(Pos.TOP_CENTER);pages.setPadding(new Insets(12));setCenter(pages);
        UiLanguage.prompt(search,"Найти в документе");search.setId("word-search");search.setOnAction(e->find());Region space=new Region();HBox.setHgrow(space,Priority.ALWAYS);HBox toolbar=new HBox(6,search,PreviewControls.icon("search","Найти далее",this::find),PreviewControls.icon("copy","Копировать выделенное",area::copy),space,PreviewControls.icon("zoom-out","Уменьшить",()->zoom(-.1)),zoomText,PreviewControls.icon("zoom-in","Увеличить",()->zoom(.1)));toolbar.setAlignment(Pos.CENTER_LEFT);HBox.setHgrow(search,Priority.SOMETIMES);setTop(toolbar);status.getStyleClass().add("muted");status.setWrapText(true);setBottom(status);BorderPane.setMargin(status,new Insets(4,0,0,0));addEventFilter(KeyEvent.KEY_PRESSED,e->{if(e.isShortcutDown()&&e.getCode()==KeyCode.F){search.requestFocus();e.consume();}});rebuild();}
    private void zoom(double d){zoom=Math.max(.6,Math.min(1.8,zoom+d));zoomText.setText(Math.round(100*zoom)+"%");rebuild();}
    private void rebuild(){var model=new SimpleViewOnlyStyledModel();boolean first=true;for(var block:data.blocks()){
        if(!first)model.nl();first=false;String style=block.style().toLowerCase(Locale.ROOT);boolean heading=style.contains("heading")||style.contains("title");var paragraph=StyleAttributeMap.builder().setSpaceAbove((heading?6:block.before())*zoom).setSpaceBelow(Math.max(3,block.after())*zoom).setTextAlignment(switch(block.alignment()){case "center"->TextAlignment.CENTER;case "right"->TextAlignment.RIGHT;case "both"->TextAlignment.JUSTIFY;default->TextAlignment.LEFT;});if(block.tableRow())paragraph.setTabStops(160*zoom,300*zoom,440*zoom,580*zoom);if(block.list())paragraph.setBullet("•").setSpaceLeft(14*zoom);model.setParagraphAttributes(paragraph.build());
        for(var r:block.runs()){if(r.image()!=null){Image image=new Image(new ByteArrayInputStream(r.image()),Math.min(540,480*zoom),Math.min(420,360*zoom),true,true);if(!image.isError())model.addNodeSegment(()->{ImageView iv=new ImageView(image);iv.setPreserveRatio(true);return iv;});continue;}String family=r.font()==null||r.font().isBlank()?"PT Sans":r.font();double font=r.points()>0?Math.max(8,Math.min(72,r.points()*4/3)):heading?19:14;Color color=r.color()==null?Color.web("#252525"):Color.web(r.color());var format=StyleAttributeMap.builder().setFontFamily(family).setFontSize(font*zoom).setTextColor(color).setBold(heading||r.bold()).setItalic(r.italic()).setUnderline(r.underline()).build();model.addSegment(r.text(),format);}
    }area.setModel(model);area.setContentPadding(new Insets(36*zoom));area.setMaxWidth(780*zoom);status.setText(data.limited()?"Часть содержимого скрыта.":"");status.setVisible(data.limited());status.setManaged(data.limited());}
    private void find(){String needle=search.getText();if(needle.isBlank())return;String q=needle.toLowerCase(Locale.ROOT);int paragraphs=area.getModel().size();if(paragraphs==0)return;TextPos caret=area.getCaretPosition();int start=caret==null?0:caret.index(),offset=caret==null?0:caret.offset();for(int k=0;k<=paragraphs;k++){int p=(start+k)%paragraphs;String raw=area.getPlainText(p),hay=raw.toLowerCase(Locale.ROOT);int i=hay.indexOf(q,k==0?offset:0);if(i>=0){area.requestFocus();area.select(TextPos.ofLeading(p,i),TextPos.ofLeading(p,Math.min(raw.length(),i+needle.length())));status.setManaged(true);status.setVisible(true);status.setText("Найдено в абзаце "+(p+1));return;}}status.setManaged(true);status.setVisible(true);status.setText("Совпадений нет");}
}
