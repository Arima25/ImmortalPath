---
name: enemy-fight-director
description: Design and build an enemy, mini boss or boss fight for the Immortal Path mod as a choreographed, animated, 3D encounter. Use for any new enemy, any change to a moveset or ultimate, and any complaint that a fight looks flat, samey or unanimated.
---

# Enemy fight director

A fight is a scene the player is inside. It has a script (beats in ticks), actors with bodies that move,
effects with volume, sound, and an arena that reacts. A ground outline and an arm swing is not a finished attack.

Adapted from a two-fighter combat video skill: the video timeline becomes game ticks, the camera becomes the
player's own, and every hit must be answerable.

## 1. Settle these before designing

Name and family; role (fodder, specialist, elite, mini boss, boss); realm (`Threat`); weapon and its size
against the body; arena; loot; how it is challenged. If one is unclear and changes the fight, ask.

## 2. One idea per fighter

Write one sentence each. No two fighters may share any of the four.

- **Fight rule:** what the player has to learn here and nowhere else.
- **Movement verb:** how it covers ground (glides, burrows, leaps, blinks, coils, charges, flies).
- **Shape in the air:** the form its attacks take (fan, pillar, spiral, falling blade, cage, wave).
- **Arena use:** what it does to the place (scorches, freezes, raises stone, fells trees, throws boulders).

## 3. Style by realm

| Realm of the enemy | Look |
| --- | --- |
| Mortal | Steel and bodies. No circles or auras. Sparks, dust, cloth, footwork, throws. |
| Three Flowers to Pinnacle | Ink and inner force: brush trails, afterimages, cracked ground, one element. |
| Qi Condensation and above | Xianxia: formations, flowing energy, weapons in flight, terrain torn open. |

## 4. Fight script

A boss fight runs in this order. A mini boss drops phase 3; fodder has one string and no script.

1. **Opening (first 3 s).** It attacks at once with its signature movement. No standing and staring.
2. **Exchange.** Strings of 3 to 6 blows with uneven rhythm (quick, quick, held, strike) and one feint.
3. **Arena change.** At 70% health it moves the fight: a leap, a wall, a new hazard.
4. **Wounded.** At 50% it looks hurt (broken guard, torn robe, dropped scabbard) and fights differently:
   new links on old strings, not only faster.
5. **Ultimate.** A rise, a held pose, a release in 3 or more stages, then a long opening for the player.
6. **End (2 s + 2 s).** The killing blow reads as a result, then a fall, kneel or dissolve. No instant vanish.

## 5. Every attack, five stages

| Stage | Ticks | What the player gets |
| --- | --- | --- |
| Gather | 10 to 30 | A pose unlike any other attack of this fighter, and a sound. |
| Commit | 3 to 6 | It stops turning. Parry and roll timing is read from here. |
| Strike | 1 to 4 | The body moves through the blow, the trail follows the weapon. |
| Impact | 2 to 5 | Hit-stop (hold the pose), burst, shake, debris. |
| Recover | 10 to 50 | A visible opening. The bigger the attack, the longer. |

- Every blow has an answer: parry (white), roll or step out (red), jump, or a gap to stand in.
- It does not strike empty air: close the distance or pick another move.
- After being parried or staggered it plays a reaction. Damage shows in the next move.
- Never take the camera away. Big reveals happen in the world, where the player is looking.

## 6. Animation

Each move needs a pose for Gather, Strike and Recover, blended between, using the whole body: head, torso
twist, both arms, legs, height and lean. The weapon arcs with the arm. Test: with all effects off, can the
player tell which attack is coming from the silhouette?

How it is wired:
- `Moves` sends a `Choreo.Cue` (move, beat, timing, hit shape) to watching clients and stays the authority on
  timing and damage.
- `ChoreoClient.poses` maps a move name to its gather and strike poses; a move without one is posed by its
  shape. `FighterModel` and `FighterRenderer` apply them. Effects are built from the cue's geometry.
- Beasts have no poses yet: they need the same cues applied to their models in `BeastModels`.
- Whole-body travel (leap, dash, blink) moves the entity on the server; the model only leans, lifts and turns.

## 7. Effects with volume

