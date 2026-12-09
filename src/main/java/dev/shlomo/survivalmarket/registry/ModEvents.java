package dev.shlomo.survivalmarket.registry;

import dev.shlomo.survivalmarket.MarketRuntime;
import dev.shlomo.survivalmarket.SurvivalMarketMod;
import dev.shlomo.survivalmarket.config.MarketGenerationConfig;
import dev.shlomo.survivalmarket.exploration.ExplorationLootService;
import dev.shlomo.survivalmarket.gui.MarketCommands;
import dev.shlomo.survivalmarket.storage.MarketState;
import dev.shlomo.survivalmarket.storage.MarketStateStore;
import dev.shlomo.survivalmarket.worldgen.GenerationResult;
import dev.shlomo.survivalmarket.worldgen.LegacyChestMigration;
import dev.shlomo.survivalmarket.worldgen.GenerationService;
import dev.shlomo.survivalmarket.worldgen.MinecraftGenerationBackend;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.resources.CloseableResourceManager;

public final class ModEvents {
	private ModEvents() {
	}

	public static void initialize() {
		MarketCommands.initialize();
		ServerLifecycleEvents.SERVER_STARTED.register(ModEvents::onServerStarted);
		ServerLifecycleEvents.END_DATA_PACK_RELOAD.register(ModEvents::onDataPackReloaded);
		ServerTickEvents.END_SERVER_TICK.register(ModEvents::onServerTick);
		UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
			if (world instanceof ServerLevel level) {
				return ExplorationLootService.onUseContainer(player, level, hitResult.getBlockPos());
			}
			return net.minecraft.world.InteractionResult.PASS;
		});
	}

	private static void onServerStarted(MinecraftServer server) {
		MarketRuntime.verifyIntegrationCatalog();
		try {
			MarketGenerationConfig config = MarketGenerationConfig.load(
				FabricLoader.getInstance().getConfigDir().resolve(MarketGenerationConfig.FILE_NAME)
			);
			ServerLevel overworld = server.overworld();
			MarketState state = MarketStateStore.get(server);
			boolean existingWorld = state.isInitialized();
			LegacyChestMigration.MigrationResult migration = LegacyChestMigration.migrate(overworld, state);
			if (migration.reclaimedChests() > 0 || migration.retainedChests() > 0) {
				SurvivalMarketMod.LOGGER.info(
					"Legacy coin chest migration: reclaimedChests={}, reclaimedCoins={}, retainedChests={}",
					migration.reclaimedChests(), migration.reclaimedCoins(), migration.retainedChests()
				);
			}
			GenerationResult result = new GenerationService().generate(
				state,
				config.toBudgetPlan(),
				new MinecraftGenerationBackend(overworld),
				overworld.getRespawnData().pos(),
				type -> MarketRuntime.initialStocks(type, existingWorld)
			);
			SurvivalMarketMod.LOGGER.info(
				"World market generation: completed={}, skipped={}, blocked={}, generatedCoins={}, pendingCoins={}",
				result.completed(),
				result.skipped(),
				result.blocked(),
				state.ledgerSnapshot().generatedTotal(),
				state.ledgerSnapshot().pendingGeneration()
			);
		} catch (Exception exception) {
			SurvivalMarketMod.LOGGER.error(
				"World market generation stopped safely; no compensating coins were issued",
				exception
			);
		}
		runRestock(server, true);
	}

	private static void onDataPackReloaded(
		MinecraftServer server,
		CloseableResourceManager resourceManager,
		boolean success
	) {
		MarketRuntime.closeOpenMenus(server);
		if (success) {
			MarketRuntime.verifyIntegrationCatalog();
			runRestock(server, true);
		}
	}

	private static void onServerTick(MinecraftServer server) {
		if (server.overworld().getGameTime() % 20 != 0) {
			return;
		}
		runRestock(server, false);
	}

	private static void runRestock(MinecraftServer server, boolean logScheduled) {
		try {
			var report = MarketRuntime.runRestock(
				MarketStateStore.get(server), server.overworld().getGameTime()
			);
			if (logScheduled || report.restockedProducts() > 0) {
				SurvivalMarketMod.LOGGER.info(
					"Market restock: scheduled={}, due={}, restocked={}, addedItems={}",
					report.scheduled(), report.dueProducts(), report.restockedProducts(), report.addedItems()
				);
			}
		} catch (Exception exception) {
			SurvivalMarketMod.LOGGER.error("Market restock skipped safely; no coins were issued", exception);
		}
	}
}
