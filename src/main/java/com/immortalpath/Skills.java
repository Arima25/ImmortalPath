package com.immortalpath;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Martial skills, sword combos, meditation and the events that feed training. */
public class Skills {
    public enum Skill {
        // id, inner energy cost, cooldown ticks, lowest rank, has its own key
        REED_STEP("reed_step", 15, 40, 0, true),
        QUARRY_PALM("quarry_palm", 20, 60, 0, true),
        OXHIDE_BREATH("oxhide_breath", 30, 400, 1, true),
        QI_EDGE("qi_edge", 35, 50, Cultivation.AWAKENED, true),
        THIRD_RIPPLE("third_ripple", 12, 0, 1, false),
        // weapon arts share one key and follow the held weapon; new skills must be added at the end
        SEVERING_ARC("severing_arc", 20, 60, 1, false),
        GALE_THRUST("gale_thrust", 20, 60, 1, false),
        HUNTING_STAR("hunting_star", 20, 100, 1, false),
        GALE_FAN("gale_fan", 20, 60, 1, false),
        TURNING_CANOPY("turning_canopy", 25, 100, 1, false),
        VOID_ECLIPSE("void_eclipse", 120, 400, Cultivation.AWAKENED, false),
        // a movement art: its cooldown only stops double presses, VoidStep keeps the charges
        VOID_STEP("void_step", 8, 3, 1, false),
        // the lightning arts of the Gilded Thunder Court, won only from its master
        THUNDER_PALM("thunder_palm", 30, 80, 1, true),
        SEVEN_THUNDERS("seven_thunders", 90, 400, 2, true),
        THUNDER_PALACE("thunder_palace", 50, 600, 3, true),
        // a body talent: nothing to press
        THUNDER_BODY("thunder_body", 0, 0, 1, false),
        // the Azure Tiger's body refinement: nothing to press either
        AZURE_BODY("azure_body", 0, 0, 1, false),
        // what a player can hold of the Sealed Celestial's spells, learned only from his torn scroll
        CALL_WIND("call_the_wind", 120, 500, Cultivation.AWAKENED, true),
        MAGIC_ARSENAL("magic_arsenal", 150, 600, Cultivation.AWAKENED, true),
        ICE_SEAL("ice_seal", 160, 700, Cultivation.AWAKENED, true),
        // the first spell of one's own element, given by the sixth layer of Qi Condensation
        ROOT_ART("root_art", 45, 160, Cultivation.AWAKENED, true);

        public final String id;
        public final int cost, cooldown, rank;
        public final boolean keyed;

        Skill(String id, int cost, int cooldown, int rank, boolean keyed) {
            this.id = id;
            this.cost = cost;
            this.cooldown = cooldown;
            this.rank = rank;
            this.keyed = keyed;
        }

        public boolean weaponArt() {
            return this == SEVERING_ARC || this == GALE_THRUST || this == HUNTING_STAR || this == GALE_FAN
                    || this == TURNING_CANOPY;
        }

        /** Works by itself and takes no key. */
        public boolean passive() {
            return this == THIRD_RIPPLE || this == THUNDER_BODY || this == AZURE_BODY;
        }

        /** Taken only from one master: no teacher or inheritance hands it out. */
        public boolean exclusive() {
            return lightning() || celestial() || this == THUNDER_BODY || this == AZURE_BODY || this == ROOT_ART;
        }

        public boolean celestial() {
            return this == CALL_WIND || this == MAGIC_ARSENAL || this == ICE_SEAL;
        }

        public boolean lightning() {
            return this == THUNDER_PALM || this == SEVEN_THUNDERS || this == THUNDER_PALACE;
        }

        public Component displayName() {
            return Component.translatable("skill.immortalpath." + id);
        }
    }

    /** Server-side entry point for a skill key press. Returns true if the skill fired. */
    public static boolean use(Player player, Skill skill) {
        if (!skill.keyed || skill == Skill.ROOT_ART && Cultivation.of(player).knows(skill) && !RootArt.ready(player)
                || !spend(player, skill)) return false;
        DragonVeinZone.strike(player, skill, () -> DaoPath.art(() -> perform(player, skill)));
        Cultivation.addTraining(player, 1);
        Network.sync(player);
        return true;
    }

