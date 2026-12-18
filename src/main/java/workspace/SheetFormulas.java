package workspace;

import java.math.BigDecimal;
import java.util.*;
import java.util.regex.*;

/** Bounded numeric preview only: no code, macros, names, files or external references. */
final class SheetFormulas {
    record Result(String value,boolean calculated){}
    private static final Pattern REF=Pattern.compile("\\$?([A-Z]{1,3})\\$?([1-9][0-9]{0,6})",Pattern.CASE_INSENSITIVE);
    private final String[][] values; private final Map<String,String> formulas; private final Set<String> textCells;
    private final Map<String,Double> memo=new HashMap<>();private final Set<String> visiting=new HashSet<>();
    private int steps,totalSteps;
    SheetFormulas(String[][] values,Map<String,String> formulas){this(values,formulas,Set.of());}
    SheetFormulas(String[][] values,Map<String,String> formulas,Set<String> textCells){this.values=values;this.formulas=formulas;this.textCells=textCells;}
    static String address(int row,int col){StringBuilder name=new StringBuilder();for(int n=col+1;n>0;n=(n-1)/26)name.insert(0,(char)('A'+(n-1)%26));return name.toString()+(row+1);}
    Result evaluate(String key){steps=0;try{double result=cell(key,0);if(!Double.isFinite(result))throw new UnsupportedOperationException();return new Result(BigDecimal.valueOf(result).round(new java.math.MathContext(15)).stripTrailingZeros().toPlainString(),true);}catch(RuntimeException e){String cached=raw(key);return new Result(cached==null||cached.isBlank()?"="+formulas.get(key):cached,false);}}
    private void budget(int depth){if(++steps>25000||++totalSteps>1_000_000||depth>32)throw new UnsupportedOperationException();}
    private int[] coords(String name){Matcher m=REF.matcher(name);if(!m.matches())throw new UnsupportedOperationException();int c=0;for(char x:m.group(1).toUpperCase(Locale.ROOT).toCharArray())c=c*26+x-'A'+1;int r=Integer.parseInt(m.group(2));if(r>values.length||c>values[0].length)throw new UnsupportedOperationException();return new int[]{r-1,c-1};}
    private String raw(String key){int[] p=coords(key);return values[p[0]][p[1]];}
    private double cell(String name,int depth){budget(depth);int[] p=coords(name);String key=address(p[0],p[1]);if(memo.containsKey(key))return memo.get(key);String f=formulas.get(key);if(f==null){if(textCells.contains(key))throw new UnsupportedOperationException();String raw=raw(key);return raw==null||raw.isBlank()?0:Double.parseDouble(raw);}if(!visiting.add(key))throw new UnsupportedOperationException();try{Parser parser=new Parser(f,depth+1);double n=parser.expr();parser.space();if(parser.i!=parser.s.length()||!Double.isFinite(n))throw new UnsupportedOperationException();memo.put(key,n);return n;}finally{visiting.remove(key);}}
    private final class Parser {
        final String s; int i; final int depth;
        Parser(String s,int depth){if(s.length()>512)throw new UnsupportedOperationException();this.s=s.toUpperCase(Locale.ROOT);this.depth=depth;}
        void space(){while(i<s.length()&&Character.isWhitespace(s.charAt(i)))i++;}
        boolean take(char c){space();if(i<s.length()&&s.charAt(i)==c){i++;return true;}return false;}
        double expr(){budget(depth);double n=term();while(true){if(take('+'))n+=term();else if(take('-'))n-=term();else return n;}}
        double term(){double n=unary();while(true){if(take('*'))n*=unary();else if(take('/'))n/=unary();else return n;}}
        double unary(){if(take('+'))return unary();if(take('-'))return -unary();double n=atom();while(take('%'))n/=100;return n;}
        String ref(){space();Matcher m=REF.matcher(s);m.region(i,s.length());if(!m.lookingAt())return null;i=m.end();return m.group();}
        double atom(){budget(depth);if(take('(')){double n=expr();if(!take(')'))throw new UnsupportedOperationException();return n;}space();int start=i;String r=ref();if(r!=null)return cell(r,depth);i=start;while(i<s.length()&&Character.isLetter(s.charAt(i)))i++;if(i>start){String fn=s.substring(start,i);if(!take('('))throw new UnsupportedOperationException();List<Double> args=new ArrayList<>();if(!take(')')){do{int before=i;String a=ref();if(a!=null&&take(':')){String b=ref();if(b==null)throw new UnsupportedOperationException();int[] first=coords(a),last=coords(b);for(int row=Math.min(first[0],last[0]);row<=Math.max(first[0],last[0]);row++)for(int col=Math.min(first[1],last[1]);col<=Math.max(first[1],last[1]);col++){String key=address(row,col);String raw=raw(key);if(formulas.containsKey(key))args.add(cell(key,depth));else if(!textCells.contains(key)&&raw!=null&&!raw.isBlank())try{args.add(Double.parseDouble(raw));}catch(NumberFormatException ignored){}budget(depth);}}else{i=before;args.add(expr());}}while(take(',')||take(';'));if(!take(')'))throw new UnsupportedOperationException();}return switch(fn){case "SUM"->args.stream().mapToDouble(Double::doubleValue).sum();case "COUNT"->args.size();case "AVERAGE"->args.stream().mapToDouble(Double::doubleValue).average().orElseThrow();case "MIN"->args.stream().mapToDouble(Double::doubleValue).min().orElse(0);case "MAX"->args.stream().mapToDouble(Double::doubleValue).max().orElse(0);case "PRODUCT"->args.stream().reduce(1.0,(a,b)->a*b);case "POWER"->{if(args.size()!=2)throw new UnsupportedOperationException();yield Math.pow(args.getFirst(),args.get(1));}case "SQRT"->{if(args.size()!=1)throw new UnsupportedOperationException();yield Math.sqrt(args.getFirst());}case "INT"->{if(args.size()!=1)throw new UnsupportedOperationException();yield Math.floor(args.getFirst());}case "MOD"->{if(args.size()!=2||args.get(1)==0)throw new UnsupportedOperationException();double a=args.getFirst(),b=args.get(1);yield a-b*Math.floor(a/b);}case "SIGN"->{if(args.size()!=1)throw new UnsupportedOperationException();yield Math.signum(args.getFirst());}case "ABS"->{if(args.size()!=1)throw new UnsupportedOperationException();yield Math.abs(args.getFirst());}case "ROUND"->{if(args.size()!=2||Math.abs(args.get(1))>15||args.get(1)!=Math.rint(args.get(1)))throw new UnsupportedOperationException();yield BigDecimal.valueOf(args.getFirst()).setScale(args.get(1).intValue(),java.math.RoundingMode.HALF_UP).doubleValue();}default->throw new UnsupportedOperationException();};}
        i=start;while(i<s.length()&&(Character.isDigit(s.charAt(i))||s.charAt(i)=='.'))i++;if(i==start)throw new UnsupportedOperationException();return Double.parseDouble(s.substring(start,i));}
    }
}
