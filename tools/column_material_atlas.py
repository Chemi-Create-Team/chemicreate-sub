"""Samples from the generated steel, ivory paint and alloy artwork.

data/column_material_atlas.png was sampled from the supplied image
exec-7beb2b6b-42dd-418e-a489-6baef24b1f0f.png (2172×724), cropped 12 px
inside each original band and reduced to three 32×32 bands with box filtering.
"""
from itertools import product
from pathlib import Path
from PIL import Image


ATLAS = Path(__file__).resolve().parent / 'data/column_material_atlas.png'
MATERIALS = ('steel', 'enamel', 'alloy')
# Use the closest available RGB shade if a sampled texel has already occurred.
COLOR_OFFSETS = sorted(product(range(-5, 6), repeat=3),
                       key=lambda rgb: sum(c * c for c in rgb))


def material(name, size, patch=0):
    index = MATERIALS.index(name)
    with Image.open(ATLAS) as atlas:
        source = atlas.crop((32 * index, 0, 32 * (index + 1), 32))
    if size == 16:
        left, top = (patch % 2) * 16, (patch // 2) * 16
        source = source.crop((left, top, left + 16, top + 16))
    elif patch:
        source = source.transpose(Image.Transpose.ROTATE_90)
    return source


def shade(source, x, y, name, light, used):
    rgb = source.getpixel((x, y))
    if name == 'steel':
        rgb = tuple(round(164 + (c - 154) * .72) for c in rgb)
    elif name == 'enamel':
        gray = sum(rgb) / 3
        rgb = tuple(round(233 + (gray - 224) * .8 + (c - gray) * .16) for c in rgb)
    else:
        rgb = tuple(round(201 + (c - 204) * .85) for c in rgb)
    base = tuple(max(0, min(255, c + light)) for c in rgb)
    for offset in COLOR_OFFSETS:
        color = tuple(c + delta for c, delta in zip(base, offset))
        if all(0 <= c <= 255 for c in color) and color not in used:
            used.add(color)
            return color + (255,)
    raise ValueError('Sample has no available nearby RGB shade')
