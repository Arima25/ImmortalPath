"""The peoples of the Bright Cold Realm: their skins, the three blocks of their outposts, what they trade, and their
English and Chinese. gen_assets.py calls build(); gen_zh.py takes words(1)."""
from PIL import Image, ImageDraw

M = "immortalpath"

BLOCKS = {
    "ascender_registry_stele": ("Ascender Registry Stele", "飞升录名碑"),
    "wayfinder_beacon": ("Wayfinder Beacon", "指路灵灯"),
    "amber_vein_stone": ("Amber Vein Stone", "琥珀灵脉石"),
}
ITEMS = {
    "celestial_jade": ("Celestial Jade", "天灵玉"),
    "true_dragon_blood": ("True Dragon Blood", "真龙精血"),
    "heart_glass": ("Heart Glass", "心晶"),
    "dragon_vein_ingot": ("Dragon-Vein Ingot", "龙脉锭"),
    "pure_breath_manual": ("Pure Celestial Breath Manual", "清灵吐纳诀"),
    "emotion_pearl": ("Emotion Pearl", "观情珠"),
    "heart_scripture": ("Heart-Path Scripture", "心道经"),
}
# race: English, Chinese, flesh, robe, trim, hair
RACES = {
    "tall_tree": ("Tall Tree", "高木族", (168, 150, 112), (86, 120, 92), (212, 196, 132), (58, 84, 52)),
    "paired_wings": ("Paired Wings", "双翼族", (232, 196, 170), (226, 232, 244), (150, 176, 220), (238, 240, 250)),
    "human": ("Human", "人族", (222, 170, 135), (232, 228, 214), (196, 160, 80), (34, 28, 34)),
    "asura": ("Fighting Ghost", "斗鬼族", (176, 92, 84), (126, 30, 36), (236, 188, 72), (40, 20, 24)),
    "rotting_owl": ("Rotting Owl", "腐枭族", (160, 150, 158), (64, 52, 70), (150, 128, 100), (96, 82, 92)),
    "fungal_bone": ("Fungal Bone", "菌骨族", (214, 206, 186), (118, 100, 84), (232, 224, 200), (190, 164, 136)),
    "dragon": ("Dragon", "龙族", (214, 168, 124), (150, 104, 44), (244, 208, 112), (96, 52, 24)),
    "peng": ("Peng", "鹏族", (214, 170, 130), (180, 132, 48), (90, 62, 28), (222, 188, 100)),
    "peacock": ("Peacock", "孔雀族", (232, 198, 172), (28, 136, 118), (72, 100, 224), (24, 62, 100)),
    "blood_shark": ("Blood Shark", "血鲨族", (150, 158, 172), (122, 30, 42), (210, 210, 214), (92, 24, 32)),
    "insect": ("Insect", "虫族", (156, 168, 100), (84, 92, 44), (200, 224, 64), (46, 52, 30)),
    "heart": ("Heart", "心族", (230, 200, 190), (88, 60, 128), (232, 112, 160), (206, 196, 232)),
}
ROLES = {"guard": ("Guard", "守卫"), "elder": ("Elder", "长老"), "scout": ("Scout", "斥候"), "raider": ("Raider", "掠袭者"),
         "inspector": ("Inspector", "巡察使"), "champion": ("Champion", "盟中战将"), "guardian": ("Guardian", "镇界者"),
         "refugee": ("Refugee", "逃难者")}
