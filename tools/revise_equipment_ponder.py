"""Build staged equipment lessons from current structures; retain equipment models."""
import copy,json
from pathlib import Path
from validate_plant_tutorials import read_structure
from generate_petrochemical_ponder import Structure
from generate_ponder_language import generate,SHARED
A=Path(__file__).resolve().parents[1]/'src/main/resources/assets/create_refinery_n_reactors'
NS='create_refinery_n_reactors:'
cat=json.loads((A/'ponder/tutorials.json').read_text())
lang={k:json.loads((A/'lang'/f'{k}.json').read_text()) for k in ('en_us','ja_jp')}

def blocks(id):
 d=read_structure(A/'ponder/plant'/f'{id}.nbt')
 return {tuple(b['pos']):copy.deepcopy(d['palette'][b['state']]) for b in d['blocks'] if b['pos'][1]>0}

def save(id,data,size=17,height=8):
 s=Structure(size,height)
 for (x,y,z),v in data.items():s.block(x,y,z,v['Name'],**v.get('Properties',{}))
 s.save(id);p=A/'ponder/chemistry'/f'{id}.nbt';(A/'ponder/plant'/f'{id}.nbt').write_bytes(p.read_bytes());p.unlink()

# Parts store their formed look; a lesson that builds them shows them as placed until its 'formed' step.
FORMED_PARTS=set()
FORMED_AT={'module_cooling':'step_1','module_cooling_expansion':'step_1'}
def lesson(id,components,title,steps,data,size=17,height=8):
 for value in data.values():
  if value['Name'] in FORMED_PARTS:value.setdefault('Properties',{})['formed']='true'
 save(id,data,size,height)
 t={'id':id,'size':size,'height':height,'scale':.55 if size<20 else .38,'components':components,'steps':[]}
 if id in FORMED_AT:t['formed']=FORMED_AT[id]
 for i,(pos,en,ja,box) in enumerate(steps):
  step={'key':f'step_{i}','target':pos,'reveal':box}
  if i==len(steps)-1 or step['key']==FORMED_AT.get(id):step['speed']=64
  t['steps'].append(step)
  for k,text in [('en_us',en),('ja_jp',ja)]:lang[k][SHARED+f'guide.{id}.step_{i}']=text
 for k,text in zip(('en_us','ja_jp'),title):lang[k][SHARED+f'guide.{id}.title']=text
 return t

def box(a,b):return list(a)+list(b)

replacements={}
# Electric heaters and heat exchangers have their own lessons.

# Evaporative cooling: the lower end connections supply the shared spray sump.
def radiator(n,connections=False,makeup=True,show_shaft=False):
 d={}
 def put(p,name,**props):d[p]={'Name':name,'Properties':props}
 from generate_process_tutorials import shroud
 for i in range(n):
  z=4+3*i
  for x in range(3,6):
   for zz in range(z-1,z+2):
    for y in range(2,5):put((x,y,zz),NS+'cooler_radiator',facing=('south' if i==n-1 and zz==4+3*i+1 and x==4 and y<=3 else 'north'),section=('bottom','middle','top')[y-2],drive=str(x==4 and zz==z).lower(),outlet=str(y==2).lower(),port=str(y<=3 and x==4 and (i==0 and zz==3 or i==n-1 and zz==4+3*i+1)).lower())
  put((4,5,z),NS+'cooling_fan')
  for dx in (-1,0,1):
   for dz in (-1,0,1):
    if dx or dz:put((4+dx,5,z+dz),NS+'cooling_fan_shroud',**shroud(-dx,-dz))
 # The lower supply turns towards the side, clear of the process line above.
 if makeup:
  put((4,2,2),'create:fluid_pipe',south='true',west='true',east='false',north='false',up='false',down='false',waterlogged='false')
  put((3,2,2),'create:mechanical_pump',facing='east',waterlogged='false')
  put((2,2,2),'create:fluid_tank',top='true',bottom='true',shape='window')
  put((3,2,1),'create:cogwheel',axis='x')
  put((2,2,1),'create:creative_motor',facing='east')
 if connections:
  for z in (1,7):put((4,3,z),'create:fluid_tank',bottom='true',top='true',shape='plain')
  for z in (2,6):
   put((4,3,z),'create:mechanical_pump',facing='south',waterlogged='false')
   put((5,3,z),'create:cogwheel',axis='z')
   put((5,3,1 if z==2 else 7),'create:creative_motor',facing='south' if z==2 else 'north')
 # Leave one block between the floor and the motor to expose the vertical shaft.
 if show_shaft:d={(x,y+1,z):state for (x,y,z),state in d.items()}
 for i in range(n):
  z=4+3*i
  put((4,1,z),'create:creative_motor',facing='up')
  if show_shaft:put((4,2,z),'create:shaft',axis='y',waterlogged='false')
 return d
