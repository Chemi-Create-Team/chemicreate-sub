"""Draw one riveted sheet per flat of the octagonal column."""
from pathlib import Path
from PIL import Image

DEST = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/create_kombinat/textures/block/fractionating_column'
PLATES = ('plate', 'plate_b', 'plate_c', 'plate_d')
# Reserve the ends of the ramp for deep recesses and small polished edges.
SILVER = [(65,73,83), (87,97,108), (103,114,126), (113,124,136),
          (123,134,146), (134,145,157), (144,155,166), (156,166,176),
          (177,186,195), (196,204,212), (214,221,227), (231,236,240)]

# Two tiers per sheet. The same cross-section at every boundary allows
# independently chosen neighbour variants and either parity at the lid.
PROFILE = [4, 5, 6, 6, 7, 8, 7, 9, 8, 7, 8, 7, 6, 6, 5, 4]
# (column, start, length, tone) for interrupted vertical reflections.
STREAKS = (
    ((4,3,7,8), (5,12,6,7), (7,7,4,8), (8,12,10,9), (10,19,6,7), (11,22,5,8)),
    ((3,8,6,5), (5,4,7,9), (6,11,9,8), (7,21,4,8), (9,3,9,8), (10,14,5,9)),
    ((4,14,9,8), (5,5,4,7), (6,8,5,8), (7,15,7,8), (8,4,6,9), (9,19,8,8)),
    ((4,6,5,6), (5,17,9,9), (6,13,6,8), (7,4,5,8), (9,10,10,8), (10,22,5,7)),
)


def sheet(name, rows):
    image = Image.new('RGB', (len(rows[0]), len(rows)))
    image.putdata([SILVER[v] for row in rows for v in row])
    image.save(DEST / (name + '.png'))


def plates():
    for index, name in enumerate(PLATES):
        rows = [PROFILE.copy() for _ in range(32)]
        for x, start, length, tone in STREAKS[index]:
            for y in range(start, start + length):
                rows[y][x] = tone
        for y in (15, 16):
            rows[y] = PROFILE.copy()
        # Rivets follow the edges of the full panel, not the internal block seam.
        for x in (2, 13):
            for y in (2, 8, 13, 18, 23, 28):
                rows[y][x], rows[y+1][x] = 3, 8
        sheet(name + '_upper', rows[:16])
        sheet(name, rows[16:])

    # The horizontal rings sample row 4. Corner folds sample columns 1,5,8,7.
    edges = [[3,4,6,7,8,7,6,4,5,6,7,7,7,6,5,3] for _ in range(16)]
    edges[4] = [4,4,5,6,6,7,7,7,7,7,7,6,6,5,5,4]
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
            tone = 7 if r < 10 else 6
            if r >= 13:
                tone = (4,9,6)[int(r)-13]
            if r < 5:
                tone = 3
            if r < 4:
                tone = int(('99999997','93555537','95000047','95011147',
                            '95011147','95444447','93444437','75555554')[y-12][x-12])
            row.append(tone)
        rows.append(row)
    for x,y,n in ((9,6,5),(10,7,7),(15,8,4),(20,10,3),(6,13,3),
                  (7,14,3),(22,16,3),(21,17,4),(13,22,5),(11,23,4),(17,25,4)):
        rows[y][x:x+n] = [8]*n
    sheet('lid', rows)


if __name__ == '__main__':
    plates()
