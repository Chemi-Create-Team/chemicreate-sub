"""Bake each octagonal end as three disjoint quads with continuous planar UVs."""


def deck(radius, flat, y, side, texture):
    return {'deck': (radius, flat, y, side, texture.lstrip('#'))}


def dished_head(radius, lip, crown, frame, panel=None):
    """Seat the cryogenic tank profile flush with the top flange."""
    from generate_cryogenic_tank import GAS_HEAD, TAN

    def ring(r, y):
        t = r * TAN
        return [(x, y, z) for x, z in ((r, t), (r, -t), (t, -r), (-t, -r),
                                       (-r, -t), (-r, t), (-t, r), (t, r))]

    seat = radius - 2
    levels = [(radius, lip, frame)]
    levels.extend((seat * scale, lip + (crown - lip) * t, 'rim' if t == 0 else 'head')
                  for t, scale in GAS_HEAD)
    faces = []
    distance = 0
    for (r, y, material), (s, h, _) in zip(levels, levels[1:]):
        outer, inner = ring(r, y), ring(s, h)
        # Wrap one wall panel around each bevel, continuous across its four slopes.
        next_distance = distance + ((r-s)**2 + (h-y)**2)**.5 if h != y else distance
        for i in range(8):
            points = [outer[i-1], outer[i], inner[i], inner[i-1]]
            if panel and h != y:
                uv = [(0, distance), (16, distance), (16, next_distance), (0, next_distance)]
                faces.append((panel, [(*pt, u/16, v/16) for pt, (u, v) in zip(points, uv)]))
            else:
                faces.append((material, points))
        distance = next_distance
    edge = ring(levels[-1][0], crown)
    if panel:
        diameter = 2 * levels[-1][0]
        edge = [(x, y, z, .5+x/diameter, .5-z/diameter) for x, y, z in edge]
    for i in range(1, len(edge) - 1):
        faces.append((panel or 'crown', [edge[0], edge[i], edge[i+1]]))
    return {'head': (radius, faces)}


def composite(path, model):
    decks = [e['deck'] for e in model['elements'] if 'deck' in e]
    heads = [e['head'] for e in model['elements'] if 'head' in e]
    if not decks and not heads:
        return model
    model['elements'] = [e for e in model['elements'] if 'deck' not in e and 'head' not in e]
    obj = path.with_suffix('.obj')
    obj.parent.mkdir(parents=True, exist_ok=True)
    if heads and any(tex == 'crown' for _, faces in heads for tex, _ in faces):
        model['textures'] = dict(model['textures'], head='create_kombinat:block/cryogenic_tank/tank_head',
                                 rim='create_kombinat:block/cryogenic_tank/tank_head_rim',
                                 crown='create_kombinat:block/cryogenic_tank/tank_head_crown')
    materials = sorted({tex for *_, tex in decks} | {tex for _, faces in heads for tex, _ in faces})
    # Match the neutral tank head (mean 220) to each jacket, retaining its relief.
    tint = {
        'absorption_tower': (173, 177, 180),
        'ammonia_separator': (184, 191, 195),
    }
    library = []
    for tex in materials:
        library.append(f'newmtl {tex}')
        if heads and tex == 'plate':
            library.append('Kd 0.90 0.90 0.90')
        if tex in ('head', 'rim', 'crown') and heads:
            from generate_cryogenic_tank import CROWN_GAIN
            # Allow for stronger sky-facing light on upright vessels.
            gain = .90 * (CROWN_GAIN if tex == 'crown' else 1)
            library.append('Kd ' + ' '.join(f'{c * gain / 220.5:.4f}' for c in tint[path.parent.name]))
        library.append(f'map_Kd #{tex}')
    obj.with_suffix('.mtl').write_text('\n'.join(library) + '\n')
    lines = ['mtllib ' + obj.with_suffix('.mtl').name]
    index = 1
    seen = set()
    for radius, flat, y, side, texture in decks:
        assert 0 < flat < radius and (y, side) not in seen
        seen.add((y, side))
        lines.append('usemtl ' + texture)
        rows = [(-radius, flat), (-flat, radius), (flat, radius), (radius, flat)]
        for (z0, w0), (z1, w1) in zip(rows, rows[1:]):
            points = [(-w0, z0), (-w1, z1), (w1, z1), (w0, z0)]
            if side == 'down':
                points.reverse()
            for x, z in points:
                lines.append(f'v {(8+x)/16:.7f} {y/16:.7f} {(8+z)/16:.7f}')
                lines.append(f'vt {.5+x/(2*radius):.7f} {.5+z/(2*radius):.7f}')
            lines.append('f ' + ' '.join(f'{i}/{i}' for i in range(index, index+4)))
            index += 4
    for radius, faces in heads:
        for tex, points in faces:
            lines.append('usemtl ' + tex)
            for x, y, z, *uv in points:
                lines.append(f'v {(8+x)/16:.7f} {y/16:.7f} {(8+z)/16:.7f}')
                u, v = uv or (.5+x/(2*radius), .5-z/(2*radius))
                lines.append(f'vt {u:.7f} {v:.7f}')
            lines.append('f ' + ' '.join(f'{i}/{i}' for i in range(index, index+len(points))))
            index += len(points)
    obj.write_text('\n'.join(lines)+'\n')
    mesh = {'loader': 'neoforge:obj', 'automatic_culling': False,
            'model': 'create_kombinat:models/block/' + path.parent.name + '/' + obj.name,
            'textures': {t: model['textures'][t] for t in materials}}
    return {'parent': 'minecraft:block/block', 'loader': 'neoforge:composite',
            'ambientocclusion': model.get('ambientocclusion', True),
            'textures': {'particle': model['textures']['particle']},
            'children': {'walls': model, 'decks': mesh}}
