package com.immortalpath;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.ItemAttributeModifierEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Lan Zhen, the Azure Tiger, master of the Cerulean Loom Pavilion: a body so refined that blows barely mark it.
 * He is worn down by breaking his posture, not by swinging at him. His first life is the azure spirit of day, his
 * second the starlit void of night.
 */
public class AzureTiger extends Foes.Loom implements CourtMaster {
    public enum Attack { NONE, COMBO, FORTIFY, SPLITTER, GRAB, UPPERCUT, GUARD, COUNTER,
        VOID_ARMOR, MIRAGE, METEOR, BARRAGE, QUINTESSENCE,
        PUSH, PIERCE }

    public static final int TRANSITION = 64, STAGGER = 50;
    public static final float MAX_POSTURE = 100;
    private static final float[] ARMOUR = {0.45f, 0.55f};
    private static final byte CONE = 0, CIRCLE = 1;
    /** What the severing finger takes, whatever is worn or raised against it. */
    public static final float PIERCE_DAMAGE = 10;
    public static final ResourceKey<DamageType> SEVERING = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "severing_finger"));

    /** A blow that lands later: an afterimage's claw, an elemental echo. */
    private record Delayed(long at, Vec3 from, Vec3 way, byte shape, double reach, float power, boolean parry, Fx fx) {}

    private final ServerBossEvent bar = new ServerBossEvent(title(1), BossEvent.BossBarColor.BLUE,
            BossEvent.BossBarOverlay.PROGRESS);
    private final List<Delayed> delayed = new ArrayList<>();
    private final List<LivingEntity> struck = new ArrayList<>();
    private Attack attack = Attack.NONE, last = Attack.NONE;
    private int time, rest = 30, phase = 1, transition, stagger, open, chain, lonely;
    private int fortified, empowered, element, hits, absorbed;
    private float posture;
    private long lastHit, lastStrain, swung = -1, nextQuintessence, nextFortify, nextPush, nextPierce;
    private boolean greeted, axe;
    private Vec3 aim = new Vec3(0, 0, 1), hub = Vec3.ZERO, mark = Vec3.ZERO;
    @Nullable
    private Player quarry, held;

    /** The heart of the court he keeps, and whether he still waits there unchallenged. */
    @Nullable
    private BlockPos court;
    private boolean waiting;

    public boolean waiting() {
        return waiting;
    }

    /** Stands at the centre of the Bagua platform, facing the stair. */
    @Override
    public void enthrone(BlockPos heart) {
        court = heart;
        waiting = true;
        await();
    }

    private void await() {
        getNavigation().stop();
        setDeltaMovement(Vec3.ZERO);
        setPos(court.getX() + 0.5, court.getY() + 1, court.getZ() + 0.5);
        setYRot(0);
        setYBodyRot(0);
        setYHeadRot(0);
        setTarget(null);
    }

    /** Uninvited and out on the platform: that is a challenge. */
    public boolean challengedBy(Player player) {
        if (court == null || !player.isAlive() || player.isCreative() || player.isSpectator()) return false;
        double x = player.getX() - court.getX() - 0.5, y = player.getY() - court.getY(), z = player.getZ() - court.getZ() - 0.5;
        return x * x + z * z <= 16 * 16 && y > -1 && y < 6
                && !SectCourt.welcomed(player, court.asLong(), SectCourt.Kind.LOOM);
    }

    private void rise(Player player) {
        waiting = false;
        setTarget(player);
    }

    public AzureTiger(EntityType<SectContent.SectFighter> type, Level level) {
        super(type, level);
    }

    private static Component title(int phase) {
        return Component.translatable("bossbar.immortalpath.azure_" + phase);
    }

    public int phase() {
        return phase;
    }

    public boolean transforming() {
        return transition > 0;
    }

    public boolean broken() {
        return stagger > 0;
    }

    public float posture() {
        return posture;
    }

    public Attack attack() {
        return attack;
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 16));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason,
                                        @Nullable SpawnGroupData data) {
        data = super.finalizeSpawn(level, difficulty, reason, data);
        // his fists are his weapons, and he stands a head above other men
        setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        AttributeInstance size = getAttribute(Attributes.SCALE);
        if (size != null) size.setBaseValue(1.25);
        return data;
    }

    // ---- what he leaves a disciple ----

    private static final ResourceLocation GUARDED = ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "azure_guard");
    private static final int COMBO_COST = 30, COMBO_COOLDOWN = 120;

    /** The gauntlets' art: a palm of azure force, then a lance of starlight. */
    static boolean gauntletCombo(Player player) {
        Cultivation c = Cultivation.of(player);
        ItemStack held = player.getMainHandItem();
        String problem = c.rank() < 2 ? "rank_too_low" : player.getCooldowns().isOnCooldown(held.getItem()) ? "cooling"
                : c.energy < COMBO_COST ? "no_energy" : null;
        if (problem != null) {
            player.displayClientMessage(Component.translatable("msg.immortalpath." + problem), true);
            return false;
        }
        c.energy -= COMBO_COST;
        player.getCooldowns().addCooldown(held.getItem(), COMBO_COOLDOWN);
        Vec3 look = player.getLookAngle().multiply(1, 0, 1).normalize();
        float damage = 5 + c.rank() * 2;
        for (LivingEntity target : player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(9),
                e -> e != player && e.isAlive())) {
            Vec3 to = target.position().subtract(player.position()).multiply(1, 0, 1);
            double along = to.dot(look), across = to.subtract(look.scale(along)).length();
            if (!player.hasLineOfSight(target)) continue;
            if (along > 0 && to.length() <= 4 && along / Math.max(0.01, to.length()) > 0.5) {
                target.hurt(player.damageSources().playerAttack(player), damage);
            }
            if (along > 0 && along <= 9 && across <= 1.2) {
                target.invulnerableTime = 0;
                target.hurt(player.damageSources().indirectMagic(player, player), damage * 0.75f);
            }
        }
        boast(player, Fx.SLASH, look, 4, 9, 0);
        boast(player, Fx.BURST, look, 7, 12, 0);
        player.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_CRIT,
                player.getSoundSource(), 1, 0.6f);
        Cultivation.addTraining(player, 1);
        Network.sync(player);
        return true;
    }

    private static void boast(Player player, Fx kind, Vec3 way, float size, int ticks, int extra) {
        if (!(player.level() instanceof ServerLevel level)) return;
        Effect effect = new Effect(player.getId(), kind.ordinal(), player.position(), way, size, ticks, extra);
        for (ServerPlayer watcher : level.players()) {
            if (watcher.distanceToSqr(player) < 64 * 64 && watcher.connection.hasChannel(Effect.TYPE)) {
                PacketDistributor.sendToPlayer(watcher, effect);
            }
        }
    }

    @SubscribeEvent
    public static void onGauntlets(ItemAttributeModifierEvent event) {
        if (!event.getItemStack().is(Arsenal.AZURE_GAUNTLETS.get())) return;
        event.addModifier(Attributes.ARMOR, new AttributeModifier(GUARDED, 6, AttributeModifier.Operation.ADD_VALUE),
                EquipmentSlotGroup.MAINHAND);
        event.addModifier(Attributes.ARMOR_TOUGHNESS, new AttributeModifier(GUARDED, 4, AttributeModifier.Operation.ADD_VALUE),
                EquipmentSlotGroup.MAINHAND);
    }

    /** The gauntlets drink the body's refinement; the manual's refinement turns blows, more so under the stars. */
    @SubscribeEvent
    public static void onRefinedBody(LivingIncomingDamageEvent event) {
        if (event.getEntity().level().isClientSide || event.getSource().is(SEVERING)) return;
        if (event.getSource().getDirectEntity() instanceof Player attacker
                && attacker.getMainHandItem().is(Arsenal.AZURE_GAUNTLETS.get())) {
            event.setAmount(event.getAmount() + Cultivation.of(attacker).rank() * 1.5f);
        }
        if (event.getEntity() instanceof Player player && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                && Cultivation.of(player).rank() >= 1 && Cultivation.of(player).knows(Skills.Skill.AZURE_BODY)) {
            event.setAmount(event.getAmount() * (player.level().isDay() ? 0.88f : 0.82f));
        }
    }

    // ---- being struck ----

    /** Remembers which blows were a plain swing, as against an art or a shot. */
    @SubscribeEvent
    public static void onSwing(AttackEntityEvent event) {
        if (event.getTarget() instanceof AzureTiger tiger && !tiger.level().isClientSide) {
            tiger.swung = tiger.level().getGameTime();
        }
    }

    /** How much of a blow his body turns aside just now. */
    public float resistance() {
        float armour = ARMOUR[phase - 1];
        if (attack == Attack.GUARD && time >= 10) armour = 0.8f;
        else if (attack == Attack.VOID_ARMOR && time >= 14) armour = 0.75f;
        else if (fortified > 0) armour += 0.2f;
        return armour;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurt(source, amount);
        // the first blow only opens the bout
        if (waiting) {
            if (source.getEntity() instanceof Player player && !player.isCreative()) {
                SectCourt.offend(this, player);
                rise(player);
            }
            return false;
        }
        if (transition > 0) return false;
        // a broken posture opens the iron body: everything lands twice over
        float dealt = stagger > 0 ? amount * 2 : amount * (1 - resistance());
        boolean opening = open > 0;
        Attack stance = attack;
        if (!super.hurt(source, dealt)) return false;
        if (!(source.getEntity() instanceof Player player) || isDeadOrDying()) return true;
        boolean swing = source.getDirectEntity() == player && swung == level().getGameTime();
        if (stagger > 0) return true;
        if (stance == Attack.GUARD && swing && time >= 10) {
            begin(Attack.COUNTER, player);
        } else if (stance == Attack.VOID_ARMOR && time >= 14) {
            absorbed++;
            sound(SoundEvents.AMETHYST_BLOCK_HIT, 1.5f, 1 + absorbed * 0.1f);
        } else if (opening) {
            strain(Math.max(8, amount * 1.5f));
        } else if (!swing && amount >= 10) {
            // a heavy art tells on him even through the iron body
            strain(amount * 1.4f);
        }
        if (!opening && stance != Attack.VOID_ARMOR) drummed();
        return true;
    }

    /** The iron body will not be drummed on: a fourth blow in a row is thrown back. */
    void drummed() {
        long now = level().getGameTime();
        hits = now - lastHit <= 30 ? hits + 1 : 1;
        lastHit = now;
        if (hits >= 4 && stagger == 0) repel();
    }

    /** Raises the posture meter; a full one drops him to a knee. */
    public void strain(float amount) {
        if (stagger > 0 || transition > 0) return;
        lastStrain = level().getGameTime();
        posture = Math.min(MAX_POSTURE, posture + amount);
        if (posture >= MAX_POSTURE) {
            posture = 0;
            cancel();
            stagger = STAGGER;
            hits = 0;
            say("broken");
            pose("azure_kneel", false, STAGGER);
            fx(Fx.BREAK, position(), aim, 3, 16, 0);
            sound(SoundEvents.BELL_BLOCK, 4, 0.5f);
            sound(SoundEvents.SHIELD_BREAK, 2, 0.7f);
        }
        broadcastState(true);
    }

    void parried() {
        strain(34);
    }

    private void repel() {
        hits = 0;
        fx(Fx.SHEEN, position(), aim, 1, 12, 0);
        fx(Fx.RING, position(), aim, 5, 12, phase);
        sound(SoundEvents.ANVIL_LAND, 1, 1.6f);
        sound(SoundEvents.GENERIC_EXPLODE.value(), 1, 1.5f);
        for (LivingEntity foe : marks(8)) {
            Vec3 away = foe.position().subtract(position()).multiply(1, 0, 1);
            if (away.length() > 5) continue;
            blow(foe, 0.4f, false);
            shove(foe, away, 1.5, 0.35);
        }
    }

    @Override
    public void die(DamageSource source) {
        if (!level().isClientSide && phase == 1 && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            beginTransition();
            return;
        }
        if (!level().isClientSide) {
            say("defeat_final");
            cancel();
            bar.removeAllPlayers();
            broadcastState(false);
        }
        super.die(source);
    }

    // ---- the tick ----

    @Override
    protected void customServerAiStep() {
        if (waiting) {
            await();
            if (tickCount % 5 == 0) {
                for (Player player : level().players()) {
                    if (challengedBy(player)) {
                        rise(player);
                        break;
                    }
                }
            }
            return;
        }
        super.customServerAiStep();
        // he does not leave his own court
        if (court != null && position().distanceToSqr(Vec3.atCenterOf(court)) > 45 * 45) {
            teleportTo(court.getX() + 0.5, court.getY() + 1, court.getZ() + 0.5);
        }
        updateBar();
        if (tickCount % 5 == 0) broadcastState(true);
        landDelayed();
        if (fortified > 0) fortified--;
        if (open > 0) open--;
        if (posture > 0 && level().getGameTime() - lastStrain > 100) posture = Math.max(0, posture - 0.3f);
        if (transition > 0) {
            transitionStep();
            return;
        }
        if (quarry != null && !quarry.isAlive()) {
            quarry = null;
            say("player_defeat");
            if (foes(48).isEmpty()) {
                reset();
                return;
            }
        }
        LivingEntity target = getTarget();
        if (target instanceof Player player && player.isAlive()) quarry = player;
        if (target == null || !target.isAlive()) {
            if (attack != Attack.NONE) cancel();
            if ((greeted || phase == 2) && ++lonely > 200) reset();
            return;
        }
        lonely = 0;
        if (!greeted) {
            greeted = true;
            say("aggro");
        }
        if (stagger > 0) {
            stagger--;
            getNavigation().stop();
            return;
        }
        if (attack != Attack.NONE) {
            getNavigation().stop();
            perform(target);
            return;
        }
        double distance = distanceTo(target);
        if (distance > 3.5) getNavigation().moveTo(target, phase == 2 ? 1.4 : 1.1);
        else getNavigation().stop();
        getLookControl().setLookAt(target);
        if (rest > 0) {
            rest--;
            return;
        }
        if (hasLineOfSight(target) && distance < 30) begin(choose(distance), target);
    }

    private Attack choose(double distance) {
        long now = level().getGameTime();
        List<Attack> options = new ArrayList<>();
        if (distance < 5.5) options.add(Attack.COMBO);
        if (phase == 1) {
            if (now >= nextFortify) options.add(Attack.FORTIFY);
            options.add(Attack.SPLITTER);
            if (distance < 8) options.add(Attack.GRAB);
            if (distance > 3) options.add(Attack.UPPERCUT);
            if (distance < 6) options.add(Attack.GUARD);
        } else {
            if (getHealth() < getMaxHealth() * 0.6f && now >= nextQuintessence) return Attack.QUINTESSENCE;
            if (distance < 8) options.add(Attack.VOID_ARMOR);
            options.add(Attack.MIRAGE);
            options.add(Attack.METEOR);
            options.add(Attack.BARRAGE);
        }
        if (distance < 6 && now >= nextPush) options.add(Attack.PUSH);
        if (distance > 2 && distance < 11 && now >= nextPierce) options.add(Attack.PIERCE);
        if (options.size() > 1) options.remove(last);
        return options.get(random.nextInt(options.size()));
    }

    /** Starts an attack with its warning. */
    public void begin(Attack next, LivingEntity target) {
        attack = next;
        if (next != Attack.COUNTER) last = next;
        time = 0;
        struck.clear();
        getNavigation().stop();
        face(target);
        Intent.warn(this, target, next);
        switch (next) {
            case COMBO -> {
                axe = false;
                pose("azure_hook", false, 11);
                fx(Fx.COIL, position(), aim, 1, 11, phase);
                fx(Fx.CONE_WARN, position(), aim, 3.8f, 11, 0);
                sound(SoundEvents.ARMOR_EQUIP_LEATHER.value(), 2, 1.4f);
            }
            case FORTIFY -> {
                nextFortify = level().getGameTime() + 400;
                say("fortify");
                pose("azure_fortify", false, 16);
                fx(Fx.RUNES, position(), aim, 1.6f, 134, 0);
                sound(SoundEvents.BELL_BLOCK, 3, 0.7f);
                sound(SoundEvents.AMETHYST_BLOCK_RESONATE, 2, 0.8f);
            }
            case SPLITTER -> {
                pose("azure_stomp", false, 16);
                fx(Fx.LANES, position(), aim, 14, 16, 0);
                sound(SoundEvents.BEACON_POWER_SELECT, 1, 0.6f);
            }
            case GRAB -> {
                pose("azure_grab", false, 12);
                fx(Fx.FLASH_RING, position(), aim, 1.4f, 12, 0);
                sound(SoundEvents.PLAYER_ATTACK_SWEEP, 2, 1.8f);
            }
            case UPPERCUT -> {
                pose("azure_crouch", false, 9);
                fx(Fx.CLAWS, position(), aim, 1, 9, phase);
                sound(SoundEvents.RAVAGER_AMBIENT, 1, 1.4f);
            }
            case GUARD -> {
                pose("azure_guard", false, 46);
                fx(Fx.SHIELD, position(), aim, 1.6f, 46, 0);
                sound(SoundEvents.BEACON_ACTIVATE, 1, 1.5f);
            }
            case COUNTER -> {
                pose("azure_haymaker", false, 5);
                fx(Fx.CONE_WARN, position(), aim, 3.8f, 6, 0);
            }
            case VOID_ARMOR -> {
                absorbed = 0;
                pose("azure_fortify", false, 64);
                fx(Fx.ARMOR, position(), aim, 1.7f, 64, 0);
                sound(SoundEvents.BEACON_AMBIENT, 2, 0.6f);
            }
            case MIRAGE -> {
                pose("azure_hook", false, 11);
                fx(Fx.CLONE, position(), aim, 1, 19, 0);
                sound(SoundEvents.AMETHYST_BLOCK_CHIME, 2, 1.6f);
                delay(19, position(), aim, CONE, 5, 0.8f, true, Fx.CLAW_SLASH);
            }
            case METEOR -> {
                pose("azure_leap", false, 34);
                mark = target.position();
                hub = position();
                setNoGravity(true);
                fx(Fx.RETICLE, mark, aim, 5, 38, 0);
                sound(SoundEvents.TRIDENT_RIPTIDE_3.value(), 2, 1.2f);
            }
            case BARRAGE -> {
                pose("azure_crouch", false, 9);
                fx(Fx.CONE_WARN, position(), aim, 4, 9, 0);
                sound(SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 3, 0.6f);
            }
            case QUINTESSENCE -> {
                nextQuintessence = level().getGameTime() + 700;
                say("ultimate");
                hub = position();
                pose("azure_charge", false, 32);
                fx(Fx.TWIN_RINGS, hub, aim, 1.6f, 34, 0);
                sound(SoundEvents.BELL_RESONATE, 3, 0.7f);
                sound(SoundEvents.BELL_BLOCK, 3, 1.3f);
            }
            case PUSH -> {
                nextPush = level().getGameTime() + 120;
                pose("azure_fortify", false, 16);
                fx(Fx.DANGER, position(), aim, 7, 16, 0);
                sound(SoundEvents.RAVAGER_AMBIENT, 2, 0.7f);
            }
            case PIERCE -> {
                nextPierce = level().getGameTime() + 220;
                say("pierce");
                pose("azure_charge", false, 24);
                fx(Fx.CLAWS, position(), aim, 1, 24, 2);
                sound(SoundEvents.BEACON_POWER_SELECT, 3, 1.8f);
            }
            default -> {}
        }
    }

    private void perform(LivingEntity target) {
        time++;
        switch (attack) {
            case COMBO -> combo(target);
            case FORTIFY -> {
                if (time == 14) {
                    fortified = 120;
                    empowered = 3;
                }
                if (time >= 18) end(2, 0);
            }
            case SPLITTER -> {
                if (time == 16) {
                    pose("azure_stomp", true, 14);
                    fx(Fx.FISSURES, position(), aim, 14, 22, 0);
                    sound(SoundEvents.GENERIC_EXPLODE.value(), 2, 0.5f);
                    sound(SoundEvents.ANVIL_LAND, 1, 0.5f);
                    elemental();
                }
                if (time > 16 && time <= 30) lanes((time - 16) * 1.0);
                if (time > 16 && time <= 26) shockRing(position(), (time - 16) * 0.7);
                if (time >= 34) end(16, 20);
            }
            case GRAB -> grab(target);
            case UPPERCUT -> uppercut(target);
            case GUARD -> {
                if (time < 30) face(target);
                if (time >= 46) end(10, 8);
            }
            case COUNTER -> {
                if (time == 5) {
                    pose("azure_haymaker", true, 10);
                    fx(Fx.BURST, position(), aim, 4, 10, 0);
                    sound(SoundEvents.PLAYER_ATTACK_CRIT, 2, 0.6f);
                    cone(3.8, 0.4, 1.2f, true);
                }
                if (time >= 20) end(8, 14);
            }
            case VOID_ARMOR -> {
                if (time >= 64) {
                    double reach = Math.min(9, 4.5 + absorbed * 0.7);
                    float power = Math.min(2.5f, 1 + 0.25f * absorbed);
                    pose("azure_flowers", true, 14);
                    fx(Fx.RING, position(), aim, (float) reach, 16, 2);
                    sound(SoundEvents.GENERIC_EXPLODE.value(), 3, 0.7f);
                    sound(SoundEvents.AMETHYST_CLUSTER_BREAK, 2, 0.6f);
                    for (LivingEntity foe : marks(12)) {
                        Vec3 away = foe.position().subtract(position()).multiply(1, 0, 1);
                        if (away.length() <= reach && blow(foe, power, false)) shove(foe, away, 1.2, 0.4);
                    }
                    end(12, 20);
                }
            }
            case MIRAGE -> {
                if (time == 11 || time == 19 || time == 27) {
                    blinkAround(target, 3.8);
                    face(target);
                    pose("azure_palm", true, 7);
                    fx(Fx.CLONE, position(), aim, 1, 8, 0);
                    delay(8, position(), aim, CONE, 5, 0.8f, true, Fx.CLAW_SLASH);
                    sound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.5f, 1.3f);
                }
                if (time >= 40) end(10, 16);
            }
            case METEOR -> meteor(target);
            case BARRAGE -> barrage(target);
            case QUINTESSENCE -> quintessence();
            case PUSH -> {
                if (time == 16) push();
                if (time >= 24) end(8, 14);
            }
            case PIERCE -> {
                // he follows until the finger is set, then the line can be left
                if (time < 16) face(target);
                if (time == 16) fx(Fx.LANES, position(), aim, 10, 9, 2);
                if (time == 24) pierce();
                if (time >= 30) end(10, 24);
            }
            default -> {}
        }
    }

    /** A roar of force in every direction that throws the challenger off him. */
    private void push() {
        pose("azure_stomp", true, 10);
        fx(Fx.RING, position(), aim, 7, 14, phase);
        sound(SoundEvents.GENERIC_EXPLODE.value(), 3, 1.1f);
        sound(SoundEvents.ENDER_DRAGON_FLAP, 2, 0.7f);
        for (LivingEntity foe : marks(12)) {
            Vec3 away = foe.position().subtract(position()).multiply(1, 0, 1);
            if (away.length() > 7) continue;
            blow(foe, 0.5f, false);
            shove(foe, away.lengthSqr() < 0.01 ? aim : away, 1.6, 0.45);
        }
    }

    /** One finger of force: armour, shield and parry mean nothing to it. Only not being there does. */
    private void pierce() {
        pose("azure_palm", true, 10);
        fx(Fx.PIERCE, position(), aim, 10, 12, 0);
        sound(SoundEvents.TRIDENT_RIPTIDE_3.value(), 3, 1.6f);
        sound(SoundEvents.PLAYER_ATTACK_CRIT, 3, 0.5f);
        DamageSource source = new DamageSource(level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(SEVERING), this);
        for (LivingEntity foe : marks(16)) {
            Vec3 flat = foe.position().subtract(position()).multiply(1, 0, 1);
            double along = flat.dot(aim), across = flat.subtract(aim.scale(along)).length();
            if (along > -0.5 && along <= 10 && across <= 0.9 && Math.abs(foe.getY() - getY()) < 3) {
                foe.invulnerableTime = 0;
                Guard.unblockable(() -> foe.hurt(source, PIERCE_DAMAGE));
            }
        }
    }

    /** Left hook, stepping palm, spinning kick, and for an early roller, sometimes the axe kick. */
    private void combo(LivingEntity target) {
        if (time == 11) {
            strike("azure_hook", 3.8, 0.1, 0.8f);
            pose("azure_palm", false, 8);
        }
        if (time == 14) {
            face(target);
            fx(Fx.CONE_WARN, position(), aim, 5, 8, 0);
        }
        if (time >= 18 && time < 22) step(0.45);
        if (time == 22) strike("azure_palm", 5, 0.75, 0.9f);
        if (time == 25) {
            face(target);
            pose("azure_kick", false, 9);
            fx(Fx.CONE_WARN, position(), aim, 4.2f, 9, 0);
        }
        if (time == 34) {
            strike("azure_kick", 4.2, -1.1, 1.1f);
            // an early roll is read, half the time
            axe = target instanceof Player player && Guard.rolledWithin(player, 30) && random.nextBoolean();
            if (axe) {
                pose("azure_axe", false, 14);
                face(target);
                mark = position().add(aim.scale(2.2));
                fx(Fx.DANGER, mark, aim, 3, 15, 0);
            }
        }
        if (axe && time == 49) {
            pose("azure_axe", true, 14);
            fx(Fx.BURST, mark, aim, 3, 14, 0);
            sound(SoundEvents.GENERIC_EXPLODE.value(), 2, 0.6f);
            area(mark, 3, 1.5f, false);
        }
        if (time >= (axe ? 56 : 40)) end(8, 20);
    }

    private void strike(String move, double reach, double cos, float power) {
        pose(move, true, 8);
        fx(Fx.SLASH, position(), aim, (float) reach, 9, (cos < -1 ? 2 : phase == 2 ? 1 : 0));
        sound(SoundEvents.PLAYER_ATTACK_STRONG, 2, 0.6f);
        sound(SoundEvents.RAVAGER_ATTACK, 0.7f, 1.3f);
        cone(reach, cos, power, true);
        elemental();
    }

    /** The next of his three coated blows throws an element after itself. */
    private void elemental() {
        if (empowered <= 0) return;
        empowered--;
        element = (element + 1) % 3;
        Fx kind = element == 0 ? Fx.FIRE : element == 1 ? Fx.EARTH : Fx.METAL;
        double reach = element == 0 ? 5.5 : element == 1 ? 9 : 6.5;
        fx(Fx.CONE_WARN, position(), aim, (float) reach, 8, element == 1 ? 1 : 0);
        delay(8, position(), aim, CONE, reach, 0.6f, false, kind);
        sound(SoundEvents.AMETHYST_BLOCK_RESONATE, 2, 1.2f + element * 0.2f);
    }

    private void grab(LivingEntity target) {
        if (time < 8) face(target);
        if (time >= 12 && time < 18 && held == null) {
            step(1.0);
            for (LivingEntity foe : marks(6)) {
                Vec3 to = foe.position().subtract(position()).multiply(1, 0, 1);
                if (to.length() <= 2.2 && to.normalize().dot(aim) > 0.3 && foe instanceof Player player && !struck.contains(foe)) {
                    struck.add(foe);
                    if (blow(player, 0.4f, false)) {
                        held = player;
                        time = 20;
                        sound(SoundEvents.ARMOR_EQUIP_LEATHER.value(), 2, 0.6f);
                        break;
                    }
                }
            }
        }
        if (held != null) {
            if (!held.isAlive() || held.distanceTo(this) > 8) {
                held = null;
            } else if (time < 32) {
                Vec3 up = position().add(aim.scale(1.4)).add(0, 1.6, 0);
                held.teleportTo(up.x, up.y, up.z);
                held.fallDistance = 0;
                if (time == 22) pose("azure_axe", false, 10);
            } else if (time == 32) {
                Vec3 down = position().add(aim.scale(1.8));
                held.teleportTo(down.x, down.y, down.z);
                held.fallDistance = 0;
                pose("azure_axe", true, 12);
                fx(Fx.CRATER, down, aim, 2.5f, 40, 0);
                sound(SoundEvents.GENERIC_EXPLODE.value(), 2, 0.8f);
                blow(held, 1.3f, false);
            } else if (time == 42) {
                // a teacher's correction: he gives a little back
                if (held.isAlive()) held.heal(4);
                fx(Fx.HEAL, held.position(), aim, 2, 20, 0);
                sound(SoundEvents.AMETHYST_BLOCK_CHIME, 2, 1.2f);
                say("grab");
                held = null;
                end(20, 0);
                return;
            }
        }
        if (time >= 30 && held == null) end(10, 24);
    }

    private void uppercut(LivingEntity target) {
        if (time == 9) {
            face(target);
            double reach = Math.min(14, distanceTo(target) + 2);
            mark = aim.scale(reach / 8);
            pose("azure_uppercut", true, 16);
            fx(Fx.SPIRAL, position(), aim, (float) reach, 18, phase);
            sound(SoundEvents.ENDER_DRAGON_FLAP, 2, 1.3f);
            sound(SoundEvents.PLAYER_ATTACK_CRIT, 2, 0.8f);
        }
        if (time >= 9 && time < 17) {
            setDeltaMovement(mark.x, time < 14 ? 0.32 : -0.1, mark.z);
            hurtMarked = true;
            for (LivingEntity foe : marks(20)) {
                if (!struck.contains(foe) && foe.distanceTo(this) < 2.4) {
                    struck.add(foe);
                    if (blow(foe, 1.1f, true)) shove(foe, aim, 0.3, 0.95);
                }
            }
        }
        if (time >= 24) end(12, 20);
    }

    private void meteor(LivingEntity target) {
        if (time <= 14) {
            setDeltaMovement(0, 0.75, 0);
            hurtMarked = true;
        } else if (time < 34) {
            setDeltaMovement(Vec3.ZERO);
        }
        // the reticle follows, then holds still long enough to be left
        if (time < 24) {
            mark = new Vec3(target.getX(), hub.y, target.getZ());
            if (time % 4 == 0) fx(Fx.RETICLE, mark, aim, 5, 5, 1);
        }
        if (time == 24) {
            fx(Fx.RETICLE, mark, aim, 5, 14, 0);
            pose("azure_dive", false, 10);
            sound(SoundEvents.TRIDENT_RETURN, 3, 1.8f);
        }
        if (time == 34) {
            Vec3 from = position();
            teleportTo(mark.x, mark.y, mark.z);
            setDeltaMovement(Vec3.ZERO);
            fx(Fx.STREAK, from, mark.subtract(from), 1, 10, 0);
        }
        if (time == 37) {
            setNoGravity(false);
            pose("azure_dive", true, 30);
            fx(Fx.DOME, mark, aim, 5, 24, 0);
            fx(Fx.FLASH, mark, aim, 1, 4, 0);
            sound(SoundEvents.GENERIC_EXPLODE.value(), 4, 0.4f);
            sound(SoundEvents.BEACON_DEACTIVATE, 3, 0.6f);
            area(mark, 5, 2f, false);
            // eight spears of starlight run out from the crater
            for (int i = 0; i < 8; i++) {
                double a = i * Math.PI / 4;
                line(mark, new Vec3(Math.cos(a), 0, Math.sin(a)), 5, 11, 0.6, 1f);
            }
        }
        if (time >= 67) end(10, 0);
        else if (time > 37) open = 2;
    }

    private void barrage(LivingEntity target) {
        if (time >= 9 && time < 39 && (time - 9) % 5 == 0) {
            int blow = (time - 9) / 5;
            face(target);
            String move = blow % 2 == 0 ? "azure_hook" : "azure_palm";
            pose(move, true, 4);
            fx(Fx.SLASH, position(), aim, 3.2f, 6, 1);
            sound(SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 3, 0.8f + blow * 0.1f);
            cone(3.2, 0.3, 0.45f, true);
        }
        if (time >= 9 && time < 39 && distanceTo(target) > 2) step(0.22);
        if (time == 39) {
            face(target);
            pose("azure_haymaker", false, 10);
            fx(Fx.LANES, position(), aim, 18, 10, 1);
        }
        if (time == 49) {
            pose("azure_haymaker", true, 16);
            fx(Fx.CRESCENT, position(), aim, 18, 14, 0);
            sound(SoundEvents.GENERIC_EXPLODE.value(), 3, 0.7f);
            sound(SoundEvents.GLASS_BREAK, 3, 0.5f);
            elemental();
        }
        if (time > 49 && time <= 63) wave((time - 49) * 18.0 / 14);
        if (time >= 66) end(12, 24);
    }

    private void quintessence() {
        setDeltaMovement(Vec3.ZERO);
        if (time == 32) {
            pose("azure_beam", true, 36);
            fx(Fx.BEAM, hub, aim, 24, 34, 0);
            fx(Fx.FLASH, hub, aim, 1, 4, 0);
            sound(SoundEvents.LIGHTNING_BOLT_THUNDER, 4, 1.4f);
            sound(SoundEvents.ENDER_DRAGON_GROWL, 2, 1.5f);
        }
        if (time > 32 && time <= 62) {
            Vec3 way = beamWay(time - 32);
            for (LivingEntity foe : marks(28)) {
                Vec3 flat = foe.position().subtract(hub).multiply(1, 0, 1);
                double along = flat.dot(way), across = flat.subtract(way.scale(along)).length();
                if (!struck.contains(foe) && along > 0 && along <= 24 && across <= 1.6 && Math.abs(foe.getY() - hub.y) < 4) {
                    struck.add(foe);
                    blow(foe, 2.3f, false);
                }
            }
        }
        if (time > 66) open = 2;
        if (time >= 96) end(10, 0);
    }

    /** Where the great beam points, this many ticks into its sweep. */
    public Vec3 beamWay(double turning) {
        double angle = Math.atan2(aim.z, aim.x) + Math.toRadians(-70 + Mth.clamp(turning, 0, 30) * 140 / 30);
        return new Vec3(Math.cos(angle), 0, Math.sin(angle));
    }

    private void end(int breath, int opening) {
        attack = Attack.NONE;
        open = Math.max(open, opening);
        setNoGravity(false);
        // at night he strings two together before drawing breath
        if (phase == 2 && ++chain < 2) {
            rest = 5;
        } else {
            chain = 0;
            rest = opening + (phase == 2 ? 6 : breath);
        }
    }

    // ---- what the blows touch ----

    private List<Player> foes(double reach) {
        return level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(reach),
                p -> p.isAlive() && !p.isCreative() && !p.isSpectator());
    }

    private List<LivingEntity> marks(double reach) {
        List<LivingEntity> marks = new ArrayList<>(foes(reach));
        LivingEntity target = getTarget();
        if (target != null && target.isAlive() && !(target instanceof Player)) marks.add(target);
        return marks;
    }

    private boolean blow(LivingEntity foe, float power, boolean parry) {
        float damage = (float) getAttributeValue(Attributes.ATTACK_DAMAGE) * power;
        foe.invulnerableTime = 0;
        boolean[] landed = new boolean[1];
        Runnable strike = () -> landed[0] = foe.hurt(damageSources().mobAttack(this), damage);
        if (parry) strike.run();
        else Guard.unblockable(strike);
        return landed[0];
    }

    private static void shove(LivingEntity foe, Vec3 away, double force, double lift) {
        Vec3 flat = away.multiply(1, 0, 1).normalize();
        foe.setDeltaMovement(flat.x * force, lift, flat.z * force);
        foe.hurtMarked = true;
    }

    private void area(Vec3 at, double radius, float power, boolean parry) {
        for (LivingEntity foe : marks(32)) {
            Vec3 to = foe.position().subtract(at);
            if (to.multiply(1, 0, 1).length() <= radius && Math.abs(to.y) < 4) blow(foe, power, parry);
        }
    }

    private void cone(double reach, double cos, float power, boolean parry) {
        cone(position(), aim, reach, cos, power, parry);
    }

    private void cone(Vec3 from, Vec3 way, double reach, double cos, float power, boolean parry) {
        for (LivingEntity foe : marks(16)) {
            Vec3 flat = foe.position().subtract(from).multiply(1, 0, 1);
            if (flat.length() <= reach && Math.abs(foe.getY() - from.y) < 3
                    && (flat.lengthSqr() < 1 || flat.normalize().dot(way) >= cos)) {
                blow(foe, power, parry);
            }
        }
    }

    private void line(Vec3 from, Vec3 way, double start, double length, double half, float power) {
        for (LivingEntity foe : marks(20)) {
            Vec3 flat = foe.position().subtract(from).multiply(1, 0, 1);
            double along = flat.dot(way), across = flat.subtract(way.scale(along)).length();
            if (along > start && along <= length && across <= half) blow(foe, power, false);
        }
    }

    /** The three fissures, their fronts this far out. */
    private void lanes(double front) {
        for (LivingEntity foe : marks(20)) {
            if (!foe.onGround() || struck.contains(foe)) continue;
            Vec3 flat = foe.position().subtract(position()).multiply(1, 0, 1);
            for (int i = -1; i <= 1; i++) {
                Vec3 way = turned(aim, i * 25);
                double along = flat.dot(way), across = flat.subtract(way.scale(along)).length();
                if (Math.abs(along - front) <= 1 && across <= 0.9) {
                    struck.add(foe);
                    blow(foe, 1.2f, false);
                    break;
                }
            }
        }
    }

    public static Vec3 turned(Vec3 way, double degrees) {
        double angle = Math.atan2(way.z, way.x) + Math.toRadians(degrees);
        return new Vec3(Math.cos(angle), 0, Math.sin(angle));
    }

    private void shockRing(Vec3 centre, double radius) {
        for (LivingEntity foe : marks(16)) {
            double distance = foe.position().subtract(centre).multiply(1, 0, 1).length();
            if (foe.onGround() && !struck.contains(foe) && Math.abs(distance - radius) < 0.5) {
                struck.add(foe);
                blow(foe, 0.8f, false);
            }
        }
    }

    private void wave(double distance) {
        for (LivingEntity foe : marks(22)) {
            Vec3 flat = foe.position().subtract(position()).multiply(1, 0, 1);
            double along = flat.dot(aim), across = flat.subtract(aim.scale(along)).length();
            if (!struck.contains(foe) && Math.abs(along - distance) <= 0.8 && across <= 2 + distance * 0.1) {
                struck.add(foe);
                if (blow(foe, 1.4f, true)) shove(foe, aim, 1.4, 0.3);
            }
        }
    }

    private void delay(int ticks, Vec3 from, Vec3 way, byte shape, double reach, float power, boolean parry, Fx kind) {
        if (delayed.size() >= 12) delayed.remove(0);
        delayed.add(new Delayed(level().getGameTime() + ticks, from, way, shape, reach, power, parry, kind));
    }

    private void landDelayed() {
        long now = level().getGameTime();
        for (int i = delayed.size() - 1; i >= 0; i--) {
            Delayed d = delayed.get(i);
            if (now < d.at) continue;
            delayed.remove(i);
            fx(d.fx, d.from, d.way, (float) d.reach, 12, 0);
            sound(d.fx == Fx.FIRE ? SoundEvents.BLAZE_SHOOT : SoundEvents.TRIDENT_HIT, 1.5f, 1.4f);
            double cos = d.fx == Fx.EARTH ? 0.93 : d.fx == Fx.METAL ? 0.2 : 0.55;
            cone(d.from, d.way, d.reach, cos, d.power, d.parry);
        }
    }

    // ---- moving ----

    private void face(LivingEntity target) {
        Vec3 way = target.position().subtract(position()).multiply(1, 0, 1);
        if (way.lengthSqr() < 0.01) return;
        aim = way.normalize();
        float yaw = (float) (Math.toDegrees(Math.atan2(aim.z, aim.x)) - 90);
        setYRot(yaw);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
    }

    private void step(double speed) {
        setDeltaMovement(aim.x * speed, getDeltaMovement().y, aim.z * speed);
        hurtMarked = true;
    }

    private void blinkAround(LivingEntity target, double radius) {
        double angle = random.nextDouble() * Math.PI * 2;
        Vec3 from = position(), to = target.position().add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius);
        if (randomTeleport(to.x, to.y, to.z, false)) fx(Fx.STREAK, from, position().subtract(from), 1, 8, 0);
    }

    // ---- day to night ----

    public void beginTransition() {
        cancel();
        phase = 2;
        transition = TRANSITION;
        hub = position();
        posture = 0;
        stagger = open = hits = fortified = empowered = 0;
        setHealth(1);
        bar.setName(title(2));
        bar.setColor(BossEvent.BossBarColor.PURPLE);
        say("transition");
        pose("azure_wipe", false, 24);
        fx(Fx.FLASH, hub, aim, 1, 4, 0);
        sound(SoundEvents.BELL_BLOCK, 3, 0.6f);
        broadcastState(true);
    }

    private void transitionStep() {
        int t = TRANSITION - transition;
        transition--;
        getNavigation().stop();
        if (t < 8) step(-0.35);
        else setDeltaMovement(0, getDeltaMovement().y, 0);
        if (t == 24) {
            pose("azure_flowers", false, 40);
            fx(Fx.STARFALL, position(), aim, 4, 28, 0);
            sound(SoundEvents.AMETHYST_BLOCK_CHIME, 3, 0.6f);
            sound(SoundEvents.WARDEN_HEARTBEAT, 4, 0.7f);
        }
        if (t == 48) fx(Fx.FLOWERS, position(), aim, 1, 14, 0);
        if (t == 58) {
            fx(Fx.RING, position(), aim, 9, 18, 2);
            sound(SoundEvents.GENERIC_EXPLODE.value(), 3, 0.6f);
            for (LivingEntity foe : marks(12)) {
                Vec3 away = foe.position().subtract(position()).multiply(1, 0, 1);
                if (away.length() < 9) shove(foe, away, 0.9, 0.3);
            }
        }
        if (t >= 24) setHealth(Math.max(1, getMaxHealth() * (t - 24) / (TRANSITION - 25f)));
        if (transition == 0) {
            setHealth(getMaxHealth());
            rest = 10;
            chain = 0;
            nextQuintessence = level().getGameTime() + 240;
            broadcastState(true);
        }
    }

    private void cancel() {
        attack = Attack.NONE;
        delayed.clear();
        struck.clear();
        chain = 0;
        axe = false;
        held = null;
        setNoGravity(false);
        fx(Fx.CLEAR, position(), aim, 0, 1, 0);
        Choreo.send(this, Choreo.END, 1);
    }

    private void reset() {
        cancel();
        phase = 1;
        transition = stagger = open = hits = lonely = fortified = empowered = 0;
        posture = 0;
        greeted = false;
        quarry = null;
        setHealth(getMaxHealth());
        setTarget(null);
        bar.setName(title(1));
        bar.setColor(BossEvent.BossBarColor.BLUE);
        bar.removeAllPlayers();
        broadcastState(false);
        if (court != null) enthrone(court);
    }

    // ---- telling the players ----

    private void say(String line) {
        if (!(level() instanceof ServerLevel server)) return;
        for (ServerPlayer player : server.players()) {
            if (player.distanceToSqr(this) < 48 * 48 && player.connection.hasChannel(Effect.TYPE)) {
                player.displayClientMessage(Component.translatable("azure.immortalpath." + line), false);
            }
        }
    }

    private void updateBar() {
        if (tickCount % 5 != 0 && transition == 0) return;
        if (!(level() instanceof ServerLevel server)) return;
        bar.setProgress(Mth.clamp(getHealth() / getMaxHealth(), 0, 1));
        boolean fighting = greeted || phase == 2 || getHealth() < getMaxHealth();
        for (ServerPlayer player : server.players()) {
            if (fighting && isAlive() && player.distanceToSqr(this) < 48 * 48) bar.addPlayer(player);
            else bar.removePlayer(player);
        }
    }

    private void sound(SoundEvent sound, float volume, float pitch) {
        level().playSound(null, getX(), getY(), getZ(), sound, getSoundSource(), volume, pitch);
    }

    private void send(CustomPacketPayload payload, CustomPacketPayload.Type<?> type) {
        if (!(level() instanceof ServerLevel server)) return;
        for (ServerPlayer player : server.players()) {
            if (player.distanceToSqr(this) < 64 * 64 && player.connection.hasChannel(type)) {
                PacketDistributor.sendToPlayer(player, payload);
            }
        }
    }

    private void fx(Fx kind, Vec3 at, Vec3 way, float size, int ticks, int extra) {
        send(new Effect(getId(), kind.ordinal(), at, way, size, ticks, extra), Effect.TYPE);
    }

    private void broadcastState(boolean fighting) {
        send(new State(getId(), phase, transition, posture / MAX_POSTURE, stagger > 0,
                fighting && (greeted || phase == 2) && isAlive(), position()), State.TYPE);
    }

    private void pose(String move, boolean strike, int ticks) {
        Choreo.send(this, new Choreo.Cue(getId(), strike ? Choreo.POSE : Choreo.GATHER, move, 0, ticks, (byte) 0, 0, 0, 0,
                false, position(), aim, List.of()));
    }

    // ---- what is left behind ----

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
        // his own rewards take the place of an elder's ordinary writing
        drop(level, new ItemStack(Progression.THREE_FLOWERS_SEAL.get()));
        if (source.getEntity() instanceof Player player && !Cultivation.of(player).knows(Skills.Skill.AZURE_BODY)) {
            drop(level, new ItemStack(SectContent.manual(Skills.Skill.AZURE_BODY)));
        }
    }

    private void drop(ServerLevel level, ItemStack stack) {
        ItemEntity item = new ItemEntity(level, getX(), getY() + 0.5, getZ(), stack);
        item.setUnlimitedLifetime();
        level.addFreshEntity(item);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (court != null) tag.putLong("azure_court", court.asLong());
        tag.putBoolean("azure_waiting", waiting);
        tag.putInt("azure_phase", phase);
        tag.putBoolean("azure_rising", transition > 0);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("azure_court")) court = BlockPos.of(tag.getLong("azure_court"));
        waiting = court != null && tag.getBoolean("azure_waiting");
        phase = tag.getInt("azure_phase") == 2 ? 2 : 1;
        if (phase == 2) {
            bar.setName(title(2));
            bar.setColor(BossEvent.BossBarColor.PURPLE);
        }
        if (tag.getBoolean("azure_rising")) setHealth(getMaxHealth());
        setNoGravity(false);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        bar.removePlayer(player);
    }

    @Override
    public void remove(RemovalReason reason) {
        bar.removeAllPlayers();
        super.remove(reason);
    }

    // ---- payloads ----

    public enum Fx {
        COIL, CONE_WARN, SLASH, RUNES, FIRE, EARTH, METAL, LANES, FISSURES, FLASH_RING, CRATER, HEAL, CLAWS, SPIRAL,
        SHIELD, BURST, DANGER, RING, SHEEN, BREAK, ARMOR, CLONE, CLAW_SLASH, STREAK, RETICLE, DOME, CRESCENT,
        TWIN_RINGS, BEAM, STARFALL, FLOWERS, FLASH, CLEAR, PUNCH, PIERCE
    }

    public record Effect(int source, int kind, Vec3 at, Vec3 way, float size, int ticks, int extra)
            implements CustomPacketPayload {
        public static final Type<Effect> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "azure_fx"));
        public static final StreamCodec<FriendlyByteBuf, Effect> CODEC = StreamCodec.of(
                (buf, e) -> {
                    buf.writeVarInt(e.source);
                    buf.writeVarInt(e.kind);
                    buf.writeVec3(e.at);
                    buf.writeVec3(e.way);
                    buf.writeFloat(e.size);
                    buf.writeVarInt(e.ticks);
                    buf.writeInt(e.extra);
                },
                buf -> new Effect(buf.readVarInt(), buf.readVarInt(), buf.readVec3(), buf.readVec3(), buf.readFloat(),
                        buf.readVarInt(), buf.readInt()));

        @Override
        public Type<Effect> type() {
            return TYPE;
        }
    }

    /** Where the fight stands; repeated, so that a client that stops hearing it can clear everything. */
    public record State(int boss, int phase, int transition, float posture, boolean broken, boolean fighting, Vec3 at)
            implements CustomPacketPayload {
        public static final Type<State> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "azure_state"));
        public static final StreamCodec<FriendlyByteBuf, State> CODEC = StreamCodec.of(
                (buf, s) -> {
                    buf.writeVarInt(s.boss);
                    buf.writeByte(s.phase);
                    buf.writeVarInt(s.transition);
                    buf.writeFloat(s.posture);
                    buf.writeBoolean(s.broken);
                    buf.writeBoolean(s.fighting);
                    buf.writeVec3(s.at);
                },
                buf -> new State(buf.readVarInt(), buf.readByte(), buf.readVarInt(), buf.readFloat(), buf.readBoolean(),
                        buf.readBoolean(), buf.readVec3()));

        @Override
        public Type<State> type() {
            return TYPE;
        }
    }

    static void payloads(PayloadRegistrar registrar) {
        registrar.playToClient(Effect.TYPE, Effect.CODEC, (p, context) -> AzureTigerClient.accept(p));
        registrar.playToClient(State.TYPE, State.CODEC, (p, context) -> AzureTigerClient.accept(p));
    }
}
