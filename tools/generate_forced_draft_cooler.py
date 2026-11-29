"""Bake one-block sections of the cooler in its north-facing frame (right = east).

Static surfaces are chunk models. The two radiator panel materials are shifted
onto the existing radiator's connected sprite sheets in FinFanModels.
"""
import json
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "src/main/resources/assets/create_refinery_n_reactors"
NS = "create_refinery_n_reactors:"
BASE = "block/forced_draft_cooler/"
FACES = ("down", "up", "north", "south", "west", "east")
COLS = ("left", "center", "right")
ANGLES = {"north": 0, "east": 90, "south": 180, "west": 270}
MATERIALS = {
    "particle": NS + "block/chemical/cast_iron",
    "fins": NS + "block/fin_fan/radiator_fin_panel",
    "header": NS + BASE + "header",
    "galvanized": NS + BASE + "galvanized",
    "tube": NS + BASE + "finned_tube",
    "blade": NS + BASE + "blade",
    "tip": "minecraft:block/yellow_terracotta",
    "hub_cap": "minecraft:block/copper_block",
    "copper": "create:block/copper_casing",
    "iron": NS + "block/chemical/cast_iron",
    "frame": NS + "block/chemical/fan_shroud_wall",
    "steel": NS + "block/chemical/fan_blade",
    "flange": NS + "block/chemical/fan_hub",
    "rail": "minecraft:block/yellow_concrete",
    "grate": NS + "block/transmission_tower/grate",
    "dark": NS + "block/chemical/radiator_grille",
    "bearing": NS + "block/chemical/radiator_drive",
}


def save(path, data):
    target = ASSETS / path
    target.parent.mkdir(exist_ok=True, parents=True)
    target.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")


def box(lo, hi, material, *, surfaces=None, turn=None, skip=()):
    """Vanilla derives pixel-density-preserving UVs for stock and rails."""
    faces = {side: {"texture": "#" + material} for side in FACES if side not in skip}
    # Vanilla's default projections can leave the sprite for an oversized
    # fan collar or a diagonal brace. Confine those UVs to their own tile.
    if any(n < 0 or n > 16 for n in lo + hi):
        for side in faces:
            ux, vy = ((0, 2) if side in ("up", "down") else
                      (0, 1) if side in ("north", "south") else (2, 1))
            faces[side]["uv"] = [0, 0, min(16, round(hi[ux]-lo[ux], 3)), min(16, round(hi[vy]-lo[vy], 3))]
    for side, texture in (surfaces or {}).items():
        faces[side] = {"texture": "#" + texture, "uv": [0, 0, 16, 16]}
    elem = {"from": lo, "to": hi, "faces": faces}
    if turn:
        axis, angle, origin = turn
        elem["rotation"] = {"axis": axis, "angle": angle, "origin": origin}
    return elem


def wall_box(col, x1, x2, y1, y2, z1, z2, mat, **kw):
    if col == "right":
        x1, x2 = 16 - x2, 16 - x1
    return box([x1, y1, z1], [x2, y2, z2], mat, **kw)


