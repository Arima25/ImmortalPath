package com.immortalpath;

import static com.immortalpath.BrightColdDimension.RIM;
import static com.immortalpath.Sculpt.chance;
import static com.immortalpath.Sculpt.shade;
import static com.immortalpath.Sculpt.v;

import com.immortalpath.BrightColdClient.Air;
import com.immortalpath.BrightColdDimension.Ground;
import com.immortalpath.BrightColdDimension.Island;
import com.immortalpath.BrightColdDimension.Kind;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.shaders.FogShape;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * The realm past the loaded chunks: its land, dragons and broken islands as one coarse mesh, read from the same functions
 * the generator uses. It is made on another thread whenever the traveller has moved or chunks have come and gone, and
 * leaves out whatever the world itself already shows.
 */
class BrightColdVista {
    /** Cell size, and how far out cells of that size go. */
    private static final int[][] BANDS = {{8, 352}, {16, 832}, {32, 2240}};
    private static final int MOVED = 32;
    private static final Vec3 SUN = v(0.45, 0.8, 0.35).normalize();

    private record Made(MeshData mesh, ByteBufferBuilder memory, int x, int z) {}

    private static VertexBuffer buffer;
    private static int middleX, middleZ;
    private static long shown = -1;
    private static CompletableFuture<Made> work;
    /** Used by one worker at a time: heights and colours already worked out. */
    private static final Map<Long, float[]> KNOWN = new HashMap<>();

    static void clear() {
        if (buffer != null) {
            buffer.close();
            buffer = null;
        }
        shown = -1;
        if (work != null && work.isDone()) {
            Made made = work.join();
            if (made != null) {
                made.mesh.close();
                made.memory.close();
            }
            work = null;
        }
    }

    /** Called now and then: takes in a finished mesh, and starts another if this one no longer fits. */
    static void keep(ClientLevel level, Vec3 eye) {
        if (work != null) {
            if (!work.isDone()) return;
            Made made = work.join();
            work = null;
            if (made != null) {
                if (buffer == null) buffer = new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
                buffer.bind();
                buffer.upload(made.mesh);
                VertexBuffer.unbind();
                made.memory.close();
                middleX = made.x;
                middleZ = made.z;
            }
        }
        int x = Math.round((float) eye.x / MOVED) * MOVED, z = Math.round((float) eye.z / MOVED) * MOVED;
        int reach = Minecraft.getInstance().options.getEffectiveRenderDistance(), cx = Mth.floor(eye.x) >> 4, cz = Mth.floor(eye.z) >> 4;
        Set<Long> loaded = new HashSet<>();
        long mark = x * 31L + z * 7919L;
        for (int i = -reach; i <= reach; i++) {
            for (int j = -reach; j <= reach; j++) {
                if (i * i + j * j > reach * reach || !level.getChunkSource().hasChunk(cx + i, cz + j)) continue;
                long key = ChunkPos.asLong(cx + i, cz + j);
                loaded.add(key);
                mark += key * 0x9E3779B97F4A7C15L;
            }
        }
        if (mark == shown) return;
        shown = mark;
        work = CompletableFuture.supplyAsync(() -> make(x, z, loaded), Util.backgroundExecutor()).exceptionally(e -> {
            com.mojang.logging.LogUtils.getLogger().error("The far view of the Bright Cold Realm could not be made", e);
            return null;
        });
    }

    static void draw(Matrix4f view, Matrix4f projection, Vec3 eye, Air air, double from, double to) {
        if (buffer == null) return;
        float day = (float) air.day(), storm = (float) air.chaos();
        RenderSystem.setShaderColor(Mth.lerp(day, 0.2f, 0.98f) * (1 - storm * 0.35f), Mth.lerp(day, 0.27f, 1) * (1 - storm * 0.45f), Mth.lerp(day, 0.46f, 1), 1);
        RenderSystem.setShaderFogStart((float) from);
        RenderSystem.setShaderFogEnd((float) to);
        RenderSystem.setShaderFogShape(FogShape.CYLINDER);
        // it fades into whatever sky is behind it
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        Matrix4f model = new Matrix4f(view).translate((float) (middleX - eye.x), (float) -eye.y, (float) (middleZ - eye.z));
        buffer.bind();
        buffer.drawWithShader(model, projection, GameRenderer.getRendertypeLightningShader());
        VertexBuffer.unbind();
        RenderSystem.depthMask(false);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.setShaderFogStart(Float.MAX_VALUE);
        RenderSystem.setShaderFogEnd(Float.MAX_VALUE);
    }

    // ---- making it ----

