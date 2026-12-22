#!/usr/bin/env python3
"""Galena ore, lead and the lead-acid battery banks: textures, models, loot, tags,
worldgen, recipes and translations. Run from the repository root."""
import json, sys
from pathlib import Path
from PIL import Image, ImageDraw
sys.path.insert(0, 'tools')
import generate_metal_ores as metal_ores
from generate_battery_assets import generate as battery_assets
from generate_reactor_assets import A, D, NS, write
from generate_uranium_assets import loot, tag, item, fluid, fluid_out
from generate_world_liquids import bucket_image

ROOT = Path(__file__).resolve().parents[1]
# Ore: (worldgen size, count, lowest y, highest y, names of the ore, names of the mineral), each en/ja/zh.
ORES = {
    'galena': (8, 4, -32, 48, ('Galena Ore', '方鉛鉱石', '方铅矿石'), ('Raw Lead', '鉛の原石', '粗铅')),
}
BATTERIES = {
    'lead_acid': ('Lead-Acid', '鉛蓄電池', '铅酸蓄电池'),
}
# Wet route: galena leached in hydrochloric acid, clarified, then electrowon like the sulfate metals.
WET = {'lead_chloride_solution': (0xEEE6E2D2, ('Purified Lead Solution', '精製鉛溶液', '精制铅溶液'), True),
       'lead_leach_slurry': (0xFF8B8F96, ('Lead Leach Slurry', '鉛浸出スラリー', '铅浸出矿浆'), False)}
FLUID_INFO = {'lead_chloride_solution': ('PbCl₂ + H₂O', [], True), 'lead_leach_slurry': ('HCl + PbCl₂ + …', ['HIGH_VISCOSITY'], False)}
TEXT = {
    'item.create_kombinat.lead_nugget': ('Lead Nugget', '鉛ナゲット', '铅粒'),
    'item.create_kombinat.lead_ingot': ('Lead Ingot', '鉛インゴット', '铅锭'),
    'item.create_kombinat.lead_sinter': ('Lead Sinter', '鉛の焼結鉱', '铅烧结矿'),
}
LANG = {
    'battery.create_kombinat.terminal.positive': ('Positive terminal', '正極（＋）', '正极（+）'),
    'battery.create_kombinat.terminal.negative': ('Negative terminal', '負極（－）', '负极（-）'),
    'battery.create_kombinat.status.discharging': ('Discharging', '放電中', '放电中'),
    'battery.create_kombinat.status.charging': ('Charging', '充電中', '充电中'),
    'battery.create_kombinat.status.idle': ('Ready: no current on the terminals', '待機：端子に電流なし', '待机：端子无电流'),
    'battery.create_kombinat.status.full': ('Full: disconnected from the charging circuit', '満充電：充電回路から切断', '已充满：已与充电电路断开'),
    'battery.create_kombinat.status.electrolyte': ('Electrolyte not full', '電解液が満たされていません', '电解液未充满'),
    'battery.create_kombinat.status.unwired': ('Not in a circuit: wire both terminals', '回路に接続されていません：両方の端子を配線', '未接入电路：请连接两个端子'),
    'battery.create_kombinat.charge': ('Charge %s%% (%s of %s kJ)', '充電率%s%%（%s／%s kJ）', '电量%s%%（%s／%s kJ）'),
    "battery.create_kombinat.cell": ("Cell %s", "セル %s", "电池 %s"),
    'battery.create_kombinat.power': ('%s kW (%s V, %s A)', '%s kW（%s V、%s A）', '%s kW（%s V、%s A）'),
    'battery.create_kombinat.electrolyte': ('Electrolyte %s / %s mB', '電解液 %s／%s mB', '电解液 %s／%s mB'),
}


def texture_item(name, draw):
    im = Image.new('RGBA', (16, 16)); draw(ImageDraw.Draw(im)); im.save(A / 'textures/item' / f'{name}.png')
    write(A / 'models/item' / f'{name}.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': NS + 'item/' + name}})


def crystal(d, x, y, dark, mid, light):
    d.polygon([(x, y + 3), (x + 1, y), (x + 3, y), (x + 4, y + 3), (x + 2, y + 5)], fill=dark)
    d.rectangle((x + 1, y + 1, x + 2, y + 3), fill=mid); d.point((x + 1, y + 1), fill=light)


