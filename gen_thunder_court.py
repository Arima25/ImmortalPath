"""The Gilded Thunder Court's floating compound: its NBT pieces, worldgen data, textures and words.

gen_assets.py calls build(). Run on its own to write only these files (their words are merged into en_us.json).
Piece corners here must match ThunderCourt.layout().
"""
import gzip, io, json, math, random, struct
from pathlib import Path
from PIL import Image

ID = "immortalpath"
DATA_VERSION = 3955  # 1.21.1


# ---- NBT ----

def _tag(value):
    """The NBT type id of a Python value."""
    if isinstance(value, int):
        return 3
    if isinstance(value, str):
        return 8
    if isinstance(value, list):
        return 9
    return 10


def _write(out, value):
    kind = _tag(value)
    if kind == 3:
        out.write(struct.pack(">i", value))
    elif kind == 8:
        raw = value.encode("utf-8")
        out.write(struct.pack(">H", len(raw)) + raw)
    elif kind == 9:
        out.write(struct.pack(">bi", _tag(value[0]) if value else 0, len(value)))
        for item in value:
            _write(out, item)
    else:
        for name, item in value.items():
            out.write(struct.pack(">b", _tag(item)))
            _write(out, name)
            _write(out, item)
        out.write(b"\0")


class Piece:
    """Blocks in compound coordinates; saved relative to the piece's own low corner."""

    def __init__(self, low, high):
        self.low, self.high, self.blocks = low, high, {}

    def set(self, x, y, z, block):
        if all(l <= v <= h for v, l, h in zip((x, y, z), self.low, self.high)):
            self.blocks[(x, y, z)] = block

    def box(self, x0, y0, z0, x1, y1, z1, block):
        for x in range(x0, x1 + 1):
            for y in range(y0, y1 + 1):
                for z in range(z0, z1 + 1):
                    self.set(x, y, z, block)

    def save(self, path):
        palette, index, blocks = [], {}, []
        for pos, block in sorted(self.blocks.items()):
            if block not in index:
                name, _, props = block.partition("[")
                entry = {"Name": name if ":" in name else "minecraft:" + name}
                if props:
                    entry["Properties"] = dict(p.split("=") for p in props.rstrip("]").split(","))
                index[block] = len(palette)
                palette.append(entry)
            blocks.append({"pos": [v - l for v, l in zip(pos, self.low)], "state": index[block]})
        root = {"DataVersion": DATA_VERSION, "size": [h - l + 1 for l, h in zip(self.low, self.high)],
                "palette": palette, "blocks": blocks, "entities": []}
        out = io.BytesIO()
        out.write(b"\x0a\0\0")
        _write(out, root)
        path.parent.mkdir(parents=True, exist_ok=True)
        with open(path, "wb") as file, gzip.GzipFile(fileobj=file, mode="wb", mtime=0, filename="") as zipped:
            zipped.write(out.getvalue())


# ---- the builder's vocabulary ----

QUARTZ, CALCITE, DIORITE = "smooth_quartz", "calcite", "polished_diorite"
GOLD, RAW_GOLD, YELLOW, HONEY = "gold_block", "raw_gold_block", "yellow_terracotta", "honeycomb_block"
COPPER, RAFTER, PRISM = "waxed_cut_copper", "dark_oak_planks", "dark_prismarine"
RED = "red_terracotta"
PILLAR = "quartz_pillar[axis=y]"
AIR = "air"


def rod(facing="up"):
    return f"end_rod[facing={facing}]"


def banner(p, x, y, z, length=4):
    for i in range(length):
        p.set(x, y - i, z, "yellow_wool" if i % 3 else "orange_wool")


def lantern(p, x, y, z):
    """A stone lantern standing on the floor at y."""
    p.set(x, y + 1, z, "polished_diorite_wall")
    p.set(x, y + 2, z, "sea_lantern")
    p.set(x, y + 3, z, "cut_copper_slab")


