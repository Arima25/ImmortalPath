package com.immortalpath;

import com.immortalpath.AscensionPassage.Sign;
import com.immortalpath.AscensionPassage.Stage;
import com.immortalpath.AscensionPassage.Voyage;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * Surtr reaches for whoever killed his child. The hand cannot be hurt: it is outlived. It strikes the deck in three
 * ways, each shown first: a palm falling on one spot, fingers raking a band of the deck, and embers thrown to be parried.
 * Halfway through it closes on the ship itself, and must be hacked loose.
 */
class SurtrChase {
    static final int RIP = 90, CHASE = 500, BARRIER = 200;
    /** How much striking or channelling the barrier takes. */
    static final int HOLD = 60;
    private static final double WALL = -17;
    /** Ticks the hand takes to close, and the longest it can hold on. */
    static final int CLOSING = 44, GRIP = 140;
    /** What it costs the ship if nobody pries it off. */
    private static final float CRUSHED = 14;

    private final Voyage v;
    private int blow;
    /** Ticks since the hand began to close, -1 while it is open; and how far the crew has pried it loose. */
    int grip = -1, pried;

    SurtrChase(Voyage voyage) {
        v = voyage;
    }

    /** The sky tears behind the stern. The words are "void.immortalpath.surtr_roar", for the owner to change. */
    void rip(int t) {
        if (t == 20) {
            AscensionPassage.show(v.level, Sign.RIP, v.at, 1, 0, 50);
            AscensionPassage.sound(v.level, v.at, ImmortalSounds.SURTR_RIP);
        }
        if (t == 50) {
            AscensionPassage.show(v.level, Sign.ROAR, v.at, 1, 0, 40);
            AscensionPassage.sound(v.level, v.at, ImmortalSounds.SURTR_ROAR);
            for (ServerPlayer player : v.sailors()) {
                player.displayClientMessage(Component.translatable("void.immortalpath.surtr_roar")
                        .withStyle(ChatFormatting.RED, ChatFormatting.BOLD), false);
            }
        }
        if (t >= RIP) {
            AscensionPassage.next(v, Stage.CHASE, "run");
            blow = 0;
            grip = -1;
        }
    }

    void chase(int t) {
        if (t >= CHASE) {
            AscensionPassage.next(v, Stage.BARRIER, "barrier");
            AscensionPassage.show(v.level, Sign.WALL, v.at.add(0, 0, WALL), 1, 0, BARRIER);
            v.crack = 0;
            return;
        }
        if (grip >= 0) {
            hold();
            return;
        }
        if (t < 30 || t > CHASE - 40 || t % 60 != 30) return;
        List<ServerPlayer> crew = v.sailors();
        Vec3 mark = crew.get(v.random.nextInt(crew.size())).position();
        // the palm and the rake take turns, with embers between, faster toward the end
        if (blow++ == 3) {
            grasp();
            return;
        }
        switch ((blow - 1) % 4) {
            case 0 -> slam(mark);
            case 2 -> sweep(mark);
            default -> embers(mark);
        }
    }

    /** Four fingers over the masts, claws for the port rail, and the thumb under the keel. */
    void grasp() {
        grip = pried = 0;
        AscensionPassage.show(v.level, Sign.GRASP, v.at, 1, 0, CLOSING);
        AscensionPassage.sound(v.level, v.at, ImmortalSounds.SHIP_GROAN);
        v.tell("grasp");
    }

    /** Claws land along the port rail; then each blow struck at them loosens the hand. */
    private void hold() {
        if (++grip == CLOSING) {
            AscensionPassage.sound(v.level, v.at, ImmortalSounds.SURTR_SLAM);
            v.damage(4);
            for (ServerPlayer player : v.sailors()) if (atClaws(player)) AscensionPassage.meet(player, 0.3f, false);
        }
        if (grip <= CLOSING) return;
        for (ServerPlayer player : v.sailors()) {
            if (atClaws(player) && player.swinging && player.swingTime <= 1) pry(player);
        }
        if (grip < 0) return;
        if (grip % 30 == 0) {
            v.damage(1);
            AscensionPassage.sound(v.level, v.at, ImmortalSounds.SHIP_GROAN);
        }
        if (grip >= CLOSING + GRIP) {
            v.damage(CRUSHED);
            loose();
        }
    }

    /** Within a sword's reach of the port rail. */
    private boolean atClaws(Player player) {
        Vec3 to = player.position().subtract(v.at);
        return to.x < -2.5 && to.x > -10 && Math.abs(to.z) < 17 && Math.abs(to.y) < 6;
    }

    void pry(ServerPlayer player) {
        AscensionPassage.show(v.level, Sign.KNOCK, player.getEyePosition().add(-2, 0, 0), 1, 0, 12);
        if (++pried < 7 + 3 * (v.sailors().size() - 1)) return;
        v.tell("grasp_loosed");
        loose();
    }

    private void loose() {
        grip = -1;
        AscensionPassage.show(v.level, Sign.GRASP, v.at, 0, 0, 1);
        AscensionPassage.sound(v.level, v.at, ImmortalSounds.VOID_BURST);
    }

    void slam(Vec3 mark) {
        v.strike(Sign.SLAM, new Vec3(mark.x, v.at.y, mark.z), 3.6, 0, 0.35f, 7, false, 30);
    }

    void sweep(Vec3 mark) {
        // along the ship or across it
        double turn = v.random.nextBoolean() ? 0 : Math.PI / 2;
        v.strike(Sign.SWEEP, new Vec3(mark.x, v.at.y, mark.z), 2.6, turn, 0.3f, 6, false, 32);
    }

    void embers(Vec3 mark) {
        for (int i = 0; i < 5; i++) {
            Vec3 at = i == 0 ? mark : v.at.add(v.random.nextInt(11) - 5, 0, v.random.nextInt(21) - 11);
            v.strike(Sign.SHARD, at, 1.7, 0, 0.12f, 2, true, 24 + i * 6);
        }
    }

    /** The wall between worlds. Blows and stillness at the prow both open it; if neither comes, the ship's own weight does. */
    void barrier(int t) {
        for (ServerPlayer player : v.sailors()) {
            if (!v.prow(player)) continue;
            v.crack += 1;
            if (player.swinging && player.swingTime <= 1) knock(player);
        }
        if (t % 50 == 25) embers(v.at);
        if (v.crack >= HOLD || t >= BARRIER) shatter();
    }

    void knock(ServerPlayer player) {
        v.crack += 10;
        AscensionPassage.show(v.level, Sign.KNOCK, player.getEyePosition().add(0, 0, -2), 1, 0, 12);
    }

    void shatter() {
        AscensionPassage.show(v.level, Sign.SHATTER, v.at.add(0, 0, WALL), 1, 0, 30);
        AscensionPassage.sound(v.level, v.at, ImmortalSounds.BARRIER_SHATTER);
        AscensionPassage.arrive(v);
    }
}
