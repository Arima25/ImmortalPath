package com.immortalpath;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.dimension.LevelStem;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import static com.immortalpath.GhostBloodEntities.Kind.*;

@GameTestHolder(ImmortalPath.MODID)
@PrefixGameTestTemplate(false)
public class GhostBloodTests {
    private static ServerPlayer player(GameTestHelper h) {
        var p=Tests.serverPlayer(h,false);
        BlockPos at=h.absolutePos(new BlockPos(4,2,4));
        p.moveTo(at.getX()+.5,at.getY(),at.getZ()+.5);
        for (int i=0;i<61;i++) p.tick();
        p.getAbilities().invulnerable=false;
        p.setHealth(p.getMaxHealth());
        return p;
    }

    private static void done(GameTestHelper h,ServerPlayer p) {
        p.getServer().getPlayerList().remove(p);
        h.succeed();
    }

    @GameTest(template="empty")
    public static void forkLeadsToTheShelteredWound(GameTestHelper h) {
        var ops=RegistryOps.create(JsonOps.INSTANCE,h.getLevel().getServer().registryAccess());
        try (var in=GhostBloodTests.class.getResourceAsStream("/data/immortalpath/dimension/ghost_blood_rift.json")) {
            var stem=LevelStem.CODEC.parse(ops,JsonParser.parseReader(new InputStreamReader(in,StandardCharsets.UTF_8))).getOrThrow();
            h.assertTrue(stem.type().value().effectsLocation().equals(RealmFork.Shore.GHOST_BLOOD.level.location())
                    && !stem.type().value().hasFixedTime(),"the fork's vault has a cycle");
            var gen=stem.generator();
            var level=h.getLevel();
            var spawn=gen.getBaseColumn(0,0,level,null);
            h.assertTrue(spawn.getBlock(81).isAir() && !spawn.getBlock(86).isAir(),"the arrival has shelter");
            var span=gen.getBaseColumn(0,-23,level,null);
            h.assertTrue(span.getBlock(78).is(GhostBloodBlocks.SPINE.get()) && span.getBlock(65).isAir(),"bridge over air");
            h.assertTrue(gen.getBaseColumn(0,-46,level,null).getBlock(81).is(GhostBloodBlocks.PLATE.get()),"offering in the shrine");
        } catch (Exception e) { h.fail(e.toString()); }
        h.succeed();
    }

    @GameTest(template="empty")
    public static void heartbeatBreaksUnderCoverAndHemorrhagesInTheOpen(GameTestHelper h) {
        var p=player(h);
        var v=MadnessSystem.visit(p);
        // GameTest encloses the template in a transparent barrier. Test above its roof.
        p.moveTo(p.getX(),p.getY()+48,p.getZ());
        float hp=p.getHealth();
        for(int i=0;i<71;i++) MadnessSystem.gaze(p,v,true);
        h.assertTrue(v.gaze==71 && hp==p.getHealth(),"warning before damage, gaze="+v.gaze+" hp="+p.getHealth());
        BlockPos roof=p.blockPosition().above(3);
        p.level().setBlockAndUpdate(roof,GhostBloodBlocks.LOG.get().defaultBlockState());
        for(int i=0;i<80;i++) MadnessSystem.gaze(p,v,true);
        h.assertTrue(v.gaze==0 && hp==p.getHealth(),"wither wood blocks the gaze");
        p.level().setBlockAndUpdate(roof,Blocks.AIR.defaultBlockState());
        for(int i=0;i<72;i++) MadnessSystem.gaze(p,v,true);
        h.assertTrue(p.getHealth()==hp-6 && Cultivation.of(p).banner.demon==14,"open sky costs three hearts and tension, hp="+p.getHealth()+" tension="+Cultivation.of(p).banner.demon);
        done(h,p);
    }

