"""Original sinew, stone, cloth and sky materials for the Ghost-Blood Rift."""
import math
import random
from PIL import Image, ImageDraw, ImageFilter, ImageOps
from gen_trials import self_drop

M = "immortalpath"
BLOCKS = {
    "mourning_shale": ("Mourning Shale", "哀青岩", "#343345"),
    "incense_ash": ("Incense Ash", "香灰土", "#716776"),
    "widow_roof_tile": ("Widow's Glazed Tile", "寡青琉璃瓦", "#252839"),
    "funeral_cedar": ("Funeral Cedar", "殓杉", "#3b2635"),
    "sutra_streamer": ("Wind-Torn Sutra", "风残经幡", "#d1c6af"),
    "nameless_tablet": ("Nameless Spirit Tablet", "无名灵位", "#524e60"),
    "faceless_mourner": ("Faceless Mourner", "无面吊客", "#393344"),
    "wandering_wick": ("Wandering Wick", "游魂灯芯", "#94f2ed"),
    "hooked_rib": ("Hooked Rib", "钩肋", "#d3c7ae"),
    "wither_wood_log": ("Wither Wood Log", "枯骨木", "#50404c"),
    "veined_flesh_bark": ("Veined Flesh Bark", "血脉肉皮", "#773142"),
    "flesh_turf": ("Flesh Turf", "活肉苔土", "#863743"),
    "coagulated_blood_stone": ("Coagulated Blood Stone", "凝血岩", "#352736"),
    "marrow_sludge": ("Marrow Sludge", "骨髓泥", "#493341"),
    "spirit_blood_fluid": ("Spirit Blood", "灵血", "#ac142b"),
    "living_sinew_tentacle": ("Living Sinew Tentacle", "活筋触须", "#aa2c45"),
    "rib_calcified_bone": ("Calcified Rib", "钙化肋骨", "#c8bfb0"),
    "spine_column_block": ("Spine Column", "脊骨柱", "#aaa2a2"),
    "bleeding_weeping_moss": ("Bleeding Moss", "泣血苔", "#882132"),
    "flesh_leaf_vines": ("Flesh-Leaf Vines", "肉叶藤", "#5c2441"),
    "occular_vein_node": ("Ocular Vein Node", "血脉眼簇", "#5e1b2d"),
    "skin_lantern": ("Skin Lantern", "皮灯笼", "#ee8a4c"),
    "tooth_gravel": ("Tooth Gravel", "碎牙砾", "#937973"),
    "weeping_marrow_crystal": ("Weeping Marrow Crystal", "泣髓晶", "#9e509b"),
    "prayer_flag_tattered": ("Tattered Prayer Flag", "残破经幡", "#b49176"),
    "snare_tendon_trap": ("Snare Tendon", "缚足筋", "#873441"),
    "maw_fungus": ("Maw Fungus", "巨口菌", "#843540"),
    "collapsing_bone_floor": ("Brittle Rib Plate", "脆骨板", "#c2a48b"),
    "blood_bell_wire": ("Blood-Bell Wire", "血铃丝", "#832232"),
    "cursed_offering_plate": ("Cursed Offering Plate", "咒供盘", "#a87551"),
    "sinew_cage": ("Sinew Cage", "肉筋牢笼", "#881b3d"),
}
MOBS = {
    "hungry_maw_beast": ("Hungry Maw Beast", "饥口兽"),
    "chasm_tentacle": ("Chasm Tentacle", "渊底长须"),
    "bizarre_ascetic": ("Bizarre Ascetic", "诡行苦修士"),
    "skin_stalker": ("Flayed Mimic", "画皮客"),
    "marrow_centipede": ("Weeping Centipede", "泣髓蜈蚣"),
    "ocular_warden": ("Gazing Bell-Ringer", "千目摇铃人"),
    "disguised_cultist": ("Veiled Alms-Giver", "蒙面施主"),
    "cruel_villager": ("Maimed Pilgrim", "残身香客"),
    "insane_wanderer": ("Sutra-Chanting Madman", "诵经疯子"),
}
MESSAGES = {
    "gaze": ("The Eye opens. Get under cover!", "天眼已开，速寻遮蔽！"),
    "whisper": ("…those footsteps are yours. You have been here before…", "……那是你的脚步。你来过这里……"),
    "bargain": ("[Accept] Twelve seconds of Strength IV for 60 Karma and 12 tension.", "【接受】以六十善业与十二点心魔换取十二秒力量 IV。"),
    "break": ("Your feet obey another will. Clear your heart!", "身不由己，速速清心！"),
    "snare": ("Cut the tendon! Strike the ground at your feet with a blade.", "足下有筋！持刃斩向脚下。"),
    "tea": ("Traveller, your hands are cold. Will you take some tea?", "道友手冷，可饮一盏热茶？"),
    "trade": ("Three Spirit Stones in hand for my last Clear-Heart Pill.", "手持三枚灵石，换我最后一颗清心丹。"),
    "hint": ("Shade blinds the sky. Blind the shrine before you take its gift.", "檐下天眼不见。受供之前，先毁坛中眼。"),
    "spiked": ("The tea tastes of rust. The monk smiles too widely.", "茶中有铁锈味。僧人的嘴咧到了耳后。"),
}


