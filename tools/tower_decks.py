"""Bake each octagonal end as three disjoint quads with continuous planar UVs."""


def deck(radius, flat, y, side, texture):
    return {'deck': (radius, flat, y, side, texture.lstrip('#'))}


def composite(path, model):
    decks = [e['deck'] for e in model['elements'] if 'deck' in e]
    if not decks:
        return model
    model['elements'] = [e for e in model['elements'] if 'deck' not in e]
    obj = path.with_suffix('.obj')
    obj.parent.mkdir(parents=True, exist_ok=True)
    materials = sorted({tex for *_, tex in decks})
    obj.with_suffix('.mtl').write_text(''.join(f'newmtl {t}\nmap_Kd #{t}\n' for t in materials))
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
    obj.write_text('\n'.join(lines)+'\n')
    mesh = {'loader': 'neoforge:obj', 'automatic_culling': False,
            'model': 'create_kombinat:models/block/' + path.parent.name + '/' + obj.name,
            'textures': {t: model['textures'][t] for t in materials}}
    return {'parent': 'minecraft:block/block', 'loader': 'neoforge:composite',
            'ambientocclusion': model.get('ambientocclusion', True),
            'textures': {'particle': model['textures']['particle']},
            'children': {'walls': model, 'decks': mesh}}
