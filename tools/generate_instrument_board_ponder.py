#!/usr/bin/env python3
"""Instrument board Ponder: structure plus en/ja/zh captions. The scene itself is GraphicPanelPonderScenes.panel."""
import json, sys
sys.path.insert(0, 'tools')
from generate_reactor_assets import A, NS
from generate_petrochemical_ponder import Structure, OUT

SIDES = ('east', 'west', 'north', 'south', 'up', 'down')
s = Structure(7, 4)
for x in range(7):
    for y in range(1, 4): s.block(x, y, 0, 'minecraft:stone_bricks')
for x in range(1, 4):
    for y in (2, 3): s.block(x, y, 1, NS + 'instrument_board', facing='south')
s.block(1, 1, 3, 'create:fluid_tank', bottom='true', top='true', shape='plain')
s.block(5, 1, 3, 'create:fluid_tank', bottom='true', top='true', shape='plain')
for x in (2, 4): s.block(x, 1, 3, 'create:fluid_pipe', **{d: str(d in ('east', 'west')).lower() for d in SIDES}, waterlogged='false')
s.block(3, 1, 3, NS + 'smart_control_pipe', axis='x')
for x in (1, 5): s.block(x, 1, 4, NS + 'instrument_link', facing='south', linked='true')
s.save('instrument_board')
(A / 'ponder/plant/instrument_board.nbt').write_bytes((OUT / 'instrument_board.nbt').read_bytes())
(OUT / 'instrument_board.nbt').unlink()

texts = {
 'title': ('The instrument board', '計装ボード', '仪表看板'),
 'place': ('Place instrument boards side by side on a wall. Boards that face the same way join into one screen of up to 8x6 blocks, and every block adds a 2x2 grid of gauges.',
   '計装ボードを壁に並べて設置します。同じ向きのボードは最大8×6ブロックの1枚の画面に結合し、1ブロックにつき2×2のゲージが加わります。',
   '把仪表看板并排装在墙上。朝向相同的看板会合并为最大8×6方块的一块屏幕，每个方块增加2×2个仪表位。'),
 'link': ('Put an instrument link on each device you want to see, here the two tanks, and give them the same frequency by right-clicking the two slots with items. The pipe run between them needs no link.',
   '表示したい機器ごとに計装リンクを付けます（ここでは2つのタンク）。2つのスロットをアイテムで右クリックして同じ周波数にします。間の配管にリンクは要りません。',
   '在每台想显示的设备上装一个仪表链接（此处为两个储罐），手持物品右键两个频率槽，设成相同频率。中间的管道不需要链接。'),
 'frequency': ('Set the same frequency on the board: its two slots are on the left edge of the bottom-left block.',
   'ボードにも同じ周波数を設定します。スロットは左下のブロックの左端にあります。',
   '在看板上设置相同的频率：频率槽位于左下角方块的左边缘。'),
 'layout': ('The board shows a frame like a factory gauge for each linked device, with its block icon and tag, joined by grey lines with an arrow in the flow direction.',
   'ボードにはリンクした機器ごとに、ファクトリーゲージのような枠にブロックのアイコンとタグ番号が表示され、流れの向きの矢印付きの灰色の線で結ばれます。',
   '看板为每台已链接的设备显示一个类似工厂仪表的框，带方块图标和位号，并用带流向箭头的灰色线连接。'),
 'passthrough': ('Pipes, pumps and valves without a link are not shown: the line simply passes through them. Put a link on the valve to get its own gauge.',
   'リンクのない配管・ポンプ・弁は表示されず、線はそれらを通り抜けます。弁にリンクを付けるとその弁のゲージが表示されます。',
   '没有链接的管道、泵和阀门不会显示，线路直接穿过它们。给阀门装上链接即可显示它自己的仪表。'),
 'led': ('The ring shows the fill level, the valve opening or the running state. The corner LED is green when normal or satisfied, blinking blue while the vessel is requesting a refill, yellow while it waits for a temperature, pressure or other condition, and red on an alarm or a blocked line.',
   'リングは充填率・弁開度・運転状態を表します。隅のLEDは、正常または目標達成で緑、補充要求中は青の点滅、温度・圧力などの条件待ちは黄、警報や閉塞は赤です。',
   '圆环表示液位、阀门开度或运行状态。角上的指示灯：正常或已达目标为绿色，请求补充时蓝色闪烁，等待温度、压力等条件时为黄色，报警或堵塞时为红色。'),
 'goggles': ('Look at a gauge while wearing engineer\'s goggles to read that device\'s own goggle readout.',
   'エンジニアゴーグルを着けてゲージを見ると、その機器自身のゴーグル表示が読み取れます。',
   '戴上工程师护目镜看向仪表，即可读取该设备自己的护目镜信息。'),
 'settings': ('Right-click a vessel gauge to set its target level and restart threshold, to switch on pull mode, and to use the emergency stop. In pull mode, when the level falls to the restart threshold the board opens the unlinked control valves upstream, and closes them again at the target. Emergency stop holds the valves shut.',
   '槽類のゲージを右クリックすると、目標レベルと再開しきい値の設定、プルモードの有効化、緊急停止ができます。プルモードでは、レベルが再開しきい値まで下がると上流の未リンク調節弁を開き、目標に達すると閉じます。緊急停止は弁を閉じたまま保持します。',
   '右键容器仪表可设置目标液位与重启阈值、开启拉取模式并使用紧急停止。拉取模式下，液位降到重启阈值时，看板会打开上游未连接的调节阀，达到目标后再关闭。紧急停止会把阀门保持关闭。')}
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
        data[f'create_refinery_n_reactors.ponder.shared.instrument_board.{key}'] = v[i]
    data['create_refinery_n_reactors.ponder.instrument_board.header'] = texts['title'][i]
    for key, v in extra.items(): data[key] = v[i]
    p.write_bytes((json.dumps(data, ensure_ascii=False, indent=2).replace('\n', nl) + nl).encode('utf-8'))
