package com.immortalpath;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Where a soul stands with the world in this life: karma, sect, rumors and errand. All of it is lost on regression.
 * Saved inside {@link Cultivation}.
 */
public class Social {
    /** A rumored seat: which sect, and where its court stands. */
    public record Rumor(String sect, int x, int z) {
        static final Codec<Rumor> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("sect").forGetter(Rumor::sect),
                Codec.INT.fieldOf("x").forGetter(Rumor::x),
                Codec.INT.fieldOf("z").forGetter(Rumor::z)
        ).apply(i, Rumor::new));
    }

    public int karma;
    /** The sect pledged to; empty for a rogue cultivator. */
    public String sect = "";
    public final Map<String, Integer> reputation = new HashMap<>();
    public final List<Rumor> rumors = new ArrayList<>();
    /** The one errand in hand; kind is empty when there is none. */
    public String errand = "", errandSect = "";
    public int errandCount;
    /** Great courts stood in, one bit per {@link SectCourt.Kind}. */
    public int visited;
    /** Game time until which the Clear-Heart Pill holds the heart demon back. */
    public long clearUntil;
    public String bountySect = "";
    public long bountyUntil;
    /** The realm ordinal a heart demon stands in the way of; 0 when none does. */
    public int pendingRealm;
    /** Game time of the next righteous hunt; 0 when none is planned. */
    public long huntAt;
    /** Elements attuned for the Five Energies, one bit per {@link ElementalRite.Element}. */
    public int rites;
    /** 1 once the tribulation's last bolt was met exactly: a larger sea of qi. */
    public int temper;
    /** 1 once Suruhtra has been seen to fall in this life. */
    public int suruhtra;
    /** What the tribulation and ascension leave behind. */
    public Way way = new Way();

    /** Its own record, since one codec holds sixteen fields at most. */
    public static class Way {
        /** The sealed {@link Foundation.Grade} plus one; 0 before Qi Condensation. */
        public int foundation;
        /** The chosen {@link DaoPath}; 0 while unchosen. */
        public int dao;
        /** Tribulations failed, and whether one was survived. */
        public int failed, passed;
        /** Practice at inscribing talismans and raising arrays. */
        public int script;
        /** What each element has gathered while the spirit root sleeps; see {@link SpiritRoot}. */
        public final int[] attuned = new int[ElementalRite.Element.values().length];
        /** The nine layers of Qi Condensation, and the foundation built at their end. */
        public QiCondensation.State condensing = new QiCondensation.State();

        static final Codec<Way> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("foundation", 0).forGetter(w -> w.foundation),
                Codec.INT.optionalFieldOf("dao", 0).forGetter(w -> w.dao),
                Codec.INT.optionalFieldOf("failed", 0).forGetter(w -> w.failed),
                Codec.INT.optionalFieldOf("passed", 0).forGetter(w -> w.passed),
                Codec.INT.optionalFieldOf("script", 0).forGetter(w -> w.script),
                Codec.INT.listOf().optionalFieldOf("attuned", List.of())
                        .forGetter(w -> java.util.Arrays.stream(w.attuned).boxed().toList()),
                QiCondensation.State.CODEC.optionalFieldOf("condensing").forGetter(w -> java.util.Optional.of(w.condensing))
        ).apply(i, (foundation, dao, failed, passed, script, attuned, condensing) -> {
            Way w = new Way();
            w.foundation = foundation;
            w.dao = dao;
            w.failed = failed;
            w.passed = passed;
            w.script = script;
            for (int k = 0; k < Math.min(attuned.size(), w.attuned.length); k++) w.attuned[k] = attuned.get(k);
            condensing.ifPresent(s -> w.condensing = s);
            return w;
        }));
    }

    private record Errand(String kind, String sect, int count) {
        static final Codec<Errand> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("kind").forGetter(Errand::kind),
                Codec.STRING.fieldOf("sect").forGetter(Errand::sect),
                Codec.INT.fieldOf("count").forGetter(Errand::count)
        ).apply(i, Errand::new));
    }

    static final Codec<Social> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("karma", 0).forGetter(s -> s.karma),
            Codec.STRING.optionalFieldOf("sect", "").forGetter(s -> s.sect),
            Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("reputation", Map.of()).forGetter(s -> s.reputation),
            Rumor.CODEC.listOf().optionalFieldOf("rumors", List.of()).forGetter(s -> s.rumors),
            Errand.CODEC.optionalFieldOf("errand", new Errand("", "", 0))
                    .forGetter(s -> new Errand(s.errand, s.errandSect, s.errandCount)),
            Codec.INT.optionalFieldOf("visited", 0).forGetter(s -> s.visited),
            Codec.LONG.optionalFieldOf("clear_until", 0L).forGetter(s -> s.clearUntil),
            Codec.STRING.optionalFieldOf("bounty_sect", "").forGetter(s -> s.bountySect),
            Codec.LONG.optionalFieldOf("bounty_until", 0L).forGetter(s -> s.bountyUntil),
            Codec.INT.optionalFieldOf("pending_realm", 0).forGetter(s -> s.pendingRealm),
            Codec.LONG.optionalFieldOf("hunt_at", 0L).forGetter(s -> s.huntAt),
            Codec.INT.optionalFieldOf("rites", 0).forGetter(s -> s.rites),
            Codec.INT.optionalFieldOf("temper", 0).forGetter(s -> s.temper),
            Codec.INT.optionalFieldOf("suruhtra", 0).forGetter(s -> s.suruhtra),
            Way.CODEC.optionalFieldOf("way").forGetter(s -> java.util.Optional.of(s.way))
    ).apply(i, (karma, sect, reputation, rumors, errand, visited, clear, bountySect, bountyUntil, pending, hunt,
            rites, temper, suruhtra, way) -> {
        Social s = new Social();
        s.karma = karma;
        s.sect = sect;
        s.reputation.putAll(reputation);
        s.rumors.addAll(rumors);
        s.errand = errand.kind();
        s.errandSect = errand.sect();
        s.errandCount = errand.count();
        s.visited = visited;
        s.clearUntil = clear;
        s.bountySect = bountySect;
        s.bountyUntil = bountyUntil;
        s.pendingRealm = pending;
        s.huntAt = hunt;
        s.rites = rites;
        s.temper = temper;
        s.suruhtra = suruhtra;
        way.ifPresent(w -> s.way = w);
        return s;
    }));
}
