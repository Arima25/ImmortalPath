package com.immortalpath;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.level.Level;
import net.minecraft.core.BlockPos;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.material.FogType;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import org.joml.Matrix4f;

import java.util.Random;

/**
 * What moves about the courts, all of it for show and drawn from the heart block, so it goes when the heart does.
 * Over the thunder court: golden rune rings turning against one another above the hall, and arcs of lightning. At the
 * Loom: the azure waterfall and its spray, mist under the platform by day, starlight off the five pillars by night.
 * In the Ghost Valley: fog that closes in, the altar's black flame and rune rings, eyes on the cliffs, wandering souls
 * and a pale figure that is gone when you look for it up close.
 */
class SectCourtClient {
    private static final int GOLD = 0xf6c04a, PALE = 0xfff1b0, WHITE = 0xfffbe8;
    /** Each ring: its height above the arena floor and its radius. */
    private static final float[][] RINGS = {{40, 9}, {45, 14}, {50, 19}, {56, 24}};
    /** Where the hall stands, north of the heart. */
    private static final double HALL = -46;

    static void register(IEventBus modBus) {
        modBus.addListener((EntityRenderersEvent.RegisterRenderers event) ->
                event.registerBlockEntityRenderer(SectCourt.HEART.get(), context -> new Sky()));
        NeoForge.EVENT_BUS.addListener(SectCourtClient::fogRange);
        NeoForge.EVENT_BUS.addListener(SectCourtClient::fogColour);
    }

    private static class Sky implements BlockEntityRenderer<SectCourt.Heart> {
        @Override
        public void render(SectCourt.Heart heart, float partial, PoseStack pose, MultiBufferSource buffers, int light,
                int overlay) {
            if (heart.getLevel() == null) return;
            float time = (heart.getLevel().getGameTime() % 240000) + partial;
            if (heart.kind() == SectCourt.Kind.GHOST) {
                see(heart);
                ghost(buffers.getBuffer(RenderType.debugQuads()), pose, heart.getBlockPos(), time);
                return;
            }
            if (heart.kind() == SectCourt.Kind.LOOM) {
                long day = heart.getLevel().getDayTime() % 24000;
                loom(buffers.getBuffer(RenderType.debugQuads()), pose, time, day < 13000 || day > 23000);
                return;
            }
            VertexConsumer b = buffers.getBuffer(RenderType.debugQuads());
            pose.pushPose();
            pose.translate(0.5, 0, 0.5);
            Matrix4f m = pose.last().pose();
            for (int i = 0; i < RINGS.length; i++) {
                ring(b, m, new Vec3(0, RINGS[i][0], HALL), RINGS[i][1], time * 0.0035 * (i % 2 == 0 ? 1 : -1), 40 + i);
            }
            if (!Minecraft.getInstance().options.hideLightningFlash().get()) arcs(b, m, (long) time);
            pose.popPose();
        }

        @Override
        public boolean shouldRenderOffScreen(SectCourt.Heart heart) {
            return true;
        }

        @Override
        public int getViewDistance() {
            return 256;
        }

        @Override
        public AABB getRenderBoundingBox(SectCourt.Heart heart) {
            return AABB.INFINITE;
        }
    }

    // ---- the Ghost Valley ----

    /** The nearest altar being drawn, its world and when: the fog gathers about it, for this viewer alone. */
    private static BlockPos valley;
    private static Level world;
    private static long seen;

    private static final int FOG = 0x6f8a8c, SOOT = 0x0a0408, GORE = 0xc0101c, SOUL = 0x9ff5d8, PALLOR = 0xdfe6e2;

    private static void see(SectCourt.Heart heart) {
        Vec3 at = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        long now = heart.getLevel().getGameTime();
        // of two valleys in sight, the nearer one has the sky
        if (heart.getLevel() == world && now - seen <= 2 && !heart.getBlockPos().equals(valley)
                && valley.distToCenterSqr(at) <= heart.getBlockPos().distToCenterSqr(at)) return;
        world = heart.getLevel();
        valley = heart.getBlockPos();
        seen = now;
    }

