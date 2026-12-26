"""Draw one riveted sheet per flat of the octagonal column."""
from pathlib import Path
from PIL import Image

DEST = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/create_kombinat/textures/block/fractionating_column'
# Original column steel (94aa6b36), with two extra midtones for the diagonal reflection.
STEEL = [(51, 57, 65), (76, 83, 92), (107, 115, 124), (141, 148, 156),
         (165, 172, 178), (199, 205, 210), (228, 233, 237), (248, 250, 251)]
SILVER = STEEL.copy()
for i in (4, 2):
    SILVER.insert(i + 1, tuple((a + b) // 2 for a, b in zip(STEEL[i], STEEL[i + 1])))
PLATES = ('plate', 'plate_b', 'plate_c', 'plate_d')


def plates():
    for name, offset in zip(PLATES, (0, 3, -3, 6)):
        image = Image.new('RGB', (16, 16))
        for y in range(16):
            for x in range(16):
                # Broad diagonal reflections with a secondary, softer glint.
                distance = (x + y - offset) % 20
                shade = (6, 6, 5, 4, 4, 4, 5, 5, 6, 7, 7, 6, 5, 4, 4, 3, 3, 4, 5, 6)[distance]
                if x == 0:
                    shade = 2
                elif x == 15:
                    shade = 7
                if y == 0:
                    shade = 8
                elif y == 15:
                    shade = 0
                if x in (2, 13) and 1 < y < 14:
                    if y % 3 == 2:
                        shade = 1
                    elif y % 3 == 0:
                        shade = 9
                image.putpixel((x, y), SILVER[shade])
        image.save(DEST / (name + '.png'))


if __name__ == '__main__':
    plates()
