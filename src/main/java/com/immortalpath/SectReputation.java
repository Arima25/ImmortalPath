package com.immortalpath;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerWakeUpEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredItem;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The sects as factions: standing with each, pledging and renouncing, the residents of their compounds and what
 * membership is worth. A gate challenge stays a sanctioned duel, member or not.
 */
public class SectReputation {
    public static final List<String> SECTS = List.of("cinder", "frost", "iron", "loom", "thunder", "lantern", "ghost");
    /** On fighters called out by a gate: beating them costs nothing. */
    public static final String DUEL = "ip_duel";
    private static final String HOME = "ip_home", ANGRY = "ip_angry";
    public static final int LIMIT = 1000, BETRAYED = -300;
    private static final int BOUNTY = 6000, RESTOCK = 24000, CONFIRM = 200;

    public static final DeferredItem<Item> SPIRIT_STONE = SectContent.ITEMS.registerSimpleItem("spirit_stone");
    public static final DeferredItem<Item> SECT_TOKEN = SectContent.ITEMS.registerSimpleItem("sect_token",
            new Item.Properties().stacksTo(1));

    static void register() {} // loading the class registers the items

    public enum Rank {
        ENEMY, OUTSIDER, OUTER, INNER, CORE;

        static Rank of(int reputation) {
            return reputation < -200 ? ENEMY : reputation < 100 ? OUTSIDER : reputation < 350 ? OUTER
                    : reputation < 700 ? INNER : CORE;
        }

        public Component displayName() {
            return Component.translatable("sect_rank.immortalpath." + name().toLowerCase(java.util.Locale.ROOT));
        }
    }

    public static Component name(String sect) {
        return Component.translatable("sect.immortalpath." + sect);
    }

    /** 1 for the righteous sects, -1 for the demonic, 0 for those that keep to themselves. */
    public static int alignment(String sect) {
        return switch (sect) {
            case "loom", "frost", "thunder" -> 1;
            case "lantern", "ghost" -> -1;
            default -> 0;
        };
    }

    private static boolean rivals(String one, String other) {
        return alignment(one) * alignment(other) < 0
                || one.equals("cinder") && other.equals("iron") || one.equals("iron") && other.equals("cinder");
    }

    public static int reputation(Cultivation c, String sect) {
        return c.social.reputation.getOrDefault(sect, 0);
    }

    public static Rank rank(Cultivation c, String sect) {
        return Rank.of(reputation(c, sect));
    }

    /** Changes standing with a sect; what one sect gains, its rivals resent by a quarter as much. */
    public static void add(Player player, String sect, int amount) {
        if (player.level().isClientSide || !SECTS.contains(sect) || amount == 0) return;
        change(player, sect, amount);
        if (amount > 0) {
            for (String other : SECTS) {
                if (rivals(sect, other)) change(player, other, -(amount / 4));
            }
        }
        Network.sync(player);
    }

    private static void change(Player player, String sect, int amount) {
        if (amount == 0) return;
        Cultivation c = Cultivation.of(player);
        Rank before = rank(c, sect);
        c.social.reputation.put(sect, Math.max(-LIMIT, Math.min(LIMIT, reputation(c, sect) + amount)));
        Rank now = rank(c, sect);
        if (now != before) {
            player.displayClientMessage(Component.translatable("msg.immortalpath.standing", name(sect), now.displayName()), false);
        }
    }

    // ---- pledging and leaving ----

    /** Joins a sect. The caller has checked that a Sect Token is in hand and takes it on success. */
    public static boolean pledge(Player player, String sect) {
        Cultivation c = Cultivation.of(player);
        String problem = c.social.sect.equals(sect) ? "already_pledged" : !c.social.sect.isEmpty() ? "pledged_elsewhere"
                : rank(c, sect) == Rank.ENEMY ? "sect_refuses" : null;
        if (problem != null) {
            player.displayClientMessage(Component.translatable("msg.immortalpath." + problem, name(sect)), false);
            return false;
        }
        c.social.sect = sect;
        player.displayClientMessage(Component.translatable("msg.immortalpath.pledged", name(sect)), false);
        add(player, sect, Math.max(0, 100 - reputation(c, sect)));
        player.level().playSound(null, player.blockPosition(), SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, 1f, 0.8f);
        Network.sync(player);
        return true;
    }

    /** Leaving is betrayal: hated at once, hunted for a while. */
    public static boolean renounce(Player player) {
        Cultivation c = Cultivation.of(player);
        String sect = c.social.sect;
        if (sect.isEmpty()) return false;
        c.social.sect = "";
        c.social.bountySect = sect;
        c.social.bountyUntil = player.level().getGameTime() + BOUNTY;
        change(player, sect, BETRAYED - reputation(c, sect));
        player.displayClientMessage(Component.translatable("msg.immortalpath.betrayed", name(sect)), false);
        Karma.shift(player, -100);
        Network.sync(player);
        return true;
    }

