package com.immortalpath;

import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredItem;

/** Tokens that call a slain court master back. The Loom's is {@link SectCourt#CHALLENGE}. */
public class RematchTokens {
    public static final DeferredItem<Item> THUNDER = SectContent.ITEMS.registerSimpleItem("thunder_challenge",
            new Item.Properties().stacksTo(16));
    public static final DeferredItem<Item> BONE = SectContent.ITEMS.registerSimpleItem("bone_challenge",
            new Item.Properties().stacksTo(16));

    static void register() {} // loading the class registers the tokens

    static Item forKind(SectCourt.Kind kind) {
        return switch (kind) {
            case THUNDER -> THUNDER.get();
            case LOOM -> SectCourt.CHALLENGE.get();
            case GHOST -> BONE.get();
        };
    }
}
