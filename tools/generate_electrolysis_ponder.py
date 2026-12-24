#!/usr/bin/env python3
"""Working 2x2 filter-press assemblies and captions shared by the equipment and material guides."""
import json
from pathlib import Path
import generate_petrochemical_ponder as p
from generate_electrolysis_cell import write

ROOT = Path(__file__).resolve().parents[1]
A = ROOT / 'src/main/resources/assets/create_kombinat'
NS = 'create_kombinat:'


def pipe(s, x, y, z, *sides):
    s.block(x, y, z, NS + 'stainless_steel_pipe', waterlogged='false', **{side: str(side in sides).lower() for side in p.DIRECTIONS})


def pump(s, x, y, z, facing):
    s.pump(x, y, z, facing)
    s.block(x, y, z + 1, 'create:cogwheel', axis='x', waterlogged='false')
    s.block(x - 1, y, z + 1, 'create:creative_motor', facing='east')


def unit(length=4, width=11, origin=(4, 2, 4)):
    """A row of cells on an iron plinth, independent terminals on each head; feed rises from below, the gases leave the two long sides."""
    s = p.Structure(width, 6)
    x, y, z = origin
    zz = z + 1 if length > 1 else z
    for n in range(length):
        joins = {'down': False, 'up': True, 'west': False, 'east': False, 'north': n > 0, 'south': n < length - 1}
        s.block(x, y, z + n, NS + 'stainless_steel_basin', axis='z', **{k: str(v).lower() for k, v in joins.items()})
        s.block(x, y + 1, z + n, NS + 'electrolysis_electrode_head', axis='z')
        if z + n != zz: s.block(x, y - 1, z + n, 'create:industrial_iron_block')
    # Feed from below, hydrogen-family gas west, oxygen-family gas east, caustic soda or recovered acid out of the far end.
    s.block(x - 3, y - 1, zz, 'create:fluid_tank', bottom='true', top='true', shape='window')
    pump(s, x - 2, y - 1, zz, 'east');pipe(s, x - 1, y - 1, zz, 'west', 'east');pipe(s, x, y - 1, zz, 'west', 'up')
    for px, facing in ((x - 1, 'west'), (x + 1, 'east')):
        pipe(s, px, y, zz, 'east', 'west')
        pump(s, px - 1 if facing == 'west' else px + 1, y, zz, facing)
        s.block(px - 2 if facing == 'west' else px + 2, y, zz, 'create:fluid_tank', bottom='true', top='true', shape='window')
    end = z + length
    pipe(s, x, y, end, 'north', 'south');s.pump(x, y, end + 1, 'south')
    s.block(x + 1, y, end + 1, 'create:cogwheel', axis='z', waterlogged='false');s.block(x + 1, y, end + 2, 'create:creative_motor', facing='north')
    s.block(x, y, end + 2, 'create:fluid_tank', bottom='true', top='true', shape='window')
    s.block(x - 2, y - 1, z - 2, 'electroenergetics:creative_battery')
    return s, (x, y, z - 1), (x, y - 1, zz), (x, y, zz)


