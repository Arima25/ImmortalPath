package com.immortalpath;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.DeferredItem;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Inscribed talismans in three grades. Their strength grows with the inscriber's practice and, for those who walk
 * the Heaven path, with the path itself.
 */
public class Talismans {
    public enum Kind {
        CONCEALMENT("concealment_talisman", 60),
        THUNDER("thunder_break_talisman", 60),
        VAJRA("vajra_talisman", 200),
        SUBSTITUTE("substitute_talisman", 0),
        SWORD_LIGHT("sword_light_talisman", 30);

        public final String id;
        final int cooldown;

        Kind(String id, int cooldown) {
            this.id = id;
            this.cooldown = cooldown;
        }
    }

    /** The grades, by the prefix on the item's id. */
    private static final String[] GRADES = {"", "spirit_", "earth_"};
    private static final float[] STRENGTH = {1f, 1.4f, 1.9f};

    public static final Map<Kind, List<DeferredItem<Talisman>>> ITEMS = new EnumMap<>(Kind.class);
    public static final DeferredItem<Item> PAPER = SectContent.ITEMS.registerSimpleItem("talisman_paper");
    public static final DeferredItem<Item> BRUSH = SectContent.ITEMS.register("talisman_brush", Brush::new);

    static {
        for (Kind kind : Kind.values()) {
            List<DeferredItem<Talisman>> grades = new ArrayList<>();
            for (int tier = 0; tier < GRADES.length; tier++) {
                int grade = tier;
                grades.add(SectContent.ITEMS.register(GRADES[tier] + kind.id, () -> new Talisman(kind, grade)));
            }
            ITEMS.put(kind, grades);
        }
    }

    /** Loading this class registers the talismans. */
    static void register() {}

    public static DeferredItem<Talisman> item(Kind kind, int tier) {
        return ITEMS.get(kind).get(tier);
    }

    /** Practice with brush and talisman, on the same curve as weapon mastery. */
    public static int level(Cultivation c) {
        return Mastery.levelFor(c.social.way.script);
    }

    static void practise(Player player, int amount) {
        Cultivation c = Cultivation.of(player);
        int before = level(c);
        c.social.way.script = Math.min(Mastery.xpFor(Mastery.MAX_MASTERY), c.social.way.script + amount);
        if (level(c) > before) {
            player.displayClientMessage(Component.translatable("msg.immortalpath.inscription", level(c)), false);
        }
        if (player instanceof ServerPlayer) Network.sync(player);
    }

    static float strength(Player player, int tier) {
        Cultivation c = Cultivation.of(player);
        return STRENGTH[tier] * (1 + 0.04f * level(c)) * DaoPath.potency(c);
    }

    /** The brush stays on the table. */
    private static class Brush extends Item {
        Brush() {
            super(new Item.Properties().stacksTo(1));
        }

        @Override
        public boolean hasCraftingRemainingItem(ItemStack stack) {
            return true;
        }

        @Override
        public ItemStack getCraftingRemainingItem(ItemStack stack) {
            return stack.copyWithCount(1);
        }
    }

    public static class Talisman extends Item {
        public final Kind kind;
        public final int tier;

        Talisman(Kind kind, int tier) {
            super(new Item.Properties().stacksTo(16));
            this.kind = kind;
            this.tier = tier;
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            // the paper man waits for the killing blow
            if (kind == Kind.SUBSTITUTE) return InteractionResultHolder.pass(stack);
            if (!level.isClientSide) {
                invoke(player, kind, tier);
                player.getCooldowns().addCooldown(this, kind.cooldown);
                stack.consume(1, player);
                practise(player, 1);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
    }

    static void invoke(Player player, Kind kind, int tier) {
        switch (kind) {
            case CONCEALMENT -> conceal(player, tier);
            case THUNDER -> snare(player, tier);
            case VAJRA -> vajra(player, tier);
            case SWORD_LIGHT -> swordLight(player, tier);
            default -> { }
        }
    }

    private static boolean boss(LivingEntity entity) {
        Threat.Entry threat = Threat.of(entity);
        return threat != null && threat.rank() == Threat.Rank.BOSS;
    }

    private static void burst(Player player, net.minecraft.core.particles.ParticleOptions kind, Vec3 at, int count,
                              double spread) {
        if (player.level() instanceof ServerLevel level) {
            level.sendParticles(kind, at.x, at.y, at.z, count, spread, spread, spread, 0.02);
        }
    }

    // ---- concealment ----

    private static void conceal(Player player, int tier) {
        int ticks = Math.round(200 * strength(player, tier));
        player.addEffect(new MobEffectInstance(MortalWares.CONCEALED, ticks, 0, false, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, ticks, 0, false, false, false));
        for (Mob mob : player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(32),
                m -> m.getTarget() == player && !boss(m))) {
            mob.setTarget(null);
            mob.getNavigation().stop();
        }
        burst(player, ParticleTypes.WHITE_ASH, player.position().add(0, 1, 0), 60, 0.5);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ILLUSIONER_MIRROR_MOVE,
                SoundSource.PLAYERS, 0.6f, 1.4f);
    }

