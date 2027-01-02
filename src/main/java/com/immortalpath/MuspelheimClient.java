package com.immortalpath;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.client.extensions.common.*;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import static com.immortalpath.Sculpt.*;

final class MuspelheimClient {
    private static ClientLevel world;
    private static final Sculpt AIR=new Sculpt();
    private static PostChain haze;
    private static boolean disabled;
    private static int width,height;
    private static float law;
    private static ResourceLocation id(String s) { return ResourceLocation.fromNamespaceAndPath("immortalpath",s); }
    private static boolean here() {
        var mc=Minecraft.getInstance();
        return mc.level!=null && mc.player!=null && mc.level.dimension()==MuspelheimDimension.LEVEL;
    }
    static void register(IEventBus bus) {
        bus.addListener((RegisterDimensionSpecialEffectsEvent e)->e.register(MuspelheimDimension.LEVEL.location(),new FurnaceSky()));
        bus.addListener((RegisterGuiLayersEvent e)->e.registerAboveAll(id("solar_heat"),(g,t)->gauge(g)));
        bus.addListener((RegisterClientExtensionsEvent e)->e.registerFluidType(new IClientFluidTypeExtensions(){
            @Override public ResourceLocation getStillTexture(){ return id("block/primordial_magma_fluid"); }
            @Override public ResourceLocation getFlowingTexture(){ return id("block/primordial_magma_flow"); }
        },MuspelheimBlocks.TYPE.get()));
        bus.addListener((EntityRenderersEvent.RegisterRenderers e)->{
            for(var k:MuspelheimEntities.Kind.values()) e.registerEntityRenderer(k.type.get(),MuspelheimModels::new);
        });
        NeoForge.EVENT_BUS.addListener(MuspelheimClient::tick);
        NeoForge.EVENT_BUS.addListener(MuspelheimClient::air);
        NeoForge.EVENT_BUS.addListener((ViewportEvent.ComputeFogColor e)->{
            if(!here() || e.getCamera().getFluidInCamera()!=FogType.NONE) return;
            e.setRed(1); e.setGreen(.694f+.275f*law); e.setBlue(.369f+.52f*law);
        });
        NeoForge.EVENT_BUS.addListener((ViewportEvent.RenderFog e)->{
            if(!here() || e.getMode()!=FogRenderer.FogMode.FOG_TERRAIN || e.getType()!=FogType.NONE || e.getFarPlaneDistance()<60) return;
            e.setNearPlaneDistance(24); e.setFarPlaneDistance(Math.min(236,e.getFarPlaneDistance())); e.setCanceled(true);
        });
    }
    private static void gauge(GuiGraphics g) {
        if(!here() || Minecraft.getInstance().options.hideGui || Network.client==null) return;
        int value=Network.client.data().solarHeat;
        if(value==0 && law==0) return;
        int x=g.guiWidth()-99,y=g.guiHeight()-48;
        g.fill(x-3,y-3,x+91,y+14,0x9f1d1120);
        g.fill(x,y+9,x+87,y+11,0x99655851);
        g.fill(x,y+9,x+87*value/100,y+11,value<60?0xffffcc55:0xffff6440);
        g.drawString(Minecraft.getInstance().font,Component.translatable("solar.immortalpath.heat",value),x,y,0xffffdfa8);
    }
    private static void tick(ClientTickEvent.Post event) {
        var mc=Minecraft.getInstance();
        if(world!=mc.level) {
            if(haze!=null) haze.close();
            haze=null; world=mc.level; law=0; disabled=false;
        }
        if(!here() || mc.isPaused()) return;
        var p=mc.player;
        boolean burning=!world.getEntitiesOfClass(MuspelheimEntities.Fireborn.class,p.getBoundingBox().inflate(40),
                b->b.kind==MuspelheimEntities.Kind.LOGI && b.getEntityData().get(MuspelheimEntities.Fireborn.ACTION)
                        ==100+MuspelheimEntities.Move.LAW.ordinal()).isEmpty();
        law=Mth.clamp(law+(burning?.065f:-.04f),0,1);
        var r=p.getRandom();
        for(int i=0;i<48;i++) {
            var pos=p.blockPosition().offset(r.nextInt(29)-14,r.nextInt(14)-7,r.nextInt(29)-14);
            var state=world.getBlockState(pos);
            if(state.is(MuspelheimBlocks.STEAM.get()) && world.isEmptyBlock(pos.above()))
                world.addParticle(ParticleTypes.CLOUD,pos.getX()+.5,pos.getY()+1,pos.getZ()+.5,.01,.06,0);
            if(state.is(MuspelheimBlocks.FLAME.get()) || state.is(MuspelheimBlocks.MAGMA.get()))
                world.addParticle(ParticleTypes.FLAME,pos.getX()+.5,pos.getY()+1,pos.getZ()+.5,.02,.09,0);
        }
    }
    private static void distort(Minecraft mc,float tick) {
        if(disabled) return;
        var target=mc.getMainRenderTarget();
        try {
            if(haze==null) {
                haze=new PostChain(mc.getTextureManager(),mc.getResourceManager(),target,id("shaders/post/solar_heat.json"));
                width=height=0;
            }
            if(width!=target.width || height!=target.height) {
                width=target.width; height=target.height;
                haze.resize(width,height);
            }
            haze.setUniform("AshTime",tick*.057f);
            haze.setUniform("Intensity",law+.18f+.69f*Mth.clamp((float)(148-mc.player.getY())/90,0,1));
            haze.process(tick%1);
        } catch(Exception failure) {
            disabled=true;
            com.mojang.logging.LogUtils.getLogger().warn("Ashen Spire heat shimmer unavailable",failure);
        } finally { target.bindWrite(true); RenderSystem.enableDepthTest(); }
    }
    private static void air(RenderLevelStageEvent e) {
        if(!here() || world!=Minecraft.getInstance().level || e.getCamera().getFluidInCamera()!=FogType.NONE) return;
        var mc=Minecraft.getInstance();
        float tick=world.getGameTime()%100000+e.getPartialTick().getGameTimeDeltaPartialTick(false);
        if(e.getStage()==RenderLevelStageEvent.Stage.AFTER_LEVEL) { distort(mc,tick); return; }
        if(e.getStage()!=RenderLevelStageEvent.Stage.AFTER_WEATHER) return;
        Vec3 eye=e.getCamera().getPosition();
        Sculpt s=AIR.clear();
        s.eye=Vec3.ZERO; s.right=new Vec3(e.getCamera().getLeftVector()).scale(-1); s.up=new Vec3(e.getCamera().getUpVector());
        for(int i=0;i<640;i++) {
            double speed=chance(i,6)+.2;
            double x=Mth.positiveModulo(i*42.331+tick*.042*speed-eye.x,78.)-39;
            double z=Mth.positiveModulo(i*16.807-eye.z+Math.sin(i+tick*.02),78.)-39;
            double y=Mth.positiveModulo(i*22.305-tick*.039*speed-eye.y,41.)-20;
            double alpha=Math.max(0,1-(x*x+y*y+z*z)/1500);
            var a=v(x,y,z);
            if(i%5==0) {
                s.line(a,a.add(-.68,-.37,.06),.046,argb(0xffff90,alpha*.84),0xff8521);
                s.orb(a,.135,argb(0xffbc48,alpha));
            } else {
                var dx=s.right.scale(.025+.032*speed);
                s.glow(a,a.add(dx),a.add(dx).add(.02,.05,0),a.add(.02,.05,0),argb(0xeee8db,.67*alpha),argb(0xffefc9,.35*alpha));
            }
        }
        // Persistent, slowly precessing vortices in the open ash fields.
        double cx=144*Math.round((eye.x-39)/144.)+39-eye.x,cz=144*Math.round((eye.z+37)/144.)-37-eye.z;
        if(Math.hypot(cx,cz)<87) for(int n=0;n<7;n++) {
            Vec3 prev=null;
            for(int j=0;j<66;j++) {
                double h=j*1.8,a=h*.15+tick*.022+n*2.4,r=2+h*.108+Math.cos(n*2);
                Vec3 point=v(cx+r*Math.cos(a)+5*Math.sin(h*.042),68+h-eye.y,cz+r*Math.sin(a));
                if(prev!=null) s.line(prev,point,.6+n*.32,argb(0xffc56d,.18),argb(0xff8f30,.11));
                prev=point;
            }
        }
        var stack=RenderSystem.getModelViewStack(); stack.pushMatrix(); stack.identity().mul(e.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();
        var buffers=mc.renderBuffers().bufferSource();
        s.draw(new PoseStack(),buffers,LightTexture.FULL_BRIGHT,0);
        Sculpt.flush(buffers); stack.popMatrix(); RenderSystem.applyModelViewMatrix();
    }
    private static final class FurnaceSky extends DimensionSpecialEffects {
        FurnaceSky() { super(Float.NaN,true,SkyType.NORMAL,false,false); }
        @Override public Vec3 getBrightnessDependentFogColor(Vec3 c,float d) { return c; }
        @Override public boolean isFoggyAt(int x,int z) { return false; }
        @Override public float[] getSunriseColor(float t,float p) { return null; }
        @Override public void adjustLightmapColors(ClientLevel l,float p,float d,float f,float s,int block,int sky,Vector3f c) {
            c.mul(1.07f,.944f,.815f); c.add(law*.18f,law*.2f,law*.21f);
        }
        @Override public boolean renderSky(ClientLevel l,int tick,float partial,Matrix4f view,Camera camera,
                                           Matrix4f proj,boolean foggy,Runnable fog) {
            if(foggy || camera.getFluidInCamera()!=FogType.NONE) return true;
            var stack=RenderSystem.getModelViewStack(); stack.pushMatrix(); stack.identity().mul(view);
            RenderSystem.applyModelViewMatrix();
            RenderSystem.disableCull(); RenderSystem.enableBlend(); RenderSystem.defaultBlendFunc();
            RenderSystem.depthMask(false); RenderSystem.disableDepthTest();
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.setShaderTexture(0,id("textures/environment/ashen_spire.png"));
            var b=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
            for(int j=0;j<32;j++) for(int i=0;i<80;i++) for(int k=0;k<4;k++) {
                float u=(i+(k==1 || k==2?1:0))/80f,v=(j+(k>=2?1:0))/32f;
                double a=u*Math.PI*2,h=(.5-v)*Math.PI,r=40*Math.cos(h);
                b.addVertex((float)(r*Math.sin(a)),(float)(40*Math.sin(h)),(float)(r*Math.cos(a)))
                        .setUv(u+tick*.000031f,v).setColor(0xffffffff);
            }
            BufferUploader.drawWithShader(b.buildOrThrow());
            RenderSystem.setShaderTexture(0,id("textures/environment/solar_corona.png"));
            RenderSystem.texParameter(3553,10241,9729); RenderSystem.texParameter(3553,10240,9729);
            b=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
            for(int k=0;k<4;k++) {
                float u=k==1 || k==2?1:0,v=k>=2?1:0;
                float r=47+(float)Math.sin((tick+partial)*.042)*.28f;
                b.addVertex(-6+(u-.5f)*r,10+(.5f-v)*r,-31).setUv(u,v).setColor(0xffffffff);
            }
            BufferUploader.drawWithShader(b.buildOrThrow());
            if(law>0) {
                RenderSystem.setShader(GameRenderer::getPositionColorShader);
                b=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);
                for(int face=0;face<6;face++) for(int k=0;k<4;k++) {
                    float x=k==1||k==2?20:-20,y=k>=2?20:-20,z=face%2==0?20:-20;
                    b.addVertex(face<2?z:x,face>=2&&face<4?z:face<2?x:y,face>=4?z:y).setColor(argb(0xffffea,law*.93));
                }
                BufferUploader.drawWithShader(b.buildOrThrow());
            }
            RenderSystem.enableDepthTest(); RenderSystem.depthMask(true); RenderSystem.enableCull(); RenderSystem.disableBlend();
            stack.popMatrix(); RenderSystem.applyModelViewMatrix(); fog.run(); return true;
        }
    }
}
