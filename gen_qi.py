"""Ink circuits, garden beds and the three young stages of each wild herb."""
from PIL import Image, ImageDraw
from gen_trials import self_drop

M = "immortalpath"
BLOCKS = {
    "qi_ink_wire": ("Qi-Ink Wire", "redstone", 8),
    "trigger_seal": ("Trigger Seal", "stone_pressure_plate", 1),
    "array_relay": ("Array Relay", "repeater", 1),
    "elemental_comparator": ("Elemental Comparator", "comparator", 1),
    "qi_inverter": ("Qi Inverter", "redstone_torch", 1),
    "gleaning_node": ("Gleaning Node", "iron_hoe", 1),
    "talisman_projector": ("Talisman Projector", "dispenser", 1),
    "spirit_soil": ("Spirit Soil", "dirt", 4),
}
MESSAGES = {
    "hostile": "Seal · Hostile only", "player": "Seal · Player only",
    "elite": "Seal · Boss or elite only", "mature": "Seal · Adjacent mature herb",
    "delay": "Relay · %s game ticks", "qi": "Bridge · Qi only", "read": "Bridge · Read redstone behind",
    "emit": "Bridge · Send redstone ahead", "auto": "Measure · Maturity, heat, stored Qi or pressure",
    "stored": "Measure · Stored Qi or herb output", "health": "Measure · Health of target behind",
    "finish": "Measure · Finished pills only", "energy": "Measure · Qi of player behind",
    "court": "The court forbids devices during a truce", "full": "Unload first or choose an active talisman",
    "loaded": "Talisman loaded",
}
JADE, GOLD, INK = "#5ee6d9", "#f6c669", "#15202e"


def plate(name, power):
    image = Image.new("RGBA", (16, 16))
    pen = ImageDraw.Draw(image)
    if name == "trigger_seal":
        pen.polygon([(7, 1), (14, 7), (8, 14), (1, 8)], outline="#675d53" if not power else GOLD)
        pen.rectangle((5, 5, 10, 10), outline="#483530" if not power else JADE)
    else:
        glow = (24 + 8 * power, 61 + 12 * power, 80 + 11 * power)
        pen.rectangle((6, 0, 9, 2), INK)
        pen.rectangle((7, 0, 8, 2), glow)
        pen.polygon([(7, 3), (8, 3), (12, 7), (12, 8), (8, 12), (7, 12), (3, 8), (3, 7)], INK, glow)
        pen.rectangle((6, 6, 9, 9), GOLD if power > 9 else glow)
    return image


def tile(name, noisy):
    image = Image.new("RGBA", (16, 16))
    soil = name == "spirit_soil"
    noisy(image, (0, 0, 16, 16), (88, 58, 47) if soil else (40, 56, 69), 12)
    pen = ImageDraw.Draw(image)
    if soil:
        for x, y in [(1, 5), (7, 12), (10, 2), (12, 8), (3, 10)]:
            pen.line([(x, y), (x + 2, y - 1)], "#92634d", 2)
            pen.point((x, y - 1), GOLD if x % 2 else JADE)
        return image
    pen.rectangle((0, 0, 15, 15), outline=INK)
    pen.rectangle((2, 2, 13, 13), outline="#966445")
    for x in (1, 13):
        for y in (1, 13):
            pen.rectangle((x, y, x + 1, y + 1), fill=GOLD)
    if name == "side":
        pen.rectangle((3, 4, 12, 11), INK, "#44616b")
        pen.line([(4, 7), (11, 7)], "#997554")
        pen.rectangle((7, 7, 8, 8), JADE)
    elif name == "muzzle":
        pen.rectangle((3, 3, 12, 12), INK, GOLD)
        pen.rectangle((5, 6, 10, 9), "#06151b", JADE)
    elif name == "gleaning_node":
        for x in (4, 11):
            pen.line([(x, 5), (x, 8), (8, 11)], JADE, 2)
        pen.line([(7, 4), (7, 12)], GOLD, 2)
    else:
        pen.polygon([(7, 2), (12, 7), (9, 7), (9, 9), (6, 9), (6, 7), (3, 7)], JADE)
        if name == "array_relay":
            pen.rectangle((5, 10, 10, 11), fill=GOLD)
        elif name == "elemental_comparator":
            for x in (4, 7, 10):
                pen.rectangle((x, 10, x + 1, 12), fill=GOLD)
        elif name == "qi_inverter":
            pen.rectangle((6, 9, 9, 12), INK, "#ff865a")
        else:
            pen.rectangle((5, 8, 10, 13), GOLD, INK)
            pen.line([(7, 9), (8, 11), (7, 12)], "#b94732")
    return image


