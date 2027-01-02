package com.immortalpath;

import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import static com.immortalpath.Sculpt.*;

final class StarGraveClient {
    private static long lastCheck=Long.MIN_VALUE;
    private static boolean inside;
    static void register(IEventBus bus){
        bus.addListener((RegisterGuiLayersEvent e)->e.registerAboveAll(
                StarGraveDimension.LEVEL.location(),(g,t)->{
                    var mc=Minecraft.getInstance();
                    if(mc.level==null || mc.player==null || mc.level.dimension()!=StarGraveDimension.LEVEL || mc.options.hideGui) return;
                    int phase=(int)(mc.level.getGameTime()%40);
                    if(phase>5) return;
                    if(lastCheck!=mc.level.getGameTime()){
                        inside=StarGraveQualification.sheltered(mc.level,mc.player.blockPosition());
                        lastCheck=mc.level.getGameTime();
                    }
                    if(inside || mc.player.isCreative() || mc.player.isSpectator()) return;
                    int w=g.guiWidth(),h=g.guiHeight();
                    int c=((6-phase)*17<<24)|0xecdfff;
                    g.fillGradient(0,0,w,h/5,c,0);
                    g.fillGradient(0,h-h/5,w,h,0,c);
                }));
    }
    static double clock;
    static void debris(Sculpt s,Minecraft mc,float tick,Vec3 eye){
        boolean frozen=!mc.level.getEntitiesOfClass(PaleLotusEntities.Spirit.class,mc.player.getBoundingBox().inflate(42),
                b->b.kind==PaleLotusEntities.Kind.SOVEREIGN && b.getEntityData().get(PaleLotusEntities.Spirit.INTENT)>0).isEmpty();
        if(!frozen) clock=tick;
        for(int i=0;i<114;i++){
            double x=net.minecraft.util.Mth.positiveModulo(i*27.81+clock*.014-eye.x,68.)-34;
            double y=net.minecraft.util.Mth.positiveModulo(i*9.15-eye.y+Math.sin(i+.018*clock),42.)-21;
            double z=net.minecraft.util.Mth.positiveModulo(i*42.53-eye.z,68.)-34;
            var a=v(x,y,z);
            s.spike(a,a.add(.16,.65*chance(i,3),-.1),.045+.14*chance(i,4),4,Grain.ROCK,0x665381);
            s.orb(a,.12,frozen?0xffffccff:0x9eae94ff);
        }
    }
}
