package dev.shlomo.survivalmarket.integrationprobe;

import dev.shlomo.survivalmarket.MarketRuntime;
import dev.shlomo.survivalmarket.SurvivalMarketMod;
import net.fabricmc.api.DedicatedServerModInitializer;

/** Runs in the server entrypoint phase, after every main mod initializer. Never shipped in the main JAR. */
public final class IntegrationProbeMod implements DedicatedServerModInitializer {
	@Override
	public void onInitializeServer() {
		MarketRuntime.verifyIntegrationCatalog();
		SurvivalMarketMod.LOGGER.info("Integration probe completed after integration dependencies");
	}
}