WORDS = {
    "entity": {
        "bright_cold_folk": ("Bright Cold Cultivator", "明寒修士"),
        "four_axis_inspector": ("Four-Axis Inspector", "四轴巡察使"),
        "alliance_champion": ("Alliance Champion", "真龙盟战将"),
        "tribe_title": ("%s %s", "%s%s"),
        "bright_cold_guardian": ("Guardian of the Bright Cold", "明寒镇界者"),
    },
    "tribe": {"heaven": ("Heaven Tribe", "天部"), "earth": ("Earth Tribe", "地部"), "heart": ("Heart Tribe", "心部")},
    "tribe_rank": {"enemy": ("enemy", "仇敌"), "stranger": ("stranger", "陌客"), "guest": ("guest", "客卿"),
                   "trusted": ("trusted", "亲信"), "honored": ("honoured", "上宾")},
    "seat": {"tall_tree": ("Tall Tree terraces", "高木灵台"), "cloud_spires": ("Paired Wings cloud spires", "双翼云塔"),
             "asura_fortress": ("Asura war-fortress", "斗鬼战堡"), "beast_citadel": ("Beast Alliance citadel", "百兽盟城"),
             "shark_trench": ("Blood Shark trench", "血鲨深渊")},
    "compass": {"east": ("east", "东"), "southeast": ("south-east", "东南"), "south": ("south", "南"),
                "southwest": ("south-west", "西南"), "west": ("west", "西"), "northwest": ("north-west", "西北"),
                "north": ("north", "北"), "northeast": ("north-east", "东北")},
    "msg": {
        "vein_celestial": ("You have entered the Heaven Tribe's Dragon Vein — Celestial Qi surges.", "你已踏入天部龙脉，天灵之气汹涌。"),
        "vein_beast_blood": ("You have entered the Earth Tribe's Dragon Vein — Beast-blood Qi thickens.", "你已踏入地部龙脉，兽血之气浓重。"),
        "vein_chaos_heart": ("You have crossed into the Chaos Realm — the Qi turns wild.", "你已踏入混沌界，灵气狂乱。"),
        "tribe_rank": ("The %s now counts you: %s.", "%s如今视你为：%s。"),
        "inspect_clear": ("Inspector: \"Your path is clean. Register at the stele and walk freely.\"", "巡察使：“道途清白，去碑前录名，自行通行。”"),
        "inspect_surtr": ("Inspector: \"The fire giant's mark is on you. Pay %s spirit stones, show orthodox merit, or be gone from Heaven's vein.\"",
                          "巡察使：“你身带炎巨人印记。缴 %s 枚灵石、拿出正道功德，否则离开天部龙脉。”"),
        "inspect_tainted": ("Inspector: \"The Void clings to you! Pay %s spirit stones at once, or leave Heaven's vein.\"",
                            "巡察使：“虚空污秽缠身！速缴 %s 枚灵石，否则滚出天部龙脉。”"),
        "inspect_hunted": ("The Inspectors have lost patience. Flee past the Dragon Vein border, or pay them.", "巡察使耐心已尽。逃过龙脉边界，或缴纳通关灵石。"),
        "inspect_short": ("Inspector: \"The toll is %s spirit stones. You do not have it.\"", "巡察使：“通关须 %s 枚灵石，你拿不出来。”"),
        "inspect_paid": ("Inspector: \"Entered in the register. Do not make us look twice.\"", "巡察使：“已录名。别让我们再查你一回。”"),
        "inspector_passed": ("Inspector: \"You are registered. Move along.\"", "巡察使：“你已录名，走吧。”"),
        "guardian_warns": ("The Guardian does not move. Your blow ends a hand's breadth from them.", "镇界者纹丝不动，你的攻势止于其身前一掌。"),
        "guardian_speaks": ("\"Between yin that is illusion and yang that takes flesh, I hold this realm. Walk it well.\"", "“幻阴实阳之间，吾镇此界。好自行之。”"),
        "champion_accepts": ("Champion: \"Strike me, if you would be heard among the bloodlines.\"", "战将：“想在诸血脉中说得上话，就向我出手。”"),
        "champion_falls": ("The champion falls. The True Dragon Alliance will speak with you now.", "战将落败。真龙盟如今愿与你说话了。"),
        "greet_heaven": ("\"Keep to the order of Heaven, ascender.\"", "“飞升者，守天部的规矩。”"),
        "greet_earth": ("\"Strength speaks here. Show some.\"", "“此地以力为尊，拿点本事出来。”"),
        "greet_heart": ("\"Your colours are loud today.\"", "“你今日的情色很是喧闹。”"),
        "elder_refuses_tribe": ("The elder turns away. Your name is ill spoken of among their people.", "长老转身不语。你在其族中声名狼藉。"),
        "tribute_heaven": ("Elder: \"Blood of the beast bloodlines. Heaven remembers.\"", "长老：“兽脉精血。天部记下了。”"),
        "tribute_earth": ("Elder: \"Celestial jade, taken from under their noses. Good.\"", "长老：“从他们眼皮底下取来的天灵玉。好。”"),
        "tribute_heart": ("Elder: \"You carried it gently. We saw.\"", "长老：“你小心带来了它，我们看见了。”"),
        "read_shadow": ("Elder: \"Something of yours is clawing to get out. Steady your heart before Heaven does it for you.\"", "长老：“你心中有物欲破而出。趁天劫未至，先稳住道心。”"),
        "read_blood": ("Elder: \"Red, and old red under it. You have enjoyed some of it.\"", "长老：“赤色之下还有旧赤。你曾乐在其中。”"),
        "read_white": ("Elder: \"A clean, hard white. Mind it does not make you cruel to the unclean.\"", "长老：“一片刚白。当心它让你苛待不洁之人。”"),
        "read_plain": ("Elder: \"Grey, and undecided. That is no bad thing yet.\"", "长老：“灰色未定。眼下倒不算坏事。”"),
        "read_heaven": ("Elder: \"Your Dao looks upward and counts ranks. Look at faces too.\"", "长老：“你的道仰首数阶位，也该看看人的脸。”"),
        "read_earth": ("Elder: \"Your Dao is heavy and patient. It will hold others, if you let it.\"", "长老：“你的道厚重而耐，若你愿意，可以承托他人。”"),
        "read_heart": ("Elder: \"You walk our road already. Then you need less from us than you fear.\"", "长老：“你已走在我们的路上，所需于我们者，比你担心的少。”"),
        "earth_mocks": ("Elder: \"You? Come back when you can stand against our champion.\"", "长老：“就凭你？能与我族战将一战再来。”"),
        "vein_forged": ("The smiths work a Dragon-Vein ingot into your weapon.", "匠人将一枚龙脉锭锻入你的兵刃。"),
        "refugee_thanks": ("\"Food, and no chain with it. The Heart Tribe will hear of this.\"", "“给吃的，却不带锁链。此事心部会知道的。”"),
        "refugee_rests": ("\"We are resting. We have not rested in a long while.\"", "“我们在歇息。很久没能歇过了。”"),
        "refugee_asks": ("\"We fled the beast pens. Have you anything to eat?\"", "“我们从兽栏逃出来的。可有吃食？”"),
        "skirmish": ("Steel rings nearby: Heaven scouts and Earth raiders have met at the border.", "附近兵刃交鸣：天部斥候与地部掠袭者在边界相遇。"),
        "registry_head": ("— Ascender Registry —", "— 飞升录名 —"),
        "registry_line": ("%s: %s (%s)", "%s：%s（%s）"),
        "registry_state_0": ("Inspection: not yet made.", "查验：尚未进行。"),
        "registry_state_1": ("Inspection: under question.", "查验：待审。"),
        "registry_state_2": ("Inspection: wanted.", "查验：缉拿中。"),
        "registry_state_3": ("Inspection: passed.", "查验：已通过。"),
        "beacon_storm": ("The violet light points outward: the Chaos Realm begins %s blocks from here.", "紫光指向界外：距此 %s 格即入混沌界。"),
        "beacon_seat": ("%s — %s blocks to the %s.", "%s：相距 %s 格，方位%s。"),
        "used_pure_breath_manual": ("The breath runs clear through you.", "清灵之息贯通周身。"),
        "used_emotion_pearl": ("The pearl breaks. You begin to see the colours of what others feel.", "珠碎光生。你开始看见他人情绪的颜色。"),
        "used_heart_scripture": ("Your heart settles. The shadow in you is quiet, and you are braced for the tribulation.", "道心归定。心魔沉寂，天劫亦有所备。"),
    },
}
def words(i):
    data = {f"block.{M}.{key}": pair[i] for key, pair in BLOCKS.items()}
    data.update({f"item.{M}.{key}": pair[i] for key, pair in ITEMS.items()})
    data.update({f"race.{M}.{key}": row[i] for key, row in RACES.items()})
    data.update({f"tribe_role.{M}.{key}": pair[i] for key, pair in ROLES.items()})
    for kind, table in WORDS.items():
        data.update({f"{kind}.{M}.{key}": pair[i] for key, pair in table.items()})
    return data


