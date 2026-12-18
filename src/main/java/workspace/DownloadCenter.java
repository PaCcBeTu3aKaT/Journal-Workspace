package workspace;

import javafx.application.Platform;
import javafx.collections.*;
import javafx.collections.transformation.FilteredList;
import java.io.Closeable;
import javafx.beans.property.*;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import java.nio.file.*;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

/** Single application-wide queue. Only the FX thread mutates presentation state. */
final class DownloadCenter {
    enum State { QUEUED, RUNNING, CANCELLING, DONE, FAILED, CANCELLED }
    static final DownloadCenter INSTANCE = new DownloadCenter();
    private static final ThreadLocal<Consumer<long[]>> REPORT = new ThreadLocal<>();
    private static final ThreadLocal<Job> CURRENT=new ThreadLocal<>();
    static void stream(Closeable value){Job j=CURRENT.get();if(j!=null){j.stream=value;if(j.cancelled&&value!=null)try{value.close();}catch(java.io.IOException ignored){}}}
    static void report(long count,long total){var r=REPORT.get();if(r!=null)r.accept(new long[]{count,total});}
    static final class Job {
        volatile boolean skipped;
        final String source,name;final Path root;Callable<Path> action;Consumer<Path> complete;Consumer<Exception> failed=e->{};final boolean interruptible;boolean automationEnabled=true;
        final ObjectProperty<State> state=new SimpleObjectProperty<>(State.QUEUED);
        final BooleanProperty retryable=new SimpleBooleanProperty(true);final DoubleProperty progress=new SimpleDoubleProperty(-1);final StringProperty detail=new SimpleStringProperty("В очереди");
        volatile Thread worker;volatile boolean cancelled;volatile AutomationRules.Result automation;volatile Closeable stream;Path result;
        Job(String source,String name,Path root,Callable<Path> action,Consumer<Path> complete,boolean interruptible){this.source=source;this.name=name;this.root=root;this.action=action;this.complete=complete;this.interruptible=interruptible;}
    }
    void discardProfile(Path root){for(Job job:java.util.List.copyOf(jobs))if(java.util.Objects.equals(job.root,root)&&terminal(job.state.get())){forget(job);jobs.remove(job);}}
    static void skipped(){Job job=CURRENT.get();if(job!=null)job.skipped=true;}
    final ObservableList<Job> jobs=FXCollections.observableArrayList();private Job active;
    Job submit(String source,String name,Path root,Callable<Path> action,Consumer<Path> complete,boolean interruptible){
        Job j=new Job(source,name,root,action,complete,interruptible);jobs.add(0,j);jobs.removeIf(x->jobs.size()>200&&x!=active&&terminal(x.state.get()));pump();return j;
    }
    Job submitTransfer(String source,String name,Path root,Callable<Path> action,Consumer<Path> complete){Job j=new Job(source,name,root,action,complete,true);j.automationEnabled=false;jobs.add(0,j);jobs.removeIf(x->jobs.size()>200&&x!=active&&terminal(x.state.get()));pump();return j;}
    private static boolean terminal(State s){return s==State.DONE||s==State.FAILED||s==State.CANCELLED;}
    private void pump(){if(active!=null)return;for(int i=jobs.size()-1;i>=0;i--){Job j=jobs.get(i);if(j.state.get()==State.QUEUED){run(j);return;}}}
    private void run(Job j){active=j;j.cancelled=false;j.skipped=false;j.result=null;j.automation=null;j.progress.set(-1);j.state.set(State.RUNNING);NotificationSounds.fire(NotificationSounds.Event.DOWNLOAD_START);j.detail.set("Подключение…");Callable<Path> action=j.action;j.worker=Thread.ofVirtual().unstarted(()->{long start=System.nanoTime();long[] last={0};CURRENT.set(j);REPORT.set(v->{long now=System.nanoTime();if(now-last[0]<120_000_000L&&v[0]!=v[1])return;last[0]=now;Platform.runLater(()->{if(j!=active||j.cancelled)return;double elapsed=Math.max(.1,(now-start)/1e9);j.progress.set(v[1]>0?Math.min(1,(double)v[0]/v[1]):-1);j.detail.set(format(v[0])+(v[1]>0?" / "+format(v[1]):"")+"    "+format((long)(v[0]/elapsed))+"/с");});});Path result=null;Exception error=null;try{if(j.cancelled)throw new InterruptedException();result=action.call();if(!j.cancelled&&result!=null&&j.root!=null&&!j.skipped&&j.automationEnabled)try{j.automation=new AutomationRules(j.root).run(result,false);}catch(Exception ignored){} }catch(Exception e){error=e;}finally{REPORT.remove();CURRENT.remove();j.stream=null;}Path p=result;Exception ex=error;Platform.runLater(()->finish(j,p,ex));});j.worker.start();}
    private void finish(Job j,Path p,Exception e){j.worker=null;j.result=p;if(e==null){j.state.set(State.DONE);NotificationSounds.fire(NotificationSounds.Event.DOWNLOAD_COMPLETE);j.progress.set(1);j.detail.set((j.skipped?"Пропущено: файл уже существует":p==null?"Завершено":"Сохранено: "+p.getFileName())+(j.automation!=null&&j.automation.completed()>0?"    Правил: "+j.automation.completed():""));if(j.automation!=null&&j.automation.completed()>0)NotificationSounds.fire(NotificationSounds.Event.AUTOMATION_COMPLETE);try{if(j.complete!=null)j.complete.accept(p);}catch(RuntimeException ignored){}j.action=null;j.complete=null;j.failed=null;j.retryable.set(false);}else if(j.cancelled||e instanceof InterruptedException){j.state.set(State.CANCELLED);NotificationSounds.fire(NotificationSounds.Event.OPERATION_CANCELLED);j.detail.set("Отменено");}else{j.state.set(State.FAILED);NotificationSounds.fire(NotificationSounds.Event.DOWNLOAD_ERROR);j.detail.set("Ошибка: "+java.util.Objects.toString(e.getMessage(),e.getClass().getSimpleName()));if(j.failed!=null)try{j.failed.accept(e);}catch(RuntimeException ignored){}}active=null;pump();}
    void cancel(Job j){if(j.state.get()==State.QUEUED){j.cancelled=true;j.state.set(State.CANCELLED);NotificationSounds.fire(NotificationSounds.Event.OPERATION_CANCELLED);j.detail.set("Отменено");}else if(j.state.get()==State.RUNNING&&j.interruptible){j.cancelled=true;j.state.set(State.CANCELLING);j.detail.set("Отмена…");j.worker.interrupt();Closeable stream=j.stream;if(stream!=null)Thread.ofVirtual().start(()->{try{stream.close();}catch(java.io.IOException ignored){}});}}
    void retry(Job j){if(j.retryable.get()&&j.action!=null&&(j.state.get()==State.FAILED||j.state.get()==State.CANCELLED)){j.state.set(State.QUEUED);j.progress.set(-1);j.detail.set("В очереди");pump();}}
    void forget(Job j){cancel(j);if(j.state.get()==State.CANCELLING){j.retryable.set(false);j.action=null;j.complete=null;j.failed=null;}if(j.state.get()==State.CANCELLED||j.state.get()==State.FAILED){j.action=null;j.complete=null;j.failed=null;j.retryable.set(false);}}
    boolean hasActive(){return active!=null||jobs.stream().anyMatch(j->j.state.get()==State.QUEUED);}
    void cancelAll(){for(Job j:java.util.List.copyOf(jobs))cancel(j);}
    static String format(long b){return b<1024?b+" Б":b<1048576?String.format(java.util.Locale.ROOT,"%.1f КиБ",b/1024d):String.format(java.util.Locale.ROOT,"%.1f МиБ",b/1048576d);}
    VBox view(ObjectProperty<Path> profile,Consumer<Path> reveal){Label heading=UiLanguage.localized(new Label(),"Загрузки");heading.getStyleClass().add("heading");Label sub=UiLanguage.localized(new Label(),"Загрузки и облачные передачи");sub.getStyleClass().add("muted");FilteredList<Job> filtered=new FilteredList<>(jobs,j->java.util.Objects.equals(j.root,profile.get()));profile.addListener((o,a,b)->filtered.setPredicate(j->java.util.Objects.equals(j.root,b)));ListView<Job> list=new ListView<>(filtered);list.setId("downloads-list");list.setPlaceholder(UiLanguage.localized(new Label(),"Нет загрузок"));list.setCellFactory(l->new ListCell<>(){
        final Label name=new Label(),detail=new Label();final ProgressBar bar=new ProgressBar();final Button stop=UiLanguage.localized(new Button(),"Отмена"),again=UiLanguage.localized(new Button(),"Повтор"),open=UiLanguage.localized(new Button(),"Показать");final VBox info=new VBox(5,name,detail,bar);final javafx.scene.Node icon=Icons.icon("download",24);final HBox row=new HBox(12,icon,info,stop,again,open);Job bound;
        {row.setAlignment(Pos.CENTER_LEFT);HBox.setHgrow(info,Priority.ALWAYS);bar.setMaxWidth(Double.MAX_VALUE);bar.setMinHeight(5);bar.setPrefHeight(5);bar.setMaxHeight(5);bar.getStyleClass().add("download-progress");name.getStyleClass().add("download-name");detail.setWrapText(true);for(Button b:java.util.List.of(stop,again,open))b.managedProperty().bind(b.visibleProperty());bar.managedProperty().bind(bar.visibleProperty());detail.getStyleClass().add("muted");stop.setOnAction(e->cancel(getItem()));again.setOnAction(e->retry(getItem()));open.setOnAction(e->{Job j=getItem();if(j!=null&&j.result!=null)reveal.accept(j.result);});}
        @Override protected void updateItem(Job j,boolean empty){super.updateItem(j,empty);if(bound!=null){detail.textProperty().unbind();bar.progressProperty().unbind();stop.disableProperty().unbind();again.disableProperty().unbind();open.disableProperty().unbind();stop.visibleProperty().unbind();again.visibleProperty().unbind();open.visibleProperty().unbind();bar.visibleProperty().unbind();}bound=j;if(empty||j==null){setGraphic(null);return;}name.setText(j.name+"    "+j.source);detail.textProperty().bind(j.detail);bar.progressProperty().bind(j.progress);stop.disableProperty().bind(j.state.isNotEqualTo(State.QUEUED).and(j.state.isNotEqualTo(State.RUNNING)).or(j.state.isEqualTo(State.RUNNING).and(new SimpleBooleanProperty(!j.interruptible))));again.disableProperty().bind(j.retryable.not().or(j.state.isNotEqualTo(State.FAILED).and(j.state.isNotEqualTo(State.CANCELLED))));open.disableProperty().bind(j.state.isNotEqualTo(State.DONE).or(javafx.beans.binding.Bindings.createBooleanBinding(()->j.result==null,j.state)));stop.visibleProperty().bind(stop.disableProperty().not());again.visibleProperty().bind(again.disableProperty().not());open.visibleProperty().bind(open.disableProperty().not());bar.visibleProperty().bind(j.state.isEqualTo(State.RUNNING).or(j.state.isEqualTo(State.CANCELLING)));setGraphic(row);}
    });list.setFixedCellSize(-1);list.setMinSize(0,0);Button clear=UiLanguage.localized(new Button(),"Очистить завершённые"),cancel=UiLanguage.localized(new Button(),"Отменить очередь");clear.setOnAction(e->jobs.removeIf(j->java.util.Objects.equals(j.root,profile.get())&&terminal(j.state.get())));cancel.setOnAction(e->{for(Job j:java.util.List.copyOf(filtered))cancel(j);});FlowPane actions=new FlowPane(8,8,clear,cancel);VBox v=new VBox(12,heading,sub,actions,list);v.getStyleClass().add("page");v.setMinSize(0,0);VBox.setVgrow(list,Priority.ALWAYS);return v;}
}
