"""Writes the mod's original textures, models, language file, recipes and loot.  Run: python gen_assets.py"""
import gzip, json, random, struct
from pathlib import Path
from PIL import Image

RES = Path(__file__).parent / "src/main/resources"
A, D = RES / "assets/immortalpath", RES / "data/immortalpath"
ID = "immortalpath"


def put(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2, ensure_ascii=False), encoding="utf-8")


def png(path, img):
    path.parent.mkdir(parents=True, exist_ok=True)
    img.save(path)


def noisy(img, box, color, amp=10, seed=0):
    rnd = random.Random(seed)
    for x in range(box[0], box[0] + box[2]):
        for y in range(box[1], box[1] + box[3]):
            n = rnd.randint(-amp, amp)
            img.putpixel((x, y), tuple(max(0, min(255, c + n)) for c in color) + (255,))


def fill(img, color, x, y, w, h):
    for i in range(x, x + w):
        for j in range(y, y + h):
            img.putpixel((i, j), color + (255,))


# blocks
gate = Image.new("RGBA", (16, 16))
noisy(gate, (0, 0, 16, 16), (92, 52, 44), 12, 1)
fill(gate, (40, 28, 30), 0, 0, 16, 2)
fill(gate, (40, 28, 30), 0, 14, 16, 2)
for x, y, w, h in [(3, 4, 10, 1), (4, 6, 8, 1), (5, 7, 1, 6), (10, 7, 1, 6), (7, 9, 2, 2)]:
    fill(gate, (240, 150, 60), x, y, w, h)
png(A / "textures/block/sect_gate.png", gate)
stele = Image.new("RGBA", (16, 16))
noisy(stele, (0, 0, 16, 16), (74, 84, 98), 10, 2)
for x, y, w, h in [(7, 2, 2, 12), (4, 4, 8, 1), (5, 8, 6, 1), (3, 12, 10, 1)]:
    fill(stele, (110, 240, 255), x, y, w, h)
png(A / "textures/block/spirit_stele.png", stele)


def book(cover, mark):
    img = Image.new("RGBA", (16, 16))
    noisy(img, (3, 2, 10, 12), cover, 8, 3)
    fill(img, (230, 220, 190), 12, 3, 1, 11)
    fill(img, (230, 220, 190), 4, 14, 9, 1)
    fill(img, (240, 235, 215), 5, 4, 3, 8)
    for x, y in mark:
        fill(img, cover, x, y, 1, 1)
    for y in (3, 6, 9, 12):
        fill(img, (40, 30, 30), 3, y, 1, 1)
    return img


manuals = {
    "reed_step": ((70, 140, 90), [(5, 6), (6, 7), (7, 8)]),
    "quarry_palm": ((130, 110, 90), [(6, 6), (6, 7), (5, 8), (7, 8)]),
    "oxhide_breath": ((150, 80, 50), [(5, 5), (7, 5), (6, 8)]),
    "third_ripple": ((60, 90, 160), [(5, 5), (6, 7), (7, 9)]),
    "severing_arc": ((160, 50, 60), [(5, 9), (6, 8), (7, 7)]),
    "gale_thrust": ((60, 130, 150), [(6, 5), (6, 7), (6, 9)]),
    "hunting_star": ((90, 60, 140), [(6, 5), (5, 7), (7, 7), (6, 9)]),
    "gale_fan": ((190, 80, 60), [(5, 7), (6, 6), (7, 7), (6, 8)]),
    "turning_canopy": ((180, 140, 60), [(5, 6), (6, 5), (7, 6), (6, 7), (6, 8)]),
    "void_step": ((40, 24, 70), [(5, 9), (6, 8), (7, 7), (6, 5), (7, 5)]),
    "thunder_palm": ((200, 150, 40), [(6, 5), (5, 6), (6, 7), (7, 8), (6, 9)]),
    "seven_thunders": ((90, 60, 150), [(5, 5), (7, 5), (6, 7), (5, 9), (7, 9)]),
    "thunder_palace": ((60, 70, 140), [(6, 5), (5, 6), (7, 6), (5, 7), (7, 7), (5, 8), (6, 8), (7, 8)]),
    "thunder_body": ((230, 190, 70), [(7, 5), (6, 6), (5, 7), (6, 7), (7, 8), (6, 9)]),
    "call_the_wind": ((120, 190, 165), [(4, 5), (5, 6), (7, 5), (8, 6), (5, 8), (6, 9), (8, 8)]),
    "magic_arsenal": ((90, 20, 34), [(6, 4), (6, 5), (6, 6), (6, 7), (5, 8), (7, 8), (6, 9)]),
    "ice_seal": ((90, 150, 200), [(6, 4), (4, 6), (8, 6), (6, 6), (5, 8), (7, 8), (6, 9)]),
    "azure_body": ((30, 120, 165), [(6, 4), (5, 6), (7, 6), (6, 7), (4, 8), (8, 8), (6, 9)]),
}
for name, (cover, mark) in manuals.items():
    png(A / f"textures/item/manual_{name}.png", book(cover, mark))

