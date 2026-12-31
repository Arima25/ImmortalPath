package com.immortalpath;

import io.netty.buffer.ByteBuf;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Only tension survives a crossing. The server measures exposure, food use and every deadline. */
final class MadnessSystem {
    static final ResourceKey<DamageType> BLEED = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID,"gaze_hemorrhage"));

    static class Visit {
        int gaze, control, rest, offer, age, strain, gravel, lock;
        long wardUntil = -1;
        BlockPos root;
        float exhaustion = -1;
    }

    static Visit visit(Player player) {
        Cultivation c = Cultivation.of(player);
        if (c.rift == null) c.rift = new Visit();
        return c.rift;
    }

    record Warning(int value) implements CustomPacketPayload {
        static final Type<Warning> ID = new Type<>(ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID,"rift_gaze"));
        @Override public Type<Warning> type() { return ID; }
    }

    static void payloads(PayloadRegistrar registrar) {
        registrar.playToClient(Warning.ID, ByteBufCodecs.INT.map(Warning::new, Warning::value),
                (msg, ctx) -> GhostBloodClient.warning(msg.value));
    }

    static boolean day(Level level) { return Math.floorMod(level.getDayTime(),24000) < 12000; }
    static boolean rain(Level level) { return Math.floorMod(level.getGameTime(),6000) >= 4800; }

    static void shelter(Player p) { visit(p).wardUntil = p.level().getGameTime()+5; }
    static boolean warded(Player p) {
        Visit v = Cultivation.of(p).rift;
        return v != null && v.wardUntil >= p.level().getGameTime();
    }

    static void strain(Player p, int points) {
        var c = Cultivation.of(p);
        if (p.level().getGameTime()<c.social.clearUntil || warded(p)) return;
        c.banner.demon = Math.min(SoulBanner.DEMON_LIMIT,c.banner.demon+points);
        Network.sync(p);
    }

    static void bleed(ServerPlayer p, float amount) {
        p.hurt(new DamageSource(p.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(BLEED)),amount);
    }

    static void gaze(ServerPlayer p, Visit v, boolean day) {
        if (!day || warded(p) || p.hasEffect(MortalWares.CONCEALED)
                || p.level().getHeight(Heightmap.Types.MOTION_BLOCKING,
                        p.getBlockX(),p.getBlockZ()) > p.getEyeY()) {
            v.gaze = 0;
            return;
        }
        if (++v.gaze == 1) Progression.tell(p,"rift_gaze");
        if (v.gaze == 1 || v.gaze == 27 || v.gaze == 46 || v.gaze == 59 || v.gaze == 67)
            p.playNotifySound(SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE,.35f+v.gaze*.009f,.7f+v.gaze*.014f);
        if (v.gaze >= 72) {
            v.gaze = 0;
            bleed(p,6);
            p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS,34,0,false,false));
            strain(p,14);
        }
    }

    // FoodData consumes one four-point packet per tick. Compare with our *post*-charge
    // sample so the extra exhaustion never compounds, even on a regeneration tick.
    static void hunger(FoodData food, Visit v) {
        float previous = v.exhaustion;
        if (previous>=0) {
            float spent = food.getExhaustionLevel()-previous;
            if (spent < 0 || previous>4) spent += 4;
            food.addExhaustion(Math.max(0,spent));
        }
        v.exhaustion = food.getExhaustionLevel();
    }

    @SubscribeEvent
    public static void rot(LivingEntityUseItemEvent.Finish e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || p.level().dimension()!=GhostBloodDimension.LEVEL
                || !rain(p.level()) || !p.level().canSeeSky(p.blockPosition()) || warded(p)
                || e.getItem().is(MortalFarming.RICE.get()) || p.isCreative()) return;
        var meal = e.getItem().getFoodProperties(p);
        if (meal!=null) {
            FoodData food = p.getFoodData();
            food.setSaturation(Math.max(0,food.getSaturationLevel()-meal.saturation()*.25f));
            if (meal.nutrition()>=4) food.setFoodLevel(Math.max(0,food.getFoodLevel()-1));
        }
    }

    @SubscribeEvent
    public static void snap(LivingDamageEvent.Post e) {
        if (e.getEntity() instanceof ServerPlayer p && e.getNewDamage()>=2 && Cultivation.of(p).rift!=null)
            visit(p).control=0;
    }

    static void mind(ServerPlayer p, Visit v, boolean day) {
        Cultivation c = Cultivation.of(p);
        if (v.rest>0) v.rest--;
        if (v.offer>0) v.offer--;
        if (p.level().getGameTime()<c.social.clearUntil || warded(p) || p.hasEffect(MortalWares.CONCEALED)) {
            v.control = v.offer = 0;
            return;
        }
        if (++v.strain >= (day ? 40 : 100) * (RealmFork.resonates(p,RealmFork.Shore.GHOST_BLOOD) ? 4 : 1)) {
            v.strain=0;
            strain(p,1);
        }
        if (c.banner.demon>=30 && v.age%320==200) {
            p.playNotifySound(SoundEvents.SOUL_SOIL_STEP,SoundSource.HOSTILE,1,.62f);
            Progression.tell(p,"rift_whisper");
        }
        if (c.banner.demon>=60 && c.banner.demon<85 && v.age%600==210) {
            v.offer=180;
            p.displayClientMessage(Component.translatable("msg.immortalpath.rift_bargain").withStyle(s ->
                    s.withColor(0xff646d).withUnderlined(true).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,"/riftbargain"))),false);
        }
        if (v.rest==0 && c.banner.demon>=85) {
            v.control = 50+p.getRandom().nextInt(31);
            v.rest = 460;
            Progression.tell(p,"rift_break");
        }
        if (v.control>0 && --v.control%12==0) {
            double angle=Math.toRadians(p.getYRot());
            Vec3 side = new Vec3(Math.cos(angle),0,Math.sin(angle));
            if (p.level().getBlockState(BlockPos.containing(p.position().add(side.scale(-2))).below()).isAir()
                    || p.getRandom().nextBoolean()) side=side.scale(-1);
            p.push(side.x*.42,.08,side.z*.42);
            p.hurtMarked=true;
            p.swing(InteractionHand.MAIN_HAND,true);
        }
    }

    @SubscribeEvent
    public static void command(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("riftbargain").executes(ctx -> {
            ServerPlayer p=ctx.getSource().getPlayerOrException();
            Cultivation c=Cultivation.of(p);
            if (p.level().dimension()!=GhostBloodDimension.LEVEL || visit(p).offer<=0 || c.banner.demon<60
                    || c.banner.demon>=85 || c.social.clearUntil>p.level().getGameTime() || warded(p)) return 0;
            visit(p).offer=0;
            Karma.shift(p,-60);
            strain(p,12);
            p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST,240,3));
            return 1;
        }));
    }

    @SubscribeEvent
    public static void tick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        if (p.level().dimension()!=GhostBloodDimension.LEVEL || !p.isAlive() || p.isSpectator() || p.isCreative()) {
            Cultivation.of(p).rift=null;
            return;
        }
        Visit v=visit(p);
        v.age++;
        boolean day=day(p.level());
        hunger(p.getFoodData(),v);
        gaze(p,v,day);
        mind(p,v,day);
        GhostBloodTraps.tick(p,v);
        if (v.age%20==0 && p.level().getBlockState(p.blockPosition()).is(GhostBloodBlocks.BLOOD.get())) {
            var c=Cultivation.of(p);
            c.energy=Math.min(c.maxEnergy(),c.energy+12);
            p.causeFoodExhaustion(1);
            strain(p,3);
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,30,1));
        }
        if (v.age%40==0) GhostBloodEntities.encounter(p);
        if (v.age%4==0 && p.connection.hasChannel(Warning.ID))
            PacketDistributor.sendToPlayer(p,new Warning(warded(p) ? -1 : v.gaze));
    }
}
