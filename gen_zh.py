"""Simplified Chinese for every line of in-game text. Run by gen_assets.py, after all English text is in place.

Stops the build if a key lacks Chinese, has no English, takes different %s arguments, or a book page is too long.
Keep spaces out of Chinese sentences: the game wraps at a space when it can, which leaves short lines."""
import re
import unicodedata

M = "immortalpath"


def keys(prefix, table):
    return {f"{prefix}.{M}.{k}": v for k, v in table.items()}


ZH = {
    f"itemGroup.{M}": "修仙：不朽之路",
    f"key.categories.{M}": "不朽之路",
    f"item.{M}.manual_void_step": "秘籍：踏虚轻功",
    f"item.{M}.manual_azure_body": "青灵星辉秘籍",
}

# arts: the skill, its key binding and its manual share a name, for whichever of the three it has
ARTS = {
    "reed_step": "踏苇步", "quarry_palm": "裂石掌", "oxhide_breath": "牛皮吐纳功", "qi_edge": "气刃",
    "third_ripple": "三叠浪", "severing_arc": "断流弧", "gale_thrust": "疾风刺", "hunting_star": "逐星箭",
    "void_eclipse": "裂虚蚀", "void_step": "踏虚步", "gale_fan": "疾风扇", "turning_canopy": "旋伞",
    "thunder_palm": "聚雷掌", "seven_thunders": "七重震雷经", "thunder_palace": "内景雷府",
    "thunder_body": "神雷圣体", "azure_body": "青灵星辉体",
}

ZH.update({
    "talent.immortalpath.iron_skin": "铁肤",
    "talent.immortalpath.iron_skin.desc": "多两颗心。",
    "talent.immortalpath.swift_step": "疾步",
    "talent.immortalpath.swift_step.desc": "移动快10%。",
    "talent.immortalpath.deep_breath": "长息",
    "talent.immortalpath.deep_breath.desc": "内力回复快五成。",
    "talent.immortalpath.riposte": "反击",
    "talent.immortalpath.riposte.desc": "招架后5秒内，下一次近战伤害翻倍。",
    "talent.immortalpath.light_body": "轻身",
    "talent.immortalpath.light_body.desc": "坠落不再伤你。",
    "talent.immortalpath.clear_blood": "净血",
    "talent.immortalpath.clear_blood.desc": "不惧中毒，火伤减半。",
    "talent.immortalpath.executioner": "斩决",
    "talent.immortalpath.executioner.desc": "对气血低于三成之敌，伤害加两成。",
    "talent.immortalpath.mountain": "不动如山",
    "talent.immortalpath.mountain.desc": "几乎不被击退。",
    "talent.immortalpath.second_wind": "回天",
    "talent.immortalpath.second_wind.desc": "致命一击下存活并复些气血，每5分钟一次。",
    "talent.immortalpath.qi_siphon": "吸灵",
    "talent.immortalpath.qi_siphon.desc": "每次近战命中回复5点内力。",
    "talent.immortalpath.blood_siphon": "噬血",
    "talent.immortalpath.blood_siphon.desc": "近战伤害的8%化为气血。",
    "talent.immortalpath.frugal": "省力",
    "talent.immortalpath.frugal.desc": "功法内力消耗减两成。",
    "screen.immortalpath.talents": "天赋",
    "screen.immortalpath.talents_title": "天赋树",
    "screen.immortalpath.talents_hint": "每行择一，此世不改。",
    "msg.immortalpath.talent_waiting": "有天赋可择，请开人物面板。",
    "msg.immortalpath.talent_taken": "你已悟得%s。",
    "msg.immortalpath.second_wind": "回天！",
    "msg.immortalpath.milestone_3": "%s里程：出手更快。",
    "msg.immortalpath.milestone_7": "%s里程：每第三击势大力沉。",
    "msg.immortalpath.milestone_10": "%s里程：兵刃生辉。",
})

ZH.update({
    f"advancement.{M}.root": "修仙：不朽之途", f"advancement.{M}.root.desc": "凡途自凡人始。以战斗与冥想修炼。",
    f"advancement.{M}.bottleneck": "瓶颈", f"advancement.{M}.bottleneck.desc": "蓄满感悟，再以蓄力重击求战悟。",
    f"advancement.{M}.three_flowers": "三花聚顶", f"advancement.{M}.three_flowers.desc": "凡人感悟、战悟皆满时，潜行静立。",
    f"advancement.{M}.five_energies": "五气朝元", f"advancement.{M}.five_energies.desc": "研读宗门长老的悟道卷轴。",
    f"advancement.{M}.pinnacle": "登峰造极", f"advancement.{M}.pinnacle.desc": "悟道印、兵器五级、丹术五级，并斩一大宗主。",
    f"advancement.{M}.qi_condensation": "炼气", f"advancement.{M}.qi_condensation.desc": "穿过天界浮岛的登仙门。",
    f"advancement.{M}.art": "初得功法", f"advancement.{M}.art.desc": "研读秘籍，习得一门功法。",
    f"advancement.{M}.talent": "天赋初成", f"advancement.{M}.talent.desc": "于人物面板择一天赋。",
    f"advancement.{M}.all_talents": "天赋大成", f"advancement.{M}.all_talents.desc": "四行天赋皆有所择。",
    f"advancement.{M}.mastery_3": "熟手", f"advancement.{M}.mastery_3.desc": "兵器造诣三级：出手更快。",
    f"advancement.{M}.weapon_trial": "试炼有成", f"advancement.{M}.weapon_trial.desc": "只用一门兵器击杀精英，通过试炼。",
    f"advancement.{M}.mastery_7": "杀招", f"advancement.{M}.mastery_7.desc": "兵器造诣七级：第三击势大力沉。",
    f"advancement.{M}.mastery_10": "兵刃生辉", f"advancement.{M}.mastery_10.desc": "兵器造诣十级：兵刃生辉。",
    f"advancement.{M}.alchemy_1": "初开丹炉", f"advancement.{M}.alchemy_1.desc": "炼丹或制毒膏，丹术达一级。",
    f"advancement.{M}.alchemy_5": "丹道有成", f"advancement.{M}.alchemy_5.desc": "丹术达五级。",
    f"advancement.{M}.sect_victory": "踢馆", f"advancement.{M}.sect_victory.desc": "击败一位宗门长老。",
    f"advancement.{M}.great_master": "斩巨擘", f"advancement.{M}.great_master.desc": "参与击败一位大宗门之主。",
    f"advancement.{M}.regression": "重活一世", f"advancement.{M}.regression.desc": "身死，携功法重新醒来。",
})

ZH.update(keys("key", {
    "weapon_art": "兵器绝技", "sanctum": "进出洞天", "character": "人物与功法", "roll": "翻滚", "parry": "招架",
}))

