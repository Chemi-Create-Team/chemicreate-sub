#!/usr/bin/env python3
"""Show the one-piece opposed compressor and external series piping."""
from generate_petrochemical_ponder import Structure, NS

scene = Structure(11, 6)
scene.block(5, 3, 4, NS + 'reciprocating_compressor', face='floor',
            facing='north', opposed='true', waterlogged='false', window='false')
for x in (3, 7):
    inward = 'east' if x < 5 else 'west'
    scene.block(x, 3, 4, NS + 'reciprocating_cylinder', to_center=inward, rod='false')
    scene.block((x + 5) // 2, 3, 4, NS + 'reciprocating_cylinder', to_center=inward, rod='true')
    for y in (2, 4):
        scene.block(x, y, 4, NS + 'stainless_steel_pump', facing='down', waterlogged='false')
scene.block(5, 3, 5, NS + 'reciprocating_drive_shaft', axis='z', waterlogged='false')
scene.block(5, 3, 6, 'create:creative_motor', facing='north')

# From the left discharge pump, around the rear, to the right suction pump.
scene.pipe(3, 1, 4, 'up', 'south')
scene.pipe(3, 1, 5, 'north', 'east')
for x in (4, 5, 6):
    scene.pipe(x, 1, 5, 'west', 'east')
scene.pipe(7, 1, 5, 'west', 'up')
for y in (2, 3, 4):
    scene.pipe(7, y, 5, 'down', 'up')
scene.pipe(7, 5, 5, 'down', 'north')
scene.pipe(7, 5, 4, 'south', 'down')

scene.save('reciprocating_compressor')