def island(p, cx, cz, rx, rz, top, depth, seed):
    """A rock that floats: flat on top, ragged and narrowing below."""
    rnd = random.Random(seed)
    for x in range(cx - rx, cx + rx + 1):
        for z in range(cz - rz, cz + rz + 1):
            off = max(abs(x - cx) / (rx + 0.5), abs(z - cz) / (rz + 0.5))
            reach = 2 + int((1 - off ** 2) * depth * (0.7 + 0.45 * rnd.random()))
            for d in range(1, reach + 1):
                stone = "stone" if rnd.random() < 0.7 else ("andesite" if rnd.random() < 0.6 else "calcite")
                p.set(x, top - d, z, CALCITE if d == 1 else stone)


def roof(p, cx, cz, rx, rz, y):
    """An imperial roof: gilded eaves that sweep up at the corners over dark rafters."""
    for x in range(cx - rx - 1, cx + rx + 2):
        for z in range(cz - rz - 1, cz + rz + 2):
            if abs(x - cx) == rx + 1 or abs(z - cz) == rz + 1:
                p.set(x, y, z, HONEY if (x + z) % 2 else YELLOW)
            else:
                p.set(x, y, z, RAFTER if abs(x - cx) >= rx - 1 or abs(z - cz) >= rz - 1 else PRISM)
    for sx in (-1, 1):
        for sz in (-1, 1):
            ex, ez = cx + sx * (rx + 1), cz + sz * (rz + 1)
            p.set(ex, y + 1, ez, GOLD)
            p.set(ex + sx, y + 2, ez + sz, RAW_GOLD)
            p.set(ex + sx, y + 3, ez + sz, rod())
    level, a, b = y + 1, rx - 1, rz - 1
    while a >= 1 and b >= 1:
        for x in range(cx - a, cx + a + 1):
            for z in range(cz - b, cz + b + 1):
                edge = abs(x - cx) == a or abs(z - cz) == b
                corner = abs(x - cx) == a and abs(z - cz) == b
                p.set(x, level, z, GOLD if corner else YELLOW if edge else HONEY)
        level, a, b = level + 1, a - 2, b - 2
    ridge = max(0, a + 1)
    p.box(cx - ridge, level, cz, cx + ridge, level, cz, GOLD)
    p.set(cx, level + 1, cz, RAW_GOLD)
    p.set(cx, level + 2, cz, "lightning_rod")


def storey(p, cx, cz, rx, rz, y, height, door=True):
    """White walls between gold-footed red columns, with latticed windows."""
    for x in range(cx - rx, cx + rx + 1):
        for z in range(cz - rz, cz + rz + 1):
            edge_x, edge_z = abs(x - cx) == rx, abs(z - cz) == rz
            if not edge_x and not edge_z:
                continue
            along = x - cx if edge_z else z - cz
            column = along % 4 == 0 or (edge_x and edge_z)
            for h in range(height):
                block = RED if column else (COPPER if h == height - 1 else QUARTZ)
                if column and h in (0, height - 1):
                    block = GOLD
                if not column and 1 <= h <= height - 3 and along % 4 == 2:
                    block = "iron_bars"
                if door and z == cz + rz and abs(x - cx) <= 2 and h < min(5, height - 1):
                    block = AIR
                p.set(x, y + h, z, block)


def spire(p, x, z):
    """One of the four axis spires, 22 tall from the arena floor."""
    p.box(x - 1, 1, z - 1, x + 1, 2, z + 1, QUARTZ)
    p.box(x - 1, 3, z - 1, x + 1, 3, z + 1, GOLD)
    for y in range(4, 19):
        p.set(x, y, z, GOLD if y % 5 == 0 else "waxed_copper_block" if y % 5 == 2
              else "chiseled_quartz_block" if y % 5 == 4 else PILLAR)
    for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        for y in (9, 15):
            p.set(x + dx, y, z + dz, "cut_copper_slab")
        p.set(x + dx, 19, z + dz, GOLD)
        p.set(x + dx, 20, z + dz, rod())
    p.set(x, 19, z, GOLD)
    p.set(x, 20, z, "sea_lantern")
    p.set(x, 21, z, RAW_GOLD)
    p.set(x, 22, z, "lightning_rod")


