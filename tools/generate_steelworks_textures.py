#!/usr/bin/env python3
"""Paint the refractory brick and cast slab sprites."""
from pathlib import Path
from random import Random

from PIL import Image, ImageDraw

ASSETS = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/create_refinery_n_reactors/textures'
RNG = Random(39179)


def color(base, offset):
    return tuple(min(255, max(0, value + offset)) for value in base)


def speckle(image, box, base, variation):
    x1, y1, x2, y2 = box
    for y in range(y1, y2 + 1):
        for x in range(x1, x2 + 1):
            image.putpixel((x, y), (*color(base, RNG.randint(-variation, variation)), 255))


def save(image, name):
    path = ASSETS / (name + '.png')
    path.parent.mkdir(parents=True, exist_ok=True)
    image.save(path)


brick = Image.new('RGBA', (16, 16), (69, 56, 48, 255))
for y, bonds in ((0, (0, 8, 16)), (5, (0, 4, 12, 16)), (10, (0, 8, 16))):
    for x, right in zip(bonds, bonds[1:]):
        face = color((171, 129, 90), RNG.randint(-12, 12))
        speckle(brick, (x, y, right - 2, y + 3), face, 12)
        speckle(brick, (x, y, right - 2, y), color(face, 28), 9)
        speckle(brick, (x, y + 3, right - 2, y + 3), color(face, -20), 6)
        if x > 0:
            speckle(brick, (x, y + 1, x, y + 2), color(face, 8), 9)
speckle(brick, (0, 14, 15, 14), (95, 78, 64), 7)
save(brick, 'block/silica_refractory_bricks')

slab = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
draw = ImageDraw.Draw(slab)
draw.polygon([(1, 8), (10, 4), (15, 7), (15, 10), (6, 14), (1, 11)], fill='#343839')
draw.polygon([(2, 8), (10, 5), (14, 7), (6, 11)], fill='#a59b90')
draw.polygon([(2, 9), (6, 12), (6, 13), (2, 11)], fill='#65605d')
draw.polygon([(7, 11), (14, 8), (14, 10), (7, 13)], fill='#747674')
draw.line((3, 8, 10, 5), fill='#d1b198')
draw.line((7, 11, 14, 8), fill='#af9e90')
save(slab, 'item/cast_steel_slab')

# Stainless slab: same cast shape, brighter grey faces with a faint blue sheen and no rust tone.
slab = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
draw = ImageDraw.Draw(slab)
draw.polygon([(1, 8), (10, 4), (15, 7), (15, 10), (6, 14), (1, 11)], fill='#3c4245')
draw.polygon([(2, 8), (10, 5), (14, 7), (6, 11)], fill='#c3c9cc')
draw.polygon([(2, 9), (6, 12), (6, 13), (2, 11)], fill='#7c8487')
draw.polygon([(7, 11), (14, 8), (14, 10), (7, 13)], fill='#959da1')
draw.line((3, 8, 10, 5), fill='#eef3f5')
draw.line((7, 11, 14, 8), fill='#b4c0c6')
draw.point((9, 7), fill='#dbe6ec')
save(slab, 'item/cast_stainless_steel_slab')
