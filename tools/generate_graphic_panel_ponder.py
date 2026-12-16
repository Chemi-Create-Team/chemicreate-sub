#!/usr/bin/env python3
"""Process graphic panel Ponder: structure plus en/ja/zh captions. The scene itself is GraphicPanelPonderScenes.panel."""
import json, sys
sys.path.insert(0, 'tools')
from generate_reactor_assets import A, NS
from generate_petrochemical_ponder import Structure, OUT

SIDES = ('east', 'west', 'north', 'south', 'up', 'down')
s = Structure(7, 4)
for x in range(7):
    for y in range(1, 4): s.block(x, y, 0, 'minecraft:stone_bricks')
for x in range(1, 4):
    for y in (2, 3): s.block(x, y, 1, NS + 'process_graphic_panel', facing='south')
s.block(1, 1, 3, 'create:fluid_tank', bottom='true', top='true', shape='plain')
s.block(5, 1, 3, 'create:fluid_tank', bottom='true', top='true', shape='plain')
for x in (2, 4): s.block(x, 1, 3, 'create:fluid_pipe', **{d: str(d in ('east', 'west')).lower() for d in SIDES}, waterlogged='false')
s.block(3, 1, 3, NS + 'smart_control_pipe', axis='x')
s.save('process_graphic_panel')
(A / 'ponder/plant/process_graphic_panel.nbt').write_bytes((OUT / 'process_graphic_panel.nbt').read_bytes())
(OUT / 'process_graphic_panel.nbt').unlink()

texts = {
 'title': ('The process graphic panel', 'グラフィックパネル', '流程图形面板'),
 'place': ('Place graphic panels side by side on a wall. Panels that face the same way join into one screen of up to 8x6 blocks, and every block adds a 2x2 grid of slots.',
   'グラフィックパネルを壁に並べて設置します。同じ向きのパネルは最大8×6ブロックの1枚の画面に結合し、1ブロックにつき2×2のスロットが加わります。',
   '把流程图形面板并排装在墙上。朝向相同的面板会合并为最大8×6方块的一块屏幕，每个方块增加2×2个槽位。'),
 'link': ('Right-click a tank, vessel or valve with the Instrument Link Tool to remember it, then right-click the panel. The whole connected plant is scanned and every piece of equipment gets a slot; sneak-click the panel to scan again after you change the plant.',
   '計装リンクツールでタンク・塔槽類・調節弁を右クリックして起点を記憶させ、続けてパネルを右クリックします。つながったプラント全体が走査され、各設備がスロットに割り当てられます。プラントを改造したあとは、パネルをスニーククリックして再走査します。',
   '用仪表连接工具右键储罐、容器或调节阀记下起点，再右键面板。整个相连的工厂会被扫描，每台设备分到一个槽位；改造工厂后，潜行右键面板即可重新扫描。'),
 'layout': ('The layout follows the real positions: equipment further left in the plant appears further left on the panel, and higher equipment appears higher. Lines follow the piping in the colour of the fluid, and bright dots run downstream only while fluid is really flowing.',
   '配置は実際の位置関係に従います。プラントで左にある設備はパネルでも左に、高い位置にある設備は上に表示されます。配管は流体の色で結ばれ、実際に流れているときだけ光点が下流へ流れます。',
   '布局与实际位置一致：工厂里靠左的设备在面板上也靠左，位置更高的设备显示得更高。管线按流体颜色连接，只有流体真正流动时才会有光点流向下游。'),
 'led': ('The ring shows the fill level, the valve opening or the running state. The corner LED is green when normal or satisfied, blinking blue while the vessel is requesting a refill, yellow while it waits for a temperature, pressure or other condition, and red on an alarm or a blocked line.',
   'リングは充填率・弁開度・運転状態を表します。隅のLEDは、正常または目標達成で緑、補充要求中は青の点滅、温度・圧力などの条件待ちは黄、警報や閉塞は赤です。',
   '圆环表示液位、阀门开度或运行状态。角上的指示灯：正常或已达目标为绿色，请求补充时蓝色闪烁，等待温度、压力等条件时为黄色，报警或堵塞时为红色。'),
 'goggles': ('Look at a slot while wearing engineer\'s goggles to read that equipment in the usual goggle format: status, process, storage, conditions, equipment and throughput.',
   'エンジニアゴーグルを着けてスロットを見ると、その設備の状態・工程・貯蔵量・条件・設備・処理量が通常のゴーグル表示で読み取れます。',
   '戴上工程师护目镜看向槽位，即可用常规护目镜格式读取该设备的状态、工序、储量、条件、设备与处理量。'),
 'settings': ('Right-click a vessel to set its target level and restart threshold, and to switch on pull mode: when the level falls to the restart threshold the panel opens the unlinked control valves upstream, and closes them again at the target. Emergency stop holds the valves shut.',
   '槽類のスロットを右クリックすると、目標レベルと再開しきい値を設定し、プルモードを有効にできます。レベルが再開しきい値まで下がると上流の未リンク調節弁を開き、目標に達すると閉じます。緊急停止は弁を閉じたまま保持します。',
   '右键容器槽位可设置目标液位与重启阈值，并开启拉取模式：液位降到重启阈值时，面板会打开上游未连接的调节阀，达到目标后再关闭。紧急停止会把阀门保持关闭。')}
