package com.immortalpath;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import org.joml.Matrix4f;

import java.util.Random;

/**
 * What moves about the two courts, all of it for show and drawn from the heart block, so it goes when the heart does.
 * Over the thunder court: golden rune rings turning against one another above the hall, and arcs of lightning. At the
 * Loom: the azure waterfall and its spray, mist under the platform by day, starlight off the five pillars by night.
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
    }

    private static class Sky implements BlockEntityRenderer<SectCourt.Heart> {
        @Override
        public void render(SectCourt.Heart heart, float partial, PoseStack pose, MultiBufferSource buffers, int light,
                int overlay) {
            if (heart.getLevel() == null) return;
            float time = (heart.getLevel().getGameTime() % 240000) + partial;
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
