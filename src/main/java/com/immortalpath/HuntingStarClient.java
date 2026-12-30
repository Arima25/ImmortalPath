package com.immortalpath;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;

/** The Hunting Star as it is seen: a burst at the string, a comet's tail, and a star where it strikes. */
class HuntingStarClient {
    private static final int MOST = 8, TAIL = 14, MUZZLE = 12, BURST = 16;
    private static final int WHITE = 0xffffff, GOLD = 0xffd87a, SKY = 0x8fd8ff;

    private static final class Shot {
        final HuntingStar.Loosed loosed;
        final List<Vec3> tail = new ArrayList<>();
        int age;

        Shot(HuntingStar.Loosed loosed) {
            this.loosed = loosed;
            tail.add(new Vec3(loosed.x(), loosed.y(), loosed.z()));
        }
    }

    private static final class Burst {
        final Vec3 at;
        int age;

        Burst(Vec3 at) {
            this.at = at;
        }
    }

    private static final List<Shot> SHOTS = new ArrayList<>();
    private static final List<Burst> BURSTS = new ArrayList<>();
    private static ClientLevel world;

    static void loosed(HuntingStar.Loosed payload) {
        world = Minecraft.getInstance().level;
        if (SHOTS.size() >= MOST) SHOTS.remove(0);
        SHOTS.add(new Shot(payload));
    }

