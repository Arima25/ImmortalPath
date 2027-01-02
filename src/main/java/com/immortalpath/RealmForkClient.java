package com.immortalpath;

import static com.immortalpath.Sculpt.argb;
import static com.immortalpath.Sculpt.chance;
import static com.immortalpath.Sculpt.v;

import com.immortalpath.AscensionPassage.Fx;
import com.immortalpath.AscensionPassage.Sign;
import com.immortalpath.RealmFork.Shore;
import com.immortalpath.Sculpt.Grain;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/** The platform's quiet: cloud below, the ship going to dust, six gates breathing, and a name over each when you come near. */
class RealmForkClient {
    private static final Map<Shore, Integer> OPEN = new EnumMap<>(Shore.class);
    private static final int DUST = 140;
    private static int dissolving;

    /** Dawn that never quite arrives, over a slow sea of cloud. */
    static class Sky extends DimensionSpecialEffects {
        Sky() {
            super(82, true, SkyType.NORMAL, false, false);
        }

        @Override
        public Vec3 getBrightnessDependentFogColor(Vec3 color, float brightness) {
            return color.scale(0.35 + brightness * 0.65);
        }

        @Override
        public boolean isFoggyAt(int x, int y) {
            return false;
        }
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener(RealmForkClient::tick);
    }

    static void clear() {
        OPEN.clear();
        dissolving = 0;
    }

    static void fx(Fx fx) {
        if (fx.sign() == Sign.WALL) OPEN.put(Shore.values()[Math.clamp((int) fx.size(), 0, 5)], fx.ticks());
        if (fx.sign() == Sign.SHATTER) dissolving = DUST;
    }

