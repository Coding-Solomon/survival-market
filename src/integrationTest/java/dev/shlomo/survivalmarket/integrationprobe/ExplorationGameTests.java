package dev.shlomo.survivalmarket.integrationprobe;

import dev.shlomo.survivalmarket.SurvivalMarketMod;
import dev.shlomo.survivalmarket.exploration.ExplorationLootPlanner;
import dev.shlomo.survivalmarket.exploration.ExplorationLootService;
import dev.shlomo.survivalmarket.registry.ModItems;
import dev.shlomo.survivalmarket.storage.MarketState;
import dev.shlomo.survivalmarket.storage.MarketStateStore;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.LootTable;

/** Real ServerLevel checks for natural chest and Gany's Nether Undertaker loot. */
public final class ExplorationGameTests {
	public ExplorationGameTests() {
	}

	@GameTest(maxTicks = 100)
	public void naturalOverworldChestIssuesOnlyOnce(GameTestHelper helper) {
		BlockPos relative = new BlockPos(1, 1, 1);
		helper.setBlock(relative, Blocks.CHEST);
		BlockPos absolute = helper.absolutePos(relative);
		RandomizableContainer chest = (RandomizableContainer) helper.getLevel().getBlockEntity(absolute);
		ResourceKey<LootTable> table = lootTable("minecraft:chests/simple_dungeon");
		String dimension = "minecraft:overworld";
		long lootSeed = positiveSeed(helper.getLevel(), dimension, table.identifier().toString(), absolute);
		chest.setLootTable(table, lootSeed);
		var expected = ExplorationLootPlanner.plan(
			dimension, table.identifier().toString(), absolute,
			helper.getLevel().getSeed(), lootSeed, 288
		);
		MarketState state = MarketStateStore.get(helper.getLevel().getServer());
		var before = state.ledgerSnapshot();
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		if (state.generation(expected.generationId()).isPresent()) {
			ExplorationLootService.onUseContainer(player, helper.getLevel(), absolute);
			helper.assertValueEqual(0L, countCoins(chest), "Previously rolled chest issued coins again");
			helper.assertValueEqual(before, state.ledgerSnapshot(), "Previously rolled chest changed the ledger");
			SurvivalMarketMod.LOGGER.info("Natural overworld chest cross-process duplicate prevention passed");
			helper.succeed();
			return;
		}

		ExplorationLootService.onUseContainer(player, helper.getLevel(), absolute);

		long actualCoins = countCoins(chest);
		SurvivalMarketMod.LOGGER.info(
			"Chest probe diagnostics: expected={}, actual={}, dimension={}, lootSeed={}, before={}, after={}",
			expected.amount(), actualCoins, helper.getLevel().dimension().identifier(), lootSeed, before,
			state.ledgerSnapshot()
		);
		helper.assertValueEqual(expected.amount(), actualCoins, "Natural chest coin roll");
		helper.assertTrue(chest.getLootTable() == null, "Natural chest loot table was not unpacked");
		helper.assertValueEqual(before.generatedTotal() + expected.amount(),
			state.ledgerSnapshot().generatedTotal(), "Generated ledger after chest opening");
		helper.assertValueEqual(before.pendingGeneration() - expected.amount(),
			state.ledgerSnapshot().pendingGeneration(), "Pending ledger after chest opening");
		var after = state.ledgerSnapshot();
		long coins = countCoins(chest);
		ExplorationLootService.onUseContainer(player, helper.getLevel(), absolute);
		helper.assertValueEqual(after, state.ledgerSnapshot(), "Repeated opening changed the ledger");
		helper.assertValueEqual(coins, countCoins(chest), "Repeated opening duplicated coins");
		SurvivalMarketMod.LOGGER.info("Natural overworld chest loot passed: coins={}", expected.amount());
		helper.succeed();
	}

	@GameTest(maxTicks = 100)
	public void naturalEndCityChestIssuesBudgetedCoins(GameTestHelper helper) {
		ServerLevel end = helper.getLevel().getServer().getLevel(net.minecraft.world.level.Level.END);
		helper.assertTrue(end != null, "End dimension is unavailable");
		BlockPos origin = helper.absolutePos(new BlockPos(1, 1, 5));
		BlockPos absolute = new BlockPos(origin.getX(), 80, origin.getZ());
		end.getChunkAt(absolute);
		end.setBlock(absolute, Blocks.CHEST.defaultBlockState(), 3);
		RandomizableContainer chest = (RandomizableContainer) end.getBlockEntity(absolute);
		ResourceKey<LootTable> table = lootTable("minecraft:chests/end_city_treasure");
		String dimension = "minecraft:the_end";
		long lootSeed = positiveSeed(end, dimension, table.identifier().toString(), absolute);
		chest.setLootTable(table, lootSeed);
		var expected = ExplorationLootPlanner.plan(
			dimension, table.identifier().toString(), absolute, end.getSeed(), lootSeed, 288
		);
		MarketState state = MarketStateStore.get(end.getServer());
		var before = state.ledgerSnapshot();
		ServerPlayer player = helper.makeMockServerPlayerInLevel();

		ExplorationLootService.onUseContainer(player, end, absolute);

		helper.assertValueEqual(expected.amount(), countCoins(chest), "End city chest coin roll");
		helper.assertTrue(chest.getLootTable() == null, "End city loot table was not unpacked");
		helper.assertValueEqual(before.generatedTotal() + expected.amount(),
			state.ledgerSnapshot().generatedTotal(), "End city ledger issuance");
		SurvivalMarketMod.LOGGER.info("Natural End city chest loot passed: coins={}", expected.amount());
		helper.succeed();
	}

