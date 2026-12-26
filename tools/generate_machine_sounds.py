#!/usr/bin/env python3
"""Original, deterministic mono industrial sounds encoded with libsndfile.

Loops are crossfaded with their continuation. The compressor uses a single
pressure stroke so the game can set the cadence independently of its pitch.
"""
import ctypes
import ctypes.util
import math
import random
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / 'src/main/resources/assets/create_kombinat/sounds/machine'
RATE, SECONDS = 22050, 6
SHORT_SECONDS = 4
COMPRESSOR_SECONDS = .12
# Fundamental, tone strength, airflow strength, pulse rate, pulse depth and optional sound texture.
JET_SECONDS = {name + suffix: duration for name, duration in
               [('vent', 1.02), ('steam_vent', 1.02), ('relief', 1.43)] for suffix in ('_1', '_2')}
PROFILES = {
    **dict.fromkeys(JET_SECONDS),
    'reactor_circulation': (70, .32, .36, 3, .10),
    'compressor': None,
    'agitator': (80, .31, .22, 2, .28),
    'hot_process': (60, .12, .58, 3, .18),
    'fluid_process': (130, .08, .32, 6, .55),
    'blower': (180, .22, .43, 4, .12),
    'flare_roar': (48, .06, .95, 1.1, .25),
    'boiler': (37, .04, .75, 3.5, .32, 'bubbles'),
    'shell_exchanger': (98, .10, .45, 2, .12, 'liquid'),
    'packed_tower': (275, .08, .54, 5.5, .37, 'air'),
    'reaction_tower': (320, .17, .57, 6, .29, 'fire'),
    'vertical_separator': (53, .06, .65, 2.5, .57, 'bubbles'),
    'separator_drum': (102, .06, .65, 3, .72, 'bubbles'),
    'distillation': (85, .06, .72, 2, .34, 'bubbles'),
    'electrolysis': (167, .14, .45, 8, .35, 'bubbles'),
    'gasifier': (43, .10, .68, 3, .43, 'fire'),
    'motor_generator': (120, .34, .22, 8, .14, 'electric'),
    'flywheel': (73, .29, .45, 4.5, .11, 'rotor'),
    'vacuum_pump': (215, .25, .35, 10, .31, 'rotor'),
    'gas_holder': (68, .14, .42, 1.5, .30, 'rotor'),
    'constructor': (182, .28, .27, 5.5, .57, 'piston'),
    'pressurised_gas': (430, .025, .72, 6, .14, 'air'),
    'high_pressure_gas': (770, .095, .85, 8.5, .09, 'air'),
}


class Info(ctypes.Structure):
    _fields_ = [('frames', ctypes.c_longlong), ('samplerate', ctypes.c_int),
                ('channels', ctypes.c_int), ('format', ctypes.c_int),
                ('sections', ctypes.c_int), ('seekable', ctypes.c_int)]


def pressure_jet(name):
    """Band-limited turbulent jet with a decaying nozzle resonance and a spring pop on relief."""
    rng = random.Random(name)
    kind = name[:-2]
    duration = JET_SECONDS[name]
    # Low cutoff, high cutoff, body mix, nozzle frequency and target RMS.
    low, high, body, nozzle, rms = {
        'vent': (960, 5900, .18, 2780, .077),
        'steam_vent': (310, 3950, .58, 1480, .088),
        'relief': (165, 4900, .82, 1070, .118),
    }[kind]
    nozzle *= rng.uniform(.92, 1.08)
    a, b, c = (1 - math.exp(-math.tau * f / RATE) for f in (low, high, 340))
    bass = mid = air = flutter = phase = 0.
    data = []
    for i in range(round(RATE * duration)):
        t = i / RATE
        noise = rng.uniform(-1, 1)
        air += b * (noise - air)
        mid += a * (air - mid)
        bass += c * (mid - bass)
        flutter += .005 * (rng.uniform(-1, 1) - flutter)
        phase += math.tau * nozzle * (1.06 - .16 * t / duration + .16 * flutter) / RATE
        jet = (air - mid + body * bass) * (1 + 1.8 * flutter)
        jet += .022 * math.sin(phase) * math.exp(-3 * t)
        # Equal-power shoulders for successive releases at 16 or 24 ticks.
        fade = math.sin(math.pi / 2 * min(1, t / .09, (duration - t) / .22))
        sample = jet * fade * (1.11 - .28 * t / duration)
        if kind == 'relief':
            for hz, gain in ((124, 1.5), (396, .65), (1115, .28)):
                sample += gain * math.sin(math.tau * hz * t) * min(1, t / .004) * math.exp(-38 * t)
        data.append(sample)
    scale = rms / math.sqrt(math.fsum(x*x for x in data) / len(data))
    return [x * scale for x in data]


