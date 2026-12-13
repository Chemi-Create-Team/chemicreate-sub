"""The fractionating column wears the cryogenic tank's painted textures, recoloured with the palette of the covered stirred tank's shell
(textures/block/lidded_vessel/shell_connected.png, used from the first commit to 0.48.1): its tones from shadow to highlight, interpolated
over the cryogenic tank's eight grey steps."""
from pathlib import Path
from PIL import Image

T = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/create_refinery_n_reactors/textures/block'
P = [165, 180, 196, 210, 222, 234, 246, 255]  # the cryogenic tank's grey steps
ANCHORS = [(0, (80, 80, 80)), (1, (98, 98, 97)), (2, (121, 121, 119)), (3.5, (142, 140, 140)), (5, (160, 160, 158)), (7, (224, 224, 224))]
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
