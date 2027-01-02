"""Deterministic, tileable Beast-Star materials, bilingual names and forge recipes."""
import math
import random
from PIL import Image, ImageDraw
from gen_path import add_to_tag
from gen_passage import biome
from gen_trials import self_drop

M = "immortalpath"
BLOCKS = {
    "primordial_bark_log": ("Primordial Bark Log","太古树皮木","493224"),
    "ironwood_heart": ("Ironwood Heart","铁木髓","9b4e23"),
    "ironwood_beam": ("Ironwood Beam","铁木梁","724326"),
    "star_moss_carpet": ("Star Moss Carpet","星苔毯","419346"),
    "hanging_amber_vine": ("Hanging Amber Vine","垂琥珀藤","889531"),
    "giant_bracket_fungus": ("Giant Bracket Fungus","巨灵芝","d87b29"),
    "biolum_canopy_leaves": ("Luminous Canopy Leaves","荧光冠叶","176444"),
    "star_iron_ore": ("Star-Iron Ore","星铁矿","54463d"),
    "amber_star_crystal": ("Amber Starlight Crystal","琥珀星晶","ffa71e"),
    "weathered_beast_totem": ("Weathered Beast Totem","斑驳兽图腾","6c6740"),
    "petrified_bronze": ("Petrified Bronze","化石青铜","704730"),
    "obsidian_buttress": ("Mossbound Obsidian Root","苔覆曜根","29242b"),
    "marrow_lily": ("Marrow Lily Pad","髓根莲叶","397847"),
    "primal_mineral_spring_fluid": ("Primal Mineral Spring","太初灵泉","36baa5"),
}
ITEMS = {
    "blood_resin_sap": ("Blood Resin Sap","血树脂","d44118"),
    "ironwood_shaft": ("Ironwood Shaft","铁木枪杆","a66324"),
    "ironwood_dummy": ("Ironwood Training Dummy","铁木练功桩","87512a"),
    "star_iron_spear": ("Star-Iron Hunting Spear","星铁猎枪","ffad33"),
    "star_iron_mail": ("Star-Iron Mail","星铁甲","4e978d"),
    "resin_poultice": ("Blood Resin Poultice","血脂膏","eed091"),
}
BEASTS = {
    "gale_hawk": ("Canopy Gale-Hawk","冠林风隼"), "iron_bark_boar": ("Iron-Bark Boar","铁皮豕"),
    "root_stalker": ("Root-Stalker Panther","伏根豹"), "star_mantis": ("Star-Mantis Reaver","星刃螳螂"),
    "mire_drake": ("Marrow Mire-Drake","髓沼蛟"), "spore_beetle": ("Venom-Spore Beetle","毒孢甲虫"),
    "thunder_stag": ("Thunder-Horn Stag","雷角鹿"), "crag_tyrant": ("Crag-Scale Ape-Tyrant","岩鳞猿王"),
    "star_ridge_sovereign": ("Star-Ridge Sovereign","星岭兽皇"),
}
BIOMES = {
    "ancient_forest": ("World-Pillar Ancient Forest","擎天古林",0x799762),
    "ridges": ("Star-Crystal Jagged Ridges","星晶峭岭",0xffcd7a),
    "swamp": ("Marrow-Root Swamp","髓根沼泽",0x648579),
    "apex_grounds": ("Bone-Ring Apex Grounds","兽骨环地",0xc78758)
}
TRAITS = {
    "iron_hide": ("Iron-Hide","铁皮","a7b2a3"), "gale_claw": ("Gale-Claw","风爪","ffe07d"),
    "shadow_sinew": ("Shadow-Sinew","影筋","26b673"), "star_edge": ("Star-Edge","星刃","ace9ff"),
    "tide_scale": ("Tide-Scale","潮鳞","29acac"), "star_venom": ("Star-Venom","星毒","acc831"),
    "storm_marrow": ("Storm-Marrow","雷髓","b8a2ff"), "crag_breaker": ("Crag-Breaker","碎岩","ff632f")
}
for tier,han,traits in [("low","下",["star_venom"]),("mid","中",list(TRAITS)[:-1]),("peak","极",["storm_marrow","crag_breaker"])]:
    for trait in traits:
        en,zh,colour=TRAITS[trait]
        for item,label,title in [("beast_blood_essence","Beast Blood-Essence","兽血精华"),("tempering_pill","Tempering Pill","淬体丹")]:
            ITEMS[f"{item}_{tier}_{trait}"]=(f"{en} {label} ({tier.title()})",f"{han}品{zh}{title}",colour)


