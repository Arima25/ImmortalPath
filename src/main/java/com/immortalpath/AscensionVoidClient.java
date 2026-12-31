package com.immortalpath;

import static com.immortalpath.Sculpt.argb;
import static com.immortalpath.Sculpt.chance;
import static com.immortalpath.Sculpt.shade;
import static com.immortalpath.Sculpt.v;

import com.immortalpath.AscensionPassage.Fx;
import com.immortalpath.AscensionPassage.Scene;
import com.immortalpath.AscensionPassage.Sign;
import com.immortalpath.AscensionPassage.Stage;
import com.immortalpath.Sculpt.Grain;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterDimensionSpecialEffectsEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;

/** The void between the worlds as the crossing sees it: its sky, what watches from it, the storm, and every warning on the deck. */
class AscensionVoidClient {
    private static final int VIOLET = 0x8A4CE0, SILVER = 0xE8F0FF, GOLD = 0xFFD878, RED = 0xFF3030, TEAL = 0x40E8D8;
    private static final int MOST = 90;
    private static final ResourceLocation NEBULA = texture("nebula"), VORTEX = texture("vortex");
    private static final ResourceLocation[] BUBBLES = {texture("bubble_0"), texture("bubble_1"), texture("bubble_2"), texture("bubble_3")};

    /** How long the hand takes to open again. */
    private static final int LETTING_GO = 26;

    private static final class Live {
        final Fx fx;
        final Sign sign;
        final int life;
        int age;

        Live(Fx fx) {
            this.fx = fx;
            sign = fx.sign();
            life = switch (sign) {
                case STORM -> fx.ticks() + 26;
                case BOLT, SHARD -> fx.ticks() + 12;
                case SLAM, SWEEP -> fx.ticks() + 24;
                case GRASP -> fx.size() > 0 ? SurtrChase.CLOSING + SurtrChase.GRIP + 10 : LETTING_GO;
                case SWALLOW -> 110;
                case DREAD -> 130;
                case WARD_BREAK, SHATTER, SPIT -> 40;
                case WARD_CRACK -> 14;
                default -> Math.max(1, fx.ticks());
            };
        }

        Vec3 at() {
            return new Vec3(fx.x(), fx.y(), fx.z());
        }
    }

