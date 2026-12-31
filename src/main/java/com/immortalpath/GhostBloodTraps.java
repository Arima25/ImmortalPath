package com.immortalpath;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import static com.immortalpath.GhostBloodBlocks.*;
import static com.immortalpath.GhostBloodEntities.Kind.*;

/** Touching traps is server authoritative. Only the originating plate and temporary empty cells change. */
final class GhostBloodTraps {
    static boolean danger(BlockState s) {
        return s.is(SNARE.get()) || s.is(MAW.get()) || s.is(WIRE.get()) || s.is(PLATE.get())
                || s.is(COLLAPSE.get()) || s.is(EYE.get());
    }

    static boolean live(ServerPlayer p) {
        return p.isAlive() && !p.isCreative() && !p.isSpectator() && p.level().dimension()==GhostBloodDimension.LEVEL;
    }

    static void step(ServerPlayer p, BlockPos pos, BlockState s) {
        if (!live(p) || ward(p)) return;
        var level=p.serverLevel();
        if (s.is(TEETH.get())) {
            if (MadnessSystem.visit(p).gravel>0) return;
            MadnessSystem.visit(p).gravel=240;
            level.playSound(null,pos,SoundEvents.GRINDSTONE_USE,SoundSource.HOSTILE,.55f,.6f);
            GhostBloodEntities.pack(p,pos,MAW_BEAST,2+p.getRandom().nextInt(2));
        } else if (s.is(SNARE.get())) {
            if (level.setBlockAndUpdate(pos,TURF.get().defaultBlockState())) snare(p,pos);
        } else if (s.is(WIRE.get())) {
            if (level.removeBlock(pos,false)) bell(p,pos);
        } else if (s.is(COLLAPSE.get()) || s.is(MAW.get())) {
            if (s.is(MAW.get())) level.setBlockAndUpdate(pos,TURF.get().defaultBlockState());
            else level.removeBlock(pos,false);
            MadnessSystem.bleed(p,3);
            GhostBloodEntities.pack(p,pos,CENTIPEDE,3);
        }
    }

    private static boolean ward(ServerPlayer p) {
        return MadnessSystem.warded(p) || p.hasEffect(MortalWares.CONCEALED);
    }

    static void snare(ServerPlayer p, BlockPos pos) {
        var v=MadnessSystem.visit(p);
        v.root=pos.immutable();
        v.lock=60;
        Progression.tell(p,"rift_snare");
    }

    @SubscribeEvent
    public static void slash(PlayerInteractEvent.LeftClickBlock e) {
        if (e.getEntity() instanceof ServerPlayer p && live(p) && Guard.canParry(p.getMainHandItem())
                && e.getPos().equals(MadnessSystem.visit(p).root)) {
            MadnessSystem.visit(p).root=null;
            p.playNotifySound(SoundEvents.PLAYER_ATTACK_SWEEP,SoundSource.PLAYERS,1,.7f);
            e.setCanceled(true);
        }
    }

    static void tick(ServerPlayer p, MadnessSystem.Visit v) {
        if (v.gravel>0) v.gravel--;
        if (v.root==null) return;
        Vec3 at=v.root.above().getBottomCenter();
        if (v.lock--<=0 || ward(p) || p.position().distanceToSqr(at)>9 || p.level().isEmptyBlock(v.root)) {
            v.root=null;
            return;
        }
        if (p.position().distanceToSqr(at)>.035) p.teleportTo(at.x,at.y,at.z);
        if (v.lock%20==0) MadnessSystem.bleed(p,1);
        double t=v.lock*.7;
        p.serverLevel().sendParticles(ParticleTypes.CRIMSON_SPORE,at.x+.36*Math.cos(t),at.y+.4,at.z+.36*Math.sin(t),5,.05,.35,.05,0);
    }

    static void bell(ServerPlayer p, BlockPos pos) {
        var l=p.serverLevel();
        l.playSound(null,pos,SoundEvents.BELL_BLOCK,SoundSource.HOSTILE,2,.55f);
        for (Mob m:l.getEntitiesOfClass(Mob.class,new net.minecraft.world.phys.AABB(pos).inflate(24),
                m -> m instanceof Enemy && m.isAlive() && m.distanceToSqr(pos.getCenter())<=576)) {
            if (m instanceof GhostBloodEntities.Horror h && h.kind.person && !h.predator()) continue;
            m.setTarget(p);
        }
        GhostBloodEntities.pack(p,pos,MAW_BEAST,3);
    }

    static void offer(ServerPlayer p, BlockPos pos) {
        var l=p.serverLevel();
        if (!live(p) || !l.removeBlock(pos,false)) return;
        var pill=new ItemStack(HeartDemon.CLEAR_HEART_PILL.get());
        if (!p.addItem(pill)) p.drop(pill,false);
        if (ward(p) || BlockPos.betweenClosedStream(pos.offset(-3,-2,-3),pos.offset(3,2,3))
                .noneMatch(b -> l.getBlockState(b).is(EYE.get()))) return;
        BlockPos base=p.blockPosition();
        for (Direction dir:Direction.Plane.HORIZONTAL) for (int i=0;i<3;i++) {
            BlockPos wall=base.relative(dir).above(i);
            if (l.isEmptyBlock(wall) && l.isUnobstructed(CAGE.get().defaultBlockState(),wall,
                    net.minecraft.world.phys.shapes.CollisionContext.empty())) {
                l.setBlockAndUpdate(wall,CAGE.get().defaultBlockState());
                l.scheduleTick(wall,CAGE.get(),90);
            }
        }
        GhostBloodEntities.pack(p,pos,ASCETIC,2);
        GhostBloodEntities.pack(p,pos,CENTIPEDE,3);
    }
}
