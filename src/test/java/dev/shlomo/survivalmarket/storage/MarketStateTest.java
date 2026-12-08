package dev.shlomo.survivalmarket.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import dev.shlomo.survivalmarket.coin.WorldBudgetPlan;
import dev.shlomo.survivalmarket.stall.StallType;
import dev.shlomo.survivalmarket.worldgen.GenerationKind;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

final class MarketStateTest {
	@Test
	void codecRoundTripPreservesFrozenWorldState() {
		MarketState original = initializedState();
		original.completeGeneration("startup-chest", GenerationKind.STARTUP_CHEST, 32, new BlockPos(4, 65, 0));
		original.completeGeneration("market-block:miner", GenerationKind.MARKET_BLOCK, 0, new BlockPos(-4, 65, 8));
		original.completeStallPrincipal("stall-principal:miner", StallType.MINER, 128, new BlockPos(-4, 65, 8));

		JsonElement encoded = MarketState.CODEC.encodeStart(JsonOps.INSTANCE, original).getOrThrow();
		MarketState restored = MarketState.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow();

		assertEquals(original.budget(), restored.budget());
		assertEquals(original.ledgerSnapshot(), restored.ledgerSnapshot());
		assertEquals(original.generations(), restored.generations());
		assertEquals(original.stallPrincipals(), restored.stallPrincipals());
		assertFalse(restored.completeGeneration(
			"startup-chest",
			GenerationKind.STARTUP_CHEST,
			32,
			new BlockPos(4, 65, 0)
		));
		assertEquals(original.ledgerSnapshot(), restored.ledgerSnapshot());
	}

	@Test
	void initializationAndCompletionAreOneShot() {
		MarketState state = initializedState();
		assertTrue(state.initializeIfAbsent(new WorldBudgetPlan(999, 999, 999)) == false);
		assertEquals(new WorldBudgetPlan(32, 256, 640), state.budget());
		assertTrue(state.completeStallPrincipal("stall-principal:miner", StallType.MINER, 128, BlockPos.ZERO));
		assertFalse(state.completeStallPrincipal("stall-principal:miner", StallType.MINER, 128, BlockPos.ZERO));
		assertFalse(state.completeStallPrincipal("stall-principal:miner-2", StallType.MINER, 128, BlockPos.ZERO));
		assertEquals(128, state.stallPrincipals().get(StallType.MINER));
		assertEquals(128, state.ledgerSnapshot().generatedTotal());
	}

	@Test
	void onlyLegacyChestsCanBeReversedIntoExplorationBudget() {
		MarketState state = initializedState();
		state.completeGeneration("startup-chest", GenerationKind.STARTUP_CHEST, 32, BlockPos.ZERO);
		state.completeGeneration("natural", GenerationKind.EXPLORATION_CHEST, 3, BlockPos.ZERO.east());

		assertTrue(state.reverseLegacyGeneration("startup-chest"));
		assertFalse(state.reverseLegacyGeneration("startup-chest"));
		assertFalse(state.reverseLegacyGeneration("natural"));
		assertEquals(3, state.ledgerSnapshot().generatedTotal());
		assertEquals(925, state.ledgerSnapshot().pendingGeneration());
	}

	@Test
	void damagedLedgerOrGenerationRecordsAreRejected() {
		MarketState state = initializedState();
		state.completeGeneration("startup-chest", GenerationKind.STARTUP_CHEST, 32, BlockPos.ZERO);
		JsonElement encoded = MarketState.CODEC.encodeStart(JsonOps.INSTANCE, state).getOrThrow();
		var object = encoded.getAsJsonObject();
		object.getAsJsonObject("ledger").addProperty("generatedTotal", 31);
		assertThrows(Exception.class, () -> MarketState.CODEC.parse(JsonOps.INSTANCE, object).getOrThrow());
	}

	private static MarketState initializedState() {
		MarketState state = new MarketState();
		assertTrue(state.initializeIfAbsent(new WorldBudgetPlan(32, 256, 640)));
		return state;
	}
}
