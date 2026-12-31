package com.immortalpath;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import java.util.function.Supplier;

/** The Cinder Gate Sect, the spirit stele and the skill manuals. */
public class SectContent {
    static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ImmortalPath.MODID);
    static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ImmortalPath.MODID);
    static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, ImmortalPath.MODID);

    public static final DeferredBlock<SectGateBlock> SECT_GATE = BLOCKS.registerBlock("sect_gate", SectGateBlock::new,
            BlockBehaviour.Properties.of().strength(3f, 6f).requiresCorrectToolForDrops());
    public static final DeferredBlock<SteleBlock> SPIRIT_STELE = BLOCKS.registerBlock("spirit_stele", SteleBlock::new,
            BlockBehaviour.Properties.of().strength(4f, 12f).requiresCorrectToolForDrops().lightLevel(s -> 9));

    public static final DeferredHolder<EntityType<?>, EntityType<SectFighter>> DISCIPLE = fighter("sect_disciple", MortalSectNpc.OuterDisciple::new);
    public static final DeferredHolder<EntityType<?>, EntityType<SectFighter>> MASTER = fighter("sect_master", MortalSectNpc.Elder::new);

    static {
        ITEMS.registerSimpleBlockItem(SECT_GATE);
        ITEMS.registerSimpleBlockItem(SPIRIT_STELE);
        for (Skills.Skill skill : Skills.Skill.values()) {
            if (skill == Skills.Skill.QI_EDGE || skill == Skills.Skill.ROOT_ART) continue; // granted by awakening and by the sixth layer
            ITEMS.register("manual_" + skill.id, () -> new ManualItem(skill));
        }
    }

    public static final DeferredItem<InheritanceItem> INHERITANCE = ITEMS.register("ancient_inheritance", InheritanceItem::new);

    static net.minecraft.world.item.Item manual(Skills.Skill skill) {
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "manual_" + skill.id));
    }

    private static DeferredHolder<EntityType<?>, EntityType<SectFighter>> fighter(String name,
            EntityType.EntityFactory<SectFighter> factory) {
        return ENTITIES.register(name, () -> EntityType.Builder.of(factory, MobCategory.MONSTER)
                .sized(0.6f, 1.95f).clientTrackingRange(8).build(name));
    }

    static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        ENTITIES.register(modBus);
        modBus.addListener((EntityAttributeCreationEvent event) -> {
            event.put(DISCIPLE.get(), attributes(24, 4, 0.28));
            event.put(MASTER.get(), attributes(100, 7, 0.3));
        });
    }

    private static AttributeSupplier attributes(double health, double damage, double speed) {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, health)
                .add(Attributes.ATTACK_DAMAGE, damage)
                .add(Attributes.MOVEMENT_SPEED, speed)
                .add(Attributes.FOLLOW_RANGE, 24)
                .build();
    }

    public static class SectFighter extends Monster {
        public SectFighter(EntityType<? extends Monster> type, Level level) {
            super(type, level);
        }

        public boolean isMaster() {
            return getType() == MASTER.get() || getType() == Foes.FROST_ELDER.get() || getType() == Foes.IRON_ELDER.get()
                    || getType() == Foes.LOOM_ELDER.get() || getType() == Foes.THUNDER_ELDER.get()
                    || getType() == Foes.LANTERN_ELDER.get() || getType() == Foes.GHOST_ELDER.get();
        }

        /** Which sect this fighter belongs to; used to pick names and messages. */
        public String sect() {
            return "cinder";
        }

        @Override
        protected void registerGoals() {
            goalSelector.addGoal(0, new FloatGoal(this));
            goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.15, false));
            goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8));
            goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 10));
            targetSelector.addGoal(1, new HurtByTargetGoal(this));
            targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
        }

        /** The master cannot be harmed while any disciple still stands. */
        @Override
        public boolean hurt(DamageSource source, float amount) {
            // a challenge is personal: borrowed souls cannot strike the master
            if (isMaster() && source.getEntity() instanceof SoulBanner.Shade) return false;
            if (isMaster() && source.getEntity() instanceof Player player && !level().isClientSide
                    && !level().getEntitiesOfClass(SectFighter.class, getBoundingBox().inflate(24),
                            f -> f.isAlive() && !f.isMaster() && !f.getTags().contains(GhostHorde.TAG)
                                    && !SectReputation.resident(f) && !f.getTags().contains(Karma.HUNTER)).isEmpty()) {
                player.displayClientMessage(Component.translatable("msg.immortalpath.disciples_first"), true);
                return false;
            }
            return super.hurt(source, amount);
        }

    }

    /** Right-click to challenge the sect. */
    public static class SectGateBlock extends Block {
        private final Supplier<EntityType<SectFighter>> disciple, master;
        private final String sect;

        public SectGateBlock(Properties properties) {
            this(properties, DISCIPLE, MASTER, "cinder");
        }

        public SectGateBlock(Properties properties, Supplier<EntityType<SectFighter>> disciple,
                             Supplier<EntityType<SectFighter>> master, String sect) {
            super(properties);
            this.disciple = disciple;
            this.master = master;
            this.sect = sect;
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (level instanceof ServerLevel server) open(server, pos, player);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        public String sect() {
            return sect;
        }

        EntityType<SectFighter> disciple() {
            return disciple.get();
        }

        @Override
        protected net.minecraft.world.ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level,
                BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
            // a Sect Token at the gate pledges; anything else falls through to the challenge
            if (!stack.is(SectReputation.SECT_TOKEN.get())) {
                return super.useItemOn(stack, state, level, pos, player, hand, hit);
            }
            if (!level.isClientSide && SectReputation.pledge(player, sect)) stack.consume(1, player);
            return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
        }

        /** Challenges the Cinder Gate with its full line-up. */
        public static boolean challenge(ServerLevel level, BlockPos pos, Player player) {
            return SECT_GATE.get().open(level, pos, player, 3);
        }

        /** Calls out this gate's sect: sometimes the elder alone, sometimes with disciples. */
        public boolean open(ServerLevel level, BlockPos pos, Player player) {
            int[] lineUps = {0, 1, 2, 3, 3};
            return open(level, pos, player, lineUps[level.random.nextInt(lineUps.length)]);
        }

        /** Returns false if a challenge is already under way nearby. */
        public boolean open(ServerLevel level, BlockPos pos, Player player, int disciples) {
            boolean court = sect.equals("thunder") || sect.equals("loom") || sect.equals("ghost");
            if (court) disciples = Math.max(disciples, 2);
            if (!level.getEntitiesOfClass(SectFighter.class, new net.minecraft.world.phys.AABB(pos).inflate(32),
                    f -> f.isAlive() && !SectReputation.resident(f) && !f.getTags().contains(Karma.HUNTER)).isEmpty()) {
                player.displayClientMessage(Component.translatable("msg.immortalpath.challenge_active"), true);
                return false;
            }
            // each sect beaten makes the next one stronger; an elder who comes alone is stronger still
            int rank = Cultivation.of(player).sectWins + (disciples == 0 ? 1 : 0);
            BlockPos[] places = {pos.offset(3, 1, 0), pos.offset(-3, 1, 0), pos.offset(0, 1, 3)};
            int school = level.random.nextInt(4);
            for (int i = 0; i < disciples && i < places.length; i++) {
                SectFighter fighter = spawn(level, disciple.get(), places[i], rank);
                // no two disciples of a line-up fight the same way
                if (fighter instanceof MortalSectNpc.OuterDisciple outer) {
                    outer.setStyle(MortalSectNpc.OuterDisciple.Style.values()[(school + i) % 4]);
                }
            }
            // a great sect with a court of its own keeps its master there
            if (!court) spawn(level, master.get(), pos.offset(0, 1, -4), rank);
            player.displayClientMessage(Component.translatable("msg.immortalpath.challenge_begin_" + sect), false);
            return true;
        }

        private SectFighter spawn(ServerLevel level, EntityType<SectFighter> type, BlockPos pos, int rank) {
            SectFighter fighter = type.spawn(level, pos, MobSpawnType.MOB_SUMMONED);
            if (fighter == null) return null;
            fighter.setPersistenceRequired();
            fighter.addTag(SectReputation.DUEL); // sanctioned: costs no standing, even against your own sect
            if (fighter instanceof MortalSectNpc npc) npc.setGateRank(rank);
            if (fighter.isMaster()) {
                fighter.setCustomName(Component.translatable("entity.immortalpath.master_name_" + sect));
                fighter.setCustomNameVisible(true);
            }
            return fighter;
        }
    }

    /** The stele teaches comprehension, once a day. */
    public static class SteleBlock extends Block {
        public SteleBlock(Properties properties) {
            super(properties);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (!level.isClientSide) touch(player);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        public static boolean touch(Player player) {
            Cultivation c = Cultivation.of(player);
            // sneaking at the stele lets the Hollow Edge go
            if (c.edge && player.isShiftKeyDown()) return HollowEdge.disperse(player);
            int today = (int) (player.level().getDayTime() / 24000) + 1;
            String problem = c.awakened ? "already_awakened"
                    : Progression.bottlenecked(c) ? "stele_full"
                    : c.steleDay == today ? "stele_quiet" : null;
            if (problem != null) {
                Progression.tell(player, problem);
                return false;
            }
            c.steleDay = today;
            Cultivation.addTraining(player, c.realm().comprehension / 4);
            Progression.tell(player, "stele_taught");
            Network.sync(player);
            return true;
        }
    }

    public static class ManualItem extends Item {
        private final Skills.Skill skill;

        public ManualItem(Skills.Skill skill) {
            super(new Item.Properties().stacksTo(1));
            this.skill = skill;
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (!level.isClientSide && Cultivation.learn(player, skill)) stack.consume(1, player);
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
    }

    /** A dead master's legacy: a lost art, and the insight of a life's battles. A rare find in old chests. */
    public static class InheritanceItem extends Item {
        public InheritanceItem() {
            super(new Item.Properties().stacksTo(1).fireResistant());
        }

        /** Returns false, and is kept, when it has nothing left to give. */
        public static boolean apply(Player player) {
            Cultivation c = Cultivation.of(player);
            if (c.awakened) {
                Progression.tell(player, "already_awakened");
                return false;
            }
            var unknown = java.util.Arrays.stream(Skills.Skill.values())
                    .filter(s -> s.rank < Cultivation.AWAKENED && !c.knows(s) && !s.exclusive()).toList();
            boolean insight = c.insight < c.realm().insight;
            if (unknown.isEmpty() && !insight) {
                Progression.tell(player, "inheritance_nothing");
                return false;
            }
            if (!unknown.isEmpty()) Cultivation.learn(player, unknown.get(player.getRandom().nextInt(unknown.size())));
            c.insight = c.realm().insight;
            Progression.tell(player, "inheritance_taken");
            Network.sync(player);
            return true;
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (!level.isClientSide && apply(player)) stack.consume(1, player);
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }

        @Override
        public boolean isFoil(ItemStack stack) {
            return true;
        }
    }
}
