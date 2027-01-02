package com.immortalpath;

import static com.immortalpath.BrightColdDimension.RIM;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.joml.Vector3f;

import javax.annotation.Nullable;

/**
 * The Dragon Veins of the Bright Cold Realm: whose ground a place is, and what the qi there does. The stable realm is
 * parted between the Heaven Tribe (the middle, north and west) and the Earth Tribe (the south and east ridges); past the
 * storm the air is the Chaos Realm, where the Heart Tribe lives. All of it is a function of position.
 */
public class DragonVeinZone {
    public enum Type {
        CELESTIAL(1.5f, 1.25f, 0xF4E7B0), BEAST_BLOOD(1.25f, 1.1f, 0xE8883C), CHAOS_HEART(0.35f, 0.7f, 0xA070FF);

        /** What the vein does to passive qi regen and to a formation's strength, for those it does not answer to. */
        public final float regen, formation;
        public final int color;

        Type(float regen, float formation, int color) {
            this.regen = regen;
            this.formation = formation;
            this.color = color;
        }

        private String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }

        public Component notice() {
            return Component.translatable("msg.immortalpath.vein_" + key());
        }
    }

    private static final ResourceLocation POCKET = ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "chaos_pocket");
    /** Warped-gravity pockets lie on a loose grid this wide, each this far across. */
    static final int POCKET_GRID = 96;
    static final double POCKET_RADIUS = 14;
    /** While an elemental art strikes in the storm, its blow is the lesser for it. */
    private static boolean thinned;

    /** The vein under this spot. Only means anything in the Bright Cold Realm. */
    static Type at(double x, double z) {
        if (BrightColdDimension.reach(x, z) >= RIM) return Type.CHAOS_HEART;
        return BrightColdDimension.share(x, z)[1] > 0.5 ? Type.BEAST_BLOOD : Type.CELESTIAL;
    }

    @Nullable
    static Type of(Player player) {
        return player.level().dimension() == BrightColdDimension.LEVEL ? at(player.getX(), player.getZ()) : null;
    }

    /** Whether the storm's energy answers to this one: the Heart path, the exiles' friends, or a Nascent Soul. */
    static boolean prepared(Cultivation c) {
        return DaoPath.of(c) == DaoPath.Path.HEART || c.realm().ordinal() >= RealmTier.NASCENT_SOUL.ordinal()
                || c.tribes.standing(BrightColdFactions.Tribe.HEART) >= BrightColdFactions.GUEST;
    }

    static float regenFactor(Cultivation c, Type type) {
        return switch (type) {
            case CELESTIAL -> type.regen;
            case BEAST_BLOOD -> DaoPath.of(c) == DaoPath.Path.EARTH ? 1.5f : type.regen;
            case CHAOS_HEART -> prepared(c) ? 1 : type.regen;
        };
    }

    static int regen(Player player, int regen) {
        Type type = of(player);
        return type == null ? regen : Math.max(1, Math.round(regen * regenFactor(Cultivation.of(player), type)));
    }

    static float formationFactor(Cultivation c, Level level, double x, double z) {
        if (level.dimension() != BrightColdDimension.LEVEL) return 1;
        Type type = at(x, z);
        return type == Type.CHAOS_HEART && prepared(c) ? 1 : type.formation;
    }

    /** Arts that draw on the elements, not on the body, the blade or the heart. */
    static boolean elemental(Skills.Skill skill) {
        return skill.lightning() || skill.celestial() || skill == Skills.Skill.ROOT_ART || skill == Skills.Skill.QI_EDGE
                || skill == Skills.Skill.VOID_ECLIPSE;
    }

    /** Whether the storm thins this art: elemental, thrown in the Chaos Realm, by one it does not know. */
    static boolean thwarted(Cultivation c, Type type, Skills.Skill skill) {
        return type == Type.CHAOS_HEART && elemental(skill) && !prepared(c);
    }

    /** The qi an art costs here: half again as much for a thwarted one. */
    static int cost(Player player, Skills.Skill skill, int cost) {
        return thwarted(Cultivation.of(player), of(player), skill) ? cost * 3 / 2 : cost;
    }

    static void strike(Player player, Skills.Skill skill, Runnable strike) {
        boolean before = thinned;
        thinned = thwarted(Cultivation.of(player), of(player), skill);
        try {
            strike.run();
        } finally {
            thinned = before;
        }
    }

    @SubscribeEvent
    public static void onDamage(LivingIncomingDamageEvent event) {
        if (thinned && event.getSource().getEntity() instanceof Player player && player != event.getEntity()) {
            event.setAmount(event.getAmount() * 0.6f);
        }
    }

    // ---- crossing from one vein to another ----

    /**
     * Takes note of the vein the player stands in, and says so when it has changed. Returns whether it did. Anywhere
     * else forgets it, so that coming back is announced again.
     */
    static boolean enter(Player player, @Nullable Type type) {
        Cultivation c = Cultivation.of(player);
        if (c.vein == type) return false;
        c.vein = type;
        if (type == null) return false;
        player.displayClientMessage(type.notice(), true);
        if (player instanceof ServerPlayer server && server.connection != null) {
            server.playNotifySound(SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.AMBIENT, 0.8f, type == Type.CHAOS_HEART ? 0.5f : 1.2f);
        }
        return true;
    }

    // ---- the warped places of the storm ----

    /** The middle of the pocket in this grid cell, or null where the cell has none. */
    @Nullable
    static Vec3 pocket(int i, int j) {
        int seed = ImmortalShores.hash(i, 5021, j);
        double x = i * POCKET_GRID + 20 + seed % 56, z = j * POCKET_GRID + 20 + seed / 61 % 56;
        if (seed % 3 == 0 || at(x, z) != Type.CHAOS_HEART) return null;
        return new Vec3(x, 110 + seed / 977 % 60, z);
    }

    static boolean inPocket(double x, double y, double z) {
        Vec3 pocket = pocket(Math.floorDiv(Mth.floor(x), POCKET_GRID), Math.floorDiv(Mth.floor(z), POCKET_GRID));
        return pocket != null && pocket.distanceToSqr(x, y, z) < POCKET_RADIUS * POCKET_RADIUS;
    }

    /** Lightens whatever is inside a pocket; the change reaches the client with the attribute. */
    static void warp(LivingEntity entity, boolean inside) {
        AttributeInstance gravity = entity.getAttribute(Attributes.GRAVITY);
        if (gravity == null) return;
        if (inside && !gravity.hasModifier(POCKET)) gravity.addTransientModifier(new AttributeModifier(POCKET, -0.65, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        else if (!inside) gravity.removeModifier(POCKET);
        // a light fall out of a pocket is no fall at all
        if (inside) entity.resetFallDistance();
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 10 != 0) return;
        Type type = of(player);
        enter(player, type);
        warp(player, type == Type.CHAOS_HEART && inPocket(player.getX(), player.getY(), player.getZ()));
        if (type == null) return;
        Cultivation c = Cultivation.of(player);
        // the volatile qi of the storm eats at those it does not know
        if (type == Type.CHAOS_HEART && !prepared(c) && player.tickCount % 40 == 0 && !player.isCreative()) {
            c.energy = Math.max(0, c.energy - c.maxEnergy() * 0.02f);
            Network.sync(player);
        }
        if (player.tickCount % 20 == 0 && c.tribes.emotionSight) feel((ServerLevel) player.level(), player);
    }

    /** Emotion Sight: the colour of what each creature nearby means toward this one, seen by this one alone. */
    private static void feel(ServerLevel level, ServerPlayer player) {
        int shown = 0;
        for (Mob mob : level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(20))) {
            if (++shown > 16) break;
            boolean hostile = mob.getTarget() == player || mob instanceof net.minecraft.world.entity.monster.Enemy;
            var colour = new DustParticleOptions(new Vector3f(hostile ? 1 : 0.3f, hostile ? 0.15f : 0.75f, hostile ? 0.1f : 1), 1);
            level.sendParticles(player, colour, false, mob.getX(), mob.getY() + mob.getBbHeight() + 0.45, mob.getZ(), 3, 0.08, 0.08, 0.08, 0);
        }
    }

    // ---- what grows out of a vein ----

    /** The mutated thing an herb picked on a vein may bear, or nothing. {@code roll} runs from 0 to 1. */
    static ItemStack mutation(Level level, double x, double z, float roll) {
        if (level.dimension() != BrightColdDimension.LEVEL) return ItemStack.EMPTY;
        return switch (at(x, z)) {
            case CELESTIAL -> roll < 0.2f ? new ItemStack(BrightColdFactions.CELESTIAL_JADE.get()) : ItemStack.EMPTY;
            case BEAST_BLOOD -> roll < 0.2f ? new ItemStack(MortalWares.BEAST_MARROW.get()) : ItemStack.EMPTY;
            case CHAOS_HEART -> roll < 0.15f ? new ItemStack(BrightColdFactions.HEART_GLASS.get()) : ItemStack.EMPTY;
        };
    }
}
