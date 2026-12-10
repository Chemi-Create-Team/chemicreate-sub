#!/usr/bin/env python3
"""Stainless steel and titanium blocks: textures, models, loot, recipes, tags, their Sable mass and translations. Run from the repository root.

Stainless steel is a bright, brushed plate in a darker frame with four bolts; titanium a grid of four darker blue-grey plates
welded edge to edge. In Create: Deep Seas both are pressure hulls (compat/deepseas);
in Sable the titanium block weighs what titanium does, about 57% of iron, and the stainless one as much as iron."""
import json, sys
from PIL import Image
sys.path.insert(0, 'tools')
from minecraft_style import grain
from generate_reactor_assets import A, D, NS, write

BLOCKS = {
    'stainless_steel_block': ('stainless_steel', 'c:ingots/stainless_steel', 4.0, ('Block of Stainless Steel', 'ステンレス鋼ブロック', '不锈钢块')),
    'titanium_block': ('titanium', 'c:ingots/titanium', 2.3, ('Block of Titanium', 'チタンブロック', '钛块')),
}


def shade(color, value=0):
    return tuple(max(0, min(255, c + value)) for c in color) + (255,)


def stainless(x, y):
    edge = x in (0, 15) or y in (0, 15)
    frame = x in (1, 14) or y in (1, 14)
    if edge: return shade((112, 118, 126), -6 if x == 15 or y == 15 else 0)
    if (x, y) in ((2, 2), (13, 2), (2, 13), (13, 13)): return shade((236, 240, 244))
    if frame: return shade((150, 157, 166), 12 if x == 1 or y == 1 else -10)
    # Brushed: faint horizontal streaks.
    return shade((196, 203, 210), (6 if y % 3 == 0 else -4 if y % 5 == 0 else 0) + grain('stainless_block', x, y, 1))


def titanium(x, y):
    edge = x in (0, 15) or y in (0, 15)
    seam = x in (7, 8) or y in (7, 8)
    if edge: return shade((70, 76, 88), -6 if x == 15 or y == 15 else 0)
    if seam: return shade((92, 98, 110) if x in (7, 8) and y in (7, 8) or (x + y) % 2 else (84, 90, 102))
    lx, ly = x % 8, y % 8
    light = 14 if lx == 1 or ly == 1 else -12 if lx == 6 or ly == 6 else 0
    return shade((132, 140, 154), light + grain('titanium_block', x, y, 2))


def textures(selected=None):
    for name, pixel in (('stainless_steel_block', stainless), ('titanium_block', titanium)):
        if selected and name not in selected: continue
        im = Image.new('RGBA', (16, 16)); p = im.load()
        for y in range(16):
            for x in range(16): p[x, y] = pixel(x, y)
        im.save(A / f'textures/block/{name}.png')


def tag(path, values):
    path = D.parent / path
    data = json.loads(path.read_text()) if path.exists() else {'replace': False, 'values': []}
    data['values'] = list(dict.fromkeys(data['values'] + values)); write(path, data)


def data(selected=None):
    for name, (metal, ingot, mass, _) in BLOCKS.items():
        if selected and name not in selected: continue
        write(A / f'models/block/{name}.json', {'parent': 'minecraft:block/cube_all', 'textures': {'all': NS + f'block/{name}'}})
        write(A / f'blockstates/{name}.json', {'variants': {'': {'model': NS + f'block/{name}'}}})
        write(A / f'models/item/{name}.json', {'parent': NS + f'block/{name}'})
        write(D / f'loot_table/blocks/{name}.json', {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': NS + name}],
                                                                                         'conditions': [{'condition': 'minecraft:survives_explosion'}]}]})
        write(D / f'recipe/{name}.json', {'type': 'minecraft:crafting_shaped', 'category': 'building', 'pattern': ['III', 'III', 'III'], 'key': {'I': {'tag': ingot}},
                                          'result': {'id': NS + name, 'count': 1}})
        ingot_id = NS + metal + '_ingot'
        write(D / f'recipe/{metal}_ingot_from_{name}.json', {'type': 'minecraft:crafting_shapeless', 'category': 'misc', 'ingredients': [{'item': NS + name}],
                                                             'result': {'id': ingot_id, 'count': 9}})
        for kind in ('block', 'item'):
            tag(f'c/tags/{kind}/storage_blocks/{metal}.json', [NS + name]); tag(f'c/tags/{kind}/storage_blocks.json', [f'#c:storage_blocks/{metal}'])
        # Sable reads this when installed; without it the folder is unused data.
        write(D / f'physics_block_properties/{name}.json', {'selector': NS + name, 'priority': 1001, 'properties': {'sable:mass': mass}})
    ids = [NS + name for name in BLOCKS if not selected or name in selected]
    tag('minecraft/tags/block/mineable/pickaxe.json', ids)
    tag('minecraft/tags/block/needs_iron_tool.json', ids)
    tag('minecraft/tags/block/beacon_base_blocks.json', ids)


def translations(selected=None):
    for language, index in (('en_us', 0), ('ja_jp', 1), ('zh_cn', 2)):
        path = A / 'lang' / f'{language}.json'; raw = path.read_bytes().decode('utf8'); nl = '\r\n' if '\r\n' in raw else '\n'; strings = json.loads(raw)
        for name, (*_, names) in BLOCKS.items():
            if not selected or name in selected: strings[f'block.create_refinery_n_reactors.{name}'] = names[index]
        path.write_bytes((json.dumps(strings, ensure_ascii=False, indent=2).replace('\n', nl) + nl).encode('utf8'))


if __name__ == '__main__':
    textures(); data(); translations()
    print('Generated the stainless steel and titanium blocks')