    static void struck(HuntingStar.Struck payload) {
        world = Minecraft.getInstance().level;
        if (BURSTS.size() >= MOST) BURSTS.remove(0);
        BURSTS.add(new Burst(new Vec3(payload.x(), payload.y(), payload.z())));
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tick());
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> clear());
        NeoForge.EVENT_BUS.addListener(HuntingStarClient::render);
    }

    private static void clear() {
        SHOTS.clear();
        BURSTS.clear();
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused()) return;
        if (mc.level != world) clear();
        world = mc.level;
        if (mc.level == null) return;
        SHOTS.removeIf(shot -> {
            shot.age++;
            Entity arrow = mc.level.getEntity(shot.loosed.arrow());
            Vec3 last = shot.tail.isEmpty() ? null : shot.tail.get(shot.tail.size() - 1);
            boolean flying = shot.age < 100 && arrow != null && arrow.isAlive()
                    && (last == null || arrow.position().distanceToSqr(last) > 0.04);
            if (flying) {
                shot.tail.add(arrow.position());
                if (shot.tail.size() > TAIL) shot.tail.remove(0);
            } else if (!shot.tail.isEmpty() && shot.age > 2) {
                // stopped or gone: the tail burns up behind it
                shot.tail.remove(0);
                if (!shot.tail.isEmpty()) shot.tail.remove(0);
            }
            return shot.age > MUZZLE && shot.tail.isEmpty();
        });
        BURSTS.removeIf(burst -> ++burst.age > BURST);
    }

    // ---- drawing ----

    private static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER || SHOTS.isEmpty() && BURSTS.isEmpty()) return;
        Camera eye = event.getCamera();
        Vec3 camera = eye.getPosition();
        Vec3 right = new Vec3(eye.getLeftVector()).scale(-1), up = new Vec3(eye.getUpVector());
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        float flash = Minecraft.getInstance().options.hideLightningFlash().get() ? 0.4f : 1;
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
        BufferBuilder quads = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (Shot shot : SHOTS) {
            HuntingStar.Loosed l = shot.loosed;
            tail(quads, matrix, shot.tail, camera);
            if (!shot.tail.isEmpty()) {
                Vec3 head = shot.tail.get(shot.tail.size() - 1).subtract(camera);
                star(quads, matrix, head, right, up, 0.9, (shot.age + partial) * 0.4, GOLD, 220);
            }
            float t = (shot.age + partial) / MUZZLE;
            if (t < 1) {
                Vec3 way = new Vec3(l.dx(), l.dy(), l.dz());
                Vec3 mouth = new Vec3(l.x(), l.y(), l.z()).add(way.scale(2.2)).subtract(camera);
                Vec3 side = way.cross(Math.abs(way.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
                Vec3 over = way.cross(side).normalize();
                int fade = (int) (230 * (1 - t) * flash);
                // two rings thrown open around the flight, the second trailing the first
                ring(quads, matrix, mouth, side, over, 0.3 + t * 1.7, 0.12, GOLD, fade);
                ring(quads, matrix, mouth.add(way.scale(1.2)), side, over, 0.2 + t * 1.1, 0.07, SKY, fade);
                star(quads, matrix, mouth, right, up, 2.4 * (1 - t * 0.6), t * 0.8, WHITE, fade);
                star(quads, matrix, mouth, right, up, 1.4 * (1 - t * 0.5), Math.PI / 4 - t, GOLD, fade);
            }
        }
        for (Burst burst : BURSTS) {
            float t = Math.min(1, (burst.age + partial) / BURST);
            Vec3 at = burst.at.subtract(camera);
            int fade = (int) (240 * (1 - t) * flash);
            double reach = 0.5 + Math.sqrt(t) * 2.5;
            star(quads, matrix, at, right, up, reach * 1.3, t * 0.7, WHITE, fade);
            star(quads, matrix, at, right, up, reach, Math.PI / 4 - t * 0.7, GOLD, fade);
            ring(quads, matrix, at, new Vec3(1, 0, 0), new Vec3(0, 0, 1), reach, 0.2, GOLD, fade);
            ring(quads, matrix, at, right, up, reach * 0.6, 0.12, SKY, fade);
        }
        MeshData mesh = quads.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        stack.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    private static void vertex(BufferBuilder b, Matrix4f m, Vec3 at, int rgb, int alpha) {
        b.addVertex(m, (float) at.x, (float) at.y, (float) at.z)
                .setColor(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, Mth.clamp(alpha, 0, 255));
    }

    /** A four-pointed star facing the eye: four long thin spikes. */
    private static void star(BufferBuilder b, Matrix4f m, Vec3 at, Vec3 right, Vec3 up, double size, double turn,
            int rgb, int alpha) {
        for (int i = 0; i < 4; i++) {
            double a = turn + i * Math.PI / 2;
            Vec3 out = right.scale(Math.cos(a)).add(up.scale(Math.sin(a)));
            Vec3 across = right.scale(-Math.sin(a)).add(up.scale(Math.cos(a))).scale(size * 0.13);
            vertex(b, m, at, rgb, alpha);
            vertex(b, m, at.add(across).add(out.scale(size * 0.13)), rgb, alpha);
            vertex(b, m, at.add(out.scale(size)), rgb, 0);
            vertex(b, m, at.subtract(across).add(out.scale(size * 0.13)), rgb, alpha);
        }
    }

    private static void ring(BufferBuilder b, Matrix4f m, Vec3 at, Vec3 x, Vec3 y, double radius, double width, int rgb,
            int alpha) {
        for (int i = 0; i < 24; i++) {
            double a = i * Math.PI / 12, c = (i + 1) * Math.PI / 12;
            Vec3 first = x.scale(Math.cos(a)).add(y.scale(Math.sin(a)));
            Vec3 next = x.scale(Math.cos(c)).add(y.scale(Math.sin(c)));
            vertex(b, m, at.add(first.scale(radius - width)), rgb, alpha);
            vertex(b, m, at.add(first.scale(radius + width)), rgb, alpha);
            vertex(b, m, at.add(next.scale(radius + width)), rgb, alpha);
            vertex(b, m, at.add(next.scale(radius - width)), rgb, alpha);
        }
    }

    /** A wide gold glow with a white core, both thinning to nothing at the far end. */
    private static void tail(BufferBuilder b, Matrix4f m, List<Vec3> points, Vec3 camera) {
        for (int i = 1; i < points.size(); i++) {
            Vec3 from = points.get(i - 1).subtract(camera), to = points.get(i).subtract(camera);
            Vec3 side = to.subtract(from).cross(from).normalize();
            double near = (i - 1) / (double) (points.size() - 1), far = i / (double) (points.size() - 1);
            strip(b, m, from, to, side.scale(0.4 * near), side.scale(0.4 * far), GOLD, (int) (130 * near), (int) (130 * far));
            strip(b, m, from, to, side.scale(0.13 * near), side.scale(0.13 * far), WHITE, (int) (240 * near),
                    (int) (240 * far));
        }
    }

    private static void strip(BufferBuilder b, Matrix4f m, Vec3 from, Vec3 to, Vec3 narrow, Vec3 wide, int rgb,
            int before, int after) {
        vertex(b, m, from.subtract(narrow), rgb, before);
        vertex(b, m, from.add(narrow), rgb, before);
        vertex(b, m, to.add(wide), rgb, after);
        vertex(b, m, to.subtract(wide), rgb, after);
    }
}
