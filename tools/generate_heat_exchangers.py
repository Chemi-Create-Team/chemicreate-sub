#!/usr/bin/env python3
"""The fluid heat exchangers, each a straight run of one casing block: the shell-and-tube controllers and the 1 x 1 jacketed pipe. Writes their block states, models, textures, item models, loot, tags, recipes, names
and Ponder lessons, and removes retired parts. Run from the repository root.

A formed jacketed pipe's cell is segment * 13 (ExchangerStructure): segment 0 the first
end, 1 the middle, 2 the last end, 3 a one-block pipe. Its models are authored lying north: the first end is the south face."""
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
FACINGS = (('north', 0), ('east', 90), ('south', 180), ('west', 270))
JACKET_TEXTURES = {'jacket': NS + 'block/jacketed_pipe/jacket', 'flange': NS + 'block/jacketed_pipe/flange', 'bolt': NS + 'block/jacketed_pipe/bolt',
                   'pipe': 'create:block/pipes', 'particle': NS + 'block/jacketed_pipe/jacket'}
RETIRED = ('heat_exchanger_support', 'heat_exchanger_casing', 'heat_exchanger_cover', 'heat_exchanger_tubes', 'heat_exchanger', 'large_heat_exchanger')
NAMES = {
    'fluid_heat_exchanger': ('Fluid Heat Exchanger', '流体熱交換器', '流体换热器'),
    'heat_exchanger_controller': ('Fluid Heat Exchanger Controller', '流体熱交換器の制御部', '流体换热器控制器'),
    'large_heat_exchanger_controller': ('Large Shell-and-Tube Heat Exchanger Controller', '大型シェル＆チューブ式熱交換器の制御部', '大型管壳式换热器控制部'),
    'jacketed_pipe': ('Jacketed Pipe', '水冷ジャケット管', '夹套管'),
    'jacketed_pipe_controller': ('Jacketed Pipe Controller', '水冷ジャケット管の制御部', '夹套管控制部'),
}
SIDES = ('north', 'south', 'east', 'west', 'up', 'down')
ITEMS = {'iron_pipe': ('Iron Pipe', '鉄パイプ', '铁管')}
# Create's tank models put their top on the positive end of the axis once turned.
TURNS = {'north': {'x': 270}, 'south': {'x': 270}, 'east': {'x': 270, 'y': 270}, 'west': {'x': 270, 'y': 270}}
PLACES = 13


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, ensure_ascii=False, indent=2) + '\n')


def box(bounds, texture, sides=SIDES, **faces):
    x, y, z, X, Y, Z = bounds
    uv = {'north': [16 - X, 16 - Y, 16 - x, 16 - y], 'south': [x, 16 - Y, X, 16 - y], 'west': [z, 16 - Y, Z, 16 - y],
          'east': [16 - Z, 16 - Y, 16 - z, 16 - y], 'up': [x, z, X, Z], 'down': [x, 16 - Z, X, 16 - z]}
    return {'from': [x, y, z], 'to': [X, Y, Z],
            'faces': {side: {'texture': '#' + faces.get(side, texture), 'uv': [max(0, min(16, n)) for n in uv[side]]} for side in sides}}


def model(path, elements):
    write(A / 'models/block' / (path + '.json'), {'parent': 'minecraft:block/block', 'textures': JACKET_TEXTURES, 'elements': elements})
    return NS + 'block/' + path


def octagon(apothem, z0, z1, texture, sides=SIDES):
    """An octagonal prism along the run: two crossed bars for the flat sides and four plates turned 45 degrees for the corners."""
    half = apothem * 0.41421356
    r = lambda n: round(n, 3)
    elements = [box((r(8 - apothem), r(8 - half), z0, r(8 + apothem), r(8 + half), z1), texture, sides),
                box((r(8 - half), r(8 - apothem), z0, r(8 + half), r(8 + apothem), z1), texture, sides)]
    thick = apothem / 2
    reach = (apothem - thick / 2) * 0.70710678
    for sx, sy in ((1, 1), (-1, 1), (-1, -1), (1, -1)):
        cx, cy = 8 + sx * reach, 8 + sy * reach
        plate = box((r(cx - half), r(cy - thick / 2), z0, r(cx + half), r(cy + thick / 2), z1), texture, sides)
        plate['faces'] = {side: {**face, 'uv': [5, 5, 11, 11] if side in ('north', 'south') else [5, z0, 11, z1] if side in ('up', 'down') else [z0, 5, z1, 11]}
                          for side, face in plate['faces'].items()}
        plate['rotation'] = {'angle': -45 if sx == sy else 45, 'axis': 'z', 'origin': [r(cx), r(cy), 8]}
        elements.append(plate)
    return elements


