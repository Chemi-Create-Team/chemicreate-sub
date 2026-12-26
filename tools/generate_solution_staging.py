#!/usr/bin/env python3
"""Staged thermal processing of aqueous solutions: evaporate (heated, ~100-150 C) -> solid hydrate/crystals remain,
dehydrate / partly decompose (heated, ~150-500 C) -> basic salt + gas, calcine (superheated, 700 C+) -> oxide + gas.
Writes the pressure_reaction recipes, the powder manifest entries and the three lang files; run after the other generators
(it replaces the one-step iron sulfate recipe)."""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
NS = 'create_kombinat:'
RECIPES = ROOT / 'src/main/resources/data/create_kombinat/recipe/pressure_reaction'
LANG = ROOT / 'src/main/resources/assets/create_kombinat/lang'
MANIFEST = ROOT / 'tools/powder_items.json'

# item: (colour, English, Japanese, Chinese)
ITEMS = {
    'iron_sulfate_hydrate': ((150, 190, 130), 'Iron Sulfate Hydrate', '硫酸鉄水和物', '硫酸亚铁水合物'),
}
REASON = 'Solid left when its solution is boiled down; heated further it dehydrates and decomposes.'

# solution: (mB per batch, solid left behind, steam kg). Only solutions with a non-volatile solute leave a solid; acids,
# organics, and hypochlorite are left alone.
EVAPORATION = {
    'iron_sulfate_solution': (500, 'iron_sulfate_hydrate', 400),
    'brine': (250, 'salt', 200),
    'wastewater': (1000, 'treatment_sludge', 800),
    'neutralized_wastewater': (1000, 'treatment_sludge', 800),
}


def fluid(name, amount):
    return {'type': 'neoforge:single', 'amount': amount, 'fluid': NS + name}


def item(name):
    return {'item': NS + name}


def out_item(name, count=1):
    return {'id': name if ':' in name else NS + name, **({'count': count} if count > 1 else {})}


STEAM_MB_PER_KG = 1335  # steam counts like every gas: a litre per mB, so a kilogram of water is 1335 mB (Steam.mb in the code)


def out_fluid(name, amount):
    if name == 'steam':  # steam is water at a raised temperature, not a registered fluid; amounts here are kilograms
        return {'id': 'minecraft:water', 'amount': amount * STEAM_MB_PER_KG,
                'components': {NS + 'temperature_k': 573.15, NS + 'pressure_pa': 101325}}
    return {'id': NS + name, 'amount': amount}


def write(name, heat, ingredients, results, **options):
    recipe = {'type': NS + 'pressure_reaction', 'heat_requirement': heat, **options, 'ingredients': ingredients, 'results': results}
    (RECIPES / (name + '.json')).write_text(json.dumps(recipe, indent=2) + '\n')


def recipes():
    for solution, (amount, solid, steam) in EVAPORATION.items():
        write(solution.removesuffix('_solution').removesuffix('_liquor') + '_evaporation', 'heated',
              [fluid(solution, amount)], [out_item(solid), out_fluid('steam', steam)])
    write('iron_oxide_red_from_iron_sulfate', 'superheated', [item('iron_sulfate_hydrate'), item('iron_sulfate_hydrate')],
          [out_item('iron_oxide_red'), out_fluid('sulfur_dioxide', 250), out_fluid('sulfur_trioxide', 250)])


def manifest():
    data = json.loads(MANIFEST.read_text())
    for name, (colour, *_) in ITEMS.items():
        data['powders'][name] = {'colour': list(colour), 'reason': REASON}
    MANIFEST.write_text(json.dumps(data, indent=2) + '\n')


def lang():
    for index, code in enumerate(('en_us', 'ja_jp', 'zh_cn'), start=1):
        path = LANG / (code + '.json')
        data = json.loads(path.read_text(encoding='utf-8'))
        for name, info in ITEMS.items():
            data['item.' + NS.rstrip(':') + '.' + name] = info[index]
        path.write_text(json.dumps(data, indent=2, ensure_ascii=False) + '\n', encoding='utf-8')


if __name__ == '__main__':
    recipes(); manifest(); lang()
    print(len(EVAPORATION), 'evaporation recipes,', len(ITEMS), 'items')
