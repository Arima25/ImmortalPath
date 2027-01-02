package com.immortalpath;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.*;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import static com.immortalpath.BeastStarBlocks.*;
import static com.immortalpath.BodyRefinement.Trait.*;
import static com.immortalpath.BeastStarDimension.Wind.*;

final class BodyRefinement {
    static final int CAP_STAGE=12, STEP=600;
    static final class State {
        int stage,progress,traits;
        long blessedUntil;
        // Encounter timers are deliberately not saved.
        transient int posture, lift, fighting, training, venom, counter;
        transient boolean heavy, nearTotem;
        static final Codec<State> CODEC=RecordCodecBuilder.create(i->i.group(
                Codec.intRange(0,CAP_STAGE).fieldOf("stage").forGetter((State s)->s.stage),
                Codec.intRange(0,STEP-1).fieldOf("progress").forGetter((State s)->s.progress),
                Codec.INT.fieldOf("traits").forGetter((State s)->s.traits),
                Codec.LONG.fieldOf("blessing").forGetter((State s)->s.blessedUntil)
        ).apply(i,(a,b,c,d)->{
            State s=new State();
            s.stage=a; s.progress=b; s.traits=c; s.blessedUntil=d;
            return s;
        }));
        boolean has(Trait t) { return (traits & t.bit())!=0; }
        int capacity() { return 60+stage*6+(has(IRON_HIDE)?20:0); }
    }

    enum Trait {
        IRON_HIDE, GALE_CLAW, SHADOW_SINEW, STAR_EDGE, TIDE_SCALE, STAR_VENOM, STORM_MARROW, CRAG_BREAKER;
        int bit() { return 1<<ordinal(); }
        Component description() {
            return Component.translatable("star.immortalpath.trait."+name().toLowerCase(Locale.ROOT)).withColor(0x88deb7);
        }
    }
    enum Essence {
        HIDE(IRON_HIDE,1), CLAW(GALE_CLAW,1), SINEW(SHADOW_SINEW,1), EDGE(STAR_EDGE,1),
        SCALE(TIDE_SCALE,1), VENOM(STAR_VENOM,1), MARROW(STORM_MARROW,1), CRAG(CRAG_BREAKER,2),
        HATCHLING(STAR_VENOM,0), SOVEREIGN(STORM_MARROW,2);
        final Trait trait;
        final int tier;
        final DeferredItem<Dose> blood,pill;
        Essence(Trait trait,int tier) {
            this.trait=trait;
            this.tier=tier;
            String suffix=List.of("low","mid","peak").get(tier)+"_"+trait.name().toLowerCase(Locale.ROOT);
            blood=SectContent.ITEMS.register("beast_blood_essence_"+suffix,()->new Dose(this,false));
            pill=SectContent.ITEMS.register("tempering_pill_"+suffix,()->new Dose(this,true));
        }
    }
    static final DeferredItem<SparringPost.PostItem> DUMMY=SectContent.ITEMS.register("ironwood_dummy",()->new SparringPost.PostItem(true));
    static final DeferredItem<Arsenal.Blade> SPEAR=SectContent.ITEMS.register("star_iron_spear",
            ()->new Arsenal.Blade(Mastery.Weapon.SPEAR,9,-2.65f,1.25,false,Arsenal.SUNDERED,60));
    static final DeferredItem<ArmorItem> MAIL=SectContent.ITEMS.register("star_iron_mail",
            ()->new ArmorItem(ArmorMaterials.NETHERITE,ArmorItem.Type.CHESTPLATE,new Item.Properties().durability(670)));
    static final DeferredItem<Item> SALVE=SectContent.ITEMS.register("resin_poultice",()->new Item(new Item.Properties()) {
        @Override public InteractionResultHolder<ItemStack> use(Level l,Player p,InteractionHand hand) {
            ItemStack stack=p.getItemInHand(hand);
            if(!l.isClientSide) {
                p.heal(6);
                p.removeEffect(Arsenal.BLEEDING);
                p.getCooldowns().addCooldown(this,120);
                stack.consume(1,p);
            }
            return InteractionResultHolder.sidedSuccess(stack,l.isClientSide);
        }
    });
    static void register() { Essence.values(); }

