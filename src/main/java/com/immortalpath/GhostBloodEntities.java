package com.immortalpath;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

import static com.immortalpath.GhostBloodEntities.Kind.*;

final class GhostBloodEntities {
    enum Kind {
        MAW_BEAST("hungry_maw_beast",1.1f,1,18,4,.34,8),
        TENTACLE("chasm_tentacle",.9f,3,32,5,0,12),
        ASCETIC("bizarre_ascetic",.6f,1.95f,24,5,.38,8),
        STALKER("skin_stalker",.65f,1.7f,20,6,.36,6),
        CENTIPEDE("marrow_centipede",.62f,.36f,7,2,.39,5),
        WARDEN("ocular_warden",.85f,2.85f,52,6,.23,16),
        MONK("disguised_cultist",.6f,1.9f,22,4,.34,9),
        PILGRIM("cruel_villager",.6f,1.8f,18,4,.31,10),
        MADMAN("insane_wanderer",.6f,1.8f,20,4,.33,8);

        final int hp, damage, tell;
        final double speed;
        final boolean person;
        final DeferredHolder<EntityType<?>,EntityType<Horror>> type;
        Kind(String id,float width,float height,int hp,int damage,double speed,int tell) {
            this.hp=hp;
            this.damage=damage;
            this.speed=speed;
            this.tell=tell;
            person=ordinal()>=6;
            type=SectContent.ENTITIES.register(id,() -> EntityType.Builder.<Horror>of(
                    (t,l) -> new Horror(t,l,this),MobCategory.MONSTER).sized(width,height)
                    .clientTrackingRange(8).updateInterval(2).build(id));
        }
    }

    static void register(IEventBus bus) {
        Kind[] roster=Kind.values();
        bus.addListener((EntityAttributeCreationEvent e) -> {
            for (Kind k:roster) e.put(k.type.get(),Monster.createMonsterAttributes()
                    .add(Attributes.MAX_HEALTH,k.hp).add(Attributes.ATTACK_DAMAGE,k.damage)
                    .add(Attributes.MOVEMENT_SPEED,k.speed).add(Attributes.FOLLOW_RANGE,28).build());
        });
        bus.addListener((RegisterSpawnPlacementsEvent e) -> {
            for (Kind k:roster) e.register(k.type.get(), SpawnPlacementTypes.ON_GROUND,
                    Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    (t,l,reason,at,r) -> Monster.checkAnyLightMonsterSpawnRules(t,l,reason,at,r)
                            && (reason!=MobSpawnType.NATURAL || (at.distSqr(new BlockPos(0,81,0))>400
                            && r.nextInt(5)==0)), RegisterSpawnPlacementsEvent.Operation.REPLACE);
        });
    }

