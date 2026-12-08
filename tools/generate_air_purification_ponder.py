#!/usr/bin/env python3
"""Build the Ponder structures of the air front end: the direct contact cooler stack and the molecular sieve adsorber (facing north) on a 7x7 plate."""
from generate_petrochemical_ponder import Structure, NS

cooler = Structure(7, 6)
for y, section in enumerate(('bottom', 'inlet', 'middle', 'top'), 1):
    cooler.block(3, y, 3, NS + 'direct_contact_cooler', facing='north', section=section)
cooler.save('direct_contact_cooler')

adsorber = Structure(7, 6)
adsorber.block(3, 3, 3, NS + 'molecular_sieve_adsorber', facing='north')
for right in (-1, 0, 1):
    for up in (-1, 0, 1):
        if (right, up) != (0, 0):
            # facing north the machine's right (seen from the front) is west
            adsorber.block(3 - right, 3 + up, 3, NS + 'molecular_sieve_adsorber_part', facing='north', x=str(right + 1), y=str(up + 1))
adsorber.block(3, 1, 3, 'create:blaze_burner', facing='north', blaze='smouldering')
for x in (2, 4):
    adsorber.block(x, 1, 3, 'create:andesite_casing')
adsorber.save('molecular_sieve_adsorber')

pfhx = Structure(7, 6)
for y, section in enumerate(('bottom', 'middle', 'middle', 'top'), 1):
    pfhx.block(3, y, 3, NS + 'plate_fin_heat_exchanger', facing='north', section=section)
pfhx.save('plate_fin_heat_exchanger')
