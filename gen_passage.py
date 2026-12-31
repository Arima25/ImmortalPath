"""The crossing: the ship's materials, the void, the Realm Fork and its six shores, with their English and Chinese.
gen_assets.py calls build(); gen_zh.py takes words(1)."""
import json
import math
import random

from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageOps

M = "immortalpath"

ITEMS = {
    "iron_bamboo_timber": ("Iron-Bamboo Timber", "铁竹船材"),
    "talisman_silk_sail": ("Talisman Silk Sail", "符箓丝帆"),
    "warding_flux": ("Warding Flux", "镇纹熔剂"),
    "warded_bronze_plate": ("Warded Bronze Plate", "镇纹铜甲板"),
    "rite_residue": ("Rite Residue", "五行余烬"),
    "void_heart_core": ("Void-Heart Compass Core", "虚心罗盘核"),
    "crossing_ship": ("Replicated Nether Crossing Ship", "仿制渡界舟"),
}
BLOCKS = {
    "ship_timber": ("Ship's Timber", "舟身木"),
    "iron_bamboo_shoots": ("Iron Bamboo Shoots", "铁竹笋"),
    "shipwright_cradle": ("Shipwright's Cradle", "造舟船台"),
    "vault_door": ("Sealed Vault Door", "封天密门"),
    "void_heart_shrine": ("Covenant Shrine", "天约神龛"),
    "realm_pedestal": ("Realm Pedestal", "界门灵座"),
}
ENTITIES = {
    "crossing_ship": ("Nether Crossing Ship", "渡界舟"),
    "void_scout": ("Wriggling Starlight", "蠕动星肉"),
    "void_leech": ("Lantern Leech", "魂灯水蛭"),
    "void_manta": ("Rift Skimmer", "裂隙飞鳐"),
    "void_watcher": ("Unblinking Sentinel", "不瞑之眼"),
}
WORDS = {
    f"rank.{M}.nirvana_shatterer": ("Nirvana Shatterer", "碎涅修士"),
    f"item.{M}.crossing_ship.hint": ("Use before the open Ascension Gate. It crosses once",
                                     "在开启的登仙门前使用，只能渡界一次"),
    f"item.{M}.void_heart_core.hint": ("No hand can make another. The covenant's vault gives one for each crossing",
                                       "非人力所能仿造。每次渡界，天约密库只予一枚"),
    f"death.attack.{M}.void_crush": ("%1$s was crushed by the Void", "%1$s被虚空碾碎"),
    f"death.attack.{M}.void_crush.player": ("%1$s was crushed by the Void", "%1$s被虚空碾碎"),
}
VOID = {
    "barehanded": ("Your Nirvana Shatterer body parts the spatial storm.", "你的碎涅之躯分开了空间风暴。"),
    "drift_bare": ("There is no deck beneath you. You do not need one.", "脚下没有甲板。你也不需要。"),
    "cast_off": ("The gate closes behind the stern. The ward hums, and the ship begins to rise.",
                 "登仙门在船尾合拢。护罩低鸣，渡界舟开始上升。"),
    "resume": ("The void has waited for you.", "虚空一直在等你。"),
    "crushed": ("Without a Crossing Vessel or the body of a Nirvana Shatterer, the Void tears you apart!",
                "既无渡界之舟，又无碎涅之躯，虚空将你撕得粉碎！"),
    "wake": ("The ship's wake drags you back aboard.", "船尾灵流将你卷回甲板。"),
    "depart": ("Lights drift past, falling. They are not falling. You are rising.", "点点魂灯自身旁坠落。坠落的不是灯，是你在上升。"),
    "food": ("\u2014Food.", "——食。"),
    "lanterns": ("Pale lanterns settle against the ward, and begin to drink.", "苍白的灯笼贴上护罩，开始吮吸。"),
    "eyes": ("They have been watching since you left. Now they open.", "它们自你启程便在注视。如今，眼睛睁开了。"),
    "shadow": ("The stars ahead go out, one by one. Something is between you and them.",
               "前方的星辰一颗颗熄灭。有什么东西挡在你与星光之间。"),
    "tempered": ("You stand in the storm and do not break. [Void-Tempered]", "你立于风暴之中而不碎。【虚空淬炼】"),
    "look_down": ("Something vast stirs in the abyss below. Do not look down.", "深渊之下，有庞然之物在翻动。莫要往下看。"),
    "longing": ("You saw something impossibly nostalgic... and felt a sudden, sharp sense of loss.",
                "你看见了某种不可能的故旧之物……心头骤然一痛，若有所失。"),
    "revulsion": ("You glimpsed something revolting beyond dreams. At least... this world is real.",
                  "你瞥见了噩梦也不及的可憎之物。至少……这个世界是真实的。"),
    "dark_sea": ("It has swallowed the ship. There is a sea in here, and a sky, and the sky is cracking.",
                 "它吞下了整艘船。这里有海，有天，而天正在开裂。"),
    "spat_out": ("The night splits, and the abyss spits you out.", "夜幕裂开，深渊将你吐了出来。"),
    "run": ("The hand cannot be killed. Keep the ship ahead of it!", "那只手杀不死。让船赶在它前面！"),
    "grasp": ("The hand closes on the ship! Stand clear of the port rail, then hack at its claws!",
              "巨掌合拢，攥住了整艘船！先避开左舷，再劈砍它的利爪！"),
    "grasp_loosed": ("The claws tear free!", "利爪松脱！"),
    "barrier": ("The Dimensional Barrier! Strike it!", "界壁！击碎它！"),
    "surtr_roar": ("INSECT...! WHO DARED SLAY MY CHILD?!", "蝼蚁……！是谁胆敢杀我孩儿？！"),
    "tempered_reward": ("What the storm hammered into you settles as insight: +%s", "风暴锤入你体内的一切沉淀为感悟：+%s"),
    "ward_cracks": ("The ward cracks.", "护罩开裂。"),
    "ward_shatters": ("The ward is gone. The void leans on the deck.", "护罩已碎。虚空压上了甲板。"),
}
MSG = {
    "gate_silent": ("The gate opens on nothing. This world has no void to cross.", "门后空无一物。此世并无可渡之虚空。"),
    "ship_gate_shut": ("Only one who has left the mortal world can sail from here.", "唯有踏出凡尘之人，方能由此启航。"),
    "ship_waiting": ("A ship already waits at the gate.", "登仙门前已有渡界舟停泊。"),
    "ship_deployed": ("The ship unfolds. Use it to board, then enter the gate. Sneak and use to fold it away.",
                      "渡界舟展开。右击登船，再入登仙门。潜行右击可收回。"),
    "ship_here": ("Deploy the ship on the ground before the Ascension Gate.", "须在登仙门前的地面上展开渡界舟。"),
    "ship_boarded": ("Aboard. Touch the gate when all are ready.", "已登船。众人齐备后，触碰登仙门。"),
    "ship_needed": ("You have left the mortal world. Beyond the gate lies the Void: cross it with a ship, or be crushed.",
                    "你已踏出凡尘。门后便是虚空：无舟强渡，必被碾碎。"),
    "bamboo_dry": ("The bamboo is thirsty. It needs a bamboo aqueduct within four blocks.", "铁竹缺水。四格之内须有竹渡槽。"),
    "residue_settles": ("Five elements meet in your stillness and leave a pinch of ash.", "五行于你的静定中交汇，落下一撮余烬。"),
    "cradle_busy": ("The array is still drawing the ship together.", "阵法仍在合拢舟身。"),
    "cradle_frame": ("All is here. Stand a log at each corner, two blocks out on the diagonals.",
                     "材料已齐。在四角斜向两格处各立一根原木。"),
    "cradle_needs": ("Still needed: %s", "尚缺：%s"),
    "vault_master": ("The seal reads your hands. No great court's master has fallen to them.", "封印审视你的双手。尚无大派之主败于其下。"),
    "vault_fragment": ("The seal asks for a word you do not know. A Sect Remnant Fragment would teach it.",
                       "封印索要一句你不知的誓言。宗门残卷中或有记载。"),
    "vault_suruhtra": ("The seal still smells of fire. The gate's guard lives.", "封印犹带火气。守门者尚在。"),
    "vault_empty": ("The shrine is bare. It gives one heart for one crossing.", "神龛已空。一次渡界，只予一心。"),
    "vault_heart": ("The Void-Heart leaves the shrine. It points up, and it is afraid.", "虚心离龛而起。它指向上方，且在畏惧。"),
    "sanctum_void": ("The Void has no walls to open a door in.", "虚空无壁，开不得洞府之门。"),
    "fork_arrival": ("Silence, and stone underfoot. You stand upon the Flying Immortal Platform.", "万籁俱寂，脚踏实地。你立于飞升台上。"),
    "shore_sealed": ("The threads do not part. It asks for a Peak Mortal Base, or a ship that outran Surtr more than half whole.",
                     "丝线不为你分开。须有极品凡基，或以半数以上完整度的渡舟逃脱苏尔特之手。"),
    "shore_open": ("The way to %s stands open for %s seconds.", "通往%s之路开启%s秒。"),
    "blessing": ("Arrival Blessing: %s", "登临赐福：%s"),
    "blessing_known": ("%s remembers you. Its blessing was already given.", "%s记得你。赐福早已给过。"),
    "ember_mark": ("The ash here knows whose blood is on you. You are hunted.", "此地灰烬认得你身上是谁的血。你已被追猎。"),
}
SHORES = {
    "bright_cold": (("Bright Cold", "Orthodox \u00b7 Balanced", "Cold light on a sea of cloud. Something very large is written on the sky."),
                    ("明寒界", "正统 · 均衡", "寒光映照云海，天穹之上写着某种宏大之物。")),
    "ghost_blood": (("Ghost-Blood Rift", "Demonic \u00b7 High Risk", "The ground is warm. By day, seek cover at the first heartbeat. Carry Clear-Heart Pills."),
                    ("鬼血裂谷", "魔道 · 高危", "大地温热。白昼听到心跳便寻遮蔽，随身备好清心丹。")),
    "beast_star": (("Beast-Star Current", "Ancient Wilds \u00b7 Hard", "The trees are older than the sects. Something howls, and is answered."),
                   ("兽星洪流", "远古荒野 · 困难", "古树比宗门更老。一声长嚎，自有回应。")),
    "ashen_spire": (("Scorched Furnace", "Fire & Alchemy \u00b7 High Danger", "Ash falls upward here. The sea below is burning."),
                    ("焦炉烬塔", "火与丹道 · 极险", "灰烬在此向上飘落。下方之海正在燃烧。")),
    "mirror_sea": (("Pale Lotus Mirror Sea", "Illusion & Heart-Dao", "Your reflection arrives a moment before you do."),
                   ("白莲镜海", "幻境与心道", "倒影比你早到了一瞬。")),
    "star_grave": (("Star-Grave", "Endgame \u00b7 Extreme Danger", "Here the sky was killed. You walk on what is left."),
                   ("星陨葬地", "终境 · 绝险", "天穹死于此处。你行走在它的残骸上。")),
}


