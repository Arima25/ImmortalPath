package com.immortalpath;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * The nine layers of Qi Condensation. The first two pass while the spirit root sleeps and it wakes into the third; from
 * there each layer asks for qi, drawn in by breath, and for fighting. How the breaths were timed decides how clean the
 * qi is, and that decides the foundation built on it (see {@link FoundationTrial}).
 *
 * <p>Breath follows the world's own clock, so client and server see the same ring without a message for each one.
 */
public final class QiCondensation {
    /** One breath, and the moment in it when the ring closes. */
    static final int PERIOD = 80, PEAK = 44;
    /** Ticks either side of the peak. Past {@link #FAIR} on the far side the breath is simply let go. */
    static final int PURE = 4, FAIR = 10;
    /** How far a client's word on when it pressed may be from the server's clock. */
    private static final int LAG = 10;
    static final int LAST = 9, WAKES = 3, ART_LAYER = 6;
    /** What layers three to eight ask before the next opens. */
    private static final int[] QI = {90, 120, 150, 190, 240, 300}, FIGHTS = {10, 15, 20, 25, 30, 40};
    /** Above this much impurity qi gathers at half pace. */
    static final int CLOUDED = 60;
    private static final int STONE_BREATHS = 5;

    /** Where a cultivator stands within the realm. A new life starts it afresh. */
    public static final class State {
        /** 0 until the root has woken; see {@link #layer}. */
        public int layer;
        public int qi, fought, impurity;
        /** The foundation in the end: 0 none, 1 cracked, 2 solid, 3 flawless. */
        public int quality;

