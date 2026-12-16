#!/usr/bin/env python3
"""Field transmitter Ponder: structure plus en/ja/zh captions. The scene itself is InstrumentPonderScenes.fieldTransmitter."""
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
for pos, linked in (((2, 1, 4), 'true'), ((4, 1, 4), 'true'), ((5, 1, 2), 'false')):
    s.block(*pos, NS + 'field_transmitter', facing='south', face='wall', linked=linked)
s.save('field_transmitter')
(A / 'ponder/plant/field_transmitter.nbt').write_bytes((OUT / 'field_transmitter.nbt').read_bytes())
(OUT / 'field_transmitter.nbt').unlink()

texts = {
 'title': ('Field transmitters of the plant network', '計装トランスミッタでプラントネットワークを作る', '用现场变送器组建工厂网络'),
 'place': ('Place a field transmitter on the side of a machine, tank, smart control pipe or fluid pipe, like a lever. The lamp is green once it reads a device.',
   'トランスミッタを機械・タンク・スマート制御パイプ・流体パイプの側面に、レバーのように取り付けます。機器を読み取るとランプが緑になります。',
   '像拉杆一样把现场变送器装在机器、储罐、智能控制管道或流体管道上，读取到设备后指示灯变绿。'),
 'master': ('On a multiblock it reads the whole machine through its master, so any block of the tank will do. The P&ID tag, here TK-101, is assigned automatically.',
   '多ブロック機器では、どのブロックに付けてもマスターを通して機器全体を読み取ります。P&IDのタグ番号（ここではTK-101）は自動で付きます。',
   '装在多方块机器的任意一格都会通过主方块读取整台设备，P&ID位号（此处为TK-101）自动分配。'),
 'copy': ('Sneak and right-click a placed transmitter with a transmitter item to copy its network into the item.',
   'スニークしながら設置済みのトランスミッタを、手持ちのトランスミッタで右クリックすると、ネットワークIDがアイテムにコピーされます。',
   '手持变送器潜行右键已放置的变送器，可将其网络ID复制到物品中。'),
 'second': ('A transmitter placed from that item joins the same network. On the control valve it is tagged CV-101.',
   'そのアイテムから設置したトランスミッタは同じネットワークに参加します。調節弁に付けるとタグ番号はCV-101になります。',
   '用该物品放置的变送器加入同一网络，装在调节阀上的位号为CV-101。'),
 'goggles': ('Look at a transmitter with goggles to read its tag number and its network.',
   'ゴーグルでトランスミッタを見ると、タグ番号とネットワークを確認できます。',
   '戴护目镜查看变送器，可读取位号与所属网络。'),
 'unlinked': ('On a plain block with no device the lamp stays red: it is not linked and joins no measurement.',
   '機器のない普通のブロックに付けるとランプは赤のままで、未接続のため計測に加わりません。',
   '装在没有设备的普通方块上时指示灯保持红色，表示未连接，不参与测量。')}
for lang, i in (('en_us', 0), ('ja_jp', 1), ('zh_cn', 2)):
    p = A / 'lang' / f'{lang}.json'
    raw = p.read_bytes().decode('utf-8')
    nl = '\r\n' if '\r\n' in raw else '\n'
    data = json.loads(raw)
    for key, v in texts.items():
        data[f'create_refinery_n_reactors.ponder.shared.field_transmitter.{key}'] = v[i]
    data['create_refinery_n_reactors.ponder.field_transmitter.header'] = texts['title'][i]
    p.write_bytes((json.dumps(data, ensure_ascii=False, indent=2).replace('\n', nl) + nl).encode('utf-8'))
