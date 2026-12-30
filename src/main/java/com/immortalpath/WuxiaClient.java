package com.immortalpath;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.model.data.ModelData;

final class WuxiaClient {
    static void register(IEventBus bus) {
        bus.addListener((EntityRenderersEvent.RegisterRenderers event) -> {
            event.registerEntityRenderer(TeaSetBlock.SEAT.get(), NoopRenderer::new);
            event.registerBlockEntityRenderer(WuxiaDecor.LIGHT.get(), context -> new Lantern());
        });
    }

    static void petal(Level level, BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == level && mc.player != null && pos.distSqr(mc.player.blockPosition()) < 24 * 24
                && mc.options.particles().get() != net.minecraft.client.ParticleStatus.MINIMAL) {
            mc.particleEngine.add(new Petal(mc.level, pos));
        }
    }

    static final class Petal extends TextureSheetParticle {
        Petal(ClientLevel level, BlockPos pos) {
            super(level, pos.getX() + level.random.nextDouble(), pos.getY() - 0.05, pos.getZ() + level.random.nextDouble());
            setSprite(Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(
                    ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "item/pale_plum_petal")));
            lifetime = 65 + random.nextInt(30);
            quadSize = 0.075f + random.nextFloat() * 0.045f;
            roll = random.nextFloat() * 6;
            oRoll = roll;
        }

        @Override
        public void tick() {
            oRoll = roll;
            roll += 0.035f;
            xd = 0.008 + 0.013 * Math.sin(roll * 4);
            zd = 0.014 * Math.cos(roll * 3);
            yd = -0.035;
            super.tick();
            if (onGround) remove();
        }

        @Override
        public ParticleRenderType getRenderType() { return ParticleRenderType.TERRAIN_SHEET; }
    }

    private static final class Lantern implements BlockEntityRenderer<WuxiaDecor.FloatLight> {
        @Override
        public void render(WuxiaDecor.FloatLight lamp, float partial, PoseStack pose, MultiBufferSource buffers,
                           int light, int overlay) {
            if (lamp.getLevel() == null) return;
            var renderer = Minecraft.getInstance().getBlockRenderer();
            var state = lamp.getBlockState();
            var model = renderer.getBlockModel(state);
            double t = (lamp.getLevel().getGameTime() + partial) * 0.055 + lamp.getBlockPos().getX();
            pose.pushPose();
            pose.translate(0.07 * Math.sin(t), -0.08 + 0.025 * Math.cos(t), 0.05 * Math.cos(t * 0.7));
            renderer.getModelRenderer().renderModel(pose.last(), buffers.getBuffer(RenderType.cutout()), state,
                    model, 1, 1, 1, light, overlay, ModelData.EMPTY, null);
            // A broken patch of reflected light just above the water.
            pose.translate(0, -0.02 - 0.025 * Math.cos(t), 0);
            var glow = buffers.getBuffer(RenderType.lightning());
            var matrix = pose.last().pose();
            for (int i = 0; i < 5; i++) {
                float z = i * 0.17f + 0.12f;
                float width = (float) (0.22 + 0.13 * Math.sin(t + i));
                glow.addVertex(matrix, 0.5f - width, 0, z).setColor(255, 137, 92, 52);
                glow.addVertex(matrix, 0.5f - width, 0, z + 0.07f).setColor(255, 137, 92, 52);
                glow.addVertex(matrix, 0.5f + width, 0, z + 0.07f).setColor(255, 137, 92, 52);
                glow.addVertex(matrix, 0.5f + width, 0, z).setColor(255, 137, 92, 52);
            }
            pose.popPose();
        }
    }
}
