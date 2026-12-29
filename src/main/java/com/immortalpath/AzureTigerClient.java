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
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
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
 * Everything seen of the Azure Tiger: meridians and bracers, the shapes of his blows, his health and posture bars
 * and the night he calls. Purely for show, capped, and dropped when the server stops speaking of him.
 */
class AzureTigerClient {
    private static final int MAX_EFFECTS = 64, SILENCE = 40;
    private static final int AZURE = 0x22b8f0, PALE = 0xbff2ff, IVORY = 0xfffbe8, OCHRE = 0xc8913a;
    private static final int SILVER = 0xc8d4ff, NIGHT = 0x3b3488, VOID = 0x08061a, RED = 0xe03028;
    /** Metal, wood, water, fire, earth. */
    private static final int[] ELEMENTS = {0xf2c14a, 0x4fc25a, 0x3a8ae8, 0xe8502a, OCHRE};

    private static final class Boss {
        AzureTiger.State state;
        long heard;
        float night;
    }

    private static final class Fx {
        final AzureTiger.Effect e;
        final AzureTiger.Fx kind;
        int age;

        Fx(AzureTiger.Effect e, AzureTiger.Fx kind) {
            this.e = e;
            this.kind = kind;
        }
    }

    private static final Map<Integer, Boss> BOSSES = new HashMap<>();
    private static final List<Fx> EFFECTS = new ArrayList<>();
    private static ClientLevel world;
    private static int shake, flash;

    // ---- hearing from the server ----

