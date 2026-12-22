#!/usr/bin/env python3
"""Native Minecraft pixel art and the crop-spraying Ponder fixture."""
from PIL import Image, ImageDraw
import generate_petrochemical_ponder as ponder
from generate_fertilizer_assets import TEXTURES, pile
from generate_synthesis_assets import cartridge
from generate_world_liquids import bucket_image, fluid_entries


FLUIDS = {
    'benzene', 'toluene', 'xylene', 'ethylbenzene', 'styrene', 'butadiene',
    'cumene', 'cumene_process_liquor', 'phenol', 'acetone', 'formaldehyde_solution',
    'chlorobenzene', 'chlorotoluene', 'hexane', 'recovered_solvent', 'liquid_fertilizer',
}


def polymer_block():
    image = Image.new('RGB', (16, 16), '#a4aaa4')
    draw = ImageDraw.Draw(image)
    draw.rectangle((0, 0, 15, 15), outline='#747f7e')
    draw.rectangle((1, 1, 14, 14), outline='#b9c4bc')
    draw.rectangle((2, 2, 13, 13), outline='#98a5a1')
    draw.line((3, 12, 12, 12), '#879594')
    for x, y in [(2, 2), (13, 2), (2, 13), (13, 13)]:
        draw.point((x, y), '#737d78')
    image.save(TEXTURES.parent / 'block/molded_polymer.png')


def sprayer_scene():
    ponder.OUT = TEXTURES.parents[1] / 'ponder/plant'
    scene = ponder.Structure(9, 5)
    scene.block(1, 1, 4, 'minecraft:water', level='0')
    for x in range(2, 5):
        for z in range(3, 6):
            scene.block(x, 1, z, 'minecraft:farmland', moisture='7')
            scene.block(x, 2, z, 'minecraft:wheat', age='0')
    scene.block(6, 1, 4, 'create:depot')
    scene.block(6, 3, 4, 'create:spout')
    scene.pipe(6, 4, 4, 'down', 'up')
    scene.save('liquid_fertilizer')


if __name__ == '__main__':
    for fluid in fluid_entries():
        if fluid['name'] in FLUIDS:
            bucket_image(fluid['name'] + '_bucket', fluid['color'], fluid['corrosive'])
    cartridge('cumene_catalyst_core', '#895f43', '#c7a575', '#8e9e82')
    cartridge('platinum_zeolite_core', '#769299', '#c5d8d4', '#aaa791')
    pile('phosphate_compound', [(2, 11), (6, 7), (8, 6), (12, 8), (14, 12), (11, 13), (3, 13)],
         ((89, 93, 76), (148, 150, 112), (110, 117, 86), (184, 182, 135)), 31)
    polymer_block()
    sprayer_scene()
