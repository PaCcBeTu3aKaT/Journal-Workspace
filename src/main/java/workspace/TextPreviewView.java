package workspace;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.input.*;
import javafx.geometry.Pos;
import java.nio.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.io.*;
import java.util.*;
final class TextPreviewView extends VBox{
    record Data(byte[] bytes,boolean limited){static Data read(Path path)throws IOException{try(var in=Files.newInputStream(path)){byte[] bytes=in.readNBytes(1024*1024+1);return new Data(Arrays.copyOf(bytes,Math.min(bytes.length,1024*1024)),bytes.length>1024*1024);}}}
    TextPreviewView(Data data){super(8);setPrefSize(690,460);TextArea text=new TextArea();text.setId("text-preview-area");text.setEditable(false);text.setWrapText(true);text.getStyleClass().add("document-preview");ComboBox<String> encoding=new ComboBox<>(javafx.collections.FXCollections.observableArrayList("UTF-8","windows-1251","UTF-16LE","UTF-16BE","ISO-8859-1","IBM866"));encoding.setValue(detect(data.bytes()));CheckBox wrap=UiLanguage.localized(new CheckBox(),"Перенос строк");wrap.setSelected(true);text.wrapTextProperty().bind(wrap.selectedProperty());Label status=new Label();Runnable decode=()->{text.setText(decode(data.bytes(),encoding.getValue()));status.setText(data.limited()?"Показан первый 1 МиБ":"");};encoding.valueProperty().addListener((o,a,b)->decode.run());decode.run();TextField search=new TextField();UiLanguage.prompt(search,"Найти в тексте");Runnable find=()->{String q=search.getText();if(q.isEmpty())return;String value=text.getText().toLowerCase(Locale.ROOT);int i=value.indexOf(q.toLowerCase(Locale.ROOT),text.getSelection().getEnd());if(i<0)i=value.indexOf(q.toLowerCase(Locale.ROOT));if(i<0){status.setText("Совпадений нет");return;}text.requestFocus();text.selectRange(i,i+q.length());status.setText("Найдено");};search.setOnAction(e->find.run());HBox searchBar=new HBox(6,search,PreviewControls.icon("search","Найти далее",find));HBox.setHgrow(search,Priority.ALWAYS);HBox controls=new HBox(8,encoding,wrap,PreviewControls.icon("copy","Копировать текст",()->{String s=text.getSelectedText().isEmpty()?text.getText():text.getSelectedText();ClipboardContent c=new ClipboardContent();c.putString(s);Clipboard.getSystemClipboard().setContent(c);}));controls.setAlignment(Pos.CENTER_LEFT);getChildren().setAll(controls,searchBar,text,status);VBox.setVgrow(text,Priority.ALWAYS);addEventFilter(KeyEvent.KEY_PRESSED,e->{if(e.isShortcutDown()&&e.getCode()==KeyCode.F){search.requestFocus();e.consume();}});}
    static String detect(byte[] data){if(data.length>=2){int a=data[0]&255,b=data[1]&255;if(a==255&&b==254)return "UTF-16LE";if(a==254&&b==255)return "UTF-16BE";}try{StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(data));return "UTF-8";}catch(CharacterCodingException e){return "windows-1251";}}
    static String decode(byte[] bytes,String encoding){String text=new String(bytes,Charset.forName(encoding));return text.startsWith("\ufeff")?text.substring(1):text;}
}
