#!/usr/bin/env python3
"""Smart control pipe and instrument panel Ponder: structures plus en/ja/zh captions. The scenes themselves are InstrumentPonderScenes."""
import json, sys
sys.path.insert(0, 'tools')
from generate_reactor_assets import A, NS
from generate_petrochemical_ponder import Structure, OUT

SIDES = ('east', 'west', 'north', 'south', 'up', 'down')

def line(s, valve_name, panels):
    s.block(1, 1, 3, 'create:fluid_tank', bottom='true', top='true', shape='plain')
    s.pump(2, 1, 3, 'east')
    s.block(3, 1, 3, NS + valve_name, axis='x')
    s.block(4, 1, 3, 'create:fluid_pipe', **{d: str(d in ('east', 'west')).lower() for d in SIDES}, waterlogged='false')
    s.block(5, 1, 3, 'create:fluid_tank', bottom='true', top='true', shape='plain')
    if panels:
        s.block(3, 1, 1, NS + 'instrument_panel', facing='south', attach='floor', left='false', right='true')
        s.block(4, 1, 1, NS + 'instrument_panel', facing='south', attach='floor', left='true', right='false')
        s.block(2, 1, 1, 'minecraft:redstone_lamp', lit='false')

for name, valve, panels in (('smart_control_pipe', 'smart_control_pipe', False), ('instrument_panel', 'smart_control_pipe', True)):
    s = Structure(7, 4)
    line(s, valve, panels)
    s.save(name)
    (A / f'ponder/plant/{name}.nbt').write_bytes((OUT / f'{name}.nbt').read_bytes())
    (OUT / f'{name}.nbt').unlink()

