package workspace;

import jfx.incubator.scene.control.richtext.*;
import jfx.incubator.scene.control.richtext.model.*;
import javafx.scene.input.*;
import javafx.scene.control.*;
import java.io.*;
import java.util.*;
import java.util.regex.*;

/** Native JavaFX rich text; plain text is retained for search and accessible export. */
final class NoteEditor extends RichTextArea {
    private static final Pattern LIST=Pattern.compile("^(• |☐ |☑ |[0-9]+\\. )");
    NoteEditor(String plain,String rich,Runnable changed)throws IOException{
        setModel(new RichTextModel());setWrapText(true);getStyleClass().add("markdown-rich");setId("note-text");
        if(rich!=null&&!rich.isBlank()){
            // Decode into an unattached model before publishing it to the editor.
            // A failed read must never leave a partially populated live control.
            RichTextModel decoded=new RichTextModel();
            try{
                decoded.read(null,RichTextFormatHandler.DATA_FORMAT,new ByteArrayInputStream(Base64.getDecoder().decode(rich)));
            }catch(RuntimeException ex){throw new IOException("Не удалось прочитать форматированную заметку",ex);}
            setModel(decoded);
            // Some JavaFX parser failures end a read without throwing. Never accept a
            // partially decoded document as a successful open and overwrite its source.
            String persisted=Objects.toString(plain, "").replace("\r\n", "\n").replace('\r','\n');
            String restored=getText();
            if(!sameSearchText(persisted,restored))throw new IOException("Текст и форматированное представление заметки не совпадают; оригинал сохранён");
        }else appendText(Objects.toString(plain,""));
        clearUndoRedo();select(TextPos.ZERO);getModel().addListener(e->changed.run());
        addEventFilter(MouseEvent.MOUSE_PRESSED,e->{if(e.getButton()==MouseButton.PRIMARY)setInsertStyles(null);});
        addEventFilter(KeyEvent.KEY_PRESSED,e->{switch(e.getCode()){case LEFT,RIGHT,UP,DOWN,HOME,END,PAGE_UP,PAGE_DOWN,ESCAPE->setInsertStyles(null);default->{if(e.isShortcutDown()&&Set.of(KeyCode.Z,KeyCode.Y,KeyCode.A).contains(e.getCode()))setInsertStyles(null);}}});
        addEventFilter(KeyEvent.KEY_PRESSED,e->{if(!isEditable())return;if(e.isShortcutDown()){if(e.isShiftDown()&&e.getCode()==KeyCode.V){pastePlain();e.consume();return;}switch(e.getCode()){case B->toggle(StyleAttributeMap.BOLD);case I->toggle(StyleAttributeMap.ITALIC);case U->toggle(StyleAttributeMap.UNDERLINE);case V->{if(Clipboard.getSystemClipboard().hasImage()){try{pasteImage();}catch(IOException ex){showImageError(ex);} }else return;}default->{return;}}e.consume();}else if(e.getCode()==KeyCode.ENTER&&!e.isShiftDown()&&continueList())e.consume();});
        setLeftDecorator(new SideDecorator(){
            public double getPrefWidth(double height){return 24;}
            public javafx.scene.Node getMeasurementNode(int i){return new javafx.scene.layout.Region();}
            public javafx.scene.Node getNode(int i){
                if(i<0||i>=getParagraphCount()||!checkLine(i))return new javafx.scene.layout.Region();
                ToggleButton button=new ToggleButton();
                button.setSelected(getPlainText(i).startsWith("☑"));
                button.setAccessibleText(button.isSelected()?"Снять отметку":"Выполнить пункт");
                button.setFocusTraversable(false);button.getStyleClass().add("note-check");
                button.setMinSize(17,17);button.setMaxSize(17,17);button.setPrefSize(17,17);
                var tick=Icons.icon("check",13);tick.visibleProperty().bind(button.selectedProperty());button.setGraphic(tick);
                button.setOnAction(e->toggleTask(i));
                var container=new javafx.scene.layout.StackPane(button);container.setAlignment(javafx.geometry.Pos.TOP_LEFT);
                container.setPickOnBounds(false);
                return container;
            }
        });
        addEventFilter(MouseEvent.MOUSE_CLICKED,e->{
            if(!isEditable()||e.getButton()!=MouseButton.PRIMARY||e.getClickCount()!=1||!e.isStillSincePress())return;
            for(var n=e.getPickResult().getIntersectedNode();n!=null&&n!=this;n=n.getParent())if(n instanceof ButtonBase)return;
            var pt=sceneToLocal(e.getSceneX(),e.getSceneY());TextPos pos=getTextPosition(pt.getX(),pt.getY());
            if(pos!=null&&pos.offset()<=1&&checkLine(pos.index())){toggleTask(pos.index());e.consume();}
        });
    }
    private boolean checkLine(int index){
        String line=getPlainText(index);return line.startsWith("☐ ")||line.startsWith("☑ ");
    }
    void toggleTask(int index){
        if(!isEditable()||index<0||index>=getParagraphCount()||!checkLine(index))return;
        var selection=getSelection();
        replaceText(TextPos.ofLeading(index,0),TextPos.ofLeading(index,1),getPlainText(index).startsWith("☐")?"☑":"☐");
        if(selection!=null&&selection.getCaret().index()==index&&selection.getCaret().offset()>=2)select(selection.getAnchor(),selection.getCaret());
        else select(TextPos.ofLeading(index,2));
        requestFocus();
    }
    void paragraphStyle(StyleAttributeMap map){
        if(!isEditable())return;
        var selection=getSelection();if(selection==null)return;
        applyStyle(TextPos.ofLeading(firstParagraph(),0),getParagraphEnd(lastParagraph()),map);
        select(selection.getAnchor(),selection.getCaret());requestFocus();

    }
    /** A link is resolved only at its marker, not to an arbitrary first link on the line. */
    String linkedNoteAt(TextPos pos){
        if(pos==null||pos.index()<0||pos.index()>=getParagraphCount())return null;
        var matcher=Pattern.compile("\\[orbita:note/([^\\]\\s]+)\\]").matcher(getPlainText(pos.index()));
        while(matcher.find())if(pos.offset()>=matcher.start()&&pos.offset()<matcher.end())return matcher.group(1);
        return null;
    }
    private static boolean sameSearchText(String stored,String decoded){if(stored.equals(decoded))return true;if(stored.length()!=decoded.length())return false;for(int i=0;i<stored.length();i++){char old=stored.charAt(i),now=decoded.charAt(i);if(old!=now&&!(now=='\ufffc'&&old==' '))return false;}return true;}
    private String canonicalParagraph(int index){var para=getModel().getParagraph(index);StringBuilder out=new StringBuilder();for(int i=0;i<para.getSegmentCount();i++){var seg=para.getSegment(i);var attrs=seg.getStyleAttributeMap(null);if(attrs!=null&&attrs.get(StyleAttributeMap.EMBEDDED_IMAGE)!=null)out.append('\ufffc');else out.append(Objects.toString(seg.getText(),""));}return out.toString();}
    // JavaFX serializes an inline node as a space; retain a stable one-character image marker in the searchable plain representation.
    String getText(){StringJoiner out=new StringJoiner("\n");for(int i=0;i<getParagraphCount();i++)out.add(canonicalParagraph(i));return out.toString();}
    String rich()throws IOException{ByteArrayOutputStream out=new ByteArrayOutputStream();write(RichTextFormatHandler.DATA_FORMAT,out);return Base64.getEncoder().encodeToString(out.toByteArray());}
    enum FormatState { OFF, ON, MIXED }
    private StyleAttributeMap caretStyle(){
        var s=getSelection();
        var a=s==null?StyleAttributeMap.EMPTY:getModel().getStyleAttributeMap(null,s.getCaret(),true);
        if(a==null)a=StyleAttributeMap.EMPTY;
        var insert=getInsertStyles();return insert==null?a:insert;
    }
    /** Inspect whole intersecting segments, excluding the unselected end boundary. */
    FormatState formatState(java.util.function.Predicate<StyleAttributeMap> test){
        var s=getSelection();if(s==null||s.isCollapsed())return test.test(caretStyle())?FormatState.ON:FormatState.OFF;
        TextPos from=s.getMin(),to=s.getMax();boolean on=false,off=false;
        for(int i=from.index();i<=to.index()&&i<getParagraphCount();i++){
            int start=i==from.index()?from.offset():0,end=i==to.index()?to.offset():getPlainText(i).length();
            if(end<=start)continue;
            var p=getModel().getParagraph(i);int offset=0;
            for(int j=0;j<p.getSegmentCount();j++){
                var seg=p.getSegment(j);int next=offset+seg.getTextLength();
                if(next>start&&offset<end&&next>offset){
                    var attrs=seg.getStyleAttributeMap(null);
                    if(attrs!=null&&attrs.get(StyleAttributeMap.EMBEDDED_IMAGE)!=null){offset=next;continue;}
                    if(test.test(attrs==null?StyleAttributeMap.EMPTY:attrs))on=true;else off=true;
                    if(on&&off)return FormatState.MIXED;
                }
                offset=next;
            }
        }
        return on?FormatState.ON:off?FormatState.OFF:test.test(caretStyle())?FormatState.ON:FormatState.OFF;
    }
    FormatState formatState(StyleAttribute<Boolean> attribute){return formatState(a->a.getBoolean(attribute));}
    void toggle(StyleAttribute<Boolean> attribute){if(isEditable())style(StyleAttributeMap.of(attribute,formatState(attribute)!=FormatState.ON));}
    void style(StyleAttributeMap map){
        if(!isEditable())return;
        var s=getSelection();
        if(s!=null&&!s.isCollapsed()){
            TextPos anchor=s.getAnchor(),caret=s.getCaret();
            setInsertStyles(null);
            applyStyle(s.getMin(),s.getMax(),map);
            requestFocus();select(anchor,caret);
        }else{
            // JavaFX uses explicit insertStyles rather than inheriting the surrounding styles.
            var before=caretStyle();requestFocus();setInsertStyles(before.combine(map));
        }
    }
    record Match(int start,int end){}
    List<Match> matches(String query){
        if(query==null||query.isEmpty())return List.of();
        Matcher matcher=Pattern.compile(Pattern.quote(query),Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE).matcher(getText());
        var found=new ArrayList<Match>();
        while(matcher.find())found.add(new Match(matcher.start(),matcher.end()));
        return List.copyOf(found);
    }
    private TextPos positionAt(int offset){
        for(int p=0;p<getParagraphCount();p++){
            int length=getPlainText(p).length();
            if(offset<=length)return offset==length?getParagraphEnd(p):TextPos.ofLeading(p,offset);
            offset-=length+1;
        }
        return getDocumentEnd();
    }
    void selectMatch(Match match){select(positionAt(match.start()),positionAt(match.end()));}
    boolean codeActive(){return codeState()==FormatState.ON;}
    FormatState codeState(){return formatState(a->"Monospaced".equals(a.getFontFamily()));}
    void pastePlain(){if(isEditable())paste(DataFormat.PLAIN_TEXT);}
    void pasteWithImages(){if(!isEditable())return;if(Clipboard.getSystemClipboard().hasImage()){try{pasteImage();}catch(IOException ex){showImageError(ex);}}else paste();}
    void clearFormatting(){if(!isEditable())return;var selection=getSelection();if(selection==null||selection.isCollapsed()){setInsertStyles(StyleAttributeMap.EMPTY);return;}var a=selection.getMin();var b=selection.getMax();var original=new ArrayList<StyledSegment>();for(int p=a.index();p<=b.index();p++){if(p>a.index())original.add(StyledSegment.LINE_BREAK);if(p>a.index()||a.offset()==0)appendParagraphAttributes(original,p);appendSlice(original,p,p==a.index()?a.offset():0,p==b.index()?b.offset():getPlainText(p).length());}var stripped=new ArrayList<StyledSegment>();for(var seg:original){var attrs=seg.getStyleAttributeMap(null);if(seg.getType()==StyledSegment.Type.TEXT&&(attrs==null||attrs.get(StyleAttributeMap.EMBEDDED_IMAGE)==null))stripped.add(StyledSegment.of(seg.getText(),StyleAttributeMap.EMPTY));else stripped.add(seg);}replaceText(a,b,input(stripped));select(selection.getAnchor(),selection.getCaret());requestFocus();}
    void toggleCode(){style(StyleAttributeMap.builder().setFontFamily(codeActive()?"PT Sans":"Monospaced").build());}
    double headingSize(){var a=getActiveStyleAttributeMap();return a==null?0:a.getDouble(StyleAttributeMap.FONT_SIZE,0);}
    private int firstParagraph(){var s=getSelection();return s==null?0:s.getMin().index();}
    private int lastParagraph(){var s=getSelection();if(s==null)return 0;int last=s.getMax().index();return last>firstParagraph()&&s.getMax().offset()==0?last-1:last;}
    private static boolean prefixMatches(String line,String prefix){if(prefix.equals("1. "))return line.matches("^[0-9]+\\. .*");if(prefix.equals("☐ "))return line.startsWith("☐ ")||line.startsWith("☑ ");return line.startsWith(prefix);}
    boolean prefixActive(String prefix){for(int p=firstParagraph();p<=lastParagraph();p++)if(!prefixMatches(getPlainText(p),prefix))return false;return true;}
    FormatState paragraphState(java.util.function.IntPredicate check){boolean on=false,off=false;for(int p=firstParagraph();p<=lastParagraph();p++){if(check.test(p))on=true;else off=true;}return on&&off?FormatState.MIXED:on?FormatState.ON:FormatState.OFF;}
    FormatState prefixState(String prefix){return paragraphState(p->prefixMatches(getPlainText(p),prefix));}
    FormatState headingState(double size){return paragraphState(p->{var para=getModel().getParagraph(p);boolean found=false;for(int i=0;i<para.getSegmentCount();i++){var seg=para.getSegment(i);var a=seg.getStyleAttributeMap(null);if(seg.getTextLength()==0||a!=null&&a.get(StyleAttributeMap.EMBEDDED_IMAGE)!=null)continue;found=true;if(a==null||Math.abs(a.getDouble(StyleAttributeMap.FONT_SIZE,0)-size)>.01)return false;}return found;});}
    void heading(double size){if(!isEditable())return;var s=getSelection();int first=firstParagraph(),last=lastParagraph();boolean active=headingState(size)==FormatState.ON;
        // H1/H2 change paragraph size only; independent manual bold/italic remain intact.
        applyStyle(TextPos.ofLeading(first,0),getParagraphEnd(last),StyleAttributeMap.builder().setFontSize(active?14:size).build());if(s!=null)select(s.getAnchor(),s.getCaret());requestFocus();}
    private static StyledInput input(List<StyledSegment> segments){var it=segments.iterator();return new StyledInput(){public StyledSegment nextSegment(){return it.hasNext()?it.next():null;}public void close(){}};}
    private void appendSlice(List<StyledSegment> out,int p,int from,int to){var para=getModel().getParagraph(p);int off=0;for(int k=0;k<para.getSegmentCount();k++){var seg=para.getSegment(k);int end=off+seg.getTextLength();if(end>from&&off<to){int a=Math.max(0,from-off),b=Math.min(seg.getTextLength(),to-off);if(b>a)out.add(a==0&&b==seg.getTextLength()?seg:seg.subSegment(a,b));}off=end;}}
    private void appendParagraphAttributes(List<StyledSegment> out,int p){var a=getModel().getParagraph(p).getParagraphAttributes();if(a!=null)out.add(StyledSegment.ofParagraphAttributes(a));}
    private TextPos adjusted(TextPos old,int first,int last,int[] removed,int[] added){int p=old.index();if(p<first||p>last)return old;int i=p-first;int off=old.offset();return TextPos.ofLeading(p,Math.min(getPlainText(p).length(),off<=removed[i]?added[i]:off-removed[i]+added[i]));}
    void prefix(String value){if(!isEditable())return;var selected=getSelection();if(selected==null)return;int first=firstParagraph(),last=lastParagraph();boolean remove=prefixActive(value);int[] removed=new int[last-first+1],added=new int[removed.length];var segments=new ArrayList<StyledSegment>();int ordinal=1;
        for(int p=first;p<=last;p++){if(p>first)segments.add(StyledSegment.LINE_BREAK);appendParagraphAttributes(segments,p);String line=getPlainText(p);Matcher m=LIST.matcher(line);int old=m.find()?m.end():0;String replacement=remove?"":value.equals("1. ")?(ordinal++)+". ":value;removed[p-first]=old;added[p-first]=replacement.length();if(!replacement.isEmpty())segments.add(StyledSegment.of(replacement));appendSlice(segments,p,old,line.length());}
        // One replace = one undo step; preserve unaffected rich segments and paragraph styles.
        TextPos a=selected.getAnchor(),c=selected.getCaret();replaceText(TextPos.ofLeading(first,0),getParagraphEnd(last),input(segments));select(adjusted(a,first,last,removed,added),adjusted(c,first,last,removed,added));requestFocus();}
    private boolean quoted(int p){var attrs=getModel().getParagraph(p).getParagraphAttributes();return attrs!=null&&attrs.getDouble(StyleAttributeMap.SPACE_LEFT,0)==12&&attrs.getDouble(StyleAttributeMap.SPACE_RIGHT,0)==8;}
    boolean quoteActive(){return quoteState()==FormatState.ON;}
    FormatState quoteState(){return paragraphState(this::quoted);}
    void toggleQuote(Theme theme){if(!isEditable())return;var selection=getSelection();if(selection==null)return;boolean active=quoteActive();var color=javafx.scene.paint.Color.web(theme.surface()).interpolate(javafx.scene.paint.Color.web(theme.accent()),.08);var style=StyleAttributeMap.builder().setBackground(active?javafx.scene.paint.Color.TRANSPARENT:color).setSpaceLeft(active?0:12).setSpaceRight(active?0:8).setSpaceAbove(active?0:4).setSpaceBelow(active?0:4).build();applyStyle(TextPos.ofLeading(firstParagraph(),0),getParagraphEnd(lastParagraph()),style);select(selection.getAnchor(),selection.getCaret());requestFocus();}
    void pasteImage()throws IOException{var img=Clipboard.getSystemClipboard().getImage();if(img==null||img.isError())throw new IOException("В буфере нет изображения");image(ImagePreviewData.inspect(png(img)));}
    static byte[] png(javafx.scene.image.Image img)throws IOException{int w=(int)img.getWidth(),h=(int)img.getHeight();if(w<1||h<1||(long)w*h>4_000_000)throw new IOException("Изображение слишком велико. Прикрепите файл как вложение.");var b=new java.awt.image.BufferedImage(w,h,java.awt.image.BufferedImage.TYPE_INT_ARGB);var pixels=img.getPixelReader();if(pixels==null)throw new IOException("Изображение недоступно");for(int y=0;y<h;y++)for(int x=0;x<w;x++)b.setRGB(x,y,pixels.getArgb(x,y));var out=new ByteArrayOutputStream();javax.imageio.ImageIO.write(b,"png",out);return out.toByteArray();}
    private void showImageError(IOException ex){var a=new Alert(Alert.AlertType.WARNING,ex.getMessage());a.initOwner(getScene().getWindow());a.show();}
    int replaceMatches(String query,String replacement,boolean all,int current){if(!isEditable()||query==null||query.isEmpty()||query.indexOf('\ufffc')>=0)return 0;var matches=matches(query);if(matches.isEmpty())return 0;if(!all){var m=matches.get(Math.clamp(current,0,matches.size()-1));TextPos a=positionAt(m.start()),b=positionAt(m.end());var attrs=getModel().getStyleAttributeMap(null,a,false);select(replaceText(a,b,StyledInput.of(replacement,attrs==null?StyleAttributeMap.EMPTY:attrs)));return 1;}
        // Replace in a single document transaction, retaining the segments outside matches.
        var segments=new ArrayList<StyledSegment>();Pattern pattern=Pattern.compile(Pattern.quote(query),Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE);int count=0;
        for(int p=0;p<getParagraphCount();p++){if(p>0)segments.add(StyledSegment.LINE_BREAK);appendParagraphAttributes(segments,p);String line=canonicalParagraph(p);Matcher m=pattern.matcher(line);int off=0;while(m.find()){appendSlice(segments,p,off,m.start());var attrs=getModel().getStyleAttributeMap(null,TextPos.ofLeading(p,m.start()),false);if(!replacement.isEmpty())segments.add(StyledSegment.of(replacement,attrs==null?StyleAttributeMap.EMPTY:attrs));off=m.end();count++;}appendSlice(segments,p,off,line.length());}
        if(count>0){replaceText(TextPos.ZERO,getDocumentEnd(),input(segments));select(TextPos.ZERO);}return count;}
    List<Integer> headingParagraphs(){var result=new ArrayList<Integer>();for(int p=0;p<getParagraphCount();p++){var para=getModel().getParagraph(p);if(para.getSegmentCount()>0){var a=para.getSegment(0).getStyleAttributeMap(null);if(a!=null&&a.getDouble(StyleAttributeMap.FONT_SIZE,0)>=18)result.add(p);}}return result;}
    void gotoParagraph(int p){select(TextPos.ofLeading(Math.clamp(p,0,getParagraphCount()-1),0));requestFocus();}
    void image(ImagePreviewData data)throws IOException{
        if(data.bytes().length>1024*1024)throw new IOException("Для встроенного изображения лимит 1 МиБ; больший файл можно прикрепить как вложение");if(rich().length()>4*1024*1024)throw new IOException("Достигнут лимит форматированной заметки");
        var embedded=EmbeddedImage.of(data.bytes(),data.width(),data.height(),Math.min(480,data.width()),EmbeddedImage.AUTO,true);var sel=getSelection();TextPos pos=sel==null?getDocumentEnd():sel.getCaret();select(insertText(pos,"\ufffc",StyleAttributeMap.of(StyleAttributeMap.EMBEDDED_IMAGE,embedded)));setInsertStyles(StyleAttributeMap.EMPTY);requestFocus();
    }
    String markdown(){return markdown(im->"[Изображение]");}
    String markdown(java.util.function.Function<EmbeddedImage,String> renderImage){StringJoiner out=new StringJoiner("\n");for(int i=0;i<getParagraphCount();i++){var p=getModel().getParagraph(i);StringBuilder line=new StringBuilder();var paragraph=p.getParagraphAttributes();if(paragraph!=null&&paragraph.getDouble(StyleAttributeMap.SPACE_LEFT,0)==12&&paragraph.getDouble(StyleAttributeMap.SPACE_RIGHT,0)==8)line.append("> ");boolean heading=false;for(int j=0;j<p.getSegmentCount();j++){var seg=p.getSegment(j);var a=seg.getStyleAttributeMap(null);if(a==null)a=StyleAttributeMap.EMPTY;String t=Objects.toString(seg.getText(),"");if(a.get(StyleAttributeMap.EMBEDDED_IMAGE)!=null){line.append(renderImage.apply(a.get(StyleAttributeMap.EMBEDDED_IMAGE)));continue;}if(j==0){double size=a.getDouble(StyleAttributeMap.FONT_SIZE,0);if(size>=18){line.append(size>=22?"# ":"## ");heading=true;}if(t.startsWith("• "))t="- "+t.substring(2);else if(t.startsWith("☐ "))t="- [ ] "+t.substring(2);else if(t.startsWith("☑ "))t="- [x] "+t.substring(2);}if(!t.isBlank()){if("Monospaced".equals(a.getFontFamily()))t="`"+t.replace("`","\\`")+"`";if(a.isBold()&&!heading)t="**"+t+"**";if(a.isItalic())t="*"+t+"*";if(a.isStrikeThrough())t="~~"+t+"~~";if(a.isUnderline())t="<u>"+t+"</u>";}line.append(t);}out.add(line.toString());}return out.toString();}
    private boolean continueList(){var s=getSelection();if(s==null||!s.isCollapsed())return false;int p=s.getCaret().index();String line=getPlainText(p);Matcher m=LIST.matcher(line);if(!m.find()||s.getCaret().offset()!=line.length())return false;String prefix=m.group();if(line.length()==prefix.length()){replaceText(TextPos.ofLeading(p,0),getParagraphEnd(p),"");return true;}if(prefix.startsWith("☑"))prefix="☐ ";else if(Character.isDigit(prefix.charAt(0))){try{prefix=(Integer.parseInt(prefix.substring(0,prefix.indexOf('.')))+1)+". ";}catch(NumberFormatException ignored){prefix="1. ";}}TextPos end=insertText(s.getCaret(),"\n"+prefix,StyleAttributeMap.EMPTY);select(end);return true;}
}
