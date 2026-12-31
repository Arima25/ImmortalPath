package com.immortalpath;

import com.immortalpath.QiCondensation.Breath;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Building a foundation: twelve breaths held inside a ring while the qi leaking from it draws beasts. Unlike the
 * tribulation nothing falls from the sky and nobody is meant to die. It asks for a calm hand in the middle of a fight.
 */
public final class FoundationTrial {
    static final double RING = 10;
    static final int BREATHS = 12;
    private static final int MOST = 8;
    /** What the ground must hold of the root's own element. */
    static final int GROUND = SpiritRoot.RICH;

    static final DeferredItem<Pill> PILL = SectContent.ITEMS.register("foundation_pill", Pill::new);

    /** For whoever is near enough to see: end is 0 while it runs, 1 to 3 for the foundation built, 4 for a failure. */
    public record Stage(int owner, double x, double y, double z, int root, int breath, int steady, int end)
            implements CustomPacketPayload {
        public static final Type<Stage> TYPE = Tribulation.type("foundation_trial");
        public static final StreamCodec<ByteBuf, Stage> CODEC = StreamCodec.of((buf, s) -> {
            buf.writeInt(s.owner);
            buf.writeDouble(s.x);
            buf.writeDouble(s.y);
            buf.writeDouble(s.z);
            buf.writeByte(s.root);
            buf.writeByte(s.breath);
            buf.writeByte(s.steady);
            buf.writeByte(s.end);
        }, buf -> new Stage(buf.readInt(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readByte(),
                buf.readByte(), buf.readByte(), buf.readByte()));

        @Override
        public Type<Stage> type() {
            return TYPE;
        }
    }

    private static final class Trial {
        final ResourceKey<Level> dimension;
        final Vec3 centre;
        /** The breath of the world's clock that is this trial's first. */
        final long first;
        int steady, breath, outside;
        long hurt;
        boolean answered = true;
        final List<Mob> beasts = new ArrayList<>();

        Trial(ResourceKey<Level> dimension, Vec3 centre, long first, int steady) {
            this.dimension = dimension;
            this.centre = centre;
            this.first = first;
            this.steady = steady;
        }
    }

    private static final Map<UUID, Trial> TRIALS = new HashMap<>();

    private FoundationTrial() {}

    /** Left by the three great beasts of the sky isle. */
    static final DeferredItem<Item> CORE = SectContent.ITEMS.registerSimpleItem("great_beast_core",
            new Item.Properties().stacksTo(16).fireResistant());

    static void register() {} // loading the class registers its items

    static void payloads(PayloadRegistrar registrar) {
        registrar.playToClient(Stage.TYPE, Stage.CODEC, (payload, context) -> QiCondensationClient.stage(payload));
    }

    static boolean undergoing(Player player) {
        return TRIALS.containsKey(player.getUUID());
    }

    static int steady(Player player) {
        Trial trial = TRIALS.get(player.getUUID());
        return trial == null ? -1 : trial.steady;
    }

    /** What stands in the way of taking the pill here and now, as the end of a message key, or null. */
    static String refusal(Player player) {
        Cultivation c = Cultivation.of(player);
        if (c.realm().ordinal() > RealmTier.QI_CONDENSATION.ordinal()) return "built_already";
        if (QiCondensation.layer(c) < QiCondensation.LAST) return "layer";
        if (undergoing(player) || Tribulation.undergoing(player)) return "busy";
        if (Artifact.inside(player)) return "abode";
        int[] pull = SpiritRoot.pull(player);
        int own = pull[c.root - 1];
        if (own < GROUND) return "ground";
        for (int other : pull) if (other > own) return "ground";
        return null;
    }

    static boolean start(Player player, boolean pure) {
        if (!(player.level() instanceof ServerLevel level)) return false;
        String refusal = refusal(player);
        Cultivation c = Cultivation.of(player);
        if (refusal != null) {
            player.displayClientMessage(refusal.equals("ground")
                    ? Component.translatable("msg.immortalpath.foundation_ground", SpiritRoot.name(QiCondensation.element(c)))
                    : Component.translatable("msg.immortalpath.foundation_" + refusal), false);
            return false;
        }
        int steady = 50 + (100 - QiCondensation.of(c).impurity) / 4 + (pure ? 10 : 0);
        // at least half a breath to put the pill away and settle
        long first = Math.floorDiv(level.getGameTime() + QiCondensation.PERIOD / 2, QiCondensation.PERIOD) + 1;
        Trial trial = new Trial(level.dimension(), player.position(), first, steady);
        TRIALS.put(player.getUUID(), trial);
        player.displayClientMessage(Component.translatable("msg.immortalpath.foundation_begins"), false);
        level.playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.2f, 0.6f);
        show(player, trial, 0);
        return true;
    }

