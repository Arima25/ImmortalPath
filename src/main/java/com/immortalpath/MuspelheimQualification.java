package com.immortalpath;

import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.*;
import net.minecraft.server.level.*;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import static com.immortalpath.MuspelheimBlocks.*;

final class MuspelheimQualification {
    enum Band { PATROL, LORD, REGENT }
    static Band band(int roll) { return roll<65?Band.PATROL:roll<95?Band.LORD:Band.REGENT; }
    static boolean here(Player p) { return p.level().dimension()==MuspelheimDimension.LEVEL; }
    static boolean grudge(Player p) { return ImmortalShores.marked(p); }
    static final ResourceKey<DamageType> HEAT=ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath("immortalpath","primordial_heat"));
    static void burn(ServerLevel l,LivingEntity e,float amount) {
        e.hurt(new DamageSource(l.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(HEAT)),amount);
    }
    static void bind(ServerPlayer p,BlockPos pos) {
        if(!here(p)) return;
        for(Direction d:Direction.Plane.HORIZONTAL) {
            BlockPos at=pos.relative(d);
            for(int j=0;j<6;j++,at=at.below()) {
                var ground=p.level().getBlockState(at.below());
                if(ground.isCollisionShapeFullBlock(p.level(),at.below()) && p.level().isEmptyBlock(at)
                        && p.level().isEmptyBlock(at.above()) && !ground.is(MAGMA.get())) {
                    p.setRespawnPosition(MuspelheimDimension.LEVEL,at,p.getYRot(),true,true);
                    p.displayClientMessage(Component.translatable("solar.immortalpath.beacon",at.getX(),at.getY(),at.getZ()),true);
                    ImmortalSounds.SOLAR_GATE.play(p);
                    return;
                }
            }
        }
    }
    static boolean near(Player p,net.minecraft.world.level.block.Block b,int range) {
        BlockPos at=p.blockPosition();
        for(BlockPos spot:BlockPos.betweenClosed(at.offset(-range,-3,-range),at.offset(range,4,range)))
            if(p.level().isLoaded(spot) && p.level().getBlockState(spot).is(b)) return true;
        return false;
    }
    static boolean cooling(ServerPlayer p) {
        var l=p.serverLevel();
        return p.isInWater() || near(p,STEAM.get(),3) || !l.canSeeSky(p.blockPosition().above())
                && (near(p,BRONZE.get(),4) || near(p,GLASS.get(),4));
    }
    static int resistance(ServerPlayer p) {
        Cultivation c=Cultivation.of(p);
        var chest=p.getItemBySlot(EquipmentSlot.CHEST);
        int protection=c.root==3?2:0;
        if(chest.is(MAIL.get()) || chest.is(BodyRefinement.MAIL.get())) protection+=3;
        if(TeaDao.has(c,TeaDao.Tea.PLUM) || TeaDao.has(c,TeaDao.Tea.MIRROR) || TeaDao.has(c,TeaDao.Tea.STILLWATER)) protection+=4;
        if(p.hasEffect(MobEffects.FIRE_RESISTANCE) || p.isFreezing()) protection+=2;
        if(Formations.covers(p.serverLevel(),p.position()) || near(p,WARD.get(),5)) protection+=5;
        if(p.getInventory().contains(CROWN.toStack())) protection+=3;
        return protection;
    }
    static int regen(Player p,int base,boolean meditate) {
        if(!here(p)) return base;
        var c=Cultivation.of(p);
        if(meditate && (c.root==1 || c.root==4) && near(p,BRAZIER.get(),5)) base+=Math.max(2,base/5);
        return Math.max(0,base*(100-c.solarHeat/2)/100);
    }
    static void pressure(ServerPlayer p) {
        var c=Cultivation.of(p);
        boolean relief=cooling(p),domain=c.domainTicks>0;
        int rise=p.getY()<120?3:2, guard=resistance(p);
        if(domain) {
            c.energy=Math.max(0,c.energy-c.realm().regen-18);
            c.domainTicks=Math.max(0,c.domainTicks-20);
            guard/=3;
            rise+=10;
        }
        int change=relief && !domain?-18:rise-guard;
        c.solarHeat=Math.clamp(c.solarHeat+change,0,100);
        if(c.solarHeat>=60 && change>0 && p.tickCount%60==0)
            burn(p.serverLevel(),p,1+(c.solarHeat-60)/20);
        if(relief) p.serverLevel().sendParticles(ParticleTypes.CLOUD,p.getX(),p.getY()+.25,p.getZ(),3,.8,.16,.8,.04);
        Network.sync(p);
    }
    @SubscribeEvent public static void tick(PlayerTickEvent.Post e) {
        if(!(e.getEntity() instanceof ServerPlayer p) || p.tickCount%20!=0) return;
        var c=Cultivation.of(p);
        if(!here(p)) {
            if(c.solarHeat!=0 || c.domainTicks!=0) { c.solarHeat=c.domainTicks=0; Network.sync(p); }
            return;
        }
        if(p.isSpectator() || p.isCreative()) return;
        pressure(p);
        MuspelheimCastle.visit(p);
        if(p.tickCount%120==0) MuspelheimEntities.patrol(p);
    }
    @SubscribeEvent public static void blade(LivingIncomingDamageEvent e) {
        if(e.getEntity().level().isClientSide || !(e.getSource().getDirectEntity() instanceof Player p)
                || !p.getMainHandItem().is(BLADE.get()) || e.getSource().is(AzureTiger.SEVERING)) return;
        e.getEntity().igniteForSeconds(5);
        MortalWares.strain(e.getEntity(),18);
        if(Cultivation.of(p).root==4) e.setAmount(e.getAmount()*1.15f);
    }
}
