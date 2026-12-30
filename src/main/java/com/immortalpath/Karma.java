package com.immortalpath;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * The weight of a life's deeds, from the demonic -1000 to the righteous 1000. It decides who welcomes a cultivator,
 * who hunts them and how loud the heart demon speaks.
 */
public class Karma {
    public static final int LIMIT = 1000, PATH = 250;
    /** Added to sect fighters sent to hunt a demonic cultivator. */
    public static final String HUNTER = "ip_hunter";
    private static final int FIRST_HUNT = 12000, HUNT_GAP = 24000;

    public static int of(Player player) {
        return Cultivation.of(player).social.karma;
    }

    public static boolean righteous(Cultivation c) {
        return c.social.karma >= PATH;
    }

    public static boolean demonic(Cultivation c) {
        return c.social.karma <= -PATH;
    }

    public static String pathKey(Cultivation c) {
        return righteous(c) ? "righteous" : demonic(c) ? "demonic" : "unaligned";
    }

    /** Moves the balance, and says so when it carries the player onto or off a path. */
    public static void shift(Player player, int amount) {
        if (amount == 0 || player.level().isClientSide) return;
        Cultivation c = Cultivation.of(player);
        if (amount < 0 && TeaDao.has(c, TeaDao.Tea.PLUM)) amount /= 2;
        String before = pathKey(c);
        c.social.karma = Math.max(-LIMIT, Math.min(LIMIT, c.social.karma + amount));
        String now = pathKey(c);
        if (!before.equals(now)) {
            player.displayClientMessage(Component.translatable("msg.immortalpath.path_" + now), false);
        }
        Network.sync(player);
    }

    /** What one kill says about the killer. */
    @SubscribeEvent
    public static void onKill(LivingDeathEvent event) {
        if (!(event.getSource().getEntity() instanceof Player player) || player.level().isClientSide) return;
        LivingEntity dead = event.getEntity();
        if (dead == player) return;
        Cultivation c = Cultivation.of(player);
        if (dead instanceof AbstractVillager) {
            shift(player, -60);
        } else if (dead instanceof Folk folk) {
            // a scout who has drawn on you is a fair fight; anyone else on the road is not
            if (folk.role() == Folk.Role.SCOUT) {
                shift(player, 15);
                for (String sect : new String[]{"loom", "frost", "thunder"}) SectReputation.add(player, sect, 5);
            } else {
                shift(player, -100);
            }
        } else if (dead instanceof SectContent.SectFighter fighter) {
            fighter(player, fighter);
        } else if (dead instanceof Foes.Bandit) {
            shift(player, dead.getType() == Foes.CHIEFTAIN.get() ? 20 : 3);
        } else if (dead.getType() == Demons.POISONER.get() || dead.getType() == Demons.BLOOD.get()
                || dead.getType() == Demons.PUPPET.get()) {
            shift(player, 8);
        }
        if (dead instanceof Enemy) {
            // the Hollow Edge drinks what it kills
            if (c.edge) shift(player, -3);
            // a devil's road learns faster from killing
            if (demonic(c)) Progression.insight(player, 1);
        }
    }

    private static void fighter(Player player, SectContent.SectFighter fighter) {
        String sect = fighter.sect();
        boolean duel = fighter.getTags().contains(SectReputation.DUEL);
        if (fighter.getTags().contains(HUNTER)) {
            shift(player, -15);
        } else if (sect.equals("ghost")) {
            // the Ghost Valley is nobody's idea of an innocent
            shift(player, fighter.isMaster() ? 100 : 8);
        } else if (!duel && SectReputation.resident(fighter) && SectReputation.alignment(sect) >= 0) {
            shift(player, -40);
        }
    }

    /** Demonic arts answer a demonic heart: soul shades, poisoned blades and the pipa strike harder. */
    @SubscribeEvent
    public static void onDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity().level().isClientSide) return;
        if (event.getSource().getEntity() instanceof SoulBanner.Shade shade && !shade.isDemon()) {
            Player owner = shade.owner == null ? null : shade.level().getPlayerByUUID(shade.owner);
            if (owner != null && demonic(Cultivation.of(owner))) event.setAmount(event.getAmount() * 1.2f);
        } else if (event.getSource().getEntity() instanceof Player player) {
            Cultivation c = Cultivation.of(player);
            if (demonic(c) && (c.venom > 0 || player.getMainHandItem().is(Arsenal.SPIRIT_PIPA.get()))) {
                event.setAmount(event.getAmount() * 1.15f);
            }
        }
    }

    // ---- the righteous come hunting ----

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 200 != 0) return;
        Social s = Cultivation.of(player).social;
        if (s.karma > -PATH) {
            s.huntAt = 0;
            return;
        }
        // no one can follow into a cave abode, and the hunt's clock stands still meanwhile
        if (Artifact.inside(player)) {
            if (s.huntAt != 0) s.huntAt += 200;
            return;
        }
        ServerLevel level = player.serverLevel();
        long now = level.getGameTime();
        if (s.huntAt == 0) s.huntAt = now + FIRST_HUNT;
        if (now < s.huntAt || player.isCreative() || player.isSpectator() || level.dimension() != Level.OVERWORLD
                || level.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL
                || !level.canSeeSky(player.blockPosition())) return;
        if (hunt(player)) s.huntAt = now + HUNT_GAP;
    }

    /** Three righteous disciples, or one Enforcement Elder for the worst. False if there was nowhere to stand. */
    static boolean hunt(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        boolean elder = of(player) <= -600;
        int wanted = elder ? 1 : 3, came = 0;
        var disciples = java.util.List.of(Foes.LOOM_DISCIPLE, Foes.FROST_DISCIPLE, Foes.THUNDER_DISCIPLE);
        var type = elder ? Foes.FROST_ELDER.get() : disciples.get(level.random.nextInt(disciples.size())).get();
        double angle = level.random.nextDouble() * Math.PI * 2;
        for (int i = 0; i < wanted; i++) {
            var at = player.blockPosition().offset((int) (Math.cos(angle + i * 0.15) * 18), 0,
                    (int) (Math.sin(angle + i * 0.15) * 18));
            if (!level.isLoaded(at)) continue;
            at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at);
            var hunter = type.spawn(level, at, MobSpawnType.MOB_SUMMONED);
            if (hunter == null) continue;
            hunter.addTag(HUNTER);
            if (elder) hunter.setCustomName(Component.translatable("entity.immortalpath.enforcement_elder"));
            hunter.setTarget(player);
            came++;
        }
        if (came > 0) player.displayClientMessage(Component.translatable("msg.immortalpath.hunted"), false);
        return came > 0;
    }

    /** A hunter carries their sect's writings. */
    @SubscribeEvent
    public static void onDrops(LivingDropsEvent event) {
        LivingEntity dead = event.getEntity();
        if (!dead.getTags().contains(HUNTER) || !(event.getSource().getEntity() instanceof Player)) return;
        boolean elder = dead instanceof SectContent.SectFighter f && f.isMaster();
        if (elder) {
            drop(event, Progression.SEAL.get(), 1);
            drop(event, SectContent.manual(Skills.Skill.GALE_THRUST), 1);
        } else if (dead.getRandom().nextFloat() < 0.35f) {
            drop(event, Progression.SCROLL.get(), 1);
        }
        drop(event, SectReputation.SPIRIT_STONE.get(), elder ? 10 : 2);
    }

    private static void drop(LivingDropsEvent event, Item item, int count) {
        LivingEntity dead = event.getEntity();
        event.getDrops().add(new ItemEntity(dead.level(), dead.getX(), dead.getY(), dead.getZ(), new ItemStack(item, count)));
    }
}
