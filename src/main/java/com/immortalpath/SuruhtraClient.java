package com.immortalpath;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static com.immortalpath.ThunderLordClient.argb;
import static com.immortalpath.ThunderLordClient.beam;
import static com.immortalpath.ThunderLordClient.flush;
import static com.immortalpath.ThunderLordClient.jagged;
import static com.immortalpath.ThunderLordClient.polar;
import static com.immortalpath.ThunderLordClient.quad;
import static com.immortalpath.ThunderLordClient.ring;
import static com.immortalpath.ThunderLordClient.sphere;

/** Suruhtra's fire: the shapes of his blows, the ash storm of his second life, the shake, the flash and the bars. */
class SuruhtraClient {
    private static final int MAGMA = 0xc8261a, ORANGE = 0xff7a14, GOLD = 0xffb63a, WHITE = 0xfff0c0,
            OBSIDIAN = 0x1c1418, ASH = 0x3a3234;
    private static final int MAX_EFFECTS = 96;

    private static final class Fx {
        final Suruhtra.Effect e;
        final Suruhtra.Fx kind;
        final int life;
        int age;

        Fx(Suruhtra.Effect e, Suruhtra.Fx kind) {
            this.e = e;
            this.kind = kind;
            life = Mth.clamp(e.ticks(), 1, 200);
        }
    }

    private static final List<Fx> EFFECTS = new ArrayList<>();
    private static final List<Suruhtra> BOSSES = new ArrayList<>();
    private static ClientLevel world;
    private static float storm, dim;
    private static int shake, flash;

    // ---- hearing from the server ----

