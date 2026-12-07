package dev.shlomo.survivalmarket.coin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** The fixed coin budget assigned when a world is created. */
public record WorldBudgetPlan(long startupChestCoins, long buriedCoins, long stallPrincipalCoins) {
	public static final WorldBudgetPlan ZERO = new WorldBudgetPlan(0, 0, 0);
	public static final Codec<WorldBudgetPlan> CODEC = RecordCodecBuilder.create(instance -> instance.group(
		Codec.LONG.fieldOf("startupChestCoins").forGetter(WorldBudgetPlan::startupChestCoins),
		Codec.LONG.fieldOf("buriedCoins").forGetter(WorldBudgetPlan::buriedCoins),
		Codec.LONG.fieldOf("stallPrincipalCoins").forGetter(WorldBudgetPlan::stallPrincipalCoins)
	).apply(instance, WorldBudgetPlan::new));

	public WorldBudgetPlan {
		requireNonNegative(startupChestCoins, "startupChestCoins");
		requireNonNegative(buriedCoins, "buriedCoins");
		requireNonNegative(stallPrincipalCoins, "stallPrincipalCoins");
		Math.addExact(startupChestCoins, Math.addExact(buriedCoins, stallPrincipalCoins));
	}

	public long totalCoins() {
		return Math.addExact(startupChestCoins, Math.addExact(buriedCoins, stallPrincipalCoins));
	}

	private static void requireNonNegative(long amount, String field) {
		if (amount < 0) {
			throw new IllegalArgumentException(field + " must not be negative");
		}
	}
}
