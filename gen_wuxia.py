"""Courtyard joinery, ceremonial tea service and bilingual Tea Ledger. Called from gen_assets.py."""
import math
import random
from PIL import Image, ImageDraw
from gen_trials import self_drop

M = "immortalpath"
BLOCKS = {
    "moon_gate_block": ("Moon Gate Arch", "月洞门"),
    "cedar_pillar": ("Carved Cedar Pillar", "雕花杉柱"),
    "dougong_bracket": ("Dougong Bracket", "斗拱"),
    "slate_grey_eaves": ("Slate-Grey Eaves", "青灰瓦檐"),
    "jade_glazed_eaves": ("Jade-Glazed Eaves", "翠琉璃瓦檐"),
    "bamboo_fence": ("Iron Bamboo Fence", "铁竹篱"),
    "folded_silk_screen": ("Folded Silk Screen", "折绢屏风"),
    "taihu_rock": ("Taihu Scholar's Rock", "太湖石"),
    "garden_stepping_stone": ("Garden Stepping Stone", "庭院汀步"),
    "lotus_lantern": ("Floating Lotus Lantern", "浮莲灯"),
    "bronze_wind_chime": ("Bronze Wind Chime", "青铜风铃"),
    "calligraphy_desk": ("Calligraphy Desk", "笔墨书案"),
    "instrument_stand": ("Guzheng Stand", "古筝架"),
    "courtyard_banner": ("Courtyard Banner", "庭院酒幡"),
    "pale_plum_tree": ("Pale Plum Sapling", "素梅树苗"),
    "pale_plum_blossoms": ("Pale Plum Blossoms", "素梅花枝"),
    "tea_stove": ("Clay Tea Stove", "陶茶炉"),
    "low_tea_table": ("Low Tea Table", "矮茶几"),
    "bamboo_aqueduct": ("Bamboo Aqueduct", "竹引水渠"),
    "manor_plaque": ("Manor Plaque", "宅院匾额"),
    "incense_burner": ("Incense Burner", "熏香炉"),
    "bitter_tea": ("Bitter Tea", "苦茶叶"),
}
ITEMS = {
    "wooden_dummy": ("Wooden Training Dummy", "木人桩"),
    "iron_bamboo": ("Iron Bamboo", "铁竹"),
    "jade_mulberry": ("Jade Mulberry Silk", "玉桑丝"),
    "spirit_ash": ("Spirit Ash", "灵灰"),
    "spirit_rice": ("Spirit Rice", "灵米"),
    "frost_herb": ("Frost Herb", "霜草"),
    "pale_plum_petal": ("Pale Plum Petal", "素梅花瓣"),
    "lore_slip": ("Lore Slip", "旧闻竹简"),
    "spring_flask": ("Spring Flask", "汲泉壶"),
    "mountain_water": ("Mountain Spring Water", "山泉水"),
    "steeped_teapot": ("Steeped Teapot", "满茶壶"),
}
# The final two fields are visible only after discovering a blend.
BLENDS = {
    "leaf": ("Bitter Leaf", "苦叶清茶", "Bitter Tea and water. Restores a little Qi each second.", "苦茶加水。每秒回复少许灵气。"),
    "mist": ("Morning Mist Tea", "晨雾茶", "Mountain water and Spirit Rice. Clears fatigue and restores 5 extra Qi each second.", "山泉水配灵米。祛除疲劳，每秒额外回复五点灵气。"),
    "plum": ("Plum-Snow Calm", "梅雪安神茶", "Plum petal and Frost Herb. Eases heart tension and halves losses of Karma.", "素梅花瓣配霜草。消减心魔，负面业力减半。"),
    "cinder": ("Cinder-Iron Broth", "烬铁汤", "Ember Ginseng and Spirit Ash. Resists knockback and clears frost.", "焰参与灵灰。抵御击退，驱散寒霜。"),
    "ghost": ("Ghost-Eye Oolong", "鬼眼乌龙", "Venom Lily and bone meal. Spiritual Sense reaches 12 blocks farther and lasts 2s longer.", "毒百合配骨粉。神识多探十二格，延长两秒。"),
    "harmony": ("Five-Flower Harmony", "五花和合茶", "Wood from Bitter Tea plus two distinct non-Wood herbs. Meditation gains 2 extra comprehension per second.", "苦茶属木，另配两味不同的非木灵草。打坐每秒多得两点悟性。"),
    "sword": ("Sharp-Sword Tea", "利剑茶", "Metal infusion. Weapon arts hit 10% harder and Intent Sight sharpens.", "注入金灵。兵器绝技增伤一成，意感更清晰。"),
    "evergreen": ("Evergreen Pulse Tea", "长青脉茶", "Wood infusion. Restores health every 4s and extra Qi each second.", "注入木灵。每四秒回血，每秒额外回气。"),
    "stillwater": ("Stillwater Mind Tea", "止水明心茶", "Water infusion. Parry sooner, with a longer window. Extends a clear mind.", "注入水灵。缩短招架间隔，延长判定与清心时间。"),
    "spark": ("Crimson Spark Tea", "朱火茶", "Fire infusion. Speeds attacks and reduces personal pill refining time by a quarter.", "注入火灵。提高攻速，亲自炼丹用时少四分之一。"),
    "mountain": ("Unmoving Mountain Tea", "不动山茶", "Earth infusion. Greatly increases resistance to knockback.", "注入土灵。大幅抵御击退。"),
    "sky": ("Azure Sky Leaf", "青天叶", "Moon Lotus and amethyst. Three Flowers, Alchemy 1. Widens and prolongs Spiritual Sense.", "月莲配紫水晶。三花境，丹术一级。神识更远更久。"),
    "mirror": ("Heart-Mirror Brew", "心镜茶", "Plum petal and Clear-Heart Pill. Five Energies, 100 comprehension. Calms the heart for breakthrough.", "素梅花瓣配清心丹。五气境，悟性一百。安抚心魔，助益突破。"),
    "heavens": ("Nine-Heavens Dew", "九天露", "Lotus Dew and Spirit Stone. Qi Condensation, Heaven path, Alchemy 5. Arrays burn 30% less fuel.", "莲露配灵石。凝气境，天道，丹术五级。阵法耗能减少三成。"),
}
MESSAGES = {
    "found": ("Tea Ledger · Discovered %s", "茶谱 · 发现%s"),
    "spark": ("A first taste opens the mind", "初尝道茶，心有所悟"),
    "spring": ("Draw from a spring above Y 100 or within Stillwater", "请在高度一百以上或止水洞府中汲泉"),
    "serene": ("Serene Pavilion · A longer, quieter steep", "静亭 · 茶韵悠长，心神宁静"),
    "accept": ("Added · Empty hand to steep, sneak-empty to clear", "已添料 · 空手煮茶，潜行空手清炉"),
    "steep": ("Steeping · Sneak-use plain tea to infuse", "茶已入水 · 潜行使用素茶可注灵"),
    "plain": ("Only the brewer can infuse a plain steep once", "仅煮茶者可为素茶注灵一次"),
    "ash": ("Ash-Water · Match a lit rite and root with 20 Qi", "灰水 · 须契合已点亮的五行与灵根，并有二十灵气"),
    "need": ("Water, Bitter Tea and up to two additions", "清水、苦茶，另可添两味辅料"),
    "heat": ("Use charcoal, a lit campfire or 1–5 Qi pressure", "请添木炭，靠近营火或接入一至五点灵压"),
    "progress": ("Steeping · %s%%", "煮茶中 · %s%%"),
    "busy": ("The kettle is full. Collect the pot with an empty hand.", "炉中有茶，空手取壶。"),
    "full": ("Use a full pot on an empty table", "请将满壶茶倒在空茶几上"),
    "sit": ("Stand beside the table and touch the rim to sit", "站在茶几旁，触碰桌沿坐下"),
    "damage": ("§f%s damage  §6%s posture", "§f伤害 %s  §6架势 %s"),
}
HINTS = [
    ("Rice opens like mist in water drawn above the clouds.", "高山泉水煮灵米，雾自盏中生。"),
    ("The pale plum remembers the herb that grew in frost.", "素梅最念霜中草。"),
    ("Ginseng born of fire still remembers the ashes.", "焰参仍念炉中灰。"),
    ("A poisonous lily and ground bone open the unseen eye.", "毒百合与白骨粉，可开幽冥眼。"),
    ("Bitter Tea is Wood. Invite two other elements into the pot.", "苦茶属木，请别的两行入壶。"),
]


