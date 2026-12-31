package com.immortalpath;

import static com.immortalpath.Sculpt.argb;
import static com.immortalpath.Sculpt.chance;
import static com.immortalpath.Sculpt.shade;
import static com.immortalpath.Sculpt.v;

import com.immortalpath.Sculpt.Grain;
import com.immortalpath.VoidCreatures.Lifeform;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** The bodies of the void's four hunters. Nothing in them is jointed like a beast, and none of them faces you quite right. */
class VoidCreaturesClient {
    private static final int STAR = 0xCFE4FF, VIOLET = 0xA070FF, RED = 0xFF3040, GOLD = 0xFFDC70;

    static void register(IEventBus modBus) {
        modBus.addListener((EntityRenderersEvent.RegisterRenderers event) -> {
            event.registerEntityRenderer(VoidCreatures.SCOUT.get(), c -> new Body<>(c, VoidCreaturesClient::scout));
            event.registerEntityRenderer(VoidCreatures.LEECH.get(), c -> new Body<>(c, VoidCreaturesClient::leech));
            event.registerEntityRenderer(VoidCreatures.MANTA.get(), c -> new Body<>(c, VoidCreaturesClient::manta));
            event.registerEntityRenderer(VoidCreatures.WATCHER.get(), c -> new Body<>(c, VoidCreaturesClient::watcher));
        });
    }

    private interface Shape {
        /** Facing +z, with the origin at the middle of the body. */
        void build(Sculpt s, Lifeform form, float time, Vec3 aim);
    }

    private static class Body<T extends Lifeform> extends EntityRenderer<T> {
        private final Shape shape;
        private final Sculpt s = new Sculpt();

        Body(EntityRendererProvider.Context context, Shape shape) {
            super(context);
            this.shape = shape;
        }

        @Override
        public ResourceLocation getTextureLocation(T form) {
            return TextureAtlas.LOCATION_BLOCKS;
        }

        @Override
        public void render(T form, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
            float time = form.tickCount + partial, turn = -yaw * Mth.DEG_TO_RAD;
            Vec3 middle = form.getPosition(partial).add(0, form.getBbHeight() / 2, 0);
            Vec3 eye = entityRenderDispatcher.camera.getPosition().subtract(middle);
            stack.pushPose();
            stack.translate(0, form.getBbHeight() / 2, 0);
            stack.mulPose(com.mojang.math.Axis.YP.rotation(turn));
            s.clear();
            CrossingShipClient.face(s, entityRenderDispatcher.cameraOrientation(), eye.yRot(-turn));
            s.right = s.right.yRot(-turn);
            s.up = s.up.yRot(-turn);
            shape.build(s, form, time, form.aim().subtract(middle).yRot(-turn));
            if (form.burning() > 0) burn(s, form, time);
            if (form.hurtTime > 0) s.orb(Vec3.ZERO, form.getBbWidth() * 1.2, argb(0xFFFFFF, 0.5));
            s.draw(stack, buffers, LightTexture.pack(8, 6), 0);
            stack.popPose();
            super.render(form, yaw, partial, stack, buffers, light);
        }
    }

    /** Heaven's lightning, golden and without colour, tearing its way out. */
    private static void burn(Sculpt s, Lifeform form, float time) {
        double t = 1 - form.burning() / (double) Lifeform.FUSE, size = form.getBbWidth() * (0.7 + t);
        boolean calm = Minecraft.getInstance().options.hideLightningFlash().get();
        for (int i = 0; i < 6 + t * 8; i++) {
            int seed = i * 17 + (calm ? 0 : (int) (time / 2) * 31);
            Vec3 to = v(chance(seed, 1) - 0.5, chance(seed, 2) - 0.5, chance(seed, 3) - 0.5).normalize().scale(size * (0.8 + chance(seed, 4)));
            s.bolt(to.scale(0.15), to, 4, size * 0.4, 0.07, argb(i % 2 == 0 ? GOLD : 0xFFFFFF, 0.95), seed);
        }
        s.orb(Vec3.ZERO, size * (0.6 + t), argb(GOLD, 0.35 + 0.5 * t));
    }