jade = Image.new("RGBA", (16, 16))
for x in range(16):
    for y in range(16):
        d = abs(x - 7.5) + abs(y - 7.5)
        if d < 7:
            shade = int(235 - d * 18)
            jade.putpixel((x, y), (shade // 2, shade, int(shade * 0.8), 255))
fill(jade, (245, 215, 120), 7, 5, 2, 6)
png(A / "textures/item/ancient_inheritance.png", jade)


# 64x64 player-layout skins for the sect
def part(img, u, v, w, h, d, color, seed):
    noisy(img, (u + d, v, w, d), color, 8, seed)
    noisy(img, (u + d + w, v, w, d), color, 8, seed + 1)
    noisy(img, (u, v + d, 2 * d + 2 * w, h), color, 8, seed + 2)


def skin(robe, trim, hair):
    img = Image.new("RGBA", (64, 64))
    flesh = (222, 170, 135)
    part(img, 0, 0, 8, 8, 8, flesh, 10)
    noisy(img, (8, 0, 8, 8), hair, 6, 11)
    noisy(img, (0, 8, 32, 2), hair, 6, 12)
    noisy(img, (24, 8, 8, 8), hair, 6, 13)
    for x in (9, 13):
        fill(img, (250, 250, 250), x, 12, 2, 1)
    fill(img, (40, 30, 30), 10, 12, 1, 1)
    fill(img, (40, 30, 30), 13, 12, 1, 1)
    fill(img, (150, 90, 75), 11, 14, 2, 1)
    part(img, 16, 16, 8, 12, 4, robe, 20)
    fill(img, trim, 20, 28, 8, 2)
    fill(img, trim, 23, 20, 2, 8)
    for u, v, color in [(40, 16, robe), (32, 48, robe), (0, 16, (45, 40, 48)), (16, 48, (45, 40, 48))]:
        part(img, u, v, 4, 12, 4, color, 30 + u + v)
        if color == robe:
            fill(img, flesh, u, v + 13, 16, 3)
            fill(img, trim, u, v + 11, 16, 2)
    return img


png(A / "textures/entity/sect_disciple.png", skin((126, 66, 50), (230, 140, 60), (30, 24, 30)))
png(A / "textures/entity/sect_master.png", skin((52, 36, 46), (232, 190, 90), (200, 200, 205)))

# models and blockstates
for b in ("sect_gate", "spirit_stele"):
    put(A / f"blockstates/{b}.json", {"variants": {"": {"model": f"{ID}:block/{b}"}}})
    put(A / f"models/block/{b}.json", {"parent": "minecraft:block/cube_all", "textures": {"all": f"{ID}:block/{b}"}})
    put(A / f"models/item/{b}.json", {"parent": f"{ID}:block/{b}"})
for i in [f"manual_{m}" for m in manuals] + ["ancient_inheritance"]:
    put(A / f"models/item/{i}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"{ID}:item/{i}"}})

skills = {"reed_step": "Reed Step", "quarry_palm": "Quarry Palm", "oxhide_breath": "Oxhide Breath",
          "qi_edge": "Qi Edge", "third_ripple": "Third Ripple"}
lang = {
    "itemGroup.immortalpath": "Cultivation: Immortal Path",
    "block.immortalpath.sect_gate": "Cinder Gate (Sect Challenge)",
    "block.immortalpath.spirit_stele": "Spirit Stele",
    "item.immortalpath.ancient_inheritance": "Ancient Inheritance",
    "entity.immortalpath.sect_disciple": "Cinder Gate Outer Disciple",
    "entity.immortalpath.sect_master": "Cinder Gate Master",
    "entity.immortalpath.master_name_cinder": "Elder Hou of the Cinder Gate",
    "key.categories.immortalpath": "Immortal Path",
    "hud.immortalpath.energy": "Inner energy %s/%s",
    "hud.immortalpath.training": "Training %s",
    "hud.immortalpath.combo": "3rd sword hit",
}
for k, v in skills.items():
    lang[f"skill.immortalpath.{k}"] = v
    lang[f"key.immortalpath.{k}"] = v
    if k in manuals:
        lang[f"item.immortalpath.manual_{k}"] = f"Manual: {v}"
for k, v in {"mortal": "Mortal", "three_flowers": "Three Flowers Gather at the Summit",
             "five_energies": "Five Energies Converging at the Origin", "pinnacle": "Ultimate Pinnacle",
             "qi_condensation": "Qi Condensation Cultivator"}.items():
    lang[f"rank.immortalpath.{k}"] = v
for k in ("metal", "wood", "water", "fire", "earth"):
    lang[f"root.immortalpath.{k}"] = k.title()
for k, v in {
    "learned": "You have learned %s",
    "awaken": "The mortal world falls away. A spirit root stirs in you, still asleep: meditate beside an element to wake it.",
    "root_gathers": "%s qi gathers at your root: %s%%",
    "root_nothing": "The qi here has no nature. Sit by fire, water, trees, metal or deep stone.",
    "root_wakes": "Your spirit root wakes: %s. It will be so for the rest of this life.",
    "not_learned": "You have not learned that skill", "rank_too_low": "Your body is not ready for that skill",
    "cooling": "Your breath has not settled", "no_energy": "Not enough inner energy",
    "disciples_first": "Defeat the disciples before challenging the master",
    "sect_defeated_cinder": "You have bested the Cinder Gate Sect","challenge_active": "A challenge is already under way",
    "challenge_begin_cinder": "The Cinder Gate Sect answers your challenge!","already_awakened": "You already walk the immortal road",
}.items():
    lang[f"msg.immortalpath.{k}"] = v
put(A / "lang/en_us.json", lang)


# vanilla materials that other mods have their own versions of, and the shared tag that covers them all
SHARED = {f"minecraft:{item}": f"c:{tag}" for item, tag in {
    "iron_ingot": "ingots/iron", "gold_ingot": "ingots/gold", "copper_ingot": "ingots/copper",
    "iron_nugget": "nuggets/iron", "stick": "rods/wooden", "leather": "leathers", "string": "strings",
    "feather": "feathers", "bone": "bones", "amethyst_shard": "gems/amethyst", "lapis_lazuli": "gems/lapis",
    "diamond": "gems/diamond", "gold_block": "storage_blocks/gold", "cobblestone": "cobblestones",
    "cobbled_deepslate": "cobblestones/deepslate", "ender_pearl": "ender_pearls", "nether_star": "nether_stars",
    "wheat": "crops/wheat", "netherite_ingot": "ingots/netherite", "blaze_rod": "rods/blaze"}.items()}


def recipe(name, ingredients, result, count=1):
    put(D / f"recipe/{name}.json", {"type": "minecraft:crafting_shapeless", "category": "misc",
                                    "ingredients": [{"tag": SHARED[i]} if i in SHARED else {"item": i}
                                                    for i in ingredients],
                                    "result": {"id": f"{ID}:{result}", "count": count}})


recipe("manual_reed_step", ["minecraft:book", "minecraft:feather"], "manual_reed_step")
recipe("manual_quarry_palm", ["minecraft:book", "minecraft:cobblestone"], "manual_quarry_palm")
recipe("manual_oxhide_breath", ["minecraft:book", "minecraft:leather"], "manual_oxhide_breath")
recipe("sect_gate", ["minecraft:stone_bricks", "minecraft:stone_bricks", "minecraft:iron_ingot", "minecraft:charcoal"], "sect_gate")
recipe("spirit_stele", ["minecraft:cobbled_deepslate", "minecraft:cobbled_deepslate", "minecraft:amethyst_shard", "minecraft:gold_ingot"], "spirit_stele")

for b in ("sect_gate", "spirit_stele"):
    put(D / f"loot_table/blocks/{b}.json", {"type": "minecraft:block", "pools": [
        {"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{ID}:{b}"}],
         "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
put(RES / "data/minecraft/tags/block/mineable/pickaxe.json", {"values": [f"{ID}:sect_gate", f"{ID}:spirit_stele"]})


def drop(entity, item, chance=None):
    pool = {"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{ID}:{item}"}]}
    if chance:
        pool["conditions"] = [{"condition": "minecraft:random_chance", "chance": chance}]
    put(D / f"loot_table/entities/{entity}.json", {"type": "minecraft:entity", "pools": [pool]})


drop("sect_master", "manual_third_ripple")
drop("sect_disciple", "manual_oxhide_breath", 0.1)

put(D / "loot_table/chests/inheritance.json", {"type": "minecraft:chest", "pools": [
    {"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{ID}:ancient_inheritance"}],
     "conditions": [{"condition": "minecraft:random_chance", "chance": 0.06}]}]})
chests = ["simple_dungeon", "stronghold_library", "desert_pyramid", "jungle_temple", "abandoned_mineshaft", "ancient_city"]
put(D / "loot_modifiers/inheritance.json", {"type": "neoforge:add_table", "table": f"{ID}:chests/inheritance", "conditions": [
    {"condition": "minecraft:any_of", "terms": [{"condition": "neoforge:loot_table_id", "loot_table_id": f"minecraft:chests/{c}"} for c in chests]}]})
put(RES / "data/neoforge/loot_modifiers/global_loot_modifiers.json", {"replace": False, "entries": [f"{ID}:inheritance"]})


# 9x6x9 stone-floored structure for the game tests (minimal NBT writer)
def name(s):
    b = s.encode()
    return struct.pack(">H", len(b)) + b


def tag(t, key, payload):
    return bytes([t]) + name(key) + payload


def int_list(values):
    return bytes([3]) + struct.pack(">i", len(values)) + b"".join(struct.pack(">i", v) for v in values)


def compound_list(items):
    return bytes([10]) + struct.pack(">i", len(items)) + b"".join(i + b"\0" for i in items)


blocks = [tag(9, "pos", int_list([x, 0, z])) + tag(3, "state", struct.pack(">i", 0)) for x in range(9) for z in range(9)]
root = (tag(3, "DataVersion", struct.pack(">i", 3955)) + tag(9, "size", int_list([9, 6, 9]))
        + tag(9, "palette", compound_list([tag(8, "Name", name("minecraft:stone"))]))
        + tag(9, "blocks", compound_list(blocks)) + tag(9, "entities", compound_list([])))
(D / "structure").mkdir(parents=True, exist_ok=True)
(D / "structure/empty.nbt").write_bytes(gzip.compress(bytes([10]) + name("") + root + b"\0"))


# ---- the mortal world: herbs, pills, poison, the spear and beasts ----
def sprite(rows, colors):
    """Draws a 16x16 sprite from text rows; '.' is transparent."""
    img = Image.new("RGBA", (16, 16))
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch != ".":
                img.putpixel((x, y), colors[ch] + (255,))
    return img


herbs = {
    "dew_grass": sprite(["", "", ".......w........", "......wbw.......", ".......w....w...", "...w...g...wbw..",
                         "..wbw..g....w...", "...w...g....g...", "...g..ggg..gg...", "...gg..g..gg....",
                         "....gg.g.gg.....", ".....ggggg......", "..gg..ggg..gg...", "...gggggggggg...",
                         ".....ggggg......", "......ggg......."],
                        {"g": (70, 150, 90), "b": (150, 230, 255), "w": (225, 250, 255)}),
    "venom_lily": sprite(["", "", "................", "....p......p....", "....pp....pp....", ".....pp..pp.....",
                          "..pp..pppp..pp..", "...ppppyyppppp..", ".....pppppp.....", "......pggp......",
                          ".......gg.......", "..gg...gg...gg..", "...gg..gg..gg...", "....gg.gg.gg....",
                          ".....gggggg.....", ".......gg......."],
                         {"g": (50, 95, 60), "p": (150, 60, 170), "y": (190, 255, 90)}),
}
for h, img in herbs.items():
    png(A / f"textures/block/{h}.png", img)
    put(A / f"blockstates/{h}.json", {"variants": {"": {"model": f"{ID}:block/{h}"}}})
    put(A / f"models/block/{h}.json", {"parent": "minecraft:block/cross", "render_type": "minecraft:cutout",
                                       "textures": {"cross": f"{ID}:block/{h}"}})
    put(A / f"models/item/{h}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"{ID}:block/{h}"}})
    put(D / f"loot_table/blocks/{h}.json", {"type": "minecraft:block", "pools": [
        {"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{ID}:{h}"}],
         "conditions": [{"condition": "minecraft:survives_explosion"}]}]})


def orb(color, mark, radius=5.0):
    img = Image.new("RGBA", (16, 16))
    for x in range(16):
        for y in range(16):
            d = ((x - 7.5) ** 2 + (y - 8) ** 2) ** 0.5
            if d < radius:
                light = 1.25 - d / radius * 0.55 + (0.25 if x < 7 and y < 7 else 0)
                img.putpixel((x, y), tuple(min(255, int(c * light)) for c in color) + (255,))
    for x, y in mark:
        img.putpixel((x, y), (255, 255, 240, 255))
    return img


items = {
    "qi_gathering_pill": orb((80, 180, 230), [(7, 6), (7, 10), (5, 8), (9, 8)]),
    "marrow_washing_pill": orb((230, 190, 80), [(6, 7), (7, 8), (8, 9), (9, 8)]),
    "mending_pill": orb((200, 70, 70), [(7, 7), (7, 8), (7, 9), (6, 8), (8, 8)]),
    "antidote_pill": orb((100, 190, 100), [(6, 8), (7, 9), (8, 8), (9, 7)]),
    "beast_core": orb((220, 100, 40), [(7, 7), (8, 7), (7, 8), (8, 8)], 6.0),
    "venom_sac": orb((110, 150, 50), [(6, 6), (9, 10)], 5.5),
    "venom_paste": sprite(["", "", "", "", ".....wwwwww.....", "......wwww......", ".....cccccc.....",
                           "....cppppppc....", "...cppppppppc...", "...cpplppppgc...", "...cppppppppc...",
                           "...cppppppppc...", "....cppppppc....", ".....cccccc....."],
                          {"w": (150, 110, 80), "c": (90, 70, 60), "p": (110, 60, 140), "l": (200, 150, 230),
                           "g": (140, 200, 70)}),
    "iron_spear": sprite(["............hh..", "...........hhhs.", "..........hhhs..", ".........rrhs...",
                          ".........wrr....", "........ww.r....", ".......ww.......", "......ww........",
                          ".....ww.........", "....ww..........", "...ww...........", "..ww............",
                          ".ww.............", "ww..............", "w..............."],
                         {"h": (225, 228, 232), "s": (140, 145, 155), "r": (180, 50, 50), "w": (130, 90, 55)}),
}
for i, img in items.items():
    png(A / f"textures/item/{i}.png", img)
    parent = "minecraft:item/handheld" if i == "iron_spear" else "minecraft:item/generated"
    put(A / f"models/item/{i}.json", {"parent": parent, "textures": {"layer0": f"{ID}:item/{i}"}})


def hide(size, base, seed, marks):
    img = Image.new("RGBA", size)
    noisy(img, (0, 0) + size, base, 14, seed)
    for color, x, y, w, h in marks:
        fill(img, color, x, y, w, h)
    return img


# eyes and snouts sit on the front face of each vanilla model's head
png(A / "textures/entity/cinder_boar.png", hide((64, 32), (70, 48, 42), 50, [
    ((255, 140, 40), 9, 11, 2, 1), ((255, 140, 40), 13, 11, 2, 1), ((180, 120, 100), 17, 17, 4, 3),
    ((235, 225, 200), 16, 19, 1, 2), ((235, 225, 200), 21, 19, 1, 2), ((230, 90, 30), 36, 8, 10, 1),
    ((230, 90, 30), 36, 14, 10, 1)]))
png(A / "textures/entity/mire_widow.png", hide((64, 32), (42, 34, 52), 51, [
    ((190, 255, 90), 41, 14, 2, 1), ((190, 255, 90), 45, 14, 2, 1), ((190, 255, 90), 42, 16, 1, 1),
    ((190, 255, 90), 45, 16, 1, 1), ((170, 40, 60), 14, 24, 4, 3), ((170, 40, 60), 15, 27, 2, 3)]))
