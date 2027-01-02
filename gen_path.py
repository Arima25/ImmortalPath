"""Foundation, Intent Sight, Spiritual Sense, the Dao paths, talismans and formations. gen_assets.py calls build()."""
import json

from PIL import Image

from gen_trials import TALISMAN, self_drop

M = "immortalpath"

# a talisman's paper tells its grade, its seal and glyph its kind
PAPERS = {"": ((224, 206, 130), ""), "spirit_": ((186, 214, 244), "Spirit "), "earth_": ((240, 178, 70), "Earth-Peak ")}
KINDS = {
    "concealment_talisman": ("Concealment Talisman", (140, 150, 170),
                             ["kk.k", "k..k", ".kk.", "k..k", ".kk."]),
    "thunder_break_talisman": ("Thunder-Break Talisman", (110, 70, 190),
                               ["..kk", ".kk.", "kkkk", ".kk.", "kk.."]),
    "vajra_talisman": ("Vajra Talisman", (176, 130, 20),
                       ["kkkk", ".kk.", "kkkk", ".kk.", "kkkk"]),
    "substitute_talisman": ("Substitute Paper Man", (160, 40, 44),
                            [".kk.", "kkkk", ".kk.", ".kk.", "k..k"]),
    "sword_light_talisman": ("Sword-Light Talisman", (60, 110, 190),
                             ["...k", "..kk", ".kk.", "kk..", "k..."]),
}

PAPER = ["................", ".....yyyyyy.....", ".....yyyyyyy....", ".....yyyyyyy....", ".....yssyyyy....",
         ".....yyyyyyy....", ".....yyyyyyy....", ".....yyyyyyy....", ".....yyyyyyy....", ".....yyyyyyy....",
         ".....yyyyyyy....", ".....yyyyyyy....", ".....yyyyyyy....", "......sssssss...", "................",
         "................"]
BRUSH = ["................", ".............ww.", "............wwb.", "...........wwb..", "..........wwb...",
         ".........wwb....", "........wwb.....", ".......ggb......", "......ggg.......", ".....khg........",
         "....kkk.........", "...kkk..........", "..kk............", ".k..............", "................",
         "................"]
DISK = ["................", "................", ".....ssssss.....", "...sshhhhhhss...", "..shhhhcchhhhs..",
        "..shhcccccchhs..", ".shhhcchhcchhhs.", ".shhcchcchcchhs.", ".shhcchcchcchhs.", ".shhhcchhcchhhs.",
        "..shhcccccchhs..", "..shhhhcchhhhs..", "...sshhhhhhss...", ".....ssssss.....", "................",
        "................"]
DISKS = {
    "spirit_gathering_disk": ("Spirit-Gathering Disk", (120, 236, 250)),
    "suppressing_disk": ("Suppressing Disk", (178, 130, 255)),
    "killing_disk": ("Killing Disk", (240, 70, 90)),
    "illusion_disk": ("Illusion Disk", (222, 250, 236)),
    "clear_heart_disk": ("Clear-Heart Disk", (154, 216, 255)),
}

GUIDE = {
    "25": "§lMortal Base§r\n\nMastery, alchemy, rites and fallen masters weigh your mortal base. It seals at Qi Condensation.\n\nFrom Three Flowers you see intent: white parry, red dodge.",
    "26": "§lSense and Dao§r\n\nFrom Five Energies the sense key finds foes, herbs and spirit veins.\n\nAfter tribulation choose Heaven, Earth or Heart. Once a life.",
    "27": "§lArrays§r\n\nPlace 3 to 5 flags, then strike one with a disk. It takes a spirit stone.\n\nMore stones feed it. Break any flag to end it.",
}

