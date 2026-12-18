package workspace;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.input.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import javafx.event.Event;
import java.nio.file.*;
import java.util.*;
import java.util.prefs.Preferences;
import static workspace.StageTenContinuationSmoke.*;

public final class InterfaceRefinementSmoke extends Application {
    private static void require(boolean value,String label){if(!value)throw new AssertionError(label);}
    private static void pulse(Stage stage){stage.getScene().getRoot().applyCss();stage.getScene().getRoot().layout();}
    private static void show(FxWorkspace app,String name)throws Exception{var m=FxWorkspace.class.getDeclaredMethod("show",String.class);m.setAccessible(true);m.invoke(app,name);}
    private static void density(FxWorkspace app,String name)throws Exception{var m=FxWorkspace.class.getDeclaredMethod("applyDensity",Theme.class);m.setAccessible(true);Preferences.userNodeForPackage(FxWorkspace.class).put("density",name);m.invoke(app,field(app,"theme"));}
    private static void theme(FxWorkspace app,Theme t)throws Exception{var m=FxWorkspace.class.getDeclaredMethod("apply",Theme.class);m.setAccessible(true);m.invoke(app,t);}
    private static void key(Node target,KeyCode code){Event.fireEvent(target,new KeyEvent(KeyEvent.KEY_PRESSED,"","",code,false,false,false,false));}
    private static void screenshot(Stage stage,String name)throws Exception{
        var image=stage.getScene().snapshot(null);var b=new java.awt.image.BufferedImage((int)image.getWidth(),(int)image.getHeight(),java.awt.image.BufferedImage.TYPE_INT_RGB);
        var pixels=image.getPixelReader();for(int y=0;y<b.getHeight();y++)for(int x=0;x<b.getWidth();x++)b.setRGB(x,y,pixels.getArgb(x,y));
        Path target=Path.of("build/interface-refinement",name+".png");Files.createDirectories(target.getParent());javax.imageio.ImageIO.write(b,"png",target.toFile());
    }
    private static void within(Stage stage,Node n,String label){
        Bounds b=n.localToScene(n.getLayoutBounds());require(b!=null,label+" detached");
        var scene=stage.getScene();require(b.getMinX()>=-2&&b.getMinY()>=-2&&b.getMaxX()<=scene.getWidth()+2&&b.getMaxY()<=scene.getHeight()+2,label+" outside scene: "+b+" / "+scene.getWidth()+"x"+scene.getHeight());
    }
    @Override public void start(Stage stage){
        FxWorkspace app=new FxWorkspace();app.start(stage);
        Thread.ofPlatform().start(()->{try{
            await(()->field(app,"store")!=null&&!((boolean)field(app,"busy")));
            var prefs=Preferences.userNodeForPackage(FxWorkspace.class);
            fx(()->{((CheckBox)field(app,"motion")).setSelected(false);stage.setMaximized(false);stage.setX(0);stage.setY(0);return null;});
            List<String> pages=List.of("Рабочий план","Задания","Календарь","Заметки","Директории","Недавние","GitHub","Загрузки","Настройки");
            int checked=0;
            Theme initial=(Theme)fx(()->field(app,"theme"));boolean big=javafx.stage.Screen.getPrimary().getBounds().getHeight()>=1080;
            int[][] sizes=big?new int[][]{{900,560},{1280,720},{1920,1080}}:new int[][]{{900,560},{1440,900},{1920,900}};
            for(Theme tested:List.of(initial,new Theme(1,"UI Light","#f6f6f6","#eeeeee","#e5e5e5","#222222","#555555","#676767",9,14))){
            fx(()->{theme(app,tested);return null;});
            for(int[] size:sizes){
                fx(()->{stage.setWidth(size[0]);stage.setHeight(size[1]);return null;});Thread.sleep(100);
                fx(()->{pulse(stage);require(Math.abs(stage.getScene().getWidth()-size[0])<50&&Math.abs(stage.getScene().getHeight()-size[1])<50,"requested size not reached "+stage.getScene().getWidth()+"x"+stage.getScene().getHeight());return null;});
                for(String d:List.of("Компактная","Стандартная","Просторная")){
                    fx(()->{density(app,d);return null;});
                    for(String page:pages){
                        fx(()->{show(app,page);pulse(stage);var content=(StackPane)field(app,"content");Node body=content.getChildren().getFirst();within(stage,body,page+" "+d);
                            var scroll=(ScrollPane)stage.getScene().lookup("#sidebar-navigation-scroll");require(scroll!=null&&scroll.getViewportBounds().getHeight()>0,"sidebar viewport");
                            MenuButton profile=stage.getScene().getRoot().lookupAll(".profile-menu").stream().filter(n->n instanceof MenuButton).map(n->(MenuButton)n).findFirst().orElseThrow();within(stage,profile,"profile "+d);
                            return null;});checked++;
                    }
                }
            }
            }fx(()->{theme(app,initial);return null;});
            System.out.println("PASS "+checked+" page/density/window/theme combinations (page bounds, sidebar viewport and profile) "+Arrays.deepToString(sizes));
            fx(()->{stage.setWidth(900);stage.setHeight(560);for(int cycle=0;cycle<10;cycle++){density(app,"Компактная");density(app,"Стандартная");density(app,"Просторная");density(app,"Стандартная");}density(app,"Просторная");show(app,"Настройки");return null;});Thread.sleep(120);
            fx(()->{pulse(stage);ComboBox<String> sections=(ComboBox<String>)stage.getScene().lookup("#settings-section-selector");require(sections.isVisible(),"narrow settings selector scene="+stage.getScene().getWidth()+" page="+((Region)((StackPane)field(app,"content")).getChildren().getFirst()).getWidth());sections.setValue("Рабочая среда");pulse(stage);
                ComboBox<String> d=(ComboBox<String>)stage.getScene().lookup("#workspace-density");require(d!=null,"working environment selection");d.setValue("Просторная");pulse(stage);require(UiDensity.from(d)==UiDensity.SPACIOUS,"spacious setting not applied");var color=stage.getScene().getRoot().lookupAll(".check-box").stream().filter(n->n instanceof CheckBox c&&c.getText().contains("Цветные значки")).findFirst().orElseThrow();
                d.requestFocus();pulse(stage);Bounds before=color.localToScene(color.getLayoutBounds());d.show();pulse(stage);Node popup=stage.getScene().lookup("#morph-dropdown-surface");require(popup!=null,"custom density menu");within(stage,popup,"density popup");var visibleLabels=popup.lookupAll(".list-cell").stream().filter(n->n instanceof ListCell<?> c&&!c.isEmpty()&&c.getIndex()>=0&&c.getIndex()<3).map(n->((ListCell<?>)n).getText()).filter(Objects::nonNull).collect(java.util.stream.Collectors.toSet());require(visibleLabels.containsAll(List.of("Компактная","Стандартная","Просторная")),"short list labels "+visibleLabels);var after=color.localToScene(color.getLayoutBounds());require(Math.abs(before.getMinX()-after.getMinX())<.6&&Math.abs(before.getMinY()-after.getMinY())<.6&&Math.abs(before.getWidth()-after.getWidth())<.6&&Math.abs(before.getHeight()-after.getHeight())<.6,"popup moved neighbour: "+before+" -> "+after);
                screenshot(stage,"settings-narrow-spacious-open");key(d,KeyCode.ESCAPE);pulse(stage);require(!d.isShowing()&&stage.getScene().lookup("#morph-dropdown-surface")==null,"Escape did not close");
                screenshot(stage,"settings-narrow-spacious-closed");d.show();require(d.isShowing(),"reopen");
                String original=d.getValue();key(d,KeyCode.HOME);require(Objects.equals(original,d.getValue()),"keyboard cursor prematurely selected density");
                key(d,KeyCode.ENTER);require(!d.isShowing()&&"Компактная".equals(d.getValue()),"keyboard confirm density");
                d.show();require(d.isShowing(),"reopen after keyboard");density(app,"Компактная");pulse(stage);require(!d.isShowing()&&stage.getScene().lookup("#morph-dropdown-surface")==null,"density switch left overlay");
                sections.setValue("Производительность");pulse(stage);ToggleButton disclosure=(ToggleButton)stage.getScene().lookup("#technical-disclosure");require(disclosure!=null,"branded disclosure");disclosure.fire();pulse(stage);require(disclosure.isSelected(),"expand technical");for(Node n=disclosure;n!=null;n=n.getParent())if(n instanceof ScrollPane sc){sc.setVvalue(1);break;}pulse(stage);screenshot(stage,"technical-expanded");disclosure.fire();
                return null;});
            System.out.println("PASS narrow settings, custom density popup, unchanged neighbours, Escape, density change, technical disclosure");
            fx(()->{stage.setWidth(1440);stage.setHeight(900);show(app,"Заметки");pulse(stage);return null;});Thread.sleep(120);
            Path path=fx(()->((WorkspaceStore)field(app,"store")).root);
            var fixture=new AcademicStore.Note("ui-fixture","Проверка интерфейса","Тестовая заметка — сохранение при изменении размера","","","file-text",false,java.time.Instant.now().toString());
            AcademicStore.open(path).put(fixture);
            fx(()->{show(app,"Рабочий план");show(app,"Заметки");pulse(stage);ListView<AcademicStore.Note> list=(ListView<AcademicStore.Note>)stage.getScene().lookup("#notes-list");list.getSelectionModel().select(list.getItems().stream().filter(n->n.id().equals(fixture.id())).findFirst().orElseThrow());pulse(stage);return null;});
            NoteEditor editor=fx(()->(NoteEditor)stage.getScene().lookup("#note-text"));require(editor!=null,"fixture editor");
            fx(()->{editor.appendText(" — изменено");stage.setWidth(900);stage.setHeight(560);density(app,"Просторная");return null;});Thread.sleep(160);
            fx(()->{pulse(stage);require(editor==stage.getScene().lookup("#note-text"),"editor replaced during resize");require(editor.getText().endsWith("изменено"),"draft lost");Button categories=(Button)stage.getScene().lookup("#note-categories-toggle");require(categories.isVisible(),"categories not accessible");categories.fire();pulse(stage);Node tree=stage.getScene().lookup("#note-folders");require(tree.isVisible(),"category tree not visible");((Button)stage.getScene().lookup("#note-categories-back")).fire();pulse(stage);screenshot(stage,"notes-narrow-spacious");stage.setWidth(1920);stage.setHeight(900);return null;});Thread.sleep(140);
            fx(()->{pulse(stage);require(editor==stage.getScene().lookup("#note-text")&&editor.getText().endsWith("изменено"),"editor changed on resize back");screenshot(stage,"notes-wide-spacious");return null;});
            System.out.println("PASS responsive notes, actual draft retained, categories accessible");
            // High font size is a real theme setting, not equivalent to Windows DPI.
            fx(()->{Theme old=(Theme)field(app,"theme");theme(app,new Theme(1,"UI Large Light","#f6f6f6","#eeeeee","#e5e5e5","#222222","#555555","#676767",9,20));density(app,"Просторная");stage.setWidth(900);stage.setHeight(560);show(app,"Настройки");return null;});Thread.sleep(120);
            fx(()->{pulse(stage);ComboBox<String> sections=(ComboBox<String>)stage.getScene().lookup("#settings-section-selector");sections.setValue("Рабочая среда");pulse(stage);((ComboBox<String>)stage.getScene().lookup("#workspace-density")).setValue("Просторная");pulse(stage);screenshot(stage,"settings-large-light");stage.setWidth(1440);stage.setHeight(900);show(app,"Задания");pulse(stage);return null;});Thread.sleep(100);
            fx(()->{pulse(stage);ComboBox<?> c=(ComboBox<?>)field(app,"state");c.requestFocus();c.show();pulse(stage);Node popup=stage.getScene().lookup("#morph-dropdown-surface");require(popup!=null,"large font dropdown");within(stage,popup,"large font dropdown");screenshot(stage,"task-dropdown-large-light");key(c,KeyCode.ESCAPE);require(!c.isShowing(),"large font escape");return null;});
            System.out.println("PASS custom light theme and 20px font");
            fx(()->{app.stop();stage.close();return null;});Platform.exit();
        }catch(Throwable e){e.printStackTrace();System.exit(1);}});
    }
}
