package workspace;

import javafx.geometry.Insets;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import java.util.*;

/** Retains existing live controls; search spans all sections, not only the active page. */
final class SettingsNavigation {
    private static final PseudoClass MATCH = PseudoClass.getPseudoClass("settings-match");
    private record Section(String title, VBox body, ToggleButton button) {}
    static Node create(VBox old,java.util.function.Supplier<Theme> theme,MotionEngine motion) {
        List<Node> nodes=new ArrayList<>(old.getChildren()); old.getChildren().clear();
        VBox page=new VBox(12); page.getStyleClass().add("page");page.setMinSize(0,0);
        if(nodes.size()>=2) page.getChildren().addAll(nodes.subList(0,2));
        TextField search=new TextField(); search.setId("settings-search"); UiLanguage.prompt(search,"Поиск по всем настройкам"); page.getChildren().add(search);
        VBox nav=new VBox(5); nav.getStyleClass().add("settings-navigation"); nav.setPrefWidth(245); nav.setMinWidth(0);
        VBox content=new VBox(12); content.setPadding(new Insets(10));content.setFillWidth(true);content.setMinWidth(0); ScrollPane view=new ScrollPane(content); view.setFitToWidth(true); view.setMinWidth(0);view.setPrefWidth(0);view.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        ScrollPane navScroll=new ScrollPane(nav); navScroll.setFitToWidth(true); navScroll.setPrefWidth(255);navScroll.setMinWidth(0);navScroll.setId("settings-navigation-scroll");navScroll.prefWidthProperty().bind(page.widthProperty().multiply(.27).map(x->Math.clamp(x.doubleValue(),150,265))); navScroll.minWidthProperty().bind(navScroll.prefWidthProperty());navScroll.maxWidthProperty().bind(navScroll.prefWidthProperty());navScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        HBox layout=new HBox(12,navScroll,view); HBox.setHgrow(view,Priority.ALWAYS); VBox.setVgrow(layout,Priority.ALWAYS); page.getChildren().add(layout);
        List<Section> sections=new ArrayList<>(); ToggleGroup group=new ToggleGroup();
        for(Node node:nodes.subList(Math.min(2,nodes.size()),nodes.size())) {
            if(node instanceof Label label&&node.getStyleClass().contains("section-title")) {
                ToggleButton b=new ToggleButton(); if(label.getText().equals(UiLanguage.text("Мой профиль")))b.setId("settings-profile");if(label.getText().equals(UiLanguage.text("Облачные хранилища")))b.setId("settings-cloud"); b.textProperty().bind(label.textProperty()); b.setMaxWidth(Double.MAX_VALUE);b.setWrapText(true);b.setGraphic(Icons.icon(categoryIcon(label.getText()),18));b.setGraphicTextGap(10); b.setToggleGroup(group); nav.getChildren().add(b);
                VBox body=new VBox(12,label);body.setMinWidth(0);body.setMaxWidth(1060);body.getStyleClass().add("settings-section");label.setWrapText(true); sections.add(new Section(label.getText(),body,b));
            } else if(!sections.isEmpty()) sections.getLast().body().getChildren().add(node);
        }
        Map<String,List<String>> groups=new LinkedHashMap<>();
        groups.put("Аккаунт",List.of("Мой профиль","Облачные хранилища"));
        groups.put("Приложение",List.of("Основные","Темы и оформление","Рабочая среда","Анимации","Звук"));
        groups.put("Учёба и файлы",List.of("Учебный процесс","Уведомления","Файлы и директории","Резервирование","Автоматизация"));
        groups.put("Система",List.of("Производительность","Дополнительные приложения","О программе"));
        List<String> order=groups.values().stream().flatMap(List::stream).map(UiLanguage::text).toList();
        sections.sort(Comparator.comparingInt(s->{int i=order.indexOf(s.title());return i<0?order.size():i;}));
        nav.getChildren().clear();
        for(var entry:groups.entrySet()){
            Label caption=UiLanguage.localized(new Label(),entry.getKey());caption.getStyleClass().addAll("muted","settings-nav-group");nav.getChildren().add(caption);
            for(String title:entry.getValue())sections.stream().filter(s->s.title().equals(UiLanguage.text(title))).findFirst().ifPresent(s->nav.getChildren().add(s.button()));
        }
        for(var s:sections)if(!nav.getChildren().contains(s.button()))nav.getChildren().add(s.button());
        // Keep controls live; group each section's controls in a readable, width-limited surface.
        for(var s:sections){
            var children=new ArrayList<>(s.body().getChildren());
            if(children.size()>1){VBox card=new VBox(12);card.getStyleClass().add("settings-card");card.setMinWidth(0);s.body().getChildren().setAll(children.getFirst());card.getChildren().setAll(children.subList(1,children.size()));s.body().getChildren().add(card);fitControls(card,content);}
        }
        // A narrow window keeps the full content width. The same section toggles remain live.
        ComboBox<String> sectionSelect=new ComboBox<>();sectionSelect.setId("settings-section-selector");
        sectionSelect.setMaxWidth(Double.MAX_VALUE);sectionSelect.setMinWidth(0);sectionSelect.getItems().setAll(sections.stream().map(Section::title).toList());
        MorphComboSkin.install(sectionSelect,theme,motion);page.getChildren().add(3,sectionSelect);
        sectionSelect.setOnAction(e->{for(var section:sections)if(Objects.equals(section.title(),sectionSelect.getValue())&&!section.button().isSelected()){section.button().fire();break;}});
        group.selectedToggleProperty().addListener((o,a,b)->{for(var section:sections)if(section.button()==b){sectionSelect.setValue(section.title());break;}});
        Runnable adapt=()->{boolean narrow=page.getWidth()>0&&page.getWidth()<710;navScroll.setManaged(!narrow);navScroll.setVisible(!narrow);sectionSelect.setManaged(narrow);sectionSelect.setVisible(narrow);};
        page.widthProperty().addListener((o,a,b)->adapt.run());adapt.run();
        // Reuse the live controls. Search never rebuilds settings or changes their values.
        List<Node> highlighted=new ArrayList<>();
        Node[] firstMatch={null}; Section[] firstSection={null};
        java.util.function.BiConsumer<Section,Node> jump=(section,target)->{section.button().fire();if(target!=null){target.pseudoClassStateChanged(MATCH,true);highlighted.add(target);Platform.runLater(()->reveal(view,content,target));}};
        Runnable refresh=()->{
            for(Node n:highlighted)n.pseudoClassStateChanged(MATCH,false);
            highlighted.clear();firstMatch[0]=null;firstSection[0]=null;content.getChildren().clear();
            String q=search.getText().strip().toLowerCase(Locale.ROOT);
            if(q.isEmpty()){
                for(var s:sections)if(s.button().isSelected()){content.getChildren().add(s.body());break;}
            }else{
                VBox jumps=new VBox(6);jumps.getStyleClass().add("settings-search-results");
                for(var s:sections){
                    List<Node> matches=new ArrayList<>();collectMatches(s.body(),q,matches);
                    if(!matches.isEmpty()||(text(s.body())+keywords(s.title())).toLowerCase(Locale.ROOT).contains(q)){
                        content.getChildren().add(s.body());
                        if(firstSection[0]==null)firstSection[0]=s;
                        if(matches.isEmpty()){Button result=new Button(s.title());result.setMaxWidth(Double.MAX_VALUE);result.getStyleClass().add("settings-result");result.setOnAction(e->jump.accept(s,null));jumps.getChildren().add(result);}
                        else for(Node target:matches.stream().limit(12).toList()){Button result=new Button(ownText(target)+"  ·  "+s.title());result.setWrapText(true);result.setMaxWidth(Double.MAX_VALUE);result.getStyleClass().add("settings-result");result.setOnAction(e->jump.accept(s,target));jumps.getChildren().add(result);}
                        for(Node n:matches){n.pseudoClassStateChanged(MATCH,true);highlighted.add(n);}
                        if(firstMatch[0]==null&&!matches.isEmpty()){firstMatch[0]=matches.getFirst();firstSection[0]=s;}
                    }
                }
                if(content.getChildren().isEmpty())content.getChildren().add(UiLanguage.localized(new Label(),"Совпадений нет"));else content.getChildren().add(0,jumps);
            }
            view.setVvalue(0);

        };
        var prefs=java.util.prefs.Preferences.userNodeForPackage(FxWorkspace.class);for(var s:sections)s.button().setOnAction(e->{search.clear();s.button().setSelected(true);prefs.put("settings.section",s.title());refresh.run();Platform.runLater(()->{if(navScroll.isVisible()&&s.button().getScene()!=null)reveal(navScroll,nav,s.button());});});
        search.textProperty().addListener((o,a,b)->refresh.run());search.setOnKeyPressed(e->{if(e.getCode()==javafx.scene.input.KeyCode.ESCAPE){search.clear();e.consume();}else if(e.getCode()==javafx.scene.input.KeyCode.ENTER&&firstSection[0]!=null){jump.accept(firstSection[0],firstMatch[0]);e.consume();}}); if(!sections.isEmpty())sections.stream().filter(s->s.title().equals(prefs.get("settings.section",UiLanguage.text("Мой профиль")))).findFirst().orElse(sections.getFirst()).button().setSelected(true);refresh.run();return page;
    }
    private static void fitControls(Node node,VBox content){
        if(node instanceof Label l)l.setWrapText(true);
        if(node instanceof Pane p){
            p.setMinWidth(0);
            if(p instanceof FlowPane f){
                for(Node child:f.getChildren())if(child instanceof Button b){b.setWrapText(true);b.setMinWidth(0);if(!b.maxWidthProperty().isBound()&&b.getMaxWidth()==Region.USE_COMPUTED_SIZE)b.maxWidthProperty().bind(content.widthProperty().subtract(100).map(w->Math.max(120,w.doubleValue())));}
            }
            for(Node child:p.getChildren())fitControls(child,content);
        }
    }
    private static void collectMatches(Node n,String q,List<Node> result){
        if(!n.isVisible())return;
        if(n instanceof Control){
            if(!(n.getStyleClass().contains("section-title")&&n.getParent()!=null&&n.getParent().getStyleClass().contains("settings-section"))&&searchableText(n).toLowerCase(Locale.ROOT).contains(q))result.add(n);
            return; // Do not match generated skin labels or virtualized cells.
        }
        if(n instanceof Parent p)for(Node child:p.getChildrenUnmodifiable())collectMatches(child,q,result);
    }
    private static String ownText(Node n){
        if(n.getAccessibleText()!=null&&!n.getAccessibleText().isBlank())return n.getAccessibleText();
        if(n instanceof Labeled l)return Objects.toString(l.getText(),"");
        if(n instanceof TextInputControl t)return Objects.toString(t.getPromptText(),"");
        if(n instanceof ComboBox<?> c)return Objects.toString(c.getValue(),"");
        return "";
    }
    private static String searchableText(Node n){
        String text=ownText(n);
        if(n instanceof ComboBox<?> c)text+=" "+Objects.toString(c.getPromptText(),"")+" "+c.getItems().stream().limit(120).map(Objects::toString).collect(java.util.stream.Collectors.joining(" "));
        if(n instanceof Control c&&c.getTooltip()!=null)text+=" "+c.getTooltip().getText();
        return text;
    }
    private static void reveal(ScrollPane view,VBox content,Node target){
        if(target.getScene()==null||content.getScene()!=target.getScene())return;
        content.applyCss();content.layout();
        Bounds b=content.sceneToLocal(target.localToScene(target.getBoundsInLocal()));
        double travel=content.getLayoutBounds().getHeight()-view.getViewportBounds().getHeight();
        if(travel>0)view.setVvalue(Math.clamp((b.getMinY()-16)/travel,0,1));
    }
    private static String categoryIcon(String title){String[] names={"Мой профиль","Облачные хранилища","Основные","О программе","Темы и оформление","Анимации","Звук","Рабочая среда","Автоматизация","Резервирование","Учебный процесс","Уведомления","Файлы и директории","Производительность"};String[] roles={"circle-user","cloud","settings","info","palette","activity","volume-2","monitor","zap","archive","graduation-cap","bell","folder","gauge"};for(int i=0;i<names.length;i++)if(title.equals(UiLanguage.text(names[i]))){String role=roles[i];return Arrays.stream(Icons.Pack.values()).allMatch(pack->Icons.supports(pack,"regular",role))?role:"settings";}return "settings";}
    private static String keywords(String title){if(title.equals(UiLanguage.text("Звук")))return " громкость ползунок отключить компиляция ошибка уведомление запуск завершение synthpop ambient classic wav звуковой набор";if(title.equals(UiLanguage.text("Темы и оформление")))return " фотография фото обои фон размытие насыщенность затемнение прозрачность масштаб палитра цвет скругление логотип шрифт";if(title.equals(UiLanguage.text("Автоматизация и резервирование")))return " копия бэкап восстановление профиль шаблон";if(title.equals(UiLanguage.text("Хранение файлов")))return " каталог папка путь диск размер кэш очистка";return "";}
    private static String text(Node n){StringBuilder b=new StringBuilder();if(n instanceof Labeled l)b.append(l.getText()).append(' ');if(n instanceof TextInputControl t)b.append(t.getPromptText()).append(' ');if(n instanceof ComboBox<?> c)b.append(c.getValue()).append(' ');if(n instanceof Parent p)for(Node child:p.getChildrenUnmodifiable())b.append(text(child)).append(' ');return b.toString();}
}