def samples(name, profile):
    if name in JET_SECONDS:
        return pressure_jet(name)
    if name == 'compressor':
        return compressor_stroke()
    frequency, tone, air, pulse, depth, *texture = profile
    texture = texture[0] if texture else None
    rng = random.Random(name)
    count = RATE * (SHORT_SECONDS if texture else SECONDS)
    fade = round(RATE * .18)
    raw, slow, fast = [], 0., 0.
    for i in range(count + fade):
        t = i / RATE
        noise = rng.uniform(-1, 1)
        slow += .025 * (noise - slow)
        fast += .24 * (noise - fast)
        envelope = 1 - depth + depth * (.5 + .5 * math.sin(math.tau * pulse * t))
        rotor = (math.sin(math.tau * frequency * t)
                 + .32 * math.sin(math.tau * frequency * 2 * t)
                 + .12 * math.sin(math.tau * frequency * 3 * t))
        turbulence = slow * 2.1 + fast * .40
        if name == 'blower':
            turbulence += (noise - fast) * .22
        if name == 'fluid_process':
            turbulence *= 1 + .35 * math.sin(math.tau * 13 * t)
        if texture == 'air':
            turbulence = .45 * slow + .75 * fast + .64 * (noise - fast)
            rotor = math.sin(math.tau * frequency * t + .22 * math.sin(math.tau * 2.5 * t))
        elif texture == 'liquid':
            turbulence = 3.2 * slow + .42 * fast
            envelope *= .84 + .16 * math.sin(math.tau * 7.5 * t)
        elif texture == 'bubbles':
            bubble = max(0, math.sin(math.tau * 1.5 * pulse * t + .45 * math.sin(math.tau * 1.5 * t))) ** 6
            turbulence = 1.35 * slow + .55 * fast + bubble * (2.0 * slow + .24 * math.sin(math.tau * frequency * 2 * t))
        elif texture == 'piston':
            hit = (1 - (t * pulse % 1)) ** 22
            rotor = .50 * rotor + hit * (1.2 * math.sin(math.tau * frequency * t) + .55 * math.sin(math.tau * frequency * 5 * t))
            turbulence = .8 * slow + (.3 + hit) * fast
        elif texture == 'electric':
            rotor *= .82 + .18 * math.cos(math.tau * 60 * t)
            turbulence = .75 * fast + .85 * (noise - fast) * max(0, math.sin(math.tau * pulse * 2 * t)) ** 8
        elif texture == 'rotor':
            rotor += .32 * math.sin(math.tau * (frequency * 2 + 3) * t)
            turbulence = 1.45 * slow + .75 * fast
        elif texture == 'fire':
            turbulence = 2.8 * slow + .70 * fast + .45 * (noise - fast) * max(0, math.sin(math.tau * 8.5 * t)) ** 3
        raw.append(envelope * (tone * rotor + air * turbulence))
    result = raw[:count]
    for i in range(fade):
        weight = math.sin(i / fade * math.pi / 2) ** 2
        result[i] = weight * raw[i] + (1 - weight) * raw[count + i]
    mean = sum(result) / len(result)
    result = [value - mean for value in result]
    # Vorbis can add peaks to broadband hiss, so leave extra headroom on those loops.
    peak = max(abs(value) for value in result)
    ceiling = .44 if texture == 'air' else .58
    return [value * ceiling / peak for value in result]


def compressor_stroke():
    rng = random.Random('compressor pressure stroke')
    raw, window = [], []
    low, mid = 0., 0.
    for i in range(round(RATE * COMPRESSOR_SECONDS)):
        t = i / RATE
        noise = rng.uniform(-1, 1)
        low += .052 * (noise - low)
        mid += .28 * (noise - mid)
        phase = math.tau * (74 * t + 73 * (1 - math.exp(-36 * t)) / 36)
        pressure = (.80 * math.sin(phase) + .29 * math.sin(2 * phase)) * math.exp(-38 * t)
        crack = (.97 * (mid - low) + .36 * (noise - mid)) * math.exp(-95 * t)
        casing = (.44 * low + .13 * math.sin(math.tau * 357 * t)) * math.exp(-48 * t)
        valve_time = t - .017
        valve = 0.
        if valve_time >= 0:
            metal = math.sin(math.tau * 740 * valve_time) + .43 * math.sin(math.tau * 1213 * valve_time)
            valve = .15 * metal * math.exp(-148 * valve_time)
        attack_release = min(1, t / .0018, (COMPRESSOR_SECONDS - t) / .022)
        raw.append(attack_release * (pressure + crack + casing + valve))
        window.append(attack_release)
    dc = math.fsum(raw) / math.fsum(window)
    result = [value - dc * gain for value, gain in zip(raw, window)]
    peak = max(map(abs, result))
    return [value * .68 / peak for value in result]


def main():
    lib = ctypes.CDLL(ctypes.util.find_library('sndfile') or 'libsndfile.so.1')
    lib.sf_open.argtypes = [ctypes.c_char_p, ctypes.c_int, ctypes.POINTER(Info)]
    lib.sf_open.restype = ctypes.c_void_p
    lib.sf_writef_float.argtypes = [ctypes.c_void_p, ctypes.POINTER(ctypes.c_float), ctypes.c_longlong]
    lib.sf_writef_float.restype = ctypes.c_longlong
    lib.sf_close.argtypes = [ctypes.c_void_p]
    OUT.mkdir(parents=True, exist_ok=True)
    for name, profile in PROFILES.items():
        if len(sys.argv)>1 and name not in sys.argv[1:]: continue
        data = samples(name, profile)
        info = Info(len(data), RATE, 1, 0x200060, 0, 0)  # OGG | VORBIS
        handle = lib.sf_open(str(OUT / (name + '.ogg')).encode(), 0x20, ctypes.byref(info))
        if not handle:
            raise RuntimeError('Could not encode Vorbis: ' + name)
        try:
            buffer = (ctypes.c_float * len(data))(*data)
            assert lib.sf_writef_float(handle, buffer, len(data)) == len(data), name
        finally:
            assert lib.sf_close(handle) == 0, name
        rms = math.sqrt(sum(value * value for value in data) / len(data))
        print(f'{name}: mono {RATE} Hz, {len(data) / RATE:g}s, peak={max(map(abs, data)):.3f}, RMS={rms:.3f}')


if __name__ == '__main__':
    main()
