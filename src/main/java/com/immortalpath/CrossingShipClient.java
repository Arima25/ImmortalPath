package com.immortalpath;

import static com.immortalpath.Sculpt.argb;
import static com.immortalpath.Sculpt.chance;
import static com.immortalpath.Sculpt.shade;
import static com.immortalpath.Sculpt.v;

import com.immortalpath.Sculpt.Grain;
import com.mojang.blaze3d.vertex.PoseStack;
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
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The crossing ship: a broad, patched war junk of iron bamboo and petrified cedar with a bronze ram, two talisman sails
 * and a ring of rune panels. Hull and rigging are built once; light, ward and wake every frame. Prow to -z.
 */
class CrossingShipClient {
    private static final int CEDAR = 0x6E4A30, BAMBOO = 0x5C5238, IRON = 0x4A4A52, BRONZE = 0xA87C38, SAIL = 0xD8B680,
            ROOF = 0x3E5A62, TEAL = 0x40E8D8, CYAN = 0xB8FFF8, GOLD = 0xFFD070, JADE = 0xA8FFD0;
    private static final int[] FIVE = {0xF0F0FF, 0x60F080, 0x50A0FF, 0xFF6A30, 0xE8B050};
    private static Sculpt hull;

    static void register(IEventBus modBus) {
        modBus.addListener((EntityRenderersEvent.RegisterRenderers event) ->
                event.registerEntityRenderer(CrossingShip.TYPE.get(), Renderer::new));
    }

    private static class Renderer extends EntityRenderer<CrossingShip.Ship> {
        private final Sculpt lights = new Sculpt();

        Renderer(EntityRendererProvider.Context context) {
            super(context);
        }

        @Override
        public ResourceLocation getTextureLocation(CrossingShip.Ship ship) {
            return TextureAtlas.LOCATION_BLOCKS;
        }

        @Override
        public void render(CrossingShip.Ship ship, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
            float time = ship.tickCount + partial;
            stack.pushPose();
            Vec3 eye = entityRenderDispatcher.camera.getPosition().subtract(ship.getPosition(partial));
            if (ship.waiting()) {
                stack.translate(0, 0.35 + Math.sin(time * 0.05) * 0.15, 0);
                float small = (float) CrossingShip.SMALL * Math.min(1, 0.05f + time / 30);
                stack.scale(small, small, small);
                eye = eye.scale(1 / small);
            }
            face(lights.clear(), entityRenderDispatcher.cameraOrientation(), eye);
            draw(stack, buffers, lights, time, ship.integrity(), 0);
            stack.popPose();
            super.render(ship, yaw, partial, stack, buffers, light);
        }
    }

    static void face(Sculpt s, Quaternionf camera, Vec3 eye) {
        s.eye = eye;
        s.right = new Vec3(new Vector3f(1, 0, 0).rotate(camera));
        s.up = new Vec3(new Vector3f(0, 1, 0).rotate(camera));
    }

    /** {@code gone} is how much of it has already crumbled, 0 to 1. */
    static void draw(PoseStack stack, MultiBufferSource buffers, Sculpt lights, float time, int integrity, double gone) {
        if (hull == null) {
            hull = new Sculpt();
            build(hull);
        }
        boolean broken = integrity <= 0;
        hull.draw(stack, buffers, LightTexture.pack(11, 4), broken ? Math.max(gone, 0.28) : gone);
        lamps(lights, time, broken);
        if (gone <= 0) {
            wake(lights, time, broken);
            if (!broken) ward(lights, time, integrity);
        }
        lights.draw(stack, buffers, LightTexture.FULL_BRIGHT, gone);
    }

    // ---- the hull ----

    static double wide(double z) {
        if (z < -8) return Mth.clamp(6 * (z + 17) / 9, 1, 6) + 1;
        return z < 7 ? 7 : Math.max(6, 7 - (z - 7) / 2);
    }

    private static double floor(double z) {
        return CrossingShip.rise((int) Math.round(Math.min(z, 15))) / 2.0;
    }

    private static double sheer(double z) {
        double bow = Math.max(0, -9 - z), stern = Math.max(0, z - 10);
        double deck = Mth.clamp((z - 4) / 2, 0, 2);
        return deck + 1.15 + bow * bow * 0.035 + stern * stern * 0.03;
    }

    private static double keel(double z) {
        double bow = Math.max(0, -6 - z), stern = Math.max(0, z - 6);
        return -5.2 + bow * bow * 0.035 + stern * stern * 0.025;
    }

