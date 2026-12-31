package com.immortalpath;

import static com.immortalpath.Sculpt.argb;
import static com.immortalpath.Sculpt.chance;
import static com.immortalpath.Sculpt.shade;
import static com.immortalpath.Sculpt.v;

import com.immortalpath.Sculpt.Grain;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** The wound in the sky behind the stern and the hand that comes through it. Everything is measured from the ship's deck. */
class SurtrChaseClient {
    private static final int OBSIDIAN = 0x2C2428, FIRE = 0xFF7A1C, HOT = 0xFFD060, BLOOD = 0xE02A10;
    /** Where the wound hangs. */
    private static final double RIFT = 92;
    /** How many times larger than its first drawing the hand is: from wrist to claw it is twice the ship's length. */
    private static final double G = 3;

    /** What the hand is doing: a blow on its way or just landed, or null. */
    record Blow(boolean sweep, Vec3 at, double turn, double age, double ticks) {}

    /** {@code open} runs from 0, a hair of light, to 1. */
    static void rift(Sculpt s, float time, double open) {
        int levels = 16;
        Vec3 lastLeft = null, lastRight = null, lastMiddle = null;
        for (int i = 0; i <= levels; i++) {
            double t = i / (double) levels, y = -118 + t * 270, belly = Math.sin(Math.PI * t);
            double half = belly * (2 + 66 * open) * (0.75 + 0.5 * chance(i, 1)), sway = (chance(i, 2) - 0.5) * 20;
            Vec3 left = v(sway - half * (0.8 + 0.5 * chance(i, 3)), y, RIFT + (chance(i, 4) - 0.5) * 5);
            Vec3 right = v(sway + half * (0.8 + 0.5 * chance(i, 5)), y + 3, RIFT + (chance(i, 6) - 0.5) * 5);
            Vec3 middle = v(sway, y, RIFT + 6);
            if (lastLeft != null) {
                double beat = 0.75 + 0.2 * Math.sin(time * 0.11 + i);
                for (int side = 0; side < 2; side++) {
                    Vec3 a = side == 0 ? lastLeft : lastRight, b = side == 0 ? left : right;
                    s.glow(lastMiddle, middle, b, a, argb(HOT, beat), argb(BLOOD, beat));
                    s.glow(lastMiddle, middle, middle.lerp(b, 0.5), lastMiddle.lerp(a, 0.5), argb(0xFFF4C0, beat * 0.8), argb(FIRE, 0.2));
                    // heat bleeding out past the edge
                    Vec3 out = v(side == 0 ? -1 : 1, 0, -0.2).scale(15 * open + 1);
                    s.glow(a, b, b.add(out), a.add(out), argb(FIRE, 0.7), argb(BLOOD, 0));
                    s.line(a, b, 0.9, argb(0xFFF0B0, 1), argb(0xFFF0B0, 1));
                    // slabs of the broken sky, still hanging on
                    for (int k = 0; k < 2; k++) {
                        Vec3 foot = a.lerp(b, 0.3 + k * 0.5).add(v(side == 0 ? -1 : 1, 0, -1).scale(2 + k * 4));
                        Vec3 way = v((side == 0 ? 1 : -1) * (6 + 11 * chance(i, k)), (chance(i, k + 7) - 0.5) * 18, -4);
                        s.spike(foot.subtract(way.scale(0.7)), foot.add(way), 3.4 + 3.4 * chance(k, i + side * 40), 4, Grain.ROCK, 0x3A2030);
                    }
                }
            }
            lastLeft = left;
            lastRight = right;
            lastMiddle = middle;
        }
        for (int i = 0; i < 46 * open; i++) {
            double life = (time * (0.008 + 0.01 * chance(i, 11)) + chance(i, 12)) % 1;
            Vec3 foot = v((chance(i, 13) - 0.5) * 95 * open, -85 + chance(i, 14) * 180, RIFT - 1 - life * 6);
            s.flame(foot, v((chance(i, 15) - 0.5) * 12, 18 + 18 * chance(i, 16), -12 * life), 4.6 * (1 - life * 0.5), argb(i % 3 == 0 ? HOT : FIRE, 0.7 * (1 - life)), argb(BLOOD, 0));
        }
        embers(s, time, 60 * open);
    }

