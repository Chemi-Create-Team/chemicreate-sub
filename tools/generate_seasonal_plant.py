#!/usr/bin/env python3
"""Seasonal rate labels, missing fluid-name aliases and acquisition notes for world processes."""
import json
from pathlib import Path
A=Path(__file__).resolve().parents[1]/'src/main/resources/assets/create_kombinat'
TEXT={
 'seasonal.create_kombinat.heating':('Seasonal heating: %s%%','季節による加熱効率：%s%%','季节加热效率：%s%%'),
 'seasonal.create_kombinat.cooling':('Seasonal cooling: %s%%','季節による冷却効率：%s%%','季节冷却效率：%s%%'),
}
ALIASES={
 'hydrogen_gas':('Hydrogen','水素','氢气'),'oxygen_gas':('Oxygen','酸素','氧气'),'nitrogen_gas':('Nitrogen','窒素','氮气'),'argon_gas':('Argon','アルゴン','氩气'),
 'air_gas':('Air','空気','空气'),'ammonia_gas':('Ammonia','アンモニア','氨气'),
 'nitric_acid':('Nitric Acid','硝酸','硝酸')}
CDG={'crude_oil':('Crude Oil','原油','原油'),'gasoline':('Gasoline','ガソリン','汽油'),'diesel':('Diesel','軽油','柴油'),'ethanol':('Ethanol','エタノール','乙醇'),'biodiesel':('Biodiesel','バイオディーゼル','生物柴油'),'plant_oil':('Plant Oil','植物油','植物油')}
COLOURS={'white':('White','白色','白色'),'orange':('Orange','橙色','橙色'),'magenta':('Magenta','赤紫色','品红色'),'light_blue':('Light Blue','空色','淡蓝色'),'yellow':('Yellow','黄色','黄色'),'lime':('Lime','黄緑色','黄绿色'),'pink':('Pink','桃色','粉红色'),'gray':('Gray','灰色','灰色'),'light_gray':('Light Gray','薄灰色','淡灰色'),'cyan':('Cyan','青緑色','青色'),'purple':('Purple','紫色','紫色'),'blue':('Blue','青色','蓝色'),'brown':('Brown','茶色','棕色'),'green':('Green','緑色','绿色'),'red':('Red','赤色','红色'),'black':('Black','黒色','黑色')}
for name,values in ALIASES.items():TEXT['fluid.create_kombinat.'+name]=values
for name,values in CDG.items():TEXT['fluid.createdieselgenerators.'+name]=values
for name,values in COLOURS.items():TEXT['fluid.createdieselgenerators.'+name+'_cement']=(values[0]+' Liquid Concrete',values[1]+'の液状コンクリート',values[2]+'液态混凝土')
def generate():
 for i,lang in enumerate(('en_us','ja_jp','zh_cn')):
  p=A/f'lang/{lang}.json';d=json.loads(p.read_text());d.update({k:v[i]for k,v in TEXT.items()});p.write_text(json.dumps(d,ensure_ascii=False,indent=2)+'\n')
if __name__=='__main__':generate()
