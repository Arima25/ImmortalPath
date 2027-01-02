package com.immortalpath;

import static com.immortalpath.BrightColdDimension.CLOUD_HIGH;
import static com.immortalpath.BrightColdDimension.CLOUD_LOW;
import static com.immortalpath.BrightColdDimension.RIM;
import static com.immortalpath.BrightColdDimension.smooth;
import static com.immortalpath.Sculpt.argb;
import static com.immortalpath.Sculpt.chance;
import static com.immortalpath.Sculpt.v;

import com.immortalpath.BrightColdDimension.Spire;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.shaders.FogShape;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterDimensionSpecialEffectsEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;

/**
 * The sky of the Bright Cold Realm, the array that turns over it, the cloud sea, the air near the traveller, and with
 * {@link BrightColdVista} the whole realm out to its storm.
 *
 * <p>What lies past the loaded chunks is drawn with the sky, under a projection that sees much further, and its depth
 * is then thrown away; the world is drawn over it. What lies nearer is drawn after the world.
 */
class BrightColdClient {
    static final int CYAN = 0x8CF0FF, SILVER = 0xEAF6FF, VIOLET = 0xA070FF;
    /** The array hangs here, and is this wide from its middle to its points. */
    private static final double ARRAY_Y = 520, ARRAY = 520;
    private static final int SLICES = 6;
    private static final ResourceLocation[] CLOUD = new ResourceLocation[SLICES];
    private static final ResourceLocation[] WHEEL = {texture("mandala_0"), texture("mandala_1"), texture("mandala_2")};
    private static final ResourceLocation SWIRL = texture("swirl");
    private static final Sculpt FAR = new Sculpt(), NEAR = new Sculpt();
    private static final Vec3 SWORD = v(BrightColdLandmarks.SWORD.getX() + 0.5, 0, BrightColdLandmarks.SWORD.getZ() + 0.5);

    static {
        for (int i = 0; i < SLICES; i++) CLOUD[i] = texture("cloud_" + i);
    }

    private static int clock;
    private static float flash;
    /** How far the eye is into the Earth Tribe's vein, from nothing to all. */
    private static double beast;
    /** The vein the traveller stood on at the last look, and the moment of the last crossing. */
    private static DragonVeinZone.Type vein;
    private static int crossed = -1000;
    /** Places along the border between two veins near the traveller, each with the two colours that meet there. */
    private static final List<Seam> SEAMS = new ArrayList<>();

    private record Seam(double x, double z, int one, int other) {}

    /** The air at one moment: how much of it is day, storm, or the deep under the clouds. */
    record Air(double day, double chaos, double deep, double inside, int zenith, int middle, int horizon) {}

