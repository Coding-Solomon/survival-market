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
import dev.shlomo.survivalmarket.trade.TradeJournalEntry;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Real-world checks loaded only by the isolated integration-test mod. */
public final class MarketGameTests {
	public MarketGameTests() {
	}

	@GameTest(maxTicks = 100)
	public void realWorldMarketBootstrap(GameTestHelper helper) {
		MarketState state = MarketStateStore.get(helper.getLevel().getServer());
		helper.assertTrue(state.isInitialized(), "Real world market budget was not initialized");
		helper.assertValueEqual(5, state.stalls().size(), "Real world stall count");
		helper.assertValueEqual(928L, state.ledgerSnapshot().initialTotal(), "Fixed world budget");
		var boardState = ModBlocks.TRADING_BOARD.defaultBlockState();
		helper.assertTrue(boardState.requiresCorrectToolForDrops(), "Trading board must require the correct tool for drops");
		helper.assertTrue(boardState.is(BlockTags.MINEABLE_WITH_AXE), "Trading board must be mineable with an axe");
		helper.assertValueEqual(623, MarketRuntime.catalog().catalog().size(), "Bundled plus data-pack product count");
		helper.assertValueEqual(92, MarketRuntime.catalog().catalog().forStall(StallType.MINER).size(), "Expanded miner count");
		helper.assertValueEqual(364, MarketRuntime.catalog().catalog().forStall(StallType.QUARRY).size(), "Expanded quarry count");
		helper.assertTrue(MarketRuntime.verifyIntegrationCatalog().missingItems().isEmpty(),
			"Every loaded integration item in the expanded catalog must exist");
		var loggerProducts = MarketRuntime.catalog().catalog().forStall(StallType.LOGGER);
		helper.assertValueEqual(48, loggerProducts.size(), "Logger product count");
		for (ProductDefinition logger : loggerProducts) {
			helper.assertValueEqual(64, logger.tradeUnit(), "Logger trade unit");
			helper.assertValueEqual(64L,
				state.stall(StallType.LOGGER).orElseThrow().stock(logger.productId()), "Logger initial stack stock");
			helper.assertValueEqual(2, new dev.shlomo.survivalmarket.price.PriceService()
				.buyPrice(logger, 64).orElseThrow(), "Logger stack buy price");
			helper.assertTrue(logger.restock().interval() == 6 && logger.restock().maximumInterval() == 12
				&& logger.restock().amount() == 64, "Logger random restock rule");
		}
		SurvivalMarketMod.LOGGER.info(
			"Real world bootstrap passed: stalls={}, generatedCoins={}, pendingCoins={}",
			state.stalls().size(), state.ledgerSnapshot().generatedTotal(), state.ledgerSnapshot().pendingGeneration()
		);
		helper.succeed();
	}

