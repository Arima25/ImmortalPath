package com.immortalpath;

import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

/**
 * The great sects' seats in the mortal world: a walled court to fight in, a hall behind it and the sect's gate in
 * the middle. Each generates in the country it rules. Operators can raise one where they stand with
 * /immortalpath buildsect.
 */
public class SectCompounds {
    /** Half the width of a court. Features may only write a short way beyond their own chunk. */
    public static final int REACH = 10;

    private record Look(Block floor, Block trim, Block wall, Block pillar, Block roof, Block lamp, Block banner) {}

    private static final DeferredRegister<Feature<?>> FEATURES = DeferredRegister.create(Registries.FEATURE, ImmortalPath.MODID);

    static {
        court("loom", new Look(Blocks.SMOOTH_STONE, Blocks.MOSSY_STONE_BRICKS, Blocks.BAMBOO_PLANKS,
                Blocks.STRIPPED_BAMBOO_BLOCK, Blocks.WARPED_PLANKS, Blocks.LANTERN, Blocks.CYAN_WOOL), () -> Foes.LOOM_GATE.get());
        court("thunder", new Look(Blocks.POLISHED_ANDESITE, Blocks.CUT_SANDSTONE, Blocks.STONE_BRICKS, Blocks.QUARTZ_PILLAR,
                Blocks.DARK_PRISMARINE, Blocks.LANTERN, Blocks.YELLOW_WOOL), () -> Foes.THUNDER_GATE.get());
        court("lantern", new Look(Blocks.POLISHED_DEEPSLATE, Blocks.DEEPSLATE_TILES, Blocks.MOSSY_COBBLESTONE,
                Blocks.DARK_OAK_LOG, Blocks.DEEPSLATE_TILES, Blocks.SOUL_LANTERN, Blocks.BLACK_WOOL), () -> Foes.LANTERN_GATE.get());
        court("ghost", new Look(Blocks.MUD_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.POLISHED_DEEPSLATE,
                Blocks.BONE_BLOCK, Blocks.DARK_OAK_PLANKS, Blocks.SOUL_LANTERN, Blocks.WHITE_WOOL), () -> Foes.GHOST_GATE.get());
        court("cinder", new Look(Blocks.STONE_BRICKS, Blocks.POLISHED_BLACKSTONE, Blocks.BRICKS,
                Blocks.STRIPPED_MANGROVE_LOG, Blocks.DARK_OAK_PLANKS, Blocks.LANTERN, Blocks.RED_WOOL), () -> SectContent.SECT_GATE.get());
        court("frost", new Look(Blocks.SMOOTH_QUARTZ, Blocks.PRISMARINE_BRICKS, Blocks.PACKED_ICE,
                Blocks.QUARTZ_PILLAR, Blocks.BLUE_ICE, Blocks.SOUL_LANTERN, Blocks.LIGHT_BLUE_WOOL), () -> Foes.FROST_GATE.get());
        court("iron", new Look(Blocks.ANDESITE, Blocks.POLISHED_DEEPSLATE, Blocks.COBBLED_DEEPSLATE,
                Blocks.STRIPPED_SPRUCE_LOG, Blocks.DEEPSLATE_BRICKS, Blocks.LANTERN, Blocks.BROWN_WOOL), () -> Foes.IRON_GATE.get());
    }

    private static DeferredHolder<Feature<?>, Court> court(String sect, Look look, Supplier<Block> gate) {
        return FEATURES.register(sect + "_compound", () -> new Court(look, gate));
    }

    static class Court extends Feature<NoneFeatureConfiguration> {
        private final Look look;
        private final Supplier<Block> gate;

        Court(Look look, Supplier<Block> gate) {
            super(NoneFeatureConfiguration.CODEC);
            this.look = look;
            this.gate = gate;
        }

        @Override
        public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
            raise(context.level(), context.origin());
            return true;
        }

