package com.immortalpath;

import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * The arts of the Sealed Celestial, and the small versions a player can learn from his scroll. The server works each
 * one out; clients hear only that it was cast and which blows it sent, and draw both from the same sums, so that what
 * is seen is what strikes.
 */
public class CelestialSpells {
    /** Ticks of warning, and ticks from the first sign to the last. */
    enum Spell {
        SLASH(20, 84), PURSUIT(20, 60), WIND(30, 190), RAIN(30, 165), ARSENAL(40, 170), COLLAPSE(34, 110), MOON(40, 250),
        CONFINEMENT(22, 100), MONOLITHS(50, 200), CLEAR_SKIES(40, 80), NETHER(30, 150), ICE_SEAL(50, 130), EXTINCTION(50, 110);

        final int wind, life;

        Spell(int wind, int life) {
            this.wind = wind;
            this.life = life;
        }

        /** Whether it belongs with the great ones, after which he has to catch his breath. */
        boolean major() {
            return this != SLASH && this != PURSUIT;
        }
    }

    enum Kind { LANCE, CRESCENT, METEOR, SPIRE, CUBE, RIP }

    /** How far his arts are seen and reach. */
    static final double SEEN = 320;
    public static final ResourceKey<DamageType> DAO = ResourceKey.create(Registries.DAMAGE_TYPE, id("celestial_dao"));

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, path);
    }

    static double chance(int a, int b) {
        int h = a * 374761393 + b * 668265263;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xFFFF) / 65536.0;
    }

    // ---- what a spell is, as both sides reckon it ----

    /** A spell begun. {@code size} is its own measure: the width of the wind, the reach of the rain or the dome. */
    public record Cast(int source, int spell, Vec3 at, Vec3 way, float size, int seed) implements CustomPacketPayload {
        public static final Type<Cast> TYPE = new Type<>(id("celestial_cast"));
        public static final StreamCodec<FriendlyByteBuf, Cast> CODEC = StreamCodec.of((buf, c) -> {
            buf.writeVarInt(c.source);
            buf.writeByte(c.spell);
            buf.writeVec3(c.at);
            buf.writeVec3(c.way);
            buf.writeFloat(c.size);
            buf.writeInt(c.seed);
        }, buf -> new Cast(buf.readVarInt(), buf.readByte(), buf.readVec3(), buf.readVec3(), buf.readFloat(), buf.readInt()));

        Spell kind() {
            return Spell.values()[Mth.clamp(spell, 0, Spell.values().length - 1)];
        }

        Vec3 side() {
            return new Vec3(-way.z, 0, way.x);
        }

        @Override
        public Type<Cast> type() {
            return TYPE;
        }
    }

    /** One blow: {@code delay} ticks of warning, then {@code travel} ticks on its way. */
    public record Strike(int source, int kind, Vec3 from, Vec3 to, float size, int delay, int travel, int seed) implements CustomPacketPayload {
        public static final Type<Strike> TYPE = new Type<>(id("celestial_strike"));
        public static final StreamCodec<FriendlyByteBuf, Strike> CODEC = StreamCodec.of((buf, s) -> {
            buf.writeVarInt(s.source);
            buf.writeByte(s.kind);
            buf.writeVec3(s.from);
            buf.writeVec3(s.to);
            buf.writeFloat(s.size);
            buf.writeVarInt(s.delay);
            buf.writeVarInt(s.travel);
            buf.writeInt(s.seed);
        }, buf -> new Strike(buf.readVarInt(), buf.readByte(), buf.readVec3(), buf.readVec3(), buf.readFloat(), buf.readVarInt(), buf.readVarInt(), buf.readInt()));

        Kind what() {
            return Kind.values()[Mth.clamp(kind, 0, Kind.values().length - 1)];
        }

        int over() {
            return delay + travel;
        }

        /** Where it is this long after it was sent. */
        Vec3 where(double age) {
            double t = travel == 0 ? age < delay ? 0 : 1 : Mth.clamp((age - delay) / travel, 0, 1);
            Vec3 at = from.lerp(to, what() == Kind.METEOR ? t * t * 0.4 + t * 0.6 : t);
            // thrown, not pushed: it rises a little before it falls
            return what() == Kind.METEOR ? at.add(0, from.distanceTo(to) * 0.35 * t * (1 - t), 0) : at;
        }

        @Override
        public Type<Strike> type() {
            return TYPE;
        }
    }

    /** Everything this one had in the air is gone. */
    public record Quiet(int source) implements CustomPacketPayload {
        public static final Type<Quiet> TYPE = new Type<>(id("celestial_quiet"));
        public static final StreamCodec<ByteBuf, Quiet> CODEC = ByteBufCodecs.VAR_INT.map(Quiet::new, Quiet::source);

        @Override
        public Type<Quiet> type() {
            return TYPE;
        }
    }

    static final int WALLS = 3, WALL_EVERY = 40, WALL_RUN = 80;

    /** How far along the wind's way this wall stands, or NaN while it is not there. */
    static double wall(Cast c, int i, double age) {
        double t = (age - c.kind().wind - i * WALL_EVERY) / WALL_RUN;
        return t < 0 || t > 1 ? Double.NaN : c.size * 0.94 * (t * 2 - 1);
    }

    static final int CELL = 6, VOLLEY = 26, VOLLEYS = 6;

    /** Whether the needles of this volley pass by the column this place is in. */
    static boolean dry(double x, double z, int volley) {
        return Math.floorMod(Math.floorDiv((int) Math.floor(x), CELL) + 2 * Math.floorDiv((int) Math.floor(z), CELL) + volley, 3) == 0;
    }

    /** The volley being shown at this moment: it falls at the end of its {@link #VOLLEY} ticks. */
    static int volley(Cast c, double age) {
        return (int) Math.floor((age - c.kind().wind) / VOLLEY) + 1;
    }

    /** The silver wave's distance from where the sword went in. */
    static double ripple(Cast c, double age) {
        return (age - c.kind().wind) * 1.3;
    }

    static final double MOON_HIGH = 130;

    static Vec3 moon(Cast c) {
        return c.at.add(0, MOON_HIGH, 0);
    }

    static final int THROW_EVERY = 24;

    /** How many stones a casting tears loose, and when each is thrown. */
    static int stones(Cast c) {
        return (int) c.size;
    }

    static int thrown(Cast c, int i) {
        return c.kind().wind + 10 + i * THROW_EVERY;
    }

    /** A stone's place in the ring about him. */
    static Vec3 orbit(Cast c, int i, double age) {
        double a = i * Math.PI * 2 / stones(c) + age * 0.035;
        return new Vec3(Math.cos(a) * 24, 7 + 4 * Math.sin(a * 2 + i), Math.sin(a) * 24);
    }

    static final double RIVER = 45, BANK = 7, DEPTH = 13;

    /** How far along the river a place lies, or NaN when it is out of the water. */
    static double afloat(Cast c, Vec3 at) {
        Vec3 to = at.subtract(c.at);
        double along = to.dot(c.way), across = to.dot(c.side());
        return Math.abs(across) > BANK || Math.abs(along) > RIVER || Math.abs(to.y) > DEPTH ? Double.NaN : along;
    }

    /** What the spell adds to the motion of someone at this place, each tick. Clients apply it to their own player. */
    static Vec3 drift(Cast c, double age, Vec3 at) {
        Spell spell = c.kind();
        if (age < spell.wind || age > spell.life) return Vec3.ZERO;
        if (spell == Spell.MOON) {
            Vec3 to = moon(c).subtract(at);
            double flat = Math.hypot(to.x, to.z);
            if (flat > c.size * 2 || to.y < 0) return Vec3.ZERO;
            // it never quite lets anyone reach it
            double pull = 0.055 * Mth.clamp((to.length() - c.size - 12) / 30, 0, 1);
            return to.normalize().scale(pull);
        }
        if (spell == Spell.NETHER) {
            double along = afloat(c, at);
            if (Double.isNaN(along)) return Vec3.ZERO;
            return c.way.scale(0.085).add(0, (c.at.y + 1.5 - at.y) * 0.012, 0);
        }
        return Vec3.ZERO;
    }

    // ---- who falls ----

    private static final Map<UUID, Long> SPARED = new HashMap<>();

    private static boolean game(Player player) {
        return player.isAlive() && !player.isCreative() && !player.isSpectator();
    }

    /** Below this no body can hold together before him. */
    static boolean withstands(Player player) {
        return Cultivation.of(player).realm().ordinal() >= RealmTier.VOID_TRIBULANT.ordinal();
    }

    /**
     * A direct hit. A step into the void passes through it, and a formation breaks in its caster's place; nothing else
     * answers. Below Void Tribulant it is death. True if it landed.
     */
    static boolean smite(LivingEntity by, Player player, float power) {
        if (!game(player) || !(player.level() instanceof ServerLevel level)) return false;
        long now = level.getGameTime();
        if (now < SPARED.getOrDefault(player.getUUID(), 0L) || VoidStep.dashing(player)) return false;
        if (Formations.shelter(level, player.position())) {
            SPARED.put(player.getUUID(), now + 20);
            player.displayClientMessage(Component.translatable("qing.immortalpath.sheltered").withStyle(ChatFormatting.AQUA), true);
            return false;
        }
        SPARED.put(player.getUUID(), now + 12);
        if (!withstands(player)) {
            perish(by, player);
            return true;
        }
        player.invulnerableTime = 0;
        float damage = (float) by.getAttributeValue(Attributes.ATTACK_DAMAGE) * power;
        boolean[] landed = new boolean[1];
        Guard.unblockable(() -> landed[0] = player.hurt(level.damageSources().mobAttack(by), damage));
        return landed[0];
    }

    /** Past armour, guard, wards, paper men and totems. */
    static void perish(LivingEntity by, Player player) {
        player.displayClientMessage(Component.translatable("qing.immortalpath.unworthy").withStyle(ChatFormatting.DARK_RED), false);
        DamageSource source = player.level().damageSources().source(DAO, by);
        player.invulnerableTime = 0;
        player.hurt(source, Float.MAX_VALUE);
        if (player.isAlive()) {
            // something still stood in the way
            player.setHealth(0);
            player.die(source);
        }
    }

    // ---- the golden seals ----

    private record Bond(Vec3 at, long until) {}

    private static final Map<UUID, Bond> HELD = new HashMap<>();

    static void hold(Player player, Vec3 at, int ticks) {
        HELD.put(player.getUUID(), new Bond(at, player.level().getGameTime() + ticks));
    }

    static void free(Player player) {
        HELD.remove(player.getUUID());
    }

    /** Sealed in: no walking, no flight and no Void-Step. */
    static boolean held(Player player) {
        Bond bond = HELD.get(player.getUUID());
        return bond != null && player.level().getGameTime() < bond.until;
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (player.level().isClientSide) return;
        Bond bond = HELD.get(player.getUUID());
        if (bond == null) return;
        if (!held(player) || !player.isAlive()) {
            free(player);
            return;
        }
        player.fallDistance = 0;
        if (player.position().distanceToSqr(bond.at) > 0.16) {
            player.setDeltaMovement(Vec3.ZERO);
            player.teleportTo(bond.at.x, bond.at.y, bond.at.z);
        }
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof Player player && !player.level().isClientSide) free(player);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        free(event.getEntity());
        SPARED.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        HELD.clear();
        SPARED.clear();
        ARTS.clear();
    }

    // ---- telling the players ----

    static void send(ServerLevel level, Vec3 at, CustomPacketPayload payload) {
        for (ServerPlayer player : level.players()) {
            if (player.connection != null && player.position().distanceToSqr(at) < SEEN * SEEN && player.connection.hasChannel(payload.type())) {
                PacketDistributor.sendToPlayer(player, payload);
            }
        }
    }

    // ---- a spell at work ----

    /** One casting, from its first sign until the last thing it threw has landed. */
    static final class Working {
        /** A blow under way. {@code sent} is the age of the casting when it was thrown. */
        private record Flying(int sent, Strike strike) {}

        final ServerLevel level;
        final LivingEntity owner;
        final Cast cast;
        final Spell spell;
        /** A player's own art: it never touches players or blocks. */
        final boolean art;
        /** Break blocks outside the Chaos Rim too. For tests. */
        final boolean anywhere;
        private final List<Flying> flying = new ArrayList<>();
        /** Where the stones were torn from. */
        final List<Vec3> quarries = new ArrayList<>();
        int age;

        Working(ServerLevel level, LivingEntity owner, Cast cast, boolean art, boolean anywhere) {
            this.level = level;
            this.owner = owner;
            this.cast = cast;
            this.spell = cast.kind();
            this.art = art;
            this.anywhere = anywhere;
            CelestialSpells.send(level, cast.at, cast);
        }

        private MirrorSanctuaryReset land() {
            return MirrorSanctuaryReset.of(level);
        }

        private List<LivingEntity> foes() {
            List<LivingEntity> foes = new ArrayList<>();
            if (art) {
                foes.addAll(level.getEntitiesOfClass(LivingEntity.class, owner.getBoundingBox().inflate(28), e -> e != owner && e.isAlive()
                        && !(e instanceof Player) && (e instanceof Enemy || e instanceof Mob mob && mob.getTarget() == owner)));
                foes.sort(java.util.Comparator.comparingDouble(owner::distanceToSqr));
                return foes;
            }
            for (ServerPlayer player : level.players()) {
                if (game(player) && player.position().distanceToSqr(cast.at) < SEEN * SEEN) foes.add(player);
            }
            if (owner instanceof Mob mob && mob.getTarget() != null && mob.getTarget().isAlive() && !(mob.getTarget() instanceof Player)) foes.add(mob.getTarget());
            return foes;
        }

        private boolean hit(LivingEntity foe, float power) {
            if (foe instanceof Player player) return !art && smite(owner, player, power);
            if (art && owner instanceof Player player) {
                foe.invulnerableTime = 0;
                return foe.hurt(level.damageSources().indirectMagic(player, player), power * (8 + 3 * Math.min(8, Cultivation.of(player).rank())));
            }
            return foe.hurt(level.damageSources().mobAttack(owner), (float) owner.getAttributeValue(Attributes.ATTACK_DAMAGE) * power);
        }

        private static Vec3 middle(LivingEntity e) {
            return e.position().add(0, e.getBbHeight() / 2, 0);
        }

        private void send(Kind kind, Vec3 from, Vec3 to, double size, int delay, int travel) {
            Strike strike = new Strike(cast.source, kind.ordinal(), from, to, (float) size, delay, travel, cast.seed + flying.size() * 31 + age * 7);
            flying.add(new Flying(age, strike));
            CelestialSpells.send(level, cast.at, strike);
        }

        private void sound(ImmortalSounds sound) {
            if (!art) sound.play(owner, cast.at);
        }

        private double roll(int i) {
            return chance(cast.seed + age * 977, i);
        }

        /** Goes on by a tick. False once it is over. */
        boolean tick() {
            age++;
            switch (spell) {
                case SLASH -> slash();
                case PURSUIT -> pursuit();
                case WIND -> wind();
                case RAIN -> rain();
                case ARSENAL -> arsenal();
                case COLLAPSE -> collapse();
                case MOON -> moonlight();
                case CONFINEMENT -> confine();
                case MONOLITHS -> monoliths();
                case CLEAR_SKIES -> clear();
                case NETHER -> river();
                case ICE_SEAL -> freeze();
                case EXTINCTION -> extinguish();
            }
            for (Iterator<Flying> it = new ArrayList<>(flying).iterator(); it.hasNext(); ) {
                Flying one = it.next();
                if (fly(one)) flying.remove(one);
            }
            return age < spell.life || !flying.isEmpty();
        }

        // ---- the blows ----

        /** Carries one blow on by a tick; true when it is spent. */
        private boolean fly(Flying f) {
            Strike s = f.strike;
            int t = age - f.sent;
            if (t < s.delay) return false;
            switch (s.what()) {
                case CRESCENT -> {
                    Vec3 before = s.where(t - 1), now = s.where(t);
                    for (LivingEntity foe : foes()) if (near(middle(foe), before, now) < s.size * 0.55) hit(foe, 1.6f);
                }
                case LANCE -> {
                    if (t == s.delay) {
                        for (LivingEntity foe : foes()) {
                            if (near(middle(foe), s.from, s.to) < s.size + foe.getBbWidth() / 2) hit(foe, art ? 0.8f : 1.5f);
                        }
                        if (!art && spell == Spell.ARSENAL) land().trench(level, s.from.lerp(s.to, 0.45), s.to, 1.9, anywhere);
                    }
                }
                case METEOR -> {
                    if (t == s.over()) {
                        for (LivingEntity foe : foes()) if (middle(foe).distanceTo(s.to) < s.size) hit(foe, 2.2f);
                        land().crater(s.to, Math.min(5.5, s.size * 0.8), anywhere);
                    }
                }
                case SPIRE -> {
                    if (t == s.over()) {
                        for (LivingEntity foe : foes()) {
                            Vec3 to = foe.position().subtract(s.to);
                            if (Math.hypot(to.x, to.z) < s.size && to.y > -4 && to.y < 14) hit(foe, 1.8f);
                        }
                        land().raise(level, s.to, 10 + (int) (chance(s.seed, 5) * 7), s.seed, anywhere);
                    }
                }
                case CUBE -> {
                    if (t == s.over()) shut(s);
                }
                case RIP -> {
                    if (t == s.over()) land().crater(s.from, Math.min(8, s.size), anywhere);
                }
            }
            return t >= s.over();
        }

        /** The shortest way from a place to a line. */
        private static double near(Vec3 at, Vec3 from, Vec3 to) {
            Vec3 way = to.subtract(from);
            double t = way.lengthSqr() < 1e-6 ? 0 : Mth.clamp(at.subtract(from).dot(way) / way.lengthSqr(), 0, 1);
            return at.distanceTo(from.add(way.scale(t)));
        }

        /** A little past where they are, the way they are going. */
        private Vec3 past(Vec3 from, LivingEntity foe, double beyond) {
            Vec3 to = middle(foe);
            Vec3 way = to.subtract(from);
            return to.add(way.lengthSqr() < 0.01 ? cast.way.scale(beyond) : way.normalize().scale(beyond));
        }

        @Nullable
        private LivingEntity quarry(List<LivingEntity> foes, int i) {
            if (foes.isEmpty()) return null;
            if (!art && i % 2 == 0 && owner instanceof Mob mob && mob.getTarget() != null && foes.contains(mob.getTarget())) return mob.getTarget();
            return foes.get(i % foes.size());
        }

        private void slash() {
            if (age != 1 && age != 16 && age != 31) return;
            LivingEntity foe = quarry(foes(), 0);
            if (foe == null) return;
            Vec3 from = owner.position().add(0, 1.4, 0);
            send(Kind.CRESCENT, from, past(from, foe, 30), 8, 19, 16);
        }

        private void pursuit() {
            if (age != 1) return;
            LivingEntity foe = quarry(foes(), 0);
            if (foe == null) return;
            Vec3 from = owner.position().add(0, 1, 0);
            Vec3 to = past(from, foe, 20);
            if (owner instanceof NirvanaBossEntity boss) to = boss.within(to);
            send(Kind.LANCE, from, to, 2.6, spell.wind, 0);
        }

        // ---- the first seals ----

        private void wind() {
            if (age == 2) sound(ImmortalSounds.QING_WIND);
            Vec3 side = cast.side();
            for (int i = 0; i < WALLS; i++) {
                double along = wall(cast, i, age);
                if (Double.isNaN(along)) continue;
                double deep = Math.max(2.4, cast.size * 0.05);
                for (LivingEntity foe : foes()) {
                    Vec3 to = foe.position().subtract(cast.at);
                    if (Math.abs(to.dot(cast.way) - along) > deep || Math.abs(to.dot(side)) > cast.size * 0.55 || Math.abs(to.y) > Math.max(12, cast.size * 0.55)) continue;
                    if (foe instanceof Player player) {
                        // rooted to the ground, or not there at all
                        if (player.isShiftKeyDown() && player.onGround() || VoidStep.dashing(player) || held(player)) continue;
                        if (Formations.shelter(level, player.position())) continue;
                    }
                    double power = art ? 1.1 : 2.4;
                    foe.setDeltaMovement(cast.way.scale(power).add(0, power * 0.38, 0));
                    foe.hurtMarked = true;
                    if (art && age % 8 == 0) hit(foe, 0.7f);
                }
                if (art) continue;
                // snow, lanterns and leaves go with it
                for (int k = 0; k < 6; k++) {
                    Vec3 spot = cast.at.add(cast.way.scale(along)).add(side.scale((roll(k + i * 9) - 0.5) * cast.size));
                    BlockPos ground = MirrorSanctuaryReset.ground(level, spot, 8);
                    if (ground == null) continue;
                    for (int up = -1; up <= 5; up++) {
                        BlockPos pos = ground.above(up);
                        var state = level.getBlockState(pos);
                        if (!state.isAir() && !state.isCollisionShapeFullBlock(level, pos)) land().change(pos, null, anywhere);
                    }
                }
            }
        }

        private void rain() {
            if (age == 2) sound(ImmortalSounds.QING_RAIN);
            int since = age - spell.wind;
            if (since < 0 || since % VOLLEY != 0 || since / VOLLEY >= VOLLEYS) return;
            int volley = since / VOLLEY;
            for (LivingEntity foe : foes()) {
                Vec3 at = foe.position();
                if (Math.hypot(at.x - cast.at.x, at.z - cast.at.z) > cast.size || dry(at.x, at.z, volley)) continue;
                BlockPos roof = roof(foe);
                // whatever stands between takes it instead, once
                if (roof != null) land().crater(Vec3.atCenterOf(roof), 2.2, anywhere);
                else hit(foe, 1.2f);
            }
            for (int i = 0; i < 16; i++) {
                double a = roll(i) * Math.PI * 2, r = Math.sqrt(roll(i + 40)) * cast.size;
                Vec3 spot = cast.at.add(Math.cos(a) * r, 0, Math.sin(a) * r);
                if (dry(spot.x, spot.z, volley)) continue;
                BlockPos ground = MirrorSanctuaryReset.ground(level, spot, 24);
                if (ground != null) land().crater(Vec3.atCenterOf(ground), 1.9, anywhere);
            }
        }

        @Nullable
        private BlockPos roof(LivingEntity foe) {
            BlockPos head = BlockPos.containing(foe.getEyePosition());
            for (int up = 1; up <= 24; up++) {
                BlockPos pos = head.above(up);
                if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) return pos;
            }
            return null;
        }

        private void arsenal() {
            if (age == 2) sound(ImmortalSounds.QING_ARSENAL);
            if (age % 10 == 0) {
                for (LivingEntity foe : foes()) {
                    if (foe.position().distanceTo(cast.at) < cast.size * 1.35) {
                        foe.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 2, false, false));
                    }
                }
            }
            int since = age - spell.wind;
            if (since < 0 || since % 18 != 0 || since / 18 >= (art ? 3 : 6)) return;
            List<LivingEntity> foes = foes();
            LivingEntity foe = quarry(foes, since / 18);
            if (foe == null) return;
            Vec3 heart = vortex(cast);
            for (int i = 0; i < 5; i++) {
                double a = i * Math.PI * 2 / 5 + age * 0.13, r = cast.size * 0.55;
                Vec3 from = heart.add(cast.side().scale(Math.cos(a) * r)).add(0, Math.sin(a) * r, 0);
                LivingEntity mark = art ? foes.get(i % foes.size()) : foe;
                Vec3 to = middle(mark).add(art ? Vec3.ZERO : cast.side().scale((i - 2) * 5)).add(art ? Vec3.ZERO : cast.way.scale((roll(i) - 0.5) * 8));
                Vec3 on = to.subtract(from).normalize();
                send(Kind.LANCE, from, to.add(on.scale(art ? 1 : 16)), art ? 0.9 : 1.5, 18, 0);
            }
        }

        // ---- the sky breaks ----

        private void collapse() {
            if (age == 1) {
                BlockPos ground = MirrorSanctuaryReset.ground(level, cast.at, 10);
                Vec3 base = ground == null ? cast.at : Vec3.atBottomCenterOf(ground.above());
                for (int i = 0; i < 10; i++) {
                    double a = i * 2.4 + cast.seed, r = 9 + i * 3.6;
                    Vec3 at = base.add(Math.cos(a) * r, 0, Math.sin(a) * r);
                    BlockPos under = MirrorSanctuaryReset.ground(level, at, 10);
                    if (under != null) at = Vec3.atBottomCenterOf(under.above());
                    send(Kind.SPIRE, at, at, 3.2, spell.wind + 6 + i * 5, 0);
                }
            }
            if (age == spell.wind) {
                ImmortalSounds.SURTR_SLAM.play(owner, cast.at);
                land().crater(cast.at, 4.5, anywhere);
                for (int i = 0; i < 4; i++) {
                    double a = i * Math.PI / 2 + chance(cast.seed, 9);
                    land().trench(level, cast.at.subtract(0, 1.2, 0), cast.at.add(Math.cos(a) * 36, -1.6, Math.sin(a) * 36), 1.8, anywhere);
                }
            }
            double wave = ripple(cast, age);
            if (wave < 0 || wave > 95) return;
            for (LivingEntity foe : foes()) {
                Vec3 to = foe.position().subtract(cast.at);
                // it runs along the ground: whoever has left the ground is above it
                if (foe.onGround() && Math.abs(Math.hypot(to.x, to.z) - wave) < 1.5 && Math.abs(to.y) < 9) hit(foe, 1.5f);
            }
        }

        private void moonlight() {
            if (age == 2) sound(ImmortalSounds.QING_MOON);
            if (age < spell.wind) return;
            List<LivingEntity> foes = foes();
            for (LivingEntity foe : foes) {
                if (Math.hypot(foe.getX() - cast.at.x, foe.getZ() - cast.at.z) > cast.size * 2) continue;
                if (foe instanceof Player player) {
                    if (age % 10 != 0) continue;
                    Cultivation c = Cultivation.of(player);
                    c.energy = Math.max(0, c.energy - Math.max(1, c.maxEnergy() / 40));
                    Network.sync(player);
                } else {
                    foe.setDeltaMovement(foe.getDeltaMovement().add(drift(cast, age, foe.position())));
                }
            }
            int since = age - spell.wind - 10;
            if (since < 0 || since % 26 != 0 || age > spell.life - 24) return;
            for (int i = 0; i < Math.min(3, foes.size()); i++) {
                LivingEntity foe = quarry(foes, since / 26 + i);
                Vec3 from = moon(cast).add((roll(i) - 0.5) * cast.size, -cast.size * 0.8, (roll(i + 5) - 0.5) * cast.size);
                send(Kind.CRESCENT, from, past(from, foe, 25), 10, 16, 14);
            }
        }

        private void confine() {
            if (age != 1) return;
            sound(ImmortalSounds.THUNDER_GUARD);
            int count = 0;
            for (LivingEntity foe : foes()) {
                if (count++ >= 12) return;
                send(Kind.CUBE, foe.position(), foe.position(), 2.4, spell.wind, 0);
            }
        }

        /** The seal closes; whoever stood still is inside. */
        private void shut(Strike s) {
            boolean caught = false;
            for (LivingEntity foe : foes()) {
                Vec3 to = foe.position().subtract(s.to);
                if (Math.abs(to.x) > s.size || Math.abs(to.z) > s.size || to.y < -s.size || to.y > s.size) continue;
                if (foe instanceof Player player) {
                    if (VoidStep.dashing(player) || Formations.shelter(level, player.position())) continue;
                    hold(player, player.position(), 48);
                }
                caught = true;
            }
            if (!caught) return;
            for (int i = 0; i < 3; i++) {
                double a = roll(i) * Math.PI * 2;
                send(Kind.METEOR, s.to.add(Math.cos(a) * 50, 105, Math.sin(a) * 50), s.to.add(0, 1, 0), 4.5, 6 + i * 13, 16);
            }
        }

        private void monoliths() {
            if (age == 1) {
                quarry();
                for (int i = 0; i < quarries.size(); i++) send(Kind.RIP, quarries.get(i), quarries.get(i), 6.5 + 2.5 * chance(cast.seed, i), 24, 0);
                ImmortalSounds.SURTR_RIP.play(owner);
            }
            for (int i = 0; i < stones(cast); i++) {
                if (age != thrown(cast, i)) continue;
                LivingEntity foe = quarry(foes(), i);
                if (foe == null) return;
                Vec3 from = owner.position().add(orbit(cast, i, age));
                Vec3 lead = foe.getDeltaMovement().multiply(10, 4, 10);
                if (lead.length() > 9) lead = lead.normalize().scale(9);
                send(Kind.METEOR, from, middle(foe).add(lead), 6.5 + 2.5 * chance(cast.seed, i), 8, 26);
            }
        }

        /** Finds floating stone to tear loose: the broken islands nearest him. */
        private void quarry() {
            List<BrightColdDimension.Island> near = new ArrayList<>();
            if (level.dimension() == BrightColdDimension.LEVEL) {
                near.addAll(BrightColdDimension.islands((int) cast.at.x, (int) cast.at.z, 170));
                near.removeIf(i -> i.kind() == BrightColdDimension.Kind.MIRROR || i.radius() < 6);
                near.sort(java.util.Comparator.comparingDouble(i -> Math.hypot(i.x() - cast.at.x, i.z() - cast.at.z)));
            }
            for (int i = 0; i < stones(cast); i++) {
                double a = i * 2.1 + chance(cast.seed, i + 20) * 2;
                if (near.isEmpty()) {
                    quarries.add(cast.at.add(Math.cos(a) * 30, -6, Math.sin(a) * 30));
                    continue;
                }
                var island = near.get(i % Math.min(near.size(), 5));
                boolean shard = island.kind() == BrightColdDimension.Kind.SHARD;
                double r = shard ? 0 : island.radius() * 0.6;
                int x = (int) (island.x() + Math.cos(a) * r), z = (int) (island.z() + Math.sin(a) * r);
                quarries.add(new Vec3(x + 0.5, (shard ? island.y() + island.radius() * 3 : island.top(x, z) - 2) + 0.5, z + 0.5));
            }
        }

        // ---- all nine seals gone ----

        private void clear() {
            if (age == spell.wind) sound(ImmortalSounds.QING_CLEAR);
            if (age != spell.wind) return;
            Formations.unveil(level, cast.at, 200);
            for (LivingEntity foe : foes()) {
                if (foe.position().distanceTo(cast.at) > 200) continue;
                foe.removeEffect(MobEffects.INVISIBILITY);
                foe.removeEffect(MortalWares.CONCEALED);
                foe.addEffect(new MobEffectInstance(MobEffects.GLOWING, 200, 0, false, false));
            }
        }

        private void river() {
            if (age < spell.wind) return;
            for (LivingEntity foe : foes()) {
                double along = afloat(cast, foe.position());
                if (Double.isNaN(along)) continue;
                if (age % 10 == 0) foe.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 1, false, false));
                if (!(foe instanceof Player)) foe.setDeltaMovement(foe.getDeltaMovement().add(drift(cast, age, foe.position())));
                // the swords stand crossed where it ends
                if (along > RIVER - 8 && age > spell.wind + 12) hit(foe, 1.8f);
            }
        }

        private void freeze() {
            if (age == spell.wind + 2) sound(ImmortalSounds.QING_ICE);
            if (age != spell.wind) return;
            int count = 0;
            for (LivingEntity foe : foes()) {
                if (foe.position().distanceTo(cast.at) > cast.size) continue;
                foe.setTicksFrozen(Math.max(foe.getTicksFrozen(), 260));
                foe.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, art ? 120 : 60, art ? 5 : 1, false, false));
                if (art) {
                    hit(foe, 1.6f);
                    continue;
                }
                if (foe instanceof Player player && (VoidStep.dashing(player) || Formations.shelter(level, player.position()))) continue;
                // the frost comes straight out from him: anything solid between keeps it off
                HitResult wall = level.clip(new ClipContext(cast.at.add(0, 1.5, 0), foe.getEyePosition(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, foe));
                if (wall.getType() != HitResult.Type.MISS || count++ >= 8) continue;
                BlockPos feet = foe.blockPosition();
                foe.teleportTo(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5);
                foe.setDeltaMovement(Vec3.ZERO);
                foe.hurtMarked = true;
                land().freeze(feet, anywhere);
                send(Kind.SPIRE, Vec3.atBottomCenterOf(feet), Vec3.atBottomCenterOf(feet), 2.8, 60, 0);
            }
            if (art) return;
            for (int i = 0; i < 7; i++) {
                double a = i * 0.9 + roll(i), r = 12 + i * 8;
                Vec3 at = cast.at.add(Math.cos(a) * r, 0, Math.sin(a) * r);
                BlockPos ground = MirrorSanctuaryReset.ground(level, at, 20);
                if (ground != null) send(Kind.SPIRE, Vec3.atBottomCenterOf(ground.above()), Vec3.atBottomCenterOf(ground.above()), 3.2, 14 + i * 4, 0);
            }
        }

        private void extinguish() {
            if (age == 2) sound(ImmortalSounds.QING_EXTINCTION);
            if (age == spell.wind) land().column(level, cast.at, cast.size, anywhere);
            if (age < spell.wind || age > spell.wind + 30) return;
            for (LivingEntity foe : foes()) {
                if (Math.hypot(foe.getX() - cast.at.x, foe.getZ() - cast.at.z) < cast.size) hit(foe, 3.5f);
            }
        }
    }

    /** Where the vortex of weapons hangs. */
    static Vec3 vortex(Cast c) {
        return c.at.add(0, c.size * 0.95, 0).subtract(c.way.scale(c.size * 0.35));
    }

    // ---- what a player can learn of them ----

    private static final List<Working> ARTS = new ArrayList<>();

    /** The Wind, the Arsenal or the Seal as a mortal hand can shape them. */
    static void art(Player player, Skills.Skill skill) {
        if (!(player.level() instanceof ServerLevel level)) return;
        Vec3 way = player.getLookAngle().multiply(1, 0, 1);
        way = way.lengthSqr() < 1e-4 ? Vec3.directionFromRotation(0, player.getYRot()) : way.normalize();
        Spell spell = switch (skill) {
            case CALL_WIND -> Spell.WIND;
            case MAGIC_ARSENAL -> Spell.ARSENAL;
            default -> Spell.ICE_SEAL;
        };
        float size = spell == Spell.WIND ? 16 : spell == Spell.ARSENAL ? 8 : 11;
        Vec3 at = spell == Spell.WIND ? player.position().add(way.scale(size * 0.94)) : player.position();
        Cast cast = new Cast(player.getId(), spell.ordinal(), at, way, size, player.getRandom().nextInt(1 << 20));
        if (ARTS.size() >= 24) ARTS.remove(0);
        ARTS.add(new Working(level, player, cast, true, false));
        (spell == Spell.WIND ? ImmortalSounds.QING_WIND : spell == Spell.ARSENAL ? ImmortalSounds.QING_ARSENAL : ImmortalSounds.QING_ICE).play(player);
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (ARTS.isEmpty() || !(event.getLevel() instanceof ServerLevel level)) return;
        for (Working one : new ArrayList<>(ARTS)) {
            if (one.level != level) continue;
            if (!one.owner.isAlive() || one.owner.isRemoved() || one.owner.level() != level || !one.tick()) ARTS.remove(one);
        }
    }

    static void payloads(PayloadRegistrar registrar) {
        registrar.playToClient(Cast.TYPE, Cast.CODEC, (payload, context) -> NirvanaBossClient.accept(payload));
        registrar.playToClient(Strike.TYPE, Strike.CODEC, (payload, context) -> NirvanaBossClient.accept(payload));
        registrar.playToClient(Quiet.TYPE, Quiet.CODEC, (payload, context) -> NirvanaBossClient.quiet(payload.source()));
    }
}
