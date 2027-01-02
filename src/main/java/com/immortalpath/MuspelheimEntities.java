package com.immortalpath;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.*;
import static com.immortalpath.MuspelheimBlocks.*;
import static com.immortalpath.MuspelheimEntities.Kind.*;
import static com.immortalpath.MuspelheimDimension.*;
import static com.immortalpath.RealmTier.*;

final class MuspelheimEntities {
    enum Move {
        THRUST,BREATH,BOMB,HAMMER,TETHER,DIVE,LANCE,WARD,FIST,VENT,PURIFY,POUNCE,IAI,LAW,ANVIL,MIRROR,CHAIN,TIDE,CRASH,RUNE,WHIP,CUT,RAIN;
        boolean parry() {
            return switch(this) {
                case THRUST,HAMMER,DIVE,LANCE,FIST,POUNCE,IAI,WHIP,CUT -> true;
                default -> false;
            };
        }
    }
    enum Kind {
        VANGUARD("ember_vanguard",CORE_FORMATION,105,14,1.5f,3.1f,Move.THRUST,0),
        DRAKE("furnace_drake",SOUL_FORMATION,138,16,2.2f,1.6f,Move.BREATH,0),
        SMITH("ashen_smith",ASCENDANT,165,18,1.6f,3.7f,Move.BOMB,0),
        COLOSSUS("brass_colossus",ASCENDANT,248,23,3.2f,5.6f,Move.HAMMER,0),
        WEAVER("ash_weaver",CORE_FORMATION,45,7,1f,1.45f,Move.TETHER,0),
        WYRM("slag_wyrm",ASCENDANT,211,21,2.9f,2.9f,Move.DIVE,0),
        HERALD("cinder_herald",ASCENDANT,182,21,1.7f,3.3f,Move.LANCE,0),
        HEIR("surtr_heir",NIRVANA_SHATTERER,395,30,3.2f,6.2f,Move.HAMMER,0),
        MAID("sinmara_attendant",SOUL_FORMATION,125,14,1.5f,3.2f,Move.WARD,0),
        SCION("surtr_scion",SOUL_FORMATION,142,17,1.8f,3.6f,Move.FIST,0),
        TALOS("talos_envoy",NIRVANA_SHATTERER,425,28,3.2f,6f,Move.VENT,0),
        ECHO("prometheus_echo",ASCENDANT,222,14,1.5f,3.5f,Move.WARD,0),
        AGNI("agni_herald",NIRVANA_SHATTERER,356,25,2.1f,4.2f,Move.PURIFY,0),
        SEKHMET("sekhmet_aspect",NIRVANA_SHATTERER,410,26,2.3f,4.4f,Move.POUNCE,0),
        KAGU("kagutsuchi_spirit",NIRVANA_SHATTERER,330,28,1.6f,3.4f,Move.IAI,0),
        LOGI("surtr_child_01",SPIRIT_VOID,1000,43,3.9f,8f,Move.LAW,1),
        ELDR("surtr_child_02",NIRVANA_SHATTERER,815,36,3.8f,7f,Move.ANVIL,2),
        SKAR("surtr_child_03",NIRVANA_SHATTERER,720,34,2.5f,5.8f,Move.MIRROR,3),
        HRYMR("surtr_child_04",NIRVANA_SHATTERER,693,33,3.4f,6.4f,Move.CHAIN,4),
        GLOD("surtr_child_05",NIRVANA_SHATTERER,608,31,2.4f,5f,Move.LANCE,5),
        BRUNN("surtr_child_06",NIRVANA_SHATTERER,580,29,3.2f,6.1f,Move.TIDE,6),
        KOL("surtr_child_07",NIRVANA_SHATTERER,522,28,2.3f,4.5f,Move.CRASH,7),
        ASKA("surtr_child_08",ASCENDANT,432,24,2.2f,4.4f,Move.RUNE,8),
        SINDER("surtr_child_09",ASCENDANT,390,23,2.4f,4.7f,Move.FIST,9),
        VARMR("surtr_child_10",SOUL_FORMATION,315,19,2.2f,4.1f,Move.WHIP,10);
        final String id;
        final RealmTier tier;
        final int hp,power,rank;
        final Move style;
        final DeferredHolder<EntityType<?>,EntityType<Fireborn>> type;
        Kind(String id,RealmTier tier,int hp,int power,float w,float h,Move style,int rank) {
            this.id=id; this.tier=tier; this.hp=hp; this.power=power; this.style=style; this.rank=rank;
            type=SectContent.ENTITIES.register(id,()->EntityType.Builder.<Fireborn>of((t,l)->new Fireborn(t,l,this),MobCategory.MONSTER)
                    .fireImmune().sized(w,h).clientTrackingRange(12).updateInterval(2).build(id));
        }
        static Kind child(int i) { return values()[LOGI.ordinal()+i-1]; }
        boolean aerial() { return this==WEAVER || this==HERALD || this==WYRM || this==ECHO || this==GLOD || this==KAGU; }
    }
    static void register(IEventBus bus) {
        var roster=Kind.values();
        // Both names resolve to the same firstborn. There is only one throne encounter.
        SectContent.ENTITIES.addAlias(ResourceLocation.fromNamespaceAndPath("immortalpath","muspelheim_regent"),
                ResourceLocation.fromNamespaceAndPath("immortalpath",LOGI.id));
        bus.addListener((EntityAttributeCreationEvent e)->{
            for(Kind k:roster) e.put(k.type.get(),Monster.createMonsterAttributes()
                    .add(Attributes.MAX_HEALTH,k.hp).add(Attributes.ATTACK_DAMAGE,k.power)
                    .add(Attributes.FOLLOW_RANGE,48).add(Attributes.STEP_HEIGHT,1.5)
                    .add(Attributes.MOVEMENT_SPEED,k==COLOSSUS?.2:.30)
                    .add(Attributes.KNOCKBACK_RESISTANCE,k.rank>0?.8:.32).build());
        });
    }
    static Fireborn spawn(ServerLevel l,Kind kind,BlockPos pos,boolean appointed) {
        if(l.getDifficulty()==Difficulty.PEACEFUL || !l.isLoaded(pos)) return null;
        Fireborn mob=kind.type.get().create(l);
        if(mob==null) return null;
        mob.moveTo(pos,0,0);
        mob.home=pos;
        mob.appointed=appointed;
        if(appointed) mob.setPersistenceRequired();
        if(!l.noCollision(mob) || !l.addFreshEntity(mob)) return null;
        return mob;
    }
    static void patrol(ServerPlayer p) {
        ServerLevel l=p.serverLevel();
        if(l.getDifficulty()==Difficulty.PEACEFUL || !l.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)
                || p.hasEffect(MortalWares.CONCEALED) || p.blockPosition().distSqr(ARRIVAL)<15*15) return;
        var close=l.getEntitiesOfClass(Fireborn.class,p.getBoundingBox().inflate(42));
        if(close.size()>=3 || close.stream().anyMatch(k->k.kind.rank>0 || k.kind==HEIR)) return;
        Zone zone=zone(p.getBlockX(),p.getBlockZ());
        var roll=MuspelheimQualification.band(l.random.nextInt(100));
        if(roll==MuspelheimQualification.Band.REGENT) {
            // A sovereign roll is reserved for the final court. Never duplicate the Regent in the wild.
            if(zone==Zone.SOVEREIGN_CITADEL) MuspelheimCastle.visit(p);
            return;
        }
        boolean high=p.getY()>148;
        if(zone==Zone.SOVEREIGN_CITADEL && p.getY()>87) {
            for(int i=1;i<=10;i++) if(p.blockPosition().distSqr(MuspelheimLandmarks.COURT[i])<21*21) return;
        }
        Kind k=roll==MuspelheimQualification.Band.LORD ? HEIR : switch(zone) {
            case ASH_PLAINS -> l.random.nextBoolean()?WEAVER:l.random.nextBoolean()?VANGUARD:SMITH;
            case MOLTEN_RIVERS -> l.random.nextBoolean()?DRAKE:COLOSSUS;
            case FURNACE_SPIRES -> high?(l.random.nextBoolean()?WYRM:HERALD):COLOSSUS;
            case SOVEREIGN_CITADEL -> l.random.nextBoolean()?SCION:MAID;
        };
        for(int trial=0;trial<12;trial++) {
            double a=l.random.nextDouble()*Math.PI*2;
            BlockPos at=p.blockPosition().offset((int)(Math.cos(a)*21),12,(int)(Math.sin(a)*21));
            if(!l.isLoaded(at)) continue;
            if(!k.aerial()) {
                while(at.getY()>p.getY()-13 && !l.getBlockState(at.below()).blocksMotion()) at=at.below();
                if(at.getY()<=p.getY()-13 || !l.getFluidState(at).isEmpty()) continue;
            }
            if(l.getNearestPlayer(at.getX(),at.getY(),at.getZ(),13,false)!=null || at.distSqr(ARRIVAL)<324) continue;
            Fireborn mob=spawn(l,k,at,false);
            if(mob==null) continue;
            if(k==VANGUARD && close.isEmpty()) {
                var guard=spawn(l,k,at.east(3),false);
                if(guard!=null) guard.leader=mob;
            }
            return;
        }
    }

    static final class Fireborn extends Monster {
        static final EntityDataAccessor<Integer> ACTION=SynchedEntityData.defineId(Fireborn.class,EntityDataSerializers.INT);
        static final EntityDataAccessor<Integer> KIT=SynchedEntityData.defineId(Fireborn.class,EntityDataSerializers.INT);
        static final EntityDataAccessor<Integer> TARGET=SynchedEntityData.defineId(Fireborn.class,EntityDataSerializers.INT);
        final Kind kind;
        final MuspelheimCombat fight;
        private final ServerBossEvent bar;
        boolean appointed,angry;
        BlockPos home;
        Fireborn leader;
        Fireborn(EntityType<? extends Monster> t,Level l,Kind k) {
            super(t,l);
            kind=k;
            fight=new MuspelheimCombat(this);
            setNoGravity(k.aerial());
            entityData.set(KIT,random.nextInt(3));
            bar=k.rank==0?null:new ServerBossEvent(getDisplayName(),BossEvent.BossBarColor.YELLOW,BossEvent.BossBarOverlay.NOTCHED_10);
        }
        @Override protected void registerGoals() {}
        @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
            super.defineSynchedData(b);
            b.define(ACTION,0); b.define(KIT,0); b.define(TARGET,-1);
        }
        @Override public void startSeenByPlayer(ServerPlayer p) { super.startSeenByPlayer(p); if(bar!=null) bar.addPlayer(p); }
        @Override public void stopSeenByPlayer(ServerPlayer p) { super.stopSeenByPlayer(p); if(bar!=null) bar.removePlayer(p); }
        @Override public void addAdditionalSaveData(CompoundTag tag) {
            super.addAdditionalSaveData(tag);
            tag.putBoolean("court",appointed); tag.putInt("kit",entityData.get(KIT));
            if(home!=null) tag.putLong("courtHome",home.asLong());
        }
        @Override public void readAdditionalSaveData(CompoundTag tag) {
            super.readAdditionalSaveData(tag);
            appointed=tag.getBoolean("court"); entityData.set(KIT,tag.getInt("kit"));
            if(tag.contains("courtHome")) home=BlockPos.of(tag.getLong("courtHome"));
        }
        Threat.Entry threat() {
            return new Threat.Entry(kind.tier,kind.rank>0?Threat.Rank.BOSS:kind.tier.ordinal()>=NIRVANA_SHATTERER.ordinal()?
                    Threat.Rank.MINI_BOSS:Threat.Rank.COMMON,1,1);
        }
        Move signature() {
            if(kind!=HEIR) return kind.style;
            return switch(entityData.get(KIT)) {case 0->Move.ANVIL; case 1->Move.THRUST; default->Move.CHAIN;};
        }
        void mount() {
            if(kind!=KOL || isPassenger() || !(level() instanceof ServerLevel l)) return;
            Fireborn mount=spawn(l,WYRM,blockPosition().above(5),false);
            if(mount!=null) { mount.leader=this; startRiding(mount,true); }
        }
        void dismount() {
            if(getVehicle() instanceof Fireborn m && m.kind==WYRM) { stopRiding(); m.discard(); }
        }
        boolean furious() { return angry || getHealth()<=getMaxHealth()*.5; }
        void awaken(Player p) {
            setTarget(p);
            angry=MuspelheimQualification.grudge(p) && (kind.rank>0 || kind==HEIR || kind==SCION || kind==VANGUARD);
            if(angry) {
                p.displayClientMessage(Component.translatable("solar.immortalpath.debt."+(kind.rank>0?kind.id:"guard"))
                        .withColor(0xff9d38),false);
                fight.rest=0;
            }
        }
        void deflect() { fight.interrupt(kind.rank>0?22:34); }
        void strain(float value) {
            fight.strain+=value;
            if(fight.strain>=(kind.rank>0?90:36)) deflect();
        }
        @Override public boolean hurt(DamageSource source,float amount) {
            if(source.getEntity() instanceof Player p) {
                if(kind==ECHO) return false;
                if(kind==WEAVER && (source.getDirectEntity() instanceof net.minecraft.world.entity.projectile.Projectile
                        || VoidStep.dashing(p) || VoidStep.inComboWindow(p))) amount=getMaxHealth()*16;
                if(kind==VANGUARD && fight.wind>0 && p.position().subtract(position()).normalize().dot(fight.aim)>.4) amount*=.25f;
                if(getTarget()!=p && !level().isClientSide && !p.isCreative()) awaken(p);
                if(kind==ASKA && (fight.wind>0 || fight.active>0) && amount>3) deflect();
            }
            return super.hurt(source,fight.stun>0?amount*1.3f:amount);
        }
        @Override protected InteractionResult mobInteract(Player p,InteractionHand hand) {
            if(kind!=ECHO) return super.mobInteract(p,hand);
            if(!level().isClientSide) {
                ItemStack held=p.getItemInHand(hand);
                boolean quartz=held.is(QUARTZ.get().asItem());
                if((quartz || held.is(ORE.get().asItem())) && held.getCount()>=4) {
                    held.consume(4,p);
                    p.getInventory().placeItemBackInInventory(quartz?new ItemStack(CORE.get()):PILL.toStack(2));
                } else p.displayClientMessage(Component.translatable("solar.immortalpath.trade"),false);
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        @Override protected void dropCustomDeathLoot(ServerLevel l,DamageSource src,boolean recent) {
            super.dropCustomDeathLoot(l,src,recent);
            if(kind==LOGI) spawnAtLocation(CROWN.get());
            spawnAtLocation(kind.tier.ordinal()>=NIRVANA_SHATTERER.ordinal()?CORE.get():kind==SMITH || kind==WEAVER?QUARTZ.get():ORE.get());
        }
        @Override public void die(DamageSource source) {
            super.die(source);
            if(isDeadOrDying() && level() instanceof ServerLevel l) {
                dismount();
                MuspelheimCastle.fallen(this);
                l.sendParticles(ParticleTypes.TOTEM_OF_UNDYING,getX(),getY()+1,getZ(),45,1,1,1,.15);
            }
        }
        @Override protected void customServerAiStep() {
            var l=(ServerLevel)level();
            if(home==null) home=blockPosition();
            if(bar!=null) { bar.setProgress(getHealth()/getMaxHealth()); bar.setVisible(getTarget()!=null); }
            if(kind==ECHO || isVehicle()) return;
            if(appointed && kind.rank>0 && tickCount%40==0 && level().dimension()==LEVEL
                    && MuspelheimCastle.of(l).next!=kind.rank) { dismount(); discard(); return; }
            if(appointed && (home.distSqr(blockPosition())>32*32 || getY()<home.getY()-9)) {
                dismount(); moveTo(home,0,0); setDeltaMovement(Vec3.ZERO); fallDistance=0;
            }
            if(!(getTarget() instanceof Player p) || !p.isAlive() || p.isCreative() || p.isSpectator()
                    || p.level()!=level() || p.hasEffect(MortalWares.CONCEALED) || distanceTo(p)>49) {
                if(getTarget()!=null) { setTarget(null); getNavigation().stop(); fight.interrupt(0); }
                if(tickCount%10==0) {
                    var foe=l.getNearestPlayer(this,44);
                    if(foe!=null && !foe.hasEffect(MortalWares.CONCEALED) && hasLineOfSight(foe) &&
                            distanceTo(foe)<(MuspelheimQualification.grudge(foe)?44:kind==WEAVER?24:18)) awaken(foe);
                    else if(leader!=null && leader.isAlive()) getNavigation().moveTo(leader.getX()+3,leader.getY(),leader.getZ(),.95);
                    else if(kind.aerial()) setDeltaMovement(home.getCenter().add(Math.sin(tickCount*.025)*5,2,Math.cos(tickCount*.025)*5)
                            .subtract(position()).scale(.06));
                    else if(!appointed && tickCount%80==0) getNavigation().moveTo(home.getX()+random.nextInt(15)-7,home.getY(),home.getZ()+random.nextInt(15)-7,.78);
                }
                return;
            }
            if(kind==WEAVER && VoidStep.dashing(p) && distanceTo(p)<3)
                hurt(damageSources().playerAttack(p),800);
            else fight.tick(l,p);
        }
    }
}
