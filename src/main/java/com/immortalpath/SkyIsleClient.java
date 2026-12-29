package com.immortalpath;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterDimensionSpecialEffectsEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;

/** The presence of the Ascension Gate: a shaft of light over the peak, a breathing seam, mist and a heartbeat. */
class SkyIsleClient {
    private static final Vec3 SUMMIT = new Vec3(0.5, SkyIsle.SURFACE + 118, SkyIsle.PEAK_Z + 0.5);
    /** Just proud of the sealed doors. */
    private static final double FACE = SkyIsle.GATE_Z - 1.9;
    private static final Vec3 DOORS = new Vec3(0.5, SkyIsle.TERRACE + 10, SkyIsle.GATE_Z);

    /** Clouds lie far below the isle as a sea, and the dusk stays violet: no orange sunset band. */
    private static class Effects extends DimensionSpecialEffects {
        Effects() {
            super(40, true, SkyType.NORMAL, false, false);
        }

        @Override
        public Vec3 getBrightnessDependentFogColor(Vec3 color, float brightness) {
            float light = brightness * 0.92f + 0.08f;
            return color.multiply(light, light, light);
        }

        @Override
        public boolean isFoggyAt(int x, int y) {
            return false;
        }

        @Override
        public float[] getSunriseColor(float timeOfDay, float partialTicks) {
            return null;
        }
    }

    static void register(IEventBus modBus) {
        modBus.addListener((RegisterDimensionSpecialEffectsEvent event) ->
                event.register(SkyIsle.LEVEL.location(), new Effects()));
        NeoForge.EVENT_BUS.addListener(SkyIsleClient::tick);
        NeoForge.EVENT_BUS.addListener(SkyIsleClient::render);
    }

