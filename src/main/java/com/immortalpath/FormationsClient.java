package com.immortalpath;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;

/**
 * Ley lines between the flags, a turning eight-trigram sigil at the heart, mist for the illusion array and the
 * sword arcs. An array is drawn from its core's own data, so it vanishes with the core.
 */
class FormationsClient {
    private static final int MOST_ARCS = 24, ARC_LIFE = 8;

    private static final class Cut {
        final Vec3 from, to;
        final int color;
        int age;

        Cut(Vec3 from, Vec3 to, int color) {
            this.from = from;
            this.to = to;
            this.color = color;
        }
    }

    private static final List<Cut> ARCS = new ArrayList<>();
    private static ClientLevel world;

    static void register(IEventBus modBus) {
        modBus.addListener((EntityRenderersEvent.RegisterRenderers event) ->
                event.registerBlockEntityRenderer(Formations.ENTITY.get(), context -> new Renderer()));
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != world) {
                ARCS.clear();
                world = mc.level;
            }
            if (!mc.isPaused()) ARCS.removeIf(cut -> ++cut.age > ARC_LIFE);
        });
        NeoForge.EVENT_BUS.addListener(FormationsClient::renderArcs);
    }

    static void arc(Formations.Arc arc) {
        if (ARCS.size() >= MOST_ARCS) ARCS.remove(0);
        ARCS.add(new Cut(arc.from(), arc.to(), arc.color()));
        world = Minecraft.getInstance().level;
    }

    private static class Renderer implements BlockEntityRenderer<Formations.Core> {
        @Override
        public void render(Formations.Core core, float partial, PoseStack pose, MultiBufferSource buffers, int light,
                           int overlay) {
            if (core.getLevel() == null) return;
            int power = core.getBlockState().getValue(QiSignal.POWER);
            if (power > 0) {
                VertexConsumer lines = buffers.getBuffer(RenderType.lightning());
                Vec3 from = new Vec3(0.5, 1.05, 0.5);
                for (BlockPos peer : core.links) {
                    if (peer.compareTo(core.getBlockPos()) <= 0) continue;
                    Vec3 to = from.add(Vec3.atLowerCornerOf(peer.subtract(core.getBlockPos())));
                    beam(lines, pose.last().pose(), from, to, 0.025, 0x55f5ff, 40 + power * 10);
                }
            }
            if (core.type == null || core.pressure == 0 || !core.shown) return;
            float time = core.getLevel().getGameTime() + partial;
            // a starved array stutters before it goes dark
            if (core.fuel < 200 && Mth.sin(time * 2.3f) + Mth.sin(time * 0.7f) < 0) return;
            BlockPos at = core.getBlockPos();
            Matrix4f m = pose.last().pose();
            Vec3 base = Vec3.atLowerCornerOf(at);
            int color = core.type.color;
            float pulse = 0.8f + 0.2f * Mth.sin(time * 0.12f);

            VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
            List<Vec3> tops = new ArrayList<>();
            for (BlockPos pos : core.members) tops.add(Vec3.atBottomCenterOf(pos).add(0, 1.15, 0).subtract(base));
            int n = tops.size();
            for (int i = 0; i < n; i++) {
                beam(glow, m, tops.get(i), tops.get((i + 1) % n), 0.05, color, (int) (170 * pulse));
                // five flags draw the star as well as the ring
                if (n == 5) beam(glow, m, tops.get(i), tops.get((i + 2) % n), 0.03, color, (int) (110 * pulse));
                beam(glow, m, tops.get(i).add(0, -1.1, 0), tops.get(i).add(0, 1.4, 0), 0.09, color, 60);
            }
            sigil(glow, m, core.center.subtract(base).add(0, 0.06, 0), Math.min(6, core.reach() * 0.55f), time,
                    color, (int) (150 * pulse));

            if (core.type == Formations.Type.ILLUSION) {
                mist(buffers.getBuffer(RenderType.debugQuads()), m, core.center.subtract(base), core.reach(), time);
            }
        }

        @Override
        public boolean shouldRenderOffScreen(Formations.Core core) {
            return true;
        }

        @Override
        public int getViewDistance() {
            return 96;
        }

        @Override
        public AABB getRenderBoundingBox(Formations.Core core) {
            return new AABB(core.getBlockPos()).inflate(Formations.SPAN * 2);
        }
    }

    /** Two rings, eight trigrams turning one way and a diamond heart turning the other. */
    private static void sigil(VertexConsumer b, Matrix4f m, Vec3 c, float r, float time, int color, int alpha) {
        ring(b, m, c, r, 0.08, color, alpha);
        ring(b, m, c, r * 0.55f, 0.05, color, alpha);
        double turn = time * 0.015;
        for (int i = 0; i < 8; i++) {
            double a = turn + i * Math.PI / 4;
            Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a)), side = new Vec3(-out.z, 0, out.x);
            for (int line = 0; line < 3; line++) {
                Vec3 mid = c.add(out.scale(r * (0.68 + line * 0.09)));
                double half = r * 0.11;
                // broken and unbroken lines, so that no two trigrams read alike
                if ((i >> line & 1) == 0) {
                    beam(b, m, mid.add(side.scale(half)), mid.subtract(side.scale(half)), 0.04, color, alpha);
                } else {
                    beam(b, m, mid.add(side.scale(half)), mid.add(side.scale(half * 0.25)), 0.04, color, alpha);
                    beam(b, m, mid.subtract(side.scale(half)), mid.subtract(side.scale(half * 0.25)), 0.04, color, alpha);
                }
            }
        }
        Vec3[] heart = new Vec3[4];
        for (int i = 0; i < 4; i++) {
            double a = -turn * 2.5 + i * Math.PI / 2;
            heart[i] = c.add(Math.cos(a) * r * 0.35, 0.02, Math.sin(a) * r * 0.35);
        }
        for (int i = 0; i < 4; i++) beam(b, m, heart[i], heart[(i + 1) % 4], 0.05, color, alpha);
    }

    private static void ring(VertexConsumer b, Matrix4f m, Vec3 c, float r, double width, int color, int alpha) {
        Vec3 last = c.add(r, 0, 0);
        for (int i = 1; i <= 48; i++) {
            double a = i * Math.PI / 24;
            Vec3 next = c.add(Math.cos(a) * r, 0, Math.sin(a) * r);
            beam(b, m, last, next, width, color, alpha);
            last = next;
        }
    }

    private static void mist(VertexConsumer b, Matrix4f m, Vec3 c, float r, float time) {
        for (int layer = 0; layer < 3; layer++) {
            float at = r * (1 - layer * 0.06f);
            for (int i = 0; i < 40; i++) {
                double a = i * Math.PI / 20 + time * 0.004 * (layer - 1), next = a + Math.PI / 20;
                double low = 0.1 + layer * 0.3, high = 1.8 + layer * 0.5 + 0.5 * Math.sin(a * 5 + time * 0.05);
                quad(b, m, c.add(Math.cos(a) * at, low, Math.sin(a) * at), c.add(Math.cos(next) * at, low, Math.sin(next) * at),
                        c.add(Math.cos(next) * at, high, Math.sin(next) * at), c.add(Math.cos(a) * at, high, Math.sin(a) * at),
                        0xeefff6, 26);
            }
        }
    }

    /** A square-sectioned rod of light, seen alike from any side. */
    private static void beam(VertexConsumer b, Matrix4f m, Vec3 from, Vec3 to, double width, int color, int alpha) {
        Vec3 way = to.subtract(from);
        if (way.lengthSqr() < 1.0E-6) return;
        Vec3 side = way.cross(Math.abs(way.y) > way.length() * 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0))
                .normalize().scale(width);
        Vec3 up = way.cross(side).normalize().scale(width);
        for (Vec3 half : new Vec3[]{side, up}) {
            Vec3 p = from.add(half), q = to.add(half), r = to.subtract(half), s = from.subtract(half);
            quad(b, m, p, q, r, s, color, alpha);
            quad(b, m, s, r, q, p, color, alpha);
        }
    }

    private static void quad(VertexConsumer b, Matrix4f m, Vec3 p, Vec3 q, Vec3 r, Vec3 s, int rgb, int alpha) {
        for (Vec3 at : new Vec3[]{p, q, r, s}) {
            b.addVertex(m, (float) at.x, (float) at.y, (float) at.z)
                    .setColor(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, Mth.clamp(alpha, 0, 255));
        }
    }

    private static void renderArcs(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || ARCS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        Vec3 camera = event.getCamera().getPosition();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        var buffers = mc.renderBuffers().bufferSource();
        VertexConsumer b = buffers.getBuffer(RenderType.lightning());
        Matrix4f m = new Matrix4f(event.getPoseStack().last().pose());
        for (Cut cut : ARCS) {
            float t = (cut.age + partial) / ARC_LIFE;
            Vec3 from = cut.from.subtract(camera), way = cut.to.subtract(cut.from);
            Vec3 bow = way.cross(new Vec3(0, 1, 0)).normalize();
            float head = Math.min(1, t * 2), tail = Math.max(0, t * 2 - 1);
            Vec3 last = null;
            for (int i = 0; i <= 10; i++) {
                float s = Mth.lerp(i / 10f, tail, head);
                Vec3 point = from.add(way.scale(s)).add(bow.scale(Math.sin(s * Math.PI) * 0.7));
                if (last != null) {
                    double width = 0.02 + 0.14 * Math.sin(i / 10.0 * Math.PI);
                    beam(b, m, last, point, width * 2, cut.color, 70);
                    beam(b, m, last, point, width * 0.6, 0xffffff, 220);
                }
                last = point;
            }
        }
        buffers.endBatch(RenderType.lightning());
    }
}
