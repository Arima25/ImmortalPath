package com.immortalpath;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** The parchment a tablet is read on, and the Chronicle tab of the character screen. */
final class LoreClient {
    private static final int INK = 0x2A1C10;

    private LoreClient() {}

    static void open(LoreSites.Open page) {
        Minecraft.getInstance().setScreen(new Page(page.title(), page.body()));
    }

    /** Ink on parchment, {@code width} wide, from {@code y} down. */
    private static void ink(GuiGraphics g, Font font, Component text, int x, int y, int width) {
        for (FormattedCharSequence row : font.split(text, width)) {
            g.drawString(font, row, x, y, INK, false);
            y += font.lineHeight + 2;
        }
    }

    private static void parchment(GuiGraphics g, int x, int y, int width, int height) {
        g.fill(x, y, x + width, y + height, 0xFFE4D3A8);
        g.renderOutline(x, y, width, height, 0xFF6B4A2A);
        g.renderOutline(x + 3, y + 3, width - 6, height - 6, 0x806B4A2A);
    }

    static class Page extends Screen {
        private static final int WIDE = 232, TALL = 170;
        private final Component body;

        Page(Component title, Component body) {
            super(title);
            this.body = body;
        }

        @Override
        protected void init() {
            addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
                    .bounds((width - 80) / 2, (height + TALL) / 2 - 24, 80, 16).build());
        }

        @Override
        public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            super.renderBackground(g, mouseX, mouseY, partialTick);
            parchment(g, (width - WIDE) / 2, (height - TALL) / 2, WIDE, TALL);
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            super.render(g, mouseX, mouseY, partialTick);
            int top = (height - TALL) / 2;
            g.drawString(font, title, (width - font.width(title)) / 2, top + 12, 0x7A2A20, false);
            ink(g, font, body, (width - WIDE) / 2 + 14, top + 32, WIDE - 28);
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }

    /** Every entry down the left, locked ones hidden; the chosen one on parchment to the right. */
    static class Chronicle extends Screen {
        private static final int LIST = 130, PAGE = 176, ROW = 10, HEIGHT = 228;
        private final Screen back;
        private int chosen = -1;

        Chronicle(Screen back) {
            super(Component.translatable("screen.immortalpath.chronicle_title"));
            this.back = back;
        }

        private static StoryArc.State story() {
            return Network.client == null ? new StoryArc.State() : Network.client.data().story;
        }

        private int left() {
            return (width - LIST - PAGE - 6) / 2;
        }

        private int top() {
            return (height - HEIGHT) / 2;
        }

        @Override
        protected void init() {
            if (chosen < 0) chosen = story().chapter;
            addRenderableWidget(Button.builder(Component.translatable("gui.back"), b -> onClose())
                    .bounds(left() + LIST + 6 + (PAGE - 80) / 2, top() + HEIGHT - 22, 80, 16).build());
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            int row = (int) Math.floor((mouseY - (top() + 24)) / ROW);
            if (mouseX >= left() && mouseX < left() + LIST && row >= 0 && row < StoryArc.Entry.values().length
                    && story().knows(StoryArc.Entry.values()[row])) {
                chosen = row;
                return true;
            }
            return super.mouseClicked(mouseX, mouseY, button);
        }

        @Override
        public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            super.renderBackground(g, mouseX, mouseY, partialTick);
            g.fill(left() - 6, top() - 4, left() + LIST + PAGE + 12, top() + HEIGHT + 4, 0xE0100C18);
            parchment(g, left() + LIST + 6, top() + 22, PAGE, HEIGHT - 48);
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            super.render(g, mouseX, mouseY, partialTick);
            StoryArc.State story = story();
            g.drawString(font, title, left(), top(), 0xFFE9B0);
            Component now = Component.translatable("screen.immortalpath.chapter", story.chapter,
                    StoryArc.Entry.chapter(story.chapter).title());
            g.drawString(font, now, left(), top() + 11, 0xC8E6FF);
            int y = top() + 24;
            for (StoryArc.Entry entry : StoryArc.Entry.values()) {
                boolean known = story.knows(entry);
                String name = known ? entry.title().getString() : "???";
                if (font.width(name) > LIST - 4) name = font.plainSubstrByWidth(name, LIST - 12) + "..";
                g.drawString(font, name, left(), y,
                        entry.ordinal() == chosen ? 0xFFD060 : known ? 0xE0E0E0 : 0x606060);
                y += ROW;
            }
            StoryArc.Entry entry = StoryArc.Entry.values()[chosen];
            if (!story.knows(entry)) return;
            int x = left() + LIST + 14;
            ink(g, font, entry.title().copy().withColor(0x7A2A20), x, top() + 30, PAGE - 16);
            ink(g, font, entry.text(), x, top() + 56, PAGE - 16);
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
}
