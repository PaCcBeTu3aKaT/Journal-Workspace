package workspace;

import java.util.*;
import java.util.regex.*;
import ru.javajournal.core.model.Homework;

/** Shared, non-destructive naming suggestions for folders, files and submission archives. */
final class AssignmentNames {
    enum Template {
        TITLE("Название задания"), SHORT("Краткое название"), SUBJECT("Предмет и задание"), STUDENT("Имя, предмет и задание"), LATIN("Латиница");
        final String label; Template(String label){this.label=label;} public String toString(){return label;}
    }
    private static final Pattern NUMBER=Pattern.compile("(?iu)(?:урок|задание|дз|hw|homework|lesson|lab|лабораторная)\\s*[-_№#.: ]*([0-9]+)");
    static String name(Homework h, Template t, String person, String extension){
        Matcher m=NUMBER.matcher(h.title());String number=m.find()?m.group(1):"";
        String shortName=number.isBlank()?h.title():(h.type()==1?"ЛР ":"ДЗ ")+number;
        String base=switch(t){case TITLE->h.title();case SHORT->shortName;case SUBJECT->h.subject()+" - "+h.title();case STUDENT->(person==null||person.isBlank()?"":person+" - ")+h.subject()+" - "+h.title();case LATIN->latin(h.subject())+"_"+(h.type()==1?"lab":"hw")+"_"+(number.isBlank()?latin(h.title()):number);};
        String ext=Objects.toString(extension,"");if(!ext.isEmpty()&&!ext.matches("\\.[\\p{L}\\p{N}._-]{1,24}"))throw new IllegalArgumentException("Недопустимое расширение");
        String clean=WorkspaceRules.safeName(base);return clean.substring(0,Math.min(clean.length(),120))+ext;
    }
    private static String latin(String value){String[] map={"a","b","v","g","d","e","yo","zh","z","i","y","k","l","m","n","o","p","r","s","t","u","f","kh","ts","ch","sh","shch","","y","","e","yu","ya"};String alphabet="абвгдеёжзийклмнопрстуфхцчшщъыьэюя";StringBuilder b=new StringBuilder();for(char c:value.toLowerCase(Locale.ROOT).toCharArray()){int i=alphabet.indexOf(c);b.append(i>=0?map[i]:String.valueOf(c));}String out=b.toString().replaceAll("[^a-z0-9]+","_").replaceAll("^_+|_+$","");return out.isBlank()?"work":out;}
}