def words(i):
    data = {f"{kind}.{M}.{key}": names[i] for kind, group in (("item", ITEMS), ("block", BLOCKS)) for key, names in group.items()}
    data.update({f"msg.{M}.tea_{key}": msg[i] for key, msg in MESSAGES.items()})
    data.update({f"tea.{M}.hint.{j}": hint[i] for j, hint in enumerate(HINTS)})
    for name, fields in BLENDS.items():
        data[f"tea.{M}.{name}"] = fields[i]
        data[f"tea.{M}.{name}.notes"] = fields[i + 2]
    for key, pair in {
        "pure": ("Pure Steep · %s", "清沏 · %s"), "bitter": ("Bitter Brew", "苦涩茶"),
        "clouded": ("Clouded Tea", "浊茶"), "ash": ("Ash-Water", "灰水"), "dao": ("Dao Grade · %s", "道品 · %s"),
    }.items():
        data[f"tea.{M}.grade.{key}"] = pair[i]
    for key, pair in {
        "tea": ("Tea Ledger", "茶谱"), "tea_left": ("%s seconds left", "余 %s 秒"),
        "tea_empty": ("An unwritten leaf. Take a Lore Slip to the calligraphy desk for a clue.", "此页尚空。携旧闻竹简至书案，可得茶方线索。"),
    }.items():
        data[f"screen.{M}.{key}"] = pair[i]
    data[f"entity.{M}.tea_seat"] = ("Tea Seat", "茶座")[i]
    return data


