#!/usr/bin/env python3
"""Copper solvent extraction: fluid assets, translations, chemistry entries, mixing and two-phase clarifying recipes. Run from the repository root."""
import json
from generate_world_liquids import bucket_image, liquid_entries, translations as liquid_translations
from generate_metal_recovery import A, D, NS, write, fluid, out

FLUIDS = {
    'copper_extractant': ('Copper Extractant', '銅抽出剤', '铜萃取剂', 'R–CH=N–OH + C₁₀–C₁₃', [], False),
    'loaded_copper_extractant': ('Copper-Loaded Extractant', '銅負荷抽出剤', '载铜萃取剂', 'R₂Cu + C₁₀–C₁₃', [], False),
    'copper_extraction_emulsion': ('Copper Extraction Emulsion', '銅抽出エマルション', '铜萃取乳液', 'CuSO₄ + H₂O + R–CH=N–OH', [], True),
    'copper_strip_emulsion': ('Copper Strip Emulsion', '銅逆抽出エマルション', '铜反萃乳液', 'R₂Cu + H₂SO₄ + H₂O', [], True),
    'copper_electrolyte': ('Concentrated Copper Electrolyte', '濃縮硫酸銅電解液', '浓缩硫酸铜电解液', 'CuSO₄ + H₂SO₄ + H₂O', [], True),
}
TEXT = {
    'jei.create_refinery_n_reactors.note.clarifying_two_phase': (
        '%s ticks at 1–4 RPM. Light liquid: overflow weir. Heavy liquid: underflow drain.',
        '1〜4 RPMで%s tick。軽い液は越流堰、重い液は汚泥排出口から出る。',
        '1–4 RPM 时 %s tick。轻相从溢流堰流出，重相从底流排出口流出。'),
    'jei.create_refinery_n_reactors.note.electrowinning_sx': (
        '4 ingots + 250 mB recycled acid per 250 mB electrolyte\n%s kJ per cycle',
        '電解液250 mB→インゴット4個\n%s kJ・希硫酸250 mBを再生',
        '电解液250 mB→金属锭4个\n%s kJ・再生稀硫酸250 mB'),
}


def mix(name, ingredients, result, heated=False):
    data = {'type': 'create:mixing', 'ingredients': [fluid(NS + f, n) for f, n in ingredients], 'results': [out(NS + result[0], result[1])]}
    if heated: data['heat_requirement'] = 'heated'
    write(D / f'recipe/mixing/{name}.json', data)


def clarify(name, feed, results):
    write(D / f'recipe/clarifying/{name}.json', {'type': NS.rstrip(':') + ':clarifying', 'processing_time': 200,
        'ingredients': [fluid(NS + feed[0], feed[1])], 'results': [out(NS + f, n) for f, n in results]})


def recipes():
    # A basin holds 1000 mB per fluid and two input fluids, so the extractant is two-part and the extraction mix runs at 3/4 scale.
    mix('copper_extractant', [('phenol', 250), ('naphtha', 750)], ('copper_extractant', 1000), True)
    mix('copper_extraction_emulsion', [('copper_sulfate_solution', 500), ('copper_extractant', 250)], ('copper_extraction_emulsion', 750))
    clarify('copper_extraction', ('copper_extraction_emulsion', 750), [('loaded_copper_extractant', 250), ('dilute_sulfuric_acid', 500)])
    mix('copper_strip_emulsion', [('loaded_copper_extractant', 500), ('dilute_sulfuric_acid', 250)], ('copper_strip_emulsion', 750))
    clarify('copper_stripping', ('copper_strip_emulsion', 750), [('copper_extractant', 500), ('copper_electrolyte', 250)])


def assets():
    path = D / 'chemistry/fluids.json'; text = path.read_text(encoding='utf8')
    for name, (*_, formula, hazards, aqueous) in FLUIDS.items():
        if f'"{name}"' in text: continue
        body = json.dumps({'formula': formula, 'hazards': hazards, **({'aqueous': True} if aqueous else {})}, ensure_ascii=False, indent=2).replace('\n', '\n  ')
        text = text.replace('  "create:chocolate": {', f'  "{name}": {body},\n  "create:chocolate": {{', 1)
    path.write_text(text, encoding='utf8')
    for index, lang in enumerate(('en_us', 'ja_jp', 'zh_cn')):
        p = A / f'lang/{lang}.json'; raw = p.read_bytes().decode('utf8'); nl = '\r\n' if '\r\n' in raw else '\n'; data = json.loads(raw)
        for name, names in FLUIDS.items(): data[f'fluid.create_refinery_n_reactors.{name}'] = names[index]
        for key, values in TEXT.items(): data[key] = values[index]
        p.write_bytes((json.dumps(data, ensure_ascii=False, indent=2).replace('\n', nl) + nl).encode('utf8'))
    entries = [e for e in liquid_entries() if e['name'] in FLUIDS]
    assert len(entries) == len(FLUIDS), 'register the fluids in CEMetals first'
    for entry in entries:
        bucket_image(entry['name'] + '_bucket', entry['color'], entry['corrosive'])
        write(A / f'blockstates/{entry["name"]}.json', {'variants': {'': {'model': 'minecraft:block/water'}}})
    liquid_translations(entries)


if __name__ == '__main__':
    assets(); recipes()
