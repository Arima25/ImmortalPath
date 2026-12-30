package com.immortalpath;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;

/** The tribulation's sky, ring, warnings and lightning, all drawn from simple quads. */
class TribulationClient {
    private static final int MOST = 24, STRIKE = 8, DAWN = 100;

    private static final class Fx {
        final Tribulation.Mark mark;
        final long seed = System.nanoTime();
        int age;

        Fx(Tribulation.Mark mark) {
            this.mark = mark;
        }
    }

    private static final List<Fx> BOLTS = new ArrayList<>();
    private static Tribulation.Sky sky;
    private static ClientLevel world;
    private static float storm, dawn;
    private static int age, shake;

    static void sky(Tribulation.Sky payload) {
        world = Minecraft.getInstance().level;
        if (payload.wave() > 0) {
            sky = payload;
            dawn = 0;
        } else {
            sky = null;
            BOLTS.clear();
            if (payload.end() == 1) dawn = DAWN;
        }
    }

    static void mark(Tribulation.Mark mark) {
        if (BOLTS.size() >= MOST) BOLTS.remove(0);
        BOLTS.add(new Fx(mark));
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tick());
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> clear());
        NeoForge.EVENT_BUS.addListener(TribulationClient::render);
        NeoForge.EVENT_BUS.addListener((ViewportEvent.ComputeFogColor event) -> {
            if (storm > 0) {
                event.setRed(Mth.lerp(storm, event.getRed(), 0.09f));
                event.setGreen(Mth.lerp(storm, event.getGreen(), 0.05f));
                event.setBlue(Mth.lerp(storm, event.getBlue(), 0.16f));
            } else if (dawn > 0) {
                float gold = dawn / DAWN;
                event.setRed(Mth.lerp(gold, event.getRed(), 1f));
                event.setGreen(Mth.lerp(gold, event.getGreen(), 0.8f));
                event.setBlue(Mth.lerp(gold, event.getBlue(), 0.45f));
            }
        });
        NeoForge.EVENT_BUS.addListener((ViewportEvent.ComputeCameraAngles event) -> {
            if (shake <= 0) return;
            float strength = shake * 0.2f * Minecraft.getInstance().options.screenEffectScale().get().floatValue();
            float t = (float) (age + event.getPartialTick());
            event.setPitch(event.getPitch() + Mth.sin(t * 5.7f) * strength);
            event.setRoll(event.getRoll() + Mth.sin(t * 4.1f) * strength);
        });
    }

    private static void clear() {
        sky = null;
        BOLTS.clear();
        storm = dawn = 0;
        shake = 0;
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused()) return;
        if (mc.level != world) clear();
        world = mc.level;
        age++;
        if (shake > 0) shake--;
        if (dawn > 0) dawn--;
        // the storm gathers over a second and a half, and only for those under it
        boolean under = sky != null && mc.player != null
                && mc.player.position().distanceToSqr(sky.x(), sky.y(), sky.z()) < 48 * 48;
        storm = Mth.clamp(storm + (under ? 1 / 30f : -1 / 30f), 0, 1);
        BOLTS.removeIf(fx -> {
            if (++fx.age == fx.mark.windup()) shake = Math.max(shake, fx.mark.last() ? 16 : 5);
            return fx.age > fx.mark.windup() + (fx.mark.last() || fx.mark.ring() ? 20 : STRIKE);
        });
    }

    // ---- drawing ----

    private static void render(RenderLevelStageEvent event) {
        boolean behind = event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY;
        if (!behind && event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER) return;
        if (behind ? storm <= 0 && dawn <= 0 : sky == null && BOLTS.isEmpty()) return;
        Vec3 camera = event.getCamera().getPosition();
        var stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        stack.identity();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        Matrix4f matrix = new Matrix4f(event.getModelViewMatrix());
        BufferBuilder quads = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        if (behind) {
            RenderSystem.disableDepthTest();
            if (storm > 0) dome(quads, matrix, 0x140a24, (int) (235 * storm), 0x2a1446, (int) (210 * storm));
            else dome(quads, matrix, 0xffd27a, (int) (200 * dawn / DAWN), 0xfff1c8, (int) (150 * dawn / DAWN));
        } else {
            RenderSystem.enableDepthTest();
            if (sky != null) {
                Vec3 centre = new Vec3(sky.x(), sky.y(), sky.z()).subtract(camera);
                bagua(quads, matrix, centre.add(0, 0.05, 0));
                vortex(quads, matrix, centre.add(0, 34, 0));
            }
            for (Fx fx : BOLTS) bolt(quads, matrix, fx, camera);
        }
        MeshData mesh = quads.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        stack.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    private static void vertex(BufferBuilder b, Matrix4f m, double x, double y, double z, int rgb, int alpha) {
        b.addVertex(m, (float) x, (float) y, (float) z).setColor(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255,
                Mth.clamp(alpha, 0, 255));
    }

    /** A lid and walls around the eye, painted over the real sky. */
    private static void dome(BufferBuilder b, Matrix4f m, int top, int topAlpha, int low, int lowAlpha) {
        for (int i = 0; i < 16; i++) {
            double a = i * Math.PI / 8, c = (i + 1) * Math.PI / 8;
            double x1 = Math.cos(a) * 90, z1 = Math.sin(a) * 90, x2 = Math.cos(c) * 90, z2 = Math.sin(c) * 90;
            vertex(b, m, 0, 60, 0, top, topAlpha);
            vertex(b, m, 0, 60, 0, top, topAlpha);
            vertex(b, m, x2, 22, z2, top, topAlpha);
            vertex(b, m, x1, 22, z1, top, topAlpha);
            vertex(b, m, x1, 22, z1, top, topAlpha);
            vertex(b, m, x2, 22, z2, top, topAlpha);
            vertex(b, m, x2, -8, z2, low, lowAlpha);
            vertex(b, m, x1, -8, z1, low, lowAlpha);
        }
    }

    /** A flat band between two radii, over part of a turn. */
    private static void band(BufferBuilder b, Matrix4f m, Vec3 at, double inner, double outer, double from, double to,
            int rgb, int alpha) {
        int steps = Math.max(2, (int) (Math.abs(to - from) * outer / 1.5));
        for (int i = 0; i < steps; i++) {
            double a = from + (to - from) * i / steps, c = from + (to - from) * (i + 1) / steps;
            vertex(b, m, at.x + Math.cos(a) * inner, at.y, at.z + Math.sin(a) * inner, rgb, alpha);
            vertex(b, m, at.x + Math.cos(a) * outer, at.y, at.z + Math.sin(a) * outer, rgb, alpha);
            vertex(b, m, at.x + Math.cos(c) * outer, at.y, at.z + Math.sin(c) * outer, rgb, alpha);
            vertex(b, m, at.x + Math.cos(c) * inner, at.y, at.z + Math.sin(c) * inner, rgb, alpha);
        }
    }

    private static void bagua(BufferBuilder b, Matrix4f m, Vec3 at) {
        double r = Tribulation.RING;
        band(b, m, at, r - 0.15, r + 0.15, 0, Math.PI * 2, 0xc8a8ff, 150);
        band(b, m, at, r - 2.6, r - 2.5, 0, Math.PI * 2, 0xc8a8ff, 80);
        // eight trigrams, three lines each, whole or broken
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            for (int line = 0; line < 3; line++) {
                double out = r - 2 + line * 0.55, half = 1.6 / out;
                if ((7 - i & 1 << line) != 0) {
                    band(b, m, at, out, out + 0.22, a - half, a + half, 0xe8d8ff, 130);
                } else {
                    band(b, m, at, out, out + 0.22, a - half, a - half * 0.2, 0xe8d8ff, 130);
                    band(b, m, at, out, out + 0.22, a + half * 0.2, a + half, 0xe8d8ff, 130);
                }
            }
        }
    }

    /** Broken rings of cloud turning against one another; they flare white for the last bolt. */
    private static void vortex(BufferBuilder b, Matrix4f m, Vec3 at) {
        float flare = 0;
        for (Fx fx : BOLTS) {
            if (fx.mark.last() && fx.age < fx.mark.windup()) flare = fx.age / (float) fx.mark.windup();
        }
        if (Minecraft.getInstance().options.hideLightningFlash().get()) flare *= 0.3f;
        for (int ring = 0; ring < 6; ring++) {
            double inner = 3 + ring * 5, turn = age * 0.02 * (ring % 2 == 0 ? 1 : -1) / (1 + ring * 0.3);
            int rgb = mix(ring % 2 == 0 ? 0x2b1a4a : 0x17102a, 0xf4f0ff, flare * (1 - ring / 8f));
            for (int arc = 0; arc < 4; arc++) {
                double from = turn + arc * Math.PI / 2 + ring;
                band(b, m, at.add(0, ring * 0.7, 0), inner, inner + 3.2, from, from + 1.25, rgb, (int) (170 * storm));
            }
        }
    }

    private static int mix(int a, int b, float t) {
        int red = (int) Mth.lerp(t, a >> 16 & 255, b >> 16 & 255), green = (int) Mth.lerp(t, a >> 8 & 255, b >> 8 & 255),
                blue = (int) Mth.lerp(t, a & 255, b & 255);
        return red << 16 | green << 8 | blue;
    }

    private static void bolt(BufferBuilder b, Matrix4f m, Fx fx, Vec3 camera) {
        Tribulation.Mark mark = fx.mark;
        Vec3 at = new Vec3(mark.x(), mark.y(), mark.z()).subtract(camera).add(0, 0.08, 0);
        int rgb = mark.last() ? 0xffd86a : 0xb98cff;
        double r = mark.radius();
        if (fx.age < mark.windup()) {
            float done = fx.age / (float) mark.windup();
            band(b, m, at, r - 0.12, r, 0, Math.PI * 2, rgb, 220);
            band(b, m, at, 0, r * done, 0, Math.PI * 2, rgb, 60);
            if (mark.last()) {
                // seals tightening toward the one beneath
                for (int i = 1; i <= 3; i++) {
                    double size = r + (1 - done) * i * 3;
                    band(b, m, at, size - 0.1, size, age * 0.1 * i, age * 0.1 * i + 5, 0xfff0b0, 200);
                }
            }
            return;
        }
        int since = fx.age - mark.windup();
        if (mark.ring()) {
            double reach = 1 + since * 0.45;
            band(b, m, at.add(0, 0.2, 0), reach - 0.35, reach, 0, Math.PI * 2, 0xd8c0ff, 220 - since * 10);
        }
        if (mark.last()) {
            double reach = since * 0.6;
            for (int k = 0; k < 4; k++) {
                double lift = k / 4.0 * Math.PI / 2;
                band(b, m, at.add(0, Math.sin(lift) * reach, 0), Math.cos(lift) * reach - 0.3, Math.cos(lift) * reach,
                        0, Math.PI * 2, 0xfff4d0, 200 - since * 10);
            }
        }
        if (since > STRIKE) return;
        int alpha = 255 - since * 25;
        double thick = mark.last() ? 1.4 : 0.35;
        pillar(b, m, at, new Random(fx.seed + since / 2), thick * 2.6, rgb, alpha / 3);
        pillar(b, m, at, new Random(fx.seed + since / 2), thick, 0xffffff, alpha);
    }

    /** A jagged column from the clouds, two crossed ribbons thick. */
    private static void pillar(BufferBuilder b, Matrix4f m, Vec3 at, Random random, double thick, int rgb, int alpha) {
        double x = 0, z = 0;
        for (int i = 0; i < 12; i++) {
            double y = i * 3, nx = (random.nextDouble() - 0.5) * 2.4, nz = (random.nextDouble() - 0.5) * 2.4;
            for (int side = 0; side < 2; side++) {
                double dx = side == 0 ? thick / 2 : 0, dz = side == 0 ? 0 : thick / 2;
                vertex(b, m, at.x + x - dx, at.y + y, at.z + z - dz, rgb, alpha);
                vertex(b, m, at.x + x + dx, at.y + y, at.z + z + dz, rgb, alpha);
                vertex(b, m, at.x + nx + dx, at.y + y + 3, at.z + nz + dz, rgb, alpha);
                vertex(b, m, at.x + nx - dx, at.y + y + 3, at.z + nz - dz, rgb, alpha);
            }
            x = nx;
            z = nz;
        }
    }
}
