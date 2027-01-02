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

import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import static com.immortalpath.PaleLotusBlocks.*;

final class DeepSeaSystem {
    static final class History {
        final ArrayDeque<Vec3> steps=new ArrayDeque<>();
        int strain, shine;
        void record(Vec3 pos){
            if(steps.isEmpty() || steps.getLast().distanceToSqr(pos)>.16){
                if(steps.size()==384) steps.removeFirst();
                steps.addLast(pos);
            }
        }
    }
    static final Map<Player,History> histories=new WeakHashMap<>();
    static History history(Player p){ return histories.computeIfAbsent(p,k->new History()); }
    static CompoundTag data(Player p){
        var n=p.getPersistentData();
        if(!n.contains(Player.PERSISTED_NBT_TAG)) n.put(Player.PERSISTED_NBT_TAG,new CompoundTag());
        return n.getCompound(Player.PERSISTED_NBT_TAG);
    }
    static void tell(Player p,String key,Object... args){
        p.displayClientMessage(Component.translatable("shore.immortalpath."+key,args),false);
    }
    static boolean proof(Player p,Cultivation c){
        return c.realm().ordinal()>=RealmTier.NIRVANA_SHATTERER.ordinal()
                || p.getInventory().contains(new ItemStack(StarGraveBlocks.RELIC.get()))
                || p.getInventory().contains(new ItemStack(MuspelheimBlocks.CROWN.get()));
    }
    static boolean admitted(Player p){ return admitted(p,Cultivation.of(p)); }
    static boolean admitted(Player p,Cultivation c){
        var path=DaoPath.of(c);
        return path==DaoPath.Path.HEART || path==DaoPath.Path.HEAVEN || proof(p,c);
    }
    static void arrive(ServerPlayer p){
        var n=data(p);
        boolean guest=!proof(p,Cultivation.of(p));
        n.putLong("LotusGuest",guest?p.level().getGameTime()+12000:0);
        if(!n.getBoolean("LotusGift")){
            p.getInventory().placeItemBackInInventory(new ItemStack(STONE.get(),guest?3:12));
            n.putBoolean("LotusGift",true);
        }
        if(guest) tell(p,"guest");
        histories.remove(p);
    }
    static int range(Player p,int base){
        return p.level().dimension()==PaleLotusDimension.LEVEL?underDome(DaoPath.of(Cultivation.of(p)),base):base;
    }
    static int underDome(DaoPath.Path path,int base){ return path==DaoPath.Path.HEAVEN?Math.round(base*.7f):base; }
    static void trace(ServerPlayer p,History h){
        Vec3 prev=null;
        for(Vec3 point:h.steps){
            if(point.distanceToSqr(p.position())<48*48){
                int count=prev==null?1:Math.min(6,1+(int)(prev.distanceTo(point)*3));
                for(int i=0;i<count;i++){
                    var a=prev==null?point:point.lerp(prev,i/(double)count);
                    p.serverLevel().sendParticles(p,i%2==0?ParticleTypes.END_ROD:ParticleTypes.WAX_ON,true,
                            a.x,a.y+.35,a.z,1,0,0,0,0);
                }
            }
            prev=point;
        }
    }
    static boolean crush(ServerPlayer p,ItemStack stack,boolean recall){
        var h=history(p);
        int cost=recall?10:1;
        if(!stack.is(STONE.get()) || stack.getCount()<cost || h.steps.isEmpty()){ tell(p,"no_path"); return false; }
        stack.shrink(cost);
        h.shine=140;
        trace(p,h);
        if(recall){ ImmortalSounds.RECALL.play(p); rescue(p,h); }
        return true;
    }
    static BlockPos safeDock(ServerLevel l,BlockPos dock){
        // A stripped island can be ten blocks below its original elevation.
        for(int depth=0;depth<=10;depth++) for(int x=0;x<=8;x++){
            var a=dock.offset((x%2==0?1:-1)*((x+1)/2),-depth,0);
            if(l.getBlockState(a.below()).is(JADE.get()) && l.isEmptyBlock(a) && l.isEmptyBlock(a.above())) return a;
        }
        if(l.dimension()==PaleLotusDimension.LEVEL) return new BlockPos(0,101,21);
        return dock;
    }
    static void rescue(ServerPlayer p,History h){
        var at=safeDock(p.serverLevel(),SeaDomainGenerator.dock(p.blockPosition()));
        p.teleportTo(at.getX()+.5,at.getY(),at.getZ()+.5);
        p.setDeltaMovement(Vec3.ZERO);
        p.fallDistance=0;
        p.setAirSupply(p.getMaxAirSupply());
        h.steps.clear(); h.strain=0;
    }
    static int debt(Player p){ return data(p).getInt("VeinDebt"); }
    static void charge(Player p,int count){
        data(p).putInt("VeinDebt",debt(p)+count*10);
        tell(p,"debt",debt(p));
    }
    @SubscribeEvent(priority=net.neoforged.bus.api.EventPriority.LOWEST)
    public static void mining(BlockEvent.BreakEvent e){
        if(!(e.getPlayer() instanceof ServerPlayer p) || p.level().dimension()!=PaleLotusDimension.LEVEL ||
                !e.getState().is(VEIN.get()) || p.isCreative()) return;
        charge(p,1);
        PaleLotusEntities.warden(p);
        var pos=e.getPos();
        var b=SeaDomainGenerator.at(pos.getX(),pos.getZ());
        int span=b.radius()>140?104:55;
        var center=pos.offset(-ShoreColumn.wrap(pos.getX()-b.x(),span),0,-ShoreColumn.wrap(pos.getZ()-b.z(),span));
        for(var a:BlockPos.betweenClosed(center.offset(-1,0,-1),center.offset(1,0,1)))
            if(!a.equals(pos) && p.level().getBlockState(a).is(VEIN.get())) return;
        if(center.getY()==94 && !SeaDomainGenerator.land(center.getX(),center.getZ())) sinking.computeIfAbsent(p.serverLevel(),k->new HashMap<>()).put(center.immutable(),0);
    }
    static final Map<ServerLevel,Map<BlockPos,Integer>> sinking=new WeakHashMap<>();
    @SubscribeEvent
    public static void sink(net.neoforged.neoforge.event.tick.LevelTickEvent.Post e){
        if(!(e.getLevel() instanceof ServerLevel l) || l.getGameTime()%2!=0 || !sinking.containsKey(l)) return;
        var it=sinking.get(l).entrySet().iterator();
        while(it.hasNext()){
            var entry=it.next();
            var c=entry.getKey();
            if(!l.hasChunksAt(c.offset(-12,0,-12),c.offset(12,0,12))) continue;
            int phase=entry.getValue();
            for(int i=0;i<25;i++){
                int x=phase%25-12,z=i-12;
                if(Math.hypot(x,z)>14) continue;
                var base=c.offset(x,-phase/25,z);
                for(int y=0;y<=34;y++){
                    var a=base.above(y);
                    var s=l.getBlockState(a);
                    if(!(s.is(Blocks.CALCITE)||s.is(JADE.get())||s.is(TILE.get())||s.is(PANE.get())||s.is(LANTERN.get())||s.is(POOL.get()))) continue;
                    if(!l.getBlockState(a.below()).canBeReplaced()) continue;
                    l.setBlock(a.below(),s,2); l.setBlock(a,Blocks.AIR.defaultBlockState(),2);
                }
            }
            l.sendParticles(ParticleTypes.CLOUD,c.getX(),100-phase/25,c.getZ(),14,7,1,7,.05);
            if(phase==249) it.remove(); else entry.setValue(phase+1);
        }
    }
    @SubscribeEvent
    public static void touch(PlayerInteractEvent.RightClickBlock e){
        if(e.getHand()!=InteractionHand.MAIN_HAND || !(e.getEntity() instanceof ServerPlayer p)) return;
        var a=e.getPos();
        var s=p.level().getBlockState(a);
        if(s.is(FRACTURE.get())) AncientForceSystem.attune(p,a);
        else if(s.is(StarGraveBlocks.PEDESTAL.get()) || s.is(StarGraveBlocks.STELE.get())) StarGraveQualification.open(p,a);
        else return;
        e.setCancellationResult(InteractionResult.SUCCESS); e.setCanceled(true);
    }
    @SubscribeEvent
    public static void tick(PlayerTickEvent.Post e){
        if(!(e.getEntity() instanceof ServerPlayer p) || p.isSpectator()) return;
        if(p.level().dimension()!=PaleLotusDimension.LEVEL){ histories.remove(p); return; }
        var l=p.serverLevel();
        var h=history(p);
        boolean deep=SeaDomainGenerator.deep(p.blockPosition());
        if(deep && p.tickCount%3==0) h.record(p.position());
        if(!deep && !h.steps.isEmpty() && p.onGround()){ h.steps.clear(); h.shine=0; }
        if(p.tickCount%20!=0) return;
        if(h.shine>0){ h.shine-=20; trace(p,h); }
        long end=data(p).getLong("LotusGuest");
        if(end>0 && l.getGameTime()>=end && !p.isCreative()){
            var fork=l.getServer().getLevel(RealmFork.LEVEL);
            if(fork!=null){
                Vec3 a=RealmFork.LANDING;
                p.teleportTo(fork,a.x,a.y,a.z,180,0);
                tell(p,"expiry"); return;
            }
        }
        if(deep && !p.isCreative()){
            if(p.getY()<65){
                // Slow gastric current carries swimmers toward the continental heart.
                var flow=new Vec3(-p.getX(),0,-p.getZ()).normalize().scale(.048);
                p.push(flow.x,.018*Math.sin(l.getGameTime()*.05),flow.z);p.hurtMarked=true;
            }
            if(p.getInventory().contains(new ItemStack(STONE.get()))){
                h.strain=0;
                p.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING,65,0,false,false));
            } else {
                if(++h.strain==1) tell(p,"distortion");
                if(h.strain%3==0) p.addEffect(new MobEffectInstance(MobEffects.CONFUSION,100));
                if(h.strain>=9){ rescue(p,h); return; }
                p.push(Math.sin(h.strain)*.85,.12,Math.cos(h.strain)*.85); p.hurtMarked=true;
            }
        } else h.strain=0;
        AncientForceSystem.visit(p);
        PaleLotusEntities.populate(p,deep);
    }
}