	@GameTest(maxTicks = 100)
	public void naturalUndertakerHasCoinsButDeathChestDoesNot(GameTestHelper helper) {
		Block undertaker = BuiltInRegistries.BLOCK.getOptional(
			Identifier.fromNamespaceAndPath("ganysnether", "undertaker")
		).orElseThrow(() -> new AssertionError("Gany's Nether Undertaker is not installed"));
		ServerLevel nether = helper.getLevel().getServer().getLevel(net.minecraft.world.level.Level.NETHER);
		helper.assertTrue(nether != null, "Nether dimension is unavailable");
		BlockPos relative = new BlockPos(3, 1, 1);
		BlockPos testOrigin = helper.absolutePos(relative);
		BlockPos absolute = new BlockPos(testOrigin.getX(), 70, testOrigin.getZ());
		nether.getChunkAt(absolute);
		nether.setBlock(absolute, undertaker.defaultBlockState(), 3);
		RandomizableContainer container = (RandomizableContainer) nether.getBlockEntity(absolute);
		ResourceKey<LootTable> table = lootTable(ExplorationLootPlanner.UNDERTAKER_TABLE);
		String dimension = "minecraft:the_nether";
		long lootSeed = positiveSeed(nether, dimension, table.identifier().toString(), absolute);
		container.setLootTable(table, lootSeed);
		var expected = ExplorationLootPlanner.plan(
			dimension, table.identifier().toString(), absolute,
			nether.getSeed(), lootSeed, 288
		);
		MarketState state = MarketStateStore.get(helper.getLevel().getServer());
		var before = state.ledgerSnapshot();
		ServerPlayer player = helper.makeMockServerPlayerInLevel();

		ExplorationLootService.onUseContainer(player, nether, absolute);

		helper.assertValueEqual(expected.amount(), countCoins(container), "Natural Undertaker coin roll");
		helper.assertTrue(container.getLootTable() == null, "Undertaker natural loot was not unpacked");
		helper.assertValueEqual(before.generatedTotal() + expected.amount(),
			state.ledgerSnapshot().generatedTotal(), "Undertaker ledger issuance");

		BlockPos graveAbsolute = absolute.east(2);
		nether.setBlock(graveAbsolute, undertaker.defaultBlockState(), 3);
		RandomizableContainer grave = (RandomizableContainer) nether.getBlockEntity(graveAbsolute);
		grave.setItem(0, new ItemStack(net.minecraft.world.item.Items.DIAMOND));
		var graveLedger = state.ledgerSnapshot();
		ExplorationLootService.onUseContainer(player, nether, graveAbsolute);
		helper.assertValueEqual(0L, countCoins(grave), "Death Undertaker must never grant coins");
		helper.assertValueEqual(graveLedger, state.ledgerSnapshot(), "Death Undertaker changed the ledger");
		helper.assertTrue(grave.getItem(0).is(net.minecraft.world.item.Items.DIAMOND), "Death inventory was modified");
		SurvivalMarketMod.LOGGER.info("Natural Undertaker loot passed: coins={}", expected.amount());
		helper.succeed();
	}

	private static long positiveSeed(ServerLevel level, String dimension, String table, BlockPos position) {
		for (long seed = 0; seed < 100; seed++) {
			if (ExplorationLootPlanner.plan(dimension, table, position, level.getSeed(), seed, 288).amount() > 0) {
				return seed;
			}
		}
		throw new AssertionError("No deterministic positive loot seed found");
	}

	private static ResourceKey<LootTable> lootTable(String id) {
		return ResourceKey.create(Registries.LOOT_TABLE, Identifier.parse(id));
	}

	private static long countCoins(RandomizableContainer container) {
		long count = 0;
		for (int slot = 0; slot < container.getContainerSize(); slot++) {
			ItemStack stack = container.getItem(slot);
			if (stack.is(ModItems.COIN)) {
				count += stack.getCount();
			}
		}
		return count;
	}
}
