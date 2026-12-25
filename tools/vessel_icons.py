"""Compact inventory silhouettes. Keep world meshes independent of item proportions."""
from generate_stirred_tank_vessel import A, SIDES, composite, horizontal_face, obj_model, octagon, vertical_face, write


def vessel(name):
    column = name == 'fractionating_column'
    drum = name == 'gas_liquid_separator'
    folder = 'ammonia_separator' if drum else 'fractionating_column' if column else 'absorption_tower'
    base = 'create_kombinat:block/' + folder + '/'
    textures = {'shell': base + ('steel' if column else 'shell'), 'lid': base + 'lid',
                'rim': base + ('deck' if not drum else 'frame'), 'ladder': 'create:block/ladder_brass',
                'pipe': 'create:block/axis', 'port': 'create:block/axis_top'}
    textures['particle'] = textures['shell']
    elements, faces = [], []

    def section(r, lo, hi, material):
        points = octagon(r)
        for i, b in enumerate(points):
            mat, vertices, normal = vertical_face(b, points[i-1], lo, hi, material)
            span = vertices[-1][3]
            faces.append((mat, [(x, y, z, u / span * (.5 if folder == 'absorption_tower' else 1),
                                 v * 16 / (hi-lo) if material == 'shell' else v) for x, y, z, u, v in vertices], normal))

    def flange(r, y):
        section(r, y, y+1, 'rim')
        for up in (False, True):
            faces.append(horizontal_face(octagon(r), y+int(up), 'lid' if up else 'rim', up,
                                         lambda x,z: ((x-8+r)/(2*r), (z-8+r)/(2*r))))

    def box(lo, hi, mat, uv):
        elements.append({'from': lo, 'to': hi, 'faces': {f: {'texture': '#'+mat, 'uv': uv}
                         for f in (*SIDES, 'up', 'down')}})

    levels = [0, 5, 10, 15] if column else [2, 13] if drum else [1, 7, 13]
    radius = 5 if column else 6
    for y in levels:
        flange(radius, y)
    for lo, hi in zip(levels, levels[1:]):
        section(radius-.65, lo+1, hi, 'shell')
    if not drum:
        for lo, hi in zip(levels, levels[1:]):
            elements.append({'from': [5,lo,7.85-radius], 'to': [11,hi,7.85-radius],
                             'faces': {'north': {'texture': '#ladder', 'uv': [2,0,14,12]}}})
    if not column:
        box([6,14,6], [10,16,10], 'pipe', [6,0,10,8])
        box([5.5,15,5.5], [10.5,16,10.5], 'port', [5,5,11,11])
    if drum:
        box([6,0,6], [10,2,10], 'pipe', [6,0,10,8])
        textures['glass'] = base+'glass'
        textures['liquid'] = 'minecraft:block/light_blue_concrete'
        box([6,4,1.9], [10,12,3], 'rim', [0,0,8,16])
        box([7,5,1.7], [9,11,2], 'glass', [0,0,16,16])
        box([6.9,5,1.6], [9.1,8.5,1.7], 'liquid', [0,0,8,12])
    elif not column:
        for y in (3, 9):
            box([0,y,6.5], [3,y+3,9.5], 'pipe', [6,0,10,8])
            box([-1,y-.5,6], [0,y+3.5,10], 'port', [5,5,11,11])
    body = {'parent':'minecraft:block/block', 'render_type':'minecraft:cutout', 'textures':textures, 'elements':elements}
    model = composite(body, obj_model('item/'+name, faces, textures))
    scale = .83 if column else .82 if drum else .84
    model['display'] = {'gui': {'rotation':[30,225,0], 'scale':[scale]*3}}
    write(A / f'models/item/{name}.json', model)


if __name__ == '__main__':
    for item in ('fractionating_column', 'large_absorption_tower', 'gas_liquid_separator'):
        vessel(item)
