#!/usr/bin/env python3
"""Additional uses for argon, fluorite and industrial glass. Run from the repository root."""
import sys

sys.path.insert(0, 'tools')
from generate_reactor_assets import D, NS, write


def fluid(name, amount):
    return {'type': 'neoforge:single', 'amount': amount, 'fluid': NS + name}


def tagged(name, count):
    return [{'tag': name} for _ in range(count)]


def mixing():
    # AOD refining needs argon, which Create's open basins refuse, and ten metal inputs, more than a stirred reactor recipe takes;
    # it belongs to the converter (docs/specs/oxygen-converter.md).
    for old in ('mixing', 'pressure_reaction'): (D / f'recipe/{old}/stainless_steel_ingot_aod.json').unlink(missing_ok=True)
    from generate_carbon_steel import recipes as carbon_steel_recipes
    carbon_steel_recipes()


if __name__ == '__main__':
    mixing()
    print('Generated fluorite-flux and industrial-glass recipes')
