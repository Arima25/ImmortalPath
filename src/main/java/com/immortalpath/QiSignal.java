package com.immortalpath;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Comparator;
import java.util.UUID;

/**
 * Each conductor caches the last propagated pressure in its block state. A change queues just its
 * neighbours. Every passive hop loses one, so even a closed loop drains after its source is removed.
 * Gates sample only their rear, and never call another gate while calculating an output.
 */
public final class QiSignal {
    static final IntegerProperty POWER = BlockStateProperties.POWER;
    static final DirectionProperty FACE = BlockStateProperties.HORIZONTAL_FACING;
    static final IntegerProperty DELAY = BlockStateProperties.DELAY;
    static final IntegerProperty FILTER = IntegerProperty.create("filter", 0, 3);
    static final IntegerProperty BRIDGE = IntegerProperty.create("bridge", 0, 2);
    static final IntegerProperty MODE = IntegerProperty.create("mode", 0, 4);
    static final int READ = 1, EMIT = 2;
    private static final String[] FILTERS = {"hostile", "player", "elite", "mature"};
    private static final String[] BRIDGES = {"qi", "read", "emit"};
    private static final String[] MODES = {"auto", "stored", "health", "finish", "energy"};

    private static BlockBehaviour.Properties stone() {
        return BlockBehaviour.Properties.of().strength(1.2f).sound(SoundType.DEEPSLATE)
                .pushReaction(PushReaction.BLOCK).isRedstoneConductor((s, l, p) -> false);
    }

