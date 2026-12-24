#!/usr/bin/env python3
"""Check real Ponder runtime keys, not just authoring strings in the language files."""
import json,re,sys
from pathlib import Path
from generate_ponder_language import ASSETS,HEADERS,SHARED
from resource_roots import load_json
headers=dict(HEADERS)
recipes=set()
for t in load_json('ponder/tutorials.json'):
 headers['plant_'+t['id']]='guide.'+t['id']+'.title'
 for step in t['steps']:
  if step.get('process',{}).get('recipe'):recipes.add(SHARED+'guide.'+t['id']+'.'+step['key'])
# Retired scenes keep their HEADERS entry in the generator but have no strings left; a half-present scene still fails below.
_en=load_json('lang/en_us.json')
headers={scene:author for scene,author in headers.items() if 'create_kombinat.ponder.'+scene+'.header' in _en or SHARED+author in _en}
manufacturing_only='--manufacturing' in sys.argv
if manufacturing_only:headers={scene:author for scene,author in headers.items() if scene.startswith('plant_manufacturing_')}

def sentence_ends(text):
 # End offsets of sentences: 。！？ or .!? before whitespace, ignoring brackets and "e.g."/"i.e.".
 depth=0;ends=[]
 for i,c in enumerate(text):
  if c in '(（[':depth+=1
  elif c in ')）]':depth=max(0,depth-1)
  elif depth==0 and (c in '。！？' or (c in '.!?' and (i+1==len(text) or text[i+1].isspace()) and text[max(0,i-3):i+1].lower() not in ('e.g.','i.e.'))):ends.append(i+1)
 return ends

def valid_format(key,value):
 if key in (SHARED+"transfer.product", SHARED+"transfer.product.lesson_pages.0"):return value.count("%s")==1 and "%" not in value.replace("%s","")
 if key.endswith('.recipe'):return key.removesuffix('.recipe') in recipes and value.count('%s')==2 and value.count('\n')==1
 if key in recipes:return value.endswith('%s → %s') and not re.search(r'%(?:[0-9]+\$)?[sdf]',value[:-len('%s → %s')])
 return not re.search(r'%(?:[0-9]+\$)?[sdf]',value)

for language in ['en_us','ja_jp']:
 s=load_json('lang/'+language+'.json')
 for scene,author in headers.items():assert s['create_kombinat.ponder.'+scene+'.header']==s[SHARED+author]
 for k,v in s.items():
  if manufacturing_only and not k.startswith(SHARED+'guide.manufacturing_'):continue
  if k.startswith('ponder.create_kombinat.'):
   assert s.get(SHARED+k[len('ponder.create_kombinat.'):])==v,f'{k}: missing runtime translation'
  if k.startswith(SHARED):
   assert v and not v.startswith('ponder.') and not v.startswith('create_kombinat.ponder.')
   assert valid_format(k,v),f'{k}: unsupported Ponder format arguments'
# Chinese captions use the same complete runtime key set.
en=load_json('lang/en_us.json');zh=load_json('lang/zh_cn.json');chinese=0
for scene,author in headers.items():
 guide=SHARED+author.rsplit('.',1)[0]+'.'
 # Page count follows each language's sentence length, so only the count key is compared; the pages must match that language's own count.
 keys=['create_kombinat.ponder.'+scene+'.header']+[k for k in en if k.startswith(guide) and not re.search(r'\.lesson_pages\.\d+$',k)]
 for k in [k for k in en if k.startswith(guide) and k.endswith('.lesson_pages.count') and k in zh]:
  keys+=[k.removesuffix('count')+str(i) for i in range(int(zh[k]))]
 present=[k for k in keys if k in zh]
 assert len(present)==len(keys),f'{scene}: Chinese has {len(present)} of {len(keys)} texts; missing {sorted(set(keys)-set(present))}'
 if present:
  chinese+=1
  for k in present:assert not k.startswith(SHARED) or valid_format(k,zh[k]),f'{k}: unsupported Chinese format arguments'
for source in (ASSETS.parents[2]/'java/net/createkombinat/ponder').glob('*Scenes.java'):
 assert not re.search(r'(?<!Scenes)\.text\(', source.read_text()), f'{source.name}: sequential .text fallbacks are ignored at runtime; use sharedText'
lessons=json.loads((Path(__file__).parent/'data/ponder_lessons.json').read_text())
coverage=[]
 # Scenes written after the lesson source was frozen carry plain captions only; paged lessons are checked where they exist.
for scene,title in headers.items():
 stem=title.removesuffix('title')
 entries={key:value for key,value in lessons.items() if key.startswith(stem) and key!=title}
 if not entries:continue
 totals={}
 for language in ('en_us','ja_jp','zh_cn'):
  strings=load_json('lang/'+language+'.json')
  total=0
  for key,texts in entries.items():
   if SHARED+key not in strings:continue
   runtime=SHARED+key+('.action' if strings[SHARED+key].endswith('\n%s → %s') else '')
   if runtime+'.lesson_pages.count' not in strings:continue
   count=int(strings[runtime+'.lesson_pages.count'])
   assert 1<=count<=4,f'{key}: keep explanations short'
   for page in range(count):
    text=strings[runtime+'.lesson_pages.'+str(page)]
    assert text.strip() and len(sentence_ends(text))<=2,f'{key} ({language}): each page explains one or two sentences'
   total+=count
  totals[language]=total
 coverage.append({'scene':scene,'captions':len(entries),'pages':totals})
if '--report' in sys.argv:
 output=Path(sys.argv[sys.argv.index('--report')+1])
 output.parent.mkdir(parents=True,exist_ok=True)
 output.write_text(json.dumps(coverage,ensure_ascii=False,indent=2)+'\n')
print('PASS:',len(headers),'runtime Ponder headers and all shared captions in Japanese and English;',chinese,'scenes complete in Chinese')
print('PASS: every paged lesson has at most two sentences per page')
