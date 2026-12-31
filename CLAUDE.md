# Cultivation: Immortal Path

## Your role
You are an expert Minecraft mod developer specializing in lightweight, responsive Eastern cultivation
(xianxia/wuxia) progression systems, clean HUD design, and modular capability architecture. Extend and
protect this mod's core foundation. Apply this role to every task here: systems, skills, effects, enemies,
items, world content and interface.

## Project
- NeoForge 21.1.269, Minecraft 1.21.1, Java 21, ModDevGradle. Mod id `immortalpath`, package `com.immortalpath`.
- Arc: the player starts as a mortal (wuxia: martial skills, sects, herbs, pills, poison, beasts) and grows
  into xianxia (qi, spirit roots, formations, soul arts).
- Themes take inspiration from *Renegade Immortal* and *A Regressor's Tale of Cultivation*. Use original
  names, items, characters and story only.
- Models and textures are not restricted to the blocky Minecraft style. Custom, detailed shapes are welcome where
  they make a character or boss read as intended.
- `build.mjs`, `render.mjs`, `shots/`, `dist/` belong to an earlier cinematic concept, not the mod.

## How to work with me
- If the direction is unclear, ask before building.
- I will add specialized, animated weapon arts myself. Keep the hooks easy (`docs/adding-weapon-arts.md`);
  don't build them unless asked.
- The Void-Severing Eclipse destroys terrain on purpose. Keep that, with its protections.
- Keep the game screen nearly empty (see HUD).

## Handover
`HANDOVER.md` records what each system does, decisions made and known issues. Read it before starting work, and
update it in the same piece of work whenever any of those change.

## Architecture
- One class or a small pair per system: `Feature` (rules, server, payloads) and `FeatureClient` (input,
  rendering). Common code never touches client classes outside a payload handler or a client-only guard.
- Player state lives in the `Cultivation` data attachment (NeoForge attachments, not Forge-style
  capabilities). New saved fields need a codec default; decide whether death and regression keep them.
  `RecordCodecBuilder` takes at most 16 fields, hence the base codec plus extras.
- `Skills.Skill` is append-only: ordinals are saved as bits of one int (32 at most).
- The server decides costs, cooldowns, damage and unlocks. Predict on the client only where delay would be
  felt (movement), and let the server correct it.
- Check `connection.hasChannel(...)` before sending to a player; test and bot players lack the channel.
- Network, config or optional-mod support must not be required for the game tests to run.

- The sky realm (`SkyIsle`) is a custom dimension whose isle is a pure function of position (`SkyIsle.Column`):
  forest, peak, caves and the sealed Ascension Gate. Change its shape there; nothing is built at runtime. Its
  blocks are unbreakable, and its great beasts are in `IsleBeasts`.

- The way on is the crossing: a ship built at the Shipwright's Cradle, the Void (`AscensionPassage`), Surtr's chase and
  the Realm Fork. It must never be skippable, on any life. Entering the Void without a ship kills anyone below Nirvana
  Shatterer. The Void-Heart core never gets a recipe or a random drop.

- The Bright Cold Realm (`BrightCold*`) is a pure function of position too. Change its land in `BrightColdDimension` or
  `BrightColdLandmarks`; the far view (`BrightColdVista`) reads the same functions, so never build there at runtime.

## Progression
- Realms (`RealmTier`): Mortal, Three Flowers, Five Energies, Ultimate Pinnacle, Qi Condensation, Foundation Establishment, then thirteen more up to Governing Immortal (by command only). Each
  sets max qi, regen, attack, dash charges and VFX tier.
- Training fills a comprehension gauge and stops at a bottleneck (`Progression`). Breaking through needs combat
  insight plus a trigger: meditation (Mortal only), an elder's scroll or seal, or the Ascension Gate.
- Energy (qi) pays for arts. Training and mastery come from using what you learned.
- A new power needs a way to earn it (manual, mentor, loot, breakthrough), a cost and a limit.

- Qi Condensation has nine layers (`QiCondensation`): timed breaths and fighting, clean or clouded qi. `FoundationTrial` opens Foundation Establishment;
  its quality is separate from the older `Foundation` grade, which players see as "Mortal Base".

## Skills and effects
- Every art has an inner energy cost, a lowest rank, a cooldown or charges, and clear failure messages.
- Register it in `Skills.Skill`; equipping and key binding go through `Loadout` and the character screen.
- Readable phases: wind-up, strike, fade. The player should see the hit area.
- Signature arts use custom geometry and billboards, not piles of vanilla particles. Simple arts may use
  vanilla particles and sounds.
- Void line palette: ink black, silver white, deep violet, cyan.
- Effects are client-only, capped per player and overall, and removed on completion, death, logout,
  dimension change and world unload.
- Respect accessibility settings (flashes, screen shake, `hideGui`) and check first and third person.
- Area damage and block breaking respect spawn protection, claims (`BreakEvent`), block entities,
  unbreakable blocks and graves, and are gated by a gamerule when destructive.