    static final class Dose extends Item {
        final Essence essence;
        final boolean refined;
        Dose(Essence e,boolean refined) {
            super(new Item.Properties().stacksTo(16));
            essence=e; this.refined=refined;
        }
        @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
            lines.add(essence.trait.description());
            if(!refined) lines.add(Component.translatable("star.immortalpath.steep").withColor(0xe7ad5f));
        }
        @Override public InteractionResultHolder<ItemStack> use(Level l,Player p,InteractionHand hand) {
            ItemStack stack=p.getItemInHand(hand);
            if (!refined && !bathing(p)) {
                if(!l.isClientSide) p.displayClientMessage(Component.translatable("star.immortalpath.steep"),true);
                return InteractionResultHolder.fail(stack);
            }
            if (!l.isClientSide && temper(p,essence,refined)) {
                stack.consume(1,p);
                p.getCooldowns().addCooldown(this,40);
            }
            return InteractionResultHolder.sidedSuccess(stack,l.isClientSide);
        }
    }

    // The furnace alone knows the blood recipes. A crafting grid cannot bypass the firing time.
    static ItemStack refine(List<ItemStack> inputs) {
        if(inputs.size()!=3 || inputs.stream().noneMatch(s->s.is(SAP.get())) || inputs.stream().noneMatch(s->s.is(GEM.get().asItem())))
            return ItemStack.EMPTY;
        for(ItemStack s:inputs) if(s.getItem() instanceof Dose dose && !dose.refined) return dose.essence.pill.toStack();
        return ItemStack.EMPTY;
    }
    static boolean temper(Player p,Essence e,boolean refined) {
        State s=Cultivation.of(p).body;
        if (s.stage>=CAP_STAGE && s.has(e.trait)) return false;
        s.traits|=e.trait.bit();
        int points=(refined?STEP:STEP*3/4)*(1+e.tier);
        advance(p,s,BeastStarQualification.blessed(p)?points*5/4:points);
        modifiers(p,s,s.heavy);
        Network.sync(p);
        p.displayClientMessage(Component.translatable("star.immortalpath.temper",e.blood.toStack().getHoverName(),s.stage).withColor(0xffcc66),true);
        return true;
    }
    private static void advance(Player p,State s,int points) {
        if(s.stage>=CAP_STAGE) return;
        s.progress+=points;
        if(s.progress>=STEP) {
            s.stage=Math.min(CAP_STAGE,s.stage+s.progress/STEP);
            s.progress=s.stage>=CAP_STAGE?0:s.progress%STEP;
            modifiers(p,s,s.heavy);
            Network.sync(p);
        }
    }
    private static ResourceLocation id(String name) { return ResourceLocation.fromNamespaceAndPath("immortalpath","body_"+name); }
    private static void mod(Player p,Holder<Attribute> key,String name,double amount,boolean scale) {
        var a=p.getAttribute(key);
        if(a==null) return;
        var id=id(name);
        var old=a.getModifier(id);
        if(old!=null && old.amount()==amount || old==null && amount==0) return;
        a.removeModifier(id);
        if(amount!=0) a.addTransientModifier(new AttributeModifier(id,amount,scale?
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL:AttributeModifier.Operation.ADD_VALUE));
    }
    static void modifiers(Player p,State s,boolean heavy) {
        s.heavy=heavy;
        double load=heavy?Math.max(.2,1-s.stage*.045-(BeastStarQualification.blessed(p)?.15:0)):0;
        mod(p,Attributes.MAX_HEALTH,"vitality",s.stage*2,false);
        mod(p,Attributes.GRAVITY,"weight",load*.55,true);
        mod(p,Attributes.JUMP_STRENGTH,"jump",-load*.23,true);
        mod(p,Attributes.KNOCKBACK_RESISTANCE,"current",heavy?.4:0,false);
        mod(p,Attributes.KNOCKBACK_RESISTANCE,"root",s.stage*.02,false);
        mod(p,Attributes.ARMOR_TOUGHNESS,"hide",s.has(IRON_HIDE)?2:0,false);
        mod(p,Attributes.ATTACK_SPEED,"tempo",s.has(GALE_CLAW)?.1:0,true);
        mod(p,Attributes.ATTACK_DAMAGE,"impact",s.stage*.25+(s.has(CRAG_BREAKER)?2:0),false);
    }
    static int rate(boolean heavy) { return heavy ? 5 : 4; }
    static boolean bathing(Player p) { return p.level().getFluidState(p.blockPosition()).getType().getFluidType()==TYPE.get(); }
    static void soak(Player p) {
        var c=Cultivation.of(p);
        p.heal(1);
        c.energy=Math.min(c.maxEnergy(),c.energy+12);
        c.body.posture=Math.max(0,c.body.posture-16);
    }
    static void strain(Player p,int points) {
        State s=Cultivation.of(p).body;
        s.posture+=points;
        if (s.posture>=s.capacity()) {
            Guard.stagger(p,24);
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,24,3));
            p.displayClientMessage(Component.translatable("star.immortalpath.broken"),true);
            s.posture=0;
        }
    }
    static void step(Player p) {
        var s=Cultivation.of(p).body;
        if(BeastStarQualification.here(p) && BeastStarDimension.wind(p.getBlockX(),p.getBlockZ())==UPDRAFT)
            s.lift=86;
    }
    static void training(Player p,boolean meditating) {
        var c=Cultivation.of(p);
        State s=c.body;
        if(!BeastStarQualification.here(p)) return;
        s.nearTotem=meditating && BlockPos.betweenClosedStream(p.blockPosition().offset(-4,-3,-4),p.blockPosition().offset(4,3,4))
                .anyMatch(pos->p.level().getBlockState(pos).is(TOTEM.get()));
        if(s.nearTotem) {
            Cultivation.addTraining(p,1);
            c.energy=Math.min(c.maxEnergy(),c.energy+6);
        }
        if(meditating || s.training>0 || s.fighting>0)
            advance(p,s,rate(s.heavy)*(s.nearTotem?2:1));
        s.training=0;
    }

    @SubscribeEvent public static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        var c=Cultivation.of(p);
        State s=c.body;
        boolean here=BeastStarQualification.here(p);
        if(s.counter>0) s.counter--;
        if(s.fighting>0) s.fighting--;
        if(!here) { s.lift=0; s.nearTotem=false; }
        if(p.tickCount%10==0 || !here && s.heavy) {
            boolean heavy=here && (BeastStarDimension.wind(p.getBlockX(),p.getBlockZ())==HEAVY ||
                    !p.level().getEntitiesOfClass(BeastStarEntities.Beast.class,p.getBoundingBox().inflate(17),BeastStarEntities.Beast::enraged).isEmpty());
            modifiers(p,s,heavy);
        }
        if(p.isSpectator()) return;
        if(here && s.lift>0) {
            s.lift--;
            double speed=Math.min(1.78,.52+.15*Math.min(86-s.lift,s.lift));
            if(!p.level().noCollision(p,p.getBoundingBox().move(0,speed,0)) || p.getY()>260) s.lift=0;
            else {
                p.setDeltaMovement(p.getDeltaMovement().multiply(.82,0,.82).add(0,speed,0));
                p.hurtMarked=true;
                p.fallDistance=0;
            }
            if(s.lift==0) p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING,200));
        }
        if(p.tickCount%20!=0) return;
        if(s.posture>0) s.posture=Math.max(0,s.posture-(s.fighting>0?3:9));
        if(bathing(p)) soak(p);
        if(s.has(TIDE_SCALE)) {
            c.energy=Math.min(c.maxEnergy(),c.energy+3);
            if(p.tickCount%60==0) p.removeEffect(Arsenal.BLEEDING);
        }
        if(s.has(STAR_VENOM) || s.has(TIDE_SCALE) && p.tickCount%60==0) p.removeEffect(MobEffects.POISON);
        if(s.venom>0) { s.venom--; c.energy=Math.max(0,c.energy-c.realm().regen-8); }
        if(!here) return;
        if(s.heavy && !p.isCreative() && p.tickCount%100==0 && !p.isShiftKeyDown())
            p.hurt(p.damageSources().magic(),(float)(2*(1-s.stage*.06)*(BeastStarQualification.blessed(p)?.85:1)));
        if(p.tickCount%80==0) BeastStarEntities.encounter(p);
        if(p.level().getGameTime()%1200==0) BeastStarEntities.surge(p);
    }
    @SubscribeEvent(priority=EventPriority.LOW)
    public static void damage(LivingIncomingDamageEvent e) {
        if(e.getEntity().level().isClientSide || e.getSource().is(AzureTiger.SEVERING) || e.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        var source=e.getSource().getEntity();
        if(e.getEntity() instanceof Player p) {
            State s=Cultivation.of(p).body;
            if(source instanceof LivingEntity) s.fighting=100;
            if(source instanceof LivingEntity && !e.getSource().is(DamageTypeTags.BYPASSES_ARMOR))
                e.setAmount(e.getAmount()*(1-s.stage*.025f));
            if(s.has(STORM_MARROW) && e.getSource().is(net.minecraft.world.damagesource.DamageTypes.LIGHTNING_BOLT))
                e.setAmount(e.getAmount()*.4f);
        }
        if(source instanceof Player p && e.getEntity()!=p) {
            State s=Cultivation.of(p).body;
            boolean opener=s.fighting==0 && (p.isShiftKeyDown() || p.hasEffect(MortalWares.CONCEALED));
            s.fighting=100;
            if(s.has(SHADOW_SINEW) && opener) e.setAmount(e.getAmount()*1.4f);
            if(s.has(STAR_EDGE) && DaoPath.striking()) e.setAmount(e.getAmount()*1.18f);
            if(s.has(STORM_MARROW) && Cultivation.of(p).energy>Cultivation.of(p).maxEnergy()*.5) e.setAmount(e.getAmount()*1.08f);
            int impact=p.getMainHandItem().is(SPEAR.get())?12:0;
            if(s.has(STAR_EDGE) && s.counter>0) { impact+=26; s.counter=0; }
            if(impact>0) MortalWares.strain(e.getEntity(),impact);
        }
    }
}
