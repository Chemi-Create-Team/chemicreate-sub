#!/usr/bin/env python3
"""The three player-plumbed wet cooling tower chapters. Coordinates use north as the inlet end."""
from collections import defaultdict
import json

import generate_petrochemical_ponder as ponder
from generate_ponder_language import ASSETS
from generate_process_tutorials import radiator_cell

CHAPTERS = ('module_cooling', 'module_cooling_expansion', 'module_cooling_integration')
TARGETS = (
    [(5, 4, 5), (5, 2, 5), (5, 5, 4), (5, 3, 4), (5, 3, 6)],
    [(5, 6, 6), (8, 5, 3), (8, 3, 3), (8, 3, 9)],
    [(6, 5, 4), (6, 4, 8), (6, 3, 11), (6, 3, 13)],
)


class Pipework:
    """Draw orthogonal pipes between existing tanks, pumps and cell ports, retaining all tee arms."""
    def __init__(self, scene):
        self.scene = scene
        self.connections = defaultdict(set)
        self.pumps = set()

    def join(self, *corners):
        for start, end in zip(corners, corners[1:]):
            delta = tuple(b - a for a, b in zip(start, end))
            assert sum(value != 0 for value in delta) == 1
            unit = tuple((v > 0) - (v < 0) for v in delta)
            sides = {step: side for side, step in ponder.DIRECTIONS.items()}
            pos = start
            while pos != end:
                other = tuple(n + d for n, d in zip(pos, unit))
                self.connections[pos].add(sides[unit])
                self.connections[other].add(sides[tuple(-d for d in unit)])
                pos = other

    def pump(self, x, y, z, drive_from_back=False):
        self.pumps.add((x, y, z))
        self.scene.pump(x, y, z, 'south')
        self.scene.block(x + 1, y, z, 'create:cogwheel', axis='z', waterlogged='false')
        motor_z = z + 1 if drive_from_back else z - 1
        self.scene.block(x + 1, y, motor_z, 'create:creative_motor', facing='north' if drive_from_back else 'south')

    def place(self):
        for pos, sides in self.connections.items():
            if pos in self.scene.positions:
                assert pos in self.pumps or len(sides) == 1, ('pipe obstructed by another block', pos)
                continue
            assert len(sides) >= 2, ('unconnected end', pos)
            self.scene.block(*pos, 'create:fluid_pipe', waterlogged='false',
                             **{side: str(side in sides).lower() for side in ponder.DIRECTIONS})


def cell(scene, x, z, block='cooler_radiator'):
    radiator_cell(scene.block, x - 1, 3, z - 1, 'north', block)
    scene.block(x, 2, z, 'create:shaft', axis='y', waterlogged='false')
    scene.block(x, 1, z, 'create:creative_motor', facing='up')


def tank(scene, x, y, z):
    scene.block(x, y, z, 'create:fluid_tank', bottom='true', top='true', shape='window')


def single():
    scene = ponder.Structure(11, 8)
    cell(scene, 5, 5)
    pipes = Pipework(scene)
    for y in (3, 5):
        tank(scene, 5, y, 1)
        pipes.pump(5, y, 2)
        pipes.join((5, y, 1), (5, y, 4))
    pipes.pump(5, 3, 8)
    tank(scene, 5, 3, 9)
    pipes.join((5, 3, 6), (5, 3, 9))
    pipes.place()
    return scene


def parallel():
    scene = ponder.Structure(17, 8)
    cell(scene, 5, 6)
    cell(scene, 11, 6, 'open_cooling_radiator')
    pipes = Pipework(scene)
    for y in (3, 5):
        tank(scene, 8, y, 1)
        pipes.pump(8, y, 2)
        pipes.join((8, y, 1), (8, y, 3))
        for x in (5, 11):
            pipes.join((8, y, 3), (x, y, 3), (x, y, 5))
    for x in (5, 11):
        pipes.join((x, 3, 7), (x, 3, 9), (8, 3, 9))
    pipes.pump(8, 3, 10, drive_from_back=True)
    tank(scene, 8, 3, 11)
    pipes.join((8, 3, 9), (8, 3, 11))
    pipes.place()
    return scene


def series():
    scene = ponder.Structure(17, 8)
    cell(scene, 6, 5)
    cell(scene, 6, 12)
    pipes = Pipework(scene)
    # Fluid passes through both cells in sequence. The riser goes from tier one to tier three.
    tank(scene, 6, 5, 1)
    pipes.pump(6, 5, 2)
    pipes.join((6, 5, 1), (6, 5, 4))
    pipes.pump(6, 5, 9)
    pipes.join((6, 3, 6), (6, 3, 8), (6, 5, 8), (6, 5, 11))
    pipes.pump(6, 3, 15)
    tank(scene, 6, 3, 16)
    pipes.join((6, 3, 13), (6, 3, 16))
    # Fan water is still in parallel, with no shared internal storage.
    tank(scene, 2, 3, 1)
    pipes.pump(2, 3, 2)
    pipes.join((2, 3, 1), (2, 3, 10))
    for z in (3, 10):
        pipes.join((2, 3, z), (6, 3, z), (6, 3, z + 1))
    pipes.place()
    return scene


def generate():
    catalog_path = ASSETS / 'ponder/tutorials.json'
    catalog = json.loads(catalog_path.read_text())
    previous = ponder.OUT
    try:
        ponder.OUT = ASSETS / 'ponder/plant'
        for name, targets, builder in zip(CHAPTERS, TARGETS, (single, parallel, series)):
            scene = builder()
            scene.save(name)
            entry = next(t for t in catalog if t['id'] == name)
            entry.update(size=scene.size[0], height=scene.size[1], scale=.65 if name == CHAPTERS[0] else .52)
            if 'open_cooling_radiator' not in entry['components']:
                entry['components'].insert(1, 'open_cooling_radiator')
            entry['steps'] = [dict(key='step_' + str(i), target=list(p)) for i, p in enumerate(targets)]
            if name == CHAPTERS[0]:
                entry['formed'] = 'step_1'
                entry['steps'][0]['reveal'] = [4, 3, 4, 6, 5, 6]
                entry['steps'][1].update(speed=64, reveal=[0, 1, 0, 10, 7, 10])
            else:
                entry.pop('formed', None)
                entry['steps'][0]['speed'] = 64
    finally:
        ponder.OUT = previous
    catalog_path.write_text(json.dumps(catalog, ensure_ascii=False, indent=2) + '\n')


if __name__ == '__main__':
    generate()