    /** How deep in the valley the camera is: 0 outside, 1 well within the walls. */
    private static float depth() {
        Minecraft mc = Minecraft.getInstance();
        if (valley == null || mc.level == null || mc.level != world || mc.level.getGameTime() - seen > 40) return 0;
        Vec3 at = mc.gameRenderer.getMainCamera().getPosition();
        double x = at.x - valley.getX(), y = at.y - valley.getY(), z = at.z - valley.getZ();
        if (y < -30 || y > 60) return 0;
        return (float) Mth.clamp((72 - Math.max(Math.abs(x), Math.abs(z))) / 20, 0, 1);
    }

    private static void fogRange(ViewportEvent.RenderFog event) {
        float depth = depth();
        if (depth <= 0 || event.getType() != FogType.NONE) return;
        event.setNearPlaneDistance(Mth.lerp(depth, event.getNearPlaneDistance(), 4));
        event.setFarPlaneDistance(Mth.lerp(depth, event.getFarPlaneDistance(), Math.min(event.getFarPlaneDistance(), 92)));
        event.setCanceled(true);
    }

    private static void fogColour(ViewportEvent.ComputeFogColor event) {
        float depth = depth();
        if (depth <= 0) return;
        event.setRed(Mth.lerp(depth, event.getRed(), 0.07f));
        event.setGreen(Mth.lerp(depth, event.getGreen(), 0.11f));
        event.setBlue(Mth.lerp(depth, event.getBlue(), 0.12f));
    }

    private static void ghost(VertexConsumer b, PoseStack pose, BlockPos heart, float time) {
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()
                .subtract(heart.getX() + 0.5, heart.getY(), heart.getZ() + 0.5);
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        Matrix4f m = pose.last().pose();
        chasmFog(b, m, time);
        altar(b, m, eye, time);
        eyes(b, m, eye, time);
        souls(b, m, eye, time);
        apparition(b, m, eye, time);
        pose.popPose();
    }

    /** Teal-grey banks lying in the chasm, below the bridges and about the ribcage. */
    private static void chasmFog(VertexConsumer b, Matrix4f m, float time) {
        for (int ribbon = 0; ribbon < 7; ribbon++) {
            double radius = 22.5 + ribbon * 2.9, height = -2.5 - (ribbon * 5 % 11);
            double turn = time * 0.0014 * (ribbon % 2 == 0 ? 1 : -1);
            for (int i = 0; i < 64; i++) {
                double a = turn + ribbon * 2.3 + i * 0.075, c = a + 0.075;
                Vec3 p1 = drift(a, radius, height, time), p2 = drift(c, radius, height, time);
                float a1 = thick(i, ribbon), a2 = thick(i + 1, ribbon);
                fade(b, m, p1, p2, -2.5, FOG, a1, a2);
                fade(b, m, p1, p2, 3.2, FOG, a1, a2);
            }
        }
    }

    private static float thick(int i, int ribbon) {
        return (float) (0.34 * Math.sin(Math.PI * i / 64) * (0.6 + 0.4 * Math.sin(i * 0.7 + ribbon * 1.9)));
    }

    /**
     * Rune rings beating out from the altar and ash rising off it. While nobody stands near, a black and crimson flame
     * writhes above it. It is gone inside the ribs, so it never stands between a fighter and what they must read.
     */
    private static void altar(VertexConsumer b, Matrix4f m, Vec3 eye, float time) {
        double beat = (time % 90) / 90;
        for (int k = 0; k < 2; k++) {
            double life = (beat + k * 0.12) % 1, radius = 4 + 13 * life;
            Vec3 centre = new Vec3(0, 1.07 + k * 0.01, 0);
            int ink = ThunderLordClient.argb(GORE, (float) (0.75 * (1 - life)));
            band(b, m, centre, radius - 0.16, radius, ink);
            band(b, m, centre, radius - 1.1, radius - 1.0, ink);
            // strokes of script between the two lines, turning slowly
            for (int g = 0; g < 28; g++) {
                double angle = time * 0.004 * (k == 0 ? 1 : -1) + g * Math.PI / 14;
                beam(b, m, polar(centre, angle, radius - 0.9), polar(centre, angle + (g % 3 - 1) * 0.06, radius - 0.3), 0.14, ink);
            }
        }
        Random random = new Random(17);
        for (int i = 0; i < 46; i++) {
            double life = (random.nextDouble() + time * 0.0045) % 1, a = random.nextDouble() * 6.28 + life * 3;
            double r = 0.5 + random.nextDouble() * 4;
            Vec3 at = new Vec3(Math.cos(a) * r, 1.2 + life * 9, Math.sin(a) * r);
            beam(b, m, at, at.add(0, 0.13, 0), 0.13,
                    ThunderLordClient.argb(i % 4 == 0 ? GORE : SOOT, (float) Math.sin(Math.PI * life)));
        }
        float wake = (float) Mth.clamp((Math.sqrt(eye.x * eye.x + eye.z * eye.z) - 21) / 8, 0, 1);
        if (wake <= 0) return;
        for (int strand = 0; strand < 6; strand++) {
            Vec3 last = new Vec3(0, 2, 0);
            for (int i = 1; i <= 16; i++) {
                double up = i / 16.0, a = time * 0.07 + strand * 1.05 + up * 5;
                double r = Math.sin(Math.PI * up) * (1.3 + 0.5 * Math.sin(time * 0.05 + strand)) + 0.1;
                Vec3 next = new Vec3(Math.cos(a) * r, 2 + up * 13, Math.sin(a) * r);
                beam(b, m, last, next, 0.95 * (1 - up) + 0.1,
                        ThunderLordClient.argb(strand % 3 == 0 ? GORE : SOOT, wake * (float) (1 - up * 0.6)));
                last = next;
            }
        }
        beam(b, m, new Vec3(0, 3, 0), new Vec3(0, 4.6, 0), 0.7, ThunderLordClient.argb(0xff3038, wake * 0.9f));
    }

