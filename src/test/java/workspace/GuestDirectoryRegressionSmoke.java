package workspace;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.geometry.Point2D;
import javafx.scene.control.*;
import javafx.scene.control.skin.VirtualFlow;
import javafx.scene.input.*;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import static workspace.StageTenContinuationSmoke.*;

public final class GuestDirectoryRegressionSmoke extends Application {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static void set(Object object,String field,Object value)throws Exception{
        var f=object.getClass().getDeclaredField(field);f.setAccessible(true);f.set(object,value);
    }
    private static void mouse(StackPane layer,javafx.event.EventType<MouseEvent> type,double x,double y,boolean shortcut){
        Point2D scene=layer.localToScene(x,y);
        boolean down=type!=MouseEvent.MOUSE_RELEASED;
        layer.fireEvent(new MouseEvent(type,scene.getX(),scene.getY(),scene.getX(),scene.getY(),MouseButton.PRIMARY,1,false,shortcut,false,false,down,false,false,false,false,false,new PickResult(layer,x,y)));
    }
    private static void testRegistration(Stage stage)throws Exception{
        Path input=Path.of(System.getProperty("user.home"),"registration-fixture.properties");
        Files.writeString(input,"ORBITA_GOOGLE_CLIENT_ID=fixture\nORBITA_GOOGLE_CLIENT_SECRET=test-only\n");
        var step=new AtomicInteger();
        var timer=new javafx.animation.Timeline(new javafx.animation.KeyFrame(javafx.util.Duration.millis(120),e->{
            for(var window:List.copyOf(javafx.stage.Window.getWindows())){
                if(window.getScene()==null||!(window.getScene().getRoot() instanceof DialogPane pane))continue;
                if(step.get()==0 && "desktop-registration".equals(pane.getId())){
                    step.incrementAndGet();
                    ((Button)pane.lookupButton(pane.getButtonTypes().getFirst())).fire();return;
                }
                if(step.get()==1 && pane.lookup("#orbita-file-list") instanceof ListView<?> files){
                    for(int i=0;i<files.getItems().size();i++)if(files.getItems().get(i).toString().contains("registration-fixture.properties")){
                        files.getSelectionModel().clearAndSelect(i);
                        step.incrementAndGet();
                        ((Button)pane.lookupButton(pane.getButtonTypes().getFirst())).fire();return;
                    }
                }
                if(step.get()==2 && pane.lookup("#account-drive-access") instanceof CheckBox access){
                    if(access.isSelected())step.incrementAndGet();
                    ((Button)pane.lookupButton(ButtonType.CANCEL)).fire();return;
                }
            }
        }));
        timer.setCycleCount(35);
        timer.setOnFinished(e->List.copyOf(javafx.stage.Window.getWindows()).stream()
            .filter(w->w!=stage && w instanceof Stage).forEach(javafx.stage.Window::hide));
        String old=System.getProperty("ORBITA_GOOGLE_CLIENT_ID");
        try{
            System.setProperty("ORBITA_GOOGLE_CLIENT_ID","fixture-incomplete");
            timer.play();
            ((Button)stage.getScene().lookup("#connect-account-GOOGLE")).fire();
            check(step.get()==3,"Registration picker stopped at "+step.get());
            check(CloudOAuth.Config.load(CloudOAuth.Provider.GOOGLE,CloudOAuth.Purpose.DRIVE).configured(),"Drive registration not loaded");
            System.out.println("PASS registration picker, default drive permission, cancel before browser");
        }finally{
            timer.stop();DesktopRegistration.clear();Files.deleteIfExists(input);
            if(old==null)System.clearProperty("ORBITA_GOOGLE_CLIENT_ID");else System.setProperty("ORBITA_GOOGLE_CLIENT_ID",old);
        }
    }
    @Override public void start(Stage stage){
        FxWorkspace app=new FxWorkspace();app.start(stage);
        Thread.ofPlatform().start(()->{try{
            await(()->field(app,"store")!=null&&!((boolean)field(app,"busy")));
            var baseMethod=FxWorkspace.class.getDeclaredMethod("cloudBase");baseMethod.setAccessible(true);
            Path base=fx(()->(Path)baseMethod.invoke(app));
            Files.createDirectories(base.resolve("Temporary"));
            Path path=Files.createTempDirectory(base.resolve("Temporary"),"session-");
            WorkspaceStore ws=new WorkspaceStore(path);
            for(int i=0;i<8;i++)Files.writeString(path.resolve("fixture-"+i+".txt"),"test");
            var install=FxWorkspace.class.getDeclaredMethod("install",FxWorkspace.Session.class);install.setAccessible(true);
            fx(()->{
                set(app,"foreignComputer",true);
                install.invoke(app,new FxWorkspace.Session(ws,null,List.of(),true));
                UiAccountCompletionSmoke.show(app,"Настройки");UiAccountCompletionSmoke.pulse(stage);
                ((ToggleButton)stage.getScene().lookup("#settings-profile")).fire();
                UiAccountCompletionSmoke.pulse(stage);
                for(var provider:CloudOAuth.Provider.values()){
                    var button=stage.getScene().lookup("#connect-account-"+provider.name());
                    check(button instanceof Button b&&b.isVisible()&&!b.isDisabled(),"Missing guest connect action: "+provider);
                }
                testRegistration(stage);
                var history=new ListView<Integer>();
                for(int i=0;i<80;i++)history.getItems().add(i);
                var selection=history.getSelectionModel();
                selection.setSelectionMode(SelectionMode.MULTIPLE);
                var all=new TreeSet<>(history.getItems());
                OrbitaFiles.applySelection(selection,all);
                check(selection.getSelectedIndices().size()==80,"Picker failed to select all");
                var changes=new AtomicInteger();
                selection.getSelectedIndices().addListener((ListChangeListener<Integer>)c->changes.incrementAndGet());
                for(int i=0;i<40;i++)OrbitaFiles.applySelection(selection,all);
                check(changes.get()==0,"Stationary picker marquee changed selection");
                OrbitaFiles.applySelection(selection,new TreeSet<>(List.of(2,4,9)));
                check(selection.getSelectedIndices().equals(List.of(2,4,9)),"Range contraction lost selected rows");
                OrbitaFiles.applySelection(selection,new TreeSet<>(List.of(2,4,8,9)));
                check(selection.getSelectedIndices().equals(List.of(2,4,8,9)),"Single addition failed");
                System.out.println("PASS picker and recent files stable selection, shrink and expand");
                check(!(boolean)field(app,"busy"),"Cancellation started authorization");
                check(field(app,"store")==ws,"Guest profile replaced");
                check(!Files.exists(base.resolve(".accounts")),"Unexpected permanent account link");
                UiAccountCompletionSmoke.show(app,"Директории");
                var mode=FxWorkspace.class.getDeclaredMethod("fileMode",boolean.class);mode.setAccessible(true);mode.invoke(app,false);
                stage.setMaximized(false);stage.setWidth(1250);stage.setHeight(900);UiAccountCompletionSmoke.pulse(stage);
                return null;
            });
            await(()->((ListView<?>)field(app,"files")).getItems().size()==8);
            fx(()->{
                UiAccountCompletionSmoke.pulse(stage);
                var list=(ListView<?>)field(app,"files");var layer=(StackPane)field(app,"listLayer");
                var flow=(VirtualFlow<?>)list.lookup(".virtual-flow");
                check(flow!=null&&flow.getVisibleCell(7)!=null,"List cells not laid out");
                var last=flow.getVisibleCell(7);
                double startY=layer.sceneToLocal(last.localToScene(last.getBoundsInLocal())).getMaxY()+15;
                check(startY<layer.getHeight()-5,"Fixture needs empty space below the rows");
                list.getSelectionModel().clearSelection();
                var changes=new AtomicInteger();
                list.getSelectionModel().getSelectedIndices().addListener((ListChangeListener<Integer>)c->changes.incrementAndGet());
                mouse(layer,MouseEvent.MOUSE_PRESSED,20,startY,false);
                mouse(layer,MouseEvent.MOUSE_DRAGGED,layer.getWidth()-28,2,false);
                check(list.getSelectionModel().getSelectedIndices().size()==8,"Rectangle did not select all 8 rows: "+list.getSelectionModel().getSelectedIndices());
                int initial=changes.get();
                check(initial<=2,"Selection was not batched: "+initial);
                for(int i=0;i<40;i++)mouse(layer,MouseEvent.MOUSE_DRAGGED,layer.getWidth()-28,2,false);
                check(changes.get()==initial,"Stationary rectangle repeatedly rewrites selection");
                mouse(layer,MouseEvent.MOUSE_RELEASED,layer.getWidth()-28,2,false);
                check(!((javafx.scene.shape.Rectangle)field(app,"listMarquee")).isVisible(),"Selection rectangle remained visible");
                check(list.getSelectionModel().getSelectedIndices().size()==8,"Release lost selection");
                System.out.println("PASS guest account buttons, list marquee selects all, stationary drag caused zero selection updates");
                // Exercise a virtualized list larger than the viewport, including the
                // preserved logical anchor when cells are recycled during scroll.
                var entries=new ArrayList<FxWorkspace.FileEntry>();
                for(int i=0;i<80;i++)entries.add(new FxWorkspace.FileEntry(path.resolve("long-"+i+".txt"),false,5,0));
                var render=FxWorkspace.class.getDeclaredMethod("renderFiles",List.class);render.setAccessible(true);render.invoke(app,entries);
                list.getSelectionModel().clearSelection();UiAccountCompletionSmoke.pulse(stage);list.layout();
                flow=(VirtualFlow<?>)list.lookup(".virtual-flow");
                flow.layout();flow.scrollTo(79);flow.setPosition(1);flow.layout();
                var end=flow.getVisibleCell(79);check(end!=null,"Last virtual row not laid out: count="+list.getItems().size()+", visible="+flow.getFirstVisibleCell().getIndex()+".."+flow.getLastVisibleCell().getIndex());
                double endY=layer.sceneToLocal(end.localToScene(end.getBoundsInLocal())).getMaxY()-1;
                mouse(layer,MouseEvent.MOUSE_PRESSED,20,endY,false);
                mouse(layer,MouseEvent.MOUSE_DRAGGED,layer.getWidth()-28,1,false);
                for(int i=0;i<100&&flow.getPosition()>0;i++){
                    if(flow.scrollPixels(-150)==0)break;
                    mouse(layer,MouseEvent.MOUSE_DRAGGED,layer.getWidth()-28,1,false);
                }
                check(list.getSelectionModel().getSelectedIndices().size()==80,"Virtual scrolling lost previous rows: "+list.getSelectionModel().getSelectedIndices().size());
                mouse(layer,MouseEvent.MOUSE_RELEASED,layer.getWidth()-28,1,false);
                System.out.println("PASS marquee retains all 80 rows across virtualized scrolling");
                app.stop();stage.close();Platform.exit();return null;
            });
        }catch(Throwable ex){ex.printStackTrace();System.exit(1);}});
    }
    public static void main(String[] args){launch(args);}
}
