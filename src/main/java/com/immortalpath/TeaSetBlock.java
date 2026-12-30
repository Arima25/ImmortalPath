package com.immortalpath;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.registries.DeferredHolder;

final class TeaSetBlock extends Block implements EntityBlock {
    static final IntegerProperty CUPS = IntegerProperty.create("cups", 0, 4);
    static final DeferredHolder<EntityType<?>, EntityType<Seat>> SEAT = SectContent.ENTITIES.register("tea_seat",
            () -> EntityType.Builder.of(Seat::new, MobCategory.MISC).sized(0.3f, 0.2f).noSave().noSummon()
                    .clientTrackingRange(4).build("tea_seat"));

    TeaSetBlock(Properties properties) {
        super(properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new Service(pos, state);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(CUPS);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return box(0, 0, 0, 16, 8, 16);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        int cups = state.getValue(CUPS);
        if (cups == 0) return;
        int cup = random.nextInt(cups);
        level.addParticle(ParticleTypes.WHITE_SMOKE, pos.getX() + (cup % 2 == 0 ? 0.25 : 0.75),
                pos.getY() + 0.66, pos.getZ() + (cup < 2 ? 0.25 : 0.75), 0, 0.012, 0);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        if (!stack.is(TeaStoveBlock.POT.get())) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (level instanceof ServerLevel && level.getBlockEntity(pos) instanceof Service service) {
            if (service.pour(stack)) stack.consume(1, player);
            else Progression.tell(player, "tea_full");
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel server && level.getBlockEntity(pos) instanceof Service service) {
            Vec3 offset = hit.getLocation().subtract(pos.getCenter());
            boolean rim = Math.abs(offset.x) > 0.42 || Math.abs(offset.z) > 0.42;
            if (!player.isPassenger() && (rim || state.getValue(CUPS) == 0)) {
                if (player.onGround() && !player.isPassenger() && player.distanceToSqr(pos.getCenter()) < 7) {
                    Seat seat = new Seat(SEAT.get(), server);
                    seat.table = pos.immutable();
                    seat.setPos(player.position());
                    if (server.addFreshEntity(seat) && !player.startRiding(seat, true)) seat.discard();
                } else Progression.tell(player, "tea_sit");
            } else service.serve(server, player);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    static final class Service extends BlockEntity {
        private TeaDao.Pot pot;

        Service(BlockPos pos, BlockState state) {
            super(TeaStoveBlock.SERVICE.get(), pos, state);
        }

        boolean pour(ItemStack stack) {
            if (pot != null || !stack.is(TeaStoveBlock.POT.get())) return false;
            pot = TeaStoveBlock.read(stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag());
            if (pot == null) return false;
            cups(pot.cups());
            level.playSound(null, worldPosition, SoundEvents.BOTTLE_EMPTY, SoundSource.BLOCKS, 0.55f, 1.4f);
            return true;
        }

        private void cups(int count) {
            if (count == 0) pot = null;
            level.setBlockAndUpdate(worldPosition, getBlockState().setValue(CUPS, count));
            setChanged();
        }

        boolean serene(ServerLevel server) {
            // One bounded check per service, never a table ticker.
            for (BlockPos at : BlockPos.betweenClosed(worldPosition.offset(-6, -6, -6), worldPosition.offset(6, 6, 6))) {
                if (worldPosition.distSqr(at) <= 36 && server.isLoaded(at)
                        && WuxiaDecor.serene(server.getBlockState(at))) return true;
            }
            return false;
        }

        void serve(ServerLevel server, Player drinker) {
            int left = getBlockState().getValue(CUPS);
            if (left <= 0 || pot == null) return;
            boolean calm = serene(server);
            TeaDao.drink(drinker, pot, calm);
            left--;
            AABB near = new AABB(worldPosition).inflate(2.5, 1, 2.5);
            if (pot.successful() && drinker.getVehicle() instanceof Seat host && host.table.equals(worldPosition)) {
                for (Seat seat : server.getEntitiesOfClass(Seat.class, near)) {
                    if (left == 0) break;
                    if (seat != host && seat.table.equals(worldPosition) && seat.getFirstPassenger() instanceof Player other) {
                        TeaDao.drink(other, pot, calm);
                        left--;
                    }
                }
                for (Folk guest : server.getEntitiesOfClass(Folk.class, near, f -> f.isAlive() && f.getTarget() == null)) {
                    if (left == 0) break;
                    TeaDao.share(guest, pot, calm);
                    left--;
                }
            }
            cups(left);
            server.playSound(null, worldPosition, SoundEvents.GENERIC_DRINK, SoundSource.PLAYERS, 0.45f, 1.25f);
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider provider) {
            super.saveAdditional(tag, provider);
            TeaStoveBlock.write(tag, pot);
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider provider) {
            super.loadAdditional(tag, provider);
            pot = TeaStoveBlock.read(tag);
        }
    }

    /** Invisible temporary seat. Shift dismounts normally and no furniture entity is saved. */
    static final class Seat extends Entity {
        BlockPos table = BlockPos.ZERO;

        Seat(EntityType<? extends Seat> type, Level level) {
            super(type, level);
            noPhysics = true;
            setNoGravity(true);
        }

        @Override
        public void tick() {
            super.tick();
            if (!level().isClientSide && (!isVehicle() || !level().getBlockState(table).is(TeaStoveBlock.TABLE.get()))) discard();
        }

        @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {}
        @Override protected void readAdditionalSaveData(CompoundTag tag) {}
        @Override protected void addAdditionalSaveData(CompoundTag tag) {}
    }
}
