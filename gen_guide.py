"""The beginner's guide book: its pages, icon and recipe. gen_assets.py calls build(); run on its own to write only
these files. Guide.PAGES must match the number of pages, and Guide.keys() the order of their %s."""
import json
from pathlib import Path
from PIL import Image

ID = "immortalpath"

from gen_final_shores import pages as shore_pages

LANG = {
    **{"guide.immortalpath.page_"+str(53+i):v[0] for i,v in enumerate(shore_pages)},
    "guide.immortalpath.page_45": "§lAshen Spire§r\n\nLook north from the Flying Immortal Platform landing. The castle rises over a lake of white brass. Its throne is empty. The children remember Suruhtra.",
    "guide.immortalpath.page_46": "§lSolar pressure§r\n\nHeat slows recovery. Take shelter in the bronze oasis west of the road. Water roots, frost tea, formations and star-iron help. Touch a brazier to bind your return.",
    "guide.immortalpath.page_47": "§lCreation forge§r\n\nMagma beside a Pill Furnace doubles its pace. Bellows take power from redstone or Qi ink and blow through grates. Blend ash lotus with solar herb for Spark tea.",
    "guide.immortalpath.page_50": "§lBright Cold Realm§r\n\nQi lies in Dragon Veins. Heaven holds the centre and north, Earth the south and east.\n\nPast 1800 blocks is Chaos: elemental arts weaken, blade and heart do not.",
    "guide.immortalpath.page_51": "§lThe Palace§r\n\nInspectors scan ascenders. Surtr's mark or a Void taint means a toll, paid to an Inspector.\n\nOr be righteous, or flee Heaven's vein. Beacons show the way.",
    "guide.immortalpath.page_52": "§lThree Tribes§r\n\nHeaven sells arrays. Earth respects strength: beat its champion. Heart, in the storm, reads intent.\n\nSneak at an Earth elder to forge in an ingot.",
    "guide.immortalpath.page_48": "§lThe empty throne§r\n\nDefeat each child from Tenth to First. Use the glowing seal beneath the bronze arch to ascend. The Firstborn stands at Spirit Void. Save your breath for his domain.",
    "guide.immortalpath.page_49": "§lThe court§r\n\nThe eastern wing holds Talos. Seek Prometheus west of the fourth court. Bring four ember quartz or four sun iron. The northern court hosts Agni. Watch for Sekhmet and the silent sword.",
    "guide.immortalpath.page_44": "§lBlood Trial§r\n\nTouch the Bone Ring's central totem empty-handed to challenge a Nirvana Shatterer.\n\nUse a vine empty-handed while climbing to swing. Mix Star-Venom blood with Venom Lily for paste.",
    "guide.immortalpath.page_40": "§lBeast-Star Current§r\n\nCore Formation or higher. Leave the Stone Totem by the west vines. Seek young beetles at the southern marsh edge. To the northeast lies the Bone Ring.",
    "guide.immortalpath.page_41": "§lRead the wind§r\n\nVoid-Step in rising gold to ride it up. In level streaks you jump less and temper 25% faster. Meditate beside a carved totem. When the edge burns red, hide or flee.",
    "guide.immortalpath.page_42": "§lBlood bath§r\n\nUse beast blood in a warm spring. For more, fire it with one resin sap and one amber crystal in a Pill Furnace. Take the pill. Your body stage on I outlasts death.",
    "guide.immortalpath.page_43": "§lHunting signs§r\n\nParry white. Dodge crimson and gold jaws. Jump the ape's ring. Crack bronze shells with a heavy hit.\n\nCut ancient bark for sap. Brew it in spring tea or bind it in wool.",
    "item.immortalpath.beginner_guide": "Wanderer's Primer",
    "guide.immortalpath.page_1": "§lWanderer's Primer§r\n\nYou are a mortal. The road goes:\n\n1. Mortal\n2. Three Flowers\n3. Five Energies\n4. Ultimate Pinnacle\n5. Qi Condensation\n\nThe sky isle opens at the fourth.",
    "guide.immortalpath.page_2": '§lFirst keys§r\n\n%s: your character sheet. Realm, progress, arts.\n\n%s: roll out of danger.\n\nTap %s with a weapon to parry.\n\nWhite mark: parry.\nRed mark: get away.',
    "guide.immortalpath.page_3": '§lGrowing§r\n\nTwo things move you up.\n\n§lComprehension§r fills as you fight, use arts and meditate. It stops at a §lbottleneck§r.\n\nThen §lcombat insight§r: fully charged melee hits on monsters.',
    "guide.immortalpath.page_4": '§lMeditation§r\n\nHold %s and stand still on the ground.\n\nIt restores strength and teaches a little.\n\nOnly a mortal can break through this way.',
    "guide.immortalpath.page_5": '§lFaster study§r\n\nSpirit Stele: 2 deepslate cobble, amethyst, gold ingot. Once a day, a quarter of your gauge.\n\nMarrow Washing Pill: 2 dew grass, beast core.',
    "guide.immortalpath.page_6": '§lMortal to Three Flowers§r\n\nFill your gauge.\nLand 10 charged hits.\nThen meditate a few seconds.\n\nThe first flower brings a lightness step.',
    "guide.immortalpath.page_7": '§lSects§r\n\nSect gates stand in the wild. Cinder Gate can be made: 2 stone bricks, iron ingot, charcoal.\n\nTouch a gate to challenge. Beat the disciples first, then the elder.',
    "guide.immortalpath.page_8": "§lUp to Five Energies§r\n\nFull gauge and insight, then read a writing.\n\n§lThree Flowers:§r an elder's scroll.\n\n§lFive Energies:§r a seal, but Pinnacle asks far more. Turn the page.",
    "guide.immortalpath.page_9": "§lUltimate Pinnacle§r\n\nA seal alone will not open it. You also need:\n\n1. A weapon art at 5.\n2. Alchemy at 5.\n3. One great sect master felled, in this life.",
    "guide.immortalpath.page_10": "§lThe weapon trial§r\n\nEach level costs more. At the edge of 5, fell an elite (a chieftain, elder or ravager) with that weapon alone.\n\nBegin on an unhurt foe. No switching, other arts or help.",
    "guide.immortalpath.page_11": "§lAlchemy§r\n\nRefining teaches: qi, mending, antidote and marrow pills, and venom paste.\n\nRarer brews teach more. Each level asks more than the last. Level 5 is many furnaces.",
    "guide.immortalpath.page_12": '§lArts§r\n\nManuals teach arts. Craft or find them.\n\nEquip them and set their keys on the sheet (%s).\n\nWeapon art: %s.\n\nStronger foes hit far harder. Run if you must.',
    "guide.immortalpath.page_13": '§lDeath§r\n\nDying does not end you. You return to the start of your road, keeping arts, mastery and alchemy, and learn faster.\n\nYour things wait in a grave where you fell. This book can be bound again: a book and a stick.',
    "guide.immortalpath.page_14": '§lThe three great seats§r\n\nThunder: above mountain peaks.\nLoom: high meadows and old woods.\nGhost: a chasm in dark woods or swamp.\n\nTheir masters are deadly. An invitation lets you walk in.',
    "guide.immortalpath.page_15": '§lTo the sky isle§r\n\n1. Reach §lUltimate Pinnacle§r.\n\n2. You are given an Ascension Talisman. (Lost it? Gold ingot, amethyst, feather.)\n\n3. Use it while in the Overworld.',
    "guide.immortalpath.page_16": '§lOn the isle§r\n\nIt is a land of great beasts.\n\nThe talisman takes you home again at any time.\n\nBefore the gate waits Suruhtra, a giant of fire. The gate stays shut while he fights you.',
    "guide.immortalpath.page_17": "§lThe Ascension Gate§r\n\nBe at Pinnacle with a full gauge and full insight, then touch the gate. Outlive the tribulation, and you reach Qi Condensation.\n\nSuruhtra's stele forgives a missing gauge or insight.",
    "guide.immortalpath.page_18": '§lBeyond§r\n\nPast the gate is the Void. It crushes anyone who enters without a ship.\n\nBuild a Crossing Ship first. Pages 34 to 36 tell how.',
    "guide.immortalpath.page_34": "§lThe Crossing Ship§r\n\nA Shipwright's Cradle takes: 16 timber, 4 sails, 8 plates, 4 flags, 16 ink wire, 16 spirit stones, 1 Void-Heart.\n\nStand logs two blocks out at each corner. Click with an empty hand.",
    "guide.immortalpath.page_35": "§lIts materials§r\n\nPlant bamboo shoots near an aqueduct; a gathering array speeds them.\n\nAt Five Energies, meditate by three elements for residue. Add spirit ash, then fire plates in the pill furnace.",
    "guide.immortalpath.page_36": "§lThe Void-Heart§r\n\nIt lies in a vault under the gate's avenue. Fell a great master, read a remnant and slay Suruhtra.\n\nUse the ship at the gate, board, and enter. Do not look down.",
    "guide.immortalpath.page_37": "§lWaking the root§r\n\nIn Qi Condensation, sneak and stay still by one element:\n\nMetal: ores, anvils\nWood: trees\nWater: water, rain\nFire: lava, a campfire\nEarth: deep stone\n\nThe first to fill is yours for life.",
    "guide.immortalpath.page_19": "§lSects§r\n\nUse a Sect Token on a mountain gate, or on a sect elder, to pledge.\n\nSneak and use an elder for an errand.\n\nElders trade for spirit stones.",
    "guide.immortalpath.page_20": "§lRumors§r\n\nWanderers walk the wilds. Heal the injured with a Mending or Antidote Pill.\n\nThey, and Rumor Scrolls, tell where great courts lie.",
    "guide.immortalpath.page_29": "§lQi-Logic & Herb Arrays§r\n\nInk carries 15 to 0, losing one per step. Flags bridge 18 blocks.\n\nFollow the arrow. Click a relay for delay. Sneak-click to read or send redstone.",
    "guide.immortalpath.page_30": "§lA living battery§r\n\nPlant on Spirit Soil. Pair mint with logs or lotus with water near a powered flag. Ripe herbs give 4–8 Qi.\n\nPick by hand. Rotate crops to renew the soil.",
    "guide.immortalpath.page_31": "§lThe pill line§r\n\nA rising pulse makes a Gleaning Node pick and replant within three blocks. Put a furnace beside it.\n\nFeed ingredients above, fuel beside. Pull pills below.",
    "guide.immortalpath.page_33": "§lTea-Dao & Courtyard Building§r\n\nWater, bitter tea, up to two extras. Add charcoal. Click empty-handed. Pour after 7s.\n\nBuild by plum. Sit at the table rim. See Tea Ledger on your sheet.",
    "guide.immortalpath.page_32": "§lTraps§r\n\nSneak-click a seal to filter. Load a projector and pulse it once per shot.\n\nClick a comparator for health, stored Qi or a pill pulse. Stand the target behind it.",
    "guide.immortalpath.page_28": "§lThe Chronicle§r\n\nOld stones stand in ruins and in the great courts. Read them.\n\nWhat you read is kept on your character sheet, even through death.",
    "guide.immortalpath.page_21": "§lKarma§r\n\nYour deeds mark you righteous or demonic.\n\nA troubled heart raises your own shadow at a breakthrough. Slay it, or take a Clear-Heart Pill.",
}


