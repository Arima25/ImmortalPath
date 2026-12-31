package com.immortalpath;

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
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Acts out what champions do: whole-body poses for every move, and trails, walls of force, pillars and cracks
 * with real height. Purely for show; the server alone decides what is hit.
 */
class ChoreoClient {
    private static final int MAX_EFFECTS = 40;

    // ---- poses ----

    /** Arm angles in radians (x below zero raises the arm forward), then the body: twist, lean, lift, spin, stride, nod. */
    record Pose(float w, float rx, float ry, float rz, float lx, float ly, float lz, float twist, float lean, float lift,
                float spin, float leg, float head) {
        static final Pose NONE = new Pose(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);

        static Pose of(double rx, double ry, double rz, double lx, double ly, double lz, double twist, double lean,
                       double lift, double spin, double leg) {
            return new Pose(1, (float) rx, (float) ry, (float) rz, (float) lx, (float) ly, (float) lz, (float) twist,
                    (float) lean, (float) lift, (float) spin, (float) leg, 0);
        }

        static Pose mix(Pose a, Pose b, float k) {
            // blending with the resting pose only changes how strongly the other one shows
            if (a.w < 0.01f) return b.withWeight(b.w * k);
            if (b.w < 0.01f) return a.withWeight(a.w * (1 - k));
            return new Pose(Mth.lerp(k, a.w, b.w), Mth.lerp(k, a.rx, b.rx), Mth.lerp(k, a.ry, b.ry), Mth.lerp(k, a.rz, b.rz),
                    Mth.lerp(k, a.lx, b.lx), Mth.lerp(k, a.ly, b.ly), Mth.lerp(k, a.lz, b.lz), Mth.lerp(k, a.twist, b.twist),
                    Mth.lerp(k, a.lean, b.lean), Mth.lerp(k, a.lift, b.lift), Mth.lerp(k, a.spin, b.spin),
                    Mth.lerp(k, a.leg, b.leg), Mth.lerp(k, a.head, b.head));
        }

        Pose withWeight(float weight) {
            return new Pose(weight, rx, ry, rz, lx, ly, lz, twist, lean, lift, spin, leg, head);
        }

        /** The same stance with any whole turns already made taken out, so blending never unwinds them. */
        Pose unwound() {
            return new Pose(w, rx, ry, rz, lx, ly, lz, twist, lean, lift, spin - Math.round(spin), leg, head);
        }
    }

    private static final Pose KNEEL = new Pose(1, 0.4f, 0, 0.3f, 0.3f, 0, -0.3f, 0, 28, -0.45f, 0, 1.1f, 0.6f);