ape = skin((88, 80, 76), (120, 108, 100), (50, 45, 42))
noisy(ape, (0, 0, 32, 16), (66, 58, 54), 14, 52)
fill(ape, (150, 110, 95), 9, 11, 6, 5)
fill(ape, (255, 190, 50), 9, 12, 2, 1)
fill(ape, (255, 190, 50), 13, 12, 2, 1)
fill(ape, (40, 25, 25), 10, 14, 4, 1)
png(A / "textures/entity/crag_ape.png", ape)

drop("cinder_boar", "beast_core")
drop("mire_widow", "venom_sac")
drop("crag_ape", "beast_core")

recipe("qi_gathering_pill", [f"{ID}:dew_grass", f"{ID}:dew_grass", "minecraft:sugar"], "qi_gathering_pill")
recipe("mending_pill", [f"{ID}:dew_grass", "minecraft:wheat"], "mending_pill")
recipe("marrow_washing_pill", [f"{ID}:dew_grass", f"{ID}:dew_grass", f"{ID}:beast_core"], "marrow_washing_pill")
recipe("antidote_pill", [f"{ID}:venom_lily", f"{ID}:dew_grass"], "antidote_pill")
recipe("venom_paste", [f"{ID}:venom_lily", f"{ID}:venom_sac"], "venom_paste")
recipe("iron_spear", ["minecraft:stick", "minecraft:stick", "minecraft:iron_ingot"], "iron_spear")
recipe("manual_severing_arc", ["minecraft:book", "minecraft:iron_sword"], "manual_severing_arc")
recipe("manual_gale_thrust", ["minecraft:book", "minecraft:stick", "minecraft:stick"], "manual_gale_thrust")
recipe("manual_hunting_star", ["minecraft:book", "minecraft:arrow", "minecraft:arrow"], "manual_hunting_star")


def biome(name, data):
    put(D / f"neoforge/biome_modifier/{name}.json", data)


def spawn(entity, weight, low, high, biomes="#minecraft:is_overworld"):
    biome(f"spawn_{entity}", {"type": "neoforge:add_spawns", "biomes": biomes, "spawners": {
        "type": f"{ID}:{entity}", "weight": weight, "minCount": low, "maxCount": high}})


spawn("cinder_boar", 40, 1, 3)
spawn("mire_widow", 30, 1, 2)
spawn("crag_ape", 10, 1, 1)


def patch(herb, rarity):
    put(D / f"worldgen/configured_feature/{herb}.json", {"type": "minecraft:random_patch", "config": {
        "tries": 24, "xz_spread": 5, "y_spread": 2, "feature": {"feature": {"type": "minecraft:simple_block", "config": {
            "to_place": {"type": "minecraft:simple_state_provider", "state": {"Name": f"{ID}:{herb}"}}}},
            "placement": [{"type": "minecraft:block_predicate_filter",
                           "predicate": {"type": "minecraft:matching_blocks", "blocks": "minecraft:air"}}]}}})
    put(D / f"worldgen/placed_feature/{herb}.json", {"feature": f"{ID}:{herb}", "placement": [
        {"type": "minecraft:rarity_filter", "chance": rarity}, {"type": "minecraft:in_square"},
        {"type": "minecraft:heightmap", "heightmap": "MOTION_BLOCKING"}, {"type": "minecraft:biome"}]})
    biome(f"herb_{herb}", {"type": "neoforge:add_features", "biomes": "#minecraft:is_overworld",
                           "features": f"{ID}:{herb}", "step": "vegetal_decoration"})


patch("dew_grass", 12)
patch("venom_lily", 24)

for k, v in {"severing_arc": "Severing Arc", "gale_thrust": "Gale Thrust", "hunting_star": "Hunting Star"}.items():
    lang[f"skill.immortalpath.{k}"] = v
    lang[f"item.immortalpath.manual_{k}"] = f"Manual: {v}"
for k, v in {"dew_grass": "Dew Spirit Grass", "venom_lily": "Venom Lily"}.items():
    lang[f"block.immortalpath.{k}"] = v
for k, v in {"beast_core": "Beast Core", "venom_sac": "Venom Sac", "venom_paste": "Venom Paste", "iron_spear": "Iron Spear",
             "qi_gathering_pill": "Qi Gathering Pill", "marrow_washing_pill": "Marrow Washing Pill",
             "mending_pill": "Mending Pill", "antidote_pill": "Antidote Pill"}.items():
    lang[f"item.immortalpath.{k}"] = v
for k, v in {"cinder_boar": "Cinder Boar", "mire_widow": "Mire Widow", "crag_ape": "Crag Ape"}.items():
    lang[f"entity.immortalpath.{k}"] = v
lang.update({
    "key.immortalpath.weapon_art": "Weapon Art",
    "weapon.immortalpath.sword": "Sword",
    "weapon.immortalpath.spear": "Spear",
    "weapon.immortalpath.bow": "Bow",
    "hud.immortalpath.mastery": "%s mastery %s/10",
    "hud.immortalpath.toxicity": "Pill toxicity %s/100",
    "hud.immortalpath.venom": "Venom coating: %s hits",
    "msg.immortalpath.no_weapon": "Hold a sword, spear or bow to use a weapon art",
    "msg.immortalpath.mastery": "Your %s art deepens: mastery %s (+%s%% damage)",
    "msg.immortalpath.toxic": "Too many pills! Their toxins turn on you.",
    "msg.immortalpath.venom_applied": "Your weapon is coated in venom (%s hits)",
})

# ---- regression: the past-life grave ----
grave = Image.new("RGBA", (16, 16))
noisy(grave, (0, 0, 16, 16), (108, 112, 120), 12, 60)
for x, y, w, h in [(7, 3, 2, 7), (5, 5, 6, 1), (5, 11, 6, 1)]:
    fill(grave, (170, 180, 255), x, y, w, h)
png(A / "textures/block/past_life_grave.png", grave)


def cuboid(low, high):
    return {"from": low, "to": high, "faces": {side: {"texture": "#stone"}
                                             for side in ("north", "south", "east", "west", "up", "down")}}


put(A / "blockstates/past_life_grave.json", {"variants": {"": {"model": f"{ID}:block/past_life_grave"}}})
put(A / "models/block/past_life_grave.json", {
    "parent": "minecraft:block/block",
    "textures": {"stone": f"{ID}:block/past_life_grave", "particle": f"{ID}:block/past_life_grave"},
    "elements": [cuboid([2, 0, 4], [14, 3, 12]), cuboid([3, 3, 6], [13, 15, 10])]})
for immune in ("wither_immune", "dragon_immune"):
    put(RES / f"data/minecraft/tags/block/{immune}.json", {"values": [f"{ID}:past_life_grave"]})
lang.update({
    "block.immortalpath.past_life_grave": "Past-life Grave",
    "gamerule.immortalpathRegression": "Regression on death",
    "hud.immortalpath.life": "Life %s",
    "msg.immortalpath.regressed": "You wake again. This is life %s: your arts remain, your body must be rebuilt.",
    "msg.immortalpath.grave_at": "Your past-life grave rests at %s %s %s (%s)",
    "msg.immortalpath.grave_not_yours": "This grave holds another soul's life",
})

# ---- the secret artifact: pendant, inner sanctum and remnant spirit ----
pendant = sprite(["......cccc......", ".....c....c.....", ".....c....c.....", "......c..c......", ".......cc.......",
                  "......gggg......", ".....gjjjjg.....", "....gjjwwjjg....", "....gjwjjjjg....", "....gjjjjjjg....",
                  "....gjjjjjjg....", ".....gjjjjg.....", "......gjjg......", ".......gg.......", ".......r........",
                  "......rrr......."],
                 {"c": (200, 170, 90), "g": (150, 120, 60), "j": (80, 190, 200), "w": (220, 255, 255), "r": (170, 40, 50)})
png(A / "textures/item/stillwater_pendant.png", pendant)
put(A / "models/item/stillwater_pendant.json",
    {"parent": "minecraft:item/generated", "textures": {"layer0": f"{ID}:item/stillwater_pendant"}})

spirit = skin((120, 170, 200), (220, 245, 255), (235, 240, 245))
noisy(spirit, (10, 13, 4, 3), (235, 240, 245), 6, 70)  # beard
spirit.putalpha(spirit.getchannel("A").point(lambda a: a * 150 // 255))
png(A / "textures/entity/remnant_spirit.png", spirit)

put(D / "loot_table/chests/pendant.json", {"type": "minecraft:chest", "pools": [
    {"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{ID}:stillwater_pendant"}],
     "conditions": [{"condition": "minecraft:random_chance", "chance": 0.08}]}]})
put(D / "loot_modifiers/pendant.json", {"type": "neoforge:add_table", "table": f"{ID}:chests/pendant", "conditions": [
    {"condition": "minecraft:any_of", "terms": [{"condition": "neoforge:loot_table_id", "loot_table_id": f"minecraft:chests/{c}"}
                                                for c in chests + ["village/village_temple", "shipwreck_treasure",
                                                                   "buried_treasure", "ruined_portal"]]}]})
put(RES / "data/neoforge/loot_modifiers/global_loot_modifiers.json",
    {"replace": False, "entries": [f"{ID}:inheritance", f"{ID}:pendant"]})

put(D / "dimension_type/inner_sanctum.json", {
    "ultrawarm": False, "natural": False, "coordinate_scale": 1.0, "has_skylight": True, "has_ceiling": False,
    "ambient_light": 0.35, "fixed_time": 13200, "monster_spawn_light_level": 0, "monster_spawn_block_light_limit": 0,
    "piglin_safe": True, "bed_works": True, "respawn_anchor_works": False, "has_raids": False,
    "logical_height": 256, "min_y": 0, "height": 256, "infiniburn": "#minecraft:infiniburn_overworld",
    "effects": "minecraft:overworld"})
put(D / "dimension/inner_sanctum.json", {"type": f"{ID}:inner_sanctum", "generator": {
    "type": "minecraft:flat", "settings": {"biome": "minecraft:the_void", "layers": [], "features": False,
                                           "lakes": False, "structure_overrides": []}}})

