#!/usr/bin/env python3
"""Stainless steel pipe: Create's fluid, glass and encased pipe with the copper recoloured to stainless steel.

Geometry, blockstates and connection logic are Create's own: the blockstates point at Create's
pipe models, and StainlessPipeModels swaps Create's four pipe sprites for the stainless ones drawn
here. The side strips and connected runs share a warm silver finish.
Create's textures are MIT licensed.
"""
from pathlib import Path
import io, json, os, sys, zipfile
from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
A = ROOT / 'src/main/resources/assets/create_kombinat'
D = ROOT / 'src/main/resources/data/create_kombinat'
NS = 'create_kombinat:'
# One shared warm-silver scale for all variants. Match by source colour rather
# than rank within a sprite: the glass fitting only uses six of these tones.
SILVER = {
    0x000000: 0x3D3C39, 0x3D161E: 0x353432, 0x5B2924: 0x454440,
    0x793B2B: 0x5B5A56, 0x904931: 0x6B6A66, 0x9A5038: 0x797873,
    0xA75A40: 0x898883, 0xB26247: 0x999893, 0xC26B4C: 0xA7A6A0,
    0xC87456: 0xB6B5AF, 0xD67B5B: 0xC5C4BE, 0xE3826C: 0xDBDAD3,
    0xFFC191: 0xE6E5DD, 0xD4577C: 0x898883,
}
SPRITES = ('pipes', 'pipes_connected', 'glass_fluid_pipe', 'encased_pipe')


def create_jar():
    cache = Path(os.environ.get('GRADLE_USER_HOME', Path.home() / '.gradle'))
    dist = cache / 'caches/modules-2/files-2.1/maven.modrinth/create/UjX6dr61'
    return zipfile.ZipFile(next(dist.rglob('*.jar')))


def recolour(im, name):
    # Longitudinal satin finish. Equal shoulders keep the tube continuous
    # across rotated or mirrored UVs. The centre catches a narrow reflection.
    side = (0x888782, 0xA5A49E, 0xC1C0BA, 0xDEDDD6, 0xDEDDD6, 0xC1C0BA, 0xA5A49E, 0x888782)
    out = im.copy()
    for y in range(im.height):
        for x in range(im.width):
            r, g, b, a = im.getpixel((x, y))
            if not a:
                continue
            colour = SILVER.get((r << 16) | (g << 8) | b)
            if name == 'pipes' and x < 8 and y < 16:
                colour = side[x]
                if (x == 3 and 3 <= y <= 7) or (x == 4 and 10 <= y <= 13):
                    colour = 0xE6E5DD
                if (x == 1 and 9 <= y <= 12) or (x == 6 and 2 <= y <= 5):
                    colour = 0xADACA6
            elif name == 'pipes' and 2 <= x < 12 and 22 <= y < 32:
                # Junction cover, recessed rim and four bolt heads.
                u, v = x - 2, y - 22
                if u in (1, 8) and v in (1, 8):
                    colour = 0xD4D3CC
                elif u in (0, 9) or v in (0, 9):
                    colour = 0xB6B5AF if u == 0 or v == 0 else 0x999893
                elif u in (1, 8) or v in (1, 8):
                    colour = 0x797873 if u == 1 or v == 1 else 0x6B6A66
                else:
                    colour = (0xA7A6A0, 0x999893, 0x999893, 0x999893, 0x92918C, 0x898883)[v - 2]
            elif name == 'pipes_connected' and x >= 16 and y < 16:
                # Mirror the same highlight around the four elbow orientations.
                u, v = min(x - 16, 31 - x), min(y, 15 - y)
                colour = 0x62615E if u == v == 7 else side[min(u, v)]
            elif name == 'pipes_connected' and 16 <= y < 24 and x < 16:
                colour = side[x if x < 8 else y - 16]
            if colour is not None:
                out.putpixel((x, y), (*colour.to_bytes(3, 'big'), a))
    return out


def write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text((json.dumps(data, ensure_ascii=False, indent=2) + '\n').replace('\n', '\r\n'), encoding='utf-8', newline='')


def loot(name, drop):
    write(D / f'loot_table/blocks/{name}.json', {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'bonus_rolls': 0,
          'entries': [{'type': 'minecraft:item', 'name': NS + drop}], 'conditions': [{'condition': 'minecraft:survives_explosion'}]}]})


if __name__ == '__main__':
    jar = create_jar()
    for name in SPRITES:
        image = Image.open(io.BytesIO(jar.read(f'assets/create/textures/block/{name}.png'))).convert('RGBA')
        recolour(image, name).save(A / f'textures/block/transport/stainless_steel_{name}.png')
    if '--textures-only' in sys.argv:
        sys.exit(0)
    write(A / 'blockstates/stainless_steel_pipe.json', json.loads(jar.read('assets/create/blockstates/fluid_pipe.json')))
    write(A / 'blockstates/stainless_steel_encased_pipe.json', json.loads(jar.read('assets/create/blockstates/encased_fluid_pipe.json')))
    write(A / 'blockstates/stainless_steel_glass_pipe.json', json.loads(jar.read('assets/create/blockstates/glass_fluid_pipe.json')))
    write(A / 'models/item/stainless_steel_pipe.json', {'parent': 'create:block/fluid_pipe/item',
          'textures': {'1': NS + 'block/transport/stainless_steel_pipes', 'particle': NS + 'block/transport/stainless_steel_pipes'}})
    # Create's horizontal fluid pipe recipe with stainless steel in place of copper. The vertical one would take the grid of Create's chute.
    write(D / 'recipe/stainless_steel_pipe.json', {'type': 'minecraft:crafting_shaped', 'category': 'misc', 'key': {'C': {'tag': 'c:ingots/stainless_steel'}, 'S': {'tag': 'c:plates/stainless_steel'}},
          'pattern': ['SCS'], 'result': {'count': 4, 'id': NS + 'stainless_steel_pipe'}})
    # Straight pipe: Create's two opaque models of a pipe open on exactly the two ends of each axis.
    write(A / 'blockstates/stainless_steel_straight_pipe.json', {'multipart': [{'apply': {'model': f'create:block/fluid_pipe/{model}'}, 'when': {'axis': axis}}
          for axis, models in (('x', ('lr_y', 'lr_z')), ('y', ('ud_x', 'ud_z')), ('z', ('lr_x', 'ud_y'))) for model in models]})
    loot('stainless_steel_pipe', 'stainless_steel_pipe')
    loot('stainless_steel_encased_pipe', 'stainless_steel_pipe')
    loot('stainless_steel_glass_pipe', 'stainless_steel_pipe')
    loot('stainless_steel_straight_pipe', 'stainless_steel_straight_pipe')
    print('Generated stainless steel pipe textures, blockstates, models, recipes and loot tables')
