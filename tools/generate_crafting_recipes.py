#!/usr/bin/env python3
"""Crafting recipes of the plant equipment, in three tiers (docs/reports/crafting-recipe-review.md).

- Basic: crafting table, no refined metal. Empty since the fluid-handling machines became stainless steel; the metals up to stainless steel
  come from Create's basin.
- Middle: crafting table with this mod's materials, the six metals and stainless steel.
- Advanced: Create's mechanical crafter, 5 x 5, 7 x 7 or 9 x 3.

The nuclear reactor and the gantry crane are left out. This script is the only writer of these recipe files.
"""
import json
from pathlib import Path

NS = 'create_kombinat:'
R = Path(__file__).resolve().parents[1] / 'src/main/resources/data/create_kombinat/recipe'


def item(id): return {'item': id if ':' in id else NS + id}
def tag(id): return {'tag': id}


STEEL = item('stainless_steel_block'); STAINLESS_INGOT = tag('c:ingots/stainless_steel'); STAINLESS = tag('c:plates/stainless_steel'); PRECISION = item('create:precision_mechanism')
TUBE = item('create:electron_tube'); GASKET = item('synthetic_rubber_sheet'); BARS = item('minecraft:iron_bars'); IRON_SHEET = item('create:iron_sheet')
AL = tag('c:ingots/aluminum')
CR = item('ferrochrome')

BASIC = {}
MIDDLE = {
    # Stainless tray storeys with sight glasses.
    'large_absorption_tower': (['SSS', 'G G', 'SSS'], {'S': STAINLESS, 'G': item('minecraft:glass')}, 1),
    'centrifugal_compressor': (['THT', 'GCG', 'TP '], {'T': STEEL, 'H': item('create:shaft'), 'G': GASKET, 'C': item('create:brass_casing'), 'P': PRECISION}, 1),
    # Aluminium fins on copper tubes.
    # Aluminium fins on copper tubes, as in real fin-fan coolers.
    'closed_cooling_tower_layer': (['ACA', 'CPC', 'ACA'], {'A': tag('c:plates/stainless_steel'), 'C': tag('c:plates/copper'), 'P': item('create:fluid_pipe')}, 1),
    'open_cooling_tower_layer': (['ACA', 'CPC', 'ACA'], {'A': tag('c:plates/stainless_steel'), 'C': BARS, 'P': item('create:fluid_pipe')}, 1),
    # A bundle of stainless tubes in a stainless shell, with a copper sheet tube-sheet between them.
    'fluid_heat_exchanger': (['SPS', 'PCP', 'SPS'], {'S': STAINLESS, 'P': item('stainless_steel_pipe'), 'C': item('create:copper_sheet')}, 1),
    # A gas tank's shell in a steel container frame.
    # An industrial resin body with a precision mechanism and a brass sheet for the actuator; the panel is a brass-framed board around a tube, a precision mechanism and a sight glass.
    'smart_control_pipe': ([' M ', 'BRB', ' P '], {'M': PRECISION, 'B': item('create:brass_sheet'), 'R': item('minecraft:redstone'), 'P': item('create:fluid_pipe')}, 1),
    'instrument_panel': (['BBB', 'GMT', 'IR '], {'B': item('create:brass_sheet'), 'G': item('minecraft:glass_pane'), 'M': PRECISION, 'T': TUBE, 'I': item('create:brass_ingot'), 'R': item('minecraft:redstone')}, 1),
    'pressure_reducing_valve': ([' B ', 'PVP', ' S '], {'B': item('create:brass_sheet'), 'P': item('stainless_steel_pipe'), 'V': item('create:fluid_valve'), 'S': STAINLESS}, 1),
    'gas_liquid_separator': (['SPS', 'PTP', 'SPS'], {'S': STAINLESS, 'P': item('create:fluid_pipe'), 'T': item('create:fluid_tank')}, 1),
    'reaction_tower': (['SFS', 'GMG', 'SFS'], {'S': STAINLESS, 'F': item('minecraft:furnace'), 'G': item('minecraft:glass_pane'), 'M': STAINLESS_INGOT}, 1),
    # The two tall process shells share the same corrosion-resistant structural recipe.
    'reactor_separator_core': (['SBS', 'BBB', 'SBS'], {'S': STAINLESS, 'B': BARS}, 1),
    'fractionating_column': (['SSS', 'ITI', 'SSS'], {'S': STAINLESS, 'I': BARS, 'T': item('create:fluid_tank')}, 2),
    'cracking_catalyst': (['Q Q', 'AIA', 'Q Q'], {'Q': item('minecraft:amethyst_shard'), 'A': AL, 'I': item('iron_catalyst')}, 1),
    'hydrotreating_catalyst': ([' M ', 'AIA', ' N '], {'M': item('iron_oxide_red'), 'A': item('iron_oxide_red'), 'I': item('iron_catalyst'), 'N': item('iron_oxide_red')}, 1),
    'hydrocracking_catalyst': ([' M ', 'NHN', ' Q '], {'M': item('zeolite'), 'N': item('zeolite'), 'H': item('hydrotreating_catalyst'), 'Q': item('minecraft:amethyst_shard')}, 1),
    'cobalt_ft_catalyst_core': ([' F ', 'BCB', ' F '], {'C': item('hydrotreating_catalyst'), 'F': STAINLESS, 'B': item('cobalt')}, 1),
    'polymerization_catalyst': ([' C ', 'CIC', ' C '], {'C': item('chromium_oxide'), 'I': item('iron_catalyst')}, 1),
    'high_pressure_turbine_casing': (['SCS', 'MIM', 'SCS'], {'S': STEEL, 'C': CR, 'M': STAINLESS_INGOT, 'I': IRON_SHEET}, 4),
    'low_pressure_turbine_casing': (['SIS', 'IAI', 'SIS'], {'S': STAINLESS, 'I': item('minecraft:iron_ingot'), 'A': item('create:andesite_alloy')}, 4),
    'low_pressure_turbine_end': (['C C', ' S ', 'C C'], {'C': STAINLESS, 'S': item('create:shaft')}, 2),
    'tarbin_end': ([' C ', 'CSC', ' C '], {'C': STAINLESS, 'S': item('create:shaft')}, 2),
}
ADVANCED = {
    'reciprocating_compressor': (["IGITHTIGI", "SUSGCGSUS", "IGITPTIGI"], {'I': item('minecraft:iron_ingot'), 'G': GASKET, 'S': STAINLESS, 'U': item('create:copper_casing'), 'T': item('stainless_steel_sheet'), 'H': item('create:shaft'), 'C': item('create:brass_casing'), 'P': item('create:large_cogwheel')}, 1),
    'large_flywheel': ([' SSS ', 'SIIIS', 'SIFIS', 'SIIIS', ' SSS '], {'S': IRON_SHEET, 'I': STEEL, 'F': item('create:flywheel')}, 1),
    'high_pressure_turbine_blade': (['  N  ', ' NCN ', 'NCACN', ' NCN ', '  N  '], {'N': STAINLESS_INGOT, 'C': CR, 'A': item('create:andesite_alloy')}, 6),
    'cooling_fan': ([' AAA ', 'AHPHA', 'APFPA', 'AHPHA', ' AAA '], {'A': AL, 'H': item('create:shaft'), 'P': item('create:propeller'), 'F': item('create:encased_fan')}, 1),
}


