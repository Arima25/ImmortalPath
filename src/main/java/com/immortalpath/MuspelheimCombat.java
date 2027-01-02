package com.immortalpath;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.*;
import static com.immortalpath.MuspelheimBlocks.BRICK;
import static com.immortalpath.MuspelheimBlocks.SLAG;
import static com.immortalpath.MuspelheimBlocks.MAGMA;
import static com.immortalpath.MuspelheimBlocks.SOURCE;
import static com.immortalpath.MuspelheimBlocks.FLEETING;
import static com.immortalpath.MuspelheimEntities.*;
import static com.immortalpath.MuspelheimEntities.Kind.*;
import static com.immortalpath.MuspelheimEntities.Move.*;

/** One committed direction per strike. Timed world edits occupy air only and expire by scheduled ticks. */
final class MuspelheimCombat {
    final Fireborn b;
    Move move;
    Vec3 origin=Vec3.ZERO,aim=Vec3.ZERO,mark=Vec3.ZERO;
    int wind,active,rest,stun,beat,elapsed,forged;
    float strain;
    boolean hit,repositioned;
    MuspelheimCombat(Fireborn self) { b=self; }
    void interrupt(int ticks) {
        wind=active=rest=0;
        stun=ticks; strain=0;
        b.getNavigation().stop();
        b.setDeltaMovement(Vec3.ZERO);
        b.getEntityData().set(Fireborn.ACTION,ticks>0?-1:0);
        b.getEntityData().set(Fireborn.TARGET,-1);
    }
    Move next(double distance) {
        boolean rage=b.furious();
        if(b.kind==SINDER || b.kind==SCION) return FIST;
        if(b.kind==COLOSSUS) return beat%3==2?VENT:HAMMER;
        if(b.kind==TALOS) return beat%2==0?HAMMER:VENT;
        if(b.kind==WEAVER || b.kind==VANGUARD || b.kind==DRAKE || b.kind==WYRM ||
                b.kind==MAID || b.kind==SMITH || b.kind==KAGU || b.kind==SEKHMET || b.kind==AGNI) return b.signature();
        if(b.kind==KOL) return b.isPassenger()?CRASH:beat%4==0?CRASH:CUT;
        if(b.kind==GLOD || b.kind==HERALD) return beat%2==0?LANCE:RAIN;
        if(b.kind==LOGI) return beat%(rage?3:5)==0?LAW:beat%3==1?CUT:RAIN;
        if(b.kind==ELDR && forged>0) return CUT;
        if(beat%3==1 && distance<7) return CUT;
        if(beat%3==2 && rage) return b.kind==BRUNN?TIDE:b.kind==HRYMR?HAMMER:RAIN;
        return b.signature();
    }
    void prepare(Player p) {
        move=next(b.distanceTo(p));
        origin=b.position(); mark=p.position();
        aim=mark.subtract(origin).multiply(1,0,1).normalize();
        if(aim.lengthSqr()<.1) aim=new Vec3(0,0,1);
        wind=switch(move) {
            case FIST -> beat%3==2?19:10;
            case IAI,POUNCE -> 12;
            case LAW,ANVIL,CRASH,MIRROR,TIDE -> 24;
            default -> 17;
        };
        if(b.angry) wind=Math.max(8,wind-3);
        b.getNavigation().stop();
        b.setDeltaMovement(Vec3.ZERO);
        b.getEntityData().set(Fireborn.TARGET,p.getId());
        b.getEntityData().set(Fireborn.ACTION,move.ordinal()+1);
        if(wind<=16) Intent.warn(b,p,move.parry(),wind);
        if(move==LAW) ImmortalSounds.SOLAR_LAW.play(b);
        else ImmortalSounds.SOLAR_WIND.play(b);
    }
    private void cast(ServerLevel l,Player p) {
        hit=false; elapsed=0;
        active=switch(move) {
            case LAW -> 90;
            case MIRROR,RUNE,TETHER -> 60;
            case TIDE -> 42;
            case BOMB,PURIFY,ANVIL,RAIN -> 30;
            case BREATH,CHAIN,VENT,CRASH -> 21;
            case DIVE,LANCE,IAI,POUNCE -> 12;
            default -> 5;
        };
        b.getEntityData().set(Fireborn.ACTION,100+move.ordinal());
        if(move==LAW || move==HAMMER || move==ANVIL || move==VENT || move==CRASH) ImmortalSounds.SOLAR_HAMMER.play(b);
        if(move==CRASH) b.dismount();
        if(move==PURIFY) {
            for(var fx:java.util.List.copyOf(b.getActiveEffects())) if(!fx.getEffect().value().isBeneficial()) b.removeEffect(fx.getEffect());
            b.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST,120,1));
        }
        if(move==BOMB || move==WARD) {
            for(var ally:l.getEntitiesOfClass(Fireborn.class,b.getBoundingBox().inflate(11)))
                ally.addEffect(new MobEffectInstance(move==WARD?MobEffects.DAMAGE_RESISTANCE:MobEffects.DAMAGE_BOOST,140,1));
            ring(l,origin,8,ParticleTypes.WAX_ON);
        }
        if(move==WHIP && l.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)
                && l.getEntitiesOfClass(Fireborn.class,b.getBoundingBox().inflate(25),f->f.kind==VANGUARD).size()<2) {
            for(int i:new int[]{-4,4}) {
                var guard=spawn(l,VANGUARD,b.home.offset(i,0,2),false);
                if(guard!=null) guard.awaken(p);
            }
        }
        if(move==ANVIL) forged=90;
    }
    private void strike(Player p,float power,int posture) {
        if(!b.hasLineOfSight(p)) return;
        Runnable blow=()->{
            float strength=b.kind.power*(b.hasEffect(MobEffects.DAMAGE_BOOST)?1.25f:1)*(b.furious()?1.15f:1);
            if(p.hurt(b.damageSources().mobAttack(b),power*strength)) {
                BodyRefinement.strain(p,posture);
                var c=Cultivation.of(p);
                c.solarHeat=Math.min(100,c.solarHeat+4);
                if(move==HAMMER || move==CRASH || move==VENT) p.knockback(1.55,b.getX()-p.getX(),b.getZ()-p.getZ());
            }
        };
        if(move.parry()) blow.run(); else Guard.unblockable(blow);
    }
    private static void trail(ServerLevel l,Vec3 a,Vec3 z,ParticleOptions type) {
        int n=Math.min(32,(int)(a.distanceTo(z)*1.75)+1);
        for(int i=0;i<=n;i++) {
            Vec3 point=a.lerp(z,i/(double)n);
            l.sendParticles(type,point.x,point.y,point.z,1,0,0,0,0);
        }
    }
    private static void ring(ServerLevel l,Vec3 c,double r,ParticleOptions type) {
        for(int i=0;i<28;i++) {
            double a=i*Math.PI/14;
            l.sendParticles(type,c.x+r*Math.cos(a),c.y+.22,c.z+r*Math.sin(a),1,0,0,0,0);
        }
    }
    private void place(ServerLevel l,BlockPos at,Block block) {
        if(!l.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING) || !l.isLoaded(at) || !l.isEmptyBlock(at)) return;
        if(block!=MAGMA.get() && !l.noCollision(new AABB(at))) return;
        l.setBlock(at,block.defaultBlockState().setValue(FLEETING,true),3);
        if(block==MAGMA.get()) l.scheduleTick(at,SOURCE.get(),3);
        else l.scheduleTick(at,block,block==SLAG.get()?48:65);
    }
    private void telegraph(ServerLevel l,Player p) {
        if(wind==16) Intent.warn(b,p,move.parry(),wind);
        if(wind%4==0) {
            if(move==BOMB || move==CRASH || move==RAIN || move==ANVIL) ring(l,mark,3,ParticleTypes.END_ROD);
            if(move==IAI || move==CHAIN || move==WHIP || move==LANCE)
                trail(l,origin.add(0,.5,0),mark.add(0,.5,0),ParticleTypes.SMALL_FLAME);
            if(move==VENT || move==HAMMER) ring(l,origin,7,ParticleTypes.CAMPFIRE_COSY_SMOKE);
            if(move==RUNE || move==LAW || move==TIDE) ring(l,origin,wind*.5,ParticleTypes.FLAME);
        }
        if(b.getVehicle() instanceof Fireborn mount) {
            double angle=wind*.19;
            var goal=b.home.getCenter().add(11*Math.sin(angle),9,11*Math.cos(angle));
            mount.setDeltaMovement(goal.subtract(mount.position()).scale(.24));
        }
        if(--wind==0) cast(l,p);
    }
    private void release(ServerLevel l,Player p) {
        int t=elapsed++;
        active--;
        double d=b.distanceTo(p);
        Vec3 offset=p.position().subtract(origin),flat=offset.multiply(1,0,1);
        double front=flat.dot(aim),side=Math.abs(flat.cross(aim).y);
        switch(move) {
            case THRUST,WHIP,CHAIN -> {
                double length=move==THRUST?8:15;
                if(t==0) {
                    trail(l,origin.add(0,1.5,0),origin.add(aim.scale(length)).add(0,1,0),ParticleTypes.END_ROD);
                    hit=front>0 && front<=length && side<1.65 && Math.abs(offset.y)<4;
                    if(hit) strike(p,1,24);
                }
                if(move==CHAIN && hit && d<18) {
                    if(t<14) {
                        p.setDeltaMovement(b.position().subtract(p.position()).normalize().scale(.84).add(0,.12,0));
                        p.hurtMarked=true;
                    } else if(t==18 && d<6) strike(p,1.25f,46);
                }
            }
            case CUT,FIST,HAMMER -> {
                double reach=move==FIST?4.4:move==HAMMER?7:9;
                if(t==0 && move==HAMMER) ring(l,origin,reach,ParticleTypes.DUST_PLUME);
                if(t==0 && d<=reach && (move==HAMMER || front>-.35)) strike(p,1,move==FIST?34:48);
            }
            case VENT,PURIFY -> {
                double r=1+t%(move==VENT?20:10);
                ring(l,origin,r,move==VENT?ParticleTypes.CLOUD:ParticleTypes.END_ROD);
                if(Math.abs(flat.length()-r)<.8 && Math.abs(offset.y)<1.05) strike(p,.86f,25);
            }
            case BREATH -> {
                var dir=aim.yRot((float)(1-t*.1));
                if(t%2==0) trail(l,origin.add(0,.8,0),origin.add(dir.scale(12)).add(0,.5,0),ParticleTypes.FLAME);
                if(d<12 && flat.normalize().dot(dir)>.92) { strike(p,.62f,12); p.igniteForSeconds(3); }
            }
            case WARD -> { if(t==0 && d<6) strike(p,.72f,12); }
            case BOMB -> {
                double u=(t+1)/30.;
                var at=origin.add(0,3,0).lerp(mark,u).add(0,19*u*(1-u),0);
                l.sendParticles(ParticleTypes.FLAME,at.x,at.y,at.z,9,.22,.25,.22,.05);
                if(active==0) {
                    l.sendParticles(ParticleTypes.EXPLOSION,mark.x,mark.y,mark.z,2,1,.2,1,.1);
                    if(p.position().distanceTo(mark)<3.7) strike(p,1.26f,22);
                }
            }
            case TETHER -> {
                if(t%5==0 && d<28 && b.hasLineOfSight(p)) {
                    var c=Cultivation.of(p);
                    c.solarHeat=Math.min(100,c.solarHeat+3);
                }
            }
            case POUNCE,DIVE,LANCE,IAI,CRASH -> {
                if(t<10) {
                    Vec3 delta=mark.subtract(b.position());
                    b.setDeltaMovement(move==IAI?aim.scale(1.65):delta.normalize().scale(Math.min(2.35,delta.length())));
                    if(move==DIVE && t%2==0) {
                        BlockPos trail=BlockPos.containing(b.position().subtract(aim.scale(3.5)));
                        for(int dy=0;dy<5;dy++) if(l.getBlockState(trail.below(dy+1)).blocksMotion()) {
                            place(l,trail.below(dy),SLAG.get());
                            break;
                        }
                    }
                }
                if(move==CRASH && t==10) {
                    ring(l,mark,6,ParticleTypes.DUST_PLUME);
                    if(p.position().distanceTo(mark)<6) strike(p,1.25f,48);
                } else if(move!=CRASH && !hit && d<3.6) { hit=true; strike(p,1.15f,28); }
                if(move==IAI && t%2==0) trail(l,origin,b.position(),ParticleTypes.FLAME);
                if(move==IAI && t==11 && side<1 && front>0 && front<17) p.igniteForSeconds(4);
            }
            case RAIN,ANVIL,RUNE -> {
                int period=move==RUNE?20:10;
                int index=t/period;
                Vec3 at=mark.add(aim.cross(new Vec3(0,1,0)).scale((index==0?0:index==1?1:-1)*4));
                if(t%period==0) ring(l,at,3.4,ParticleTypes.END_ROD);
                if(move==RAIN) trail(l,at.add(0,13-t%10,0),at.add(0,9-t%10,0),ParticleTypes.END_ROD);
                if(t%period==period-1) {
                    if(move==ANVIL) for(int i=0;i<=4;i++) place(l,BlockPos.containing(at).above(i),BRICK.get());
                    ring(l,at,2.5,ParticleTypes.FLAME);
                    if(p.position().distanceTo(at)<3.45) strike(p,1,26);
                }
            }
            case MIRROR -> {
                for(int i=0;i<3;i++) {
                    var delta=aim.yRot((float)(t*.048+i*Math.PI*2/3)).scale(12);
                    var mirror=origin.add(delta).add(0,2.8,0);
                    if(t%3==0) {
                        l.sendParticles(ParticleTypes.END_ROD,mirror.x,mirror.y,mirror.z,18,.5,1,.5,.06);
                        trail(l,mirror,origin.add(0,1,0),ParticleTypes.FLAME);
                    }
                    if(flat.dot(delta)>0 && Math.abs(flat.cross(delta).y)<11 && flat.length()<13) strike(p,.6f,10);
                    if(p.position().distanceTo(mirror)<4) { p.push(.08,.14,.05); p.hurtMarked=true; }
                }
            }
            case TIDE -> {
                int z=t/2-10;
                var base=b.home.offset(0,-2,3+z);
                if(t%2==0) for(int x=-10;x<=10;x++) {
                    var at=base.offset(x,0,0);
                    place(l,at,MAGMA.get());
                    l.sendParticles(ParticleTypes.FLAME,at.getX()+.5,at.getY()+1,at.getZ()+.5,3,.32,.65,.32,.02);
                }
                if(Math.abs(p.getZ()-base.getZ())<1.2 && Math.abs(p.getX()-base.getX())<11 && p.getY()<base.getY()+2)
                    strike(p,1.1f,34);
            }
            case LAW -> {
                if(t%10==0) for(var q:l.players()) if(!q.isCreative() && !q.isSpectator() && q.distanceTo(b)<32)
                    Cultivation.of(q).domainTicks=30;
                if(t%3==0) ring(l,origin,1+(t%30)*.72,ParticleTypes.END_ROD);
                if(t%30==29 && Math.abs(d-(t/30+1)*5)<3) strike(p,1.45f,55);
            }
        }
        if(active<=0 && stun==0) {
            b.getEntityData().set(Fireborn.ACTION,0);
            b.getEntityData().set(Fireborn.TARGET,-1);
            beat++;
            rest=move==LAW?52:move==FIST && beat%3!=0?4:move==POUNCE && b.furious() && beat%2==1?3:
                    b.angry?10:b.furious()?15:23;
        }
    }
    void tick(ServerLevel l,Player p) {
        if(forged>0) forged--;
        if(stun>0) { if(--stun==0) interrupt(0); return; }
        b.lookAt(p,32,30);
        if(wind>0) { telegraph(l,p); return; }
        if(active>0) { release(l,p); return; }
        if(rest>0) { rest--; return; }
        if(!repositioned && b.kind.rank>0 && b.getHealth()<b.getMaxHealth()*.7) {
            repositioned=true;
            if(b.kind==KOL) b.mount();
            b.setDeltaMovement(aim.scale(-.48).add(0,.55,0));
        }
        double d=b.distanceTo(p);
        double reach=switch(next(d)) {
            case FIST -> 4; case THRUST,HAMMER,CUT -> 6.5; case BREATH -> 12;
            case WHIP,CHAIN -> 14; case TETHER -> 27; default -> 21;
        };
        if(d<reach && b.hasLineOfSight(p)) { prepare(p); return; }
        if(b.kind.aerial()) b.setDeltaMovement(p.position().add(0,4,0).subtract(b.position()).normalize().scale(.53));
        else if(b.kind==DRAKE && b.onGround() && b.tickCount%24==0)
            b.setDeltaMovement(p.position().subtract(b.position()).normalize().scale(.8).add(0,.55,0));
        else if(b.tickCount%7==0) b.getNavigation().moveTo(p,b.angry?1.4:1.09);
    }
}