def jacket_cell(segment):
    """A straight Create fluid pipe closed in an octagonal steel jacket. A run's ends close with a bolted flange, through which the
    pipe comes out; the jacket's nozzles are on the top of the first block and the bottom of the last."""
    first, last = segment in (0, 3), segment in (2, 3)
    elements = octagon(6, 4 if last else 0, 12 if first else 16, 'jacket')
    for z0, z1, bolts in ((12, 14, 14), (2, 4, 1)) if first and last else ((12, 14, 14),) if first else ((2, 4, 1),) if last else ():
        elements += octagon(7.5, z0, z1, 'flange')
        for angle in range(8):
            x = 8 + 6.4 * (1, 0.7071, 0, -0.7071, -1, -0.7071, 0, 0.7071)[angle]
            y = 8 + 6.4 * (0, 0.7071, 1, 0.7071, 0, -0.7071, -1, -0.7071)[angle]
            elements.append(box((round(x - .5, 3), round(y - .5, 3), bolts, round(x + .5, 3), round(y + .5, 3), bolts + 1), 'bolt'))
        mouth = z1 if z0 == 12 else 0
        elements.append({'from': [4, 4, mouth], 'to': [12, 12, mouth + 2], 'faces': {
            **{side: {'texture': '#pipe', 'uv': [0, 0, 4, 1], 'rotation': 90 if side in ('east', 'west') else 0} for side in ('east', 'west', 'up', 'down')},
            ('south' if z0 == 12 else 'north'): {'texture': '#pipe', 'uv': [11, 11, 16, 16]}}})
    if first and not last:
        elements += octagon(6.6, 9, 9.8, 'flange') + octagon(6.6, 10.6, 11.4, 'flange')
    nozzle = lambda z, y0, y1, f0, f1: [box((6, y0, z - 2, 10, y1, z + 2), 'flange'), box((5, f0, z - 3, 11, f1, z + 3), 'flange')]
    if first: elements += nozzle(9 if last else 7, 13, 15, 15, 16)
    if last: elements += nozzle(7 if first else 9, 1, 3, 0, 1)
    return elements


def textures():
    """The jacketed pipe's stainless jacket, its darker flanges and bright bolt heads; the core is Create's own pipe texture."""
    from PIL import Image
    folder = A / 'textures/block/jacketed_pipe'
    folder.mkdir(parents=True, exist_ok=True)
    def paint(name, base, marks):
        image = Image.new('RGBA', (16, 16), base)
        for colour, cells in marks:
            for x, y, w, h in cells:
                for px in range(x, x + w):
                    for py in range(y, y + h): image.putpixel((px, py), colour)
        image.save(folder / f'{name}.png')
    paint('jacket', (172, 179, 188, 255), [((182, 189, 197, 255), [(0, 2, 16, 2), (1, 9, 4, 2), (10, 11, 4, 2)]),
                                          ((162, 169, 178, 255), [(6, 6, 4, 2), (0, 14, 16, 1)])])
    paint('flange', (132, 139, 148, 255), [((156, 163, 172, 255), [(0, 0, 16, 1), (0, 0, 1, 16)]), ((104, 110, 118, 255), [(0, 15, 16, 1), (15, 0, 1, 16)]),
                                           ((118, 125, 134, 255), [(4, 4, 2, 2), (10, 9, 2, 2), (5, 11, 2, 2)])])
    paint('bolt', (198, 204, 211, 255), [((120, 126, 134, 255), [(8, 0, 8, 16), (0, 8, 8, 8)])])
    iron_pipe()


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
    for block in ('heat_exchanger_controller', 'large_heat_exchanger_controller'):
        write(A / 'blockstates' / f'{block}.json', {'variants': {f'facing={facing}': {'model': 'minecraft:block/iron_block', **turn} for facing, turn in TURNS.items()}})
    write(A / 'models/item/iron_pipe.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': NS + 'item/iron_pipe'}})
    alone = model('jacketed_pipe/single', jacket_cell(3))
    variants = {'formed=false': {'model': alone}}
    for segment in range(4):
        path = model(f'jacketed_pipe/cell_{segment * PLACES}', jacket_cell(segment))
        for place in range(PLACES):
            for facing, angle in FACINGS:
                variants[f'cell={segment * PLACES + place},facing={facing},formed=true'] = {'model': path, 'y': angle}
    write(A / 'blockstates/jacketed_pipe.json', {'variants': variants})
    write(A / 'models/item/jacketed_pipe.json', {'parent': alone})
    write(A / 'blockstates/jacketed_pipe_controller.json', {'variants': {
        f'facing={facing}': {'model': NS + 'block/jacketed_pipe/cell_0', 'y': angle} for facing, angle in FACINGS}})
    # Cell models no longer in use by the numbering.
    for path in (A / 'models/block/jacketed_pipe').glob('cell_*.json'):
        if int(path.stem[5:]) % PLACES: path.unlink()