ZH.update(keys("block", {
    "sect_gate": "烬门山门（宗门挑战）", "spirit_stele": "灵碑", "dew_grass": "凝露灵草", "venom_lily": "毒百合",
    "past_life_grave": "前世之墓", "binding_seal": "缚灵阵", "slaughter_seal": "杀戮阵", "gathering_seal": "聚灵阵",
    "cloudstone": "云石", "spirit_turf": "灵草皮", "sky_black_brick": "天墨砖", "sky_rune_stone": "天纹石",
    "ascension_gate": "登仙门", "sky_peak_rock": "天峰岩", "sky_stairs": "云石阶", "ascension_door": "封印的登仙石门",
    "thunder_anchor": "四象雷心", "azure_anchor": "五行之心", "revival_altar_anchor": "还魂祭坛",
    "skull_pile": "骷髅堆", "jade_ghost_lantern": "碧鬼灯", "crimson_ghost_lantern": "血鬼灯",
    "shrouded_corpse": "裹尸", "wailing_face": "哀嚎之面", "blood_talisman": "血符", "blood_rune": "血纹",
    "loom_gate": "青霄织阁山门（宗门挑战）", "thunder_gate": "金雷宫山门（宗门挑战）",
    "lantern_gate": "幽灯谷山门（宗门挑战）", "ghost_gate": "鬼谷山门（宗门挑战）",
    "frost_gate": "霜莲宗山门（宗门挑战）", "iron_gate": "铁山宗山门（宗门挑战）",
}))

ZH.update(keys("item", {
    "ancient_inheritance": "上古传承", "beast_core": "妖丹", "venom_sac": "毒囊", "venom_paste": "毒膏",
    "iron_spear": "铁枪", "qi_gathering_pill": "聚气丹", "marrow_washing_pill": "洗髓丹", "mending_pill": "回春丹",
    "antidote_pill": "解毒丹", "stillwater_pendant": "静水玉佩", "soul_banner": "招魂幡", "innocent_soul": "无辜之魂",
    "hollow_edge_shard": "虚刃碎片", "comprehension_scroll": "悟道卷轴", "comprehension_seal": "破境悟道印",
    "ascension_talisman": "登仙符", "ascension_talisman.hint": "载绝顶境修士往返天界",
    "iron_fan": "铁扇", "oil_umbrella": "油纸伞", "jian": "长剑", "dao": "单刀", "great_sabre": "大砍刀",
    "thunder_greatsword": "天雷巨剑", "twin_daggers": "双匕", "guandao": "关刀", "iron_staff": "铁棍",
    "azure_gauntlets": "青虎拳套", "throwing_knife": "飞刀", "sleeve_darts": "袖箭筒", "sleeve_dart": "袖箭",
    "spirit_pipa": "鬼谷琵琶", "spirit_pipa.sword": "赤灵剑", "white_bone_greatsword": "白骨巨剑",
    "thunder_invitation": "金雷请帖", "azure_invitation": "青霄请帖", "azure_challenge": "青虎挑战令",
    "ghost_invitation": "白骨请帖", "beginner_guide": "行者入门录", "magma_core": "熔岩核心",
    "ascension_stele": "登仙门石碑",
    "ascension_stele.hint": "携至登仙门前：绝顶境修士即使感悟或战悟未满亦可通过",
    "molten_greatsword": "苏鲁特拉的熔火巨剑",
    "molten_greatsword.hint": "兵器绝技键：烈焰弯月斩。潜行时：后跃并以熔岩阻敌",
    "cinderheart_spear": "烬心枪", "cinderheart_spear.hint": "攻击距离长，命中者燃烧",
    "golden_thunder_seal": "金雷悟道印", "three_flowers_seal": "三花悟道印", "white_bone_seal": "白骨悟道印",
}))

ZH.update(keys("entity", {
    "sect_disciple": "烬门外门弟子", "sect_master": "烬门门主", "master_name_cinder": "烬门侯长老",
    "cinder_boar": "烬火野猪", "mire_widow": "沼泽寡妇蛛", "crag_ape": "岩猿", "remnant_spirit": "残魂",
    "spirit_name": "提灯老者", "soul_shade": "魂影", "heart_demon": "心魔", "jade_python": "巨型碧蟒",
    "thunderbird": "雷鸟", "stoneback_tyrant": "石背暴君", "flying_knife": "飞刀", "flying_dart": "袖箭",
    "ghost_disciple": "鬼谷弟子", "ghost_elder": "白骨鬼魔", "master_name_ghost": "鬼谷仙子",
    "loom_disciple": "青霄织阁弟子", "loom_elder": "青霄织阁长老", "thunder_disciple": "金雷宫弟子",
    "thunder_elder": "金雷宫长老", "lantern_disciple": "幽灯弟子", "lantern_elder": "幽灯长老",
    "master_name_loom": "青虎蓝震", "master_name_thunder": "雷尊康", "master_name_lantern": "守灯人温老",
    "gale_wolf": "疾风狼", "stone_tortoise": "石龟", "thunder_hawk": "雷鹰", "venom_adept": "毒修",
    "blood_cultivator": "血修", "corpse_puppet": "尸傀", "cutthroat": "刀匪", "bandit_archer": "匪帮弓手",
    "bandit_brute": "匪帮力士", "bandit_chieftain": "匪首", "frost_disciple": "霜莲弟子",
    "frost_elder": "霜莲长老", "iron_disciple": "铁山弟子", "iron_elder": "铁山长老",
    "master_name_frost": "霜莲宗白婆婆", "master_name_iron": "铁山宗石长老", "suruhtra": "苏鲁特拉",
}))

ZH.update(keys("rank", {
    "mortal": "凡人", "three_flowers": "三花聚顶", "five_energies": "五气朝元", "pinnacle": "绝顶境",
    "qi_condensation": "练气期修士",
}))
ZH.update(keys("root", {"metal": "金", "wood": "木", "water": "水", "fire": "火", "earth": "土"}))
ZH.update(keys("weapon", {"sword": "剑", "spear": "枪", "bow": "弓", "fan": "扇", "umbrella": "伞"}))
ZH.update(keys("effect", {
    "void_scar": "虚空裂痕", "bleeding": "流血", "sundered": "破甲", "stunned": "眩晕", "scorched": "灼烧",
}))
ZH.update({
    "gamerule.immortalpathRegression": "死后回归",
    "gamerule.immortalpathEclipseGriefing": "裂虚蚀破坏地形",
    "death.attack.immortalpath.severing": "%1$s被%2$s一指洞穿",
    "death.attack.immortalpath.bone_blade": "%1$s被%2$s从背后一剑穿心",
})

ZH.update(keys("hud", {
    "energy": "内力%s/%s", "training": "修炼%s", "combo": "第三剑", "mastery": "%s造诣%s/10",
    "toxicity": "丹毒%s/100", "venom": "淬毒：剩余%s击", "life": "第%s世", "sanctum": "[%s]进入洞天",
    "inside": "[%s]离开。此处光阴流速加倍", "souls": "魂魄%s/20，心魔%s/100", "edge": "虚刃：觉醒之路已断",
}))

