#!/usr/bin/env python3
"""Ores of the seven engineering metals: ore and mineral textures, models, loot, tags, worldgen, the stirred-reactor reactions from
ore to oxide and metal, and translations. Run from the repository root."""
import json, sys
sys.path.insert(0, 'tools')
from powder_assets import write_powder_item
from generate_reactor_assets import A, D, NS, write
from generate_uranium_assets import full_cube, tag, item, fluid, fluid_out, deep_layer

# Ore: (worldgen size, count, lowest y, highest y, names en/ja/zh of ore and mineral).
ORES = {
    'bauxite': (12, 4, 32, 112, ('Bauxite Ore', 'ボーキサイト鉱石', '铝土矿石'), ('Bauxite', 'ボーキサイト', '铝土矿')),
    'ilmenite': (6, 3, -56, 16, ('Ilmenite Ore', 'チタン鉄鉱石', '钛铁矿石'), ('Ilmenite', 'チタン鉄鉱', '钛铁矿')),
    'chromite': (7, 3, -48, 32, ('Chromite Ore', 'クロム鉄鉱石', '铬铁矿石'), ('Chromite', 'クロム鉄鉱', '铬铁矿')),
}
OXIDES = {
    'alumina': ((232, 232, 226), ('Alumina', 'アルミナ', '氧化铝')),
    'chromium_oxide': ((58, 100, 50), ('Chromium Oxide Green', '酸化クロム（クロムグリーン）', '氧化铬绿')),
    'iron_oxide_red': ((140, 52, 34), ('Iron Oxide Red', '酸化鉄赤（ベンガラ）', '氧化铁红')),
}
FLUIDS = {
    'aluminium_sulfate_solution': ('Aluminium Sulfate Solution', '硫酸アルミニウム溶液', '硫酸铝溶液'),
    'iron_sulfate_solution': ('Purified Iron Solution', '精製鉄溶液', '精制铁溶液'),
    'copper_sulfate_solution': ('Purified Copper Solution', '精製銅溶液', '精制铜溶液'),
    'zinc_sulfate_solution': ('Purified Zinc Solution', '精製亜鉛溶液', '精制锌溶液'),
}


def textures():
    from mineral_reference_assets import textures as reference_textures
    reference_textures(ORES)
    from generate_metal_recovery import tailings_assets
    tailings_assets()
    for oxide, (color, _) in OXIDES.items():
        write_powder_item(oxide)


