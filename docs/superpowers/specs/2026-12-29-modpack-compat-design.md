# Modpack compatibility: design

## Intent
Players can drop the mod into a modpack without crashes, invisible effects, blocked recipes or a cluttered
screen. Recipe viewers, performance renderers and Jade come first. We only claim what has been tested.

## Approaches
1. No integrations: shared material tags, tooltips, test and fix. Smallest; Jade shows little beyond names.
2. **Chosen:** 1, plus optional Jade readouts and JEI/EMI "how to get it" pages in place of tooltips.
3. 2 plus Curios, a settings file, animation libraries and a guidebook. Much bigger and changes play.

## What changes
- **Recipes:** ingredients use shared tags where one exists (iron and gold ingots, iron nuggets, sticks,
  leather, string, feathers, gems, cobblestone). Others stay as exact items. Edited in the asset scripts.
- **Jade:** looking at a seal shows its charge, a grave shows whose it is, a sect gate shows what it asks of you.
- **JEI and EMI:** an information page for each item with no crafting recipe, saying how to get it. One page
  per item even when both viewers are installed. Text goes through translation keys.
- **REI:** recipes only.
- **Renderers:** test with Sodium, with Embeddium, and with Iris plus one shader pack. Check custom effects,
  boss bars, screen flashes, the sky realm and see-through spirits. Fix what breaks. If a fix means rewriting
  how effects are drawn, stop and ask first.
- **HUD:** check the qi bar and boss bars with Jade showing, including at 320x240.

## Constraints
- Every integration is optional: the mod and its game tests run with none of them installed.
- No mixins. Nothing new on the game screen.

## Not doing
Curios, settings file, playerAnimator, GeckoLib, Patchouli, AppleSkin (pills restore no hunger), a custom REI
page, and any claim about mods that were not tested. NPCs using Epic Fight weapons and arts is a separate
design, written after this one.

## Done means
Build and game tests pass; a game test shows a tagged recipe crafts; client checks done with each mod above,
then those jars removed; `HANDOVER.md` updated, including its out-of-date Ghost Devil status; anything not
checked is listed (multiplayer, REI).

## Downloads
Building needs the Jade, JEI and EMI interface libraries. Testing needs the mods and a shader pack in
`run/mods`. Each file, source and size is listed for approval before it is downloaded.