TEXT = {
    'title': ('Stainless steel basin electrolysis', 'ステンレス鉢の電解槽', '不锈钢盆电解槽'),
    'shape': ('Line up stainless steel basins to form one trough. They are for electrolysis only and do not accept a Mechanical Mixer.', 'ステンレス鉢を一列に並べると内壁が消え、ひとつの槽になります。電解専用で、メカニカルミキサーは使えません。', '将不锈钢盆排成一列，内壁会消失并连成一个长槽。仅用于电解，无法使用动力搅拌器。'),
    'extend': ('Align up to eight basins along X or Z. Fit a head over every basin.', '東西か南北に最大8個の鉢を並べ、各鉢に電極ヘッドを載せます。', '沿东西或南北方向最多放八个盆，每个盆上放一个电极吊架。'),
    'panel': ('Each head has its own positive and negative terminals. Only powered heads react.', '各電極ヘッドに正負端子があり、給電されたヘッドだけが反応します。', '每个吊架都有独立的正负端子，仅通电的吊架发生反应。'),
    'head': ('Set an electrode head on every basin. Each head takes the direction of the basin below it.', '各鉢の上に電極ヘッドを載せます。向きは下の鉢に合わせて置かれます。', '在每个不锈钢盆上放一个电极吊架，方向自动对齐下方的盆。'),
    'plates': ('While a head is raised, right-click it with electrode plates, up to sixteen per head; funnels on top or at the sides work too. Sneak with an empty hand to take one back.', 'ヘッドが上がっている間に、電極板を持って右クリックで入れます。1個につき16枚まで、上面や側面のファンネルも使えます。しゃがんで素手で右クリックすると1枚戻ります。', '吊架升起时手持电极右键装入，每个最多16片，也可从顶部或侧面用漏斗。潜行空手右键取回一片。'),
    'rotation': ('Right-click a head empty-handed to lower or raise the entire row. No shaft is needed.', '空手でヘッドを右クリックすると、列全体の電極が上下します。回転動力は不要です。', '空手右击吊架即可升降整排电极，无需旋转动力。'),
    'feed': ('Feed from below or into the far end. Caustic soda and recovered acid leave the far end.', '原料は底面か奥の端面から入れます。苛性ソーダや再生酸は奥の端面から出ます。', '原料从底部或远端端面送入，苛性钠和再生酸从远端端面排出。'),
    'wire': ('Wire both terminals on top of each electrode head to CEE. At 400 V each plate uses 1 kW, or 700 W for nickel.', '各電極ヘッド上面の2端子をCEEに接続します。400 Vで極板1枚あたり通常1 kW、ニッケルは700 Wです。', '将每个电极吊架顶部两个端子接入CEE。400 V时普通极板每片消耗1 kW，镍极板700 W。'),
    'run': ('Right-click a head empty-handed to start. Current flows once all electrodes are down.', '空手で電極ヘッドを右クリックして起動します。全電極が下りきると通電します。', '空手右击吊架启动，电极全部降下后通电。'),
    'gas': ('Cathode and anode plates alternate in one trough. For a Z-axis row the low-X side gives hydrogen-family gas and the high-X side oxygen-family gas; swap X/Z for X-axis rows.', '陰極板と陽極板は1本の槽の中に交互に並びます。Z向きなら低いX側の側面から水素系、高いX側から酸素系が出ます。X向きではX/Zを入れ替えます。', '阴极板与阳极板在同一槽内交替排列。Z轴机组低X侧出氢类气体，高X侧出氧类；X轴机组交换X/Z。'),
    'controls': ('Use goggles to read electrical power. Right-click a head empty-handed again to stop.', 'ゴーグルで電力を確認できます。空手でもう一度ヘッドを右クリックすると停止します。', '使用护目镜查看电力。再次空手右击吊架停机。'),
    'blocked': ('A head that is not fully down or a full output stops the stack. Lower it or remove the products to resume.', '下りきっていないヘッドや満杯の出口があると止まります。ヘッドを下ろすか製品を回収すると再開します。', '吊架未完全降下或产物出口已满会停机，降下吊架或取走产物后恢复。'),
}


def main():
    old = p.OUT;p.OUT = A / 'ponder/plant'
    unit(8, 13, (5, 2, 2))[0].save('electrolysis_cell')
    p.OUT = old
    for lang, index in (('en_us', 0), ('ja_jp', 1), ('zh_cn', 2)):
        path = A / 'lang' / (lang + '.json');data = json.loads(path.read_text())
        data = {k: v for k, v in data.items() if not ('electrolyzer.' in k or 'basin_electrolysis' in k or k == f'block.{NS[:-1]}.electrolyzer_lid'
                                                   or k.startswith(f'{NS[:-1]}.ponder.shared.electrolysis_cell.hatch'))}
        for key, text in TEXT.items(): data[f'{NS[:-1]}.ponder.shared.electrolysis_cell.{key}'] = text[index].replace('%', '％')
        data[f'{NS[:-1]}.ponder.electrolysis_cell.header'] = TEXT['title'][index]
        write(path, data)
    obsolete = A / 'ponder/chemistry/electrolyzer.nbt'
    if obsolete.exists(): obsolete.unlink()


if __name__ == '__main__': main()