    private static void embers(Sculpt s, float time, double count) {
        for (int i = 0; i < count; i++) {
            double life = (time * (0.006 + 0.008 * chance(i, 21)) + chance(i, 22)) % 1;
            Vec3 at = v((chance(i, 23) - 0.5) * 80 + Math.sin(time * 0.04 + i) * 2, -20 + chance(i, 24) * 46 + life * 8, RIFT - life * 115);
            s.orb(at, 0.15 + 0.3 * chance(i, 25), argb(i % 4 == 0 ? HOT : FIRE, 1.4 * (1 - life)));
        }
        // charred stone thrown out ahead of the hand
        for (int i = 0; i < count / 6; i++) {
            double life = (time * 0.004 + chance(i, 31)) % 1;
            Vec3 at = v((chance(i, 32) - 0.5) * 60, -22 + chance(i, 33) * 48, RIFT - 3 - life * 95);
            double size = 0.8 + 2.4 * chance(i, 34);
            s.ball(at, size, size * 0.8, size, 6, Grain.ROCK, 0x40302E, 0.9);
            s.orb(at, size * 1.7, argb(FIRE, 0.3));
        }
    }

    private static double ease(double t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    /**
     * {@code out} is how far the arm has come through, 0 to 1; {@code near} how close it has crept to the stern;
     * {@code grip} how far it has closed round the whole ship.
     */
    static void arm(Sculpt s, float time, double out, double near, Blow blow, double grip) {
        Vec3 rest = v(Math.sin(time * 0.03) * 9, 21 + Math.sin(time * 0.045) * 4, Mth.lerp(near, 27, 19));
        Vec3 tip = rest;
        double curl = 0.34 + 0.12 * Math.sin(time * 0.08), pitch = 0.3;
        if (blow != null) {
            double t = blow.age / blow.ticks, after = blow.age - blow.ticks;
            Vec3 mark = blow.at;
            if (!blow.sweep) {
                Vec3 high = mark.add(0, 40, 10);
                if (after > 9) tip = mark.lerp(rest, ease((after - 9) / 14));
                else if (after > 0) tip = mark;
                else tip = t < 0.78 ? rest.lerp(high, ease(t / 0.78)) : high.lerp(mark, Math.pow((t - 0.78) / 0.22, 2));
                curl = after > 0 ? 0.2 : 0.55 - 0.35 * t;
                pitch = 0.3 + 0.7 * Mth.clamp(after > 0 ? 1 - after / 22 : t, 0, 1);
            } else {
                Vec3 along = v(-Math.sin(blow.turn), 0, Math.cos(blow.turn));
                Vec3 from = mark.add(along.scale(Math.abs(blow.turn) < 0.1 ? 22 - mark.z : 26)).add(0, 14, 0), to = mark.subtract(along.scale(20)).add(0, 3, 0);
                double cross = Mth.clamp((after + 3) / 7, 0, 1);
                if (after > 6) tip = to.lerp(rest, ease((after - 6) / 16));
                else tip = after < -3 ? rest.lerp(from, ease(t * 1.25)) : from.lerp(to, cross).add(0, -8 * Math.sin(cross * Math.PI), 0);
                curl = 0.8;
                pitch = 0.45;
            }
        }
        // back into the wound until it has come out
        tip = v(0, 6, RIFT + 70).lerp(tip, out);
        Vec3 wrist = tip.add(tip.x * 0.12, (4 + 15 * pitch) * G, (21 - 9 * pitch) * G);
        double g = ease(grip);
        // to close on the ship it comes round to starboard, and lies across it
        if (g > 0) wrist = wrist.lerp(GRIP_WRIST, g).add(0, Math.sin(g * Math.PI) * 14, 0);
        Vec3 root = v(0, -62, RIFT + 85);
        Vec3 bend = root.lerp(wrist, 0.55).add(18 * g, 26 + 10 * pitch, 6);

        int n = 15;
        Vec3[] path = new Vec3[n];
        double[] wide = new double[n], tall = new double[n];
        for (int i = 0; i < n; i++) {
            double t = i / (n - 1.0);
            path[i] = root.lerp(bend, t).lerp(bend.lerp(wrist, t), t);
            wide[i] = Mth.lerp(t, 34, 5.3 * G) * (1 + 0.1 * Math.sin(t * 9));
            tall[i] = wide[i] * 0.88;
        }
        s.plates(path, wide, tall, v(0, 1, 0), 18, Grain.ROCK, OBSIDIAN, FIRE, 0.16);
        for (int i = 2; i < n - 1; i++) {
            Vec3[] cross = Sculpt.across(path, i, v(0, 1, 0));
            Vec3 way = path[i].subtract(path[i - 1]).normalize(), up = cross[1];
            for (int k = -2; k <= 2; k++) {
                Vec3 lean = up.add(cross[0].scale(k * 0.5)).normalize(), foot = path[i].add(lean.scale(tall[i] * 0.85));
                s.spike(foot, foot.add(lean.scale(15 - Math.abs(k) * 3)).subtract(way.scale(9)), 3.4, 6, Grain.ROCK, shade(OBSIDIAN, 1.15));
            }
        }
        hand(s, time, wrist, tip, curl, g);
        // fire stands on all of it
        for (int i = 0; i < 80; i++) {
            double life = (time * (0.016 + 0.012 * chance(i, 41)) + chance(i, 42)) % 1, t = 0.1 + 0.88 * chance(i, 43);
            int k = Math.min(n - 2, (int) (t * (n - 1)));
            Vec3 at = path[k].lerp(path[k + 1], t * (n - 1) - k);
            double a = chance(i, 44) * Math.PI * 2, r = wide[k] * 0.92;
            Vec3 foot = at.add(Math.cos(a) * r, Math.sin(a) * r * 0.8, 0);
            s.flame(foot, v(Math.cos(a) * 5, 16 + 22 * chance(i, 45), 9).scale(0.5 + life * 0.7), 4.4 * (1 - life * 0.6), argb(i % 3 == 0 ? HOT : FIRE, 0.75 * (1 - life)), argb(BLOOD, 0));
        }
    }

    /** Where the closed hand lies: its wrist off the starboard beam, its knuckles over the rail, above the masts. */
    private static final Vec3 GRIP_WRIST = v(50, 35, 11), GRIP_KNUCKLE = v(24, 30, 1);

    /** The way one closed finger goes: over the deck, clear of the masts, and down onto the port rail. */
    private static Vec3[] closed(int finger, Vec3 from) {
        if (finger == 4) {
            // the thumb goes under the keel
            return new Vec3[]{from, v(20, 14, -13), v(13.5, 2, -12), v(9, -7, -10), v(3, -10, -9)};
        }
        double z = 13.5 - finger * 8.6, in = finger == 3 ? 2.5 : 0;
        return new Vec3[]{from, v(9, 33.5, z), v(-8, 29, z), v(-14.5 + in, 14, z), v(-10.5 + in, 3.5, z)};
    }

    private static void hand(Sculpt s, float time, Vec3 wrist, Vec3 tip, double curl, double g) {
        Vec3 f = tip.subtract(wrist).normalize();
        if (g > 0) f = f.lerp(GRIP_KNUCKLE.subtract(GRIP_WRIST).normalize(), g).normalize();
        Vec3 r = f.cross(v(0, 1, 0)).normalize(), u = r.cross(f).normalize();
        Vec3 knuckle = wrist.add(f.scale(9 * G));
        double[] steps = {-1.5, 0.3, 2, 3.8, 5.5, 7.3, 9, 10.2}, broad = {5.2, 5.8, 6.5, 7.2, 7.8, 7.9, 7.5, 5.6}, deep = {4, 3.8, 3.6, 3.6, 3.4, 3.2, 2.8, 1.6};
        Vec3[] palm = new Vec3[steps.length];
        for (int i = 0; i < steps.length; i++) {
            palm[i] = wrist.add(f.scale(steps[i] * G));
            broad[i] *= G;
            deep[i] *= G;
        }
        s.plates(palm, broad, deep, u, 20, Grain.ROCK, OBSIDIAN, FIRE, 0.17);
        // the spines on its back
        for (int i = 0; i < 15; i++) {
            Vec3 foot = wrist.add(f.scale((0.5 + i % 4 * 2.4) * G)).add(r.scale((i - 7) * 0.85 * G)).add(u.scale(2.7 * G));
            s.spike(foot, foot.add(u.scale((4.4 - Math.abs(i - 7) * 0.24) * G)).subtract(f.scale(2.6 * G)), 0.8 * G, 6, Grain.ROCK, shade(OBSIDIAN, 1.2));
        }
        s.orb(wrist.add(f.scale(5 * G)).subtract(u.scale(3.6 * G)), 6 * G, argb(FIRE, 0.4));
        double reach = tip.subtract(knuckle).length();
        for (int i = 0; i < 5; i++) {
            boolean thumb = i == 4;
            double off = (thumb ? 7 : -5.7 + i * 3.8) * G, length = (thumb ? 0.72 : i == 1 || i == 2 ? 1.05 : 0.9) * Mth.clamp(reach, 9 * G, 13 * G);
            double lazy = curl + 0.07 * Math.sin(time * 0.1 + i * 1.1);
            Vec3 at = thumb ? wrist.add(f.scale(3.5 * G)).add(r.scale(6.4 * G)) : knuckle.add(r.scale(off)).subtract(u.scale(0.2 * G));
            Vec3 way = f.add(r.scale(thumb ? 0.85 : off / G * 0.045)).normalize();
            Vec3[] joint = new Vec3[5];
            joint[0] = at.subtract(way.scale(G));
            for (int k = 1; k < 5; k++) {
                // each joint bends a little further in
                double angle = lazy * (k - 1.6) * 0.75;
                Vec3 dir = way.scale(Math.cos(angle)).subtract(u.scale(Math.sin(angle)));
                joint[k] = joint[k - 1].add(dir.scale(length * (k == 1 ? 0.34 : k == 4 ? 0.14 : 0.27)));
            }
            if (g > 0) {
                Vec3[] shut = closed(i, joint[0]);
                // the near joints close first, and the claws last
                for (int k = 1; k < 5; k++) joint[k] = joint[k].lerp(shut[k], ease(g * 1.45 - k * 0.11));
            }
            // two plates to a bone, and a swelling at each knuckle
            Vec3[] bones = new Vec3[9];
            double[] fat = new double[9];
            for (int k = 0; k < 9; k++) {
                bones[k] = k % 2 == 0 ? joint[k / 2] : joint[k / 2].lerp(joint[k / 2 + 1], 0.5);
                fat[k] = (thumb ? 1.85 : 1.65) * G * (1 - k * 0.062) * (k % 2 == 0 && k > 0 ? 1.1 : 0.95);
            }
            s.plates(bones, fat, fat, r, 11, Grain.ROCK, OBSIDIAN, FIRE, 0.15);
            for (int k = 1; k < 8; k++) {
                Vec3 along = bones[k + 1].subtract(bones[k - 1]).normalize(), back = along.cross(r).normalize();
                if (back.dot(u) < 0 && k < 5) back = back.scale(-1);
                s.spike(bones[k].add(back.scale(fat[k] * 0.8)), bones[k].add(back.scale(fat[k] + 1.6 * G)).subtract(along.scale(G)), 0.6 * G, 5, Grain.ROCK, shade(OBSIDIAN, 1.2));
            }
            Vec3 end = joint[4], line = end.subtract(joint[3]).normalize();
            Vec3 point = line.subtract(u.scale(0.45 * (1 - g))).add(g * (thumb ? 0 : 0.75), 0, 0).normalize();
            Vec3[] claw = {end.subtract(point.scale(0.6 * G)), end.add(point.scale(1.4 * G)), end.add(point.scale(2.6 * G)).subtract(u.scale(0.6 * G * (1 - g)))};
            s.tube(claw, new double[]{fat[8] * 0.95, fat[8] * 0.6, 0.05}, 8, Grain.ROCK, 0x4A2C24, 0.2);
            s.bright = true;
            s.spike(claw[1], claw[2].subtract(u.scale(0.3)), fat[8] * 0.5, 6, Grain.PLAIN, 0xFFC860);
            s.bright = false;
            s.orb(claw[2], 1.3 * G, argb(HOT, 0.7));
        }
    }
}
