package com.immortalpath;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static com.immortalpath.ThunderLordClient.argb;
import static com.immortalpath.ThunderLordClient.beam;
import static com.immortalpath.ThunderLordClient.figure;
import static com.immortalpath.ThunderLordClient.flush;
import static com.immortalpath.ThunderLordClient.jagged;
import static com.immortalpath.ThunderLordClient.onSphere;
import static com.immortalpath.ThunderLordClient.polar;
import static com.immortalpath.ThunderLordClient.quad;
import static com.immortalpath.ThunderLordClient.ring;
import static com.immortalpath.ThunderLordClient.sphere;
import static com.immortalpath.ThunderLordClient.vertex;

/**
 * Everything seen of the Ghost Devil: her three dresses, the shapes of her songs and cuts, the notes that circle her,
 * the marks on what she calls, her bars and her skies. Purely for show, capped, and dropped when the server stops
 * speaking of her.
 */
class GhostDevilClient {
    private static final int MAX_EFFECTS = 96, SILENCE = 40, CAMERA_HOLD = 16;
    private static final int JADE = 0x35e0c0, IVORY = 0xfff6e0, GOLD = 0xe8c060, MIST = 0xc8ece0;
    private static final int CRIMSON = 0xd81830, FIRE = 0xff7a20, HOT = 0xfff0d8, OBSIDIAN = 0x14060a;
    private static final int PITCH = 0x07050a, BONE = 0xe8dcc0, BLOOD = 0x9a0e22, TEAL = 0x5a7a7c, RED = 0xe03028;

    private static final class Boss {
        GhostDevil.State state;
        long heard;
        float crimson, mist;
    }

    private static final class Fx {
        final GhostDevil.Effect e;
        final GhostDevil.Fx kind;
        int age;

        Fx(GhostDevil.Effect e, GhostDevil.Fx kind) {
            this.e = e;
            this.kind = kind;
        }
    }

    private static final Map<Integer, Boss> BOSSES = new HashMap<>();
    private static final List<Fx> EFFECTS = new ArrayList<>();
    private static ClientLevel world;
    private static int shake, flash, impact, held;
    private static float heldYaw, heldPitch;

    // ---- hearing from the server ----