def data(A, D, put, png):
    icon = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for x in range(3, 14):
        for y in range(1, 15):
            edge = x in (3, 13) or y in (1, 14)
            icon.putpixel((x, y), (38, 30, 52, 255) if edge else (232, 224, 198, 255) if x == 12 else (74, 58, 110, 255))
    for x, y in ((7, 4), (8, 4), (6, 5), (9, 5), (8, 6), (7, 7), (7, 8), (8, 9), (6, 10), (9, 10), (7, 11), (8, 11)):
        icon.putpixel((x, y), (120, 230, 240, 255))
    png(A / "textures/item/beginner_guide.png", icon)
    put(A / "models/item/beginner_guide.json",
        {"parent": "minecraft:item/generated", "textures": {"layer0": f"{ID}:item/beginner_guide"}})
    put(D / "recipe/beginner_guide.json", {"type": "minecraft:crafting_shapeless", "category": "misc",
                                           "ingredients": [{"item": "minecraft:book"}, {"tag": "c:rods/wooden"}],
                                           "result": {"id": f"{ID}:beginner_guide", "count": 1}})


def build(A, D, put, png, lang):
    data(A, D, put, png)
    lang.update(LANG)


if __name__ == "__main__":
    res = Path(__file__).parent / "src/main/resources"
    A, D = res / "assets" / ID, res / "data" / ID

    def put(path, obj):
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(json.dumps(obj, indent=2, ensure_ascii=False), encoding="utf-8")

    def png(path, img):
        path.parent.mkdir(parents=True, exist_ok=True)
        img.save(path)

    data(A, D, put, png)
    words = A / "lang/en_us.json"
    merged = json.loads(words.read_text(encoding="utf-8"))
    merged.update(LANG)
    put(words, merged)
    print("guide written")
