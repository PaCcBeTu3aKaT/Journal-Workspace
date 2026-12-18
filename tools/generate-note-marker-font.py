"""Generate two inline checklist glyphs from Lucide square / square-check.

The 24x24 geometry, 2px stroke and rounded corners follow Lucide's ISC-licensed
icons (see src/main/resources/workspace/iconpacks/LUCIDE-LICENSE.txt).
Only U+2610 and U+2611 are mapped; the document retains its real Unicode text.
Requires fonttools only when regenerating, not at runtime or during Gradle builds.
"""
from pathlib import Path
from math import hypot
from fontTools.fontBuilder import FontBuilder
from fontTools.pens.ttGlyphPen import TTGlyphPen

def point(x, y):
    return round(x * 48), round((20 - y) * 48)

def rect(pen, x1, y1, x2, y2, r, reverse=False):
    # Quadratic outlines of the stroked 18x18 rounded square.
    points = [(x1+r,y1),(x2-r,y1),(x2,y1),(x2,y1+r),(x2,y2-r),
              (x2,y2),(x2-r,y2),(x1+r,y2),(x1,y2),(x1,y2-r),
              (x1,y1+r),(x1,y1),(x1+r,y1)]
    pen.moveTo(point(*points[0]))
    if reverse:
        for i in (11,8,5,2):
            pen.qCurveTo(point(*points[i]),point(*points[i-1]))
            pen.lineTo(point(*points[i-2]))
    else:
        for i in (1,4,7,10):
            pen.lineTo(point(*points[i]))
            pen.qCurveTo(point(*points[i+1]),point(*points[i+2]))
    pen.closePath()

def capsule(pen, a, b):
    # Rounded stroke segment, matching the check icon's round caps.
    ux,uy=b[0]-a[0],b[1]-a[1]
    length=hypot(ux,uy)
    ux,uy=ux/length,uy/length
    nx,ny=-uy,ux
    def p(origin, u, n):
        return point(origin[0]+u*ux+n*nx, origin[1]+u*uy+n*ny)
    pen.moveTo(p(a,0,-1));pen.lineTo(p(b,0,-1))
    pen.qCurveTo(p(b,1,-1),p(b,1,0))
    pen.qCurveTo(p(b,1,1),p(b,0,1))
    pen.lineTo(p(a,0,1))
    pen.qCurveTo(p(a,-1,1),p(a,-1,0))
    pen.qCurveTo(p(a,-1,-1),p(a,0,-1));pen.closePath()

def glyph(checked):
    pen=TTGlyphPen(None)
    rect(pen,2,2,22,22,3)
    rect(pen,4,4,20,20,1,True)
    if checked:
        capsule(pen,(8,12),(10.5,14.5))
        capsule(pen,(10.5,14.5),(16,9))
    return pen.glyph()

font=FontBuilder(1200,isTTF=True)
font.setupGlyphOrder([".notdef","space","unchecked","checked"])
font.setupCharacterMap({0x20:"space",0x2610:"unchecked",0x2611:"checked"})
font.setupGlyf({".notdef":TTGlyphPen(None).glyph(),"space":TTGlyphPen(None).glyph(),"unchecked":glyph(False),"checked":glyph(True)})
font.setupHorizontalMetrics({".notdef":(1200,0),"space":(300,0),"unchecked":(1152,96),"checked":(1152,96)})
font.setupHorizontalHeader(ascent=960,descent=-240)
font.setupNameTable({"familyName":"Orbita Note Markers","styleName":"Regular","uniqueFontIdentifier":"OrbitaNoteMarkers-1","fullName":"Orbita Note Markers","psName":"OrbitaNoteMarkers-Regular","version":"Version 1.0","licenseDescription":"ISC; icon geometry derived from Lucide"})
font.setupOS2(sTypoAscender=960,sTypoDescender=-240,usWinAscent=960,usWinDescent=240)
font.setupPost()
font.font.recalcTimestamp=False
font.font["head"].created=font.font["head"].modified=3786912000
font.save(Path(__file__).resolve().parents[1]/"src/main/resources/workspace/fonts/OrbitaNoteMarkers.ttf")