ZH.update(keys("screen", {
    "title": "修行录", "arts": "已学功法：%s/%s", "none": "尚未习得功法。研读武学秘籍即可学会。",
    "press": ">按键<", "equip": "装备", "unequip": "卸下", "passive": "被动", "clash": "按键冲突：%s",
    "qi": "气：%s/%s", "training": "修炼：%s", "root": "灵根：%s", "root_asleep": "灵根：沉睡", "root_waking": "灵根：%s萌动，%s%%", "way_root": "于五行之物旁冥想", "life": "世数：%s", "sects": "胜宗门数：%s",
    "mastery_sword": "剑术造诣：%s/10（+%s%%）", "mastery_spear": "枪术造诣：%s/10（+%s%%）", "mastery_bow": "弓术造诣：%s/10（+%s%%）",
    "mastery_exotic": "扇术造诣：%s/10（+%s%%）", "realm_power": "血+%s 攻+%s 减伤%s%%", "toxicity": "丹毒：%s", "venom": "淬毒：%s", "souls": "幡中魂魄：%s",
    "demon": "心魔：%s", "sanctum_yes": "洞天：按%s", "art_key": "手持对应兵器时，%s亦可施展",
    "sanctum_no": "洞天：未开", "edge": "虚刃：境界受限", "stamina": "体力：%s/%s", "comprehension": "感悟：%s/%s",
    "insight": "战悟：%s/%s", "way_fight": "蓄力重击、闪避", "way_meditate": "现在静坐冥想",
    "way_scroll": "需长老卷轴", "way_seal": "需长老悟道印", "way_gate": "天门在等你",
    "need_weapon": "-兵器绝技达5级", "need_alchemy": "-炼丹达5级", "need_master": "-击败一位大宗师",
    "alchemy": "炼丹：%s/10", "trial_sword": "剑：试炼待启", "trial_spear": "枪：试炼待启",
    "trial_bow": "弓：试炼待启", "trial_exotic": "扇：试炼待启",
}))

ZH.update(keys("msg", {
    "learned": "你学会了%s", "awaken": "凡尘就此远去。灵根在你体内萌动，仍在沉睡：于五行之物旁冥想，方能唤醒。",
    "root_gathers": "%s气聚于灵根：%s%%", "root_nothing": "此处之气无属性。去火、水、林木、金铁或深岩之旁静坐。",
    "root_wakes": "灵根觉醒：%s。此生不改。", "not_learned": "你尚未学会此功法",
    "rank_too_low": "你的肉身尚承受不住此功法", "cooling": "气息尚未平复", "no_energy": "内力不足",
    "disciples_first": "先击败弟子，方可挑战掌门", "sect_defeated_cinder": "你击败了烬门",
    "challenge_active": "已有一场挑战正在进行", "challenge_begin_cinder": "烬门应下了你的挑战！",
    "already_awakened": "你早已踏上仙途", "no_weapon": "须手持兵器方可施展兵器绝技",
    "mastery": "你的%s术更进一层：造诣%s（伤害+%s%%）", "toxic": "丹药服得太多！丹毒反噬己身。",
    "venom_applied": "兵器已淬毒（可用%s击）", "regressed": "你再度醒来。这是第%s世：功法犹在，肉身须重新锤炼。",
    "grave_at": "你的前世之墓位于%s %s %s（%s）", "grave_not_yours": "此墓中葬着他人的一生",
    "sanctum_claimed": "玉佩沉入胸口，一方广阔寂静的天地在你体内开启。", "sanctum_bound": "你的神魂已有一方洞天",
    "no_sanctum": "你尚无内景洞天", "sanctum_combat": "受敌攻击时无法遁入", "sanctum_missing": "此世界无法开启洞天",
    "no_souls": "幡中空无一魂", "too_many_shades": "你至多驱使三道魂魄", "demon_stirs": "心中似有异动。速速冥想。",
    "demon_close": "你的心魔即将破出！", "demon_manifests": "你的心魔现身，要夺舍于你！",
    "demon_slain": "你亲手斩灭心魔，灵台清明。", "seal_charge": "阵法余能：%s秒（投入妖丹可补充）",
    "need_sword": "唯有剑能承载此招",
    "edge_warning": "此刃会断你前路：持有它便无法觉醒。再次使用碎片即表示接受。",
    "edge_taken": "虚刃融入体内。自此招招入骨，头顶天路闭合。", "edge_held": "你已持有虚刃",
    "edge_too_late": "你已觉醒的灵根排斥这碎片",
    "edge_ceiling": "虚刃阻断了去路。潜行触碰灵碑可将其驱散，代价是一半修为。",
    "edge_dispersed": "虚刃消散，半生修为随之而去。前路重新开启。",
    "wrong_weapon": "%s须手持相应的兵器", "no_steps": "步法之气尚未重聚", "bottleneck": "你的修行遇上了瓶颈",
    "insight_full": "心有所感，破境之机已近。", "breaking_through": "静守勿动……",
    "stele_full": "突破之前，灵碑已无可教你", "stele_quiet": "灵碑沉寂，明日再来",
    "stele_taught": "碑上刻痕令你的感悟更深", "inheritance_nothing": "这份传承对你暂无新益",
    "inheritance_taken": "一位亡故宗师的生平战斗掠过你的脑海", "seal_too_weak": "这份文字已无法助你更进一步",
    "seal_no_bottleneck": "你尚无瓶颈可破", "seal_no_insight": "战悟不足，这些文字于你毫无意义",
    "gate_realm": "唯绝顶境者可过", "gate_comprehension": "你的根基尚未圆满",
    "gate_insight": "你历战尚少，参不透此门", "gate_calls": "天上有一道门在召唤你",
    "talisman_here": "登仙符只在此界的露天之下回应", "alchemy": "你的炼丹术精进：%s级",
    "trial_ready": "你的%s术不经试炼无法再进。只用此兵器击杀一名精英。",
    "trial_begun": "与%s的试炼开始。切勿换手中之物。", "trial_passed": "试炼通过！%s术造诣现为%s",
    "trial_broken": "试炼失败：%s", "trial_switched": "你换了别的东西。", "trial_art": "你动用了别的功法。",
    "trial_outside": "旁人之力伤了你的对手。", "trial_fled": "你脱离了战斗。",
    "unworthy": "文字不为你显现。绝顶境仍要求你：", "need_weapon": "-一门兵器绝技达%s级（通过其试炼）",
    "need_alchemy": "-炼丹达%s级（炼制丹药）", "need_master": "-战胜金雷宫、青霄织阁或鬼谷之主",
    "master_slain": "一位大宗师败在你手下。", "old_isle": "已移除旧浮岛的%s个方块",
    "pipa_no_qi": "气不足，无法拨动琴弦", "no_darts": "袖箭已用尽",
    "invitation_seen": "弟子见到请帖，躬身放行", "challenge_begin_loom": "青霄织阁应下了你的挑战！",
    "sect_defeated_loom": "你击败了青霄织阁", "challenge_begin_thunder": "金雷宫应下了你的挑战！",
    "sect_defeated_thunder": "你击败了金雷宫", "challenge_begin_lantern": "幽灯谷应下了你的挑战！",
    "sect_defeated_lantern": "你击败了幽灯谷", "challenge_begin_ghost": "鬼谷应下了你的挑战！",
    "sect_defeated_ghost": "你击败了鬼谷", "challenge_begin_frost": "霜莲宗应下了你的挑战！",
    "challenge_begin_iron": "铁山宗应下了你的挑战！", "sect_defeated_frost": "你击败了霜莲宗",
    "sect_defeated_iron": "你击败了铁山宗", "gate_guarded": "苏鲁特拉仍在追杀你，天门不会开启",
    "weapon_seized": "你的兵器被白骨鬼魔夺走了！", "weapon_returned": "兵器回到了你的手中。",
}))

