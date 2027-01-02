# Handover: Cultivation: Immortal Path

## Pale Lotus and Star-Grave

Pedestals five and six use `immortalpath:pale_lotus` and `immortalpath:star_grave`. The fifth keeps its original enum ordinal. The legacy `mirror_sea` generator remains readable and its talisman still exits. See `docs/final-shores.md` for coordinates and gameplay choices. Run `gen_assets.py` after resource changes. Shared bilingual entries live in `gen_final_shores.py` and Primer pages 53–57 follow Bright Cold pages 50–52. Use fresh chunks to inspect fixed landmarks.


## Ashen Spire

Keep the existing pedestal and dimension ID `immortalpath:ashen_spire`. Muspelheim is the art and mythology reference. See `docs/muspelheim.md` for the fight cards. Follow the road north from the landing to the Castle of Surtr. The ten seals advance for the whole world, from Varmr to Logi. Surtr remains absent. Test terrain changes in fresh chunks as the castle has fixed coordinates.

The integrated client check exercised entry, Ember-Grudge, all ten court transitions and the return route using scripted kills. Combat balance still needs human playtesting.


Read this with `CLAUDE.md` (the rules) before working. This file records what exists, why, and what is wrong.
**Keep it current:** when a system, a decision or a known issue changes, change it here in the same piece of work.

## Beast-Star Current (2027-01-02)

The Beast-Star pedestal on the Flying Immortal Platform opens the existing immortalpath:beast_star_current destination. The stone totem is at (0, 173, 0). The west vines descend to the roots. Void-Step in the column near (10, −6) rises through the canopy. A mineral pool lies at (0, 52, 117). At (144, 124, −120), use the central totem empty-handed to challenge a Crag-Tyrant in a clear Bone Ring.

BeastStarDimension and BeastStarTrees write one column at a time in the shared shore generator. Only Beast-Star has 320 levels. The original fixed biome key remains available for saved worlds. Existing terrain stays in place, with a safe-floor check on arrival. Test terrain changes on fresh chunks.

BeastStarQualification weights tiers by habitat. A uniform 5-block sample of a 480-block region over all ten rolls gives 9.76% young, 78.70% hunters and 11.54% elders. Sight lines, movement, encounter caps and terrain affect encounters in play. BeastStarEntities controls combat and spawns. BeastStarClient handles sky, wind, fog and Sense. BeastStarModels draws the nine kinds. See docs/beast-star.md for fight cues.

BodyRefinement persists up to 12 stages and eight traits through Cultivation.CODEC and regression. Hover the stage on the character sheet. Use raw blood in a spring or fire blood, sap and crystal in the Pill Furnace for higher yield. The first resonant arrival grants 24,000 ticks of resistance and absorption. Primer pages 40–44 cover these rules. Rebuild assets with python gen_assets.py and the four original sound effects with python gen_audio.py star.

The temporary client review world and preview code were removed. The review verified arrival, lift movement, the return talisman, and views of all four zones. It used staged creatures for screenshots. Full survival balancing against every beast remains a playtesting task.

## Where things stand (2027-01-02)

**The Bright Cold Realm has its veins, tribes and outposts** (2027-01-02): Dragon Vein territories, Heaven, Earth and Heart
Tribe standing, the Heaven-Earth Palace with its Ascender Inspection, five seats, and border skirmishes. 227 game tests.
Nothing fought or traded by hand. See "The three tribes".

**The Sealed Celestial is built** (2026-12-31): Venerable Qing Xu, the hidden boss of the Chaos Rim's frozen mirror, with ten
great arts in three phases, a land that puts itself back, and a ladder of nineteen realms. 187 game tests; every spell looked at in a
real client by a temporary harness (since deleted), not fought through by hand. See "The Sealed Celestial".

**The Bright Cold Realm's land, sky and landmarks are built** (2026-12-31): the shape and look only, no factions, people or
beasts. 171 game tests; every zone looked at in a real client by a temporary harness (since deleted). See "The Bright Cold Realm".

**The crossing is built** (2026-12-31): the Replicated Nether Crossing Ship, the Interdimensional Void Passage, Surtr's
chase, the Realm Fork and five new shores. 166 game tests passed then; seen in a real client with a temporary harness (since
deleted). See "The crossing".

**The combat sounds are built and merged with the work below** (2026-12-30), 127 game tests passing. See "Sound". Nobody
has judged the mix by ear yet.

**The cave abode, readiness pips and two-player fixes are built** (2026-12-30), 124 game tests passing. See "Cave
abode, readiness pips and two players". Seen in a real client with a temporary harness (since deleted): the cave, its
five markers, the sparring post's white and red warnings, and the pips at GUI scale 2 and 4.

**The mortal story arc and environmental lore are built** (2026-12-30), 119 game tests passing. See "Story and lore".

**The mortal loop, the tribulation, and the four path systems are built** (2026-12-30). The mod builds and all 112 game
tests pass. Looked at in a real client with a temporary harness (since deleted): herbs, the furnace, spirit stone ore,
talisman and disk icons, array beams and the illusion mist, the sense pulse and its outlines, intent lines, the own
swing ribbon (faint), the tribulation sky, warning circles and lightning, the mirror, the Dao screen, and the Character
and Standing screens. Nothing has been played by hand. See the two sections under "Systems".

**Sects, wanderers and karma are built** (2026-12-30). The mod built and all 98 game tests passed then. Seen in a real
client with a temporary harness (since deleted): the four wanderers, the rogue's trade window, the new items, primer
pages 19-21, the heart demon mirror standing and rising, and the Standing and character screens at 320x240. Nothing
here has been played by hand; see "Known issues and unchecked".

**Suruhtra, the gate's guard, is built.** The mod builds, all 77 game tests pass, and his model, bars, attack
effects, ash sky, stagger, death, greatsword art and items were looked at in a real client with a temporary harness
(since deleted). The harness held the camera off as a spectator, so the fight has not been played by hand.

**The White Bone Ghost Devil is built.** The mod builds, all 71 game tests pass, and her three lives, the weapon
theft and return, and both pipa forms were looked at in a real client with a temporary harness (since deleted).

The harness ran with a resistance effect, so her balance has not been felt by a player.

