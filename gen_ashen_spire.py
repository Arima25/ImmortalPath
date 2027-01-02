"""Ashen Spire resources. The corona, sky, masonry and runes are generated from scratch."""
import math
import random
import json
from PIL import Image, ImageDraw
from gen_path import add_to_tag
from gen_trials import self_drop
from gen_passage import biome

M="immortalpath"
P=M+":"
BLOCKS={
    "primordial_ash_sand":("Primordial Ash Sand","太初灰砂","bcb6a8"),
    "packed_ash_slab":("Packed Ash Slab","凝灰台阶","a99d92"),
    "scorched_basalt_pillar":("Scorched Basalt Pillar","灼黑玄武岩柱","27252d"),
    "runic_basalt_carving":("Runic Basalt Carving","日纹玄武岩","302831"),
    "molten_slag_stone":("Molten Slag Stone","熔渣石","503b33"),
    "ember_veined_obsidian":("Ember-Veined Obsidian","烬脉黑曜岩","312633"),
    "riveted_bronze_plating":("Riveted Bronze Plating","铆钉青铜板","a9622b"),
    "bronze_chain_block":("Bronze Chain Block","青铜巨链","764223"),
    "gilded_anvil_brick":("Gilded Anvil Brick","鎏金砧砖","49404a"),
    "cinder_glass":("Cinder Glass","烬金琉璃","ffb334"),
    "solar_lattice_pane":("Solar Lattice Pane","日耀窗棂","b8772c"),
    "quenched_steam_stone":("Quenched Steam Stone","淬火蒸石","505862"),
    "primordial_magma_fluid":("Primordial Magma","太初金浆","fff391"),
    "creation_ember_block":("Creation Ember","创世火种","ffcf3a"),
    "crucible_brazier":("Crucible Brazier","坩埚火盆","7f5136"),
    "cinder_bellows_block":("Cinder Bellows","烬火风箱","95512b"),
    "slag_grate":("Slag Grate","熔渣铜栅","936342"),
    "solar_cinder_herb":("Solar Cinder Herb","阳烬草","ffd748"),
    "ash_lotus":("Ash Lotus","灰莲","ffe5ab"),
    "sun_iron_ore":("Sun-Iron Ore","阳铁矿","35303a"),
    "ember_quartz_cluster":("Ember Quartz Cluster","烬晶簇","ffa354"),
    "petrified_char_log":("Petrified Char Log","炭化古木","a69987"),
    "charwood_beam":("Charwood Beam","炭木梁","77685a"),
    "bronze_gate_seal":("Bronze Gate Seal","青铜门印","8d4632"),
    "awakened_gate_seal":("Awakened Gate Seal","觉醒门印","ffb31c"),
    "fire_formation_core":("Fire-Elemental Formation Core","离火阵心","a75221"),
    "creation_flame":("Creation Flame","创世金焰","ffdc65"),
    "immortal_pill_furnace":("Immortal Pill Furnace","仙品丹炉","924727")
}
ITEMS={"law_flame_blade":("Law-Flame Blade","律焰剑"),"warded_bronze_mail":("Warded Bronze Mail","辟火铜铠"),
       "cold_purging_pill":("Cold-Purging Pill","祛寒丹"),"regent_solar_crown":("Firstborn’s Solar Crown","长子日冕")}
BIOMES={"ash_plains":("Ashen Plains of Creation","创世灰原"),"furnace_spires":("Scorched Furnace Spires","焦炉塔林"),
        "molten_rivers":("Rivers of Molten Brass","熔铜之河"),"sovereign_citadel":("Castle of Surtr","苏尔特王城")}
