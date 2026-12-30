package com.immortalpath;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * A troubled heart does not break through cleanly: a shadow of the cultivator ({@link HeartDemonEntity}) steps out
 * and must be slain first. Its moves are in {@link Moves} under {@code heart_mirror}.
 */
public class HeartDemon {
    public static final int TENSION = 50, TENSION_RIGHTEOUS = 70;
    private static final int CLEAR_TICKS = 12000;

    /** Whether the mirror's arts may break blocks and leave fire. */
    public static final GameRules.Key<GameRules.BooleanValue> GRIEFING = GameRules.register(
            "immortalpathMirrorGriefing", GameRules.Category.MOBS, GameRules.BooleanValue.create(true));

    public static final DeferredHolder<EntityType<?>, EntityType<HeartDemonEntity>> MIRROR = SectContent.ENTITIES.register(
            "heart_mirror", () -> EntityType.Builder.of(HeartDemonEntity::new, MobCategory.MONSTER).sized(0.6f, 1.95f)
                    .clientTrackingRange(8).build("heart_mirror"));

    /** Quiets the heart for ten minutes and washes a little of the deeds away. */
    public static final DeferredItem<Wild.PillItem> CLEAR_HEART_PILL = SectContent.ITEMS.register("clear_heart_pill",
            () -> new Wild.PillItem(10, player -> {
                Cultivation c = Cultivation.of(player);
                c.social.clearUntil = player.level().getGameTime() + CLEAR_TICKS;
                c.banner.demon = Math.max(0, c.banner.demon - 20);
                Karma.shift(player, -Integer.signum(c.social.karma) * Math.min(25, Math.abs(c.social.karma)));
                player.displayClientMessage(Component.translatable("msg.immortalpath.clear_heart"), false);
            }));

    static void register(IEventBus modBus) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(HeartDemonEntity::spare);
        modBus.addListener((EntityAttributeCreationEvent event) -> event.put(MIRROR.get(), Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 40)
                .add(Attributes.ATTACK_DAMAGE, 4)
                .add(Attributes.ARMOR, 0)
                .add(Attributes.MOVEMENT_SPEED, 0.34)
                .add(Attributes.FOLLOW_RANGE, 48)
                .build()));
    }

    private static final Map<UUID, UUID> ALIVE = new HashMap<>();

    public static boolean troubled(Player player) {
        Cultivation c = Cultivation.of(player);
        int limit = Karma.righteous(c) ? TENSION_RIGHTEOUS : TENSION;
        return c.banner.demon >= limit && player.level().getGameTime() >= c.social.clearUntil;
    }

    /**
     * Stands in the way of a breakthrough to {@code next} if the heart is troubled, or if an earlier shadow was never
     * put down. Returns true when the breakthrough must wait.
     */
    static boolean intercept(Player player, RealmTier next) {
        Cultivation c = Cultivation.of(player);
        if (!(player.level() instanceof ServerLevel level) || c.social.pendingRealm == 0 && !troubled(player)
                || level.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL) return false;
        c.social.pendingRealm = next.ordinal();
        UUID standing = ALIVE.get(player.getUUID());
        if (standing == null || !(level.getEntity(standing) instanceof HeartDemonEntity mirror) || !mirror.isAlive()) {
            summon(level, player);
        }
        Network.sync(player);
        return true;
    }

    private static void summon(ServerLevel level, Player player) {
        HeartDemonEntity mirror = HeartDemonEntity.raise(level, player,
                player.blockPosition().relative(player.getDirection(), 4), false);
        if (mirror == null) return;
        ALIVE.put(player.getUUID(), mirror.getUUID());
        player.displayClientMessage(Component.translatable("msg.immortalpath.mirror_rises"), false);
    }

    /** The shadow falls, and the way it barred opens. */
    static void overcome(Player player) {
        Cultivation c = Cultivation.of(player);
        ALIVE.remove(player.getUUID());
        int pending = c.social.pendingRealm;
        c.social.pendingRealm = 0;
        c.banner.demon = Math.min(c.banner.demon, 20);
        player.displayClientMessage(Component.translatable("msg.immortalpath.mirror_slain"), false);
        if (pending > c.realm().ordinal() && !c.awakened) Progression.breakthrough(player, RealmTier.of(pending));
        else Network.sync(player);
    }
}
