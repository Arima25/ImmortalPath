"""Mortal herbs and wares, the pill furnace, rites, rematch tokens and the tribulation. gen_assets.py calls build()."""
import json

from PIL import Image

M = "immortalpath"

# ---- plants: each its own shape, so a herb gatherer can tell them apart at a glance ----
HERBS = {
    "iron_root": ("Iron Root",
                  ["", "", "", ".....g....g.....", ".....gg..gg.....", "......g..g......", "..g...gggg...g..",
                   "..gg...gg...gg..", "...ggg.gg.ggg...", ".....ggggg......", ".......rr.......", "......rhrr......",
                   ".....rhrrrr.....", "....rr.rr.rr....", "...rr..rr..rr...", "......rr........"],
                  {"g": (92, 112, 82), "r": (116, 112, 124), "h": (196, 196, 208)}),
    "moon_lotus": ("Moon Lotus",
                   ["", "", "................", ".......w........", "......wbw.......", "..w...wbw...w...",
                    "..wbw.wyw.wbw...", "...wbbwywbbw....", "....wbbybbw.....", ".....wwwww......", ".......g........",
                    ".......g........", "..ggg..g..ggg...", ".gggggggggggg...", "...gggggggg.....", ""],
                   {"w": (236, 240, 255), "b": (168, 188, 255), "y": (255, 232, 150), "g": (52, 112, 104)}),
    "gale_mint": ("Gale Mint",
                  ["", ".........m......", "........mlm.....", "....m....m......", "...mlm...s......",
                   "....ms..s..mm...", ".....s..s.mlm...", "..mm.s.s..s.....", "..mlmsss.s......", "....ss.sss......",
                   "......sss..mm...", "..mm...s..mlm...", "..mlm..s.ss.....", "....ssss.s......", "......ss........",
                   ".......s........"],
                  {"m": (96, 208, 168), "l": (206, 255, 232), "s": (60, 128, 92)}),
    "ember_ginseng": ("Ember Ginseng",
                      ["", "......oo........", ".....oyyo.......", "......oo........", "..gg...s...gg...",
                       "...ggg.s.ggg....", ".....ggsgg......", ".......s........", ".......s........",
                       "......rrr.......", ".....rrhrr......", ".....rhrrr......", "....rr.r.rr.....",
                       "....r..r..r.....", "...r..rr...r....", "......r........."],
                      {"o": (232, 90, 36), "y": (255, 206, 90), "g": (86, 122, 58), "s": (120, 92, 52),
                       "r": (190, 120, 70), "h": (240, 180, 120)}),
}

PILL = ["................", "................", "................", "................", "......oooo......",
        ".....ohhooo.....", "....ohhooooo....", "....ohooooso....", "....oooooooo....", "....ooooosso....",
        ".....oosssoo....", "......oooo......", "................", "................", "................",
        "................"]
MARROW = ["................", "................", "..........ww....", ".........wwww...", "........wrrww...",
          ".......wrpr.....", "......wrpr......", ".....wrpr.......", "....wrpr........", "..wwrpr.........",
          ".wwrrr..........", ".wwwww..........", "..ww............", "................", "................",
          "................"]
INK = ["................", "................", "......kkkk......", ".......ww.......", ".......ww.......",
       ".....wwwwww.....", "....wbbbbbbw....", "...wbbbbbbbbw...", "...wbvbbbbbbw...", "...wbvvbbbbbw...",
       "...wbbbbbbbbw...", "....wbbbbbbw....", ".....wwwwww.....", "................", "................",
       "................"]
STONE = ["................", "................", "................", "................", "................",
         "......ssssss....", "....sshhhhhss...", "...shhhhhhhhs...", "..ssssssssssss..", "..sddddddddddd..",
         "..dddddddddddd..", "................", "................", "................", "................",
         "................"]
OIL = ["................", "................", ".......cc.......", ".......cc.......", "......gggg......",
       ".......gg.......", ".....gg..gg.....", "....gooooooog...", "....gohooooog...", "....gohooooog...",
       "....gooooooog...", ".....ggggggg....", "................", "................", "................",
       "................"]
TALISMAN = ["................", ".....yyyyyy.....", ".....yrrrry.....", ".....yyyyyy.....", ".....ykkkky.....",
            ".....yyykyy.....", ".....ykkkky.....", ".....ykyyyy.....", ".....ykkkky.....", ".....yyyyyy.....",
            ".....yrrrry.....", ".....yyyyyy.....", ".....yyyyyy.....", ".....y.yy.y.....", "................",
            "................"]
