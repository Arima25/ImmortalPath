"""Skins, gates, loot, spawns and names for the bandits and rival sects. Run by gen_assets.py."""
from PIL import Image


def epic_fight_disciple(D, put):
    """How the sect disciple fights when Epic Fight is installed; ignored without it."""
    biped = "epicfight:biped/"
    move = {"idle": biped + "living/idle", "walk": biped + "living/walk", "chase": biped + "living/run"}
    # (weapon category, style, reach, attack animations)
    sets = [("sword", "one_hand", 2.8, ["sword_auto1", "sword_auto2", "sword_auto3"]),
            ("dagger", "one_hand", 2.2, [f"mob_dagger_onehand{n}" for n in (1, 2, 3)]),
            ("dagger", "two_hand", 2.2, ["mob_dagger_twohand1", "mob_dagger_twohand2"]),
            ("spear", "two_hand", 3.4, [f"mob_spear_twohand{n}" for n in (1, 2, 3)])]
    put(D / "epicfight_mobpatch/sect_disciple.json", {
        "isHumanoid": True, "renderer": "minecraft:zombie", "model": "epicfight:entity/biped",
        "armature": "epicfight:entity/biped", "faction": "neutral", "default_livingmotions": move,
        "attributes": {"impact": 1.0, "armor_negation": 0.0, "max_strikes": 1, "stun_armor": 0.0,
                       "chasing_speed": 1.0, "scale": 1.0},
        "stun_animations": {"short": biped + "combat/hit_short", "long": biped + "combat/hit_long",
                            "knockdown": biped + "combat/knockdown", "fall": biped + "living/landing"},
        "humanoid_weapon_motions": [{"weapon_categories": c, "style": s, "livingmotions": move}
                                    for c, s, _, _ in sets],
        "combat_behavior": [{"weapon_categories": c, "style": s, "behavior_series": [{
            "weight": 100, "cooldown": 20, "canBeInterrupted": True, "looping": False,
            "behaviors": [{"animation": biped + "combat/" + name, "conditions": [
                {"predicate": "epicfight:within_distance", "min": 0, "max": reach}]} for name in names]}]}
            for c, s, reach, names in sets]})


