package dev.shlomo.survivalmarket.worldgen;

import dev.shlomo.survivalmarket.coin.CoinLedgerSnapshot;
import dev.shlomo.survivalmarket.coin.WorldBudgetPlan;

public final class WorldBudgetService {
	private WorldBudgetService() {
	}

	public static void validate(WorldBudgetPlan plan, CoinLedgerSnapshot ledger) {
		long expected = plan.totalCoins();
		if (ledger.initialTotal() != expected) {
			throw new IllegalStateException("World ledger does not match its frozen budget");
		}
		if (ledger.pendingGeneration() + ledger.generatedTotal() != expected) {
			throw new IllegalStateException("World coin budget conservation failed");
		}
	}
}
