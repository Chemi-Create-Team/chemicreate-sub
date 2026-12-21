"""Transfer fluid from an iron item drain to a spout over a depot."""
import json
from generate_reactor_assets import A, NS
from generate_petrochemical_ponder import Structure, OUT, DIRECTIONS

s = Structure(7, 5)
s.block(1, 1, 3, NS+'iron_item_drain')
s.block(2, 1, 3, NS+'stainless_steel_pump', facing='east', waterlogged='false')
for x,y,sides in [(3,1,('west','up')), (3,2,('up','down')), (3,3,('down','east')), (4,3,('east','west'))]:
    s.block(x,y,3,NS+'stainless_steel_pipe', **{side:str(side in sides).lower() for side in DIRECTIONS},waterlogged='false')
s.block(5, 3, 3, NS+'iron_spout')
s.block(5, 1, 3, 'create:depot')
s.save('iron_handling')
(OUT/'iron_handling.nbt').replace(A/'ponder/plant/iron_handling.nbt')
path = A/'ponder/tutorials.json'
data = [t for t in json.loads(path.read_text()) if t['id'] != 'iron_handling']
data.append({'id':'iron_handling','size':7,'height':5,'components':['iron_item_drain','iron_spout'],
    'steps':[{'target':pos,'key':f'step_{i+1}',**({'speed':64} if i==1 else {})}
             for i,pos in enumerate([[1,1,3],[2,1,3],[5,3,3],[5,1,3],[1,1,3]])]})
path.write_text(json.dumps(data,ensure_ascii=False,indent=2)+'\n')
