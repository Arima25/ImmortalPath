package com.immortalpath;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The sounds: that the table, the files and the code agree, and that a broken-off blow falls silent. */
@GameTestHolder(ImmortalPath.MODID)
@PrefixGameTestTemplate(false)
public class SoundTests {
    private static final String ASSETS = "/assets/" + ImmortalPath.MODID + "/";

    private static JsonObject json(String path) throws IOException {
        try (var in = SoundTests.class.getResourceAsStream(ASSETS + path)) {
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @GameTest(template = "empty")
    public static void everySoundHasItsRecording(GameTestHelper helper) throws IOException {
        JsonObject table = json("sounds.json"), words = json("lang/en_us.json");
        helper.assertTrue(table.size() == ImmortalSounds.values().length, "sounds.json and ImmortalSounds differ in number");
        for (ImmortalSounds sound : ImmortalSounds.values()) {
            String name = sound.id.getPath();
            helper.assertTrue(BuiltInRegistries.SOUND_EVENT.get(sound.id) == sound.get(), name + " is registered");
            helper.assertTrue(table.has(name), name + " is in sounds.json");
            JsonObject entry = table.getAsJsonObject(name);
            helper.assertTrue(words.has(entry.get("subtitle").getAsString()), name + " has a subtitle");
            for (var each : entry.getAsJsonArray("sounds")) {
                JsonObject file = each.getAsJsonObject();
                helper.assertTrue(file.get("attenuation_distance").getAsFloat() == sound.range, name + " is heard as far as it is sent");
                boolean air = name.endsWith(".ambient");
                float volume = file.get("volume").getAsFloat();
                helper.assertTrue(air ? volume >= 0.15f && volume <= 0.28f : volume >= 0.6f && volume <= 1, name + " sits in the mix");
                vorbis(helper, file.get("name").getAsString().split(":")[1], air);
            }
        }
        helper.succeed();
    }

    /** Reads the Vorbis identification header: a stereo file would not fade with distance. */
    private static void vorbis(GameTestHelper helper, String file, boolean air) throws IOException {
        try (var in = SoundTests.class.getResourceAsStream(ASSETS + "sounds/" + file + ".ogg")) {
            helper.assertTrue(in != null, file + ".ogg exists");
            ByteBuffer head = ByteBuffer.wrap(in.readNBytes(58)).order(ByteOrder.LITTLE_ENDIAN);
            // one Ogg page header with one segment (28 bytes), then "\1vorbis", a version, the channels and the rate
            helper.assertTrue(new String(head.array(), 0, 4, StandardCharsets.US_ASCII).equals("OggS")
                    && new String(head.array(), 29, 6, StandardCharsets.US_ASCII).equals("vorbis"), file + " is Vorbis");
            helper.assertTrue(head.get(39) == (air ? 2 : 1), file + " has the right channels");
            helper.assertTrue(head.getInt(40) == 44100, file + " is at 44.1 kHz");
        }
    }

    @GameTest(template = "empty")
    public static void soundsAreNotSpammed(GameTestHelper helper) {
        var husk = helper.spawnWithNoFreeWill(EntityType.HUSK, new BlockPos(1, 1, 1));
        var other = helper.spawnWithNoFreeWill(EntityType.HUSK, new BlockPos(3, 1, 3));
        helper.assertTrue(ImmortalSounds.TIGER_COMBO.play(husk), "the first sounds");
        helper.assertFalse(ImmortalSounds.TIGER_COMBO.play(husk), "a second at once does not");
        helper.assertTrue(ImmortalSounds.TIGER_STOMP.play(husk), "another sound may");
        helper.assertTrue(ImmortalSounds.TIGER_COMBO.play(other), "and so may another fighter");
        helper.runAfterDelay(ImmortalSounds.TIGER_COMBO.gap, () -> {
            helper.assertTrue(ImmortalSounds.TIGER_COMBO.play(husk), "after its rest it sounds again");
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void aBrokenBlowFallsSilent(GameTestHelper helper) {
        var husk = helper.spawnWithNoFreeWill(EntityType.HUSK, new BlockPos(1, 1, 1));
        Suruhtra guard = Suruhtra.TYPE.get().create(helper.getLevel());
        guard.setNoAi(true);
        guard.moveTo(helper.absoluteVec(new net.minecraft.world.phys.Vec3(4, 1, 4)));
        helper.getLevel().addFreshEntity(guard);
        guard.begin(Suruhtra.Attack.SLAM, husk);
        helper.assertTrue(ImmortalSounds.pending(guard) == ImmortalSounds.SURUHTRA_SLAM, "the slam gathers");
        guard.strain(100);
        helper.assertTrue(ImmortalSounds.pending(guard) == null, "a broken posture cuts it off");
        guard.begin(Suruhtra.Attack.CLEAVE, husk);
        helper.assertTrue(ImmortalSounds.pending(guard) == ImmortalSounds.SURUHTRA_CLEAVE, "the cleave gathers");
        guard.begin(Suruhtra.Attack.RETREAT, husk);
        helper.assertTrue(ImmortalSounds.pending(guard) == null, "and leaping away drops it");
        guard.setTarget(husk);
        guard.begin(Suruhtra.Attack.ECHO, husk);
        for (int i = 0; i < 25; i++) guard.customServerAiStep();
        helper.assertTrue(ImmortalSounds.pending(guard) == null, "his father's blade is still rising");
        guard.customServerAiStep();
        helper.assertTrue(ImmortalSounds.pending(guard) == ImmortalSounds.SURUHTRA_ULTIMATE, "then the detonation, four ticks early");
        guard.discard();
        helper.succeed();
    }
}
