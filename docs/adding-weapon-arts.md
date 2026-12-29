# Adding your own weapon arts

## How an art fires now
Z sends `Network.UseSkill(-1)`, then `Skills.weaponArt(player)` picks an art from the held weapon's kind
(`Mastery.weapon(stack)`): SWORD, SPEAR, BOW, FAN or UMBRELLA.

## Add an art
1. Add a value to the **end** of `Skills.Skill`. The order is stored in save files (as bits of one int, so 32 at most).
2. Return it from the switch at the top of `Skills.weaponArt`, and call your effect from the second switch.
   `spend(...)` already handles learning, rank, energy and cooldown.
3. In `gen_assets.py`, add its manual cover (`manuals`), recipe, and `skill.immortalpath.<id>` and
   `item.immortalpath.manual_<id>` names, then run `python gen_assets.py`.

The manual item registers itself, and the Lantern Elder teaches the new art automatically.

## One art per weapon rather than per kind
Weapons of one kind share an art: jian, dao, great sabre and daggers all use Severing Arc. To give the jian
its own, check the item first in `weaponArt`, for example `player.getMainHandItem().is(Arsenal.JIAN.get())`.

## Animations
The mod has no animation system yet, and arts play only particles and sounds. Epic Fight animations would
need Epic Fight added as a build dependency. The weapon styles are set in
`data/immortalpath/capabilities/weapons/` (written by `gen_arsenal.py`).

## Input
Right-click is already used by the fan (wind blade), jian and umbrella (guard), throwing knife and sleeve darts.
An art bound to Shift + right-click needs to override those, so a key is the simpler choice.
