package com.immortalpath;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;

/**
 * Intent Sight as drawn: a blue ribbon behind the player's own weapon and steps, and a line from a gathering foe to
 * where the blow is meant to go. A thin white-cored line can be parried; a thick dark scarlet one cannot.
 */
class IntentClient {
    private static final int MOST_LINES = 8, TRAIL = 24, TRAIL_LIFE = 10;

    private static final class Line {
        final int foe, life;
        final boolean parry;
        final Vec3 aim;
        int age;

        Line(int foe, Vec3 aim, boolean parry, int life) {
            this.foe = foe;
            this.aim = aim;
            this.parry = parry;
            this.life = life;
        }
    }

    /** A slice of the ribbon: its lower and upper edge, and the tick it was laid. */
    private record Slice(Vec3 low, Vec3 high, int born, boolean step) {}

    private static final List<Line> LINES = new ArrayList<>();
    private static final Deque<Slice> RIBBON = new ArrayDeque<>();
    private static ClientLevel world;
    private static int age, rung = -100;

    static boolean on() {
        return Loadout.get().intentSight();
    }

    static void warn(Intent.Warn warn) {
        ClientLevel level = Minecraft.getInstance().level;
        Entity target = level == null ? null : level.getEntity(warn.target());
        if (target == null || !on()) return;
        LINES.removeIf(line -> line.foe == warn.foe());
        if (LINES.size() >= MOST_LINES) LINES.remove(0);
        // where the foe means to strike: fixed at the moment of intent, so stepping off it is visible
        LINES.add(new Line(warn.foe(), target.position().add(0, target.getBbHeight() * 0.6, 0), warn.parry(), warn.ticks()));
        world = level;
        // only what cannot be parried rings, and one chime serves a crowd
        if (!warn.parry() && age - rung >= ImmortalSounds.INTENT.gap) {
            rung = age;
            Entity foe = level.getEntity(warn.foe());
            if (foe == null) foe = target;
            // near enough to be heard however far off the foe is
            Vec3 ear = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            Vec3 to = foe.getEyePosition().subtract(ear);
            Vec3 at = ear.add(to.lengthSqr() < 9 ? to : to.normalize().scale(3));
            level.playLocalSound(at.x, at.y, at.z, ImmortalSounds.INTENT.get(), SoundSource.HOSTILE, 1,
                    ImmortalSounds.INTENT.pitch(level), false);
        }
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tick());
        NeoForge.EVENT_BUS.addListener(IntentClient::render);
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused()) return;
        if (mc.level != world) {
            LINES.clear();
            RIBBON.clear();
            world = mc.level;
        }
        age++;
        LINES.removeIf(line -> ++line.age > line.life);
        RIBBON.removeIf(slice -> age - slice.born > TRAIL_LIFE);
        LocalPlayer player = mc.player;
        if (player == null || Network.client == null || !on() || !Intent.sees(Network.client.data())) return;
        double speed = player.position().subtract(player.xo, player.yo, player.zo).horizontalDistance();
        if (speed > 0.7) {
            lay(new Slice(player.position().add(0, 0.5, 0), player.position().add(0, 1.3, 0), age, true));
        }
        float swing = player.getAttackAnim(1);
        if (player.swinging && swing > 0) {
            // the blade's path, taken as an arc across the front from the sword arm
            for (int i = 0; i < 2; i++) {
                float s = Math.max(0, swing - (1 - i) * 0.08f);
                double turn = player.getYRot() + Mth.lerp(s, 70, -70);
                Vec3 out = Vec3.directionFromRotation(Mth.lerp(s, -35, 30), (float) turn);
                Vec3 hand = player.position().add(0, player.getEyeHeight() - 0.35, 0);
                lay(new Slice(hand.add(out.scale(1.1)), hand.add(out.scale(2.1)), age, false));
            }
        }
    }

    private static void lay(Slice slice) {
        if (RIBBON.size() >= TRAIL) RIBBON.removeFirst();
        RIBBON.addLast(slice);
    }

    // ---- drawing ----

    private static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.options.hideGui || !on()) return;
        Entity dread = Network.client != null && Intent.sees(Network.client.data()) ? NirvanaBossClient.near(mc.player.position()) : null;
        if (LINES.isEmpty() && RIBBON.size() < 2 && dread == null) return;
        Vec3 camera = event.getCamera().getPosition();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        var stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        stack.identity();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.enableDepthTest();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        Matrix4f matrix = new Matrix4f(event.getModelViewMatrix());
        BufferBuilder quads = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        ribbon(quads, matrix, camera);
        // the sharper eye of the Five Energies sees the point of a blow as well as its path
        boolean sharp = Network.client != null
                && (Network.client.data().realm().ordinal() >= RealmTier.FIVE_ENERGIES.ordinal()
                || TeaDao.has(Network.client.data(), TeaDao.Tea.SWORD));
        for (Line line : LINES) intent(quads, matrix, camera, line, partial, sharp);
        MeshData mesh = quads.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
        if (dread != null) {
            // felt through stone and storm, long before it is seen
            RenderSystem.disableDepthTest();
            BufferBuilder mark = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            SpiritualSenseClient.dread(mark, matrix, camera, dread.getPosition(partial).add(0, dread.getBbHeight() + 1.2, 0), age + partial, 0.85f);
            BufferUploader.drawWithShader(mark.buildOrThrow());
            RenderSystem.enableDepthTest();
        }
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        stack.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    private static void ribbon(BufferBuilder b, Matrix4f m, Vec3 camera) {
        Slice last = null;
        for (Slice slice : RIBBON) {
            if (last != null && last.step == slice.step && slice.born - last.born <= 1) {
                int alpha = 190 - (age - slice.born) * 17;
                quad(b, m, camera, last.low, last.high, slice.high, slice.low, 0x2f8fe0, alpha);
                Vec3 edge = slice.high.subtract(slice.low).scale(0.85), before = last.high.subtract(last.low).scale(0.85);
                quad(b, m, camera, last.low.add(before), last.high, slice.high, slice.low.add(edge), 0xc8f0ff, alpha + 40);
            }
            last = slice;
        }
    }

    private static void intent(BufferBuilder b, Matrix4f m, Vec3 camera, Line line, float partial, boolean sharp) {
        ClientLevel level = Minecraft.getInstance().level;
        Entity foe = level.getEntity(line.foe);
        int intentColor = foe instanceof BeastStarEntities.Beast beast && beast.kind == BeastStarEntities.Kind.DRAKE
                ? 0xffe699 : line.parry ? 0xfff4f4 : 0xc00018;
        if (foe == null || !foe.isAlive()) return;
        Vec3 from = foe.getPosition(partial).add(0, foe.getBbHeight() * 0.62, 0);
        Vec3 way = line.aim.subtract(from);
        if (NirvanaBossClient.slaughter(camera)) {
            // under the slaughter aura no line holds still
            double t = age + partial, wide = Math.min(3, way.length() * 0.09);
            way = way.add(Math.sin(t * 2.9 + line.foe) * wide, Math.sin(t * 3.7) * wide * 0.7, Math.cos(t * 2.3) * wide);
        }
        // it stops short of what it is aimed at, so that it never fills the eyes of the one reading it
        double length = way.length() - 1.6;
        if (length < 0.4) return;
        way = way.normalize().scale(length);
        // it shoots out in the first few ticks, then holds, then thins away
        float grown = Math.min(1, (line.age + partial) / 4f);
        int alpha = (int) (235 * Math.min(1, (line.life - line.age - partial) / 4f + 0.2f));
        Vec3 to = from.add(way.scale(grown));
        Vec3 side = way.cross(camera.subtract(from)).normalize();
        double thick = line.parry ? 0.018 : 0.045;
        strip(b, m, camera, from, to, side.scale(thick * 2.2), line.parry ? 0xc01830 : 0x5a0010, alpha / 2);
        strip(b, m, camera, from, to, side.scale(thick), intentColor, alpha);
        if (sharp && grown >= 1) {
            Vec3 back = way.normalize().scale(-0.35), wing = side.scale(line.parry ? 0.11 : 0.18);
            quad(b, m, camera, to, to.add(back).add(wing), to.add(back.scale(0.5)), to.add(back).subtract(wing),
                    intentColor, alpha);
        }
    }

    private static void strip(BufferBuilder b, Matrix4f m, Vec3 camera, Vec3 from, Vec3 to, Vec3 half, int rgb, int alpha) {
        quad(b, m, camera, from.add(half), to.add(half), to.subtract(half), from.subtract(half), rgb, alpha);
    }

    private static void quad(BufferBuilder b, Matrix4f m, Vec3 camera, Vec3 p, Vec3 q, Vec3 r, Vec3 s, int rgb, int alpha) {
        for (Vec3 at : new Vec3[]{p, q, r, s}) {
            b.addVertex(m, (float) (at.x - camera.x), (float) (at.y - camera.y), (float) (at.z - camera.z))
                    .setColor(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, Mth.clamp(alpha, 0, 255));
        }
    }
}
