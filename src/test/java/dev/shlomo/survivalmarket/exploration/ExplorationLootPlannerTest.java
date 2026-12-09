package dev.shlomo.survivalmarket.exploration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

final class ExplorationLootPlannerTest {
	private static final BlockPos POSITION = new BlockPos(120, 64, -80);

	@Test
	void rollsAreDeterministicAndBoundedByDimension() {
		boolean foundEmpty = false;
		boolean foundCoins = false;
		for (long seed = 0; seed < 100; seed++) {
			var first = ExplorationLootPlanner.plan(
				"minecraft:overworld", "minecraft:chests/simple_dungeon", POSITION, 99, seed, 288
			);
			var repeated = ExplorationLootPlanner.plan(
				"minecraft:overworld", "minecraft:chests/simple_dungeon", POSITION, 99, seed, 288
			);
			assertEquals(first, repeated);
			assertTrue(first.amount() >= 0 && first.amount() <= 3);
			foundEmpty |= first.amount() == 0;
			foundCoins |= first.amount() > 0;
		}
		assertTrue(foundEmpty);
		assertTrue(foundCoins);
	}

	@Test
	void netherEndAndUndertakerUseTheirOwnRewardRanges() {
		assertEventuallyAmountInRange("minecraft:the_nether", "minecraft:chests/nether_bridge", 2, 4);
		assertEventuallyAmountInRange("minecraft:the_end", "minecraft:chests/end_city_treasure", 3, 6);
		assertEventuallyAmountInRange("minecraft:the_nether", ExplorationLootPlanner.UNDERTAKER_TABLE, 2, 5);
		assertEventuallyAmountInRange(
			"twilightforest:twilight_forest", "twilightforest:chests/hill_1", 1, 2
		);
	}

	@Test
	void unsupportedDimensionsAndExhaustedBudgetsNeverIssueCoins() {
		assertEquals(0, ExplorationLootPlanner.plan(
			"example:unsupported_dimension", "minecraft:chests/simple_dungeon", POSITION, 1, 2, 288
		).amount());
		assertEquals(0, ExplorationLootPlanner.plan(
			"minecraft:overworld", "minecraft:chests/simple_dungeon", POSITION, 1, 2, 0
		).amount());
	}

	@Test
	void lastCoinsAreNeverOverdrawnAndGenerationIdsAreLocationSpecific() {
		var plan = positivePlan();
		var capped = ExplorationLootPlanner.plan(
			"minecraft:overworld", "minecraft:chests/simple_dungeon", POSITION, 99, plan.lootSeed(), 1
		);
		assertEquals(1, capped.amount());
		assertNotEquals(
			plan.plan().generationId(),
			ExplorationLootPlanner.generationId(
				"minecraft:overworld", "minecraft:chests/simple_dungeon", POSITION.east()
			)
		);
	}

	private static void assertEventuallyAmountInRange(String dimension, String table, int minimum, int maximum) {
		for (long seed = 0; seed < 100; seed++) {
			long amount = ExplorationLootPlanner.plan(dimension, table, POSITION, 7, seed, 288).amount();
			if (amount > 0) {
				assertTrue(amount >= minimum && amount <= maximum);
				return;
			}
		}
		throw new AssertionError("No positive roll found for " + dimension + " / " + table);
	}

	private static SeededPlan positivePlan() {
		for (long seed = 0; seed < 100; seed++) {
			var plan = ExplorationLootPlanner.plan(
				"minecraft:overworld", "minecraft:chests/simple_dungeon", POSITION, 99, seed, 288
			);
			if (plan.amount() > 0) {
				return new SeededPlan(seed, plan);
			}
		}
		throw new AssertionError("No positive overworld roll found");
	}

	private record SeededPlan(long lootSeed, ExplorationLootPlanner.LootPlan plan) {
	}
}
