"""The Cerulean Loom Pavilion's mountain court: its NBT pieces, worldgen data, textures and words.

gen_assets.py calls build(). Run on its own to write only these files (their words are merged into en_us.json).
Piece corners and the pillar places here must match SectCourt.java.
"""
import json, math, random
from pathlib import Path
from PIL import Image
from gen_thunder_court import Piece

ID = "immortalpath"
QUARTZ, SAND, BRICK, ANDESITE = "smooth_quartz", "smooth_sandstone", "stone_bricks", "polished_andesite"
DIORITE, MOSS = "polished_diorite", "moss_block"
RAIL = "stone_brick_wall"
ROOF, ROOF_TRIM, ROOF_DARK = "waxed_oxidized_cut_copper", "warped_planks", "dark_prismarine"
RED, AIR = "stripped_mangrove_log[axis=y]", "air"


def leaves(kind="spruce"):
    return f"{kind}_leaves[persistent=true]"


def pine(p, x, y, z, lean=1):
    """A gnarled pine: a trunk that bends, with flat cushions of needles."""
    for i in range(6):
        p.set(x + (lean if i > 2 else 0), y + i, z, "spruce_log[axis=y]")
    for cx, cy, r in ((x + lean, y + 6, 2), (x - lean, y + 3, 1), (x + 2 * lean, y + 4, 1)):
        for dx in range(-r, r + 1):
            for dz in range(-r, r + 1):
                if abs(dx) + abs(dz) <= r + (r > 1):
                    p.set(cx + dx, cy, z + dz, leaves())
        p.set(cx, cy + 1, z, leaves())
    p.set(x - lean, y + 2, z, "spruce_log[axis=x]")


def greenery(p, x, y, z, rnd):
    """Something growing on a ledge whose top block is at y."""
    p.set(x, y, z, MOSS)
    pick = rnd.random()
    if pick < 0.4:
        p.set(x, y + 1, z, "azalea" if pick < 0.25 else "flowering_azalea")
    elif pick < 0.6:
        for i in range(1, 3 + rnd.randint(0, 3)):
            p.set(x, y + i, z, "bamboo[age=0,leaves=small,stage=0]")
    else:
        p.set(x, y + 1, z, "moss_carpet")


