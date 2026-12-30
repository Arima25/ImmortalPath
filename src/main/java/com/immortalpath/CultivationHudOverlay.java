package com.immortalpath;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The small pips under the qi bar, one for each of {@link ReadinessPips}. Nothing is drawn when nothing is active.
 * Drawn in GUI pixels, so they follow the GUI scale.
 */
class CultivationHudOverlay {
    private static final int SIZE = 9, STEP = 12;
    /** The longest each timed pip has been seen to have left, which is what its sweep is measured against. */
    private static final Map<ReadinessPips.Kind, Long> FULL = new EnumMap<>(ReadinessPips.Kind.class);

    static void draw(GuiGraphics g, Cultivation c, int x, int y) {
        Minecraft mc = Minecraft.getInstance();
        List<ReadinessPips.Pip> pips = ReadinessPips.of(mc.player, c, mc.level.getGameTime());
        FULL.keySet().removeIf(kind -> pips.stream().noneMatch(pip -> pip.kind() == kind));
        for (int i = 0; i < pips.size(); i++) {
            ReadinessPips.Pip pip = pips.get(i);
            int left = x + i * STEP;
            icon(g, pip.kind(), left, y);
            float spent = pip.spent();
            if (spent < 0) {
                long full = FULL.merge(pip.kind(), pip.ticks(), Math::max);
                spent = 1 - pip.ticks() / (float) full;
            }
            // the sweep comes down from the top as it runs out; a recharging seal is dimmed whole
            if (pip.dim()) g.fill(left, y, left + SIZE, y + SIZE, 0x80000000);
            g.fill(left, y, left + SIZE, y + Math.round(SIZE * spent), 0x90000000);
            if (pip.count() >= 0) {
                String count = Integer.toString(pip.count());
                g.pose().pushPose();
                g.pose().translate(left + SIZE + 1, y + SIZE - 1, 0);
                g.pose().scale(0.5f, 0.5f, 1);
                g.drawString(mc.font, count, -mc.font.width(count), 0, 0xFFFFFF);
                g.pose().popPose();
            }
        }
    }

    private static void icon(GuiGraphics g, ReadinessPips.Kind kind, int x, int y) {
        switch (kind) {
            case SUBSTITUTE -> { // a strip of pale gold paper with its red seal
                g.fill(x + 2, y, x + 7, y + 9, 0xFFF2DC8C);
                g.fill(x + 3, y + 2, x + 6, y + 3, 0xFFB03028);
                g.fill(x + 4, y + 3, x + 5, y + 7, 0xFFB03028);
            }
            case CONCEALMENT -> { // three thin drifts of mist
                g.fill(x + 1, y + 1, x + 7, y + 3, 0x90E8F0F0);
                g.fill(x + 2, y + 4, x + 9, y + 6, 0x70E8F0F0);
                g.fill(x, y + 7, x + 6, y + 9, 0x50E8F0F0);
            }
            case BLADE -> {
                for (int i = 0; i < 6; i++) g.fill(x + 7 - i, y + i, x + 9 - i, y + i + 2, 0xFFD8E0EC);
                g.fill(x + 1, y + 5, x + 4, y + 6, 0xFF8A93A6);
                g.fill(x, y + 7, x + 2, y + 9, 0xFF6B4A2E);
            }
            case BONE_PILL -> pill(g, x, y, 0xFFC9B38C);
            case CLEAR_HEART -> pill(g, x, y, 0xFF9AD8FF);
            case SWIFT_BREATH -> pill(g, x, y, 0xFF7FE0B0);
        }
    }

    private static void pill(GuiGraphics g, int x, int y, int colour) {
        g.fill(x + 3, y + 1, x + 6, y + 8, colour);
        g.fill(x + 1, y + 3, x + 8, y + 6, colour);
        g.fill(x + 2, y + 2, x + 7, y + 7, colour);
        g.fill(x + 3, y + 3, x + 4, y + 4, 0xC0FFFFFF);
    }
}