extra = {
 'gp.create_refinery_n_reactors.fill': ('Fill: %s%%', '充填率：%s%%', '液位：%s%%'),
 'gp.create_refinery_n_reactors.requesting': ('Requesting refill (restart %s%%, target %s%%)', '補充要求中（再開 %s%%・目標 %s%%）', '请求补充（重启 %s%%，目标 %s%%）'),
 'gp.create_refinery_n_reactors.satisfied': ('Satisfied (restart %s%%, target %s%%)', '目標達成（再開 %s%%・目標 %s%%）', '已达目标（重启 %s%%，目标 %s%%）'),
 'gp.create_refinery_n_reactors.unloaded': ('Equipment not loaded', '設備が読み込まれていません', '设备未加载'),
 'gp.create_refinery_n_reactors.node.target': ('Target level: %s%%', '目標レベル：%s%%', '目标液位：%s%%'),
 'gp.create_refinery_n_reactors.node.restart': ('Restart at: %s%%', '再開しきい値：%s%%', '重启阈值：%s%%'),
 'gp.create_refinery_n_reactors.node.pull': ('Pull mode', 'プルモード', '拉取模式'),
 'gp.create_refinery_n_reactors.node.estop': ('Emergency stop', '緊急停止', '紧急停止'),
 'gp.create_refinery_n_reactors.node.estop_on': ('Emergency stop: valves held closed', '緊急停止中：弁を全閉で保持', '紧急停止：阀门保持关闭'),
 'gp.create_refinery_n_reactors.node.on': ('On', '有効', '开'),
 'gp.create_refinery_n_reactors.node.off': ('Off', '無効', '关'),
 'gp.create_refinery_n_reactors.node.apply': ('Apply', '適用', '应用'),
 'gp.create_refinery_n_reactors.node.invalid': ('Restart must be below the target', '再開しきい値は目標より低くしてください', '重启阈值必须低于目标'),
}
for lang, i in (('en_us', 0), ('ja_jp', 1), ('zh_cn', 2)):
    p = A / 'lang' / f'{lang}.json'
    raw = p.read_bytes().decode('utf-8')
    nl = '\r\n' if '\r\n' in raw else '\n'
    data = json.loads(raw)
    for key, v in texts.items():
        data[f'create_refinery_n_reactors.ponder.shared.process_graphic_panel.{key}'] = v[i]
    data['create_refinery_n_reactors.ponder.process_graphic_panel.header'] = texts['title'][i]
    for key, v in extra.items(): data[key] = v[i]
    p.write_bytes((json.dumps(data, ensure_ascii=False, indent=2).replace('\n', nl) + nl).encode('utf-8'))
