"""Mirror Sea and Star-Grave resources, including the paired spherical panoramas."""
import math, random, json
from PIL import Image, ImageDraw, ImageFilter
from gen_passage import biome
from gen_trials import self_drop
from gen_path import add_to_tag
from gen_ashen_spire import box

P="immortalpath:"
blocks={
"ivory_jade_brick":("白玉砖","daeee4"),"silver_glass_pane":("银琉璃窗","c4f4ff"),
"dome_sky_seal_block":("穹苍界膜","c6faff"),"lotus_pagoda_tile":("莲阁瓦","447780"),
"mirror_pool_water":("镜池水","a6dbeb"),"glowing_lotus_lantern":("浮光莲灯","ffa6c7"),
"pale_lotus_blossom":("素莲花","ffd3ec"),"ancient_stone_vein":("古石地脉","93bbaf"),
"ancient_stone_cluster":("古石晶簇","5a789a"),"void_marrow_calcified":("钙化虚髓","e0cfaf"),
"lost_history_fracture":("遗史裂隙","bcfbff"),"fractured_obsidian_slab":("碎曜石台阶","282037"),
"star_glass_monolith":("星璃巨柱","947edb"),"spatial_thread_block":("空间丝线","ccb0ff"),
"severed_sect_marble":("断宗白石","adaecf"),"void_iron_ore":("虚铁矿","282543"),
"tribulation_shard_cluster":("天劫碎晶","7063be"),"star_glass_ward_core":("星璃阵心","755db6"),
"broken_artifact_pedestal":("残器台","906745"),"drifting_debris_mote":("浮空碎屑","8c85aa"),
"silent_grave_stele":("无声墓碑","46375e"),"tribulation_remnant_core":("天劫遗核","b485ef")}
items={"ancient_stone":"古石","clear_heart_tea":"清心茶","head_realm_slip":"首界遗简",
"broken_immortal_artifact":"残仙器","ancient_dao_slip":"古道简","ascendant_catalyst":"问鼎引","space_cutting_talisman":"裂空符","firmament_cleaver":"斩穹剑"}
mobs={"mirror_lotus_wisp":"镜莲灵","heart_demon_echo":"心魔镜影","xiezhi_sentinel":"獬豸守卫","deep_sea_leviathan":"深海巨兽","hae_lin":"圣师海麟",
"void_remnant":"虚空遗魂","tribulation_wraith":"劫雷幽魂","sect_puppet":"古宗傀儡","rift_devourer":"裂界吞噬者","tomb_sovereign":"无名墓主"}
biomes={"pale_lotus_water_flow":"水流域","pale_lotus_dao_departure":"离道域","pale_lotus_xiezhi_continent":"獬豸大陆",
"star_grave_sect_ruins":"断宗群岛","star_grave_crystal_field":"星璃墓园","star_grave_relic_vaults":"无主遗藏","star_grave_void_rim":"虚空之缘"}
lines={
"guest":("The dome lends you ten minutes. Your first visit grants three stones.","穹苍借你十分钟。初访得三块古石。"),
"expiry":("The dome exhales you onto the platform.","穹苍将你送回飞仙台。"),
"debt":("Vein-Breaker Debt · %s stones due. Pay a Xiezhi Sentinel or Hae Lin.","断脉之债 · 尚欠古石 %s 块。请交给獬豸或海麟。"),
"no_path":("Walk through the Deep Sea first. A thread costs one stone, recall costs ten.","先踏入深海。追迹需一石，回溯需十石。"),
"distortion":("Space folds around you. Find an Ancient Stone before the current takes you.","空间扭曲。快在乱流卷走你之前找到古石。"),
"plane":("Plane of Qi · Touch a silver fracture within twenty seconds.","气之平面 · 二十秒内触摸银色裂隙。"),
"listen":("Cast Spiritual Sense to follow the lost thread.","以神识追索遗史。"),
"seat":("Forgotten Seat · Ancient Force %s. For five minutes the mirror cannot lie.","遗忘之座 · 古力 %s。五分钟内镜幻消退。"),
"history":("The Head Realm birthed Ancient Force. True Lord Hae Nyeong followed the threads of the Vast Cold Heavenly Lord to this buried sea.","古力源自首界。古力真君海宁沿广寒天尊的丝线寻到此海。"),
"lin":("Ten stones for a memory. We stand on a Void Tribulant +1. The whole sea rests in the stomach of a dead Void Tribulant +4.","十石换一段记忆。脚下是虚劫一阶遗体，整片海都在虚劫四阶巨尸胃中。"),
"law":("Take stones from the depths. The veins beneath our islands hold us aloft.","入海采石。岛下地脉托住了我们。"),
"warning":("The shattered firmament does not bar your feet—it simply refuses to let the weak leave with its dead.","碎天不阻来人，却不让弱者带走亡者之物。"),
"lock":("The inscription requires an Ascendant domain.","此印须问鼎领域。"),
"pulse":("A relic vault has opened at X %s, Z %s. Its ward is down.","遗藏开启于 X %s，Z %s。阵法暂失。"),
"insight":("Dao insight · %s","悟道 · %s")}
pages=[
("§lPale Lotus§r\n\nCarry a broken immortal artifact or the Regent’s crown. Shatterers enter by strength. Heart and Heaven paths may visit for ten minutes. The center lies west.","§l素莲镜海§r\n携残仙器或长子日冕入内。碎涅可直入，心道与天道可停留十分钟。中央在西。"),
("§lHistory at sea§r\n\nDive below the lanterns. Carry a stone to breathe. Use one to retrace your steps. Sneak and use ten to return. Break a supporting vein and you owe ten.","§l深海遗史§r\n携古石潜水。用一石追迹，潜行用十石回溯。破坏地脉须十倍偿还。"),
("§lHae Lin§r\n\nSeek the central sanctuary. Cast Spiritual Sense near silver fractures, then touch one. Heaven readings lose thirty percent of their reach beneath the dome.","§l海麟§r\n在中央圣殿附近施展神识，再触摸银色裂隙。穹苍下天道神识范围缩短三成。"),
("§lStar-Grave§r\n\nAnyone can enter. Below Ascendant, shear strips Qi and posture. Shelter within eight blocks of a star-glass core. A vault pulse silences its core for fifteen seconds.","§l星墓§r\n入境无限制。问鼎以下受裂空侵蚀。星璃阵心庇护八格，开藏后停十五秒。"),
("§lThe tomb§r\n\nThe landing vault holds the Nameless Sovereign. A smaller tomb lies north. Step out of the white line when the debris stops. Defeat the guardians for relics.","§l无名墓§r\n落点大墓有无名墓主。小墓在北。碎石凝止时避开白线。击败守卫可获遗物。")]
def words(i):
    result={}
    for prefix,table in (("block",blocks),("item",items),("entity",mobs),("biome",biomes)):
        for k,v in table.items():
            name=k.replace("_"," ").title()
            name={"hae_lin":"Sacred Master Hae Lin","tomb_sovereign":"The Nameless Tomb Sovereign","lost_history_fracture":"[Lost History]","void_marrow_calcified":"Calcified Void Marrow"}.get(k,name)
            result[f"{prefix}.immortalpath.{k}"]=(name,v[0] if prefix=="block" else v)[i]
    result.update({"shore.immortalpath."+k:v[i] for k,v in lines.items()})
    result.update({"guide.immortalpath.page_"+str(53+n):v[i] for n,v in enumerate(pages)})
    result["shore.immortalpath.star_grave.badge"]=("DANGER: CATASTROPHIC (ASCENDANT+ RECOMMENDED)","危险：灾难级（建议问鼎以上）")[i]
    result["msg.immortalpath.shore_sealed"]=("Bring a broken immortal artifact, the Regent’s crown, Shatterer strength, or a Heart or Heaven path.","须持残仙器或日冕，达碎涅，或修心道、天道。")[i]
    for id,en,zh in [("firmament_shear","The firmament tears","苍穹破裂"),("relic_resonance","A relic vault opens","遗藏开启"),("historical_recall","History draws taut","历史回溯")]:
        result["subtitles.immortalpath."+id]=(en,zh)[i]
    return result
