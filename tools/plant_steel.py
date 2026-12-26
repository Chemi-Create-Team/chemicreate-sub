"""Pixel layouts for the steel plant exteriors. Run after generating the machine models."""
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/create_kombinat/textures/block'
with Image.open(ROOT / 'transport/stainless_steel_pipes.png') as pipe:
    STEEL = sorted(rgb[:3] for _, rgb in pipe.convert('RGBA').getcolors() if rgb[3] == 255)


def finish(red, green, blue):
    return [tuple(c + shift * min(i, 8 - i) // 4 for c, shift in zip(rgb, (red, green, blue)))
            for i, rgb in enumerate(STEEL)]


def cladding(red=0, green=0, blue=0):
    silver = [(63, 66, 69), (92, 98, 104), (121, 128, 134), (150, 157, 162),
              (177, 182, 185), (191, 194, 196), (205, 208, 209), (218, 221, 222), (237, 239, 238)]
    return [tuple(c + shift for c, shift in zip(rgb, (red, green, blue))) for rgb in silver]


def sheet(name, size, palette, tone):
    image = Image.new('RGB', (size, size))
    image.putdata([palette[tone(x, y)] for y in range(size) for x in range(size)])
    image.save(ROOT / (name + '.png'))
    return image


def rolled(x, y, ramp):
    # Stagger the ends of narrow reflections. Each track wraps vertically.
    starts = (3, 11, 6, 1, 9, 5, 13, 7, 0, 10, 4, 14, 8, 2, 12, 6)
    start = starts[x]
    length = (4, 7, 3, 5, 6)[x % 5]
    tone = int(ramp[x])
    if (y - start) % 16 < length:
        tone += 1 if x % 3 else -1
    return tone


def panel(x, y, width=16):
    distance = min(x, width - 1 - x)
    if distance < 2:
        return (2, 6)[x] if x < 2 else (3, 1)[distance]
    if distance == 2 and y % 8 in (3, 4):
        return (8, 2)[y % 8 - 3]
    ramp = '2345566655554432' if width == 16 else '234555544332'
    return rolled(x, y, ramp)


def column():
    palette = [(36, 40, 46), (51, 57, 65), (76, 83, 92), (107, 115, 124),
               (141, 148, 156), (165, 172, 178), (199, 205, 210), (228, 233, 237), (248, 250, 251)]

    from generate_column_textures import plates
    plates()
    for part, ramp in [('steel', '2345566655554432'),
                       ('frame', '1356643223455541')]:
        sheet('fractionating_column/' + part, 16, palette,
              lambda x, y: rolled(x, y, ramp) if 1 < x < 14 else int(ramp[x]))


def stirred_tank():
    name = "stirred_tank"
    # The 3-wide tank's centre tile carries a single reflection across all three rows.
    source = Image.open(ROOT / 'tank/ammonia_separator_connected.png').convert('RGB')
    tones = dict(zip(sorted(rgb for _, rgb in source.getcolors()), (1, 2, 3, 5, 6, 7)))

    def reflection(x, v):
        # Skip the donor tank's horizontal rims; the vessel has its own rails.
        if v < 16:
            v = 7 + (v-3)*8//12
        elif 32 <= v < 48:
            v = 32 + (v-32)*8//12
        elif v >= 48:
            v -= 32
        return tones[source.getpixel((x, v))]

    # Create RECTANGLE: single/left/middle/right across and top/middle/bottom/single down.
    def face(u, v):
        col, x = divmod(u, 16)
        row, y = divmod(v, 16)
        left = col in (0, 1)
        right = col in (0, 3)
        top = row in (0, 3)
        bottom = row in (2, 3)
        distance = min(x if left else 16, 15 - x if right else 16)
        if top and y < 3:
            return (8, 6, 2)[y] - (1 if distance < 3 else 0)
        if bottom and y >= 13:
            return (2, 6, 3)[y - 13] - (1 if distance < 3 else 0)
        if col == 0:
            if distance >= 3:
                return reflection(30 + x, v)
            return panel(x, y)
        if distance < 5:
            # Segmented corner posts sit outside the continuous inner sheet.
            if y in (0, 15):
                return 4 if y == 0 else 1
            if distance == 2 and y in (3, 4, 11, 12):
                return 6 if y in (3, 11) else 2
            return (1, 4, 3, 3, 1)[distance]
        if distance == 5:
            return 5 if left else 3
        if distance == 7 and y % 8 in (3, 4):
            return 8 if y % 8 == 3 else 2
        if col == 2:
            return reflection(32 + x, v)
        return 3 if distance < 8 else 4 if distance < 11 else 5

    palette = finish(0, 3, 6)
    # Offset every vertical track independently. Adjacent rows share a sample at the seam.
    starts = (0, 9, 4, 13, 7, 2, 11, 5, 15, 3, 10, 8, 1, 12, 6, 14)
    track = (0, 4, 4, 9, 9, 9, 4, 4, 0, -4, -4, -9, -9, -9, -4, 0)

    def brushed(u, v):
        col, x = divmod(u, 16)
        row, y = divmod(v, 16)
        rgb = palette[face(u, v)]
        if (row in (0, 3) and y < 3) or (row in (2, 3) and y >= 13):
            return rgb
        if col == 0 and not 3 <= x <= 12:
            return rgb
        if col and (u < 22 or u > 57 or (u in (23, 56) and y % 8 in (3, 4))):
            return rgb
        h = v - row
        offset = starts[(x + 5*col) % 16]
        length = (24, 19, 31, 15, 26, 21, 17)[u % 7]
        delta = track[(h*16//length + offset) % 16]
        return tuple(c + delta for c in rgb)

    image = Image.new('RGB', (64, 64))
    image.putdata([brushed(x, y) for y in range(64) for x in range(64)])
    image.save(ROOT / 'tank' / (name + '_connected.png'))
    image.crop((0, 48, 16, 64)).save(ROOT / 'tank' / (name + '.png'))


if __name__ == '__main__':
    import absorption_tower_shell
    absorption_tower_shell.textures()
    column()
    stirred_tank()
