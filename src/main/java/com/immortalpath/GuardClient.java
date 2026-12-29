package com.immortalpath;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** The roll key. The player's own client moves them, so there is no delay; the server grants the protection. */
class GuardClient {
    private static final KeyMapping ROLL = new KeyMapping("key.immortalpath.roll",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_X, "key.categories.immortalpath");
    private static final int TICKS = 6;

    private static Vec3 way;
    private static int tick;
    private static long last;

    static void register(IEventBus modBus) {
        modBus.addListener((RegisterKeyMappingsEvent event) -> event.register(ROLL));
        NeoForge.EVENT_BUS.addListener(GuardClient::onTick);
    }

    private static void onTick(ClientTickEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.isPaused()) {
            way = null;
            return;
        }
        while (ROLL.consumeClick()) roll(player);
        if (way == null) return;
        double speed = 0.75 * (1 - tick / (double) (TICKS + 1));
        player.setDeltaMovement(way.x * speed, player.getDeltaMovement().y, way.z * speed);
        if (++tick >= TICKS) way = null;
    }

    private static void roll(LocalPlayer player) {
        long now = player.level().getGameTime();
        if (Network.client == null || !player.isAlive() || player.isSpectator() || player.isPassenger()
                || Network.client.data().energy < Guard.ROLL_COST
                || now >= last && now - last < Guard.ROLL_EVERY) return;
        last = now;
        way = VoidStep.direction(player.getYRot(), 0, player.input.forwardImpulse, player.input.leftImpulse);
        tick = 0;
        PacketDistributor.sendToServer(new Guard.Roll());
    }
}
