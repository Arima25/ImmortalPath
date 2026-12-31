package com.immortalpath;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FlowerBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;

/** Wild tea leaves, the mountain flask and the materials used by courtyard artisans. */
public final class MortalFarming {
    static final DeferredBlock<FlowerBlock> LEAF = SectContent.BLOCKS.registerBlock("bitter_tea",
            p -> new FlowerBlock(MobEffects.MOVEMENT_SPEED, 3, p),
            BlockBehaviour.Properties.of().noCollission().instabreak().sound(SoundType.GRASS));
    static final DeferredItem<Item> RICE = SectContent.ITEMS.register("spirit_rice",
            () -> new Item(new Item.Properties().food(new net.minecraft.world.food.FoodProperties.Builder()
                    .nutrition(5).saturationModifier(.7f).build())));
    static final DeferredItem<Item> FROST = SectContent.ITEMS.registerSimpleItem("frost_herb");
    static final DeferredItem<Item> PETAL = SectContent.ITEMS.registerSimpleItem("pale_plum_petal");
    static final DeferredItem<Item> ASH = SectContent.ITEMS.registerSimpleItem("spirit_ash");
    static final DeferredItem<Item> BAMBOO = SectContent.ITEMS.registerSimpleItem("iron_bamboo");
    static final DeferredItem<Item> SILK = SectContent.ITEMS.registerSimpleItem("jade_mulberry");
    static final DeferredItem<Item> SLIP = SectContent.ITEMS.registerSimpleItem("lore_slip");
    static final DeferredItem<Item> SPRING = SectContent.ITEMS.registerSimpleItem("mountain_water");
    static final DeferredItem<Flask> FLASK = SectContent.ITEMS.register("spring_flask", Flask::new);

    static void register() {
        SectContent.ITEMS.registerSimpleBlockItem(LEAF);
    }

    static class Flask extends Item {
        Flask() {
            super(new Properties());
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            var hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.SOURCE_ONLY);
            ItemStack held = player.getItemInHand(hand);
            BlockPos at = hit.getBlockPos();
            if (hit.getType() != HitResult.Type.BLOCK || !level.getFluidState(at).is(FluidTags.WATER)) {
                return InteractionResultHolder.pass(held);
            }
            if (at.getY() <= 100 && !Artifact.inside(player)) {
                if (!level.isClientSide) Progression.tell(player, "tea_spring");
                return InteractionResultHolder.fail(held);
            }
            return InteractionResultHolder.sidedSuccess(ItemUtils.createFilledResult(held, player, SPRING.toStack()),
                    level.isClientSide);
        }
    }
}
