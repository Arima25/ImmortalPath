package com.immortalpath;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.dimension.LevelStem;
import net.neoforged.neoforge.gametest.*;
import static com.immortalpath.BeastStarBlocks.*;
import static com.immortalpath.BeastStarDimension.*;
import static com.immortalpath.BeastStarEntities.Kind.*;

@GameTestHolder(ImmortalPath.MODID)
@PrefixGameTestTemplate(false)
public class BeastStarTests {
    private static ServerPlayer player(GameTestHelper h) {
        var p=Tests.serverPlayer(h,false);
        p.moveTo(h.absolutePos(new BlockPos(4,2,4)),0,0);
        p.getAbilities().invulnerable=false;
        return p;
    }
    private static void done(GameTestHelper h,ServerPlayer p) {
        p.getServer().getPlayerList().remove(p);
        h.succeed();
    }
    @GameTest(template="empty")
    public static void currentOpensAtTheUpperTotem(GameTestHelper h) {
        var ops=RegistryOps.create(JsonOps.INSTANCE,h.getLevel().getServer().registryAccess());
        var shore=RealmFork.Shore.BEAST_STAR;
        try(var in=BeastStarTests.class.getResourceAsStream("/data/immortalpath/dimension/beast_star_current.json")) {
            var stem=LevelStem.CODEC.parse(ops,JsonParser.parseReader(new InputStreamReader(in,StandardCharsets.UTF_8))).getOrThrow();
            h.assertTrue(shore.level.location().toString().equals("immortalpath:beast_star_current")
                    && stem.type().value().effectsLocation().equals(shore.level.location()),"registered Beast-Star effects");
            var g=stem.generator();
            var col=g.getBaseColumn(0,0,h.getLevel(),null);
            var at=ImmortalShores.landing(shore);
            h.assertTrue(at.getY()>170 && col.getBlock(at.getY()-1).is(TOTEM.get())
                    && col.getBlock(at.getY()).isAir() && col.getBlock(at.getY()+1).isAir(),"clear totem");
            h.assertTrue(g.getGenDepth()==320 && g.getBiomeSource().possibleBiomes().size()==4,"four zones");
            h.assertTrue(g.getBaseColumn(0,117,h.getLevel(),null).getBlock(52).is(SPRING.get()),"river bath");
            h.assertTrue(wind(10,-6)==Wind.UPDRAFT && wind(-18,0)==Wind.HEAVY,"local lanes");
        } catch(Exception ex) { h.fail(ex.toString()); }
        h.succeed();
    }
    @GameTest(template="empty")
    public static void foodChainAcrossOneWatershed(GameTestHelper h) {
        int[] bands=new int[3];
        int total=0;
        for(int x=-240;x<240;x+=5) for(int z=-240;z<240;z+=5) for(int roll=0;roll<10;roll++) {
            bands[BeastStarQualification.band(x,z,roll).ordinal()]++;
            total++;
        }
        for(int i:new int[]{0,2}) h.assertTrue(Math.abs(bands[i]/(double)total-.10)<.022,"rare tier "+i+" "+bands[i]+"/"+total);
        h.assertTrue(bands[1]>.77*total && bands[1]<.83*total,"hunter baseline");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void currentMakesTrainingHeavier(GameTestHelper h) {
        var p=player(h);
        var s=Cultivation.of(p).body;
        double gravity=p.getAttributeValue(Attributes.GRAVITY), jump=p.getAttributeValue(Attributes.JUMP_STRENGTH);
        BodyRefinement.modifiers(p,s,true);
        BodyRefinement.modifiers(p,s,true);
        h.assertTrue(p.getAttributeValue(Attributes.GRAVITY)>gravity && p.getAttributeValue(Attributes.JUMP_STRENGTH)<jump
                && Math.abs(p.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE)-.4)<.001,"load does not compound");
        h.assertTrue(BodyRefinement.rate(s.heavy)==1.25*BodyRefinement.rate(false),"quarter bonus");
        BodyRefinement.modifiers(p,s,false);
        h.assertTrue(p.getAttributeValue(Attributes.GRAVITY)==gravity && p.getAttributeValue(Attributes.JUMP_STRENGTH)==jump,"load clears");
        done(h,p);
    }
    @GameTest(template="empty")
    public static void theBathRestoresBreathAndPosture(GameTestHelper h) {
        var p=player(h);
        var c=Cultivation.of(p);
        c.energy=1; c.body.posture=32; p.setHealth(9);
        p.level().setBlockAndUpdate(p.blockPosition(),SPRING.get().defaultBlockState());
        h.assertTrue(BodyRefinement.bathing(p),"standing in living spring");
        BodyRefinement.soak(p);
        h.assertTrue(c.energy>1 && p.getHealth()>9 && c.body.posture<32,"recovers all three");
        done(h,p);
    }
    @GameTest(template="empty")
    public static void firedBloodReachesTheCharacterSheet(GameTestHelper h) {
        var p=player(h);
        var e=BodyRefinement.Essence.HIDE;
        BlockPos pos=new BlockPos(2,2,2);
        h.setBlock(pos,PillFurnace.BLOCK.get());
        var furnace=(PillFurnace.Furnace)h.getBlockEntity(pos);
        for(var stack:List.of(e.blood.toStack(),SAP.toStack(),new ItemStack(GEM.get()),new ItemStack(net.minecraft.world.item.Items.COAL)))
            furnace.offer(p,stack);
        h.assertTrue(furnace.refining(),"blood accepted by the furnace");
        for(int i=0;i<PillFurnace.REFINE_TICKS;i++) furnace.tick(h.getLevel());
        var drops=h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(h.absolutePos(pos)).inflate(2),it->it.getItem().is(e.pill.get()));
        h.assertTrue(drops.size()==1,"trait survives firing");
        ItemStack pill=drops.getFirst().getItem().copy();
        drops.getFirst().discard();
        p.setItemInHand(InteractionHand.MAIN_HAND,pill);
        pill.use(p.level(),p,InteractionHand.MAIN_HAND);
        var c=Cultivation.of(p);
        var saved=Cultivation.CODEC.encodeStart(JsonOps.INSTANCE,c).getOrThrow();
        var sheet=Cultivation.CODEC.parse(JsonOps.INSTANCE,saved).getOrThrow();
        h.assertTrue(sheet.body.stage==2 && sheet.body.capacity()>60 && sheet.body.has(e.trait)
                && sheet.regressed().body.stage==2 && p.getMaxHealth()>20,"permanent sheet values");
        done(h,p);
    }
    @GameTest(template="empty")
    public static void tusksWarnAndFistsRaiseARing(GameTestHelper h) {
        var p=player(h);
        var boar=BOAR.type.get().create(h.getLevel());
        var tyrant=TYRANT.type.get().create(h.getLevel());
        boar.moveTo(p.getX()+5,p.getY(),p.getZ());
        boar.prepare(p);
        h.assertTrue(boar.windup>=12 && boar.charge==0 && boar.blockable(),"scrape before charge");
        boar.release(p);
        h.assertTrue(boar.charge>0,"committed rush");
        boar.parried();
        h.assertTrue(boar.stun>0 && boar.charge==0,"deflection ends charge");
        tyrant.moveTo(p.getX()+6,p.getY(),p.getZ());
        tyrant.prepare(p);
        tyrant.release(p);
        h.assertTrue(tyrant.wave==1 && tyrant.center.equals(tyrant.position()),"first shockwave front");
        tyrant.setHealth(tyrant.getMaxHealth()/2);
        h.assertTrue(tyrant.enraged(),"half-life domain");
        done(h,p);
    }
}
