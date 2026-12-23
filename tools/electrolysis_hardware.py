"""Filter-press casing and electrode hardware for the electrolyser blocks, drawn as 16px pixel art in Create's style: the
planks of Create's andesite casing framed by its rim."""
import io
import os
import zipfile
from pathlib import Path
from PIL import Image, ImageDraw

MOD = 'create_kombinat'
SIDES = ('down', 'up', 'north', 'south', 'west', 'east')
QUADRANTS = {'steel': (0, 0), 'brass': (8, 0), 'black': (0, 8), 'iron': (8, 8)}
TILES = ('casing', 'top', 'plate', 'inner')
# Connected sheets hold one 16px tile per combination of joined edges; a tile index is the sum of these bits.
UP, DOWN, LEFT, RIGHT = 1, 2, 4, 8
GRID = {'casing': 4, 'top': 4}

STEEL = {'rim': '#5C6366', 'rim_dark': '#3E4447', 'bevel': '#B4BBBE', 'bevel_low': '#A3AAAD', 'recess': '#747B7E',
         'body': '#8C9396', 'body_low': '#838A8D', 'body_high': '#989FA2', 'shine': '#CDD3D5'}
BRASS = ('#C9A45C', '#DDBE7A', '#9C7A3E')
IRON = ('#5C6366', '#6B7275', '#4B5154')
BLACK = ('#26292B', '#303436', '#1B1E20')
PORCELAIN = ('#CBC7B3', '#C0BCA8')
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
        for jar in sorted(Path(os.environ.get('GRADLE_USER_HOME', Path.home() / '.gradle')).glob('caches/modules-2/files-2.1/' + pattern)):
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