MOBS={
  "ember_vanguard": [
    "Ember-Forged Vanguard",
    "焰铸先锋"
  ],
  "furnace_drake": [
    "Furnace Drake",
    "熔炉火蜥"
  ],
  "ashen_smith": [
    "Ashen Smith-Priest",
    "灰烬锻祭司"
  ],
  "brass_colossus": [
    "Brass Colossus Automaton",
    "黄铜巨像"
  ],
  "ash_weaver": [
    "Ash-Wisp Lantern Weaver",
    "灰焰织灯灵"
  ],
  "slag_wyrm": [
    "Slag-Scale Wyrm",
    "熔鳞飞龙"
  ],
  "cinder_herald": [
    "Soot-Winged Valkyrie",
    "烬翼女武神"
  ],
  "surtr_heir": [
    "Child of Surtr · Spire Lord",
    "苏尔特之子 · 塔主"
  ],
  "sinmara_attendant": [
    "Sinmara’s Handmaiden",
    "辛玛拉侍女"
  ],
  "surtr_scion": [
    "Lesser Scion of Surtr",
    "焰裔少主"
  ],
  "talos_envoy": [
    "Talos · Automaton of Hephaestus",
    "塔洛斯 · 神匠铜使"
  ],
  "prometheus_echo": [
    "Prometheus’s Ember-Shade",
    "普罗米修斯烬影"
  ],
  "agni_herald": [
    "Agni-Sutra Herald",
    "阿耆尼火经使"
  ],
  "sekhmet_aspect": [
    "Sekhmet · Solar War Envoy",
    "塞赫迈特 · 烈阳战使"
  ],
  "kagutsuchi_spirit": [
    "Kagutsuchi · Blade-Spirit",
    "迦具土 · 烬刃灵"
  ],
  "surtr_child_01": [
    "Logi-Brand · Firstborn Regent",
    "洛吉焰 · 摄政长子"
  ],
  "surtr_child_02": [
    "Eldrheim · The Forgemaster",
    "埃尔德海姆 · 炉主"
  ],
  "surtr_child_03": [
    "Skar-Vey · The Ash-Queen",
    "斯卡薇 · 灰烬女王"
  ],
  "surtr_child_04": [
    "Hrymr-Brand · Chain-Warden",
    "赫吕焰 · 锁链守卫"
  ],
  "surtr_child_05": [
    "Glóð-Valkyr · The Solar Lance",
    "格洛德 · 日枪"
  ],
  "surtr_child_06": [
    "Brunnr-Scorch · The Magma-Tide",
    "布伦灼 · 熔潮"
  ],
  "surtr_child_07": [
    "Kól-Drak · Slag-Wyrm Rider",
    "科尔德拉克 · 熔龙骑士"
  ],
  "surtr_child_08": [
    "Aska-Scribe · The Rune-Binder",
    "阿斯卡 · 缚符者"
  ],
  "surtr_child_09": [
    "Sinder-Fist · The Duelist",
    "辛德拳 · 决斗者"
  ],
  "surtr_child_10": [
    "Varmr-Spark · The Gate-Scribe",
    "瓦尔姆 · 门书记"
  ]
}
DEBTS={
  "surtr_child_01": [
    "Suruhtra’s flame went out at your gate. Yours will end at mine.",
    "苏鲁特拉熄于你的门前，你将熄于我的殿下。"
  ],
  "surtr_child_02": [
    "I forged his armour. I know where you broke it.",
    "他的甲由我锻造，我知道你击碎了哪里。"
  ],
  "surtr_child_03": [
    "My mirrors saw you strike our brother.",
    "我的镜子看见你击倒了弟弟。"
  ],
  "surtr_child_04": [
    "One hundred and seventy-six links. One for him, one for each witness.",
    "一百七十六环，环环都在为他作证。"
  ],
  "surtr_child_05": [
    "You took my brother’s last breath. Guard yours.",
    "你夺走了他的最后一息。护好自己的。"
  ],
  "surtr_child_06": [
    "The brass remembers Suruhtra. Hear it rise.",
    "铜浆记得苏鲁特拉。听，涨潮了。"
  ],
  "surtr_child_07": [
    "My wyrm knows the scent of our brother’s killer.",
    "我的龙认得杀弟之人的气息。"
  ],
  "surtr_child_08": [
    "His name is the last rune I shall write.",
    "我写下的最后一道符，是他的名字。"
  ],
  "surtr_child_09": [
    "Show me the hands that felled the 176th.",
    "让我看看击倒第一百七十六子的双手。"
  ],
  "surtr_child_10": [
    "The gate records your debt to Suruhtra.",
    "门册上记着你欠苏鲁特拉的债。"
  ]
}
DEBTS["guard"]=("Ember-Grudge! The killer of Suruhtra walks among us!","烬仇！杀死苏鲁特拉之人在此！")
def words(i):
    out={f"{key}.{M}.{name}":v[i] for key,d in [("block",BLOCKS),("item",ITEMS),("entity",MOBS)] for name,v in d.items()}
    out.update({f"biome.{M}.muspelheim_{k}":v[i] for k,v in BIOMES.items()})
    out.update({f"solar.{M}.debt.{k}":v[i] for k,v in DEBTS.items()})
    out.update({f"solar.{M}.{k}":v[i] for k,v in {
        "heat":("Solar Heat %s","太阳灼热 %s"),
        "beacon":("Brazier bound · %s, %s, %s","火盆已绑定 · %s, %s, %s"),
        "victory":("The Firstborn falls. The throne remains empty.","长子陨落，王座依然空悬。"),
        "unsealed":("The bronze gate to Child %s opens.","通往第%s子的青铜门已开启。"),
        "locked":("The seal awaits the defeat of Child %s.","须先击败第%s子。"),
        "obstructed":("The next landing is blocked.","下一处落脚点被挡住了。"),
        "trade":("Give four ember quartz for a Creation Ember, or four sun iron for two Cold-Purging Pills.",
                 "四簇烬晶换一枚创世火种，或四块阳铁换两枚祛寒丹。")
    }.items()})
    out[f"fluid_type.{M}.primordial_magma_fluid"]=BLOCKS["primordial_magma_fluid"][i]
    out["death.attack.immortalpath.primordial_heat"]=("%s returned to the furnace of creation","%s归于创世熔炉")[i]
    out["structure.immortalpath.muspelheim_castle"]=BIOMES["sovereign_citadel"][i]
    if i:
        for k,v in zip(["gate","hammer","wind","law"],["青铜门印共鸣","神锤落下","熔炉吸气","律焰焚天"]):
            out[f"subtitles.{M}.solar.{k}"]=v
        for n,v in enumerate(["§l焦炉烬塔§r\n\n落地向北，熔铜湖上矗立着王城。王座空悬。十子仍记得苏鲁特拉。",
            "§l日压§r\n\n灼热阻碍恢复。大道西侧绿洲可避暑。水灵根、霜茶、阵法及星铁皆可护体。触碰火盆设定重生点。",
            "§l创世熔炉§r\n\n丹炉紧邻金浆时速度翻倍。风箱接受红石与灵墨信号，气流可穿透铜栅。灰莲与阳烬草合泡火茶。",
            "§l空王座§r\n\n从第十子依次挑战至长子。击败守卫后触碰铜拱门下的发光门印。长子已达空灵境，留足气力应对律焰领域。",
            "§l异域来使§r\n\n东翼有铜使塔洛斯，第四庭西侧可向普罗米修斯献四份阳铁或烬晶。北庭有火使，另有狮首战使与刀灵。"],45):
            out[f"guide.{M}.page_{n}"]=v
    return out


