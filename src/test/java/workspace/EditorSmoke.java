package workspace;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.animation.PauseTransition;
import javafx.util.Duration;
import jfx.incubator.scene.control.richtext.CodeArea;
import jfx.incubator.scene.control.richtext.TextPos;
import java.nio.file.*;
import java.util.concurrent.*;
import java.util.*;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;

/** Exercises real CodeArea controls, modal confirmations, save and child processes. */
public class EditorSmoke extends Application {
    private FxEditor editor; private Stage main;
    private static <T> T fx(Callable<T> r)throws Exception{FutureTask<T> t=new FutureTask<>(r);Platform.runLater(t);return t.get(10,TimeUnit.SECONDS);}
    private static void waitFor(Callable<Boolean> r)throws Exception{for(int i=0;i<200;i++){if(fx(r))return;Thread.sleep(100);}throw new AssertionError("Timeout");}
    private Scene scene(){return Window.getWindows().stream().filter(w->w!=main&&w.isShowing()&&w.getScene().lookup("#editor-tabs")!=null).findFirst().orElseThrow().getScene();}
    private CodeArea code(){return (CodeArea)((SplitPane)((TabPane)scene().lookup("#editor-tabs")).getSelectionModel().getSelectedItem().getContent()).getItems().getFirst();}
    private TextArea console(){return (TextArea)((SplitPane)((TabPane)scene().lookup("#editor-tabs")).getSelectionModel().getSelectedItem().getContent()).getItems().get(1).lookup("#editor-console");}
    private void fire(String id){var n=scene().lookup("#"+id);if(n==null)throw new AssertionError("Missing control: "+id);((Button)n).fire();}
    private void answer(ButtonType type){PauseTransition timer=new PauseTransition(Duration.millis(350));timer.setOnFinished(e->{for(var w:List.copyOf(Window.getWindows()))if(w!=main&&w.isShowing()&&w.getScene().getRoot() instanceof DialogPane p&&p.lookupButton(type) instanceof Button b){b.fire();return;}});timer.play();}
    private void screenshot(String name)throws Exception{var image=scene().snapshot(null);BufferedImage out=new BufferedImage((int)image.getWidth(),(int)image.getHeight(),BufferedImage.TYPE_INT_RGB);for(int y=0;y<out.getHeight();y++)for(int x=0;x<out.getWidth();x++)out.setRGB(x,y,image.getPixelReader().getArgb(x,y));ImageIO.write(out,"png",Path.of(System.getProperty("jw.editor.screens"),name).toFile());}
    @Override public void start(Stage stage)throws Exception{
        main=stage;main.setScene(new Scene(new StackPane(),200,100));main.show();editor=new FxEditor(main,Theme.GRAPHITE);
        Path base=Files.createDirectories(Path.of(System.getProperty("jw.editor.screens"),"editor-smoke-data","Учебный проект")), java=Files.writeString(base.resolve("Main.java"),"class Main {\r\n    public static void main(String[] args) {\r\n        System.out.println(\"Hello, JW!\");\r\n    }\r\n}\r\n"), txt=Files.writeString(base.resolve("Заметки.txt"),"текст\nещё текст\n"), py=Files.writeString(base.resolve("test.py"),"print(input('Name? '), flush=True)\n"), js=Files.writeString(base.resolve("test.js"),"console.log('JS output');\n");
        editor.open(base,java,EditorFiles.read(base,java));
        Thread.ofPlatform().start(()->{try{
            waitFor(()->code().getScene()!=null&&code().isLineNumbersEnabled());fx(()->{if(!code().getText().contains("Hello, JW!"))throw new AssertionError("open");if(code().isUndoable())throw new AssertionError("initial undo");if(code().getModel().getParagraph(1).getPlainText().isBlank())throw new AssertionError("decorator");return null;});System.out.println("PASS editor CodeArea, line numbers and initial contents");
            fx(()->{editor.open(base,txt,EditorFiles.read(base,txt));editor.open(base,java,EditorFiles.read(base,java));if(((TabPane)scene().lookup("#editor-tabs")).getTabs().size()!=2)throw new AssertionError("duplicate tabs");return null;});waitFor(()->((ListView<?>)scene().lookup("#editor-siblings")).getItems().size()==4);System.out.println("PASS editor tabs, duplicate prevention, folder list");
            fx(()->{code().replaceText(TextPos.ofLeading(2,28),TextPos.ofLeading(2,38),"Hi there!");code().undo();if(!code().getText().contains("Hello, JW!"))throw new AssertionError("undo");code().redo();if(!code().getText().contains("Hi there!"))throw new AssertionError("redo");code().undo();return null;});System.out.println("PASS editor undo and redo");
            fx(()->{fire("editor-search-toggle");scene().getRoot().applyCss();scene().getRoot().layout();((TextField)scene().lookup("#editor-query")).setText("Hello, JW!");((TextField)scene().lookup("#editor-replacement")).setText("Hello, Journal!");code().select(TextPos.ZERO);fire("editor-find");fire("editor-replace");if(!code().getText().contains("Hello, Journal!"))throw new AssertionError("replace: "+code().getText());fire("editor-save");return null;});
            waitFor(()->Files.readString(java).contains("Hello, Journal!")&&!((Button)scene().lookup("#editor-save")).isDisabled());if(!Files.readString(java).contains("\r\n"))throw new AssertionError("CRLF lost");System.out.println("PASS editor find, replace and real save with CRLF");
            fx(()->{code().select(TextPos.ofLeading(1,code().getPlainText(1).length()));code().fireEvent(new javafx.scene.input.KeyEvent(javafx.scene.input.KeyEvent.KEY_PRESSED,"","",KeyCode.ENTER,false,false,false,false));if(!code().getText().contains("{\n        "))throw new AssertionError("indentation");code().undo();return null;});System.out.println("PASS editor auto-indent and undo");
            // Exercise a real conflict after a draft edit. Cancelling must preserve both versions.
            fx(()->{editor.open(base,txt,EditorFiles.read(base,txt));code().appendText("draft");return null;});Files.writeString(txt,"external");
            fx(()->{fire("editor-save");return null;});waitFor(()->Window.getWindows().stream().anyMatch(w->w!=main&&w.isShowing()&&w.getScene().getRoot() instanceof DialogPane));
            fx(()->{for(var w:List.copyOf(Window.getWindows()))if(w.isShowing()&&w.getScene().getRoot() instanceof DialogPane p&&p.lookupButton(ButtonType.CANCEL) instanceof Button b){b.fire();break;}return null;});
            if(!Files.readString(txt).equals("external")||!fx(()->code().getText().contains("draft")))throw new AssertionError("conflict lost text");System.out.println("PASS editor external conflict cancellation preserves both versions");
            fx(()->{fire("editor-save");return null;});waitFor(()->Window.getWindows().stream().anyMatch(w->w!=main&&w.isShowing()&&w.getScene().getRoot() instanceof DialogPane));
            fx(()->{for(var w:List.copyOf(Window.getWindows()))if(w.isShowing()&&w.getScene().getRoot() instanceof DialogPane p&&p.lookupButton(ButtonType.OK) instanceof Button b){b.fire();break;}return null;});waitFor(()->Files.readString(txt).contains("draft")&&!((Button)scene().lookup("#editor-save")).isDisabled());System.out.println("PASS editor explicit conflict overwrite");
            fx(()->{editor.open(base,java,EditorFiles.read(base,java));return null;});

            fx(()->{answer(ButtonType.OK);fire("editor-run");return null;});waitFor(()->console().getText().contains("Код завершения: 0"));if(!fx(()->console().getText().contains("Hello, Journal!")))throw new AssertionError("java execution");System.out.println("PASS editor Java execution and console");
            fx(()->{fire("editor-search-toggle");code().select(TextPos.ofLeading(2,8));code().requestFocus();return null;});Thread.sleep(150);fx(()->{screenshot("editor-dark.png");editor.applyTheme(Theme.LIGHT);return null;});Thread.sleep(200);fx(()->{screenshot("editor-light.png");editor.applyTheme(ThemeGenerator.generate("#66b88a",true,55,false,false,6,14));return null;});System.out.println("PASS editor theme switching");
            fx(()->{editor.open(base,py,EditorFiles.read(base,py));answer(ButtonType.OK);fire("editor-run");return null;});waitFor(()->console().getText().contains("Name?"));fx(()->{TextArea input=console();input.positionCaret(input.getLength());input.appendText("Студент");input.fireEvent(new javafx.scene.input.KeyEvent(javafx.scene.input.KeyEvent.KEY_PRESSED,"","",KeyCode.ENTER,false,false,false,false));return null;});waitFor(()->console().getText().contains("Студент")&&console().getText().contains("Код завершения: 0"));System.out.println("PASS editor Python execution and stdin");
            fx(()->{editor.open(base,js,EditorFiles.read(base,js));answer(ButtonType.OK);fire("editor-run");return null;});waitFor(()->console().getText().contains("JS output")&&console().getText().contains("Код завершения: 0"));System.out.println("PASS editor JavaScript execution");
            Path slow=Files.writeString(base.resolve("slow.py"),"import time\nprint('running', flush=True)\ntime.sleep(60)\n");
            fx(()->{editor.open(base,slow,EditorFiles.read(base,slow));answer(ButtonType.OK);fire("editor-run");return null;});waitFor(()->console().getText().contains("running"));fx(()->{fire("editor-stop");return null;});waitFor(()->((Button)scene().lookup("#editor-stop")).isDisabled()&&console().getText().contains("Код завершения:"));System.out.println("PASS editor stops already running process");

            fx(()->{editor.open(base,txt,EditorFiles.read(base,txt));code().appendText("draft");answer(ButtonType.CANCEL);if(editor.requestClose())throw new AssertionError("dirty close accepted");return null;});if(!Files.readString(txt).equals("текст\nещё текст\ndraft"))throw new AssertionError("unsaved changed disk");System.out.println("PASS editor unsaved close cancellation");
            fx(()->{answer(ButtonType.NO);if(!editor.requestClose())throw new AssertionError("discard close");main.close();Platform.exit();return null;});System.out.println("PASS editor discard changes and close");
            System.exit(0);
        }catch(Throwable e){e.printStackTrace();System.exit(1);}});
    }
    public static void main(String[] args){Application.launch(EditorSmoke.class,args);}
}
