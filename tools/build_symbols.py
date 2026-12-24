"""Rebuild the optional OFL resources using fontTools and Noto fonts. No runtime dependency."""
from pathlib import Path
import base64
import sys
from fontTools.fontBuilder import FontBuilder
from fontTools.pens.recordingPen import DecomposingRecordingPen
from fontTools.pens.ttGlyphPen import TTGlyphPen
from fontTools.ttLib import TTFont

root = Path(__file__).resolve().parents[1] / 'src/main/resources/pdfweave'
fonts = [TTFont(Path(sys.argv[1])/('NotoSans'+name+'-Regular.ttf'))
         for name in ('Symbols2', 'Symbols', '', 'Math')]
assert all(f['head'].unitsPerEm == 1000 for f in fonts)
copyrights = '\n'.join(f['name'].getDebugName(0) for f in fonts)
for number, line in enumerate((root/'mapping.txt').read_text().splitlines(), 1):
    glyphs = {'.notdef': TTGlyphPen(None).glyph()}
    metrics = {'.notdef': (600, 0)}
    cmap = {}
    for code, value in enumerate(line.split(), 32):
        cp = int(value,16)
        if not cp:
            continue
        source = next(f for f in fonts if cp in f.getBestCmap())
        original = source.getBestCmap()[cp]
        gs = source.getGlyphSet()
        pen = DecomposingRecordingPen(gs)
        gs[original].draw(pen)
        out = TTGlyphPen(None)
        pen.replay(out)
        name = 's%02X' % code
        glyphs[name] = out.glyph()
        metrics[name] = source['hmtx'][original]
        cmap[0xf000+code] = name
    builder = FontBuilder(1000, isTTF=True)
    builder.setupGlyphOrder(list(glyphs))
    builder.setupCharacterMap(cmap)
    builder.setupGlyf(glyphs)
    builder.setupHorizontalMetrics(metrics)
    builder.setupHorizontalHeader(ascent=1000, descent=-300)
    name = 'PdfWeaveSymbols'+str(number)
    builder.setupNameTable(dict(familyName=name, styleName='Regular', fullName=name,
                                psName=name, uniqueFontIdentifier=name+'-1', copyright=copyrights,
                                licenseDescription='SIL Open Font License 1.1', licenseInfoURL='https://openfontlicense.org/'))
    builder.setupOS2(sTypoAscender=1000, sTypoDescender=-300, usWinAscent=1300, usWinDescent=500, fsType=0)
    builder.setupPost()
    builder.font['head'].created = builder.font['head'].modified = 3800000000
    builder.font.recalcTimestamp = False
    from io import BytesIO
    data = BytesIO()
    builder.save(data)
    (root/(name+'.ttf.b64')).write_bytes(base64.encodebytes(data.getvalue()))