**Three great sects have compounds** (`SectCourt` / `SectCourtClient`, one code path, `SectCourt.Kind`).
Pieces come from `gen_thunder_court.py` and `gen_loom_court.py` (the latter imports the former's `Piece`); the piece
corners in `SectCourt.layout` must match the scripts'. Design: `docs/superpowers/specs/2026-12-29-gilded-thunder-court-design.md`.
- A custom structure type (not Jigsaw) reads the ground and adds stair flights until they meet it (at most 12).
- The heart block in the arena floor posts the disciples, sets the master in place once per compound, and guards the
  arena from breaking and explosions while he lives.
- Uninvited, the master opens the bout when you step onto the floor; invited, only when struck. A blow on him or a
  disciple ends the welcome, even the harmless first one. Invitation: 10% drop from that sect's disciples.
- The small sect compounds of these three sects now call out disciples only.
- **Ghost Valley** (`/immortalpath buildsect ghostcourt`, `gen_ghost_valley.py`, `GhostValley` for the horror blocks):
  not floating. It digs its own chasm and raises its own cliffs in dark forest, swamp, mangrove or taiga lowland
  (floor Y 64-95). The generator lays out the whole valley and cuts it into non-overlapping pieces; `CUTS` must match
  `SectCourt.layout`. A stair climbs to the gate in the south cliff, then descends to the bridge.
  - The heart block is `revival_altar_anchor`. The Ghost Devil waits on it and saves it in her NBT under the same
    name; she is leashed to it, returns to waiting on reset, her fake-death mist rises from it (much taller there), and
    her summons rise at `SectCourt.summonPoint` (ten, along the ribs).
  - Floor, altar and ribs are protected from breaking, explosions and block-eating mobs while she lives.
  - Bone Invitation: 10% from Ghost Valley disciples. No rematch item (none was asked for).
  - Client only: closing fog, chasm mist, altar rune rings, black flame (seen only from outside the ribs), red eyes
    on the cliffs, soul lights, and a pale figure that fades when approached.
  - Seen in a real client: flat world, a normal world (dark forest by a swamp), the summon wave and the revival. Not
    checked: a hand-played fight, sounds by ear, lag when the 115x115 valley generates, other terrain.
- Thunder (`/immortalpath buildsect thundercourt`, Y 150-230): Thunder Lord Kang waits on his throne; four spires.
  No respawn item.
- Loom (`/immortalpath buildsect loomcourt`, Y 100-150): winding stair with landings, gatehouse, waterfall bridge,
  Bagua platform with five element pillars, training yard, master's hall. Lan Zhen waits at the centre. An Azure
  Challenge Token (Azure Invitation, gold block, diamond) used on the heart block calls him back once slain. Water
  is stained glass, sea lanterns and a client-drawn fall; mist by day, starlight by night.
- Tests are in `ThunderCourtTests` (all three courts).
- **Not checked:** natural generation in mountain terrain (rarity, how the stairs meet slopes), sounds by ear, a
  hand-played fight in either arena, multiplayer, Epic Fight. Disciples chase uninvited players into the arena and
  join the fight.

**Natural generation** (checked in a normal world on 2026-12-30): the three great courts are structures
(`/locate structure immortalpath:thunder_court`, `loom_court`, `ghost_court`). Thunder Court was 3000-5800 blocks out,
because only mountain peaks allowed it; it now also takes snowy and badlands country at spacing 32, about 1400-2200
blocks out. Its `/locate` can take 15 seconds. Every other sect has a small walled court as a biome feature
(`<sect>_compound`, rarity in `gen_foes.py`): Cerulean Loom, Gilded Thunder, Hollow Lantern, Ghost Valley, and now
Cinder Gate (plains and savanna), Frost Lotus (snowy) and Iron Mountain (hills and badlands). Features cannot be
located with a command. Only newly explored chunks get any of these.

**Beginner's guide** (`Guide`, pages in `gen_guide.py`): the Wanderer's Primer is given once to each player on first
join (existing worlds too, on their next login) and can be rebound from a book and a wooden rod. It opens with its own
packet because vanilla's `openItemGui` only answers to the vanilla written book. **It describes progression in words:
update its pages whenever realms, breakthroughs, seals, recipes or the way to the isle change.** `Guide.PAGES` must
match the script; a page holds 14 lines.

## The road to Ultimate Pinnacle

Beyond the gauge, insight and an elder's seal, any seal that would open Pinnacle also asks (`Progression.SealItem`):

- one weapon art at mastery 5 (any of sword, spear, bow, fan/umbrella);
- alchemy level 5;
- the master of the Thunder Court, Loom Pavilion or Ghost Valley defeated in this life. Everyone who drew blood gets
  the credit. It resets on regression; mastery, trials and alchemy do not.

Mastery and alchemy share one curve (`Mastery.XP`: 25, 65, 130, 235, 405 ... 4655), each step about 1.6 times the
last. Alchemy XP comes only from crafting (qi 5, mending 4, venom paste 4, antidote 7, marrow 12).

**Weapon trial** (`WeaponTrial`): a weapon's XP stops at 405 and its level at 4 until the trial. It opens with that
weapon's first blow on an unhurt elite: a mod mini boss or elder, or the `immortalpath:trial_elite` tag (ravager,
evoker, piglin brute, elder guardian, wither, warden). It breaks on changing either hand, using the off hand,
casting any art but the weapon's own or the Void-Step, anything else wounding the foe, death, or going 48 blocks
off. The weapon's bleeding, burning and venom still count.

Saves from before the steeper curve keep their XP but show lower levels, stopping at 4 until the trial.

## Sound

`ImmortalSounds` (32 events, server) / `ImmortalSoundsClient`. Every recording is synthesised by `gen_audio.py`: no
samples, so nothing to license.

- **Table:** `gen_sounds.py` holds each sound's volume, range, variants and subtitle, and writes `sounds.json`. Play at
  volume 1: the mix lives only there. `ImmortalSounds` repeats id and range; `SoundTests` compares the two and reads
  every ogg's header (Vorbis, 44.1 kHz, mono; the three ambient loops are stereo).
- **Changing one:** `python gen_audio.py boss.ghost` renders those whose name starts so (numpy and an ffmpeg with
  libvorbis, on the PATH or named by `FFMPEG`), then `python gen_assets.py`. `gen_assets.py` alone needs neither.
- **Blows inside a recording:** some hold the wind-up and the hit (`MARKS` in `gen_audio.py`). They start with the
  attack through `windup`, and `hush` stops them when it is broken off, by posture, reset or Suruhtra's leap. **If a
  wind-up's ticks change, change the mark too.** The phase changes, the ambush (8 ticks early) and Suruhtra's
  detonation (4 ticks early) work the same way.
- **No spam:** each source has its own least gap per sound. Repeated blows wander in pitch by up to 8%; timed ones by
  3% or not at all, or the hit would drift off its tick.
- **Loops:** client only, one a kind, fading over 48 blocks round a living Kang, Lan Zhen or Ghost Devil. They fall
  silent as a phase change or the ambush opens.
- **Lost files:** one warning at resource load names them all, and a vanilla sound stands in.
- The red-intent chime sounds only where the red line is drawn: Three Flowers and up, Intent Sight on.
- Moves without a sound of their own (blinks, tethers, spears, grab, lotus, meteor crescents) keep vanilla sounds.
- Kang's opening rains a bolt every four ticks; only every other one is heard.
- **Checked** (2026-12-30, scripted fight in a real client, all 122 game tests of the time passing): all 32 started from the game's
  own code or were played directly, wind-ups stopped on a posture break, and hidden files fell back to vanilla.
  **Not checked:** the mix by ear, a hand-played fight (a real parry and Void Step included), multiplayer, and Epic
  Fight's own combat sounds on top.

## Systems

Java is in `src/main/java/com/immortalpath/`. A pair is `Feature` (rules, server) and `FeatureClient` (input, drawing).

### Player and progression
| File | What it does |
| --- | --- |
| `Cultivation` | All saved player state, as a data attachment. |
| `RealmTier` | Nineteen realms, Mortal to Governing Immortal, and what each grants. Everything past Qi Condensation is by command only. |
| `Progression` (+Client) | Comprehension gauge, bottlenecks, combat insight, breakthroughs, scrolls and seals. |
| `Regression` | Death returns the player to the start with arts kept, and buries their items in a grave. |
| `Artifact` | Stillwater Pendant: soul-bound relic with its own cave abode. |
| `HollowEdge` | Great killing force for a mortal at the price of never awakening. Lost on regression. |
| `Mastery` | Weapon arts grow with use on a steep curve; level 5 is behind the weapon trial. |
| `WeaponTrial` | Fell an elite with one weapon and nothing else to open mastery 5. |
| `Alchemy` | Alchemy level, taught by refining pills and venom paste. |