    /** A knot of starlit gut that swims by turning itself inside out. */
    private static void scout(Sculpt s, Lifeform form, float time, Vec3 aim) {
        boolean lunge = form.stance() == Lifeform.STRIKE, gather = form.stance() == Lifeform.GATHER;
        double pull = gather ? 0.55 : lunge ? 1.5 : 1;
        int skin = 0x7A3A62;
        for (int i = 0; i < 5; i++) {
            double w = time * (gather ? 0.6 : 0.25) + i * 1.3;
            Vec3[] path = new Vec3[7];
            double[] fat = new double[7];
            for (int k = 0; k < 7; k++) {
                double t = k / 6.0;
                path[k] = v(Math.sin(w - k * 0.7) * 0.34 * (0.4 + t) + Math.cos(i * 1.26) * 0.14, Math.cos(w * 0.9 - k * 0.6) * 0.28 * (0.4 + t) + Math.sin(i * 1.26) * 0.14, (0.5 - t * 1.9) * pull);
                fat[k] = 0.21 * (1 - t * 0.85);
            }
            s.tube(path, fat, 6, Grain.FLESH, shade(i % 2 == 0 ? skin : 0x3A2A5C, 1.2), 0.35);
            for (int k = 1; k < 6; k += 2) s.orb(path[k], 0.13, argb(STAR, 0.8));
        }
        // a mouth with no head round it
        Vec3[] lip = Sculpt.ring(v(0, 0, 0.62 * pull), v(1, 0, 0), v(0, 1, 0), 0.34, 0.34, 9, time * 0.05);
        Vec3[] throat = Sculpt.ring(v(0, 0, 0.1), v(1, 0, 0), v(0, 1, 0), 0.12, 0.12, 9, time * 0.05);
        s.skin(lip, throat, Grain.FLESH, 0x8C1830, 0.4);
        for (Vec3 at : lip) s.spike(at, at.scale(0.45).add(0, 0, 0.42 * pull), 0.05, 4, Grain.PLAIN, 0xF0E4D8);
        if (gather || lunge) {
            s.line(v(0, 0, 0.5), aim, gather ? 0.05 : 0.09, argb(RED, 0.9), argb(RED, 0.5));
            s.orb(v(0, 0, 0.5), 0.6, argb(RED, 0.5));
        }
    }

    /** A pale lamp with something folded up inside it. */
    private static void leech(Sculpt s, Lifeform form, float time, Vec3 aim) {
        double beat = Math.sin(time * 0.14), wide = 0.75 + beat * 0.07, tall = 0.62 - beat * 0.06;
        // the bell is glass: only light, drawn in ribs
        for (int i = 0; i < 12; i++) {
            double a = i * Math.PI / 6, b = a + Math.PI / 6;
            Vec3 last = null, other = null;
            for (int k = 0; k <= 5; k++) {
                double c = k * Math.PI / 10, r = Math.cos(Math.PI / 2 - c) * wide, y = 0.35 + Math.cos(c) * tall;
                Vec3 at = v(Math.cos(a) * r, y, Math.sin(a) * r), next = v(Math.cos(b) * r, y, Math.sin(b) * r);
                if (last != null) {
                    s.glow(last, other, next, at, argb(0x9CD0FF, 0.2), argb(0x9CD0FF, 0.32));
                    s.line(last, at, 0.025, argb(STAR, 0.7), argb(STAR, 0.7));
                }
                last = at;
                other = next;
            }
        }
        // what it is digesting: a small folded figure
        s.ball(v(0, 0.45, 0), 0.2, 0.3, 0.2, 6, Grain.FLESH, 0x4A3A6A, 0.4);
        s.ball(v(0, 0.75, 0.08), 0.13, 0.13, 0.13, 6, Grain.PLAIN, 0xCFC4D8, 0.1);
        s.orb(v(0, 0.5, 0), 0.9, argb(0x80B8FF, 0.45 + 0.15 * beat));
        for (int i = 0; i < 9; i++) {
            double a = i * 0.698 + 0.2, r = wide * 0.75;
            Vec3 last = v(Math.cos(a) * r, 0.33, Math.sin(a) * r);
            for (int k = 1; k <= 7; k++) {
                double w = time * 0.1 + i - k * 0.5;
                Vec3 at = v(Math.cos(a) * r * (1 - k * 0.05) + Math.sin(w) * 0.05 * k, 0.33 - k * 0.27, Math.sin(a) * r * (1 - k * 0.05) + Math.cos(w) * 0.05 * k);
                s.line(last, at, 0.035, argb(VIOLET, 0.8 - k * 0.08), argb(VIOLET, 0.72 - k * 0.08));
                last = at;
            }
        }
        if (form.stance() == Lifeform.STRIKE) {
            Vec3 last = v(0, 0, 0);
            for (int k = 1; k <= 12; k++) {
                double t = k / 12.0;
                Vec3 at = aim.scale(t).add(0, Math.sin(t * 9 - time * 0.4) * 0.22 * (1 - t), 0);
                s.line(last, at, 0.05, argb(0xE8DCFF, 0.9), argb(0xE8DCFF, 0.9));
                last = at;
            }
            // what it takes comes up the thread in beads
            for (int k = 0; k < 4; k++) s.orb(aim.scale(1 - (time * 0.03 + k * 0.25) % 1), 0.2, argb(0xC0A0FF, 0.9));
            s.orb(aim, 0.8, argb(VIOLET, 0.6));
        }
    }

