"""Makes the label pad font: two invisible glyphs with odd 1/16 px advances (size 8, oversample 16).

TextWidths.wholePixelPad uses them to round a label up to a whole pixel. Galmuri's own blank glyphs only have even
advances at size 7.5, so they cannot do it.   py tools/pad_font.py
"""
from pathlib import Path

from fontTools.fontBuilder import FontBuilder
from fontTools.ttLib.tables._g_l_y_f import Glyph

OUT = Path(__file__).resolve().parent.parent / "src/main/resources/resource-pack/assets/coreui/font/pad.ttf"
fb = FontBuilder(1024, isTTF=True)  # 128 px per em: 8 units = 1 px of the rasterised glyph = 1/16 GUI px
fb.setupGlyphOrder([".notdef", "nbsp", "blank"])
fb.setupCharacterMap({0x00A0: "nbsp", 0x2800: "blank"})
fb.setupGlyf({name: Glyph() for name in (".notdef", "nbsp", "blank")})
fb.setupHorizontalMetrics({".notdef": (512, 0), "nbsp": (51 * 8, 0), "blank": (77 * 8, 0)})
fb.setupHorizontalHeader(ascent=1024, descent=0)
fb.setupNameTable({"familyName": "Kokonut Pad", "styleName": "Regular"})
fb.setupOS2()
fb.setupPost()
fb.save(OUT)
print(OUT, OUT.stat().st_size, "bytes")