    /** A point of the outer skin: 0 is the rail, 1 the keel. */
    private static Vec3 skin(double z, double t, int side, double out) {
        double w = wide(z), top = sheer(z), low = keel(z);
        double[] xs = {w + 0.35, w + 0.1, w * 1.05, w * 0.98, w * 0.76, w * 0.42, 0.05};
        double[] ys = {top, Mth.lerp(0.2, top, low), Mth.lerp(0.4, top, low), Mth.lerp(0.6, top, low), Mth.lerp(0.79, top, low), Mth.lerp(0.93, top, low), low};
        double at = t * 6;
        int i = Math.min(5, (int) at);
        double x = Mth.lerp(at - i, xs[i], xs[i + 1]), y = Mth.lerp(at - i, ys[i], ys[i + 1]);
        return v(side * (x + out), y - out * t, z);
    }

    private static void build(Sculpt s) {
        double step = 1.65;
        for (int side = -1; side <= 1; side += 2) {
            // planks: no two of quite one colour, and iron let in where the hull was mended
            for (int i = 0; i < 20; i++) {
                double z = -17 + i * step, next = z + step;
                for (int k = 0; k < 10; k++) {
                    double pick = chance(i * 13 + side, k);
                    int colour = shade(k < 2 ? BAMBOO : CEDAR, 0.75 + pick * 0.45);
                    boolean patch = chance(i / 2 * 7 + side * 3, k / 2) < 0.12;
                    s.quad(skin(z, k / 10.0, side, 0), skin(next, k / 10.0, side, 0), skin(next, (k + 1) / 10.0, side, 0),
                            skin(z, (k + 1) / 10.0, side, 0), patch ? Grain.IRON : Grain.WOOD, patch ? shade(IRON, 0.9 + pick * 0.3) : colour);
                }
                // the inside of the rail
                double y = floor(z + step / 2);
                Vec3 a = v(side * (wide(z) - 0.42), sheer(z), z), b = v(side * (wide(next) - 0.42), sheer(next), next);
                s.quad(a, b, v(b.x, y, next), v(a.x, y, z), Grain.WOOD, shade(BAMBOO, 0.9));
                s.quad(skin(z, 0, side, 0), skin(next, 0, side, 0), b, a, Grain.WOOD, shade(CEDAR, 1.25));
            }
            // long rubbing strakes, plated
            for (double t : new double[]{0.18, 0.42}) {
                Vec3[] path = new Vec3[14];
                double[] fat = new double[14];
                for (int i = 0; i < 14; i++) {
                    path[i] = skin(-17 + i * 2.53, t, side, 0.08);
                    fat[i] = 0.2;
                }
                s.tube(path, fat, 5, Grain.IRON, IRON, 0.3);
            }
            // ribs like a dragon's, each running up past the rail into a horn
            for (int i = 0; i < 10; i++) {
                double z = -14.5 + i * 3.2;
                Vec3[] path = new Vec3[9];
                double[] fat = new double[9];
                for (int k = 0; k < 8; k++) {
                    path[k + 1] = skin(z, k / 8.0, side, 0.16);
                    fat[k + 1] = 0.3 - k * 0.012;
                }
                path[0] = path[1].add(side * 0.35, 1.1, -0.25);
                fat[0] = 0.03;
                s.tube(path, fat, 6, Grain.IRON, shade(IRON, 0.8), 0.25);
                Vec3 cleat = v(side * (wide(z) - 0.75), floor(z) + 0.95, z + 1.5);
                if (i % 2 == 0) s.rod(cleat.add(0, 0, -0.35), cleat.add(0, 0, 0.35), 0.07, Grain.IRON, IRON);
            }
            // sweeps, trailing
            for (int i = 0; i < 5; i++) {
                Vec3 from = skin(-7 + i * 3.4, 0.34, side, 0.05), to = from.add(side * 6.5, -5.2, 2.6);
                s.rod(from, to, 0.11, Grain.WOOD, shade(CEDAR, 1.1));
                Vec3 end = to.add(side * 1.4, -1.1, 0.6);
                s.quad(to.add(0, 0, -0.32), to.add(0, 0, 0.32), end.add(0, 0, 0.4), end.add(0, 0, -0.4), Grain.WOOD, CEDAR);
            }
            // lit windows low in the stern
            for (int i = 0; i < 3; i++) {
                Vec3 at = skin(9.2 + i * 2.1, 0.33, side, 0.12);
                s.box(at.add(-0.12, -0.55, -0.6), at.add(0.12, 0.55, 0.6), Grain.WOOD, shade(CEDAR, 0.6));
                s.bright = true;
                s.box(at.add(-0.16, -0.42, -0.46), at.add(0.16, 0.42, 0.46), Grain.PLAIN, 0xFFB850);
                s.bright = false;
                s.box(at.add(-0.2, -0.42, -0.05), at.add(0.2, 0.42, 0.05), Grain.WOOD, shade(CEDAR, 0.5));
            }
        }
        // deck planks, following the steps up to the helm
        for (int z = CrossingShip.PROW - 1; z <= CrossingShip.STERN + 1; z++) {
            double y = floor(z), left = -wide(z) + 0.4, w = -left * 2 / 6;
            for (int k = 0; k < 6; k++) {
                double x = left + k * w;
                s.quad(v(x, y, z - 0.5), v(x, y, z + 0.5), v(x + w, y, z + 0.5), v(x + w, y, z - 0.5), Grain.WOOD,
                        shade(CEDAR, 1.05 + 0.35 * chance(z, k)));
            }
            double before = floor(z - 1);
            if (before < y) s.quad(v(left, before, z - 0.5), v(left, y, z - 0.5), v(-left, y, z - 0.5), v(-left, before, z - 0.5), Grain.BRONZE, shade(BRONZE, 0.8));
        }
        stern(s);
        ram(s);
        mast(s, CrossingShip.MAST_Z, 0, 17, 0.36);
        sail(s, CrossingShip.MAST_Z, 5, 15.8, 14, 0.28, 11);
        mast(s, 15.4, 2, 12, 0.22);
        sail(s, 15.4, 7.4, 11.8, 7.5, -0.2, 23);
        for (int side = -1; side <= 1; side += 2) {
            for (double z : new double[]{-11, -1, 4}) s.rod(v(0, 16.4, CrossingShip.MAST_Z), v(side * wide(z), sheer(z), z), 0.045, Grain.PLAIN, 0x6E5C40);
        }
        s.rod(v(0, 16.4, CrossingShip.MAST_Z), v(0, 4.2, -17), 0.045, Grain.PLAIN, 0x6E5C40);
        s.rod(v(0, 16.4, CrossingShip.MAST_Z), v(0, 11.4, 15.4), 0.045, Grain.PLAIN, 0x6E5C40);
        cage(s);
        helm(s);
        canopy(s);
    }

