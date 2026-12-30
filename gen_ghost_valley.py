"""The Ghost Valley: a chasm ringed by its own cliffs, the ribcage altar, the bone fortress, and the horrors in it.

gen_assets.py calls build(). Run on its own to write only these files (their words are merged into en_us.json).
The whole valley is laid out as one, then cut into pieces that do not overlap; the boxes must match
SectCourt.layout().
"""
import json, math, random
from pathlib import Path
from PIL import Image

from gen_thunder_court import Piece

ID = "immortalpath"
AIR = "air"
TOP, BOTTOM, HALF = 46, -18, 57

BONE, BONE_X = "bone_block", "bone_block[axis=x]"
CALCITE, OBSIDIAN, CRYING = "calcite", "obsidian", "crying_obsidian"
BRICK, CRACKED, TILE, CTILE = "deepslate_bricks", "cracked_deepslate_bricks", "deepslate_tiles", "cracked_deepslate_tiles"
BASALT, BLACK, CBLACK = "polished_basalt[axis=y]", "polished_blackstone_bricks", "cracked_polished_blackstone_bricks"
RED, STEM = "red_nether_bricks", "stripped_mangrove_log[axis=y]"
WALL = "polished_blackstone_brick_wall"
RUNE = f"{ID}:blood_rune"
JADE, CRIMSON = f"{ID}:jade_ghost_lantern", f"{ID}:crimson_ghost_lantern"
CORPSE = f"{ID}:shrouded_corpse"
CHAIN = "chain[axis=y]"
FACINGS = ("south", "west", "north", "east")


def face(facing):
    return f"{ID}:wailing_face[facing={facing}]"


def talisman(facing):
    return f"{ID}:blood_talisman[facing={facing}]"


def skulls(rnd):
    return f"{ID}:skull_pile[facing={rnd.choice(FACINGS)}]"


def stairs(kind, facing, half="bottom"):
    return f"{kind}_stairs[facing={facing},half={half}]"


def noise(x, z, seed=0):
    """Smooth, repeatable unevenness in -1..1."""
    return (math.sin(x * 0.23 + seed) + math.sin(z * 0.19 + seed * 2) + math.sin((x + z) * 0.11 + seed * 3)
            + math.sin((x - z) * 0.37 + seed * 5)) / 4


def rock_block(rnd, y):
    band = (y + 64) // 4 % 3
    pick = rnd.random()
    if pick < 0.06:
        return "cobbled_deepslate"
    if pick < 0.09:
        return "moss_block" if y > -6 else "sculk"
    return ("deepslate", "tuff", "deepslate" if pick < 0.7 else "blackstone")[band]


# ---- the canyon ----

def wall_start(x, z):
    """How far from the middle the cliff begins on this column's bearing."""
    return 44 + 4 * noise(x * 1.6, z * 1.6, 2)


def reach(x, z):
    return 0.7 * max(abs(x), abs(z)) + 0.3 * math.hypot(x, z)


def in_pass(x, z):
    return z > 36 and abs(x) <= 4


def wall_height(x, z):
    depth = reach(x, z) - wall_start(x, z)
    h = 24 + 9 * noise(x, z, 7) + 4 * noise(x * 3, z * 3, 1)
    if z < -30:
        h += 12
    # ragged teeth along the inner lip, falling away outside so it meets the land
    h *= min(1.0, 0.55 + depth * 0.16)
    outer = max(abs(x), abs(z))
    if outer > 50:
        h *= max(0.25, 1 - (outer - 50) * 0.11)
    return int(h)


def canyon(p):
    rnd = random.Random(1)
    for x in range(-HALF, HALF + 1):
        for z in range(-HALF, HALF + 1):
            if reach(x, z) >= wall_start(x, z):
                top = wall_height(x, z)
                if in_pass(x, z):
                    top = 8
                    p.box(x, 9, z, x, 30, z, AIR)
                for y in range(BOTTOM, top + 1):
                    p.set(x, y, z, rock_block(rnd, y))
            else:
                p.box(x, -15, z, x, 30, z, AIR)
                p.set(x, -18, z, "deepslate")
                p.set(x, -17, z, "deepslate")
                p.set(x, -16, z, "soul_soil" if rnd.random() < 0.8 else "gravel")
                pick = rnd.random()
                if pick < 0.025:
                    p.set(x, -15, z, skulls(rnd))
                elif pick < 0.031:
                    # something's ribs, half sunk and leaning
                    lean = rnd.choice((-1, 1))
                    for d, along in enumerate((0, 0, 1, 2)):
                        p.set(x + lean * along, -15 + d, z, BONE)
                elif pick < 0.036:
                    p.set(x, -15, z, BONE_X)
                elif pick < 0.04:
                    p.set(x, -15, z, "soul_lantern")


def inward(x, z):
    """The way a thing on the cliff at x, z looks to see the altar."""
    if abs(x) > abs(z):
        return "west" if x > 0 else "east"
    return "north" if z > 0 else "south"


def facing_side(facing):
    """The side of a cell that touches the wall behind something that faces this way."""
    return {"west": "east", "east": "west", "north": "south", "south": "north"}[facing]


def cliff_horrors(p):
    """Faces screaming out of the rock, talismans, chains, cobwebs."""
    rnd = random.Random(2)
    step = {"west": (-1, 0), "east": (1, 0), "north": (0, -1), "south": (0, 1)}
    lips = []
    for (x, y, z), block in list(p.blocks.items()):
        if block == AIR or reach(x, z) < wall_start(x, z) or y < -12 or y > 30:
            continue
        facing = inward(x, z)
        dx, dz = step[facing]
        if p.blocks.get((x + dx, y, z + dz)) == AIR:
            lips.append((x, y, z, facing, dx, dz))
    lips.sort()
    for x, y, z, facing, dx, dz in lips:
        pick = rnd.random()
        if pick < 0.014:
            p.set(x, y, z, face(facing))
        elif pick < 0.021:
            p.set(x + dx, y, z + dz, talisman(facing))
        elif pick < 0.027 and y > 4:
            for d in range(rnd.randint(2, 9)):
                p.set(x + dx, y - d, z + dz, CHAIN)
        elif pick < 0.045:
            p.set(x + dx, y, z + dz, "cobweb")
        elif pick < 0.06:
            p.set(x + dx, y, z + dz, f"glow_lichen[{facing_side(facing)}=true]")