def sky(A,png):
    import numpy as np
    rng=np.random.default_rng(176)
    y,x=np.mgrid[0:768,0:1536].astype(float)
    v=(.5-y/768)*math.pi
    u=x*math.tau/1536
    def noise(u,v):
        q=0
        for n in (2,4,8,16,32,64,128):
            q+=np.sin(u*n+v*n*2+rng.random()*6+np.cos(u*3+v*12))*np.sin(n*v*1.6-u*(n//2))/n**.45
        return q
    cloud=noise(u,v)*np.cos(v)**2
    field=np.clip(v+.16*cloud,0,1.5)
    image=np.stack([np.interp(field,[0,.12,.36,.78,1.3,1.5],c) for c in
        [(255,255,251,157,67,48),(197,214,145,74,48,38),(113,125,55,51,74,65)]],axis=-1)
    image+=np.clip(cloud-.12,0,1)[:,:,None]*np.array([29,32,19])
    png(A/"textures/environment/ashen_spire.png",Image.fromarray(np.uint8(np.clip(image,0,255))).convert("RGBA"))
    y,x=np.mgrid[-512:512,-512:512].astype(float)
    r=np.hypot(x,y)/288
    a=np.arctan2(y,x)
    plasma=noise(a,r)*.054
    distance=abs(r-1+plasma)
    rays=np.maximum(0,noise(a*3,r*.06)+.3)
    glow=np.exp(-distance*3.4)
    hot=np.exp(-distance*19)
    alpha=np.minimum(1,glow*1.8+rays*glow*.65+np.where(r<1,.68,0))*np.clip((1.77-r)*3,0,1)
    rgba=np.stack([245+hot*100,64+glow*135+hot*170,12+glow*36+hot*310,alpha*255],axis=-1)
    png(A/"textures/environment/solar_corona.png",Image.fromarray(np.uint8(np.clip(rgba,0,255))))


def tile(name,colour,f=0):
    rng=random.Random(name)
    base=bytes.fromhex(colour)
    img=Image.new("RGBA",(16,16))
    d=ImageDraw.Draw(img)
    gold="#ffc959"
    dark="#211b28"
    def shade(q):
        return tuple(min(255,int(i*q)) for i in base)
    for y in range(16):
        for x in range(16):
            v=.86+.24*rng.random()
            if name in ("scorched_basalt_pillar","petrified_char_log","charwood_beam","runic_basalt_carving"):
                v+=.18*math.cos(x*1.57)+.12*math.cos(x*2.36+.35*math.sin(y*.39))
            if name.startswith("primordial_magma"):
                t=f*math.pi/4
                q=math.sin(x*.785+math.sin(y*.785+t))+math.sin(y*.785+t+math.cos(x*.3927))+.14*rng.random()
                d.point((x,y),(255,min(255,int(225+q*41)),min(255,max(15,int(122+q*76)))))
            else: d.point((x,y),shade(v))
    if name in ("riveted_bronze_plating","crucible_brazier","cinder_bellows_block","immortal_pill_furnace","bronze_chain_block"):
        d.rectangle((0,0,15,15),outline=dark)
        d.line((1,14,1,1,14,1),shade(1.48))
        for x in (3,12):
            for y in (3,12):
                d.rectangle((x-1,y-1,x+1,y+1),shade(.5))
                d.point((x,y-1),gold)
        if name=="cinder_bellows_block":
            for y in range(5,12,2): d.line((3,y,12,y),dark)
        if name in ("crucible_brazier","immortal_pill_furnace"):
            d.rounded_rectangle((3,4,12,12),3,dark,gold)
            d.polygon([(5,10),(8,5),(10,10)],"#ffe545")
    if name=="gilded_anvil_brick":
        for i in (0,8):
            d.line((0,i,15,i),dark)
            d.line((i+3,i,i+3,i+7),dark)
            d.line((i+4,i+1,i+7,i+1),"#c39a67")
    if name=="runic_basalt_carving" or name.endswith("gate_seal") or name.endswith("_core"):
        for s in (0,14): d.line((s,0,s,15),"#996437",2)
        d.line((7,1,7,14),gold,2)
        d.line((3,3,8,8,12,3),gold)
        d.line((3,12,8,7,12,12),gold)
        if name!="runic_basalt_carving": d.ellipse((1,1,14,14),outline="#fff5a3",width=2)
    if name in ("molten_slag_stone","ember_veined_obsidian","sun_iron_ore"):
        for j in range(5):
            x,y=rng.randrange(16),rng.randrange(16)
            for i in range(6):
                d.point((x%16,y%16),"#ffe775" if name!="ember_veined_obsidian" else "#d75d18")
                d.point(((x+1)%16,y%16),"#b75419")
                x+=rng.randint(-1,1)
                y+=1
    if name=="creation_ember_block":
        for r in range(7,0,-1): d.ellipse((7-r,7-r,8+r,8+r),shade(1.04+(7-r)*.13))
        d.ellipse((4,4,11,11),"#fffbd8")
    if name=="cinder_glass":
        img.putalpha(126)
        d.rectangle((0,0,15,15),outline="#e3872a")
        d.line((3,8,9,2),"#ffe27b")
    if name in ("solar_lattice_pane","slag_grate"):
        img=Image.new("RGBA",(16,16)); d=ImageDraw.Draw(img)
        for j in range(-16,32,6):
            d.line((j,0,j+16,16),shade(1.22),2)
            d.line((j,16,j+16,0),shade(.87),2)
        d.rectangle((0,0,15,15),outline=dark)
    if name in ("creation_flame","ash_lotus","solar_cinder_herb","ember_quartz_cluster"):
        img=Image.new("RGBA",(16,16)); d=ImageDraw.Draw(img)
        if name=="ash_lotus":
            d.line((8,15,8,9),"#7c7232",2)
            for x in (0,15,3,12,7): d.polygon([(8,12),(x,5),(7,8)],shade(1+rng.random()*.5),"#c37827")
        else:
            for j in range(7):
                x=2*j+1
                y=int(3+2*math.sin(j+f*.785)+abs(x-8)*.75)
                d.polygon([(x-2,15),(x+2,y),(x+3,15)],shade(.9+rng.random()*.5),"#ec8128")
                d.line((x,15,x+1,y+2),"#fffac8")
    return img

def box(parts,tex,render=None):
    out={"textures":{"particle":tex,"side":tex,"hot":P+"block/creation_ember_block"},
         "elements":[{"from":p[:3],"to":p[3:6],"faces":{face:{"texture":"#hot" if len(p)>6 else "#side"}
          for face in ("north","south","east","west","up","down")}} for p in parts]}
    if render: out["render_type"]=render
    return out


def shader(A,put):
    base=A/"shaders/program"
    put(A/"shaders/post/solar_heat.json",{"targets":["swap"],"passes":[
        {"name":P+"solar_heat","intarget":"minecraft:main","outtarget":"swap"},
        {"name":"blit","intarget":"swap","outtarget":"minecraft:main"}]})
    put(base/"solar_heat.json",{"vertex":P+"solar_heat","fragment":P+"solar_heat","attributes":["Position"],
        "samplers":[{"name":"DiffuseSampler"}],"uniforms":[
        {"name":"ProjMat","type":"matrix4x4","count":16,"values":[1,0,0,0,0,1,0,0,0,0,1,0,0,0,0,1]},
        {"name":"OutSize","type":"float","count":2,"values":[1,1]},
        {"name":"AshTime","type":"float","count":1,"values":[0]},
        {"name":"Intensity","type":"float","count":1,"values":[1]}]})
    (base/"solar_heat.vsh").write_text("""#version 150
in vec4 Position;
uniform mat4 ProjMat;
uniform vec2 OutSize;
out vec2 uv;
void main() {
    gl_Position = vec4((ProjMat * vec4(Position.xy,0.0,1.0)).xy,0.2,1.0);
    uv=Position.xy/OutSize;
}
""",encoding="ascii")
    (base/"solar_heat.fsh").write_text("""#version 150
uniform sampler2D DiffuseSampler;
uniform float AshTime;
uniform float Intensity;
in vec2 uv;
out vec4 fragColor;
void main() {
    float a=sin(uv.x*62.0+uv.y*36.0-AshTime*2.8);
    float b=cos(uv.y*123.0+uv.x*11.0+2.2*a-AshTime*4.0);
    float heat=(1.0-smoothstep(.42,.86,uv.y))*Intensity;
    vec2 offset=vec2(b*.0018,a*.0014)*heat;
    vec3 color=texture(DiffuseSampler,clamp(uv+offset,vec2(.001),vec2(.999))).rgb;
    float rim=max(0.0,texture(DiffuseSampler,uv+vec2(-.001,.002)).r-color.r);
    fragColor=vec4(color+vec3(.35,.21,.06)*rim,1.0);
}
""",encoding="ascii")


def build(A,D,put,png,lang,recipe):
    lang.update(words(0))
    sky(A,png)
    shader(A,put)
    put(D/"dimension_type/ashen_spire.json",{"ultrawarm":False,"natural":False,"coordinate_scale":1.0,
        "has_skylight":True,"has_ceiling":False,"ambient_light":.22,"fixed_time":5000,
        "monster_spawn_light_level":0,"monster_spawn_block_light_limit":0,"piglin_safe":True,"bed_works":True,
        "respawn_anchor_works":False,"has_raids":False,"logical_height":384,"min_y":0,"height":384,
        "infiniburn":"#minecraft:infiniburn_overworld","effects":P+"ashen_spire"})
    put(D/"dimension/ashen_spire.json",{"type":P+"ashen_spire","generator":{"type":P+"immortal_shore","land":"ashen_spire",
        "biome_source":{"type":P+"ashen_spire"}}})
    for k in BIOMES:
        biome(put,D,"muspelheim_"+k,0xffcb60,0xf7bd7a,0xab9660,0xac7a33,0x548287,[])
    put(D/"damage_type/primordial_heat.json",{"message_id":"immortalpath.primordial_heat","scaling":"never","exhaustion":.35})
    for name,(_,_,colour) in BLOCKS.items():
        texture=P+"block/"+name
        path=A/f"textures/block/{name}.png"
        liquid=name=="primordial_magma_fluid"
        if liquid or name=="creation_flame":
            frames=Image.new("RGBA",(16,128))
            for f in range(8):frames.paste(tile(name,colour,f),(0,16*f))
            png(path,frames)
            put(path.with_suffix(".png.mcmeta"),{"animation":{"frametime":3,"interpolate":True}})
            if liquid:
                flow=A/"textures/block/primordial_magma_flow.png"
                png(flow,frames.resize((32,256),Image.Resampling.NEAREST))
                put(flow.with_suffix(".png.mcmeta"),{"animation":{"frametime":2,"interpolate":True}})
        else: png(path,tile(name,colour))
        state={"":{"model":texture}}
        model={"parent":"minecraft:block/cube_all","textures":{"all":texture}}
        if liquid:model={"textures":{"particle":texture}}
        if name in ("solar_cinder_herb","ash_lotus","creation_flame"):
            model={"parent":"minecraft:block/cross","textures":{"cross":texture},"render_type":"minecraft:cutout"}
        if name=="ember_quartz_cluster": model=box([(1,0,2,6,10,7),(5,0,5,10,15,10),(9,0,8,15,8,14)],texture)
        if name=="solar_lattice_pane": model=box([(0,0,6,16,16,10)],texture,"minecraft:cutout")
        if name=="slag_grate": model=box([(0,12,0,16,16,16)],texture,"minecraft:cutout")
        if name=="cinder_glass": model["render_type"]="minecraft:translucent"
        if name=="packed_ash_slab":
            state={f"type={t}":{"model":texture+suffix} for t,suffix in [("bottom",""),("top","_top"),("double","_full")]}
            model=box([(0,0,0,16,8,16)],texture)
            put(A/f"models/block/{name}_top.json",box([(0,8,0,16,16,16)],texture))
            put(A/f"models/block/{name}_full.json",box([(0,0,0,16,16,16)],texture))
        if name=="crucible_brazier":
            model=box([(1,0,1,15,3,15),(4,3,4,12,9,12),(2,9,2,14,12,14),(0,12,0,16,16,16),(2,16,2,14,17,14,1)],texture)
        if name=="cinder_bellows_block":
            state={f"facing={side}":{"model":texture,"y":turn} for side,turn in zip(["north","east","south","west"],[0,90,180,270])}
            model=box([(0,0,2,16,16,16),(3,3,0,13,13,2),(6,6,-1,10,10,0,1)],texture)
        put(A/f"blockstates/{name}.json",{"variants":state})
        put(A/f"models/block/{name}.json",model)
        if liquid or name.endswith("gate_seal") or name=="creation_flame": continue
        put(A/f"models/item/{name}.json",{"parent":texture} if name not in ("ash_lotus","solar_cinder_herb") else
            {"parent":"minecraft:item/generated","textures":{"layer0":texture}})
        loot=self_drop(name)
        if name in ("molten_slag_stone","gilded_anvil_brick"):
            loot["pools"][0]["conditions"].append({"condition":"minecraft:block_state_property","block":P+name,"properties":{"fleeting":"false"}})
        put(D/f"loot_table/blocks/{name}.json",loot)
        if name not in ("ash_lotus","solar_cinder_herb"): add_to_tag(put,D,"mineable/pickaxe",P+name)
    add_to_tag(put,D,"needs_iron_tool",P+"sun_iron_ore")
    for item in ITEMS:
        im=Image.new("RGBA",(16,16));d=ImageDraw.Draw(im)
        if item=="regent_solar_crown":
            d.polygon([(0,4),(4,8),(7,1),(11,8),(15,4),(13,13),(2,13)],"#ffbf37","#763017")
            d.rectangle((6,8,9,11),"#ffffc5")
        if item=="law_flame_blade":
            d.line((1,14,13,2),"#812711",4)
            d.polygon([(4,9),(12,1),(15,0),(14,4),(7,11)],"#ffa322")
            d.line((5,10,14,1),"#ffffac",2);d.line((2,7,9,14),"#cd8230",2)
        if item=="cold_purging_pill":
            d.ellipse((2,2,13,13),"#da6d33","#792733");d.arc((3,3,12,12),113,265,"#fff491",2)
        if item=="warded_bronze_mail":
            d.polygon([(0,3),(4,1),(7,5),(11,1),(15,3),(14,8),(12,7),(12,14),(3,14),(3,7),(1,8)],"#a24d27","#362027")
            for y in (4,7,10): d.line((3,y,7,y+3,12,y),"#ffdb7b")
        png(A/f"textures/item/{item}.png",im)
        put(A/f"models/item/{item}.json",{"parent":"minecraft:item/"+("handheld" if item.endswith("_blade") else "generated"),
                    "textures":{"layer0":P+"item/"+item}})
    metal="sun_iron_ore"
    ember="creation_ember_block"
    for key,seq,n in [
        ("immortal_pill_furnace",["pill_furnace",ember,metal,metal],1),
        ("fire_formation_core",["formation_flag",ember,"ember_quartz_cluster"],1),
        ("law_flame_blade",[metal,metal,"star_iron_ore",ember,"ironwood_shaft"],1),
        ("warded_bronze_mail",[metal]*5+["riveted_bronze_plating"]*2+["ember_quartz_cluster"],1),
        ("cold_purging_pill",["ash_lotus","solar_cinder_herb","ember_quartz_cluster"],1),
        ("charwood_beam",["petrified_char_log"],4),("packed_ash_slab",["primordial_ash_sand"]*3,6),
        ("cinder_bellows_block",["riveted_bronze_plating","minecraft:leather","minecraft:redstone",metal],1),
        ("crucible_brazier",["riveted_bronze_plating","gilded_anvil_brick","ember_quartz_cluster"],1),
        ("slag_grate",["riveted_bronze_plating",metal],4)]:
        recipe(key,[name if ":" in name else P+name for name in seq],key,n)
