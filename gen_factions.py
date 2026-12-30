"""Sects, wanderers and karma: items, recipes, folk skins, spirit stone drops and text. gen_assets.py calls build()."""
import json

M = "immortalpath"

STONE = ["................", "................", ".......ww.......", "......wcbb......", ".....wccbbd.....",
         ".....wcbbbd.....", "....wccbbbdd....", "....wcbbbbbd....", "....wcbbbbdd....", ".....wbbbbd.....",
         ".....cbbbdd.....", "......bbdd......", ".......dd.......", "................", "................",
         "................"]
TOKEN = ["................", "......rr........", ".......r........", ".....ggggg......", ".....gwwwg......",
         ".....gwkwg......", ".....gkkkg......", ".....gwkwg......", ".....gkwkg......", ".....gwwwg......",
         ".....ggggg......", ".......r........", "......rrr.......", "......r.r.......", "................",
         "................"]
BANDAGE = ["................", "................", ".....wwwwww.....", "....wddddddw....", "...wdwwwwwwdw...",
           "...wdwddddwdw...", "...wdwdwwdwdw...", "...wdwddddwdw...", "...wdwwwwwwdw...", "....wddddddw....",
           ".....wwwwwwww...", "..........wwww..", "............ww..", "................", "................",
           "................"]
PILL = ["................", "................", "................", "................", "......oooo......",
        ".....ohhooo.....", "....ohhooooo....", "....ohooooso....", "....oooooooo....", "....ooooosso....",
        ".....oosssoo....", "......oooo......", "................", "................", "................",
        "................"]
SCROLL = ["................", "................", "..kk............", ".kppppppppppp...", ".kpppppppppppkk.",
          "..pssspsspppk...", "..ppppppppppp...", "..pspssspsspp...", "..ppppppppppp...", "..pssspsppssp...",
          "..ppppppppppp...", ".kpppppppppppkk.", ".kppppppppppk...", "..kk............", "................",
          "................"]
TALISMAN = ["................", ".....yyyyyy.....", ".....yyyyyy.....", ".....yykkyy.....", ".....ykkkky.....",
            ".....kkkkkkk....", ".....ykkkyk.....", ".....yykyyy.....", ".....yyyyyy.....", ".....yrrrry.....",
            ".....yyyyyy.....", "......yyyy......", ".......cc.......", "......cccc......", ".......cc.......",
            "................"]

ITEMS = {
    "spirit_stone": ("Spirit Stone", STONE,
                     {"w": (230, 255, 255), "c": (160, 235, 245), "b": (80, 180, 220), "d": (44, 96, 150)}),
    "sect_token": ("Sect Token", TOKEN,
                   {"r": (168, 36, 40), "g": (216, 170, 70), "w": (232, 222, 190), "k": (56, 42, 40)}),
    "bandage": ("Bandage", BANDAGE, {"w": (236, 232, 220), "d": (188, 178, 160)}),
    "stamina_pill": ("Stamina Pill", PILL, {"o": (222, 168, 60), "h": (255, 232, 160), "s": (150, 100, 36)}),
    "blood_frenzy_pill": ("Blood Frenzy Pill", PILL, {"o": (168, 30, 46), "h": (255, 130, 130), "s": (90, 10, 30)}),
    "clear_heart_pill": ("Clear-Heart Pill", PILL, {"o": (186, 226, 236), "h": (255, 255, 255), "s": (110, 160, 190)}),
    "rumor_scroll": ("Rumor Scroll", SCROLL, {"p": (222, 208, 170), "s": (70, 60, 78), "k": (90, 58, 110)}),
    "wayfinder_talisman": ("Sect Wayfinder Talisman", TALISMAN,
                           {"y": (236, 214, 136), "k": (28, 24, 40), "r": (168, 36, 40), "c": (130, 230, 255)}),
}

SECTS = {"cinder": "Cinder Gate", "frost": "Frost Lotus", "iron": "Iron Mountain", "loom": "Cerulean Loom",
         "thunder": "Gilded Thunder", "lantern": "Hollow Lantern", "ghost": "Ghost Valley"}

