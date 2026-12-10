#!/usr/bin/env python3
"""The fluid heat exchangers, each a straight run of one casing block: the shell-and-tube controllers. Writes their block states, models, textures, item models, loot, tags, recipes, names
and Ponder lessons, and removes retired parts. Run from the repository root.

A formed exchanger's cell is segment * 13 (ExchangerStructure): segment 0 the first end, 1 the middle, 2 the last end."""
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from generate_petrochemical_ponder import OUT, Structure
from generate_ponder_language import SHARED, generate as ponder_titles

ROOT = Path(__file__).resolve().parents[1]
A = ROOT / 'src/main/resources/assets/create_refinery_n_reactors'
D = ROOT / 'src/main/resources/data'
NS = 'create_refinery_n_reactors:'
RETIRED = ('heat_exchanger_support', 'heat_exchanger_casing', 'heat_exchanger_cover', 'heat_exchanger_tubes', 'heat_exchanger')
NAMES = {
    'fluid_heat_exchanger': ('Fluid Heat Exchanger', '流体熱交換器', '流体换热器'),
    'heat_exchanger_controller': ('Fluid Heat Exchanger Controller', '流体熱交換器の制御部', '流体换热器控制器'),
}
SIDES = ('north', 'south', 'east', 'west', 'up', 'down')
ITEMS = {'iron_pipe': ('Iron Pipe', '鉄パイプ', '铁管')}
# Create's tank models put their top on the positive end of the axis once turned.
PLACES = 13


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, ensure_ascii=False, indent=2) + '\n')


def iron_pipe():
    """The iron pipe pressed from a sheet: a thick diagonal tube in iron grey, open at its upper end."""
    from PIL import Image
    shades = {-2: (40, 42, 46, 255), -1: (216, 216, 216, 255), 0: (172, 172, 172, 255), 1: (128, 128, 130, 255), 2: (40, 42, 46, 255)}
    out = Image.new('RGBA', (16, 16))
    for x in range(1, 15):
        for y in range(1, 15):
            across, along = x + y - 15, x - y
            if abs(across) <= 2 and -11 <= along <= 11: out.putpixel((x, y), shades[across])
    for x, y in ((12, 2), (13, 3), (12, 3), (13, 2)): out.putpixel((x, y), (58, 60, 64, 255))
    out.save(A / 'textures/item/iron_pipe.png')


def assets():
    # The controller looks like the exchanger's other blocks.
    write(A / 'blockstates/heat_exchanger_controller.json', {'variants': {f'facing={facing}': {'model': NS + 'block/fluid_heat_exchanger', **({'y': 90} if facing in ('east', 'west') else {})}
                                                                       for facing in ('north', 'south', 'east', 'west')}})
    write(A / 'models/item/iron_pipe.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': NS + 'item/iron_pipe'}})


def write_model(path, value):
    write(A / 'models/block' / (path + '.json'), value)
    return NS + 'block/' + path


def data():
    loot = lambda drop: {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': NS + drop}],
                                                                'conditions': [{'condition': 'minecraft:survives_explosion'}]}]}
    for block in NAMES:
        table = loot('fluid_heat_exchanger' if block == 'heat_exchanger_controller' else block.removesuffix('_controller'))
        write(D / 'create_refinery_n_reactors/loot_table/blocks' / f'{block}.json', table)
    recipes = D / 'create_refinery_n_reactors/recipe'
    write(recipes / 'pressing/iron_pipe.json', {'type': 'create:pressing', 'ingredients': [{'tag': 'c:plates/iron'}], 'results': [{'id': NS + 'iron_pipe'}]})
    for tag in (D / 'minecraft/tags/block/mineable/pickaxe.json', D / 'create/tags/block/non_movable.json'):
        current = json.loads(tag.read_text())
        values = [v for v in current['values'] if v.removeprefix(NS) not in RETIRED]
        current['values'] = list(dict.fromkeys(values + [NS + name for name in NAMES]))
        write(tag, current)