ZH.update(keys("spirit", {
    "lesson": "看仔细了。我只演示一次。", "lesson_cost": "我记忆残缺。取一枚妖丹来，我便为你忆起一门功法。",
    "advice_rank": "余下的功法会毁了你的身子。修炼之后再来问我。",
    "advice_toxin": "你一身丹渣气味。先静坐调息，再吞下一颗。",
    "advice_awaken": "凡人功法我已尽授。去登上绝顶境吧，天上之门自会唤你。",
    "advice_awakened": "你已越过我陨落其下的那道门。继续走吧。",
}))

ZH.update(keys("thunder", {
    "intruder": "又一只不请自来、爬上我石阶的虫子。",
    "guest": "是持帖的客人。站着好好瞻仰。若是活腻了，拔剑便是。",
    "aggro": "你竟敢不请自来，踏足金雷宫？", "low_realm": "哼。根基粗劣，连给外院扫地都不配。",
    "dodged": "慢着……这步法……哼，无礼终究要付出代价！",
    "transition": "够了！滚吧，狂妄小辈！见识四象天雷！", "ultimate": "在天威审判之下倒下吧！",
    "player_defeat": "认清你的斤两，凡人。上天从不宽恕放肆。",
    "defeat_final": "不可能……金雷宫的威名……岂能断送于此……",
}))
ZH.update(keys("azure", {
    "intruder": "不请自来，爬了这么高。腿脚不错。让我看看别的本事。",
    "guest": "是客人啊。想看多久都行。想学点什么，便朝我出招。",
    "aggro": "让我看看你的根基。青霄织阁不用丹药，只凭一双拳头。",
    "fortify": "五行不动，万法皆承！有本事就破我的铁身！",
    "grab": "太僵了！站起来，我还没教完！", "broken": "哈！好扎实的一击！要的就是这股劲！",
    "transition": "漂亮。那就接我的星辉虚体，让我看看你能否触及天外！",
    "ultimate": "昼为青灵，夜为星辉：五行归元！",
    "player_defeat": "心气足了再站起来。正道本就是走过无穷试炼。",
    "defeat_final": "好一只傲骨之拳，竟敢打向无人能及之处……打得好，徒儿。继续向上攀吧……",
    "pierce": "这一指，任何护甲都救不了你。躲开！",
}))
ZH.update(keys("ghost", {
    "intruder": "有个带着热气的人走进了我的山谷。留下吧，来的人都留下了。",
    "guest": "一位带着我一根骨头的客人。想听便听一曲。莫碰琴弦。",
    "aggro": "鬼谷来客了？且容奴家为你弹一曲送别。", "drain": "你的生气，真甜……",
    "summon": "……谷中亡者也盼着有人作伴。", "transform": "你坏了我的曲子。也罢，就在我赤刃之下起舞吧！",
    "fake_death": "终于……清静了……",
    "ambush": "愚蠢的修士。你以为凡俗一击便能杀得了白骨鬼魔？这东西我收下了。",
    "returned": "啧，难缠的虫子！把我的猎物还来！", "defeat_final": "山谷……冷了……记住这笔刻骨之债……",
}))
ZH.update(keys("suruhtra", {
    "aggro": "哼。又一只虫子闯进我的地盘……让我看看你配不配我出剑。",
    "disengage": "啧，好利的手段。犯不着跟疯子拼命。",
    "transition": "不可能！区区挑战者竟能逼退苏尔特尔的第176子？好，在诸神黄昏的烈焰中燃尽吧！",
    "ultimate": "在我父亲的遗泽之下化为灰烬吧！", "player_defeat": "我只打有把握的仗。认清你的身份。",
    "defeat_final": "不……不该是这里……竟败给你这样的人……",
}))
ZH.update(keys("bossbar", {
    "suruhtra_1": "苏鲁特拉——苏尔特尔第176子", "suruhtra_2": "苏鲁特拉——诸神黄昏之焰",
    "thunder_1": "雷尊康——一宗之主", "thunder_2": "雷尊康——四象天雷",
    "azure_1": "蓝震——青虎武圣（昼：青灵）", "azure_2": "蓝震——星辉虚体（夜：归元）",
    "ghost_1": "鬼谷绝色仙子", "ghost_2": "赤焰女剑客", "ghost_3": "白骨鬼魔",
}))

ZH.update({f"guide.{M}.page_{i}": page for i, page in enumerate([
    "§l行者入门录§r\n\n你是一介凡人。修行之路：\n\n1.凡人\n2.三花聚顶\n3.五气朝元\n4.绝顶境\n5.练气期\n\n至第四境，天界浮岛方开。",
    "§l基本按键§r\n\n%s：人物面板，查看境界、进度与功法。\n\n%s：翻滚避险。\n\n持兵器时轻按%s招架。\n\n白色标记：招架。\n红色标记：快躲。",
    "§l进境§r\n\n进境靠两样东西。\n\n§l感悟§r随战斗、施展功法与冥想增长，遇§l瓶颈§r而止。\n\n其后是§l战悟§r：对妖邪打出蓄满力的近战攻击。",
    "§l冥想§r\n\n按住%s，在地上静立不动。\n\n可恢复体力，并略增感悟。\n\n唯有凡人能借此破境。",
    "§l速成之法§r\n\n灵碑：2深板岩圆石、紫水晶碎片、金锭。每日一次，增四分之一感悟。\n\n洗髓丹：2凝露灵草、妖丹。",
    "§l凡人至三花§r\n\n蓄满感悟。\n打出10次蓄力重击。\n再冥想数息。\n\n第一朵花赐你轻身步法。",
    "§l宗门§r\n\n荒野中立有山门。烬门山门可自制：2石砖、铁锭、木炭。\n\n触碰山门即可挑战。先胜弟子，再战长老。",
    "§l直至五气§r\n\n感悟与战悟皆满后，研读典籍。\n\n§l三花：§r长老卷轴。\n\n§l五气：§r悟道印。绝顶境要求更多，请翻页。",
    "§l绝顶境§r\n\n仅凭悟道印无法开启。还需：\n\n1.一门兵器绝技达5级。\n2.炼丹达5级。\n3.今世击败过一位大宗门之主。",
    "§l兵器试炼§r\n\n每级所需递增。临近5级时，只用该兵器击杀一名精英（匪首、长老或劫掠兽）。\n\n须从未受伤的敌人打起，不可换手、用他法或借力。",
    "§l炼丹§r\n\n炼制即修习：聚气丹、回春丹、解毒丹、洗髓丹与毒膏。\n\n稀有丹药所得更多。级数越高所需越多，至5级须开炉无数。",
    "§l功法§r\n\n研读秘籍可学功法。秘籍可制作或寻得。\n\n在面板（%s）中装备并设键。\n\n兵器绝技：%s。\n\n强敌伤害极高，必要时快逃。",
    "§l死亡§r\n\n身死并非终结。你回到道途起点，功法、造诣与丹术犹存，且修行更快。\n\n遗物留在殒身处的墓中。此书可重订：书加木棍。",
    "§l三大宗门§r\n\n金雷宫：高山之巅。\n青霄织阁：高原与古林。\n鬼谷：黑森林或沼泽中的深渊。\n\n三位宗主极为凶险。持请帖可安然入内。",
    "§l前往天界§r\n\n1.达到§l绝顶境§r。\n\n2.你会获赐登仙符。（遗失了？金锭、紫水晶碎片、羽毛。）\n\n3.在主世界使用。",
    "§l浮岛之上§r\n\n此地巨兽横行。\n\n登仙符随时可带你返回。\n\n天门前守着火焰巨人苏鲁特拉。他与你交战时，门不会开。",
    "§l登仙门§r\n\n须身在绝顶境、感悟与战悟皆满，再触碰天门。\n\n从苏鲁特拉处夺得的石碑，可补感悟或战悟之缺。",
    "§l门后§r\n\n过门即是练气期，武道至此而终，仙道由此而始。\n\n一路珍重。",
    "§l宗门归属§r\n\n手持宗门令牌触碰山门或宗门长老，即可拜入。\n\n潜行触碰长老可领差事。\n\n长老以灵石交易。",
    "§l传闻§r\n\n野外有游人往来。以回春丹或解毒丹救治伤者。\n\n他们与传闻卷轴会透露大宗门所在。",
    "§l业力§r\n\n所作所为，定你正邪。\n\n心境不宁者破境时，心魔化影拦路。斩之，或服清心丹。",
], start=1)})

