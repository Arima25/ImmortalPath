"""The Sealed Celestial of the Bright Cold Realm: his face, his seat, his scroll, the harm his Dao does, and every word
said of him in English and Chinese. gen_assets.py calls build(); gen_zh.py takes words(1).

His name is only here: change NAME and TITLE to call him something else."""
import json
import math

from PIL import Image

M = "immortalpath"
NAME = ("Venerable Qing Xu", "清虚老祖")
TITLE = ("Venerable Qing Xu, the Sealed Celestial", "清虚老祖 · 封印仙尊")

ARTS = {"call_the_wind": ("Call The Wind", "呼风"), "magic_arsenal": ("Magic Arsenal", "魔兵库"),
        "ice_seal": ("Heaven and Earth Ice Seal", "天地冰封")}

RANKS = {
    "foundation_establishment": ("Foundation Establishment", "筑基修士"), "core_formation": ("Core Formation", "结丹修士"),
    "nascent_soul": ("Nascent Soul", "元婴修士"), "soul_formation": ("Soul Formation", "化神修士"),
    "soul_transformation": ("Soul Transformation", "婴变修士"), "ascendant": ("Ascendant", "问鼎修士"),
    "nirvana_scryer": ("Nirvana Scryer", "窥涅修士"), "nirvana_cleanser": ("Nirvana Cleanser", "净涅修士"),
    "spirit_void": ("Spirit Void", "灵虚修士"), "void_tribulant": ("Void Tribulant", "虚劫修士"),
    "half_heaven_tribulant": ("Half Heaven Tribulant", "半步天劫修士"), "heaven_tribulant": ("Heaven Tribulant", "天劫修士"),
    "governing_immortal": ("Governing Immortal", "御仙"),
}

