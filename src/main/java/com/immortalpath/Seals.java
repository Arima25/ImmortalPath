package com.immortalpath;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.registries.DeferredBlock;

/** Seal formations: a plate laid on the ground that works a six block array until its charge is spent. */
public class Seals {
    public static final int RADIUS = 6;
    public static final int FULL_CHARGE = 60; // one point a second

    public enum Kind { BINDING, SLAUGHTER, GATHERING }

    public static final DeferredBlock<SealBlock> BINDING = seal("binding_seal", Kind.BINDING);
    public static final DeferredBlock<SealBlock> SLAUGHTER = seal("slaughter_seal", Kind.SLAUGHTER);
    public static final DeferredBlock<SealBlock> GATHERING = seal("gathering_seal", Kind.GATHERING);

    private static DeferredBlock<SealBlock> seal(String name, Kind kind) {
        DeferredBlock<SealBlock> block = SectContent.BLOCKS.registerBlock(name, p -> new SealBlock(p, kind),
                BlockBehaviour.Properties.of().strength(1f, 6f).noOcclusion()
                        .lightLevel(s -> s.getValue(SealBlock.CHARGE) > 0 ? 9 : 0));
        SectContent.ITEMS.registerSimpleBlockItem(block);
        return block;
    }

    /** Loading this class registers the plates. */
    static void register() {
    }

    /** One second of an array's work. Arrays bite monsters only; the gathering array feeds players. */
    static void pulse(ServerLevel level, BlockPos pos, Kind kind) {
        Vec3 center = Vec3.atBottomCenterOf(pos);
        AABB area = new AABB(pos).inflate(RADIUS, 3, RADIUS);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area, LivingEntity::isAlive)) {
            if (target.position().subtract(center).horizontalDistance() > RADIUS) continue;
            if (kind == Kind.GATHERING) {
                if (target instanceof Player player) gather(player);
            } else if (target instanceof Enemy) {
                if (kind == Kind.BINDING) {
                    target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 3));
                    target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 40));
                } else {
                    target.hurt(level.damageSources().magic(), 3);
                }
            }
        }
    }

    static void gather(Player player) {
        Cultivation c = Cultivation.of(player);
        c.energy = Math.min(c.maxEnergy(), c.energy + 5);
        Network.sync(player);
    }

    private static ParticleOptions spark(Kind kind) {
        return switch (kind) {
            case BINDING -> ParticleTypes.SOUL_FIRE_FLAME;
            case SLAUGHTER -> ParticleTypes.FLAME;
            case GATHERING -> ParticleTypes.END_ROD;
        };
    }

    public static class SealBlock extends Block {
        public static final IntegerProperty CHARGE = IntegerProperty.create("charge", 0, FULL_CHARGE);
        private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 2, 16);
        private final Kind kind;

        SealBlock(Properties properties, Kind kind) {
            super(properties);
            this.kind = kind;
            registerDefaultState(stateDefinition.any().setValue(CHARGE, FULL_CHARGE));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(CHARGE);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPE;
        }

        @Override
        protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
            // only when first laid down: the charge ticking over must not queue a second tick
            if (!level.isClientSide && !old.is(this) && state.getValue(CHARGE) > 0) level.scheduleTick(pos, this, 20);
        }

        @Override
        protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            int charge = state.getValue(CHARGE);
            if (charge <= 0) return;
            pulse(level, pos, kind);
            for (int i = 0; i < 24; i++) {
                double angle = i * Math.PI / 12 + charge * 0.2;
                level.sendParticles(spark(kind), pos.getX() + 0.5 + Math.cos(angle) * RADIUS, pos.getY() + 0.2,
                        pos.getZ() + 0.5 + Math.sin(angle) * RADIUS, 1, 0, 0.1, 0, 0);
            }
            level.setBlock(pos, state.setValue(CHARGE, charge - 1), Block.UPDATE_ALL);
            if (charge > 1) level.scheduleTick(pos, this, 20);
            else level.playSound(null, pos, SoundEvents.BEACON_DEACTIVATE, SoundSource.BLOCKS, 1f, 1.4f);
        }

        /** A beast core fills the array again. */
        @Override
        protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                                  Player player, InteractionHand hand, BlockHitResult hit) {
            if (!stack.is(Wild.BEAST_CORE.get())) {
                if (!level.isClientSide) {
                    player.displayClientMessage(Component.translatable("msg.immortalpath.seal_charge",
                            state.getValue(CHARGE)), true);
                }
                return ItemInteractionResult.SUCCESS;
            }
            if (!level.isClientSide) {
                stack.consume(1, player);
                if (state.getValue(CHARGE) == 0) level.scheduleTick(pos, this, 20);
                level.setBlock(pos, state.setValue(CHARGE, FULL_CHARGE), Block.UPDATE_ALL);
                level.playSound(null, pos, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1f, 1.4f);
            }
            return ItemInteractionResult.SUCCESS;
        }
    }
}
