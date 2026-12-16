"""High-resolution nixie font and the mini nixie gauge face for the instrument board.

The font is a bitmap font whose 24x45 cells draw at 9 font pixels high, so a glyph keeps five texture pixels per font pixel
and stays sharp when six characters share half a block. Glyphs come from Liberation Sans Bold (SIL OFL), narrowed to fit.
"""
import json, math, os
from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.join(os.path.dirname(__file__), '..', 'src', 'main', 'resources', 'assets', 'create_refinery_n_reactors')
FONT = '/usr/share/fonts/truetype/liberation/LiberationSans-Bold.ttf'
CW, CH, COLS, BASE = 24, 45, 16, 35
CHARS = [chr(c) for c in range(0x21, 0x7f)]

def font():
    rows = math.ceil(len(CHARS) / COLS)
    sheet = Image.new('RGBA', (CW * COLS, CH * rows), (0, 0, 0, 0))
    ttf = ImageFont.truetype(FONT, 44)
    for i, ch in enumerate(CHARS):
        glyph = Image.new('L', (64, CH), 0)
        ImageDraw.Draw(glyph).text((8, BASE), ch, font=ttf, fill=255, anchor='ls')
        box = glyph.getbbox()
        if box is None: continue
        # Narrowed to 64 % so six characters fit a half-block tube; the baseline stays at row 35, five texture pixels per font pixel.
        part = glyph.crop((box[0], 0, box[2], CH))
        part = part.resize((max(1, round(part.width * .64)), CH), Image.LANCZOS)
        cell = Image.new('L', (CW, CH), 0)
        cell.paste(part.crop((0, 0, min(CW, part.width), CH)), (0, 0))
        white = Image.new('RGBA', (CW, CH), (255, 255, 255, 0))
        white.putalpha(cell)
        sheet.paste(white, ((i % COLS) * CW, (i // COLS) * CH))
    os.makedirs(os.path.join(ROOT, 'textures', 'font'), exist_ok=True)
    sheet.save(os.path.join(ROOT, 'textures', 'font', 'nixie.png'))
    rows_text = [''.join(CHARS[r * COLS:(r + 1) * COLS]).ljust(COLS, '\u0000') for r in range(rows)]
    data = {'providers': [{'type': 'space', 'advances': {' ': 3}},
                          {'type': 'bitmap', 'file': 'create_refinery_n_reactors:font/nixie.png', 'height': 9, 'ascent': 7, 'chars': rows_text}]}
    os.makedirs(os.path.join(ROOT, 'font'), exist_ok=True)
    with open(os.path.join(ROOT, 'font', 'nixie.json'), 'w', encoding='utf-8') as f:
        json.dump(data, f, ensure_ascii=False, indent=2)
        f.write('\n')

def face():
    """64x64: a brass rim, a black-iron socket and the dark glass with the anode mesh behind the digits."""
    s = 64
    img = Image.new('RGBA', (s, s), (0, 0, 0, 255))
    d = ImageDraw.Draw(img)
    d.rectangle((0, 0, s - 1, s - 1), fill=(150, 112, 52, 255))
    d.rectangle((1, 1, s - 2, s - 2), outline=(212, 170, 92, 255))
    d.rectangle((4, 4, s - 5, s - 5), fill=(30, 28, 27, 255))
    d.rectangle((6, 6, s - 7, s - 7), fill=(22, 12, 6, 255))
    for y in range(8, s - 8, 4):
        for x in range(8 + (y // 4 % 2) * 2, s - 8, 4):
            d.point((x, y), fill=(58, 34, 18, 255))
    d.line((7, 7, s - 8, 7), fill=(70, 52, 40, 255))
    os.makedirs(os.path.join(ROOT, 'textures', 'block', 'dcs'), exist_ok=True)
    img.save(os.path.join(ROOT, 'textures', 'block', 'dcs', 'nixie_gauge.png'))

font()
face()
