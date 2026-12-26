#!/usr/bin/env python3
"""Tank boiler captions."""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]

def write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, ensure_ascii=False, indent=2) + '\n')

texts={
'display.create_kombinat.boiler_heat':('Tank boiler heat (MW)','タンクボイラー伝熱量 (MW)'),
}
for key,en,ja in [('structure','The tank has not formed or is not loaded','タンクが形成されていないか、読み込まれていません'),('heat','Heat the bottom with lit Blaze Burners','底面を点火したブレイズバーナーで加熱してください'),('water','Fill it with water to boil','沸かす水を入れてください'),('engines','Steam engines attached: it works as Create\'s boiler','蒸気エンジンが付いているので、Createのボイラーとして働きます'),('output','Steam outlet full: connect a pump above this section','蒸気出口が満杯: この区間の上面へポンプを接続してください')]:texts['tubular_boiler.'+key]=(en,ja)
texts['tubular_boiler.contents']=('Steam: %s mB / heat: %s MW','蒸気: %s mB / 伝熱量: %s MW')

write(ROOT/'tools/data/industrial_expansion_lang.json',{lang:{key:value[index] for key,value in texts.items()} for index,lang in enumerate(('en_us','ja_jp'))})
