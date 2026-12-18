package workspace;

import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.*;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;

/** A paged cloud directory window. No network request is performed on the FX thread. */
final class CloudExplorer extends VBox implements AutoCloseable {
    private final FileProvider provider;
    private final Window owner;
    private final BooleanSupplier active;
    private final Consumer<Throwable> errors;
    private final Supplier<List<FileProvider>> otherDrives;
    private final ListView<FileProvider.Entry> entries=new ListView<>();
    private final Label status=new Label(),address=new Label();
    private final Button more=new Button("Ещё"),up=new Button("Назад"),refresh=new Button("Обновить");
    private final Deque<String> parents=new ArrayDeque<>(),names=new ArrayDeque<>();
    private final List<FileProvider.Entry> loaded=new ArrayList<>();
    private final Set<String> seenCursors=new HashSet<>();
    private final TextField search=new TextField();
    private String parent,next="";
    private boolean trash,closed,listingReady;
    private Thread task;
    private FileProvider.Entry clipboard;
    private boolean cut;
    @FunctionalInterface private interface Request<T>{T run()throws Exception;}
    CloudExplorer(FileProvider provider,Window owner,BooleanSupplier active,Consumer<Throwable> errors){
        this(provider,owner,active,errors,List::of);
    }
    CloudExplorer(FileProvider provider,Window owner,BooleanSupplier active,Consumer<Throwable> errors,Supplier<List<FileProvider>> otherDrives){
        super(9);this.otherDrives=otherDrives;this.provider=provider;this.owner=owner;this.active=active;this.errors=errors;parent=provider.rootId();
        setPadding(new javafx.geometry.Insets(0));entries.getStyleClass().add("file-list");search.setPromptText("Поиск среди загруженных объектов");search.textProperty().addListener((o,a,b)->render());
        entries.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);entries.setCellFactory(v->new ListCell<>(){protected void updateItem(FileProvider.Entry e,boolean empty){super.updateItem(e,empty);setText(empty||e==null?null:e.name());setGraphic(empty||e==null?null:Icons.icon(e.folder()?"folder":"file-text"));}});
        entries.setPlaceholder(new Label("Нет объектов"));entries.setOnMouseClicked(e->{if(e.getClickCount()==2)open();});
        VBox.setVgrow(entries,Priority.ALWAYS);up.setOnAction(e->{if(trash){trash=false;parent=provider.rootId();parents.clear();names.clear();load(false);}else if(!parents.isEmpty()){parent=parents.pop();names.pop();load(false);}});refresh.setOnAction(e->load(false));more.setOnAction(e->load(true));
        Button bin=button("Корзина",()->{trash=true;load(false);});Button create=button("Создать папку",()->{if(trash||!listingReady)return;name("Новая папка","Новая папка").ifPresent(n->mutate(()->provider.mkdir(parent,n)));});
        Button upload=button("Выгрузить",this::upload),download=button("Скачать",this::download);
        up.setGraphic(Icons.icon("arrow-left",16));refresh.setGraphic(Icons.icon("refresh-cw",16));bin.setGraphic(Icons.icon("trash-2",16));
        upload.setGraphic(Icons.icon("upload",16));download.setGraphic(Icons.icon("download",16));create.setGraphic(Icons.icon("folder-plus",16));
        var sort=new ToggleButton("По убыванию");sort.setOnAction(e->{descending=sort.isSelected();render();});
        var tools=new FlowPane(6,6,up,refresh,bin,address);
        var actions=new FlowPane(6,6,create,upload,download,sort,search);
        var layer=OrbitaFiles.selectionLayer(entries);VBox.setVgrow(layer,Priority.ALWAYS);
        getChildren().addAll(tools,actions,layer,new HBox(8,status,more));
        entries.setOnContextMenuRequested(e->actionsMenu().show(entries,e.getScreenX(),e.getScreenY()));
        entries.setOnKeyPressed(e->{
            if(e.getCode()==javafx.scene.input.KeyCode.ENTER){open();e.consume();}
        });
        var tiles=new ItemTiles<FileProvider.Entry>(entries.getItems(),entries.getSelectionModel(),164,106,entry->{
            Label caption=new Label(entry.name(),Icons.icon(entry.folder()?"folder":"file",28));
            caption.setContentDisplay(ContentDisplay.TOP);
            caption.setAlignment(javafx.geometry.Pos.CENTER);
            caption.setWrapText(true);caption.setMaxSize(Double.MAX_VALUE,96);
            caption.setTooltip(new Tooltip(entry.name()));return caption;
        },entry->actionsMenu(),entry->open(),null);
        tiles.active(false);VBox.setVgrow(tiles,Priority.ALWAYS);getChildren().add(3,tiles);
        ToggleButton grid=new ToggleButton("Плитки",Icons.icon("layout-grid",16));
        grid.setId("cloud-tiles");
        grid.setOnAction(e->{boolean show=grid.isSelected();layer.setVisible(!show);layer.setManaged(!show);tiles.active(show);});
        actions.getChildren().add(grid);
        load(false);
    }
    boolean inProgress(){return task!=null;}
    void focusSearch(){search.requestFocus();search.selectAll();}
    private ContextMenu actionsMenu(){ContextMenu menu=new AnimatedContextMenu();if(trash)menu.getItems().add(item("Восстановить",()->selectedOperation(provider::restore)));else menu.getItems().addAll(item("Открыть",this::open),item("Скачать",this::download),item("Переименовать",this::rename),item("Копировать",()->copy(false)),item("Копировать на другой диск…",this::copyOtherDrive),item("Вырезать",()->copy(true)),item("Вставить",this::paste),item("В корзину",()->{if(confirm("Переместить выбранные файлы в облачную корзину?"))selectedOperation(provider::trash);}));return menu;}
    private Button button(String text,Runnable run){Button b=new Button(text);b.setOnAction(e->run.run());return b;}
    private MenuItem item(String text,Runnable run){MenuItem m=new MenuItem(text);m.setOnAction(e->run.run());return m;}
    private boolean usable(){return !closed&&active.getAsBoolean();}
    private boolean available(){return usable()&&task==null;}
    private <T> void request(Request<T> operation,Consumer<T> success){if(!available())return;status.setText("Выполняется…");setDisable(true);task=Thread.ofVirtual().start(()->{try{T result=operation.run();Platform.runLater(()->{task=null;setDisable(false);if(usable())success.accept(result);});}catch(Exception ex){Platform.runLater(()->{task=null;setDisable(false);if(usable()){status.setText("Операция не завершена");errors.accept(ex);}});}});}
    private void load(boolean append){
        if(!available())return;
        if(!append){listingReady=false;loaded.clear();seenCursors.clear();next="";render();more.setDisable(true);}
        up.setDisable(!trash&&parents.isEmpty());
        address.setText(provider.label()+" / "+(trash?"Корзина":String.join(" / ",names.reversed())));
        String id=parent,cursor=append?next:"";boolean inTrash=trash;
        Set<String> ids=new HashSet<>();for(var item:loaded)ids.add(item.id());
        Set<String> cursors=Set.copyOf(seenCursors);
        request(()->{
            var p=provider.list(id,cursor,inTrash);
            validatePage(p,ids,cursors,cursor);
            return p;
        },p->{
            if(!cursor.isBlank())seenCursors.add(cursor);
            loaded.addAll(p.entries());next=Objects.toString(p.next(),"");listingReady=true;
            render();status.setText("Загружено: "+loaded.size());more.setDisable(next.isBlank());
        });
    }
    static void validatePage(FileProvider.Page p,Set<String> loadedIds,Set<String> previousCursors,String cursor)throws IOException{
        var ids=new HashSet<>(loadedIds);
        for(var e:p.entries())if(e.id()==null||e.id().isBlank()||!ids.add(e.id()))throw new IOException("Повтор объекта облачного диска");
        String next=Objects.toString(p.next(),"");
        if(!next.isBlank()&&(next.equals(cursor)||previousCursors.contains(next)||previousCursors.size()>=999))throw new IOException("Некорректная пагинация облачного диска");
    }
    private boolean descending;
    private void render(){String q=search.getText().strip().toLowerCase(Locale.ROOT);entries.getItems().setAll(loaded.stream().filter(e->e.name().toLowerCase(Locale.ROOT).contains(q)).sorted(Comparator.comparing(FileProvider.Entry::folder).reversed().thenComparing(FileProvider.Entry::name,descending?String.CASE_INSENSITIVE_ORDER.reversed():String.CASE_INSENSITIVE_ORDER)).toList());}
    private void open(){var e=entries.getSelectionModel().getSelectedItem();if(!available()||trash||e==null)return;if(e.protectedEntry()){status.setText("Системная папка защищена");return;}if(e.folder()){parents.push(parent);names.push(e.name());parent=e.id();load(false);}else preview(e);}
    private Optional<String> name(String header,String value){TextInputDialog d=new TextInputDialog(value);if(theme!=null)theme.accept(d);else d.initOwner(owner);d.setTitle(provider.label());d.setHeaderText(header);return d.showAndWait().map(String::strip).filter(s->!s.isBlank());}
    private boolean confirm(String text){Alert d=new Alert(Alert.AlertType.CONFIRMATION,text,ButtonType.OK,ButtonType.CANCEL);if(theme!=null)theme.accept(d);else d.initOwner(owner);return d.showAndWait().orElse(ButtonType.CANCEL)==ButtonType.OK;}
    private void mutate(Request<?> request){request(request,x->load(false));}
    private void rename(){var e=entries.getSelectionModel().getSelectedItem();if(!available()||e==null||e.protectedEntry())return;name("Новое имя",e.name()).ifPresent(n->mutate(()->{provider.rename(e,n);return null;}));}
    @FunctionalInterface private interface Operation{void run(FileProvider.Entry e)throws IOException;}
    private void selectedOperation(Operation operation){var selected=List.copyOf(entries.getSelectionModel().getSelectedItems());if(selected.isEmpty()||selected.stream().anyMatch(FileProvider.Entry::protectedEntry))return;mutate(()->{for(var e:selected)operation.run(e);return null;});}
    private Consumer<Dialog<?>> theme;
    private Path localRoot;
    private Consumer<Path> viewer;
    private final List<Path> temporaryFiles=new ArrayList<>();
    void configure(Consumer<Dialog<?>> theme,Path localRoot,Consumer<Path> viewer){
        this.theme=theme;this.localRoot=localRoot;this.viewer=viewer;
    }
    private void preview(FileProvider.Entry entry){
        if(viewer==null){download();return;}
        if(entry.size()>80L*1024*1024){status.setText("Для большого файла выберите «Скачать»");return;}
        request(()->{
            String name=CloudDrive.exportName(entry);CloudDrive.validateName(name);
            Path dir=Files.createTempDirectory("orbita-view-");
            synchronized(temporaryFiles){if(closed){PreviewProcess.removeTree(dir);throw new IOException("Вкладка закрыта");}temporaryFiles.add(dir);}
            Path file=dir.resolve(name).normalize();
            if(!dir.equals(file.getParent()))throw new IOException("Недопустимое имя файла");
            provider.download(entry,file);
            return file;
        },file->{status.setText("Просмотр · "+entry.name());viewer.accept(file);});
    }
    private void upload(){if(!available()||trash||!listingReady)return;FileChooser chooser=new FileChooser();var files=theme==null?chooser.showOpenMultipleDialog(owner):OrbitaFiles.choose(localRoot,localRoot,theme).stream().map(Path::toFile).toList();if(files==null||files.isEmpty())return;String id=parent;mutate(()->{for(var f:files)provider.upload(f.toPath(),id,f.getName());return null;});}
    private void download(){if(!available()||trash)return;var selected=List.copyOf(entries.getSelectionModel().getSelectedItems());if(selected.isEmpty()||selected.stream().anyMatch(e->e.folder()||e.protectedEntry()))return;DirectoryChooser chooser=new DirectoryChooser();var dir=theme==null?chooser.showDialog(owner):OrbitaFiles.request(OrbitaFiles.Mode.DIRECTORY,localRoot,localRoot,theme,"Куда скачать файлы","",List.of(),List.of(),null).stream().findFirst().map(Path::toFile).orElse(null);if(dir==null)return;request(()->{Path root=dir.toPath().toAbsolutePath().normalize();for(var e:selected){String name=CloudDrive.exportName(e);CloudDrive.validateName(name);Path dest=root.resolve(name).normalize();if(!root.equals(dest.getParent()))throw new IOException("Недопустимый путь");provider.download(e,dest);}return null;},x->status.setText("Файлы скачаны"));}
    private record Target(FileProvider provider){public String toString(){return provider.label();}}
    private void copyOtherDrive(){
        if(!available()||trash||!listingReady)return;
        var selected=List.copyOf(entries.getSelectionModel().getSelectedItems());
        if(selected.size()!=1||selected.getFirst().folder()||selected.getFirst().protectedEntry()){
            status.setText("Выберите один обычный файл");return;
        }
        var targets=otherDrives.get().stream().filter(p->p!=provider).map(Target::new).toList();
        if(targets.isEmpty()){status.setText("Подключите другой диск в настройках");return;}
        ChoiceDialog<Target> dialog=new ChoiceDialog<>(targets.getFirst(),targets);
        if(theme!=null)theme.accept(dialog);else dialog.initOwner(owner);dialog.setTitle("Копирование между дисками");dialog.setHeaderText("Выберите диск (корневая папка)");
        dialog.showAndWait().ifPresent(target->{
            if(!confirm("Скопировать файл «"+selected.getFirst().name()+"» в корень "+target.provider().label()+"? Исходный файл останется на своём диске."))return;
            request(()->{CloudTransfer.copy(provider,selected.getFirst(),target.provider(),target.provider().rootId());return null;},
                ignored->status.setText("Копия проверена. Исходный файл сохранён"));
        });
    }
    private void copy(boolean move){var e=entries.getSelectionModel().getSelectedItem();if(e==null||e.protectedEntry()||trash)return;clipboard=e;cut=move;status.setText(move?"Объект выбран для перемещения":"Объект скопирован");}
    private void paste(){if(!available()||trash||!listingReady||clipboard==null)return;var entry=clipboard;boolean move=cut;String id=parent;request(()->{if(move)provider.move(entry,id,entry.name());else provider.copy(entry,id,entry.name());return null;},ignored->{if(move)clipboard=null;load(false);});}
    @Override public void close(){closed=true;Thread current=task;if(current!=null)current.interrupt();
        Thread.ofVirtual().start(()->{
            if(current!=null)try{current.join();}catch(InterruptedException ex){Thread.currentThread().interrupt();}
            synchronized(temporaryFiles){for(Path path:temporaryFiles)try{PreviewProcess.removeTree(path);}catch(Exception ignored){}}
        });}
}