# ---- furniture of dread ----

def tree(p, x, y, z, lean, rnd):
    """A withered plum: pale, bare, and reaching."""
    wood = "stripped_birch_wood[axis=y]"
    cx, cz = x, z
    height = rnd.randint(4, 6)
    for i in range(height):
        p.set(cx, y + i, cz, wood)
        if i == 2:
            cx += lean
    for dx, dz, at in ((1, 0, height - 1), (-1, 0, height - 2), (0, 1, height - 3), (0, -1, height - 1)):
        bx, bz, by = cx, cz, y + at
        for i in range(rnd.randint(2, 4)):
            bx, bz = bx + dx, bz + dz
            by += i % 2
            p.set(bx, by, bz, "birch_fence")
        if rnd.random() < 0.4:
            p.set(bx, by - 1, bz, CHAIN)
            p.set(bx, by - 2, bz, rnd.choice((JADE, CRIMSON)))


def lantern_post(p, x, y, z, light, toward):
    """A crooked post whose lantern hangs out over the way. y is the floor."""
    p.box(x, y + 1, z, x, y + 4, z, "dark_oak_fence")
    dx, dz = toward
    p.set(x + dx, y + 4, z + dz, "dark_oak_fence")
    p.set(x + dx, y + 3, z + dz, light)


def hang(p, x, y, z, chain, what=CORPSE):
    """Something on a chain below the block at y."""
    for i in range(1, chain + 1):
        p.set(x, y - i, z, CHAIN)
    p.set(x, y - chain - 1, z, what)


def pillar_of_rock(p, cx, cz, rx, rz, top, seed):
    """Stone standing out of the chasm, pinched at the waist."""
    rnd = random.Random(seed)
    for y in range(-15, top):
        t = (y + 15) / max(1, top + 15)
        waist = 1 - 0.34 * math.sin(math.pi * min(1, t * 1.1))
        for x in range(cx - rx - 1, cx + rx + 2):
            for z in range(cz - rz - 1, cz + rz + 2):
                if math.hypot((x - cx) / (rx * waist + 0.5), (z - cz) / (rz * waist + 0.5)) <= 1 + 0.08 * noise(x * 4, z * 4, y):
                    p.set(x, y, z, rock_block(rnd, y))


def roof(p, cx, cz, rx, rz, y):
    """Black tiles, eaves sweeping up into bone at the corners."""
    for x in range(cx - rx - 1, cx + rx + 2):
        for z in range(cz - rz - 1, cz + rz + 2):
            ex, ez = abs(x - cx) == rx + 1, abs(z - cz) == rz + 1
            if ex or ez:
                facing = ("east" if x < cx else "west") if ex else ("south" if z < cz else "north")
                p.set(x, y, z, stairs("deepslate_tile", facing))
            else:
                p.set(x, y, z, "dark_oak_planks")
    for sx in (-1, 1):
        for sz in (-1, 1):
            ex, ez = cx + sx * (rx + 1), cz + sz * (rz + 1)
            p.set(ex, y + 1, ez, "deepslate_tiles")
            p.set(ex + sx, y + 2, ez + sz, BONE)
            p.set(ex + sx, y + 3, ez + sz, "end_rod[facing=up]")
    level, a, b = y + 1, rx - 1, rz - 1
    while a >= 1 and b >= 1:
        for x in range(cx - a, cx + a + 1):
            for z in range(cz - b, cz + b + 1):
                p.set(x, level, z, TILE if (x + z) % 5 else CTILE)
        level, a, b = level + 1, a - 2, b - 2
    ridge = max(1, a + 1)
    p.box(cx - ridge, level, cz, cx + ridge, level, cz, "polished_blackstone")
    for sx in (-1, 1):
        p.set(cx + sx * ridge, level + 1, cz, BONE)


def storey(p, cx, cz, rx, rz, y, height, open_south=True):
    for x in range(cx - rx, cx + rx + 1):
        for z in range(cz - rz, cz + rz + 1):
            edge_x, edge_z = abs(x - cx) == rx, abs(z - cz) == rz
            if not edge_x and not edge_z:
                continue
            along = x - cx if edge_z else z - cz
            column = along % 4 == 0 or (edge_x and edge_z)
            for h in range(height):
                block = STEM if column else (BLACK if h in (0, height - 1) else TILE)
                if not column and 1 <= h <= height - 2 and along % 4 == 2:
                    block = "iron_bars" if h < height - 2 else "red_stained_glass"
                if open_south and z == cz + rz and abs(x - cx) <= 2 and h < min(5, height - 1):
                    block = AIR
                p.set(x, y + h, z, block)


# ---- the arena ----

