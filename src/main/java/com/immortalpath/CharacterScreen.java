package com.immortalpath;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The cultivator's sheet: what this soul has become, and which learned arts sit on which keys. */
class CharacterScreen extends Screen {
    private static final int FULL_WIDTH = 392, HEIGHT = 226, ROW = 17, ROWS = 11;
    private int scrolled;

    private final KeyMapping opener;
    /** The skill waiting for a key press, or null. */
    private Skills.Skill listening;
    private int left, top, known;
    /** The panel shrinks on narrow windows: a slimmer stat column, smaller key buttons and no qi costs. */
    private int panel, column, keyWidth;

    CharacterScreen(KeyMapping opener) {
        super(Component.translatable("screen.immortalpath.title"));
        this.opener = opener;
    }

    private static Cultivation data() {
        return Network.client == null ? new Cultivation() : Network.client.data();
    }

    private static List<Skills.Skill> learned() {
        List<Skills.Skill> list = new ArrayList<>();
        for (Skills.Skill skill : Skills.Skill.values()) if (data().knows(skill)) list.add(skill);
        return list;
    }

    private static Component keyName(String key) {
        return InputConstants.getKey(key).getDisplayName();
    }

    /** Names of Minecraft or other mod controls that already use this key. */
    private List<String> clashes(String key) {
        List<String> found = new ArrayList<>();
        for (KeyMapping mapping : minecraft.options.keyMappings) {
            if (mapping.saveString().equals(key)) found.add(Component.translatable(mapping.getName()).getString());
        }
        return found;
    }

    @Override
    protected void init() {
        panel = Math.min(FULL_WIDTH, width - 12);
        column = panel < FULL_WIDTH ? 128 : 138;
        keyWidth = panel < FULL_WIDTH ? 56 : 62;
        left = (width - panel) / 2;
        top = (height - HEIGHT) / 2;
        Loadout loadout = Loadout.get();
        List<Skills.Skill> skills = learned();
        known = skills.size();
        int y = top + 22;
        Component talents = Component.translatable("screen.immortalpath.talents");
        addRenderableWidget(Button.builder(Talents.waiting(data()) ? Component.literal("! ").append(talents) : talents,
                button -> minecraft.setScreen(new TalentScreen(this))).bounds(left, top + HEIGHT - 16, column / 2 - 6, 16).build());
        addRenderableWidget(Button.builder(Component.translatable("screen.immortalpath.standing"),
                button -> minecraft.setScreen(new StandingScreen(this)))
                .bounds(left + column / 2 - 4, top + HEIGHT - 16, column / 2 - 4, 16).build());
        // under the arts, which give up a row for it
        addRenderableWidget(Button.builder(Component.translatable("screen.immortalpath.chronicle"),
                button -> minecraft.setScreen(new LoreClient.Chronicle(this)))
                .bounds(left + column + 8, top + HEIGHT - 16, 80, 16).build());
        addRenderableWidget(Button.builder(Component.translatable("screen.immortalpath.tea"),
                button -> minecraft.setScreen(new TeaLedgerScreen(this)))
                .bounds(left + column + 92, top + HEIGHT - 16, 80, 16).build());
        scrolled = Math.max(0, Math.min(scrolled, known - ROWS));
        for (Skills.Skill skill : shown(skills)) {
            if (!skill.passive()) {
                String key = loadout.key(skill);
                Component label = skill == listening ? Component.translatable("screen.immortalpath.press")
                        : key.isEmpty() ? Component.translatable("screen.immortalpath.equip") : keyName(key);
                Button bind = Button.builder(label, button -> {
                    listening = skill;
                    rebuildWidgets();
                }).bounds(left + panel - 24 - keyWidth, y, keyWidth, 16).build();
                if (!key.isEmpty()) {
                    List<String> clashes = clashes(key);
                    if (!clashes.isEmpty()) {
                        bind.setTooltip(Tooltip.create(Component.translatable("screen.immortalpath.clash",
                                String.join(", ", clashes))));
                        if (skill != listening) bind.setMessage(Component.literal("! ").append(label));
                    }
                    addRenderableWidget(Button.builder(Component.literal("x"), button -> {
                        loadout.unequip(skill);
                        Loadout.save();
                        listening = null;
                        rebuildWidgets();
                    }).bounds(left + panel - 22, y, 16, 16)
                            .tooltip(Tooltip.create(Component.translatable("screen.immortalpath.unequip"))).build());
                }
                if (skill.weaponArt() && key.isEmpty()) {
                    bind.setTooltip(Tooltip.create(Component.translatable("screen.immortalpath.art_key",
                            Client.WEAPON_ART.getTranslatedKeyMessage())));
                }
                addRenderableWidget(bind);
            }
            y += ROW;
        }
    }

