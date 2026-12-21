#!/usr/bin/env python3
"""Generate high voltage cable, conductor and shared grate resources."""
import json
from pathlib import Path
from random import Random
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1]
NS = 'create_kombinat'
ASSETS = ROOT / 'src/main/resources/assets' / NS
DATA = ROOT / 'src/main/resources/data' / NS


def save(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, ensure_ascii=False, indent=2) + '\n')


def mottled_tile(color, seed, contrast):
    rng = Random(seed)
    patches = [[rng.choice((-2, -1, 0, 0, 1, 2)) for _ in range(4)] for _ in range(6)]
    bands = [rng.choice((-1, 0, 0, 1)) for _ in range(8)]
    image = Image.new('RGB', (16, 16))
    for y in range(16):
        for x in range(16):
            patch = patches[(y + (x // 4) % 2) // 3][x // 4]
            grain = rng.choice((-1, 0, 0, 0, 1))
            shift = (patch + bands[y // 2]) * contrast + grain * max(2, contrast // 2)
            image.putpixel((x, y), tuple(max(0, min(255, channel + shift)) for channel in color))
    return image


def cable(path):
    image = mottled_tile((51, 58, 62), seed=83, contrast=6)
    for y in range(16):
        for x in range(16):
            strand = (x + y // 2) % 7
            relief = 13 if strand < 2 else -10 if strand == 6 else 0
            image.putpixel((x, y), tuple(max(0, value + relief) for value in image.getpixel((x, y))))
    image.save(path / 'cable.png')

    # A half-block segment is the unit used by Electro Energetics' cable renderer.
    texture = f'{NS}:block/transmission_tower/cable'
    faces = {
        'north': {'uv': [0, 12, 3, 15]},
        'south': {'uv': [0, 12, 3, 15]},
        'east': {'uv': [0, 1, 16, 4]},
        'west': {'uv': [16, 5, 0, 8]},
        'up': {'uv': [0, 8, 16, 11], 'rotation': 90},
        'down': {'uv': [16, 12, 0, 15], 'rotation': 90},
    }
    for face in faces.values():
        face['texture'] = '#cable'
    save(ASSETS / 'models/block/transmission_tower/cable_segment.json', {
        'textures': {'cable': texture, 'particle': texture},
        'elements': [{'from': [-1.5, -1.5, 0], 'to': [1.5, 1.5, 8], 'faces': faces}],
    })


def textures():
    path = ASSETS / 'textures/block/transmission_tower'
    path.mkdir(parents=True, exist_ok=True)
    surfaces = (
        ('grate', (94, 101, 103), 9),
    )
    for seed, (name, color, contrast) in enumerate(surfaces, 47):
        image = mottled_tile(color, seed, contrast)
        for y in range(16):
            for x in range(16):
                relief = 17 if x < 2 else -15 if x > 13 else 0
                if name == 'grate' and x % 4 == 1:
                    relief -= 28
                if name == 'ceramic' and y in (3, 7, 12):
                    relief += 20
                image.putpixel((x, y), tuple(max(0, min(255, value + relief)) for value in image.getpixel((x, y))))
        image.save(path / f'{name}.png')

    cable(path)

    items = ASSETS / 'textures/item'
    for name in ('high_voltage_cable', 'high_voltage_conductor'):
        image = Image.new('RGBA', (16, 16))
        draw = ImageDraw.Draw(image)
        draw.ellipse((1, 2, 14, 13), fill='#252e36', outline='#1a2027')
        draw.ellipse((3, 3, 12, 11), fill='#647685', outline='#95a5ac')
        draw.ellipse((5, 5, 10, 10), fill='#273039')
        if name == 'high_voltage_cable':
            draw.polygon([(5, 3), (7, 1), (13, 4), (11, 6), (5, 6)], fill='#c6ad6c', outline='#60492e')
            draw.line((2, 12, 12, 12), fill='#a88a50', width=2)
        else:
            draw.line((11, 10, 13, 13, 15, 14), fill='#aabcca', width=2)
        image.save(items / f'{name}.png')
        save(ASSETS / f'models/item/{name}.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'{NS}:item/{name}'}})


def resources():
    def craft(name, pattern, key, count=1):
        save(DATA / f'recipe/{name}.json', {
            'type': 'minecraft:crafting_shaped', 'pattern': pattern, 'key': key,
            'result': {'id': f'{NS}:{name}', 'count': count},
        })
    craft('high_voltage_conductor', ['CAC', ' R '],
          {'C': {'item': 'electroenergetics:heavily_insulated_wire'}, 'A': {'tag': 'c:ingots/aluminum'},
           'R': {'tag': f'{NS}:industrial_gaskets'}}, 4)
    craft('high_voltage_cable', [' C ', 'CSC', ' C '],
          {'C': {'item': f'{NS}:high_voltage_conductor'}, 'S': {'item': 'electroenergetics:empty_spool'}})


if __name__ == '__main__':
    textures()
    resources()
