package com.immortalpath;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.DeferredItem;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Bottlenecks and breakthroughs. Training fills a realm's comprehension gauge and stops there; only combat
 * insight plus a trigger (meditation, or a gatekeeper's scroll or seal) opens the next realm.
 */
public class Progression {
    /** Seconds of stillness a meditation breakthrough takes. */
    public static final int MEDITATION = 3;
    private static final ResourceLocation POWER = ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "realm_power");
    private static final ResourceLocation VIGOR = ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "realm_health");

    /** Carries a player to Five Energies. */
    public static final DeferredItem<SealItem> SCROLL = SectContent.ITEMS.register("comprehension_scroll",
            () -> new SealItem(RealmTier.FIVE_ENERGIES));
    /** Carries a player as far as Ultimate Pinnacle. */
    public static final DeferredItem<SealItem> SEAL = SectContent.ITEMS.register("comprehension_seal",
            () -> new SealItem(RealmTier.PINNACLE));

    /** Won only from the master of the Gilded Thunder Court. */
    public static final DeferredItem<SealItem> GOLDEN_SEAL = SectContent.ITEMS.register("golden_thunder_seal",
            () -> new SealItem(RealmTier.PINNACLE));

    /** Carries a mortal to Three Flowers; won from the Azure Tiger. */
    public static final DeferredItem<SealItem> THREE_FLOWERS_SEAL = SectContent.ITEMS.register("three_flowers_seal",
            () -> new SealItem(RealmTier.THREE_FLOWERS));

    /** Carries a player as far as Ultimate Pinnacle; left, sometimes, by the White Bone Ghost Devil. */
    public static final DeferredItem<SealItem> WHITE_BONE_SEAL = SectContent.ITEMS.register("white_bone_seal",
            () -> new SealItem(RealmTier.PINNACLE));

    static void register() {} // loading the class registers the items

    // ---- what Ultimate Pinnacle asks beyond the gauge ----

    /** Weapon mastery and alchemy a soul needs before the last mortal realm. */
    public static final int PINNACLE_WEAPON = Mastery.TRIAL_LEVEL, PINNACLE_ALCHEMY = 5;

    public static boolean weaponProven(Cultivation c) {
        for (Mastery.Weapon weapon : Mastery.Weapon.values()) {
            if (Mastery.level(c, weapon) >= PINNACLE_WEAPON) return true;
        }
        return false;
    }

    public static boolean alchemist(Cultivation c) {
        return Alchemy.level(c) >= PINNACLE_ALCHEMY;
    }

    public static boolean slewMaster(Cultivation c) {
        return c.masters != 0;
    }

    public static boolean worthyOfPinnacle(Cultivation c) {
        return weaponProven(c) && alchemist(c) && slewMaster(c);
    }

    private static void refuseUnworthy(Player player, Cultivation c) {
        player.displayClientMessage(Component.translatable("msg.immortalpath.unworthy"), false);
        if (!weaponProven(c)) player.displayClientMessage(Component.translatable("msg.immortalpath.need_weapon", PINNACLE_WEAPON), false);
        if (!alchemist(c)) player.displayClientMessage(Component.translatable("msg.immortalpath.need_alchemy", PINNACLE_ALCHEMY), false);
        if (!slewMaster(c)) player.displayClientMessage(Component.translatable("msg.immortalpath.need_master"), false);
    }

    /** Who has drawn blood from each great master still standing. Not saved. */
    private static final Map<UUID, java.util.Set<UUID>> CHALLENGERS = new HashMap<>();

    private static int masterBit(LivingEntity entity) {
        return entity instanceof ThunderLord ? 1 << SectCourt.Kind.THUNDER.ordinal()
                : entity instanceof AzureTiger ? 1 << SectCourt.Kind.LOOM.ordinal()
                : entity instanceof GhostDevil ? 1 << SectCourt.Kind.GHOST.ordinal() : 0;
    }

    /** A master's fall counts for everyone who fought him. */
    @SubscribeEvent
    public static void onMasterDeath(net.neoforged.neoforge.event.entity.living.LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        int bit = dead.level().isClientSide ? 0 : masterBit(dead);
        if (bit == 0) return;
        java.util.Set<UUID> fighters = CHALLENGERS.remove(dead.getUUID());
        if (fighters == null) fighters = new java.util.HashSet<>();
        if (event.getSource().getEntity() instanceof Player killer) slay(killer, bit);
        for (UUID id : fighters) {
            Player player = dead.level().getPlayerByUUID(id);
            if (player != null) slay(player, bit);
        }
    }

    private static void slay(Player player, int bit) {
        Cultivation c = Cultivation.of(player);
        if ((c.masters & bit) != 0) return;
        c.masters |= bit;
        player.displayClientMessage(Component.translatable("msg.immortalpath.master_slain"), false);
        Network.sync(player);
    }

    // ---- the gauge ----

    public static boolean bottlenecked(Cultivation c) {
        return !c.awakened && c.training >= c.realm().comprehension;
    }

    public static boolean ready(Cultivation c) {
        return bottlenecked(c) && c.insight >= c.realm().insight;
    }

    /** Combat insight only settles in while the gauge is full. */
    public static void insight(Player player, int amount) {
        Cultivation c = Cultivation.of(player);
        QiCondensation.fight(player, amount);
        if (!bottlenecked(c) || c.insight >= c.realm().insight) return;
        c.insight = Math.min(c.realm().insight, c.insight + amount);
        if (ready(c)) tell(player, "insight_full");
        Network.sync(player);
    }

    static void tell(Player player, String key) {
        player.displayClientMessage(Component.translatable("msg.immortalpath." + key), true);
    }

    // ---- breaking through ----

    /** Meditation alone only opens Three Flowers; the higher mortal realms need a gatekeeper's writing. */
    public static boolean meditate(Player player) {
        Cultivation c = Cultivation.of(player);
        if (c.realm() != RealmTier.MORTAL || !ready(c) || HeartDemon.intercept(player, RealmTier.THREE_FLOWERS)) return false;
        breakthrough(player, RealmTier.THREE_FLOWERS);
        Karma.shift(player, 25);
        return true;
    }

    /** Sets the realm and everything that comes with it. Used by breakthroughs, commands and tests. */
    public static void setRealm(Player player, RealmTier tier) {
        Cultivation c = Cultivation.of(player);
        if (tier.ordinal() >= RealmTier.QI_CONDENSATION.ordinal()) {
            boolean fresh = Cultivation.awaken(player);
            if (!c.awakened || fresh && tier == RealmTier.QI_CONDENSATION) return;
            c.realm = tier == RealmTier.QI_CONDENSATION ? Cultivation.PEAK : tier.ordinal();
            c.energy = c.maxEnergy();
            power(player);
            Network.sync(player);
            return;
        }
        c.awakened = false;
        c.realm = tier.ordinal();
        c.training = 0;
        c.insight = 0;
        c.energy = c.maxEnergy();
        // lightness footwork comes with the first flower
        if (tier.dashCharges > 0) Cultivation.learnQuietly(player, Skills.Skill.VOID_STEP);
        power(player);
        Network.sync(player);
    }

    static void breakthrough(Player player, RealmTier tier) {
        setRealm(player, tier);
        celebrate(player, tier);
        if (tier == RealmTier.PINNACLE) Ascension.invite(player);
    }

    /** The ring and the ink title, seen by everyone nearby. */
    static void celebrate(Player player, RealmTier tier) {
        // the new body arrives whole, and is borne up off the ground for a breath
        power(player);
        player.setHealth(player.getMaxHealth());
        player.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 24, 0, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 100, 0, false, false));
        // it climbs while the qi gathers and opens as ProgressionClient's scene bursts
        ImmortalSounds.BREAKTHROUGH.play(player);
        send(player, new Breakthrough(player.getId(), tier.ordinal()));
        if (tier == RealmTier.THREE_FLOWERS && player.level() instanceof net.minecraft.server.level.ServerLevel level) {
            flowers(level, player);
        }
        if (Talents.waiting(Cultivation.of(player))) {
            player.displayClientMessage(Component.translatable("msg.immortalpath.talent_waiting"), false);
        }
    }

    /** Three Flowers Gathering at the Crown: a lotus seal for essence, breath and spirit above the head. */
    private static void flowers(net.minecraft.server.level.ServerLevel level, Player player) {
        for (int flower = 0; flower < 3; flower++) {
            double turn = flower * Math.PI * 2 / 3;
            double x = player.getX() + Math.cos(turn) * 0.8, z = player.getZ() + Math.sin(turn) * 0.8;
            for (int petal = 0; petal < 8; petal++) {
                double a = petal * Math.PI / 4;
                level.sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD, x + Math.cos(a) * 0.3,
                        player.getY() + 2.9, z + Math.sin(a) * 0.3, 1, 0, 0, 0, 0);
            }
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.CHERRY_LEAVES, x, player.getY() + 3, z, 12,
                    0.25, 0.1, 0.25, 0);
        }
    }

    /** A scroll or seal breaks the bottleneck at once, once the insight is there. */
    public static class SealItem extends Item {
        private final RealmTier highest;

        SealItem(RealmTier highest) {
            super(new Item.Properties().stacksTo(16).fireResistant());
            this.highest = highest;
        }

        public boolean apply(Player player) {
            Cultivation c = Cultivation.of(player);
            // a breakthrough already held by the heart demon: raise it again, keep the seal
            if (c.social.pendingRealm != 0 && HeartDemon.intercept(player, RealmTier.of(c.social.pendingRealm))) return false;
            RealmTier next = RealmTier.of(c.realm().ordinal() + 1);
            String problem = c.awakened || next.ordinal() > highest.ordinal() ? "seal_too_weak"
                    : !bottlenecked(c) ? "seal_no_bottleneck" : !ready(c) ? "seal_no_insight"
                    : next == RealmTier.FIVE_ENERGIES && ElementalRite.count(c) < ElementalRite.NEEDED
                    ? "rite_incomplete" : null;
            if (problem != null) {
                tell(player, problem);
                return false;
            }
            if (next == RealmTier.PINNACLE && !worthyOfPinnacle(c)) {
                refuseUnworthy(player, c);
                return false;
            }
            if (HeartDemon.intercept(player, next)) return true; // spent: the shadow must fall first
            breakthrough(player, next);
            Karma.shift(player, 25);
            return true;
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (!level.isClientSide && apply(player)) stack.consume(1, player);
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }

        @Override
        public boolean isFoil(ItemStack stack) {
            return true;
        }
    }

    /** The realm's extra striking force and health, as plain attributes so every weapon and mod sees them. */
    static void power(Player player) {
        AttributeInstance health = player.getAttribute(Attributes.MAX_HEALTH);
        if (health != null) {
            Cultivation c = Cultivation.of(player);
            int extra = c.realm().health + Foundation.builtHealth(c) + (Talents.has(c, Talents.Talent.IRON_SKIN) ? 4 : 0);
            AttributeModifier had = health.getModifier(VIGOR);
            // saved with the player, so a full bar is still full after logging back in
            if (had == null ? extra > 0 : had.amount() != extra) {
                health.removeModifier(VIGOR);
                if (extra > 0) health.addPermanentModifier(new AttributeModifier(VIGOR, extra, AttributeModifier.Operation.ADD_VALUE));
                if (player.getHealth() > player.getMaxHealth()) player.setHealth(player.getMaxHealth());
            }
        }
        AttributeInstance damage = player.getAttribute(Attributes.ATTACK_DAMAGE);
        if (damage == null) return;
        double bonus = Cultivation.of(player).realm().attack + Foundation.builtAttack(Cultivation.of(player));
        damage.removeModifier(POWER);
        if (bonus > 0) damage.addTransientModifier(new AttributeModifier(POWER, bonus, AttributeModifier.Operation.ADD_VALUE));
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && player.tickCount % 20 == 0) power(player);
    }

    /**
     * The share of a creature's blow this player turns aside: all of the realm's guard against an enemy of the same
     * realm or lower, and half as much again for each realm the enemy stands above.
     */
    static float guard(Cultivation c, net.minecraft.world.entity.Entity attacker) {
        Threat.Entry entry = Threat.of(attacker);
        int above = entry == null ? 0 : Math.max(0, entry.realm().ordinal() - c.rank());
        return c.realm().guard / (1 << above);
    }

    /** A higher body turns part of a creature's blow aside; the Tiger's finger and the void go straight through. */
    @SubscribeEvent
    public static void onGuard(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide
                || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                || event.getSource().is(DamageTypeTags.BYPASSES_RESISTANCE)
                || event.getSource().is(AzureTiger.SEVERING)) return;
        // falls and fire are no one's blow
        if (!(event.getSource().getEntity() instanceof LivingEntity attacker) || attacker == player) return;
        float guard = guard(Cultivation.of(player), attacker);
        if (guard > 0) event.setAmount(event.getAmount() * (1 - guard));
    }

    @SubscribeEvent
    public static void onRespawn(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent event) {
        power(event.getEntity());
        if (!event.isEndConquered()) event.getEntity().setHealth(event.getEntity().getMaxHealth());
    }

    // ---- growth that is not a breakthrough ----

    public static final int TRAINED = 0, MASTERED = 1, BREWED = 2;

    /** Shows everyone nearby that something in this player has grown. */
    static void grew(Player player, int kind, int detail) {
        send(player, new Growth(player.getId(), kind, detail));
    }

    // ---- combat: insight and the marks of each realm ----

    private static final class Combo {
        int hits;
        long until;
    }

    private static final Map<UUID, Combo> COMBOS = new HashMap<>();
    /** When a fully drawn swing was last made; read after the attack strength has reset. */
    private static final Map<UUID, Long> CHARGED = new HashMap<>();

    @SubscribeEvent
    public static void onSwing(AttackEntityEvent event) {
        Player player = event.getEntity();
        if (!player.level().isClientSide && player.getAttackStrengthScale(0.5f) > 0.85f) {
            CHARGED.put(player.getUUID(), player.level().getGameTime());
        }
    }

    public static boolean heavy(ItemStack weapon) {
        return weapon.getItem() instanceof AxeItem || weapon.is(Arsenal.GREAT_SABRE.get()) || weapon.is(Arsenal.THUNDER_GREATSWORD.get())
                || weapon.is(Arsenal.GUANDAO.get()) || weapon.is(Arsenal.IRON_STAFF.get());
    }

    @SubscribeEvent
    public static void onHit(LivingDamageEvent.Post event) {
        LivingEntity target = event.getEntity();
        if (!target.level().isClientSide && masterBit(target) != 0 && event.getSource().getEntity() instanceof Player fighter) {
            CHALLENGERS.computeIfAbsent(target.getUUID(), id -> new java.util.HashSet<>()).add(fighter.getUUID());
        }
        // a direct blow from the hand, not an arrow or an art
        if (!(event.getSource().getDirectEntity() instanceof Player player) || player.level().isClientSide
                || !(target instanceof Enemy)) return;
        Long swung = CHARGED.remove(player.getUUID());
        if (swung == null || swung != player.level().getGameTime()) return;
        struck(player, target);
    }

    /** A clean, fully charged blow: a point of insight, and whatever the realm adds to it. */
    static void struck(Player player, LivingEntity target) {
        insight(player, 1);
        int tier = Cultivation.of(player).getVfxTier();
        if (tier < 1) return;
        long now = player.level().getGameTime();
        Combo combo = COMBOS.computeIfAbsent(player.getUUID(), id -> new Combo());
        combo.hits = now <= combo.until ? combo.hits + 1 : 1;
        combo.until = now + 40;
        boolean finisher = combo.hits >= 3 || !target.isAlive();
        if (finisher) combo.hits = 0;
        send(player, new Strike(player.getId(), target.getId(), tier, heavy(player.getMainHandItem()), finisher));
    }

    // ---- messages ----

    private static void send(Player player, CustomPacketPayload payload) {
        if (player instanceof ServerPlayer server && server.connection != null && server.connection.hasChannel(payload.type())) {
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(server, payload);
        }
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, name));
    }

    public record Breakthrough(int player, int realm) implements CustomPacketPayload {
        public static final Type<Breakthrough> TYPE = Progression.type("breakthrough");
        public static final StreamCodec<ByteBuf, Breakthrough> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Breakthrough::player, ByteBufCodecs.VAR_INT, Breakthrough::realm, Breakthrough::new);

        @Override
        public Type<Breakthrough> type() {
            return TYPE;
        }
    }

    public record Growth(int player, int kind, int detail) implements CustomPacketPayload {
        public static final Type<Growth> TYPE = Progression.type("growth");
        public static final StreamCodec<ByteBuf, Growth> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Growth::player, ByteBufCodecs.VAR_INT, Growth::kind,
                ByteBufCodecs.VAR_INT, Growth::detail, Growth::new);

        @Override
        public Type<Growth> type() {
            return TYPE;
        }
    }

    public record Strike(int player, int target, int tier, boolean heavy, boolean finisher) implements CustomPacketPayload {
        public static final Type<Strike> TYPE = Progression.type("strike");
        public static final StreamCodec<ByteBuf, Strike> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Strike::player, ByteBufCodecs.VAR_INT, Strike::target,
                ByteBufCodecs.VAR_INT, Strike::tier, ByteBufCodecs.BOOL, Strike::heavy,
                ByteBufCodecs.BOOL, Strike::finisher, Strike::new);

        @Override
        public Type<Strike> type() {
            return TYPE;
        }
    }

    static void payloads(PayloadRegistrar registrar) {
        registrar.playToClient(Breakthrough.TYPE, Breakthrough.CODEC, (payload, context) -> ProgressionClient.breakthrough(payload));
        registrar.playToClient(Growth.TYPE, Growth.CODEC, (payload, context) -> ProgressionClient.growth(payload));
        registrar.playToClient(Strike.TYPE, Strike.CODEC, (payload, context) -> ProgressionClient.strike(payload));
    }
}
