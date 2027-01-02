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
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.dimension.LevelStem;
import net.neoforged.neoforge.gametest.*;
import static com.immortalpath.MuspelheimBlocks.*;
import static com.immortalpath.MuspelheimDimension.*;
import static com.immortalpath.MuspelheimEntities.*;
import static com.immortalpath.MuspelheimEntities.Kind.*;
import static com.immortalpath.MuspelheimLandmarks.*;

@GameTestHolder(ImmortalPath.MODID)
@PrefixGameTestTemplate(false)
public class MuspelheimTests {
    static ServerPlayer player(GameTestHelper h) {
        var p=Tests.serverPlayer(h,false);
        p.moveTo(h.absolutePos(new BlockPos(4,2,4)),0,0);
        p.getAbilities().invulnerable=false;
        return p;
    }
    static void done(GameTestHelper h,ServerPlayer p) {
        p.getServer().getPlayerList().remove(p);
        h.succeed();
    }
    @GameTest(template="empty")
    public static void ashenSpireRemainsTheOpenSkyDestination(GameTestHelper h) {
        var ops=RegistryOps.create(JsonOps.INSTANCE,h.getLevel().getServer().registryAccess());
        try(var in=MuspelheimTests.class.getResourceAsStream("/data/immortalpath/dimension/ashen_spire.json")) {
            var stem=LevelStem.CODEC.parse(ops,JsonParser.parseReader(new InputStreamReader(in,StandardCharsets.UTF_8))).getOrThrow();
            h.assertTrue(LEVEL.location().toString().equals("immortalpath:ashen_spire") &&
                    stem.type().value().effectsLocation().equals(LEVEL.location()),"preserve platform and save ID");
            h.assertTrue(MuspelheimTests.class.getResource("/data/immortalpath/dimension/muspelheim.json")==null,"single destination");
            var gen=stem.generator();
            h.assertTrue(gen.getGenDepth()==384 && gen.getBiomeSource().possibleBiomes().size()==4 &&
                    !stem.type().value().hasCeiling() && stem.type().value().hasSkyLight(),"open sky and four regions");
            var landing=gen.getBaseColumn(0,0,h.getLevel(),null);
            h.assertTrue(landing.getBlock(82).blocksMotion() && landing.getBlock(83).isAir() && landing.getBlock(84).isAir(),"safe landing");
            for(int x=-200;x<200;x+=13) {
                var column=gen.getBaseColumn(x,0,h.getLevel(),null);
                for(int y=368;y<384;y++) h.assertTrue(column.getBlock(y).isAir(),"no overhead cap");
            }
            for(int i=1;i<=10;i++) {
                var gate=seal(i);
                var col=gen.getBaseColumn(gate.getX(),gate.getZ(),h.getLevel(),null);
                h.assertTrue(col.getBlock(gate.getY()).is(SEAL.get()),"seal "+i);
                var spawn=guard(i);
                var boss=Kind.child(i).type.get().create(h.getLevel());
                int r=(int)Math.floor(boss.getBbWidth()/2+.5);
                for(int dx=-r;dx<=r;dx++) for(int dz=-r;dz<=r;dz++) {
                    var plaza=gen.getBaseColumn(spawn.getX()+dx,spawn.getZ()+dz,h.getLevel(),null);
                    for(int j=0;j<Math.ceil(boss.getBbHeight());j++) h.assertTrue(plaza.getBlock(spawn.getY()+j).isAir(),
                            "clear court "+i+" at "+dx+","+j+","+dz+" found "+plaza.getBlock(spawn.getY()+j));
                }
                var exit=gen.getBaseColumn(spawn.getX(),gate.getZ()-2,h.getLevel(),null);
                h.assertTrue(exit.getBlock(gate.getY()-1).blocksMotion() && exit.getBlock(gate.getY()).isAir()
                        && exit.getBlock(gate.getY()+1).isAir(),"gate landing "+i);
            }
        } catch(Exception ex) { h.fail(ex.toString()); }
        h.succeed();
    }
    @GameTest(template="empty")
    public static void heatRisesAndAnOasisCools(GameTestHelper h) {
        var p=player(h);
        var c=Cultivation.of(p);
        for(int i=0;i<8;i++) MuspelheimQualification.pressure(p);
        h.assertTrue(c.solarHeat==24,"twenty-four pressure");
        p.level().setBlockAndUpdate(p.blockPosition().east(),STEAM.get().defaultBlockState());
        MuspelheimQualification.pressure(p);
        h.assertTrue(c.solarHeat==6,"oasis removes heat");
        c.domainTicks=40;
        MuspelheimQualification.pressure(p);
        h.assertTrue(c.solarHeat>6,"domain reaches through shade");
        done(h,p);
    }
    @GameTest(template="empty")
    public static void childrenKnowTheGateDebt(GameTestHelper h) {
        var p=player(h);
        var c=Cultivation.of(p);
        c.social.suruhtra=0;
        var ruler=LOGI.type.get().create(h.getLevel());
        ruler.awaken(p);
        h.assertFalse(ruler.angry || ruler.furious(),"no false debt");
        c.social.suruhtra=1;
        var words=new java.util.ArrayList<com.google.gson.JsonObject>();
        for(var language:List.of("en_us","zh_cn")) {
            try(var in=MuspelheimTests.class.getResourceAsStream("/assets/immortalpath/lang/"+language+".json")) {
                words.add(JsonParser.parseReader(new InputStreamReader(in,StandardCharsets.UTF_8)).getAsJsonObject());
            } catch(Exception ex) { h.fail(ex.toString()); }
        }
        for(int i=1;i<=10;i++) {
            var b=Kind.child(i).type.get().create(h.getLevel());
            b.awaken(p);
            h.assertTrue(b.angry && b.furious() && b.getTarget()==p,"grudge phase "+i);
            for(var table:words) h.assertTrue(table.has("solar.immortalpath.debt."+b.kind.id),"court dialogue "+i);
        }
        h.assertTrue(ruler.threat().realm().ordinal()==RealmTier.NIRVANA_SHATTERER.ordinal()+1,"one tier above");
        done(h,p);
    }
    @GameTest(template="empty")
    public static void magmaHalvesTheFurnaceCycle(GameTestHelper h) {
        var p=player(h);
        var heat=h.getLevel().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE)
                .getHolderOrThrow(MuspelheimQualification.HEAT);
        h.assertTrue(heat.is(net.minecraft.tags.DamageTypeTags.BYPASSES_ARMOR)
                && heat.is(net.minecraft.tags.DamageTypeTags.BYPASSES_RESISTANCE)
                && heat.is(net.minecraft.tags.DamageTypeTags.BYPASSES_SHIELD)
                && heat.is(net.minecraft.tags.DamageTypeTags.BYPASSES_ENCHANTMENTS),"magma retains its true heat tags");
        var pos=new BlockPos(2,2,2);
        h.setBlock(pos,PillFurnace.BLOCK.get());
        h.setBlock(pos.west(),MAGMA.get());
        var f=(PillFurnace.Furnace)h.getBlockEntity(pos);
        for(var item:List.of(HERB.get().asItem(),LOTUS.get().asItem(),QUARTZ.get().asItem(),Items.COAL)) f.offer(p,new ItemStack(item));
        h.assertTrue(f.refining(),"solar pill batch");
        for(int i=1;i<PillFurnace.REFINE_TICKS/2;i++) f.tick(h.getLevel());
        h.assertTrue(f.refining(),"still firing at tick 79");
        f.tick(h.getLevel());
        h.assertFalse(f.refining(),"done at tick 80");
        h.assertTrue(speed(h.getLevel(),h.absolutePos(pos),true)==4,"upgraded crucible stacks");
        done(h,p);
    }
    @GameTest(template="empty")
    public static void noShortcutsToTheFirstborn(GameTestHelper h) {
        var court=new MuspelheimCastle();
        h.assertFalse(court.defeat(1) || court.defeat(9),"challenge starts at ten");
        for(int i=10;i>=1;i--) {
            h.assertTrue(court.defeat(i) && court.next==i-1,"opened seal "+i);
            h.assertFalse(court.defeat(i),"repeated kill cannot advance twice");
        }
        int[] buckets=new int[3];
        for(int roll=0;roll<100;roll++) buckets[MuspelheimQualification.band(roll).ordinal()]++;
        h.assertTrue(java.util.Arrays.equals(buckets,new int[]{65,30,5}),"encounter weights");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void courtFightersHaveDistinctAnswers(GameTestHelper h) {
        var l=h.getLevel();
        var p=player(h);
        for(Kind k:Kind.values()) {
            Fireborn b=k.type.get().create(l);
            h.assertTrue(b.threat().realm()==k.tier && b.getMaxHealth()==k.hp,"attributes "+k);
            b.moveTo(p.getX()+3,p.getY(),p.getZ());
            b.fight.prepare(p);
            h.assertTrue(b.fight.wind>=8 && b.fight.active==0,"telegraph "+k);
            if(k==COLOSSUS) {
                b.fight.beat=2;
                h.assertTrue(b.fight.next(4)==Move.VENT,"third hammer vents");
            }
            if(k==SINDER) h.assertTrue(b.fight.next(40)==Move.FIST,"duelist stays unarmed");
            if(k==LOGI) h.assertTrue(b.fight.next(6)==Move.LAW,"Regent opens his domain");
            if(k==ASKA) {
                b.deflect();
                h.assertTrue(b.fight.wind==0 && b.fight.stun>0,"runes interrupted");
            }
        }
        done(h,p);
    }
}
