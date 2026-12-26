#!/usr/bin/env python3
"""Ponder: building a lead-acid battery bank, filling it with electrolyte and wiring it. Run from the repository root."""
import json, sys
sys.path.insert(0, 'tools')
from generate_reactor_assets import A, NS
from generate_petrochemical_ponder import Structure, OUT, DIRECTIONS
import generate_ponder_language as language

ID = 'battery_bank'
SHARED = 'create_kombinat.ponder.shared.guide.'
LANGS = ('en_us', 'ja_jp', 'zh_cn')

s = Structure(7, 2)
s.block(2, 1, 3, NS + 'lead_acid_battery', facing='north', double='false', second_reversed='false', mount='up', flip='false')
s.block(3, 1, 3, NS + 'stainless_steel_pipe', **{side: str(side in ('east', 'west')).lower() for side in DIRECTIONS}, waterlogged='false')
s.block(4, 1, 3, NS + 'stainless_steel_pump', facing='west', waterlogged='false')
s.block(5, 1, 3, NS + 'corrosion_resistant_tank', bottom='true', top='true', shape='window')
s.block(4, 1, 2, 'create:creative_motor', facing='south')
s.save(ID)
(A / f'ponder/plant/{ID}.nbt').write_bytes((OUT / f'{ID}.nbt').read_bytes())
(OUT / f'{ID}.nbt').unlink()

TEXTS = {
    'title': ('Lead-acid battery banks', '鉛蓄電池を作る', '搭建铅酸蓄电池组'),
    'step_1': ('Fill an unfinished lead-acid battery with 500 mB of dilute sulfuric acid using an iron spout before placement.', '未完成の鉛蓄電池に鉄の注液器で希硫酸を500 mB注ぐと、設置できるようになります。', '用铁制注液器向未完成的铅酸蓄电池注入500 mB稀硫酸后即可放置。'),
    'step_2': ('Click near an edge of the support to orient the first battery. Red marks positive and black marks negative.',
        '台座のどの辺をクリックするかで1台目の向きが決まります。赤が正極、黒が負極です。',
        '点击底座不同的边来确定第一个蓄电池的方向。红色是正极，黑色是负极。'),
    'step_3': ('Right-click the exposed top of the same support with a second battery. The click position sets its side and polarity.',
        '2台目を持ち、同じ台座の上面が見えている部分を右クリックします。クリック位置で2台目の配置と極性が決まります。',
        '手持第二个蓄电池，右击同一底座露出的顶面。点击位置决定第二个蓄电池的位置和极性。'),
    'step_4': ('Pump dilute sulfuric acid from the corrosion-resistant tank through stainless steel pipes. Supply 500 mB per battery, or 1,000 mB for two.',
        '耐食タンクからステンレス製のポンプと配管で希硫酸を送ります。1台に500 mB、2台で合計1,000 mB必要です。',
        '用不锈钢泵和管道从耐腐蚀储罐输送稀硫酸。每个蓄电池需要500 mB，两个共需1,000 mB。'),
    'step_5': ('Use two 250 mB bottles of dilute sulfuric acid on one empty battery or a full bucket on two. An iron spout can fill a freshly crafted battery before placement.', '手で注ぐ場合は空の1台に希硫酸の瓶を2本、空の2台にはバケツ1杯を使います。クラフト直後なら鉄の注液器でも充填できます。', '一个空电池可用两瓶稀硫酸，两个空电池可用一整桶。刚合成的电池还可用铁制注液器注液。'),
    'step_6': ('For series wiring, connect the black post of one battery to the red post of the other with a CEE wire. Use the remaining posts for the circuit.',
        '直列接続では、片方の黒い端子ともう片方の赤い端子をCEEの電線でつなぎます。残る2本を外部回路につなぎます。',
        '串联时，用CEE电线将一个蓄电池的黑色端子连接到另一个的红色端子。其余两个端子接外部电路。'),
    'step_7': ('Filling a battery does not charge it. Apply a higher voltage to charge it, up to 200 V per battery at full charge.',
        '注液後は電池の電圧より高い電圧で充電します。満充電時の電圧は1台200 Vです。',
        '注液后需用更高的电压充电。充满时每个蓄电池的电压为200 V。'),
    'step_8': ('Wear goggles and look at a battery to check its stored energy and state of charge.', 'ゴーグルを装着して電池を見ると、その電池の蓄電量と充電率を確認できます。', '戴上护目镜看向电池，即可查看该电池的储存能量和荷电状态。'),
}
STEPS = [
    ([2, 1, 3], {'item': NS + 'empty_lead_acid_battery'}),
    ([2, 1, 3], {'reveal': [2, 1, 3, 2, 1, 3]}),
    ([2, 1, 3], {'use': NS + 'lead_acid_battery'}),
    ([4, 1, 3], {'reveal': [3, 1, 2, 5, 1, 3]}),
    ([2, 1, 3], {'item': NS + 'dilute_sulfuric_acid_bucket'}),
    ([2, 1, 3], {'use': 'electroenergetics:copper_wire_spool'}),
    ([2, 1, 3], {}),
    ([2, 1, 3], {'item': 'create:goggles'}),
]
COMPONENTS = ['lead_acid_battery', 'empty_lead_acid_battery']


def edit(path, change):
    raw = path.read_bytes().decode('utf-8'); newline = '\r\n' if '\r\n' in raw else '\n'
    data = change(json.loads(raw))
    path.write_bytes((json.dumps(data, ensure_ascii=False, indent=2).replace('\n', newline) + newline).encode('utf-8'))


edit(A / 'ponder/tutorials.json', lambda data: [t if t['id'] != ID else {'id': ID, 'size': 7, 'height': 2, 'components': COMPONENTS,
    'steps': [{'target': target, 'key': f'step_{i + 1}', **extra} for i, (target, extra) in enumerate(STEPS)]} for t in data])
ROOT = A.parents[4]
edit(ROOT / 'tools/data/ponder_lessons.json', lambda data: {**data, **{f'guide.{ID}.{key}': dict(zip(LANGS, texts)) for key, texts in TEXTS.items()}})
for index, lang in enumerate(LANGS):
    def change(strings):
        for key, texts in TEXTS.items():
            stem = SHARED + f'{ID}.{key}'
            strings[stem] = texts[index]
            if key == 'title': continue
            count = max(len(language.pages(t)) for t in texts)
            local = language.pages(texts[index])
            strings[stem + '.lesson_pages.count'] = str(len(local))
            for i in range(count): strings[f'{stem}.lesson_pages.{i}'] = local[min(i, len(local) - 1)]
        strings[f'create_kombinat.ponder.plant_{ID}.header'] = TEXTS['title'][index]
        return strings
    edit(A / 'lang' / f'{lang}.json', change)
print('Generated the battery bank Ponder')