LANG = {
    f"key.{M}.sense": "Spiritual Sense",
    f"block.{M}.spirit_stone_ore": "Spirit Stone Vein",
    f"block.{M}.formation_flag": "Formation Flag",
    f"effect.{M}.concealed": "Concealed",
    f"foundation.{M}.low": "Low",
    f"foundation.{M}.mid": "Mid",
    f"foundation.{M}.high": "High",
    f"foundation.{M}.peak": "Peak",
    f"dao.{M}.heaven": "Heaven",
    f"dao.{M}.heaven.desc": "Arrays reach and last 30% more. Talismans 30% stronger. Wider sense. Arrays feed you faster. Melee 10% weaker.",
    f"dao.{M}.earth": "Earth",
    f"dao.{M}.earth.desc": "Two more hearts. Harder to knock back. A heavier Eclipse. Void Step returns 10% slower.",
    f"dao.{M}.heart": "Heart",
    f"dao.{M}.heart.desc": "Arts strike 15% harder. Quicker blows. A wider parry. Each death stirs your heart demon.",
}

SCREEN = {
    "intent_on": "Intent Sight: on",
    "intent_off": "Intent Sight: off",
    "dao_title": "Choose your Dao",
    "dao_take": "Walk it",
    "foundation": "Mortal Base: %s (+%s%%)",
    "foundation_so_far": "Mortal Base so far: %s",
    "dao": "Dao: %s",
    "inscription": "Inscription: %s / 10",
}

MSG = {
    "foundation": "Your mortal base is sealed: %s.",
    "dao_chosen": "You walk the Dao of %s.",
    "sense_locked": "Your spiritual sense wakes at the Five Energies.",
    "sense_wait": "Your sense has not yet gathered.",
    "sense_no_qi": "Too little qi to reach out.",
    "sense_danger": "Something far above you is near.",
    "substitute": "A paper man takes the blow meant for you.",
    "inscription": "Your inscription reaches level %s.",
    "array_idle": "No array answers this flag.",
    "array_fuel": "The array holds for %s more seconds.",
    "array_taken": "This flag already serves an array.",
    "array_few": "An array needs at least three flags within 18 blocks.",
    "array_cap": "You can hold only two arrays at once.",
    "array_court": "The court is at peace. No array of harm may rise here.",
    "array_no_stone": "The array needs a spirit stone to wake.",
}


