package workspace;

import java.util.regex.*;
import javafx.scene.paint.Color;
import jfx.incubator.scene.control.richtext.*;
import jfx.incubator.scene.control.richtext.model.*;

/** Lightweight lexical highlighting, not a language parser. */
final class EditorSyntax implements SyntaxDecorator {
    private final java.util.Set<Integer> errorLines;private final Pattern pattern; private final boolean highlight;
    private final StyleAttributeMap normal, keyword, number, string, comment;
    EditorSyntax(String extension, Theme theme){this(extension,theme,java.util.List.of());}
    EditorSyntax(String extension,Theme theme,java.util.List<LanguageServer.Diagnostic> diagnostics){errorLines=diagnostics.stream().filter(d->d.severity()==1).map(LanguageServer.Diagnostic::line).collect(java.util.stream.Collectors.toUnmodifiableSet());
        highlight=java.util.Set.of("py","js","java","json","css","html","xml","ts","kt","kts","c","h","cpp","hpp","cs","rs","go","irk","sh","cmd","bat","ps1","sql","gradle","toml","yml","yaml","properties").contains(extension);
        String comments=switch(extension){case "py","sh","ps1","toml","yaml","yml","properties"->"#.*";case "sql"->"--.*";case "java","js","ts","kt","kts","c","h","cpp","hpp","cs","rs","go","irk","gradle","css"->"//.*|/\\*.*?\\*/";default->"(?!)";};
        pattern=Pattern.compile("(?<comment>"+comments+")|(?<string>\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*')|(?<number>\\b\\d+(?:\\.\\d+)?\\b)|(?<keyword>\\b(?:def|return|if|else|elif|for|while|in|import|from|class|try|except|raise|True|False|None|print|function|const|let|var|new|await|async|console|true|false|null|public|private|protected|static|void|int|boolean|package|extends|implements|record|String|double|long|switch|case|break|continue|throw|throws|final|interface|enum|this|super)\\b)");
        boolean dark=Theme.contrast("#ffffff",theme.background())>Theme.contrast("#000000",theme.background());
        normal=style(theme.text());keyword=style(readable(dark?"#c7a6df":"#724599",theme));number=style(readable(dark?"#e1ba86":"#92521a",theme));string=style(readable(dark?"#a6c99b":"#356a39",theme));comment=style(readable(theme.muted(),theme));
    }
    private static String readable(String c,Theme t){return Theme.contrast(c,t.background())>=4.5?c:t.text();}
    private static StyleAttributeMap style(String c){return StyleAttributeMap.of(StyleAttributeMap.TEXT_COLOR,Color.web(c));}
    @Override public RichParagraph createRichParagraph(CodeTextModel model,int index){String s=model.getPlainText(index);var b=RichParagraph.builder();if(errorLines.contains(index))return b.addSegment(s,normal.combine(StyleAttributeMap.of(StyleAttributeMap.WAVY_UNDERLINE_1,true))).build();if(!highlight||s.length()>16000)return b.addSegment(s,normal).build();var m=pattern.matcher(s);int last=0;while(m.find()){if(m.start()>last)b.addSegment(s.substring(last,m.start()),normal);b.addSegment(m.group(),m.group("comment")!=null?comment:m.group("string")!=null?string:m.group("number")!=null?number:keyword);last=m.end();}if(last<s.length())b.addSegment(s.substring(last),normal);return b.build();}
    @Override public void handleChange(CodeTextModel model,TextPos start,TextPos end,int charsTop,int lines,int charsBottom){}
}