### Arts, combat and input
| File | What it does |
| --- | --- |
| `Skills`, `Loadout`, `CharacterScreen` | The arts, what is equipped on which key, and the sheet (I key). |
| `Guard` (+Client) | Roll (X) and parry (the mod's own key, right mouse by default; tap with a weapon). Unparryable blows go through `Guard.unblockable`. |
| `VoidStep` (+Client) | Qinggong dash with charges, predicted on the client. |
| `VoidEclipse` (+Client) | The signature art. Destroys terrain on purpose, with protections. |
| `Arsenal` | Weapons (with the dual-form `SpiritPipa`), afflictions, throwing weapons. |
| `Seals`, `SoulBanner` | Placed array formations; a banner that keeps souls and grows a heart demon. |

### Enemies and fights
| File | What it does |
| --- | --- |
| `Foes`, `MortalSectNpc` | Bandits, sect disciples and elders, sect gates. |
| `Moves` | Move sets for most bosses and mini bosses (white mark parry, red mark avoid). |
| `Threat` | Each enemy's realm and rank; from below it hits far harder. |
| `Choreo` (+Client) | Body poses and weapon trails for champions. |
| `Beasts`, `IsleBeasts`, `BeastModels`, `Demons`, `Wild` | Spirit beasts, the isle's great beasts, the demonic path, the wilds (herbs, pills, poison). |
| `ThunderLord` (+Client) | Thunder Lord Kang: own class, two bars, not a `Moves` set. |
| `AzureTiger` (+Client) | Lan Zhen, the Azure Tiger: own class, two bars and posture. |
| `GhostDevil` (+Client, `GhostDevilModel`) | White Bone Ghost Devil: three lives (pipa, fire sword, bone devil), theft and posture. |
| `GhostHorde` | Her summons: registry pools, blacklist, team, no loot, no friendly fire. |
| `Suruhtra` (+Client, `SuruhtraModel`) | The fire giant before the Ascension Gate: own class, two bars, posture, sculpted model. Also the greatsword's art. |

### World and plumbing
| File | What it does |
| --- | --- |
| `SectContent` | Cinder Gate Sect, spirit stele, manuals, sect gate block. |
| `SectCompounds` | Walled courts for the great sects in the mortal world. `/immortalpath buildsect`. |
| `SkyIsle` (+Client), `Ascension` | Sky realm generated from position, and the Ascension Gate. |
| `Network`, `ImmortalPath`, `Client` | Payload registration, mod setup, renderers and keys. |
| `Tests` | Game tests. |
| `gen_assets.py`, `gen_arsenal.py`, `gen_foes.py`, `gen_suruhtra.py` | Every model, texture, recipe, loot table and lang line. Edit these, never the output. |

`build.mjs`, `render.mjs`, `shots/`, `dist/`, `shot-list.md` belong to an earlier cinematic concept, not the mod.

**Recipes use shared `c:` tags** so other mods' materials work. `recipe()` in `gen_assets.py` swaps vanilla items for
tags through its `SHARED` table; a recipe written with `put()` directly must name the tag itself. The game test
`recipesUseSharedTags` catches exact items. Not yet tried with another mod's materials installed.

### Sects, wanderers and karma (2026-12-30)
Design: `docs/superpowers/specs/2026-12-30-sects-wanderers-karma-design.md`.
| File | What it does |
| --- | --- |
| `Social` | The saved state (`Cultivation.social`): karma, sect, reputation, rumors, errand, bounty, pending realm. |
| `SectReputation` | Pledging with a Sect Token, ranks, rivals, betrayal, compound households, rest and rank perks. |
| `Folk` | Compound elders and the three wanderers; trade in spirit stones through the vanilla trade window. |
| `Wanderers` | Encounters, errands, rumors, the court search, Wayfinder Talisman, bandage and pills. |
| `Karma` | What moves karma, what each path changes, righteous hunts and their drops. |
| `HeartDemon` | The mirror that holds a breakthrough, and the Clear-Heart Pill. Moves: `heart_mirror` in `Moves`. |
| `StandingScreen` | The page off the character screen. No new HUD. |
| `FactionTests`, `gen_factions.py` | Game tests; items, recipes, skins, spirit stone drops and English text. |

- **Spirit stones** are the money for herbs and cultivation goods (owner's decision).
- **Your own sect's master can still be challenged** (owner's decision). Gate challengers are tagged `ip_duel` and cost
  no reputation or karma.
- Compound courts stood empty, so a household (an elder and three disciples) is now called out when a player is near.
- Joining takes a Sect Token, bought from an elder with spirit stones or herbs. The spec's 15-second survival trial
  was not built.
- Ranks: Enemy below -200, Outer from 100, Inner 350, Core 700. Betrayal sets -300 and a 6000-tick bounty.
- Karma is -1000 to 1000; 250 either way is a path. It is lost on regression, as are pledge and reputation.
- The heart demon rises at 50 on the banner's meter (70 if righteous) on any mortal breakthrough; never in peaceful.
- Rumors try one court placement candidate a tick, so a search never freezes the server.

### Cave abode, readiness pips and two players (2026-12-30)

| File | What it does |
| --- | --- |
| `SparringPost` | Straw post: never dies, never takes a player's last hearts, teaches nothing. |
| `ReadinessPips`, `CultivationHudOverlay` | What is active or armed, and the small pips under the qi bar. |
| `AbodeTests` | Tests for this section. |

- **The abode** is a walled cave, radius 13, open to the sky at the middle. It only fills air, so an older abode is
  furnished on its next visit without losing what was built (second bedrock mark under the centre).
- **Markers**, one per element: anvil (north), bonsai (east), water (south-east), campfire (south-west), packed mud
  (west). Packed mud counts as Earth only inside the abode. **This makes the Five Energies rite easy for anyone with
  the pendant**: three of the five can be attuned at home.
- **Sparring post:** one is given on the first visit; more are crafted (hay block, two sticks); three at most, only
  inside. Right-click starts or stops it, sneak-right-click picks it up. It alternates a white and a red blow every
  2.5 s with a 1 s wind-up. It gives no insight, mastery or siphon.
- Meditating inside restores qi or stamina half as fast again, plus 1. A righteous hunt's clock stands still inside.
- Furnace and formation flags already worked there; nothing was changed for them.
- **Pips:** substitute paper (dim while recharging), concealment, honed blade with hits left, bone-refining,
  clear-heart and swift-breath. Nothing else (ember vein, steady hand and lightning ward show none).
- **Weapon theft:** the Ghost Devil remembers every player she has robbed and pays all of them back. A broken
  posture now returns weapons in any life where it can break, not only the third.
- **Heart demon:** attacks its own player; another within 4 blocks draws it while the owner is over 6 away. Its arts
  hit bystanders. Others can wound it but not finish it while the owner is within 48. With the owner gone it turns on
  the nearest player within 24, or vanishes; killing it then gives nothing.
- **Skies:** tribulation, boss and valley fog were already per viewer and time out. The valley fog is now also tied
  to its world, and of two valleys the nearer one wins.

### Mortal loop, tribulation and heart demon mirror (2026-12-30)

| File | What it does |
| --- | --- |
| `MortalWares` | Four herbs, their pills and buffs, beast marrow, spirit ink, whetstone and oil, two plain talismans. |
| `PillFurnace` | Brazier that refines any alchemy recipe in 160 ticks: a quarter more alchemy XP, chance of a pure grade. |
| `ElementalRite` | Crouch still by the elements for 5 s; three of five are needed before the Five Energies seal works. |
| `RematchTokens` | Thunder and Bone challenge tokens call a slain court master back (the Loom's already existed). |
| `Tribulation` (+Client) | Four waves in a Bagua ring between Ultimate Pinnacle and Qi Condensation. |
| `HeartDemon`, `HeartDemonEntity` (+Client) | The mirror: copies of the player's gear, moves from their learned arts. |
| `TrialTests`, `gen_trials.py` | Tests; assets, recipes, herb patches and text. |

- **Qi Condensation now comes only through the tribulation.** Meditation at the Pinnacle bottleneck and the Ascension
  Gate both start it; neither grants the realm directly. It needs open sky. Failing costs nothing but the attempt
  (a stele is spent only on success).
- Leaving the ring stops the count and draws extra bolts. Wave 3 is the mirror. Meeting the last bolt with a roll,
  step or parry gives Dao Heart Tempered. Heaven's damage ignores armour; a Lightning Ward talisman takes 25% off.
- **The mirror breaks blocks and starts fire** (owner's request), at most 80 blocks, with the Eclipse's protections.
  Gamerule `immortalpathMirrorGriefing`, on by default. Its copied gear never drops.
- Herbs grow in wild patches. Beast marrow also drops from cinder boars, mire widows and crag apes.

### Intent, foundation, sense, Dao path, talismans and arrays (2026-12-30)

| File | What it does |
| --- | --- |
| `Intent` (+Client) | From Three Flowers: lines showing where a blow is going (white thin = parry, red thick = dodge), blue trail on your own swings. Toggle on the Standing screen. |
| `Foundation` | The "Mortal Base" to players. Low/Mid/High/Peak (+0/10/22/35% qi, regen, Eclipse reach and damage), locked on entering Qi Condensation. |
| `SpiritualSense` (+Client) | Key Y. 24 blocks at Five Energies, 48 at Qi Condensation; 6 qi, 8 s cooldown. Also registers spirit stone ore. |
| `DaoPath`, `DaoPathScreen` | Heaven, Earth or Heart, one per life, chosen on three cards. |
| `Talismans` | Five talismans in three grades, paper and brush; strength grows with Inscription level. |
| `Formations` (+Client) | 3-5 flags within 18 blocks and a disk: Spirit-Gathering, Suppressing, Killing or Illusion. Fed with spirit stones. |
| `PathTests`, `gen_path.py` | Tests; assets, recipes, ore worldgen, text and primer pages 25-27. |

- Foundation points: one per weapon class at mastery 5, two each for alchemy 5 and all five rites, one per court
  master defeated, one for a tribulation passed with no earlier failure, one for a tempered Dao Heart. Grades at 3/6/9.
  The saved state is `Social.way`.
- Heaven: arrays and talismans 30% stronger, wider sense, -10% melee. Earth: knockback resistance, +4 health, stronger
  Eclipse shockwave, Void-Step recharges 10% slower. Heart: +15% weapon art damage, faster tempo, wider parry, more
  heart demon tension. The spec's Earth posture bonus became knockback resistance only, since players have no posture.
- Concealment is full invisibility (not semi-transparent); bosses see through it. The substitute's decoy is particles.
- Spirit stone ore is a second source of the currency (two veins of 3 per chunk, Y -48 to 24, iron pickaxe); the
  owner chose to keep it.
- **Hunting Star** (`HuntingStar` / `HuntingStarClient`, owner's request): the art waits 30 s for the next shot from a
  bow, which does 3x damage with knockback, with a star burst at release, a light trail and a burst where it lands.
  It used to look like nothing happened (5 s window, a few sparks).
- Arrays: two per player, counted among loaded chunks only. Offensive ones are refused in a court arena while its
  master is at peace. Breaking any flag shatters the array. The older three-plate `Seals` are kept as cheap arrays.
- `META-INF/accesstransformer.cfg` opens `Entity.setSharedFlag` for the sense outlines.

### Qi-Logic and herb arrays

See [the wiring and farming guide](docs/qi-logic.md) for block controls, recipes and a working pill line.
The Wanderer's Primer covers the basics on pages 29–32.

- `QiSignal` caches pressure in block states. Scheduled updates propagate to immediate neighbors and linked flags.
  Each passive hop attenuates, including wireless links. Relay and comparator redstone ports are directional.
- `Formations.Core` indexes peers from loaded chunk block entities. A stone-only array keeps its old power until
  wired. Circuit control persists until dismantled. At zero pressure the array pauses and stops consuming fuel.
- `SpiritHerb` preserves the six flower IDs and their existing items. Wild and legacy states default to ripe.
  Field sampling occurs at growth and harvest. `SpiritSoil` stores purity and crop history. A cutting is retained
  on picking. Mining drops it along with the ripe crop. No new player attachment fields are needed.
- `PillFurnace` keeps its four ingredient slots, adds fuel and output, and persists batch indices. The automatic
  path starts on inventory changes. Manual firing keeps personal XP and drops the pill. Pure herbs guarantee
  a pure pill and give the refiner three more XP. Automated batches give no XP.
- `gen_assets.py` runs `gen_qi.py`. Update the English and Chinese text together. `QiTests` exercises the network,
  soil, court truce, projector, furnace and redstone bridge. The temporary client preview checked wire routing,
  arrow glyphs, a 3D flag link and four growth stages with Epic Fight installed. Multiplayer remains unchecked.

### Tea-Dao and courtyard building (2026-12-30)

See [the player guide](docs/tea-dao.md), [pill effects](docs/pills.md) and Wanderer's Primer page 33.
The offline build and 146 GameTests passed with Epic Fight 21.18.0. Seven tests live in `TeaTests`.

- This checkout lacked `MortalFarming`, `CourtyardBlocks` and `HomesteadData`. They provide wild leaf,
  materials, water collection, eaves, aqueducts and rest zones. Manor plaques are shared rest spots.
- `WuxiaDecor` and `WuxiaClient` handle the kit, lighting and particles. Wooden Dummy uses the existing sparring
  entity and estimates posture from damage. `gen_assets.py` calls `gen_wuxia.py` for assets and bilingual text.
- `TeaDao` owns the fourteen blends. Append new enum entries to preserve discovery and first-taste bits.
  `Cultivation.tea` is optional on load. Regression retains both masks and clears the active infusion.
  The base leaf counts as Wood for the three-element blend. Never generate kettle recipes for the crafting book.
- `TeaStoveBlock` saves inputs, brewer, steep time and grade. Qi signals carry no element, so sustained 1-5
  pressure supplies gentle heat. `TeaSetBlock` saves the poured tea and tracks the cups in block state.
  Seat entities are temporary. Friendly Folk receive the closest ordinary status effect.
- Checked the pavilion and discovery ledger in the real client. Human multiplayer, audio balance and the
  Simplified Chinese screen layout still need a playthrough. The two-seat GameTest uses simulated players.

### Story and lore (2026-12-30)
Design and all tablet text: `docs/superpowers/specs/2026-12-30-mortal-story-arc-design.md`.

| File | What it does |
| --- | --- |
| `StoryArc` | Chapters 0-5 (checked once a second), the Chronicle entries, reading, covenant fragment drops. |
| `LoreSites` (+ `LoreClient`) | Lore stele, five small places, court tablets, the parchment screen and the Chronicle screen. |
| `PastLifeEcho` | The stele left beside each grave, and great foes' deja-vu lines. |
| `StoryTests`, `gen_story.py` | Tests; assets, worldgen, chest loot and English text (Chinese in `gen_zh.py`). |

- State is `Cultivation.story`. Chapter and foes met in this life reset on regression; read entries, foes remembered
  and foes that have killed the soul are kept. `StoryArc.Entry` is saved as bits: append only, 32 at most (19 used).
- **Chapter 5 is reaching the Realm Fork, past the Ascension Gate and the Void.** The isle itself is reached
  earlier, at Pinnacle, by talisman.
- A tablet teaches (15 training, 1 insight at a bottleneck) once per entry for good, so regression cannot farm it.
- Court tablets are placed when a court first posts its guards, and in newly generated small Loom, Thunder and Ghost
  courts. Sites appear only in newly explored chunks.
- Choices not in the owner's spec: Kang's echo line, a wanderer's camp site (for "wanderer campfires"), and the text
  combining the Heaven-Severing War with something left below the mortal world, which is never named.
- Not built: lore lines in wanderers' own dialogue.

### The crossing (2026-12-31)

| Class | What it does |
| --- | --- |
| `Shipwright` | Materials, iron bamboo shoots, the Shipwright's Cradle, and the sealed vault under the gate's avenue with the Void-Heart. |
| `CrossingShip` (+Client) | The ship: item, entity, and the unseen `ship_timber` blocks that are its deck. |
| `AscensionPassage`, `AscensionVoidClient` | The voyage: stages, storm, ward, looking down, the swallower, death without a ship; sky, effects, ward gauge. |
| `VoidCreatures` (+Client) | Scout, leech, manta, watcher, and the tribulation that bursts them. |
| `SurtrChase` (+Client) | The rip, the hand (palm, rake, embers, and the grasp of the whole ship) and the barrier. |
| `RealmFork` (+Client), `ImmortalShores` | The platform, six gates and their blessings; the generator for the void, the fork and five shores. |
| `Sculpt` | Client helper that records tinted solids and light as quads. The ship, creatures and hand are made with it. |
| `PassageTests`, `gen_passage.py` | Tests; assets, dimensions, biomes, recipes, English and Chinese text. |

- **Way through:** gate, then tribulation, then Qi Condensation. Touch the gate again with a deployed ship: Departure,
  Swarm, Leeches, Abyss, Watchers, Swallowed, Rip, Chase, Barrier, then the fork. About five minutes. There is no skip.
- **Without a ship** anyone below Nirvana Shatterer dies in half a second, past armour, totems and Guard
  (`void_crush`; `collapse` finishes whatever still stood in the way). It is an ordinary death, so regression follows.
- **`NIRVANA_SHATTERER` has no way to be reached in play yet**, only `/immortalpath realm`.
- **The ship** takes 16 timber, 4 sails, 8 plates, 4 flags, 16 ink wire, 16 spirit stones and the heart, with four logs
  on the diagonals. The core and the ship have no recipe on purpose. A plate is fired in the pill furnace, which holds
  four ingredients, so ash and residue are first joined as Warding Flux.
- **The heart** needs one great master felled in this life, one Sect Remnant read, and Suruhtra slain. One for each
  crossing: casting off, a new life, or three days frees the next.
- **Ward:** cracks at 60 and 30, gone at 0; then 4.5% of health a second, less for Earth and Heaven paths and
  lightning wards. Arriving above 50, or a Peak Mortal Base, opens the Star-Grave.
- **State** is `Cultivation.passage`. Logging out resumes at the start of the wave (from Rip on, at Rip). Each party
  sails its own stretch of the void, 1024 blocks from the next.
- Graves and steles of those who die in the void or the fork are placed where they last left the mortal world.
- **Shores:** Bright Cold is a dimension of its own (see "The Bright Cold Realm"). Ghost-Blood now has a continuous landscape and its own roster. The remaining four shores are islands peopled with existing mobs. There are no
  fire giants yet: in the Scorched Furnace, whoever slew Suruhtra is hunted by ember disciples instead.
- The hand's size is `SurtrChaseClient.G` (3; wrist to claw is about twice the ship's length). The closed pose is `GRIP_WRIST`,
  `GRIP_KNUCKLE` and `closed()`, fitted to the masts and the port rail: refit them if the ship or `G` changes.
- The grasp is the chase's fourth blow: 44 ticks to close, then 7 swings at the port rail (3 more per extra player) open it.
  It costs the ship 4 on closing, 1 every 30 ticks, and 14 if nobody frees it within 140 ticks. Not yet fought by hand.
- Surtr's line is `void.immortalpath.surtr_roar`; change it in `gen_passage.py`.
- The test server has no mod dimensions, so tests sail through their own level at any height. A test that needs a server
  player to be hurt must tick them 61 times and clear `abilities.invulnerable` first.
- **Unchecked:** two or more real players (boarding together, splitting up at the fork), fighting the creatures by hand
  and with Epic Fight, balance and length of the crossing, all twelve sounds by ear, logging out mid-crossing in a real
  client, building the ship by hand from raw materials, beasts on the new shores over time, Chinese text on screen.

### The Ghost-Blood Rift (2026-12-31)

The existing Realm Fork gate and talisman still lead to the same dimension and arrival. The crossing cannot be skipped.
New chunks use the burial landscape. Already saved chunks retain their terrain, including any old landing without shelter.
The first covered pavilion looks north across a rib bridge to a shrine. The single sky eye brightens in daylight.

- ImmortalShores.Land.GHOST_BLOOD delegates columns to GhostBloodDimension. GhostBloodBlocks includes
  the tracking nodes and spirit blood. GhostBloodClient draws the vault, haze, wisps and warning. GhostBloodModels
  builds bodies using the passage's Sculpt atlas. gen_rift.py draws the sky and blocks. Dimension data stays in gen_passage.py.
- MadnessSystem uses the saved banner tension and transient visit timers. Ambient strain rises every 40 ticks by day
  and 100 at night. Fork affinity quarters it. Clear-Heart Pills and calming teas protect the mind. Concealment or a
  fueled Clear-Heart array also prevents the 72-tick open-sky hit. The array disk uses polished andesite, a spirit stone,
  a Clear-Heart Pill and a Moon Lotus. Blood rain weakens ordinary food. Spirit rice is edible.
- GhostBloodTraps, GhostBloodNPCs and GhostBloodEntities handle shrine ambushes, false offers and the six hunters.
  See docs/ghost-blood-rift.md. Eight tests in GhostBloodTests. Checked the gate, sheltered arrival, open sky,
  shrine inhabitants, day/night view and return in a fresh client world with Epic Fight. Multiplayer, the sound mix and a
  complete survival run through the gauntlet are unverified.

### The Bright Cold Realm (2026-12-31)

`immortalpath:bright_cold`, reached by its gate on the Realm Fork. Y -64 to 320, day and night. No natural mob spawns; its people are raised
at posts (see "The three tribes").

| Class | What it does |
| --- | --- |
| `BrightColdDimension` | Zones, heights, blocks, biome source, generator, the six blocks, and the rescue from the rim. |
| `BrightColdLandmarks` | Sword, dragons, court, bridges, pagodas, ruins, sunken courtyards, mirror sanctuaries. |
| `BrightColdClient` | Sky, array, storm wall, cloud sea, sword light, motes, mist, fog, and the cold tint on the light map. |
| `BrightColdVista` | Everything past the loaded chunks, out to the storm, as one coarse mesh made on another thread. |
| `BrightColdTests` | Registration, stable land against rim, arrival, rescue, landmarks. |
| `gen_bright_cold.py` | Textures, models, loot, tags, dimension files, five biomes, EN and ZH words. |

- **Shape is a function of position, not of the seed:** the land is the same in every world. Change it in
  `Ground`, `Column` or `BrightColdLandmarks`; the far view reads the same functions. Chunks already made keep their old shape.
- **Zones:** spire peaks round (0, 206, 18); the sword rift to the north, sword at (13, -1150); dragon ridges south and east;
  temple abyss under the clouds (Y 85 to 110); past 1800 blocks, the chaos rim.
- **Falling out of the rim** puts the player on the nearest stable edge for 6 damage. It does not kill.
- **Sky Isle is unchanged:** it still holds the Ascension Gate and is reached by talisman. Only the fork's gate moved here.
- **The far view** is drawn with the sky under a 6000-block projection, and its depth is cleared afterwards. Fog is shared by
  near and far, so there is no seam. Shader packs that replace the sky will probably drop it.
- The marble floors are calcite, not quartz: quartz reads as cream here.
- **Drawing a buffer turns the depth test off.** `BrightColdClient` turns it on again before the cloud sea; without that the cloud
  is painted over the ground near the camera.
- **Not checked:** walking it in survival, multiplayer, shader packs, Fabulous graphics, render distances other than 12, rain,
  Chinese text on screen.

### The three tribes (2027-01-02)

| Class | What it does |
| --- | --- |
| `DragonVeinZone` | The three veins, regen and array factors, the storm's penalty, border notice, gravity pockets, herb mutation. |
| `BrightColdFactions` | Standing (saved as `tribes`), inspection, might, elders' offers, items, Dragon-Vein forging. |
| `BrightColdFolk` / `BrightColdFolkClient` | The people: 12 races, 8 roles, talk, trade, drops; skins, horns, wings, boughs. |
| `BrightColdOutposts` | Palace, five seats, lanterns, stele, beacons, who stands where, skirmishes. |
| `BrightColdClient` | Sky tint per vein, border wisps and crossing ring, drifting motes, beacon beams, pockets, camera lean. |
| `BrightColdTribeTests` | Boundary rules, vein change, separate standing, inspection, people, palace and seats. |
| `gen_bright_tribes.py` | Skins, three blocks, seven items, EN and ZH. Primer pages 50 to 52 are in `gen_guide.py`. |

- **Veins:** Heaven holds the centre, north and west (celestial, regen x1.5, arrays x1.25); Earth the south and east dragon
  ridges (beast-blood, x1.25, Earth path x1.5); past 1800 is the Chaos Realm (regen x0.35, arrays x0.7).
- **Chaos penalty:** elemental arts (lightning, celestial, root art, Qi Edge, Void Eclipse) cost half again and deal x0.6,
  and qi drains slowly. The Heart path, Heart guest standing or Nascent Soul lifts it. Blade, body and parry are untouched.
- **"Early Immortal" is read as** Foundation Establishment for commons, Core Formation for elders, inspectors and the champion.
- **The realm's Ascendant guardian is a presence, not a fight:** cannot be hurt, pushes attackers back.
- **Inspection:** Surtr's chase (anyone who came by the crossing) owes 12 spirit stones, a demonic road or Void relic 32.
  Righteous karma clears. Unpaid, the Palace hunts, but only inside the celestial vein. Standing of -200 makes a tribe hostile.
- **Standing is a life's own:** regression clears it.
- **Fight cards** (built without the owner's sign-off):
  - Four-Axis Inspector, mini boss: measured seals. Seal Thrust, Register Strike, Four-Axis Seal (own), Heaven Writ (ultimate).
  - Alliance Champion, mini boss: weight and rushes. Dragon Fist, Horn Charge, Tail Lash, Bone Mountain (own), Ancestor Roar
    (ultimate). Beating them earns the Earth Tribe's respect and the forging ingot in their elder's trade.
  Both use `Moves` sets with shape-chosen poses; no poses, effects or sounds of their own yet.
- Sounds are vanilla ones. Chunks made before this change have no outposts.
- **Not checked:** fighting either mini boss, trading, the inspection as a player meets it, skirmishes in a real world,
  multiplayer, Epic Fight combat with the new people, shader packs.

### The spirit root (2026-12-31)

- **Earned by meditating** (owner's decision; it used to be rolled at random). `Cultivation.awaken` leaves `root` at 0, which means asleep
  in Qi Condensation and above. `SpiritRoot` looks at the land every two seconds of meditation and gives the strongest element 1 to 3
  points a second; the first to reach 180 becomes the root for this life. Points already gathered are not lost by moving.
- `ElementalRite.elements` says which blocks belong to which element. Ores count as metal only here. Rain, woods and stone all round add to it.
- Progress is `Social.Way.attuned`: saved, lost on regression. Saves that already have a root keep it. `SpiritRootTests` covers the rules.
- **Not checked:** the pace over a whole awakening by hand, in natural land.

### The nine layers and Foundation Establishment (2026-12-31)

| Class | What it does |
| --- | --- |
| `QiCondensation` | Layers, breaths, impurity, what helps and washes. State is `Social.Way.condensing`: saved, lost on regression. |
| `RootArt` | `Skill.ROOT_ART`, one art with five shapes, chosen by `c.root`. Given at layer 6. No manual, no teacher. |
| `FoundationTrial` | The pill, the Great Beast Core, twelve breaths in a ring, the beasts, the quality. |
| `QiCondensationClient` | Ring round the crosshair, the sneak + jump press, the trial's ring in the world. |
| `gen_condense.py`, `CondensationTests` | Words EN and ZH, icons, recipe; tests. |

- **Layers:** 1 and 2 pass while the root sleeps, waking it is 3. Layers 3 to 8 each need qi (`QI`) and combat (`FIGHTS`). Combat comes from kills
  and from everything that calls `Progression.insight`. Neither carries over.
- **Breath:** 80 ticks of the world's game time, closing at 44. Within 4 ticks is pure, within 10 fair, earlier is rushed (+2 impurity), no press
  a little qi. The client sends the time it pressed and the server judges it, believing it only within 10 ticks of its own clock, once a breath.
- **Impurity** starts at 40/30/20/10 by Mortal Base. Antidote -10, marrow pill -25, good tea -4 (Dao grade -8), a kill -1, a beast of the root's
  element -5, a pure breath -1 from layer 7 or in a full layer. Above 60, qi comes at half pace.
- **Rewards:** layer 3 sense +12, layer 6 the art, layer 9 a fourth Void-Step (`QiCondensation.steps`; use it, not `realm().dashCharges`).
- **Trial:** layer 9, own element at 20 or more and strongest there, not in the abode. A miss, a wound or leaving the ring costs
  steadiness. Failure (0 steadiness, a killing blow, leaving the dimension, logging out) costs the pill and one layer, two at 50+ impurity, never
  the life; only void and command damage still kill. In Peaceful no beasts come.
- **Quality** = 60% cleanness + 40% steadiness. Flawless from 80: +25% qi, +4 attack, +8 health. Solid from 45: +10% qi, +2 attack. Cracked: none.
- The pill needs a Great Beast Core, always dropped by the three great beasts, because a failed trial spends it.
- Saves already in Qi Condensation with a root begin at layer 3. Core Formation and sword flight are not built: the owner will say how they are reached.
- **Not checked:** the pace over all nine layers by hand, winning the trial with beasts alive, breath timing over a real network, two
  players near one trial, the Chinese text on screen.

### The Sealed Celestial (2026-12-31)

| Class | What it does |
| --- | --- |
| `NirvanaBossEntity` | Seat, waking, three phases, flight, choice of spell, rewards. |
| `CelestialSpells` | Each art's timing, reach and damage, the death below Void Tribulant, and what goes to clients. |
| `NirvanaBossClient` | His robes and crown, every spell, the torn sky, his bar, shake and flash. |
| `MirrorSanctuaryReset` | Where he sits, the core slab, `immortalpath:boss_griefing`, and the journal of broken blocks. |
| `NirvanaTests`, `gen_nirvana.py` | Tests; name, words in EN and ZH, face, slab, scroll, damage type. |

- **His name** is `NAME` and `TITLE` in `gen_nirvana.py`: change it there and run `gen_assets.py`.
- **Where:** only in the one mirror `MirrorSanctuaryReset.home()`, near (-2790, 161, -420), some 1000 blocks out in the rim. The only way
  is to bridge or fly from stone to stone. He is seated while a player is within 170 blocks, and stays away seven days once beaten.
- **Below Void Tribulant** any spell that lands kills, past armour, Guard, shields, Vajra, totems and the Substitute, then the usual
  regression. Rolling and parrying do not save anyone; a Void-Step through the blow, or a warding array, does. The great wind throws, and
  does not kill by itself.
- **Those realms are by command only** (`/immortalpath realm`), so for now nobody can win in ordinary play. This is asked for: he is a
  wall to come back to. A player's blows on him never fall below 0.45 of their strength, whatever the gap in realm.
- **Phases** at 70% and 35%: over the sanctuary; Y 120 to 290; under a red sky. One blow cannot skip a phase. He comes down from the
  sky for Lands Collapse, and sinks within reach for a few seconds after each great art, taking half as much again.
- **He lends no flight** (owner's decision). Sword flight is to be learned from Core Formation on; it is not built, and how Core Formation
  is reached is still the owner's to say. Until then he is fought from the ground: in the high sky he circles about nine blocks over his
  foe and sinks within reach after each great art.
- **The land** is broken a bounded amount each tick, recorded, and put back when he dies, resets or unloads, and after a restart. Block
  entities, claims and unbreakable blocks are spared.
- **Rewards:** the scroll (Call The Wind, Magic Arsenal, Ice Seal in smaller forms), the glacial sword, comprehension and insight, a
  chronicle entry.
- The red mark in Spiritual Sense and Intent reaches 120 blocks for him alone.
- **Tests** that let him fly hold the chunks round them: a test world only ticks the ground under the test.
- **Not checked:** the whole fight by hand, multiplayer, Epic Fight with the glacial sword, shader packs, his sounds by ear, Chinese text
  on screen.

## Decisions

### Direction
- NeoForge 1.21.1. Original names and story; *Renegade Immortal* and *A Regressor's Tale of Cultivation* are
  inspiration only.
- Art style (changed 2026-12-29): no longer restricted to blocky Minecraft models; some boss models on the standard
  humanoid body looked poor. New boss models are to be designed together with Epic Fight NPC support.
- Mortal (wuxia) first, then xianxia. Regression keeps arts, mastery and alchemy and leaves a past-life grave.
- Basic arts spend stamina; qi is for immortals. The flat "3000 training" requirement was removed.
- Fights are souls-like: dodge and parry. Only bosses get health bars.
- The sky realm is its own dimension, reached by talisman. The gate on it leads into the Void, and on to the Realm Fork.
- Bosses are fought where they are met: no teleport to an empty arena.
- Game screen stays nearly empty; information lives on the character screen.
- Specialised animated weapon arts are the owner's to add (`docs/adding-weapon-arts.md`).

### Bosses
- Sacred Lightning Body drops at 0.1%.
- Sect masters' base attack was raised (Loom 10, Thunder 11). Other enemies were left as they were.
- The Azure Tiger's severing finger takes a fixed 10 health past armour, shields, resistance and realm scaling.

### White Bone Ghost Devil
- **Model (2026-12-30):** `GhostDevilModel` sculpts her, one look per life from the owner's three pictures: jade silk
  and pipa; black and crimson with the sword held overhead; hood and blood blade across her body. It replaces the
  box figure and dress layer. It reads the same `ChoreoClient.Pose` as other champions, plus its own resting stances;
  in a move the blade follows her right hand. Weapons are part of the model; the player's dropped items are unchanged.
  Seen in a real client, posed with AI off; not watched through a live fight, in third person at range, or with shaders.
- A new Ghost Valley Gate sect; no existing master is replaced. Three bars, the third hidden behind a fake death.
- **Summons:** any hostile mob from any installed mod, with its own weapon, never herself. Ten per wave, at least
  one elite (max health 80 or more, or a boss tag). Summons drop nothing, to stop farming.
- **She calls them once per fight** (owner's decision, 2026-12-30), in the first life. The third life does not call
  again unless the first never did. A reload keeps this; a reset fight allows it again.
- **Blacklist:** `config/immortalpath/ghost_valley_summon_blacklist.json`. Defaults: Ender Dragon, oversized,
  flying or aquatic mobs, and this mod's other sect masters. Block breaking by summons is allowed (Wither included).
- **Ambush:** takes 25% of max health but never kills, then takes the main-hand item.
- **Stolen weapon:** the player's `Cultivation.seized` is the only copy that is ever returned; the boss holds a
  note of whom she owes. It returns on posture break, half health in phase 3, her removal, distance over 64, death, logout, login.
- The camera is held for a moment during the ambush (asked for in the spec, an exception to the usual rule).
- **Drops:** Ghost Valley Pipa / Crimson Spirit Sword 0.5%; White Bone Comprehension Seal 25% (no rate was given).
- The pipa-sword changes form with **sneak + right-click**, because plain right-click is the parry.
- **Parry is the mod's own (2026-12-30):** `GuardClient` reads the raw mouse/key press and sends `Guard.Parry`, so it
  does not depend on the use action or on Epic Fight's guard. A press flashes sparks in front of the player. Seen
  blocking a hit in a real client with Epic Fight's combat stance on, iron sword. Window is 10 ticks, half a second (owner, 2026-12-30), and a new press is taken every 16.
- From her second life she cannot be set alight.
- Arena fire is visual only; no fire blocks. Boss lines go to chat, since long action-bar lines were cut off.

### Suruhtra
- An original design built from the owner's written description; the reference picture was not copied.
- About 8 blocks tall (`Suruhtra.SCALE` 2.5, hitbox 3.2 x 7.5), 1-block step. An earlier 3-block size was replaced
  by the owner. Reach, hit areas and effects are tied to that size; change them together.
- Spawns at the foot of the gate stair (`Suruhtra.POST`) when a player is within 80, never in peaceful. Returns
  3 in-game days after defeat.
- **Gate:** it will not open only while he is actively fighting that player. The `ascension_stele` he always drops
  skips the comprehension and insight requirements, not the Pinnacle realm, and is spent only if it was needed.
- Careful AI: backs off behind a wall after 14% of a bar in 3 s; slams and the ultimate only when Void Step is
  spent (or a recent roll) or health is under 40%.
- Both custom bars are crimson with fire; the second burns higher.
- **Magma core:** crafts Suruhtra's Molten Greatsword (3 cores) or the Cinderheart Spear (2 cores). The sword also
  drops at 0.5%. Sword art: flame crescent, or sneaking, a leap back behind a magma wall.
- The magma wall is a virtual barrier; no blocks are placed or broken. Heat haze is rising embers, not screen
  distortion. His lines go to chat. He has his own model, so no Epic Fight setup.

### Growth (owner's request, 2026-12-30)

- Weapon mastery: +5% damage with that weapon per level, up to +50%. Shown in the level-up line and on the character
  screen.
- Each realm (`RealmTier`), Mortal to Qi Condensation: added health 0/4/10/16/24, attack 0/1/2.5/4/6, share of each
  blow turned aside 0/8/16/24/32%. **The block answers creatures only, is whole against an enemy of the same realm or
  lower, and halves for each realm the enemy stands above** (`Progression.guard`; mobs outside `Threat` count as
  mortal). It skips damage that bypasses resistance and the Tiger's finger. Fights have not been rebalanced for this.
- **Mastery milestones** (`Mastery`): 3, attack speed +10% (arrows 10% faster); 7, every third hit within 3 s of the
  last does +50%; 10, coloured motes by the weapon.
- **Talents** (`Talents` / `TalentScreen`, button on the character screen): one of three for each realm past Mortal,
  two bits a row in `Cultivation.talents`; kept through ordinary death by the attachment, lost on regression. Entries
  are saved by their place in the row, so add new rows at the end and do not reorder. Second Wind's cooldown is not
  saved.
- Effects (`ProgressionClient`): a rising wisp and chime each tenth of the comprehension gauge (each 100 training past
  the mortal realms); a seal in the art's colour for weapon or alchemy level-ups; a 4.5 s breakthrough scene with a
  sign per realm, a short levitation then slow fall, sky tint (off with "hide lightning flashes") and camera roll
  (scaled by screen effects). A breakthrough also heals to full.
- Seen in a real client in first and third person. Not seen: multiplayer, the alchemy seal, a breakthrough indoors.

### Soul Banner and Eclipse (owner's request, 2026-12-30)

- The Soul Banner's recipe needs a Soul of the Innocent. A player's kill of a grown entity in the
  `immortalpath:innocents` tag (villagers, wandering traders, the seven sect disciples) always drops one.
- The Void-Severing Eclipse manual has no recipe. Suruhtra drops it one kill in ten, and that is the only source.
  The drop chance has no game test.

### Achievements (owner's request, 2026-12-30)

- Progress is shown in the vanilla advancement screen, not in the Primer (the owner had a longer guide reverted).
- 18 advancements written by `gen_assets.py`, each with an `impossible` criterion; `Achievements` grants them from the
  `Cultivation` state once a second. A new one needs a line in the script, its Chinese strings and a check in
  `Achievements.update`.
- They are never revoked.
- Tab seen in an English client. Not seen: Chinese, the toasts, multiplayer.

## Known issues and unchecked

- Cave abode and pips, unchecked: two real clients together (all the two-player behaviour rests on game tests with
  stand-in players), Epic Fight combat against the post, parrying and rolling it by hand, the rite and the rest bonus
  by hand, a furnished abode that was built before this change. The test server has no pendant dimension, so no game
  test covers being inside it.
- Story and lore, unchecked: natural generation in a normal world (rarity, fit on slopes), tablets in a real great
  court, a boss speaking its echo in a fight, arrival at the gate, multiplayer. Seen in a client on a flat world:
  the five places, parchment screens, Chronicle (English and Chinese) and the character screen at 320x240.

- **A class with `@SubscribeEvent` must be registered in `ImmortalPath`.** `Tribulation` and `MortalWares` were not,
  so in game the tribulation never struck and weapon oils and bone refining did nothing, while tests that called the
  methods directly passed. Fixed; test new handlers through the event bus.
- In game tests an incoming-damage event on the mock player arrived already canceled, apparently from outside this mod
  (Epic Fight suspected, not confirmed). Use a mob as the target.
- Heart's +15% does not reach arts that land later, unless the art adds it itself as `HuntingStar` does.
- Hunting Star, seen in a client with a vanilla bow and Epic Fight loaded; not tried with a crossbow, modded bows or
  in multiplayer. A missed shot spends it.
- Mortal loop and path systems, unchecked: multiplayer, Epic Fight, hands-on combat and balance, ore and herb worldgen
  in a normal world, the Chinese text in a client.
- Anything that answers a blow by striking back must not answer its own answer: Kang's guard and the Inner Thunder
  Palace once looped until the server crashed. He now drops the guard before countering, and a Palace spark is never
  answered with a spark. A test player left in the world makes other tests' mobs despawn.
- Suruhtra: not checked by hand-played fight, multiplayer, Epic Fight, sound by ear, third person, or how a body
  this wide paths round the avenue pillars and up the stair.

- **Simplified Chinese (2026-12-30):** `gen_zh.py` writes `zh_cn.json` for all in-game text and stops if a key,
  a `%s` or a guide page's length is off; a game test checks the two files have the same keys. Chinese sentences
  carry no spaces, so they wrap well. **Not yet seen in a real client.**
- **Epic Fight is required (owner's decision, 2026-12-30):** for the weapon styles and the sect disciple. It is a
  required dependency in `neoforge.mods.toml` and a `runtimeOnly` Modrinth dependency in `build.gradle`. It sends
  data to every player who joins and throws for a connection without its channel, so game tests use
  `Tests.serverPlayer`. Unchecked since the change: a real client with it (boss models, HUD, controls) and bot or
  fake players from other mods. The `ModList.isLoaded("epicfight")` branches are now always taken in game, so the
  half-fade during Void Step no longer shows.
- **Epic Fight on mobs (decided 2026-12-29):** Epic Fight support is for `sect_disciple` only; do not add mob setups
  for other mobs. Its setup is `epic_fight_disciple` in `gen_foes.py`. Seen with Epic Fight 21.18.0 using a jian: jointed rig, sword animations, own skin. Unchecked:
  daggers, spear, staff, damage, parry and roll against it, what it loses of its own AI, multiplayer, and the other
  mobs. Mob setups need `renderer`, or the world fails to load; a `preset` only works for mobs of the borrowed class.

- On 2026-12-29 another session was adding a Thunder Court (`ThunderCourt`, `ThunderCourtClient`,
  `gen_thunder_court.py`) in this same folder at the same time. It is not described here yet. Two sessions writing
  one folder can overwrite each other: run one at a time, or give each its own copy.
- Sects, wanderers and karma, not seen in a client: a compound's household in a real court, natural wanderer
  encounters, the court search and Wayfinder flight in a world with structures, elder trades, errands, righteous hunts,
  a whole heart demon fight, the Chinese text. No game test covers errands, compound households, hunts, pledging by
  token at a gate or elder, or the search itself. Multiplayer, Epic Fight combat and balance (prices, karma amounts,
  hunt timing) are untried.
- Never checked with real players: multiplayer, Epic Fight combat with the newer bosses, third person, sound, and
  hand-played balance.
- The Azure Tiger's push strength was lowered from 2.4 to 1.6 and not measured again.
- Ghost Devil limits by design: minions that a summoned boss spawns itself are not tagged or cleaned up.
- Summons include heavy hitters: the Wither (breaks blocks, shows its own bar) and the Warden (darkness blacks out
  the screen) were both seen in one wave. Add their ids to the blacklist if that is too much.
- Summoned fire-casters can leave fire blocks in the arena.
- Not seen on screen: drone dash, mirrored weapon strike, soul-anchor orbs, the camera hold, the pipa's soundwave
  from a player's hand.
- Texture and model limit: item model parts must stay between -16 and 32, or the model does not load.
- The `GateGuard` hook stops the first write of each file and destructive commands until facts are stated.

## Working here

- Build and test: see `CLAUDE.md`. The game tests share one level: a test that leaves entities behind can fail others.
- Test players are not found by `getEntitiesOfClass`; use a husk as the target.
- Visual checks use a temporary `Harness.java` and a throwaway world, both deleted afterwards. Never touch `New World`.
- Behind the sandbox proxy, Gradle needs `JAVA_TOOL_OPTIONS` proxy settings taken from `HTTPS_PROXY`.