    static void accept(AzureTiger.Effect e) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || e.kind() < 0 || e.kind() >= AzureTiger.Fx.values().length) return;
        refresh(level);
        AzureTiger.Fx kind = AzureTiger.Fx.values()[e.kind()];
        if (kind == AzureTiger.Fx.CLEAR) {
            EFFECTS.removeIf(fx -> fx.e.source() == e.source());
            return;
        }
        var player = Minecraft.getInstance().player;
        boolean near = player != null && player.position().distanceToSqr(e.at()) < 40 * 40;
        if (near && kind == AzureTiger.Fx.FLASH) {
            flash = 4;
            shake = 9;
            return;
        }
        if (near && (kind == AzureTiger.Fx.FISSURES || kind == AzureTiger.Fx.CRATER || kind == AzureTiger.Fx.BREAK)) shake = 6;
        if (EFFECTS.size() >= MAX_EFFECTS) EFFECTS.remove(0);
        EFFECTS.add(new Fx(e, kind));
    }

    static void accept(AzureTiger.State state) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        refresh(level);
        if (!state.fighting()) {
            BOSSES.remove(state.boss());
            EFFECTS.removeIf(fx -> fx.e.source() == state.boss());
            return;
        }
        Boss boss = BOSSES.computeIfAbsent(state.boss(), id -> new Boss());
        boss.state = state;
        boss.heard = level.getGameTime();
    }

    static boolean starlit(Entity entity) {
        Boss boss = BOSSES.get(entity.getId());
        return boss != null && boss.state.phase() == 2;
    }

    private static void refresh(ClientLevel level) {
        if (level == world) return;
        world = level;
        BOSSES.clear();
        EFFECTS.clear();
        shake = flash = 0;
    }

    private static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            world = null;
            BOSSES.clear();
            EFFECTS.clear();
            shake = flash = 0;
            return;
        }
        refresh(mc.level);
        if (mc.isPaused()) return;
        if (shake > 0) shake--;
        if (flash > 0) flash--;
        long now = mc.level.getGameTime();
        for (Iterator<Map.Entry<Integer, Boss>> it = BOSSES.entrySet().iterator(); it.hasNext(); ) {
            var entry = it.next();
            Boss boss = entry.getValue();
            int id = entry.getKey();
            Entity entity = mc.level.getEntity(id);
            if (now - boss.heard > SILENCE || entity == null || !entity.isAlive()) {
                EFFECTS.removeIf(fx -> fx.e.source() == id);
                it.remove();
                continue;
            }
            float wanted = boss.state.phase() == 2 && boss.state.transition() < AzureTiger.TRANSITION - 24 ? 1 : 0;
            boss.night += Mth.clamp(wanted - boss.night, -0.04f, 0.04f);
        }
        EFFECTS.removeIf(fx -> ++fx.age >= fx.e.ticks());
    }

    private static float night() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return 0;
        float deepest = 0;
        for (Boss boss : BOSSES.values()) {
            float near = (float) Mth.clamp((56 - mc.player.position().distanceTo(boss.state.at())) / 8, 0, 1);
            deepest = Math.max(deepest, boss.night * near);
        }
        return deepest;
    }

    // ---- shapes ----

    /** A tapering ribbon along part of a circle: the trail a fist or foot leaves. */
    private static void arc(BufferBuilder solid, BufferBuilder glow, Matrix4f m, Vec3 centre, double facing, double half,
                            double radius, double height, double drawn, float alpha, int colour, int edge) {
        int steps = 22;
        for (int i = 0; i < steps * drawn; i++) {
            double k = (i + 0.5) / steps, a = facing - half + 2 * half * i / steps, c = facing - half + 2 * half * (i + 1) / steps;
            double width = radius * 0.45 * Math.sin(Math.PI * Math.min(0.95, k));
            float fade = alpha * (float) (0.3 + 0.7 * k);
            quad(solid, m, polar(centre, a, radius - width, height), polar(centre, c, radius - width, height),
                    polar(centre, c, radius, height + 0.1), polar(centre, a, radius, height + 0.1), argb(colour, 0), argb(colour, fade));
            beam(glow, m, polar(centre, a, radius, height + 0.1), polar(centre, c, radius, height + 0.1), 0.09 * k + 0.02,
                    argb(edge, fade), argb(edge, fade));
        }
    }

    /** A cone's edge on the floor: white can be parried. */
    private static void cone(BufferBuilder solid, Matrix4f m, Vec3 at, double facing, double half, double radius, int colour,
                             float alpha) {
        for (int i = 0; i < 12; i++) {
            double a = facing - half + 2 * half * i / 12, c = facing - half + 2 * half * (i + 1) / 12;
            quad(solid, m, polar(at, a, radius - 0.16, 0.05), polar(at, c, radius - 0.16, 0.05), polar(at, c, radius, 0.05),
                    polar(at, a, radius, 0.05), argb(colour, alpha), argb(colour, alpha));
        }
        for (int side = -1; side <= 1; side += 2) {
            beam(solid, m, at.add(0, 0.05, 0), polar(at, facing + side * half, radius, 0.05), 0.08, argb(colour, alpha * 0.3f),
                    argb(colour, alpha));
        }
    }

    /** A lifted shard of stone. */
    private static void shard(BufferBuilder b, Matrix4f m, Vec3 foot, double height, double width, double turn, float alpha) {
        Vec3 u = new Vec3(Math.cos(turn) * width, 0, Math.sin(turn) * width), v = new Vec3(-u.z, 0, u.x);
        Vec3 tip = foot.add(u.scale(0.4)).add(0, height, 0);
        Vec3[] base = {foot.add(u), foot.add(v), foot.subtract(u), foot.subtract(v)};
        for (int i = 0; i < 4; i++) {
            int shade = argb(i % 2 == 0 ? 0x7a6448 : 0x5a4a38, alpha);
            quad(b, m, base[i], base[(i + 1) % 4], tip, tip, shade, argb(OCHRE, alpha));
        }
    }

    /** An upright ring with strokes about it, for seals and bagua. */
    private static void disc(BufferBuilder b, Matrix4f m, Vec3 centre, Vec3 normal, double radius, double turn, int colour,
                             float alpha) {
        Vec3 side = normal.cross(new Vec3(0, 1, 0)).normalize(), up = side.cross(normal).normalize();
        for (int i = 0; i < 24; i++) {
            double a = turn + Math.PI * 2 * i / 24, c = turn + Math.PI * 2 * (i + 1) / 24;
            for (double r : new double[]{radius, radius * 0.6}) {
                beam(b, m, centre.add(side.scale(Math.cos(a) * r)).add(up.scale(Math.sin(a) * r)),
                        centre.add(side.scale(Math.cos(c) * r)).add(up.scale(Math.sin(c) * r)), 0.07,
                        argb(colour, alpha), argb(colour, alpha));
            }
            if (i % 3 == 0) {
                Vec3 out = side.scale(Math.cos(a)).add(up.scale(Math.sin(a)));
                beam(b, m, centre.add(out.scale(radius * 0.68)), centre.add(out.scale(radius * 0.92)), 0.12,
                        argb(colour, alpha), argb(colour, alpha));
            }
        }
    }

    private static void draw(BufferBuilder solid, BufferBuilder glow, Matrix4f m, Fx fx, Vec3 camera, float partial) {
        AzureTiger.Effect e = fx.e;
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
        switch (fx.kind) {
            case COIL, CLAWS -> {
                int colour = e.extra() == 2 ? SILVER : AZURE;
                for (int hand = -1; hand <= 1; hand += 2) {
                    if (fx.kind == AzureTiger.Fx.COIL && hand < 0) continue;
                    Vec3 fist = body.add(side.scale(hand * 0.55)).add(flat.scale(0.35)).add(0, 1.2, 0);
                    Vec3 last = null;
                    for (int j = 0; j <= 20; j++) {
                        double a = t * 0.8 + j * 0.55, r = 0.42 * (1 - j / 30.0);
                        Vec3 p = fist.add(side.scale(Math.cos(a) * r)).add(0, Math.sin(a) * r, 0).subtract(flat.scale(j * 0.05));
                        if (last != null) beam(solid, m, last, p, 0.09 * (1 - j / 24.0), argb(colour, 0.9f), argb(PALE, 0.5f));
                        last = p;
                    }
                    if (fx.kind == AzureTiger.Fx.CLAWS) {
                        for (int claw = -1; claw <= 1; claw++) {
                            Vec3 root = fist.add(side.scale(claw * 0.16));
                            beam(glow, m, root, root.add(flat.scale(0.75)).add(0, 0.25 * k, 0), 0.07, argb(IVORY, 1), argb(AZURE, 0));
                        }
                    }
                }
            }
            case CONE_WARN -> cone(solid, m, at, facing, e.extra() == 1 ? 0.38 : 1.2, size, e.extra() == 1 ? RED : 0xffffff,
                    0.35f + 0.5f * k);
            case SLASH -> {
                boolean round = e.extra() == 2;
                int colour = e.extra() == 1 ? SILVER : AZURE;
                double drawn = Math.min(1, t / 3);
                arc(solid, glow, m, at, round ? facing + t * 0.3 : facing, round ? Math.PI : 1.3, size * 0.85, 1.4, drawn, fade,
                        colour, IVORY);
                arc(solid, glow, m, at, facing, round ? Math.PI : 1.0, size * 0.65, 1.0, drawn, fade * 0.7f, colour, PALE);
            }
            case RUNES -> {
                float alpha = Mth.clamp(Math.min(t / 8, (life - t) / 10), 0, 1);
                for (int i = 0; i < 5; i++) {
                    double a = t * 0.08 + i * Math.PI * 2 / 5;
                    Vec3 centre = polar(body, a, size, 1.3 + Math.sin(t * 0.1 + i) * 0.2);
                    Vec3 normal = new Vec3(Math.cos(a), 0, Math.sin(a));
                    disc(solid, m, centre, normal, 0.38, t * 0.1, ELEMENTS[i], alpha);
                    beam(glow, m, centre.add(0, -0.14, 0), centre.add(0, 0.14, 0), 0.08, argb(IVORY, alpha), argb(IVORY, alpha));
                }
            }
            case FIRE -> {
                for (int i = 0; i < 9; i++) {
                    double a = facing - 0.95 + i * 1.9 / 8, r = size * Math.min(1, t / 5) * (0.55 + 0.45 * ((i % 3) / 2.0));
                    Vec3 foot = polar(at, a, r, 0);
                    beam(solid, m, foot, foot.add(0, 1.6 * fade + 0.2, 0), 0.5 * fade, argb(0xe8502a, fade), argb(0xf2c14a, 0));
                    beam(glow, m, foot, foot.add(0, 0.9 * fade, 0), 0.18 * fade, argb(IVORY, fade), argb(0xf2c14a, 0));
                }
                cone(solid, m, at, facing, 0.98, size, 0xe8502a, fade);
            }
            case EARTH -> {
                for (double d = 1.2; d < size * Math.min(1, t / 6); d += 1.1) {
                    shard(solid, m, at.add(flat.scale(d)).add(side.scale(Math.sin(d * 7) * 0.25)), 1.1 * fade + 0.1, 0.35,
                            d * 3, Math.min(1, fade * 2));
                }
            }
            case METAL -> arc(solid, glow, m, at, facing, 1.35, size * Math.min(1, 0.4 + t / 5), 1.2, 1, fade, 0xf2c14a, IVORY);
            case LANES -> {
                float alpha = 0.3f + 0.6f * k;
                int lanes = e.extra() == 0 ? 1 : 0;
                for (int i = -lanes; i <= lanes; i++) {
                    Vec3 line = AzureTiger.turned(flat, i * 25);
                    double half = e.extra() == 1 ? 2.4 : e.extra() == 2 ? 0.9 : 0.8;
                    Vec3 across = new Vec3(-line.z, 0, line.x);
                    for (int edge = -1; edge <= 1; edge += 2) {
                        // the fissures are red, to be jumped; the haymaker's road is white, to be parried
                        int colour = argb(e.extra() == 1 ? 0xffffff : RED, alpha);
                        beam(solid, m, at.add(0, 0.05, 0).add(across.scale(edge * half)),
                                at.add(0, 0.05, 0).add(line.scale(size)).add(across.scale(edge * half)), 0.1, colour, colour);
                    }
                }
            }
            case FISSURES -> {
                double front = Math.min(size, t);
                for (int i = -1; i <= 1; i++) {
                    Vec3 line = AzureTiger.turned(flat, i * 25);
                    for (double d = 1; d <= front; d += 0.8) {
                        float age = (float) (t - d);
                        float alpha = Mth.clamp(1 - age / 9, 0, 1);
                        shard(solid, m, at.add(line.scale(d)), 0.3 + 1.1 * alpha, 0.38, d * 5 + i, alpha);
                    }
                    Vec3 tip = at.add(line.scale(front));
                    beam(glow, m, tip, tip.add(0, 1.6, 0), 0.4, argb(PALE, fade), argb(AZURE, 0));
                }
                double r = Math.min(7, t * 0.7);
                if (t < 11) ring(solid, m, at, Math.max(0, r - 0.6), r, 0.2, argb(OCHRE, 0), argb(AZURE, 0.9f));
            }
            case FLASH_RING -> {
                Vec3 chest = body.add(flat.scale(0.4)).add(0, 1.5, 0);
                disc(solid, m, chest, flat, size * (1.2 - 0.6 * k), t * 0.2, IVORY, 1);
                sphere(glow, m, chest, 0.25 + 0.1 * Math.sin(t * 2), 0, Math.PI, argb(IVORY, 0.9f), argb(0xffffff, 0.6f));
            }
            case CRATER -> {
                float alpha = Mth.clamp(fade * 3, 0, 1);
                ring(solid, m, at, 0, size * 0.8, 0.03, argb(0x1c1814, alpha * 0.8f), argb(0x1c1814, alpha * 0.3f));
                for (int i = 0; i < 10; i++) {
                    double a = i * Math.PI / 5 + 0.3;
                    shard(solid, m, polar(at, a, size * 0.8, 0), 0.6 * alpha, 0.3, a, alpha);
                }
                if (t < 8) ring(glow, m, at, t * 0.4, t * 0.4 + 0.3, 0.2, argb(AZURE, 0), argb(IVORY, 1 - t / 8));
            }
            case HEAL -> {
                for (int i = 0; i < 3; i++) {
                    double r = size * (0.4 + i * 0.3) * Math.min(1, t / 8);
                    ring(glow, m, at, r - 0.08, r, 0.2 + i * 0.5 + k, argb(0x7ae8b0, fade), argb(PALE, fade));
                }
            }
            case SPIRAL -> {
                int colour = e.extra() == 2 ? SILVER : AZURE;
                double travelled = size * Math.min(1, t / 8);
                for (int strand = 0; strand < 3; strand++) {
                    Vec3 last = null;
                    for (int j = 0; j <= 26; j++) {
                        double u = j / 26.0, a = u * Math.PI * 5 + strand * 2.1 + t * 0.4, d = travelled * u;
                        double lift = 1 + Math.sin(Math.min(1, u * 1.2) * Math.PI) * 1.6;
                        Vec3 p = at.add(flat.scale(d)).add(side.scale(Math.cos(a) * 0.9)).add(0, lift + Math.sin(a) * 0.9, 0);
                        if (last != null) beam(solid, m, last, p, 0.16 * u + 0.03, argb(colour, fade * (float) u), argb(PALE, fade));
                        last = p;
                    }
                }
            }
            case SHIELD -> {
                float alpha = Mth.clamp(Math.min(t / 6, (life - t) / 6), 0, 1);
                Vec3 centre = body.add(flat.scale(0.85)).add(0, 1.4, 0);
                disc(solid, m, centre, flat, size * 0.75, t * 0.05, 0x40e8f0, alpha);
                beam(glow, m, centre.add(side.scale(0.7)).add(0, 0.7, 0), centre.subtract(side.scale(0.7)).add(0, -0.7, 0), 0.1,
                        argb(IVORY, alpha), argb(AZURE, alpha));
                beam(glow, m, centre.add(side.scale(-0.7)).add(0, 0.7, 0), centre.add(side.scale(0.7)).add(0, -0.7, 0), 0.1,
                        argb(IVORY, alpha), argb(AZURE, alpha));
            }
            case BURST -> {
                double r = size * Math.min(1, t / 4);
                for (int i = 0; i < 3; i++) {
                    disc(solid, m, at.add(flat.scale(1 + r * (0.3 + i * 0.3))).add(0, 1.3, 0), flat, 0.4 + i * 0.35, t * 0.3,
                            i == 1 ? AZURE : IVORY, fade);
                }
                for (int i = -2; i <= 2; i++) {
                    Vec3 out = AzureTiger.turned(flat, i * 14);
                    beam(glow, m, at.add(0, 1.3, 0), at.add(out.scale(r)).add(0, 1.3, 0), 0.22 * fade, argb(IVORY, fade), argb(AZURE, 0));
                }
            }
            case DANGER -> {
                ring(solid, m, at, size - 0.18, size, 0.05, argb(RED, 0.9f), argb(RED, 0.9f));
                ring(solid, m, at, 0, size * k, 0.04, argb(RED, 0.1f), argb(RED, 0.4f));
            }
            case RING -> {
                int colour = e.extra() == 2 ? SILVER : AZURE;
                double r = 0.5 + size * Math.min(1, t / (life * 0.8));
                ring(solid, m, at, Math.max(0, r - 1.2), r, 0.15, argb(colour, 0), argb(colour, fade));
                ring(glow, m, at, r - 0.12, r, 0.2, argb(IVORY, fade), argb(IVORY, fade));
                for (int i = 0; i < 24; i++) {
                    double a = i * Math.PI / 12;
                    Vec3 foot = polar(at, a, r, 0);
                    beam(solid, m, foot, foot.add(0, 1.3 * fade, 0), 0.18, argb(colour, fade * 0.8f), argb(colour, 0));
                }
            }
            case SHEEN -> figure(glow, m, body, flat, 2.5, argb(0x8fb0a0, 0.55f * fade));
            case BREAK -> {
                Vec3 centre = body.add(0, 1.3, 0);
                for (int i = 0; i < 14; i++) {
                    double a = i * Math.PI * 2 / 14;
                    Vec3 out = side.scale(Math.cos(a)).add(0, Math.sin(a), 0);
                    beam(glow, m, centre.add(out.scale(size * k)), centre.add(out.scale(size * k + 0.9)), 0.14 * fade,
                            argb(0xf2c14a, fade), argb(IVORY, 0));
                }
                ring(solid, m, body, size * k * 0.8, size * k, 0.1, argb(0xf2c14a, 0), argb(0xf2c14a, fade));
            }
            case ARMOR -> {
                float alpha = Mth.clamp(Math.min(t / 14, (life - t) / 4), 0, 1);
                Vec3 centre = body.add(0, 1.2, 0);
                sphere(solid, m, centre, size, 0, Math.PI, argb(SILVER, alpha * 0.14f), argb(NIGHT, alpha * 0.28f));
                Random stars = new Random(5);
                for (int i = 0; i < 40; i++) {
                    Vec3 p = onSphere(centre, size, stars.nextDouble() * Math.PI, stars.nextDouble() * 6.28 + t * 0.05);
                    float twinkle = alpha * (0.5f + 0.5f * Mth.sin(t * 0.5f + i));
                    beam(glow, m, p.add(0, -0.06, 0), p.add(0, 0.06, 0), 0.08, argb(IVORY, twinkle), argb(IVORY, twinkle));
                }
            }
            case CLONE -> {
                figure(solid, m, at, flat, 2.62, argb(SILVER, 0.55f));
                figure(solid, m, at, flat, 2.45, argb(VOID, 0.88f));
                Vec3 fist = at.add(flat.scale(0.9)).add(0, 1.5, 0);
                beam(solid, m, at.add(0, 1.5, 0), fist, 0.3, argb(VOID, 0.8f), argb(SILVER, 0.8f));
                cone(solid, m, at, facing, 0.98, 5, 0xffffff, 0.2f + 0.5f * k);
            }
            case CLAW_SLASH -> {
                double drawn = Math.min(1, t / 3);
                for (int claw = 0; claw < 3; claw++) {
                    arc(solid, glow, m, at, facing, 0.98, size - claw * 0.9, 1.7 - claw * 0.45, drawn, fade, SILVER, IVORY);
                }
            }
            case STREAK -> {
                for (int i = 0; i < 3; i++) {
                    Vec3 feet = at.add(way.scale(i / 3.0));
                    figure(solid, m, feet, flat, 2.4, argb(VOID, fade * (0.3f + i * 0.2f)));
                }
                jagged(glow, m, at.add(0, 1.3, 0), at.add(way).add(0, 1.3, 0), 8, 0.4, 0.07, argb(PALE, fade), seed);
            }
            case RETICLE -> {
                // red: nothing parries a falling star
                ring(solid, m, at, size - 0.18, size, 0.06, argb(RED, 0.9f), argb(RED, 0.9f));
                double r = size * (e.extra() == 1 ? 0.7 : 1 - 0.75 * k);
                ring(glow, m, at, r - 0.14, r, 0.08, argb(SILVER, 1), argb(IVORY, 1));
                ring(glow, m, at, r * 0.45, r * 0.45 + 0.1, 0.08, argb(SILVER, 0.9f), argb(SILVER, 0.9f));
                for (int i = 0; i < 4; i++) {
                    double a = t * 0.1 + i * Math.PI / 2;
                    beam(glow, m, polar(at, a, r * 0.6, 0.09), polar(at, a, r * 1.15, 0.09), 0.12, argb(IVORY, 1), argb(SILVER, 0.6f));
                }
            }
            case DOME -> {
                double grow = Math.min(1, t / 6);
                float alpha = Mth.clamp(1.2f - k * 1.2f, 0, 1);
                sphere(solid, m, at, size * grow, 0, Math.PI / 2, argb(SILVER, alpha * 0.2f), argb(NIGHT, alpha * 0.38f));
                sphere(glow, m, at, size * grow * 0.6, 0, Math.PI / 2, argb(IVORY, alpha * 0.6f), argb(SILVER, alpha * 0.35f));
                ring(glow, m, at, size * grow + t * 0.3 - 0.4, size * grow + t * 0.3, 0.2, argb(SILVER, 0), argb(IVORY, alpha));
                for (int i = 0; i < 8; i++) {
                    Vec3 tip = polar(at, i * Math.PI / 4, 11 * grow, 0.5);
                    beam(solid, m, polar(at, i * Math.PI / 4, 4 * grow, 0.5), tip, 0.5 * alpha, argb(SILVER, alpha), argb(AZURE, 0));
                    beam(glow, m, at.add(0, 0.5, 0), tip, 0.16 * alpha, argb(IVORY, alpha), argb(IVORY, 0));
                }
            }
            case CRESCENT -> {
                double distance = size * Math.min(1, t / life), half = 2 + distance * 0.1;
                float alpha = Math.min(1, fade * 3);
                for (int i = 0; i < 16; i++) {
                    double u = 2.0 * i / 16 - 1, v = 2.0 * (i + 1) / 16 - 1;
                    Vec3 a = at.add(flat.scale(distance - u * u * 2)).add(side.scale(u * half));
                    Vec3 c = at.add(flat.scale(distance - v * v * 2)).add(side.scale(v * half));
                    double ha = 1.3 * (1 - u * u) + 0.15, hc = 1.3 * (1 - v * v) + 0.15;
                    for (int up = -1; up <= 1; up += 2) {
                        quad(solid, m, a.add(0, 1.3 + up * ha, 0), c.add(0, 1.3 + up * hc, 0), c.add(flat.scale(-1.4)).add(0, 1.3, 0),
                                a.add(flat.scale(-1.4)).add(0, 1.3, 0), argb(NIGHT, alpha), argb(VOID, 0));
                        beam(glow, m, a.add(0, 1.3 + up * ha, 0), c.add(0, 1.3 + up * hc, 0), 0.16, argb(IVORY, alpha), argb(SILVER, alpha));
                    }
                }
            }
            case TWIN_RINGS -> {
                Vec3 behind = body.subtract(flat.scale(0.7)).add(0, 1.8, 0);
                double apart = 1.6 * (1 - k) + 0.3;
                disc(solid, m, behind.add(side.scale(apart)), flat, size * (0.5 + 0.5 * k), t * 0.15, AZURE, 1);
                disc(solid, m, behind.subtract(side.scale(apart)), flat, size * (0.5 + 0.5 * k), -t * 0.15, SILVER, 1);
                // day in the left fist, night in the right
                sphere(glow, m, body.subtract(side.scale(0.7)).add(0, 1.2, 0), 0.2 + 0.35 * k, 0, Math.PI, argb(IVORY, 0.9f), argb(AZURE, 0.7f));
                sphere(solid, m, body.add(side.scale(0.7)).add(0, 1.2, 0), 0.2 + 0.35 * k, 0, Math.PI, argb(SILVER, 0.9f), argb(VOID, 0.8f));
                cone(solid, m, at, facing - 1.22, 0.04, 24, RED, 0.6f);
                cone(solid, m, at, facing, 1.22, 8, RED, 0.3f + 0.4f * k);
            }
            case BEAM -> {
                double turning = Mth.clamp(t, 0, 30);
                Vec3 line = AzureTiger.turned(flat, -70 + turning * 140 / 30);
                Vec3 across = new Vec3(-line.z, 0, line.x);
                float alpha = Mth.clamp((life - t) / 5, 0, 1);
                Vec3 from = at.add(line.scale(0.8)).add(0, 1.4, 0), to = at.add(line.scale(size)).add(0, 1.4, 0);
                beam(solid, m, from, to, 2.6, argb(NIGHT, alpha * 0.45f), argb(NIGHT, alpha * 0.3f));
                beam(glow, m, from, to, 0.7, argb(IVORY, alpha), argb(PALE, alpha));
                for (int strand = 0; strand < 2; strand++) {
                    Vec3 last = null;
                    for (int j = 0; j <= 40; j++) {
                        double u = j / 40.0, a = u * 22 - t * 1.1 + strand * Math.PI;
                        Vec3 p = from.lerp(to, u).add(across.scale(Math.cos(a) * 1.3)).add(0, Math.sin(a) * 1.3, 0);
                        if (last != null) {
                            int colour = argb(strand == 0 ? AZURE : SILVER, alpha);
                            beam(solid, m, last, p, 0.28, colour, colour);
                        }
                        last = p;
                    }
                }
                sphere(glow, m, to, 1.4, 0, Math.PI, argb(IVORY, alpha * 0.8f), argb(SILVER, alpha * 0.4f));
            }
            case STARFALL -> {
                float alpha = Mth.clamp(Math.min(t / 6, (life - t) / 6), 0, 1);
                Random stars = new Random(9);
                for (int i = 0; i < 26; i++) {
                    double a = stars.nextDouble() * 6.28, r = stars.nextDouble() * size, drop = (t * 0.06 + stars.nextDouble()) % 1;
                    Vec3 top = polar(body, a, r * (1 - drop), 9 - drop * 7.5);
                    beam(glow, m, top, top.add(0, -1.1, 0), 0.07, argb(SILVER, 0), argb(IVORY, alpha));
                }
                ring(glow, m, body, 1.3, 1.45, 0.06, argb(SILVER, alpha), argb(SILVER, alpha));
            }
            case FLOWERS -> {
                // three flowers gather at the summit, open, and shatter
                double open = Math.min(1, t / 8), burst = Math.max(0, t - 9);
                for (int i = -1; i <= 1; i++) {
                    Vec3 centre = body.add(side.scale(i * 0.85 * (1 + burst * 0.3))).add(0, 3.1 + (i == 0 ? 0.35 : 0) + burst * 0.15, 0);
                    for (int petal = 0; petal < 8; petal++) {
                        double a = petal * Math.PI / 4 + t * 0.06;
                        Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a));
                        Vec3 tip = centre.add(out.scale(0.5 * open + burst * 0.35)).add(0, 0.22 * open, 0);
                        Vec3 wide = new Vec3(-out.z, 0, out.x).scale(0.14);
                        Vec3 mid = centre.lerp(tip, 0.55);
                        quad(solid, m, centre, mid.add(wide), tip, mid.subtract(wide), argb(IVORY, fade + 0.2f), argb(SILVER, fade + 0.2f));
                    }
                    sphere(glow, m, centre, 0.12, 0, Math.PI, argb(0xffe890, 1), argb(0xffe890, 1));
                }
            }
            case PIERCE -> {
                Vec3 from = at.add(flat.scale(0.6)).add(0, 1.4, 0);
                Vec3 to = at.add(flat.scale(Math.min(size, t * 5))).add(0, 1.4, 0);
                beam(solid, m, from, to, 0.55 * fade, argb(RED, fade), argb(RED, fade));
                beam(glow, m, from, to, 0.18, argb(IVORY, fade), argb(IVORY, fade));
                for (int i = 1; i <= 3; i++) {
                    disc(solid, m, from.lerp(to, i / 3.5), flat, 0.3 + k * i * 0.4, t * 0.4, 0xf2c14a, fade);
                }
            }
            default -> {}
        }
    }

    private static void render(RenderLevelStageEvent event) {
        boolean sky = event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY;
        if (!sky && event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER) return;
        if (BOSSES.isEmpty() && EFFECTS.isEmpty()) return;
        float night = night();
        if (sky && night <= 0) return;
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
            flush(stars(matrix, night));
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

    /** A clear night, thick with stars. */
    private static BufferBuilder stars(Matrix4f m, float night) {
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        sphere(b, m, Vec3.ZERO, 40, 0, Math.PI, argb(0x05061c, night * 0.98f), argb(0x161c48, night * 0.94f));
        float time = (System.currentTimeMillis() % 600000) / 1000f;
        Random random = new Random(21);
        for (int i = 0; i < 520; i++) {
            Vec3 at = new Vec3(random.nextGaussian(), Math.abs(random.nextGaussian()) - 0.15, random.nextGaussian())
                    .normalize().scale(38);
            double size = 0.05 + Math.pow(random.nextDouble(), 4) * 0.22;
            Vec3 side = at.cross(new Vec3(0, 1, 0)).normalize().scale(size), up = side.cross(at).normalize().scale(size);
            int colour = argb(i % 7 == 0 ? AZURE : i % 5 == 0 ? 0xffe8c0 : SILVER, night * (0.6f + 0.4f * Mth.sin(time * 2 + i)));
            quad(b, m, at.add(side), at.add(up), at.subtract(side), at.subtract(up), colour, colour);
        }
        return b;
    }

    // ---- bars and flash ----

    /** His health, and under it the slim gold of his posture. */
    private static void bar(CustomizeGuiOverlayEvent.BossEventProgress event) {
        if (!(event.getBossEvent().getName().getContents() instanceof TranslatableContents name)
                || !name.getKey().startsWith("bossbar.immortalpath.azure_")) return;
        event.setCanceled(true);
        event.setIncrement(28);
        boolean night = name.getKey().endsWith("2");
        GuiGraphics g = event.getGuiGraphics();
        int x = event.getX(), y = event.getY(), width = 182;
        int filled = (int) (width * Mth.clamp(event.getBossEvent().getProgress(), 0, 1));
        g.fill(x - 3, y - 3, x + width + 3, y + 8, night ? 0xFF26205E : 0xFF1C5A70);
        g.fill(x - 1, y - 1, x + width + 1, y + 6, 0xFF0A0A18);
        if (filled > 0) {
            g.fillGradient(x, y, x + filled, y + 5, night ? 0xFFDCE4FF : 0xFF9AF0FF, night ? 0xFF5A58C0 : 0xFF1490C0);
            g.fill(x, y, x + filled, y + 1, 0xFFFFFFFF);
        }
        Boss boss = null;
        for (Boss other : BOSSES.values()) if (other.state.phase() == (night ? 2 : 1)) boss = other;
        if (boss != null) {
            // posture fills from the middle outward, and flashes when it breaks
            int half = boss.state.broken() ? width / 2 : (int) (width / 2f * Mth.clamp(boss.state.posture(), 0, 1));
            int colour = boss.state.broken() && System.currentTimeMillis() / 150 % 2 == 0 ? 0xFFFFFFFF : 0xFFF2C14A;
            g.fill(x + 20, y + 9, x + width - 20, y + 12, 0xB0000000);
            int reach = Math.min(half, width / 2 - 21);
            if (reach > 0) g.fill(x + width / 2 - reach, y + 9, x + width / 2 + reach, y + 12, colour);
        }
        g.drawCenteredString(Minecraft.getInstance().font, event.getBossEvent().getName(), x + width / 2, y - 11,
                night ? 0xFFDCE4FF : 0xFFBFF2FF);
    }

    private static void overlay(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (flash <= 0 || mc.options.hideGui || mc.options.hideLightningFlash().get()) return;
        float strength = mc.options.screenEffectScale().get().floatValue();
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), argb(0xe0f4ff, Math.min(1, flash / 4f) * 0.65f * strength));
    }

    static void register(IEventBus modBus) {
        modBus.addListener((EntityRenderersEvent.RegisterLayerDefinitions event) ->
                event.registerLayerDefinition(BODY, AzureTigerClient::body));
        modBus.addListener((RegisterGuiLayersEvent event) -> event.registerAboveAll(
                ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "azure_flash"), (graphics, delta) -> overlay(graphics)));
        NeoForge.EVENT_BUS.addListener(AzureTigerClient::tick);
        NeoForge.EVENT_BUS.addListener(AzureTigerClient::render);
        NeoForge.EVENT_BUS.addListener(AzureTigerClient::bar);
        NeoForge.EVENT_BUS.addListener((ViewportEvent.ComputeCameraAngles event) -> {
            if (shake <= 0) return;
            float t = (float) (shake - event.getPartialTick());
            float strength = Math.max(0, t) * 0.2f * Minecraft.getInstance().options.screenEffectScale().get().floatValue();
            event.setPitch(event.getPitch() + Mth.sin(t * 6.1f) * strength);
            event.setRoll(event.getRoll() + Mth.sin(t * 4.3f) * strength);
        });
        NeoForge.EVENT_BUS.addListener((ViewportEvent.ComputeFogColor event) -> {
            float night = night();
            if (night <= 0) return;
            event.setRed(Mth.lerp(night, event.getRed(), 0.07f));
            event.setGreen(Mth.lerp(night, event.getGreen(), 0.09f));
            event.setBlue(Mth.lerp(night, event.getBlue(), 0.24f));
        });
    }

    // ---- meridians, sash and bracers ----

    private static final ModelLayerLocation BODY = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "azure_body"), "main");

    private static LayerDefinition body() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        // great shoulders and chest
        part(root, "right_shoulder", 0, 0, -3.8f, -2.6f, -2.6f, 5, 4, 5);
        part(root, "left_shoulder", 0, 0, -1.2f, -2.6f, -2.6f, 5, 4, 5);
        part(root, "sash", 0, 16, -4.4f, 9.4f, -2.4f, 9, 3, 5);
        part(root, "tail", 28, 16, -3, 12, -2.9f, 2, 8, 1);
        // wrapped forearms
        part(root, "right_wrap", 0, 32, -3.4f, 4, -2.4f, 5, 6, 5);
        part(root, "left_wrap", 0, 32, -1.6f, 4, -2.4f, 5, 6, 5);
        // the bracers of force about the fists
        part(root, "right_bracer", 0, 48, -4, 5.5f, -3, 6, 6, 6);
        part(root, "left_bracer", 0, 48, -2, 5.5f, -3, 6, 6, 6);
        part(root, "star", 32, 48, -0.5f, -0.5f, -0.5f, 1, 1, 1);
        return LayerDefinition.create(mesh, 64, 64);
    }

    private static void part(PartDefinition root, String name, int u, int v, float x, float y, float z, float w, float h, float d) {
        root.addOrReplaceChild(name, CubeListBuilder.create().texOffs(u, v).addBox(x, y, z, w, h, d), PartPose.ZERO);
    }

    /** The lines of force in his skin, his wraps and sash, and the gauntlets of light about his fists. */
    static class Body<T extends LivingEntity> extends RenderLayer<T, HumanoidModel<T>> {
        private static final ResourceLocation GEAR = texture("azure_gear"), DAY = texture("azure_meridians"),
                NIGHTTIME = texture("azure_meridians_night"), BRACER = texture("azure_bracer"),
                VOID_BRACER = texture("azure_bracer_night");
        private final ModelPart root;

        Body(RenderLayerParent<T, HumanoidModel<T>> parent, EntityModelSet models) {
            super(parent);
            root = models.bakeLayer(BODY);
        }

        private static ResourceLocation texture(String name) {
            return ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "textures/entity/" + name + ".png");
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, T entity, float swing, float amount,
                           float partial, float age, float yaw, float pitch) {
            if (entity.isInvisible()) return;
            HumanoidModel<T> model = getParentModel();
            boolean night = starlit(entity);
            // the meridians shine on their own
            model.renderToBuffer(pose, buffers.getBuffer(RenderType.eyes(night ? NIGHTTIME : DAY)), 0xF000F0,
                    OverlayTexture.NO_OVERLAY);
            VertexConsumer gear = buffers.getBuffer(RenderType.entityCutoutNoCull(GEAR));
            hang(pose, gear, light, model.body, "sash", "tail");
            hang(pose, gear, light, model.rightArm, "right_shoulder", "right_wrap");
            hang(pose, gear, light, model.leftArm, "left_shoulder", "left_wrap");
            VertexConsumer force = buffers.getBuffer(RenderType.entityTranslucentEmissive(night ? VOID_BRACER : BRACER));
            hang(pose, force, 0xF000F0, model.rightArm, "right_bracer");
            hang(pose, force, 0xF000F0, model.leftArm, "left_bracer");
            if (night) {
                VertexConsumer stars = buffers.getBuffer(RenderType.eyes(VOID_BRACER));
                orbit(pose, stars, model.rightArm, -1, age);
                orbit(pose, stars, model.leftArm, 1, age);
            }
        }

        /** Small stars circling a forearm. */
        private void orbit(PoseStack pose, VertexConsumer buffer, ModelPart arm, float x, float age) {
            for (int i = 0; i < 3; i++) {
                pose.pushPose();
                arm.translateAndRotate(pose);
                pose.translate(x / 16f, (6 + i * 2) / 16f, 0);
                pose.mulPose(Axis.YP.rotationDegrees(age * 9 + i * 120));
                pose.translate(5 / 16f, 0, 0);
                root.getChild("star").render(pose, buffer, 0xF000F0, OverlayTexture.NO_OVERLAY);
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
