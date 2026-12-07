package dev.shlomo.survivalmarket.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.JsonOps;
import dev.shlomo.survivalmarket.coin.WorldBudgetPlan;
import dev.shlomo.survivalmarket.stall.StallType;
import dev.shlomo.survivalmarket.storage.MarketState;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

final class GenerationServiceTest {
	private static final WorldBudgetPlan DEFAULT = new WorldBudgetPlan(32, 256, 640);
	private static final BlockPos SPAWN = new BlockPos(100, 64, -100);

	@Test
	void defaultGenerationConservesAll928Coins() {
		MarketState state = new MarketState();
		FakeBackend backend = new FakeBackend();

		GenerationResult result = new GenerationService().generate(state, DEFAULT, backend, SPAWN);

		assertEquals(new GenerationResult(15, 0, 0), result);
		assertEquals(15, state.generations().size());
		assertEquals(9, backend.chests.size());
		assertEquals(288, backend.chests.values().stream().mapToLong(Long::longValue).sum());
		assertEquals(1, backend.blocks.size());
		assertTrue(backend.blocks.containsKey("market-block:trading-board"));
		assertEquals(640, state.stallPrincipals().values().stream().mapToLong(Long::longValue).sum());
		assertEquals(928, state.ledgerSnapshot().initialTotal());
		assertEquals(0, state.ledgerSnapshot().pendingGeneration());
		assertEquals(928, state.ledgerSnapshot().generatedTotal());
		assertEquals(928, state.ledgerSnapshot().currentSupply());
		for (StallType type : StallType.values()) {
			assertEquals(128, state.stallPrincipals().get(type));
		}
	}

	@Test
	void repeatedGenerationCannotAddCoinsOrPrincipal() {
		MarketState state = new MarketState();
		FakeBackend backend = new FakeBackend();
		GenerationService service = new GenerationService();
		service.generate(state, DEFAULT, backend, SPAWN);
		var ledger = state.ledgerSnapshot();
		var generations = state.generations();
		var principals = state.stallPrincipals();
		var chests = Map.copyOf(backend.chests);
		var blocks = Map.copyOf(backend.blocks);

		GenerationResult second = service.generate(state, DEFAULT, backend, SPAWN);

		assertEquals(new GenerationResult(0, 15, 0), second);
		assertEquals(ledger, state.ledgerSnapshot());
		assertEquals(generations, state.generations());
		assertEquals(principals, state.stallPrincipals());
		assertEquals(chests, backend.chests);
		assertEquals(blocks, backend.blocks);
	}

	@Test
	void initialStockIsWrittenOnceAndNeverResetByLaterGeneration() {
		MarketState state = new MarketState();
		FakeBackend backend = new FakeBackend();
		GenerationService service = new GenerationService();

		service.generate(state, DEFAULT, backend, SPAWN,
			type -> type == StallType.MINER ? Map.of("test_product", 12L) : Map.of());
		assertEquals(12, state.stall(StallType.MINER).orElseThrow().stock("test_product"));
		assertEquals(0, state.stall(StallType.MINER).orElseThrow().revision());
		state.setStallStock(StallType.MINER, 0, "test_product", 0);

		GenerationResult repeated = service.generate(state, DEFAULT, backend, SPAWN,
			type -> type == StallType.MINER ? Map.of("test_product", 99L) : Map.of());

		assertEquals(new GenerationResult(0, 15, 0), repeated);
		assertEquals(0, state.stall(StallType.MINER).orElseThrow().stock("test_product"));
		assertEquals(1, state.stall(StallType.MINER).orElseThrow().revision());
		assertEquals(928, state.ledgerSnapshot().currentSupply());
	}

	@Test
	void blockedChestDoesNotTouchLedgerAndCanRetry() {
		MarketState state = new MarketState();
		FakeBackend backend = new FakeBackend();
		backend.blocked.add("startup-chest");
		GenerationService service = new GenerationService();

		GenerationResult blocked = service.generate(state, DEFAULT, backend, SPAWN);
		assertEquals(new GenerationResult(14, 0, 1), blocked);
		assertEquals(896, state.ledgerSnapshot().generatedTotal());
		assertEquals(32, state.ledgerSnapshot().pendingGeneration());
		assertTrue(state.generation("startup-chest").isEmpty());

		backend.blocked.remove("startup-chest");
		GenerationResult retry = service.generate(state, DEFAULT, backend, SPAWN);
		assertEquals(new GenerationResult(1, 14, 0), retry);
		assertEquals(928, state.ledgerSnapshot().generatedTotal());
		assertEquals(0, state.ledgerSnapshot().pendingGeneration());
	}

	@Test
	void remaindersGoToFirstBuriedChestsWithoutZeroGrants() {
		List<BuriedCoinPlanner.BuriedCoin> plan = BuriedCoinPlanner.plan(10);
		assertEquals(8, plan.size());
		assertEquals(List.of(2L, 2L, 1L, 1L, 1L, 1L, 1L, 1L), plan.stream().map(BuriedCoinPlanner.BuriedCoin::amount).toList());
		assertEquals(10, plan.stream().mapToLong(BuriedCoinPlanner.BuriedCoin::amount).sum());
		assertTrue(BuriedCoinPlanner.plan(0).isEmpty());
		assertEquals(1, BuriedCoinPlanner.plan(1).size());
	}

	@Test
	void saveAndReloadStillSkipsEveryCompletedOperation() {
		MarketState original = new MarketState();
		FakeBackend backend = new FakeBackend();
		GenerationService service = new GenerationService();
		service.generate(original, DEFAULT, backend, SPAWN);
		var encoded = MarketState.CODEC.encodeStart(JsonOps.INSTANCE, original).getOrThrow();
		MarketState restored = MarketState.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow();
		var ledger = restored.ledgerSnapshot();

		GenerationResult result = service.generate(restored, DEFAULT, backend, SPAWN);

		assertEquals(new GenerationResult(0, 15, 0), result);
		assertEquals(ledger, restored.ledgerSnapshot());
		assertEquals(original.generations(), restored.generations());
		assertEquals(original.stallPrincipals(), restored.stallPrincipals());
	}

	@Test
	void existingWorldIgnoresChangedConfiguration() {
		MarketState state = new MarketState();
		FakeBackend backend = new FakeBackend();
		GenerationService service = new GenerationService();
		service.generate(state, DEFAULT, backend, SPAWN);

		GenerationResult result = service.generate(
			state,
			new WorldBudgetPlan(1, 2, 3),
			backend,
			SPAWN.offset(1000, 0, 1000)
		);

		assertEquals(new GenerationResult(0, 15, 0), result);
		assertEquals(DEFAULT, state.budget());
		assertEquals(928, state.ledgerSnapshot().generatedTotal());
		assertEquals(640, state.stallPrincipals().values().stream().mapToLong(Long::longValue).sum());
	}

	private static final class FakeBackend implements GenerationBackend {
		private final Map<String, Long> chests = new HashMap<>();
		private final Map<String, Identifier> blocks = new HashMap<>();
		private final Set<String> blocked = new HashSet<>();

		@Override
		public BlockPos surface(BlockPos position) {
			return position.atY(80);
		}

		@Override
		public boolean placeCoinChest(String generationId, BlockPos position, long amount) {
			if (this.blocked.contains(generationId)) {
				return false;
			}
			this.chests.putIfAbsent(generationId, amount);
			return true;
		}

		@Override
		public boolean placeBlock(String generationId, BlockPos position, Identifier blockId) {
			if (this.blocked.contains(generationId)) {
				return false;
			}
			this.blocks.putIfAbsent(generationId, blockId);
			return true;
		}
	}
}
