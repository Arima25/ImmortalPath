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


import static com.immortalpath.PaleLotusEntities.*;

final class PaleLotusClient {
    private static ResourceLocation id(String s){return ResourceLocation.fromNamespaceAndPath("immortalpath",s);}
    private static final Sculpt AIR=new Sculpt();
    static void register(IEventBus bus){
        bus.addListener((RegisterDimensionSpecialEffectsEvent e)->{
            e.register(PaleLotusDimension.LEVEL.location(),new DomeSky(true));
            e.register(StarGraveDimension.LEVEL.location(),new DomeSky(false));
        });
        bus.addListener((RegisterClientExtensionsEvent e)->e.registerFluidType(new IClientFluidTypeExtensions(){
            @Override public ResourceLocation getStillTexture(){return id("block/mirror_pool_water");}
            @Override public ResourceLocation getFlowingTexture(){return getStillTexture();}
        },PaleLotusBlocks.TYPE.get()));
        bus.addListener((EntityRenderersEvent.RegisterRenderers e)->{
            for(var k:Kind.values()) e.registerEntityRenderer(k.type.get(),ShoreModels::new);
            e.registerEntityRenderer(StarGraveEntities.DEVOURER.get(),ShoreModels::new);
        });
        NeoForge.EVENT_BUS.addListener(PaleLotusClient::air);
        NeoForge.EVENT_BUS.addListener((ViewportEvent.RenderFog e)->{
            var mc=Minecraft.getInstance();
            if(mc.level!=null && mc.player!=null && mc.level.dimension()==PaleLotusDimension.LEVEL &&
                    e.getType()==FogType.WATER && SeaDomainGenerator.deep(mc.player.blockPosition())){
                e.setNearPlaneDistance(4);e.setFarPlaneDistance(68);e.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener((ViewportEvent.ComputeFogColor e)->{
            var mc=Minecraft.getInstance();
            if(mc.level==null || mc.player==null) return;
            if(mc.level.dimension()==PaleLotusDimension.LEVEL){
                boolean deep=SeaDomainGenerator.deep(mc.player.blockPosition());
                e.setRed(deep?.075f:.67f);e.setGreen(deep?.085f:.89f);e.setBlue(deep?.24f:1);
            }
        });
        StarGraveClient.register(bus);
    }
    // Reflect each roof about the sea plane, then intersect the eye ray with that plane.
    // Rows stay registered to their pagoda while the viewer moves. No second scene render.
    static void reflections(Sculpt s,Vec3 eye,float t) {
        if(eye.y<=91 || eye.y>152) return;
        var b=SeaDomainGenerator.at((int)eye.x,(int)eye.z);
        int span=b.radius()>140?104:55;
        for(int i=-1;i<=1;i++) for(int j=-1;j<=1;j++){
            double cx=b.x()+i*span+.5,cz=b.z()+j*span+.5;
            if(Math.hypot(i*span,j*span)+19>b.radius()) continue;
            var dir=v(cx-eye.x,0,cz-eye.z);
            if(dir.length()<21 || dir.length()>112) continue;
            var side=v(-dir.z,0,dir.x).normalize();
            double rise=eye.y-90.91;
            for(int row=0;row<40;row++){
                double h=9+row*.56;
                double f=rise/(rise+h);
                var center=dir.scale(f).add(side.scale(.18*Math.sin(t*.026+row*2))).add(0,-rise,0);
                double width=(h<10 || h>=15 && h<18 || h>=24 && h<27?9:5)*f;
                var a=side.scale(width);
                var shift=dir.scale(-.55*f/(rise+h));
                s.gloom(center.subtract(a),center.add(a),center.add(a).add(shift),center.subtract(a).add(shift),
                        argb(0x154565,.21),argb(0x326379,.07));
            }
        }
    }
    private static void air(RenderLevelStageEvent e){
        var mc=Minecraft.getInstance();
        if(mc.level==null || mc.player==null || e.getStage()!=RenderLevelStageEvent.Stage.AFTER_WEATHER) return;
        boolean sea=mc.level.dimension()==PaleLotusDimension.LEVEL;
        if(!sea && mc.level.dimension()!=StarGraveDimension.LEVEL) return;
        float tick=mc.level.getGameTime()%100000+e.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 eye=e.getCamera().getPosition();
        Sculpt s=AIR.clear();
        s.eye=Vec3.ZERO;s.right=new Vec3(e.getCamera().getLeftVector()).scale(-1);s.up=new Vec3(e.getCamera().getUpVector());
        if(!sea) StarGraveClient.debris(s,mc,tick,eye);
        else if(SeaDomainGenerator.deep(mc.player.blockPosition())){
            for(int i=0;i<56;i++){
                var a=v((chance(i,3)-.5)*43,Math.sin(i*.27+tick*.008)*16,(chance(i,5)-.5)*43);
                var b=a.add(3,2,1);var c=a.add(-1,6,2);
                s.glow(a,b,b.add(c.subtract(a)),c,0x435c62b4,0x099dcfff);
                s.line(a,b,.055,0xbbacdbff,0x118b95eb);
            }
        } else {
            for(int i=0;i<200;i++){
                var a=v(Mth.positiveModulo(i*4.19-eye.x+.012*tick,38.)-19,
                        Mth.positiveModulo(i*14.19-eye.y-.018*tick,20.)-10,
                        Mth.positiveModulo(i*22.14-eye.z+Math.sin(tick*.024+i),38.)-19);
                s.line(a,a.add(.08,.04,.03),.058,0xffffafcb,0xfff7eeff);
            }
            reflections(s,eye,tick);
            // Ripples are reflected about the horizontal surface, in camera space.
            if(eye.y>90 && eye.y<125) for(int i=0;i<120;i++){
                double dx=chance(i,1)*68-34,dz=chance(i,3)*68-34;
                var a=v(dx,90.9-eye.y+.02*Math.sin(tick*.02+i),dz);
                s.line(a,a.add(.2+chance(i,2),0,.06),.08,argb(0xfffaff,.45+.37*Math.sin(i+tick*.055)),0x11a5f6ff);
            }
        }
        var stack=RenderSystem.getModelViewStack(); stack.pushMatrix(); stack.identity().mul(e.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();
        var buffers=mc.renderBuffers().bufferSource();
        s.draw(new PoseStack(),buffers,LightTexture.FULL_BRIGHT,0);
        Sculpt.flush(buffers); stack.popMatrix(); RenderSystem.applyModelViewMatrix();
    }
    private static final class DomeSky extends DimensionSpecialEffects {
        final boolean sea;
        DomeSky(boolean sea){ super(Float.NaN,true,SkyType.NORMAL,false,false);this.sea=sea; }
        @Override public Vec3 getBrightnessDependentFogColor(Vec3 c,float d){return c;}
        @Override public boolean isFoggyAt(int x,int z){return false;}
        @Override public float[] getSunriseColor(float t,float p){return null;}
                @Override public boolean renderSky(ClientLevel l,int tick,float partial,Matrix4f view,Camera camera,
                                           Matrix4f proj,boolean foggy,Runnable fog) {
            if(foggy || camera.getFluidInCamera()!=FogType.NONE) return true;
            var stack=RenderSystem.getModelViewStack(); stack.pushMatrix(); stack.identity().mul(view);
            RenderSystem.applyModelViewMatrix();
            RenderSystem.disableCull(); RenderSystem.enableBlend(); RenderSystem.defaultBlendFunc();
            RenderSystem.depthMask(false); RenderSystem.disableDepthTest();
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.setShaderTexture(0,id("textures/environment/"+(sea?"pale_lotus":"star_grave")+".png"));
            var b=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
            for(int j=0;j<32;j++) for(int i=0;i<80;i++) for(int k=0;k<4;k++) {
                float u=(i+(k==1 || k==2?1:0))/80f,v=(j+(k>=2?1:0))/32f;
                double a=u*Math.PI*2,h=(.5-v)*Math.PI,r=40*Math.cos(h);
                b.addVertex((float)(r*Math.sin(a)),(float)(40*Math.sin(h)),(float)(r*Math.cos(a)))
                        .setUv(u+tick*.000031f,sea?v+.004f*(float)Math.sin(u*37.699+tick*.028+v*24):v).setColor(0xffffffff);
            }
            BufferUploader.drawWithShader(b.buildOrThrow());
            RenderSystem.enableDepthTest(); RenderSystem.depthMask(true); RenderSystem.enableCull(); RenderSystem.disableBlend();
            stack.popMatrix(); RenderSystem.applyModelViewMatrix(); fog.run(); return true;
        }

    }
}