def words(i):
    out = {f"block.{M}.{k}": v[i] for k, v in BLOCKS.items()}
    out.update({f"entity.{M}.{k}": v[i] for k, v in MOBS.items()})
    out.update({f"msg.{M}.rift_{k}": v[i] for k, v in MESSAGES.items()})
    out[f"fluid_type.{M}.spirit_blood_fluid"] = BLOCKS["spirit_blood_fluid"][i]
    out[f"death.attack.{M}.gaze_hemorrhage"] = ("%1$s bled out beneath the Eye", "%1$s 在天眼之下流尽了血")[i]
    return out


def tile(name, color, frame):
    r = random.Random(name)
    img = Image.new("RGBA", (16, 16), color)
    base = img.getpixel((0, 0))[:3]
    dr = ImageDraw.Draw(img)
    def shade(n):
        return tuple(min(255, max(0, round(c*n))) for c in base)
    bone = name in ("spine_column_block", "rib_calcified_bone", "collapsing_bone_floor")
    grain = bone or name in ("wither_wood_log", "veined_flesh_bark", "weeping_marrow_crystal")
    pulse = math.sin(frame*math.pi/4)
    for y in range(16):
        for x in range(16):
            a = x + 1.1*math.sin(y*.4+pulse) if grain else y+2*math.sin(x*.4+pulse)
            wave = math.sin(a*1.7) + .55*math.cos(a*3.3)
            n = .91 + wave*.12 + r.uniform(-.13,.15)
            if name in ("living_sinew_tentacle", "sinew_cage", "veined_flesh_bark"):
                n += .21*math.cos(x*.76+y*.39+pulse)
            dr.point((x,y),shade(n))
    for j in range(4):
        off = r.randrange(16)
        for k in range(16):
            q = round(off+2*math.sin(k*.39+j+pulse*.45))%16
            x,y = (q,k) if grain or "tentacle" in name else (k,q)
            dr.point((x,y),shade(.68 if bone else .43))
            if r.random()<.55:
                dr.point((x+1,y+1),shade(1.32))
    if name in ("mourning_shale", "incense_ash", "funeral_cedar", "faceless_mourner", "widow_roof_tile"):
        for y in range(16):
            for x in range(16):
                if name=="widow_roof_tile":
                    n=(.47,.92,1.44,.86)[x%4]*(1.5 if y%8==7 else .57 if y%8==0 else 1)
                elif name=="funeral_cedar" or name=="faceless_mourner":
                    n=.8+.13*math.sin(x*2.3)+.08*math.cos(x*1.3+y*.3)
                elif name=="incense_ash":
                    n=.94+.08*math.sin(y*1.58+x*.78)
                else:
                    n=.9+.13*math.cos(y*.77+x*.37)+.17*math.sin(x*.78+y*.23)
                dr.point((x,y),shade(n+r.uniform(-.11,.11)))
        if name=="funeral_cedar":
            for y in (0,2,14,15):
                dr.line((0,y,15,y),"#705148" if y%2 else "#211928")
    if name in ("sutra_streamer","nameless_tablet"):
        dr.rectangle((0,0,15,15),color)
        for x in (1,14):
            dr.line((x,0,x,15),shade(.62))
        for y in (1,6,11):
            for i in range(8):
                x=r.randrange(6,10)
                dy=r.randrange(4)
                dr.line((x,y+dy,min(10,x+r.randrange(3)),y+dy),"#3a2738" if name=="sutra_streamer" else "#ac9481")
        dr.rectangle((10,11,12,14),"#8b2a34")
    if name=="spine_column_block":
        for y in (0,8):
            dr.rectangle((0,y,15,y+1),"#4c303c")
            dr.polygon([(3,y+1),(12,y+1),(10,y+6),(5,y+6)],"#d1bca5","#9c7267")
    if name=="tooth_gravel":
        for i in range(18):
            x,y=r.randrange(16),r.randrange(16)
            dr.polygon([(x,y),(x+2,y),(x+1,y+3)],r.choice(["#d2bca2","#e0cbaa","#64474a"]))
    if name in ("skin_lantern","prayer_flag_tattered"):
        for y in (0,2,13,15):
            dr.line((0,y,15,y),"#501c24")
        dr.line([(7,3),(7,12),(10,7),(4,7),(9,5)],"#8d1e24",2)
    if name=="weeping_marrow_crystal":
        dr.line([(3,15),(5,6),(8,0),(11,7),(12,14)],"#ffb6aa",2)
    if name=="occular_vein_node":
        dr.ellipse((1,3,14,12),"#240e1c","#b5313c")
    if name=="maw_fungus":
        dr.ellipse((5,5,10,10),"#451020","#993d43")
        dr.point([(6,7),(8,8),(9,6)],"#c5897b")
    if name=="collapsing_bone_floor":
        dr.line([(2,0),(8,6),(6,8),(10,15)],"#5b393c")
    return img