    private static final Map<java.util.UUID, Long> WAVERING = new HashMap<>();

    /** The first asking only warns; a second within ten seconds renounces. */
    static void askToRenounce(Player player) {
        long now = player.level().getGameTime();
        Long warned = WAVERING.remove(player.getUUID());
        if (warned != null && now - warned <= CONFIRM) {
            renounce(player);
        } else {
            WAVERING.put(player.getUUID(), now);
            player.displayClientMessage(Component.translatable("msg.immortalpath.renounce_warning",
                    name(Cultivation.of(player).social.sect)), false);
        }
    }

    /** Whether this sect's people attack on sight. */
    public static boolean hostile(Player player, String sect) {
        Cultivation c = Cultivation.of(player);
        return rank(c, sect) == Rank.ENEMY
                || sect.equals(c.social.bountySect) && player.level().getGameTime() < c.social.bountyUntil
                || sect.equals("ghost") && Karma.righteous(c) && !c.social.sect.equals("ghost");
    }

    // ---- the residents of a compound ----

    public static boolean resident(LivingEntity member) {
        return member.getPersistentData().contains(HOME);
    }

    private static boolean angry(LivingEntity resident, Player player) {
        return resident.getPersistentData().getBoolean(ANGRY + player.getStringUUID());
    }

    /** A blow on one of the household rouses all of it, and is remembered against the sect. */
    @SubscribeEvent
    public static void onStruck(LivingIncomingDamageEvent event) {
        LivingEntity struck = event.getEntity();
        if (struck.level().isClientSide || !(event.getSource().getEntity() instanceof Player player)) return;
        String sect = struck instanceof Folk folk && folk.role() == Folk.Role.ELDER ? folk.sect()
                : struck instanceof SectContent.SectFighter f && resident(f) ? f.sect() : null;
        if (sect == null || angry(struck, player)) return;
        List<LivingEntity> household = struck.level().getEntitiesOfClass(LivingEntity.class,
                struck.getBoundingBox().inflate(24), SectReputation::resident);
        if (household.stream().noneMatch(other -> angry(other, player))) add(player, sect, -40);
        for (LivingEntity other : household) other.getPersistentData().putBoolean(ANGRY + player.getStringUUID(), true);
        struck.getPersistentData().putBoolean(ANGRY + player.getStringUUID(), true);
    }

    /** Fighters of a compound leave a guest alone. */
    @SubscribeEvent
    public static void onTarget(LivingChangeTargetEvent event) {
        if (event.getEntity() instanceof SectContent.SectFighter fighter && resident(fighter)
                && event.getNewAboutToBeSetTarget() instanceof Player player
                && !angry(fighter, player) && !hostile(player, fighter.sect())) {
            event.setCanceled(true);
        }
    }