def words(i):
    out={f"{category}.{M}.{name}":v[i] for category,group in
         [("block",BLOCKS),("item",ITEMS),("entity",BEASTS)] for name,v in group.items()}
    out.update({f"biome.{M}.beast_star_{k}":v[i] for k,v in BIOMES.items()})
    out.update({f"star.{M}.{k}":v[i] for k,v in {
        "warning": ("Almost nothing here is weak enough to spare you. Stay low, stay quiet, and temper your bones.","此地几无弱者。伏低，噤声，淬炼筋骨。"),
        "blessed": ("Star-Blooded Arrival · 15% current resistance and faster absorption for one day","星血降临 · 一日内星流抗性提高15%，加速吸收"),
        "pressure": ("An overwhelming pressure locks onto the horizon...","天边传来无边威压……"),
        "steep": ("Use in a mineral spring or fire with resin sap and an amber crystal.","入灵泉浸炼，或配树脂与星晶入丹炉。"),
        "temper": ("%s absorbed · Body stage %s","已吸收%s · 淬体%s阶"),
        "trial": ("Blood Trial · The Bone Ring awakens","血试 · 兽骨环地苏醒"),
        "occupied": ("Clear the ring before calling its guardian.","先清理兽骨环地，再召唤守护者。"),
        "broken": ("Posture broken","架势崩溃"),
    }.items()})
    out[f"screen.{M}.body_stage"]=("Body Tempering %s","淬体%s阶")[i]
    out[f"fluid_type.{M}.primal_mineral_spring_fluid"]=BLOCKS["primal_mineral_spring_fluid"][i]
    for k,v in {
        "iron_hide": ("Iron-Hide · +20 posture, +2 toughness","铁皮 · 架势上限提高20，韧性提高2"),
        "gale_claw": ("Gale-Claw · Quicker steps and strikes","风爪 · 缩短虚空步冷却，加快攻击"),
        "shadow_sinew": ("Shadow-Sinew · Longer steps, stronger ambushes","影筋 · 虚空步更远，伏击更强"),
        "star_edge": ("Star-Edge · Stronger arts and parry counters","星刃 · 增强武技与招架反击"),
        "tide_scale": ("Tide-Scale · Restores Qi, clears bleed and poison","潮鳞 · 恢复气力，化解流血与中毒"),
        "star_venom": ("Star-Venom · Purges poison each second","星毒 · 每秒清除中毒"),
        "storm_marrow": ("Storm-Marrow · Harnesses full Qi, resists lightning","雷髓 · 气盛增伤，抵御雷电"),
        "crag_breaker": ("Crag-Breaker · +2 attack damage","碎岩 · 攻击伤害提高2")
    }.items():
        out[f"star.{M}.trait.{k}"]=v[i]
    out[f"screen.{M}.body_detail"]=("Tempering %s/600  ·  Max posture %s","淬体进度 %s/600  ·  架势上限 %s")[i]
    out[f"screen.{M}.body_max"]=("Fully tempered  ·  Max posture %s","淬体圆满  ·  架势上限 %s")[i]
    if i:
        out["guide.immortalpath.page_44"]="§l兽骨血试§r\n\n空手触碰环地中央图腾，挑战碎涅猿王。\n\n攀藤时空手触碰藤蔓可向前荡出。将星毒兽血与毒莲炼成毒膏。"
        for k,v in zip(["hunt","domain","crystal"],["灵兽蓄力","上古领域逼近","星晶低鸣"]):
            out[f"subtitles.{M}.star.{k}"]=v
        for page,v in enumerate(["§l兽星洪流§r\\n\\n建议结丹后进入。沿图腾西侧藤蔓下行，南方沼泽边缘有幼虫。东北方是兽骨环地。",
            "§l辨风§r\\n\\n金光上升处施展虚空步。横风压身，淬体加快四分之一。图腾旁打坐更佳。红光示警，速避。",
            "§l血浴§r\\n\\n在灵泉中用兽血，或配一份树脂与一枚星晶入丹炉炼丹。按I查看淬体，死后仍保留。",
            "§l狩猎§r\\n\\n白光可挡，红光与金颚须闪。跃过猿王震波，重击破甲。古木树脂可入泉茶或裹羊毛制膏。"],40):
            out[f"guide.{M}.page_{page}"]=v.replace("\\n","\n")
    return out