def build(A, D, put, png, recipe, lang, sprite):
    def item(name, english, image):
        png(A / f"textures/item/{name}.png", image)
        put(A / f"models/item/{name}.json", {"parent": "minecraft:item/generated",
                                             "textures": {"layer0": f"{M}:item/{name}"}})
        lang[f"item.{M}.{name}"] = english

    ink = (34, 30, 44)
    for prefix, (paper, grade) in PAPERS.items():
        for name, (english, seal, glyph) in KINDS.items():
            rows = list(TALISMAN)
            for i, line in enumerate(glyph):
                rows[4 + i] = rows[4 + i][:6] + line.replace(".", "y") + rows[4 + i][10:]
            item(prefix + name, grade + english, sprite(rows, {"y": paper, "r": seal, "k": ink}))
    item("talisman_paper", "Talisman Paper", sprite(PAPER, {"y": (228, 214, 160), "s": (168, 150, 100)}))
    item("talisman_brush", "Talisman Brush",
         sprite(BRUSH, {"w": (150, 100, 60), "b": (100, 66, 40), "g": (200, 170, 90), "h": (90, 84, 110), "k": (28, 24, 40)}))
    for name, (english, color) in DISKS.items():
        item(name, english, sprite(DISK, {"s": (90, 86, 96), "h": (160, 156, 168), "c": color}))

    icon = Image.new("RGBA", (18, 18), (0, 0, 0, 0))
    for x in range(18):
        for y in range(18):
            far = ((x - 8.5) ** 2 + (y - 8.5) ** 2) ** 0.5
            if 5.5 < far <= 7.5 and (x + y) % 3:
                icon.putpixel((x, y), (232, 240, 240, 255))
    png(A / "textures/mob_effect/concealed.png", icon)

    ore(A, D, put, png)
    flag(A, D, put, png)

    lang.update(LANG)
    lang.update({f"screen.{M}.{k}": v for k, v in SCREEN.items()})
    lang.update({f"msg.{M}.{k}": v for k, v in MSG.items()})
    lang.update({f"guide.{M}.page_{n}": text for n, text in GUIDE.items()})

    h = f"{M}:"
    stone = h + "spirit_stone"
    brush, ink_item = h + "talisman_brush", h + "spirit_ink"
    recipe("talisman_paper", ["minecraft:paper", "minecraft:paper", "minecraft:paper", h + "dew_grass"], "talisman_paper", 4)
    recipe("talisman_brush", ["minecraft:stick", "minecraft:feather", "minecraft:string"], "talisman_brush")
    herbs = {"concealment_talisman": "moon_lotus", "thunder_break_talisman": "gale_mint",
             "vajra_talisman": "iron_root", "substitute_talisman": "venom_lily",
             "sword_light_talisman": "ember_ginseng"}
    for name, herb in herbs.items():
        recipe(name, [brush, h + "talisman_paper", ink_item, h + herb], name)
        recipe("spirit_" + name, [brush, h + name, ink_item, stone, stone], "spirit_" + name)
        recipe("earth_" + name, [brush, h + "spirit_" + name, ink_item, h + "beast_core", stone, stone, stone, stone],
               "earth_" + name)
    recipe("formation_flag", ["minecraft:stick", "minecraft:stick", "minecraft:red_wool", stone], "formation_flag", 3)
    base = ["minecraft:polished_andesite", stone]
    recipe("spirit_gathering_disk", base + [h + "moon_lotus", "minecraft:gold_ingot"], "spirit_gathering_disk")
    recipe("suppressing_disk", base + [h + "iron_root", "minecraft:iron_block"], "suppressing_disk")
    recipe("killing_disk", base + [h + "ember_ginseng", "minecraft:iron_sword"], "killing_disk")
    recipe("clear_heart_disk", base + [h + "clear_heart_pill", h + "moon_lotus"], "clear_heart_disk")
    recipe("illusion_disk", base + [h + "gale_mint", "minecraft:glass"], "illusion_disk")

    herb_names = ("dew_grass", "venom_lily", "iron_root", "moon_lotus", "gale_mint", "ember_ginseng")
    put(D / "tags/block/sense_glints.json", {"values": [h + n for n in herb_names] + [
        h + n for n in ("snare_tendon_trap", "maw_fungus", "collapsing_bone_floor", "blood_bell_wire",
                        "cursed_offering_plate", "occular_vein_node", "weeping_marrow_crystal", "star_iron_ore", "amber_star_crystal")] + [
        h + "spirit_soil", h + "trigger_seal", h + "spirit_stone_ore", h + "formation_flag", h + "binding_seal", h + "slaughter_seal", h + "gathering_seal"]})


def add_to_tag(put, D, path, value):
    """Joins the blocks the other generators already listed."""
    tag = D.parent / f"minecraft/tags/block/{path}.json"
    listed = json.loads(tag.read_text(encoding="utf-8")) if tag.exists() else {"values": []}
    if value not in listed["values"]:
        listed["values"].append(value)
    put(tag, listed)