    /** Height and what it is made of: 0 pillars, 1 rift, 2 dragons, 3 ice. */
    private static float[] sample(int x, int z) {
        long key = ChunkPos.asLong(x, z);
        float[] known = KNOWN.get(key);
        if (known == null) {
            Ground ground = new Ground(x, z);
            float kind = ground.rift > 0.5 ? 1 : ground.dragon > 0.5 ? 2 : 0, high = (float) ground.height;
            if (kind == 2 && high < BrightColdDimension.LAKE && high > 0) {
                high = BrightColdDimension.LAKE;
                kind = 3;
            }
            known = new float[]{high, kind};
            KNOWN.put(key, known);
        }
        return known;
    }

    private static int colour(float[] a, Vec3 normal, double flat) {
        int rock = a[1] == 1 ? 0x5E7084 : a[1] == 2 ? 0x687C90 : 0x8FAEAA;
        int snow = a[0] < 80 ? 0xBFD2DE : 0xF4F9FD;
        int base = a[1] == 3 ? 0x9AD0E8 : BrightColdClient.mix(rock, snow, BrightColdDimension.smooth(0.42, 0.78, flat));
        return shade(base, 0.58 + 0.46 * Math.max(0, normal.dot(SUN)));
    }

    private static Made make(int x, int z, Set<Long> loaded) {
        if (KNOWN.size() > 300000) KNOWN.clear();
        ByteBufferBuilder memory = new ByteBufferBuilder(1 << 21);
        BufferBuilder b = new BufferBuilder(memory, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        int inner = 0;
        for (int[] band : BANDS) {
            land(b, x, z, band[0], inner, band[1], loaded);
            inner = band[1];
        }
        for (var dragon : BrightColdLandmarks.DRAGONS) dragon(b, x, z, dragon, loaded);
        for (Island island : BrightColdDimension.islands(x, z, 2100)) island(b, x, z, island, loaded);
        MeshData mesh = b.build();
        if (mesh == null) {
            memory.close();
            return null;
        }
        return new Made(mesh, memory, x, z);
    }

    private static boolean shown(Set<Long> loaded, double x, double z) {
        return loaded.contains(ChunkPos.asLong(Mth.floor(x) >> 4, Mth.floor(z) >> 4));
    }

    private static void land(BufferBuilder b, int mx, int mz, int cell, int inner, int outer, Set<Long> loaded) {
        for (int x = mx - outer; x < mx + outer; x += cell) {
            for (int z = mz - outer; z < mz + outer; z += cell) {
                int far = Math.max(Math.abs(x + cell / 2 - mx), Math.abs(z + cell / 2 - mz));
                // one row runs in under the finer cells, so that no gap opens between
                if (far < inner - cell) continue;
                double sink = far < inner ? 3 : 0;
                if (Math.hypot(x, z) > RIM + 90) continue;
                if (cell <= 16 ? shown(loaded, x, z) : shown(loaded, x, z) && shown(loaded, x + 16, z) && shown(loaded, x, z + 16) && shown(loaded, x + 16, z + 16)) continue;
                float[] p = sample(x, z), q = sample(x + cell, z), r = sample(x + cell, z + cell), s = sample(x, z + cell);
                if (p[0] < -900 || q[0] < -900 || r[0] < -900 || s[0] < -900) {
                    cliff(b, mx, mz, x, z, cell, p, q, r, s);
                    continue;
                }
                Vec3 normal = v(-(q[0] + r[0] - p[0] - s[0]) / (2.0 * cell), 1, -(r[0] + s[0] - p[0] - q[0]) / (2.0 * cell)).normalize();
                // a cell bent like a saddle slopes nowhere on the whole, and is steep all the same
                double span = Math.max(Math.max(p[0], q[0]), Math.max(r[0], s[0])) - Math.min(Math.min(p[0], q[0]), Math.min(r[0], s[0]));
                double flat = Math.min(normal.y, cell / Math.hypot(cell, span));
                int dx = x - mx, dz = z - mz;
                put(b, dx, p[0] + 1 - sink, dz, colour(p, normal, flat));
                put(b, dx, s[0] + 1 - sink, dz + cell, colour(s, normal, flat));
                put(b, dx + cell, r[0] + 1 - sink, dz + cell, colour(r, normal, flat));
                put(b, dx + cell, q[0] + 1 - sink, dz, colour(q, normal, flat));
            }
        }
    }

    /** Where the land ends: a torn edge going down into the storm. */
    private static void cliff(BufferBuilder b, int mx, int mz, int x, int z, int cell, float[]... corners) {
        float high = -999;
        for (float[] corner : corners) high = Math.max(high, corner[0]);
        if (high < -900) return;
        int[][] at = {{0, 0}, {cell, 0}, {cell, cell}, {0, cell}};
        for (int i = 0; i < 4; i++) {
            put(b, x - mx + at[i][0], corners[i][0] < -900 ? 40 : corners[i][0] + 1, z - mz + at[i][1], corners[i][0] < -900 ? 0x2A2A44 : 0x5C6C84);
        }
    }

    private static void put(BufferBuilder b, double x, double y, double z, int rgb) {
        b.addVertex((float) x, (float) y, (float) z).setColor(0xFF000000 | rgb);
    }

    private static void face(BufferBuilder b, Vec3 p, Vec3 q, Vec3 r, Vec3 s, int rgb) {
        Vec3 normal = r.subtract(p).cross(s.subtract(q)).normalize();
        int lit = shade(rgb, 0.6 + 0.42 * Math.abs(normal.dot(SUN)));
        put(b, p.x, p.y, p.z, lit);
        put(b, q.x, q.y, q.z, lit);
        put(b, r.x, r.y, r.z, lit);
        put(b, s.x, s.y, s.z, lit);
    }

    private static void dragon(BufferBuilder b, int mx, int mz, BrightColdLandmarks.Dragon dragon, Set<Long> loaded) {
        Vec3[] last = null;
        for (double along = 0; along < dragon.length(); along += 7) {
            double[] at = dragon.point(along), next = dragon.point(along + 1);
            Vec3 here = v(at[0] - mx, at[1], at[2] - mz), way = v(next[0] - at[0], next[1] - at[1], next[2] - at[2]).normalize();
            Vec3 side = way.cross(v(0, 1, 0)).normalize(), up = side.cross(way);
            Vec3[] ring = Sculpt.ring(here, side, up, dragon.girth(along), dragon.girth(along), 7, Math.PI / 14);
            boolean hidden = shown(loaded, at[0], at[2]) || here.horizontalDistance() > 2300;
            if (last != null && !hidden) {
                for (int i = 0; i < 7; i++) face(b, last[i], last[(i + 1) % 7], ring[(i + 1) % 7], ring[i], i == 1 || i == 2 ? 0xF0F6FA : 0x8C9CA8);
                Vec3 root = here.add(up.scale(dragon.girth(along) * 0.8)), back = root.subtract(way.scale(8));
                Vec3 tip = root.add(up.scale(dragon.girth(along) + 2)).add(way.scale(5));
                if ((int) (along / 7) % 3 == 0) face(b, back, root, tip, tip, 0xD8DEDC);
            }
            last = ring;
        }
    }

    private static void island(BufferBuilder b, int mx, int mz, Island island, Set<Long> loaded) {
        if (shown(loaded, island.x(), island.z())) return;
        Vec3 at = v(island.x() - mx, island.y(), island.z() - mz);
        double far = at.horizontalDistance(), r = island.radius();
        if (far > (island.kind() == Kind.SHARD ? 1000 : 2300)) return;
        int sides = 7, dark = island.kind() == Kind.JADE ? 0x8FB0AA : island.kind() == Kind.MIRROR ? 0x9CC4D8 : 0x2C2A3E;
        int top = island.kind() == Kind.BROKEN ? 0x5A5F7C : island.kind() == Kind.SHARD ? 0x3A3654 : 0xEAF4FA;
        Vec3[] ring = new Vec3[sides];
        for (int i = 0; i < sides; i++) {
            double a = i * Math.PI * 2 / sides, out = r * (0.8 + 0.35 * chance(island.seed(), i)), dx = Math.cos(a) * out, dz = Math.sin(a) * out;
            ring[i] = at.add(dx, island.kind() == Kind.SHARD ? 0 : island.tiltX() * dx + island.tiltZ() * dz, dz);
        }
        double high = island.kind() == Kind.SHARD ? r * 4.4 : island.kind() == Kind.BROKEN ? 4 + 14 * chance(island.seed(), 9) : 1;
        double low = r * (island.kind() == Kind.SHARD ? 4.4 : island.kind() == Kind.MIRROR ? 0.85 : 1.25);
        Vec3 head = at.add(island.kind() == Kind.SHARD ? island.tiltX() * high : r * 0.2, high, island.kind() == Kind.SHARD ? island.tiltZ() * high : 0);
        Vec3 foot = at.subtract(island.kind() == Kind.SHARD ? island.tiltX() * low : 0, low, island.kind() == Kind.SHARD ? island.tiltZ() * low : 0);
        for (int i = 0; i < sides; i++) {
            Vec3 p = ring[i], q = ring[(i + 1) % sides];
            face(b, p, q, head, head, top);
            face(b, q, p, foot, foot, dark);
        }
    }
}
