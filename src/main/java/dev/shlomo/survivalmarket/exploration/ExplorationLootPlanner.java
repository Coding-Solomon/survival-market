package dev.shlomo.survivalmarket.exploration;

import java.util.Objects;
import java.util.SplittableRandom;
import net.minecraft.core.BlockPos;

/** Deterministic, dimension-aware coin rolls for naturally generated loot containers. */
public final class ExplorationLootPlanner {
	public static final String UNDERTAKER_TABLE = "ganysnether:undertaker";
	private static final String OVERWORLD = "minecraft:overworld";
	private static final String NETHER = "minecraft:the_nether";
	private static final String END = "minecraft:the_end";
	private static final String TWILIGHT_FOREST = "twilightforest:twilight_forest";

	private ExplorationLootPlanner() {
	}

	public static LootPlan plan(
		String dimension,
		String tableId,
		BlockPos position,
		long worldSeed,
		long lootSeed,
		long pendingCoins
	) {
		Objects.requireNonNull(dimension, "dimension");
		Objects.requireNonNull(tableId, "tableId");
		Objects.requireNonNull(position, "position");
		if (pendingCoins < 0) {
			throw new IllegalArgumentException("Pending coins must not be negative");
		}
		Rules rules = rulesFor(dimension, tableId);
		String generationId = generationId(dimension, tableId, position);
		if (rules == null || pendingCoins == 0) {
			return new LootPlan(generationId, 0);
		}
		long seed = mix64(worldSeed ^ lootSeed ^ position.asLong()
			^ ((long) tableId.hashCode() << 32) ^ dimension.hashCode());
		SplittableRandom random = new SplittableRandom(seed);
		if (random.nextInt(1000) >= rules.chancePerMille()) {
			return new LootPlan(generationId, 0);
		}
		long rolled = random.nextInt(rules.minimumCoins(), rules.maximumCoins() + 1);
		return new LootPlan(generationId, Math.min(rolled, pendingCoins));
	}

	public static String generationId(String dimension, String tableId, BlockPos position) {
		return "exploration-loot:" + dimension + ":" + tableId + ":" + position.asLong();
	}

	private static Rules rulesFor(String dimension, String tableId) {
		if (NETHER.equals(dimension) && UNDERTAKER_TABLE.equals(tableId)) {
			return new Rules(300, 2, 5);
		}
		return switch (dimension) {
			case OVERWORLD -> new Rules(120, 1, 3);
			case NETHER -> new Rules(200, 2, 4);
			case END -> new Rules(320, 3, 6);
			case TWILIGHT_FOREST -> new Rules(100, 1, 2);
			default -> null;
		};
	}

	private static long mix64(long value) {
		value = (value ^ (value >>> 30)) * 0xbf58476d1ce4e5b9L;
		value = (value ^ (value >>> 27)) * 0x94d049bb133111ebL;
		return value ^ (value >>> 31);
	}

	private record Rules(int chancePerMille, int minimumCoins, int maximumCoins) {
	}

	public record LootPlan(String generationId, long amount) {
		public LootPlan {
			if (generationId == null || generationId.isBlank()) {
				throw new IllegalArgumentException("Generation ID must not be blank");
			}
			if (amount < 0) {
				throw new IllegalArgumentException("Loot amount must not be negative");
			}
		}
	}
}
