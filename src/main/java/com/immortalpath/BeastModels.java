package com.immortalpath;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

import java.util.function.Function;

/** Box models for the spirit beasts. Only loaded on the client. */
class BeastModels {
    private static final ModelLayerLocation WOLF = layer("gale_wolf");
    private static final ModelLayerLocation TORTOISE = layer("stone_tortoise");
    private static final ModelLayerLocation HAWK = layer("thunder_hawk");

    private static final ModelLayerLocation PYTHON = layer("jade_python");
    private static final ModelLayerLocation BIRD = layer("thunderbird");
    private static final ModelLayerLocation TYRANT = layer("stoneback_tyrant");

    private static ModelLayerLocation layer(String name) {
        return new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, name), "main");
    }

    static void register(IEventBus modBus) {
        modBus.addListener((EntityRenderersEvent.RegisterLayerDefinitions event) -> {
            event.registerLayerDefinition(WOLF, Wolf::layout);
            event.registerLayerDefinition(TORTOISE, Tortoise::layout);
            event.registerLayerDefinition(HAWK, Hawk::layout);
            event.registerLayerDefinition(PYTHON, Serpent::layout);
            event.registerLayerDefinition(BIRD, Roc::layout);
            event.registerLayerDefinition(TYRANT, Brute::layout);
        });
        modBus.addListener((EntityRenderersEvent.RegisterRenderers event) -> {
            event.registerEntityRenderer(IsleBeasts.PYTHON.get(),
                    ctx -> new CreatureRenderer<>(ctx, PYTHON, Serpent::new, "jade_python", 1.2f, 1.8f));
            event.registerEntityRenderer(IsleBeasts.THUNDERBIRD.get(),
                    ctx -> new CreatureRenderer<>(ctx, BIRD, Roc::new, "thunderbird", 1.2f, 2.2f));
            event.registerEntityRenderer(IsleBeasts.TYRANT.get(),
                    ctx -> new CreatureRenderer<>(ctx, TYRANT, Brute::new, "stoneback_tyrant", 1.2f, 1.8f));
            event.registerEntityRenderer(Beasts.GALE_WOLF.get(),
                    ctx -> new CreatureRenderer<>(ctx, WOLF, Wolf::new, "gale_wolf", 0.5f, 1.15f));
            event.registerEntityRenderer(Beasts.STONE_TORTOISE.get(),
                    ctx -> new CreatureRenderer<>(ctx, TORTOISE, Tortoise::new, "stone_tortoise", 0.8f, 1.3f));
            event.registerEntityRenderer(Beasts.THUNDER_HAWK.get(),
                    ctx -> new CreatureRenderer<>(ctx, HAWK, Hawk::new, "thunder_hawk", 0.4f, 1.3f));
        });
    }

    private static class CreatureRenderer<T extends Mob, M extends HierarchicalModel<T>> extends MobRenderer<T, M> {
        private final ResourceLocation texture;
        private final float scale;

        CreatureRenderer(EntityRendererProvider.Context context, ModelLayerLocation layer, Function<ModelPart, M> model,
                         String name, float shadow, float scale) {
            super(context, model.apply(context.bakeLayer(layer)), shadow);
            this.scale = scale;
            texture = ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "textures/entity/" + name + ".png");
        }

        @Override
        protected void scale(T entity, PoseStack pose, float partialTick) {
            pose.scale(scale, scale, scale);
        }

        @Override
        public ResourceLocation getTextureLocation(T entity) {
            return texture;
        }
    }

    private static CubeListBuilder box(int u, int v, float x, float y, float z, float w, float h, float d) {
        return CubeListBuilder.create().texOffs(u, v).addBox(x, y, z, w, h, d);
    }

    private static class Wolf extends HierarchicalModel<Beasts.GaleWolf> {
        private final ModelPart root, head, tail;
        private final ModelPart[] legs = new ModelPart[4];

        Wolf(ModelPart root) {
            this.root = root;
            head = root.getChild("head");
            tail = root.getChild("tail");
            for (int i = 0; i < 4; i++) legs[i] = root.getChild("leg" + i);
        }

        static LayerDefinition layout() {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition root = mesh.getRoot();
            root.addOrReplaceChild("body", box(0, 0, -3, -3, -7, 6, 6, 14), PartPose.offset(0, 13, 0));
            PartDefinition head = root.addOrReplaceChild("head", box(0, 20, -3, -3, -5, 6, 6, 5),
                    PartPose.offset(0, 11, -7));
            head.addOrReplaceChild("snout", box(22, 20, -1.5f, 0, -8, 3, 3, 3), PartPose.ZERO);
            head.addOrReplaceChild("ear_left", box(34, 20, -3, -5, -3, 2, 2, 1), PartPose.ZERO);
            head.addOrReplaceChild("ear_right", box(34, 20, 1, -5, -3, 2, 2, 1), PartPose.ZERO);
            for (int i = 0; i < 4; i++) {
                root.addOrReplaceChild("leg" + i, box(0, 32, -1, 0, -1, 2, 8, 2),
                        PartPose.offset(i % 2 == 0 ? -2 : 2, 16, i < 2 ? -5 : 5));
            }
            root.addOrReplaceChild("tail", box(8, 32, -1.5f, -1.5f, 0, 3, 3, 8),
                    PartPose.offsetAndRotation(0, 11, 7, 0.4f, 0, 0));
            return LayerDefinition.create(mesh, 64, 64);
        }

        @Override
        public ModelPart root() {
            return root;
        }

        @Override
        public void setupAnim(Beasts.GaleWolf wolf, float swing, float amount, float age, float yaw, float pitch) {
            head.yRot = yaw * Mth.DEG_TO_RAD;
            head.xRot = pitch * Mth.DEG_TO_RAD;
            for (int i = 0; i < 4; i++) {
                legs[i].xRot = Mth.cos(swing * 0.66f + (i == 0 || i == 3 ? 0 : Mth.PI)) * 1.2f * amount;
            }
            tail.yRot = Mth.cos(age * 0.2f) * 0.25f;
        }
    }

    private static class Tortoise extends HierarchicalModel<Beasts.StoneTortoise> {
        private final ModelPart root, head;
        private final ModelPart[] legs = new ModelPart[4];

        Tortoise(ModelPart root) {
            this.root = root;
            head = root.getChild("head");
            for (int i = 0; i < 4; i++) legs[i] = root.getChild("leg" + i);
        }

        static LayerDefinition layout() {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition root = mesh.getRoot();
            root.addOrReplaceChild("shell", box(0, 0, -7, -6, -8, 14, 7, 16), PartPose.offset(0, 18, 0));
            root.addOrReplaceChild("dome", box(0, 23, -5, -9, -6, 10, 3, 12), PartPose.offset(0, 18, 0));
            root.addOrReplaceChild("head", box(0, 40, -2.5f, -2.5f, -6, 5, 5, 6), PartPose.offset(0, 19, -8));
            for (int i = 0; i < 4; i++) {
                root.addOrReplaceChild("leg" + i, box(24, 40, -2, 0, -2, 4, 5, 4),
                        PartPose.offset(i % 2 == 0 ? -5 : 5, 19, i < 2 ? -6 : 6));
            }
            return LayerDefinition.create(mesh, 64, 64);
        }

        @Override
        public ModelPart root() {
            return root;
        }

        @Override
        public void setupAnim(Beasts.StoneTortoise tortoise, float swing, float amount, float age, float yaw, float pitch) {
            boolean hidden = tortoise.hidden();
            // drawn in: head and legs vanish and the shell settles onto the ground
            root.y = hidden ? 5 : 0;
            head.visible = !hidden;
            head.yRot = yaw * Mth.DEG_TO_RAD;
            head.xRot = pitch * Mth.DEG_TO_RAD;
            for (int i = 0; i < 4; i++) {
                legs[i].visible = !hidden;
                legs[i].xRot = Mth.cos(swing * 0.66f + (i == 0 || i == 3 ? 0 : Mth.PI)) * 0.8f * amount;
            }
        }
    }

    private static class Hawk extends HierarchicalModel<Beasts.ThunderHawk> {
        private final ModelPart root, head, leftWing, rightWing;

        Hawk(ModelPart root) {
            this.root = root;
            head = root.getChild("head");
            leftWing = root.getChild("left_wing");
            rightWing = root.getChild("right_wing");
        }

        static LayerDefinition layout() {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition root = mesh.getRoot();
            root.addOrReplaceChild("body", box(0, 0, -2.5f, -2.5f, -5, 5, 5, 10), PartPose.offset(0, 18, 0));
            PartDefinition head = root.addOrReplaceChild("head", box(30, 0, -2, -4, -4, 4, 4, 4),
                    PartPose.offset(0, 17, -5));
            head.addOrReplaceChild("beak", box(46, 0, -1, -2, -6, 2, 2, 2), PartPose.ZERO);
            root.addOrReplaceChild("right_wing", box(0, 16, 0, 0, -3, 12, 1, 7), PartPose.offset(2.5f, 16.5f, -1));
            root.addOrReplaceChild("left_wing", box(0, 16, -12, 0, -3, 12, 1, 7), PartPose.offset(-2.5f, 16.5f, -1));
            root.addOrReplaceChild("tail", box(0, 26, -3, 0, 0, 6, 1, 6), PartPose.offset(0, 17, 5));
            return LayerDefinition.create(mesh, 64, 64);
        }

        @Override
        public ModelPart root() {
            return root;
        }

        @Override
        public void setupAnim(Beasts.ThunderHawk hawk, float swing, float amount, float age, float yaw, float pitch) {
            head.xRot = pitch * Mth.DEG_TO_RAD;
            boolean diving = hawk.diving();
            float flap = diving ? -0.2f : Mth.cos(age * 0.5f) * 0.6f;
            rightWing.zRot = flap;
            leftWing.zRot = -flap;
            // wings sweep back in a dive
            rightWing.yRot = diving ? -0.9f : 0;
            leftWing.yRot = diving ? 0.9f : 0;
        }
    }

    /** A head and a long tapering body that winds behind it; it rears before it lunges. */
    private static class Serpent extends HierarchicalModel<IsleBeasts.Python> {
        private static final int SEGMENTS = 12;
        private final ModelPart root, head;
        private final ModelPart[] body = new ModelPart[SEGMENTS];

        Serpent(ModelPart root) {
            this.root = root;
            head = root.getChild("head");
            for (int i = 0; i < SEGMENTS; i++) body[i] = root.getChild("body" + i);
        }

        static LayerDefinition layout() {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition root = mesh.getRoot();
            PartDefinition head = root.addOrReplaceChild("head", box(0, 0, -5, -4, -10, 10, 6, 10), PartPose.offset(0, 19, -6));
            head.addOrReplaceChild("eyes", box(40, 0, -5.5f, -3, -8, 11, 2, 2), PartPose.ZERO);
            head.addOrReplaceChild("tongue", box(40, 8, -1, 0.5f, -15, 2, 0.5f, 5), PartPose.ZERO);
            for (int i = 0; i < SEGMENTS; i++) {
                float wide = 8 - i * 0.45f;
                root.addOrReplaceChild("body" + i, box(0, 20, -wide / 2, -wide / 2, -1, wide, wide, 9),
                        PartPose.offset(0, 24 - wide / 2, -6 + i * 7));
            }
            return LayerDefinition.create(mesh, 64, 64);
        }

        @Override
        public ModelPart root() {
            return root;
        }

        @Override
        public void setupAnim(IsleBeasts.Python python, float swing, float amount, float age, float yaw, float pitch) {
            boolean rearing = python.stance() == IsleBeasts.GreatBeast.WINDING;
            head.y = rearing ? 6 : 19;
            head.xRot = rearing ? -0.35f : pitch * Mth.DEG_TO_RAD;
            head.yRot = yaw * Mth.DEG_TO_RAD;
            float phase = age * 0.08f + swing * 0.5f;
            for (int i = 0; i < SEGMENTS; i++) {
                float sway = i == 0 ? 0 : Math.min(1, i / 3f) * 6;
                body[i].x = Mth.sin(phase - i * 0.7f) * sway;
                body[i].yRot = -Mth.cos(phase - i * 0.7f) * sway / 12;
                // the forward body lifts with the head
                float lift = rearing && i < 3 ? (3 - i) * 3.5f : 0;
                body[i].y = 24 - (8 - i * 0.45f) / 2 - lift;
            }
        }
    }

    private static class Roc extends HierarchicalModel<IsleBeasts.Thunderbird> {
        private final ModelPart root, head, left, right;

        Roc(ModelPart root) {
            this.root = root;
            head = root.getChild("head");
            left = root.getChild("left");
            right = root.getChild("right");
        }

        static LayerDefinition layout() {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition root = mesh.getRoot();
            root.addOrReplaceChild("body", box(0, 0, -4, -4, -6, 8, 8, 13), PartPose.offset(0, 14, 0));
            PartDefinition head = root.addOrReplaceChild("head", box(0, 22, -3, -5, -5, 6, 6, 6), PartPose.offset(0, 12, -6));
            head.addOrReplaceChild("beak", box(24, 22, -1.5f, -2, -9, 3, 3, 4), PartPose.ZERO);
            head.addOrReplaceChild("crest", box(38, 22, -0.5f, -9, -2, 1, 4, 6), PartPose.ZERO);
            root.addOrReplaceChild("left", box(0, 36, 0, -0.5f, -5, 20, 1, 10), PartPose.offset(4, 12, 0));
            root.addOrReplaceChild("right", box(0, 48, -20, -0.5f, -5, 20, 1, 10), PartPose.offset(-4, 12, 0));
            root.addOrReplaceChild("tail", box(24, 30, -5, -0.5f, 0, 10, 1, 5), PartPose.offset(0, 13, 7));
            for (int side : new int[]{-1, 1}) {
                root.addOrReplaceChild("leg" + side, box(52, 0, -1, 0, -1, 2, 6, 2), PartPose.offset(side * 2, 18, 1));
            }
            return LayerDefinition.create(mesh, 64, 64);
        }

        @Override
        public ModelPart root() {
            return root;
        }

        @Override
        public void setupAnim(IsleBeasts.Thunderbird bird, float swing, float amount, float age, float yaw, float pitch) {
            head.xRot = pitch * Mth.DEG_TO_RAD;
            head.yRot = yaw * Mth.DEG_TO_RAD;
            // wings folded when spent, raised high while it calls the sky
            float beat = switch (bird.stance()) {
                case IsleBeasts.GreatBeast.SPENT -> 1.1f;
                case IsleBeasts.GreatBeast.WINDING -> -0.9f + Mth.sin(age * 1.4f) * 0.12f;
                default -> Mth.sin(age * 0.3f) * 0.6f;
            };
            left.zRot = beat;
            right.zRot = -beat;
        }
    }

    /** Hunched, plated across the shoulders, with arms it lifts overhead before the slam. */
    private static class Brute extends HierarchicalModel<IsleBeasts.Tyrant> {
        private final ModelPart root, head;
        private final ModelPart[] arms = new ModelPart[2], legs = new ModelPart[2];

        Brute(ModelPart root) {
            this.root = root;
            head = root.getChild("head");
            for (int i = 0; i < 2; i++) {
                arms[i] = root.getChild("arm" + i);
                legs[i] = root.getChild("leg" + i);
            }
        }

        static LayerDefinition layout() {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition root = mesh.getRoot();
            root.addOrReplaceChild("body", box(0, 0, -8, -8, -5, 16, 13, 11), PartPose.offset(0, 8, 0));
            // the armour is all in front; the back is bare hide
            root.addOrReplaceChild("plate", box(0, 26, -9, -9, -7, 18, 11, 2), PartPose.offset(0, 8, 0));
            PartDefinition head = root.addOrReplaceChild("head", box(0, 40, -4, -6, -7, 8, 8, 7), PartPose.offset(0, 2, -5));
            head.addOrReplaceChild("horns", box(30, 40, -6, -9, -5, 12, 3, 2), PartPose.ZERO);
            for (int i = 0; i < 2; i++) {
                int side = i == 0 ? -1 : 1;
                root.addOrReplaceChild("arm" + i, box(40, 46, -3, -1, -3, 6, 16, 6), PartPose.offset(side * 11, 2, 0));
                root.addOrReplaceChild("leg" + i, box(0, 48, -3, 0, -3, 6, 11, 6), PartPose.offset(side * 4, 13, 1));
            }
            return LayerDefinition.create(mesh, 64, 128);
        }

        @Override
        public ModelPart root() {
            return root;
        }

        @Override
        public void setupAnim(IsleBeasts.Tyrant tyrant, float swing, float amount, float age, float yaw, float pitch) {
            head.yRot = yaw * Mth.DEG_TO_RAD;
            head.xRot = pitch * Mth.DEG_TO_RAD;
            for (int i = 0; i < 2; i++) {
                float stride = Mth.cos(swing * 0.66f + i * Mth.PI) * amount;
                legs[i].xRot = stride;
                arms[i].xRot = switch (tyrant.stance()) {
                    case IsleBeasts.GreatBeast.WINDING -> -2.9f;
                    case IsleBeasts.GreatBeast.SPENT -> -0.9f;
                    default -> -stride * 0.8f;
                };
            }
        }
    }
}