    /** Pairs of red eyes on the cliffs that blink, and close for good when you come near. */
    private static void eyes(VertexConsumer b, Matrix4f m, Vec3 eye, float time) {
        Random random = new Random(23);
        for (int i = 0; i < 14; i++) {
            double a = random.nextDouble() * 6.28, height = 2 + random.nextDouble() * 20, radius = 39.5;
            double cycle = (time + random.nextInt(600)) % (260 + i * 23);
            Vec3 at = new Vec3(Math.cos(a) * radius, height, Math.sin(a) * radius);
            if (cycle > 90 || cycle > 40 && cycle < 46 || eye.distanceTo(at) < 16) continue;
            Vec3 across = new Vec3(-Math.sin(a), 0, Math.cos(a)).scale(0.28);
            for (int s = -1; s <= 1; s += 2) {
                Vec3 one = at.add(across.scale(s));
                beam(b, m, one, one.add(0, 0.14, 0), 0.2, ThunderLordClient.argb(0xff2018, 0.95f));
            }
        }
    }

    /** Small lost lights wandering over the chasm. */
    private static void souls(VertexConsumer b, Matrix4f m, Vec3 eye, float time) {
        for (int i = 0; i < 16; i++) {
            double a = i * 2.4 + time * 0.0025 * (i % 3 - 1), radius = 24 + i % 7 * 2.6;
            double y = -6 + i % 5 * 3 + Math.sin(time * 0.03 + i) * 1.4;
            Vec3 at = polar(new Vec3(0, y, 0), a, radius);
            float alpha = 0.55f + 0.35f * (float) Math.sin(time * 0.09 + i * 1.7);
            beam(b, m, at, at.add(0, 0.34, 0), 0.26, ThunderLordClient.argb(SOUL, alpha));
            beam(b, m, at.add(0, -0.6, 0), at, 0.09, ThunderLordClient.argb(SOUL, alpha * 0.4f));
        }
    }

    /** Where she has been seen standing: on the bridges, the ledges, the fortress terrace. */
    private static final double[][] HAUNTS = {{0, 1, 34}, {-30, 1, 0}, {31, 1, 1}, {-14, 11, -31.5}, {13, 11, -31.5},
            {-38, 1, 8}, {0, 9, 52}, {38, 1, -9}};

