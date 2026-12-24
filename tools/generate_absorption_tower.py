#!/usr/bin/env python3
"""The absorption tower: a 2 m storey on its centre block with an invisible 3 x 3 ring (the shell itself comes from absorption_tower_shell.py).
Writes loot, tags, names in three languages and the Ponder structures;
tools/generate_crafting_recipes.py writes their recipes. Run from the repository root."""
import json
from pathlib import Path
import generate_petrochemical_ponder as ponder

ROOT = Path(__file__).resolve().parents[1]
NS = 'create_kombinat'
A = ROOT / 'src/main/resources/assets' / NS
D = ROOT / 'src/main/resources/data' / NS
TEX = f'{NS}:block/absorption_tower/'
WIDTHS = {'large_absorption_tower': 48}


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent=2, ensure_ascii=False) + '\n')


def assets():
    # The storey's shell, cap, base, half pipes and block state come from absorption_tower_shell.py.
    import absorption_tower_shell
    absorption_tower_shell.textures();absorption_tower_shell.models()
    from vessel_icons import vessel
    vessel('large_absorption_tower')
    for name in WIDTHS:
        write(D / 'loot_table/blocks' / (name + '.json'), {'type': 'minecraft:block', 'pools': [{'rolls': 1,
            'entries': [{'type': 'minecraft:item', 'name': f'{NS}:{name}'}], 'conditions': [{'condition': 'minecraft:survives_explosion'}]}]})

    # The ring around a large storey draws nothing and drops nothing; breaking it breaks the storey at its centre.
    write(A / 'models/block/absorption_tower/large_absorption_tower_ring.json', {'textures': {'particle': TEX + 'shell'}})
    write(A / 'blockstates/large_absorption_tower_ring.json', {'variants': {f'facing={d}': {'model': f'{NS}:block/absorption_tower/large_absorption_tower_ring'} for d in ('north', 'east', 'south', 'west')}})

    tag = ROOT / 'src/main/resources/data/minecraft/tags/block/mineable/pickaxe.json'
    values = json.loads(tag.read_text())
    for name in (*WIDTHS, 'large_absorption_tower_ring'):
        if f'{NS}:{name}' not in values['values']: values['values'].append(f'{NS}:{name}')
    write(tag, values)


NAMES = {
    f'block.{NS}.large_absorption_tower': ('Large Absorption Tower Storey', '大型吸収塔の段', '大型吸收塔塔节'),
    f'block.{NS}.large_absorption_tower_ring': ('Large Absorption Tower Structure', '大型吸収塔構造部', '大型吸收塔结构'),
    f'item.{NS}.reactor_separator_core': ('Reaction Trays', '反応棚段', '反应塔板'),
    f'reactor.{NS}.status.column': ('Stack four to eight storeys of the same size', '同じ大きさの段を4～8段積んでください', '请堆叠4～8节相同尺寸的塔节'),
    f'jei.{NS}.absorption_tower': ('Absorption Tower', '吸収塔', '吸收塔'),
    f'jei.{NS}.note.absorption_tower': ('%s ticks, one batch per storey. Gas in at the bottom, water at the top', '%s tick、1段につき1バッチ。気体は下、水は上から', '%s tick，每节1批。气体从下、水从上进入'),
}
RETIRED = (f'jei.{NS}.nitric_absorption', f'jei.{NS}.note.nitric_absorption')
RETIRED_PREFIXES = (f'{NS}.ponder.shared.guide.absorption_trays.', f'{NS}.ponder.plant_absorption_trays.')


def names():
    for index, language in enumerate(('en_us', 'ja_jp', 'zh_cn')):
        path = A / 'lang' / (language + '.json')
        strings = json.loads(path.read_text())
        for key in list(strings):
            if key in RETIRED or key.startswith(RETIRED_PREFIXES): strings.pop(key)
        for key, text in NAMES.items(): strings[key] = text[index]
        path.write_text(json.dumps(strings, ensure_ascii=False, indent=2) + '\n')


def ring(scene, x, y, z, facing='north', part='bottom'):
    """A storey at its centre, its half pipes to {@code facing}, with the eight invisible ring cells pointing in towards it."""
    scene.block(x, y, z, f'{NS}:large_absorption_tower', facing=facing, part=part)
    for dx in (-1, 0, 1):
        for dz in (-1, 0, 1):
            if dx or dz:
                toward = ('west' if dx > 0 else 'east') if dx and dz else {(1, 0): 'west', (-1, 0): 'east', (0, 1): 'north', (0, -1): 'south'}[(dx, dz)]
                scene.block(x + dx, y, z + dz, f'{NS}:large_absorption_tower_ring', facing=toward)


def tank(scene, x, y, z):
    scene.block(x, y, z, 'create:fluid_tank', bottom='true', top='true', shape='window')


def structures():
    """Four storeys with their half pipes to the east: wash liquid out of the bottom storey, gas into the one above, spent gas out of the top
    storey, and water into the top of its centre."""
    ponder.OUT = A / 'ponder/plant'
    for name, storeys in (('large_absorption_tower', 4),):
        s = ponder.Structure(11, storeys + 4)
        for y in range(1, storeys + 1):
            ring(s, 5, y, 5, 'east', 'bottom' if y == 1 else 'inlet' if y == 2 else 'top' if y == storeys else 'middle')
        top = storeys
        s.pipe(7, 1, 5, 'east', 'west');s.pump(8, 1, 5, 'east');tank(s, 9, 1, 5)
        s.pipe(7, 2, 5, 'east', 'west');s.pump(8, 2, 5, 'west');tank(s, 9, 2, 5)
        s.pipe(7, top, 5, 'east', 'west');s.pump(8, top, 5, 'east');tank(s, 9, top, 5)
        s.block(5, top + 1, 5, 'create:fluid_pipe', up='true', down='true', north='false', south='false', east='false', west='false', waterlogged='false')
        s.pump(5, top + 2, 5, 'down')
        tank(s, 5, top + 3, 5)
        s.save(name)


if __name__ == '__main__':
    # names() writes the language files, which are edited by hand now.
    assets(); structures()
    print('Generated both absorption tower sizes: models, decks, names and Ponder structures')
