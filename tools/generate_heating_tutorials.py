"""Horizontal thermal modules, automatic exchange and shared native flow control."""
import json
from generate_petrochemical_ponder import Structure
from generate_reactor_assets import A,NS,write
from generate_ponder_language import generate
SIDES=('east','west','north','south','up','down')
def pipe(s,x,y,z,a='east',b='west'):
 s.block(x,y,z,'create:encased_fluid_pipe',**{side:str(side in (a,b)).lower() for side in SIDES})
def tank(s,x,y,z):s.block(x,y,z,'create:fluid_tank',bottom='true',top='true',shape='plain')
def save(s,id):
 s.save(id);source=A/'ponder/chemistry'/f'{id}.nbt';(A/'ponder/plant'/f'{id}.nbt').write_bytes(source.read_bytes());source.unlink()
def tutorial(s,id,title,components,steps):
 save(s,id)
 tutorials.append({'id':id,'size':s.size[0],'height':s.size[1],'scale':.58,'components':components,'steps':[{'target':pos,'key':f'step_{i}',**extra} for i,(pos,e,j,extra) in enumerate(steps)]})
 for lang,index in [('en_us',0),('ja_jp',1)]:
  strings[lang]['ponder.create_refinery_n_reactors.guide.'+id+'.title']=title[index]
  for i,(pos,e,j,extra) in enumerate(steps):strings[lang][f'ponder.create_refinery_n_reactors.guide.{id}.step_{i}']=(e,j)[index]
catalog=A/'ponder/tutorials.json'
tutorials=[t for t in json.loads(catalog.read_text()) if t['id'] not in ('module_heat','flow_regulation')]
strings={lang:json.loads((A/'lang'/f'{lang}.json').read_text()) for lang in ('en_us','ja_jp')}
for lang,data in strings.items():
 for key in list(data):
  if 'module_heat' in key:del data[key]
# Electric heaters and heat exchangers have their own lessons.
old=A/'ponder/plant/module_heat.nbt'
if old.exists():old.unlink()
for lang,data in strings.items():write(A/'lang'/f'{lang}.json',data)
write(catalog,tutorials);generate()
