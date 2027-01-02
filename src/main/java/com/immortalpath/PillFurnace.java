package com.immortalpath;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** A brazier that refines pills: slower than a crafting table, but it teaches more and may yield a pure grade. */
public class PillFurnace {
    public static final int REFINE_TICKS = 160;

    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ImmortalPath.MODID);

    public static final DeferredBlock<Brazier> BLOCK = SectContent.BLOCKS.registerBlock("pill_furnace", Brazier::new,
            BlockBehaviour.Properties.of().strength(2.5f).sound(SoundType.LANTERN).noOcclusion()
                    .lightLevel(s -> 8));
    static final DeferredBlock<Brazier> IMMORTAL = SectContent.BLOCKS.registerBlock("immortal_pill_furnace", Brazier::new,
            BlockBehaviour.Properties.of().strength(6,24).sound(SoundType.METAL).lightLevel(s -> 13));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<Furnace>> ENTITY = ENTITIES.register(
            "pill_furnace", () -> BlockEntityType.Builder.of(Furnace::new, BLOCK.get(), IMMORTAL.get()).build(null));

    static {
        SectContent.ITEMS.registerSimpleBlockItem(BLOCK);
        SectContent.ITEMS.registerSimpleBlockItem(IMMORTAL);
    }

    static void register(IEventBus modBus) {
        ENTITIES.register(modBus);
        modBus.addListener((RegisterCapabilitiesEvent event) -> event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK, ENTITY.get(), (furnace, side) ->
                        side == Direction.UP ? furnace.top : furnace.side));
    }

    private static boolean isFuel(ItemStack stack) {
        return stack.is(Items.COAL) || stack.is(Items.CHARCOAL) || stack.is(Items.BLAZE_POWDER);
    }

    public static class Brazier extends BaseEntityBlock {
        public static final com.mojang.serialization.MapCodec<Brazier> CODEC = simpleCodec(Brazier::new);

        public Brazier(Properties properties) {
            super(properties);
        }

        @Override
        protected com.mojang.serialization.MapCodec<Brazier> codec() {
            return CODEC;
        }

        @Override
        protected RenderShape getRenderShape(BlockState state) {
            return RenderShape.MODEL;
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new Furnace(pos, state);
        }

        @Override
        public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
            return level.isClientSide ? null
                    : createTickerHelper(type, ENTITY.get(), (l, p, s, furnace) -> furnace.tick((ServerLevel) l));
        }

        @Override
        protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                Player player, InteractionHand hand, BlockHitResult hit) {
            if (stack.isEmpty() || !(level.getBlockEntity(pos) instanceof Furnace furnace)) {
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            }
            if (!level.isClientSide) furnace.offer(player, stack);
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                BlockHitResult hit) {
            if (!level.isClientSide && level.getBlockEntity(pos) instanceof Furnace furnace) furnace.takeBack(player);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        @Override
        protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
            if (!state.is(next.getBlock()) && level.getBlockEntity(pos) instanceof Furnace furnace) {
                Containers.dropContents(level, pos, furnace.held);
            }
            super.onRemove(state, level, pos, next, moving);
        }
    }

    public static class Furnace extends BlockEntity {
        private static final int FUEL = 4, OUTPUT = 5;
        private final NonNullList<ItemStack> held = NonNullList.withSize(6, ItemStack.EMPTY);
        private final Ports top = new Ports(true), side = new Ports(false);
        private int left;
        private int[] batch = new int[0];
        private boolean dirty = true, automatic;
        private long pulseUntil;

        private class Ports extends ItemStackHandler {
            private final boolean above;

            Ports(boolean above) {
                super(held);
                this.above = above;
            }

            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                boolean fuel = isFuel(stack) && !(above && stack.is(Items.BLAZE_POWDER));
                return fuel ? slot == FUEL : slot < FUEL;
            }

            @Override
            public ItemStack extractItem(int slot, int amount, boolean simulate) {
                return slot == OUTPUT ? super.extractItem(slot, amount, simulate) : ItemStack.EMPTY;
            }

            @Override
            protected void onContentsChanged(int slot) {
                dirty = true;
                setChanged();
                if (slot == FUEL) notifyMeters();
            }
        }

        private void notifyMeters() {
            if (level instanceof ServerLevel server) server.updateNeighborsAt(worldPosition, getBlockState().getBlock());
        }

        int signal(boolean finishOnly) {
            if (level.getGameTime() < pulseUntil) return 15;
            if (finishOnly) return 0;
            if (refining()) return 1 + (REFINE_TICKS - left) * 13 / REFINE_TICKS;
            return (held.get(FUEL).getCount() * 14 + 63) / 64;
        }

        private UUID stoker;

        public Furnace(BlockPos pos, BlockState state) {
            super(ENTITY.get(), pos, state);
        }

        public boolean refining() {
            return left > 0;
        }

        /** A herb goes in; fuel lights the fire. */
        void offer(Player player, ItemStack stack) {
            if (refining()) {
                Progression.tell(player, "furnace_busy");
            } else if (isFuel(stack) && (!stack.is(Items.BLAZE_POWDER) || findBatch())) {
                if (!findBatch()) {
                    Progression.tell(player, "furnace_no_recipe");
                    return;
                }
                stack.consume(1, player);
                start(player.getUUID());
            } else {
                for (int i = 0; i < FUEL; i++) {
                    if (held.get(i).isEmpty()) {
                        held.set(i, stack.copyWithCount(1));
                        stack.consume(1, player);
                        level.playSound(null, worldPosition, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.4f, 0.7f);
                        break;
                    }
                }
            }
            dirty = true;
            setChanged();
        }

        void takeBack(Player player) {
            if (refining()) return;
            for (int i = 0; i < held.size(); i++) {
                if (!held.get(i).isEmpty()) player.getInventory().placeItemBackInInventory(held.get(i));
                held.set(i, ItemStack.EMPTY);
            }
            notifyMeters();
            setChanged();
        }

        private void start(UUID player) {
            stoker = player;
            automatic = player == null;
            Player brewer = player == null ? null : level.getPlayerByUUID(player);
            left = brewer != null && TeaDao.has(brewer, TeaDao.Tea.SPARK) ? REFINE_TICKS * 3 / 4 : REFINE_TICKS;
            level.playSound(null, worldPosition, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 0.6f, 0.8f);
            notifyMeters();
            setChanged();
        }

        // Match only when stock changes. Repeated ingredients may come from a single hopper stack.
        private boolean findBatch() {
            for (int skip=0;skip<FUEL;skip++) {
                batch = new int[3];
                for (int i=0;i<3;i++) batch[i]=i<skip?i:i+1;
                if (!BodyRefinement.refine(java.util.Arrays.stream(batch).mapToObj(held::get).toList()).isEmpty()) return true;
            }
            for (var recipe : level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
                var ingredients = recipe.value().getIngredients();
                if (ingredients.isEmpty() || ingredients.size() > 4
                        || Alchemy.worth(recipe.value().getResultItem(level.registryAccess())) == 0) continue;
                int[] used = new int[FUEL];
                batch = new int[ingredients.size()];
                int count = 0;
                for (var ingredient : ingredients) {
                    for (int i = 0; i < FUEL; i++) {
                        ItemStack stack = held.get(i);
                        if (used[i] < stack.getCount() && ingredient.test(stack)) {
                            used[i]++;
                            batch[count++] = i;
                            break;
                        }
                    }
                }
                if (count == batch.length && !result().isEmpty()) return true;
            }
            batch = new int[0];
            return false;
        }

        /** What the herbs inside would make at a crafting table, if it is alchemy at all. */
        private ItemStack result() {
            List<ItemStack> grid = new ArrayList<>(4);
            for (int slot : batch) grid.add(held.get(slot).copyWithCount(1));
            ItemStack blood = BodyRefinement.refine(grid);
            if (!blood.isEmpty()) return blood;
            while (grid.size() < 4) grid.add(ItemStack.EMPTY);
            CraftingInput input = CraftingInput.of(2, 2, grid);
            return level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level)
                    .map(recipe -> recipe.value().assemble(input, level.registryAccess()))
                    .filter(made -> Alchemy.worth(made) > 0).orElse(ItemStack.EMPTY);
        }

        void tick(ServerLevel level) {
            if (pulseUntil != 0 && level.getGameTime() >= pulseUntil) {
                pulseUntil = 0;
                notifyMeters();
            }
            if (left <= 0) {
                if (dirty) {
                    dirty = false;
                    if (!held.get(FUEL).isEmpty() && held.get(OUTPUT).isEmpty() && findBatch()) {
                        held.get(FUEL).shrink(1);
                        start(null);
                    }
                }
                return;
            }
            if (left % 10 == 0) {
                notifyMeters();
                setChanged();
            }
            if (left % 5 == 0) {
                double turn = left * 0.3;
                for (int i = 0; i < 3; i++) {
                    double angle = turn + i * Math.PI * 2 / 3;
                    level.sendParticles(ParticleTypes.SMALL_FLAME, worldPosition.getX() + 0.5 + Math.cos(angle) * 0.6,
                            worldPosition.getY() + 0.9, worldPosition.getZ() + 0.5 + Math.sin(angle) * 0.6, 1, 0, 0, 0, 0);
                }
                level.sendParticles(ParticleTypes.WHITE_SMOKE, worldPosition.getX() + 0.5, worldPosition.getY() + 1.1,
                        worldPosition.getZ() + 0.5, 1, 0.1, 0.05, 0.1, 0.01);
            }
            left = Math.max(0, left - MuspelheimBlocks.speed(level,worldPosition,getBlockState().is(IMMORTAL.get())));
            if (left > 0) return;
            ItemStack made = result();
            if (made.isEmpty()) {
                setChanged();
                notifyMeters();
                return;
            }
            boolean pureHerb = false;
            for (int slot : batch) {
                ItemStack ingredient = held.get(slot);
                pureHerb |= SpiritHerb.isPure(ingredient);
                ingredient.shrink(1);
            }
            batch = new int[0];
            Player player = stoker == null ? null : level.getPlayerByUUID(stoker);
            if (player != null) {
                reward(player, made, pureHerb ? 0 : level.random.nextInt(100));
                if (pureHerb) Alchemy.addXp(player, 3);
            } else if (pureHerb && made.getItem() instanceof Wild.PillItem) {
                purify(made);
            }
            if (automatic) held.set(OUTPUT, made);
            else Containers.dropItemStack(level, worldPosition.getX() + 0.5, worldPosition.getY() + 1,
                    worldPosition.getZ() + 0.5, made);
            pulseUntil = level.getGameTime() + 6;
            notifyMeters();
            dirty = true;
            level.playSound(null, worldPosition, SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 1f, 1.2f);
            setChanged();
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider provider) {
            super.saveAdditional(tag, provider);
            ContainerHelper.saveAllItems(tag, held, provider);
            tag.putInt("left", left);
            tag.putIntArray("batch", batch);
            tag.putBoolean("automatic", automatic);
            tag.putLong("pulseUntil", pulseUntil);
            if (stoker != null) tag.putUUID("stoker", stoker);
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider provider) {
            super.loadAdditional(tag, provider);
            held.clear();
            ContainerHelper.loadAllItems(tag, held, provider);
            left = tag.getInt("left");
            batch = tag.getIntArray("batch");
            if (left > 0 && batch.length == 0) {
                batch = java.util.stream.IntStream.range(0, FUEL).filter(i -> !held.get(i).isEmpty()).toArray();
            }
            automatic = tag.getBoolean("automatic");
            pulseUntil = tag.getLong("pulseUntil");
            stoker = tag.hasUUID("stoker") ? tag.getUUID("stoker") : null;
        }
    }

    /** A quarter more than the table teaches, and a chance of a pure grade that rises with skill. */
    static void reward(Player player, ItemStack made, int roll) {
        int chance = 10 + 4 * Alchemy.level(Cultivation.of(player));
        Alchemy.addXp(player, Alchemy.worth(made) * made.getCount() * 5 / 4);
        if (made.getItem() instanceof Wild.PillItem && roll < chance) {
            purify(made);
            Progression.tell(player, "pure_grade");
        }
    }

    static void purify(ItemStack pill) {
        CustomData.update(DataComponents.CUSTOM_DATA, pill, tag -> tag.putBoolean("ip_pure", true));
        pill.set(DataComponents.ITEM_NAME,
                Component.translatable("item.immortalpath.pure", pill.getItem().getDescription()));
    }

    static boolean pure(ItemStack pill) {
        return pill.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getBoolean("ip_pure");
    }
}
