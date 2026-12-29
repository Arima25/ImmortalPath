package com.immortalpath;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * The marks of the mortal realms: blade arcs, the five-element resonance, finisher shockwaves, the micro
 * impact frame, the breakthrough rings and the ink title. Everything is in {@link #EFFECTS}, capped.
 */
class ProgressionClient {
    private enum Kind { ARC, RESONANCE, SHOCKWAVE, ASCENT }

    private static final class Effect {
        final Kind kind;
        final Level level;
        final Vec3 at, forward;
        final int life, seed;
        int age;

        Effect(Kind kind, Level level, Vec3 at, Vec3 forward, int life, int seed) {
            this.kind = kind;
            this.level = level;
            this.at = at;
            this.forward = forward;
            this.life = life;
            this.seed = seed;
        }
    }

    private static final int SILVER = 0xE8F0FF, CRIMSON = 0xD0283C, GOLD = 0xFFC850, INK = 0x0A0810, CAP = 48;
    /** Wood, fire, earth, metal, water. */
    private static final int[] ELEMENTS = {0x60D870, 0xF06040, 0xD0A850, 0xE8F0FF, 0x50A8F0};
    private static final Vec3 UP = new Vec3(0, 1, 0), EAST = new Vec3(1, 0, 0), SOUTH = new Vec3(0, 0, 1);

    private static final List<Effect> EFFECTS = new ArrayList<>();
    private static int impact;
    private static RealmTier title;
    private static int titleAge;
    private static boolean flip;

    static void strike(Progression.Strike strike) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Entity player = mc.level.getEntity(strike.player()), target = mc.level.getEntity(strike.target());
        if (player == null || target == null) return;
        Vec3 forward = Vec3.directionFromRotation(0, player.getYRot());
        flip = !flip;
        add(new Effect(Kind.ARC, mc.level, player.position().add(0, 1.1, 0), forward, 6, flip ? 1 : -1));
        if (strike.tier() >= 2 && strike.heavy()) {
            add(new Effect(Kind.RESONANCE, mc.level, target.position().add(0, target.getBbHeight() * 0.5, 0), forward, 12, 0));
        }
        if (strike.tier() >= 3 && strike.finisher()) {
            add(new Effect(Kind.SHOCKWAVE, mc.level, target.position().add(0, 0.08, 0), forward, 12, 0));
            // two ticks: a tenth of a second
            if (player == mc.player) impact = 2;
        }
    }

    static void breakthrough(Progression.Breakthrough breakthrough) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Entity player = mc.level.getEntity(breakthrough.player());
        if (player == null) return;
        add(new Effect(Kind.ASCENT, mc.level, player.position().add(0, 0.1, 0), SOUTH, 40, breakthrough.realm()));
        if (player == mc.player) {
            title = RealmTier.of(breakthrough.realm());
            titleAge = 0;
        }
    }

    private static void add(Effect effect) {
        if (EFFECTS.size() >= CAP) EFFECTS.remove(0);
        EFFECTS.add(effect);
    }

    private static void clear() {
        EFFECTS.clear();
        title = null;
        impact = 0;
    }

    static void register(IEventBus modBus) {
        modBus.addListener((RegisterGuiLayersEvent event) -> event.registerAboveAll(
                ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "breakthrough"),
                (graphics, delta) -> overlay(graphics, delta.getGameTimeDeltaPartialTick(false))));
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) {
                clear();
                return;
            }
            if (mc.isPaused()) return;
            EFFECTS.removeIf(effect -> effect.level != mc.level || ++effect.age > effect.life);
            if (impact > 0) impact--;
            if (title != null && ++titleAge > 70) title = null;
        });
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> clear());
        NeoForge.EVENT_BUS.addListener(ProgressionClient::render);
    }

    /** The impact frame, and the realm's name brushed across the upper screen. */
    private static void overlay(GuiGraphics g, float partial) {
        Minecraft mc = Minecraft.getInstance();
        int width = g.guiWidth(), height = g.guiHeight();
        if (impact > 0 && !mc.options.hideLightningFlash().get()) g.fill(0, 0, width, height, 0x50FFFFFF);
        if (title == null || mc.options.hideGui) return;
        float t = titleAge + partial;
        float alpha = Mth.clamp(Math.min(t / 10f, (70 - t) / 20f), 0, 1);
        if (alpha <= 0.05f) return;
        int middle = width / 2, y = height / 4;
        Component name = Component.translatable("rank.immortalpath." + title.key);
        // a single ink stroke, swept in from the left with a ragged tail
        int half = Math.max(mc.font.width(name), mc.font.width(title.hanzi) * 2) / 2 + 24;
        int reach = (int) (half * 2 * Math.min(1, t / 12f));
        for (int row = 0; row < 40; row++) {
            int ragged = (int) (9 * Math.abs(Math.sin(row * 2.7)) + Math.abs(row - 20) / 2);
            int left = middle - half + ragged, right = Math.min(middle - half + reach, middle + half - ragged * 2);
            if (right > left) g.fill(left, y - 8 + row, right, y - 7 + row, argb(INK, alpha * (row < 3 || row > 36 ? 0.35f : 0.72f)));
        }
        g.pose().pushPose();
        g.pose().translate(middle, y - 2, 0);
        g.pose().scale(2, 2, 1);
        g.drawCenteredString(mc.font, title.hanzi, 0, 0, argb(0xF4EBD8, alpha));
        g.pose().popPose();
        g.drawCenteredString(mc.font, name, middle, y + 19, argb(GOLD, alpha));
    }

    private static int argb(int rgb, float alpha) {
        return ((int) (Mth.clamp(alpha, 0, 1) * 255) << 24) | rgb;
    }

    private static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER || EFFECTS.isEmpty()) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 camera = event.getCamera().getPosition();

        // vertices are given relative to the camera and turned here, so the shader's view matrix is the identity
        var stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        stack.identity();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        Matrix4f matrix = new Matrix4f(event.getModelViewMatrix());
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (Effect effect : EFFECTS) {
            float t = effect.age + partial, fade = Mth.clamp(1 - t / effect.life, 0, 1);
            Vec3 at = effect.at.subtract(camera);
            float out = 1 - fade * fade;
            switch (effect.kind) {
                case ARC -> {
                    // a crescent sweeping across the front, alternating sides
                    Vec3 lean = new Vec3(-effect.forward.z, 0, effect.forward.x).scale(effect.seed).add(0, 0.35, 0);
                    ring(buffer, matrix, at, effect.forward, lean, 1.7, 2.2, -1.2 + out * 0.5, 0.2 + out * 1.1,
                            argb(SILVER, 0), argb(SILVER, fade));
                }
                case RESONANCE -> {
                    for (int i = 0; i < 5; i++) {
                        double start = i * Mth.TWO_PI / 5 + t * 0.2;
                        double radius = 0.5 + out * 0.9;
                        ring(buffer, matrix, at, EAST, SOUTH, radius, radius + 0.16, start, start + 1.0,
                                argb(ELEMENTS[i], fade), argb(ELEMENTS[i], 0));
                        double spoke = start + 0.5;
                        Vec3 mote = at.add(Math.cos(spoke) * radius, 0.35 * Math.sin(t * 0.5 + i), Math.sin(spoke) * radius);
                        ring(buffer, matrix, mote, EAST, UP, 0, 0.09, 0, Mth.TWO_PI, argb(ELEMENTS[i], fade), argb(ELEMENTS[i], fade));
                    }
                }
                case SHOCKWAVE -> {
                    double radius = 0.4 + out * 3.6;
                    ring(buffer, matrix, at, EAST, SOUTH, radius * 0.7, radius, 0, Mth.TWO_PI, argb(INK, 0), argb(INK, 0.7f * fade));
                    ring(buffer, matrix, at.add(0, 0.02, 0), EAST, SOUTH, radius, radius + 0.14, 0, Mth.TWO_PI,
                            argb(SILVER, fade), argb(SILVER, 0));
                }
                case ASCENT -> {
                    // three rings leaving the ground one after another
                    for (int i = 0; i < 3; i++) {
                        float since = t - i * 6;
                        if (since < 0 || since > 26) continue;
                        float part = since / 26;
                        double radius = 0.5 + 5 * (1 - (1 - part) * (1 - part));
                        Vec3 high = at.add(0, i * 0.5 * part, 0);
                        ring(buffer, matrix, high, EAST, SOUTH, radius * 0.86, radius, 0, Mth.TWO_PI,
                                argb(GOLD, 0), argb(GOLD, 0.9f * (1 - part)));
                        ring(buffer, matrix, high, EAST, SOUTH, radius, radius + 0.1, 0, Mth.TWO_PI,
                                argb(i == 1 ? CRIMSON : SILVER, 1 - part), argb(SILVER, 0));
                    }
                }
            }
        }
        var mesh = buffer.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);

        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        stack.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    /** Part of a ring on the plane of u and v, between two angles. */
    private static void ring(BufferBuilder buffer, Matrix4f m, Vec3 center, Vec3 u, Vec3 v, double inner, double outer,
                             double from, double to, int innerColor, int outerColor) {
        int steps = 24;
        for (int i = 0; i < steps; i++) {
            double a = from + (to - from) * i / steps, b = from + (to - from) * (i + 1) / steps;
            Vec3 first = u.scale(Math.cos(a)).add(v.scale(Math.sin(a)));
            Vec3 second = u.scale(Math.cos(b)).add(v.scale(Math.sin(b)));
            vertex(buffer, m, center.add(first.scale(inner)), innerColor);
            vertex(buffer, m, center.add(second.scale(inner)), innerColor);
            vertex(buffer, m, center.add(second.scale(outer)), outerColor);
            vertex(buffer, m, center.add(first.scale(outer)), outerColor);
        }
    }

    private static void vertex(BufferBuilder buffer, Matrix4f m, Vec3 at, int color) {
        buffer.addVertex(m, (float) at.x, (float) at.y, (float) at.z).setColor(color);
    }
}
