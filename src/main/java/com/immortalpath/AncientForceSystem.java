package com.immortalpath;

import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;

import static com.immortalpath.DeepSeaSystem.*;
import static com.immortalpath.PaleLotusBlocks.*;

final class AncientForceSystem {
    static boolean sees(Player p){ return data(p).getLong("ForgottenSeat")>p.level().getGameTime(); }
    static void observe(ServerPlayer p){
        if(p.level().dimension()!=PaleLotusDimension.LEVEL) return;
        data(p).putLong("QiPlane",p.level().getGameTime()+400);
        tell(p,"plane");
    }
    static void attune(ServerPlayer p,BlockPos a){
        if(!p.level().getBlockState(a).is(FRACTURE.get())) return;
        var n=data(p);
        if(n.getLong("QiPlane")<=p.level().getGameTime()){ tell(p,"listen"); return; }
        p.serverLevel().setBlockAndUpdate(a,Blocks.AIR.defaultBlockState());
        grant(p);
        p.getInventory().placeItemBackInInventory(new ItemStack(SLIP.get()));
    }
    static void grant(ServerPlayer p){
        var n=data(p);
        n.putInt("AncientForce",n.getInt("AncientForce")+1);
        n.putLong("ForgottenSeat",p.level().getGameTime()+6000);
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE,6000,0));
        p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION,6000));
        Cultivation.of(p).social.clearUntil=p.level().getGameTime()+6000;
        tell(p,"seat",n.getInt("AncientForce"));
    }
    static boolean use(ServerPlayer p,String id){
        var c=Cultivation.of(p);
        switch(id){
            case "head_realm_slip" -> { tell(p,"history"); return false; }
            case "clear_heart_tea" -> {
                c.banner.demon=Math.max(0,c.banner.demon-25);
                c.social.clearUntil=p.level().getGameTime()+6000;
                p.removeEffect(MobEffects.CONFUSION);
                p.addEffect(new MobEffectInstance(MobEffects.REGENERATION,180));
            }
            case "space_cutting_talisman" -> {
                var dir=p.getLookAngle();
                for(var mob:p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.Monster.class,p.getBoundingBox().inflate(14)))
                    if(mob.position().subtract(p.position()).normalize().dot(dir)>.78) mob.hurt(p.damageSources().playerAttack(p),48);
                p.getCooldowns().addCooldown(StarGraveBlocks.CUT.get(),60);
            }
            default -> {
                if(!StarGraveQualification.ready(p)) {tell(p,"lock");return false;}
                c.insight+=id.equals("ascendant_catalyst")?8:3;
                tell(p,"insight",c.insight);
            }
        }
        Network.sync(p);
        return true;
    }
    static void visit(ServerPlayer p){
        var l=p.serverLevel();
        boolean plane=data(p).getLong("QiPlane")>l.getGameTime();
        if(sees(p)){
            for(var m:l.getEntitiesOfClass(PaleLotusEntities.Spirit.class,p.getBoundingBox().inflate(22)))
                if(m.kind==PaleLotusEntities.Kind.ECHO || m.kind==PaleLotusEntities.Kind.WISP) m.discard();
        }
        if(plane || Cultivation.of(p).meditation>0){
            for(BlockPos a:BlockPos.betweenClosed(p.blockPosition().offset(-6,-4,-6),p.blockPosition().offset(6,4,6))){
                var state=l.getBlockState(a);
                if(plane && state.is(FRACTURE.get()))
                    l.sendParticles(ParticleTypes.END_ROD,a.getX()+.5,a.getY()+1,a.getZ()+.5,10,.2,.7,.2,.01);
                if(state.is(LANTERN.get()) && Cultivation.of(p).meditation>0){
                    BodyRefinement.soak(p); return;
                }
            }
        }
    }
}
