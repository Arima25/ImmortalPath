package com.immortalpath;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PigModel;
import net.minecraft.client.model.SpiderModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Mob;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** Skill keys, HUD and fighter rendering. Only loaded on the client. */
public class Client {
    static final KeyMapping WEAPON_ART = new KeyMapping("key.immortalpath.weapon_art",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Z, "key.categories.immortalpath");

    static final KeyMapping SANCTUM = new KeyMapping("key.immortalpath.sanctum",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, "key.categories.immortalpath");

    private static final KeyMapping CHARACTER = new KeyMapping("key.immortalpath.character",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_I, "key.categories.immortalpath");

    static void init(IEventBus modBus) {
        WuxiaClient.register(modBus);
        ImmortalSoundsClient.register(modBus);
        BeastModels.register(modBus);
        VoidEclipseClient.register(modBus);
        VoidStepClient.register(modBus);
        ProgressionClient.register(modBus);
        GuardClient.register(modBus);
        ChoreoClient.register();
        ThunderLordClient.register(modBus);
        AzureTigerClient.register(modBus);
        GhostDevilClient.register(modBus);
        SuruhtraClient.register(modBus);
        SkyIsleClient.register(modBus);
        TribulationClient.register();
        HuntingStarClient.register();
        IntentClient.register();
        SpiritualSenseClient.register(modBus);
        DaoPathScreen.register();
        FormationsClient.register(modBus);
        CrossingShipClient.register(modBus);
        VoidCreaturesClient.register(modBus);
        AscensionVoidClient.register(modBus);
        BrightColdClient.register(modBus);
        NirvanaBossClient.register(modBus);
        MuspelheimClient.register(modBus);
        PaleLotusClient.register(modBus);
        BeastStarClient.register(modBus);
        GhostBloodClient.register(modBus);
        RealmForkClient.register();
        QiCondensationClient.register(modBus);
        modBus.addListener((RegisterKeyMappingsEvent event) -> {
            event.register(WEAPON_ART);
            event.register(SANCTUM);
            event.register(CHARACTER);
        });
        modBus.addListener((EntityRenderersEvent.RegisterRenderers event) -> {
            event.registerEntityRenderer(SectContent.DISCIPLE.get(), ctx -> new FighterRenderer<>(ctx, "sect_disciple", 1f));
            event.registerEntityRenderer(SectContent.MASTER.get(), ctx -> new FighterRenderer<>(ctx, "sect_master", 1f));
            event.registerEntityRenderer(Foes.CUTTHROAT.get(), ctx -> new FighterRenderer<>(ctx, "cutthroat", 1f));
            event.registerEntityRenderer(Foes.ARCHER.get(), ctx -> new FighterRenderer<>(ctx, "bandit_archer", 1f));
            event.registerEntityRenderer(Foes.BRUTE.get(), ctx -> new FighterRenderer<>(ctx, "bandit_brute", 1.2f));
            event.registerEntityRenderer(Foes.CHIEFTAIN.get(), ctx -> new FighterRenderer<>(ctx, "bandit_chieftain", 1.1f));
            event.registerEntityRenderer(Foes.FROST_DISCIPLE.get(), ctx -> new FighterRenderer<>(ctx, "frost_disciple", 1f));
            event.registerEntityRenderer(Foes.FROST_ELDER.get(), ctx -> new FighterRenderer<>(ctx, "frost_elder", 1.05f));
            event.registerEntityRenderer(Foes.IRON_DISCIPLE.get(), ctx -> new FighterRenderer<>(ctx, "iron_disciple", 1f));
            event.registerEntityRenderer(Foes.IRON_ELDER.get(), ctx -> new FighterRenderer<>(ctx, "iron_elder", 1.15f));
            event.registerEntityRenderer(Foes.LANTERN_DISCIPLE.get(), ctx -> new FighterRenderer<>(ctx, "lantern_disciple", 1f));
            event.registerEntityRenderer(Foes.LANTERN_ELDER.get(), ctx -> new FighterRenderer<>(ctx, "lantern_elder", 1.1f));
            event.registerEntityRenderer(Foes.THUNDER_DISCIPLE.get(), ctx -> new FighterRenderer<>(ctx, "thunder_disciple", 1f));
            event.registerEntityRenderer(Foes.THUNDER_ELDER.get(), ctx -> new FighterRenderer<>(ctx, "thunder_elder", 1.1f));
            event.registerEntityRenderer(Foes.LOOM_DISCIPLE.get(), ctx -> new FighterRenderer<>(ctx, "loom_disciple", 1f));
            event.registerEntityRenderer(Foes.LOOM_ELDER.get(), ctx -> new FighterRenderer<>(ctx, "loom_elder", 1f));
            event.registerEntityRenderer(Foes.GHOST_DISCIPLE.get(), ctx -> new FighterRenderer<>(ctx, "ghost_disciple", 1f));
            event.registerEntityRenderer(Foes.GHOST_ELDER.get(), GhostDevilModel::new);
            event.registerEntityRenderer(Suruhtra.TYPE.get(), SuruhtraModel::new);
            event.registerEntityRenderer(NirvanaBossEntity.TYPE.get(), ctx -> new FighterRenderer<>(ctx, "qing_xu", 1.05f));
            event.registerEntityRenderer(Wanderers.FOLK.get(), FolkRenderer::new);
            BrightColdFolkClient.renderers(event);
            event.registerEntityRenderer(HeartDemon.MIRROR.get(), HeartDemonClient.Renderer::new);
            event.registerEntityRenderer(SparringPost.TYPE.get(), ctx -> new FighterRenderer<>(ctx, "sparring_post", 1f));
            event.registerEntityRenderer(Demons.POISONER.get(), ctx -> new FighterRenderer<>(ctx, "venom_adept", 1f));
            event.registerEntityRenderer(Demons.BLOOD.get(), ctx -> new FighterRenderer<>(ctx, "blood_cultivator", 1.05f));
            event.registerEntityRenderer(Demons.PUPPET.get(), ctx -> new FighterRenderer<>(ctx, "corpse_puppet", 1.1f));
            event.registerEntityRenderer(Artifact.SPIRIT.get(),ctx -> new GhostRenderer<>(ctx, "remnant_spirit"));
            event.registerEntityRenderer(SoulBanner.SOUL_SHADE.get(), ctx -> new GhostRenderer<>(ctx, "soul_shade"));
            event.registerEntityRenderer(SoulBanner.HEART_DEMON.get(), ctx -> new GhostRenderer<>(ctx, "heart_demon"));
            event.registerEntityRenderer(Arsenal.FLYING_KNIFE.get(), FlyingBladeRenderer::new);
            event.registerEntityRenderer(Arsenal.FLYING_DART.get(), FlyingBladeRenderer::new);
            event.registerEntityRenderer(Wild.CINDER_BOAR.get(), ctx -> new BeastRenderer<>(ctx,
                    new PigModel<>(ctx.bakeLayer(ModelLayers.PIG)), "cinder_boar", 1.2f));
            event.registerEntityRenderer(Wild.MIRE_WIDOW.get(), ctx -> new BeastRenderer<>(ctx,
                    new SpiderModel<>(ctx.bakeLayer(ModelLayers.SPIDER)), "mire_widow", 1f));
            event.registerEntityRenderer(Wild.CRAG_APE.get(), ctx -> new BeastRenderer<>(ctx,
                    new HumanoidModel<>(ctx.bakeLayer(ModelLayers.PLAYER)), "crag_ape", 1.15f));
        });
        modBus.addListener((RegisterGuiLayersEvent event) -> event.registerAboveAll(
                ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "hud"), (graphics, delta) -> hud(graphics)));

