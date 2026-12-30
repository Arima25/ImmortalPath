"""The mod's sound table: which sounds exist, how loud and how far. gen_assets.py calls build().

The oggs themselves come from gen_audio.py, which needs numpy and ffmpeg and only has to run when a sound changes.
ImmortalSounds.java holds the same ids and ranges; a game test compares the two. Chinese subtitles are in gen_zh.py."""

M = "immortalpath"

# id: (volume, range in blocks, recorded variants, subtitle)
# Loops 0.15-0.28, warnings 0.65-0.85, parries, posture breaks and great blows 0.9-1.0.
SOUNDS = {
    "boss.thunder.ambient": (0.22, 48, 1, "Thunder rolls far off"),
    "boss.thunder.telegraph": (0.75, 48, 1, "Lightning gathers"),
    "boss.thunder.palm": (0.9, 48, 2, "Thunder palm lands"),
    "boss.thunder.pillar": (0.8, 48, 3, "Lightning strikes"),
    "boss.thunder.phase2": (1.0, 64, 1, "A temple bell calls the storm"),
    "boss.thunder.guard_clang": (0.95, 48, 1, "Bronze guard rings"),
    "boss.tiger.ambient": (0.2, 48, 1, "A waterfall and wind chimes"),
    "boss.tiger.combo_hit": (0.85, 40, 3, "Heavy fist lands"),
    "boss.tiger.roar": (0.9, 56, 1, "Azure Tiger roars"),
    "boss.tiger.stomp": (0.9, 48, 2, "Rock shatters"),
    "boss.tiger.phase2": (0.95, 64, 1, "Starlight chimes"),
    "boss.tiger.ultimate": (1.0, 64, 1, "Twin bells split the sky"),
    "boss.ghost.ambient": (0.18, 48, 1, "Wind and a lone pipa"),
    "boss.ghost.pipa_drain": (0.8, 48, 1, "Pipa drinks life"),
    "boss.ghost.summon": (0.85, 48, 1, "Bones answer the pipa"),
    "boss.ghost.phase2_snap": (1.0, 64, 1, "Pipa strings snap"),
    "boss.ghost.sword_dash": (0.85, 48, 2, "Burning blade cuts past"),
    "boss.ghost.ambush_pierce": (1.0, 64, 1, "A blade from behind"),
    "boss.ghost.ultimate": (1.0, 64, 1, "The dead sing before the cleave"),
    "boss.suruhtra.cleave": (0.85, 56, 1, "Great blade grinds and sweeps"),
    "boss.suruhtra.slam": (0.95, 64, 1, "The ground erupts"),
    "boss.suruhtra.magma_wall": (0.8, 48, 1, "Obsidian grinds upward"),
    "boss.suruhtra.phase2": (1.0, 72, 1, "The mountain sounds its horn"),
    "boss.suruhtra.ultimate": (1.0, 80, 1, "Molten detonation"),
    "combat.parry_success": (1.0, 24, 3, "Perfect parry"),
    "combat.posture_break": (1.0, 40, 1, "Posture breaks"),
    "combat.void_step": (0.6, 16, 3, "Void step"),
    "combat.intent_flash": (0.7, 16, 1, "Killing intent"),
    "boss.heart_demon.spawn": (0.95, 32, 1, "Your own heartbeat, outside you"),
    "tribulation.thunder_charge": (0.75, 48, 1, "Heaven's lightning gathers"),
    "tribulation.final_bolt": (1.0, 96, 1, "The last bolt falls"),
    "progression.breakthrough": (0.9, 32, 1, "Breakthrough"),
}


def loop(name):
    return name.endswith(".ambient")


def files(name):
    """boss.thunder.palm -> boss/thunder/palm_1, boss/thunder/palm_2"""
    base, count = name.replace(".", "/"), SOUNDS[name][2]
    return [base] if count == 1 else [f"{base}_{i + 1}" for i in range(count)]


def build(A, put, lang):
    table = {}
    for name, (volume, reach, _, words) in SOUNDS.items():
        subtitle = f"subtitles.{M}.{name}"
        lang[subtitle] = words
        table[name] = {"subtitle": subtitle, "sounds": []}
        for file in files(name):
            entry = {"name": f"{M}:{file}", "volume": volume, "attenuation_distance": reach}
            if loop(name):
                entry["stream"] = True
            table[name]["sounds"].append(entry)
            if not (A / f"sounds/{file}.ogg").exists():
                print(f"gen_sounds.py: sounds/{file}.ogg is missing; run python gen_audio.py {name}")
    put(A / "sounds.json", table)