def sky(A,png,sea):
    import numpy as np
    w,h=1536,768
    y,x=np.mgrid[0:h,0:w]
    u,v=x*math.tau/w,y/h
    rng=random.Random(99)
    waves=sum(np.sin(i*u+np.sin(v*19+i)*2+v*i)*.19 for i in [4,8,14,31,47])
    glow=np.exp(-((v-.48)*8)**2)
    if sea:
        a=np.clip(1.5*v+.16*glow+.06*waves,0,1)
        rgb=np.array([52,134,179])+(np.array([250,252,243])-[52,134,179])*a[:,:,None]
        rgb+=np.maximum(0,np.cos(120*v+4*waves))[:,:,None]**15*20
    else:
        rgb=np.array([10,6,28])+glow[:,:,None]*[66,38,111]+waves[:,:,None]*[12,7,19]
    bg=Image.fromarray(np.uint8(np.clip(rgb,0,255)))
    overlay=Image.new("RGBA",(w,h))
    d=ImageDraw.Draw(overlay)
    if sea:
        for i in range(7):
            cx,cy=rng.randint(120,w-120),rng.randint(105,280)
            d.polygon([(cx-81,cy+6),(cx-48,cy-13),(cx,cy-10),(cx+71,cy+1),(cx+94,cy-12),(cx+87,cy+10),(cx+56,cy+6),(cx-8,cy+9),(cx+9,cy+28),(cx-45,cy+11)],(12,61,96,90))
        overlay=overlay.filter(ImageFilter.GaussianBlur(3))
    else:
        for _ in range(2900):
            d.point((rng.randrange(w),rng.randrange(h)),(230,219,255,rng.randrange(90,255)))
        for i in range(7):
            x,y=100+i*216,rng.randrange(160,334)
            for r in (65,69,78):
                d.arc((x-r,y-r//2,x+r,y+r//2),30,306,(207,175,255,155),2)
            d.polygon([(x-17,y-68),(x-9,y-64),(x+28,y+63),(x+13,y+48)],(151,126,201,208))
            d.line((x-36,y-36,x+18,y-50),(242,223,255,208),5)
        for i in range(12):
            x,y=rng.randrange(w),rng.randrange(45,250)
            for j in range(17):
                a,b=x+rng.randrange(-29,30),y+rng.randrange(7,23)
                d.line((x,y,a,b),(237,217,255,212),2 if j<7 else 1)
                if j%4==0:d.line((x,y,x+38,y-10),(203,177,255,160))
                x,y=a,b
        d.line([(i,420+int(25*math.sin(math.tau*i/w))) for i in range(w)],(222,201,255,199),3)
        bg.paste(overlay.filter(ImageFilter.GaussianBlur(5)),mask=overlay.filter(ImageFilter.GaussianBlur(5)).getchannel("A"))
    bg.paste(overlay,mask=overlay.getchannel("A"))
    png(A/"textures/environment"/("pale_lotus.png" if sea else "star_grave.png"),bg.convert("RGBA"))

def tile(k,col,f=0):
    rng=random.Random(k)
    im=Image.new("RGBA",(16,16))
    d=ImageDraw.Draw(im)
    color=bytes.fromhex(col)
    for x in range(16):
        for y in range(16):
            q=rng.uniform(.9,1.08)+.055*math.cos(x+y*.5)
            alpha=255
            if k in ("lotus_pagoda_tile","ivory_jade_brick","severed_sect_marble"):
                if y%8==0 or (x+8*(y//8))%16==0:q*=.65
                if k=="lotus_pagoda_tile":q+=.24*math.cos(x*math.pi/4)
            if "glass" in k or "seal_block" in k:
                alpha=18 if "seal" in k else 128
                if min(x,y,15-x,15-y)==0 and "seal" not in k:alpha=236
                if (x-y)%13==0:q+=.25
            if k=="mirror_pool_water":q+=.17*math.cos(y*math.pi/2+math.sin(x*.6+f*math.pi/4));alpha=196
            im.putpixel((x,y),tuple(min(255,int(c*q)) for c in color)+(alpha,))
    if any(s in k for s in ("ore","vein","cluster","thread","fracture","core","stele","pedestal")):
        ink="#fff3b5" if "ancient" in k or "pedestal" in k else "#f2eaff"
        d.line([(0,13),(6,10),(5,8),(11,4),(15,3)],ink,1)
        d.line([(6,10),(10,12),(11,15)],ink,1)
        if "ore" not in k:d.polygon([(8,1),(14,8),(8,14),(2,8)],outline=ink)
    if "lotus" in k and "tile" not in k:
        im=Image.new("RGBA",(16,16));d=ImageDraw.Draw(im)
        for x,y in [(7,4),(3,6),(11,6),(1,9),(13,9),(7,8)]:
            d.polygon([(x,y),(x+3,y+3),(8,15),(x-2,y+4)],"#fff2ed",outline="#ec89ad")
        d.ellipse((6,9,10,13),"#ffe179")
    return im

def build(A,D,put,png,lang,recipe):
    lang.update(words(0))
    for key in ["star_grave","pale_lotus"]:
        sea=key=="pale_lotus"
        sky(A,png,sea)
        config=json.loads((D/"dimension_type/mirror_sea.json").read_text())
        config.update(effects=P+key,fixed_time=6000 if sea else 18000,ambient_light=.69 if sea else .29)
        put(D/f"dimension_type/{key}.json",config)
        put(D/f"dimension/{key}.json",dict(type=P+key,generator=dict(type=P+"immortal_shore",land=key,biome_source=dict(type=P+key))))
        for name in biomes:
            if name.startswith(key):
                biome(put,D,name,0xbde7ff if sea else 0x201031,0xc5efff if sea else 0x36204a,0x84c2ab,0xa8dac6,0x83b1d8 if sea else 0x553582,[])
    for k,(_,col) in blocks.items():
        if k not in ("pale_lotus_blossom","glowing_lotus_lantern","dome_sky_seal_block","mirror_pool_water","lost_history_fracture","silent_grave_stele","broken_artifact_pedestal"):
            add_to_tag(put,D,"mineable/pickaxe",P+k)
        t=P+"block/"+k
        path=A/f"textures/block/{k}.png"
        png(path,tile(k,col))
        state={"variants":{"":{"model":t}}}
        model={"parent":"minecraft:block/cube_all","textures":{"all":t}}
        if k=="mirror_pool_water":
            model={"textures":{"particle":t}}
            frames=Image.new("RGBA",(16,128))
            for f in range(8):frames.paste(tile(k,col,f),(0,f*16))
            png(path,frames)
            put(path.with_suffix(".png.mcmeta"),{"animation":{"frametime":5,"interpolate":True}})
        if "glass" in k or "seal_block" in k:model["render_type"]="minecraft:translucent"
        if k=="silver_glass_pane":model=box([(0,0,7,16,16,9)],t,"minecraft:translucent")
        if k in ("glowing_lotus_lantern","pale_lotus_blossom"):model={"parent":"minecraft:block/cross","textures":{"cross":t},"render_type":"minecraft:cutout"}
        if "mote" in k:model=box([(4,4,4,9,10,10)],t)
        if "pedestal" in k:model=box([(0,0,0,16,4,16),(3,4,3,13,12,13),(0,12,0,16,16,16)],t)
        if k.endswith("slab"):
            state={"variants":{"type="+a:{"model":t+b} for a,b in [("bottom",""),("top","_top"),("double","_full")]}}
            put(A/f"models/block/{k}_full.json",model)
            put(A/f"models/block/{k}_top.json",box([(0,8,0,16,16,16)],t))
            model=box([(0,0,0,16,8,16)],t)
        put(A/f"models/block/{k}.json",model)
        put(A/f"blockstates/{k}.json",state)
        if k in ("broken_artifact_pedestal","silent_grave_stele","dome_sky_seal_block","mirror_pool_water","lost_history_fracture"):continue
        put(A/f"models/item/{k}.json",{"parent":t})
        put(D/f"loot_table/blocks/{k}.json",self_drop("ancient_stone" if k.startswith("ancient_stone_") else k))
    for n,k in enumerate(items):
        im=Image.new("RGBA",(16,16))
        d=ImageDraw.Draw(im)
        col=["#73aec2","#73a278","#d5976e","#826cbc"][n%4]
        if "slip" in k or "talisman" in k:
            d.rectangle((4,1,11,14),col,"#ebb76e")
            d.line([(6,3),(9,6),(6,8),(9,12)],"white")
        elif "cleaver" in k:
            d.line((1,14,14,1),col,3);d.line((4,10,14,1),"white");d.line((2,8,7,13),"#ffe3a6",2)
        elif "tea" in k:
            d.ellipse((1,5,14,14),"#faf1dc");d.ellipse((1,4,14,10),col,"#e1bc8f")
        else:
            d.polygon([(7,1),(13,5),(12,12),(5,14),(2,10),(3,5)],col,outline="#fff0af")
            d.line([(3,5),(8,8),(13,5),(7,1),(8,8),(5,14)],"#e2fcff")
        png(A/f"textures/item/{k}.png",im)
        put(A/f"models/item/{k}.json",{"parent":"minecraft:item/generated","textures":{"layer0":P+"item/"+k}})
    for k,ingredients in {"star_glass_ward_core":["star_glass_monolith","tribulation_shard_cluster","void_iron_ore"],
            "firmament_cleaver":["void_iron_ore","tribulation_shard_cluster","tribulation_remnant_core"],
            "space_cutting_talisman":["void_iron_ore","tribulation_shard_cluster","minecraft:paper"],
            "clear_heart_tea":["pale_lotus_blossom","minecraft:glass_bottle"],
            "clear_heart_pill":["pale_lotus_blossom","ancient_stone"]}.items():
        recipe("shores_"+k,[i if ":" in i else P+i for i in ingredients],k)
    sounds=json.loads((A/"sounds.json").read_text(encoding="utf8"))
    for k,event,distance in [("firmament_shear","ship.ward_shatter",40),("relic_resonance","solar.gate",256),("historical_recall","boss.tiger.phase2",48)]:
        sounds[k]={"subtitle":"subtitles.immortalpath."+k,"sounds":[dict(s,attenuation_distance=distance,volume=.78) for s in sounds[event]["sounds"]]}
    put(A/"sounds.json",sounds)