lang.update({
    "item.immortalpath.stillwater_pendant": "Stillwater Pendant",
    "entity.immortalpath.remnant_spirit": "Remnant Spirit",
    "entity.immortalpath.spirit_name": "The Lantern Elder",
    "key.immortalpath.sanctum": "Enter or Leave Sanctum",
    "hud.immortalpath.sanctum": "[%s] Inner sanctum",
    "hud.immortalpath.inside": "[%s] Leave. Time flows twice as fast here",
    "msg.immortalpath.sanctum_claimed": "The pendant sinks into your chest. Something vast and quiet opens within you.",
    "msg.immortalpath.sanctum_bound": "Your soul already holds a sanctum",
    "msg.immortalpath.no_sanctum": "You have no inner sanctum",
    "msg.immortalpath.sanctum_combat": "You cannot withdraw while under attack",
    "msg.immortalpath.sanctum_missing": "The sanctum will not open in this world",
    "spirit.immortalpath.lesson": "Watch closely. I will show you only once.",
    "spirit.immortalpath.lesson_cost": "My memory is thin. Bring me a beast core and I will remember an art for you.",
    "spirit.immortalpath.advice_rank": "What remains would break your body. Train, then ask again.",
    "spirit.immortalpath.advice_toxin": "You reek of pill dregs. Sit and breathe before you swallow another.",
    "spirit.immortalpath.advice_awaken": "I have no more mortal arts for you. Reach the Ultimate Pinnacle; the gate in the sky will call you.",
    "spirit.immortalpath.advice_awakened": "You have passed the gate I died beneath. Walk on.",
})

# ---- the soul banner, its shades and the heart demon ----
banner = sprite(["..w.............", "..wkkkkkkkkkk...", "..wkkkkkkkkkk...", "..wkkkggggkkk...", "..wkkgkggkgkk...",
                 "..wkkggggggkk...", "..wkkkggggkkk...", "..wkkkgkkgkkk...", "..wkkkkkkkkkk...", "..wkkkkkkkk.k...",
                 "..wk.kkk.kk.....", "..w..k....k.....", "..w.............", "..w.............", "..w.............",
                 "..w............."],
                {"w": (130, 90, 55), "k": (40, 28, 48), "g": (130, 255, 200)})
png(A / "textures/item/soul_banner.png", banner.crop((0, 0, 16, 16)))
put(A / "models/item/soul_banner.json",
    {"parent": "minecraft:item/handheld", "textures": {"layer0": f"{ID}:item/soul_banner"}})