        /** Builds the court with its floor just under {@code at}, which is where the gate stands. */
        void raise(WorldGenLevel level, BlockPos at) {
            for (int x = -REACH; x <= REACH; x++) {
                for (int z = -REACH; z <= REACH; z++) {
                    boolean edge = Math.abs(x) == REACH || Math.abs(z) == REACH;
                    boolean inlay = Math.abs(x) == 4 && Math.abs(z) <= 4 || Math.abs(z) == 4 && Math.abs(x) <= 4;
                    set(level, at, x, -1, z, edge || inlay ? look.trim : look.floor);
                    for (int y = 0; y <= 8; y++) set(level, at, x, y, z, Blocks.AIR);
                    // footings down to firm ground; over the sea this makes the islet
                    for (int y = -2; y >= -16; y--) {
                        BlockState below = level.getBlockState(at.offset(x, y, z));
                        if (!below.canBeReplaced() && below.getFluidState().isEmpty()) break;
                        set(level, at, x, y, z, y > -4 ? Blocks.DIRT : Blocks.STONE);
                    }
                    // a low wall with a way in from the south
                    if (edge && !(z == REACH && Math.abs(x) <= 2)) {
                        set(level, at, x, 0, z, look.wall);
                        if ((x + z) % 2 == 0) set(level, at, x, 1, z, look.wall);
                    }
                }
            }
            // corner towers and the two posts of the entrance
            for (int[] post : new int[][]{{-REACH, -REACH}, {REACH, -REACH}, {-REACH, REACH}, {REACH, REACH}, {-3, REACH}, {3, REACH}}) {
                for (int y = 0; y < 5; y++) set(level, at, post[0], y, post[1], look.pillar);
                set(level, at, post[0], 5, post[1], look.roof);
                set(level, at, post[0], 6, post[1], look.lamp);
            }
            for (int x = -3; x <= 3; x++) set(level, at, x, 4, REACH, x == 0 ? look.banner : look.roof);
            // the master's hall along the north wall
            for (int x : new int[]{-7, -3, 3, 7}) {
                for (int y = 0; y < 5; y++) set(level, at, x, y, -7, look.pillar);
                set(level, at, x, 4, -6, look.banner);
                set(level, at, x, 3, -6, look.banner);
            }
            for (int x = -8; x <= 8; x++) {
                for (int z = -REACH; z <= -6; z++) set(level, at, x, 5, z, look.roof);
                if (Math.abs(x) <= 6) {
                    for (int z = -REACH; z <= -8; z++) set(level, at, x, 6, z, look.roof);
                }
            }
            set(level, at, 0, 0, 0, gate.get());
            // the three great sects keep a tablet by their small gates too
            StoryArc.Entry tablet = gate.get() == Foes.LOOM_GATE.get() ? StoryArc.Entry.COURT_LOOM
                    : gate.get() == Foes.THUNDER_GATE.get() ? StoryArc.Entry.COURT_THUNDER
                    : gate.get() == Foes.GHOST_GATE.get() ? StoryArc.Entry.COURT_GHOST : null;
            if (tablet != null) level.setBlock(at.offset(6, 0, 6), LoreSites.stele(tablet), 2);
        }

        private static void set(WorldGenLevel level, BlockPos at, int x, int y, int z, Block block) {
            level.setBlock(at.offset(x, y, z), block.defaultBlockState(), 2);
        }
    }

    /** Whether this gate stands in a court, and was not merely set down by a player. */
    static boolean isCompound(net.minecraft.world.level.Level level, BlockPos gate) {
        for (int[] at : new int[][]{{-3, 4, REACH}, {3, 4, REACH}, {-REACH, 4, REACH}, {REACH, 4, -REACH}}) {
            if (level.getBlockState(gate.offset(at[0], at[1], at[2])).isAir()) return false;
        }
        return true;
    }

    /** Raises a sect's court with its gate at the given spot. False if there is no such sect. */
    public static boolean build(WorldGenLevel level, BlockPos at, String sect) {
        for (var court : FEATURES.getEntries()) {
            if (court.getId().getPath().equals(sect + "_compound")) {
                ((Court) court.get()).raise(level, at);
                return true;
            }
        }
        return false;
    }

    static void register(IEventBus modBus) {
        FEATURES.register(modBus);
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> {
            var command = Commands.literal("buildsect").requires(source -> source.hasPermission(2));
            for (String sect : new String[]{"loom", "thunder", "lantern", "ghost", "cinder", "frost", "iron"}) {
                command = command.then(Commands.literal(sect).executes(context -> {
                    var source = context.getSource();
                    // ahead of the builder by enough that the walls do not close over them
                    BlockPos at = BlockPos.containing(source.getPosition()).north(REACH + 3);
                    build(source.getLevel(), at, sect);
                    source.sendSuccess(() -> Component.translatable("msg.immortalpath.court_raised",
                            SectReputation.name(sect), at.toShortString()), true);
                    return 1;
                }));
            }
            for (SectCourt.Kind kind : SectCourt.Kind.values()) {
                command = command.then(Commands.literal(kind.sect + "court").executes(context -> {
                    var source = context.getSource();
                    BlockPos at = SectCourt.buildAhead(source.getLevel(), kind, BlockPos.containing(source.getPosition()));
                    source.sendSuccess(() -> Component.translatable("msg.immortalpath.court_raised_about",
                            SectReputation.name(kind.sect), at.toShortString()), true);
                    return 1;
                }));
            }
            event.getDispatcher().register(Commands.literal(ImmortalPath.MODID).then(command));
        });
    }
}