    private static final List<Live> LIVE = new ArrayList<>();
    private static final Sculpt FAR = new Sculpt(), NEAR = new Sculpt();
    private static Scene scene;
    private static int sceneAge, shake, clock;
    private static float gauge = 100;
    private static ClientLevel world;

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "textures/environment/passage/" + name + ".png");
    }

    static void register(IEventBus modBus) {
        modBus.addListener((RegisterDimensionSpecialEffectsEvent event) -> {
            event.register(AscensionPassage.LEVEL.location(), new Sky());
            event.register(RealmFork.LEVEL.location(), new RealmForkClient.Sky());
        });
        modBus.addListener((RegisterGuiLayersEvent event) -> event.registerAboveAll(
                ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "void_passage"),
                (graphics, delta) -> overlay(graphics, delta.getGameTimeDeltaPartialTick(false))));
        NeoForge.EVENT_BUS.addListener(AscensionVoidClient::tick);
        NeoForge.EVENT_BUS.addListener(AscensionVoidClient::render);
        NeoForge.EVENT_BUS.addListener((ViewportEvent.ComputeCameraAngles event) -> {
            float t = shake - (float) event.getPartialTick();
            if (t <= 0) return;
            float strength = Math.min(t, 24) * 0.09f * Minecraft.getInstance().options.screenEffectScale().get().floatValue();
            event.setPitch(event.getPitch() + Mth.sin(t * 2.9f) * strength);
            event.setYaw(event.getYaw() + Mth.cos(t * 2.3f) * strength * 0.8f);
            event.setRoll(event.getRoll() + Mth.sin(t * 1.7f) * strength * 0.6f);
        });
    }

    // ---- hearing from the server ----

    static void scene(Scene now) {
        refresh(Minecraft.getInstance().level);
        if (now.stage() < 0) {
            scene = null;
            LIVE.clear();
            return;
        }
        if (scene == null) gauge = now.integrity();
        scene = now;
        sceneAge = 0;
    }

    static void fx(Fx fx) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        refresh(level);
        Live live = new Live(fx);
        if (level.dimension() == RealmFork.LEVEL) {
            RealmForkClient.fx(fx);
            if (live.sign == Sign.SHATTER) LIVE.add(live); // the white it arrives in
            return;
        }
        shake = Math.max(shake, switch (live.sign) {
            case ROAR -> 60;
            case RIP -> 40;
            case WARD_BREAK, SPIT -> 26;
            case SWALLOW -> 24;
            case WARD_CRACK, BURST -> 7;
            default -> 0;
        });
        if (LIVE.size() >= MOST) LIVE.remove(0);
        LIVE.add(live);
    }

    private static void refresh(ClientLevel level) {
        if (level == world) return;
        world = level;
        scene = null;
        LIVE.clear();
        RealmForkClient.clear();
        shake = 0;
    }

    private static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        refresh(mc.level);
        if (mc.level == null || mc.isPaused() || mc.player == null) return;
        clock++;
        sceneAge++;
        if (shake > 0) shake--;
        if (scene != null) gauge += Mth.clamp(scene.integrity() - gauge, -1.2f, 1.2f);
        for (int i = LIVE.size() - 1; i >= 0; i--) {
            Live live = LIVE.get(i);
            if (++live.age > live.life) {
                LIVE.remove(i);
                continue;
            }
            if ((live.sign == Sign.SLAM || live.sign == Sign.SWEEP) && live.age == live.fx.ticks()) shake = Math.max(shake, 18);
            if (live.sign == Sign.GRASP && live.age == live.fx.ticks()) shake = Math.max(shake, live.fx.size() > 0 ? 40 : 14);
            if (live.sign == Sign.DREAD) {
                if (live.age == 1 || live.age == 11 || live.age == 21) mc.player.playSound(SoundEvents.WARDEN_HEARTBEAT, 1, 0.7f);
                if (live.age == 25) {
                    mc.getSoundManager().play(SimpleSoundInstance.forUI(live.fx.size() > 0 ? SoundEvents.AMETHYST_BLOCK_RESONATE : SoundEvents.BELL_RESONATE,
                            live.fx.size() > 0 ? 0.5f : 0.6f, 1));
                }
            }
        }
    }

    private static boolean at(Stage stage) {
        return scene != null && scene.stage() == stage.ordinal();
    }

    /** In the pocket of dark sea rather than on the ship. */
    private static boolean inSea(Vec3 camera) {
        return camera.z > AscensionPassage.SEA / 2.0;
    }

    // ---- the sky ----

    private static class Sky extends DimensionSpecialEffects {
        Sky() {
            super(Float.NaN, false, SkyType.NONE, false, true);
        }

        @Override
        public Vec3 getBrightnessDependentFogColor(Vec3 color, float brightness) {
            return color;
        }

        @Override
        public boolean isFoggyAt(int x, int y) {
            return false;
        }

        @Override
        public boolean renderSky(ClientLevel level, int ticks, float partial, Matrix4f view, Camera camera, Matrix4f projection,
                                 boolean foggy, Runnable fog) {
            sky(view, camera, clock + partial);
            return true;
        }
    }

    private static void sky(Matrix4f view, Camera camera, float time) {
        Vec3 eye = camera.getPosition();
        boolean sea = inSea(eye);
        var stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        stack.identity();
        stack.mul(view);
        RenderSystem.applyModelViewMatrix();
        RenderSystem.depthMask(false);
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderColor(1, 1, 1, 1);

        // two skies of the same cloth, falling at different speeds
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        sphere(time * 0.0009, 0, sea ? 0x141C38 : 0x7C7096, 2);
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        if (!sea) sphere(time * 0.0031, 0.37, 0x2C2048, 3);
        FAR.clear();
        FAR.eye = Vec3.ZERO;
        FAR.right = new Vec3(camera.getLeftVector()).scale(-1);
        FAR.up = new Vec3(camera.getUpVector());
        if (sea) {
            constellations(time);
        } else {
            // the great wheel overhead, and the pit under the keel
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
            disc(VORTEX, v(58, 62, -44), 46, time * 0.004, argb(0xE8D8FF, 0.95));
            disc(VORTEX, v(0, -52, 0), 105, -time * 0.006, argb(0xFFFFFF, 0.95));
            for (int i = 0; i < 7; i++) {
                double fall = 1 - (time * 0.00045 + chance(i, 1)) % 1 * 2, a = i * 2.4 + 0.6;
                double rise = fall * 1.15, flat = Math.cos(rise);
                Vec3 way = v(Math.cos(a) * flat, Math.sin(rise), Math.sin(a) * flat).scale(92);
                double fade = Math.min(1, (1 - Math.abs(fall)) * 6);
                board(BUBBLES[i % 4], way, 8 + 12 * chance(i, 2), argb(0xFFFFFF, 0.95 * fade));
            }
            veins(time);
        }
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        FAR.draw(new PoseStack(), buffers, LightTexture.FULL_BRIGHT, 0);
        Sculpt.flush(buffers);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        stack.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    private static void sphere(double fall, double turn, int tint, int across) {
        RenderSystem.setShaderTexture(0, NEBULA);
        RenderSystem.texParameter(3553, 10240, 9729); // smooth when near
        RenderSystem.texParameter(3553, 10242, 10497);
        RenderSystem.texParameter(3553, 10243, 10497);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        int columns = 24, rows = 14, colour = 0xFF000000 | tint;
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < columns; c++) {
                for (int k = 0; k < 4; k++) {
                    double u = (c + (k == 1 || k == 2 ? 1 : 0)) / (double) columns, w = (r + (k > 1 ? 1 : 0)) / (double) rows;
                    double a = (u + turn) * Math.PI * 2, e = (w - 0.5) * Math.PI;
                    b.addVertex((float) (Math.cos(a) * Math.cos(e) * 100), (float) (Math.sin(e) * 100), (float) (Math.sin(a) * Math.cos(e) * 100))
                            .setUv((float) u * across, (float) (w * across / 2.0 + fall)).setColor(colour);
                }
            }
        }
        BufferUploader.drawWithShader(b.buildOrThrow());
    }

    /** A flat wheel seen from wherever the viewer is, its face toward them. */
    private static void disc(ResourceLocation texture, Vec3 at, double radius, double turn, int colour) {
        Vec3 way = at.normalize(), side = way.cross(Math.abs(way.y) > 0.98 ? v(0, 0, 1) : v(0, 1, 0)).normalize(), up = side.cross(way);
        quad(texture, at, side.scale(Math.cos(turn)).add(up.scale(Math.sin(turn))).scale(radius),
                up.scale(Math.cos(turn)).subtract(side.scale(Math.sin(turn))).scale(radius), colour);
    }

    private static void board(ResourceLocation texture, Vec3 at, double radius, int colour) {
        disc(texture, at, radius, 0, colour);
    }

    private static void quad(ResourceLocation texture, Vec3 at, Vec3 side, Vec3 up, int colour) {
        RenderSystem.setShaderTexture(0, texture);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        Vec3[] corners = {at.subtract(side).add(up), at.add(side).add(up), at.add(side).subtract(up), at.subtract(side).subtract(up)};
        for (int i = 0; i < 4; i++) {
            b.addVertex((float) corners[i].x, (float) corners[i].y, (float) corners[i].z)
                    .setUv(i == 1 || i == 2 ? 1 : 0, i > 1 ? 1 : 0).setColor(colour);
        }
        BufferUploader.drawWithShader(b.buildOrThrow());
    }

    /** Lightning that never quite goes out, and shards of torn space with other light behind them. */
    private static void veins(float time) {
        boolean calm = Minecraft.getInstance().options.hideLightningFlash().get();
        for (int i = 0; i < 9; i++) {
            double a = i * 0.698 + 0.3, e = -0.2 + chance(i, 51) * 0.9;
            int beat = calm ? 0 : (int) (time / (26 + i * 5));
            double glow = calm ? 0.35 : Math.pow(Math.max(0, Math.sin(time * (0.05 + 0.02 * chance(i, 52)) + i * 2)), 6) + 0.12;
            Vec3 from = v(Math.cos(a) * Math.cos(e), Math.sin(e), Math.sin(a) * Math.cos(e)).scale(90);
            Vec3 to = v(Math.cos(a + 0.5) * Math.cos(e - 0.7), Math.sin(e - 0.7), Math.sin(a + 0.5) * Math.cos(e - 0.7)).scale(90);
            FAR.bolt(from, to, 11, 15, 0.45, argb(i % 3 == 0 ? 0xF0D890 : 0xC08CFF, 0.75 * glow), i * 13 + beat * 7);
        }
        for (int i = 0; i < 12; i++) {
            double a = i * 0.53 + 0.2, e = 0.7 - (time * 0.0004 + chance(i, 61)) % 1 * 1.7, size = 3 + 6 * chance(i, 62);
            Vec3 at = v(Math.cos(a) * Math.cos(e), Math.sin(e), Math.sin(a) * Math.cos(e)).scale(88);
            Vec3 side = v(-Math.sin(a), 0, Math.cos(a)), up = side.cross(at.normalize());
            Vec3 tip = at.add(up.scale(size)).add(side.scale(size * (chance(i, 63) - 0.5))), low = at.subtract(up.scale(size * 0.8));
            Vec3 l = at.subtract(side.scale(size * 0.4)), r = at.add(side.scale(size * 0.3));
            FAR.glow(tip, l, low, r, argb(0x7050D0, 0.4), argb(0x3060C0, 0.18));
            for (Vec3[] edge : new Vec3[][]{{tip, l}, {l, low}, {low, r}, {r, tip}, {tip, low}}) {
                FAR.line(edge[0], edge[1], 0.16, argb(0xD8C8FF, 0.6), argb(0x90A0FF, 0.35));
            }
        }
    }

    /** Stars in shapes that no one alive has named, and the night splitting over them. */
    private static void constellations(float time) {
        for (int i = 0; i < 9; i++) {
            double a = i * 0.7, e = 0.35 + 0.7 * chance(i, 71);
            Vec3 last = null, first = null;
            for (int k = 0; k < 6; k++) {
                double b = a + (chance(i, k + 72) - 0.5) * 0.55, f = e + (chance(i, k + 82) - 0.5) * 0.5;
                Vec3 at = v(Math.cos(b) * Math.cos(f), Math.sin(f), Math.sin(b) * Math.cos(f)).scale(90);
                FAR.orb(at, 1.3 + chance(i, k), argb(0xE0F0FF, 0.7 + 0.3 * Math.sin(time * 0.1 + k * i)));
                if (last != null) FAR.line(last, at, 0.09, argb(0x90B8FF, 0.45), argb(0x90B8FF, 0.45));
                if (first == null) first = at;
                last = at;
            }
            if (i % 2 == 0) FAR.line(last, first, 0.09, argb(0x90B8FF, 0.45), argb(0x90B8FF, 0.45));
        }
        // one of them is an eye
        FAR.round(v(0, 74, -48), v(17, 0, 0), v(0, 4, 6), 18, argb(0x5080D0, 0.25), argb(0x203060, 0));
        FAR.orb(v(Math.sin(time * 0.01) * 5, 74, -48), 4.5, argb(0xD0F0FF, 0.5));
        double split = scene != null && at(Stage.SWALLOWED) ? Mth.clamp((scene.ticks() + sceneAge - 60) / (double) AscensionPassage.SWALLOWED_FOR, 0, 1) : 0;
        for (int i = 0; i < 4; i++) {
            FAR.bolt(v(-60 + i * 9, 70, 40 - i * 34), v(55 - i * 7, 66, 10 - i * 26), 14, 16, 0.2 + split * 1.8, argb(0xFFFFFF, 0.15 + split * 0.8), 400 + i * 9);
        }
    }

    // ---- the world ----

    private static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        boolean here = mc.level.dimension() == AscensionPassage.LEVEL, fork = mc.level.dimension() == RealmFork.LEVEL;
        if (!here && !fork && LIVE.isEmpty()) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false), time = clock + partial;
        Vec3 camera = event.getCamera().getPosition();
        Vec3 origin = scene != null ? new Vec3(scene.x(), scene.y(), scene.z()) : fork ? RealmFork.MIRROR : camera;
        PoseStack pose = new PoseStack();
        pose.translate(origin.x - camera.x, origin.y - camera.y, origin.z - camera.z);
        Sculpt s = NEAR.clear();
        s.eye = camera.subtract(origin);
        s.right = new Vec3(event.getCamera().getLeftVector()).scale(-1);
        s.up = new Vec3(event.getCamera().getUpVector());

        if (here && inSea(camera)) {
            if (scene != null) darkSea(s, v(0, 0, scene.sea()), time);
        } else if (here) {
            surroundings(s, time);
        }
        if (fork) RealmForkClient.build(s, time);
        else for (Live live : LIVE) sign(s, live, live.age + partial, origin, time);

        var stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        stack.identity();
        stack.mul(event.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();
        var buffers = mc.renderBuffers().bufferSource();
        s.draw(pose, buffers, LightTexture.pack(7, 7), 0);
        Sculpt.flush(buffers);
        if (fork) {
            RealmForkClient.after(pose, buffers, s, time, camera);
            Sculpt.flush(buffers);
            buffers.endBatch();
        }
        stack.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    private static void surroundings(Sculpt s, float time) {
        // star-streaks rushing down past the hull
        for (int i = 0; i < 130; i++) {
            double a = i * 2.39996, r = 18 + 60 * chance(i, 1), speed = 0.9 + 1.6 * chance(i, 2);
            double y = 46 - (time * speed + chance(i, 3) * 100) % 100, tall = 1.5 + speed * 2.2;
            double fade = Math.min(1, (46 - Math.abs(y + 4)) / 14);
            if (fade <= 0) continue;
            Vec3 at = v(Math.cos(a) * r, y, Math.sin(a) * r);
            int c = i % 5 == 0 ? 0xFFE0A8 : i % 3 == 0 ? 0xC8A8FF : SILVER;
            s.line(at, at.add(0, tall, 0), 0.05 + 0.05 * chance(i, 4), argb(c, 0.8 * fade), argb(c, 0));
        }
        // memory lanterns: a pale bulb, and someone small inside
        for (int i = 0; i < 26; i++) {
            double a = i * 2.39996 + 1, r = 14 + 26 * chance(i, 11), y = 34 - (time * (0.12 + 0.1 * chance(i, 12)) + chance(i, 13) * 70) % 70;
            double fade = Math.min(1, (35 - Math.abs(y)) / 8), size = 0.5 + 0.7 * chance(i, 14);
            Vec3 at = v(Math.cos(a + Math.sin(time * 0.004 + i) * 0.2) * r, y, Math.sin(a) * r);
            int c = i % 4 == 0 ? 0xFFD8A0 : 0x90C8FF;
            s.orb(at, size * 2.4, argb(c, 0.3 * fade));
            s.round(at, s.right.scale(size), s.up.scale(size * 1.2), 9, argb(c, 0.2 * fade), argb(0xFFFFFF, 0.55 * fade));
            s.line(at.subtract(0, size * 0.5, 0), at.add(0, size * 0.4, 0), size * 0.22, argb(0xFFFFFF, 0.8 * fade), argb(0xFFFFFF, 0.8 * fade));
            for (int k = 0; k < 4; k++) {
                Vec3 foot = at.add(s.right.scale((k - 1.5) * size * 0.35)).subtract(0, size * 1.1, 0);
                s.line(foot, foot.add(Math.sin(time * 0.08 + k + i) * 0.25, -size * 1.8, 0), 0.04, argb(c, 0.7 * fade), argb(c, 0));
            }
        }
        // rock that was once part of somewhere
        for (int i = 0; i < 9; i++) {
            double a = i * 0.7 + 0.35, r = 38 + 26 * chance(i, 21), y = 40 - (time * 0.045 + chance(i, 22) * 95) % 95;
            Vec3 at = v(Math.cos(a) * r, y, Math.sin(a) * r);
            double size = 3 + 3.5 * chance(i, 23);
            s.ball(at, size, size * 0.6, size * 0.85, 8, Grain.ROCK, 0x4A3F5E, 0.9);
            s.spike(at.subtract(0, size * 0.3, 0), at.subtract(0, size * 1.9, 0), size * 0.7, 6, Grain.ROCK, 0x3A3050);
            if (i % 3 == 0) arch(s, at.add(0, size * 0.45, 0), a);
            else if (i % 3 == 1) deadTree(s, at.add(0, size * 0.5, 0), i, 5);
        }
        double nearer = scene == null ? 0.4 : Mth.clamp(scene.stage() / 4.0, 0, 1);
        boolean awake = scene != null && scene.stage() >= Stage.ABYSS.ordinal();
        // one hangs over the bow, one climbs out of the dark to port, and once warned of, one lies below
        horror(s, v(Mth.lerp(nearer, 78, 50), 27 + Math.sin(time * 0.01) * 3, -48), 1.25, 1, 0x6A4058, time, awake);
        horror(s, v(Mth.lerp(nearer, -70, -44), -25 + Math.sin(time * 0.012 + 2) * 3, -26), 0.95, 2, 0x2C2438, time * 1.2f, awake);
        if (awake) below(s, time);
        if (scene == null) return;
        double t = scene.ticks() + sceneAge;
        if (at(Stage.RIP) || at(Stage.CHASE) || at(Stage.BARRIER)) {
            double open = at(Stage.RIP) ? Mth.clamp((t - 20) / 45, 0, 1) : 1, out = at(Stage.RIP) ? Mth.clamp((t - 42) / 45, 0, 1) : 1;
            SurtrChaseClient.rift(s, time, open * open);
            if (out > 0) SurtrChaseClient.arm(s, time, 1 - Math.pow(1 - out, 3), at(Stage.BARRIER) ? Math.min(1, t / 60) : 0, blow(), grip());
        }
    }

    /** How far the hand has closed on the ship, 0 to 1. */
    private static double grip() {
        for (int i = LIVE.size() - 1; i >= 0; i--) {
            Live live = LIVE.get(i);
            if (live.sign != Sign.GRASP) continue;
            double age = live.age + Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
            return Mth.clamp(live.fx.size() > 0 ? age / live.fx.ticks() : 1 - age / LETTING_GO, 0, 1);
        }
        return 0;
    }

    /** The newest palm or rake still in play. */
    private static SurtrChaseClient.Blow blow() {
        for (int i = LIVE.size() - 1; i >= 0; i--) {
            Live live = LIVE.get(i);
            if (live.sign != Sign.SLAM && live.sign != Sign.SWEEP) continue;
            Vec3 at = live.at().subtract(scene.x(), scene.y(), scene.z());
            float partial = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
            return new SurtrChaseClient.Blow(live.sign == Sign.SWEEP, at, live.fx.turn(), live.age + partial, live.fx.ticks());
        }
        return null;
    }

    private static void arch(Sculpt s, Vec3 at, double turn) {
        Vec3 side = v(Math.cos(turn + 1.2), 0, Math.sin(turn + 1.2));
        Vec3[] path = new Vec3[9];
        double[] fat = new double[9];
        for (int i = 0; i < 9; i++) {
            double a = Math.PI * i / 8;
            path[i] = at.add(side.scale(Math.cos(a) * 3)).add(0, Math.sin(a) * 5 - 0.6, 0);
            fat[i] = i == 6 ? 0.3 : 0.6;
        }
        s.tube(path, fat, 5, Grain.ROCK, 0x6A5F80, 0.4);
        s.orb(at.add(0, 2, 0), 3, argb(VIOLET, 0.25));
    }

    private static void deadTree(Sculpt s, Vec3 at, int seed, double tall) {
        Vec3 top = at.add((chance(seed, 1) - 0.5) * 2, tall, (chance(seed, 2) - 0.5) * 2);
        s.tube(new Vec3[]{at, at.lerp(top, 0.5).add(0.4, 0, 0.2), top}, new double[]{0.4, 0.25, 0.05}, 5, Grain.WOOD, 0x2E2630, 0.3);
        for (int i = 0; i < 7; i++) {
            Vec3 from = at.lerp(top, 0.4 + 0.08 * i), to = from.add((chance(seed, i + 3) - 0.5) * tall * 0.9, tall * 0.25, (chance(seed, i + 13) - 0.5) * tall * 0.9);
            s.spike(from, to, 0.13, 4, Grain.WOOD, 0x2E2630);
        }
    }

    /** A head too large to have a face on it, and arms that taper into the dark. */
    private static void horror(Sculpt s, Vec3 at, double scale, int seed, int skin, float time, boolean awake) {
        Vec3 toward = at.scale(-1).normalize();
        s.ball(at.subtract(toward.scale(7 * scale)).add(0, 4 * scale, 0), 9 * scale, 11 * scale, 9 * scale, 14, Grain.FLESH, skin, 0.35);
        s.ball(at, 7 * scale, 6 * scale, 7 * scale, 12, Grain.FLESH, shade(skin, 0.85), 0.35);
        for (int i = 0; i < 11; i++) {
            double a = i * Math.PI * 2 / 11 + seed;
            Vec3 side = toward.cross(v(0, 1, 0)).normalize(), up = side.cross(toward);
            Vec3 out = side.scale(Math.cos(a)).add(up.scale(Math.sin(a)));
            int n = 13;
            Vec3[] path = new Vec3[n];
            double[] fat = new double[n];
            for (int k = 0; k < n; k++) {
                double t = k / (n - 1.0), w = time * 0.028 + i * 1.9 - k * 0.42;
                path[k] = at.add(out.scale(scale * (4 + t * 15 + Math.sin(w) * 3.4 * t))).add(toward.scale(scale * (2 + t * (13 + 6 * chance(i, seed)))))
                        .add(up.scale(Math.cos(w * 0.8) * 4.5 * t * scale));
                fat[k] = scale * 1.9 * (1 - t * 0.94);
            }
            s.tube(path, fat, 7, Grain.FLESH, shade(skin, 0.8 + 0.4 * chance(i, 5)), 0.25);
            // pale cups along the inside, or spines
            for (int k = 2; k < n - 1; k++) {
                Vec3 in = toward.subtract(out.scale(0.7)).normalize();
                if (seed == 1) s.ball(path[k].add(in.scale(fat[k] * 0.92)), fat[k] * 0.4, fat[k] * 0.4, fat[k] * 0.25, 5, Grain.PLAIN, 0xB08C9C, 0);
                else s.spike(path[k].add(out.scale(fat[k] * 0.8)), path[k].add(out.scale(fat[k] + 1.7 * scale)), fat[k] * 0.3, 4, Grain.ROCK, 0x55486A);
            }
        }
        for (int i = 0; i < 13; i++) {
            Vec3 side = toward.cross(v(0, 1, 0)).normalize(), up = side.cross(toward);
            double x = (chance(i, seed + 1) - 0.5) * 11, y = chance(i, seed + 2) * 9 - 1, size = (0.35 + 0.8 * chance(i, seed + 3)) * scale;
            double open = awake ? Mth.clamp(Math.sin(time * 0.02 + i * 1.7) * 3 + 2.4, 0.06, 1) : 0.08;
            Vec3 eye = at.add(side.scale(x * scale)).add(up.scale(y * scale)).add(toward.scale(scale * (6.6 - Math.abs(x) * 0.42)));
            s.round(eye, side.scale(size), up.scale(size * open), 10, argb(seed == 1 ? 0xFFC060 : 0xC8E0FF, 0.95), argb(seed == 1 ? 0xE05010 : 0x6080FF, 0.75));
            s.orb(eye, size * 2, argb(seed == 1 ? 0xFF8030 : 0x80A0FF, 0.22 * open));
        }
    }

    /** What must not be looked at. It is only there for whoever looks. */
    private static void below(Sculpt s, float time) {
        Vec3 at = v(0, -46, 4);
        for (int i = 0; i < 6; i++) {
            double r = 30 - i * 4.4;
            s.round(at.add(0, i * 0.3, 0), v(r, 0, 0), v(0, 0, r * 0.42), 26, argb(i == 5 ? 0x000000 : i % 2 == 0 ? 0xB06018 : 0x602890, 0.24), argb(0x301050, 0.05));
        }
        s.gloom(at.add(-4, 2, -11), at.add(4, 2, -11), at.add(2, 2, 11), at.add(-2, 2, 11), 0xF0000000, 0xF0000000);
        for (int i = 0; i < 22; i++) {
            double a = i * Math.PI / 11, w = Math.sin(time * 0.02 + i) * 4;
            Vec3 rim = at.add(Math.cos(a) * 31, 1, Math.sin(a) * 14);
            s.line(rim, rim.add(Math.cos(a) * (12 + w), 7 + w, Math.sin(a) * (10 + w)), 0.5, argb(0xE09040, 0.4), argb(0x8040C0, 0));
        }
    }

    private static void darkSea(Sculpt s, Vec3 at, float time) {
        Vec3 low = at.add(0, -1.75, 0);
        for (int i = 0; i < 24; i++) {
            double a = i * Math.PI / 12, b = a + Math.PI / 12;
            Vec3 first = v(Math.cos(a), 0, Math.sin(a)), second = v(Math.cos(b), 0, Math.sin(b));
            s.quad(low, low, low.add(second.scale(95)), low.add(first.scale(95)), Grain.PLAIN, 0x0A1022);
        }
        for (int i = 0; i < 7; i++) {
            double r = 9 + (time * 0.12 + i * 11) % 77;
            s.band(low.add(0, 0.06, 0), r, r + 1.2, argb(0x5080D0, 0.4 * (1 - r / 90)), argb(0x5080D0, 0));
        }
        // backs of things turning over, a long way out
        for (int i = 0; i < 6; i++) {
            double a = i + time * 0.002, r = 34 + i * 6, up = Math.sin(time * 0.02 + i * 2) * 2.4;
            Vec3[] path = new Vec3[7];
            double[] fat = new double[7];
            for (int k = 0; k < 7; k++) {
                double b = a + k * 0.09;
                path[k] = low.add(Math.cos(b) * r, Math.sin(k * Math.PI / 6) * 3 - 2.6 + up, Math.sin(b) * r);
                fat[k] = 1.3 * Math.sin((k + 0.4) * Math.PI / 7);
            }
            s.tube(path, fat, 6, Grain.FLESH, 0x1C2440, 0.3);
        }
    }

    // ---- signs on the deck ----

    private static void sign(Sculpt s, Live live, float age, Vec3 origin, float time) {
        Vec3 at = live.at().subtract(origin), floor = at.add(0, 0.06, 0);
        float ticks = Math.max(1, live.fx.ticks()), size = live.fx.size();
        double t = Math.min(1, age / ticks), after = age - ticks;
        switch (live.sign) {
            case STORM -> storm(s, age, ticks, time);
            case BOLT -> {
                if (after < 0) mark(s, floor, size, t, 0xFFFFFF);
                else {
                    double fade = 1 - after / 12;
                    s.bolt(at.add(4, 46, -3), at, 13, 5, 0.32, argb(0xFFFFFF, fade), (int) (live.fx.x() * 7) + (int) after / 3);
                    s.bolt(at.add(-3, 44, 5), at, 13, 6, 0.2, argb(GOLD, fade), (int) (live.fx.z() * 7) + (int) after / 3);
                    s.band(floor, size * 0.3, size + after * 0.25, argb(0xFFFFFF, fade * 0.8), argb(GOLD, 0));
                }
            }
            case SHARD -> {
                if (after < 0) {
                    mark(s, floor, size, t, 0xFFFFFF);
                    Vec3 from = v(at.x * 0.4, 16, 34), arc = from.lerp(at, t).add(0, Math.sin(t * Math.PI) * 13, 0);
                    s.bright = true;
                    s.ball(arc, 0.75, 0.9, 0.75, 6, Grain.ROCK, 0xFF9030, 0.7);
                    s.bright = false;
                    s.orb(arc, 2.6, argb(0xFF7020, 0.6));
                    Vec3 back = from.lerp(at, Math.max(0, t - 0.14)).add(0, Math.sin(Math.max(0, t - 0.14) * Math.PI) * 13, 0);
                    s.line(arc, back, 0.7, argb(0xFFB040, 0.8), argb(0xE03010, 0));
                } else {
                    for (int i = 0; i < 9; i++) {
                        s.flame(at, v((chance(i, 1) - 0.5) * 5, 3.4 * chance(i, 2) + 1, (chance(i, 3) - 0.5) * 5).scale(0.4 + after / 12), 0.6, argb(0xFFC050, 1 - after / 12), argb(0xE03010, 0));
                    }
                }
            }
            case SLAM -> {
                if (after < 0) mark(s, floor, size, t, RED);
                else {
                    for (int i = 0; i < 14; i++) {
                        double a = i * 0.449;
                        s.flame(at.add(Math.cos(a) * size * 0.7, 0, Math.sin(a) * size * 0.7), v(Math.cos(a) * 3, 6.5 * (1 - after / 24), Math.sin(a) * 3), 0.9, argb(0xFFA030, 1 - after / 24), argb(0xE02010, 0));
                    }
                }
            }
            case SWEEP -> {
                Vec3 across = v(Math.cos(live.fx.turn()), 0, Math.sin(live.fx.turn())).scale(size), along = v(-Math.sin(live.fx.turn()), 0, Math.cos(live.fx.turn())).scale(15);
                double glow = after < 0 ? 0.16 + 0.3 * t : 0.6 * (1 - after / 24);
                s.glow(floor.subtract(across).subtract(along), floor.add(across).subtract(along), floor.add(across).add(along), floor.subtract(across).add(along), argb(RED, glow), argb(RED, glow));
                for (int side = -1; side <= 1; side += 2) {
                    Vec3 edge = floor.add(across.scale(side));
                    s.line(edge.subtract(along), edge.add(along), 0.12, argb(RED, 0.95 * (after < 0 ? 1 : 1 - after / 24)), argb(RED, 0.95 * (after < 0 ? 1 : 1 - after / 24)));
                }
            }
            case RING -> {
                double reach = 2 + age * 0.45, fade = 1 - age / 34;
                s.band(floor, reach - 0.9, reach, argb(RED, 0), argb(0xFFA040, 0.9 * fade));
                for (int i = 0; i < 30; i++) {
                    double a = i * Math.PI / 15;
                    s.flame(floor.add(Math.cos(a) * reach, 0, Math.sin(a) * reach), v(0, 0.95, 0), 0.5, argb(0xFFB850, fade), argb(RED, 0));
                }
            }
            case BURST -> {
                double fade = 1 - age / 12;
                for (int i = 0; i < 12; i++) {
                    Vec3 way = v(chance(i, 1) - 0.5, chance(i, 2) - 0.5, chance(i, 3) - 0.5).normalize().scale(size * (0.4 + t));
                    s.bolt(at.add(way.scale(0.2)), at.add(way), 4, 1.6, 0.13, argb(i % 2 == 0 ? GOLD : 0xFFFFFF, fade), i * 5 + (int) (age / 2));
                    s.spike(at.add(way.scale(0.5 + t * 0.4)), at.add(way.scale(0.75 + t * 0.5)), 0.14 * fade + 0.01, 4, Grain.FLESH, 0x6A3A60);
                }
                s.orb(at, size * (0.4 + t * 0.6), argb(0xFFF4D0, 0.8 * fade));
            }
            case SCAR -> {
                double fade = 1 - age / ticks;
                s.band(floor, 0, size, argb(0x000000, 0), argb(VIOLET, 0.7 * fade));
                for (int i = 0; i < 6; i++) {
                    double a = i * 1.05 + chance(i, 1);
                    s.bolt(floor, floor.add(Math.cos(a) * size * 1.3, 0, Math.sin(a) * size * 1.3), 4, 0.5, 0.06, argb(SILVER, 0.9 * fade), i * 3);
                }
                if (age < 12) {
                    Vec3 from = at.add(0, 30, 0);
                    for (Entity e : Minecraft.getInstance().level.entitiesForRendering()) {
                        if (e instanceof VoidCreatures.Watcher && e.position().distanceToSqr(live.at()) < 40 * 40) from = e.position().add(0, 1.3, 0).subtract(origin);
                    }
                    double beam = 1 - age / 12;
                    s.line(from, at, 0.9 * beam, argb(SILVER, 0.6 * beam), argb(SILVER, 0.6 * beam));
                    s.line(from, at, 0.35 * beam, argb(0xFFFFFF, 1), argb(0xFFFFFF, 1));
                }
            }
            case WALL -> barrier(s, at, age, ticks, time);
            case KNOCK -> {
                s.orb(at, 1.5 + age * 0.4, argb(0xFFFFFF, 1 - age / 12));
                for (int i = 0; i < 6; i++) s.bolt(at, at.add((chance(i, 1) - 0.5) * 12, (chance(i, 2) - 0.5) * 10, 0), 5, 1.4, 0.1, argb(GOLD, 1 - age / 12), i * 9);
            }
            case WARD_BREAK -> {
                for (int i = 0; i < 60; i++) {
                    double a = i * 2.4, e = chance(i, 1) * 1.5, far = 1 + age * 0.05;
                    Vec3 p = v(Math.cos(a) * Math.cos(e) * 12, Math.sin(e) * 18, Math.sin(a) * Math.cos(e) * 21).scale(far).add(0, -age * age * 0.01, 0);
                    Vec3 x = v(chance(i, 2) - 0.5, chance(i, 3) - 0.5, chance(i, 4) - 0.5).scale(2.6), y = x.cross(v(0.3, 1, 0.2)).scale(0.6);
                    int c = argb(i % 4 == 0 ? GOLD : TEAL, 0.8 * (1 - age / 40));
                    s.glow(p, p.add(x), p.add(x.scale(0.4)).add(y), p, c, c);
                }
            }
            default -> { }
        }
    }

    /** A ring that closes on its middle as the blow arrives. White may be parried, red may not. */
    private static void mark(Sculpt s, Vec3 at, double radius, double t, int colour) {
        s.band(at, radius - 0.18, radius, argb(colour, 0.95), argb(colour, 0.5));
        s.band(at, 0, radius, argb(colour, 0.08), argb(colour, 0.12 + 0.22 * t));
        double close = radius * (1 - t);
        s.band(at.add(0, 0.02, 0), Math.max(0, close - 0.12), close, argb(colour, 0.5), argb(colour, 0.95));
    }

    /** Sheets of torn space, driven from prow to stern. */
    private static void storm(Sculpt s, float age, float ticks, float time) {
        double front = age < ticks ? -34 + 14 * age / ticks : -17 + (age - ticks) * 1.8;
        double power = age < ticks ? 0.5 * age / ticks : 1 - Math.max(0, age - ticks - 18) / 10;
        for (int layer = 0; layer < 4; layer++) {
            double z = front - layer * 2.6;
            Vec3 last = null, lastTop = null;
            for (int i = 0; i <= 14; i++) {
                int seed = i + layer * 31 + (int) (time / 3) * 7;
                double x = -21 + i * 3 + (chance(seed, 1) - 0.5) * 2;
                Vec3 low = v(x, -3 + chance(seed, 2) * 2, z + (chance(seed, 3) - 0.5) * 4), high = v(x + 2 * (chance(seed, 4) - 0.5), 7 + chance(seed, 5) * 11, z - 4 + (chance(seed, 6) - 0.5) * 4);
                if (last != null && chance(seed, 7) < 0.72) {
                    s.glow(last, low, high, lastTop, argb(SILVER, 0.3 * power), argb(0xB0B8FF, 0.05 * power));
                    s.line(low, high, 0.09, argb(0xFFFFFF, 0.9 * power), argb(SILVER, 0.1 * power));
                    s.line(last, low, 0.11, argb(0xFFFFFF, 0.8 * power), argb(0xFFFFFF, 0.8 * power));
                }
                last = low;
                lastTop = high;
            }
        }
        for (int i = 0; i < 34; i++) {
            double x = (chance(i, 21) - 0.5) * 34, y = chance(i, 22) * 13, z = front - 12 * chance(i, 23);
            s.line(v(x, y, z), v(x * 1.05, y, z - 6 - 5 * chance(i, 24)), 0.05, argb(0xFFFFFF, 0.8 * power), argb(SILVER, 0));
        }
    }

    /** The wall between worlds: a honeycomb of white gold, webbing over with cracks. */
    private static void barrier(Sculpt s, Vec3 at, float age, float ticks, float time) {
        double come = Math.min(1, age / 25), worn = age / ticks;
        for (int r = -5; r <= 8; r++) {
            for (int c = -7; c <= 7; c++) {
                double x = c * 3.4 + (r & 1) * 1.7, y = r * 2.95 + 2, far = Math.hypot(x, y - 5);
                if (far > 27) continue;
                double glow = come * (1 - far / 29) * (0.65 + 0.35 * Math.sin(time * 0.12 - far * 0.4));
                Vec3 middle = at.add(x, y, -0.5);
                for (int k = 0; k < 6; k++) {
                    double a = k * Math.PI / 3 + Math.PI / 6, b = a + Math.PI / 3;
                    Vec3 p = middle.add(Math.cos(a) * 1.9, Math.sin(a) * 1.9, 0), q = middle.add(Math.cos(b) * 1.9, Math.sin(b) * 1.9, 0);
                    if (k < 3) s.line(p, q, 0.09, argb(0xFFF0C0, glow), argb(0xFFF0C0, glow));
                    s.glow(middle, middle, q, p, argb(0xFFFFFF, 0.05 * glow), argb(GOLD, 0.16 * glow));
                }
            }
        }
        for (int i = 0; i < 4 + worn * 16; i++) {
            double a = i * 2.4;
            s.bolt(at.add(0, 3, 0), at.add(Math.cos(a) * 22 * (0.4 + worn), 4 + Math.sin(a) * 16 * (0.4 + worn), 0), 8, 3.5, 0.12, argb(0xFFFFFF, 0.9 * come), 700 + i);
        }
    }

    // ---- over the screen ----

    private static void overlay(GuiGraphics g, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui) return;
        int w = g.guiWidth(), h = g.guiHeight();
        boolean calm = mc.options.hideLightningFlash().get();
        for (Live live : LIVE) {
            float age = live.age + partial;
            switch (live.sign) {
                case SWALLOW -> jaws(g, w, h, age < 60 ? Mth.clamp((age - 16) / 40, 0, 1) : 1 - Mth.clamp((age - 66) / 30, 0, 1));
                case SPIT, SHATTER -> g.fill(0, 0, w, h, argb(0xFFF6DC, (calm ? 0.35 : 1) * (1 - age / 40)));
                case WARD_BREAK -> g.fill(0, 0, w, h, argb(0xC8FFF8, (calm ? 0.1 : 0.5) * Math.max(0, 1 - age / 9)));
                case ROAR -> edges(g, w, h, 0xE03008, 0.55f * (1 - age / live.life));
                case CRUSH -> {
                    float t = Math.min(1, age / 9);
                    g.fill(0, 0, w, h, argb(calm ? 0x201048 : t < 0.35 ? 0xF0F0FF : 0x3418A0, calm ? 0.7 * t : 0.35 + 0.65 * t));
                    int in = (int) (h * 0.5 * t);
                    g.fill(0, 0, w, in, 0xF0000008);
                    g.fill(0, h - in, w, h, 0xF0000008);
                }
                case DREAD -> dread(g, w, h, age, live.fx.size() > 0, calm);
                default -> { }
            }
        }
        if (scene == null || scene.bare() || scene.stage() < 0) return;
        // the vessel's integrity: one thin line
        int wide = 96, x = (w - wide) / 2, y = 7;
        int colour = gauge >= 60 ? 0x58E8D8 : gauge >= 30 ? 0xFFC850 : 0xFF5038;
        g.fill(x - 1, y - 1, x + wide + 1, y + 3, 0xB0100A1C);
        g.fill(x, y, x + Math.round(wide * gauge / 100), y + 2, 0xFF000000 | colour);
        for (int mark : new int[]{30, 60}) g.fill(x + wide * mark / 100, y - 1, x + wide * mark / 100 + 1, y + 3, 0xFF100A1C);
    }

    private static void edges(GuiGraphics g, int w, int h, int rgb, float alpha) {
        if (alpha <= 0) return;
        g.fillGradient(0, 0, w, h / 3, argb(rgb, alpha), argb(rgb, 0));
        g.fillGradient(0, h - h / 3, w, h, argb(rgb, 0), argb(rgb, alpha));
    }

    /** Two rows of teeth, closing on the ship. */
    private static void jaws(GuiGraphics g, int w, int h, float shut) {
        if (shut <= 0) return;
        for (int x = 0; x < w; x += 3) {
            double tooth = Math.abs((x % 36) / 18.0 - 1), other = Math.abs(((x + 18) % 36) / 18.0 - 1), bow = 1 - Math.pow((x - w / 2.0) / (w / 2.0), 2) * 0.35;
            int top = (int) (shut * h * (0.52 / Math.max(0.6, bow)) + (tooth - 1) * 34 * (1 - shut * 0.6));
            int low = (int) (shut * h * (0.52 / Math.max(0.6, bow)) + (other - 1) * 34 * (1 - shut * 0.6));
            if (top > 0) g.fill(x, 0, x + 3, top, 0xFF050309);
            if (low > 0) g.fill(x, h - low, x + 3, h, 0xFF050309);
        }
    }

    private static void dread(GuiGraphics g, int w, int h, float age, boolean longing, boolean calm) {
        if (age < 24) {
            double beat = Math.pow(Math.max(0, Math.sin(age * Math.PI / 5)), 3);
            g.fill(0, 0, w, h, argb(0x000000, Math.min(1, age / 20) * (0.8 + 0.2 * beat)));
            edges(g, w, h, 0x500010, (float) (0.6 * beat));
            return;
        }
        float fade = 1 - (age - 24) / 106;
        if (longing) {
            // a warm window, a long way off
            g.fill(0, 0, w, h, argb(0xFFA840, 0.34 * fade));
            edges(g, w, h, 0xFFD890, 0.5f * fade);
            for (int i = 0; i < 14; i++) {
                int x = (int) (w * Sculpt.chance(i, 1)), y = (int) (h - (age * (0.4 + Sculpt.chance(i, 2)) + h * Sculpt.chance(i, 3)) % h);
                g.fill(x, y, x + 2, y + 2, argb(0xFFF0C0, 0.8 * fade));
            }
        } else {
            double sick = calm ? 0.3 : 0.3 + 0.25 * Math.sin(age * 0.7);
            g.fill(0, 0, w, h, argb(0x5A7A18, sick * fade));
            edges(g, w, h, 0x300030, 0.95f * fade);
            // an eye the size of everything
            for (int i = 0; i < 9 && age < 60; i++) {
                double t = i / 8.0 * 2 - 1;
                int half = (int) (Math.sqrt(1 - t * t) * w * 0.3), y = (int) (h / 2.0 + t * h * 0.16);
                g.fill(w / 2 - half, y - h / 48, w / 2 + half, y + h / 48, argb(0xE8E0B0, 0.3 * (1 - (age - 24) / 36)));
            }
            if (age < 60) g.fill(w / 2 - 3, h / 2 - h / 5, w / 2 + 3, h / 2 + h / 5, argb(0x000000, 1 - (age - 24) / 36));
        }
    }
}
