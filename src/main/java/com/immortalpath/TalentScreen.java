package com.immortalpath;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/** The talent tree: a row to a realm, three ways in each. */
class TalentScreen extends Screen {
    private static final int WIDE = 100, GAP = 4, ROW = 42, HEIGHT = 34 + ROW * Talents.ROWS + 26;
    private final Screen back;
    /** What was drawn, so that the buttons are rebuilt when the server answers. */
    private int talents, rank;

    TalentScreen(Screen back) {
        super(Component.translatable("screen.immortalpath.talents_title"));
        this.back = back;
    }

    private static Cultivation data() {
        return Network.client.data();
    }

    private int left() {
        return (width - (WIDE * Talents.CHOICES + GAP * (Talents.CHOICES - 1))) / 2;
    }

    private int top() {
        return (height - HEIGHT) / 2;
    }

    @Override
    protected void init() {
        Cultivation c = data();
        talents = c.talents;
        rank = c.rank();
        for (Talents.Talent talent : Talents.Talent.values()) {
            Talents.Talent taken = Talents.taken(c, talent.row());
            boolean mine = taken == talent, open = c.rank() > talent.row() && taken == null;
            Component label = mine ? Component.literal("\u2714 ").append(talent.displayName()).withColor(0xFFE9B0)
                    : talent.displayName();
            Button button = Button.builder(label, b -> PacketDistributor.sendToServer(new Talents.Pick(talent.ordinal())))
                    .bounds(left() + talent.ordinal() % Talents.CHOICES * (WIDE + GAP), top() + 34 + talent.row() * ROW + 12,
                            WIDE, 20)
                    .tooltip(Tooltip.create(Component.translatable("talent.immortalpath." + talent.key + ".desc")))
                    .build();
            button.active = open;
            addRenderableWidget(button);
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.back"), b -> onClose())
                .bounds((width - 80) / 2, top() + HEIGHT - 20, 80, 20).build());
    }

    @Override
    public void tick() {
        if (Network.client != null && (data().talents != talents || data().rank() != rank)) rebuildWidgets();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(font, title, width / 2, top(), 0xFFE9B0);
        g.drawCenteredString(font, Component.translatable("screen.immortalpath.talents_hint"), width / 2, top() + 13, 0xA0A0A0);
        for (int row = 0; row < Talents.ROWS; row++) {
            RealmTier realm = RealmTier.of(row + 1);
            boolean open = data().rank() > row;
            g.drawString(font, Component.translatable("rank.immortalpath." + realm.key), left(), top() + 34 + row * ROW + 1,
                    open ? 0xC8E6FF : 0x707070);
        }
    }

    @Override
    public void onClose() {
        minecraft.setScreen(back);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
