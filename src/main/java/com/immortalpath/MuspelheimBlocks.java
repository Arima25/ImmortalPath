package com.immortalpath;

import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.fluids.*;
import net.neoforged.neoforge.registries.*;

final class MuspelheimBlocks {
    static final net.minecraft.world.level.block.state.properties.BooleanProperty FLEETING =
            net.minecraft.world.level.block.state.properties.BooleanProperty.create("fleeting");
    static final DeferredBlock<Block> ASH=make("primordial_ash_sand",0), SLAB=make("packed_ash_slab",0),
            BASALT=make("scorched_basalt_pillar",0), RUNE=make("runic_basalt_carving",6),
            SLAG=make("molten_slag_stone",9), OBSIDIAN=make("ember_veined_obsidian",5),
            BRONZE=make("riveted_bronze_plating",0), CHAIN=make("bronze_chain_block",0),
            BRICK=make("gilded_anvil_brick",1), GLASS=make("cinder_glass",5),
            PANE=make("solar_lattice_pane",4), STEAM=make("quenched_steam_stone",3),
            CORE=make("creation_ember_block",15), BRAZIER=make("crucible_brazier",15),
            BELLOWS=make("cinder_bellows_block",6), GRATE=make("slag_grate",3),
            HERB=make("solar_cinder_herb",8), LOTUS=make("ash_lotus",5),
            ORE=make("sun_iron_ore",4), QUARTZ=make("ember_quartz_cluster",12),
            LOG=make("petrified_char_log",0), BEAM=make("charwood_beam",0),
            SEAL=make("bronze_gate_seal",5), OPEN=make("awakened_gate_seal",15),
            WARD=make("fire_formation_core",12), FLAME=make("creation_flame",15);
    static final DeferredItem<ArmorItem> MAIL=SectContent.ITEMS.register("warded_bronze_mail",()->
            new ArmorItem(ArmorMaterials.NETHERITE,ArmorItem.Type.CHESTPLATE,new Item.Properties().durability(880).fireResistant()));
    static final DeferredItem<Arsenal.Blade> BLADE=SectContent.ITEMS.register("law_flame_blade",()->
            new Arsenal.Blade(Mastery.Weapon.SWORD,13,-2.65f,1,true,Arsenal.SUNDERED,75));
    static final DeferredItem<Item> CROWN=SectContent.ITEMS.registerSimpleItem("regent_solar_crown",new Item.Properties().stacksTo(1).fireResistant());
    static final DeferredItem<Item> PILL=SectContent.ITEMS.register("cold_purging_pill",()->new Item(new Item.Properties()){
        @Override public InteractionResultHolder<ItemStack> use(Level l,Player p,InteractionHand hand) {
            var stack=p.getItemInHand(hand);
            if(!l.isClientSide) {
                p.setTicksFrozen(0);
                p.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
                p.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE,2400));
                if(Cultivation.of(p).root==4) QiCondensation.clean(p,6);
                p.getCooldowns().addCooldown(this,400);
                stack.consume(1,p);
            }
            return InteractionResultHolder.sidedSuccess(stack,l.isClientSide);
        }
    });
    private static DeferredBlock<Block> make(String id,int glow) {
        boolean plant=id.endsWith("_herb") || id.equals("ash_lotus") || id.equals("creation_flame");
        boolean glass=id.equals("cinder_glass") || id.equals("solar_lattice_pane");
        boolean seal=id.endsWith("gate_seal");
        boolean wood=id.equals("petrified_char_log") || id.equals("charwood_beam");
        boolean ash=id.equals("primordial_ash_sand") || id.equals("packed_ash_slab");
        var props=BlockBehaviour.Properties.of().strength(seal?-1:plant?.1f:ash?.7f:glass?1.5f:5,seal?3600000:plant?.2f:ash?1:45)
                .sound(plant?SoundType.GRASS:glass?SoundType.GLASS:ash?SoundType.SAND:wood?SoundType.WOOD:SoundType.COPPER)
                .lightLevel(s->glow);
        if(plant) props.noCollission().noOcclusion();
        if(glass || id.equals("slag_grate") || id.equals("crucible_brazier") || id.equals("ember_quartz_cluster")) props.noOcclusion();
        if(id.equals("sun_iron_ore")) props.requiresCorrectToolForDrops();
        var b=SectContent.BLOCKS.<Block>registerBlock(id,p->{
            if(id.equals("cinder_bellows_block")) return new Bellows(p);
            if(id.equals("molten_slag_stone") || id.equals("gilded_anvil_brick")) return new Block(p) {
                { registerDefaultState(defaultBlockState().setValue(FLEETING,false)); }
                @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(FLEETING); }
                @Override protected void tick(BlockState s,ServerLevel l,BlockPos pos,RandomSource r) {
                    if(s.getValue(FLEETING)) l.removeBlock(pos,false);
                }
            };
            if(id.equals("packed_ash_slab")) return new SlabBlock(p);
            if(id.equals("cinder_glass")) return new TransparentBlock(p);
            return new Block(p) {
                @Override protected VoxelShape getShape(BlockState s,BlockGetter l,BlockPos pos,CollisionContext cc) {
                    return switch(id) {
                        case "solar_lattice_pane" -> box(0,0,6,16,16,10);
                        case "slag_grate" -> box(0,12,0,16,16,16);
                        case "solar_cinder_herb","ash_lotus","ember_quartz_cluster" -> box(2,0,2,14,13,14);
                        case "creation_flame" -> Shapes.empty();
                        default -> Shapes.block();
                    };
                }
                @Override protected InteractionResult useWithoutItem(BlockState s,Level l,BlockPos pos,Player player,BlockHitResult hit) {
                    if(!seal && !id.equals("crucible_brazier")) return InteractionResult.PASS;
                    if(player instanceof ServerPlayer sp) {
                        if(seal) MuspelheimCastle.touch(sp,pos);
                        else MuspelheimQualification.bind(sp,pos);
                    }
                    return InteractionResult.sidedSuccess(l.isClientSide);
                }
                @Override protected void entityInside(BlockState s,Level l,BlockPos pos,net.minecraft.world.entity.Entity e) {
                    if (id.equals("creation_flame") && e instanceof LivingEntity living && !l.isClientSide && e.tickCount%10==0)
                        living.igniteForSeconds(3);
                }
            };
        },props);
        if(!seal && !id.equals("creation_flame")) SectContent.ITEMS.registerSimpleBlockItem(b);
        return b;
    }

    static final class Bellows extends Block {
        Bellows(Properties p) { super(p); }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) {
            b.add(BlockStateProperties.HORIZONTAL_FACING);
        }
        @Override public BlockState getStateForPlacement(BlockPlaceContext c) {
            return defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,c.getHorizontalDirection().getOpposite());
        }
        @Override protected void onPlace(BlockState s,Level l,BlockPos p,BlockState old,boolean moved) {
            if(!l.isClientSide) l.scheduleTick(p,this,2);
        }
        @Override protected void neighborChanged(BlockState s,Level l,BlockPos p,Block other,BlockPos from,boolean moved) {
            if(!l.isClientSide && !l.getBlockTicks().hasScheduledTick(p,this)) l.scheduleTick(p,this,2);
        }
        @Override protected void tick(BlockState s,ServerLevel l,BlockPos p,RandomSource r) {
            int power=signal(l,p);
            if(power<=0) return;
            Direction dir=s.getValue(BlockStateProperties.HORIZONTAL_FACING);
            Vec3 v=Vec3.atLowerCornerOf(dir.getNormal());
            int length=0;
            for(int i=1;i<=2+power/2;i++) {
                var at=p.relative(dir,i);
                var state=l.getBlockState(at);
                if(!state.is(GRATE.get()) && !state.getCollisionShape(l,at).isEmpty()) break;
                length=i;
                l.sendParticles(ParticleTypes.SMALL_FLAME,at.getX()+.5,at.getY()+.5,at.getZ()+.5,5,.21,.2,.21,.06);
            }
            if(length>0) for(var e:l.getEntitiesOfClass(LivingEntity.class,new AABB(p.relative(dir)).expandTowards(v.scale(length-1)))) {
                e.push(v.x*power*.085,.17,v.z*power*.085);
                e.hurtMarked=true;
            }
            l.scheduleTick(p,this,23-power);
        }
    }
    static int signal(ServerLevel l,BlockPos p) {
        return Math.min(15,Math.max(l.getBestNeighborSignal(p),QiSignal.input(l,p,false)));
    }
    static int speed(ServerLevel l,BlockPos at,boolean immortal) {
        int boost=0;
        for(Direction d:Direction.values()) {
            BlockPos pos=at.relative(d);
            if(!l.isLoaded(pos)) continue;
            var b=l.getBlockState(pos);
            if(b.is(MAGMA.get())) return immortal?4:2;
            if(b.is(BELLOWS.get())) boost=Math.max(boost,signal(l,pos));
        }
        return (immortal?2:1)*(boost>0 && Math.floorMod(l.getGameTime(),15)<boost?2:1);
    }
    private static final DeferredRegister<FluidType> TYPES=DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES,"immortalpath");
    private static final DeferredRegister<Fluid> FLUIDS=DeferredRegister.create(Registries.FLUID,"immortalpath");
    static final DeferredHolder<FluidType,FluidType> TYPE=TYPES.register("primordial_magma_fluid",
            ()->new FluidType(FluidType.Properties.create().lightLevel(15).density(2750).temperature(2200).viscosity(850)) {});
    static final DeferredHolder<Fluid,BaseFlowingFluid.Source> SOURCE=FLUIDS.register("primordial_magma_fluid",
            ()->new BaseFlowingFluid.Source(properties()) {
                @Override public void tick(Level l,BlockPos pos,net.minecraft.world.level.material.FluidState fluid) {
                    if(l.getBlockState(pos).getOptionalValue(FLEETING).orElse(false)) l.removeBlock(pos,false);
                    else super.tick(l,pos,fluid);
                }
            });
    static final DeferredHolder<Fluid,BaseFlowingFluid.Flowing> FLOW=FLUIDS.register("flowing_primordial_magma",
            ()->new BaseFlowingFluid.Flowing(properties()));
    static final DeferredBlock<LiquidBlock> MAGMA=SectContent.BLOCKS.register("primordial_magma_fluid",
            ()->new LiquidBlock(SOURCE.get(),BlockBehaviour.Properties.ofFullCopy(Blocks.WATER).lightLevel(s->15)){
                { registerDefaultState(defaultBlockState().setValue(FLEETING,false)); }
                @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) {
                    super.createBlockStateDefinition(b); b.add(FLEETING);
                }
                @Override protected void entityInside(BlockState s,Level l,BlockPos pos,net.minecraft.world.entity.Entity e) {
                    if(l instanceof ServerLevel server && e instanceof LivingEntity living && e.tickCount%10==0
                            && !(e instanceof MuspelheimEntities.Fireborn))
                        MuspelheimQualification.burn(server,living,10);
                }
            });
    private static BaseFlowingFluid.Properties properties() {
        return new BaseFlowingFluid.Properties(TYPE,SOURCE,FLOW).block(MAGMA).tickRate(4).levelDecreasePerBlock(1);
    }
    static void register(IEventBus bus) { TYPES.register(bus); FLUIDS.register(bus); }
}