def ghost(robe, trim, hair, eyes, alpha, name):
    img = skin(robe, trim, hair)
    for x in (9, 13):
        fill(img, eyes, x, 12, 2, 1)
    img.putalpha(img.getchannel("A").point(lambda a: a * alpha // 255))
    png(A / f"textures/entity/{name}.png", img)


ghost((60, 120, 105), (150, 255, 210), (30, 70, 65), (210, 255, 235), 140, "soul_shade")
ghost((60, 14, 22), (200, 40, 40), (15, 5, 8), (255, 60, 40), 215, "heart_demon")

recipe("soul_banner", ["minecraft:black_wool", "minecraft:stick", "minecraft:soul_sand", f"{ID}:beast_core",
                       f"{ID}:innocent_soul"], "soul_banner")
png(A / "textures/item/innocent_soul.png",
    sprite(["................", ".......g........", "......gg........", ".....gwg........", ".....gwwg.......",
            "....gwwwwg......", "...gwwwwwwg.....", "...gwkwwkwg.....", "...gwwwwwwg.....", "...gwwkkwwg.....",
            "....gwwwwg......", ".....gggg.......", "................", "................", "................",
            "................"], {"w": (232, 248, 255), "g": (130, 210, 235), "k": (60, 90, 130)}).crop((0, 0, 16, 16)))
put(A / "models/item/innocent_soul.json",
    {"parent": "minecraft:item/generated", "textures": {"layer0": f"{ID}:item/innocent_soul"}})
# whose death leaves that soul
put(D / "tags/entity_type/innocents.json", {"values": ["minecraft:villager", "minecraft:wandering_trader"] + [
    f"{ID}:{school}_disciple" for school in ("sect", "frost", "iron", "lantern", "thunder", "loom", "ghost")]})

lang.update({
    "item.immortalpath.soul_banner": "Soul Banner",
    "item.immortalpath.innocent_soul": "Soul of the Innocent",
    "entity.immortalpath.soul_shade": "Soul Shade",
    "entity.immortalpath.heart_demon": "Heart Demon",
    "hud.immortalpath.souls": "Souls %s/20  Heart demon %s/100",
    "msg.immortalpath.no_souls": "The banner is empty",
    "msg.immortalpath.too_many_shades": "You cannot hold more than three souls abroad",
    "msg.immortalpath.demon_stirs": "Something stirs in your heart. Meditate.",
    "msg.immortalpath.demon_close": "Your heart demon is close to the surface!",
    "msg.immortalpath.demon_manifests": "Your heart demon steps out to claim you!",
    "msg.immortalpath.demon_slain": "You cut down your own demon. Your mind is clear.",
})
# ---- seal formations ----
for name, glow, extra, label in (("binding_seal", (90, 220, 255), ["minecraft:string", "minecraft:string"], "Binding Seal Array"),
                                 ("slaughter_seal", (255, 80, 60), ["minecraft:iron_sword"], "Slaughter Seal Array"),
                                 ("gathering_seal", (170, 255, 140), ["minecraft:lapis_lazuli", "minecraft:lapis_lazuli"],
                                  "Qi Gathering Seal Array")):
    plate = Image.new("RGBA", (16, 16))
    noisy(plate, (0, 0, 16, 16), (62, 58, 70), 10, 95)
    for x in range(16):
        for y in range(16):
            d = ((x - 7.5) ** 2 + (y - 7.5) ** 2) ** 0.5
            if 5.6 < d < 6.8:
                plate.putpixel((x, y), glow + (255,))
    for x, y, w, h in [(7, 4, 2, 8), (4, 7, 8, 2), (5, 5, 1, 1), (10, 5, 1, 1), (5, 10, 1, 1), (10, 10, 1, 1)]:
        fill(plate, glow, x, y, w, h)
    png(A / f"textures/block/{name}.png", plate)
    faces = {side: {"texture": "#plate"} for side in ("north", "south", "east", "west", "up", "down")}
    put(A / f"models/block/{name}.json", {"parent": "minecraft:block/block",
        "textures": {"plate": f"{ID}:block/{name}", "particle": f"{ID}:block/{name}"},
        "elements": [{"from": [0, 0, 0], "to": [16, 2, 16], "faces": faces}]})
    put(A / f"blockstates/{name}.json", {"variants": {"": {"model": f"{ID}:block/{name}"}}})
    put(A / f"models/item/{name}.json", {"parent": f"{ID}:block/{name}"})
    put(D / f"loot_table/blocks/{name}.json", {"type": "minecraft:block", "pools": [
        {"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{ID}:{name}"}],
         "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
    recipe(name, ["minecraft:smooth_stone_slab", f"{ID}:beast_core"] + extra, name)
    lang[f"block.immortalpath.{name}"] = label
lang["msg.immortalpath.seal_charge"] = "Array charge: %s seconds (a beast core refills it)"

# ---- Void-Severing Eclipse Art: manual, scar icon, rune array and script band ----
from PIL import ImageDraw

png(A / "textures/item/manual_void_eclipse.png",
    book((30, 16, 52), [(5, 6), (6, 5), (7, 6), (7, 8), (6, 9), (5, 8), (6, 7)]))
put(A / "models/item/manual_void_eclipse.json",
    {"parent": "minecraft:item/generated", "textures": {"layer0": f"{ID}:item/manual_void_eclipse"}})
# no recipe: only Suruhtra leaves it

icon = Image.new("RGBA", (18, 18))
pen = ImageDraw.Draw(icon)
pen.ellipse((3, 3, 14, 14), fill=(5, 3, 10, 255), outline=(122, 60, 224, 255))
pen.line((2, 15, 15, 2), fill=(232, 240, 255, 255))
png(A / "textures/mob_effect/void_scar.png", icon)

# white on clear; the renderer tints them
white = (255, 255, 255, 255)
array = Image.new("RGBA", (256, 256))
pen = ImageDraw.Draw(array)
for r, width in ((126, 4), (112, 2), (76, 3), (40, 2)):
    pen.ellipse((128 - r, 128 - r, 128 + r, 128 + r), outline=white, width=width)
# the eight trigrams, three bars each, broken bars for yin
for i, lines in enumerate((0b111, 0b011, 0b101, 0b001, 0b000, 0b100, 0b010, 0b110)):
    tri = Image.new("RGBA", (256, 256))
    bar = ImageDraw.Draw(tri)
    for row in range(3):
        y = 24 + row * 9
        if lines >> row & 1:
            bar.rectangle((110, y, 146, y + 4), fill=white)
        else:
            bar.rectangle((110, y, 124, y + 4), fill=white)
            bar.rectangle((132, y, 146, y + 4), fill=white)
    array.alpha_composite(tri.rotate(i * 45, center=(128, 128)))
pen = ImageDraw.Draw(array)
pen.pieslice((100, 100, 156, 156), 90, 270, fill=white)  # taiji
pen.ellipse((114, 100, 142, 128), fill=white)
pen.ellipse((114, 128, 142, 156), fill=(0, 0, 0, 0))
pen.ellipse((100, 100, 156, 156), outline=white, width=2)
png(A / "textures/effect/eclipse_array.png", array)

script = Image.new("RGBA", (128, 32))
pen = ImageDraw.Draw(script)
rnd = random.Random(33)
for glyph in range(6):
    left = 4 + glyph * 21
    for _ in range(5):
        x, y = left + rnd.randrange(0, 12, 3), 5 + rnd.randrange(0, 19, 3)
        if rnd.random() < 0.5:
            pen.line((x, y, min(left + 14, x + rnd.randrange(5, 12)), y), fill=white, width=2)
        else:
            pen.line((x, y, x, min(27, y + rnd.randrange(5, 14))), fill=white, width=2)
png(A / "textures/effect/eclipse_script.png", script)

lang.update({
    "skill.immortalpath.void_eclipse": "Void-Severing Eclipse",
    "item.immortalpath.manual_void_eclipse": "Manual: Void-Severing Eclipse",
    "effect.immortalpath.void_scar": "Void Scar",
    "key.immortalpath.void_eclipse": "Void-Severing Eclipse",
    "msg.immortalpath.need_sword": "Only a sword can carry this art",
    "gamerule.immortalpathEclipseGriefing": "Void-Severing Eclipse destroys terrain",
})

# ---- the Hollow Edge ----
shard = Image.new("RGBA", (16, 16))
pen = ImageDraw.Draw(shard)
pen.polygon([(13, 1), (14, 4), (7, 13), (3, 14), (4, 10)], fill=(40, 20, 36, 255), outline=(150, 40, 70, 255))
pen.line((12, 3, 5, 12), fill=(255, 200, 215, 255))
png(A / "textures/item/hollow_edge_shard.png", shard)
put(A / "models/item/hollow_edge_shard.json",
    {"parent": "minecraft:item/generated", "textures": {"layer0": f"{ID}:item/hollow_edge_shard"}})
recipe("hollow_edge_shard", [f"{ID}:beast_core", f"{ID}:beast_core", "minecraft:iron_sword", "minecraft:soul_sand"],
       "hollow_edge_shard")
lang.update({
    "item.immortalpath.hollow_edge_shard": "Hollow Edge Shard",
    "hud.immortalpath.edge": "Hollow Edge: awakening is closed",
    "msg.immortalpath.edge_warning": "This edge cuts off your path: you cannot awaken while you hold it. Use the shard again to accept.",
    "msg.immortalpath.edge_taken": "The Hollow Edge settles in you. Every blow cuts deeper, and the sky above closes.",
    "msg.immortalpath.edge_held": "You already hold the Hollow Edge",
    "msg.immortalpath.edge_too_late": "Your awakened root rejects the shard",
    "msg.immortalpath.edge_ceiling": "The Hollow Edge bars your way. Sneak and touch a Spirit Stele to disperse it, at the cost of half your training.",
    "msg.immortalpath.edge_dispersed": "The edge scatters, and half your training with it. The path is open again.",
})

# character screen and skill loadout
lang.update({
    "key.immortalpath.character": "Character and Skills",
    "msg.immortalpath.wrong_weapon": "%s needs its own kind of weapon in hand",
    "screen.immortalpath.title": "Cultivation Record",
    "screen.immortalpath.arts": "Arts learned: %s of %s",
    "screen.immortalpath.none": "No arts yet. Read a martial manual to learn one.",
    "screen.immortalpath.press": "> key <",
    "screen.immortalpath.equip": "Equip",
    "screen.immortalpath.unequip": "Unequip",
    "screen.immortalpath.passive": "Passive",
    "screen.immortalpath.clash": "Also used by: %s",
    "screen.immortalpath.qi": "Qi: %s / %s",
    "screen.immortalpath.training": "Training: %s",
    "screen.immortalpath.root": "Root: %s",
    "screen.immortalpath.root_asleep": "Root: asleep",
    "screen.immortalpath.root_waking": "Root: %s stirs, %s%%",
    "screen.immortalpath.way_root": "Meditate by an element",
    "screen.immortalpath.life": "Life: %s",
    "screen.immortalpath.sects": "Sect victories: %s",
    "screen.immortalpath.mastery_sword": "Sword art: %s/10 (+%s%%)",
    "screen.immortalpath.mastery_spear": "Spear art: %s/10 (+%s%%)",
    "screen.immortalpath.mastery_bow": "Bow art: %s/10 (+%s%%)",
    "screen.immortalpath.mastery_exotic": "Fan art: %s/10 (+%s%%)",
    "screen.immortalpath.realm_power": "+%s HP, +%s atk, -%s%%",
    "screen.immortalpath.toxicity": "Pill toxin: %s",
    "screen.immortalpath.venom": "Venom: %s",
    "screen.immortalpath.souls": "Bannered souls: %s",
    "screen.immortalpath.demon": "Heart demon: %s",
    "screen.immortalpath.sanctum_yes": "Sanctum: press %s",
    "screen.immortalpath.art_key": "Also fires with %s while you hold its weapon",
    "screen.immortalpath.sanctum_no": "Sanctum: sealed",
    "screen.immortalpath.edge": "Hollow Edge: capped",
})

# Void-Step Qinggong
lang.update({
    "skill.immortalpath.void_step": "Void-Step",
    "item.immortalpath.manual_void_step": "Manual: Void-Step Qinggong",
    "msg.immortalpath.no_steps": "Your steps have not gathered again yet",
})
recipe("manual_void_step", ["minecraft:book", "minecraft:feather", "minecraft:amethyst_shard"], "manual_void_step")

# ---- the mortal arc: bottlenecks, breakthroughs and the Ascension isle ----
def rock(name, base, seed, marks=(), mark=None, amp=9):
    img = Image.new("RGBA", (16, 16))
    noisy(img, (0, 0, 16, 16), base, amp, seed)
    for x, y, w, h in marks:
        fill(img, mark, x, y, w, h)
    png(A / f"textures/block/{name}.png", img)
    put(A / f"models/block/{name}.json", {"parent": "minecraft:block/cube_all", "textures": {"all": f"{ID}:block/{name}"}})
    put(A / f"blockstates/{name}.json", {"variants": {"": {"model": f"{ID}:block/{name}"}}})
    put(A / f"models/item/{name}.json", {"parent": f"{ID}:block/{name}"})


rock("cloudstone", (204, 200, 190), 301, [(2, 4, 5, 1), (9, 9, 4, 1), (4, 13, 3, 1)], (176, 172, 166))
rock("spirit_turf", (86, 146, 92), 302, [(3, 3, 1, 2), (11, 5, 1, 2), (6, 11, 1, 2), (13, 12, 1, 1)], (150, 214, 150))
rock("sky_black_brick", (34, 32, 40), 303,
     [(0, 7, 16, 1), (0, 15, 16, 1), (7, 0, 1, 7), (3, 8, 1, 7), (12, 8, 1, 7)], (16, 14, 20), 6)
rock("sky_rune_stone", (52, 50, 60), 304,
     [(3, 3, 10, 1), (3, 12, 10, 1), (7, 5, 2, 6), (4, 7, 2, 1), (10, 8, 2, 1)], (228, 190, 96), 6)
rock("ascension_gate", (44, 22, 72), 305,
     [(5, 1, 6, 1), (3, 3, 2, 10), (11, 3, 2, 10), (7, 4, 2, 9), (5, 8, 6, 1)], (170, 236, 255), 14)
# nothing gnaws through the isle
immune = [f"{ID}:{b}" for b in ("cloudstone", "spirit_turf", "sky_black_brick", "sky_rune_stone", "ascension_gate")]
immune += [f"{ID}:sky_peak_rock", f"{ID}:sky_stairs", f"{ID}:ascension_door"]
for tag in ("wither_immune", "dragon_immune"):
    put(RES / f"data/minecraft/tags/block/{tag}.json", {"values": immune})


def token(name, rows, colors):
    img = sprite(rows, colors)
    png(A / f"textures/item/{name}.png", img.crop((0, 0, 16, 16)))
    put(A / f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"{ID}:item/{name}"}})


token("comprehension_scroll",
      ["................", "................", "..rr............", ".rppppppppppp...", ".rppppppppppprr.",
       "..pkkpkkkpkppr..", "..ppppppppppp...", "..pkkkpkkpkkp...", "..ppppppppppp...", "..pkpkkkpkkpp...",
       "..ppppppppppp...", ".rppppppppppprr.", ".rpppppppppppr..", "..rr............", "................",
       "................"],
      {"p": (230, 216, 176), "k": (56, 42, 40), "r": (150, 40, 44)})
token("comprehension_seal",
      ["................", "......gggg......", ".....gddddg.....", ".....gdggdg.....", "......gddg......",
       ".......gg.......", "....gggggggg....", "...gddddddddg...", "...gddddddddg...", "...gggggggggg...",
       "...rrrrrrrrrr...", "...rprrpprrpr...", "...rrrrrrrrrr...", "................", "................",
       "................"],
      {"g": (240, 200, 90), "d": (176, 132, 52), "r": (168, 36, 40), "p": (250, 190, 160)})
token("ascension_talisman",
      ["................", ".....yyyyyy.....", ".....yrrrry.....", ".....yyrryy.....", ".....yrrrry.....",
       ".....yryyry.....", ".....yrrrry.....", ".....yyrryy.....", ".....yrryry.....", ".....yrrrry.....",
       ".....yyyyyy.....", "......yyyy......", ".......cc.......", "......cccc......", ".......cc.......",
       "................"],
      {"y": (240, 214, 120), "r": (172, 34, 42), "c": (130, 230, 255)})
recipe("ascension_talisman", ["minecraft:gold_ingot", "minecraft:amethyst_shard", "minecraft:feather"], "ascension_talisman")

lang.update({
    "block.immortalpath.cloudstone": "Cloudstone",
    "block.immortalpath.spirit_turf": "Spirit Turf",
    "block.immortalpath.sky_black_brick": "Black Sky Brick",
    "block.immortalpath.sky_rune_stone": "Sky Rune Stone",
    "block.immortalpath.ascension_gate": "Immortal Ascension Gate",
    "item.immortalpath.comprehension_scroll": "Comprehension Scroll",
    "item.immortalpath.comprehension_seal": "Comprehension Breakthrough Seal",
    "item.immortalpath.ascension_talisman": "Ascension Talisman",
    "item.immortalpath.ascension_talisman.hint": "Carries a Pinnacle cultivator to the sky realm, and back",
    "msg.immortalpath.bottleneck": "Your cultivation strikes a bottleneck",
    "msg.immortalpath.insight_full": "Insight stirs. The way through is close.",
    "msg.immortalpath.breaking_through": "Stay still...",
    "msg.immortalpath.stele_full": "The stele has no more to teach until you break through",
    "msg.immortalpath.stele_quiet": "The stele is silent until tomorrow",
    "msg.immortalpath.stele_taught": "The carved strokes deepen your understanding",
    "msg.immortalpath.inheritance_nothing": "This legacy holds nothing new for you yet",
    "msg.immortalpath.inheritance_taken": "A dead master's battles pass through your mind",
    "msg.immortalpath.seal_too_weak": "This writing cannot carry you any further",
    "msg.immortalpath.seal_no_bottleneck": "You have no bottleneck to break yet",
    "msg.immortalpath.seal_no_insight": "Without more combat insight the words mean nothing",
    "msg.immortalpath.gate_realm": "Only one at the Ultimate Pinnacle may pass",
    "msg.immortalpath.gate_comprehension": "Your foundation is not yet full",
    "msg.immortalpath.gate_insight": "You have not fought enough to understand the gate",
    "msg.immortalpath.gate_calls": "A gate in the sky calls you",
    "msg.immortalpath.talisman_here": "The talisman only answers under this world's open sky",
    "screen.immortalpath.stamina": "Stamina: %s / %s",
    "screen.immortalpath.comprehension": "Comprehension: %s / %s",
    "screen.immortalpath.insight": "Combat insight: %s / %s",
    "screen.immortalpath.way_fight": "Land full blows, dodge",
    "screen.immortalpath.way_meditate": "Now sit and meditate",
    "screen.immortalpath.way_scroll": "Needs an elder's scroll",
    "screen.immortalpath.way_seal": "Needs an elder's seal",
    "screen.immortalpath.way_gate": "The sky gate awaits",
    "screen.immortalpath.need_weapon": "- A weapon art at 5",
    "screen.immortalpath.need_alchemy": "- Alchemy at 5",
    "screen.immortalpath.need_master": "- A great master felled",
    "screen.immortalpath.alchemy": "Alchemy: %s / 10",
    "screen.immortalpath.trial_sword": "Sword: trial awaits",
    "screen.immortalpath.trial_spear": "Spear: trial awaits",
    "screen.immortalpath.trial_bow": "Bow: trial awaits",
    "screen.immortalpath.trial_exotic": "Fan: trial awaits",
    "msg.immortalpath.alchemy": "Your alchemy deepens: level %s",
    "msg.immortalpath.trial_ready": "Your %s art can go no further untried. Fell an elite with that weapon and nothing else.",
    "msg.immortalpath.trial_begun": "Trial begun against %s. Do not change what you hold.",
    "msg.immortalpath.trial_passed": "Trial passed! %s mastery is now %s",
    "msg.immortalpath.trial_broken": "Your trial is broken: %s",
    "msg.immortalpath.trial_switched": "you took up something else.",
    "msg.immortalpath.trial_art": "you called on another art.",
    "msg.immortalpath.trial_outside": "another force wounded your foe.",
    "msg.immortalpath.trial_fled": "you left the fight.",
    "msg.immortalpath.unworthy": "The writing stays closed. Ultimate Pinnacle still asks of you:",
    "msg.immortalpath.need_weapon": "- a weapon art at level %s (win its trial)",
    "msg.immortalpath.need_alchemy": "- alchemy at level %s (refine pills)",
    "msg.immortalpath.need_master": "- victory over the master of the Thunder Court, Loom Pavilion or Ghost Valley",
    "msg.immortalpath.master_slain": "A great master has fallen to you.",
})

# ---- the sky realm: the peak, the sealed doors, the biomes and the great beasts ----
rock("sky_peak_rock", (92, 88, 104), 306, [(1, 3, 6, 1), (8, 10, 7, 1), (3, 13, 4, 1), (11, 2, 1, 5)], (66, 62, 80), 11)
rock("ascension_door", (46, 36, 44), 307,
     [(0, 0, 16, 1), (0, 0, 1, 16), (3, 3, 10, 1), (3, 12, 10, 1), (3, 3, 1, 10), (12, 3, 1, 10),
      (7, 7, 2, 2)], (110, 82, 66), 7)

# the stair wears the avenue's stone
stair = {"textures": {s_: f"{ID}:block/cloudstone" for s_ in ("bottom", "top", "side")}}
for suffix, parent in (("", "stairs"), ("_inner", "inner_stairs"), ("_outer", "outer_stairs")):
    put(A / f"models/block/sky_stairs{suffix}.json", {"parent": f"minecraft:block/{parent}", **stair})
variants = {}
for facing, base in (("east", 0), ("south", 90), ("west", 180), ("north", 270)):
    for half in ("bottom", "top"):
        for shape in ("straight", "inner_left", "inner_right", "outer_left", "outer_right"):
            turn = base
            if half == "bottom" and shape.endswith("left"):
                turn -= 90
            if half == "top" and shape.endswith("right"):
                turn += 90
            entry = {"model": f"{ID}:block/sky_stairs" + ("" if shape == "straight" else "_" + shape.split("_")[0])}
            if turn % 360:
                entry["y"] = turn % 360
            if half == "top":
                entry["x"] = 180
            if len(entry) > 1:
                entry["uvlock"] = True
            variants[f"facing={facing},half={half},shape={shape}"] = entry
put(A / "blockstates/sky_stairs.json", {"variants": variants})
put(A / "models/item/sky_stairs.json", {"parent": f"{ID}:block/sky_stairs"})
# trees take root in spirit turf
put(RES / "data/minecraft/tags/block/dirt.json", {"values": [f"{ID}:spirit_turf"]})
# foes from outside the mod that a weapon trial accepts; add more here
put(D / "tags/entity_type/trial_elite.json", {"values": [f"minecraft:{n}" for n in (
    "ravager", "evoker", "piglin_brute", "elder_guardian", "wither", "warden")]})

put(D / "dimension_type/sky_isle.json", {
    "ultrawarm": False, "natural": False, "coordinate_scale": 1.0, "has_skylight": True, "has_ceiling": False,
    "ambient_light": 0.12, "fixed_time": 12700, "monster_spawn_light_level": 15, "monster_spawn_block_light_limit": 15,
    "piglin_safe": True, "bed_works": True, "respawn_anchor_works": False, "has_raids": False,
    "logical_height": 320, "min_y": 0, "height": 320, "infiniburn": "#minecraft:infiniburn_overworld",
    "effects": f"{ID}:sky_isle"})
put(D / "dimension/sky_isle.json", {"type": f"{ID}:sky_isle", "generator": {
    "type": f"{ID}:sky_isle", "biome_source": {
        "type": f"{ID}:sky_isle", "forest": f"{ID}:spirit_forest", "peaks": f"{ID}:sky_peaks"}}})


def isle_biome(name, sky, fog, grass, foliage, plants, beasts):
    features = [[] for _ in range(11)]
    features[9] = plants
    put(D / f"worldgen/biome/{name}.json", {
        "has_precipitation": False, "temperature": 0.6, "downfall": 0.4,
        "effects": {"sky_color": sky, "fog_color": fog, "water_color": 4159204, "water_fog_color": 329011,
                    "grass_color": grass, "foliage_color": foliage,
                    "mood_sound": {"sound": "minecraft:ambient.cave", "tick_delay": 3000, "block_search_extent": 8,
                                   "offset": 2.0}},
        "spawners": {"monster": [{"type": f"{ID}:{m}", "weight": w, "minCount": 1, "maxCount": 1} for m, w in beasts]},
        "spawn_costs": {}, "carvers": {}, "features": features})


# a violet dusk over both
isle_biome("spirit_forest", 0x6A5A9E, 0xC9B3CF, 0x5FAE86, 0x57A078,
      ["minecraft:dark_forest_vegetation", "minecraft:trees_cherry", "minecraft:patch_grass_forest",
       "minecraft:flower_cherry"],
      [("jade_python", 10), ("thunderbird", 3), ("stoneback_tyrant", 8)])
isle_biome("sky_peaks", 0x54467F, 0xB7A2C6, 0x6B9A8A, 0x5E8E7E, ["minecraft:patch_grass_forest"],
      [("thunderbird", 10), ("stoneback_tyrant", 12)])


def hide(name, base, seed, marks, height=64):
    img = Image.new("RGBA", (64, height))
    noisy(img, (0, 0, 64, height), base, 10, seed)
    for color, x, y, w, h in marks:
        fill(img, color, x, y, w, h)
    png(A / f"textures/entity/{name}.png", img)


# the python: jade scales in dark bands, gold eyes, a red tongue
hide("jade_python", (66, 138, 96), 311,
     [((34, 84, 62), 0, y, 40, 2) for y in range(30, 38, 4)]
     + [((34, 84, 62), x, 20, 2, 17) for x in range(2, 34, 7)]
     + [((236, 196, 70), 40, 0, 24, 4), ((20, 12, 8), 43, 2, 1, 2), ((20, 12, 8), 56, 2, 1, 2),
        ((190, 44, 52), 40, 8, 24, 7), ((196, 214, 160), 10, 0, 10, 10)])
# the thunderbird: slate blue, with gold-edged wings and a bright crest
hide("thunderbird", (58, 68, 118), 312,
     [((230, 196, 84), 0, y, 60, 2) for y in (45, 57)]
     + [((150, 230, 255), x, y, 2, 7) for x in range(6, 56, 9) for y in (37, 49)]
     + [((236, 188, 60), 24, 22, 14, 7), ((150, 230, 255), 38, 22, 14, 10), ((255, 224, 90), 6, 29, 2, 2),
        ((236, 188, 60), 52, 0, 8, 8)])
# the tyrant: grey-brown hide, pale plates in front, horns and burning eyes
hide("stoneback_tyrant", (98, 82, 74), 313,
     [((168, 164, 156), 0, 26, 40, 13)] + [((96, 92, 90), x, 26, 1, 13) for x in range(4, 40, 7)]
     + [((214, 204, 176), 30, 40, 28, 5), ((255, 110, 40), 8, 49, 2, 1), ((255, 110, 40), 12, 49, 2, 1)], 128)

for beast, cores in (("jade_python", (3, 5)), ("thunderbird", (3, 5)), ("stoneback_tyrant", (4, 6))):
    put(D / f"loot_table/entities/{beast}.json", {"type": "minecraft:entity", "pools": [
        {"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{ID}:beast_core", "functions": [
            {"function": "minecraft:set_count", "count": {"min": cores[0], "max": cores[1]}}]}]},
        {"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{ID}:great_beast_core"}]}]})

