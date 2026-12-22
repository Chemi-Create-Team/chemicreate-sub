#!/usr/bin/env python3
"""Generate the shared grate texture."""
from pathlib import Path
from random import Random
from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
NS = 'create_kombinat'
ASSETS = ROOT / 'src/main/resources/assets' / NS


def mottled_tile(color, seed, contrast):
    rng = Random(seed)
    patches = [[rng.choice((-2, -1, 0, 0, 1, 2)) for _ in range(4)] for _ in range(6)]
    bands = [rng.choice((-1, 0, 0, 1)) for _ in range(8)]
    image = Image.new('RGB', (16, 16))
    for y in range(16):
        for x in range(16):
            patch = patches[(y + (x // 4) % 2) // 3][x // 4]
            grain = rng.choice((-1, 0, 0, 0, 1))
            shift = (patch + bands[y // 2]) * contrast + grain * max(2, contrast // 2)
            image.putpixel((x, y), tuple(max(0, min(255, channel + shift)) for channel in color))
    return image


def textures():
    path = ASSETS / 'textures/block/transmission_tower'
    path.mkdir(parents=True, exist_ok=True)
    surfaces = (
        ('grate', (94, 101, 103), 9),
    )
    for seed, (name, color, contrast) in enumerate(surfaces, 47):
        image = mottled_tile(color, seed, contrast)
        for y in range(16):
            for x in range(16):
                relief = 17 if x < 2 else -15 if x > 13 else 0
                if name == 'grate' and x % 4 == 1:
                    relief -= 28
                if name == 'ceramic' and y in (3, 7, 12):
                    relief += 20
                image.putpixel((x, y), tuple(max(0, min(255, value + relief)) for value in image.getpixel((x, y))))
        image.save(path / f'{name}.png')



if __name__ == "__main__":
    textures()
