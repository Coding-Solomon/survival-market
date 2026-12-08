package dev.shlomo.survivalmarket.worldgen;

import dev.shlomo.survivalmarket.SurvivalMarketMod;
import dev.shlomo.survivalmarket.coin.ChangeReason;
import dev.shlomo.survivalmarket.coin.CoinService;
import dev.shlomo.survivalmarket.storage.MarketState;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

/** Recovers only untouched mod-placed legacy chests into the exploration budget. */
public final class LegacyChestMigration {
	private LegacyChestMigration() {
	}

	public static MigrationResult migrate(ServerLevel overworld, MarketState state) {
		CoinService coins = CoinService.survivalMarketCoins();
		int reclaimedChests = 0;
		long reclaimedCoins = 0;
		int retainedChests = 0;
		List<GenerationState> legacy = state.generations().values().stream()
			.filter(generation -> generation.kind() == GenerationKind.STARTUP_CHEST
				|| generation.kind() == GenerationKind.BURIED_CHEST)
			.toList();
		for (GenerationState generation : legacy) {
			if (!(overworld.getBlockEntity(generation.position()) instanceof ChestBlockEntity chest)
				|| generation.amount() <= 0
				|| coins.countInventory(chest) != generation.amount()) {
				retainedChests++;
				continue;
			}
			try {
				if (!coins.withdraw(chest, generation.amount(), ChangeReason.WORLD_GENERATION).success()) {
					retainedChests++;
					continue;
				}
				if (!state.reverseLegacyGeneration(generation.generationId())) {
					rollbackWithdrawal(coins, chest, state, generation);
					retainedChests++;
					continue;
				}
				if (chest.isEmpty()) {
					overworld.removeBlock(generation.position(), false);
				}
				reclaimedChests++;
				reclaimedCoins = Math.addExact(reclaimedCoins, generation.amount());
			} catch (RuntimeException exception) {
				try {
					rollbackWithdrawal(coins, chest, state, generation);
				} catch (RuntimeException rollbackException) {
					exception.addSuppressed(rollbackException);
				}
				SurvivalMarketMod.LOGGER.error(
					"Legacy chest migration retained {}", generation.generationId(), exception
				);
				retainedChests++;
			}
		}
		return new MigrationResult(reclaimedChests, reclaimedCoins, retainedChests);
	}

	private static void rollbackWithdrawal(
		CoinService coins,
		ChestBlockEntity chest,
		MarketState state,
		GenerationState generation
	) {
		if (state.generation(generation.generationId()).isEmpty()
			|| coins.countInventory(chest) != 0) {
			return;
		}
		boolean restored = coins.deposit(
			chest, generation.amount(), ChangeReason.TRANSACTION_ROLLBACK
		).success();
		if (!restored || coins.countInventory(chest) != generation.amount()) {
			throw new IllegalStateException(
				"Failed to restore legacy chest coins: " + generation.generationId()
			);
		}
	}

	public record MigrationResult(int reclaimedChests, long reclaimedCoins, int retainedChests) {
	}
}