def boxes(name):
    if name=="hooked_rib":
        return [(2,0,2,14,4,14),(4,4,3,13,9,12),(6,9,4,12,13,10),(8,13,5,11,16,8)]
    if name=="sutra_streamer":
        return [(2,3,7,14,16,8),(2,0,7,4,3,8),(5,1,7,9,3,8),(10,0,7,13,3,8)]
    if name=="nameless_tablet":
        return [(0,0,2,16,3,14),(2,3,4,14,14,12),(4,14,4,12,16,12)]
    if name=="wandering_wick":
        return [(3,0,3,13,2,13),(6,2,6,10,6,10),(7,6,7,9,10,9)]
    if name=="faceless_mourner":
        # Deep hood, porcelain face, sleeves drawn together over a votive flame.
        return [(0,0,0,16,2,16),(1,2,2,15,5,14),(2,5,2,14,9,13),(3,9,2,13,15,12),
                (2,13,3,14,17,12),(3,16,4,13,21,14),(4,21,5,12,23,13),(5,23,6,11,24,12),
                (4,15,11,12,21,14.5),(5,15,14.5,11,20,15),(6,14,14.5,10,15,15),
                (1,8,5,5,15,13),(11,8,5,15,15,13),(3,9,11,13,12,15),(6,12,13,10,13,15)]
    if name=="blood_bell_wire":
        return [(0,4,7.8,16,4.5,8.2)]
    if name=="skin_lantern":
        return [(4,2,4,12,13,12),(3,1,3,13,3,13),(3,12,3,13,14,13),(7,14,7,9,16,9)]
    if name=="weeping_marrow_crystal":
        return [(5,0,5,11,16,11),(1,0,4,5,9,8),(10,0,10,14,12,14)]
    if name in ("flesh_leaf_vines","bleeding_weeping_moss","prayer_flag_tattered"):
        return [(2,13,7,14,16,9)]+[(x,(x*5)%9,6+x%3,x+2,13,8+x%3) for x in range(2,14,2)]
    if name in ("living_sinew_tentacle","sinew_cage"):
        return [(3,0,3,12,5,12),(4,5,2,15,11,13),(3,11,3,13,16,13)]
    if name=="cursed_offering_plate":
        return [(2,0,2,14,2,14),(5,2,5,11,7,11),(1,7,1,15,9,15),(6,10,6,10,14,10)]
    if name=="occular_vein_node":
        return [(2,2,2,14,14,14)]
    return []


