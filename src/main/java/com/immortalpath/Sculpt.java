package com.immortalpath;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.Arrays;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Shapes made of code: faceted solids in tinted grain, and light. It records quads first and draws them afterwards, so
 * one that never changes can be built once and kept. Client only.
 */
final class Sculpt {
    /** Tiles of {@code textures/entity/passage.png}, in greys, so that any colour can be laid over them. */
    enum Grain { WOOD, IRON, BRONZE, SILK, ROCK, FLESH, TILE, PLAIN }

    private static final ResourceLocation ATLAS =
            ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "textures/entity/passage.png");
    private static final RenderType SOLID = RenderType.entityCutoutNoCull(ATLAS);

    /** Light adds up and hides nothing; shade darkens what is behind it. Neither writes depth. */
    private abstract static class Types extends RenderType {
        static final RenderType LIGHT = make("immortalpath_light", true), SHADE = make("immortalpath_shade", false);

        private Types() {
            super("", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {});
        }

        private static RenderType make(String name, boolean light) {
            return create(name, DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1 << 16, false, !light,
                    CompositeState.builder().setShaderState(light ? RENDERTYPE_LIGHTNING_SHADER : POSITION_COLOR_SHADER)
                            .setTransparencyState(light ? LIGHTNING_TRANSPARENCY : TRANSLUCENT_TRANSPARENCY)
                            .setWriteMaskState(COLOR_WRITE).setCullState(NO_CULL).createCompositeState(false));
        }
    }

    private static final int STRIDE = 25, LIT = 16;
    private float[] solid = new float[STRIDE * 256], lit = new float[LIT * 128], dark = new float[LIT * 16];
    private int solids, lights, darks;
    /** Where the viewer is, and their right and up, in this shape's own space. */
    Vec3 eye = Vec3.ZERO, right = new Vec3(1, 0, 0), up = new Vec3(0, 1, 0);
    /** Quads after this shine by themselves. */
    boolean bright;

    static Vec3 v(double x, double y, double z) {
        return new Vec3(x, y, z);
    }

    static int argb(int rgb, double alpha) {
        return ((int) (Mth.clamp(alpha, 0, 1) * 255) << 24) | rgb & 0xFFFFFF;
    }

    /** The same colour, lighter or darker. */
    static int shade(int rgb, double by) {
        int r = (int) Math.min(255, (rgb >> 16 & 255) * by), g = (int) Math.min(255, (rgb >> 8 & 255) * by),
                b = (int) Math.min(255, (rgb & 255) * by);
        return r << 16 | g << 8 | b;
    }

    /** A number from 0 to 1 that depends only on what is put in. */
    static double chance(int a, int b) {
        int h = a * 374761393 + b * 668265263;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xFFFF) / 65536.0;
    }

    Sculpt clear() {
        solids = lights = darks = 0;
        bright = false;
        return this;
    }

    // ---- solids ----

    void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, Grain grain, int rgb) {
        int at = solids++ * STRIDE;
        if (at + STRIDE > solid.length) solid = Arrays.copyOf(solid, solid.length * 2);
        Vec3 normal = c.subtract(a).cross(d.subtract(b)).normalize();
        float u = grain.ordinal() % 4 / 4f + 0.004f, w = grain.ordinal() / 4 / 2f + 0.008f;
        corner(at, a, u, w);
        corner(at + 5, b, u + 0.242f, w);
        corner(at + 10, c, u + 0.242f, w + 0.484f);
        corner(at + 15, d, u, w + 0.484f);
        solid[at + 20] = (float) normal.x;
        solid[at + 21] = (float) normal.y;
        solid[at + 22] = (float) normal.z;
        solid[at + 23] = rgb & 0xFFFFFF;
        solid[at + 24] = bright ? 1 : 0;
    }

    private void corner(int at, Vec3 p, float u, float w) {
        solid[at] = (float) p.x;
        solid[at + 1] = (float) p.y;
        solid[at + 2] = (float) p.z;
        solid[at + 3] = u;
        solid[at + 4] = w;
    }

    void box(Vec3 low, Vec3 high, Grain grain, int rgb) {
        Vec3 a = v(low.x, low.y, low.z), b = v(high.x, low.y, low.z), c = v(high.x, low.y, high.z), d = v(low.x, low.y, high.z);
        double h = high.y - low.y;
        Vec3 e = a.add(0, h, 0), f = b.add(0, h, 0), g = c.add(0, h, 0), i = d.add(0, h, 0);
        quad(e, i, g, f, grain, rgb);
        quad(a, b, c, d, grain, shade(rgb, 0.7));
        quad(a, e, f, b, grain, rgb);
        quad(b, f, g, c, grain, shade(rgb, 0.9));
        quad(c, g, i, d, grain, rgb);
        quad(d, i, e, a, grain, shade(rgb, 0.9));
    }

    /** The points of an ellipse across a path. */
    static Vec3[] ring(Vec3 at, Vec3 side, Vec3 up, double wide, double tall, int sides, double turn) {
        Vec3[] ring = new Vec3[sides];
        for (int i = 0; i < sides; i++) {
            double a = turn + i * Math.PI * 2 / sides;
            ring[i] = at.add(side.scale(Math.cos(a) * wide)).add(up.scale(Math.sin(a) * tall));
        }
        return ring;
    }

    void skin(Vec3[] from, Vec3[] to, Grain grain, int rgb, double uneven) {
        for (int i = 0; i < from.length; i++) {
            int j = (i + 1) % from.length;
            quad(from[i], from[j], to[j], to[i], grain, uneven == 0 ? rgb : shade(rgb, 1 - uneven * chance(solids, i)));
        }
    }

    /** Two directions square to a path at one of its points. */
    static Vec3[] across(Vec3[] path, int i, Vec3 hint) {
        Vec3 way = path[Math.min(path.length - 1, i + 1)].subtract(path[Math.max(0, i - 1)]).normalize();
        Vec3 side = way.cross(hint);
        if (side.lengthSqr() < 1e-4) side = way.cross(v(1, 0, 0.01));
        side = side.normalize();
        return new Vec3[]{side, side.cross(way).normalize()};
    }

    void tube(Vec3[] path, double[] radius, int sides, Grain grain, int rgb, double uneven) {
        Vec3[] last = null;
        for (int i = 0; i < path.length; i++) {
            Vec3[] cross = across(path, i, v(0, 1, 0.001));
            Vec3[] ring = ring(path[i], cross[0], cross[1], radius[i], radius[i], sides, 0);
            if (last != null) skin(last, ring, grain, rgb, uneven);
            last = ring;
        }
    }

    void rod(Vec3 from, Vec3 to, double radius, Grain grain, int rgb) {
        tube(new Vec3[]{from, to}, new double[]{radius, radius}, 5, grain, rgb, 0);
    }

    void spike(Vec3 from, Vec3 to, double radius, int sides, Grain grain, int rgb) {
        tube(new Vec3[]{from, to}, new double[]{radius, 0.01}, sides, grain, rgb, 0.2);
    }

    /**
     * Plates of stone over a burning body: each is drawn a little smaller than its place, and the fire shows between.
     * {@code wide} and {@code tall} are the half-measures at each point of the path.
     */
    void plates(Vec3[] path, double[] wide, double[] tall, Vec3 hint, int sides, Grain grain, int rgb, int fire, double gap) {
        Vec3[] last = null, lastIn = null;
        for (int i = 0; i < path.length; i++) {
            Vec3[] cross = across(path, i, hint);
            double turn = Math.PI / sides;
            Vec3[] out = ring(path[i], cross[0], cross[1], wide[i], tall[i], sides, turn);
            Vec3[] in = ring(path[i], cross[0], cross[1], wide[i] * 0.93, tall[i] * 0.93, sides, turn);
            if (last != null) {
                bright = true;
                skin(lastIn, in, Grain.ROCK, fire, 0.35);
                bright = false;
                for (int k = 0; k < sides; k++) {
                    int n = (k + 1) % sides;
                    Vec3 middle = last[k].add(last[n]).add(out[n]).add(out[k]).scale(0.25);
                    double keep = 1 - gap * (0.6 + 0.8 * chance(i, k));
                    Vec3 lift = middle.subtract(path[i].add(path[i - 1]).scale(0.5)).scale(0.05 * chance(k, i));
                    quad(pull(last[k], middle, keep).add(lift), pull(last[n], middle, keep).add(lift),
                            pull(out[n], middle, keep).add(lift), pull(out[k], middle, keep).add(lift), grain,
                            shade(rgb, 0.7 + 0.5 * chance(i * 7, k)));
                }
            }
            last = out;
            lastIn = in;
        }
    }

    private static Vec3 pull(Vec3 at, Vec3 middle, double keep) {
        return middle.add(at.subtract(middle).scale(keep));
    }

    void ball(Vec3 at, double wide, double tall, double deep, int sides, Grain grain, int rgb, double uneven) {
        Vec3[] last = null;
        int rows = Math.max(3, sides / 2);
        for (int i = 0; i <= rows; i++) {
            double a = Math.PI * i / rows - Math.PI / 2, r = Math.max(0.02, Math.cos(a));
            Vec3[] ring = new Vec3[sides];
            for (int k = 0; k < sides; k++) {
                double b = k * Math.PI * 2 / sides;
                double lump = 1 + uneven * 0.5 * (chance(i * 31 + sides, k) - 0.5);
                ring[k] = at.add(Math.cos(b) * r * wide * lump, Math.sin(a) * tall * lump, Math.sin(b) * r * deep * lump);
            }
            if (last != null) skin(last, ring, grain, rgb, uneven);
            last = ring;
        }
    }

    // ---- light ----

    /** The first two corners in one colour, the last two in another. */
    void glow(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int near, int far) {
        int at = lights++ * LIT;
        if (at + LIT > lit.length) lit = Arrays.copyOf(lit, lit.length * 2);
        flat(lit, at, a, b, c, d, near, far);
    }

    void gloom(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int near, int far) {
        int at = darks++ * LIT;
        if (at + LIT > dark.length) dark = Arrays.copyOf(dark, dark.length * 2);
        flat(dark, at, a, b, c, d, near, far);
    }

    private static void flat(float[] to, int at, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int near, int far) {
        Vec3[] all = {a, b, c, d};
        for (int i = 0; i < 4; i++) {
            to[at + i * 4] = (float) all[i].x;
            to[at + i * 4 + 1] = (float) all[i].y;
            to[at + i * 4 + 2] = (float) all[i].z;
            to[at + i * 4 + 3] = Float.intBitsToFloat(i < 2 ? near : far);
        }
    }

    /** A thread of light that always turns its face to the viewer, soft at its edges. */
    void line(Vec3 a, Vec3 b, double width, int from, int to) {
        Vec3 side = b.subtract(a).cross(eye.subtract(a));
        if (side.lengthSqr() < 1e-8) return;
        side = side.normalize().scale(width);
        int clearA = from & 0xFFFFFF, clearB = to & 0xFFFFFF;
        int at = lights;
        for (int sign = -1; sign <= 1; sign += 2) {
            glow(a, b, b.add(side.scale(sign)), a.add(side.scale(sign)), from, clearA);
            // each end keeps its own colour
            paint(at, 1, to);
            paint(at, 2, clearB);
            at++;
        }
    }

    private void paint(int quad, int corner, int argb) {
        lit[quad * LIT + corner * 4 + 3] = Float.intBitsToFloat(argb);
    }

    /** A soft round light, facing the viewer. */
    void orb(Vec3 at, double radius, int argb) {
        round(at, right.scale(radius), up.scale(radius), 8, argb, argb & 0xFFFFFF);
    }

    void round(Vec3 at, Vec3 side, Vec3 top, int sides, int middle, int rim) {
        for (int i = 0; i < sides; i++) {
            double a = i * Math.PI * 2 / sides, b = (i + 1) * Math.PI * 2 / sides;
            glow(at, at, at.add(side.scale(Math.cos(b))).add(top.scale(Math.sin(b))),
                    at.add(side.scale(Math.cos(a))).add(top.scale(Math.sin(a))), middle, rim);
        }
    }

    /** A flat ring on the ground between two radii. */
    void band(Vec3 at, double inner, double outer, int in, int out) {
        for (int i = 0; i < 32; i++) {
            double a = i * Math.PI / 16, b = (i + 1) * Math.PI / 16;
            Vec3 first = v(Math.cos(a), 0, Math.sin(a)), second = v(Math.cos(b), 0, Math.sin(b));
            glow(at.add(first.scale(inner)), at.add(second.scale(inner)), at.add(second.scale(outer)), at.add(first.scale(outer)), in, out);
        }
    }

    /** Lightning between two points; the same seed draws the same bolt. */
    void bolt(Vec3 from, Vec3 to, int joints, double stray, double width, int argb, int seed) {
        Vec3 last = from;
        for (int i = 1; i <= joints; i++) {
            Vec3 next = from.lerp(to, i / (double) joints);
            if (i < joints) {
                next = next.add((chance(seed, i) - 0.5) * stray, (chance(seed + 1, i) - 0.5) * stray, (chance(seed + 2, i) - 0.5) * stray);
                if (chance(seed + 3, i) < 0.3) {
                    Vec3 twig = next.add((chance(seed + 4, i) - 0.5) * stray * 2.5, (chance(seed + 5, i) - 0.5) * stray * 2, (chance(seed + 6, i) - 0.5) * stray * 2.5);
                    line(next, twig, width * 0.6, argb, argb & 0xFFFFFF);
                }
            }
            line(last, next, width, argb, argb);
            last = next;
        }
    }

    /** A tongue of fire: crossed sheets that lean and end in a point. */
    void flame(Vec3 foot, Vec3 way, double width, int low, int high) {
        Vec3 side = way.cross(eye.subtract(foot));
        if (side.lengthSqr() < 1e-6) return;
        side = side.normalize().scale(width);
        Vec3 waist = foot.add(way.scale(0.35)), tip = foot.add(way);
        glow(foot.subtract(side.scale(0.4)), foot.add(side.scale(0.4)), waist.add(side), waist.subtract(side), low, low);
        glow(waist.subtract(side), waist.add(side), tip, tip, low, high);
    }

    // ---- drawing ----

    void draw(PoseStack stack, MultiBufferSource buffers, int light, double missing) {
        PoseStack.Pose pose = stack.last();
        if (solids > 0) {
            VertexConsumer out = buffers.getBuffer(SOLID);
            for (int q = 0; q < solids; q++) {
                if (missing > 0 && chance(q, 77) < missing) continue;
                int at = q * STRIDE, colour = 0xFF000000 | (int) solid[at + 23];
                int glow = solid[at + 24] > 0 ? LightTexture.FULL_BRIGHT : light;
                for (int c = at; c < at + 20; c += 5) {
                    out.addVertex(pose, solid[c], solid[c + 1], solid[c + 2]).setColor(colour).setUv(solid[c + 3], solid[c + 4])
                            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(glow)
                            .setNormal(pose, solid[at + 20], solid[at + 21], solid[at + 22]);
                }
            }
        }
        if (darks > 0) flat(buffers.getBuffer(Types.SHADE), pose, dark, darks);
        if (lights > 0) flat(buffers.getBuffer(Types.LIGHT), pose, lit, lights);
    }

    private static void flat(VertexConsumer out, PoseStack.Pose pose, float[] from, int count) {
        for (int at = 0; at < count * LIT; at += 4) {
            out.addVertex(pose, from[at], from[at + 1], from[at + 2]).setColor(Float.floatToRawIntBits(from[at + 3]));
        }
    }

    static void flush(MultiBufferSource.BufferSource buffers) {
        buffers.endBatch(SOLID);
        buffers.endBatch(Types.SHADE);
        buffers.endBatch(Types.LIGHT);
    }
}
