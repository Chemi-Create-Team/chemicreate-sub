"""Pixel-art silver steel for the fractionating column's shell, rings and fittings."""
from pathlib import Path
from PIL import Image

T = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/create_kombinat/textures/block/fractionating_column'


def textures():
    for name in ('plate', 'frame', 'edge', 'steel'):
        im = Image.new('RGBA', (16, 16))
        for y in range(16):
            for x in range(16):
                if name == 'plate':
                    # One broad, stepped reflection per facet with a quiet darker return.
                    value = (151, 163, 172, 183, 183, 183, 179, 179,
                             172, 172, 165, 165, 157, 157, 150, 144)[x]
                    if 4 <= x <= 6 and 5 <= y <= 7:
                        value += 5
                    if 10 <= x <= 12 and 10 <= y <= 12:
                        value -= 4
                elif name == 'frame':
                    # The model samples row 0 and row 15 for the two halves of each ring.
                    value = 188 if y == 0 else 117 if y == 15 else 154
                    if y not in (0, 15) and x == 0:
                        value = 174
                    elif y not in (0, 15) and x == 15:
                        value = 132
                elif name == 'edge':
                    value = 171 if x < 5 else 156 if x < 11 else 142
                else:
                    # The same sheet serves the stepped heads, ladder rungs and manway.
                    value = 177 if x < 7 else 165
                    if y < 3:
                        value += 9
                    elif y >= 13:
                        value -= 12
                    if 3 <= x < 7 and 4 <= y < 9:
                        value += 5
                im.putpixel((x, y), (value, value + 2, value + 3, 255))
        im.save(T / f'{name}.png')


if __name__ == '__main__':
    textures()
