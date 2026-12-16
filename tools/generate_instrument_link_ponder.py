#!/usr/bin/env python3
"""Instrument link Ponder: structure plus en/ja/zh captions. The scene itself is InstrumentPonderScenes.instrumentLink."""
import json, sys
sys.path.insert(0, 'tools')
from generate_reactor_assets import A, NS
from generate_petrochemical_ponder import Structure, OUT

SIDES = ('east', 'west', 'north', 'south', 'up', 'down')
s = Structure(7, 4)
s.block(2, 1, 3, 'create:fluid_tank', bottom='true', top='true', shape='plain')
s.block(3, 1, 3, 'create:fluid_pipe', **{d: str(d in ('east', 'west')).lower() for d in SIDES}, waterlogged='false')
s.block(4, 1, 3, NS + 'smart_control_pipe', axis='x')
s.block(5, 1, 1, 'minecraft:stone')
for pos in ((2, 1, 4), (4, 1, 4), (5, 1, 2)):
    s.block(*pos, NS + 'instrument_link', facing='south', linked='false')
s.save('instrument_link')
(A / 'ponder/plant/instrument_link.nbt').write_bytes((OUT / 'instrument_link.nbt').read_bytes())
(OUT / 'instrument_link.nbt').unlink()

texts = {
 'title': ('Instrument links and frequencies', '計装リンクと周波数', '仪表链接与频率'),
 'place': ('Place an instrument link on the side of a machine, tank, smart control pipe or fluid pipe, like a redstone link. The lamp lights once it reads a device.',
   '計装リンクを機械・タンク・スマート制御パイプ・流体パイプの側面に、レッドストーンリンクのように取り付けます。機器を読み取るとランプが点灯します。',
   '像红石连接器一样把仪表链接装在机器、储罐、智能控制管道或流体管道的侧面，读取到设备后指示灯亮起。'),
 'frequency': ('Like a redstone link, it has two frequency slots: right-click each with an item. Links and boards with the same two items belong to the same plant network.',
   'レッドストーンリンクと同じく周波数スロットが2つあり、それぞれにアイテムを持って右クリックして設定します。同じ2つのアイテムのリンクとボードは、同じプラントネットワークに属します。',
   '和红石连接器一样有两个频率槽，手持物品分别右键设置。两个物品相同的链接与看板属于同一个工厂网络。'),
 'master': ('On a multiblock it reads the whole machine through its master, so any block of the tank will do. The P&ID tag, here TK-101, is assigned automatically.',
   '多ブロック機器では、どのブロックに付けてもマスターを通して機器全体を読み取ります。P&IDのタグ番号（ここではTK-101）は自動で付きます。',
   '装在多方块机器的任意一格都会通过主方块读取整台设备，P&ID位号（此处为TK-101）自动分配。'),
 'second': ('A second link with the same frequency on the control valve joins the same network. It is tagged CV-101.',
   '調節弁に付けた同じ周波数のリンクは、同じネットワークに参加します。タグ番号はCV-101になります。',
   '装在调节阀上、频率相同的链接加入同一网络，位号为CV-101。'),
 'goggles': ('Look at a link with goggles to read its tag number and its network.',
   'ゴーグルでリンクを見ると、タグ番号とネットワークを確認できます。',
   '戴护目镜查看链接，可读取位号与所属网络。'),
 'unlinked': ('On a plain block with no device the lamp stays off: it is not linked and joins no measurement.',
   '機器のない普通のブロックに付けるとランプは消えたままで、未接続のため計測に加わりません。',
   '装在没有设备的普通方块上时指示灯不亮，表示未连接，不参与测量。')}
for lang, i in (('en_us', 0), ('ja_jp', 1), ('zh_cn', 2)):
    p = A / 'lang' / f'{lang}.json'
    raw = p.read_bytes().decode('utf-8')
    nl = '\r\n' if '\r\n' in raw else '\n'
    data = json.loads(raw)
    for key, v in texts.items():
        data[f'create_refinery_n_reactors.ponder.shared.instrument_link.{key}'] = v[i]
    data['create_refinery_n_reactors.ponder.instrument_link.header'] = texts['title'][i]
    p.write_bytes((json.dumps(data, ensure_ascii=False, indent=2).replace('\n', nl) + nl).encode('utf-8'))
