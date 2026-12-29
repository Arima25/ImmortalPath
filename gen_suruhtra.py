"""Suruhtra's hide, the magma core, the gate stele, their recipes and every line he says. Run by gen_assets.py."""
import random
from PIL import Image


def atlas():
    """Four 32x32 skins: magma-red hide, obsidian crust, ashen bone, and the white of molten rock."""
    img = Image.new("RGBA", (64, 64))
    for tile, (base, speck, amp) in enumerate((((158, 36, 24), (86, 18, 18), 16), ((38, 30, 36), (80, 64, 80), 9),
                                               ((186, 172, 156), (112, 98, 90), 12), ((255, 252, 244), (255, 232, 196), 6))):
        rnd = random.Random(176 + tile)
        ox, oy = tile % 2 * 32, tile // 2 * 32
        for x in range(32):
            for y in range(32):
                n = rnd.randint(-amp, amp)
                img.putpixel((ox + x, oy + y), tuple(max(0, min(255, c + n)) for c in base) + (255,))
        # veins and chips, so that a flat facet still reads as rock
        for _ in range(22):
            x, y = rnd.randrange(32), rnd.randrange(32)
            for _ in range(rnd.randint(3, 9)):
                img.putpixel((ox + x, oy + y), speck + (255,))
                x, y = (x + rnd.choice((-1, 0, 1))) % 32, (y + rnd.choice((0, 1))) % 32
    return img


def core():
    img = Image.new("RGBA", (16, 16))
    for x in range(16):
        for y in range(16):
            d = abs(x - 7.5) + abs(y - 7.5) * 0.85
            if d > 7:
                continue
            crack = (x * 3 + y * 5) % 11 < 3 or abs(x - y) < 1
            color = (255, 244, 200) if d < 2 else (255, 140, 30) if d < 3.6 or crack else (40, 24, 28) if d > 5.6 else (150, 34, 24)
            img.putpixel((x, y), color + (255,))
    return img


def stele():
    img = Image.new("RGBA", (16, 16))
    for x in range(3, 13):
        for y in range(1, 16):
            if y < 4 and abs(x - 7.5) > y + 1.5:
                continue
            edge = x in (3, 12) or y == 15
            img.putpixel((x, y), ((28, 20, 26) if edge else (58, 44, 52)) + (255,))
    for x, y, w, h in ((7, 3, 2, 10), (5, 5, 6, 1), (5, 8, 6, 1), (6, 11, 4, 1)):
        for i in range(x, x + w):
            for j in range(y, y + h):
                img.putpixel((i, j), (255, 170, 50, 255))
    return img


def build(A, ID, put, png, recipe, lang):
    png(A / "textures/entity/suruhtra.png", atlas())
    for name, img in (("magma_core", core()), ("ascension_stele", stele())):
        png(A / f"textures/item/{name}.png", img)
        put(A / f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"{ID}:item/{name}"}})

    recipe("molten_greatsword", [f"{ID}:magma_core"] * 3 + ["minecraft:netherite_ingot", "minecraft:blaze_rod",
                                                            "minecraft:blaze_rod"], "molten_greatsword")
    recipe("cinderheart_spear", [f"{ID}:magma_core"] * 2 + ["minecraft:netherite_ingot", "minecraft:blaze_rod",
                                                            "minecraft:stick"], "cinderheart_spear")

    lang.update({
        "entity.immortalpath.suruhtra": "Suruhtra",
        "bossbar.immortalpath.suruhtra_1": "Suruhtra — 176th Child of Surtr",
        "bossbar.immortalpath.suruhtra_2": "Suruhtra — Flame of Ragnarök",
        "item.immortalpath.magma_core": "Magma Core",
        "item.immortalpath.ascension_stele": "Ascension Gate Stele",
        "item.immortalpath.ascension_stele.hint": "Carry it to the gate: a Pinnacle cultivator passes without full comprehension or insight",
        "item.immortalpath.molten_greatsword": "Suruhtra's Molten Greatsword",
        "item.immortalpath.molten_greatsword.hint": "Weapon art key: flaming crescent. Sneaking: leap back behind magma",
        "item.immortalpath.cinderheart_spear": "Cinderheart Spear",
        "item.immortalpath.cinderheart_spear.hint": "Long reach; sets what it strikes alight",
        "msg.immortalpath.gate_guarded": "The gate will not open while Suruhtra still hunts you",
        "suruhtra.immortalpath.aggro": "Hmph. Another insect wandering into my domain... Let us see if you are worth my blade.",
        "suruhtra.immortalpath.disengage": "Tch—sharp technique. No need to trade blows with a madman.",
        "suruhtra.immortalpath.transition": "Impossible! A mere challenger forcing the 176th child of Surtr back? Fine—burn in the flames of Ragnarök!",
        "suruhtra.immortalpath.ultimate": "Turn to ash beneath my father's legacy!",
        "suruhtra.immortalpath.player_defeat": "I only fight battles I know I will win. Know your place.",
        "suruhtra.immortalpath.defeat_final": "No... not here... to fall before someone like you...",
    })