def build(A, D, put, png, recipe, lang, noisy):
    path = f"{M}:block/"
    lang.update({f"msg.{M}.qi_{key}": value for key, value in MESSAGES.items()})
    for part in ("side", "muzzle"):
        png(A / f"textures/block/qi_{part}.png", tile(part, noisy))
    for name, (title, base, count) in BLOCKS.items():
        lang[f"block.{M}.{name}"] = title
        cost = [f"{M}:spirit_ink", f"minecraft:{base}"]
        if count == 1:
            cost.append(f"{M}:spirit_stone")
        recipe(name, cost, name, count)
        put(D / f"loot_table/blocks/{name}.json", self_drop(name))
        variants = {}
        if name in ("qi_ink_wire", "trigger_seal"):
            parts = []
            for power in range(16) if name == "qi_ink_wire" else (0, 15):
                key = f"{name}_{power}"
                png(A / f"textures/block/{key}.png", plate(name, power))
                def piece(suffix, bounds):
                    x, z, right, bottom = bounds
                    face = {"texture": "#ink", "uv": bounds, "neoforge_data": {"block_light": power}}
                    put(A / f"models/block/{key}{suffix}.json", {"render_type": "minecraft:cutout",
                        "textures": {"particle": path + key, "ink": path + key}, "elements": [
                            {"from": [x, 0, z], "to": [right, 0.2, bottom], "shade": False, "faces": {"up": face}}]})

                if name == "qi_ink_wire":
                    piece("", [3, 3, 13, 13])
                    piece("_arm", [6, 0, 10, 3])
                    parts.append({"when": {"power": str(power)}, "apply": {"model": path + key}})
                    for i, side in enumerate(("north", "east", "south", "west")):
                        parts.append({"when": {"power": str(power), side: "true"},
                                      "apply": {"model": path + key + "_arm", "y": i * 90}})
                else:
                    piece("", [0, 0, 16, 16])
            if name == "trigger_seal":
                for power in range(16):
                    variants[f"power={power}"] = {"model": path + f"{name}_{15 if power else 0}"}
            item = {"parent": "minecraft:item/generated", "textures": {"layer0": path + name + "_15"}}
        else:
            png(A / f"textures/block/{name}.png", tile(name, noisy))
            if name == "spirit_soil":
                model = {"parent": "minecraft:block/cube_all", "textures": {"all": path + name}}
            else:
                model = {"parent": "minecraft:block/orientable", "textures": {"top": path + name,
                         "side": path + "qi_side", "front": path + ("qi_muzzle" if name == "talisman_projector" else "qi_side")}}
            put(A / f"models/block/{name}.json", model)
            if name in ("gleaning_node", "spirit_soil"):
                variants[""] = {"model": path + name}
            else:
                for i, face in enumerate(("north", "east", "south", "west")):
                    variants["facing=" + face] = {"model": path + name, "y": 90 * i}
            item = {"parent": path + name}
        put(A / f"models/item/{name}.json", item)
        definition = {"multipart": parts} if name == "qi_ink_wire" else {"variants": variants}
        put(A / f"blockstates/{name}.json", definition)

    for name in ("dew_grass", "venom_lily", "gale_mint", "moon_lotus", "ember_ginseng", "iron_root"):
        variants = {"age=3": {"model": path + name}}
        for stage, height in enumerate((5, 8, 11)):
            key = f"{name}_{stage}"
            # Two crossed planes, scaled down to the height of each sprout.
            low, high = 8 - height / 2, 8 + height / 2
            elements = []
            for angle in (-45, 45):
                elements.append({"from": [low, 0, 8], "to": [high, height, 8],
                    "rotation": {"origin": [8, 8, 8], "axis": "y", "angle": angle, "rescale": True},
                    "faces": {side: {"texture": "#plant", "uv": [0, 0, 16, 16]} for side in ("north", "south")}})
            put(A / f"models/block/{key}.json", {"render_type": "minecraft:cutout", "ambientocclusion": False,
                "textures": {"particle": path + name, "plant": path + name}, "elements": elements})
            variants[f"age={stage}"] = {"model": path + key}
        put(A / f"blockstates/{name}.json", {"variants": variants})
