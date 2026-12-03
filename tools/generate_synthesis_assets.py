#!/usr/bin/env python3
"""16-pixel catalyst cartridges and the synthetic-process containers."""
from PIL import Image, ImageDraw
from generate_fertilizer_assets import TEXTURES, bucket
from generate_world_liquids import bucket_image


def cartridge(name, bed, highlight, rim):
    image = Image.new('RGBA', (16, 16))
    draw = ImageDraw.Draw(image)
    draw.polygon([(4, 2), (10, 2), (13, 5), (13, 12), (10, 14), (4, 14), (2, 12), (2, 4)], '#292d2f')
    draw.polygon([(4, 3), (10, 3), (12, 5), (12, 11), (10, 13), (4, 13), (3, 11), (3, 5)], '#616b68')
    draw.rectangle((4, 5, 11, 10), fill=bed)
    draw.line([(5, 5), (10, 5)], fill=highlight)
    for x, y in [(5, 7), (8, 6), (10, 8), (6, 9), (9, 10)]:
        draw.point((x, y), fill=highlight)
    draw.rectangle((4, 3, 10, 4), fill=rim)
    draw.rectangle((4, 11, 10, 12), fill=rim)
    draw.line([(4, 13), (10, 13)], fill='#383e40')
    draw.line([(3, 5), (3, 10)], fill='#959a8e')
    image.save(TEXTURES / (name + '.png'))


def wax():
    image = Image.new('RGBA', (16, 16))
    draw = ImageDraw.Draw(image)
    draw.polygon([(2, 8), (8, 4), (13, 6), (14, 10), (8, 14), (2, 12)], '#756954')
    draw.polygon([(3, 8), (8, 5), (12, 6), (13, 9), (8, 12), (3, 11)], '#d8c699')
    draw.polygon([(3, 8), (8, 5), (12, 6), (7, 9)], '#eee0b5')
    draw.polygon([(7, 9), (12, 6), (13, 9), (8, 12)], '#b9a475')
    draw.line([(4, 9), (6, 9)], fill='#f6e7c4')
    image.save(TEXTURES / 'paraffin_wax.png')


def alloy():
    image = Image.new('RGBA', (16, 16))
    draw = ImageDraw.Draw(image)
    draw.polygon([(2, 10), (5, 6), (13, 6), (14, 10), (11, 13), (3, 13)], '#3a3f48')
    draw.polygon([(3, 10), (5, 7), (12, 7), (13, 10), (11, 12), (4, 12)], '#7d8794')
    draw.polygon([(5, 7), (12, 7), (11, 9), (4, 9)], '#b4bdc9')
    draw.line([(5, 11), (10, 11)], fill='#5a626e')
    image.save(TEXTURES / 'sodium_lead_alloy.png')


if __name__ == '__main__':
    cartridge('shift_catalyst_core', '#636e75', '#bac4c8', '#b89d63')
    cartridge('iron_ft_catalyst_core', '#744b3f', '#c3835d', '#aca38d')
    cartridge('cobalt_ft_catalyst_core', '#385c79', '#78afc8', '#c49450')
    cartridge('zsm5_catalyst_core', '#725176', '#c3a4c6', '#b9b18a')
    wax()
    bucket('purified_syngas', '#86b0b2', '#c2dbd9')
    bucket('synthetic_crude_oil', '#524333', '#9e8364')
    bucket('ft_offgas', '#9aa673', '#cdd3a8')
    bucket('synthetic_naphtha', '#cfb173', '#f0d694')
    bucket('molten_paraffin', '#cabc9b', '#e6d9b1')
    bucket('btx', '#bc8048', '#e0a66c')
    alloy()
    bucket('synthetic_gasoline', '#d6ac5a', '#f2d58a')
    bucket('leaded_gasoline', '#c96f66', '#f0a59a')
    bucket('tetraethyl_lead', '#b8ac55', '#e8de8a')
    bucket('molten_salt', '#d9c595', '#f4e6c8')
    bucket('molten_sodium', '#98a0ac', '#c9ced6')
    bucket_image('ethyl_chloride_bucket', 0xFFE6EEF0)
    bucket_image('lead_exhaust_bucket', 0xFF7A7D80)
