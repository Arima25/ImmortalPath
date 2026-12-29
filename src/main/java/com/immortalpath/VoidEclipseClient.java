package com.immortalpath;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Draws the Void-Severing Eclipse: ink sky, rune array, singularity, blades, torn blocks, the execution slash
 * and the burst. Everything lives in {@link #VIEWS} and {@link #SCARS}; emptying them restores the world's look.
 */
class VoidEclipseClient {
    private static final ResourceLocation ARRAY = texture("eclipse_array");
    private static final ResourceLocation SCRIPT = texture("eclipse_script");
    private static final float SKY_REACH = 48;

    // colours: ink black, silver white, deep violet, cyan
    private static final int INK = 0x05030A, SILVER = 0xE8F0FF, VIOLET = 0x7A3CE0, CYAN = 0x50E0F0;

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "textures/effect/" + name + ".png");
    }

    private record Lifted(BlockState state, Vec3 from, int born, float phase, float radius, float height) {}

    private static final class View {
        final Level level;
        final Vec3 origin, center, forward, right;
        final List<Lifted> blocks = new ArrayList<>();
        int age;

        View(Level level, Vec3 origin, Vec3 center, float yaw) {
            this.level = level;
            this.origin = origin;
            this.center = center;
            forward = Vec3.directionFromRotation(0, yaw);
            right = new Vec3(-forward.z, 0, forward.x);
        }
    }

    private static final Map<Integer, View> VIEWS = new HashMap<>();
    /** Entity id to ticks left wearing the void scar. */
    private static final Map<Integer, Integer> SCARS = new HashMap<>();

    static void start(VoidEclipse.Start start) {
        Level level = Minecraft.getInstance().level;
        if (level != null) VIEWS.put(start.caster(), new View(level, start.origin(), start.center(), start.yaw()));
    }

    static void lift(VoidEclipse.Lifted lifted) {
        View view = VIEWS.get(lifted.caster());
        if (view == null) return;
        Random random = new Random();
        for (int i = 0; i < lifted.positions().size() && view.blocks.size() < VoidEclipse.MAX_LIFTED; i++) {
            view.blocks.add(new Lifted(Block.stateById(lifted.states().get(i)),
                    Vec3.atCenterOf(BlockPos.of(lifted.positions().get(i))), view.age,
                    random.nextFloat() * Mth.TWO_PI, 3 + random.nextFloat() * 4, random.nextFloat() * 5 - 2.5f));
        }
    }

    /** True while this player is still drawing the art, before the slash has fallen. */
    static boolean casting(int caster) {
        View view = VIEWS.get(caster);
        return view != null && view.age < VoidEclipse.SLASH;
    }

    static void end(int caster) {
        VIEWS.remove(caster);
    }

    static void mark(List<Integer> ids) {
        for (int id : ids) SCARS.put(id, 160);
    }

    private static void clear() {
        VIEWS.clear();
        SCARS.clear();
    }

    static void register(IEventBus modBus) {
        modBus.addListener((RegisterGuiLayersEvent event) -> {
            event.registerBelowAll(texture("ink"), (graphics, delta) -> {
                float dark = darkness(delta.getGameTimeDeltaPartialTick(false));
                if (dark > 0) {
                    graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), argb(0x0A0618, dark * 0.35f));
                }
            });
            event.registerAboveAll(texture("impact"), (graphics, delta) -> {
                // the impact frame: white, then black. Skipped for players who turned flashes off.
                if (Minecraft.getInstance().options.hideLightningFlash().get()) return;
                for (View view : VIEWS.values()) {
                    if (near(view) <= 0) continue;
                    int age = view.age;
                    if (age >= VoidEclipse.SLASH + 2 && age < VoidEclipse.DETONATE) {
                        graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), argb(0xFFFFFF, 0.85f));
                    } else if (age >= VoidEclipse.DETONATE && age < VoidEclipse.DETONATE + 2) {
                        graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), argb(0x000000, 0.75f));
                    }
                }
            });
        });

        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tick());
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> clear());
        NeoForge.EVENT_BUS.addListener(VoidEclipseClient::render);

        NeoForge.EVENT_BUS.addListener((ViewportEvent.ComputeFogColor event) -> {
            float dark = darkness((float) event.getPartialTick());
            if (dark <= 0) return;
            event.setRed(Mth.lerp(dark, event.getRed(), 0.05f));
            event.setGreen(Mth.lerp(dark, event.getGreen(), 0.02f));
            event.setBlue(Mth.lerp(dark, event.getBlue(), 0.10f));
        });

        NeoForge.EVENT_BUS.addListener((ViewportEvent.ComputeCameraAngles event) -> {
            float partial = (float) event.getPartialTick();
            for (View view : VIEWS.values()) {
                float t = view.age + partial;
                if (t < VoidEclipse.SLASH || t > VoidEclipse.DETONATE + 16) continue;
                float strength = near(view) * (1 - (t - VoidEclipse.SLASH) / 20f) * 3
                        * Minecraft.getInstance().options.screenEffectScale().get().floatValue();
                event.setYaw(event.getYaw() + Mth.sin(t * 5.1f) * strength);
                event.setPitch(event.getPitch() + Mth.cos(t * 6.3f) * strength);
                event.setRoll(event.getRoll() + Mth.sin(t * 4.2f) * strength);
            }
        });

        // third person stance: the sword raised while the qi gathers
        NeoForge.EVENT_BUS.addListener((RenderPlayerEvent.Pre event) -> {
            View view = VIEWS.get(event.getEntity().getId());
            if (view == null || view.age >= VoidEclipse.SLASH) return;
            HumanoidModel<?> model = event.getRenderer().getModel();
            if (event.getEntity().getMainArm() == HumanoidArm.RIGHT) model.rightArmPose = HumanoidModel.ArmPose.THROW_SPEAR;
            else model.leftArmPose = HumanoidModel.ArmPose.THROW_SPEAR;
        });

        // first person stance: the blade lifted toward the middle of the view
        NeoForge.EVENT_BUS.addListener((RenderHandEvent event) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || event.getHand() != InteractionHand.MAIN_HAND) return;
            View view = VIEWS.get(mc.player.getId());
            if (view == null || view.age >= VoidEclipse.SLASH) return;
            float raise = Math.min(1, (view.age + event.getPartialTick()) / 10f);
            event.getPoseStack().translate(-0.25f * raise, 0.18f * raise, -0.1f * raise);
            event.getPoseStack().mulPose(Axis.ZP.rotationDegrees(18 * raise));
        });
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            clear();
            return;
        }
        if (mc.isPaused()) return;
        for (Iterator<Map.Entry<Integer, View>> it = VIEWS.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, View> entry = it.next();
            View view = entry.getValue();
            if (view.level != mc.level || ++view.age >= VoidEclipse.END) {
                it.remove();
            } else if (view.age == VoidEclipse.SLASH && view.level.getEntity(entry.getKey()) instanceof LivingEntity caster) {
                caster.swing(InteractionHand.MAIN_HAND);
            }
        }
        SCARS.entrySet().removeIf(entry -> {
            entry.setValue(entry.getValue() - 1);
            return entry.getValue() <= 0;
        });
    }

    /** 1 close to the cast, falling to 0 past the edge of the domain. */
    private static float near(View view) {
        double distance = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceTo(view.origin);
        return (float) Mth.clamp((SKY_REACH + 8 - distance) / 8, 0, 1);
    }

    private static float fade(float t) {
        if (t < VoidEclipse.VORTEX) return t / VoidEclipse.VORTEX;
        if (t < VoidEclipse.FADE) return 1;
        return Math.max(0, 1 - (t - VoidEclipse.FADE) / (VoidEclipse.END - VoidEclipse.FADE));
    }

    private static float darkness(float partial) {
        float dark = 0;
        for (View view : VIEWS.values()) dark = Math.max(dark, fade(view.age + partial) * near(view));
        return dark;
    }

    private static int argb(int rgb, float alpha) {
        return ((int) (Mth.clamp(alpha, 0, 1) * 255) << 24) | rgb;
    }

    // ---- drawing ----

    private static void render(RenderLevelStageEvent event) {
        boolean sky = event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY;
        if (!sky && event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER) return;
        if (VIEWS.isEmpty() && SCARS.isEmpty()) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 camera = event.getCamera().getPosition();

        // vertices are transformed here, so the shader's own view matrix must be the identity
        var stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        stack.identity();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableBlend();
        RenderSystem.disableCull();

        Matrix4f view = new Matrix4f(event.getModelViewMatrix());
        if (sky) {
            drawSky(view, darkness(partial));
        } else {
            Matrix4f world = new Matrix4f(view).translate((float) -camera.x, (float) -camera.y, (float) -camera.z);
            for (Map.Entry<Integer, View> entry : VIEWS.entrySet()) {
                drawCast(view, world, camera, entry.getValue(), entry.getKey(), partial);
            }
            drawScars(world, camera, partial);
        }

        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        stack.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    private static void glow() {
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.depthMask(false);
    }

    private static void solid() {
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(true);
    }

    private static BufferBuilder quads() {
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        return Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
    }

    private static void quad(BufferBuilder buffer, Matrix4f m, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int first, int second) {
        vertex(buffer, m, a, first);
        vertex(buffer, m, b, first);
        vertex(buffer, m, c, second);
        vertex(buffer, m, d, second);
    }

    private static void vertex(BufferBuilder buffer, Matrix4f m, Vec3 at, int color) {
        buffer.addVertex(m, (float) at.x, (float) at.y, (float) at.z).setColor(color);
    }

    private static void draw(BufferBuilder buffer) {
        var mesh = buffer.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
    }

    /** A dome of ink with slow stars, drawn over the real sky and under the land. */
    private static void drawSky(Matrix4f m, float dark) {
        if (dark <= 0) return;
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        BufferBuilder buffer = quads();
        sphere(buffer, m, Vec3.ZERO, 40, argb(0x0B0620, dark), argb(0x1C0C3A, dark));
        Random random = new Random(7);
        float time = (System.currentTimeMillis() % 100000) / 1000f;
        for (int i = 0; i < 260; i++) {
            Vec3 at = new Vec3(random.nextGaussian(), Math.abs(random.nextGaussian()), random.nextGaussian())
                    .normalize().scale(38);
            Vec3 side = at.cross(new Vec3(0, 1, 0)).normalize().scale(0.08 + random.nextFloat() * 0.12);
            Vec3 up = side.cross(at).normalize().scale(side.length());
            int color = argb(i % 5 == 0 ? CYAN : SILVER, dark * (0.5f + 0.5f * Mth.sin(time * 2 + i)));
            quad(buffer, m, at.add(side), at.add(up), at.subtract(side), at.subtract(up), color, color);
        }
        draw(buffer);
    }

    private static void sphere(BufferBuilder buffer, Matrix4f m, Vec3 center, double radius, int top, int bottom) {
        int rings = 12, segments = 24;
        for (int i = 0; i < rings; i++) {
            double a = Math.PI * i / rings, b = Math.PI * (i + 1) / rings;
            for (int j = 0; j < segments; j++) {
                double c = Math.PI * 2 * j / segments, d = Math.PI * 2 * (j + 1) / segments;
                quad(buffer, m, point(center, radius, a, c), point(center, radius, a, d),
                        point(center, radius, b, d), point(center, radius, b, c), i < rings / 2 ? top : bottom,
                        i + 1 < rings / 2 ? top : bottom);
            }
        }
    }

    private static Vec3 point(Vec3 center, double radius, double fromTop, double around) {
        return center.add(Math.sin(fromTop) * Math.cos(around) * radius, Math.cos(fromTop) * radius,
                Math.sin(fromTop) * Math.sin(around) * radius);
    }

    /** A flat ring between two radii on the plane spanned by u and v. */
    private static void ring(BufferBuilder buffer, Matrix4f m, Vec3 center, Vec3 u, Vec3 v, double inner, double outer,
                             int innerColor, int outerColor) {
        for (int i = 0; i < 48; i++) {
            double a = Math.PI * 2 * i / 48, b = Math.PI * 2 * (i + 1) / 48;
            Vec3 first = u.scale(Math.cos(a)).add(v.scale(Math.sin(a)));
            Vec3 second = u.scale(Math.cos(b)).add(v.scale(Math.sin(b)));
            quad(buffer, m, center.add(first.scale(inner)), center.add(second.scale(inner)),
                    center.add(second.scale(outer)), center.add(first.scale(outer)), innerColor, outerColor);
        }
    }

    private static void textured(Matrix4f m, ResourceLocation texture, List<Vec3[]> faces, int color) {
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, texture);
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        float[][] uv = {{0, 0}, {1, 0}, {1, 1}, {0, 1}};
        for (Vec3[] face : faces) {
            for (int i = 0; i < 4; i++) {
                buffer.addVertex(m, (float) face[i].x, (float) face[i].y, (float) face[i].z)
                        .setUv(uv[i][0], uv[i][1]).setColor(color);
            }
        }
        draw(buffer);
    }

    private static void array(Matrix4f m, Vec3 at, double half, double angle, int color) {
        Vec3 u = new Vec3(Math.cos(angle), 0, Math.sin(angle)).scale(half);
        Vec3 v = new Vec3(-Math.sin(angle), 0, Math.cos(angle)).scale(half);
        textured(m, ARRAY, List.<Vec3[]>of(new Vec3[]{at.subtract(u).subtract(v), at.add(u).subtract(v),
                at.add(u).add(v), at.subtract(u).add(v)}), color);
    }

    private static void drawCast(Matrix4f viewMatrix, Matrix4f m, Vec3 camera, View view, int casterId, float partial) {
        float t = view.age + partial;
        float fade = fade(t);
        Vec3 center = view.center;

        // 1: the rune array under the caster's feet
        glow();
        RenderSystem.enableDepthTest();
        double grow = Math.min(1, t / 20.0);
        array(m, view.origin.add(0, 0.06, 0), 4.5 * grow, t * 0.03, argb(CYAN, fade));
        array(m, view.origin.add(0, 0.09, 0), 2.6 * grow, -t * 0.07, argb(VIOLET, fade));

        // qi wound around the raised blade
        Entity caster = view.level.getEntity(casterId);
        if (caster != null && t < VoidEclipse.SLASH) {
            Vec3 hand = caster.getPosition(partial).add(view.right.scale(0.45)).add(view.forward.scale(0.35)).add(0, 1.2, 0);
            BufferBuilder buffer = quads();
            for (int strand = 0; strand < 3; strand++) {
                for (int i = 0; i < 20; i++) {
                    Vec3 a = wisp(hand, strand, i, t), b = wisp(hand, strand, i + 1, t);
                    Vec3 width = new Vec3(0, 0.05 * (1 - i / 20.0), 0);
                    int color = argb(strand == 0 ? SILVER : CYAN, (1 - i / 20f) * Math.min(1, t / 10));
                    quad(buffer, m, a.add(width), b.add(width), b.subtract(width), a.subtract(width), color, color);
                }
            }
            draw(buffer);
        }

        drawBlocks(viewMatrix, camera, view, t);

        // 2: the singularity, its ring, blades and ribbons
        if (t >= VoidEclipse.VORTEX && t < VoidEclipse.DETONATE) {
            float swell = Math.min(1, (t - VoidEclipse.VORTEX) / 25f);
            double radius = 2.2 * swell;
            RenderSystem.enableDepthTest();
            solid();
            BufferBuilder buffer = quads();
            sphere(buffer, m, center, radius, argb(INK, 1), argb(INK, 1));
            draw(buffer);

            glow();
            buffer = quads();
            sphere(buffer, m, center, radius * 1.18, argb(VIOLET, 0.25f), argb(VIOLET, 0.12f));
            // the ring is tilted off the ground
            Vec3 u = view.right;
            Vec3 v = view.forward.scale(Math.cos(0.45)).add(0, Math.sin(0.45), 0);
            ring(buffer, m, center, u, v, radius * 1.5, radius * 1.6, argb(SILVER, 0.9f), argb(VIOLET, 0.7f));
            ring(buffer, m, center, u, v, radius * 2.3, radius * 2.45, argb(CYAN, 0.6f), argb(CYAN, 0));

            for (int i = 0; i < 8; i++) {
                double a = t * 0.16 + i * Math.PI / 4;
                Vec3 out = u.scale(Math.cos(a)).add(v.scale(Math.sin(a)));
                Vec3 along = u.scale(-Math.sin(a)).add(v.scale(Math.cos(a)));
                blade(buffer, m, center.add(out.scale(radius * 2)).add(0, Mth.sin(t * 0.2f + i) * 0.3, 0),
                        along, out, 1.7 * swell);
            }
            for (int arc = 0; arc < 6; arc++) {
                for (int i = 0; i < 18; i++) {
                    Vec3 a = ribbon(center, arc, i / 18.0, t), b = ribbon(center, arc, (i + 1) / 18.0, t);
                    Vec3 width = new Vec3(0, 0.22 * Math.sin(Math.PI * (i + 0.5) / 18), 0);
                    int color = argb(arc % 2 == 0 ? SILVER : VIOLET, swell * 0.55f * (i / 18f));
                    quad(buffer, m, a.add(width), b.add(width), b.subtract(width), a.subtract(width), color, color);
                }
            }
            draw(buffer);

            List<Vec3[]> script = new ArrayList<>();
            for (int i = 0; i < 12; i++) {
                double a = t * -0.05 + i * Math.PI / 6, b = a + Math.PI / 6;
                Vec3 first = u.scale(Math.cos(a)).add(v.scale(Math.sin(a))).scale(radius * 1.95);
                Vec3 second = u.scale(Math.cos(b)).add(v.scale(Math.sin(b))).scale(radius * 1.95);
                Vec3 half = new Vec3(0, 0.3 * swell, 0);
                script.add(new Vec3[]{center.add(first).add(half), center.add(second).add(half),
                        center.add(second).subtract(half), center.add(first).subtract(half)});
            }
            textured(m, SCRIPT, script, argb(CYAN, 0.9f));
        }

        // 3: the execution slash, a single line that splits the core
        if (t >= VoidEclipse.SLASH && t < VoidEclipse.DETONATE + 6) {
            glow();
            RenderSystem.disableDepthTest();
            float reach = Math.min(1, (t - VoidEclipse.SLASH) / 3f);
            float left = 1 - Mth.clamp((t - VoidEclipse.DETONATE) / 6f, 0, 1);
            Vec3 along = view.right.add(0, 0.7, 0).normalize();
            Vec3 across = along.cross(view.forward).normalize();
            Vec3 from = center.subtract(along.scale(11));
            Vec3 to = from.add(along.scale(22 * reach));
            Vec3 middle = from.add(to).scale(0.5);
            BufferBuilder buffer = quads();
            quad(buffer, m, from, middle.add(across.scale(0.55)), to, middle.subtract(across.scale(0.55)),
                    argb(SILVER, left), argb(SILVER, left));
            quad(buffer, m, from, middle.add(across.scale(1.5)), to, middle.subtract(across.scale(1.5)),
                    argb(VIOLET, left * 0.45f), argb(VIOLET, left * 0.45f));
            draw(buffer);
        }

        if (t >= VoidEclipse.DETONATE) drawBurst(m, view, t);
    }

    /** 3 and 4: the crescent wave, the equatorial shockwave and the spears of qi. */
    private static void drawBurst(Matrix4f m, View view, float t) {
        float since = t - VoidEclipse.DETONATE;
        float left = Mth.clamp(1 - since / 40f, 0, 1);
        if (left <= 0) return;
        Vec3 center = view.center;
        float out = 1 - (float) Math.pow(1 - Math.min(1, since / 30f), 3); // fast, then slowing
        glow();
        RenderSystem.enableDepthTest();
        BufferBuilder buffer = quads();

        double wave = 2 + 22 * out;
        for (int i = 0; i < 40; i++) {
            double a = -1.35 + 2.7 * i / 40, b = -1.35 + 2.7 * (i + 1) / 40;
            quad(buffer, m, crescent(view, a, wave, wave * 0.55), crescent(view, b, wave, wave * 0.55),
                    crescent(view, b, wave, wave), crescent(view, a, wave, wave),
                    argb(VIOLET, 0), argb(SILVER, left * (float) Math.cos(a * 1.1)));
        }

        double shock = 1 + 23 * out;
        ring(buffer, m, center.add(0, -1, 0), new Vec3(1, 0, 0), new Vec3(0, 0, 1), shock * 0.82, shock,
                argb(VIOLET, 0), argb(CYAN, left * 0.9f));

        Random random = new Random(11);
        for (int i = 0; i < 28; i++) {
            Vec3 aim = new Vec3(random.nextGaussian(), random.nextGaussian() * 0.6 + 0.2, random.nextGaussian()).normalize();
            double length = (8 + random.nextDouble() * 10) * out;
            Vec3 side = aim.cross(new Vec3(0, 1, 0)).normalize().scale(0.18 * left);
            Vec3 tip = center.add(aim.scale(length));
            Vec3 tail = center.add(aim.scale(length * 0.35));
            int color = argb(i % 3 == 0 ? CYAN : SILVER, left);
            quad(buffer, m, tail, tail.add(tip).scale(0.5).add(side), tip, tail.add(tip).scale(0.5).subtract(side),
                    color, color);
        }
        draw(buffer);

        // the core collapsing into a last bright point
        if (since < 8) {
            BufferBuilder flash = quads();
            sphere(flash, m, center, 1 + since * 0.9, argb(SILVER, 0.7f * (1 - since / 8)),
                    argb(VIOLET, 0.5f * (1 - since / 8)));
            draw(flash);
        }
    }

    private static Vec3 crescent(View view, double angle, double reach, double radius) {
        // a vertical-leaning arc that bulges forward as it travels
        Vec3 up = new Vec3(0, 1, 0).scale(0.8).add(view.right.scale(0.6)).normalize();
        return view.center.add(view.forward.scale(Math.cos(angle) * radius - reach * 0.4))
                .add(up.scale(Math.sin(angle) * reach * 0.6));
    }

    private static Vec3 wisp(Vec3 hand, int strand, int i, float t) {
        double a = t * 0.45 + strand * Mth.TWO_PI / 3 + i * 0.45;
        double radius = 0.12 + i * 0.012;
        return hand.add(Math.cos(a) * radius, i * 0.065 - 0.2, Math.sin(a) * radius);
    }

    private static Vec3 ribbon(Vec3 center, int arc, double along, float t) {
        double a = arc * Math.PI / 3 + t * 0.11 + along * 2.6;
        double radius = Mth.lerp(along, 9, 2.4);
        return center.add(Math.cos(a) * radius, (arc - 2.5) * 0.7 * (1 - along), Math.sin(a) * radius);
    }

    /** A phantom sword: a long pale blade, a point, and a short guard. */
    private static void blade(BufferBuilder buffer, Matrix4f m, Vec3 at, Vec3 along, Vec3 across, double length) {
        Vec3 tip = at.add(along.scale(length * 0.6));
        Vec3 shoulder = at.add(along.scale(length * 0.3));
        Vec3 hilt = at.subtract(along.scale(length * 0.4));
        Vec3 half = across.scale(0.11);
        int bright = argb(SILVER, 0.9f), dim = argb(CYAN, 0.45f);
        quad(buffer, m, hilt.add(half), shoulder.add(half), shoulder.subtract(half), hilt.subtract(half), dim, bright);
        quad(buffer, m, shoulder.add(half), tip, tip, shoulder.subtract(half), bright, bright);
        Vec3 guard = across.scale(0.32);
        Vec3 thick = along.scale(0.07);
        quad(buffer, m, hilt.add(guard).add(thick), hilt.subtract(guard).add(thick),
                hilt.subtract(guard).subtract(thick), hilt.add(guard).subtract(thick), dim, dim);
    }

    /** The torn blocks rise from where they stood, orbit the core and are flung out by the burst. */
    private static void drawBlocks(Matrix4f viewMatrix, Vec3 camera, View view, float t) {
        if (view.blocks.isEmpty() || t >= VoidEclipse.FADE) return;
        Minecraft mc = Minecraft.getInstance();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        PoseStack pose = new PoseStack();
        pose.mulPose(viewMatrix);
        pose.translate(-camera.x, -camera.y, -camera.z);
        for (Lifted block : view.blocks) {
            float since = Math.max(0, t - block.born());
            float rise = Math.min(1, since / 25f);
            rise = rise * rise * (3 - 2 * rise);
            double angle = block.phase() + t * 0.09;
            Vec3 orbit = view.center.add(Math.cos(angle) * block.radius(), block.height(), Math.sin(angle) * block.radius());
            Vec3 at = block.from().lerp(orbit, rise);
            float size = 1 - 0.4f * rise;
            if (t > VoidEclipse.DETONATE) {
                float flung = (t - VoidEclipse.DETONATE) / (VoidEclipse.FADE - VoidEclipse.DETONATE);
                at = at.add(at.subtract(view.center).normalize().scale(flung * 16));
                size *= 1 - flung;
            }
            pose.pushPose();
            pose.translate(at.x, at.y, at.z);
            pose.mulPose(Axis.YP.rotation((float) angle * 2));
            pose.mulPose(Axis.XP.rotation(since * 0.05f + block.phase()));
            pose.scale(size, size, size);
            pose.translate(-0.5, -0.5, -0.5);
            mc.getBlockRenderer().renderSingleBlock(block.state(), pose, buffers, LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
        buffers.endBatch();
        RenderSystem.enableBlend();
        RenderSystem.disableCull();
    }

    /** Two crossed cuts of void over every survivor. */
    private static void drawScars(Matrix4f m, Vec3 camera, float partial) {
        Level level = Minecraft.getInstance().level;
        if (level == null || SCARS.isEmpty()) return;
        glow();
        RenderSystem.enableDepthTest();
        BufferBuilder buffer = quads();
        for (Map.Entry<Integer, Integer> scar : SCARS.entrySet()) {
            Entity entity = level.getEntity(scar.getKey());
            if (entity == null || !entity.isAlive()) continue;
            Vec3 at = entity.getPosition(partial).add(0, entity.getBbHeight() * 0.6, 0);
            Vec3 toCamera = camera.subtract(at).normalize();
            at = at.add(toCamera.scale(entity.getBbWidth() * 0.75));
            Vec3 side = toCamera.cross(new Vec3(0, 1, 0)).normalize().scale(0.45);
            Vec3 up = new Vec3(0, 0.45, 0);
            Vec3 width = new Vec3(0, 0.06, 0);
            int color = argb(VIOLET, Math.min(1, scar.getValue() / 20f));
            quad(buffer, m, at.subtract(side).subtract(up), at.add(width), at.add(side).add(up), at.subtract(width),
                    color, color);
            quad(buffer, m, at.subtract(side).add(up), at.add(width), at.add(side).subtract(up), at.subtract(width),
                    color, color);
        }
        draw(buffer);
    }
}
