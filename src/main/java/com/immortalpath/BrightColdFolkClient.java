package com.immortalpath;

import static com.immortalpath.Sculpt.argb;
import static com.immortalpath.Sculpt.v;

import com.immortalpath.BrightColdFolk.Race;
import com.immortalpath.BrightColdFolk.Role;
import com.immortalpath.Sculpt.Grain;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Draws the people of the tribes: a skin for each race, and the horns, wings, boughs and fins that set them apart. */
class BrightColdFolkClient {
    static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(BrightColdFolk.FOLK.get(), Renderer::new);
        event.registerEntityRenderer(BrightColdFolk.INSPECTOR_TYPE.get(), Renderer::new);
        event.registerEntityRenderer(BrightColdFolk.CHAMPION_TYPE.get(), Renderer::new);
    }

    private static class Renderer extends HumanoidMobRenderer<BrightColdFolk, HumanoidModel<BrightColdFolk>> {
        Renderer(EntityRendererProvider.Context context) {
            super(context, new ChoreoClient.FighterModel<>(context.bakeLayer(ModelLayers.PLAYER)), 0.5f);
            addLayer(new Shape(this));
        }

        @Override
        public ResourceLocation getTextureLocation(BrightColdFolk folk) {
            String skin = folk.role() == Role.GUARDIAN ? "guardian" : folk.role() == Role.INSPECTOR ? "inspector" : folk.race().name();
            return ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "textures/entity/tribe_" + skin.toLowerCase(Locale.ROOT) + ".png");
        }

        @Override
        protected void scale(BrightColdFolk folk, PoseStack pose, float partial) {
            float size = folk.race().size * (folk.role() == Role.CHAMPION ? 1.35f : folk.role() == Role.GUARDIAN ? 1.15f : 1);
            pose.scale(size, size, size);
        }
    }

    /** Model space is in blocks: down is +y, the back is +z. */
    private static class Shape extends RenderLayer<BrightColdFolk, HumanoidModel<BrightColdFolk>> {
        private static final Map<Race, Sculpt> HEAD = new EnumMap<>(Race.class), BACK = new EnumMap<>(Race.class);
        private static final Sculpt LOOSE = new Sculpt();

        static {
            for (Race race : Race.values()) {
                HEAD.put(race, head(race));
                BACK.put(race, back(race));
            }
        }

        Shape(RenderLayerParent<BrightColdFolk, HumanoidModel<BrightColdFolk>> parent) {
            super(parent);
        }

        private static Sculpt head(Race race) {
            Sculpt s = new Sculpt();
            for (int e = -1; e <= 1; e += 2) {
                switch (race) {
                    case TALL_TREE -> {
                        s.tube(new Vec3[]{v(0.1 * e, -0.48, 0), v(0.24 * e, -0.72, 0.02), v(0.22 * e, -0.98, 0.06)}, new double[]{0.04, 0.03, 0.012}, 6, Grain.WOOD, 0x8A6A48, 0.2);
                        s.spike(v(0.23 * e, -0.75, 0.02), v(0.42 * e, -0.88, 0), 0.022, 5, Grain.WOOD, 0x8A6A48);
                        s.ball(v(0.44 * e, -0.9, 0), 0.11, 0.08, 0.11, 7, Grain.SILK, 0x7FB86A, 0.25);
                        s.ball(v(0.22 * e, -1.02, 0.07), 0.13, 0.09, 0.13, 7, Grain.SILK, 0x9CCB7C, 0.25);
                    }
                    case ASURA -> s.tube(new Vec3[]{v(0.16 * e, -0.46, -0.16), v(0.3 * e, -0.58, -0.14), v(0.3 * e, -0.76, -0.2)},
                            new double[]{0.055, 0.038, 0.006}, 6, Grain.FLESH, 0xB02828, 0.1);
                    case ROTTING_OWL -> {
                        s.spike(v(0.18 * e, -0.48, -0.04), v(0.34 * e, -0.74, 0.04), 0.07, 4, Grain.SILK, 0x5A4A56);
                        s.spike(v(0.2 * e, -0.44, 0.06), v(0.38 * e, -0.6, 0.16), 0.05, 4, Grain.SILK, 0x3E3440);
                    }
                    case DRAGON -> {
                        s.tube(new Vec3[]{v(0.15 * e, -0.46, -0.08), v(0.22 * e, -0.64, 0.1), v(0.24 * e, -0.68, 0.38)}, new double[]{0.05, 0.035, 0.005}, 6, Grain.BRONZE, 0xE8C070, 0.1);
                        s.spike(v(0.21 * e, -0.61, 0.07), v(0.34 * e, -0.74, 0.14), 0.022, 4, Grain.BRONZE, 0xE8C070);
                    }
                    case INSECT -> {
                        s.rod(v(0.08 * e, -0.5, -0.2), v(0.22 * e, -0.82, -0.3), 0.01, Grain.PLAIN, 0x2C3818);
                        s.ball(v(0.22 * e, -0.83, -0.3), 0.03, 0.03, 0.03, 6, Grain.PLAIN, 0xC8E040, 0);
                    }
                    default -> { }
                }
            }
            if (race == Race.FUNGAL_BONE) {
                s.ball(v(0, -0.55, 0), 0.42, 0.14, 0.42, 12, Grain.FLESH, 0xC8A888, 0.18);
                for (int i = 0; i < 7; i++) s.ball(v(Math.cos(i * 0.9) * 0.26, -0.66, Math.sin(i * 0.9) * 0.26), 0.05, 0.03, 0.05, 6, Grain.PLAIN, 0xF0E8D8, 0);
            }
            if (race == Race.HUMAN) s.spike(v(0, -0.5, 0), v(0, -0.68, 0.04), 0.05, 5, Grain.BRONZE, 0xE8D080);
            return s;
        }

        private static Sculpt back(Race race) {
            Sculpt s = new Sculpt();
            switch (race) {
                case ASURA -> {
                    // a war banner of gold and crimson
                    s.rod(v(0, 0.5, 0.18), v(0, -0.85, 0.22), 0.018, Grain.WOOD, 0x60402C);
                    s.quad(v(0, -0.85, 0.22), v(0.34, -0.85, 0.24), v(0.34, -0.2, 0.26), v(0, -0.28, 0.23), Grain.SILK, 0xC02030);
                    s.quad(v(0.03, -0.72, 0.215), v(0.28, -0.72, 0.235), v(0.28, -0.56, 0.24), v(0.03, -0.56, 0.22), Grain.SILK, 0xF0C040);
                }
                case DRAGON -> {
                    s.tube(new Vec3[]{v(0, 0.68, 0.12), v(0, 0.98, 0.34), v(0, 1.14, 0.66), v(0.08, 1.02, 0.94)}, new double[]{0.09, 0.07, 0.04, 0.012}, 8, Grain.BRONZE, 0xB88838, 0.15);
                    for (int i = 0; i < 5; i++) s.spike(v(0, 0.1 + i * 0.13, 0.13), v(0, 0.04 + i * 0.13, 0.3), 0.04, 4, Grain.BRONZE, 0xE8C070);
                }
                case BLOOD_SHARK -> {
                    s.quad(v(0, -0.02, 0.13), v(0, -0.1, 0.5), v(0, 0.28, 0.34), v(0, 0.52, 0.13), Grain.FLESH, 0x9C2430);
                    s.spike(v(0, 0.66, 0.1), v(0, 1.05, 0.55), 0.07, 5, Grain.FLESH, 0x6C1820);
                }
                case PEACOCK -> {
                    for (int i = -5; i <= 5; i++) {
                        double a = i * 0.27;
                        Vec3 root = v(0, 0.55, 0.15), tip = v(Math.sin(a) * 1.05, 0.55 - Math.cos(a) * 1.05, 0.34);
                        s.rod(root, tip, 0.012, Grain.SILK, 0x1C8870);
                        s.ball(tip, 0.09, 0.12, 0.015, 8, Grain.SILK, 0x28B890, 0);
                        s.bright = true;
                        s.ball(tip.add(0, 0, 0.018), 0.04, 0.055, 0.008, 8, Grain.PLAIN, 0x4060E0, 0);
                        s.bright = false;
                    }
                }
                case ROTTING_OWL -> {
                    for (int i = -3; i <= 3; i++) s.spike(v(i * 0.08, 0.05, 0.14), v(i * 0.14, 0.9 + 0.08 * Math.abs(i % 2), 0.3), 0.06, 4, Grain.SILK, 0x453848);
                }
                case FUNGAL_BONE -> {
                    for (int i = 0; i < 3; i++) {
                        for (int e = -1; e <= 1; e += 2) s.tube(new Vec3[]{v(0, 0.14 + i * 0.14, 0.14), v(0.24 * e, 0.12 + i * 0.14, 0.14), v(0.27 * e, 0.16 + i * 0.14, -0.08)},
                                new double[]{0.022, 0.02, 0.01}, 5, Grain.ROCK, 0xE8E0CC, 0.1);
                    }
                }
                case HEART -> {
                    // a tattered scarf, glowing faintly
                    s.bright = true;
                    for (int e = -1; e <= 1; e += 2) s.tube(new Vec3[]{v(0.1 * e, 0.02, 0.14), v(0.24 * e, 0.34, 0.34), v(0.2 * e, 0.7, 0.5), v(0.34 * e, 0.92, 0.72)},
                            new double[]{0.04, 0.032, 0.022, 0.004}, 4, Grain.PLAIN, e < 0 ? 0xB070E8 : 0xE86898, 0.3);
                    s.bright = false;
                }
                default -> { }
            }
            return s;
        }

        /** One wing of the winged races, drawn fresh so that it can beat. */
        private static void wing(Sculpt s, int side, double beat, int quill, int feather, boolean thin) {
            Vec3 root = v(0.08 * side, 0.12, 0.14);
            Vec3 elbow = root.add(0.5 * side, -0.38 - beat * 0.3, 0.2 + beat * 0.1), tip = elbow.add(0.62 * side, -0.16 - beat * 0.45, 0.14 + beat * 0.2);
            s.tube(new Vec3[]{root, elbow, tip}, new double[]{0.04, 0.03, 0.008}, 5, thin ? Grain.PLAIN : Grain.SILK, quill, 0.1);
            for (int i = 0; i < 9; i++) {
                double t = i / 8.0;
                Vec3 at = t < 0.5 ? root.lerp(elbow, t * 2) : elbow.lerp(tip, t * 2 - 1);
                Vec3 end = at.add(0.16 * side * t, 0.42 + 0.34 * Math.sin(t * Math.PI) - beat * 0.15 * t, 0.06);
                if (thin) s.glow(at, at.add(0.09 * side, 0, 0), end.add(0.04 * side, 0, 0), end, argb(feather, 0.4), argb(feather, 0.05));
                else s.spike(at, end, 0.055, 3, Grain.SILK, feather);
            }
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, BrightColdFolk folk, float swing, float amount, float partial, float age, float yaw, float pitch) {
            if (folk.isInvisible()) return;
            Race race = folk.race();
            HumanoidModel<BrightColdFolk> model = getParentModel();
            float time = age + folk.getId();

            pose.pushPose();
            model.head.translateAndRotate(pose);
            HEAD.get(race).draw(pose, buffers, light, 0);
            pose.popPose();

            pose.pushPose();
            model.body.translateAndRotate(pose);
            BACK.get(race).draw(pose, buffers, light, 0);
            Sculpt s = LOOSE.clear();
            double beat = Math.sin(time * 0.09) * (0.35 + 0.65 * Math.min(1, folk.getDeltaMovement().horizontalDistance() * 6));
            for (int side = -1; side <= 1; side += 2) {
                if (race == Race.PAIRED_WINGS) wing(s, side, beat, 0xD8E0EC, 0xF6F8FF, false);
                if (race == Race.PENG) wing(s, side, beat, 0x8A6020, 0xD8A838, false);
                if (race == Race.INSECT) wing(s, side, Math.sin(time * 1.9) * 0.25, 0x405020, 0xC8F070, true);
            }
            if (folk.role() == Role.GUARDIAN) {
                // a wheel behind the shoulders, half shadow and half light, slowly turning
                for (int i = 0; i < 24; i++) {
                    double a = i * Math.PI / 12 + time * 0.012, b = a + Math.PI / 12;
                    int colour = argb(i < 12 ? 0x201830 : 0xFFF4D8, 0.95);
                    s.line(v(Math.cos(a) * 0.7, -0.2 + Math.sin(a) * 0.7, 0.3), v(Math.cos(b) * 0.7, -0.2 + Math.sin(b) * 0.7, 0.3), 0.05, colour, colour);
                }
            }
            s.draw(pose, buffers, light, 0);
            pose.popPose();
        }
    }
}