# sects, wanderers and karma
ZH.update({f"item.{M}.{k}": v for k, v in {
    "spirit_stone": "灵石", "sect_token": "宗门令牌", "bandage": "绷带", "stamina_pill": "养力丹",
    "blood_frenzy_pill": "燃血丹", "clear_heart_pill": "清心丹", "rumor_scroll": "传闻卷轴",
    "wayfinder_talisman": "寻宗符"}.items()})
ZH.update(keys("entity", {
    "folk": "游人", "folk_elder": "%s长老", "folk_injured": "负伤的%s弟子", "folk_rogue": "行脚散修",
    "folk_scout": "魔道探子", "heart_mirror": "心魔镜影", "enforcement_elder": "执法长老"}))
ZH.update(keys("sect", {"cinder": "烬门", "frost": "霜莲", "iron": "铁岳", "loom": "青霄织阁", "thunder": "金雷宫",
                        "lantern": "幽灯", "ghost": "鬼谷"}))
ZH.update(keys("sect_rank", {"enemy": "仇敌", "outsider": "外人", "outer": "外门弟子", "inner": "内门弟子",
                             "core": "核心弟子"}))
ZH.update(keys("rumor", {"thunder": "有金殿立于峰巅引雷，在%1$s，%2$s。", "loom": "高地古林中垂着青色丝幔，在%1$s，%2$s。",
                         "ghost": "幽暗之地裂开一处白骨深谷，在%1$s，%2$s。"}))
ZH.update(keys("bearing", {"north": "北方", "northeast": "东北方", "east": "东方", "southeast": "东南方",
                           "south": "南方", "southwest": "西南方", "west": "西方", "northwest": "西北方"}))
ZH.update(keys("band", {"near": "近在左近", "some_way": "有些路程", "far": "路途遥远", "very_far": "远在天边"}))
ZH.update(keys("errand", {"herbs": "差事：采凝露灵草（%s/%s）", "bandits": "差事：剿除匪徒（%s/%s）",
                          "beast": "差事：猎杀灵兽（%s/%s）"}))
ZH.update(keys("msg", {
    "path_righteous": "正道", "path_demonic": "魔道", "path_unaligned": "中立",
    "standing": "%s如今视你为：%s", "already_pledged": "你已是%s弟子。", "pledged_elsewhere": "须先脱离本门，方可拜入%s。",
    "sect_refuses": "%s不肯收你。", "pledged": "你拜入%s门下。", "betrayed": "你叛出%s。其弟子将追杀你一段时日。",
    "renounce_warning": "再问一次即叛出%s，此事将记为背叛。", "rested": "门中清静，让你恢复元气。",
    "hunted": "正道弟子寻上门来。", "needs_medicine": "需要回春丹或解毒丹。", "tended": "气息渐稳。此恩必记。",
    "errand_done": "差事完成。", "errand_ready": "差事已办妥，回报长老。", "no_rumor": "一时想不起什么新消息。",
    "reading": "你细细研读卷轴……", "no_way": "符纸微动，但你尚未听闻任何宗门所在。", "elder_refuses": "长老背过身去。",
    "scout_refuses": "探子啐了一口：“正道走狗。”", "clear_heart": "心如止水。",
    "mirror_rises": "你的影子拦住去路。斩之方可破境。", "mirror_slain": "影子碎散，再无阻碍。"}))
ZH.update(keys("screen", {
    "standing": "声望", "standing_title": "你的声望", "karma": "道途：%s（%s）", "rogue": "散修，未投任何宗门",
    "pledged": "师承%s：%s", "rep": "%s（%s）", "no_errand": "暂无差事。潜行触碰长老可领取。", "rumors": "传闻",
    "no_rumors": "尚无传闻。救治伤者或购买传闻卷轴。"}))

# mortal wares, the furnace, rites, rematch tokens and the tribulation
ZH.update(keys("block", {"iron_root": "铁根草", "moon_lotus": "月华莲", "gale_mint": "疾风薄荷",
                         "ember_ginseng": "赤焰参", "pill_furnace": "丹炉"}))
ZH.update(keys("item", {
    "pure": "纯品%s", "beast_marrow": "兽髓", "spirit_ink": "灵墨", "bone_refining_pill": "锻骨丹",
    "swift_breath_pill": "疾息丹", "ember_vein_pill": "赤脉丹", "lotus_dew": "莲露", "whetstone": "磨刀石",
    "sharpening_oil": "淬锋油", "steady_hand_talisman": "定腕符", "lightning_ward_talisman": "避雷符",
    "thunder_challenge": "雷霆战帖", "bone_challenge": "白骨战帖"}))
ZH.update(keys("effect", {"bone_refined": "锻骨", "ember_vein": "赤脉", "swift_breath": "疾息", "steady_hand": "定腕",
                          "lightning_ward": "避雷"}))
ZH.update(keys("element", {"metal": "金", "wood": "木", "water": "水", "fire": "火", "earth": "土"}))
ZH.update(keys("screen", {"rites": "五行（%s/3）："}))
ZH["gamerule.immortalpathMirrorGriefing"] = "心魔招式可毁方块并引火"
ZH.update(keys("msg", {
    "rite_lit": "%s气应你。五行已得%s。", "rite_incomplete": "须先在五行中的三处潜行静坐。",
    "hone_no_blade": "另一只手需持近战兵器。", "honed": "锋刃已淬。", "furnace_busy": "丹炉正在炼丹。",
    "furnace_no_recipe": "这些药材炼不出丹。", "pure_grade": "炼成纯品丹药。", "seek_sky": "天道寻不到你。去见天之处。",
    "tribulation_1": "天道回应。第一道雷将至。", "tribulation_2": "双雷齐落。跃过雷波。", "tribulation_3": "心魔成形。",
    "tribulation_4": "最后一道天柱正在凝聚。", "tribulation_flee": "天劫无处可逃。回到阵中。",
    "tribulation_failed": "渡劫失败。", "dao_heart": "道心淬炼。气海更广。",
    "star_primed": "逐星蓄势。下一箭承星之力。"}))
