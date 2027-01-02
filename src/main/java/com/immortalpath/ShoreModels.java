package com.immortalpath;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import static com.immortalpath.Sculpt.*;
import static com.immortalpath.Sculpt.Grain.*;
import static com.immortalpath.PaleLotusEntities.Kind.*;

final class ShoreModels<T extends Mob> extends EntityRenderer<T> {
    final Sculpt s=new Sculpt();
    ShoreModels(EntityRendererProvider.Context context){super(context);shadowRadius=.65f;}
    @Override public ResourceLocation getTextureLocation(T e){return TextureAtlas.LOCATION_BLOCKS;}
    @Override public void render(T e,float yaw,float partial,PoseStack stack,MultiBufferSource buffers,int light){
        stack.pushPose();
        float turn=-yaw*Mth.DEG_TO_RAD;
        stack.mulPose(Axis.YP.rotation(turn));
        s.clear();
        CrossingShipClient.face(s,entityRenderDispatcher.cameraOrientation(),entityRenderDispatcher.camera.getPosition()
                .subtract(e.getPosition(partial)).yRot(-turn));
        s.right=s.right.yRot(-turn);s.up=s.up.yRot(-turn);
        double t=e.tickCount+partial;
        var k=e instanceof PaleLotusEntities.Spirit m?m.kind:null;
        int charge=e instanceof PaleLotusEntities.Spirit m?m.getEntityData().get(PaleLotusEntities.Spirit.INTENT):
                ((StarGraveEntities.Devourer)e).stance()==VoidCreatures.Lifeform.GATHER?1:0;
        int hue=k==LIN||k==SENTINEL?0xc8ffea:k==PUPPET?0xd6b275:k==WISP?0xffc1e7:0xbdaaff;
        if(k==LEVIATHAN || k==null){
            for(int i=0;i<15;i++){
                var a=v(Math.sin(i*.38+t*.045)*i*.105,2+.24*Math.sin(i*.4+t*.05),3-i*.91);
                double r=2.15-i*.126;
                if(k==null) s.ball(a,r,r*.69,1.25,8,ROCK,0x352a4c,.12);
                else s.orb(a,r*1.6,0x686e9dde);
                for(int j:new int[]{-1,1}){
                    s.spike(a,a.add(j*r*(i==3?3:1.2),r*.63,-1.2),.42,5,IRON,k==null?0x766790:0x83adb9);
                    s.orb(a.add(j*r,0,.3),.49,0xffd8eeff);
                }
            }
        } else if(k==WISP || k==WRAITH){
            for(int n=k==WISP?-1:0;n<=(k==WISP?1:0);n++){
                var a=v(3*n,.55+.23*Math.sin(t*.04+n),n*Math.cos(t*.03));
                s.orb(a,.8,n==0?0xfffff5eb:0x8effd0e8);
                for(int j=0;j<7;j++){
                    double u=j*.898+t*.04;
                    var tip=a.add(Math.sin(u)*.64,.25+Math.cos(u)*.4,Math.cos(u)*.5);
                    if(n==0)s.spike(tip,tip.add(.1,k==WISP?.3:1,0),.16,4,IRON,hue);
                    else s.orb(tip,.23,0xbaffddee);
                    if(k==WRAITH) s.bolt(a,tip,5,.13,.06,0xffe8dfff,j+e.tickCount/4);
                }
            }
        } else if(k==SENTINEL){
            s.ball(v(0,1.25,0),.85,.78,1.48,9,ROCK,0x55a196,.05);
            s.ball(v(0,1.8,1.1),.67,.64,.66,8,IRON,hue,.05);
            s.spike(v(0,2,1.5),v(0,3.2,2.2),.23,6,BRONZE,0xecc567);
            for(int j:new int[]{-1,1}){
                s.orb(v(j*.39,1.92,1.61),.23,0xffffc263);
                for(int z:new int[]{-1,1})s.rod(v(j*.55,1.2,z*.85),v(j*.6,.05,z*.97),.21,IRON,hue);
            }
        } else {
            float scale=e.getBbHeight()/2;
            stack.scale(scale,scale,scale);
            int coat=k==LIN?0x418d91:k==PUPPET?0x6d948e:k==ECHO?0x576084:0x302440;
            s.box(v(-.32,.63,-.2),v(.32,1.5,.2),SILK,coat);
            s.box(v(-.23,1.51,-.23),v(.23,1.98,.23),IRON,hue);
            s.box(v(-.25,1.62,.23),v(.25,1.76,.25),IRON,0x30263a);
            for(int j:new int[]{-1,1}){
                s.rod(v(j*.17,.84,0),v(j*.2,.05,.1*j*Math.sin(t*.1)),.15,IRON,coat);
                s.rod(v(j*.31,1.41,0),v(j*.48,1,.29),.13,IRON,hue);
                s.spike(v(j*.29,1.37,0),v(j*.63,k==SOVEREIGN?2.22:1.59,-.23),.2,5,BRONZE,hue);
                s.orb(v(j*.1,1.71,.26),.086,0xfff3d6ff);
            }
            if(k==LIN) s.spike(v(0,2.12,0),v(0,.16,0),.54,12,SILK,coat);
            else {
                var tip=charge>0?v(.66,2.8,.82):v(.6,.5,1.85);
                s.rod(v(.49,1,.29),tip,.075,IRON,hue);
                s.line(v(.49,1,.29),tip,.15,0xffdecfff,0x88c5aeff);
            }
        }
        if(charge>0){
            s.orb(v(0,1.5,.4),1.2,0xcefff9dc);
            s.line(v(0,1,.45),v(0,1,18),.14,k==SOVEREIGN?0xffff4242:0xffffffff,0x48ffdfef);
        }
        s.draw(stack,buffers,Math.max(light,0x900090),0);
        stack.popPose();
        super.render(e,yaw,partial,stack,buffers,light);
    }
}
