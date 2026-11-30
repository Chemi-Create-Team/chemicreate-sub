#!/usr/bin/env python3
"""Six joined cooler slices with a cutaway below the shaft and a rooftop lever."""
import generate_petrochemical_ponder as ponder

scene = ponder.Structure(11, 7)
for z in range(3, 9):
    for x, column in enumerate(('left', 'center', 'right'), start=4):
        if x != 5:
            scene.block(x, 1, z, 'minecraft:smooth_stone')
        for layer in range(4):
            state = dict(facing='north', closed='false', section='single')
            if x == 5 and layer == 0:
                scene.block(x, 2, z, ponder.NS + 'forced_draft_cooler', fan_shaft='false', **state)
            else:
                scene.block(x, layer + 2, z, ponder.NS + 'forced_draft_cooler_part',
                            column=column, layer=str(layer), **state)

for z in (4, 7):
    scene.replace(5, 0, z, 'create:creative_motor', facing='up')
    scene.block(5, 1, z, 'create:shaft', axis='y', waterlogged='false')
for z in (1, 2, 9, 10):
    scene.block(5, 4, z, 'create:fluid_pipe', north='true', south='true',
                east='false', west='false', up='false', down='false', waterlogged='false')

for y in range(1, 6):
    scene.block(7, y, 8, 'minecraft:polished_andesite')
scene.block(7, 6, 8, 'minecraft:lever', face='floor', facing='north', powered='false')
ponder.OUT = ponder.OUT.parent / 'plant'
scene.save('forced_draft_cooler')
