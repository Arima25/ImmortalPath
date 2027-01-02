package com.immortalpath;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Moves the local player through a Void-Step and draws it: the step seal and air ring, ink afterimages,
 * wind ribbons, the thinned body, the landing ring and the combo rune. Everything drawn lives in
 * {@link #TRAILS} and {@link #RUNES}, both capped; emptying them removes it all.
 */
class VoidStepClient {
    private static final int INK = 0x07040F, SILVER = 0xE8F0FF, VIOLET = 0x8A4AF0, CYAN = 0x60E8F8;
    private static final int LIFE = VoidStep.DASH + 14, POINTS = 14, PER_PLAYER = 3, ALL = 24, RUNE_LIFE = 16;
    private static final Vec3 EAST = new Vec3(1, 0, 0), SOUTH = new Vec3(0, 0, 1), UP = new Vec3(0, 1, 0);

    /** A frozen pose of the player at one moment of the step. */
    private record Ghost(Vec3 at, float bodyYaw, float headYaw, float pitch, float swing, float amount, float age,
                         boolean crouching, int born) {}

    private static final class Trail {
        final Level level;
        final int player;
        /** The stepper's VFX tier: below 3 the step is plain wuxia, at 4 it is a cultivator's. */
        final int tier;
        final Vec3 takeoff, way;
        final List<Ghost> ghosts = new ArrayList<>();
        /** Shoulders, sleeves and the held weapon. */
        final List<Deque<Vec3>> ribbons = new ArrayList<>();
        int age;

        Trail(AbstractClientPlayer player, Vec3 way, int tier) {
            this.tier = tier;
            this.level = player.level();
            this.player = player.getId();
            this.takeoff = player.position();
            this.way = way;
            for (int i = 0; i < 5; i++) ribbons.add(new ArrayDeque<>());
        }
    }

    private static final List<Trail> TRAILS = new ArrayList<>();
    private static final Map<Integer, Integer> RUNES = new HashMap<>();
    private static final VoidStep.Charges CHARGES = new VoidStep.Charges();

    // the local player's own step
    private static Vec3 way;
    private static int tick;
    private static long lastStep = -1000;

    // ---- moving ----

    /** The movement art key: starts a step at once, then tells the server. */
    static void dash() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || Network.client == null) return;
        Cultivation c = Network.client.data();
        Skills.Skill skill = Skills.Skill.VOID_STEP;
        long now = player.level().getGameTime();
        if (!c.knows(skill) || !player.isAlive() || player.isSpectator() || player.isPassenger() || player.isFallFlying()
                || VoidEclipseClient.casting(player.getId()) || (now >= lastStep && now - lastStep < VoidStep.CLIENT_GAP)) return;
        CHARGES.limit(QiCondensation.steps(c));
        String problem = c.rank() < skill.rank ? "rank_too_low" : c.energy < skill.cost ? "no_energy"
                : !CHARGES.take(now) ? "no_steps" : null;
        if (problem != null) {
            player.displayClientMessage(Component.translatable("msg.immortalpath." + problem), true);
            return;
        }
        lastStep = now;
        way = VoidStep.direction(player.getYRot(), player.getXRot(), player.input.forwardImpulse, player.input.leftImpulse);
        tick = 0;
        VoidStep.stepUp(player, true);
        player.level().playSound(player, player.getX(), player.getY(), player.getZ(), ImmortalSounds.VOID_STEP.get(),
                SoundSource.PLAYERS, 1, ImmortalSounds.VOID_STEP.pitch(player.level()));
        add(player, way, c.getVfxTier());
        PacketDistributor.sendToServer(new VoidStep.Dash((float) way.x, (float) way.y, (float) way.z));
    }

    static void answer(VoidStep.Answer answer) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        CHARGES.set(answer.held(), answer.ticksToNext(), mc.player.level().getGameTime());
        if (!answer.allowed()) {
            stop(mc.player);
            int self = mc.player.getId();
            TRAILS.removeIf(trail -> trail.player == self);
        }
    }

    static int charges() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? VoidStep.MAX_CHARGES : CHARGES.held(mc.level.getGameTime());
    }

    private static void stop(LocalPlayer player) {
        way = null;
        VoidStep.stepUp(player, false);
    }

    private static void move(LocalPlayer player) {
        if (way == null) return;
        if (!player.isAlive() || player.isPassenger() || VoidEclipseClient.casting(player.getId())) {
            stop(player);
            return;
        }
        double speed = VoidStep.speed(tick);
        if (Network.client != null && Network.client.data().body.has(BodyRefinement.Trait.SHADOW_SINEW)) speed *= 1.2;
        // hugging the ground keeps the automatic step working; in the air the step is weightless
        double rise = way.y > 0 ? way.y * speed : player.onGround() ? -0.08 : 0;
        player.setDeltaMovement(way.x * speed, rise, way.z * speed);
        player.fallDistance = 0;
        if (++tick >= VoidStep.DASH) stop(player);
    }

    // ---- what is drawn ----

    static void onlooker(VoidStep.Fx fx) {
        Level level = Minecraft.getInstance().level;
        if (level != null && level.getEntity(fx.player()) instanceof AbstractClientPlayer player) {
            add(player, new Vec3(fx.x(), 0, fx.z()), fx.tier());
        }
    }

    static void rune(int player) {
        if (RUNES.size() < ALL) RUNES.put(player, 0);
    }

    private static void add(AbstractClientPlayer player, Vec3 direction, int tier) {
        int own = 0;
        for (int i = TRAILS.size() - 1; i >= 0; i--) {
            if (TRAILS.get(i).player == player.getId() && ++own >= PER_PLAYER) TRAILS.remove(i);
        }
        if (TRAILS.size() >= ALL) TRAILS.remove(0);
        TRAILS.add(new Trail(player, direction, tier));
    }

    private static void clear() {
        TRAILS.clear();
        RUNES.clear();
        way = null;
        lastStep = -1000;
        CHARGES.set(VoidStep.MAX_CHARGES, 0, 0);
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            clear();
            return;
        }
        if (mc.isPaused()) return;
        TRAILS.removeIf(trail -> {
            if (trail.level != mc.level || !(mc.level.getEntity(trail.player) instanceof AbstractClientPlayer player)
                    || !player.isAlive() || ++trail.age > LIFE) return true;
            if (trail.age <= VoidStep.DASH) {
                if (trail.tier >= 3 && trail.age % 2 == 1) trail.ghosts.add(pose(player, trail.age));
                anchors(trail, player);
            } else {
                for (Deque<Vec3> ribbon : trail.ribbons) {
                    ribbon.pollLast();
                    ribbon.pollLast();
                }
            }
            return false;
        });
        RUNES.entrySet().removeIf(rune -> {
            rune.setValue(rune.getValue() + 1);
            Entity entity = mc.level.getEntity(rune.getKey());
            return rune.getValue() > RUNE_LIFE || entity == null || !entity.isAlive();
        });
    }

    private static Ghost pose(AbstractClientPlayer player, int born) {
        return new Ghost(player.position(), player.yBodyRot, player.yHeadRot, player.getXRot(),
                player.walkAnimation.position(), player.walkAnimation.speed(), player.tickCount,
                player.isCrouching(), born);
    }

    private static void anchors(Trail trail, AbstractClientPlayer player) {
        Vec3 ahead = Vec3.directionFromRotation(0, player.yBodyRot);
        Vec3 right = new Vec3(-ahead.z, 0, ahead.x);
        double main = player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
        Vec3[] points = {
                right.scale(0.3).add(0, 1.42, 0), right.scale(-0.3).add(0, 1.42, 0),
                right.scale(0.44).add(0, 0.85, 0), right.scale(-0.44).add(0, 0.85, 0),
                Mastery.weapon(player.getMainHandItem()) == Mastery.Weapon.NONE ? null
                        : right.scale(0.45 * main).add(ahead.scale(0.55)).add(0, 0.95, 0)};
        for (int i = 0; i < points.length; i++) {
            if (points[i] == null) continue;
            Deque<Vec3> ribbon = trail.ribbons.get(i);
            ribbon.addFirst(player.position().add(points[i]));
            while (ribbon.size() > POINTS) ribbon.removeLast();
        }
    }

    static void register(IEventBus modBus) {
        modBus.addListener((RegisterGuiLayersEvent event) -> event.registerBelowAll(
                ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "void_step"),
                (graphics, delta) -> streaks(graphics, delta.getGameTimeDeltaPartialTick(false))));
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tick());
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Pre event) -> {
            if (event.getEntity() instanceof LocalPlayer player && player == Minecraft.getInstance().player) move(player);
        });
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> clear());
        NeoForge.EVENT_BUS.addListener(VoidStepClient::render);
        NeoForge.EVENT_BUS.addListener(VoidStepClient::thinBody);
    }

    /** In first person the step reads as thin lines of wind rushing past the edges of the view. */
    private static void streaks(GuiGraphics g, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !mc.options.getCameraType().isFirstPerson()) return;
        for (Trail trail : TRAILS) {
            float t = trail.age + partial;
            if (trail.player != mc.player.getId() || t >= VoidStep.DASH) continue;
            float strength = 1 - t / VoidStep.DASH;
            int width = g.guiWidth(), height = g.guiHeight();
            Random random = new Random(31);
            for (int i = 0; i < 28; i++) {
                int y = (int) (random.nextFloat() * height);
                int length = (int) ((0.06f + random.nextFloat() * 0.14f) * width * strength);
                int slide = (int) (t * (3 + random.nextInt(5)));
                int color = argb(i % 3 == 0 ? VIOLET : i % 3 == 1 ? INK : SILVER, 0.55f * strength);
                if (i % 2 == 0) g.fill(slide, y, slide + length, y + 1, color);
                else g.fill(width - slide - length, y, width - slide, y + 1, color);
            }
            return;
        }
    }

    /** Mid-step the body itself is drawn half faded. Left alone when Epic Fight does the drawing. */
    private static void thinBody(RenderPlayerEvent.Pre event) {
        if (!(event.getEntity() instanceof AbstractClientPlayer player) || ModList.get().isLoaded("epicfight")
                || player.isInvisible() || player.isSleeping() || player.isSwimming()) return;
        float partial = event.getPartialTick();
        boolean stepping = false;
        for (Trail trail : TRAILS) {
            if (trail.tier >= 4 && trail.player == player.getId() && trail.age + partial < VoidStep.DASH) stepping = true;
        }
        if (!stepping) return;
        event.setCanceled(true);
        PlayerModel<AbstractClientPlayer> model = event.getRenderer().getModel();
        float body = Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot);
        float head = Mth.rotLerp(partial, player.yHeadRotO, player.yHeadRot);
        animate(model, player, player.walkAnimation.position(partial), player.walkAnimation.speed(partial),
                player.tickCount + partial, Mth.wrapDegrees(head - body), player.getViewXRot(partial), player.isCrouching());
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        stand(pose, body);
        model.renderToBuffer(pose, event.getMultiBufferSource().getBuffer(
                        RenderType.entityTranslucent(player.getSkin().texture())), event.getPackedLight(),
                OverlayTexture.NO_OVERLAY, argb(0xC8C0FF, 0.45f));
        pose.popPose();
    }

    private static void animate(PlayerModel<AbstractClientPlayer> model, AbstractClientPlayer player, float swing,
                                float amount, float age, float headYaw, float pitch, boolean crouching) {
        model.young = false;
        model.riding = false;
        model.attackTime = 0;
        model.crouching = crouching;
        model.prepareMobModel(player, swing, amount, 0);
        model.setupAnim(player, swing, amount, age, headYaw, pitch);
    }

    /** The same turn, flip and drop the game uses to stand a model on its feet. */
    private static void stand(PoseStack pose, float bodyYaw) {
        pose.mulPose(Axis.YP.rotationDegrees(180 - bodyYaw));
        pose.scale(-0.9375f, -0.9375f, 0.9375f);
        pose.translate(0, -1.501, 0);
    }

    private static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER || TRAILS.isEmpty() && RUNES.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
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

        Matrix4f m = new Matrix4f(event.getModelViewMatrix());
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Draw draw = new Draw(buffer, m, camera);
        for (Trail trail : TRAILS) {
            if (!(mc.level.getEntity(trail.player) instanceof AbstractClientPlayer player)) continue;
            float t = trail.age + partial;
            if (trail.tier >= 4) seal(draw, trail.takeoff, t);
            airRing(draw, trail.takeoff, t);
            ghosts(draw, trail, player, t);
            ribbons(draw, trail, player, t, partial);
            if (trail.tier < 4) {
                dust(draw, trail.takeoff, t);
                dust(draw, player.getPosition(partial), t - VoidStep.DASH);
                if (trail.tier < 3) sparks(draw, trail.takeoff, t);
            } else {
                landing(draw, player.getPosition(partial), t);
            }
        }
        for (Map.Entry<Integer, Integer> rune : RUNES.entrySet()) {
            if (mc.level.getEntity(rune.getKey()) instanceof AbstractClientPlayer player) {
                weaponRune(draw, player, rune.getValue() + partial, partial);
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

    /** Writes world-space shapes into the buffer, relative to the camera. */
    private record Draw(BufferBuilder buffer, Matrix4f matrix, Vec3 camera) {
        void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int first, int second) {
            vertex(a, first);
            vertex(b, first);
            vertex(c, second);
            vertex(d, second);
        }

        private void vertex(Vec3 at, int color) {
            buffer.addVertex(matrix, (float) (at.x - camera.x), (float) (at.y - camera.y), (float) (at.z - camera.z))
                    .setColor(color);
        }

        /** A straight stroke turned to face the camera. */
        void line(Vec3 from, Vec3 to, double fromWidth, double toWidth, int fromColor, int toColor) {
            Vec3 side = to.subtract(from).cross(camera.subtract(from)).normalize();
            quad(from.add(side.scale(fromWidth)), from.subtract(side.scale(fromWidth)),
                    to.subtract(side.scale(toWidth)), to.add(side.scale(toWidth)), fromColor, toColor);
        }

        /** A ring on the plane of u and v. */
        void ring(Vec3 center, Vec3 u, Vec3 v, double inner, double outer, int innerColor, int outerColor) {
            for (int i = 0; i < 32; i++) {
                double a = Math.PI * 2 * i / 32, b = Math.PI * 2 * (i + 1) / 32;
                Vec3 first = u.scale(Math.cos(a)).add(v.scale(Math.sin(a)));
                Vec3 second = u.scale(Math.cos(b)).add(v.scale(Math.sin(b)));
                quad(center.add(first.scale(inner)), center.add(second.scale(inner)), center.add(second.scale(outer)),
                        center.add(first.scale(outer)), innerColor, outerColor);
            }
        }
    }

    private static int argb(int rgb, float alpha) {
        return ((int) (Mth.clamp(alpha, 0, 1) * 255) << 24) | rgb;
    }

    private static Vec3 flat(double angle) {
        return new Vec3(Math.cos(angle), 0, Math.sin(angle));
    }

    /** The mini bagua left where the feet pushed off: it swells, turns and fades. */
    private static void seal(Draw draw, Vec3 takeoff, float t) {
        float life = 14;
        if (t >= life) return;
        float fade = 1 - (t / life) * (t / life);
        double size = 1.25 * (Math.min(1, 0.4 + t / 3) + 0.08 * Math.sin(t * 1.4));
        double spin = t * 0.22;
        Vec3 at = takeoff.add(0, 0.04, 0);
        draw.ring(at, EAST, SOUTH, 0, size, argb(INK, 0.75f * fade), argb(INK, 0.5f * fade));
        at = at.add(0, 0.01, 0);
        draw.ring(at, EAST, SOUTH, size * 0.93, size, argb(SILVER, fade), argb(SILVER, fade));
        draw.ring(at, EAST, SOUTH, size * 0.55, size * 0.59, argb(CYAN, fade), argb(CYAN, fade));
        // the eight trigrams: three bars each, solid or broken
        for (int trigram = 0; trigram < 8; trigram++) {
            double a = spin + trigram * Math.PI / 4;
            Vec3 out = flat(a), across = flat(a + Math.PI / 2);
            for (int bar = 0; bar < 3; bar++) {
                Vec3 middle = at.add(out.scale(size * (0.66 + bar * 0.09)));
                Vec3 half = across.scale(size * 0.16), thick = out.scale(size * 0.028);
                int color = argb(VIOLET, fade);
                if ((trigram >> bar & 1) == 0) {
                    Vec3 gap = across.scale(size * 0.035);
                    draw.quad(middle.subtract(half).subtract(thick), middle.subtract(gap).subtract(thick),
                            middle.subtract(gap).add(thick), middle.subtract(half).add(thick), color, color);
                    draw.quad(middle.add(gap).subtract(thick), middle.add(half).subtract(thick),
                            middle.add(half).add(thick), middle.add(gap).add(thick), color, color);
                } else {
                    draw.quad(middle.subtract(half).subtract(thick), middle.add(half).subtract(thick),
                            middle.add(half).add(thick), middle.subtract(half).add(thick), color, color);
                }
            }
        }
        // the turning two halves at the heart
        double heart = size * 0.42;
        for (int i = 0; i < 24; i++) {
            double a = -spin * 2 + Math.PI * 2 * i / 24, b = -spin * 2 + Math.PI * 2 * (i + 1) / 24;
            int color = argb(i < 12 ? SILVER : INK, fade * 0.95f);
            draw.quad(at, at.add(flat(a).scale(heart)), at.add(flat(b).scale(heart)), at, color, color);
        }
    }

    /** A low ring of kicked-up dust, spreading and settling. */
    private static void dust(Draw draw, Vec3 feet, float t) {
        if (t < 0 || t >= 9) return;
        float out = 1 - (1 - t / 9) * (1 - t / 9);
        double radius = 0.3 + 1.5 * out;
        int color = 0xB8A684;
        draw.ring(feet.add(0, 0.06, 0), EAST, SOUTH, radius * 0.55, radius, argb(color, 0), argb(color, 0.75f * (1 - t / 9)));
    }

    /** A few flecks of ink flicked off the heel. */
    private static void sparks(Draw draw, Vec3 takeoff, float t) {
        if (t >= 8) return;
        Random random = new Random(Double.hashCode(takeoff.x + takeoff.z));
        for (int i = 0; i < 12; i++) {
            Vec3 aim = flat(random.nextDouble() * Math.PI * 2).scale(0.12 + random.nextDouble() * 0.1)
                    .add(0, 0.08 + random.nextDouble() * 0.1, 0);
            Vec3 tail = takeoff.add(aim.scale(t)).add(0, -0.012 * t * t + 0.1, 0);
            draw.line(tail, tail.add(aim.scale(1.6)), 0.03, 0.004, argb(INK, 1 - t / 8), argb(INK, 0));
        }
    }

    /** The burst of air from the heel. */
    private static void airRing(Draw draw, Vec3 takeoff, float t) {
        if (t >= 6) return;
        float out = 1 - (1 - t / 6) * (1 - t / 6);
        double radius = 0.3 + 2.4 * out;
        draw.ring(takeoff.add(0, 0.18, 0), EAST, SOUTH, radius * 0.78, radius,
                argb(SILVER, 0), argb(SILVER, 0.9f * (1 - t / 6)));
    }

    /** A wind ring drawing in around the feet as the body gathers again. */
    private static void landing(Draw draw, Vec3 feet, float t) {
        float since = t - VoidStep.DASH;
        if (since < 0 || since >= 8) return;
        float in = since / 8;
        double radius = Mth.lerp(in, 1.9, 0.25);
        Vec3 at = feet.add(0, 0.08, 0);
        draw.ring(at, EAST, SOUTH, radius, radius * 1.2, argb(SILVER, 0.8f * (1 - in * 0.5f)), argb(CYAN, 0));
        draw.ring(at, EAST, SOUTH, radius * 0.86, radius * 0.92, argb(VIOLET, 0.7f * (1 - in)), argb(VIOLET, 0.7f * (1 - in)));
    }

    /** Collects the corners of a model's boxes instead of drawing them. */
    private static final class Corners implements VertexConsumer {
        final List<Vec3> points = new ArrayList<>();

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            points.add(new Vec3(x, y, z));
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }
    }

    /** Ink silhouettes of the player along the path, each edged with a thin silver and violet rim. */
    private static void ghosts(Draw draw, Trail trail, AbstractClientPlayer player, float t) {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.getEntityRenderDispatcher().getRenderer(player) instanceof PlayerRenderer renderer)) return;
        PlayerModel<AbstractClientPlayer> model = renderer.getModel();
        for (Ghost ghost : trail.ghosts) {
            float fade = 1 - (t - ghost.born()) / 11f;
            // one right on top of the camera would only black out the view
            if (fade <= 0 || ghost.at().add(0, 1.2, 0).distanceTo(draw.camera()) < 2.6) continue;
            animate(model, player, ghost.swing(), ghost.amount(), ghost.age(),
                    Mth.wrapDegrees(ghost.headYaw() - ghost.bodyYaw()), ghost.pitch(), ghost.crouching());
            PoseStack pose = new PoseStack();
            Vec3 at = ghost.at().subtract(draw.camera());
            pose.translate(at.x, at.y - (ghost.crouching() ? 0.125 : 0), at.z);
            stand(pose, ghost.bodyYaw());
            for (ModelPart part : new ModelPart[]{model.head, model.body, model.rightArm, model.leftArm,
                    model.rightLeg, model.leftLeg}) {
                if (!part.visible) continue;
                Corners corners = new Corners();
                part.render(pose, corners, 0, OverlayTexture.NO_OVERLAY, -1);
                for (int start = 0; start + 24 <= corners.points.size(); start += 24) {
                    box(draw, corners.points.subList(start, start + 24), fade);
                }
            }
        }
    }

    /**
     * One box of a ghost: its faces in thin ink, and the edges on its outline (where a face turned toward the
     * camera meets one turned away) as rim light. The corners are camera-relative.
     */
    private static void box(Draw draw, List<Vec3> corners, float fade) {
        Vec3 middle = Vec3.ZERO;
        for (Vec3 corner : corners) middle = middle.add(corner);
        middle = middle.scale(1.0 / corners.size());
        Map<String, Vec3[]> edges = new HashMap<>();
        Map<String, Integer> facing = new HashMap<>();
        for (int face = 0; face < 6; face++) {
            Vec3[] q = new Vec3[4];
            Vec3 center = Vec3.ZERO;
            for (int i = 0; i < 4; i++) {
                q[i] = corners.get(face * 4 + i);
                center = center.add(q[i].scale(0.25));
            }
            boolean front = center.subtract(middle).dot(center) < 0;
            if (front) {
                draw.quad(q[0].add(draw.camera()), q[1].add(draw.camera()), q[2].add(draw.camera()),
                        q[3].add(draw.camera()), argb(INK, 0.8f * fade), argb(INK, 0.8f * fade));
            }
            for (int i = 0; i < 4; i++) {
                Vec3 a = q[i], b = q[(i + 1) % 4];
                String first = key(a), second = key(b);
                String edge = first.compareTo(second) < 0 ? first + second : second + first;
                edges.put(edge, new Vec3[]{a, b});
                facing.merge(edge, front ? 1 : 100, Integer::sum);
            }
        }
        for (Map.Entry<String, Vec3[]> edge : edges.entrySet()) {
            // one front face and one back face
            if (facing.get(edge.getKey()) != 101) continue;
            Vec3 a = edge.getValue()[0].add(draw.camera()), b = edge.getValue()[1].add(draw.camera());
            draw.line(a, b, 0.022, 0.022, argb(VIOLET, 0.55f * fade), argb(VIOLET, 0.55f * fade));
            draw.line(a, b, 0.008, 0.008, argb(SILVER, 0.9f * fade), argb(SILVER, 0.9f * fade));
        }
    }

    private static String key(Vec3 v) {
        return Math.round(v.x * 500) + "," + Math.round(v.y * 500) + "," + Math.round(v.z * 500) + ";";
    }

    /** Tapering ribbons that curl off the shoulders, sleeves and weapon along the way travelled. */
    private static void ribbons(Draw draw, Trail trail, AbstractClientPlayer player, float t, float partial) {
        Minecraft mc = Minecraft.getInstance();
        boolean ownEyes = player == mc.player && mc.options.getCameraType().isFirstPerson();
        // the newest point rides with the body between ticks
        Vec3 lag = t < VoidStep.DASH ? player.getPosition(partial).subtract(player.position()) : Vec3.ZERO;
        Vec3 across = trail.way.cross(UP).normalize();
        for (int r = 0; r < trail.ribbons.size(); r++) {
            List<Vec3> points = new ArrayList<>(trail.ribbons.get(r));
            if (points.size() < 2) continue;
            points.set(0, points.get(0).add(lag));
            int color = trail.tier < 4 ? SILVER : r == 4 ? VIOLET : r < 2 ? SILVER : CYAN;
            List<Vec3> smooth = new ArrayList<>();
            for (int i = 0; i + 1 < points.size(); i++) {
                Vec3 p0 = points.get(Math.max(0, i - 1)), p1 = points.get(i), p2 = points.get(i + 1),
                        p3 = points.get(Math.min(points.size() - 1, i + 2));
                for (int step = 0; step < 3; step++) smooth.add(spline(p0, p1, p2, p3, step / 3.0));
            }
            smooth.add(points.get(points.size() - 1));
            for (int i = 0; i < smooth.size(); i++) {
                double along = i / (double) smooth.size();
                double wave = Math.sin(along * 7 - t * 1.1 + r * 1.7) * 0.16 * along;
                smooth.set(i, smooth.get(i).add(across.scale(wave)).add(0, wave * 0.6, 0));
            }
            for (int i = 0; i + 1 < smooth.size(); i++) {
                float a = 1 - i / (float) (smooth.size() - 1), b = 1 - (i + 1) / (float) (smooth.size() - 1);
                Vec3 from = smooth.get(i), to = smooth.get(i + 1);
                if (ownEyes && from.distanceTo(draw.camera()) < 1.2) continue;
                draw.line(from, to, 0.13 * a, 0.13 * b, argb(INK, 0.45f * a), argb(INK, 0.45f * b));
                draw.line(from, to, 0.05 * a, 0.05 * b, argb(color, 0.95f * a), argb(color, 0.95f * b));
            }
        }
    }

    private static Vec3 spline(Vec3 a, Vec3 b, Vec3 c, Vec3 d, double t) {
        return b.scale(2).add(c.subtract(a).scale(t))
                .add(a.scale(2).subtract(b.scale(5)).add(c.scale(4)).subtract(d).scale(t * t))
                .add(b.scale(3).subtract(c.scale(3)).add(d).subtract(a).scale(t * t * t)).scale(0.5);
    }

    /** A silver-white rune flaring around the blade: the step has flowed into the Eclipse. */
    private static void weaponRune(Draw draw, AbstractClientPlayer player, float t, float partial) {
        if (t >= RUNE_LIFE) return;
        Minecraft mc = Minecraft.getInstance();
        double side = player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
        Vec3 at;
        if (player == mc.player && mc.options.getCameraType().isFirstPerson()) {
            Vec3 ahead = player.getViewVector(partial);
            Vec3 right = ahead.cross(UP).normalize();
            Vec3 up = right.cross(ahead).normalize();
            at = draw.camera().add(ahead.scale(0.9)).add(right.scale(0.38 * side)).add(up.scale(-0.16));
        } else {
            Vec3 ahead = Vec3.directionFromRotation(0, player.yBodyRot);
            Vec3 right = new Vec3(-ahead.z, 0, ahead.x);
            at = player.getPosition(partial).add(right.scale(0.45 * side)).add(ahead.scale(0.35)).add(0, 1.25, 0);
        }
        Vec3 toCamera = draw.camera().subtract(at).normalize();
        Vec3 u = toCamera.cross(UP).normalize(), v = u.cross(toCamera).normalize();
        float fade = 1 - (t / RUNE_LIFE) * (t / RUNE_LIFE);
        double size = 0.22 * Math.min(1, 0.3 + t / 4);
        int silver = argb(SILVER, fade), violet = argb(VIOLET, fade * 0.8f);
        draw.ring(at, u, v, size * 0.9, size, silver, silver);
        draw.ring(at, u, v, size * 1.15, size * 1.3, violet, argb(VIOLET, 0));
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4 + t * 0.18, b = a + Math.PI * 0.75;
            Vec3 from = at.add(u.scale(Math.cos(a) * size * 0.9)).add(v.scale(Math.sin(a) * size * 0.9));
            Vec3 to = at.add(u.scale(Math.cos(b) * size * 0.9)).add(v.scale(Math.sin(b) * size * 0.9));
            draw.line(from, to, size * 0.018, size * 0.018, silver, silver);
        }
    }
}