    private static void stern(Sculpt s) {
        double z = 16;
        for (int k = 0; k < 8; k++) {
            Vec3 a = skin(z, k / 8.0, -1, 0), b = skin(z, k / 8.0, 1, 0), c = skin(z, (k + 1) / 8.0, 1, 0), d = skin(z, (k + 1) / 8.0, -1, 0);
            s.quad(a, b, c, d, Grain.WOOD, shade(CEDAR, 0.8 + 0.3 * chance(k, 5)));
        }
        for (int i = -1; i <= 1; i++) {
            s.box(v(i * 3 - 0.8, 0.2, z), v(i * 3 + 0.8, 1.9, z + 0.18), Grain.WOOD, shade(CEDAR, 0.5));
            s.bright = true;
            s.box(v(i * 3 - 0.6, 0.4, z + 0.05), v(i * 3 + 0.6, 1.7, z + 0.24), Grain.PLAIN, 0xFFB850);
            s.bright = false;
            for (int k = -1; k <= 1; k++) s.box(v(i * 3 + k * 0.4 - 0.05, 0.4, z + 0.1), v(i * 3 + k * 0.4 + 0.05, 1.7, z + 0.3), Grain.WOOD, shade(CEDAR, 0.5));
        }
        // three rudder vanes, bronze-shod
        for (int i = -1; i <= 1; i++) {
            Vec3 top = v(i * 2.4, -0.4, 16.1), low = v(i * 1.8, -6.6, 16.4);
            s.quad(top, top.add(0, -0.6, 2.4), low.add(0, 0.4, 3.4), low, Grain.WOOD, shade(BAMBOO, 0.8));
            s.rod(top, low, 0.2, Grain.BRONZE, BRONZE);
        }
    }

