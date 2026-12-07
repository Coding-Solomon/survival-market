package dev.shlomo.survivalmarket;

import dev.shlomo.survivalmarket.integration.IntegrationManager;
import dev.shlomo.survivalmarket.registry.ModBlocks;
import dev.shlomo.survivalmarket.product.MarketProductReloadListener;
import dev.shlomo.survivalmarket.registry.ModEvents;
import dev.shlomo.survivalmarket.registry.ModItems;
import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class SurvivalMarketMod implements ModInitializer {
	public static final String MOD_ID = "survivalmarket";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		ModItems.initialize();
		ModBlocks.initialize();
		MarketRuntime.initialize();
		MarketProductReloadListener.initialize();
		IntegrationManager.initialize();
		ModEvents.initialize();
		LOGGER.info("Survival Market initialized; trading, trade journal and timed restocking enabled");
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