def rock(p, cx, cz, rx, rz, top, depth, seed, round_=False):
    """A terraced pinnacle: flat on top, narrowing below, with moss and shrubs clinging to its ledges."""
    rnd = random.Random(seed)
    for x in range(cx - rx, cx + rx + 1):
        for z in range(cz - rz, cz + rz + 1):
            ex, ez = (x - cx) / (rx + 0.5), (z - cz) / (rz + 0.5)
            off = math.hypot(ex, ez) if round_ else max(abs(ex), abs(ez))
            if off > 1:
                continue
            reach = 2 + int((1 - off ** 2) * depth * (0.7 + 0.5 * rnd.random()))
            if off > 0.6:
                reach -= reach % 3  # steps, as of terraces
            for d in range(1, max(2, reach) + 1):
                stone = ("stone", "andesite", "stone")[((top - d) // 3) % 3]
                p.set(x, top - d, z, stone if rnd.random() < 0.85 else "mossy_cobblestone")
            if off > 0.88 and rnd.random() < 0.12:
                greenery(p, x, top - 1 - rnd.randint(2, 7), z, rnd)


def lantern(p, x, y, z):
    p.set(x, y + 1, z, "polished_andesite_slab[type=double]")
    p.set(x, y + 2, z, "sea_lantern")
    p.set(x, y + 3, z, "waxed_oxidized_cut_copper_slab")


def roof(p, cx, cz, rx, rz, y):
    """A sweeping blue-green tiled roof with upturned corners."""
    for x in range(cx - rx - 1, cx + rx + 2):
        for z in range(cz - rz - 1, cz + rz + 2):
            if abs(x - cx) == rx + 1 or abs(z - cz) == rz + 1:
                p.set(x, y, z, "waxed_oxidized_cut_copper_slab" if (x + z) % 2 else ROOF_DARK)
            else:
                p.set(x, y, z, ROOF_TRIM if abs(x - cx) >= rx - 1 or abs(z - cz) >= rz - 1 else "spruce_planks")
    for sx in (-1, 1):
        for sz in (-1, 1):
            ex, ez = cx + sx * (rx + 1), cz + sz * (rz + 1)
            p.set(ex, y + 1, ez, ROOF_DARK)
            p.set(ex + sx, y + 2, ez + sz, "prismarine_bricks")
    level, a, b = y + 1, rx - 1, rz - 1
    while a >= 1 and b >= 1:
        for x in range(cx - a, cx + a + 1):
            for z in range(cz - b, cz + b + 1):
                edge = abs(x - cx) == a or abs(z - cz) == b
                p.set(x, level, z, ROOF_DARK if edge else ROOF)
        level, a, b = level + 1, a - 2, b - 2
    ridge = max(0, a + 1)
    p.box(cx - ridge, level, cz, cx + ridge, level, cz, "prismarine_bricks")
    p.set(cx - ridge, level + 1, cz, ROOF_DARK)
    p.set(cx + ridge, level + 1, cz, ROOF_DARK)


def storey(p, cx, cz, rx, rz, y, height, door=True):
    """Pale sandstone walls between dark red timber columns."""
    for x in range(cx - rx, cx + rx + 1):
        for z in range(cz - rz, cz + rz + 1):
            edge_x, edge_z = abs(x - cx) == rx, abs(z - cz) == rz
            if not edge_x and not edge_z:
                continue
            along = x - cx if edge_z else z - cz
            column = along % 4 == 0 or (edge_x and edge_z)
            for h in range(height):
                block = RED if column else (ROOF_TRIM if h == height - 1 else SAND)
                if not column and 1 <= h <= height - 3 and along % 4 == 2:
                    block = "spruce_fence"
                if door and z == cz + rz and abs(x - cx) <= 2 and h < min(5, height - 1):
                    block = AIR
                p.set(x, y + h, z, block)


def arch(p, z, half, height):
    """A small tiled archway across the way."""
    for x in (-half, half):
        p.box(x, 1, z, x, height, z, RED)
        p.set(x, 1, z, ANDESITE)
    p.box(-half, height + 1, z, half, height + 1, z, "stripped_spruce_log[axis=x]")
    roof(p, 0, z, half, 1, height + 2)


# ---- the pieces ----

def pillar_at(i):
    angle = math.radians(36 + i * 72)
    return math.floor(math.cos(angle) * 16.5 + 0.5), math.floor(math.sin(angle) * 16.5 + 0.5)


# metal, wood, water, fire, earth: (body, rune, crown)
ELEMENTS = (("iron_block", "gold_block", "gold_block"),
            ("mossy_stone_bricks", "emerald_block", "moss_block"),
            ("prismarine_bricks", "sea_lantern", "dark_prismarine"),
            ("red_nether_bricks", "magma_block", "shroomlight"),
            ("terracotta", "ochre_froglight", "yellow_terracotta"))


def bagua(x, z):
    """White stone with rings at measured distances and the eight trigrams cut into it."""
    r = math.hypot(x, z)
    a = math.atan2(z, x)
    if r < 3:
        return "black_concrete" if (x < 0) == (r > 1.3) else QUARTZ
    if 3 <= r < 4 or 12.5 <= r < 13.5 or 17 <= r < 18:
        return ANDESITE
    for i in range(8):
        turn = math.remainder(a - i * math.pi / 4, math.tau)
        along, across = r * math.cos(turn), r * math.sin(turn)
        for line in range(3):
            if abs(along - (6 + line * 1.8)) < 0.55 and abs(across) <= 2.2 and not ((i >> line & 1) and abs(across) < 0.7):
                return "polished_deepslate"
    return QUARTZ if int(r) % 4 else DIORITE


def arena():
    p = Piece((-22, -34, -21), (22, 16, 19))
    rock(p, 0, 0, 20, 19, 0, 30, 7, round_=True)
    for x in range(-20, 21):
        for z in range(-20, 21):
            r = math.hypot(x, z)
            if r > 19.4:
                continue
            p.set(x, 0, z, bagua(x, z))
            p.box(x, 1, z, x, 14, z, AIR)
            if r > 18.4:
                opening = z > 0 and abs(x) <= 4 or z < 0 and abs(x) <= 3 or x > 0 and abs(z) <= 3
                if not opening:
                    carved = (x * 7 + z * 3) % 5 == 0
                    p.set(x, 1, z, "chiseled_stone_bricks" if carved else RAIL)
                    if carved:
                        p.set(x, 2, z, "stone_brick_slab")
    for i, (body, rune, crown) in enumerate(ELEMENTS):
        x, z = pillar_at(i)
        p.box(x - 1, 1, z - 1, x + 1, 1, z + 1, ANDESITE)
        for y in range(2, 12):
            p.set(x, y, z, rune if y % 3 == 0 else body)
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            p.set(x + dx, 2, z + dz, "stone_brick_slab")
            p.set(x + dx, 11, z + dz, "polished_andesite_slab[type=top]")
        p.set(x, 12, z, crown)
    p.set(0, 0, 0, f"{ID}:azure_anchor")
    for x, z, lean in ((-20, -6, -1), (-18, 10, -1), (17, 12, 1)):
        p.box(x - 1, -4, z - 1, x + 1, -3, z + 1, "stone")
        p.set(x, -3, z, MOSS)
        pine(p, x, -2, z, lean)
    return p


def gatehouse():
    """From the platform south to the head of the winding stair: two archways and the tiled gatehouse."""
    p = Piece((-9, -18, 20), (9, 16, 40))
    rock(p, 0, 30, 6, 10, 0, 16, 13)
    p.box(-6, 0, 20, 6, 0, 40, BRICK)
    p.box(-3, 0, 20, 3, 0, 40, ANDESITE)
    p.box(-1, 0, 20, 1, 0, 40, QUARTZ)
    p.box(-5, 1, 20, 5, 7, 40, AIR)
    for z in range(20, 41):
        for x in (-6, 6):
            p.set(x, 1, z, RAIL)
    for x in (-6, 6):
        for z in (21, 29, 33):
            lantern(p, x, 0, z)
    arch(p, 26, 5, 5)
    # the gatehouse proper
    for x in (-5, 5):
        for z in (35, 39):
            p.box(x, 1, z, x, 6, z, RED)
            p.set(x, 1, z, ANDESITE)
    p.box(-5, 7, 35, 5, 7, 39, "stripped_spruce_log[axis=x]")
    roof(p, 0, 37, 7, 3, 8)
    for x in (-8, 8):
        p.set(x, 0, 31, MOSS)
        pine(p, x, 1, 31, 1 if x > 0 else -1)
    return p


def bridge_waterfall():
    """The arched bridge below the falls, the basin that catches them, and the two stairs up to the hall."""
    p = Piece((-30, -22, -39), (30, 26, -20))
    # the basin and the water in it
    rock(p, 0, -34, 13, 5, -15, 6, 29)
    p.box(-11, -15, -39, 11, -13, -30, "prismarine_bricks")
    p.box(-10, -14, -39, 10, -13, -31, "water")
    for x in range(-8, 9, 4):
        for z in (-37, -33):
            p.set(x, -15, z, "sea_lantern")
    # the bridge
    for i, z in enumerate(range(-31, -19)):
        dip = int(round(5 * ((i - 5.5) / 6) ** 2))
        for x in range(-4, 5):
            p.set(x, 0, z, ANDESITE if abs(x) < 4 else BRICK)
            for d in range(1, 1 + max(1, dip)):
                p.set(x, -d, z, BRICK)
            if abs(x) == 4:
                p.set(x, 1, z, RAIL)
            else:
                p.box(x, 1, z, x, 4, z, AIR)
    for x in (-4, 4):
        lantern(p, x, 0, -26)
    # the landing before the falls
    p.box(-14, 0, -34, 14, 0, -31, BRICK)
    for x in (-14, 11):
        p.box(x, -2, -34, x + 3, -1, -31, "stone")
    for x in range(-14, 15):
        if abs(x) > 4:
            p.set(x, 1, -31, RAIL)
        if abs(x) < 8:
            p.set(x, 1, -34, RAIL)
    p.box(-14, 1, -33, 14, 4, -32, AIR)
    # a stair up the cliff face to each side of the water
    for side, facing in ((1, "east"), (-1, "west")):
        low, high = sorted((side * 8, side * 12))
        p.box(low, 0, -39, high, 0, -35, BRICK)
        for k in range(20):
            x = side * (9 + k)
            for z in range(-39, -35):
                p.set(x, k + 1, z, f"stone_brick_stairs[facing={facing}]")
                p.set(x, k, z, BRICK)
                p.box(x, k + 2, z, x, k + 5, z, AIR)
            p.set(x, k + 1, -35, BRICK)
            p.set(x, k + 2, -35, RAIL)
        low, high = sorted((side * 29, side * 30))
        p.box(low, 20, -39, high, 20, -35, BRICK)
        p.box(low, 21, -35, high, 21, -35, RAIL)
    return p


def main_hall():
    """The cliff that carries the Sect Master Hall, with the glowing bed of the falls down its face."""
    p = Piece((-30, -28, -64), (30, 46, -40))
    rock(p, 0, -52, 29, 12, -13, 14, 31)
    rnd = random.Random(37)
    for x in range(-28, 29):
        for z in range(-64, -39):
            face = z == -40 or abs(x) == 28
            for y in range(-13, 20):
                if face and abs(x) > 7 and rnd.random() < 0.07:
                    p.set(x, y, z, MOSS)
                else:
                    p.set(x, y, z, "stone" if ((y // 4) + (x // 7)) % 3 else "andesite")
    # light beneath the water: lamps behind blue glass
    for x in range(-5, 6):
        for y in range(-13, 20):
            p.set(x, y, -40, "cyan_stained_glass" if abs(x) == 5 else "light_blue_stained_glass")
            p.set(x, y, -41, "sea_lantern" if (x + y) % 3 == 0 else "prismarine")
    # pines clinging to the face
    for x, y, lean in ((-20, 2, -1), (18, -6, 1), (24, 8, 1), (-25, -8, -1)):
        p.box(x - 1, y - 1, -40, x + 1, y - 1, -40, MOSS)
        for i in range(3):
            p.set(x + lean * i, y + i, -40, "spruce_log[axis=y]")
        p.box(x + 2 * lean - 1, y + 3, -40, x + 2 * lean + 1, y + 3, -40, leaves())
    # the terrace
    p.box(-30, 20, -64, 30, 20, -40, BRICK)
    p.box(-12, 20, -48, 12, 20, -40, ANDESITE)
    p.box(-29, 21, -63, 29, 27, -41, AIR)
    for x in range(-27, 28):
        if abs(x) > 5:
            p.set(x, 21, -40, RAIL)
    p.box(-5, 20, -43, 5, 20, -40, "prismarine_bricks")
    p.box(-4, 20, -43, 4, 20, -41, "water")
    for z in range(-64, -40):
        for x in (-30, 30):
            p.set(x, 21, z, RAIL)
    # the hall: three tiers
    cz = -55
    storey(p, 0, cz, 14, 6, 21, 7)
    roof(p, 0, cz, 16, 7, 28)
    storey(p, 0, cz, 10, 4, 32, 5, door=False)
    roof(p, 0, cz, 12, 5, 37)
    storey(p, 0, cz, 6, 2, 40, 3, door=False)
    roof(p, 0, cz, 8, 3, 43)
    # the two corner towers
    for x in (-23, 23):
        storey(p, x, -50, 4, 4, 21, 6, door=False)
        roof(p, x, -50, 5, 5, 27)
        storey(p, x, -50, 2, 2, 31, 3, door=False)
        roof(p, x, -50, 3, 3, 34)
    for x in (-10, 10):
        lantern(p, x, 20, -44)
    return p


def courtyard():
    """The disciples' training ground, east of the platform."""
    p = Piece((20, -26, -16), (52, 16, 16))
    rock(p, 39, 0, 12, 12, 0, 22, 43)
    # the short bridge
    p.box(20, 0, -3, 27, 0, 3, ANDESITE)
    p.box(20, 1, -2, 27, 5, 2, AIR)
    for x in range(20, 27):
        for z in (-3, 3):
            p.set(x, 1, z, RAIL)
            p.set(x, -1, z, BRICK)
    p.box(27, 0, -12, 51, 0, 12, SAND)
    p.box(28, 1, -11, 50, 7, 11, AIR)
    for x in range(27, 52):
        p.set(x, 1, -12, RAIL)
        p.set(x, 1, 12, RAIL)
    for z in range(-12, 13):
        p.set(51, 1, z, RAIL)
        if abs(z) > 2:
            p.set(27, 1, z, RAIL)
    # two sparring rings
    for cx, cz in ((35, 4), (44, -4)):
        for x in range(cx - 4, cx + 5):
            for z in range(cz - 4, cz + 5):
                r = math.hypot(x - cx, z - cz)
                if r < 4.3:
                    p.set(x, 0, z, "red_terracotta" if r >= 3.2 else ANDESITE)
    # wooden dummies
    for x, z in ((32, -7), (36, -8), (40, -9), (46, 6), (48, 2)):
        p.set(x, 1, z, "stripped_oak_log[axis=y]")
        p.set(x, 2, z, "stripped_oak_log[axis=y]")
        p.set(x - 1, 2, z, "oak_fence[east=true]")
        p.set(x + 1, 2, z, "oak_fence[west=true]")
        p.set(x, 3, z, "hay_block[axis=y]")
    # a pavilion to rest in
    for x in (44, 50):
        for z in (6, 11):
            p.box(x, 1, z, x, 4, z, RED)
    p.box(44, 5, 6, 50, 5, 11, "spruce_planks")
    roof(p, 47, 8, 4, 3, 6)
    pine(p, 29, 1, -10, -1)
    pine(p, 49, 1, -10, 1)
    return p


def stair():
    """One flight of the winding way: eight southward and eight down, railed, on a slender buttress."""
    p = Piece((-3, -11, 0), (3, 4, 7))
    for i in range(8):
        y = -i
        for x in range(-3, 4):
            if abs(x) == 3:
                p.set(x, y, i, BRICK)
                p.set(x, y + 1, i, RAIL)
                if i == 0:
                    lantern(p, x, y, i)
            else:
                p.set(x, y, i, "stone_brick_stairs[facing=north]" if x else "polished_andesite_stairs[facing=north]")
                for air in range(1, 5):
                    p.set(x, y + air, i, AIR)
            p.set(x, y - 1, i, BRICK)
            if abs(x) <= 1:
                p.set(x, y - 2, i, "stone")
                if i in (3, 4):
                    p.set(x, y - 3, i, "stone")
                    p.set(x, y - 4, i, "mossy_cobblestone")
    return p


def landing(east):
    """Where the way turns aside, under a small tiled arch. It reaches from the middle line to eight east of it."""
    p = Piece((-3, -9, 0), (11, 9, 6))
    enter, leave = (0, 8) if east else (8, 0)
    p.box(-3, 0, 0, 11, 0, 6, ANDESITE)
    p.box(-2, 1, 0, 10, 4, 6, AIR)
    p.box(-1, -3, 2, 9, -1, 4, "stone")
    p.box(3, -8, 2, 5, -4, 4, "stone")
    for x in range(-3, 12):
        if abs(x - enter) > 2:
            p.set(x, 1, 0, RAIL)
        if abs(x - leave) > 2:
            p.set(x, 1, 6, RAIL)
    for z in range(7):
        p.set(-3, 1, z, RAIL)
        p.set(11, 1, z, RAIL)
    for x in (enter - 3, enter + 3):
        p.box(x, 1, 1, x, 4, 1, RED)
    p.box(enter - 3, 5, 1, enter + 3, 5, 1, "stripped_spruce_log[axis=x]")
    roof(p, enter, 1, 3, 1, 6)
    return p


def pieces():
    return {"azure_arena": arena(), "azure_gatehouse": gatehouse(), "azure_bridge_waterfall": bridge_waterfall(),
            "azure_main_hall": main_hall(), "azure_disciple_courtyard": courtyard(), "azure_stairway": stair(),
            "azure_landing_east": landing(True), "azure_landing_west": landing(False)}


# ---- data, textures, words ----

LANG = {
    "block.immortalpath.azure_anchor": "Heart of the Five Elements",
    "item.immortalpath.azure_invitation": "Azure Invitation",
    "item.immortalpath.azure_challenge": "Azure Challenge Token",
    "azure.immortalpath.intruder": "You climbed all this way uninvited. Good legs. Now show me the rest.",
    "azure.immortalpath.guest": "A guest. Look as long as you like. When you want to learn something, strike me.",
}


def data(A, D, put, png):
    for name, piece in pieces().items():
        piece.save(D / f"structure/loom_court/{name}.nbt")
    put(D / "worldgen/structure/loom_court.json", {
        "type": f"{ID}:loom_court", "step": "surface_structures", "spawn_overrides": {},
        "biomes": [f"minecraft:{b}" for b in ("meadow", "cherry_grove", "grove", "savanna_plateau", "windswept_savanna",
                                             "old_growth_spruce_taiga", "old_growth_pine_taiga")]})
    put(D / "worldgen/structure_set/loom_court.json", {
        "structures": [{"structure": f"{ID}:loom_court", "weight": 1}],
        "placement": {"type": "minecraft:random_spread", "spacing": 48, "separation": 20, "salt": 508613447}})
    put(D / "recipe/azure_challenge.json", {"type": "minecraft:crafting_shapeless", "category": "misc",
                                            "ingredients": [{"item": f"{ID}:azure_invitation"},
                                                            {"tag": "c:storage_blocks/gold"},
                                                            {"tag": "c:gems/diamond"}],
                                            "result": {"id": f"{ID}:azure_challenge", "count": 1}})

    heart = Image.new("RGBA", (16, 16), (236, 232, 222, 255))
    for x in range(16):
        for y in range(16):
            r = math.hypot(x - 7.5, y - 7.5)
            if 6 <= r < 7.5:
                heart.putpixel((x, y), (80, 200, 220, 255))
            elif r < 3 and (x < 8) == (r > 1.4):
                heart.putpixel((x, y), (40, 60, 90, 255))
    png(A / "textures/block/azure_anchor.png", heart)
    put(A / "blockstates/azure_anchor.json", {"variants": {"": {"model": f"{ID}:block/azure_anchor"}}})
    put(A / "models/block/azure_anchor.json", {"parent": "minecraft:block/cube_all",
                                               "textures": {"all": f"{ID}:block/azure_anchor"}})

    card = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for x in range(3, 13):
        for y in range(1, 15):
            edge = x in (3, 12) or y in (1, 14)
            card.putpixel((x, y), (206, 232, 240, 255) if edge else (32, 92, 150, 255))
    for x, y in ((6, 4), (7, 4), (8, 4), (9, 4), (6, 7), (7, 7), (8, 7), (9, 7), (7, 5), (8, 9), (6, 10), (9, 10)):
        card.putpixel((x, y), (190, 250, 255, 255))
    png(A / "textures/item/azure_invitation.png", card)

    token = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for x in range(16):
        for y in range(16):
            r = math.hypot(x - 7.5, y - 7.5)
            if r < 6.5:
                token.putpixel((x, y), (240, 190, 70, 255) if r > 5 else (40, 150, 190, 255) if r > 2 else (240, 250, 255, 255))
    png(A / "textures/item/azure_challenge.png", token)
    for name in ("azure_invitation", "azure_challenge"):
        put(A / f"models/item/{name}.json", {"parent": "minecraft:item/generated",
                                             "textures": {"layer0": f"{ID}:item/{name}"}})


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
    print("loom court written")
