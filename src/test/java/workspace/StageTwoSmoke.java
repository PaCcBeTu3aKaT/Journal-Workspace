package workspace;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.*;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.concurrent.*;
import java.util.prefs.Preferences;

/** Real JavaFX regressions, using an isolated fixture profile, never a live account. */
public final class StageTwoSmoke extends Application {
    private static <T> T fx(Callable<T> action) throws Exception {
        FutureTask<T> t=new FutureTask<>(action);Platform.runLater(t);return t.get(15,TimeUnit.SECONDS);
    }
    private static Object field(Object o,String name)throws Exception{var f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);}
    private static void invoke(Object o,String name,Class<?> type,Object value)throws Exception{var m=o.getClass().getDeclaredMethod(name,type);m.setAccessible(true);m.invoke(o,value);}
    private static void require(boolean value,String msg){if(!value)throw new AssertionError(msg);}
    private static void pulse(Scene s){s.getRoot().applyCss();s.getRoot().layout();}
    private static void snapshot(Scene s,String name)throws Exception{
        var image=s.snapshot(null);var out=new java.awt.image.BufferedImage((int)image.getWidth(),(int)image.getHeight(),java.awt.image.BufferedImage.TYPE_INT_RGB);
        var reader=image.getPixelReader();for(int y=0;y<out.getHeight();y++)for(int x=0;x<out.getWidth();x++)out.setRGB(x,y,reader.getArgb(x,y));
        Path target=Path.of("build/stage-two-ui",name+".png");Files.createDirectories(target.getParent());javax.imageio.ImageIO.write(out,"png",target.toFile());
    }
    @Override public void start(Stage stage){FxWorkspace app=new FxWorkspace();app.start(stage);Thread.ofPlatform().start(()->{try{
        for(int i=0;i<100;i++){if(fx(()->field(app,"store")!=null&&!((boolean)field(app,"busy"))))break;if(i==99)throw new AssertionError("Fixture startup");Thread.sleep(100);}
        fx(()->{stage.setMaximized(false);stage.setWidth(1440);stage.setHeight(900);invoke(app,"show",String.class,"Настройки");pulse(stage.getScene());((TextField)stage.getScene().lookup("#settings-search")).setText("Плотность");return null;});Thread.sleep(350);
        Node densityLabel=fx(()->{pulse(stage.getScene());Node match=stage.getScene().getRoot().lookupAll(".label").stream().filter(n->n instanceof Label l&&l.getText().equals("Плотность")&&n.getPseudoClassStates().contains(PseudoClass.getPseudoClass("settings-match"))).findFirst().orElseThrow();require(stage.getScene().getRoot().lookupAll(".button").stream().noneMatch(n->n instanceof Button b&&b.getText().equals("Свернуть панель")),"Duplicate sidebar command");require(stage.getScene().lookup("#sidebar-toggle")!=null,"Missing permanent sidebar toggle");snapshot(stage.getScene(),"settings-parameter-search");return match;});
        fx(()->{((TextField)stage.getScene().lookup("#settings-search")).clear();require(!densityLabel.getPseudoClassStates().contains(PseudoClass.getPseudoClass("settings-match")),"Stale search highlight");invoke(app,"show",String.class,"Задания");pulse(stage.getScene());return null;});Thread.sleep(250);
        fx(()->{var table=(TableView<ru.javajournal.core.model.Homework>)field(app,"tasks");var due=(TableColumn<ru.javajournal.core.model.Homework,LocalDate>)table.getColumns().stream().filter(c->c.getText().equals("Срок")).findFirst().orElseThrow();
            require(due.getCellData(0) instanceof LocalDate,"Date sorting must retain LocalDate");require(due.getComparator().compare(LocalDate.of(2026,12,31),LocalDate.of(2027,1,1))<0,"Year boundary sorting");
            require(table.lookupAll(".table-cell").stream().anyMatch(n->n instanceof TableCell<?,?> c&&c.getText()!=null&&c.getText().matches("[0-9]{2}\\.[0-9]{2}\\.[0-9]{4}")),"No formatted date cells");return null;});
        ComboBox<?> combo=fx(()->(ComboBox<?>)field(app,"state"));Object selection=fx(combo::getValue);
        fx(()->{combo.show();return null;});Thread.sleep(300);
        fx(()->{require(stage.getScene().lookup("#morph-dropdown-surface")!=null,"No menu before resize");stage.setWidth(1100);return null;});Thread.sleep(300);
        fx(()->{require(!combo.isShowing()&&stage.getScene().lookup("#morph-dropdown-surface")==null,"Resize left stale menu");require(java.util.Objects.equals(selection,combo.getValue()),"Resize changed selection");stage.setWidth(1440);return null;});Thread.sleep(250);
        fx(()->{combo.show();return null;});Thread.sleep(300);
        fx(()->{invoke(app,"apply",Theme.class,Theme.LIGHT);pulse(stage.getScene());require(!combo.isShowing()&&stage.getScene().lookup("#morph-dropdown-surface")==null,"Theme left stale menu");require(Math.abs(combo.lookup(".arrow").getRotate())<1,"Arrow not restored");require(java.util.Objects.equals(selection,combo.getValue()),"Theme changed selection");snapshot(stage.getScene(),"tasks-light");return null;});
        System.out.println("PASS exact settings highlight, duplicate removal, resize/theme menu cleanup");
        Dialog<ButtonType> dialog=fx(()->{Dialog<ButtonType> d=new Dialog<>();d.initModality(Modality.NONE);invoke(app,"styleDialog",Dialog.class,d);d.setTitle("Проверка оформления");d.getDialogPane().setContent(new VBox(12,new Label("Проверка текста"),new ThemedDatePicker(LocalDate.of(2026,12,16)),new Button("Действие")));d.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);d.show();return d;});Thread.sleep(250);
        for(String density:new String[]{"Компактная","Просторная","Стандартная"})fx(()->{Preferences.userNodeForPackage(FxWorkspace.class).put("density",density);invoke(app,"applyDensity",Theme.class,Theme.LIGHT);var classes=dialog.getDialogPane().getStyleClass();require(classes.contains("density-compact")==density.equals("Компактная")&&classes.contains("density-spacious")==density.equals("Просторная"),"Dialog density mismatch");return null;});
        DatePicker picker=fx(()->(DatePicker)dialog.getDialogPane().lookup(".date-picker"));fx(()->{picker.show();return null;});Thread.sleep(350);
        PopupWindow popup=fx(()->Window.getWindows().stream().filter(w->w instanceof PopupWindow&&w.isShowing()&&w.getScene().getRoot().lookup(".date-picker-popup")!=null).map(w->(PopupWindow)w).findFirst().orElseThrow());
        fx(()->{invoke(app,"apply",Theme.class,Theme.GRAPHITE);pulse(dialog.getDialogPane().getScene());require(dialog.getDialogPane().getScene().getFill().equals(Color.web(Theme.GRAPHITE.background())),"Dialog fill stale");require(dialog.getDialogPane().getStyle().contains(Theme.GRAPHITE.background()),"Dialog theme stale");if(popup.isShowing()){require(popup.getScene().getRoot().getStyle().contains(Theme.GRAPHITE.background()),"Date popup theme stale");snapshot(popup.getScene(),"date-popup-dark");}else throw new AssertionError("Theme closed native date popup");picker.hide();snapshot(dialog.getDialogPane().getScene(),"dialog-dark");dialog.close();app.stop();stage.close();Platform.exit();return null;});
        System.out.println("PASS open dialog density and live native date popup theme");
    }catch(Throwable e){e.printStackTrace();System.exit(1);}});}
    public static void main(String[] args){launch(args);}
}