def generate(assets, write):
    directory = assets / 'textures/block/electrolysis_cell'
    directory.mkdir(parents=True, exist_ok=True)
    for name, image in (('casing', sheet([casing_texture(assets, joined) for joined in range(16)], 4)), ('top', sheet([top_texture(assets, joined) for joined in range(16)], 4)),
                        ('plate', plate_texture()), ('materials', materials_texture()), ('porcelain', porcelain_texture())):
        image.save(directory / (name + '.png'), optimize=True)
    for stale in ("panel_0", "panel_1", "panel_2", "panel_3", "readout", "glass_reflection"):
        (directory / (stale + ".png")).unlink(missing_ok=True)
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
    # Open stainless frame with a recessed, riveted drive band.
    basin = assets / 'textures/block/stainless_basin'
    # Keep the shading of Create's basin, continuing bare metal across the centre badge.
    source = create_texture('basin').crop((0,0,16,16))
    for y in range(1,7):
        for x in range(5,11):
            source.putpixel((x,y),source.getpixel((x-4 if x<8 else x+4,y)))
    levels = sorted({sum(c)//3 for c in source.getdata()})
    palette = [(56,59,62),(72,76,80),(87,92,96),(102,108,112),(116,122,126),
               (126,132,136),(134,140,144),(142,148,152),(149,155,159),
               (158,164,168),(177,183,186),(202,208,210)]
    metal = lambda n: palette[n]
    wall = Image.new('RGB',(16,16))
    for y in range(16):
        for x in range(16):
            tone = levels.index(sum(source.getpixel((x,y)))//3)
            if y in (0,1,2,11,12,13,14,15):
                tone = {0:10,1:7,2:3,11:4,12:3,13:7,14:1,15:5}[y]
            elif 0 < x < 15:
                tone = max(6,min(9,tone))
            wall.putpixel((x,y),metal(tone))
    lip = Image.new('RGB',(16,16),metal(6))
    ImageDraw.Draw(lip).rectangle((0,0,15,15),outline=metal(10))
    lip.save(basin/'rim.png')
    wall.save(basin/'foot.png')
    for part in ('single','start','middle','end'):
        panel = wall.copy()
        for x in range(16):
            if x<3 and part in ('middle','end') or x>=13 and part in ('middle','start'):
                for y in range(12): panel.putpixel((x,y),wall.getpixel((6+x%4,y)))
        panel.save(basin/(part+'.png'))
    lid = Image.new('RGB',(16,16),metal(7))
    draw = ImageDraw.Draw(lid)
    draw.rectangle((0,0,15,15),outline=metal(10))
    draw.line([(0,15),(15,15),(15,0)],fill=metal(5))
    for i in range(2,14):
        draw.line((i,2,i,13),fill=metal(8 if i in (3,4,9,10,11) else 7))
    for x in (2,10):
        draw.rectangle((x-1,5,x+4,10),fill=metal(2))
        draw.line([(x-1,10),(x+4,10),(x+4,5)],fill=metal(5))
        draw.line((x,11,x+3,11),fill=metal(10))
    lid.save(directory/'head_lid.png')
    band = Image.new('RGB',(16,16),metal(3))
    for y,tone in enumerate((10,7,6,6,5,2)):
        for x in range(16):
            band.putpixel((x,y),metal(tone + int(y in (2,3) and x in (3,4,9,10,11))))
    for x in (0,15):
        for y in range(1,5): band.putpixel((x,y),metal(4))
    for x in (2,13):
        band.putpixel((x,2),metal(10))
        band.putpixel((x,3),metal(3))
    # Atlas below the fascia: upright, contact cap, contact edge and crosshead.
    for y,pair in enumerate([(3,2),(9,6)]+[(8,5)]*6+[(9,6),(4,3)],6):
        for x,tone in enumerate(pair): band.putpixel((x,y),metal(tone))
    for y,row in enumerate(((11,10,10,9),(10,5,5,8),(10,5,6,8),(9,8,8,7),
                            (8,7,7,6),(5,4,4,3)),6):
        for x,tone in enumerate(row,2): band.putpixel((x,y),metal(tone))
    fill(band,2,13,15,13,metal(7))
    fill(band,2,14,15,14,metal(4))
    band.save(directory/'head_band.png')
    def box(a,b,side,top,bottom=None):
        w,h,d = [end-start for start,end in zip(a,b)]
        def face(tile,width,height):
            name,u,v = tile
            return {'texture':'#'+name,'uv':[u,v,u+width,v+height]}
        faces = {key:face(side,w if key in ('north','south') else d,h) for key in SIDES[2:]}
        if top: faces['up'] = face(top,w,d)
        faces['down'] = face(bottom or top,w,d)
        return {'from':a,'to':b,'faces':faces}
    textures.update({'band':path+'head_band','rim':path+'head_lid',
                     'base':f'{MOD}:block/stainless_basin/floor'})
    model('crosshead',[box([2,8,1],[14,10,15],('band',2,13),('base',2,1))])
    e=[box([0,10,0],[16,16,16],('band',0,0),('rim',0,0),('base',0,0))]
    for x in (0,14):
        for z in (0,14):
            e.append(box([x,0,z],[x+2,10,z+2],('band',0,6),None,('base',x,z)))
    from generate_battery_assets import terminal_model
    battery = terminal_model()
    for post in battery['elements'][-2:]:
        for key in ('from', 'to'):
            post[key][1] += 5
        post['rotation']['origin'][1] += 5
        post['faces'] = box(post['from'],post['to'],('band',2,10),('band',2,6))['faces']
        e.append(post)
    model('head',e)
    for key in ('band','rim','base'):textures.pop(key)
    (assets/'models/block/electrolysis_cell/head_terminal.json').unlink(missing_ok=True)
    write(assets/'blockstates/electrolysis_electrode_head.json',{'variants':{f'axis={axis}':
        {'model':f'{MOD}:block/electrolysis_cell/head',**({'y':90} if axis=='x' else {})} for axis in ('x','z')}})
    e=[];cube(e,[0,0,0],[1,1,1],'porcelain');model('bubble',e)
    for stale in ('meters', 'needle'):
        (assets/f'models/block/electrolysis_cell/{stale}.json').unlink(missing_ok=True)
    write(assets/'models/item/electrolysis_electrode_head.json',{'parent':f'{MOD}:block/electrolysis_cell/head'})
