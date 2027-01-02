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
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.network.syncher.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.*;
import static com.immortalpath.PaleLotusEntities.Kind.*;
import static com.immortalpath.DeepSeaSystem.*;

final class PaleLotusEntities {
    enum Kind {
        WISP("mirror_lotus_wisp",34,0,.7f,.8f), ECHO("heart_demon_echo",145,16,.8f,2),
        SENTINEL("xiezhi_sentinel",340,30,2,2.5f), LEVIATHAN("deep_sea_leviathan",680,39,6,4),
        LIN("hae_lin",600,0,.8f,2), REMNANT("void_remnant",270,28,.9f,2),
        WRAITH("tribulation_wraith",245,30,1.3f,2), PUPPET("sect_puppet",610,47,2,4),
        SOVEREIGN("tomb_sovereign",1000,68,1.6f,3.4f);
        final int hp,power;
        final DeferredHolder<EntityType<?>,EntityType<Spirit>> type;
        Kind(String id,int hp,int power,float w,float h){
            this.hp=hp; this.power=power;
            type=SectContent.ENTITIES.register(id,()->EntityType.Builder.<Spirit>of((t,l)->new Spirit(t,l,this),
                    power==0?MobCategory.CREATURE:MobCategory.MONSTER).sized(w,h).clientTrackingRange(12).build(id));
        }
    }
    static void register(IEventBus bus){
        var roster=Kind.values();
        StarGraveEntities.register(bus);
        bus.addListener((EntityAttributeCreationEvent e)->{
            for(var k:roster) e.put(k.type.get(),Monster.createMonsterAttributes()
                    .add(Attributes.MAX_HEALTH,k.hp).add(Attributes.ATTACK_DAMAGE,k.power)
                    .add(Attributes.FOLLOW_RANGE,40).add(Attributes.KNOCKBACK_RESISTANCE,k.hp>500?.9:.25).build());
        });
    }
    static Spirit spawn(ServerLevel l,BlockPos a,Kind k){
        if(!l.isLoaded(a) || l.getDifficulty()==Difficulty.PEACEFUL && k.power>0) return null;
        var m=k.type.get().create(l);
        if(m==null) return null;
        m.moveTo(a,.0f,.0f);
        if(k==LIN || k==PUPPET || k==SOVEREIGN) m.setPersistenceRequired();
        return l.addFreshEntity(m)?m:null;
    }
    static void warden(ServerPlayer p){
        var m=spawn(p.serverLevel(),p.blockPosition().offset(5,2,0),SENTINEL);
        if(m!=null) m.setTarget(p);
    }
    static void populate(ServerPlayer p,boolean deep){
        var l=p.serverLevel();
        var home=new BlockPos(0,101,-4);
        if(p.blockPosition().closerThan(home,44) && l.getEntitiesOfClass(Spirit.class,new AABB(home).inflate(12),m->m.kind==LIN).isEmpty())
            spawn(l,home,LIN);
        if(p.isCreative() || p.tickCount%160!=0 || l.getEntitiesOfClass(Spirit.class,p.getBoundingBox().inflate(48)).size()>=3) return;
        if(debt(p)>0){ warden(p);return; }
        if(deep){
            var a=p.blockPosition().offset(12,1,4);
            if(SeaDomainGenerator.deep(a) && l.isWaterAt(a)) spawn(l,a,LEVIATHAN);
        } else if(!AncientForceSystem.sees(p)){
            var k=SeaDomainGenerator.land(p.getBlockX(),p.getBlockZ())?SENTINEL:p.getRandom().nextInt(6)==0?ECHO:WISP;
            var m=spawn(l,p.blockPosition().offset(7,1,4),k);
            if(m!=null && k==ECHO){
                m.setItemSlot(EquipmentSlot.MAINHAND,p.getMainHandItem().copyWithCount(1));
                m.setDropChance(EquipmentSlot.MAINHAND,0);
            }
        }
    }
    static final class Spirit extends Monster {
        final Kind kind;
        static final EntityDataAccessor<Integer> INTENT=SynchedEntityData.defineId(Spirit.class,EntityDataSerializers.INT);
        int recovery=30,chain;
        Vec3 aim=Vec3.ZERO;
        Spirit(EntityType<? extends Monster> type,Level l,Kind k){
            super(type,l);kind=k;setNoGravity(true);
            noPhysics=k==LEVIATHAN || k==WISP || k==WRAITH;
            xpReward=k.power;
        }
        @Override protected void defineSynchedData(SynchedEntityData.Builder b){super.defineSynchedData(b);b.define(INTENT,0);}
        @Override protected boolean shouldDespawnInPeaceful(){return kind.power>0;}
        @Override protected int decreaseAirSupply(int air){return getMaxAirSupply();}
        @Override public boolean hurt(DamageSource s,float n){return kind!=LIN && super.hurt(s,n);}
        @Override public void die(DamageSource s){
            if(!dead){
                if(!level().isClientSide){
                    if(kind==LEVIATHAN) spawnAtLocation(new ItemStack(PaleLotusBlocks.STONE.get(),12));
                    if(kind==PUPPET || kind==SOVEREIGN){
                        spawnAtLocation(StarGraveBlocks.RELIC.get());
                        spawnAtLocation(StarGraveBlocks.SLIP.get());
                        spawnAtLocation(new ItemStack(StarGraveBlocks.CATALYST.get(),kind==SOVEREIGN?3:1));
                    }
                }
            }
            super.die(s);
        }
        @Override protected InteractionResult mobInteract(Player p,InteractionHand hand){
            if(kind!=LIN && kind!=SENTINEL) return super.mobInteract(p,hand);
            if(p instanceof ServerPlayer sp){
                var stack=p.getItemInHand(hand);
                if(stack.is(PaleLotusBlocks.STONE.get()) && debt(p)>0){
                    int count=Math.min(debt(p),stack.getCount());
                    data(p).putInt("VeinDebt",debt(p)-count);stack.consume(count,p);
                    tell(p,"debt",debt(p));setTarget(null);
                } else if(kind==LIN && stack.is(PaleLotusBlocks.STONE.get()) && stack.getCount()>=10){
                    stack.consume(10,p); AncientForceSystem.grant(sp);tell(p,"history");
                } else tell(p,kind==LIN?"lin":"law");
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        @Override protected void customServerAiStep(){
            if(kind==LIN){ setDeltaMovement(Vec3.ZERO);return; }
            var l=(ServerLevel)level();
            Player p=getTarget() instanceof Player t && t.isAlive() && t.level()==l && !t.isCreative() && !t.isSpectator()?t:l.getNearestPlayer(this,40);
            if(kind==SENTINEL && (p==null || debt(p)==0)){
                p=null;
                for(var visitor:l.players()) if(!visitor.isSpectator() && !visitor.isCreative() && debt(visitor)>0 && visitor.distanceToSqr(this)<1600){p=visitor;break;}
                if(p==null){
                    double angle=tickCount*.018+getId();
                    setDeltaMovement(.07*Math.sin(angle),0,.07*Math.cos(angle));
                    return;
                }
            }
            if(p==null || p.isCreative() || p.isSpectator() || kind==SENTINEL && debt(p)==0 ||
                    kind==LEVIATHAN && !SeaDomainGenerator.deep(p.blockPosition())){
                setDeltaMovement(Vec3.ZERO);entityData.set(INTENT,0);return;
            }
            face(p);
            if(kind==WISP){
                var orbit=p.position().add(Math.sin(tickCount*.03)*6,1.5,Math.cos(tickCount*.03)*6);
                setDeltaMovement(orbit.subtract(position()).scale(.07));
                if(tickCount%60==0) l.sendParticles(ParticleTypes.CRIT,getX(),getY(),getZ(),12,.3,.4,.3,0);
                return;
            }
            int n=entityData.get(INTENT);
            if(n>0){
                setDeltaMovement(Vec3.ZERO);
                entityData.set(INTENT,n-1);
                if(n==1) {
                    if(kind==REMNANT && l.isEmptyBlock(BlockPos.containing(aim))) teleportTo(aim.x,aim.y,aim.z);
                    if(kind.ordinal()>=REMNANT.ordinal()) StarGraveEntities.attack(this,p,aim);
                    else if(kind==ECHO && getMainHandItem().getItem() instanceof ProjectileWeaponItem){
                        StarGraveEntities.arc(l,getEyePosition(),aim.add(0,1,0));
                        if(p.distanceToSqr(aim)<4 && hasLineOfSight(p)) p.hurt(damageSources().mobAttack(this),kind.power);
                    }
                    else if(p.distanceToSqr(aim)<(kind==LEVIATHAN?24:8) && hasLineOfSight(p))
                        p.hurt(damageSources().mobAttack(this),kind.power+(getMainHandItem().isEmpty()?0:6));
                    recovery=kind==PUPPET && ++chain%3!=0?5:42;
                }
                return;
            }
            if(recovery>0) recovery--;
            boolean bow=kind==ECHO && getMainHandItem().getItem() instanceof ProjectileWeaponItem;
            double reach=bow?16:switch(kind){case WRAITH,SOVEREIGN->22;case REMNANT->11;case LEVIATHAN->7;case PUPPET->6; default->3.8;};
            if(distanceTo(p)>reach){
                setDeltaMovement(p.position().subtract(position()).normalize().scale(kind==LEVIATHAN?.46:.27));
            } else if(recovery==0 && hasLineOfSight(p)){
                aim=p.position();
                entityData.set(INTENT,kind==SOVEREIGN?44:kind==PUPPET?chain%3==0?31:13:kind==ECHO && getMainHandItem().isEmpty()?11:19);
            }
        }
        void face(Player p){
            setYRot((float)Math.toDegrees(Math.atan2(getZ()-p.getZ(),getX()-p.getX()))+90);
            yBodyRot=yHeadRot=getYRot();
        }
    }
}
