package com.immortalpath;

import com.immortalpath.QiCondensation.Breath;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;

/** The breath ring round the crosshair, the key that answers it, and the ring a foundation is built in. */
final class QiCondensationClient {
    private static final int MOST = 8, ENDING = 40, STALE = 240;
    private static final int PURE = 0xFFFFFF, FAIR = 0xBFD8E8, RUSHED = 0x8A6A48;

    private static final class Fx {
        FoundationTrial.Stage stage;
        /** What is drawn follows what is so, a little behind. */
        float steady = 60, before = 60;
        int age, since;

        Fx(FoundationTrial.Stage stage) {
            this.stage = stage;
        }
    }

    private static final Map<Integer, Fx> STAGES = new LinkedHashMap<>();
    private static ClientLevel world;
    /** The breath last answered, how, and when. */
    private static long taken = -1, takenAt;
    private static Breath verdict;
    private static boolean held;

    private QiCondensationClient() {}

    static void stage(FoundationTrial.Stage stage) {
        Fx fx = STAGES.get(stage.owner());
        if (fx == null) {
            if (stage.end() != 0) return;
            if (STAGES.size() >= MOST) STAGES.remove(STAGES.keySet().iterator().next());
            STAGES.put(stage.owner(), fx = new Fx(stage));
        }
        fx.stage = stage;
        fx.since = 0;
        world = Minecraft.getInstance().level;
    }

