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
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.client.extensions.common.*;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.*;
import java.lang.Math;
import static com.immortalpath.Sculpt.*;
import static com.immortalpath.BeastStarDimension.*;

final class BeastStarClient {
    private static final Sculpt AIR=new Sculpt();
    private static int flash;
    private static boolean pressure;
    private static ClientLevel world;
    private static ResourceLocation id(String name) { return ResourceLocation.fromNamespaceAndPath("immortalpath",name); }
    private static boolean here() {
        var p=Minecraft.getInstance().player;
        return p!=null && BeastStarQualification.here(p);
    }
    private static float canopy(double y) { return Mth.clamp((float)(y-70)/103,0,1); }
    static void register(IEventBus bus) {
        bus.addListener((RegisterDimensionSpecialEffectsEvent e)->e.register(RealmFork.Shore.BEAST_STAR.level.location(),new Sky()));
        bus.addListener((RegisterGuiLayersEvent e)->e.registerAboveAll(id("star_pressure"),(g,d)->edge(g)));
        bus.addListener((RegisterClientExtensionsEvent e)->e.registerFluidType(new IClientFluidTypeExtensions(){
            @Override public ResourceLocation getStillTexture(){ return id("block/primal_mineral_spring_fluid"); }
            @Override public ResourceLocation getFlowingTexture(){ return getStillTexture(); }
        },BeastStarBlocks.TYPE.get()));
        bus.addListener((EntityRenderersEvent.RegisterRenderers e)->{
            for(var k:BeastStarEntities.Kind.values()) e.registerEntityRenderer(k.type.get(),BeastStarModels::new);
        });
        NeoForge.EVENT_BUS.addListener(BeastStarClient::tick);
        NeoForge.EVENT_BUS.addListener(BeastStarClient::wind);
        NeoForge.EVENT_BUS.addListener((ViewportEvent.RenderFog e)->{
            if(!here() || e.getType()!=FogType.NONE || e.getMode()!=FogRenderer.FogMode.FOG_TERRAIN) return;
            var p=Minecraft.getInstance().player;
            if(p.hasEffect(MobEffects.BLINDNESS) || p.hasEffect(MobEffects.DARKNESS)) return;
            float height=canopy(e.getCamera().getPosition().y);
            e.setNearPlaneDistance(3+height*19);
            e.setFarPlaneDistance(Math.min(e.getFarPlaneDistance(),58+height*130));
            e.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((ViewportEvent.ComputeFogColor e)->{
            if(!here() || e.getCamera().getFluidInCamera()!=FogType.NONE) return;
            float d=Minecraft.getInstance().level.getSkyDarken(1);
            float h=canopy(e.getCamera().getPosition().y);
            e.setRed(.055f+d*(.31f+.62f*h));
            e.setGreen(.125f+d*(.41f+.18f*h));
            e.setBlue(.16f+d*(.20f+.025f*h));
        });
    }

    private static void tick(ClientTickEvent.Post e) {
        var mc=Minecraft.getInstance();
        if(world!=mc.level) { world=mc.level; pressure=false; flash=0; }
        if(!here() || mc.isPaused()) return;
        var p=mc.player;
        if(flash>0) flash--;
        if(p.tickCount%5==0) {
            int reach=Network.client==null?0:SpiritualSense.reach(Network.client.data());
            boolean near=reach>0 && !world.getEntitiesOfClass(BeastStarEntities.Beast.class,p.getBoundingBox().inflate(reach),
                    b->b.kind.apex() && b.isAlive() && b.distanceToSqr(p)<reach*reach).isEmpty();
            if(near && !pressure) {
                flash=48;
                p.playSound(ImmortalSounds.STAR_DOMAIN.get(),1,.92f);
                p.displayClientMessage(Component.translatable("star.immortalpath.pressure").withColor(0xff5d34),true);
            }
            pressure=near;
        }
        if(pressure) SpiritualSenseClient.putOut();
        if(p.tickCount%100==0 && zone(p.getBlockX(),p.getBlockZ())==Zone.RIDGES) {
            BlockPos.betweenClosedStream(p.blockPosition().offset(-7,-5,-7),p.blockPosition().offset(7,5,7))
                .filter(at->world.getBlockState(at).is(BeastStarBlocks.GEM.get())).findFirst()
                .ifPresent(at->world.playLocalSound(at,ImmortalSounds.STAR_CRYSTAL.get(),net.minecraft.sounds.SoundSource.BLOCKS,.52f,1,false));
        }
        var r=p.getRandom();
        for(int i=0;i<12;i++) {
            var at=p.blockPosition().offset(r.nextInt(17)-8,r.nextInt(9)-5,r.nextInt(17)-8);
            if(world.getBlockState(at).is(BeastStarBlocks.SPRING.get()) && world.isEmptyBlock(at.above()))
                world.addParticle(ParticleTypes.CLOUD,at.getX()+.5,at.getY()+1,at.getZ()+.5,0,.045,0);
        }
    }
    private static void edge(GuiGraphics g) {
        if(!here() || flash==0 || Minecraft.getInstance().options.hideGui) return;
        int w=g.guiWidth(),h=g.guiHeight();
        for(int j=0;j<24;j++) {
            int color=argb(j<3?0xff9c38:0xc6130a,(1-j/24.)*flash/64.*(.74+.26*Math.cos(flash*.42)));
            g.fill(j,j,w-j,j+1,color);
            g.fill(j,h-j-1,w-j,h-j,color);
            g.fill(j,j+1,j+1,h-j-1,color);
            g.fill(w-j-1,j+1,w-j,h-j-1,color);
        }
    }
    private static void wind(RenderLevelStageEvent e) {
        if(!here() || world!=Minecraft.getInstance().level || e.getStage()!=RenderLevelStageEvent.Stage.AFTER_WEATHER || e.getCamera().getFluidInCamera()!=FogType.NONE) return;
        var mc=Minecraft.getInstance();
        var eye=e.getCamera().getPosition();
        double t=world.getGameTime()+e.getPartialTick().getGameTimeDeltaPartialTick(false);
        double day=world.getSkyDarken(1);
        Sculpt s=AIR.clear();
        s.eye=Vec3.ZERO;
        s.right=new Vec3(e.getCamera().getLeftVector()).scale(-1);
        s.up=new Vec3(e.getCamera().getUpVector());
        for(int i=0;i<380;i++) {
            double x=Mth.positiveModulo(i*28.519-eye.x,64.)-32;
            double z=Mth.positiveModulo(i*16.118-eye.z,64.)-32;
            Wind w=BeastStarDimension.wind(Mth.floor(x+eye.x),Mth.floor(z+eye.z));
            double y=Mth.positiveModulo(i*4.291-eye.y+t*(w==Wind.UPDRAFT?.23:.018),38.)-19;
            double fade=Math.max(0,1-(x*x+y*y+z*z)/1024);
            if(w==Wind.UPDRAFT) {
                var a=v(x,y,z);
                s.line(a,a.add(0,5,0),.13,argb(0xffbe37,fade*.82),0xffc947);
                s.orb(a,.26,argb(0xffeab1,fade));
            } else if(w==Wind.HEAVY) {
                var a=v(x+Math.sin(t*.1+i)*.6,y,z+Math.sin(t*.1+i)*2);
                s.line(a,a.add(-1,.08,3),.078,argb(0xffc643,.76*fade),0xffa735);
            } else {
                Vec3 a=v(x+Math.sin(i+.03*t),y,z+Math.cos(i+.02*t));
                s.orb(a,.045+.09*chance(i,2),argb(day>.5?0xffdf8e:0x4bffbc,fade*(.8-.43*day)));
            }
        }
        // Shafts have stationary world-space origins. Depth testing cuts them against roots and platforms.
        if(eye.y<157 && day>.45) for(int i=0;i<22;i++) {
            double x=Mth.positiveModulo(i*38.83-eye.x,90.)-45;
            double z=Mth.positiveModulo(i*17.67-eye.z,90.)-45;
            double fade=Math.max(0,1-(x*x+z*z)/1950);
            Vec3 a=v(x,55-eye.y,z),b=a.add(-22,90,-12);
            for(int j=1;j<=3;j++) {
                var r=s.right.scale(j*.93);
                s.glow(a.subtract(r),a.add(r),b.add(r.scale(.47)),b.subtract(r.scale(.47)),
                        argb(0xffd461,.04*fade),argb(0xffdc82,.125*fade));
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

    private static final class Sky extends DimensionSpecialEffects {
        Sky() { super(Float.NaN,true,SkyType.NORMAL,false,false); }
        @Override public Vec3 getBrightnessDependentFogColor(Vec3 c,float d) { return c; }
        @Override public boolean isFoggyAt(int x,int z) { return false; }
        @Override public float[] getSunriseColor(float t,float p) { return null; }
        @Override public void adjustLightmapColors(ClientLevel l,float p,float d,float f,float s,int block,int sky,Vector3f c) {
            c.mul(1f,.95f,.81f+.17f*(1-l.getSkyDarken(p)));
        }
        private static void point(BufferBuilder b,double a,double h,int color) {
            double r=40*Math.cos(h);
            b.addVertex((float)(Math.sin(a)*r),(float)(40*Math.sin(h)),(float)(Math.cos(a)*r)).setColor(color);
        }
        private static void strip(BufferBuilder b,double a,double end,double h,double h2,double width,int c,int to) {
            point(b,a,h-width,c); point(b,a,h+width,c);
            point(b,end,h2+width,to); point(b,end,h2-width,to);
        }
        @Override public boolean renderSky(ClientLevel l,int tick,float partial,Matrix4f view,Camera camera,
                                           Matrix4f proj,boolean foggy,Runnable fog) {
            if(foggy || camera.getFluidInCamera()!=FogType.NONE) return true;
            var stack=RenderSystem.getModelViewStack();
            stack.pushMatrix(); stack.identity().mul(view);
            RenderSystem.applyModelViewMatrix();
            RenderSystem.disableCull(); RenderSystem.enableBlend(); RenderSystem.defaultBlendFunc();
            RenderSystem.depthMask(false); RenderSystem.disableDepthTest();
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            var b=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);
            double t=tick+partial;
            float day=Mth.clamp((l.getSkyDarken(partial)-.2f)*1.25f,0,1);
            int low=net.minecraft.util.FastColor.ARGB32.lerp(day,0xff235358,0xffffd897);
            int high=net.minecraft.util.FastColor.ARGB32.lerp(day,0xff061527,0xffad541f);
            for(int i=0;i<96;i++) {
                double a=i*Math.PI/48,end=(i+1)*Math.PI/48;
                for(int j=-1;j<12;j++) {
                    double y=j<0?-Math.PI/2:j*Math.PI/24,top=(j+1)*Math.PI/24;
                    int base=net.minecraft.util.FastColor.ARGB32.lerp((float)Math.max(0,Math.sin(y)),low,high);
                    int cap=net.minecraft.util.FastColor.ARGB32.lerp((float)Math.sin(top),low,high);
                    point(b,a,y,base); point(b,end,y,base); point(b,end,top,cap); point(b,a,top,cap);
                }
            }
            double sun=l.getSunAngle(partial);
            for(int k=50;k>0;k--) {
                double r=.26*k/50.;
                for(int i=0;i<40;i++) {
                    double a=i*Math.PI/20, end=a+Math.PI/20;
                    int col=argb(0xfff3be,day*(k<10?.95:.026));
                    point(b,2.6+sun,.36,col);point(b,2.6+sun+r*Math.cos(a),.36+r*Math.sin(a),col);
                    point(b,2.6+sun+r*Math.cos(end),.36+r*Math.sin(end),col);point(b,2.6+sun,.36,col);
                }
            }
            for(int i=0;i<1200;i++) {
                double a=6.283*chance(i,1),y=1.48*chance(i,4);
                int color=argb(0xfff4cd,(.66-day*.48)*(.8+.2*Math.sin(i+t*.095)));
                strip(b,a,a+.0035,y,y,.0018,color,color);
            }
            for(int j=0;j<12;j++) for(int i=0;i<144;i++) {
                double a=i*Math.PI/72,end=(i+1)*Math.PI/72;
                double off=j/4*2.1+t*.00038, h=.6+j%4*.011;
                double y=h+.37*Math.cos(a+off),y2=h+.37*Math.cos(end+off);
                double alpha=(.34+.28*Math.sin(a*3+j+t*.004))/(1+j%4);
                strip(b,a,end,y,y2,.0019,argb(0xffffe6,alpha),argb(0xffebae,alpha));
                if(j%4==0) strip(b,a,end,y,y2,.025,argb(0xffda74,.08),argb(0xffda74,.08));
            }
            if(day<.5) for(int j=0;j<7;j++) {
                double q=Mth.positiveModulo(t+97*j,205.)/205;
                double a=j*2.4+q*2,h=1.22-q*1.3;
                strip(b,a,a-.42,h,h+.26,.004,argb(0xffcc53,Math.sin(q*Math.PI)),0xefa038);
                strip(b,a,a-.03,h,h+.02,.008,0xfffffcac,0xffffbf25);
            }
            BufferUploader.drawWithShader(b.buildOrThrow());
            RenderSystem.enableDepthTest(); RenderSystem.depthMask(true); RenderSystem.enableCull();
            RenderSystem.disableBlend(); stack.popMatrix(); RenderSystem.applyModelViewMatrix(); fog.run();
            return true;
        }
    }
}
