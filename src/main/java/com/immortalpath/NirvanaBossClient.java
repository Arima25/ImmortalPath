package com.immortalpath;

import static com.immortalpath.BrightColdDimension.smooth;
import static com.immortalpath.Sculpt.argb;
import static com.immortalpath.Sculpt.chance;
import static com.immortalpath.Sculpt.shade;
import static com.immortalpath.Sculpt.v;

import com.immortalpath.CelestialSpells.Cast;
import com.immortalpath.CelestialSpells.Kind;
import com.immortalpath.CelestialSpells.Spell;
import com.immortalpath.CelestialSpells.Strike;
import com.immortalpath.Sculpt.Grain;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Everything seen of the Sealed Celestial: his robes and sword, the nine seals, each spell of his at its true size, and
 * what they do to the sky. It is told of a spell once and works out the rest from the same sums the server strikes by.
 * Purely for show, save that it carries its own player along where a spell pulls at them.
 */
class NirvanaBossClient {
    private static final int GOLD = 0xFFD870, CRIMSON = 0xFF2838, WARNING = 0xFF2020, SILVER = 0xE4F2FF, AZURE = 0x6CC8FF, JADE = 0xA8F0D0;
    private static final int MOST_CASTS = 14, MOST_BLOWS = 140, SILENCE = 60, SCAR = 300;

    private static final class Boss {
        NirvanaBossEntity.State state;
        int heard;
        /** Where he has been, newest first. */
        final Deque<Vec3> wake = new ArrayDeque<>();
    }

    private static final class Casting {
        final Cast c;
        final List<Vec3> quarries = new ArrayList<>();
        int age;

        Casting(Cast c) {
            this.c = c;
        }
    }

    private static final class Blow {
        final Strike s;
        final boolean caught;
        int age;
        boolean shut;

        Blow(Strike s, boolean caught) {
            this.s = s;
            this.caught = caught;
        }
    }

    private static final Map<Integer, Boss> BOSSES = new HashMap<>();
    private static final List<Casting> CASTS = new ArrayList<>();
    private static final List<Blow> BLOWS = new ArrayList<>();
    /** The ones sitting or fighting nearby, looked up once a tick. */
    private static final List<NirvanaBossEntity> THERE = new ArrayList<>();
    private static final Sculpt AIR = new Sculpt(), SKY = new Sculpt();
    private static ClientLevel world;
    private static int clock, flash, hush, scar;
    private static int flashed = 0xFFFFFF;
    private static float shake;
    private static Vec3 scarred = Vec3.ZERO;
    /** What the sky has been made to do, each from 0 to 1. */
    private static float shear, silver, night, white, crimson, array;

    // ---- hearing from the server ----

    static void accept(Cast c) {
        if (!refresh()) return;
        if (CASTS.size() >= MOST_CASTS) CASTS.remove(0);
        CASTS.add(new Casting(c));
    }

    static void accept(Strike s) {
        if (!refresh()) return;
        if (s.what() == Kind.RIP) {
            for (int i = CASTS.size() - 1; i >= 0; i--) {
                Casting one = CASTS.get(i);
                if (one.c.source() == s.source() && one.c.kind() == Spell.MONOLITHS) {
                    one.quarries.add(s.from());
                    break;
                }
            }
            return;
        }
        if (BLOWS.size() >= MOST_BLOWS) BLOWS.remove(0);
        BLOWS.add(new Blow(s, false));
    }

    static void quiet(int source) {
        CASTS.removeIf(c -> c.c.source() == source);
        BLOWS.removeIf(b -> b.s.source() == source);
        unhush();
    }

    static void accept(NirvanaBossEntity.State state) {
        if (!refresh()) return;
        if (!state.fighting()) {
            BOSSES.remove(state.boss());
            quiet(state.boss());
            return;
        }
        Boss boss = BOSSES.computeIfAbsent(state.boss(), id -> new Boss());
        if (boss.state != null && boss.state.seals() > state.seals()) jolt(state.at(), 5);
        if (boss.state != null && boss.state.phase() < 3 && state.phase() == 3) flash(CRIMSON, 8);
        boss.state = state;
        boss.heard = clock;
    }

