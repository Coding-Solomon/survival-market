package dev.shlomo.survivalmarket.integrationprobe;

import dev.shlomo.survivalmarket.MarketRuntime;
import dev.shlomo.survivalmarket.SurvivalMarketMod;
import dev.shlomo.survivalmarket.gui.GuiLayout;
import dev.shlomo.survivalmarket.gui.MarketMenu;
import dev.shlomo.survivalmarket.product.ProductDefinition;
import dev.shlomo.survivalmarket.registry.ModBlocks;
import dev.shlomo.survivalmarket.registry.ModItems;
import dev.shlomo.survivalmarket.stall.StallState;
import dev.shlomo.survivalmarket.stall.StallType;
import dev.shlomo.survivalmarket.storage.MarketState;
import dev.shlomo.survivalmarket.storage.MarketStateStore;
import dev.shlomo.survivalmarket.trade.TradeDirection;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Real enabled-world data-pack registration and a half-stack miner trade. */
public final class ExpansionGameTests {
	private static final String PRODUCT_ID = "expansion_minecraft_observer";

	public ExpansionGameTests() {
	}

	@GameTest(maxTicks = 100)
	public void realExpansionTradeAndReload(GameTestHelper helper) {
		MarketState state = MarketStateStore.get(helper.getLevel().getServer());
		helper.assertTrue(MarketRuntime.verifyIntegrationCatalog().missingItems().isEmpty(),
			"Every enabled expansion item must exist in the real registry");
		for (StallType stall : StallType.values()) {
			var products = MarketRuntime.catalog().catalog().forStall(stall);
			helper.assertTrue(MarketRuntime.catalog().catalog().visibleCategories(products).size()
				<= GuiLayout.CATEGORY_SLOTS.size(), "Too many categories for " + stall);
		}
		ProductDefinition product = MarketRuntime.catalog().catalog().find(PRODUCT_ID).orElseThrow();
		Item observer = BuiltInRegistries.ITEM.getOptional(product.itemId()).orElseThrow();
		helper.assertValueEqual(Items.OBSERVER, observer, "Real registered expansion item");
		StallState initial = state.stall(StallType.MINER).orElseThrow();
		helper.assertValueEqual(32L, initial.stock(PRODUCT_ID), "Data-pack initial half-stack stock");
		var priorTrades = state.tradeLog().stream().filter(entry -> entry.productId().equals(PRODUCT_ID)).toList();
		if (!priorTrades.isEmpty()) {
			helper.assertValueEqual(2, priorTrades.size(), "Persisted expansion journal size");
			helper.assertValueEqual(TradeDirection.BUY_FROM_STALL, priorTrades.getFirst().direction(), "Expansion buy persisted");
			helper.assertValueEqual(TradeDirection.SELL_TO_STALL, priorTrades.get(1).direction(), "Expansion sale persisted");
			helper.assertTrue(state.restocks().containsKey(PRODUCT_ID), "Expansion restock state persisted");
			SurvivalMarketMod.LOGGER.info("Real expansion disk reload passed: stock={}, journal=2", initial.stock(PRODUCT_ID));
			helper.succeed();
			return;
		}

		long initialPrincipal = initial.principal();
		long initialRevision = initial.revision();
		var ledgerBefore = state.ledgerSnapshot();
		BlockPos relativeBoard = new BlockPos(1, 1, 1);
		helper.setBlock(relativeBoard, ModBlocks.TRADING_BOARD);
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		BlockPos absoluteBoard = helper.absolutePos(relativeBoard);
		player.teleportTo(absoluteBoard.getX() + 0.5, absoluteBoard.getY() + 1.0, absoluteBoard.getZ() + 2.5);
		player.getInventory().setItem(9, new ItemStack(ModItems.COIN, 64));
		player.getInventory().setItem(10, new ItemStack(ModItems.COIN, 64));
		helper.useBlock(relativeBoard, player);
		helper.assertTrue(player.containerMenu instanceof MarketMenu, "Expansion board menu did not open");
		MarketMenu menu = (MarketMenu) player.containerMenu;
		menu.clicked(GuiLayout.BOARD_STALL_SLOTS.get(1), 0, ContainerInput.PICKUP, player);
		menu.clicked(GuiLayout.CATEGORY_SLOTS.get(2), 0, ContainerInput.PICKUP, player);
		int productSlot = findProductSlot(menu, observer);
		helper.assertTrue(productSlot >= 0, "Data-pack observer was not visible in the redstone category");
		menu.clicked(productSlot, 0, ContainerInput.PICKUP, player);
		menu.clicked(GuiLayout.DETAIL_BUY_ONE, 0, ContainerInput.PICKUP, player);
		helper.assertValueEqual(121L, count(player, ModItems.COIN), "Expansion purchase coins");
		helper.assertValueEqual(32L, count(player, observer), "Expansion purchased half stack");
		menu.clicked(GuiLayout.DETAIL_SELL_ONE, 0, ContainerInput.PICKUP, player);
		helper.assertValueEqual(124L, count(player, ModItems.COIN), "Expansion sale coins");
		helper.assertValueEqual(0L, count(player, observer), "Expansion sold half stack");
		StallState after = state.stall(StallType.MINER).orElseThrow();
		helper.assertValueEqual(32L, after.stock(PRODUCT_ID), "Expansion round-trip stock");
		helper.assertValueEqual(initialPrincipal + 4, after.principal(), "Expansion round-trip principal");
		helper.assertValueEqual(initialRevision + 2, after.revision(), "Expansion round-trip revision");
		helper.assertValueEqual(ledgerBefore, state.ledgerSnapshot(), "Expansion trades changed fixed ledger");
		helper.assertValueEqual(2L,
			state.tradeLog().stream().filter(entry -> entry.productId().equals(PRODUCT_ID)).count(),
			"Expansion real trade journal entries");
		SurvivalMarketMod.LOGGER.info("Real expansion trade and save passed: observerBuyHalfStack=7, observerSellHalfStack=3");
		helper.succeed();
	}

	private static int findProductSlot(MarketMenu menu, Item item) {
		for (int slot = GuiLayout.PRODUCT_START; slot < GuiLayout.PRODUCT_START + GuiLayout.PRODUCTS_PER_PAGE; slot++) {
			if (menu.getSlot(slot).getItem().is(item)) {
				return slot;
			}
		}
		return -1;
	}

	private static long count(ServerPlayer player, Item item) {
		long count = 0;
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
			ItemStack stack = player.getInventory().getItem(slot);
			if (stack.is(item)) {
				count += stack.getCount();
			}
		}
		return count;
	}
}
