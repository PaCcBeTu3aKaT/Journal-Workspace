"""Render the approved Orbit concept into reproducible app assets (Pillow, CairoSVG)."""
from pathlib import Path
from io import BytesIO
from PIL import Image
import cairosvg
base=Path('src/main/resources/workspace/brand');base.mkdir(exist_ok=True)
sizes=[16,24,32,48,64,128,256]
for kind,fg,bg in [('classic','#ededed','#1e1e1e'),('sovietwave','#ccd0ab','#25271b')]:
    def svg(color,background=None):
        ring=f'<ellipse cx="128" cy="128" rx="103" ry="34" transform="rotate(-45 128 128)" fill="none" stroke="{color}" stroke-width="12"/>'
        middle=f'<circle cx="128" cy="128" r="53" fill="{color}"/>' if kind=='classic' else f'<circle cx="128" cy="128" r="53" fill="none" stroke="{color}" stroke-width="10"/><path d="M75 128H181M128 75V181" fill="none" stroke="{color}" stroke-width="6"/>'
        marker=f'<circle cx="198" cy="58" r="15" fill="{color}"/>' if kind=='classic' else f'<path d="M177 58H219M198 37V79" stroke="{color}" stroke-width="10"/>'
        plate=f'<rect x="4" y="4" width="248" height="248" rx="42" fill="{background}"/>' if background else ''
        return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 256 256">{plate}{ring}{middle}{marker}</svg>'
    for suffix,c,b in [('',fg,bg),('-mono-light','#ffffff',None),('-mono-dark','#151515',None)]:
        (base/f'{kind}{suffix}.svg').write_text(svg(c,b),encoding='utf-8')
    for n in sizes:
        raw=cairosvg.svg2png(bytestring=svg(fg,bg).encode(),output_width=n*4,output_height=n*4)
        Image.open(BytesIO(raw)).resize((n,n),Image.Resampling.LANCZOS).save(base/f'{kind}-{n}.png')
    img=Image.open(base/f'{kind}-256.png');img.save(Path('packaging')/f'pw-{kind}.ico',sizes=[(n,n) for n in sizes])
