package com.immortalpath;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

/**
 * The pulse as seen: a pale wave opening outward, then for four seconds the outlines of what is hostile, a mark
 * over each (amber when it stands above you) and jade glints where something worth taking lies.
 */
class SpiritualSenseClient {
    private static final KeyMapping KEY = new KeyMapping("key.immortalpath.sense",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Y, "key.categories.immortalpath");

    private static final int SPREAD = 24, HELD = 80, GLOWING = 6, AROUND = 40;

    private static SpiritualSense.Result found;
    private static final int[] ELEMENT_COLORS = {0xffffff, 0xffeea0, 0x77fc82, 0x49dfff, 0xff6330, 0xce8148};
    private static ClientLevel world;
    private static Vec3 origin;
    private static int age, duration;
    /** Entities this pulse lit, and so must put out; true where the foe stands above. */
    private static final Map<Integer, SpiritualSense.Foe> LIT = new HashMap<>();

    static void register(IEventBus modBus) {
        modBus.addListener((RegisterKeyMappingsEvent event) -> event.register(KEY));
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tick());
        NeoForge.EVENT_BUS.addListener(SpiritualSenseClient::render);
    }

    static void pulse(SpiritualSense.Result result) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        putOut();
        found = result;
        world = mc.level;
        origin = mc.player.position().add(0, 1, 0);
        age = 0;
        duration = HELD + (Network.client != null && TeaDao.keen(Network.client.data()) ? 40 : 0);
        result.foes().forEach(foe -> LIT.put(foe.id(), foe));
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        while (KEY.consumeClick()) {
            if (mc.player != null) PacketDistributor.sendToServer(new SpiritualSense.Sense());
        }
        if (found == null) return;
        if (mc.level != world || mc.player == null || !mc.player.isAlive() || age++ > duration) {
            putOut();
            return;
        }
        for (int id : LIT.keySet()) {
            Entity e = mc.level.getEntity(id);
            // the wave has to reach it first
            if (e != null && !LIT.get(id).dread() && e.position().distanceTo(origin) <= radius(age)) e.setSharedFlag(GLOWING, true);
        }
    }

    private static void putOut() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null && level == world) {
            for (int id : LIT.keySet()) {
                Entity e = level.getEntity(id);
                if (e != null && !LIT.get(id).dread()) e.setSharedFlag(GLOWING, false);
            }
        }
        LIT.clear();
        found = null;
    }

    private static float radius(float ticks) {
        float t = Mth.clamp(ticks / SPREAD, 0, 1);
        return found.reach() * (1 - (1 - t) * (1 - t));
    }

    // ---- drawing ----

    private static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER || found == null) return;
        Minecraft mc = Minecraft.getInstance();
        Vec3 camera = event.getCamera().getPosition();
        float time = age + event.getPartialTick().getGameTimeDeltaPartialTick(true);
        var stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        stack.identity();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        Matrix4f matrix = new Matrix4f(event.getModelViewMatrix());

        if (time < SPREAD + 12) {
            RenderSystem.enableDepthTest();
            BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            wave(b, matrix, camera, time);
            draw(b);
        }
        // what was sensed shows through stone and mist
        RenderSystem.disableDepthTest();
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float fade = Mth.clamp((duration - time) / 16f, 0, 1);
        for (BlockPos pos : found.glints()) {
            Vec3 at = Vec3.atCenterOf(pos);
            if (at.distanceTo(origin) > radius(time)) continue;
            float beat = 1 + 0.25f * Mth.sin(time * 0.3f + pos.hashCode());
            var soil = mc.level.getBlockState(pos);
            if (soil.is(SpiritSoil.SOIL.get())) {
                var plant = mc.level.getBlockState(pos.above()).getBlock();
                int index = plant instanceof SpiritHerb herb ? herb.element.ordinal() + 1 : soil.getValue(SpiritSoil.LAST);
                int count = 1 + soil.getValue(SpiritSoil.PURITY) / 2;
                for (int i = 0; i < count; i++) {
                    Vec3 pip = at.add((i - (count - 1) * 0.5) * 0.22, 0.65 + beat * 0.13, 0);
                    gem(b, matrix, camera, pip, 0.075f, ELEMENT_COLORS[index], (int) (240 * fade));
                }
            } else {
                gem(b, matrix, camera, at, 0.22f * beat, GhostBloodTraps.danger(soil) ? 0xff1739 : 0x66e0a0, (int) (190 * fade));
            }
        }
        LIT.forEach((id, foe) -> {
            boolean above = foe.above();
            Entity e = mc.level.getEntity(id);
            if (foe.dread()) {
                if (e != null) dread(b, matrix, camera, e.position().add(0, e.getBbHeight() + 1.2, 0), time, fade);
                return;
            }
            if (e == null || e.position().distanceTo(origin) > radius(time)) return;
            Vec3 at = e.position().add(0, e.getBbHeight() + 0.55 + 0.06 * Math.sin(time * 0.25), 0);
            boolean falseFace = e instanceof GhostBloodEntities.Horror h && h.predator() && (h.kind.person || h.kind==GhostBloodEntities.Kind.STALKER);
            int color = falseFace ? 0xff1739 : above ? (time % 10 < 5 ? 0xff5030 : 0xffb020) : 0xa8f0ff;
            gem(b, matrix, camera, at, above ? 0.24f : 0.16f, color, (int) (230 * fade));
        });
        draw(b);

        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        stack.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    /** An empty builder cannot be built into a mesh, so it is simply dropped. */
    private static void draw(BufferBuilder builder) {
        MeshData mesh = builder.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
    }

    /** A sphere opening from the sender: a faint skin with brighter lines of latitude. */
    private static void wave(BufferBuilder b, Matrix4f m, Vec3 camera, float time) {
        float r = radius(time), fade = Mth.clamp((SPREAD + 12 - time) / 18f, 0, 1);
        int color = found.danger() ? (time % 8 < 4 ? 0xff7040 : 0xffb840) : 0xb8f4ff;
        for (int i = -5; i < 5; i++) {
            double low = i * Math.PI / 10, high = (i + 1) * Math.PI / 10;
            for (int j = 0; j < AROUND; j++) {
                double a = j * Math.PI * 2 / AROUND, next = (j + 1) * Math.PI * 2 / AROUND;
                quad(b, m, camera, on(r, low, a), on(r, low, next), on(r, high, next), on(r, high, a), color, (int) (22 * fade));
                quad(b, m, camera, on(r, low, a), on(r, low, next), on(r, low + 0.02, next), on(r, low + 0.02, a), color,
                        (int) (150 * fade));
            }
        }
    }

    private static Vec3 on(float r, double up, double around) {
        return origin.add(Math.cos(up) * Math.cos(around) * r, Math.sin(up) * r, Math.cos(up) * Math.sin(around) * r);
    }

    /** The mark of one no sense can weigh: pure red, beating, and as large in the eye however far off it is. */
    static void dread(BufferBuilder b, Matrix4f m, Vec3 camera, Vec3 at, float time, float fade) {
        float size = (float) Math.max(0.3, at.distanceTo(camera) * 0.016), beat = (float) Math.pow(0.5 + 0.5 * Math.sin(time * 0.28), 3);
        gem(b, m, camera, at, size * (0.85f + 0.4f * beat), 0xff0000, (int) (255 * fade));
        gem(b, m, camera, at, size * (1.5f + 1.7f * (time * 0.045f % 1)), 0xff0000, (int) (150 * fade * (1 - time * 0.045f % 1)));
    }

    /** A small eight-faced stone, drawn as two crossed diamonds and a flat one. */
    private static void gem(BufferBuilder b, Matrix4f m, Vec3 camera, Vec3 at, float size, int rgb, int alpha) {
        Vec3 up = at.add(0, size * 1.5, 0), down = at.add(0, -size * 1.5, 0);
        Vec3 east = at.add(size, 0, 0), west = at.add(-size, 0, 0), south = at.add(0, 0, size), north = at.add(0, 0, -size);
        quad(b, m, camera, up, east, down, west, rgb, alpha);
        quad(b, m, camera, up, south, down, north, rgb, alpha);
        quad(b, m, camera, east, south, west, north, rgb, alpha / 2);
    }

    private static void quad(BufferBuilder b, Matrix4f m, Vec3 camera, Vec3 p, Vec3 q, Vec3 r, Vec3 s, int rgb, int alpha) {
        for (Vec3 at : new Vec3[]{p, q, r, s}) {
            b.addVertex(m, (float) (at.x - camera.x), (float) (at.y - camera.y), (float) (at.z - camera.z))
                    .setColor(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, Mth.clamp(alpha, 0, 255));
        }
    }
}
