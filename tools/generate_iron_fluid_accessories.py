"""Palette lookup for Create's installed sprites. No model or sprite copies."""
from pathlib import Path
from PIL import Image

root = Path(__file__).resolve().parents[1]/'src/main/resources/assets/create_kombinat/textures'
tank = Image.open(root/'block/tank/iron_tank.png').convert('RGB')
copper = ['3d161e','55202b','5b2924','652935','793b2b','904931','9a5038',
          'a75a40','b26247','c26b4c','c87456','d67b5b','dd8360','e3826c']
tones = [92,94,97,115,118,125,149,157,173,189,193,207,210,226]
greys = {r for _, (r,g,b) in tank.getcolors(256) if r == g == b}
iron = [(min(greys, key=lambda v: (abs(v-tone),v)),)*3 for tone in tones]
for name, colours in [('copper', [tuple(bytes.fromhex(c)) for c in copper]), ('iron', iron)]:
    image = Image.new('RGB', (len(colours), 1))
    image.putdata(colours)
    path = root/'palettes'/f'handling_{name}.png'
    path.parent.mkdir(exist_ok=True)
    image.save(path)
