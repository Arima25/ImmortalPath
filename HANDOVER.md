# Handover: Cultivation: Immortal Path

Read this with `CLAUDE.md` (the rules) before working. This file records what exists, why, and what is wrong.
**Keep it current:** when a system, a decision or a known issue changes, change it here in the same piece of work.

## Where things stand (2026-12-30)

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

## Systems

Java is in `src/main/java/com/immortalpath/`. A pair is `Feature` (rules, server) and `FeatureClient` (input, drawing).

### Player and progression
| File | What it does |
| --- | --- |
| `Cultivation` | All saved player state, as a data attachment. |
| `RealmTier` | Mortal, Three Flowers, Five Energies, Ultimate Pinnacle, Qi Condensation, and what each grants. |
| `Progression` (+Client) | Comprehension gauge, bottlenecks, combat insight, breakthroughs, scrolls and seals. |
| `Regression` | Death returns the player to the start with arts kept, and buries their items in a grave. |
| `Artifact` | Stillwater Pendant: soul-bound relic with its own small training world. |
| `HollowEdge` | Great killing force for a mortal at the price of never awakening. Lost on regression. |
| `Mastery` | Weapon arts grow with use on a steep curve; level 5 is behind the weapon trial. |
| `WeaponTrial` | Fell an elite with one weapon and nothing else to open mastery 5. |
| `Alchemy` | Alchemy level, taught by refining pills and venom paste. |

### Arts, combat and input
| File | What it does |
| --- | --- |
| `Skills`, `Loadout`, `CharacterScreen` | The arts, what is equipped on which key, and the sheet (I key). |
| `Guard` (+Client) | Roll (X) and parry (tap right-click with a weapon). Unparryable blows go through `Guard.unblockable`. |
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

## Decisions

### Direction
- NeoForge 1.21.1. Original names and story; *Renegade Immortal* and *A Regressor's Tale of Cultivation* are
  inspiration only.
- Art style (changed 2026-12-29): no longer restricted to blocky Minecraft models; some boss models on the standard
  humanoid body looked poor. New boss models are to be designed together with Epic Fight NPC support.
- Mortal (wuxia) first, then xianxia. Regression keeps arts, mastery and alchemy and leaves a past-life grave.
- Basic arts spend stamina; qi is for immortals. The flat "3000 training" requirement was removed.
- Fights are souls-like: dodge and parry. Only bosses get health bars.
- The sky realm is its own dimension, reached through the Ascension Gate only.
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
- **Blacklist:** `config/immortalpath/ghost_valley_summon_blacklist.json`. Defaults: Ender Dragon, oversized,
  flying or aquatic mobs, and this mod's other sect masters. Block breaking by summons is allowed (Wither included).
- **Ambush:** takes 25% of max health but never kills, then takes the main-hand item.
- **Stolen weapon:** the player's `Cultivation.seized` is the only copy that is ever returned; the boss holds a
  mirror. It returns on posture break, half health in phase 3, her removal, distance over 64, death, logout, login.
- The camera is held for a moment during the ambush (asked for in the spec, an exception to the usual rule).
- **Drops:** Ghost Valley Pipa / Crimson Spirit Sword 0.5%; White Bone Comprehension Seal 25% (no rate was given).
- The pipa-sword changes form with **sneak + right-click**, because plain right-click is the parry.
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

## Known issues and unchecked
- Suruhtra: not checked by hand-played fight, multiplayer, Epic Fight, sound by ear, third person, or how a body
  this wide paths round the avenue pillars and up the stair.

- **Simplified Chinese (2026-12-30):** `gen_zh.py` writes `zh_cn.json` for all in-game text and stops if a key,
  a `%s` or a guide page's length is off; a game test checks the two files have the same keys. Chinese sentences
  carry no spaces, so they wrap well. **Not yet seen in a real client.** Still English: the `/immortalpath` command
  replies, which are literals in `SectCompounds`.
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
