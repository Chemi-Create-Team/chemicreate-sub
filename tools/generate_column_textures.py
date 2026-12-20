"""Pixel-art silver steel for the fractionating column's shell, rings and fittings."""
from pathlib import Path
from PIL import Image

T = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/create_kombinat/textures/block/fractionating_column'


# Deep seam, shadow, dark bevel, steel, light steel, shoulder, lip and glint.
STEEL = ((103, 107, 110), (121, 126, 129), (143, 147, 150), (163, 168, 171),
         (178, 184, 187), (192, 198, 201), (205, 211, 214), (224, 229, 231))


def textures():
    for name in ('plate', 'frame', 'edge', 'steel'):
        im = Image.new('RGBA', (16, 16))
        for y in range(16):
            for x in range(16):
                if name == 'plate':
                    # Each octagonal facet maps the full width, including the bevels.
                    tone = 3
                    if 2 <= x <= 7 and 3 <= y <= 10:
                        tone = 4
                    if 9 <= x <= 13 and 8 <= y <= 13:
                        tone = 2
                    if x == 0:
                        tone = 5
                    elif x == 15:
                        tone = 1
                    elif x == 1:
                        tone = 2
                    elif x == 14:
                        tone = 2
                    if y == 1 or y == 14:
                        tone = 0
                    elif y == 2:
                        tone = 5 if x < 12 else 3
                    elif y == 13:
                        tone = 2
                    # The cut-down head and foot also expose these two fasteners.
                    if (x, y) in ((3, 6), (12, 10)):
                        tone = 6
                    elif (x, y) in ((3, 7), (12, 11)):
                        tone = 0
                elif name == 'frame':
                    # Body rings use 0/15, the top head 4, and the foot 13..15.
                    tone = 4
                    if y in (0, 4, 13):
                        tone = 6 if x < 12 else 5
                    elif y == 15:
                        tone = 1
                    elif y == 14:
                        tone = 4
                    elif x == 0 or y == 3:
                        tone = 5
                    elif x == 15 or y == 12:
                        tone = 2
                    if y == 14 and x in (3, 12):
                        tone = 1
                elif name == 'edge':
                    value = 171 if x < 5 else 156 if x < 11 else 142
                    im.putpixel((x, y), (value, value + 2, value + 3, 255))
                    continue
                else:
                    # Stepped head plates and ladder fittings share this sheet.
                    tone = 4 if x + y < 15 else 3
                    if y < 2:
                        tone = 6
                    elif y >= 14:
                        tone = 2
                    elif 3 <= x <= 7 and 4 <= y <= 8:
                        tone = 5
                im.putpixel((x, y), STEEL[tone] + (255,))
        im.save(T / f'{name}.png')


if __name__ == '__main__':
    textures()
