package workspace;

import javafx.scene.control.*;
import javafx.scene.input.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import jfx.incubator.scene.control.richtext.RichTextArea;
import jfx.incubator.scene.control.richtext.TextPos;
import jfx.incubator.scene.control.richtext.model.SimpleViewOnlyStyledModel;
import jfx.incubator.scene.control.richtext.model.StyleAttributeMap;
import java.util.*;
import java.util.regex.*;

/** Read-only formatted Markdown, using JavaFX native selection. Never executes HTML. */
final class MarkdownPreview {
    private static final Pattern INLINE=Pattern.compile("(!?\\[[^]]*\\]\\([^)]*\\)|`[^`]+`|\\*\\*[^*]+\\*\\*|\\*[^*]+\\*|\\[[^]]+\\]\\([^)]*\\))");
    static VBox render(String text){return render(text,Theme.GRAPHITE);}
    static VBox render(String text,Theme theme){return render(text,theme,Map.of(),null);}
    static VBox render(String text,Theme theme,Map<String,Object> images,java.util.function.Consumer<String> openLink){
        var model=new SimpleViewOnlyStyledModel();boolean code=false,first=true,comment=false;String[] lines=text.split("\\R",-1);
        for(int i=0;i<Math.min(lines.length,2500);i++){
            String line=lines[i];if(line.stripLeading().startsWith("```")&&!comment){code=!code;continue;}
            if(!code){StringBuilder clean=new StringBuilder();int start=0;while(start<line.length()){if(comment){int end=line.indexOf("-->",start);if(end<0)break;comment=false;start=end+3;}else{int begin=line.indexOf("<!--",start);if(begin<0){clean.append(line.substring(start));break;}clean.append(line,start,begin);comment=true;start=begin+4;}}line=clean.toString();if(line.isBlank()&&(comment||lines[i].contains("<!--")||lines[i].contains("-->")))continue;}
            if(!first)model.nl();first=false;
            if(!code&&i+1<lines.length&&line.contains("|")&&lines[i+1].matches("\\s*\\|?\\s*:?-{3,}:?\\s*(\\|\\s*:?-{3,}:?\\s*)+\\|?\\s*")){List<String[]> table=new ArrayList<>();table.add(cells(line));i++;while(i+1<lines.length&&lines[i+1].contains("|")&&table.size()<100)table.add(cells(lines[++i]));model.addNodeSegment(()->tableNode(table));continue;}
            int level=0;while(level<Math.min(6,line.length())&&line.charAt(level)=='#')level++;
            if(code)model.addSegment(line,style(theme,0,"code"));else if(level>0&&level<line.length()&&line.charAt(level)==' ')inline(model,theme,line.substring(level+1),level,images,openLink);else inline(model,theme,line.replaceFirst("^\\s*[-*+]\\s+","•  "),0,images,openLink);
        }
        if(lines.length>2500)model.nl().addSegment("… остальной текст доступен в исходном виде",style(theme,0,""));
        RichTextArea area=new RichTextArea();area.setModel(model);area.setEditable(false);area.setWrapText(true);area.setId("markdown-selectable");area.getStyleClass().add("markdown-rich");area.setPrefHeight(450);area.setMinHeight(160);VBox.setVgrow(area,Priority.ALWAYS);
        TextField search=new TextField();UiLanguage.prompt(search,"Поиск в документе");search.setManaged(false);search.setVisible(false);
        Runnable showSearch=()->{search.setManaged(true);search.setVisible(true);search.requestFocus();};Runnable copy=()->area.copy(DataFormat.PLAIN_TEXT);Runnable all=()->{area.selectAll();area.requestFocus();};
        int[] previous={-1,-1};search.textProperty().addListener((o,a,b)->{previous[0]=-1;previous[1]=-1;});search.setOnAction(e->{String q=search.getText().toLowerCase(Locale.ROOT);if(q.isEmpty())return;int n=area.getParagraphCount();if(n==0)return;for(int k=0;k<=n;k++){int p=(Math.max(0,previous[0])+k)%n;String line=area.getPlainText(p).toLowerCase(Locale.ROOT);int at=line.indexOf(q,k==0&&previous[0]==p?previous[1]+1:0);if(at>=0){previous[0]=p;previous[1]=at;area.select(TextPos.ofLeading(p,at),TextPos.ofLeading(p,at+q.length()));area.requestFocus();break;}}});
        Button cp=UiLanguage.localized(new Button(),"Копировать выделенное"),sa=UiLanguage.localized(new Button(),"Выделить всё"),fi=UiLanguage.localized(new Button(),"Найти");cp.setOnAction(e->copy.run());sa.setOnAction(e->all.run());fi.setOnAction(e->showSearch.run());
        VBox page=new VBox(8,new HBox(6,cp,sa,fi),search,area);page.getStyleClass().add("markdown-document");page.addEventFilter(KeyEvent.KEY_PRESSED,e->{if(e.isShortcutDown()&&e.getCode()==KeyCode.F){showSearch.run();e.consume();}});
        ContextMenu menu=new AnimatedContextMenu();MenuItem c=UiLanguage.localized(new MenuItem(),"Копировать"),a=UiLanguage.localized(new MenuItem(),"Выделить всё"),f=UiLanguage.localized(new MenuItem(),"Найти");c.setOnAction(e->copy.run());a.setOnAction(e->all.run());f.setOnAction(e->showSearch.run());menu.getItems().addAll(c,a,f);area.setContextMenu(menu);return page;
    }
    private static String[] cells(String line){return line.strip().replaceFirst("^\\|","").replaceFirst("\\|$","").split("\\|",-1);}
    private static GridPane tableNode(List<String[]> table){GridPane grid=new GridPane();grid.setHgap(1);grid.setVgap(1);grid.setStyle("-fx-background-color:-jw-surface;");for(int r=0;r<table.size();r++){String[] row=table.get(r);for(int c=0;c<Math.min(12,row.length);c++){Label label=new Label(row[c].strip());label.setWrapText(true);label.setMaxWidth(230);label.setPadding(new javafx.geometry.Insets(6,10,6,10));label.setStyle("-fx-background-color:"+(r%2==0?"-jw-side":"-jw-bg")+";"+(r==0?"-fx-font-weight:bold;":""));label.setMinWidth(80);grid.add(label,c,r);}}return grid;}
    private static StyleAttributeMap style(Theme t,int h,String type){return StyleAttributeMap.builder().setFontFamily(type.equals("code")?"Monospaced":"PT Sans").setFontSize(t.fontSize()+(h>0?Math.max(2,12-h*2):0)).setTextColor(Color.web(type.equals("link")?t.accent():t.text())).setBold(h>0||type.equals("bold")).setItalic(type.equals("italic")).setUnderline(type.equals("link")).build();}
    private static void inline(SimpleViewOnlyStyledModel model,Theme t,String line,int h,Map<String,Object> images,java.util.function.Consumer<String> openLink){Matcher m=INLINE.matcher(line);int at=0;while(m.find()){if(m.start()>at)model.addSegment(line.substring(at,m.start()),style(t,h,""));String v=m.group();if(v.startsWith("`"))model.addSegment(v.substring(1,v.length()-1),style(t,h,"code"));else if(v.startsWith("**"))model.addSegment(v.substring(2,v.length()-2),style(t,h,"bold"));else if(v.startsWith("*"))model.addSegment(v.substring(1,v.length()-1),style(t,h,"italic"));else {int close=v.indexOf(']');String label=v.substring(v.startsWith("!")?2:1,close),url=v.substring(close+2,v.length()-1);if(v.startsWith("!")){Object image=images.get(url);if(image instanceof ImagePreviewData data)model.addNodeSegment(()->{var img=new javafx.scene.image.Image(new java.io.ByteArrayInputStream(data.bytes()),640,480,true,true);var iv=new javafx.scene.image.ImageView(img);iv.setPreserveRatio(true);iv.setAccessibleText(label);return iv;});else if(image instanceof SvgPreview.Data svg)model.addNodeSegment(()->{var view=new SvgPreviewView(svg);view.setPrefSize(480,260);view.setAccessibleText(label);return view;});else model.addSegment("[Изображение: "+label+"]",style(t,h,"link"));}else if(openLink!=null)model.addNodeSegment(()->{Hyperlink link=new Hyperlink(label);link.setOnAction(e->openLink.accept(url));return link;});else model.addSegment(label,style(t,h,"link"));}at=m.end();}if(at<line.length()||line.isEmpty())model.addSegment(line.substring(at),style(t,h,""));}
}