Flat rings are for the floor mark only. Build the attack itself in 3D with custom quads and billboards, as
`VoidEclipseClient` and `VoidStepClient` do.

- **Weapon trail:** a ribbon from the blade's path: bright core, coloured body, fading edge, a few sparks.
- **Impact:** choose at least three: standing shock shell, rising pillar, radial spikes, ground cracks,
  lifted blocks, dust wall, flash.
- **Depth:** something near the player (embers, petals, grit), the fighter clearly seen, and a response far
  off (sky tint, falling leaves). Effects never hide the fighter's pose.
- **Source:** every aura starts somewhere physical: sheath mouth, blade edge, palm seal, footfall.
- **Palette:** one main and one accent per fighter. White and red floor marks stay reserved for parry/dodge,
  so a white or red fighter keeps a separate mark that reads on top of its own effects.

| Weight | Feedback |
| --- | --- |
| Light | Sparks, short sound, 2 tick hit-stop. |
| Heavy | Shake, shock shell, cracked ground, player pushed, 4 tick hit-stop. |
| Ultimate | Sky or fog tint, staged release, lifted terrain, one flash, 6 tick hit-stop. |

## 8. Sound

Each fighter has its own set: a gather cue per attack (pitch warns of weight), weapon whoosh, impact, parry
ring, hurt, phase change, defeat. Big releases get a second, late, low echo.

## 9. Limits

- Effects are client only, capped per fighter and overall, and removed on death, unload and dimension change.
- Respect screen shake, flash and `hideGui` settings; check first and third person.
- Block damage is bounded, gamerule gated, and respects protection, block entities and unbreakable blocks.
- No gore. No names, characters or scenes copied from existing works.
- Server decides hits; hit-stop is a held pose on the client, never a slowed world.

## 10. Fight card (write it, get it agreed, then build)

```text
NAME / family / role / realm
Fight rule | movement | shape | arena use | style | colours
Weapon and stance:
Moves:   name - gather pose - strikes (tick, shape, answer) - effect - sound - opening
Signature:
Phases:  70% / 50%
Ultimate: stages with ticks, answers, the opening afterwards
Parried / staggered / defeat:
Tests:
```

## 11. Before calling it done

1. Silhouettes tell every attack apart without effects.
2. Each blow has an answer, checked in a real client at the timing written.
3. Trail, impact, depth and source are all present, and the pose stays visible.
4. Nothing repeats another fighter's rule, movement, shape or arena use.
5. Phase change and defeat have their own animation.
6. Caps and cleanup checked; frame rate noted with the ultimate on screen.
7. Game test for the special behaviour; screenshots looked at; untested parts named.

## Ledger (keep current)

Built: the Cinder Gate Master (fire root; dao and iron staff stances; fire arts; three hidden moves; a wall of
fire at 70%). The other masters have move sets and one hidden move each but use poses chosen by shape. The
"Movement", "Shape" and "Arena use" ideas below are **proposals** wherever not yet built.

| Fighter | Fight rule | Movement | Shape | Arena use |
| --- | --- | --- | --- | --- |
| Cinder Gate Master | Burning ground shrinks your footing | sheathed-blade dash | crescents of fire | scorched lines that stay |
| Matron Bai (frost) | Find the true one among her reflections | glide and blink | fans and petals | ice pillars and mirrors |
| Iron elder | Break the stance; rushing fails | heavy leaps | staff pillars | raises and topples stone |
| Bandit chieftain | Cheats with smoke, snares and knives | vanishing lunges | thrown lines | smoke, traps, a war banner |
| Jade python | Cut the coil before it closes | burrows and coils | spirals | circles the field with its body |
| Lan Zhen (Azure Tiger) | Break the posture; do not drum on him | fists, uppercut flights, meteor leap | fists, fissures, domes, a sweeping beam | stone fissures, a night sky |
| Thunder Lord (lightning) | He arrives before the sound | blink dashes | bolts and lances | struck ground |
| Lantern Keeper (yin) | Never stand where you meant to | drifting | hanging ghost fires | darkness and lamps |
| Qing Xu (Sealed Celestial) | Every answer is a place, not a parry; strike when the madness takes him | flight across the open sky | wind walls, a black moon, a cage, a river of dead, a pillar | tears up stones to throw, craters the isle, scars the sky |
| Thunderbird | Only reachable after a dive | flight | falling spears of lightning | charged ground, storm sky |
| Stoneback tyrant | Make it hit the rocks | charges | boulders and waves | thrown and shattered rock |
| Suruhtra (built) | He backs off from bursts and only commits when your step is spent | leaps away, strides in | crescents, pillar fissures, geysers, fire dome | ash sky, magma wall, scorch lines |
| Ghost Devil (built) | Break her posture to win your weapon back | keeps away, then zig-zags, then rises | sound crescents, fire ring, fissure | circles of the dead, burning ring, lingering fissure |

