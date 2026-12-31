"""3D models, textures, recipes and Epic Fight data for the armoury. Run by gen_assets.py."""
import math
from PIL import Image

# colours share one texture of 4x4 swatches, and each cuboid points at one of them
PALETTE = {"steel": (214, 220, 228), "steel_dark": (140, 146, 158), "iron": (92, 94, 104), "wood": (122, 82, 50),
           "wood_dark": (78, 50, 34), "red": (172, 40, 44), "gold": (222, 178, 76), "jade": (90, 190, 150),
           "paper": (238, 226, 196), "paper_red": (196, 62, 48), "ink": (38, 34, 46), "leather": (108, 70, 52),
           "cord": (60, 120, 160), "white": (250, 250, 250), "venom": (120, 190, 60), "black": (24, 22, 28), "violet": (150, 84, 224), "bolt": (232, 190, 255),
           "ivory": (242, 232, 208), "crimson": (200, 26, 44), "ember": (255, 150, 60), "bone": (224, 214, 188)}
NAMES = list(PALETTE)


def box(x, y, z, w, h, d, color):
    i = NAMES.index(color)
    u, v = i % 8 * 2 + 0.5, i // 8 * 2 + 0.5
    return {"from": [x, y, z], "to": [x + w, y + h, z + d],
            "faces": {f: {"uv": [u, v, u + 1, v + 1], "texture": "#p"}
                      for f in ("north", "south", "east", "west", "up", "down")}}


def slab(x, y, w, h, color, depth=1.0):
    """A flat piece centred on the weapon's plane."""
    return box(x, y, 8 - depth / 2, w, h, depth, color)


def pole(y, h, color, t=1.5):
    return box(8 - t / 2, y, 8 - t / 2, t, h, t, color)


def display(grip, low, high):
    """Places a model that points up (+Y) so that the hand closes on `grip`, like a vanilla sword."""
    length, middle = high - low, (high + low) / 2
    third = {"rotation": [-10, -90, 0], "scale": [0.85] * 3,
             "translation": [0, round(-1.9 + 0.85 * (8 - grip) * 0.98, 2), round(1.55 - 0.85 * (8 - grip) * 0.17, 2)]}
    first = {"rotation": [20, -90, 0], "scale": [0.68] * 3,
             "translation": [1.13, round(-1.32 + 0.68 * (8 - grip) * 0.94, 2), round(-0.52 + 0.68 * (8 - grip) * 0.34, 2)]}
    fit = round(min(1.0, 20 / length), 3)
    shift = round(-fit * (middle - 8) * 0.707, 2)
    return {"thirdperson_righthand": third, "firstperson_righthand": first,
            "gui": {"rotation": [0, 0, -45], "translation": [shift, shift, 0], "scale": [fit] * 3},
            "ground": {"translation": [0, 3, 0], "scale": [round(fit * 0.6, 3)] * 3},
            "fixed": {"rotation": [0, 0, -45], "translation": [shift, shift, 0], "scale": [fit] * 3}}


def grip_wrap(y, h):
    return [pole(y, h, "leather", 1.8)] + [pole(y + i, 0.4, "cord", 2.0) for i in range(1, int(h), 2)]


