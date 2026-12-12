#!/usr/bin/env python3
"""The high-pressure gas-liquid separator: the gas tank container's octagonal models and block state in a blue-grey vessel steel with a sight
glass. Writes its textures, models, block state, loot, tags and Ponder scene; its names and step texts are edited in the language files.
Run from the repository root."""
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import generate_gas_tank_container as tank

BLOCK = 'high_pressure_separator'
# A blue-grey pressure-vessel steel, so it reads as a different vessel from the bare steel gas tank.
VESSEL = {'shine': (132, 154, 178, 255), 'light': (96, 118, 144, 255), 'base': (76, 96, 120, 255), 'dark': (58, 74, 96, 255), 'weld': (30, 38, 52, 255)}
GLASS, WATER, BOLT, RING, HAZARD = (190, 222, 232, 255), (70, 150, 205, 255), (150, 160, 170, 255), (118, 126, 136, 255), (222, 176, 52, 255)


def details():
    """A level sight glass with bolts and a short hazard band on the shell. The head stays one flat colour, like the gas tank's."""
    from PIL import Image, ImageDraw
    folder = tank.A / 'textures/block' / BLOCK
    shell = Image.open(folder / 'shell.png').convert('RGBA')
    pen = ImageDraw.Draw(shell)
    for row in range(3, 14):
        pen.point((4, row), HAZARD if row // 2 % 2 else VESSEL['weld'])
    pen.rectangle((10, 3, 12, 13), fill=VESSEL['weld'])
    pen.rectangle((11, 4, 11, 12), fill=GLASS)
    pen.rectangle((11, 9, 11, 12), fill=WATER)
    for row in (3, 13): pen.point((9, row), BOLT); pen.point((13, row), BOLT)
    shell.save(folder / 'shell.png')


if __name__ == '__main__':
    tank.BLOCK, tank.STEEL = BLOCK, VESSEL
    tank.textures()
    details()
    tank.assets()
    tank.data()
    tank.tutorials()
    print('Generated the high-pressure separator: textures, models, block state, loot and its lesson; names and step texts are in the language files')
