package com.immortalpath;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.*;
import static com.immortalpath.MuspelheimTests.player;
import static com.immortalpath.MuspelheimTests.done;
import static com.immortalpath.StarGraveBlocks.*;

@GameTestHolder(ImmortalPath.MODID)
@PrefixGameTestTemplate(false)
public class FinalShoreTests {
    private static void dimension(GameTestHelper h,String name,int n,BlockPos at) {
        var ops=RegistryOps.create(JsonOps.INSTANCE,h.getLevel().getServer().registryAccess());
        try(var in=FinalShoreTests.class.getResourceAsStream("/data/immortalpath/dimension/"+name+".json")){
            var stem=LevelStem.CODEC.parse(ops,JsonParser.parseReader(new InputStreamReader(in,StandardCharsets.UTF_8))).getOrThrow();
            h.assertTrue(stem.type().value().effectsLocation().toString().equals("immortalpath:"+name),"sky ID");
            h.assertTrue(stem.generator().getBiomeSource().possibleBiomes().size()==n,"biome count");
            var col=stem.generator().getBaseColumn(at.getX(),at.getZ(),h.getLevel(),null);
            h.assertTrue(col.getBlock(at.getY()-1).blocksMotion() && col.getBlock(at.getY()).isAir() && col.getBlock(at.getY()+1).isAir(),"clear arrival");
        } catch(Exception e){throw new AssertionError(e);}
    }
    @GameTest(template="empty")
    public static void nestedSeaDomains(GameTestHelper h){
        dimension(h,"pale_lotus",3,SeaDomainGenerator.ARRIVAL);
        h.assertTrue(PaleLotusDimension.zone(0,0).ordinal()==2 && PaleLotusDimension.zone(120,0).ordinal()==1
                && PaleLotusDimension.zone(350,0).ordinal()==0,"continent, departure, outer flow");
        h.assertTrue(!SeaDomainGenerator.deep(SeaDomainGenerator.ARRIVAL) && SeaDomainGenerator.deep(new BlockPos(203,101,0)),"gap between bubbles");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void buriedHeartTrench(GameTestHelper h){
        var chamber=new PaleLotusDimension(14,23);
        h.assertTrue(chamber.at(44).is(Blocks.WATER) && chamber.at(90).blocksMotion(),"Deep Sea below the solid continent");
        var spine=new PaleLotusDimension(0,0);
        h.assertTrue(spine.at(38).is(PaleLotusBlocks.MARROW.get()) || spine.at(37).is(PaleLotusBlocks.MARROW.get()),"heart marrow exposed");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void severedHeavenSignals(GameTestHelper h){
        h.assertTrue(DeepSeaSystem.underDome(DaoPath.Path.HEAVEN,100)==70 &&
                DeepSeaSystem.underDome(DaoPath.Path.EARTH,100)==100 && DeepSeaSystem.underDome(null,100)==100,"only celestial reading muffled");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void silverTrailAndPull(GameTestHelper h){
        var p=player(h);
        var path=DeepSeaSystem.history(p);
        path.record(p.position());path.record(p.position().add(0,0,1));
        var stack=new ItemStack(PaleLotusBlocks.STONE.get(),11);
        h.assertTrue(DeepSeaSystem.crush(p,stack,false) && path.shine>0 && stack.getCount()==10 && path.steps.size()==2,"one lights the recorded path count="+stack.getCount()+" shine="+path.shine+" steps="+path.steps.size());
        var dock=SeaDomainGenerator.dock(p.blockPosition());
        h.assertTrue(DeepSeaSystem.crush(p,stack,true) && stack.isEmpty() && path.steps.isEmpty() && p.getBlockY()==dock.getY(),"ten recall");
        done(h,p);
    }
    @GameTest(template="empty")
    public static void recallFindsSunkenDock(GameTestHelper h){
        var l=h.getLevel();
        var deck=h.absolutePos(new BlockPos(4,30,4));
        l.setBlockAndUpdate(deck,PaleLotusBlocks.JADE.get().defaultBlockState());
        var original=deck.above(11);
        l.setBlockAndUpdate(original.below().east(),Blocks.CALCITE.defaultBlockState());
        var landing=DeepSeaSystem.safeDock(l,original);
        l.removeBlock(original.below().east(),false);
        l.removeBlock(deck,false);
        h.assertTrue(landing.equals(deck.above()),"return to the lowered jade deck, not loose rock: "+landing+" expected "+deck.above());
        h.succeed();
    }
    @GameTest(template="empty")
    public static void strippedVeinDebt(GameTestHelper h){
        var p=player(h);
        DeepSeaSystem.charge(p,1);DeepSeaSystem.charge(p,2);
        h.assertTrue(DeepSeaSystem.debt(p)==30,"cumulative tenfold mass");
        done(h,p);
    }
    @GameTest(template="empty")
    public static void temporaryHeartPassage(GameTestHelper h){
        var p=player(h);
        var c=Cultivation.of(p);
        c.social.way.dao=DaoPath.Path.HEART.ordinal()+1;
        h.assertTrue(RealmFork.opens(p,RealmFork.Shore.MIRROR_SEA),"Heart resonance bypass");
        DeepSeaSystem.arrive(p);
        var stones=PaleLotusBlocks.STONE.get();
        h.assertTrue(p.getInventory().countItem(stones)==3 && DeepSeaSystem.data(p).getLong("LotusGuest")>p.level().getGameTime(),"temporary reduced supply");
        DeepSeaSystem.arrive(p);
        h.assertTrue(p.getInventory().countItem(stones)==3,"no repeated gifts");
        done(h,p);
    }
    @GameTest(template="empty")
    public static void historyMustBeObserved(GameTestHelper h){
        var p=player(h);var a=p.blockPosition().offset(1,0,0);
        var fracture=PaleLotusBlocks.FRACTURE.get();
        p.serverLevel().setBlockAndUpdate(a,fracture.defaultBlockState());
        AncientForceSystem.attune(p,a);
        h.assertTrue(p.level().getBlockState(a).is(fracture),"no blind attunement");
        DeepSeaSystem.data(p).putLong("QiPlane",p.level().getGameTime()+300);
        AncientForceSystem.attune(p,a);
        h.assertTrue(AncientForceSystem.sees(p) && p.level().isEmptyBlock(a) && p.getInventory().countItem(PaleLotusBlocks.SLIP.get())==1,"one seat and history slip");
        done(h,p);
    }
    @GameTest(template="empty")
    public static void unbarredFirmament(GameTestHelper h){
        dimension(h,"star_grave",4,StarGraveDimension.ARRIVAL);
        var p=player(h);
        h.assertTrue(!StarGraveQualification.ready(p) && RealmFork.choose(p,RealmFork.Shore.STAR_GRAVE),"unrestricted sixth arch");
        h.assertFalse(RealmFork.opens(p,RealmFork.Shore.MIRROR_SEA),"fifth requires proof");
        p.getInventory().add(new ItemStack(RELIC.get()));
        h.assertTrue(RealmFork.opens(p,RealmFork.Shore.MIRROR_SEA),"ruined artifact grants entry");
        done(h,p);
    }
    @GameTest(template="empty")
    public static void shearAndLaw(GameTestHelper h){
        var p=player(h);var c=Cultivation.of(p);c.energy=100;
        StarGraveQualification.shear(p);
        h.assertTrue(c.energy<100 && c.body.posture>0,"drains both");
        c.realm=RealmTier.ASCENDANT.ordinal(); c.energy=100;c.body.posture=0;
        StarGraveQualification.shear(p);
        h.assertTrue(c.energy==100 && c.body.posture==0,"law stabilizes");
        done(h,p);
    }
    @GameTest(template="empty")
    public static void vaultContention(GameTestHelper h){
        var p=player(h);var a=p.blockPosition().offset(0,0,2);
        var l=h.getLevel();
        l.setBlockAndUpdate(a,PEDESTAL.get().defaultBlockState());
        l.setBlockAndUpdate(a.above(5),WARD.get().defaultBlockState());
        h.assertFalse(StarGraveQualification.open(p,a),"locked for juniors");
        Cultivation.of(p).realm=RealmTier.ASCENDANT.ordinal();
        h.assertTrue(StarGraveQualification.open(p,a) && l.isEmptyBlock(a.above(5)),"ward suppressed");
        var guards=l.getEntitiesOfClass(PaleLotusEntities.Spirit.class,new AABB(a).inflate(5));
        h.assertTrue(!guards.isEmpty(),"guardian wakes");
        guards.forEach(m->m.discard());
        h.assertFalse(StarGraveQualification.open(p,a),"single opening");
        done(h,p);
    }
    @GameTest(template="empty")
    public static void wardRadius(GameTestHelper h){
        var l=h.getLevel();var a=h.absolutePos(new BlockPos(4,3,4));
        l.setBlockAndUpdate(a,WARD.get().defaultBlockState());
        h.assertTrue(StarGraveQualification.sheltered(l,a.above(8)) && !StarGraveQualification.sheltered(l,a.above(9)),"eight block pocket");
        l.setBlockAndUpdate(a,Blocks.AIR.defaultBlockState());

        h.assertFalse(StarGraveQualification.sheltered(h.getLevel(),a),"removed ward");
        h.succeed();
    }
}
