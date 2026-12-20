"""Bake MEME-005 into an ordinary vanilla element model. No Blender, runtime loader or library needed."""
import json
import math
import struct
import zlib
from pathlib import Path

ASSETS = Path(__file__).resolve().parents[1] / "src/main/resources/assets/abovethememe"
TEXTURES = ASSETS / "textures/item"
SIZE = 128
parts = []


def write_json(file, value):
    file.write_text(json.dumps(value, ensure_ascii=False, indent=2) + "\n", "utf-8", newline="\n")


def png(file, side, frames):
    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data))

    header = struct.pack(">2I5B", side, side * len(frames), 8, 6, 0, 0, 0)
    data = bytearray()
    for pixels in frames:
        for row in pixels:
            data.append(0)
            for rgba in row:
                data.extend(rgba)
    file.write_bytes(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", header)
                     + chunk(b"IDAT", zlib.compress(data, 9)) + chunk(b"IEND", b""))


def paint(rgb, light=1.0, warmth=0):
    c = [(rgb >> shift) & 255 for shift in (16, 8, 0)]
    return tuple(max(0, min(255, round(light * v + warmth * (1 - i)))) for i, v in enumerate(c)) + (255,)


def noise(x, y):
    v = (x * 0x6C8E9CF5 ^ y * 0x9E3779B1) & 0xffffffff
    v = ((v ^ (v >> 15)) * 0x85ebca6b) & 0xffffffff
    return ((v ^ (v >> 11)) % 513 - 256) / 256.0