def frame(col, layer):
    side = col != "center"
    outer = "west" if col == "left" else "east"
    if layer == 0:
        if not side:
            return []
        return [
            wall_box(col, 1, 6, 0, 2, 0, 16, "iron"),
            wall_box(col, 2, 4, 2, 4, 0, 16, "steel"),
        ]
    if layer == 1:
        if not side:
            return [box([0, 14, 0], [16, 16, 16], "dark"),
                    box([6.25, 9, 0], [9.75, 12.5, 16], "steel")]
        return [
            wall_box(col, .5, 6, 10.5, 13.5, 0, 16, "frame"),
            wall_box(col, 0, 16, 13.5, 16, 0, 16, "iron", surfaces={"up": "grate"}),
        ]
    x1, x2 = (6.5, 16) if side else (0, 16)
    if layer == 2:
        faces = {outer: "fins"} if side else {}
        result = [wall_box(col, x1, x2, 0, 16, 0, 16, "dark", surfaces=faces)]
        if side:
            for y in (3, 7.3, 11.6):
                result.append(wall_box(col, 5.25, 6.7, y, y+2.35, 0, 16, "galvanized", surfaces={outer: "tube"}))
            result.extend([
                wall_box(col, .6, 2, 0, 13, 7, 8.5, "rail"),
                wall_box(col, .5, 2.1, 11.5, 13, 0, 16, "rail"),
                wall_box(col, .6, 2, 5.5, 6.6, 0, 16, "rail"),
                wall_box(col, 5.8, 7.3, 0, 1.5, 0, 16, "steel"),
            ])
        return result
    result = [wall_box(col, x1, x2, 0, 5, 0, 16, "dark",
                       surfaces={outer: "fins"} if side else {})]
    if side:
        result += [
            wall_box(col, 5.25, 6.7, .1, 2.45, 0, 16, "galvanized", surfaces={outer: "tube"}),
            wall_box(col, x1 - .5, x1 + 1, 5, 7, 0, 16, "galvanized"),
            wall_box(col, x1 + .5, x1 + 2, 7, 9.5, 0, 16, "iron"),
        ]
    return result


def header(col, layer, front):
    # Inset the end header into the first/last slice. The two pipe lips reach the
    # actual fluid capability plane, centered in the middle cell of layer 2.
    def end(x1, x2, y1, y2, d1, d2, mat, **kw):
        z1, z2 = (d1, d2) if front else (16 - d2, 16 - d1)
        return wall_box(col, x1, x2, y1, y2, z1, z2, mat, **kw)
    outward = "north" if front else "south"
    side = col != "center"
    if layer == 0:
        if not side:
            if not front:
                return []
            return [end(5, 11, 0, 3.5, 5, 11, "bearing", surfaces={"down": "bearing"}),
                    end(4.5, 11.5, 3.5, 7.5, 4.5, 11.5, "frame"),
                    end(0, 4.5, 4, 6.75, 6.6, 9.4, "steel")]
        result = [end(.5, 6, 0, 1.25, .5, 6, "iron")]
        if front and col == "left":
            result += [end(4, 16, 4, 6.75, 6.6, 9.4, "steel"),
                       end(2.25, 7.75, 3, 8, 5, 11, "frame"),
                       end(3.5, 6.5, 8, 16, 6.5, 9.5, "steel")]
        return result
    if layer == 1:
        result = [end(0, 16, 11.5, 14, .5, 3, "frame")]
        if front and col == "left":
            result += [end(3.5, 6.5, 0, 9, 6.5, 9.5, "steel"),
                       end(2.25, 7.75, 9, 13.5, 5, 11, "frame"),
                       end(7.75, 16, 9.5, 12, 6.75, 9.25, "steel")]
        if front and not side:
            result += [end(0, 6.25, 9.5, 12, 6.75, 9.25, "steel"),
                       end(5.5, 10.5, 8.5, 13.5, 5.5, 10.5, "frame")]
        return result
    x1 = 5 if side else 0
    height = 16 if layer == 2 else 6.25
    # The underlying neutral end face is recessed slightly by selecting
    # end-specific body variants; the end trim finishes flush with the block.
    result = [end(x1, 16, 0, height, 3, 4.5, "frame", surfaces={outward: "header"})]
    if side:
        for y in ((2.5, 8.5, 14) if layer == 2 else (2,)):
            for x in (7.5, 13.5):
                result += [end(x, x+1.75, y, y+1.5, 2.5, 3.5, "steel")]
    elif layer == 2:
        # Socket rings share the visible front plane with the connected pipe.
        result.extend([
            end(2, 14, 4.2, 11.8, 1.5, 3.4, "flange"),
            end(4.2, 11.8, 2, 4.2, 1.5, 3.4, "flange"),
            end(4.2, 11.8, 11.8, 14, 1.5, 3.4, "flange"),
            end(4.2, 11.8, 4.2, 11.8, .4, 1.6, "copper" if front else "steel"),
            end(5, 11, 5, 11, 0, .5, "iron", surfaces={outward: "dark"}),
        ])
        for x, y in ((3.2, 6.8), (11.6, 8), (7, 2.7), (8, 12)):
            result.append(end(x, x + 1.2, y, y + 1.2, 1.1, 1.65, "steel"))
    return result


