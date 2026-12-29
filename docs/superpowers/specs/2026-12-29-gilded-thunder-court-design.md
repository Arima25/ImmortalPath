# The Gilded Thunder Court's floating compound

**Why:** Thunder Lord Kang's fight should be a place you climb to, not a gate you click.

**Approved by the owner**
- He stays Thunder Lord Kang of the Gilded Thunder Court. No second boss.
- A staircase climbs from a mountain to a floating compound; disciples guard the way and can be fought.
- Without an invitation you fight your way in.
- He is seen sitting arrogantly on a throne once you are inside, before you step onto the fighting floor.
- Nothing belonging to the White Bone Ghost Devil is touched.

**Approaches**
- Vanilla Jigsaw: cannot make a stair that always reaches the ground. Rejected.
- Block-by-block code: hard to edit. Rejected.
- **Chosen:** NBT templates written by `gen_thunder_court.py`, assembled by a small custom structure type that reads the
  ground height and adds as many stair flights as it takes.

**Layout** (floor = y 0, north is -z, approached from the south)
- Arena 41x41, mandala floor, four 22-tall spires at (±20, ±20), walled, entered through a gatehouse.
- Dais and throne at the north edge; behind it the stair to the Supreme Leader Hall, 8 up.
- Side pagodas at x ±42, the outer gate at z 49, bridges between, stair flights southward from z 56.

**Calls made while building**
- Invitation: a new item, dropped by Gilded Thunder disciples (10%). Disciples ignore its holder until struck.
- An invited guest may stand before the throne; he rises when struck. Anyone else: when they step onto the floor.
- The boss appears once per compound and never returns after death.
- The small thunder court stays, with disciples only; it is where invitations are farmed.