    /** Two flat wings of obsidian, sharp all along the front. */
    private static void manta(Sculpt s, Lifeform form, float time, Vec3 aim) {
        boolean strike = form.stance() == Lifeform.STRIKE, gather = form.stance() == Lifeform.GATHER;
        double beat = strike ? 0.05 : gather ? 0.75 : Math.sin(time * 0.16) * 0.5;
        int stone = 0x241E38;
        Vec3[] spine = {v(0, 0.05, 1.7), v(0, 0.3, 0.9), v(0, 0.3, -0.2), v(0, 0.12, -1.3)};
        s.tube(spine, new double[]{0.05, 0.42, 0.45, 0.12}, 7, Grain.ROCK, shade(stone, 1.3), 0.4);
        for (int side = -1; side <= 1; side += 2) {
            Vec3 a = spine[1], b = spine[3];
            for (int i = 1; i <= 5; i++) {
                double t = i / 5.0, y = beat * t * t * 1.7;
                Vec3 lead = v(side * t * 3.4, y, 0.95 - t * t * 1.5), trail = v(side * t * 3.4, y - 0.04, -1.2 + t * 0.55 + (i % 2) * 0.3);
                if (i == 5) trail = lead.add(0, 0, -0.1);
                s.quad(a, lead, trail, b, Grain.ROCK, shade(stone, 0.8 + 0.6 * chance(i, side)));
                // the whole edge shines
                s.line(a, lead, strike ? 0.13 : 0.05, argb(strike ? 0xFFFFFF : STAR, 0.95), argb(strike ? 0xFFFFFF : STAR, 0.95));
                for (int k = 0; k < 4; k++) {
                    Vec3 star = a.lerp(trail, 0.2 + 0.7 * chance(i * 5 + side, k)).lerp(lead.lerp(b, 0.5), chance(k, i)).add(0, 0.05, 0);
                    s.orb(star, 0.07, argb(0xFFFFFF, 0.5 + 0.4 * Math.sin(time * 0.15 + i * k)));
                }
                a = lead;
                b = trail;
            }
            s.spike(v(side * 0.3, 0.1, 1.4), v(side * 0.55, -0.1, 2.3), 0.09, 5, Grain.ROCK, 0x5A4A78);
        }
        Vec3[] tail = new Vec3[8];
        double[] fat = new double[8];
        for (int i = 0; i < 8; i++) {
            tail[i] = v(Math.sin(time * 0.14 - i * 0.6) * 0.08 * i, 0.1 + Math.cos(time * 0.1 - i * 0.5) * 0.05 * i, -1.2 - i * 0.42);
            fat[i] = 0.1 * (1 - i / 8.5);
        }
        s.tube(tail, fat, 5, Grain.FLESH, 0x4A3A6A, 0.3);
        for (int i = 0; i < 3; i++) for (int side = -1; side <= 1; side += 2) s.orb(v(side * (0.16 + i * 0.13), 0.42, 1 - i * 0.24), 0.13, argb(0xFFFFFF, 0.95));
        if (gather) {
            // the line it will cut along, white: this one can be turned
            Vec3 way = aim.normalize().scale(30), off = v(0, -0.6, 0);
            s.line(off, way.add(off), 0.16, argb(0xFFFFFF, 0.55), argb(0xFFFFFF, 0.25));
        }
        if (strike) {
            for (int side = -1; side <= 1; side += 2) {
                s.glow(v(0, 0, -1), v(side * 3.4, beat * 1.7, -0.6), v(side * 2.6, 0, -7), v(0, 0, -8), argb(STAR, 0.4), argb(VIOLET, 0));
            }
        }
    }