TOKEN = ["................", ".......rr.......", "......r..r......", ".....mmmmmm.....", "....mhhhhhhm....",
         "....mh.kk.hm....", "....mhkkkkhm....", "....mhk..khm....", "....mhkkkkhm....", "....mh.kk.hm....",
         "....mhhhhhhm....", ".....mmmmmm.....", ".......rr.......", "......rrrr......", "......r..r......",
         "................"]

ITEMS = {
    "beast_marrow": ("Beast Marrow", MARROW, {"w": (236, 228, 208), "r": (170, 60, 60), "p": (232, 130, 130)}),
    "spirit_ink": ("Spirit Ink", INK,
                   {"k": (110, 84, 60), "w": (214, 222, 232), "b": (38, 34, 74), "v": (140, 120, 220)}),
    "bone_refining_pill": ("Bone-Refining Pill", PILL,
                           {"o": (206, 190, 150), "h": (250, 244, 220), "s": (140, 122, 90)}),
    "swift_breath_pill": ("Swift-Breath Pill", PILL, {"o": (110, 214, 178), "h": (220, 255, 240), "s": (54, 140, 112)}),
    "ember_vein_pill": ("Ember-Vein Pill", PILL, {"o": (214, 86, 40), "h": (255, 190, 110), "s": (130, 40, 24)}),
    "lotus_dew": ("Lotus Dew", OIL,
                  {"c": (150, 120, 90), "g": (206, 220, 240), "o": (168, 188, 255), "h": (255, 255, 255)}),
    "whetstone": ("Whetstone", STONE, {"s": (120, 124, 132), "h": (176, 180, 190), "d": (76, 78, 88)}),
    "sharpening_oil": ("Sharpening Oil", OIL,
                       {"c": (120, 90, 60), "g": (170, 186, 190), "o": (182, 140, 40), "h": (250, 220, 120)}),
    "steady_hand_talisman": ("Steady-Hand Talisman", TALISMAN,
                             {"y": (214, 218, 226), "r": (90, 100, 128), "k": (34, 30, 44)}),
    "lightning_ward_talisman": ("Lightning Ward Talisman", TALISMAN,
                                {"y": (206, 188, 250), "r": (112, 70, 180), "k": (34, 20, 60)}),
    "thunder_challenge": ("Thunder Challenge Token", TOKEN,
                          {"r": (120, 80, 170), "m": (150, 100, 30), "h": (250, 205, 80), "k": (70, 40, 120)}),
    "bone_challenge": ("Bone Challenge Token", TOKEN,
                       {"r": (60, 40, 80), "m": (120, 112, 100), "h": (236, 230, 212), "k": (150, 30, 40)}),
}

# effect icons are 18x18: a ring in the effect's colour round a simple mark
EFFECTS = {
    "bone_refined": ("Bone-Refined", (201, 179, 140)),
    "ember_vein": ("Ember Veins", (210, 80, 44)),
    "swift_breath": ("Swift Breath", (143, 224, 192)),
    "steady_hand": ("Steady Hand", (138, 147, 166)),
    "lightning_ward": ("Lightning Ward", (155, 123, 232)),
}

GUIDE = {
    "22": "§lThe Furnace§r\n\nRight-click herbs into a Pill Furnace, then coal.\n\nSlower than a table, but teaches more and may give a Pure-Grade pill.",
    "23": "§lRites§r\n\nAs Three Flowers, sneak and stay still near metal, wood, water, fire or earth.\n\nThree of five open the Five Energies.",
    "24": "§lTribulation§r\n\nHeaven tests the Pinnacle. Stand under open sky inside the ring.\n\nRoll, step or parry the bolts. Your own shadow comes third.",
}

