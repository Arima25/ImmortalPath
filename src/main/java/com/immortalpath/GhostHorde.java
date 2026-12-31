package com.immortalpath;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

import javax.annotation.Nullable;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The dead that answer the Ghost Valley. The pools are read from the entity registry once, so any hostile mob of any
 * installed mod can answer, with whatever it spawns holding. Nothing called this way can turn on its caller, leaves
 * loot, or outlives the fight.
 */
public class GhostHorde {
    public static final String TAG = "ghost_valley_summon";
    private static final String TEAM = "ghost_valley", OWNER = "ghost_valley_owner";
    private static final int ELITE_HEALTH = 80;
    private static final float MAX_WIDTH = 5, MAX_HEIGHT = 7;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final TagKey<EntityType<?>> MINI_BOSSES =
            TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath("c", "minibosses"));
    /** Written to the config file the first time; modpack makers may add any id, or a whole mod as "modid:*". */
    private static final List<String> DEFAULT_BLACKLIST = List.of(
            "minecraft:ender_dragon", "minecraft:giant", "minecraft:ghast", "minecraft:phantom",
            "minecraft:guardian", "minecraft:elder_guardian",
            "immortalpath:sect_master", "immortalpath:frost_elder", "immortalpath:iron_elder", "immortalpath:loom_elder",
            "immortalpath:thunder_elder", "immortalpath:lantern_elder", "immortalpath:qing_xu");

    record Pools(List<EntityType<?>> regular, List<EntityType<?>> elite, Set<EntityType<?>> aquatic) {}

    @Nullable
    private static Pools pools;

    private static Set<String> blacklist() {
        Path file = FMLPaths.CONFIGDIR.get().resolve("immortalpath").resolve("ghost_valley_summon_blacklist.json");
        try {
            if (!Files.exists(file)) {
                Files.createDirectories(file.getParent());
                Files.writeString(file, GSON.toJson(DEFAULT_BLACKLIST));
            }
            String[] ids = GSON.fromJson(Files.readString(file), String[].class);
            if (ids != null) return new HashSet<>(List.of(ids));
        } catch (IOException | RuntimeException e) {
            System.err.println("[immortalpath] could not read " + file + ", using the default blacklist: " + e);
        }
        return new HashSet<>(DEFAULT_BLACKLIST);
    }

    /** Looks once at every registered entity. Some mods' entities cannot be built bare; those are passed over. */
    static Pools pools(ServerLevel level) {
        if (pools != null) return pools;
        Set<String> banned = blacklist();
        List<EntityType<?>> regular = new ArrayList<>(), elite = new ArrayList<>();
        Set<EntityType<?>> aquatic = new HashSet<>();
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
            // she is never among them, whatever the file says
            if (banned.contains(id.toString()) || banned.contains(id.getNamespace() + ":*") || type == Foes.GHOST_ELDER.get()
                    || !type.canSummon() || type.getWidth() > MAX_WIDTH || type.getHeight() > MAX_HEIGHT) continue;
            try {
                Entity probe = type.create(level);
                if (!(probe instanceof Mob mob) || !(type.getCategory() == MobCategory.MONSTER || mob instanceof Enemy)) continue;
                if (mob instanceof WaterAnimal || mob.getNavigation() instanceof WaterBoundPathNavigation) aquatic.add(type);
                boolean great = mob.getMaxHealth() >= ELITE_HEALTH || type.is(Tags.EntityTypes.BOSSES) || type.is(MINI_BOSSES);
                (great ? elite : regular).add(type);
            } catch (Exception | LinkageError e) {
                System.err.println("[immortalpath] the Ghost Valley cannot call " + id + ": " + e);
            }
        }
        pools = new Pools(List.copyOf(regular), List.copyOf(elite), Set.copyOf(aquatic));
        return pools;
    }

    /** Calls one up out of the ground near a spot. Null if nothing would come or there was no room. */
    @Nullable
    static Mob call(ServerLevel level, LivingEntity caller, LivingEntity prey, boolean elite, BlockPos near) {
        Pools all = pools(level);
        List<EntityType<?>> pool = elite ? all.elite : all.regular;
        for (int attempt = 0; attempt < 6; attempt++) {
            EntityType<?> type = pool.isEmpty()
                    ? elite ? (level.random.nextBoolean() ? EntityType.WITHER_SKELETON : EntityType.RAVAGER) : EntityType.ZOMBIE
                    : pool.get(level.random.nextInt(pool.size()));
            BlockPos pos = footing(level, type, near.offset(level.random.nextInt(5) - 2, 0, level.random.nextInt(5) - 2));
            if (pos == null) continue;
            if (all.aquatic.contains(type) && !level.getFluidState(pos).is(FluidTags.WATER)) continue;
            try {
                // spawned the ordinary way, so it arrives holding what its own mod gives it
                if (!(type.spawn(level, pos, MobSpawnType.MOB_SUMMONED) instanceof Mob mob)) continue;
                mob.addTag(TAG);
                mob.getPersistentData().putUUID(OWNER, caller.getUUID());
                mob.setPersistenceRequired();
                join(level, caller);
                join(level, mob);
                hunt(mob, prey);
                return mob;
            } catch (Exception | LinkageError e) {
                System.err.println("[immortalpath] summoning " + BuiltInRegistries.ENTITY_TYPE.getKey(type) + " failed: " + e);
            }
        }
        return null;
    }

    /** Somewhere solid under an open space big enough for it, near the wanted spot. */
    @Nullable
    private static BlockPos footing(ServerLevel level, EntityType<?> type, BlockPos near) {
        for (int dy = 3; dy >= -5; dy--) {
            BlockPos pos = near.above(dy);
            if (level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), net.minecraft.core.Direction.UP)
                    && level.noCollision(type.getSpawnAABB(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5))) {
                return pos;
            }
        }
        return null;
    }

    static void hunt(Mob mob, LivingEntity prey) {
        if (prey instanceof Player player && (player.isCreative() || player.isSpectator())) return;
        mob.setTarget(prey);
        if (mob instanceof Warden warden) warden.increaseAngerAt(prey, 150, false);
        if (mob.getBrain().checkMemory(MemoryModuleType.ATTACK_TARGET, MemoryStatus.REGISTERED)) {
            mob.getBrain().setMemory(MemoryModuleType.ATTACK_TARGET, prey);
        }
    }

    private static void join(ServerLevel level, Entity entity) {
        Scoreboard board = level.getScoreboard();
        PlayerTeam team = board.getPlayerTeam(TEAM);
        if (team == null) {
            team = board.addPlayerTeam(TEAM);
            team.setAllowFriendlyFire(false);
        }
        board.addPlayerToTeam(entity.getScoreboardName(), team);
    }

    static void leave(Entity entity) {
        Scoreboard board = entity.level().getScoreboard();
        PlayerTeam team = board.getPlayersTeam(entity.getScoreboardName());
        if (team != null && team.getName().equals(TEAM)) board.removePlayerFromTeam(entity.getScoreboardName(), team);
    }

    static void dismiss(Mob mob) {
        leave(mob);
        mob.discard();
    }

    static boolean summoned(@Nullable Entity entity) {
        return entity != null && entity.getTags().contains(TAG);
    }

    private static boolean kin(@Nullable Entity entity) {
        return summoned(entity) || entity instanceof GhostDevil;
    }

    // ---- nothing turns on its own ----

    @SubscribeEvent
    public static void onTarget(LivingChangeTargetEvent event) {
        if (kin(event.getEntity()) && kin(event.getNewAboutToBeSetTarget())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onFriendlyFire(LivingIncomingDamageEvent event) {
        if (!kin(event.getEntity())) return;
        if (kin(event.getSource().getEntity()) || kin(event.getSource().getDirectEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Mob mob) || !summoned(mob) || !(mob.level() instanceof ServerLevel level)) return;
        leave(mob);
        UUID owner = mob.getPersistentData().hasUUID(OWNER) ? mob.getPersistentData().getUUID(OWNER) : null;
        if (owner != null && level.getEntity(owner) instanceof GhostDevil devil) devil.soulReturns(mob);
    }

    @SubscribeEvent
    public static void onDrops(LivingDropsEvent event) {
        if (summoned(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onExperience(LivingExperienceDropEvent event) {
        if (summoned(event.getEntity())) event.setCanceled(true);
    }

    /** A summon never survives a reload: whatever called it has let go. */
    @SubscribeEvent
    public static void onLoad(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.loadedFromDisk() && summoned(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onStarted(ServerStartedEvent event) {
        pools = null;
        pools(event.getServer().overworld());
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        pools = null;
    }
}
