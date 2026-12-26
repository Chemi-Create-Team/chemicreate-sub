"""Draw one riveted sheet per flat of the octagonal column."""
from pathlib import Path
from PIL import Image

DEST = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/create_kombinat/textures/block/fractionating_column'
PLATES = ('plate', 'plate_b', 'plate_c', 'plate_d')
# Reserve the ends of the ramp for deep recesses and small polished edges.
SILVER = [(76,83,92), (107,115,124), (130,139,149), (141,148,156),
          (152,160,169), (165,172,178), (173,180,187), (182,189,195),
          (190,197,203), (199,205,210), (212,218,223), (228,233,237)]

# Short runs in rolled sheet. Adjacent rows share broad highlights, not a repeating stripe.
GLINTS = (
    ((4,2,3), (4,3,5), (6,4,2), (9,7,3), (8,8,3), (5,11,4), (6,12,2)),
    ((8,2,3), (7,3,4), (4,6,2), (4,7,4), (6,8,3), (9,12,3), (8,13,3)),
    ((5,3,4), (6,4,4), (7,5,2), (9,9,3), (7,10,4), (4,12,3), (4,13,2)),
    ((4,1,2), (4,2,3), (8,5,4), (7,6,4), (5,7,3), (6,11,5), (8,12,2)),
)


def sheet(name, rows):
    image = Image.new('RGB', (len(rows[0]), len(rows)))
    image.putdata([SILVER[v] for row in rows for v in row])
    image.save(DEST / (name + '.png'))


def plates():
    for index, name in enumerate(PLATES):
        rows = [[4,5] + [6]*12 + [5,4] for _ in range(16)]
        for y in range(1,15):
            # Irregular shoulders on the reflection, with a quiet centre.
            left = 3 + (1,2,2,1,1,0,0,0,1,1,1,2,2,1)[(y+index*3)%14]
            right = 11 + (0,0,1,1,1,0,-1,-1,0,0,1,0,0,0)[(y+index*5)%14]
            rows[y][left:right] = [7]*(right-left)
        for x,y,n in GLINTS[index]:
            rows[y][x:x+n] = [8]*n
            if n >= 4:
                rows[y][x+1:x+3] = [9,9]
        for x in (2,13):
            for y in (2,5,8,11):
                rows[y][x], rows[y+1][x] = 3, 9
        rows[0] = [5,6,7,8,8,8,9,9,8,8,8,8,7,7,6,5]
        rows[15] = [3]+[4]*14+[3]
        sheet(name, rows)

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