    static int pack(ServerPlayer p,BlockPos center,Kind k,int count) {
        ServerLevel l=p.serverLevel();
        if (l.dimension()!=GhostBloodDimension.LEVEL || l.getDifficulty()==Difficulty.PEACEFUL
                || !l.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)) return 0;
        int room=14-l.getEntitiesOfClass(Horror.class,p.getBoundingBox().inflate(36)).size();
        int made=0;
        for (int i=0; i<12 && made<Math.min(room,count); i++) {
            double a=l.random.nextDouble()*Math.PI*2, range=k==MAW_BEAST ? 5+l.random.nextInt(4) : 1+l.random.nextInt(3);
            BlockPos at=center.offset((int)Math.round(Math.cos(a)*range),2,(int)Math.round(Math.sin(a)*range));
            if (!l.hasChunkAt(at)) continue;
            int floor=center.getY()-6;
            while (at.getY()>floor && l.getBlockState(at.below()).getCollisionShape(l,at.below()).isEmpty()) at=at.below();
            if (at.getY()<=floor) continue;
            if (spawn(l,at,k,p)!=null) made++;
        }
        return made;
    }

    private static Horror spawn(ServerLevel l,BlockPos at,Kind k,ServerPlayer target) {
        Horror h=k.type.get().create(l);
        if (h==null || !l.hasChunkAt(at)) return null;
        h.moveTo(at.getX()+.5,at.getY(),at.getZ()+.5,l.random.nextFloat()*360,0);
        if (!l.noCollision(h) || !l.isUnobstructed(h) || !l.addFreshEntity(h)) return null;
        if (target!=null) h.setTarget(target);
        return h;
    }

    /** Wake the nearest empty hall. All candidate sites are local and capped. */
    static void encounter(ServerPlayer p) {
        ServerLevel l=p.serverLevel();
        if (l.getDifficulty()==Difficulty.PEACEFUL || !l.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)
                || MadnessSystem.warded(p) || p.hasEffect(MortalWares.CONCEALED)) return;
        int x=p.getBlockX(), z=p.getBlockZ(), cx=Math.floorDiv(x+56,112)*112, cz=Math.floorDiv(z+56,112)*112;
        var nearby=l.getEntitiesOfClass(Horror.class,p.getBoundingBox().inflate(32));
        if (nearby.size()>=12) return;
        if (Math.abs(x-cx)<8 && Math.abs(z-cz+23)<12 && Math.abs(p.getY()-80)<7
                && nearby.stream().noneMatch(h -> h.kind==TENTACLE)) {
            BlockPos at=new BlockPos(cx+3,78,cz-23);
            if (l.getBlockState(at).is(GhostBloodBlocks.BARK.get())) spawn(l,at.above(),TENTACLE,p);
        }
        if (l.getBlockState(p.blockPosition()).is(GhostBloodBlocks.BLOOD.get())
                && nearby.stream().noneMatch(h -> h.kind==TENTACLE))
            spawn(l,p.blockPosition().east(3),TENTACLE,p);

        if (Math.abs(x-cx)>19 || Math.abs(z-cz+45)>19 || Math.abs(p.getY()-81)>10) return;
        BlockPos hall=new BlockPos(cx,81,cz-45);
        if (!l.getBlockState(hall.below()).is(GhostBloodBlocks.SHALE.get())
                || nearby.stream().anyMatch(h -> h.kind.person || h.kind==STALKER)) return;
        spawn(l,hall.offset(3,0,2),MONK,null);
        spawn(l,hall.offset(-2,0,-2),l.random.nextBoolean()?PILGRIM:MADMAN,null);
        spawn(l,hall.offset(4,0,4),STALKER,null);
    }

    static final class Horror extends Monster {
        private static final EntityDataAccessor<Byte> FLAGS=SynchedEntityData.defineId(Horror.class,EntityDataSerializers.BYTE);
        final Kind kind;
        int wait, wind, speech;
        boolean offered, enraged;
        Horror(EntityType<? extends Horror> t,Level l,Kind kind) {
            super(t,l);
            this.kind=kind;
            xpReward=kind==WARDEN ? 28 : 6;
            if (kind==TENTACLE) setNoGravity(true);
            if (kind!=MONK || random.nextInt(4)!=0) flag(1,true);
        }
        @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
            super.defineSynchedData(b);
            b.define(FLAGS,(byte)0);
        }
        @Override protected void registerGoals() {
            goalSelector.addGoal(0,new FloatGoal(this));
            targetSelector.addGoal(1,new HurtByTargetGoal(this));
        }
        void flag(int mask,boolean on) {
            byte f=entityData.get(FLAGS);
            entityData.set(FLAGS,(byte)(on ? f|mask : f&~mask));
        }
        boolean predator() { return (entityData.get(FLAGS)&1)!=0; }
        boolean revealed() { return (entityData.get(FLAGS)&2)!=0; }
        boolean winding() { return (entityData.get(FLAGS)&4)!=0; }
        @Override public void addAdditionalSaveData(CompoundTag n) {
            super.addAdditionalSaveData(n);
            n.putByte("RiftFlags",(byte)(entityData.get(FLAGS)&3));
            n.putBoolean("Offered",offered);
            n.putBoolean("Enraged",enraged);
        }
        @Override public void readAdditionalSaveData(CompoundTag n) {
            super.readAdditionalSaveData(n);
            if (n.contains("RiftFlags")) entityData.set(FLAGS,n.getByte("RiftFlags"));
            offered=n.getBoolean("Offered");
            enraged=n.getBoolean("Enraged");
        }
        @Override protected InteractionResult mobInteract(Player p, InteractionHand hand) {
            if (!kind.person || revealed()) return InteractionResult.PASS;
            if (p instanceof ServerPlayer sp) GhostBloodNPCs.offer(this,sp,hand);
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        boolean behind(Player p) {
            return p.getLookAngle().dot(position().subtract(p.position()).normalize())<-.3;
        }
        private void gnaw() {
            if (tickCount%60!=0 || !net.neoforged.neoforge.event.EventHooks.canEntityGrief(level(),this)) return;
            for (BlockPos pos:BlockPos.betweenClosed(blockPosition().offset(-1,0,-1),blockPosition().offset(1,1,1))) {
                if (!level().getBlockState(pos).is(GhostBloodBlocks.LOG.get())) continue;
                if (level().getBlockState(pos).canEntityDestroy(level(),pos,this)
                        && net.neoforged.neoforge.event.EventHooks.onEntityDestroyBlock(this,pos,level().getBlockState(pos))) {
                    level().setBlockAndUpdate(pos,GhostBloodBlocks.BARK.get().defaultBlockState());
                    playSound(SoundEvents.GENERIC_EAT,1,.6f);
                }
                break;
            }
        }

        @Override protected void customServerAiStep() {
            super.customServerAiStep();
            if (wait>0) wait--;
            if (speech>0) speech--;
            if (!(getTarget() instanceof ServerPlayer p) || !p.isAlive() || p.isCreative() || p.isSpectator()
                    || p.hasEffect(MortalWares.CONCEALED) || MadnessSystem.warded(p) || distanceToSqr(p)>1024) {
                getNavigation().stop();
                setTarget(null);
                wind=0;
                flag(4,false);
                if (tickCount%10!=0) return;
                if (kind==MAW_BEAST) gnaw();
                if (!(level().getNearestPlayer(this,kind.person ? 8 : 23) instanceof ServerPlayer q)
                        || q.isCreative() || q.isSpectator() || q.hasEffect(MortalWares.CONCEALED)
                        || MadnessSystem.warded(q) || !hasLineOfSight(q)) return;
                if (kind.person && !revealed() && !GhostBloodNPCs.turn(this,q)) return;
                if (kind==STALKER && !revealed() && (distanceToSqr(q)>25 || !behind(q))) return;
                setTarget(q);
                return;
            }
            flag(2,true);
            getLookControl().setLookAt(p,40,40);
            double range=kind==WARDEN ? 11 : kind==TENTACLE ? 7 : kind==MAW_BEAST ? 4 : 2.5;
            if (wind>0) {
                if (--wind==0) {
                    flag(4,false);
                    if (distanceTo(p)<=range+.5 && hasLineOfSight(p)) strike(p);
                    wait=kind==WARDEN ? 160 : kind==ASCETIC ? 9 : kind==TENTACLE ? 48 : 22;
                }
            } else if (distanceTo(p)<=range && hasLineOfSight(p) && wait==0) {
                getNavigation().stop();
                wind=kind.tell;
                flag(4,true);
                Intent.warn(this,p,kind!=WARDEN,wind);
                playSound(kind==WARDEN ? SoundEvents.BELL_RESONATE : SoundEvents.FOX_AGGRO, .65f,.55f);
                if (kind==MAW_BEAST || kind==STALKER) {
                    Vec3 v=p.position().subtract(position()).normalize().scale(.45);
                    push(v.x,.25,v.z);
                }
                if (kind==ASCETIC && !enraged && getHealth()<getMaxHealth()*.7f && getHealth()>4) {
                    enraged=true;
                    setHealth(getHealth()-3);
                    addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST,200,1));
                    playSound(SoundEvents.GHAST_SCREAM,.7f,1.4f);
                }
            } else if (kind!=TENTACLE && tickCount%8==0) getNavigation().moveTo(p,1.1);
        }

        private void strike(ServerPlayer p) {
            swing(InteractionHand.MAIN_HAND);
            if (kind==WARDEN) {
                GhostBloodTraps.bell(p,blockPosition());
                MadnessSystem.strain(p,10);
                Guard.stagger(p,45);
                return;
            }
            if (!doHurtTarget(p)) return;
            if (kind==TENTACLE) {
                Vec3 v=position().subtract(p.position()).normalize().scale(1.45);
                p.push(v.x,.31,v.z);
                p.hurtMarked=true;
            } else if (kind==CENTIPEDE) {
                p.causeFoodExhaustion(2);
                var c=Cultivation.of(p);
                c.energy=Math.max(0,c.energy-14);
            } else if ((kind==STALKER || kind==PILGRIM) && behind(p)) {
                Guard.stagger(p,55);
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,35,2));
            }
        }
    }
}