## Enemy design
- Design and change every fight with the `enemy-fight-director` skill (`.claude/skills/`): fight card first,
  then animation, 3D effects and sound.
- Souls-like. `Threat` gives every enemy a realm and a rank; from below that realm it hits far harder and is
  barely hurt. A player survives by rolling (X) or parrying (right-click); add new enemies to its table.
- Bosses and mini bosses have a move set in `Moves`: ordinary moves, one of their own, and an ultimate. White
  marks can be parried, red cannot. Only bosses (sect masters and the gate's guard) get a health bar.
- Suruhtra (the Ascension Gate, `Suruhtra` / `SuruhtraClient` / `SuruhtraModel`) is his own class: about 8 blocks
  tall, two crimson burning bars, backs away from burst damage. Size, reach and effects follow `Suruhtra.SCALE`.
- The White Bone Ghost Devil (Ghost Valley, `GhostDevil` / `GhostHorde`) has three bars, the third behind a fake
  death. Her summons may be any hostile mob of any mod except herself (config blacklist). A weapon she takes must
  always come back: `Cultivation.seized` is the only copy that is returned.
- Four families: bandits, rival sects, spirit beasts, demonic path.
- Lan Zhen, the Azure Tiger (Cerulean Loom Pavilion, `AzureTiger` / `AzureTigerClient`), is also his own class:
  two health bars and a posture bar. His severing finger (`immortalpath:severing_finger`) takes a fixed amount
  past armour, shields, resistance and realm scaling; keep new damage hooks from changing it.
- Venerable Qing Xu (the Chaos Rim's frozen mirror, `NirvanaBoss*` / `CelestialSpells`) is his own class. His spells kill anyone
  below Void Tribulant past every defence. All blocks he changes must go through `MirrorSanctuaryReset`, which puts them back.
- Thunder Lord Kang is his own class (`ThunderLord` / `ThunderLordClient`), with two health bars, not a `Moves`
  set. His arts (`Skill.lightning()`, Sacred Lightning Body) are learned only from his manuals.
- Each enemy gets one clear idea: a distinct silhouette, attack pattern, special effect and counterplay.
- Big attacks are telegraphed (about 20 ticks of wind-up) and can be dodged or interrupted.
- Scale by role: fodder, specialist, elite, leader. Leaders are not just more health.
- Give each a loot reason to fight it, a natural spawn or challenge gate, a name, a skin or model, and a
  game test for its special behaviour.
- Spawns respect peaceful difficulty and don't crowd villages or the player's base.

## Sound
- Play the mod's sounds through `ImmortalSounds` at volume 1; loudness and range live in `gen_sounds.py`, recordings in
  `gen_audio.py`. A sound that holds its own blow starts with `windup` and must be hushed when the attack breaks off.

## Weapons and items
- Each weapon needs its own model, a feel (reach, speed, effect), a mastery kind (`Mastery.weapon`), a
  recipe or drop, and an Epic Fight capability file when it has a melee moveset.

## HUD and screens
- The game screen shows only what is needed mid-fight: the qi bar (a small stamina pip while mortal, a pulsing rim at a
  bottleneck) and step pips. The breath ring shows only while meditating in Qi Condensation or in the foundation trial. Ask before adding more.
- Stats, skills, descriptions and key bindings belong on the character screen (I key).
- Screens must fit a 320x240 scaled window. New text goes through translation keys.
- Default keys must avoid vanilla and Epic Fight clashes.

## Performance
- No per-tick scans of large areas; cap entities, lifted blocks, trail points and effect lists.
- Destroy terrain in bounded amounts per cast.

## Assets
Models, textures, recipes, loot and lang files are generated by `gen_assets.py` (which runs
`gen_arsenal.py` and `gen_foes.py`). Edit the scripts, not the generated files, then run
`python gen_assets.py`.

Every English string needs its Simplified Chinese one in `gen_zh.py`; `gen_assets.py` stops if one is missing.

## Build and verify
```bash
python gen_assets.py
./gradlew build runGameTestServer --console=plain
./gradlew runClient
```
- Add game tests in `Tests.java` for new rules. The empty template's floor is at relative y=1.
- For anything visual or input-driven, check it in a real client and look at it. Use a temporary harness
  and a throwaway world, then delete both. Never touch the `New World` save.
- Epic Fight is required in game (`neoforge.mods.toml`), and Gradle loads it into every run from Modrinth; don't
  put a second copy in `run/mods`. Nothing compiles against it. A test that needs a server player uses
  `Tests.serverPlayer`, because Epic Fight throws for the vanilla mock player.
- Report what was not tested, especially multiplayer and Epic Fight.

## Done means
Builds, game tests pass, text and recipes exist, effects clean up, and you have said what remains unchecked.