ZH.update(keys("guide", {
    "page_22": "§l丹炉§r\n\n右键投入药材，再投煤炭。\n\n比工作台慢，但丹术增长更多，还可能出纯品。",
    "page_23": "§l五行仪§r\n\n三花境时，在金、木、水、火、土旁潜行静止。\n\n得其三方可入五气境。",
    "page_24": "§l天劫§r\n\n绝顶破境须受天劫。立于露天阵中。\n\n翻滚、踏虚或招架以应雷霆。第三波是你的心魔。"}))

# foundation, intent, sense, the Dao paths, talismans and formations
ZH.update(keys("key", {"sense": "神识"}))
ZH.update(keys("block", {"spirit_stone_ore": "灵石矿脉", "formation_flag": "阵旗"}))
ZH.update(keys("effect", {"concealed": "隐匿"}))
ZH.update(keys("foundation", {"low": "下品", "mid": "中品", "high": "上品", "peak": "极品"}))
ZH.update(keys("dao", {
    "heaven": "天道", "heaven.desc": "阵法范围与时长增三成。符箓威力增三成。神识更广。阵中回气更快。近战减一成。",
    "earth": "地道", "earth.desc": "多两颗心。更难击退。虚空斩震波更强。虚步回复慢一成。",
    "heart": "心道", "heart.desc": "绝技伤害增一成半。出手更快。招架更宽。每一次杀戮都撩动心魔。"}))
for prefix, grade in (("", ""), ("spirit_", "灵品·"), ("earth_", "地品·")):
    ZH.update(keys("item", {prefix + k: grade + v for k, v in {
        "concealment_talisman": "隐匿符", "thunder_break_talisman": "破雷符", "vajra_talisman": "金刚符",
        "substitute_talisman": "替身符", "sword_light_talisman": "剑光符"}.items()}))
ZH.update(keys("item", {"talisman_paper": "符纸", "talisman_brush": "符笔", "spirit_gathering_disk": "聚灵阵盘",
                        "suppressing_disk": "镇压阵盘", "killing_disk": "杀阵盘", "illusion_disk": "迷雾阵盘"}))
ZH.update(keys("screen", {
    "intent_on": "杀意感知：开", "intent_off": "杀意感知：关", "dao_title": "择定大道", "dao_take": "行此道",
    "foundation": "凡基：%s（+%s%%）", "foundation_so_far": "当前凡基：%s", "dao": "大道：%s",
    "inscription": "符阵造诣：%s / 10"}))
ZH.update(keys("msg", {
    "foundation": "凡基已定：%s。", "dao_chosen": "你踏上%s。", "sense_locked": "神识至五气朝元方醒。",
    "sense_wait": "神识尚未凝聚。", "sense_no_qi": "气力不足，神识难展。", "sense_danger": "有远胜于你之物在近旁。",
    "substitute": "纸人替你受了这一击。", "inscription": "符阵造诣升至%s级。", "array_idle": "此旗无阵相应。",
    "array_fuel": "阵法尚可维持%s秒。", "array_taken": "此旗已属一阵。", "array_few": "布阵需十八格内至少三面阵旗。",
    "array_cap": "最多同时维持两座阵法。", "array_court": "庭中无战事，不可在此立伤人之阵。",
    "array_no_stone": "启阵需一枚灵石。"}))
ZH.update(keys("guide", {
    "page_25": "§l凡基§r\n\n兵器、丹术、五行与击败的宗主，共定凡基，入练气时封定。\n\n三花起可感杀意：白可招架，红须闪避。",
    "page_26": "§l神识与大道§r\n\n五气起按神识键，可寻敌、药草与灵脉。\n\n渡劫后择天、地、心一道。一世一次。",
    "page_27": "§l阵法§r\n\n插三至五面阵旗，以阵盘击一旗。需一枚灵石。\n\n再投灵石续阵。毁任一旗则阵破。"}))

PAGE_WIDTH, PAGE_LINES = 114, 14


def arguments(text):
    """What a line takes from the game: the positions it names, or how many plain %s it has."""
    named = sorted(re.findall(r"%(\d+)\$s", text))
    return named, text.count("%s")


def lines(page):
    """Roughly how many lines the book wraps a page into: a full-width character is 9 pixels, others about 6."""
    total = 0
    for line in re.sub("§.", "", page).replace("%s", "右键单击").split("\n"):
        used, total = 0, total + 1
        for char in line:
            wide = 9 if unicodedata.east_asian_width(char) in "WFA" else 6
            if used + wide > PAGE_WIDTH:
                used, total = 0, total + 1
            used += wide
    return total


