package dev.shlomo.survivalmarket.product;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.shlomo.survivalmarket.price.PriceService;
import dev.shlomo.survivalmarket.stall.StallType;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

final class ProductConfigLoaderTest {
	@Test
	void bundledCatalogContains125ProductsAndFiveSpecializedCategories() throws Exception {
		ProductCatalog catalog = load();
		List<ProductDefinition> products = allProducts(catalog);
		assertEquals(125, catalog.size());
		assertTrue(catalog.existingWorldStartEmpty());
		Map<String, Long> counts = products.stream()
			.collect(Collectors.groupingBy(ProductDefinition::sourceMod, Collectors.counting()));
		assertEquals(28, counts.get("minecraft"));
		assertEquals(4, counts.get("ganyssurface"));
		assertEquals(71, counts.get("farmersdelight"));
		assertEquals(22, counts.get("twilightforest"));
		Map<StallType, Long> stallCounts = products.stream()
			.collect(Collectors.groupingBy(ProductDefinition::stallType, Collectors.counting()));
		assertEquals(84, stallCounts.get(StallType.PASTURE));
		assertEquals(12, stallCounts.get(StallType.LOGGER));
		assertEquals(14, stallCounts.get(StallType.MINER));
		assertEquals(10, stallCounts.get(StallType.QUARRY));
		assertEquals(5, stallCounts.get(StallType.DIAMOND_CRAFTER));
		assertTrue(products.stream()
			.filter(product -> product.sourceMod().equals("twilightforest") && !product.progressionMaterial())
			.allMatch(product -> product.requiredAdvancement() == null));
		ProductDefinition tea = catalog.find("ganyssurface_tea_leaves").orElseThrow();
		PriceService prices = new PriceService();
		assertEquals(2, prices.buyPrice(tea, tea.initialStock()).orElseThrow());
		assertEquals(1, prices.sellPrice(tea, tea.initialStock()).orElseThrow());
		ProductDefinition coal = catalog.find("minecraft_coal").orElseThrow();
		assertEquals(4, prices.buyPrice(coal, coal.initialStock()).orElseThrow());
		assertEquals(2, prices.sellPrice(coal, 0).orElseThrow());
		ProductDefinition iron = catalog.find("minecraft_iron_ingot").orElseThrow();
		assertEquals(8, prices.buyPrice(iron, iron.initialStock()).orElseThrow());
		assertEquals(7, prices.sellPrice(iron, 0).orElseThrow());
		List<ProductDefinition> loggerProducts = products.stream()
			.filter(product -> product.stallType() == StallType.LOGGER).toList();
		assertEquals(12, loggerProducts.size());
		for (ProductDefinition logger : loggerProducts) {
			assertEquals(64, logger.tradeUnit());
			assertEquals(64, logger.initialStock());
			assertEquals(2, prices.buyPrice(logger, 64).orElseThrow());
			assertEquals(1, prices.sellPrice(logger, 64).orElseThrow());
			assertTrue(prices.buyPrice(logger, 63).isEmpty());
			assertEquals(6, logger.restock().interval());
			assertEquals(12, logger.restock().maximumInterval());
			assertEquals(64, logger.restock().amount());
		}
		assertEquals(
			List.of("GENERAL", "FARM", "COOKED", "MEALS", "DESSERT_DRINK", "BOSS_BUYBACK"),
			catalog.visibleCategories(products).stream().map(GuiCategory::id).toList()
		);
	}

	@Test
	void availabilityPredicateHidesMissingModsAndItems() throws Exception {
		ProductCatalog catalog = load();
		assertEquals(4, catalog.visibleFor(StallType.PASTURE, product -> product.sourceMod().equals("ganyssurface")).size());
		assertEquals(0, catalog.visibleFor(StallType.PASTURE, product -> false).size());
		long farmerProducts = Arrays.stream(StallType.values())
			.mapToLong(stall -> catalog.visibleFor(stall, product -> product.sourceMod().equals("farmersdelight")).size())
			.sum();
		assertEquals(71, farmerProducts);
	}

	@Test
	void pricesAndTradeDirectionsMatchEveryStockBoundary() throws Exception {
		ProductCatalog catalog = load();
		PriceService prices = new PriceService();
		for (ProductDefinition product : allProducts(catalog)) {
			if (product.cookedOrMeal()) {
				assertFalse(product.allowPlayerSell());
				assertTrue(product.allowPlayerBuy());
			}
			if (product.progressionMaterial()) {
				assertFalse(product.allowPlayerBuy());
				assertTrue(product.allowPlayerSell());
				assertTrue(prices.buyPrice(product, 0).isEmpty());
				assertTrue(prices.sellPrice(product, 0).isPresent());
			}
			if (product.stallType() != StallType.DIAMOND_CRAFTER && product.stallType() != StallType.LOGGER) {
				assertEquals(32, product.priceUnit());
				assertTrue(product.buyPriceTiers().stream().allMatch(tier -> tier.price() > 0));
				assertTrue(product.sellPriceTiers().stream().allMatch(tier -> tier.price() > 0));
				if (product.allowPlayerBuy()) {
					assertTrue(product.initialStock() >= 32, product.productId() + " initial stock below half stack");
				}
				if (product.restock().enabled()) {
					assertTrue(product.restock().amount() >= 32, product.productId() + " restock below half stack");
					long cap = product.restock().policy().equals("BASIC") ? 60 : 180;
					assertTrue(product.restock().interval() <= cap, product.productId() + " restock interval too long");
				}
			}
			for (int stock = 0; stock <= product.maximumStock(); stock++) {
				assertEquals(product.allowPlayerBuy() && stock >= product.tradeUnit(), prices.buyPrice(product, stock).isPresent());
				assertEquals(
					product.allowPlayerSell() && product.stopBuyingStock() - stock >= product.tradeUnit(),
					prices.sellPrice(product, stock).isPresent()
				);
			}
		}
	}

	@Test
	void duplicateProductIdFailsValidationInsteadOfOverwriting() throws Exception {
		JsonObject json = resourceJson();
		var products = json.getAsJsonArray("products");
		products.get(1).getAsJsonObject().addProperty(
			"productId",
			products.get(0).getAsJsonObject().get("productId").getAsString()
		);
		assertThrows(IllegalArgumentException.class, () -> ProductConfigLoader.read(new StringReader(json.toString())));
	}

	private static ProductCatalog load() throws Exception {
		return ProductConfigLoader.readResource("data/survivalmarket/market/integration-products.json");
	}

	private static List<ProductDefinition> allProducts(ProductCatalog catalog) {
		return Arrays.stream(StallType.values())
			.flatMap(stall -> catalog.visibleFor(stall, product -> true).stream())
			.toList();
	}

	private static JsonObject resourceJson() {
		var stream = ProductConfigLoaderTest.class.getClassLoader()
			.getResourceAsStream("data/survivalmarket/market/integration-products.json");
		return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
	}
}
