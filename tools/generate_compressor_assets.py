"""Pressure gauge recipe and synthesis-gas mixing recipe."""
from pathlib import Path
import json

ROOT=Path(__file__).resolve().parents[1]
A=ROOT/'src/main/resources/assets/create_refinery_n_reactors'
D=ROOT/'src/main/resources/data/create_refinery_n_reactors'
NS='create_refinery_n_reactors:'


def write(path,data):
    path.parent.mkdir(parents=True,exist_ok=True)
    path.write_text(json.dumps(data,ensure_ascii=False,indent=2)+'\n',encoding='utf8')


def survival():
    recipes={
        'pressure_gauge':([' B ','BGB',' I '],{'B':{'tag':'c:nuggets/brass'},'G':{'item':'minecraft:glass_pane'},'I':{'tag':'c:plates/iron'}},1),
    }
    for name,(pattern,key,count) in recipes.items():
        write(D/f'recipe/{name}.json',{'type':'minecraft:crafting_shaped','category':'misc','pattern':pattern,'key':key,'result':{'id':NS+name,'count':count}})
        write(D/f'loot_table/blocks/{name}.json',{'type':'minecraft:block','pools':[{'rolls':1,'entries':[{'type':'minecraft:item','name':NS+name}],
                                                                                    'conditions':[{'condition':'minecraft:survives_explosion'}]}]})
    write(D/'recipe/mixing/synthesis_gas.json',{'type':'create:mixing','ingredients':[{'type':'neoforge:single','amount':750,'fluid':NS+'hydrogen_gas'},
          {'type':'neoforge:single','amount':250,'fluid':NS+'nitrogen_gas'}],'results':[{'amount':1000,'id':NS+'synthesis_gas'}]})


if __name__=='__main__':
    survival()
    print('Generated the pressure gauge recipe and the synthesis gas mixing recipe')
