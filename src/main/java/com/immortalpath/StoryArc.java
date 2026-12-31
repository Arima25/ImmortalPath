package com.immortalpath;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.Locale;

/**
 * The mortal story: six chapters that follow the player's own road, and the Chronicle of everything read. Chapters
 * belong to one life; the Chronicle belongs to the soul.
 */
public class StoryArc {
    public static final int LAST = 5;
    private static final int INSIGHT_TRAINING = 15;

    /** A piece of the Chronicle. Saved as bits of one int, so only ever add at the end (32 at most). */
    public enum Entry {
        CHAPTER_0, CHAPTER_1, CHAPTER_2, CHAPTER_3, CHAPTER_4, CHAPTER_5,
        COVENANT_BROKEN, COVENANT_WARDEN, LOOM, THUNDER, GHOST, BATTLEFIELD,
        COURT_LOOM, COURT_THUNDER, COURT_GHOST,
        REMNANT_LOOM, REMNANT_THUNDER, REMNANT_GHOST, FINAL_COVENANT,
        CELESTIAL_MADNESS;

        private String key() {
            return "lore.immortalpath." + name().toLowerCase(Locale.ROOT);
        }

        public Component title() {
            return Component.translatable(key());
        }

        public Component text() {
            return Component.translatable(key() + ".text");
        }

        static Entry chapter(int chapter) {
            return values()[chapter];
        }
    }

    /** The saved story, kept in {@link Cultivation#story}. */
    public static class State {
        public int chapter;
        /** Chronicle entries, one bit per {@link Entry}. */
        public int read;
        /** Great foes faced in this life, and in earlier ones: bits of {@link PastLifeEcho.Boss}. */
        public int met, remembered;
        /** Great foes that have ever killed this soul. */
        public int slain;

        static final Codec<State> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("chapter", 0).forGetter(s -> s.chapter),
                Codec.INT.optionalFieldOf("read", 0).forGetter(s -> s.read),
                Codec.INT.optionalFieldOf("met", 0).forGetter(s -> s.met),
                Codec.INT.optionalFieldOf("remembered", 0).forGetter(s -> s.remembered),
                Codec.INT.optionalFieldOf("slain", 0).forGetter(s -> s.slain)
        ).apply(i, (chapter, read, met, remembered, slain) -> {
            State s = new State();
            s.chapter = chapter;
            s.read = read;
            s.met = met;
            s.remembered = remembered;
            s.slain = slain;
            return s;
        }));

        public boolean knows(Entry entry) {
            return (read & 1 << entry.ordinal()) != 0;
        }

        /** What a soul carries into its next life. */
        State nextLife() {
            State next = new State();
            next.read = read;
            next.remembered = remembered | met;
            next.slain = slain;
            return next;
        }
    }

    /** How far this life has come, by what the player has done. */
    static int reached(Player player) {
        Cultivation c = Cultivation.of(player);
        if (c.awakened || Tribulation.undergoing(player)) return 4;
        return Math.min(3, c.realm().ordinal());
    }

    /** Moves the story on. It never goes back within a life. */
    public static void update(Player player) {
        State s = Cultivation.of(player).story;
        int to = Math.max(s.chapter, reached(player));
        if (to == s.chapter && s.knows(Entry.chapter(s.chapter))) return;
        boolean onward = to > s.chapter;
        for (int i = 0; i <= to; i++) s.read |= 1 << Entry.chapter(i).ordinal();
        boolean first = s.chapter < 1 && to >= 1;
        s.chapter = to;
        if (onward) announce(player);
        // the first of the great shadows is heard of as the flowers gather
        if (first && player.getServer() != null && player.getServer().getWorldData().worldGenOptions().generateStructures()) {
            Wanderers.seek(player);
        }
        Network.sync(player);
    }

    private static void announce(Player player) {
        int chapter = Cultivation.of(player).story.chapter;
        player.displayClientMessage(Component.translatable("msg.immortalpath.chapter", chapter,
                Entry.chapter(chapter).title()).withStyle(ChatFormatting.GOLD), false);
    }

    /** A cultivator passing through the Ascension Gate. True the first time in a life. */
    public static boolean cross(Player player) {
        Cultivation c = Cultivation.of(player);
        if (!c.awakened || c.story.chapter >= LAST) return false;
        update(player);
        c.story.chapter = LAST;
        c.story.read |= 1 << Entry.chapter(LAST).ordinal();
        player.displayClientMessage(Component.translatable("msg.immortalpath.arrival")
                .withStyle(ChatFormatting.AQUA, ChatFormatting.ITALIC), false);
        announce(player);
        player.level().playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1f, 0.6f);
        Network.sync(player);
        return true;
    }

    /**
     * Reads a piece of lore: it is shown, written into the Chronicle, and the first time it teaches a little. True on
     * that first time, which no later life gets again.
     */
    public static boolean read(Player player, Entry entry) {
        Cultivation c = Cultivation.of(player);
        LoreSites.show(player, entry.title(), entry.text());
        if (c.story.knows(entry)) return false;
        c.story.read |= 1 << entry.ordinal();
        Cultivation.addTraining(player, INSIGHT_TRAINING);
        if (Progression.bottlenecked(c)) c.insight = Math.min(c.realm().insight, c.insight + 1);
        player.displayClientMessage(Component.translatable("msg.immortalpath.chronicled", entry.title()), true);
        Network.sync(player);
        return true;
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (!player.level().isClientSide && player.tickCount % 20 == 0 && player.isAlive()) update(player);
    }

    /** The piece of the covenant a fallen great one leaves; null for anything else. */
    static Entry fragment(LivingEntity dead) {
        if (dead instanceof AzureTiger) return Entry.REMNANT_LOOM;
        if (dead instanceof ThunderLord) return Entry.REMNANT_THUNDER;
        if (dead instanceof GhostDevil) return Entry.REMNANT_GHOST;
        return dead instanceof Suruhtra ? Entry.FINAL_COVENANT : null;
    }

    @SubscribeEvent
    public static void onDrops(LivingDropsEvent event) {
        LivingEntity dead = event.getEntity();
        Entry entry = fragment(dead);
        if (entry == null) return;
        ItemEntity item = new ItemEntity(dead.level(), dead.getX(), dead.getY() + 0.5, dead.getZ(),
                new ItemStack(LoreSites.REMNANTS.get(entry).get()));
        item.setUnlimitedLifetime();
        event.getDrops().add(item);
    }
}
