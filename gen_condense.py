"""The nine layers of Qi Condensation and the foundation built at their end: words, pill, recipe. gen_assets.py calls
build(); gen_zh.py takes words(1)."""
M = "immortalpath"

WORDS = {
    f"item.{M}.foundation_pill": ("Foundation Pill", "筑基丹"),
    f"item.{M}.great_beast_core": ("Great Beast Core", "大妖内丹"),
    f"skill.{M}.root_art": ("Root Art", "灵根术"),
    f"key.{M}.root_art": ("Root Art", "灵根术"),
    f"msg.{M}.root_art_asleep": ("Your spirit root sleeps. This art is its own.", "灵根沉睡，此术无从施展。"),
    f"msg.{M}.layer": ("Layer %s of Qi Condensation.", "炼气第%s层。"),
    f"msg.{M}.layer_art": ("Your root answers you. It has a spell of its own.", "灵根与你相应，自生一术。"),
    f"msg.{M}.layer_last": ("Your sea is full. Clean the qi, then take a Foundation Pill where your element is strong.",
                            "气海已满。涤净灵气，再于本命五行浓盛之地服筑基丹。"),
    f"msg.{M}.layer_breath": ("Layer %s: %s%%   Impurity %s%%", "第%s层：%s%%   杂质%s%%"),
    f"msg.{M}.layer_fight": ("This layer is full of qi. Fight to settle it: %s of %s.", "此层灵气已满，须以战稳固：%s / %s。"),
    f"msg.{M}.foundation_built": ("Your foundation stands: %s.", "筑基已成：%s。"),
    f"msg.{M}.foundation_begins": ("Hold the ring for twelve breaths. Sneak and jump as each one closes. Beasts smell the qi.",
                                   "守阵十二息。每息收拢时潜行并跳跃。妖兽已嗅到灵气。"),
    f"msg.{M}.foundation_steady": ("Breath %s of %s   Steadiness %s", "第%s息，共%s息   稳固%s"),
    f"msg.{M}.foundation_outside": ("Return to the ring. The qi is scattering.", "回到阵中，灵气正在散去。"),
    f"msg.{M}.foundation_failed": ("The qi scatters. You fall back to layer %s.", "灵气溃散，你跌回第%s层。"),
    f"msg.{M}.foundation_ground": ("This is not the place. Find ground where %s is strong and nothing is stronger.",
                                   "此地不宜。须寻%s气浓盛、无他行相压之处。"),
    f"msg.{M}.foundation_layer": ("Only the ninth layer of Qi Condensation can bear this pill.", "唯炼气第九层方可承受此丹。"),
    f"msg.{M}.foundation_built_already": ("Your foundation is already built.", "你早已筑基。"),
    f"msg.{M}.foundation_busy": ("Not now.", "此时不可。"),
    f"msg.{M}.foundation_abode": ("The abode is sealed from the world. A foundation needs open ground.", "洞府与世隔绝，筑基须在天地之间。"),
    f"foundation.{M}.built_1": ("Cracked", "有隙"),
    f"foundation.{M}.built_2": ("Solid", "稳固"),
    f"foundation.{M}.built_3": ("Flawless", "无瑕"),
    f"screen.{M}.layer": ("Layer %s of 9 (%s%%)", "第%s层，共九层（%s%%）"),
    f"screen.{M}.layer_last": ("Layer 9 of 9", "第九层圆满"),
    f"screen.{M}.layer_fights": ("Fighting: %s/%s", "历战：%s/%s"),
    f"screen.{M}.impurity": ("Impurity: %s%%", "杂质：%s%%"),
    f"screen.{M}.way_pill": ("Take a Foundation Pill", "服筑基丹"),
    f"screen.{M}.built": ("Foundation: %s", "道基：%s"),
    f"guide.{M}.page_38": (
        "§lNine layers§r\n\nSneak and be still. As the ring closes, press jump.\n\nIn time: clean qi.\nToo soon: impurity.\n\nEach layer also asks for fights. Your element's ground, arrays and a spirit stone in the off hand help.",
        "§l炼气九层§r\n\n潜行静立，环收拢时按跳跃。\n\n合时则气清，过急则生杂质。\n\n每层亦须历战。本命之地、聚灵阵、副手灵石皆有助益。"),
    f"guide.{M}.page_39": (
        "§lFoundation§r\n\nPills, tea and beasts of your element clean impurity. Layer 6 brings a spell.\n\nAt layer 9, take a Foundation Pill (its core: the isle's great beasts) on your element's ground. Hold twelve breaths while beasts come. Failure costs a layer.",
        "§l筑基§r\n\n丹、茶与本命妖兽可涤杂质。六层得一术。\n\n九层时，于本命之地服筑基丹（须仙岛大妖内丹），守十二息，妖兽将至。败则跌落一二层。"),
}


def words(i):
    return {key: pair[i] for key, pair in WORDS.items()}


def build(A, D, put, png, recipe, lang, sprite):
    lang.update(words(0))
    rows = ["", "", "......gggg......", "....ggoooogg....", "...goohhooog....", "..gohhwhooosg...", "..gohwhooooosg..",
            ".goohhoooossog..", ".gooooooeoossg..", ".goooooeeeossg..", "..goooooeossg...", "..gsooooossg....",
            "...ggssssgg.....", ".....gggg.......", "", ""]
    png(A / "textures/item/foundation_pill.png", sprite([row.ljust(16, ".") for row in rows], {
        "g": (170, 128, 52), "o": (92, 168, 196), "h": (178, 232, 244), "w": (255, 255, 255), "s": (44, 92, 128),
        "e": (255, 226, 140)}))
    put(A / "models/item/foundation_pill.json",
        {"parent": "minecraft:item/generated", "textures": {"layer0": f"{M}:item/foundation_pill"}})
    core = ["", "", ".....rr..rr.....", "....rmmrrmmr....", "...rmhhmmmmmr...", "..rmhwwhmmmddr..", "..rmhwhmmgmddr..",
            "...rmhmmgggdr...", "..rmmmmgyggdr...", "..rmmmggyygddr..", "..rdmmmgggddr...", "...rddmmgdddr...",
            "....rdddddrr....", ".....rrrrr......", "", ""]
    png(A / "textures/item/great_beast_core.png", sprite([row.ljust(16, ".") for row in core], {
        "r": (66, 18, 40), "m": (166, 44, 74), "h": (232, 120, 136), "w": (255, 236, 236), "d": (108, 26, 58),
        "g": (246, 168, 70), "y": (255, 244, 190)}))
    put(A / "models/item/great_beast_core.json",
        {"parent": "minecraft:item/generated", "textures": {"layer0": f"{M}:item/great_beast_core"}})
    recipe("foundation_pill", [f"{M}:marrow_washing_pill", f"{M}:clear_heart_pill", f"{M}:great_beast_core", f"{M}:spirit_stone"],
           "foundation_pill")
