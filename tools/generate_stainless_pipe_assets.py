#!/usr/bin/env python3
"""Stainless steel pipe: Create's fluid, glass and encased pipe with the copper recoloured to stainless steel.

Geometry, blockstates and connection logic are Create's own: the blockstates point at Create's
pipe models, and StainlessPipeModels swaps Create's four pipe sprites for the stainless ones drawn
here. The original copper shading is preserved using the historical stainless pipe palette.
Create's textures are MIT licensed.
"""
from pathlib import Path
import io, json, os, sys, zipfile
from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
A = ROOT / 'src/main/resources/assets/create_kombinat'
D = ROOT / 'src/main/resources/data/create_kombinat'
NS = 'create_kombinat:'
# Copper shades matched by pixel to the stainless_steel_pipes.png sprite at 5972763a.
# Connected-only colours use the same nine shades.
SILVER = {
    0x000000: 0x3D3C39, 0x3D161E: 0x3D3C39, 0x5B2924: 0x3D3C39,
    0x793B2B: 0x5B5A56, 0x904931: 0x686763, 0x9A5038: 0x797873,
    0xA75A40: 0x878681, 0xB26247: 0x999893, 0xC26B4C: 0x999893,
    0xC87456: 0xACABA5, 0xD67B5B: 0xC5C4BE, 0xE3826C: 0xDBDAD3,
    0xFFC191: 0xDBDAD3, 0xD4577C: 0x878681, 0x668BF2: 0x878681,
}
SPRITES = ('pipes', 'pipes_connected', 'glass_fluid_pipe', 'encased_pipe')


def create_jar():
    cache = Path(os.environ.get('GRADLE_USER_HOME', Path.home() / '.gradle'))
    dist = cache / 'caches/modules-2/files-2.1/maven.modrinth/create/UjX6dr61'
    return zipfile.ZipFile(next(dist.rglob('*.jar')))


def recolour(im):
    out = im.copy()
    for y in range(im.height):
        for x in range(im.width):
            r, g, b, a = im.getpixel((x, y))
            colour = SILVER.get((r << 16) | (g << 8) | b)
            if a and colour is not None:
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
        recolour(image).save(A / f'textures/block/transport/stainless_steel_{name}.png')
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
