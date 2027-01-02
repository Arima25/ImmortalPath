package com.immortalpath;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Arrays raised from three to five formation flags. The flag struck with a disk becomes the core; it holds the
 * fuel, does the array's work and tells the client what to draw. Breaking any flag shatters the whole.
 */
public class Formations {
    public static final int SPAN = 18, FEWEST = 3, MOST = 5, EACH = 2;
    /** How long one spirit stone feeds an array, and how much it can hold. */
    public static final int STONE_TICKS = 1200, FULL = STONE_TICKS * 16;
    private static final int MOST_CAUGHT = 12, STRIKE_EVERY = 30, STRIKE_COST = 100;

    public enum Type {
        GATHERING("spirit_gathering_disk", 0x9ff4ff, false),
        SUPPRESSING("suppressing_disk", 0xb58cff, true),
        KILLING("killing_disk", 0xff5468, true),
        ILLUSION("illusion_disk", 0xe4fff0, false),
        CLEAR_HEART("clear_heart_disk", 0x9ad8ff, false);

        public final String disk;
        public final int color;
        final boolean offensive;

        Type(String disk, int color, boolean offensive) {
            this.disk = disk;
            this.color = color;
            this.offensive = offensive;
        }
    }

    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ImmortalPath.MODID);

    public static final DeferredBlock<Flag> FLAG = SectContent.BLOCKS.registerBlock("formation_flag", Flag::new,
            BlockBehaviour.Properties.of().strength(0.5f).sound(SoundType.BAMBOO_WOOD).noOcclusion().noCollission()
                    .lightLevel(s -> Math.max(5, s.getValue(QiSignal.POWER))));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<Core>> ENTITY = ENTITIES.register(
            "formation_flag", () -> BlockEntityType.Builder.of(Core::new, FLAG.get()).build(null));

    public static final Map<Type, DeferredItem<Disk>> DISKS = new EnumMap<>(Type.class);

    static {
        SectContent.ITEMS.registerSimpleBlockItem(FLAG);
        for (Type type : Type.values()) {
            DISKS.put(type, SectContent.ITEMS.register(type.disk, () -> new Disk(type)));
        }
    }

    /** Active cores among the loaded chunks, by dimension. */
    private static final Map<ResourceKey<Level>, Set<BlockPos>> ACTIVE = new HashMap<>();

    static void register(IEventBus modBus) {
        ENTITIES.register(modBus);
    }

    /** The plate that names an array's kind. It is kept after use. */
    public static class Disk extends Item {
        public final Type type;

        Disk(Type type) {
            super(new Item.Properties().stacksTo(1));
            this.type = type;
        }
    }

    public static class Flag extends BaseEntityBlock {
        private static final VoxelShape SHAPE = box(5, 0, 5, 11, 16, 11);

        Flag(Properties properties) {
            super(properties);
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(QiSignal.POWER);
        }

        @Override
        protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
            if (!level.isClientSide && !old.is(this)) level.scheduleTick(pos, this, 1);
        }

        @Override
        protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moved) {
            if (!level.isClientSide) level.scheduleTick(pos, this, 1);
        }

        @Override
        protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            if (level.getBlockEntity(pos) instanceof Core flag) flag.propagate(level, state);
        }

        @Override
        protected MapCodec<Flag> codec() {
            return simpleCodec(Flag::new);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPE;
        }

        @Override
        protected RenderShape getRenderShape(BlockState state) {
            return RenderShape.MODEL;
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new Core(pos, state);
        }

        @Override
        public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
            return level.isClientSide ? null
                    : createTickerHelper(type, ENTITY.get(), (l, p, s, core) -> core.tick((ServerLevel) l));
        }

        @Override
        protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                                  Player player, InteractionHand hand, BlockHitResult hit) {
            if (!(level.getBlockEntity(pos) instanceof Core core)) {
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            }
            if (stack.getItem() instanceof Disk disk) {
                if (level instanceof ServerLevel server) {
                    Core held = coreOf(server, pos);
                    if (held == null) activate(player, pos, disk.type);
                    else held.stop(server);
                }
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
            if (stack.is(SectReputation.SPIRIT_STONE.get())) {
                if (!level.isClientSide) feed(player, pos, stack);
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                                   BlockHitResult hit) {
            if (level instanceof ServerLevel server) {
                Core core = coreOf(server, pos);
                player.displayClientMessage(core == null ? Component.translatable("msg.immortalpath.array_idle")
                        : Component.translatable("msg.immortalpath.array_fuel", (int) Math.ceil(core.fuel / 20)), true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        @Override
        protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
            if (!state.is(newState.getBlock()) && level instanceof ServerLevel server) broken(server, pos);
            super.onRemove(state, level, pos, newState, moved);
        }
    }

    /** The array this flag belongs to, or null. */
    @Nullable
    static Core coreOf(ServerLevel level, BlockPos flag) {
        for (BlockPos at : ACTIVE.getOrDefault(level.dimension(), Set.of())) {
            if (level.isLoaded(at) && level.getBlockEntity(at) instanceof Core core && core.type != null
                    && core.members.contains(flag)) return core;
        }
        return null;
    }

    private static int owned(ServerLevel level, UUID owner) {
        int count = 0;
        for (ServerLevel each : level.getServer().getAllLevels()) {
            for (BlockPos at : ACTIVE.getOrDefault(each.dimension(), Set.of())) {
                if (each.isLoaded(at) && each.getBlockEntity(at) instanceof Core core && core.type != null
                        && owner.equals(core.owner)) count++;
            }
        }
        return count;
    }

    private static boolean refuse(Player player, String key) {
        player.displayClientMessage(Component.translatable("msg.immortalpath." + key), true);
        return false;
    }

    /** Raises an array with the flag at {@code at} as its core. */
    public static boolean activate(Player player, BlockPos at, Type type) {
        if (!(player.level() instanceof ServerLevel level) || !(level.getBlockEntity(at) instanceof Core core)) return false;
        if (coreOf(level, at) != null) return refuse(player, "array_taken");
        List<BlockPos> flags = new ArrayList<>();
        // Include flags placed earlier this tick, before their first scheduled update.
        core.connect(level);
        for (BlockPos pos : core.links) {
            if (level.isLoaded(pos) && level.getBlockState(pos).is(FLAG.get())
                    && coreOf(level, pos) == null) flags.add(pos);
        }
        flags.sort(Comparator.comparingDouble(pos -> pos.distSqr(at)));
        if (flags.size() > MOST - 1) flags = new ArrayList<>(flags.subList(0, MOST - 1));
        flags.add(at.immutable());
        if (flags.size() < FEWEST) return refuse(player, "array_few");
        if (owned(level, player.getUUID()) >= EACH) return refuse(player, "array_cap");
        if (type.offensive && SectCourt.atPeace(level, at, player)) return refuse(player, "array_court");
        if (!player.getAbilities().instabuild && !spendStone(player)) return refuse(player, "array_no_stone");

        double cx = flags.stream().mapToInt(BlockPos::getX).average().orElse(at.getX()) + 0.5;
        double cz = flags.stream().mapToInt(BlockPos::getZ).average().orElse(at.getZ()) + 0.5;
        // walked round in order, so that the beams do not cross themselves
        flags.sort(Comparator.comparingDouble(pos -> Math.atan2(pos.getZ() + 0.5 - cz, pos.getX() + 0.5 - cx)));
        double reach = 0;
        for (BlockPos pos : flags) reach = Math.max(reach, Math.hypot(pos.getX() + 0.5 - cx, pos.getZ() + 0.5 - cz));
        Cultivation c = Cultivation.of(player);

        core.type = type;
        core.controlled = false;
        core.members = flags;
        core.owner = player.getUUID();
        core.potency = DaoPath.potency(c) * (1 + 0.02f * Talismans.level(c))
                * DragonVeinZone.formationFactor(c, level, cx, cz);
        core.radius = (float) ((reach + 1) * (flags.size() == MOST ? 1.15 : 1) * DaoPath.potency(c));
        core.center = new Vec3(cx, at.getY(), cz);
        core.fuel = STONE_TICKS;
        // the gravity array lies unseen until something walks into it
        core.shown = type != Type.SUPPRESSING;
        ACTIVE.computeIfAbsent(level.dimension(), d -> new HashSet<>()).add(at.immutable());
        core.refreshPressure(level);
        for (BlockPos flag : flags) level.updateNeighborsAt(flag, FLAG.get());
        core.changed(level);
        level.playSound(null, at, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1f, core.shown ? 1.2f : 0.6f);
        Talismans.practise(player, 4);
        return true;
    }

    private static boolean spendStone(Player player) {
        return player.getInventory().clearOrCountMatchingItems(s -> s.is(SectReputation.SPIRIT_STONE.get()), 1,
                player.inventoryMenu.getCraftSlots()) == 1;
    }

    private static void feed(Player player, BlockPos at, ItemStack stones) {
        ServerLevel level = (ServerLevel) player.level();
        Core core = coreOf(level, at);
        if (core == null) {
            refuse(player, "array_idle");
            return;
        }
        if (core.fuel + STONE_TICKS > FULL) return;
        core.fuel += STONE_TICKS;
        stones.consume(1, player);
        core.changed(level);
        player.displayClientMessage(Component.translatable("msg.immortalpath.array_fuel", (int) (core.fuel / 20)), true);
    }

    /** An array standing round this place gives itself up to turn one killing blow. False if there is none. */
    /** Heat wards borrow the field without spending the formation. */
    static boolean covers(ServerLevel level, Vec3 at) {
        for(BlockPos pos:ACTIVE.getOrDefault(level.dimension(),Set.of()))
            if(level.isLoaded(pos) && level.getBlockEntity(pos) instanceof Core core && core.type!=null && core.inside(at)) return true;
        return false;
    }

    static boolean shelter(ServerLevel level, Vec3 at) {
        for (BlockPos pos : List.copyOf(ACTIVE.getOrDefault(level.dimension(), Set.of()))) {
            if (!level.isLoaded(pos) || !(level.getBlockEntity(pos) instanceof Core core) || core.type == null || !core.inside(at)) continue;
            broken(level, pos);
            return true;
        }
        return false;
    }

    /** Puts out every illusion and mist array within reach. How many there were. */
    static int unveil(ServerLevel level, Vec3 at, double reach) {
        int count = 0;
        for (BlockPos pos : List.copyOf(ACTIVE.getOrDefault(level.dimension(), Set.of()))) {
            if (!level.isLoaded(pos) || !(level.getBlockEntity(pos) instanceof Core core) || core.type != Type.ILLUSION
                    || core.center.distanceTo(at) > reach) continue;
            broken(level, pos);
            count++;
        }
        return count;
    }

    /** A flag is gone: whatever array held it comes apart. */
    static void broken(ServerLevel level, BlockPos flag) {
        Core core = coreOf(level, flag);
        if (core == null) return;
        for (int i = 0; i < 48; i++) {
            double a = i * Math.PI / 24;
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, core.center.x + Math.cos(a) * core.radius,
                    core.center.y + 0.3, core.center.z + Math.sin(a) * core.radius, 3, 0.1, 0.2, 0.1, 0.2);
        }
        level.playSound(null, flag, SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 2f, 0.6f);
        core.stop(level);
    }

    public static class Core extends BlockEntity {
        public Type type;
        public List<BlockPos> members = new ArrayList<>();
        public Vec3 center = Vec3.ZERO;
        public float radius, fuel, potency = 1;
        public boolean shown;
        public int pressure = 15;
        final Set<BlockPos> links = new HashSet<>();
        private boolean linked;
        private boolean wired, controlled;
        private UUID owner;
        private int age;

        Core(BlockPos pos, BlockState state) {
            super(ENTITY.get(), pos, state);
        }

        @Override
        public void onLoad() {
            super.onLoad();
            if (level instanceof ServerLevel server) {
                if (type != null) ACTIVE.computeIfAbsent(server.dimension(), d -> new HashSet<>()).add(worldPosition);
                server.scheduleTick(worldPosition, FLAG.get(), 1);
            }
        }

        // On load and disk use, inspect only block entities in loaded chunks. Links are symmetric.
        private void connect(ServerLevel level) {
            linked = true;
            int x = worldPosition.getX(), z = worldPosition.getZ();
            for (int cx = (x - SPAN) >> 4; cx <= (x + SPAN) >> 4; cx++) {
                for (int cz = (z - SPAN) >> 4; cz <= (z + SPAN) >> 4; cz++) {
                    var chunk = level.getChunkSource().getChunkNow(cx, cz);
                    if (chunk == null) continue;
                    for (BlockEntity entry : chunk.getBlockEntities().values()) {
                        if (!(entry instanceof Core other) || other == this || other.isRemoved()
                                || worldPosition.distSqr(other.worldPosition) > SPAN * SPAN) continue;
                        links.add(other.worldPosition);
                        if (other.links.add(worldPosition)) {
                            other.changed(level);
                            level.scheduleTick(other.worldPosition, FLAG.get(), 1);
                        }
                    }
                }
            }
            changed(level);
        }

        @Override
        public void onChunkUnloaded() {
            disconnect();
            if (level instanceof ServerLevel server && ACTIVE.containsKey(server.dimension())) {
                ACTIVE.get(server.dimension()).remove(worldPosition);
            }
        }

        private void disconnect() {
            if (!(level instanceof ServerLevel server) || !linked) return;
            linked = false;
            for (BlockPos at : links) {
                if (server.isLoaded(at) && server.getBlockEntity(at) instanceof Core other) {
                    other.links.remove(worldPosition);
                    other.changed(server);
                    server.scheduleTick(at, FLAG.get(), 1);
                }
            }
            links.clear();
        }

        void propagate(ServerLevel level, BlockState state) {
            if (!linked) connect(level);
            int next = QiSignal.input(level, worldPosition, true);
            wired = false;
            for (Direction side : Direction.values()) {
                BlockPos at = worldPosition.relative(side);
                if (!level.isLoaded(at)) continue;
                BlockState neighbor = level.getBlockState(at);
                if (neighbor.getBlock() instanceof QiSignal.Plate || neighbor.getBlock() instanceof SpiritHerb
                        || neighbor.getBlock() instanceof QiSignal.Gate && neighbor.getValue(QiSignal.FACE) == side.getOpposite()) {
                    wired = true;
                }
            }
            for (BlockPos at : links) {
                if (!level.isLoaded(at)) continue;
                BlockState peer = level.getBlockState(at);
                if (peer.is(FLAG.get())) next = Math.max(next, peer.getValue(QiSignal.POWER) - 1);
            }
            if (next != state.getValue(QiSignal.POWER)) {
                QiSignal.publish(level, worldPosition, state, next);
                for (BlockPos at : links) if (level.isLoaded(at)) level.scheduleTick(at, FLAG.get(), 1);
            }
            Core core = coreOf(level, worldPosition);
            if (core != null) core.refreshPressure(level);
        }

        void refreshPressure(ServerLevel level) {
            int next = 0;
            boolean wasControlled = controlled;
            for (BlockPos at : members) {
                if (!level.isLoaded(at) || !(level.getBlockEntity(at) instanceof Core member)) continue;
                controlled |= member.wired;
                next = Math.max(next, member.getBlockState().getValue(QiSignal.POWER));
            }
            // Stone-fed arrays from existing worlds work at full strength until wired.
            controlled |= next > 0;
            if (wasControlled != controlled) setChanged();
            if (!controlled) next = 15;
            if (pressure != next) {
                if (pressure == 0 && next > 0 && type == Type.GATHERING) SpiritSoil.pulse(level, members);
                pressure = next;
                if (pressure == 0 && type == Type.SUPPRESSING) shown = false;
                changed(level);
            }
        }

        float strength() {
            return 0.35f + 0.65f * pressure / 15f;
        }

        float reach() {
            return radius * strength();
        }

        private boolean due(int interval) {
            return age % Math.round(interval / strength()) == 0;
        }

        void changed(ServerLevel level) {
            setChanged();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }

        void stop(ServerLevel level) {
            type = null;
            for (BlockPos member : members) {
                if (level.isLoaded(member)) level.updateNeighborsAt(member, FLAG.get());
            }
            fuel = 0;
            members = new ArrayList<>();
            ACTIVE.getOrDefault(level.dimension(), Set.of()).remove(worldPosition);
            // a core that is itself being removed has no block left to report
            if (level.getBlockState(worldPosition).is(FLAG.get())) changed(level);
        }

        /** Fuel burned a tick: more flags hold an array together more cheaply. */
        float drain() {
            float each = members.size() >= MOST ? 0.7f : members.size() == 4 ? 0.85f : 1f;
            return each / potency;
        }

        void tick(ServerLevel level) {
            if (type == null) return;
            ACTIVE.computeIfAbsent(level.dimension(), d -> new HashSet<>()).add(worldPosition);
            age++;
            if (pressure > 0) {
                Player brewer = owner == null ? null : level.getPlayerByUUID(owner);
                fuel -= drain() * (brewer != null && TeaDao.has(brewer, TeaDao.Tea.HEAVENS) ? 0.7f : 1);
            }
            if (fuel <= 0) {
                level.playSound(null, worldPosition, SoundEvents.BEACON_DEACTIVATE, SoundSource.BLOCKS, 1f, 1f);
                stop(level);
                return;
            }
            if (age % 10 == 0) {
                for (BlockPos pos : members) {
                    // pushed or washed away, not only mined
                    if (level.isLoaded(pos) && !level.getBlockState(pos).is(FLAG.get())) {
                        stop(level);
                        return;
                    }
                }
                if (pressure > 0) setChanged();
            }
            if (pressure == 0) return;
            if (age % 100 == 0) changed(level);
            switch (type) {
                case GATHERING -> gathering(level);
                case SUPPRESSING -> suppressing(level);
                case KILLING -> killing(level);
                case ILLUSION -> illusion(level);
                case CLEAR_HEART -> {
                    if (age % 5 == 1 && level.dimension() == GhostBloodDimension.LEVEL)
                        for (Player p : level.getEntitiesOfClass(Player.class, area(0), e -> inside(e.position())))
                            MadnessSystem.shelter(p);
                }
            }
        }

        private boolean inside(Vec3 at) {
            return Math.abs(at.y - center.y) < 8 && Math.hypot(at.x - center.x, at.z - center.z) <= reach();
        }

        private AABB area(double extra) {
            return new AABB(center, center).inflate(reach() + extra, 8, reach() + extra);
        }

        private List<LivingEntity> intruders(ServerLevel level) {
            List<LivingEntity> found = level.getEntitiesOfClass(LivingEntity.class, area(0),
                    e -> e.isAlive() && (e instanceof Enemy || Threat.of(e) != null) && inside(e.position()));
            return found.size() > MOST_CAUGHT ? found.subList(0, MOST_CAUGHT) : found;
        }

        private void gathering(ServerLevel level) {
            if (!due(10)) return;
            for (Player player : level.getEntitiesOfClass(Player.class, area(0), p -> p.isAlive() && inside(p.position()))) {
                QiCondensation.array(player);
                Cultivation c = Cultivation.of(player);
                int gain = (members.size() >= MOST ? 4 : 3) + (DaoPath.of(c) == DaoPath.Path.HEAVEN ? 2 : 0);
                c.energy = Math.min(c.maxEnergy(), c.energy + gain * strength());
                // stillness within the array ripens understanding
                if (age / Math.round(10 / strength()) % 4 == 0 && player.isCrouching()
                        && player.getDeltaMovement().horizontalDistanceSqr() < 0.001) {
                    Cultivation.addTraining(player, 1);
                }
                Network.sync(player);
            }
        }

        private void suppressing(ServerLevel level) {
            List<LivingEntity> caught = intruders(level);
            if (!caught.isEmpty() && !shown) {
                shown = true;
                changed(level);
                level.playSound(null, worldPosition, SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.BLOCKS, 1f, 1.6f);
            }
            for (LivingEntity target : caught) {
                // every tick, so that a dash is dragged short as it happens
                Vec3 motion = target.getDeltaMovement();
                if (motion.horizontalDistanceSqr() > 0.16) {
                    target.setDeltaMovement(motion.x * (1 - 0.4 * strength()), motion.y, motion.z * (1 - 0.4 * strength()));
                    target.hurtMarked = true;
                }
                if (!due(20)) continue;
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1));
                MortalWares.strain(target, 6 * potency * strength());
            }
        }

        private void killing(ServerLevel level) {
            if (!due(STRIKE_EVERY)) return;
            Player by = owner == null ? null : level.getPlayerByUUID(owner);
            // a truce declared after the array was raised holds it too
            if (by != null && SectCourt.atPeace(level, worldPosition, by)) return;
            List<LivingEntity> caught = intruders(level);
            if (caught.isEmpty()) return;
            int blades = members.size() >= MOST ? 3 : members.size() == 4 ? 2 : 1;
            int first = level.random.nextInt(caught.size());
            for (int i = 0; i < blades && i < caught.size() && fuel > STRIKE_COST; i++) {
                LivingEntity target = caught.get((first + i) % caught.size());
                BlockPos from = members.get(level.random.nextInt(members.size()));
                if (target.hurt(by != null ? level.damageSources().indirectMagic(by, by) : level.damageSources().magic(),
                        6 * potency * strength())) {
                    fuel -= STRIKE_COST;
                    arc(level, Vec3.atCenterOf(from).add(0, 1.2, 0), target.position().add(0, target.getBbHeight() / 2, 0),
                            type.color);
                }
            }
        }

        /** Those outside lose sight of those within, and wander. */
        private void illusion(ServerLevel level) {
            if (!due(10)) return;
            for (Mob mob : level.getEntitiesOfClass(Mob.class, area(16), m -> m.getTarget() != null
                    && !inside(m.position()) && inside(m.getTarget().position()))) {
                Threat.Entry threat = Threat.of(mob);
                if (threat != null && threat.rank() == Threat.Rank.BOSS) continue;
                mob.setTarget(null);
                mob.getNavigation().stop();
                if (mob instanceof PathfinderMob walker) {
                    Vec3 away = DefaultRandomPos.getPos(walker, 8, 4);
                    if (away != null) mob.getNavigation().moveTo(away.x, away.y, away.z, 1);
                }
            }
        }

        @Override
        public void setRemoved() {
            onChunkUnloaded();
            super.setRemoved();
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            if (type == null) return;
            tag.putInt("type", type.ordinal());
            tag.putInt("pressure", pressure);
            tag.putBoolean("controlled", controlled);
            tag.putLongArray("members", members.stream().mapToLong(BlockPos::asLong).toArray());
            tag.putDouble("x", center.x);
            tag.putDouble("y", center.y);
            tag.putDouble("z", center.z);
            tag.putFloat("radius", radius);
            tag.putFloat("fuel", fuel);
            tag.putFloat("potency", potency);
            tag.putBoolean("shown", shown);
            if (owner != null) tag.putUUID("owner", owner);
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            controlled = tag.getBoolean("controlled");
            pressure = tag.contains("pressure") ? tag.getInt("pressure") : 15;
            if (tag.contains("links")) {
                links.clear();
                for (long pos : tag.getLongArray("links")) links.add(BlockPos.of(pos));
            }
            type = tag.contains("type") ? Type.values()[Math.floorMod(tag.getInt("type"), Type.values().length)] : null;
            members = new ArrayList<>();
            for (long pos : tag.getLongArray("members")) members.add(BlockPos.of(pos));
            center = new Vec3(tag.getDouble("x"), tag.getDouble("y"), tag.getDouble("z"));
            radius = tag.getFloat("radius");
            fuel = tag.getFloat("fuel");
            potency = tag.contains("potency") ? tag.getFloat("potency") : 1;
            shown = tag.getBoolean("shown");
            owner = tag.hasUUID("owner") ? tag.getUUID("owner") : null;
        }

        @Override
        public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
            // an idle flag still says so, or the client keeps drawing the array that was
            CompoundTag tag = saveCustomOnly(registries);
            tag.putBoolean("sent", true);
            tag.putLongArray("links", links.stream().mapToLong(BlockPos::asLong).toArray());
            return tag;
        }

        @Override
        public Packet<ClientGamePacketListener> getUpdatePacket() {
            return ClientboundBlockEntityDataPacket.create(this);
        }
    }

    // ---- sword arcs ----

    /** A blade of light crossing from one point to another, for those near enough to see. */
    public record Arc(Vec3 from, Vec3 to, int color) implements CustomPacketPayload {
        public static final Type<Arc> TYPE_ID = new Type<>(
                ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "sword_arc"));
        public static final StreamCodec<FriendlyByteBuf, Arc> CODEC = StreamCodec.of((buf, a) -> {
            buf.writeVec3(a.from);
            buf.writeVec3(a.to);
            buf.writeInt(a.color);
        }, buf -> new Arc(buf.readVec3(), buf.readVec3(), buf.readInt()));

        @Override
        public CustomPacketPayload.Type<Arc> type() {
            return TYPE_ID;
        }
    }

    static void arc(Level level, Vec3 from, Vec3 to, int color) {
        if (!(level instanceof ServerLevel server)) return;
        for (var player : server.players()) {
            if (player.position().distanceToSqr(from) < 64 * 64 && player.connection != null
                    && player.connection.hasChannel(Arc.TYPE_ID)) {
                PacketDistributor.sendToPlayer(player, new Arc(from, to, color));
            }
        }
    }

    static void payloads(PayloadRegistrar registrar) {
        registrar.playToClient(Arc.TYPE_ID, Arc.CODEC, (payload, context) -> FormationsClient.arc(payload));
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        ACTIVE.clear();
    }
}