	@GameTest(maxTicks = 100)
	public void realMenuTradeAndDiskReload(GameTestHelper helper) {
		MarketState state = MarketStateStore.get(helper.getLevel().getServer());
		ProductDefinition tea = MarketRuntime.catalog().catalog().find("ganyssurface_tea_leaves").orElseThrow();
		Item teaItem = BuiltInRegistries.ITEM.getOptional(tea.itemId()).orElseThrow();
		StallState initialStall = state.stall(StallType.PASTURE).orElseThrow();

		if (!state.tradeLog().isEmpty()) {
			assertPersistedTrade(helper, state, tea, 4);
			SurvivalMarketMod.LOGGER.info(
				"Real disk reload passed: stock={}, principal={}, journal={}, restocks={}",
				initialStall.stock(tea.productId()), initialStall.principal(), state.tradeLog().size(), state.restocks().size()
			);
			helper.succeed();
			return;
		}

		helper.assertValueEqual(32L, initialStall.stock(tea.productId()), "Initial tea stock");
		helper.assertValueEqual(128L, initialStall.principal(), "Initial pasture principal");
		long initialRevision = initialStall.revision();
		var ledgerBefore = state.ledgerSnapshot();

		BlockPos relativeBoard = new BlockPos(1, 1, 1);
		helper.setBlock(relativeBoard, ModBlocks.TRADING_BOARD);
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		BlockPos absoluteBoard = helper.absolutePos(relativeBoard);
		player.teleportTo(absoluteBoard.getX() + 0.5, absoluteBoard.getY() + 1.0, absoluteBoard.getZ() + 2.5);
		player.getInventory().setItem(9, new ItemStack(ModItems.COIN, 64));
		helper.useBlock(relativeBoard, player);
		helper.assertTrue(player.containerMenu instanceof MarketMenu, "Right click did not open the real server menu");
		MarketMenu menu = (MarketMenu) player.containerMenu;

		menu.clicked(GuiLayout.BOARD_STALL_SLOTS.get(4), 0, ContainerInput.PICKUP, player);
		menu.clicked(GuiLayout.CATEGORY_SLOTS.getFirst(), 0, ContainerInput.PICKUP, player);
		int teaSlot = findProductSlot(menu, teaItem);
		helper.assertTrue(teaSlot >= 0, "Tea was not visible in the real product list");
		helper.assertTrue(menu.quickMoveStack(player, teaSlot).isEmpty(), "Display item escaped through quick move");
		menu.clicked(teaSlot, 0, ContainerInput.PICKUP, player);
		helper.assertTrue(menu.getSlot(GuiLayout.DETAIL_BUY_ONE).getItem().is(teaItem), "Buy-one button missing");

		menu.clicked(GuiLayout.DETAIL_BUY_ONE, 0, ContainerInput.PICKUP, player);
		helper.assertValueEqual(62L, count(player, ModItems.COIN), "Coin balance after buying tea");
		helper.assertValueEqual(32L, count(player, teaItem), "Real tea item after purchase");
		StallState afterBuy = state.stall(StallType.PASTURE).orElseThrow();
		helper.assertValueEqual(0L, afterBuy.stock(tea.productId()), "Stock after purchase");
		helper.assertValueEqual(130L, afterBuy.principal(), "Principal after purchase");
		helper.assertValueEqual(initialRevision + 1, afterBuy.revision(), "Revision after purchase");
		helper.assertValueEqual(ledgerBefore, state.ledgerSnapshot(), "Purchase changed the fixed coin ledger");

		helper.assertTrue(menu.getSlot(GuiLayout.DETAIL_SELL_ONE).getItem().is(ModItems.COIN), "Sell-one button missing");
		menu.clicked(GuiLayout.DETAIL_SELL_ONE, 0, ContainerInput.PICKUP, player);
		helper.assertValueEqual(63L, count(player, ModItems.COIN), "Coin balance after selling tea");
		helper.assertValueEqual(0L, count(player, teaItem), "Tea remained in inventory after sale");
		assertPersistedTrade(helper, state, tea, 2);
		helper.assertValueEqual(initialRevision + 2,
			state.stall(StallType.PASTURE).orElseThrow().revision(), "Revision after sale");
		helper.assertValueEqual(ledgerBefore, state.ledgerSnapshot(), "Sale changed the fixed coin ledger");

		List<TradeJournalEntry> journal = state.tradeLog();
		helper.assertValueEqual(2, journal.size(), "Real menu transaction journal size");
		TradeJournalEntry purchase = journal.getFirst();
		TradeJournalEntry sale = journal.get(1);
		helper.assertValueEqual(TradeDirection.BUY_FROM_STALL, purchase.direction(), "First journal direction");
		helper.assertValueEqual(2L, purchase.totalPrice(), "Real purchase price");
		helper.assertValueEqual(TradeDirection.SELL_TO_STALL, sale.direction(), "Second journal direction");
		helper.assertValueEqual(1L, sale.totalPrice(), "Real sale price");
		helper.assertTrue(purchase.transactionId() != sale.transactionId(), "Transactions need distinct IDs");
		helper.assertTrue(state.restocks().containsKey(tea.productId()), "Restock countdown was not scheduled");

		SurvivalMarketMod.LOGGER.info(
			"Real menu trade and save passed: buyHalfStackPrice=2, sellHalfStackPrice=1, stock={}, principal={}, journal=2",
			state.stall(StallType.PASTURE).orElseThrow().stock(tea.productId()),
			state.stall(StallType.PASTURE).orElseThrow().principal()
		);
		helper.succeed();
	}