    static void register(IEventBus modBus) {
        modBus.addListener((RegisterGuiLayersEvent event) -> event.registerAboveAll(
                ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "breath"), QiCondensationClient::ring));
        NeoForge.EVENT_BUS.addListener(QiCondensationClient::input);
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tick());
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> clear());
        NeoForge.EVENT_BUS.addListener(QiCondensationClient::render);
    }

    private static void clear() {
        STAGES.clear();
        taken = -1;
        verdict = null;
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused()) return;
        if (mc.level != world) clear();
        world = mc.level;
        for (Iterator<Fx> it = STAGES.values().iterator(); it.hasNext(); ) {
            Fx fx = it.next();
            fx.age++;
            fx.since++;
            fx.before = fx.steady;
            fx.steady += (fx.stage.steady() - fx.steady) * 0.12f;
            if (fx.since > (fx.stage.end() != 0 ? ENDING : STALE)) it.remove();
        }
    }

    private static boolean trying(LocalPlayer player) {
        Fx fx = STAGES.get(player.getId());
        return fx != null && fx.stage.end() == 0;
    }

    /** Whether the ring is out: always within one's own trial, otherwise only in stillness. */
    private static boolean breathing(LocalPlayer player) {
        if (Network.client == null || !player.isAlive() || player.isSpectator() || player.isPassenger()) return false;
        if (trying(player)) return true;
        Input input = player.input;
        return player.onGround() && input.shiftKeyDown && input.leftImpulse == 0 && input.forwardImpulse == 0
                && QiCondensation.breathing(Network.client.data());
    }

    /** While the ring is out, sneak and jump together are a breath and not a jump. */
    private static void input(MovementInputUpdateEvent event) {
        if (!(event.getEntity() instanceof LocalPlayer player)) return;
        Input input = event.getInput();
        boolean down = input.jumping, fresh = down && !held;
        held = down;
        if (!down || !input.shiftKeyDown || !player.onGround() || !breathing(player)) return;
        input.jumping = false;
        if (fresh) breathe(player);
    }

    private static void breathe(LocalPlayer player) {
        long now = player.level().getGameTime(), cycle = Math.floorDiv(now, QiCondensation.PERIOD);
        Breath breath = QiCondensation.judge(now);
        if (breath == null || cycle == taken) return;
        taken = cycle;
        takenAt = now;
        verdict = breath;
        if (breath == Breath.RUSHED) player.playSound(SoundEvents.FIRE_EXTINGUISH, 0.25f, 0.6f);
        else player.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, breath == Breath.PURE ? 1 : 0.6f, breath == Breath.PURE ? 1.2f : 0.8f);
        PacketDistributor.sendToServer(new QiCondensation.Taken(now));
    }

    // ---- the ring round the crosshair ----

    private static void ring(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui || mc.screen != null || !breathing(mc.player)) return;
        long now = mc.level.getGameTime();
        float phase = Math.floorMod(now, QiCondensation.PERIOD) + delta.getGameTimeDeltaPartialTick(false);
        float x = g.guiWidth() / 2f, y = g.guiHeight() / 2f, still = 13;
        int root = SpiritRoot.COLOURS[Math.max(0, Network.client.data().root - 1)];
        if (taken == Math.floorDiv(now, QiCondensation.PERIOD) && verdict != null) {
            float since = now - takenAt + delta.getGameTimeDeltaPartialTick(false), out = Math.min(1, since / 16);
            int colour = verdict == Breath.PURE ? PURE : verdict == Breath.FAIR ? FAIR : RUSHED;
            circle(g, x, y, still, 1, root, 60);
            if (out < 1) circle(g, x, y, still + (verdict == Breath.RUSHED ? -5 : 12) * out, 2, colour, (int) (230 * (1 - out)));
            return;
        }
        float off = phase - QiCondensation.PEAK;
        boolean ripe = Math.abs(off) <= QiCondensation.PURE;
        circle(g, x, y, still, ripe ? 2 : 1, ripe ? PURE : root, ripe ? 230 : 130);
        if (off <= 0) circle(g, x, y, still - off / QiCondensation.PEAK * 28, 1.5f, root, (int) (60 + 170 * phase / QiCondensation.PEAK));
        else if (off <= QiCondensation.FAIR) circle(g, x, y, still - off * 0.4f, 1.5f, root, (int) (200 * (1 - off / QiCondensation.FAIR)));
    }

    private static void circle(GuiGraphics g, float x, float y, float radius, float width, int rgb, int alpha) {
        if (radius <= 0 || alpha < 4) return;
        var out = g.bufferSource().getBuffer(RenderType.gui());
        Matrix4f m = g.pose().last().pose();
        int argb = Mth.clamp(alpha, 0, 255) << 24 | rgb;
        float inner = Math.max(0, radius - width / 2), outer = radius + width / 2;
        for (int i = 0; i < 48; i++) {
            float a = i * Mth.TWO_PI / 48, b = (i + 1) * Mth.TWO_PI / 48;
            out.addVertex(m, x + Mth.cos(a) * outer, y + Mth.sin(a) * outer, 0).setColor(argb);
            out.addVertex(m, x + Mth.cos(a) * inner, y + Mth.sin(a) * inner, 0).setColor(argb);
            out.addVertex(m, x + Mth.cos(b) * inner, y + Mth.sin(b) * inner, 0).setColor(argb);
            out.addVertex(m, x + Mth.cos(b) * outer, y + Mth.sin(b) * outer, 0).setColor(argb);
        }
        g.flush();
    }

    // ---- the ring in the world ----

    private static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER || STAGES.isEmpty() || world == null) return;
        Vec3 camera = event.getCamera().getPosition();
        float part = event.getPartialTick().getGameTimeDeltaPartialTick(false);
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
        for (Fx fx : STAGES.values()) {
            Vec3 at = new Vec3(fx.stage.x(), fx.stage.y() + 0.06, fx.stage.z()).subtract(camera);
            if (fx.stage.end() == 0) hold(quads, matrix, fx, at, part);
            else finish(quads, matrix, fx, at, part);
        }
        MeshData mesh = quads.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        stack.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    private static int colour(Fx fx) {
        return SpiritRoot.COLOURS[Mth.clamp(fx.stage.root() - 1, 0, SpiritRoot.COLOURS.length - 1)];
    }

    /** The ring held: a wall of qi as high as the hold is steady, a breath drawn in across the floor, and what leaks. */
    private static void hold(BufferBuilder b, Matrix4f m, Fx fx, Vec3 at, float part) {
        float steady = Mth.lerp(part, fx.before, fx.steady) / 100, open = Math.min(1, (fx.age + part) / 20), time = fx.age + part;
        int rgb = colour(fx);
        double r = FoundationTrial.RING * open;
        TribulationClient.band(b, m, at, r - 0.12, r + 0.12, 0, Math.PI * 2, rgb, 220);
        TribulationClient.band(b, m, at, r - 0.9, r - 0.8, 0, Math.PI * 2, rgb, 90);
        // the breath, crossing the floor to its owner's feet
        float phase = Math.floorMod(world.getGameTime(), QiCondensation.PERIOD) + part;
        if (fx.stage.breath() > 0 && phase <= QiCondensation.PEAK) {
            float in = phase / QiCondensation.PEAK;
            double near = Mth.lerp(in, r, 0.8);
            TribulationClient.band(b, m, at.add(0, 0.02, 0), near - 0.1, near + 0.5 * (1 - in), 0, Math.PI * 2, 0xFFFFFF, (int) (40 + 150 * in));
        }
        // breaths already held stand as lit marks round the rim
        for (int i = 0; i < FoundationTrial.BREATHS; i++) {
            double a = i * Math.PI * 2 / FoundationTrial.BREATHS - Math.PI / 2;
            boolean done = i < fx.stage.breath() - 1;
            TribulationClient.band(b, m, at.add(0, 0.03, 0), r - 1.9, r - 1.1, a - 0.05, a + 0.05, done ? 0xFFFFFF : rgb, done ? 220 : 60);
        }
        // the wall: tall and even while steady, low and torn when not
        int panels = 72;
        for (int i = 0; i < panels; i++) {
            double a = i * Math.PI * 2 / panels, c = (i + 1) * Math.PI * 2 / panels;
            double tall = wall(i, time, steady) * open, next = wall((i + 1) % panels, time, steady) * open;
            TribulationClient.vertex(b, m, at.x + Math.cos(a) * r, at.y, at.z + Math.sin(a) * r, rgb, 120);
            TribulationClient.vertex(b, m, at.x + Math.cos(c) * r, at.y, at.z + Math.sin(c) * r, rgb, 120);
            TribulationClient.vertex(b, m, at.x + Math.cos(c) * r, at.y + next, at.z + Math.sin(c) * r, rgb, 0);
            TribulationClient.vertex(b, m, at.x + Math.cos(a) * r, at.y + tall, at.z + Math.sin(a) * r, rgb, 0);
        }
        // ribbons wound in towards the middle; the less steady the hold, the more of them blow outward instead
        for (int i = 0; i < 10; i++) {
            boolean lost = i / 10f > steady;
            double turn = i * Math.PI / 5 + time * (lost ? 0.012 : 0.03);
            ribbon(b, m, at, turn, r, time + i * 13, lost, lost ? 0x9A8268 : rgb);
        }
    }

    private static double wall(int i, float time, float steady) {
        double torn = Math.sin(i * 1.7 + time * 0.11) * Math.sin(i * 0.61 - time * 0.07);
        return Math.max(0.15, 0.4 + 2.4 * steady + torn * 1.6 * (1.1 - steady));
    }

    private static void ribbon(BufferBuilder b, Matrix4f m, Vec3 at, double turn, double r, float time, boolean lost, int rgb) {
        Vec3 last = null;
        double run = time % 60 / 60;
        for (int k = 0; k <= 12; k++) {
            double along = k / 12.0, out = lost ? r + along * 5 : r * (1 - along * 0.9);
            double a = turn + along * (lost ? 0.5 : 2.2), up = lost ? 0.4 + along * 2.5 : 0.3 + Math.sin(along * Math.PI) * 1.6 + along * 0.8;
            Vec3 here = at.add(Math.cos(a) * out, up, Math.sin(a) * out);
            if (last != null) {
                double glow = Math.max(0, 1 - Math.abs(along - run) * 3);
                int alpha = (int) (150 * glow);
                TribulationClient.vertex(b, m, last.x, last.y, last.z, rgb, alpha);
                TribulationClient.vertex(b, m, here.x, here.y, here.z, rgb, alpha);
                TribulationClient.vertex(b, m, here.x, here.y + 0.22, here.z, rgb, alpha / 3);
                TribulationClient.vertex(b, m, last.x, last.y + 0.22, last.z, rgb, alpha / 3);
            }
            last = here;
        }
    }

    /** Built: the ring rushes in and stands up as a column of stacked rings. Failed: it flies apart. */
    private static void finish(BufferBuilder b, Matrix4f m, Fx fx, Vec3 at, float part) {
        float done = Math.min(1, (fx.since + part) / ENDING), fade = 1 - done;
        int rgb = fx.stage.end() == 3 ? 0xFFE9B0 : colour(fx);
        double r = FoundationTrial.RING;
        if (fx.stage.end() == 4) {
            Random random = new Random(fx.stage.owner());
            for (int i = 0; i < 40; i++) {
                double a = i * Math.PI / 20, out = r + done * (3 + random.nextDouble() * 5), up = done * (1 + random.nextDouble() * 4) - done * done * 3;
                double size = 0.25 + random.nextDouble() * 0.4, tilt = random.nextDouble() * 6 + done * 5;
                Vec3 mid = at.add(Math.cos(a) * out, up, Math.sin(a) * out);
                Vec3 side = new Vec3(Math.cos(tilt) * size, Math.sin(tilt) * size, Math.sin(a) * size);
                int alpha = (int) (200 * fade);
                TribulationClient.vertex(b, m, mid.x - side.x, mid.y - side.y, mid.z - side.z, rgb, alpha);
                TribulationClient.vertex(b, m, mid.x + side.y, mid.y - side.x, mid.z + side.z, rgb, alpha);
                TribulationClient.vertex(b, m, mid.x + side.x, mid.y + side.y, mid.z + side.z, 0x3A3028, alpha);
                TribulationClient.vertex(b, m, mid.x - side.y, mid.y + side.x, mid.z - side.z, 0x3A3028, alpha);
            }
            return;
        }
        float in = Math.min(1, done * 2.5f);
        double near = Mth.lerp(in * in, r, 1.6);
        for (int k = 0; k < 3 + fx.stage.end() * 2; k++) {
            double up = Math.max(0, done * 2 - 0.5 - k * 0.12) * 5;
            TribulationClient.band(b, m, at.add(0, up, 0), near - 0.18, near + 0.18, 0, Math.PI * 2, rgb, (int) (230 * fade));
        }
        for (int i = 0; i < 32; i++) {
            double a = i * Math.PI / 16, c = (i + 1) * Math.PI / 16, tall = 8 * in;
            TribulationClient.vertex(b, m, at.x + Math.cos(a) * near, at.y, at.z + Math.sin(a) * near, rgb, (int) (130 * fade));
            TribulationClient.vertex(b, m, at.x + Math.cos(c) * near, at.y, at.z + Math.sin(c) * near, rgb, (int) (130 * fade));
            TribulationClient.vertex(b, m, at.x + Math.cos(c) * near, at.y + tall, at.z + Math.sin(c) * near, rgb, 0);
            TribulationClient.vertex(b, m, at.x + Math.cos(a) * near, at.y + tall, at.z + Math.sin(a) * near, rgb, 0);
        }
    }
}
