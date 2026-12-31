package com.immortalpath;

import com.mojang.serialization.MapCodec;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * The Replicated Nether Crossing Ship. At the gate it hangs small in the air until its party boards; in the void it is
 * full size. An entity cannot be walked on, so the void holds unseen timbers in the ship's shape and
 * {@link CrossingShipClient} draws the ship round them. Prow to the north.
 */
public class CrossingShip {
    /** From prow to stern, along z. */
    static final int PROW = -16, STERN = 15, HELM_Z = 11, MAST_Z = -5;
    static final double SMALL = 0.4;

    public static final DeferredHolder<EntityType<?>, EntityType<Ship>> TYPE = SectContent.ENTITIES.register("crossing_ship",
            () -> EntityType.Builder.<Ship>of(Ship::new, MobCategory.MISC).sized(5, 3.4f).clientTrackingRange(12)
                    .updateInterval(4).fireImmune().build("crossing_ship"));
    public static final DeferredBlock<Timber> TIMBER = SectContent.BLOCKS.registerBlock("ship_timber", Timber::new,
            BlockBehaviour.Properties.of().strength(-1, 3600000).sound(SoundType.WOOD).noOcclusion().noLootTable()
                    .lightLevel(s -> 9).isValidSpawn((state, level, pos, type) -> false));
    public static final DeferredItem<ShipItem> ITEM = SectContent.ITEMS.register("crossing_ship", ShipItem::new);

    static void register() {} // loading the class registers it all

    // ---- the shape under foot ----

    /** Half the deck's width here, or -1 past either end. */
    static int half(int z) {
        if (z < PROW || z > STERN) return -1;
        if (z < -8) return Math.max(1, Math.round(6 * (z + 17) / 9f));
        return z < 8 ? 6 : 5;
    }

    /** Height of the deck over its middle, in half blocks: the stern stands two blocks up four half steps. */
    static int rise(int z) {
        return z < 5 ? 0 : Math.min(4, z - 4);
    }

    /** What stands here, measured from the middle of the deck at foot height. Null for nothing. */
    static BlockState timber(int x, int y, int z) {
        int half = half(z), side = Math.abs(x);
        int rise = half < 0 ? z < 0 ? 0 : 4 : rise(z);
        boolean rail = half >= 0 ? side == half + 1 : side <= 2 && (z == PROW - 1 || z == STERN + 1);
        if (rail) return y >= -1 && y <= rise / 2 ? TIMBER.get().defaultBlockState() : null;
        if (half < 0 || side > half) return null;
        if (y == rise / 2 && rise % 2 == 1) return TIMBER.get().defaultBlockState().setValue(Timber.HALF, true);
        if (y >= -1 && y < rise / 2) return TIMBER.get().defaultBlockState();
        return x == 0 && z == MAST_Z && y >= 0 && y < 6 ? TIMBER.get().defaultBlockState() : null;
    }

    /** Unseen, unbreakable, and wooden under foot. */
    public static class Timber extends Block {
        static final BooleanProperty HALF = BooleanProperty.create("half");
        private static final VoxelShape STEP = Block.box(0, 0, 0, 16, 8, 16);

        public Timber(Properties properties) {
            super(properties);
            registerDefaultState(defaultBlockState().setValue(HALF, false));
        }

        @Override
        protected MapCodec<Timber> codec() {
            return simpleCodec(Timber::new);
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(HALF);
        }

        @Override
        protected RenderShape getRenderShape(BlockState state) {
            return RenderShape.INVISIBLE;
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return state.getValue(HALF) ? STEP : Shapes.block();
        }

        @Override
        protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
            return true;
        }

