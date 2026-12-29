package com.immortalpath;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * The Hollow Edge: far more killing force for a mortal, at the price of never awakening while it is held.
 * It can be dispersed at a Spirit Stele for half of all training. Like the body, it is lost on regression.
 */
public class HollowEdge {
    public static final float POWER = 1.4f;
    /** Prey at or below this share of its health is finished off. */
    public static final float SEVER_AT = 0.2f;
    /** Anything sturdier than this is too great to be severed outright. */
    private static final float SEVER_LIMIT = 200;
    private static final int CONFIRM_TICKS = 200;

    public static final DeferredItem<Item> SHARD = SectContent.ITEMS.register("hollow_edge_shard", ShardItem::new);

    /** Loading this class registers the shard. */
    static void register() {
    }

    /**
     * Takes the edge into the body. The first attempt only warns; a second within ten seconds goes through.
     * Returns true once the edge is taken.
     */
    static boolean absorb(Player player) {
        Cultivation c = Cultivation.of(player);
        if (c.edge || c.awakened) {
            say(player, c.edge ? "edge_held" : "edge_too_late");
            return false;
        }
        long now = player.level().getGameTime();
        if (now > c.edgeWarnedUntil) {
            c.edgeWarnedUntil = now + CONFIRM_TICKS;
            say(player, "edge_warning");
            return false;
        }
        c.edgeWarnedUntil = 0;
        c.edge = true;
        say(player, "edge_taken");
        flourish(player, 0.5f);
        Network.sync(player);
        return true;
    }

    /** Lets the edge go. Half of all training goes with it. */
    static boolean disperse(Player player) {
        Cultivation c = Cultivation.of(player);
        if (!c.edge) return false;
        c.edge = false;
        c.training /= 2;
        say(player, "edge_dispersed");
        flourish(player, 1.4f);
        Network.sync(player);
        return true;
    }

    private static void say(Player player, String key) {
        player.displayClientMessage(Component.translatable("msg.immortalpath." + key), false);
    }

    private static void flourish(Player player, float pitch) {
        if (player.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.SOUL, player.getX(), player.getY() + 1, player.getZ(), 30, 0.4, 0.6, 0.4, 0.05);
            level.playSound(null, player.blockPosition(), SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(),
                    SoundSource.PLAYERS, 1f, pitch);
        }
    }

    @SubscribeEvent
    public static void onDamage(LivingIncomingDamageEvent event) {
        if (!(event.getSource().getEntity() instanceof Player player) || player.level().isClientSide) return;
        LivingEntity target = event.getEntity();
        if (target == player || !Cultivation.of(player).edge) return;
        boolean severed = !(target instanceof Player) && target.getMaxHealth() <= SEVER_LIMIT
                && target.getHealth() <= target.getMaxHealth() * SEVER_AT;
        event.setAmount(severed ? target.getMaxHealth() * 10 : event.getAmount() * POWER);
    }

    public static class ShardItem extends Item {
        public ShardItem() {
            super(new Item.Properties().stacksTo(1).fireResistant());
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (!level.isClientSide && absorb(player)) stack.consume(1, player);
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
    }
}
