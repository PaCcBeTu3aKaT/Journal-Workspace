package workspace;

import com.fasterxml.jackson.databind.ObjectMapper;
import javafx.animation.*;
import javafx.geometry.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Popup;
import javafx.util.Duration;
import ru.javajournal.core.model.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.function.*;

/** Profile-scoped academic inbox and ephemeral toasts; file history is independent. */
final class AcademicNotices implements AutoCloseable {
    record Notice(String id,String target,String title,String description,String timestamp,boolean reminder,boolean unread) {
        Notice read(){return new Notice(id,target,title,description,timestamp,reminder,false);}
    }
    private static final ObjectMapper JSON=new ObjectMapper();
    private static final Map<Path,Inbox> INBOXES=new HashMap<>();
    private static final class Inbox {
        final Path file;final List<Notice> items=new ArrayList<>();final Set<AcademicNotices> views=new HashSet<>();
        Inbox(Path file)throws Exception{this.file=file;if(Files.exists(file,LinkOption.NOFOLLOW_LINKS)){if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)||Files.size(file)>2*1024*1024)throw new java.io.IOException("Недоступен центр уведомлений");items.addAll(List.of(JSON.readValue(file.toFile(),Notice[].class)));}}
        void save()throws Exception{Path tmp=Files.createTempFile(file.getParent(),"notices-",".part");try{JSON.writeValue(tmp.toFile(),items);try{Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}catch(AtomicMoveNotSupportedException e){Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING);}}finally{Files.deleteIfExists(tmp);}for(var v:List.copyOf(views))v.render();}
    }
    private final Supplier<Theme> theme;private final Consumer<String> open,snooze;private final Runnable create;private final Predicate<String> active;private final Consumer<Throwable> errors;private final MotionEngine motion;
    private final Button bell = new Button();private final VBox stack = new VBox(6),entries = new VBox(5);private final Popup popup = new Popup();private final Deque<Notice> queue = new ArrayDeque<>();private final Map<HBox,PauseTransition> timers=new HashMap<>();private Inbox inbox;private final ScrollPane scroll=new ScrollPane(entries);
    AcademicNotices(Supplier<Theme> theme,Consumer<String> open,Consumer<String> snooze,Runnable create,Predicate<String> active,Consumer<Throwable> errors,MotionEngine motion){
        this.theme=theme;this.open=open;this.snooze=snooze;this.create=create;this.active=active;this.errors=errors;this.motion=motion;
        bell.setId("academic-notifications");bell.setGraphic(Icons.icon("bell",18));bell.setTooltip(new Tooltip("Уведомления"));bell.setOnAction(e->toggle());
        stack.setId("academic-toast-stack");stack.setMaxSize(360,Region.USE_PREF_SIZE);stack.setPickOnBounds(false);StackPane.setAlignment(stack,Pos.TOP_RIGHT);StackPane.setMargin(stack,new Insets(12,18,0,0));
        popup.setAutoHide(true);popup.setHideOnEscape(true);popup.setConsumeAutoHidingEvents(false);
        scroll.setId("academic-inbox-scroll");scroll.setFitToWidth(true);scroll.setPrefViewportHeight(70);scroll.setMaxHeight(300);scroll.setFitToHeight(false);scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        Button clear=new Button("Очистить"),add=new Button("Напомнить");clear.setOnAction(e->{if(inbox!=null){inbox.items.clear();save();}});add.setOnAction(e->{popup.hide();create.run();});
        VBox pane=new VBox(8,new Label("Уведомления"),scroll,new HBox(6,clear));pane.setPrefWidth(350);pane.setMaxWidth(350);pane.getStyleClass().add("academic-notices");popup.getContent().add(pane);
    }
    Button button(){return bell;}
    VBox stack(){return stack;}
    void attach(Path root){try{Path key=root.toRealPath();if(inbox!=null&&inbox.file.equals(key.resolve(".journal/academic-notices.json")))return;close();inbox=INBOXES.get(key);if(inbox==null){inbox=new Inbox(key.resolve(".journal/academic-notices.json"));INBOXES.put(key,inbox);}inbox.views.add(this);render();}catch(Exception e){errors.accept(e);}}
    void show(List<AcademicStore.Event> due){String now=Instant.now().toString();List<Notice> n=due.stream().map(e->new Notice("reminder:"+e.id()+":"+e.date()+":"+e.time(),e.id(),e.title(),e.official()?"Срок сдачи: "+e.date():"Напоминание",now,true,true)).toList();publish(n,NotificationSounds.Event.REMINDER);}
    void synced(List<Homework> before,List<Homework> after,boolean complete){if(inbox==null)return;Path baseline=inbox.file.resolveSibling("academic-notices-baseline");if(!Files.isRegularFile(baseline,LinkOption.NOFOLLOW_LINKS)){if(complete)try{Files.writeString(baseline,"1",StandardOpenOption.CREATE_NEW);}catch(FileAlreadyExistsException ignored){}catch(java.io.IOException e){errors.accept(e);}return;}updates(before,after);}
    void updates(List<Homework> before,List<Homework> after){Map<String,Homework> old=new HashMap<>();before.forEach(h->old.put(h.id(),h));List<Notice> changed=new ArrayList<>();String now=Instant.now().toString();for(var h:after){if(h.status()==HomeworkStatus.deleted)continue;var prev=old.get(h.id());if(prev==null){changed.add(new Notice("new:"+h.id(),"official:"+h.id(),h.title(),"Новое задание    "+h.subject(),now,false,true));}else if(!Objects.equals(prev.due(),h.due())){changed.add(new Notice("due:"+h.id()+":"+h.due(),"official:"+h.id(),h.title(),"Срок изменён: "+Objects.toString(h.due(),"—"),now,false,true));}if(prev!=null&&h.status()==HomeworkStatus.done&&(prev.status()!=HomeworkStatus.done||!Objects.equals(prev.grade(),h.grade()))){changed.add(new Notice("grade:"+h.id()+":"+h.grade(),"official:"+h.id(),h.title(),"Проверено"+(h.grade()==null?"":"    "+h.grade()),now,false,true));}}publish(changed,changed.stream().anyMatch(x->x.id().startsWith("grade:"))?NotificationSounds.Event.NEW_GRADE:NotificationSounds.Event.NEW_TASK);}
    private void publish(List<Notice> due,NotificationSounds.Event sound){if(due.isEmpty()||inbox==null)return;Set<String> seen=new HashSet<>();inbox.items.forEach(n->seen.add(n.id()));List<Notice> fresh=due.stream().filter(n->seen.add(n.id())).toList();if(fresh.isEmpty())return;inbox.items.addAll(0,fresh);while(inbox.items.size()>300)inbox.items.removeLast();queue.addAll(fresh);save();NotificationSounds.fire(sound);pump();}
    void themeChanged(){if(popup.isShowing())decoratePopup();}
    private void decoratePopup(){var pane=(VBox)popup.getContent().getFirst();pane.setStyle(theme.get().css()+";-fx-background-color:"+theme.get().surface()+";-fx-background-radius:8;");pane.getStylesheets().setAll(getClass().getResource("jw.css").toExternalForm(),theme.get().radiusStylesheet());pane.applyCss();}
    private void toggle(){if(popup.isShowing()){popup.hide();return;}var b=bell.localToScreen(bell.getBoundsInLocal());if(b==null)return;decoratePopup();if(inbox!=null){inbox.items.replaceAll(Notice::read);save();}render();popup.show(bell,b.getMaxX()-350,b.getMaxY()+4);}
    private void save(){try{if(inbox!=null)inbox.save();}catch(Exception e){errors.accept(e);render();}}
    private void render(){entries.getChildren().clear();if(inbox==null||inbox.items.isEmpty())entries.getChildren().add(new Label("Нет уведомлений"));else for(var n:inbox.items)entries.getChildren().add(card(n,false));scroll.setPrefViewportHeight(inbox==null||inbox.items.isEmpty()?48:Math.min(290,90*inbox.items.size()));bell.setText(inbox!=null&&inbox.items.stream().anyMatch(Notice::unread)?"•":"");}
    private HBox card(Notice n,boolean toast){
        Label title=new Label(n.title());title.setWrapText(true);title.setStyle("-fx-font-weight:bold;");Label text=new Label(n.description());text.setWrapText(true);text.getStyleClass().add("muted");VBox labels=new VBox(3,title,text);HBox.setHgrow(labels,Priority.ALWAYS);
        if(!toast){Label stamp=new Label(n.timestamp().replace('T',' ').substring(0,16));stamp.getStyleClass().add("muted");labels.getChildren().add(stamp);}
        if(n.reminder()&&active.test(n.target())){Button later=new Button("Отложить");later.setOnAction(e->{snooze.accept(n.target());if(toast)removeRow((HBox)labels.getParent());else{inbox.items.remove(n);save();}});labels.getChildren().add(later);}
        Button close=new Button("×");HBox row=new HBox(8,Icons.icon("bell",18),labels,close);row.getStyleClass().add("academic-toast");row.setAlignment(Pos.CENTER_LEFT);title.setOnMouseClicked(a->{popup.hide();open.accept(n.target());if(toast)removeRow(row);});text.setOnMouseClicked(a->{popup.hide();open.accept(n.target());if(toast)removeRow(row);});
        close.setOnAction(a->{if(toast)removeRow(row);else if(inbox!=null){inbox.items.remove(n);save();}});return row;
    }
    private void pump(){while(stack.getChildren().size()<3&&!queue.isEmpty()){
        Notice n=queue.removeFirst();if(n.reminder()&&!active.test(n.target()))continue;HBox row=card(n,true);stack.getChildren().add(row);if(motion.enabled()){row.setOpacity(0);row.setTranslateY(-12);FadeTransition f=new FadeTransition(Duration.millis(170),row);f.setToValue(1);TranslateTransition t=new TranslateTransition(Duration.millis(170),row);t.setToY(0);new ParallelTransition(f,t).play();}PauseTransition pause=new PauseTransition(Duration.seconds(6));timers.put(row,pause);pause.setOnFinished(a->removeRow(row));row.setOnMouseEntered(a->pause.pause());row.setOnMouseExited(a->pause.play());pause.play();}}
    private void removeRow(HBox row){if(!stack.getChildren().contains(row)||Boolean.TRUE.equals(row.getProperties().put("closing",true)))return;var timer=timers.remove(row);if(timer!=null)timer.stop();if(!motion.enabled()){stack.getChildren().remove(row);pump();return;}FadeTransition f=new FadeTransition(Duration.millis(160),row);f.setToValue(0);TranslateTransition t=new TranslateTransition(Duration.millis(160),row);t.setToY(-8);ParallelTransition all=new ParallelTransition(f,t);all.setOnFinished(a->{stack.getChildren().remove(row);pump();});all.play();}
    static void forget(Path root){INBOXES.remove(root.toAbsolutePath().normalize());}
    @Override public void close(){popup.hide();queue.clear();timers.values().forEach(PauseTransition::stop);timers.clear();stack.getChildren().clear();if(inbox!=null)inbox.views.remove(this);inbox=null;render();}
}
