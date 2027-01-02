package com.immortalpath;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;

import java.util.List;

/**
 * The Immortal Ascension Gate and the blocks of its isle, none of which anything can break. A talisman
 * carries a Pinnacle cultivator to the sky realm ({@link SkyIsle}) and back.
 */
public class Ascension {
    private static BlockBehaviour.Properties stone(SoundType sound, int light) {
        return BlockBehaviour.Properties.of().strength(-1, 3600000).sound(sound).lightLevel(s -> light).noLootTable();
    }

    /** Pale rock of the isle's underside. */
    public static final DeferredBlock<Block> CLOUDSTONE = block("cloudstone", stone(SoundType.CALCITE, 0));
    /** Green turf of its top. */
    public static final DeferredBlock<Block> SPIRIT_TURF = block("spirit_turf", stone(SoundType.MOSS, 0));
    /** Darker rock of the peak. */
    public static final DeferredBlock<Block> PEAK_ROCK = block("sky_peak_rock", stone(SoundType.BASALT, 0));
    /** The stair up to the gate. */
    public static final DeferredBlock<StairBlock> STAIRS = SectContent.BLOCKS.registerBlock("sky_stairs",
            properties -> new StairBlock(Blocks.STONE_BRICKS.defaultBlockState(), properties), stone(SoundType.STONE, 0));
    /** Black brick of the gate's frame and the avenue. */
    public static final DeferredBlock<Block> BLACK_BRICK = block("sky_black_brick", stone(SoundType.DEEPSLATE_BRICKS, 0));
    /** Gold-lined stone of the path and crown. */
    public static final DeferredBlock<Block> RUNE_STONE = block("sky_rune_stone", stone(SoundType.STONE, 10));
    public static final DeferredBlock<GateBlock> GATE = SectContent.BLOCKS.registerBlock("ascension_gate", GateBlock::new,
            stone(SoundType.AMETHYST, 15));
    /** The sealed doors themselves; like the lit seam, touching them asks to pass. */
    public static final DeferredBlock<GateBlock> GATE_DOOR = SectContent.BLOCKS.registerBlock("ascension_door", GateBlock::new,
            stone(SoundType.NETHERITE_BLOCK, 0));
    public static final DeferredItem<TalismanItem> TALISMAN = SectContent.ITEMS.register("ascension_talisman", TalismanItem::new);

    static {
        for (DeferredBlock<?> block : List.of(CLOUDSTONE, SPIRIT_TURF, PEAK_ROCK, STAIRS, BLACK_BRICK,
                RUNE_STONE, GATE, GATE_DOOR)) {
            SectContent.ITEMS.registerSimpleBlockItem(block);
        }
    }

    private static DeferredBlock<Block> block(String name, BlockBehaviour.Properties properties) {
        return SectContent.BLOCKS.registerSimpleBlock(name, properties);
    }

    static void register() {} // loading the class registers the blocks

    /** Takes down the small isle that earlier versions built over the world spawn. Only its own blocks go. */
    static int clearOldIsle(ServerLevel overworld) {
        BlockPos spawn = overworld.getSharedSpawnPos();
        var ours = List.of(CLOUDSTONE.get(), SPIRIT_TURF.get(), BLACK_BRICK.get(), RUNE_STONE.get(), GATE.get());
        int gone = 0;
        for (BlockPos pos : BlockPos.betweenClosed(spawn.getX() - 15, 190, spawn.getZ() - 15,
                spawn.getX() + 15, 236, spawn.getZ() + 15)) {
            if (ours.stream().anyMatch(overworld.getBlockState(pos)::is)) {
                overworld.removeBlock(pos, false);
                gone++;
            }
        }
        return gone;
    }

    /** Reaching the pinnacle: the talisman appears and says where the gate is. */
    static void invite(Player player) {
        ItemStack talisman = new ItemStack(TALISMAN.get());
        if (!player.getInventory().add(talisman)) player.drop(talisman, false);
        Progression.tell(player, "gate_calls");
    }

    /** Steps through the gate into Qi Condensation, if this cultivator has earned it. */
    public static boolean ascend(Player player) {
        Cultivation c = Cultivation.of(player);
        // Suruhtra's stele answers for the comprehension and insight that are lacking, never for the realm
        boolean stele = player.getInventory().countItem(Suruhtra.STELE.get()) > 0;
        boolean unready = !Progression.bottlenecked(c) || !Progression.ready(c);
        String problem = c.edge ? "edge_ceiling"
                : Suruhtra.bars(player) ? "gate_guarded"
                : c.realm() != RealmTier.PINNACLE ? "gate_realm"
                : stele ? null
                : !Progression.bottlenecked(c) ? "gate_comprehension"
                : !Progression.ready(c) ? "gate_insight" : null;
        // past the gate lies the void, for everyone and every time
        if (c.awakened) return AscensionPassage.enter(player);
        if (problem != null) {
            Progression.tell(player, problem);
            return false;
        }
        // heaven answers first; the realm is given only to one who stands through it. The stele is spent only if needed
        return Tribulation.start(player, stele && unready);
    }

    public static class GateBlock extends Block {
        public GateBlock(Properties properties) {
            super(properties);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (!level.isClientSide) ascend(player);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
    }

    /** Carries a cultivator to the isle, and back again to where they left from. */
    public static class TalismanItem extends Item {
        public TalismanItem() {
            super(new Item.Properties().stacksTo(1).fireResistant());
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (player instanceof ServerPlayer server && travel(server)) player.getCooldowns().addCooldown(this, 100);
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }

        private static boolean travel(ServerPlayer player) {
            Cultivation c = Cultivation.of(player);
            MinecraftServer server = player.getServer();
            // the isle, or any shore beyond the fork
            boolean onIsle = player.level().dimension().location().toString().equals("immortalpath:mirror_sea") || player.level().dimension() == SkyIsle.LEVEL || RealmFork.Shore.of(player.level().dimension()) != null;
            if (server == null || !onIsle && player.level().dimension() != Level.OVERWORLD) {
                Progression.tell(player, "talisman_here");
                return false;
            }
            var data = player.getPersistentData();
            ServerLevel to;
            BlockPos at;
            if (onIsle) {
                // the way home is never refused
                to = server.overworld();
                at = data.contains("immortalpath_ascent") ? BlockPos.of(data.getLong("immortalpath_ascent"))
                        : to.getSharedSpawnPos();
            } else {
                if (c.realm().ordinal() < RealmTier.PINNACLE.ordinal()) {
                    Progression.tell(player, "gate_realm");
                    return false;
                }
                to = server.getLevel(SkyIsle.LEVEL);
                if (to == null) {
                    Progression.tell(player, "talisman_here");
                    return false;
                }
                data.putLong("immortalpath_ascent", player.blockPosition().asLong());
                at = SkyIsle.LANDING;
                // one who has crossed goes back to the shore they chose; crouching, to the gate
                if (c.awakened && c.passage.entry > 0 && !player.isShiftKeyDown()) {
                    return RealmFork.land(player, RealmFork.Shore.values()[c.passage.entry - 1]);
                }
            }
            player.teleportTo(to, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 180, 0);
            player.fallDistance = 0;
            to.playSound(null, at, SoundEvents.PORTAL_TRAVEL, SoundSource.PLAYERS, 0.4f, 1.6f);
            return true;
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.translatable("item.immortalpath.ascension_talisman.hint"));
        }
    }
}
