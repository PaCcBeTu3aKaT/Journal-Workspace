package workspace;

import java.util.*;

/** Bounded VT screen. No OSC clipboard, hyperlinks, shell execution or file operations. */
final class TerminalBuffer {
    record Cell(String text,int fg,int bg,boolean bold,boolean underline){}
    static final int DEFAULT=-1;
    private static final int[] COLORS={0x252525,0xcd5555,0x65a765,0xc0a85a,0x6799d1,0xb18cc9,0x6ab5b6,0xd3d3d3,0x777777,0xf08080,0x92d292,0xe8cb83,0x9dc6ff,0xd7b5ee,0x98dddd,0xffffff};
    final int cols,rows;private Cell[][] screen,primary;private final ArrayDeque<Cell[]> history=new ArrayDeque<>();
    private boolean bell;boolean takeBell(){boolean b=bell;bell=false;return b;}
    private int x,y,saveX,saveY,primaryX,primaryY,top,bottom,fg=DEFAULT,bg=DEFAULT,mode=0;private boolean bold,underline,inverse,wrapPending,cursor=true,autoWrap=true;private final StringBuilder seq=new StringBuilder();
    TerminalBuffer(int cols,int rows){if(cols<2||rows<2||cols>300||rows>120)throw new IllegalArgumentException();this.cols=cols;this.rows=rows;bottom=rows-1;screen=blankScreen();}
    private Cell empty(){return new Cell(" ",fg,bg,bold,underline);}
    private Cell[] blank(){Cell[] r=new Cell[cols];Arrays.fill(r,empty());return r;}
    private Cell[][] blankScreen(){Cell[][] s=new Cell[rows][];for(int i=0;i<rows;i++)s[i]=blank();return s;}
    int x(){return x;}int y(){return y;}boolean cursor(){return cursor;}Cell cell(int x,int y){return screen[y][x];}
    List<Cell[]> lines(){List<Cell[]> l=new ArrayList<>(primary==null?history:List.of());l.addAll(Arrays.asList(screen));return l;}
    String text(){StringBuilder s=new StringBuilder();for(Cell[] row:lines()){StringBuilder line=new StringBuilder();for(Cell c:row)line.append(c.text());s.append(line.toString().stripTrailing()).append('\n');}return s.toString();}
    void accept(String data){data.codePoints().forEach(this::accept);}
    private void accept(int c){
        if(mode==3){if(c==7)mode=0;else if(c==27)mode=4;return;}
        if(mode==4){mode=c=='\\'?0:3;return;}
        if(mode==1){mode=0;if(c=='['){mode=2;seq.setLength(0);}else if(c==']'||c=='P'||c=='^'||c=='_')mode=3;else if(c=='7'){saveX=x;saveY=y;}else if(c=='8'){move(saveX,saveY);}else if(c=='D')lineFeed();else if(c=='M')reverse();else if(c=='E'){x=0;lineFeed();}else if(c=='c')reset();else if(c=='('||c==')')mode=5;return;}
        if(mode==5){mode=0;return;}
        if(mode==2){if(c>=0x40&&c<=0x7e){csi((char)c,seq.toString());mode=0;}else if(c==27){mode=1;}else if(seq.length()<128)seq.appendCodePoint(c);else mode=0;return;}
        switch(c){case 7->bell=true;case 27->mode=1;case '\r'->{x=0;wrapPending=false;}case '\n',11,12->lineFeed();case '\b'->{x=Math.max(0,x-1);wrapPending=false;}case '\t'->{x=Math.min(cols-1,(x/8+1)*8);wrapPending=false;}default->{if(c>=32&&c!=127&&c!=0x9b)put(c);}}
    }
    private void reset(){fg=bg=DEFAULT;bold=underline=inverse=false;top=0;bottom=rows-1;primary=null;screen=blankScreen();history.clear();cursor=autoWrap=true;move(0,0);}
    private void put(int cp){int kind=Character.getType(cp);if(kind==Character.NON_SPACING_MARK||kind==Character.COMBINING_SPACING_MARK){int at=wrapPending?x:x-1;if(at>=0){Cell old=screen[y][at];if(old.text().length()<16)screen[y][at]=new Cell(old.text()+new String(Character.toChars(cp)),old.fg(),old.bg(),old.bold(),old.underline());}return;}
        if(wrapPending){if(autoWrap){x=0;lineFeed();}wrapPending=false;}int width=wide(cp)?2:1;if(width==2&&x==cols-1&&autoWrap){x=0;lineFeed();}screen[y][x]=new Cell(new String(Character.toChars(cp)),inverse?bg:fg,inverse?fg:bg,bold,underline);if(width==2&&x+1<cols)screen[y][x+1]=new Cell("",inverse?bg:fg,inverse?fg:bg,bold,underline);if(x+width>=cols){x=cols-1;wrapPending=autoWrap;}else x+=width;
    }
    private static boolean wide(int c){return c>=0x1100&&(c<=0x115f||c>=0x2e80&&c<=0xa4cf||c>=0xac00&&c<=0xd7a3||c>=0xf900&&c<=0xfaff||c>=0xfe10&&c<=0xfe6f||c>=0xff01&&c<=0xff60||c>=0x1f300&&c<=0x1faff||c>=0x20000&&c<=0x3fffd);}
    private void move(int a,int b){x=Math.max(0,Math.min(cols-1,a));y=Math.max(0,Math.min(rows-1,b));wrapPending=false;}
    private void lineFeed(){wrapPending=false;if(y==bottom)scroll(1);else y=Math.min(rows-1,y+1);}
    private void reverse(){wrapPending=false;if(y==top)scroll(-1);else y=Math.max(0,y-1);}
    private void scroll(int count){int n=Math.min(Math.abs(count),bottom-top+1);for(int i=0;i<n;i++){if(count>0){if(top==0&&bottom==rows-1&&primary==null){history.addLast(screen[top]);while(history.size()>500)history.removeFirst();}System.arraycopy(screen,top+1,screen,top,bottom-top);screen[bottom]=blank();}else{System.arraycopy(screen,top,screen,top+1,bottom-top);screen[top]=blank();}}}
    private int param(int[] p,int i,int def){return i>=p.length||p[i]==0?def:p[i];}
    private void csi(char cmd,String raw){boolean priv=raw.startsWith("?");if(priv)raw=raw.substring(1);if(!raw.matches("[0-9;:]*"))return;String[] parts=raw.replace(':',';').split(";",-1);if(parts.length>32)return;int[] p=new int[parts.length];for(int i=0;i<p.length;i++)try{p[i]=Math.min(10000,Integer.parseInt(parts[i]));}catch(NumberFormatException ignored){}int n=param(p,0,1);switch(cmd){
        case 'A'->move(x,y-n);case 'B','e'->move(x,y+n);case 'C','a'->move(x+n,y);case 'D'->move(x-n,y);case 'E'->move(0,y+n);case 'F'->move(0,y-n);case 'G','`'->move(n-1,y);case 'd'->move(x,n-1);case 'H','f'->move(param(p,1,1)-1,n-1);
        case 'J'->{if(p[0]==2||p[0]==3){screen=blankScreen();if(p[0]==3)history.clear();}else if(p[0]==0){erase(y,x,cols);for(int r=y+1;r<rows;r++)screen[r]=blank();}else if(p[0]==1){for(int r=0;r<y;r++)screen[r]=blank();erase(y,0,x+1);}}
        case 'K'->{if(p[0]==0)erase(y,x,cols);else if(p[0]==1)erase(y,0,x+1);else if(p[0]==2)erase(y,0,cols);}
        case 'X'->erase(y,x,Math.min(cols,x+n));case '@'->{n=Math.min(n,cols-x);System.arraycopy(screen[y],x,screen[y],x+n,cols-x-n);erase(y,x,x+n);}case 'P'->{n=Math.min(n,cols-x);System.arraycopy(screen[y],x+n,screen[y],x,cols-x-n);erase(y,cols-n,cols);}
        case 'L','M'->{if(y>=top&&y<=bottom){int old=top;top=y;scroll(cmd=='L'?-n:n);top=old;}}
        case 'S'->scroll(n);case 'T'->scroll(-n);case 's'->{saveX=x;saveY=y;}case 'u'->move(saveX,saveY);case 'r'->{int a=n-1,b=param(p,1,rows)-1;if(a>=0&&b<rows&&a<b){top=a;bottom=b;move(0,0);}}case 'm'->sgr(p);
        case 'h','l'->{if(priv)for(int v:p){boolean on=cmd=='h';if(v==25)cursor=on;else if(v==7)autoWrap=on;else if(v==1049||v==47||v==1047)alternate(on);}}
        default->{}
    }}
    private void erase(int r,int a,int b){Arrays.fill(screen[r],a,b,empty());wrapPending=false;}
    private void alternate(boolean on){if(on&&primary==null){primary=screen;primaryX=x;primaryY=y;screen=blankScreen();move(0,0);}else if(!on&&primary!=null){screen=primary;primary=null;move(primaryX,primaryY);}top=0;bottom=rows-1;}
    private void sgr(int[] p){for(int i=0;i<p.length;i++){int v=p[i];if(v==0){fg=bg=DEFAULT;bold=underline=inverse=false;}else if(v==1)bold=true;else if(v==22)bold=false;else if(v==4)underline=true;else if(v==24)underline=false;else if(v==7)inverse=true;else if(v==27)inverse=false;else if(v>=30&&v<=37)fg=COLORS[v-30];else if(v>=40&&v<=47)bg=COLORS[v-40];else if(v>=90&&v<=97)fg=COLORS[v-90+8];else if(v>=100&&v<=107)bg=COLORS[v-100+8];else if(v==39)fg=DEFAULT;else if(v==49)bg=DEFAULT;else if((v==38||v==48)&&i+2<p.length){int rgb;if(p[i+1]==5){rgb=palette(p[i+2]);i+=2;}else if(p[i+1]==2&&i+4<p.length){rgb=(Math.min(255,p[i+2])<<16)|(Math.min(255,p[i+3])<<8)|Math.min(255,p[i+4]);i+=4;}else continue;if(v==38)fg=rgb;else bg=rgb;}}}
    private static int palette(int c){c=Math.min(255,c);if(c<16)return COLORS[c];if(c>=232){int g=8+(c-232)*10;return g*0x010101;}c-=16;int r=c/36,g=c/6%6,b=c%6;return (level(r)<<16)|(level(g)<<8)|level(b);}
    private static int level(int n){return n==0?0:55+n*40;}
}
