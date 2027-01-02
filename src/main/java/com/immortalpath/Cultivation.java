package com.immortalpath;

import net.minecraft.nbt.CompoundTag;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.function.Supplier;

/** A player's saved progress, plus the rules for ranks and awakening. */
public class Cultivation {
    /** Translation keys of the realms, in ladder order. */
    public static final String[] RANK_KEYS = java.util.Arrays.stream(RealmTier.values()).map(t -> t.key).toArray(String[]::new);
    public static final String[] ROOTS = {"none", "metal", "wood", "water", "fire", "earth"};
    public static final int PEAK = RealmTier.PINNACLE.ordinal(), AWAKENED = RealmTier.QI_CONDENSATION.ordinal();

    /** The mortal realm reached; the immortal ones are marked by {@link #awakened}. */
    public int realm;
    /** Combat insight gathered at the current bottleneck. */
    public int insight;
    /** One more than the last day a Spirit Stele taught this soul; 0 for never. */
    public int steleDay;
    /** A weapon the Ghost Devil has taken, and owes back. Empty when nothing is owed. */
    public CompoundTag seized = new CompoundTag();
    /** Seconds spent meditating toward a breakthrough. Not saved. */
    public int meditation;
    /** Comprehension within the current realm (free-running once immortal). */
    public int training;
    public float energy = RealmTier.MORTAL.maxQi;
    public int learned;
    public int sectWins;
    public boolean awakened;
    /** 1 to 5, an {@link ElementalRite.Element} plus one; 0 while there is none or it sleeps. */
    public int root;
    public int toxicity;
    public int venom;
    public int swordXp;
    public int spearXp;
    public int bowXp;
    /** Mastery shared by fans and umbrellas. */
    public int exoticXp;
    /** Refining knowledge; see {@link Alchemy}. */
    public int alchemyXp;
    /** Weapon trials passed, one bit per {@link Mastery.Weapon}. */
    public int trials;
    /** The talent taken in each row of the tree, two bits a row. Lost on regression; see {@link Talents}. */
    public int talents;
    /** Great sect masters defeated in this life, one bit per {@link SectCourt.Kind}. */
    public int masters;
    /** How many times this soul has died and woken again. */
    public int regressions;
    /** Which inner sanctum is bound to this soul; 0 until the Stillwater Pendant is absorbed. */
    public int sanctum;
    /** Where to return to on leaving the sanctum. */
    public java.util.Optional<net.minecraft.core.GlobalPos> returnPos = java.util.Optional.empty();
    /** Gathered souls and the heart demon they feed. Lost on regression. */
    public Banner banner = new Banner();
    // Exposure belongs to this visit only. Tension itself is saved in the banner.
    transient MadnessSystem.Visit rift;
    /** Karma, sect, rumors and errand. Lost on regression. */
    public TeaDao.State tea = TeaDao.State.EMPTY;
    public Social social = new Social();
    /** The story so far. Chapters reset on regression; the Chronicle and what the soul remembers do not. */
    public StoryArc.State story = new StoryArc.State();

    /** The crossing of the void and the shore chosen after it. Starts over on regression. */
    public int solarHeat;
    transient int domainTicks;
    /** Standing with the three tribes of the Bright Cold Realm. Lost on regression. */
    public BrightColdFactions.State tribes = new BrightColdFactions.State();
    /** The Dragon Vein last stood in, so that a crossing is said once. Not saved. */
    transient DragonVeinZone.Type vein;
    public BodyRefinement.State body = new BodyRefinement.State();
    public AscensionPassage.State passage = new AscensionPassage.State();

    public static class Banner {
        public int souls;
        public int demon;

        public Banner() {}

        private Banner(int souls, int demon) {
            this.souls = souls;
            this.demon = demon;
        }