    @GameTest(template="empty")
    public static void theBannerCarriesMadnessAndThePillSnapsControlBack(GameTestHelper h) {
        var p=player(h);
        var v=MadnessSystem.visit(p);
        var c=Cultivation.of(p);
        c.banner.demon=85;
        MadnessSystem.mind(p,v,true);
        h.assertTrue(v.control>=49 && v.control<80,"critical episode lasts 50 to 80 ticks");
        c.social.clearUntil=p.level().getGameTime()+100;
        for(int i=0;i<80;i++) MadnessSystem.mind(p,v,true);
        h.assertTrue(v.control==0 && c.banner.demon==85,"clear heart stops loss of control and ambient pressure");
        done(h,p);
    }

    @GameTest(template="empty")
    public static void affinityConcealmentAndFormationResistTheHaze(GameTestHelper h) {
        var p=player(h);
        var v=MadnessSystem.visit(p);
        var c=Cultivation.of(p);
        for (int i=0;i<160;i++) MadnessSystem.mind(p,v,true);
        h.assertTrue(c.banner.demon==4,"daylight strain");
        c.banner.souls=1;
        for (int i=0;i<160;i++) MadnessSystem.mind(p,v,true);
        h.assertTrue(c.banner.demon==5,"a bound soul slows the rise");
        p.addEffect(new MobEffectInstance(MortalWares.CONCEALED,80));
        MadnessSystem.gaze(p,v,true);
        h.assertTrue(v.gaze==0,"concealed");
        p.removeEffect(MortalWares.CONCEALED);
        MadnessSystem.shelter(p);
        for (int i=0;i<170;i++) {
            MadnessSystem.gaze(p,v,true);
            MadnessSystem.mind(p,v,true);
        }
        h.assertTrue(v.gaze==0 && c.banner.demon==5,"the array protects everyone inside");
        done(h,p);
    }

    @GameTest(template="empty")
    public static void hungerDoublesWithoutCompounding(GameTestHelper h) {
        var v=new MadnessSystem.Visit();
        var food=new FoodData();
        MadnessSystem.hunger(food,v);
        food.addExhaustion(2.5f);
        MadnessSystem.hunger(food,v);
        h.assertTrue(food.getExhaustionLevel()==5,"twice the exhaustion");
        food.setExhaustion(1);
        MadnessSystem.hunger(food,v);
        h.assertTrue(food.getExhaustionLevel()==1,"saturation charge is not counted twice");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void tendonHoldsForThreeSeconds(GameTestHelper h) {
        var p=player(h);
        var floor=p.blockPosition().below();
        h.getLevel().setBlockAndUpdate(floor,GhostBloodBlocks.TURF.get().defaultBlockState());
        GhostBloodTraps.snare(p,floor);
        var v=MadnessSystem.visit(p);
        p.moveTo(p.getX()+1,p.getY(),p.getZ());
        GhostBloodTraps.tick(p,v);
        h.assertTrue(p.position().distanceTo(floor.above().getBottomCenter())<.1,"feet caught");
        for (int i=0;i<60;i++) GhostBloodTraps.tick(p,v);
        h.assertTrue(v.root==null,"the tendon releases");
        done(h,p);
    }

    @GameTest(template="empty")
    public static void bloodBellTurnsAnIdleHunter(GameTestHelper h) {
        var p=player(h);
        var m=h.spawnWithNoFreeWill(MAW_BEAST.type.get(),new BlockPos(2,2,3));
        GhostBloodTraps.bell(p,p.blockPosition());
        h.assertTrue(m.getTarget()==p,"the bell draws nearby monsters");
        m.discard();
        done(h,p);
    }

    @GameTest(template="empty")
    public static void theTeaRevealsThePredator(GameTestHelper h) {
        var p=player(h);
        var monk=h.spawnWithNoFreeWill(MONK.type.get(),new BlockPos(2,2,3));
        monk.flag(1,true);
        h.assertTrue(monk.getTarget()==null && !monk.revealed(),"a polite face");
        monk.mobInteract(p,InteractionHand.MAIN_HAND);
        h.assertTrue(monk.revealed() && monk.getTarget()==p && Cultivation.of(p).banner.demon==16,"spiked tea");
        monk.discard();
        done(h,p);
    }
}
