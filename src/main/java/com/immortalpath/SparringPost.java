package com.immortalpath;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import org.joml.Vector3f;

/**
 * A straw post to practise against in the cave abode. Left alone it only takes blows; set sparring, it swings in
 * turn a blow that can be parried (white) and one that cannot (red), with the warning Intent Sight reads.
 * It never dies, never kills and teaches nothing: no insight, mastery or healing comes from it.
 */
public class SparringPost {
    /** Ticks between swings, the wind-up of each, and how many posts one abode holds. */
    public static final int EVERY = 50, WINDUP = 20, MOST = 3;
    private static final double REACH = 3.5;
    /** Its own damage type, so that a parry can be practised on peaceful too. */
    static final ResourceKey<DamageType> BLOW = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "sparring"));

    public static final DeferredHolder<EntityType<?>, EntityType<Dummy>> TYPE = SectContent.ENTITIES.register(
            "sparring_post", () -> EntityType.Builder.of(Dummy::new, MobCategory.MISC)
                    .sized(0.6f, 1.95f).clientTrackingRange(8).build("sparring_post"));
    public static final DeferredItem<PostItem> ITEM = SectContent.ITEMS.register("sparring_post", () -> new PostItem());

    static void register(IEventBus modBus) {
        modBus.addListener((EntityAttributeCreationEvent event) -> event.put(TYPE.get(), Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 1000).add(Attributes.KNOCKBACK_RESISTANCE, 1).build()));
    }

    static boolean isPost(Entity entity) {
        return entity instanceof Dummy;
    }

    public static class PostItem extends Item {
        private final boolean outdoor;

        public PostItem() {
            this(false);
        }

        PostItem(boolean outdoor) {
            super(new Item.Properties().stacksTo(MOST));
            this.outdoor = outdoor;
        }

        @Override
        public InteractionResult useOn(UseOnContext context) {
            Level level = context.getLevel();
            Player player = context.getPlayer();
            if (player == null) return InteractionResult.PASS;
            if (!(level instanceof ServerLevel server)) return InteractionResult.SUCCESS;
            if (!outdoor && !Artifact.inside(player)) return refuse(player, "post_only_sanctum");
            BlockPos at = context.getClickedPos().relative(context.getClickedFace());
            if (server.getEntitiesOfClass(Dummy.class, new AABB(at).inflate(32)).size() >= MOST) {
                return refuse(player, "post_cap");
            }
            if (SectCourt.forbidsDevice(level, at, player) || !level.getBlockState(at).canBeReplaced()
                    || !level.getBlockState(at.above()).canBeReplaced()) return InteractionResult.FAIL;
            Dummy post = TYPE.get().spawn(server, at, MobSpawnType.MOB_SUMMONED);
            if (post != null) {
                post.getPersistentData().putBoolean("courtyard", outdoor);
                post.getPersistentData().putBoolean("ironwood", this == BodyRefinement.DUMMY.get());
                context.getItemInHand().consume(1, player);
            }
            return InteractionResult.CONSUME;
        }

        private static InteractionResult refuse(Player player, String key) {
            Progression.tell(player, key);
            return InteractionResult.FAIL;
        }
    }

    public static class Dummy extends Mob {
        private boolean sparring, parryNext = true, parry;
        private int clock, displaying, posture;
        private Player partner;

        public Dummy(EntityType<? extends Mob> type, Level level) {
            super(type, level);
            setPersistenceRequired();
        }

        public boolean sparring() {
            return sparring;
        }

        void spar(boolean on) {
            sparring = on;
            clock = 0;
            partner = null;
        }

        @Override
        protected InteractionResult mobInteract(Player player, InteractionHand hand) {
            if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
            if (level().isClientSide) return InteractionResult.SUCCESS;
            if (player.isSecondaryUseActive()) {
                player.getInventory().placeItemBackInInventory(getPersistentData().getBoolean("ironwood")
                        ? BodyRefinement.DUMMY.toStack() : getPersistentData().getBoolean("courtyard")
                        ? WuxiaDecor.DUMMY.toStack() : ITEM.toStack());
                discard();
            } else {
                spar(!sparring);
                Progression.tell(player, sparring ? "post_sparring" : "post_still");
            }
            return InteractionResult.CONSUME;
        }

        @Override
        public void tick() {
            super.tick();
            if (level() instanceof ServerLevel server) {
                if (sparring) drill(server);
                if (displaying == 0 && getPersistentData().getBoolean("ip_showing_combo")) displaying = 1;
                if (displaying > 0 && --displaying == 0) {
                    getPersistentData().remove("ip_showing_combo");
                    setCustomName(null);
                    setCustomNameVisible(false);
                    posture = 0;
                }
            }
        }

        private void drill(ServerLevel server) {
            clock = (clock + 1) % EVERY;
            if (clock == EVERY - WINDUP) {
                partner = server.getNearestPlayer(getX(), getY(), getZ(), REACH + 1.5, e -> !e.isSpectator());
                if (partner == null) return;
                parry = parryNext;
                parryNext = !parryNext;
                face(partner);
                ParticleOptions mark = parry ? ParticleTypes.END_ROD
                        : new DustParticleOptions(new Vector3f(0.9f, 0.1f, 0.1f), 1.6f);
                server.sendParticles(mark, getX(), getY() + 2.3, getZ(), 12, 0.15, 0.15, 0.15, 0.01);
                playSound(SoundEvents.ARMOR_EQUIP_LEATHER.value(), 1, parry ? 1.4f : 0.6f);
                Intent.warn(this, partner, parry, WINDUP);
            } else if (clock == 0 && partner != null) {
                swing(InteractionHand.MAIN_HAND);
                strike(partner, parry);
                partner = null;
            }
        }

        /** The blow itself, if the partner is still within reach and can take it. */
        void strike(Player at, boolean parryable) {
            if (!at.isAlive() || at.level() != level() || distanceTo(at) > REACH || at.getHealth() <= 2) return;
            DamageSource source = new DamageSource(
                    level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(BLOW), this);
            at.invulnerableTime = 0;
            Runnable blow = () -> at.hurt(source, 1);
            if (parryable) blow.run();
            else Guard.unblockable(blow);
        }

        private void face(Entity at) {
            float yaw = (float) (Math.toDegrees(Math.atan2(at.getZ() - getZ(), at.getX() - getX())) - 90);
            setYRot(yaw);
            setYBodyRot(yaw);
            setYHeadRot(yaw);
        }

        @Override
        public boolean hurt(DamageSource source, float amount) {
            if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurt(source, amount);
            setHealth(getMaxHealth());
            boolean hurt = super.hurt(source, Math.min(amount, 100));
            float dealt = getMaxHealth() - getHealth();
            if (hurt && dealt > 0 && !level().isClientSide && getPersistentData().getBoolean("courtyard")) {
                if (getPersistentData().getBoolean("ironwood") && source.getEntity() instanceof Player player) Cultivation.addTraining(player, 1);
                posture = Math.min(getPersistentData().getBoolean("ironwood") ? 200 : 100, posture + Math.round(dealt * 2));
                setCustomName(Component.translatable("msg.immortalpath.tea_damage",
                        String.format(java.util.Locale.ROOT, "%.1f", dealt), posture));
                setCustomNameVisible(true);
                displaying = 28;
                getPersistentData().putBoolean("ip_showing_combo", true);
            }
            setHealth(getMaxHealth());
            return hurt;
        }

        @Override
        public boolean isPushable() {
            return false;
        }

        @Override
        public boolean removeWhenFarAway(double distance) {
            return false;
        }

        @Override
        public Component getName() {
            return hasCustomName() ? super.getName() : Component.translatable("entity.immortalpath.sparring_post");
        }
    }
}
