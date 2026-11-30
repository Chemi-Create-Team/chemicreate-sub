"""Shared structure helpers for the plant Ponder generators: stainless steel pipe, formed radiator cell and fan shroud orientation."""
NS='create_refinery_n_reactors:'

def pipe(s,x,y,z,*sides):
 s.block(x,y,z,NS+'stainless_steel_pipe',**{side:str(side in sides).lower() for side in ('north','south','east','west','up','down')},waterlogged='false')

def radiator_cell(put, x0, y0, z0, front, block='cooler_radiator', front_covered=False, back_covered=False):
    """Place one formed 3×3 cell from its lower corner. A covered face touches the next cell of a row and has no ports; the exposed face
    then carries the replacement ports (same rule as RadiatorBlockEntity.layout)."""
    front_offset = {'north': (0, -1), 'south': (0, 1), 'west': (-1, 0), 'east': (1, 0)}[front]
    back = {'north': 'south', 'south': 'north', 'west': 'east', 'east': 'west'}[front]
    closed = not block.startswith('open')
    for x in range(3):
        for z in range(3):
            dx, dz = x - 1, z - 1
            for tier, section in enumerate(('bottom', 'middle', 'top')):
                on_front, on_back = (dx, dz) == front_offset, (-dx, -dz) == front_offset
                front_open, back_open = not front_covered, not back_covered
                inlet = tier == 2 and (on_front and front_open or on_back and back_open and front_covered)
                makeup = closed and (tier == 0 and on_front and front_open or tier == 1 and on_back and back_open and front_covered)
                outlet = tier == 0 and on_back and back_open or tier == 1 and on_front and front_open and back_covered
                port = inlet or makeup or outlet
                put(x0 + x, y0 + tier, z0 + z, NS + block, section=section,
                    facing=back if on_back and port else front, port=str(port).lower(),
                    outlet=str(outlet).lower(), drive=str(dx == dz == 0).lower(),
                    cell_x=str(x), cell_z=str(z))
            if dx or dz:
                put(x0 + x, y0 + 3, z0 + z, NS + 'cooling_fan_shroud', **shroud(-dx, -dz))
    put(x0 + 1, y0 + 3, z0 + 1, NS + 'cooling_fan')


def shroud(dx,dz):
 """Same orientation rule as CoolingFanShroudBlock.around: the hub lies at (dx, dz)."""
 steps={'south':(0,1),'west':(-1,0),'north':(0,-1),'east':(1,0)};ccw={'south':'east','east':'north','north':'west','west':'south'}
 if dx==0 or dz==0:return {'facing':next(f for f,v in steps.items() if v==(dx,dz)),'part':'side'}
 return {'facing':next(f for f in steps if (steps[f][0]+steps[ccw[f]][0],steps[f][1]+steps[ccw[f]][1])==(dx,dz)),'part':'corner'}