lang.update({
    "block.immortalpath.sky_peak_rock": "Sky Peak Rock",
    "block.immortalpath.sky_stairs": "Cloudstone Stair",
    "block.immortalpath.ascension_door": "Sealed Ascension Door",
    "entity.immortalpath.jade_python": "Giant Jade Python",
    "entity.immortalpath.thunderbird": "Thunderbird",
    "entity.immortalpath.stoneback_tyrant": "Stoneback Tyrant",
    "msg.immortalpath.old_isle": "Removed %s blocks of the old isle",
})

lang["key.immortalpath.roll"] = "Roll"
lang["key.immortalpath.parry"] = "Parry"
lang["talent.immortalpath.iron_skin"] = 'Iron Skin'
lang["talent.immortalpath.iron_skin.desc"] = 'Two more hearts.'
lang["talent.immortalpath.swift_step"] = 'Swift Step'
lang["talent.immortalpath.swift_step.desc"] = 'You move 10% faster.'
lang["talent.immortalpath.deep_breath"] = 'Deep Breath'
lang["talent.immortalpath.deep_breath.desc"] = 'Qi returns half again as fast.'
lang["talent.immortalpath.riposte"] = 'Riposte'
lang["talent.immortalpath.riposte.desc"] = 'After a parry, your next melee hit within 5 seconds does double damage.'
lang["talent.immortalpath.light_body"] = 'Light Body'
lang["talent.immortalpath.light_body.desc"] = 'Falls no longer hurt you.'
lang["talent.immortalpath.clear_blood"] = 'Clear Blood'
lang["talent.immortalpath.clear_blood.desc"] = 'Poison cannot take hold, and fire does half damage.'
lang["talent.immortalpath.executioner"] = 'Executioner'
lang["talent.immortalpath.executioner.desc"] = '20% more damage to foes below 30% health.'
lang["talent.immortalpath.mountain"] = 'Unmoving Mountain'
lang["talent.immortalpath.mountain.desc"] = 'Blows barely push you back.'
lang["talent.immortalpath.second_wind"] = 'Second Wind'
lang["talent.immortalpath.second_wind.desc"] = 'Survive a killing blow with some health, once every 5 minutes.'
lang["talent.immortalpath.qi_siphon"] = 'Qi Siphon'
lang["talent.immortalpath.qi_siphon.desc"] = 'Each melee hit returns 5 qi.'
lang["talent.immortalpath.blood_siphon"] = 'Blood Siphon'
lang["talent.immortalpath.blood_siphon.desc"] = 'Heal for 8% of your melee damage.'
lang["talent.immortalpath.frugal"] = 'Frugal Arts'
lang["talent.immortalpath.frugal.desc"] = 'Arts cost 20% less qi.'
lang["screen.immortalpath.talents"] = 'Talents'
lang["screen.immortalpath.talents_title"] = 'Talent Tree'
lang["screen.immortalpath.talents_hint"] = 'One in each row, kept until your next life.'
lang["msg.immortalpath.talent_waiting"] = 'A talent awaits you. Open your character sheet.'
lang["msg.immortalpath.talent_taken"] = 'You take up %s.'
lang["msg.immortalpath.second_wind"] = 'Second Wind!'
lang["msg.immortalpath.milestone_3"] = '%s milestone: you strike faster.'
lang["msg.immortalpath.milestone_7"] = '%s milestone: every third blow lands far harder.'
lang["msg.immortalpath.milestone_10"] = '%s milestone: your weapon begins to glow.'

