package com.immortalpath;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Which skills are equipped, and on which key. A key is stored by its input name, such as "key.keyboard.r".
 * A skill with no saved choice uses its default; an empty name means the player unequipped it.
 */
public class Loadout {
    private final Map<String, String> chosen = new LinkedHashMap<>();
    private final boolean epicFight;

    Loadout(boolean epicFight) {
        this.epicFight = epicFight;
    }

    /** The key this skill starts on before the player chooses, or empty. */
    private String defaultKey(Skills.Skill skill) {
        return switch (skill) {
            // Epic Fight already uses R (combat mode) and G (lock-on), so step aside when it is installed
            case REED_STEP -> epicFight ? "key.keyboard.j" : "key.keyboard.r";
            case QUARRY_PALM -> epicFight ? "key.keyboard.m" : "key.keyboard.g";
            case OXHIDE_BREATH -> "key.keyboard.v";
            case QI_EDGE -> "key.keyboard.b";
            case VOID_ECLIPSE -> "key.keyboard.n";
            // Left Alt is Epic Fight's dodge
            case VOID_STEP -> epicFight ? "key.keyboard.u" : "key.keyboard.left.alt";
            default -> "";
        };
    }

    /** The key bound to this skill, or empty if it has none. */
    public String key(Skills.Skill skill) {
        String saved = chosen.get(skill.id);
        if (saved != null) return saved;
        String fallback = defaultKey(skill);
        // a default never takes over a key the player has given to something else
        return chosen.containsValue(fallback) ? "" : fallback;
    }

    /** Equips the skill on a key, taking that key from whichever skill had it. */
    public void bind(Skills.Skill skill, String key) {
        for (Skills.Skill other : Skills.Skill.values()) {
            if (other != skill && key(other).equals(key)) chosen.put(other.id, "");
        }
        chosen.put(skill.id, key);
    }

    public void unequip(Skills.Skill skill) {
        chosen.put(skill.id, "");
    }

    /** Intent Sight's ribbons and lines, for players who prefer a bare screen. Kept with the loadout. */
    public boolean intentSight() {
        return !chosen.containsKey("intent_off");
    }

    public void toggleIntentSight() {
        if (chosen.remove("intent_off") == null) chosen.put("intent_off", "");
    }

    /** The skills waiting on this key. */
    public List<Skills.Skill> on(String key) {
        List<Skills.Skill> found = new ArrayList<>();
        for (Skills.Skill skill : Skills.Skill.values()) {
            if (!skill.passive() && key(skill).equals(key)) found.add(skill);
        }
        return found;
    }

    String write() {
        return new Gson().toJson(chosen);
    }

    void read(String json) {
        Map<String, String> saved = new Gson().fromJson(json, new TypeToken<LinkedHashMap<String, String>>() {}.getType());
        chosen.clear();
        if (saved != null) chosen.putAll(saved);
    }

    // ---- the player's own loadout, kept in the config folder ----

    private static Loadout current;

    private static Path file() {
        return FMLPaths.CONFIGDIR.get().resolve("immortalpath-skills.json");
    }

    public static Loadout get() {
        if (current == null) {
            current = new Loadout(ModList.get().isLoaded("epicfight"));
            try {
                if (Files.exists(file())) current.read(Files.readString(file()));
            } catch (IOException | RuntimeException e) {
                org.slf4j.LoggerFactory.getLogger(ImmortalPath.MODID).warn("Could not read the skill loadout", e);
            }
        }
        return current;
    }

    public static void save() {
        try {
            Files.writeString(file(), get().write());
        } catch (IOException e) {
            org.slf4j.LoggerFactory.getLogger(ImmortalPath.MODID).warn("Could not save the skill loadout", e);
        }
    }
}
