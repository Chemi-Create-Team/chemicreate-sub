"""Filter-press casing and instrument hardware for the electrolyser blocks, drawn as 16px pixel art in Create's style: the
planks of Create's andesite casing framed by its rim."""
import io
import json
import math
import zipfile
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

MOD = 'create_kombinat'
SIDES = ('down', 'up', 'north', 'south', 'west', 'east')
QUADRANTS = {'steel': (0, 0), 'brass': (8, 0), 'black': (0, 8), 'iron': (8, 8)}
TILES = ('casing', 'top', 'plate', 'inner', 'panel')
# Connected sheets hold one 16px tile per combination of joined edges; a tile index is the sum of these bits.
UP, DOWN, LEFT, RIGHT = 1, 2, 4, 8
GRID = {'casing': 4, 'top': 4}
MONO = '/usr/share/fonts/truetype/dejavu/DejaVuSansMono.ttf'
DETAIL = 4

STEEL = {'rim': '#5C6366', 'rim_dark': '#3E4447', 'bevel': '#B4BBBE', 'bevel_low': '#A3AAAD', 'recess': '#747B7E',
         'body': '#8C9396', 'body_low': '#838A8D', 'body_high': '#989FA2', 'shine': '#CDD3D5'}
PANEL = {'rim': '#2E3235', 'rim_dark': '#1A1D1F', 'bevel': '#5A6165', 'bevel_low': '#474D50', 'recess': '#2F3437',
         'body': '#3A3F42', 'body_low': '#353A3D', 'body_high': '#40464A', 'shine': '#6C7377'}
BRASS = ('#C9A45C', '#DDBE7A', '#9C7A3E')
IRON = ('#5C6366', '#6B7275', '#4B5154')
BLACK = ('#26292B', '#303436', '#1B1E20')
PORCELAIN = ('#CBC7B3', '#C0BCA8')
HOLE = '#1B1E20'
INK = '#2B2D2C'
FACE = '#D9DCD8'
FACE_SHADE = '#B9BDB9'
LEGEND = INK
WARN = '#A6514A'
SCREEN = '#0E1011'
START = ('#4E8A5A', '#6FA57A', '#356642')
STOP = ('#A6514A', '#C4736B', '#7C3A35')
GLYPHS = {'0': '111101101101111', '1': '010110010010111', '2': '111001111100111', '3': '111001111001111',
          '5': '111100111001111', '7': '111001001001001', 'S': '111100111001111', 'T': '111010010010010',
          'A': '111101111101101', 'R': '110101110101101', 'O': '111101101101111', 'P': '111101111100100',
          'L': '100100100100111', 'D': '110101101101110', 'V': '101101101101010', '+': '000010111010000',
          '-': '000000111000000'}


def fill(image, x0, y0, x1, y1, colour):
    ImageDraw.Draw(image).rectangle((x0, y0, x1, y1), fill=colour)