def sprite(rows, colours):
    img = Image.new("RGBA", (16, 16))
    for y, row in enumerate(rows):
        for x, ch in enumerate(row[:16]):
            if ch != ".":
                img.putpixel((x, y), colours[ch] + (255,))
    return img


GEM = ["", "", ".......oo", "......oaao", ".....oaabao", "....oaabbaao", "....oaabbaao", "...oaaaaaaaao",
       "...oaacaaccao", "....oaccccao", "....oacccao", ".....oacco", "......oco", ".......o"]
VIAL = ["", "......oooo", "......occo", "......oooo", ".......gg", "......g..g", ".....g....g", "....g.aaaa.g",
        "....gaabaaag", "....gabaaaag", "....gaaaaaag", "....gaaaacag", ".....gaaaag", "......gggg"]
INGOT = ["", "", "", "", "........oooo", "......ooaabao", "....ooaabbaao", "..ooaabbaaaco", ".oaabaaaaccco",
         ".oooooooocccco", ".occcccccocco", "..occcccccoo", "...ooooooo"]
BOOK = ["", "...oooooooooo", "...oaaaaaaabo", "...oaccccccbo", "...oacaaaacbo", "...oacaccacbo", "...oacaccacbo",
        "...oacaaaacbo", "...oaccccccbo", "...oaaaaaaabo", "...oaaaaaaabo", "...oaaaaaaabo", "...oooooooooo", "....bbbbbbbbb"]
