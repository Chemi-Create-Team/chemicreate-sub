#!/usr/bin/env python3
"""Build the Ponder structures of the air front end: the direct contact cooler stack on a 7x7 plate."""
from generate_petrochemical_ponder import Structure, NS

cooler = Structure(7, 6)
for y, section in enumerate(('bottom', 'inlet', 'middle', 'top'), 1):
    cooler.block(3, y, 3, NS + 'direct_contact_cooler', facing='north', section=section)
cooler.save('direct_contact_cooler')