import gen_arsenal
gen_arsenal.build(A, D, ID, put, png, recipe, lang)
import gen_thunder_court
gen_thunder_court.build(A, D, put, png, lang)
import gen_loom_court
gen_loom_court.build(A, D, put, png, lang)
import gen_ghost_valley
gen_ghost_valley.build(A, D, put, png, lang)
import gen_guide
gen_guide.build(A, D, put, png, lang)
import gen_foes
gen_foes.build(A, D, ID, RES, put, png, recipe, lang, skin, noisy, fill, spawn)
import gen_suruhtra
gen_suruhtra.build(A, ID, put, png, recipe, lang)
import gen_factions
gen_factions.build(A, D, put, png, recipe, lang, skin, sprite)
import gen_trials
gen_trials.build(A, D, put, png, recipe, lang, sprite, patch)

import gen_path
gen_path.build(A, D, put, png, recipe, lang, sprite)
import gen_qi
gen_qi.build(A, D, put, png, recipe, lang, noisy)
import gen_wuxia
gen_wuxia.build(A, D, put, png, recipe, lang, patch)
import gen_story
gen_story.build(A, D, put, png, lang, sprite)
import gen_passage
gen_passage.build(A, D, put, png, recipe, lang, rock)
import gen_bright_cold
gen_bright_cold.build(A, D, put, png, lang)
import gen_bright_tribes
gen_bright_tribes.build(A, D, put, png, lang, skin)
import gen_nirvana
gen_nirvana.build(A, D, put, png, lang, skin)
import gen_condense
gen_condense.build(A, D, put, png, recipe, lang, sprite)
import gen_rift
gen_rift.build(A, D, put, png, lang)
import gen_beast_star
gen_beast_star.build(A, D, put, png, lang, recipe)
import gen_ashen_spire
gen_ashen_spire.build(A,D,put,png,lang,recipe)
import gen_sounds
gen_sounds.build(A, put, lang)
import gen_final_shores
gen_final_shores.build(A,D,put,png,lang,recipe)
put(A / "lang/en_us.json", lang)
print("assets written")


