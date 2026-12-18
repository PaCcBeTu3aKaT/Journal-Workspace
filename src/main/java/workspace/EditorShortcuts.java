package workspace;

import javafx.scene.input.*;
import java.util.*;
import java.util.prefs.Preferences;

/** Stable command IDs, validated before a set of bindings is persisted. */
final class EditorShortcuts {
    enum Command {
        SAVE("Сохранить","Ctrl+S"), FIND("Найти / заменить","Ctrl+F"), NEXT("Найти далее","F3"), RUN("Запустить","F5"), STOP("Остановить","Shift+F5"), UNDO("Отменить","Ctrl+Z"), REDO("Повторить","Ctrl+Y"), PROJECT_FIND("Поиск в проекте","Ctrl+Shift+F"), PROJECT_REPLACE("Замена в проекте","Ctrl+Shift+H"), TERMINAL("Новый терминал","Ctrl+Shift+T"), OUTPUT("Панель вывода","Ctrl+J"), PROBLEMS("Проблемы","Ctrl+Shift+M"), BUILD("Сборка проекта","Ctrl+F9"), COMPLETE("Автодополнение","Ctrl+Space"), FOLD("Свернуть / развернуть блок","Ctrl+Minus"), EXPAND("Развернуть все блоки","Ctrl+Shift+Equals"), CLOSE("Закрыть вкладку","Ctrl+W"), NEXT_TAB("Следующая вкладка","Ctrl+Tab"), PREV_TAB("Предыдущая вкладка","Ctrl+Shift+Tab"), WRAP("Перенос строк","Alt+Z"), EXTERNAL("Внешний редактор","Ctrl+Shift+E"), SETTINGS("Горячие клавиши и шрифт","Ctrl+Alt+K");
        final String label,def;Command(String label,String def){this.label=label;this.def=def;}String key(){return "editor.key."+name().toLowerCase(Locale.ROOT);}
    }
    private final Preferences prefs;private final EnumMap<Command,KeyCombination> active=new EnumMap<>(Command.class);
    EditorShortcuts(Preferences prefs){this.prefs=prefs;Map<Command,String> values=new EnumMap<>(Command.class);for(Command c:Command.values())values.put(c,prefs.get(c.key(),c.def));try{active.putAll(validate(values));}catch(IllegalArgumentException ex){active.putAll(validate(defaults()));}}
    static Map<Command,String> defaults(){Map<Command,String> r=new EnumMap<>(Command.class);for(Command c:Command.values())r.put(c,c.def);return r;}
    String value(Command c){return active.get(c).getName();}
    Command match(KeyEvent e){for(var x:active.entrySet())if(x.getValue().match(e))return x.getKey();return null;}
    void save(Map<Command,String> values){var checked=validate(values);for(var e:checked.entrySet())prefs.put(e.getKey().key(),e.getValue().getName());active.clear();active.putAll(checked);}
    static EnumMap<Command,KeyCombination> validate(Map<Command,String> values){EnumMap<Command,KeyCombination> result=new EnumMap<>(Command.class);Set<String> seen=new HashSet<>();Set<String> reserved=Set.of("Ctrl+A","Ctrl+C","Ctrl+V","Ctrl+X","Ctrl+Insert","Shift+Insert","Shift+Delete");for(Command c:Command.values()){String s=values.getOrDefault(c,c.def);KeyCombination k;try{k=KeyCombination.valueOf(s.strip());}catch(RuntimeException e){throw new IllegalArgumentException(UiLanguage.text("Некорректное сочетание")+": "+s);}
        if(!(k instanceof KeyCodeCombination code)||k.getShift()==KeyCombination.ModifierValue.ANY||k.getControl()==KeyCombination.ModifierValue.ANY||k.getAlt()==KeyCombination.ModifierValue.ANY||k.getMeta()==KeyCombination.ModifierValue.ANY||k.getShortcut()==KeyCombination.ModifierValue.ANY)throw new IllegalArgumentException(UiLanguage.text("Некорректное сочетание")+": "+s);
        if(k.getControl()!=KeyCombination.ModifierValue.DOWN&&k.getAlt()!=KeyCombination.ModifierValue.DOWN&&k.getMeta()!=KeyCombination.ModifierValue.DOWN&&k.getShortcut()!=KeyCombination.ModifierValue.DOWN&&!code.getCode().isFunctionKey())throw new IllegalArgumentException(UiLanguage.text("Укажите модификатор или функциональную клавишу")+": "+s);
        String normalized=k.getName().replace("Shortcut+",System.getProperty("os.name","").startsWith("Mac")?"Meta+":"Ctrl+");if(reserved.contains(normalized)||!seen.add(normalized))throw new IllegalArgumentException(UiLanguage.text("Сочетание уже используется")+": "+s);result.put(c,k);}return result;}
}
