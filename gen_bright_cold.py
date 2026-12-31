"""The Bright Cold Realm: its stone, its sky's pictures, its dimension and five biomes, with their English and Chinese.
gen_assets.py calls build(); gen_zh.py takes words(1)."""
import math
import random

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

M = "immortalpath"

BLOCKS = {
    "pale_jade_stone": ("Pale Jade Stone", "淡青玉石"),
    "frosted_slate": ("Frosted Slate", "霜板岩"),
    "frost_rune_stone": ("Frost Rune Stone", "霜纹符石"),
    "spirit_vein_ice": ("Spirit Vein Ice", "灵脉寒冰"),
    "jade_lantern": ("Pale Jade Lantern", "淡玉灯"),
    "frost_plum_blossom": ("Frost Plum Blossom", "寒梅花枝"),
}
BIOMES = {
    # name: English, Chinese, sky, fog
    "spire_peaks": ("Glacial Jade Spire Peaks", "寒玉群峰", 0x8EC2EA, 0xDCECF6),
    "sword_rift": ("Shattered Sword Rift", "断剑寒渊", 0x86B4DC, 0xC8DEEC),
    "dragon_ridge": ("Petrified Frost-Dragon Ridge", "霜龙化石岭", 0x8EBCE4, 0xD6E8F2),
    "temple_abyss": ("Misty Temple Abyss", "雾隐古殿渊", 0x9CBCC8, 0xA6C6CA),
    "chaos_rim": ("Chaos Rim Monoliths", "混沌外环", 0x1C1238, 0x2E2150),
}


def words(i):
    data = {f"block.{M}.{key}": pair[i] for key, pair in BLOCKS.items()}
    data.update({f"biome.{M}.bright_cold_{key}": row[i] for key, row in BIOMES.items()})
    return data


# ---- pictures of the sky ----

def field(size, slope, seed, stretch=1.0):
    """Cloudy noise that joins up with itself on every side, from 0 to 1 in equal shares."""
    rnd = np.random.default_rng(seed)
    fx, fy = np.meshgrid(np.fft.fftfreq(size) * size, np.fft.fftfreq(size) * size * stretch)
    f = np.hypot(fx, fy)
    f[0, 0] = 1
    wave = f ** -slope * np.exp(2j * np.pi * rnd.random((size, size)))
    wave[0, 0] = 0
    flat = np.real(np.fft.ifft2(wave))
    order = np.empty(size * size)
    order[np.argsort(flat, axis=None)] = np.linspace(0, 1, size * size)
    return order.reshape(size, size)


