#!/usr/bin/env python3
"""DCS terminal Ponder: structure plus en/ja/zh captions. The scene itself is InstrumentPonderScenes.dcsTerminal."""
import json, sys
sys.path.insert(0, 'tools')
from generate_reactor_assets import A, NS
from generate_petrochemical_ponder import Structure, OUT

SIDES = ('east', 'west', 'north', 'south', 'up', 'down')
s = Structure(7, 4)
s.block(2, 1, 3, 'create:fluid_tank', bottom='true', top='true', shape='plain')
s.block(2, 1, 4, NS + 'instrument_link', facing='south', linked='true')
s.block(5, 1, 2, 'minecraft:stone')
s.block(5, 1, 3, NS + 'dcs_terminal', facing='south', face='wall')
s.save('dcs_terminal')
(A / 'ponder/plant/dcs_terminal.nbt').write_bytes((OUT / 'dcs_terminal.nbt').read_bytes())
(OUT / 'dcs_terminal.nbt').unlink()

texts = {
 'title': ('The DCS terminal and the P&ID screen', 'DCS端末とP&ID画面', 'DCS终端与P&ID画面'),
 'place': ('Place a DCS terminal on a wall, floor or ceiling. The block you click decides which of its four gauge slots is filled first.',
   'DCS端末を壁・床・天井に設置します。クリックした位置が、4つあるゲージスロットのうち最初に埋まるスロットになります。',
   '把DCS终端装在墙、地面或天花板上，点击的位置决定四个仪表槽中先填入哪一个。'),
 'copy': ("Sneak and right-click an instrument link with the terminal item to copy its plant network into it. Sneaking on a filled slot copies that slot's network.",
   'スニークしながら計装リンクを端末アイテムで右クリックすると、プラントネットワークがコピーされます。埋まったスロットをスニーククリックしても、そのネットワークをコピーできます。',
   '手持终端物品潜行右键仪表链接，可复制工厂网络；对已装好的槽位潜行右键同样可复制。'),
 'slots': ('Use more terminal items on the empty quadrants of the face to add up to four slots. A slot cannot be removed alone: breaking the block drops one item per slot.',
   '端末アイテムを面の空いている区画に使うと、最大4スロットまで増やせます。スロットを1つだけ外すことはできず、ブロックを壊すとスロット数ぶんのアイテムが落ちます。',
   '对正面空着的象限继续使用终端物品，最多可加到四个槽位。槽位无法单独拆除，破坏方块会掉落与槽位数相同的物品。'),
 'open': ('Right-click a slot to open the P&ID screen of its network: every instrument link node with its pipe runs, live values and valve openings.',
   'スロットを右クリックすると、そのネットワークのP&ID画面が開きます。計装リンクの各ノード、配管、実測値、調節弁の開度を確認できます。',
   '右键槽位即可打开该网络的P&ID画面，查看各仪表链接节点、管线、实时数值和调节阀开度。'),
 'commands': ('Select a valve on the screen and set its opening or setpoint: the DCS writes the same setting you would set in the field, to the valve, its local loop or its instrument panel. Four presets save and restore all valve settings at once; press a preset twice to run it.',
   '画面で調節弁を選んで開度や設定値を指定すると、現地で設定するのと同じ値が調節弁・現地ループ・計装パネルに書き込まれます。4つのプリセットで全調節弁の設定をまとめて保存・復元でき、実行はプリセットを2回押します。',
   '在画面中选中调节阀并设置开度或设定值，DCS会像现场操作一样写入阀门、就地回路或仪表盘。四个预设可一次保存并恢复全部阀门设定，需连按两次预设才会执行。'),
 'interlock': ('Select a non-valve node, press Add interlock and click a control valve to write a rule: when a reading crosses its threshold the valve is forced to its trip opening, beating any loop or command. The trip is latched until you press Reset, which works only once the condition has cleared.',
   '弁以外のノードを選んで「インターロック追加」を押し、調節弁をクリックするとルールを作成できます。計測値がしきい値を超えると、調節弁はループや操作に関係なくトリップ時開度に固定され、ラッチされます。復帰は条件が解消してから「リセット」を押したときだけ可能です。',
   '选中非阀门节点，点击“添加联锁”再点击调节阀即可创建规则：测量值越过阈值时，阀门无视回路和指令，被强制到跳闸开度并自保持，只有条件解除后按“复位”才能恢复。'),
 'face': ('Each slot shows the tag of the node chosen on the screen with a bar for its level, or a valve\'s opening, and blinks red on alarm.',
   '各スロットには、画面で選んだノードのタグ番号と、液位または調節弁の開度のバーが表示され、警報時は赤く点滅します。',
   '每个槽位显示在画面中选定节点的位号，以及液位或调节阀开度的条形图，报警时红色闪烁。')}
for lang, i in (('en_us', 0), ('ja_jp', 1), ('zh_cn', 2)):
    p = A / 'lang' / f'{lang}.json'
    raw = p.read_bytes().decode('utf-8')
    nl = '\r\n' if '\r\n' in raw else '\n'
    data = json.loads(raw)
    for key, v in texts.items():
        data[f'create_refinery_n_reactors.ponder.shared.dcs_terminal.{key}'] = v[i]
    data['create_refinery_n_reactors.ponder.dcs_terminal.header'] = texts['title'][i]
    p.write_bytes((json.dumps(data, ensure_ascii=False, indent=2).replace('\n', nl) + nl).encode('utf-8'))
