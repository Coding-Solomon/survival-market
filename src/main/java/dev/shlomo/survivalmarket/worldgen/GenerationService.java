package dev.shlomo.survivalmarket.worldgen;

import dev.shlomo.survivalmarket.coin.WorldBudgetPlan;
import dev.shlomo.survivalmarket.stall.StallType;
import dev.shlomo.survivalmarket.storage.MarketState;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import net.minecraft.core.BlockPos;

/** Executes each stable generation ID at most once, including all five principal grants. */
public final class GenerationService {
	public GenerationResult generate(
		MarketState state,
		WorldBudgetPlan configuredPlan,
		GenerationBackend backend,
		BlockPos spawn
	) {
		return generate(state, configuredPlan, backend, spawn, type -> Map.of());
	}

	public GenerationResult generate(
		MarketState state,
		WorldBudgetPlan configuredPlan,
		GenerationBackend backend,
		BlockPos spawn,
		Function<StallType, Map<String, Long>> initialStockProvider
	) {
		Objects.requireNonNull(state, "state");
		Objects.requireNonNull(initialStockProvider, "initialStockProvider");
		Objects.requireNonNull(configuredPlan, "configuredPlan");
		Objects.requireNonNull(backend, "backend");
		Objects.requireNonNull(spawn, "spawn");
		state.initializeIfAbsent(configuredPlan);
		WorldBudgetPlan budget = state.budget();
		Counters counters = new Counters();

		marketBlock(state, backend, counters, spawn, MarketLayout.TRADING_BOARD);
		List<MarketLayout.StallPlacement> stalls = MarketLayout.stalls();
		for (int index = 0; index < stalls.size(); index++) {
			MarketLayout.StallPlacement stall = stalls.get(index);
			BlockPos position = backend.surface(spawn.offset(stall.offset()));
			long principal = budget.stallPrincipalCoins() / stalls.size()
				+ (index < budget.stallPrincipalCoins() % stalls.size() ? 1 : 0);
			String generationId = MarketLayout.principalId(stall.type());
			if (state.generation(generationId).isPresent()) {
				counters.skipped++;
			} else {
				state.completeStallPrincipal(
					generationId, stall.type(), principal, position, initialStockProvider.apply(stall.type())
				);
				counters.completed++;
			}
		}
		WorldBudgetService.validate(state.budget(), state.ledgerSnapshot());
		return counters.result();
	}

	/** @return 1 when newly placed, 0 when already recorded, or -1 when blocked. */
	private static int marketBlock(
		MarketState state,
		GenerationBackend backend,
		Counters counters,
		BlockPos spawn,
		MarketLayout.BlockPlacement placement
	) {
		if (state.generation(placement.generationId()).isPresent()) {
			counters.skipped++;
			return 0;
		}
		BlockPos position = backend.surface(spawn.offset(placement.offset()));
		if (!backend.placeBlock(placement.generationId(), position, placement.blockId())) {
			counters.blocked++;
			return -1;
		}
		state.completeGeneration(placement.generationId(), GenerationKind.MARKET_BLOCK, 0, position);
		counters.completed++;
		return 1;
	}

	private static final class Counters {
		private int completed;
		private int skipped;
		private int blocked;

		private GenerationResult result() {
			return new GenerationResult(this.completed, this.skipped, this.blocked);
		}
	}
}
