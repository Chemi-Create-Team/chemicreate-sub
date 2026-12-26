"""Bake planar octagonal ends with separate edge-aligned lid trim."""


def deck(radius, flat, y, side, texture):
    return {'deck': (radius, flat, y, side, texture.lstrip('#'))}


def flat_lid(radius, y):
    # The centre fitting uses the same eight texels on every vessel.
    faces = {'up': {'texture': '#lid', 'uv': [6, 6, 10, 10]}}
    for side in ('north', 'south', 'east', 'west'):
        faces[side] = {'texture': '#lid', 'uv': [6, 5.5, 10, 6]}
    return [deck(radius, radius * (2**.5 - 1), y, 'up', 'lid'),
            {'from': [4, y, 4], 'to': [12, y+1, 12], 'faces': faces}]


def lid_texture(folder):
    from PIL import Image

    if folder.name == 'fractionating_column':
        from generate_column_textures import lid
        return lid()
    from generate_column_textures import SILVER
    levels = (2, 4, 5, 6, 7, 8, 9, 10) if folder.name == 'absorption_tower' else (1, 3, 4, 5, 6, 7, 8, 9)
    palette = [SILVER[i] for i in levels]
    lid = Image.new('RGB', (32, 32))
    for j in range(32):
        for i in range(32):
            x, z = i-15.5, j-15.5
            r = max(abs(x), abs(z))
            tone = (3, 4, 4, 5, 5, 4, 4, 4, 3, 3, 4, 4, 4, 4, 4, 4)[(i+j//3)%16]
            if r >= 13:
                tone = (1, 6, 3)[int(min(15, r))-13]
            if abs(x) == 5.5 and abs(z) == 14.5 or abs(z) == 5.5 and abs(x) == 14.5:
                tone = 0
            if max(abs(x), abs(z)) <= 4.5:
                tone = 1
            if max(abs(x), abs(z)) <= 3.5:
                tone = int(('66666665','61555513','65000043','65011143',
                            '65011143','65444443','61444413','53333332')[j-12][i-12])
            lid.putpixel((i, j), palette[tone])
    lid.save(folder / 'lid.png')


def composite(path, model):
    decks = [e['deck'] for e in model['elements'] if 'deck' in e]
    if not decks:
        return model
    model['elements'] = [e for e in model['elements'] if 'deck' not in e]
    obj = path.with_suffix('.obj')
    obj.parent.mkdir(parents=True, exist_ok=True)
    materials = sorted({tex for *_, tex in decks})
    if 'lid' in materials:
        model['textures'] = dict(model['textures'], lid=f'create_kombinat:block/{path.parent.name}/lid')
    library = []
    for tex in materials:
        library.append(f'newmtl {tex}')
        if tex == 'lid':
            library.append('Kd 0.90 0.90 0.90')
        library.append(f'map_Kd #{tex}')
    obj.with_suffix('.mtl').write_text('\n'.join(library) + '\n')
    lines = ['mtllib ' + obj.with_suffix('.mtl').name]
    index = 1
    seen = set()
    for radius, flat, y, side, texture in decks:
        assert 0 < flat < radius and (y, side) not in seen
        seen.add((y, side))
        lines.append('usemtl ' + texture)
        uv_radius = radius
        if texture == 'lid':
            # Map the same straight three-texel strip along all eight edges.
            outer = [(-flat, -radius), (-radius, -flat), (-radius, flat), (-flat, radius),
                     (flat, radius), (radius, flat), (radius, -flat), (flat, -radius)]
            scale = 13 / 16
            for a, b in zip(outer, outer[1:] + outer[:1]):
                for (x, z), k, sign in ((a, 1, -1), (b, 1, 1), (b, scale, 1), (a, scale, -1)):
                    lines.append(f'v {(8+x*k)/16:.7f} {y/16:.7f} {(8+z*k)/16:.7f}')
                    lines.append(f'vt {.5+sign*k*flat/(2*radius):.7f} {.5-k/2:.7f}')
                lines.append('f ' + ' '.join(f'{i}/{i}' for i in range(index, index+4)))
                index += 4
            radius *= scale
            flat *= scale
        rows = [(-radius, flat), (-flat, radius), (flat, radius), (radius, flat)]
        for (z0, w0), (z1, w1) in zip(rows, rows[1:]):
            points = [(-w0, z0), (-w1, z1), (w1, z1), (w0, z0)]
            if side == 'down':
                points.reverse()
            for x, z in points:
                lines.append(f'v {(8+x)/16:.7f} {y/16:.7f} {(8+z)/16:.7f}')
                lines.append(f'vt {.5+x/(2*uv_radius):.7f} {.5+z/(2*uv_radius):.7f}')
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


if __name__ == '__main__':
    from pathlib import Path
    root = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/create_kombinat/textures/block'
    for name in ('absorption_tower', 'fractionating_column', 'ammonia_separator'):
        lid_texture(root / name)
