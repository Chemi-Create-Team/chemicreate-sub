#!/usr/bin/env python3
"""Ferrochrome and stainless steel in Create's open basin, before any stainless machine exists.

Chromite is reduced with carbon
powder over a superheated basin. Carbon cannot strip chromite's iron, so it gives ferrochrome, the iron-chromium alloy real stainless
steel is made from; its iron counts towards the steel. Run from the repository root.
"""
from generate_reactor_assets import A, D, NS, write

TEXTS = {'item.create_kombinat.ferrochrome': ('Ferrochrome', 'フェロクロム', '铬铁')}


def mixing(name, ingredients, results, heat):
    write(D / f'recipe/mixing/{name}.json', {'type': 'create:mixing', 'ingredients': ingredients, 'results': results, 'heat_requirement': heat})


def recipes():
    mixing('ferrochrome', [{'item': NS + 'chromite'}] * 2 + [{'item': NS + 'carbon_powder'}] * 2, [{'id': NS + 'ferrochrome', 'count': 2}], 'superheated')
    mixing('stainless_steel_from_ferrochrome', [{'tag': 'c:ingots/iron'}] * 6 + [{'item': NS + 'ferrochrome'}] * 2,
           [{'id': NS + 'stainless_steel_ingot', 'count': 6}], 'superheated')


def assets():
    write(A / 'models/item/ferrochrome.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': NS + 'item/ferrochrome'}})


def translations():
    import json
    for index, language in enumerate(('en_us', 'ja_jp', 'zh_cn')):
        path = A / 'lang' / f'{language}.json'
        strings = json.loads(path.read_text(encoding='utf-8'))
        strings.update({key: text[index] for key, text in TEXTS.items()})
        write(path, strings)


if __name__ == '__main__':
    recipes(); assets(); translations()
    print('Generated carbon reduction to ferrochrome, and stainless steel from ferrochrome')
