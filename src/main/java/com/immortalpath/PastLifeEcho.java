package com.immortalpath;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

import java.util.Locale;

/** What earlier lives leave behind: a stele beside each grave, and great foes who half remember a face. */
public class PastLifeEcho {
    /** Saved as bits, so only ever add at the end. */
    public enum Boss {
        LOOM, THUNDER, GHOST, SURUHTRA;

        Component line() {
            return Component.translatable("echo.immortalpath." + name().toLowerCase(Locale.ROOT));
        }

        static Boss of(Entity entity) {
            if (entity instanceof AzureTiger) return LOOM;
            if (entity instanceof ThunderLord) return THUNDER;
            if (entity instanceof GhostDevil) return GHOST;
            return entity instanceof Suruhtra ? SURUHTRA : null;
        }
    }

    /**
     * A player and a great foe have found each other. If this soul met it in an earlier life, or was ever killed by
     * it, it says so, once. True when it spoke.
     */
    static boolean meet(Entity foe, Player player) {
        Boss boss = Boss.of(foe);
        if (boss == null || player.level().isClientSide) return false;
        StoryArc.State story = Cultivation.of(player).story;
        int bit = 1 << boss.ordinal();
        story.met |= bit;
        String said = "immortalpath_echo_" + player.getUUID();
        if (((story.remembered | story.slain) & bit) == 0 || foe.getPersistentData().getBoolean(said)) return false;
        foe.getPersistentData().putBoolean(said, true);
        player.displayClientMessage(boss.line().copy().withStyle(ChatFormatting.ITALIC, ChatFormatting.LIGHT_PURPLE), false);
        return true;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onTarget(LivingChangeTargetEvent event) {
        if (event.getNewAboutToBeSetTarget() instanceof Player player) meet(event.getEntity(), player);
    }

    /** A blow either way is a meeting too. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBlow(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof Player player) meet(event.getSource().getEntity(), player);
        else if (event.getSource().getEntity() instanceof Player player) meet(event.getEntity(), player);
    }

    /** Runs last, so that a death something else prevented leaves nothing behind. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Player player) || !(player.level() instanceof ServerLevel level)) return;
        Cultivation c = Cultivation.of(player);
        Entity killer = event.getSource().getEntity();
        Boss boss = killer == null ? null : Boss.of(killer);
        if (boss != null) c.story.slain |= 1 << boss.ordinal();
        if (!level.getGameRules().getBoolean(Regression.RULE)) return;
        raise(AscensionPassage.resting(level), AscensionPassage.restingPlace(player), c, killer instanceof LivingEntity ? killer.getDisplayName() : null);
    }

    /** Sets a stele beside the spot, leaving the spot itself to the grave. Null if there is nowhere to stand one. */
    static BlockPos raise(ServerLevel level, BlockPos death, Cultivation c, Component killer) {
        for (BlockPos pos : BlockPos.withinManhattan(death, 3, 2, 3)) {
            if (pos.getX() == death.getX() && pos.getZ() == death.getZ()) continue;
            if (level.isOutsideBuildHeight(pos) || !level.getBlockState(pos).isAir()
                    || !level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)) continue;
            level.setBlockAndUpdate(pos, LoreSites.PAST_LIFE.get().defaultBlockState());
            if (level.getBlockEntity(pos) instanceof SteleEntity stele) {
                stele.realm = c.rank();
                stele.sect = c.social.sect;
                stele.killer = killer == null ? "" : Component.Serializer.toJson(killer, level.registryAccess());
                stele.setChanged();
            }
            return pos.immutable();
        }
        return null;
    }

    static Component epitaph(SteleEntity stele, HolderLookup.Provider registries) {
        Component realm = Component.translatable("rank.immortalpath." + RealmTier.of(stele.realm).key);
        Component killer = stele.killer.isEmpty() ? Component.translatable("epitaph.immortalpath.the_world")
                : Component.Serializer.fromJson(stele.killer, registries);
        return stele.sect.isEmpty()
                ? Component.translatable("epitaph.immortalpath.rogue", realm, killer)
                : Component.translatable("epitaph.immortalpath.sect", realm, SectReputation.name(stele.sect), killer);
    }

    public static class SteleBlock extends Block implements EntityBlock {
        private static final VoxelShape SHAPE = Block.box(4, 0, 6, 12, 13, 10);

        public SteleBlock(Properties properties) {
            super(properties);
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new SteleEntity(pos, state);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPE;
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                                   BlockHitResult hit) {
            if (!level.isClientSide && level.getBlockEntity(pos) instanceof SteleEntity stele) {
                LoreSites.show(player, Component.translatable("epitaph.immortalpath.title"),
                        epitaph(stele, level.registryAccess()));
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
    }

    public static class SteleEntity extends BlockEntity {
        int realm;
        String sect = "";
        /** The killer's name as component JSON; empty for the world itself. */
        String killer = "";

        public SteleEntity(BlockPos pos, BlockState state) {
            super(LoreSites.PAST_LIFE_ENTITY.get(), pos, state);
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            tag.putInt("realm", realm);
            tag.putString("sect", sect);
            tag.putString("killer", killer);
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            realm = tag.getInt("realm");
            sect = tag.getString("sect");
            killer = tag.getString("killer");
        }
    }
}
