package com.immortalpath;

import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import static com.immortalpath.MuspelheimBlocks.*;
import static com.immortalpath.MuspelheimEntities.*;
import static com.immortalpath.MuspelheimLandmarks.*;

/** One succession per world. Only a native, appointed Child can open a gate. */
final class MuspelheimCastle extends SavedData {
    static final String ID="muspelheim_castle";
    int next=10;
    private static MuspelheimCastle load(CompoundTag tag,HolderLookup.Provider lookup) {
        var data=new MuspelheimCastle();
        data.next=Math.clamp(tag.getInt("next"),0,10);
        return data;
    }
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider lookup) {
        tag.putInt("next",next);
        return tag;
    }
    static MuspelheimCastle of(ServerLevel l) {
        return l.getDataStorage().computeIfAbsent(new Factory<>(MuspelheimCastle::new,MuspelheimCastle::load,null),ID);
    }
    boolean defeat(int rank) {
        if(next!=rank || rank<1) return false;
        next--; setDirty();
        return true;
    }
    static void fallen(Fireborn kin) {
        if(!kin.appointed || !(kin.level() instanceof ServerLevel l) || l.dimension()!=MuspelheimDimension.LEVEL) return;
        int rank=kin.kind.rank;
        if(!of(l).defeat(rank)) return;
        light(l,rank);
        for(ServerPlayer p:l.players()) if(p.distanceToSqr(kin)<128*128)
            p.displayClientMessage(Component.translatable("solar.immortalpath."+(rank==1?"victory":"unsealed"),rank-1).withColor(0xffcd63),false);
        ImmortalSounds.SOLAR_GATE.play(kin);
    }
    static void light(ServerLevel l,int i) {
        BlockPos pos=seal(i);
        if(l.isLoaded(pos) && l.getBlockState(pos).is(SEAL.get())) l.setBlockAndUpdate(pos,OPEN.get().defaultBlockState());
    }
    static void touch(ServerPlayer p,BlockPos pos) {
        if(!MuspelheimQualification.here(p)) return;
        ServerLevel l=p.serverLevel();
        int current=of(l).next;
        for(int i=1;i<=10;i++) if(seal(i).equals(pos)) {
            if(i<=current) {
                p.displayClientMessage(Component.translatable("solar.immortalpath.locked",current).withColor(0xffab48),true);
                if(i==current) visit(p);
                return;
            }
            BlockPos dest=i==1?MuspelheimDimension.ARRIVAL:COURT[i-1].offset(0,1,8);
            for(int dx:new int[]{0,2,-2,3,-3}) {
                var q=dest.offset(dx,0,0);
                if(!l.isEmptyBlock(q) || !l.isEmptyBlock(q.above()) || !l.getBlockState(q.below()).blocksMotion()) continue;
                p.teleportTo(l,q.getX()+.5,q.getY(),q.getZ()+.5,180,0);
                p.fallDistance=0;
                ImmortalSounds.SOLAR_GATE.play(p);
                return;
            }
            p.displayClientMessage(Component.translatable("solar.immortalpath.obstructed"),true);
        }
    }
    static void visit(ServerPlayer p) {
        var l=p.serverLevel();
        if(!MuspelheimQualification.here(p) || l.getDifficulty()==Difficulty.PEACEFUL
                || !l.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)) return;
        BlockPos at=p.blockPosition();
        if(MuspelheimDimension.radius(at.getX(),at.getZ())>128) return;
        int next=of(l).next;
        for(int i=1;i<=10;i++) {
            var home=COURT[i];
            if(home.distSqr(at)>25*25 || Math.abs(at.getY()-home.getY())>12) continue;
            if(i>next) light(l,i);
            if(i!=next || p.isCreative()) continue;
            var active=l.getEntitiesOfClass(Fireborn.class,new AABB(home).inflate(54),k->k.isAlive() && k.appointed && k.kind.rank==next);
            if(!active.isEmpty()) return;
            var boss=spawn(l,Kind.child(i),guard(i),true);
            if(boss!=null) {
                boss.awaken(p);
                if(i==7) boss.mount();
            }
            return;
        }
        for(int i=0;i<WINGS.length;i++) {
            var wing=WINGS[i];
            if(wing.distSqr(at)>22*22 || Math.abs(at.getY()-wing.getY())>10) continue;
            Kind envoy=Kind.values()[Kind.TALOS.ordinal()+i];
            if(l.getEntitiesOfClass(Fireborn.class,new AABB(wing).inflate(40),k->k.kind==envoy).isEmpty()
                    && p.tickCount%200==0) spawn(l,envoy,wing.above(),true);
        }
    }
}
