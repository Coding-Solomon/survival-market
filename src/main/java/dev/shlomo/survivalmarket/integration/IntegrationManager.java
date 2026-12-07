package dev.shlomo.survivalmarket.integration;

import dev.shlomo.survivalmarket.SurvivalMarketMod;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;

public final class IntegrationManager {
	private static final List<String> SUPPORTED_MODS = List.of(
		"ganyssurface",
		"farmersdelight",
		"twilightforest"
	);

	private IntegrationManager() {
	}

	public static void initialize() {
		List<String> activeMods = SUPPORTED_MODS.stream()
			.filter(IntegrationManager::isLoaded)
			.toList();
		SurvivalMarketMod.LOGGER.info("Optional integrations detected: {}", activeMods);
	}

	public static boolean isLoaded(String modId) {
		return FabricLoader.getInstance().isModLoaded(modId);
	}
}