LANG = {
    "item.immortalpath.pure": "Pure-Grade %s",
    "block.immortalpath.pill_furnace": "Pill Furnace",
    **{f"element.{M}.{k}": k.title() for k in ("metal", "wood", "water", "fire", "earth")},
    "screen.immortalpath.rites": "Elements (%s of 3):",
    "gamerule.immortalpathMirrorGriefing": "Heart Demon arts break blocks and start fires",
    "msg.immortalpath.rite_lit": "%s answers you. %s of 5 elements.",
    "msg.immortalpath.rite_incomplete": "Sneak and stay still near three of the five elements first.",
    "msg.immortalpath.hone_no_blade": "Hold a melee weapon in your other hand.",
    "msg.immortalpath.honed": "The edge is honed.",
    "msg.immortalpath.furnace_busy": "The furnace is refining.",
    "msg.immortalpath.furnace_no_recipe": "These herbs make no pill.",
    "msg.immortalpath.pure_grade": "A Pure-Grade pill.",
    "msg.immortalpath.seek_sky": "Heaven cannot find you here. Seek open sky.",
    "msg.immortalpath.tribulation_1": "Heaven answers. The first thunder comes.",
    "msg.immortalpath.tribulation_2": "Twin thunder. Leap the waves.",
    "msg.immortalpath.tribulation_3": "Your heart takes shape.",
    "msg.immortalpath.tribulation_4": "The last pillar gathers.",
    "msg.immortalpath.tribulation_flee": "There is no fleeing heaven. Return to the ring.",
    "msg.immortalpath.tribulation_failed": "The tribulation is failed.",
    "msg.immortalpath.dao_heart": "Dao Heart Tempered. Your sea of qi widens.",
    "msg.immortalpath.star_primed": "Hunting Star is drawn. Your next shot carries it.",
}


def build(A, D, put, png, recipe, lang, sprite, patch):
    for name, (english, rows, colors) in HERBS.items():
        png(A / f"textures/block/{name}.png", sprite(rows, colors))
        put(A / f"blockstates/{name}.json", {"variants": {"": {"model": f"{M}:block/{name}"}}})
        put(A / f"models/block/{name}.json", {"parent": "minecraft:block/cross", "render_type": "minecraft:cutout",
                                              "textures": {"cross": f"{M}:block/{name}"}})
        put(A / f"models/item/{name}.json", {"parent": "minecraft:item/generated",
                                             "textures": {"layer0": f"{M}:block/{name}"}})
        put(D / f"loot_table/blocks/{name}.json", self_drop(name))
        lang[f"block.{M}.{name}"] = english
    for herb, rarity in (("iron_root", 20), ("moon_lotus", 32), ("gale_mint", 20), ("ember_ginseng", 36)):
        patch(herb, rarity)

    for name, (english, rows, colors) in ITEMS.items():
        png(A / f"textures/item/{name}.png", sprite(rows, colors))
        put(A / f"models/item/{name}.json", {"parent": "minecraft:item/generated",
                                             "textures": {"layer0": f"{M}:item/{name}"}})
        lang[f"item.{M}.{name}"] = english

    for name, (english, color) in EFFECTS.items():
        icon = Image.new("RGBA", (18, 18), (0, 0, 0, 0))
        for x in range(18):
            for y in range(18):
                far = ((x - 8.5) ** 2 + (y - 8.5) ** 2) ** 0.5
                if 5.5 < far <= 7.5 or far <= 2.5:
                    icon.putpixel((x, y), color + (255,))
        png(A / f"textures/mob_effect/{name}.png", icon)
        lang[f"effect.{M}.{name}"] = english

    furnace(A, D, put, png)
    lang.update(LANG)
    lang.update({f"guide.{M}.page_{n}": text for n, text in GUIDE.items()})

    h = f"{M}:"
    recipe("bone_refining_pill", [h + "iron_root", h + "iron_root", h + "beast_marrow"], "bone_refining_pill")
    recipe("swift_breath_pill", [h + "gale_mint", h + "gale_mint", h + "qi_gathering_pill"], "swift_breath_pill")
    recipe("ember_vein_pill", [h + "ember_ginseng", h + "ember_ginseng", "minecraft:blaze_powder"], "ember_vein_pill")
    recipe("lotus_dew", [h + "moon_lotus", "minecraft:glass_bottle"], "lotus_dew")
    # replaces the recipe the sects work gave it: it now asks for the moon lotus
    recipe("clear_heart_pill", [h + "moon_lotus", h + "antidote_pill"], "clear_heart_pill")
    recipe("beast_marrow", [h + "beast_core"], "beast_marrow", 2)
    recipe("whetstone", ["minecraft:flint", "minecraft:stone", h + "iron_root"], "whetstone", 2)
    recipe("sharpening_oil", [h + "venom_sac", h + "ember_ginseng"], "sharpening_oil", 2)
    recipe("spirit_ink", [h + "moon_lotus", "minecraft:ink_sac"], "spirit_ink", 2)
    recipe("steady_hand_talisman", ["minecraft:paper", h + "spirit_ink", "minecraft:iron_ingot"], "steady_hand_talisman")
    recipe("lightning_ward_talisman", ["minecraft:paper", h + "spirit_ink", "minecraft:copper_ingot"],
           "lightning_ward_talisman")
    recipe("pill_furnace", ["minecraft:furnace", "minecraft:iron_ingot", "minecraft:stone_bricks",
                            "minecraft:stone_bricks"], "pill_furnace")
    recipe("thunder_challenge", [h + "thunder_invitation", "minecraft:gold_ingot", "minecraft:diamond"],
           "thunder_challenge")
    recipe("bone_challenge", [h + "ghost_invitation", "minecraft:bone_block", "minecraft:crying_obsidian"],
           "bone_challenge")

    # spirit beasts now and then give up their marrow whole
    for beast, chance in (("cinder_boar", 0.25), ("mire_widow", 0.2), ("crag_ape", 0.6)):
        path = D / f"loot_table/entities/{beast}.json"
        table = json.loads(path.read_text(encoding="utf-8"))
        table["pools"].append({"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{M}:beast_marrow"}],
                               "conditions": [{"condition": "minecraft:random_chance", "chance": chance}]})
        put(path, table)