    private static void ram(Sculpt s) {
        Vec3 tip = v(0, -1.4, -24.5);
        Vec3[] base = {v(-2.3, 2.9, -16.4), v(2.3, 2.9, -16.4), v(3.1, -0.6, -15.2), v(1.2, -4, -14.6), v(-1.2, -4, -14.6), v(-3.1, -0.6, -15.2)};
        Vec3[] mid = new Vec3[6];
        for (int i = 0; i < 6; i++) mid[i] = base[i].lerp(tip, 0.45).add(0, i < 2 ? 0.7 : 0, 0);
        s.skin(base, mid, Grain.BRONZE, BRONZE, 0.25);
        s.skin(mid, new Vec3[]{tip, tip, tip, tip, tip, tip}, Grain.BRONZE, shade(BRONZE, 1.1), 0.25);
        s.quad(base[0], base[1], v(1.6, 1.1, -15.6), v(-1.6, 1.1, -15.6), Grain.BRONZE, shade(BRONZE, 0.7));
        for (int side = -1; side <= 1; side += 2) {
            // brow, eye and swept horns
            s.spike(v(side * 1.7, 2.6, -17.4), v(side * 3.6, 5.6, -13), 0.42, 6, Grain.BRONZE, shade(BRONZE, 0.85));
            s.spike(v(side * 2.3, 1.1, -17), v(side * 5, 2.4, -13.4), 0.3, 6, Grain.BRONZE, shade(BRONZE, 0.75));
            s.spike(v(side * 1.4, -2.2, -18), v(side * 1.9, -3.4, -22.6), 0.32, 6, Grain.PLAIN, 0xD8CCA8);
            s.bright = true;
            s.ball(v(side * 1.85, 1.35, -18.6), 0.28, 0.24, 0.42, 6, Grain.PLAIN, 0x9CFFE8, 0);
            s.bright = false;
        }
    }

    private static void mast(Sculpt s, double z, double from, double to, double fat) {
        s.tube(new Vec3[]{v(0, from, z), v(0, to, z)}, new double[]{fat, fat * 0.6}, 8, Grain.WOOD, shade(CEDAR, 0.85), 0.2);
        for (double y = from + 1.2; y < to; y += 3.1) {
            s.tube(new Vec3[]{v(0, y, z), v(0, y + 0.3, z)}, new double[]{fat * 1.2, fat * 1.2}, 8, Grain.IRON, IRON, 0);
        }
    }