def pack_end_recess(elements, front, rear):
    # Side fin quads must remain continuous for CT. In an end slice shorten
    # the bank itself so that no part of the bank masks the raised header.
    for element in elements:
        faces = element["faces"]
        if faces.get("north", {}).get("texture") != "#dark" and not any(f["texture"] == "#tube" for f in faces.values()):
            continue
        if front:
            element["from"][2] = 4.5
        if rear:
            element["to"][2] = 11.5


def louvers(col, closed):
    x1, x2 = (0, 16) if col == "center" else (7, 16) if col == "left" else (0, 9)
    result = []
    for z in (2, 6, 10, 14):
        # Keep the hinge centered. No transparent texture or extra moving BE.
        if closed:
            result.append(box([x1, 9.3, z-1.92], [x2, 10.5, z+1.92], "galvanized"))
        else:
            result.append(box([x1, 7.6, z-.6], [x2, 12.2, z+.6], "galvanized",
                              turn=("x", -22.5, [8, 9.9, z])))
    return result


def model(name, elements):
    save("models/" + BASE + name + ".json",
         {"parent": NS + BASE + "materials", "elements": elements})


def condition(parts, name, **properties):
    for direction, angle in ANGLES.items():
        apply = {"model": NS + BASE + name}
        if angle:
            apply["y"] = angle
        parts.append({"when": {"facing": direction, **properties}, "apply": apply})