WORDS = {
    f"entity.{M}.qing_xu": TITLE,
    f"bossbar.{M}.qing_xu": TITLE,
    f"block.{M}.celestial_core_slab": ("Celestial Core Slab", "仙尊镇座石"),
    f"item.{M}.celestial_spell_scroll": ("Incomplete Celestial Spell Scroll", "残缺仙术卷轴"),
    f"item.{M}.celestial_spell_scroll.hint": ("Use to learn a mortal-sized piece of one of his spells",
                                             "使用后可习得其一门仙术的凡躯残篇"),
    f"item.{M}.glacial_celestial_sword": ("Glacial Celestial Sword", "寒霄仙剑"),
    f"item.{M}.celestial_madness": ("Page of the Heavenly Madness", "天疯残页"),
    f"msg.{M}.scroll_too_deep": ("The strokes swim before you. Condense your qi first.", "笔画在眼前游动。先凝练灵气再来。"),
    f"msg.{M}.scroll_spent": ("You already hold all that this scroll still remembers.", "卷中残存之意，你已尽得。"),
    f"lore.{M}.celestial_madness": ("The Heavenly Madness", "天疯"),
    f"lore.{M}.celestial_madness.text": (
        "I climbed until heaven could hear me, and then it spoke.\n"
        "It has not stopped. Nine seals to keep its voice in, and I inside with it.\n"
        "If you hear your own name from an empty sky, do not answer.",
        "我一路登高，直到天听得见我，于是天开了口。\n它至今未停。九道封印锁住它的声音，也把我锁在里面。\n若空无一物的天唤你的名字，切莫应声。"),
    f"death.attack.{M}.celestial_dao": ("%1$s could not bear a fragment of the Dao", "%1$s承受不住一缕大道"),
    f"death.attack.{M}.celestial_dao.player": ("%1$s could not bear a fragment of %2$s's Dao", "%1$s承受不住%2$s的一缕大道"),
    f"gamerule.{M}:boss_griefing": ("The Sealed Celestial breaks the land he fights on", "封印仙尊破坏战斗之地"),
    f"qing.{M}.unworthy": ("Your realm cannot withstand a fragment of his Dao", "你的境界，承受不住他的一缕大道"),
    f"qing.{M}.sheltered": ("The formation takes the blow for you", "阵法替你挡下了这一击"),
    f"qing.{M}.trespass": ("Someone sits beneath the pale roof, very still. Every sense you have tells you to leave him so.",
                           "淡玉檐下有人静坐，纹丝不动。你的每一分感知都在劝你莫去惊扰。"),
    f"qing.{M}.wake": ("...You should not have come within reach of me.", "……你不该走到我够得着的地方。"),
    f"qing.{M}.wake_2": ("The first seal is already gone. Run, while I still know what mercy is.", "第一道封印已断。趁我还记得何为怜悯，快走。"),
    f"qing.{M}.phase_2": ("The ice is too small for this. Come up into the storm.", "这片冰太小了。随我到风暴里来。"),
    f"qing.{M}.phase_3": ("Nine! All nine! Can you hear it now, as I have heard it?", "九道！九道尽碎！你可听见了，我日夜所闻之声？"),
    f"qing.{M}.madness_0": ("Be silent... be silent! No, not you. It.", "住口……住口！不是你。是它。"),
    f"qing.{M}.madness_1": ("Whose blood is this? Was there someone else here?", "这是谁的血？此处……还有旁人？"),
    f"qing.{M}.madness_2": ("Strike now, child. I have hold of it, for a moment.", "出手，孩子。此刻……我还按得住它。"),
    f"qing.{M}.returned": ("The seals close over him again. The ice remembers its shape.", "封印重又合拢。寒冰忆起了旧日的形状。"),
    f"qing.{M}.defeat": ("Quiet. It is quiet. ...Thank you.", "静了。终于静了。……多谢。"),
    f"qing.{M}.enlightened": ("What he understood settles in you like snow.", "他所悟之道，如雪一般落进你心里。"),
    f"qing.{M}.wind": ("Call the Wind.", "呼风。"),
    f"qing.{M}.rain": ("Summon the Rain.", "唤雨。"),
    f"qing.{M}.arsenal": ("Magic Arsenal. Come, all of you I could not save.", "魔兵库。来吧，所有我未能救下的人。"),
    f"qing.{M}.collapse": ("Lands collapse. Mountains crumble.", "地塌，山崩。"),
    f"qing.{M}.moon": ("Dark Moon. Look up, and be drawn.", "黑月。抬头，然后被它牵去。"),
    f"qing.{M}.confinement": ("Confinement. Do not move.", "禁锢。莫动。"),
    f"qing.{M}.monoliths": ("These stones were a mountain once. So was I.", "这些石头曾是一座山。我亦如此。"),
    f"qing.{M}.clear_skies": ("Clear Skies. Hide from nothing.", "晴空。无所遁形。"),
    f"qing.{M}.nether": ("Nether Guide. The river knows your weight.", "黄泉引。此河识得你的分量。"),
    f"qing.{M}.ice_seal": ("Heaven and Earth, be sealed in ice.", "天地，冰封。"),
    f"qing.{M}.extinction": ("Heaven... Extinction.", "灭……天。"),
}

SUBTITLES = {"seals_break": "金色封印崩裂", "wind_howl": "天穹在风前倾斜", "rain_swords": "剑雨倾落",
             "arsenal_slaughter": "亡者之兵出鞘", "dark_moon_hum": "黑月低鸣", "clear_skies_snap": "长空一扫而净",
             "ice_seal_freeze": "寒霜封世", "heaven_extinction": "天穹收于一点"}


def words(i):
    data = {key: pair[i] for key, pair in WORDS.items()}
    data.update({f"rank.{M}.{key}": pair[i] for key, pair in RANKS.items()})
    for art, pair in ARTS.items():
        data[f"skill.{M}.{art}"] = data[f"key.{M}.{art}"] = pair[i]
        data[f"item.{M}.manual_{art}"] = ("Manual: ", "秘籍：")[i] + pair[i]
    if i == 1:
        data.update({f"subtitles.{M}.boss.nirvana.{key}": text for key, text in SUBTITLES.items()})
    return data


def dab(img, colour, *spots):
    for x, y in spots:
        img.putpixel((x, y), tuple(colour) + (255,))


