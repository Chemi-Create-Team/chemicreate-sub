"""Pixel layouts for the steel plant exteriors. Run after generating the machine models."""
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/create_kombinat/textures/block'
with Image.open(ROOT / 'transport/stainless_steel_pipes.png') as pipe:
    STEEL = sorted(rgb[:3] for _, rgb in pipe.convert('RGBA').getcolors() if rgb[3] == 255)


def finish(red, green, blue):
    # Retain the pipe's shadows and specular colour across all four finishes.
    return [tuple(c + shift * min(i, 8 - i) // 4 for c, shift in zip(rgb, (red, green, blue)))
            for i, rgb in enumerate(STEEL)]


def sheet(name, size, palette, tone):
    image = Image.new('RGB', (size, size))
    image.putdata([palette[tone(x, y)] for y in range(size) for x in range(size)])
    image.save(ROOT / (name + '.png'))
    return image


def jacket(x, y):
    if y in (0, 15):
        return 2 if y else (8 if 3 <= x <= 9 else 7)
    if x in (1, 14) and y in (2, 3, 12, 13):
        return 1 if y in (2, 12) else 8
    if (x == 4 and 4 <= y <= 8) or (x == 10 and y in (9, 10)):
        return 6
    return int('3755667776655542'[x])


def column():
    palette = finish(9, 6, 3)
    sheet('fractionating_column/plate', 16, palette, jacket)
    for part, ramp in [('edge', '1467544323456751'), ('steel', '1355667766554431'),
                       ('frame', '1356654224566541')]:
        sheet('fractionating_column/' + part, 16, palette,
              lambda x, y: int(ramp[x]) + (1 if y == 0 else -1 if y == 15 else 0))


def vessel(name, pressure):
    # Create RECTANGLE: single/left/middle/right across and top/middle/bottom/single down.
    def face(u, v):
        col, x = divmod(u, 16)
        row, y = divmod(v, 16)
        left = col in (0, 1)
        right = col in (0, 3)
        top = row in (0, 3)
        bottom = row in (2, 3)
        if pressure and (y < 2 or y >= 14):
            if x in (3, 11) and y < 2:
                return (0, 8)[y]
            return (3, 4, 7, 1)[y if y < 2 else y - 12]
        if not pressure:
            if top and y < 3:
                return (8 if 4 <= x <= 9 else 7, 5, 2)[y]
            if bottom and y >= 13:
                return (6, 3, 1)[y - 13]
        if left and x < 2:
            return (1, 5)[x]
        if right and x >= 14:
            return (3, 1)[x - 14]

        # Match the inside edges of the connected tiles, even on wide tanks.
        if pressure:
            ramps = ('2334555544443332', '2333444455554444',
                     '4444555444444444', '4444444444333332')
        else:
            ramps = ('3345567766554433', '3344555566677766',
                     '6666777766666666', '6666555555444433')
        tone = int(ramps[col][x])
        if x == 5 and 5 <= y <= 8:
            return tone + 1
        if x == 11 and y in (10, 11):
            return tone - 1
        return tone

    palette = finish(-8, -5, 0) if pressure else finish(0, 3, 6)
    image = sheet('tank/' + name + '_connected', 64, palette, face)
    image.crop((0, 48, 16, 64)).save(ROOT / 'tank' / (name + '.png'))


if __name__ == '__main__':
    import absorption_tower_shell
    absorption_tower_shell.textures()
    column()
    vessel('reaction_tower', True)
    vessel('stirred_tank', False)
