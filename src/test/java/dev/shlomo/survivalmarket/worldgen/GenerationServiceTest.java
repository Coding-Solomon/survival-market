package dev.shlomo.survivalmarket.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.JsonOps;
import dev.shlomo.survivalmarket.coin.WorldBudgetPlan;
import dev.shlomo.survivalmarket.stall.StallType;
import dev.shlomo.survivalmarket.storage.MarketState;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

final class GenerationServiceTest {
	private static final WorldBudgetPlan DEFAULT = new WorldBudgetPlan(32, 256, 640);
	private static final BlockPos SPAWN = new BlockPos(100, 64, -100);

	@Test
	void defaultGenerationLeaves288CoinsForNaturalExploration() {
		MarketState state = new MarketState();
		FakeBackend backend = new FakeBackend();

		GenerationResult result = new GenerationService().generate(state, DEFAULT, backend, SPAWN);

		assertEquals(new GenerationResult(6, 0, 0), result);
		assertEquals(6, state.generations().size());
		assertEquals(1, backend.blocks.size());
		assertTrue(backend.blocks.containsKey("market-block:trading-board"));
		assertEquals(640, state.stallPrincipals().values().stream().mapToLong(Long::longValue).sum());
		assertEquals(928, state.ledgerSnapshot().initialTotal());
		assertEquals(288, state.ledgerSnapshot().pendingGeneration());
		assertEquals(640, state.ledgerSnapshot().generatedTotal());
		assertEquals(640, state.ledgerSnapshot().currentSupply());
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
		var blocks = Map.copyOf(backend.blocks);

		GenerationResult second = service.generate(state, DEFAULT, backend, SPAWN);

		assertEquals(new GenerationResult(0, 6, 0), second);
		assertEquals(ledger, state.ledgerSnapshot());
		assertEquals(generations, state.generations());
		assertEquals(principals, state.stallPrincipals());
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

		assertEquals(new GenerationResult(0, 6, 0), repeated);
		assertEquals(0, state.stall(StallType.MINER).orElseThrow().stock("test_product"));
		assertEquals(1, state.stall(StallType.MINER).orElseThrow().revision());
		assertEquals(640, state.ledgerSnapshot().currentSupply());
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

		assertEquals(new GenerationResult(0, 6, 0), result);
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

		assertEquals(new GenerationResult(0, 6, 0), result);
		assertEquals(DEFAULT, state.budget());
		assertEquals(640, state.ledgerSnapshot().generatedTotal());
		assertEquals(288, state.ledgerSnapshot().pendingGeneration());
		assertEquals(640, state.stallPrincipals().values().stream().mapToLong(Long::longValue).sum());
	}

	private static final class FakeBackend implements GenerationBackend {
		private final Map<String, Identifier> blocks = new HashMap<>();

		@Override
		public BlockPos surface(BlockPos position) {
			return position.atY(80);
		}

		@Override
		public boolean placeBlock(String generationId, BlockPos position, Identifier blockId) {
			this.blocks.putIfAbsent(generationId, blockId);
			return true;
		}
	}
}
