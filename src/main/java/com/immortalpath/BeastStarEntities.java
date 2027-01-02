package com.immortalpath;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.*;
import net.minecraft.tags.*;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import static com.immortalpath.BeastStarEntities.Kind.*;
import static com.immortalpath.BeastStarDimension.*;
import static com.immortalpath.BodyRefinement.Essence.*;
import static com.immortalpath.RealmTier.*;

final class BeastStarEntities {
    enum Kind {
        HAWK("gale_hawk",1.7f,1.6f,88,13,16,NASCENT_SOUL,CLAW),
        BOAR("iron_bark_boar",2.1f,1.9f,104,15,16,CORE_FORMATION,HIDE),
        CAT("root_stalker",1.6f,1.5f,88,16,13,SOUL_FORMATION,SINEW),
        MANTIS("star_mantis",1.7f,3.3f,116,12,12,SOUL_FORMATION,EDGE),
        DRAKE("mire_drake",2.3f,1.3f,145,17,16,NASCENT_SOUL,SCALE),
        BEETLE("spore_beetle",1.3f,1,64,9,14,CORE_FORMATION,VENOM),
        STAG("thunder_stag",2,3.4f,184,19,16,ASCENDANT,MARROW),
        TYRANT("crag_tyrant",3.6f,5.4f,560,32,16,NIRVANA_SHATTERER,CRAG),
        KING("star_ridge_sovereign",3.1f,4.8f,480,29,16,NIRVANA_SHATTERER,SOVEREIGN);
        final RealmTier tier;
        final BodyRefinement.Essence essence;
        final int hp,power,tell;
        final DeferredHolder<EntityType<?>,EntityType<Beast>> type;
        Kind(String id,float width,float height,int hp,int power,int tell,RealmTier tier,BodyRefinement.Essence essence) {
            this.hp=hp; this.power=power; this.tell=tell; this.tier=tier; this.essence=essence;
            type=SectContent.ENTITIES.register(id,()->EntityType.Builder.<Beast>of((t,l)->new Beast(t,l,this),MobCategory.MONSTER)
                    .sized(width,height).clientTrackingRange(12).updateInterval(2).build(id));
        }
        boolean apex() { return tier==NIRVANA_SHATTERER; }
    }
    static void register(IEventBus bus) {
        Kind[] all=Kind.values();
        bus.addListener((EntityAttributeCreationEvent e)-> {
            for(Kind k:all) e.put(k.type.get(),Monster.createMonsterAttributes()
                    .add(Attributes.MAX_HEALTH,k.hp).add(Attributes.ATTACK_DAMAGE,k.power)
                    .add(Attributes.MOVEMENT_SPEED,k==CAT?.38:.29).add(Attributes.FOLLOW_RANGE,40)
                    .add(Attributes.STEP_HEIGHT,k.apex()?2:1.1).add(Attributes.KNOCKBACK_RESISTANCE,k.apex()?.85:.2).build());
        });
    }

