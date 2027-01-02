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

import net.minecraft.sounds.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import static com.immortalpath.DeepSeaSystem.tell;
import static com.immortalpath.StarGraveBlocks.*;

final class StarGraveQualification {
    static boolean ready(Player p){return Cultivation.of(p).realm().ordinal()>=RealmTier.ASCENDANT.ordinal();}
    static void arrive(ServerPlayer p){ if(!ready(p)) tell(p,"warning"); }
    static boolean sheltered(Level l,BlockPos feet){
        for(var a:BlockPos.betweenClosed(feet.offset(-8,-8,-8),feet.offset(8,8,8)))
            if(a.distSqr(feet)<=64 && l.isLoaded(a) && l.getBlockState(a).is(WARD.get())) return true;
        return false;
    }
    static boolean open(ServerPlayer p,BlockPos a){
        var l=p.serverLevel();
        if(!ready(p)) { tell(p,"lock"); return false; }
        var b=l.getBlockState(a);
        if(b.is(STELE.get())){
            l.setBlockAndUpdate(a,MARBLE.get().defaultBlockState());
            var c=Cultivation.of(p);
            c.insight+=2; Network.sync(p); tell(p,"insight",c.insight); return true;
        }
        if(!b.is(PEDESTAL.get())) return false;
        boolean royal=a.getX()==0 && a.getZ()==0;
        if(!StarGraveEntities.guard(l,a,royal)) return false;
        l.setBlockAndUpdate(a,MARBLE.get().defaultBlockState());
        if(l.getBlockState(a.above(5)).is(WARD.get())){
            l.setBlockAndUpdate(a.above(5),Blocks.AIR.defaultBlockState());
            l.scheduleTick(a,MARBLE.get(),300);
        }
        l.playSound(null,a,ImmortalSounds.RELIC.get(),SoundSource.BLOCKS,9,.55f);
        l.sendParticles(ParticleTypes.END_ROD,a.getX(),a.getY(),a.getZ(),150,1,6,1,.3);
        for(var q:l.players()) if(q.distanceToSqr(Vec3.atCenterOf(a))<256*256) tell(q,"pulse",a.getX(),a.getZ());
        return true;
    }
    static void shear(ServerPlayer p){
        if(ready(p)) return;
        var c=Cultivation.of(p);
        c.energy=Math.max(0,c.energy-Math.max(45,c.maxEnergy()*.18f));
        BodyRefinement.strain(p,38);
        if(c.energy==0) p.hurt(p.damageSources().magic(),7);
        Network.sync(p);
    }
    @SubscribeEvent
    public static void tick(PlayerTickEvent.Post e){
        if(!(e.getEntity() instanceof ServerPlayer p) || p.isSpectator() || p.level().dimension()!=StarGraveDimension.LEVEL) return;
        var l=p.serverLevel();
        if(p.getY()<42 && p.tickCount%10==0 && !p.isCreative()){
            p.hurt(p.damageSources().magic(),ready(p)?9:24);
            if(ready(p) && p.getDeltaMovement().y<0){ p.setDeltaMovement(p.getDeltaMovement().multiply(1,.15,1)); p.hurtMarked=true; }
        }
        if(l.getGameTime()%40!=0 || p.isCreative()) return;
        StarGraveEntities.populate(p);
        if(sheltered(l,p.blockPosition())) return;
        shear(p);
        l.playSound(null,p.blockPosition(),ImmortalSounds.SHEAR.get(),SoundSource.AMBIENT,.6f,.52f);
        l.sendParticles(ParticleTypes.END_ROD,p.getX(),p.getY()+1,p.getZ(),24,3,.35,3,.23);
        if(!ready(p) && l.getGameTime()%120==0){
            p.removeEffect(MobEffects.DAMAGE_RESISTANCE);
            p.removeEffect(MobEffects.ABSORPTION);
            p.hurt(p.damageSources().lightningBolt(),9);
            l.sendParticles(ParticleTypes.ELECTRIC_SPARK,p.getX(),p.getY(),p.getZ(),50,.6,3,.6,.1);
        }
    }
}