    static void reveal(Player player) {
        if (!player.hasEffect(MortalWares.CONCEALED)) return;
        player.removeEffect(MortalWares.CONCEALED);
        player.removeEffect(MobEffects.INVISIBILITY);
    }

    @SubscribeEvent
    public static void onTarget(LivingChangeTargetEvent event) {
        LivingEntity target = event.getNewAboutToBeSetTarget();
        if (target != null && target.hasEffect(MortalWares.CONCEALED) && !boss(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onStep(PlayLevelSoundEvent.AtEntity event) {
        if (event.getSound() != null && event.getEntity() instanceof LivingEntity walker
                && walker.hasEffect(MortalWares.CONCEALED)
                && event.getSound().value().getLocation().getPath().endsWith(".step")) event.setCanceled(true);
    }

    // ---- thunder-break ----

    private record Snare(ServerLevel level, Vec3 at, long due, UUID owner, float power) {}

    private static final List<Snare> SNARES = new ArrayList<>();
    private static final int DELAY = 20, MOST_SNARES = 32;

    private static void snare(Player player, int tier) {
        if (!(player.level() instanceof ServerLevel level) || SNARES.size() >= MOST_SNARES) return;
        Vec3 eye = player.getEyePosition();
        Vec3 end = reach(player, 24);
        snare(level, player, eye, end, tier);
    }

    private static void snare(ServerLevel level, Player player, Vec3 eye, Vec3 end, int tier) {
        LivingEntity marked = null;
        double near = Double.MAX_VALUE;
        for (LivingEntity target : along(player, eye, end, 0.6)) {
            double d = target.distanceToSqr(eye);
            if (d < near) {
                near = d;
                marked = target;
            }
        }
        Vec3 at = marked != null ? marked.position() : end;
        SNARES.add(new Snare(level, at, level.getGameTime() + DELAY, player.getUUID(), strength(player, tier)));
        for (int i = 1; i <= 12; i++) {
            burst(player, ParticleTypes.ELECTRIC_SPARK, eye.lerp(at, i / 12.0), 2, 0.05);
        }
        for (int i = 0; i < 24; i++) {
            double a = i * Math.PI / 12;
            burst(player, ParticleTypes.END_ROD, at.add(Math.cos(a) * 3, 0.15, Math.sin(a) * 3), 1, 0);
        }
        level.playSound(null, at.x, at.y, at.z, SoundEvents.TRIDENT_THUNDER.value(), SoundSource.PLAYERS, 0.5f, 2f);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (SNARES.isEmpty()) return;
        List<Snare> due = new ArrayList<>();
        for (Iterator<Snare> it = SNARES.iterator(); it.hasNext(); ) {
            Snare snare = it.next();
            if (snare.level.getGameTime() < snare.due) continue;
            it.remove();
            due.add(snare);
        }
        for (Snare snare : due) {
            Player owner = snare.level.getPlayerByUUID(snare.owner);
            if (owner != null) strike(owner, snare.at, snare.power);
        }
    }

    private static void strike(Player owner, Vec3 at, float power) {
        ServerLevel level = (ServerLevel) owner.level();
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt != null) {
            bolt.moveTo(at);
            bolt.setVisualOnly(true);
            level.addFreshEntity(bolt);
        }
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(3, 2, 3),
                e -> harms(owner, e))) {
            if (!target.hurt(owner.damageSources().indirectMagic(owner, owner), 8 * power)) continue;
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 6));
            MortalWares.strain(target, 30 * power);
        }
    }

    private static boolean harms(Player owner, LivingEntity target) {
        return target != owner && target.isAlive() && (!(target instanceof Player other) || owner.canHarmPlayer(other));
    }

    /** Where the eye comes to rest within a distance: a wall, or the far end. */
    private static Vec3 reach(Player player, double distance) {
        Vec3 eye = player.getEyePosition();
        return player.level().clip(new ClipContext(eye, eye.add(player.getLookAngle().scale(distance)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getLocation();
    }

    private static List<LivingEntity> along(Player player, Vec3 from, Vec3 to, double width) {
        return player.level().getEntitiesOfClass(LivingEntity.class, new AABB(from, to).inflate(width + 1),
                e -> harms(player, e) && e.getBoundingBox().inflate(width).clip(from, to).isPresent());
    }

    // ---- vajra ----

    private static final String HITS = "ip_vajra_hits", POOL = "ip_vajra_pool", UNTIL = "ip_vajra_until";

    private static void vajra(Player player, int tier) {
        CompoundTag data = player.getPersistentData();
        data.putInt(HITS, tier == 0 ? 1 : 2);
        data.putFloat(POOL, 12 * strength(player, tier));
        data.putLong(UNTIL, player.level().getGameTime() + 1200);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BEACON_ACTIVATE,
                SoundSource.PLAYERS, 0.8f, 1.8f);
    }

    static boolean shielded(Player player) {
        CompoundTag data = player.getPersistentData();
        return data.getInt(HITS) > 0 && data.getFloat(POOL) > 0 && player.level().getGameTime() < data.getLong(UNTIL);
    }

    /** After the roll and the parry have had their say. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity().level().isClientSide) return;
        // a concealed blade is revealed by its own blow
        if (event.getSource().getEntity() instanceof Player attacker && attacker != event.getEntity()) reveal(attacker);
        if (!(event.getEntity() instanceof Player player) || !shielded(player)
                || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                || event.getSource().is(AzureTiger.SEVERING)) return;
        CompoundTag data = player.getPersistentData();
        float taken = Math.min(event.getAmount(), data.getFloat(POOL));
        data.putFloat(POOL, data.getFloat(POOL) - taken);
        if (event.getAmount() >= 4) data.putInt(HITS, data.getInt(HITS) - 1);
        burst(player, ParticleTypes.WAX_ON, player.position().add(0, 1, 0), 24, 0.6);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.SHIELD_BLOCK,
                SoundSource.PLAYERS, 1f, 1.4f);
        if (taken >= event.getAmount()) event.setCanceled(true);
        else event.setAmount(event.getAmount() - taken);
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 4 != 0 || !shielded(player)) return;
        double a = player.tickCount * 0.25;
        for (int i = 0; i < 2; i++) {
            burst(player, ParticleTypes.WAX_ON,
                    player.position().add(Math.cos(a + i * Math.PI), 1, Math.sin(a + i * Math.PI)), 1, 0);
        }
    }

    // ---- substitute paper man ----

    private static final String READY = "ip_substitute_ready";

    /** The best paper man in the hands or on the belt. */
    static ItemStack paperMan(Player player) {
        ItemStack best = ItemStack.EMPTY;
        List<ItemStack> held = new ArrayList<>(player.getInventory().items.subList(0, 9));
        held.addAll(player.getInventory().offhand);
        for (ItemStack stack : held) {
            if (stack.getItem() instanceof Talisman t && t.kind == Kind.SUBSTITUTE
                    && (best.isEmpty() || t.tier > ((Talisman) best.getItem()).tier)) best = stack;
        }
        return best;
    }

    /** Ahead of everything that answers a death, regression included. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)
                || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        CompoundTag data = player.getPersistentData();
        long now = player.level().getGameTime();
        ItemStack stack = paperMan(player);
        if (stack.isEmpty() || now < data.getLong(READY)) return;
        int tier = ((Talisman) stack.getItem()).tier;
        event.setCanceled(true);
        stack.shrink(1);
        data.putLong(READY, now + 6000 - 1200L * tier);
        showRecharge(player, 6000 - 1200 * tier);
        player.setHealth(player.getMaxHealth() * Math.min(0.6f, 0.1f + 0.1f * strength(player, tier)));
        player.clearFire();
        player.invulnerableTime = 20;
        // what is left behind: a figure of paper, falling apart
        for (int i = 0; i < 14; i++) burst(player, ParticleTypes.WHITE_ASH, player.position().add(0, i * 0.13, 0), 8, 0.15);
        burst(player, ParticleTypes.POOF, player.position().add(0, 1, 0), 20, 0.3);
        blinkBack(player, 6);
        burst(player, ParticleTypes.REVERSE_PORTAL, player.position().add(0, 1, 0), 30, 0.3);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.TOTEM_USE,
                SoundSource.PLAYERS, 0.5f, 1.6f);
        player.displayClientMessage(Component.translatable("msg.immortalpath.substitute"), false);
        practise(player, 5);
    }

    /** The recharge is shared by every grade, and item cooldowns are what the client is told of. */
    private static void showRecharge(Player player, int ticks) {
        for (var item : ITEMS.get(Kind.SUBSTITUTE)) player.getCooldowns().addCooldown(item.get(), ticks);
    }

    /** Item cooldowns are not saved, so a recharge still running is shown again. */
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        long left = event.getEntity().getPersistentData().getLong(READY) - event.getEntity().level().getGameTime();
        if (left > 0) showRecharge(event.getEntity(), (int) left);
    }

    private static void blinkBack(ServerPlayer player, int distance) {
        Vec3 back = Vec3.directionFromRotation(0, player.getYRot()).scale(-1);
        for (int d = distance; d > 0; d--) {
            Vec3 to = player.position().add(back.scale(d));
            for (int lift = 0; lift <= 2; lift++) {
                Vec3 at = to.add(0, lift, 0);
                AABB body = player.getBoundingBox().move(at.subtract(player.position()));
                BlockPos below = BlockPos.containing(at.x, at.y - 0.6, at.z);
                if (player.level().noCollision(player, body) && !player.level().getBlockState(below).isAir()
                        && !player.level().containsAnyLiquid(body)) {
                    player.teleportTo(at.x, at.y, at.z);
                    return;
                }
            }
        }
    }

    // ---- sword-light ----

    private static void swordLight(Player player, int tier) {
        Vec3 from = player.getEyePosition().add(0, -0.3, 0);
        Vec3 to = reach(player, 16);
        float power = strength(player, tier);
        ItemStack weapon = player.getMainHandItem();
        boolean fire = weapon.is(Arsenal.MOLTEN_GREATSWORD.get()) || weapon.getEnchantmentLevel(
                player.level().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                        .getOrThrow(Enchantments.FIRE_ASPECT)) > 0;
        slash(player, from, to, power, fire);
    }

    /** Cast from the muzzle, preserving the loader's grade, PvP rules and attribution. */
    static boolean project(ServerLevel level, BlockPos pos, Direction face, Player owner, Talisman talisman) {
        Vec3 ray = Vec3.atLowerCornerOf(face.getNormal());
        Vec3 start = pos.getCenter().add(ray.scale(0.501));
        Vec3 end = level.clip(new ClipContext(start, start.add(ray.scale(talisman.kind == Kind.THUNDER ? 24 : 16)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner)).getLocation();
        switch (talisman.kind) {
            case SWORD_LIGHT -> slash(owner, start, end, strength(owner, talisman.tier), false);
            case THUNDER -> {
                if (SNARES.size() >= MOST_SNARES) return false;
                snare(level, owner, start, end, talisman.tier);
            }
            case VAJRA, CONCEALMENT -> {
                Player target = level.getEntitiesOfClass(Player.class, new AABB(start, end).inflate(0.6),
                        p -> p.isAlive() && !p.isSpectator() && p.getBoundingBox().inflate(0.5).clip(start, end).isPresent())
                        .stream().min(java.util.Comparator.comparingDouble(p -> p.distanceToSqr(start))).orElse(null);
                if (target == null) return false;
                invoke(target, talisman.kind, talisman.tier);
                Formations.arc(level, start, target.getEyePosition(), 0x9ff4ff);
            }
            default -> { return false; }
        }
        return true;
    }

    private static void slash(Player player, Vec3 from, Vec3 to, float power, boolean fire) {
        for (LivingEntity target : along(player, from, to, 0.7)) {
            // it runs down the fleeing and the called-up alike
            boolean fleeing = target.getDeltaMovement().multiply(1, 0, 1)
                    .dot(target.position().subtract(from).multiply(1, 0, 1).normalize()) > 0.08;
            float damage = 10 * power * (fleeing || target.getTags().contains(GhostHorde.TAG) ? 1.5f : 1);
            if (target.hurt(player.damageSources().indirectMagic(player, player), damage) && fire) {
                target.igniteForSeconds(4);
            }
        }
        Formations.arc(player.level(), from.add(to.subtract(from).normalize()), to, fire ? 0xffa060 : 0xe8f0ff);
        player.level().playSound(null, from.x, from.y, from.z, SoundEvents.PLAYER_ATTACK_SWEEP,
                SoundSource.PLAYERS, 1f, 1.6f);
    }

    // ---- practice and cleanup ----

    @SubscribeEvent
    public static void onCrafted(PlayerEvent.ItemCraftedEvent event) {
        if (event.getEntity().level().isClientSide || !(event.getCrafting().getItem() instanceof Talisman talisman)) return;
        practise(event.getEntity(), 5 * (talisman.tier + 1) * Math.max(1, event.getCrafting().getCount()));
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        SNARES.clear();
    }
}