PEARL = ["", "", "", "......oooo", "....ooaaaaoo", "...oaabbaaaao", "...oabbaaaaao", "..oaabaaaaaaco",
         "..oaaaaaaaaaco", "...oaaaaaacco", "...oaaaacccco", "....ooccccoo", "......oooo"]


def icons():
    ink = (36, 30, 44)
    return {
        "celestial_jade": sprite(GEM, {"o": ink, "a": (160, 226, 196), "b": (240, 255, 246), "c": (96, 176, 154)}),
        "heart_glass": sprite(GEM, {"o": ink, "a": (190, 140, 236), "b": (248, 222, 255), "c": (214, 96, 150)}),
        "true_dragon_blood": sprite(VIAL, {"o": ink, "c": (170, 130, 80), "g": (200, 220, 230), "a": (198, 36, 48), "b": (255, 190, 96)}),
        "dragon_vein_ingot": sprite(INGOT, {"o": ink, "a": (224, 168, 72), "b": (150, 246, 226), "c": (158, 106, 40)}),
        "pure_breath_manual": sprite(BOOK, {"o": ink, "a": (226, 238, 250), "b": (150, 170, 196), "c": (92, 160, 214)}),
        "heart_scripture": sprite(BOOK, {"o": ink, "a": (86, 56, 124), "b": (220, 210, 190), "c": (236, 124, 168)}),
        "emotion_pearl": sprite(PEARL, {"o": ink, "a": (214, 200, 240), "b": (255, 255, 255), "c": (232, 112, 160)}),
    }


def race_skin(skin, flesh, robe, trim, hair):
    """The common skin with another people's flesh."""
    img = skin(robe, trim, hair)
    px = img.load()
    for x in range(64):
        for y in range(64):
            r, g, b, a = px[x, y]
            shift = r - 222
            if a and abs(shift) <= 12 and abs(g - 170 - shift) <= 3 and abs(b - 135 - shift) <= 3:
                px[x, y] = tuple(max(0, min(255, c + shift)) for c in flesh) + (a,)
    return img


