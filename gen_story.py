"""The mortal story: lore tablets, the small ruins, the covenant fragments and all their words. gen_assets.py calls
build(). The Chinese is in gen_zh.py."""

M = "immortalpath"

# Chronicle entries: StoryArc.Entry in lower case
LORE = {
    "chapter_0": ("Dust and Mortal Blood", "You wake with a book and nothing else.\nLive through a night. Seek a wanderer or a small sect court.\nGather the three flowers and your qi will stir."),
    "chapter_1": ("The Three Great Shadows", "Three courts stand over this land: one of thunder, one of silk, one of bone.\nWin standing, learn the furnace, sit by the elements.\nFive energies wait beyond."),
    "chapter_2": ("Shattering the Courts", "The masters can see your intent now, and you theirs.\nFell one of them. Prove a weapon and your furnace.\nOnly then is the summit open."),
    "chapter_3": ("Warden of the Sealed Gate", "The gate above the clouds has felt you.\nA giant of fire waits at the foot of its stair.\nAsk him why it was shut."),
    "chapter_4": ("Trial of Nine Heavens", "Heaven does not open for the asking.\nStand under open sky and outlast it.\nWhat you meet in the third wave wears your face."),
    "chapter_5": ("First Step Above the Clouds", "The mortal dust falls away behind you.\nThose who fled here left no welcome.\nWhat they fled is still below."),
    "covenant_broken": ("The Covenant, First Stone", "When heaven was cut, not all that fell was dead.\nWe could not slay it. We could only leave.\nForgive us, you who are born beneath."),
    "covenant_warden": ("The Covenant, Second Stone", "He asked to stay. Let the gate have his fire.\nNone shall climb who has not been broken and held.\nThe sky cannot carry a hollow foundation."),
    "loom": ("The Loom Vow", "I saw the pill-takers burn at the war's end, all at once, from within.\nForge the body. Borrow nothing.\nThe Thunder Court calls this slowness. Let them."),
    "thunder": ("Nine Strikes in Bronze", "Nine strikes were caught in bronze when heaven closed. Five remain.\nGive them only to the gifted, and watch the gifted.\nOne who rises too fast rises past us."),
    "ghost": ("The Borrowed Lamp", "My lamp ran short before my foundation was built.\nThe gate asks for a life I did not have.\nSo I borrowed another. Then another."),
    "battlefield": ("The Stair Held", "We held the stair three days so the isle could rise.\nNo one came back down for us.\nDo not wake what we are lying on."),
    "court_loom": ("Pavilion Rule", "Thunder offers a shortcut. The valley offers another.\nRefuse both at the door.\nA fist that was lent can be taken back."),
    "court_thunder": ("Court Edict", "No outsider shall be taught.\nThe Loom wastes its sons on patience.\nThe Valley asked for one strike to wake a dead one. We gave it none."),
    "court_ghost": ("Valley Ledger", "Borrowed from the Loom: forty years.\nBorrowed from the Thunder Court: a prodigy.\nOwed to the gate: nothing, if we never knock."),
    "remnant_loom": ("Tiger's Remnant", "My teacher struck the gate with his bare hand for sixty years.\nIt cracked once.\nSomething below answered, and he stopped."),
    "remnant_thunder": ("Thunder Remnant", "The bronze strikes were never meant for us.\nThey were left to bar the deep door.\nWe have spent four."),
    "remnant_ghost": ("Bone Remnant", "The dead hear it turning in its sleep.\nI did not bind them to cheat heaven alone.\nI wanted to be gone before it wakes."),
    "final_covenant": ("The Last Covenant", "You broke me, so hear it.\nWe did not seal heaven against you. We sealed it against what may climb inside you.\nSurvive the lightning and nothing of it can cling."),
}

WORDS = {
    "block.immortalpath.lore_stele": "Lore Stele",
    "block.immortalpath.past_life_stele": "Past-Life Stele",
    "item.immortalpath.remnant_loom": "Sect Remnant: Loom",
    "item.immortalpath.remnant_thunder": "Sect Remnant: Thunder",
    "item.immortalpath.remnant_ghost": "Sect Remnant: Bone",
    "item.immortalpath.final_covenant": "Final Covenant Fragment",
    "item.immortalpath.fragment.hint": "Use to read.",
    "item.immortalpath.stillwater_pendant.lore": "Cold as the water under the world. It remembers being left.",
    "msg.immortalpath.chapter": "Chapter %s: %s (see the Chronicle)",
    "msg.immortalpath.chronicled": "Written into your Chronicle: %s",
    "msg.immortalpath.arrival": "The mortal dust falls away behind you...",
    "screen.immortalpath.chronicle": "Chronicle",
    "screen.immortalpath.chronicle_title": "Chronicle",
    "screen.immortalpath.chapter": "Chapter %s: %s",
    "epitaph.immortalpath.title": "Past-Life Stele",
    "epitaph.immortalpath.sect": "Here fell a %s disciple of %s, struck down by %s.",
    "epitaph.immortalpath.rogue": "Here fell a %s wanderer of no sect, struck down by %s.",
    "epitaph.immortalpath.the_world": "the world itself",
    "echo.immortalpath.loom": "Strange... your stance feels like an old friend I have never met.",
    "echo.immortalpath.thunder": "That face. I burned it once. Heaven does not return what I take.",
    "echo.immortalpath.ghost": "Your soul tastes... familiar. Have you died for me before, little cultivator?",
    "echo.immortalpath.suruhtra": "Impossible. I know that look in your eyes. How many times have you stood before this gate?",
}

