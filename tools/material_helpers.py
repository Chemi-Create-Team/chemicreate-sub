import json
from pathlib import Path
from PIL import Image
from minecraft_style import grain
from generate_reactor_assets import A, D, NS, write

REACTION_HEAT = json.loads((Path(__file__).resolve().parent / 'data/reaction_heat.json').read_text(encoding='utf-8'))


def shade(color, v):
    return tuple(max(0, min(255, round(c * (1 + v / 100)))) for c in color) + (255,)


def icon(name, rows, light, base, edge=-38, speckle=None, rough=1.2):
    """Fills a row mask with a material lit from the upper left; the outline is darker and speckles mark grains or inclusions."""
    im = Image.new('RGBA', (16, 16), (0, 0, 0, 0)); p = im.load()
    inside = {(x, y) for y, (a, b) in rows.items() for x in range(a, b + 1)}
    for x, y in inside:
        v = light(x, y) + grain(name, x, y, rough)
        if any((x + dx, y + dy) not in inside for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))): v = edge if (x + 1, y) not in inside or (x, y + 1) not in inside else v + 10
        color = base
        if speckle:
            for test, tone in speckle:
                if test(x, y): color = tone
        p[x, y] = shade(color, v)
    return im


PILE = {5: (7, 8), 6: (6, 9), 7: (5, 10), 8: (4, 11), 9: (3, 12), 10: (2, 13), 11: (2, 13), 12: (1, 14), 13: (1, 14)}

def pile(x, y): return 18 - (x - 4) * 3 - (y - 5) * 3 if y < 9 else -(x - 7) * 3 - (y - 9) * 4



def granules(seed): return lambda x, y: (x * 7 + y * 13 + seed) % 11 == 0


def full_cube(texture, cull=True):
    return {'from': [0, 0, 0], 'to': [16, 16, 16], 'faces': {f: {'texture': texture, **({'cullface': f} if cull else {})} for f in ('down', 'up', 'north', 'south', 'west', 'east')}}


def loot(id):
    write(D / 'loot_table/blocks' / f'{id}.json', {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': NS + id}], 'conditions': [{'condition': 'minecraft:survives_explosion'}]}]})


def tag(path, values):
    path = D.parent / path
    data = json.loads(path.read_text()) if path.exists() else {'replace': False, 'values': []}
    data['values'] = list(dict.fromkeys(data['values'] + values)); write(path, data)


def deep_layer(feature, count, low, high):
    """Continues a deep ore below Y -64 in a world made deeper by another mod, at the tries per 16 blocks of its vanilla range; empty in a vanilla-depth world."""
    write(D / 'worldgen/placed_feature' / f'{feature}_deep.json', {'feature': NS + feature, 'placement': [
        {'type': NS + 'deep_layer', 'min_inclusive': {'above_bottom': 8}, 'max_inclusive': {'absolute': -64}, 'per_16_blocks': round(count * 16 / (high - low + 1), 2)},
        {'type': 'minecraft:in_square'}, {'type': 'minecraft:biome'}]})
    return [NS + feature, NS + f'{feature}_deep']


def fluid(id, amount): return {'type': 'neoforge:single', 'amount': amount, 'fluid': id}


def fluid_out(id, amount): return {'amount': amount, 'id': id}


def item(id, count=1, chance=None):
    out = {'id': id}
    if count > 1: out['count'] = count
    if chance is not None: out['chance'] = chance
    return out


def plant(s, x, y, z, kind, sections, burners=()):
    """A reaction-plant vessel starting at y, with its motor and any Blaze Burners in the plinth below."""
    s.reactor(x, y, z, kind, sections, burners)


def receiver(s, x, y, z):
    s.block(x, y, z, 'create:fluid_tank', bottom='true', top='false', shape='plain'); s.block(x, y + 1, z, 'create:fluid_tank', bottom='false', top='true', shape='plain')