def retire():
    for name in RETIRED + ('reactor_preheater',):
        for path in (A / 'blockstates' / f'{name}.json', A / 'models/item' / f'{name}.json',
                     D / 'create_refinery_n_reactors/recipe' / f'{name}.json', D / 'create_refinery_n_reactors/loot_table/blocks' / f'{name}.json'):
            path.unlink(missing_ok=True)
    for folder in ('heat_exchanger', 'thermal_control/exchanger_core', 'thermal_control/exchanger_roof', 'thermal_control/exchanger_support', 'thermal_control/assembled_cover',
                   'reactor/preheater/core', 'reactor/preheater/head', 'reactor/preheater/jacket', 'reactor/preheater/support', 'reactor/preheater'):
        directory = A / 'models/block' / folder
        for path in directory.glob('*.json'):
            path.unlink()
        if directory.exists() and not any(directory.iterdir()): directory.rmdir()
    for path in ('reactor/preheater.json', 'reactor/preheater_running.json', 'thermal_control/connections/exchanger_wall_arm.json',
                 'thermal_control/connections/exchanger_wall_post.json'):
        (A / 'models/block' / path).unlink(missing_ok=True)
    connections = A / 'models/block/thermal_control/connections'
    if connections.exists() and not any(connections.iterdir()): connections.rmdir()
    shapes = json.loads((A / 'heating_shapes.json').read_text())
    write(A / 'heating_shapes.json', {key: value for key, value in shapes.items() if not key.startswith(('exchanger', 'assembled/exchanger'))})
    for lesson in ('reactor_plant_preheat', 'reactor_plant_preheat_expansion', 'reactor_plant_preheat_integration'):
        (A / 'ponder/plant' / f'{lesson}.nbt').unlink(missing_ok=True)


def pipe(scene, x, y, z, a, b):
    scene.block(x, y, z, 'create:encased_fluid_pipe', **{side: str(side in (a, b)).lower() for side in SIDES})


def tank(scene, x, y, z):
    scene.block(x, y, z, 'create:fluid_tank', bottom='true', top='true', shape='plain')


def save(scene, lesson):
    scene.save(lesson)
    (A / 'ponder/plant' / f'{lesson}.nbt').write_bytes((OUT / f'{lesson}.nbt').read_bytes())
    (OUT / f'{lesson}.nbt').unlink()


def lessons():
    fluid = Structure(12, 5)
    for index in range(6):
        at = (3 + index, 2, 5)
        if index == 0: fluid.block(*at, NS + 'heat_exchanger_controller', facing='east', axis='x', lit='false')
        else: fluid.block(*at, NS + 'fluid_heat_exchanger', formed='true', cell=str((0 if index == 0 else 2 if index == 5 else 1) * PLACES), facing='east')
    # Tube side through the end faces, flowing east; shell side in at the top of the last block and out at the first: counterflow.
    tank(fluid, 0, 2, 5); fluid.pump(1, 2, 5, 'east'); pipe(fluid, 2, 2, 5, 'east', 'west')
    pipe(fluid, 9, 2, 5, 'east', 'west'); fluid.pump(10, 2, 5, 'east'); tank(fluid, 11, 2, 5)
    pipe(fluid, 3, 3, 5, 'down', 'north'); fluid.pump(3, 3, 4, 'north'); tank(fluid, 3, 3, 3)
    pipe(fluid, 8, 3, 5, 'down', 'north'); fluid.pump(8, 3, 4, 'south'); tank(fluid, 8, 3, 3)
    save(fluid, 'fluid_heat_exchanger')
    return {
        'fluid_heat_exchanger': ({'size': 12, 'height': 5, 'scale': .6, 'formed': 'step_1', 'components': ['fluid_heat_exchanger']}, [
            ({'target': [3, 2, 5], 'reveal': [3, 2, 5, 8, 2, 5], 'item': NS + 'fluid_heat_exchanger'},
             ('Lay 2 to 12 fluid heat exchangers in one straight line along one axis.',
              '流体熱交換器を一直線に2～12個並べます。',
              '将2～12个流体换热器沿同一方向排成直线。')),
            ({'target': [3, 2, 5]},
             ('The line forms by itself: the first block becomes the controller and the run works as one exchanger.',
              '並べ終えると自動で組み上がり、最初のブロックが制御部になって全体で1台の熱交換器になります。',
              '排好后自动成型，第一个方块变为控制部，整排作为一台换热器工作。')),
            ({'target': [2, 2, 5], 'reveal': [0, 1, 0, 11, 4, 11]},
             ('The tube stream flows in and out through the two end faces. It keeps its own pressure.',
              '管側の流体は両端の端面から出入りします。管側は自分の圧力を保ちます。',
              '管程流体从两端端面进出，保持自身压力。')),
            ({'target': [8, 3, 5]},
             ('The shell stream goes through the top of the first block and the top of the last. It also keeps its own pressure.',
              '胴側の流体は最初のブロックの上面と最後のブロックの上面を通ります。胴側も自分の圧力を保ちます。',
              '壳程流体从第一个方块顶面和最后一个方块顶面进出，同样保持自身压力。')),
            ({'target': [3, 2, 5], 'speed': 64},
             ('Streams entering at opposite ends make counterflow, which exchanges the most. Entering at the same end is parallel flow. Each side carries 200 mB/t.',
              '両側が反対の端から入ると対向流になり、最も多く熱を交換します。同じ端から入れると並行流です。各側は200 mB/tを流します。',
              '两股流体从相反两端进入为逆流，换热最充分；从同一端进入为并流。每侧流量200 mB/t。')),
            ({'target': [6, 2, 5]},
             ('The longer the run, the closer it comes to the ideal exchange: water against water reaches about 56% at 2 blocks and 88% at 12.',
              '長いほど理想の熱交換に近づきます。水と水では2個で約56%、12個で約88%です。',
              '越长越接近理想换热：水对水2个约56%，12个约88%。')),
            ({'target': [3, 3, 5]},
             ('Steam condenses at its own saturation temperature: 60 bar steam condenses at about 542 K and gives up its latent heat.',
              '蒸気はその圧力の飽和温度で凝縮します。60 barの蒸気は約542 Kで凝縮し、潜熱を放出します。',
              '蒸汽在其压力对应的饱和温度下冷凝：60 bar蒸汽约在542 K冷凝并释放潜热。')),
            ({'target': [8, 3, 5]},
             ('The ports refuse fluid over 200 bar and corrosives that stainless steel does not resist.',
              '200 barを超える流体と、ステンレス鋼が耐えられない腐食性の流体は、ポートが受け付けません。',
              '超过200 bar的流体和不锈钢不耐的腐蚀性流体会被端口拒收。')),
        ]),
    }


