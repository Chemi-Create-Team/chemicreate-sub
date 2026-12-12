#!/usr/bin/env python3
"""Build the raw process gas bucket and the gas plume and mist textures."""
from math import cos, exp, sin

from PIL import Image

from generate_industrial_gas_safety import ASSETS
from generate_world_liquids import bucket_image


def plume_texture():
    size = 32
    image = Image.new('RGBA', (size, size))
    lobes = ((-.24, .08, .5, .69), (.28, -.05, .49, .63), (-.31, -.35, .42, .58),
             (.16, .42, .40, .5), (.48, -.38, .33, .36), (-.43, .38, .36, .42))
    for y in range(size):
        v = 2 * y / (size - 1) - 1
        for x in range(size):
            u = 2 * x / (size - 1) - 1
            cloud = sum(weight * exp(-((u - dx) ** 2 + (v - dy) ** 2) / width ** 2) for dx, dy, width, weight in lobes)
            texture = .92 + .08 * cos(10 * u + 7 * v) + .065 * sin(15 * u - 11 * v)
            edge = max(0, 1 - u * u - v * v)
            alpha = round(235 * min(1, cloud * texture) * edge ** .55)
            image.putpixel((x, y), (255, 255, 255, alpha))
    image.save(ASSETS / 'textures/entity/gas_plume.png')


def mist_texture():
    """The ground mist's density pattern, baked from the same value noise the old ground shader evaluated per pixel, so it looks the same with or without a shader pack.

    One tile covers 32 blocks and wraps. Alpha is the pattern's density factor (never below 0.1, which the entity program discards), and the grey level follows it.
    """
    import numpy as np
    size, y = 256, 3.17
    u = (np.arange(size) + .5) / size
    gx, gz = np.meshgrid(u, u)

    def hash3(x, yy, z):
        px, py, pz = (np.mod(v * k, 1) for v, k in ((x, .1031), (yy, .1030), (z, .0973)))
        d = px * (py + 33.33) + py * (pz + 33.33) + pz * (px + 33.33)
        px, py, pz = px + d, py + d, pz + d
        return np.mod((px + py) * pz, 1)

    def noise(x, yy, z, period):
        ix, iy, iz = np.floor(x), np.floor(yy), np.floor(z)
        fx, fy, fz = (v - np.floor(v) for v in (x, yy, z))
        fx, fy, fz = (f * f * (3 - 2 * f) for f in (fx, fy, fz))
        lx, hx = np.mod(ix, period[0]), np.mod(ix + 1, period[0])
        lz, hz = np.mod(iz, period[1]), np.mod(iz + 1, period[1])
        def plane(yo):
            a = hash3(lx, iy + yo, lz) * (1 - fx) + hash3(hx, iy + yo, lz) * fx
            b = hash3(lx, iy + yo, hz) * (1 - fx) + hash3(hx, iy + yo, hz) * fx
            return a * (1 - fz) + b * fz
        return plane(0) * (1 - fy) + plane(1) * fy

    px, pz = gx * 21, gz * 21
    drift = noise(px * .52, y * .52, pz * .52, (11, 11))
    px, pz, py = px + (drift - .5) * .64, pz + (drift - .5) * .50, y + (drift - .5) * .24
    broad = noise(px, py, pz, (21, 21))
    fine = noise(px * 49 / 21 + 4, py * 2.35 + 2, pz * 49 / 21 + 7, (49, 49))
    folds = broad * .67 + fine * .33
    t = np.clip((folds - .2) / .58, 0, 1)
    density = .12 + 1.8 * t * t * (3 - 2 * t)
    alpha = np.clip(density / 1.92, .11, 1)
    grey = np.clip(.81 + .21 * folds, 0, 1)
    pixels = np.dstack([np.round(grey * 255)] * 3 + [np.round(alpha * 255)]).astype(np.uint8)
    Image.fromarray(pixels, 'RGBA').save(ASSETS / 'textures/entity/gas_mist.png')


if __name__ == '__main__':
    bucket_image('raw_process_gas_bucket', 0xFFBFCAD0)
    plume_texture()
    mist_texture()