    /** The pose that warns of a blow and the pose that delivers it. */
    private static Pose[] poses(String move, int beat, int shape, boolean parry) {
        boolean back = beat % 2 == 1;
        return switch (move) {
            // the Sealed Celestial: he mostly floats, so his whole body leans with the spell
            case "qing_rise" -> pair(Pose.of(-0.4, 0, 0.5, -0.4, 0, -0.5, 0, -6, 0.5, 0, 0.05),
                    Pose.of(-2.9, 0, 0.4, -0.6, 0, -0.7, 0, -10, 0.6, 0, 0.1));
            case "qing_ascend" -> pair(Pose.of(-3.0, 0, 0.25, 0.5, 0, -0.5, 0, -14, 0.3, 0, 0.25),
                    Pose.of(-3.0, 0, 0.25, 0.5, 0, -0.5, 0, -14, 0.3, 0, 0.25));
            case "qing_unsealed" -> pair(Pose.of(0.3, 0, 1.5, 0.3, 0, -1.5, 0, -24, 0.4, 0, 0.12),
                    Pose.of(-0.2, 0, 1.9, -0.2, 0, -1.9, 0, -28, 0.5, 0, 0.15));
            case "qing_madness" -> pair(Pose.of(-2.5, -0.5, 0.2, -2.5, 0.5, -0.2, 0, 34, -0.35, 0, 0.7),
                    Pose.of(-2.5, -0.5, 0.2, -2.5, 0.5, -0.2, 0, 34, -0.35, 0, 0.7));
            case "qing_fall" -> pair(Pose.of(-0.5, -0.2, 0.2, -0.5, 0.2, -0.2, 0, 16, -0.4, 0, 0.9),
                    Pose.of(-0.5, -0.2, 0.2, -0.5, 0.2, -0.2, 0, 16, -0.4, 0, 0.9));
            case "qing_slash" -> pair(Pose.of(-2.4, 0.8, 0.9, -0.7, 0.2, -0.4, 1.2, -8, 0.1, 0, -0.4),
                    Pose.of(-1.3, -0.7, -0.2, 0.6, 0, -0.6, -1.0, 18, -0.1, 0, 0.7));
            case "qing_pursuit" -> pair(Pose.of(0.8, 0, 0.3, -1.5, 0.1, 0, 0.7, 20, 0, 0, 0.5),
                    Pose.of(-1.6, -0.1, 0, 0.9, 0, -0.4, -0.4, 68, 0.1, 0, 0.2));
            case "qing_wind" -> pair(Pose.of(-0.7, -0.8, 0, -1.4, -0.6, 0, -1.1, 4, 0.1, 0, 0.2),
                    Pose.of(-1.5, 0.9, 0.4, -1.5, 0, -1.3, 1.1, -6, 0.2, 0, -0.3));
            case "qing_rain" -> pair(Pose.of(-0.5, 0, 0.4, -3.0, 0, -0.1, 0, -14, 0.2, 0, 0.1),
                    Pose.of(-0.5, 0, 0.4, -1.7, 0.2, 0, 0, 12, 0.1, 0, 0.4));
            case "qing_arsenal" -> pair(Pose.of(-1.5, 0, 1.4, -1.5, 0, -1.4, 0, -12, 0.3, 0, 0.1),
                    Pose.of(-1.6, -0.1, 0, -1.6, 0.1, 0, 0, 20, 0.2, 0, 0.5));
            case "qing_collapse" -> pair(Pose.of(-3.1, -0.2, 0, -3.1, 0.2, 0, 0, -24, 0.8, 0, 0.3),
                    Pose.of(-0.5, -0.3, 0, -0.5, 0.3, 0, 0, 40, -0.4, 0, 0.9));
            case "qing_moon" -> pair(Pose.of(-2.7, 0, 0.7, -2.7, 0, -0.7, 0, -22, 0.3, 0, 0.05),
                    Pose.of(-3.1, 0, 0.1, -3.1, 0, -0.1, 0, -16, 0.4, 0, 0.05));
            case "qing_confinement" -> pair(Pose.of(-1.4, -0.5, 0, -1.7, 0.4, 0, -0.2, 2, 0.1, 0, 0.1),
                    Pose.of(-0.3, 0, 0.4, -1.9, 0.7, 0, 0.4, 8, 0.1, 0, 0.3));
            case "qing_monoliths" -> pair(Pose.of(-0.2, 0, 1.0, -0.2, 0, -1.0, 0, 18, 0, 0, 0.3),
                    Pose.of(-2.9, 0, 0.6, -2.9, 0, -0.6, 0, -18, 0.3, 0, 0.2));
            case "qing_clear_skies" -> pair(Pose.of(-3.1, 0, 0, 0.2, 0, -0.3, 0, -4, 0.2, 0, 0),
                    Pose.of(-3.1, 0, 0, 0.2, 0, -1.2, 0, -12, 0.4, 0, 0.1));
            case "qing_nether" -> pair(Pose.of(-0.4, 0.2, 0.2, -0.9, -0.6, 0, 0.6, 24, -0.1, 0, 0.5),
                    Pose.of(-0.4, 0, 0.7, -2.4, 0, -0.6, -0.4, -10, 0.2, 0, 0.2));
            case "qing_ice_seal" -> pair(Pose.of(-1.5, -0.75, 0, -1.5, 0.75, 0, 0, 14, 0, 0, 0.15),
                    Pose.of(-0.9, 0, 1.5, -0.9, 0, -1.5, 0, -14, 0.3, 0, 0.1));
            case "qing_extinction" -> pair(Pose.of(-3.1, -0.15, 0, -3.0, 0.25, 0, 0, -12, 0.6, 0, 0.1),
                    Pose.of(-0.9, -0.2, 0, -0.9, 0.25, 0, 0, 46, 0, 0, 0.7));
            case "dao_cleave" -> back
                    ? pair(Pose.of(-0.9, -1.2, 0, -0.6, 0, -0.3, -0.9, 8, -0.1, 0, 0.4),
                            Pose.of(-1.6, 0.9, 0.7, 0.3, 0, -0.5, 0.9, 12, -0.15, 0, -0.4))
                    : pair(Pose.of(-2.8, 0.4, 0.6, -1.1, 0.4, 0, 0.8, -8, 0, 0, 0.3),
                            Pose.of(-0.5, -0.8, -0.2, 0.4, 0, -0.4, -0.9, 18, -0.2, 0, 0.6));
            case "staff_sweep" -> pair(Pose.of(-1.2, -0.3, 0.2, -1.1, 0.8, 0, 1.3, 10, -0.3, 0, 0.7),
                    Pose.of(-1.55, 0.2, 0.3, -1.5, 0.5, -0.2, -0.3, 14, -0.25, 1, 0.5));
            case "staff_slam" -> pair(Pose.of(-3.05, -0.2, 0, -3.05, 0.3, 0, 0, -22, 0.2, 0, 0.3),
                    Pose.of(-0.55, -0.25, 0, -0.55, 0.35, 0, 0, 42, -0.4, 0, 0.8));
            case "dao_rush" -> pair(Pose.of(0.9, 0, 0.35, -1.4, 0.3, 0, 1.0, 22, -0.35, 0, 0.8),
                    Pose.of(-1.65, -0.1, 0, 0.8, 0, -0.5, -0.6, 34, -0.3, 0, 0.9));
            case "art_fire_pillars" -> pair(Pose.of(-2.6, 0, 1.3, -2.6, 0, -1.3, 0, -10, 0.45, 0, 0.1),
                    Pose.of(-0.3, 0, 0.5, -0.3, 0, -0.5, 0, 28, -0.35, 0, 0.7));
            case "art_flame_serpent" -> pair(Pose.of(-0.6, -0.9, 0, -0.7, -0.1, 0, -1.0, 6, -0.3, 0, 0.6),
                    Pose.of(-1.6, -0.25, 0, -1.6, 0.25, 0, 0.1, 18, -0.15, 0, 0.8));
            case "dao_cinder_trail" -> back
                    ? pair(Pose.of(-3.1, 0.2, 0.2, -2.2, 0, -0.6, 0.3, -20, 0.9, 0, -0.3),
                            Pose.of(-0.35, -0.4, 0, -0.2, 0, -0.6, -0.4, 40, -0.4, 0, 0.8))
                    // the blade is sheathed at the hip before the dash
                    : pair(Pose.of(-0.5, -1.0, 0, -0.6, -0.2, 0, -1.1, 30, -0.45, 0, 1.0),
                            Pose.of(-1.55, 0.95, 0.9, 0.4, 0, -0.7, 1.1, 22, -0.3, 0, 0.9));
            case "furnace_heaven" -> switch (beat) {
                case 0 -> pair(Pose.of(-3.1, 0, 0.3, -3.1, 0, -0.3, 0, -16, 1.1, 0, -0.2),
                        Pose.of(-0.4, -0.3, 0, -0.4, 0.3, 0, 0, 40, -0.4, 0, 0.9));
                case 1 -> pair(Pose.of(-1.4, -1.1, 0, -1.0, -0.4, 0, -1.3, 12, -0.35, 0, 0.8),
                        Pose.of(-1.5, 0.6, 0.8, -1.0, 0, -0.9, 0.3, 14, -0.25, 1, 0.5));
                case 2 -> pair(Pose.of(-1.6, 1.0, 0.8, -1.0, 0, -0.5, 1.3, 12, -0.35, 0, -0.8),
                        Pose.of(-1.5, -0.7, -0.2, -0.8, 0, -1.0, -0.3, 14, -0.25, -1, -0.5));
                default -> pair(Pose.of(-3.1, 0.3, 0.4, -2.8, -0.3, -0.4, 0.4, -26, 1.7, 0, -0.5),
                        Pose.of(-0.2, -0.2, 0, -0.2, 0.2, 0, 0, 52, -0.5, 0, 1.0));
            };
            case "staff_reverse" -> pair(Pose.of(-1.4, -0.8, 0, -1.0, 0, 0, -0.5, 10, -0.2, 0, 0.4),
                    Pose.of(1.35, 0, 0.3, 0.9, 0, -0.3, 0.5, 30, -0.3, 0, -0.7));
            case "dao_flying_ember" -> pair(Pose.of(-3.0, 0.6, 0.8, -1.5, 0.2, 0, 1.3, -14, 0.15, 0, -0.5),
                    Pose.of(-1.2, -0.6, -0.2, 0.6, 0, -0.5, -1.0, 30, -0.3, 0, 0.9));
            case "twin_fang" -> back
                    ? pair(Pose.of(-1.3, -1.2, 0, -1.2, 0, 0, -1.2, 10, -0.35, 0, 0.8),
                            Pose.of(-1.5, 0.3, 0.6, -1.4, 0.3, -0.3, 0.2, 14, -0.25, 1, 0.5))
                    // held high for a long breath: the feint
                    : pair(Pose.of(-3.0, 0, 0.9, -0.4, 0, -0.9, 0.5, -14, 0.1, 0, 0.2),
                            Pose.of(-0.6, -0.7, 0, 0.2, 0, -0.4, -0.8, 20, -0.2, 0, 0.6));
            // Thunder Lord Kang
            // a greatsword, raised over the shoulder in both hands and brought down
            case "thunder_palm" -> pair(Pose.of(-2.8, 0.3, 0.5, -2.5, 0.6, 0, 0.9, -10, -0.1, 0, 0.6),
                    Pose.of(-0.8, -0.5, 0, -0.9, 0.3, 0, -0.7, 28, -0.25, 0, 0.8));
            // the blade lifted point down, then driven into the floor
            case "thunder_stamp" -> pair(Pose.of(-2.9, -0.3, 0, -2.9, 0.3, 0, 0, -10, 0.1, 0, 0.4),
                    Pose.of(-0.9, -0.4, 0, -0.9, 0.4, 0, 0, 26, -0.4, 0, 0.7));
            // palms open and low, eyes down, carried up by the storm
            case "thunder_heaven" -> pair(Pose.of(-0.35, 0, 1.05, -0.35, 0, -1.05, 0, -6, 0, 0, 0),
                    Pose.of(-0.35, 0, 1.05, -0.35, 0, -1.05, 0, -6, 0, 0, 0));
            case "thunder_step" -> pair(Pose.of(0.7, 0, 0.5, 0.7, 0, -0.5, 0, 28, -0.5, 0, 1.0),
                    Pose.of(0.7, 0, 0.5, 0.7, 0, -0.5, 0, 28, -0.5, 0, 1.0));
            case "thunder_swipe" -> pair(Pose.of(-1.4, 1.0, 0.8, -0.6, 0, -0.4, 1.1, 6, -0.15, 0, 0.5),
                    Pose.of(-1.5, -0.9, -0.2, 0.3, 0, -0.5, -1.0, 16, -0.2, 0, 0.7));
            case "thunder_guard" -> pair(Pose.of(-1.5, -0.7, 0, -1.5, 0.7, 0, 0, -4, -0.1, 0, 0.3),
                    Pose.of(-1.6, 0.6, 1.2, -1.6, -0.6, -1.2, 0, -14, 0, 0, 0.3));
            case "thunder_axis" -> pair(Pose.of(0, 0, 1.55, 0, 0, -1.55, 0, -6, 0.6, 0, 0.1),
                    Pose.of(0, 0, 1.55, 0, 0, -1.55, 0, -6, 0.6, 0, 0.1));
            case "thunder_point" -> pair(Pose.of(-3.1, 0, 0.1, 0.3, 0, -0.3, 0.2, -10, 0, 0, 0.2),
                    Pose.of(-1.2, -0.2, 0, 0.3, 0, -0.3, -0.3, 14, -0.1, 0, 0.4));
            case "thunder_judgment" -> pair(Pose.of(-3.0, 0, 0.5, -3.0, 0, -0.5, 0, -14, 1.6, 0, -0.2),
                    Pose.of(-0.4, -0.3, 0, -0.4, 0.3, 0, 0, 36, -0.35, 0, 0.9));
            case "thunder_ascend" -> pair(Pose.of(-0.5, 0, 1.9, -0.5, 0, -1.9, 0, -16, 0, 0, 0.15),
                    Pose.of(-0.5, 0, 1.9, -0.5, 0, -1.9, 0, -16, 0, 0, 0.15));
            case "thunder_kneel", "thunder_stagger" -> pair(KNEEL, KNEEL);
            // the Azure Tiger: fists, from a deep horse stance
            case "azure_hook" -> pair(Pose.of(-0.7, 0.2, 0.5, -1.3, -0.3, -1.1, -0.9, 8, -0.3, 0, 0.9),
                    Pose.of(-1.6, 0.3, 0, -1.5, 0.9, -0.4, 0.9, 12, -0.3, 0, 0.9));
            case "azure_palm" -> pair(Pose.of(0.5, 0, 0.4, -1.4, 0.3, 0, 0.8, 4, -0.3, 0, 0.8),
                    Pose.of(-1.6, -0.1, 0, 0.6, 0, -0.5, -0.7, 22, -0.35, 0, 1.0));
            case "azure_kick" -> pair(Pose.of(-0.9, 0, 0.8, -0.9, 0, -0.8, 0.6, -10, 0, 0, 0.3),
                    Pose.of(-0.4, 0, 1.4, -0.4, 0, -1.4, 0, -22, 0.25, 1, 1.4));
            case "azure_axe" -> pair(Pose.of(-2.9, 0, 0.5, -2.9, 0, -0.5, 0, -24, 0.4, 0, 1.4),
                    Pose.of(-0.5, 0, 0.6, -0.5, 0, -0.6, 0, 38, -0.4, 0, 1.2));
            case "azure_fortify" -> pair(Pose.of(-1.5, -0.8, 0, -1.5, 0.8, 0, 0, 6, -0.4, 0, 0.9),
                    Pose.of(-1.5, -0.8, 0, -1.5, 0.8, 0, 0, 6, -0.4, 0, 0.9));
            case "azure_stomp" -> pair(Pose.of(-0.6, 0, 1.0, -0.6, 0, -1.0, 0, -12, 0.35, 0, 1.3),
                    Pose.of(-0.2, 0, 0.8, -0.2, 0, -0.8, 0, 30, -0.5, 0, 1.0));
            case "azure_grab" -> pair(Pose.of(-0.9, 0.2, 0.7, -0.9, -0.2, -0.7, 0, 10, -0.2, 0, 0.7),
                    Pose.of(-1.6, -0.3, 0, -1.6, 0.3, 0, 0, 24, -0.25, 0, 0.9));
            case "azure_crouch" -> pair(Pose.of(0.7, 0, 0.3, -0.9, 0.5, 0, 1.0, 26, -0.55, 0, 1.1),
                    Pose.of(0.7, 0, 0.3, -0.9, 0.5, 0, 1.0, 26, -0.55, 0, 1.1));
            case "azure_uppercut" -> pair(Pose.of(0.7, 0, 0.3, -0.9, 0.5, 0, 1.0, 26, -0.55, 0, 1.1),
                    Pose.of(-3.05, 0, 0.1, 0.5, 0, -0.5, -0.9, -18, 0.3, 1, 0.4));
            case "azure_guard" -> pair(Pose.of(-1.8, -0.9, 0, -1.8, 0.9, 0, 0, 6, -0.25, 0, 0.7),
                    Pose.of(-1.8, -0.9, 0, -1.8, 0.9, 0, 0, 6, -0.25, 0, 0.7));
            case "azure_flowers" -> pair(Pose.of(-1.3, -0.6, 0.6, -1.3, 0.6, -0.6, 0, -8, 0, 0, 0.3),
                    Pose.of(-1.3, -0.6, 0.6, -1.3, 0.6, -0.6, 0, -8, 0, 0, 0.3));
            case "azure_haymaker" -> pair(Pose.of(0.9, 0, 0.5, -1.5, 0.3, 0, 1.4, 4, -0.4, 0, 1.0),
                    Pose.of(-1.6, -0.3, 0, 0.8, 0, -0.6, -1.2, 26, -0.35, 0, 1.0));
            case "azure_leap" -> pair(Pose.of(-3.0, 0, 0.3, 0.4, 0, -0.4, 0.3, -14, 0.2, 0, 0.8),
                    Pose.of(-3.0, 0, 0.3, 0.4, 0, -0.4, 0.3, -14, 0.2, 0, 0.8));
            case "azure_dive" -> pair(Pose.of(-2.6, 0, 0.2, 0.8, 0, -0.7, 0.4, 44, 0, 0, 0.5),
                    Pose.of(-0.5, -0.2, 0, 0.6, 0, -0.9, 0.3, 40, -0.5, 0, 1.1));
            case "azure_charge" -> pair(Pose.of(0.8, 0, 0.7, 0.8, 0, -0.7, 0, -6, -0.35, 0, 0.9),
                    Pose.of(0.8, 0, 0.7, 0.8, 0, -0.7, 0, -6, -0.35, 0, 0.9));
            case "azure_beam" -> pair(Pose.of(-1.57, -0.35, 0, -1.57, 0.35, 0, 0, 10, -0.3, 0, 1.0),
                    Pose.of(-1.57, -0.35, 0, -1.57, 0.35, 0, 0, 10, -0.3, 0, 1.0));
            case "azure_wipe" -> pair(Pose.of(-2.2, -0.8, 0, 0.1, 0, -0.2, 0, -4, 0, 0, 0.2),
                    Pose.of(-2.2, -0.8, 0, 0.1, 0, -0.2, 0, -4, 0, 0, 0.2));
            case "azure_kneel" -> pair(KNEEL, KNEEL);
            // the Ghost Devil: silk and strings, then the blade
            case "ghost_pluck" -> pair(Pose.of(-1.0,0.4,0,-1.2,0.8,0,0.3,4,0,0,0.3),
                    Pose.of(-1.1,0.1,0,-1.2,0.8,0,-0.2,6,0,0,0.3));
            case "ghost_strum" -> pair(Pose.of(-1.6,0.5,0.4,-1.2,0.9,0,0.6,-6,0,0,0.4),
                    Pose.of(-0.6,-0.6,-0.5,-1.3,0.7,0,-0.7,12,-0.1,0,0.6));
            case "ghost_arpeggio" -> pair(Pose.of(-2.3,0.3,0.8,-2.3,-0.3,-0.8,0,-12,0.5,0,0.2),
                    Pose.of(-2.3,0.3,0.8,-2.3,-0.3,-0.8,0,-12,0.5,0,0.2));
            case "ghost_lean" -> pair(Pose.of(0.8,0,0.5,-0.9,0.4,0,0.9,30,-0.4,0,1.2),
                    Pose.of(0.8,0,0.5,-0.9,0.4,0,0.9,30,-0.4,0,1.2));
            case "ghost_slash" -> pair(Pose.of(-1.7,-1.0,0.3,-0.5,0,-0.6,-1.1,8,-0.3,0,1.0),
                    Pose.of(-1.4,1.1,0.2,0.5,0,-0.7,1.1,16,-0.35,0,1.0));
            case "ghost_raise" -> pair(Pose.of(-3.0,0,0.2,-0.6,0,-0.9,0,-14,0.15,0,0.5),
                    Pose.of(-3.0,0,0.2,-0.6,0,-0.9,0,-14,0.15,0,0.5));
            case "ghost_thrust" -> pair(Pose.of(-1.3,0.2,0,0.4,0,-0.4,0.9,6,-0.35,0,1.1),
                    Pose.of(-1.6,-0.1,0,0.7,0,-0.6,-0.8,24,-0.35,0,1.1));
            case "ghost_grasp" -> pair(Pose.of(-0.9,0.3,0.8,-0.9,-0.3,-0.8,0,-10,0,0,0.4),
                    Pose.of(-1.7,-0.3,0,-1.7,0.3,0,0,20,-0.25,0,0.8));
            case "ghost_guillotine" -> pair(Pose.of(-3.1,-0.3,0,-3.1,0.3,0,0,-24,0.4,0,0.6),
                    Pose.of(-0.5,-0.2,0,-0.5,0.2,0,0,46,-0.55,0,1.3));
            case "ghost_snap" -> pair(Pose.of(-1.2,0.2,0.9,-1.2,-0.2,-0.9,0,-18,0.1,0,0.3),
                    Pose.of(-2.0,0.4,1.2,-2.0,-0.4,-1.2,0,-24,0.3,0,0.3));
            case "ghost_stab" -> pair(Pose.of(0.6,0,0.4,-0.9,0.5,0,0.8,10,-0.3,0,0.9),
                    Pose.of(-1.6,0,0,-1.0,0.6,0,-0.6,26,-0.3,0,0.9));
            case "ghost_kneel" -> pair(KNEEL, KNEEL);
            default -> generic(beat, shape, parry);
        };
    }