def arena_floor(x, z, rnd):
    r = math.hypot(x, z)
    a = math.degrees(math.atan2(z, x)) % 45
    if 6.5 <= r < 7.5 or 11.5 <= r < 12.5 and int(math.degrees(math.atan2(z, x)) // 9) % 2 == 0:
        return RUNE
    if 4 <= r < 17 and min(a, 45 - a) * r < 24 and int(r) % 3 != 2:
        return RED if r < 11 else "nether_bricks"
    if 14.5 <= r < 15.5 or 18.5 <= r:
        return BLACK if rnd.random() < 0.75 else CBLACK
    pick = rnd.random()
    return CTILE if pick < 0.14 else "obsidian" if pick < 0.17 else TILE


def rib(p, angle, rnd):
    """A giant rib rising from the rim and curving in over the fight, well above head height."""
    a = math.radians(angle)
    previous = None
    for i in range(61):
        t = i / 60
        r = 20 + 1.4 * math.sin(math.pi * t) - 4.6 * t * t
        y = 1 + 13 * t
        at = (math.floor(r * math.cos(a) + 0.5), math.floor(y + 0.5), math.floor(r * math.sin(a) + 0.5))
        if at == previous:
            continue
        previous = at
        p.set(*at, BONE if t < 0.82 else CALCITE)
        if t < 0.35:
            # thick at the root
            p.set(at[0] + (1 if math.cos(a) > 0 else -1), at[1], at[2], BONE)
            p.set(at[0], at[1], at[2] + (1 if math.sin(a) > 0 else -1), BONE)
    tip = previous
    p.set(tip[0], tip[1] + 1, tip[2], "end_rod[facing=up]")
    if rnd.random() < 0.45:
        hang(p, tip[0], tip[1], tip[2], rnd.randint(1, 3), rnd.choice((CRIMSON, JADE, CORPSE)))


def arena(p):
    rnd = random.Random(3)
    pillar_of_rock(p, 0, 0, 21, 21, 0, 4)
    for x in range(-22, 23):
        for z in range(-22, 23):
            r = math.hypot(x, z)
            if r > 20.6:
                continue
            p.set(x, -1, z, BLACK)
            p.set(x, 0, z, arena_floor(x, z, rnd))
            if r > 19.4:
                opening = abs(x) <= 4 or z > -8 and abs(z) <= 3
                if not opening:
                    p.set(x, 1, z, WALL)
    # skulls banked against the rim, outside the fighting ground
    for i in range(160):
        a = rnd.uniform(0, math.tau)
        x, z = round(18.9 * math.cos(a)), round(18.9 * math.sin(a))
        if not (abs(x) <= 4 or abs(z) <= 3):
            p.set(x, 1, z, skulls(rnd))
    for angle in (22, 37, 52, 67, 113, 128, 143, 158, 197, 215, 233, 250, 290, 307, 325, 343):
        rib(p, angle, rnd)

    # the revival altar: a low dais, a ring of runes, four black obelisks
    for x in range(-5, 6):
        for z in range(-5, 6):
            r = math.hypot(x, z)
            if r <= 3.6:
                p.set(x, 1, z, RUNE if 2.4 < r or r < 0.5 else CRYING if (x + z) % 2 == 0 and r < 1.6 else OBSIDIAN)
            elif r <= 4.5:
                p.set(x, 1, z, "polished_blackstone_brick_slab")
    for sx in (-1, 1):
        for sz in (-1, 1):
            x, z = sx * 3, sz * 3
            p.set(x, 1, z, "chiseled_polished_blackstone")
            p.set(x, 2, z, "blackstone")
            p.set(x, 3, z, "gilded_blackstone")
            p.set(x, 4, z, "polished_blackstone_wall")
            p.set(x, 5, z, "end_rod[facing=up]")
    p.set(0, 0, 0, f"{ID}:revival_altar_anchor")

    # gateways where the bridges land
    for gx, gz, along in ((0, 21, "x"), (21, 0, "z"), (-21, 0, "z")):
        span = 4 if along == "x" else 3
        for side_of in (-span, span):
            x, z = (side_of, gz) if along == "x" else (gx, side_of)
            p.box(x, 1, z, x, 6, z, STEM)
            p.set(x, 1, z, "polished_blackstone")
        for i in range(-span - 1, span + 2):
            x, z = (i, gz) if along == "x" else (gx, i)
            p.set(x, 7, z, "dark_oak_planks")
            p.set(x, 8, z, "deepslate_tile_slab")
        for side_of in (-span + 1, span - 1):
            x, z = (side_of, gz) if along == "x" else (gx, side_of)
            p.set(x, 6, z, CRIMSON)


# ---- the ways in ----

def way(p, x0, x1, z, y, rnd):
    """One cross-section of a path running north and south."""
    for x in range(x0, x1 + 1):
        p.set(x, y, z, CTILE if rnd.random() < 0.3 else TILE)
        p.box(x, y + 1, z, x, y + 7, z, AIR)


def south_bridge(p):
    rnd = random.Random(5)
    for z in range(21, 41):
        way(p, -3, 3, z, 0, rnd)
        # an arch beneath
        sag = abs(z - 30.5) / 10
        for d in range(1, 2 + int(5 * sag * sag)):
            p.box(-3, -d, z, 3, -d, z, BRICK if rnd.random() < 0.75 else CRACKED)
        for x in (-4, 4):
            p.set(x, 0, z, BLACK)
            p.set(x, 1, z, WALL)
    for i, z in enumerate(range(24, 41, 5)):
        lantern_post(p, -4, 0, z, JADE if i % 2 else CRIMSON, (1, 0))
        lantern_post(p, 4, 0, z, CRIMSON if i % 2 else JADE, (-1, 0))
    for x, z, chain in ((-5, 26, 4), (-5, 31, 2), (-5, 35, 6), (5, 29, 4)):
        p.set(x, 0, z, "dark_oak_planks")
        hang(p, x, 0, z, chain)
    # the stair up to the valley gate
    for z in range(41, 49):
        y = z - 40
        way(p, -3, 3, z, y - 1, rnd)
        for x in range(-3, 4):
            p.set(x, y, z, stairs("deepslate_brick", "south"))
            p.box(x, -15, z, x, y - 2, z, rock_block(rnd, y))
        for x in (-4, 4):
            p.box(x, -15, z, x, y, z, rock_block(rnd, y))
            p.set(x, y + 1, z, WALL)
    for z in range(49, HALF + 1):
        way(p, -3, 3, z, 8, rnd)
        for x in (-4, 4):
            p.set(x, 8, z, BLACK)
            p.set(x, 9, z, WALL)
    for i, z in enumerate((51, 56)):
        lantern_post(p, -4, 8, z, JADE if i else CRIMSON, (1, 0))
        lantern_post(p, 4, 8, z, CRIMSON if i else JADE, (-1, 0))
    valley_gate(p, 48, 8)


def valley_gate(p, z, y):
    """Two horned pillars of bone, a lintel hung with the last visitors."""
    rnd = random.Random(6)
    for sx in (-1, 1):
        x = sx * 6
        p.box(x - 1, y - 2, z - 1, x + 1, y, z + 1, BLACK)
        p.box(x, y + 1, z, x, y + 11, z, BONE)
        p.box(x - sx, y + 1, z, x - sx, y + 5, z, BONE)
        for i, (out, up) in enumerate(((1, 11), (2, 12), (3, 13), (3, 14), (4, 15), (4, 16))):
            p.set(x + sx * out, y + up, z, BONE if i < 4 else CALCITE)
            p.set(x + sx * out, y + up - 1, z, BONE if i < 4 else CALCITE)
        p.set(x, y + 9, z + 1, face("south"))
        p.set(x, y + 5, z + 1, talisman("south"))
        for d in range(1, 4):
            p.set(x + sx * d, y + 1, z + 1, skulls(rnd))
    p.box(-5, y + 9, z, 5, y + 9, z, "stripped_dark_oak_log[axis=x]")
    p.box(-6, y + 12, z, 6, y + 12, z, BONE_X)
    roof(p, 0, z, 4, 1, y + 13)
    p.set(0, y + 11, z, face("south"))
    for x, chain in ((-4, 1), (-2, 0), (2, 0), (4, 1)):
        hang(p, x, y + 9, z, chain, CRIMSON if abs(x) == 2 else JADE)


def side(p, sx):
    """A bridge east or west to a ledge: a bone-lantern pavilion, gallows, and a tower above."""
    rnd = random.Random(10 + sx)
    for d in range(21, 35):
        for z in range(-2, 3):
            p.set(sx * d, 0, z, CTILE if rnd.random() < 0.3 else TILE)
            p.box(sx * d, 1, z, sx * d, 6, z, AIR)
        sag = abs(d - 27.5) / 7
        for depth in range(1, 2 + int(4 * sag * sag)):
            p.box(sx * d, -depth, -2, sx * d, -depth, 2, BRICK if rnd.random() < 0.75 else CRACKED)
        for z in (-3, 3):
            p.set(sx * d, 0, z, BLACK)
            p.set(sx * d, 1, z, WALL)
    for i, d in enumerate((24, 30)):
        lantern_post(p, sx * d, 0, -3, JADE if i else CRIMSON, (0, 1))
        lantern_post(p, sx * d, 0, 3, CRIMSON if i else JADE, (0, -1))
    p.set(sx * 27, 0, -4, "dark_oak_planks")
    hang(p, sx * 27, 0, -4, 3)

    pillar_of_rock(p, sx * 41, 0, 7, 13, 0, 20 + sx)
    for d in range(34, 46):
        for z in range(-13, 14):
            if math.hypot((d - 41) / 7.5, z / 13.5) <= 1 or d >= 41:
                p.set(sx * d, 0, z, CTILE if rnd.random() < 0.3 else TILE)
                p.set(sx * d, -1, z, "deepslate")
                p.box(sx * d, 1, z, sx * d, 8, z, AIR)
    # the pavilion, and what is kept in it
    for d in (36, 42):
        for z in (-9, -4):
            p.box(sx * d, 1, z, sx * d, 5, z, BONE)
    roof(p, sx * 39, -6, 3, 3, 6)
    hang(p, sx * 39, 6, -6, 1, JADE)
    p.set(sx * 39, 1, -8, "soul_campfire[lit=true]")
    for dx, dz in ((-1, -1), (1, -1), (-1, 0), (1, 0), (0, 1), (-1, 1)):
        p.set(sx * 39 + dx, 1, -7 + dz, skulls(rnd))
    # gallows
    for z in (6, 10):
        p.box(sx * 40, 1, z, sx * 40, 7, z, "dark_oak_log[axis=y]")
        for d in (37, 38, 39):
            p.set(sx * d, 7, z, "dark_oak_fence")
        hang(p, sx * 37, 7, z, 1)
    for d, z in ((36, 3), (43, 11), (43, -12), (35, -3), (36, 12)):
        p.set(sx * d, 1, z, skulls(rnd))
    tree(p, sx * 35, 1, 9, -sx, rnd)
    tree(p, sx * 37, 1, -11, -sx, rnd)
    # the tower above, on a shelf of the cliff, and the stair to it
    for y in range(1, 13):
        p.box(sx * 45, y, -5, sx * 50, y, 5, rock_block(rnd, y))
    for i in range(12):
        z = 14 - i
        p.box(sx * 43, i + 1, z, sx * 45, i + 7, z, AIR)
        for d in (43, 44):
            p.box(sx * d, 1, z, sx * d, i, z, "deepslate")
            p.set(sx * d, i + 1, z, stairs("deepslate_brick", "north"))
    p.box(sx * 43, 12, -5, sx * 50, 12, 3, TILE)
    p.box(sx * 43, 13, -5, sx * 50, 19, 3, AIR)
    storey(p, sx * 47, 0, 3, 3, 13, 5)
    roof(p, sx * 47, 0, 4, 4, 18)
    storey(p, sx * 47, 0, 2, 2, 20, 4, open_south=False)
    roof(p, sx * 47, 0, 3, 3, 24)
    for z in (-4, 4):
        hang(p, sx * 43, 18, z, 1, CRIMSON)

    # the falls: blood to the west, black water to the east
    liquid = "red_stained_glass" if sx < 0 else "blue_stained_glass"
    for z in range(-20, -15):
        d = 30
        while d <= HALF and reach(sx * d, z) < wall_start(sx * d, z):
            d += 1
        p.box(sx * (d - 1), -15, z, sx * (d - 1), 16, z, liquid)
        p.box(sx * d, 17, z, sx * min(HALF, d + 2), 19, z, AIR)
        p.box(sx * d, 16, z, sx * min(HALF, d + 2), 16, z, liquid)


# ---- the fortress ----

def great_skull(p, cz, y):
    """Over the door, something that was once very large looks down at the altar."""
    rnd = random.Random(8)
    for x in range(-7, 8):
        for h in range(0, 11):
            # a dome above, narrowing to the jaws
            wide = 6.6 * math.sqrt(max(0.0, 1 - ((h - 6) / 5.2) ** 2)) if h >= 4 else 3.6 - (3 - h) * 0.2
            if abs(x) > wide:
                continue
            block = BONE if rnd.random() < 0.8 else CALCITE
            p.set(x, y + h, cz, block)
            p.set(x, y + h, cz - 1, block)
            p.set(x, y + h, cz + 1, block if abs(x) < wide - 1.5 and h >= 4 else AIR)
    for sx in (-1, 1):
        for x, h in ((2, 6), (3, 6), (4, 6), (2, 5), (3, 5), (3, 7), (4, 7)):
            p.set(sx * x, y + h, cz + 1, AIR)
            p.set(sx * x, y + h, cz, "black_concrete")
        p.set(sx * 3, y + 6, cz, RUNE)
        # horns
        for i, (out, up) in enumerate(((6, 8), (7, 9), (8, 9), (9, 10), (10, 11), (10, 12), (11, 13), (11, 14), (11, 15))):
            p.set(sx * out, y + up, cz, BONE if i < 6 else CALCITE)
            if i < 6:
                p.set(sx * out, y + up - 1, cz, BONE)
    p.set(0, y + 4, cz + 1, "black_concrete")
    p.set(0, y + 3, cz + 1, "black_concrete")
    for x in (-3, -1, 1, 3):
        p.set(x, y, cz + 2, "pointed_dripstone[vertical_direction=down]")
        p.set(x, y + 1, cz + 2, CALCITE)


def fortress(p):
    rnd = random.Random(9)
    # the stair from the altar ground up to the terrace
    for i, z in enumerate(range(-22, -32, -1)):
        y = i + 1
        for x in range(-4, 5):
            p.box(x, -15 if z < -22 else y - 1, z, x, y - 1, z, BRICK if rnd.random() < 0.8 else CRACKED)
            p.set(x, y, z, stairs("deepslate_brick", "north"))
            p.box(x, y + 1, z, x, y + 8, z, AIR)
        for x in (-5, 5):
            p.box(x, -15, z, x, y, z, BLACK)
            p.set(x, y + 1, z, WALL)
    # the bulwark out of the chasm
    for x in range(-22, 23):
        for z in range(-48, -31):
            for y in range(-15, 11):
                edge = z == -32 or abs(x) == 22
                block = BASALT if edge and x % 6 == 0 else (BRICK if rnd.random() < 0.8 else CRACKED)
                p.set(x, y, z, block)
            p.set(x, 10, z, TILE if rnd.random() < 0.75 else CTILE)
    for x in range(-19, 20, 6):
        p.set(x, 4, -32, face("south"))
        p.set(x, 7, -31, talisman("south"))
        p.set(x + 3, 10, -31, "dark_oak_planks")
        hang(p, x + 3, 10, -31, rnd.randint(1, 5))
    for x in range(-22, 23):
        if abs(x) > 5:
            p.set(x, 11, -32, WALL)
    # the palace
    storey(p, 0, -41, 9, 5, 11, 8)
    p.box(-8, 18, -45, 8, 18, -37, "dark_oak_planks")
    roof(p, 0, -41, 10, 6, 19)
    for sx in (-1, 1):
        storey(p, sx * 15, -40, 4, 4, 11, 6)
        roof(p, sx * 15, -40, 5, 5, 17)
        storey(p, sx * 15, -40, 3, 3, 19, 4, open_south=False)
        roof(p, sx * 15, -40, 4, 4, 23)
        for z in (-36, -34):
            hang(p, sx * 10, 19, z, 2, CRIMSON)
    storey(p, 0, -42, 6, 3, 23, 5, open_south=False)
    roof(p, 0, -42, 7, 4, 28)
    great_skull(p, -36, 21)
    # inside: a bone seat, and the ones who did not leave
    p.box(-1, 11, -45, 1, 11, -44, BONE_X)
    p.box(-2, 12, -45, -2, 15, -45, BONE)
    p.box(2, 12, -45, 2, 15, -45, BONE)
    p.set(0, 12, -45, "skeleton_skull[rotation=0]")
    for x, z in ((-6, -43), (6, -43), (-4, -39), (4, -39)):
        hang(p, x, 18, z, 2)
    for x in (-3, 3):
        p.set(x, 11, -44, "soul_campfire[lit=true]")
    for x, z in ((-7, -45), (7, -45), (-7, -38), (7, -38), (-5, -45), (5, -45)):
        p.set(x, 11, z, skulls(rnd))
    # horned pillars at the head of the stair
    for sx in (-1, 1):
        x = sx * 7
        p.box(x - 1, 11, -34, x + 1, 11, -32, BLACK)
        p.box(x, 12, -33, x, 24, -33, BONE)
        p.box(x + sx, 12, -33, x + sx, 19, -33, BONE)
        for h in (15, 19, 23):
            p.set(x, h, -32, face("south"))
        for out, up in ((1, 24), (1, 25), (2, 26), (3, 26), (4, 27), (4, 28), (4, 29), (3, 30)):
            p.set(x + sx * out, up, -33, BONE if up < 28 else CALCITE)
        for out, up in ((-1, 22), (-2, 23), (-2, 24), (-2, 25)):
            p.set(x + sx * out, up, -33, CALCITE)
        # great tusks along the flanks
        for i in range(34):
            t = i / 33
            p.set(sx * round(19 + 4 * math.sin(math.pi * t * 0.8) - 5 * t * t), round(11 + 17 * t), -33,
                  BONE if t < 0.8 else CALCITE)
    tree(p, -20, 11, -44, 1, rnd)
    tree(p, 20, 11, -44, -1, rnd)


# ---- the winding approach outside the walls ----

def stair():
    """One flight: eight down southward, from the piece's middle top."""
    rnd = random.Random(12)
    p = Piece((-4, -11, 0), (4, 6, 7))
    for i in range(8):
        y = -i - 1
        for x in range(-3, 4):
            p.set(x, y, i, stairs("deepslate_brick", "north"))
            p.set(x, y - 1, i, BRICK if rnd.random() < 0.7 else CRACKED)
            p.box(x, y + 1, i, x, y + 6, i, AIR)
        p.set(-1 if i % 3 else 1, y - 2, i, "cobbled_deepslate")
        for x in (-4, 4):
            p.set(x, y, i, BLACK)
            p.set(x, y + 1, i, WALL)
    for x, light in ((-4, CRIMSON), (4, JADE)):
        p.box(x, -2, 2, x, 0, 2, WALL)
        p.set(x, 1, 2, light)
    p.set(-4, -5, 6, "skeleton_skull[rotation=4]")
    return p


def world():
    p = Piece((-HALF, BOTTOM, -HALF), (HALF, TOP, HALF))
    canyon(p)
    cliff_horrors(p)
    fortress(p)
    south_bridge(p)
    side(p, -1)
    side(p, 1)
    arena(p)
    return p


# Low and high corners (x, z), as SectCourt.layout() has them.
CUTS = {
    "ghost_altar_arena": ((-23, -23), (23, 23)),
    "ghost_fortress_hall": ((-23, -57), (23, -24)),
    "ghost_bridge_path": ((-23, 24), (23, 57)),
    "ghost_side_shrine_west": ((-57, -23), (-24, 23)),
    "ghost_side_shrine_east": ((24, -23), (57, 23)),
    "ghost_cliff_northwest": ((-57, -57), (-24, -24)),
    "ghost_cliff_northeast": ((24, -57), (57, -24)),
    "ghost_cliff_southwest": ((-57, 24), (-24, 57)),
    "ghost_cliff_southeast": ((24, 24), (57, 57)),
}


def pieces():
    whole = world()
    cut = {}
    for name, ((x0, z0), (x1, z1)) in CUTS.items():
        part = Piece((x0, BOTTOM, z0), (x1, TOP, z1))
        for (x, y, z), block in whole.blocks.items():
            part.set(x, y, z, block)
        cut[name] = part
    cut["ghost_stair"] = stair()
    return cut


# ---- textures and models of the horrors ----

def image(base, grain, seed, size=16):
    rnd = random.Random(seed)
    img = Image.new("RGBA", (size, size))
    for x in range(size):
        for y in range(size):
            d = rnd.randint(-grain, grain)
            img.putpixel((x, y), tuple(max(0, min(255, c + d)) for c in base) + (255,))
    return img


def paint(img, rows, colours, at=(0, 0)):
    for y, row in enumerate(rows):
        for x, key in enumerate(row):
            if key in colours and x + at[0] < img.width and y + at[1] < img.height:
                img.putpixel((x + at[0], y + at[1]), colours[key])


SOCKET, DARK, RED_EYE = (6, 4, 6, 255), (22, 16, 18, 255), (255, 40, 30, 255)


def textures(A, png):
    bone = image((212, 204, 178), 14, 1)
    skull = image((212, 204, 178), 14, 2)
    paint(skull, ["...c............",
                  "....c...........",
                  "................",
                  "..ssss....ssss..",
                  ".sssss....sssss.",
                  ".ssrss....ssrss.",
                  "..sss......sss..",
                  ".......ss.......",
                  "......ssss......",
                  "................",
                  "...tdtdtdtdtd...",
                  "...dtdtdtdtdt..."],
          {"s": SOCKET, "r": (150, 30, 20, 255), "c": DARK, "t": (232, 226, 205, 255), "d": DARK}, (0, 2))
    png(A / "textures/block/ghost_bone.png", bone)
    png(A / "textures/block/ghost_skull.png", skull)

    stone = image((52, 52, 58), 9, 3)
    scream = stone.copy()
    paint(scream, ["....dddddddd....",
                   "..dd........dd..",
                   ".d..ss....ss..d.",
                   ".d.ssss..ssss.d.",
                   ".d.ssss..ssss.d.",
                   ".d..ss.dd.ss..d.",
                   ".d..b..dd..b..d.",
                   ".d..b..ss..b..d.",
                   ".d....ssss....d.",
                   ".d...ssssss...d.",
                   "..d..ssssss..d..",
                   "..d..ssssss..d..",
                   "...d..ssss..d...",
                   "....d..ss..d....",
                   ".....dddddd....."],
          {"d": (30, 28, 32, 255), "s": SOCKET, "b": (120, 14, 16, 255)})
    png(A / "textures/block/wailing_face.png", scream)
    png(A / "textures/block/wailing_side.png", stone)
    eyes = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for x, y in ((4, 3), (5, 3), (4, 4), (11, 3), (10, 3), (11, 4)):
        eyes.putpixel((x, y), RED_EYE)
    png(A / "textures/block/wailing_eyes.png", eyes)

    cloth = image((150, 140, 122), 16, 4)
    rnd = random.Random(5)
    for _ in range(3):
        x, y = rnd.randrange(16), rnd.randrange(16)
        for _ in range(16):
            x, y = max(0, min(15, x + rnd.randint(-1, 1))), max(0, min(15, y + rnd.randint(0, 1)))
            cloth.putpixel((x, y), (98, 20, 18, 255))
    for y in (2, 7, 12):
        for x in range(16):
            cloth.putpixel((x, y + (x // 6) % 2), (96, 86, 70, 255))
    png(A / "textures/block/shroud.png", cloth)
    dead = cloth.copy()
    paint(dead, ["..ss....ss..", "..ss....ss..", "............", "....ssss....", "....ssss....", ".....ss....."],
          {"s": (40, 24, 24, 255)}, (2, 5))
    png(A / "textures/block/shroud_face.png", dead)
    png(A / "textures/block/ghost_iron.png", image((44, 44, 50), 10, 6))

    for name, base, glow in (("jade", (150, 236, 190), (30, 90, 66, 255)), ("crimson", (236, 60, 56), (70, 4, 8, 255))):
        paper = image(base, 12, 7)
        for x in range(0, 16, 4):
            for y in range(16):
                r, g, b, a = paper.getpixel((x, y))
                paper.putpixel((x, y), (r * 3 // 4, g * 3 // 4, b * 3 // 4, a))
        paint(paper, ["g......g", "ggg..ggg", ".gg..gg.", "........", "gggggggg", "g.g..g.g", ".g.gg.g.", "gggggggg"],
              {"g": glow}, (4, 4))
        png(A / f"textures/block/{name}_ghost_lantern.png", paper)

    slip = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for x in range(5, 11):
        for y in range(0, 16 if x % 2 else 15):
            slip.putpixel((x, y), (214, 190, 124, 255) if y % 7 else (188, 164, 100, 255))
    paint(slip, ["rrrr", ".rr.", "r..r", "rrrr", ".r..", "rrr.", "..rr", ".rr.", "r.r.", ".rrr", "rr..", "..r."],
          {"r": (130, 10, 12, 255)}, (6, 1))
    png(A / "textures/block/blood_talisman.png", slip)

    rune = image((24, 14, 30), 8, 8)
    glyph = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    paint(glyph, ["................",
                  "..rrrr....rrrr..",
                  ".r....r..r....r.",
                  ".r.......r......",
                  ".r..rrrrrrrr..r.",
                  "....r..rr..r..r.",
                  "....r.r..r.r....",
                  ".rrrrr.rr.rrrrr.",
                  "....r.r..r.r....",
                  "....r..rr..r....",
                  ".r..rrrrrrrr..r.",
                  ".r......r.....r.",
                  ".r....r..r....r.",
                  "..rrrr....rrrr..",
                  "................"],
          {"r": (240, 30, 36, 255)})
    png(A / "textures/block/blood_rune.png", Image.alpha_composite(rune, glyph))
    png(A / "textures/block/blood_glyph.png", glyph)

    altar = image((16, 10, 22), 7, 9)
    for x in range(16):
        for y in range(16):
            r = math.hypot(x - 7.5, y - 7.5)
            if 5.6 <= r < 7 or r < 2 or (3 <= r < 4.2 and (x + y) % 3):
                altar.putpixel((x, y), (214, 20, 34, 255))
    png(A / "textures/block/revival_altar_anchor.png", altar)

    token = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    paint(token, ["....bbbbbbbb....", "...bbbbbbbbbb...", "..bbbbbbbbbbbb..", "..bsssbbbbsssb..", "..bsrsbbbbsrsb..",
                  "..bsssbbbbsssb..", "..bbbbbssbbbbb..", "...bbbssssbbb...", "....bbbbbbbb....", "....bsbsbsbb....",
                  "....bbbbbbbb....", "......r..r......", "......r..r......", ".....rr..rr....."],
          {"b": (220, 212, 184, 255), "s": SOCKET, "r": (170, 20, 26, 255)}, (0, 1))
    png(A / "textures/item/ghost_invitation.png", token)


def box(start, end, texture, faces=("down", "up", "north", "south", "east", "west"), light=0):
    element = {"from": start, "to": end, "faces": {f: {"texture": texture} for f in faces}}
    if light:
        element["neoforge_data"] = {"block_light": light, "sky_light": light}
    return element


def models(A, put):
    def model(name, textures_, elements, cutout=False):
        obj = {"parent": "minecraft:block/block", "textures": textures_, "elements": elements}
        if cutout:
            obj["render_type"] = "minecraft:cutout"
        put(A / f"models/block/{name}.json", obj)

    def states(name, facing):
        if facing:
            variants = {f"facing={f}": {"model": f"{ID}:block/{name}", "y": y}
                        for f, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270))}
        else:
            variants = {"": {"model": f"{ID}:block/{name}"}}
        put(A / f"blockstates/{name}.json", {"variants": variants})
        put(A / f"models/item/{name}.json", {"parent": f"{ID}:block/{name}"})

    def skull(x, y, z, size):
        head = box([x, y, z], [x + size, y + size - 1, z + size], "#bone", ("down", "up", "south", "east", "west"))
        head["faces"]["north"] = {"texture": "#skull", "uv": [0, 0, 16, 16]}
        return head

    model("skull_pile", {"bone": f"{ID}:block/ghost_bone", "skull": f"{ID}:block/ghost_skull",
                         "particle": f"{ID}:block/ghost_bone"},
          [skull(1, 0, 2, 7), skull(8.5, 0, 5, 6), skull(4, 5, 6, 6),
           box([2, 0, 11], [15, 1.5, 12.5], "#bone"), box([10, 0, 1], [11.5, 1.5, 11], "#bone")])
    states("skull_pile", True)

    for name in ("jade_ghost_lantern", "crimson_ghost_lantern"):
        model(name, {"paper": f"{ID}:block/{name}", "iron": f"{ID}:block/ghost_iron", "particle": f"{ID}:block/{name}"},
              [box([7.25, 14, 7.25], [8.75, 16, 8.75], "#iron"),
               box([5, 12.5, 5], [11, 14, 11], "#iron"),
               box([3.5, 4, 3.5], [12.5, 12.5, 12.5], "#paper", light=15),
               box([5, 2.5, 5], [11, 4, 11], "#iron"),
               box([7.5, -3, 7.5], [8.5, 2.5, 8.5], "#paper", light=12)])
        states(name, False)

    face_box = box([4.5, 4, 4.5], [11.5, 11, 11.5], "#cloth", ("down", "up", "south", "east", "west"))
    face_box["faces"]["north"] = {"texture": "#face", "uv": [0, 0, 16, 16]}
    model("shrouded_corpse", {"cloth": f"{ID}:block/shroud", "face": f"{ID}:block/shroud_face",
                              "iron": f"{ID}:block/ghost_iron", "particle": f"{ID}:block/shroud"},
          [box([7.25, 11, 7.25], [8.75, 16, 8.75], "#iron"),
           face_box,
           box([4, -6, 5.5], [12, 4, 10.5], "#cloth"),
           box([2.5, -5, 6.5], [4, 3, 9.5], "#cloth"),
           box([12, -5, 6.5], [13.5, 3, 9.5], "#cloth"),
           box([5, -13, 6], [11, -6, 10], "#cloth"),
           box([6, -16, 6.5], [10, -13, 9.5], "#cloth")])
    states("shrouded_corpse", False)

    cube = box([0, 0, 0], [16, 16, 16], "#side", ("down", "up", "south", "east", "west"))
    cube["faces"]["north"] = {"texture": "#face"}
    model("wailing_face", {"side": f"{ID}:block/wailing_side", "face": f"{ID}:block/wailing_face",
                           "eyes": f"{ID}:block/wailing_eyes", "particle": f"{ID}:block/wailing_side"},
          [cube, box([0, 0, -0.02], [16, 16, -0.02], "#eyes", ("north",), light=15)], cutout=True)
    states("wailing_face", True)

    # the slip hangs against the wall behind it: facing north, on the south side of its cell
    model("blood_talisman", {"slip": f"{ID}:block/blood_talisman", "particle": f"{ID}:block/blood_talisman"},
          [box([0, 0, 15.8], [16, 16, 15.8], "#slip", ("north", "south"))], cutout=True)
    states("blood_talisman", True)

    model("blood_rune", {"base": f"{ID}:block/blood_rune", "glyph": f"{ID}:block/blood_glyph",
                         "particle": f"{ID}:block/blood_rune"},
          [box([0, 0, 0], [16, 16, 16], "#base"),
           box([0, 16.02, 0], [16, 16.02, 16], "#glyph", ("up",), light=15)], cutout=True)
    states("blood_rune", False)

    put(A / "blockstates/revival_altar_anchor.json", {"variants": {"": {"model": f"{ID}:block/revival_altar_anchor"}}})
    put(A / "models/block/revival_altar_anchor.json",
        {"parent": "minecraft:block/cube_all", "textures": {"all": f"{ID}:block/revival_altar_anchor"}})
    put(A / "models/item/ghost_invitation.json",
        {"parent": "minecraft:item/generated", "textures": {"layer0": f"{ID}:item/ghost_invitation"}})


# ---- data and words ----

BLOCKS = ("skull_pile", "jade_ghost_lantern", "crimson_ghost_lantern", "shrouded_corpse", "wailing_face",
          "blood_talisman", "blood_rune")

LANG = {
    "block.immortalpath.revival_altar_anchor": "Revival Altar",
    "block.immortalpath.skull_pile": "Skull Pile",
    "block.immortalpath.jade_ghost_lantern": "Jade Ghost Lantern",
    "block.immortalpath.crimson_ghost_lantern": "Crimson Ghost Lantern",
    "block.immortalpath.shrouded_corpse": "Shrouded Corpse",
    "block.immortalpath.wailing_face": "Wailing Face",
    "block.immortalpath.blood_talisman": "Blood Talisman",
    "block.immortalpath.blood_rune": "Blood Rune",
    "item.immortalpath.ghost_invitation": "Bone Invitation",
    "ghost.immortalpath.intruder": "Someone warm has walked into my valley. Stay. Everyone stays.",
    "ghost.immortalpath.guest": "A guest, carrying one of my bones. Listen to a song, if you like. Do not touch the strings.",
}


def data(A, D, put, png):
    for name, piece in pieces().items():
        piece.save(D / f"structure/ghost_court/{name}.nbt")
    put(D / "worldgen/structure/ghost_court.json", {
        "type": f"{ID}:ghost_court", "step": "surface_structures", "spawn_overrides": {},
        "biomes": [f"minecraft:{b}" for b in ("dark_forest", "swamp", "mangrove_swamp", "taiga",
                                             "old_growth_birch_forest", "windswept_forest")]})
    put(D / "worldgen/structure_set/ghost_court.json", {
        "structures": [{"structure": f"{ID}:ghost_court", "weight": 1}],
        "placement": {"type": "minecraft:random_spread", "spacing": 52, "separation": 24, "salt": 661230981}})
    for name in BLOCKS:
        put(D / f"loot_table/blocks/{name}.json", {"type": "minecraft:block", "pools": [{
            "rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{ID}:{name}"}],
            "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
    textures(A, png)
    models(A, put)


def build(A, D, put, png, lang):
    data(A, D, put, png)
    lang.update(LANG)


if __name__ == "__main__":
    res = Path(__file__).parent / "src/main/resources"
    A, D = res / "assets" / ID, res / "data" / ID

    def put(path, obj):
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(json.dumps(obj, indent=2, ensure_ascii=False), encoding="utf-8")

    def png(path, img):
        path.parent.mkdir(parents=True, exist_ok=True)
        img.save(path)

    data(A, D, put, png)
    words = A / "lang/en_us.json"
    lang = json.loads(words.read_text(encoding="utf-8"))
    lang.update(LANG)
    put(words, lang)
    print("ghost valley written")
