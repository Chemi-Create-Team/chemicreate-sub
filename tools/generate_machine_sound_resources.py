#!/usr/bin/env python3
"""Keep machine subtitles and the real-world sound-operation Ponder note reproducible."""
import json
from pathlib import Path

ASSETS = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/create_kombinat'
TEXTS = {
    'strain': ('Metal creaks', '金属がきしむ', '金属嘎吱作响'),
    'knock': ('Damaged equipment rattles', '傷んだ設備が異音を立てる', '受损设备发出异响'),
    'surge': ('Compressor pulsates', '圧縮機が脈動する', '压缩机脉动'),
    'vent': ('Gas escapes', 'ガスが噴き出す', '气体泄漏'),
    'relief': ('Pressure is relieved', '圧力が解放される', '压力释放'),
    'burst': ('Equipment ruptures', '設備が破裂する', '设备破裂'),
    'narrow': ('Gas hisses through narrow pipes', '細管に気体が流れる', '气体流过细管'),
    'liquid': ('Liquid rushes through pipes', '液体が管を勢いよく流れる', '液体快速流过管道'),
    'valve': ('Control valve adjusts', '制御弁が動く', '控制阀调节'),
    'reactor_circulation': ('Reactor hums', '原子炉の運転音'),
    'compressor': ('Compressor thumps', '圧縮機の打音', '压缩机发出冲击声'),
    'agitator': ('Vessel agitator spins', '撹拌槽の翼が回転する', '搅拌釜的搅拌器旋转'),
    'hot_process': ('Process heater runs', '加熱器が作動する', '工艺加热器正在运行'),
    'fluid_process': ('Clarifier rake turns', '清澄槽のかき寄せ機が回る', '澄清槽刮泥机转动'),
    'blower': ('Cooling fans spin', '冷却ファンが回転する'),
    'sump_rain': ('Water splashes into cooling tower basin', '冷却塔の水槽に水が降り注ぐ', '水落入冷却塔集水池'),
    'boiler': ('Boiler water boils', 'ボイラーの水が沸騰する', '锅炉中的水在沸腾'),
    'shell_exchanger': ('Fluid runs through the shell-and-tube exchanger', 'シェル＆チューブ熱交換器に流体が流れる', '流体流过管壳式换热器'),
    'packed_tower': ('Fluid trickles through the absorption tower', '吸収塔の内部を液体が流れる', '液体流过吸收塔'),
    'reaction_tower': ('Reaction tower processes gas', '反応塔の中を気体が通る', '气体通过反应塔'),
    'vertical_separator': ('Gas and liquid separate in the tower', '気液分離塔で液体が滴る', '液体在气液分离塔中滴落'),
    'separator_drum': ('Separator drum gurgles', '気液分離ドラムで液体が落ちる', '气液分离罐内液体咕噜作响'),
    'distillation': ('Distillation column bubbles', '蒸留塔が沸き立つ', '蒸馏塔内液体在沸腾'),
    'electrolysis': ('Electrolysis cells fizz', '電解槽で気泡がはじける', '电解槽内气泡破裂'),
    'quarry': ('Quarry drills and moves', 'クァーリーの掘削機構が動く', '采石机正在掘进'),
    'gasifier': ('Gasifier churns', 'ガス化炉の内部でガスが流れる', '气化炉内气体流动'),
    'motor_generator': ('Motor-generator hums', '電動発電機が唸る', '电动发电机嗡鸣'),
    'flywheel': ('Flywheel spins', '大型フライホイールが回る', '大型飞轮旋转'),
    'vacuum_pump': ('Vacuum pump draws gas', '真空ポンプが排気する', '真空泵正在抽气'),
    'centrifugal': ('Centrifugal compressor whirs', '遠心式圧縮機が唸る', '离心式压缩机嗡鸣'),
    'expander': ('Expansion turbine spins', '膨張タービンが回る', '膨胀涡轮旋转'),
    'forced_draft': ('Air cooler fans spin', '空冷器のファンが回る', '空冷器风扇转动'),
    'contact_cooler': ('Cooling water splashes', '直接接触式冷却器の水が跳ねる', '直接接触式冷却器水花飞溅'),
    'sprayer': ('Sprayer sprays', '散布機が噴霧する', '喷洒器喷洒'),
    'tubular_reactor': ('Tubular reactor hums', '管型反応器が唸る', '管式反应器嗡鸣'),
    'gas_holder': ('Gas holder walls slide', 'ガスホルダーの外筒が動く', '储气柜筒体升降'),
    'constructor': ('Facility constructor places blocks', '施設建設機がブロックを設置する', '设施建造机正在放置方块'),
    'pressurised_gas': ('Pressurised gas rushes through a pipe', '加圧ガスが管の中を流れる', '加压气体掠过管道'),
    'high_pressure_gas': ('High-pressure gas whistles through a pipe', '高圧ガスが管の中でヒューと鳴る', '高压气体在管道内啸叫'),
}
NOTE = ('Adjust running sounds with the Blocks volume setting.',
        '駆動音は「ブロック」の音量設定で調整できます。',
        '运行声音可在“方块”音量中调整。')
for locale, index in (('en_us', 0), ('ja_jp', 1), ('zh_cn', 2)):
    path = ASSETS / 'lang' / (locale + '.json')
    raw = path.read_bytes().decode('utf-8')
    newline = '\r\n' if '\r\n' in raw else '\n'
    values = json.loads(raw)
    for name, words in TEXTS.items():
        if index < len(words):
            values['subtitles.create_kombinat.machine.' + name] = words[index]
    values['create_kombinat.ponder.shared.turbine_multiblock.operating_sound'] = NOTE[index]
    path.write_bytes((json.dumps(values, ensure_ascii=False, indent=2).replace('\n', newline) + newline).encode('utf-8'))