    /** Poses for moves that have none of their own yet, chosen by the shape they strike. */
    private static Pose[] generic(int beat, int shape, boolean parry) {
        float side = beat % 2 == 0 ? 1 : -1;
        return switch (Moves.Shape.values()[Mth.clamp(shape, 0, Moves.Shape.values().length - 1)]) {
            case CONE -> pair(Pose.of(-2.4, 0.5 * side, 0.6, -0.9, 0, -0.3, 0.8 * side, -6, 0, 0, 0.3),
                    Pose.of(-0.8, -0.8 * side, 0, 0.3, 0, -0.4, -0.8 * side, 16, -0.2, 0, 0.6));
            case LINE -> pair(Pose.of(0.8, 0, 0.3, -1.4, 0.3, 0, 0.9, 16, -0.3, 0, 0.7),
                    Pose.of(-1.6, -0.1, 0, 0.6, 0, -0.4, -0.5, 30, -0.25, 0, 0.9));
            case CIRCLE -> parry
                    ? pair(Pose.of(-1.3, -0.9, 0, -1.0, 0.4, 0, -1.2, 10, -0.3, 0, 0.6),
                            Pose.of(-1.5, 0.4, 0.8, -1.2, 0, -0.8, 0.2, 12, -0.2, side, 0.5))
                    : pair(Pose.of(-3.0, -0.2, 0, -3.0, 0.2, 0, 0, -20, 0.4, 0, 0.2),
                            Pose.of(-0.4, -0.2, 0, -0.4, 0.2, 0, 0, 40, -0.4, 0, 0.8));
            case RING -> pair(Pose.of(-3.0, 0, 0.8, -0.6, 0, -1.2, 0, -10, 0.3, 0, 0.2),
                    Pose.of(-2.9, 0, 0.3, -1.4, 0, -1.3, 0, 6, 0.1, 1, 0.2));
            case SPOT -> pair(Pose.of(-2.9, 0.1, 0.5, -0.9, 0, -0.5, 0.2, -12, 0.2, 0, 0.2),
                    Pose.of(-1.5, -0.3, 0, -0.5, 0, -0.6, -0.3, 14, -0.1, 0, 0.5));
        };
    }