        @Override
        protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
            return 1;
        }
    }

    // ---- the ship ----

    /** Puts a ship in the void round a voyage's deck. */
    static Ship launch(ServerLevel level, Vec3 at, int integrity) {
        Ship ship = TYPE.get().create(level);
        if (ship == null) return null;
        ship.moveTo(at.x, at.y, at.z, 0, 0);
        ship.integrity(integrity);
        level.addFreshEntity(ship);
        return ship;
    }

    /** A folded ship waiting at the gate, within reach of this player; one they have boarded first. */
    static Ship near(Player player) {
        Ship best = null;
        for (Ship ship : player.level().getEntitiesOfClass(Ship.class, player.getBoundingBox().inflate(32),
                s -> s.isAlive() && s.waiting())) {
            if (ship.boarded(player)) return ship;
            if (best == null || ship.distanceToSqr(player) < best.distanceToSqr(player)) best = ship;
        }
        return best;
    }

    /** Sets the ship on the air before the gate. Null, with the reason said, if it may not stand here. */
    static Ship deploy(Player player, Vec3 at) {
        if (!(player.level() instanceof ServerLevel level)) return null;
        if (!Cultivation.of(player).awakened) {
            Progression.tell(player, "ship_gate_shut");
            return null;
        }
        if (near(player) != null) {
            Progression.tell(player, "ship_waiting");
            return null;
        }
        Ship ship = TYPE.get().create(level);
        if (ship == null) return null;
        ship.moveTo(at.x, at.y, at.z, 0, 0);
        ship.owner = player.getUUID();
        ship.riders.add(player.getUUID());
        ship.fold();
        level.addFreshEntity(ship);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.2f, 0.7f);
        ImmortalSounds.SHIP_GROAN.play(ship);
        player.displayClientMessage(Component.translatable("msg.immortalpath.ship_deployed"), false);
        return ship;
    }

    /** The gate's own launching place, over the head of the stair. */
    static final Vec3 PAD = new Vec3(0.5, SkyIsle.TERRACE + 2.6, SkyIsle.GATE_Z + 10);

    public static class ShipItem extends Item {
        ShipItem() {
            super(new Item.Properties().stacksTo(1).fireResistant());
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (level.isClientSide) return InteractionResultHolder.success(stack);
            if (level.dimension() != SkyIsle.LEVEL || player.position().distanceToSqr(PAD) > 32 * 32) {
                Progression.tell(player, "ship_here");
            } else if (deploy(player, PAD) != null) {
                stack.consume(1, player);
            }
            return InteractionResultHolder.consume(stack);
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.translatable("item.immortalpath.crossing_ship.hint"));
        }
    }

    public static class Ship extends Entity {
        private static final EntityDataAccessor<Integer> INTEGRITY =
                SynchedEntityData.defineId(Ship.class, EntityDataSerializers.INT);
        private static final EntityDataAccessor<Boolean> WAITING =
                SynchedEntityData.defineId(Ship.class, EntityDataSerializers.BOOLEAN);

        UUID owner;
        private final Set<UUID> riders = new LinkedHashSet<>();

        public Ship(EntityType<? extends Ship> type, Level level) {
            super(type, level);
            setNoGravity(true);
            noPhysics = true;
        }

        @Override
        protected void defineSynchedData(SynchedEntityData.Builder builder) {
            builder.define(INTEGRITY, 100);
            builder.define(WAITING, false);
        }

        public int integrity() {
            return entityData.get(INTEGRITY);
        }

        void integrity(int now) {
            entityData.set(INTEGRITY, now);
        }

        void fold() {
            entityData.set(WAITING, true);
        }

        /** Folded small at the gate, as against under way. */
        public boolean waiting() {
            return entityData.get(WAITING);
        }

        boolean boarded(Player player) {
            return riders.contains(player.getUUID());
        }

        /** Whoever has boarded or stands close by and may pass the gate. */
        Set<Player> party(Player captain) {
            Set<Player> all = new LinkedHashSet<>();
            all.add(captain);
            for (Player player : level().players()) {
                if (player.isAlive() && !player.isSpectator() && Cultivation.of(player).awakened
                        && AscensionPassage.of(player) == null
                        && (boarded(player) && player.distanceToSqr(this) < 48 * 48 || player.distanceToSqr(this) < 12 * 12)) {
                    all.add(player);
                }
            }
            return all;
        }

        @Override
        public InteractionResult interact(Player player, InteractionHand hand) {
            if (!waiting()) return InteractionResult.PASS;
            if (level().isClientSide) return InteractionResult.SUCCESS;
            if (player.isShiftKeyDown() && player.getUUID().equals(owner)) {
                player.getInventory().placeItemBackInInventory(ITEM.toStack());
                discard();
            } else if (!Cultivation.of(player).awakened) {
                Progression.tell(player, "ship_gate_shut");
            } else {
                riders.add(player.getUUID());
                Progression.tell(player, "ship_boarded");
            }
            return InteractionResult.CONSUME;
        }

        @Override
        public boolean isPickable() {
            return waiting();
        }

        @Override
        public boolean hurt(DamageSource source, float amount) {
            return false;
        }

        @Override
        public boolean shouldBeSaved() {
            return waiting() && super.shouldBeSaved();
        }

        @Override
        public AABB getBoundingBoxForCulling() {
            return getBoundingBox().inflate(waiting() ? 8 : 24);
        }

        @Override
        public boolean shouldRenderAtSqrDistance(double distance) {
            return distance < 160 * 160;
        }

        @Override
        protected void readAdditionalSaveData(CompoundTag tag) {
            if (tag.hasUUID("owner")) owner = tag.getUUID("owner");
            entityData.set(WAITING, tag.getBoolean("waiting"));
            if (owner != null) riders.add(owner);
        }

        @Override
        protected void addAdditionalSaveData(CompoundTag tag) {
            if (owner != null) tag.putUUID("owner", owner);
            tag.putBoolean("waiting", waiting());
        }
    }
}