        static final Codec<Banner> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("souls").forGetter(b -> b.souls),
                Codec.INT.fieldOf("demon").forGetter(b -> b.demon)
        ).apply(i, Banner::new));
    }

    /** Where the last life's grave stands, for the waking message. Not saved. */
    public net.minecraft.core.GlobalPos grave;
    public boolean justRegressed;
    /** Quarter points of training not yet counted. Not saved. */
    private int trainingCarry;

    /** Game time at which each skill is usable again. Not saved. */
    public final long[] readyAt = new long[Skills.Skill.values().length];
    public int combo;
    public long comboUntil;
    /** The next arrow loosed before this game time becomes a Hunting Star. */
    public long starUntil;

    public Cultivation() {}

    private Cultivation(int training, float energy, int learned, int sectWins, boolean awakened, int root,
                        int toxicity, int venom, int swordXp, int spearXp, int bowXp, int regressions,
                        int sanctum, java.util.Optional<net.minecraft.core.GlobalPos> returnPos,
                        java.util.Optional<Banner> banner, int exoticXp) {
        this.exoticXp = exoticXp;
        this.banner = banner.orElseGet(Banner::new);
        this.sanctum = sanctum;
        this.returnPos = returnPos;
        this.regressions = regressions;
        this.toxicity = toxicity;
        this.venom = venom;
        this.swordXp = swordXp;
        this.spearXp = spearXp;
        this.bowXp = bowXp;
        this.training = training;
        this.energy = energy;
        this.learned = learned;
        this.sectWins = sectWins;
        this.awakened = awakened;
        this.root = root;
    }

    /** Holding the Hollow Edge: stronger, but closed to awakening. Lost on regression. */
    public boolean edge;
    /** A second use of the shard before this game time confirms it. Not saved. */
    public long edgeWarnedUntil;

    // one group holds sixteen fields at most, so anything newer is added in CODEC below
    private static final com.mojang.serialization.MapCodec<Cultivation> BASE = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.INT.fieldOf("training").forGetter(c -> c.training),
            Codec.FLOAT.fieldOf("energy").forGetter(c -> c.energy),
            Codec.INT.fieldOf("learned").forGetter(c -> c.learned),
            Codec.INT.fieldOf("sect_wins").forGetter(c -> c.sectWins),
            Codec.BOOL.fieldOf("awakened").forGetter(c -> c.awakened),
            Codec.INT.fieldOf("root").forGetter(c -> c.root),
            Codec.INT.optionalFieldOf("toxicity", 0).forGetter(c -> c.toxicity),
            Codec.INT.optionalFieldOf("venom", 0).forGetter(c -> c.venom),
            Codec.INT.optionalFieldOf("sword_xp", 0).forGetter(c -> c.swordXp),
            Codec.INT.optionalFieldOf("spear_xp", 0).forGetter(c -> c.spearXp),
            Codec.INT.optionalFieldOf("bow_xp", 0).forGetter(c -> c.bowXp),
            Codec.INT.optionalFieldOf("regressions", 0).forGetter(c -> c.regressions),
            Codec.INT.optionalFieldOf("sanctum", 0).forGetter(c -> c.sanctum),
            net.minecraft.core.GlobalPos.CODEC.optionalFieldOf("return_pos").forGetter(c -> c.returnPos),
            Banner.CODEC.optionalFieldOf("banner").forGetter(c -> java.util.Optional.of(c.banner)),
            Codec.INT.optionalFieldOf("exotic_xp", 0).forGetter(c -> c.exoticXp)
    ).apply(i, Cultivation::new));

    private static final com.mojang.serialization.MapCodec<Cultivation> LIFE = RecordCodecBuilder.mapCodec(i -> i.group(
            BASE.forGetter(c -> c),
            Codec.BOOL.optionalFieldOf("hollow_edge", false).forGetter(c -> c.edge),
            Codec.INT.xmap(RealmTier::place, place -> RealmTier.of(place).saved).optionalFieldOf("realm").forGetter(c -> java.util.Optional.of(c.realm)),
            Codec.INT.optionalFieldOf("insight", 0).forGetter(c -> c.insight),
            Codec.INT.optionalFieldOf("stele_day", 0).forGetter(c -> c.steleDay),
            CompoundTag.CODEC.optionalFieldOf("seized", new CompoundTag()).forGetter(c -> c.seized),
            Codec.INT.optionalFieldOf("alchemy_xp", 0).forGetter(c -> c.alchemyXp),
            Codec.INT.optionalFieldOf("weapon_trials", 0).forGetter(c -> c.trials),
            Codec.INT.optionalFieldOf("masters", 0).forGetter(c -> c.masters),
            Codec.INT.optionalFieldOf("talents", 0).forGetter(c -> c.talents),
            Social.CODEC.optionalFieldOf("social").forGetter(c -> java.util.Optional.of(c.social)),
            StoryArc.State.CODEC.optionalFieldOf("story").forGetter(c -> java.util.Optional.of(c.story)),
            TeaDao.State.CODEC.optionalFieldOf("tea", TeaDao.State.EMPTY).forGetter(c -> c.tea),
            AscensionPassage.State.CODEC.optionalFieldOf("passage").forGetter(c -> java.util.Optional.of(c.passage)),
            BodyRefinement.State.CODEC.optionalFieldOf("body").forGetter(c -> java.util.Optional.of(c.body)),
            Codec.intRange(0,100).optionalFieldOf("solar_heat",0).forGetter(c -> c.solarHeat)
    ).apply(i, (c, edge, realm, insight, steleDay, seized, alchemy, trials, masters, talents, social, story, tea, passage, body, heat) -> {
        c.solarHeat = heat;
        body.ifPresent(b -> c.body = b);
        passage.ifPresent(p -> c.passage = p);
        c.tea = tea;
        story.ifPresent(s -> c.story = s);
        social.ifPresent(s -> c.social = s);
        c.talents = talents;
        c.alchemyXp = alchemy;
        c.trials = trials;
        c.masters = masters;
        c.seized = seized;
        c.edge = edge;
        c.insight = insight;
        c.steleDay = steleDay;
        if (realm.isPresent()) {
            c.realm = realm.get();
        } else {
            // a save from before the realm ladder: its lifetime training says how far it had come
            c.realm = c.training >= 1500 ? 3 : c.training >= 300 ? 2 : c.training >= 100 ? 1 : 0;
            c.training = 0;
        }
        return c;
    }));

    public static final Codec<Cultivation> CODEC = RecordCodecBuilder.create(i -> i.group(
            LIFE.forGetter(c -> c),
            BrightColdFactions.State.CODEC.optionalFieldOf("tribes").forGetter(c -> java.util.Optional.of(c.tribes))
    ).apply(i, (c, tribes) -> {
        tribes.ifPresent(t -> c.tribes = t);
        return c;
    }));

    static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, ImmortalPath.MODID);
    public static final Supplier<AttachmentType<Cultivation>> TYPE = ATTACHMENTS.register("cultivation",
            () -> AttachmentType.builder(() -> new Cultivation()).serialize(CODEC).copyOnDeath().build());

    public static Cultivation of(Player player) {
        return player.getData(TYPE);
    }

    public int rank() {
        return awakened ? Math.max(AWAKENED, realm) : realm;
    }

    public RealmTier realm() {
        return RealmTier.of(rank());
    }

    /** How grand this soul's arts look: 0 for a plain mortal, up to 4 for an immortal cultivator. */
    public int getVfxTier() {
        return realm().vfxTier;
    }

    /** The qi pool; a mortal's is only stamina. */
    public float maxEnergy() {
        // a Dao Heart tempered by the tribulation holds a little more
        return (realm().maxQi + social.temper * 20) * Foundation.might(this) * Foundation.builtQi(this);
    }

    public boolean knows(Skills.Skill skill) {
        return (learned & (1 << skill.ordinal())) != 0;
    }

    /**
     * The next life: arts, weapon mastery and alchemy are remembered; body, rank, sect wins, masters slain and spirit root are not.
     */
    public Cultivation regressed() {
        Cultivation next = new Cultivation();
        next.learned = learned;
        next.swordXp = swordXp;
        next.spearXp = spearXp;
        next.bowXp = bowXp;
        next.exoticXp = exoticXp;
        next.alchemyXp = alchemyXp;
        next.trials = trials;
        next.body.stage = body.stage;
        next.body.progress = body.progress;
        next.body.traits = body.traits;
        next.body.blessedUntil = body.blessedUntil;
        next.regressions = regressions + 1;
        next.sanctum = sanctum; // the relic is bound to the soul, not the body
        next.grave = grave;
        next.seized = seized;
        next.story = story.nextLife();
        next.tea = tea.nextLife();
        next.justRegressed = true;
        return next;
    }

    /** Training counts a quarter more for each past life, up to three times as fast after eight. */
    public float trainingRate() {
        return (4 + Math.min(regressions, 8)) / 4f;
    }

    /** Comprehension stops at the realm's bottleneck; only a breakthrough goes further. */
    public static void addTraining(Player player, int amount) {
        Cultivation c = of(player);
        if (amount > 0 && BeastStarQualification.here(player)) c.body.training = 1;
        c.trainingCarry += amount * (4 + Math.min(c.regressions, 8))
                * (Artifact.inside(player) ? Artifact.TIME_FLOW : 1);
        boolean stuck = Progression.bottlenecked(c);
        int before = c.training;
        c.training += c.trainingCarry / 4;
        c.trainingCarry %= 4;
        if (!c.awakened) c.training = Math.min(c.training, c.realm().comprehension);
        // each tenth of the gauge is felt; past the mortal realms, each hundred
        int step = c.awakened ? 100 : Math.max(1, c.realm().comprehension / 10);
        if (c.training / step > before / step) Progression.grew(player, Progression.TRAINED, c.training / step);
        if (c.awakened) return;
        if (!stuck && Progression.bottlenecked(c)) Progression.tell(player, "bottleneck");
    }

    public static boolean learn(Player player, Skills.Skill skill) {
        if (!learnQuietly(player, skill)) return false;
        player.displayClientMessage(Component.translatable("msg.immortalpath.learned", skill.displayName()), false);
        return true;
    }

    /** For an art that comes with a breakthrough: the breakthrough is its own announcement. */
    static boolean learnQuietly(Player player, Skills.Skill skill) {
        Cultivation c = of(player);
        if (c.knows(skill)) return false;
        c.learned |= 1 << skill.ordinal();
        Network.sync(player);
        return true;
    }

    /** Crosses from the mortal (wuxia) stage into cultivation (xianxia). */
    public static boolean awaken(Player player) {
        Cultivation c = of(player);
        if (c.awakened) return false;
        if (c.edge) {
            player.displayClientMessage(Component.translatable("msg.immortalpath.edge_ceiling"), false);
            return false;
        }
        // the mortal road is weighed as it ends
        Foundation.lock(c);
        c.awakened = true;
        c.realm = PEAK;
        c.training = 0;
        c.insight = 0;
        // the root comes asleep; where its owner sits decides what it wakes as
        c.root = 0;
        c.energy = c.maxEnergy();
        player.displayClientMessage(Component.translatable("msg.immortalpath.awaken"), false);
        learn(player, Skills.Skill.QI_EDGE);
        learnQuietly(player, Skills.Skill.VOID_STEP);
        Progression.power(player);
        Network.sync(player);
        return true;
    }
}
