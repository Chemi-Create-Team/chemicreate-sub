"""Draw one riveted sheet per flat of the octagonal column."""
from pathlib import Path
from PIL import Image

DEST = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/create_kombinat/textures/block/fractionating_column'

PLATES = ('plate', 'plate_b', 'plate_c', 'plate_d')
SILVER = [(49,48,46), (65,64,61), (80,79,76), (98,97,93),
          (114,113,109), (130,129,124), (148,147,142), (165,164,159),
          (184,183,177), (205,204,198), (225,224,219), (244,243,240)]

# Shared mid-sheet reflection. The shoulders vary towards the rings.
PROFILE = [3,5,6,6,7,7,8,8,7,7,6,6,6,5,5,3]
# (x, y, width, height, tone), painted from the broadest planes inwards.
FACETS = (
    ((3,1,4,10,7), (4,3,3,10,8), (4,5,2,5,9), (4,6,1,2,10),
     (8,1,2,9,6), (9,20,3,10,7), (8,23,3,6,8), (9,24,1,3,9)),
    ((5,1,3,8,6), (8,2,4,10,7), (9,4,3,5,8), (10,4,2,2,9),
     (3,18,3,10,7), (4,21,3,10,8), (5,24,2,5,9), (5,25,1,2,10)),
    ((6,1,2,8,7), (3,3,2,5,6), (9,7,2,6,7), (8,9,2,4,8),
     (4,22,2,9,6), (7,18,3,9,8), (8,19,2,5,9), (10,20,2,10,7)),
    ((7,1,4,11,7), (6,4,3,10,8), (6,5,2,5,9), (7,6,1,2,10),
     (6,21,2,10,7), (3,20,2,7,7), (3,23,2,3,8), (10,25,2,5,5)),
)


# Short brushed marks: x, y, length, brightness offset.
HAIRLINES = (
    (8,2,4,8), (4,3,2,-6), (10,5,3,-7), (3,6,3,8), (7,7,2,6),
    (9,9,4,9), (5,10,3,-8), (2,12,4,6), (10,13,2,-7), (6,14,3,6),
    (3,17,3,-6), (9,18,3,8), (6,20,4,-7), (2,21,2,8), (11,22,3,-6),
    (4,23,4,9), (8,25,3,6), (5,27,2,-8), (10,28,3,8), (3,29,4,6),
)


# Low-contrast warm and neutral facets. Leave the seams and fasteners alone.
GRAIN = (
    '...++...---.',
    'bb..+++..--.',
    '.b......aa..',
    '...--..aaa.+',
    '++..---....+',
    '.++....bb...',
    '....aa.b..--',
    '--.aaa...--.',
    '.--...+++...',
    '...bb..+..aa',
    '++.bbb...aaa',
    '.+....--....',
)
TINTS = {'+': (8, 7, 5), '-': (-8, -7, -5), 'a': (4, 2, -2), 'b': (-4, -2, 2)}


def finish_panel(image, left, width, variant=0):
    inset = (16-width)//2
    for y, row in enumerate(GRAIN, 2):
        for x in range(2, width-2):
            u = x+inset-2
            mark = row[11-u if variant & 1 else u]
            pos = (left+x, 15-y if variant & 2 else y)
            color = image.getpixel(pos)
            if mark in TINTS and 96 <= color[0] <= 216:
                image.putpixel(pos, tuple(c+d for c, d in zip(color, TINTS[mark])))


def brushed_plate(rows, index):
    pixels = [[SILVER[tone] for tone in row] for row in rows]
    for x, y, length, delta in HAIRLINES:
        if index & 1:
            x = 16-x-length
        if index & 2:
            y = 31-y
        for u in range(x, x+length):
            pixels[y][u] = tuple(c+delta for c in pixels[y][u])
    return pixels


def sheet(name, rows, palette=SILVER, variant=None):
    image = Image.new('RGB', (len(rows[0]), len(rows)))
    image.putdata([palette[v] if palette else v for row in rows for v in row])
    if variant is not None:
        finish_panel(image, 0, 16, variant)
    image.save(DEST / (name + '.png'))


def plates():
    for index, name in enumerate(PLATES):
        rows = [PROFILE.copy() for _ in range(32)]
        for x, y, width, height, tone in FACETS[index]:
            for row in rows[y:y+height]:
                row[x:x+width] = [tone]*width
            if width >= 3 and height >= 5:
                rows[y][x+width-1] = rows[y-1][x+width-1]
                rows[y+height-1][x] = rows[y+height][x]
        rows[0] = [max(2, v-2) for v in PROFILE]
        rows[-1] = [min(9, v+1) for v in PROFILE]
        for x in (2, 13):
            for y in (3, 26):
                rows[y][x], rows[y+1][x] = 2, 9
        pixels = brushed_plate(rows, index)
        sheet(name + '_upper', pixels[:16], None, index)
        sheet(name, pixels[16:], None, index ^ 3)

    # The horizontal rings sample row 4. Corner folds sample columns 1,5,8,7.
    edges = [[3,4,6,7,8,7,6,4,5,6,7,7,7,6,5,3] for _ in range(16)]
    edges[4] = [2,3,4,5,5,6,6,6,5,5,5,4,4,4,3,2]
    for y in (2,3,10,11,12):
        edges[y][5] = 8
    sheet('edge', edges)
    lid()


def lid():
    rows = []
    for y in range(32):
        row = []
        for x in range(32):
            r = max(abs(x-15.5),abs(y-15.5))
            sweep = x + y//2
            tone = 6
            if 13 <= sweep < 21 or 29 <= sweep < 34:
                tone = 7
            if 15 <= sweep < 18:
                tone = 8
            if r >= 11:
                tone -= 1
            if r >= 13:
                tone = (3,9,5)[int(r)-13]
            if r < 5:
                tone = 3
            if r < 4:
                tone = int(('99999997','93555537','95000047','95011147',
                            '95011147','95444447','93444437','75555554')[y-12][x-12])
            row.append(tone)
        rows.append(row)
    for x,y,n in ((12,6,3),(11,7,3),(9,11,2),(7,15,3),(21,19,3),(20,20,3)):
        rows[y][x:x+n] = [9]*n
    sheet('lid', rows)


if __name__ == '__main__':
    plates()