        // the umbrella swaps to its open model while held up
        modBus.addListener((FMLClientSetupEvent event) -> event.enqueueWork(() ->
                ItemProperties.register(Arsenal.UMBRELLA.get(),
                        ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "open"),
                        (stack, level, user, seed) -> user != null && user.isUsingItem() && user.getUseItem() == stack ? 1 : 0)));

        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> {
            while (CHARACTER.consumeClick()) {
                Minecraft mc = Minecraft.getInstance();
                if (mc.player != null && mc.screen == null) mc.setScreen(new CharacterScreen(CHARACTER));
            }
            while (SANCTUM.consumeClick()) {
                if (Minecraft.getInstance().player != null) PacketDistributor.sendToServer(new Network.UseSkill(-2));
            }
            while (WEAPON_ART.consumeClick()) {
                if (Minecraft.getInstance().player != null) PacketDistributor.sendToServer(new Network.UseSkill(-1));
            }
        });
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> Network.client = null);
        // equipped skills answer to whatever key or mouse button the character screen gave them
        NeoForge.EVENT_BUS.addListener((InputEvent.Key event) -> {
            if (event.getAction() == GLFW.GLFW_PRESS) {
                press(InputConstants.getKey(event.getKey(), event.getScanCode()).getName());
            }
        });
        NeoForge.EVENT_BUS.addListener((InputEvent.MouseButton.Post event) -> {
            if (event.getAction() == GLFW.GLFW_PRESS) {
                press(InputConstants.Type.MOUSE.getOrCreate(event.getButton()).getName());
            }
        });
    }

    /** Fires the skill equipped on this key, if the player has learned it and no screen is open. */
    static void press(String key) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null || Network.client == null) return;
        for (Skills.Skill skill : Loadout.get().on(key)) {
            if (!Network.client.data().knows(skill)) continue;
            if (skill == Skills.Skill.VOID_STEP) VoidStepClient.dash();
            else PacketDistributor.sendToServer(new Network.UseSkill(skill.ordinal()));
        }
    }

    /** Only what is needed mid-fight: the qi bar and the stored steps. The rest is on the character screen. */
    private static void hud(net.minecraft.client.gui.GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        Network.Sync sync = Network.client;
        if (sync == null || mc.player == null || mc.options.hideGui) return;
        Cultivation c = sync.data();
        RealmTier realm = c.realm();
        // a mortal has no qi yet, only a small pip of stamina
        boolean mortal = realm == RealmTier.MORTAL;
        int most = QiCondensation.steps(c);
        int x = 8, y = 8, width = mortal ? 26 : 102, height = mortal ? 4 : 7;
        if (Progression.bottlenecked(c)) {
            // the pulsing rim of a bottleneck, crimson turning to gold
            float pulse = (float) (Math.sin(System.currentTimeMillis() / 220.0) + 1) / 2;
            int color = net.minecraft.util.FastColor.ARGB32.lerp(pulse, 0xFFC01828, 0xFFFFC848);
            g.fill(x - 2, y - 2, x + width + 2, y + height + 2, color);
        }
        g.fill(x, y, x + width, y + height, 0xC0000000);
        g.fill(x + 1, y + 1, x + 1 + (int) ((width - 2) * Math.min(1, c.energy / c.maxEnergy())), y + height - 1,
                c.awakened ? 0xFF55E0FF : mortal ? 0xFFB0B0A0 : 0xFFE8A040);
        if (c.knows(Skills.Skill.VOID_STEP) && most > 0) {
            int charges = VoidStepClient.charges();
            for (int i = 0; i < most; i++) {
                g.fill(x + i * 12, y + height + 3, x + i * 12 + 10, y + height + 6, i < charges ? 0xFFB080FF : 0x80000000);
            }
        }
        boolean steps = c.knows(Skills.Skill.VOID_STEP) && most > 0;
        CultivationHudOverlay.draw(g, c, x, y + height + (steps ? 9 : 4));
    }

    /** Draws the knife or dart model pointing the way it flies. */
    private static class FlyingBladeRenderer extends EntityRenderer<Arsenal.FlyingBlade> {
        FlyingBladeRenderer(EntityRendererProvider.Context context) {
            super(context);
        }

        @Override
        public void render(Arsenal.FlyingBlade blade, float yaw, float partialTick, PoseStack pose,
                           MultiBufferSource buffers, int light) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(Mth.lerp(partialTick, blade.yRotO, blade.getYRot()) - 90));
            pose.mulPose(Axis.ZP.rotationDegrees(Mth.lerp(partialTick, blade.xRotO, blade.getXRot()) - 90));
            pose.scale(0.8f, 0.8f, 0.8f);
            Minecraft.getInstance().getItemRenderer().renderStatic(blade.icon(), ItemDisplayContext.NONE, light,
                    OverlayTexture.NO_OVERLAY, pose, buffers, blade.level(), blade.getId());
            pose.popPose();
            super.render(blade, yaw, partialTick, pose, buffers, light);
        }

        @Override
        @SuppressWarnings("deprecation")
        public ResourceLocation getTextureLocation(Arsenal.FlyingBlade blade) {
            return TextureAtlas.LOCATION_BLOCKS;
        }
    }

    /** Spirits are see-through and lit from within. */
    private static class GhostRenderer<T extends Mob> extends HumanoidMobRenderer<T, HumanoidModel<T>> {
        private final ResourceLocation texture;

        GhostRenderer(EntityRendererProvider.Context context, String name) {
            super(context, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER)), 0f);
            texture = ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "textures/entity/" + name + ".png");
        }

        @Override
        protected RenderType getRenderType(T entity, boolean visible, boolean translucent, boolean glowing) {
            return RenderType.entityTranslucent(texture);
        }

        @Override
        protected int getBlockLightLevel(T entity, net.minecraft.core.BlockPos pos) {
            return 15;
        }

        @Override
        public ResourceLocation getTextureLocation(T entity) {
            return texture;
        }
    }

    private static class BeastRenderer<M extends EntityModel<Wild.Beast>> extends MobRenderer<Wild.Beast, M> {
        private final ResourceLocation texture;
        private final float scale;

        BeastRenderer(EntityRendererProvider.Context context, M model, String name, float scale) {
            super(context, model, 0.6f);
            this.scale = scale;
            texture = ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "textures/entity/" + name + ".png");
        }

        @Override
        protected void scale(Wild.Beast entity, PoseStack pose, float partialTick) {
            pose.scale(scale, scale, scale);
        }

        @Override
        public ResourceLocation getTextureLocation(Wild.Beast entity) {
            return texture;
        }
    }

    /** Human enemies: a skin, a size, and whatever weapon is in hand. */
    /** Wanderers and elders: one face a calling, and the injured stay down. */
    private static class FolkRenderer extends FighterRenderer<Folk> {
        FolkRenderer(EntityRendererProvider.Context context) {
            super(context, "folk_elder", 1f);
        }

        @Override
        public ResourceLocation getTextureLocation(Folk folk) {
            return ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID,
                    "textures/entity/folk_" + folk.role().name().toLowerCase(java.util.Locale.ROOT) + ".png");
        }

        @Override
        protected void scale(Folk folk, PoseStack pose, float partialTick) {
            super.scale(folk, pose, partialTick);
            model.crouching = folk.role() == Folk.Role.INJURED;
        }
    }

    private static class FighterRenderer<T extends Mob> extends HumanoidMobRenderer<T, HumanoidModel<T>> {
        private final ResourceLocation texture;
        private final float scale;

        FighterRenderer(EntityRendererProvider.Context context, String name, float scale) {
            super(context, new ChoreoClient.FighterModel<>(context.bakeLayer(ModelLayers.PLAYER)), 0.5f);
            this.scale = scale;
            texture = ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "textures/entity/" + name + ".png");
            if (name.equals("thunder_elder")) addLayer(new ThunderLordClient.Robes<>(this, context.getModelSet()));
            if (name.equals("loom_elder")) addLayer(new AzureTigerClient.Body<>(this, context.getModelSet()));
            if (name.equals("qing_xu")) addLayer(new NirvanaBossClient.Regalia<>(this));
        }

        @Override
        protected void scale(T entity, PoseStack pose, float partialTick) {
            pose.scale(scale, scale, scale);
        }

        @Override
        public ResourceLocation getTextureLocation(T entity) {
            return texture;
        }

        @Override
        protected void setupRotations(T entity, PoseStack pose, float age, float yaw, float partialTick, float size) {
            // champions kneel where they stand; they are not toppled by the usual death roll
            boolean champion = ChoreoClient.kneels(entity);
            int dying = entity.deathTime;
            if (champion) entity.deathTime = 0;
            super.setupRotations(entity, pose, age, yaw, partialTick, size);
            entity.deathTime = dying;
            ChoreoClient.body(entity, pose, partialTick);
        }

        /** A sect fighter winding up an art raises the weapon where it can be seen. */
        @Override
        public void render(T entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
            boolean winding = entity instanceof MortalSectNpc npc && npc.winding();
            model.rightArmPose = winding ? HumanoidModel.ArmPose.THROW_SPEAR : HumanoidModel.ArmPose.EMPTY;
            super.render(entity, yaw, partialTick, pose, buffers, light);
        }
    }
}
