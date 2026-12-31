package com.immortalpath;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

import java.util.Optional;

/**
 * The Stillwater Pendant: a relic that sinks into the soul of whoever claims it, survives their deaths,
 * and opens a small world of their own where training runs faster and a remnant spirit teaches.
 */
public class Artifact {
    public static final ResourceKey<Level> SANCTUM = ResourceKey.create(Registries.DIMENSION,
            ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "inner_sanctum"));
    /** Training counts this many times over inside the sanctum. */
    public static final int TIME_FLOW = 2;
    private static final int FLOOR_Y = 63, SPACING = 512;
    /** Garden tiles around the centre where spirit herbs grow back. */
    private static final int[][] GARDEN = {{3, 2}, {2, 3}, {3, 3}, {4, 2}, {-3, 2}, {-2, 3}, {-3, 3}, {-4, 2}};

    public static final DeferredItem<PendantItem> PENDANT = SectContent.ITEMS.register("stillwater_pendant", PendantItem::new);
    public static final DeferredHolder<EntityType<?>, EntityType<RemnantSpirit>> SPIRIT = SectContent.ENTITIES.register(
            "remnant_spirit", () -> EntityType.Builder.of(RemnantSpirit::new, MobCategory.MISC)
                    .sized(0.6f, 1.95f).clientTrackingRange(8).build("remnant_spirit"));

    static void register(IEventBus modBus) {
        modBus.addListener((EntityAttributeCreationEvent event) ->
                event.put(SPIRIT.get(), Mob.createMobAttributes().build()));
    }

    public static boolean inside(Player player) {
        return player.level().dimension() == SANCTUM;
    }

    /** The middle of this soul's platform floor. */
    public static BlockPos centre(Cultivation c) {
        return new BlockPos(c.sanctum * SPACING, FLOOR_Y, 0);
    }

    /** The sanctum key: steps into the pendant's world, or back out. */
    public static boolean toggle(Player user) {
        if (!(user instanceof ServerPlayer player)) return false;
        Cultivation c = Cultivation.of(player);
        if (c.sanctum == 0) return refuse(player, "no_sanctum");
        // nobody steps out of a crossing
        if (AscensionPassage.sacred(player.level()) || AscensionPassage.crushing(player)) return refuse(player, "sanctum_void");
        if (inside(player)) {
            leave(player, c);
        } else {
            if (player.getLastHurtByMob() != null && player.tickCount - player.getLastHurtByMobTimestamp() < 100) {
                return refuse(player, "sanctum_combat");
            }
            ServerLevel sanctum = player.server.getLevel(SANCTUM);
            if (sanctum == null) return refuse(player, "sanctum_missing");
            // a first visit to the furnished abode comes with a post to practise on
            if (build(sanctum, centre(c))) player.getInventory().placeItemBackInInventory(SparringPost.ITEM.toStack());
            c.returnPos = Optional.of(GlobalPos.of(player.level().dimension(), player.blockPosition()));
            move(player, sanctum, centre(c).above());
        }
        Network.sync(player);
        return true;
    }

    private static boolean refuse(Player player, String reason) {
        player.displayClientMessage(Component.translatable("msg.immortalpath." + reason), true);
        return false;
    }

    private static void leave(ServerPlayer player, Cultivation c) {
        ServerLevel level = c.returnPos.map(p -> player.server.getLevel(p.dimension())).orElse(null);
        BlockPos pos = c.returnPos.map(GlobalPos::pos).orElse(null);
        if (level == null || level.dimension() == SANCTUM) {
            level = player.server.overworld();
            pos = level.getSharedSpawnPos();
        }
        c.returnPos = Optional.empty();
        move(player, level, pos);
    }

    private static void move(ServerPlayer player, ServerLevel level, BlockPos pos) {
        player.stopRiding();
        player.teleportTo(level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, player.getYRot(), player.getXRot());
        player.fallDistance = 0;
        level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.5f, 0.6f);
    }

    /**
     * Raises the abode once: the old platform, then the cave about it. Each has its own bedrock mark under the centre,
     * so an abode from before the cave is furnished on its next visit. True when the cave was just raised.
     */
    static boolean build(ServerLevel level, BlockPos centre) {
        if (!level.getBlockState(centre.below(2)).is(Blocks.BEDROCK)) platform(level, centre);
        BlockPos marker = centre.below(3);
        if (level.getBlockState(marker).is(Blocks.BEDROCK)) return false;
        cave(level, centre);
        anchors(level, centre);
        level.setBlockAndUpdate(marker, Blocks.BEDROCK.defaultBlockState());
        return true;
    }

    /** Floor, walls and an overhanging roof with the sky open at the middle. Only fills air: nothing built is lost. */
    private static void cave(ServerLevel level, BlockPos centre) {
        Block[] rock = {Blocks.DEEPSLATE, Blocks.TUFF, Blocks.COBBLED_DEEPSLATE, Blocks.STONE, Blocks.MOSSY_COBBLESTONE};
        for (int x = -15; x <= 15; x++) {
            for (int z = -15; z <= 15; z++) {
                int d = x * x + z * z;
                if (d > 240) continue;
                int grain = Math.floorMod(x * 31 + z * 17 + x * z, 97);
                Block stone = rock[grain % rock.length];
                fill(level, centre.offset(x, 0, z), d <= 156 ? Blocks.MOSS_BLOCK : stone);
                fill(level, centre.offset(x, -1, z), Blocks.DEEPSLATE);
                if (d > 169) {
                    for (int y = 1; y <= 5 + grain % 3; y++) {
                        fill(level, centre.offset(x, y, z), y == 2 && grain % 11 == 0 ? Blocks.SHROOMLIGHT : stone);
                    }
                }
                if (d > 120) fill(level, centre.offset(x, 6 + (d > 170 ? 1 : 0), z), stone);
            }
        }
    }

    /** One marker for each of the five energies, far enough apart that each is sat with in turn. */
    private static void anchors(ServerLevel level, BlockPos centre) {
        fill(level, centre.offset(0, 1, -10), Blocks.ANVIL);
        fill(level, centre.offset(10, 1, -3), Blocks.STRIPPED_OAK_LOG);
        level.setBlockAndUpdate(centre.offset(10, 2, -3), Blocks.AZALEA_LEAVES.defaultBlockState()
                .setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true));
        level.setBlockAndUpdate(centre.offset(6, 0, 8), Blocks.WATER.defaultBlockState());
        fill(level, centre.offset(-6, 1, 8), Blocks.CAMPFIRE);
        fill(level, centre.offset(-10, 1, -3), Blocks.PACKED_MUD);
    }

    private static void fill(ServerLevel level, BlockPos pos, Block block) {
        if (level.getBlockState(pos).isAir()) level.setBlockAndUpdate(pos, block.defaultBlockState());
    }

    private static void platform(ServerLevel level, BlockPos centre) {
        BlockPos marker = centre.below(2);
        for (int x = -6; x <= 6; x++) {
            for (int z = -6; z <= 6; z++) {
                int d = x * x + z * z;
                if (d > 42) continue;
                Block top = d > 30 ? Blocks.POLISHED_DEEPSLATE : Blocks.MOSS_BLOCK;
                level.setBlockAndUpdate(centre.offset(x, 0, z), top.defaultBlockState());
                if (d <= 30) level.setBlockAndUpdate(centre.offset(x, -1, z), Blocks.DEEPSLATE.defaultBlockState());
            }
        }
        level.setBlockAndUpdate(marker, Blocks.BEDROCK.defaultBlockState());
        for (int[] lamp : new int[][]{{6, 0}, {-6, 0}, {0, 6}, {0, -6}}) {
            level.setBlockAndUpdate(centre.offset(lamp[0], 1, lamp[1]), Blocks.SOUL_LANTERN.defaultBlockState());
        }
        for (int i = 0; i < GARDEN.length; i += 2) plant(level, centre, i);
    }

    private static void plant(ServerLevel level, BlockPos centre, int spot) {
        BlockPos pos = centre.offset(GARDEN[spot][0], 1, GARDEN[spot][1]);
        Block herb = GARDEN[spot][0] > 0 ? Wild.DEW_GRASS.get() : Wild.VENOM_LILY.get();
        if (level.getBlockState(pos).isAir() && herb.defaultBlockState().canSurvive(level, pos)) {
            level.setBlockAndUpdate(pos, herb.defaultBlockState());
        }
    }

    /** Keeps a visitor safe: catches falls, calls up the mentor and lets the garden grow. */
    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !inside(player) || player.tickCount % 10 != 0) return;
        ServerLevel level = player.serverLevel();
        Cultivation c = Cultivation.of(player);
        if (c.sanctum == 0) { // progress was reset while inside
            leave(player, c);
            return;
        }
        BlockPos centre = centre(c);
        if (player.getY() < FLOOR_Y - 15) move(player, level, centre.above());
        summonSpirit(level, centre);
        if (player.tickCount % 600 == 0) plant(level, centre, player.getRandom().nextInt(GARDEN.length));
    }

    /** The spirit is never saved to disk, so it is raised again whenever its sanctum has a visitor. */
    private static void summonSpirit(ServerLevel level, BlockPos centre) {
        BlockPos at = centre.offset(0, 1, -4);
        if (!level.isPositionEntityTicking(at)
                || !level.getEntitiesOfClass(RemnantSpirit.class, new net.minecraft.world.phys.AABB(at).inflate(8)).isEmpty()) {
            return;
        }
        RemnantSpirit spirit = SPIRIT.get().spawn(level, at, MobSpawnType.MOB_SUMMONED);
        if (spirit != null) {
            spirit.setCustomName(Component.translatable("entity.immortalpath.spirit_name"));
            spirit.setCustomNameVisible(true);
        }
    }

    public static class PendantItem extends Item {
        public PendantItem() {
            super(new Item.Properties().stacksTo(1).fireResistant());
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (!level.isClientSide && bind(player)) stack.consume(1, player);
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }

        /** Returns false if this soul already holds a sanctum. */
        public static boolean bind(Player player) {
            Cultivation c = Cultivation.of(player);
            MinecraftServer server = player.getServer();
            if (server == null) return false;
            if (c.sanctum != 0) return refuse(player, "sanctum_bound");
            c.sanctum = Sanctums.next(server);
            player.displayClientMessage(Component.translatable("msg.immortalpath.sanctum_claimed"), false);
            Network.sync(player);
            return true;
        }

        @Override
        public boolean isFoil(ItemStack stack) {
            return true;
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context,
                                    java.util.List<Component> lines, net.minecraft.world.item.TooltipFlag flag) {
            lines.add(Component.translatable("item.immortalpath.stillwater_pendant.lore")
                    .withStyle(net.minecraft.ChatFormatting.DARK_AQUA, net.minecraft.ChatFormatting.ITALIC));
        }
    }

    /** Counts the sanctums handed out in this world, so no two souls share one. */
    public static class Sanctums extends SavedData {
        private int count;

        static int next(MinecraftServer server) {
            Sanctums data = server.overworld().getDataStorage().computeIfAbsent(
                    new SavedData.Factory<>(Sanctums::new, Sanctums::load), "immortalpath_sanctums");
            data.count++;
            data.setDirty();
            return data.count;
        }

        private static Sanctums load(CompoundTag tag, HolderLookup.Provider registries) {
            Sanctums data = new Sanctums();
            data.count = tag.getInt("count");
            return data;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            tag.putInt("count", count);
            return tag;
        }
    }

    /** What is left of an old cultivator. Teaches one art for each beast core brought to it. */
    public static class RemnantSpirit extends Mob {
        public RemnantSpirit(EntityType<? extends Mob> type, Level level) {
            super(type, level);
            setNoGravity(true);
        }

        @Override
        protected void registerGoals() {
            goalSelector.addGoal(1, new LookAtPlayerGoal(this, Player.class, 16, 1f));
        }

        @Override
        public boolean isInvulnerableTo(DamageSource source) {
            return !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY);
        }

        @Override
        public boolean isPushable() {
            return false;
        }

        @Override
        public boolean shouldBeSaved() {
            return false;
        }

        @Override
        public boolean removeWhenFarAway(double distance) {
            return false;
        }

        @Override
        protected InteractionResult mobInteract(Player player, InteractionHand hand) {
            if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
            if (!level().isClientSide) teach(player);
            return InteractionResult.sidedSuccess(level().isClientSide);
        }

        /** Gives a lesson for a beast core, or advice if there is nothing to teach. Returns the art taught. */
        public static Skills.Skill teach(Player player) {
            Cultivation c = Cultivation.of(player);
            Skills.Skill lesson = null;
            boolean moreLater = false;
            for (Skills.Skill skill : Skills.Skill.values()) {
                // the supreme art and the Thunder Court's arts are only learned from their own manuals
                if (skill == Skills.Skill.QI_EDGE || skill == Skills.Skill.VOID_ECLIPSE || skill.exclusive() || c.knows(skill)) continue;
                if (c.rank() >= skill.rank) {
                    lesson = skill;
                    break;
                }
                moreLater = true;
            }
            if (lesson == null) {
                say(player, moreLater ? "advice_rank" : c.toxicity >= 50 ? "advice_toxin"
                        : c.awakened ? "advice_awakened" : "advice_awaken");
                return null;
            }
            for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                ItemStack stack = player.getInventory().getItem(i);
                if (!stack.is(Wild.BEAST_CORE.get())) continue;
                stack.shrink(1);
                Cultivation.learn(player, lesson);
                say(player, "lesson");
                return lesson;
            }
            say(player, "lesson_cost");
            return null;
        }

        private static void say(Player player, String line) {
            player.displayClientMessage(Component.translatable("chat.type.text",
                    Component.translatable("entity.immortalpath.spirit_name"),
                    Component.translatable("spirit.immortalpath." + line)), false);
        }
    }
}
