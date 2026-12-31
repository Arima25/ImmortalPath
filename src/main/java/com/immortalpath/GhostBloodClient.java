package com.immortalpath;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.client.extensions.common.*;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** The night never lifts. Day only brightens the iris in the vault. */
final class GhostBloodClient {
    private static final ResourceLocation CLOUDS=id("textures/environment/rift_clouds.png");
    private static final ResourceLocation EYE=id("textures/environment/rift_eye.png");
    private static final DustParticleOptions GORE=new DustParticleOptions(new Vector3f(.63f,.03f,.11f),.8f);
    private static ClientLevel world;
    private static int gaze;
    private static long expires;
    private static ResourceLocation id(String name) { return ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID,name); }

    static void register(IEventBus bus) {
        bus.addListener((RegisterDimensionSpecialEffectsEvent e) -> e.register(GhostBloodDimension.LEVEL.location(),new Vault()));
        bus.addListener((RegisterGuiLayersEvent e) -> e.registerAboveAll(id("gaze"), (g,d) -> overlay(g)));
        bus.addListener((RegisterClientExtensionsEvent e) -> e.registerFluidType(new IClientFluidTypeExtensions() {
            @Override public ResourceLocation getStillTexture() { return id("block/spirit_blood_fluid"); }
            @Override public ResourceLocation getFlowingTexture() { return getStillTexture(); }
        },GhostBloodBlocks.TYPE.get()));
        GhostBloodModels.register(bus);
        NeoForge.EVENT_BUS.addListener(GhostBloodClient::tick);
        NeoForge.EVENT_BUS.addListener(GhostBloodClient::fog);
        NeoForge.EVENT_BUS.addListener(GhostBloodClient::procession);
        NeoForge.EVENT_BUS.addListener((ViewportEvent.ComputeFogColor e) -> {
            if (!inside() || e.getCamera().getFluidInCamera()!=FogType.NONE) return;
            boolean day=MadnessSystem.day(Minecraft.getInstance().level);
            e.setRed(gaze<0 ? .30f : day ? .30f : .145f);
            e.setGreen(gaze<0 ? .21f : day ? .20f : .105f);
            e.setBlue(gaze<0 ? .33f : day ? .29f : .225f);
        });
    }

    static void warning(int value) {
        var mc=Minecraft.getInstance();
        if (!inside()) return;
        world=mc.level;
        gaze=value;
        expires=world.getGameTime()+10;
    }

    private static boolean inside() {
        var mc=Minecraft.getInstance();
        return mc.level!=null && mc.level.dimension()==GhostBloodDimension.LEVEL && mc.player!=null;
    }

    private static void fog(ViewportEvent.RenderFog e) {
        if (!inside() || e.getType()!=FogType.NONE || e.getMode()!=FogRenderer.FogMode.FOG_TERRAIN) return;
        var p=Minecraft.getInstance().player;
        if (p.hasEffect(MobEffects.BLINDNESS) || p.hasEffect(MobEffects.DARKNESS)) return;
        e.setNearPlaneDistance(gaze<0 ? 32 : 4);
        e.setFarPlaneDistance(Math.min(e.getFarPlaneDistance(),gaze<0 ? 132 : MadnessSystem.day(p.level()) ? 83 : 62));
        e.setCanceled(true);
    }

    private static void tick(ClientTickEvent.Post event) {
        var mc=Minecraft.getInstance();
        if (mc.level!=world || !inside() || !mc.player.isAlive() || mc.level.getGameTime()>expires) {
            gaze=0;
            world=null;
        }
        if (!inside() || mc.isPaused() || gaze<0) return;
        var l=mc.level;
        var r=l.random;
        Vec3 eye=mc.gameRenderer.getMainCamera().getPosition();
        boolean rain=MadnessSystem.rain(l);
        for (int i=0;i<(rain ? 15 : 4);i++) {
            Vec3 at=eye.add((r.nextDouble()-.5)*22,r.nextDouble()*10-2,(r.nextDouble()-.5)*22);
            if (i>=4) {
                if (l.canSeeSky(BlockPos.containing(at)))
                    l.addParticle(GORE,at.x,at.y,at.z,.015,-.74,.01);
            } else l.addParticle(i==0 ? GORE : ParticleTypes.WHITE_ASH,at.x,at.y,at.z,.02,-.02,0);
        }
    }

    private static final Sculpt MIST = new Sculpt();

    /** Wisps drift up through the wound. All positions are world-relative so they stay
     * put when the observer turns. Terrain occludes the wisps and the banks of mist. */
    private static void procession(RenderLevelStageEvent e) {
        if (e.getStage()!=RenderLevelStageEvent.Stage.AFTER_WEATHER || !inside() || gaze<0
                || e.getCamera().getFluidInCamera()!=FogType.NONE) return;
        var mc=Minecraft.getInstance();
        if (mc.player.hasEffect(MobEffects.BLINDNESS) || mc.player.hasEffect(MobEffects.DARKNESS)) return;
        Vec3 eye=e.getCamera().getPosition();
        double time=mc.level.getGameTime()+e.getPartialTick().getGameTimeDeltaPartialTick(false);
        double z=112*Math.round((eye.z+23)/112.)-23;
        if (Math.abs(eye.z-z)>49 || eye.y>134) return;
        Sculpt s=MIST.clear();
        s.eye=Vec3.ZERO;
        s.right=new Vec3(e.getCamera().getLeftVector()).scale(-1);
        s.up=new Vec3(e.getCamera().getUpVector());
        for (int i=0;i<90;i++) {
            double t=time*(.006+.012*Sculpt.chance(i,17));
            double x=Mth.positiveModulo(i*31.71+t-eye.x,86.)-43;
            double y=49+Mth.positiveModulo(i*21.77+t*1.6,47.)-eye.y;
            double dz=z-eye.z+7*Math.sin(i*4.3+t*.16);
            Vec3 at=new Vec3(x,y,dz);
            double fade=Mth.clamp((43-at.length())/12.,0,1)*Mth.clamp((at.length()-2)/7.,0,1);
            if (fade<.01) continue;
            if (i<40) {
                int tint=eye.y+y<73 ? 0x9b2843 : 0x83769e;
                s.round(at,s.right.scale(12),s.up.scale(3.2),10,Sculpt.argb(tint,.18*fade),tint);
            } else {
                int tint=i%3==0 ? 0xff6656 : 0xb7e4ec;
                s.orb(at,.53,Sculpt.argb(tint,fade*.35));
                s.orb(at,.113,Sculpt.argb(tint,fade));
                s.line(at,at.add(.1*Math.cos(t),-.59,.05),.039,Sculpt.argb(tint,.8*fade),tint);
            }
        }
        var stack=RenderSystem.getModelViewStack();
        stack.pushMatrix();
        stack.identity().mul(e.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();
        var buffers=mc.renderBuffers().bufferSource();
        s.draw(new PoseStack(),buffers,LightTexture.FULL_BRIGHT,0);
        Sculpt.flush(buffers);
        stack.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    private static void overlay(GuiGraphics g) {
        var mc=Minecraft.getInstance();
        if (!inside() || mc.options.hideGui || gaze<0) return;
        int w=g.guiWidth(), h=g.guiHeight();
        if (gaze>0) for (int i=0;i<7;i++) {
            int color=Sculpt.argb(0xe51232,(7-i)*(.022+gaze*.00125));
            g.fill(i,i,w-i,i+1,color);
            g.fill(i,h-i-1,w-i,h-i,color);
            g.fill(i,i+1,i+1,h-i-1,color);
            g.fill(w-i-1,i+1,w-i,h-i-1,color);
        }
        if (Network.client==null || mc.options.hideLightningFlash().get()) return;
        var c=Network.client.data();
        int beat=mc.player.tickCount%320;
        if (c.banner.demon<30 || beat<200 || beat>217 || c.social.clearUntil>mc.level.getGameTime()
                || mc.player.hasEffect(MortalWares.CONCEALED)) return;
        int side=mc.player.tickCount/320%2;
        for (int y=0;y<h/2;y++) {
            int width=(int)((14+9*Math.sin(y*.07+beat*.4))*Math.sin((beat-200)*.18));
            g.fill(side==0 ? 0 : w-width,h/3+y,side==0 ? width : w,h/3+y+1,0xb0190a1f);
        }
    }

    private static final class Vault extends DimensionSpecialEffects {
        Vault() { super(Float.NaN,true,SkyType.NORMAL,false,false); }
        @Override public Vec3 getBrightnessDependentFogColor(Vec3 c,float b) { return c; }
        @Override public boolean isFoggyAt(int x,int z) { return false; }
        @Override public float[] getSunriseColor(float t,float p) { return null; }
        @Override public void adjustLightmapColors(ClientLevel l,float p,float d,float f,float s,int block,int sky,Vector3f c) {
            float lamp=block/15f;
            c.mul(.69f+.31f*lamp,.65f+.30f*lamp,.81f+.14f*lamp);
        }
        @Override public boolean renderSky(ClientLevel l,int tick,float partial,Matrix4f view,Camera camera,
                                            Matrix4f proj,boolean foggy,Runnable fog) {
            if (foggy || camera.getFluidInCamera()!=FogType.NONE) return true;
            var stack=RenderSystem.getModelViewStack();
            stack.pushMatrix();
            stack.identity().mul(view);
            RenderSystem.applyModelViewMatrix();
            RenderSystem.disableCull();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.depthMask(false);
            RenderSystem.disableDepthTest();
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            float time=tick+partial;
            boolean day=MadnessSystem.day(l);
            RenderSystem.setShaderTexture(0,CLOUDS);
            var b=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
            for (int j=0;j<24;j++) for (int i=0;i<48;i++) for (int k=0;k<4;k++) {
                float u=(i+(k==1 || k==2 ? 1 : 0))/48f, v=(j+(k>=2 ? 1 : 0))/24f;
                double a=u*Math.PI*2, h=(.5-v)*Math.PI, r=32*Math.cos(h);
                b.addVertex((float)(Math.sin(a)*r),(float)(32*Math.sin(h)),(float)(Math.cos(a)*r))
                        .setUv(u+time*.000025f,v).setColor(day ? 0xffffffff : 0xff8573af);
            }
            BufferUploader.drawWithShader(b.buildOrThrow());
            RenderSystem.setShaderTexture(0,EYE);
            RenderSystem.texParameter(3553,10241,9729);
            RenderSystem.texParameter(3553,10240,9729);
            b=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
            // One north-facing vault above the procession. The pupil swells as the gaze locks.
            double elevation=.675;
            Vec3 normal=new Vec3(0,Math.sin(elevation),-Math.cos(elevation));
            Vec3 up=new Vec3(0,Math.cos(elevation),Math.sin(elevation));
            double beat=Math.sin(time*.082);
            double width=day ? 14.5+.18*beat+Math.max(0,gaze)*.021 : 12.7+.08*beat;
            int color=day ? 0xffffffff : 0xb99971ab;
            for (int k=0;k<4;k++) {
                int u=k==1 || k==2 ? 1 : 0, v=k>=2 ? 1 : 0;
                Vec3 point=normal.scale(24).add((2*u-1)*width,0,0).add(up.scale((1-2*v)*width));
                b.addVertex((float)point.x,(float)point.y,(float)point.z).setUv(u,v).setColor(color);
            }
            BufferUploader.drawWithShader(b.buildOrThrow());
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            stack.popMatrix();
            RenderSystem.applyModelViewMatrix();
            fog.run();
            return true;
        }
    }
}
