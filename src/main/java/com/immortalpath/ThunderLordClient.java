package com.immortalpath;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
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

/**
 * Everything seen of Thunder Lord Kang: his robes and crown, the Four Axis seals, the shapes of his arts, the storm
 * he calls and his two bars. Purely for show. Effects are capped, and all of it is dropped when the server stops
 * speaking of him.
 */
class ThunderLordClient {
    private static final int MAX_EFFECTS = 64, SILENCE = 40;
    private static final int VIOLET = 0xb04cff, BRIGHT = 0xe6b4ff, WHITE = 0xfbf2ff, INK = 0x14102a, PLUM = 0x3a1c62;
    private static final int RED = 0xe03028;

    /** What is known of one Thunder Lord in the world. */
    private static final class Boss {
        ThunderLord.State state;
        long heard;
        float storm;
        final List<Vec3> anchors = new ArrayList<>();
    }

    private static final class Fx {
        final ThunderLord.Effect e;
        final ThunderLord.Fx kind;
        final int life;
        int age;

        Fx(ThunderLord.Effect e, ThunderLord.Fx kind) {
            this.e = e;
            this.kind = kind;
            // a fallen spear stands glowing for a while
            life = kind == ThunderLord.Fx.SPEAR ? e.ticks() + 18 : e.ticks();
        }
    }

    private static final Map<Integer, Boss> BOSSES = new HashMap<>();
    private static final List<Fx> EFFECTS = new ArrayList<>();
    private static ClientLevel world;
    private static int shake, flash;

    // ---- hearing from the server ----

