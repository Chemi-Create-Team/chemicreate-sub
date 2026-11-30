#!/usr/bin/env python3
"""Hazard suit icons and armor layers, and the long GameTest corridor structure."""
from PIL import Image, ImageDraw
from generate_world_liquids import ASSETS, NS, write
import generate_petrochemical_ponder as ponder

TEXTURES = ASSETS / 'textures'


def icons():
    def icon(name, painter):
        image = Image.new('RGBA',(16,16))
        painter(ImageDraw.Draw(image))
        image.save(TEXTURES/f'item/{name}.png')
        write(ASSETS/f'models/item/{name}.json',{'parent':'minecraft:item/generated','textures':{'layer0':NS+'item/'+name}})

    for name, shape in {
        'helmet':[(2,6),(4,3),(11,3),(13,6),(13,13),(2,13)],
        'chestplate':[(2,4),(5,2),(11,2),(14,4),(15,9),(12,9),(12,14),(3,14),(3,9),(1,9)],
        'leggings':[(3,2),(12,2),(13,14),(9,14),(8,7),(7,14),(2,14)],
        'boots':[(3,4),(7,4),(7,10),(9,10),(9,4),(12,4),(13,11),(15,13),(15,14),(1,14),(1,11),(3,10)],
    }.items():
        def draw(d, part=name, points=shape):
            d.polygon(points,fill='#b49851',outline='#393936')
            d.line((4,4,11,4),fill='#e2c270')
            if part=='helmet':
                d.rectangle((3,6,12,9),fill='#303b3a')
                d.line((4,7,11,7),fill='#7daba5')
                d.rectangle((7,10,11,12),fill='#4b514b')
            if part=='chestplate':
                d.line((7,4,7,13),fill='#5a5345')
                d.line((4,10,11,10),fill='#343a37')
            if part=='leggings':
                d.line((3,3,12,3),fill='#363b36')
            if part=='boots':
                d.line((2,13,14,13),fill='#333736',width=2)
        icon('hazard_'+name,draw)


def armor():
    folder = TEXTURES/'models/armor'
    for layer in (1,2):
        img = Image.new('RGBA',(64,32))
        d = ImageDraw.Draw(img)
        def piece(x,y,w,h):
            d.rectangle((x,y,x+w-1,y+h-1),fill='#bca05b')
            d.line((x,y,x,y+h-1),fill='#d1b36a')
            d.line((x+w-1,y+1,x+w-1,y+h-1),fill='#9c813f')
        if layer == 1:
            for x in range(0,32,8): piece(x,8,8,8)
            for x in (8,16): piece(x,0,8,8)
            d.rectangle((8,9,15,13),fill='#303938')
            d.rectangle((9,10,14,12),fill='#628b87')
            d.line((9,10,13,10),fill='#a5c4bb')
            d.rectangle((10,13,13,15),fill='#434843')
            for x in range(0,32,8): d.line((x,15,x+7,15),fill='#343636')
            for x,w in [(16,4),(20,8),(28,4),(32,8),(40,4),(44,4),(48,4),(52,4)]:
                piece(x,20,w,12)
            for x,w in [(20,8),(28,8),(44,4),(48,4)]: piece(x,16,w,4)
            d.line((23,21,23,31),fill='#696047')
            d.rectangle((34,23,37,30),fill='#4d534c')
            d.line((35,24,35,29),fill='#8b9587')
            d.rectangle((40,29,55,31),fill='#383d39')
            d.rectangle((0,20,15,31),fill='#b69750')
            d.rectangle((0,28,15,31),fill='#363b36')
            d.line((4,28,7,28),fill='#777e77')
        else:
            for x in (0,4,8,12): piece(x,20,4,12)
            for x in (4,8): piece(x,16,4,4)
            for x in (16,20,28,32): piece(x,20,4 if x in (16,28) else 8,12)
            d.rectangle((16,20,39,22),fill='#3a3e36')
            d.line((0,31,15,31),fill='#504e3a')
        img.save(folder/f'chemical_hazard_layer_{layer}.png')


def structure():
    ponder.OUT = ASSETS.parents[1] / 'data/create_refinery_n_reactors/structure'
    long_test = ponder.Structure(1, 1, floor=False)
    long_test.size = (140, 10, 18)
    long_test.save('test_pressure_infrastructure')


if __name__ == '__main__':
    icons()
    armor()
    structure()