    private static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.isPaused() || mc.level.dimension() != RealmFork.LEVEL) return;
        OPEN.replaceAll((shore, left) -> left - 1);
        OPEN.values().removeIf(left -> left <= 0);
        RandomSource random = mc.level.random;
        if (dissolving > 0) {
            dissolving--;
            for (int i = 0; i < 8; i++) {
                mc.level.addParticle(i % 4 == 0 ? ParticleTypes.ENCHANT : ParticleTypes.WAX_ON, RealmFork.MIRROR.x + (random.nextDouble() - 0.5) * 11,
                        RealmFork.MIRROR.y + random.nextDouble() * 9, RealmFork.MIRROR.z + (random.nextDouble() - 0.5) * 20, 0, 0.6, 0);
            }
        }
        for (Shore shore : Shore.values()) {
            Vec3 ledge = shore.at(RealmFork.FAR, RealmFork.LEDGE + 1, 0);
            if (mc.player.distanceToSqr(ledge) > 56 * 56) continue;
            ParticleOptions air = switch (shore) {
                case BRIGHT_COLD -> ParticleTypes.SNOWFLAKE;
                case GHOST_BLOOD -> ParticleTypes.CRIMSON_SPORE;
                case BEAST_STAR -> ParticleTypes.SPORE_BLOSSOM_AIR;
                case ASHEN_SPIRE -> ParticleTypes.ASH;
                case MIRROR_SEA -> ParticleTypes.CHERRY_LEAVES;
                case STAR_GRAVE -> ParticleTypes.REVERSE_PORTAL;
            };
            for (int i = 0; i < 3; i++) {
                mc.level.addParticle(air, ledge.x + (random.nextDouble() - 0.5) * 20, ledge.y + random.nextDouble() * 9,
                        ledge.z + (random.nextDouble() - 0.5) * 20, 0, 0, 0);
            }
            if (shore == Shore.ASHEN_SPIRE && random.nextInt(3) == 0) {
                mc.level.addParticle(ParticleTypes.LAVA, ledge.x + (random.nextDouble() - 0.5) * 16, ledge.y, ledge.z + (random.nextDouble() - 0.5) * 16, 0, 0, 0);
            }
            // spirit water runs down the first gate's pillars
            if (shore == Shore.BRIGHT_COLD) {
                Vec3 top = shore.at(RealmFork.DOOR - 1.8, RealmFork.LEDGE + 11, random.nextBoolean() ? 4.2 : -4.2);
                mc.level.addParticle(ParticleTypes.FALLING_WATER, top.x, top.y, top.z, 0, 0, 0);
            }
        }
        if (mc.level.getGameTime() % 90 == 0) {
            mc.level.playLocalSound(mc.player.blockPosition().above(8), net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME,
                    net.minecraft.sounds.SoundSource.AMBIENT, 0.8f, 0.6f + random.nextFloat() * 0.7f, false);
        }
    }

    private static Vec3 from(Vec3 world) {
        return world.subtract(RealmFork.MIRROR);
    }

    static void build(Sculpt s, float time) {
        // the closed wound under the glass still glows a little
        for (int i = 0; i < 6; i++) {
            double a = i * 1.05;
            s.bolt(v(0, -3.6, 0), v(Math.cos(a) * 4.6, -3.6, Math.sin(a) * 4.6), 5, 1.2, 0.09, argb(0xFF8030, 0.6 + 0.25 * Math.sin(time * 0.05 + i)), i * 3);
        }
        s.orb(v(0, -3, 0), 3.6, argb(0xFF6018, 0.22));
        // wisps going round the dais
        for (int i = 0; i < 26; i++) {
            double a = i * 0.2417 + time * 0.0008, r = 38 + 24 * chance(i, 1);
            s.orb(v(Math.cos(a) * r, -9 - 9 * chance(i, 2), Math.sin(a) * r), 9 + 8 * chance(i, 3), argb(i % 3 == 0 ? 0xFFDCD0 : 0xD8E4FF, 0.075));
        }
        for (Shore shore : Shore.values()) gate(s, shore, time);
    }

    private static void gate(Sculpt s, Shore shore, float time) {
        Vec3 post = from(Vec3.atCenterOf(shore.pedestal())).add(0, 1.1, 0);
        double beat = 0.5 + 0.5 * Math.sin(time * 0.07 + shore.ordinal());
        s.orb(post, 0.8 + beat * 0.25, argb(shore.color, 0.7));
        for (int i = 0; i < 3; i++) {
            double a = time * 0.05 + i * 2.1;
            s.orb(post.add(Math.cos(a) * 0.7, Math.sin(time * 0.08 + i) * 0.25, Math.sin(a) * 0.7), 0.16, argb(0xFFFFFF, 0.9));
        }
        Vec3 middle = from(shore.at(RealmFork.DOOR, RealmFork.LEDGE + 6, 0)), side = shore.at(0, 0, 1).subtract(shore.at(0, 0, 0));
        if (shore == Shore.BRIGHT_COLD || shore == Shore.MIRROR_SEA) {
            // banners of thin silk
            for (int k = -1; k <= 1; k += 2) {
                Vec3 last = null, edge = side.scale(0.55);
                for (int i = 0; i <= 6; i++) {
                    Vec3 at = middle.add(side.scale(k * 6.3)).add(0, 4 - i * 1.2, 0).add(shore.way().scale(-1.4 + Math.sin(time * 0.06 + i * 0.7 + k) * 0.12 * i));
                    if (last != null) s.quad(last.subtract(edge), last.add(edge), at.add(edge), at.subtract(edge), Grain.SILK, shore == Shore.BRIGHT_COLD ? 0x9FDCEC : 0xF2B8D2);
                    last = at;
                }
            }
        }
        if (shore == Shore.GHOST_BLOOD) {
            for (int k = 0; k < 5; k++) {
                Vec3 a = middle.add(side.scale(-5)).add(0, 6 - k * 2.4, 0), b = middle.add(side.scale(5)).add(0, 4.5 - k * 2, 0), last = a;
                for (int i = 1; i <= 9 && k < 2; i++) {
                    double t = i / 9.0;
                    Vec3 at = a.lerp(b, t).add(0, -Math.sin(t * Math.PI) * 1.6, 0);
                    s.rod(last, at, 0.13, Grain.IRON, 0xA81C28);
                    last = at;
                }
            }
        }
        if (shore == Shore.STAR_GRAVE) {
            for (int i = 0; i < 9; i++) {
                double a = i * 0.698 + time * 0.008;
                Vec3 at = middle.add(side.scale(Math.cos(a) * 8.6)).add(0, 1 + Math.sin(a) * 7.6, 0).add(shore.way().scale(Math.sin(a * 2) * 1.5));
                s.ball(at, 0.7, 0.9, 0.6, 6, Grain.ROCK, 0x3C2E58, 0.8);
                s.line(at, middle.add(side.scale(Math.cos(a) * 4.4)).add(0, Math.sin(a) * 5, 0), 0.05, argb(0xE0C8FF, 0.8), argb(0xA070FF, 0.5));
            }
            if ((int) (time / 14) % 3 == 0) s.bolt(middle.add(side.scale(-4)).add(0, 5, 0), middle.add(side.scale(4)).add(0, 7, 0), 7, 2, 0.08, argb(0xFFE8A0, 0.9), (int) (time / 4));
        }
        Integer left = OPEN.get(shore);
        if (left == null) return;
        // the way through: a wheel of its shore's own light
        double come = Math.min(1, Math.min(left, RealmFork.OPEN_FOR - left + 1) / 12.0);
        Vec3 up = v(0, 1, 0), heart = middle.add(0, -1, 0);
        s.round(heart, side.scale(3.3 * come), up.scale(4.7 * come), 24, argb(0xFFFFFF, 0.6), argb(shore.color, 0.55));
        for (int arm = 0; arm < 6; arm++) {
            Vec3 last = heart;
            for (int i = 1; i <= 12; i++) {
                double t = i / 12.0, a = arm * Math.PI / 3 + t * 3.6 - time * 0.13;
                Vec3 at = heart.add(side.scale(Math.cos(a) * 3.4 * t * come)).add(up.scale(Math.sin(a) * 4.8 * t * come));
                s.line(last, at, 0.22, argb(0xFFFFFF, 0.85 * (1 - t * 0.5)), argb(shore.color, 0.9));
                last = at;
            }
        }
    }

    /** The ship's last moments and the names over the gates: both need buffers of their own. */
    static void after(PoseStack pose, MultiBufferSource.BufferSource buffers, Sculpt s, float time, Vec3 camera) {
        Minecraft mc = Minecraft.getInstance();
        if (dissolving > 0) {
            double gone = 1 - dissolving / (double) DUST;
            pose.pushPose();
            pose.translate(0, 3.6 - gone * 1.2, 0);
            pose.scale(0.62f, 0.62f, 0.62f);
            Sculpt light = new Sculpt();
            light.eye = s.eye.subtract(0, 3.6, 0).scale(1 / 0.62);
            light.right = s.right;
            light.up = s.up;
            CrossingShipClient.draw(pose, buffers, light, time, 1, 0.02 + gone * 0.98);
            Sculpt.flush(buffers);
            pose.popPose();
        }
        if (mc.options.hideGui) return;
        for (Shore shore : Shore.values()) {
            Vec3 at = shore.at(RealmFork.DOOR - 5, RealmFork.LEDGE + 5.4, 0);
            double far = Math.sqrt(mc.player.distanceToSqr(at));
            if (far > 20) continue;
            int alpha = (int) (Math.min(1, (20 - far) / 5) * 255);
            if (alpha < 8) continue;
            Vec3 where = from(at);
            pose.pushPose();
            pose.translate(where.x, where.y, where.z);
            pose.mulPose(mc.gameRenderer.getMainCamera().rotation());
            write(mc.font, pose, buffers, shore.title(), 0, 0.05f, shore.color | alpha << 24);
            write(mc.font, pose, buffers, shore.badge(), 24, 0.03f, 0xFFFFFF | alpha << 24);
            if (Network.client != null && shore==Shore.MIRROR_SEA && !DeepSeaSystem.admitted(mc.player,Network.client.data())) {
                write(mc.font, pose, buffers, Component.translatable("shore.immortalpath.sealed"), 36, 0.03f, 0xFF7070 | alpha << 24);
            }
            pose.popPose();
        }
    }

    private static void write(Font font, PoseStack pose, MultiBufferSource buffers, Component text, float down, float size, int colour) {
        pose.pushPose();
        pose.scale(size, -size, size);
        font.drawInBatch(text, -font.width(text) / 2f, down, colour, true, pose.last().pose(), buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        pose.popPose();
    }
}