    /** A pale figure, black hair over its face, that stands quite still and is gone when you draw near. */
    private static void apparition(VertexConsumer b, Matrix4f m, Vec3 eye, float time) {
        int turn = (int) (time / 340);
        float t = time % 340;
        double[] spot = HAUNTS[Math.floorMod(turn * 5 + 3, HAUNTS.length)];
        Vec3 feet = new Vec3(spot[0], spot[1], spot[2]);
        float alpha = (float) Math.min(Mth.clamp(Math.min(t / 30, (220 - t) / 12), 0, 1),
                Mth.clamp((eye.distanceTo(feet) - 11) / 6, 0, 1)) * 0.85f;
        if (alpha <= 0) return;
        // always turned to whoever looks
        Vec3 front = new Vec3(eye.x - feet.x, 0, eye.z - feet.z).normalize(), side = new Vec3(-front.z, 0, front.x);
        double sway = Math.sin(time * 0.02) * 0.06;
        sheet(b, m, feet, side, 0.55, 0.3, 0.25, 1.55, PALLOR, alpha);
        sheet(b, m, feet.add(side.scale(0.38)), side, 0.1, 0.09, 0.7, 1.5, PALLOR, alpha);
        sheet(b, m, feet.add(side.scale(-0.38)), side, 0.1, 0.09, 0.7, 1.5, PALLOR, alpha);
        Vec3 head = feet.add(side.scale(sway));
        sheet(b, m, head.add(front.scale(0.01)), side, 0.2, 0.18, 1.55, 2.0, PALLOR, alpha);
        sheet(b, m, head.add(front.scale(0.03)), side, 0.27, 0.22, 1.2, 2.08, 0x050307, alpha);
        sheet(b, m, head.add(front.scale(0.05)), side, 0.07, 0.07, 1.5, 1.95, PALLOR, alpha);
        sheet(b, m, head.add(front.scale(0.07)).add(side.scale(0.03)), side, 0.025, 0.025, 1.78, 1.83, 0xff2018, alpha);
    }

    /** A flat upright shape facing along the front, its width given at foot and top. */
    private static void sheet(VertexConsumer b, Matrix4f m, Vec3 at, Vec3 side, double low, double high, double from,
            double to, int color, float alpha) {
        int argb = ThunderLordClient.argb(color, alpha);
        quad(b, m, at.add(side.scale(low)).add(0, from, 0), at.add(side.scale(-low)).add(0, from, 0),
                at.add(side.scale(-high)).add(0, to, 0), at.add(side.scale(high)).add(0, to, 0), argb);
    }

    // ---- the Loom ----

    /** The five elements, in the order their pillars stand: metal, wood, water, fire, earth. */
    private static final int[] ELEMENT = {0xffe27a, 0x6dff9a, 0x6fe8ff, 0xff6a4a, 0xe8b060};
    private static final int FOAM = 0xe8feff, CYAN = 0x6fe0f8, MIST = 0xd8f4fa, STAR = 0xf2f6ff;

    private static void loom(VertexConsumer b, PoseStack pose, float time, boolean day) {
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        Matrix4f m = pose.last().pose();
        waterfall(b, m, time);
        if (day) mist(b, m, time);
        else starlight(b, m, time);
        pose.popPose();
    }

    /** A sheet of pale water from the hall's foot to the basin, with bright streaks running down it. */
    private static void waterfall(VertexConsumer b, Matrix4f m, float time) {
        double z = -39.45, top = 20.9, foot = -13;
        for (int i = 0; i < 9; i++) {
            double x = -4.5 + i, sway = Math.sin(time * 0.11 + i * 1.7) * 0.08;
            quad(b, m, new Vec3(x, top, z + sway), new Vec3(x + 1, top, z + sway), new Vec3(x + 1, foot, z + 0.5 + sway),
                    new Vec3(x, foot, z + 0.5 + sway), ThunderLordClient.argb(CYAN, 0.42f));
        }
        Random random = new Random(5);
        for (int i = 0; i < 70; i++) {
            double x = random.nextDouble() * 9 - 4.5, speed = 0.014 + random.nextDouble() * 0.012;
            double fallen = (random.nextDouble() + time * speed) % 1, long_ = 0.8 + random.nextDouble() * 2.4;
            // quickening as it falls
            double y = top - (top - foot) * fallen * fallen, out = z + 0.55 * fallen + 0.06;
            beam(b, m, new Vec3(x, y, out), new Vec3(x, Math.max(foot, y - long_), out + 0.02), 0.1,
                    ThunderLordClient.argb(FOAM, 0.75f));
        }
        // spray leaping where it strikes
        for (int i = 0; i < 60; i++) {
            double life = (random.nextDouble() + time * 0.02) % 1, x = random.nextDouble() * 11 - 5.5;
            double drift = (random.nextDouble() - 0.5) * 4;
            Vec3 at = new Vec3(x + drift * life, foot + Math.sin(life * Math.PI) * (1 + random.nextDouble() * 2.5),
                    z + 0.6 + life * random.nextDouble() * 3);
            beam(b, m, at, at.add(0, 0.16, 0), 0.16, ThunderLordClient.argb(FOAM, (float) (1 - life)));
        }
    }