def tile(name,hexcode,frame=0):
    base=bytes.fromhex(hexcode)
    rng=random.Random(name)
    img=Image.new("RGBA",(16,16))
    d=ImageDraw.Draw(img)
    def shade(n):
        return tuple(max(0,min(255,int(v*n))) for v in base)
    for x in range(16):
        for y in range(16):
            tone=.9+.22*rng.random()
            if name in ("primordial_bark_log","ironwood_heart","obsidian_buttress","ironwood_beam"):
                tone+=.24*math.sin(2.36*x+math.sin(y*.393))+.14*math.cos(.785*x)
                if x in (0,7,13): tone*=.55
            if name=="giant_bracket_fungus": tone+=.3*math.sin(y*1.18+.5*math.cos(x*.39))+.18*(y<3)
            if name=="primal_mineral_spring_fluid": tone+=.15*math.sin(y*.785+1.5*math.sin(x*.785+frame*math.pi/4))
            if name=="amber_star_crystal": tone+=.3*math.sin((x+y//3)*1.57)+.27*math.cos(x*.39)
            if name=="petrified_bronze": tone+=.14*math.sin(.78*y+math.sin(x*.39))
            d.point((x,y),shade(tone))
    if name in ("biolum_canopy_leaves","star_moss_carpet","obsidian_buttress"):
        for n in range(62 if name!="obsidian_buttress" else 18):
            x,y=rng.randrange(16),rng.randrange(16)
            c=rng.choice(["#165337","#4b913b","#217450","#0c3c30","#86a739"])
            d.line((x,y,x+1,y-1),c,2)
            if name=="biolum_canopy_leaves" and n%2==0: d.point((x,y),(0,0,0,0))
            if n%19==0: d.point((x,y),"#ffd45c")
    if name=="hanging_amber_vine":
        img=Image.new("RGBA",(16,16))
        d=ImageDraw.Draw(img)
        for y in range(16):
            x=int(7+math.sin(y*.785)*2)
            d.line((x,y,x+2,y),"#674521")
            if y%4==0: d.line((x+1,y,x+(-4 if y%8 else 6),y+3),"#6e9833",3)
            if y%5==1: d.rectangle((x,y,x+1,y+2),"#ffbd32")
    if name in ("star_iron_ore","amber_star_crystal","petrified_bronze"):
        for j in range(11):
            x,y=rng.randrange(16),rng.randrange(16)
            d.line((x,y,x+2,y-3),"#327068" if name=="petrified_bronze" else "#be6528",3)
            if name!="petrified_bronze": d.line((x,y,x+2,y-3),"#ffdc77",1)
    if name=="weathered_beast_totem":
        d.rectangle((0,0,15,15),outline="#be894c",width=2)
        for sign in (-1,1):
            def path(points,colour):
                d.line([(int(7.5+sign*x),y) for x,y in points],colour,2)
            path([(6,3),(1,6),(1,11),(4,13),(5,9)],"#28282a")
            path([(6,6),(3,7)],"#ffcd47")
            path([(6,11),(4,10)],"#73abaa")
    if name=="marrow_lily":
        for x in range(0,16,5): d.line((8,8,x,0),"#95ae46")
    return img


def icon(name,colour):
    im=Image.new("RGBA",(16,16))
    d=ImageDraw.Draw(im)
    ink="#251923"
    light="#ffe29b"
    c="#"+colour
    if "shaft" in name or "spear" in name or "dummy" in name:
        d.line((2,14,12,4),ink,4)
        d.line((2,14,12,4),c,2)
        if "spear" in name:
            d.polygon([(8,6),(10,2),(15,0),(14,5),(10,7)],"#75bbb0",ink)
            d.line((10,6,14,1),light)
            d.line((8,7,4,6),"#de5224",2)
        if "dummy" in name:
            d.line((5,3,13,11),ink,4)
            d.line((5,3,13,11),"#efaa43",2)
    elif "mail" in name:
        d.polygon([(0,4),(4,1),(7,4),(9,4),(12,1),(15,4),(14,8),(12,7),(12,14),(3,14),(3,7),(1,8)],c,ink)
        for y in (4,7,10): d.line((3,y,8,y+3,12,y),light)
    elif "poultice" in name:
        d.rounded_rectangle((1,4,14,12),3,c,ink)
        d.rectangle((6,5,9,11),"#a53327")
    else:
        vial="essence" in name
        d.ellipse((2,4 if vial else 2,13,14),ink)
        d.ellipse((3,5 if vial else 3,12,13),"#8d1c21" if vial else c)
        if vial:
            d.rectangle((5,1,10,5),c,ink)
            d.line((4,9,8,7,12,9),c,2)
        d.arc((4,5,11,12),110,246,light,2)
        d.point((9,6),"#ffffff")
        for i in range(3 if "peak" in name else 2 if "mid" in name else 1):
            d.line((10+2*i,12,10+2*i,14),light)
    return im


def build(A,D,put,png,lang,recipe):
    lang.update(words(0))
    key="beast_star_current"
    h=M+":"
    put(D/f"dimension_type/{key}.json",{"ultrawarm":False,"natural":False,"coordinate_scale":1.0,
        "has_skylight":True,"has_ceiling":False,"ambient_light":.13,"monster_spawn_light_level":0,
        "monster_spawn_block_light_limit":0,"piglin_safe":True,"bed_works":True,"respawn_anchor_works":False,
        "has_raids":False,"logical_height":320,"min_y":0,"height":320,
        "infiniburn":"#minecraft:infiniburn_overworld","effects":h+key})
    put(D/f"dimension/{key}.json",{"type":h+key,"generator":{"type":h+"immortal_shore","land":"beast_star",
        "biome_source":{"type":h+"beast_star"}}})
    for k,(_,_,fog) in BIOMES.items():
        biome(put,D,"beast_star_"+k,0xef9f4e,fog,0x76a93c,0x20614a,0x338679,[])
    # Retain the old key for previously saved fixed biome sources. Ambient encounters belong to the director.
    biome(put,D,key,0xef9f4e,0xeab461,0x76a93c,0x20614a,0x338679,[])
    for name,(_,_,colour) in BLOCKS.items():
        texture=h+"block/"+name
        path=A/f"textures/block/{name}.png"
        liquid="spring_fluid" in name
        image=tile(name,colour)
        if liquid:
            image=Image.new("RGBA",(16,128))
            for f in range(8): image.paste(tile(name,colour,f),(0,16*f))
            put(path.with_suffix(".png.mcmeta"),{"animation":{"frametime":4,"interpolate":True}})
        png(path,image)
        put(A/f"blockstates/{name}.json",{"variants":{"":{"model":texture}}})
        model={"parent":"minecraft:block/cube_all","textures":{"all":texture}}
        if liquid: model={"textures":{"particle":texture}}
        if "vine" in name: model={"parent":"minecraft:block/cross","textures":{"cross":texture},"render_type":"minecraft:cutout"}
        if "leaves" in name: model["render_type"]="minecraft:cutout_mipped"
        if name in ("star_moss_carpet","marrow_lily"): model={"parent":"minecraft:block/carpet","textures":{"wool":texture}}
        put(A/f"models/block/{name}.json",model)
        if liquid: continue
        put(A/f"models/item/{name}.json",{"parent":texture} if "vine" not in name else
            {"parent":"minecraft:item/generated","textures":{"layer0":texture}})
        loot=self_drop(name)
        if name=="primordial_bark_log":
            loot["pools"].append({"rolls":1,"conditions":[{"condition":"minecraft:random_chance","chance":.23}],
                                  "entries":[{"type":"minecraft:item","name":h+"blood_resin_sap"}]})
        put(D/f"loot_table/blocks/{name}.json",loot)
        if name in ("ironwood_heart","ironwood_beam","primordial_bark_log","obsidian_buttress"): add_to_tag(put,D,"mineable/axe",h+name)
        if name in ("star_iron_ore","amber_star_crystal","weathered_beast_totem","petrified_bronze"): add_to_tag(put,D,"mineable/pickaxe",h+name)
    add_to_tag(put,D,"needs_iron_tool",h+"star_iron_ore")
    add_to_tag(put,D,"climbable",h+"hanging_amber_vine")
    for name,(_,_,colour) in ITEMS.items():
        png(A/f"textures/item/{name}.png",icon(name,colour))
        put(A/f"models/item/{name}.json",{"parent":"minecraft:item/"+("handheld" if "spear" in name else "generated"),
                                         "textures":{"layer0":h+"item/"+name}})
    for tier in ("low","mid"):
        recipe(f"star_venom_{tier}",[h+f"beast_blood_essence_{tier}_star_venom",h+"venom_lily"],"venom_paste",2 if tier=="low" else 4)
    for item,ingredients,count in [
        ("ironwood_beam",["ironwood_heart"],4),("ironwood_shaft",["ironwood_heart"]*2,3),
        ("ironwood_dummy",["wooden_dummy","ironwood_heart","ironwood_beam"],1),
        ("star_iron_spear",["ironwood_shaft","star_iron_ore","amber_star_crystal"],1),
        ("star_iron_mail",["star_iron_ore"]*6+["amber_star_crystal"]*2,1),
        ("resin_poultice",["blood_resin_sap","minecraft:white_wool"],2)]:
        recipe(item,[v if ":" in v else h+v for v in ingredients],item,count)