def textures():
    directory = ASSETS / "textures" / BASE
    directory.mkdir(exist_ok=True)
    original = ASSETS / "textures/block/fin_fan"
    # The silver header has the same stamped lips, rivets and tile layout
    # as the existing radiator end panel, in a zinc-plated finish.
    tones = ((24, 66), (39, 110), (51, 142), (66, 160), (91, 181), (130, 200), (255, 219))
    for kind in ("header", "header_connected"):
        source = Image.open(original / ("radiator_end_panel" + ("_connected" if kind.endswith("connected") else "") + ".png")).convert("RGB")
        pixels = source.load()
        for y in range(source.height):
            for x in range(source.width):
                red, green, blue = pixels[x, y]
                light = (red + green + blue) / 3
                tone = next(v for threshold, v in tones if light <= threshold)
                pixels[x, y] = (tone-5, tone, tone+4)
        source.save(directory / (kind + ".png"))

    stock = Image.new("RGB", (16,16))
    tubes = Image.new("RGB", (16,16))
    blade = Image.new("RGB", (16,16))
    for y in range(16):
        for x in range(16):
            grain = (x//4 + (x//5 + y//3)*3) % 7
            tone = 145 + (0 if grain < 4 else 6)
            stock.putpixel((x,y), (tone-6, tone, tone+5))
            # A pressed rib and a brighter leading edge read on both blade faces.
            tone = (232, 218, 206, 194, 190, 210, 198, 190, 181, 178, 176, 179, 185, 175, 164, 156)[y]
            grain = 4 if (x + 2*y) % 7 < 2 else 0
            blade.putpixel((x,y), (tone + grain - 3, tone + grain, tone + grain + 2))
            # Fin collars run across the tube; the continuous axis is z.
            # Longitudinal highlight and lower shadow describe its round face.
            tone = (205 if y < 3 else 183 if y < 7 else 146 if y < 12 else 108)
            if x % 4 == 0:
                tone -= 29
            elif x % 4 == 1 and 2 <= y < 10:
                tone += 12
            tubes.putpixel((x,y), (tone-7, tone, tone+6))
    stock.save(directory / "galvanized.png")
    tubes.save(directory / "finned_tube.png")
    blade.save(directory / "blade.png")


def generate_cells():
    anchor, parts = [], []
    save("models/" + BASE + "materials.json", {"parent": "minecraft:block/block", "textures": MATERIALS})
    for col in COLS:
        for layer in range(4):
            base = f"bed_{col}_{layer}"
            root = col == "center" and layer == 0
            target = anchor if root else parts
            select = {} if root else {"column": col, "layer": str(layer)}
            if layer < 2:
                model(base, frame(col, layer))
                condition(target, base, **select)
                for key, front in (("front", True), ("rear", False)):
                    name = f"end_{col}_{layer}_{key}"
                    model(name, header(col, layer, front))
                    condition(target, name, section=key + "|single", **select)
                if col != "center":
                    name = f"unformed_post_{col}_{layer}"
                    y1, y2 = (1.25, 16) if layer == 0 else (0, 11.5)
                    model(name, [wall_box(col, 1.5, 4.5, y1, y2, z, z+3, "galvanized") for z in (1.5, 11.5)])
                    condition(target, name, section="single", **select)
            else:
                for key in ("single", "front", "middle", "rear"):
                    has_front, has_rear = key in ("single", "front"), key in ("single", "rear")
                    body = frame(col, layer)
                    pack_end_recess(body, has_front, has_rear)
                    if has_front:
                        body.extend(header(col, layer, True))
                    if has_rear:
                        body.extend(header(col, layer, False))
                    name = f"{base}_{key}"
                    model(name, body)
                    condition(target, name, section=key, **select)
            if layer == 3:
                for closed in (False, True):
                    name = "louver_" + col + ("_closed" if closed else "_open")
                    model(name, louvers(col, closed))
                    condition(parts, name, closed=str(closed).lower(), **select)
    save("blockstates/forced_draft_cooler.json", {"multipart": anchor})
    save("blockstates/forced_draft_cooler_part.json", {"multipart": parts})


def fan_bay():
    import math
    # The drive and bearing hang above the rotor. Its intake face is clear
    # all the way from the corners of the bay to the rotor's copper nose.
    collar = [box([2.75, 24.5, 2.75], [13.25, 29.5, 13.25], "frame"),
              box([4.75, 20.5, 4.75], [11.25, 24.5, 11.25], "flange")]
    for x in (-14.5, 27.5):
        for z in (-14.5, 27.5):
            collar.append(box([x, 1.25, z], [x+3, 27.5, z+3], "galvanized"))
    radius = 23.3
    half_edge = round(radius * math.tan(math.pi/8), 3)
    for sign in (-1, 1):
        offset = 8 + sign * radius
        for angle in (-45, 0, 45):
            turn = ("y", angle, [8, 0, 8]) if angle else None
            collar.append(box([8-half_edge, 21.5, round(offset-.7,3)], [8+half_edge, 24.5, round(offset+.7,3)],
                              "galvanized", turn=turn))
        collar.append(box([round(offset-.7,3), 21.5, 8-half_edge], [round(offset+.7,3), 24.5, 8+half_edge],
                          "galvanized"))
    model("fan_collar", collar)

    # Each blade shares this datum. Five copies rotate around the centre of the
    # 48 px bay. The chamfered paddle tips clear the corners throughout rotation.
    pitch = ("x", 45, [8, 14.5, 8])
    paddle = []
    for inner, outer, leading, trailing, material in (
        (11, 15.5, 5.5, 10.5, "steel"),
        (15.5, 19.5, 3, 12, "blade"),
        (19.5, 26.5, 1.5, 13, "blade"),
        (26.5, 28.75, 2.5, 13, "blade"),
        (28.75, 31.5, 3, 12, "tip"),
        (31.5, 31.92, 6.5, 9.5, "tip"),
    ):
        paddle.append(box([inner, 13.6, leading], [outer, 15.4, trailing], material, turn=pitch,
                          surfaces={"up": material, "down": material}))
    model("fan_blade", paddle)
    hub = [box([6.25, 17.5, 6.25], [9.75, 22.5, 9.75], "steel")]
    for y1, y2, size, material in ((10, 11.5, 7.5, "hub_cap"), (11.5, 13.25, 9.5, "hub_cap"),
                                   (13.25, 16.25, 10, "galvanized"), (16.25, 17.5, 8, "flange")):
        add_octagonal_plate(hub, y1, y2, size, material)
    model("fan_hub", hub)


def add_octagonal_plate(result, y1, y2, width, mat):
    # Four radial strips meet on each octagonal edge. Stagger their caps a
    # fraction of a pixel to keep their overlapping interior faces from flickering.
    half = width / 2
    narrow = half * (2**.5 - 1)
    for angle in (0, 45):
        turn = ("y", angle, [8, 0, 8]) if angle else None
        for i, (x, z) in enumerate(((half, narrow), (narrow, half))):
            inset = (.014 if angle else 0) + i*.007
            result.append(box([round(8-x,3), y1+inset, round(8-z,3)], [round(8+x,3), y2-inset, round(8+z,3)],
                              mat, turn=turn))


def icon():
    # Inventory is an isometric, compact whole-machine view, modeled in
    # its own 16 px grid so the inlet, black fins and yellow rails survive.
    e = []
    for x in (1, 10.6):
        for z in (1, 12.4):
            e.append(box([x, 1, z], [x+1.8, 6.4, z+1.8], "steel"))
        e.append(box([x, 1, 1], [x+1.8, 2, 14.2], "iron"))
    e += [box([1, 5.8, .5], [14, 6.8, 15], "frame"),
          box([3, 7, 1.1], [12, 11.9, 14.9], "fins", surfaces={"east": "fins", "west": "fins"}),
          box([3, 6.8, .6], [12, 11.8, 1.3], "header", surfaces={"north": "header"}),
          box([6, 7.5, 0], [9, 10.5, .65], "bearing", surfaces={"north": "bearing"}),
          box([6.4, 2.1, 6.9], [8.6, 4.5, 9.1], "copper")]
    for x1, x2, z1, z2, axis, pitch in ((8.3, 13.2, 6.1, 9.7, "x", 45),
                                         (1.8, 6.7, 6.3, 9.9, "x", -45),
                                         (5.8, 9.4, 8.8, 13.7, "z", -45),
                                         (5.6, 9.2, 2.3, 7.2, "z", 45)):
        e.append(box([x1, 3.25, z1], [x2, 3.8, z2], "blade", turn=(axis, pitch, [7.5, 3.5, 8])))
    for y in (7.8, 9.7):
        for x in (2.6,11.9):
            e.append(box([x, y, 1.4], [x+.5, y+.85, 14.5], "galvanized"))
    for z in (2, 5, 8, 11, 13.8):
        e.append(box([3.2, 11.6, z-1], [12, 12.5, z+1], "galvanized", turn=("x", -22.5, [8, 12, z])))
    for z in (1, 13.4):
        e.append(box([12.9, 6.8, z], [13.8, 9.6, z+.8], "rail"))
    e.append(box([12.9, 9, 1], [13.8, 9.8, 14.2], "rail"))
    save("models/item/forced_draft_cooler.json", {"parent": NS + BASE + "materials",
        "display": {"gui": {"rotation": [28, 139, 0], "translation": [0, 1, 0], "scale": [.72, .72, .72]}},
        "elements": e})


if __name__ == "__main__":
    textures()
    generate_cells()
    fan_bay()
    icon()