    private static Air air = new Air(1, 0, 0, 0, 0, 0, 0);

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "textures/environment/bright_cold/" + name + ".png");
    }

    static void register(IEventBus modBus) {
        modBus.addListener((RegisterDimensionSpecialEffectsEvent event) ->
                event.register(BrightColdDimension.LEVEL.location(), new Sky()));
        NeoForge.EVENT_BUS.addListener(BrightColdClient::tick);
        NeoForge.EVENT_BUS.addListener(BrightColdClient::render);
        NeoForge.EVENT_BUS.addListener(BrightColdClient::fog);
        NeoForge.EVENT_BUS.addListener(BrightColdClient::warp);
        NeoForge.EVENT_BUS.addListener((ViewportEvent.ComputeFogColor event) -> {
            if (!here() || event.getCamera().getFluidInCamera() != FogType.NONE) return;
            int c = air.horizon;
            event.setRed((c >> 16 & 255) / 255f);
            event.setGreen((c >> 8 & 255) / 255f);
            event.setBlue((c & 255) / 255f);
        });
    }

    private static boolean here() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level != null && mc.level.dimension() == BrightColdDimension.LEVEL;
    }

    private static boolean calm() {
        return Minecraft.getInstance().options.hideLightningFlash().get();
    }

    static int mix(int a, int b, double t) {
        t = Mth.clamp(t, 0, 1);
        int r = (int) Mth.lerp(t, a >> 16 & 255, b >> 16 & 255), g = (int) Mth.lerp(t, a >> 8 & 255, b >> 8 & 255), l = (int) Mth.lerp(t, a & 255, b & 255);
        return r << 16 | g << 8 | l;
    }

    // ---- the air ----

    private static void breathe(ClientLevel level, Vec3 eye, float partial) {
        double day = smooth(-0.22, 0.3, Math.cos(level.getTimeOfDay(partial) * Math.PI * 2));
        double chaos = smooth(RIM - 170, RIM + 40, BrightColdDimension.reach(eye.x, eye.z));
        double rift = chaos > 0 ? 0 : BrightColdDimension.share(eye.x, eye.z)[0];
        double deep = (1 - smooth(CLOUD_LOW - 14, CLOUD_LOW + 8, eye.y)) * (1 - chaos) * (1 - rift * 0.55);
        double inside = smooth(CLOUD_LOW - 4, CLOUD_LOW + 6, eye.y) * (1 - smooth(CLOUD_HIGH - 10, CLOUD_HIGH + 2, eye.y)) * (1 - chaos) * (1 - rift * 0.6);
        int zenith = mix(0x060A1C, 0x4E8CCB, day), middle = mix(0x121A3C, 0x9CC8EC, day), horizon = mix(0x2C3C66, 0xDDEDF8, day);
        zenith = mix(zenith, 0x080514, chaos);
        middle = mix(middle, mix(0x140C2A, 0x221742, day), chaos);
        horizon = mix(horizon, mix(0x271A48, 0x443468, day), chaos);
        // each tribe's vein colours the heavens over it: gold above the Heaven Tribe, amber and turquoise above the Earth
        beast = chaos < 1 ? smooth(0.25, 0.75, BrightColdDimension.share(eye.x, eye.z)[1]) * (1 - chaos) : 0;
        double noble = (1 - chaos) * (1 - beast) * day;
        horizon = mix(mix(horizon, 0xF6EACB, noble * 0.3), mix(0x3A2A2C, 0xF0C080, day), beast * 0.72);
        middle = mix(middle, mix(0x24202C, 0xA8B4B0, day), beast * 0.55);
        zenith = mix(zenith, mix(0x081018, 0x3C8C9C, day), beast * 0.6);
        int mist = mix(0x1A2C38, 0x9DBDC4, day);
        zenith = mix(zenith, mist, deep * 0.9);
        middle = mix(middle, mist, deep);
        horizon = mix(horizon, mist, deep);
        // within the cloud there is no sky to see
        int cloud = mix(0x3A4870, 0xDCE8F2, day);
        horizon = mix(horizon, cloud, inside * 0.85);
        middle = mix(middle, cloud, inside * 0.8);
        zenith = mix(zenith, cloud, inside * 0.6);
        double rain = level.getRainLevel(partial) * 0.35;
        air = new Air(day, chaos, deep, inside, NirvanaBossClient.tint(mix(zenith, 0x39465E, rain), 0),
                NirvanaBossClient.tint(mix(middle, 0x5C6C86, rain), 1), NirvanaBossClient.tint(mix(horizon, 0x8494AC, rain), 2));
    }

    private static void fog(ViewportEvent.RenderFog event) {
        if (!here() || event.getType() != FogType.NONE || event.getMode() != FogRenderer.FogMode.FOG_TERRAIN) return;
        if (event.getCamera().getEntity() instanceof net.minecraft.world.entity.LivingEntity living
                && (living.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS) || living.hasEffect(net.minecraft.world.effect.MobEffects.DARKNESS))) return;
        event.setNearPlaneDistance((float) hazeFrom());
        event.setFarPlaneDistance((float) hazeTo());
        event.setFogShape(FogShape.CYLINDER);
        event.setCanceled(true);
    }

    /** The haze is one for the near world and the far, so that nothing shows where they meet. */
    private static double hazeFrom() {
        return Mth.lerp(air.inside, Mth.lerp(air.deep, Mth.lerp(air.chaos, 120, 60), 6), 1);
    }

    private static double hazeTo() {
        return Mth.lerp(air.inside, Mth.lerp(air.deep, Mth.lerp(air.chaos, 2300, 820), 150), 80);
    }

    private static double haze(double far) {
        return smooth(hazeFrom(), hazeTo(), far);
    }

    private static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (!here()) {
            BrightColdVista.clear();
            SEAMS.clear();
            vein = null;
            return;
        }
        if (mc.isPaused() || mc.player == null) return;
        clock++;
        DragonVeinZone.Type under = DragonVeinZone.at(mc.player.getX(), mc.player.getZ());
        if (vein != null && vein != under) crossed = clock;
        vein = under;
        if (clock % 20 == 1) seek(mc.player.getX(), mc.player.getZ());
        // sheet lightning, a long way off
        flash *= 0.8f;
        boolean storm = air.chaos > 0.3 || mc.level.getRainLevel(1) > 0.4;
        if (!calm() && mc.level.random.nextInt(storm ? 70 : 420) == 0) flash = 1;
        if (mc.gameRenderer.getMainCamera().isInitialized() && clock % 10 == 0) BrightColdVista.keep(mc.level, mc.gameRenderer.getMainCamera().getPosition());
    }

    // ---- the sky ----

    private static class Sky extends DimensionSpecialEffects {
        Sky() {
            super(Float.NaN, true, SkyType.NORMAL, false, false);
        }

        @Override
        public Vec3 getBrightnessDependentFogColor(Vec3 color, float brightness) {
            return color.scale(0.2 + brightness * 0.8);
        }

        @Override
        public boolean isFoggyAt(int x, int y) {
            return false;
        }

        /** The game warms all light that is not the sun's; here it is cold, but near a lamp a little less so. */
        @Override
        public void adjustLightmapColors(ClientLevel level, float partial, float skyDarken, float flicker, float skyLight, int block, int sky, org.joml.Vector3f colours) {
            float light = colours.x * 0.3f + colours.y * 0.55f + colours.z * 0.15f, day = (float) air.day;
            var cold = new org.joml.Vector3f(light * Mth.lerp(day, 0.74f, 0.93f), light * Mth.lerp(day, 0.92f, 0.99f), light * Mth.lerp(day, 1.35f, 1.06f));
            colours.lerp(cold, 1 - 0.5f * block / 15);
            NirvanaBossClient.light(colours);
        }

        @Override
        public float[] getSunriseColor(float time, float partial) {
            return null;
        }

        @Override
        public boolean renderClouds(ClientLevel level, int ticks, float partial, PoseStack pose, double x, double y, double z,
                                    Matrix4f view, Matrix4f projection) {
            return true;
        }

        @Override
        public boolean renderSky(ClientLevel level, int ticks, float partial, Matrix4f view, Camera camera, Matrix4f projection,
                                 boolean foggy, Runnable fog) {
            sky(level, view, camera, projection, partial);
            fog.run();
            return true;
        }
    }

    /** The same view, reaching to six thousand blocks. */
    private static Matrix4f longer(Matrix4f projection) {
        double far = Minecraft.getInstance().gameRenderer.getDepthFar(), near = 0.05, n = 3, f = 6000;
        double a = -(far + near) / (far - near), b = -2 * far * near / (far - near);
        double a2 = -(f + n) / (f - n), b2 = -2 * f * n / (f - n);
        Matrix4f turn = new Matrix4f();
        turn.m22((float) (b2 / b));
        turn.m32((float) (b2 / b * a - a2));
        return turn.mul(projection);
    }

    private static void sky(ClientLevel level, Matrix4f view, Camera camera, Matrix4f projection, float partial) {
        Vec3 eye = camera.getPosition();
        float time = clock + partial;
        breathe(level, eye, partial);
        var stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        stack.identity();
        stack.mul(view);
        RenderSystem.applyModelViewMatrix();
        RenderSystem.backupProjectionMatrix();
        Matrix4f longer = longer(projection);
        RenderSystem.setProjectionMatrix(longer, VertexSorting.DISTANCE_TO_ORIGIN);
        RenderSystem.setShaderFogStart(Float.MAX_VALUE);
        RenderSystem.setShaderFogEnd(Float.MAX_VALUE);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.depthMask(false);
        RenderSystem.disableDepthTest();
        RenderSystem.setShaderColor(1, 1, 1, 1);

        // a great wind pushes the heavens over, but not the land
        Matrix4f lean = NirvanaBossClient.lean(partial);
        stack.pushMatrix();
        if (lean != null) stack.mul(lean);
        RenderSystem.applyModelViewMatrix();
        dome();
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        Sculpt s = FAR.clear();
        s.eye = Vec3.ZERO;
        s.right = new Vec3(camera.getLeftVector()).scale(-1);
        s.up = new Vec3(camera.getUpVector());
        double clear = 1 - Math.max(air.deep, air.inside * 0.9);
        lights(s, level.getTimeOfDay(partial), time, clear);
        paint(s, buffers);
        if (clear > 0.02) array(eye, time, clear);
        s.clear();
        arcs(s, eye, time, clear);
        NirvanaBossClient.heavens(s, eye, time, clear);
        paint(s, buffers);
        stack.popMatrix();
        RenderSystem.applyModelViewMatrix();

        if (clear > 0.02) {
            RenderSystem.enableDepthTest();
            curtain(eye, time, clear);
            BrightColdVista.draw(view, longer, eye, air, hazeFrom(), hazeTo());
            s.clear();
            if (!near(SWORD, eye)) sword(s, SWORD.subtract(eye), time, haze(Math.hypot(SWORD.x - eye.x, SWORD.z - eye.z)));
            paint(s, buffers);
            // drawing a buffer leaves the depth test off, and the cloud would lie over the mountains
            RenderSystem.enableDepthTest();
            if (!near(SWORD, eye)) vortex(eye, time);
            clouds(eye, time, false);
        }
        RenderSystem.depthMask(true);
        RenderSystem.clear(256, Minecraft.ON_OSX);
        RenderSystem.enableDepthTest();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.restoreProjectionMatrix();
        stack.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    private static void paint(Sculpt s, net.minecraft.client.renderer.MultiBufferSource.BufferSource buffers) {
        s.draw(new PoseStack(), buffers, LightTexture.FULL_BRIGHT, 0);
        Sculpt.flush(buffers);
        RenderSystem.enableBlend();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
    }

    private static double loaded() {
        return Minecraft.getInstance().options.getEffectiveRenderDistance() * 16;
    }

    private static boolean near(Vec3 place, Vec3 eye) {
        return Math.hypot(place.x - eye.x, place.z - eye.z) < loaded() - 24;
    }

    private static void dome() {
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        double[] rise = {-1.571, -0.35, -0.02, 0.05, 0.16, 0.36, 0.75, 1.571};
        int below = mix(air.horizon, air.middle, 0.35);
        int[] tone = {below, below, air.horizon, air.horizon, mix(air.horizon, air.middle, 0.55), air.middle, mix(air.middle, air.zenith, 0.7), air.zenith};
        for (int r = 0; r + 1 < rise.length; r++) {
            for (int c = 0; c < 32; c++) {
                for (int k = 0; k < 4; k++) {
                    int row = r + (k > 1 ? 1 : 0);
                    double a = (c + (k == 1 || k == 2 ? 1 : 0)) * Math.PI / 16, e = rise[row];
                    int colour = tone[row];
                    // a far flash lights one side of it
                    if (flash > 0.05) colour = mix(colour, 0xC8D4FF, flash * 0.3 * Math.max(0, Math.cos(a - clock / 60 * 2.4)) * (1 - Math.abs(e) / 1.6));
                    b.addVertex((float) (Math.cos(a) * Math.cos(e) * 900), (float) (Math.sin(e) * 900), (float) (Math.sin(a) * Math.cos(e) * 900)).setColor(0xFF000000 | colour);
                }
            }
        }
        BufferUploader.drawWithShader(b.buildOrThrow());
    }

    /** Stars, a small cold sun, a small cold moon. */
    private static void lights(Sculpt s, float turn, float time, double clear) {
        double night = Math.max(Math.max(1 - air.day, air.chaos * 0.8), NirvanaBossClient.stars()) * clear;
        if (night > 0.02) {
            for (int i = 0; i < 420; i++) {
                double e = Math.asin(chance(i, 1) * 0.98), a = chance(i, 2) * Math.PI * 2 + turn * 0.6;
                double size = 1.1 + 2.6 * Math.pow(chance(i, 3), 5), blink = 0.65 + 0.35 * Math.sin(time * (0.03 + 0.05 * chance(i, 4)) + i);
                Vec3 at = v(Math.cos(a) * Math.cos(e), Math.sin(e), Math.sin(a) * Math.cos(e)).scale(850);
                Vec3 side = v(-Math.sin(a), 0, Math.cos(a)), up = side.cross(at.normalize());
                int colour = argb(i % 7 == 0 ? 0xC8B8FF : i % 3 == 0 ? 0xBFE6FF : 0xFFFFFF, night * blink * smooth(0.02, 0.25, e));
                s.glow(at.add(up.scale(size)), at.add(side.scale(size)), at.subtract(up.scale(size)), at.subtract(side.scale(size)), colour, colour);
            }
        }
        double a = turn * Math.PI * 2;
        for (int k = 0; k < 2; k++) {
            Vec3 at = v(-Math.sin(a), Math.cos(a), 0.22).normalize().scale(k == 0 ? 860 : -860);
            double show = clear * (1 - air.chaos * 0.85) * smooth(-60, 60, at.y);
            if (show < 0.02) continue;
            s.orb(at, k == 0 ? 230 : 110, argb(k == 0 ? 0xE8F4FF : 0x9CB8E8, 0.3 * show));
            s.orb(at, k == 0 ? 52 : 30, argb(0xFFFFFF, show));
            s.orb(at, k == 0 ? 34 : 24, argb(k == 0 ? 0xFFFFFF : 0xDCE8FF, show));
        }
        // the sky is thin near the storm, and split along the horizon
        double torn = Math.max(air.chaos, (1 - air.day) * 0.35) * clear;
        for (int i = 0; i < 9 && torn > 0.05; i++) {
            double b = i * 0.7 + 0.3, e = 0.08 + 0.12 * chance(i, 31);
            Vec3 from = v(Math.cos(b), e, Math.sin(b)).scale(800), to = v(Math.cos(b + 0.3), e + 0.26 * (chance(i, 32) - 0.35), Math.sin(b + 0.3)).scale(800);
            s.bolt(from, to, 9, 60, 2.2, argb(i % 2 == 0 ? VIOLET : 0xC8B0FF, torn * (0.4 + 0.2 * Math.sin(time * 0.02 + i))), 60 + i * 9);
        }
    }

    private static void image(ResourceLocation texture) {
        RenderSystem.setShaderTexture(0, texture);
        RenderSystem.texParameter(3553, 10241, 9729); // smooth from near and far
        RenderSystem.texParameter(3553, 10240, 9729);
        RenderSystem.texParameter(3553, 10242, 10497);
        RenderSystem.texParameter(3553, 10243, 10497);
    }

    private static void disc(ResourceLocation texture, Vec3 at, double radius, double turn, int colour) {
        image(texture);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (int k = 0; k < 4; k++) {
            double a = turn + Math.PI / 4 + k * Math.PI / 2;
            b.addVertex((float) (at.x + Math.cos(a) * radius * 1.4142), (float) at.y, (float) (at.z + Math.sin(a) * radius * 1.4142))
                    .setUv(k == 0 || k == 3 ? 1 : 0, k < 2 ? 1 : 0).setColor(colour);
        }
        BufferUploader.drawWithShader(b.buildOrThrow());
    }

    /** The sky array: three wheels, turning against each other. */
    private static void array(Vec3 eye, float time, double clear) {
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        Vec3 heart = v(-eye.x, ARRAY_Y - eye.y, -eye.z);
        double far = Math.hypot(eye.x, eye.z), show = clear * (1 - 0.45 * smooth(1500, 3200, far)) * (0.94 + 0.06 * Math.sin(time * 0.03));
        for (int pass = 0; pass < 2; pass++) {
            // by day it is drawn in white; by night it shines
            double part = pass == 0 ? air.day * 0.9 : 1 - air.day * 0.55;
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, pass == 0 ? GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA : GlStateManager.DestFactor.ONE);
            int tint = NirvanaBossClient.arrayTint(pass == 0 ? 0xF6FCFF : 0xA8E0FF);
            disc(WHEEL[0], heart, ARRAY, time * 0.0007, argb(tint, 0.85 * show * part));
            disc(WHEEL[1], heart.add(0, 16, 0), ARRAY * 0.66, -time * 0.0011, argb(tint, 0.8 * show * part));
            disc(WHEEL[2], heart.add(0, 30, 0), ARRAY * 0.3, time * 0.002, argb(NirvanaBossClient.arrayTint(0xFFFFFF), 0.9 * show * part));
        }
    }

    /** Light let down from the array, and what leaps from its rim. */
    private static void arcs(Sculpt s, Vec3 eye, float time, double clear) {
        if (clear < 0.02) return;
        Vec3 heart = v(-eye.x, ARRAY_Y - eye.y, -eye.z);
        double far = Math.hypot(eye.x, eye.z), strength = clear * (0.5 + 0.5 * (1 - air.day));
        s.orb(heart, 90, argb(0xD8F4FF, 0.5 * strength));
        // from close by, the pillar would fill the eye
        double pillar = strength * smooth(70, 420, far);
        if (pillar > 0.02) {
            Vec3 foot = heart.subtract(0, ARRAY_Y - 215, 0);
            s.line(heart, foot, 34, argb(0xC0ECFF, 0.3 * pillar), argb(0xC0ECFF, 0.1 * pillar));
            s.line(heart, foot, 7, argb(0xFFFFFF, 0.6 * pillar), argb(0xE0F8FF, 0.3 * pillar));
        }
        for (int i = 0; i < 12; i++) {
            double a = i * Math.PI / 6 + time * 0.0007, r = ARRAY * (i % 2 == 0 ? 0.8 : 0.52);
            Vec3 at = heart.add(Math.cos(a) * r, 0, Math.sin(a) * r);
            s.line(at, at.subtract(0, 250 + 90 * chance(i, 6), 0), 13, argb(0xB8E8FF, 0.2 * strength), argb(0xB8E8FF, 0));
        }
        double storm = Math.max(smooth(RIM - 700, RIM, far), Minecraft.getInstance().level.getRainLevel(1));
        if (calm() || storm < 0.05) return;
        for (int i = 0; i < 6; i++) {
            int beat = (int) (time / 46 + chance(i, 41) * 9);
            double age = (time / 46 + chance(i, 41) * 9) % 1;
            if (chance(beat, i + 42) > 0.55 || age > 0.3) continue;
            double a = chance(beat, i + 43) * Math.PI * 2, out = ARRAY * (1.3 + 0.6 * chance(beat, i + 44));
            s.bolt(heart.add(Math.cos(a) * ARRAY * 0.82, 0, Math.sin(a) * ARRAY * 0.82), heart.add(Math.cos(a + 0.2) * out, -110 - 160 * chance(beat, i), Math.sin(a + 0.2) * out),
                    9, 90, 3.2, argb(0xD0FAFF, storm * (1 - age / 0.3)), beat * 11 + i);
        }
    }

    /** The storm that rings the realm, seen as a wall from inside it. */
    private static void curtain(Vec3 eye, float time, double clear) {
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        image(CLOUD[1]);
        int dark = mix(0x1A1236, 0x4C4478, air.day);
        for (int layer = 0; layer < 3; layer++) {
            double r = 2650 - layer * 190, high = 520 - layer * 110, drift = time * (0.00002 + layer * 0.000012) * (layer % 2 == 0 ? 1 : -1);
            BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (int c = 0; c < 48; c++) {
                for (int row = 0; row < 3; row++) {
                    for (int k = 0; k < 4; k++) {
                        int up = row + (k > 1 ? 1 : 0);
                        double a = (c + (k == 1 || k == 2 ? 1 : 0)) * Math.PI / 24;
                        double y = new double[]{-260, 40, high * 0.55, high}[up], show = new double[]{0.9, 0.95, 0.6, 0}[up] * clear;
                        // it thins where one stands in it
                        double x = Math.cos(a) * r - eye.x, z = Math.sin(a) * r - eye.z, away = Math.hypot(x, z);
                        int colour = mix(dark, air.horizon, haze(away) * (up == 0 ? 0.7 : 0.45));
                        b.addVertex((float) x, (float) (y - eye.y), (float) z).setUv((float) (a / Math.PI * 3 + drift * 40), (float) (y / 900 + layer * 0.3))
                                .setColor(argb(colour, show * smooth(150, 700, away)));
                    }
                }
            }
            BufferUploader.drawWithShader(b.buildOrThrow());
        }
        // lightning walks about in it
        Sculpt s = FAR.clear();
        for (int i = 0; i < 14; i++) {
            double pace = time / (60 + 30 * chance(i, 51)) + chance(i, 52) * 9, age = pace % 1;
            int beat = calm() ? 0 : (int) pace;
            double glow = calm() ? 0.25 : age < 0.22 ? 1 - age / 0.22 : 0;
            if (glow <= 0) continue;
            double a = chance(beat, i + 53) * Math.PI * 2, r = 2130;
            Vec3 at = v(Math.cos(a) * r - eye.x, 330 - eye.y, Math.sin(a) * r - eye.z);
            double show = glow * clear * (1 - 0.6 * haze(at.length()));
            s.bolt(at, at.add((chance(beat, i + 54) - 0.5) * 260, -300, (chance(beat, i + 55) - 0.5) * 260), 9, 80, 5.5, argb(i % 3 == 0 ? 0xD8FBFF : 0xCDB4FF, show), beat * 7 + i);
            s.orb(at, 190, argb(0x9A78FF, 0.4 * show));
        }
        paint(s, Minecraft.getInstance().renderBuffers().bufferSource());
    }

    // ---- the cloud sea ----

    private static final double[] NEAR_RINGS = {0, 14, 30, 50, 76, 108, 144, 184, 228, 280, 340, 420, 520},
            FAR_RINGS = {0, 90, 150, 200, 260, 340, 460, 640, 900, 1300, 1900, 2700, 3600};

    /**
     * Level slices, the higher the thinner, so that it has a top with hills in it and mountains stand up through it.
     * The near half is drawn over the world and the far half behind it; one fades out as the other comes in.
     */
    private static void clouds(Vec3 eye, float time, boolean near) {
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        int count = near ? 14 : 7;
        double middle = (CLOUD_LOW + CLOUD_HIGH) / 2.0;
        // whichever side the viewer is on, the furthest slice comes first
        boolean above = eye.y > middle;
        for (int i = 0; i < count; i++) {
            int k = above ? i : count - 1 - i;
            double t = k / (count - 1.0), y = Mth.lerp(t, CLOUD_LOW, CLOUD_HIGH) - eye.y;
            slice(eye, time, near, t, y, near ? 0.34 : 0.55);
        }
    }

    private static void slice(Vec3 eye, float time, boolean near, double t, double y, double thick) {
        image(CLOUD[Math.min(SLICES - 1, (int) (t * SLICES))]);
        double[] rings = near ? NEAR_RINGS : FAR_RINGS;
        double edge = loaded(), drift = time * 0.00003;
        int colour = mix(mix(0x26324E, 0x7E94C0, t), mix(0xA4BCD4, 0xFDFEFF, t), air.day);
        if (flash > 0.05) colour = mix(colour, 0xDCE4FF, flash * 0.4);
        // no hard edge where the eye passes through one
        thick *= smooth(0.2, 3.5, Math.abs(y));
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (int r = 0; r + 1 < rings.length; r++) {
            if (near ? rings[r] > edge : rings[r + 1] < edge * 0.55) continue;
            for (int c = 0; c < 36; c++) {
                for (int q = 0; q < 4; q++) {
                    double away = rings[r + (q > 1 ? 1 : 0)], a = (c + (q == 1 || q == 2 ? 1 : 0)) * Math.PI / 18;
                    double x = Math.cos(a) * away, z = Math.sin(a) * away, wx = x + eye.x, wz = z + eye.z, out = Math.hypot(wx, wz);
                    double share = 1 - smooth(edge * 0.6, edge * 0.97, away);
                    double show = thick * (near ? share : 1 - share);
                    // past the rim it is no longer cloud but storm, and there is less of it
                    double storm = smooth(RIM - 160, RIM + 120, out);
                    show *= 1 - 0.45 * storm;
                    // the canyon of the sword is swept almost clear
                    show *= 1 - 0.8 * Math.exp(-(Mth.square(wx - SWORD.x) + Mth.square(wz - SWORD.z)) / 12000);
                    int tone = mix(mix(colour, mix(0x1C1438, 0x54467E, air.day), storm), air.horizon, haze(away));
                    show *= 1 - smooth(2600, 3600, away);
                    b.addVertex((float) x, (float) y, (float) z).setUv((float) (wx / 760 + drift), (float) (wz / 760 + drift * 0.4)).setColor(argb(tone, show));
                }
            }
        }
        var mesh = b.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
    }

    // ---- the sword ----

    /** The light in the blade: its edges, its fuller, and a halo; for the far view it is the whole sword. */
    private static void sword(Sculpt s, Vec3 at, float time, double haze) {
        double show = (1 - haze * 0.75) * (0.85 + 0.15 * Math.sin(time * 0.05));
        int tip = BrightColdLandmarks.TIP, guard = BrightColdLandmarks.GUARD, end = BrightColdLandmarks.HILT_END;
        for (int side = -1; side <= 1; side += 2) {
            Vec3 last = null;
            for (int y = tip; y <= guard; y += 8) {
                double wide = BrightColdLandmarks.blade(Math.max(tip + 0.5, y)) + 0.9;
                Vec3 edge = at.add(side * wide, y, 0), core = at.add(0, y, 0);
                if (last != null) {
                    double wave = 0.5 + 0.5 * Math.sin(time * 0.06 - y * 0.05);
                    s.line(last, edge, 0.9, argb(0xE8FFFF, 0.8 * show), argb(0xE8FFFF, 0.8 * show));
                    s.line(last, edge, 5.5, argb(CYAN, 0.3 * show), argb(CYAN, 0.3 * show));
                    // sheets just off the faces
                    for (int face = -1; face <= 1; face += 2) {
                        Vec3 off = v(0, 0, face * 3.1);
                        s.glow(core.subtract(0, 8, 0).add(off), core.add(off), edge.add(0, 0, face * 0.7), last.add(0, 0, face * 0.7), argb(0xC8FAFF, (0.2 + 0.25 * wave) * show), argb(0x48C8F0, 0.3 * show));
                    }
                }
                last = edge;
            }
            // the guard, as an outline
            Vec3 root = at.add(0, guard + 3, 0);
            s.line(root, at.add(side * 25, guard + 14, 0), 2.6, argb(0xE0FCFF, 0.7 * show), argb(CYAN, 0.35 * show));
        }
        s.line(at.add(0, tip - 3, 0), at.add(0, guard, 0), 2.4, argb(0xFFFFFF, 0.8 * show), argb(0xC8F8FF, 0.7 * show));
        s.line(at.add(0, tip, 0), at.add(0, guard + 20, 0), 26, argb(0x58D0FF, 0.2 * show), argb(0x58D0FF, 0.14 * show));
        s.line(at.add(0, guard, 0), at.add(0, end, 0), 2, argb(0xD8F8FF, 0.6 * show), argb(0xD8F8FF, 0.4 * show));
        s.orb(at.add(0, end - 4, 0), 12, argb(CYAN, 0.6 * show));
        s.orb(at.add(0, guard + 3, 0), 16, argb(0xD0FFFF, 0.55 * show));
        // where it points
        s.line(at.add(0, tip, 0), at.add(0, 28, 0), 5, argb(0xA8F4FF, 0.55 * show), argb(CYAN, 0.12 * show));
        s.orb(at.add(0, 31, 0), 46, argb(0x40C8F0, 0.28 * show));
        // silver lightning goes round it and touches nothing
        for (int i = 0; i < 7; i++) {
            double pace = time / 30 + chance(i, 91) * 7, age = pace % 1;
            int beat = calm() ? 0 : (int) pace;
            double glow = calm() ? 0.35 : age < 0.45 ? 1 - age / 0.45 : 0;
            if (glow <= 0) continue;
            double a = chance(beat, i + 92) * Math.PI * 2, r = 20 + 22 * chance(beat, i + 93), y = 95 + 150 * chance(beat, i + 94);
            Vec3 from = at.add(Math.cos(a) * r, y, Math.sin(a) * r), to = at.add(Math.cos(a + 1.1) * r * 1.2, y + 30 * (chance(beat, i) - 0.5), Math.sin(a + 1.1) * r * 1.2);
            s.bolt(from, to, 8, 9, 0.7, argb(0xE8FCFF, glow * show), beat * 5 + i);
            if (i < 2) s.bolt(at.add(0, end, 0), at.add(Math.cos(a) * 90, end + 90, Math.sin(a) * 90), 9, 22, 1.2, argb(0xD0F6FF, glow * show), beat * 3 + i);
        }
    }

    /** Torn cloud wheeling slowly round the blade. */
    private static void vortex(Vec3 eye, float time) {
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        Vec3 at = SWORD.subtract(eye);
        double fade = 1 - haze(Math.hypot(at.x, at.z));
        int count = 9;
        boolean above = eye.y > 180;
        for (int i = 0; i < count; i++) {
            int k = above ? i : count - 1 - i;
            double t = k / (count - 1.0), y = 132 + t * 118;
            int tone = mix(mix(0x3C5078, 0x9CB4DC, t), mix(0xC4DCF0, 0xFFFFFF, t), air.day);
            disc(SWIRL, at.add(0, y, 0), 62 + 74 * t * t + 10 * Math.sin(k * 2.1), -time * (0.007 - 0.003 * t) + k * 0.24, argb(tone, 0.5 * fade * smooth(0.5, 8, Math.abs(y - eye.y))));
        }
    }

    // ---- the air near the traveller ----

    private static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER || !here()) return;
        Minecraft mc = Minecraft.getInstance();
        float time = clock + event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 eye = event.getCamera().getPosition();
        Sculpt s = NEAR.clear();
        s.eye = Vec3.ZERO;
        s.right = new Vec3(event.getCamera().getLeftVector()).scale(-1);
        s.up = new Vec3(event.getCamera().getUpVector());

        var stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        stack.identity();
        stack.mul(event.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableBlend();
        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);

        boolean blade = near(SWORD, eye);
        if (blade) sword(s, SWORD.subtract(eye), time, 0);
        ribbons(s, eye, time);
        motes(s, eye, time);
        seams(s, eye, time);
        crossing(s, eye, time);
        beacons(s, eye, time);
        if (air.chaos > 0.05) {
            storm(s, eye, time);
            pockets(s, eye, time);
        }
        paint(s, mc.renderBuffers().bufferSource());
        RenderSystem.enableDepthTest();
        if (blade) vortex(eye, time);
        clouds(eye, time, true);

        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        stack.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    private static double wrap(double at, double size) {
        return Mth.positiveModulo(at, size) - size / 2;
    }

    /** Frost adrift, and diamond dust that catches the light as it turns. Each keeps its place as the traveller moves. */
    private static void motes(Sculpt s, Vec3 eye, float time) {
        int count = 170;
        double box = 36;
        for (int i = 0; i < count; i++) {
            double pace = 0.4 + 0.6 * chance(i, 3);
            double x = wrap(chance(i, 1) * box + time * 0.022 * pace + Math.sin(time * 0.013 + i) * 1.4 - eye.x, box);
            // over the beast bones the motes are warm, and rise like embers
            boolean ember = air.chaos < 0.5 && chance(i, 7) < beast;
            double y = wrap(chance(i, 2) * box + time * (ember ? 0.026 : -0.017) * pace - eye.y, box);
            double z = wrap(chance(i, 4) * box + time * 0.012 * pace + Math.cos(time * 0.011 + i) * 1.4 - eye.z, box);
            double away = Math.sqrt(x * x + y * y + z * z), show = (1 - smooth(11, 18, away)) * smooth(0.6, 2, away);
            if (show < 0.02) continue;
            boolean dust = i % 4 == 0;
            double glint = dust ? Math.pow(Math.max(0, Math.sin(time * 0.09 * (1 + chance(i, 5)) + i * 1.7)), 8) : 0.55;
            double size = dust ? 0.035 + 0.04 * glint : 0.03 + 0.035 * chance(i, 6);
            int tone = air.chaos > 0.5 ? i % 2 == 0 ? 0xC0A0FF : 0x9CECFF : ember ? i % 3 == 0 ? 0x58E8D0 : 0xFFB048
                    : dust ? 0xFFF4C8 : i % 3 == 0 ? 0xA8F0FF : 0xE4F2FF;
            int colour = argb(tone, show * glint * (0.75 + 0.25 * (1 - air.day)));
            Vec3 at = v(x, y, z), r = s.right.scale(size), u = s.up.scale(size * (dust ? 1.9 : 1));
            s.glow(at.add(u), at.add(r), at.subtract(u), at.subtract(r), colour, colour);
        }
    }

    /** Pale mist curling round the feet of the pillars, and falling where the water stopped. */
    private static void ribbons(Sculpt s, Vec3 eye, float time) {
        if (air.chaos > 0.5) return;
        int drawn = 0;
        for (Spire spire : BrightColdDimension.spires((int) eye.x, (int) eye.z, 150)) {
            double dx = spire.x() - eye.x, dz = spire.z() - eye.z, away = Math.hypot(dx, dz);
            if (away > 165 || spire.radius() < 10 || drawn++ > 10) continue;
            double show = (1 - smooth(110, 165, away)) * (0.6 + 0.4 * air.day);
            for (int k = 0; k < 3; k++) {
                double start = spire.seed() % 7 + k * 2.1 + time * (0.0016 + 0.0007 * k), y = 113 + k * 13 + 3 * Math.sin(time * 0.01 + k) - eye.y;
                Vec3 lastLow = null, lastHigh = null;
                double lastFade = 0;
                for (int i = 0; i <= 14; i++) {
                    double t = i / 14.0, a = start + t * 3.4, r = spire.radius() * (1.12 - 0.05 * k) + 4 + 2 * Math.sin(t * 9 + time * 0.02);
                    double up = y + t * 9 + Math.sin(t * 7 + time * 0.015) * 1.8, tall = 5.5 * Math.sin(t * Math.PI), fade = Math.sin(t * Math.PI) * 0.17 * show;
                    Vec3 low = v(dx + Math.cos(a) * r, up, dz + Math.sin(a) * r), high = low.add(0, tall, 0);
                    if (lastLow != null) {
                        s.glow(lastLow, low, high, lastHigh, argb(0xD8F4FF, (fade + lastFade) / 2), argb(0xB8ECFF, 0));
                        s.glow(lastLow, low, low.subtract(0, tall * 0.5, 0), lastLow.subtract(0, tall * 0.5, 0), argb(0xD8F4FF, (fade + lastFade) / 2), argb(0xB8ECFF, 0));
                    }
                    lastLow = low;
                    lastHigh = high;
                    lastFade = fade;
                }
            }
            if (spire.seed() % 5 > 2 || spire.neighbour()) continue;
            // the frozen fall still breathes
            double a = spire.seed() % 628 / 100.0;
            for (int i = 0; i < 7; i++) {
                double fall = (time * 0.0035 + i / 7.0) % 1, y = Mth.lerp(fall, spire.top() - 8, 84);
                s.orb(v(dx + Math.cos(a) * spire.radius() * 1.12, y - eye.y, dz + Math.sin(a) * spire.radius() * 1.12), 7 + 6 * fall, argb(0xC8F0FF, 0.13 * show * Math.sin(fall * Math.PI)));
            }
        }
    }

    /** Out on the rim: webs of lightning between the stones, and threads of torn space. */
    private static void storm(Sculpt s, Vec3 eye, float time) {
        for (int i = 0; i < 5; i++) {
            double pace = time / 52 + chance(i, 61) * 7, age = pace % 1;
            int beat = calm() ? i : (int) pace;
            double glow = calm() ? 0.25 : age < 0.3 ? 1 - age / 0.3 : 0;
            if (glow <= 0) continue;
            double a = chance(beat, i + 62) * Math.PI * 2, r = 90 + 90 * chance(beat, i + 63);
            Vec3 from = v(Math.cos(a) * r, 70 + 60 * chance(beat, i + 64), Math.sin(a) * r);
            s.bolt(from, from.add((chance(beat, i + 65) - 0.5) * 120, -110, (chance(beat, i + 66) - 0.5) * 120), 11, 26, 1.1, argb(i % 2 == 0 ? 0xD8FBFF : 0xC8A8FF, glow * air.chaos), beat * 9 + i);
        }
        double cell = 96;
        for (int i = -1; i <= 1; i++) {
            for (int j = -1; j <= 1; j++) {
                int cx = (int) Math.floor(eye.x / cell) + i, cz = (int) Math.floor(eye.z / cell) + j, seed = cx * 31 + cz * 977;
                Vec3 at = v((cx + chance(seed, 1)) * cell - eye.x, 90 + 110 * chance(seed, 2) - eye.y, (cz + chance(seed, 3)) * cell - eye.z);
                Vec3 to = at.add((chance(seed, 4) - 0.5) * 40, 22 + 20 * chance(seed, 5), (chance(seed, 6) - 0.5) * 40);
                double show = air.chaos * (0.55 + 0.25 * Math.sin(time * 0.04 + seed));
                s.bolt(at, to, 7, 9, 0.35, argb(0xF0E4FF, show), seed);
                s.bolt(at, to, 7, 9, 1.6, argb(VIOLET, show * 0.5), seed);
            }
        }
    }

    // ---- the veins ----

    /** Looks over the ground round the traveller for the places where one vein gives way to another. */
    private static void seek(double px, double pz) {
        SEAMS.clear();
        int step = 8, cx = Mth.floor(px / step), cz = Mth.floor(pz / step);
        for (int i = -6; i <= 6; i++) {
            for (int j = -6; j <= 6; j++) {
                double x = (cx + i) * step, z = (cz + j) * step;
                DragonVeinZone.Type here = DragonVeinZone.at(x, z), east = DragonVeinZone.at(x + step, z), south = DragonVeinZone.at(x, z + step);
                if (here != east) SEAMS.add(new Seam(x + step / 2.0, z, here.color, east.color));
                if (here != south) SEAMS.add(new Seam(x, z + step / 2.0, here.color, south.color));
            }
        }
    }

    /** No wall stands on a border: only the two kinds of qi, rising and winding about each other where they meet. */
    private static void seams(Sculpt s, Vec3 eye, float time) {
        for (Seam seam : SEAMS) {
            double dx = seam.x - eye.x, dz = seam.z - eye.z, away = Math.hypot(dx, dz);
            double show = (1 - smooth(30, 48, away)) * smooth(1.5, 6, away);
            if (show < 0.02) continue;
            double pace = chance(Mth.floor(seam.x), Mth.floor(seam.z));
            for (int k = 0; k < 2; k++) {
                int colour = k == 0 ? seam.one : seam.other;
                Vec3 last = null;
                double rise = (time * 0.012 + pace + k * 0.5) % 1;
                for (int i = 0; i <= 6; i++) {
                    double t = i / 6.0, a = t * 5 + time * 0.05 + k * Math.PI + pace * 6;
                    Vec3 at = v(dx + Math.cos(a) * 0.9, -7 + rise * 10 + t * 3.2, dz + Math.sin(a) * 0.9);
                    if (last != null) s.line(last, at, 0.16 * t + 0.03, argb(colour, 0.5 * show * Math.sin(rise * Math.PI) * t), argb(colour, 0.6 * show * Math.sin(rise * Math.PI) * t));
                    last = at;
                }
            }
        }
    }

    /** On stepping over, a ring of the new vein's colour goes out from the traveller's feet. */
    private static void crossing(Sculpt s, Vec3 eye, float time) {
        double age = (time - crossed) / 30;
        Minecraft mc = Minecraft.getInstance();
        if (age < 0 || age >= 1 || vein == null || mc.player == null) return;
        Vec3 feet = mc.player.position().subtract(eye).add(0, 0.15, 0);
        double r = 1.5 + 16 * Math.sqrt(age), fade = (1 - age) * (calm() ? 0.45 : 1);
        for (int i = 0; i < 40; i++) {
            double a = i * Math.PI / 20, b = a + Math.PI / 20;
            Vec3 from = feet.add(Math.cos(a) * r, 0, Math.sin(a) * r), to = feet.add(Math.cos(b) * r, 0, Math.sin(b) * r);
            s.line(from, to, 0.25, argb(vein.color, 0.9 * fade), argb(vein.color, 0.9 * fade));
            s.glow(from, to, to.add(0, 1.6 * fade, 0), from.add(0, 1.6 * fade, 0), argb(vein.color, 0.35 * fade), argb(vein.color, 0));
        }
    }

    /** The three Wayfinder beacons of the outpost: gold for the Heaven Tribe, amber for the Earth, violet for the storm. */
    private static void beacons(Sculpt s, Vec3 eye, float time) {
        if (Math.hypot(eye.x, eye.z) > 220) return;
        for (int i = 0; i < BrightColdOutposts.BEACONS.size(); i++) {
            Vec3 foot = Vec3.atCenterOf(BrightColdOutposts.BEACONS.get(i)).subtract(eye);
            int colour = i == 0 ? 0xF8D870 : i == 1 ? 0xF09040 : 0xA070FF;
            double show = 0.8 + 0.2 * Math.sin(time * 0.08 + i * 2), near = smooth(1.5, 7, Math.hypot(foot.x, foot.z));
            s.line(foot, foot.add(0, 60, 0), 1.3, argb(colour, 0.35 * show * near), argb(colour, 0));
            s.line(foot, foot.add(0, 40, 0), 0.25, argb(0xFFFFFF, 0.7 * show * near), argb(colour, 0));
            s.orb(foot.add(0, 0.9, 0), 0.9, argb(colour, 0.6 * show * near));
        }
    }

    /** Warped-gravity pockets show themselves: rings turned every way, and grit that circles where it should fall. */
    private static void pockets(Sculpt s, Vec3 eye, float time) {
        int grid = DragonVeinZone.POCKET_GRID;
        for (int i = -1; i <= 1; i++) {
            for (int j = -1; j <= 1; j++) {
                Vec3 heart = DragonVeinZone.pocket(Mth.floor(eye.x / grid) + i, Mth.floor(eye.z / grid) + j);
                if (heart == null) continue;
                Vec3 at = heart.subtract(eye);
                double r = DragonVeinZone.POCKET_RADIUS, show = air.chaos * (1 - smooth(90, 140, at.length()));
                if (show < 0.02) continue;
                for (int ring = 0; ring < 3; ring++) {
                    double tilt = ring * 1.05 + time * 0.004 * (ring + 1), turn = ring * 2.1 + time * 0.007;
                    Vec3 last = null;
                    for (int k = 0; k <= 28; k++) {
                        double a = k * Math.PI / 14;
                        Vec3 p = v(Math.cos(a) * r, Math.sin(a) * Math.sin(tilt) * r, Math.sin(a) * Math.cos(tilt) * r).yRot((float) turn).add(at);
                        if (last != null) s.line(last, p, 0.12, argb(VIOLET, 0.4 * show), argb(VIOLET, 0.4 * show));
                        last = p;
                    }
                }
                for (int k = 0; k < 24; k++) {
                    double a = chance(k, 71) * Math.PI * 2 + time * (0.01 + 0.02 * chance(k, 72)), out = r * (0.25 + 0.7 * chance(k, 73));
                    Vec3 p = at.add(Math.cos(a) * out, (chance(k, 74) - 0.5) * r * 1.4 + Math.sin(a * 2) * 1.5, Math.sin(a) * out);
                    s.orb(p, 0.28 + 0.25 * chance(k, 75), argb(k % 3 == 0 ? CYAN : 0xC8A8FF, 0.7 * show));
                }
            }
        }
    }

    /** The storm leans the eye a little, and more inside a pocket. The screen-effects setting scales it, down to none. */
    private static void warp(ViewportEvent.ComputeCameraAngles event) {
        if (!here() || air.chaos < 0.05) return;
        double scale = Minecraft.getInstance().options.screenEffectScale().get();
        if (scale <= 0) return;
        Vec3 eye = event.getCamera().getPosition();
        double time = clock + event.getPartialTick(), pocket = DragonVeinZone.inPocket(eye.x, eye.y, eye.z) ? 2.5 : 1;
        event.setRoll(event.getRoll() + (float) (Math.sin(time * 0.021) * Math.sin(time * 0.0067 + 1) * 1.6 * air.chaos * pocket * scale));
    }
}
