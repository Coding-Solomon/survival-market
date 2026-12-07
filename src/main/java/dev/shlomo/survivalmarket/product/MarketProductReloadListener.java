package dev.shlomo.survivalmarket.product;

import dev.shlomo.survivalmarket.MarketRuntime;
import dev.shlomo.survivalmarket.SurvivalMarketMod;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;

/** Loads optional world data-pack products atomically after every data-pack reload. */
public final class MarketProductReloadListener implements SimpleSynchronousResourceReloadListener {
	private MarketProductReloadListener() {
	}

	public static void initialize() {
		ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(new MarketProductReloadListener());
	}

	@Override
	public Identifier getFabricId() {
		return SurvivalMarketMod.id("market_products");
	}

	@Override
	public void onResourceManagerReload(ResourceManager manager) {
		MarketRuntime.reloadDataPackCatalog(manager);
	}
}