def write_model(path, value):
    write(A / 'models/block' / (path + '.json'), value)
    return NS + 'block/' + path


def data():
    loot = lambda drop: {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': NS + drop}],
                                                                'conditions': [{'condition': 'minecraft:survives_explosion'}]}]}
    for block in NAMES:
        table = {'type': 'minecraft:block', 'pools': []} if block == 'large_heat_exchanger_controller' else loot('fluid_heat_exchanger' if block == 'heat_exchanger_controller' else block.removesuffix('_controller'))
        if block.startswith('jacketed_pipe'):
            table['pools'].append({**table['pools'][0], 'entries': [{'type': 'minecraft:item', 'name': 'create:fluid_pipe'}]})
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
    for folder in ('heat_exchanger', 'large_heat_exchanger', 'thermal_control/exchanger_core', 'thermal_control/exchanger_roof', 'thermal_control/exchanger_support', 'thermal_control/assembled_cover',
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
    jacket = Structure(11, 5)
    for index in range(4):
        segment = 0 if index == 0 else 2 if index == 3 else 1
        at = (3 + index, 2, 4)
        if index == 0: jacket.block(*at, NS + 'jacketed_pipe_controller', facing='east', axis='x', lit='false')
        else: jacket.block(*at, NS + 'jacketed_pipe', formed='true', cell=str(segment * PLACES), facing='east')
    tank(jacket, 0, 2, 4); jacket.pump(1, 2, 4, 'east'); pipe(jacket, 2, 2, 4, 'east', 'west')
    pipe(jacket, 7, 2, 4, 'east', 'west'); jacket.pump(8, 2, 4, 'east'); tank(jacket, 9, 2, 4)
    tank(jacket, 3, 3, 7); jacket.pump(3, 3, 6, 'north'); pipe(jacket, 3, 3, 5, 'north', 'south'); pipe(jacket, 3, 3, 4, 'south', 'down')
    pipe(jacket, 6, 1, 4, 'up', 'south'); pipe(jacket, 6, 1, 5, 'north', 'south'); jacket.pump(6, 1, 6, 'south'); tank(jacket, 6, 1, 7)
    save(jacket, 'jacketed_pipe')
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
        'jacketed_pipe': ({'size': 11, 'height': 5, 'scale': .6, 'formed': 'step_1', 'components': ['jacketed_pipe']}, [
            ({'target': [3, 2, 4], 'reveal': [3, 2, 4, 6, 2, 4], 'item': 'create:fluid_pipe'},
             ('Run an ordinary fluid pipe straight and level where the fluid is to be cooled or heated.',
              '冷却・加熱したい場所に、普通の液体パイプを水平に真っすぐ通します。',
              '在需要冷却或加热的位置，水平笔直地铺设普通流体管道。')),
            ({'target': [4, 2, 4], 'use': NS + 'jacketed_pipe'},
             ('Right-click the pipe with a jacketed pipe to close a jacket around it. One to eight jackets in a line make one exchanger; one already works, a longer line moves more heat.',
              '水冷ジャケット管を持ってパイプを右クリックすると、パイプの周りにジャケットが付きます。一直線に1～8個つなげると1台の熱交換器になります。1個でも動き、長いほど多くの熱を移します。',
              '手持夹套管右键点击管道，即可在管道外套上夹套。直线连续1～8格组成一台换热器。一格即可工作，越长传热越多。')),
            ({'target': [2, 2, 4], 'reveal': [0, 1, 0, 10, 4, 10]},
             ('The process fluid runs through the core from end to end. Cooling water enters the jacket at the top of the first block and leaves at the bottom of the last.',
              '処理する流体は中心の管を端から端へ流れます。冷却水は最初のブロックの上面からジャケットへ入り、最後のブロックの下面から出ます。',
              '工艺流体沿内管从一端流到另一端。冷却水从第一格顶面进入夹套，从最后一格底面流出。')),
            ({'target': [4, 2, 4], 'speed': 64},
             ('Heat passes by itself from the hotter stream to the colder, with no power or setting.',
              '熱は温度の高い流れから低い流れへ自動で移ります。動力も設定も要りません。', '热量自动从较热的流体传向较冷的流体，无需动力或设定。')),
        ]),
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
    titles = {'jacketed_pipe': ('Jacketed pipe', '水冷ジャケット管', '夹套管'), 'fluid_heat_exchanger': ('Fluid heat exchanger', '流体熱交換器', '流体换热器')}
    built = {lesson: {'id': lesson, **extra, 'steps': [{'key': f'step_{i}', **step} for i, (step, _) in enumerate(steps)]}
             for lesson, (extra, steps) in texts.items()}
    # The new lessons take the retired rack's place in the catalogue, or keep their own on a later run.
    rebuilt = []
    for entry in catalog:
        if entry['id'] in ('reactor_plant_preheat', 'jacketed_pipe'): rebuilt += list(built.values())
        elif entry['id'] not in built and not entry['id'].startswith('reactor_plant_preheat'): rebuilt.append(entry)
    write(path, rebuilt)
    # The Ponder text's source is tools/data/ponder_lessons.json, which generate_ponder_language reads; the retired exchangers' guides go.
    source = ROOT / 'tools/data/ponder_lessons.json'
    guides = {k: v for k, v in json.loads(source.read_text()).items() if not k.startswith(('guide.heat_exchanger.', 'guide.large_heat_exchanger.'))}
    for lesson, (_, steps) in texts.items():
        if lesson == 'jacketed_pipe': continue
        guides[f'guide.{lesson}.title'] = dict(zip(('en_us', 'ja_jp', 'zh_cn'), titles[lesson]))
        for i, (_, text) in enumerate(steps): guides[f'guide.{lesson}.step_{i}'] = dict(zip(('en_us', 'ja_jp', 'zh_cn'), text))
    write(source, guides)
    for index, language in enumerate(('en_us', 'ja_jp', 'zh_cn')):
        lang = A / 'lang' / f'{language}.json'
        strings = json.loads(lang.read_text())
        for key in [k for k in strings if 'reactor_plant_preheat' in k or k.startswith(SHARED + 'guide.heat_exchanger.') or k.startswith(SHARED + 'guide.large_heat_exchanger.')]: del strings[key]
        for name in RETIRED: strings.pop('block.' + NS.replace(':', '.') + name, None)
        for name, names in NAMES.items(): strings['block.' + NS.replace(':', '.') + name] = names[index]
        for name, names in ITEMS.items(): strings['item.' + NS.replace(':', '.') + name] = names[index]
        strings['message.create_refinery_n_reactors.jacketed_pipe.straight'] = (
            'Right-click a straight, level fluid pipe to fit the jacket', '水平で真っすぐな液体パイプを右クリックして取り付けます', '请右键点击水平笔直的流体管道来安装夹套')[index]
        for lesson, (_, steps) in texts.items():
            strings[SHARED + f'guide.{lesson}.title'] = titles[lesson][index]
            for i, (_, text) in enumerate(steps): strings[SHARED + f'guide.{lesson}.step_{i}'] = text[index]
        write(lang, strings)
    ponder_titles()


if __name__ == '__main__':
    textures()
    assets()
    data()
    retire()
    tutorials()
    print('Generated the jacketed pipe, their models, lessons and names')
