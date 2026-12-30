package com.immortalpath;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The people of the road, the rumors they carry and the errands they ask. */
public class Wanderers {
    public static final DeferredHolder<EntityType<?>, EntityType<Folk>> FOLK = SectContent.ENTITIES.register("folk",
            () -> EntityType.Builder.of(Folk::new, MobCategory.CREATURE).sized(0.6f, 1.95f).clientTrackingRange(8).build("folk"));

    public static final DeferredItem<BandageItem> BANDAGE = SectContent.ITEMS.register("bandage", BandageItem::new);
    public static final DeferredItem<Wild.PillItem> STAMINA_PILL = SectContent.ITEMS.register("stamina_pill",
            () -> new Wild.PillItem(10, player -> {
                Cultivation c = Cultivation.of(player);
                c.energy = Math.min(c.maxEnergy(), c.energy + 40);
            }));
    /** Forbidden: comprehension bought with blood. */
    public static final DeferredItem<Wild.PillItem> BLOOD_PILL = SectContent.ITEMS.register("blood_frenzy_pill",
            () -> new Wild.PillItem(40, player -> {
                Cultivation.addTraining(player, 150);
                Karma.shift(player, -50);
            }));
    public static final DeferredItem<RumorItem> RUMOR_SCROLL = SectContent.ITEMS.register("rumor_scroll", RumorItem::new);
    public static final DeferredItem<WayfinderItem> WAYFINDER = SectContent.ITEMS.register("wayfinder_talisman", WayfinderItem::new);

    /** The kinds of errand. */
    public static final String HERBS = "herbs", BANDITS = "bandits", BEAST = "beast";

    static void register(IEventBus modBus) {
        modBus.addListener((EntityAttributeCreationEvent event) -> event.put(FOLK.get(),
                net.minecraft.world.entity.Mob.createMobAttributes()
                        .add(Attributes.MAX_HEALTH, 40)
                        .add(Attributes.ATTACK_DAMAGE, 6)
                        .add(Attributes.MOVEMENT_SPEED, 0.3)
                        .add(Attributes.FOLLOW_RANGE, 20)
                        .build()));
    }

    // ---- the injured ----

