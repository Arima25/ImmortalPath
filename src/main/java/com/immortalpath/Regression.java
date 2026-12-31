package com.immortalpath;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Collection;
import java.util.UUID;

/**
 * Death sends a cultivator back to the start of the road with their arts intact,
 * and leaves a grave holding what the last life carried.
 * Turn it off with {@code /gamerule immortalpathRegression false}.
 */
public class Regression {
    public static final GameRules.Key<GameRules.BooleanValue> RULE = GameRules.register(
            "immortalpathRegression", GameRules.Category.PLAYER, GameRules.BooleanValue.create(true));

    public static final DeferredBlock<GraveBlock> GRAVE = SectContent.BLOCKS.registerBlock("past_life_grave", GraveBlock::new,
            BlockBehaviour.Properties.of().strength(-1f, 3600000f).sound(SoundType.STONE).noOcclusion().forceSolidOn()
                    .noLootTable().pushReaction(PushReaction.BLOCK).lightLevel(s -> 7));

    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ImmortalPath.MODID);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GraveEntity>> GRAVE_ENTITY =
            BLOCK_ENTITIES.register("past_life_grave",
                    () -> BlockEntityType.Builder.of(GraveEntity::new, GRAVE.get()).build(null));

    static void register(IEventBus modBus) {
        BLOCK_ENTITIES.register(modBus);
    }

    /** Runs last, so that keepInventory and other mods have had their say about the drops. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof Player player) || !(player.level() instanceof ServerLevel died)
                || !died.getGameRules().getBoolean(RULE) || event.getDrops().isEmpty()) return;
        ServerLevel level = AscensionPassage.resting(died);
        BlockPos pos = bury(level, player, event.getDrops());
        if (pos == null) return; // nowhere to dig: the items drop as usual
        Cultivation.of(player).grave = GlobalPos.of(level.dimension(), pos);
        event.setCanceled(true);
    }

    private static BlockPos bury(ServerLevel level, Player player, Collection<ItemEntity> drops) {
        BlockPos death = AscensionPassage.restingPlace(player);
        // a death in the void still leaves a grave within reach of the world
        BlockPos start = death.atY(Math.max(level.getMinBuildHeight() + 1,
                Math.min(level.getMaxBuildHeight() - 2, death.getY())));
        for (BlockPos pos : BlockPos.withinManhattan(start, 4, 8, 4)) {
            if (level.isOutsideBuildHeight(pos) || !level.getBlockState(pos).canBeReplaced()) continue;
            if (!level.setBlockAndUpdate(pos, GRAVE.get().defaultBlockState())
                    || !(level.getBlockEntity(pos) instanceof GraveEntity grave)) continue;
            grave.fill(player.getUUID(), drops);
            return pos.immutable();
        }
        return null;
    }

    /** Must run after NeoForge copies the old data across, or the copy overwrites the new life. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onClone(PlayerEvent.Clone event) {
        if (!event.isWasDeath() || !event.getEntity().level().getGameRules().getBoolean(RULE)) return;
        Cultivation next = Cultivation.of(event.getOriginal()).regressed();
        next.energy = next.maxEnergy();
        event.getEntity().setData(Cultivation.TYPE, next);
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Cultivation c = Cultivation.of(player);
        if (!c.justRegressed) return;
        c.justRegressed = false;
        player.displayClientMessage(Component.translatable("msg.immortalpath.regressed", c.regressions + 1), false);
        if (c.grave != null) {
            BlockPos at = c.grave.pos();
            player.displayClientMessage(Component.translatable("msg.immortalpath.grave_at",
                    at.getX(), at.getY(), at.getZ(), c.grave.dimension().location().getPath()), false);
            c.grave = null;
        }
        Network.sync(player);
    }

    public static class GraveBlock extends Block implements EntityBlock {
        private static final VoxelShape SHAPE = Shapes.or(Block.box(2, 0, 4, 14, 3, 12), Block.box(3, 3, 6, 13, 15, 10));

        public GraveBlock(Properties properties) {
            super(properties);
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new GraveEntity(pos, state);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPE;
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (!level.isClientSide) reclaim(level, pos, player);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        /** Hands the grave's contents back to its owner (or a creative player). */
        public static boolean reclaim(Level level, BlockPos pos, Player player) {
            if (!(level.getBlockEntity(pos) instanceof GraveEntity grave)) return false;
            if (!player.getUUID().equals(grave.owner) && !player.isCreative()) {
                player.displayClientMessage(Component.translatable("msg.immortalpath.grave_not_yours"), true);
                return false;
            }
            for (ItemStack stack : grave.items) {
                if (stack.isEmpty()) continue;
                EquipmentSlot slot = player.getEquipmentSlotForItem(stack);
                if (slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR && player.getItemBySlot(slot).isEmpty()) {
                    player.setItemSlot(slot, stack);
                } else if (!player.getInventory().add(stack)) {
                    player.drop(stack, false);
                }
            }
            grave.items.clear();
            level.removeBlock(pos, false);
            level.playSound(null, pos, SoundEvents.SOUL_ESCAPE.value(), SoundSource.BLOCKS, 2f, 0.8f);
            if (level instanceof ServerLevel server) {
                server.sendParticles(ParticleTypes.SOUL, pos.getX() + 0.5, pos.getY() + 0.7, pos.getZ() + 0.5,
                        24, 0.3, 0.4, 0.3, 0.03);
            }
            return true;
        }

        /** A grave removed any other way spills what it holds. */
        @Override
        protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
            if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof GraveEntity grave) {
                Containers.dropContents(level, pos, grave.items);
            }
            super.onRemove(state, level, pos, newState, moved);
        }
    }

    public static class GraveEntity extends BlockEntity {
        public UUID owner;
        public NonNullList<ItemStack> items = NonNullList.create();

        public GraveEntity(BlockPos pos, BlockState state) {
            super(GRAVE_ENTITY.get(), pos, state);
        }

        void fill(UUID owner, Collection<ItemEntity> drops) {
            this.owner = owner;
            items = NonNullList.withSize(drops.size(), ItemStack.EMPTY);
            int i = 0;
            for (ItemEntity drop : drops) items.set(i++, drop.getItem().copy());
            setChanged();
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            if (owner != null) tag.putUUID("owner", owner);
            tag.putInt("size", items.size());
            ContainerHelper.saveAllItems(tag, items, registries);
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            owner = tag.hasUUID("owner") ? tag.getUUID("owner") : null;
            items = NonNullList.withSize(tag.getInt("size"), ItemStack.EMPTY);
            ContainerHelper.loadAllItems(tag, items, registries);
        }
    }
}