def sheet(tiles, grid):
    image = Image.new('RGB', (grid * 16, grid * 16))
    for index, tile in enumerate(tiles):image.paste(tile, (index % grid * 16, index // grid * 16))
    return image


def create_texture(name, mode='RGB'):
    """A texture from the Create jar Gradle resolved for this project."""
    path = f'assets/create/textures/block/{name}.png'
    for pattern in ('maven.modrinth/create/*/*/*.jar', 'com.simibubi.create/create-1.21.1/*/*/*.jar'):
        for jar in sorted(Path.home().glob('.gradle/caches/modules-2/files-2.1/' + pattern)):
            with zipfile.ZipFile(jar) as source:
                if path in source.namelist(): return Image.open(io.BytesIO(source.read(path))).convert(mode)
    raise SystemExit('Create jar not found; run a Gradle build first')


def andesite_frame(image, joined):
    """Lays the two-pixel rim of Create's andesite casing along every edge that is not joined, rim pixels where it continues."""
    rim = create_texture('andesite_casing')
    for y in range(16):
        for x in range(16):
            sx, sy = x, y
            if joined & LEFT and x < 2: sx = x + 4
            if joined & RIGHT and x > 13: sx = x - 4
            if joined & UP and y < 2: sy = y + 4
            if joined & DOWN and y > 13: sy = y - 4
            if sx < 2 and not joined & LEFT or sx > 13 and not joined & RIGHT or sy < 2 and not joined & UP or sy > 13 and not joined & DOWN:
                image.putpixel((x, y), rim.getpixel((sx, sy)))
    return image


def silver_field(assets):
    """The grooved middle of the stirred tank's silver plate, repeating in both directions."""
    shell = Image.open(assets / 'textures/block/reactor/silver/shell.png').convert('RGB')
    image = Image.new('RGB', (16, 16))
    for y in range(16):
        for x in range(16): image.putpixel((x, y), shell.getpixel((4 + x % 8, 7 + y % 2)))
    return image


def andesite_field():
    """The plank middle of Create's andesite casing, repeating in both directions so joined faces run on."""
    casing = create_texture('andesite_casing')
    image = Image.new('RGB', (16, 16))
    for y in range(16):
        for x in range(16): image.putpixel((x, y), casing.getpixel((4 + x % 8, 4 + y % 8)))
    return image


def casing_texture(assets, joined):
    image = andesite_frame(andesite_field(), joined)
    for x, y, edges in ((3, 3, UP | LEFT), (12, 3, UP | RIGHT), (3, 12, DOWN | LEFT), (12, 12, DOWN | RIGHT)):
        if not joined & edges: fill(image, x, y, x, y, STEEL['rim_dark'])
    return image


def top_texture(assets, joined):
    """The rim along the open top: the same casing, its planks across instead of along."""
    return andesite_frame(andesite_field().transpose(Image.Transpose.ROTATE_90), joined)


def plate_texture():
    image = Image.new('RGB', (16, 16), STEEL['body'])
    fill(image, 3, 1, 12, 14, STEEL['rim']);fill(image, 3, 1, 11, 13, STEEL['bevel'])
    fill(image, 4, 2, 11, 13, STEEL['body'])
    for y in range(3, 13, 3):
        fill(image, 5, y, 10, y, STEEL['recess']);fill(image, 5, y + 1, 10, y + 1, STEEL['body_high'])
    return image


def swatch(colours):
    base, high, low = colours
    image = Image.new('RGB', (16, 16), base)
    for x, y in ((5, 2), (11, 5), (2, 8), (8, 11), (13, 13)):
        fill(image, x, y, x + 1, y, low);fill(image, x, y + 1, x + 1, y + 1, high)
    return image


def materials_texture():
    image = Image.new('RGB', (32, 32))
    for name, colours in (('steel', (STEEL['body'], STEEL['body_high'], STEEL['body_low'])), ('brass', BRASS), ('black', BLACK), ('iron', IRON)):
        u, v = QUADRANTS[name];image.paste(swatch(colours), (u * 2, v * 2))
    return image


def porcelain_texture():
    image = Image.new('RGB', (16, 16), PORCELAIN[0])
    for x, y in ((6, 4), (11, 9), (3, 12)):fill(image, x, y, x + 1, y + 1, PORCELAIN[1])
    return image


def text(image, value, x, y, colour):
    for glyph in value:
        for n, bit in enumerate(GLYPHS[glyph]):
            if bit == '1':fill(image, x + n % 3, y + n // 3, x + n % 3, y + n // 3, colour)
        x += 4


def centred(image, value, x, y, colour):
    text(image, value, x - (len(value) * 4 - 1) // 2, y, colour)


def ticks(image, cx, cy, angle, inner, outer, colour):
    a = math.radians(angle)
    for n in range(round((outer - inner) * 2) + 1):
        r = inner + n / 2
        x, y = math.floor(cx + math.sin(a) * r), math.floor(cy - math.cos(a) * r)
        fill(image, x, y, x, y, colour)


def panel_textures(directory):
    panel = create_texture('andesite_block').resize((16 * DETAIL, 16 * DETAIL), Image.Resampling.NEAREST)
    for x0, unit, maximum in ((4, 'V', '500'), (32, 'A', '320')):
        fill(panel, x0, 4, x0 + 27, 31, PANEL['rim_dark']);fill(panel, x0, 4, x0 + 26, 30, PANEL['bevel_low'])
        fill(panel, x0 + 1, 5, x0 + 26, 30, BLACK[2])
        fill(panel, x0 + 1, 5, x0 + 26, 23, FACE_SHADE);fill(panel, x0 + 2, 6, x0 + 26, 23, FACE)
        for n in range(6):
            ticks(panel, x0 + 14, 21.6, -50 + 20 * n, 10.5 if n % 5 == 0 else 11.5, 12.5, INK)
        for n in range(17):
            ticks(panel, x0 + 14, 21.6, 30 + 1.25 * n, 14, 14.5, WARN)
        centred(panel, unit, x0 + 14, 13, INK)
        text(panel, '0', x0 + 3, 18, INK);text(panel, maximum, x0 + 15, 18, INK)
        fill(panel, x0 + 3, 25, x0 + 24, 30, PANEL['rim']);fill(panel, x0 + 4, 26, x0 + 24, 30, SCREEN)
    for x, title, colours in ((16, 'START', START), (48, 'STOP', STOP)):
        centred(panel, title, x, 35, LEGEND)
        fill(panel, x - 8, 42, x + 7, 57, PANEL['rim_dark']);fill(panel, x - 7, 43, x + 6, 56, colours[2])
        fill(panel, x - 7, 43, x + 5, 55, colours[1]);fill(panel, x - 6, 44, x + 5, 55, colours[0])
        fill(panel, x - 4, 46, x + 3, 53, BLACK[2])
    panel.save(directory / 'panel_2.png', optimize=True)

    panel = create_texture('andesite_block').resize((16 * DETAIL, 16 * DETAIL), Image.Resampling.NEAREST)
    for y in range(24, 49):
        for x in range(20, 45):
            distance = math.hypot(x + .5 - 32, y + .5 - 36)
            if distance <= 11.5:fill(panel, x, y, x, y, PANEL['shine'] if distance > 10.3 else BLACK[2])
    for n in range(21):
        ticks(panel, 32, 36, -135 + 13.5 * n, 12.5 if n % 5 == 0 else 14.5, 14.5, LEGEND)
    text(panel, '0', 15, 47, LEGEND);text(panel, '100', 46, 47, LEGEND)
    centred(panel, 'LOAD', 32, 13, LEGEND)
    centred(panel, '-', 10, 34, LEGEND);centred(panel, '+', 54, 34, LEGEND)
    fill(panel, 18, 52, 45, 60, PANEL['rim']);fill(panel, 19, 53, 45, 60, SCREEN)
    panel.save(directory / 'panel_3.png', optimize=True)

    chars = '0123456789.%VA'
    im = Image.new('RGBA', (1024,128));d = ImageDraw.Draw(im);font = ImageFont.truetype(MONO,88)
    for i,char in enumerate(chars):d.text((i*64+32,65),char,anchor='mm',font=font,fill=(236,225,190,255))
    im.save(directory/'readout.png', optimize=True)
    glass = Image.new('RGBA', (16, 16))
    for step in range(8):
        x, y = step * 2, step * 2
        fill(glass, x, y, x + 5, y + 1, (219, 231, 228, 40));fill(glass, x + 2, y, x + 3, y + 1, (255, 255, 243, 77))
    glass.save(directory/'glass_reflection.png', optimize=True)


def generate(assets, write):
    directory = assets / 'textures/block/electrolysis_cell'
    directory.mkdir(parents=True, exist_ok=True)
    for name, image in (('casing', sheet([casing_texture(assets, joined) for joined in range(16)], 4)), ('top', sheet([top_texture(assets, joined) for joined in range(16)], 4)),
                        ('plate', plate_texture()), ('materials', materials_texture()), ('porcelain', porcelain_texture())):
        image.save(directory / (name + '.png'), optimize=True)
    panel_textures(directory)
    for stale in ('glass', 'steel', 'sheet', 'copper', 'ceramic', 'gasket', 'panel_base', 'fittings'):
        (directory/(stale+'.png')).unlink(missing_ok=True)
    path = f'{MOD}:block/electrolysis_cell/'
    textures = {'surface': path + 'materials', 'porcelain': path + 'porcelain', 'casing': path + 'casing', 'top': path + 'top',
                'plate': path + 'plate',
                'inner': 'create:block/industrial_iron_block', 'particle': path + 'casing'}

    def face(side, a, b, material):
        if isinstance(material, dict): return material
        x,y,z = a;X,Y,Z = b
        material,index = material if isinstance(material, tuple) else (material, 0)
        if material in TILES:
            uv = {'north': [16-X,16-Y,16-x,16-y], 'south': [x,16-Y,X,16-y], 'west': [z,16-Y,Z,16-y], 'east': [16-Z,16-Y,16-z,16-y],
                  'up': [x,z,X,Z], 'down': [x,16-Z,X,16-z]}[side]
            grid = GRID.get(material, 1);origin = (index % grid * 16, index // grid * 16)
            return {'texture': '#'+material, 'uv': [(origin[n % 2] + max(0, min(16, value))) / grid for n, value in enumerate(uv)]}
        w,h = {'up': (X-x, Z-z), 'down': (X-x, Z-z), 'north': (X-x, Y-y), 'south': (X-x, Y-y), 'west': (Z-z, Y-y), 'east': (Z-z, Y-y)}[side]
        if material == 'porcelain': return {'texture': '#porcelain', 'uv': [0,0,min(16,w),min(16,h)]}
        u,v = QUADRANTS[material]
        return {'texture': '#surface', 'uv': [u,v,u+min(8,w/2),v+min(8,h/2)]}

    def cube(e, a, b, material='steel', only=SIDES, **faces):
        e.append({'from': a, 'to': b, 'faces': {side: face(side, a, b, faces.get(side, material)) for side in only}})

    def front_box(e, x0,y0,x1,y1, depth, material='black', front=None):
        cube(e, [16-x1,y0,-depth], [16-x0,y1,0], material, ('down','up','north','west','east'), north=front or material)

    def disc(e, radius, z0,z1, material):
        inset = radius * .4
        cube(e,[-radius+inset,-radius,z0],[radius-inset,radius,z1],material)
        for x0,x1 in ((-radius,-radius+inset),(radius-inset,radius)):cube(e,[x0,-radius+inset,z0],[x1,radius-inset,z1],material)

    def model(name,e,**extra):
        write(assets / f'models/block/electrolysis_cell/{name}.json', {'parent':'minecraft:block/block','textures':textures,
              'render_type':'minecraft:cutout','elements':e,**extra})

    outward=('down','up','north','west','east')
    variants = {}
    for axis, before, after, rotation in [('x', 'west', 'east', 0), ('z', 'north', 'south', 90)]:
        for start, end, part in [('false', 'false', 'single'), ('false', 'true', 'start'),
                                 ('true', 'true', 'middle'), ('true', 'false', 'end')]:
            variants[f'axis={axis},{before}={start},{after}={end}'] = {
                'model': f'{MOD}:block/stainless_basin/{part}', 'y': rotation}
    write(assets/'blockstates/electrolysis_cell.json', {'variants': variants})
    write(assets/'models/item/electrolysis_cell.json', {'parent': f'{MOD}:block/stainless_basin/single'})
    # Up to sixteen plates a head, one pixel apart, anodes and cathodes alternating with their lugs on opposite sides.
    for count in range(1,17):
        e=[]
        for i in range(count):
            z=.25+i;cube(e,[3,1,z],[13,15,z+.5],'plate');cube(e,[3 if i%2 else 11,15,z],[5 if i%2 else 13,16,z+.5],'brass')
        for x in (2,13):cube(e,[x,1,0],[x+1,3,16],'brass')
        model('plates_'+str(count),e)
    for stale in ('hatch','hatch_north','hatch_south','hatch_both'):(assets/f'models/block/electrolysis_cell/{stale}.json').unlink(missing_ok=True)
    raw=lambda texture,uv=None:{'texture':'#'+texture,**({'uv':uv} if uv else {})}
    textures['lid'] = f'{MOD}:block/stainless_basin/rim'
    lid = {'from':[0,0,0], 'to':[16,2,16], 'faces':{side:raw('lid') for side in SIDES}}
    model('head', [lid])
    textures.pop('lid')

    # Use the exact posts of the lead-acid battery, with their original atlas UVs.
    from generate_battery_assets import terminal_model
    battery = terminal_model()
    posts = battery['elements'][-2:]
    for post in posts:
        for key in ('from', 'to'):
            post[key][1] -= 9
        post['rotation']['origin'][1] -= 9
    textures['0'] = battery['textures']['0']
    model('head_terminal', posts)
    textures['lid'] = f'{MOD}:block/stainless_basin/rim'
    model('head_item', [lid, *posts])
    textures.pop('lid')
    textures.pop('0')
    (assets/'models/block/electrolysis_cell/crosshead.json').unlink(missing_ok=True)
    write(assets/'blockstates/electrolysis_electrode_head.json',{'variants':{f'axis={axis}':
        {'model':f'{MOD}:block/electrolysis_cell/head',**({'y':90} if axis=='x' else {})} for axis in ('x','z')}})
    e=[];cube(e,[0,0,0],[1,1,1],'porcelain');model('bubble',e)
    e=[];cube(e,[-.125,0,-.04],[.125,4,.04],'black');cube(e,[-.2,-.85,-.055],[.2,0,.055],'black')
    cube(e,[-.3,-.3,-.09],[.3,.3,.09],'steel');model('needle',e)
    textures['panel']=path+'panel_2'
    e=[]
    for x0,y0,x1,y1 in ((1,8,8,15),(8,8,15,15)):
        front_box(e,x0,y0,x1,y1,.7,'black',{'texture':'#panel','uv':[x0,16-y1,x1,16-y0]})
    model('meters',e)
    write(assets/'models/item/electrolysis_electrode_head.json',{'parent':f'{MOD}:block/electrolysis_cell/head_item'})
