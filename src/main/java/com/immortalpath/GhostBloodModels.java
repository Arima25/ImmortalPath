package com.immortalpath;

import com.immortalpath.GhostBloodEntities.Horror;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import static com.immortalpath.Sculpt.*;
import static com.immortalpath.Sculpt.Grain.*;
import static com.immortalpath.GhostBloodEntities.Kind.*;

/** Jointed bodies in the same material atlas as the ship and Void creatures. */
final class GhostBloodModels extends EntityRenderer<Horror> {
    private static final int INK=0x221923, BLOOD=0x9b1b36, BONE=0xe9d5af, RAW=0xa24c56;
    private final Sculpt s=new Sculpt();

    static void register(IEventBus bus) {
        bus.addListener((EntityRenderersEvent.RegisterRenderers e) -> {
            for (var k:GhostBloodEntities.Kind.values()) e.registerEntityRenderer(k.type.get(),GhostBloodModels::new);
            e.registerBlockEntityRenderer(GhostBloodBlocks.NODE.get(), c -> new Node());
        });
    }

    GhostBloodModels(EntityRendererProvider.Context c) { super(c); shadowRadius=.38f; }
    @Override public ResourceLocation getTextureLocation(Horror h) { return TextureAtlas.LOCATION_BLOCKS; }

    private static void eye(Sculpt s,Vec3 at,Vec3 to,double r,double blink) {
        s.ball(at,r,r*blink,r,10,FLESH,BONE,.02);
        s.bright=true;
        s.ball(at.add(to.scale(.83*r)),.54*r,.54*r*blink,.54*r,8,FLESH,0xd82728,0);
        s.ball(at.add(to.scale(1.25*r)),.22*r,.38*r*blink,.22*r,8,PLAIN,INK,0);
        s.ball(at.add(to.scale(1.43*r)).add(.1*r,.13*r,0),r*.08,r*.08,r*.08,5,PLAIN,0xffedde,0);
        s.bright=false;
    }

    private static class Node implements BlockEntityRenderer<GhostBloodBlocks.Node> {
        private final Sculpt s=new Sculpt();
        @Override public void render(GhostBloodBlocks.Node n,float partial,PoseStack stack,MultiBufferSource buffers,int light,int overlay) {
            var l=n.getLevel();
            if (l==null) return;
            Vec3 center=n.getBlockPos().getCenter();
            var p=l.getNearestPlayer(center.x,center.y,center.z,24,false);
            Vec3 gaze=p==null ? v(0,0,1) : p.getEyePosition(partial).subtract(center).normalize();
            double t=l.getGameTime()+partial+n.getBlockPos().hashCode()%101;
            double blink=1-.78*Math.pow(Math.max(0,Math.sin(t*.054)),120);
            s.clear();
            for (int i=0;i<4;i++) {
                Vec3 dir=v(Math.sin(i*Math.PI/2),0,Math.cos(i*Math.PI/2));
                Vec3 loc=v(.5,.5,.5).add(dir.scale(.38));
                eye(s,loc,dir.add(gaze.scale(.76)).normalize(),.235,blink);
                eye(s,loc.add(.17,-.22,.15),dir.add(gaze.scale(.7)).normalize(),.09,1);
            }
            s.draw(stack,buffers,light,0);
        }
    }

    @Override public void render(Horror h,float yaw,float partial,PoseStack stack,MultiBufferSource buffers,int light) {
        stack.pushPose();
        float turn=-yaw*Mth.DEG_TO_RAD;
        stack.mulPose(Axis.YP.rotation(turn));
        s.clear();
        CrossingShipClient.face(s,entityRenderDispatcher.cameraOrientation(),entityRenderDispatcher.camera.getPosition()
                .subtract(h.getPosition(partial)).yRot(-turn));
        s.right=s.right.yRot(-turn);
        s.up=s.up.yRot(-turn);
        double t=h.tickCount+partial;
        boolean tense=h.winding();
        switch (h.kind) {
            case TENTACLE -> tentacle(t,tense);
            case MAW_BEAST, CENTIPEDE -> crawler(t,h.kind==CENTIPEDE,tense);
            default -> robe(h,t,stack);
        }
        if (tense) s.orb(v(0,h.getBbHeight()*.82,.3),.27,argb(h.kind==WARDEN ? 0xef193d : BONE,.77));
        if (h.hurtTime>0) s.orb(v(0,h.getBbHeight()*.6,0),.56,argb(0xff3232,.5));
        s.draw(stack,buffers,light,0);
        stack.popPose();
        super.render(h,yaw,partial,stack,buffers,light);
    }

    private void tentacle(double t,boolean wind) {
        Vec3[] path=new Vec3[14];
        double[] thick=new double[14];
        for (int i=0;i<14;i++) {
            double f=i/13.,a=f*5+t*.13;
            path[i]=v(.32*Math.sin(a)*f,f*3.2-.4*f*f,.45*Math.cos(a)*f+(wind ? f*f*2 : 0));
            thick[i]=.46-.34*f+.04*Math.sin(a*3);
            if (i%2==1) s.ball(path[i].add(0,0,thick[i]),.12,.1,.05,7,FLESH,0xea7b73,.12);
        }
        s.tube(path,thick,10,FLESH,BLOOD,.28);
        eye(s,path[12],v(0,0,1),.16,1);
    }