    private static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        Player player = mc.player;
        if (level == null || player == null || mc.isPaused() || level.dimension() != SkyIsle.LEVEL) return;
        double distance = player.position().distanceTo(DOORS);
        if (distance > 90) return;
        RandomSource random = level.random;
        // souls drift up out of the seam, ash hangs over the stair
        for (int i = 0; i < 2; i++) {
            level.addParticle(ParticleTypes.SCULK_SOUL, 0.5 + (random.nextDouble() - 0.5) * 12,
                    SkyIsle.TERRACE + 1 + random.nextDouble() * 6, SkyIsle.GATE_Z - 1.4, 0, 0.02, 0.01);
        }
        for (int i = 0; i < 6; i++) {
            level.addParticle(ParticleTypes.WHITE_ASH, (random.nextDouble() - 0.5) * 30,
                    SkyIsle.TERRACE + random.nextDouble() * 24, SkyIsle.GATE_Z + random.nextDouble() * 30, 0, 0, 0);
        }
        long time = level.getGameTime();
        if (distance < 55 && time % 50 == 0) {
            level.playLocalSound(DOORS.x, DOORS.y, DOORS.z, SoundEvents.WARDEN_HEARTBEAT, SoundSource.AMBIENT, 3f, 0.6f, false);
        }
        if (time % 260 == 0) {
            level.playLocalSound(DOORS.x, DOORS.y, DOORS.z, SoundEvents.AMBIENT_SOUL_SAND_VALLEY_MOOD.value(),
                    SoundSource.AMBIENT, 4f, 0.7f, false);
        }
    }

    private static void render(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER || mc.level == null
                || mc.level.dimension() != SkyIsle.LEVEL) return;
        float time = mc.level.getGameTime() % 24000 + event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 camera = event.getCamera().getPosition();

        var stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        stack.identity();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        Matrix4f matrix = new Matrix4f(event.getModelViewMatrix());
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Draw draw = new Draw(buffer, matrix, camera);
        float breath = 0.5f + 0.5f * Mth.sin(time * 0.05f);

        // the shaft of light standing on the peak, turned to face the viewer
        Vec3 side = new Vec3(SUMMIT.z - camera.z, 0, camera.x - SUMMIT.x).normalize();
        Vec3 sky = SUMMIT.add(0, 110, 0);
        for (double[] layer : new double[][]{{2, 0.75}, {6, 0.3}, {16, 0.12}}) {
            draw.fade(SUMMIT, sky, side.scale(layer[0]), argb(0xFFF4D8, (float) layer[1]), argb(0xC8B0FF, 0));
        }
        // slow rays fanning down from it
        for (int i = 0; i < 6; i++) {
            double angle = i * Mth.TWO_PI / 6 + time * 0.002;
            Vec3 end = SUMMIT.add(Math.cos(angle) * 70, -45, Math.sin(angle) * 40 + 25);
            Vec3 wide = new Vec3(-Math.sin(angle), 0, Math.cos(angle)).scale(7);
            draw.quad(SUMMIT, SUMMIT, end.add(wide), end.subtract(wide), argb(0xFFF0D0, 0.16f + 0.06f * breath), argb(0xB090FF, 0));
        }

        // the seam between the doors, and the light leaking round their edge
        int seam = argb(0x9AF2FF, 0.55f + 0.4f * breath);
        for (int height = 1; height <= SkyIsle.ARCH_HEIGHT; height++) {
            double y = SkyIsle.TERRACE + height;
            draw.quad(new Vec3(0.2, y, FACE), new Vec3(0.8, y, FACE), new Vec3(0.8, y + 1, FACE), new Vec3(0.2, y + 1, FACE),
                    seam, seam);
            double here = SkyIsle.archHalf(height) + 0.5, above = Math.max(0, SkyIsle.archHalf(height + 1) + 0.5);
            for (int sign : new int[]{-1, 1}) {
                Vec3 low = new Vec3(0.5 + sign * here, y, FACE), high = new Vec3(0.5 + sign * above, y + 1, FACE);
                Vec3 inward = new Vec3(-sign * 0.9, 0, 0);
                draw.quad(low, high, high.add(inward), low.add(inward), argb(0x8A50E0, 0.7f), argb(0x8A50E0, 0));
            }
        }

        // cold mist rolling off the terrace
        for (int i = 0; i < 9; i++) {
            double x = 0.5 + Math.sin(time * 0.006 + i * 2.3) * 11;
            double z = SkyIsle.GATE_Z + 3 + i * 3.4;
            double y = Math.max(SkyIsle.SURFACE, SkyIsle.TERRACE - Math.max(0, i * 3.4 - 7) / 2) + 1.2 + i % 3 * 0.3;
            draw.disc(new Vec3(x, y, z), 5 + i % 4, argb(0xC9C4E8, 0.14f), argb(0xC9C4E8, 0));
        }

        var mesh = buffer.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        stack.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    private static int argb(int rgb, float alpha) {
        return ((int) (Mth.clamp(alpha, 0, 1) * 255) << 24) | rgb;
    }

    private record Draw(BufferBuilder buffer, Matrix4f matrix, Vec3 camera) {
        void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int first, int second) {
            vertex(a, first);
            vertex(b, first);
            vertex(c, second);
            vertex(d, second);
        }

        /** A band from one point to another, brightest along its middle. */
        void fade(Vec3 from, Vec3 to, Vec3 half, int near, int far) {
            int clear = near & 0xFFFFFF;
            for (int sign : new int[]{-1, 1}) {
                vertex(from, near);
                vertex(from.add(half.scale(sign)), clear);
                vertex(to.add(half.scale(sign)), far);
                vertex(to, far);
            }
        }

        void disc(Vec3 centre, double radius, int middle, int rim) {
            for (int i = 0; i < 12; i++) {
                double a = i * Math.PI / 6, b = (i + 1) * Math.PI / 6;
                Vec3 first = centre.add(Math.cos(a) * radius, 0, Math.sin(a) * radius);
                Vec3 second = centre.add(Math.cos(b) * radius, 0, Math.sin(b) * radius);
                quad(centre, centre, second, first, middle, rim);
            }
        }

        private void vertex(Vec3 at, int color) {
            buffer.addVertex(matrix, (float) (at.x - camera.x), (float) (at.y - camera.y), (float) (at.z - camera.z))
                    .setColor(color);
        }
    }
}