    /** Slow banks of white and cyan drifting about the rock under the platform, with no edge anywhere. */
    private static void mist(VertexConsumer b, Matrix4f m, float time) {
        for (int ribbon = 0; ribbon < 5; ribbon++) {
            double radius = 22 + ribbon * 2.3, height = -6 - ribbon * 3.2, turn = time * 0.0018 * (ribbon % 2 == 0 ? 1 : -1);
            int color = ribbon % 2 == 0 ? MIST : CYAN;
            for (int i = 0; i < 48; i++) {
                double a = turn + ribbon * 1.9 + i * 0.07, c = a + 0.07;
                Vec3 p1 = drift(a, radius, height, time), p2 = drift(c, radius, height, time);
                // thin at both ends, full in the middle; broken into puffs along its length
                float a1 = puff(i, ribbon), a2 = puff(i + 1, ribbon);
                fade(b, m, p1, p2, -2.2, color, a1, a2);
                fade(b, m, p1, p2, 2.2, color, a1, a2);
            }
        }
    }

    private static Vec3 drift(double angle, double radius, double height, float time) {
        return polar(new Vec3(0, height + Math.sin(angle * 3 + time * 0.02) * 0.9, 0), angle,
                radius + Math.sin(angle * 5 - time * 0.013) * 1.3);
    }

    private static float puff(int i, int ribbon) {
        double full = Math.sin(Math.PI * i / 48);
        return (float) (0.3 * full * (0.6 + 0.4 * Math.sin(i * 0.8 + ribbon * 2.1)));
    }

    /** From a line of the given strengths out to nothing, above or below it. */
    private static void fade(VertexConsumer b, Matrix4f m, Vec3 p1, Vec3 p2, double to, int color, float a1, float a2) {
        vertex(b, m, p1, ThunderLordClient.argb(color, a1));
        vertex(b, m, p2, ThunderLordClient.argb(color, a2));
        vertex(b, m, p2.add(0, to, 0), ThunderLordClient.argb(color, 0));
        vertex(b, m, p1.add(0, to, 0), ThunderLordClient.argb(color, 0));
    }

    private static void vertex(VertexConsumer b, Matrix4f m, Vec3 p, int color) {
        b.addVertex(m, (float) p.x, (float) p.y, (float) p.z).setColor(color);
    }

    /** By night, motes of silver rise from the five pillars, each with a tint of its element. */
    private static void starlight(VertexConsumer b, Matrix4f m, float time) {
        Random random = new Random(9);
        for (int i = 0; i < 5; i++) {
            BlockPos pillar = SectCourt.pillar(i);
            for (int k = 0; k < 14; k++) {
                double life = (k / 14.0 + time * 0.006) % 1, spin = random.nextDouble() * 6.28 + time * 0.02;
                double reach = 0.4 + random.nextDouble() * 0.9;
                Vec3 at = new Vec3(pillar.getX() + Math.cos(spin) * reach, SectCourt.PILLAR + life * 6,
                        pillar.getZ() + Math.sin(spin) * reach);
                float alpha = (float) Math.sin(Math.PI * life);
                beam(b, m, at, at.add(0, 0.14, 0), 0.14, ThunderLordClient.argb(k % 3 == 0 ? ELEMENT[i] : STAR, alpha));
            }
        }
    }

    private static void quad(VertexConsumer b, Matrix4f m, Vec3 p1, Vec3 p2, Vec3 p3, Vec3 p4, int color) {
        for (Vec3 p : new Vec3[]{p1, p2, p3, p4}) {
            b.addVertex(m, (float) p.x, (float) p.y, (float) p.z).setColor(color);
        }
    }