    /** The window of the list that fits on the screen; the wheel moves it. */
    private List<Skills.Skill> shown(List<Skills.Skill> skills) {
        int from = Math.max(0, Math.min(scrolled, skills.size() - ROWS));
        return skills.subList(from, Math.min(skills.size(), from + ROWS));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double across, double down) {
        int next = Math.max(0, Math.min(scrolled - (int) Math.signum(down), known - ROWS));
        if (next != scrolled) {
            scrolled = next;
            rebuildWidgets();
        }
        return true;
    }

    private void assign(String key) {
        Loadout.get().bind(listening, key);
        Loadout.save();
        listening = null;
        rebuildWidgets();
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (listening != null) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                listening = null;
                rebuildWidgets();
            } else if (keyCode == GLFW.GLFW_KEY_DELETE || keyCode == GLFW.GLFW_KEY_BACKSPACE) {
                Loadout.get().unequip(listening);
                Loadout.save();
                listening = null;
                rebuildWidgets();
            } else {
                assign(InputConstants.getKey(keyCode, scanCode).getName());
            }
            return true;
        }
        if (opener.matches(keyCode, scanCode)) {
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        // side and middle buttons can be bound; left and right stay for the interface
        if (listening != null && button >= GLFW.GLFW_MOUSE_BUTTON_MIDDLE) {
            assign(InputConstants.Type.MOUSE.getOrCreate(button).getName());
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void tick() {
        // a manual read or art learned while the screen is open shows up at once
        if (learned().size() != known) rebuildWidgets();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        g.fill(left - 6, top - 6, left + panel + 6, top + HEIGHT + 6, 0xE0100C18);
        g.renderOutline(left - 6, top - 6, panel + 12, HEIGHT + 12, 0xFF7A5AB0);
        g.fill(left + column, top + 16, left + column + 1, top + HEIGHT, 0x60FFFFFF);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        Cultivation c = data();
        g.drawString(font, title, left, top, 0xFFE9B0);
        stats(g, c);

        List<Skills.Skill> skills = learned();
        int x = left + column + 8, y = top + 22;
        g.drawString(font, Component.translatable("screen.immortalpath.arts", skills.size(),
                Skills.Skill.values().length), x, top, 0xC8E6FF);
        // the list is longer than the window: say that the wheel moves it
        if (skills.size() > ROWS) g.drawString(font, "\u25B2\u25BC", left + panel - 14, top, scrolled == 0 ? 0x808080 : 0xC8E6FF);
        if (skills.isEmpty()) {
            g.drawWordWrap(font, Component.translatable("screen.immortalpath.none"), x, y, panel - column - 16, 0xAAAAAA);
        }
        for (Skills.Skill skill : shown(skills)) {
            boolean tooWeak = c.rank() < skill.rank;
            int keyLeft = left + panel - 24 - keyWidth;
            boolean showCost = panel >= FULL_WIDTH && !skill.passive();
            String cost = Skills.cost(c, skill) + " qi";
            int nameRoom = keyLeft - x - 4 - (showCost ? font.width(cost) + 6 : 0);
            g.drawString(font, fit(skill.displayName(), nameRoom), x, y + 4, tooWeak ? 0x777777 : 0xFFFFFF);
            if (skill.passive()) {
                String note = skill == Skills.Skill.THIRD_RIPPLE ? "hud.immortalpath.combo" : "screen.immortalpath.passive";
                g.drawString(font, Component.translatable(note), keyLeft, y + 4, 0x90D890);
            } else if (showCost) {
                g.drawString(font, cost, keyLeft - 6 - font.width(cost), y + 4, 0x80C8E8);
            }
            y += ROW;
        }
        if (mouseX >= left && mouseX < left + column && mouseY >= bodyY && mouseY < bodyY + 9) {
            List<Component> detail = new ArrayList<>();
            detail.add(c.body.stage == BodyRefinement.CAP_STAGE ? line("body_max", c.body.capacity())
                    : line("body_detail", c.body.progress, c.body.capacity()));
            for (var trait : BodyRefinement.Trait.values()) if (c.body.has(trait)) detail.add(trait.description());
            g.renderComponentTooltip(font, detail, mouseX, mouseY);
        }
    }

    private int bodyY;
    private void stats(GuiGraphics g, Cultivation c) {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("rank.immortalpath." + c.realm().key).withColor(0xFFE9B0));
        lines.add(line(c.realm() == RealmTier.MORTAL ? "stamina" : "qi", (int) c.energy, (int) c.maxEnergy()));
        if (c.awakened) {
            if (c.realm() == RealmTier.QI_CONDENSATION) {
                int layer = QiCondensation.layer(c);
                QiCondensation.State s = QiCondensation.of(c);
                boolean last = layer == QiCondensation.LAST;
                lines.add((last ? line("layer_last") : line("layer", layer, QiCondensation.percent(c))).copy().withColor(0xFFE9B0));
                if (c.root != 0) {
                    if (!last) lines.add(line("layer_fights", s.fought, QiCondensation.fights(layer)));
                    lines.add(line("impurity", s.impurity).copy().withColor(s.impurity > QiCondensation.CLOUDED ? 0xE06070 : 0xDDDDDD));
                    if (last) lines.add(line("way_pill").copy().withColor(0xE06070));
                }
            } else {
                lines.add(line("training", c.training));
            }
        } else {
            lines.add(line("comprehension", c.training, c.realm().comprehension));
            if (Progression.bottlenecked(c)) {
                lines.add(line("insight", c.insight, c.realm().insight).copy().withColor(0xFFC848));
                // what opens the way from here
                String way = !Progression.ready(c) ? "way_fight" : switch (c.realm()) {
                    case MORTAL -> "way_meditate";
                    case THREE_FLOWERS -> "way_scroll";
                    case FIVE_ENERGIES -> "way_seal";
                    default -> "way_gate";
                };
                lines.add(line(way).copy().withColor(0xE06070));
            }
            if (c.realm() == RealmTier.FIVE_ENERGIES) {
                lines.add(need("need_weapon", Progression.weaponProven(c)));
                lines.add(need("need_alchemy", Progression.alchemist(c)));
                lines.add(need("need_master", Progression.slewMaster(c)));
            }
        }
        RealmTier tier = c.realm();
        if (tier.health > 0) {
            lines.add(line("realm_power", tier.health + Foundation.builtHealth(c),
                    (int) Math.round(tier.attack) + Foundation.builtAttack(c), Math.round(tier.guard * 100)));
        }
        if (c.awakened) {
            if (SpiritRoot.asleep(c)) {
                ElementalRite.Element leaning = SpiritRoot.leaning(c);
                lines.add(leaning == null ? line("root_asleep") : line("root_waking", SpiritRoot.name(leaning), SpiritRoot.percent(c, leaning)));
                lines.add(line("way_root").copy().withColor(0xE06070));
            } else {
                lines.add(line("root", Component.translatable("root.immortalpath." + Cultivation.ROOTS[c.root])));
            }
        }
        // as it stands on the mortal road, or as it was sealed
        if (c.awakened || c.body.stage>0)
            lines.add(line("body_stage", c.body.stage).copy().withColor(0xffcf75));
        if (c.awakened) {
            Foundation.Grade sealed = Foundation.locked(c);
            if (sealed != null) {
                lines.add(line("foundation", sealed.title(), Math.round(sealed.bonus * 100)).copy().withColor(0xFFE9B0));
            }
            if (Foundation.built(c) > 0) lines.add(line("built", FoundationTrial.title(Foundation.built(c))));
            if (c.social.way.dao > 0) lines.add(line("dao", DaoPath.of(c).title()).copy().withColor(0xA0E8FF));
        } else {
            lines.add(line("foundation_so_far", Foundation.grade(Foundation.points(c)).title()));
        }
        if (c.social.way.script > 0) lines.add(line("inscription", Talismans.level(c)));
        lines.add(line("life", c.regressions + 1));
        lines.add(line("sects", c.sectWins));
        for (Mastery.Weapon weapon : new Mastery.Weapon[]{Mastery.Weapon.SWORD, Mastery.Weapon.SPEAR,
                Mastery.Weapon.BOW, Mastery.Weapon.FAN}) {
            // fans and umbrellas share one mastery
            String name = weapon == Mastery.Weapon.FAN ? "exotic" : weapon.name().toLowerCase(Locale.ROOT);
            lines.add(Mastery.awaitsTrial(c, weapon) ? line("trial_" + name).copy().withColor(0xFFC848)
                    : line("mastery_" + name, Mastery.level(c, weapon),
                            Math.round(Mastery.BONUS_PER_LEVEL * Mastery.level(c, weapon) * 100)));
        }
        lines.add(line("alchemy", Alchemy.level(c)));
        lines.add(line("toxicity", c.toxicity));
        if (c.venom > 0) lines.add(line("venom", c.venom));
        lines.add(line("souls", c.banner.souls));
        lines.add(line("demon", c.banner.demon));
        lines.add(c.sanctum > 0 ? line("sanctum_yes", Client.SANCTUM.getTranslatedKeyMessage()) : line("sanctum_no"));
        if (c.edge) lines.add(line("edge").copy().withColor(0xE06070));
        // tighten the spacing when every optional line is present, so the sheet stays in its frame
        // the longer realm names take two lines; everything else is cut to one
        List<FormattedCharSequence> shown = new ArrayList<>(font.split(lines.get(0), column - 4));
        for (Component text : lines.subList(1, lines.size())) shown.add(fit(text, column - 4));
        int step = Math.min(13, (HEIGHT - 44) / shown.size()), y = top + 20;
        bodyY = -1000;
        for (int i=0;i<lines.size();i++) {
            if (lines.get(i).getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t
                    && t.getKey().equals("screen.immortalpath.body_stage"))
                bodyY = y + step * (shown.size() - lines.size() + i);
        }
        for (FormattedCharSequence text : shown) {
            g.drawString(font, text, left, y, 0xDDDDDD);
            y += step;
        }
    }

    /** The text in its own colour, cut short with dots if it is wider than the room it has. */
    private FormattedCharSequence fit(Component text, int room) {
        if (font.width(text) <= room) return text.getVisualOrderText();
        FormattedText cut = font.substrByWidth(text, room - font.width("..."));
        return Language.getInstance().getVisualOrder(FormattedText.composite(cut, FormattedText.of("...", text.getStyle())));
    }

    /** One of Pinnacle's demands, green once met. */
    private static Component need(String key, boolean met) {
        return line(key).copy().withColor(met ? 0x90D890 : 0xA0A0A0);
    }

    private static Component line(String key, Object... values) {
        return Component.translatable("screen.immortalpath." + key, values);
    }
}
