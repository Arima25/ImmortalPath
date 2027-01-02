package com.immortalpath;

import com.immortalpath.BeastStarEntities.Beast;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import static com.immortalpath.Sculpt.*;
import static com.immortalpath.Sculpt.Grain.*;
import static com.immortalpath.BeastStarEntities.Kind.*;

final class BeastStarModels extends EntityRenderer<Beast> {
    private final Sculpt s=new Sculpt();
    private static final int BRASS=0xb57836, GOLD=0xffbb30, INK=0x192827, IVORY=0xffe6ab, EMERALD=0x34885b;
    BeastStarModels(EntityRendererProvider.Context context) { super(context); shadowRadius=.84f; }
    @Override public ResourceLocation getTextureLocation(Beast b) { return TextureAtlas.LOCATION_BLOCKS; }
    @Override public void render(Beast b,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        pose.pushPose();
        float angle=-yaw*Mth.DEG_TO_RAD;
        pose.mulPose(Axis.YP.rotation(angle));
        s.clear();
        CrossingShipClient.face(s,entityRenderDispatcher.cameraOrientation(),entityRenderDispatcher.camera.getPosition()
                .subtract(b.getPosition(partial)).yRot(-angle));
        s.right=s.right.yRot(-angle); s.up=s.up.yRot(-angle);
        double t=b.tickCount+partial;
        byte state=b.getEntityData().get(Beast.POSE);
        boolean wind=state==1;
        float scale=b.getScale()*(b.kind==KING?1.46f:1);
        pose.scale(scale,scale,scale);
        if(state==3) pose.scale(1,.68f,1);
        else if(state==4) pose.scale(1.15f,.57f,1.15f);
        else if(wind) pose.scale(1,.91f,1.06f);
        else if(state==2 && b.kind==DRAKE) {
            pose.translate(0,.68,0); pose.mulPose(Axis.ZP.rotation((float)t*.52f)); pose.translate(0,-.68,0);
        }
        double stride=Math.sin(t*.52)*Math.min(1,b.getDeltaMovement().horizontalDistance()*6);
        switch(b.kind) {
            case HAWK -> hawk(t,wind,state==2);
            case MANTIS,BEETLE -> insect(t,b.kind==MANTIS,wind,state==4);
            case TYRANT -> tyrant(t,wind,b.enraged());
            default -> quadruped(b,stride,wind,t);
        }
        if(wind || b.hurtTime>0) s.orb(v(0,b.getBbHeight()*.68/scale,.65),.61,argb(wind && b.blockable()?0xffe497:0xe43118,.74));
        s.draw(pose,buffers,light,0);
        pose.popPose();
        super.render(b,yaw,partial,pose,buffers,light);
    }

