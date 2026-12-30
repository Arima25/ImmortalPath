package com.immortalpath;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;

/** Only known blends reveal their ingredients. The ledger fits a 320 by 240 scaled window. */
final class TeaLedgerScreen extends Screen {
    private final Screen parent;
    private int selected = -1, x, y;

    TeaLedgerScreen(Screen parent) {
        super(Component.translatable("screen.immortalpath.tea"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        x = (width - 308) / 2;
        y = (height - 224) / 2;
        addRenderableWidget(Button.builder(Component.translatable("gui.back"), b -> onClose())
                .bounds(x + 205, y + 196, 90, 17).build());
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() { minecraft.setScreen(parent); }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0 && mx >= x + 8 && mx < x + 146 && my >= y + 28 && my < y + 210) {
            selected = (int) (my - y - 28) / 13;
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.renderBackground(g, mouseX, mouseY, partial);
        LoreClient.parchment(g, x, y, 308, 224);
        g.fill(x + 147, y + 8, x + 148, y + 216, 0x806a5132);
        g.fill(x + 8, y + 23, x + 142, y + 24, 0x806a5132);
    }

    private static ItemLike[] ingredients(TeaDao.Tea tea) {
        return switch (tea) {
            case MIST -> new ItemLike[]{MortalFarming.SPRING.get(), MortalFarming.RICE.get()};
            case PLUM -> new ItemLike[]{MortalFarming.PETAL.get(), MortalFarming.FROST.get()};
            case CINDER -> new ItemLike[]{MortalWares.EMBER_GINSENG.get(), MortalFarming.ASH.get()};
            case GHOST -> new ItemLike[]{Wild.VENOM_LILY.get(), Items.BONE_MEAL};
            case HARMONY -> new ItemLike[]{MortalWares.IRON_ROOT.get(), MortalWares.MOON_LOTUS.get()};
            case SKY -> new ItemLike[]{MortalWares.MOON_LOTUS.get(), Items.AMETHYST_SHARD};
            case MIRROR -> new ItemLike[]{MortalFarming.PETAL.get(), HeartDemon.CLEAR_HEART_PILL.get()};
            case HEAVENS -> new ItemLike[]{MortalWares.LOTUS_DEW.get(), SectReputation.SPIRIT_STONE.get()};
            default -> new ItemLike[]{};
        };
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        TeaDao.State state = Network.client == null ? TeaDao.State.EMPTY : Network.client.data().tea;
        TeaDao.Tea[] teas = TeaDao.Tea.values();
        g.drawString(font, title, x + 12, y + 11, 0x6e2822, false);
        g.drawString(font, Integer.bitCount(state.known()) + " / " + teas.length, x + 101, y + 11, 0x366652, false);
        for (TeaDao.Tea tea : teas) {
            int row = y + 28 + tea.ordinal() * 13;
            if (selected < 0 && state.knows(tea)) selected = tea.ordinal();
            boolean hover = mx >= x + 8 && mx < x + 146 && my >= row && my < row + 13;
            if (selected == tea.ordinal() || hover) g.fill(x + 8, row, x + 142, row + 12,
                    selected == tea.ordinal() ? 0xff31584c : 0x34584428);
            g.drawString(font, state.knows(tea) ? tea.title() : Component.literal("·  ·  ·"),
                    x + 13, row + 2, selected == tea.ordinal() ? 0xfff5da : 0x493323, false);
        }
        if (selected < 0 || !state.knows(teas[selected])) {
            g.drawWordWrap(font, Component.translatable("screen.immortalpath.tea_empty"), x + 158, y + 27, 138, 0x4d3426);
            return;
        }
        TeaDao.Tea tea = teas[selected];
        g.drawString(font, tea.title(), x + 158, y + 14, 0x752f28, false);
        g.fill(x + 158, y + 29, x + 293, y + 30, 0xff966040);
        ItemLike[] additions = ingredients(tea);
        for (int i = 0; i <= additions.length; i++) {
            int slot = x + 158 + 25 * i;
            g.fill(slot, y + 36, slot + 20, y + 56, 0x2245311a);
            g.renderItem(new ItemStack(i == 0 ? MortalFarming.LEAF.get() : additions[i - 1]), slot + 2, y + 38);
        }
        g.drawWordWrap(font, Component.translatable(tea.key() + ".notes"), x + 158, y + 65, 137, 0x3c2b1f);
        if (state.active() == tea.bit() && state.seconds() > 0) {
            g.drawString(font, Component.translatable("screen.immortalpath.tea_left", state.seconds()),
                    x + 158, y + 172, 0x285948, false);
        }
    }
}
