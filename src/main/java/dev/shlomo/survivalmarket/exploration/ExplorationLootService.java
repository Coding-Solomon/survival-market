package dev.shlomo.survivalmarket.exploration;

import dev.shlomo.survivalmarket.SurvivalMarketMod;
import dev.shlomo.survivalmarket.registry.ModItems;
import dev.shlomo.survivalmarket.storage.MarketState;
import dev.shlomo.survivalmarket.storage.MarketStateStore;
import dev.shlomo.survivalmarket.worldgen.GenerationKind;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootTable;

/** Adds budget-bounded coins before a natural container unpacks its original loot. */
public final class ExplorationLootService {
	private ExplorationLootService() {
	}

	public static InteractionResult onUseContainer(Player player, ServerLevel level, BlockPos position) {
		if (!(level.getBlockEntity(position) instanceof RandomizableContainer container)) {
			return InteractionResult.PASS;
		}
		ResourceKey<LootTable> lootTable = container.getLootTable();
		if (lootTable == null) {
			return InteractionResult.PASS;
		}
		try {
			MarketState state = MarketStateStore.get(level.getServer());
			if (!state.isInitialized()) {
				return InteractionResult.PASS;
			}
			String dimension = level.dimension().identifier().toString();
			String tableId = lootTable.identifier().toString();
			ExplorationLootPlanner.LootPlan plan = ExplorationLootPlanner.plan(
				dimension, tableId, position, level.getSeed(), container.getLootTableSeed(),
				state.ledgerSnapshot().pendingGeneration()
			);
			if (state.generation(plan.generationId()).isPresent()) {
				return InteractionResult.PASS;
			}

			// Unpack first: original loot may otherwise randomly overwrite the coin slot.
			container.unpackLootTable(player);
			int emptySlot = plan.amount() > 0 ? findEmptySlot(container) : -1;
			long issued = plan.amount() > 0 && emptySlot >= 0 ? plan.amount() : 0;
			if (!state.completeGeneration(
				plan.generationId(), GenerationKind.EXPLORATION_CHEST, issued, position
			)) {
				return InteractionResult.PASS;
			}
			if (issued > 0) {
				// Loot generation may insert into an Undertaker even though players cannot.
				container.setItem(emptySlot, new ItemStack(ModItems.COIN, (int) issued));
				container.setChanged();
				SurvivalMarketMod.LOGGER.info(
					"Exploration loot issued {} coin(s): dimension={}, table={}, position={}",
					issued, dimension, tableId, position
				);
			}
		} catch (RuntimeException exception) {
			SurvivalMarketMod.LOGGER.error(
				"Exploration coin roll skipped safely at {} in {}", position, level.dimension().identifier(), exception
			);
		}
		return InteractionResult.PASS;
	}

	private static int findEmptySlot(RandomizableContainer container) {
		for (int slot = 0; slot < container.getContainerSize(); slot++) {
			if (container.getItem(slot).isEmpty()) {
				return slot;
			}
		}
		return -1;
	}
}
