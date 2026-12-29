# Modpack Compatibility Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Recipes accept other mods' materials, Jade and JEI/EMI explain the mod, and it is checked with performance renderers.

**Architecture:** Text and rules live in common classes under `com.immortalpath.compat`, testable with no other mod installed. Thin Jade, JEI and EMI plugin classes, found by annotation, only load when those mods are present.

**Tech Stack:** NeoForge 21.1.269, Java 21, ModDevGradle; Jade, JEI, EMI as `compileOnly`.

**Spec:** `docs/superpowers/specs/2026-12-29-modpack-compat-design.md`

## Global Constraints
- Every integration is optional: build output and game tests run with none installed.
- No mixins. Nothing new on the game screen. All text through translation keys.
- Edit `gen_assets.py`, `gen_arsenal.py`, `gen_foes.py`, never generated files; then `python gen_assets.py`.
- Ask before downloading any file, naming file, source and size.
- Not a git repository: no commit steps. Never touch the `New World` save.
- One correction to the spec: sect gates have no entry requirement. Jade shows the sect, how to challenge and sects beaten.

## Review Focus
- A grave whose owner is unknown (never filled, or not in the name cache) reads "unknown", no crash. (Task 3)
- A spent seal (charge 0) reads "spent", not "0". (Task 3)
- A new item added later with no recipe and no info text fails a test. (Task 4)
- JEI and EMI installed together show one info page per item. (Task 5, client)
- A shader pack on: custom effects stay visible, not black boxes. (Task 5, client)

---

### Task 1: Baseline

- [ ] Run `python gen_assets.py`, then `./gradlew build runGameTestServer --console=plain`.
- [ ] Record the test count. If anything fails, stop and report it before changing code.

### Task 2: Recipes accept shared tags

**Files:** Modify `gen_assets.py` (`recipe()` near line 174), `gen_arsenal.py`, `gen_foes.py`; Test `src/main/java/com/immortalpath/Tests.java`.

**Interfaces:** `recipe(name, ingredients, result, count=1)` unchanged; an ingredient starting with `#` is written as `{"tag": ...}`.

Tag map:

| Exact item | Tag |
| --- | --- |
| iron_ingot, gold_ingot, copper_ingot | `#c:ingots/iron`, `#c:ingots/gold`, `#c:ingots/copper` |
| iron_nugget | `#c:nuggets/iron` |
| stick | `#c:rods/wooden` |
| leather, string, feather, bone | `#c:leathers`, `#c:strings`, `#c:feathers`, `#c:bones` |
| amethyst_shard, lapis_lazuli | `#c:gems/amethyst`, `#c:gems/lapis` |
| cobblestone, cobbled_deepslate | `#c:cobblestones`, `#c:cobblestones/deepslate` |
| ender_pearl, nether_star, wheat | `#c:ender_pearls`, `#c:nether_stars`, `#c:crops/wheat` |

Everything else stays exact.

- [ ] Add game test `recipesUseSharedTags`: for every `immortalpath` crafting recipe, no `Ingredient.getValues()` entry is an `Ingredient.ItemValue` of an item in the left column, and every `TagValue` tag is non-empty. Also assert the `jian` recipe still matches iron ingot, iron ingot, stick, lapis.
- [ ] Run tests; expect this one to fail on exact items.
- [ ] Apply the map once, inside `recipe()`, so all three scripts get it. Regenerate. Tests pass.

### Task 3: Jade readouts

**Files:** Create `compat/Readouts.java`, `compat/JadeCompat.java` (under `src/main/java/com/immortalpath/`); modify `build.gradle`, `SectContent.java` (add `public String sect()` to `SectGateBlock`), `gen_assets.py` (lang), `Tests.java`.

