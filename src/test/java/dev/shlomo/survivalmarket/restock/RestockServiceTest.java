package dev.shlomo.survivalmarket.restock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.JsonOps;
import dev.shlomo.survivalmarket.coin.CoinLedgerSnapshot;
import dev.shlomo.survivalmarket.coin.WorldBudgetPlan;
import dev.shlomo.survivalmarket.price.PriceTier;
import dev.shlomo.survivalmarket.product.GuiCategory;
import dev.shlomo.survivalmarket.product.ProductCatalog;
import dev.shlomo.survivalmarket.product.ProductDefinition;
import dev.shlomo.survivalmarket.product.RestockDefinition;
import dev.shlomo.survivalmarket.stall.StallType;
import dev.shlomo.survivalmarket.storage.MarketState;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class RestockServiceTest {
	private MarketState state;
	private RestockService service;

	@BeforeEach
	void createFixture() {
		ProductDefinition basic = product("BASIC", 8, 8, 20, new RestockDefinition("BASIC", 2, 4));
		ProductDefinition rare = product("RARE", 6, 0, 12, new RestockDefinition("RARE_REFRESH", 3, 2));
		ProductDefinition none = product("NONE", 0, 0, 10, new RestockDefinition("NONE", 0, 0));
		this.service = new RestockService(new ProductCatalog(
			true, List.of(new GuiCategory("GENERAL", "General", 0, null)), List.of(basic, rare, none)
		));
		this.state = new MarketState();
		assertTrue(this.state.initializeIfAbsent(new WorldBudgetPlan(32, 256, 640)));
		assertTrue(this.state.completeStallPrincipal(
			"stall-principal:diamond-crafter", StallType.DIAMOND_CRAFTER, 128, BlockPos.ZERO,
			Map.of("BASIC", 8L, "RARE", 6L)
		));
	}

	@Test
	void firstRunOnlySchedulesEnabledProductsWithoutChangingValue() {
		CoinLedgerSnapshot ledger = this.state.ledgerSnapshot();
		RestockReport report = this.service.run(this.state, 0);

		assertEquals(new RestockReport(2, 0, 0, 0), report);
		assertEquals(2, this.state.restocks().size());
		assertEquals(40, next("BASIC"));
		assertEquals(60, next("RARE"));
		assertTrue(this.state.restock("NONE").isEmpty());
		assertUnchangedValue(ledger);
		assertEquals(8, stock("BASIC"));
		assertEquals(6, stock("RARE"));
	}

	@Test
	void basicStockRestocksGraduallyOnlyUpToMinimum() {
		setStock("BASIC", 0);
		this.service.run(this.state, 0);
		assertEquals(new RestockReport(0, 0, 0, 0), this.service.run(this.state, 39));
		assertEquals(0, stock("BASIC"));

		assertEquals(new RestockReport(0, 1, 1, 4), this.service.run(this.state, 40));
		assertEquals(4, stock("BASIC"));
		assertEquals(80, next("BASIC"));
		assertEquals(2, revision());
		assertEquals(4, this.service.run(this.state, 80).addedItems());
		assertEquals(8, stock("BASIC"));
		assertEquals(3, revision());
		assertEquals(0, this.service.run(this.state, 120).addedItems());
		assertEquals(8, stock("BASIC"));
		assertEquals(3, revision());
		assertEquals(128, principal());
	}

	@Test
	void rareStockCanSellOutThenRefreshOnlyUpToInitialStock() {
		setStock("RARE", 0);
		this.service.run(this.state, 0);

		this.service.run(this.state, 60);
		assertEquals(2, stock("RARE"));
		this.service.run(this.state, 120);
		assertEquals(4, stock("RARE"));
		this.service.run(this.state, 180);
		assertEquals(6, stock("RARE"));
		assertEquals(0, this.service.run(this.state, 240).addedItems());
		assertEquals(6, stock("RARE"));
		assertEquals(300, next("RARE"));
		assertEquals(128, principal());
	}

	@Test
	void missedPeriodsAreCaughtUpAndCappedAtTarget() {
		setStock("BASIC", 0);
		this.service.run(this.state, 0);
		CoinLedgerSnapshot ledger = this.state.ledgerSnapshot();

		RestockReport report = this.service.run(this.state, 200);

		assertEquals(new RestockReport(0, 2, 1, 8), report);
		assertEquals(8, stock("BASIC"));
		assertEquals(240, next("BASIC"));
		assertEquals(200, this.state.restock("BASIC").orElseThrow().lastRestockGameTime());
		assertUnchangedValue(ledger);
	}

	@Test
	void playerSoldStockAboveTargetIsNeverRemoved() {
		setStock("BASIC", 18);
		setStock("RARE", 12);
		this.service.run(this.state, 0);
		long revision = revision();

		RestockReport report = this.service.run(this.state, 100);

		assertEquals(2, report.dueProducts());
		assertEquals(0, report.addedItems());
		assertEquals(18, stock("BASIC"));
		assertEquals(12, stock("RARE"));
		assertEquals(revision, revision());
		assertEquals(120, next("BASIC"));
		assertEquals(120, next("RARE"));
	}

	@Test
	void randomRestockUsesSixToTwelveSecondsAndAddsOneStack() {
		ProductDefinition randomProduct = product(
			"RANDOM", 0, 64, 640, new RestockDefinition("BASIC", 6, 12, 64)
		);
		RestockService randomService = new RestockService(new ProductCatalog(
			true, List.of(new GuiCategory("GENERAL", "General", 0, null)), List.of(randomProduct)
		), new Random(7));
		MarketState randomState = new MarketState();
		assertTrue(randomState.initializeIfAbsent(new WorldBudgetPlan(32, 256, 640)));
		assertTrue(randomState.completeStallPrincipal(
			"stall-principal:diamond-crafter", StallType.DIAMOND_CRAFTER, 128, BlockPos.ZERO, Map.of("RANDOM", 0L)
		));

		assertEquals(new RestockReport(1, 0, 0, 0), randomService.run(randomState, 0));
		long first = next(randomState, "RANDOM");
		assertTrue(first >= 120 && first <= 240);
		assertEquals(0, randomService.run(randomState, first - 1).dueProducts());
		assertEquals(new RestockReport(0, 1, 1, 64), randomService.run(randomState, first));
		assertEquals(64, stock(randomState, "RANDOM"));
		long second = next(randomState, "RANDOM");
		assertTrue(second - first >= 120 && second - first <= 240);

		MarketState legacyState = new MarketState();
		assertTrue(legacyState.initializeIfAbsent(new WorldBudgetPlan(32, 256, 640)));
		assertTrue(legacyState.completeStallPrincipal(
			"stall-principal:diamond-crafter", StallType.DIAMOND_CRAFTER, 128, BlockPos.ZERO, Map.of("RANDOM", 0L)
		));
		legacyState.scheduleRestock(RestockState.schedule("RANDOM", StallType.DIAMOND_CRAFTER, 5000));
		assertEquals(new RestockReport(1, 0, 0, 0), randomService.run(legacyState, 100));
		long migrated = next(legacyState, "RANDOM");
		assertTrue(migrated - 100 >= 120 && migrated - 100 <= 240);
		assertEquals(0, stock(legacyState, "RANDOM"));
	}

	@Test
	void batchProductShortensLegacyCountdownAndRestocksAWholeTradingUnit() {
		ProductDefinition batch = new ProductDefinition(
			"BATCH", "minecraft", Identifier.fromNamespaceAndPath("minecraft", "bread"), "Batch",
			StallType.MINER, "TEST", "GENERAL", 0, null, 32, 8, 96,
			true, true, 96, List.of(new PriceTier(0, 96, 10)), List.of(new PriceTier(0, 96, 2)),
			new RestockDefinition("BASIC", 60, 32)
		);
		RestockService batchService = new RestockService(new ProductCatalog(
			true, List.of(new GuiCategory("GENERAL", "General", 0, null)), List.of(batch)
		));
		MarketState batchState = new MarketState();
		assertTrue(batchState.initializeIfAbsent(new WorldBudgetPlan(32, 256, 640)));
		assertTrue(batchState.completeStallPrincipal(
			"stall-principal:miner", StallType.MINER, 128, BlockPos.ZERO, Map.of("BATCH", 16L)
		));
		batchState.scheduleRestock(RestockState.schedule("BATCH", StallType.MINER, 12000));

		assertEquals(new RestockReport(1, 0, 0, 0), batchService.run(batchState, 100));
		assertEquals(1300, next(batchState, "BATCH"));
		assertEquals(16, batchState.stall(StallType.MINER).orElseThrow().stock("BATCH"));
		assertEquals(new RestockReport(0, 1, 1, 16), batchService.run(batchState, 1300));
		assertEquals(32, batchState.stall(StallType.MINER).orElseThrow().stock("BATCH"));
	}

	@Test
	void schemaFourRoundTripPreservesCountdownsWithoutDuplicateRestock() {
		setStock("BASIC", 0);
		this.service.run(this.state, 0);
		this.service.run(this.state, 40);
		var encoded = MarketState.CODEC.encodeStart(JsonOps.INSTANCE, this.state).getOrThrow();
		assertEquals(4, encoded.getAsJsonObject().get("schemaVersion").getAsInt());

		MarketState restored = MarketState.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow();
		RestockReport repeated = this.service.run(restored, 40);

		assertEquals(2, encoded.getAsJsonObject().getAsJsonArray("restocks").size());
		assertEquals(this.state.restocks(), restored.restocks());
		assertEquals(this.state.stalls(), restored.stalls());
		assertEquals(new RestockReport(0, 0, 0, 0), repeated);
		assertEquals(4, stock(restored, "BASIC"));
	}

	@Test
	void schemaThreeUpgradeKeepsInventoryAndStartsNewCountdowns() {
		var encoded = MarketState.CODEC.encodeStart(JsonOps.INSTANCE, this.state).getOrThrow()
			.getAsJsonObject();
		encoded.addProperty("schemaVersion", 3);
		encoded.remove("restocks");

		MarketState restored = MarketState.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow();
		assertTrue(restored.restocks().isEmpty());
		assertEquals(8, stock(restored, "BASIC"));
		RestockReport report = this.service.run(restored, 1000);

		assertEquals(new RestockReport(2, 0, 0, 0), report);
		assertEquals(1040, next(restored, "BASIC"));
		assertEquals(1060, next(restored, "RARE"));
		assertEquals(8, stock(restored, "BASIC"));
		assertEquals(128, restored.stall(StallType.DIAMOND_CRAFTER).orElseThrow().principal());
	}

	private void assertUnchangedValue(CoinLedgerSnapshot ledger) {
		assertEquals(ledger, this.state.ledgerSnapshot());
		assertEquals(128, principal());
	}

	private long principal() {
		return this.state.stall(StallType.DIAMOND_CRAFTER).orElseThrow().principal();
	}

	private long revision() {
		return this.state.stall(StallType.DIAMOND_CRAFTER).orElseThrow().revision();
	}

	private long stock(String productId) {
		return stock(this.state, productId);
	}

	private static long stock(MarketState state, String productId) {
		return state.stall(StallType.DIAMOND_CRAFTER).orElseThrow().stock(productId);
	}

	private long next(String productId) {
		return next(this.state, productId);
	}

	private static long next(MarketState state, String productId) {
		return state.restock(productId).orElseThrow().nextRestockGameTime();
	}

	private void setStock(String productId, long amount) {
		this.state.setStallStock(StallType.DIAMOND_CRAFTER, revision(), productId, amount);
	}

	private static ProductDefinition product(
		String id,
		int initialStock,
		int minimumStock,
		int maximumStock,
		RestockDefinition restock
	) {
		return new ProductDefinition(
			id, "minecraft", Identifier.fromNamespaceAndPath("minecraft", "bread"), id,
			StallType.DIAMOND_CRAFTER, "TEST", "GENERAL", id.hashCode(), null,
			initialStock, minimumStock, maximumStock, true, true, maximumStock,
			List.of(new PriceTier(0, maximumStock, 10)),
			List.of(new PriceTier(0, maximumStock, 2)), restock
		);
	}
}
