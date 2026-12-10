#!/usr/bin/env python3
"""Carbon powder from coal and charcoal in native Create crushing and milling."""
import json
from pathlib import Path
from powder_assets import write_powder_item
R=Path(__file__).resolve().parents[1];A=R/'src/main/resources/assets/create_refinery_n_reactors';D=R/'src/main/resources/data';NS='create_refinery_n_reactors:'
def write(p,v):
 p.parent.mkdir(parents=True,exist_ok=True);p.write_text(json.dumps(v,ensure_ascii=False,indent=2)+'\n')
def recipes():
 for fuel in ('coal','charcoal'):
  for kind in ('crushing','milling'):
   target=D/('create'if kind=='milling'else'create_refinery_n_reactors')/'recipe'/kind/(fuel+'.json'if kind=='milling'else'carbon_powder_from_'+fuel+'.json')
   write(target,{'type':'create:'+kind,'ingredients':[{'item':'minecraft:'+fuel}],'processing_time':100,'results':[{'id':NS+'carbon_powder'}]})
 for p in (D/'create_refinery_n_reactors/recipe/mixing').glob('puddled_iron*.json'):p.unlink()
def assets():
 write_powder_item('carbon_powder')
 for i,lang in enumerate(('en_us','ja_jp','zh_cn')):
  p=A/f'lang/{lang}.json';s=json.loads(p.read_text());s['item.create_refinery_n_reactors.carbon_powder']=('Carbon Powder','炭素粉','碳粉')[i];write(p,s)
if __name__=='__main__':recipes();assets()
