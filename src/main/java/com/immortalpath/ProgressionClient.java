package com.immortalpath;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * The marks of the mortal realms: blade arcs, the five-element resonance, finisher shockwaves, the micro
 * impact frame, the breakthrough rings and the ink title. Everything is in {@link #EFFECTS}, capped.
 */
class ProgressionClient {
    private enum Kind { ARC, RESONANCE, SHOCKWAVE, ASCENT, WISP, SEAL }

    private static final class Effect {
        final Kind kind;
        final Level level;
        final Vec3 at, forward;
        final int life, seed;
        /** Whom the effect stays with, if anyone, and its colour. */
        Entity follow;
        int colour, age;

        Effect(Kind kind, Level level, Vec3 at, Vec3 forward, int life, int seed) {
            this.kind = kind;
            this.level = level;
            this.at = at;
            this.forward = forward;
            this.life = life;
            this.seed = seed;
        }
    }

    private static final int SILVER = 0xE8F0FF, CRIMSON = 0xD0283C, GOLD = 0xFFC850, INK = 0x0A0810, CAP = 48;
    /** Wood, fire, earth, metal, water. */
    private static final int[] ELEMENTS = {0x60D870, 0xF06040, 0xD0A850, 0xE8F0FF, 0x50A8F0};
    private static final Vec3 UP = new Vec3(0, 1, 0), EAST = new Vec3(1, 0, 0), SOUTH = new Vec3(0, 0, 1);

    private static final List<Effect> EFFECTS = new ArrayList<>();
    private static int impact;
    private static RealmTier title;
    private static int titleAge;
    private static boolean flip;
    /** Ticks of the gathering before a breakthrough bursts, and how long the whole scene lasts. */
    private static final int GATHER = 30, SCENE = 90;
    private static final int[] REALM = {0xE8F0FF, 0xFFB0C4, 0xFFC850, 0xD8ECFF, 0x60E8F0};
    /** Sword, spear, bow, fan, umbrella. */
    private static final int[] WEAPONS = {0xE8F0FF, 0xF06040, 0xFFC850, 0x60D870, 0x60D870};
    /** The local player's own scene, for the sky and the shake; counts up from the breakthrough. */
    private static int sceneAge = SCENE, sceneColour;

    static void strike(Progression.Strike strike) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Entity player = mc.level.getEntity(strike.player()), target = mc.level.getEntity(strike.target());
        if (player == null || target == null) return;
        Vec3 forward = Vec3.directionFromRotation(0, player.getYRot());
        flip = !flip;
        add(new Effect(Kind.ARC, mc.level, player.position().add(0, 1.1, 0), forward, 6, flip ? 1 : -1));
        if (strike.tier() >= 2 && strike.heavy()) {
            add(new Effect(Kind.RESONANCE, mc.level, target.position().add(0, target.getBbHeight() * 0.5, 0), forward, 12, 0));
        }
        if (strike.tier() >= 3 && strike.finisher()) {
            add(new Effect(Kind.SHOCKWAVE, mc.level, target.position().add(0, 0.08, 0), forward, 12, 0));
            // two ticks: a tenth of a second
            if (player == mc.player) impact = 2;
        }
    }

    static void breakthrough(Progression.Breakthrough breakthrough) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Entity player = mc.level.getEntity(breakthrough.player());
        if (player == null) return;
        Effect scene = new Effect(Kind.ASCENT, mc.level, player.position(), SOUTH, SCENE, breakthrough.realm());
        scene.follow = player;
        scene.colour = REALM[RealmTier.of(breakthrough.realm()).ordinal()];
        add(scene);
        sound(player, SoundEvents.BEACON_ACTIVATE, 1f, 0.6f);
        if (player == mc.player) {
            title = RealmTier.of(breakthrough.realm());
            // the name is brushed in as the gathering bursts
            titleAge = -GATHER;
            sceneAge = 0;
            sceneColour = scene.colour;
        }
    }

    /** Training deepening, or an art or the furnace reaching a new level. */
    static void growth(Progression.Growth growth) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Entity player = mc.level.getEntity(growth.player());
        if (player == null) return;
        boolean training = growth.kind() == Progression.TRAINED;
        Effect effect = new Effect(training ? Kind.WISP : Kind.SEAL, mc.level, player.position(), SOUTH,
                training ? 30 : 40, growth.detail());
        effect.follow = player;
        effect.colour = training ? 0x80F0E0 : growth.kind() == Progression.BREWED ? 0xFF9840
                : WEAPONS[Mth.clamp(growth.detail(), 0, WEAPONS.length - 1)];
        add(effect);
        if (training) {
            sound(player, SoundEvents.AMETHYST_BLOCK_CHIME, 0.8f, 0.8f + Math.min(growth.detail(), 10) * 0.08f);
        } else {
            sound(player, SoundEvents.PLAYER_LEVELUP, 0.6f, 1.4f);
            sound(player, SoundEvents.ANVIL_LAND, 0.25f, 1.9f);
        }
    }

    private static void sound(Entity at, SoundEvent sound, float volume, float pitch) {
        Minecraft.getInstance().level.playLocalSound(at.getX(), at.getY(), at.getZ(), sound, SoundSource.PLAYERS,
                volume, pitch, false);
    }

    private static void add(Effect effect) {
        if (EFFECTS.size() >= CAP) EFFECTS.remove(0);
        EFFECTS.add(effect);
    }

    private static void clear() {
        EFFECTS.clear();
        title = null;
        impact = 0;
        sceneAge = SCENE;
    }

    static void register(IEventBus modBus) {
        modBus.addListener((RegisterGuiLayersEvent event) -> event.registerAboveAll(
                ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "breakthrough"),
                (graphics, delta) -> overlay(graphics, delta.getGameTimeDeltaPartialTick(false))));
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) {
                clear();
                return;
            }
            if (mc.isPaused()) return;
            EFFECTS.removeIf(effect -> effect.level != mc.level || ++effect.age > effect.life
                    || effect.follow != null && (effect.follow.isRemoved() || !effect.follow.isAlive()));
            if (sceneAge < SCENE) {
                sceneAge++;
                if (sceneAge == GATHER && mc.player != null) {
                    sound(mc.player, SoundEvents.LIGHTNING_BOLT_THUNDER, 0.7f, 1.3f);
                    sound(mc.player, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 0.9f);
                }
            }
            if (impact > 0) impact--;
            if (title != null && ++titleAge > 70) title = null;
        });
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> clear());
        NeoForge.EVENT_BUS.addListener(ProgressionClient::render);
        NeoForge.EVENT_BUS.addListener((ViewportEvent.ComputeCameraAngles event) -> {
            // the burst is felt, as much as the player's screen effects allow
            if (sceneAge < GATHER || sceneAge > GATHER + 14) return;
            float since = sceneAge + (float) event.getPartialTick() - GATHER;
            float strength = Minecraft.getInstance().options.screenEffectScale().get().floatValue();
            event.setRoll(event.getRoll() + Mth.sin(since * 2.2f) * 2.2f * Math.max(0, 1 - since / 14) * strength);
        });
    }

    /** The impact frame, and the realm's name brushed across the upper screen. */
    private static void overlay(GuiGraphics g, float partial) {
        Minecraft mc = Minecraft.getInstance();
        int width = g.guiWidth(), height = g.guiHeight();
        if (impact > 0 && !mc.options.hideLightningFlash().get()) g.fill(0, 0, width, height, 0x50FFFFFF);
        float since = sceneAge + partial - GATHER;
        if (since > 0 && sceneAge < SCENE && !mc.options.hideLightningFlash().get()) {
            // the sky takes the new realm's colour for a moment
            float tint = 0.3f * Mth.clamp(Math.min(since / 4, (SCENE - GATHER - since) / 40), 0, 1);
            g.fillGradient(0, 0, width, height / 2, argb(sceneColour, tint), argb(sceneColour, 0));
        }
        if (title == null || mc.options.hideGui) return;
        float t = titleAge + partial;
        float alpha = Mth.clamp(Math.min(t / 10f, (70 - t) / 20f), 0, 1);
        if (alpha <= 0.05f) return;
        int middle = width / 2, y = height / 4;
        Component name = Component.translatable("rank.immortalpath." + title.key);
        // a single ink stroke, swept in from the left with a ragged tail
        int half = Math.max(mc.font.width(name), mc.font.width(title.hanzi) * 2) / 2 + 24;
        int reach = (int) (half * 2 * Math.min(1, t / 12f));
        for (int row = 0; row < 40; row++) {
            int ragged = (int) (9 * Math.abs(Math.sin(row * 2.7)) + Math.abs(row - 20) / 2);
            int left = middle - half + ragged, right = Math.min(middle - half + reach, middle + half - ragged * 2);
            if (right > left) g.fill(left, y - 8 + row, right, y - 7 + row, argb(INK, alpha * (row < 3 || row > 36 ? 0.35f : 0.72f)));
        }
        g.pose().pushPose();
        g.pose().translate(middle, y - 2, 0);
        g.pose().scale(2, 2, 1);
        g.drawCenteredString(mc.font, title.hanzi, 0, 0, argb(0xF4EBD8, alpha));
        g.pose().popPose();
        g.drawCenteredString(mc.font, name, middle, y + 19, argb(GOLD, alpha));
    }

    private static int argb(int rgb, float alpha) {
        return ((int) (Mth.clamp(alpha, 0, 1) * 255) << 24) | rgb;
    }

    private static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER || EFFECTS.isEmpty()) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 camera = event.getCamera().getPosition();

        // vertices are given relative to the camera and turned here, so the shader's view matrix is the identity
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
        Vec3 left = new Vec3(event.getCamera().getLeftVector()), up = new Vec3(event.getCamera().getUpVector());
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (Effect effect : EFFECTS) {
            float t = effect.age + partial, fade = Mth.clamp(1 - t / effect.life, 0, 1);
            Vec3 at = (effect.follow == null ? effect.at : effect.follow.getPosition(partial).add(0, 0.05, 0)).subtract(camera);
            float out = 1 - fade * fade;
            switch (effect.kind) {
                case ARC -> {
                    // a crescent sweeping across the front, alternating sides
                    Vec3 lean = new Vec3(-effect.forward.z, 0, effect.forward.x).scale(effect.seed).add(0, 0.35, 0);
                    ring(buffer, matrix, at, effect.forward, lean, 1.7, 2.2, -1.2 + out * 0.5, 0.2 + out * 1.1,
                            argb(SILVER, 0), argb(SILVER, fade));
                }
                case RESONANCE -> {
                    for (int i = 0; i < 5; i++) {
                        double start = i * Mth.TWO_PI / 5 + t * 0.2;
                        double radius = 0.5 + out * 0.9;
                        ring(buffer, matrix, at, EAST, SOUTH, radius, radius + 0.16, start, start + 1.0,
                                argb(ELEMENTS[i], fade), argb(ELEMENTS[i], 0));
                        double spoke = start + 0.5;
                        Vec3 mote = at.add(Math.cos(spoke) * radius, 0.35 * Math.sin(t * 0.5 + i), Math.sin(spoke) * radius);
                        ring(buffer, matrix, mote, EAST, UP, 0, 0.09, 0, Mth.TWO_PI, argb(ELEMENTS[i], fade), argb(ELEMENTS[i], fade));
                    }
                }
                case SHOCKWAVE -> {
                    double radius = 0.4 + out * 3.6;
                    ring(buffer, matrix, at, EAST, SOUTH, radius * 0.7, radius, 0, Mth.TWO_PI, argb(INK, 0), argb(INK, 0.7f * fade));
                    ring(buffer, matrix, at.add(0, 0.02, 0), EAST, SOUTH, radius, radius + 0.14, 0, Mth.TWO_PI,
                            argb(SILVER, fade), argb(SILVER, 0));
                }
                case ASCENT -> ascent(buffer, matrix, at, t, effect, left, up);
                case WISP -> {
                    // motes of qi winding up the body
                    for (int i = 0; i < 18; i++) {
                        float part = t / effect.life * 1.7f - i * 0.035f;
                        if (part < 0 || part > 1) continue;
                        double a = i * 1.05 + t * 0.18;
                        Vec3 mote = at.add(Math.cos(a) * (2.2 - part), part * 2.2, Math.sin(a) * (2.2 - part));
                        glow(buffer, matrix, mote, left, up, 0.11, effect.colour, 1 - part * part);
                    }
                }
                case SEAL -> {
                    float grow = 1 - (float) Math.pow(1 - Math.min(1, t / 10), 3);
                    float shown = Mth.clamp((effect.life - t) / 12, 0, 1);
                    Vec3 floor = at.add(0, 0.06, 0);
                    double radius = 2.8 * grow;
                    ring(buffer, matrix, floor, EAST, SOUTH, radius - 0.12, radius, 0, Mth.TWO_PI,
                            argb(effect.colour, shown), argb(effect.colour, shown));
                    ring(buffer, matrix, floor, EAST, SOUTH, radius * 0.55, radius * 0.62, 0, Mth.TWO_PI,
                            argb(effect.colour, shown * 0.8f), argb(effect.colour, 0));
                    for (int i = 0; i < 8; i++) {
                        double a = i * Mth.TWO_PI / 8 + t * 0.06;
                        ring(buffer, matrix, floor, EAST, SOUTH, radius * 0.62, radius * 0.95, a, a + 0.07,
                                argb(effect.colour, shown), argb(effect.colour, shown * 0.4f));
                        // a sliver of light standing on each point
                        Vec3 foot = floor.add(Math.cos(a) * radius, 0, Math.sin(a) * radius);
                        blade(buffer, matrix, foot, foot.add(0, 2.2 * grow, 0), left, 0.07, effect.colour, shown * 0.8f);
                    }
                }
            }
        }
        var mesh = buffer.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);

        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        stack.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    /** The breakthrough: qi drawn in, the burst and its pillar, then the realm's own sign. */
    private static void ascent(BufferBuilder buffer, Matrix4f m, Vec3 at, float t, Effect effect, Vec3 left, Vec3 up) {
        int colour = effect.colour;
        if (t < GATHER) {
            float part = t / GATHER;
            for (int i = 0; i < 24; i++) {
                double a = i * 2.4 + part * 5, radius = 0.5 + 4.5 * (1 - part) * (0.6 + (i % 5) * 0.1);
                double high = 0.2 + (i % 7) * 0.3 * (1 - part) + part;
                glow(buffer, m, at.add(Math.cos(a) * radius, high, Math.sin(a) * radius), left, up, 0.1, colour, part);
            }
            double ring = 4 * (1 - part) + 0.6;
            ring(buffer, m, at, EAST, SOUTH, ring, ring + 0.1, 0, Mth.TWO_PI, argb(colour, part), argb(colour, 0));
            return;
        }
        float since = t - GATHER;
        for (int i = 0; i < 3; i++) {
            float wave = (since - i * 5) / 24;
            if (wave < 0 || wave > 1) continue;
            double radius = 0.5 + 8 * (1 - (1 - wave) * (1 - wave));
            ring(buffer, m, at.add(0, i * 0.4 * wave, 0), EAST, SOUTH, radius * 0.85, radius, 0, Mth.TWO_PI,
                    argb(colour, 0), argb(colour, 1 - wave));
        }
        float pillar = Mth.clamp(1 - since / 22, 0, 1);
        for (int i = 0; i < 10 && pillar > 0; i++) {
            double a = i * Mth.TWO_PI / 10 + since * 0.05;
            Vec3 foot = at.add(Math.cos(a) * 1.7, 0, Math.sin(a) * 1.7);
            blade(buffer, m, foot, foot.add(0, 14, 0), left, 0.22 * pillar, colour, pillar * 0.8f);
        }
        float shown = Mth.clamp(Math.min(since / 8, (effect.life - t) / 14), 0, 1);
        switch (RealmTier.of(effect.seed)) {
            case THREE_FLOWERS -> {
                for (int i = 0; i < 3; i++) {
                    double a = i * Mth.TWO_PI / 3 + since * 0.05;
                    Vec3 bloom = at.add(Math.cos(a) * 2.4, 2.1, Math.sin(a) * 2.4);
                    for (int petal = 0; petal < 6; petal++) {
                        double b = petal * Mth.TWO_PI / 6 + since * 0.08;
                        Vec3 tip = bloom.add(left.scale(Math.cos(b) * 0.55)).add(up.scale(Math.sin(b) * 0.55));
                        blade(buffer, m, bloom, tip, left.scale(-Math.sin(b)).add(up.scale(Math.cos(b))), 0.14, colour, shown);
                    }
                    glow(buffer, m, bloom, left, up, 0.14, GOLD, shown);
                }
            }
            case FIVE_ENERGIES -> {
                for (int i = 0; i < 5; i++) {
                    double a = i * Mth.TWO_PI / 5 + since * 0.11;
                    for (int tail = 0; tail < 6; tail++) {
                        double b = a - tail * 0.12;
                        Vec3 orb = at.add(Math.cos(b) * 2.4, 1.3 + Math.sin(b * 2) * 0.35, Math.sin(b) * 2.4);
                        glow(buffer, m, orb, left, up, 0.26 - tail * 0.035, ELEMENTS[i], shown * (1 - tail / 6f));
                    }
                }
            }
            case PINNACLE -> {
                // swords of light standing about the body, point down
                for (int i = 0; i < 6; i++) {
                    double a = i * Mth.TWO_PI / 6 + since * 0.04;
                    Vec3 point = at.add(Math.cos(a) * 3, 0.3 + Math.sin(since * 0.15 + i) * 0.15, Math.sin(a) * 3);
                    blade(buffer, m, point, point.add(0, 2.6, 0), left, 0.17, colour, shown);
                    blade(buffer, m, point.add(left.scale(0.35)).add(0, 2.1, 0), point.add(left.scale(-0.35)).add(0, 2.1, 0),
                            up, 0.06, GOLD, shown);
                }
            }
            default -> {
                // three turning circles closing on a core of qi
                double radius = 0.7 + 2.6 * Math.max(0, 1 - since / 45);
                Vec3 heart = at.add(0, 1.1, 0);
                for (int i = 0; i < 3; i++) {
                    double a = since * 0.09 + i * Mth.PI / 3;
                    Vec3 flat = new Vec3(Math.cos(a), 0, Math.sin(a)), tilt = new Vec3(0, Math.cos(i), Math.sin(i));
                    ring(buffer, m, heart, flat, tilt, radius, radius + 0.08, 0, Mth.TWO_PI, argb(colour, shown), argb(colour, 0));
                }
                for (int i = 0; i < 30; i++) {
                    double a = i * 2.4 + since * 0.12, far = radius * (0.3 + (i % 6) * 0.14);
                    glow(buffer, m, heart.add(Math.cos(a) * far, Math.sin(i * 1.7) * far * 0.4, Math.sin(a) * far), left, up,
                            0.08, colour, shown);
                }
            }
        }
    }

    /** A soft round light facing the camera. */
    private static void glow(BufferBuilder buffer, Matrix4f m, Vec3 at, Vec3 left, Vec3 up, double size, int rgb, float alpha) {
        ring(buffer, m, at, left, up, 0, size, 0, Mth.TWO_PI, argb(rgb, alpha), argb(rgb, alpha * 0.8f));
        ring(buffer, m, at, left, up, size, size * 2.2, 0, Mth.TWO_PI, argb(rgb, alpha * 0.5f), argb(rgb, 0));
    }

    /** A long pointed sliver from one point to another. */
    private static void blade(BufferBuilder buffer, Matrix4f m, Vec3 from, Vec3 to, Vec3 across, double width, int rgb, float alpha) {
        Vec3 side = across.scale(width), mid = from.add(to.subtract(from).scale(0.3));
        vertex(buffer, m, from, argb(rgb, alpha));
        vertex(buffer, m, mid.add(side), argb(rgb, alpha * 0.7f));
        vertex(buffer, m, to, argb(rgb, 0));
        vertex(buffer, m, mid.subtract(side), argb(rgb, alpha * 0.7f));
    }

    /** Part of a ring on the plane of u and v, between two angles. */
    private static void ring(BufferBuilder buffer, Matrix4f m, Vec3 center, Vec3 u, Vec3 v, double inner, double outer,
                             double from, double to, int innerColor, int outerColor) {
        int steps = 24;
        for (int i = 0; i < steps; i++) {
            double a = from + (to - from) * i / steps, b = from + (to - from) * (i + 1) / steps;
            Vec3 first = u.scale(Math.cos(a)).add(v.scale(Math.sin(a)));
            Vec3 second = u.scale(Math.cos(b)).add(v.scale(Math.sin(b)));
            vertex(buffer, m, center.add(first.scale(inner)), innerColor);
            vertex(buffer, m, center.add(second.scale(inner)), innerColor);
            vertex(buffer, m, center.add(second.scale(outer)), outerColor);
            vertex(buffer, m, center.add(first.scale(outer)), outerColor);
        }
    }

    private static void vertex(BufferBuilder buffer, Matrix4f m, Vec3 at, int color) {
        buffer.addVertex(m, (float) at.x, (float) at.y, (float) at.z).setColor(color);
    }
}
