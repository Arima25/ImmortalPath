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

import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import static com.immortalpath.PaleLotusEntities.*;
import static com.immortalpath.PaleLotusEntities.Kind.*;

final class StarGraveEntities {
    static final net.neoforged.neoforge.registries.DeferredHolder<EntityType<?>,EntityType<Devourer>> DEVOURER=
            SectContent.ENTITIES.register("rift_devourer",()->EntityType.Builder.<Devourer>of(Devourer::new,MobCategory.MONSTER)
                    .sized(5,4).clientTrackingRange(12).build("rift_devourer"));
    static void register(IEventBus bus){
        bus.addListener((EntityAttributeCreationEvent e)->e.put(DEVOURER.get(),Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH,840).add(Attributes.ATTACK_DAMAGE,56).add(Attributes.FOLLOW_RANGE,64).build()));
    }
    static final class Devourer extends VoidCreatures.Lifeform {
        Devourer(EntityType<? extends Monster> type,Level level){super(type,level);}
        @Override void think(LivingEntity prey,AscensionPassage.Voyage voyage){
            face(prey.position());
            if(stance()==GATHER){
                glide(position(),.4);
                if(--time<=0) stance(STRIKE,16);
            } else if(stance()==STRIKE){
                glide(aim(),1.5);
                if(distanceTo(prey)<5){ bite(prey,false); stance(SPENT,50); }
                else if(--time<=0) stance(SPENT,50);
            } else if(time>0) time--;
            else if(distanceTo(prey)<16){ aim(prey.position()); stance(GATHER,32); }
            else glide(prey.position(),.44);
        }
    }
    static boolean guard(ServerLevel l,BlockPos a,boolean royal){
        var m=spawn(l,a.offset(0,0,-3),royal?SOVEREIGN:PUPPET);
        if(m==null) return false;
        if(royal) spawn(l,a.offset(4,0,-4),PUPPET);
        return true;
    }
    static void populate(ServerPlayer p){
        var l=p.serverLevel();
        if(l.getDifficulty()==Difficulty.PEACEFUL || p.getY()<48 || l.getGameTime()%160!=0 ||
                l.getEntitiesOfClass(Monster.class,p.getBoundingBox().inflate(54)).size()>=2) return;
        var at=p.blockPosition().offset(13,2,6);
        if(!l.isEmptyBlock(at)) return;
        var zone=StarGraveDimension.zone(p.getBlockX(),p.getBlockZ());
        if(zone==StarGraveDimension.Zone.VOID_RIM){
            var m=DEVOURER.get().create(l);
            if(m!=null){ m.moveTo(at,0,0);l.addFreshEntity(m); }
        } else spawn(l,at,zone==StarGraveDimension.Zone.CRYSTAL_FIELD?WRAITH:REMNANT);
    }
    static void attack(Spirit b,Player p,Vec3 aim){
        var l=(ServerLevel)b.level();
        if(b.kind==WRAITH){
            for(var t:l.players()) if(!t.isCreative() && !t.isSpectator() && t.distanceToSqr(aim)<49){
                arc(l,b.getEyePosition(),t.getEyePosition());
                BodyRefinement.strain(t,t.isBlocking()?90:28);
                t.hurt(b.damageSources().lightningBolt(),b.kind.power);
            }
        } else if(b.kind==SOVEREIGN){
            var d=aim.subtract(b.position()).normalize();
            arc(l,b.position(),b.position().add(d.scale(32)));
            for(var t:l.players()){
                var delta=t.position().subtract(b.position());
                if(delta.length()<32 && delta.cross(d).length()<3 && delta.dot(d)>0)
                    Guard.unblockable(()->t.hurt(b.damageSources().mobAttack(b),b.kind.power));
            }
        } else if(p.distanceToSqr(aim)<14 && b.distanceTo(p)<8){
            if(p.hurt(b.damageSources().mobAttack(b),b.kind.power)){
                BodyRefinement.strain(p,45);
                if(b.kind==REMNANT){p.invulnerableTime=0;p.hurt(b.damageSources().magic(),8);}
            } else if(Guard.parriedWithin(p,5)){ b.chain=2; b.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,65,2)); }
        }
    }
    static void arc(ServerLevel l,Vec3 a,Vec3 b){
        for(int i=0;i<40;i++){
            var q=a.lerp(b,i/40.);
            l.sendParticles(ParticleTypes.ELECTRIC_SPARK,q.x,q.y,q.z,2,.12,.12,.12,.01);
        }
    }
}
