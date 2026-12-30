package com.immortalpath;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Where the player stands: karma, sect, reputation, errand and rumors. */
class StandingScreen extends Screen {
    private static final int WIDE = 300, HEIGHT = 228, LINE = 10;
    private final Screen back;

    StandingScreen(Screen back) {
        super(Component.translatable("screen.immortalpath.standing_title"));
        this.back = back;
    }

    private int top() {
        return (height - HEIGHT) / 2;
    }

    @Override
    protected void init() {
        addRenderableWidget(Button.builder(Component.translatable("gui.back"), b -> onClose())
                .bounds((width - 80) / 2, top() + HEIGHT - 16, 80, 16).build());
        addRenderableWidget(net.minecraft.client.gui.components.Button.builder(intentLabel(), button -> {
            Loadout.get().toggleIntentSight();
            Loadout.save();
            button.setMessage(intentLabel());
        }).bounds((width - WIDE) / 2, top() + HEIGHT - 16, 100, 16).build());
        if (Network.client != null && DaoPath.owed(Network.client.data())) {
            addRenderableWidget(net.minecraft.client.gui.components.Button.builder(
                    Component.translatable("screen.immortalpath.dao_title"),
                    button -> minecraft.setScreen(new DaoPathScreen()))
                    .bounds((width - WIDE) / 2 + WIDE - 100, top() + HEIGHT - 16, 100, 16).build());
        }
    }

    private static Component intentLabel() {
        return Component.translatable(Loadout.get().intentSight()
                ? "screen.immortalpath.intent_on" : "screen.immortalpath.intent_off");
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        Cultivation c = Network.client.data();
        Social social = c.social;
        int left = (width - WIDE) / 2, right = left + WIDE / 2, top = top();
        g.drawCenteredString(font, title, width / 2, top, 0xFFE9B0);
        g.drawString(font, Component.translatable("screen.immortalpath.karma",
                Component.translatable("msg.immortalpath.path_" + Karma.pathKey(c)), social.karma), left, top + 14,
                Karma.demonic(c) ? 0xD090FF : Karma.righteous(c) ? 0xA0E8FF : 0xE0E0E0);
        g.drawString(font, social.sect.isEmpty() ? Component.translatable("screen.immortalpath.rogue")
                : Component.translatable("screen.immortalpath.pledged", SectReputation.name(social.sect),
                        SectReputation.rank(c, social.sect).displayName()), left, top + 25, 0xFFE9B0);

        // a line to a sect, leaving the rest of a short window to the rumors
        int y = top + 40;
        for (String sect : SectReputation.SECTS) {
            SectReputation.Rank rank = SectReputation.rank(c, sect);
            g.drawString(font, SectReputation.name(sect), left, y, 0xC8E6FF);
            g.drawString(font, Component.translatable("screen.immortalpath.rep", rank.displayName(),
                    social.reputation.getOrDefault(sect, 0)), right - 20, y,
                    rank == SectReputation.Rank.ENEMY ? 0xFF8080 : 0x909090);
            y += LINE;
        }
        y += 4;

        // the rite of the Five Energies, only while it is the thing to do
        if (c.realm() == RealmTier.THREE_FLOWERS) {
            Component head = Component.translatable("screen.immortalpath.rites", ElementalRite.count(c));
            g.drawString(font, head, left, y, 0xFFE9B0);
            int x = left + font.width(head) + 6;
            for (ElementalRite.Element element : ElementalRite.Element.values()) {
                Component name = Component.translatable("element.immortalpath." + element.name().toLowerCase(java.util.Locale.ROOT));
                g.drawString(font, name, x, y, ElementalRite.lit(c, element) ? 0x80FFC0 : 0x606060);
                x += font.width(name) + 6;
            }
            y += LINE;
        }

        g.drawString(font, social.errand.isEmpty() ? Component.translatable("screen.immortalpath.no_errand")
                : Component.translatable("errand.immortalpath." + social.errand, social.errandCount,
                        Wanderers.wanted(social.errand)), left, y, 0xD8D8A0);
        y += LINE + 4;

        g.drawString(font, Component.translatable("screen.immortalpath.rumors"), left, y, 0xFFE9B0);
        List<Component> heard = new ArrayList<>();
        for (Social.Rumor rumor : social.rumors) {
            heard.add(Wanderers.describe(rumor, minecraft.player.getX(), minecraft.player.getZ()));
        }
        if (heard.isEmpty()) heard.add(Component.translatable("screen.immortalpath.no_rumors"));
        for (Component line : heard) {
            for (var part : font.split(line, WIDE)) {
                if (y + LINE * 2 > top + HEIGHT - 18) return;
                y += LINE;
                g.drawString(font, part, left, y, 0xB0B0B0);
            }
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