def block_faces():
    """The stele's carved face, the beacon's lamp and the amber seam."""
    from gen_bright_cold import grain, tile
    stele = tile(grain((206, 214, 210), 901, 0.1, 0.14))
    d = ImageDraw.Draw(stele)
    d.rectangle((0, 0, 15, 15), outline=(150, 132, 76, 255))
    for y in (3, 5, 7, 9, 11):
        for x in (3, 6, 9, 12):
            d.line((x, y, x + (x + y) % 2, y), fill=(74, 88, 110, 255))
    beacon = tile(grain((196, 240, 232), 911, 0.14))
    d = ImageDraw.Draw(beacon)
    d.rectangle((0, 0, 15, 15), outline=(160, 132, 70, 255))
    d.polygon(((8, 3), (12, 8), (8, 12), (4, 8)), fill=(255, 255, 255, 255))
    amber = tile(grain((142, 100, 64), 921, 0.22, 0.3))
    d = ImageDraw.Draw(amber)
    for a in ((0, 9, 4, 7), (4, 7, 8, 10), (8, 10, 12, 6), (12, 6, 15, 9), (4, 7, 5, 2), (12, 6, 11, 1), (8, 10, 7, 15)):
        d.line(a, fill=(255, 176, 60, 255))
    for x, y in ((4, 7), (8, 10), (12, 6)):
        d.point((x, y), fill=(120, 240, 220, 255))
    return {"ascender_registry_stele": stele, "wayfinder_beacon": beacon, "amber_vein_stone": amber}


def build(A, D, put, png, lang, skin):
    from gen_passage import box
    from gen_path import add_to_tag
    from gen_trials import self_drop
    lang.update(words(0))
    h = f"{M}:"

    for name, (_, _, flesh, robe, trim, hair) in RACES.items():
        png(A / f"textures/entity/tribe_{name}.png", race_skin(skin, flesh, robe, trim, hair))
    png(A / "textures/entity/tribe_inspector.png", race_skin(skin, (222, 170, 135), (240, 240, 232), (210, 170, 60), (28, 30, 48)))
    png(A / "textures/entity/tribe_guardian.png", race_skin(skin, (226, 214, 214), (40, 32, 56), (250, 240, 210), (244, 244, 250)))

    for name, img in icons().items():
        png(A / f"textures/item/{name}.png", img)
        put(A / f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"{h}item/{name}"}})

    for name, face in block_faces().items():
        png(A / f"textures/block/{name}.png", face)
        textures = {"face": f"{h}block/{name}", "particle": f"{h}block/{name}", "foot": "minecraft:block/polished_deepslate",
                    "cap": "minecraft:block/gold_block"}
        if name == "amber_vein_stone":
            model = {"parent": "minecraft:block/cube_all", "textures": {"all": f"{h}block/{name}"}}
        elif name == "ascender_registry_stele":
            model = {"parent": "minecraft:block/block", "textures": textures, "elements": [
                box((1, 0, 4), (15, 3, 12), "foot"), box((3, 3, 6), (13, 15, 10), "face"), box((2, 15, 5), (14, 16, 11), "cap")]}
        else:
            model = {"parent": "minecraft:block/block", "textures": textures, "elements": [
                box((3, 0, 3), (13, 2, 13), "foot"), box((6, 2, 6), (10, 7, 10), "cap"),
                box((4, 7, 4), (12, 15, 12), "face", light_emission=15, shade=False), box((5, 15, 5), (11, 16, 11), "cap")]}
        put(A / f"models/block/{name}.json", model)
        put(A / f"models/item/{name}.json", {"parent": f"{h}block/{name}"})
        put(A / f"blockstates/{name}.json", {"variants": {"": {"model": f"{h}block/{name}"}}})
    put(D / "loot_table/blocks/amber_vein_stone.json", self_drop("amber_vein_stone"))
    add_to_tag(put, D, "mineable/pickaxe", h + "amber_vein_stone")