# Eight narrow facets around the shaft. The figure in the jade repeats on opposite faces.
def pigment(x, y):
    side, i = divmod(x, 8)
    light = (1.06, 1.17, .92, .84, 1.08, 1.21, .94, .87)[side % 8]
    grain = noise(x, y)
    gloss = (1.0, 1.07, 1.10, 1.02, .96, .95, .93, .89)[i]
    if y < 36:  # Wolf hair. Individual dark fibres break up the wet/dry boundary.
        wet = 17 + round(5 * noise(x, 17) + 1.6 * math.cos(x * .53))
        if y <= wet:
            tint = 0x151327 if y < 8 else 0x272137
            if i == 1 and side % 2 and y > 4:
                tint = 0x625873
        else:
            tint = 0xAD7F57 if y < wet + 3 else (0xE0C49B if y > 32 else 0xF3E0BF)
        return paint(tint, light * gloss * (.97 + .12 * noise(x, 12) + grain * .05))
    if y < 58:  # Jade, celadon inclusions and two hairline seams.
        t = y - 36
        w = math.sin(x * .36 + t * .42) * .09 + math.sin(x * .87 - t * .43) * .04
        color = 0x459586 if t in (0, 1, 20, 21) else 0x68BDA6
        if (i == 1 and 3 <= t <= 15) or t == 3:
            color = 0xA7E1C6
        if (x + t // 3 + (1 if t > 7 else 0)) % 19 == 0 or (t > 10 and (x - t // 2) % 20 == 3):
            color = 0x296457
        # A fine gilded diamond inset, with a drop of cinnabar in the centre.
        if side % 2 == 0:
            d = abs(i - 3.5) * 1.7 + abs(t - 10.5)
            if 5 < d < 7:
                color = 0xF4D494
            elif d <= 5:
                color = 0xAD3A29 if d < 2 else 0x183F3A
        return paint(color, light * (gloss + w + grain * .055))
    if y < 112:  # Purple bamboo under lacquer, hand cut lines and a tiny seal.
        t = y - 58
        j = x + (1 if y > 84 + (x % 5) else 0)
        shade = 1 + noise(j, 3) * .13 + grain * .04 + .1 * math.sin(t * .2)
        color = (0x472435, 0x80435A, 0x633045, 0x512538, 0x462034, 0x3A1B30, 0x311729, 0x261625)[i]
        if i == 1 and side % 2 == 0 and t < 27:
            color = 0xB17475
        if 5 <= t <= 13 and 1 <= i <= 6 and side % 2 == 0:
            color = 0xBC392A
            if i in (1, 6) or t in (5, 13) or (i == 3 and t not in (6, 10)) or (i == 4 and t in (7, 9, 11)):
                color = 0xFAD290
        if (i == 3 and 15 < t < 22) or (t == 22 and i in (2, 4)):
            color = 0xC48D5A
        if side % 2 == 0 and (i, t) in CANE:
            color = 0xD0A364
        return paint(color, light * shade)
    if y < 120:  # Antiqued gold.
        v = (0x71422B, 0xE7AC60, 0xFFE0A0, 0xFFC775, 0xC08448, 0xB47436, 0xE9B877, 0x633722)[y - 112]
        return paint(v, light * gloss * (1 + grain * .065))
    if y < 124:
        return paint(0xC12F22, light * gloss * (1 + grain * .11))
    return paint(0x191321, light * gloss)


CANE = {(i, 24 + t) for t, row in enumerate((
    "   *    ", "  **   *", " **   **", " *   ** ", "    *   ", "   *    ",
    " **     ", "  **    ", "   *  * ", "  * **  ", "  **    ", "  *     ", " *      ",
)) for i, mark in enumerate(row) if mark == "*"}
atlas = [[(0, 0, 0, 0)] * SIZE for _ in range(SIZE)]
for y in range(SIZE):
    for x in range(64):
        atlas[y][x] = pigment(x, y)
# End-grain octagons. The cutouts close the end of every raised band without coplanar faces.
for idx, col in enumerate([0xD7A361, 0x428779, 0x362131, 0xB03020, 0xE3C494, 0x151322]):
    ux, uy = 64 + idx % 2 * 32, idx // 2 * 32
    for y in range(32):
        for x in range(32):
            if abs(x - 15.5) + abs(y - 15.5) <= 22.5:
                atlas[uy + y][ux + x] = paint(col, .82 + (x + y) / 210 + noise(x, y) * .07)
png(TEXTURES / "brush_lacquer.png", SIZE, [atlas])


# A suspended pearl with a slow, off-centre cinnabar reflection. No per-frame render event.
def pearl(frame):
    t = (1 - math.cos(frame * math.pi / 6)) * .5
    img = [[paint(0x100D1E)] * 16 for _ in range(16)]
    for y in range(16):
        for x in range(16):
            glow = math.exp(-((x - 8 + 3 * t) ** 2 * .19 + (y - 10) ** 2 * .48))
            img[y][x] = (int(22 + (172 + 60 * t) * glow), int(12 + 58 * glow), int(26 + 14 * glow), 255)
            if ((x == 3 or x == 4) and 3 <= y <= 6) or (x < 8 and x > 4 and y == 3):
                img[y][x] = paint(0xBCA59F if x == 4 else 0x67415A)
    return img


png(TEXTURES / "brush_pearl.png", 16, [pearl(i) for i in range(12)])
write_json(TEXTURES / "brush_pearl.png.mcmeta", {"animation": {"frametime": 5, "interpolate": True}})

# Distances are ordinary model units, +Y towards the ink. Four pairs of quads form each octagon.
GOLD = (112, 120)
RED = (120, 124)
INK = (124, 128)
BAMBOO = (74, 112)
JADE = (36, 58)
fill = {GOLD: 0, JADE: 1, BAMBOO: 2, RED: 3, INK: 5}


def face(uv, slot="#lacquer"):
    return {"uv": [round(v * 16 / SIZE, 5) for v in uv], "texture": slot}


def element(name, x, z, y0, y1, w, d, faces, angle=0):
    def xyz(*values):
        return [round(v, 5) for v in values]
    obj = {"name": name, "from": xyz(x - w, y0, z - d), "to": xyz(x + w, y1, z + d)}
    if angle:
        obj["rotation"] = {"origin": xyz(x, (y0 + y1) / 2, z), "axis": "y", "angle": angle}
    obj["faces"] = faces
    parts.append(obj)


def profile(row):
    name, y0, y1, radius, uv, offset = row
    x = 8 + offset
    q = radius * (math.sqrt(2) - 1)
    for i, angle in enumerate((0, -45, 0, 45)):
        a, b = ("east", "west") if i == 2 else ("south", "north")
        faces = {}
        for side, key in [(i, a), (i + 4, b)]:
            faces[key] = face([side * 8, uv[0], side * 8 + 8, uv[1]])
        w, d = (radius, q) if i == 2 else (q, radius)
        element(name, x, 8, y0, y1, w, d, faces, angle)


def cap(row, direction):
    name, y0, y1, radius, uv, offset = row
    index = fill.get(uv, 5 if uv[1] <= 18 else 4)
    ux, uy = 64 + index % 2 * 32, index // 2 * 32
    element(name + " end", 8 + offset, 8, y0, y1, radius, radius,
            {direction: face([ux, uy, ux + 32, uy + 32])})


def cube(name, x, z, y0, y1, w, d, uv=None, angle=0):
    skin = face([0, 0, 128, 128], "#pearl") if uv is None else face([0, uv[0], 8, uv[1]])
    element(name, x, z, y0, y1, w, d, {k: skin for k in ("up", "down", "north", "south", "east", "west")}, angle)


rings = [
    ("End cap", -1.64, .37, GOLD), ("Red lacquer", -1.18, .47, RED),
    ("Finial band", -.99, .51, GOLD), ("Dark horn", -.58, .46, INK),
    ("Fillet", -.49, .45, GOLD), ("Purple bamboo", 2.65, .438, (82, 112)),
    ("Joint", 2.77, .46, (66, 72)), ("Joint shadow", 2.85, .445, INK),
    ("Handle", 8.94, .46, BAMBOO), ("Red silk", 9.06, .483, RED),
    ("Guard", 9.21, .507, GOLD), ("Carved signature", 11.58, .50, (58, 82)),
    ("Gold shoulder", 11.72, .57, GOLD), ("Horn shoulder", 11.98, .63, INK),
    ("Crown", 12.21, .716, GOLD), ("Jade", 13.97, .745, JADE),
    ("Black cord", 14.08, .749, INK), ("Gold edge", 14.31, .792, GOLD),
    ("Throat", 14.48, .70, (36, 44)), ("Root", 14.90, .625, (28, 36)),
    ("Tuft", 15.53, .66, (20, 31)), ("Wash", 16.10, .598, (14, 23)),
    ("Ink", 16.62, .51, (10, 17)), ("Wet hair", 17.08, .411, (7, 13)),
    ("Point", 17.48, .306, (5, 10), -.033), ("Point", 17.80, .224, (2, 7), -.085),
    ("Nib", 18.08, .143, (0, 5), -.142), ("Tip", 18.33, .079, INK, -.188)
]
stack = []
bottom = -1.90
for name, height, radius, uv, *shift in rings:
    row = (name, bottom, height, radius, uv, shift[0] if shift else 0)
    if not stack or row[3] > stack[-1][3]:
        cap(row, "down")
    else:
        cap(stack[-1], "up")
    profile(row)
    stack.append(row)
    bottom = height
cap(stack[-1], "up")
cube("Hanging pearl", 7.81, 8, 18.53, 18.94, .239, .239)
cube("Drop", 7.81, 8, 18.94, 19.08, .125, .125, INK)
# A pierced gold loop carrying a short twin silk cord, finished in a jade bead.
cube("Left knot", 7.77, 8, -2.49, -1.90, .067, .075, GOLD)
cube("Right knot", 8.23, 8, -2.49, -1.90, .067, .075, GOLD)
cube("Bar", 8, 8, -2.63, -2.49, .298, .075, GOLD)
cube("Thread", 8, 7.99, -3.00, -2.63, .11, .118, RED)
cube("Jade bead", 8, 8, -3.44, -3.00, .24, .24, JADE, 45)
cube("Tie", 8, 8, -3.56, -3.44, .14, .14, GOLD)
cube("Red knot", 8, 8, -3.78, -3.56, .13, .13, RED)


def pose(rotation, translation, scale):
    return {"rotation": rotation, "translation": translation, "scale": [scale] * 3}


first = pose([-12, -22, 22], [1.98, 2.52, -2.35], .82)
third = pose([0, -57, -58], [.45, 1.3, 1.75], .76)
model = {
    "gui_light": "front",
    "textures": {"lacquer": "abovethememe:item/brush_lacquer", "pearl": "abovethememe:item/brush_pearl",
                 "particle": "abovethememe:item/author_brush"},
    "display": {"firstperson_righthand": first, "firstperson_lefthand": first,
                "thirdperson_righthand": third, "thirdperson_lefthand": third,
                "gui": pose([0, 12, -45], [0, 0, 0], .94),
                "fixed": pose([0, 180, -44], [0, 0, 0], .90),
                "ground": pose([0, 0, -70], [0, 2.0, 0], .48),
                "head": pose([0, 0, 43], [0, 11, 0], .63)},
    "elements": parts,
}
model["display"]["gui"]["scale"] = [1.34, .925, 1.34]
# Keep each element on a single line, so a small change remains reviewable.
data = json.dumps(model, indent=2).split('  "elements":')[0]
data += '  "elements": [\n' + ',\n'.join("    " + json.dumps(p, separators=(",", ":")) for p in parts) + '\n  ]\n}\n'
(ASSETS / "models/item/author_brush.json").write_text(data, "utf-8", newline="\n")
print(f"Author brush: {len(parts)} elements, {sum(len(p['faces']) for p in parts)} quads.")

# The world-space writing pass only accepts POSITION_COLOR. Derive its tapered bands
# from the exact same dimensions and pigments instead of hand-maintaining a second brush.
def tint(uv):
    return (uv[0] + uv[1]) // 2


shape = [
    (19.08, 0, 0x211020, -.19), (18.99, .239, 0xE74730, -.19),
    (18.66, .239, 0x351726, -.19), (18.53, .04, 0x110F1A, -.19),
]
for _, lo, hi, r, uv, dx in reversed(stack):
    y = tint(uv)
    color = {RED: 0xD44229, GOLD: 0xEFB667, INK: 0x211522, JADE: 0x81D3BD}.get(uv)
    if color is None:
        color = int.from_bytes(bytes(pigment(2, y)[:3]), "big")
    shape += [(hi, r, color, dx), (lo, r, color, dx)]
shape.extend([(-1.90, .14, 0xEEAC56, 0), (-2.6, .15, 0xBE602B, 0),
              (-2.66, .13, 0xD83226, 0), (-2.97, .11, 0xBD221D, 0),
              (-3.05, .245, 0x83C7AC, 0), (-3.40, .23, 0x267262, 0),
              (-3.46, .14, 0xE7A44F, 0), (-3.78, .10, 0xC62E23, 0), (-3.78, 0, 0x981912, 0)])
code = """package com.abovethememe.client.vfx;

// Generated from the held model by tools/author_brush.py.
public record BrushProfile(float y, float radius, int color, float offset) {
    public static int size() { return BANDS.length; }
    public static BrushProfile get(int index) { return BANDS[index]; }
    static final BrushProfile[] BANDS = {
"""
for y, radius, rgb, x in shape:
    code += f"        new BrushProfile({y:g}f, {radius:g}f, 0x{rgb:06X}, {x:g}f),\n"
code += "    };\n}\n"
(ASSETS.parents[2] / "java/com/abovethememe/client/vfx/BrushProfile.java").write_text(code, "utf-8", newline="\n")
