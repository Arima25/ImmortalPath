package com.immortalpath;

import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The beginner's guide. */
@GameTestHolder(ImmortalPath.MODID)
@PrefixGameTestTemplate(false)
public class GuideTests {
    @GameTest(template = "empty")
    public static void aNewcomerIsHandedTheGuideOnce(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        Guide.welcome(player);
        Guide.welcome(player);
        helper.assertTrue(player.getInventory().countItem(Guide.BOOK.get()) == 1, "one book, once");
        var book = player.getInventory().getItem(0).get(DataComponents.WRITTEN_BOOK_CONTENT);
        helper.assertTrue(book != null && book.pages().size() == Guide.PAGES, "with every page");
        helper.assertTrue(helper.getLevel().getRecipeManager().byKey(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "beginner_guide"))
                .isPresent(), "and a way to bind another");
        helper.succeed();
    }
}
