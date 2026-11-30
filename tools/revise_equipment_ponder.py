"""Rebuild the current wet tower lessons and refresh equipment guide text."""
import json

from generate_cooling_ponder import generate as generate_cooling
from generate_ponder_language import ASSETS as A, SHARED, generate

generate_cooling()
lang = {code: json.loads((A / 'lang' / f'{code}.json').read_text()) for code in ('en_us', 'ja_jp')}

# Correct obsolete descriptions everywhere still registered; keep captions bilingual.
for values in lang.values():
 for key,text in list(values.items()):
  if key.startswith(SHARED):
   text=text.replace('既存の工業用冷却器','ラジエーターまたは流体熱交換器').replace('完成済みの工業用冷却器','ラジエーターまたは流体熱交換器').replace('existing industrial cooler','radiator or fluid heat exchanger').replace('existing fin-fan industrial cooler','radiator or fluid heat exchanger').replace('water-fed cooler','direct-fluid radiator').replace('水を供給した冷却器','流体を直接通すラジエーター')
   values[key]=text
updates={
 'production_line.synthesis.safety':('Use goggles for a compact status summary and Display Links for detailed readings. Redstone, missing feed or full output stops processing.','ゴーグルで概要、ディスプレイリンクで詳細を確認します。信号・原料不足・出力満杯で処理を停止します。'),
 'guide.module_haber.step_4':('Pass hot mixture through a radiator, or exchange heat with a separate coolant circuit. No fixed water-consuming cooling recipe is used.','高温混合物をラジエーターへ直接通すか、独立した冷却液回路と熱交換します。水を一定量消費する冷却レシピは使いません。'),
 'guide.module_polymer.step_3':('Cool the hot polymer stream before the existing finishing step. Radiators preserve fluid identity and volume; collect finished material through native item transport.','高温ポリマー流体を冷やしてから既存の仕上げ工程へ送ります。ラジエーターは流体の種類と量を保ち、製品は標準のアイテム搬送で回収します。')}
for key,texts in updates.items():
 for k,text in zip(('en_us','ja_jp'),texts):
  if SHARED+key in lang[k]:lang[k][SHARED+key]=text
for id in ('module_haber','module_refinery','module_polymer'):
 for k,prefix,note in [('en_us','Process overview: ','This is a process overview. Build each module separately and connect its outlets with pumps and pipes; see the individual assembly lessons. '),('ja_jp','工程概略：','ここは工程の順序を示す概略図です。各設備は個別の組立手引きに従って離して作り、搬出側のポンプと配管で接続します。')]:
  title=SHARED+f'guide.{id}.title'
  if title not in lang[k]:continue
  if not lang[k][title].startswith(prefix):lang[k][title]=prefix+lang[k][title]
  step=SHARED+f'guide.{id}.step_1'
  if not lang[k][step].startswith(note):lang[k][step]=note+lang[k][step]
for code,note in [('en_us',' Liquid tanks, water tanks and gas receivers also place a whole layer from the top: four items for width two, nine for width three. Sneak to place singly.'),('ja_jp',' 液体タンク・冷却水タンク・ガスレシーバーも、上面から幅2なら4個、幅3なら9個を同時設置できます。スニーク中は1個ずつ設置します。')]:
 key=SHARED+'guide.passive_heat.step_5'
 if key in lang[code] and note not in lang[code][key]:lang[code][key]+=note
for k,v in lang.items():(A/'lang'/f'{k}.json').write_text(json.dumps(v,ensure_ascii=False,indent=2)+'\n')
generate()