def smooth(a, b, v):
    t = np.clip((v - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def picture(rgb, alpha):
    size = alpha.shape
    out = np.zeros(size + (4,), np.uint8)
    out[..., :3] = np.clip(np.broadcast_to(np.asarray(rgb, float), size + (3,)), 0, 255)
    out[..., 3] = np.clip(alpha * 255, 0, 255)
    return Image.fromarray(out, "RGBA")


CLOUD_SLICES = 6


def clouds():
    """One cloud sea cut into level slices: the higher the slice, the less of it is left."""
    broad, puffs = field(512, 2.1, 71), field(512, 1.45, 72)
    body = 0.72 * broad + 0.28 * puffs
    body = (body - body.min()) / (body.max() - body.min())
    lit = body - np.roll(body, (5, 5), (0, 1))
    shade = np.clip(0.93 + lit * 2.4, 0.74, 1)[..., None] * np.array([255, 255, 255])
    for k in range(CLOUD_SLICES):
        low = 0.2 + 0.52 * k / (CLOUD_SLICES - 1)
        yield picture(shade, smooth(low, low + 0.2, body))


def swirl(size=512):
    """A wheel of torn cloud with a clear middle."""
    y, x = np.mgrid[0:size, 0:size] / (size / 2) - 1 + 1 / size
    r, a = np.hypot(x, y) + 1e-4, np.arctan2(y, x)
    noise = field(512, 1.7, 73, 2.6)
    u = ((a / (2 * np.pi) + 0.42 * np.log(r)) * 512).astype(int) % 512
    w = (r * 210).astype(int) % 512
    arms = noise[w, u] * 0.7 + 0.3 * (0.5 + 0.5 * np.cos(3 * (a + 2.64 * np.log(r))))
    alpha = smooth(0.42, 0.85, arms) * smooth(0.2, 0.42, r) * (1 - smooth(0.62, 0.99, r))
    return picture((240, 250, 255), alpha)


def mandala(part, size=1024):
    """One wheel of the sky array, drawn as pale lines with a breath of light round them."""
    n = size * 2
    img = Image.new("L", (n, n))
    d = ImageDraw.Draw(img)
    c = n / 2
    rnd = random.Random(90 + part)

    def ring(r, w):
        d.ellipse((c - r * c, c - r * c, c + r * c, c + r * c), outline=255, width=int(w * n / 1024))

    def at(r, turn):
        return c + math.sin(turn) * r * c, c - math.cos(turn) * r * c

    def line(points, w):
        d.line(points, fill=255, width=int(w * n / 1024), joint="curve")

    def rune(r, turn, tall):
        """A made-up mark of strokes on a little grid, standing on the ring."""
        step = tall / 4
        spots = [(i, j) for i in (-1, 0, 1) for j in range(5)]
        for _ in range(4):
            a = rnd.choice(spots)
            b = rnd.choice([q for q in spots if q != a and (q[0] == a[0] or q[1] == a[1] or abs(q[0] - a[0]) == abs(q[1] - a[1]))])
            line([at(r + (p[1] - 2) * step, turn + p[0] * step * 1.1 / r) for p in (a, b)], 1.8)

    if part == 0:   # the outer wheel: a band of runes, and eight long points beyond it
        for r, w in ((0.8, 2.6), (0.785, 1), (0.69, 1.6), (0.68, 1)):
            ring(r, w)
        for i in range(56):
            rune(0.737, i * 2 * math.pi / 56, 0.056)
        for i in range(16):
            t, long = i * math.pi / 8, i % 2 == 0
            line([at(0.8, t - 0.09), at(0.985 if long else 0.88, t), at(0.8, t + 0.09)], 2)
            if long:
                x, y = at(0.8, t)
                q = 0.035 * c
                d.ellipse((x - q, y - q, x + q, y + q), fill=0, outline=255, width=int(2 * n / 1024))
                d.ellipse((x - q / 3, y - q / 3, x + q / 3, y + q / 3), fill=255)
    elif part == 1:   # the inner wheel: two squares over three triangles
        for r, w in ((0.94, 2.2), (0.9, 1), (0.52, 1.6)):
            ring(r, w)
        for sides, count in ((4, 2), (3, 2), (12, 1)):
            for k in range(count):
                skip = 5 if sides == 12 else 1
                turn = k * 2 * math.pi / sides / count
                for i in range(sides):
                    line([at(0.9, turn + i * 2 * math.pi / sides), at(0.9, turn + (i + skip) * 2 * math.pi / sides)], 1.6 if sides < 12 else 0.9)
        for i in range(24):
            rune(0.58, i * math.pi / 12, 0.07)
    else:   # the heart
        for r, w in ((0.94, 3), (0.88, 1.4), (0.6, 2), (0.3, 3)):
            ring(r, w)
        for i in range(8):
            t = i * math.pi / 4
            line([at(0.3, t - 0.3), at(0.88, t), at(0.3, t + 0.3)], 2.2)
            line([at(0.6, t + math.pi / 8), at(0.94, t + math.pi / 8)], 2)
            rune(0.74, t + math.pi / 8, 0.16)
    img = img.resize((size, size), Image.LANCZOS)
    sharp = np.asarray(img, float) / 255
    halo = np.asarray(img.filter(ImageFilter.GaussianBlur(7)), float) / 255
    wide = np.asarray(img.filter(ImageFilter.GaussianBlur(22)), float) / 255
    return picture((226, 246, 255), np.clip(sharp + halo * 0.7 + wide * 0.6, 0, 1))


# ---- its stone ----

def grain(base, seed, amp, bands=0.0):
    rough, wide = field(16, 0.5, seed), field(16, 1.3, seed + 1, 3)
    tone = 1 + (rough - 0.5) * amp + (wide - 0.5) * bands
    return np.clip(np.array(base)[None, None] * tone[..., None], 0, 255)


def tile(rgb):
    return picture(rgb, np.ones((16, 16)))


def jade():
    img = tile(grain((176, 208, 192), 801, 0.13, 0.2))
    d = ImageDraw.Draw(img)
    for x, y in ((2, 3), (3, 4), (4, 4), (5, 5), (10, 10), (11, 10), (12, 11), (13, 11), (9, 2), (10, 1)):
        d.point((x, y), fill=(214, 236, 224, 255))
    return img


def slate():
    img = tile(grain((84, 98, 114), 811, 0.2, 0.34))
    rnd = random.Random(5)
    for _ in range(26):   # frost caught in the grain
        x, y, w = rnd.randrange(16), rnd.randrange(16), rnd.randint(1, 3)
        for i in range(w):
            img.putpixel(((x + i) % 16, y), rnd.choice(((150, 172, 190, 255), (190, 210, 224, 255), (120, 140, 158, 255))))
    return img


def rune():
    img = tile(grain((92, 116, 132), 821, 0.12))
    d = ImageDraw.Draw(img)
    d.rectangle((0, 0, 15, 15), outline=(66, 86, 104, 255))
    for a in ((7, 2, 7, 13), (8, 2, 8, 13), (4, 4, 11, 4), (3, 8, 12, 8), (5, 11, 10, 11), (3, 6, 3, 10), (12, 6, 12, 10)):
        d.line(a, fill=(150, 240, 250, 255))
    d.rectangle((7, 7, 8, 9), fill=(240, 255, 255, 255))
    return img


def vein():
    img = tile(grain((70, 200, 208), 831, 0.3, 0.3))
    d = ImageDraw.Draw(img)
    for a in ((0, 5, 4, 7), (4, 7, 7, 3), (7, 3, 11, 5), (11, 5, 15, 5), (4, 7, 6, 12), (6, 12, 6, 15), (11, 5, 12, 10), (12, 10, 9, 15), (6, 0, 7, 3)):
        d.line(a, fill=(206, 255, 250, 255))
    return img


def blossom():
    img = Image.new("RGBA", (16, 16))
    rnd = random.Random(12)
    d = ImageDraw.Draw(img)
    for _ in range(9):
        x, y = rnd.randrange(16), rnd.randrange(16)
        d.line((x, y, x + rnd.randint(-5, 5), y + rnd.randint(-5, 5)), fill=(92, 84, 92, 255))
    for _ in range(34):
        x, y = rnd.randrange(16), rnd.randrange(16)
        tone = rnd.choice(((248, 252, 255), (226, 238, 248), (208, 224, 240)))
        for a, b in ((0, 0), (1, 0), (0, 1), (-1, 0), (0, -1)):
            img.putpixel(((x + a) % 16, (y + b) % 16), tone + (255,))
        img.putpixel((x, y), (196, 226, 232, 255))
    return img


def lantern_skin():
    img = tile(grain((190, 240, 228), 841, 0.1))
    d = ImageDraw.Draw(img)
    for x in (0, 5, 10, 15):
        d.line((x, 0, x, 15), fill=(110, 160, 156, 255))
    d.rectangle((6, 5, 9, 10), fill=(244, 255, 252, 255))
    return img


def build(A, D, put, png, lang):
    from gen_passage import box
    from gen_path import add_to_tag
    from gen_trials import self_drop
    lang.update(words(0))
    h = f"{M}:"

    sky = A / "textures/environment/bright_cold"
    for i, slice_ in enumerate(clouds()):
        png(sky / f"cloud_{i}.png", slice_)
    png(sky / "swirl.png", swirl())
    for i in range(3):
        png(sky / f"mandala_{i}.png", mandala(i))

    skins = {"pale_jade_stone": jade(), "frosted_slate": slate(), "frost_rune_stone": rune(), "spirit_vein_ice": vein(),
             "jade_lantern": lantern_skin(), "frost_plum_blossom": blossom()}
    for name, skin in skins.items():
        png(A / f"textures/block/{name}.png", skin)
        model = {"parent": "minecraft:block/cube_all", "textures": {"all": f"{h}block/{name}"}}
        if name == "frost_plum_blossom":
            model = {"parent": "minecraft:block/leaves", "render_type": "minecraft:cutout_mipped", "textures": {"all": f"{h}block/{name}"}}
        if name in ("frost_rune_stone", "spirit_vein_ice"):   # these shine by themselves
            model = {"parent": "minecraft:block/block", "textures": {"particle": f"{h}block/{name}", "all": f"{h}block/{name}"},
                     "elements": [{"from": [0, 0, 0], "to": [16, 16, 16], "light_emission": 13, "faces": {
                         side: {"texture": "#all", "cullface": side} for side in ("north", "south", "east", "west", "up", "down")}}]}
        if name == "jade_lantern":
            model = {"parent": "minecraft:block/block",
                     "textures": {"particle": f"{h}block/{name}", "glow": f"{h}block/{name}", "cap": "minecraft:block/dark_prismarine",
                                  "foot": "minecraft:block/polished_deepslate"},
                     "elements": [box((4, 0, 4), (12, 2, 12), "foot"),
                                  box((4.5, 2, 4.5), (11.5, 10, 11.5), "glow", light_emission=15, shade=False),
                                  box((2, 10, 2), (14, 11.5, 14), "cap"), box((4, 11.5, 4), (12, 13, 12), "cap"),
                                  box((7, 13, 7), (9, 15.5, 9), "cap")]}
        put(A / f"models/block/{name}.json", model)
        put(A / f"models/item/{name}.json", {"parent": f"{h}block/{name}"})
        put(A / f"blockstates/{name}.json", {"variants": {"": {"model": f"{h}block/{name}"}}})
        put(D / f"loot_table/blocks/{name}.json", self_drop(name))
        if name != "frost_plum_blossom":
            add_to_tag(put, D, "mineable/pickaxe", h + name)
    add_to_tag(put, D, "mineable/hoe", h + "frost_plum_blossom")
    add_to_tag(put, D, "leaves", h + "frost_plum_blossom")

    # day and night pass here as they do at home, and it is always cold enough to snow
    put(D / "dimension_type/bright_cold.json", {
        "ultrawarm": False, "natural": False, "coordinate_scale": 1.0, "has_skylight": True, "has_ceiling": False,
        "ambient_light": 0.14, "monster_spawn_light_level": 0, "monster_spawn_block_light_limit": 0, "piglin_safe": True,
        "bed_works": True, "respawn_anchor_works": False, "has_raids": False, "logical_height": 384, "min_y": -64,
        "height": 384, "infiniburn": "#minecraft:infiniburn_overworld", "effects": h + "bright_cold"})
    put(D / "dimension/bright_cold.json", {"type": h + "bright_cold", "generator": {
        "type": h + "bright_cold", "biome_source": {"type": h + "bright_cold"}}})
    for name, (_, _, above, fog) in BIOMES.items():
        # nothing lives here yet: its people and beasts come later
        put(D / f"worldgen/biome/bright_cold_{name}.json", {
            "has_precipitation": name != "chaos_rim", "temperature": -0.6, "downfall": 0.4,
            "effects": {"sky_color": above, "fog_color": fog, "water_color": 0x9CD4E8, "water_fog_color": 0x1C3A50,
                        "grass_color": 0xB4D0C4, "foliage_color": 0xA8C8BC,
                        "mood_sound": {"sound": "minecraft:ambient.cave", "tick_delay": 6000, "block_search_extent": 8, "offset": 2.0}},
            "spawners": {}, "spawn_costs": {}, "carvers": {}, "features": []})