    private static Vec3 polar(Vec3 centre, double angle, double radius) {
        return centre.add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius);
    }

    private static void band(VertexConsumer b, Matrix4f m, Vec3 centre, double inner, double outer, int color) {
        for (int i = 0; i < 64; i++) {
            double a = Math.PI * 2 * i / 64, c = Math.PI * 2 * (i + 1) / 64;
            quad(b, m, polar(centre, a, inner), polar(centre, c, inner), polar(centre, c, outer), polar(centre, a, outer), color);
        }
    }

    /** A broad gilded band between two bright rims, with strokes of script running round it. */
    private static void ring(VertexConsumer b, Matrix4f m, Vec3 centre, double radius, double turn, int seed) {
        double wide = 1.1 + radius * 0.04;
        band(b, m, centre, radius - wide, radius, ThunderLordClient.argb(GOLD, 0.45f));
        band(b, m, centre, radius - 0.22, radius + 0.08, ThunderLordClient.argb(PALE, 0.95f));
        band(b, m, centre, radius - wide - 0.12, radius - wide + 0.1, ThunderLordClient.argb(PALE, 0.95f));
        Random script = new Random(seed);
        int glyphs = (int) (radius * 2.6);
        Vec3 under = centre.add(0, -0.03, 0);
        int ink = ThunderLordClient.argb(WHITE, 0.95f);
        for (int g = 0; g < glyphs; g++) {
            double angle = turn + Math.PI * 2 * g / glyphs;
            // three or four strokes in a small square: enough to read as writing from below
            for (int stroke = 0, n = 3 + script.nextInt(2); stroke < n; stroke++) {
                double out = radius - wide + 0.3 + script.nextDouble() * (wide - 0.65);
                double along = angle + (script.nextDouble() - 0.5) * 0.45 / radius;
                boolean across = script.nextBoolean();
                double half = (across ? 0.22 : 0.07) / radius, deep = across ? 0.07 : 0.25;
                quad(b, m, polar(under, along - half, out - deep), polar(under, along + half, out - deep),
                        polar(under, along + half, out + deep), polar(under, along - half, out + deep), ink);
            }
        }
    }

    /** A thick line: two crossed ribbons. */
    private static void beam(VertexConsumer b, Matrix4f m, Vec3 from, Vec3 to, double width, int color) {
        Vec3 way = to.subtract(from);
        Vec3 side = way.cross(new Vec3(0, 1, 0));
        if (side.lengthSqr() < 1.0E-6) side = new Vec3(1, 0, 0);
        side = side.normalize().scale(width / 2);
        Vec3 up = side.cross(way).normalize().scale(width / 2);
        for (Vec3 across : new Vec3[]{side, up}) {
            quad(b, m, from.subtract(across), from.add(across), to.add(across), to.subtract(across), color);
        }
    }

    private static void jagged(VertexConsumer b, Matrix4f m, Vec3 from, Vec3 to, double wander, double width, long seed) {
        Random random = new Random(seed);
        Vec3 last = from;
        for (int i = 1; i <= 12; i++) {
            Vec3 next = from.lerp(to, i / 12.0);
            if (i < 12) {
                next = next.add((random.nextDouble() - 0.5) * wander, (random.nextDouble() - 0.5) * wander * 0.5,
                        (random.nextDouble() - 0.5) * wander);
            }
            beam(b, m, last, next, width, ThunderLordClient.argb(GOLD, 0.7f));
            beam(b, m, last, next, width * 0.4, ThunderLordClient.argb(WHITE, 1));
            last = next;
        }
    }

    /** Never more than one arc to a spire and one to a rod at once. */
    private static void arcs(VertexConsumer b, Matrix4f m, long time) {
        for (int i = 0; i < 4; i++) {
            long since = time + i * 23L;
            if (since % 92 >= 9) continue;
            Vec3 tip = new Vec3((i < 2 ? 1 : -1) * SectCourt.ARENA, SectCourt.SPIRE + 0.8,
                    (i % 2 == 0 ? 1 : -1) * SectCourt.ARENA);
            float[] ring = RINGS[(int) ((since / 92 + i) % 2)];
            Vec3 centre = new Vec3(0, ring[0], HALL);
            Vec3 toward = tip.subtract(centre).multiply(1, 0, 1).normalize();
            jagged(b, m, tip, centre.add(toward.scale(ring[1])), 3.2, 0.3, since / 3 + i * 97L);
        }
        // the two bronze rods of the outer gate spit small sparks
        for (int side = -1; side <= 1; side += 2) {
            long since = time + (side > 0 ? 31 : 0);
            if (since % 54 >= 7) continue;
            Random random = new Random(since / 54 * 31 + side);
            Vec3 head = new Vec3(side * 13, 17.8, 50);
            jagged(b, m, head, head.add(random.nextDouble() * 6 - 3, 1.5 + random.nextDouble() * 3, random.nextDouble() * 6 - 3),
                    1.1, 0.14, since / 2 + side);
        }
    }
}
