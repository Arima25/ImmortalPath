# Mortal story arc and environmental lore

Owner's request, 2026-12-30 (spec and a follow-up expansion). Build after the sects, wanderers and karma work has
finished, on top of it.

## Rules
- Short pieces only: tablets of 3 to 5 lines, boss and wanderer lines, item tooltips, a Chronicle tab on the
  character screen. No walls of text, no new HUD.
- Every English line has its Chinese one. One summary page in the Wanderer's Primer.
- Original names and story.

## Premise: the Sealed Sky Covenant
The mortal world and the Sky Isle were one. The Heaven-Severing War left something under the mortal world that was
not killed. Those who could, left: they took the isle up with them and barred the gate. Suruhtra was left at the foot
of the stair so that only one with a true mortal foundation, who can outlast heaven's tribulation, goes up.
The danger below is never named in the mortal arc; it is the hook for later.

## The three courts answer the same seal
| Court | What it saw or wanted | What it became |
| --- | --- | --- |
| Loom Pavilion (Lan Zhen) | Saw the old calamity fed by borrowed power | Body refinement and the five elements, no pills |
| Thunder Court (Thunder Lord Kang) | Hoards the last heavenly lightning | Forces disciples past mortal limits; proud, afraid of prodigies |
| Ghost Valley (White Bone Ghost Devil) | Would not wait out a mortal lifespan | Binds souls to cheat the gate and death |

Each court's tablets mention at least one of the other two.

## Chapters (`StoryArc`, `storyChapter` 0 to 5)
| # | Name | Starts when | Points the player to |
| --- | --- | --- | --- |
| 0 | Dust and Mortal Blood | first join with the Primer | a night survived, a wanderer or compound, Three Flowers |
| 1 | The Three Great Shadows | Three Flowers | a rumour of one court, reputation, alchemy, elemental rites |
| 2 | Shattering the Courts | Five Energies | one court master, weapon trial, alchemy 5; masters drop remnant fragments |
| 3 | Warden of the Sealed Gate | Ultimate Pinnacle | Suruhtra; the `ascension_stele` and the final fragment |
| 4 | Trial of Nine Heavens | tribulation begun under open sky | four waves and the mirror; Qi Condensation, Dao path |
| 5 | First Step Above the Clouds | arrival on the isle | one arrival line and the Immortal hook |

The existing realm gates stay as they are; chapters only follow them. A chapter never goes down within a life.

## State
In `Cultivation`: chapter and this life's master kills reset on regression. Read lore entries, `seenBosses` and
`slainBy` are kept through it. `RecordCodecBuilder` allows 16 fields, so these go in one group of their own.

## Lore sites and tablets (`LoreSites`, `LoreSteleBlock`)
Small structures, 11x11 to 15x15, rare: Broken Sword Shrine (Loom), Charred Lightning Crater (Thunder), Sunken Bone
Cairn (Ghost), Ancient Battlefield (a talisman, blank formation flag or rumour scroll). Tablets also stand in the
three courts and beside wanderer camps. Reading opens a parchment screen, records the entry, and pays insight once
per entry for good, so a regression cannot farm it.

## Past-life echoes
The grave gets a stele with the highest realm, the sect pledged to and the killer. A boss met or lost to in an
earlier life says one deja-vu line, once per encounter:
- Lan Zhen: "Strange... your stance feels like an old friend I have never met."
- White Bone Ghost Devil: "Your soul tastes... familiar. Have you died for me before, little cultivator?"
- Suruhtra: "Impossible. I know that look in your eyes. How many times have you stood before this gate?"
- Thunder Lord Kang: "That face. I burned it once. Heaven does not return what I take."

## Tablet text (English draft)
**Covenant I, the broken shrine.** "When heaven was cut, not all that fell was dead.
We could not slay it. We could only leave.
Forgive us, you who are born beneath."

**Covenant II, the warden.** "He asked to stay. Let the gate have his fire.
None shall climb who has not been broken and held.
The sky cannot carry a hollow foundation."

**Loom.** "I saw the pill-takers burn at the war's end, all at once, from within.
Forge the body. Borrow nothing.
The Thunder Court calls this slowness. Let them."

**Thunder.** "Nine strikes were caught in bronze when heaven closed. Five remain.
Give them only to the gifted, and watch the gifted.
One who rises too fast rises past us."

**Ghost.** "My lamp ran short before my foundation was built.
The gate asks for a life I did not have.
So I borrowed another. Then another."

**Battlefield.** "We held the stair three days so the isle could rise.
No one came back down for us.
Do not wake what we are lying on."

**Stillwater Pendant tooltip.** "Cold as the water under the world. It remembers being left."

## Tests
Chapters 0 to 5; Chronicle kept through regression and chapter reset by it; insight paid on first read only; a
boss's line fires when `slainBy` holds it and not otherwise.
