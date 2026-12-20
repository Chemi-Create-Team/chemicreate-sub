"""Pixel-art silver steel for the fractionating column's shell, rings and fittings."""
from pathlib import Path
from PIL import Image
from column_material_atlas import material, shade

T = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/create_kombinat/textures/block/fractionating_column'


def textures():
    for patch, name in enumerate(('plate', 'frame', 'edge', 'steel')):
        source = material('steel', 16, patch)
        im = Image.new('RGBA', (16, 16))
        used = set()
        for y in range(16):
            for x in range(16):
                light = 0
                if name == 'plate':
                    # The octagonal facet fills the UV width. Keep the weld
                    # and shoulders readable over the sampled steel.
                    if x == 0:
                        light += 10
                    elif x == 15:
                        light -= 10
                    if y in (1, 14):
                        light -= 18
                    elif y == 2:
                        light += 12
                    elif y == 13:
                        light -= 6
                elif name == 'frame':
                    # Body rings use 0/15, the top head 4, and the foot 13..15.
                    if y in (0, 4, 13):
                        light = 22
                    elif y == 15:
                        light = -15
                    elif y == 14:
                        light = 5
                elif name == 'edge':
                    light = -5
                else:
                    # Stepped head plates and ladder fittings share this sheet.
                    light = 8
                    if y < 2:
                        light += 12
                    elif y >= 14:
                        light -= 12
                im.putpixel((x, y), shade(source, x, y, 'steel', light, used))
        im.save(T / f'{name}.png')


if __name__ == '__main__':
    textures()