    private void eyes(double x,double y,double z,int color) {
        for(int side:new int[]{-1,1}) {
            Vec3 eye=v(side*x,y,z);
            s.bright=true;
            s.ball(eye,.078,.047,.068,6,PLAIN,color,0);
            s.bright=false;
            s.orb(eye,.15,argb(color,.64));
        }
    }
    private void quadruped(Beast b,double stride,boolean wind,double t) {
        boolean cat=b.kind==CAT,boar=b.kind==BOAR,drake=b.kind==DRAKE,king=b.kind==KING;
        boolean stag=king || b.kind==STAG;
        int fur=cat?0x124736:boar?0x593e2e:drake?0x42583d:king?0x303441:0x954b27;
        double y=(drake?.6:stag?1.59:cat?.89:1.07)+(wind?-.13:.035*Math.sin(t*.11));
        double width=cat?.46:stag?.54:.82;
        s.ball(v(0,y,0),width,width*.86,drake?1.69:1.15,12,FLESH,fur,.07);
        double head=y+(stag?.93:boar?-.16:.1),z=drake?1.48:1.06;
        s.rod(v(0,y,.63),v(0,head,z),stag?.32:width*.72,FLESH,fur);
        s.ball(v(0,head,z),width*.68,width*.65,.52,10,FLESH,fur,.08);
        double nose=drake?2.13:1.44;
        s.ball(v(0,head-.145,nose),width*.54,.19,drake?.77:.29,8,FLESH,drake?fur:INK,.08);
        eyes(width*.46,head+.053,z+.35,king?0xff6b21:GOLD);
        for(int i:new int[]{-1,1}) {
            if(!drake) s.spike(v(i*.23,head+.15,z),v(i*.42,head+.57,z-.16),.17,5,FLESH,fur);
            for(int q:new int[]{-1,1}) {
                double move=i*q*stride*.34;
                var hip=v(i*width*.67,y,q*.69);
                var knee=v(i*width*.86,y*.49,.56*q+move*.44);
                var foot=v(i*width*.8,.11,q*.81+move+(boar && wind && q>0?.19*Math.sin(t*1.6):0));
                s.ball(hip,width*.46,.4,.42,8,FLESH,fur,.05);
                s.rod(hip,knee,stag?.14:.19,FLESH,fur);
                s.rod(knee,foot,stag?.085:.14,FLESH,INK);
                s.ball(foot,.16,.12,.24,7,ROCK,INK,.04);
            }
            if(boar) s.tube(new Vec3[]{v(i*.32,head-.26,1.39),v(i*.65,head-.07,1.8),v(i*.71,head+.58,1.81)},
                    new double[]{.17,.13,.012},7,ROCK,0xdce2ac,.11);
            if(stag) {
                var antler=v(i*.29,head+.24,z);
                for(int k=0;k<4;k++) {
                    Vec3 end=antler.add(i*(.42-.09*k),.27,-.18);
                    s.rod(antler,end,.11-.019*k,BRONZE,king?GOLD:BRASS);
                    Vec3 point=antler.add(-i*.12,.49,.09);
                    s.bright=wind || king;
                    s.spike(antler,point,.095,6,IRON,GOLD);
                    if(wind || king) s.line(point,end,.056,0xffb6f7ff,0x33ffffba);
                    s.bright=false;
                    antler=end;
                }
            }
            if(drake) for(int n=0;n<7;n++) s.spike(v(i*.37,head-.08,nose-.42+n*.15),
                    v(i*.4,head+.13,nose-.42+n*.15),.066,5,ROCK,IVORY);
            if(cat) for(int n=0;n<10;n++) s.ball(v(i*.4,y+.07*Math.sin(n*4),-.7+n*.15),.069,.11,.08,6,FLESH,EMERALD,.1);
        }
        if(cat || drake) s.tube(new Vec3[]{v(0,y,-.74),v(.3,y-.2,-1.72),v(.58*Math.sin(t*.09),cat?1.21:.28,-2.61),v(.61,cat?1.46:.12,-3.12)},
                new double[]{drake?.61:.15,drake?.37:.1,.09,.03},7,FLESH,fur,.06);
        if(boar || drake) for(int n=0;n<6;n++) {
            double back=n*.37-.98;
            s.ball(v(0,y+.43,back),width*.83,.31,.32,8,ROCK,n%2==0?0x52663b:0x454637,.19);
            s.spike(v(0,y+.51,back),v(0,y+.98,back-.3),.2,5,ROCK,BRASS);
        }
    }
    private void hawk(double t,boolean wind,boolean dive) {
        s.ball(v(0,.85,0),.53,.53,1.01,10,FLESH,0x85452a,.05);
        s.ball(v(0,1.17,.72),.39,.42,.53,10,FLESH,IVORY,.03);
        s.spike(v(0,1.12,1.12),v(0,.84,1.59),.2,6,BRONZE,GOLD);
        eyes(.24,1.22,1.08,0xff6923);
        for(int i:new int[]{-1,1}) {
            double beat=wind?1.45:dive?-.7:Math.sin(.29*t)*.82;
            Vec3 wrist=v(i*(dive?.77:1.46),1+beat,.21);
            s.rod(v(0,1,0),wrist,.31,FLESH,BRASS);
            for(int n=0;n<10;n++) {
                double q=n/9.;
                s.spike(v(0,1,0).lerp(wrist,q),v(i*(.42+(dive?.55:2.62)*q),.85+beat*q*1.6,-1.42+.87*q),
                        .24,6,SILK,n%2==0?GOLD:0xca6624);
            }
            for(int n=0;n<3;n++) s.spike(v(i*.29,.52,.26),v(i*(.21+n*.105),.03,.69),.085,5,IRON,INK);
        }
    }
    private void insect(double t,boolean mantis,boolean wind,boolean closed) {
        double y=mantis?1.2:.46;
        s.ball(v(0,y,-.29),.64,.51,.83,10,BRONZE,mantis?EMERALD:BRASS,.07);
        s.ball(v(0,y+.21,-.31),.65,.35,.81,10,BRONZE,mantis?0x69bd8a:0x99712b,.09);
        double top=mantis?2.57:.51;
        s.rod(v(0,y,.17),v(0,top,.32),.24,IRON,INK);
        s.ball(v(0,top,.41),.42,.31,.38,9,BRONZE,EMERALD,.04);
        eyes(.29,top+.08,.69,GOLD);
        for(int i:new int[]{-1,1}) {
            s.spike(v(i*.22,top+.16,.45),v(i*.43,top+.58,.58),.056,5,IRON,BRASS);
            if(!closed) for(int j=-1;j<=1;j++) {
                Vec3 knee=v(i*.85,y*.8,j*.73);
                s.rod(v(0,y,j*.37),knee,.1,IRON,INK);
                s.spike(knee,v(i*1.12,0,j*.92+.12*Math.sin(t*.32+j)),.12,5,BRONZE,BRASS);
            }
            if(!mantis) continue;
            Vec3 elbow=v(i*.74,wind?2.97:1.6,.56), tip=elbow.add(.14*i,.28,.83);
            s.rod(v(0,2.12,.23),elbow,.14,IRON,EMERALD);
            s.rod(elbow,tip,.17,BRONZE,BRASS);
            s.bright=wind;
            s.tube(new Vec3[]{tip,tip.add(i*.1,-.48,.21),tip.add(-i*.31,-1.03,-.02)},new double[]{.21,.145,.012},6,IRON,wind?GOLD:IVORY,.03);
            s.bright=false;
        }
    }
    private void tyrant(double t,boolean wind,boolean fury) {
        s.ball(v(0,2.86,0),1.59,1.85,1.13,12,ROCK,0x594538,.17);
        s.ball(v(0,4.13,.78),.89,1.02,.92,10,ROCK,INK,.14);
        s.ball(v(0,3.85,1.4),.69,.43,.58,9,ROCK,0x765949,.11);
        eyes(.42,4.37,1.57,fury?0xff4b1b:GOLD);
        for(int i:new int[]{-1,1}) {
            s.rod(v(i*.74,2,0),v(i*1.03,.28,.14),.63,ROCK,INK);
            Vec3 joint=v(i*1.4,3.65,0),elbow=v(i*2.11,wind?4.7:2.33,.43);
            Vec3 fist=v(i*1.85,wind?6.21:.79,1.17);
            s.rod(joint,elbow,.66,ROCK,0x58423b);
            s.rod(elbow,fist,.59,ROCK,INK);
            s.ball(fist,.84,.85,.91,9,ROCK,0x6a5445,.24);
            for(int n=0;n<4;n++) {
                Vec3 a=joint.add(0,-n*.35,.27*n);
                s.ball(a,.86,.52,.76,8,ROCK,n%2==0?0x83654a:0x574839,.21);
                s.spike(a,a.add(i*.75,1.27,-.41),.33,6,ROCK,IVORY);
                if(fury) s.line(a.add(0,0,.66),v(.12*i,2.61,.99),.12,0xffff9922,0xffff5211);
            }
        }
    }
}
