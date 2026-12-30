package com.immortalpath;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * The White Bone Ghost Devil, sculpted: a slender woman of smooth lofts with long moving hair and cloth, one look for
 * each life. Jade silk and a pipa; black and crimson with a red sword; a hooded shroud and a blade of blood.
 * She is posed by the same {@link ChoreoClient.Pose} the other champions use, so her moves read as before.
 * Model space: feet at the origin, up is +y, she faces +z and her right hand is on -x.
 */
class GhostDevilModel extends EntityRenderer<SectContent.SectFighter> {
    private static final ResourceLocation WHITE =
            ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "textures/entity/white.png");
    private static final int FULL = 0xF000F0;

    private static final int SKIN = 0xf2d6c8, PALE = 0xd9d0d6, LIPS = 0xb8242c, INK = 0x17131a, HAIR = 0x15121a,
            AUBURN = 0x3a1d1a;
    private static final int JADE = 0x2f9c84, JADE_DEEP = 0x176555, MINT = 0xa9ddca, CREAM = 0xf3ead8, GOLD = 0xd8b45a,
            WOOD = 0x5a3a26, BRONZE = 0x8a6a3a;
    private static final int BLACK = 0x17121a, CHARCOAL = 0x2a222c, CRIMSON = 0x8e1222, SCARLET = 0xc81e2a,
            SILVER = 0xc9ced8, GLOWRED = 0xff2a30, HOT = 0xffb0a0, SHROUD = 0x0d0b12;

    GhostDevilModel(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0.5f;
    }

    @Override
    public ResourceLocation getTextureLocation(SectContent.SectFighter entity) {
        return WHITE;
    }

    /** Where her limbs are this frame. */
    private record Frame(float age, float twist, float lift, float rx, float ry, float rz, float lx, float ly, float lz,
                         float elbowR, float elbowL, float legR, float legL, float nod, float look, float wind, int life,
                         boolean resting) {}

    @Override
    public void render(SectContent.SectFighter entity, float yaw, float partial, PoseStack pose,
                       MultiBufferSource buffers, int light) {
        super.render(entity, yaw, partial, pose, buffers, light);
        if (entity.isInvisible() || !(entity instanceof GhostDevil devil)) return;
        float age = entity.tickCount + partial;
        int life = Mth.clamp(devil.phase(), 1, 3);
        ChoreoClient.Pose act = ChoreoClient.poseOf(entity, partial);
        float w = Mth.clamp(act.w(), 0, 1);

        // how she stands when nothing is asked of her: {right x, y, z, left x, y, z, right elbow, left elbow}
        float[] rest = switch (life) {
            // one hand on the strings, the other on the neck
            case 1 -> new float[]{-.3f, -.4f, .1f, -.25f, -.35f, -.1f, -1.0f, -1.95f};
            // both hands lifting the hilt above her head
            case 2 -> new float[]{-2.9f, 0, .36f, -2.9f, 0, -.36f, -.25f, -.25f};
            // the blade cradled across her, the free hand open below it
            default -> new float[]{-.2f, -.9f, .1f, -.25f, .9f, -.1f, -1.2f, -1.3f};
        };
        float walk = entity.walkAnimation.position(partial), speed = Math.min(1, entity.walkAnimation.speed(partial));
        float stride = Mth.cos(walk * .66f) * .8f * speed;
        float idle = Mth.sin(age * .06f) * .03f;
        float rx = Mth.lerp(w, rest[0] + idle, act.rx()), ry = Mth.lerp(w, rest[1], act.ry()),
                rz = Mth.lerp(w, rest[2], act.rz());
        float lx = Mth.lerp(w, rest[3] - idle, act.lx()), ly = Mth.lerp(w, rest[4], act.ly()),
                lz = Mth.lerp(w, rest[5], act.lz());
        float elbowR = Mth.lerp(w, rest[6], -.2f), elbowL = Mth.lerp(w, rest[7], -.2f);
        float legR = Mth.lerp(w, -stride * .7f, -act.leg()), legL = Mth.lerp(w, stride * .7f, act.leg());
        float bodyYaw = Mth.rotLerp(partial, entity.yBodyRotO, entity.yBodyRot);
        float look = Mth.clamp(Mth.wrapDegrees(Mth.rotLerp(partial, entity.yHeadRotO, entity.yHeadRot) - bodyYaw), -50, 50);
        float nod = Mth.lerp(partial, entity.xRotO, entity.getXRot()) + (float) Math.toDegrees(act.head() * w);
        float wind = .12f + speed * .6f + w * .25f + (life == 3 ? .12f : 0);
        Frame f = new Frame(age, act.twist() * .6f * w, act.lift() * w, rx, ry, rz, lx, ly, lz, elbowR, elbowL, legR,
                legL, nod, look, wind, life, w < .5f && entity.deathTime == 0);

        int overlay = entity.hurtTime > 0 || entity.deathTime > 0
                ? OverlayTexture.pack(OverlayTexture.u(0), OverlayTexture.v(true)) : OverlayTexture.NO_OVERLAY;
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-bodyYaw));
        pose.translate(0, f.lift, 0);
        pose.mulPose(Axis.YP.rotationDegrees(act.spin() * 360 * w));
        pose.mulPose(Axis.XP.rotationDegrees(act.lean() * w));
        pose.scale(1.08f, 1.08f, 1.08f);
        // solid things first: asking for the see-through buffer closes the solid one
        figure(new Pen(buffers.getBuffer(RenderType.entityCutoutNoCull(WHITE)), false, light, overlay), pose, f);
        figure(new Pen(buffers.getBuffer(RenderType.entityTranslucent(WHITE)), true, light, overlay), pose, f);
        pose.popPose();

        ItemStack taken = devil.stolen();
        if (life == 3 && !taken.isEmpty()) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(-bodyYaw));
            pose.translate(.75, 1.7 + Math.sin(age * .1) * .08, -.5);
            pose.mulPose(Axis.YP.rotationDegrees(Mth.sin(age * .05f) * 30));
            pose.scale(.9f, .9f, .9f);
            Minecraft.getInstance().getItemRenderer().renderStatic(taken, ItemDisplayContext.FIXED, FULL,
                    OverlayTexture.NO_OVERLAY, pose, buffers, entity.level(), entity.getId());
            pose.popPose();
        }
    }

    private void figure(Pen pen, PoseStack pose, Frame f) {
        legs(pen, pose, f.legR, -.09f, f);
        legs(pen, pose, f.legL, .09f, f);
        skirt(pen, pose, f);

        pose.pushPose();
        pose.translate(0, 1.0, 0);
        pose.mulPose(Axis.YP.rotation(-f.twist));
        pose.translate(0, -1.0, 0);
        torso(pen, pose, f);
        head(pen, pose, f);
        arm(pen, pose, f, -1, f.rx, f.ry, f.rz);
        arm(pen, pose, f, 1, f.lx, f.ly, f.lz);
        if (f.life == 1) pipa(pen, pose);
        if (f.resting && f.life > 1) {
            // at rest the blade is placed against her body; in a move it follows the hand
            pose.pushPose();
            if (f.life == 2) {
                pose.translate(-.02, 1.99, .09);
                pose.mulPose(Axis.ZP.rotationDegrees(-146));
                redSword(pen, pose);
            } else {
                pose.translate(.05, 1.12, .24);
                pose.mulPose(Axis.ZP.rotationDegrees(50));
                bloodBlade(pen, pose);
            }
            pose.popPose();
        }
        ribbons(pen, pose, f);
        pose.popPose();
    }

    // ---- body ----

    private void legs(Pen pen, PoseStack pose, float swing, float x, Frame f) {
        pose.pushPose();
        pose.translate(x, .98, 0);
        pose.mulPose(Axis.XP.rotation(swing));
        int cloth = f.life == 1 ? CREAM : BLACK;
        pen.tube(pose, cloth, 8, new float[][]{{0, 0, 0, .085f, .09f}, {-.45f, 0, 0, .055f, .06f}, {-.8f, 0, 0, .045f, .05f}});
        pen.tube(pose, f.life == 1 ? JADE_DEEP : INK, 8, new float[][]{{-.8f, 0, 0, .05f, .055f},
                {-.92f, 0, .02f, .05f, .08f}, {-.975f, 0, .07f, .03f, .07f}, {-.98f, 0, .1f, 0, 0}});
        pose.popPose();
    }

    private void torso(Pen pen, PoseStack pose, Frame f) {
        int cloth = f.life == 1 ? CREAM : f.life == 2 ? BLACK : SHROUD;
        float breathe = Mth.sin(f.age * .08f) * .004f;
        pen.tube(pose, cloth, 14, new float[][]{{.93f, 0, 0, .15f, .11f}, {1.06f, 0, 0, .1f, .082f},
                {1.2f, 0, .01f, .12f, .095f}, {1.32f, 0, .02f, .155f + breathe, .12f + breathe},
                {1.42f, 0, 0, .16f, .095f}, {1.5f, 0, -.005f, .17f, .075f}, {1.54f, 0, 0, .06f, .05f}});
        // neck
        pen.tube(pose, f.life == 3 ? PALE : SKIN, 10, new float[][]{{1.51f, 0, 0, .042f, .042f}, {1.64f, 0, .005f, .037f, .037f}});
        if (f.life == 1) {
            // crossed collar trimmed in jade, a wide sash and a gold clasp
            pen.band(pose, JADE, .014, new Vec3(-.1, 1.52, .045), new Vec3(-.03, 1.42, .1), new Vec3(.06, 1.28, .135),
                    new Vec3(.1, 1.12, .11));
            pen.band(pose, JADE, .014, new Vec3(.1, 1.52, .045), new Vec3(.04, 1.43, .1), new Vec3(-.01, 1.36, .122));
            pen.tube(pose, JADE, 14, new float[][]{{1.0f, 0, 0, .14f, .115f}, {1.1f, 0, 0, .112f, .093f}});
            pen.tube(pose, GOLD, 14, new float[][]{{1.085f, 0, 0, .118f, .099f}, {1.105f, 0, 0, .116f, .097f}});
            flower(pen, pose, new Vec3(.02, 1.05, .12), new Vec3(0, 0, 1), .04, CREAM);
            flower(pen, pose, new Vec3(-.14, 1.47, .06), new Vec3(-.4, .3, 1), .035, CREAM);
        } else if (f.life == 2) {
            // a high red-edged collar, scarlet shoulders, a belt with a silver plate
            pen.tube(pose, BLACK, 12, new float[][]{{1.52f, 0, 0, .06f, .055f}, {1.6f, 0, 0, .048f, .048f}});
            pen.tube(pose, SCARLET, 12, new float[][]{{1.595f, 0, 0, .05f, .05f}, {1.61f, 0, 0, .05f, .05f}});
            for (int s = -1; s <= 1; s += 2) {
                pen.tube(pose, CRIMSON, 10, new float[][]{{1.39f, s * .14f, 0, .06f, .09f}, {1.5f, s * .14f, 0, .07f, .082f},
                        {1.53f, s * .12f, 0, .03f, .04f}});
                pen.band(pose, SILVER, .006, new Vec3(s * .02, 1.5, .08), new Vec3(s * .09, 1.34, .125), new Vec3(s * .06, 1.14, .1));
            }
            pen.tube(pose, CHARCOAL, 14, new float[][]{{1.0f, 0, 0, .132f, .104f}, {1.12f, 0, 0, .112f, .092f}});
            pen.tube(pose, CRIMSON, 14, new float[][]{{1.055f, 0, 0, .128f, .103f}, {1.075f, 0, 0, .125f, .101f}});
            pen.gem(pose, SILVER, new Vec3(0, 1.065, .11), .03, false);
        } else {
            pen.band(pose, CRIMSON, .012, new Vec3(-.08, 1.52, .05), new Vec3(0, 1.3, .14), new Vec3(.08, 1.52, .05));
            pen.gem(pose, GLOWRED, new Vec3(0, 1.3, .15), .022, true);
        }
    }

    // ---- head ----

    private void head(Pen pen, PoseStack pose, Frame f) {
        pose.pushPose();
        pose.translate(0, 1.62, 0);
        pose.mulPose(Axis.YP.rotationDegrees(-f.look * .8f));
        pose.mulPose(Axis.XP.rotationDegrees(f.nod * .8f));
        int skin = f.life == 3 ? PALE : SKIN;
        pen.tube(pose, skin, 16, new float[][]{{0, 0, .035f, .014f, .014f}, {.025f, 0, .024f, .056f, .062f},
                {.07f, 0, .012f, .085f, .09f}, {.13f, 0, 0, .095f, .1f}, {.19f, 0, -.004f, .09f, .096f},
                {.235f, 0, -.008f, .062f, .07f}, {.255f, 0, -.01f, 0, 0}});
        // face: nose, lips, brows and long eyes
        pen.spike(pose, skin, new Vec3(0, .115, .095), new Vec3(0, .08, .118), .011, false);
        pen.band(pose, LIPS, .006, new Vec3(-.024, .052, .095), new Vec3(-.008, .058, .1), new Vec3(0, .054, .101),
                new Vec3(.008, .058, .1), new Vec3(.024, .052, .095));
        pen.band(pose, LIPS, .006, new Vec3(-.018, .048, .096), new Vec3(0, .043, .1), new Vec3(.018, .048, .096));
        for (int s = -1; s <= 1; s += 2) {
            // in her second life the fringe hides one eye
            if (f.life == 2 && s == 1) continue;
            pen.band(pose, HAIR, .004, new Vec3(s * .016, .152, .1), new Vec3(s * .042, .162, .096), new Vec3(s * .066, .154, .083));
            pen.band(pose, INK, .006, new Vec3(s * .018, .125, .099), new Vec3(s * .038, .134, .098), new Vec3(s * .062, .132, .087));
            boolean burning = f.life > 1;
            pen.gem(pose, burning ? GLOWRED : 0x2a4a40, new Vec3(s * .038, .123, .097), .0085, burning);
        }
        if (f.life == 3) hood(pen, pose);
        hair(pen, pose, f);
        if (f.life == 1) crown(pen, pose, f);
        if (f.life == 2) {
            // a knot held by a red cord and two silver pins
            pen.tube(pose, HAIR, 10, new float[][]{{.23f, 0, -.04f, .045f, .045f}, {.29f, 0, -.05f, .05f, .05f}, {.33f, 0, -.05f, 0, 0}});
            pen.tube(pose, SCARLET, 10, new float[][]{{.245f, 0, -.042f, .048f, .048f}, {.262f, 0, -.043f, .05f, .05f}});
            pen.band(pose, SILVER, .006, new Vec3(-.13, .3, -.03), new Vec3(.11, .25, -.07));
        }
        pose.popPose();
    }

    private void hair(Pen pen, PoseStack pose, Frame f) {
        int colour = f.life == 3 ? AUBURN : HAIR;
        if (f.life != 3) {
            // the cap, set back so the face stays clear; under the hood there is no need of one
            pen.tube(pose, colour, 16, new float[][]{{.04f, 0, -.05f, .075f, .06f}, {.13f, 0, -.028f, .108f, .09f},
                    {.2f, 0, -.012f, .106f, .112f}, {.25f, 0, -.012f, .076f, .086f}, {.275f, 0, -.012f, 0, 0}});
        }
        for (int s = -1; s <= 1; s += 2) {
            // a parted fringe sweeping to each side, and a long lock before each shoulder
            pen.band(pose, colour, .02, new Vec3(0, .235, .07), new Vec3(s * .055, .205, .092), new Vec3(s * .098, .13, .055),
                    new Vec3(s * .104, .02, .035));
            float sway = Mth.sin(f.age * .09f + s) * .025f * (1 + f.wind * 2);
            pen.strand(pose, colour, .026, new Vec3(s * .095, .14, .02), new Vec3(s * .12, -.04, .055),
                    new Vec3(s * .12 + sway, -.22, .12), new Vec3(s * .14 + sway * 2, -.42, .11 - f.wind * .1));
        }
        if (f.life == 2) {
            // the lock that falls across her left eye
            pen.band(pose, HAIR, .032, new Vec3(.01, .255, .075), new Vec3(.045, .17, .112), new Vec3(.066, .095, .104),
                    new Vec3(.09, .02, .075));
        }
        if (f.life == 3) return;
        int strands = 11;
        for (int i = 0; i < strands; i++) {
            double u = i / (strands - 1.0) - .5;
            float sway = Mth.sin(f.age * .11f + i * 1.3f) * .04f * (1 + f.wind * 2);
            double blown = f.wind * (.5 + Math.abs(Mth.sin(i * 2.1f)) * .5);
            double length = .82 + .16 * Math.sin(i * 2.7) + (f.life == 2 ? .16 : 0);
            pen.strand(pose, colour, .045, new Vec3(u * .17, .2, -.07), new Vec3(u * .26, -.02, -.13 - blown * .12),
                    new Vec3(u * .34 + sway, .2 - length * .7, -.15 - blown * .38),
                    new Vec3(u * .5 + sway * 2, .2 - length + blown * .28, -.14 - blown * .8));
        }
    }

    /** Jade leaves fanned about a gold circlet, blossoms at the temples and a jewel on the brow. */
    private void crown(Pen pen, PoseStack pose, Frame f) {
        pen.tube(pose, HAIR, 12, new float[][]{{.24f, 0, -.035f, .06f, .06f}, {.31f, 0, -.04f, .075f, .06f}, {.36f, 0, -.04f, 0, 0}});
        pen.band(pose, GOLD, .007, new Vec3(-.104, .2, .045), new Vec3(-.06, .225, .098), new Vec3(0, .208, .112),
                new Vec3(.06, .225, .098), new Vec3(.104, .2, .045));
        pen.gem(pose, JADE, new Vec3(0, .187, .112), .013, false);
        pen.gem(pose, 0x5fe0c0, new Vec3(0, .243, .1), .018, true);
        for (int i = -3; i <= 3; i++) {
            double a = i * .42, high = .15 - Math.abs(i) * .012;
            Vec3 root = new Vec3(Math.sin(a) * .075, .255, .045 - Math.abs(i) * .02);
            Vec3 tip = root.add(Math.sin(a) * high, Math.cos(a) * high, -.02);
            pen.leaf(pose, i % 2 == 0 ? JADE : JADE_DEEP, root, tip, new Vec3(0, 0, 1), .028);
            pen.band(pose, GOLD, .003, root, tip);
        }
        for (int s = -1; s <= 1; s += 2) {
            flower(pen, pose, new Vec3(s * .112, .23, .02), new Vec3(s, .2, .5), .036, MINT);
            pen.leaf(pose, JADE, new Vec3(s * .11, .23, -.01), new Vec3(s * .26, .3, -.1), new Vec3(0, 0, 1), .035);
            float swing = Mth.sin(f.age * .12f + s) * .012f;
            Vec3 drop = new Vec3(s * .12 + swing, .06, .02);
            pen.band(pose, GOLD, .002, new Vec3(s * .11, .2, .02), drop);
            pen.gem(pose, JADE, drop, .012, false);
        }
    }

    /** A deep hood open at the face, its edge falling over her eyes. */
    private void hood(Pen pen, PoseStack pose) {
        float[][] rows = {{-.14f, -.02f, .2f, .14f}, {.02f, -.02f, .15f, .145f}, {.14f, -.02f, .143f, .145f},
                {.23f, -.015f, .13f, .14f}, {.3f, -.01f, .09f, .11f}, {.335f, -.02f, .015f, .03f}};
        // how wide the front stands open at each row
        double[] open = {.95, .95, .95, .6, .02, .02};
        int sides = 14;
        for (int i = 0; i + 1 < rows.length; i++) {
            for (int j = 0; j < sides; j++) {
                double a0 = open[i] + (Math.PI * 2 - open[i] * 2) * j / sides;
                double b0 = open[i] + (Math.PI * 2 - open[i] * 2) * (j + 1) / sides;
                double a1 = open[i + 1] + (Math.PI * 2 - open[i + 1] * 2) * j / sides;
                double b1 = open[i + 1] + (Math.PI * 2 - open[i + 1] * 2) * (j + 1) / sides;
                float[] r = rows[i], s = rows[i + 1];
                pen.sheet(pose, SHROUD, hoodAt(r, a0), hoodAt(r, b0), hoodAt(s, b1), hoodAt(s, a1), 1);
            }
        }
        pen.band(pose, CHARCOAL, .012, new Vec3(-.12, .02, .06), new Vec3(-.12, .15, .08), new Vec3(-.075, .23, .11),
                new Vec3(0, .25, .128), new Vec3(.075, .23, .11), new Vec3(.12, .15, .08), new Vec3(.12, .02, .06));
    }

    private static Vec3 hoodAt(float[] row, double a) {
        return new Vec3(Math.sin(a) * row[2], row[0], row[1] + Math.cos(a) * row[3]);
    }

    // ---- arms and what they hold ----

    private void arm(Pen pen, PoseStack pose, Frame f, int side, float x, float y, float z) {
        pose.pushPose();
        pose.translate(side * .19, 1.46, 0);
        pose.mulPose(Axis.ZP.rotation(-z));
        pose.mulPose(Axis.YP.rotation(-y));
        pose.mulPose(Axis.XP.rotation(x));
        int skin = f.life == 3 ? PALE : SKIN;
        int sleeve = f.life == 1 ? CREAM : f.life == 2 ? CRIMSON : skin;
        pen.tube(pose, sleeve, 10, new float[][]{{.02f, 0, 0, .045f, .048f}, {-.13f, 0, 0, .037f, .039f},
                {-.28f, 0, 0, .03f, .032f}});
        pose.translate(0, -.28, 0);
        pose.mulPose(Axis.XP.rotation(side < 0 ? f.elbowR : f.elbowL));
        pen.tube(pose, skin, 10, new float[][]{{.01f, 0, 0, .031f, .032f}, {-.1f, 0, 0, .031f, .03f}, {-.25f, 0, 0, .019f, .017f}});
        float sway = Mth.sin(f.age * .1f + side) * .03f;
        if (f.life == 1) {
            // wide sleeves of sheer silk, falling from the elbow
            pen.sheer = true;
            for (int j = 0; j < 10; j++) {
                double a = Math.PI * 2 * j / 10, c = Math.PI * 2 * (j + 1) / 10;
                pen.sheet(pose, MINT, new Vec3(Math.sin(a) * .035, .01, Math.cos(a) * .035),
                        new Vec3(Math.sin(c) * .035, .01, Math.cos(c) * .035),
                        new Vec3(Math.sin(c) * .11 + sway, -.17, Math.cos(c) * .13 - .08),
                        new Vec3(Math.sin(a) * .11 + sway, -.17, Math.cos(a) * .13 - .08), .55f);
            }
            pen.cloth(pose, MINT, .5f, new Vec3(0, -.1, -.1), new Vec3(sway, -.18, -.28),
                    new Vec3(sway * 2, -.12, -.5 - f.wind * .3), .14, .02);
            pen.sheer = false;
            pen.tube(pose, GOLD, 10, new float[][]{{-.215f, 0, 0, .024f, .022f}, {-.235f, 0, 0, .023f, .021f}});
        } else if (f.life == 2) {
            pen.tube(pose, BLACK, 10, new float[][]{{-.07f, 0, 0, .036f, .036f}, {-.24f, 0, 0, .023f, .021f}});
            for (int i = 0; i < 3; i++) {
                float at = -.09f - i * .045f, r = .037f - i * .004f;
                pen.tube(pose, SCARLET, 10, new float[][]{{at, 0, 0, r, r}, {at - .012f, 0, 0, r - .001f, r - .001f}});
            }
            // with her arms raised the tails would flip up across her face
            if (!f.resting) {
                pen.cloth(pose, CRIMSON, 1, new Vec3(0, 0, -.03), new Vec3(sway, -.08, -.13),
                        new Vec3(sway * 2, -.04, -.3 - f.wind * .2), .08, .01);
            }
        } else {
            // a torn shroud sleeve to the elbow, red thread wound down the bare arm, a bracelet
            pen.cloth(pose, SHROUD, 1, new Vec3(0, .06, -.02), new Vec3(sway, -.04, -.14),
                    new Vec3(sway * 2, -.02, -.34 - f.wind * .2), .07, .012);
            for (int i = 0; i < 5; i++) {
                float at = -.02f - i * .035f;
                pen.band(pose, GLOWRED, .0035, new Vec3(-.032, at, .012), new Vec3(0, at - .016, .034),
                        new Vec3(.032, at - .03, .006));
            }
            pen.tube(pose, SILVER, 10, new float[][]{{-.21f, 0, 0, .025f, .023f}, {-.23f, 0, 0, .024f, .022f}});
        }
        pose.translate(0, -.25, 0);
        // the hand and its long nails
        pen.tube(pose, skin, 8, new float[][]{{0, 0, 0, .019f, .017f}, {-.04f, 0, 0, .03f, .016f}, {-.07f, 0, .004f, .024f, .012f}});
        for (int i = -1; i <= 1; i++) {
            Vec3 root = new Vec3(i * .017, -.066, .004), tip = new Vec3(i * .024, -.12, .022);
            pen.spike(pose, skin, root, tip, .007, false);
            if (f.life > 1) pen.spike(pose, LIPS, tip.add(0, .012, -.003), tip.add(i * .004, -.022, .01), .0045, false);
        }
        pen.spike(pose, skin, new Vec3(side * -.025, -.02, .006), new Vec3(side * -.04, -.07, .03), .009, false);
        if (side < 0 && f.life > 1 && !f.resting) {
            pose.translate(0, -.045, .01);
            // the blade leads forward from the fist, whatever the arm is doing
            pose.mulPose(Axis.XP.rotationDegrees(f.life == 2 ? 112 : 70));
            if (f.life == 2) redSword(pen, pose);
            else bloodBlade(pen, pose);
        }
        pose.popPose();
    }

    /** A long scarlet blade with a winged silver guard. */
    private void redSword(Pen pen, PoseStack pose) {
        pen.tube(pose, INK, 8, new float[][]{{-.2f, 0, 0, .019f, .019f}, {.07f, 0, 0, .019f, .019f}});
        pen.gem(pose, SILVER, new Vec3(0, -.22, 0), .032, false);
        pen.gem(pose, SILVER, new Vec3(0, .09, 0), .04, false);
        pen.gem(pose, GLOWRED, new Vec3(0, .09, .03), .018, true);
        for (int s = -1; s <= 1; s += 2) {
            pen.spike(pose, SILVER, new Vec3(s * .02, .08, 0), new Vec3(s * .15, .14, 0), .022, false);
            pen.spike(pose, SILVER, new Vec3(s * .06, .09, 0), new Vec3(s * .09, .02, 0), .014, false);
        }
        pen.blade(pose, SCARLET, new double[][]{{.034, .11}, {.03, .7}, {.034, 1.02}, {0, 1.2}}, .012, false);
        pen.band(pose, GLOWRED, .007, new Vec3(0, .12, .014), new Vec3(0, 1.1, .006));
        pen.band(pose, HOT, .004, new Vec3(0, .12, -.014), new Vec3(0, 1.1, -.006));
    }

    /** A broad blade of blood, thorned at the guard, on a twisted silver grip ending in a skull. */
    private void bloodBlade(Pen pen, PoseStack pose) {
        pen.tube(pose, SILVER, 8, new float[][]{{-.27f, 0, 0, .019f, .019f}, {.08f, 0, 0, .021f, .021f}});
        for (int i = 0; i < 12; i++) {
            double a = i * 1.4, y = -.25 + i * .027;
            pen.band(pose, CHARCOAL, .005, new Vec3(Math.cos(a) * .022, y, Math.sin(a) * .022),
                    new Vec3(Math.cos(a + 1.4) * .022, y + .027, Math.sin(a + 1.4) * .022));
        }
        // the skull at the pommel
        pen.tube(pose, SILVER, 10, new float[][]{{-.36f, 0, 0, 0, 0}, {-.34f, 0, 0, .035f, .032f}, {-.3f, 0, 0, .045f, .042f},
                {-.27f, 0, 0, .022f, .022f}});
        for (int s = -1; s <= 1; s += 2) pen.gem(pose, GLOWRED, new Vec3(s * .018, -.31, .04), .01, true);
        // the thorned guard
        pen.blade(pose, SILVER, new double[][]{{.03, .06}, {.072, .13}, {.04, .2}, {.068, .27}, {.04, .32}}, .024, false);
        for (int s = -1; s <= 1; s += 2) {
            pen.spike(pose, SILVER, new Vec3(s * .05, .13, 0), new Vec3(s * .21, .03, 0), .018, false);
            pen.spike(pose, SILVER, new Vec3(s * .05, .25, 0), new Vec3(s * .14, .46, 0), .016, false);
            pen.spike(pose, SILVER, new Vec3(s * .05, .16, 0), new Vec3(s * .13, .24, 0), .009, false);
            for (int i = 0; i < 3; i++) {
                pen.gem(pose, CRIMSON, new Vec3(s * .02, .12 + i * .06, .025), .015 - i * .002, true);
                pen.gem(pose, CRIMSON, new Vec3(s * .02, .12 + i * .06, -.025), .015 - i * .002, true);
            }
        }
        pen.blade(pose, CRIMSON, new double[][]{{.07, .29}, {.082, .8}, {.072, 1.15}, {0, 1.45}}, .016, true);
        for (int s = -1; s <= 1; s += 2) {
            pen.band(pose, GLOWRED, .006, new Vec3(s * .07, .29, 0), new Vec3(s * .082, .8, 0), new Vec3(s * .072, 1.15, 0),
                    new Vec3(0, 1.45, 0));
        }
        for (int face = -1; face <= 1; face += 2) {
            double z = face * .019;
            pen.band(pose, GLOWRED, .008, new Vec3(0, .32, z), new Vec3(.022, .5, z), new Vec3(-.016, .7, z),
                    new Vec3(.02, .92, z), new Vec3(0, 1.3, z * .4));
        }
    }

    /** Her pipa, held across her body: a pale pear of a soundboard, lotus on its rim, a jade-fretted neck. */
    private void pipa(Pen pen, PoseStack pose) {
        pose.pushPose();
        pose.translate(-.13, 1.04, .26);
        pose.mulPose(Axis.ZP.rotationDegrees(-56));
        // rim behind, soundboard before it
        pen.tube(pose, WOOD, 16, new float[][]{{-.2f, 0, 0, 0, 0}, {-.17f, 0, 0, .09f, .03f}, {-.06f, 0, 0, .145f, .045f},
                {.08f, 0, 0, .13f, .042f}, {.22f, 0, 0, .075f, .032f}, {.36f, 0, 0, .035f, .022f}});
        pen.tube(pose, CREAM, 16, new float[][]{{-.165f, 0, .03f, .05f, .008f}, {-.06f, 0, .042f, .128f, .012f},
                {.08f, 0, .04f, .113f, .011f}, {.22f, 0, .032f, .056f, .008f}, {.33f, 0, .022f, .022f, .006f}});
        pen.band(pose, BRONZE, .016, new Vec3(-.05, -.1, .056), new Vec3(.05, -.1, .056));
        pen.tube(pose, JADE_DEEP, 8, new float[][]{{.34f, 0, 0, .033f, .022f}, {.68f, 0, 0, .024f, .018f}});
        for (int i = 0; i < 9; i++) {
            double y = .14 + i * .058;
            pen.band(pose, i % 2 == 0 ? GOLD : BRONZE, .007, new Vec3(-.028, y, .05 - i * .003), new Vec3(.028, y, .05 - i * .003));
        }
        for (int i = -1; i <= 1; i++) {
            pen.band(pose, SILVER, .0022, new Vec3(i * .022, -.1, .062), new Vec3(i * .012, .72, .028));
        }
        // the carved head and its pegs
        pen.tube(pose, BRONZE, 8, new float[][]{{.68f, 0, 0, .026f, .02f}, {.76f, 0, -.02f, .042f, .024f}, {.82f, 0, -.05f, .014f, .012f}});
        for (int s = -1; s <= 1; s += 2) {
            for (int i = 0; i < 2; i++) {
                double y = .69 + i * .055;
                pen.spike(pose, JADE, new Vec3(s * .02, y, -.01), new Vec3(s * .095, y + .012, -.01), .013, false);
                pen.gem(pose, GOLD, new Vec3(s * .095, y + .012, -.01), .012, false);
            }
        }
        pen.leaf(pose, JADE, new Vec3(.02, .75, -.02), new Vec3(.09, .57, -.05), new Vec3(0, 0, 1), .025);
        flower(pen, pose, new Vec3(-.09, -.11, .06), new Vec3(0, 0, 1), .045, CREAM);
        flower(pen, pose, new Vec3(-.125, -.02, .055), new Vec3(0, 0, 1), .032, CREAM);
        flower(pen, pose, new Vec3(.1, -.09, .058), new Vec3(0, 0, 1), .028, CREAM);
        pose.popPose();
    }

    private void flower(Pen pen, PoseStack pose, Vec3 at, Vec3 facing, double size, int colour) {
        Vec3 n = facing.normalize();
        Vec3 u = n.cross(Math.abs(n.y) < .9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0)).normalize(), v = n.cross(u);
        for (int i = 0; i < 6; i++) {
            double a = Math.PI / 3 * i;
            Vec3 out = u.scale(Math.cos(a)).add(v.scale(Math.sin(a)));
            pen.leaf(pose, colour, at, at.add(out.scale(size)).add(n.scale(size * .45)), n, size * .4);
        }
        pen.gem(pose, GOLD, at.add(n.scale(size * .25)), size * .22, false);
    }

    // ---- cloth ----

    /** The skirt swings with her legs, ripples as she moves and pools on the floor when she kneels. */
    private void skirt(Pen pen, PoseStack pose, Frame f) {
        if (f.life == 1) {
            skirtLayer(pen, pose, f, CREAM, JADE, .02f, 0, Math.PI * 2, 1, 1);
            pen.sheer = true;
            skirtLayer(pen, pose, f, MINT, JADE_DEEP, .3f, .025, Math.PI * 2, 1.1f, .5f);
            pen.sheer = false;
        } else if (f.life == 2) {
            skirtLayer(pen, pose, f, CRIMSON, SCARLET, .02f, 0, Math.PI * 2, .9f, 1);
            // the black overskirt is slit at the front to show the red
            skirtLayer(pen, pose, f, BLACK, CRIMSON, .08f, .022, Math.PI * 2 - .9, 1.05f, 1);
        } else {
            skirtLayer(pen, pose, f, SHROUD, BLACK, .03f, 0, Math.PI * 2, 1.15f, 1);
            pen.sheer = true;
            skirtLayer(pen, pose, f, CHARCOAL, CRIMSON, .02f, .03, Math.PI * 2, 1.35f, .55f);
            pen.sheer = false;
        }
    }

    private void skirtLayer(Pen pen, PoseStack pose, Frame f, int colour, int hem, float low, double out, double sweep,
                            float flare, float alpha) {
        int sides = 22, rows = 6;
        double from = (Math.PI * 2 - sweep) / 2;
        Vec3[][] grid = new Vec3[rows + 1][sides + 1];
        for (int i = 0; i <= rows; i++) {
            double u = i / (double) rows;
            for (int j = 0; j <= sides; j++) {
                double a = from + sweep * j / sides;
                double ragged = f.life > 1 && i == rows ? Math.abs(Math.sin(a * 7 + 1)) * .14 : 0;
                double y = 1.04 - u * (1.04 - low) + ragged;
                double r = .12 + out * u + Math.pow(u, 1.25) * .27 * flare
                        + Math.sin(a * 5 + f.age * .12) * .025 * u * (1 + f.wind * 2);
                double x = Math.sin(a) * r, z = Math.cos(a) * r * .82 - u * u * f.wind * .2;
                // each half follows its own leg
                double share = Mth.clamp(.5 + x * 3, 0, 1);
                z -= Math.sin(Mth.lerp(share, f.legR, f.legL)) * (1.04 - y) * .98;
                y = Math.max(y, .015 - f.lift);
                grid[i][j] = new Vec3(x, y, z);
            }
        }
        for (int i = 0; i < rows; i++) {
            for (int j = 0; j < sides; j++) {
                pen.sheet(pose, i == rows - 1 ? hem : colour, grid[i][j], grid[i][j + 1], grid[i + 1][j + 1], grid[i + 1][j],
                        alpha);
            }
        }
    }

    /** What trails behind her: jade ribbons, red sash tails, or the great torn cloak. */
    private void ribbons(Pen pen, PoseStack pose, Frame f) {
        float t = f.age * .09f, wind = f.wind;
        if (f.life == 1) {
            for (int s = -1; s <= 1; s += 2) {
                float wave = Mth.sin(t + s * 1.7f) * .12f;
                pen.sheer = true;
                // a long scarf looped from shoulder to shoulder, its ends drifting
                pen.cloth(pose, s < 0 ? MINT : JADE, .65f, new Vec3(s * .15, 1.46, -.09), new Vec3(s * .48, 1.62 + wave, -.3),
                        new Vec3(s * .6 + wave, .75 + wave, -.55 - wind * .3), .07, .05);
                pen.cloth(pose, MINT, .5f, new Vec3(0, 1.5, -.12), new Vec3(s * .22, 1.56 - wave * .5, -.2),
                        new Vec3(s * .17, 1.45, -.08), .05, .05);
                pen.sheer = false;
                pen.cloth(pose, JADE, 1, new Vec3(s * .06, 1.05, .11), new Vec3(s * .12 + wave * .3, .72, .25 - wind * .1),
                        new Vec3(s * .13 + wave, .34, .26 - wind * .35), .032, .018);
            }
        } else if (f.life == 2) {
            for (int s = -1; s <= 1; s += 2) {
                float wave = Mth.sin(t * 1.3f + s) * .1f;
                pen.cloth(pose, SCARLET, 1, new Vec3(s * .08, 1.06, -.11), new Vec3(s * .25, .86 + wave, -.35),
                        new Vec3(s * .34 + wave, .55 + wind * .4, -.55 - wind * .45), .05, .008);
                pen.cloth(pose, CRIMSON, 1, new Vec3(s * .05, 1.05, -.1), new Vec3(s * .12, .7, -.28),
                        new Vec3(s * .2 - wave, .28 + wind * .3, -.42 - wind * .35), .07, .012);
            }
        } else {
            // the cloak: many torn strips, each with its own slow life
            for (int i = 0; i < 17; i++) {
                double u = i / 16.0 - .5;
                float wave = Mth.sin(t + i * .9f) * .09f;
                double end = .12 + Math.abs(Math.sin(i * 2.6)) * .32;
                Vec3 a = new Vec3(u * .36, 1.5 - Math.abs(u) * .06, -.08 - (.5 - Math.abs(u)) * .03);
                Vec3 b = new Vec3(u * .85 + wave * .5, .95, -.26 - wind * .25);
                Vec3 c = new Vec3(u * 1.35 + wave, Math.max(end + wind * .35, .02 - f.lift), -.34 - wind * .75);
                pen.sheer = i % 2 != 0;
                pen.cloth(pose, i % 2 == 0 ? SHROUD : BLACK, i % 2 == 0 ? 1 : .8f, a, b, c, .07, .065);
                pen.sheer = false;
            }
            // strands of blood circling her
            pen.sheer = true;
            for (int i = 0; i < 4; i++) {
                double a = f.age * .05 + i * Math.PI / 2, high = .35 + i * .33;
                Vec3 p = new Vec3(Math.cos(a) * .55, high, Math.sin(a) * .5);
                Vec3 q = new Vec3(Math.cos(a + .9) * .74, high + .22 + Math.sin(t + i) * .08, Math.sin(a + .9) * .68);
                Vec3 r = new Vec3(Math.cos(a + 1.8) * .5, high + .38, Math.sin(a + 1.8) * .46);
                pen.cloth(pose, GLOWRED, .45f, p, q, r, .005, .032);
            }
            pen.sheer = false;
        }
    }

    // ---- faces ----

    /**
     * Lays faces into one buffer. Each shape says whether it is solid or see-through by {@link #sheer}; the pen draws
     * only those that match the buffer it was given, so the figure is walked once for each.
     */
    private static final class Pen {
        private final VertexConsumer buffer;
        private final boolean pass;
        private final int light, overlay;
        boolean sheer;

        Pen(VertexConsumer buffer, boolean pass, int light, int overlay) {
            this.buffer = buffer;
            this.pass = pass;
            this.light = light;
            this.overlay = overlay;
        }

        private void put(PoseStack pose, Vec3 p, Vec3 n, int argb, int lit) {
            var last = pose.last();
            buffer.addVertex(last, (float) p.x, (float) p.y, (float) p.z).setColor(argb).setUv(.5f, .5f).setOverlay(overlay)
                    .setLight(lit).setNormal(last, (float) n.x, (float) n.y, (float) n.z);
        }

        private static Vec3 normal(Vec3 a, Vec3 b, Vec3 c, Vec3 d) {
            Vec3 n = c.subtract(a).cross(d.subtract(b));
            return n.lengthSqr() < 1.0E-12 ? new Vec3(0, 1, 0) : n.normalize();
        }

        /** One flat piece of cloth or metal. */
        void sheet(PoseStack pose, int rgb, Vec3 a, Vec3 b, Vec3 c, Vec3 d, float alpha) {
            if (sheer != pass) return;
            int colour = (int) (Mth.clamp(alpha, 0, 1) * 255) << 24 | rgb;
            // lit a little from above whichever side is seen
            Vec3 n = normal(a, b, c, d);
            n = new Vec3(n.x * .5, Math.abs(n.y) * .5 + .6, n.z * .5).normalize();
            put(pose, a, n, colour, light);
            put(pose, b, n, colour, light);
            put(pose, c, n, colour, light);
            put(pose, d, n, colour, light);
        }

        private void quad(PoseStack pose, int rgb, Vec3[] p, Vec3[] n, boolean glow) {
            if (sheer != pass) return;
            for (int i = 0; i < 4; i++) put(pose, p[i], glow ? new Vec3(0, 1, 0) : n[i], 0xff000000 | rgb, glow ? FULL : light);
        }

        /** A smooth skin over oval rings given as {y, x, z, radius x, radius z}. */
        void tube(PoseStack pose, int rgb, int sides, float[][] rings) {
            for (int i = 0; i + 1 < rings.length; i++) {
                float[] a = rings[i], c = rings[i + 1];
                for (int j = 0; j < sides; j++) {
                    double s = Math.PI * 2 * j / sides, e = Math.PI * 2 * (j + 1) / sides;
                    quad(pose, rgb, new Vec3[]{rim(a, s), rim(a, e), rim(c, e), rim(c, s)},
                            new Vec3[]{out(s, a), out(e, a), out(e, c), out(s, c)}, false);
                }
            }
        }

        private static Vec3 rim(float[] r, double a) {
            return new Vec3(r[1] + Math.sin(a) * r[3], r[0], r[2] + Math.cos(a) * r[4]);
        }

        private static Vec3 out(double a, float[] r) {
            return new Vec3(Math.sin(a) / Math.max(.01, r[3]), 0, Math.cos(a) / Math.max(.01, r[4])).normalize();
        }

        /** A thin line seen from any side. */
        void band(PoseStack pose, int rgb, double width, Vec3... points) {
            boolean glow = rgb == GLOWRED || rgb == HOT;
            for (int i = 0; i + 1 < points.length; i++) {
                Vec3 from = points[i], to = points[i + 1], way = to.subtract(from);
                if (way.lengthSqr() < 1.0E-8) continue;
                Vec3 side = way.cross(new Vec3(0, 0, 1));
                if (side.lengthSqr() < 1.0E-8) side = new Vec3(1, 0, 0);
                side = side.normalize().scale(width);
                Vec3 other = way.cross(side).normalize().scale(width);
                for (Vec3 across : new Vec3[]{side, other}) {
                    Vec3 n = way.cross(across).normalize();
                    n = new Vec3(n.x, Math.abs(n.y) + .5, n.z).normalize();
                    quad(pose, rgb, new Vec3[]{from.subtract(across), from.add(across), to.add(across), to.subtract(across)},
                            new Vec3[]{n, n, n, n}, glow);
                }
            }
        }

        /** A thick lock along a curve through four points, thinning to its end. */
        void strand(PoseStack pose, int rgb, double width, Vec3 a, Vec3 b, Vec3 c, Vec3 d) {
            Vec3 last = a;
            Vec3 lastSide = new Vec3(width, 0, 0), lastDeep = new Vec3(0, 0, width * .5);
            for (int i = 1; i <= 8; i++) {
                double u = i / 8.0, v = 1 - u;
                Vec3 at = a.scale(v * v * v).add(b.scale(3 * v * v * u)).add(c.scale(3 * v * u * u)).add(d.scale(u * u * u));
                double thin = width * (1 - u * u * .92);
                Vec3 side = new Vec3(thin, 0, 0), deep = new Vec3(0, 0, thin * .5);
                Vec3[][] faces = {{lastSide, lastDeep, deep, side}, {lastDeep, lastSide.scale(-1), side.scale(-1), deep},
                        {lastSide.scale(-1), lastDeep.scale(-1), deep.scale(-1), side.scale(-1)},
                        {lastDeep.scale(-1), lastSide, side, deep.scale(-1)}};
                for (Vec3[] face : faces) {
                    quad(pose, rgb, new Vec3[]{last.add(face[0]), last.add(face[1]), at.add(face[2]), at.add(face[3])},
                            new Vec3[]{up(face[0]), up(face[1]), up(face[2]), up(face[3])}, false);
                }
                last = at;
                lastSide = side;
                lastDeep = deep;
            }
        }

        private static Vec3 up(Vec3 offset) {
            return offset.lengthSqr() < 1.0E-12 ? new Vec3(0, 1, 0) : offset.normalize().add(0, .4, 0).normalize();
        }

        /** A length of cloth along a curve from a through b to c, its half-width running from start to end. */
        void cloth(PoseStack pose, int rgb, float alpha, Vec3 a, Vec3 b, Vec3 c, double start, double end) {
            Vec3 left = null, right = null;
            for (int i = 0; i <= 10; i++) {
                double u = i / 10.0, v = 1 - u;
                Vec3 at = a.scale(v * v).add(b.scale(2 * v * u)).add(c.scale(u * u));
                Vec3 way = b.subtract(a).scale(v).add(c.subtract(b).scale(u));
                Vec3 side = way.cross(new Vec3(0, 0, 1));
                if (side.lengthSqr() < 1.0E-8) side = new Vec3(1, 0, 0);
                side = side.normalize().scale(Mth.lerp(u, start, end) * (i == 10 ? .25 : 1));
                Vec3 nextLeft = at.subtract(side), nextRight = at.add(side);
                if (left != null) sheet(pose, rgb, left, right, nextRight, nextLeft, alpha);
                left = nextLeft;
                right = nextRight;
            }
        }

        /** A pointed leaf or petal from root to tip. */
        void leaf(PoseStack pose, int rgb, Vec3 root, Vec3 tip, Vec3 facing, double width) {
            Vec3 way = tip.subtract(root);
            Vec3 side = way.cross(facing);
            if (side.lengthSqr() < 1.0E-10) side = new Vec3(1, 0, 0);
            side = side.normalize().scale(width);
            Vec3 middle = root.add(way.scale(.45));
            sheet(pose, rgb, root, middle.add(side), tip, middle.subtract(side), 1);
        }

        void spike(PoseStack pose, int rgb, Vec3 base, Vec3 tip, double radius, boolean glow) {
            Vec3 way = tip.subtract(base).normalize();
            Vec3 u = way.cross(Math.abs(way.y) < .9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0)).normalize(), v = way.cross(u);
            for (int j = 0; j < 6; j++) {
                double a = Math.PI * 2 * j / 6, c = Math.PI * 2 * (j + 1) / 6;
                Vec3 p = u.scale(Math.cos(a)).add(v.scale(Math.sin(a))), q = u.scale(Math.cos(c)).add(v.scale(Math.sin(c)));
                quad(pose, rgb, new Vec3[]{base.add(p.scale(radius)), base.add(q.scale(radius)), tip, tip},
                        new Vec3[]{p, q, q, p}, glow);
            }
        }

        /** A jewel: two points and a square waist. */
        void gem(PoseStack pose, int rgb, Vec3 at, double r, boolean glow) {
            Vec3[] waist = {at.add(r, 0, 0), at.add(0, 0, r), at.add(-r, 0, 0), at.add(0, 0, -r)};
            for (int i = 0; i < 4; i++) {
                for (int up = -1; up <= 1; up += 2) {
                    Vec3 tip = at.add(0, up * r, 0);
                    Vec3 n = waist[i].add(waist[(i + 1) % 4]).add(tip).scale(1.0 / 3).subtract(at).normalize();
                    quad(pose, rgb, new Vec3[]{waist[i], waist[(i + 1) % 4], tip, tip}, new Vec3[]{n, n, n, n}, glow);
                }
            }
        }

        /** A two-faced blade from its half-widths and heights, ridged down the middle. */
        void blade(PoseStack pose, int rgb, double[][] outline, double ridge, boolean glow) {
            for (int i = 0; i + 1 < outline.length; i++) {
                double w0 = outline[i][0], y0 = outline[i][1], w1 = outline[i + 1][0], y1 = outline[i + 1][1];
                for (int face = -1; face <= 1; face += 2) {
                    for (int side = -1; side <= 1; side += 2) {
                        Vec3 n = new Vec3(side * .4, .2, face).normalize();
                        quad(pose, rgb, new Vec3[]{new Vec3(0, y0, face * ridge), new Vec3(side * w0, y0, 0),
                                        new Vec3(side * w1, y1, 0), new Vec3(0, y1, w1 == 0 ? 0 : face * ridge)},
                                new Vec3[]{n, n, n, n}, glow);
                    }
                }
            }
        }
    }
}
