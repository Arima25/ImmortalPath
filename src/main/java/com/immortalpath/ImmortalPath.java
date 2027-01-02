package com.immortalpath;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(ImmortalPath.MODID)
public class ImmortalPath {
    public static final String MODID = "immortalpath";
    static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    static {
        TABS.register("main", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.immortalpath"))
                .icon(() -> new ItemStack(SectContent.INHERITANCE.get()))
                .displayItems((params, out) -> SectContent.ITEMS.getEntries().forEach(i -> out.accept(i.get())))
                .build());
    }

    public ImmortalPath(IEventBus modBus) {
        Cultivation.ATTACHMENTS.register(modBus);
        ImmortalSounds.register(modBus);
        Wild.register(modBus);
        SectContent.register(modBus);
        TABS.register(modBus);
        modBus.addListener(Network::register);
        NeoForge.EVENT_BUS.register(Skills.class);
        NeoForge.EVENT_BUS.register(Mastery.class);
        NeoForge.EVENT_BUS.register(WeaponTrial.class);
        NeoForge.EVENT_BUS.register(Alchemy.class);
        Regression.register(modBus);
        NeoForge.EVENT_BUS.register(Regression.class);
        Artifact.register(modBus);
        NeoForge.EVENT_BUS.register(Artifact.class);
        SoulBanner.register(modBus);
        NeoForge.EVENT_BUS.register(SoulBanner.class);
        Arsenal.register(modBus);
        NeoForge.EVENT_BUS.register(Arsenal.class);
        Foes.register(modBus);
        Beasts.register(modBus);
        Demons.register(modBus);
        Seals.register();
        HollowEdge.register();
        NeoForge.EVENT_BUS.register(HollowEdge.class);
        VoidEclipse.register(modBus);
        NeoForge.EVENT_BUS.register(VoidEclipse.class);
        NeoForge.EVENT_BUS.register(VoidStep.class);
        Progression.register();
        Ascension.register();
        SkyIsle.BIOME_SOURCES.register("beast_star", () -> BeastStarDimension.Zones.CODEC);
        SkyIsle.BIOME_SOURCES.register("pale_lotus",()->PaleLotusDimension.Zones.CODEC);
        SkyIsle.BIOME_SOURCES.register("star_grave",()->StarGraveDimension.Zones.CODEC);
        SkyIsle.BIOME_SOURCES.register("ashen_spire", () -> MuspelheimDimension.Zones.CODEC);
        SkyIsle.register(modBus);
        NeoForge.EVENT_BUS.register(SkyIsle.class);
        IsleBeasts.register(modBus);
        SectCompounds.register(modBus);
        SectCourt.register(modBus);
        Guide.register();
        NeoForge.EVENT_BUS.register(Guard.class);
        NeoForge.EVENT_BUS.register(AzureTiger.class);
        NeoForge.EVENT_BUS.register(GhostDevil.class);
        NeoForge.EVENT_BUS.register(GhostHorde.class);
        Suruhtra.register(modBus);
        NeoForge.EVENT_BUS.register(Suruhtra.class);
        NeoForge.EVENT_BUS.register(Threat.class);
        NeoForge.EVENT_BUS.register(Progression.class);
        NeoForge.EVENT_BUS.register(Talents.class);
        NeoForge.EVENT_BUS.register(Achievements.class);
        SectReputation.register();
        NeoForge.EVENT_BUS.register(SectReputation.class);
        NeoForge.EVENT_BUS.register(Karma.class);
        Wanderers.register(modBus);
        NeoForge.EVENT_BUS.register(Wanderers.class);
        HeartDemon.register(modBus);
        MortalWares.register(modBus);
        NeoForge.EVENT_BUS.register(MortalWares.class);
        NeoForge.EVENT_BUS.register(Tribulation.class);
        NeoForge.EVENT_BUS.register(QiCondensation.class);
        FoundationTrial.register();
        NeoForge.EVENT_BUS.register(FoundationTrial.class);
        NeoForge.EVENT_BUS.register(HuntingStar.class);
        PillFurnace.register(modBus);
        RematchTokens.register();
        Talismans.register();
        NeoForge.EVENT_BUS.register(Talismans.class);
        Formations.register(modBus);
        QiSignal.register(modBus);
        MortalFarming.register();
        CourtyardBlocks.register(modBus);
        WuxiaDecor.register(modBus);
        TeaStoveBlock.register(modBus);
        NeoForge.EVENT_BUS.register(Formations.class);
        SpiritualSense.register();
        NeoForge.EVENT_BUS.register(SpiritualSense.class);
        NeoForge.EVENT_BUS.register(DaoPath.class);
        LoreSites.register(modBus);
        NeoForge.EVENT_BUS.register(StoryArc.class);
        NeoForge.EVENT_BUS.register(PastLifeEcho.class);
        SparringPost.register(modBus);
        VoidCreatures.register(modBus);
        CrossingShip.register();
        Shipwright.register(modBus);
        NeoForge.EVENT_BUS.register(Shipwright.class);
        RealmFork.register();
        ImmortalShores.register(modBus);
        BrightColdDimension.register(modBus);
        MirrorSanctuaryReset.register();
        NirvanaBossEntity.register(modBus);
        PaleLotusBlocks.register(modBus);
        StarGraveBlocks.register();
        PaleLotusEntities.register(modBus);
        NeoForge.EVENT_BUS.register(DeepSeaSystem.class);
        NeoForge.EVENT_BUS.register(StarGraveQualification.class);
        MuspelheimBlocks.register(modBus);
        MuspelheimEntities.register(modBus);
        NeoForge.EVENT_BUS.register(MuspelheimQualification.class);
        BeastStarBlocks.register(modBus);
        BeastStarEntities.register(modBus);
        NeoForge.EVENT_BUS.register(BodyRefinement.class);
        GhostBloodBlocks.register(modBus);
        GhostBloodEntities.register(modBus);
        NeoForge.EVENT_BUS.register(MadnessSystem.class);
        NeoForge.EVENT_BUS.register(GhostBloodTraps.class);
        NeoForge.EVENT_BUS.register(AscensionPassage.class);
        NeoForge.EVENT_BUS.register(RealmFork.class);
        NeoForge.EVENT_BUS.register(ImmortalShores.class);
        NeoForge.EVENT_BUS.register(BrightColdDimension.class);
        BrightColdFactions.register();
        BrightColdOutposts.register();
        BrightColdFolk.register(modBus);
        NeoForge.EVENT_BUS.register(DragonVeinZone.class);
        NeoForge.EVENT_BUS.register(BrightColdOutposts.class);
        NeoForge.EVENT_BUS.register(CelestialSpells.class);
        NeoForge.EVENT_BUS.register(MirrorSanctuaryReset.class);
        if (FMLEnvironment.dist.isClient()) Client.init(modBus);
    }
}
