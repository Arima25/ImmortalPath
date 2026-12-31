package com.immortalpath;

import com.immortalpath.GhostBloodEntities.Horror;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import static com.immortalpath.GhostBloodEntities.Kind.*;

final class GhostBloodNPCs {
    static boolean turn(Horror h, ServerPlayer p) {
        if (h.speech==0) {
            h.speech=200;
            Progression.tell(p, h.kind==MONK ? "rift_tea" : h.kind==PILGRIM ? "rift_trade" : "rift_hint");
            if (h.predator()) Intent.warn(h,p,false,8);
        }
        if (h.kind==PILGRIM && p.getHealth()<p.getMaxHealth()*.4f && h.behind(p)) {
            h.playSound(SoundEvents.WITCH_CELEBRATE,.6f,.8f);
            return true;
        }
        return h.kind==MADMAN && MadnessSystem.day(p.level()) && Cultivation.of(p).banner.demon>=60
                && h.getRandom().nextInt(12)==0;
    }

    static void offer(Horror h,ServerPlayer p,InteractionHand hand) {
        if (h.offered || h.revealed()) return;
        if (h.kind==MONK) {
            h.offered=true;
            if (h.predator()) {
                h.flag(2,true);
                h.setTarget(p);
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,55,7));
                MadnessSystem.strain(p,16);
                GhostBloodEntities.pack(p,h.blockPosition(),MAW_BEAST,2);
                Progression.tell(p,"rift_spiked");
            } else {
                p.getFoodData().eat(4,.6f);
                p.heal(5);
                Progression.tell(p,"rift_hint");
            }
        } else if (h.kind==PILGRIM) {
            var stone=p.getItemInHand(hand);
            if (!stone.is(SectReputation.SPIRIT_STONE.get()) || stone.getCount()<3) {
                Progression.tell(p,"rift_trade");
                return;
            }
            h.offered=true;
            stone.shrink(3);
            var gift=new ItemStack(HeartDemon.CLEAR_HEART_PILL.get());
            if (!p.addItem(gift)) p.drop(gift,false);
        } else Progression.tell(p,"rift_hint");
    }
}
