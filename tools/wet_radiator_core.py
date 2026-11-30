"""Static fill, process coils, spray deck and drift eliminator of one 48 px wet-tower bay."""
import math

from PIL import Image, ImageDraw


PITCH = 1.2
PASSES = 21
THICKNESS = PITCH * 5 / 8
ZLO, ZHI = -11.3, 27.3
HEADER_Z = (-13.15, 29.15)


def core_textures(directory):
    # The crown sprite masks 12 parallel bent strips; its pattern repeats
    # every UV unit. At the sides a single silhouette closes all 21 turns.
    crown = Image.new('RGBA', (128, 128))
    p = crown.load()
    for y in range(128):
        for x in range(128):
            band = x % 8
            if band in (3, 4):
                color = (181,110,71) if band == 3 else (148,79,49)
                n = (x//5*7 + y//4*11) % 9 - 4
                p[x,y] = tuple(v+n for v in color) + (255,)
    crown.save(directory / 'coil_crowns.png')
    side = Image.new('RGBA', (256, 256))
    p = side.load()
    radius = PITCH / 2
    for py in range(256):
        y = THICKNESS / 2 + (PASSES-1)*PITCH - (py+.5)/256 * ((PASSES-1)*PITCH + THICKNESS)
        row = round(y/PITCH)
        for px in range(256):
            z = HEADER_Z[0] + (px+.5)/256 * (HEADER_Z[1]-HEADER_Z[0])
            near, far = z < ZLO, z > ZHI
            normal = y-row*PITCH
            if (near and row != 0) or (far and row != PASSES-1):
                # Closest semi-octagonal turn on this end of the hairpin.
                first = (1.5 if near else .5)*PITCH
                center = first + 2*PITCH*round((y-first)/(2*PITCH))
                if not 0 < center < (PASSES-1)*PITCH:
                    continue
                reach = ZLO-z if near else z-ZHI
                dy = abs(y-center)
                normal = max(reach,dy,(reach+dy)/math.sqrt(2))-radius
            if abs(normal) <= THICKNESS/2:
                index = min(4, int((.5-normal/THICKNESS)*5))
                color = ((190,120,78),(168,94,57),(144,77,47),(116,64,45),(91,52,39))[index]
                n = (px//5*7 + py//4*11) % 9 - 4
                p[px,py] = tuple(v+n for v in color) + (255,)
    side.save(directory / 'coil_walls.png')

    # Dark packing is opaque deep within each cassette. Offset hexagonal cells
    # and facets on their lips describe the corrugated sheets at sprite scale.
    fill = Image.new('RGB', (32, 32), (26, 32, 34))
    draw = ImageDraw.Draw(fill)
    for row in range(-1, 9):
        for col in range(-1, 6):
            x = 8*col + 4*(row%2)
            y = 4*row
            draw.line([(x+1,y+2),(x+2,y),(x+5,y),(x+6,y+2)], fill=(77,86,87))
            draw.line([(x+1,y+2),(x+2,y+3),(x+5,y+3),(x+6,y+2)], fill=(48,56,59))
            draw.point((x+2,y+1), fill=(41,47,50))
    fill.save(directory / 'wet_honeycomb.png')

    drift = Image.new('RGB', (16,16))
    p = drift.load()
    for y in range(16):
        for x in range(16):
            shade = (42, 65, 76, 49)[(x + min(y % 8, 7 - y % 8)) % 4]
            p[x,y] = (shade-4, shade, shade+2)
    drift.save(directory / 'drift_sheets.png')


def packed_core(directory, prefix, material, solid, box, save_model):
    core_textures(directory)
    material.update(crowns=prefix+'coil_crowns', walls=prefix+'coil_walls',
                    fill=prefix+'wet_honeycomb', drift=prefix+'drift_sheets')

    # Coordinates of the centre drive block. Z follows the row of fan bays.
    # Both cassettes reach the end headers; only the axle has a clear bore.
    sides = ((-14.25, 4.75), (11.25, 30.25))
    sump, coils, overhead = [], [], []
    for x1,x2 in sides:
        for z1,z2 in ((-15, 0), (0,16), (16,31)):
            sump.append(solid((x1,6.9,z1),(x2,13,z2),'fill'))
    for z1,z2 in ((-15,4.75),(11.25,31)):
        sump.append(solid((4.75,6.9,z1),(11.25,13,z2),'fill'))
        coils.append(solid((4.75,-3,z1),(11.25,21.85,z2),'fill'))

    # Narrow rails support each cassette above the shallow basin.
    for z in (-11.25, 25.25):
        sump.append(solid((-14.5,5.9,z),(30.5,6.9,z+1.5),'steel'))

    pitch = PITCH
    radius = pitch / 2
    thickness = THICKNESS
    lanes = 12
    passes = PASSES
    zlo, zhi = ZLO, ZHI
    corner = math.sqrt(2)-1

    # Build each outside surface of a folded pipe bank. Alpha stripes restrict
    # it to the real tubes. This avoids baking one full cube for every run.
    def stripe(x, first, period):
        return (x-first)/period + 1.5

    def face_yz(x1,x2, y1,z1, y2,z2, mat, ua,ub):
        """A face spanning X and a segment in the YZ plane, including octagon bevels."""
        cy, cz = (y1+y2)/2, (z1+z2)/2
        length = math.hypot(y2-y1,z2-z1)
        if abs(y1-y2)<.0001:
            f,t=(x1,cy,min(z1,z2)),(x2,cy,max(z1,z2))
            faces={'up':(mat,[ua,0,ub,12]),'down':(mat,[ua,0,ub,12])}
            return box(f,t,faces)
        f,t=(x1,cy-length/2,cz),(x2,cy+length/2,cz)
        elem=box(f,t,{'north':(mat,[ub,0,ua,12]),'south':(mat,[ua,0,ub,12])})
        if abs(z1-z2)>.0001:
            elem['rotation']={'axis':'x','angle':45 if (z2-z1)/(y2-y1)>0 else -45,
                              'origin':[8,cy,cz]}
        return elem

    for bank_min,bank_max in sides:
        lane_pitch=(bank_max-bank_min)/lanes
        for stagger in (0,1):
            first=bank_min + (stagger+.5)*lane_pitch
            u1,u2=(stripe(x,first,lane_pitch*2) for x in (bank_min,bank_max))
            # Keep every UV inside the sprite even for the unpaired first lane.
            low=(-2.7 if stagger==0 else -2.7+radius)
            high=low+(passes-1)*pitch
            for row in range(passes):
                y=low + row*pitch
                for sign in (-1,1):
                    h=y+sign*thickness/2
                    coils.append(face_yz(bank_min,bank_max,h,zlo,h,zhi,'crowns',u1,u2))
                if row==passes-1:
                    continue
                # Each U-bend has exposed straight and bevel faces on both rims.
                # Consecutive turns alternate between opposite ends of the bay.
                towards=1 if row%2==0 else -1
                end=zhi if towards>0 else zlo
                for r in (radius+thickness/2, radius-thickness/2):
                    rim=((-r,0),(-r,r*corner),(-r*corner,r),
                         (r*corner,r),(r,r*corner),(r,0))
                    for (dy1,dz1),(dy2,dz2) in zip(rim,rim[1:]):
                        coils.append(face_yz(bank_min,bank_max,y+radius+dy1,end+towards*dz1,
                                             y+radius+dy2,end+towards*dz2,'crowns',u1,u2))

            # Both walls of each pipe column are continuous strips of separated
            # horizontal runs. Adjacent lanes are half a pitch out of phase, so
            # looking past the first row reveals copper in the gaps behind it.
            top=high+thickness/2
            bottom=low-thickness/2
            for lane in range(stagger,lanes,2):
                cx=bank_min+(lane+.5)*lane_pitch
                e=box((cx-lane_pitch/4,bottom,HEADER_Z[0]),(cx+lane_pitch/4,top,HEADER_Z[1]),{
                    'east': ('walls',[16,0,0,16]), 'west': ('walls',[0,0,16,16])})
                coils.append(e)
            # The first and last passes land on opposite transverse headers.
            for y,z1,z2 in ((low,HEADER_Z[0],zlo),(high,zhi,HEADER_Z[1])):
                for off in (-thickness/2,thickness/2):
                    coils.append(face_yz(bank_min,bank_max,y+off,z1,y+off,z2,'crowns',u1,u2))

    # Octagonal copper headers run across the 24 individual welded connections.
    # The dark collars on the existing process ports meet these vertical necks.
    def collector(y,z,port_y,port_z):
        r=1.4
        outer=[(-r,-r*corner),(-r,r*corner),(-r*corner,r),(r*corner,r),
               (r,r*corner),(r,-r*corner),(r*corner,-r),(-r*corner,-r)]
        for (dy1,dz1),(dy2,dz2) in zip(outer,outer[1:]+outer[:1]):
            coils.append(face_yz(-13.8,29.8,y+dy1,z+dz1,y+dy2,z+dz2,'tube',0,16))
        for x in (-13.9,28.8):
            coils.append(solid((x,y-1.25,z-1.25),(x+1.1,y+1.25,z+1.25),'fitting'))
        coils.append(solid((7,min(y,port_y),z-.92),(9,max(y,port_y),z+.92),'tube'))
        z1,z2=sorted((z,port_z))
        coils.append(solid((6.8,port_y-1.2,z1),(9.2,port_y+1.2,z2),'tube'))
    collector(-2.35,HEADER_Z[0],-8,-16)
    collector(21.65,HEADER_Z[1],24,32)

    # Galvanized combs break up the long runs, as on a removable coil bank.
    for x in (-14.48, 30.16):
        for z in (-8.2, 7.4, 23.2):
            coils.append(solid((x,-3.1,z),(x+.32,22.2,z+.85),'steel'))
    for z in (-11.6,26.9):
        coils.append(solid((-14.45,22.05,z),(30.45,22.65,z+.65),'steel'))

    # Replenishment rises on one side and feeds the four drilled spray laterals.
    sump.append(solid((-13.6,4.7,-14.65),(-11.8,16,-12.85),'pipe'))
    coils.append(solid((-13.6,0,-14.65),(-11.8,16,-12.85),'pipe'))
    overhead.append(solid((-13.6,0,-14.65),(-11.8,9.55,-12.85),'pipe'))
    overhead.append(solid((-13.6,8.25,-14.6),(26.25,9.85,-12.85),'pipe'))
    for x in (-9,1,15,25):
        overhead.append(solid((x-.65,8.4,-13.6),(x+.65,9.65,28),'pipe'))
        for z in (-9,1,15,25):
            overhead.append(solid((x-.70,7.5,z-.7),(x+.7,8.45,z+.7),'fitting'))
            overhead.append(solid((x-.45,7.25,z-.45),(x+.45,7.5,z+.45),'dark'))

    # Three flat portions and two diagonal folds across each drift channel.
    # Open slots between them give the exhaust air a zigzag path.
    for i in range(23):
        cx=-13.45+i*1.95
        spans=((-14.75,4.75),(11.25,30.75)) if cx+.98>4.75 and cx-.22<11.25 else ((-14.75,30.75),)
        for z1,z2 in spans:
            for y,x,angle in ((11.5,cx,0),(12.65,cx+.38,-45),(14,cx+.76,0)):
                sheet=solid((x-.22,y-.67,z1),(x+.22,y+.67,z2),'drift')
                if angle:
                    sheet['rotation']={'origin':[x,y,8],'axis':'z','angle':angle}
                overhead.append(sheet)
    for x in (-14.45,29.75):
        overhead.append(solid((x,10.7,-15),(x+.7,15.35,31),'steel'))
    for z in (-14.75,29.95):
        overhead.append(solid((-14.45,14.7,z),(30.45,15.3,z+.8),'steel'))

    save_model('sump_riser',sump)
    save_model('process_bundle',coils)
    save_model('spray_header',overhead)
    # Open tower: the high process port feeds drilled laterals. Water falls through
    # the clear central space, collects at the floor and leaves via the rear pickup.
    open_sump, open_riser, open_shower = [], [], []
    for x in (-12,26):
        for z in (-11,25):
            open_sump.append(solid((x,4.5,z),(x+1.4,16,z+1.4),'steel'))
            open_riser.append(solid((x,0,z),(x+1.4,16,z+1.4),'steel'))
            open_shower.append(solid((x,0,z),(x+1.4,8.7,z+1.4),'steel'))
    for x in (-12,26):
        open_shower.append(solid((x,7.5,-11),(x+1.4,8.75,26.4),'steel'))
    for z in (-11,25):
        open_shower.append(solid((-12,8.75,z),(27.4,9.75,z+1.4),'steel'))
    # Two open grating walkways follow the side walls, leaving a view of the shallow basin.
    for x in (-13,24):
        for a in (x,x+3.4):
            open_sump.append(solid((a,6.7,-13),(a+.55,7.2,29),'steel'))
        for z in range(-13,30,2):
            open_sump.append(solid((x,7.2,z),(x+4,7.55,z+.75),'steel'))
    open_sump.extend([solid((6.5,6.5,-16),(9.5,9.5,-12.7),'pipe'),
                      solid((6.75,4.75,-14.7),(9.25,7.3,-12.7),'pipe')])
    # Manifold runs the width of the cell. Keep all drops and laterals away from the shaft.
    open_shower.append(solid((-10.15,6.95,27),(26.15,9.05,29.2),'pipe'))
    open_shower.append(solid((6.85,6.85,28),(9.15,9.15,32),'tube'))
    for x in (-9,1,15,25):
        open_shower.append(solid((x-.72,7.65,-10.5),(x+.72,8.9,28),'pipe'))
        for z in (-9,1,15,25):
            open_shower.append(solid((x-.85,6.95,z-.85),(x+.85,7.65,z+.85),'fitting'))
            open_shower.append(solid((x-.45,6.7,z-.45),(x+.45,6.95,z+.45),'dark'))
    save_model('open_sump',open_sump)
    save_model('open_riser',open_riser)
    save_model('open_shower',open_shower)
    save_model('drop',[solid((-.18,-.58,-.18),(.18,.08,.18),'drop')])
