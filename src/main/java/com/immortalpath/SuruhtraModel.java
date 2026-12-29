package com.immortalpath;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * The fire giant's body, sculpted rather than boxed: faceted lofts for trunk, limbs and skull, curved horns and
 * tusks, plates of obsidian over magma-red hide, and glowing cracks between them. Each move is a few key poses.
 * Model space: feet at the origin, up is +y, he faces +z and his right hand is on -x.
 */
class SuruhtraModel extends EntityRenderer<Suruhtra> {
    private static final ResourceLocation ATLAS =
            ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "textures/entity/suruhtra.png");
    private static final int HIDE = 0, CRUST = 1, BONE = 2, MOLTEN = 3, FULL = 0xF000F0;

    // the joints of a pose
    private static final int SINK = 0, LEAN = 1, TWIST = 2, HEAD = 3, RAX = 4, RAZ = 5, RE = 6, LAX = 7, LAZ = 8, LE = 9,
            RL = 10, RK = 11, LL = 12, LK = 13, BLADE = 14, ROLL = 15;

    private static final float[] GUARD = {0, 14, 0, -6, -28, 10, -55, -48, -30, -55, -4, 8, -4, 8, 40, 0};
    private static final float[] DRAG = {.14f, 26, -55, 6, 35, -8, -20, -5, -55, -60, -35, 30, 18, 25, -140, -20};
    private static final float[] SWEPT = {.12f, 22, 55, -4, -70, 30, -15, -75, -10, -30, 15, 15, -35, 35, 95, 80};
    private static final float[] RAISED = {-.02f, -12, 0, -14, -165, 20, -25, -165, -20, -25, -6, 8, 6, 10, -25, 0};
    private static final float[] SLAMMED = {.32f, 48, 0, 8, -55, 12, -15, -58, -14, -15, -45, 55, 30, 35, 108, 0};
    private static final float[] CROUCH = {.38f, 30, 0, -20, 20, -25, -40, 10, 25, -40, -55, 85, -15, 70, 130, 0};
    private static final float[] FLARE = {0, -16, 0, -22, -20, -60, -45, -20, 60, -45, -8, 8, 8, 8, 55, -30};
    private static final float[] SKY = {0, -6, 0, -26, -178, 8, -4, -30, 25, -50, -5, 6, 8, 8, 0, 0};
    private static final float[] KNEEL = {.58f, 34, 0, 22, -40, 5, -50, -35, -15, -60, -85, 110, 25, 80, 165, 0};
    private static final float[] PLANTED = {.45f, 30, 0, -12, -80, 24, -20, -82, -24, -20, -80, 95, 20, 75, 180, 0};

    SuruhtraModel(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0.9f * Suruhtra.SCALE;
    }

    @Override
    public ResourceLocation getTextureLocation(Suruhtra entity) {
        return ATLAS;
    }

    // ---- which pose ----

    private static float[] mix(float[] a, float[] b, float t) {
        float s = Mth.clamp(t, 0, 1);
        s = s * s * (3 - 2 * s);
        float[] out = new float[a.length];
        for (int i = 0; i < a.length; i++) out[i] = Mth.lerp(s, a[i], b[i]);
        return out;
    }

    /** Gathers into one pose, holds it, drives through to the next and settles back to guard. */
    private static float[] swing(float[] wind, float[] hit, float t, float gather, float strike, float recover, float end) {
        if (t < strike) return mix(GUARD, wind, t / gather);
        if (t < recover) return mix(wind, hit, (t - strike) / 3);
        return mix(hit, GUARD, (t - recover) / (end - recover));
    }

    private static float[] pose(Suruhtra.Attack attack, float t) {
        return switch (attack) {
            case CLEAVE -> swing(DRAG, SWEPT, t, 12, 14, 24, 34);
            case SLAM -> swing(RAISED, SLAMMED, t, 13, 16, 34, 44);
            case RETREAT -> t < 10 ? mix(GUARD, CROUCH, t / 3) : mix(CROUCH, GUARD, (t - 10) / 12);
            case AURA -> swing(CROUCH, FLARE, t, 9, 10, 16, 22);
            case METEOR -> t < 12 ? mix(GUARD, DRAG, t / 8) : t < 19 ? mix(DRAG, SKY, (t - 12) / 3)
                    : t < 26 ? mix(SKY, SWEPT, (t - 19) / 3) : t < 36 ? mix(SWEPT, SLAMMED, (t - 26) / 3)
                    : mix(SLAMMED, GUARD, (t - 36) / 10);
            case ASHEN -> t < 50 ? mix(GUARD, SKY, t / 10) : mix(SKY, GUARD, (t - 50) / 12);
            case ECHO -> swing(RAISED, SLAMMED, t, 22, 28, 50, 62);
            case TRANSITION -> t < 24 ? mix(GUARD, KNEEL, t / 8) : t < 46 ? mix(KNEEL, PLANTED, (t - 24) / 5)
                    : mix(PLANTED, GUARD, (t - 46) / 10);
            case STAGGER -> t < 32 ? mix(GUARD, KNEEL, t / 6) : mix(KNEEL, GUARD, (t - 32) / 8);
            default -> GUARD;
        };
    }

    // ---- drawing ----

    @Override
    public void render(Suruhtra entity, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        float age = entity.tickCount + partial;
        float t = age - entity.poseBegan;
        Suruhtra.Attack attack = entity.shown();
        float[] p = pose(attack, t).clone();
        if (entity.deathTime > 0) p = mix(p, KNEEL, (entity.deathTime + partial) / 20);
        boolean wroth = entity.phase() == 2;
        float heat = 0.8f + 0.2f * Mth.sin(age * (wroth ? 0.45f : 0.2f));

        // the legs walk under whatever the arms are doing
        float swing = entity.walkAnimation.position(partial), amount = Math.min(1, entity.walkAnimation.speed(partial) * 1.6f);
        if (entity.deathTime == 0 && p[SINK] < 0.2f) {
            float stride = Mth.cos(swing * 0.25f) * 32 * amount;
            p[RL] += stride;
            p[LL] -= stride;
            p[RK] += Math.max(0, -stride) * 0.9f;
            p[LK] += Math.max(0, stride) * 0.9f;
        }
        float breathe = Mth.sin(age * 0.07f) * 0.015f;
        float flare = attack == Suruhtra.Attack.AURA && t < 12 ? t / 12 : 0;

        int overlay = entity.hurtTime > 0 ? OverlayTexture.pack(OverlayTexture.u(0), OverlayTexture.v(true))
                : OverlayTexture.NO_OVERLAY;
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial, entity.yBodyRotO, entity.yBodyRot)));
        // in death he settles into the ground as a cooling heap
        float crumble = entity.deathTime == 0 ? 0 : Mth.clamp((entity.deathTime + partial - 24) / 36, 0, 1);
        pose.scale(Suruhtra.SCALE, Suruhtra.SCALE, Suruhtra.SCALE);
        pose.translate(0, -p[SINK] - crumble * 1.6, 0);
        if (crumble > 0) pose.scale(1 + crumble * 0.25f, 1 - crumble * 0.35f, 1 + crumble * 0.25f);

        VertexConsumer skin = buffers.getBuffer(RenderType.entityCutoutNoCull(ATLAS));
        Pen pen = new Pen(skin, light, overlay, wroth, heat + flare, crumble);
        legs(pen, pose, p[RL], p[RK], -0.34f);
        legs(pen, pose, p[LL], p[LK], 0.34f);

        // hips
        pen.loft(pose, HIDE, 8, new float[][]{{0.98f, 0, 0, .36f, .3f}, {1.22f, 0, 0, .46f, .36f}, {1.4f, 0, 0, .36f, .3f}});
        pen.plate(pose, new Vec3(0, 1.12, .34), new Vec3(0, -.2, 1), .26, .09);
        pen.plate(pose, new Vec3(0, 1.1, -.34), new Vec3(0, -.2, -1), .28, .08);
        pen.plate(pose, new Vec3(-.45, 1.18, 0), new Vec3(-1, -.2, 0), .24, .08);
        pen.plate(pose, new Vec3(.45, 1.18, 0), new Vec3(1, -.2, 0), .24, .08);

        pose.pushPose();
        pose.translate(0, 1.32, 0);
        pose.mulPose(Axis.YP.rotationDegrees(p[TWIST]));
        pose.mulPose(Axis.XP.rotationDegrees(p[LEAN]));
        trunk(pen, pose, breathe);
        head(pen, pose, p[HEAD], p[LEAN]);
        arm(pen, pose, -1, p[RAX], p[RAZ], p[RE]);
        // the sword is held in the right hand, so it is drawn from that hand's frame
        greatsword(pen, pose, p, null, age, wroth, attack, t);
        arm(pen, pose, 1, p[LAX], p[LAZ], p[LE]);
        // the see-through fire goes last: asking for its buffer closes the one the body is drawn into
        greatsword(null, pose, p, buffers, age, wroth, attack, t);
        pose.popPose();
        pose.popPose();
        super.render(entity, yaw, partial, pose, buffers, light);
    }

    private void legs(Pen pen, PoseStack pose, float hip, float knee, float x) {
        pose.pushPose();
        pose.translate(x, 1.14, 0);
        pose.mulPose(Axis.XP.rotationDegrees(hip));
        pose.mulPose(Axis.ZP.rotationDegrees(x * 12));
        pen.loft(pose, HIDE, 7, new float[][]{{.06f, 0, 0, .2f, .22f}, {-.18f, 0, .03f, .25f, .27f}, {-.55f, 0, 0, .15f, .16f}});
        pen.crack(pose, .03, new Vec3(0, -.05, .24), new Vec3(.05, -.2, .29), new Vec3(-.02, -.34, .25), new Vec3(.04, -.48, .18));
        pose.translate(0, -.56, 0);
        pose.mulPose(Axis.XP.rotationDegrees(knee));
        pen.plate(pose, new Vec3(0, 0, .17), new Vec3(0, .1, 1), .15, .12);
        pen.spike(pose, CRUST, new Vec3(0, .02, .2), new Vec3(0, .2, .34), .07, 5);
        pen.loft(pose, HIDE, 7, new float[][]{{.02f, 0, 0, .15f, .16f}, {-.2f, 0, -.04f, .19f, .2f}, {-.48f, 0, 0, .14f, .15f}});
        pen.loft(pose, CRUST, 7, new float[][]{{-.38f, 0, 0, .19f, .2f}, {-.52f, 0, .04f, .22f, .26f}, {-.58f, 0, .08f, .2f, .3f}});
        for (int i = -1; i <= 1; i++) {
            pen.spike(pose, BONE, new Vec3(i * .11, -.53, .3), new Vec3(i * .14, -.58, .46), .05, 4);
        }
        pose.popPose();
    }

    /** The hunched trunk: a narrow waist under a wide, heavy back. */
    private void trunk(Pen pen, PoseStack pose, float breathe) {
        float b = 1 + breathe * 3;
        pen.loft(pose, HIDE, 10, new float[][]{{-.02f, 0, 0, .33f, .28f}, {.18f, 0, .02f, .3f, .26f},
                {.42f, 0, .05f, .46f * b, .36f * b}, {.68f, 0, .02f, .66f * b, .44f * b}, {.86f, 0, -.04f, .68f, .4f},
                {1.0f, 0, -.04f, .42f, .28f}, {1.08f, 0, 0, .2f, .18f}});
        // the belly splits down the middle, and the ribs glow either side of it
        pen.crack(pose, .045, new Vec3(0, .02, .29), new Vec3(.03, .18, .29), new Vec3(-.04, .34, .39),
                new Vec3(.02, .52, .46), new Vec3(-.02, .7, .48), new Vec3(0, .86, .38));
        for (int side = -1; side <= 1; side += 2) {
            for (int i = 0; i < 3; i++) {
                double y = .24 + i * .13;
                pen.crack(pose, .028, new Vec3(side * .04, y + .04, .31 + i * .06), new Vec3(side * .18, y, .3 + i * .06),
                        new Vec3(side * (.3 + i * .08), y + .07, .2 + i * .04));
            }
            pen.plate(pose, new Vec3(side * .32, .7, .41), new Vec3(side * .35, .15, 1), .25, .1);
            pen.plate(pose, new Vec3(side * .3, .78, -.45), new Vec3(side * .3, .2, -1), .3, .12);
        }
        pen.plate(pose, new Vec3(0, .48, -.38), new Vec3(0, 0, -1), .26, .1);
        pen.crack(pose, .05, new Vec3(0, .1, -.3), new Vec3(.05, .35, -.42), new Vec3(-.03, .65, -.5), new Vec3(.02, .96, -.36));
        // a ridge of black spines down the back
        for (int i = 0; i < 5; i++) {
            double y = .3 + i * .17, z = -.34 - Math.sin(i * .7) * .12;
            pen.spike(pose, CRUST, new Vec3(0, y, z), new Vec3(0, y + .2, z - .26 - (i == 3 ? .1 : 0)), .1, 5);
        }
    }

    private void head(Pen pen, PoseStack pose, float nod, float lean) {
        pose.pushPose();
        pose.translate(0, 1.04, .14);
        // the head stays level however far the back bends
        pose.mulPose(Axis.XP.rotationDegrees(nod - lean * 0.7f));
        // the skull: a heavy brow, hollow cheeks
        pen.loft(pose, BONE, 9, new float[][]{{.06f, 0, .08f, .12f, .13f}, {.17f, 0, .08f, .19f, .2f},
                {.3f, 0, .08f, .25f, .24f}, {.4f, 0, .06f, .24f, .24f}, {.5f, 0, .01f, .15f, .17f}});
        // jaw with its tusks
        pen.loft(pose, BONE, 7, new float[][]{{-.09f, 0, .2f, .06f, .05f}, {-.02f, 0, .17f, .17f, .14f}, {.03f, 0, .14f, .18f, .13f}});
        pen.quad(pose, MOLTEN, new Vec3(-.13, .03, .29), new Vec3(.13, .03, .29), new Vec3(.1, .1, .28), new Vec3(-.1, .1, .28), true);
        for (int side = -1; side <= 1; side += 2) {
            pen.spike(pose, BONE, new Vec3(side * .15, -.01, .27), new Vec3(side * .24, .2, .41), .055, 5);
            pen.spike(pose, BONE, new Vec3(side * .06, .11, .3), new Vec3(side * .06, .02, .33), .028, 4);
            // eye sockets with a coal burning in each
            pen.plate(pose, new Vec3(side * .11, .27, .29), new Vec3(side * .2, 0, 1), .085, -.03);
            pen.glow(pose, new Vec3(side * .105, .265, .315), .04);
            pen.spike(pose, CRUST, new Vec3(side * .03, .34, .3), new Vec3(side * .24, .41, .27), .06, 4);
            // ram horns sweeping up and forward, and a second pair behind
            pen.horn(pose, new Vec3(side * .19, .39, .02), new Vec3(side * .5, .55, -.1), new Vec3(side * .56, .84, .12),
                    new Vec3(side * .42, 1.02, .34), .11);
            pen.horn(pose, new Vec3(side * .14, .4, -.12), new Vec3(side * .26, .5, -.32), new Vec3(side * .34, .62, -.44),
                    new Vec3(side * .36, .8, -.46), .07);
        }
        pen.crack(pose, .025, new Vec3(0, .5, .14), new Vec3(.03, .42, .3), new Vec3(-.01, .33, .33), new Vec3(.02, .22, .3));
        pose.popPose();
    }

    private void arm(Pen pen, PoseStack pose, int side, float x, float z, float elbow) {
        pose.pushPose();
        pose.translate(side * .72, .82, -.02);
        pose.mulPose(Axis.ZP.rotationDegrees(z));
        pose.mulPose(Axis.XP.rotationDegrees(x));
        // the shoulder: a boulder of crust with flame-shaped horns
        pen.loft(pose, CRUST, 7, new float[][]{{-.2f, side * .04f, 0, .2f, .22f}, {.02f, side * .05f, 0, .3f, .3f},
                {.2f, side * .02f, 0, .2f, .22f}, {.27f, 0, 0, .06f, .08f}});
        pen.horn(pose, new Vec3(side * .12, .18, -.04), new Vec3(side * .34, .34, -.08), new Vec3(side * .36, .56, -.14),
                new Vec3(side * .28, .74, -.28), .1);
        pen.spike(pose, CRUST, new Vec3(side * .18, .12, .1), new Vec3(side * .42, .34, .14), .08, 5);
        pen.spike(pose, CRUST, new Vec3(side * .05, .2, -.2), new Vec3(side * .1, .46, -.4), .08, 5);
        pen.crack(pose, .035, new Vec3(side * .12, .16, .2), new Vec3(side * .28, .03, .2), new Vec3(side * .26, -.14, .16));
        pen.loft(pose, HIDE, 7, new float[][]{{-.08f, 0, 0, .18f, .19f}, {-.3f, 0, .02f, .2f, .21f}, {-.56f, 0, 0, .14f, .15f}});
        pose.translate(0, -.56, 0);
        pose.mulPose(Axis.XP.rotationDegrees(elbow));
        pen.spike(pose, CRUST, new Vec3(0, .02, -.1), new Vec3(0, .1, -.32), .08, 5);
        // forearms thicker than the upper arm, split with fire
        pen.loft(pose, HIDE, 8, new float[][]{{.02f, 0, 0, .14f, .15f}, {-.2f, 0, 0, .23f, .24f}, {-.52f, 0, 0, .15f, .15f}});
        pen.crack(pose, .032, new Vec3(side * .02, -.02, .16), new Vec3(side * .08, -.18, .25), new Vec3(-side * .03, -.33, .23),
                new Vec3(side * .04, -.5, .16));
        pen.plate(pose, new Vec3(side * .22, -.24, 0), new Vec3(side, 0, 0), .16, .08);
        pen.loft(pose, CRUST, 7, new float[][]{{-.5f, 0, 0, .17f, .17f}, {-.66f, 0, .02f, .2f, .18f}, {-.8f, 0, .03f, .13f, .12f}});
        pose.popPose();
    }

    /** A two-handed blade longer than he is tall: its steel when given a pen, its fire and ash when given buffers. */
    private void greatsword(Pen pen, PoseStack pose, float[] p, MultiBufferSource buffers, float age, boolean wroth,
                            Suruhtra.Attack attack, float t) {
        pose.pushPose();
        // follow the right arm down to the fist
        pose.translate(-.72, .82, -.02);
        pose.mulPose(Axis.ZP.rotationDegrees(p[RAZ]));
        pose.mulPose(Axis.XP.rotationDegrees(p[RAX]));
        pose.translate(0, -.56, 0);
        pose.mulPose(Axis.XP.rotationDegrees(p[RE]));
        pose.translate(0, -.68, .04);
        // the blade's angle is given against the ground, whatever the arm and back are doing
        pose.mulPose(Axis.XP.rotationDegrees(p[BLADE] - (p[LEAN] + p[RAX] + p[RE])));
        pose.mulPose(Axis.ZP.rotationDegrees(p[ROLL]));

        // his father's blade swells over it while he gathers the last stroke
        float stretch = attack == Suruhtra.Attack.ECHO ? 1 + Mth.clamp((t - 8) / 18, 0, 1) - Mth.clamp((t - 40) / 14, 0, 1) : 1;
        if (pen == null) {
            flames(pose, buffers, age, wroth, 2.7 * stretch);
            pose.popPose();
            return;
        }
        pen.loft(pose, CRUST, 6, new float[][]{{-.62f, 0, 0, .02f, .02f}, {-.52f, 0, 0, .11f, .11f}, {-.44f, 0, 0, .05f, .05f},
                {.22f, 0, 0, .055f, .055f}});
        pen.glow(pose, new Vec3(0, -.53, 0), .06);
        for (int side = -1; side <= 1; side += 2) {
            pen.horn(pose, new Vec3(0, .26, 0), new Vec3(side * .24, .24, 0), new Vec3(side * .38, .36, 0),
                    new Vec3(side * .4, .6, 0), .09);
        }
        pose.pushPose();
        pose.scale(1, stretch, 1);
        // blade: a black body, ragged, with a white-hot heart
        double[][] outline = {{.2, .3}, {.26, .75}, {.2, .86}, {.29, 1.3}, {.23, 1.42}, {.31, 1.9}, {.22, 2.0}, {.24, 2.35}, {0, 2.85}};
        for (int i = 0; i + 1 < outline.length; i++) {
            double w0 = outline[i][0], y0 = outline[i][1], w1 = outline[i + 1][0], y1 = outline[i + 1][1];
            for (int face = -1; face <= 1; face += 2) {
                for (int side = -1; side <= 1; side += 2) {
                    pen.quad(pose, CRUST, new Vec3(0, y0, face * .07), new Vec3(side * w0, y0, 0), new Vec3(side * w1, y1, 0),
                            new Vec3(0, y1, face * (w1 == 0 ? 0 : .07)), false);
                }
            }
            pen.ribbon(pose, new Vec3(w0, y0, 0), new Vec3(w1, y1, 0), .035);
            pen.ribbon(pose, new Vec3(-w0, y0, 0), new Vec3(-w1, y1, 0), .035);
        }
        for (int face = -1; face <= 1; face += 2) {
            double z = face * .078;
            pen.crack(pose, .075, new Vec3(0, .34, z), new Vec3(face * .04, .9, z), new Vec3(-face * .05, 1.5, z),
                    new Vec3(face * .02, 2.1, z), new Vec3(0, 2.6, face * .05));
        }
        pose.popPose();
        pose.popPose();
    }

    private void flames(PoseStack pose, MultiBufferSource buffers, float age, boolean wroth, double top) {
        VertexConsumer fire = buffers.getBuffer(RenderType.entityTranslucentEmissive(ATLAS));
        Pen flames = new Pen(fire, FULL, OverlayTexture.NO_OVERLAY, wroth, 1, 0);
        for (int strand = 0; strand < (wroth ? 3 : 2); strand++) {
            Vec3 previous = null;
            double wide = 0;
            for (int i = 0; i <= 18; i++) {
                double u = i / 18.0, turn = age * .35 + u * 9 + strand * Math.PI * 2 / 3;
                double out = .26 + .1 * Math.sin(u * 7 - age * .5);
                Vec3 at = new Vec3(Math.cos(turn) * out, .3 + u * top, Math.sin(turn) * out * .7);
                double width = .17 * Math.sin(Math.PI * Math.min(.98, u + .06));
                if (previous != null) {
                    int colour = strand == 0 ? 0xfff2c8 : 0xff8a1e;
                    flames.flat(pose, previous, at, at.add(0, width, 0), previous.add(0, wide, 0), colour,
                            (float) (.7 * (1 - u * .4)));
                }
                previous = at;
                wide = width;
            }
        }
        // dark ash peeling off the upper blade
        for (int i = 0; i < 7; i++) {
            double life = (age * .03 + i / 7.0) % 1;
            Vec3 at = new Vec3(Math.sin(i * 2.4) * .3 * life, .7 + (i % 5) * .45 + life * .7, -.2 - life * .5);
            double s = .08 + life * .16;
            flames.flat(pose, at.add(-s, 0, 0), at.add(0, -s, 0), at.add(s, 0, 0), at.add(0, s, 0), 0x2a2422,
                    (float) (.45 * (1 - life)));
        }
    }

    /** Lays faces into a vertex buffer, lit from their own slope or burning by themselves. */
    private static final class Pen {
        private final VertexConsumer buffer;
        private final int light, overlay;
        private final boolean wroth;
        private final float heat, cooled;

        Pen(VertexConsumer buffer, int light, int overlay, boolean wroth, float heat, float cooled) {
            this.buffer = buffer;
            this.light = light;
            this.overlay = overlay;
            this.wroth = wroth;
            this.heat = heat;
            this.cooled = cooled;
        }

        private void put(PoseStack pose, Vec3 p, float u, float v, int argb, int lit, Vec3 n) {
            var last = pose.last();
            buffer.addVertex(last, (float) p.x, (float) p.y, (float) p.z).setColor(argb).setUv(u, v).setOverlay(overlay)
                    .setLight(lit).setNormal(last, (float) n.x, (float) n.y, (float) n.z);
        }

        /** The colour of what glows: orange, and near white in his second life, going dull as he dies. */
        private int ember() {
            float g = Mth.clamp((wroth ? 0.86f : 0.62f) * heat, 0, 1), b = Mth.clamp((wroth ? 0.55f : 0.16f) * heat, 0, 1);
            float keep = 1 - cooled * 0.8f;
            return 0xff000000 | (int) (255 * keep) << 16 | (int) (255 * g * keep) << 8 | (int) (255 * b * keep);
        }

        private void face(PoseStack pose, int tile, Vec3 a, Vec3 b, Vec3 c, Vec3 d, Vec3 normal, boolean glow) {
            float u0 = tile % 2 * 0.5f + 0.01f, v0 = tile / 2 * 0.5f + 0.01f, u1 = u0 + 0.48f, v1 = v0 + 0.48f;
            int colour = glow ? ember() : -1;
            int lit = glow && cooled < 0.5f ? FULL : light;
            Vec3 n = glow ? new Vec3(0, 1, 0) : normal;
            put(pose, a, u0, v0, colour, lit, n);
            put(pose, b, u1, v0, colour, lit, n);
            put(pose, c, u1, v1, colour, lit, n);
            put(pose, d, u0, v1, colour, lit, n);
        }

        private static Vec3 outward(Vec3 a, Vec3 b, Vec3 c, Vec3 d, Vec3 from) {
            Vec3 n = c.subtract(a).cross(d.subtract(b));
            if (n.lengthSqr() < 1.0E-10) return new Vec3(0, 1, 0);
            n = n.normalize();
            return n.dot(a.add(b).add(c).add(d).scale(0.25).subtract(from)) < 0 ? n.scale(-1) : n;
        }

        void quad(PoseStack pose, int tile, Vec3 a, Vec3 b, Vec3 c, Vec3 d, boolean glow) {
            face(pose, tile, a, b, c, d, outward(a, b, c, d, new Vec3(0, a.y, 0)), glow);
        }

        /** A skin of flat facets over rings given as {y, x, z, radius x, radius z}, bottom to top or top to bottom. */
        void loft(PoseStack pose, int tile, int sides, float[][] rings) {
            for (int i = 0; i + 1 < rings.length; i++) {
                float[] a = rings[i], c = rings[i + 1];
                Vec3 middle = new Vec3((a[1] + c[1]) / 2, (a[0] + c[0]) / 2, (a[2] + c[2]) / 2);
                for (int j = 0; j < sides; j++) {
                    Vec3 p0 = rim(a, j, sides), p1 = rim(a, j + 1, sides), p2 = rim(c, j + 1, sides), p3 = rim(c, j, sides);
                    face(pose, tile, p0, p1, p2, p3, outward(p0, p1, p2, p3, middle), false);
                }
            }
            for (int end : new int[]{0, rings.length - 1}) {
                float[] r = rings[end];
                Vec3 centre = new Vec3(r[1], r[0], r[2]);
                float other = rings[end == 0 ? 1 : rings.length - 2][0];
                Vec3 n = new Vec3(0, r[0] > other ? 1 : -1, 0);
                for (int j = 0; j < sides; j++) {
                    face(pose, tile, centre, rim(r, j, sides), rim(r, j + 1, sides), centre, n, false);
                }
            }
        }

        private static Vec3 rim(float[] r, int j, int sides) {
            double a = (j + 0.5) * Math.PI * 2 / sides;
            return new Vec3(r[1] + Math.sin(a) * r[3], r[0], r[2] + Math.cos(a) * r[4]);
        }

        /** A cone from a base to a point. */
        void spike(PoseStack pose, int tile, Vec3 base, Vec3 tip, double radius, int sides) {
            Vec3 way = tip.subtract(base).normalize();
            Vec3 u = way.cross(Math.abs(way.y) < 0.9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0)).normalize(), v = way.cross(u);
            for (int j = 0; j < sides; j++) {
                double a = Math.PI * 2 * j / sides, c = Math.PI * 2 * (j + 1) / sides;
                Vec3 p = base.add(u.scale(Math.cos(a) * radius)).add(v.scale(Math.sin(a) * radius));
                Vec3 q = base.add(u.scale(Math.cos(c) * radius)).add(v.scale(Math.sin(c) * radius));
                face(pose, tile, p, q, tip, tip, outward(p, q, tip, tip, base), false);
            }
        }

        /** A curved horn through four points, thinning to nothing, its tip red hot. */
        void horn(PoseStack pose, Vec3 a, Vec3 b, Vec3 c, Vec3 d, double radius) {
            Vec3[] points = {a, b, c, d};
            for (int i = 0; i < 3; i++) {
                Vec3 from = points[i], to = points[i + 1];
                Vec3 way = to.subtract(from).normalize();
                Vec3 u = way.cross(Math.abs(way.y) < 0.9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0)).normalize(), v = way.cross(u);
                double r0 = radius * (1 - i / 3.0), r1 = radius * (1 - (i + 1) / 3.0);
                for (int j = 0; j < 5; j++) {
                    double s = Math.PI * 2 * j / 5, e = Math.PI * 2 * (j + 1) / 5;
                    Vec3 p0 = from.add(u.scale(Math.cos(s) * r0)).add(v.scale(Math.sin(s) * r0));
                    Vec3 p1 = from.add(u.scale(Math.cos(e) * r0)).add(v.scale(Math.sin(e) * r0));
                    Vec3 p2 = to.add(u.scale(Math.cos(e) * r1)).add(v.scale(Math.sin(e) * r1));
                    Vec3 p3 = to.add(u.scale(Math.cos(s) * r1)).add(v.scale(Math.sin(s) * r1));
                    face(pose, i == 2 ? MOLTEN : CRUST, p0, p1, p2, p3, outward(p0, p1, p2, p3, from), i == 2);
                }
            }
        }

        /** An irregular slab of obsidian crust, raised in the middle; a negative height sinks it into a socket. */
        void plate(PoseStack pose, Vec3 at, Vec3 normal, double radius, double height) {
            Vec3 n = normal.normalize();
            Vec3 u = n.cross(Math.abs(n.y) < 0.9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0)).normalize(), v = n.cross(u);
            Vec3 peak = at.add(n.scale(height));
            double[] jag = {1, .72, 1.12, .8, 1.05, .7};
            for (int j = 0; j < 6; j++) {
                double a = Math.PI / 3 * j, c = Math.PI / 3 * (j + 1);
                Vec3 p = at.add(u.scale(Math.cos(a) * radius * jag[j])).add(v.scale(Math.sin(a) * radius * jag[j]));
                Vec3 q = at.add(u.scale(Math.cos(c) * radius * jag[(j + 1) % 6])).add(v.scale(Math.sin(c) * radius * jag[(j + 1) % 6]));
                face(pose, CRUST, p, q, peak, peak, outward(p, q, peak, peak, at.subtract(n.scale(.2))), false);
                ribbon(pose, p, q, .014);
            }
        }

        /** A thin glowing edge between two points, seen from any side. */
        void ribbon(PoseStack pose, Vec3 from, Vec3 to, double width) {
            Vec3 way = to.subtract(from);
            if (way.lengthSqr() < 1.0E-8) return;
            Vec3 side = way.cross(new Vec3(0, 0, 1));
            if (side.lengthSqr() < 1.0E-8) side = new Vec3(1, 0, 0);
            side = side.normalize().scale(width / 2);
            Vec3 other = way.cross(side).normalize().scale(width / 2);
            for (Vec3 across : new Vec3[]{side, other}) {
                face(pose, MOLTEN, from.subtract(across), from.add(across), to.add(across), to.subtract(across), across, true);
            }
        }

        /** A jagged crack of fire through the hide. */
        void crack(PoseStack pose, double width, Vec3... points) {
            for (int i = 0; i + 1 < points.length; i++) ribbon(pose, points[i], points[i + 1], width);
        }

        /** A burning coal. */
        void glow(PoseStack pose, Vec3 at, double r) {
            Vec3[] tips = {at.add(r, 0, 0), at.add(0, 0, r), at.add(-r, 0, 0), at.add(0, 0, -r)};
            for (int i = 0; i < 4; i++) {
                face(pose, MOLTEN, tips[i], tips[(i + 1) % 4], at.add(0, r, 0), at.add(0, r, 0), at, true);
                face(pose, MOLTEN, tips[i], tips[(i + 1) % 4], at.add(0, -r, 0), at.add(0, -r, 0), at, true);
            }
        }

        /** A see-through sheet of one colour, for flame and smoke. */
        void flat(PoseStack pose, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int rgb, float alpha) {
            int colour = (int) (Mth.clamp(alpha, 0, 1) * 255) << 24 | rgb;
            Vec3 n = new Vec3(0, 1, 0);
            put(pose, a, .76f, .76f, colour, FULL, n);
            put(pose, b, .77f, .76f, colour, FULL, n);
            put(pose, c, .77f, .77f, colour, FULL, n);
            put(pose, d, .76f, .77f, colour, FULL, n);
        }
    }
}
