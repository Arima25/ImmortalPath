package com.immortalpath;

import com.immortalpath.MuspelheimEntities.*;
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
import static com.immortalpath.MuspelheimEntities.Kind.*;
import static com.immortalpath.MuspelheimEntities.Move.*;

final class MuspelheimModels extends EntityRenderer<Fireborn> {
    private static final int GOLD=0xffc860, SUN=0xfff2a9, INK=0x282230, BRASS=0xb96527, RED=0xac301e;
    final Sculpt s=new Sculpt();
    MuspelheimModels(EntityRendererProvider.Context c) { super(c); shadowRadius=1; }
    @Override public ResourceLocation getTextureLocation(Fireborn e) { return TextureAtlas.LOCATION_BLOCKS; }
    @Override public void render(Fireborn e,float yaw,float partial,PoseStack stack,MultiBufferSource buffers,int light) {
        stack.pushPose();
        float turn=-yaw*Mth.DEG_TO_RAD;
        stack.mulPose(Axis.YP.rotation(turn));
        if(e.deathTime>0) stack.mulPose(Axis.XP.rotation(-Math.min(1.48f,e.deathTime*.079f)));
        s.clear();
        CrossingShipClient.face(s,entityRenderDispatcher.cameraOrientation(),entityRenderDispatcher.camera.getPosition()
                .subtract(e.getPosition(partial)).yRot(-turn));
        s.right=s.right.yRot(-turn); s.up=s.up.yRot(-turn);
        double t=e.tickCount+partial;
        int action=e.getEntityData().get(Fireborn.ACTION);
        boolean wind=action>0 && action<100,release=action>=100;
        Move move=action>0?Move.values()[wind?action-1:action-100]:e.signature();
        if(action<0) stack.scale(1,.7f,1);
        var target=e.level().getEntity(e.getEntityData().get(Fireborn.TARGET));
        if(target!=null && release && (move==TETHER || move==CHAIN)) {
            Vec3 to=target.getEyePosition(partial).subtract(e.getPosition(partial)).yRot(-turn);
            Vec3 a=v(0,e.getBbHeight()*.61,0);
            s.line(a,to,.16,0xffff8322,0xfffee585);
            if(move==CHAIN) for(int i=0;i<22;i++) s.ball(a.lerp(to,i/22.),.15,.19,.18,6,BRONZE,BRASS,.01);
        }
        float q=e.getBbHeight()/4;
        stack.scale(q,q,q);
        if(e.kind==WEAVER) lantern(t);
        else if(e.kind==WYRM || e.kind==DRAKE) reptile(t,e.kind==WYRM,wind);
        else giant(e,t,wind,release,move);
        if(wind) s.orb(v(0,3,.65),.73,argb(move.parry()?0xffffcf:0xff3e16,.6));
        if(e.hurtTime>0) s.orb(v(0,2.4,.51),.9,0x76fa4724);
        s.draw(stack,buffers,Math.max(0x700070,light),0);
        stack.popPose();
        super.render(e,yaw,partial,stack,buffers,light);
    }
    private void hot(Vec3 pos,double r) {
        s.bright=true;
        s.ball(pos,r,r,r,7,PLAIN,SUN,.08);
        s.bright=false;
        s.orb(pos,r*3.2,0xccff9619);
    }
    private void lantern(double t) {
        Vec3 p=v(0,2+.29*Math.sin(t*.15),0);
        hot(p,.58);
        for(int i=0;i<6;i++) {
            double a=t*.06+i*Math.PI/3;
            s.tube(new Vec3[]{p.add(0,-1.7,0),p.add(Math.sin(a)*1.2,0,Math.cos(a)*1.2),p.add(0,1.7,0)},
                    new double[]{.03,.17,.035},5,BRONZE,BRASS,.05);
        }
    }
    private void reptile(double t,boolean flying,boolean wind) {
        int n=flying?22:11;
        Vec3 last=v(0,2.2,2.4);
        for(int j=0;j<n;j++) {
            double r=1.24*(1.-j/(double)n)+.15;
            Vec3 a=v(Math.sin(j*.52+t*.12)*j*.095,1.96+Math.cos(j*.4+t*.13)*.3,1.78-j*.76);
            s.rod(last,a,r*.89,ROCK,INK);
            s.ball(a,r,r*.77,.63,8,BRONZE,j%3==0?GOLD:BRASS,.11);
            s.spike(a,a.add(0,1.42*r,-.57),r*.27,6,IRON,INK);
            if(j%3==1) hot(a.add(0,r*.75,0),.13);
            last=a;
        }
        s.ball(v(0,2.18,2.51),1.13,.81,1.4,9,ROCK,INK,.12);
        s.box(v(-.72,1.93,3),v(.72,2.46,4.12),BRONZE,BRASS);
        s.box(v(-.67,wind?.86:1.55,3),v(.67,wind?1.21:1.89,4.09),IRON,INK);
        for(int sign:new int[]{-1,1}) {
            hot(v(sign*.74,2.57,3.31),.16);
            s.spike(v(sign*.67,2.6,2.1),v(sign*1.47,3.93,1.02),.29,7,BRONZE,GOLD);
            for(int j=0;j<4;j++) s.spike(v(sign*.61,2,3+j*.27),v(sign*.61,1.55,3+j*.27),.094,5,ROCK,SUN);
            if(!flying) for(int j:new int[]{1,-1}) {
                var elbow=v(sign*1.44,.86,j*1.84);
                s.rod(v(0,1.73,j*1.42),elbow,.44,ROCK,INK);
                s.rod(elbow,elbow.add(.12*sign,-.7,.62),.33,BRONZE,GOLD);
            }
        }
    }
    private void giant(Fireborn e,double t,boolean wind,boolean release,Move move) {
        Kind k=e.kind;
        boolean brass=k==TALOS || k==COLOSSUS, priest=k==SMITH || k==MAID || k==ASKA || k==SKAR || k==ECHO;
        boolean wings=k==GLOD || k==HERALD;
        boolean wounded=e.getHealth()<=e.getMaxHealth()*.5;
        int metal=switch(k) {
            case SEKHMET,LOGI,GLOD,AGNI -> GOLD;
            case MAID,SKAR,ECHO,KAGU -> 0xc8afb2;
            case HRYMR,COLOSSUS,SCION -> 0x815139;
            default -> 0xd88a42;
        };
        int cloth=k==SEKHMET || k==LOGI || k==SINDER?RED:k==SKAR || k==MAID?0x514669:0x362638;
        double breath=.034*Math.sin(t*.12), stride=Math.sin(t*.47)*Math.min(.42,e.getDeltaMovement().horizontalDistance());
        double y=2.43+breath+(wind?.15:release?-.18:0);
        s.ball(v(0,y-.4,0),.59,.69,.39,9,ROCK,INK,.08);
        s.ball(v(0,y,.02),brass?.92:.76,.71,.5,10,BRONZE,metal,.042);
        for(int j=0;j<4;j++) s.box(v(-.57+j*.046,y-.12-j*.18,.32),v(.57-j*.046,y+.025-j*.18,.49),IRON,j%2==0?INK:BRASS);
        hot(v(0,y+.06,.51),k==LOGI?.24:.126);
        s.ball(v(0,y+.92,0),.405,.48,.397,9,ROCK,INK,.07);
        s.ball(v(0,y+1.12,0),.454,.35,.45,10,BRONZE,metal,.03);
        s.box(v(-.45,y+.99,.34),v(.45,y+1.09,.51),IRON,metal);
        if(k==SEKHMET) s.ball(v(0,y+.84,.42),.31,.19,.28,8,FLESH,0xf5c472,.05);
        if(priest) s.box(v(-.36,y+.49,.34),v(.36,y+.84,.41),SILK,cloth);
        if(k==LOGI || k==AGNI || k==SKAR || k==SEKHMET) for(int j=0;j<28;j++) {
            double a=Math.PI*j/14;
            Vec3 center=v(0,y+1,-.58);
            Vec3 edge=v(Math.sin(a),Math.cos(a),0);
            s.bright=true;
            s.spike(center.add(edge.scale(.74)),center.add(edge.scale(j%2==0?1.24:1.02)),.085,5,BRONZE,GOLD);
            s.bright=false;
        }
        for(int i:new int[]{-1,1}) {
            hot(v(.19*i,y+.918,.396),.066);
            if(!priest && k!=SEKHMET) s.tube(new Vec3[]{v(i*.29,y+1.14,0),v(i*.53,y+1.36,-.09),v(i*.64,y+1.78,-.18)},
                    new double[]{.146,.106,.013},6,BRONZE,metal,.03);
            Vec3 hip=v(i*.33,1.64,0),knee=v(i*.44,.87,.15+i*stride*.38),foot=v(i*.44,.19,i*stride);
            s.rod(hip,knee,.27,IRON,INK); s.rod(knee,foot,.22,BRONZE,BRASS);
            s.ball(knee,.29,.28,.29,8,BRONZE,metal,.04);
            s.box(foot.add(-.24,-.17,-.24),foot.add(.24,.12,.45),IRON,INK);
            s.tube(new Vec3[]{hip.add(0,.35,0),hip.add(i*.09,-.34,-.09),v(i*.51,priest?.18:.96,-.16+i*stride*.24)},
                    new double[]{.33,.39,priest?.51:.37},8,SILK,cloth,.033);
            if(k.rank>0 || wings || priest) s.quad(v(i*.65,y+.36,-.26),v(0,y+.36,-.38),
                    v(0,.23,-1),v(i*1.22,.32,-1+.25*Math.sin(t*.116)),SILK,cloth);
            if(wings) for(int j=0;j<10;j++)
                s.spike(v(i*.49,y+.18,-.43),v(i*(3.1-j*.134),y+1.6-j*.32+Math.sin(t*.21)*.42,-1.55),
                        .295,6,IRON,j%3==0?metal:INK);
            Vec3 shoulder=v(i*.78,y+.18,0);
            double lift=wind?1.32:release?.22:-.61;
            Vec3 elbow=shoulder.add(i*.27,lift*.42-.21,.13);
            Vec3 fist=elbow.add(-i*.04,lift*.71,release?1.06:.43);
            s.rod(shoulder,elbow,.23,IRON,INK); s.rod(elbow,fist,.207,BRONZE,metal);
            s.ball(shoulder,.47,.37,.49,8,BRONZE,wounded && i<0?INK:metal,.084);
            if(!wounded || i>0) s.spike(shoulder,shoulder.add(i*.57,.54,-.1),.19,5,IRON,metal);
            s.ball(fist,k==SINDER?.42:.245,.27,.28,7,ROCK,INK,.07);
            if(i==1 || e.signature()==ANVIL || brass || k==SINDER) weapon(e,fist,wind,release,move,t);
            if(k==VANGUARD && i==-1) {
                s.box(fist.add(-.58,-.89,0),fist.add(.58,.88,.23),BRONZE,metal);
                s.box(fist.add(-.46,-.8,.23),fist.add(.46,.8,.26),ROCK,INK);
                hot(fist.add(0,0,.29),.19);
            }
        }
        if(k==AGNI || k==LOGI || wounded) for(int j=0;j<9;j++) {
            double a=j*2.4+t*.067;
            Vec3 base=v(Math.cos(a)*.88,.5+(j%3)*.97,Math.sin(a)*.77);
            s.flame(base,v(0,.79,.09),.18,0xafff560b,0x19fff209);
        }
    }
    private void weapon(Fireborn e,Vec3 hand,boolean wind,boolean release,Move move,double t) {
        Move style=e.signature();
        if(style==FIST || style==WARD || style==BOMB) { hot(hand.add(0,0,.25),.22); return; }
        if(style==WHIP || style==CHAIN || e.kind==ECHO) {
            Vec3 last=hand;
            for(int n=1;n<=17;n++) {
                var end=hand.add(Math.sin(t*.16+n*.34)*.14*n,-.09*n,.16*n);
                s.rod(last,end,.074,BRONZE,GOLD); last=end;
            }
            hot(last,.17); return;
        }
        var dir=v(0,release?.24:1,wind?-.29:release?1:.18).normalize();
        Vec3 head=hand.add(dir.scale(1.39));
        s.rod(hand.subtract(dir.scale(.54)),head,.088,BRONZE,BRASS);
        if(style==HAMMER || style==VENT || style==ANVIL && move!=CUT) {
            s.box(head.add(-.44,-.44,-.59),head.add(.44,.44,.59),ROCK,INK);
            s.box(head.add(-.49,-.29,-.63),head.add(.49,.29,.63),BRONZE,GOLD);
            hot(head.add(0,0,.62),.22);
        } else {
            boolean spear=style==LANCE || style==THRUST;
            double len=e.kind==LOGI?3.73:spear?3.26:2.56;
            Vec3 tip=hand.add(dir.scale(len));
            var base=spear?head:hand.add(dir.scale(.34));
            s.rod(base.add(-.45,0,0),base.add(.45,0,0),.08,BRONZE,GOLD);
            s.bright=true;
            s.spike(base,tip,e.kind==LOGI?.34:style==IAI?.1:.2,5,IRON,SUN);
            s.bright=false;
            s.line(base,tip,.32,0xcfff640a,0x96ffe980);
        }
    }
}