def build(A, D, ID, RES, put, png, recipe, lang, skin, noisy, fill, spawn):
    epic_fight_disciple(D, put)
    def face(img, name, mask=None, beard=None, scar=False, band=None, hat=None):
        if mask:
            fill(img, mask, 8, 13, 8, 3)
        if beard:
            noisy(img, (10, 14, 4, 2), beard, 8, 80)
        if scar:
            fill(img, (170, 60, 60), 13, 10, 1, 4)
        if band:
            fill(img, band, 8, 10, 8, 1)
            fill(img, band, 0, 10, 8, 1)
            fill(img, band, 16, 10, 16, 1)
        if hat:
            noisy(img, (8, 0, 8, 8), hat, 8, 81)
            noisy(img, (0, 8, 32, 2), hat, 8, 82)
        png(A / f"textures/entity/{name}.png", img)

    face(skin((64, 54, 48), (120, 40, 40), (30, 24, 24)), "cutthroat", mask=(48, 40, 44), band=(130, 40, 40))
    face(skin((88, 96, 62), (150, 120, 80), (60, 40, 28)), "bandit_archer", hat=(104, 84, 54))
    face(skin((110, 70, 46), (60, 50, 46), (30, 24, 24)), "bandit_brute", beard=(40, 28, 22), scar=True)
    face(skin((120, 34, 34), (222, 178, 76), (24, 20, 20)), "bandit_chieftain", beard=(30, 22, 20), scar=True,
         band=(222, 178, 76))
    face(skin((190, 214, 232), (90, 140, 200), (60, 70, 96)), "frost_disciple", band=(90, 140, 200))
    face(skin((236, 244, 250), (130, 200, 230), (232, 236, 242)), "frost_elder", band=(130, 200, 230))
    face(skin((130, 118, 92), (80, 76, 74), (26, 22, 22)), "iron_disciple", band=(80, 76, 74), hat=(222, 170, 135))
    face(skin((84, 70, 58), (170, 140, 80), (150, 150, 150)), "iron_elder", hat=(222, 170, 135), beard=(200, 200, 200))

    face(skin((206, 226, 222), (60, 150, 170), (70, 90, 70)), "loom_disciple", band=(60, 150, 170))
    # the Azure Tiger goes shirtless: a grandmaster's chest and arms, dark trousers, greying hair
    flesh, shade = (206, 148, 112), (160, 104, 80)
    tiger = skin((36, 34, 48), (30, 140, 180), (52, 52, 62))
    noisy(tiger, (16, 20, 24, 12), flesh, 7, 301)          # torso
    noisy(tiger, (20, 16, 16, 4), flesh, 7, 302)
    for x, y, w, h in ((21, 23, 3, 1), (24, 23, 3, 1), (23, 21, 2, 2), (23, 24, 2, 7), (21, 26, 2, 1),
                       (25, 26, 2, 1), (21, 28, 2, 1), (25, 28, 2, 1), (35, 21, 2, 6)):
        fill(tiger, shade, x, y, w, h)                      # chest, stomach and the line of the back
    fill(tiger, (24, 108, 150), 16, 30, 24, 2)              # waist
    for u, v in ((40, 16), (32, 48)):
        noisy(tiger, (u, v + 4, 16, 12), flesh, 7, 303 + u)
        noisy(tiger, (u + 4, v, 8, 4), flesh, 7, 304 + u)
        noisy(tiger, (u, v + 9, 16, 4), (214, 204, 184), 6, 305 + u)   # forearm wraps
        fill(tiger, (150, 140, 124), u, v + 11, 16, 1)
    face(tiger, "loom_elder", beard=(70, 70, 80), band=(30, 140, 180))
    face(skin((96, 76, 40), (232, 190, 70), (26, 22, 30)), "thunder_disciple", band=(232, 190, 70))
    face(skin((104, 62, 160), (220, 208, 240), (38, 22, 56)), "thunder_elder")
    face(skin((40, 44, 58), (80, 200, 170), (20, 20, 26)), "lantern_disciple", mask=(34, 36, 48))
    face(skin((24, 26, 36), (120, 240, 200), (228, 232, 232)), "lantern_elder", band=(120, 240, 200))

    # the Ghost Valley: grey-green disciples, and a master with three faces
    face(skin((70, 92, 88), (190, 220, 200), (24, 30, 34)), "ghost_disciple", mask=(36, 52, 52))
    fairy = skin((120, 196, 170), (232, 200, 110), (34, 30, 40))
    fill(fairy, (242, 232, 208), 20, 20, 8, 5)            # ivory collar and bodice
    fill(fairy, (232, 200, 110), 20, 25, 8, 1)
    face(fairy, "ghost_elder_1", band=(232, 200, 110))
    sword = skin((26, 14, 18), (200, 30, 46), (20, 12, 16))
    for x in (9, 13):
        fill(sword, (255, 70, 40), x, 12, 2, 1)
    fill(sword, (200, 30, 46), 22, 20, 4, 12)
    face(sword, "ghost_elder_2")
    devil = skin((14, 10, 16), (110, 14, 30), (10, 8, 12))
    noisy(devil, (8, 8, 8, 8), (226, 220, 208), 6, 311)   # a face like old bone
    for x in (9, 13):
        fill(devil, (255, 150, 150), x, 12, 2, 1)
    fill(devil, (120, 20, 36), 11, 14, 2, 1)
    for x, y in ((8, 9), (9, 10), (9, 11), (15, 10), (14, 11), (14, 13), (10, 14), (22, 22), (23, 23), (23, 24), (25, 26)):
        fill(devil, (160, 20, 40), x, y, 1, 1)            # crimson veins
    for u, v in ((40, 16), (32, 48)):
        noisy(devil, (u, v + 12, 16, 4), (226, 220, 208), 6, 312 + u)
        fill(devil, (170, 14, 30), u, v + 15, 16, 1)      # blood-tipped fingers
    png(A / "textures/entity/ghost_elder_3.png", devil)
    eyes = Image.new("RGBA", (64, 64))
    for x in (9, 13):
        fill(eyes, (255, 90, 80), x, 12, 2, 1)
    png(A / "textures/entity/ghost_eyes.png", eyes)

    # what hangs from her: one sheet for each life, laid out as GhostDevilClient.dress() reads it
    for n, (silk, trim, hair, ribbon) in enumerate((((140, 214, 186), (232, 200, 110), (30, 26, 36), (242, 232, 208)),
                                                    ((30, 14, 20), (206, 30, 46), (22, 12, 18), (230, 60, 40)),
                                                    ((16, 12, 18), (120, 16, 32), (16, 12, 18), (150, 20, 34))), 1):
        gear = Image.new("RGBA", (128, 64))
        noisy(gear, (0, 0, 40, 14), hair, 6, 320 + n)
        noisy(gear, (40, 0, 20, 14), hair, 6, 321 + n)
        noisy(gear, (60, 0, 24, 8), trim, 8, 322 + n)           # crown
        for x in range(62, 82, 4):
            fill(gear, (70, 200, 160) if n == 1 else (255, 90, 60), x, 2, 2, 2)
        noisy(gear, (84, 0, 8, 8), trim, 8, 323 + n)            # pins
        noisy(gear, (0, 16, 20, 13), silk, 7, 324 + n)          # sleeves
        fill(gear, trim, 0, 27, 20, 2)
        noisy(gear, (24, 16, 32, 18), silk, 7, 325 + n)         # skirt
        fill(gear, trim, 24, 32, 32, 2)
        for x in range(27, 56, 5):
            fill(gear, trim, x, 22, 1, 10)
        noisy(gear, (60, 16, 40, 20), silk, 6, 326 + n)         # hood
        noisy(gear, (100, 16, 20, 18), silk, 6, 327 + n)
        noisy(gear, (60, 32, 22, 11), silk, 6, 328 + n)
        noisy(gear, (0, 32, 4, 4), (226, 220, 208), 6, 329 + n)  # claws
        fill(gear, (170, 14, 30), 0, 35, 4, 1)
        noisy(gear, (8, 32, 6, 15), ribbon, 8, 330 + n)         # ribbons
        noisy(gear, (0, 48, 22, 16), silk, 7, 331 + n)          # cloak
        for x in range(1, 22, 4):
            fill(gear, trim, x, 60, 2, 4)
        png(A / f"textures/entity/ghost_gear_{n}.png", gear)

    for gate, stone, glow, sect in (("ghost_gate", (58, 66, 62), (150, 240, 200), "ghost"),
                                    ("loom_gate", (170, 190, 180), (90, 200, 210), "loom"),
                                    ("thunder_gate", (90, 70, 40), (250, 210, 90), "thunder"),
                                    ("lantern_gate", (38, 40, 52), (130, 245, 200), "lantern"),
                                    ("frost_gate", (150, 180, 200), (225, 250, 255), "frost"),
                                    ("iron_gate", (104, 96, 84), (230, 180, 80), "iron")):
        img = Image.new("RGBA", (16, 16))
        noisy(img, (0, 0, 16, 16), stone, 12, 90 + len(gate))
        fill(img, (40, 36, 44), 0, 0, 16, 2)
        fill(img, (40, 36, 44), 0, 14, 16, 2)
        if sect == "loom":  # crossed threads
            marks = [(3, 4, 10, 1), (3, 8, 10, 1), (3, 11, 10, 1), (5, 3, 1, 10), (10, 3, 1, 10)]
        elif sect == "thunder":  # a bolt
            marks = [(8, 3, 3, 3), (6, 6, 3, 2), (6, 8, 5, 1), (7, 9, 3, 2), (6, 11, 2, 2)]
        elif sect == "lantern":  # a hanging lamp
            marks = [(7, 3, 2, 2), (5, 5, 6, 6), (6, 11, 4, 1), (7, 12, 2, 2)]
        elif sect == "ghost":  # a skull
            marks = [(5, 4, 6, 1), (4, 5, 8, 2), (4, 7, 2, 2), (7, 7, 2, 2), (10, 7, 2, 2), (4, 9, 8, 1),
                     (6, 10, 1, 2), (8, 10, 1, 2), (10, 10, 1, 2)]
        elif sect == "frost":  # a lotus
            marks = [(7, 4, 2, 7), (5, 6, 1, 4), (10, 6, 1, 4), (3, 8, 1, 3), (12, 8, 1, 3), (4, 11, 8, 1)]
        else:  # a mountain
            marks = [(7, 4, 2, 2), (6, 6, 4, 2), (5, 8, 6, 2), (3, 10, 10, 2)]
        for x, y, w, h in marks:
            fill(img, glow, x, y, w, h)
        png(A / f"textures/block/{gate}.png", img)
        put(A / f"blockstates/{gate}.json", {"variants": {"": {"model": f"{ID}:block/{gate}"}}})
        put(A / f"models/block/{gate}.json", {"parent": "minecraft:block/cube_all", "textures": {"all": f"{ID}:block/{gate}"}})
        put(A / f"models/item/{gate}.json", {"parent": f"{ID}:block/{gate}"})
        put(D / f"loot_table/blocks/{gate}.json", {"type": "minecraft:block", "pools": [
            {"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{ID}:{gate}"}],
             "conditions": [{"condition": "minecraft:survives_explosion"}]}]})

    put(RES / "data/minecraft/tags/block/mineable/pickaxe.json",
        {"values": [f"{ID}:{b}" for b in ("sect_gate", "spirit_stele", "frost_gate", "iron_gate", "loom_gate", "thunder_gate", "lantern_gate", "ghost_gate")]})
    stone = "minecraft:stone_bricks"
    recipe("loom_gate", [stone, stone, "minecraft:iron_ingot", "minecraft:string"], "loom_gate")
    recipe("thunder_gate", [stone, stone, "minecraft:iron_ingot", "minecraft:gold_ingot"], "thunder_gate")
    recipe("lantern_gate", [stone, stone, "minecraft:iron_ingot", "minecraft:soul_sand"], "lantern_gate")
    recipe("ghost_gate", [stone, stone, "minecraft:iron_ingot", "minecraft:bone"], "ghost_gate")
    recipe("frost_gate", [stone, stone, "minecraft:iron_ingot", "minecraft:snowball"], "frost_gate")
    recipe("iron_gate", [stone, stone, "minecraft:iron_ingot", "minecraft:iron_ingot"], "iron_gate")

    def loot(entity, *drops):
        pools = []
        for item, chance in drops:
            name = item if ":" in item else f"{ID}:{item}"
            pool = {"rolls": 1, "entries": [{"type": "minecraft:item", "name": name}]}
            if chance < 1:
                pool["conditions"] = [{"condition": "minecraft:random_chance", "chance": chance}]
            pools.append(pool)
        put(D / f"loot_table/entities/{entity}.json", {"type": "minecraft:entity", "pools": pools})

    loot("cutthroat", ("minecraft:iron_nugget", 0.6), ("throwing_knife", 0.3), ("twin_daggers", 0.05))
    loot("bandit_archer", ("minecraft:arrow", 0.8), ("sleeve_dart", 0.3))
    loot("bandit_brute", ("minecraft:iron_ingot", 0.5), ("great_sabre", 0.08))
    loot("bandit_chieftain", ("dao", 0.5), ("minecraft:emerald", 1), ("manual_severing_arc", 0.3))
    loot("frost_disciple", ("iron_fan", 0.1))
    loot("frost_elder", ("manual_gale_fan", 1), ("jian", 0.5))
    loot("iron_disciple", ("iron_staff", 0.1))
    loot("iron_elder", ("manual_gale_thrust", 1), ("guandao", 0.5))

    loot("loom_disciple", ("jian", 0.1), ("minecraft:string", 0.6))
    loot("loom_elder", ("azure_gauntlets", 1), ("manual_gale_fan", 0.3))
    loot("thunder_disciple", ("iron_spear", 0.15))
    loot("thunder_elder", ("thunder_greatsword", 1), ("manual_gale_thrust", 0.5))
    loot("lantern_disciple", ("twin_daggers", 0.1))
    loot("lantern_elder", ("iron_staff", 1), ("hollow_edge_shard", 1))
    loot("ghost_disciple", ("twin_daggers", 0.08), ("minecraft:bone", 0.6))
    # the master's own rewards are rare and chosen in GhostDevil, not here
    loot("ghost_elder", ("minecraft:bone", 1))
    for k, v in {"ghost_disciple": "Ghost Valley Disciple", "ghost_elder": "White Bone Ghost Devil",
                 "master_name_ghost": "The Fairy of the Ghost Valley", "loom_disciple": "Cerulean Loom Disciple", "loom_elder": "Cerulean Loom Elder",
                 "thunder_disciple": "Gilded Thunder Disciple", "thunder_elder": "Gilded Thunder Elder",
                 "lantern_disciple": "Hollow Lantern Disciple", "lantern_elder": "Hollow Lantern Elder",
                 "master_name_loom": "Lan Zhen, the Azure Tiger", "master_name_thunder": "Thunder Lord Kang",
                 "master_name_lantern": "Lantern Keeper Wen"}.items():
        lang[f"entity.immortalpath.{k}"] = v
    for sect, name in (("loom", "Cerulean Loom Pavilion"), ("thunder", "Gilded Thunder Court"),
                       ("lantern", "Hollow Lantern Valley"), ("ghost", "Ghost Valley")):
        lang[f"block.immortalpath.{sect}_gate"] = f"{name} Gate (Sect Challenge)"
        lang[f"msg.immortalpath.challenge_begin_{sect}"] = f"The {name} answers your challenge!"
        lang[f"msg.immortalpath.sect_defeated_{sect}"] = f"You have bested the {name}"

    # each great sect's court generates in the country it rules
    for sect, biomes, chance in (("loom", "#c:is_plains", 400), ("thunder", "#minecraft:is_mountain", 220),
                                 ("lantern", "#minecraft:is_ocean", 700),
                                 ("ghost", "#c:is_swamp", 300)):
        name = f"{sect}_compound"
        put(D / f"worldgen/configured_feature/{name}.json", {"type": f"{ID}:{name}", "config": {}})
        put(D / f"worldgen/placed_feature/{name}.json", {"feature": f"{ID}:{name}", "placement": [
            {"type": "minecraft:rarity_filter", "chance": chance}, {"type": "minecraft:in_square"},
            {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"}, {"type": "minecraft:biome"}]})
        put(D / f"neoforge/biome_modifier/{name}.json", {"type": "neoforge:add_features", "biomes": biomes,
                                                          "features": f"{ID}:{name}", "step": "surface_structures"})

    # ---- demonic path ----
    face(skin((52, 66, 40), (130, 190, 60), (20, 30, 20)), "venom_adept", mask=(60, 90, 40))
    face(skin((92, 14, 24), (210, 50, 50), (236, 232, 232)), "blood_cultivator", band=(20, 8, 10))
    puppet = skin((74, 70, 62), (110, 96, 70), (48, 46, 40))
    noisy(puppet, (8, 8, 8, 8), (126, 140, 110), 10, 83)
    for x in (9, 13):
        fill(puppet, (20, 20, 16), x, 12, 2, 1)
    fill(puppet, (232, 208, 90), 11, 8, 2, 4)  # the talisman on its brow
    fill(puppet, (170, 40, 40), 11, 9, 2, 1)
    png(A / "textures/entity/corpse_puppet.png", puppet)

    # ---- spirit beasts, painted to fit their box models ----
    def hide(base, seed):
        img = Image.new("RGBA", (64, 64))
        noisy(img, (0, 0, 64, 64), base, 10, seed)
        return img

    wolf = hide((150, 164, 176), 84)
    noisy(wolf, (8, 32, 22, 11), (214, 226, 232), 8, 85)  # pale tail
    for x in (6, 9):
        fill(wolf, (80, 240, 230), x, 27, 1, 1)
    fill(wolf, (30, 30, 36), 25, 23, 3, 1)
    png(A / "textures/entity/gale_wolf.png", wolf)

    tortoise = hide((112, 118, 96), 86)
    noisy(tortoise, (0, 40, 48, 12), (86, 104, 70), 8, 87)  # skin of head and legs
    for x in (20, 25):
        fill(tortoise, (64, 66, 56), x, 0, 1, 16)
    for y in (5, 10):
        fill(tortoise, (64, 66, 56), 16, y, 14, 1)
    fill(tortoise, (90, 130, 70), 12, 23, 10, 4)  # moss on the dome
    for x in (6, 10):
        fill(tortoise, (240, 200, 80), x, 47, 1, 1)
    png(A / "textures/entity/stone_tortoise.png", tortoise)

    hawk = hide((66, 74, 110), 88)
    for x in (34, 37):
        fill(hawk, (255, 240, 120), x, 5, 1, 1)
    noisy(hawk, (46, 0, 8, 4), (230, 180, 50), 8, 89)  # beak
    for x in (2, 8, 14, 21, 27, 33):
        fill(hawk, (255, 230, 110), x, 16, 2, 8)  # lightning stripes on the wings
    png(A / "textures/entity/thunder_hawk.png", hawk)

    loot("gale_wolf", ("beast_core", 0.3), ("minecraft:bone", 0.6))
    loot("stone_tortoise", ("beast_core", 1), ("minecraft:turtle_scute", 0.6))
    loot("thunder_hawk", ("beast_core", 0.6), ("minecraft:feather", 1))
    loot("venom_adept", ("venom_sac", 1), ("antidote_pill", 0.5), ("sleeve_dart", 0.5))
    loot("blood_cultivator", ("marrow_washing_pill", 0.25), ("dao", 0.1), ("minecraft:redstone", 0.8),
         ("hollow_edge_shard", 0.15))
    loot("corpse_puppet", ("minecraft:rotten_flesh", 1), ("minecraft:iron_nugget", 0.5))

    spawn("gale_wolf", 12, 3, 4, "#minecraft:is_forest")
    spawn("stone_tortoise", 5, 1, 1)
    spawn("thunder_hawk", 10, 1, 1, "#minecraft:is_mountain")
    spawn("venom_adept", 6, 1, 1)
    spawn("blood_cultivator", 4, 1, 1)
    spawn("corpse_puppet", 15, 1, 2)

    for k, v in {"gale_wolf": "Gale Wolf", "stone_tortoise": "Stone Tortoise", "thunder_hawk": "Thunder Hawk",
                 "venom_adept": "Venom Adept", "blood_cultivator": "Blood Cultivator",
                 "corpse_puppet": "Corpse Puppet"}.items():
        lang[f"entity.immortalpath.{k}"] = v

    spawn("cutthroat", 30, 2, 3)
    spawn("bandit_archer", 20, 1, 2)
    spawn("bandit_brute", 8, 1, 1)
    spawn("bandit_chieftain", 3, 1, 1)

    for k, v in {"cutthroat": "Cutthroat", "bandit_archer": "Bandit Archer", "bandit_brute": "Bandit Brute",
                 "bandit_chieftain": "Bandit Chieftain", "frost_disciple": "Frost Lotus Disciple",
                 "frost_elder": "Frost Lotus Elder", "iron_disciple": "Iron Mountain Disciple",
                 "iron_elder": "Iron Mountain Elder", "master_name_frost": "Matron Bai of the Frost Lotus",
                 "master_name_iron": "Elder Shi of the Iron Mountain"}.items():
        lang[f"entity.immortalpath.{k}"] = v
    lang.update({
        "block.immortalpath.frost_gate": "Frost Lotus Gate (Sect Challenge)",
        "block.immortalpath.iron_gate": "Iron Mountain Gate (Sect Challenge)",
        "msg.immortalpath.challenge_begin_frost": "The Frost Lotus Sect answers your challenge!",
        "msg.immortalpath.challenge_begin_iron": "The Iron Mountain Sect answers your challenge!",
        "msg.immortalpath.sect_defeated_frost": "You have bested the Frost Lotus Sect",
        "msg.immortalpath.sect_defeated_iron": "You have bested the Iron Mountain Sect",
    })