def recipes(recipe):
    # Vanilla ingredients pass through gen_assets.SHARED to use NeoForge common tags.
    for name, (count, costs) in {
        "iron_bamboo": (4, "bamboo bamboo iron_nugget"),
        "jade_mulberry": (3, "string string green_dye"),
        "spirit_rice": (3, "wheat wheat @dew_grass"),
        "spirit_ash": (3, "charcoal @dew_grass"),
        "frost_herb": (2, "snowball @moon_lotus"),
        "spring_flask": (1, "glass_bottle amethyst_shard"),
        "lore_slip": (1, "bamboo paper ink_sac"),
        "cedar_pillar": (4, "spruce_log spruce_log stick"),
        "dougong_bracket": (3, "@cedar_pillar stick stick"),
        "slate_grey_eaves": (4, "cobbled_deepslate clay_ball"),
        "jade_glazed_eaves": (4, "@slate_grey_eaves green_dye copper_ingot"),
        "moon_gate_block": (8, "calcite calcite stone_bricks clay_ball"),
        "bamboo_fence": (4, "@iron_bamboo @iron_bamboo stick"),
        "bamboo_aqueduct": (3, "@iron_bamboo bamboo stick"),
        "folded_silk_screen": (3, "@iron_bamboo @jade_mulberry paper"),
        "taihu_rock": (1, "cobblestone andesite moss_block"),
        "garden_stepping_stone": (5, "andesite moss_block"),
        "lotus_lantern": (2, "@moon_lotus torch paper"),
        "bronze_wind_chime": (1, "copper_ingot gold_nugget string"),
        "calligraphy_desk": (1, "@cedar_pillar ink_sac paper feather"),
        "instrument_stand": (1, "@cedar_pillar string string copper_ingot"),
        "wooden_dummy": (1, "@cedar_pillar stick hay_block"),
        "courtyard_banner": (2, "@jade_mulberry red_dye stick"),
        "pale_plum_tree": (1, "cherry_sapling @dew_grass"),
        "tea_stove": (1, "brick brick clay_ball copper_ingot"),
        "low_tea_table": (1, "@cedar_pillar clay_ball clay_ball"),
        "manor_plaque": (1, "@cedar_pillar gold_ingot paper"),
        "incense_burner": (1, "copper_ingot @spirit_ash stick"),
    }.items():
        recipe(name, [M + ":" + t[1:] if t.startswith("@") else "minecraft:" + t for t in costs.split()], name, count)