def tutorials():
    path = A / 'ponder/tutorials.json'
    catalog = json.loads(path.read_text())
    texts = lessons()
    titles = {'fluid_heat_exchanger': ('Fluid heat exchanger', '流体熱交換器', '流体换热器')}
    built = {lesson: {'id': lesson, **extra, 'steps': [{'key': f'step_{i}', **step} for i, (step, _) in enumerate(steps)]}
             for lesson, (extra, steps) in texts.items()}
    # The new lessons take the retired rack's place in the catalogue, or keep their own on a later run.
    rebuilt = []
    for entry in catalog:
        if entry['id'] == 'reactor_plant_preheat': rebuilt += list(built.values())
        elif entry['id'] not in built and not entry['id'].startswith('reactor_plant_preheat'): rebuilt.append(entry)
    write(path, rebuilt)
    # The Ponder text's source is tools/data/ponder_lessons.json, which generate_ponder_language reads; the retired exchangers' guides go.
    source = ROOT / 'tools/data/ponder_lessons.json'
    guides = {k: v for k, v in json.loads(source.read_text()).items() if not k.startswith(('guide.heat_exchanger.',))}
    for lesson, (_, steps) in texts.items():
        guides[f'guide.{lesson}.title'] = dict(zip(('en_us', 'ja_jp', 'zh_cn'), titles[lesson]))
        for i, (_, text) in enumerate(steps): guides[f'guide.{lesson}.step_{i}'] = dict(zip(('en_us', 'ja_jp', 'zh_cn'), text))
    write(source, guides)
    for index, language in enumerate(('en_us', 'ja_jp', 'zh_cn')):
        lang = A / 'lang' / f'{language}.json'
        strings = json.loads(lang.read_text())
        for key in [k for k in strings if 'reactor_plant_preheat' in k or k.startswith(SHARED + 'guide.heat_exchanger.')]: del strings[key]
        for name in RETIRED: strings.pop('block.' + NS.replace(':', '.') + name, None)
        for name, names in NAMES.items(): strings['block.' + NS.replace(':', '.') + name] = names[index]
        for name, names in ITEMS.items(): strings['item.' + NS.replace(':', '.') + name] = names[index]
        for lesson, (_, steps) in texts.items():
            strings[SHARED + f'guide.{lesson}.title'] = titles[lesson][index]
            for i, (_, text) in enumerate(steps): strings[SHARED + f'guide.{lesson}.step_{i}'] = text[index]
        write(lang, strings)
    ponder_titles()


if __name__ == '__main__':
    iron_pipe()
    assets()
    data()
    retire()
    tutorials()
    print('Generated the exchangers, their models, lessons and names')