def write(name, data):
    path = R / f'{name}.json'
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2, ensure_ascii=False) + '\n', encoding='utf-8')


def steelmaking():
    (R / 'sequenced_assembly/industrial_steel_stock.json').unlink(missing_ok=True)
    (R / 'sequenced_assembly/industrial_iron_block.json').unlink(missing_ok=True)
    from generate_carbon_steel import recipes as carbon_steel_recipes
    carbon_steel_recipes()
    create_recipes = R.parents[1] / 'create/recipe'
    for name in ('industrial_iron_block_from_ingots_iron_stonecutting',
                 'weathered_iron_block_from_ingots_iron_stonecutting'):
        path = create_recipes / f'{name}.json'
        path.unlink(missing_ok=True)


def check(recipes):
    for name, (pattern, key, _) in recipes.items():
        assert len({len(row) for row in pattern}) == 1, name
        assert set(''.join(pattern)) - {' '} == set(key), name


def main():
    for tier in (BASIC, MIDDLE, ADVANCED): check(tier)
    assert not set(BASIC) & set(MIDDLE) and not set(MIDDLE) & set(ADVANCED) and not set(BASIC) & set(ADVANCED)
    metals = [AL, CR, STAINLESS_INGOT, STAINLESS]
    for name, (_, key, _) in BASIC.items(): assert not any(value in metals for value in key.values()), f'{name} is needed to refine the metals'
    for name, (pattern, key, count) in {**BASIC, **MIDDLE}.items():
        write(name, {'type': 'minecraft:crafting_shaped', 'category': 'misc', 'pattern': pattern, 'key': key, 'result': {'id': NS + name, 'count': count}})
    for name, (pattern, key, count) in ADVANCED.items():
        write(name, {'type': 'create:mechanical_crafting', 'accept_mirrored': True, 'category': 'misc', 'pattern': pattern, 'key': key,
                     'result': {'id': NS + name, 'count': count}, 'show_notification': True})
    (R / 'reciprocating_cylinder.json').unlink(missing_ok=True)
    steelmaking()
    print(f'Wrote {len(BASIC)} basic, {len(MIDDLE)} middle and {len(ADVANCED)} mechanical crafting recipes')


if __name__ == '__main__':
    main()