COLORS = {
    "cedar": "85402c", "ebony": "482725", "gold": "d69a48", "ivory": "eee1c3", "slate": "364151",
    "stone": "777a79", "moss": "758547", "jade": "297565", "glaze": "569789", "bamboo": "aba05e",
    "bronze": "aa6837", "petal": "f797a6", "pink": "ffe4de", "amber": "ffce70", "clay": "a54b36",
    "red": "922a27", "ink": "252030", "steam": "b4e1de", "tea": "ae6022", "leaf": "3a673d",
}
FACES = ("up", "down", "north", "east", "south", "west")
DIRECTIONS = ("north", "east", "south", "west")


def textures(A, png):
    rng = random.Random(98)
    for key, hex_color in COLORS.items():
        img = Image.new("RGBA", (16, 16))
        base = bytes.fromhex(hex_color)
        for x in range(16):
            for y in range(16):
                light = rng.randrange(-7, 8)
                if key in ("bamboo", "cedar", "ebony"):
                    light += (x * 13 % 9 - 4) * 3
                    if key == "bamboo" and y in (2, 3):
                        light += 19 if y == 2 else -24
                if key in ("jade", "slate", "glaze"):
                    light += 22 if x % 8 == 1 else -17 if x % 8 == 6 else 0
                img.putpixel((x, y), tuple(min(255, max(0, c + light)) for c in base) + (255,))
        png(A / f"textures/block/court_{key}.png", img)
    for n, bg in enumerate(("red", "jade", "ink", "gold")):
        img = Image.new("RGBA", (16, 16), "#" + COLORS[bg])
        d = ImageDraw.Draw(img)
        ink = "#422728" if n == 3 else "#ffe5a2"
        d.rectangle((1, 0, 14, 15), outline=ink)
        # A hand-lettered tea sign on the vertical silk.
        for path in [[(4, 3), (11, 3)], [(6, 2), (6, 4)], [(9, 2), (9, 4)], [(4, 8), (7, 5), (8, 5), (11, 8)],
                     [(4, 9), (11, 9)], [(7, 7), (7, 13)], [(6, 10), (4, 12)], [(9, 10), (11, 12)]]:
            d.line(path, ink)
        png(A / f"textures/block/court_banner{n}.png", img)
    for key in ("silk", "plaque", "blossom", "scroll", "strings"):
        img = Image.new("RGBA", (16, 16), "#eeddb4" if key in ("silk", "scroll") else "#603128")
        d = ImageDraw.Draw(img)
        if key == "silk":
            d.polygon([(0, 13), (6, 5), (11, 12), (14, 7), (16, 10), (16, 16), (0, 16)], "#799384")
            d.polygon([(0, 10), (4, 8), (11, 15), (16, 11), (16, 16), (0, 16)], "#415d58")
            d.ellipse((10, 2, 12, 4), "#c55838")
        if key in ("plaque", "scroll"):
            ink = "#ecbb70" if key == "plaque" else "#32252c"
            for x in (4, 8, 12):
                d.line((x, 3, x, 12), ink)
                for y in (4, 7, 10):
                    d.line((x - 1, y, x + 1, y - rng.randrange(2)), ink)
            d.rectangle((1, 11, 2, 13), "#bf4435")
        if key == "strings":
            for z in range(1, 16, 2):
                d.line((0, z, 15, z), "#e7bd83")
                d.point((6 + z // 4, z), "#352025")
        if key == "blossom":
            d.rectangle((0, 0, 15, 15), "#655356")
            for _ in range(92):
                x, y = rng.randrange(16), rng.randrange(16)
                d.rectangle((x, y, x + rng.randrange(3), y + 1), rng.choice(
                    ["#ffefdc", "#df9fa8", "#fbc8cc", "#ffeded", "#d29191", "#00000000"]))
        png(A / f"textures/block/court_{key}.png", img)


def icons(A, png, put):
    for name in [*ITEMS, "bitter_tea"]:
        img = Image.new("RGBA", (16, 16))
        d = ImageDraw.Draw(img)
        dark, ivory, gold = "#38222a", "#fdf0d0", "#e6ac58"
        if name in ("bitter_tea", "frost_herb", "pale_plum_petal"):
            base, mid, light = {"bitter_tea": ("#234939", "#448751", "#c0da77"),
                "frost_herb": ("#445782", "#75bdce", "#ecffff"),
                "pale_plum_petal": ("#ba596c", "#ffb7c2", "#fff2ee")}[name]
            if name == "pale_plum_petal":
                d.polygon([(3, 12), (3, 6), (8, 2), (10, 4), (13, 3), (14, 8), (9, 12)], mid, base)
                d.line([(4, 11), (6, 7), (9, 5)], light, 2)
            else:
                for x, y in [(4, 3), (10, 1), (14, 6)]:
                    d.polygon([(6, 13), (x-3, y+4), (x, y), (x+1, y+4)], mid, base)
                    d.line((6, 13, x, y+2), light)
                d.line((6, 10, 4, 15), gold, 2)
        elif name in ("spirit_ash", "spirit_rice"):
            d.polygon([(1, 12), (6, 5), (10, 6), (14, 13), (8, 15)], "#77717d" if name == "spirit_ash" else "#d1ac74", dark)
            for x, y in [(4, 10), (7, 7), (9, 11), (6, 12), (11, 12), (9, 8)]:
                d.line((x, y, x+1, y-1), "#b1c1cc" if name == "spirit_ash" else ivory, 2)
        elif name in ("iron_bamboo", "lore_slip"):
            for i in range(3):
                x = 2 + 4*i
                d.rectangle((x, 2+i, x+3, 13+i), "#688144" if name == "iron_bamboo" else "#d0a15b", dark)
                d.line((x+1, 4+i, x+1, 10+i), ivory)
            d.line((2, 8, 13, 9), "#922b22", 2)
        elif name == "wooden_dummy":
            d.rectangle((5, 1, 10, 14), "#954f31", dark)
            d.rectangle((1, 5, 14, 7), "#cd8543", dark)
            d.rectangle((5, 9, 10, 10), "#a6282c")
            d.rectangle((3, 13, 12, 15), "#703523", dark)
        elif name == "jade_mulberry":
            for i in range(3):
                d.ellipse((1+i*3, 6-i*2, 9+i*3, 13-i*2), "#55a48e", dark)
                d.arc((2+i*3, 7-i*2, 8+i*3, 12-i*2), 45, 220, ivory)
        else:
            pot = name == "steeped_teapot"
            if pot:
                d.ellipse((0, 6, 7, 12), outline=dark, width=2)
                d.polygon([(10, 8), (15, 4), (15, 7), (11, 12)], "#a04432", dark)
            d.ellipse((3, 5, 12, 14), "#c86245" if pot else "#4b9bad" if name == "mountain_water" else "#c6cfc0", dark)
            d.rectangle((5, 3, 10, 6), "#702f2d" if pot else "#6090a0", dark)
            d.rectangle((5, 2, 10, 3), gold, dark)
            d.line((5, 8, 5, 10), ivory)
            d.line((6, 12, 10, 12), gold)
        png(A / f"textures/item/{name}.png", img)
        put(A / f"models/item/{name}.json", {"parent": "minecraft:item/generated",
                                             "textures": {"layer0": f"{M}:item/{name}"}})


def box(t, x, y, z, X, Y, Z, front=None):
    faces = {side: {"texture": "#" + t} for side in FACES}
    if front:
        faces["north"] = {"texture": "#" + front, "uv": [0, 0, 16, 16]}
        faces["south"] = faces["north"]
    return {"from": [x, y, z], "to": [X, Y, Z], "faces": faces}


def build(A, D, put, png, recipe, lang, patch):
    textures(A, png)
    icons(A, png, put)
    recipes(recipe)
    patch("bitter_tea", 21)
    lang.update(words(0))
    path = f"{M}:block/"

    def model(name, elements):
        keys = {face["texture"][1:] for part in elements for face in part["faces"].values()}
        tex = {key: path + "court_" + key for key in sorted(keys)}
        tex["particle"] = path + "court_" + elements[0]["faces"]["up"]["texture"][1:]
        put(A / f"models/block/{name}.json", {"parent": "minecraft:block/block", "textures": tex,
            "elements": elements, "render_type": "minecraft:cutout"})

    def variants(name, bodies, state=None, facing=True, icon=0):
        states = {}
        for i, parts in enumerate(bodies):
            key = name if state is None else f"{name}_{i}"
            model(key, parts)
            for j, direction in enumerate(DIRECTIONS if facing else ("",)):
                condition = [f"facing={direction}"] if direction else []
                if state:
                    condition.append(f"{state}={i}")
                states[",".join(condition)] = {"model": path + key, "y": j*90}
        put(A / f"blockstates/{name}.json", {"variants": states})
        put(A / f"models/item/{name}.json", {"parent": path + (f"{name}_{icon}" if state else name)})

    def single(name, parts, facing=True):
        variants(name, [parts], facing=facing)

    for name in BLOCKS:
        put(D / f"loot_table/blocks/{name}.json", self_drop(name))
    put(D.parent / "minecraft/tags/block/fences.json", {"values": [f"{M}:bamboo_fence"]})
    put(D.parent / "minecraft/tags/block/wooden_fences.json", {"values": [f"{M}:bamboo_fence"]})
    put(A / "blockstates/bitter_tea.json", {"variants": {"": {"model": path+"bitter_tea"}}})
    put(A / "models/block/bitter_tea.json", {"parent": "minecraft:block/cross", "render_type": "minecraft:cutout",
                                             "textures": {"cross": f"{M}:item/bitter_tea"}})
    single("cedar_pillar", [box("cedar", 3, 0, 3, 13, 16, 13)] +
           [box("ebony", 2, y, 2, 14, y+2, 14) for y in (0, 14)] +
           [box("gold", 2.5, y, 2.5, 13.5, y+1, 13.5) for y in (2, 13)])
    single("dougong_bracket", [box("ebony", 3, 0, 3, 13, 3, 13), box("cedar", 5, 3, 1, 11, 7, 15),
           box("red", 1, 7, 4, 15, 10, 12), box("gold", 0, 14, 0, 16, 16, 16)] +
           [box("cedar", x, 10, 0, x+4, 14, 16) for x in (0, 6, 12)] +
           [box("ebony", x, 4, 5, x+3, 7, 11) for x in (1, 12)])
    for name, color, ridge in [("slate_grey_eaves", "slate", "stone"), ("jade_glazed_eaves", "jade", "glaze")]:
        parts = [box("ebony", 0, 0, 5, 16, 4, 13), box("gold", 0, 4, 4, 16, 5, 14),
                 box("cedar", 0, 5, 2, 16, 6, 16), box("ebony", 0, 6, 8, 16, 8, 16),
                 box("ebony", 0, 6, 2, 16, 8, 4), box("cedar", 0, 8, 12, 16, 11, 16)]
        for i, h in enumerate([10, 8, 10, 13]):
            parts.append(box(color, 0, h-2, 4*i, 16, h, 4*i+4))
            for x in (1, 5, 9, 13):
                parts.append(box(ridge, x, h, 4*i, x+2, h+1.5, 4*i+4))
                if i == 0:
                    parts.append(box("gold", x, h-1, -0.5, x+2, h+1, 0))
        single(name, parts)
    corners = []
    for col, row in [(0,2), (1,2), (2,2), (2,1), (2,0), (1,0), (0,0), (0,1)]:
        parts = []
        for x in range(0, 16, 2):
            for y in range(0, 16, 2):
                r = math.hypot(16*col+x-23, 16*row+y-23)
                if 19 <= r <= 24:
                    edge = r < 21
                    parts.append(box("stone" if edge else "ivory", 14-x, y, 3 if edge else 4, 16-x, y+2, 13 if edge else 12))
        corners.append(parts)
    variants("moon_gate_block", corners, "part")
    rails = [{"apply": {"model": path+"bamboo_fence_post"}}]
    model("bamboo_fence_post", [box("bamboo", 6, 0, 6, 10, 16, 10), box("ebony", 5.5, 12, 5.5, 10.5, 14, 10.5)])
    model("bamboo_fence_link", [box("bamboo", 7, y, 0, 9, y+2, 6) for y in (4, 11)] +
          [box("bamboo", 7, 2, 1, 9, 15, 3)])
    for j, side in enumerate(DIRECTIONS):
        rails.append({"when": {side: "true"}, "apply": {"model": path+"bamboo_fence_link", "y": 90*j}})
    put(A / "blockstates/bamboo_fence.json", {"multipart": rails})
    put(A / "models/item/bamboo_fence.json", {"parent": "minecraft:block/fence_inventory",
                                             "textures": {"texture": path+"court_bamboo"}})
    single("folded_silk_screen", [box("ivory", 1, 1, 7, 15, 15, 9, "silk")] +
           [box("ebony", x, 0, 6, x+1, 16, 10) for x in (0, 15)] +
           [box("cedar", 1, y, 6, 15, y+1, 10) for y in (0, 15)] +
           [box("gold", x, 1, 6.5, x+0.5, 15, 9.5) for x in (4, 11.5)])
    single("bamboo_aqueduct", [box("bamboo", 3, 1, 0, 13, 3, 16), box("steam", 5, 3, 0, 11, 5, 16)] +
           [box("bamboo", x, 2, 0, x+2, 8, 16) for x in (3, 11)])
    single("manor_plaque", [box("cedar", 2, 3, 6, 14, 14, 10, "plaque"), box("ebony", 1, 14, 5, 15, 16, 11),
           box("gold", 1, 2, 5, 15, 3, 11), box("ebony", 4, 0, 6, 12, 2, 10)])
    single("garden_stepping_stone", [box("slate", 2, 0, 2, 14, 2, 14), box("stone", 1, 1, 4, 15, 3, 12),
           box("stone", 3, 2, 1, 13, 3, 4), box("moss", 4, 2, 12, 13, 3, 15)])
    single("taihu_rock", [box("slate", 2, 0, 3, 14, 4, 14), box("stone", 2, 4, 5, 6, 12, 11),
           box("moss", 2, 12, 5, 6, 13, 11), box("stone", 10, 4, 4, 13, 10, 10),
           box("slate", 6, 9, 5, 10, 12, 12), box("stone", 7, 12, 5, 12, 15, 11),
           box("moss", 7, 15, 5, 12, 16, 11), box("moss", 6, 4, 7, 10, 5, 14)])


    single("lotus_lantern", [box("jade", 2, 0, 3, 14, 1, 13), box("amber", 5, 1, 5, 11, 6, 11),
           box("ivory", 7, 6, 7, 9, 8, 9)] +
           [box("petal", x, 1, z, x+4, 4, z+4) for x in (2, 10) for z in (2, 10)] +
           [box("pink", x, 1, z, x+4, 5, z+4) for x, z in [(6,1), (6,11), (1,6), (11,6)]], False)
    single("bronze_wind_chime", [box("ebony", 7.5, 13, 7.5, 8.5, 16, 8.5), box("bronze", 6, 10, 6, 10, 13, 10),
           box("gold", 5, 9, 5, 11, 10, 11), box("ink", 7.5, 5, 7.5, 8.5, 9, 8.5),
           box("red", 6.5, 0, 7.5, 9.5, 6, 8.5), box("gold", 7, 2, 7.25, 9, 3, 8.75)])
    variants("courtyard_banner", [[box("ebony", 0, 15, 7, 16, 16, 9),
             box("red", 1, 1, 7.5, 15, 15, 8.5, f"banner{i}"),
             box("gold", 1, 0, 7, 15, 1, 9)] for i in range(4)], "color")
    single("incense_burner", [box("bronze", 4, 1, 4, 12, 5, 12), box("gold", 3, 5, 3, 13, 6, 13),
           box("ink", 4, 6, 4, 12, 6.5, 12), box("bronze", 6, 0, 6, 10, 1, 10)] +
           [box("cedar", x, 6.5, 8, x+0.5, 11, 8.5) for x in (6, 8, 10)])

    def table(height):
        return [box("cedar", 0, height-2, 0, 16, height, 16), box("gold", 1, height-3, 1, 15, height-2, 15)] + [
            box("ebony", x, 0, z, x+2, height-3, z+2) for x in (1, 13) for z in (1, 13)]

    single("calligraphy_desk", table(9) + [box("scroll", 3, 9, 2, 11, 9.3, 14),
           box("ink", 12, 9, 6, 15, 10, 10), box("bamboo", 12, 10, 8, 13, 15, 9),
           box("ivory", 2, 9, 2, 3, 10, 14), box("ivory", 11, 9, 2, 12, 10, 14)])
    single("instrument_stand", table(7) + [box("ebony", 0, 7, 3, 16, 10, 13),
           box("strings", 1, 10, 3, 15, 10.25, 13)] +
           [box("gold", x, 10, 3, x+1, 11, 13) for x in (0, 15)])
    variants("low_tea_table", [table(8) + [box("jade", 1, 8, 1, 15, 8.15, 15)] +
             [part for x, z in [(4,4), (12,4), (4,12), (12,12)][:cups] for part in [
                 box("ivory", x-1.5, 8.15, z-1.5, x+1.5, 10, z+1.5),
                 box("tea", x-1, 10, z-1, x+1, 10.1, z+1)]] for cups in range(5)], "cups", False, 3)
    single("tea_stove", [box("clay", 2, 0, 2, 14, 6, 14), box("ebony", 5, 1, 1.8, 11, 4, 2),
           box("amber", 6, 2, 1.7, 10, 3, 1.8), box("bronze", 1, 6, 1, 15, 7, 15),
           box("slate", 3, 7, 3, 13, 12, 13), box("jade", 4, 12, 4, 12, 13, 12),
           box("gold", 7, 13, 7, 9, 14, 9), box("slate", 12, 10, 6, 15, 12, 9),
           box("slate", 14, 12, 6, 16, 14, 9), box("ebony", 2, 10, 7, 3, 16, 9),
           box("ebony", 3, 15, 7, 13, 16, 9), box("ebony", 13, 10, 7, 14, 16, 9)], False)
    variants("pale_plum_tree", [[box("ebony", 7, 0, 7, 9, 8, 9), box("blossom", 4, 7, 4, 12, 12, 12)],
             [box("cedar", 6, 0, 6, 10, 12, 10), box("blossom", 2, 10, 2, 14, 15, 14)],
             [box("ebony", 3, 0, 3, 13, 16, 13), box("cedar", 2, 0, 2, 14, 4, 14)]], "age", False)
    single("pale_plum_blossoms", [box("blossom", 1, 2, 1, 15, 14, 15),
           box("blossom", 0, 5, 2, 16, 12, 14), box("blossom", 2, 4, 0, 14, 11, 16),
           box("blossom", 4, 0, 3, 12, 16, 13), box("blossom", 1, 0, 9, 6, 2, 15)], False)