    private static Pose[] pair(Pose gather, Pose strike) {
        return new Pose[]{gather, strike};
    }

    // ---- what each champion is doing ----

    private static final class Act {
        Choreo.Cue cue, next;
        Pose from = Pose.NONE;
        long start;
    }

    private static final Map<Integer, Act> ACTS = new HashMap<>();

    static void accept(Choreo.Cue cue) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        long now = level.getGameTime();
        if (cue.phase() == Choreo.SCORCH) {
            add(new Fx(cue, cue.ticks()));
            return;
        }
        Act act = ACTS.computeIfAbsent(cue.entity(), id -> new Act());
        // the warning for the next blow of a string waits until this one has been swung
        if (cue.phase() == Choreo.GATHER && act.cue != null && now - act.start < 6
                && (act.cue.phase() == Choreo.STRIKE || act.cue.phase() == Choreo.POSE)) {
            act.next = cue;
        } else {
            turn(act, cue, now);
        }
        if (cue.phase() == Choreo.STRIKE) strike(level, cue);
    }

    private static void turn(Act act, Choreo.Cue cue, long now) {
        act.from = pose(act, now, 0).unwound();
        act.cue = cue;
        act.next = null;
        act.start = now;
    }

    private static float smooth(float k) {
        k = Mth.clamp(k, 0, 1);
        return k * k * (3 - 2 * k);
    }

    private static int hold(Choreo.Cue cue) {
        return cue.power() >= 1.2f ? 7 : 4;
    }

    private static Pose pose(Act act, long now, float partial) {
        Choreo.Cue cue = act.cue;
        if (cue == null) return Pose.NONE;
        float t = Math.max(0, now - act.start + partial);
        switch (cue.phase()) {
            case Choreo.GATHER -> {
                Pose target = poses(cue.move(), cue.beat(), cue.shape(), cue.parry())[0];
                Pose pose = Pose.mix(act.from, target, smooth(t / Math.max(3, Math.min(10, cue.ticks() * 0.6f))));
                // a tremor just before the blow: the moment to read a parry or a roll from
                if (cue.ticks() - t < 6 && t < cue.ticks()) {
                    float shake = Mth.sin(t * 9) * 0.07f;
                    pose = new Pose(pose.w, pose.rx + shake, pose.ry, pose.rz, pose.lx + shake, pose.ly, pose.lz,
                            pose.twist, pose.lean, pose.lift, pose.spin, pose.leg, pose.head);
                }
                // poses sent on their own have no strike to end them
                if (cue.move().startsWith("thunder_") || cue.move().startsWith("azure_") || cue.move().startsWith("ghost_") || cue.move().startsWith("qing_")) {
                    float out = smooth((t - cue.ticks() - 3) / 8);
                    if (out > 0) return Pose.mix(pose.unwound(), Pose.NONE, out);
                }
                return pose;
            }
            case Choreo.STRIKE, Choreo.POSE -> {
                Pose target = poses(cue.move(), cue.beat(), cue.shape(), cue.parry())[1];
                Pose pose = Pose.mix(act.from, target, smooth(t / 3));
                float out = smooth((t - 3 - hold(cue)) / 10);
                return out <= 0 ? pose : Pose.mix(pose.unwound(), Pose.NONE, out);
            }
            case Choreo.STAGGER -> {
                Pose pose = Pose.mix(act.from, KNEEL, smooth(t / 5));
                float out = smooth((t - cue.ticks() + 8) / 8);
                return out <= 0 ? pose : Pose.mix(pose, Pose.NONE, out);
            }
            default -> {
                return Pose.mix(act.from, Pose.NONE, smooth(t / 6));
            }
        }
    }

    /** Champions sink to their knees when beaten. */
    static boolean kneels(Entity entity) {
        String path = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath();
        return path.equals("thunder_elder") || path.equals("loom_elder") || path.equals("ghost_elder") || path.equals("qing_xu")
                || Moves.set(path) != null;
    }

    static Pose poseOf(LivingEntity entity, float partial) {
        // a beaten champion sinks to its knees instead of toppling over
        if (entity.deathTime > 0) {
            boolean champion = kneels(entity);
            return champion ? Pose.mix(Pose.NONE, KNEEL, smooth((entity.deathTime + partial) / 8)) : Pose.NONE;
        }
        Act act = ACTS.get(entity.getId());
        return act == null ? Pose.NONE : pose(act, entity.level().getGameTime(), partial);
    }

    /** A player's skeleton that takes whatever pose its champion is in. */
    static class FighterModel<T extends LivingEntity> extends HumanoidModel<T> {
        FighterModel(ModelPart root) {
            super(root);
        }

        @Override
        public void setupAnim(T entity, float swing, float amount, float age, float yaw, float pitch) {
            // the parts are shared between fighters, so put the shoulders back before anything else
            rightArm.x = -5;
            leftArm.x = 5;
            rightArm.z = leftArm.z = 0;
            super.setupAnim(entity, swing, amount, age, yaw, pitch);
            if (entity instanceof ThunderLord lord && lord.seated()) {
                ThunderLordClient.lounge(this);
                return;
            }
            if (entity instanceof NirvanaBossEntity boss && boss.seated()) {
                NirvanaBossClient.seat(this);
                return;
            }
            Pose pose = poseOf(entity, age - entity.tickCount);
            if (pose.w <= 0.01f) return;
            float w = pose.w;
            blend(rightArm, w, pose.rx, pose.ry, pose.rz);
            blend(leftArm, w, pose.lx, pose.ly, pose.lz);
            body.yRot = Mth.lerp(w, body.yRot, pose.twist * 0.6f);
            // the shoulders turn with the chest
            rightArm.x = -Mth.cos(body.yRot) * 5;
            rightArm.z = Mth.sin(body.yRot) * 5;
            leftArm.x = Mth.cos(body.yRot) * 5;
            leftArm.z = -Mth.sin(body.yRot) * 5;
            rightLeg.xRot = Mth.lerp(w, rightLeg.xRot, -pose.leg);
            leftLeg.xRot = Mth.lerp(w, leftLeg.xRot, pose.leg);
            head.xRot += pose.head * w;
            hat.copyFrom(head);
        }

        private static void blend(ModelPart arm, float w, float x, float y, float z) {
            arm.xRot = Mth.lerp(w, arm.xRot, x);
            arm.yRot = Mth.lerp(w, arm.yRot, y);
            arm.zRot = Mth.lerp(w, arm.zRot, z);
        }
    }

    /** The whole-body part of a pose; called after the renderer has turned the model to face. */
    static void body(LivingEntity entity, PoseStack stack, float partial) {
        // cross-legged, he is only half as tall
        if (entity instanceof NirvanaBossEntity boss && boss.seated()) stack.translate(0, -0.57, 0);
        Pose pose = poseOf(entity, partial);
        if (pose.w <= 0.01f) return;
        stack.translate(0, pose.lift * pose.w, 0);
        stack.mulPose(Axis.YP.rotationDegrees(pose.spin * 360 * pose.w));
        stack.mulPose(Axis.XP.rotationDegrees(-pose.lean * pose.w));
    }

    // ---- effects ----

    private static final class Fx {
        final Choreo.Cue cue;
        final int life, main, accent;
        int age;

        Fx(Choreo.Cue cue, int life) {
            this.cue = cue;
            this.life = life;
            int[] colors = palette(cue.entity());
            main = colors[0];
            accent = colors[1];
        }
    }

    private static final List<Fx> EFFECTS = new ArrayList<>();
    private static ClientLevel world;
    private static int shake, tint;
    private static int tintColor;

    private static void add(Fx fx) {
        if (EFFECTS.size() >= MAX_EFFECTS) EFFECTS.remove(0);
        EFFECTS.add(fx);
    }

    private static String kind(int entity) {
        ClientLevel level = Minecraft.getInstance().level;
        Entity found = level == null ? null : level.getEntity(entity);
        return found == null ? "" : BuiltInRegistries.ENTITY_TYPE.getKey(found.getType()).getPath();
    }

    /** Each champion's main colour and accent. White and red stay with the warnings on the ground. */
    private static int[] palette(int entity) {
        return switch (kind(entity)) {
            case "sect_master" -> new int[]{0xff6a14, 0xffd45a};
            case "heart_mirror" -> new int[]{0x1a0c28, 0xb01838};
            case "frost_elder" -> new int[]{0x6fc8ff, 0xd8f4ff};
            case "iron_elder" -> new int[]{0xa8824e, 0xf0dcac};
            case "bandit_chieftain" -> new int[]{0x8a8f98, 0xc03030};
            case "loom_elder" -> new int[]{0x22b8f0, 0xbff2ff};
            case "thunder_elder" -> new int[]{0x9a6cff, 0xffe25a};
            case "lantern_elder" -> new int[]{0x2a1c48, 0x66ffc8};
            case "jade_python" -> new int[]{0x3f9c4f, 0xc8f070};
            case "thunderbird" -> new int[]{0x4a86e8, 0xd8ecff};
            default -> new int[]{0x8c7c68, 0xe0d4bc};
        };
    }

    private static ParticleOptions mote(String kind) {
        return switch (kind) {
            case "sect_master" -> ParticleTypes.FLAME;
            case "frost_elder" -> ParticleTypes.SNOWFLAKE;
            case "thunder_elder", "thunderbird" -> ParticleTypes.ELECTRIC_SPARK;
            case "lantern_elder" -> ParticleTypes.SOUL_FIRE_FLAME;
            case "loom_elder", "jade_python" -> ParticleTypes.HAPPY_VILLAGER;
            default -> ParticleTypes.CRIT;
        };
    }

    private static SoundEvent voice(String kind) {
        return switch (kind) {
            case "sect_master" -> SoundEvents.BLAZE_SHOOT;
            case "frost_elder" -> SoundEvents.GLASS_BREAK;
            case "thunder_elder", "thunderbird" -> SoundEvents.TRIDENT_THUNDER.value();
            case "lantern_elder" -> SoundEvents.SOUL_ESCAPE.value();
            case "loom_elder" -> SoundEvents.TRIDENT_RETURN;
            default -> SoundEvents.ANVIL_LAND;
        };
    }

    /** The burst of a blow landing: geometry, motes, debris, sound, and for the great ones, shake and colour. */
    private static void strike(ClientLevel level, Choreo.Cue cue) {
        boolean heavy = cue.power() >= 1.2f;
        add(new Fx(cue, heavy ? 20 : 13));
        String kind = kind(cue.entity());
        ParticleOptions mote = mote(kind);
        var random = level.random;
        Vec3 at = cue.at();
        List<Vec3> centres = cue.spots().isEmpty() ? List.of(at) : cue.spots();
        for (Vec3 centre : centres) {
            for (int i = 0; i < (heavy ? 18 : 8); i++) {
                double reach = random.nextDouble() * (cue.spots().isEmpty() ? Math.min(6, cue.size()) : cue.size());
                double angle = random.nextDouble() * Math.PI * 2;
                Vec3 p = cue.shape() == Moves.Shape.LINE.ordinal()
                        ? at.add(cue.aim().scale(random.nextDouble() * cue.size()))
                        : centre.add(Math.cos(angle) * reach, 0, Math.sin(angle) * reach);
                level.addParticle(mote, p.x, p.y + 0.2 + random.nextDouble(), p.z, 0, 0.08, 0);
                BlockState ground = level.getBlockState(BlockPos.containing(p.x, p.y - 0.5, p.z));
                if (heavy && !ground.isAir()) {
                    level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, ground), p.x, p.y + 0.1, p.z,
                            0, 0.4, 0);
                }
            }
        }
        level.playLocalSound(at.x, at.y, at.z, voice(kind), SoundSource.HOSTILE, heavy ? 0.7f : 0.3f,
                heavy ? 0.7f : 1.4f, false);
        if (heavy) {
            // the late, low echo of a great release
            level.playLocalSound(at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 0.35f, 0.5f, true);
            var player = Minecraft.getInstance().player;
            if (player != null && player.position().distanceToSqr(at) < 20 * 20) shake = 7;
        }
        var set = Moves.set(kind);
        if (set != null && set.ultimate().name().equals(cue.move())) {
            tint = 30;
            tintColor = palette(cue.entity())[0];
        }
    }

    private static int argb(int rgb, float alpha) {
        return ((int) (Mth.clamp(alpha, 0, 1) * 255) << 24) | rgb;
    }

    private static void quad(BufferBuilder b, Matrix4f m, Vec3 p1, Vec3 p2, Vec3 p3, Vec3 p4, int c1, int c2, int c3, int c4) {
        b.addVertex(m, (float) p1.x, (float) p1.y, (float) p1.z).setColor(c1);
        b.addVertex(m, (float) p2.x, (float) p2.y, (float) p2.z).setColor(c2);
        b.addVertex(m, (float) p3.x, (float) p3.y, (float) p3.z).setColor(c3);
        b.addVertex(m, (float) p4.x, (float) p4.y, (float) p4.z).setColor(c4);
    }

    private static Vec3 polar(Vec3 centre, double angle, double radius, double height) {
        return centre.add(Math.cos(angle) * radius, height, Math.sin(angle) * radius);
    }

    /** A standing curtain of force: solid at its foot, gone at its top, its crest uneven. */
    private static void wall(BufferBuilder b, Matrix4f m, Vec3 centre, double radius, double height, float alpha,
                             int main, int accent, float time) {
        int steps = (int) Mth.clamp(radius * 6, 10, 56);
        for (int i = 0; i < steps; i++) {
            double a = Math.PI * 2 * i / steps, c = Math.PI * 2 * (i + 1) / steps;
            double h1 = height * (0.7 + 0.3 * Math.sin(i * 2.3 + time * 0.6)), h2 = height * (0.7 + 0.3 * Math.sin((i + 1) * 2.3 + time * 0.6));
            quad(b, m, polar(centre, a, radius, 0), polar(centre, c, radius, 0), polar(centre, c, radius * 1.05, h2),
                    polar(centre, a, radius * 1.05, h1), argb(main, alpha), argb(main, alpha), argb(accent, 0), argb(accent, 0));
            quad(b, m, polar(centre, a, radius * 0.9, 0.04), polar(centre, c, radius * 0.9, 0.04), polar(centre, c, radius + 0.15, 0.04),
                    polar(centre, a, radius + 0.15, 0.04), argb(accent, 0), argb(accent, 0), argb(accent, alpha), argb(accent, alpha));
        }
    }

    /** The path of a blade swung through part of a circle, with a standing edge to give it body. */
    private static void crescent(BufferBuilder b, Matrix4f m, Vec3 centre, double facing, double half, double radius,
                                 float way, float drawn, float alpha, int main, int accent) {
        int steps = 24;
        double tilt = half > 2 ? 0 : 0.6;
        for (int i = 0; i < steps * drawn; i++) {
            double k1 = (double) i / steps, k2 = (double) (i + 1) / steps;
            double a1 = facing + way * half * (2 * k1 - 1), a2 = facing + way * half * (2 * k2 - 1);
            double y1 = 1.1 + tilt * (1 - 2 * k1), y2 = 1.1 + tilt * (1 - 2 * k2);
            // the newest part of the sweep burns brightest
            float f1 = alpha * (float) (0.25 + 0.75 * k1 / Math.max(0.05, drawn)), f2 = alpha * (float) (0.25 + 0.75 * k2 / Math.max(0.05, drawn));
            double inner = radius * 0.55, mid = radius * 0.85;
            quad(b, m, polar(centre, a1, inner, y1), polar(centre, a2, inner, y2), polar(centre, a2, mid, y2), polar(centre, a1, mid, y1),
                    argb(main, 0), argb(main, 0), argb(main, f2), argb(main, f1));
            quad(b, m, polar(centre, a1, mid, y1), polar(centre, a2, mid, y2), polar(centre, a2, radius, y2), polar(centre, a1, radius, y1),
                    argb(main, f1), argb(main, f2), argb(0xffffff, f2), argb(0xffffff, f1));
            quad(b, m, polar(centre, a1, mid, y1 - 0.25), polar(centre, a2, mid, y2 - 0.25), polar(centre, a2, mid, y2 + 0.25),
                    polar(centre, a1, mid, y1 + 0.25), argb(accent, 0), argb(accent, 0), argb(accent, f2), argb(accent, f1));
        }
    }

    /** A lance of force along a line: two crossed blades and a scar beneath. */
    private static void lance(BufferBuilder b, Matrix4f m, Vec3 from, Vec3 aim, double length, double half, float drawn,
                              float alpha, int main, int accent) {
        Vec3 side = new Vec3(-aim.z, 0, aim.x);
        Vec3 start = from.add(0, 1.1, 0), end = start.add(aim.scale(length * drawn)), mid = start.lerp(end, 0.7);
        for (Vec3 across : new Vec3[]{side.scale(half * 0.7), new Vec3(0, half * 0.7, 0)}) {
            quad(b, m, start, mid.add(across), end, mid.subtract(across), argb(main, 0), argb(main, alpha),
                    argb(0xffffff, alpha), argb(main, alpha));
            quad(b, m, start, mid.add(across.scale(1.6)), end, mid.add(across), argb(accent, 0), argb(accent, 0),
                    argb(accent, alpha), argb(accent, alpha * 0.5f));
        }
        Vec3 low = from.add(0, 0.05, 0), far = low.add(aim.scale(length * drawn));
        quad(b, m, low.add(side.scale(half)), far.add(side.scale(half * 0.2)), far.subtract(side.scale(half * 0.2)),
                low.subtract(side.scale(half)), argb(main, alpha * 0.6f), argb(main, 0), argb(main, 0), argb(main, alpha * 0.6f));
    }

    /** A column of power standing where it was called. */
    private static void pillar(BufferBuilder b, Matrix4f m, Vec3 foot, double radius, double height, float alpha,
                               int main, int accent, float time) {
        for (int i = 0; i < 4; i++) {
            double a = i * Math.PI / 4 + time * 0.25;
            Vec3 across = new Vec3(Math.cos(a) * radius * 0.55, 0, Math.sin(a) * radius * 0.55);
            quad(b, m, foot.subtract(across), foot.add(across), foot.add(across.scale(0.3)).add(0, height, 0),
                    foot.subtract(across.scale(0.3)).add(0, height, 0), argb(main, alpha), argb(main, alpha), argb(accent, 0), argb(accent, 0));
        }
        wall(b, m, foot, radius, height * 0.35, alpha, main, accent, time);
    }

    private static void cracks(BufferBuilder b, Matrix4f m, Vec3 centre, double reach, float alpha, int accent, int seed) {
        for (int i = 0; i < 9; i++) {
            double a = i * Math.PI * 2 / 9 + Math.sin(seed + i) * 0.3, r = reach * (0.6 + 0.4 * Math.abs(Math.sin(seed * 3 + i)));
            Vec3 bend = polar(centre, a + 0.18 * Math.sin(seed + i * 5), r * 0.55, 0.06), tip = polar(centre, a, r, 0.06);
            Vec3 thick = new Vec3(-Math.sin(a) * 0.12, 0, Math.cos(a) * 0.12), root = centre.add(0, 0.06, 0);
            quad(b, m, root.add(thick), bend.add(thick.scale(0.6)), bend.subtract(thick.scale(0.6)), root.subtract(thick),
                    argb(0x14101a, alpha), argb(0x14101a, alpha), argb(0x14101a, alpha), argb(0x14101a, alpha));
            quad(b, m, bend.add(thick.scale(0.6)), tip, tip, bend.subtract(thick.scale(0.6)),
                    argb(0x14101a, alpha), argb(accent, 0), argb(accent, 0), argb(0x14101a, alpha));
        }
    }

    private static void draw(BufferBuilder b, Matrix4f m, Fx fx, Vec3 camera, float partial) {
        Choreo.Cue cue = fx.cue;
        float t = fx.age + partial;
        float fade = Mth.clamp(1 - t / fx.life, 0, 1), grow = smooth(t / 4);
        Vec3 at = cue.at().subtract(camera), aim = cue.aim();
        Moves.Shape shape = Moves.Shape.values()[cue.shape()];
        double facing = Math.atan2(aim.z, aim.x);
        boolean heavy = cue.power() >= 1.2f;

        if (cue.phase() == Choreo.SCORCH) {
            float alpha = Mth.clamp((fx.life - t) / 20, 0, 1) * 0.75f;
            if (shape == Moves.Shape.RING) {
                wall(b, m, at, (cue.size() + cue.extra()) / 2, 2.4, alpha, fx.main, fx.accent, t * 0.5f);
            } else {
                for (double d = 0.6; d < cue.size(); d += 1.1) {
                    Vec3 foot = at.add(aim.scale(d));
                    pillar(b, m, foot, 0.45, 0.9 + 0.35 * Math.sin(t * 0.4 + d * 3), alpha, fx.main, fx.accent, t);
                }
            }
            return;
        }
        switch (shape) {
            case CONE -> {
                double half = Math.acos(Mth.clamp(cue.extra(), -1, 1));
                crescent(b, m, at, facing, half, cue.size(), cue.beat() % 2 == 0 ? 1 : -1, smooth(t / 3), fade, fx.main, fx.accent);
                if (heavy) cracks(b, m, at.add(aim.scale(cue.size() * 0.6)), 2, fade, fx.accent, cue.entity());
            }
            case CIRCLE -> {
                if (cue.parry()) {
                    crescent(b, m, at, facing, Math.PI, cue.size(), 1, smooth(t / 4), fade, fx.main, fx.accent);
                } else {
                    wall(b, m, at, 0.5 + (cue.size() - 0.5) * grow, heavy ? 2.2 : 1.4, fade * 0.7f, fx.main, fx.accent, t);
                    wall(b, m, at, Math.max(0.3, cue.size() * grow * 0.55), heavy ? 1.6 : 0.9, fade * 0.7f, fx.accent, fx.main, -t);
                    cracks(b, m, at, cue.size() * grow, fade, fx.accent, cue.entity() + cue.beat());
                }
            }
            case RING -> {
                wall(b, m, at, cue.extra(), 2.2, fade * 0.7f, fx.main, fx.accent, t);
                wall(b, m, at, cue.extra() + (cue.size() - cue.extra()) * grow, 2.2, fade * 0.65f, fx.main, fx.accent, -t);
                double mid = (cue.extra() + cue.size()) / 2;
                for (int i = 0; i < 8; i++) {
                    pillar(b, m, polar(at, i * Math.PI / 4 + cue.beat() * 0.4, mid, 0), 0.4, 3 * grow, fade * 0.55f, fx.main, fx.accent, t);
                }
            }
            case LINE -> {
                lance(b, m, at, aim, cue.size(), cue.extra(), smooth(t / 3), fade, fx.main, fx.accent);
                if (heavy) {
                    for (double d = 2; d < cue.size() * smooth(t / 5); d += 2.5) {
                        pillar(b, m, at.add(aim.scale(d)), 0.5, 2.6, fade, fx.main, fx.accent, t);
                    }
                }
            }
            case SPOT -> {
                for (Vec3 spot : cue.spots()) {
                    Vec3 foot = spot.subtract(camera);
                    pillar(b, m, foot, cue.size() * 0.35, (heavy ? 4.5 : 3) * grow, fade * 0.45f, fx.main, fx.accent, t);
                    wall(b, m, foot, cue.size() * grow, 0.6, fade * 0.6f, fx.main, fx.accent, t);
                    cracks(b, m, foot, cue.size(), fade, fx.accent, (int) (spot.x * 31 + spot.z));
                }
            }
        }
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
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (Fx fx : EFFECTS) draw(buffer, matrix, fx, camera, partial);
        var mesh = buffer.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);

        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        stack.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    private static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != world) {
            // nothing carries over into another world or dimension
            world = mc.level;
            ACTS.clear();
            EFFECTS.clear();
            shake = tint = 0;
        }
        if (mc.level == null || mc.isPaused()) return;
        if (shake > 0) shake--;
        if (tint > 0) tint--;
        long now = mc.level.getGameTime();
        for (Iterator<Map.Entry<Integer, Act>> it = ACTS.entrySet().iterator(); it.hasNext(); ) {
            var entry = it.next();
            Act act = entry.getValue();
            if (mc.level.getEntity(entry.getKey()) == null) {
                it.remove();
            } else if (act.next != null && now - act.start >= 6) {
                turn(act, act.next, now);
            }
        }
        for (Iterator<Fx> it = EFFECTS.iterator(); it.hasNext(); ) {
            Fx fx = it.next();
            boolean gone = fx.cue.phase() == Choreo.SCORCH
                    && !(mc.level.getEntity(fx.cue.entity()) instanceof LivingEntity owner && owner.isAlive());
            if (++fx.age >= fx.life || gone) it.remove();
        }
        // motes gathering about the body while a blow is being raised
        for (var entry : ACTS.entrySet()) {
            Act act = entry.getValue();
            Entity entity = mc.level.getEntity(entry.getKey());
            if (act.cue == null || act.cue.phase() != Choreo.GATHER || entity == null || now - act.start > act.cue.ticks()
                    || act.cue.move().startsWith("thunder_") || act.cue.move().startsWith("azure_")
                    || act.cue.move().startsWith("ghost_") || act.cue.move().startsWith("qing_")) continue;
            var random = mc.level.random;
            mc.level.addParticle(mote(kind(entry.getKey())), entity.getRandomX(1), entity.getY() + random.nextDouble() * 1.8,
                    entity.getRandomZ(1), 0, 0.04, 0);
        }
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener(ChoreoClient::tick);
        NeoForge.EVENT_BUS.addListener(ChoreoClient::render);
        NeoForge.EVENT_BUS.addListener((ViewportEvent.ComputeCameraAngles event) -> {
            if (shake <= 0) return;
            float t = (float) (shake - event.getPartialTick());
            float strength = Math.max(0, t) * 0.18f * Minecraft.getInstance().options.screenEffectScale().get().floatValue();
            event.setPitch(event.getPitch() + Mth.sin(t * 6.3f) * strength);
            event.setRoll(event.getRoll() + Mth.sin(t * 4.2f) * strength);
        });
        NeoForge.EVENT_BUS.addListener((ViewportEvent.ComputeFogColor event) -> {
            if (tint <= 0) return;
            float k = Math.min(1, tint / 15f) * 0.5f;
            event.setRed(Mth.lerp(k, event.getRed(), (tintColor >> 16 & 255) / 255f));
            event.setGreen(Mth.lerp(k, event.getGreen(), (tintColor >> 8 & 255) / 255f));
            event.setBlue(Mth.lerp(k, event.getBlue(), (tintColor & 255) / 255f));
        });
    }
}