LANG = {
    "entity.immortalpath.folk": "Wanderer",
    "entity.immortalpath.folk_elder": "%s Elder",
    "entity.immortalpath.folk_injured": "Injured %s Disciple",
    "entity.immortalpath.folk_rogue": "Travelling Rogue Cultivator",
    "entity.immortalpath.folk_scout": "Demonic Path Scout",
    "entity.immortalpath.heart_mirror": "Heart Demon Mirror",
    "entity.immortalpath.enforcement_elder": "Enforcement Elder",
    **{f"sect.immortalpath.{k}": v for k, v in SECTS.items()},
    "sect_rank.immortalpath.enemy": "Enemy",
    "sect_rank.immortalpath.outsider": "Outsider",
    "sect_rank.immortalpath.outer": "Outer Disciple",
    "sect_rank.immortalpath.inner": "Inner Disciple",
    "sect_rank.immortalpath.core": "Core Disciple",
    "rumor.immortalpath.thunder": "A golden palace takes lightning on a peak, %1$s, %2$s.",
    "rumor.immortalpath.loom": "Blue silk hangs in old woods on high ground, %1$s, %2$s.",
    "rumor.immortalpath.ghost": "A valley of white bone gapes in dark land, %1$s, %2$s.",
    **{f"bearing.immortalpath.{k}": f"to the {v}" for k, v in {
        "north": "north", "northeast": "north-east", "east": "east", "southeast": "south-east", "south": "south",
        "southwest": "south-west", "west": "west", "northwest": "north-west"}.items()},
    "band.immortalpath.near": "close by",
    "band.immortalpath.some_way": "some way off",
    "band.immortalpath.far": "a long journey",
    "band.immortalpath.very_far": "very far",
    "errand.immortalpath.herbs": "Errand: bring Dew Grass (%s/%s)",
    "errand.immortalpath.bandits": "Errand: put down bandits (%s/%s)",
    "errand.immortalpath.beast": "Errand: cull a spirit beast (%s/%s)",
    "msg.immortalpath.path_righteous": "Righteous",
    "msg.immortalpath.path_demonic": "Demonic",
    "msg.immortalpath.path_unaligned": "Unaligned",
    "msg.immortalpath.standing": "%s now counts you: %s",
    "msg.immortalpath.already_pledged": "You are already a disciple of %s.",
    "msg.immortalpath.pledged_elsewhere": "Leave your sect before you pledge to %s.",
    "msg.immortalpath.sect_refuses": "%s will not have you.",
    "msg.immortalpath.pledged": "You pledge yourself to %s.",
    "msg.immortalpath.betrayed": "You forsake %s. Their disciples will hunt you for a while.",
    "msg.immortalpath.renounce_warning": "Ask again to forsake %s. It will be remembered as betrayal.",
    "msg.immortalpath.rested": "The quiet of the compound restores you.",
    "msg.immortalpath.hunted": "Righteous disciples have found you.",
    "msg.immortalpath.needs_medicine": "They need a Mending Pill or an Antidote Pill.",
    "msg.immortalpath.tended": "Their breathing steadies. They will not forget this.",
    "msg.immortalpath.errand_done": "Errand complete.",
    "msg.immortalpath.errand_ready": "The errand is done. Report to an elder.",
    "msg.immortalpath.no_rumor": "Nothing new comes to mind.",
    "msg.immortalpath.reading": "You work through the scroll...",
    "msg.immortalpath.no_way": "The talisman stirs, but you have heard of no court to seek.",
    "msg.immortalpath.elder_refuses": "The elder turns away from you.",
    "msg.immortalpath.scout_refuses": "The scout spits. 'Righteous dog.'",
    "msg.immortalpath.clear_heart": "Your heart grows still.",
    "msg.immortalpath.mirror_rises": "Your own shadow bars the way. Cut it down to break through.",
    "msg.immortalpath.mirror_slain": "The shadow breaks apart. Nothing holds you back.",
    "screen.immortalpath.standing": "Standing",
    "screen.immortalpath.standing_title": "Your Standing",
    "screen.immortalpath.karma": "Path: %s (%s)",
    "screen.immortalpath.rogue": "Rogue Cultivator, sworn to no sect",
    "screen.immortalpath.pledged": "Sworn to %s: %s",
    "screen.immortalpath.rep": "%s (%s)",
    "screen.immortalpath.no_errand": "No errand. Sneak and use an elder to take one.",
    "screen.immortalpath.rumors": "Rumors",
    "screen.immortalpath.no_rumors": "None yet. Tend the injured or buy a Rumor Scroll.",
}


def build(A, D, put, png, recipe, lang, skin, sprite):
    for name, (english, rows, colors) in ITEMS.items():
        png(A / f"textures/item/{name}.png", sprite(rows, colors).crop((0, 0, 16, 16)))
        put(A / f"models/item/{name}.json", {"parent": "minecraft:item/generated",
                                             "textures": {"layer0": f"{M}:item/{name}"}})
        lang[f"item.{M}.{name}"] = english
    lang.update(LANG)

    recipe("bandage", ["minecraft:string", "minecraft:string", "minecraft:paper"], "bandage", 2)
    recipe("stamina_pill", [f"{M}:dew_grass", "minecraft:sweet_berries"], "stamina_pill")
    recipe("wayfinder_talisman", ["minecraft:paper", "minecraft:amethyst_shard", "minecraft:feather",
                                  f"{M}:spirit_stone"], "wayfinder_talisman")
    recipe("clear_heart_pill", [f"{M}:dew_grass", f"{M}:dew_grass", f"{M}:venom_lily"], "clear_heart_pill")

    for who, robe, trim, hair in (("elder", (96, 104, 128), (222, 200, 130), (206, 206, 212)),
                                  ("rogue", (112, 92, 62), (60, 120, 100), (48, 36, 30)),
                                  ("injured", (150, 150, 158), (150, 36, 40), (36, 30, 34)),
                                  ("scout", (40, 28, 52), (140, 40, 60), (22, 18, 26))):
        png(A / f"textures/entity/folk_{who}.png", skin(robe, trim, hair))

    # spirit stones join what these already drop: (chance, most at once)
    for entity, chance, most in (("cutthroat", 0.4, 1), ("bandit_archer", 0.4, 1), ("bandit_brute", 0.6, 2),
                                 ("bandit_chieftain", 1, 5), ("sect_disciple", 0.4, 2), ("sect_master", 1, 5),
                                 ("frost_disciple", 0.4, 2), ("iron_disciple", 0.4, 2), ("loom_disciple", 0.4, 2),
                                 ("thunder_disciple", 0.4, 2), ("lantern_disciple", 0.4, 2),
                                 ("ghost_disciple", 0.4, 2)):
        path = D / f"loot_table/entities/{entity}.json"
        table = json.loads(path.read_text(encoding="utf-8"))
        pool = {"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{M}:spirit_stone", "functions": [
            {"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": 1, "max": most}}]}]}
        if chance < 1:
            pool["conditions"] = [{"condition": "minecraft:random_chance", "chance": chance}]
        table["pools"].append(pool)
        put(path, table)