texts = {
 'smart_control_pipe': {
  'title': ('Holding a level with the smart control pipe', 'スマート制御パイプで液位を保つ', '用智能控制管道维持液位'),
  'place': ('Put the smart control pipe in a pipe between the pump and the machine. Here it feeds a fluid tank.',
    'スマート制御パイプをポンプと機械の間の配管に置きます。ここでは流体タンクへ送ります。',
    '将智能控制管道装在泵与机器之间的管道上，这里向流体タンク供液。'),
  'pair': ('Hold the smart control pipe and right-click the machine to control. The machine is outlined. Right-click it again to deselect.',
    'スマート制御パイプを持ち、制御したい機械を右クリックします。機械が枠で示されます。もう一度右クリックすると選択を解除します。',
    '手持智能控制管道，右键要控制的机器，机器会显示轮廓。再次右键可取消选择。'),
  'wrench': ('Right-click the placed valve with a wrench to switch between LEVEL and RATIO. Sneak and use the wrench to pick it up.',
    '置いた弁をレンチで右クリックすると、液位と比率が切り替わります。スニークしてレンチを使うと回収できます。',
    '用扳手右键已放置的阀门，可在液位与比例之间切换。潜行使用扳手可拾回。'),
  'local': ('With no panel, the valve controls the tank level by itself.',
    '盤を使わない場合、弁が単独でタンクの液位を制御します。',
    '不接仪表盘时，阀门独立控制储罐液位。'),
  'target': ('Right-click the valve to set the target level with Value Settings.',
    '弁を右クリックし、値設定で目標液位を決めます。',
    '右键阀门，用数值设置目标液位。'),
  'throttle': ('The valve opens wide while the level is low and closes down as it nears the target.',
    '液位が低い間は大きく開き、目標に近づくほど絞ります。',
    '液位低时阀门大开，接近目标时逐渐关小。'),
  'goggles': ('Look at the valve with goggles to read the level, the target and the opening.',
    'ゴーグルで弁を見ると、液位・目標・開度を確認できます。',
    '戴护目镜查看阀门，可读取液位、目标和开度。'),
  'failsafe': ('If the tank is broken, the valve closes by itself and stops the flow.',
    'タンクが壊れると、弁は自動で閉じて流れを止めます。',
    '储罐被破坏时，阀门自动关闭并止流。')},
 'instrument_panel': {
  'title': ('Remote control with the instrument panel', '計器盤で遠隔制御する', '用仪表盘远程控制'),
  'pair': ('Hold the instrument panel. Right-click the smart control pipe, then the machine to control. Both are outlined, and a second click deselects.',
    '計器盤を持ち、スマート制御パイプ、続けて制御したい機械を右クリックします。どちらも枠で示され、もう一度右クリックすると解除されます。',
    '手持仪表盘，依次右键智能控制管道和要控制的机器，二者都会显示轮廓，再次右键可取消。'),
  'place': ('Place the panel anywhere within 64 blocks. The valve, the machine and the panel are linked, and the selection is cleared.',
    '64ブロック以内の好きな場所に置くと、弁・機械・計器盤が結ばれ、選択は消えます。',
    '在64格内任意位置放置仪表盘，阀门、机器与仪表盘即连接，选择随之清除。'),
  'needles': ('The black needle is the measured value (PV). The red needle is the target (SV).',
    '黒い針が現在値(PV)、赤い針が目標値(SV)です。',
    '黑针为当前值(PV)，红针为目标值(SV)。'),
  'scroll': ('Scroll on the dial to change the target.',
    'ダイヤルでスクロールすると目標値が変わります。',
    '在表盘上滚动滚轮即可更改目标值。'),
  'mode': ('Right-click the panel with a wrench to change the mode: LEVEL, RATIO, TEMP-C (cooling), TEMP-H (heating), PRESS. The dial shows it.',
    'レンチで計器盤を右クリックすると、LEVEL・RATIO・TEMP-C（冷却）・TEMP-H（加熱）・PRESSの順に切り替わります。ダイヤルに表示されます。',
    '用扳手右键仪表盘切换模式：LEVEL、RATIO、TEMP-C（冷却）、TEMP-H（加热）、PRESS，表盘上会显示当前模式。'),
  'manual': ('Right-click the toggle to switch AUTO and MANUAL. In MANUAL the dial sets the valve opening.',
    '切替を右クリックすると自動と手動が入れ替わります。手動ではダイヤルが弁の開度になります。',
    '右键切换开关可在自动与手动间切换，手动时表盘设定阀门开度。'),
  'relink': ('To change the pairing, break the panel and place it again with a new selection.',
    'ペアリングを変えるには、計器盤を壊し、新しく選択してから置き直します。',
    '要更改配对，请拆下仪表盘，重新选择后再放置。'),
  'lamp': ('The lamp is green when stable and yellow while adjusting. A blinking red lamp is an alarm.',
    'ランプは安定で緑、調整中は黄色です。赤の点滅は警報です。',
    '稳定时灯为绿色，调节中为黄色，红灯闪烁表示警报。'),
  'redstone': ('On alarm the panel outputs a redstone signal of 15.',
    '警報中は計器盤がレッドストーン信号15を出力します。',
    '警报时仪表盘输出强度15的红石信号。'),
  'board': ('Panels placed side by side join into one board.',
    '計器盤を横に並べると1枚の盤につながります。',
    '并排放置仪表盘会连成一块面板。')}}
for lang, i in (('en_us', 0), ('ja_jp', 1), ('zh_cn', 2)):
    p = A / 'lang' / f'{lang}.json'
    raw = p.read_bytes().decode('utf-8')
    nl = '\r\n' if '\r\n' in raw else '\n'
    data = json.loads(raw)
    for key in [k for k in data if k.startswith('create_refinery_n_reactors.ponder.shared.instrument_panel.') and k.rsplit('.', 1)[1] not in texts['instrument_panel']]:
        del data[key]
    for scene, group in texts.items():
        for key, variants in group.items():
            data[f'create_refinery_n_reactors.ponder.shared.{scene}.{key}'] = variants[i]
        data[f'create_refinery_n_reactors.ponder.{scene}.header'] = group['title'][i]
    p.write_bytes((json.dumps(data, ensure_ascii=False, indent=2).replace('\n', nl) + nl).encode('utf-8'))