    private void crawler(double t,boolean small,boolean open) {
        int count=small ? 9 : 4;
        double size=small ? .15 : .34;
        Vec3 head=Vec3.ZERO;
        for (int i=0;i<count;i++) {
            double w=t*.5-i*.85;
            Vec3 at=v(Math.sin(w)*.08,(small ? .2 : .63)+.05*Math.sin(w),(.5-i/(count-1.))*(small ? 1.35 : 1.5));
            if (i==0) head=at;
            s.ball(at,size,size*.86,size*1.2,8,FLESH,small ? BONE : 0x612b3a,.24);
            for (int side:new int[]{-1,1}) {
                Vec3 knee=at.add(side*size*1.55,size*.26,0);
                s.rod(at,knee,size*.28,FLESH,small ? RAW : BONE);
                s.spike(knee,v(knee.x+side*.085,Math.max(0,Math.sin(w)*side*.16),knee.z+.17*Math.cos(w)),size*.32,5,FLESH,INK);
                if (!small) s.spike(at.add(.2*side,0,0),at.add(.35*side,.57,-.2),.08,6,FLESH,BONE);
            }
        }
        double mouth=size*(open ? 1.28 : .69);
        s.ball(head.add(0,0,size),size,mouth,.12,10,FLESH,INK,.02);
        for (int j=0;j<16;j++) {
            double a=j*Math.PI/8;
            Vec3 base=head.add(size*.9*Math.sin(a),mouth*.92*Math.cos(a),size+.08);
            s.spike(base,base.lerp(head.add(0,0,size+.15),.47),size*.15,5,FLESH,BONE);
        }
    }

    private void robe(Horror h,double time,PoseStack stack) {
        boolean tall=h.kind==WARDEN, curled=h.kind==STALKER && !h.revealed(), grin=h.revealed();
        if (tall) stack.scale(1.28f,1.48f,1.28f);
        if (curled) { stack.translate(0,.25,-.7); stack.mulPose(Axis.XP.rotationDegrees(87)); }
        int robe=switch(h.kind) {
            case MONK -> grin ? BLOOD : 0xc9bca0;
            case PILGRIM -> 0x75635f;
            case MADMAN -> 0x453453;
            case ASCETIC, STALKER -> 0x831832;
            default -> INK;
        };
        double lean=grin ? .29 : .12;
        double step=Math.sin(time*.48)*Math.min(.35,h.getDeltaMovement().horizontalDistance()*2);
        double lift=h.winding() ? .68 : h.getAttackAnim(0)*.4;
        s.tube(new Vec3[]{v(0,.22,0),v(0,.89,0),v(-.05,1.38,lean*.5),v(.06,1.48,lean)},
                new double[]{.39,.2,.31,.14},9,SILK,robe,.23);
        s.rod(v(0,.9,0),v(0,.98,0),.27,SILK,INK);
        for (int i:new int[]{-1,1}) {
            s.rod(v(i*.14,.58,0),v(i*.16,.03,i*step),.085,SILK,INK);
            Vec3 hand=v(i*.39,.76+lift,.25+lift*.56-i*step*.4);
            s.tube(new Vec3[]{v(i*.24,1.33,0),v(i*.37,1.03+lift*.43,0),hand},new double[]{.16,.12,.095},7,SILK,robe,.12);
            s.ball(hand,.073,.13,.09,6,FLESH,BONE,0);
            if (i==1 && h.kind==ASCETIC) {
                Vec3 tip=hand.add(.18,.49+lift,.62);
                s.spike(hand,tip,.092,6,FLESH,BONE);
                for (int k=1;k<=5;k++) {
                    Vec3 tooth=hand.lerp(tip,k*.13);
                    s.spike(tooth,tooth.add(.08,.14,0),.052,5,FLESH,BONE);
                }
            }
            if (i==-1 && tall) {
                s.tube(new Vec3[]{hand,hand.add(0,-.16,0),hand.add(0,-.42,0)},new double[]{.05,.18,.24},9,BRONZE,0xbc7543,.05);
                s.ball(hand.add(0,-.44,0),.08,.1,.08,6,IRON,INK,0);
            }
        }
        Vec3 head=v(.06,1.64+.03*Math.sin(time*.17),lean);
        s.ball(head,.225,.277,.218,10,FLESH,0xb99e92,.08);
        for (int i=0;i<3;i++) s.rod(head.add(0,i*.082-.01,0),head.add(0,i*.082+.056,0),.238-i*.016,SILK,i==0 ? INK : BONE);
        for (int side:new int[]{-1,1}) s.ball(head.add(.094*side,.026,.214),.037,.014,.016,5,PLAIN,grin ? 0xff1431 : BONE,0);
        s.ball(head.add(0,-.105,.19),grin ? .21 : .06,grin ? .088 : .017,.035,8,FLESH,INK,0);
        if (grin) for (int j=-3;j<=3;j++) s.spike(head.add(j*.046,-.05,.22),head.add(j*.044,-.135,.23),.023,4,FLESH,BONE);
        if (tall) for (int i=0;i<6;i++) {
            double a=time*.064+i*Math.PI/3;
            eye(s,head.add(.51*Math.cos(a),.24*Math.sin(a)+.14,.43*Math.sin(a)),v(0,0,1),.112,1);
        }
    }
}