    static void accept(Suruhtra.Effect e) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || e.kind() < 0 || e.kind() >= Suruhtra.Fx.values().length) return;
        refresh(level);
        Suruhtra.Fx kind = Suruhtra.Fx.values()[e.kind()];
        var player = Minecraft.getInstance().player;
        boolean near = player != null && player.position().distanceToSqr(e.at()) < 40 * 40;
        if (kind == Suruhtra.Fx.CLEAR) {
            EFFECTS.removeIf(fx -> fx.e.source() == e.source());
            return;
        }
        if (kind == Suruhtra.Fx.FLASH) {
            if (near) flash = Math.min(4, Math.max(1, e.ticks()));
            return;
        }
        if (near) {
            if (kind == Suruhtra.Fx.DOME) shake = 16;
            else if (kind == Suruhtra.Fx.FISSURE || kind == Suruhtra.Fx.PILLAR) shake = Math.max(shake, 10);
            else if (kind == Suruhtra.Fx.GEYSER || kind == Suruhtra.Fx.BURST) shake = Math.max(shake, 6);
        }
        if (EFFECTS.size() >= MAX_EFFECTS) EFFECTS.remove(0);
        EFFECTS.add(new Fx(e, kind));
    }

    /** Nothing carries over into another world or dimension. */
    private static void refresh(ClientLevel level) {
        if (level == world) return;
        world = level;
        clear();
    }

    private static void clear() {
        EFFECTS.clear();
        BOSSES.clear();
        storm = dim = 0;
        shake = flash = 0;
    }

    private static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            world = null;
            clear();
            return;
        }
        refresh(mc.level);
        if (mc.isPaused() || mc.player == null) return;
        if (shake > 0) shake--;
        if (flash > 0) flash--;
        BOSSES.clear();
        float wanted = 0, dark = 0;
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof Suruhtra boss) || !boss.isAlive()) continue;
            BOSSES.add(boss);
            double distance = mc.player.distanceTo(boss);
            float near = (float) Mth.clamp((48 - distance) / 6, 0, 1);
            float t = boss.tickCount - boss.poseBegan;
            // the sky turns once the sword is in the ground
            boolean raging = boss.phase() == 2 && (boss.shown() != Suruhtra.Attack.TRANSITION || t > 24);
            if (raging) wanted = Math.max(wanted, near);
            if (boss.shown() == Suruhtra.Attack.ECHO && t < 30) dark = Math.max(dark, near * Math.min(1, t / 20));
        }
        storm += Mth.clamp(wanted - storm, -0.04f, 0.04f);
        dim += Mth.clamp(dark - dim, -0.12f, 0.06f);
        // a boss that has gone takes his fire with him
        EFFECTS.removeIf(fx -> {
            Entity source = mc.level.getEntity(fx.e.source());
            return ++fx.age >= fx.life || source == null || source instanceof Suruhtra s && !s.isAlive();
        });
    }

    // ---- drawing ----

    private static void render(RenderLevelStageEvent event) {
        boolean sky = event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY;
        if (!sky && event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER) return;
        if (sky ? storm <= 0 : EFFECTS.isEmpty() && BOSSES.isEmpty()) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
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

        if (sky) {
            RenderSystem.disableDepthTest();
            flush(sky(matrix));
            RenderSystem.enableDepthTest();
        } else {
            RenderSystem.enableDepthTest();
            try (ByteBufferBuilder store = new ByteBufferBuilder(1 << 18)) {
                BufferBuilder solid = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
                BufferBuilder glow = new BufferBuilder(store, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
                for (Suruhtra boss : BOSSES) haze(glow, matrix, boss, camera, partial);
                for (Fx fx : EFFECTS) draw(solid, glow, matrix, fx, camera, partial);
                flush(solid);
                flush(glow);
            }
        }

        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        stack.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    /** A flame: a tongue of two crossed tapering sheets. */
    private static void flame(BufferBuilder b, Matrix4f m, Vec3 foot, double width, double height, double lean, int low, int high) {
        Vec3 tip = foot.add(Math.sin(lean) * height * 0.25, height, Math.cos(lean * 1.7) * height * 0.2);
        for (Vec3 side : new Vec3[]{new Vec3(width / 2, 0, 0), new Vec3(0, 0, width / 2)}) {
            quad(b, m, foot.subtract(side), foot.add(side), tip, tip, low, high);
        }
    }

    /** Embers and heat rising off his body. */
    private static void haze(BufferBuilder glow, Matrix4f m, Suruhtra boss, Vec3 camera, float partial) {
        Vec3 feet = boss.getPosition(partial).subtract(camera);
        float time = boss.tickCount + partial;
        int count = boss.phase() == 2 ? 26 : 14;
        for (int i = 0; i < count; i++) {
            double life = (time * 0.018 + i * 0.618) % 1, a = i * 2.4 + time * 0.01;
            double r = (0.5 + (i % 4) * 0.18 + life * 0.3) * Suruhtra.SCALE;
            Vec3 at = polar(feet, a, r, (0.5 + life * 3.2) * Suruhtra.SCALE);
            double s = 0.09 * (1 - life);
            beam(glow, m, at, at.add(Math.sin(time * 0.1 + i) * 0.04, 0.25 + life * 0.3, 0), s,
                    argb(i % 3 == 0 ? WHITE : ORANGE, (float) (1 - life)), argb(MAGMA, 0));
        }
    }

    private static void draw(BufferBuilder solid, BufferBuilder glow, Matrix4f m, Fx fx, Vec3 camera, float partial) {
        Suruhtra.Effect e = fx.e;
        float t = fx.age + partial;
        float frac = Mth.clamp(t / fx.life, 0, 1), fade = 1 - frac;
        Vec3 at = e.at().subtract(camera);
        Vec3 way = e.way().multiply(1, 0, 1).normalize();
        if (way.lengthSqr() < 0.5) way = new Vec3(0, 0, 1);
        Vec3 side = new Vec3(-way.z, 0, way.x);
        double facing = Math.atan2(way.z, way.x);
        double size = e.size();
        Random random = new Random(e.source() * 31L + fx.kind.ordinal() * 7L + Double.hashCode(e.at().x));
        switch (fx.kind) {
            case TRENCH -> {
                // a molten furrow ploughed behind him as the blade drags
                double run = Math.min(size, t * size / 12);
                Vec3 start = at.add(side.scale(-2.2)).add(way.scale(1)).add(0, 0.06, 0);
                Vec3 end = start.subtract(way.scale(run));
                beam(solid, m, start, end, 0.85, argb(OBSIDIAN, fade), argb(OBSIDIAN, 0));
                jagged(glow, m, start.add(0, 0.03, 0), end.add(0, 0.03, 0), 12, 0.55, 0.22, argb(GOLD, fade), e.source());
                for (int i = 0; i < 16; i++) {
                    double u = random.nextDouble(), up = (t * 0.09 + random.nextDouble()) % 1;
                    Vec3 p = start.lerp(end, u).add((random.nextDouble() - 0.5) * 0.5, up * 0.9, (random.nextDouble() - 0.5) * 0.5);
                    beam(glow, m, p, p.add(0, 0.35, 0), 0.1, argb(WHITE, fade), argb(ORANGE, 0));
                }
            }
            case ARC -> {
                // the whole front, swept from his left to his right
                double swept = Math.min(1, t / 3);
                int steps = 30;
                for (int i = 0; i < steps * swept; i++) {
                    double u = i / (double) steps, v = (i + 1) / (double) steps;
                    double a = facing - Math.PI / 2 + Math.PI * u, c = facing - Math.PI / 2 + Math.PI * v;
                    double ya = 1.7 + Math.sin(u * Math.PI * 2) * 0.7, yc = 1.7 + Math.sin(v * Math.PI * 2) * 0.7;
                    float strength = fade * (float) (0.35 + 0.65 * u / Math.max(0.05, swept));
                    double reach = size * (0.9 + frac * 0.2);
                    quad(solid, m, polar(at, a, reach * 0.5, ya), polar(at, c, reach * 0.5, yc), polar(at, c, reach * 0.85, yc),
                            polar(at, a, reach * 0.85, ya), argb(MAGMA, 0), argb(ORANGE, strength * 0.9f));
                    quad(glow, m, polar(at, a, reach * 0.85, ya), polar(at, c, reach * 0.85, yc), polar(at, c, reach, yc),
                            polar(at, a, reach, ya), argb(ORANGE, strength), argb(WHITE, strength));
                    if (i % 3 == 0) flame(glow, m, polar(at, a, reach, ya), 0.8, 1.9 * fade, a, argb(GOLD, strength), argb(MAGMA, 0));
                }
            }
            case EMBERS -> {
                double r = Math.min(size, 6 + t * 0.5);
                for (int i = 0; i <= 24; i++) {
                    double a = facing - Math.PI / 2 + Math.PI * i / 24;
                    flame(glow, m, polar(at, a, r, 0.02), 1.0, 0.9 + (i % 3) * 0.3, a + t, argb(GOLD, fade), argb(MAGMA, 0));
                }
            }
            case HEAT -> {
                // rings closing on the ground that is about to burst
                ring(solid, m, at, 0, size, 0.04, argb(MAGMA, 0.5f * frac), argb(MAGMA, 0.12f));
                for (int i = 0; i < 2; i++) {
                    double k = (t / 9.0 + i * 0.5) % 1;
                    double r = size * (1.6 - k * 1.5);
                    ring(glow, m, at, Math.max(0, r - 0.16), r, 0.07 + i * 0.01, argb(GOLD, (float) k), argb(MAGMA, (float) k * 0.4f));
                }
            }
            case FISSURE -> {
                double front = Math.min(size, t * 1.6);
                Vec3 end = at.add(way.scale(front));
                beam(solid, m, at.add(0, 0.05, 0), end.add(0, 0.05, 0), 2.0, argb(OBSIDIAN, fade), argb(OBSIDIAN, fade));
                jagged(glow, m, at.add(0, 0.1, 0), end.add(0, 0.1, 0), 16, 1.1, 0.35, argb(GOLD, fade), e.source());
                for (double d = 3; d <= front; d += 2.6) {
                    float born = (float) (t - d / 1.6);
                    float rise = Mth.clamp(born / 3, 0, 1) * (1 - Mth.clamp((born - 8) / 10, 0, 1));
                    Vec3 foot = at.add(way.scale(d));
                    sphere(solid, m, foot, 1.1, 0, Math.PI / 2, argb(OBSIDIAN, fade), argb(MAGMA, fade));
                    for (int i = 0; i < 5; i++) {
                        double a = i * 1.26 + d;
                        flame(glow, m, polar(foot, a, 0.5, 0), 1.2, (3 + (i % 3) * 1.2) * rise, a, argb(WHITE, rise), argb(MAGMA, 0));
                    }
                }
            }
            case SHOCK -> {
                double r = size * Math.min(1, (e.extra() == 1 ? frac * 2 : frac));
                if (size >= 16) r = 10 + t * 0.4;
                ring(glow, m, at, Math.max(0, r - 0.45), r, 0.12, argb(MAGMA, 0), argb(GOLD, fade));
                int steps = 40;
                for (int i = 0; i < steps; i++) {
                    double a = Math.PI * 2 * i / steps, c = Math.PI * 2 * (i + 1) / steps;
                    quad(solid, m, polar(at, a, r, 0), polar(at, c, r, 0), polar(at, c, r, 0.55 * fade), polar(at, a, r, 0.55 * fade),
                            argb(ORANGE, 0.8f * fade), argb(MAGMA, 0));
                }
            }
            case WALL -> {
                float rise = Mth.clamp(t / 4, 0, 1) * (1 - Mth.clamp((t - fx.life + 8) / 8, 0, 1));
                for (int i = 0; i < 11; i++) {
                    double a = facing - 1.05 + i * 0.21, c = a + 0.2;
                    double high = (1.7 + (i % 3) * 0.45) * rise * (size / 3.5);
                    Vec3 p = polar(at, a, size, 0), q = polar(at, c, size, 0);
                    Vec3 peak = polar(at, a + 0.1, size, high + 0.35 * rise);
                    quad(solid, m, p, q, polar(at, c, size, high), polar(at, a, size, high), argb(MAGMA, 1), argb(OBSIDIAN, 1));
                    quad(solid, m, polar(at, a, size, high), polar(at, c, size, high), peak, peak, argb(OBSIDIAN, 1), argb(OBSIDIAN, 1));
                    jagged(glow, m, p, polar(at, a, size, high), 4, 0.3, 0.09, argb(GOLD, rise), i);
                    jagged(glow, m, polar(at, a, size, high * 0.4), polar(at, c, size, high * 0.6), 3, 0.2, 0.06, argb(ORANGE, rise), i + 40);
                }
            }
            case FLARE -> {
                for (int i = 0; i < 14; i++) {
                    double a = i * Math.PI / 7 + t * 0.2;
                    boolean his = size > 5;
                    flame(glow, m, polar(at, a, his ? 1.8 : 0.7, 0.2 + (i % 4) * (his ? 1.5 : 0.45)), his ? 1.0 : 0.4,
                            (his ? 2.6 : 1.1) * frac, a, argb(WHITE, frac), argb(ORANGE, 0));
                }
                // where the ring will reach
                ring(solid, m, at, size - 0.15, size, 0.06, argb(MAGMA, 0.3f + 0.6f * frac), argb(GOLD, 0.6f * frac));
            }
            case BURST -> {
                for (int i = 0; i < 18; i++) {
                    Vec3 out = new Vec3(random.nextDouble() - 0.5, random.nextDouble() * 0.6, random.nextDouble() - 0.5).normalize();
                    Vec3 from = at.add(0, 1, 0).add(out.scale(size * 0.2 + frac * size * 0.4));
                    beam(glow, m, from, from.add(out.scale(size * 0.45 * fade)), 0.18 * fade, argb(WHITE, fade), argb(ORANGE, 0));
                }
            }
            case PILLAR -> {
                float grow = Mth.clamp(t / 6, 0, 1), alpha = Mth.clamp((fx.life - t) / 12, 0, 1);
                double high = 22 * grow;
                int steps = 20;
                for (int layer = 0; layer < 3; layer++) {
                    double r = size * (0.45 + layer * 0.35);
                    for (int i = 0; i < steps; i++) {
                        double a = Math.PI * 2 * i / steps + t * (0.2 - layer * 0.07), c = a + Math.PI * 2 / steps;
                        int low = layer == 0 ? argb(WHITE, alpha * 0.85f) : layer == 1 ? argb(ORANGE, alpha * 0.55f) : argb(ASH, alpha * 0.55f);
                        BufferBuilder into = layer == 0 ? glow : solid;
                        quad(into, m, polar(at, a, r, 0), polar(at, c, r, 0), polar(at, c, r * 1.5, high), polar(at, a, r * 1.5, high),
                                low, argb(layer == 2 ? ASH : MAGMA, 0));
                    }
                }
                for (int i = 0; i < 18; i++) {
                    double up = (t * 0.04 + i / 18.0) % 1;
                    Vec3 p = polar(at, i * 2.4 + t * 0.05, size * (0.9 + up), up * high * 0.8);
                    sphere(solid, m, p, 0.45 + up * 0.8, 0, Math.PI, argb(ASH, alpha * 0.45f), argb(OBSIDIAN, alpha * 0.25f));
                }
            }
            case CRESCENT -> {
                double run = t * (size > 20 ? 1.5 : 1.0);
                if (run > size) return;
                Vec3 centre = at.add(way.scale(run));
                double tilt = e.extra() == 1 ? 0.7 : 0.12;
                Vec3 up = new Vec3(0, Math.cos(tilt), 0).add(side.scale(Math.sin(tilt)));
                float alpha = (float) Mth.clamp((size - run) / 4, 0, 1);
                double grand = size > 20 ? 2 : 1;
                Vec3 lastOuter = null, lastInner = null;
                for (int i = 0; i <= 14; i++) {
                    double u = i / 14.0, bend = Math.sin(u * Math.PI);
                    Vec3 outer = centre.add(up.scale(u * 3.2 * grand)).add(way.scale(bend * 1.1 * grand));
                    Vec3 inner = centre.add(up.scale(u * 3.2 * grand)).add(way.scale(-bend * 0.1 * grand));
                    if (lastOuter != null) {
                        quad(glow, m, lastInner, inner, outer, lastOuter, argb(ORANGE, 0.1f * alpha), argb(WHITE, alpha));
                        beam(solid, m, lastInner, inner, 0.3, argb(MAGMA, alpha), argb(MAGMA, alpha));
                        flame(glow, m, outer.subtract(way.scale(0.4)), 0.35 * grand, 0.7 * grand, i + t, argb(GOLD, alpha * 0.8f), argb(MAGMA, 0));
                    }
                    lastOuter = outer;
                    lastInner = inner;
                }
                beam(solid, m, centre.add(0, 0.08, 0), centre.subtract(way.scale(Math.min(run, 4))).add(0, 0.08, 0), 0.5,
                        argb(ORANGE, alpha * 0.7f), argb(MAGMA, 0));
            }
            case SCORCH -> {
                double run = Math.min(size, t * 1.5);
                float alpha = Mth.clamp((fx.life - t) / 30, 0, 1);
                Vec3 end = at.add(way.scale(run));
                beam(solid, m, at.add(0, 0.03, 0), end.add(0, 0.03, 0), 0.5, argb(OBSIDIAN, 0.85f * alpha), argb(OBSIDIAN, 0.85f * alpha));
                float hot = Mth.clamp(1 - t / 60, 0, 1);
                jagged(glow, m, at.add(0, 0.07, 0), end.add(0, 0.07, 0), 20, 0.2, 0.05, argb(ORANGE, alpha * hot), e.source() + 5);
            }
            case RETICLE -> {
                ring(solid, m, at, size - 0.2, size, 0.06, argb(MAGMA, 0.95f), argb(GOLD, 0.9f));
                double r = size * (1 - frac);
                ring(glow, m, at, Math.max(0, r - 0.12), r, 0.08, argb(WHITE, 0.9f), argb(ORANGE, 0.5f));
                for (int i = 0; i < 4; i++) {
                    double a = i * Math.PI / 2 + t * 0.12;
                    beam(glow, m, polar(at, a, size * 0.65, 0.1), polar(at, a, size * 1.3, 0.1), 0.14, argb(GOLD, 0.9f), argb(MAGMA, 0.2f));
                }
            }
            case GEYSER -> {
                float grow = Mth.clamp(t / 3, 0, 1);
                for (int i = 0; i < 12; i++) {
                    double a = i * Math.PI / 6;
                    double high = (3.5 + (i % 4) * 0.8) * grow * (0.4 + 0.6 * fade);
                    flame(solid, m, polar(at, a, 0.6, 0), 1.0, high * 0.8, a + t * 0.3, argb(ORANGE, fade), argb(MAGMA, 0));
                    flame(glow, m, polar(at, a, 0.25, 0), 0.5, high, a + t * 0.4, argb(WHITE, fade), argb(ORANGE, 0));
                }
                ring(glow, m, at, frac * 3, frac * 3 + 0.3, 0.1, argb(GOLD, fade), argb(MAGMA, 0));
                // shards of obsidian thrown up and falling back
                for (int i = 0; i < 10; i++) {
                    double a = random.nextDouble() * Math.PI * 2, speed = 0.1 + random.nextDouble() * 0.12;
                    double lift = 0.35 + random.nextDouble() * 0.25;
                    Vec3 p = polar(at, a, speed * t, Math.max(0, lift * t - 0.035 * t * t));
                    sphere(solid, m, p, 0.11, 0, Math.PI, argb(OBSIDIAN, fade), argb(MAGMA, fade));
                }
            }
            case PHANTOM -> {
                float alpha = Math.min(1, t / 10) * Mth.clamp((fx.life - t) / 6, 0, 1);
                for (int i = 0; i < 30; i++) {
                    double k = 1 - (t * 0.035 + i / 30.0) % 1;
                    double a = i * 2.4;
                    Vec3 p = polar(at, a, 0.4 + k * size * 0.7, 7 + k * 7 * Math.sin(i));
                    beam(glow, m, p, p.add(at.add(0, 8, 0).subtract(p).scale(0.18)), 0.18, argb(GOLD, alpha * 0.4f), argb(WHITE, alpha));
                }
                // where the blade will fall
                Vec3 far = at.add(way.scale(18));
                for (int edge = -1; edge <= 1; edge += 2) {
                    beam(solid, m, at.add(side.scale(edge * 3)).add(0, 0.08, 0), far.add(side.scale(edge * 3)).add(0, 0.08, 0), 0.2,
                            argb(GOLD, alpha), argb(GOLD, alpha));
                }
                ring(solid, m, at.add(way.scale(9)), 9.75, 10, 0.07, argb(MAGMA, alpha), argb(GOLD, alpha));
            }
            case DOME -> {
                double r = size * Math.min(1, 0.25 + t / 6);
                float alpha = Mth.clamp((fx.life - t) / 14, 0, 1);
                sphere(solid, m, at, r, 0, Math.PI / 2, argb(ORANGE, 0.45f * alpha), argb(MAGMA, 0.7f * alpha));
                sphere(glow, m, at, r * 0.7, 0, Math.PI / 2, argb(WHITE, 0.6f * alpha), argb(GOLD, 0.35f * alpha));
                for (int i = 0; i < 28; i++) {
                    double a = i * Math.PI / 14;
                    flame(glow, m, polar(at, a, r, 0), 1.1, (1.5 + (i % 3)) * alpha, a, argb(GOLD, alpha), argb(MAGMA, 0));
                    jagged(glow, m, polar(at, a, 0.6, 0.1), polar(at, a + 0.1, r * 1.5, 0.1), 6, 0.6, 0.12, argb(ORANGE, alpha), i);
                }
            }
            case DUST -> {
                for (int i = 0; i < 9; i++) {
                    double a = random.nextDouble() * Math.PI * 2;
                    sphere(solid, m, polar(at, a, 0.4 + frac * size, 0.3 + random.nextDouble() * 0.4 + frac * 0.6),
                            0.3 + frac * 0.4, 0, Math.PI, argb(ASH, 0.55f * fade), argb(OBSIDIAN, 0.3f * fade));
                }
            }
            default -> {}
        }
    }

    /** A choking crimson sky, banks of ash rolling across it and fire going off far away. */
    private static BufferBuilder sky(Matrix4f m) {
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        sphere(b, m, Vec3.ZERO, 40, 0, Math.PI, argb(0x2a0c0a, storm * 0.97f), argb(0xb04018, storm * 0.92f));
        float time = (System.currentTimeMillis() % 600000) / 1000f;
        Random random = new Random(23);
        for (int i = 0; i < 80; i++) {
            double around = random.nextDouble() * Math.PI * 2 + time * (0.01 + random.nextDouble() * 0.025);
            double down = 0.2 + random.nextDouble() * 1.3, spread = 0.1 + random.nextDouble() * 0.18;
            puff(b, m, 36, down, around, spread, argb(i % 3 == 0 ? 0x4a2a26 : 0x241a1c, storm * 0.6f));
        }
        if (!Minecraft.getInstance().options.hideLightningFlash().get()) {
            // two volcanoes beyond the horizon, each on its own slow clock
            for (int i = 0; i < 2; i++) {
                float cycle = (time + i * 2.3f) % (4.3f + i * 1.7f);
                if (cycle > 0.5f) continue;
                puff(b, m, 34, 1.42, 1.3 + i * 2.6, 0.3, argb(GOLD, storm * (0.5f - cycle) * 1.6f));
            }
        }
        return b;
    }

    /** A soft eight-sided patch on the sky, fading to nothing at its rim. */
    private static void puff(BufferBuilder b, Matrix4f m, double radius, double down, double around, double size, int heart) {
        Vec3 c = ThunderLordClient.onSphere(Vec3.ZERO, radius, down, around);
        Vec3 u = ThunderLordClient.onSphere(Vec3.ZERO, radius, down, around + size * 1.6).subtract(c);
        Vec3 v = ThunderLordClient.onSphere(Vec3.ZERO, radius, down + size * 0.7, around).subtract(c);
        Vec3[] rim = {c.add(u), c.add(u.scale(0.7)).add(v.scale(0.7)), c.add(v), c.subtract(u.scale(0.7)).add(v.scale(0.7)),
                c.subtract(u), c.subtract(u.scale(0.7)).subtract(v.scale(0.7)), c.subtract(v), c.add(u.scale(0.7)).subtract(v.scale(0.7))};
        for (int side = 0; side < 8; side++) {
            quad(b, m, c, c, rim[side], rim[(side + 1) % 8], heart, heart & 0xffffff);
        }
    }

    // ---- bars and flash ----

    /** His two bars: crimson and burning, the second far fiercer. */
    private static void bar(CustomizeGuiOverlayEvent.BossEventProgress event) {
        if (!(event.getBossEvent().getName().getContents() instanceof TranslatableContents name)
                || !name.getKey().startsWith("bossbar.immortalpath.suruhtra_")) return;
        event.setCanceled(true);
        event.setIncrement(32);
        boolean second = name.getKey().endsWith("2");
        GuiGraphics g = event.getGuiGraphics();
        int x = event.getX(), y = event.getY() + 8, width = 182;
        int filled = (int) (width * Mth.clamp(event.getBossEvent().getProgress(), 0, 1));
        float time = (System.currentTimeMillis() % 600000) / 1000f;
        g.fill(x - 3, y - 3, x + width + 3, y + 9, 0xFF5A0814);
        g.fill(x - 1, y - 1, x + width + 1, y + 7, 0xFF16060A);
        if (filled > 0) {
            g.fillGradient(x, y, x + filled, y + 6, second ? 0xFFFF2038 : 0xFFDC143C, second ? 0xFFA00018 : 0xFF6A0014);
            g.fill(x, y, x + filled, y + 1, second ? 0xFFFFC060 : 0xFFFF5060);
            // hot seams sliding along inside the crimson
            for (int i = 0; i < 5; i++) {
                int at = (int) ((time * (second ? 46 : 26) + i * 39) % width);
                if (at < filled) g.fill(x + at, y + 2, x + Math.min(filled, at + 7), y + 3, 0xB0FF7A30);
            }
            flames(g, x, y - 1, filled, time, second);
        }
        for (int end : new int[]{x - 6, x + width + 2}) g.fill(end, y - 1, end + 4, y + 7, second ? 0xFFFF8A30 : 0xFFDC143C);
        g.drawCenteredString(Minecraft.getInstance().font, event.getBossEvent().getName(), x + width / 2, y - 17,
                second ? 0xFFFFB070 : 0xFFFF5A64);
    }

    /** Tongues of fire licking up from the filled part of a bar, with embers breaking off them. */
    private static void flames(GuiGraphics g, int x, int base, int filled, float time, boolean second) {
        float speed = second ? 11 : 7;
        for (int i = 0; i < filled; i += 2) {
            float wave = Mth.sin(i * 0.37f + time * speed) * 0.5f + Mth.sin(i * 0.13f - time * speed * 0.6f) * 0.5f;
            int high = 2 + (int) ((second ? 6 : 4) * Math.abs(wave));
            int to = Math.min(x + filled, x + i + 2);
            g.fill(x + i, base - high, to, base - high * 2 / 3, 0x90DC143C);
            g.fill(x + i, base - high * 2 / 3, to, base - high / 3, 0xD0FF4A18);
            g.fill(x + i, base - high / 3, to, base, second ? 0xFFFFD860 : 0xFFFF9A24);
        }
        for (int i = 0; i < (second ? 16 : 9); i++) {
            float life = (time * (second ? 1.1f : 0.7f) + i * 0.618f) % 1;
            int at = x + (int) ((i * 47 + Mth.sin(time * 2 + i) * 3 + filled) % Math.max(1, filled));
            int up = base - 3 - (int) (life * 9);
            g.fill(at, up, at + 1, up + 1, (int) (255 * (1 - life)) << 24 | (i % 3 == 0 ? 0xFFD060 : 0xFF3820));
        }
    }

    private static void overlay(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui) return;
        // the light goes out of the day while the last stroke gathers
        if (dim > 0) g.fill(0, 0, g.guiWidth(), g.guiHeight(), argb(0x100404, dim * 0.4f));
        if (flash <= 0 || mc.options.hideLightningFlash().get()) return;
        float strength = mc.options.screenEffectScale().get().floatValue();
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), argb(0xffdca0, Math.min(1, flash / 3f) * 0.7f * strength));
    }

    static void register(IEventBus modBus) {
        modBus.addListener((RegisterGuiLayersEvent event) -> event.registerAboveAll(
                ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "suruhtra_flash"), (graphics, delta) -> overlay(graphics)));
        NeoForge.EVENT_BUS.addListener(SuruhtraClient::tick);
        NeoForge.EVENT_BUS.addListener(SuruhtraClient::render);
        NeoForge.EVENT_BUS.addListener(SuruhtraClient::bar);
        NeoForge.EVENT_BUS.addListener((ViewportEvent.ComputeCameraAngles event) -> {
            if (shake <= 0) return;
            float t = (float) (shake - event.getPartialTick());
            float strength = Math.max(0, t) * 0.18f * Minecraft.getInstance().options.screenEffectScale().get().floatValue();
            event.setPitch(event.getPitch() + Mth.sin(t * 5.7f) * strength);
            event.setRoll(event.getRoll() + Mth.sin(t * 4.1f) * strength);
        });
        NeoForge.EVENT_BUS.addListener((ViewportEvent.ComputeFogColor event) -> {
            if (storm <= 0 && dim <= 0) return;
            float dark = 1 - 0.7f * dim;
            event.setRed(Mth.lerp(storm, event.getRed(), 0.5f) * dark);
            event.setGreen(Mth.lerp(storm, event.getGreen(), 0.16f) * dark);
            event.setBlue(Mth.lerp(storm, event.getBlue(), 0.1f) * dark);
        });
    }
}
