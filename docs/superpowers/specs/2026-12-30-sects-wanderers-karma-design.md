# Sects, wanderers and karma (mortal realms)

Owner's request, 2026-12-30. Approved with two changes: spirit stones are the currency for herbs and cultivation
goods, and the leader of one's own sect can still be challenged.

## Why
Give the mortal stage choices that matter (who you serve, how you fight) and reasons to travel.

## Approaches
- **Staged (picked):** karma, then sects, then wanderers, each tested. Sects and wanderers both read karma.
- All at once: less scaffolding, much harder to debug.

## Decisions
- New state is one `Social` group inside `Cultivation`, reset on regression.
- Compound residents: one elder and three disciples appear near a compound's gate. Disciples are the existing
  disciple mobs, held calm unless the player is their enemy or has struck them. Crafted gates get none.
- Gate right-click still challenges, members included. A challenge is a sanctioned duel: no standing or karma is
  lost to the sect challenged.
- Sect Token: bought from an elder with 8 spirit stones or 3 herbs. Holding it, right-click an elder or gate to
  pledge. To renounce, sneak and right-click your own elder with a token, twice.
- Trade uses the vanilla trading screen, priced in spirit stones.
- Sects: Loom, Frost, Thunder are righteous; Lantern and Ghost demonic; Cinder and Iron rival each other.
- Heart Demon ambush at 50 on the meter (70 if righteous) on any mortal breakthrough. The mirror must be slain to
  finish.
- Rumors search the courts' placement grid one candidate a tick, so the server never stalls.
- Hollow Edge costs karma on kills while it is in the body.
- Standing, sect, errand and rumors sit on a page off the character screen. No new HUD.

## Fight card: Heart Demon Mirror
- Mini boss, demonic, stands at the challenger's realm. Fights with a copy of the weapon in your hand.
- Rule: it is you; punish the end of its step. Movement: Void-Step blinks. Shape: crossing cuts and a lunge line.
- Arena use: leaves ink afterimages where it stepped. Colours: ink black and violet.
- Moves come from `Moves`, so marks, parry, roll and stagger behave as they do elsewhere. Below half it chains
  a second step.

## Non-goals
No waypoints, no quest log beyond one errand, no change to the court arena rules.
