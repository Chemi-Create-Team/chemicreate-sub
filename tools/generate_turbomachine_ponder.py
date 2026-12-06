#!/usr/bin/env python3
"""Build the centrifugal turbomachine Ponder structure: the 3x3x3 machine facing north on the floor, a shaft and motor at the back eye, pumps at the front eye and the two discharges."""
from generate_petrochemical_ponder import Structure, NS

scene = Structure(11, 6)
CENTRE = (5, 2, 5)
scene.block(*CENTRE, NS + 'centrifugal_turbomachine', facing='north')
for right in (-1, 0, 1):
    for up in (-1, 0, 1):
        for z in (-1, 0, 1):
            if (right, up, z) != (0, 0, 0):
                # facing north: the machine's right is east and its back is south
                scene.block(CENTRE[0] + right, CENTRE[1] + up, CENTRE[2] + z, NS + 'centrifugal_turbomachine_part',
                    facing='north', x=str(right + 1), y=str(up + 1), z=str(z + 1))
scene.pump(5, 2, 3, 'south')
scene.block(5, 2, 7, 'create:shaft', axis='z', waterlogged='false')
scene.block(5, 2, 8, 'create:creative_motor', facing='north')
scene.pump(6, 4, 4, 'up')
scene.pump(6, 4, 6, 'up')
scene.save('centrifugal_turbomachine')