        static final Codec<State> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("layer", 0).forGetter(s -> s.layer),
                Codec.INT.optionalFieldOf("qi", 0).forGetter(s -> s.qi),
                Codec.INT.optionalFieldOf("fought", 0).forGetter(s -> s.fought),
                Codec.INT.optionalFieldOf("impurity", 0).forGetter(s -> s.impurity),
                Codec.INT.optionalFieldOf("quality", 0).forGetter(s -> s.quality)
        ).apply(i, (layer, qi, fought, impurity, quality) -> {
            State s = new State();
            s.layer = Math.max(0, Math.min(LAST, layer));
            s.qi = qi;
            s.fought = fought;
            s.impurity = Math.max(0, Math.min(100, impurity));
            s.quality = Math.max(0, Math.min(3, quality));
            return s;
        }));
    }

    enum Breath {
        PURE(6), FAIR(4), RUSHED(4), SLOW(2);

        final int qi;

        Breath(int qi) {
            this.qi = qi;
        }
    }

    /** Client to server: the breath was taken at this moment of the world's clock. */
    public record Taken(long at) implements CustomPacketPayload {
        public static final Type<Taken> TYPE = Tribulation.type("breath");
        public static final StreamCodec<ByteBuf, Taken> CODEC = ByteBufCodecs.VAR_LONG.map(Taken::new, Taken::at);

        @Override
        public Type<Taken> type() {
            return TYPE;
        }
    }

    /** Not saved: the breath last answered, the last tick a gathering array reached them, and breaths off this stone. */
    private static final class Lung {
        long cycle = -1, array = Long.MIN_VALUE / 2;
        int stone;
    }

    private static final Map<UUID, Lung> LUNGS = new HashMap<>();

    private QiCondensation() {}

    static void payloads(PayloadRegistrar registrar) {
        registrar.playToServer(Taken.TYPE, Taken.CODEC, (payload, context) -> breathe(context.player(), payload.at()));
        FoundationTrial.payloads(registrar);
    }

    static State of(Cultivation c) {
        return c.social.way.condensing;
    }

    /** 0 for a mortal, then one to nine; nine for good once the realm is behind them. */
    static int layer(Cultivation c) {
        if (!c.awakened) return 0;
        if (c.realm() != RealmTier.QI_CONDENSATION) return LAST;
        if (SpiritRoot.asleep(c)) {
            ElementalRite.Element leaning = SpiritRoot.leaning(c);
            return leaning != null && SpiritRoot.percent(c, leaning) >= 50 ? 2 : 1;
        }
        return Math.max(WAKES, of(c).layer);
    }

    /** A root is awake, and there is either qi still to draw or qi still to clean. */
    static boolean breathing(Cultivation c) {
        return c.realm() == RealmTier.QI_CONDENSATION && c.root != 0 && (layer(c) < LAST || of(c).impurity > 0);
    }

    static int needed(int layer) {
        return QI[Math.max(0, Math.min(QI.length - 1, layer - WAKES))];
    }

    static int fights(int layer) {
        return FIGHTS[Math.max(0, Math.min(FIGHTS.length - 1, layer - WAKES))];
    }

    static int percent(Cultivation c) {
        int layer = layer(c);
        return layer >= LAST ? 100 : Math.min(100, of(c).qi * 100 / needed(layer));
    }

    /** Void-Steps held: the ninth layer gives what the realm above it would. */
    static int steps(Cultivation c) {
        return Math.max(c.realm().dashCharges, layer(c) >= LAST ? 4 : 0);
    }

    static int sense(Cultivation c) {
        return layer(c) >= WAKES ? 12 : 0;
    }

    /** How the ring stood at this moment, or null when it is too late in the breath to count for anything. */
    static Breath judge(long at) {
        int off = Math.floorMod(at, PERIOD) - PEAK;
        return off > FAIR ? null : Math.abs(off) <= PURE ? Breath.PURE : off >= -FAIR ? Breath.FAIR : Breath.RUSHED;
    }

    /** A mortal life well walked leaves cleaner flesh. Old saves with a waking root begin here too. */
    static void begin(Cultivation c) {
        State s = of(c);
        if (s.layer != 0 || c.root == 0) return;
        Foundation.Grade base = Foundation.locked(c);
        s.layer = WAKES;
        s.impurity = base == null ? 30 : 40 - base.ordinal() * 10;
    }

    /** Called once a second. A breath nobody timed still brings a little. */
    static void tick(Player player, boolean meditating) {
        Cultivation c = Cultivation.of(player);
        if (c.realm() != RealmTier.QI_CONDENSATION) return;
        begin(c);
        long now = player.level().getGameTime();
        if (!meditating || !breathing(c) || FoundationTrial.undergoing(player)) return;
        if (Math.floorMod(now, PERIOD) > PEAK + FAIR + 2 && fresh(player, now)) draw(player, Breath.SLOW);
    }

    /** True the first time it is asked about each breath. */
    private static boolean fresh(Player player, long at) {
        Lung lung = LUNGS.computeIfAbsent(player.getUUID(), id -> new Lung());
        long cycle = Math.floorDiv(at, PERIOD);
        if (cycle <= lung.cycle) return false;
        lung.cycle = cycle;
        return true;
    }

    /** A breath taken by hand. The player says when; it is believed only within the reach of a slow connection. */
    static boolean breathe(Player player, long at) {
        if (player.level().isClientSide || !player.isAlive() || !player.isShiftKeyDown() || !player.onGround()) return false;
        Cultivation c = Cultivation.of(player);
        boolean trial = FoundationTrial.undergoing(player);
        if (!trial && !breathing(c)) return false;
        Breath breath = judge(at);
        if (breath == null || Math.abs(player.level().getGameTime() - at) > LAG || !fresh(player, at)) return false;
        if (trial) FoundationTrial.breath(player, breath);
        else draw(player, breath);
        return true;
    }

    /** What one breath brings here. */
    static void draw(Player player, Breath breath) {
        Cultivation c = Cultivation.of(player);
        begin(c);
        State s = of(c);
        int layer = layer(c);
        boolean full = layer >= LAST || s.qi >= needed(layer);
        if (!full) {
            float gain = breath.qi * richness(player) * c.trainingRate() * (s.impurity > CLOUDED ? 0.5f : 1);
            s.qi = Math.min(needed(layer), s.qi + Math.max(1, Math.round(gain)));
            if (breath == Breath.RUSHED) foul(c, 2);
        }
        // the last three layers, and a layer already full, turn the breath on itself
        if (breath == Breath.PURE && (full || layer >= 7)) clean(player, 1);
        if (breath == Breath.PURE) SpiritRoot.motes(player, element(c), 14, 1.8);
        if (!advance(player)) tell(player);
    }

    private static void tell(Player player) {
        Cultivation c = Cultivation.of(player);
        State s = of(c);
        int layer = layer(c);
        boolean full = layer < LAST && s.qi >= needed(layer);
        player.displayClientMessage(full
                ? Component.translatable("msg.immortalpath.layer_fight", s.fought, fights(layer))
                : Component.translatable("msg.immortalpath.layer_breath", layer, percent(c), s.impurity), true);
    }

    static ElementalRite.Element element(Cultivation c) {
        return ElementalRite.Element.values()[Math.max(0, c.root - 1)];
    }

    /** How freely qi of one's own element comes here: ground, array, cave abode, and a spirit stone in the off hand. */
    static float richness(Player player) {
        Cultivation c = Cultivation.of(player);
        int pull = SpiritRoot.pull(player)[element(c).ordinal()];
        float rich = pull >= SpiritRoot.RICH ? 1.5f : pull >= SpiritRoot.FAINT ? 1.25f : 1;
        Lung lung = LUNGS.computeIfAbsent(player.getUUID(), id -> new Lung());
        if (player.level().getGameTime() - lung.array <= 60) rich += 0.5f;
        if (Artifact.inside(player)) rich += 0.25f;
        if (BeastStarQualification.here(player) && c.body.nearTotem) rich += 0.25f;
        if (player.getOffhandItem().is(SectReputation.SPIRIT_STONE.get())) {
            rich += 0.5f;
            if (++lung.stone >= STONE_BREATHS) {
                lung.stone = 0;
                player.getOffhandItem().consume(1, player);
            }
        }
        return BeastStarQualification.here(player) && c.body.heavy && element(c) == ElementalRite.Element.EARTH
                ? rich * 1.25f : rich;
    }

    /** A spirit-gathering array has this player inside it. */
    static void array(Player player) {
        LUNGS.computeIfAbsent(player.getUUID(), id -> new Lung()).array = player.level().getGameTime();
    }

    static void foul(Cultivation c, int amount) {
        State s = of(c);
        s.impurity = Math.min(100, s.impurity + amount);
    }

    /** Pills, good tea, clean breath and fights all wash the same qi. */
    static void clean(Player player, int amount) {
        Cultivation c = Cultivation.of(player);
        if (c.realm() != RealmTier.QI_CONDENSATION || c.root == 0) return;
        begin(c);
        State s = of(c);
        s.impurity = Math.max(0, s.impurity - amount);
    }

    /** Insight won in combat. It is counted for the layer in hand and no further. */
    static void fight(Player player, int amount) {
        Cultivation c = Cultivation.of(player);
        int layer = layer(c);
        if (c.realm() != RealmTier.QI_CONDENSATION || c.root == 0 || layer >= LAST) return;
        begin(c);
        State s = of(c);
        if (s.fought >= fights(layer)) return;
        s.fought = Math.min(fights(layer), s.fought + amount);
        if (!advance(player) && s.qi >= needed(layer)) tell(player);
    }

    /** Opens the next layer once this one has its qi and its fights. */
    static boolean advance(Player player) {
        Cultivation c = Cultivation.of(player);
        State s = of(c);
        if (s.layer < WAKES || s.layer >= LAST || s.qi < needed(s.layer) || s.fought < fights(s.layer)) return false;
        s.layer++;
        s.qi = s.fought = 0;
        player.displayClientMessage(Component.translatable("msg.immortalpath.layer", s.layer), false);
        if (s.layer == ART_LAYER) {
            player.displayClientMessage(Component.translatable("msg.immortalpath.layer_art"), false);
            Cultivation.learn(player, Skills.Skill.ROOT_ART);
        }
        if (s.layer == LAST) player.displayClientMessage(Component.translatable("msg.immortalpath.layer_last"), false);
        c.energy = c.maxEnergy();
        SpiritRoot.motes(player, element(c), 60, 2.4);
        player.level().playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.2f,
                0.6f + s.layer * 0.08f);
        Network.sync(player);
        return true;
    }

    /** The element a creature is made of, or null. */
    static ElementalRite.Element nature(LivingEntity beast) {
        EntityType<?> type = beast.getType();
        if (type == Wild.CINDER_BOAR.get() || type == EntityType.BLAZE || type == EntityType.MAGMA_CUBE) return ElementalRite.Element.FIRE;
        if (type == Wild.MIRE_WIDOW.get() || type == EntityType.DROWNED || type == EntityType.GUARDIAN
                || type == EntityType.ELDER_GUARDIAN) return ElementalRite.Element.WATER;
        if (type == Beasts.STONE_TORTOISE.get() || type == Wild.CRAG_APE.get() || type == IsleBeasts.TYRANT.get()
                || type == EntityType.SILVERFISH) return ElementalRite.Element.EARTH;
        if (type == Beasts.GALE_WOLF.get() || type == IsleBeasts.PYTHON.get() || type == EntityType.BOGGED) return ElementalRite.Element.WOOD;
        if (type == Beasts.THUNDER_HAWK.get() || type == IsleBeasts.THUNDERBIRD.get()) return ElementalRite.Element.METAL;
        return null;
    }

    @SubscribeEvent
    public static void onKill(LivingDeathEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player) || !(event.getEntity() instanceof Enemy)) return;
        Cultivation c = Cultivation.of(player);
        if (c.realm() != RealmTier.QI_CONDENSATION || c.root == 0) return;
        LivingEntity dead = event.getEntity();
        clean(player, nature(dead) == element(c) ? 5 : 1);
        fight(player, Math.max(1, Math.min(8, Math.round(dead.getMaxHealth() / 12))));
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        LUNGS.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        LUNGS.clear();
    }
}