    static void accept(ThunderLord.Effect e) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || e.kind() < 0 || e.kind() >= ThunderLord.Fx.values().length) return;
        refresh(level);
        ThunderLord.Fx kind = ThunderLord.Fx.values()[e.kind()];
        if (kind == ThunderLord.Fx.CLEAR) {
            EFFECTS.removeIf(fx -> fx.e.source() == e.source());
            return;
        }
        if (kind == ThunderLord.Fx.FLASH) {
            flash(e.at(), 4, 8);
            return;
        }
        if (kind == ThunderLord.Fx.DOME) flash(e.at(), 4, 12);
        if (kind == ThunderLord.Fx.ANCHOR) {
            Boss boss = BOSSES.get(e.source());
            if (boss != null && boss.anchors.size() < 4) boss.anchors.add(e.at());
        }
        if (EFFECTS.size() >= MAX_EFFECTS) EFFECTS.remove(0);
        EFFECTS.add(new Fx(e, kind));
    }

    static void accept(ThunderLord.State state) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        refresh(level);
        if (!state.fighting()) {
            BOSSES.remove(state.boss());
            EFFECTS.removeIf(fx -> fx.e.source() == state.boss());
            return;
        }
        Boss boss = BOSSES.computeIfAbsent(state.boss(), id -> new Boss());
        if (state.phase() == 1) boss.anchors.clear();
        boss.state = state;
        boss.heard = level.getGameTime();
    }

    private static void flash(Vec3 at, int flashTicks, int shakeTicks) {
        var player = Minecraft.getInstance().player;
        if (player == null || player.position().distanceToSqr(at) > 40 * 40) return;
        flash = flashTicks;
        shake = shakeTicks;
    }

    static boolean ascended(Entity entity) {
        Boss boss = BOSSES.get(entity.getId());
        return boss != null && boss.state.phase() == 2;
    }

    /** Nothing carries over into another world or dimension. */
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
            // the sky darkens as he rises, and clears when the fight is over
            float wanted = boss.state.phase() == 2 && boss.state.transition() < ThunderLord.TRANSITION - 20 || aloft(id) ? 1 : 0;
            boss.storm += Mth.clamp(wanted - boss.storm, -0.05f, 0.05f);
        }
        EFFECTS.removeIf(fx -> ++fx.age >= fx.life);
    }

    private static boolean aloft(int boss) {
        for (Fx fx : EFFECTS) if (fx.kind == ThunderLord.Fx.HEAVEN && fx.e.source() == boss) return true;
        return false;
    }

    /** How deep in the storm the player stands, 0 to 1. */
    private static float storm() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return 0;
        float deepest = 0;
        for (Boss boss : BOSSES.values()) {
            double distance = mc.player.position().distanceTo(boss.state.at());
            float near = (float) Mth.clamp((56 - distance) / 8, 0, 1);
            deepest = Math.max(deepest, boss.storm * near);
        }
        return deepest;
    }

    /** The light dims while the judgment gathers. */
    private static float dip() {
        float dip = 0;
        for (Fx fx : EFFECTS) {
            if (fx.kind == ThunderLord.Fx.JUDGMENT) dip = Math.max(dip, Math.min(1, fx.age / 20f));
        }
        return dip;
    }

    /** On his throne: knees wide, arms spread over the armrests, chin lifted. */
    static void lounge(HumanoidModel<?> model) {
        model.body.xRot = model.body.yRot = 0;
        limb(model.rightLeg, -1.45f, 0.38f, 0.05f);
        limb(model.leftLeg, -1.55f, -0.16f, 0);
        limb(model.rightArm, -0.2f, 0, 0.75f);
        limb(model.leftArm, -0.85f, -0.1f, -0.5f);
        model.head.xRot = -0.22f;
        model.head.yRot = -0.08f;
        model.head.zRot = 0.2f;
        model.hat.copyFrom(model.head);
    }

    private static void limb(ModelPart part, float x, float y, float z) {
        part.xRot = x;
        part.yRot = y;
        part.zRot = z;
    }

    // ---- shapes ----

    static int argb(int rgb, float alpha) {
        return ((int) (Mth.clamp(alpha, 0, 1) * 255) << 24) | rgb;
    }

    static void vertex(BufferBuilder b, Matrix4f m, Vec3 p, int color) {
        b.addVertex(m, (float) p.x, (float) p.y, (float) p.z).setColor(color);
    }

    /** The first two corners take the first colour, the last two the second. */
    static void quad(BufferBuilder b, Matrix4f m, Vec3 p1, Vec3 p2, Vec3 p3, Vec3 p4, int c1, int c2) {
        vertex(b, m, p1, c1);
        vertex(b, m, p2, c1);
        vertex(b, m, p3, c2);
        vertex(b, m, p4, c2);
    }

    static Vec3 polar(Vec3 centre, double angle, double radius, double height) {
        return centre.add(Math.cos(angle) * radius, height, Math.sin(angle) * radius);
    }

    static void ring(BufferBuilder b, Matrix4f m, Vec3 centre, double inner, double outer, double height, int in, int out) {
        int steps = (int) Mth.clamp(outer * 5, 16, 64);
        for (int i = 0; i < steps; i++) {
            double a = Math.PI * 2 * i / steps, c = Math.PI * 2 * (i + 1) / steps;
            quad(b, m, polar(centre, a, inner, height), polar(centre, c, inner, height), polar(centre, c, outer, height),
                    polar(centre, a, outer, height), in, out);
        }
    }

    /** A thick line: two crossed ribbons, so that it has body from every side. */
    static void beam(BufferBuilder b, Matrix4f m, Vec3 from, Vec3 to, double width, int start, int end) {
        Vec3 way = to.subtract(from);
        if (way.lengthSqr() < 1.0E-6) return;
        Vec3 side = way.cross(new Vec3(0, 1, 0));
        if (side.lengthSqr() < 1.0E-6) side = new Vec3(1, 0, 0);
        side = side.normalize().scale(width / 2);
        Vec3 up = side.cross(way).normalize().scale(width / 2);
        for (Vec3 across : new Vec3[]{side, up}) {
            quad(b, m, from.subtract(across), from.add(across), to.add(across), to.subtract(across), start, end);
        }
    }

    static void jagged(BufferBuilder b, Matrix4f m, Vec3 from, Vec3 to, int segments, double wander, double width,
                               int color, long seed) {
        Random random = new Random(seed);
        Vec3 last = from;
        for (int i = 1; i <= segments; i++) {
            Vec3 next = from.lerp(to, (double) i / segments);
            if (i < segments) {
                next = next.add((random.nextDouble() - 0.5) * wander, (random.nextDouble() - 0.5) * wander * 0.4,
                        (random.nextDouble() - 0.5) * wander);
            }
            beam(b, m, last, next, width, color, color);
            last = next;
        }
    }

    /** A sphere, or a band of one, measured in angles from the top. */
    static void sphere(BufferBuilder b, Matrix4f m, Vec3 centre, double radius, double fromTop, double toBottom,
                               int top, int bottom) {
        int rings = 8, segments = 24;
        for (int i = 0; i < rings; i++) {
            double a = fromTop + (toBottom - fromTop) * i / rings, c = fromTop + (toBottom - fromTop) * (i + 1) / rings;
            for (int j = 0; j < segments; j++) {
                double d = Math.PI * 2 * j / segments, e = Math.PI * 2 * (j + 1) / segments;
                quad(b, m, onSphere(centre, radius, a, d), onSphere(centre, radius, a, e), onSphere(centre, radius, c, e),
                        onSphere(centre, radius, c, d), i < rings / 2 ? top : bottom, i + 1 < rings / 2 ? top : bottom);
            }
        }
    }

    static Vec3 onSphere(Vec3 centre, double radius, double fromTop, double around) {
        return centre.add(Math.sin(fromTop) * Math.cos(around) * radius, Math.cos(fromTop) * radius,
                Math.sin(fromTop) * Math.sin(around) * radius);
    }

    /** A solid box turned to a yaw, for the after-images. */
    private static void box(BufferBuilder b, Matrix4f m, Vec3 origin, Vec3 x, Vec3 z, double x0, double y0, double z0,
                            double x1, double y1, double z1, int color) {
        Vec3[] c = new Vec3[8];
        for (int i = 0; i < 8; i++) {
            c[i] = origin.add(x.scale((i & 1) == 0 ? x0 : x1)).add(0, (i & 2) == 0 ? y0 : y1, 0)
                    .add(z.scale((i & 4) == 0 ? z0 : z1));
        }
        int[][] faces = {{0, 1, 3, 2}, {4, 5, 7, 6}, {0, 1, 5, 4}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 3, 7, 5}};
        for (int[] f : faces) quad(b, m, c[f[0]], c[f[1]], c[f[2]], c[f[3]], color, color);
    }

    /** A blocky figure of a robed man, facing a direction. */
    static void figure(BufferBuilder b, Matrix4f m, Vec3 feet, Vec3 facing, double height, int color) {
        Vec3 z = facing.multiply(1, 0, 1).normalize();
        if (z.lengthSqr() < 0.5) z = new Vec3(0, 0, 1);
        Vec3 x = new Vec3(-z.z, 0, z.x);
        double s = height / 2;
        box(b, m, feet, x, z, -0.28 * s, 0, -0.14 * s, 0.28 * s, 0.75 * s, 0.14 * s, color);
        box(b, m, feet, x, z, -0.27 * s, 0.75 * s, -0.14 * s, 0.27 * s, 1.5 * s, 0.14 * s, color);
        box(b, m, feet, x, z, -0.55 * s, 0.75 * s, -0.14 * s, -0.29 * s, 1.5 * s, 0.14 * s, color);
        box(b, m, feet, x, z, 0.29 * s, 0.75 * s, -0.14 * s, 0.55 * s, 1.5 * s, 0.14 * s, color);
        box(b, m, feet, x, z, -0.25 * s, 1.52 * s, -0.25 * s, 0.25 * s, 2 * s, 0.25 * s, color);
    }

    /** A square seal standing in the air, facing along the normal. */
    private static void seal(BufferBuilder solid, BufferBuilder glow, Matrix4f m, Vec3 centre, Vec3 normal, double size,
                             double turn, float alpha, boolean lit) {
        Vec3 side = normal.cross(new Vec3(0, 1, 0)).normalize(), up = side.cross(normal).normalize();
        Vec3 u = side.scale(Math.cos(turn)).add(up.scale(Math.sin(turn))).scale(size);
        Vec3 v = up.scale(Math.cos(turn)).subtract(side.scale(Math.sin(turn))).scale(size);
        int face = argb(lit ? BRIGHT : VIOLET, alpha * 0.55f), edge = argb(lit ? WHITE : VIOLET, alpha);
        quad(solid, m, centre.add(u), centre.add(v), centre.subtract(u), centre.subtract(v), face, face);
        Vec3[] corners = {centre.add(u), centre.add(v), centre.subtract(u), centre.subtract(v)};
        for (int i = 0; i < 4; i++) beam(glow, m, corners[i], corners[(i + 1) % 4], size * 0.22, edge, edge);
        beam(glow, m, centre.add(u.scale(0.5)), centre.subtract(u.scale(0.5)), size * 0.16, edge, edge);
        beam(glow, m, centre.add(v.scale(0.5)), centre.subtract(v.scale(0.5)), size * 0.16, edge, edge);
    }

    /** The four seals at his back. */
    private static void halo(BufferBuilder solid, BufferBuilder glow, Matrix4f m, LivingEntity entity, Boss boss,
                             Vec3 camera, float partial) {
        float yaw = (float) Math.toRadians(Mth.rotLerp(partial, entity.yBodyRotO, entity.yBodyRot));
        Vec3 forward = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw)), side = new Vec3(-forward.z, 0, forward.x);
        Vec3 centre = entity.getPosition(partial).subtract(camera).add(0, 1.55, 0).subtract(forward.scale(0.55));
        float time = entity.tickCount + partial;
        boolean lit = boss.state.phase() == 2 && boss.state.transition() < ThunderLord.TRANSITION - 44;
        double radius = lit ? 1.25 : 0.85, size = lit ? 0.34 : 0.22;
        double turn = time * (lit ? 0.09 : 0.02);
        for (int i = 0; i < 4; i++) {
            double a = turn + i * Math.PI / 2 + Math.PI / 4;
            Vec3 at = centre.add(side.scale(Math.cos(a) * radius)).add(0, Math.sin(a) * radius, 0);
            seal(solid, glow, m, at, forward, size, -time * 0.05, lit ? 0.95f : 0.45f, lit);
        }
        if (lit) {
            // and the ring that joins them
            for (int i = 0; i < 40; i++) {
                double a = Math.PI * 2 * i / 40 - turn, c = Math.PI * 2 * (i + 1) / 40 - turn;
                beam(glow, m, centre.add(side.scale(Math.cos(a) * radius)).add(0, Math.sin(a) * radius, 0),
                        centre.add(side.scale(Math.cos(c) * radius)).add(0, Math.sin(c) * radius, 0), 0.06,
                        argb(VIOLET, 0.8f), argb(VIOLET, 0.8f));
            }
        }
    }

    private static void draw(BufferBuilder solid, BufferBuilder glow, Matrix4f m, Fx fx, Vec3 camera, float partial) {
        ThunderLord.Effect e = fx.e;
        float t = fx.age + partial, k = Mth.clamp(t / fx.life, 0, 1), fade = 1 - k;
        Vec3 at = e.at().subtract(camera), way = e.way();
        double size = e.size();
        ClientLevel level = Minecraft.getInstance().level;
        Entity source = level == null ? null : level.getEntity(e.source());
        Vec3 body = source == null ? at : source.getPosition(partial).subtract(camera);
        double facing = Math.atan2(way.z, way.x);
        long seed = e.at().hashCode() * 31L + fx.age / 2;
        switch (fx.kind) {
            case PALM_CHARGE -> {
                Vec3 side = new Vec3(-way.z, 0, way.x);
                Vec3 hand = body.add(0, 1.15, 0).add(side.scale(0.45)).subtract(way.scale(0.25));
                for (int i = 0; i < 3; i++) {
                    Vec3 last = null;
                    for (int j = 0; j <= 12; j++) {
                        double a = t * 0.9 + i * 2.1 + j * 0.5, r = 0.45 * (1 - j / 14.0) * (0.4 + k);
                        Vec3 p = hand.add(side.scale(Math.cos(a) * r)).add(0, Math.sin(a) * r, 0).add(way.scale(j * 0.03));
                        if (last != null) beam(glow, m, last, p, 0.05, argb(BRIGHT, 0.9f), argb(VIOLET, 0.6f));
                        last = p;
                    }
                }
                sphere(glow, m, hand, 0.08 + 0.16 * k, 0, Math.PI, argb(WHITE, 0.8f), argb(VIOLET, 0.6f));
                // where the wave will run: white, so it can be parried
                Vec3 floor = at.add(0, 0.05, 0);
                for (int edge = -1; edge <= 1; edge += 2) {
                    beam(solid, m, floor.add(side.scale(2 * edge)), floor.add(way.scale(16)).add(side.scale(3.9 * edge)),
                            0.08, argb(0xffffff, 0.5f), argb(0xffffff, 0.15f));
                }
            }
            case CRESCENT -> {
                int travel = Math.max(1, e.ticks());
                double distance = size * Math.min(1, t / travel), half = 2 + distance * 0.12;
                float alpha = Math.min(1, fade * 3);
                Vec3 side = new Vec3(-way.z, 0, way.x);
                for (int i = 0; i < 16; i++) {
                    double u = 2.0 * i / 16 - 1, v = 2.0 * (i + 1) / 16 - 1;
                    Vec3 a = at.add(way.scale(distance - u * u * 1.6)).add(side.scale(u * half));
                    Vec3 c = at.add(way.scale(distance - v * v * 1.6)).add(side.scale(v * half));
                    double ha = 1.1 * (1 - u * u) + 0.15, hc = 1.1 * (1 - v * v) + 0.15;
                    Vec3 back = way.scale(-0.9);
                    for (int up = -1; up <= 1; up += 2) {
                        quad(solid, m, a.add(0, 1 + up * ha, 0), c.add(0, 1 + up * hc, 0), c.add(back).add(0, 1, 0),
                                a.add(back).add(0, 1, 0), argb(VIOLET, alpha), argb(VIOLET, 0));
                        beam(glow, m, a.add(0, 1 + up * ha, 0), c.add(0, 1 + up * hc, 0), up > 0 ? 0.16 : 0.1,
                                argb(WHITE, alpha), argb(WHITE, alpha));
                    }
                }
                // scorched rings left on the ground behind it
                for (double d = 3; d < distance; d += 3.5) {
                    ring(solid, m, at.add(way.scale(d)), 0.55, 0.85, 0.04, argb(INK, fade * 0.8f), argb(VIOLET, fade * 0.5f));
                }
            }
            case RING -> {
                double r = 0.6 + size * Math.min(1, t / Math.max(1, e.ticks()));
                ring(glow, m, at, Math.max(0, r - 0.7), r, 0.08, argb(VIOLET, 0), argb(BRIGHT, fade));
                if (e.extra() == 0) {
                    for (int i = 0; i < 12; i++) {
                        double a = i * Math.PI / 6;
                        jagged(glow, m, polar(at, a, r * 0.5, 0.9), polar(at, a, r, 0.4), 4, 0.5, 0.07,
                                argb(WHITE, fade), seed + i);
                    }
                }
            }
            case SIGIL -> {
                float alpha = Math.min(1, t / 5);
                double spin = t * 0.15;
                // red, for a blow that no parry answers
                ring(solid, m, at, size - 0.12, size, 0.05, argb(RED, alpha), argb(RED, alpha));
                ring(glow, m, at, size * 0.82, size * 0.9, 0.06, argb(VIOLET, alpha), argb(VIOLET, alpha));
                ring(glow, m, at, size * 0.28, size * 0.36, 0.06, argb(BRIGHT, alpha), argb(BRIGHT, alpha));
                for (int i = 0; i < 8; i++) {
                    double a = spin + i * Math.PI / 4;
                    Vec3 across = new Vec3(-Math.sin(a), 0, Math.cos(a)).scale(size * 0.16);
                    for (int line = 0; line < 3; line++) {
                        Vec3 c = polar(at, a, size * (0.48 + line * 0.1), 0.07);
                        int gold = argb(VIOLET, alpha);
                        // whole and broken strokes, as in the eight trigrams
                        if ((i >> line & 1) == 0) {
                            beam(glow, m, c.subtract(across), c.add(across), 0.07, gold, gold);
                        } else {
                            beam(glow, m, c.subtract(across), c.subtract(across.scale(0.25)), 0.07, gold, gold);
                            beam(glow, m, c.add(across.scale(0.25)), c.add(across), 0.07, gold, gold);
                        }
                    }
                }
            }
            case PILLAR -> {
                float alpha = Math.min(1, fade * 2);
                Vec3 top = at.add(0, 10, 0);
                jagged(solid, m, top, at, 9, 1.1, 0.42, argb(VIOLET, alpha), seed);
                jagged(glow, m, top, at, 9, 1.1, 0.2, argb(WHITE, alpha), seed);
                for (int i = 0; i < 5; i++) {
                    double a = i * 1.257 + fx.age;
                    jagged(glow, m, at.add(0, 0.3, 0), polar(at, a, size * 1.1, 0.15), 4, 0.5, 0.07, argb(BRIGHT, alpha), seed + i);
                }
                double r = size * (0.4 + k);
                ring(glow, m, at, r - 0.35, r, 0.07, argb(VIOLET, 0), argb(VIOLET, alpha));
                ring(solid, m, at, 0, size * 0.7, 0.03, argb(INK, alpha * 0.7f), argb(INK, 0));
            }
            case SILHOUETTE -> {
                sphere(glow, m, body.add(0, 0.8, 0), 0.9 - 0.3 * k, 0, Math.PI, argb(VIOLET, 0.3f), argb(VIOLET, 0.15f));
                ring(glow, m, body, 1.4 - k, 1.6 - k, 0.06, argb(BRIGHT, 0.8f), argb(BRIGHT, 0));
            }
            case STREAK -> {
                for (int i = 0; i < 3; i++) {
                    float alpha = Mth.clamp(fade * (0.45f + i * 0.2f), 0, 0.85f);
                    Vec3 feet = at.add(way.scale(i / 3.0));
                    figure(solid, m, feet, way, 2, argb(INK, alpha * 0.6f));
                    figure(glow, m, feet, way, 2.1, argb(VIOLET, alpha * 0.25f));
                }
                jagged(glow, m, at.add(0, 1, 0), at.add(way).add(0, 1, 0), 8, 0.7, 0.08, argb(WHITE, fade), seed);
            }
            case CONE -> {
                float alpha = 0.35f + 0.5f * k;
                for (int i = 0; i < 12; i++) {
                    double a = facing - 1.37 + i * 2.74 / 12, c = facing - 1.37 + (i + 1) * 2.74 / 12;
                    quad(solid, m, polar(at, a, size - 0.14, 0.05), polar(at, c, size - 0.14, 0.05), polar(at, c, size, 0.05),
                            polar(at, a, size, 0.05), argb(0xffffff, alpha), argb(0xffffff, alpha));
                }
            }
            case SWIPE -> {
                double drawn = Math.min(1, t / 3);
                for (int i = 0; i < 20 * drawn; i++) {
                    double a = facing - 1.4 + i * 2.8 / 20, c = facing - 1.4 + (i + 1) * 2.8 / 20;
                    float alpha = fade * (0.3f + 0.7f * i / 20f);
                    quad(solid, m, polar(at, a, size * 0.45, 1.15), polar(at, c, size * 0.45, 1.15), polar(at, c, size, 1.15),
                            polar(at, a, size, 1.15), argb(VIOLET, 0), argb(VIOLET, alpha));
                    beam(glow, m, polar(at, a, size, 1.15), polar(at, c, size, 1.15), 0.14, argb(WHITE, alpha), argb(WHITE, alpha));
                }
            }
            case BARRIER -> {
                float alpha = Mth.clamp(Math.min(t / 5, (fx.life - t) / 5), 0, 1);
                Vec3 side = new Vec3(-way.z, 0, way.x), centre = body.add(way.scale(0.9)).add(0, 1.1, 0);
                Vec3[] corner = new Vec3[6];
                for (int i = 0; i < 6; i++) {
                    double a = t * 0.04 + i * Math.PI / 3;
                    corner[i] = centre.add(side.scale(Math.cos(a) * size * 0.6)).add(0, Math.sin(a) * size * 0.6, 0);
                }
                for (int i = 0; i < 6; i++) {
                    Vec3 a = corner[i], c = corner[(i + 1) % 6];
                    quad(solid, m, centre, a, c, centre, argb(VIOLET, alpha * 0.12f), argb(VIOLET, alpha * 0.4f));
                    beam(glow, m, a, c, 0.09, argb(BRIGHT, alpha), argb(BRIGHT, alpha));
                    beam(glow, m, centre.lerp(a, 0.45), centre.lerp(c, 0.45), 0.04, argb(VIOLET, alpha), argb(VIOLET, alpha));
                }
            }
            case TETHERS -> {
                boolean live = t > 16;
                double turned = e.extra() * Math.max(0, t - 16) * ThunderLord.TETHER_SPEED;
                float alpha = live ? Mth.clamp((fx.life - t) / 6, 0, 1) : ((int) t % 4 < 2 ? 0.85f : 0.45f);
                for (int i = 0; i < 4; i++) {
                    double a = facing + turned + i * Math.PI / 2;
                    Vec3 back = polar(body, a, 0.7, 1.7), low = polar(at, a, 2.2, 0.35), end = polar(at, a, size, 0.35);
                    double width = live ? 0.55 : 0.22;
                    // where it will lie: red on the floor, to be jumped or dashed
                    if (!live) beam(solid, m, polar(at, a, 2.2, 0.06), polar(at, a, size, 0.06), 0.3, argb(RED, alpha), argb(RED, alpha));
                    int gold = argb(VIOLET, alpha);
                    beam(solid, m, back, low, width * 0.6, gold, gold);
                    beam(solid, m, low, end, width, gold, gold);
                    if (live) {
                        beam(glow, m, low, end, 0.24, argb(WHITE, alpha), argb(WHITE, alpha));
                        jagged(glow, m, low, end, 10, 0.7, 0.07, argb(BRIGHT, alpha), seed + i);
                        ring(glow, m, end, 0, 0.7, 0.05, argb(WHITE, alpha), argb(VIOLET, 0));
                    }
                }
                ring(solid, m, at, size - 0.1, size, 0.04, argb(RED, 0.3f), argb(RED, 0.3f));
                // in his court they lock onto the four spires before they turn
                if (!live && size > ThunderLord.TETHER_LENGTH + 1) {
                    for (int i = 0; i < 4; i++) {
                        Vec3 tip = polar(at, facing + i * Math.PI / 2, size - 0.2, 20);
                        jagged(glow, m, body.add(0, 1.7, 0), tip, 14, 1.1, 0.14, argb(BRIGHT, 0.9f), seed + i);
                    }
                }
            }
            case CLONE -> {
                Vec3 side = new Vec3(-way.z, 0, way.x);
                figure(solid, m, at, way, 2 - 0.3 * k, argb(INK, 0.55f));
                figure(glow, m, at, way, 2.1 - 0.3 * k, argb(VIOLET, 0.2f + 0.3f * k));
                // the cross it will cut, red: it cannot be parried
                int red = argb(RED, 0.3f + 0.5f * k);
                for (Vec3 arm : new Vec3[]{way, side}) {
                    beam(solid, m, at.add(0, 0.05, 0).subtract(arm.scale(size)), at.add(0, 0.05, 0).add(arm.scale(size)),
                            0.2, red, red);
                }
            }
            case CROSS -> {
                Vec3 side = new Vec3(-way.z, 0, way.x);
                double reach = size * Math.min(1, t / 2);
                for (Vec3 arm : new Vec3[]{way, side}) {
                    Vec3 mid = at.add(0, 0.9, 0);
                    for (int sign = -1; sign <= 1; sign += 2) {
                        Vec3 end = mid.add(arm.scale(reach * sign));
                        quad(solid, m, mid.add(0, 0.55 * fade, 0), end, end, mid.subtract(0, 0.55 * fade, 0),
                                argb(VIOLET, fade), argb(VIOLET, fade * 0.3f));
                        beam(glow, m, mid, end, 0.14 * fade + 0.02, argb(WHITE, fade), argb(BRIGHT, 0));
                    }
                }
            }
            case VORTEX -> {
                float alpha = Mth.clamp(Math.min(t / 8, (fx.life - t) / 8), 0, 1);
                for (int disc = 0; disc < 3; disc++) {
                    double r = size * (1 - disc * 0.25), turn = t * (0.1 + disc * 0.05);
                    for (int i = 0; i < 10; i++) {
                        double a = turn + i * Math.PI / 5;
                        quad(solid, m, polar(at, a, r * 0.25, disc * 0.35), polar(at, a + 0.9, r * 0.7, disc * 0.3),
                                polar(at, a + 1.4, r, disc * 0.2), polar(at, a + 0.35, r * 0.75, disc * 0.2),
                                argb(VIOLET, alpha * 0.75f), argb(PLUM, alpha * 0.2f));
                    }
                }
                sphere(glow, m, at, 0.5, 0, Math.PI, argb(WHITE, alpha), argb(VIOLET, alpha * 0.5f));
            }
            case SPEAR -> {
                int falls = Math.max(1, e.ticks());
                Vec3 from = at.add(way.normalize().scale(6)).add(0, 18, 0);
                float falling = Math.min(1, t / falls);
                Vec3 dir = at.subtract(from).normalize();
                Vec3 tip = from.lerp(at, falling * falling);
                float alpha = t < falls ? 1 : Mth.clamp((fx.life - t) / 10, 0, 1);
                beam(solid, m, tip.subtract(dir.scale(3.4)), tip, 0.22, argb(VIOLET, alpha * 0.6f), argb(BRIGHT, alpha));
                beam(glow, m, tip.subtract(dir.scale(2.6)), tip.add(dir.scale(0.4)), 0.11, argb(WHITE, 0), argb(WHITE, alpha));
                if (t < falls) {
                    ring(solid, m, at, size - 0.1, size, 0.05, argb(RED, 0.8f), argb(RED, 0.8f));
                } else {
                    double r = size * Math.min(1.6, (t - falls) / 4);
                    ring(glow, m, at, Math.max(0, r - 0.4), r, 0.07, argb(VIOLET, 0), argb(BRIGHT, alpha));
                    for (int i = 0; i < 8; i++) {
                        Vec3 foot = polar(at, i * Math.PI / 4, r * 0.8, 0);
                        beam(solid, m, foot, foot.add(0, 0.7 * alpha, 0), 0.14, argb(0xa89878, alpha), argb(0xa89878, 0));
                    }
                }
            }
            case JUDGMENT -> {
                double charge = Math.min(1, t / Math.max(1, e.ticks()));
                // the sphere gathers overhead
                Vec3 orb = at.add(0, 9, 0);
                sphere(solid, m, orb, 0.6 + 2.6 * charge, 0, Math.PI, argb(VIOLET, 0.55f), argb(PLUM, 0.6f));
                sphere(glow, m, orb, 0.4 + 1.6 * charge, 0, Math.PI, argb(WHITE, 0.8f), argb(VIOLET, 0.6f));
                for (int i = 0; i < 6; i++) {
                    jagged(glow, m, orb, polar(at, i * 1.05 + fx.age, size * 0.6, 0.2), 8, 1.2, 0.08,
                            argb(BRIGHT, (float) charge * 0.8f), seed + i);
                }
                // the edge of what it will strike, and rings closing in upon it; beyond the red is safe
                ring(solid, m, at, size - 0.2, size, 0.06, argb(RED, 0.9f), argb(RED, 0.9f));
                ring(solid, m, at, 0, size - 0.2, 0.03, argb(RED, 0.08f), argb(RED, 0.22f));
                for (int i = 0; i < 3; i++) {
                    double phase = (t / 14 + i / 3.0) % 1;
                    double r = size * (1 - phase);
                    ring(glow, m, at, r, r + 0.2, 0.08, argb(VIOLET, (float) phase), argb(VIOLET, (float) phase));
                }
            }
            case DOME -> {
                double grow = Math.min(1, t / 6);
                float alpha = Mth.clamp(1.3f - k * 1.3f, 0, 1);
                for (int layer = 0; layer < 3; layer++) {
                    double r = size * grow * (1 - layer * 0.22);
                    sphere(layer == 2 ? glow : solid, m, at, r, 0, Math.PI / 2,
                            argb(layer == 2 ? WHITE : layer == 1 ? BRIGHT : VIOLET, alpha * (0.2f + layer * 0.1f)),
                            argb(VIOLET, alpha * 0.55f));
                }
                // the rim that runs outward, to be jumped
                if (t < 9) {
                    double r = size + t * 0.9;
                    ring(glow, m, at, r - 1.1, r, 0.25, argb(VIOLET, 0), argb(WHITE, 1));
                }
                for (int i = 0; i < 16; i++) {
                    double a = i * Math.PI / 8 + 0.2;
                    Vec3 tip = polar(at, a, size * 1.35 * grow, 0.4 + 5 * (i % 3));
                    beam(glow, m, at.add(0, 1, 0), tip, 0.3 * alpha, argb(WHITE, alpha), argb(VIOLET, 0));
                }
            }
            case ANCHOR -> {
                Vec3 from = at.add(way);
                float alpha = Mth.clamp(fade * 2, 0, 1);
                jagged(solid, m, from, at, 12, 1.4, 0.3, argb(VIOLET, alpha), seed);
                jagged(glow, m, from, at, 12, 1.4, 0.14, argb(WHITE, alpha), seed);
            }
            case HEAVEN -> {
                float alpha = Mth.clamp(Math.min(t / 10, (fx.life - t) / 10), 0, 1);
                Vec3 ahead = new Vec3(way.x, 0, way.z).normalize(), side = new Vec3(-ahead.z, 0, ahead.x);
                Vec3 behind = body.subtract(ahead.scale(1.4));
                // the column of light at his back, and the great bolt that comes down it
                beam(solid, m, behind.add(0, -1, 0), behind.add(0, 26, 0), 2.6, argb(VIOLET, alpha * 0.35f), argb(VIOLET, 0));
                beam(solid, m, behind.add(0, -1, 0), behind.add(0, 26, 0), 0.9, argb(WHITE, alpha * 0.7f), argb(BRIGHT, 0));
                jagged(glow, m, behind.add(0, 26, 0), behind.add(0, 1.5, 0), 16, 2.4, 0.22, argb(WHITE, alpha), seed);
                for (int i = 0; i < 4; i++) {
                    Vec3 from = behind.add(0, 5 + i * 3, 0);
                    Vec3 to = from.add(side.scale((i % 2 == 0 ? 1 : -1) * (3 + i))).add(0, -3, 0);
                    jagged(glow, m, from, to, 7, 1.1, 0.08, argb(BRIGHT, alpha), seed + i);
                }
                // the ribbon of lightning that winds about him
                Vec3 last = null;
                Random kink = new Random(seed);
                for (int j = 0; j <= 48; j++) {
                    double u = j / 48.0, a = t * 0.14 + u * Math.PI * 3.2, r = 0.8 + u * 1.3;
                    Vec3 p = body.add(Math.cos(a) * r, 1.9 - u * 2.2 + (kink.nextDouble() - 0.5) * 0.18, Math.sin(a) * r);
                    if (last != null) {
                        beam(solid, m, last, p, 0.17 * (1 - u * 0.5), argb(VIOLET, alpha), argb(VIOLET, alpha));
                        beam(glow, m, last, p, 0.06, argb(WHITE, alpha), argb(WHITE, alpha));
                    }
                    last = p;
                }
                // the greatsword hangs point down behind him until he calls it back
                if (t < 92) {
                    Vec3 hilt = body.subtract(ahead.scale(0.7)).add(0, 2.9 + Math.sin(t * 0.1) * 0.12, 0);
                    Vec3 guard = hilt.add(0, -0.45, 0), point = hilt.add(0, -2.5, 0);
                    beam(solid, m, hilt, guard, 0.12, argb(INK, alpha), argb(INK, alpha));
                    beam(solid, m, guard.subtract(side.scale(0.4)), guard.add(side.scale(0.4)), 0.12,
                            argb(0xf2c14a, alpha), argb(0xf2c14a, alpha));
                    quad(solid, m, guard.subtract(side.scale(0.18)), guard.add(side.scale(0.18)), point.add(side.scale(0.1)).add(0, 0.25, 0),
                            point.subtract(side.scale(0.1)).add(0, 0.25, 0), argb(0xd8dcf0, alpha), argb(0xd8dcf0, alpha));
                    quad(solid, m, point.subtract(side.scale(0.1)).add(0, 0.25, 0), point.add(side.scale(0.1)).add(0, 0.25, 0),
                            point, point, argb(0xd8dcf0, alpha), argb(0xd8dcf0, alpha));
                    jagged(glow, m, guard, point, 7, 0.16, 0.05, argb(VIOLET, alpha), seed + 9);
                }
                // cloud gathered under his feet
                for (int i = 0; i < 10; i++) {
                    double a = i * Math.PI / 5 + t * 0.02;
                    sphere(solid, m, polar(body, a, 1.3 + (i % 3) * 0.5, -0.5), 0.55 + (i % 4) * 0.14, 0, Math.PI,
                            argb(0xb48ad8, alpha * 0.28f), argb(PLUM, alpha * 0.2f));
                }
            }
            default -> {}
        }
    }

    private static void render(RenderLevelStageEvent event) {
        boolean sky = event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY;
        if (!sky && event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER) return;
        if (BOSSES.isEmpty() && EFFECTS.isEmpty()) return;
        float storm = storm();
        if (sky && storm <= 0) return;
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
        RenderSystem.depthMask(false);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        Matrix4f matrix = new Matrix4f(event.getModelViewMatrix());

        if (sky) {
            RenderSystem.disableDepthTest();
            flush(sky(matrix, storm));
            RenderSystem.enableDepthTest();
        } else {
            RenderSystem.enableDepthTest();
            // body first, then the bright lines laid over it; a second store, so both can be filled at once.
            // Ordinary blending keeps the gold gold: added light burns out to white under a day sky.
            try (ByteBufferBuilder store = new ByteBufferBuilder(1 << 18)) {
                BufferBuilder solid = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
                BufferBuilder glow = new BufferBuilder(store, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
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

    /** What stands as long as the fight does: the seals at his back and the four bolts that hold the field. */
    private static void standing(BufferBuilder solid, BufferBuilder glow, Matrix4f m, Vec3 camera, float partial) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        float time = level.getGameTime() + partial;
        for (var entry : BOSSES.entrySet()) {
            Boss boss = entry.getValue();
            if (level.getEntity(entry.getKey()) instanceof LivingEntity entity && !aloft(entry.getKey())) {
                halo(solid, glow, m, entity, boss, camera, partial);
            }
            for (Vec3 anchor : boss.anchors) {
                Vec3 foot = anchor.subtract(camera);
                jagged(glow, m, foot.add(0, 7, 0), foot, 7, 0.6, 0.1, argb(BRIGHT, 0.8f), (long) (time / 3) + anchor.hashCode());
                ring(solid, m, foot, 0.5, 0.9, 0.05, argb(VIOLET, 0.8f), argb(VIOLET, 0.2f));
            }
        }
    }

    static void flush(BufferBuilder buffer) {
        var mesh = buffer.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
    }

    /** A dome of storm violet with rolling clouds rolling across it. */
    private static BufferBuilder sky(Matrix4f m, float storm) {
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        sphere(b, m, Vec3.ZERO, 40, 0, Math.PI, argb(0x1a0c30, storm * 0.97f), argb(PLUM, storm * 0.9f));
        float time = (System.currentTimeMillis() % 600000) / 1000f;
        Random random = new Random(11);
        for (int i = 0; i < 70; i++) {
            double around = random.nextDouble() * Math.PI * 2 + time * (0.02 + random.nextDouble() * 0.03);
            double down = 0.2 + random.nextDouble() * 1.15, spread = 0.1 + random.nextDouble() * 0.14;
            for (int puff = 0; puff < 9; puff++) {
                double d = down + (random.nextDouble() - 0.5) * spread, a = around + (random.nextDouble() - 0.5) * spread * 4;
                double r = 36 - puff * 0.15, size = spread * (0.25 + random.nextDouble() * 0.35);
                Vec3 c = onSphere(Vec3.ZERO, r, d, a);
                Vec3 u = onSphere(Vec3.ZERO, r, d, a + size * 1.8).subtract(c);
                Vec3 v = onSphere(Vec3.ZERO, r, d + size * 0.6, a).subtract(c);
                // an eight-sided puff, faint at its rim
                Vec3[] rim = {c.add(u), c.add(u.scale(0.7)).add(v.scale(0.7)), c.add(v), c.subtract(u.scale(0.7)).add(v.scale(0.7)),
                        c.subtract(u), c.subtract(u.scale(0.7)).subtract(v.scale(0.7)), c.subtract(v), c.add(u.scale(0.7)).subtract(v.scale(0.7))};
                int heart = argb(puff % 4 == 3 ? 0x9a58c0 : 0x4a2c72, storm * 0.45f);
                for (int side = 0; side < 8; side++) {
                    vertex(b, m, c, heart);
                    vertex(b, m, c, heart);
                    vertex(b, m, rim[side], argb(0x24143c, 0));
                    vertex(b, m, rim[(side + 1) % 8], argb(0x24143c, 0));
                }
            }
        }
        // now and then, light inside the cloud
        if ((int) (time * 3) % 11 == 0 && !Minecraft.getInstance().options.hideLightningFlash().get()) {
            Random bolt = new Random((long) (time * 3));
            double around = bolt.nextDouble() * Math.PI * 2;
            jagged(b, m, onSphere(Vec3.ZERO, 35, 0.4, around), onSphere(Vec3.ZERO, 35, 1.2, around + 0.3), 8, 3, 0.25,
                    argb(BRIGHT, storm), bolt.nextLong());
        }
        return b;
    }

    // ---- bars and flash ----

    /** His two bars: pale violet, then deep storm violet. */
    private static void bar(CustomizeGuiOverlayEvent.BossEventProgress event) {
        if (!(event.getBossEvent().getName().getContents() instanceof TranslatableContents name)
                || !name.getKey().startsWith("bossbar.immortalpath.thunder_")) return;
        event.setCanceled(true);
        event.setIncrement(22);
        boolean second = name.getKey().endsWith("2");
        GuiGraphics g = event.getGuiGraphics();
        int x = event.getX(), y = event.getY(), width = 182;
        int filled = (int) (width * Mth.clamp(event.getBossEvent().getProgress(), 0, 1));
        g.fill(x - 3, y - 3, x + width + 3, y + 8, second ? 0xFF3A1466 : 0xFF4A3070);
        g.fill(x - 1, y - 1, x + width + 1, y + 6, 0xFF14102A);
        if (filled > 0) {
            g.fillGradient(x, y, x + filled, y + 5, second ? 0xFFF0B8FF : 0xFFF2EAFF, second ? 0xFF8A18D0 : 0xFF9A70C8);
            g.fill(x, y, x + filled, y + 1, 0xFFFFFFFF);
        }
        for (int end : new int[]{x - 6, x + width + 2}) g.fill(end, y - 1, end + 4, y + 6, second ? 0xFFC860FF : 0xFFE0D0F0);
        g.drawCenteredString(Minecraft.getInstance().font, event.getBossEvent().getName(), x + width / 2, y - 13,
                second ? 0xFFE0A0FF : 0xFFF0E4FF);
    }

    private static void overlay(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (flash <= 0 || mc.options.hideGui || mc.options.hideLightningFlash().get()) return;
        float strength = mc.options.screenEffectScale().get().floatValue();
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), argb(0xf0e2ff, Math.min(1, flash / 4f) * 0.65f * strength));
    }

    static void register(IEventBus modBus) {
        modBus.addListener((EntityRenderersEvent.RegisterLayerDefinitions event) ->
                event.registerLayerDefinition(ROBES, ThunderLordClient::robes));
        modBus.addListener((RegisterGuiLayersEvent event) -> event.registerAboveAll(
                ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "thunder_flash"), (graphics, delta) -> overlay(graphics)));
        NeoForge.EVENT_BUS.addListener(ThunderLordClient::tick);
        NeoForge.EVENT_BUS.addListener(ThunderLordClient::render);
        NeoForge.EVENT_BUS.addListener(ThunderLordClient::bar);
        NeoForge.EVENT_BUS.addListener((ViewportEvent.ComputeCameraAngles event) -> {
            if (shake <= 0) return;
            float t = (float) (shake - event.getPartialTick());
            float strength = Math.max(0, t) * 0.22f * Minecraft.getInstance().options.screenEffectScale().get().floatValue();
            event.setPitch(event.getPitch() + Mth.sin(t * 6.1f) * strength);
            event.setRoll(event.getRoll() + Mth.sin(t * 4.3f) * strength);
        });
        NeoForge.EVENT_BUS.addListener((ViewportEvent.ComputeFogColor event) -> {
            float storm = storm(), dip = dip();
            if (storm <= 0 && dip <= 0) return;
            float dim = 1 - 0.6f * dip;
            event.setRed(Mth.lerp(storm, event.getRed(), 0.26f) * dim);
            event.setGreen(Mth.lerp(storm, event.getGreen(), 0.14f) * dim);
            event.setBlue(Mth.lerp(storm, event.getBlue(), 0.4f) * dim);
        });
    }

    // ---- robes ----

    private static final ModelLayerLocation ROBES = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "thunder_robes"), "main");

    private static LayerDefinition robes() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        // the robe: to the floor and flaring, with sleeves that hang wide from the forearm
        part(root, "skirt", 0, 0, -4.6f, 10.5f, -2.7f, 9, 7, 6);
        part(root, "hem", 0, 0, -5.6f, 17, -3.4f, 11, 7, 7);
        part(root, "mantle", 36, 0, -4.8f, -0.2f, -2.7f, 10, 2, 5);
        part(root, "right_sleeve", 0, 16, -3.8f, 2, -2.8f, 6, 5, 6);
        part(root, "right_drape", 0, 16, -4.3f, 6, -3, 6, 7, 6);
        part(root, "left_sleeve", 0, 16, -2.2f, 2, -2.8f, 6, 5, 6);
        part(root, "left_drape", 0, 16, -1.7f, 6, -3, 6, 7, 6);
        // white collar crossed on the chest
        part(root, "collar", 0, 56, -2.2f, -0.3f, -2.9f, 4, 1, 1);
        part(root, "lapel", 12, 56, -0.6f, 0, -2.85f, 1, 9, 1);
        // the broad sash and its hanging tails
        part(root, "sash", 0, 32, -4.5f, 7.6f, -2.8f, 9, 4, 6);
        part(root, "tail", 32, 32, -2, 11, -3.7f, 2, 10, 1);
        part(root, "tail_two", 32, 32, 0.6f, 11, -3.6f, 1, 8, 1);
        // hair drawn up into a knot, pinned in gold, with two ribbons flying
        part(root, "knot", 0, 48, -1.5f, -11, -1.5f, 3, 3, 3);
        part(root, "crown", 16, 48, -2, -9, -2, 4, 1, 4);
        part(root, "pin", 16, 48, -3, -10, -0.5f, 6, 1, 1);
        part(root, "ribbon", 40, 48, 1, -9, 1.6f, 1, 9, 1);
        part(root, "ribbon_two", 40, 48, 3, -9, 1.2f, 1, 7, 1);
        return LayerDefinition.create(mesh, 64, 64);
    }

    private static void part(PartDefinition root, String name, int u, int v, float x, float y, float z, float w, float h, float d) {
        root.addOrReplaceChild(name, CubeListBuilder.create().texOffs(u, v).addBox(x, y, z, w, h, d), PartPose.ZERO);
    }

    /** Hangs the robes and crown on whatever the body is doing. */
    static class Robes<T extends LivingEntity> extends RenderLayer<T, HumanoidModel<T>> {
        private static final ResourceLocation WHOLE = texture("thunder_robes"), TORN = texture("thunder_robes_torn");
        private final ModelPart root;

        Robes(RenderLayerParent<T, HumanoidModel<T>> parent, EntityModelSet models) {
            super(parent);
            root = models.bakeLayer(ROBES);
        }

        private static ResourceLocation texture(String name) {
            return ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "textures/entity/" + name + ".png");
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, T entity, float swing, float amount,
                           float partial, float age, float yaw, float pitch) {
            if (entity.isInvisible()) return;
            HumanoidModel<T> model = getParentModel();
            ResourceLocation texture = ascended(entity) ? TORN : WHOLE;
            VertexConsumer cloth = buffers.getBuffer(RenderType.entityCutoutNoCull(texture));
            // the long skirt would stand through his knees while he sits
            if (entity instanceof ThunderLord lord && lord.seated()) {
                hang(pose, cloth, light, model.body, "mantle", "collar", "lapel", "sash", "tail");
            } else {
                hang(pose, cloth, light, model.body, "skirt", "hem", "mantle", "collar", "lapel", "sash", "tail", "tail_two");
            }
            hang(pose, cloth, light, model.rightArm, "right_sleeve", "right_drape");
            hang(pose, cloth, light, model.leftArm, "left_sleeve", "left_drape");
            hang(pose, cloth, light, model.head, "knot", "crown", "pin", "ribbon", "ribbon_two");
            // lightning lives in the ornament and the sash once the second life begins
            if (ascended(entity)) {
                VertexConsumer runes = buffers.getBuffer(RenderType.eyes(texture));
                hang(pose, runes, 0xF000F0, model.body, "lapel");
                hang(pose, runes, 0xF000F0, model.head, "crown", "pin");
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