**Interfaces (`Readouts`, common code, no Jade imports):**
- `static Component seal(BlockState state)`: `jade.immortalpath.seal_charge` with `CHARGE`, or `jade.immortalpath.seal_spent` at 0.
- `static Component grave(MinecraftServer server, @Nullable UUID owner)`: `jade.immortalpath.grave_owner` with the profile-cache name, else `jade.immortalpath.grave_unknown`.
- `static List<Component> gate(SectContent.SectGateBlock block, int sectWins)`: `entity.immortalpath.master_name_<sect>`, `jade.immortalpath.gate_challenge`, `jade.immortalpath.gate_wins` with `sectWins`.

- [ ] Ask approval to download `Jade-1.21.1-NeoForge-15.11.0.jar` (Modrinth, 738,061 bytes), `jei-1.21.1-neoforge-19.76.1.484.jar` (7,104,181 bytes) and `emi-1.1.24+1.21.1+neoforge.jar` (1,111,538 bytes).
- [ ] In `build.gradle` add a `https://api.modrinth.com/maven` repository limited to group `maven.modrinth`, and `compileOnly` `maven.modrinth:jade:15.11.0+neoforge`, `maven.modrinth:jei:19.76.1.484`, `maven.modrinth:emi:1.1.24+1.21.1+neoforge`.
- [ ] Write tests `sealReadoutShowsChargeOrSpent` (charge 60 and 0 give the two keys) and `graveReadoutSurvivesUnknownOwner` (null and a random UUID give `grave_unknown`). Run; fail.
- [ ] Implement `Readouts`. Tests pass.
- [ ] Implement `JadeCompat` (`@WailaPlugin`, `IWailaPlugin`): block components for `Seals.SealBlock`, `Regression.GraveBlock`, `SectContent.SectGateBlock`; a server data provider sends the grave line and the viewer's `sectWins`, since clients lack the grave owner. Add the `config.jade.plugin_immortalpath.*` lang keys.
- [ ] Build and tests pass.

### Task 4: JEI and EMI info pages

**Files:** Create `compat/Info.java`, `compat/JeiCompat.java`, `compat/EmiCompat.java`; modify `gen_assets.py` (lang), `Tests.java`.

**Interfaces:** `Info.key(Item item)` returns `"info.immortalpath." + path`.

- [ ] Write test `everyUncraftedItemSaysHowToGetIt`: every `immortalpath` item that no recipe produces has `Info.key(item)` in `assets/immortalpath/lang/en_us.json` (read as a classpath resource). Run; the failure lists the items.
- [ ] Write one info line per listed item, stating its source as the code and loot scripts have it now. Read the source for each; do not guess drop rates. Tests pass.
- [ ] `JeiCompat` (`@JeiPlugin`): `addIngredientInfo` for every mod item where `I18n.exists(Info.key(item))`.
- [ ] `EmiCompat` (`@EmiEntrypoint`): one `EmiInfoRecipe` per the same items, id `immortalpath:/info/<path>`.
- [ ] Build and tests pass.

### Task 5: Real client checks

Temporary harness and throwaway world, both deleted afterwards.

- [ ] List Sodium, Embeddium, Iris and one shader pack (current 1.21.1 NeoForge files with sizes) and ask approval to download; put jars in `run/mods`.
- [ ] Jade, JEI, EMI: seal, grave and gate readouts; info pages; with JEI and EMI together, one page per item.
- [ ] HUD with Jade showing and a boss fight, at 320x240: qi bar and boss bars unobscured.
- [ ] Sodium, then Embeddium, then Iris with the shader pack on: skill effects, boss effects and skies, boss bars, flashes, the sky realm, see-through spirits; first and third person. Screenshot each.
- [ ] Fix what breaks in the `*Client` classes, rerun tests. If a fix means rewriting how effects are drawn, stop and ask.
- [ ] Remove the jars, harness and world.

### Task 6: Handover

- [ ] Update `HANDOVER.md`: the compat classes, tag map, what was checked with which versions, what was not (multiplayer, REI, anything else). Re-read the file first; other work has been changing it.
- [ ] Run `./gradlew build runGameTestServer --console=plain` once more; report the count.