def ore(A, D, put, png):
    """Grey stone with pale green crystal in it, and the thin veins the world grows it in."""
    image = Image.new("RGBA", (16, 16))
    crystals = {(3, 3), (4, 3), (4, 4), (11, 2), (11, 3), (12, 3), (7, 8), (8, 8), (8, 7), (8, 9),
                (3, 12), (4, 12), (12, 11), (13, 11), (12, 12)}
    for x in range(16):
        for y in range(16):
            grain = ((x * 11 + y * 5) % 7 - 3) * 3
            image.putpixel((x, y), (122 + grain, 122 + grain, 126 + grain, 255))
    for x, y in crystals:
        image.putpixel((x, y), (150, 255, 210, 255) if (x + y) % 2 else (70, 190, 150, 255))
    png(A / "textures/block/spirit_stone_ore.png", image)
    put(A / "blockstates/spirit_stone_ore.json", {"variants": {"": {"model": f"{M}:block/spirit_stone_ore"}}})
    put(A / "models/block/spirit_stone_ore.json", {"parent": "minecraft:block/cube_all",
                                                   "textures": {"all": f"{M}:block/spirit_stone_ore"}})
    put(A / "models/item/spirit_stone_ore.json", {"parent": f"{M}:block/spirit_stone_ore"})
    silk = [{"condition": "minecraft:match_tool", "predicate": {"predicates": {"minecraft:enchantments": [
        {"enchantments": "minecraft:silk_touch", "levels": {"min": 1}}]}}}]
    put(D / "loot_table/blocks/spirit_stone_ore.json", {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [
        {"type": "minecraft:alternatives", "children": [
            {"type": "minecraft:item", "name": f"{M}:spirit_stone_ore", "conditions": silk},
            {"type": "minecraft:item", "name": f"{M}:spirit_stone", "functions": [
                {"function": "minecraft:apply_bonus", "enchantment": "minecraft:fortune",
                 "formula": "minecraft:ore_drops"},
                {"function": "minecraft:explosion_decay"}]}]}]}]})
    add_to_tag(put, D, "mineable/pickaxe", f"{M}:spirit_stone_ore")
    add_to_tag(put, D, "needs_iron_tool", f"{M}:spirit_stone_ore")
    # spirit stone is money, so the veins are small, few and deep
    put(D / "worldgen/configured_feature/spirit_stone_ore.json", {"type": "minecraft:ore", "config": {
        "size": 3, "discard_chance_on_air_exposure": 0.0, "targets": [
            {"target": {"predicate_type": "minecraft:tag_match", "tag": tag},
             "state": {"Name": f"{M}:spirit_stone_ore"}}
            for tag in ("minecraft:stone_ore_replaceables", "minecraft:deepslate_ore_replaceables")]}})
    put(D / "worldgen/placed_feature/spirit_stone_ore.json", {"feature": f"{M}:spirit_stone_ore", "placement": [
        {"type": "minecraft:count", "count": 2}, {"type": "minecraft:in_square"},
        {"type": "minecraft:height_range", "height": {"type": "minecraft:uniform",
                                                      "min_inclusive": {"absolute": -48},
                                                      "max_inclusive": {"absolute": 24}}},
        {"type": "minecraft:biome"}]})
    put(D / "neoforge/biome_modifier/spirit_stone_ore.json", {
        "type": "neoforge:add_features", "biomes": "#minecraft:is_overworld",
        "features": f"{M}:spirit_stone_ore", "step": "underground_ores"})


def flag(A, D, put, png):
    """A bamboo pole on a stone foot, with a red pennant and a gold finial."""
    colors = {"pole": (150, 128, 70), "foot": (112, 108, 116), "cloth": (168, 36, 44), "gold": (232, 190, 84)}
    for name, (r, g, b) in colors.items():
        image = Image.new("RGBA", (16, 16))
        for x in range(16):
            for y in range(16):
                grain = ((x * 3 + y * 7) % 5 - 2) * 4
                trim = 60 if name == "cloth" and (y in (3, 8) or x in (10, 14)) else 0
                image.putpixel((x, y), (min(255, r + grain + trim), min(255, g + grain + trim), max(0, b + grain), 255))
        png(A / f"textures/block/flag_{name}.png", image)

    def box(low, high, texture):
        return {"from": low, "to": high,
                "faces": {side: {"texture": texture} for side in ("north", "south", "east", "west", "up", "down")}}

    put(A / "models/block/formation_flag.json", {
        "parent": "minecraft:block/block",
        "textures": {**{name: f"{M}:block/flag_{name}" for name in colors}, "particle": f"{M}:block/flag_cloth"},
        "elements": [box([5, 0, 5], [11, 2, 11], "#foot"), box([7.25, 2, 7.25], [8.75, 15, 8.75], "#pole"),
                     box([6.75, 15, 6.75], [9.25, 16, 9.25], "#gold"), box([8.75, 8, 7.75], [15, 14, 8.25], "#cloth"),
                     box([8.75, 6, 7.75], [12, 8, 8.25], "#cloth")]})
    put(A / "blockstates/formation_flag.json", {"variants": {"": {"model": f"{M}:block/formation_flag"}}})
    put(A / "models/item/formation_flag.json", {"parent": f"{M}:block/formation_flag"})
    put(D / "loot_table/blocks/formation_flag.json", self_drop("formation_flag"))