SITES = {
    # feature: (one chunk in this many, biomes)
    "sword_shrine": (420, "#minecraft:is_overworld"),
    "lightning_crater": (260, "#minecraft:is_mountain"),
    "bone_cairn": (180, ["minecraft:swamp", "minecraft:dark_forest", "minecraft:mangrove_swamp",
                         "minecraft:old_growth_pine_taiga"]),
    "battlefield": (260, ["minecraft:plains", "minecraft:savanna", "minecraft:badlands", "minecraft:snowy_plains"]),
    "wanderer_camp": (220, "#minecraft:is_forest"),
}

TABLET = ["kkkkkkkkkkkkkkkk", "kssssssssssssssk", "kssgssssssssgssk", "ksssssggggsssssk",
          "kssssssggssssssk", "kssggggggggggssk", "kssssssggssssssk", "kssssggggggssssk",
          "kssssgssssgssssk", "kssssggggggssssk", "kssssssssssssssk", "kssggggssggggssk",
          "kssssssssssssssk", "kssggggggggggssk", "kssssssssssssssk", "kkkkkkkkkkkkkkkk"]
SLIPS = ["................", "..bb.bb.bb.bb...", "..bk.bk.bk.bb...", "..bb.bk.bk.bk...",
         "..cccccccccccc..", "..bk.bb.bb.bk...", "..bk.bk.bk.bb...", "..bb.bk.bb.bk...",
         "..bk.bb.bk.bk...", "..cccccccccccc..", "..bk.bk.bk.bb...", "..bb.bk.bk.bk...",
         "..bk.bk.bb.bb...", "..bb.bb.bb.bb...", "................", "................"]
REMNANT_CORDS = {"remnant_loom": (60, 120, 200), "remnant_thunder": (220, 180, 50),
                 "remnant_ghost": (170, 60, 80), "final_covenant": (230, 100, 30)}


def build(A, D, put, png, lang, sprite):
    for name, (title, text) in LORE.items():
        lang[f"lore.{M}.{name}"] = title
        lang[f"lore.{M}.{name}.text"] = text
    lang.update(WORDS)

    for name, stone, groove, low, high in (("lore_stele", (112, 110, 104), (214, 188, 120), (3, 0, 5), (13, 16, 11)),
                                           ("past_life_stele", (78, 80, 92), (170, 220, 235), (4, 0, 6), (12, 13, 10))):
        png(A / f"textures/block/{name}.png",
            sprite(TABLET, {"k": tuple(v // 2 for v in stone), "s": stone, "g": groove}).crop((0, 0, 16, 16)))
        faces = {side: {"texture": "#stone"} for side in ("north", "south", "east", "west", "up", "down")}
        put(A / f"models/block/{name}.json", {"parent": "minecraft:block/block",
            "textures": {"stone": f"{M}:block/{name}", "particle": f"{M}:block/{name}"},
            "elements": [{"from": list(low), "to": list(high), "faces": faces}]})
        put(A / f"blockstates/{name}.json", {"variants": {"": {"model": f"{M}:block/{name}"}}})

    for name, cord in REMNANT_CORDS.items():
        png(A / f"textures/item/{name}.png",
            sprite(SLIPS, {"b": (196, 170, 112), "k": (92, 70, 44), "c": cord}).crop((0, 0, 16, 16)))
        put(A / f"models/item/{name}.json",
            {"parent": "minecraft:item/generated", "textures": {"layer0": f"{M}:item/{name}"}})

    for name, (chance, biomes) in SITES.items():
        put(D / f"worldgen/configured_feature/{name}.json", {"type": f"{M}:{name}", "config": {}})
        put(D / f"worldgen/placed_feature/{name}.json", {"feature": f"{M}:{name}", "placement": [
            {"type": "minecraft:rarity_filter", "chance": chance}, {"type": "minecraft:in_square"},
            {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"}, {"type": "minecraft:biome"}]})
        put(D / f"neoforge/biome_modifier/{name}.json", {"type": "neoforge:add_features", "biomes": biomes,
                                                          "features": f"{M}:{name}", "step": "surface_structures"})

    def entry(item, weight):
        return {"type": "minecraft:item", "name": item, "weight": weight}

    put(D / "loot_table/chests/battlefield.json", {"type": "minecraft:chest", "pools": [
        {"rolls": 1, "entries": [entry(f"{M}:concealment_talisman", 2), entry(f"{M}:vajra_talisman", 2),
                                 entry(f"{M}:formation_flag", 3), entry(f"{M}:rumor_scroll", 3)]},
        {"rolls": {"type": "minecraft:uniform", "min": 1, "max": 3},
         "entries": [entry("minecraft:iron_nugget", 3), entry("minecraft:arrow", 3), entry(f"{M}:spirit_stone", 1)]}]})
