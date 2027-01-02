package com.immortalpath;

import com.immortalpath.TeaDao.Grade;
import com.immortalpath.TeaDao.Pot;
import com.immortalpath.TeaDao.Tea;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class TeaStoveBlock extends Block implements EntityBlock {
    static final int STEEP = 140, GRACE = 60;
    static final DeferredBlock<TeaStoveBlock> STOVE = SectContent.BLOCKS.registerBlock("tea_stove", TeaStoveBlock::new,
            BlockBehaviour.Properties.of().strength(1.5f).sound(SoundType.DECORATED_POT).noOcclusion()
                    .lightLevel(s -> s.getValue(BlockStateProperties.LIT) ? 8 : 0));
    static final DeferredBlock<TeaSetBlock> TABLE = SectContent.BLOCKS.registerBlock("low_tea_table", TeaSetBlock::new,
            BlockBehaviour.Properties.of().strength(1.5f).sound(SoundType.WOOD).noOcclusion());
    static final DeferredItem<Item> POT = SectContent.ITEMS.registerSimpleItem("steeped_teapot", new Item.Properties().stacksTo(1));
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ImmortalPath.MODID);
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<Kettle>> KETTLE = ENTITIES.register(
            "tea_stove", () -> BlockEntityType.Builder.of(Kettle::new, STOVE.get()).build(null));
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TeaSetBlock.Service>> SERVICE = ENTITIES.register(
            "low_tea_table", () -> BlockEntityType.Builder.of(TeaSetBlock.Service::new, TABLE.get()).build(null));

    static void register(IEventBus bus) {
        ENTITIES.register(bus);
        SectContent.ITEMS.registerSimpleBlockItem(STOVE);
        SectContent.ITEMS.registerSimpleBlockItem(TABLE);
        // Holding a block item while sneaking normally bypasses useItemOn.
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickBlock event) -> {
            if (event.getEntity().isShiftKeyDown() && event.getLevel().getBlockState(event.getPos()).is(STOVE.get())
                    && (TeaDao.focus(event.getItemStack()) != null || event.getItemStack().is(SectReputation.SPIRIT_STONE.get()))) event.setUseBlock(TriState.TRUE);
        });
    }

    TeaStoveBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(BlockStateProperties.LIT, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(BlockStateProperties.LIT);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return box(2, 0, 2, 14, 15, 14);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new Kettle(pos, state);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        if (stack.isEmpty()) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (level instanceof ServerLevel && level.getBlockEntity(pos) instanceof Kettle kettle) {
            if (player.isShiftKeyDown() && kettle.running()) kettle.channel(player, stack);
            else kettle.offer(player, stack);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel server && level.getBlockEntity(pos) instanceof Kettle kettle) {
            if (kettle.pot != null && !kettle.running()) kettle.collect(player);
            else if (!kettle.running() && player.isShiftKeyDown()) kettle.empty(server);
            else if (!kettle.running()) kettle.start(player);
            else if (player.isShiftKeyDown()) kettle.channel(player, ItemStack.EMPTY);
            else player.displayClientMessage(Component.translatable("msg.immortalpath.tea_progress", kettle.elapsed * 100 / STEEP), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (level.getBlockEntity(pos) instanceof Kettle kettle) kettle.step(level);
    }

    @Override
    protected void neighborChanged(BlockState s, Level level, BlockPos pos, Block block, BlockPos from, boolean moved) {
        if (level instanceof ServerLevel server && level.getBlockEntity(pos) instanceof Kettle kettle
                && kettle.pot != null && kettle.balanced && !kettle.running()) {
            int heat = QiSignal.input(server, pos, false);
            if (heat < 1 || heat > 5) {
                kettle.balanced = false;
                kettle.setChanged();
                level.scheduleTick(pos, this, 5);
            }
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        if (!next.is(this) && level instanceof ServerLevel server && level.getBlockEntity(pos) instanceof Kettle kettle) {
            if (kettle.pot == null) kettle.empty(server);
            else if (!kettle.running()) popResource(level, pos, filled(kettle.pot));
        }
        super.onRemove(state, level, pos, next, moved);
    }

    static ItemStack filled(Pot pot) {
        ItemStack stack = POT.toStack();
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> write(tag, pot));
        stack.set(DataComponents.ITEM_NAME, pot.label());
        return stack;
    }

    static void write(CompoundTag tag, Pot pot) {
        if (pot == null) return;
        tag.putString("blend", pot.tea().name());
        tag.putString("grade", pot.grade().name());
    }

    static Pot read(CompoundTag tag) {
        if (!tag.contains("blend")) return null;
        try {
            return new Pot(Tea.valueOf(tag.getString("blend")), Grade.valueOf(tag.getString("grade")));
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }

    static final class Kettle extends BlockEntity {
        // Leaf followed by two optional additions. Water and charcoal are single-use.
        private final NonNullList<ItemStack> ingredients = NonNullList.withSize(3, ItemStack.EMPTY);
        private boolean water, spring, charcoal, infused, balanced;
        private int elapsed;
        private UUID brewer;
        Pot pot;

        Kettle(BlockPos pos, BlockState state) {
            super(KETTLE.get(), pos, state);
        }

        boolean running() {
            return pot != null && elapsed < STEEP;
        }

        int signal() {
            if (pot == null) return 0;
            if (!running()) return pot.successful() ? 15 : 0;
            return Math.min(14, elapsed * 15 / STEEP);
        }

        private boolean flowing() {
            for (Direction direction : Direction.values()) {
                BlockPos at = worldPosition.relative(direction);
                if (!level.isLoaded(at) || !level.getBlockState(at).is(CourtyardBlocks.AQUEDUCT.get())) continue;
                for (Direction side : Direction.values()) {
                    BlockPos source = at.relative(side);
                    if (level.isLoaded(source) && level.getFluidState(source).is(FluidTags.WATER)) return true;
                }
            }
            return false;
        }

        void offer(Player player, ItemStack stack) {
            if (pot != null) {
                Progression.tell(player, "tea_busy");
                return;
            }
            boolean bottled = stack.is(Items.POTION)
                    && stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY).is(Potions.WATER);
            if (!water && (stack.is(Items.WATER_BUCKET) || stack.is(MortalFarming.SPRING.get()) || bottled)) {
                water = true;
                spring = stack.is(MortalFarming.SPRING.get());
                ItemStack vessel = spring ? MortalFarming.FLASK.toStack() : new ItemStack(bottled ? Items.GLASS_BOTTLE : Items.BUCKET);
                stack.consume(1, player);
                if (!player.getAbilities().instabuild) player.getInventory().placeItemBackInInventory(vessel);
            } else if (!charcoal && stack.is(Items.CHARCOAL)) {
                charcoal = true;
                stack.consume(1, player);
            } else {
                int slot = stack.is(MortalFarming.LEAF.get().asItem()) ? 0 : ingredients.get(1).isEmpty() ? 1 : 2;
                if (!ingredients.get(slot).isEmpty() || slot > 0 && !additive(stack)) {
                    Progression.tell(player, "tea_need");
                    return;
                }
                ingredients.set(slot, stack.copyWithCount(1));
                stack.consume(1, player);
            }
            setChanged();
            level.playSound(null, worldPosition, SoundEvents.BOTTLE_FILL, SoundSource.BLOCKS, 0.4f, 1.3f);
            Progression.tell(player, "tea_accept");
        }

        private static boolean additive(ItemStack stack) {
            return stack.is(MuspelheimBlocks.LOTUS.get().asItem()) || stack.is(MuspelheimBlocks.HERB.get().asItem()) || stack.is(BeastStarBlocks.SAP.get()) || TeaDao.element(stack) != null || stack.is(MortalFarming.RICE.get()) || stack.is(MortalFarming.ASH.get())
                    || stack.is(Items.BONE_MEAL) || stack.is(Items.AMETHYST_SHARD) || stack.is(HeartDemon.CLEAR_HEART_PILL.get())
                    || stack.is(MortalWares.LOTUS_DEW.get()) || stack.is(SectReputation.SPIRIT_STONE.get());
        }

        void empty(ServerLevel server) {
            Containers.dropContents(server, worldPosition, ingredients);
            if (charcoal) popResource(server, worldPosition, new ItemStack(Items.CHARCOAL));
            ingredients.clear();
            water = spring = charcoal = false;
            setChanged();
        }

        private boolean campfire() {
            for (Direction side : Direction.values()) {
                BlockPos at = worldPosition.relative(side);
                if (!level.isLoaded(at)) continue;
                BlockState state = level.getBlockState(at);
                if (state.getBlock() instanceof CampfireBlock && state.getValue(CampfireBlock.LIT)) return true;
            }
            return false;
        }

        void start(Player player) {
            ServerLevel server = (ServerLevel) level;
            boolean pipe = !water && flowing();
            if ((!water && !pipe) || ingredients.get(0).isEmpty()) {
                Progression.tell(player, "tea_need");
                return;
            }
            int pressure = QiSignal.input(server, worldPosition, false);
            balanced = pressure >= 1 && pressure <= 5;
            if (!balanced && !charcoal && !campfire()) {
                Progression.tell(player, "tea_heat");
                return;
            }
            pot = TeaDao.blend(Cultivation.of(player), spring || pipe, ingredients.get(1), ingredients.get(2));
            brewer = player.getUUID();
            elapsed = 0;
            infused = water = spring = charcoal = false;
            ingredients.clear();
            level.setBlockAndUpdate(worldPosition, getBlockState().setValue(BlockStateProperties.LIT, true));
            level.scheduleTick(worldPosition, STOVE.get(), 5);
            setChanged();
            Progression.tell(player, "tea_steep");
        }

        void channel(Player player, ItemStack stack) {
            if (!running() || !player.getUUID().equals(brewer) || infused || pot.tea() != Tea.LEAF
                    || pot.grade() != Grade.PURE) {
                Progression.tell(player, "tea_plain");
                return;
            }
            var requested = TeaDao.focus(stack);
            if (!stack.isEmpty() && requested == null && !stack.is(SectReputation.SPIRIT_STONE.get())) return;
            pot = TeaDao.infuse(Cultivation.of(player), requested);
            infused = true;
            if (pot.grade() == Grade.ASH) {
                ((ServerLevel) level).sendParticles(ParticleTypes.SMOKE, worldPosition.getX() + 0.5,
                        worldPosition.getY() + 1, worldPosition.getZ() + 0.5, 6, 0.12, 0.08, 0.12, 0.02);
                Progression.tell(player, "tea_ash");
            } else {
                player.displayClientMessage(pot.label(), true);
            }
            Network.sync(player);
            setChanged();
        }

        void step(ServerLevel server) {
            if (pot == null) return;
            int prior = signal();
            elapsed += 5;
            if (elapsed <= STEEP) {
                server.sendParticles(ParticleTypes.CLOUD, worldPosition.getX() + 0.5, worldPosition.getY() + 1,
                        worldPosition.getZ() + 0.5, 1, 0.06, 0.04, 0.06, 0.004);
                int heat = QiSignal.input(server, worldPosition, false);
                balanced &= heat > 0 && heat <= 5;
            }
            if (elapsed == STEEP) {
                server.setBlockAndUpdate(worldPosition, getBlockState().setValue(BlockStateProperties.LIT, false));
                server.playSound(null, worldPosition, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.7f, 1.35f);
                Player owner = server.getPlayerByUUID(brewer);
                if (owner != null) {
                    TeaDao.discover(owner, pot);
                    owner.displayClientMessage(pot.label(), true);
                }
            }
            if (elapsed >= STEEP + GRACE && !balanced && pot.successful()) pot = new Pot(Tea.LEAF, Grade.BITTER);
            if (running() || !balanced && pot.successful() && elapsed < STEEP + GRACE) {
                server.scheduleTick(worldPosition, STOVE.get(), 5);
            }
            if (signal() != prior) server.updateNeighborsAt(worldPosition, STOVE.get());
            setChanged();
        }

        void collect(Player player) {
            if (pot == null || running()) return;
            if (player.getUUID().equals(brewer)) TeaDao.discover(player, pot);
            player.getInventory().placeItemBackInInventory(filled(pot));
            pot = null;
            elapsed = 0;
            brewer = null;
            level.updateNeighborsAt(worldPosition, STOVE.get());
            setChanged();
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            ContainerHelper.saveAllItems(tag, ingredients, registries);
            tag.putBoolean("water", water);
            tag.putBoolean("spring", spring);
            tag.putBoolean("charcoal", charcoal);
            tag.putBoolean("infused", infused);
            tag.putBoolean("balanced", balanced);
            tag.putInt("elapsed", elapsed);
            if (brewer != null) tag.putUUID("brewer", brewer);
            write(tag, pot);
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            ingredients.clear();
            ContainerHelper.loadAllItems(tag, ingredients, registries);
            water = tag.getBoolean("water");
            spring = tag.getBoolean("spring");
            charcoal = tag.getBoolean("charcoal");
            infused = tag.getBoolean("infused");
            balanced = tag.getBoolean("balanced");
            elapsed = tag.getInt("elapsed");
            brewer = tag.hasUUID("brewer") ? tag.getUUID("brewer") : null;
            pot = read(tag);
        }
    }
}
