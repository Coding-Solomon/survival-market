package dev.shlomo.survivalmarket;

import dev.shlomo.survivalmarket.coin.CoinAuditService;
import dev.shlomo.survivalmarket.coin.CoinSafetyGuard;
import dev.shlomo.survivalmarket.coin.CoinService;
import dev.shlomo.survivalmarket.gui.GuiCatalogService;
import dev.shlomo.survivalmarket.integration.IntegrationCatalogAudit;
import dev.shlomo.survivalmarket.integration.IntegrationCatalogReport;
import dev.shlomo.survivalmarket.integration.IntegrationManager;
import dev.shlomo.survivalmarket.product.ProductCatalog;
import dev.shlomo.survivalmarket.product.ProductConfigLoader;
import dev.shlomo.survivalmarket.product.ProductDefinition;
import dev.shlomo.survivalmarket.restock.RestockReport;
import dev.shlomo.survivalmarket.restock.RestockService;
import dev.shlomo.survivalmarket.stall.StallType;
import dev.shlomo.survivalmarket.storage.MarketState;
import dev.shlomo.survivalmarket.trade.ItemService;
import dev.shlomo.survivalmarket.trade.TradeService;
import java.io.IOException;
import java.io.Reader;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.Item;

public final class MarketRuntime {
	private static final CoinSafetyGuard SAFETY_GUARD = new CoinSafetyGuard();
	private static final CoinAuditService AUDIT = new CoinAuditService(SAFETY_GUARD);
	private static ProductCatalog bundledCatalog;
	private static volatile GuiCatalogService catalogService;
	private static CoinService coinService;

	private MarketRuntime() {
	}

	public static void initialize() {
		try {
			ProductCatalog catalog = ProductConfigLoader.readResource(
				"data/survivalmarket/market/integration-products.json"
			);
			bundledCatalog = catalog;
			catalogService = new GuiCatalogService(catalog);
			coinService = CoinService.survivalMarketCoins();
			SurvivalMarketMod.LOGGER.info("Loaded {} optional integration products", catalog.size());
		} catch (IOException | RuntimeException exception) {
			throw new IllegalStateException("Cannot initialize the validated market product catalog", exception);
		}
	}

	public static GuiCatalogService catalog() {
		if (catalogService == null) {
			throw new IllegalStateException("Market runtime has not been initialized");
		}
		return catalogService;
	}

	public static synchronized void reloadDataPackCatalog(ResourceManager manager) {
		if (bundledCatalog == null) {
			throw new IllegalStateException("Market runtime has not been initialized");
		}
		try {
			ProductCatalog merged = bundledCatalog;
			var resources = manager.listResources(
				"market/products",
				id -> id.getNamespace().equals(SurvivalMarketMod.MOD_ID) && id.getPath().endsWith(".json")
			).entrySet().stream()
				.sorted(Map.Entry.comparingByKey())
				.toList();
			for (var entry : resources) {
				Resource resource = entry.getValue();
				try (Reader reader = resource.openAsReader()) {
					merged = ProductConfigLoader.merge(merged, reader);
				} catch (IOException | RuntimeException exception) {
					throw new IllegalArgumentException(
						"Invalid product catalog " + entry.getKey() + " in pack " + resource.sourcePackId(), exception
					);
				}
			}
			catalogService = new GuiCatalogService(merged);
			SurvivalMarketMod.LOGGER.info(
				"Applied market data-pack catalog: {} products from {} extension file(s); active catalog={}",
				merged.size() - bundledCatalog.size(), resources.size(), merged.size()
			);
		} catch (RuntimeException exception) {
			SurvivalMarketMod.LOGGER.error(
				"Market data-pack catalog rejected; keeping the previous complete catalog with {} products",
				catalog().catalog().size(), exception
			);
		}
	}

	public static void closeOpenMenus(MinecraftServer server) {
		for (var player : server.getPlayerList().getPlayers()) {
			if (player.containerMenu instanceof dev.shlomo.survivalmarket.gui.MarketMenu) {
				player.closeContainer();
			}
		}
	}

	public static IntegrationCatalogReport verifyIntegrationCatalog() {
		IntegrationCatalogReport report = IntegrationCatalogAudit.audit(
			catalog().catalog(), IntegrationManager::isLoaded,
			itemId -> BuiltInRegistries.ITEM.getOptional(itemId).isPresent()
		);
		SurvivalMarketMod.LOGGER.info(
			"Integration registry audit: available={}, hidden={}, missing={}, byMod={}",
			report.availableProducts(), report.hiddenProducts(), report.missingItems(), report.availableByMod()
		);
		if (!report.missingItems().isEmpty()) {
			SurvivalMarketMod.LOGGER.error(
				"Loaded integrations have missing items; affected products remain hidden: {}",
				report.missingItems()
			);
		}
		return report;
	}

	public static Map<String, Long> initialStocks(StallType type, boolean existingWorld) {
		ProductCatalog catalog = catalog().catalog();
		if (existingWorld && catalog.existingWorldStartEmpty()) {
			return Map.of();
		}
		Map<String, Long> stocks = new HashMap<>();
		for (ProductDefinition product : catalog.forStall(type)) {
			if (product.initialStock() > 0) {
				stocks.put(product.productId(), (long) product.initialStock());
			}
		}
		return Map.copyOf(stocks);
	}

	public static RestockReport runRestock(MarketState state, long gameTime) {
		return new RestockService(catalog().catalog()).run(state, gameTime);
	}

	public static TradeService tradeService(MarketState state, ProductDefinition product, Item item) {
		if (coinService == null) {
			throw new IllegalStateException("Market runtime has not been initialized");
		}
		return new TradeService(state, product, coinService, new ItemService(item), AUDIT);
	}
}