    /** A battened sail, belly forward, sewn all over with talismans. */
    private static void sail(Sculpt s, double mast, double low, double high, double width, double yaw, int seed) {
        int columns = 10, rows = 6;
        Vec3[][] at = new Vec3[rows + 1][columns + 1];
        for (int r = 0; r <= rows; r++) {
            double t = r / (double) rows, w = width * (1 - 0.32 * t * t);
            for (int c = 0; c <= columns; c++) {
                double u = c / (double) columns - 0.42;
                double belly = Math.sin(Math.PI * c / columns) * (1.5 - t * 0.5) + Math.sin(r * Math.PI) * 0.1;
                double x = u * w, z = -belly - 0.5;
                at[r][c] = v(x * Math.cos(yaw) - z * Math.sin(yaw), Mth.lerp(t, low, high) + u * 1.6 * t, mast + x * Math.sin(yaw) + z * Math.cos(yaw));
            }
        }
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < columns; c++) {
                Vec3 a = at[r][c], b = at[r][c + 1], d = at[r + 1][c], e = at[r + 1][c + 1];
                boolean torn = (c == 0 || c == columns - 1) && chance(seed + r, c) < 0.25;
                if (!torn) s.quad(d, e, b, a, Grain.SILK, shade(SAIL, 0.72 + 0.4 * chance(r * 3 + seed, c / 2)));
                Vec3 out = e.subtract(a).cross(d.subtract(b)).normalize().scale(0.05);
                for (int k = 0; k < 2 && !torn; k++) {
                    Vec3 m = a.lerp(b, 0.27 + k * 0.46).lerp(d.lerp(e, 0.27 + k * 0.46), 0.5);
                    Vec3 half = b.subtract(a).scale(0.12), tall = d.subtract(a).scale(0.3);
                    for (int face = -1; face <= 1; face += 2) {
                        Vec3 f = m.add(out.scale(face));
                        s.quad(f.subtract(half).add(tall), f.add(half).add(tall), f.add(half).subtract(tall), f.subtract(half).subtract(tall), Grain.PLAIN, 0xE8B848);
                        Vec3 g = f.add(out.scale(face * 0.4)), stroke = half.scale(0.24);
                        s.quad(g.subtract(stroke).add(tall.scale(0.75)), g.add(stroke).add(tall.scale(0.75)), g.add(stroke).subtract(tall.scale(0.75)), g.subtract(stroke).subtract(tall.scale(0.75)), Grain.PLAIN, 0xB02818);
                    }
                }
            }
        }
        for (int r = 0; r <= rows; r++) {
            double[] fat = new double[columns + 1];
            java.util.Arrays.fill(fat, r == 0 || r == rows ? 0.16 : 0.09);
            s.tube(at[r], fat, 5, Grain.WOOD, shade(CEDAR, 0.7), 0.2);
        }
    }

    private static void cage(Sculpt s) {
        Vec3 at = v(0, 18, CrossingShip.MAST_Z);
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            Vec3[] bar = new Vec3[6];
            double[] fat = new double[6];
            for (int k = 0; k < 6; k++) {
                double b = Math.PI * k / 5 - Math.PI / 2;
                bar[k] = at.add(Math.cos(a) * Math.cos(b) * 0.95, Math.sin(b) * 1.15, Math.sin(a) * Math.cos(b) * 0.95);
                fat[k] = 0.06;
            }
            s.tube(bar, fat, 4, Grain.BRONZE, BRONZE, 0);
        }
        s.spike(at.add(0, 1.1, 0), at.add(0, 2.6, 0), 0.2, 6, Grain.BRONZE, BRONZE);
        s.bright = true;
        s.ball(at, 0.5, 0.6, 0.5, 8, Grain.PLAIN, 0xD8FFFA, 0.2);
        s.bright = false;
    }

    private static void helm(Sculpt s) {
        Vec3 at = v(0, 3.75, CrossingShip.HELM_Z);
        Vec3[] rim = new Vec3[17];
        double[] fat = new double[17];
        for (int i = 0; i <= 16; i++) {
            double a = i * Math.PI / 8;
            rim[i] = at.add(Math.cos(a) * 1.35, Math.sin(a) * 1.35, 0);
            fat[i] = 0.12;
            if (i % 2 == 0 && i < 16) {
                s.rod(at, at.add(Math.cos(a) * 1.85, Math.sin(a) * 1.85, 0), 0.07, Grain.WOOD, shade(CEDAR, 1.3));
                s.ball(at.add(Math.cos(a) * 1.85, Math.sin(a) * 1.85, 0), 0.13, 0.13, 0.13, 6, Grain.BRONZE, BRONZE, 0);
            }
        }
        s.tube(rim, fat, 6, Grain.WOOD, shade(CEDAR, 1.15), 0.2);
        s.ball(at, 0.34, 0.34, 0.24, 8, Grain.BRONZE, BRONZE, 0);
        s.box(v(-0.3, 2, CrossingShip.HELM_Z + 0.25), v(0.3, 3.8, CrossingShip.HELM_Z + 0.75), Grain.WOOD, shade(CEDAR, 0.8));
        s.box(v(-0.75, 2, CrossingShip.HELM_Z + 0.05), v(0.75, 2.25, CrossingShip.HELM_Z + 0.95), Grain.BRONZE, shade(BRONZE, 0.8));
    }

    /** The tiled roof over the helm, upturned at its corners. */
    private static void canopy(Sculpt s) {
        double z0 = 8.6, z1 = 14.6, y = 6;
        for (double x : new double[]{-5, 5}) {
            for (double z : new double[]{z0, z1}) s.rod(v(x, 2, z), v(x, y + 0.2, z), 0.17, Grain.WOOD, 0x8A3428);
        }
        int n = 8;
        Vec3[][] at = new Vec3[n + 1][n + 1];
        for (int i = 0; i <= n; i++) {
            for (int k = 0; k <= n; k++) {
                double u = i * 2.0 / n - 1, w = k * 2.0 / n - 1, far = Math.max(Math.abs(u), Math.abs(w));
                double corner = Math.abs(u) * Math.abs(w);
                at[i][k] = v(u * 6.3, y + 2.1 * (1 - far) * (1 - far) + 0.35 + corner * corner * corner * 1.1, Mth.lerp((w + 1) / 2, z0 - 1.2, z1 + 1.2));
            }
        }
        for (int i = 0; i < n; i++) {
            for (int k = 0; k < n; k++) {
                s.quad(at[i][k], at[i][k + 1], at[i + 1][k + 1], at[i + 1][k], Grain.TILE, shade(ROOF, 0.8 + 0.35 * chance(i, k)));
            }
        }
        for (int c = 0; c < 4; c++) {
            Vec3[] ridge = new Vec3[n / 2 + 1];
            double[] fat = new double[n / 2 + 1];
            for (int i = 0; i <= n / 2; i++) {
                ridge[i] = at[c < 2 ? i : n - i][c % 2 == 0 ? i : n - i].add(0, 0.08, 0);
                fat[i] = 0.13;
            }
            s.tube(ridge, fat, 5, Grain.BRONZE, shade(BRONZE, 0.9), 0);
        }
        s.ball(at[n / 2][n / 2].add(0, 0.4, 0), 0.35, 0.5, 0.35, 6, Grain.BRONZE, BRONZE, 0);
    }

    // ---- light ----

    private static final double[][] LANTERNS = {{-7, 2.6, -8}, {7, 2.6, -8}, {-7.2, 2.6, 0}, {7.2, 2.6, 0}, {-6.2, 5.6, 7.5},
            {6.2, 5.6, 7.5}, {-6.2, 5.6, 15.7}, {6.2, 5.6, 15.7}, {-2.2, 4.4, -15.5}, {2.2, 4.4, -15.5}};

    private static void lamps(Sculpt s, float time, boolean broken) {
        for (int i = 0; i < LANTERNS.length; i++) {
            double[] l = LANTERNS[i];
            if (broken && i % 3 != 0) continue;
            Vec3 hook = v(l[0], l[1] + 0.7, l[2]), at = v(l[0] + Math.sin(time * 0.05 + i) * 0.12, l[1], l[2] + Math.cos(time * 0.04 + i * 2) * 0.12);
            s.rod(hook, at, 0.025, Grain.IRON, 0x303038);
            if (i < 4 || i > 7) s.rod(v(l[0] * 0.94, l[1] - 1.6, l[2]), hook, 0.05, Grain.WOOD, 0x5A3E28);
            s.bright = true;
            s.ball(at, 0.24, 0.32, 0.24, 6, Grain.PLAIN, JADE, 0);
            s.bright = false;
            s.orb(at, 1.5, argb(JADE, 0.3 + 0.08 * Math.sin(time * 0.2 + i * 3)));
        }
        if (broken) return;
        Vec3 core = v(0, 18, CrossingShip.MAST_Z);
        double beat = 0.5 + 0.5 * Math.sin(time * 0.12);
        s.orb(core, 2.6 + beat * 0.5, argb(CYAN, 0.7));
        s.orb(core, 6, argb(TEAL, 0.22 + 0.08 * beat));
        // the five elements, cut into the ram
        for (int side = -1; side <= 1; side += 2) {
            for (int i = 0; i < 5; i++) {
                double t = 0.12 + i * 0.13;
                Vec3 at = v(side * (3 * (1 - t) + 0.12), -0.3 - 0.4 * t, -15.9 - 8.2 * t);
                int colour = argb(FIVE[i], 0.65 + 0.3 * Math.sin(time * 0.1 + i));
                rune(s, at, v(side * 0.2, 0, -0.32), v(0, 0.42 * (1 - t * 0.5), 0), i, colour, 0.05);
            }
        }
    }

    /** A made-up character of five strokes. */
    static void rune(Sculpt s, Vec3 at, Vec3 half, Vec3 tall, int seed, int colour, double width) {
        s.line(at.add(tall), at.subtract(tall), width, colour, colour);
        for (int i = 0; i < 3; i++) {
            double h = 0.7 - i * 0.6, a = 0.4 + 0.6 * chance(seed, i), b = 0.4 + 0.6 * chance(seed, i + 9);
            double bend = (chance(seed, i + 20) - 0.5) * 0.7;
            s.line(at.add(tall.scale(h)).subtract(half.scale(a)), at.add(tall.scale(h + bend)).add(half.scale(b)), width, colour, colour);
        }
        if (seed % 2 == 0) s.line(at.add(half).add(tall.scale(0.6)), at.add(half).subtract(tall), width, colour, colour);
    }

    /** The ring of panels and the faint dome over it, coming apart as the ship does. */
    private static void ward(Sculpt s, float time, int integrity) {
        int panels = 14;
        double turn = time * 0.0035;
        for (int i = 0; i < panels; i++) {
            boolean failing = i * 100 / panels >= integrity;
            double alive = failing ? chance((int) (time / 3), i) < 0.12 ? 0.4 : 0 : 1;
            if (integrity < 60 && !failing && chance((int) (time / 2), i + 50) < (60 - integrity) * 0.004) alive = 0.3;
            if (alive == 0) continue;
            double a = turn + i * 5 % panels * Math.PI * 2 / panels, half = 0.16;
            double low = 0.2 + Math.sin(time * 0.03 + i) * 0.4, high = low + 5.4;
            Vec3[] foot = new Vec3[4], head = new Vec3[4];
            for (int k = 0; k < 4; k++) {
                double b = a - half + half * 2 * k / 3;
                foot[k] = v(Math.cos(b) * 12.4, low, Math.sin(b) * 21.5);
                head[k] = v(Math.cos(b) * 11.6, high, Math.sin(b) * 20.5);
            }
            int edge = argb(CYAN, 0.75 * alive);
            for (int k = 0; k < 3; k++) {
                s.glow(foot[k], foot[k + 1], head[k + 1], head[k], argb(TEAL, 0.17 * alive), argb(TEAL, 0.07 * alive));
                s.line(foot[k], foot[k + 1], 0.09, edge, edge);
                s.line(head[k], head[k + 1], 0.09, edge, edge);
                Vec3 m = foot[k].lerp(foot[k + 1], 0.5).lerp(head[k].lerp(head[k + 1], 0.5), 0.5);
                rune(s, m, foot[k + 1].subtract(foot[k]).scale(0.3), v(0, 1.7, 0), i * 3 + k, argb(k == 1 ? GOLD : CYAN, 0.75 * alive), 0.1);
            }
            s.line(foot[0], head[0], 0.09, edge, edge);
            s.line(foot[3], head[3], 0.09, edge, edge);
        }
        double weak = 1 - integrity / 100.0;
        for (int i = 0; i < 12; i++) {
            double a = -turn + i * Math.PI / 6;
            Vec3 last = null;
            for (int k = 0; k <= 8; k++) {
                Vec3 at = dome(a, k * Math.PI / 16);
                if (last != null && chance((int) (time / 4) + i * 40, k) > weak * 0.5) {
                    int c = argb(i % 3 == 0 ? GOLD : TEAL, 0.2);
                    s.line(last, at, 0.07, c, c);
                }
                last = at;
            }
        }
        // cracks, always in the same places, and more of them
        int cracks = integrity >= 60 ? 0 : integrity >= 30 ? 5 : 12;
        for (int i = 0; i < cracks; i++) {
            double a = i * 2.4, b = 0.25 + chance(i, 3) * 0.7;
            Vec3 from = dome(a, b), to = dome(a + 0.4 + chance(i, 4) * 0.3, b + 0.45 * (chance(i, 5) - 0.4));
            int c = argb(0xFFFFFF, 0.5 + 0.4 * chance((int) (time / 2), i));
            s.bolt(from, to, 7, 1.8, 0.08, c, i * 11);
            s.orb(from.add(0, -(time * 0.08 + i) % 3, 0), 0.25, argb(GOLD, 0.8));
        }
    }

    private static Vec3 dome(double a, double b) {
        return v(Math.cos(a) * Math.cos(b) * 12, 1 + Math.sin(b) * 20, Math.sin(a) * Math.cos(b) * 21);
    }

    /** Teal and gold wisps wrung out of the rudder vanes. */
    private static void wake(Sculpt s, float time, boolean broken) {
        for (int i = 0; i < 9; i++) {
            Vec3 last = null;
            int colour = broken ? 0x806060 : i % 3 == 0 ? GOLD : TEAL;
            for (int k = 0; k <= 9; k++) {
                double t = k / 9.0, w = time * 0.09 - k * 0.8 + i * 1.7;
                Vec3 at = v((i % 3 - 1) * 2.2 + Math.sin(w) * t * 2.6, -4 + i / 3 - t * 7 + Math.cos(w * 0.8) * t, 17.4 + t * 19);
                if (last != null) {
                    s.line(last, at, 0.25 + t * 0.9, argb(colour, 0.5 * (1 - t + 0.11)), argb(colour, 0.5 * (1 - t)));
                }
                last = at;
            }
        }
    }
}
