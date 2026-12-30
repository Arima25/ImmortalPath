package com.immortalpath;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundOpenBookPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.registries.DeferredItem;

import java.util.ArrayList;
import java.util.List;

/**
 * The beginner's guide: a book every player is handed the first time they enter a world, and can bind again from a book
 * and a stick. Its words are translation keys written by gen_guide.py, and it names the reader's own key bindings.
 * What it says about progression must be changed when the rules change.
 */
public class Guide {
    /** How many pages gen_guide.py writes. */
    public static final int PAGES = 18;
    private static final String GIVEN = "immortalpath_guide";

    public static final DeferredItem<BookItem> BOOK = SectContent.ITEMS.register("beginner_guide", BookItem::new);

    static void register() {
        NeoForge.EVENT_BUS.register(Guide.class);
    }

    /** The keys a page speaks of, as its %s in order. */
    private static Object[] keys(int page) {
        return switch (page) {
            case 2 -> new Object[]{key("key.immortalpath.character"), key("key.immortalpath.roll"), key("key.immortalpath.parry")};
            case 4 -> new Object[]{key("key.sneak")};
            case 12 -> new Object[]{key("key.immortalpath.character"), key("key.immortalpath.weapon_art")};
            default -> new Object[0];
        };
    }

    private static Component key(String name) {
        return Component.keybind(name);
    }

    static WrittenBookContent content() {
        List<Filterable<Component>> pages = new ArrayList<>();
        for (int i = 1; i <= PAGES; i++) {
            pages.add(Filterable.passThrough(Component.translatable("guide.immortalpath.page_" + i, keys(i))));
        }
        return new WrittenBookContent(Filterable.passThrough("Wanderer's Primer"), "An Old Wanderer", 0, pages, true);
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        welcome(event.getEntity());
    }

    /** Hands the book over once in a player's time in this world, deaths and all. */
    static void welcome(Player player) {
        CompoundTag data = player.getPersistentData();
        CompoundTag kept = data.getCompound(Player.PERSISTED_NBT_TAG);
        if (kept.getBoolean(GIVEN)) return;
        kept.putBoolean(GIVEN, true);
        data.put(Player.PERSISTED_NBT_TAG, kept);
        ItemStack book = new ItemStack(BOOK.get());
        if (!player.getInventory().add(book)) player.drop(book, false);
    }

    public static class BookItem extends Item {
        public BookItem() {
            super(new Item.Properties().stacksTo(1).component(DataComponents.WRITTEN_BOOK_CONTENT, content()));
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            // vanilla's openItemGui answers only to its own written book; the reader's screen takes any item with pages
            if (player instanceof ServerPlayer server && server.connection != null) {
                server.connection.send(new ClientboundOpenBookPacket(hand));
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
    }
}