    /** Nothing carries over into another world. */
    private static boolean refresh() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != world) {
            world = level;
            BOSSES.clear();
            CASTS.clear();
            BLOWS.clear();
            THERE.clear();
            shake = shear = silver = night = white = crimson = array = 0;
            flash = scar = 0;
            unhush();
        }
        return level != null;
    }

    private static boolean calm() {
        return Minecraft.getInstance().options.hideLightningFlash().get();
    }

    private static void flash(int colour, int ticks) {
        flash = ticks;
        flashed = colour;
    }

    /** Shakes the camera, the less the further off. */
    private static void jolt(Vec3 at, double strength) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return;
        shake = (float) Math.max(shake, strength * (1 - Mth.clamp(player.position().distanceTo(at) / 260, 0, 0.9)));
    }

    /** For a breath the world is without sound. */
    private static void mute(float volume) {
        Minecraft.getInstance().getSoundManager().updateSourceVolume(SoundSource.MASTER, volume);
    }

    private static void unhush() {
        if (hush == 0) return;
        hush = 0;
        mute(Minecraft.getInstance().options.getSoundSourceVolume(SoundSource.MASTER));
    }

    // ---- the tick ----

    private static float ease(float at, double to, double by) {
        return (float) (at + Mth.clamp(to - at, -by, by));
    }

    private static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (!refresh() || mc.isPaused()) return;
        clock++;
        shake *= 0.86f;
        if (flash > 0) flash--;
        if (scar > 0) scar--;
        if (hush > 0 && --hush == 0) {
            hush = 1;
            unhush();
        }
        LocalPlayer player = mc.player;
        if (clock % 10 == 1) {
            THERE.clear();
            for (Entity e : world.entitiesForRendering()) if (e instanceof NirvanaBossEntity boss) THERE.add(boss);
        }
        THERE.removeIf(Entity::isRemoved);
        for (Iterator<Map.Entry<Integer, Boss>> it = BOSSES.entrySet().iterator(); it.hasNext(); ) {
            var entry = it.next();
            Boss boss = entry.getValue();
            if (clock - boss.heard > SILENCE) {
                quiet(entry.getKey());
                it.remove();
                continue;
            }
            Entity e = world.getEntity(entry.getKey());
            if (e == null) continue;
            boss.wake.addFirst(e.position().add(0, 0.4, 0));
            while (boss.wake.size() > 70) boss.wake.removeLast();
        }

        boolean storm = false, rain = false, moon = false, arsenal = false, snapped = false, calling = false;
        for (Casting one : CASTS) {
            one.age++;
            Spell spell = one.c.kind();
            boolean great = one.c.size() > 40, now = one.age < spell.life;
            if (spell == Spell.WIND) storm |= great && now;
            if (spell == Spell.RAIN) rain |= now;
            if (spell == Spell.MOON) moon |= now && one.age < spell.life - 20;
            if (spell == Spell.ARSENAL) arsenal |= great && now;
            if (spell == Spell.EXTINCTION) calling |= now && one.age < spell.wind + 34;
            if (one.age == spell.wind) released(one.c, spell, great);
            if (spell == Spell.ICE_SEAL && great && one.age == spell.wind - 12) {
                hush = 12;
                mute(0);
            }
            if (spell == Spell.EXTINCTION && one.age == spell.wind + 30) {
                scar = SCAR;
                scarred = one.c.at();
            }
            if (spell == Spell.EXTINCTION && one.age > spell.wind && one.age < spell.wind + 30) shake = Math.max(shake, 3.2f);
            if (player != null && !player.isSpectator() && !player.isCreative()) {
                Vec3 pull = CelestialSpells.drift(one.c, one.age, player.position());
                if (pull != Vec3.ZERO) player.setDeltaMovement(player.getDeltaMovement().add(pull));
            }
        }
        CASTS.removeIf(one -> one.age > one.c.kind().life + 20);
        for (Blow b : new ArrayList<>(BLOWS)) {
            b.age++;
            if (b.age == b.s.over()) {
                switch (b.s.what()) {
                    case METEOR -> jolt(b.s.to(), 5);
                    case SPIRE -> jolt(b.s.to(), 2);
                    case LANCE -> jolt(b.s.to(), 1.2);
                    default -> { }
                }
            }
            if (b.s.what() == Kind.CUBE && b.age >= b.s.delay()) {
                Vec3 at = b.s.to();
                if (b.age == b.s.delay()) {
                    for (var each : world.players()) {
                        if (!each.isSpectator() && Math.abs(each.getX() - at.x) < b.s.size() && Math.abs(each.getZ() - at.z) < b.s.size() && Math.abs(each.getY() - at.y) < b.s.size()) b.shut = true;
                    }
                }
                // the server holds them too; this only keeps the walls from trembling
                if (b.shut && player != null && !player.isCreative() && !player.isSpectator() && b.age < b.s.delay() + 46 && player.position().distanceTo(at) < b.s.size() * 1.5) player.setDeltaMovement(Vec3.ZERO);
            }
        }
        BLOWS.removeIf(b -> b.age > b.s.over() + after(b));

        int phase = 0;
        for (Boss boss : BOSSES.values()) phase = Math.max(phase, boss.state.phase());
        shear = ease(shear, storm ? 1 : 0, 0.035);
        silver = ease(silver, rain ? 1 : 0, 0.05);
        night = ease(night, moon ? 1 : arsenal ? 0.55 : 0, 0.03);
        white = ease(white, 0, 0.0035);
        crimson = ease(crimson, phase == 3 ? 1 : 0, 0.02);
        array = ease(array, calling ? 1 : 0, 0.04);
    }

    private static int after(Blow b) {
        return switch (b.s.what()) {
            case METEOR -> 26;
            case SPIRE -> 14;
            case CUBE -> b.shut ? 58 : 8;
            default -> 12;
        };
    }

    private static void released(Cast c, Spell spell, boolean great) {
        switch (spell) {
            case CLEAR_SKIES -> {
                white = 1;
                silver = night = shear = 0;
                flash(0xF4FCFF, 12);
                jolt(c.at(), 4);
            }
            case COLLAPSE -> jolt(c.at(), 7);
            case EXTINCTION -> {
                flash(0xFFF4DC, 14);
                jolt(c.at(), 8);
            }
            case ICE_SEAL -> {
                if (great) flash(0xD8F4FF, 5);
                jolt(c.at(), great ? 4 : 1);
            }
            default -> { }
        }
    }

    /** Whether the slaughter aura hangs over this place, which makes intent hard to read. */
    static boolean slaughter(Vec3 at) {
        for (Casting one : CASTS) {
            if (one.c.kind() == Spell.ARSENAL && one.c.size() > 40 && at.distanceTo(one.c.at()) < one.c.size() * 1.35) return true;
        }
        return false;
    }

    /** The Sealed Celestial, if he is close enough to be felt. */
    static Entity near(Vec3 at) {
        for (NirvanaBossEntity boss : THERE) if (boss.isAlive() && boss.position().distanceTo(at) < SpiritualSense.DREAD) return boss;
        return null;
    }

    // ---- the sky, as asked by the Bright Cold's own ----

    /** What becomes of a colour of the sky: 0 the zenith, 1 the middle, 2 the horizon. */
    static int tint(int colour, int band) {
        colour = BrightColdClient.mix(colour, new int[]{0x5C6878, 0x8C98A8, 0xB4C0CC}[band], silver * 0.85);
        colour = BrightColdClient.mix(colour, new int[]{0x020108, 0x08060F, 0x1C1626}[band], night * 0.93);
        colour = BrightColdClient.mix(colour, new int[]{0x1C0206, 0x2E060C, 0x5A1018}[band], crimson * 0.62 * (1 - white));
        colour = BrightColdClient.mix(colour, new int[]{0xBCDCEC, 0xE0F2FA, 0xF6FCFF}[band], white * 0.95);
        return BrightColdClient.mix(colour, 0x6A0A10, array * 0.4);
    }

    static int arrayTint(int colour) {
        double red = Math.max(array, crimson * 0.55);
        return BrightColdClient.mix(colour, array > 0.6 && clock % 4 < 2 && !calm() ? 0xFFF0E0 : 0xFF3040, red);
    }

    static double stars() {
        return night;
    }

    /** The heavens pushed sideways, or null while they stand straight. */
    static Matrix4f lean(float partial) {
        if (shear < 0.01) return null;
        Matrix4f lean = new Matrix4f();
        float by = shear * (0.55f + 0.12f * Mth.sin((clock + partial) * 0.09f));
        lean.m10(by);
        lean.m12(by * 0.35f);
        return lean;
    }

    static void light(Vector3f colours) {
        if (night > 0) colours.mul(1 - night * 0.45f, 1 - night * 0.45f, 1 - night * 0.3f);
        float red = Math.max(crimson * 0.3f * (1 - white), array * 0.5f);
        if (red > 0) colours.mul(1 + red * 0.1f, 1 - red * 0.4f, 1 - red * 0.35f);
    }

    /** What is torn open behind him: crimson fissures, a rift into the Spirit Void, and the scar his last art leaves. */
    static void heavens(Sculpt s, Vec3 eye, float time, double clear) {
        double show = crimson * clear;
        if (show > 0.02) {
            Vec3 way = v(0, 0, 1);
            for (Boss boss : BOSSES.values()) {
                Vec3 to = boss.state.at().subtract(eye).multiply(1, 0, 1);
                if (to.lengthSqr() > 1) way = to.normalize();
            }
            Vec3 side = v(-way.z, 0, way.x), heart = way.scale(700).add(0, 330, 0);
            for (int i = 0; i < 11; i++) {
                double a = i * Math.PI * 2 / 11 + chance(i, 5) * 0.4, far = 260 + 240 * chance(i, 6);
                Vec3 to = heart.add(side.scale(Math.cos(a) * far)).add(0, Math.sin(a) * far * 0.6, 0);
                double beat = 0.7 + 0.3 * Math.sin(time * 0.06 + i);
                s.bolt(heart, to, 9, 70, 11, argb(0xC01020, 0.45 * show * beat), 300 + i);
                s.bolt(heart, to, 9, 70, 3.2, argb(0xFF7070, 0.9 * show * beat), 300 + i);
            }
            // the rift itself: a dark eye with a burning rim
            Vec3 last = null, lastIn = null;
            for (int i = 0; i <= 36; i++) {
                double a = i * Math.PI / 18, ragged = 1 + 0.12 * Math.sin(a * 7 + time * 0.02) + 0.08 * chance(i % 36, 8);
                Vec3 rim = heart.add(side.scale(Math.cos(a) * 74 * ragged)).add(0, Math.sin(a) * 118 * ragged, 0);
                Vec3 in = heart.add(rim.subtract(heart).scale(0.72)), out = heart.add(rim.subtract(heart).scale(1.6));
                if (last != null) {
                    s.gloom(heart, heart, rim, last, argb(0x030006, show), argb(0x0A0210, show));
                    s.glow(last, rim, out, heart.add(last.subtract(heart).scale(1.6)), argb(0xFF3040, 0.75 * show), argb(0x700010, 0));
                    s.glow(last, rim, in, lastIn, argb(0xFFB0A0, 0.8 * show), argb(0x8010A0, 0));
                }
                last = rim;
                lastIn = in;
            }
            for (int i = 0; i < 26; i++) {
                double r = Math.sqrt(chance(i, 21)), a = chance(i, 22) * 6.28 + time * 0.004;
                s.orb(heart.add(side.scale(Math.cos(a) * r * 60)).add(0, Math.sin(a) * r * 96, 0), 3 + 4 * chance(i, 23), argb(i % 3 == 0 ? 0xFFFFFF : 0xB080FF, 0.8 * show));
            }
        }
        if (scar > 0) {
            double left = Math.min(1, scar / 80.0) * clear;
            Vec3 to = scarred.subtract(eye).multiply(1, 0, 1);
            Vec3 way = to.lengthSqr() < 1 ? v(1, 0, 0) : to.normalize(), side = v(-way.z, 0, way.x);
            Vec3 a = way.scale(420).add(side.scale(-560)).add(0, 420, 0), b = way.scale(420).add(side.scale(560)).add(0, 620, 0);
            s.bolt(a, b, 12, 60, 22, argb(0xB01020, 0.5 * left), 71);
            s.bolt(a, b, 12, 60, 8, argb(0xFFD8D8, 0.9 * left), 71);
            s.bolt(a, b, 12, 60, 40, argb(0x8898B0, 0.25 * left), 71);
        }
    }

    // ---- the world ----

    private static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER || world == null) return;
        if (CASTS.isEmpty() && BLOWS.isEmpty() && BOSSES.isEmpty() && THERE.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 eye = event.getCamera().getPosition();
        Sculpt s = AIR.clear();
        s.eye = Vec3.ZERO;
        s.right = new Vec3(event.getCamera().getLeftVector()).scale(-1);
        s.up = new Vec3(event.getCamera().getUpVector());
        float time = clock + partial;
        for (NirvanaBossEntity boss : THERE) presence(s, boss, eye, time, partial);
        for (Boss boss : BOSSES.values()) wake(s, boss, eye);
        for (Casting one : CASTS) spell(s, one, eye, one.age + partial, time, partial);
        for (Blow b : BLOWS) blow(s, b, eye, b.age + partial, time);

        var stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        stack.identity();
        stack.mul(event.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableDepthTest();
        var buffers = mc.renderBuffers().bufferSource();
        s.draw(new PoseStack(), buffers, LightTexture.FULL_BRIGHT, 0);
        Sculpt.flush(buffers);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        stack.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    /** The seals that hold his madness in, the red that leaks out of him, and a star to find him by from far away. */
    private static void presence(Sculpt s, NirvanaBossEntity boss, Vec3 eye, float time, float partial) {
        Vec3 at = boss.getPosition(partial).subtract(eye), heart = at.add(0, boss.seated() ? 0.75 : 1.1, 0);
        Boss known = BOSSES.get(boss.getId());
        int seals = boss.deathTime > 0 ? 9 : boss.seated() ? 9 : known == null ? 0 : known.state.seals();
        double away = at.length(), strain = known == null ? 0 : 1 - seals / 9.0;
        double closing = boss.deathTime > 0 ? 1 - smooth(20, 90, boss.deathTime + partial) : 1;
        if (away < 90) {
            for (int i = 0; i < seals; i++) {
                double r = (1.25 + i * 0.17 + 0.05 * Math.sin(time * 0.04 + i)) * closing;
                // each lies in its own plane, and each goes round its own way
                double tip = 0.25 + i * 0.31, turn = time * (0.006 + 0.002 * i) * (i % 2 == 0 ? 1 : -1) + i;
                Vec3 x = v(Math.cos(turn), 0, Math.sin(turn)), y = v(-Math.sin(turn) * Math.cos(tip), Math.sin(tip), Math.cos(turn) * Math.cos(tip));
                double shiver = strain * 0.05 * Math.sin(time * 1.7 + i * 2), show = (0.34 + 0.12 * Math.sin(time * 0.07 + i * 1.3)) * (boss.seated() ? 1 : 0.75) + shiver;
                Vec3 last = null;
                for (int k = 0; k <= 26; k++) {
                    double a = k * Math.PI / 13;
                    Vec3 p = heart.add(x.scale(Math.cos(a) * r)).add(y.scale(Math.sin(a) * r));
                    if (last != null) s.line(last, p, 0.022, argb(GOLD, show * 1.6), argb(GOLD, show * 1.6));
                    // a character at each eighth
                    if (k % 4 == 0) s.line(p, p.add(p.subtract(heart).scale(0.11)), 0.045, argb(0xFFF0B8, show * 1.8), argb(GOLD, show));
                    last = p;
                }
            }
        }
        if (known == null) return;
        // slaughter leaking over the ice
        double leak = known.state.phase() == 1 && known.state.transition() > 0 ? 1 - known.state.transition() / (double) NirvanaBossEntity.WAKING : 0.4 + 0.6 * strain;
        if (known.state.phase() == 1) {
            Vec3 floor = v(at.x, MirrorSanctuaryReset.home().y() + 1.06 - eye.y, at.z);
            if (world.dimension() == BrightColdDimension.LEVEL && Math.abs(floor.y - at.y) < 14) {
                for (int i = 0; i < 18; i++) {
                    double a = i * 0.35 + chance(i, 3), far = (5 + 15 * chance(i, 4)) * leak;
                    s.bolt(floor, floor.add(Math.cos(a) * far, 0, Math.sin(a) * far), 6, 1.4, 0.13, argb(0xE01828, 0.7 * leak * (0.7 + 0.3 * Math.sin(time * 0.1 + i))), i * 5);
                }
                s.band(floor, 0.4, 15 * leak, argb(0xA00818, 0.35 * leak), argb(0x600010, 0));
            }
        }
        for (int i = 0; i < 10; i++) {
            double t = (time * 0.02 + chance(i, 7)) % 1, a = i * 0.63 + time * 0.03, r = 0.5 + 0.5 * t;
            Vec3 foot = at.add(Math.cos(a) * r, 0.2 + t * 2, Math.sin(a) * r);
            s.flame(foot, v(0, 0.7, 0), 0.1, argb(known.state.phase() == 3 ? 0xFF2030 : 0xC01830, 0.5 * leak * Math.sin(t * Math.PI)), argb(0x600010, 0));
        }
        double far = smooth(24, 110, away);
        if (far > 0) {
            int colour = known.state.phase() == 3 ? 0xFF5060 : 0xA8E4FF;
            s.orb(heart, 0.012 * away * far + 1.2 * far, argb(colour, 0.8 * far));
            s.orb(heart, 0.004 * away * far, argb(0xFFFFFF, far));
        }
    }

    /** The slipstream he leaves across the sky. */
    private static void wake(Sculpt s, Boss boss, Vec3 eye) {
        if (boss.state.phase() < 2) return;
        Vec3 last = null;
        int i = 0;
        for (Vec3 point : boss.wake) {
            Vec3 p = point.subtract(eye);
            if (last != null) {
                double pace = p.distanceTo(last), age = i / 70.0, show = smooth(0.3, 1.2, pace) * (1 - age);
                if (show > 0.02 && pace < 30) {
                    s.line(last, p, 0.25 + 0.5 * age, argb(0xF0FAFF, 0.9 * show), argb(0xF0FAFF, 0.9 * show));
                    s.line(last, p, 1.3 + 2 * age, argb(AZURE, 0.4 * show), argb(AZURE, 0.4 * show));
                    s.line(last, p, 2.6 + 3 * age, argb(0xC02848, 0.16 * show), argb(0xC02848, 0.16 * show));
                }
            }
            last = p;
            i++;
        }
    }

    // ---- the spells ----

    private static void spell(Sculpt s, Casting one, Vec3 eye, float t, float time, float partial) {
        Cast c = one.c;
        Vec3 at = c.at().subtract(eye);
        Spell spell = c.kind();
        double over = 1 - smooth(spell.life - 12, spell.life + 6, t), warn = smooth(0, 6, t) * (1 - smooth(spell.wind, spell.wind + 4, t));
        switch (spell) {
            case WIND -> wind(s, c, at, t, time, warn);
            case RAIN -> rain(s, c, at, eye, t, time, over);
            case ARSENAL -> arsenal(s, c, at, eye, t, time, over);
            case COLLAPSE -> collapse(s, c, at, t, time, warn);
            case MOON -> moon(s, c, at, t, time);
            case MONOLITHS -> monoliths(s, one, eye, t, time, partial);
            case CLEAR_SKIES -> {
                if (t < spell.wind) {
                    double k = t / spell.wind;
                    s.orb(at.add(0, 90, 0), 10 + 50 * k * k, argb(0xF0FCFF, k));
                    s.line(at.add(0, 2, 0), at.add(0, 90, 0), 0.4 + k, argb(SILVER, k), argb(0xFFFFFF, k));
                } else {
                    double k = (t - spell.wind) / 24, r = 200 * Math.sqrt(Math.min(1, k)), show = 1 - smooth(0.5, 1.2, k);
                    for (int i = 0; i < 3; i++) s.band(at.add(0, 40 + i * 25, 0), r * 0.86, r * (1 - i * 0.05), argb(0xE8FAFF, 0), argb(0xFFFFFF, 0.75 * show));
                    s.orb(at.add(0, 90, 0), 90 * show, argb(0xFFFFFF, show));
                }
            }
            case NETHER -> river(s, c, at, t, time, warn, over);
            case ICE_SEAL -> dome(s, c, at, t, warn);
            case EXTINCTION -> extinction(s, c, at, eye, t, time);
            default -> { }
        }
    }

    /** A line on the air where something is about to be: it stays red whatever colour the spell is. */
    private static void mark(Sculpt s, Vec3 a, Vec3 b, double width, double show) {
        s.line(a, b, width, argb(WARNING, show), argb(WARNING, show));
        s.line(a, b, width * 3.5, argb(0xA00000, show * 0.4), argb(0xA00000, show * 0.4));
    }

    private static void circle(Sculpt s, Vec3 at, double r, double width, int colour) {
        Vec3 last = null;
        int steps = r > 12 ? 56 : 28;
        for (int i = 0; i <= steps; i++) {
            double a = i * Math.PI * 2 / steps;
            Vec3 p = at.add(Math.cos(a) * r, 0, Math.sin(a) * r);
            if (last != null) s.line(last, p, width, colour, colour);
            last = p;
        }
    }

    /** Walls of jade wind made of leaning funnels, with what they have torn up going round in them. */
    private static void wind(Sculpt s, Cast c, Vec3 at, float t, float time, double warn) {
        Vec3 side = c.side();
        double wide = c.size() / 2, high = c.size() * 0.72, run = c.size() * 0.94;
        if (warn > 0.01) {
            for (int e = -1; e <= 1; e += 2) mark(s, at.add(side.scale(wide * e)).subtract(c.way().scale(run)), at.add(side.scale(wide * e)).add(c.way().scale(run)), 0.12 + c.size() * 0.002, 0.7 * warn);
            for (int i = 0; i < 5; i++) {
                Vec3 p = at.subtract(c.way().scale(run * (1 - ((t * 0.02 + i * 0.4) % 2))));
                mark(s, p.add(side.scale(wide * 0.3)), p.add(c.way().scale(wide * 0.2)), 0.12, 0.5 * warn);
                mark(s, p.subtract(side.scale(wide * 0.3)), p.add(c.way().scale(wide * 0.2)), 0.12, 0.5 * warn);
            }
        }
        for (int w = 0; w < CelestialSpells.WALLS; w++) {
            double along = CelestialSpells.wall(c, w, t);
            if (Double.isNaN(along)) continue;
            double k = along / run, show = smooth(-1, -0.86, k) * (1 - smooth(0.84, 1, k));
            Vec3 foot = at.add(c.way().scale(along)).subtract(0, high * 0.12, 0);
            int funnels = c.size() > 40 ? 9 : 4;
            for (int f = 0; f < funnels; f++) {
                Vec3 base = foot.add(side.scale(((f + 0.5) / funnels * 2 - 1) * wide));
                double tall = high * (0.8 + 0.3 * chance(f, w)), phase = time * 0.42 + f * 1.7;
                Vec3[] last = null;
                for (int row = 0; row <= 9; row++) {
                    double u = row / 9.0, r = wide / funnels * (0.35 + 1.25 * u * u + 0.15 * Math.sin(phase + row));
                    Vec3 mid = base.add(0, tall * u, 0).add(side.scale(Math.sin(phase * 0.3 + u * 4) * r * 0.5)).subtract(c.way().scale(u * u * tall * 0.16));
                    Vec3[] ring = Sculpt.ring(mid, side, c.way(), r, r, 10, phase * (1.6 - u) + row * 0.5);
                    if (last != null) {
                        for (int i = 0; i < 10; i++) {
                            int j = (i + 1) % 10;
                            double lit = (i % 3 == 0 ? 0.5 : 0.14) * show * (1 - 0.6 * u);
                            s.glow(last[i], last[j], ring[j], ring[i], argb(i % 3 == 0 ? 0xF0FFFA : 0x9CE4CC, lit), argb(0xD0FFF0, lit * 0.8));
                        }
                    }
                    last = ring;
                }
                for (int d = 0; d < 7; d++) {
                    double u = (chance(d, f * 7 + w) + time * 0.012) % 1, a = phase * 1.4 + d * 2.3, r = wide / funnels * (0.6 + 1.3 * u * u);
                    Vec3 p = base.add(side.scale(Math.cos(a) * r)).add(c.way().scale(Math.sin(a) * r)).add(0, tall * u, 0);
                    double size = c.size() * 0.004 * (1 + 2 * chance(d, f)) * show;
                    s.box(p.subtract(size, size, size), p.add(size, size, size), Grain.ROCK, d % 3 == 0 ? 0xE8F4FF : d % 3 == 1 ? 0x5C6478 : 0xA8C8D8);
                }
            }
            // the sheet between them
            for (int i = 0; i < 16; i++) {
                double a = (i / 8.0 - 1) * wide, b = ((i + 1) / 8.0 - 1) * wide;
                Vec3 p = foot.add(side.scale(a)), q = foot.add(side.scale(b));
                double lit = 0.22 * show * (0.6 + 0.4 * Math.sin(time * 0.3 + i * 1.9));
                s.glow(p, q, q.add(0, high, 0), p.add(0, high, 0), argb(0xC8FFF0, lit), argb(0xC8FFF0, 0));
            }
        }
    }

    /** Silver cloud, and needles that fall everywhere but in the lanes they leave. */
    private static void rain(Sculpt s, Cast c, Vec3 at, Vec3 eye, float t, float time, double over) {
        double in = smooth(4, c.kind().wind, t) * over;
        for (int i = 0; i < 46; i++) {
            double a = i * 2.4 + time * 0.002, r = Math.sqrt(i / 46.0) * c.size() * 1.25;
            Vec3 p = at.add(Math.cos(a) * r, 52 + 5 * chance(i, 2), Math.sin(a) * r);
            double wide = 15 + 9 * chance(i, 3);
            s.round(p, v(wide, 0, 0), v(0, 0, wide), 8, argb(i % 3 == 0 ? 0xDCE6F0 : 0x8494A8, 0.4 * in), argb(0x8090A8, 0));
            if (i % 9 == 0 && !calm() && chance((int) (time / 5), i) < 0.25) s.bolt(p, p.add(18, -4, 9), 5, 7, 0.5, argb(0xF0FAFF, in), i + (int) (time / 5));
        }
        int volley = CelestialSpells.volley(c, t);
        if (volley < 0 || volley >= CelestialSpells.VOLLEYS) return;
        double left = c.kind().wind + volley * CelestialSpells.VOLLEY - t, near = 1 - Mth.clamp(left / CelestialSpells.VOLLEY, 0, 1);
        int size = CelestialSpells.CELL;
        int cx = Math.floorDiv((int) Math.floor(eye.x), size), cz = Math.floorDiv((int) Math.floor(eye.z), size);
        // drawn at the traveller's own height, for they may be flying
        double floor = Math.abs(at.y + 1.6) < 6 ? at.y + 0.08 : -4;
        for (int i = -7; i <= 7; i++) {
            for (int j = -7; j <= 7; j++) {
                double x = (cx + i) * size - eye.x, z = (cz + j) * size - eye.z, mx = x + size / 2.0, mz = z + size / 2.0;
                if (Math.hypot(mx - at.x, mz - at.z) > c.size()) continue;
                double fade = in * (1 - smooth(26, 46, Math.hypot(mx, mz)));
                if (fade < 0.02) continue;
                boolean dry = CelestialSpells.dry(eye.x + mx, eye.z + mz, volley);
                Vec3 a = v(x + 0.15, floor, z + 0.15), b = v(x + size - 0.15, floor, z + 0.15), d = v(x + size - 0.15, floor, z + size - 0.15), e = v(x + 0.15, floor, z + size - 0.15);
                int edge = dry ? argb(0x60FFC8, 0.75 * fade) : argb(WARNING, (0.2 + 0.6 * near) * fade);
                s.line(a, b, 0.05, edge, edge);
                s.line(b, d, 0.05, edge, edge);
                s.line(d, e, 0.05, edge, edge);
                s.line(e, a, 0.05, edge, edge);
                if (dry) {
                    s.glow(a, b, b.add(0, 5, 0), a.add(0, 5, 0), argb(0x60FFC8, 0.14 * fade), argb(0x60FFC8, 0));
                    s.glow(e, d, d.add(0, 5, 0), e.add(0, 5, 0), argb(0x60FFC8, 0.14 * fade), argb(0x60FFC8, 0));
                    continue;
                }
                s.glow(a, b, d, e, argb(0xC00810, 0.16 * near * fade), argb(0xC00810, 0.16 * near * fade));
                for (int n = 0; n < 6; n++) {
                    int id = (cx + i) * 91 + (cz + j) * 17 + n;
                    // they come down together at the end of the count, and in ones and twos before it
                    double drop = n < 4 ? left * 5.2 + chance(id, 4) * 6 : ((chance(id, 5) - time * 0.09) % 1 + 1) % 1 * 60;
                    if (drop > 62) continue;
                    double px = x + chance(id, 1) * size, pz = z + chance(id, 2) * size, y = floor - 3 + drop;
                    Vec3 tip = v(px, y, pz), tail = tip.add(1.1, 4.2, 0.5);
                    s.line(tail, tip, 0.05, argb(0x80C0FF, 0), argb(0xF4FCFF, fade));
                    s.line(tail, tip, 0.17, argb(0x60A8FF, 0), argb(0x80C8FF, 0.5 * fade));
                }
            }
        }
    }

    /** A blade made of light and dark steel, its point toward {@code way}. */
    private static void weapon(Sculpt s, Vec3 at, Vec3 way, double size, int rgb, int kind) {
        Vec3 side = way.cross(v(0.1, 1, 0.05)).normalize(), up = side.cross(way);
        Vec3 butt = at.subtract(way.scale(size * 0.45)), tip = at.add(way.scale(size * 0.62));
        if (kind % 3 == 1) {
            s.rod(butt.subtract(way.scale(size * 0.3)), at.add(way.scale(size * 0.35)), size * 0.022, Grain.WOOD, shade(rgb, 0.6));
            Vec3 neck = at.add(way.scale(size * 0.3));
            s.quad(neck, neck.add(side.scale(size * 0.09)).add(way.scale(size * 0.1)), tip, neck.subtract(side.scale(size * 0.09)).add(way.scale(size * -0.1)), Grain.IRON, rgb);
            return;
        }
        double wide = size * (kind % 3 == 2 ? 0.1 : 0.055);
        Vec3 root = at.subtract(way.scale(size * 0.2)), point = tip;
        for (int f = -1; f <= 1; f += 2) {
            Vec3 ridge = up.scale(wide * 0.3 * f);
            s.quad(root.add(side.scale(wide)), root.add(ridge), point, point.subtract(way.scale(size * 0.12)).add(side.scale(wide * 0.9)), Grain.IRON, rgb);
            s.quad(root.subtract(side.scale(wide)), root.add(ridge), point, point.subtract(way.scale(size * 0.12)).subtract(side.scale(wide * 0.9)), Grain.IRON, shade(rgb, 0.8));
        }
        s.rod(root.subtract(side.scale(wide * 2.4)), root.add(side.scale(wide * 2.4)), size * 0.022, Grain.BRONZE, 0x584858);
        s.rod(butt, root, size * 0.018, Grain.WOOD, 0x201018);
    }

    private static final int[] STEEL = {0x3A2A34, 0x54303C, 0x2A2430, 0x6A4048};

    /** The mouth the weapons come out of: black in the middle, crimson at the lips, ringed with the ones who held them. */
    private static void arsenal(Sculpt s, Cast c, Vec3 at, Vec3 eye, float t, float time, double over) {
        Vec3 heart = CelestialSpells.vortex(c).subtract(eye), side = c.side();
        Vec3 up = v(0, 1, 0).add(c.way().scale(0.4)).normalize();
        double open = smooth(0, c.kind().wind, t) * over, r = c.size() * 0.72 * open;
        if (r < 0.1) return;
        for (int ringAt = 0; ringAt < 9; ringAt++) {
            double a0 = ringAt / 9.0, a1 = (ringAt + 1) / 9.0;
            for (int i = 0; i < 28; i++) {
                double turn = time * 0.05 * (2.2 - a0), a = i * Math.PI / 14 + turn + a0 * 3.6, b = a + Math.PI / 14;
                Vec3 p = on(heart, side, up, a, r * a0), q = on(heart, side, up, b, r * a0), m = on(heart, side, up, b + 0.4, r * a1), n = on(heart, side, up, a + 0.4, r * a1);
                double dark = 0.95 * open * (1 - smooth(0.55, 1, a0)), arm = Math.pow(0.5 + 0.5 * Math.sin(i * Math.PI * 6 / 14), 3);
                s.gloom(p, q, m, n, argb(0x08020A, dark), argb(0x14040C, 0.95 * open * (1 - smooth(0.55, 1, a1))));
                if (ringAt > 1) s.glow(p, q, m, n, argb(0xFF2034, arm * 0.7 * open * a0), argb(0xA00820, arm * 0.6 * open * a1 * (ringAt == 8 ? 0 : 1)));
            }
        }
        int count = c.size() > 40 ? 30 : 9;
        for (int i = 0; i < count; i++) {
            double a = i * 2.4 - time * (0.02 + 0.015 * chance(i, 1)), out = r * (0.45 + 0.6 * chance(i, 2));
            Vec3 p = on(heart, side, up, a, out).add(c.way().scale(c.size() * 0.1 * (chance(i, 3) - 0.3)));
            Vec3 way = c.way().scale(0.7).add(on(Vec3.ZERO, side, up, a + 1.4, 0.7)).add(0, -0.25, 0).normalize();
            weapon(s, p, way, c.size() * (0.08 + 0.09 * chance(i, 4)) * open, STEEL[i % 4], i);
            if (i % 3 == 0) s.line(p, p.subtract(way.scale(c.size() * 0.16)), c.size() * 0.008, argb(0xFF3048, 0.6 * open), argb(0x800010, 0));
        }
        // those who carried them, and carry them still
        for (int i = 0; i < (c.size() > 40 ? 10 : 0); i++) {
            double a = i * 0.628 + time * 0.012, tall = 9 + 5 * chance(i, 9);
            Vec3 foot = on(heart, side, up, a, r * 1.02).subtract(c.way().scale(4)), head = foot.add(0, tall, 0);
            Vec3 across = foot.cross(v(0, 1, 0)).normalize().scale(tall * 0.24);
            s.gloom(head.subtract(across.scale(0.5)), head.add(across.scale(0.5)), foot.add(across), foot.subtract(across), argb(0x100008, 0.85 * open), argb(0x100008, 0));
            s.gloom(head.subtract(across.scale(0.25)), head.add(across.scale(0.25)), head.add(across.scale(0.2)).add(0, tall * 0.2, 0), head.subtract(across.scale(0.2)).add(0, tall * 0.2, 0), argb(0x100008, 0.9 * open), argb(0x100008, 0.8 * open));
            Vec3 gaze = head.add(0, tall * 0.09, 0).scale(0.995);
            for (int e = -1; e <= 1; e += 2) s.orb(gaze.add(across.scale(0.09 * e)), tall * 0.035, argb(0xFF4050, open));
        }
        if (c.size() < 40) return;
        // the aura: red threads that everyone under it wades through
        for (int i = 0; i < 40; i++) {
            double x = Mth.positiveModulo(chance(i, 11) * 30 - eye.x + time * 0.02, 30) - 15, z = Mth.positiveModulo(chance(i, 12) * 30 - eye.z, 30) - 15, y = Mth.positiveModulo(chance(i, 13) * 14 - eye.y + time * 0.05, 14) - 7;
            if (at.add(-x, -y, -z).length() > c.size() * 1.35) continue;
            s.line(v(x, y, z), v(x + 0.4 * Math.sin(time * 0.1 + i), y + 1.4, z), 0.03, argb(0xFF2838, 0), argb(0xFF2838, 0.6 * open));
        }
    }

    private static Vec3 on(Vec3 at, Vec3 side, Vec3 up, double a, double r) {
        return at.add(side.scale(Math.cos(a) * r)).add(up.scale(Math.sin(a) * r));
    }

    /** The sword goes in, and the ground answers in a standing wave of silver. */
    private static void collapse(Sculpt s, Cast c, Vec3 at, float t, float time, double warn) {
        int wind = c.kind().wind;
        if (warn > 0.01) {
            for (int i = 0; i < 4; i++) circle(s, at.add(0, 0.15, 0), 4 + i * 9 + (t * 0.25) % 9, 0.09, argb(WARNING, 0.6 * warn));
            s.line(at.add(0, 60, 0), at, 0.5, argb(SILVER, 0), argb(0xFFFFFF, 0.9 * warn));
        }
        double wave = CelestialSpells.ripple(c, t);
        if (wave > 0 && wave < 95) {
            double show = 1 - smooth(60, 95, wave), high = 6.5 * show + 1;
            for (int i = 0; i < 72; i++) {
                double a = i * Math.PI / 36, b = (i + 1) * Math.PI / 36, crest = high * (0.8 + 0.4 * chance(i, (int) (t / 3))), next = high * (0.8 + 0.4 * chance((i + 1) % 72, (int) (t / 3)));
                Vec3 p = at.add(Math.cos(a) * wave, -0.5, Math.sin(a) * wave), q = at.add(Math.cos(b) * wave, -0.5, Math.sin(b) * wave);
                s.glow(p, q, q.add(0, next, 0), p.add(0, crest, 0), argb(0xF4FAFF, 0.85 * show), argb(0x90C0FF, 0));
                Vec3 pi = at.add(Math.cos(a) * wave * 0.9, 0.1, Math.sin(a) * wave * 0.9), qi = at.add(Math.cos(b) * wave * 0.9, 0.1, Math.sin(b) * wave * 0.9);
                s.glow(p.add(0, 0.6, 0), q.add(0, 0.6, 0), qi, pi, argb(0xD0E8FF, 0.6 * show), argb(0x5080C0, 0));
                // its foot is the part that kills
                if (i % 2 == 0) s.line(p.add(0, 0.7, 0), q.add(0, 0.7, 0), 0.14, argb(WARNING, 0.8 * show), argb(WARNING, 0.8 * show));
            }
        }
        double k = (t - wind) / 60;
        if (k < 0 || k > 1) return;
        s.line(at, at.add(0, 90, 0), 3 * (1 - k), argb(0xFFFFFF, 1 - k), argb(SILVER, 0));
        for (int i = 0; i < 44; i++) {
            double a = i * 2.4, r = (6 + 40 * chance(i, 1)) * Math.sqrt(k) + 2, up = (18 + 22 * chance(i, 2)) * 4 * k * (1 - k) - 4 * k;
            Vec3 p = at.add(Math.cos(a) * r, up, Math.sin(a) * r);
            chunk(s, p, 0.5 + 1.8 * chance(i, 3), i, time * 0.12 * (chance(i, 4) - 0.5), i % 3 == 0 ? 0x9CC4DC : 0x24202E);
        }
    }

    /** A tumbling piece of land. */
    private static void chunk(Sculpt s, Vec3 at, double size, int seed, double turn, int rgb) {
        Vec3 side = v(Math.cos(turn * 3 + seed), 0.3 * Math.sin(turn + seed), Math.sin(turn * 3 + seed)).normalize(), up = side.cross(v(0.2, 0.3, 1)).normalize(), way = side.cross(up);
        Vec3[] ring = Sculpt.ring(at, side, way, size, size * (0.6 + 0.5 * chance(seed, 8)), 5, seed);
        Vec3 top = at.add(up.scale(size * (0.6 + 0.5 * chance(seed, 6)))), foot = at.subtract(up.scale(size * (0.5 + 0.8 * chance(seed, 7))));
        for (int i = 0; i < 5; i++) {
            int j = (i + 1) % 5;
            s.quad(ring[i], ring[j], top, top, Grain.ROCK, shade(rgb, 0.8 + 0.4 * chance(seed, i)));
            s.quad(ring[j], ring[i], foot, foot, Grain.ROCK, shade(rgb, 0.5 + 0.3 * chance(seed, i + 9)));
        }
    }

    /** A black moon with fire all round its edge. */
    private static void moon(Sculpt s, Cast c, Vec3 at, float t, float time) {
        int wind = c.kind().wind, life = c.kind().life;
        double in = smooth(0, wind, t) * (1 - smooth(life - 16, life + 14, t)), r = c.size() * (0.25 + 0.75 * in);
        if (in < 0.01) return;
        Vec3 heart = at.add(0, CelestialSpells.MOON_HIGH + 60 * (1 - in), 0);
        s.ball(heart, r, r, r, 26, Grain.ROCK, 0x0C0A14, 0.05);
        Vec3 to = heart.normalize(), side = to.cross(v(0, 1, 0.01)).normalize(), up = side.cross(to);
        // what is seen of a ball is a little wider than its middle, from near by
        double away = heart.length(), rim = away > r * 1.02 ? r / Math.sqrt(1 - Mth.square(r / away)) : r * 3;
        int steps = 64;
        for (int layer = 0; layer < 3; layer++) {
            double reach = new double[]{1.07, 1.28, 1.8}[layer];
            int in0 = new int[]{0xFFFFFF, 0xE0D0FF, 0x9060FF}[layer];
            for (int i = 0; i < steps; i++) {
                double a = i * Math.PI * 2 / steps, b = (i + 1) * Math.PI * 2 / steps;
                double la = reach + (layer == 1 ? 0.2 * Math.pow(chance(i, (int) (time / 7)), 3) : 0.05 * Math.sin(i * 1.7 + time * 0.05)), lb = reach + (layer == 1 ? 0.2 * Math.pow(chance((i + 1) % steps, (int) (time / 7)), 3) : 0.05 * Math.sin((i + 1) % steps * 1.7 + time * 0.05));
                s.glow(on(heart, side, up, a, rim * 0.985), on(heart, side, up, b, rim * 0.985), on(heart, side, up, b, rim * lb), on(heart, side, up, a, rim * la),
                        argb(in0, new double[]{0.95, 0.6, 0.35}[layer] * in), argb(in0, 0));
            }
        }
        // cloud and stone drawn up to it
        for (int i = 0; i < 36; i++) {
            double u = (chance(i, 1) + time * (0.004 + 0.006 * chance(i, 2))) % 1, a = i * 2.4 + u * 2.5, far = (75 - 55 * u) * Math.sqrt(chance(i, 3));
            Vec3 p = at.add(Math.cos(a) * far, -20 + u * (CelestialSpells.MOON_HIGH - r + 25), Math.sin(a) * far);
            if (t < wind) continue;
            if (i % 3 == 0) s.line(p, p.add(0, 11, 0), 1.6, argb(0xC0B0FF, 0), argb(0xD8D0FF, 0.3 * in * Math.sin(u * Math.PI)));
            else chunk(s, p, (0.4 + 1.6 * chance(i, 4)) * Math.sin(u * Math.PI), i, time * 0.03, 0x2A2436);
        }
    }

    /** One of the stones he tears loose: black glass, with pale runes burning in it. */
    private static void monolith(Sculpt s, Vec3 at, double size, int seed, float time, double lit) {
        double turn = time * 0.03 + seed;
        Vec3 side = v(Math.cos(turn), 0, Math.sin(turn)), way = v(-side.z, 0, side.x);
        Vec3[] last = null;
        double[] wide = {0.12, 0.6, 0.95, 1, 0.72, 0.3}, high = {-1.35, -0.8, -0.2, 0.3, 0.72, 0.95};
        for (int i = 0; i < 6; i++) {
            Vec3[] ring = new Vec3[8];
            for (int k = 0; k < 8; k++) {
                double a = k * Math.PI / 4, r = size * wide[i] * (0.82 + 0.36 * chance(seed + i, k));
                ring[k] = at.add(side.scale(Math.cos(a) * r)).add(way.scale(Math.sin(a) * r)).add(0, size * (high[i] + 0.12 * chance(seed + k, i)), 0);
            }
            if (last != null) s.skin(last, ring, Grain.ROCK, i > 3 ? 0x3A3450 : 0x1E1A2A, 0.4);
            last = ring;
        }
        for (int i = 0; i < 9; i++) {
            double a = i * 0.7, y = (chance(seed, i) - 0.45) * size;
            Vec3 out = side.scale(Math.cos(a)).add(way.scale(Math.sin(a))), along = way.scale(Math.cos(a)).subtract(side.scale(Math.sin(a)));
            Vec3 p = at.add(out.scale(size * 1.06)).add(0, y, 0);
            int colour = argb(i % 2 == 0 ? 0x90F4FF : 0xB070FF, lit);
            s.line(p.subtract(0, size * 0.16, 0), p.add(0, size * 0.16, 0), size * 0.022, colour, colour);
            s.line(p.subtract(along.scale(size * 0.1)).add(0, size * 0.07, 0), p.add(along.scale(size * 0.1)).add(0, size * 0.02, 0), size * 0.02, colour, colour);
        }
        s.orb(at, size * 1.7, argb(0x6050C0, 0.22 * lit));
    }

    private static void monoliths(Sculpt s, Casting one, Vec3 eye, float t, float time, float partial) {
        Cast c = one.c;
        Entity boss = world.getEntity(c.source());
        Vec3 centre = (boss == null ? c.at() : boss.getPosition(partial)).subtract(eye);
        for (int i = 0; i < CelestialSpells.stones(c); i++) {
            if (t >= CelestialSpells.thrown(c, i)) continue;
            double size = 6.5 + 2.5 * chance(c.seed(), i), k = smooth(14 + i * 3, 46 + i * 3, t);
            Vec3 to = centre.add(CelestialSpells.orbit(c, i, t)), from = i < one.quarries.size() ? one.quarries.get(i).subtract(eye) : to.subtract(0, 40, 0);
            Vec3 at = from.lerp(to, k).add(0, 10 * Math.sin(k * Math.PI), 0);
            if (t < 26) {
                // it shakes before it comes away
                at = at.add(0.25 * Math.sin(time * 2.3 + i), 0, 0.25 * Math.cos(time * 2.7 + i));
                s.orb(from, size * 1.8, argb(0x9060FF, 0.35 * smooth(0, 14, t)));
            }
            double grown = smooth(0, 12, t);
            monolith(s, at, size * grown, c.seed() + i, time, 0.3 + 0.7 * k);
            s.line(centre.add(0, 1.2, 0), at, 0.12, argb(0xC0F0FF, 0.7 * grown), argb(0x9060FF, 0.4 * grown));
            for (int d = 0; d < 5; d++) {
                double fall = (time * 0.03 + d * 0.2) % 1;
                chunk(s, at.add((chance(d, i) - 0.5) * size * 2, -size - 14 * fall * fall, (chance(d, i + 4) - 0.5) * size * 2), 0.5 * (1 - fall) * grown, d + i * 9, time * 0.1, 0x282236);
            }
        }
    }

    /** The river of the dead: pale jade, with hands in it, and lanterns on chains that nobody holds. */
    private static void river(Sculpt s, Cast c, Vec3 at, float t, float time, double warn, double over) {
        Vec3 side = c.side(), way = c.way();
        double reach = CelestialSpells.RIVER, bank = CelestialSpells.BANK, in = smooth(8, c.kind().wind + 6, t) * over;
        for (int e = -1; e <= 1; e += 2) {
            Vec3 a = at.add(side.scale(bank * e)).subtract(way.scale(reach)), b = at.add(side.scale(bank * e)).add(way.scale(reach));
            mark(s, a, b, 0.12, Math.max(0.75 * warn, 0.45 * in));
        }
        for (int layer = 0; layer < 4; layer++) {
            double deep = -4 + layer * 1.7;
            for (int i = 0; i < 30; i++) {
                for (int j = 0; j < 4; j++) {
                    Vec3[] p = new Vec3[4];
                    for (int k = 0; k < 4; k++) {
                        double along = (i + (k == 1 || k == 2 ? 1 : 0)) / 30.0 * 2 - 1, across = (j + (k > 1 ? 1 : 0)) / 4.0 * 2 - 1;
                        double y = deep * in + 1.1 * Math.sin(along * 14 - time * 0.16 + layer * 1.3 + across) + 0.5 * Math.sin(across * 5 + time * 0.1);
                        p[k] = at.add(way.scale(along * reach)).add(side.scale(across * bank)).add(0, y - 10 * (1 - in), 0);
                    }
                    double lit = (0.16 + 0.16 * Math.pow(Math.max(0, Math.sin(i * 0.9 + j * 1.7 - time * 0.2 + layer)), 2)) * in;
                    s.glow(p[0], p[1], p[2], p[3], argb(layer == 3 ? 0xE0FFF0 : 0x70D8B0, lit), argb(0xA8F0D0, lit));
                }
            }
        }
        for (int i = 0; i < 26; i++) {
            double u = (chance(i, 1) + time * 0.004) % 1, across = (chance(i, 2) * 2 - 1) * bank * 0.9, grab = 2.2 + 2.6 * Math.max(0, Math.sin(time * 0.07 + i * 2));
            Vec3 root = at.add(way.scale((u * 2 - 1) * reach)).add(side.scale(across)).add(0, 0.2, 0);
            Vec3 wrist = root.add(0, grab * in, 0).add(way.scale(0.5 * Math.sin(time * 0.09 + i)));
            int pale = argb(0xD0FFE8, 0.75 * in), faint = argb(0x60C8A0, 0);
            s.line(root, wrist, 0.17, faint, pale);
            for (int f = -2; f <= 2; f++) {
                Vec3 joint = wrist.add(side.scale(f * 0.16)).add(0, 0.5, 0), tip = joint.add(way.scale(0.35)).add(0, 0.28 - 0.06 * f * f, 0);
                s.line(wrist, joint, 0.06, pale, pale);
                s.line(joint, tip, 0.045, pale, pale);
            }
        }
        for (int i = 0; i < 6; i++) {
            Vec3 a = at.add(way.scale(-reach + i * 15)).add(side.scale(i % 2 == 0 ? -5 : 5)).add(0, 3 + 7 * in, 0), b = a.add(way.scale(15)).add(side.scale(i % 2 == 0 ? 10 : -10)), last = null;
            for (int k = 0; k <= 9; k++) {
                Vec3 p = a.lerp(b, k / 9.0).add(0, -2.6 * Math.sin(k / 9.0 * Math.PI) + 0.3 * Math.sin(time * 0.05 + k), 0);
                if (last != null && in > 0.5) s.rod(last, p, 0.05, Grain.IRON, 0x586468);
                if (k % 3 == 1 && in > 0.5) {
                    Vec3 low = p.subtract(0, 0.9, 0);
                    s.box(low.subtract(0.25, 0.3, 0.25), low.add(0.25, 0.3, 0.25), Grain.SILK, 0xF0E0A0);
                    s.orb(low, 1.7, argb(0x90FFC8, 0.6 * in));
                }
                last = p;
            }
        }
        // where it goes: two swords of light standing crossed
        Vec3 end = at.add(way.scale(reach - 3));
        double sharp = smooth(c.kind().wind - 6, c.kind().wind + 10, t) * over;
        for (int e = -1; e <= 1; e += 2) {
            Vec3 a = end.add(side.scale(12 * e)).add(0, -9, 0), b = end.add(side.scale(-12 * e)).add(0, 17, 0);
            s.line(a, b, 0.5 * sharp, argb(0xFFFFFF, sharp), argb(0xFFF0F0, sharp));
            s.line(a, b, 1.7 * sharp, argb(CRIMSON, 0.7 * sharp), argb(CRIMSON, 0.7 * sharp));
            s.line(a, b, 4 * sharp, argb(0xC0D0E8, 0.25 * sharp), argb(0xC0D0E8, 0.25 * sharp));
        }
        if (warn > 0) circle(s, end, 5, 0.1, argb(WARNING, 0.8 * warn));
    }

    /** Frost that goes out from him as a dome and stays standing. */
    private static void dome(Sculpt s, Cast c, Vec3 at, float t, double warn) {
        int wind = c.kind().wind;
        double size = c.size();
        if (warn > 0.01) {
            for (int i = 0; i < 3; i++) circle(s, at.add(0, 0.2, 0), size * (1 - ((t * 0.02 + i / 3.0) % 1)), size > 40 ? 0.3 : 0.05, argb(0xA8E8FF, 0.6 * warn));
            if (size > 40) circle(s, at.add(0, 0.2, 0), size, 0.35, argb(WARNING, 0.7 * warn));
        }
        double k = (t - wind) / 9;
        if (k < 0) return;
        double r = size * smooth(0, 1, k), show = 1 - smooth(wind + 30, wind + 72, t);
        if (show < 0.01) return;
        int around = 40, rows = 12;
        for (int i = 0; i < rows; i++) {
            double e0 = -0.35 + i * 1.92 / rows, e1 = e0 + 1.92 / rows;
            for (int j = 0; j < around; j++) {
                double a = j * Math.PI * 2 / around + (i % 2) * 0.08, b = a + Math.PI * 2 / around;
                Vec3 p = ball(at, r, e0, a), q = ball(at, r, e0, b), m = ball(at, r, e1, b), n = ball(at, r, e1, a);
                double facet = 0.05 + 0.22 * Math.pow(chance(i * 41, j), 3);
                s.glow(p, q, m, n, argb(0x90D8FF, facet * show), argb(0xD8F6FF, facet * show));
                if (chance(i, j * 3) < 0.4) s.line(p, m, size * 0.0022, argb(0xF0FCFF, 0.7 * show), argb(0xF0FCFF, 0.7 * show));
            }
        }
        s.band(at.add(0, 0.12, 0), r * 0.75, r, argb(0xB0E8FF, 0), argb(0xF0FCFF, 0.7 * show));
    }

    private static Vec3 ball(Vec3 at, double r, double e, double a) {
        return at.add(Math.cos(e) * Math.cos(a) * r, Math.sin(e) * r, Math.cos(e) * Math.sin(a) * r);
    }

    /** Heaven drawn down to a sword's point, and then let go. */
    private static void extinction(Sculpt s, Cast c, Vec3 at, Vec3 eye, float t, float time) {
        int wind = c.kind().wind;
        double r = c.size();
        if (t < wind + 2) {
            double k = Mth.clamp(t / wind, 0, 1);
            for (int i = 0; i < 3; i++) circle(s, at.add(0, 0.25 + i * 14 - 14, 0), r, 0.16 + 0.2 * k, argb(WARNING, 0.55 + 0.4 * k));
            circle(s, at.add(0, 0.25, 0), r * (1 - k), 0.14, argb(0xFFE0C0, 0.9));
            for (int i = 0; i < 24; i++) {
                double a = i * Math.PI / 12;
                Vec3 p = at.add(Math.cos(a) * r, -14, Math.sin(a) * r);
                s.line(p, p.add(0, 50, 0), 0.12, argb(WARNING, 0.6 * k), argb(WARNING, 0));
            }
            Entity boss = world.getEntity(c.source());
            Vec3 tip = boss == null ? at.add(0, 70, 0) : boss.position().add(0, 3.4, 0).subtract(eye);
            int beat = calm() ? 0 : (int) (time / 3);
            for (int i = 0; i < 11; i++) {
                double a = chance(beat, i) * 6.28, far = 60 + 160 * chance(beat, i + 20);
                Vec3 from = i < 4 ? v(-eye.x, 520 - eye.y, -eye.z).add(Math.cos(a) * 200, 0, Math.sin(a) * 200) : tip.add(Math.cos(a) * far, 60 * chance(beat, i + 40) - 10, Math.sin(a) * far);
                s.bolt(from, tip, 11, i < 4 ? 60 : 14, i < 4 ? 1.8 : 0.5, argb(i % 2 == 0 ? 0xFFE8D8 : 0xFF4858, 0.9 * k), beat * 13 + i);
            }
            s.orb(tip, 1 + 9 * k * k, argb(0xFF6050, k));
            s.orb(tip, 0.5 + 3.4 * k * k, argb(0xFFFFFF, k));
            return;
        }
        double k = (t - wind) / 30, show = 1 - smooth(0.8, 1.25, k);
        if (show < 0.01) return;
        double open = smooth(-0.02, 0.12, k), low = -190, high = 560;
        for (int layer = 0; layer < 4; layer++) {
            double rr = r * new double[]{1.12, 1, 0.72, 0.4}[layer] * open * (layer == 0 ? 1 + 0.03 * Math.sin(time * 1.3) : 1);
            int colour = new int[]{0xFF1828, 0xFF5038, 0xFFD890, 0xFFFFFF}[layer];
            for (int i = 0; i < 40; i++) {
                double a = i * Math.PI / 20 + time * 0.05 * (layer - 1.5), b = a + Math.PI / 20, lit = new double[]{0.35, 0.5, 0.6, 0.85}[layer] * show * (0.75 + 0.25 * chance(i, (int) time + layer));
                Vec3 p = at.add(Math.cos(a) * rr, low, Math.sin(a) * rr), q = at.add(Math.cos(b) * rr, low, Math.sin(b) * rr);
                s.glow(p, q, q.add(0, high - low, 0), p.add(0, high - low, 0), argb(colour, lit), argb(colour, lit * 0.8));
            }
        }
        for (int i = 0; i < 5; i++) {
            double u = (k * 2 + i / 5.0) % 1;
            s.band(at.add(0, 1 + i * 9, 0), r * (1 + u * 1.6), r * (1.08 + u * 2.2), argb(0xFFF0D8, 0.7 * show * (1 - u)), argb(0xFF2030, 0));
        }
        for (int i = 0; i < 40; i++) {
            double u = (chance(i, 1) + k * 1.4) % 1, a = i * 2.4 + u * 4, rr = r * (0.5 + 0.6 * chance(i, 2));
            chunk(s, at.add(Math.cos(a) * rr, -20 + 150 * u, Math.sin(a) * rr), (0.5 + 2 * chance(i, 3)) * (1 - u), i, time * 0.2, 0x30202A);
        }
    }

    // ---- single blows ----

    private static void blow(Sculpt s, Blow b, Vec3 eye, float t, float time) {
        Strike k = b.s;
        Vec3 from = k.from().subtract(eye), to = k.to().subtract(eye), way = to.subtract(from);
        double warn = k.delay() == 0 ? 0 : Mth.clamp(t / k.delay(), 0, 1), left = t - k.over();
        way = way.lengthSqr() < 1e-6 ? v(0, 1, 0) : way.normalize();
        switch (k.what()) {
            case LANCE -> lance(s, k, from, to, way, t, warn, left);
            case CRESCENT -> crescent(s, k, eye, from, to, way, t, warn, left);
            case METEOR -> {
                if (left < 0) {
                    // a ball of red lines where it will burst, and one closing in to say when
                    double near = Mth.clamp(t / k.over(), 0, 1);
                    globe(s, to, k.size(), argb(WARNING, 0.45 + 0.4 * near));
                    circle(s, to, k.size() * (1 + 1.6 * (1 - near)), 0.09, argb(0xFFC0A0, 0.8));
                    Vec3 at = k.where(t).subtract(eye), before = k.where(t - 3).subtract(eye);
                    monolith(s, at, k.size() * 0.95, k.seed(), time * 3, 1);
                    if (t > k.delay()) {
                        for (int i = 0; i < 6; i++) {
                            Vec3 tail = before.subtract(at).scale(1.5 + i * 0.5).add((chance(i, 1) - 0.5) * k.size(), (chance(i, 2) - 0.5) * k.size(), (chance(i, 3) - 0.5) * k.size());
                            s.line(at, at.add(tail), k.size() * 0.3, argb(i % 2 == 0 ? 0xA0F4FF : 0xB070FF, 0.7), argb(0x6040C0, 0));
                        }
                        s.orb(at, k.size() * 1.5, argb(0xC0E8FF, 0.4));
                    }
                } else {
                    double u = left / 26, r = k.size() * (0.6 + 1.5 * Math.sqrt(u));
                    s.orb(to, r * 1.5 * (1 - u), argb(0xF0F8FF, 1 - u));
                    globe(s, to, r, argb(0x90D8FF, 0.7 * (1 - u)));
                    s.band(to, r * 0.7, r * 1.3, argb(0xC0A0FF, 0.6 * (1 - u)), argb(0x8060FF, 0));
                    for (int i = 0; i < 22; i++) {
                        Vec3 out = ball(Vec3.ZERO, 1, chance(k.seed(), i) * 2.6 - 1, i * 2.4);
                        chunk(s, to.add(out.scale(r * 1.4)).subtract(0, 9 * u * u, 0), (0.4 + 1.5 * chance(i, 5)) * (1 - u), i, time * 0.2, 0x282236);
                    }
                }
            }
            case SPIRE -> {
                if (left < 0) {
                    circle(s, to.add(0, 0.12, 0), k.size(), 0.07, argb(WARNING, 0.5 + 0.4 * warn));
                    circle(s, to.add(0, 0.12, 0), k.size() * warn, 0.05, argb(0xFFB0A0, 0.8));
                    for (int i = 0; i < 6; i++) s.bolt(to.add(0, 0.1, 0), to.add(Math.cos(i * 1.05) * k.size() * warn, 0.1, Math.sin(i * 1.05) * k.size() * warn), 4, 0.5, 0.05, argb(0xB0ECFF, warn), k.seed() + i);
                } else {
                    double up = smooth(-1, 2.5, left), sink = 1 - smooth(8, 14, left);
                    for (int i = 0; i < 7; i++) {
                        double a = i * 0.9, r = i == 0 ? 0 : k.size() * 0.62, tall = (i == 0 ? 14 : 5 + 5 * chance(k.seed(), i)) * up * sink;
                        Vec3 foot = to.add(Math.cos(a) * r, -1, Math.sin(a) * r);
                        s.spike(foot, foot.add(Math.cos(a) * r * 0.5, tall, Math.sin(a) * r * 0.5), i == 0 ? 2 : 1, 5, Grain.PLAIN, i % 2 == 0 ? 0xA8DCF4 : 0x342C48);
                    }
                    s.band(to.add(0, 0.2, 0), k.size() * (0.8 + left * 0.2), k.size() * (1.2 + left * 0.3), argb(0xE0F8FF, 0.7 * sink), argb(0x80C0FF, 0));
                }
            }
            case CUBE -> cube(s, b, to, t, time, warn);
            default -> { }
        }
    }

    private static void globe(Sculpt s, Vec3 at, double r, int colour) {
        for (int k = 0; k < 3; k++) {
            Vec3 last = null;
            for (int i = 0; i <= 24; i++) {
                double a = i * Math.PI / 12, x = Math.cos(a) * r, y = Math.sin(a) * r;
                Vec3 p = at.add(k == 0 ? v(x, 0, y) : k == 1 ? v(x, y, 0) : v(0, x, y));
                if (last != null) s.line(last, p, 0.05 + r * 0.004, colour, colour);
                last = p;
            }
        }
    }

    private static void lance(Sculpt s, Strike k, Vec3 from, Vec3 to, Vec3 way, float t, double warn, double left) {
        boolean charge = k.size() > 2.2;
        if (left < 0) {
            Vec3 tip = from.lerp(to, smooth(0, 0.35, warn));
            mark(s, from, tip, charge ? 0.2 : 0.06, 0.35 + 0.5 * warn);
            if (charge) {
                // as wide as he will sweep
                Vec3 side = way.cross(v(0, 1, 0.001)).normalize().scale(k.size());
                for (int e = -1; e <= 1; e += 2) mark(s, from.add(side.scale(e)), tip.add(side.scale(e)), 0.07, 0.3 + 0.4 * warn);
            } else {
                double size = k.size() * 4;
                weapon(s, from.subtract(way.scale(size * 0.5 * warn)), way, size, STEEL[k.seed() & 3], k.seed() & 7);
                s.orb(from, k.size() * 1.4 * warn, argb(CRIMSON, 0.7 * warn));
            }
            return;
        }
        double fade = 1 - left / 12;
        if (fade <= 0) return;
        if (!charge) {
            double run = smooth(0, 2, left);
            weapon(s, from.lerp(to, run), way, k.size() * 4 * fade, STEEL[k.seed() & 3], k.seed() & 7);
            s.line(from, from.lerp(to, run), 0.16 * fade, argb(0xFFE0E0, 0), argb(0xFFF0F0, fade));
            s.line(from, from.lerp(to, run), k.size() * 0.7 * fade, argb(0xFF2038, 0.1 * fade), argb(0xFF2038, 0.75 * fade));
            if (run > 0.9) s.orb(to, k.size() * (2 + left * 0.4), argb(0xFF5060, 0.7 * fade));
        } else {
            s.line(from, to, 0.5 * fade, argb(0xF4FCFF, fade), argb(0xFFFFFF, fade));
            s.line(from, to, k.size() * fade, argb(AZURE, 0.4 * fade), argb(AZURE, 0.6 * fade));
        }
    }

    /** A flying half-moon of sword light; those that fall from the black moon are dark, with a silver lip. */
    private static void crescent(Sculpt s, Strike k, Vec3 eye, Vec3 from, Vec3 to, Vec3 way, float t, double warn, double left) {
        boolean dark = k.from().y - k.to().y > 55;
        if (t < k.delay()) {
            mark(s, from.lerp(to, dark ? 0.35 : 0), from.lerp(to, dark ? 0.35 + 0.65 * warn : Math.min(1, warn * 1.6)), 0.09, 0.3 + 0.5 * warn);
            if (!dark) s.orb(from, 0.4 + 0.9 * warn, argb(SILVER, 0.8 * warn));
            return;
        }
        double fade = 1 - Math.max(0, left) / 12;
        Vec3 at = k.where(t).subtract(eye), side = way.cross(v(0, 1, 0.001)).normalize(), up = side.cross(way);
        double roll = (chance(k.seed(), 3) - 0.5) * 1.9, half = k.size() * 0.55;
        Vec3 along = side.scale(Math.cos(roll)).add(up.scale(Math.sin(roll)));
        Vec3 lastEdge = null, lastBack = null;
        for (int i = 0; i <= 18; i++) {
            double u = i / 9.0 - 1, thick = half * 0.55 * (1 - u * u);
            Vec3 edge = at.add(along.scale(u * half * 1.15)).subtract(way.scale(u * u * half * 0.75)), back = edge.subtract(way.scale(thick + 0.02));
            if (lastEdge != null) {
                if (dark) s.gloom(lastEdge, edge, back, lastBack, argb(0x06040C, 0.95 * fade), argb(0x120A20, 0.5 * fade));
                else s.glow(lastEdge, edge, back, lastBack, argb(0xE8F8FF, 0.9 * fade), argb(0x50A8FF, 0));
                s.line(lastEdge, edge, 0.1, argb(0xFFFFFF, fade), argb(0xFFFFFF, fade));
                s.line(lastEdge, edge, 0.5, argb(dark ? 0xB090FF : 0x80D0FF, 0.6 * fade), argb(dark ? 0xB090FF : 0x80D0FF, 0.6 * fade));
                if (i % 3 == 0) s.line(edge, edge.subtract(way.scale(half * 1.7)), 0.16, argb(dark ? 0x9070FF : 0x70C0FF, 0.5 * fade), argb(0x4060C0, 0));
            }
            lastEdge = edge;
            lastBack = back;
        }
    }

    private static final int[][] EDGES = {{0, 1}, {1, 3}, {3, 2}, {2, 0}, {4, 5}, {5, 7}, {7, 6}, {6, 4}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
    private static final int[][] FACES = {{0, 1, 3, 2}, {4, 5, 7, 6}, {0, 1, 5, 4}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 3, 7, 5}};

    /** The golden seal: open and turning while it can still be left, then shut. */
    private static void cube(Sculpt s, Blow b, Vec3 at, float t, float time, double warn) {
        double shut = t - b.s.delay(), size = b.s.size() * (1 + 0.8 * (1 - smooth(0, 1, warn))), turn = (1 - smooth(0, 1, warn)) * 1.6, show = 0.35 + 0.65 * warn;
        Vec3 heart = at.add(0, 1, 0);
        double burst = 0;
        if (shut > 0 && !b.shut) show *= 1 - shut / 8;
        if (shut > 48) {
            burst = (shut - 48) / 10;
            show *= 1 - burst;
        }
        if (show <= 0.01) return;
        Vec3[] corner = new Vec3[8];
        for (int i = 0; i < 8; i++) {
            double x = (i & 1) == 0 ? -size : size, y = (i & 2) == 0 ? -size : size, z = (i & 4) == 0 ? -size : size;
            corner[i] = heart.add(x * Math.cos(turn) - z * Math.sin(turn), y, x * Math.sin(turn) + z * Math.cos(turn));
        }
        for (int f = 0; f < 6; f++) {
            Vec3 a = corner[FACES[f][0]], c = corner[FACES[f][1]], d = corner[FACES[f][2]], e = corner[FACES[f][3]], middle = a.add(d).scale(0.5);
            Vec3 off = middle.subtract(heart).scale(burst * 2.5);
            a = a.add(off);
            c = c.add(off);
            d = d.add(off);
            e = e.add(off);
            middle = middle.add(off);
            int face = argb(GOLD, (shut > 0 ? 0.24 : 0.07) * show);
            s.glow(a, c, d, e, face, face);
            // a character on every side
            Vec3 x = c.subtract(a).normalize(), y = e.subtract(a).normalize();
            int ink = argb(0xFFF4C8, show);
            for (int i = 0; i < 3; i++) s.line(middle.add(x.scale(-size * 0.4)).add(y.scale(size * (0.42 - i * 0.4))), middle.add(x.scale(size * 0.4)).add(y.scale(size * (0.42 - i * 0.4))), 0.05, ink, ink);
            s.line(middle.add(y.scale(size * 0.6)), middle.subtract(y.scale(size * 0.6)), 0.05, ink, ink);
            Vec3 last = null;
            for (int i = 0; i <= 16; i++) {
                double q = i * Math.PI / 8 + time * 0.04;
                Vec3 p = middle.add(x.scale(Math.cos(q) * size * 0.78)).add(y.scale(Math.sin(q) * size * 0.78));
                if (last != null) s.line(last, p, 0.04, argb(GOLD, show), argb(GOLD, show));
                last = p;
            }
        }
        int colour = argb(shut > 0 ? 0xFFF8DC : t % 6 < 3 ? WARNING : GOLD, show);
        if (burst == 0) for (int[] edge : EDGES) s.line(corner[edge[0]], corner[edge[1]], 0.09, colour, colour);
    }

    // ---- his body ----

    /** Legs folded, hands on the sword across his knees, head bowed. */
    static void seat(HumanoidModel<?> model) {
        model.body.xRot = 0.06f;
        model.body.yRot = 0;
        limb(model.rightLeg, -1.42f, 0.95f, 0.1f);
        limb(model.leftLeg, -1.42f, -0.95f, -0.1f);
        limb(model.rightArm, -0.72f, -0.32f, 0.1f);
        limb(model.leftArm, -0.72f, 0.32f, -0.1f);
        model.head.xRot = 0.42f;
        model.head.yRot = model.head.zRot = 0;
        model.hat.copyFrom(model.head);
    }

    private static void limb(ModelPart part, float x, float y, float z) {
        part.xRot = x;
        part.yRot = y;
        part.zRot = z;
    }

    private static final int DEEP = 0x4668AC, SLATE = 0x7CA6DC, PALE = 0xF2F8FF, CYAN = 0xACE8FA, METAL = 0xC4D4E2, HAIR = 0x15161F, GEM = 0x58D0FF;

    /**
     * What he wears, built on the bones of the ordinary body. Measures are in blocks and, as in all models, up is down.
     * The parts that never bend are built once.
     */
    static class Regalia<T extends LivingEntity> extends RenderLayer<T, HumanoidModel<T>> {
        private static final Sculpt CHEST = chest(), SKIRT = skirt(), POOL = pool(), HEAD = head(), RIGHT = arm(-1), LEFT = arm(1);
        private static final Sculpt LOOSE = new Sculpt();

        Regalia(RenderLayerParent<T, HumanoidModel<T>> parent) {
            super(parent);
        }

        private static Vec3[] hoop(double y, double wide, double deep, int sides) {
            return Sculpt.ring(v(0, y, 0), v(1, 0, 0), v(0, 0, 1), wide, deep, sides, Math.PI / sides);
        }

        private static void lathe(Sculpt s, double[][] rows, int sides, Grain grain, int rgb, double uneven) {
            Vec3[] last = null;
            for (double[] row : rows) {
                Vec3[] hoop = hoop(row[0], row[1], row[2], sides);
                if (last != null) s.skin(last, hoop, grain, rgb, uneven);
                last = hoop;
            }
        }

        private static Sculpt chest() {
            Sculpt s = new Sculpt();
            lathe(s, new double[][]{{-0.02, 0.2, 0.13}, {0.04, 0.29, 0.165}, {0.3, 0.27, 0.165}, {0.56, 0.235, 0.15}, {0.72, 0.265, 0.165}}, 12, Grain.SILK, DEEP, 0.12);
            // the pale robe shows where the dark one crosses
            for (int e = -1; e <= 1; e += 2) {
                Vec3 neck = v(0.1 * e, -0.03, -0.155), hip = v(-0.07 * e, 0.58, -0.17);
                s.quad(neck, neck.add(0.085 * e, 0.02, 0.012), hip.add(0.13 * e, 0, 0.012), hip, Grain.SILK, PALE);
                s.bright = true;
                s.rod(neck.add(0.088 * e, 0.02, -0.004), hip.add(0.132 * e, 0, -0.004), 0.008, Grain.PLAIN, CYAN);
                s.bright = false;
                // stitched flames
                for (int i = 0; i < 4; i++) s.spike(v(0.2 * e, 0.16 + i * 0.1, -0.13), v((0.23 + 0.02 * (i % 2)) * e, 0.06 + i * 0.1, -0.135), 0.013, 3, Grain.PLAIN, CYAN);
            }
            lathe(s, new double[][]{{-0.07, 0.13, 0.13}, {0.0, 0.2, 0.15}}, 10, Grain.SILK, PALE, 0.05);
            // the belt, its stone and its chains
            lathe(s, new double[][]{{0.58, 0.262, 0.185}, {0.6, 0.275, 0.195}, {0.7, 0.28, 0.195}, {0.72, 0.265, 0.185}}, 14, Grain.BRONZE, METAL, 0.2);
            s.ball(v(0, 0.65, -0.2), 0.07, 0.07, 0.035, 8, Grain.BRONZE, METAL, 0);
            s.bright = true;
            s.ball(v(0, 0.65, -0.225), 0.042, 0.042, 0.026, 8, Grain.PLAIN, GEM, 0);
            for (int e = -1; e <= 1; e += 2) s.ball(v(0.17 * e, 0.65, -0.165), 0.024, 0.024, 0.018, 6, Grain.PLAIN, GEM, 0);
            s.bright = false;
            for (int e = -1; e <= 1; e += 2) {
                for (int row = 0; row < 2; row++) {
                    Vec3 last = null;
                    for (int i = 0; i <= 8; i++) {
                        double t = i / 8.0;
                        Vec3 p = v(e * (0.05 + 0.2 * t), 0.7 + (0.1 + 0.07 * row) * Math.sin(t * Math.PI), -0.215 + 0.08 * t * t);
                        if (last != null) s.rod(last, p, 0.009, Grain.IRON, METAL);
                        last = p;
                    }
                }
            }
            // a tassel from the stone
            s.rod(v(0, 0.72, -0.225), v(0, 0.92, -0.245), 0.012, Grain.SILK, CYAN);
            s.spike(v(0, 1.12, -0.255), v(0, 0.9, -0.245), 0.04, 6, Grain.SILK, CYAN);
            return s;
        }

        /** A split outer robe, ragged at the hem, over a pale one. */
        private static Sculpt skirt() {
            Sculpt s = new Sculpt();
            double[] y = {0.68, 0.9, 1.12, 1.32}, wide = {0.27, 0.33, 0.4, 0.47}, deep = {0.18, 0.24, 0.31, 0.38};
            for (int layer = 0; layer < 2; layer++) {
                int sides = 18;
                double in = layer == 0 ? 0.9 : 1.04;
                for (int r = 0; r < 3; r++) {
                    Vec3[] a = hoop(y[r], wide[r] * in, deep[r] * in, sides), b = hoop(y[r + 1], wide[r + 1] * in, deep[r + 1] * in, sides);
                    for (int i = 0; i < sides; i++) {
                        int j = (i + 1) % sides;
                        double around = (i + 0.5) * Math.PI * 2 / sides + Math.PI / sides;
                        // the dark robe stands open in front
                        if (layer == 1 && Math.sin(around) < -0.72) continue;
                        double tatter = r == 2 ? (layer == 1 ? 0.22 : 0.08) * chance(i, layer + 3) : 0;
                        int rgb = layer == 0 ? PALE : i % 5 == 0 ? SLATE : DEEP;
                        s.quad(a[i], a[j], b[j].add(0, r == 2 ? 0.08 * chance(i, 9) : 0, 0), b[i].add(0, tatter, 0), Grain.SILK, shade(rgb, 0.85 + 0.25 * chance(i, r)));
                        if (layer == 1 && r == 2) {
                            s.bright = true;
                            s.rod(b[i].add(0, tatter, 0), b[j].add(0, 0.08 * chance(i, 9), 0), 0.007, Grain.PLAIN, 0x70C4E0);
                            s.bright = false;
                        }
                    }
                }
            }
            return s;
        }

        /** The same robe as it lies about him when he sits. */
        private static Sculpt pool() {
            Sculpt s = new Sculpt();
            lathe(s, new double[][]{{0.62, 0.27, 0.19}, {0.72, 0.4, 0.42}, {0.8, 0.58, 0.6}, {0.9, 0.74, 0.76}, {0.925, 0.86, 0.88}}, 20, Grain.SILK, DEEP, 0.3);
            lathe(s, new double[][]{{0.66, 0.29, 0.21}, {0.76, 0.46, 0.5}, {0.84, 0.54, 0.6}}, 20, Grain.SILK, PALE, 0.12);
            for (int i = 0; i < 20; i++) {
                double a = i * Math.PI / 10, r = 0.86 + 0.16 * chance(i, 4);
                Vec3 p = v(Math.cos(a) * 0.84, 0.92, Math.sin(a) * 0.86), q = v(Math.cos(a + 0.31) * 0.84, 0.92, Math.sin(a + 0.31) * 0.86);
                s.quad(p, q, v(Math.cos(a + 0.2) * r, 0.935, Math.sin(a + 0.2) * r), p, Grain.SILK, i % 3 == 0 ? CYAN : DEEP);
            }
            sword(s, v(-0.62, 0.62, -0.36), v(1, 0.03, 0).normalize(), v(0, 0.25, 1).normalize());
            return s;
        }

        /** The crown of silver flames, and the hair about his face. */
        private static Sculpt head() {
            Sculpt s = new Sculpt();
            // hair, drawn up from the brow to a knot at the crown
            s.ball(v(0, -0.36, 0.04), 0.275, 0.2, 0.265, 12, Grain.SILK, HAIR, 0.25);
            s.ball(v(0, -0.2, 0.12), 0.27, 0.27, 0.19, 12, Grain.SILK, HAIR, 0.25);   // and all down the back of his head
            s.ball(v(0, -0.6, 0.1), 0.1, 0.09, 0.1, 8, Grain.SILK, HAIR, 0.2);
            for (int e = -1; e <= 1; e += 2) {
                s.tube(new Vec3[]{v(0.1 * e, -0.5, -0.24), v(0.23 * e, -0.38, -0.275), v(0.265 * e, -0.16, -0.25), v(0.25 * e, 0.12, -0.24), v(0.28 * e, 0.34, -0.2)},
                        new double[]{0.03, 0.045, 0.038, 0.028, 0.004}, 5, Grain.SILK, HAIR, 0.3);
                s.tube(new Vec3[]{v(0.02 * e, -0.5, -0.25), v(0.09 * e, -0.38, -0.295), v(0.14 * e, -0.24, -0.285)}, new double[]{0.03, 0.03, 0.003}, 4, Grain.SILK, HAIR, 0.3);
                s.ball(v(0.235 * e, -0.2, 0.03), 0.055, 0.25, 0.21, 7, Grain.SILK, HAIR, 0.2);
            }
            for (int i = -3; i <= 3; i++) {
                double a = i * 0.36, tall = 0.27 - 0.035 * Math.abs(i);
                Vec3 foot = v(Math.sin(a) * 0.17, -0.52, 0.03 - Math.cos(a) * 0.17), waist = foot.add(Math.sin(a) * 0.09, -tall * 0.5, -0.02), tip = foot.add(Math.sin(a) * 0.05, -tall, 0.05);
                s.tube(new Vec3[]{foot, waist, tip}, new double[]{0.03, 0.026, 0.002}, 4, Grain.BRONZE, i % 2 == 0 ? METAL : 0x88B8E0, 0.15);
            }
            s.tube(Sculpt.ring(v(0, -0.52, 0.03), v(1, 0, 0), v(0, 0, 1), 0.175, 0.175, 14, 0), filled(14, 0.018), 4, Grain.BRONZE, METAL, 0.1);
            s.bright = true;
            s.ball(v(0, -0.57, -0.155), 0.028, 0.042, 0.02, 6, Grain.PLAIN, GEM, 0);
            s.bright = false;
            return s;
        }

        private static double[] filled(int n, double value) {
            double[] all = new double[n];
            java.util.Arrays.fill(all, value);
            return all;
        }

        /** A sleeve as wide as a bell, and over the shoulder a guard shaped like a breaking wave of flame. */
        private static Sculpt arm(int e) {
            Sculpt s = new Sculpt();
            double x = 0.0625 * e;
            Vec3[] last = null, lastIn = null;
            double[] y = {-0.1, 0.16, 0.36, 0.56, 0.7}, wide = {0.15, 0.145, 0.17, 0.235, 0.3};
            for (int i = 0; i < y.length; i++) {
                Vec3 at = v(x, y[i], i > 2 ? 0.03 * (i - 2) : 0);
                Vec3[] out = Sculpt.ring(at, v(1, 0, 0), v(0, 0, 1), wide[i] * 0.86, wide[i], 12, 0), in = Sculpt.ring(at, v(1, 0, 0), v(0, 0, 1), wide[i] * 0.76, wide[i] * 0.9, 12, 0);
                if (last != null) s.skin(last, out, Grain.SILK, i > 3 ? CYAN : DEEP, 0.15);
                if (i > 2) s.skin(lastIn, in, Grain.SILK, PALE, 0.1);
                last = out;
                lastIn = in;
            }
            // the back of the sleeve hangs in a long point
            Vec3 a = v(x - 0.12, 0.66, 0.24), b = v(x + 0.12, 0.66, 0.24);
            s.quad(a, b, v(x + 0.03, 1.06, 0.4), v(x - 0.03, 1.02, 0.4), Grain.SILK, DEEP);
            s.quad(a.add(0, 0, -0.14), b.add(0, 0, -0.14), v(x + 0.03, 1.04, 0.38), v(x - 0.03, 1.0, 0.38), Grain.SILK, SLATE);
            for (int layer = 0; layer < 3; layer++) {
                double low = layer * 0.075;
                s.ball(v(x + 0.045 * e, -0.1 + low, 0), 0.17 - layer * 0.012, 0.075, 0.19 - layer * 0.012, 9, Grain.BRONZE, layer == 1 ? 0x7CA8D0 : METAL, 0.2);
                for (int i = -2; i <= 2; i++) {
                    double z = i * 0.075, long_ = 0.3 - layer * 0.07 - 0.03 * i * i;
                    Vec3 foot = v(x + 0.12 * e, -0.11 + low, z), bend = foot.add(long_ * 0.62 * e, -long_ * 0.25, z * 0.5), tip = foot.add(long_ * 0.85 * e, -long_ * 0.95, z * 0.9 + 0.03);
                    s.tube(new Vec3[]{foot, bend, tip}, new double[]{0.036, 0.028, 0.002}, 4, Grain.BRONZE, (i + layer) % 2 == 0 ? METAL : 0x8CD4F0, 0.15);
                }
            }
            s.bright = true;
            s.ball(v(x + 0.13 * e, -0.05, -0.15), 0.03, 0.04, 0.02, 6, Grain.PLAIN, GEM, 0);
            s.bright = false;
            return s;
        }

        /** A long straight sword of glacial silver: from its pommel, along a way, flat across another. */
        private static void sword(Sculpt s, Vec3 from, Vec3 way, Vec3 flat) {
            Vec3 thin = way.cross(flat).normalize();
            Vec3 guard = from.add(way.scale(0.3)), tip = from.add(way.scale(1.85));
            s.rod(from, guard, 0.02, Grain.SILK, 0x2C4468);
            s.ball(from, 0.032, 0.032, 0.032, 6, Grain.BRONZE, METAL, 0);
            for (int e = -1; e <= 1; e += 2) {
                s.tube(new Vec3[]{guard, guard.add(flat.scale(0.09 * e)).add(way.scale(0.02)), guard.add(flat.scale(0.15 * e)).add(way.scale(-0.05))}, new double[]{0.03, 0.022, 0.003}, 4, Grain.BRONZE, METAL, 0.1);
                for (int f = -1; f <= 1; f += 2) {
                    Vec3 ridge = thin.scale(0.013 * f), edge = flat.scale(0.042 * e), neck = tip.subtract(way.scale(0.2));
                    s.quad(guard.add(edge), guard.add(ridge), neck.add(ridge), neck.add(edge), Grain.PLAIN, f * e > 0 ? 0xDCEEFA : 0xA8C4DC);
                    s.quad(neck.add(edge), neck.add(ridge), tip, tip, Grain.PLAIN, 0xE8F6FF);
                }
            }
            s.bright = true;
            s.ball(guard, 0.026, 0.026, 0.026, 6, Grain.PLAIN, GEM, 0);
            for (int e = -1; e <= 1; e += 2) s.rod(guard.add(way.scale(0.12)).add(thin.scale(0.015 * e)), tip.subtract(way.scale(0.4)).add(thin.scale(0.015 * e)), 0.005, Grain.PLAIN, GEM);
            s.bright = false;
        }

        /** Hair and ribbons, which follow how he moves. */
        private static void streamer(Sculpt s, Vec3 root, Vec3 way, double length, double width, double phase, float time, int rgb, boolean lit) {
            Vec3[] path = new Vec3[10];
            double[] thick = new double[10];
            for (int i = 0; i < 10; i++) {
                double t = i / 9.0, wave = Math.sin(time * 0.11 + phase + t * 5) * 0.12 * t;
                path[i] = root.add(way.scale(length * t)).add(wave, 0.24 * length * t * t + 0.5 * wave, 0);
                thick[i] = width * (1 - 0.92 * t) + 0.002;
            }
            if (!lit) {
                s.tube(path, thick, 5, Grain.SILK, rgb, 0.3);
                return;
            }
            s.bright = true;
            for (int i = 0; i < 9; i++) {
                Vec3 a = v(0, thick[i] * 1.6, 0.4 * thick[i]), b = v(0, thick[i + 1] * 1.6, 0.4 * thick[i + 1]);
                s.quad(path[i].add(a), path[i].subtract(a), path[i + 1].subtract(b), path[i + 1].add(b), Grain.SILK, shade(rgb, 0.85 + 0.15 * Math.sin(i + time * 0.1)));
            }
            s.bright = false;
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, T entity, float swing, float amount, float partial, float age, float yaw, float pitch) {
            if (entity.isInvisible() || !(entity instanceof NirvanaBossEntity boss)) return;
            HumanoidModel<T> model = getParentModel();
            boolean seated = boss.seated(), mad = boss.phase() >= 3 || boss.deathTime > 0;
            // when he goes, he goes a thread at a time
            double gone = boss.deathTime > 0 ? smooth(35, 98, boss.deathTime + partial) : 0;
            float time = age + entity.getId();
            Vec3 pace = entity.getDeltaMovement();
            double rush = Math.min(1, pace.length() / 1.2);
            // so far down in the storm he carries his own light
            int lit = Math.max(light, LightTexture.pack(12, 6));

            pose.pushPose();
            model.body.translateAndRotate(pose);
            CHEST.draw(pose, buffers, lit, gone);
            (seated ? POOL : SKIRT).draw(pose, buffers, lit, gone);
            Sculpt s = LOOSE.clear();
            for (int e = -1; e <= 1; e += 2) {
                streamer(s, v(0.14 * e, 0.62, 0.19), v(0.25 * e, seated ? 0.05 : 0.5 - 0.6 * rush - (mad ? 0.5 : 0), 1).normalize(), 1.5, 0.035, e, time, 0x8CE4FF, true);
                streamer(s, v(0.2 * e, 0.02, 0.16), v(0.4 * e, seated ? 0.2 : 0.3 - 0.5 * rush - (mad ? 0.7 : 0), 1).normalize(), 1.2, 0.028, e * 2 + 1, time, 0xC8F4FF, true);
            }
            s.draw(pose, buffers, lit, gone);
            pose.popPose();

            pose.pushPose();
            model.head.translateAndRotate(pose);
            HEAD.draw(pose, buffers, lit, gone);
            s.clear();
            Vec3 back = mad ? v(0, -0.75, 0.75) : v(0, seated ? 0.55 : 0.35 - 0.45 * rush, seated ? 0.5 : 0.9);
            for (int i = 0; i < 6; i++) {
                streamer(s, v((i - 2.5) * 0.022, -0.62, 0.17), back.add((i - 2.5) * 0.09, 0.06 * (i % 3), 0).normalize(), seated ? 0.85 : 1.25 - 0.1 * (i % 3), 0.05, i * 0.5, time * (mad ? 1.8f : 1), HAIR, false);
            }
            for (int e = -1; e <= 1; e += 2) streamer(s, v(0.03 * e, -0.6, 0.19), back.add(0.16 * e, 0.12, 0).normalize(), 1.05, 0.02, e * 1.7, time, 0x8CE4FF, true);
            if (mad) {
                s.bright = true;
                for (int e = -1; e <= 1; e += 2) s.box(v(0.125 * e - 0.05, -0.243, -0.256), v(0.125 * e + 0.05, -0.2, -0.25), Grain.PLAIN, 0xFF2030);
                s.bright = false;
            } else if (seated) {
                // eyes shut on whatever it is he grieves for
                for (int e = -1; e <= 1; e += 2) {
                    s.box(v(0.125 * e - 0.064, -0.252, -0.254), v(0.125 * e + 0.064, -0.186, -0.25), Grain.PLAIN, 0xE6C2AC);
                    s.box(v(0.125 * e - 0.064, -0.2, -0.257), v(0.125 * e + 0.064, -0.188, -0.25), Grain.PLAIN, 0x2A2028);
                }
            }
            s.draw(pose, buffers, lit, gone);
            pose.popPose();

            pose.pushPose();
            model.rightArm.translateAndRotate(pose);
            RIGHT.draw(pose, buffers, lit, gone);
            if (!seated) {
                s.clear();
                sword(s, v(-0.06, 0.62, 0.24), v(0, 0.12, -1).normalize(), v(0, 1, 0.12).normalize());
                s.draw(pose, buffers, LightTexture.FULL_BRIGHT, gone);
            }
            pose.popPose();

            pose.pushPose();
            model.leftArm.translateAndRotate(pose);
            LEFT.draw(pose, buffers, lit, gone);
            if (!seated && gone < 0.3) {
                // what he holds in the other hand
                s.clear();
                Matrix4f into = new Matrix4f(pose.last().pose()).invert();
                Vector3f eye = into.transformPosition(new Vector3f());
                s.eye = new Vec3(eye);
                var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
                s.right = new Vec3(into.transformDirection(new Vector3f(camera.getLeftVector()))).normalize();
                s.up = new Vec3(into.transformDirection(new Vector3f(camera.getUpVector()))).normalize();
                Vec3 palm = v(0.06, 0.82, -0.04);
                int glow = mad ? 0xFF3848 : 0x50B8FF;
                s.orb(palm, 0.34 + 0.03 * Math.sin(time * 0.15), argb(glow, 0.75));
                s.orb(palm, 0.13, argb(0xFFFFFF, 1));
                for (int i = 0; i < 4; i++) {
                    double a = time * 0.13 + i * 1.57;
                    Vec3 p = palm.add(Math.cos(a) * 0.17, Math.sin(a * 1.3) * 0.1, Math.sin(a) * 0.17), q = palm.add(Math.cos(a - 0.8) * 0.17, Math.sin(a * 1.3 - 1) * 0.1, Math.sin(a - 0.8) * 0.17);
                    s.line(q, p, 0.02, argb(glow, 0), argb(0xD8F4FF, 0.9));
                }
                s.draw(pose, buffers, lit, 0);
            }
            pose.popPose();
        }
    }

    // ---- bar, flash and shake ----

    /** His bar: glacial silver, with the nine seals over it going out one after another. */
    private static void bar(CustomizeGuiOverlayEvent.BossEventProgress event) {
        if (!(event.getBossEvent().getName().getContents() instanceof TranslatableContents name) || !name.getKey().equals("bossbar.immortalpath.qing_xu")) return;
        event.setCanceled(true);
        event.setIncrement(26);
        int seals = 0, phase = 1;
        for (Boss boss : BOSSES.values()) {
            seals = boss.state.seals();
            phase = boss.state.phase();
        }
        GuiGraphics g = event.getGuiGraphics();
        int x = event.getX(), y = event.getY(), width = 182, filled = (int) (width * Mth.clamp(event.getBossEvent().getProgress(), 0, 1));
        boolean mad = phase == 3;
        g.fill(x - 3, y - 3, x + width + 3, y + 8, mad ? 0xFF501018 : 0xFF3C5468);
        g.fill(x - 1, y - 1, x + width + 1, y + 6, 0xFF0A1018);
        if (filled > 0) {
            g.fillGradient(x, y, x + filled, y + 5, mad ? 0xFFFFB0A8 : 0xFFF0FAFF, mad ? 0xFFC01028 : 0xFF58A8D8);
            g.fill(x, y, x + filled, y + 1, 0xFFFFFFFF);
        }
        for (float at : new float[]{NirvanaBossEntity.THIRD, NirvanaBossEntity.SECOND}) g.fill(x + (int) (width * at), y - 1, x + (int) (width * at) + 1, y + 6, 0xFFFFD870);
        for (int i = 0; i < 9; i++) {
            int px = x + width / 2 - 40 + i * 9;
            g.fill(px, y + 10, px + 6, y + 13, i < seals ? 0xFFFFD870 : 0xFF401820);
        }
        g.drawCenteredString(Minecraft.getInstance().font, event.getBossEvent().getName(), x + width / 2, y - 13, mad ? 0xFFFFA0A0 : 0xFFE0F4FF);
    }

    private static void overlay(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (flash <= 0 || mc.options.hideGui || calm()) return;
        float strength = mc.options.screenEffectScale().get().floatValue();
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), argb(flashed, Math.min(1, flash / 8f) * 0.75f * strength));
    }

    static void register(IEventBus modBus) {
        modBus.addListener((RegisterGuiLayersEvent event) -> event.registerAboveAll(
                ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "qing_flash"), (graphics, delta) -> overlay(graphics)));
        NeoForge.EVENT_BUS.addListener(NirvanaBossClient::tick);
        NeoForge.EVENT_BUS.addListener(NirvanaBossClient::render);
        NeoForge.EVENT_BUS.addListener(NirvanaBossClient::bar);
        NeoForge.EVENT_BUS.addListener((ViewportEvent.ComputeCameraAngles event) -> {
            if (shake < 0.05f) return;
            float t = (float) (clock + event.getPartialTick()), strength = shake * 0.55f * Minecraft.getInstance().options.screenEffectScale().get().floatValue();
            event.setPitch(event.getPitch() + Mth.sin(t * 5.3f) * strength);
            event.setRoll(event.getRoll() + Mth.sin(t * 3.9f) * strength);
        });
    }
}
