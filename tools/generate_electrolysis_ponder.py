"""One independent cell, with a feed pump and space for the narrow outlets."""
from pathlib import Path
import generate_petrochemical_ponder as p

NS = 'create_kombinat:'


def unit():
    scene = p.Structure(5, 4)
    scene.block(3, 1, 2, NS + 'stainless_steel_basin', axis='z',
                **{side: str(side == 'up').lower() for side in p.DIRECTIONS})
    scene.block(3, 3, 2, NS + 'electrolysis_electrode_head', axis='z')
    scene.block(0, 1, 2, NS + 'corrosion_resistant_tank', bottom='true', top='true', shape='window')
    scene.block(1, 1, 2, NS + 'stainless_steel_pump', facing='east', waterlogged='false')
    scene.block(2, 1, 2, NS + 'corrosion_resistant_straight_pipe', axis='x', waterlogged='false',
                **{side: str(side in ('west', 'east')).lower() for side in p.DIRECTIONS})
    scene.block(1, 1, 3, 'create:cogwheel', axis='x', waterlogged='false')
    scene.block(0, 1, 3, 'create:creative_motor', facing='east')
    scene.block(4, 1, 4, 'electroenergetics:creative_battery')
    return scene, (3, 1, 2), (0, 1, 2), (3, 1, 1)


if __name__ == '__main__':
    p.OUT = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/create_kombinat/ponder/plant'
    unit()[0].save('electrolysis_cell')
    unit()[0].save('electrowinning')
