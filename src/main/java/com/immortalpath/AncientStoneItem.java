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

final class AncientStoneItem extends Item {
    AncientStoneItem(){ super(new Item.Properties()); }
    @Override public InteractionResultHolder<ItemStack> use(Level l,Player p,InteractionHand hand) {
        var stack=p.getItemInHand(hand);
        if(l.dimension()!=PaleLotusDimension.LEVEL) return InteractionResultHolder.pass(stack);
        if(p instanceof ServerPlayer sp && !DeepSeaSystem.crush(sp,stack,p.isShiftKeyDown()))
            return InteractionResultHolder.fail(stack);
        return InteractionResultHolder.sidedSuccess(stack,l.isClientSide);
    }
}