# the mortal story (gen_story.py)
ZH.update({
    "lore.immortalpath.chapter_0": "尘与凡血",
    "lore.immortalpath.chapter_0.text": "你醒来时，身边只有一本书。\n熬过一夜，去寻游方之人，或山野间的小宗别院。\n三花聚顶之时，内息自生。",
    "lore.immortalpath.chapter_1": "三道巨影",
    "lore.immortalpath.chapter_1.text": "三座大宗雄踞此地：一曰雷，一曰织，一曰骨。\n积声望，习丹炉，坐五行。\n其后便是五气朝元。",
    "lore.immortalpath.chapter_2": "破三庭",
    "lore.immortalpath.chapter_2.text": "宗主们已能看穿你的意，你亦能看穿他们。\n击败其一，再以兵器与丹炉自证。\n绝顶之门方开。",
    "lore.immortalpath.chapter_3": "封门守者",
    "lore.immortalpath.chapter_3.text": "云上之门已感知到你。\n阶下候着一尊火之巨人。\n问他，此门为何而闭。",
    "lore.immortalpath.chapter_4": "九天之试",
    "lore.immortalpath.chapter_4.text": "天门不因恳求而开。\n立于露天之下，撑过它。\n第三波中所遇之物，生着你的脸。",
    "lore.immortalpath.chapter_5": "云上第一步",
    "lore.immortalpath.chapter_5.text": "凡尘自身后落尽。\n逃到此处的人，未曾留下迎接。\n他们所逃避之物，仍在下方。",
    "lore.immortalpath.covenant_broken": "封天之约·初石",
    "lore.immortalpath.covenant_broken.text": "天裂之时，坠下者未必皆死。\n我等杀它不得，唯有离去。\n生于下界的你，请宽恕我们。",
    "lore.immortalpath.covenant_warden": "封天之约·次石",
    "lore.immortalpath.covenant_warden.text": "是他自请留下。愿天门得他之火。\n未经摧折而能自持者，方可登临。\n虚浮之基，天不能载。",
    "lore.immortalpath.loom": "织云之誓",
    "lore.immortalpath.loom.text": "大战之末，我见服丹者自内焚起，无一幸免。\n炼体，不借外物。\n雷庭笑此为迟钝，由他笑去。",
    "lore.immortalpath.thunder": "铜中九雷",
    "lore.immortalpath.thunder.text": "天门合时，九道雷被铜器截下，今余其五。\n只授天才，且须盯紧天才。\n升得太快者，终将越过我们。",
    "lore.immortalpath.ghost": "借灯",
    "lore.immortalpath.ghost.text": "道基未成，我的灯油已尽。\n天门要的寿数，我没有。\n于是我借了一条命，又借一条。",
    "lore.immortalpath.battlefield": "守阶",
    "lore.immortalpath.battlefield.text": "我们守阶三日，好让天岛升起。\n再无人下来接我们。\n莫要惊醒我们身下之物。",
    "lore.immortalpath.court_loom": "阁规",
    "lore.immortalpath.court_loom.text": "雷庭许你捷径，鬼谷另许一条。\n皆拒之门外。\n借来的拳头，也能被收回去。",
    "lore.immortalpath.court_thunder": "庭令",
    "lore.immortalpath.court_thunder.text": "不得传授外人。\n织云阁把门人耗在苦熬上。\n鬼谷来求一道雷，欲唤醒死者，我们一道未给。",
    "lore.immortalpath.court_ghost": "谷中账簿",
    "lore.immortalpath.court_ghost.text": "借自织云阁：寿四十载。\n借自雷庭：天才一名。\n欠天门者：若不叩门，便分文不欠。",
    "lore.immortalpath.remnant_loom": "虎之遗篇",
    "lore.immortalpath.remnant_loom.text": "先师以空手击天门六十年。\n门只裂过一次。\n下面有东西应了一声，他便停了手。",
    "lore.immortalpath.remnant_thunder": "雷之遗篇",
    "lore.immortalpath.remnant_thunder.text": "铜中之雷本非为我等而留。\n那是用来闩住地底深门的。\n我们已耗去四道。",
    "lore.immortalpath.remnant_ghost": "骨之遗篇",
    "lore.immortalpath.remnant_ghost.text": "死者听得见它在睡梦中翻身。\n我拘魂并非只为欺天。\n我想在它醒来前离开此地。",
    "lore.immortalpath.final_covenant": "封天之约·终章",
    "lore.immortalpath.final_covenant.text": "你既胜我，便听着。\n我们封天并非为拒你，而是拒那可能藏在你身内上去的东西。\n渡得过雷劫，便无物能附于你身。",
    "block.immortalpath.lore_stele": "古碑",
    "block.immortalpath.past_life_stele": "前世碑",
    "item.immortalpath.remnant_loom": "宗门遗篇：织云",
    "item.immortalpath.remnant_thunder": "宗门遗篇：雷霆",
    "item.immortalpath.remnant_ghost": "宗门遗篇：白骨",
    "item.immortalpath.final_covenant": "封天之约残篇",
    "item.immortalpath.fragment.hint": "使用以阅读。",
    "item.immortalpath.stillwater_pendant.lore": "冷如地下之水。它记得自己被遗下。",
    "msg.immortalpath.chapter": "第%s章：%s（见《纪事》）",
    "msg.immortalpath.chronicled": "已载入纪事：%s",
    "msg.immortalpath.arrival": "凡尘自身后落尽……",
    "screen.immortalpath.chronicle": "纪事",
    "screen.immortalpath.chronicle_title": "纪事",
    "screen.immortalpath.chapter": "第%s章：%s",
    "epitaph.immortalpath.title": "前世碑",
    "epitaph.immortalpath.sect": "此处陨落一位%s的%s弟子，亡于%s之手。",
    "epitaph.immortalpath.rogue": "此处陨落一位%s的无门散人，亡于%s之手。",
    "epitaph.immortalpath.the_world": "天地本身",
    "echo.immortalpath.loom": "怪了……你的架势，像一位我从未见过的故人。",
    "echo.immortalpath.thunder": "这张脸，我焚过一次。天夺之物从不归还。",
    "echo.immortalpath.ghost": "你的魂魄尝起来……有些熟悉。小修士，你可曾为我死过？",
    "echo.immortalpath.suruhtra": "不可能。我认得你这眼神。你究竟在这门前站过多少回？",
    "guide.immortalpath.page_50": "§l明寒界§r\n\n灵气藏于龙脉。天部据中、北，地部据南、东。\n\n一千八百格外是混沌界。五行术法在彼衰弱，刀剑与心道如常。",
    "guide.immortalpath.page_51": "§l天地宫§r\n\n巡察使查验飞升者。带炎巨人印记或虚空污秽者，须向巡察使缴费。\n\n亦可以正道功德自证，或逃离天部龙脉。指路灯指明方向。",
    "guide.immortalpath.page_52": "§l三部§r\n\n天部售阵盘符箓。地部只敬强者，须胜其战将。心部隐于风暴，观人心意。\n\n持兵刃潜行对地部长老，可锻入龙脉锭。",
    "guide.immortalpath.page_28": "§l纪事§r\n\n残垣与大宗之中立有古碑，去读一读。\n\n读过的内容记在人物面板里，身死亦不失。",
    "item.immortalpath.sparring_post": "练功桩",
    "entity.immortalpath.sparring_post": "练功桩",
    "death.attack.immortalpath.sparring": "%1$s在与%2$s对练时落败",
    "msg.immortalpath.post_only_sanctum": "练功桩只能立在洞府之中",
    "msg.immortalpath.post_cap": "洞府中已容不下更多练功桩",
    "msg.immortalpath.post_sparring": "练功桩开始出招。白芒可招架，红芒不可",
    "msg.immortalpath.post_still": "练功桩收势",
    "msg.immortalpath.court_raised": "已于%2$s建起%1$s山门",
    "msg.immortalpath.court_raised_about": "已在%2$s一带建起%1$s别院",
})
ZH.update({
    f"subtitles.{M}.boss.thunder.ambient": "远雷滚动",
    f"subtitles.{M}.boss.thunder.telegraph": "雷光汇聚",
    f"subtitles.{M}.boss.thunder.palm": "雷掌落下",
    f"subtitles.{M}.boss.thunder.pillar": "雷柱轰落",
    f"subtitles.{M}.boss.thunder.phase2": "古钟唤来雷暴",
    f"subtitles.{M}.boss.thunder.guard_clang": "铜钟护体作响",
    f"subtitles.{M}.boss.tiger.ambient": "飞瀑与风铃",
    f"subtitles.{M}.boss.tiger.combo_hit": "重拳落下",
    f"subtitles.{M}.boss.tiger.roar": "青虎长啸",
    f"subtitles.{M}.boss.tiger.stomp": "山石崩裂",
    f"subtitles.{M}.boss.tiger.phase2": "星辉清鸣",
    f"subtitles.{M}.boss.tiger.ultimate": "双钟裂空",
    f"subtitles.{M}.boss.ghost.ambient": "谷风与孤琵琶",
    f"subtitles.{M}.boss.ghost.pipa_drain": "琵琶噬生",
    f"subtitles.{M}.boss.ghost.summon": "白骨应弦而起",
    f"subtitles.{M}.boss.ghost.phase2_snap": "琵琶弦断",
    f"subtitles.{M}.boss.ghost.sword_dash": "炎刃掠过",
    f"subtitles.{M}.boss.ghost.ambush_pierce": "背后一刃",
    f"subtitles.{M}.boss.ghost.ultimate": "亡者齐唱，一刀劈落",
    f"subtitles.{M}.boss.suruhtra.cleave": "巨刃拖地横扫",
    f"subtitles.{M}.boss.suruhtra.slam": "大地喷涌",
    f"subtitles.{M}.boss.suruhtra.magma_wall": "黑曜石拔地而起",
    f"subtitles.{M}.boss.suruhtra.phase2": "山岳鸣角",
    f"subtitles.{M}.boss.suruhtra.ultimate": "熔岩爆裂",
    f"subtitles.{M}.combat.parry_success": "完美格挡",
    f"subtitles.{M}.combat.posture_break": "架势崩溃",
    f"subtitles.{M}.combat.void_step": "踏虚",
    f"subtitles.{M}.combat.intent_flash": "杀意",
    f"subtitles.{M}.boss.heart_demon.spawn": "身外响起自己的心跳",
    f"subtitles.{M}.tribulation.thunder_charge": "天雷汇聚",
    f"subtitles.{M}.tribulation.final_bolt": "最后一道天雷落下",
    f"subtitles.{M}.progression.breakthrough": "突破",
})


