package com.immortalpath;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

/** The listening half: the air around each great boss, the silence before a great blow, and spares for lost files. */
class ImmortalSoundsClient {
    private static final Logger LOG = com.mojang.logging.LogUtils.getLogger();
    private static final Set<ImmortalSounds> MISSING = EnumSet.noneOf(ImmortalSounds.class);
    private static final Map<ImmortalSounds, Air> AIRS = new EnumMap<>(ImmortalSounds.class);
    /** Ticks for which the air holds its breath. */
    private static int hush;

    static void register(IEventBus modBus) {
        modBus.addListener((RegisterClientReloadListenersEvent event) ->
                event.registerReloadListener((ResourceManagerReloadListener) ImmortalSoundsClient::look));
        NeoForge.EVENT_BUS.addListener(ImmortalSoundsClient::onPlay);
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tick());
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> {
            AIRS.clear();
            hush = 0;
        });
    }

    /** One line for all that is gone, instead of a complaint every time one should have played. */
    private static void look(ResourceManager files) {
        MISSING.clear();
        for (ImmortalSounds sound : ImmortalSounds.values()) {
            String base = "sounds/" + switch(sound){
                case SHEAR -> "ship/ward_shatter";
                case RELIC -> "solar/gate";
                case RECALL -> "boss/tiger/phase2";
                default -> sound.id.getPath().replace('.', '/');
            };
            if (files.getResource(sound.id.withPath(base + ".ogg")).isEmpty()
                    && files.getResource(sound.id.withPath(base + "_1.ogg")).isEmpty()) MISSING.add(sound);
        }
        if (!MISSING.isEmpty()) {
            LOG.warn("Immortal Path: no recording for {}; vanilla sounds stand in. Run gen_audio.py.",
                    MISSING.stream().map(s -> s.id.getPath()).collect(Collectors.joining(", ")));
        }
    }

    private static ImmortalSounds of(SoundInstance instance) {
        if (!instance.getLocation().getNamespace().equals(ImmortalPath.MODID)) return null;
        for (ImmortalSounds sound : ImmortalSounds.values()) if (sound.id.equals(instance.getLocation())) return sound;
        return null;
    }

    private static void onPlay(PlaySoundEvent event) {
        SoundInstance asked = event.getSound();
        ImmortalSounds sound = asked == null ? null : of(asked);
        if (sound == null) return;
        // these open on a silence, which the waterfall must not fill
        hush = Math.max(hush, switch (sound) {
            case TIGER_PHASE2 -> 60;
            case GHOST_PHASE2 -> 30;
            case GHOST_AMBUSH -> 30;
            case THUNDER_PHASE2 -> 40;
            default -> 0;
        });
        if (!MISSING.contains(sound)) return;
        event.setSound(sound.spare == null ? null : new SimpleSoundInstance(sound.spare, asked.getSource(), 1, 1,
                SoundInstance.createUnseededRandom(), asked.getX(), asked.getY(), asked.getZ()));
    }

    private static ImmortalSounds air(Entity entity) {
        return entity instanceof ThunderLord ? ImmortalSounds.THUNDER_AMBIENT
                : entity instanceof AzureTiger ? ImmortalSounds.TIGER_AMBIENT
                : entity instanceof GhostDevil ? ImmortalSounds.GHOST_AMBIENT : null;
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.isPaused()) return;
        if (hush > 0) hush--;
        if (mc.player.tickCount % 20 != 0) return;
        AIRS.values().removeIf(air -> air.isStopped() || !mc.getSoundManager().isActive(air));
        for (Entity entity : mc.level.entitiesForRendering()) {
            ImmortalSounds sound = air(entity);
            if (sound == null || AIRS.containsKey(sound) || MISSING.contains(sound) || !((LivingEntity) entity).isAlive()
                    || entity.distanceToSqr(mc.player) > sound.range * sound.range) continue;
            Air air = new Air(sound, entity);
            AIRS.put(sound, air);
            mc.getSoundManager().play(air);
        }
    }

    /** A boss's own air: everywhere at once, but thinner the further off he is. Dies away with him. */
    private static final class Air extends AbstractTickableSoundInstance {
        private final Entity source;
        private final float reach;

        Air(ImmortalSounds sound, Entity source) {
            super(sound.get(), SoundSource.AMBIENT, SoundInstance.createUnseededRandom());
            this.source = source;
            this.reach = sound.range;
            looping = true;
            delay = 0;
            relative = true;
            attenuation = Attenuation.NONE;
            volume = 0;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            Minecraft mc = Minecraft.getInstance();
            boolean here = mc.player != null && mc.level == source.level() && !source.isRemoved()
                    && ((LivingEntity) source).isAlive();
            float want = !here || hush > 0 ? 0 : Mth.clamp((1 - mc.player.distanceTo(source) / reach) * 1.5f, 0, 1);
            // two seconds to rise or die away, but silence falls at once
            volume = Mth.approach(volume, want, hush > 0 ? 0.25f : 0.025f);
            if (volume <= 0 && (!here || mc.player.distanceTo(source) > reach + 8)) stop();
        }
    }
}