def words(i):
    data = {f"{kind}.{M}.{key}": pair[i] for kind, group in (("item", ITEMS), ("block", BLOCKS), ("entity", ENTITIES))
            for key, pair in group.items()}
    data.update({key: pair[i] for key, pair in WORDS.items()})
    data.update({f"void.{M}.{key}": pair[i] for key, pair in VOID.items()})
    data.update({f"msg.{M}.{key}": pair[i] for key, pair in MSG.items()})
    for key, pair in SHORES.items():
        for part, text in zip(("", ".badge", ".arrival"), pair[i]):
            data[f"shore.{M}.{key}{part}"] = text
    data[f"shore.{M}.sealed"] = ("Sealed", "封印")[i]
    return data


# ---- pictures ----

def grey(size, cells, seed):
    """Cloudy noise that joins up with itself on every side."""
    rnd = random.Random(seed)
    small = Image.new("L", (cells, cells))
    small.putdata([rnd.randint(0, 255) for _ in range(cells * cells)])
    wide = Image.new("L", (cells * 3, cells * 3))
    for x in range(3):
        for y in range(3):
            wide.paste(small, (x * cells, y * cells))
    return wide.resize((size * 3, size * 3), Image.BICUBIC).crop((size, size, size * 2, size * 2))


def cloud(size, cells, seed, octaves=5):
    whole = grey(size, cells, seed)
    for i in range(1, octaves):
        whole = Image.blend(whole, grey(size, cells * 2 ** i, seed + i), 0.36 * 0.72 ** i)
    return ImageOps.autocontrast(whole)