def blocks():
    silk = {'condition': 'minecraft:match_tool', 'predicate': {'predicates': {'minecraft:enchantments': [{'enchantments': 'minecraft:silk_touch', 'levels': {'min': 1}}]}}}
    stone_ids, deep_ids = [], []
    for ore, (*_, size, count, low, high, _, _) in ORES.items():
        metal = {'ilmenite': 'titanium', 'galena': 'lead'}.get(ore)
        raw = 'raw_' + metal if metal == 'lead' else ore
        if metal:
            tag(f'c/tags/item/raw_materials/{metal}.json', [NS + raw])
            tag('c/tags/item/raw_materials.json', [f'#c:raw_materials/{metal}'])
        for prefix, stone, rubble in (('', 'stone', 'minecraft:cobblestone'), ('deepslate_', 'deepslate', 'minecraft:cobbled_deepslate')):
            id = f'{prefix}{ore}_ore'; base = 'minecraft:block/' + stone
            write(A / 'models/block' / f'{id}.json', {'parent': 'minecraft:block/block', 'render_type': 'minecraft:cutout_mipped',
                'textures': {'particle': base, 'base': base, 'overlay': NS + f'block/{prefix}{ore}_ore_overlay'}, 'elements': [full_cube('#base'), full_cube('#overlay')]})
            write(A / 'blockstates' / f'{id}.json', {'variants': {'': {'model': NS + 'block/' + id}}})
            write(A / 'models/item' / f'{id}.json', {'parent': NS + 'block/' + id})
            write(D / 'loot_table/blocks' / f'{id}.json', {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'bonus_rolls': 0, 'entries': [{'type': 'minecraft:alternatives', 'children': [
                {'type': 'minecraft:item', 'name': NS + id, 'conditions': [silk]},
                {'type': 'minecraft:item', 'name': NS + raw, 'functions': [{'function': 'minecraft:apply_bonus', 'enchantment': 'minecraft:fortune', 'formula': 'minecraft:ore_drops'}, {'function': 'minecraft:explosion_decay'}]}]}]}]})
            if ore == 'ilmenite':
                write(D / 'recipe/crushing' / f'{id}.json', {'type': 'create:crushing', 'ingredients': [{'item': NS + id}], 'processing_time': 250,
                    'results': [item(NS + 'crushed_ilmenite')]})
            elif not metal:
                write(D / 'recipe/crushing' / f'{id}.json', {'type': 'create:crushing', 'ingredients': [{'item': NS + id}], 'processing_time': 250,
                    'results': [item(NS + ore), item(NS + ore, chance=0.75), item('create:experience_nugget', chance=0.75), item(rubble, chance=0.12)]})
            (deep_ids if prefix else stone_ids).append(NS + id)
        write(A / 'models/item' / f'{raw}.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': NS + 'item/' + ore}})
        ids = [NS + f'{ore}_ore', NS + f'deepslate_{ore}_ore']
        for kind in ('block', 'item'): tag(f'c/tags/{kind}/ores/{ore}.json', ids); tag(f'c/tags/{kind}/ores.json', [f'#c:ores/{ore}'])
        if metal:
            for kind in ('block', 'item'):
                tag(f'c/tags/{kind}/ores/{metal}.json', [f'#c:ores/{ore}'])
        write(D / 'worldgen/configured_feature' / f'{ore}_ore.json', {'type': 'minecraft:ore', 'config': {'size': size, 'discard_chance_on_air_exposure': 0.0, 'targets': [
            {'target': {'predicate_type': 'minecraft:tag_match', 'tag': 'minecraft:stone_ore_replaceables'}, 'state': {'Name': ids[0]}},
            {'target': {'predicate_type': 'minecraft:tag_match', 'tag': 'minecraft:deepslate_ore_replaceables'}, 'state': {'Name': ids[1]}}]}})
        write(D / 'worldgen/placed_feature' / f'{ore}_ore.json', {'feature': NS + f'{ore}_ore', 'placement': [{'type': 'minecraft:count', 'count': count}, {'type': 'minecraft:in_square'},
            {'type': 'minecraft:height_range', 'height': {'type': 'minecraft:trapezoid', 'min_inclusive': {'absolute': low}, 'max_inclusive': {'absolute': high}}}, {'type': 'minecraft:biome'}]})
        write(D / 'neoforge/biome_modifier' / f'{ore}_ore.json', {'type': 'neoforge:add_features', 'biomes': '#minecraft:is_overworld', 'features': deep_layer(f'{ore}_ore', count, low, high) if low <= -32 else NS + f'{ore}_ore', 'step': 'underground_ores'})
    for kind in ('block', 'item'):
        tag(f'c/tags/{kind}/ores_in_ground/stone.json', stone_ids); tag(f'c/tags/{kind}/ores_in_ground/deepslate.json', deep_ids)
    tag('minecraft/tags/block/mineable/pickaxe.json', stone_ids + deep_ids)
    tag('minecraft/tags/block/needs_iron_tool.json', stone_ids + deep_ids)
    for category, name in (('ingots', 'titanium_ingot'), ('nuggets', 'titanium_nugget'), ('crushed_raw_materials', 'crushed_ilmenite')):
        tag(f'c/tags/item/{category}/titanium.json', [NS + name])
        tag(f'c/tags/item/{category}.json', [f'#c:{category}/titanium'])
    write(D / 'recipe/titanium_nugget.json', {'type': 'minecraft:crafting_shapeless', 'category': 'misc',
        'ingredients': [{'item': NS + 'titanium_ingot'}], 'result': item(NS + 'titanium_nugget', 9)})
    write(D / 'recipe/titanium_ingot_from_nuggets.json', {'type': 'minecraft:crafting_shaped', 'category': 'misc',
        'pattern': ['III'] * 3, 'key': {'I': {'tag': 'c:nuggets/titanium'}}, 'result': item(NS + 'titanium_ingot')})
    for name, sprite in (('rutile_powder', NS + 'item/rutile_powder'), ('titanium_ingot', NS + 'item/titanium_ingot'),
                          ('crushed_ilmenite', 'create:item/crushed_raw_iron'), ('sponge_titanium', 'create:item/raw_zinc'),
                          ('titanium_nugget', NS + 'item/lead_nugget')):
        write(A / 'models/item' / f'{name}.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': sprite}})
    write(D / 'recipe/crushing/ilmenite.json', {'type': 'create:crushing', 'ingredients': [{'item': NS + 'ilmenite'}],
        'processing_time': 250, 'results': [item(NS + 'crushed_ilmenite')]})
    write(D / 'recipe/splashing/crushed_ilmenite.json', {'type': 'create:splashing', 'ingredients': [{'item': NS + 'crushed_ilmenite'}],
        'results': [item(NS + 'rutile_powder'), item('minecraft:iron_nugget')]})
    write(D / 'recipe/mixing/molten_titanium.json', {'type': 'create:mixing', 'ingredients': [{'item': NS + 'sponge_titanium'}],
        'results': [{'id': NS + 'molten_titanium', 'amount': 100}], 'heat_requirement': 'superheated'})
    write(D / 'recipe/compacting/titanium_ingot.json', {'type': 'create:compacting', 'ingredients': [{'type':'neoforge:single', 'amount':100, 'fluid':NS+'molten_titanium'}],
        'results': [item(NS + 'titanium_ingot')]})
    for oxide in OXIDES: write(A / 'models/item' / f'{oxide}.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': NS + 'item/' + oxide}})