components=next(t for t in cat if t['id']=='module_cooling')['components']
captions=json.loads((A.parents[4]/'tools/data/ponder_lessons.json').read_text())
replacements['module_cooling']=[]
for id,n,connections,targets in (
 ('module_cooling',1,False,[(4,3,4),(4,2,4),(3,4,4)]),
 ('module_cooling_expansion',3,False,[(4,6,4),(4,2,10),(4,3,3)]),
 ('module_cooling_integration',1,True,[(4,4,3),(4,3,3),(3,4,4)])):
 texts=lambda suffix:tuple(captions['guide.'+id+'.'+suffix][lang] for lang in ('en_us','ja_jp'))
 steps=[(list(pos),*texts('step_'+str(i)),box((0,1,0),(14,7,14))) for i,pos in enumerate(targets)]
 if id=='module_cooling':
  steps[0]=(*steps[0][:3],box((3,3,3),(5,5,5)))
 replacements['module_cooling'].append(lesson(id,components,texts('title'),steps,radiator(n,connections,show_shaft=True),15,8))

# Reaction vessels: show an actual extra catalyst bed, then separate process connections.
# Replace obsolete one-block cooler placeholders in the process overviews as well.
for id in ('module_haber','module_refinery','module_polymer'):
 t=next(t for t in cat if t['id']==id);data=blocks(id)
 centre=(5 if id=='module_polymer' else 7,2,5)
 for (x,y,z),v in radiator(1,makeup=False).items():
  value=copy.deepcopy(v)
  if value['Name']==NS+'cooler_radiator':value['Properties']['facing']='east';value['Properties']['port']='false'
  data[x-4+centre[0],y-2+centre[1],z-4+centre[2]]=value
 save(id,data,t.get('size',11),t.get('height',7))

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
 for k,text in zip(('en_us','ja_jp'),texts):lang[k][SHARED+key]=text
for id in ('module_haber','module_refinery','module_polymer'):
 for k,prefix,note in [('en_us','Process overview: ','This is a process overview. Build each module separately and connect its outlets with pumps and pipes; see the individual assembly lessons. '),('ja_jp','工程概略：','ここは工程の順序を示す概略図です。各設備は個別の組立手引きに従って離して作り、搬出側のポンプと配管で接続します。')]:
  title=SHARED+f'guide.{id}.title'
  if not lang[k][title].startswith(prefix):lang[k][title]=prefix+lang[k][title]
  step=SHARED+f'guide.{id}.step_1'
  if not lang[k][step].startswith(note):lang[k][step]=note+lang[k][step]
for code,note in [('en_us',' Liquid tanks, water tanks and gas receivers also place a whole layer from the top: four items for width two, nine for width three. Sneak to place singly.'),('ja_jp',' 液体タンク・冷却水タンク・ガスレシーバーも、上面から幅2なら4個、幅3なら9個を同時設置できます。スニーク中は1個ずつ設置します。')]:
 key=SHARED+'guide.passive_heat.step_5'
 if note not in lang[code][key]:lang[code][key]+=note
# Preserve tutorial order and native item links; each family now has consecutive chapters.
for family in replacements:
 cat=[t for t in cat if not t['id'].startswith(family+'_expansion') and not t['id'].startswith(family+'_integration')]
out=[]
for t in cat:out.extend(replacements.get(t['id'],[t]))
(A/'ponder/tutorials.json').write_text(json.dumps(out,ensure_ascii=False,indent=2)+'\n')
for k,v in lang.items():(A/'lang'/f'{k}.json').write_text(json.dumps(v,ensure_ascii=False,indent=2)+'\n')
generate()