    private static void perform(Player player, Skill skill) {
        switch (skill) {
            case REED_STEP -> reedStep(player);
            case QUARRY_PALM -> quarryPalm(player);
            case OXHIDE_BREATH -> {
                player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 160, 1));
                particles(player, ParticleTypes.WAX_ON, player.position().add(0, 1, 0), 30, 0.5);
                sound(player, SoundEvents.ARMOR_EQUIP_IRON.value(), 0.8f);
            }
            case QI_EDGE -> qiEdge(player);
            case THUNDER_PALM -> thunderPalm(player);
            case SEVEN_THUNDERS -> sevenThunders(player);
            case THUNDER_PALACE -> thunderPalace(player);
            case CALL_WIND, MAGIC_ARSENAL, ICE_SEAL -> CelestialSpells.art(player, skill);
            case ROOT_ART -> RootArt.cast(player);
            default -> { }
        }
    }

    /** The weapon art that goes with what is held, or null. */
    private static Skill artFor(Player player) {
        return artOf(Mastery.weapon(player.getMainHandItem()));
    }

    static Skill artOf(Mastery.Weapon weapon) {
        return switch (weapon) {
            case SWORD -> Skill.SEVERING_ARC;
            case SPEAR -> Skill.GALE_THRUST;
            case BOW -> Skill.HUNTING_STAR;
            case FAN -> Skill.GALE_FAN;
            case UMBRELLA -> Skill.TURNING_CANOPY;
            case NONE -> null;
        };
    }

    /** A skill fired from the key the player gave it. Returns true if it fired. */
    public static boolean activate(Player player, Skill skill) {
        if (skill.keyed) return use(player, skill);
        if (skill == Skill.VOID_ECLIPSE) return VoidEclipse.cast(player);
        if (skill.passive()) return false; // it answers the combo, or simply is
        if (skill == Skill.VOID_STEP) return false; // the client sends it with a direction, see VoidStep
        if (artFor(player) != skill) {
            player.displayClientMessage(Component.translatable("msg.immortalpath.wrong_weapon", skill.displayName()), true);
            return false;
        }
        return weaponArt(player);
    }

    /** The weapon art key: which art fires depends on what is in the main hand. */
    public static boolean weaponArt(Player player) {
        if (player.getMainHandItem().is(Arsenal.AZURE_GAUNTLETS.get())) return AzureTiger.gauntletCombo(player);
        if (player.getMainHandItem().is(Arsenal.MOLTEN_GREATSWORD.get())) return Suruhtra.moltenArt(player);
        Skill skill = artFor(player);
        if (skill == null) {
            player.displayClientMessage(Component.translatable("msg.immortalpath.no_weapon"), true);
            return false;
        }
        if (!spend(player, skill)) return false;
        DaoPath.art(() -> {
            switch (skill) {
                case SEVERING_ARC -> severingArc(player);
                case GALE_THRUST -> galeThrust(player);
                case GALE_FAN -> galeFan(player);
                case TURNING_CANOPY -> turningCanopy(player);
                default -> HuntingStar.prime(player);
            }
        });
        Cultivation.addTraining(player, 1);
        Network.sync(player);
        return true;
    }

    /** A wide cut of sword force, seven blocks deep. */
    private static void severingArc(Player player) {
        Vec3 look = player.getLookAngle();
        float damage = 8 + Cultivation.of(player).rank() * 2;
        for (LivingEntity target : player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(7),
                e -> e != player && e.isAlive())) {
            Vec3 to = target.getBoundingBox().getCenter().subtract(player.getEyePosition());
            if (to.length() <= 7 && to.normalize().dot(look) > 0.5 && player.hasLineOfSight(target)) {
                target.hurt(player.damageSources().playerAttack(player), damage);
            }
        }
        float yaw = (float) Math.atan2(look.z, look.x);
        for (int i = -8; i <= 8; i++) {
            double a = yaw + i * 0.11;
            particles(player, ParticleTypes.SWEEP_ATTACK, player.position().add(Math.cos(a) * 4, 1.1, Math.sin(a) * 4), 1, 0);
        }
        sound(player, SoundEvents.PLAYER_ATTACK_SWEEP, 0.6f);
    }

    /** A narrow lunge that pierces everything in a nine block line. */
    private static void galeThrust(Player player) {
        Vec3 start = player.getEyePosition();
        Vec3 end = start.add(player.getLookAngle().scale(9));
        end = player.level().clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getLocation();
        float damage = 10 + Cultivation.of(player).rank() * 2;
        for (LivingEntity target : player.level().getEntitiesOfClass(LivingEntity.class, new AABB(start, end).inflate(1),
                e -> e != player && e.isAlive())) {
            if (target.getBoundingBox().inflate(0.4).clip(start, end).isPresent()) {
                target.hurt(player.damageSources().playerAttack(player), damage);
            }
        }
        double length = start.distanceTo(end);
        for (double d = 1; d < length; d += 0.5) {
            particles(player, ParticleTypes.CRIT, start.add(end.subtract(start).scale(d / length)), 3, 0.1);
        }
        Vec3 look = player.getLookAngle();
        player.setDeltaMovement(look.x * 0.8, 0.2, look.z * 0.8);
        player.hurtMarked = true;
        sound(player, SoundEvents.TRIDENT_THROW.value(), 1.3f);
    }

    /** A great sweep of the fan: everything in front is hurled back, arrows included. */
    private static void galeFan(Player player) {
        Vec3 look = player.getLookAngle();
        float damage = 4 + Cultivation.of(player).rank() * 2;
        AABB area = player.getBoundingBox().inflate(8);
        for (Entity other : player.level().getEntities(player, area)) {
            Vec3 to = other.getBoundingBox().getCenter().subtract(player.getEyePosition());
            if (to.length() > 8 || to.normalize().dot(look) < 0.5) continue;
            if (other instanceof Projectile shot) {
                shot.setDeltaMovement(look.scale(1.2));
                shot.hurtMarked = true;
            } else if (other instanceof LivingEntity target && player.hasLineOfSight(target)
                    && target.hurt(player.damageSources().playerAttack(player), damage)) {
                target.knockback(2.0, -look.x, -look.z);
            }
        }
        for (double d = 1.5; d <= 7; d += 1.5) {
            particles(player, ParticleTypes.CLOUD, player.getEyePosition().add(look.scale(d)), 8, d * 0.15);
        }
        sound(player, SoundEvents.PHANTOM_FLAP, 0.6f);
    }

    /** The spinning canopy cuts all around and throws aside incoming shots. */
    private static void turningCanopy(Player player) {
        float damage = 7 + Cultivation.of(player).rank() * 2;
        for (Entity other : player.level().getEntities(player, player.getBoundingBox().inflate(4))) {
            if (other instanceof Projectile shot && shot.getOwner() != player) {
                shot.discard();
            } else if (other instanceof LivingEntity target
                    && target.hurt(player.damageSources().playerAttack(player), damage)) {
                target.knockback(1.0, player.getX() - target.getX(), player.getZ() - target.getZ());
            }
        }
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 60));
        for (int i = 0; i < 16; i++) {
            double a = i * Math.PI / 8;
            particles(player, ParticleTypes.SWEEP_ATTACK, player.position().add(Math.cos(a) * 3, 1.2, Math.sin(a) * 3), 1, 0);
        }
        sound(player, SoundEvents.TRIDENT_RIPTIDE_1.value(), 1.6f);
    }

    /** What an art costs this cultivator: lightning comes easier to a body made of it. */
    static int cost(Cultivation c, Skill skill) {
        int cost = skill.lightning() && c.knows(Skill.THUNDER_BODY) ? skill.cost * 7 / 10 : skill.cost;
        return Talents.has(c, Talents.Talent.FRUGAL) ? cost * 4 / 5 : cost;
    }

    static boolean spend(Player player, Skill skill) {
        Cultivation c = Cultivation.of(player);
        long now = player.level().getGameTime();
        String problem = null;
        if (!c.knows(skill)) problem = "not_learned";
        else if (c.rank() < skill.rank) problem = "rank_too_low";
        else if (now < c.readyAt[skill.ordinal()]) problem = "cooling";
        else if (c.energy < DragonVeinZone.cost(player, skill, cost(c, skill))) problem = "no_energy";
        if (problem != null) {
            player.displayClientMessage(Component.translatable("msg.immortalpath." + problem), true);
            return false;
        }
        c.energy -= DragonVeinZone.cost(player, skill, cost(c, skill));
        c.readyAt[skill.ordinal()] = now + skill.cooldown;
        WeaponTrial.cast(player, skill);
        return true;
    }

    private static void reedStep(Player player) {
        Vec3 look = player.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0, look.z).normalize();
        double power = Cultivation.of(player).awakened ? 2.2 : 1.4;
        particles(player, ParticleTypes.CLOUD, player.position(), 16, 0.3);
        player.setDeltaMovement(flat.x * power, 0.32, flat.z * power);
        player.hurtMarked = true;
        player.fallDistance = 0;
        sound(player, SoundEvents.PHANTOM_FLAP, 1.6f);
    }

    private static void quarryPalm(Player player) {
        Vec3 look = player.getLookAngle();
        float damage = 6 + Cultivation.of(player).rank() * 2;
        AABB area = player.getBoundingBox().inflate(4);
        for (LivingEntity target : player.level().getEntitiesOfClass(LivingEntity.class, area, e -> e != player && e.isAlive())) {
            Vec3 to = target.getBoundingBox().getCenter().subtract(player.getEyePosition());
            if (to.length() > 4.5 || to.normalize().dot(look) < 0.6 || !player.hasLineOfSight(target)) continue;
            if (target.hurt(player.damageSources().playerAttack(player), damage)) {
                target.knockback(1.5, -look.x, -look.z);
            }
        }
        particles(player, ParticleTypes.EXPLOSION, player.getEyePosition().add(look.scale(2)), 1, 0);
        sound(player, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 0.7f);
    }

    // ---- lightning ----

    /** A crescent of golden force thrown from the palm: ten blocks, and it throws back what it meets. */
    private static void thunderPalm(Player player) {
        Vec3 flat = player.getLookAngle().multiply(1, 0, 1).normalize();
        float damage = 8 + Cultivation.of(player).rank() * 2;
        for (LivingEntity target : player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(11),
                e -> e != player && e.isAlive())) {
            Vec3 to = target.position().subtract(player.position());
            double along = to.multiply(1, 0, 1).dot(flat), across = to.multiply(1, 0, 1).subtract(flat.scale(along)).length();
            if (along <= 0 || along > 10 || Math.abs(to.y) > 3 || across > 2 + along * 0.12 || !player.hasLineOfSight(target)) continue;
            if (target.hurt(player.damageSources().playerAttack(player), damage)) target.knockback(1.4, -flat.x, -flat.z);
        }
        thunderFx(player, ThunderLord.Fx.CRESCENT, player.position(), flat, 10, 9);
        sound(player, SoundEvents.FIREWORK_ROCKET_BLAST, 0.8f);
    }

    /** Bolts still to fall from a Sevenfold Scripture, by caster. */
    private record Volley(long at, Vec3 where) {}

    private static final Map<UUID, List<Volley>> VOLLEYS = new HashMap<>();

    /** Seven bolts, one after another, on whatever hostile stands near: marked first, then struck. */
    private static void sevenThunders(Player player) {
        List<LivingEntity> foes = player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(12),
                e -> e != player && e.isAlive() && (e instanceof Enemy || e instanceof Mob mob && mob.getTarget() == player)
                        && player.hasLineOfSight(e));
        foes.sort(Comparator.comparingDouble(player::distanceToSqr));
        Vec3 ahead = player.getLookAngle().multiply(1, 0, 1).normalize();
        long now = player.level().getGameTime();
        List<Volley> volleys = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            // with nothing to seek, they walk out in front of the caster
            Vec3 where = foes.isEmpty() ? player.position().add(ahead.scale(3 + i * 1.5)) : foes.get(i % foes.size()).position();
            volleys.add(new Volley(now + 12 + i * 4, where));
        }
        VOLLEYS.put(player.getUUID(), volleys);
        thunderFx(player, ThunderLord.Fx.RING, player.position(), ahead, 5, 14);
        sound(player, SoundEvents.BEACON_ACTIVATE, 1.7f);
    }

    private static void strikeVolleys(Player player) {
        List<Volley> volleys = VOLLEYS.get(player.getUUID());
        if (volleys == null) return;
        long now = player.level().getGameTime();
        float damage = 6 + Cultivation.of(player).rank() * 2;
        for (Iterator<Volley> it = volleys.iterator(); it.hasNext(); ) {
            Volley volley = it.next();
            if (now < volley.at) continue;
            it.remove();
            for (LivingEntity target : player.level().getEntitiesOfClass(LivingEntity.class,
                    new AABB(volley.where, volley.where).inflate(1.8, 3, 1.8), e -> e != player && e.isAlive())) {
                target.invulnerableTime = 0;
                target.hurt(player.damageSources().playerAttack(player), damage);
            }
            thunderFx(player, ThunderLord.Fx.PILLAR, volley.where, new Vec3(0, 0, 1), 1.8f, 12);
            player.level().playSound(null, volley.where.x, volley.where.y, volley.where.z, SoundEvents.LIGHTNING_BOLT_IMPACT,
                    SoundSource.PLAYERS, 1f, 1.3f);
        }
        if (volleys.isEmpty()) VOLLEYS.remove(player.getUUID());
    }

    /** Ticks an open Inner Thunder Palace has left, by caster. */
    private static final Map<UUID, Long> PALACES = new HashMap<>();

    /** For a while the body is a palace of thunder: hard to hurt, and it bites whoever strikes it. */
    private static void thunderPalace(Player player) {
        PALACES.put(player.getUUID(), player.level().getGameTime() + 200);
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 200, 1));
        thunderFx(player, ThunderLord.Fx.RING, player.position(), new Vec3(0, 0, 1), 3, 14);
        sound(player, SoundEvents.TRIDENT_THUNDER.value(), 1.4f);
    }

    static boolean inPalace(Player player) {
        return PALACES.getOrDefault(player.getUUID(), 0L) > player.level().getGameTime();
    }

    /** Set while a Palace spark is landing: a spark is never answered with a spark. */
    private static boolean sparking;

    /** The Sacred Lightning Body and the Palace turn lightning aside; the Palace answers a blow with a spark. */
    @SubscribeEvent
    public static void onStruck(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide) return;
        boolean palace = inPalace(player);
        if (event.getSource().is(DamageTypeTags.IS_LIGHTNING)
                && (palace || Cultivation.of(player).knows(Skill.THUNDER_BODY))) {
            event.setCanceled(true);
            return;
        }
        if (palace && !sparking && event.getSource().getDirectEntity() instanceof LivingEntity attacker && attacker != player) {
            sparking = true;
            try {
                attacker.hurt(player.damageSources().indirectMagic(player, player), 4);
            } finally {
                sparking = false;
            }
            thunderFx(player, ThunderLord.Fx.PILLAR, attacker.position(), new Vec3(0, 0, 1), 1, 8);
        }
    }

    private static void thunderFx(Player player, ThunderLord.Fx kind, Vec3 at, Vec3 way, float size, int ticks) {
        if (!(player.level() instanceof ServerLevel level)) return;
        ThunderLord.Effect effect = new ThunderLord.Effect(player.getId(), kind.ordinal(), at, way, size, ticks, 1);
        for (ServerPlayer watcher : level.players()) {
            if (watcher.position().distanceToSqr(at) < 64 * 64 && watcher.connection.hasChannel(ThunderLord.Effect.TYPE)) {
                PacketDistributor.sendToPlayer(watcher, effect);
            }
        }
    }

    private static void qiEdge(Player player) {
        Vec3 start = player.getEyePosition();
        Vec3 end = start.add(player.getLookAngle().scale(20));
        // stop at walls
        end = player.level().clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getLocation();
        for (LivingEntity target : player.level().getEntitiesOfClass(LivingEntity.class, new AABB(start, end).inflate(1),
                e -> e != player && e.isAlive())) {
            if (target.getBoundingBox().inflate(0.6).clip(start, end).isPresent()) {
                target.hurt(player.damageSources().playerAttack(player), 14);
            }
        }
        double length = start.distanceTo(end);
        for (double d = 1; d < length; d += 0.5) {
            particles(player, ParticleTypes.END_ROD, start.add(end.subtract(start).scale(d / length)), 2, 0.1);
        }
        sound(player, SoundEvents.TRIDENT_RIPTIDE_1.value(), 1.4f);
    }

    /** Weapon combo: every third fully charged sword hit sweeps everything nearby. */
    @SubscribeEvent
    public static void onAttack(AttackEntityEvent event) {
        Player player = event.getEntity();
        if (player.level().isClientSide || !(event.getTarget() instanceof LivingEntity struck)) return;
        if (!player.getMainHandItem().is(ItemTags.SWORDS) || player.getAttackStrengthScale(0.5f) < 0.85f) return;
        Cultivation c = Cultivation.of(player);
        if (!c.knows(Skill.THIRD_RIPPLE)) return;
        long now = player.level().getGameTime();
        c.combo = now <= c.comboUntil ? c.combo + 1 : 1;
        c.comboUntil = now + 40;
        if (c.combo < 3) return;
        c.combo = 0;
        // a passive palm would break a weapon trial unasked
        if (WeaponTrial.active(player) || !spend(player, Skill.THIRD_RIPPLE)) return;
        for (LivingEntity target : player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(3.5),
                e -> e != player && e != struck && e.isAlive())) {
            target.hurt(player.damageSources().playerAttack(player), 5 + c.rank() * 2);
        }
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            particles(player, ParticleTypes.SWEEP_ATTACK, player.position().add(Math.cos(a) * 2, 1, Math.sin(a) * 2), 1, 0);
        }
        sound(player, SoundEvents.PLAYER_ATTACK_SWEEP, 0.8f);
        Network.sync(player);
    }

    /** Regenerates inner energy. Sneaking while standing still is meditation. */
    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        DaoPath.art(() -> strikeVolleys(player));
        if (player.tickCount % 20 != 0) return;
        Cultivation c = Cultivation.of(player);
        boolean meditating = player.isShiftKeyDown() && player.onGround()
                && player.walkDist - player.walkDistO < 0.01f;
        int regen = c.realm().regen;
        if (Talents.has(c, Talents.Talent.DEEP_BREATH)) regen = regen * 3 / 2;
        regen += SectReputation.regenBonus(player, c);
        if (player.hasEffect(MortalWares.SWIFT_BREATH)) regen += regen / 2 + 1;
        // stillness in one's own cave abode is a little deeper
        if (meditating && Artifact.inside(player)) regen += regen / 2 + 1;
        regen = Math.round(regen * Foundation.might(c)) + TeaDao.tick(player, meditating);
        regen = MuspelheimQualification.regen(player,regen,meditating);
        if (meditating && HomesteadData.resting(player)) regen++;
        regen = DragonVeinZone.regen(player, regen);
        SectReputation.rest(player, meditating);
        c.energy = Math.min(c.maxEnergy(), c.energy + (meditating ? regen * 3 + 2 : regen));
        // stillness at a full bottleneck is one way through it
        // and at the pinnacle, one who has put down the gate's guard may call heaven down without the gate
        boolean mortal = c.realm() == RealmTier.MORTAL;
        boolean heaven = c.realm() == RealmTier.PINNACLE && c.social.suruhtra > 0 && !c.edge
                && Progression.bottlenecked(c) && !Tribulation.undergoing(player);
        if (meditating && (mortal || heaven) && Progression.ready(c)) {
            if (++c.meditation < Progression.MEDITATION) Progression.tell(player, "breaking_through");
            else if (mortal) Progression.meditate(player);
            else {
                c.meditation = 0;
                Tribulation.start(player, false);
            }
        } else {
            c.meditation = 0;
        }
        ElementalRite.tick(player, meditating);
        SpiritRoot.tick(player, meditating);
        QiCondensation.tick(player, meditating);
        BodyRefinement.training(player, meditating);
        Shipwright.settle(player, meditating);
        // pill toxicity fades a point a second, four times as fast in meditation
        c.toxicity = Math.max(0, c.toxicity - (meditating ? 4 : 1));
        SoulBanner.calm(player, meditating);
        if (meditating) {
            Cultivation.addTraining(player, c.awakened ? 3 : 1);
            particles(player, ParticleTypes.ENCHANT, player.position().add(0, 1.5, 0), 24, 0.6);
        }
        Network.sync(player);
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof Player fallen) {
            VOLLEYS.remove(fallen.getUUID());
            PALACES.remove(fallen.getUUID());
        }
        if (!(event.getSource().getEntity() instanceof Player player) || player.level().isClientSide) return;
        Cultivation.addTraining(player, Math.max(1, (int) event.getEntity().getAttributeBaseValue(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH) / 4));
        if (event.getEntity() instanceof SectContent.SectFighter fighter && fighter.isMaster()
                && !fighter.getTags().contains(Karma.HUNTER)) {
            Cultivation.of(player).sectWins++;
            player.displayClientMessage(Component.translatable("msg.immortalpath.sect_defeated_" + fighter.sect()), false);
        }
        Network.sync(player);
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        Network.sync(event.getEntity());
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        Network.sync(event.getEntity());
    }

    @SubscribeEvent
    public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        VOLLEYS.remove(event.getEntity().getUUID());
        Network.sync(event.getEntity());
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        VOLLEYS.remove(event.getEntity().getUUID());
        PALACES.remove(event.getEntity().getUUID());
    }

    /** /immortalpath train|learnall|reset, for operators to test with. */
    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("immortalpath").requires(s -> s.hasPermission(2))
                .then(Commands.literal("train").then(Commands.argument("amount", IntegerArgumentType.integer(1, 100000))
                        .executes(ctx -> {
                            ServerPlayer p = ctx.getSource().getPlayerOrException();
                            Cultivation.addTraining(p, IntegerArgumentType.getInteger(ctx, "amount"));
                            Network.sync(p);
                            return 1;
                        })))
                .then(Commands.literal("realm").then(Commands.argument("tier", IntegerArgumentType.integer(0, RealmTier.values().length - 1))
                        .executes(ctx -> {
                            ServerPlayer p = ctx.getSource().getPlayerOrException();
                            Progression.setRealm(p, RealmTier.of(IntegerArgumentType.getInteger(ctx, "tier")));
                            Network.sync(p);
                            return 1;
                        })))
                .then(Commands.literal("clearoldisle").executes(ctx -> {
                    int gone = Ascension.clearOldIsle(ctx.getSource().getServer().overworld());
                    ctx.getSource().sendSuccess(() -> Component.translatable("msg.immortalpath.old_isle", gone), true);
                    return gone;
                }))
                .then(Commands.literal("learnall").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    for (Skill s : Skill.values()) Cultivation.learn(p, s);
                    return 1;
                }))
                .then(Commands.literal("reset").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    p.setData(Cultivation.TYPE, new Cultivation());
                    Network.sync(p);
                    return 1;
                })));
    }

    private static void particles(Player player, ParticleOptions type, Vec3 at, int count, double spread) {
        if (player.level() instanceof ServerLevel level) {
            level.sendParticles(type, at.x, at.y, at.z, count, spread, spread, spread, 0.02);
        }
    }

    private static void sound(Player player, SoundEvent event, float pitch) {
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), event, SoundSource.PLAYERS, 1f, pitch);
    }
}