def textures():
    galena = ((44, 48, 58), (112, 120, 136), (196, 204, 216))
    def lump(palette):
        def draw(d):
            for x, y in ((2, 7), (7, 3), (8, 8), (4, 2)): crystal(d, x, y, *palette)
        return draw
    texture_item('galena', lump(galena))
    def ingot(d):
        d.polygon([(2, 11), (4, 6), (13, 6), (14, 11)], fill=(70, 78, 98)); d.polygon([(4, 6), (13, 6), (12, 8), (3, 8)], fill=(150, 160, 184))
        d.rectangle((3, 9, 13, 10), fill=(104, 114, 138)); d.line((5, 7, 10, 7), fill=(206, 214, 232))
    texture_item('lead_ingot', ingot)
    def sinter(d):
        for x, y, c in ((2, 8, (150, 128, 70)), (7, 5, (196, 164, 82)), (8, 9, (120, 100, 58)), (4, 4, (176, 146, 76))):
            d.polygon([(x, y + 2), (x + 1, y), (x + 4, y), (x + 5, y + 3), (x + 3, y + 5), (x, y + 4)], fill=c); d.point((x + 2, y + 1), fill=(236, 214, 130))
    texture_item('lead_sinter', sinter)
    for ore, palette in (('galena', galena),):
        im = Image.new('RGBA', (16, 16)); d = ImageDraw.Draw(im)
        for x, y in ((2, 3), (9, 2), (5, 9), (11, 10)): crystal(d, x, y, *palette)
        for prefix in ('', 'deepslate_'): im.save(A / 'textures/block' / f'{prefix}{ore}_ore_overlay.png')


def blocks():
    # Galena reuses the engineering-metal ore generator: models, loot, crushing, tags, worldgen and biome modifiers.
    saved = dict(metal_ores.ORES); metal_ores.ORES.clear(); metal_ores.ORES.update(ORES)
    try: metal_ores.blocks()
    finally: metal_ores.ORES.clear(); metal_ores.ORES.update(saved)
    battery_assets()
    ids = []
    for kind in BATTERIES:
        terminal = f'{kind}_battery_terminal'
        write(D / 'loot_table/blocks' / f'{terminal}.json', {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': NS + terminal,
            'functions': [{'function': 'minecraft:copy_components', 'source': 'block_entity', 'include': ['minecraft:block_entity_data']}]}],
            'conditions': [{'condition': 'minecraft:survives_explosion'}]}]})
        ids += [NS + terminal]
    tag('minecraft/tags/block/mineable/pickaxe.json', ids)


def oxidant(amount):
    # Compressed air or oxygen; a tag cannot carry the pressure condition.
    return {'type': 'neoforge:compound', 'children': [{'type': NS + 'fluid_state', 'fluid': NS + 'air_gas', 'min_pressure_pa': 800000},
        {'type': 'neoforge:single', 'fluid': NS + 'oxygen_gas'}], 'amount': amount}


def recipes():
    # Lead has no furnace shortcut: crushed lead is processed in a stirred tank.
    for kind in ('smelting', 'blasting'): (D / f'recipe/{kind}/galena.json').unlink(missing_ok=True)
    oxygen, dioxide = NS + 'oxygen_gas', NS + 'sulfur_dioxide'
    # PbO + CO -> Pb + CO2.
    write(D / 'recipe/pressure_reaction/lead_sinter_reduction.json', {'type': NS + 'pressure_reaction', 'heat_requirement': 'superheated',
        'ingredients': [{'item': NS + 'lead_sinter'}, {'item': NS + 'lead_sinter'}, fluid(NS + 'carbon_monoxide', 1000)], 'results': [item(NS + 'lead_nugget', 18), fluid_out(NS + 'carbon_dioxide', 1000)]})
    write(D / 'recipe/pressure_reaction/galena_direct_smelting.json', {'type': NS + 'pressure_reaction', 'module': 'stirred', 'heat_requirement': 'heated',
        'ingredients': [{'item': 'create:crushed_raw_lead'}, fluid(oxygen, 500)], 'results': [item(NS + 'lead_nugget', 9), fluid_out(dioxide, 500)]})
    nugget = {'item': NS + 'lead_nugget'}
    tag('c/tags/item/nuggets/lead.json', [NS + 'lead_nugget'])
    tag('c/tags/item/nuggets.json', ['#c:nuggets/lead'])
    write(D / 'recipe/lead_ingot_from_nuggets.json', {'type': 'minecraft:crafting_shaped', 'pattern': ['NNN'] * 3,
        'key': {'N': nugget}, 'result': item(NS + 'lead_ingot')})
    write(D / 'recipe/compacting/lead_ingot_from_nuggets.json', {'type': 'create:compacting',
        'ingredients': [nugget] * 9, 'results': [item(NS + 'lead_ingot')]})
    # Wet route: 3 galena + 750 mB hydrochloric acid + 250 mB oxidant -> 4000 mB slurry; the clarifier gives 750 mB solution and 2 tailings; the electrolysis cell gives 27 nuggets and 250 mB acid back.
    write(D / 'recipe/pressure_reaction/lead_leaching.json', {'type': NS + 'pressure_reaction', 'module': 'stirred', 'heat_requirement': 'heated', 'processing_time': 200,
        'ingredients': [{'item': 'create:crushed_raw_lead'}] * 3 + [fluid(NS + 'hydrochloric_acid', 750), oxidant(250)],
        'results': [fluid_out(NS + 'lead_leach_slurry', 4000)]})
    write(D / 'recipe/clarifying/lead.json', {'type': NS + 'clarifying', 'processing_time': 200, 'ingredients': [fluid(NS + 'lead_leach_slurry', 1000)],
        'results': [fluid_out(NS + 'lead_chloride_solution', 750), {'id': NS + 'tailings_mud', 'count': 2}]})
    tag('c/tags/item/ingots/lead.json', [NS + 'lead_ingot']); tag('c/tags/item/ingots.json', ['#c:ingots/lead'])
    stain, lead = NS + 'stainless_steel_sheet', NS + 'lead_ingot'
    for kind in BATTERIES:
        write(D / f'recipe/{kind}_battery_terminal.json', {'type': 'minecraft:crafting_shaped', 'category': 'misc', 'pattern': ["CRC", "GLG", "SNS"],
            'key': {'C': {'item': 'minecraft:copper_ingot'}, 'N': {'item': NS + 'nickel_ingot'}, "R": {"item": "minecraft:redstone"}, "G": {"item": "minecraft:glass"}, "L": {"item": lead}, "S": {"item": stain}}, 'result': item(NS + f'empty_{kind}_battery')})


