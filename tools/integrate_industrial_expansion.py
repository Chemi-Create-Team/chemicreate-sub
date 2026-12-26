#!/usr/bin/env python3
"""Merge water treatment and boiler metadata."""
import json
from pathlib import Path
R=Path(__file__).resolve().parents[1]
A=R/'src/main/resources/assets/create_kombinat'
F=R/'tools/data'
def write(path,value):
    path.parent.mkdir(parents=True,exist_ok=True)
    path.write_text(json.dumps(value,ensure_ascii=False,indent=2)+'\n')
for name in ('water_treatment_lang','industrial_expansion_lang'):
    path=F/(name+'.json')
    if not path.exists():continue
    for lang,strings in json.loads(path.read_text()).items():
        target=A/'lang'/f'{lang}.json'
        data=json.loads(target.read_text()) if target.exists() else {}
        data.update(strings);write(target,data)
manifest=R/'tools/powder_items.json';data=json.loads(manifest.read_text())
for name in ('water_treatment_powders',):
    path=F/(name+'.json')
    if path.exists():
        for category,entries in json.loads(path.read_text()).items():data.setdefault(category,{}).update(entries)
write(manifest,data)
