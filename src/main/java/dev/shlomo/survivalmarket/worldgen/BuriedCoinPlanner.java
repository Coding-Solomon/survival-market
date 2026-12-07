package dev.shlomo.survivalmarket.worldgen;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;

public final class BuriedCoinPlanner {
	private static final List<BlockPos> OFFSETS = List.of(
		new BlockPos(-16, -4, -12),
		new BlockPos(-8, -6, 16),
		new BlockPos(12, -5, -15),
		new BlockPos(18, -7, 10),
		new BlockPos(-20, -8, 4),
		new BlockPos(6, -4, 20),
		new BlockPos(22, -6, -4),
		new BlockPos(-4, -7, -22)
	);

	private BuriedCoinPlanner() {
	}

	public static List<BuriedCoin> plan(long totalCoins) {
		if (totalCoins < 0) {
			throw new IllegalArgumentException("Buried coin budget must not be negative");
		}
		int count = (int) Math.min(OFFSETS.size(), totalCoins);
		if (count == 0) {
			return List.of();
		}
		long baseAmount = totalCoins / count;
		long remainder = totalCoins % count;
		List<BuriedCoin> result = new ArrayList<>(count);
		for (int index = 0; index < count; index++) {
			result.add(new BuriedCoin(
				"buried-coin-%02d".formatted(index),
				baseAmount + (index < remainder ? 1 : 0),
				OFFSETS.get(index)
			));
		}
		return List.copyOf(result);
	}

	public record BuriedCoin(String generationId, long amount, BlockPos offset) {
	}
}
