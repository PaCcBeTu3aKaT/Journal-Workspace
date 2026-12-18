package workspace;
import java.util.*;
import java.math.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
/** Source worksheet presentation metadata; formulas keep their unformatted numeric values. */
record SheetLayout(Map<Integer,Double> widths,Map<Integer,Double> heights,Set<Integer> hiddenColumns,Set<Integer> hiddenRows,Map<String,Style> styles,List<String> merged,int frozenRows,int frozenColumns,boolean date1904){
    record Style(boolean bold,boolean italic,String color,String fill,String alignment,String numberFormat,double fontSize){}
    SheetLayout { widths=Map.copyOf(widths);heights=Map.copyOf(heights);hiddenColumns=Set.copyOf(hiddenColumns);hiddenRows=Set.copyOf(hiddenRows);styles=Map.copyOf(styles);merged=List.copyOf(merged); }
    static SheetLayout empty(){return new SheetLayout(Map.of(),Map.of(),Set.of(),Set.of(),Map.of(),List.of(),0,0,false);}
    static String format(String raw,Style style,boolean date1904){
        if(style==null||raw.isBlank()||raw.startsWith("="))return raw;String fmt=style.numberFormat();if(fmt==null||fmt.isBlank()||fmt.equalsIgnoreCase("General")||fmt.equals("@"))return raw;
        try{BigDecimal n=new BigDecimal(raw);String pattern=fmt.split(";",2)[0].replaceAll("\\[[^]]*]","");String lower=pattern.toLowerCase(Locale.ROOT);if(lower.matches("[dmyhHsS./: -]+")&&lower.matches(".*[dy].*")){
                long days=n.longValue();if(days<0||days>2_900_000)return raw;if(!date1904&&days==60)return "29.02.1900";LocalDate base=date1904?LocalDate.of(1904,1,1):LocalDate.of(1899,12,31);if(!date1904&&days>60)days--;LocalDate date=base.plusDays(days);return date.format(DateTimeFormatter.ofPattern("dd.MM.uuuu"));
            }
            // Deliberately only unambiguous numeric formats. Unsupported ones stay unchanged.
            if(pattern.matches("[#0,]+(\\.[#0]+)?%?")){int dot=pattern.indexOf('.');int decimals=dot<0?0:pattern.replace("%","").length()-dot-1;if(decimals>12)return raw;boolean pct=pattern.endsWith("%");if(pct)n=n.movePointRight(2);String output=n.setScale(decimals,RoundingMode.HALF_UP).toPlainString();if(pattern.contains(",")){var format=new java.text.DecimalFormat("#,##0"+(decimals>0?"."+"0".repeat(decimals):""),java.text.DecimalFormatSymbols.getInstance(Locale.US));output=format.format(n);}return output+(pct?"%":"");}
        }catch(RuntimeException ignored){}return raw;
    }
}
