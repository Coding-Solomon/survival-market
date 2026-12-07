package dev.shlomo.survivalmarket.storage;

import dev.shlomo.survivalmarket.SurvivalMarketMod;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedDataType;

public final class MarketStateStore {
	private static final SavedDataType<MarketState> TYPE = new SavedDataType<>(
		SurvivalMarketMod.id("market_state"),
		MarketState::new,
		MarketState.CODEC,
		null
	);

	private MarketStateStore() {
	}

	public static MarketState get(MinecraftServer server) {
		return server.getDataStorage().computeIfAbsent(TYPE);
	}
}
