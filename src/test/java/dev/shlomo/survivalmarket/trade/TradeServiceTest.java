package dev.shlomo.survivalmarket.trade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import dev.shlomo.survivalmarket.coin.CoinAuditService;
import dev.shlomo.survivalmarket.coin.CoinLedgerSnapshot;
import dev.shlomo.survivalmarket.coin.CoinSafetyGuard;
import dev.shlomo.survivalmarket.coin.CoinService;
import dev.shlomo.survivalmarket.coin.WorldBudgetPlan;
import dev.shlomo.survivalmarket.price.PriceTier;
import dev.shlomo.survivalmarket.product.ProductDefinition;
import dev.shlomo.survivalmarket.product.RestockDefinition;
import dev.shlomo.survivalmarket.stall.StallState;
import dev.shlomo.survivalmarket.stall.StallType;
import dev.shlomo.survivalmarket.storage.MarketState;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class TradeServiceTest {
	private static final UUID PLAYER_ID = UUID.fromString("4fb94f0e-c4ea-4f52-a2ed-a0d8e250aa52");
	private MarketState state;
	private CoinSafetyGuard guard;
	private CoinService coins;
	private ItemService items;
	private ProductDefinition product;
	private SimpleContainer inventory;

	@BeforeAll
	static void bootstrapMinecraft() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		bindStackSize(Items.EMERALD);
		bindStackSize(Items.BREAD);
		bindStackSize(Items.DIRT);
	}

	private static void bindStackSize(Item item) {
		item.builtInRegistryHolder().bindComponents(
			DataComponentMap.builder().set(DataComponents.MAX_STACK_SIZE, 64).build()
		);
	}

	@BeforeEach
	void createFixture() {
		this.state = initializedState(200, 10);
		this.guard = new CoinSafetyGuard();
		this.coins = new CoinService(Items.EMERALD);
		this.items = new ItemService(Items.BREAD);
		this.product = product("TEST_PRODUCT", true, true, List.of(
			new PriceTier(6, 20, 10), new PriceTier(0, 5, 20)
		), List.of(
			new PriceTier(0, 5, 3), new PriceTier(6, 20, 2)
		));
		this.inventory = new SimpleContainer(8);
	}

	@Test
	void buyCrossesPriceTiersAndConservesCoinsAndLedger() {
		this.inventory.setItem(0, new ItemStack(Items.EMERALD, 64));
		this.inventory.setItem(1, new ItemStack(Items.EMERALD, 36));
		CoinLedgerSnapshot ledgerBefore = this.state.ledgerSnapshot();
		long accountableBefore = this.coins.countInventory(this.inventory) + principal();

		TradeResult result = service(this.product).execute(
			this.inventory, PLAYER_ID, request(TradeDirection.BUY_FROM_STALL, 6, 1), 1234
		);

		assertTrue(result.success());
		assertNotNull(result.transactionId());
		assertEquals(70, result.quote().totalPrice());
		assertEquals(30, this.coins.countInventory(this.inventory));
		assertEquals(6, this.items.count(this.inventory));
		assertEquals(4, stock());
		assertEquals(270, principal());
		assertEquals(2, revision());
		assertEquals(accountableBefore, this.coins.countInventory(this.inventory) + principal());
		assertEquals(ledgerBefore, this.state.ledgerSnapshot());
		assertJournal(result, TradeDirection.BUY_FROM_STALL, 6, 70, 10, 4, 200, 270, 1234);
	}

	@Test
	void sellCrossesPriceTiersAndMovesRealItemsAndCoins() {
		this.state.setStallStock(StallType.DIAMOND_CRAFTER, 1, this.product.productId(), 4);
		this.inventory.setItem(0, new ItemStack(Items.BREAD, 8));
		CoinLedgerSnapshot ledgerBefore = this.state.ledgerSnapshot();
		long accountableBefore = principal();

		TradeResult result = service(this.product).execute(
			this.inventory, PLAYER_ID, request(TradeDirection.SELL_TO_STALL, 6, 2), 2222
		);

		assertTrue(result.success());
		assertEquals(14, result.quote().totalPrice());
		assertEquals(2, this.items.count(this.inventory));
		assertEquals(14, this.coins.countInventory(this.inventory));
		assertEquals(10, stock());
		assertEquals(186, principal());
		assertEquals(accountableBefore, this.coins.countInventory(this.inventory) + principal());
		assertEquals(ledgerBefore, this.state.ledgerSnapshot());
		assertJournal(result, TradeDirection.SELL_TO_STALL, 6, 14, 4, 10, 200, 186, 2222);
	}

	@Test
	void batchQuotesStopAtStockBoundaries() {
		this.state.setStallStock(StallType.DIAMOND_CRAFTER, 1, this.product.productId(), 4);
		this.inventory.setItem(0, new ItemStack(Items.EMERALD, 64));
		this.inventory.setItem(7, new ItemStack(Items.EMERALD, 64));
		TradeQuote buy = service(this.product).quote(
			this.inventory, request(TradeDirection.BUY_FROM_STALL, 64, 2)
		);
		assertTrue(buy.executable());
		assertEquals(4, buy.executableAmount());

		this.state.setStallStock(StallType.DIAMOND_CRAFTER, 2, this.product.productId(), 18);
		this.inventory.setItem(1, new ItemStack(Items.BREAD, 64));
		TradeQuote sell = service(this.product).quote(
			this.inventory, request(TradeDirection.SELL_TO_STALL, 64, 3)
		);
		assertTrue(sell.executable());
		assertEquals(2, sell.executableAmount());
		assertEquals(20, sell.stockAfter());
	}

	@Test
	void batchQuotesCanBeLimitedByPlayerResources() {
		this.inventory.setItem(0, new ItemStack(Items.EMERALD, 15));
		this.inventory.setItem(1, new ItemStack(Items.BREAD, 1));

		TradeQuote buy = service(this.product).quote(
			this.inventory, request(TradeDirection.BUY_FROM_STALL, 6, 1)
		);
		assertTrue(buy.executable());
		assertEquals(1, buy.executableAmount());
		assertEquals(10, buy.totalPrice());

		TradeQuote sell = service(this.product).quote(
			this.inventory, request(TradeDirection.SELL_TO_STALL, 6, 1)
		);
		assertTrue(sell.executable());
		assertEquals(1, sell.executableAmount());
		assertEquals(2, sell.totalPrice());
		assertEquals(10, stock());
		assertEquals(200, principal());
	}

	@Test
	void staleRevisionCannotTradeOrLeaveAPartialChange() {
		this.inventory.setItem(0, new ItemStack(Items.EMERALD, 64));
		this.inventory.setItem(1, new ItemStack(Items.EMERALD, 36));
		CoinLedgerSnapshot ledgerBefore = this.state.ledgerSnapshot();
		TradeResult result = service(this.product).execute(
			this.inventory, PLAYER_ID, request(TradeDirection.BUY_FROM_STALL, 1, 0), 1
		);
		assertFailureWithoutChanges(result, TradeFailure.REVISION_CONFLICT, 100, 0, 10, 200, 1, ledgerBefore);
	}

	@Test
	void buyFailuresAreAtomic() {
		TradeResult noCoins = service(this.product).execute(
			this.inventory, PLAYER_ID, request(TradeDirection.BUY_FROM_STALL, 1, 1), 1
		);
		assertEquals(TradeFailure.INSUFFICIENT_COINS, noCoins.quote().failure());
		assertUnchanged(0, 0, 10, 200, 1);

		this.inventory.setItem(0, new ItemStack(Items.EMERALD, 64));
		SimpleContainer full = new SimpleContainer(new ItemStack(Items.EMERALD, 64));
		TradeResult noSpace = service(this.product).execute(
			full, PLAYER_ID, request(TradeDirection.BUY_FROM_STALL, 1, 1), 1
		);
		assertEquals(TradeFailure.INSUFFICIENT_ITEM_SPACE, noSpace.quote().failure());
		assertEquals(64, this.coins.countInventory(full));
		assertEquals(0, this.items.count(full));
		assertUnchanged(64, 0, 10, 200, 1);
	}

	@Test
	void sellFailuresAreAtomic() {
		TradeResult noItems = service(this.product).execute(
			this.inventory, PLAYER_ID, request(TradeDirection.SELL_TO_STALL, 1, 1), 1
		);
		assertEquals(TradeFailure.INSUFFICIENT_ITEMS, noItems.quote().failure());
		assertUnchanged(0, 0, 10, 200, 1);

		SimpleContainer full = new SimpleContainer(new ItemStack(Items.BREAD, 64));
		TradeResult noCoinSpace = service(this.product).execute(
			full, PLAYER_ID, request(TradeDirection.SELL_TO_STALL, 1, 1), 1
		);
		assertEquals(TradeFailure.INSUFFICIENT_COINS, noCoinSpace.quote().failure());
		assertEquals(64, this.items.count(full));
		assertEquals(0, this.coins.countInventory(full));
		assertUnchanged(0, 0, 10, 200, 1);

		MarketState poorState = initializedState(1, 10);
		SimpleContainer seller = new SimpleContainer(new ItemStack(Items.BREAD, 1));
		TradeResult poor = new TradeService(
			poorState, this.product, this.coins, this.items, new CoinAuditService(new CoinSafetyGuard())
		).execute(seller, PLAYER_ID, new TradeRequest(
			StallType.DIAMOND_CRAFTER, this.product.productId(), TradeDirection.SELL_TO_STALL, 1, 1
		), 1);
		assertEquals(TradeFailure.INSUFFICIENT_PRINCIPAL, poor.quote().failure());
		assertEquals(1, this.items.count(seller));
		assertEquals(0, this.coins.countInventory(seller));
		assertEquals(1, poorState.stall(StallType.DIAMOND_CRAFTER).orElseThrow().principal());
		assertEquals(10, poorState.stall(StallType.DIAMOND_CRAFTER).orElseThrow().stock(this.product.productId()));
		assertTrue(poorState.tradeLog().isEmpty());
	}

	@Test
	void stockAndDirectionRulesAreEnforcedByTheService() {
		this.state.setStallStock(StallType.DIAMOND_CRAFTER, 1, this.product.productId(), 0);
		this.inventory.setItem(0, new ItemStack(Items.EMERALD, 64));
		this.inventory.setItem(1, new ItemStack(Items.EMERALD, 36));
		assertEquals(TradeFailure.OUT_OF_STOCK, service(this.product).quote(
			this.inventory, request(TradeDirection.BUY_FROM_STALL, 1, 2)
		).failure());

		this.state.setStallStock(StallType.DIAMOND_CRAFTER, 2, this.product.productId(), 20);
		this.inventory.setItem(1, new ItemStack(Items.BREAD, 1));
		assertEquals(TradeFailure.STOCK_FULL, service(this.product).quote(
			this.inventory, request(TradeDirection.SELL_TO_STALL, 1, 3)
		).failure());

		ProductDefinition boss = product("BOSS", true, true, "PROGRESSION_MATERIAL");
		ProductDefinition cooked = product("COOKED", true, true, "COOKED_FOOD");
		assertEquals(TradeFailure.DIRECTION_NOT_ALLOWED, service(boss).quote(
			this.inventory, new TradeRequest(StallType.DIAMOND_CRAFTER, "BOSS", TradeDirection.BUY_FROM_STALL, 1, 3)
		).failure());
		assertEquals(TradeFailure.DIRECTION_NOT_ALLOWED, service(cooked).quote(
			this.inventory, new TradeRequest(StallType.DIAMOND_CRAFTER, "COOKED", TradeDirection.SELL_TO_STALL, 1, 3)
		).failure());
	}

	@Test
	void invalidAmountAndFrozenTradingDoNothing() {
		this.inventory.setItem(0, new ItemStack(Items.EMERALD, 64));
		this.inventory.setItem(1, new ItemStack(Items.EMERALD, 36));
		assertEquals(TradeFailure.INVALID_AMOUNT, service(this.product).quote(
			this.inventory, request(TradeDirection.BUY_FROM_STALL, 0, 1)
		).failure());
		assertEquals(TradeFailure.INVALID_AMOUNT, service(this.product).quote(
			this.inventory, request(TradeDirection.BUY_FROM_STALL, -1, 1)
		).failure());
		CoinAuditService audit = new CoinAuditService(this.guard);
		audit.freezeTrading("test.freeze");
		TradeResult frozen = new TradeService(this.state, this.product, this.coins, this.items, audit).execute(
			this.inventory, PLAYER_ID, request(TradeDirection.BUY_FROM_STALL, 1, 1), 1
		);
		assertFailureWithoutChanges(
			frozen, TradeFailure.TRADING_FROZEN, 100, 0, 10, 200, 1, this.state.ledgerSnapshot()
		);
	}

	@Test
	void loggerTradesWholeStacksForTwoCoinsWithoutArbitrage() {
		ProductDefinition stackProduct = new ProductDefinition(
			"STACK_LOG", "minecraft", Identifier.fromNamespaceAndPath("minecraft", "bread"), "Stacked log",
			StallType.LOGGER, "LOG", "GENERAL", 0, null, 64, 64, 640,
			true, true, 576, List.of(new PriceTier(64, 640, 2)), List.of(new PriceTier(0, 512, 1)),
			new RestockDefinition("NONE", 0, 0)
		);
		assertTrue(this.state.completeStallPrincipal(
			"stall-principal:logger", StallType.LOGGER, 128, BlockPos.ZERO, Map.of("STACK_LOG", 64L)
		));
		long loggerRevision = this.state.stall(StallType.LOGGER).orElseThrow().revision();
		this.inventory.setItem(0, new ItemStack(Items.EMERALD, 2));
		TradeService stackService = service(stackProduct);
		TradeQuote invalid = stackService.quote(this.inventory, new TradeRequest(
			StallType.LOGGER, "STACK_LOG", TradeDirection.BUY_FROM_STALL, 1, loggerRevision
		));
		assertEquals(TradeFailure.INVALID_AMOUNT, invalid.failure());

		TradeResult bought = stackService.execute(this.inventory, PLAYER_ID, new TradeRequest(
			StallType.LOGGER, "STACK_LOG", TradeDirection.BUY_FROM_STALL, 64, loggerRevision
		), 100);
		assertTrue(bought.success(), String.valueOf(bought.quote()));
		assertEquals(64, bought.quote().executableAmount());
		assertEquals(2, bought.quote().totalPrice());
		assertEquals(0, this.coins.countInventory(this.inventory));
		assertEquals(64, this.items.count(this.inventory));
		assertEquals(0, this.state.stall(StallType.LOGGER).orElseThrow().stock("STACK_LOG"));
		assertEquals(130, this.state.stall(StallType.LOGGER).orElseThrow().principal());

		TradeResult sold = stackService.execute(this.inventory, PLAYER_ID, new TradeRequest(
			StallType.LOGGER, "STACK_LOG", TradeDirection.SELL_TO_STALL, 64, loggerRevision + 1
		), 200);
		assertTrue(sold.success());
		assertEquals(64, sold.quote().executableAmount());
		assertEquals(1, sold.quote().totalPrice());
		assertEquals(1, this.coins.countInventory(this.inventory));
		assertEquals(0, this.items.count(this.inventory));
		assertEquals(64, this.state.stall(StallType.LOGGER).orElseThrow().stock("STACK_LOG"));
		assertEquals(129, this.state.stall(StallType.LOGGER).orElseThrow().principal());
		assertEquals(2, this.state.tradeLog().size());
	}

	@Test
	void pastureTradesHalfAndWholeStacksAtRarityPrices() {
		ProductDefinition pastureProduct = new ProductDefinition(
			"PASTURE_STACK", "minecraft", Identifier.fromNamespaceAndPath("minecraft", "bread"), "Pasture goods",
			StallType.PASTURE, "TEST_PRODUCT", "GENERAL", 0, null, 64, 0, 96,
			true, true, 80, List.of(new PriceTier(32, 96, 6)), List.of(new PriceTier(0, 48, 3)),
			new RestockDefinition("NONE", 0, 0)
		);
		assertEquals(32, pastureProduct.priceUnit());
		assertTrue(this.state.completeStallPrincipal(
			"stall-principal:pasture", StallType.PASTURE, 128, BlockPos.ZERO, Map.of("PASTURE_STACK", 64L)
		));
		long pastureRevision = this.state.stall(StallType.PASTURE).orElseThrow().revision();
		TradeService pastureService = service(pastureProduct);
		TradeQuote invalid = pastureService.quote(this.inventory, new TradeRequest(
			StallType.PASTURE, "PASTURE_STACK", TradeDirection.BUY_FROM_STALL, 16, pastureRevision
		));
		assertEquals(TradeFailure.INVALID_AMOUNT, invalid.failure());

		for (int slot = 0; slot < 4; slot++) {
			this.inventory.setItem(slot, new ItemStack(Items.EMERALD, 64));
		}
		TradeResult bought = pastureService.execute(this.inventory, PLAYER_ID, new TradeRequest(
			StallType.PASTURE, "PASTURE_STACK", TradeDirection.BUY_FROM_STALL, 64, pastureRevision
		), 300);
		assertTrue(bought.success(), String.valueOf(bought.quote()));
		assertEquals(64, bought.quote().executableAmount());
		assertEquals(12, bought.quote().totalPrice());
		assertEquals(244, this.coins.countInventory(this.inventory));
		assertEquals(64, this.items.count(this.inventory));
		assertEquals(0, this.state.stall(StallType.PASTURE).orElseThrow().stock("PASTURE_STACK"));
		assertEquals(140, this.state.stall(StallType.PASTURE).orElseThrow().principal());

		TradeResult sold = pastureService.execute(this.inventory, PLAYER_ID, new TradeRequest(
			StallType.PASTURE, "PASTURE_STACK", TradeDirection.SELL_TO_STALL, 64, pastureRevision + 1
		), 400);
		assertTrue(sold.success(), String.valueOf(sold.quote()));
		assertEquals(6, sold.quote().totalPrice());
		assertEquals(250, this.coins.countInventory(this.inventory));
		assertEquals(0, this.items.count(this.inventory));
		assertEquals(64, this.state.stall(StallType.PASTURE).orElseThrow().stock("PASTURE_STACK"));
		assertEquals(134, this.state.stall(StallType.PASTURE).orElseThrow().principal());

		TradeQuote halfStack = pastureService.quote(this.inventory, new TradeRequest(
			StallType.PASTURE, "PASTURE_STACK", TradeDirection.BUY_FROM_STALL, 32, pastureRevision + 2
		));
		assertTrue(halfStack.executable(), String.valueOf(halfStack));
		assertEquals(32, halfStack.executableAmount());
		assertEquals(6, halfStack.totalPrice());
		assertEquals(2, this.state.tradeLog().size());
	}

	@Test
	void currentSchemaRoundTripPreservesJournalAndRejectsDuplicateExecution() {
		this.inventory.setItem(0, new ItemStack(Items.EMERALD, 64));
		this.inventory.setItem(1, new ItemStack(Items.EMERALD, 36));
		TradeResult result = service(this.product).execute(
			this.inventory, PLAYER_ID, request(TradeDirection.BUY_FROM_STALL, 1, 1), 99
		);
		assertTrue(result.success());
		TradeJournalEntry entry = this.state.tradeLog().getFirst();

		JsonElement encoded = MarketState.CODEC.encodeStart(JsonOps.INSTANCE, this.state).getOrThrow();
		assertEquals(MarketState.CURRENT_SCHEMA_VERSION, encoded.getAsJsonObject().get("schemaVersion").getAsInt());
		MarketState restored = MarketState.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow();
		assertEquals(this.state.tradeLog(), restored.tradeLog());
		assertEquals(this.state.stalls(), restored.stalls());
		assertEquals(this.state.ledgerSnapshot(), restored.ledgerSnapshot());
		assertThrows(IllegalArgumentException.class, () -> restored.applyTrade(entry));
		assertEquals(1, restored.tradeLog().size());
		assertEquals(2, restored.stall(StallType.DIAMOND_CRAFTER).orElseThrow().revision());

		var damaged = encoded.getAsJsonObject().deepCopy();
		damaged.getAsJsonArray("tradeLog").add(damaged.getAsJsonArray("tradeLog").get(0).deepCopy());
		assertThrows(Exception.class, () -> MarketState.CODEC.parse(JsonOps.INSTANCE, damaged).getOrThrow());
	}

	private TradeService service(ProductDefinition definition) {
		return new TradeService(
			this.state, definition, this.coins, this.items, new CoinAuditService(this.guard)
		);
	}

	private TradeRequest request(TradeDirection direction, int amount, long revision) {
		return new TradeRequest(StallType.DIAMOND_CRAFTER, this.product.productId(), direction, amount, revision);
	}

	private void assertFailureWithoutChanges(
		TradeResult result,
		TradeFailure failure,
		long coinCount,
		long itemCount,
		long stock,
		long principal,
		long revision,
		CoinLedgerSnapshot ledgerBefore
	) {
		assertFalse(result.success());
		assertEquals(failure, result.quote().failure());
		assertEquals(coinCount, this.coins.countInventory(this.inventory));
		assertEquals(itemCount, this.items.count(this.inventory));
		assertEquals(stock, stock());
		assertEquals(principal, principal());
		assertEquals(revision, revision());
		assertEquals(ledgerBefore, this.state.ledgerSnapshot());
		assertTrue(this.state.tradeLog().isEmpty());
	}

	private void assertUnchanged(long coins, long items, long stock, long principal, long revision) {
		assertEquals(coins, this.coins.countInventory(this.inventory));
		assertEquals(items, this.items.count(this.inventory));
		assertEquals(stock, stock());
		assertEquals(principal, principal());
		assertEquals(revision, revision());
		assertTrue(this.state.tradeLog().isEmpty());
	}

	private void assertJournal(
		TradeResult result,
		TradeDirection direction,
		int amount,
		long total,
		long stockBefore,
		long stockAfter,
		long principalBefore,
		long principalAfter,
		long gameTime
	) {
		assertEquals(1, this.state.tradeLog().size());
		TradeJournalEntry entry = this.state.tradeLog().getFirst();
		assertEquals(result.transactionId(), entry.transactionId());
		assertEquals(PLAYER_ID, entry.playerId());
		assertEquals(StallType.DIAMOND_CRAFTER, entry.stallType());
		assertEquals(this.product.productId(), entry.productId());
		assertEquals(direction, entry.direction());
		assertEquals(amount, entry.amount());
		assertEquals(total, entry.totalPrice());
		assertEquals(stockBefore, entry.stockBefore());
		assertEquals(stockAfter, entry.stockAfter());
		assertEquals(principalBefore, entry.principalBefore());
		assertEquals(principalAfter, entry.principalAfter());
		assertEquals(result.quote().expectedRevision() + 1, entry.revision());
		assertEquals(gameTime, entry.gameTime());
	}

	private long stock() {
		return this.state.stall(StallType.DIAMOND_CRAFTER).orElseThrow().stock(this.product.productId());
	}

	private long principal() {
		return this.state.stall(StallType.DIAMOND_CRAFTER).orElseThrow().principal();
	}

	private long revision() {
		return this.state.stall(StallType.DIAMOND_CRAFTER).orElseThrow().revision();
	}

	private static MarketState initializedState(long principal, int stock) {
		MarketState state = new MarketState();
		assertTrue(state.initializeIfAbsent(new WorldBudgetPlan(32, 256, 640)));
		assertTrue(state.completeStallPrincipal(
			"stall-principal:diamond-crafter", StallType.DIAMOND_CRAFTER, principal, BlockPos.ZERO
		));
		StallState stall = state.stall(StallType.DIAMOND_CRAFTER).orElseThrow();
		state.setStallStock(StallType.DIAMOND_CRAFTER, stall.revision(), "TEST_PRODUCT", stock);
		return state;
	}

	private static ProductDefinition product(
		String id,
		boolean allowBuy,
		boolean allowSell,
		List<PriceTier> buyTiers,
		List<PriceTier> sellTiers
	) {
		return new ProductDefinition(
			id, "minecraft", Identifier.fromNamespaceAndPath("minecraft", "bread"), id,
			StallType.DIAMOND_CRAFTER, "TEST_PRODUCT", "test", 0, null, 10, 0, 20,
			allowBuy, allowSell, 20, buyTiers, sellTiers, new RestockDefinition("NONE", 0, 0)
		);
	}

	private static ProductDefinition product(String id, boolean allowBuy, boolean allowSell, String type) {
		ProductDefinition base = product(id, allowBuy, allowSell, List.of(new PriceTier(0, 20, 10)),
			List.of(new PriceTier(0, 20, 3)));
		return new ProductDefinition(
			base.productId(), base.sourceMod(), base.itemId(), base.displayName(), base.stallType(), type,
			base.guiCategory(), base.guiOrder(), base.requiredAdvancement(), base.initialStock(), base.minimumStock(),
			base.maximumStock(), base.allowPlayerBuy(), base.allowPlayerSell(), base.stopBuyingStock(),
			base.buyPriceTiers(), base.sellPriceTiers(), base.restock()
		);
	}
}