    /** A mending pill or antidote, given to someone who needs it. */
    static void tend(Player player, Folk patient, ItemStack held) {
        if (!held.is(Wild.MENDING_PILL.get()) && !held.is(Wild.ANTIDOTE_PILL.get())) {
            player.displayClientMessage(Component.translatable("msg.immortalpath.needs_medicine"), false);
            return;
        }
        held.consume(1, player);
        player.displayClientMessage(Component.translatable("msg.immortalpath.tended"), false);
        SectReputation.add(player, patient.sect(), 75);
        Karma.shift(player, 50);
        Progression.insight(player, 5);
        seek(player);
        if (patient.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.HEART, patient.getX(), patient.getY() + 1.6, patient.getZ(), 6, 0.4, 0.3, 0.4, 0);
        }
        patient.discard();
    }

    // ---- errands ----

    static int wanted(String kind) {
        return kind.equals(HERBS) ? 4 : kind.equals(BANDITS) ? 5 : 1;
    }

    /** Asks for work, or reports on the work in hand. {@code sect} is empty when a wanderer is asked. */
    public static void errand(Player player, String sect) {
        Social s = Cultivation.of(player).social;
        if (s.errand.isEmpty()) {
            String[] kinds = {HERBS, BANDITS, BEAST};
            take(player, kinds[player.getRandom().nextInt(kinds.length)], sect);
            return;
        }
        if (s.errand.equals(HERBS) && herbs(player) >= wanted(HERBS)) {
            payHerbs(player);
            s.errandCount = wanted(HERBS);
        }
        if (s.errandCount >= wanted(s.errand)) reward(player);
        else tell(player, s);
    }

    public static boolean take(Player player, String kind, String sect) {
        Social s = Cultivation.of(player).social;
        if (!s.errand.isEmpty()) return false;
        s.errand = kind;
        s.errandSect = sect;
        s.errandCount = 0;
        tell(player, s);
        Network.sync(player);
        return true;
    }

    private static void tell(Player player, Social s) {
        player.displayClientMessage(Component.translatable("errand.immortalpath." + s.errand, s.errandCount, wanted(s.errand)), false);
    }

    private static boolean herb(ItemStack stack) {
        return stack.is(Wild.DEW_GRASS.get().asItem()) || stack.is(Wild.VENOM_LILY.get().asItem());
    }

    private static int herbs(Player player) {
        int count = 0;
        for (ItemStack stack : player.getInventory().items) if (herb(stack)) count += stack.getCount();
        return count;
    }

    private static void payHerbs(Player player) {
        int owed = wanted(HERBS);
        for (ItemStack stack : player.getInventory().items) {
            if (owed == 0) return;
            if (!herb(stack)) continue;
            int taken = Math.min(owed, stack.getCount());
            stack.shrink(taken);
            owed -= taken;
        }
    }

    private static void reward(Player player) {
        Social s = Cultivation.of(player).social;
        String sect = s.errandSect;
        s.errand = "";
        s.errandSect = "";
        s.errandCount = 0;
        player.displayClientMessage(Component.translatable("msg.immortalpath.errand_done"), false);
        if (!sect.isEmpty()) SectReputation.add(player, sect, 60);
        Karma.shift(player, sect.isEmpty() || SectReputation.alignment(sect) >= 0 ? 30 : 0);
        Cultivation.addTraining(player, 40);
        Alchemy.addXp(player, 5);
        ItemStack pay = new ItemStack(SectReputation.SPIRIT_STONE.get(), 6);
        if (!player.getInventory().add(pay)) player.drop(pay, false);
        Network.sync(player);
    }

    private static final java.util.Set<String> BEASTS = java.util.Set.of(
            "cinder_boar", "mire_widow", "crag_ape", "gale_wolf", "stone_tortoise", "thunder_hawk");

    @SubscribeEvent
    public static void onKill(LivingDeathEvent event) {
        if (!(event.getSource().getEntity() instanceof Player player) || player.level().isClientSide) return;
        Social s = Cultivation.of(player).social;
        LivingEntity dead = event.getEntity();
        int worth = 0;
        if (s.errand.equals(BANDITS) && dead instanceof Foes.Bandit) worth = dead.getType() == Foes.CHIEFTAIN.get() ? 5 : 1;
        if (s.errand.equals(BEAST) && BEASTS.contains(
                net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(dead.getType()).getPath())) worth = 1;
        if (worth == 0 || s.errandCount >= wanted(s.errand)) return;
        s.errandCount = Math.min(wanted(s.errand), s.errandCount + worth);
        if (s.errandCount >= wanted(s.errand)) {
            player.displayClientMessage(Component.translatable("msg.immortalpath.errand_ready"), false);
        }
        Network.sync(player);
    }

    // ---- rumors ----

    private static final String[] BEARINGS =
            {"north", "northeast", "east", "southeast", "south", "southwest", "west", "northwest"};

    /** The eighth of the compass that lies {@code dx} east and {@code dz} south. */
    static String bearing(double dx, double dz) {
        double angle = Math.atan2(dx, -dz);
        return BEARINGS[Math.floorMod(Math.round((float) (angle / (Math.PI / 4))), 8)];
    }

    static String band(double distance) {
        return distance < 600 ? "near" : distance < 1500 ? "some_way" : distance < 3000 ? "far" : "very_far";
    }

    /** The rumor as a sentence, told from where the listener stands. */
    public static Component describe(Social.Rumor rumor, double x, double z) {
        double dx = rumor.x() - x, dz = rumor.z() - z;
        return Component.translatable("rumor.immortalpath." + rumor.sect(),
                Component.translatable("bearing.immortalpath." + bearing(dx, dz)),
                Component.translatable("band.immortalpath." + band(Math.sqrt(dx * dx + dz * dz))));
    }

    /** Writes a rumor into the character sheet and says it aloud. */
    public static void record(Player player, String sect, int x, int z) {
        Social s = Cultivation.of(player).social;
        s.rumors.removeIf(r -> r.sect().equals(sect));
        Social.Rumor rumor = new Social.Rumor(sect, x, z);
        s.rumors.add(rumor);
        player.displayClientMessage(describe(rumor, player.getX(), player.getZ()), false);
        Network.sync(player);
    }

    /** A court has been stood in: no more rumors are needed of it. */
    static void visit(Player player, SectCourt.Kind kind) {
        Social s = Cultivation.of(player).social;
        if ((s.visited & 1 << kind.ordinal()) != 0) return;
        s.visited |= 1 << kind.ordinal();
        s.rumors.removeIf(r -> r.sect().equals(kind.sect));
        Network.sync(player);
    }

    private record Candidate(SectCourt.Kind kind, Holder<Structure> structure, StructurePlacement placement, ChunkPos chunk) {}

    private record Search(ServerLevel level, ArrayDeque<Candidate> left) {}

    private static final Map<UUID, Search> SEARCHES = new HashMap<>();

    /**
     * Looks for the nearest court not yet stood in or heard of. One place is tried each tick, because working out
     * whether a court stands there reads the land and doing them all at once would freeze the server.
     */
    public static boolean seek(Player player) {
        if (!(player.level() instanceof ServerLevel here) || SEARCHES.containsKey(player.getUUID())) return false;
        ServerLevel level = here.getServer().overworld();
        Social s = Cultivation.of(player).social;
        List<Candidate> candidates = new ArrayList<>();
        int chunkX = player.blockPosition().getX() >> 4, chunkZ = player.blockPosition().getZ() >> 4;
        var structures = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        for (SectCourt.Kind kind : SectCourt.Kind.values()) {
            if ((s.visited & 1 << kind.ordinal()) != 0 || s.rumors.stream().anyMatch(r -> r.sect().equals(kind.sect))) continue;
            var key = ResourceKey.create(Registries.STRUCTURE,
                    ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, kind.sect + "_court"));
            var structure = structures.getHolder(key);
            if (structure.isEmpty() || !level.getServer().getWorldData().worldGenOptions().generateStructures()) continue;
            for (StructurePlacement placement : level.getChunkSource().getGeneratorState()
                    .getPlacementsForStructure(structure.get())) {
                if (!(placement instanceof RandomSpreadStructurePlacement spread)) continue;
                for (int i = -3; i <= 3; i++) {
                    for (int j = -3; j <= 3; j++) {
                        ChunkPos at = spread.getPotentialStructureChunk(level.getSeed(),
                                chunkX + spread.spacing() * i, chunkZ + spread.spacing() * j);
                        candidates.add(new Candidate(kind, structure.get(), placement, at));
                    }
                }
            }
        }
        if (candidates.isEmpty()) {
            player.displayClientMessage(Component.translatable("msg.immortalpath.no_rumor"), false);
            return false;
        }
        ChunkPos from = new ChunkPos(chunkX, chunkZ);
        candidates.sort(Comparator.comparingDouble(c -> c.chunk().distanceSquared(from)));
        SEARCHES.put(player.getUUID(), new Search(level, new ArrayDeque<>(candidates)));
        return true;
    }

    /** Tries one candidate. */
    private static void search(Player player) {
        Search search = SEARCHES.get(player.getUUID());
        if (search == null) return;
        Candidate next = search.left().poll();
        if (next == null) {
            SEARCHES.remove(player.getUUID());
            player.displayClientMessage(Component.translatable("msg.immortalpath.no_rumor"), false);
            return;
        }
        var result = search.level().structureManager().checkStructurePresence(
                next.chunk(), next.structure().value(), next.placement(), false);
        if (result != net.minecraft.world.level.levelgen.structure.StructureCheckResult.START_NOT_PRESENT) {
            SEARCHES.remove(player.getUUID());
            record(player, next.kind().sect, next.chunk().getMiddleBlockX(), next.chunk().getMiddleBlockZ());
        }
    }

    public static class RumorItem extends Item {
        public RumorItem() {
            super(new Item.Properties().stacksTo(16));
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (!level.isClientSide && seek(player)) {
                player.displayClientMessage(Component.translatable("msg.immortalpath.reading"), true);
                stack.consume(1, player);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
    }

    // ---- the wayfinder ----

    private static final class Flight {
        final Vec3 from, way;
        int time;

        Flight(Vec3 from, Vec3 way) {
            this.from = from;
            this.way = way;
        }
    }

    private static final Map<UUID, Flight> FLIGHTS = new HashMap<>();

    /** An ink bird that flies twenty blocks toward the nearest rumored court. */
    public static class WayfinderItem extends Item {
        public WayfinderItem() {
            super(new Item.Properties().stacksTo(16));
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (!level.isClientSide) {
                var nearest = Cultivation.of(player).social.rumors.stream().min(Comparator.comparingDouble(
                        r -> player.position().distanceToSqr(r.x(), player.getY(), r.z())));
                if (nearest.isEmpty() || level.dimension() != Level.OVERWORLD) {
                    player.displayClientMessage(Component.translatable("msg.immortalpath.no_way"), true);
                } else {
                    Vec3 way = new Vec3(nearest.get().x() - player.getX(), 0, nearest.get().z() - player.getZ()).normalize();
                    FLIGHTS.put(player.getUUID(), new Flight(player.getEyePosition(), way));
                    level.playSound(null, player.blockPosition(), SoundEvents.PHANTOM_FLAP, SoundSource.PLAYERS, 1f, 1.8f);
                    stack.consume(1, player);
                }
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
    }

    private static void fly(ServerPlayer player) {
        Flight flight = FLIGHTS.get(player.getUUID());
        if (flight == null) return;
        ServerLevel level = player.serverLevel();
        double along = ++flight.time * 0.5;
        Vec3 side = new Vec3(-flight.way.z, 0, flight.way.x);
        Vec3 at = flight.from.add(flight.way.scale(along)).add(0, Math.sin(along) * 0.25, 0);
        level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, at.x, at.y, at.z, 3, 0.05, 0.05, 0.05, 0);
        // the two wings
        double beat = Math.sin(flight.time * 0.9) * 0.5;
        for (int wing = -1; wing <= 1; wing += 2) {
            Vec3 tip = at.add(side.scale(wing * 0.6)).add(0, beat, 0);
            level.sendParticles(ParticleTypes.SQUID_INK, tip.x, tip.y, tip.z, 1, 0, 0, 0, 0);
        }
        if (along >= 20) FLIGHTS.remove(player.getUUID());
    }

    // ---- bandages ----

    public static class BandageItem extends Item {
        public BandageItem() {
            super(new Item.Properties().stacksTo(16));
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (player.getHealth() >= player.getMaxHealth()) return InteractionResultHolder.fail(stack);
            if (!level.isClientSide) {
                player.heal(6);
                player.getCooldowns().addCooldown(this, 100);
                level.playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.PLAYERS, 1f, 1f);
                stack.consume(1, player);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
    }

    // ---- the road ----

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        search(player);
        fly(player);
        if (player.tickCount % 1200 != 600 || player.getRandom().nextInt(8) != 0) return;
        ServerLevel level = player.serverLevel();
        if (level.dimension() != Level.OVERWORLD || level.getDifficulty() == Difficulty.PEACEFUL || player.isSpectator()
                || !level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)) return;
        meet(player);
    }

    /** Puts one wanderer on the road nearby, away from villages, homes and other wanderers. */
    static boolean meet(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        if (!level.getEntitiesOfClass(Folk.class, player.getBoundingBox().inflate(128),
                f -> f.role() != Folk.Role.ELDER).isEmpty()) return false;
        double angle = level.random.nextDouble() * Math.PI * 2;
        double away = 24 + level.random.nextInt(16);
        BlockPos at = BlockPos.containing(player.getX() + Math.cos(angle) * away, player.getY(), player.getZ() + Math.sin(angle) * away);
        if (!level.isLoaded(at)) return false;
        at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at);
        BlockPos home = player.getRespawnPosition();
        if (!level.getFluidState(at.below()).isEmpty() || level.isVillage(at)
                || home != null && home.closerThan(at, 96)) return false;
        var biome = level.getBiome(at);
        Folk.Role role = biome.is(Biomes.SWAMP) || biome.is(Biomes.MANGROVE_SWAMP) || biome.is(Biomes.DARK_FOREST)
                ? Folk.Role.SCOUT
                : biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_RIVER) ? null
                : level.random.nextInt(3) == 0 ? Folk.Role.INJURED : Folk.Role.ROGUE;
        if (role == null) return false;
        String sect = role == Folk.Role.SCOUT ? "ghost"
                : SectReputation.SECTS.get(level.random.nextInt(SectReputation.SECTS.size()));
        return Folk.spawn(level, at, role, sect) != null;
    }
}
