#!/usr/bin/env python3
"""Build the Ponder structures of the centrifugal gas compressor and the expansion turbine: the 3x3x1 machine facing north on the floor, a shaft and motor directly behind it, a pump at the front eye and one above the discharge (turbine: inlet)."""
from generate_petrochemical_ponder import Structure, NS

CENTRE = (5, 2, 5)


def machine(name, eye_pump, discharge_pump):
    block = "centrifugal_compressor"
    scene = Structure(11, 6)
    scene.block(*CENTRE, NS + block, facing='north')
    for right in (-1, 0, 1):
        for up in (-1, 0, 1):
            if (right, up) != (0, 0):
                # facing north: the machine's right is east; z is always 1, the one layer
                scene.block(CENTRE[0] + right, CENTRE[1] + up, CENTRE[2], NS + block + '_part',
                    facing='north', x=str(right + 1), y=str(up + 1), z='1')
    scene.pump(5, 2, 4, eye_pump)
    scene.block(5, 2, 6, 'create:shaft', axis='z', waterlogged='false')
    scene.block(5, 2, 7, 'create:creative_motor', facing='north')
    scene.pump(6, 4, 5, discharge_pump)
    scene.save(name)


machine('centrifugal_compressor', 'south', 'up')
machine('centrifugal_expansion', 'north', 'down')
