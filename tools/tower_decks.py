"""Bake each octagonal end as three disjoint quads with continuous planar UVs."""


def deck(radius, flat, y, side, texture):
    return {'deck': (radius, flat, y, side, texture.lstrip('#'))}


def dished_head(radius, lip, crown, frame):
    """Seat the cryogenic tank profile one pixel below the top flange."""
    from generate_cryogenic_tank import GAS_HEAD, TAN

    def ring(r, y):
        t = r * TAN
        return [(x, y, z) for x, z in ((r, t), (r, -t), (t, -r), (-t, -r),
                                       (-r, -t), (-r, t), (-t, r), (t, r))]

    seat = radius - 2
    base = lip - 1
    levels = [(radius, lip, frame), (seat, lip, frame)]
    levels.extend((seat * scale, base + (crown - base) * t, 'rim' if t == 0 else 'head')
                  for t, scale in GAS_HEAD)
    faces = []
    for (r, y, material), (s, h, _) in zip(levels, levels[1:]):
        outer, inner = ring(r, y), ring(s, h)
        for i in range(8):
            faces.append((material, [outer[i-1], outer[i], inner[i], inner[i-1]]))
    edge = ring(levels[-1][0], crown)
    for i in range(1, len(edge) - 1):
        faces.append(('crown', [edge[0], edge[i], edge[i+1]]))
    return {'head': (radius, faces)}


def composite(path, model):
    decks = [e['deck'] for e in model['elements'] if 'deck' in e]
    heads = [e['head'] for e in model['elements'] if 'head' in e]
    if not decks and not heads:
        return model
    model['elements'] = [e for e in model['elements'] if 'deck' not in e and 'head' not in e]
    obj = path.with_suffix('.obj')
    obj.parent.mkdir(parents=True, exist_ok=True)
    if heads:
        model['textures'] = dict(model['textures'], head='create_kombinat:block/cryogenic_tank/tank_head',
                                 rim='create_kombinat:block/cryogenic_tank/tank_head_rim',
                                 crown='create_kombinat:block/cryogenic_tank/tank_head_crown')
    materials = sorted({tex for *_, tex in decks} | {tex for _, faces in heads for tex, _ in faces})
    # Match the neutral tank head (mean 220) to each jacket, retaining its relief.
    tint = {
        'absorption_tower': (173, 177, 180),
        'fractionating_column': (182, 185, 185),
        'ammonia_separator': (155, 156, 158),
    }
    library = []
    for tex in materials:
        library.append(f'newmtl {tex}')
        if tex in ('head', 'rim', 'crown') and heads:
            library.append('Kd ' + ' '.join(f'{c / 220:.4f}' for c in tint[path.parent.name]))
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
            vertical = len({y for _, y, _ in points}) > 1 and tex not in ('head', 'rim')
            for j, (x, y, z) in enumerate(points):
                lines.append(f'v {(8+x)/16:.7f} {y/16:.7f} {(8+z)/16:.7f}')
                if vertical:
                    lines.append(f'vt {int(j in (1, 2))} {1 - (j // 2) / 16}')
                else:
                    lines.append(f'vt {.5+x/(2*radius):.7f} {.5-z/(2*radius):.7f}')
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