def translations():
    for language, index in (('en_us', 0), ('ja_jp', 1), ('zh_cn', 2)):
        path = A / 'lang' / f'{language}.json'; raw = path.read_bytes().decode('utf8'); nl = '\r\n' if '\r\n' in raw else '\n'; data = json.loads(raw)
        for ore, (*_, ore_names, mineral) in ORES.items():
            data[f'block.create_kombinat.{ore}_ore'] = ore_names[index]
            data[f'block.create_kombinat.deepslate_{ore}_ore'] = ('Deepslate ', '深層', '深板岩')[index] + ore_names[index]
            data[f'item.create_kombinat.{ore}'] = mineral[index]
        for key, names in {**TEXT, **LANG}.items(): data[key] = names[index]
        for name, (_, names, corrosive) in WET.items():
            data[f'fluid.create_kombinat.{name}'] = data[f'block.create_kombinat.{name}'] = names[index]
            suffix = ((' Corrosion-Resistant Bucket', '入り耐食合金バケツ', '耐蚀合金桶') if corrosive else (' Bucket', '入りバケツ', '桶'))[index]
            data[f'item.create_kombinat.{name}_bucket'] = names[index] + suffix
        for kind, names in BATTERIES.items():
            data[f'block.create_kombinat.{kind}_battery_terminal'] = (names[0] + ' Battery', names[1], names[2])[index]
        path.write_bytes((json.dumps(data, ensure_ascii=False, indent=2).replace('\n', nl) + nl).encode('utf8'))


def liquids():
    for name, (color, *_) in WET.items():
        bucket_image(name + '_bucket', color, True)
        write(A / 'blockstates' / f'{name}.json', {'variants': {'': {'model': 'minecraft:block/water'}}})
    path = D / 'chemistry/fluids.json'; text = path.read_text(encoding='utf8')
    for name, (formula, hazards, aqueous) in FLUID_INFO.items():
        if f'"{name}"' in text: continue
        body = json.dumps({'formula': formula, 'hazards': hazards, **({'aqueous': True} if aqueous else {})}, ensure_ascii=False, indent=2).replace('\n', '\n  ')
        text = text.replace('  "zinc_leach_slurry": {', f'  "{name}": {body},\n  "zinc_leach_slurry": {{', 1)
    path.write_text(text, encoding='utf8')


def classify():
    path = ROOT / 'tools/powder_items.json'; data = json.loads(path.read_text())
    for name, reason in (('galena', 'Mined mineral lump/crystal, not a powder process product.'),
                         ('lead_ingot', 'Metal ingot; retain its ingot sprite.'), ('lead_sinter', 'Roasted lead oxide sinter; retain its own sprite.')):
        data['preserved_items'][name] = reason
    path.write_text(json.dumps(data, ensure_ascii=False, indent=2) + '\n')


if __name__ == '__main__':
    textures(); blocks(); recipes(); liquids(); translations(); classify()
    print('Generated galena, lead and the lead-acid battery bank')
