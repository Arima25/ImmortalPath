package com.immortalpath;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

/** Three cards, one choice. Shown once after the tribulation; the Standing screen brings it back if dismissed. */
class DaoPathScreen extends Screen {
    private static final int CARD = 98, TALL = 168, GAP = 6;
    private static final int[] EDGE = {0xFF9FD8FF, 0xFFC9A66B, 0xFFE07088};

    private static boolean offered;
    private static int waited;

    DaoPathScreen() {
        super(Component.translatable("screen.immortalpath.dao_title"));
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || Network.client == null || !DaoPath.owed(Network.client.data())) {
                offered = false;
                waited = 0;
                return;
            }
            // let the clouds part before asking
            if (offered || mc.screen != null || ++waited < 80) return;
            offered = true;
            mc.setScreen(new DaoPathScreen());
        });
    }

    private int left() {
        return (width - CARD * 3 - GAP * 2) / 2;
    }

    private int top() {
        return (height - TALL) / 2 + 6;
    }

    @Override
    protected void init() {
        for (DaoPath.Path path : DaoPath.Path.values()) {
            int x = left() + path.ordinal() * (CARD + GAP);
            addRenderableWidget(Button.builder(Component.translatable("screen.immortalpath.dao_take"), button -> {
                PacketDistributor.sendToServer(new DaoPath.Choose(path.ordinal()));
                onClose();
            }).bounds(x + 8, top() + TALL - 24, CARD - 16, 18).build());
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(font, title, width / 2, top() - 16, 0xFFFFFF);
        for (DaoPath.Path path : DaoPath.Path.values()) {
            int x = left() + path.ordinal() * (CARD + GAP);
            g.drawCenteredString(font, path.title(), x + CARD / 2, top() + 8, EDGE[path.ordinal()]);
            int y = top() + 24;
            for (FormattedCharSequence row : font.split(path.text(), CARD - 10)) {
                g.drawString(font, row, x + 5, y, 0xD8D8D8, false);
                y += font.lineHeight + 1;
            }
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        for (DaoPath.Path path : DaoPath.Path.values()) {
            int x = left() + path.ordinal() * (CARD + GAP);
            g.fill(x, top(), x + CARD, top() + TALL, 0xD0101018);
            g.renderOutline(x, top(), CARD, TALL, EDGE[path.ordinal()]);
        }
    }
}
