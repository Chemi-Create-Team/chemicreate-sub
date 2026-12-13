#!/usr/bin/env python3
"""The high-pressure gas-liquid separator: the cryogenic tank's octagonal models, block state and textures. Writes its
models, block state, loot, tags and Ponder scene; its names and step texts are edited in the language files.
Run from the repository root."""
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import generate_cryogenic_tank as tank

BLOCK = 'high_pressure_separator'


if __name__ == '__main__':
    tank.BLOCK = BLOCK
    tank.TEXTURES = 'gas_tank_container'
    tank.assets()
    tank.data()
    tank.tutorials()
    print('Generated the high-pressure separator: models, block state, loot and its lesson; it wears its own gas_tank_container textures')