	@GameTest(maxTicks = 100)
	public void realSearchCommandFindsAndOpensTheCorrectStallProduct(GameTestHelper helper) {
		BlockPos relativeBoard = new BlockPos(1, 1, 1);
		helper.setBlock(relativeBoard, ModBlocks.TRADING_BOARD);
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		BlockPos absoluteBoard = helper.absolutePos(relativeBoard);
		player.teleportTo(absoluteBoard.getX() + 0.5, absoluteBoard.getY() + 1.0, absoluteBoard.getZ() + 2.5);

		helper.getLevel().getServer().getCommands().performPrefixedCommand(
			player.createCommandSourceStack(), "market search 侦测器"
		);
		helper.assertTrue(player.containerMenu instanceof MarketMenu, "Search command did not open a real menu");
		MarketMenu menu = (MarketMenu) player.containerMenu;
		int observerSlot = findProductSlot(menu, net.minecraft.world.item.Items.OBSERVER);
		helper.assertTrue(observerSlot >= 0, "Chinese search did not find the observer");
		menu.clicked(observerSlot, 0, ContainerInput.PICKUP, player);
		helper.assertTrue(menu.getSlot(GuiLayout.DETAIL_PRODUCT).getItem().is(net.minecraft.world.item.Items.OBSERVER),
			"Search result did not open observer details");
		helper.assertTrue(menu.getSlot(GuiLayout.DETAIL_BUY_ONE).getItem().is(net.minecraft.world.item.Items.OBSERVER),
			"Search result did not retain the miner trade buttons");

		menu.clicked(GuiLayout.PREVIOUS, 0, ContainerInput.PICKUP, player);
		helper.assertTrue(findProductSlot(menu, net.minecraft.world.item.Items.OBSERVER) >= 0,
			"Returning from details lost the search results");
		menu.clicked(GuiLayout.SECONDARY_BACK, 0, ContainerInput.PICKUP, player);
		helper.assertTrue(menu.getSlot(GuiLayout.BOARD_STALL_SLOTS.getFirst()).getItem().is(net.minecraft.world.item.Items.DIAMOND_PICKAXE),
			"Leaving search did not return to the board");

		helper.getLevel().getServer().getCommands().performPrefixedCommand(
			player.createCommandSourceStack(), "market search MINECRAFT:OBSERVER"
		);
		helper.assertTrue(player.containerMenu instanceof MarketMenu, "Item ID search did not reopen the menu");
		menu = (MarketMenu) player.containerMenu;
		helper.assertTrue(findProductSlot(menu, net.minecraft.world.item.Items.OBSERVER) >= 0,
			"Case-insensitive item ID search failed");
		helper.getLevel().getServer().getCommands().performPrefixedCommand(
			player.createCommandSourceStack(), "market search 绝对不存在的商品"
		);
		helper.assertTrue(player.containerMenu instanceof MarketMenu, "Empty search results should remain readable");
		helper.assertTrue(((MarketMenu) player.containerMenu).getSlot(GuiLayout.DETAIL_PRODUCT).getItem()
			.is(net.minecraft.world.item.Items.BARRIER), "Unknown search did not show its empty state");
		SurvivalMarketMod.LOGGER.info("Real market search command and result navigation passed");
		helper.succeed();
	}

