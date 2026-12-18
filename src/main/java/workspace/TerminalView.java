package workspace;

import javafx.animation.*;
import javafx.geometry.*;
import javafx.scene.canvas.*;
import javafx.scene.control.*;
import javafx.scene.input.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.text.*;
import javafx.util.Duration;
import java.nio.file.Path;
import java.util.*;

/** Native JavaFX terminal viewport. Fixed cell grid, real PTY input, bounded scrollback. */
final class TerminalView extends BorderPane implements AutoCloseable {
    private final TerminalSession session;private final Canvas canvas=new Canvas();private final ScrollBar history=new ScrollBar();private final Label status=new Label();private final Timeline timer;
    private Theme theme;private int scrollBack;private long revision=-1;private boolean changing;
    TerminalView(Theme theme,List<String> command,Path cwd){this(theme,command,cwd,false);}
    TerminalView(Theme theme,List<String> command,Path cwd,boolean compatibility){this.theme=theme;session=new TerminalSession(command,cwd,compatibility);setId("editor-pty");getStyleClass().add("terminal-view");
        var scroll=new ScrollPane(canvas);scroll.setFitToWidth(false);scroll.setFitToHeight(false);scroll.setPannable(false);scroll.setFocusTraversable(false);scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);setCenter(scroll);history.setOrientation(Orientation.VERTICAL);history.setMin(0);history.setMax(0);history.setUnitIncrement(1);history.setBlockIncrement(12);history.setVisible(false);history.setManaged(false);setRight(history);history.valueProperty().addListener((o,a,b)->{if(!changing){scrollBack=(int)Math.round(history.getMax()-b.doubleValue());paint();}});
        status.getStyleClass().add("muted");status.setPadding(new Insets(3,8,3,8));setBottom(status);canvas.setFocusTraversable(true);canvas.setOnMousePressed(e->canvas.requestFocus());canvas.setOnMouseClicked(e->javafx.application.Platform.runLater(canvas::requestFocus));canvas.setOnScroll(e->{if(e.getDeltaY()!=0){scrollBack=Math.max(0,Math.min((int)history.getMax(),scrollBack+(e.getDeltaY()>0?3:-3)));paint();e.consume();}});
        ContextMenu menu=new AnimatedContextMenu();MenuItem copy=UiLanguage.localized(new MenuItem(),"Копировать вывод");copy.setOnAction(e->copy());MenuItem paste=UiLanguage.localized(new MenuItem(),"Вставить");paste.setOnAction(e->paste());menu.getItems().addAll(copy,paste);canvas.setOnContextMenuRequested(e->{menu.show(canvas,e.getScreenX(),e.getScreenY());e.consume();});
        addEventFilter(KeyEvent.KEY_PRESSED,this::pressed);addEventFilter(KeyEvent.KEY_TYPED,e->{if(!e.isControlDown()&&!e.isMetaDown()&&!e.getCharacter().isEmpty()&&e.getCharacter().codePoints().noneMatch(Character::isISOControl)){send(e.getCharacter());e.consume();}});
        timer=new Timeline(new KeyFrame(Duration.millis(60),e->{if(session.revision()!=revision)paint();}));timer.setCycleCount(Animation.INDEFINITE);timer.play();backgroundProperty().addListener((o,a,b)->paint());paint();
    }
    private void pressed(KeyEvent e){if(e.isControlDown()&&e.isShiftDown()&&e.getCode()==KeyCode.C){copy();e.consume();return;}if(e.isControlDown()&&e.isShiftDown()&&e.getCode()==KeyCode.V){paste();e.consume();return;}String value=null;
        if(e.isControlDown()&&!e.isShiftDown()&&e.getCode().isLetterKey()){String name=e.getCode().getName();if(name.length()==1)value=String.valueOf((char)(Character.toUpperCase(name.charAt(0))-'A'+1));}
        if(value==null)value=switch(e.getCode()){case ENTER->"\r";case BACK_SPACE->"\u007f";case TAB->e.isShiftDown()?"\u001b[Z":"\t";case ESCAPE->"\u001b";case UP->"\u001b[A";case DOWN->"\u001b[B";case RIGHT->"\u001b[C";case LEFT->"\u001b[D";case HOME->"\u001b[H";case END->"\u001b[F";case DELETE->"\u001b[3~";case INSERT->"\u001b[2~";case PAGE_UP->"\u001b[5~";case PAGE_DOWN->"\u001b[6~";case F1->"\u001bOP";case F2->"\u001bOQ";case F3->"\u001bOR";case F4->"\u001bOS";case F5->"\u001b[15~";case F6->"\u001b[17~";case F7->"\u001b[18~";case F8->"\u001b[19~";case F9->"\u001b[20~";case F10->"\u001b[21~";case F11->"\u001b[23~";case F12->"\u001b[24~";default->null;};if(value!=null){send(value);e.consume();}}
    private void send(String value){scrollBack=0;if(!session.send(value))status.setText(UiLanguage.text("Ввод недоступен"));paint();}
    private void copy(){ClipboardContent c=new ClipboardContent();c.putString(session.text());Clipboard.getSystemClipboard().setContent(c);}
    private void paste(){String s=Clipboard.getSystemClipboard().getString();if(s==null||s.length()>16384)return;if(s.contains("\n")||s.contains("\r")){Alert a=new Alert(Alert.AlertType.CONFIRMATION,UiLanguage.text("Вставить несколько строк в терминал? Команды могут быть выполнены."),ButtonType.OK,ButtonType.CANCEL);a.initOwner(getScene().getWindow());if(a.showAndWait().orElse(ButtonType.CANCEL)!=ButtonType.OK)return;}send(s.replace("\r\n","\r").replace('\n','\r'));}
    void focusInput(){javafx.application.Platform.runLater(()->{if(canvas.getScene()!=null&&isVisible())canvas.requestFocus();});}
    void theme(Theme t){theme=t;paint();}
    private void paint(){TerminalSession.Snapshot s=session.snapshot(scrollBack);revision=s.revision();scrollBack=Math.min(scrollBack,s.screenStart());changing=true;history.setMax(s.screenStart());history.setVisibleAmount(TerminalSession.ROWS);history.setValue(s.screenStart()-scrollBack);history.setVisible(s.screenStart()>0);history.setManaged(s.screenStart()>0);changing=false;
        Font font=Font.font(AppearanceFonts.codeFamily(),Math.max(12,theme.fontSize()));Font heavy=Font.font(AppearanceFonts.codeFamily(),FontWeight.BOLD,font.getSize());Text metric=new Text("M");metric.setFont(font);double cw=Math.ceil(metric.getLayoutBounds().getWidth()),ch=Math.ceil(font.getSize()*1.45);canvas.setWidth(cw*TerminalSession.COLS+12);canvas.setHeight(ch*TerminalSession.ROWS+12);GraphicsContext g=canvas.getGraphicsContext2D();Color bg=Color.web(theme.background()),fg=Color.web(theme.text());g.setFill(bg);g.fillRect(0,0,canvas.getWidth(),canvas.getHeight());if(getBackground()!=null&&!getBackground().getImages().isEmpty()){var image=getBackground().getImages().getFirst().getImage();double factor=Math.max(canvas.getWidth()/image.getWidth(),canvas.getHeight()/image.getHeight());double w=image.getWidth()*factor,h=image.getHeight()*factor;g.drawImage(image,(canvas.getWidth()-w)/2,(canvas.getHeight()-h)/2,w,h);}g.setTextBaseline(VPos.TOP);g.setFont(font);
        for(int y=0;y<s.rows().size();y++)for(int x=0;x<TerminalSession.COLS;x++){var c=s.rows().get(y)[x];double px=6+x*cw,py=6+y*ch;Color b=color(c.bg(),bg),f=color(c.fg(),fg);if(!b.equals(bg)){g.setFill(b);g.fillRect(px,py,cw,ch);}if(!c.text().isBlank()){g.setFill(f);g.setFont(c.bold()?heavy:font);g.fillText(c.text(),px,py+1);if(c.underline())g.fillRect(px,py+ch-2,cw,1);}}
        if(s.cursor()&&!s.done()){g.setFill(Color.web(theme.accent()));g.fillRect(6+s.cursorX()*cw,6+s.cursorY()*ch+ch-2,cw,2);}status.setText(!s.error().isBlank()?UiLanguage.text("Ошибка терминала")+": "+s.error():s.done()?UiLanguage.text("Терминал завершён"):(session.lineMode()?"Построчный ввод":TerminalTransport.windows()?"ConPTY":"PTY")+"    100 × 24    Ctrl+Shift+C / V");}
    private static Color color(int n,Color fallback){return n<0?fallback:Color.rgb(n>>16&255,n>>8&255,n&255);}
    @Override public void close(){timer.stop();session.close();}
}