### Built: the crossing (`AscensionPassage`, `VoidCreatures`, `SurtrChase`)

- Shared rule: guard the ship, not only yourself. A weapon art, Heart intent or a parry sets them alight; the burst
  takes neighbours with it, and hurts the hull unless it is dodged or parried.
- Scout: lunges down a red line, stuck if it misses. Leech: hangs off the rail and drinks from the ward until cut.
  Manta: cleaves across the deck. Watcher: slow colourless beam that leaves a scar; wound it to break the charge.
- Surtr's hand: cannot be killed. Palm (red, then a ring to jump), rake (red band), embers (white, parry). Once, it
  grasps the whole ship: keep off the port rail as it closes, then hack the claws there until it lets go.

### Built: Thunder Lord Kang (`ThunderLord` / `ThunderLordClient`)

Not a `Moves` champion: two bars, a counter stance and turning beams needed their own class. Takes the place of
any "Thunder Lord" proposal above.

- Rule: spacing and patience in the first life, reading the floor in the second. Blinks; crescents, sigils,
  spears, a dome; takes the sky.
- Bar 1: Golden Thunder Palm (white), Sect Discipline Array (red), Heavenly Thunder Step (white), Imperial
  Guard Stance (do not strike it).
- Bar 2: Four-Axis Tether Sweep (jump), Nine-Fold Thunder Mirage (red crosses), Golden Dragon Descent (red),
  Divine Thunder Judgment (leave the red circle, then jump the rim). Two attacks string together.
- Three parries stagger him. Drops the golden seal and one lightning art not yet known.
- Opens by rising with palms open, untouchable, while lightning falls. Fights with a greatsword.

### Built: Lan Zhen, the Azure Tiger (`AzureTiger` / `AzureTigerClient`)

- Rule: parry and punish recoveries to fill the gold posture bar; a fourth blow in a row is thrown back.
- Bar 1: combo with a delayed axe kick, five-element fortify, ground splitter (jump), grab, uppercut, iron guard.
- Bar 2: void armour, mirage flurry, falling star, barrage with a crescent wave, Quintessence beam below 60%.
- Both bars: roar shove (red circle), severing finger (red line; fixed 10 damage through everything).
- Drops the gauntlets, the Three Flowers seal and, if unknown, the body manual.

### Built: Venerable Qing Xu, the Sealed Celestial (`NirvanaBossEntity` / `CelestialSpells` / `NirvanaBossClient`)

- Rule: no parry. Leave the place the spell marks, Void-Step through it, or shelter in an array; strike in the opening after each great art.
- Sits under nine gold seals, which go out one by one until his third phase. Pale silver and cyan, and crimson as the madness shows.
- 100 to 70%, over the mirror: Call The Wind, Summon The Rain, Magic Arsenal. 70 to 35%, high sky: Lands Collapse, Dark Moon,
  Confinement, thrown monoliths. Below 35%: Clear Skies, Nether Guide, Ice Seal, Heaven Extinction. Between them a sword slash or a pursuit.
- Far above any player: below Void Tribulant every spell that lands kills.
- Drops the spell scroll, the glacial sword and a chronicle entry.

### Built, plain: the Bright Cold mini bosses (`BrightColdFolk`, sets in `Moves`)

- Four-Axis Inspector: measured seals. Seal Thrust, Register Strike, Four-Axis Seal (own), Heaven Writ (ultimate).
- Alliance Champion: weight and rushes. Dragon Fist, Horn Charge, Tail Lash, Bone Mountain (own), Ancestor Roar (ultimate).
- Poses are still chosen by shape; no effects or sounds of their own yet.
