package workspace;

import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import java.util.*;
import java.util.function.Consumer;

/** A bounded line-oriented console: output is immutable, only the input tail is editable. */
final class ProcessConsole extends TextArea {
 private int boundary, historyIndex;private boolean internal;private Consumer<String> sender;private final List<String> history=new ArrayList<>();
 ProcessConsole(){setId("editor-console");getStyleClass().add("editor-console");setWrapText(true);setEditable(false);setMinHeight(70);
  setTextFormatter(new TextFormatter<String>(c->internal||sender!=null&&c.getRangeStart()>=boundary&&!c.getText().contains("\n")&&!c.getText().contains("\r")?c:null));
  setUndoRedoDisabled();
  addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED,e->{if(sender==null)return;if(e.getCode()==KeyCode.ENTER){String line=getText().substring(boundary);mutate(()->{appendText("\n");boundary=getLength();});if(!line.isBlank()){history.add(line);if(history.size()>100)history.removeFirst();}historyIndex=history.size();sender.accept(line);e.consume();}else if(e.getCode()==KeyCode.UP||e.getCode()==KeyCode.DOWN){if(!history.isEmpty()){historyIndex=Math.max(0,Math.min(history.size(),historyIndex+(e.getCode()==KeyCode.UP?-1:1)));replaceText(boundary,getLength(),historyIndex==history.size()?"":history.get(historyIndex));positionCaret(getLength());}e.consume();}else if(e.getCode()==KeyCode.HOME&&!e.isShortcutDown()){positionCaret(boundary);e.consume();}});
 }
 private void setUndoRedoDisabled(){addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED,e->{if(e.isShortcutDown()&&(e.getCode()==KeyCode.Z||e.getCode()==KeyCode.Y))e.consume();});}
 private void mutate(Runnable r){internal=true;try{r.run();}finally{internal=false;}}
 void connect(Consumer<String> send){sender=send;setEditable(send!=null);if(send==null){mutate(()->{if(getLength()>boundary)deleteText(boundary,getLength());});}positionCaret(getLength());}
 void reset(){mutate(()->{clear();boundary=0;});}
 void output(String text){if(text.isEmpty())return;String clean=text.replaceAll("\\u001B\\[[0-?]*[ -/]*[@-~]","").replace("\r\n","\n").replace('\r','\n');mutate(()->{String pending=getText().substring(boundary);replaceText(boundary,getLength(),clean+pending);boundary+=clean.length();if(boundary>100_000){int trim=boundary-100_000;deleteText(0,trim);boundary-=trim;}positionCaret(getLength());});}
}
