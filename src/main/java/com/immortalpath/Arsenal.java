package com.immortalpath;

import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.component.CustomModelData;
import net.neoforged.neoforge.network.PacketDistributor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.ItemAbility;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

/**
 * The mortal armoury. Each weapon has its own trait; what a weapon trains and which art it unlocks
 * comes from its {@link Mastery.Weapon} kind, so later arts only need a new kind or a new branch there.
 */
public class Arsenal {
    /** Anything that counts towards a weapon mastery. */
    public interface Armament {
        Mastery.Weapon kind();
    }

    /** Ticks after raising a jian during which a blow is parried and answered. */
    public static final int PARRY_WINDOW = 10;

    // ---- afflictions ----
    private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, ImmortalPath.MODID);

    public static final DeferredHolder<MobEffect, MobEffect> BLEEDING = EFFECTS.register("bleeding", Bleeding::new);
    public static final DeferredHolder<MobEffect, MobEffect> SUNDERED = EFFECTS.register("sundered",
            () -> new Affliction(0x9A7B4F).addAttributeModifier(Attributes.ARMOR, id("sundered"), -0.3,
                    AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    public static final DeferredHolder<MobEffect, MobEffect> STUNNED = EFFECTS.register("stunned",
            () -> new Affliction(0xE8D44D)
                    .addAttributeModifier(Attributes.MOVEMENT_SPEED, id("stunned_speed"), -0.9,
                            AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
                    .addAttributeModifier(Attributes.ATTACK_DAMAGE, id("stunned_damage"), -0.5,
                            AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));

    /** Set alight by the Ghost Devil's second life: what is held and worn wears half as fast again. */
    public static final DeferredHolder<MobEffect, MobEffect> SCORCHED = EFFECTS.register("scorched",
            () -> new Affliction(0xFF5A14));

    // ---- melee ----
    public static final DeferredItem<Blade> IRON_FAN = weapon("iron_fan", Fan::new);
    public static final DeferredItem<Blade> UMBRELLA = weapon("oil_umbrella", Umbrella::new);
    public static final DeferredItem<Blade> JIAN = weapon("jian", Jian::new);
    public static final DeferredItem<Blade> DAO = weapon("dao",
            () -> new Blade(Mastery.Weapon.SWORD, 3, -2.4f, 0, true, BLEEDING, 80));
    public static final DeferredItem<Blade> GREAT_SABRE = weapon("great_sabre",
            () -> new Blade(Mastery.Weapon.SWORD, 7, -3.2f, 0, false, SUNDERED, 100));
    public static final DeferredItem<Blade> TWIN_DAGGERS = weapon("twin_daggers",
            () -> new Blade(Mastery.Weapon.SWORD, 1, -1.4f, 0, false, null, 0));
    public static final DeferredItem<Blade> GUANDAO = weapon("guandao", Guandao::new);
    public static final DeferredItem<Blade> IRON_STAFF = weapon("iron_staff",
            () -> new Blade(Mastery.Weapon.SPEAR, 2, -2.2f, 1.0, false, STUNNED, 25));

    /** The Thunder Lord's own blade, taken only from him. */
    public static final DeferredItem<Blade> THUNDER_GREATSWORD = weapon("thunder_greatsword",
            () -> new Blade(Mastery.Weapon.SWORD, 8, -3.1f, 0.75, false, STUNNED, 15));

    /** The Azure Tiger's gauntlets: fists that guard as well as strike. */
    public static final DeferredItem<Blade> AZURE_GAUNTLETS = weapon("azure_gauntlets",
            () -> new Blade(Mastery.Weapon.SWORD, 4, -1.8f, 0, false, SUNDERED, 40));

    /** The Ghost Devil's pipa, which is also her sword. */
    public static final DeferredItem<Blade> SPIRIT_PIPA = weapon("spirit_pipa", SpiritPipa::new);
    /** What she carries in her third life. */
    public static final DeferredItem<Blade> BONE_GREATSWORD = weapon("white_bone_greatsword",
            () -> new Blade(Mastery.Weapon.SWORD, 8, -3.1f, 0.75, false, BLEEDING, 80));

    /** Suruhtra's blade: the weapon art key looses a crescent of flame, or sneaking, leaps back behind magma. */
    public static final DeferredItem<Blade> MOLTEN_GREATSWORD = weapon("molten_greatsword",
            () -> new Burning(Mastery.Weapon.SWORD, 10, -3.2f, 0.75));
    /** Forged from a magma core: a long reach that sets alight. */
    public static final DeferredItem<Blade> CINDERHEART_SPEAR = weapon("cinderheart_spear",
            () -> new Burning(Mastery.Weapon.SPEAR, 5, -2.6f, 1.25));

    /** The Sealed Celestial's long sword, which lay across his knees for an age. */
    public static final DeferredItem<Blade> GLACIAL_SWORD = weapon("glacial_celestial_sword",
            () -> new Blade(Mastery.Weapon.SWORD, 12, -2.4f, 1.0, true, MobEffects.MOVEMENT_SLOWDOWN, 60));

    /** A blade that leaves what it strikes burning. */
    static class Burning extends Blade {
        Burning(Mastery.Weapon kind, int damage, float speed, double reach) {
            super(kind, damage, speed, reach, false, null, 0);
        }

        @Override
        public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
            target.igniteForSeconds(5);
            return true;
        }

        @Override
        public void appendHoverText(ItemStack stack, Item.TooltipContext context, java.util.List<Component> lines,
                                    net.minecraft.world.item.TooltipFlag flag) {
            lines.add(Component.translatable(getDescriptionId() + ".hint"));
        }
    }

    // ---- ranged ----
    public static final DeferredItem<ThrowingKnife> THROWING_KNIFE =
            SectContent.ITEMS.register("throwing_knife", ThrowingKnife::new);
    public static final DeferredItem<SleeveDarts> SLEEVE_DARTS =
            SectContent.ITEMS.register("sleeve_darts", SleeveDarts::new);
    public static final DeferredItem<Item> SLEEVE_DART = SectContent.ITEMS.registerSimpleItem("sleeve_dart");

    public static final DeferredHolder<EntityType<?>, EntityType<FlyingBlade>> FLYING_KNIFE = projectile("flying_knife");
    public static final DeferredHolder<EntityType<?>, EntityType<FlyingBlade>> FLYING_DART = projectile("flying_dart");

    private static DeferredItem<Blade> weapon(String name, Supplier<Blade> factory) {
        return SectContent.ITEMS.register(name, factory);
    }

    private static DeferredHolder<EntityType<?>, EntityType<FlyingBlade>> projectile(String name) {
        return SectContent.ENTITIES.register(name, () -> EntityType.Builder.<FlyingBlade>of(FlyingBlade::new, MobCategory.MISC)
                .sized(0.3f, 0.3f).clientTrackingRange(4).updateInterval(10).build(name));
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, path);
    }

    static void register(IEventBus modBus) {
        EFFECTS.register(modBus);
    }

    /** Parrying, the umbrella's guard and the dagger's backstab. */
    @SubscribeEvent
    public static void onDamage(LivingIncomingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        DamageSource source = event.getSource();
        if (victim.level().isClientSide || source.is(AzureTiger.SEVERING)) return;

        if (source.getDirectEntity() instanceof Player attacker
                && attacker.getMainHandItem().is(TWIN_DAGGERS.get()) && behind(attacker, victim)) {
            event.setAmount(event.getAmount() * 1.5f);
        }

        if (!(victim instanceof Player player) || !player.isUsingItem() || !inFront(player, source)) return;
        ItemStack held = player.getUseItem();
        boolean shot = source.getDirectEntity() instanceof Projectile;
        if (held.is(UMBRELLA.get())) {
            if (shot) {
                event.setCanceled(true);
                chime(player, SoundEvents.WOOL_HIT, 1.2f);
            } else {
                event.setAmount(event.getAmount() * 0.4f);
            }
        } else if (held.is(JIAN.get())) {
            if (!shot && player.getTicksUsingItem() <= PARRY_WINDOW
                    && source.getDirectEntity() instanceof LivingEntity attacker) {
                event.setCanceled(true);
                attacker.hurt(player.damageSources().playerAttack(player), 8);
                attacker.addEffect(new MobEffectInstance(STUNNED, 30), player);
                chime(player, SoundEvents.ANVIL_LAND, 1.8f);
            } else {
                event.setAmount(event.getAmount() * 0.5f);
            }
        }
    }

    private static boolean behind(LivingEntity attacker, LivingEntity victim) {
        Vec3 facing = Vec3.directionFromRotation(0, victim.getYRot());
        Vec3 to = attacker.position().subtract(victim.position());
        return facing.dot(new Vec3(to.x, 0, to.z).normalize()) < -0.3;
    }

    private static boolean inFront(Player player, DamageSource source) {
        Vec3 from = source.getSourcePosition();
        if (from == null) return false;
        Vec3 to = from.subtract(player.position());
        Vec3 facing = Vec3.directionFromRotation(0, player.getYRot());
        return facing.dot(new Vec3(to.x, 0, to.z).normalize()) > 0.2;
    }

    private static void chime(Player player, SoundEvent sound, float pitch) {
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundSource.PLAYERS, 0.8f, pitch);
    }

    public static class Affliction extends MobEffect {
        protected Affliction(int colour) {
            super(MobEffectCategory.HARMFUL, colour);
        }
    }

    public static class Bleeding extends Affliction {
        Bleeding() {
            super(0xB0202A);
        }

        @Override
        public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
            return duration % 20 == 0;
        }

        @Override
        public boolean applyEffectTick(LivingEntity entity, int amplifier) {
            entity.hurt(entity.damageSources().magic(), 1 + amplifier);
            if (entity.level() instanceof ServerLevel level) {
                level.sendParticles(ParticleTypes.DAMAGE_INDICATOR, entity.getX(), entity.getY() + 1, entity.getZ(),
                        3, 0.2, 0.3, 0.2, 0.05);
            }
            return true;
        }
    }

    /** A melee weapon: damage and speed on top of iron, extra reach, and an affliction on a hit. */
    public static class Blade extends SwordItem implements Armament {
        private final Mastery.Weapon kind;
        private final boolean sweeps;
        private final Holder<MobEffect> affliction;
        private final int ticks;

        Blade(Mastery.Weapon kind, int damage, float speed, double reach, boolean sweeps,
              Holder<MobEffect> affliction, int ticks) {
            super(Tiers.IRON, properties(damage, speed, reach));
            this.kind = kind;
            this.sweeps = sweeps;
            this.affliction = affliction;
            this.ticks = ticks;
        }

        private static Item.Properties properties(int damage, float speed, double reach) {
            var attributes = SwordItem.createAttributes(Tiers.IRON, damage, speed);
            if (reach > 0) {
                attributes = attributes.withModifierAdded(Attributes.ENTITY_INTERACTION_RANGE,
                        new AttributeModifier(id("weapon_reach"), reach, AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.MAINHAND);
            }
            return new Item.Properties().attributes(attributes);
        }

        @Override
        public Mastery.Weapon kind() {
            return kind;
        }

        @Override
        public boolean canPerformAction(ItemStack stack, ItemAbility ability) {
            return ability == ItemAbilities.SWORD_DIG || sweeps && ability == ItemAbilities.SWORD_SWEEP;
        }

        @Override
        public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
            if (affliction != null) target.addEffect(new MobEffectInstance(affliction, ticks), attacker);
            return true;
        }
    }

    /**
     * Two weapons in one. As a pipa, right-click plucks a wave of sound that drinks a little life. As the crimson
     * sword it strikes fast, with notes circling that sting and burn. Sneak and right-click changes it, since a plain
     * tap of right-click is the parry.
     */
    public static class SpiritPipa extends Blade {
        public static final int COST = 8, COOLDOWN = 20;
        private static final double REACH = 14;

        SpiritPipa() {
            super(Mastery.Weapon.SWORD, 3, -1.8f, 0, false, null, 0);
        }

        public static boolean sword(ItemStack stack) {
            CustomModelData data = stack.get(DataComponents.CUSTOM_MODEL_DATA);
            return data != null && data.value() == 1;
        }

        @Override
        public Component getName(ItemStack stack) {
            return sword(stack) ? Component.translatable("item.immortalpath.spirit_pipa.sword") : super.getName(stack);
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (player.isShiftKeyDown()) {
                if (!level.isClientSide) {
                    stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(sword(stack) ? 0 : 1));
                    level.playSound(null, player.getX(), player.getY(), player.getZ(),
                            sword(stack) ? SoundEvents.FIRECHARGE_USE : SoundEvents.NOTE_BLOCK_GUITAR.value(),
                            SoundSource.PLAYERS, 1f, 1.2f);
                }
                return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
            }
            if (sword(stack)) return InteractionResultHolder.pass(stack);
            if (player.getCooldowns().isOnCooldown(this)) return InteractionResultHolder.fail(stack);
            if (!level.isClientSide) {
                Cultivation c = Cultivation.of(player);
                if (c.energy < COST && !player.isCreative()) {
                    player.displayClientMessage(Component.translatable("msg.immortalpath.pipa_no_qi"), true);
                    return InteractionResultHolder.fail(stack);
                }
                if (!player.isCreative()) {
                    c.energy -= COST;
                    Network.sync(player);
                }
                pluck(player);
            }
            player.getCooldowns().addCooldown(this, COOLDOWN);
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }

        /** A wave of sound along the eye: everything in its road is cut, and a little of it comes back. */
        static void pluck(Player player) {
            if (!(player.level() instanceof ServerLevel level)) return;
            Vec3 way = player.getLookAngle().multiply(1, 0, 1).normalize();
            float damage = 6 + Cultivation.of(player).realm().ordinal() * 1.5f;
            boolean drank = false;
            for (LivingEntity other : level.getEntitiesOfClass(LivingEntity.class,
                    player.getBoundingBox().inflate(REACH, 3, REACH), e -> e != player && e.isAlive()
                            && !player.isAlliedTo(e) && player.hasLineOfSight(e))) {
                Vec3 flat = other.position().subtract(player.position()).multiply(1, 0, 1);
                double along = flat.dot(way), across = flat.subtract(way.scale(along)).length();
                if (along > 0 && along <= REACH && across <= 1.2 + other.getBbWidth() / 2
                        && !(other instanceof Player friend && !player.canHarmPlayer(friend))) {
                    drank |= other.hurt(player.damageSources().playerAttack(player), damage);
                }
            }
            if (drank) player.heal(1);
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.NOTE_BLOCK_GUITAR.value(),
                    SoundSource.PLAYERS, 1.5f, 1.1f);
            var wave = new GhostDevil.Effect(player.getId(), GhostDevil.Fx.SOUNDWAVE.ordinal(), player.position(), way,
                    (float) REACH, (int) REACH, 0);
            for (ServerPlayer watcher : level.players()) {
                if (watcher.distanceToSqr(player) < 48 * 48 && watcher.connection.hasChannel(GhostDevil.Effect.TYPE)) {
                    PacketDistributor.sendToPlayer(watcher, wave);
                }
            }
        }

        @Override
        public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
            if (sword(stack) && attacker instanceof Player player && target.isAlive()) {
                // the circling notes add their sting to the cut
                target.invulnerableTime = 0;
                target.hurt(player.damageSources().indirectMagic(player, player), 2);
                target.igniteForSeconds(2);
            }
            return true;
        }
    }

    /** Right-click throws a blade of wind that shoves its target away. */
    static class Fan extends Blade {
        Fan() {
            super(Mastery.Weapon.FAN, 1, -1.8f, 0, false, null, 0);
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (level instanceof ServerLevel server) {
                Vec3 start = player.getEyePosition();
                Vec3 look = player.getLookAngle();
                for (double d = 1; d <= 9; d += 0.5) {
                    Vec3 at = start.add(look.scale(d));
                    BlockPos block = BlockPos.containing(at);
                    if (!level.getBlockState(block).getCollisionShape(level, block).isEmpty()) break;
                    server.sendParticles(ParticleTypes.SWEEP_ATTACK, at.x, at.y, at.z, 1, 0, 0, 0, 0);
                    var hit = level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(0.8),
                            e -> e != player && e.isAlive());
                    if (!hit.isEmpty()) {
                        LivingEntity target = hit.get(0);
                        if (target.hurt(player.damageSources().playerAttack(player), 4)) {
                            target.knockback(1.0, -look.x, -look.z);
                        }
                        break;
                    }
                }
                chime(player, SoundEvents.PHANTOM_FLAP, 1.8f);
                player.getCooldowns().addCooldown(this, 40);
                stack.hurtAndBreak(1, player, hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
    }

    /** Held with right-click: raise a guard. */
    abstract static class Guard extends Blade {
        Guard(Mastery.Weapon kind, int damage, float speed, boolean sweeps) {
            super(kind, damage, speed, 0, sweeps, null, 0);
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            player.startUsingItem(hand);
            return InteractionResultHolder.consume(player.getItemInHand(hand));
        }

        @Override
        public UseAnim getUseAnimation(ItemStack stack) {
            return UseAnim.BLOCK;
        }

        @Override
        public int getUseDuration(ItemStack stack, LivingEntity user) {
            return 72000;
        }
    }

    static class Jian extends Guard {
        Jian() {
            super(Mastery.Weapon.SWORD, 3, -2.2f, true);
        }
    }

    /** Opened, it turns arrows aside and slows a fall. Closed, it strikes like a short sword. */
    static class Umbrella extends Guard {
        Umbrella() {
            super(Mastery.Weapon.UMBRELLA, 2, -2.4f, false);
        }

        @Override
        public void onUseTick(Level level, LivingEntity user, ItemStack stack, int remaining) {
            Vec3 motion = user.getDeltaMovement();
            if (motion.y < -0.12) {
                user.setDeltaMovement(motion.x, -0.12, motion.z);
                user.fallDistance = 0;
            }
        }
    }

    /** A hit sweeps on through everything beside the target. */
    static class Guandao extends Blade {
        Guandao() {
            super(Mastery.Weapon.SPEAR, 5, -3.0f, 1.5, false, null, 0);
        }

        @Override
        public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
            for (LivingEntity other : target.level().getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(2.5),
                    e -> e != attacker && e != target && e.isAlive())) {
                if (other.hurt(attacker.damageSources().mobAttack(attacker), 4)) {
                    other.knockback(0.8, attacker.getX() - other.getX(), attacker.getZ() - other.getZ());
                }
            }
            target.knockback(0.6, attacker.getX() - target.getX(), attacker.getZ() - target.getZ());
            return true;
        }
    }

    /** Thrown with a right-click; pins whatever it strikes. */
    public static class ThrowingKnife extends Item implements Armament {
        ThrowingKnife() {
            super(new Item.Properties().stacksTo(16));
        }

        @Override
        public Mastery.Weapon kind() {
            return Mastery.Weapon.BOW;
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (!level.isClientSide) {
                FlyingBlade.launch(FLYING_KNIFE.get(), player, stack.copyWithCount(1), 3.5, 1.8f);
                player.getCooldowns().addCooldown(this, 8);
                chime(player, SoundEvents.TRIDENT_THROW.value(), 1.8f);
                stack.consume(1, player);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
    }

    /** A hidden launcher strapped to the wrist. Each shot spends a dart and poisons what it hits. */
    public static class SleeveDarts extends Item implements Armament {
        SleeveDarts() {
            super(new Item.Properties().durability(300));
        }

        @Override
        public Mastery.Weapon kind() {
            return Mastery.Weapon.BOW;
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack launcher = player.getItemInHand(hand);
            ItemStack ammo = ItemStack.EMPTY;
            for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                ItemStack stack = player.getInventory().getItem(i);
                if (stack.is(SLEEVE_DART.get())) {
                    ammo = stack;
                    break;
                }
            }
            if (ammo.isEmpty() && !player.hasInfiniteMaterials()) {
                if (!level.isClientSide) {
                    player.displayClientMessage(Component.translatable("msg.immortalpath.no_darts"), true);
                }
                return InteractionResultHolder.fail(launcher);
            }
            if (!level.isClientSide) {
                FlyingBlade.launch(FLYING_DART.get(), player, new ItemStack(SLEEVE_DART.get()), 1.0, 3.0f);
                if (!player.hasInfiniteMaterials()) ammo.shrink(1);
                launcher.hurtAndBreak(1, player, hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
                player.getCooldowns().addCooldown(this, 10);
                chime(player, SoundEvents.DISPENSER_LAUNCH, 1.7f);
            }
            return InteractionResultHolder.sidedSuccess(launcher, level.isClientSide);
        }
    }

    /** A thrown knife or dart. It is an arrow underneath, so bow mastery and Hunting Star apply to it. */
    public static class FlyingBlade extends AbstractArrow {
        public FlyingBlade(EntityType<? extends AbstractArrow> type, Level level) {
            super(type, level);
        }

        private FlyingBlade(EntityType<? extends AbstractArrow> type, Player owner, ItemStack ammo) {
            super(type, owner, owner.level(), ammo, null);
        }

        static FlyingBlade launch(EntityType<FlyingBlade> type, Player owner, ItemStack ammo, double damage, float speed) {
            FlyingBlade blade = new FlyingBlade(type, owner, ammo);
            blade.setBaseDamage(damage);
            blade.pickup = owner.hasInfiniteMaterials() ? Pickup.CREATIVE_ONLY : Pickup.ALLOWED;
            blade.shootFromRotation(owner, owner.getXRot(), owner.getYRot(), 0, speed, 0.5f);
            owner.level().addFreshEntity(blade);
            return blade;
        }

        private boolean isDart() {
            return getType() == FLYING_DART.get();
        }

        /** What to draw in flight. */
        public ItemStack icon() {
            return getDefaultPickupItem();
        }

        @Override
        protected ItemStack getDefaultPickupItem() {
            return new ItemStack(isDart() ? SLEEVE_DART.get() : THROWING_KNIFE.get());
        }

        @Override
        protected void doPostHurtEffects(LivingEntity target) {
            super.doPostHurtEffects(target);
            target.addEffect(isDart() ? new MobEffectInstance(MobEffects.POISON, 80)
                    : new MobEffectInstance(STUNNED, 40), getEffectSource());
        }
    }
}