    static void encounter(ServerPlayer p) {
        ServerLevel l=p.serverLevel();
        if(l.getDifficulty()==Difficulty.PEACEFUL || !l.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)
                || p.isCreative() || p.hasEffect(MortalWares.CONCEALED)) return;
        var nearby=l.getEntitiesOfClass(Beast.class,p.getBoundingBox().inflate(49));
        if(nearby.size()>=2 || nearby.stream().anyMatch(b->b.kind.apex())) return;
        int roll=l.random.nextInt(10);
        for(int attempts=0;attempts<14;attempts++) {
            double a=l.random.nextDouble()*Math.PI*2;
            int r=19+l.random.nextInt(17),x=p.getBlockX()+(int)(r*Math.cos(a)),z=p.getBlockZ()+(int)(r*Math.sin(a));
            if(!l.hasChunkAt(new BlockPos(x,64,z))) continue;
            Zone zone=zone(x,z);
            var band=BeastStarQualification.band(x,z,roll);
            boolean young=band==BeastStarQualification.Band.YOUNG;
            boolean elder=band==BeastStarQualification.Band.ELDER;
            if(elder && !nearby.isEmpty()) continue;
            Kind k=young?BEETLE:elder?(zone==Zone.APEX_GROUNDS?TYRANT:KING):switch(zone) {
                case ANCIENT_FOREST -> p.getY()>99 ? (l.random.nextBoolean()?HAWK:CAT) :
                        switch(l.random.nextInt(5)) { case 0 -> BEETLE; case 1 -> CAT; default -> BOAR; };
                case SWAMP -> river(x,z)>30 ? BEETLE : DRAKE;
                case RIDGES -> l.random.nextBoolean()?MANTIS:l.random.nextBoolean()?STAG:HAWK;
                case APEX_GROUNDS -> MANTIS;
            };
            int y=Math.min(300,p.getBlockY()+20);
            BlockPos at=new BlockPos(x,y,z);
            if(k==HAWK) at=at.below(10);
            else {
                while(at.getY()>p.getBlockY()-22 && !l.getBlockState(at.below()).blocksMotion()
                        && !(k==DRAKE && l.getFluidState(at.below()).is(FluidTags.WATER))) at=at.below();
                if(at.getY()<=p.getBlockY()-22) continue;
            }
            if(at.distSqr(ARRIVAL)<324 || l.getNearestPlayer(at.getX(),at.getY(),at.getZ(),15,false)!=null) continue;
            var chunk=new ChunkPos(at);
            if(!l.getEntitiesOfClass(Beast.class,new AABB(chunk.getMinBlockX(),0,chunk.getMinBlockZ(),
                    chunk.getMaxBlockX()+1,320,chunk.getMaxBlockZ()+1)).isEmpty()) continue;
            Beast b=k.type.get().create(l);
            if(b==null) return;
            b.moveTo(at,.0f,0);
            if(young) b.hatch();
            if(l.noCollision(b) && l.addFreshEntity(b)) return;
        }
    }

    static void challenge(ServerPlayer p,BlockPos center) {
        var l=p.serverLevel();
        if(l.getDifficulty()==Difficulty.PEACEFUL || p.isSpectator()) return;
        if(l.getEntitiesOfClass(Beast.class,new AABB(center).inflate(48)).isEmpty()) {
            for(int side:new int[]{-1,1}) {
                Beast guardian=TYRANT.type.get().create(l);
                if(guardian==null) return;
                guardian.moveTo(center.offset(0,1,side*14),side<0?0:180,0);
                if(!l.noCollision(guardian) || !l.addFreshEntity(guardian)) continue;
                if(!p.isCreative()) guardian.setTarget(p);
                p.displayClientMessage(Component.translatable("star.immortalpath.trial").withColor(0xff9030),false);
                return;
            }
        }
        p.displayClientMessage(Component.translatable("star.immortalpath.occupied"),true);
    }

    static void surge(ServerPlayer p) {
        var l=p.serverLevel();
        if(zone(p.getBlockX(),p.getBlockZ())!=Zone.RIDGES) return;
        for(BlockPos pos:BlockPos.betweenClosed(p.blockPosition().offset(-10,-9,-10),p.blockPosition().offset(10,9,10))) {
            if(!l.getBlockState(pos).is(BeastStarBlocks.GEM.get()) || !l.canSeeSky(pos.above())) continue;
            LightningBolt bolt=EntityType.LIGHTNING_BOLT.create(l);
            if(bolt!=null) {
                bolt.moveTo(pos.above(),0,0);
                bolt.setVisualOnly(true);
                l.addFreshEntity(bolt);
                for(var target:l.getEntitiesOfClass(LivingEntity.class,new AABB(pos).inflate(4)))
                    target.hurt(l.damageSources().lightningBolt(),7);
            }
            return;
        }
    }

    static final class Beast extends Monster {
        static final EntityDataAccessor<Byte> POSE=SynchedEntityData.defineId(Beast.class,EntityDataSerializers.BYTE);
        static final EntityDataAccessor<Boolean> YOUNG=SynchedEntityData.defineId(Beast.class,EntityDataSerializers.BOOLEAN);
        final Kind kind;
        int windup,rest,charge,combo,wave,stun,shell,grab;
        boolean secondary;
        float strain;
        Vec3 aim=Vec3.ZERO,center=Vec3.ZERO,shot,velocity,bank;
        int flight;
        LivingEntity captive;
        Player corroded;
        Beast(EntityType<? extends Monster> t,Level l,Kind k) {
            super(t,l);
            kind=k;
            setNoGravity(k==HAWK);
        }
        @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
            super.defineSynchedData(b);
            b.define(POSE,(byte)0);
            b.define(YOUNG,false);
        }
        @Override protected void registerGoals() {}
        boolean young() { return entityData.get(YOUNG); }
        boolean enraged() { return kind==TYRANT && getHealth()<=kind.hp*.5 && isAlive(); }
        Threat.Entry threat() { return new Threat.Entry(young()?QI_CONDENSATION:kind.tier,
                kind.apex()?Threat.Rank.MINI_BOSS:Threat.Rank.COMMON,1,1); }
        void hatch() {
            entityData.set(YOUNG,true);
            getAttribute(Attributes.SCALE).setBaseValue(.55);
            getAttribute(Attributes.MAX_HEALTH).setBaseValue(20);
            setHealth(20);
        }
        @Override public void addAdditionalSaveData(CompoundTag tag) {
            super.addAdditionalSaveData(tag);
            tag.putBoolean("hatchling",young());
        }
        @Override public void readAdditionalSaveData(CompoundTag tag) {
            super.readAdditionalSaveData(tag);
            entityData.set(YOUNG,tag.getBoolean("hatchling"));
        }
        @Override protected int decreaseAirSupply(int air) { return kind==DRAKE ? getMaxAirSupply() : super.decreaseAirSupply(air); }
        @Override protected void dropCustomDeathLoot(ServerLevel l,DamageSource source,boolean recent) {
            super.dropCustomDeathLoot(l,source,recent);
            spawnAtLocation((young()?HATCHLING:kind.essence).blood.get());
            if(kind==TYRANT && random.nextInt(3)==0) spawnAtLocation(BeastStarBlocks.ORE.get());
        }
        @Override public boolean hurt(DamageSource source,float amount) {
            if(kind==BEETLE && !young() && source.getEntity() instanceof Player && stun==0) {
                if(amount>=12) strain(24);
                else { shell=55; amount*=.25f; }
            }
            boolean hurt=super.hurt(source,stun>0?amount*1.35f:amount);
            if(hurt && source.getEntity() instanceof LivingEntity foe && foe!=this && !young()) {
                setTarget(foe);
                if(kind==STAG) for(var b:level().getEntitiesOfClass(Beast.class,getBoundingBox().inflate(22),b->b.kind==STAG))
                    b.setTarget(foe);
            }
            return hurt;
        }
        void strain(float amount) {
            strain+=amount;
            if(strain>=(kind.apex()?85:kind==BEETLE?20:38)) parried();
        }
        void parried() {
            stun=kind==MANTIS?60:kind.apex()?17:32;
            charge=windup=shell=combo=grab=0;
            if(corroded!=null) { Cultivation.of(corroded).body.venom=0; corroded=null; }
            captive=null;
            strain=0;
            rest=12;
            getNavigation().stop();
            setDeltaMovement(Vec3.ZERO);
            if(level() instanceof ServerLevel l) l.sendParticles(ParticleTypes.CRIT,getX(),getEyeY(),getZ(),18,.55,.2,.55,.15);
        }
        boolean blockable() { return kind!=CAT && kind!=DRAKE && kind!=TYRANT; }
        void prepare(LivingEntity target) {
            getNavigation().stop();
            aim=target.position().subtract(position()).multiply(1,0,1).normalize();
            double d=distanceTo(target);
            if(combo==0) secondary=switch(kind) {
                case TYRANT -> d>11;
                case STAG,KING -> d>7;
                case HAWK -> d<5;
                default -> false;
            };
            windup=combo==0?kind.tell:10;
            Intent.warn(this,target,blockable(),windup);
            ImmortalSounds.STAR_HUNT.play(this);
        }
        private void hit(LivingEntity foe,float power,int posture) {
            if(foe==this || !foe.isAlive() || !hasLineOfSight(foe)) return;
            Runnable strike=()->{
                if(foe.hurt(damageSources().mobAttack(this),kind.power*power)) {
                    if(foe instanceof Player p) {
                        BodyRefinement.strain(p,posture);
                        if(kind==BEETLE) {
                            Cultivation.of(p).body.venom=5;
                            corroded=p;
                        }
                    }
                    if(kind==DRAKE) {
                        captive=foe; grab=18;
                        bank=position();
                        for(BlockPos pos:BlockPos.betweenClosed(blockPosition().offset(-6,-4,-6),blockPosition().offset(6,0,6))) {
                            if(level().getFluidState(pos).is(FluidTags.WATER)) { bank=pos.getCenter(); break; }
                        }
                    }
                    if(kind==HAWK || kind==BOAR || kind==TYRANT) foe.knockback(1.3,getX()-foe.getX(),getZ()-foe.getZ());
                }
            };
            if(blockable()) strike.run(); else Guard.unblockable(strike);
        }
        private void launch(LivingEntity foe) {
            shot=getEyePosition();
            flight=kind==TYRANT?22:16;
            velocity=foe.getBoundingBox().getCenter().subtract(shot).scale(1./flight).add(0,.025*(flight-1),0);
        }
        private void projectile(ServerLevel l) {
            Vec3 next=shot.add(velocity);
            velocity=velocity.add(0,-.05,0);
            var block=l.clip(new ClipContext(shot,next,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this));
            boolean boulder=kind==TYRANT;
            shot=block.getLocation();
            l.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,(boulder?Blocks.SANDSTONE:Blocks.SLIME_BLOCK).defaultBlockState()),
                    shot.x,shot.y,shot.z,boulder?30:10,.23,.23,.23,.02);
            if(--flight>0 && block.getType()==HitResult.Type.MISS) return;
            for(var foe:l.getEntitiesOfClass(LivingEntity.class,new AABB(shot,shot).inflate(boulder?2.7:1.6))) hit(foe,1,18);
            shot=null;
        }
        void release(LivingEntity foe) {
            rest=enraged()?18:32;
            if(kind==TYRANT) {
                if(secondary) launch(foe);
                else { center=position(); wave=1; }
            } else if(kind==BEETLE) launch(foe);
            else if(kind==MANTIS || kind==HAWK && secondary || (kind==STAG || kind==KING) && !secondary) {
                double range=kind==MANTIS?4.6:8;
                for(var target:level().getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(range))) {
                    if(target==this || distanceTo(target)>range || target.position().subtract(position()).normalize().dot(aim)<-.1
                            || target instanceof Beast b && b.kind==kind) continue;
                    hit(target,kind==MANTIS?.8f:1,17);
                    if(stun>0) return;
                }
                if(kind==MANTIS && ++combo<(getHealth()<kind.hp*.5?3:2)) { prepare(foe); return; }
                combo=0;
            } else {
                charge=kind==BOAR?13:11;
                if(kind==HAWK) aim=foe.getBoundingBox().getCenter().subtract(position()).normalize();
                else if(kind!=BOAR) setDeltaMovement(aim.scale(.87).add(0,kind==DRAKE?.28:.59,0));
            }
        }
        private void pulse(ServerLevel l) {
            for(int i=0;i<48;i++) {
                double angle=i*Math.PI/24;
                l.sendParticles(ParticleTypes.DUST_PLUME,center.x+Math.cos(angle)*wave,center.y+.1,center.z+Math.sin(angle)*wave,1,0,0,0,0);
            }
            for(var f:l.getEntitiesOfClass(LivingEntity.class,new AABB(center,center).inflate(wave+1,.85,wave+1)))
                if(Math.ceil(f.position().subtract(center).horizontalDistance())==wave) hit(f,1.25f,48);
            wave=wave>=15?0:wave+1;
        }
        private void rush(ServerLevel l,LivingEntity foe) {
            charge--;
            if(kind==BOAR && l.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) {
                var pos=BlockPos.containing(position().add(aim));
                for(BlockPos at:BlockPos.betweenClosed(pos.offset(-1,0,-1),pos.offset(1,1,1))) {
                    var b=l.getBlockState(at);
                    if(b.is(BeastStarBlocks.MOSS.get()) || b.is(BeastStarBlocks.LEAF.get()) || b.is(Blocks.FERN)) l.destroyBlock(at,false,this);
                }
            }
            setDeltaMovement(aim.scale(kind==BOAR?1.15:kind==HAWK?1.55:.91).add(0,kind==HAWK?0:getDeltaMovement().y,0));
            if(getBoundingBox().inflate(.8).intersects(foe.getBoundingBox())) {
                charge=0;
                setDeltaMovement(Vec3.ZERO);
                hit(foe,1.2f,kind==BOAR?55:25);
            }
        }
        private boolean hidden(LivingEntity f) {
            return f==null || !f.isAlive() || f.level()!=level() || distanceToSqr(f)>48*48 ||
                    f instanceof Player p && (p.isCreative() || p.isSpectator() || p.hasEffect(MortalWares.CONCEALED));
        }
        private LivingEntity hunt(ServerLevel l) {
            var p=l.getNearestPlayer(this,kind.apex()?38:kind==DRAKE?10:24);
            if(!hidden(p) && hasLineOfSight(p) && (!p.isShiftKeyDown() || distanceTo(p)<7)) {
                if(kind!=STAG || distanceTo(p)<5 && l.getEntitiesOfClass(Beast.class,getBoundingBox().inflate(15),b->b.kind==STAG).size()>1) return p;
            }
            if(kind==STAG) return null;
            for(var b:l.getEntitiesOfClass(Beast.class,getBoundingBox().inflate(20))) {
                if(b==this || b.kind==kind || b.kind.apex() || !hasLineOfSight(b)) continue;
                if(kind==HAWK && b.kind==BEETLE || kind==BOAR && b.kind==CAT || kind==CAT && b.kind==BOAR
                        || zone(getBlockX(),getBlockZ())!=zone(b.getBlockX(),b.getBlockZ())) return b;
            }
            return null;
        }
        @Override protected void customServerAiStep() {
            ServerLevel l=(ServerLevel)level();
            entityData.set(POSE,(byte)(stun>0?3:windup>0?1:charge>0 || grab>0?2:shell>0?4:0));
            if(shot!=null) projectile(l);
            if(wave>0) pulse(l);
            if(shell>0) shell--;
            if(corroded!=null && hidden(corroded)) corroded=null;
            if(corroded!=null && shell>0) Cultivation.of(corroded).body.venom=5;
            if(kind==STAG && tickCount%12==0 && BeastStarDimension.wind(getBlockX(),getBlockZ())!=Wind.STILL)
                l.sendParticles(ParticleTypes.ELECTRIC_SPARK,getX(),getEyeY()+.46,getZ(),3,.9,.32,.55,.06);
            if(stun>0) { stun--; return; }
            if(grab>0 && !hidden(captive) && distanceTo(captive)<6) {
                grab--;
                Vec3 drag=bank.subtract(position()).normalize().scale(.34);
                setDeltaMovement(drag);
                captive.setDeltaMovement(drag.add(position().subtract(captive.position()).scale(.18)));
                captive.hurtMarked=true;
                return;
            }
            captive=null; grab=0;
            if(young()) {
                var p=l.getNearestPlayer(this,10);
                if(p!=null && tickCount%10==0) {
                    Vec3 away=position().subtract(p.position()).normalize().scale(9).add(position());
                    getNavigation().moveTo(away.x,away.y,away.z,1.45);
                }
                return;
            }
            LivingEntity foe=getTarget();
            if(hidden(foe)) {
                setTarget(null);
                windup=charge=combo=0;
                if(tickCount%10==0) setTarget(hunt(l));
                if(foe!=null) getNavigation().stop();
                if(kind==HAWK) setDeltaMovement(.12*Math.cos(tickCount*.03),.05*Math.sin(tickCount*.06),.12*Math.sin(tickCount*.03));
                else if(kind!=DRAKE && tickCount%90==0) getNavigation().moveTo(getX()+random.nextInt(17)-8,getY(),getZ()+random.nextInt(17)-8,.72);
                return;
            }
            if(windup>0) {
                lookAt(foe,35,35);
                l.sendParticles(kind==STAG || kind==KING?ParticleTypes.ELECTRIC_SPARK:kind==BOAR?ParticleTypes.DUST_PLUME:ParticleTypes.CRIT,
                        getX()+aim.x,getY()+(kind==BOAR?.1:getBbHeight()*.63),getZ()+aim.z,4,.4,.3,.4,.06);
                if(--windup==0) release(foe);
                return;
            }
            if(charge>0) { rush(l,foe); return; }
            if(rest>0) {
                if(kind==HAWK) setDeltaMovement(0,rest>15?.36:0,0);
                rest--; return;
            }
            double reach=switch(kind) {
                case MANTIS -> 4; case BEETLE,TYRANT,HAWK -> 17; case DRAKE,CAT -> 9; default -> 13;
            };
            if(kind==HAWK && wind(getBlockX(),getBlockZ())==Wind.UPDRAFT && distanceTo(foe)<21) reach=21;
            if(distanceTo(foe)<=reach && hasLineOfSight(foe)) { prepare(foe); return; }
            if(kind==HAWK) setDeltaMovement(foe.position().add(0,6,0).subtract(position()).normalize().scale(.5));
            else if(kind==DRAKE && isInWater()) setDeltaMovement(foe.position().subtract(position()).normalize().scale(.26));
            else if(tickCount%8==0) getNavigation().moveTo(foe,1.13);
        }
    }
}