	@GameTest(maxTicks = 100)
	public void menuExplainsStockCapAndMissingPlayerResources(GameTestHelper helper) {
		MarketState state = MarketStateStore.get(helper.getLevel().getServer());
		ProductDefinition product = MarketRuntime.catalog().catalog()
			.find("expansion_twilightforest_liveroot_block").orElseThrow();
		StallState stall = state.stall(StallType.MINER).orElseThrow();
		state.setStallStock(StallType.MINER, stall.revision(), product.productId(), product.stopBuyingStock());
		BlockPos relativeBoard = new BlockPos(1, 1, 1);
		helper.setBlock(relativeBoard, ModBlocks.TRADING_BOARD);
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		BlockPos absoluteBoard = helper.absolutePos(relativeBoard);
		player.teleportTo(absoluteBoard.getX() + 0.5, absoluteBoard.getY() + 1.0, absoluteBoard.getZ() + 2.5);
		helper.getLevel().getServer().getCommands().performPrefixedCommand(
			player.createCommandSourceStack(), "market search 活根块"
		);
		MarketMenu menu = (MarketMenu) player.containerMenu;
		Item liverootBlock = BuiltInRegistries.ITEM.getOptional(product.itemId()).orElseThrow();
		int slot = findProductSlot(menu, liverootBlock);
		helper.assertTrue(slot >= 0, "Stock-cap probe product was not searchable");
		helper.assertTrue(lore(menu.getSlot(slot).getItem()).contains("暂停收购：库存 56 / 收购上限 56"),
			"Stock-cap reason was not shown directly on the product");
		menu.clicked(slot, 0, ContainerInput.PICKUP, player);
		helper.assertTrue(lore(menu.getSlot(GuiLayout.DETAIL_PRODUCT).getItem())
			.contains("暂停收购：库存 56 / 收购上限 56"), "Stock-cap reason missing from details");

		stall = state.stall(StallType.MINER).orElseThrow();
		state.setStallStock(StallType.MINER, stall.revision(), product.productId(), 32);
		helper.getLevel().getServer().getCommands().performPrefixedCommand(
			player.createCommandSourceStack(), "market search 活根块"
		);
		menu = (MarketMenu) player.containerMenu;
		slot = findProductSlot(menu, liverootBlock);
		menu.clicked(slot, 0, ContainerInput.PICKUP, player);
		String detail = lore(menu.getSlot(GuiLayout.DETAIL_PRODUCT).getItem());
		helper.assertTrue(detail.contains("金币不足：当前 0 / 单次需要 9"), "Missing coin explanation: " + detail);

		stall = state.stall(StallType.MINER).orElseThrow();
		state.setStallStock(StallType.MINER, stall.revision(), product.productId(), 0);
		helper.getLevel().getServer().getCommands().performPrefixedCommand(
			player.createCommandSourceStack(), "market search 活根块"
		);
		menu = (MarketMenu) player.containerMenu;
		slot = findProductSlot(menu, liverootBlock);
		menu.clicked(slot, 0, ContainerInput.PICKUP, player);
		detail = lore(menu.getSlot(GuiLayout.DETAIL_PRODUCT).getItem());
		helper.assertTrue(detail.contains("物品不足：当前 0 / 单次需要 32"), "Missing item explanation: " + detail);
		SurvivalMarketMod.LOGGER.info("Specific stock-cap, coin and item explanations passed");
		helper.succeed();
	}

	private static String lore(ItemStack stack) {
		var lore = stack.get(DataComponents.LORE);
		return lore == null ? "" : String.join("\n", lore.lines().stream().map(Component::getString).toList());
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

	private static void assertPersistedTrade(GameTestHelper helper, MarketState state, ProductDefinition tea, int expectedJournal) {
		StallState stall = state.stall(StallType.PASTURE).orElseThrow();
		helper.assertValueEqual(32L, stall.stock(tea.productId()), "Persisted tea stock");
		helper.assertValueEqual(129L, stall.principal(), "Persisted pasture principal");
		helper.assertValueEqual(expectedJournal, state.tradeLog().size(), "Persisted transaction journal size");
		helper.assertTrue(state.restocks().containsKey(tea.productId()), "Persisted restock countdown missing");
	}
}