    static void accept(GhostDevil.Effect e) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || e.kind() < 0 || e.kind() >= GhostDevil.Fx.values().length) return;
        refresh(level);
        GhostDevil.Fx kind = GhostDevil.Fx.values()[e.kind()];
        var player = Minecraft.getInstance().player;
        boolean near = player != null && player.position().distanceToSqr(e.at()) < 40 * 40;
        switch (kind) {
            case CLEAR, CLEAR_GROUND -> {
                EFFECTS.removeIf(fx -> fx.e.source() == e.source());
                if (kind == GhostDevil.Fx.CLEAR) held = 0;
                return;
            }
            case ANCHOR_TAKEN -> EFFECTS.removeIf(fx -> fx.kind == GhostDevil.Fx.ANCHOR && fx.e.at().distanceToSqr(e.at()) < 0.5);
            case FLASH -> {
                if (!near) return;
                if (e.size() > 0) {
                    // the blade goes in: a black and crimson frame
                    impact = 4;
                    shake = 16;
                } else {
                    flash = 3;
                    shake = 8;
                }
                return;
            }
            case AMBUSH -> {
                if (player != null && e.extra() == player.getId()) {
                    held = CAMERA_HOLD;
                    heldYaw = player.getYRot();
                    heldPitch = player.getXRot();
                }
            }
            case CLEAVE, LOTUS_RING, BREAK, CLASH -> {
                if (near) shake = 8;
            }
            default -> {}
        }
        if (EFFECTS.size() >= MAX_EFFECTS) EFFECTS.remove(0);
        EFFECTS.add(new Fx(e, kind));
    }

    static void accept(GhostDevil.State state) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        refresh(level);
        if (!state.fighting()) {
            BOSSES.remove(state.boss());
            return;
        }
        Boss boss = BOSSES.computeIfAbsent(state.boss(), id -> new Boss());
        boss.state = state;
        boss.heard = level.getGameTime();
    }

    private static void clear() {
        BOSSES.clear();
        EFFECTS.clear();
        shake = flash = impact = held = 0;
    }

    private static void refresh(ClientLevel level) {
        if (level == world) return;
        world = level;
        clear();
    }

    private static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            world = null;
            clear();
            return;
        }
        refresh(mc.level);
        if (mc.isPaused()) return;
        if (shake > 0) shake--;
        if (flash > 0) flash--;
        if (impact > 0) impact--;
        if (held > 0) {
            held--;
            if (mc.player == null || !mc.player.isAlive()) held = 0;
            else {
                mc.player.setYRot(heldYaw);
                mc.player.setXRot(heldPitch);
            }
        }
        long now = mc.level.getGameTime();
        for (Iterator<Map.Entry<Integer, Boss>> it = BOSSES.entrySet().iterator(); it.hasNext(); ) {
            var entry = it.next();
            Boss boss = entry.getValue();
            int id = entry.getKey();
            Entity entity = mc.level.getEntity(id);
            if (now - boss.heard > SILENCE || (entity != null && !entity.isAlive())) {
                EFFECTS.removeIf(fx -> fx.e.source() == id);
                it.remove();
                continue;
            }
            boss.crimson += Mth.clamp((boss.state.phase() == 2 ? 1 : 0) - boss.crimson, -0.04f, 0.04f);
            boss.mist += Mth.clamp((boss.state.phase() == 3 ? 1 : 0) - boss.mist, -0.04f, 0.04f);
        }
        EFFECTS.removeIf(fx -> ++fx.age >= fx.e.ticks());
    }

    /** How far the sky has turned for this player: crimson in her second life, or grey mist in her third. */
    private static float sky(boolean third) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return 0;
        float deepest = 0;
        for (Boss boss : BOSSES.values()) {
            float near = (float) Mth.clamp((56 - mc.player.position().distanceTo(boss.state.at())) / 8, 0, 1);
            deepest = Math.max(deepest, (third ? boss.mist : boss.crimson) * near);
        }
        return deepest;
    }

    // ---- shapes ----

    /** A tapering ribbon along part of a circle: the trail a blade leaves. */
    private static void arc(BufferBuilder solid, BufferBuilder glow, Matrix4f m, Vec3 centre, double facing, double half,
                            double radius, double height, double drawn, float alpha, int colour, int edge) {
        int steps = 20;
        for (int i = 0; i < steps * drawn; i++) {
            double k = (i + 0.5) / steps, a = facing - half + 2 * half * i / steps, c = facing - half + 2 * half * (i + 1) / steps;
            double width = radius * 0.4 * Math.sin(Math.PI * Math.min(0.95, k));
            float fade = alpha * (float) (0.3 + 0.7 * k);
            quad(solid, m, polar(centre, a, radius - width, height), polar(centre, c, radius - width, height),
                    polar(centre, c, radius, height + 0.1), polar(centre, a, radius, height + 0.1), argb(colour, 0), argb(colour, fade));
            beam(glow, m, polar(centre, a, radius, height + 0.1), polar(centre, c, radius, height + 0.1), 0.08 * k + 0.02,
                    argb(edge, fade), argb(edge, fade));
        }
    }

    /** The edges of a road on the floor: white can be parried, red cannot. */
    private static void lane(BufferBuilder b, Matrix4f m, Vec3 at, Vec3 way, double length, double half, int colour, float alpha) {
        Vec3 across = new Vec3(-way.z, 0, way.x);
        for (int edge = -1; edge <= 1; edge += 2) {
            Vec3 from = at.add(0, 0.05, 0).add(across.scale(edge * half));
            beam(b, m, from, from.add(way.scale(length)), 0.09, argb(colour, alpha), argb(colour, alpha * 0.4f));
        }
    }

    /** A musical note: a head, a stem and its flag. */
    private static void note(BufferBuilder solid, BufferBuilder glow, Matrix4f m, Vec3 at, Vec3 side, int colour, float alpha) {
        sphere(solid, m, at, 0.19, 0, Math.PI, argb(colour, alpha), argb(OBSIDIAN, alpha));
        sphere(glow, m, at, 0.1, 0, Math.PI, argb(HOT, alpha), argb(colour, alpha));
        Vec3 foot = at.add(side.scale(0.16)), top = foot.add(0, 0.62, 0);
        beam(solid, m, foot, top, 0.07, argb(colour, alpha), argb(colour, alpha));
        beam(solid, m, top, top.add(side.scale(0.26)).add(0, -0.24, 0), 0.11, argb(colour, alpha), argb(HOT, 0));
    }

    /** A bloom of pointed petals lying open. */
    private static void lotus(BufferBuilder b, Matrix4f m, Vec3 centre, double size, double open, double turn, int heart,
                              int tip, float alpha) {
        for (int i = 0; i < 8; i++) {
            double a = turn + i * Math.PI / 4;
            Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a)), wide = new Vec3(-out.z, 0, out.x).scale(size * 0.24);
            Vec3 end = centre.add(out.scale(size * (0.35 + 0.65 * open))).add(0, size * (0.7 - 0.5 * open), 0);
            Vec3 mid = centre.lerp(end, 0.55);
            quad(b, m, centre, mid.add(wide), end, mid.subtract(wide), argb(heart, alpha), argb(tip, alpha));
        }
    }

    /** A hand of bone clutching up out of the floor. */
    private static void hand(BufferBuilder b, Matrix4f m, Vec3 foot, double reach, double turn, float alpha) {
        Vec3 wrist = foot.add(0, reach, 0);
        beam(b, m, foot, wrist, 0.18, argb(BLOOD, alpha), argb(BONE, alpha));
        for (int f = 0; f < 4; f++) {
            double a = turn + f * Math.PI / 2;
            Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a));
            Vec3 knuckle = wrist.add(out.scale(0.24)).add(0, reach * 0.3, 0);
            beam(b, m, wrist, knuckle, 0.08, argb(BONE, alpha), argb(BONE, alpha));
            beam(b, m, knuckle, knuckle.add(out.scale(-0.12)).add(0, reach * 0.34, 0), 0.06, argb(BONE, alpha), argb(RED, alpha));
        }
    }

    private static void draw(BufferBuilder solid, BufferBuilder glow, Matrix4f m, Fx fx, Vec3 camera, float partial) {
        GhostDevil.Effect e = fx.e;
        int life = Math.max(1, e.ticks());
        float t = fx.age + partial, k = Mth.clamp(t / life, 0, 1), fade = 1 - k;
        Vec3 at = e.at().subtract(camera), way = e.way();
        double size = e.size();
        ClientLevel level = Minecraft.getInstance().level;
        Entity source = level == null ? null : level.getEntity(e.source());
        Vec3 body = source == null ? at : source.getPosition(partial).subtract(camera);
        Vec3 flat = new Vec3(way.x, 0, way.z).lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : new Vec3(way.x, 0, way.z).normalize();
        Vec3 side = new Vec3(-flat.z, 0, flat.x);
        double facing = Math.atan2(flat.z, flat.x);
        long seed = e.at().hashCode() * 31L + fx.age / 2;
        Random random = new Random(e.at().hashCode() * 7L + e.kind());
        switch (fx.kind) {
            case THREADS -> {
                // jade threads drawn from the floor to her fingers
                Vec3 fingers = body.add(flat.scale(0.5)).add(0, 1.3, 0);
                for (int i = 0; i < 9; i++) {
                    Vec3 from = polar(body, i * Math.PI * 2 / 9 + t * 0.05, 2.6 * (1 - 0.3 * k), 0.1 + (i % 3) * 0.4);
                    beam(glow, m, from, from.lerp(fingers, Math.min(1, t / 8)), 0.035, argb(JADE, 0.9f), argb(IVORY, 0.9f));
                }
            }
            case LANE_WARN -> lane(solid, m, at, flat, size, 0.9, 0xffffff, 0.25f + 0.55f * k);
            case LANE_WARN_RED -> lane(solid, m, at, flat, size, 0.9, RED, 0.3f + 0.6f * k);
            case CONE_WARN -> {
                for (int i = 0; i < 14; i++) {
                    double a = facing - 1.25 + 2.5 * i / 14, c = facing - 1.25 + 2.5 * (i + 1) / 14;
                    quad(solid, m, polar(at, a, size - 0.16, 0.05), polar(at, c, size - 0.16, 0.05), polar(at, c, size, 0.05),
                            polar(at, a, size, 0.05), argb(0xffffff, 0.3f + 0.6f * k), argb(0xffffff, 0.3f + 0.6f * k));
                }
            }
            case SOUNDWAVE -> {
                double distance = Math.min(size, t);
                float alpha = Mth.clamp(fade * 3, 0, 1);
                for (int echo = 0; echo < 3; echo++) {
                    double d = distance - echo * 0.7;
                    if (d < 0.5) continue;
                    for (int i = 0; i < 10; i++) {
                        double u = i / 5.0 - 1, v = (i + 1) / 5.0 - 1;
                        Vec3 a = at.add(flat.scale(d - u * u * 0.9)).add(side.scale(u * 1.4)).add(0, 1.1, 0);
                        Vec3 c = at.add(flat.scale(d - v * v * 0.9)).add(side.scale(v * 1.4)).add(0, 1.1, 0);
                        float dim = alpha / (echo + 1);
                        beam(solid, m, a, c, 0.22 * (1 - u * u) + 0.03, argb(JADE, dim), argb(JADE, dim));
                        if (echo == 0) beam(glow, m, a, c, 0.07, argb(IVORY, alpha), argb(IVORY, alpha));
                    }
                }
            }
            case ORB -> {
                Vec3 centre = at.add(way.scale(k * k)).add(0, Math.sin(k * Math.PI) * 1.4, 0);
                boolean dark = e.extra() == 3;
                sphere(glow, m, centre, 0.22 * size, 0, Math.PI, argb(dark ? RED : IVORY, 1), argb(dark ? BLOOD : JADE, 0.8f));
                for (int i = 1; i <= 5; i++) {
                    double back = Math.max(0, k - i * 0.05);
                    Vec3 trail = at.add(way.scale(back * back)).add(0, Math.sin(back * Math.PI) * 1.4, 0);
                    sphere(solid, m, trail, 0.16 * size * (1 - i / 6.0), 0, Math.PI, argb(dark ? BLOOD : JADE, 0.6f),
                            argb(dark ? BLOOD : JADE, 0.3f));
                }
            }
            case BAGUA -> {
                float alpha = Mth.clamp(Math.min(t / 10, (life - t) / 10), 0, 1);
                int rune = e.extra() == 1 ? BLOOD : JADE, edge = e.extra() == 1 ? RED : GOLD;
                double r = size * Math.min(1, t / 14), turn = t * 0.035;
                ring(solid, m, at, r - 0.22, r, 0.06, argb(rune, alpha), argb(rune, alpha));
                ring(glow, m, at, r * 0.62, r * 0.62 + 0.1, 0.07, argb(edge, alpha), argb(edge, alpha));
                ring(solid, m, at, 0, r * 0.2, 0.05, argb(BONE, alpha * 0.7f), argb(rune, alpha * 0.4f));
                for (int i = 0; i < 10; i++) {
                    double a = turn + i * Math.PI / 5, mid = a + Math.PI / 10;
                    beam(solid, m, polar(at, a, r * 0.62, 0.07), polar(at, a, r - 0.2, 0.07), 0.07, argb(BONE, alpha), argb(BONE, alpha));
                    // each rune is three bars, some broken
                    for (int bar = 0; bar < 3; bar++) {
                        double rr = r * (0.72 + bar * 0.07), half = 0.13;
                        if ((i + bar) % 3 == 0) {
                            beam(solid, m, polar(at, mid - half, rr, 0.09), polar(at, mid - 0.04, rr, 0.09), 0.13,
                                    argb(BONE, alpha), argb(BONE, alpha));
                            beam(solid, m, polar(at, mid + 0.04, rr, 0.09), polar(at, mid + half, rr, 0.09), 0.13,
                                    argb(BONE, alpha), argb(BONE, alpha));
                        } else {
                            beam(solid, m, polar(at, mid - half, rr, 0.09), polar(at, mid + half, rr, 0.09), 0.13,
                                    argb(rune, alpha), argb(rune, alpha));
                        }
                    }
                    Vec3 flame = polar(at, a, r, 0.1);
                    beam(glow, m, flame, flame.add(0, 0.8 + 0.3 * Math.sin(t * 0.4 + i), 0), 0.16, argb(edge, alpha), argb(rune, 0));
                }
            }
            case PILLAR -> {
                int mist = e.extra() == 1 ? BLOOD : MIST;
                double grow = Math.min(1, t / 5);
                beam(solid, m, at, at.add(0, 3.4 * grow, 0), size * (1.4 - k), argb(mist, fade * 0.55f), argb(mist, 0));
                beam(glow, m, at, at.add(0, 2.6 * grow, 0), size * 0.25 * fade, argb(IVORY, fade), argb(mist, 0));
                for (int i = 0; i < 7; i++) {
                    Vec3 p = polar(at, i * 0.9 + t * 0.2, size * (0.5 + k * 0.7), (i % 4) * 0.4 + k * 2);
                    beam(solid, m, p, p.add(Math.cos(i) * 0.3, 0.12, Math.sin(i) * 0.3), 0.09, argb(BONE, fade), argb(BONE, fade));
                }
                ring(glow, m, at, size * (0.3 + k), size * (0.3 + k) + 0.12, 0.08, argb(mist, fade), argb(IVORY, fade));
            }
            case BLOSSOM -> {
                double open = Mth.clamp((t - 6) / 10, 0, 1);
                float alpha = Mth.clamp((life - t) / 10, 0, 1);
                ring(solid, m, at, size - 0.12, size, 0.04, argb(JADE, alpha * 0.8f), argb(JADE, alpha * 0.8f));
                lotus(solid, m, at.add(0, 0.08, 0), 0.9, open, 0, IVORY, JADE, alpha);
                lotus(glow, m, at.add(0, 0.14, 0), 0.5, open * 0.8, 0.39, GOLD, IVORY, alpha);
                if (t > 16) {
                    for (int i = 0; i < 6; i++) {
                        double rise = (t * 0.03 + i / 6.0) % 1;
                        Vec3 p = polar(at, i * 1.05 + t * 0.03, 0.4 + rise * 0.9, rise * 1.2);
                        sphere(solid, m, p, 0.2 + rise * 0.15, 0, Math.PI, argb(MIST, alpha * 0.4f * (float) (1 - rise)), argb(JADE, 0));
                    }
                }
            }
            case CRACKLE -> {
                Vec3 centre = body.add(0, 1.1, 0);
                int colour = e.extra() == 3 ? BLOOD : CRIMSON;
                for (int i = 0; i < 5; i++) {
                    Vec3 out = onSphere(centre, 1.2, 0.6 + random.nextDouble() * 2, random.nextDouble() * 6.28 + t);
                    jagged(glow, m, centre, out, 5, 0.3, 0.06, argb(colour, 1), seed + i);
                }
            }
            case GALE -> {
                int colour = e.extra() == 3 ? BLOOD : CRIMSON;
                float alpha = Mth.clamp(fade * 1.6f, 0, 1);
                double run = size * Math.min(1, t / 3);
                Vec3 to = at.add(flat.scale(run));
                beam(solid, m, at.add(0, 1.1, 0), to.add(0, 1.1, 0), 0.7 * alpha, argb(colour, 0), argb(colour, alpha));
                beam(glow, m, at.add(0, 1.1, 0), to.add(0, 1.1, 0), 0.14 * alpha, argb(FIRE, 0), argb(HOT, alpha));
                // afterimages strung along the road, and flame where her feet passed
                for (int i = 1; i <= 3; i++) {
                    figure(solid, m, at.add(flat.scale(run * i / 4)), flat, 1.95, argb(colour, alpha * 0.14f * i));
                }
                for (double d = 0.6; d < run; d += 1) {
                    Vec3 foot = at.add(flat.scale(d)).add(side.scale(Math.sin(d * 5) * 0.6));
                    beam(glow, m, foot, foot.add(0, (0.5 + 0.4 * Math.sin(d * 3 + t)) * alpha, 0), 0.3 * alpha,
                            argb(FIRE, alpha), argb(colour, 0));
                }
                arc(solid, glow, m, to, facing, 1.3, 2.4, 1.2, 1, alpha, colour, HOT);
            }
            case LOTUS_WARN -> {
                float alpha = 0.3f + 0.5f * Mth.clamp(t / 15, 0, 1);
                if (t < 16) {
                    ring(solid, m, at, size - 0.2, size, 0.05, argb(RED, alpha), argb(RED, alpha));
                    ring(solid, m, at, 0, size * Math.min(1, t / 15), 0.04, argb(RED, 0.04f), argb(RED, alpha * 0.5f));
                    beam(glow, m, body.add(0, 2.2, 0), body.add(0, 4.4, 0), 0.3, argb(HOT, alpha), argb(CRIMSON, 0));
                }
            }
            case LOTUS_RING -> {
                double r = Math.min(size, t * 0.8);
                float alpha = Mth.clamp((life - t) / 6, 0, 1);
                ring(solid, m, at, Math.max(0, r - 1.8), r, 0.15, argb(CRIMSON, 0), argb(CRIMSON, alpha));
                ring(glow, m, at, Math.max(0, r - 0.16), r, 0.25, argb(HOT, alpha), argb(HOT, alpha));
                for (int i = 0; i < 48; i++) {
                    double a = i * Math.PI / 24;
                    Vec3 foot = polar(at, a, r, 0);
                    beam(solid, m, foot, foot.add(0, (0.7 + 0.4 * Math.sin(i * 2.3 + t)) * alpha, 0), 0.5,
                            argb(FIRE, alpha * 0.8f), argb(CRIMSON, 0));
                }
                if (t < 14) lotus(solid, m, at.add(0, 0.2, 0), 3.2, Math.min(1, t / 6), t * 0.05, HOT, CRIMSON, 1 - t / 14);
            }
            case CHORD -> {
                for (int i = 0; i < 3; i++) {
                    double r = size * Math.min(1, Math.max(0, t - i) / 7);
                    ring(glow, m, body, Math.max(0, r - 0.12), r, 0.6 + i * 0.5, argb(i == 1 ? HOT : CRIMSON, fade), argb(CRIMSON, fade));
                }
                for (int i = 0; i < 6; i++) {
                    note(solid, glow, m, polar(body, i * Math.PI / 3, size * k * 0.8, 1.4), side, CRIMSON, fade);
                }
            }
            case DEFLECT -> {
                Vec3 centre = body.add(0, 1.2, 0);
                boolean scattered = e.extra() == 1;
                for (int i = 0; i < (scattered ? 6 : 1); i++) {
                    Vec3 p = polar(centre, i * Math.PI / 3 + t * 0.3, scattered ? size * (0.4 + k) : 1.4, scattered ? -k * 1.6 : 0);
                    note(solid, glow, m, p, side, CRIMSON, fade);
                }
                ring(glow, m, centre, size * k, size * k + 0.1, 0, argb(HOT, fade), argb(CRIMSON, fade));
            }
            case BREAK -> {
                Vec3 centre = body.add(0, 1.2, 0);
                for (int i = 0; i < 14; i++) {
                    double a = i * Math.PI * 2 / 14;
                    Vec3 out = side.scale(Math.cos(a)).add(0, Math.sin(a), 0);
                    beam(glow, m, centre.add(out.scale(size * k)), centre.add(out.scale(size * k + 0.9)), 0.14 * fade,
                            argb(GOLD, fade), argb(IVORY, 0));
                }
                ring(solid, m, body, size * k * 0.8, size * k, 0.1, argb(GOLD, 0), argb(GOLD, fade));
            }
            case CLASH -> {
                Vec3 centre = body.add(0, 1.4, 0);
                sphere(glow, m, centre, size * Math.min(1, t / 4) * 0.5, 0, Math.PI, argb(HOT, fade), argb(RED, 0));
                for (int i = 0; i < 12; i++) {
                    Vec3 out = onSphere(Vec3.ZERO, 1, 0.3 + random.nextDouble() * 2.4, random.nextDouble() * 6.28);
                    Vec3 p = centre.add(out.scale(size * k)).add(0, -k * k, 0);
                    beam(solid, m, p, p.add(out.scale(0.5)), 0.12 * fade, argb(BONE, fade), argb(RED, fade));
                }
            }
            case DRONE_WARN -> {
                double r = 1.4 * fade + 0.2;
                for (int i = 0; i < 4; i++) {
                    double a = t * 0.4 + i * Math.PI / 2;
                    Vec3 out = side.scale(Math.cos(a)).add(0, Math.sin(a), 0);
                    beam(glow, m, at.add(out.scale(r)), at.add(out.scale(r * 0.4)), 0.1, argb(0xffffff, 1), argb(CRIMSON, 1));
                }
                note(solid, glow, m, at, side, CRIMSON, 1);
            }
            case DRONE -> {
                note(solid, glow, m, at, side, CRIMSON, 1);
                beam(glow, m, at, at.subtract(way.scale(1.4)), 0.22, argb(0xffffff, 0.8f), argb(CRIMSON, 0));
            }
            case NOTE -> {
                note(solid, glow, m, at, side, FIRE, 1);
                beam(glow, m, at, at.subtract(way.scale(2.2)), 0.2, argb(HOT, 0.8f), argb(CRIMSON, 0));
            }
            case THRUST -> {
                Vec3 from = at.add(flat.scale(0.5)).add(0, 1.2, 0);
                Vec3 to = at.add(flat.scale(size * Math.min(1, t / 2))).add(0, 1.2, 0);
                beam(solid, m, from, to, 0.45 * fade, argb(CRIMSON, fade), argb(CRIMSON, 0));
                beam(glow, m, from, to, 0.13, argb(HOT, fade), argb(HOT, fade));
            }
            case MIRROR -> {
                Vec3 centre = body.add(flat.scale(Math.sin(k * Math.PI) * size)).add(0, 1.1, 0);
                for (int i = 0; i < 2; i++) {
                    double a = t * 1.1 + i * Math.PI;
                    Vec3 tip = new Vec3(Math.cos(a) * 1.5, 0, Math.sin(a) * 1.5);
                    beam(solid, m, centre, centre.add(tip), 0.3, argb(BLOOD, 0.9f), argb(CRIMSON, 0.5f));
                    beam(glow, m, centre, centre.add(tip), 0.08, argb(BONE, 0.9f), argb(RED, 0.9f));
                }
                arc(solid, glow, m, centre.add(0, -1.1, 0), t * 1.1, 1.4, 1.5, 1.1, 1, 0.8f, BLOOD, RED);
                if (t < 6) arc(solid, glow, m, body, facing, 1.25, 4, 1.2, Math.min(1, t / 3), 1 - t / 6, BLOOD, BONE);
            }
            case DANGER -> {
                ring(solid, m, at, size - 0.18, size, 0.05, argb(RED, 0.9f), argb(RED, 0.9f));
                ring(solid, m, at, 0, size * k, 0.04, argb(RED, 0.1f), argb(RED, 0.4f));
            }
            case RIBBON -> {
                double run = size * Math.min(1, t / 3);
                Vec3 last = body.add(0, 1.2, 0);
                for (int i = 1; i <= 24; i++) {
                    double u = i / 24.0, d = run * u;
                    Vec3 p = at.add(flat.scale(d)).add(side.scale(Math.sin(u * 9 - t * 0.9) * 0.45)).add(0, 1.2 - 0.6 * u, 0);
                    beam(solid, m, last, p, 0.28 * (1 - u * 0.6), argb(BLOOD, fade), argb(RED, fade));
                    last = p;
                }
                hand(solid, m, last.add(0, -0.4, 0), 0.4, t * 0.2, fade);
            }
            case HANDS -> {
                double up = Math.min(1, t / 4) * Math.min(1, (life - t) / 6.0);
                ring(solid, m, at, 0, size, 0.03, argb(PITCH, 0.75f * fade + 0.2f), argb(BLOOD, 0.5f * fade));
                for (int i = 0; i < 7; i++) {
                    double a = i * 2.4, r = size * (i == 0 ? 0 : 0.35 + 0.6 * random.nextDouble());
                    hand(solid, m, polar(at, a, r, 0), 1.1 * up + 0.05, a, 1);
                }
            }
            case SWELL -> {
                sphere(solid, m, at, 2.4 * k + 0.4, 0, Math.PI, argb(PITCH, 0.6f), argb(BLOOD, 0.3f));
                for (int i = 0; i < 6; i++) {
                    Vec3 out = onSphere(at, 3.5 * fade + 0.5, 0.4 + random.nextDouble() * 2.3, random.nextDouble() * 6.28);
                    jagged(glow, m, out, at, 6, 0.3, 0.07, argb(RED, 0.9f), seed + i);
                }
            }
            case FISSURE_WARN -> {
                lane(solid, m, at, flat, size, 1.8, RED, 0.4f + 0.5f * k);
                lane(solid, m, at, flat, size, 0.1, RED, 0.9f);
            }
            case CLEAVE -> {
                float alpha = Mth.clamp(fade * 2, 0, 1);
                double run = size * Math.min(1, t / 4);
                // the great blade, falling
                double a = Math.max(0, 1.5 - t * 0.55);
                Vec3 hilt = at.add(0, 1.5, 0);
                Vec3 tip = hilt.add(flat.scale(Math.cos(a) * 9)).add(0, Math.sin(a) * 9 - 1.4 * (1 - Math.sin(a)), 0);
                beam(solid, m, hilt, tip, 1.5 * alpha, argb(PITCH, alpha), argb(BLOOD, alpha));
                beam(glow, m, hilt, tip, 0.35 * alpha, argb(BONE, alpha), argb(RED, alpha));
                for (double d = 1; d < run; d += 0.9) {
                    Vec3 foot = at.add(flat.scale(d));
                    double high = (2.6 - Math.abs(d - run * 0.5) * 0.12) * alpha;
                    beam(solid, m, foot, foot.add(0, high, 0), 0.9 * alpha, argb(BLOOD, alpha), argb(PITCH, 0));
                }
            }
            case FISSURE -> {
                float alpha = Mth.clamp((life - t) / 20, 0, 1);
                for (double d = 0; d < size; d += 1) {
                    Vec3 a = at.add(flat.scale(d)).add(side.scale(Math.sin(d * 4.7) * 0.3)).add(0, 0.06, 0);
                    Vec3 b = at.add(flat.scale(d + 1)).add(side.scale(Math.sin((d + 1) * 4.7) * 0.3)).add(0, 0.06, 0);
                    beam(solid, m, a, b, 0.6, argb(PITCH, alpha), argb(PITCH, alpha));
                    beam(glow, m, a.add(0, 0.02, 0), b.add(0, 0.02, 0), 0.14, argb(RED, alpha), argb(BLOOD, alpha));
                    double rise = (t * 0.035 + d * 0.37) % 1;
                    sphere(solid, m, a.add(side.scale(Math.sin(d * 9) * 0.6)).add(0, rise * 1.3, 0), 0.25 + rise * 0.3, 0, Math.PI,
                            argb(BLOOD, alpha * 0.4f * (float) (1 - rise)), argb(PITCH, 0));
                }
            }
            case ANCHOR -> {
                float alpha = Mth.clamp((life - t) / 20, 0, 1);
                Vec3 centre = at.add(0, 0.8 + Math.sin(t * 0.12) * 0.15, 0);
                sphere(glow, m, centre, 0.22, 0, Math.PI, argb(IVORY, alpha), argb(JADE, alpha));
                sphere(solid, m, centre, 0.4, 0, Math.PI, argb(JADE, alpha * 0.3f), argb(JADE, alpha * 0.15f));
                ring(glow, m, at, 1.3, 1.45, 0.05, argb(JADE, alpha * 0.8f), argb(JADE, alpha * 0.8f));
                beam(glow, m, at, centre, 0.05, argb(JADE, alpha), argb(IVORY, alpha));
            }
            case ANCHOR_TAKEN -> {
                for (int i = 0; i < 3; i++) {
                    ring(glow, m, at, t * 0.2, t * 0.2 + 0.12, 0.3 + i * 0.5, argb(JADE, fade), argb(IVORY, fade));
                }
            }
            case STRINGS -> {
                // four strings, taut and then gone slack
                Vec3 centre = body.add(flat.scale(0.6)).add(0, 1.2, 0);
                for (int i = 0; i < 4; i++) {
                    Vec3 a = centre.add(side.scale((i - 1.5) * 0.16)).add(0, 0.9, 0);
                    Vec3 b = a.add(0, -1.8, 0);
                    if (t < 3 + i) {
                        beam(glow, m, a, b, 0.03, argb(IVORY, 1), argb(GOLD, 1));
                    } else {
                        Vec3 whip = side.scale((i - 1.5) * size * k).add(flat.scale(Math.sin(i + t) * 0.8));
                        jagged(glow, m, a, a.lerp(b, 0.4).add(whip), 6, 0.18, 0.03, argb(IVORY, fade), seed + i);
                        jagged(glow, m, b, a.lerp(b, 0.6).add(whip.scale(-1)), 6, 0.18, 0.03, argb(GOLD, fade), seed - i);
                    }
                }
            }
            case EMBERS -> {
                Vec3 centre = body.add(0, 1.1, 0);
                for (int i = 0; i < 34; i++) {
                    Vec3 out = onSphere(Vec3.ZERO, 1, random.nextDouble() * 3.14, random.nextDouble() * 6.28);
                    // the splinters fly out and are then drawn back into her hand as a blade
                    double reach = Math.sin(Math.min(1, t / (life * 0.9)) * Math.PI) * size * (0.4 + random.nextDouble() * 0.6);
                    Vec3 p = centre.add(out.scale(reach));
                    int colour = i % 3 == 0 ? JADE : i % 3 == 1 ? CRIMSON : FIRE;
                    beam(glow, m, p, p.add(out.scale(0.25)), 0.09, argb(HOT, fade), argb(colour, fade));
                }
                if (t > 20) beam(glow, m, centre, centre.add(0, 2.6, 0), 0.5 * fade, argb(HOT, fade), argb(CRIMSON, 0));
            }
            case ARENA_FIRE -> {
                float alpha = Mth.clamp(Math.min(t / 20, (life - t) / 40), 0, 1);
                double r = size * Math.min(1, t / 14);
                ring(solid, m, at, r - 0.3, r, 0.05, argb(FIRE, alpha), argb(CRIMSON, alpha * 0.4f));
                for (int i = 0; i < 90; i++) {
                    double a = i < 48 ? i * Math.PI / 24 : random.nextDouble() * 6.28;
                    double d = i < 48 ? r : r * Math.sqrt(random.nextDouble());
                    Vec3 foot = polar(at, a, d, 0);
                    double high = (i < 48 ? 0.9 : 0.4) * (0.7 + 0.3 * Math.sin(t * 0.5 + i * 1.7));
                    beam(solid, m, foot, foot.add(0, high, 0), 0.26, argb(FIRE, alpha * 0.75f), argb(CRIMSON, 0));
                    if (i % 2 == 0) beam(glow, m, foot, foot.add(0, high * 0.5, 0), 0.09, argb(HOT, alpha), argb(FIRE, 0));
                }
            }
            case ASH -> {
                for (int i = 0; i < 60; i++) {
                    double a = random.nextDouble() * 6.28, r = random.nextDouble() * 0.7 + k * size * random.nextDouble();
                    double y = random.nextDouble() * 2 - k * k * 2.2 + Math.sin(t * 0.2 + i) * 0.1;
                    Vec3 p = polar(at, a, r, Math.max(0.05, y));
                    beam(solid, m, p, p.add(0.09, 0.05, 0), 0.08, argb(i % 4 == 0 ? TEAL : BONE, fade), argb(BONE, fade));
                }
                ring(solid, m, at, 0, size * k, 0.03, argb(BONE, fade * 0.7f), argb(PITCH, fade * 0.3f));
            }
            case ALTAR -> {
                float alpha = Mth.clamp(Math.min(t / 6, (life - t) / 6), 0, 1);
                beam(solid, m, at, at.add(0, 9 * Math.min(1, t / 8), 0), 2.2, argb(PITCH, alpha), argb(BLOOD, 0));
                beam(glow, m, at, at.add(0, 6, 0), 0.4, argb(RED, alpha), argb(BLOOD, 0));
                for (int i = 0; i < 3; i++) {
                    double r = size * (1 - ((t * 0.05 + i / 3.0) % 1));
                    ring(glow, m, at, r, r + 0.14, 0.1 + i * 0.1, argb(BLOOD, alpha), argb(RED, alpha));
                }
            }
            case AMBUSH -> {
                // mist gathering where she is
                Vec3 centre = body.add(0, 1, 0);
                for (int i = 0; i < 16; i++) {
                    Vec3 p = onSphere(centre, 2.2 * fade + 0.3, random.nextDouble() * 3.14, random.nextDouble() * 6.28 + t * 0.2);
                    sphere(solid, m, p, 0.3, 0, Math.PI, argb(PITCH, 0.6f), argb(BLOOD, 0.25f));
                }
            }
            case STAB -> {
                Vec3 centre = at.add(0, 1.15, 0);
                Vec3 from = centre.subtract(flat.scale(1.6)), to = centre.add(flat.scale(1.7));
                beam(solid, m, from, to, 0.34, argb(PITCH, fade), argb(CRIMSON, fade));
                beam(glow, m, from, to, 0.1, argb(BONE, fade), argb(RED, fade));
                for (int i = 0; i < 10; i++) {
                    Vec3 out = onSphere(Vec3.ZERO, 1, random.nextDouble() * 3.14, random.nextDouble() * 6.28);
                    beam(glow, m, centre.add(out.scale(k)), centre.add(out.scale(k + 0.7)), 0.07 * fade, argb(RED, fade), argb(PITCH, 0));
                }
            }
            default -> {}
        }
    }

    // ---- what stands between events ----

    private static boolean swordForm(ItemStack stack) {
        if (!stack.is(Arsenal.SPIRIT_PIPA.get())) return false;
        CustomModelData data = stack.get(DataComponents.CUSTOM_MODEL_DATA);
        return data != null && data.value() == 1;
    }

    /** The notes that circle, the marks on the called, and the weather of each life. */
    private static void standing(BufferBuilder solid, BufferBuilder glow, Matrix4f m, Vec3 camera, float partial) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        float time = (level.getGameTime() % 24000) + partial;
        for (var entry : BOSSES.entrySet()) {
            Boss boss = entry.getValue();
            Entity entity = level.getEntity(entry.getKey());
            Vec3 here = entity == null ? boss.state.at().subtract(camera) : entity.getPosition(partial).subtract(camera);
            if (entity != null && !entity.isInvisible()) {
                if (boss.state.drones()) {
                    for (int i = 0; i < GhostDevil.DRONES; i++) {
                        double a = time * 0.1 + i * Math.PI * 2 / GhostDevil.DRONES;
                        Vec3 p = polar(here, a, 2, 1.5 + Math.sin(time * 0.15 + i) * 0.25);
                        note(solid, glow, m, p, new Vec3(-Math.sin(a), 0, Math.cos(a)), i % 2 == 0 ? CRIMSON : FIRE, 1);
                    }
                }
                // a little of her own mist about her feet
                int mist = boss.state.phase() == 1 ? MIST : boss.state.phase() == 2 ? CRIMSON : BLOOD;
                for (int i = 0; i < 6; i++) {
                    Vec3 p = polar(here, time * 0.04 + i * 1.05, 0.8 + 0.3 * Math.sin(time * 0.07 + i), 0.12);
                    sphere(solid, m, p, 0.22, 0, Math.PI, argb(mist, 0.2f), argb(mist, 0.05f));
                }
            }
            boolean third = boss.state.phase() == 3;
            for (int id : boss.state.horde()) {
                Entity summon = level.getEntity(id);
                if (summon == null || !summon.isAlive()) continue;
                Vec3 feet = summon.getPosition(partial).subtract(camera);
                double width = Math.max(0.5, summon.getBbWidth() * 0.8);
                ring(solid, m, feet, width, width + 0.12, 0.05, argb(third ? BLOOD : JADE, 0.85f), argb(third ? RED : BONE, 0.85f));
                for (int i = 0; i < 3; i++) {
                    double a = time * 0.12 + i * Math.PI * 2 / 3;
                    Vec3 p = polar(feet, a, width + 0.1, summon.getBbHeight() * 0.55);
                    // red bone shields about those of the third life, wisps of jade and bone about the others
                    if (third) beam(solid, m, p.add(0, -0.35, 0), p.add(0, 0.35, 0), 0.22, argb(BLOOD, 0.85f), argb(BONE, 0.85f));
                    else beam(glow, m, p, p.add(0, 0.3, 0), 0.07, argb(JADE, 0.9f), argb(BONE, 0));
                }
            }
        }
        for (Player player : level.players()) {
            if (player.isInvisible() || !swordForm(player.getMainHandItem())) continue;
            if (player == mc.player && mc.options.getCameraType().isFirstPerson() && player.getXRot() > 50) continue;
            Vec3 here = player.getPosition(partial).subtract(camera);
            for (int i = 0; i < 3; i++) {
                double a = time * 0.14 + i * Math.PI * 2 / 3;
                note(solid, glow, m, polar(here, a, 1.5, 0.7), new Vec3(-Math.sin(a), 0, Math.cos(a)), CRIMSON, 0.85f);
            }
        }
        if (mc.player == null) return;
        float crimson = sky(false), grey = sky(true);
        if (crimson <= 0 && grey <= 0) return;
        Vec3 me = mc.player.getPosition(partial).subtract(camera);
        Random random = new Random(41);
        for (int i = 0; i < 90; i++) {
            double a = random.nextDouble() * 6.28, r = 2 + random.nextDouble() * 14, speed = 0.02 + random.nextDouble() * 0.03;
            double fall = (random.nextDouble() + time * speed * 0.15) % 1;
            if (crimson > 0) {
                Vec3 p = polar(me, a + time * 0.002, r, 8 - fall * 8);
                beam(solid, m, p, p.add(0.07, 0.04, 0), 0.06, argb(0x6a6068, crimson * 0.85f), argb(0x302028, crimson * 0.85f));
            }
            if (grey > 0 && i < 50) {
                Vec3 p = polar(me, a + time * 0.004, r, 0.2 + random.nextDouble());
                sphere(solid, m, p, 0.7, 0, Math.PI, argb(TEAL, grey * 0.1f), argb(TEAL, 0));
            }
        }
        // red lightning far off, now and again
        long beat = level.getGameTime() / 50;
        if (crimson > 0.5f && level.getGameTime() % 50 < 5) {
            Random strike = new Random(beat * 977);
            Vec3 foot = polar(me, strike.nextDouble() * 6.28, 24 + strike.nextDouble() * 8, 0);
            jagged(glow, m, foot.add(3, 22, 2), foot, 12, 1.4, 0.3, argb(CRIMSON, crimson), beat);
            jagged(glow, m, foot.add(3, 22, 2), foot, 12, 1.4, 0.08, argb(HOT, crimson), beat);
        }
    }

    private static void render(RenderLevelStageEvent event) {
        boolean sky = event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY;
        if (!sky && event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        boolean swords = mc.level.players().stream().anyMatch(p -> swordForm(p.getMainHandItem()));
        if (BOSSES.isEmpty() && EFFECTS.isEmpty() && !swords) return;
        float crimson = sky(false), grey = sky(true);
        if (sky && crimson <= 0 && grey <= 0) return;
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
            BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            if (crimson > 0) sphere(b, matrix, Vec3.ZERO, 40, 0, Math.PI, argb(0x1c0410, crimson * 0.95f), argb(0x8a2030, crimson * 0.9f));
            if (grey > 0) sphere(b, matrix, Vec3.ZERO, 39, 0, Math.PI, argb(0x10161a, grey * 0.95f), argb(0x44595c, grey * 0.9f));
            flush(b);
            RenderSystem.enableDepthTest();
        } else {
            RenderSystem.enableDepthTest();
            try (ByteBufferBuilder store = new ByteBufferBuilder(1 << 18)) {
                BufferBuilder solid = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
                BufferBuilder glow = new BufferBuilder(store, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
                // a vertex no one sees, so that a frame with nothing to draw still has something in each
                for (int i = 0; i < 4; i++) {
                    vertex(solid, matrix, Vec3.ZERO, 0);
                    vertex(glow, matrix, Vec3.ZERO, 0);
                }
                standing(solid, glow, matrix, camera, partial);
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

    // ---- bars and flash ----

    /** Her health, coloured for the life she is in, and under it the slim line of her posture. */
    private static void bar(CustomizeGuiOverlayEvent.BossEventProgress event) {
        if (!(event.getBossEvent().getName().getContents() instanceof TranslatableContents name)
                || !name.getKey().startsWith("bossbar.immortalpath.ghost_")) return;
        event.setCanceled(true);
        event.setIncrement(28);
        int phase = name.getKey().endsWith("3") ? 3 : name.getKey().endsWith("2") ? 2 : 1;
        GuiGraphics g = event.getGuiGraphics();
        int x = event.getX(), y = event.getY(), width = 182;
        int filled = (int) (width * Mth.clamp(event.getBossEvent().getProgress(), 0, 1));
        g.fill(x - 3, y - 3, x + width + 3, y + 8, phase == 1 ? 0xFF1C7060 : phase == 2 ? 0xFF701420 : 0xFF6A5C48);
        g.fill(x - 1, y - 1, x + width + 1, y + 6, 0xFF0A080C);
        if (filled > 0) {
            g.fillGradient(x, y, x + filled, y + 5, phase == 1 ? 0xFF9AFFE4 : phase == 2 ? 0xFFFF8040 : 0xFFF0E4C8,
                    phase == 1 ? 0xFF1C9C84 : phase == 2 ? 0xFFB00820 : 0xFF8A0C1E);
            g.fill(x, y, x + filled, y + 1, 0xFFFFFFFF);
        }
        Boss boss = null;
        for (Boss other : BOSSES.values()) if (other.state.phase() == phase) boss = other;
        if (boss != null && phase > 1) {
            int half = boss.state.broken() ? width / 2 : (int) (width / 2f * Mth.clamp(boss.state.posture(), 0, 1));
            int colour = boss.state.broken() && System.currentTimeMillis() / 150 % 2 == 0 ? 0xFFFFFFFF : 0xFFE8C060;
            g.fill(x + 20, y + 9, x + width - 20, y + 12, 0xB0000000);
            int reach = Math.min(half, width / 2 - 21);
            if (reach > 0) g.fill(x + width / 2 - reach, y + 9, x + width / 2 + reach, y + 12, colour);
        }
        g.drawCenteredString(Minecraft.getInstance().font, event.getBossEvent().getName(), x + width / 2, y - 11,
                phase == 1 ? 0xFFC8FFF0 : phase == 2 ? 0xFFFFB0A0 : 0xFFF0E4C8);
    }

    private static void overlay(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.options.hideLightningFlash().get()) return;
        float strength = mc.options.screenEffectScale().get().floatValue();
        if (impact > 0) {
            int w = g.guiWidth(), h = g.guiHeight();
            g.fill(0, 0, w, h, argb(PITCH, 0.82f * strength));
            g.fillGradient(0, 0, w, h / 3, argb(BLOOD, 0.9f * strength), argb(BLOOD, 0));
            g.fillGradient(0, h * 2 / 3, w, h, argb(BLOOD, 0), argb(BLOOD, 0.9f * strength));
            g.fill(0, h / 2 - 1, w, h / 2 + 1, argb(RED, strength));
        } else if (flash > 0) {
            g.fill(0, 0, g.guiWidth(), g.guiHeight(), argb(flash > 1 ? 0xfff0f0 : CRIMSON, 0.55f * strength));
        }
    }

    static void register(IEventBus modBus) {
        modBus.addListener((EntityRenderersEvent.RegisterLayerDefinitions event) ->
                event.registerLayerDefinition(DRESS, GhostDevilClient::dress));
        modBus.addListener((RegisterGuiLayersEvent event) -> event.registerAboveAll(
                ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "ghost_flash"), (graphics, delta) -> overlay(graphics)));
        NeoForge.EVENT_BUS.addListener(GhostDevilClient::tick);
        NeoForge.EVENT_BUS.addListener(GhostDevilClient::render);
        NeoForge.EVENT_BUS.addListener(GhostDevilClient::bar);
        NeoForge.EVENT_BUS.addListener((ViewportEvent.ComputeCameraAngles event) -> {
            if (held > 0) {
                event.setYaw(heldYaw);
                event.setPitch(heldPitch);
            }
            if (shake <= 0) return;
            float t = (float) (shake - event.getPartialTick());
            float strength = Math.max(0, t) * 0.18f * Minecraft.getInstance().options.screenEffectScale().get().floatValue();
            event.setPitch(event.getPitch() + Mth.sin(t * 6.1f) * strength);
            event.setRoll(event.getRoll() + Mth.sin(t * 4.3f) * strength);
        });
        NeoForge.EVENT_BUS.addListener((ViewportEvent.ComputeFogColor event) -> {
            float crimson = sky(false), grey = sky(true);
            if (crimson > 0) {
                event.setRed(Mth.lerp(crimson, event.getRed(), 0.34f));
                event.setGreen(Mth.lerp(crimson, event.getGreen(), 0.07f));
                event.setBlue(Mth.lerp(crimson, event.getBlue(), 0.11f));
            }
            if (grey > 0) {
                event.setRed(Mth.lerp(grey, event.getRed(), 0.2f));
                event.setGreen(Mth.lerp(grey, event.getGreen(), 0.27f));
                event.setBlue(Mth.lerp(grey, event.getBlue(), 0.28f));
            }
        });
    }

    // ---- her three dresses ----

    private static final ModelLayerLocation DRESS = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "ghost_dress"), "main");

    private static LayerDefinition dress() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        // hair and what is worn in it
        part(root, "hair", 0, 0, -4.5f, -9, -4.5f, 9, 4, 9, 0, 0);
        part(root, "fall", 40, 0, -4, -5, 3.6f, 8, 13, 1, 0, 0);
        part(root, "crown", 60, 0, -5, -10.5f, -1.5f, 10, 3, 1, 0, 0);
        part(root, "right_pin", 84, 0, -5.8f, -9, -1, 1, 6, 1, 0, 0);
        part(root, "left_pin", 84, 0, 4.8f, -9, -1, 1, 6, 1, 0, 0);
        // the shroud's hood, open at the face
        part(root, "hood_top", 60, 16, -5, -10, -4.8f, 10, 2, 10, 0, 0);
        part(root, "hood_right", 100, 16, -5.4f, -8.5f, -4.6f, 1, 9, 9, 0, 0);
        part(root, "hood_left", 100, 16, 4.4f, -8.5f, -4.6f, 1, 9, 9, 0, 0);
        part(root, "hood_back", 60, 32, -5, -8.5f, 4.2f, 10, 10, 1, 0, 0);
        // robes
        part(root, "right_sleeve", 0, 16, -3.5f, 3, -2.5f, 5, 8, 5, 0, 0);
        part(root, "left_sleeve", 0, 16, -1.5f, 3, -2.5f, 5, 8, 5, 0, 0);
        part(root, "skirt", 24, 16, -5, 10, -3, 10, 12, 6, 0, 0);
        part(root, "cape", 0, 48, -5, 0, 2.6f, 10, 15, 1, 0.12f, 0);
        part(root, "right_ribbon", 8, 32, -5.5f, 1, 2, 2, 14, 1, 0.3f, 0.3f);
        part(root, "left_ribbon", 8, 32, 3.5f, 1, 2, 2, 14, 1, 0.3f, -0.3f);
        for (int i = 0; i < 3; i++) {
            part(root, "right_claw" + i, 0, 32, -2.8f + i * 1.4f, 10, -2, 1, 3, 1, 0, 0);
            part(root, "left_claw" + i, 0, 32, -0.8f + i * 1.4f, 10, -2, 1, 3, 1, 0, 0);
        }
        return LayerDefinition.create(mesh, 128, 64);
    }

    private static void part(PartDefinition root, String name, int u, int v, float x, float y, float z, float w, float h,
                             float d, float tiltX, float tiltZ) {
        root.addOrReplaceChild(name, CubeListBuilder.create().texOffs(u, v).addBox(x, y, z, w, h, d),
                PartPose.rotation(tiltX, 0, tiltZ));
    }

    /** Silk, war dress or shroud over the plain figure, and behind her whatever she has taken. */
    static class Dress<T extends LivingEntity> extends RenderLayer<T, HumanoidModel<T>> {
        private static final ResourceLocation[] GEAR = {texture("ghost_gear_1"), texture("ghost_gear_2"), texture("ghost_gear_3")};
        private static final ResourceLocation EYES = texture("ghost_eyes");
        private final ModelPart root;

        Dress(RenderLayerParent<T, HumanoidModel<T>> parent, EntityModelSet models) {
            super(parent);
            root = models.bakeLayer(DRESS);
        }

        private static ResourceLocation texture(String name) {
            return ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "textures/entity/" + name + ".png");
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, T entity, float swing, float amount,
                           float partial, float age, float yaw, float pitch) {
            if (entity.isInvisible() || !(entity instanceof GhostDevil devil)) return;
            HumanoidModel<T> model = getParentModel();
            int phase = Mth.clamp(devil.phase(), 1, 3);
            VertexConsumer gear = buffers.getBuffer(RenderType.entityCutoutNoCull(GEAR[phase - 1]));
            if (phase == 3) {
                hang(pose, gear, light, model.head, "hood_top", "hood_right", "hood_left", "hood_back");
                hang(pose, gear, light, model.body, "skirt", "cape", "right_ribbon", "left_ribbon");
                hang(pose, gear, light, model.rightArm, "right_sleeve", "right_claw0", "right_claw1", "right_claw2");
                hang(pose, gear, light, model.leftArm, "left_sleeve", "left_claw0", "left_claw1", "left_claw2");
            } else {
                hang(pose, gear, light, model.head, "hair", "fall", "right_pin");
                if (phase == 1) hang(pose, gear, light, model.head, "crown", "left_pin");
                hang(pose, gear, light, model.body, "skirt", "right_ribbon", "left_ribbon");
                hang(pose, gear, light, model.rightArm, "right_sleeve");
                hang(pose, gear, light, model.leftArm, "left_sleeve");
            }
            if (phase > 1) {
                // her eyes show through the dark
                model.renderToBuffer(pose, buffers.getBuffer(RenderType.eyes(EYES)), 0xF000F0, OverlayTexture.NO_OVERLAY);
            }
            ItemStack taken = devil.stolen();
            if (phase == 3 && !taken.isEmpty()) {
                pose.pushPose();
                model.body.translateAndRotate(pose);
                pose.translate(-0.75, -0.35 + Math.sin(age * 0.1) * 0.08, 0.45);
                pose.mulPose(Axis.ZP.rotationDegrees(180));
                pose.mulPose(Axis.YP.rotationDegrees(Mth.sin(age * 0.05f) * 30));
                pose.scale(0.9f, 0.9f, 0.9f);
                Minecraft.getInstance().getItemRenderer().renderStatic(taken, ItemDisplayContext.FIXED, 0xF000F0,
                        OverlayTexture.NO_OVERLAY, pose, buffers, entity.level(), entity.getId());
                pose.popPose();
            }
        }

        private void hang(PoseStack pose, VertexConsumer buffer, int light, ModelPart on, String... names) {
            pose.pushPose();
            on.translateAndRotate(pose);
            for (String name : names) root.getChild(name).render(pose, buffer, light, OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
    }
}
