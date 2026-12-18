package workspace;

import java.util.*;
import java.util.prefs.Preferences;
import javafx.beans.property.StringProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import java.util.function.Function;
import javafx.scene.control.*;
import javafx.stage.Stage;

/** Translations are display resources, never IDs or serialized domain values. */
enum UiLanguage {
    MODERN("Русский",Locale.ROOT), HISTORICAL("Русскій (до 1918 года)",Locale.of("ru","","OLD")), SOVIET("Русский — технический (СССР)",Locale.of("ru","","TECH"));
    private static final Preferences PREFS=Preferences.userNodeForPackage(UiLanguage.class);
    private static UiLanguage active=read();
    private static final ReadOnlyObjectWrapper<UiLanguage> LANGUAGE=new ReadOnlyObjectWrapper<>(active);
    // Weak keys: closed dialogs, rebuilt cells and discarded pages are not retained.
    private static final Map<StringProperty,String> DISPLAY=new WeakHashMap<>();
    private final String label; private final ResourceBundle words;
    UiLanguage(String label,Locale locale){this.label=label;this.words=ResourceBundle.getBundle("workspace.i18n.ui",locale,ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES));}
    private static UiLanguage read(){try{return valueOf(PREFS.get("ui.language","MODERN"));}catch(IllegalArgumentException ex){return MODERN;}}
    static UiLanguage current(){return active;}
    static ReadOnlyObjectProperty<UiLanguage> languageProperty(){return LANGUAGE.getReadOnlyProperty();}
    static void select(UiLanguage value){Objects.requireNonNull(value);UiLanguage previous=active;PREFS.put("ui.language",value.name());active=value;if(previous==value)return;
        // Refresh only registered, unchanged interface strings, never arbitrary user text.
        for(var entry:new ArrayList<>(DISPLAY.entrySet())){var property=entry.getKey();if(property==null||property.isBound())continue;String key=entry.getValue();if(Objects.equals(property.get(),previous.translate(key)))property.set(value.translate(key));else DISPLAY.remove(property);}
        LANGUAGE.set(value);
    }
    static String text(String key){return active.translate(key);}
    private static void track(StringProperty property,String key){property.set(text(key));DISPLAY.put(property,key);}
    static void display(Labeled control,String key){track(control.textProperty(),key);}
    static Tooltip tooltip(String key){Tooltip t=new Tooltip();track(t.textProperty(),key);return t;}
    static Tab tab(String key,javafx.scene.Node content){Tab t=new Tab("",content);track(t.textProperty(),key);return t;}
    static <T> void choices(ComboBox<T> combo,Function<T,String> displayKey){combo.setCellFactory(l->choiceCell(displayKey));combo.setButtonCell(choiceCell(displayKey));}
    private static <T> ListCell<T> choiceCell(Function<T,String> displayKey){return new ListCell<>(){protected void updateItem(T value,boolean empty){super.updateItem(value,empty);DISPLAY.remove(textProperty());if(empty||value==null)setText(null);else{String key=displayKey.apply(value);if(key==null)setText(value.toString());else track(textProperty(),key);}}};}
    static <T extends Labeled>T localized(T control,String key){track(control.textProperty(),key);return control;}
    static <T extends MenuItem>T localized(T control,String key){track(control.textProperty(),key);return control;}
    static <T extends TableColumnBase<?,?>>T localized(T control,String key){track(control.textProperty(),key);return control;}
    static <T extends TextInputControl>T prompt(T control,String key){track(control.promptTextProperty(),key);return control;}
    static void prompt(ComboBoxBase<?> control,String key){track(control.promptTextProperty(),key);}
    static void title(Dialog<?> control,String key){track(control.titleProperty(),key);}
    static void title(Stage control,String key){track(control.titleProperty(),key);}
    static void title(javafx.stage.FileChooser control,String key){control.setTitle(text(key));}
    static void title(javafx.stage.DirectoryChooser control,String key){control.setTitle(text(key));}
    String translate(String key){return key==null?null:words.containsKey(key)?words.getString(key):key;}
    @Override public String toString(){return label;}
}
