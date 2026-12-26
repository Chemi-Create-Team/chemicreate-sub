"""Draw one riveted sheet per flat of the octagonal column."""
from pathlib import Path
from PIL import Image, ImageColor

DEST = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/create_kombinat/textures/block/fractionating_column'
SILVER = ['#525966', '#747c89', '#89929e', '#939ca9', '#a2abb6', '#adb5bf',
          '#b5bdc6', '#bec5cd', '#c5cbd2', '#cdd2d8', '#d5dae0', '#dfe3e6', '#f2f3f1']
PLATES = ('plate', 'plate_b', 'plate_c', 'plate_d')


def plates():
    for name, offset in zip(PLATES, (0, 3, -3, 6)):
        image = Image.new('RGB', (16, 16))
        for y in range(16):
            for x in range(16):
                # Broad diagonal reflections with a secondary, softer glint.
                distance = (x + y - offset) % 20
                shade = (8, 8, 7, 6, 6, 6, 7, 7, 8, 9, 9, 8, 7, 6, 6, 5, 5, 6, 7, 8)[distance]
                if x == 0:
                    shade = 4
                elif x == 15:
                    shade = 9
                if y == 0:
                    shade = 10
                elif y == 15:
                    shade = 1
                if x in (2, 13) and 1 < y < 14:
                    if y % 3 == 2:
                        shade = 2
                    elif y % 3 == 0:
                        shade = 12
                image.putpixel((x, y), ImageColor.getrgb(SILVER[shade]))
        image.save(DEST / (name + '.png'))


if __name__ == '__main__':
    plates()
