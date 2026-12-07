package dev.shlomo.survivalmarket.stall;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.shlomo.survivalmarket.coin.WorldBudgetPlan;
import dev.shlomo.survivalmarket.storage.MarketState;
import dev.shlomo.survivalmarket.worldgen.GenerationBackend;
import dev.shlomo.survivalmarket.worldgen.GenerationService;
import dev.shlomo.survivalmarket.worldgen.MarketLayout;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

final class StallRepositoryTest {
	@Test
	void everyGeneratedStallHasStableIdPrincipalAndEmptyInventory() {
		MarketState state = generatedState();
		StallRepository repository = new StallRepository(state);
		for (StallType type : StallType.values()) {
			StallState stall = repository.require(type);
			assertEquals(MarketLayout.stall(type).id(), stall.stallId());
			assertEquals(128, stall.principal());
			assertEquals(0, stall.revision());
			assertTrue(stall.inventory().isEmpty());
			assertEquals(stall, repository.find(stall.stallId()).orElseThrow());
		}
		assertTrue(repository.find("unknown").isEmpty());
	}

	@Test
	void stockUpdateUsesProductIdAndDoesNotChangePrincipalOrLedger() {
		MarketState state = generatedState();
		StallRepository repository = new StallRepository(state);
		var ledger = state.ledgerSnapshot();

		StallState updated = repository.setStock(StallType.MINER, 0, "minecraft_bread", 12);

		assertEquals(12, updated.stock("minecraft_bread"));
		assertEquals(1, updated.revision());
		assertEquals(128, updated.principal());
		assertEquals(ledger, state.ledgerSnapshot());
		assertEquals(128, state.stallPrincipals().get(StallType.MINER));
	}

	@Test
	void staleRevisionCannotOverwriteNewerInventory() {
		MarketState state = generatedState();
		StallRepository repository = new StallRepository(state);
		repository.setStock(StallType.MINER, 0, "minecraft_bread", 12);

		assertThrows(
			RevisionConflictException.class,
			() -> repository.setStock(StallType.MINER, 0, "minecraft_bread", 99)
		);
		assertEquals(12, repository.require(StallType.MINER).stock("minecraft_bread"));
		assertEquals(1, repository.require(StallType.MINER).revision());
	}

	@Test
	void zeroStockRemovesEntryAndNoOpDoesNotAdvanceRevision() {
		MarketState state = generatedState();
		StallRepository repository = new StallRepository(state);
		repository.setStock(StallType.MINER, 0, "minecraft_bread", 12);
		StallState cleared = repository.setStock(StallType.MINER, 1, "minecraft_bread", 0);
		StallState repeated = repository.setStock(StallType.MINER, 2, "minecraft_bread", 0);

		assertFalse(cleared.inventory().containsKey("minecraft_bread"));
		assertEquals(2, cleared.revision());
		assertEquals(cleared, repeated);
		assertThrows(IllegalArgumentException.class, () -> repository.setStock(StallType.MINER, 2, "minecraft_bread", -1));
	}

	@Test
	void inventorySurvivesSaveReloadAndRepositoryRecreation() {
		MarketState original = generatedState();
		StallRepository repository = new StallRepository(original);
		repository.setStock(StallType.MINER, 0, "minecraft_bread", 12);
		repository.setStock(StallType.PASTURE, 0, "ganyssurface_tea_leaves", 31);
		var encoded = MarketState.CODEC.encodeStart(JsonOps.INSTANCE, original).getOrThrow();

		MarketState restored = MarketState.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow();
		StallRepository recreated = new StallRepository(restored);

		assertEquals(original.stalls(), restored.stalls());
		assertEquals(12, recreated.require(StallType.MINER).stock("minecraft_bread"));
		assertEquals(31, recreated.require(StallType.PASTURE).stock("ganyssurface_tea_leaves"));
		assertEquals(original.ledgerSnapshot(), restored.ledgerSnapshot());
		assertEquals(original.stallPrincipals(), restored.stallPrincipals());
	}

	@Test
	void legacySchemaOneRestoresPrincipalWithoutInventingStock() {
		MarketState current = generatedState();
		JsonObject encoded = MarketState.CODEC.encodeStart(JsonOps.INSTANCE, current)
			.getOrThrow().getAsJsonObject();
		JsonArray legacyPrincipals = new JsonArray();
		for (StallState stall : current.stalls().values()) {
			JsonObject principal = new JsonObject();
			principal.addProperty("type", stall.type().name());
			principal.addProperty("amount", stall.principal());
			legacyPrincipals.add(principal);
		}
		encoded.addProperty("schemaVersion", 1);
		encoded.add("stallPrincipals", legacyPrincipals);
		encoded.remove("stalls");

		MarketState restored = MarketState.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow();

		assertEquals(current.stallPrincipals(), restored.stallPrincipals());
		assertEquals(current.ledgerSnapshot(), restored.ledgerSnapshot());
		for (StallState stall : restored.stalls().values()) {
			assertTrue(stall.inventory().isEmpty());
			assertEquals(0, stall.revision());
		}
	}

	@Test
	void schemaTwoRestoresInventoryWithAnEmptyTradeLog() {
		MarketState current = generatedState();
		new StallRepository(current).setStock(StallType.MINER, 0, "minecraft_bread", 12);
		JsonObject encoded = MarketState.CODEC.encodeStart(JsonOps.INSTANCE, current)
			.getOrThrow().getAsJsonObject();
		encoded.addProperty("schemaVersion", 2);
		encoded.remove("tradeLog");

		MarketState restored = MarketState.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow();

		assertEquals(current.stalls(), restored.stalls());
		assertEquals(current.ledgerSnapshot(), restored.ledgerSnapshot());
		assertTrue(restored.tradeLog().isEmpty());
	}

	@Test
	void repeatedBlockAccessAndGenerationNeverDuplicatePrincipalOrResetStock() {
		MarketState state = generatedState();
		StallRepository repository = new StallRepository(state);
		repository.setStock(StallType.MINER, 0, "minecraft_bread", 12);
		var ledger = state.ledgerSnapshot();
		var principals = state.stallPrincipals();
		var inventory = repository.require(StallType.MINER).inventory();
		long revision = repository.require(StallType.MINER).revision();

		new GenerationService().generate(state, new WorldBudgetPlan(32, 256, 640), new FakeBackend(), BlockPos.ZERO);
		assertEquals(repository.require(StallType.MINER), new StallRepository(state).require(StallType.MINER));
		assertFalse(state.completeStallPrincipal(
			MarketLayout.principalId(StallType.MINER),
			StallType.MINER,
			128,
			BlockPos.ZERO
		));

		assertEquals(ledger, state.ledgerSnapshot());
		assertEquals(principals, state.stallPrincipals());
		assertEquals(inventory, repository.require(StallType.MINER).inventory());
		assertEquals(revision, repository.require(StallType.MINER).revision());
	}

	private static MarketState generatedState() {
		MarketState state = new MarketState();
		new GenerationService().generate(state, new WorldBudgetPlan(32, 256, 640), new FakeBackend(), BlockPos.ZERO);
		return state;
	}

	private static final class FakeBackend implements GenerationBackend {
		private final Map<String, Long> chests = new HashMap<>();

		@Override
		public BlockPos surface(BlockPos position) {
			return position.atY(80);
		}

		@Override
		public boolean placeCoinChest(String generationId, BlockPos position, long amount) {
			this.chests.putIfAbsent(generationId, amount);
			return true;
		}

		@Override
		public boolean placeBlock(String generationId, BlockPos position, Identifier blockId) {
			return true;
		}
	}
}
