package workspace;
import javafx.scene.control.*;
import java.util.*;
/** Shared semantic icon and menu construction. Keeps localization separate from action identity. */
final class UiComponents {
    private UiComponents(){}
    static MenuItem menu(String key,Runnable action){MenuItem m=UiLanguage.localized(new MenuItem(),key);m.setOnAction(e->action.run());decorate(m,key);return m;}
    static void decorate(MenuItem m,String key){String role=switch(key){
        case "Открыть","Рабочая папка"->"folder-open";case "Создать","Создать заметку","Добавить"->"plus";case "Создать папку"->"folder-plus";
        case "Закрепить","Открепить"->"pin";case "Переименовать","Изменить"->"pencil";case "Переместить"->"folder";case "Дублировать","Копировать"->"copy";
        case "Вырезать"->"scissors";case "Вставить"->"clipboard";case "Связи и вложения"->"paperclip";case "История версий"->"history";
        case "Экспортировать","Скачать","Скачать материалы","Скачать мои работы"->"download";case "Удалить","Удалить окончательно","Очистить корзину"->"trash-2";
        case "Восстановить","Отменить"->"undo-2";case "Повторить"->"redo-2";case "Выделить всё"->"check";case "Жирный"->"bold";case "Курсив"->"italic";
        case "Запланировать выполнение","Напомнить"->"calendar";default->null;};if(role!=null&&Arrays.stream(Icons.Pack.values()).allMatch(p->Icons.supports(p,"regular",role)))m.setGraphic(Icons.icon(role,16));}
    static Button tool(String role,String caption,Runnable run){Button b=new Button();b.setGraphic(Icons.icon(role,18));b.setTooltip(UiLanguage.tooltip(caption));b.setAccessibleText(UiLanguage.text(caption));b.setMinSize(34,34);b.setOnAction(e->run.run());b.getStyleClass().add("note-format-tool");b.getProperties().put("format-role",role);return b;}
}
