#!/usr/bin/env python3
"""Build the Ponder structures of the centrifugal gas compressor and the expansion turbine: the 3x3x3 machine facing north on the floor, a shaft and motor at the back, a pump at the front eye and one above the discharge (turbine: inlet)."""
from generate_petrochemical_ponder import Structure, NS

CENTRE = (5, 2, 5)


def machine(name, eye_pump, discharge_pump):
    scene = Structure(11, 6)
    scene.block(*CENTRE, NS + name, facing='north')
    for right in (-1, 0, 1):
        for up in (-1, 0, 1):
            for z in (-1, 0, 1):
                if (right, up, z) != (0, 0, 0):
                    # facing north: the machine's right is east and its back is south
                    scene.block(CENTRE[0] + right, CENTRE[1] + up, CENTRE[2] + z, NS + name + '_part',
                        facing='north', x=str(right + 1), y=str(up + 1), z=str(z + 1))
    scene.pump(5, 2, 3, eye_pump)
    scene.block(5, 2, 7, 'create:shaft', axis='z', waterlogged='false')
    scene.block(5, 2, 8, 'create:creative_motor', facing='north')
    scene.pump(6, 4, 4, discharge_pump)
    scene.save(name)


machine('centrifugal_compressor', 'south', 'up')
machine('expansion_turbine', 'north', 'down')
