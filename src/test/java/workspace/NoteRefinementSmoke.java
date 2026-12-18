package workspace;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.scene.Node;
import javafx.stage.Stage;
import jfx.incubator.scene.control.richtext.TextPos;
import jfx.incubator.scene.control.richtext.model.StyleAttributeMap;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import static workspace.StageTenContinuationSmoke.*;

public final class NoteRefinementSmoke extends Application {
    private static void require(boolean value,String label){if(!value)throw new AssertionError(label);}
    private static void select(NoteEditor e,int first,int last){e.select(TextPos.ofLeading(0,first),TextPos.ofLeading(0,last));}
    private static Button tool(Stage stage,String role){return (Button)stage.getScene().getRoot().lookupAll(".note-format-tool").stream().filter(n->role.equals(n.getProperties().get("format-role"))).findFirst().orElseThrow();}
    @Override public void start(Stage stage){
        FxWorkspace app=new FxWorkspace();app.start(stage);
        Thread.ofPlatform().start(()->{try{
            await(()->field(app,"store")!=null&&!((boolean)field(app,"busy")));
            Path root=fx(()->((WorkspaceStore)field(app,"store")).root);
            AcademicStore data=AcademicStore.open(root);
            // Tests use actual saved rich documents, including boundary lengths and Unicode.
            fx(()->{
                for(String text:List.of("", "1","123456789","Привет 🙂","a\n\nб","☐ test\n")){
                    NoteEditor source=new NoteEditor(text,"",()->{});source.select(TextPos.ZERO,source.getDocumentEnd());source.toggle(StyleAttributeMap.BOLD);source.toggle(StyleAttributeMap.ITALIC);
                    NoteEditor reopened=new NoteEditor(source.getText(),source.rich(),()->{});
                    require(text.equals(reopened.getText()),"roundtrip text");
                    if(!text.isEmpty()){reopened.select(TextPos.ZERO,reopened.getDocumentEnd());require(reopened.formatState(StyleAttributeMap.BOLD)==NoteEditor.FormatState.ON,"roundtrip bold for length "+text.length()+" state="+reopened.formatState(StyleAttributeMap.BOLD));reopened.toggle(StyleAttributeMap.BOLD);require(reopened.formatState(StyleAttributeMap.BOLD)==NoteEditor.FormatState.OFF,"toggle off");require(reopened.formatState(StyleAttributeMap.ITALIC)==NoteEditor.FormatState.ON,"keep italic");}
                }
                var intact=new NoteEditor("полный тест", "", ()->{});
                try{new NoteEditor("полный тест плюс утраченный фрагмент",intact.rich(),()->{});throw new AssertionError("partial rich source accepted");}catch(java.io.IOException expected){}
                NoteEditor mixed=new NoteEditor("123456789","",()->{});select(mixed,6,9);mixed.toggle(StyleAttributeMap.BOLD);select(mixed,0,9);
                require(mixed.formatState(StyleAttributeMap.BOLD)==NoteEditor.FormatState.MIXED,"mixed detected");mixed.toggle(StyleAttributeMap.BOLD);require(mixed.formatState(StyleAttributeMap.BOLD)==NoteEditor.FormatState.ON,"mixed apply all");mixed.toggle(StyleAttributeMap.BOLD);require(mixed.formatState(StyleAttributeMap.BOLD)==NoteEditor.FormatState.OFF,"mixed then remove");
                mixed.getModel().undo(null);mixed.select(TextPos.ZERO,mixed.getDocumentEnd());require(mixed.formatState(StyleAttributeMap.BOLD)==NoteEditor.FormatState.ON,"undo style");mixed.getModel().redo(null);mixed.select(TextPos.ZERO,mixed.getDocumentEnd());require(mixed.formatState(StyleAttributeMap.BOLD)==NoteEditor.FormatState.OFF,"redo style");
                return null;
            });
            System.out.println("PASS rich roundtrip, mixed, independent styles and undo/redo");
            Stage checkStage=fx(()->{
                NoteEditor checklist=new NoteEditor("☐ первый\n☑ второй\nтретий","",()->{});
                checklist.select(TextPos.ZERO,checklist.getDocumentEnd());checklist.prefix("☐ ");
                require(checklist.getText().equals("☐ первый\n☑ второй\n☐ третий"),"mixed checklist preserves completed item");
                checklist.select(TextPos.ofLeading(0,2),checklist.getParagraphEnd(0));checklist.toggle(StyleAttributeMap.BOLD);
                require(checklist.markdown().startsWith("- [ ] **первый**\n- [x] второй"),"markdown marker independent from split styles: "+checklist.markdown());
                var restored=new NoteEditor(checklist.getText(),checklist.rich(),()->{});
                var win=new Stage();win.setTitle("Checklist");var scene=new javafx.scene.Scene(restored,620,340);
                scene.getStylesheets().add(NoteRefinementSmoke.class.getResource("jw.css").toExternalForm());restored.setStyle(Theme.GRAPHITE.css());win.setScene(scene);win.show();restored.applyCss();restored.layout();return win;
            });Thread.sleep(250);
            fx(()->{
                NoteEditor ed=(NoteEditor)checkStage.getScene().getRoot();
                var markers=ed.lookupAll("*").stream().filter(n->n instanceof javafx.scene.text.Text t&&NoteEditor.MARKER_FONT.equals(t.getFont().getFamily())).map(n->(javafx.scene.text.Text)n).sorted(Comparator.comparingDouble(t->t.localToScreen(t.getBoundsInLocal()).getMinY())).toList();
                require(markers.size()==3,"each checklist row has exactly one real inline marker, got "+markers.size());
                require(ed.getLeftDecorator()==null,"no duplicate gutter checkbox");
                var bounds=markers.getFirst().localToScreen(markers.getFirst().getBoundsInLocal());var robot=new javafx.scene.robot.Robot();robot.mouseMove(bounds.getCenterX(),bounds.getCenterY());robot.mouseClick(javafx.scene.input.MouseButton.PRIMARY);return null;
            });Thread.sleep(250);
            fx(()->{
                NoteEditor ed=(NoteEditor)checkStage.getScene().getRoot();
                require(ed.getText().startsWith("☑ первый"),"physical click on inline marker: "+ed.getText());
                ed.select(TextPos.ofLeading(0,2));
                javafx.event.Event.fireEvent(ed,new javafx.scene.input.KeyEvent(javafx.scene.input.KeyEvent.KEY_PRESSED,"","",javafx.scene.input.KeyCode.ENTER,false,true,false,false));
                require(ed.getText().startsWith("☐ первый"),"keyboard toggle");
                ed.undo();require(ed.getText().startsWith("☑ первый"),"marker undo");
                var again=new NoteEditor(ed.getText(),ed.rich(),()->{});require(again.getText().startsWith("☑ первый"),"marker persisted");
                checkStage.close();return null;
            });
            System.out.println("PASS one inline Lucide checkbox, real click, keyboard toggle, undo, mixed list, Markdown and reopening");

            var good=new AcademicStore.Note("notes-fixture-good","Healthy","123456789","","","file-text",false,Instant.now().toString());
            var bad=new AcademicStore.Note("notes-fixture-bad","Damaged fixture","Preserved plain text","","","file-text",false,Instant.now().toString()).formatted("Damaged fixture","Preserved plain text","","","file-text",false,"!!!invalid-base64!!!");
            data.put(good);data.put(bad);
            fx(()->{var m=FxWorkspace.class.getDeclaredMethod("show",String.class);m.setAccessible(true);m.invoke(app,"Заметки");return null;});
            await(()->stage.getScene().lookup("#notes-list")!=null);
            fx(()->{
                var list=(ListView<AcademicStore.Note>)stage.getScene().lookup("#notes-list");
                list.getSelectionModel().select(list.getItems().stream().filter(n->n.id().equals(good.id())).findFirst().orElseThrow());
                return null;
            });
            await(()->stage.getScene().lookup("#note-text")!=null);
            fx(()->{
                NoteEditor e=(NoteEditor)stage.getScene().lookup("#note-text");select(e,9,0);
                tool(stage,"bold").fire();tool(stage,"italic").fire();
                require(e.formatState(StyleAttributeMap.BOLD)==NoteEditor.FormatState.ON,"toolbar bold");
                tool(stage,"bold").fire();require(e.formatState(StyleAttributeMap.BOLD)==NoteEditor.FormatState.OFF,"toolbar remove bold");
                require(e.formatState(StyleAttributeMap.ITALIC)==NoteEditor.FormatState.ON,"toolbar keeps italic");
                require(e.getSelection().getAnchor().offset()==9&&e.getSelection().getCaret().offset()==0,"direction preserved");
                e.appendText(" Saved");
                require(e.matches("saved").size()==1,"case-insensitive note search");
                e.selectMatch(e.matches("saved").getFirst());require(e.getSelection().getMin().offset()==10,"match offset");
                
                var list=(ListView<AcademicStore.Note>)stage.getScene().lookup("#notes-list");
                list.getSelectionModel().select(list.getItems().stream().filter(n->n.id().equals(bad.id())).findFirst().orElseThrow());
                require(stage.getScene().lookup("#note-recovery-text") instanceof TextArea t&&!t.isEditable(),"safe recovery");
                require(stage.getScene().lookup("#note-text")==null,"no stale editor");
                require(data.notes().stream().anyMatch(n->n.id().equals(good.id())&&n.body().endsWith(" Saved")),"flush before switch");
                require(data.notes().stream().anyMatch(n->n.equals(bad)),"bad original unchanged");
                ((Button)stage.getScene().lookup("#note-recovery-copy")).fire();
                require(data.notes().stream().anyMatch(n->!n.id().equals(bad.id())&&n.body().equals(bad.body())&&n.rich().isBlank()),"recovery copy");
                require(data.notes().stream().anyMatch(n->n.equals(bad)),"original after recovery");
                return null;
            });
            fx(()->{
                var list=(ListView<AcademicStore.Note>)stage.getScene().lookup("#notes-list");
                list.getSelectionModel().select(list.getItems().stream().filter(n->n.id().equals(good.id())).findFirst().orElseThrow());
                NoteEditor editor=(NoteEditor)stage.getScene().lookup("#note-text");
                javafx.event.Event.fireEvent(editor,new javafx.scene.input.KeyEvent(javafx.scene.input.KeyEvent.KEY_PRESSED,"","",javafx.scene.input.KeyCode.F,false,true,false,false));
                var query=(TextField)stage.getScene().lookup("#note-find-query");require(query!=null&&query.getParent().isVisible(),"Ctrl+F panel");query.setText("saved");
                require(((Label)stage.getScene().lookup("#note-find-count")).getText().equals("1 / 1"),"search count");
                var bounds=editor.localToScreen(editor.getBoundsInLocal());
                require(bounds!=null,"editor in scene");
                javafx.event.Event.fireEvent(editor,new javafx.scene.input.ContextMenuEvent(javafx.scene.input.ContextMenuEvent.CONTEXT_MENU_REQUESTED,12,12,bounds.getMinX()+12,bounds.getMinY()+12,false,new javafx.scene.input.PickResult(editor,12,12)));
                var menus=javafx.stage.Window.getWindows().stream().filter(w->w instanceof ContextMenu&&w.isShowing()).map(w->(ContextMenu)w).toList();
                require(menus.size()==1&&menus.getFirst() instanceof AnimatedContextMenu,"one branded context menu");
                require(menus.getFirst().getItems().stream().anyMatch(i->"Вставить без форматирования".equals(i.getText())),"plain paste menu");
                menus.getFirst().hide();
                return null;
            });
            System.out.println("PASS Ctrl+F search and one branded context menu");
            System.out.println("PASS toolbar actions, immediate save, damaged note isolated, recovery copy");
            fx(()->{app.stop();stage.close();return null;});Platform.exit();
        }catch(Throwable ex){ex.printStackTrace();System.exit(1);}});
    }
}