    /** A clot of eyes in broken rings. They all look at the same thing. */
    private static void watcher(Sculpt s, Lifeform form, float time, Vec3 aim) {
        boolean gather = form.stance() == Lifeform.GATHER, spent = form.stance() == Lifeform.SPENT;
        s.ball(Vec3.ZERO, 0.85, 0.85, 0.85, 10, Grain.FLESH, 0x4C3450, 0.5);
        Vec3 gaze = (form.aim().equals(Vec3.ZERO) ? v(0, 0, 1) : aim).normalize();
        for (int i = 0; i < 17; i++) {
            double y = 1 - i / 8.0, r = Math.sqrt(Math.max(0, 1 - y * y)), a = i * 2.4;
            Vec3 way = v(Math.cos(a) * r, y, Math.sin(a) * r);
            double size = 0.17 + 0.17 * chance(i, 3);
            Vec3 at = way.scale(0.82 + 0.05 * Math.sin(time * 0.1 + i));
            if (spent && i % 2 == 0) {
                s.ball(at, size, size * 0.5, size, 6, Grain.FLESH, 0x6A4660, 0.2);
                continue;
            }
            s.bright = true;
            s.ball(at, size, size, size, 8, Grain.PLAIN, 0xE8E4D4, 0.05);
            Vec3 look = gaze.scale(0.6).add(way.scale(0.7)).normalize();
            s.ball(at.add(look.scale(size * 0.62)), size * 0.5, size * 0.62, size * 0.5, 6, Grain.PLAIN, gather ? 0xE02030 : 0x7890C8, 0);
            s.bright = false;
            s.ball(at.add(look.scale(size * 0.86)), size * 0.2, size * 0.46, size * 0.2, 6, Grain.PLAIN, 0x08060C, 0);
        }
        double haste = gather ? 0.12 : 0.03;
        for (int ring = 0; ring < 3; ring++) {
            double tilt = ring * 1.05 + time * haste * 0.4, radius = 1.45 + ring * 0.3;
            Vec3 side = v(Math.cos(tilt), 0, Math.sin(tilt)), top = v(-Math.sin(tilt) * 0.45, 0.9, Math.cos(tilt) * 0.45);
            for (int i = 0; i < 11; i++) {
                if ((i + ring) % 4 == 3) continue; // they were whole once
                double a = i * Math.PI * 2 / 11 + time * haste * (ring % 2 == 0 ? 1 : -1), b = a + 0.42;
                Vec3 from = side.scale(Math.cos(a)).add(top.scale(Math.sin(a))), to = side.scale(Math.cos(b)).add(top.scale(Math.sin(b)));
                s.quad(from.scale(radius), to.scale(radius), to.scale(radius + 0.16), from.scale(radius + 0.24), Grain.IRON, 0x8C84A0);
                s.spike(from.scale(radius + 0.18), from.scale(radius + 0.55), 0.07, 4, Grain.IRON, 0xB0A8C4);
            }
        }
        if (gather) {
            // the beam's road, narrowing to the moment it fires
            s.line(gaze.scale(1.2), aim, 0.05, argb(RED, 0.9), argb(RED, 0.9));
            for (int i = 0; i < 6; i++) {
                double t = (time * 0.05 + i / 6.0) % 1;
                Vec3 from = v(chance(i, 1) - 0.5, chance(i, 2) - 0.5, chance(i, 3) - 0.5).normalize().scale(3 * (1 - t));
                s.line(from.add(gaze.scale(1.3)), from.scale(0.7).add(gaze.scale(1.3)), 0.04, argb(0xFFFFFF, t), argb(0xFFFFFF, 0));
            }
            s.orb(gaze.scale(1.3), 1.1, argb(0xFFFFFF, 0.6));
        } else if (spent && form.stance() == Lifeform.SPENT) {
            s.orb(Vec3.ZERO, 1.6, argb(VIOLET, 0.25));
        }
    }
}