    /** When each compound was last filled. Not saved: a restart only tops up those who are missing. */
    private static final Map<GlobalPos, Long> FILLED = new HashMap<>();

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 100 != 0) return;
        ServerLevel level = player.serverLevel();
        if (level.getDifficulty() == Difficulty.PEACEFUL || player.isSpectator()) return;
        ChunkPos centre = player.chunkPosition();
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                ChunkPos at = new ChunkPos(centre.x + x, centre.z + z);
                LevelChunk chunk = level.getChunkSource().getChunkNow(at.x, at.z);
                if (chunk != null && level.areEntitiesLoaded(at.toLong())) search(level, chunk);
            }
        }
    }

    private static boolean gate(BlockState state) {
        return state.getBlock() instanceof SectContent.SectGateBlock;
    }

    /** Sections are only walked when their palette says a gate is in them. */
    private static void search(ServerLevel level, LevelChunk chunk) {
        LevelChunkSection[] sections = chunk.getSections();
        for (int i = 0; i < sections.length; i++) {
            if (sections[i].hasOnlyAir() || !sections[i].maybeHas(SectReputation::gate)) continue;
            int bottom = level.getMinBuildHeight() + i * 16;
            for (int x = 0; x < 16; x++) {
                for (int y = 0; y < 16; y++) {
                    for (int z = 0; z < 16; z++) {
                        BlockState state = sections[i].getBlockState(x, y, z);
                        if (!gate(state)) continue;
                        BlockPos pos = new BlockPos(chunk.getPos().getMinBlockX() + x, bottom + y,
                                chunk.getPos().getMinBlockZ() + z);
                        if (SectCompounds.isCompound(level, pos)) {
                            fill(level, pos, (SectContent.SectGateBlock) state.getBlock());
                        }
                    }
                }
            }
        }
    }

    /** Posts an elder and three disciples about the gate, once a day at most. */
    static void fill(ServerLevel level, BlockPos gate, SectContent.SectGateBlock block) {
        GlobalPos key = GlobalPos.of(level.dimension(), gate);
        Long last = FILLED.get(key);
        if (last != null && level.getGameTime() - last < RESTOCK) return;
        FILLED.put(key, level.getGameTime());
        List<LivingEntity> here = level.getEntitiesOfClass(LivingEntity.class, new AABB(gate).inflate(32),
                e -> e.isAlive() && resident(e) && e.getPersistentData().getLong(HOME) == gate.asLong());
        if (here.stream().noneMatch(e -> e instanceof Folk)) {
            Folk elder = Folk.spawn(level, gate.offset(0, 0, -4), Folk.Role.ELDER, block.sect());
            if (elder != null) {
                elder.getPersistentData().putLong(HOME, gate.asLong());
                elder.restrictTo(gate, 8);
                elder.setPersistenceRequired();
            }
        }
        long disciples = here.stream().filter(e -> e instanceof SectContent.SectFighter).count();
        int[][] posts = {{5, 3}, {-5, 3}, {0, 5}};
        for (int i = (int) disciples; i < posts.length; i++) {
            SectContent.SectFighter fighter = block.disciple().spawn(level,
                    gate.offset(posts[i][0], 0, posts[i][1]), MobSpawnType.MOB_SUMMONED);
            if (fighter == null) continue;
            fighter.getPersistentData().putLong(HOME, gate.asLong());
            fighter.restrictTo(gate, 10);
            fighter.setPersistenceRequired();
            // the spawn chose a target before it was known to be of the household
            fighter.setTarget(null);
        }
    }

    // ---- what membership is worth ----

    /** Outer disciples and above rest well beside their own elder. */
    public static boolean atHome(Player player) {
        Cultivation c = Cultivation.of(player);
        String sect = c.social.sect;
        if (sect.isEmpty() || rank(c, sect).ordinal() < Rank.OUTER.ordinal() || hostile(player, sect)) return false;
        return !player.level().getEntitiesOfClass(Folk.class, player.getBoundingBox().inflate(16, 8, 16),
                f -> f.isAlive() && f.role() == Folk.Role.ELDER && f.sect().equals(sect)).isEmpty();
    }

    /** Called once a second by the meditation tick. */
    static void rest(Player player, boolean meditating) {
        if (!meditating || !atHome(player)) return;
        Cultivation c = Cultivation.of(player);
        c.energy = Math.min(c.maxEnergy(), c.energy + 3);
        if (player.tickCount % 40 == 0) player.heal(1);
        Cultivation.addTraining(player, 1);
    }

    @SubscribeEvent
    public static void onWake(PlayerWakeUpEvent event) {
        Player player = event.getEntity();
        if (player.level().isClientSide || event.wakeImmediately() || !atHome(player)) return;
        player.heal(player.getMaxHealth());
        Cultivation.addTraining(player, Cultivation.of(player).realm().comprehension / 10);
        player.displayClientMessage(Component.translatable("msg.immortalpath.rested"), true);
    }

    /** The sect whose inner teachings this player carries, or empty. */
    public static String passive(Cultivation c) {
        String sect = c.social.sect;
        return !sect.isEmpty() && rank(c, sect).ordinal() >= Rank.INNER.ordinal() ? sect : "";
    }

    /** Extra qi a second: the Frost Lotus in the cold, the Loom anywhere. */
    static int regenBonus(Player player, Cultivation c) {
        return switch (passive(c)) {
            case "frost" -> player.level().getBiome(player.blockPosition()).value()
                    .coldEnoughToSnow(player.blockPosition()) ? 3 : 0;
            case "loom" -> 1;
            default -> 0;
        };
    }

    @SubscribeEvent
    public static void onPassive(LivingIncomingDamageEvent event) {
        if (event.getEntity().level().isClientSide) return;
        if (event.getEntity() instanceof Player struck && passive(Cultivation.of(struck)).equals("iron")
                && event.getSource().getEntity() instanceof LivingEntity) {
            event.setAmount(event.getAmount() * 0.95f);
        }
        if (!(event.getSource().getEntity() instanceof Player player) || event.getEntity() == player) return;
        boolean stronger = switch (passive(Cultivation.of(player))) {
            case "cinder" -> event.getSource().is(DamageTypeTags.IS_FIRE) || event.getEntity().isOnFire();
            case "thunder" -> player.level().isThundering() || event.getSource().is(DamageTypeTags.IS_LIGHTNING);
            case "lantern", "ghost" -> event.getEntity().hasEffect(net.minecraft.world.effect.MobEffects.POISON);
            default -> false;
        };
        if (stronger) event.setAmount(event.getAmount() * 1.1f);
    }
}
