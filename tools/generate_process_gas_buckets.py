#!/usr/bin/env python3
"""Containers for process gases, using the established vanilla bucket silhouette."""
import hashlib
import json
import re
from generate_world_liquids import ASSETS, ROOT, fluid_entries, bucket_image


def gas_entries():
    source = (ROOT / 'src/main/java/net/createplant/registry/CEGasBuckets.java').read_text()
    existing = set(re.findall(r'case "([a-z_]+)"', source))
    return [entry for entry in fluid_entries() if entry['gas'] and entry['name'] not in existing]


# Gases that are coloured in reality take their real colour; the rest a pale tint of the fluid colour. All use the vanilla bucket silhouette.
COLOURED_GASES = {'chlorine': (170, 196, 38), 'fluorine': (214, 208, 98), 'nitrogen_dioxide': (153, 89, 49)}
# Buckets registered in CEItems rather than by this script, drawn here so they share the vanilla silhouette.
LISTED_GASES = ('air_gas', 'ammonia_gas', 'ethylene', 'hydrogen_gas', 'nitric_oxide', 'nitrogen_gas', 'oxygen_gas', 'propylene')


def tinted(entry):
    signature = hashlib.sha256(entry['name'].encode()).digest()
    channels = [max(0, min(255, ((entry['color'] >> shift) & 255) + signature[i] % 25 - 12))
        for i, shift in enumerate((16, 8, 0))]
    return 0xff000000 | channels[0] << 16 | channels[1] << 8 | channels[2]


def coloured_gas_buckets():
    for name, (r, g, b) in COLOURED_GASES.items():
        bucket_image(name + '_bucket', 0xff000000 | r << 16 | g << 8 | b)


def listed_gas_buckets():
    entries = {entry['name']: entry for entry in fluid_entries()}
    for name in LISTED_GASES:
        bucket_image(name + '_bucket', tinted(entries[name]))


def generate():
    gases = gas_entries()
    for entry in gases:
        bucket_image(entry['name'] + '_bucket', tinted(entry))
    coloured_gas_buckets()
    listed_gas_buckets()
    for locale in ('en_us', 'ja_jp', 'zh_cn'):
        path = ASSETS / 'lang' / (locale + '.json')
        strings = json.loads(path.read_text())
        for entry in gases:
            name = entry['name'];fluid = strings['fluid.create_refinery_n_reactors.' + name]
            strings['item.create_refinery_n_reactors.' + name + '_bucket'] = ('Bucket of ' + fluid if locale == 'en_us'
                else fluid + '入りバケツ' if locale == 'ja_jp' else fluid + '桶')
        path.write_text(json.dumps(strings, ensure_ascii=False, indent=2) + '\n')
    print(f'Generated {len(gases)} process-gas buckets')


if __name__ == '__main__':
    generate()