def face(img):
    """Pale, young, and very tired. The rest of him is modelled in NirvanaBossClient."""
    for x in [*range(0, 7), *range(17, 32)]:   # the sides and the back of his head are all hair
        for y in range(8, 16):
            dab(img, (21 + (x * 5 + y) % 3 * 5, 22 + (x * 5 + y) % 3 * 5, 31 + (x * 5 + y) % 3 * 6), (x, y))
    for x in range(8, 16):
        for y in range(10, 16):
            shade = 1 - 0.04 * abs(x - 11.5) / 4 - 0.03 * (y - 10) / 6
            img.putpixel((x, y), (int(236 * shade), int(206 * shade), int(188 * shade), 255))
    dab(img, (92, 78, 84), (9, 11), (10, 11), (13, 11), (14, 11))
    dab(img, (246, 250, 255), (9, 12), (14, 12))
    dab(img, (70, 150, 215), (10, 12), (13, 12))
    dab(img, (206, 170, 152), (12, 13), (9, 13), (14, 13))
    dab(img, (208, 150, 140), (11, 14), (12, 14))
    return img


def slab():
    """Pale stone with a ring of gold sunk in it."""
    img = Image.new("RGBA", (16, 16))
    for x in range(16):
        for y in range(16):
            n = (x * 7 + y * 13 + x * y) % 5 - 2
            r = math.hypot(x - 7.5, y - 7.5)
            c = (178 + n * 3, 200 + n * 3, 214 + n * 3)
            if 5.2 < r < 6.4 or (r < 3 and (abs(x - 7.5) < 1 or abs(y - 7.5) < 1)):
                c = (226, 188 + n * 4, 104)
            if x in (0, 15) or y in (0, 15):
                c = (120, 142, 160)
            img.putpixel((x, y), c + (255,))
    return img


def scroll():
    """Half a scroll: the lower edge is torn away, and what is written on it still glows."""
    img = Image.new("RGBA", (16, 16))
    for x in range(3, 13):
        for y in range(3, 14 - (x * 5 % 4)):
            dab(img, (214 - (x + y) % 3 * 6, 226 - (x + y) % 3 * 5, 232), (x, y))
    for x in range(1, 15):
        dab(img, (62, 82, 124) if 2 < x < 13 else (226, 188, 104), (x, 1), (x, 2))
    for y in range(4, 11):
        dab(img, (88, 200, 255) if y % 3 else (200, 40, 56), (5, y), (8, y), (10, y) if y < 9 else (8, y))
    return img


def build(A, D, put, png, lang, skin):
    lang.update(words(0))
    png(A / "textures/entity/qing_xu.png", face(skin((42, 60, 92), (156, 220, 238), (21, 22, 31))))

    key = "celestial_core_slab"
    png(A / f"textures/block/{key}.png", slab())
    put(A / f"blockstates/{key}.json", {"variants": {"": {"model": f"{M}:block/{key}"}}})
    put(A / f"models/block/{key}.json", {"parent": "minecraft:block/cube_all", "textures": {"all": f"{M}:block/{key}"}})
    put(A / f"models/item/{key}.json", {"parent": f"{M}:block/{key}"})

    png(A / "textures/item/celestial_spell_scroll.png", scroll())
    page = scroll().transpose(Image.Transpose.ROTATE_180)
    page.paste((60, 10, 20, 255), (5, 6, 11, 7))
    png(A / "textures/item/celestial_madness.png", page)
    for item in ("celestial_spell_scroll", "celestial_madness"):
        put(A / f"models/item/{item}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"{M}:item/{item}"}})

    # a fragment of his Dao: the tags that pass armour and shields are listed with the severing finger's in gen_assets.py
    put(D / "damage_type/celestial_dao.json", {"message_id": f"{M}.celestial_dao", "scaling": "never", "exhaustion": 0.0})
    for tag in ("bypasses_invulnerability", "bypasses_effects", "bypasses_cooldown", "no_knockback"):
        path = D.parent / f"minecraft/tags/damage_type/{tag}.json"
        listed = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {"values": []}
        if f"{M}:celestial_dao" not in listed["values"]:
            listed["values"].append(f"{M}:celestial_dao")
        put(path, listed)
