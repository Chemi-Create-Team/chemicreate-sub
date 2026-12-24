"""Pixel layouts for the steel plant exteriors. Run after generating the machine models."""
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/create_kombinat/textures/block'
with Image.open(ROOT / 'transport/stainless_steel_pipes.png') as pipe:
    STEEL = sorted(rgb[:3] for _, rgb in pipe.convert('RGBA').getcolors() if rgb[3] == 255)


def sheet(name, size, tone):
    image = Image.new('RGB', (size, size))
    image.putdata([STEEL[tone(x, y)] for y in range(size) for x in range(size)])
    image.save(ROOT / (name + '.png'))
    return image


def jacket(x, y):
    # Standing seam on the insulated face, with the reflection stepping across two sheets.
    if x in (0, 15):
        return 8 if x == 0 else 4
    if y in (1, 14):
        return 6 if y == 1 else 5
    return int('6677887766655667'[(x + (y + 1) // 6) % 16])


def column():
    sheet('fractionating_column/plate', 16, jacket)
    for part, ramp in [('edge', '3467544323445653'), ('steel', '4567766556677654'),
                       ('frame', '3456654445666543')]:
        sheet('fractionating_column/' + part, 16,
              lambda x, y: int(ramp[x]) + (1 if y in (0, 2) else -1 if y == 15 else 0))


def vessel(name, pressure):
    # Create RECTANGLE: single/left/middle/right across and top/middle/bottom/single down.
    def face(u, v):
        col, x = divmod(u, 16)
        row, y = divmod(v, 16)
        left = col in (0, 1)
        right = col in (0, 3)
        top = row in (0, 3)
        bottom = row in (2, 3)
        if left and x < 2:
            return (2, 6)[x]
        if right and x >= 14:
            return (3, 1)[x - 14]
        if pressure:
            # A dark double shoulder around each joint, with flush bolt heads.
            if y < 3 or y >= 13:
                if x in (3, 11) and y in (0, 1):
                    return 1 if y == 0 else 7
                return (3, 4, 1, 6, 4, 2)[y if y < 3 else y - 10]
            if x in (0, 15):
                return 5 if x == 0 else 2
            return int('3445544333444432'[(x + y // 6) % 16])
        if top and y < 3:
            return (7, 5, 3)[y]
        if bottom and y >= 13:
            return (6, 4, 2)[y - 13]
        # Broad highlights follow the curve, continuous through vertically repeated cells.
        distance = (x + max(0, col - 1) * 16 + min(y, 15 - y) // 3) % 24
        return int('445556677766555544455554'[distance])

    image = sheet('tank/' + name + '_connected', 64, face)
    image.crop((0, 48, 16, 64)).save(ROOT / 'tank' / (name + '.png'))


if __name__ == '__main__':
    import absorption_tower_shell
    absorption_tower_shell.textures()
    column()
    vessel('reaction_tower', True)
    vessel('stirred_tank', False)