def models():
    m = {}
    # jian: slender double edge with a jade guard and a red tassel
    m["jian"] = (3, [pole(0, 1.2, "gold", 2.4), *grip_wrap(1.2, 4.3), slab(5, 5.5, 6, 1.2, "jade", 2),
                     slab(7, 6.7, 2, 19, "steel", 0.8), slab(7.75, 6.7, 0.5, 19, "steel_dark", 1.1),
                     slab(7.5, 25.7, 1, 2, "steel", 0.6), slab(7.7, -3, 0.6, 3, "red", 0.6)])
    # dao: single-edged sabre that widens and curves toward the tip
    m["dao"] = (3, [pole(0, 1.2, "iron", 2.4), *grip_wrap(1.2, 4.3), slab(6, 5.5, 4, 1, "gold", 2.4),
                    slab(7, 6.5, 2.2, 9, "steel"), slab(7.2, 15.5, 2.6, 6, "steel"), slab(7.8, 21.5, 2.8, 3.5, "steel"),
                    slab(9, 25, 1.8, 1.8, "steel"), slab(6.7, 6.5, 0.5, 9, "steel_dark", 1.3),
                    slab(6.9, 15.5, 0.5, 6, "steel_dark", 1.3)])
    # great sabre: a cleaver as tall as its owner
    m["great_sabre"] = (4, [pole(-2, 1.5, "gold", 2.8), *grip_wrap(-0.5, 9), slab(5, 8.5, 6, 1.5, "iron", 3),
                            slab(6, 10, 5, 16, "steel", 1.2), slab(6.5, 26, 5.5, 4, "steel", 1.2),
                            slab(9, 30, 3, 2, "steel", 1.2), slab(5.4, 10, 0.8, 18, "iron", 1.6),
                            *[slab(8, y, 1.4, 1.4, "gold", 1.6) for y in (13, 17, 21)]])
    # twin daggers: a crossed pair
    m["twin_daggers"] = (4, [e for x, c in ((5.6, "red"), (9.2, "cord")) for e in
                             (slab(x, 0.5, 1.2, 1, "gold", 1.4), slab(x, 1.5, 1.2, 4.5, c, 1.2),
                              slab(x - 0.8, 6, 2.8, 0.8, "iron", 1.6), slab(x, 6.8, 1.4, 8, "steel", 0.7),
                              slab(x + 0.35, 14.8, 0.7, 1.6, "steel", 0.5))])
    # the Heavenly Thunder greatsword: a long straight blade with a bolt running up its heart
    m["thunder_greatsword"] = (4, [pole(-4, 2, "gold", 2.8), *grip_wrap(-2, 10), slab(3.5, 8, 9, 1.6, "gold", 2.8),
                                   slab(7, 7.6, 2, 2.4, "violet", 3.2), slab(5.5, 9.6, 5, 20, "steel", 1.0),
                                   slab(5.1, 9.6, 0.6, 20, "violet", 1.2), slab(10.3, 9.6, 0.6, 20, "violet", 1.2),
                                   slab(6.2, 29.6, 3.6, 1.6, "steel", 0.9), slab(7.2, 31.2, 1.6, 0.8, "steel", 0.8),
                                   *[slab(x, y, 0.9, 4.2, "bolt", 1.4) for x, y in
                                     ((7.6, 11), (6.9, 15), (7.8, 19), (7.0, 23), (7.6, 26))]])
    # the Azure Tiger's gauntlet: bronze-bound cuff, a heavy jade fist and three claws of light
    m["azure_gauntlets"] = (4, [box(5.5, 1, 5.5, 5, 5, 5, "gold"), box(6, 0, 6, 4, 1, 4, "leather"),
                                box(5, 6, 5, 6, 5, 6, "jade"), box(4.6, 9, 4.6, 6.8, 1.2, 6.8, "steel"),
                                box(4, 6.5, 6.5, 1.2, 3, 3, "jade"),
                                *[box(x, 11, 7.4, 0.9, 3.4, 1.2, "steel") for x in (5.6, 7.55, 9.5)]])
    # the Ghost Valley pipa: a pear of jade and ivory, gold frets, white lotus on the face
    m["spirit_pipa"] = (3, [slab(6.5, -2, 3, 1.5, "gold", 3), slab(5, -0.5, 6, 2, "jade", 3), slab(3.8, 1.5, 8.4, 6, "jade", 3),
                            slab(4.8, 7.5, 6.4, 2.5, "jade", 3), slab(6, 10, 4, 2.5, "jade", 2.6),
                            slab(4.8, 1.5, 6.4, 7.5, "ivory", 3.3), slab(7, 12.5, 2, 10, "ivory", 1.6),
                            slab(6.6, 22.5, 2.8, 2, "jade", 2), slab(7.4, 24.5, 1.2, 1.6, "gold", 1.6),
                            *[slab(6.7, y, 2.6, 0.4, "gold", 2.0) for y in (10, 13, 15.5, 18, 20.5)],
                            *[slab(x, 1, 0.2, 22, "gold", 3.6) for x in (7.0, 7.6, 8.2, 8.8)],
                            slab(5.2, 2.2, 1.6, 1.6, "white", 3.8), slab(9.4, 6.6, 1.4, 1.4, "white", 3.8),
                            slab(5.7, 2.7, 0.6, 0.6, "gold", 4.0)])
    # ... reforged: a crimson blade with a white-hot heart
    m["spirit_pipa_sword"] = (4, [pole(-3, 1.5, "gold", 2.6), *grip_wrap(-1.5, 8), slab(4.5, 6.5, 7, 1.4, "gold", 2.6),
                                  slab(6.8, 6.8, 2.4, 2, "crimson", 3), slab(6.4, 7.9, 3.2, 20, "crimson", 1.0),
                                  slab(7.5, 7.9, 1, 21, "ember", 1.3), slab(7.85, 9, 0.3, 18, "white", 1.5),
                                  slab(6.9, 27.9, 2.2, 2.2, "crimson", 0.8), slab(7.5, 30.1, 1, 1.6, "ember", 0.6),
                                  *[slab(x, y, 1.2, 2, "crimson", 0.8) for x, y in ((5.2, 11), (9.6, 16), (5.4, 21))]])
    # her third life's blade: black and red, a skull for a crossguard and a twisted grip
    m["white_bone_greatsword"] = (4, [pole(-5, 2, "bone", 2.6),
                                      *[box(7 + (k % 2) * 0.5, -3 + k * 1.5, 7 + ((k // 2) % 2) * 0.5, 1.6, 1.6, 1.6,
                                            "bone" if k % 2 else "black") for k in range(8)],
                                      slab(5, 9, 6, 4.5, "bone", 3.4), slab(3, 10, 2, 1.4, "bone", 2), slab(11, 10, 2, 1.4, "bone", 2),
                                      slab(2.4, 11.4, 1.2, 2.4, "bone", 1.6), slab(12.4, 11.4, 1.2, 2.4, "bone", 1.6),
                                      slab(5.9, 11, 1.4, 1.4, "crimson", 3.8), slab(8.7, 11, 1.4, 1.4, "crimson", 3.8),
                                      slab(6.8, 9, 2.4, 1, "black", 3.6),
                                      slab(5.4, 13.5, 5.2, 18, "black", 1.2), slab(4.9, 13.5, 0.6, 18, "crimson", 1.0),
                                      slab(10.5, 13.5, 0.6, 18, "crimson", 1.0), slab(6.4, 31.5, 3.2, 2, "black", 1.0),
                                      slab(7.3, 33.5, 1.4, 1.2, "crimson", 0.8),
                                      *[slab(x, y, 0.8, 4.5, "crimson", 1.5) for x, y in
                                        ((7.6, 14), (6.7, 18), (8.2, 22), (7.1, 26))]])
    # models may not reach past 32, so the long blade sits lower in its space
    grip, parts = m["white_bone_greatsword"]
    for part in parts:
        part["from"][1] -= 3
        part["to"][1] -= 3
    m["white_bone_greatsword"] = (grip - 3, parts)
    # Suruhtra's greatsword: a ragged black blade with a white-hot heart between two curled quillons
    m["molten_greatsword"] = (1, [pole(-9, 2.4, "ink", 3), *grip_wrap(-6.6, 10), slab(3, 3.4, 10, 2.2, "black", 3.6),
                                  slab(1.6, 4.6, 1.8, 3, "black", 2), slab(12.6, 4.6, 1.8, 3, "black", 2),
                                  slab(7, 3.6, 2, 2, "ember", 4.0), slab(5, 5.6, 6, 8, "black", 1.4),
                                  slab(4.6, 13.6, 6.8, 7, "black", 1.4), slab(4.2, 20.6, 7.6, 6, "black", 1.4),
                                  slab(5.4, 26.6, 5.2, 3, "black", 1.2), slab(7, 29.6, 2, 2.4, "black", 1.0),
                                  slab(7.2, 6, 1.6, 22, "ember", 1.8), slab(7.7, 8, 0.6, 18, "white", 2.0),
                                  *[slab(x, y, 1.2, 4, "crimson", 1.6) for x, y in
                                    ((4.4, 8), (10.6, 12), (4.0, 18), (11.0, 22))]])
    # the Sealed Celestial's sword: a hand narrower than it is long, with a vein of old light in it
    m["glacial_celestial_sword"] = (0, [pole(-9, 1.6, "white", 2.4), *grip_wrap(-7.4, 9), slab(5, 1.6, 6, 1.2, "steel", 2.6),
                                        slab(3.6, 2.4, 1.6, 2.2, "steel", 1.6), slab(10.8, 2.4, 1.6, 2.2, "steel", 1.6),
                                        slab(2.8, 4.2, 1, 1.6, "white", 1.2), slab(12.2, 4.2, 1, 1.6, "white", 1.2),
                                        slab(7.2, 1.4, 1.6, 1.8, "cord", 3.2), slab(6.7, 2.8, 2.6, 25, "steel", 0.8),
                                        slab(6.4, 2.8, 0.4, 24, "white", 0.5), slab(9.2, 2.8, 0.4, 24, "white", 0.5),
                                        slab(7.75, 4.4, 0.5, 20, "cord", 1.0), slab(7.1, 27.8, 1.8, 2.2, "white", 0.7),
                                        slab(7.6, 30, 0.8, 1.6, "white", 0.5)])
    # cinderheart spear: an obsidian haft and a broad burning leaf of a head
    m["cinderheart_spear"] = (4, [pole(-14, 1.8, "black", 2.4), pole(-12.2, 33, "ink", 1.7), *grip_wrap(3, 7),
                                  pole(20.8, 1.6, "gold", 3), slab(5.4, 22.4, 5.2, 4.6, "black", 1.4),
                                  slab(6.2, 27, 3.6, 3, "black", 1.2), slab(7.2, 30, 1.6, 2, "ember", 0.8),
                                  slab(7.4, 22.4, 1.2, 8, "ember", 1.8), slab(7.75, 23, 0.5, 6, "white", 2.0),
                                  slab(4, 21.6, 1.4, 3, "crimson", 1.2), slab(10.6, 21.6, 1.4, 3, "crimson", 1.2)])
    # guandao: long haft crowned with a broad hooked blade
    m["guandao"] = (4, [pole(-14, 1.6, "iron", 2.4), pole(-12.4, 32, "wood_dark"), pole(19.6, 1.4, "gold", 2.8),
                        slab(7.5, 17, 1, 2.6, "red", 3.2), slab(7, 21, 3.5, 7, "steel"), slab(6.5, 28, 5, 2.5, "steel"),
                        slab(8, 30.5, 3, 1.5, "steel"), slab(5, 23, 2, 1.2, "steel"), slab(4, 24.2, 1.4, 2, "steel"),
                        slab(6.6, 21, 0.6, 7, "gold", 1.3)])
    # iron staff: banded at both ends
    m["iron_staff"] = (6, [pole(-13, 42, "wood", 1.6), *[pole(y, h, "iron", 2.2) for y, h in ((-14, 5), (25, 5))],
                           *[pole(y, 0.6, "gold", 2.5) for y in (-9, -13.5, 24.4, 29)], *grip_wrap(3, 7)])
    # iron fan: ribs stepping outward into a painted leaf
    fan = [slab(7.3, 1, 1.4, 3, "gold", 1.4), slab(6.8, 3.6, 2.4, 2, "iron", 1.2)]
    for i, angle in enumerate(range(-60, 61, 15)):
        for step, r in enumerate(range(3, 13)):
            x = 8 + math.sin(math.radians(angle)) * r - 0.75
            y = 4 + math.cos(math.radians(angle)) * r - 0.75
            color = "iron" if step < 4 else "paper_red" if step >= 8 else "paper"
            fan.append(slab(round(x, 2), round(y, 2), 1.6, 1.6, color, round(0.5 + (i % 2) * 0.12, 2)))
        x, y = 8 + math.sin(math.radians(angle)) * 13 - 0.4, 4 + math.cos(math.radians(angle)) * 13 - 0.4
        fan.append(slab(round(x, 2), round(y, 2), 0.8, 0.8, "gold", 0.8))
    m["iron_fan"] = (3, fan)
    # oil-paper umbrella, furled: a tight cone around the shaft with a steel ferrule
    handle = [pole(0, 1, "gold", 1.8), *grip_wrap(1, 4), pole(5, 20, "wood", 1.0)]
    m["oil_umbrella"] = (3, handle + [pole(8, 2, "paper", 2.0), pole(10, 4, "paper_red", 3.0), pole(14, 6, "paper_red", 3.8),
                                      pole(17, 0.8, "gold", 4.0), pole(20, 4, "paper_red", 2.8), pole(24, 2, "ink", 1.8),
                                      pole(26, 3, "steel", 0.8)])
    # ... and open: stepped canopy with eight ribs
    canopy = list(handle) + [pole(25, 3, "steel", 0.8)]
    for radius, y, color in ((11, 18.5, "paper_red"), (9, 20, "paper"), (6.5, 21.5, "paper_red"), (3.5, 23, "paper"),
                             (1.5, 24.2, "gold")):
        canopy.append(box(8 - radius, y, 8 - radius * 0.55, radius * 2, 1, radius * 1.1, color))
        canopy.append(box(8 - radius * 0.55, y - 0.02, 8 - radius, radius * 1.1, 1.04, radius * 2, color))
    canopy += [box(-3, 18, 7.75, 22, 0.5, 0.5, "wood_dark"), box(7.75, 18, -3, 0.5, 0.5, 22, "wood_dark")]
    m["oil_umbrella_open"] = (3, canopy)
    # throwing knife: leaf blade with a ring pommel
    m["throwing_knife"] = (6, [slab(7, 1, 2, 0.6, "iron"), slab(6.6, 1.6, 0.6, 2, "iron"), slab(8.8, 1.6, 0.6, 2, "iron"),
                               slab(7, 3.6, 2, 0.6, "iron"), slab(7.4, 4.2, 1.2, 4, "red", 1.2),
                               slab(6.8, 8.2, 2.4, 3, "steel", 0.6), slab(7.2, 11.2, 1.6, 2, "steel", 0.6),
                               slab(7.6, 13.2, 0.8, 1.5, "steel", 0.5)])
    m["sleeve_dart"] = (8, [pole(3, 8, "steel_dark", 0.8), pole(11, 2.5, "steel", 0.5), pole(10, 1, "venom", 1.1),
                            slab(6.8, 2, 2.4, 2, "red", 0.3), box(7.85, 2, 6.8, 0.3, 2, 2.4, "red")])
    # sleeve darts: a bracer carrying three tubes
    m["sleeve_darts"] = (6, [box(5, 3, 6, 6, 8, 4, "leather"), *[box(5, y, 5.8, 6, 0.8, 4.4, "gold") for y in (4, 9)],
                             *[box(x, 6, 4.6, 1.4, 8, 1.4, "iron") for x in (5.3, 7.3, 9.3)],
                             *[box(x + 0.4, 14, 5.0, 0.6, 1.2, 0.6, "steel") for x in (5.3, 7.3, 9.3)]])
    return m


def build(A, D, ID, put, png, recipe, lang):
    palette = Image.new("RGBA", (32, 32))
    for i, color in enumerate(PALETTE.values()):
        for dx in range(4):
            for dy in range(4):
                shade = 1.08 if dx + dy < 2 else 0.9 if dx + dy > 4 else 1.0
                palette.putpixel((i % 8 * 4 + dx, i // 8 * 4 + dy),
                                 tuple(min(255, int(c * shade)) for c in color) + (255,))
    png(A / "textures/item/weapon_palette.png", palette)

    for name, (grip, elements) in models().items():
        low = min(e["from"][1] for e in elements)
        high = max(e["to"][1] for e in elements)
        model = {"gui_light": "front", "textures": {"p": f"{ID}:item/weapon_palette", "particle": f"{ID}:item/weapon_palette"},
                 "elements": elements, "display": display(grip, low, high)}
        if name == "oil_umbrella":
            model["overrides"] = [{"predicate": {f"{ID}:open": 1}, "model": f"{ID}:item/oil_umbrella_open"}]
        if name == "spirit_pipa":  # a sneak-right-click changes it
            model["overrides"] = [{"predicate": {"custom_model_data": 1}, "model": f"{ID}:item/spirit_pipa_sword"}]
        if name == "oil_umbrella_open":  # held upright overhead while guarding
            model["display"]["thirdperson_righthand"]["rotation"] = [0, -90, 0]
            model["display"]["firstperson_righthand"] = {"rotation": [0, -90, 0], "translation": [-2, -3, -1],
                                                         "scale": [0.55] * 3}
        put(A / f"models/item/{name}.json", model)

    # Epic Fight reads these if it is installed and ignores them otherwise
    styles = {"iron_fan": "dagger", "oil_umbrella": "sword", "jian": "sword", "dao": "tachi", "great_sabre": "greatsword", "thunder_greatsword": "greatsword",
              "twin_daggers": "dagger", "guandao": "spear", "iron_staff": "spear", "sleeve_darts": "crossbow",
              "iron_spear": "spear", "azure_gauntlets": "dagger", "spirit_pipa": "sword",
              "white_bone_greatsword": "greatsword", "molten_greatsword": "greatsword", "cinderheart_spear": "spear",
              "glacial_celestial_sword": "longsword"}
    for name, style in styles.items():
        put(D / f"capabilities/weapons/{name}.json", {"type": f"epicfight:{style}"})

    swords = ["jian", "dao", "great_sabre", "thunder_greatsword", "twin_daggers", "oil_umbrella", "iron_fan", "azure_gauntlets",
              "spirit_pipa", "white_bone_greatsword", "molten_greatsword", "glacial_celestial_sword"]
    put(D.parent / "minecraft/tags/item/swords.json", {"values": [f"{ID}:{s}" for s in swords]})

    i, s = "minecraft:iron_ingot", "minecraft:stick"
    recipe("iron_fan", ["minecraft:iron_nugget", "minecraft:iron_nugget", "minecraft:paper", s], "iron_fan")
    recipe("oil_umbrella", ["minecraft:paper"] * 3 + [s, s], "oil_umbrella")
    recipe("jian", [i, i, s, "minecraft:lapis_lazuli"], "jian")
    recipe("dao", [i, i, s, "minecraft:leather"], "dao")
    recipe("great_sabre", [i] * 4 + [s], "great_sabre")
    recipe("twin_daggers", [i, i, s, s], "twin_daggers")
    recipe("guandao", [i] * 3 + [s, s], "guandao")
    recipe("iron_staff", [i, i, "minecraft:copper_ingot", s], "iron_staff")
    recipe("throwing_knife", ["minecraft:iron_nugget", "minecraft:iron_nugget", "minecraft:flint"], "throwing_knife", 8)
    recipe("sleeve_darts", [i, i, "minecraft:leather", "minecraft:string"], "sleeve_darts")
    recipe("sleeve_dart", ["minecraft:iron_nugget", "minecraft:feather"], "sleeve_dart", 8)
    recipe("manual_gale_fan", ["minecraft:book", "minecraft:paper", "minecraft:feather"], "manual_gale_fan")
    recipe("manual_turning_canopy", ["minecraft:book", "minecraft:paper", s], "manual_turning_canopy")

    for name, colors in {"bleeding": (176, 32, 42), "sundered": (154, 123, 79), "stunned": (232, 212, 77),
                         "scorched": (255, 96, 24)}.items():
        icon = Image.new("RGBA", (18, 18))
        for x in range(18):
            for y in range(18):
                if name == "bleeding":
                    on = (x - 9) ** 2 + (y - 11) ** 2 < 20 or (y < 11 and abs(x - 9) < (y - 2) / 2.2 and y > 2)
                elif name == "scorched":
                    on = 2 < y < 16 and abs(x - 9) < min(y - 2, 17 - y) * 0.75 and not (abs(x - 9) < 2 and 9 < y < 13)
                elif name == "sundered":
                    on = 3 <= x <= 14 and 3 <= y <= 14 - abs(x - 9) // 2 and abs(x - 9 - (y % 4 - 2)) > 0
                else:
                    on = (x - 9) ** 2 + (y - 9) ** 2 < 49 and (x + y) % 5 < 2 or (abs(x - 9) < 2 and abs(y - 9) < 2)
                if on:
                    icon.putpixel((x, y), colors + (255,))
        png(A / f"textures/mob_effect/{name}.png", icon)

    for k, v in {"iron_fan": "Iron Fan", "oil_umbrella": "Oil-paper Umbrella", "jian": "Jian", "dao": "Dao",
                 "great_sabre": "Great Sabre", "thunder_greatsword": "Heavenly Thunder Greatsword", "twin_daggers": "Twin Daggers", "guandao": "Guandao",
                 "iron_staff": "Iron Staff", "azure_gauntlets": "Azure Tiger Martial Gauntlets", "throwing_knife": "Throwing Knife", "sleeve_darts": "Sleeve Dart Launcher",
                 "sleeve_dart": "Sleeve Dart", "manual_gale_fan": "Manual: Gale Fan",
                 "manual_turning_canopy": "Manual: Turning Canopy"}.items():
        lang[f"item.immortalpath.{k}"] = v
    lang.update({
        "skill.immortalpath.gale_fan": "Gale Fan", "skill.immortalpath.turning_canopy": "Turning Canopy",
        "effect.immortalpath.bleeding": "Bleeding", "effect.immortalpath.sundered": "Sundered",
        "effect.immortalpath.stunned": "Stunned", "effect.immortalpath.scorched": "Scorched",
        "item.immortalpath.spirit_pipa": "Ghost Valley Pipa", "item.immortalpath.spirit_pipa.sword": "Crimson Spirit Sword",
        "item.immortalpath.white_bone_greatsword": "White Bone Greatsword",
        "msg.immortalpath.pipa_no_qi": "Not enough qi to sound the strings",
        "entity.immortalpath.flying_knife": "Throwing Knife", "entity.immortalpath.flying_dart": "Sleeve Dart",
        "weapon.immortalpath.fan": "Fan", "weapon.immortalpath.umbrella": "Umbrella",
        "msg.immortalpath.no_darts": "You are out of sleeve darts",
        "msg.immortalpath.no_weapon": "Hold a weapon to use a weapon art",
    })