def sky(A, png):
    r=random.Random(711)
    size=(1024,512)
    noise=Image.new("L",size,128)
    for width in (8,16,32,64,128,256,512):
        g=Image.new("L",(width,width//2))
        g.putdata([r.randrange(256) for _ in range(width*width//2)])
        g.paste(g.crop((0,0,1,width//2)),(width-1,0))
        noise=Image.blend(noise,g.resize(size,Image.Resampling.BICUBIC),.55*(8/width)**.36)
    noise=ImageOps.autocontrast(noise,cutoff=1)
    sky=ImageOps.colorize(noise,"#070817","#673244","#201831")
    brush=ImageDraw.Draw(sky)
    for i in range(45):
        x,y=r.randrange(1024),r.randrange(130,250)
        step=r.choice([-1,1])
        phase=r.random()*6
        for j in range(120):
            u=x+j*step
            z=y+12*math.sin(j*.038+phase)+4*math.sin(j*.104+phase)
            w=int(7*(1-j/120)**2)
            brush.line((u,z-w,u,z+w),"#190e20")
            brush.point((u,z+w),"#922135")
    for y in range(512):
        t=abs(y-256)/256
        sky.paste("#4c334a" if t<.4 else "#0f0916",(0,y,1024,y+1),
                  Image.new("L",(1024,1),int(255*max(0,1-t*5,(t-.62)/.38))))
    png(A/"textures/environment/rift_clouds.png",sky.filter(ImageFilter.GaussianBlur(.85)))
    png(A/"textures/environment/rift_eye.png", ocular_vault(r))


def ocular_vault(r):
    """One radial iris. Filaments and forked vessels cross in front of the annuli."""
    from PIL import ImageChops
    size, c = 1024, 512
    def circle(rad, x=c, y=c):
        return x-rad,y-rad,x+rad,y+rad

    def polar(a,rad):
        return c+rad*math.cos(a),c+rad*math.sin(a)

    field=Image.new("RGB",(size,size))
    pen=ImageDraw.Draw(field)
    for radius in range(512,0,-1):
        t=radius/512
        red=round(82+121*math.exp(-((t-.46)/.18)**2)+50*math.exp(-((t-.11)/.09)**2))
        pen.ellipse(circle(radius),(red,round(red*.072),round(red*.135)))
    texture=Image.new("L",field.size,193)
    for res in (9,22,56,160,512):
        g=Image.new("L",(res,res))
        g.putdata([r.randrange(40,255) for _ in range(res*res)])
        texture=Image.blend(texture,g.resize(field.size,Image.Resampling.BICUBIC),.32)
    texture=ImageOps.autocontrast(texture).point(lambda n: 64+n*.74)
    field=ImageChops.multiply(field,texture.convert("RGB"))
    pen=ImageDraw.Draw(field,"RGBA")
    for i in range(3200):
        a=r.random()*math.tau
        start=r.uniform(10,255)
        extent=r.uniform(10,138)
        pen.line([polar(a,start),polar(a+r.uniform(-.018,.018),start+extent)],
                 r.choice([(255,102,82,60),(17,0,6,74),(255,169,122,37)]),r.choice([1,1,2,4]))
    light=Image.new("L",field.size)
    pen=ImageDraw.Draw(light)
    for radius,weight in [(15,3),(85,5),(142,6),(233,8)]:
        pen.ellipse(circle(radius),outline=252,width=weight)
        pen.arc(circle(radius+5),155,289,105,2)
        pen.arc(circle(radius-9),10,76,80,2)
    for i in range(170):
        a=r.random()*math.tau
        start=r.uniform(15,219)
        pen.line([polar(a,start),polar(a,start+r.uniform(5,67))],r.randrange(50,204),1)
    # White-hot knot and diffraction rays to the left of the pupil.
    for j in range(3):
        x,y,ray=[(429,512,113),(599,624,62),(726,439,49)][j]
        for i in range(32,0,-1):
            u=i/32
            pen.ellipse((x-ray*u,y-4*u,x+ray*u,y+4*u),int(246*(1-u)))
            pen.ellipse((x-7*u,y-ray*u*.38,x+7*u,y+ray*u*.38),int(255*(1-u)))
        pen.ellipse(circle(10-j*3,x,y),255)
    for sigma,color,scale in [(27,"#ff1208",3.6),(9,"#ff2638",2.7),(3,"#ff7a93",1.45),(0,"#fff9ee",1.25)]:
        layer=light.filter(ImageFilter.GaussianBlur(sigma)) if sigma else light
        glow=ImageOps.colorize(layer.point(lambda v: min(255,int(v*scale))),"#000000",color)
        field=ImageChops.add(field,glow)
    pen=ImageDraw.Draw(field,"RGBA")

    def vessel(x,y,angle,length,width,depth):
        course=angle
        for i in range(24):
            course+=r.gauss(0,.17)+.12*(angle-course)
            nx=x+math.cos(course)*length/24
            ny=y+math.sin(course)*length/24
            w=max(1,int(width*(1-i/26)**1.35))
            pen.line((x,y,nx,ny),(21,4,13,242),w)
            if w>5:
                pen.line((x-w*.31,y,nx-w*.31,ny),(220,51,48,143),max(1,w//14))
            if depth and i in (5,10,15,19):
                vessel(nx,ny,course+r.choice((-1,1))*r.uniform(.36,1),length*r.uniform(.25,.54),w*.41,depth-1)
            x,y=nx,ny
    for j in range(26):
        a=j*math.tau/26+r.uniform(-.11,.11)
        vessel(*polar(a,482),a+math.pi+r.uniform(-.46,.46),r.uniform(185,362),r.uniform(7,41),3)
    # The main cord twists up from beneath the outer rim.
    for j in range(13):
        ph=j*.57
        last=None
        for i in range(320):
            t=i/320
            x=512+(1-t)*(52*math.sin(7*t)+43*math.cos(ph+t*8))
            y=994-i
            w=round((1-t)**1.1*(13+9*math.sin(ph+t*6)))+1
            if last:
                pen.line((*last,x,y),"#29040f",w)
                pen.line((last[0]+w*.45,last[1],x+w*.45,y),"#f35a52",max(1,w//11))
            last=x,y
        vessel(x,y,-math.pi/2+r.uniform(-.62,.62),r.uniform(42,146),4,1)
    for i in range(210):
        x,y=polar(r.random()*math.tau,r.uniform(30,350))
        pen.ellipse(circle(r.choice([.5,1,2]),x,y),(255,172,77,r.randrange(80,256)))
    # Fade all four edges into the moving cloud layer.
    alpha=Image.new("L",field.size)
    pen=ImageDraw.Draw(alpha)
    for radius in range(511,244,-1):
        t=(512-radius)/267
        pen.ellipse(circle(radius),int(255*t*t*(3-2*t)))
    field.putalpha(alpha)
    return field


def build(A,D,put,png,lang):
    lang.update(words(0))
    sky(A,png)
    put(D/"damage_type/gaze_hemorrhage.json",{"message_id":"immortalpath.gaze_hemorrhage","scaling":"never","exhaustion":.2})
    for name,(_,_,color) in BLOCKS.items():
        texture = f"{M}:block/{name}"
        path=A/f"textures/block/{name}.png"
        count=8 if name in ("spirit_blood_fluid","living_sinew_tentacle","flesh_turf","veined_flesh_bark") else 1
        image=Image.new("RGBA",(16,16*count))
        for i in range(count):
            image.paste(tile(name,color,i),(0,i*16))
        png(path,image)
        if count>1:
            put(path.with_suffix(".png.mcmeta"),{"animation":{"frametime":5,"interpolate":True}})
        put(A/f"blockstates/{name}.json",{"variants":{"":{"model":texture}}})
        parts=boxes(name)
        if name=="spirit_blood_fluid":
            model={"textures":{"particle":texture}}
        elif parts:
            def material(i):
                if name=="faceless_mourner":
                    return "#mask" if i in (9,10) else "#glow" if i==14 else "#body"
                if name=="wandering_wick" and i==0:
                    return "#base"
                return "#pill" if name=="cursed_offering_plate" and i==3 else "#body"
            model={"textures":{"particle":texture,"body":texture,"pill":f"{M}:block/weeping_marrow_crystal",
                               "base":f"{M}:block/mourning_shale","glow":f"{M}:block/wandering_wick","mask":f"{M}:block/hooked_rib"},
                   "elements":[{"from":p[:3],"to":p[3:],"faces":{side:{"texture":material(i)}
                    for side in ("up","down","east","west","north","south")}} for i,p in enumerate(parts)]}
        else:
            model={"parent":"minecraft:block/cube_all","textures":{"all":texture}}
        put(A/f"models/block/{name}.json",model)
        if name in ("spirit_blood_fluid","sinew_cage"):
            continue
        put(A/f"models/item/{name}.json",{"parent":texture})
        loot=self_drop(name)
        if name=="weeping_marrow_crystal":
            loot["pools"].append({"rolls":3,"entries":[{"type":"minecraft:item","name":f"{M}:spirit_stone"}]})
        put(D/f"loot_table/blocks/{name}.json",loot)
    for mob in MOBS:
        drop="weeping_marrow_crystal" if mob=="ocular_warden" else "spirit_rice" if mob=="marrow_centipede" else "spirit_stone"
        put(D/f"loot_table/entities/{mob}.json",{"type":"minecraft:entity","pools":[{"rolls":1,
            "conditions":[{"condition":"minecraft:killed_by_player"}],"entries":[{"type":"minecraft:item","name":f"{M}:{drop}"}]}]})
