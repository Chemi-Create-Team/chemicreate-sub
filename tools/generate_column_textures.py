"""The fractionating column wears the cryogenic tank's painted textures, recoloured with the palette of the stainless steel tank texture
used from the first release to 0.48.1 (its tones from shadow to highlight, interpolated over the cryogenic tank's eight grey steps)."""
from pathlib import Path
from PIL import Image

T = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/create_refinery_n_reactors/textures/block'
P = [165, 180, 196, 210, 222, 234, 246, 255]  # the cryogenic tank's grey steps
ANCHORS = [(0, (122, 129, 138)), (1, (146, 153, 162)), (3, (168, 175, 184)), (5, (222, 228, 234)), (7, (236, 240, 244))]  # its body tone in the middle
SOURCES = {'plate': 'tank_shell', 'edge': 'tank_band', 'frame': 'tank_saddle', 'steel': 'tank_head'}


def tone(i):
    for (a, ca), (b, cb) in zip(ANCHORS, ANCHORS[1:]):
        if a <= i <= b:
            t = (i - a) / (b - a)
            return tuple(round(x + (y - x) * t) for x, y in zip(ca, cb))


RAMP = {g: tone(i) for i, g in enumerate(P)}

for name, source in SOURCES.items():
    im = Image.open(T / 'cryogenic_tank' / f'{source}.png').convert('RGBA')
    px = im.load()
    for y in range(im.height):
        for x in range(im.width):
            r, g, b, a = px[x, y]
            px[x, y] = (*RAMP[min(P, key=lambda s: abs(s - r))], a)
    im.save(T / 'fractionating_column' / f'{name}.png')
print('Recoloured', ', '.join(SOURCES))
