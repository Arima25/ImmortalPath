package com.immortalpath;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidArmorModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import org.joml.Vector3f;

/** The mirror's look: its owner's skin, arms and armour, sunk into ink, with a dim red rim. */
class HeartDemonClient {
    private static final int SHADE = 0xFF4A3A5E, RIM = 0xFF3A0610;

    private static PlayerSkin skin(HeartDemonEntity mirror) {
        var owner = mirror.owner().orElse(mirror.getUUID());
        var connection = Minecraft.getInstance().getConnection();
        PlayerInfo info = connection == null ? null : connection.getPlayerInfo(owner);
        return info != null ? info.getSkin() : DefaultPlayerSkin.get(owner);
    }

    private static class Shade extends ChoreoClient.FighterModel<HeartDemonEntity> {
        Shade(EntityRendererProvider.Context context, boolean slim) {
            super(context.bakeLayer(slim ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER));
        }

        @Override
        public void renderToBuffer(PoseStack pose, VertexConsumer buffer, int light, int overlay, int color) {
            super.renderToBuffer(pose, buffer, light, overlay, FastColor.ARGB32.multiply(color, SHADE));
        }
    }

    /** The same body drawn again a shade larger and added to what is behind it, so it reads against a dark sky. */
    private static class Rim extends RenderLayer<HeartDemonEntity, HumanoidModel<HeartDemonEntity>> {
        Rim(RenderLayerParent<HeartDemonEntity, HumanoidModel<HeartDemonEntity>> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, HeartDemonEntity mirror, float swing,
                float amount, float partial, float age, float yaw, float pitch) {
            pose.pushPose();
            pose.scale(1.04f, 1.02f, 1.08f);
            // part by part, so that the body's own tint is not applied on top
            var body = getParentModel();
            VertexConsumer glow = buffers.getBuffer(RenderType.eyes(skin(mirror).texture()));
            for (var part : List.of(body.head, body.body, body.rightArm, body.leftArm, body.rightLeg, body.leftLeg)) {
                part.render(pose, glow, light, OverlayTexture.NO_OVERLAY, RIM);
            }
            pose.popPose();
        }
    }

    static class Renderer extends HumanoidMobRenderer<HeartDemonEntity, HumanoidModel<HeartDemonEntity>> {
        private final Shade wide, slim;

        Renderer(EntityRendererProvider.Context context) {
            super(context, new Shade(context, false), 0.5f);
            wide = (Shade) model;
            slim = new Shade(context, true);
            addLayer(new HumanoidArmorLayer<>(this,
                    new HumanoidArmorModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                    new HumanoidArmorModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)), context.getModelManager()));
            addLayer(new Rim(this));
        }

        @Override
        public void render(HeartDemonEntity mirror, float yaw, float partial, PoseStack pose, MultiBufferSource buffers,
                int light) {
            model = skin(mirror).model() == PlayerSkin.Model.SLIM ? slim : wide;
            super.render(mirror, yaw, partial, pose, buffers, light);
            // a few wisps at the shoulders, ink and old blood
            var random = mirror.getRandom();
            if (!Minecraft.getInstance().isPaused() && random.nextInt(8) == 0) {
                var color = random.nextBoolean() ? new Vector3f(0.05f, 0.02f, 0.08f) : new Vector3f(0.45f, 0.02f, 0.08f);
                mirror.level().addParticle(new DustParticleOptions(color, 0.8f), mirror.getRandomX(0.8),
                        mirror.getY() + 1.4 + random.nextDouble() * 0.5, mirror.getRandomZ(0.8), 0, 0.02, 0);
            }
        }

        @Override
        public ResourceLocation getTextureLocation(HeartDemonEntity mirror) {
            return skin(mirror).texture();
        }

        @Override
        protected void setupRotations(HeartDemonEntity mirror, PoseStack pose, float age, float yaw, float partial, float size) {
            super.setupRotations(mirror, pose, age, yaw, partial, size);
            ChoreoClient.body(mirror, pose, partial);
        }
    }
}