ZH.update({
    "guide.immortalpath.page_29": "§l灵路与药阵§r\n\n灵墨传气，每格减一，最高十五。阵旗可跨十八格。\n\n顺箭头布阵。右击中继器调延时，潜行右击切换红石输入或输出。",
    "guide.immortalpath.page_30": "§l灵草蓄气§r\n\n在通气阵旗旁的灵土种药。薄荷配原木，月莲配水。成熟后供四至八点灵气。\n\n右击采摘，轮种养土。",
    "guide.immortalpath.page_31": "§l炼丹流水线§r\n\n通气瞬间，采药阵核会收割并补种三格内的灵草。旁置丹炉。\n\n上方投料，侧面添燃料，下方取丹。",
    "guide.immortalpath.page_32": "§l机关§r\n\n潜行右击触发印选择目标。装入符箓，每次通气发射一张。\n\n右击比较器测气血、存气或成丹。目标置于后方。",
    "block.immortalpath.qi_ink_wire": "灵墨线",
    "block.immortalpath.trigger_seal": "触发印",
    "block.immortalpath.array_relay": "阵法中继器",
    "block.immortalpath.elemental_comparator": "五行比较器",
    "block.immortalpath.qi_inverter": "灵气反相器",
    "block.immortalpath.gleaning_node": "采药阵核",
    "block.immortalpath.talisman_projector": "符箓发射器",
    "block.immortalpath.spirit_soil": "灵土",
})
ZH.update({f"msg.{M}.qi_{key}": text for key, text in {
    "hostile": "触发印 · 仅敌对生物", "player": "触发印 · 仅玩家",
    "elite": "触发印 · 仅首领或精英", "mature": "触发印 · 相邻灵草成熟",
    "delay": "中继器 · 延时 %s 游戏刻", "qi": "灵路 · 仅灵气", "read": "灵路 · 后方红石输入",
    "emit": "灵路 · 前方红石输出", "auto": "测量 · 成熟度、炉温、存气或灵压",
    "stored": "测量 · 存气或灵草供气", "health": "测量 · 后方目标气血",
    "finish": "测量 · 仅成丹脉冲", "energy": "测量 · 后方玩家灵气",
    "court": "休战时不得在宗门内布置机关", "full": "请先卸下符箓或选择可主动施放的符箓",
    "loaded": "符箓已装入",
}.items()})


def build(A, put, lang):
    import gen_bright_cold
    import gen_passage
    import gen_wuxia
    zh = dict(ZH)
    zh.update(gen_wuxia.words(1))
    zh.update(gen_passage.words(1))
    zh.update(gen_bright_cold.words(1))
    import gen_bright_tribes
    zh.update(gen_bright_tribes.words(1))
    import gen_nirvana
    zh.update(gen_nirvana.words(1))
    import gen_condense
    zh.update(gen_condense.words(1))
    import gen_rift
    zh.update(gen_rift.words(1))
    import gen_beast_star
    zh.update(gen_beast_star.words(1))
    import gen_ashen_spire
    zh.update(gen_ashen_spire.words(1))
    import gen_final_shores
    zh.update(gen_final_shores.words(1))
    zh["item.immortalpath.clear_heart_disk"] = "清心阵盘"
    zh.update({f"subtitles.{M}.{key}": text for key, text in {
        "void.spatial_storm": "空间风暴掠过甲板", "void.creature_shriek": "无喉之物在尖啸",
        "void.tribulation_burst": "无色天劫炸裂", "void.abyss_warning": "深渊之下有物翻动",
        "void.surtr_rip": "天穹被撕开", "void.surtr_roar": "苏尔特怒吼", "void.surtr_slam": "焚天巨掌落下",
        "void.barrier_shatter": "界壁破碎", "void.instant_crush": "虚空合拢", "ship.wood_groan": "灵木呻吟",
        "ship.ward_crack": "护罩开裂", "ship.ward_shatter": "护罩破碎"}.items()})
    zh["guide.immortalpath.page_17"] = "§l登仙门§r\n\n巅峰之身，感悟与战悟皆满，触碰此门，便可引动天劫。\n\n熬过天劫，即入炼气。\n\n苏鲁特拉的石碑可免去所缺的感悟或战悟。"
    zh["guide.immortalpath.page_18"] = "§l门后§r\n\n门后便是虚空。无舟而入者，顷刻被碾碎。\n\n先造渡界舟。见三十四至三十六页。"
    zh["guide.immortalpath.page_34"] = "§l渡界舟§r\n\n船台需：\n铁竹船材16、符箓丝帆4\n镇纹铜甲板8、阵旗4\n灵墨线16、灵石16\n虚心罗盘核1\n\n四角斜向两格各立原木，空手右击。"
    zh["guide.immortalpath.page_35"] = "§l舟材§r\n\n铁竹笋种于灵土，四格内置竹渡槽，聚灵阵可催熟。\n\n五气境在三种元素旁冥想，得五行余烬。与灵灰合成熔剂，再于丹炉炼甲板。"
    zh["guide.immortalpath.page_37"] = "§l唤醒灵根§r\n\n初入炼气，灵根沉睡。\n\n在五行之物旁潜行静坐：\n金：矿石、铁砧\n木：林木\n水：水、雨\n火：岩浆、营火\n土：深岩\n\n先聚满者即为灵根，此生不改。"
    zh["guide.immortalpath.page_36"] = "§l虚心与渡界§r\n\n虚心在登仙门大道旁地下密库。须胜一位大派之主，读过宗门残卷，并斩苏鲁特拉。\n\n门前展舟，登船入门。护住护罩，莫往下看。"
    zh["guide.immortalpath.page_33"] = "§l茶道与庭院§r\n\n土炉添水、苦茶和至多两味辅料。放炭后空手右击，七秒出汤。潜行右击可注灵。\n\n梅下摆茶几，点击桌沿入座。人物面板可查茶谱。"
    for art, name in ARTS.items():
        for key, text in ((f"skill.{M}.{art}", name), (f"key.{M}.{art}", name),
                          (f"item.{M}.manual_{art}", f"秘籍：{name}")):
            if key in lang:
                zh.setdefault(key, text)
    missing, stale = sorted(set(lang) - set(zh)), sorted(set(zh) - set(lang))
    assert not missing and not stale, f"gen_zh.py: no Chinese for {missing}; no English for {stale}"
    for key, english in lang.items():
        assert arguments(english) == arguments(zh[key]), f"gen_zh.py: {key} takes different %s arguments"
        if key.startswith("guide."):
            assert lines(zh[key]) <= PAGE_LINES, f"gen_zh.py: {key} is {lines(zh[key])} lines"
    put(A / "lang/zh_cn.json", {key: zh[key] for key in lang})