def self_drop(name):
    return {"type": "minecraft:block", "pools": [
        {"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{M}:{name}"}],
         "conditions": [{"condition": "minecraft:survives_explosion"}]}]}


def furnace(A, D, put, png):
    """A three-legged bronze brazier with a lidded belly and two ears."""
    bronze = Image.new("RGBA", (16, 16))
    dark = Image.new("RGBA", (16, 16))
    for x in range(16):
        for y in range(16):
            grain = (x * 7 + y * 13) % 5 - 2
            band = 34 if y in (3, 12) else 0
            bronze.putpixel((x, y), (138 + band + grain * 6, 100 + band + grain * 5, 56 + grain * 4, 255))
            dark.putpixel((x, y), (58 + grain * 4, 44 + grain * 3, 34 + grain * 2, 255))
    fire = bronze.copy()
    for x in range(4, 12):
        for y in range(8, 11):
            fire.putpixel((x, y), (255, 150 + (x % 3) * 30, 40, 255))
    png(A / "textures/block/pill_furnace.png", bronze)
    png(A / "textures/block/pill_furnace_dark.png", dark)
    png(A / "textures/block/pill_furnace_front.png", fire)

    def box(low, high, texture="#body", front=None):
        faces = {side: {"texture": texture} for side in ("north", "south", "east", "west", "up", "down")}
        if front:
            faces["north"] = {"texture": front}
            faces["south"] = {"texture": front}
        return {"from": low, "to": high, "faces": faces}

    put(A / "models/block/pill_furnace.json", {
        "parent": "minecraft:block/block",
        "textures": {"body": f"{M}:block/pill_furnace", "dark": f"{M}:block/pill_furnace_dark",
                     "front": f"{M}:block/pill_furnace_front", "particle": f"{M}:block/pill_furnace"},
        "elements": [
            box([2, 0, 2], [5, 4, 5], "#dark"), box([11, 0, 2], [14, 4, 5], "#dark"),
            box([6.5, 0, 11], [9.5, 4, 14], "#dark"),
            box([2, 4, 2], [14, 10, 14], "#body", "#front"), box([1, 10, 1], [15, 12, 15], "#dark"),
            box([4, 12, 4], [12, 14, 12]), box([7, 14, 7], [9, 16, 9], "#dark"),
            box([0, 9, 6], [1, 14, 10], "#dark"), box([15, 9, 6], [16, 14, 10], "#dark")]})
    put(A / "blockstates/pill_furnace.json", {"variants": {"": {"model": f"{M}:block/pill_furnace"}}})
    put(A / "models/item/pill_furnace.json", {"parent": f"{M}:block/pill_furnace"})
    put(D / "loot_table/blocks/pill_furnace.json", self_drop("pill_furnace"))
    # joins the blocks the other generators already listed
    tag = D.parent / "minecraft/tags/block/mineable/pickaxe.json"
    listed = json.loads(tag.read_text(encoding="utf-8"))
    if f"{M}:pill_furnace" not in listed["values"]:
        listed["values"].append(f"{M}:pill_furnace")
    put(tag, listed)
