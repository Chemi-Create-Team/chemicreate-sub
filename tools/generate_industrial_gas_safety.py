#!/usr/bin/env python3
"""Generate the industrial gas monitoring and recovery resources."""
import json
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1]
MOD_ID = 'create_refinery_n_reactors'
ASSETS = ROOT / 'src/main/resources/assets' / MOD_ID
DATA = ROOT / 'src/main/resources/data' / MOD_ID
FILTER = 'gas_mask_filter'
LIQUOR = 'sulfur_scrubber_liquor'


def id_for(name):
    return f'{MOD_ID}:{name}'


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, ensure_ascii=False, indent=2) + '\n')


def generated_item(name, texture=None):
    write(ASSETS / f'models/item/{name}.json', {
        'parent': 'minecraft:item/generated',
        'textures': {'layer0': id_for(f'item/{texture or name}')},
    })


def portable_assets():
    filter_image = Image.new('RGBA', (16, 16))
    draw = ImageDraw.Draw(filter_image)
    draw.rectangle((3, 5, 12, 12), fill='#6c655b', outline='#272525')
    draw.rectangle((4, 4, 11, 12), fill='#4d504d', outline='#a69777')
    for x in (5, 7, 9):
        draw.line((x, 6, x, 10), fill='#262b2c')
    filter_image.save(ASSETS / f'textures/item/{FILTER}.png')

    generated_item(FILTER)
    generated_item(LIQUOR + '_bucket', 'neutralized_wastewater_bucket')
    write(ASSETS / f'blockstates/{LIQUOR}.json', {'variants': {'': {'model': 'minecraft:block/water'}}})


def recipes():
    def shaped(name, pattern, ingredients):
        write(DATA / f'recipe/{name}.json', {
            'type': 'minecraft:crafting_shaped', 'category': 'equipment', 'pattern': pattern,
            'key': {key: {'item': item} for key, item in ingredients.items()}, 'result': {'id': id_for(name), 'count': 1},
        })

    def shapeless(file, result, ingredients):
        write(DATA / f'recipe/{file}.json', {
            'type': 'minecraft:crafting_shapeless', 'category': 'equipment',
            'ingredients': [{'item': item} for item in ingredients], 'result': {'id': id_for(result), 'count': 1},
        })

    shapeless(FILTER, FILTER, ['minecraft:paper', 'minecraft:charcoal', 'minecraft:charcoal'])
    shapeless('gas_mask_regeneration', 'gas_mask', [id_for('gas_mask'), id_for(FILTER)])
    write(DATA / 'recipe/mixing/scrubber_gypsum.json', {
        'type': 'create:mixing', 'ingredients': [{'item': 'minecraft:calcite'},
                                                {'type': 'neoforge:single', 'fluid': id_for(LIQUOR), 'amount': 500}],
        'results': [{'id': id_for('gypsum'), 'count': 1}], 'processing_time': 100,
    })


if __name__ == '__main__':
    portable_assets()
    recipes()