# ---- the pieces ----

def mandala(x, z):
    """The arena floor: rings at measured distances, the eight trigrams and bolts of gold, to read range by."""
    r = math.hypot(x, z)
    a = math.atan2(z, x)
    if r < 2.5:
        return GOLD if (x >= 0) == (r < 1.5) else QUARTZ
    if 2.5 <= r < 3.5 or 9.5 <= r < 10.5 or 17.5 <= r < 18.5:
        return GOLD
    # the trigrams: three strokes, whole or broken, in each of the eight directions
    for i in range(8):
        turn = math.remainder(a - i * math.pi / 4, math.tau)
        along, across = r * math.cos(turn), r * math.sin(turn)
        for line in range(3):
            if abs(along - (5 + line * 1.6)) < 0.55 and abs(across) <= 1.9 and not ((i >> line & 1) and abs(across) < 0.6):
                return HONEY
    if 10.5 <= r < 17.5:
        # a zigzag bolt running out between each pair of trigrams
        turn = math.remainder(a - math.pi / 8, math.pi / 4)
        kink = 0.9 if int(r / 2) % 2 else -0.9
        if abs(r * turn - kink) < 0.75:
            return RAW_GOLD
    return QUARTZ if (x // 3 + z // 3) % 2 == 0 else DIORITE


def arena():
    p = Piece((-22, -20, -27), (22, 23, 22))
    island(p, 0, -2, 22, 24, 0, 18, 11)
    for x in range(-22, 23):
        for z in range(-22, 23):
            p.set(x, 0, z, mandala(x, z) if max(abs(x), abs(z)) <= 20 else CALCITE)
    p.box(-20, 1, -20, 20, 12, 20, AIR)
    p.set(0, 0, 0, f"{ID}:thunder_anchor")
    # the walls of the hall-without-a-roof: a gilded balustrade, open to the bridges
    for s in range(-22, 23):
        for x, z in ((s, 22), (-22, s), (22, s), (s, -22)):
            if z == -22 and abs(x) <= 7:
                continue
            if abs(x) == 22 and -4 <= z <= 4 or z == 22 and abs(x) <= 4:
                continue
            p.set(x, 1, z, QUARTZ)
            p.set(x, 2, z, "polished_diorite_wall" if s % 4 else PILLAR)
            if s % 4 == 0:
                p.set(x, 3, z, GOLD)
                p.set(x, 4, z, rod())
    # the gatehouse: stepping under it is stepping inside
    for x in (-5, 5):
        for z in (21, 22):
            p.box(x, 1, z, x, 6, z, RED)
            p.set(x, 1, z, GOLD)
        banner(p, x, 5, 20)
    p.box(-5, 6, 21, 5, 6, 22, RAFTER)
    roof(p, 0, 21, 6, 1, 7)
    for x in (-20, 20):
        for z in (-20, 20):
            spire(p, x, z)
    # the dais, two steps up, and the throne
    p.box(-7, 1, -20, 7, 1, -20, QUARTZ)
    p.box(-7, 1, -27, 7, 1, -21, CALCITE)
    p.box(-7, 2, -27, 7, 2, -21, CALCITE)
    p.box(-2, 2, -26, 2, 2, -21, GOLD)
    p.box(-6, 3, -27, 6, 7, -20, AIR)
    p.set(0, 3, -24, GOLD)  # the seat
    for x in (-1, 1):
        p.set(x, 3, -24, GOLD)
        p.set(x, 4, -24, "cut_copper_slab")
    p.box(-2, 3, -25, 2, 5, -25, GOLD)
    p.box(-1, 6, -25, 1, 7, -25, GOLD)
    p.set(0, 5, -25, "sea_lantern")
    p.set(0, 8, -25, RAW_GOLD)
    for x in (-3, 3):
        p.box(x, 3, -25, x, 5, -25, RAW_GOLD)
        p.set(x, 6, -25, rod())
    for x in (-6, 6):
        lantern(p, x, 2, -22)
    return p


def main_hall():
    p = Piece((-21, -14, -55), (21, 42, -28))
    island(p, 0, -44, 19, 11, 0, 12, 23)
    # the grand stair: eight steps up from behind the throne
    for i in range(6):
        z = -28 - i  # up from the dais, whose walk is two above the arena
        p.box(-9, 0, z, 9, i + 2, z, QUARTZ)
        p.box(-8, i + 3, z, 8, i + 3, z, "smooth_quartz_stairs[facing=north]")
        p.box(-1, i + 3, z, 1, i + 3, z, "cut_copper_stairs[facing=north]")
        for x in (-9, 9):
            p.set(x, i + 3, z, CALCITE)
            p.set(x, i + 4, z, "polished_diorite_wall")
    p.box(-9, 0, -35, 9, 8, -34, CALCITE)
    # the plinth
    p.box(-20, 0, -55, 20, 7, -36, QUARTZ)
    p.box(-20, 8, -55, 20, 8, -36, CALCITE)
    for x in range(-20, 21):
        p.set(x, 3, -36, GOLD if x % 2 else CALCITE)
        if abs(x) > 8:
            p.set(x, 9, -36, "polished_diorite_wall" if x % 4 else PILLAR)
    for z in range(-55, -35):
        for x in (-20, 20):
            p.set(x, 3, z, GOLD if z % 2 else CALCITE)
            p.set(x, 9, z, "polished_diorite_wall" if z % 4 else PILLAR)
    # three golden tiers
    cz = -46
    storey(p, 0, cz, 14, 7, 9, 7)
    roof(p, 0, cz, 16, 8, 16)
    storey(p, 0, cz, 10, 5, 20, 5, door=False)
    roof(p, 0, cz, 12, 6, 25)
    storey(p, 0, cz, 6, 3, 28, 4, door=False)
    roof(p, 0, cz, 8, 4, 32)
    # thunder-etched pillars and banners across the face
    for x in (-18, 18):
        for y in range(9, 21):
            p.set(x, y, -38, "sea_lantern" if y % 4 == 0 else "chiseled_quartz_block" if y % 2 else PILLAR)
        p.set(x, 21, -38, GOLD)
        p.set(x, 22, -38, "lightning_rod")
    for x in (-12, -8, -4, 4, 8, 12):
        banner(p, x, 14, cz + 8, 5)
    for x in (-12, 12):
        lantern(p, x, 8, -37)
    return p


def pagoda(side):
    cx, cz = side * 42, 0
    p = Piece((cx - 10, -16, -10), (cx + 10, 30, 10))
    island(p, cx, cz, 9, 9, 0, 14, 31 + side)
    p.box(cx - 9, 0, -9, cx + 9, 0, 9, CALCITE)
    p.box(cx - 5, 0, -5, cx + 5, 0, 5, DIORITE)
    p.box(cx - 8, 1, 4, cx + 8, 4, 8, AIR)
    for s in range(-9, 10):
        for x, z in ((cx + s, -9), (cx + s, 9), (cx + side * 9, s), (cx - side * 9, s)):
            if x == cx - side * 9 and abs(z) <= 4:
                continue
            p.set(x, 1, z, "polished_diorite_wall")
    storey(p, cx, -2, 4, 4, 1, 5)
    roof(p, cx, -2, 6, 6, 6)
    storey(p, cx, -2, 3, 3, 10, 4, door=False)
    roof(p, cx, -2, 4, 4, 14)
    for x in (cx - 7, cx + 7):
        lantern(p, x, 0, 7)
    return p


def bridge(horizontal):
    """One span of ten: an arched white-stone deck with low rails. Laid along z, or along x."""
    p = Piece((0, -5, -4), (9, 4, 4)) if horizontal else Piece((-4, -5, 0), (4, 4, 9))
    for i in range(10):
        arch = int(round(4 * ((i - 4.5) / 5) ** 2))
        for w in range(-4, 5):
            def put(y, block):
                if horizontal:
                    p.set(i, y, w, block)
                else:
                    p.set(w, y, i, block)
            put(0, GOLD if w == 0 and i % 5 == 2 else DIORITE if abs(w) < 4 else CALCITE)
            for d in range(1, 1 + max(1, arch)):
                put(-d, "stone_bricks" if d > 1 else CALCITE)
            if abs(w) == 4:
                put(1, "polished_diorite_wall")
                if i == 4:
                    put(1, QUARTZ)
                    put(2, "sea_lantern")
                    put(3, "cut_copper_slab")
            else:
                for y in range(1, 5):
                    put(y, AIR)
    return p


def gate():
    p = Piece((-15, -14, 43), (15, 24, 55))
    island(p, 0, 49, 15, 6, 0, 12, 41)
    p.box(-15, 0, 43, 15, 0, 55, CALCITE)
    p.box(-4, 0, 43, 4, 0, 55, DIORITE)
    p.box(-1, 0, 43, 1, 0, 55, GOLD)
    p.box(-12, 1, 44, 12, 8, 54, AIR)
    for x in range(-15, 16):
        if abs(x) > 4:
            p.set(x, 1, 55, "polished_diorite_wall")
            p.set(x, 1, 43, "polished_diorite_wall")
    for z in range(43, 56):
        for x in (-15, 15):
            p.set(x, 1, z, "polished_diorite_wall")
    # the three arches of the paifang
    for x, height in ((-10, 9), (-4, 13), (4, 13), (10, 9)):
        p.box(x, 1, 51, x, height, 51, RED)
        p.set(x, 1, 51, GOLD)
        p.set(x, 2, 51, QUARTZ)
        for dz in (-1, 1):
            p.set(x, 1, 51 + dz, QUARTZ)
    p.box(-3, 10, 51, 3, 11, 51, RAFTER)
    p.box(-2, 10, 51, 2, 11, 51, GOLD)
    roof(p, 0, 51, 5, 1, 13)
    for side in (-1, 1):
        a, b = sorted((side * 5, side * 9))
        p.box(a, 8, 51, b, 8, 51, RAFTER)
        roof(p, side * 7, 51, 3, 1, 10)
        banner(p, side * 7, 7, 51, 3)
        # the bronze lightning rods
        x = side * 13
        p.box(x - 1, 1, 49, x + 1, 1, 51, QUARTZ)
        for y in range(2, 17):
            p.set(x, y, 50, GOLD if y % 6 == 0 else "waxed_exposed_copper" if y % 2 else "waxed_cut_copper")
        for dx in (-1, 1):
            p.set(x + dx, 16, 50, COPPER)
            p.set(x + dx, 17, 50, rod())
        p.set(x, 17, 50, "lightning_rod")
    return p


def stair():
    """One flight: eight southward and eight down, a railed way seven wide on a slender buttress."""
    p = Piece((-3, -11, 0), (3, 4, 7))
    for i in range(8):
        y = -i  # the first tread is flush with the walk it leaves
        for x in range(-3, 4):
            if abs(x) == 3:
                p.set(x, y, i, CALCITE)
                p.set(x, y + 1, i, "polished_diorite_wall")
                if i == 0:
                    p.set(x, y + 1, i, QUARTZ)
                    p.set(x, y + 2, i, "sea_lantern")
                    p.set(x, y + 3, i, "cut_copper_slab")
            else:
                p.set(x, y, i, "smooth_quartz_stairs[facing=north]" if x else "cut_copper_stairs[facing=north]")
                for air in range(1, 5):
                    p.set(x, y + air, i, AIR)
            p.set(x, y - 1, i, CALCITE)
            if abs(x) <= 1:
                p.set(x, y - 2, i, "stone_bricks")
                if i in (3, 4):
                    p.set(x, y - 3, i, "stone")
                    p.set(x, y - 4, i, "stone")
    return p


def pieces():
    return {"thunder_gate": gate(), "thunder_bridge": bridge(False), "thunder_bridge_side": bridge(True),
            "thunder_pagoda_west": pagoda(-1), "thunder_pagoda_east": pagoda(1), "thunder_arena": arena(),
            "thunder_main_hall": main_hall(), "thunder_stair": stair()}


# ---- data, textures, words ----

LANG = {
    "block.immortalpath.thunder_anchor": "Heart of the Four Axis",
    "item.immortalpath.thunder_invitation": "Gilded Invitation",
    "msg.immortalpath.invitation_seen": "The disciple bows to your invitation and lets you pass",
    "thunder.immortalpath.intruder": "Another insect that climbed my stairs without being asked.",
    "thunder.immortalpath.guest": "An invited guest. Stand there and be impressed. Or draw, if you are tired of living.",
}


def data(A, D, put, png):
    for name, piece in pieces().items():
        piece.save(D / f"structure/thunder_court/{name}.nbt")
    put(D / "worldgen/structure/thunder_court.json", {
        "type": f"{ID}:thunder_court", "step": "surface_structures", "spawn_overrides": {},
        "biomes": [f"minecraft:{b}" for b in ("jagged_peaks", "frozen_peaks", "stony_peaks", "snowy_slopes",
                                             "windswept_hills", "windswept_gravelly_hills", "windswept_forest",
                                             "snowy_plains", "snowy_taiga", "ice_spikes", "badlands",
                                             "wooded_badlands", "eroded_badlands")]})
    put(D / "worldgen/structure_set/thunder_court.json", {
        "structures": [{"structure": f"{ID}:thunder_court", "weight": 1}],
        "placement": {"type": "minecraft:random_spread", "spacing": 32, "separation": 14, "salt": 731942155}})

    heart = Image.new("RGBA", (16, 16), (236, 232, 222, 255))
    for x in range(16):
        for y in range(16):
            r = math.hypot(x - 7.5, y - 7.5)
            if 6 <= r < 7.5 or r < 2.5 or (abs(x - 7.5) < 1 or abs(y - 7.5) < 1) and r < 6:
                heart.putpixel((x, y), (242, 193, 74, 255))
    png(A / "textures/block/thunder_anchor.png", heart)
    put(A / "blockstates/thunder_anchor.json", {"variants": {"": {"model": f"{ID}:block/thunder_anchor"}}})
    put(A / "models/block/thunder_anchor.json", {"parent": "minecraft:block/cube_all",
                                                 "textures": {"all": f"{ID}:block/thunder_anchor"}})

    card = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for x in range(3, 13):
        for y in range(1, 15):
            edge = x in (3, 12) or y in (1, 14)
            card.putpixel((x, y), (242, 193, 74, 255) if edge else (150, 30, 30, 255))
    for x, y in ((9, 3), (8, 4), (7, 5), (6, 6), (7, 7), (8, 7), (9, 8), (8, 9), (7, 10), (6, 11)):
        card.putpixel((x, y), (255, 240, 180, 255))
    png(A / "textures/item/thunder_invitation.png", card)
    put(A / "models/item/thunder_invitation.json", {"parent": "minecraft:item/generated",
                                                    "textures": {"layer0": f"{ID}:item/thunder_invitation"}})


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
    print("thunder court written")