    private static void show(Player player, Trial trial, int end) {
        if (!(player.level() instanceof ServerLevel level)) return;
        Stage stage = new Stage(player.getId(), trial.centre.x, trial.centre.y, trial.centre.z,
                Cultivation.of(player).root, trial.breath, Math.max(0, trial.steady), end);
        for (ServerPlayer watcher : level.players()) {
            if (watcher.connection != null && watcher.distanceToSqr(trial.centre) < 64 * 64
                    && watcher.connection.hasChannel(Stage.TYPE)) PacketDistributor.sendToPlayer(watcher, stage);
        }
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player) tick(player);
    }

    static void tick(Player player) {
        Trial trial = TRIALS.get(player.getUUID());
        if (trial == null || !player.isAlive()) return;
        if (player.level().dimension() != trial.dimension) {
            fail(player);
            return;
        }
        long now = player.level().getGameTime();
        int phase = Math.floorMod(now, QiCondensation.PERIOD);
        int breath = (int) (Math.floorDiv(now, QiCondensation.PERIOD) - trial.first) + 1;
        if (breath >= 1 && breath != trial.breath) {
            // whatever the clock did, a new breath is never entered with the last one unanswered
            if (trial.breath > 0 && !trial.answered) shake(player, trial, -8);
            if (!undergoing(player)) return;
            if (breath > BREATHS) {
                win(player, trial);
                return;
            }
            trial.breath = breath;
            trial.answered = false;
            if (breath % 3 == 1) call(player, trial, breath / 3);
            show(player, trial, 0);
        }
        // a little past the last moment that counts, to let a slow connection's word arrive
        if (trial.breath > 0 && !trial.answered && phase > QiCondensation.PEAK + QiCondensation.FAIR + 10) {
            trial.answered = true;
            shake(player, trial, -8);
            if (!undergoing(player)) return;
        }
        if (player.position().subtract(trial.centre).multiply(1, 0, 1).length() > RING) {
            if (trial.outside++ % 20 == 0) {
                Progression.tell(player, "foundation_outside");
                shake(player, trial, -10);
            }
        } else {
            trial.outside = 0;
        }
    }

    /** A breath taken within the trial. Rushing one is worse than fair and better than none. */
    static void breath(Player player, Breath breath) {
        Trial trial = TRIALS.get(player.getUUID());
        if (trial == null || trial.breath == 0 || trial.answered) return;
        trial.answered = true;
        if (breath == Breath.PURE) SpiritRoot.motes(player, QiCondensation.element(Cultivation.of(player)), 20, 2.2);
        shake(player, trial, breath == Breath.PURE ? 6 : breath == Breath.FAIR ? 2 : -4);
    }

    private static void shake(Player player, Trial trial, int by) {
        trial.steady = Math.min(100, trial.steady + by);
        if (trial.steady <= 0) {
            fail(player);
            return;
        }
        if (trial.outside == 0) player.displayClientMessage(
                Component.translatable("msg.immortalpath.foundation_steady", trial.breath, BREATHS, trial.steady), true);
        show(player, trial, 0);
    }

    // ---- what the leaking qi calls ----

    private static void call(Player player, Trial trial, int wave) {
        ServerLevel level = (ServerLevel) player.level();
        trial.beasts.removeIf(beast -> !beast.isAlive() || beast.isRemoved());
        if (level.getDifficulty() == Difficulty.PEACEFUL) return;
        for (int i = 0; i < 2 && trial.beasts.size() < MOST; i++) {
            BlockPos at = footing(level, trial.centre);
            if (at == null) continue;
            Mob beast = kind(QiCondensation.element(Cultivation.of(player)), wave == 3 && i == 0).create(level);
            if (beast == null) continue;
            beast.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, level.random.nextFloat() * 360, 0);
            beast.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.EVENT, null);
            beast.setTarget(player);
            level.addFreshEntity(beast);
            trial.beasts.add(beast);
        }
        level.playSound(null, player.blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 0.7f, 1.3f);
    }

    private static EntityType<? extends Mob> kind(ElementalRite.Element element, boolean great) {
        if (great) return Wild.CRAG_APE.get();
        return switch (element) {
            case METAL -> Beasts.THUNDER_HAWK.get();
            case WOOD -> Beasts.GALE_WOLF.get();
            case WATER -> Wild.MIRE_WIDOW.get();
            case FIRE -> Wild.CINDER_BOAR.get();
            case EARTH -> Beasts.STONE_TORTOISE.get();
        };
    }

    /** Somewhere to stand near the ring's edge, above or below ground; closer in when the place is cramped. */
    private static BlockPos footing(ServerLevel level, Vec3 centre) {
        for (int i = 0; i < 24; i++) {
            double turn = level.random.nextDouble() * Math.PI * 2, far = i < 14 ? RING - 1 + level.random.nextDouble() * 4 : 3 + level.random.nextDouble() * 5;
            BlockPos at = BlockPos.containing(centre.x + Math.cos(turn) * far, centre.y + 4, centre.z + Math.sin(turn) * far);
            for (int down = 0; down < 10; down++, at = at.below()) {
                if (level.getBlockState(at.below()).isFaceSturdy(level, at.below(), net.minecraft.core.Direction.UP)
                        && level.getBlockState(at).getCollisionShape(level, at).isEmpty() && level.getFluidState(at).isEmpty()
                        && level.getBlockState(at.above()).getCollisionShape(level, at.above()).isEmpty()) return at;
            }
        }
        return null;
    }

    // ---- how it ends ----

    /** From a hundred parts: how clean the qi was, and how steadily it was held. */
    static int quality(int impurity, int steady) {
        double score = (100 - impurity) * 0.6 + Math.min(100, steady) * 0.4;
        return score >= 80 ? 3 : score >= 45 ? 2 : 1;
    }

    static Component title(int quality) {
        return Component.translatable("foundation.immortalpath.built_" + quality)
                .withColor(quality == 3 ? 0xFFE9B0 : quality == 2 ? 0xC8E6FF : 0xC0A890);
    }

    private static void win(Player player, Trial trial) {
        Cultivation c = Cultivation.of(player);
        QiCondensation.State s = QiCondensation.of(c);
        s.quality = quality(s.impurity, trial.steady);
        end(player, trial, s.quality);
        Progression.setRealm(player, RealmTier.FOUNDATION_ESTABLISHMENT);
        Progression.celebrate(player, RealmTier.FOUNDATION_ESTABLISHMENT);
        player.displayClientMessage(Component.translatable("msg.immortalpath.foundation_built", title(s.quality)), false);
        c.energy = c.maxEnergy();
        Network.sync(player);
    }

    /** The pill is gone and the qi scatters: one layer, or two when it was clouded. */
    static void fail(Player player) {
        Trial trial = TRIALS.get(player.getUUID());
        if (trial == null) return;
        end(player, trial, 4);
        QiCondensation.State s = QiCondensation.of(Cultivation.of(player));
        int lost = s.impurity >= 50 ? 2 : 1;
        s.layer = QiCondensation.LAST - lost;
        s.qi = s.fought = 0;
        player.displayClientMessage(Component.translatable("msg.immortalpath.foundation_failed", s.layer), false);
        player.level().playSound(null, player.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.5f, 0.5f);
        Network.sync(player);
    }

    private static void end(Player player, Trial trial, int how) {
        TRIALS.remove(player.getUUID());
        for (Mob beast : trial.beasts) if (beast.isAlive()) beast.discard();
        show(player, trial, how);
    }

    /** Every wound loosens the hold. One that would kill ends the trial instead, and is stopped at the last breath. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onHurt(LivingDamageEvent.Pre event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Trial trial = TRIALS.get(player.getUUID());
        if (trial == null || event.getNewDamage() <= 0) return;
        if (event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        if (event.getNewDamage() >= player.getHealth()) {
            event.setNewDamage(Math.max(0, player.getHealth() - 1));
            fail(player);
            return;
        }
        long now = player.level().getGameTime();
        if (now - trial.hurt < 10) return;
        trial.hurt = now;
        shake(player, trial, -6);
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof Player player && !player.level().isClientSide) fail(player);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        fail(event.getEntity());
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        TRIALS.clear();
    }

    /** Nothing happens, and nothing is spent, until the body and the place are both ready for it. */
    static final class Pill extends Item {
        Pill() {
            super(new Item.Properties().stacksTo(4).fireResistant());
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (!level.isClientSide && start(player, PillFurnace.pure(stack))) stack.consume(1, player);
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }

        @Override
        public boolean isFoil(ItemStack stack) {
            return true;
        }
    }
}