def recipes():
    """Chromite roasting for chromium oxide. Sulfur trioxide from calcining and sulfur dioxide from roasting go back to the sulfuric acid line."""
    U = NS; acid = U + 'sulfuric_acid'
    reactions = {
        'aluminium_sulfate_solution': ([{'item': U + 'bauxite'}, {'item': U + 'bauxite'}, fluid(acid, 1000)], [fluid_out(U + 'aluminium_sulfate_solution', 1000)], 'heated'),
        # Roasting chromite in oxygen; the green oxide is the pigment, the iron comes out as nuggets.
        'chromium_oxide': ([{'item': U + 'chromite'}, {'item': U + 'chromite'}, fluid(U + 'oxygen_gas', 1000)], [item(U + 'chromium_oxide', 2), item('minecraft:iron_nugget', 2)], 'superheated'),
        # Black triiron tetroxide burns on to red hematite, as in the making of iron oxide red.
        'iron_oxide_red': ([{'item': U + 'triiron_tetroxide_pile'}, fluid(U + 'oxygen_gas', 250)], [item(U + 'iron_oxide_red')], 'heated'),
        # Sulfur dioxide in water partly reduces the oxide to the blue mixed-valence oxide and is itself oxidised to sulfuric acid.
    }
    for id, (ingredients, results, heat) in reactions.items():
        data = {'type': U + 'pressure_reaction'}
        if heat: data['heat_requirement'] = heat
        data.update(ingredients=ingredients, results=results)
        write(D / 'recipe/pressure_reaction' / f'{id}.json', data)
    from generate_metal_recovery import ore_recipes
    ore_recipes()
    # Pigments ground on Create's millstone, each strong enough for four dyes. Triiron tetroxide is iron oxide black as it is.
    for pigment, dye in (('chromium_oxide', 'green_dye'), ('triiron_tetroxide_pile', 'black_dye'), ('iron_oxide_red', 'red_dye')):
        write(D / 'recipe/milling' / f'{dye}_from_{pigment}.json', {'type': 'create:milling', 'ingredients': [{'item': U + pigment}], 'processing_time': 100,
            'results': [item('minecraft:' + dye, 4)]})


def translations():
    for language, index in (('en_us', 0), ('ja_jp', 1), ('zh_cn', 2)):
        path = A / 'lang' / f'{language}.json'; raw = path.read_bytes().decode('utf8'); nl = '\r\n' if '\r\n' in raw else '\n'; data = json.loads(raw)
        for ore, (*_, ore_names, mineral) in ORES.items():
            data[f'block.create_kombinat.{ore}_ore'] = ore_names[index]
            data[f'block.create_kombinat.deepslate_{ore}_ore'] = ('Deepslate ', '深層', '深板岩')[index] + ore_names[index]
            data[f"item.create_kombinat.{dict(galena='raw_lead').get(ore, ore)}"] = mineral[index]
        for name, names in (('rutile_powder', ('Rutile Powder', 'ルチル粉末', '金红石粉')),
                            ('crushed_ilmenite', ('Crushed Ilmenite', '砕いたチタン鉄鉱', '粉碎钛铁矿')),
                            ('sponge_titanium', ('Sponge Titanium', 'スポンジチタン', '海绵钛')),
                            ('titanium_ingot', ('Titanium Ingot', 'チタンインゴット', '钛锭')),
                            ('titanium_nugget', ('Titanium Nugget', 'チタンナゲット', '钛粒'))):
            data[f'item.create_kombinat.{name}'] = names[index]
        for oxide, (_, names) in OXIDES.items(): data[f'item.create_kombinat.{oxide}'] = names[index]
        for id, names in FLUIDS.items(): data[f'fluid.create_kombinat.{id}'] = names[index]
        path.write_bytes((json.dumps(data, ensure_ascii=False, indent=2).replace('\n', nl) + nl).encode('utf8'))


if __name__ == '__main__':
    textures(); blocks(); recipes(); translations()
    print('Generated the seven metal ores, minerals, oxides, their reactions and translations')