def curve(img, points):
    """Remaps grey levels along straight lines between (in, out) points."""
    table = []
    for v in range(256):
        for (a, low), (b, high) in zip(points, points[1:]):
            if a <= v <= b:
                table.append(int(low + (high - low) * (v - a) / max(1, b - a)))
                break
    return img.point(table)


def tint(mask, color):
    return Image.merge("RGB", [mask.point(lambda v, c=c: v * c // 255) for c in color])


def nebula():
    size = 512
    sky = Image.new("RGB", (size, size), (7, 4, 17))
    body = cloud(size, 3, 901)
    sky = ImageChops.add(sky, tint(curve(body, [(0, 0), (110, 0), (200, 150), (255, 255)]), (74, 34, 128)))
    sky = ImageChops.add(sky, tint(curve(cloud(size, 4, 921), [(0, 0), (140, 0), (255, 230)]), (22, 40, 118)))
    sky = ImageChops.add(sky, tint(curve(cloud(size, 5, 941), [(0, 0), (175, 0), (255, 220)]), (150, 46, 120)))
    # branching veins of light where two clouds are of one mind
    for seed, color in ((961, (150, 106, 236)), (981, (96, 120, 220))):
        ridge = curve(cloud(size, 4, seed), [(0, 0), (119, 0), (128, 255), (137, 0), (255, 0)])
        ridge = ImageChops.multiply(ridge, curve(body, [(0, 0), (90, 30), (190, 255), (255, 255)]))
        sky = ImageChops.add(sky, tint(ridge.filter(ImageFilter.GaussianBlur(3)), color))
        sky = ImageChops.add(sky, tint(ridge, tuple((c + 255) // 2 for c in color)))
    # black lanes
    lane = curve(cloud(size, 3, 1001), [(0, 60), (90, 255), (255, 255)])
    sky = ImageChops.multiply(sky, Image.merge("RGB", [lane] * 3))
    rnd = random.Random(5)
    for _ in range(620):
        x, y, light = rnd.randrange(size), rnd.randrange(size), rnd.randint(70, 255)
        color = rnd.choice(((1, 1, 1), (0.8, 0.86, 1), (1, 0.86, 0.7), (0.82, 0.7, 1)))
        # most are drawn out downward, as if the whole sky were falling
        long = rnd.choice((1, 1, 2, 4, 9)) if light > 150 else 1
        for i in range(long):
            fade = 1 - i / long
            sky.putpixel((x, (y - i) % size), tuple(max(old, int(light * c * fade)) for old, c in zip(sky.getpixel((x, (y - i) % size)), color)))
    return sky.convert("RGBA")


def vortex():
    size = 384
    img = Image.new("RGBA", (size, size))
    swirl = cloud(size, 6, 1101).load()
    px = img.load()
    for x in range(size):
        for y in range(size):
            dx, dy = (x + 0.5) / size * 2 - 1, (y + 0.5) / size * 2 - 1
            r = math.hypot(dx, dy)
            if r >= 1:
                continue
            a = math.atan2(dy, dx) + 3.4 * math.log(r + 0.04)
            arm = 0.5 + 0.5 * math.sin(a * 4)
            grain = swirl[int((a / math.tau * 2 % 1) * (size - 1)), int(r * (size - 1))] / 255
            glow = (0.35 + 0.65 * arm) * (0.35 + 0.9 * grain)
            hole = max(0, min(1, (r - 0.14) * 5))
            rim = math.exp(-((r - 0.24) * 14) ** 2)
            glow = glow * hole * (1 - r) ** 0.8
            edge = min(1, (1 - r) * 2.6)
            alpha = edge * (1 - hole * 0.45 + 0.45 * hole * min(1, glow * 1.6))
            px[x, y] = (min(255, int(18 + 120 * glow + 190 * rim * grain)), min(255, int(6 + 58 * glow + 130 * rim * grain)),
                        min(255, int(30 + 200 * glow + 235 * rim * grain)), int(255 * max(0, min(1, alpha))))
    # the middle is simply gone
    ImageDraw.Draw(img).ellipse([size * 0.44, size * 0.44, size * 0.56, size * 0.56], fill=(2, 0, 5, 255))
    return img


def bubble(kind):
    """A world the size of a lantern, seen through its own skin."""
    big = 256
    rnd = random.Random(77 + kind)
    skies = [((26, 34, 74), (212, 150, 90)), ((60, 8, 10), (255, 120, 40)), ((40, 90, 130), (190, 230, 190)), ((12, 14, 30), (120, 150, 190))]
    top, low = skies[kind]
    img = Image.new("RGB", (big, big))
    d = ImageDraw.Draw(img)
    for y in range(big):
        t = min(1, y / 165)
        d.line((0, y, big, y), fill=tuple(int(a + (b - a) * t) for a, b in zip(top, low)))
    if kind == 0:
        d.ellipse((150, 40, 178, 68), fill=(250, 236, 200))
        for layer, shade in ((0, (74, 60, 84)), (1, (44, 34, 56)), (2, (20, 14, 30))):
            x = 0
            while x < big:
                w, h = rnd.randint(12, 26), rnd.randint(20, 66 - layer * 10)
                base = 168 + layer * 18
                d.rectangle((x, base - h, x + w, big), fill=shade)
                d.polygon([(x - 6, base - h), (x + w // 2, base - h - 12), (x + w + 6, base - h)], fill=shade)
                for _ in range(3):
                    wx, wy = x + rnd.randint(2, w - 2), base - rnd.randint(2, h)
                    d.rectangle((wx, wy, wx + 2, wy + 3), fill=(255, 206, 110))
                x += w + rnd.randint(2, 9)
    elif kind == 1:
        for layer, shade in ((0, (110, 22, 12)), (1, (62, 10, 8)), (2, (22, 4, 6))):
            base = 150 + layer * 26
            d.polygon([(0, big)] + [(x, base - rnd.randint(0, 52)) for x in range(0, big + 16, 16)] + [(big, big)], fill=shade)
        for _ in range(60):
            x, y = rnd.randrange(big), rnd.randrange(20, 210)
            d.ellipse((x, y, x + 2, y + 4), fill=(255, rnd.randint(120, 220), 60))
        d.line([(60, big), (90, 214), (128, 206), (150, 180)], fill=(255, 170, 50), width=5)
    elif kind == 2:
        for layer, shade in ((0, (92, 150, 130)), (1, (56, 116, 78)), (2, (30, 74, 46))):
            base = 150 + layer * 24
            d.polygon([(0, big)] + [(x, base - 26 * math.sin(x / 34 + layer * 2) - 14 * math.sin(x / 13)) for x in range(0, big + 8, 8)]
                      + [(big, big)], fill=shade)
        d.line([(120, 120), (122, 160), (112, 182)], fill=(230, 246, 255), width=5)
        for x in range(8, big, 22):
            y = 206 + rnd.randint(-8, 8)
            d.ellipse((x - 9, y - 22, x + 9, y), fill=(226, 140, 170) if rnd.random() < 0.3 else (40, 96, 58))
    else:
        d.ellipse((94, 40, 162, 108), fill=(222, 232, 240))
        d.ellipse((108, 36, 172, 100), fill=(30, 36, 60))
        for y in range(160, big, 5):
            d.line((0, y, big, y), fill=(46 + rnd.randint(0, 40), 64 + rnd.randint(0, 40), 96), width=2)
        for x in (70, 104, 150, 186):
            d.rectangle((x, 168 - rnd.randint(10, 60), x + 9, 190), fill=(14, 16, 26))
    out = Image.new("RGBA", (big, big))
    src, px = img.load(), out.load()
    for x in range(big):
        for y in range(big):
            dx, dy = (x + 0.5) / big * 2 - 1, (y + 0.5) / big * 2 - 1
            r = math.hypot(dx, dy)
            if r >= 1:
                continue
            # the picture bends round the ball, and the skin glows at its edge
            bend = 0.72 + 0.28 * r * r
            c = src[int((dx * bend * 0.5 + 0.5) * (big - 1)), int((dy * bend * 0.5 + 0.5) * (big - 1))]
            rim = max(0, (r - 0.74) / 0.26) ** 2
            shine = max(0, 1 - math.hypot(dx + 0.42, dy + 0.48) * 4.2)
            fade = min(1, (1 - r) * 26)
            glow = (150, 170, 255)
            px[x, y] = tuple(min(255, int(v * (1 - rim * 0.7) * 0.92 + g * rim + 230 * shine)) for v, g in zip(c, glow)) + (int(fade * (205 + 50 * rim)),)
    return out.resize((128, 128), Image.LANCZOS)


def grains():
    """The sheet every sculpted shape is cut from: eight greys, 32 pixels each."""
    sheet = Image.new("L", (128, 64), 220)
    rnd = random.Random(3)

    def tile(n, draw):
        img = Image.new("L", (32, 32), 210)
        draw(img, ImageDraw.Draw(img))
        sheet.paste(img, (n % 4 * 32, n // 4 * 32))

    def speckle(img, amount):
        for x in range(32):
            for y in range(32):
                img.putpixel((x, y), max(0, min(255, img.getpixel((x, y)) + rnd.randint(-amount, amount))))

    def wood(img, d):
        for y in range(32):
            d.line((0, y, 31, y), fill=200 + rnd.randint(-22, 20))
        for y in (7, 15, 23, 31):
            d.line((0, y, 31, y), fill=96)
            d.line((0, y - 7, 31, y - 7), fill=236)
        for x, y in ((9, 0), (25, 8), (4, 16), (19, 24)):
            d.line((x, y, x, y + 6), fill=110)
            for nail in (x - 2, x + 2):
                img.putpixel((nail % 32, y + 3), 70)
        speckle(img, 9)

    def iron(img, d):
        speckle(img, 14)
        d.rectangle((0, 0, 31, 31), outline=140)
        for x, y in ((4, 4), (27, 4), (4, 27), (27, 27), (15, 4), (15, 27)):
            d.ellipse((x - 1, y - 1, x + 1, y + 1), fill=250)
            img.putpixel((x + 1, y + 2), 90)
        for _ in range(7):
            x, y = rnd.randrange(4, 26), rnd.randrange(6, 26)
            d.line((x, y, x + rnd.randint(-4, 5), y + rnd.randint(-2, 3)), fill=150)

    def bronze(img, d):
        speckle(img, 8)
        d.rectangle((1, 1, 30, 30), outline=250)
        d.rectangle((2, 2, 29, 29), outline=130)
        # a square spiral, as on old vessels
        for a, b in ((5, 26), (9, 22), (13, 18)):
            d.line([(a, b), (a, a), (b, a), (b, b), (a + 4, b)], fill=128)

    def silk(img, d):
        for x in range(32):
            for y in range(32):
                img.putpixel((x, y), 226 + (x + y) % 2 * 10 - (x % 8 == 0) * 22 - (y % 16 == 0) * 60)
        speckle(img, 5)

    def rock(img, d):
        img.paste(curve(cloud(32, 3, 41, 3), [(0, 130), (255, 236)]))
        for _ in range(5):
            x, y = rnd.randrange(32), rnd.randrange(32)
            for _ in range(9):
                nx, ny = x + rnd.randint(-4, 4), y + rnd.randint(1, 4)
                d.line((x, y, nx, ny), fill=92)
                x, y = nx, ny

    def flesh(img, d):
        img.paste(curve(cloud(32, 4, 61, 3), [(0, 140), (255, 240)]))
        for _ in range(12):
            x, y, r = rnd.randrange(32), rnd.randrange(32), rnd.choice((1, 1, 2))
            d.ellipse((x - r, y - r, x + r, y + r), fill=255, outline=120)

    def roof(img, d):
        for row in range(4):
            for col in range(-1, 5):
                x, y = col * 8 + row % 2 * 4, row * 8
                d.rectangle((x, y, x + 7, y + 7), fill=196 + rnd.randint(-16, 16))
                d.arc((x, y - 1, x + 7, y + 7), 0, 180, fill=100)
                d.line((x, y, x, y + 4), fill=246)

    for n, draw in enumerate((wood, iron, bronze, silk, rock, flesh, roof, lambda img, d: speckle(img, 4))):
        tile(n, draw)
    return Image.merge("RGBA", [sheet] * 3 + [Image.new("L", sheet.size, 255)])


def icon(draw, size=16, over=8):
    """Drawn large and brought down, then given back its hard edge."""
    big = Image.new("RGBA", (size * over, size * over))
    draw(ImageDraw.Draw(big), over)
    img = big.resize((size, size), Image.BOX)
    img.putdata([(r, g, b, 255 if a > 110 else 0) for r, g, b, a in img.getdata()])
    return img


def timber_icon(d, s):
    for i, shade in enumerate(((62, 86, 58), (84, 112, 72), (104, 134, 84), (70, 96, 62))):
        o = i * 2.3
        d.line((2 * s + o * s, 14 * s, 7 * s + o * s, 2 * s), fill=shade, width=int(2.3 * s))
        for k in (0.25, 0.55, 0.82):
            x, y = 2 + o + 5 * k, 14 - 12 * k
            d.line(((x - 1) * s, y * s, (x + 1.1) * s, (y + 0.4) * s), fill=(34, 48, 36), width=s // 2)
    for y in (5, 11):
        d.line((3 * s, y * s, 15 * s, y * s), fill=(170, 140, 84), width=int(1.2 * s))


def sail_icon(d, s):
    d.polygon([(3 * s, 2 * s), (13 * s, 1 * s), (14 * s, 13 * s), (2 * s, 14 * s)], fill=(206, 190, 140), outline=(96, 72, 40))
    for y in (4.5, 7.5, 10.5):
        d.line((2.4 * s, y * s, 13.7 * s, (y - 0.6) * s), fill=(110, 78, 44), width=int(0.8 * s))
    for x, y in ((5, 5.6), (9, 5.2), (7, 8.6), (11, 8.2), (5, 11.6), (9, 11.4)):
        d.rectangle((x * s, y * s, (x + 1.2) * s, (y + 1.5) * s), fill=(196, 60, 40))
    d.line((13.4 * s, 0, 14.6 * s, 15.5 * s), fill=(80, 54, 34), width=s)


def plate_icon(d, s):
    d.polygon([(2 * s, 4 * s), (12 * s, 1.5 * s), (14.5 * s, 11 * s), (4.5 * s, 14.5 * s)], fill=(120, 88, 46), outline=(58, 40, 24))
    d.polygon([(3.6 * s, 5 * s), (11.3 * s, 3 * s), (13 * s, 10.2 * s), (5.4 * s, 12.8 * s)], fill=(158, 118, 60))
    for a in range(5):
        x, y = 8.3 + 2.7 * math.cos(a * math.tau / 5 - 1.5), 7.8 + 2.7 * math.sin(a * math.tau / 5 - 1.5)
        color = ((255, 120, 60), (240, 214, 90), (230, 240, 250), (90, 190, 250), (110, 230, 130))[a]
        d.ellipse(((x - 0.8) * s, (y - 0.8) * s, (x + 0.8) * s, (y + 0.8) * s), fill=color)
    d.ellipse((7.4 * s, 6.9 * s, 9.2 * s, 8.7 * s), fill=(120, 240, 230))


def dust_icon(pile, specks):
    def draw(d, s):
        d.polygon([(1.5 * s, 13.5 * s), (5 * s, 9 * s), (8 * s, 7 * s), (11 * s, 9 * s), (14.5 * s, 13.5 * s), (8 * s, 15 * s)], fill=pile)
        d.polygon([(4 * s, 12 * s), (8 * s, 8.4 * s), (10 * s, 10 * s), (8 * s, 12 * s)], fill=tuple(min(255, c + 34) for c in pile))
        for i, color in enumerate(specks):
            x, y = 4 + i * 2, 11.4 - (i % 3) * 1.6
            d.rectangle((x * s, y * s, (x + 1) * s, (y + 1) * s), fill=color)
            d.rectangle(((x + 0.6) * s, (y - 5.4 + i % 2) * s, (x + 1.6) * s, (y - 4.4 + i % 2) * s), fill=color)
    return draw


FIVE = ((255, 120, 60), (240, 214, 90), (230, 240, 250), (90, 190, 250), (110, 230, 130))


def core_icon(d, s):
    d.ellipse((1 * s, 1 * s, 15 * s, 15 * s), fill=(74, 50, 28))
    d.ellipse((1.7 * s, 1.7 * s, 14.3 * s, 14.3 * s), fill=(196, 152, 74))
    d.ellipse((3.2 * s, 3.2 * s, 12.8 * s, 12.8 * s), fill=(18, 14, 38))
    for a in range(8):
        x, y = math.cos(a * math.tau / 8), math.sin(a * math.tau / 8)
        d.line(((8 + 5 * x) * s, (8 + 5 * y) * s, (8 + 6.4 * x) * s, (8 + 6.4 * y) * s), fill=(90, 62, 34), width=int(0.7 * s))
    d.arc((4.2 * s, 6 * s, 11.8 * s, 10 * s), 0, 360, fill=(224, 184, 98), width=int(0.6 * s))
    d.polygon([(8 * s, 3.8 * s), (10 * s, 8 * s), (8 * s, 12.2 * s), (6 * s, 8 * s)], fill=(140, 132, 255))
    d.polygon([(8 * s, 5 * s), (8.9 * s, 8 * s), (8 * s, 9 * s), (7.1 * s, 8 * s)], fill=(236, 234, 255))
    d.line((11.4 * s, 2 * s, 9.8 * s, 5 * s, 12 * s, 6.4 * s), fill=(36, 22, 18), width=int(0.6 * s))


def ship_icon(d, s):
    d.polygon([(1 * s, 18 * s), (5 * s, 20 * s), (24 * s, 20 * s), (30 * s, 14 * s), (28 * s, 24 * s), (23 * s, 28 * s), (8 * s, 28 * s)],
              fill=(82, 54, 36), outline=(36, 22, 16))
    d.line((3 * s, 22 * s, 28 * s, 22 * s), fill=(140, 98, 56), width=s)
    d.line((5 * s, 25 * s, 26 * s, 25 * s), fill=(56, 36, 26), width=s)
    d.polygon([(1 * s, 18 * s), (5 * s, 19 * s), (8 * s, 27 * s)], fill=(168, 124, 60))
    d.rectangle((22 * s, 13 * s, 28 * s, 20 * s), fill=(104, 66, 42))
    d.polygon([(20 * s, 13 * s), (25 * s, 9 * s), (30 * s, 13 * s)], fill=(52, 62, 78))
    d.rectangle((24 * s, 15 * s, 26 * s, 17 * s), fill=(255, 206, 110))
    d.line((13 * s, 3 * s, 13 * s, 20 * s), fill=(70, 46, 30), width=s)
    d.polygon([(6 * s, 6 * s), (18 * s, 4 * s), (19.5 * s, 17 * s), (5 * s, 18 * s)], fill=(214, 194, 138), outline=(110, 78, 44))
    for y in (8.5, 11.5, 14.5):
        d.line((5.6 * s, y * s, 18.8 * s, (y - 0.8) * s), fill=(122, 84, 46), width=int(0.7 * s))
    for x, y in ((9, 9), (14, 8.5), (11, 12), (16, 11.6), (8, 15), (13, 14.8)):
        d.rectangle((x * s, y * s, (x + 1) * s, (y + 1.6) * s), fill=(206, 70, 40))
    d.ellipse((11.6 * s, 0.6 * s, 14.4 * s, 3.6 * s), fill=(120, 250, 236))
    d.arc((0, 5 * s, 32 * s, 31 * s), 20, 160, fill=(80, 224, 214), width=s)


def shoot(stage):
    img = Image.new("RGBA", (16, 16))
    d = ImageDraw.Draw(img)
    tall = (5, 9, 13, 16)[stage]
    for x, lean, short in ((4, 0, 3), (8, 1, 0), (11, 0, 2)):
        height = max(3, tall - short)
        for i in range(height):
            y = 15 - i
            ring = i % 4 == 3
            hard = stage == 3
            body = (104, 122, 104) if hard else (98, 146, 76)
            dark = (54, 68, 62) if hard else (52, 88, 46)
            d.line((x, y, x + 1, y), fill=(178, 196, 186, 255) if ring and hard else dark if ring else body)
            img.putpixel((x + 1, y), (dark if not ring else body) + (255,))
        top = 15 - height + 1
        if stage < 3 or short:
            img.putpixel((x, max(0, top - 1)), (150, 190, 110, 255))
        if stage > 0:
            for k in range(1, stage + 2):
                y = max(1, 15 - int(height * k / (stage + 2)))
                side = 1 if k % 2 else -1
                for j in range(1, 4):
                    px = x + side * (j + (side > 0))
                    if 0 <= px < 16:
                        img.putpixel((px, max(0, y - j // 2)), (88, 150, 82, 255) if j < 3 else (130, 190, 110, 255))
    return img


# ---- models ----

def box(a, b, faces, **more):
    """One element; faces is a texture name for all sides or a dict of side to name."""
    if isinstance(faces, str):
        faces = {side: faces for side in ("north", "south", "east", "west", "up", "down")}
    return {"from": list(a), "to": list(b), "faces": {side: {"texture": "#" + name} for side, name in faces.items()}, **more}


def biome(put, D, name, sky, fog, grass, foliage, water, beasts, particle=None, chance=0.0):
    effects = {"sky_color": sky, "fog_color": fog, "water_color": water, "water_fog_color": 0x0A0A18,
               "grass_color": grass, "foliage_color": foliage,
               "mood_sound": {"sound": "minecraft:ambient.cave", "tick_delay": 3000, "block_search_extent": 8, "offset": 2.0}}
    if particle:
        effects["particle"] = {"options": {"type": f"minecraft:{particle}"}, "probability": chance}
    put(D / f"worldgen/biome/{name}.json", {
        "has_precipitation": False, "temperature": 0.6, "downfall": 0.0, "effects": effects,
        "spawners": {"monster": [{"type": f"{M}:{m}", "weight": w, "minCount": low, "maxCount": high}
                                 for m, w, low, high in beasts]},
        "spawn_costs": {}, "carvers": {}, "features": []})


def dimension(put, D, name, land, time, ambient, effects, skylight=True):
    put(D / f"dimension_type/{name}.json", {
        "ultrawarm": False, "natural": False, "coordinate_scale": 1.0, "has_skylight": skylight, "has_ceiling": False,
        "ambient_light": ambient, **({"fixed_time": time} if time is not None else {}), "monster_spawn_light_level": 15,
        "monster_spawn_block_light_limit": 15, "piglin_safe": True, "bed_works": True, "respawn_anchor_works": False,
        "has_raids": False, "logical_height": 256, "min_y": 0, "height": 256,
        "infiniburn": "#minecraft:infiniburn_overworld", "effects": effects})
    put(D / f"dimension/{name}.json", {"type": f"{M}:{name}", "generator": {
        "type": f"{M}:immortal_shore", "land": land,
        "biome_source": {"type": "minecraft:fixed", "biome": f"{M}:{name}"}}})


def build(A, D, put, png, recipe, lang, rock):
    from gen_path import add_to_tag
    from gen_trials import self_drop
    lang.update(words(0))
    h = f"{M}:"

    # pictures
    sky = A / "textures/environment/passage"
    png(sky / "nebula.png", nebula())
    png(sky / "vortex.png", vortex())
    for i in range(4):
        png(sky / f"bubble_{i}.png", bubble(i))
    png(A / "textures/entity/passage.png", grains())
    for name, draw, size in (("iron_bamboo_timber", timber_icon, 16), ("talisman_silk_sail", sail_icon, 16),
                             ("warded_bronze_plate", plate_icon, 16), ("rite_residue", dust_icon((112, 104, 122), FIVE), 16),
                             ("warding_flux", dust_icon((150, 112, 58), ((120, 250, 236),) * 5), 16),
                             ("void_heart_core", core_icon, 32), ("crossing_ship", ship_icon, 32)):
        png(A / f"textures/item/{name}.png", icon(draw, size, 16 if size == 16 else 8)
            if name != "void_heart_core" else icon(lambda d, s: core_icon(d, s * 2), 32, 8))
        put(A / f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"{h}item/{name}"}})

    # the deck is drawn with the ship; only its splinters need a picture
    put(A / "models/block/ship_timber.json", {"textures": {"particle": "minecraft:block/dark_oak_planks"}})
    put(A / "blockstates/ship_timber.json", {"variants": {"": {"model": f"{h}block/ship_timber"}}})

    # iron bamboo
    for age in range(4):
        png(A / f"textures/block/iron_bamboo_shoots_{age}.png", shoot(age))
        put(A / f"models/block/iron_bamboo_shoots_{age}.json", {
            "parent": "minecraft:block/cross", "render_type": "minecraft:cutout",
            "textures": {"cross": f"{h}block/iron_bamboo_shoots_{age}"}})
    put(A / "blockstates/iron_bamboo_shoots.json", {"variants": {
        f"age={age}": {"model": f"{h}block/iron_bamboo_shoots_{age}"} for age in range(4)}})
    put(A / "models/item/iron_bamboo_shoots.json", {
        "parent": "minecraft:item/generated", "textures": {"layer0": f"{h}block/iron_bamboo_shoots_1"}})

    # the cradle: a keel block between two ribbed cheeks, an array cut into the slab beneath
    slab = Image.new("RGBA", (16, 16), (58, 40, 30, 255))
    d = ImageDraw.Draw(slab)
    for y in range(0, 16, 4):
        d.line((0, y, 15, y), fill=(38, 26, 20, 255))
    d.ellipse((2, 2, 13, 13), outline=(110, 236, 222, 255))
    d.rectangle((5, 5, 10, 10), outline=(232, 190, 92, 255))
    d.point([(7, 0), (8, 15), (0, 8), (15, 7)], fill=(110, 236, 222, 255))
    png(A / "textures/block/shipwright_cradle_top.png", slab)
    put(A / "models/block/shipwright_cradle.json", {
        "parent": "minecraft:block/block",
        "textures": {"particle": "minecraft:block/dark_oak_planks", "top": f"{h}block/shipwright_cradle_top",
                     "wood": "minecraft:block/dark_oak_planks", "log": "minecraft:block/stripped_dark_oak_log",
                     "metal": "minecraft:block/exposed_copper"},
        "elements": [
            box((0, 0, 0), (16, 4, 16), {"up": "top", "down": "wood", "north": "wood", "south": "wood", "east": "wood", "west": "wood"}),
            box((6, 4, 1), (10, 7, 15), "log"),
            *[box((x, 4, z), (x + 2, 12, z + 2), "log") for x in (1, 13) for z in (1, 7, 13)],
            *[box((x, 4, z), (x + 3, 8, z + 1), "log") for x in (3, 10) for z in (2, 7.5, 13)],
            *[box((x, 9, 0.5), (x + 1, 10.5, 15.5), "metal") for x in (0.5, 14.5)]]})
    put(A / "blockstates/shipwright_cradle.json", {"variants": {"": {"model": f"{h}block/shipwright_cradle"}}})
    put(A / "models/item/shipwright_cradle.json", {"parent": f"{h}block/shipwright_cradle"})

    # the vault: a door like a shut eye, and a shrine that holds one thing
    rock("vault_door", (26, 24, 36), 1201,
         [(0, 0, 16, 1), (0, 15, 16, 1), (0, 0, 1, 16), (15, 0, 1, 16), (3, 7, 10, 2), (5, 5, 6, 1), (5, 10, 6, 1), (7, 6, 2, 4)],
         (112, 104, 190), 5)
    gem = Image.new("RGBA", (16, 16))
    d = ImageDraw.Draw(gem)
    d.rectangle((0, 0, 15, 15), fill=(112, 104, 236, 255))
    d.polygon([(0, 0), (15, 0), (0, 15)], fill=(168, 162, 255, 255))
    d.line((3, 13, 7, 6, 12, 3), fill=(240, 238, 255, 255))
    png(A / "textures/block/void_heart.png", gem)
    glow = {"light_emission": 15, "shade": False}
    put(A / "models/block/void_heart_shrine.json", {
        "parent": "minecraft:block/block",
        "textures": {"particle": f"{h}block/void_heart", "stone": f"{h}block/vault_door", "brass": "minecraft:block/gold_block",
                     "heart": f"{h}block/void_heart"},
        "elements": [
            box((2, 0, 2), (14, 2, 14), "stone"), box((5, 2, 5), (11, 4, 11), "stone"), box((4, 4, 4), (12, 5, 12), "brass"),
            box((6.5, 6.5, 6.5), (9.5, 12.5, 9.5), "heart", **glow,
                rotation={"origin": [8, 9.5, 8], "axis": "y", "angle": 45}),
            box((7.3, 5.6, 7.3), (8.7, 13.8, 8.7), "heart", **glow),
            *[box(a, b, "brass", rotation={"origin": [8, 9.5, 8], "axis": "x", "angle": 22.5}) for a, b in (
                ((3, 5, 7.6), (3.6, 14, 8.4)), ((12.4, 5, 7.6), (13, 14, 8.4)),
                ((3, 5, 7.6), (13, 5.6, 8.4)), ((3, 13.4, 7.6), (13, 14, 8.4)))]]})
    put(A / "blockstates/void_heart_shrine.json", {"variants": {"": {"model": f"{h}block/void_heart_shrine"}}})
    put(A / "models/item/void_heart_shrine.json", {"parent": f"{h}block/void_heart_shrine"})

    # one pedestal for each shore, in its own stone and light
    looks = (("smooth_quartz", "quartz_block_bottom", (150, 240, 255)), ("obsidian", "obsidian", (226, 40, 60)),
             ("cut_sandstone", "cut_sandstone", (255, 190, 80)), ("polished_basalt_side", "polished_basalt_side", (255, 122, 40)),
             ("smooth_quartz", "quartz_block_bottom", (255, 180, 220)), ("crying_obsidian", "crying_obsidian", (190, 150, 255)))
    for i, (_, stone, light) in enumerate(looks):
        face = Image.new("RGBA", (16, 16), tuple(c // 5 for c in light) + (255,))
        d = ImageDraw.Draw(face)
        d.ellipse((1, 1, 14, 14), outline=light + (255,))
        rnd = random.Random(40 + i)
        for x in (5, 7):   # a mark with two like halves, a different one for every shore
            for y in range(4, 12):
                if rnd.random() < 0.6:
                    d.point([(x, y), (15 - x, y)], fill=tuple((c + 255) // 2 for c in light) + (255,))
        d.line((7, 3, 7, 12), fill=light + (255,))
        d.line((8, 3, 8, 12), fill=light + (255,))
        png(A / f"textures/block/realm_pedestal_{i}.png", face)
        put(A / f"models/block/realm_pedestal_{i}.json", {
            "parent": "minecraft:block/block",
            "textures": {"particle": f"minecraft:block/{stone}", "stone": f"minecraft:block/{stone}", "rune": f"{h}block/realm_pedestal_{i}"},
            "elements": [
                box((1, 0, 1), (15, 3, 15), "stone"), box((4, 3, 4), (12, 11, 12), "stone"),
                box((2, 11, 2), (14, 14, 14), "stone"),
                box((3, 14, 3), (13, 14.6, 13), {"up": "rune", "north": "rune", "south": "rune", "east": "rune", "west": "rune"}, **glow)]})
    put(A / "blockstates/realm_pedestal.json", {"variants": {
        f"shore={i}": {"model": f"{h}block/realm_pedestal_{i}"} for i in range(6)}})
    put(A / "models/item/realm_pedestal.json", {"parent": f"{h}block/realm_pedestal_0"})

    # recipes. The heart and the ship have none: one comes from the vault, the other from the cradle
    recipe("iron_bamboo_shoots", [h + "iron_bamboo", h + "iron_bamboo", h + "spirit_ash"], "iron_bamboo_shoots", 2)
    recipe("talisman_silk_sail", [h + "jade_mulberry"] * 4 + [h + "talisman_paper"] * 2 + [h + "spirit_ink"] * 3, "talisman_silk_sail")
    recipe("warding_flux", [h + "spirit_ash", h + "rite_residue"], "warding_flux")
    recipe("warded_bronze_plate", ["minecraft:copper_ingot", "minecraft:gold_ingot", "minecraft:iron_ingot", h + "warding_flux"],
           "warded_bronze_plate", 2)
    recipe("shipwright_cradle", [h + "formation_flag", h + "qi_ink_wire", h + "qi_ink_wire", "minecraft:copper_ingot",
                                 "minecraft:copper_ingot", "minecraft:dark_oak_log", "minecraft:dark_oak_log"], "shipwright_cradle")
    put(D / "loot_table/blocks/shipwright_cradle.json", self_drop("shipwright_cradle"))
    put(D / "loot_table/blocks/iron_bamboo_shoots.json", {"type": "minecraft:block", "pools": [
        {"rolls": 1, "entries": [{"type": "minecraft:item", "name": h + "iron_bamboo_shoots"}]},
        {"rolls": 1, "entries": [{"type": "minecraft:item", "name": h + "iron_bamboo_timber",
                                  "functions": [{"function": "minecraft:set_count", "count": 2}]}],
         "conditions": [{"condition": "minecraft:block_state_property", "block": h + "iron_bamboo_shoots",
                         "properties": {"age": "3"}}]}]})
    add_to_tag(put, D, "mineable/axe", h + "shipwright_cradle")

    # the void's own death: nothing worn, eaten, raised or held stands in its way
    put(D / "damage_type/void_crush.json", {"message_id": f"{M}.void_crush", "scaling": "never", "exhaustion": 0.0})
    for tag in ("bypasses_invulnerability", "bypasses_effects", "bypasses_cooldown", "no_knockback"):
        path = D.parent / f"minecraft/tags/damage_type/{tag}.json"
        listed = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {"values": []}
        if h + "void_crush" not in listed["values"]:
            listed["values"].append(h + "void_crush")
        put(path, listed)

    # the void, the fork and five new shores (the first shore, Bright Cold, is in gen_bright_cold.py)
    dimension(put, D, "interdimensional_void", "void", 18000, 0.55, h + "interdimensional_void", False)
    dimension(put, D, "realm_fork", "fork", 23450, 0.45, h + "realm_fork")
    dimension(put, D, "ghost_blood_rift", "ghost_blood", None, 0.12, h + "ghost_blood_rift")
    dimension(put, D, "beast_star_current", "beast_star", 12500, 0.12, "minecraft:overworld")
    dimension(put, D, "ashen_spire", "ashen_spire", 13000, 0.22, "minecraft:overworld")
    dimension(put, D, "mirror_sea", "mirror_sea", 23200, 0.3, "minecraft:overworld")
    dimension(put, D, "star_grave", "star_grave", 18000, 0.3, "minecraft:the_end")
    biome(put, D, "interdimensional_void", 0x05030C, 0x0A0616, 0x304060, 0x304060, 0x141030, [])
    biome(put, D, "realm_fork", 0x86A0F0, 0xFFE2C4, 0x9AC8A0, 0x9AC8A0, 0xBCE4F0, [])
    biome(put, D, "ghost_blood_rift", 0x100D20, 0x493147, 0x5A1C28, 0x6A1C2C, 0x8A0A18,
          [("hungry_maw_beast", 10, 2, 3), ("bizarre_ascetic", 5, 1, 1), ("marrow_centipede", 5, 2, 3),
           ("ocular_warden", 1, 1, 1)], "crimson_spore", 0.006)
    biome(put, D, "beast_star_current", 0x7A6A9A, 0xD8A868, 0x7E9A3E, 0x6E8E34, 0x3E9A8A,
          [("gale_wolf", 14, 2, 3), ("crag_ape", 10, 1, 2), ("thunder_hawk", 8, 1, 1), ("stone_tortoise", 6, 1, 1),
           ("jade_python", 3, 1, 1), ("stoneback_tyrant", 2, 1, 1)])
    biome(put, D, "ashen_spire", 0x3A1A12, 0x4A2418, 0x4A4038, 0x4A4038, 0x5A2010,
          [("cinder_boar", 16, 1, 3), ("sect_disciple", 6, 1, 2)], "white_ash", 0.03)
    biome(put, D, "mirror_sea", 0xF4C8DC, 0xF6E2EA, 0xB4D8B8, 0xF2B6D0, 0xCFE4F2,
          [("jade_python", 4, 1, 1), ("thunder_hawk", 5, 1, 1)])
    biome(put, D, "star_grave", 0x0C0618, 0x140A24, 0x4A3A6A, 0x4A3A6A, 0x2A1450,
          [("thunderbird", 6, 1, 1), ("stoneback_tyrant", 6, 1, 1), ("corpse_puppet", 8, 1, 2)], "reverse_portal", 0.004)
