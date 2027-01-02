package com.immortalpath;

import com.immortalpath.AscensionPassage.Sign;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredBlock;

/**
 * The Flying Immortal Platform: a dais over a sea of cloud, and six bridges to six shores. Whoever outlives the void
 * chooses here where their immortal road begins. Its shape is a function of position, like the isle's.
 */
public class RealmFork {
    public static final ResourceKey<Level> LEVEL = ResourceKey.create(Registries.DIMENSION, id("realm_fork"));

    static final int BASE = 100, RADIUS = 32, FAR = 82, LEDGE = BASE + 12, DOOR = 85, OPEN_FOR = 200;
    /** Where the ship settles, and where feet first touch the stone. */
    static final Vec3 MIRROR = new Vec3(0.5, BASE + 3, 0.5), LANDING = new Vec3(0.5, BASE + 2, 15.5);

    private static ResourceLocation id(String name) {
        return ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, name);
    }

    /** The six shores, from west to east. Saved by their place in this list, so only ever add at the end. */
    public enum Shore {
        BRIGHT_COLD("bright_cold", 0xBFF4FF, Blocks.QUARTZ_BLOCK, Blocks.PRISMARINE_BRICKS, Blocks.SMOOTH_QUARTZ_SLAB),
        GHOST_BLOOD("ghost_blood_rift", 0xC01830, Blocks.OBSIDIAN, Blocks.BONE_BLOCK, Blocks.POLISHED_BLACKSTONE_SLAB),
        BEAST_STAR("beast_star_current", 0xFFB23C, Blocks.CUT_SANDSTONE, Blocks.WAXED_WEATHERED_CUT_COPPER, Blocks.CUT_SANDSTONE_SLAB),
        ASHEN_SPIRE("ashen_spire", 0xFFBA44, Blocks.POLISHED_BASALT, Blocks.WAXED_CUT_COPPER, Blocks.BLACKSTONE_SLAB),
        MIRROR_SEA("pale_lotus", 0xFFC8E4, Blocks.SMOOTH_QUARTZ, Blocks.PINK_STAINED_GLASS, Blocks.QUARTZ_SLAB),
        STAR_GRAVE("star_grave", 0xB28CFF, Blocks.CRYING_OBSIDIAN, Blocks.PURPLE_STAINED_GLASS, Blocks.COBBLED_DEEPSLATE_SLAB);

        public final ResourceKey<Level> level;
        public final int color;
        final Block body, trim, step;
        /** From due north, in radians: the bridges fan over the northern half. */
        final double angle;

        Shore(String level, int color, Block body, Block trim, Block step) {
            this.level = ResourceKey.create(Registries.DIMENSION, id(level));
            this.color = color;
            this.body = body;
            this.trim = trim;
            this.step = step;
            angle = Math.toRadians(-75 + 30 * ordinal());
        }

        /** Out along its bridge, and to the right of one walking it. */
        Vec3 way() {
            return new Vec3(Math.sin(angle), 0, -Math.cos(angle));
        }

        Vec3 at(double along, double y, double across) {
            Vec3 w = way();
            return new Vec3(0.5 + w.x * along - w.z * across, y, 0.5 + w.z * along + w.x * across);
        }

        /** The foot of its arch's opening. */
        Vec3 door() {
            return at(DOOR, LEDGE + 1, 0);
        }

        BlockPos pedestal() {
            return BlockPos.containing(at(DOOR - 8, LEDGE + 1, 4));
        }

        String key() {
            return "shore.immortalpath." + name().toLowerCase(Locale.ROOT);
        }

        public Component title() {
            return Component.translatable(key());
        }

        public Component badge() {
            return Component.translatable(key() + ".badge");
        }

        static Shore of(ResourceKey<Level> level) {
            for (Shore shore : values()) if (shore.level == level) return shore;
            return null;
        }
    }

    public static final DeferredBlock<Pedestal> PEDESTAL = SectContent.BLOCKS.registerBlock("realm_pedestal", Pedestal::new,
            BlockBehaviour.Properties.of().strength(-1, 3600000).sound(SoundType.AMETHYST).noLootTable().noOcclusion()
                    .lightLevel(s -> 12));

    static {
        SectContent.ITEMS.registerSimpleBlockItem(PEDESTAL);
    }

    static void register() {}

    public static class Pedestal extends Block {
        static final IntegerProperty SHORE = IntegerProperty.create("shore", 0, 5);

        public Pedestal(Properties properties) {
            super(properties);
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(SHORE);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (!level.isClientSide) choose(player, Shore.values()[state.getValue(SHORE)]);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
    }

    // ---- the platform's shape ----

    private static BlockState s(Block block) {
        return block.defaultBlockState();
    }

    private static int hash(int x, int y, int z) {
        int h = x * 374761393 + y * 668265263 + z * 1274126177;
        h = (h ^ h >>> 13) * 1274126177;
        return (h ^ h >>> 16) & 0x7FFFFFFF;
    }

    static BlockState block(int x, int y, int z) {
        double r = Math.sqrt(x * x + (double) z * z);
        if (r <= RADIUS + 0.5) {
            BlockState dais = dais(x, y, z, r);
            if (dais != null) return dais;
        }
        for (Shore shore : Shore.values()) {
            Vec3 w = shore.way();
            double along = x * w.x + z * w.z, across = -x * w.z + z * w.x;
            if (along < RADIUS - 3 || along > FAR + 13 || Math.abs(across) > 13) continue;
            BlockState there = bridge(shore, x, y, z, along, across);
            if (there != null) return there;
        }
        return null;
    }

    private static BlockState dais(int x, int y, int z, double r) {
        int top = r < 10.5 ? BASE + 2 : r < 21.5 ? BASE + 1 : BASE;
        if (r <= 5.4) {
            // star-glass, cracked through, over the closed wound
            if (y == top) {
                boolean crack = Math.abs(x * 2 - z) == 1 || Math.abs(x + z * 3 + 1) <= 1 && x > 0 || x == z && x < 0;
                return s(crack ? Blocks.WHITE_STAINED_GLASS : Blocks.TINTED_GLASS);
            }
            if (y < top && y > BASE - 2) return null;
            if (y == BASE - 2) return s(hash(x, y, z) % 4 == 0 ? Blocks.CRYING_OBSIDIAN : Blocks.BLACK_CONCRETE);
        }
        if (y > top) {
            // six blocks of rail, a post, and a gap wherever a bridge or the south stair leaves
            if (r > RADIUS - 0.9 && r <= RADIUS + 0.3) {
                double turn = Math.toDegrees(Math.atan2(x, -z));
                boolean gap = z > 0 && Math.abs(x) <= 4;
                for (Shore shore : Shore.values()) gap |= Math.abs(turn - Math.toDegrees(shore.angle)) < 6.5;
                if (gap) return null;
                boolean post = Math.floorMod(Math.round(turn), 15) < 2;
                if (y == top + 1) return s(post ? Blocks.QUARTZ_PILLAR : Blocks.OXIDIZED_CUT_COPPER);
                return post && y == top + 2 ? s(Blocks.SEA_LANTERN) : null;
            }
            return sentinel(x, y - top - 1, z);
        }
        int under = BASE - 2 - (int) ((RADIUS - r) * 0.55 + hash(x, 0, z) % 3);
        if (y < under) return null;
        if (y < BASE - 1) return s(hash(x, y, z) % 5 == 0 ? Blocks.CALCITE : Blocks.POLISHED_DIORITE);
        if (y < top) return s(Blocks.SMOOTH_QUARTZ);
        // brass on every edge, pale runes set round the middle ring
        if (r > 9.5 && r < 10.5 || r > 20.5 && r < 21.5 || r > RADIUS - 1.6) return s(Blocks.WAXED_CUT_COPPER);
        double turn = Math.toDegrees(Math.atan2(x, -z));
        if (r > 15 && r < 16.4 && Math.floorMod(Math.round(turn), 30) < 4) return s(Blocks.SEA_LANTERN);
        for (Shore shore : Shore.values()) {
            if (r > 11 && Math.abs(turn - Math.toDegrees(shore.angle)) < 40 / r) return s(shore.trim == Blocks.MAGMA_BLOCK ? Blocks.CUT_COPPER : shore.body);
        }
        return s((x + z & 7) == 0 ? Blocks.POLISHED_DIORITE : hash(x, 1, z) % 6 == 0 ? Blocks.CALCITE : Blocks.SMOOTH_QUARTZ);
    }

    /** Two old constructs either side of the south stair, hands folded on their blades. */
    private static BlockState sentinel(int x, int y, int z) {
        int dx = Math.abs(x) - 8, dz = z - 25;
        if (Math.abs(dx) > 2 || Math.abs(dz) > 1 || y < 0 || y > 9) return null;
        Block bronze = hash(x, y, z) % 3 == 0 ? Blocks.WAXED_OXIDIZED_COPPER : Blocks.WAXED_WEATHERED_COPPER;
        if (y == 0) return s(Blocks.POLISHED_DEEPSLATE);
        if (y <= 3) return Math.abs(dx) == 1 && dz == 0 || y == 3 && dz == 0 && dx == 0 ? s(bronze)
                : dx == 0 && dz == 1 ? s(Blocks.WAXED_EXPOSED_COPPER) : null;
        if (y <= 6) {
            if (dz == 0 && Math.abs(dx) <= (y == 6 ? 2 : 1)) return s(y == 5 && dx == 0 ? Blocks.PRISMARINE_BRICKS : bronze);
            if (dz == 1 && dx == 0) return s(y == 4 ? Blocks.WAXED_CUT_COPPER : Blocks.WAXED_EXPOSED_COPPER);
            return Math.abs(dx) == 2 && dz == 0 ? s(bronze) : null;
        }
        if (y == 7) return dx == 0 && dz == 0 ? s(Blocks.CHISELED_DEEPSLATE) : null;
        if (y == 8) return dx == 0 && dz == 0 ? s(Blocks.WAXED_CUT_COPPER) : Math.abs(dx) == 1 && dz == 0 ? s(Blocks.LIGHTNING_ROD) : null;
        return dx == 0 && dz == 0 ? s(Blocks.LIGHTNING_ROD) : null;
    }

    private static BlockState bridge(Shore shore, int x, int y, int z, double along, double across) {
        double side = Math.abs(across);
        double out = Math.hypot(along - FAR, across);
        if (out <= 10.6) {
            BlockState ledge = ledge(shore, x, y, z, along, across, out);
            if (ledge != null) return ledge;
        }
        if (along < RADIUS - 0.5 || along > FAR - 9 || side > 2.6) return null;
        // it climbs in half steps, narrowing nowhere, with nothing under it
        int halves = (int) ((along - RADIUS + 0.5) * 24 / 41);
        int top = BASE + (halves + 1) / 2;
        // the grave's bridge is broken, but never wider than a stride
        if (shore == Shore.STAR_GRAVE && (int) along % 9 == 4 && side > 1) return null;
        if (y == top) {
            if (halves % 2 == 1) return s(shore.step);
            return s(side > 1.7 ? shore.trim == Blocks.MAGMA_BLOCK ? Blocks.CHISELED_POLISHED_BLACKSTONE : shore.trim : shore.body);
        }
        if (y == top - 1) return s(shore.body);
        return y == top + 1 && side > 1.9 && (int) along % 10 == 0 ? s(lamp(shore)) : null;
    }

    private static Block lamp(Shore shore) {
        return switch (shore) {
            case BRIGHT_COLD -> Blocks.SEA_LANTERN;
            case GHOST_BLOOD -> Blocks.SOUL_LANTERN;
            case BEAST_STAR -> Blocks.OCHRE_FROGLIGHT;
            case ASHEN_SPIRE -> MuspelheimBlocks.CORE.get();
            case MIRROR_SEA -> Blocks.PEARLESCENT_FROGLIGHT;
            case STAR_GRAVE -> StarGraveBlocks.GLASS.get();
        };
    }

    private static BlockState ledge(Shore shore, int x, int y, int z, double along, double across, double out) {
        if (y > LEDGE) {
            if (new BlockPos(x, y, z).equals(shore.pedestal())) {
                return PEDESTAL.get().defaultBlockState().setValue(Pedestal.SHORE, shore.ordinal());
            }
            BlockState arch = arch(shore, x, y, z, along - DOOR, across, y - LEDGE);
            return arch != null ? arch : y == LEDGE + 1 ? flora(shore, x, z, across, out) : null;
        }
        int under = LEDGE - 2 - (int) ((10.6 - out) * 0.8 + hash(x, 3, z) % 3);
        if (y < under) return null;
        int pick = hash(x, y, z) % 10;
        if (y < LEDGE) return s(switch (shore) {
            case BRIGHT_COLD -> Blocks.CALCITE;
            case GHOST_BLOOD -> Blocks.BLACKSTONE;
            case BEAST_STAR -> pick < 5 ? Blocks.SANDSTONE : Blocks.STONE;
            case ASHEN_SPIRE -> pick < 2 ? Blocks.MAGMA_BLOCK : Blocks.BASALT;
            case MIRROR_SEA -> PaleLotusBlocks.JADE.get();
            case STAR_GRAVE -> pick < 3 ? Blocks.CRYING_OBSIDIAN : Blocks.OBSIDIAN;
        });
        boolean walk = Math.abs(across) < 1.8;
        return s(switch (shore) {
            case BRIGHT_COLD -> walk ? Blocks.SMOOTH_QUARTZ : pick < 4 ? Blocks.SNOW_BLOCK : Blocks.CALCITE;
            case GHOST_BLOOD -> walk ? Blocks.POLISHED_BLACKSTONE : pick < 5 ? Blocks.CRIMSON_NYLIUM : Blocks.SOUL_SOIL;
            case BEAST_STAR -> walk ? Blocks.CUT_SANDSTONE : pick < 6 ? Blocks.MOSS_BLOCK : Blocks.GRASS_BLOCK;
            case ASHEN_SPIRE -> walk ? Blocks.POLISHED_BLACKSTONE_BRICKS : pick < 2 ? Blocks.MAGMA_BLOCK : Blocks.TUFF;
            case MIRROR_SEA -> walk || out > 8.8 ? Blocks.SMOOTH_QUARTZ : Blocks.WATER;
            case STAR_GRAVE -> walk ? Blocks.POLISHED_DEEPSLATE : pick < 4 ? Blocks.END_STONE : Blocks.OBSIDIAN;
        });
    }

    private static BlockState flora(Shore shore, int x, int z, double across, double out) {
        if (Math.abs(across) < 2.4 || out > 9.4) return null;
        int pick = hash(x, 9, z) % 22;
        return switch (shore) {
            case BRIGHT_COLD -> pick == 0 ? s(Blocks.SEA_LANTERN) : null;
            case GHOST_BLOOD -> pick == 0 ? s(Blocks.SOUL_LANTERN) : pick < 5 ? s(Blocks.CRIMSON_ROOTS) : null;
            case BEAST_STAR -> pick == 0 ? s(Blocks.OCHRE_FROGLIGHT) : pick < 4 ? s(Blocks.MOSS_CARPET) : null;
            case ASHEN_SPIRE -> pick < 2 ? s(Blocks.BASALT) : null;
            case MIRROR_SEA -> out < 8.6 && pick < 4 ? s(Blocks.LILY_PAD) : null;
            case STAR_GRAVE -> pick < 2 ? s(Blocks.AMETHYST_CLUSTER) : null;
        };
    }

    /** Six gateways, each with its own outline. {@code d} is depth from the middle of the arch, {@code v} height over the ledge. */
    private static BlockState arch(Shore shore, int x, int y, int z, double d, double b, int v) {
        if (Math.abs(d) > 1.6) return null;
        double side = Math.abs(b);
        int pick = hash(x, y, z) % 10;
        boolean trim = Math.abs(d) < 0.6;
        return switch (shore) {
            case BRIGHT_COLD -> {
                if (v <= 10 && side >= 3.4 && side <= 5) yield s(v == 1 || v == 10 ? Blocks.CHISELED_QUARTZ_BLOCK : Blocks.QUARTZ_PILLAR);
                if (v == 11 && side <= 6) yield s(Blocks.QUARTZ_BLOCK);
                // an upturned roof of azure tile
                if (v >= 12 && v <= 14 && side <= 8.4 - (v - 12) * 2.4) yield s(Blocks.WARPED_PLANKS);
                yield v == 13 && side > 7.4 && side <= 8.6 || v == 15 && side < 1 ? s(Blocks.GOLD_BLOCK) : null;
            }
            case GHOST_BLOOD -> {
                // two horns that lean together and never meet
                double lean = 4.6 + Math.sin(v * 0.22) * 1.6 - Math.max(0, v - 9) * 0.55;
                yield v <= 15 && Math.abs(side - lean) < 1.5 - v * 0.055 ? s(v > 11 || pick < 2 ? Blocks.BONE_BLOCK : Blocks.OBSIDIAN) : null;
            }
            case BEAST_STAR -> {
                if (v <= 11 && side >= 3.3 && side <= 6) yield s(v % 4 == 0 && trim ? shore.trim : pick < 2 ? Blocks.MOSSY_COBBLESTONE : Blocks.CUT_SANDSTONE);
                if (v >= 11 && v <= 15 && side <= 6.4 - (v - 11) * 0.5) {
                    // a beast's face in the lintel
                    if (v == 13 && side > 1.4 && side < 2.8 && Math.abs(d) > 0.6) yield s(Blocks.OCHRE_FROGLIGHT);
                    yield s(v == 11 && (int) side % 2 == 1 ? Blocks.BONE_BLOCK : pick < 3 ? Blocks.CHISELED_SANDSTONE : shore.trim);
                }
                yield null;
            }
            case ASHEN_SPIRE -> {
                double wide = 6.2 - v * 0.14 + (pick - 5) * 0.06;
                if (side >= 3.2 && side <= wide && v <= 14 || v >= 10 && v <= 13 && side <= 4) yield s(pick < 2 && trim ? Blocks.MAGMA_BLOCK : Blocks.POLISHED_BLACKSTONE_BRICKS);
                yield v > 13 && v < 19 && Math.abs(side - 4.6) < 1.2 - (v - 13) * 0.2 ? s(Blocks.POLISHED_BASALT) : null;
            }
            case MIRROR_SEA -> {
                // a moon gate
                double ring = Math.hypot(b, v - 6);
                if (ring >= 5 && ring <= 6.7) yield s(trim && pick < 4 ? PaleLotusBlocks.PANE.get() : PaleLotusBlocks.JADE.get());
                yield null;
            }
            case STAR_GRAVE -> {
                if (pick == 0 || v == 6 && b > 0 || v == 9 && b < 0) yield null;
                if (v <= 13 && side >= 3.3 && side <= 5.2 || v >= 11 && v <= 13 && side <= 4) yield s(pick < 4 ? Blocks.CRYING_OBSIDIAN : pick < 6 ? StarGraveBlocks.GLASS.get() : Blocks.OBSIDIAN);
                yield v == 16 && side < 2 ? s(Blocks.OBSIDIAN) : null;
            }
        };
    }

    // ---- arriving ----

    static void arrive(Player player) {
        // the story's last step belongs to the arrival, not to the gate
        StoryArc.cross(player);
        ServerLevel level = player.getServer() == null ? null : player.getServer().getLevel(LEVEL);
        if (level != null && player instanceof ServerPlayer server) {
            server.teleportTo(level, LANDING.x + player.getRandom().nextInt(5) - 2, LANDING.y, LANDING.z, 180, 0);
            AscensionPassage.send(player, new AscensionPassage.Fx(Sign.SHATTER.ordinal(), MIRROR.x, MIRROR.y, MIRROR.z, 1, 0, 140));
        }
        player.setDeltaMovement(Vec3.ZERO);
        player.fallDistance = 0;
        player.setHealth(player.getMaxHealth());
        Cultivation c = Cultivation.of(player);
        c.energy = c.maxEnergy();
        player.displayClientMessage(Component.translatable("msg.immortalpath.fork_arrival").withStyle(ChatFormatting.GOLD), false);
        Network.sync(player);
    }

    // ---- choosing ----

    private static final Map<Shore, Long> OPEN = new EnumMap<>(Shore.class);

    /** Check every traveller, including followers. */
    static boolean opens(Player player, Shore shore) {
        return shore != Shore.MIRROR_SEA || DeepSeaSystem.admitted(player);
    }

    static boolean choose(Player player, Shore shore) {
        if (!opens(player, shore)) {
            Progression.tell(player, "shore_sealed");
            return false;
        }
        Cultivation.of(player).passage.entry = shore.ordinal() + 1;
        Network.sync(player);
        if (player.level() instanceof ServerLevel level) {
            OPEN.put(shore, level.getGameTime() + OPEN_FOR);
            Vec3 door = shore.door();
            AscensionPassage.show(level, Sign.WALL, door, shore.ordinal(), shore.angle, OPEN_FOR);
            level.playSound(null, door.x, door.y, door.z, SoundEvents.END_PORTAL_SPAWN, SoundSource.PLAYERS, 0.5f, 1.4f);
            for (ServerPlayer other : level.players()) {
                other.displayClientMessage(Component.translatable("msg.immortalpath.shore_open", shore.title(), OPEN_FOR / 20), false);
            }
        }
        return true;
    }

    static boolean open(Level level, Shore shore) {
        Long until = OPEN.get(shore);
        return until != null && level.getGameTime() < until;
    }

    /** Whether someone standing here is in that arch. */
    static boolean within(Shore shore, Vec3 at) {
        Vec3 w = shore.way();
        double along = (at.x - 0.5) * w.x + (at.z - 0.5) * w.z, across = -(at.x - 0.5) * w.z + (at.z - 0.5) * w.x;
        return Math.abs(along - DOOR) < 1.4 && Math.abs(across) < 3.4 && at.y > LEDGE && at.y < LEDGE + 10;
    }

    /** What its shore recognises in a cultivator. */
    static boolean resonates(Player player, Shore shore) {
        Cultivation c = Cultivation.of(player);
        DaoPath.Path path = DaoPath.of(c);
        Foundation.Grade grade = Foundation.locked(c);
        return switch (shore) {
            case BRIGHT_COLD -> Karma.righteous(c);
            case GHOST_BLOOD -> Karma.demonic(c) || c.banner.souls > 0 || (c.masters & 1 << SectCourt.Kind.GHOST.ordinal()) != 0;
            case BEAST_STAR -> path == DaoPath.Path.EARTH || grade == Foundation.Grade.HIGH || grade == Foundation.Grade.PEAK
                    || ElementalRite.count(c) == ElementalRite.Element.values().length;
            case ASHEN_SPIRE -> Alchemy.level(c) >= 5;
            case MIRROR_SEA -> path == DaoPath.Path.HEART || path == DaoPath.Path.HEAVEN;
            case STAR_GRAVE -> grade == Foundation.Grade.PEAK;
        };
    }

    /** Steps through an open arch. */
    static boolean travel(Player player, Shore shore) {
        Cultivation c = Cultivation.of(player);
        if(!opens(player,shore)) return false;
        boolean first = c.passage.arrived > 0;
        c.passage.entry = shore.ordinal() + 1;
        c.passage.arrived = 0;
        if (first) bless(player, shore);
        return land(player, shore);
    }

    /** A gift that fits the shore: ten minutes of it, or twenty where the shore knows its own. */
    static void bless(Player player, Shore shore) {
        boolean known = resonates(player, shore);
        int ticks = known ? 24000 : 12000;
        var gift = switch (shore) {
            case BRIGHT_COLD -> MobEffects.LUCK;
            case GHOST_BLOOD -> MobEffects.DAMAGE_BOOST;
            case BEAST_STAR -> MobEffects.HEALTH_BOOST;
            case ASHEN_SPIRE -> MobEffects.FIRE_RESISTANCE;
            case MIRROR_SEA -> MobEffects.NIGHT_VISION;
            case STAR_GRAVE -> MobEffects.MOVEMENT_SPEED;
        };
        player.addEffect(new MobEffectInstance(gift, ticks, 0, true, false, true));
        Cultivation.addTraining(player, known ? 100 : 40);
        player.displayClientMessage(Component.translatable(known ? "msg.immortalpath.blessing_known" : "msg.immortalpath.blessing",
                shore.title()).withStyle(ChatFormatting.AQUA), false);
    }

    /** Sets a player down on a shore they have already chosen, or are choosing now. */
    static boolean land(Player player, Shore shore) {
        if(!opens(player,shore)) { Progression.tell(player,"shore_sealed"); return false; }
        ServerLevel to = player.getServer() == null ? null : player.getServer().getLevel(shore.level);
        if (to == null || !(player instanceof ServerPlayer server)) return false;
        BlockPos at = shore == Shore.BRIGHT_COLD ? BrightColdDimension.ARRIVAL : ImmortalShores.landing(shore);
        if (shore == Shore.MIRROR_SEA) at=DeepSeaSystem.safeDock(to,at);
        if (shore == Shore.ASHEN_SPIRE) at = MuspelheimDimension.safeArrival(to);
        if (shore == Shore.BEAST_STAR) at = BeastStarDimension.safeLanding(to);
        server.teleportTo(to, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 180, 0);
        player.fallDistance = 0;
        to.playSound(null, at, SoundEvents.PORTAL_TRAVEL, SoundSource.PLAYERS, 0.4f, 1.4f);
        player.displayClientMessage(shore.title().copy().withStyle(ChatFormatting.BOLD), true);
        ImmortalShores.greet(player, shore);
        if(shore==Shore.MIRROR_SEA) DeepSeaSystem.arrive(server);
        if(shore==Shore.STAR_GRAVE) StarGraveQualification.arrive(server);
        return true;
    }

    // ---- keeping the peace ----

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != LEVEL || OPEN.isEmpty()) return;
        for (Shore shore : Shore.values()) {
            if (!open(level, shore)) continue;
            for (ServerPlayer player : List.copyOf(level.players())) {
                if (!player.isSpectator() && within(shore, player.position())) travel(player, shore);
            }
        }
    }

    /** No one falls from here: the cloud lifts them back to the nearest edge. */
    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && player.level().dimension() == LEVEL
                && !player.isSpectator() && player.getY() < BASE - 14) {
            Vec3 back = edge(player.position());
            player.teleportTo(back.x, back.y, back.z);
            player.setDeltaMovement(Vec3.ZERO);
            player.hurtMarked = true;
            player.fallDistance = 0;
            player.serverLevel().sendParticles(ParticleTypes.CLOUD, back.x, back.y + 0.4, back.z, 50, 0.8, 0.5, 0.8, 0.06);
        }
    }

    /** The nearest safe stone of the dais. */
    static Vec3 edge(Vec3 from) {
        double r = Math.max(1, Math.hypot(from.x, from.z));
        double keep = Mth.clamp(r, 12, 28);
        return new Vec3(from.x / r * keep, BASE + (keep < 21.5 ? 2 : 1), from.z / r * keep);
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        OPEN.clear();
    }
}