# ---- Thunder Lord Kang and the lightning arts of the Gilded Thunder Court ----
for k, v in {"thunder_palm": "Gathering Spark Palm", "seven_thunders": "Sevenfold Quaking Scripture",
             "thunder_palace": "Inner Thunder Palace", "thunder_body": "Sacred Lightning Body"}.items():
    lang[f"skill.immortalpath.{k}"] = v
    lang[f"key.immortalpath.{k}"] = v
    lang[f"item.immortalpath.manual_{k}"] = f"Manual: {v}"
    put(A / f"models/item/manual_{k}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"{ID}:item/manual_{k}"}})

# the golden seal: a gilt tablet with a bolt cut into it
golden = Image.new("RGBA", (16, 16))
for x in range(4, 12):
    for y in range(2, 14):
        edge = x in (4, 11) or y in (2, 13)
        golden.putpixel((x, y), (150, 100, 30, 255) if edge else (250, 205, 80, 255))
for x, y in [(9, 4), (8, 5), (7, 6), (6, 7), (7, 7), (8, 7), (9, 7), (8, 8), (7, 9), (6, 10), (6, 11)]:
    golden.putpixel((x, y), (60, 40, 110, 255))
png(A / "textures/item/golden_thunder_seal.png", golden)
put(A / "models/item/golden_thunder_seal.json",
    {"parent": "minecraft:item/generated", "textures": {"layer0": f"{ID}:item/golden_thunder_seal"}})

# the violet robe, sash and topknot, laid out for the layer built in ThunderLordClient; torn for his second bar
def thunder_robes(torn):
    img = Image.new("RGBA", (64, 64))
    # robe cloth: deep violet, folds down it and a pale hem
    noisy(img, (0, 0, 64, 32), (108, 64, 168), 7, 201)
    for x in range(3, 64, 5):
        fill(img, (84, 46, 136), x, 7, 1, 25)
    for y, x, w in ((13, 0, 36), (27, 0, 24), (29, 0, 24)):
        fill(img, (172, 130, 224), x, y, w, 1)
    if torn:
        for x, y, w, h in ((1, 12, 2, 2), (9, 11, 1, 3), (17, 12, 3, 2), (27, 11, 2, 3), (2, 27, 2, 1), (14, 26, 1, 2)):
            img.paste((0, 0, 0, 0), (x, y, x + w, y + h))
    noisy(img, (0, 32, 64, 16), (74, 30, 112), 7, 202)    # sash
    noisy(img, (0, 48, 16, 8), (38, 22, 56), 6, 203)      # hair
    noisy(img, (16, 48, 24, 8), (240, 196, 86), 9, 204)   # gold ornament
    noisy(img, (40, 48, 16, 12), (52, 30, 84), 6, 205)    # ribbons
    noisy(img, (0, 56, 40, 8), (232, 226, 244), 4, 206)   # white collar
    return img


png(A / "textures/entity/thunder_robes.png", thunder_robes(False))
png(A / "textures/entity/thunder_robes_torn.png", thunder_robes(True))

lang.update({
    "item.immortalpath.golden_thunder_seal": "Golden Thunder Comprehension Seal",
    "screen.immortalpath.passive": "passive",
    "bossbar.immortalpath.thunder_1": "Thunder Lord Kang \u2014 Sect Leader",
    "bossbar.immortalpath.thunder_2": "Thunder Lord Kang \u2014 Four Axis of Heavenly Thunder",
    "thunder.immortalpath.aggro": "You dare step before the Gilded Thunder Court uninvited?",
    "thunder.immortalpath.low_realm": "Hmph. Crude foundation. Not even worthy to sweep the outer courtyard.",
    "thunder.immortalpath.dodged": "Wait... that footwork... Still, insolence has a price!",
    "thunder.immortalpath.transition": "Enough! Get lost, arrogant junior! Behold the Four Axis of Heavenly Thunder!",
    "thunder.immortalpath.ultimate": "Fall beneath the judgment of the heavens!",
    "thunder.immortalpath.player_defeat": "Know your place, mortal. The heavens do not forgive impudence.",
    "thunder.immortalpath.defeat_final": "Impossible... the reputation of the Gilded Thunder Court... cannot end here...",
})
put(A / "lang/en_us.json", lang)


# ---- Lan Zhen, the Azure Tiger ----
lang["skill.immortalpath.azure_body"] = lang["key.immortalpath.azure_body"] = "Azure Spirit Starlight Body"
lang["item.immortalpath.manual_azure_body"] = "Azure Spirit Starlight Manual"
put(A / "models/item/manual_azure_body.json",
    {"parent": "minecraft:item/generated", "textures": {"layer0": f"{ID}:item/manual_azure_body"}})

# the three flowers seal: a jade tablet with three blossoms
flowers = Image.new("RGBA", (16, 16))
for x in range(3, 13):
    for y in range(2, 14):
        edge = x in (3, 12) or y in (2, 13)
        flowers.putpixel((x, y), (60, 110, 100, 255) if edge else (170, 220, 200, 255))
for cx, cy in ((8, 5), (5, 10), (10, 10)):
    for dx, dy in ((0, -1), (-1, 0), (1, 0), (0, 1)):
        flowers.putpixel((cx + dx, cy + dy), (250, 250, 240, 255))
    flowers.putpixel((cx, cy), (240, 190, 70, 255))
png(A / "textures/item/three_flowers_seal.png", flowers)
put(A / "models/item/three_flowers_seal.json",
    {"parent": "minecraft:item/generated", "textures": {"layer0": f"{ID}:item/three_flowers_seal"}})

# the lines of force in his skin, laid over the player model; black adds nothing when drawn as light
def meridians(colour, bright):
    img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    lines = [  # chest, stomach, back
        (23, 21, 2, 1), (23, 22, 2, 8), (21, 22, 1, 2), (22, 23, 1, 1), (26, 22, 1, 2), (25, 23, 1, 1),
        (20, 25, 1, 4), (27, 25, 1, 4), (35, 20, 2, 11), (33, 23, 2, 1), (37, 23, 2, 1), (34, 26, 1, 1), (37, 26, 1, 1)]
    for u, v in ((40, 16), (32, 48)):  # down both arms
        lines += [(u + 5, v + 4, 1, 4), (u + 6, v + 7, 1, 3), (u + 1, v + 5, 1, 3), (u + 13, v + 4, 1, 5)]
    for x, y, w, h in lines:
        fill(img, colour, x, y, w, h)
    for x, y in ((23, 24), (24, 24), (35, 23), (45, 23), (37, 55)):
        fill(img, bright, x, y, 1, 1)
    return img


png(A / "textures/entity/azure_meridians.png", meridians((24, 170, 210), (200, 250, 255)))
png(A / "textures/entity/azure_meridians_night.png", meridians((110, 100, 220), (230, 236, 255)))

gear = Image.new("RGBA", (64, 64))
noisy(gear, (0, 0, 20, 9), (206, 148, 112), 7, 311)     # shoulders
noisy(gear, (0, 16, 28, 8), (24, 108, 150), 9, 312)     # sash
noisy(gear, (28, 16, 6, 9), (30, 130, 172), 9, 313)     # its tail
noisy(gear, (0, 32, 20, 11), (214, 204, 184), 6, 314)   # wraps
for y in (37, 40):
    fill(gear, (150, 140, 124), 0, y, 20, 1)
png(A / "textures/entity/azure_gear.png", gear)

def bracer(glow, edge, star):
    img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    for x in range(24):
        for y in range(48, 60):
            rim = y in (54, 59) or x % 6 == 0
            if rim or (x * 3 + y * 5) % 7 < 3:
                img.putpixel((x, y), (edge + (210,)) if rim else (glow + (130,)))
    for x in range(32, 36):
        for y in range(48, 50):
            img.putpixel((x, y), star + (255,))
    return img


png(A / "textures/entity/azure_bracer.png", bracer((34, 184, 240), (200, 244, 255), (255, 251, 232)))
png(A / "textures/entity/azure_bracer_night.png", bracer((72, 60, 170), (210, 220, 255), (240, 244, 255)))

lang.update({
    "item.immortalpath.three_flowers_seal": "Three Flowers Comprehension Seal",
    "bossbar.immortalpath.azure_1": "Lan Zhen \u2014 Azure Tiger Saint (Day: Azure Spirit)",
    "bossbar.immortalpath.azure_2": "Lan Zhen \u2014 Starlight Void Body (Night: Quintessence)",
    "azure.immortalpath.aggro": "Show me your foundation. In the Cerulean Loom Pavilion we use no pills, only our own fists.",
    "azure.immortalpath.fortify": "Five Elements endure all! Break through my iron body if you can!",
    "azure.immortalpath.grab": "Too stiff! Stand back up. I have not finished teaching you yet!",
    "azure.immortalpath.broken": "Hah! A solid strike! That is the spirit!",
    "azure.immortalpath.transition": "Magnificent. Then face my Starlight Void Body, and show me a reach that does not stop at the sky!",
    "azure.immortalpath.ultimate": "Azure Spirit by day, Starlight by night: QUINTESSENCE!",
    "azure.immortalpath.player_defeat": "Rise again when your spirit is ready. A righteous path is walked through endless trials.",
    "azure.immortalpath.defeat_final": "A proud fist, aimed past what anyone could reach... well fought, disciple. Keep climbing...",
})
put(A / "lang/en_us.json", lang)

# the Azure Tiger's severing finger: a fixed amount that no armour, shield, charm or difficulty changes
put(D / "damage_type/severing_finger.json", {"message_id": "immortalpath.severing", "scaling": "never", "exhaustion": 0.1})
for tag in ("bypasses_armor", "bypasses_shield", "bypasses_enchantments", "bypasses_resistance", "bypasses_wolf_armor"):
    put(D.parent / f"minecraft/tags/damage_type/{tag}.json", {"values": [f"{ID}:severing_finger", f"{ID}:void_crush", f"{ID}:gaze_hemorrhage", f"{ID}:celestial_dao", f"{ID}:primordial_heat"]})
# the blade from behind: named so that it can be told apart; its harm is applied directly
put(D / "damage_type/bone_blade.json", {"message_id": "immortalpath.bone_blade", "scaling": "never", "exhaustion": 0.1})
lang["death.attack.immortalpath.severing"] = "%1$s was pierced through by %2$s"
lang["azure.immortalpath.pierce"] = "No armour will save you from this finger. Move!"
put(A / "lang/en_us.json", lang)

# the White Bone Ghost Devil: her seal, her lines and her bars
lang.update({
    "item.immortalpath.white_bone_seal": "White Bone Comprehension Seal",
    "death.attack.immortalpath.bone_blade": "%1$s was run through from behind by %2$s",
    "msg.immortalpath.weapon_seized": "Your weapon has been seized by the White Bone Ghost Devil!",
    "msg.immortalpath.weapon_returned": "Your weapon returns to your hand.",
    "bossbar.immortalpath.ghost_1": "Elegant Fairy of the Ghost Valley",
    "bossbar.immortalpath.ghost_2": "Crimson Fiery Swordswoman",
    "bossbar.immortalpath.ghost_3": "White Bone Ghost Devil",
    "ghost.immortalpath.aggro": "A guest in the Ghost Valley? Allow this humble one to play you a song of parting.",
    "ghost.immortalpath.drain": "Your vitality is sweet...",
    "ghost.immortalpath.summon": "...and the dead of the valley hunger for company.",
    "ghost.immortalpath.transform": "You ruined my melody. Very well\u2014then dance to the edge of my crimson blade!",
    "ghost.immortalpath.fake_death": "Such... quiet... at last...",
    "ghost.immortalpath.ambush": "Foolish cultivator. You thought a mere mortal strike could slay the White Bone Ghost Devil? I'll be taking this.",
    "ghost.immortalpath.returned": "Tch\u2014stubborn insect! Give me back my prey!",
    "ghost.immortalpath.defeat_final": "The valley... grows cold... remember this bone-deep debt...",
})
png(A / "textures/item/white_bone_seal.png", orb((236, 228, 206), [(6, 6), (7, 6), (9, 6), (10, 6), (8, 8), (6, 10), (8, 10), (10, 10)]))
put(A / "models/item/white_bone_seal.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"{ID}:item/white_bone_seal"}})
put(A / "lang/en_us.json", lang)

# last, so that every English line above has its Chinese one
# progress in the advancement screen; Achievements.java grants them
for name, parent, icon, frame, title, text in [
        ('root', None, 'beginner_guide', 'task', 'Cultivation: Immortal Path',
         'Every road starts mortal. Train by fighting and meditating.'),
        ('bottleneck', 'root', 'spirit_stele', 'task', 'The Bottleneck',
         'Fill your comprehension gauge. Then land charged hits to gain insight.'),
        ('three_flowers', 'bottleneck', 'three_flowers_seal', 'goal', 'Three Flowers',
         'As a mortal with full gauge and insight, sneak and stand still.'),
        ('five_energies', 'three_flowers', 'comprehension_scroll', 'goal', 'Five Energies',
         'Read a Comprehension Scroll from a sect elder.'),
        ('pinnacle', 'five_energies', 'comprehension_seal', 'challenge', 'Ultimate Pinnacle',
         'A seal, weapon mastery 5, alchemy 5 and a slain sect master.'),
        ('qi_condensation', 'pinnacle', 'ascension_talisman', 'challenge', 'Qi Condensation',
         'Pass the Ascension Gate on the sky isle.'),
        ('art', 'root', 'manual_reed_step', 'task', 'First Art',
         'Learn an art from a manual.'),
        ('talent', 'three_flowers', 'jian', 'task', 'A Talent',
         'Choose a talent on your character sheet.'),
        ('all_talents', 'talent', 'white_bone_seal', 'challenge', 'The Whole Tree',
         'Choose a talent in all four rows.'),
        ('mastery_3', 'root', 'iron_spear', 'task', 'Practised Hand',
         'Weapon mastery 3: you strike faster.'),
        ('weapon_trial', 'mastery_3', 'guandao', 'goal', 'Proven',
         'Win a weapon trial: fell an elite with that weapon alone.'),
        ('mastery_7', 'weapon_trial', 'great_sabre', 'goal', 'Finishing Stroke',
         'Weapon mastery 7: every third blow lands far harder.'),
        ('mastery_10', 'mastery_7', 'thunder_greatsword', 'challenge', 'Shining Blade',
         'Weapon mastery 10: your weapon glows.'),
        ('alchemy_1', 'root', 'qi_gathering_pill', 'task', 'First Furnace',
         'Reach alchemy level 1 by refining pills or venom paste.'),
        ('alchemy_5', 'alchemy_1', 'marrow_washing_pill', 'goal', 'Master of the Furnace',
         'Reach alchemy level 5.'),
        ('sect_victory', 'root', 'sect_gate', 'task', 'Challenger',
         'Defeat the elder of a sect.'),
        ('great_master', 'sect_victory', 'azure_challenge', 'challenge', 'Giant Slayer',
         'Help defeat a great sect master.'),
        ('regression', 'root', 'soul_banner', 'task', 'Once More',
         'Die, and wake again with your arts.'),
        ]:
    page = {"display": {"icon": {"id": f"{ID}:{icon}"}, "frame": frame,
                        "title": {"translate": f"advancement.{ID}.{name}"},
                        "description": {"translate": f"advancement.{ID}.{name}.desc"},
                        "announce_to_chat": parent is not None},
            "criteria": {"done": {"trigger": "minecraft:impossible"}}}
    if parent:
        page["parent"] = f"{ID}:{parent}"
    else:
        page["display"]["background"] = "minecraft:textures/block/deepslate.png"
    put(D / f"advancement/{name}.json", page)
    lang[f"advancement.{ID}.{name}"] = title
    lang[f"advancement.{ID}.{name}.desc"] = text
# ---- the cave abode's sparring post ----
png(A / "textures/entity/sparring_post.png", skin((172, 140, 76), (150, 44, 36), (188, 160, 96)))
png(A / "textures/item/sparring_post.png", sprite(
    ["......ssss......", ".....ssssss.....", ".....sksksk.....", "......ssss......", ".......rr.......",
     "..wwwwwsswwwww..", "..w..ssssss..w..", ".....ssssss.....", ".....rrrrrr.....", ".....ssssss.....",
     "......ssss......", ".......ww.......", ".......ww.......", ".......ww.......", ".....wwwwww.....", ""],
    {"s": (196, 164, 92), "k": (70, 50, 30), "r": (150, 44, 36), "w": (110, 78, 46)}))
put(A / "models/item/sparring_post.json",
    {"parent": "minecraft:item/generated", "textures": {"layer0": f"{ID}:item/sparring_post"}})
recipe("sparring_post", ["minecraft:hay_block", "minecraft:stick", "minecraft:stick"], "sparring_post")
put(D / "damage_type/sparring.json", {"message_id": "immortalpath.sparring", "scaling": "never", "exhaustion": 0.0})
lang.update({
    "item.immortalpath.sparring_post": "Sparring Post",
    "entity.immortalpath.sparring_post": "Sparring Post",
    "death.attack.immortalpath.sparring": "%1$s lost a drill against %2$s",
    "msg.immortalpath.post_only_sanctum": "A sparring post only stands in your cave abode",
    "msg.immortalpath.post_cap": "Your cave abode has room for no more posts",
    "msg.immortalpath.post_sparring": "The post begins to spar. White blows can be parried, red cannot",
    "msg.immortalpath.post_still": "The post stands still",
    "msg.immortalpath.court_raised": "Raised the %1$s court at %2$s",
    "msg.immortalpath.court_raised_about": "Raised the %1$s court about %2$s",
})

put(A / "lang/en_us.json", lang)

import gen_zh
gen_zh.build(A, put, lang)