    public static final DeferredBlock<Wire> WIRE = SectContent.BLOCKS.registerBlock("qi_ink_wire", Wire::new,
            stone().instabreak().noCollission().noOcclusion().lightLevel(s -> s.getValue(POWER)));
    public static final DeferredBlock<Trigger> TRIGGER = SectContent.BLOCKS.registerBlock("trigger_seal", Trigger::new,
            stone().noCollission().noOcclusion());
    public static final DeferredBlock<Relay> RELAY = SectContent.BLOCKS.registerBlock("array_relay", Relay::new, stone());
    public static final DeferredBlock<Meter> COMPARATOR = SectContent.BLOCKS.registerBlock(
            "elemental_comparator", Meter::new, stone());
    public static final DeferredBlock<Gate> INVERTER = SectContent.BLOCKS.registerBlock("qi_inverter", Gate::new, stone());
    public static final DeferredBlock<Node> GLEANER = SectContent.BLOCKS.registerBlock("gleaning_node", Node::new, stone());
    public static final DeferredBlock<Projector> PROJECTOR = SectContent.BLOCKS.registerBlock(
            "talisman_projector", Projector::new, stone());

    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ImmortalPath.MODID);
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<Device>> DEVICE = ENTITIES.register(
            "qi_device", () -> BlockEntityType.Builder.of(Device::new, PROJECTOR.get(), COMPARATOR.get()).build(null));

    static void register(IEventBus bus) {
        ENTITIES.register(bus);
        SectContent.ITEMS.registerSimpleBlockItem(WIRE);
        SectContent.ITEMS.registerSimpleBlockItem(TRIGGER);
        SectContent.ITEMS.registerSimpleBlockItem(RELAY);
        SectContent.ITEMS.registerSimpleBlockItem(COMPARATOR);
        SectContent.ITEMS.registerSimpleBlockItem(INVERTER);
        SectContent.ITEMS.registerSimpleBlockItem(GLEANER);
        SectContent.ITEMS.registerSimpleBlockItem(PROJECTOR);
        SpiritSoil.register();
    }

    static int output(BlockState state, Direction toward) {
        Block block = state.getBlock();
        if (block instanceof SpiritHerb herb) return herb.source(state);
        if (block instanceof Gate && state.getValue(FACE) != toward) return 0;
        if (block instanceof Gate || block instanceof Plate || block instanceof Formations.Flag) return state.getValue(POWER);
        return 0;
    }

    static int input(ServerLevel level, BlockPos pos, boolean conductor) {
        int best = 0;
        for (Direction side : Direction.values()) {
            BlockPos at = pos.relative(side);
            if (!level.isLoaded(at)) continue;
            BlockState state = level.getBlockState(at);
            if (!conductor && state.getBlock() instanceof SpiritHerb) continue;
            int power = output(state, side.getOpposite());
            if (conductor && (state.is(WIRE.get()) || state.is(Formations.FLAG.get()))) power--;
            best = Math.max(best, power);
        }
        return best;
    }

    static void publish(ServerLevel level, BlockPos pos, BlockState state, int value) {
        if (state.getValue(POWER) != value) level.setBlockAndUpdate(pos, state.setValue(POWER, value));
    }

    static class Node extends Block {
        Node(Properties properties) {
            super(properties);
            registerDefaultState(defaultBlockState().setValue(POWER, 0));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(POWER);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            if ((this == WIRE.get() || this == GLEANER.get() || this == PROJECTOR.get())
                    && context.getLevel() instanceof ServerLevel level) {
                Player player = context.getPlayer();
                if (SectCourt.forbidsDevice(level, context.getClickedPos(), player)) {
                    if (player != null) Progression.tell(player, "qi_court");
                    return null;
                }
            }
            BlockState state = defaultBlockState();
            return state.hasProperty(FACE) ? state.setValue(FACE, context.getHorizontalDirection()) : state;
        }

        @Override
        protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
            if (!old.is(this) && !level.isClientSide) level.scheduleTick(pos, this, 1);
        }

        @Override
        protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block other, BlockPos from, boolean moved) {
            if (!level.isClientSide) level.scheduleTick(pos, this, 1);
        }

        @Override
        protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            int value = input(level, pos, false);
            publish(level, pos, state, value);
            if (value > 0 && state.getValue(POWER) == 0) {
                if (this == GLEANER.get()) SpiritHerb.glean(level, pos);
                else if (level.getBlockEntity(pos) instanceof Device device) device.fire(level, state.getValue(FACE));
            }
        }
    }

    static class Plate extends Node {
        private static final VoxelShape SHAPE = box(0, 0, 0, 16, 1, 16);

        Plate(Properties properties) {
            super(properties);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPE;
        }

        @Override
        protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
            return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
        }

        @Override
        protected BlockState updateShape(BlockState state, Direction side, BlockState next, LevelAccessor level,
                                          BlockPos pos, BlockPos other) {
            return side == Direction.DOWN && !canSurvive(state, level, pos) ? Blocks.AIR.defaultBlockState() : state;
        }

        @Override
        protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            publish(level, pos, state, input(level, pos, true));
        }
    }

    static final class Wire extends Plate {
        Wire(Properties properties) {
            super(properties);
            BlockState state = defaultBlockState();
            for (Direction side : Direction.Plane.HORIZONTAL) state = state.setValue(arm(side), false);
            registerDefaultState(state);
        }

        private static BooleanProperty arm(Direction side) {
            return switch (side) {
                case NORTH -> BlockStateProperties.NORTH;
                case SOUTH -> BlockStateProperties.SOUTH;
                case EAST -> BlockStateProperties.EAST;
                case WEST -> BlockStateProperties.WEST;
                default -> throw new IllegalArgumentException("Vertical wire arm");
            };
        }

        private static boolean connects(BlockState next, Direction side) {
            if (next.getBlock() instanceof Gate) return next.getValue(FACE).getAxis() == side.getAxis();
            return next.getBlock() instanceof Node || next.getBlock() instanceof Formations.Flag
                    || next.getBlock() instanceof TeaStoveBlock || next.getBlock() instanceof WuxiaDecor.Burner
                    || next.getBlock() instanceof WuxiaDecor.Bell
                    || next.getBlock() instanceof SpiritHerb;
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            for (Direction side : Direction.Plane.HORIZONTAL) builder.add(arm(side));
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            BlockState state = super.getStateForPlacement(context);
            if (state == null) return null;
            for (Direction side : Direction.Plane.HORIZONTAL) {
                BlockState next = context.getLevel().getBlockState(context.getClickedPos().relative(side));
                state = state.setValue(arm(side), connects(next, side));
            }
            return state;
        }

        @Override
        protected BlockState updateShape(BlockState state, Direction side, BlockState next, LevelAccessor level,
                                          BlockPos pos, BlockPos other) {
            if (side.getAxis().isHorizontal()) return state.setValue(arm(side), connects(next, side));
            return super.updateShape(state, side, next, level, pos, other);
        }
    }

    static final class Trigger extends Plate {
        Trigger(Properties properties) {
            super(properties);
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(FILTER);
        }

        static boolean accepts(int filter, LivingEntity target) {
            if (!target.isAlive() || target.isSpectator()) return false;
            Threat.Entry threat = Threat.of(target);
            return switch (filter) {
                case 0 -> target instanceof Enemy || threat != null;
                case 1 -> target instanceof Player;
                case 2 -> target instanceof WitherBoss || target instanceof EnderDragon
                        || threat != null && threat.rank() != Threat.Rank.COMMON;
                default -> false;
            };
        }

        @Override
        protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
            if (level instanceof ServerLevel server && state.getValue(POWER) == 0
                    && entity instanceof LivingEntity living && accepts(state.getValue(FILTER), living)
                    && living.getBoundingBox().minY < pos.getY() + 0.25) {
                publish(server, pos, state, 15);
                level.scheduleTick(pos, this, 4);
            }
        }

        @Override
        protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            int filter = state.getValue(FILTER);
            boolean high = false;
            if (filter == 3) {
                for (Direction side : Direction.values()) {
                    if (SpiritHerb.mature(level.getBlockState(pos.relative(side)))) high = true;
                }
            } else {
                AABB area = new AABB(pos).contract(0, 0.75, 0);
                high = !level.getEntitiesOfClass(LivingEntity.class, area, e -> accepts(filter, e)).isEmpty();
                if (high) level.scheduleTick(pos, this, 4);
            }
            publish(level, pos, state, high ? 15 : 0);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (!level.isClientSide) {
                if (player.isShiftKeyDown()) state = state.cycle(FILTER);
                configure(level, pos, state, player, FILTERS[state.getValue(FILTER)]);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
    }

    private static void configure(Level level, BlockPos pos, BlockState state, Player player, String key, Object... args) {
        level.setBlockAndUpdate(pos, state);
        if (state.getBlock() instanceof Relay relay) relay.neighborChanged(state, level, pos, relay, pos, false);
        else level.scheduleTick(pos, state.getBlock(), 1);
        player.displayClientMessage(Component.translatable("msg.immortalpath.qi_" + key, args), true);
    }

    static class Gate extends Node {
        Gate(Properties properties) {
            super(properties);
            registerDefaultState(defaultBlockState().setValue(FACE, Direction.NORTH));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(FACE);
        }

        int rear(ServerLevel level, BlockPos pos, BlockState state) {
            Direction face = state.getValue(FACE);
            BlockPos at = pos.relative(face.getOpposite());
            if (!level.isLoaded(at)) return 0;
            if (state.hasProperty(BRIDGE) && state.getValue(BRIDGE) == READ) {
                return level.getSignal(at, face.getOpposite());
            }
            return output(level.getBlockState(at), face);
        }

        @Override
        protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            publish(level, pos, state, rear(level, pos, state) > 0 ? 0 : 15);
        }
    }

    static abstract class Bridge extends Gate {
        Bridge(Properties properties) {
            super(properties);
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(BRIDGE);
        }

        @Override
        protected boolean isSignalSource(BlockState state) {
            return state.getValue(BRIDGE) == EMIT;
        }

        @Override
        protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction side) {
            return isSignalSource(state) && side == state.getValue(FACE).getOpposite() ? state.getValue(POWER) : 0;
        }

        @Override
        public boolean canConnectRedstone(BlockState state, BlockGetter level, BlockPos pos, Direction side) {
            return side != null && state.getValue(BRIDGE) != 0 && state.getValue(FACE).getAxis() == side.getAxis();
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (!level.isClientSide) {
                if (player.isShiftKeyDown()) {
                    state = state.cycle(BRIDGE);
                    configure(level, pos, state, player, BRIDGES[state.getValue(BRIDGE)]);
                } else if (state.hasProperty(DELAY)) {
                    state = state.cycle(DELAY);
                    configure(level, pos, state, player, "delay", state.getValue(DELAY) * 2);
                } else {
                    state = state.cycle(MODE);
                    if ((state.getValue(MODE) == 2 || state.getValue(MODE) == 4)
                            && level.getBlockEntity(pos) instanceof Device device) device.bind((ServerLevel) level, state);
                    configure(level, pos, state, player, MODES[state.getValue(MODE)]);
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
    }

    static final class Relay extends Bridge {
        Relay(Properties properties) {
            super(properties);
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(DELAY);
        }

        @Override
        protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
            if (!old.is(this)) neighborChanged(state, level, pos, this, pos, moved);
        }

        @Override
        protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block other, BlockPos from, boolean moved) {
            if (level instanceof ServerLevel server && (rear(server, pos, state) > 0) != (state.getValue(POWER) > 0)) {
                level.scheduleTick(pos, this, state.getValue(DELAY) * 2);
            }
        }

        @Override
        protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            // Keep a short input pulse alive for one delay, like a repeater.
            boolean high = rear(level, pos, state) > 0;
            boolean pulse = !high && state.getValue(POWER) == 0;
            publish(level, pos, state, high || pulse ? 15 : 0);
            if (pulse) level.scheduleTick(pos, this, state.getValue(DELAY) * 2);
        }
    }

    static final class Meter extends Bridge implements EntityBlock {
        Meter(Properties properties) {
            super(properties);
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(MODE);
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new Device(pos, state);
        }

        @Override
        protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            if (!(level.getBlockEntity(pos) instanceof Device device)) return;
            BlockPos at = pos.relative(state.getValue(FACE).getOpposite());
            int value = rear(level, pos, state);
            int mode = state.getValue(MODE);
            if (state.getValue(BRIDGE) != READ && level.isLoaded(at)) {
                BlockState source = level.getBlockState(at);
                if (mode == 2 || mode == 4) {
                    value = device.readTarget(level, state);
                    level.scheduleTick(pos, this, 5);
                } else if (level.getBlockEntity(at) instanceof TeaStoveBlock.Kettle kettle) {
                    value = mode == 3 && kettle.signal() != 15 ? 0 : kettle.signal();
                } else if (level.getBlockEntity(at) instanceof PillFurnace.Furnace furnace) {
                    value = furnace.signal(mode == 3);
                } else if (mode == 3) {
                    value = 0;
                } else if (mode == 1 && source.getBlock() instanceof SpiritHerb herb) {
                    value = herb.source(source);
                } else if (source.getBlock() instanceof SpiritHerb) {
                    value = source.getValue(SpiritHerb.AGE) * 5;
                } else if (source.hasProperty(Seals.SealBlock.CHARGE)) {
                    value = (source.getValue(Seals.SealBlock.CHARGE) + 3) / 4;
                } else if (source.is(Formations.FLAG.get())) {
                    Formations.Core core = Formations.coreOf(level, at);
                    value = core == null ? value : (int) Math.ceil(core.fuel * 15 / Formations.FULL);
                    if (core != null) level.scheduleTick(pos, this, 20);
                }
            }
            publish(level, pos, state, Math.clamp(value, 0, 15));
        }
    }

    static final class Projector extends Node implements EntityBlock {
        Projector(Properties properties) {
            super(properties);
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(FACE);
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new Device(pos, state);
        }

        @Override
        protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                                  Player player, InteractionHand hand, BlockHitResult hit) {
            if (!(stack.getItem() instanceof Talismans.Talisman talisman)) {
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            }
            if (level.getBlockEntity(pos) instanceof Device device && !level.isClientSide) {
                if (talisman.kind == Talismans.Kind.SUBSTITUTE || !device.load(player, stack)) {
                    Progression.tell(player, "qi_full");
                } else {
                    Progression.tell(player, "qi_loaded");
                }
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (!level.isClientSide && level.getBlockEntity(pos) instanceof Device device) {
                player.getInventory().placeItemBackInInventory(device.ammo);
                device.ammo = ItemStack.EMPTY;
                device.setChanged();
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        @Override
        protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
            if (!next.is(this) && level.getBlockEntity(pos) instanceof Device device) {
                Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), device.ammo);
            }
            super.onRemove(state, level, pos, next, moved);
        }
    }

    static final class Device extends BlockEntity {
        private UUID link;
        ItemStack ammo = ItemStack.EMPTY;

        Device(BlockPos pos, BlockState state) {
            super(DEVICE.get(), pos, state);
        }

        void bind(ServerLevel level, BlockState state) {
            BlockPos rear = worldPosition.relative(state.getValue(FACE).getOpposite(), 2);
            UUID selected = level.getEntitiesOfClass(LivingEntity.class, new AABB(rear).inflate(1.45),
                    e -> e.isAlive() && !e.isSpectator() && (state.getValue(MODE) != 4 || e instanceof Player)).stream()
                    .min(Comparator.comparingDouble(e -> e.distanceToSqr(rear.getCenter())))
                    .map(Entity::getUUID).orElse(null);
            if (!java.util.Objects.equals(link, selected)) {
                link = selected;
                setChanged();
            }
        }

        int readTarget(ServerLevel level, BlockState state) {
            if (link == null) bind(level, state);
            if (link == null || !(level.getEntity(link) instanceof LivingEntity target) || !target.isAlive()
                    || target.distanceToSqr(worldPosition.getCenter()) > 18 * 18) return 0;
            if (state.getValue(MODE) == 4 && target instanceof Player player) {
                Cultivation c = Cultivation.of(player);
                return (int) Math.ceil(c.energy * 15.0 / c.maxEnergy());
            }
            return (int) Math.ceil(target.getHealth() * 15 / target.getMaxHealth());
        }

        boolean load(Player player, ItemStack stack) {
            if (!ammo.isEmpty() && (!ItemStack.isSameItemSameComponents(ammo, stack)
                    || ammo.getCount() >= ammo.getMaxStackSize() || !player.getUUID().equals(link))) return false;
            if (ammo.isEmpty()) ammo = stack.copyWithCount(1);
            else ammo.grow(1);
            stack.consume(1, player);
            link = player.getUUID();
            setChanged();
            return true;
        }

        void fire(ServerLevel level, Direction face) {
            if (link == null || !(ammo.getItem() instanceof Talismans.Talisman talisman)) return;
            Player owner = level.getPlayerByUUID(link);
            if (owner != null && !SectCourt.forbidsDevice(level, worldPosition, owner)
                    && Talismans.project(level, worldPosition, face, owner, talisman)) {
                ammo.shrink(1);
                setChanged();
            }
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider provider) {
            super.saveAdditional(tag, provider);
            if (link != null) tag.putUUID("link", link);
            if (!ammo.isEmpty()) tag.put("ammo", ammo.save(provider));
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider provider) {
            super.loadAdditional(tag, provider);
            link = tag.hasUUID("link") ? tag.getUUID("link") : null;
            ammo = ItemStack.parseOptional(provider, tag.getCompound("ammo"));
        }
    }
}
