"""Compile supplied licensed SVG collections to a bounded, data-only vector catalogue."""
import collections, gzip, pathlib, re, sys, zipfile, xml.etree.ElementTree as ET
OUT=pathlib.Path('src/main/resources/workspace/iconpacks')
OUT.mkdir(parents=True,exist_ok=True)
def path(e):
 a=e.attrib; t=e.tag.split('}')[-1]; g=lambda n,d=0:float(a.get(n,d));
 if t=='path':return a['d']
 if t=='line':return f'M{g("x1")} {g("y1")} L{g("x2")} {g("y2")}'
 if t in ('polygon','polyline'):return 'M'+a['points']+(' Z' if t=='polygon' else '')
 if t in ('circle','ellipse'):
  x,y=g('cx'),g('cy');r=g('r') if t=='circle' else g('rx');s=r if t=='circle' else g('ry');return f'M{x-r} {y} A{r} {s} 0 1 0 {x+r} {y} A{r} {s} 0 1 0 {x-r} {y} Z'
 if t=='rect':
  x,y,w,h=g('x'),g('y'),g('width'),g('height');r=min(g('rx',g('ry')),w/2);s=min(g('ry',r),h/2)
  if not r or not s:return f'M{x} {y} H{x+w} V{y+h} H{x} Z'
  return f'M{x+r} {y} H{x+w-r} A{r} {s} 0 0 1 {x+w} {y+s} V{y+h-s} A{r} {s} 0 0 1 {x+w-r} {y+h} H{x+r} A{r} {s} 0 0 1 {x} {y+h-s} V{y+s} A{r} {s} 0 0 1 {x+r} {y} Z'
 raise ValueError(t)
def compile_svg(raw):
 root=ET.fromstring(raw); size=root.attrib['viewBox'].split()[-1]; parts=[]
 def walk(e,style,transform,opacity):
  style={**style,**e.attrib}; transform=(transform+' '+e.attrib.get('transform','')).strip();opacity*=float(e.attrib.get('opacity',1));t=e.tag.split('}')[-1]
  if t in ('svg','g'):
   for child in e:walk(child,style,transform,opacity)
  else:
   fill=style.get('fill','currentColor')!='none';stroke=style.get('stroke','none')!='none'
   if not fill and not stroke:return
   width=style.get('stroke-width','1') if stroke else '0';cap=style.get('stroke-linecap','butt');join=style.get('stroke-linejoin','miter')
   parts.append('~'.join([str(int(fill)),width,cap,join,str(opacity),transform,re.sub(r'\s+',' ',path(e)).strip()]))
 walk(root,{},'',1);return size+'\t'+'|'.join(parts)
def write(name,data):
 with gzip.GzipFile(filename=str(OUT/(name+'.tsv.gz')),mode='wb',mtime=0) as f:f.write(('\n'.join(k+'\t'+v for k,v in sorted(data.items()))+'\n').encode())
lucide={};ph=collections.defaultdict(dict)
with zipfile.ZipFile(sys.argv[1]) as z:
 for n in z.namelist():
  if re.fullmatch(r'lucide-main/icons/[^/]+\.svg',n):lucide[pathlib.Path(n).stem]=compile_svg(z.read(n))
 (OUT/'LUCIDE-LICENSE.txt').write_bytes(z.read('lucide-main/LICENSE'))
with zipfile.ZipFile(sys.argv[2]) as z:
 for n in z.namelist():
  m=re.fullmatch(r'SVGs/([^/]+)/([^/]+)\.svg',n)
  if m:
   style,key=m.groups();key=key.removesuffix('-'+style) if style!='regular' else key;ph[style][key]=compile_svg(z.read(n))
 (OUT/'PHOSPHOR-LICENSE.txt').write_bytes(z.read('LICENSE'))
write('lucide',lucide)
for style,data in ph.items():write('phosphor-'+style,data)
print('Lucide',len(lucide),'Phosphor',[(k,len(v)) for k,v in ph.items()])
