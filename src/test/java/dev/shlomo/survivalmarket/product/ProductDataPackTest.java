package dev.shlomo.survivalmarket.product;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.shlomo.survivalmarket.stall.StallType;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

final class ProductDataPackTest {
	private static final Path EXPANSION = Path.of(
		"datapacks", "survival-market-expansion", "data", "survivalmarket", "market", "products", "expansion.json"
	);

	@Test
	void realExpansionMergesTo553ProductsWithoutChangingBase() throws Exception {
		ProductCatalog base = base();
		ProductCatalog merged = merge(base, expansion().toString());
		assertEquals(125, base.size());
		assertEquals(553, merged.size());
		assertTrue(merged.existingWorldStartEmpty());
		assertTrue(merged.find("expansion_minecraft_charcoal").isPresent());
		Map<StallType, Long> added = expansionProducts(merged).stream()
			.collect(Collectors.groupingBy(ProductDefinition::stallType, Collectors.counting()));
		assertEquals(74, added.get(StallType.MINER));
		assertEquals(330, added.get(StallType.QUARRY));
		assertEquals(20, added.get(StallType.PASTURE));
		assertEquals(4, added.get(StallType.DIAMOND_CRAFTER));
	}

	@Test
	void expansionPricesFollowRarityAndStockTier() throws Exception {
		ProductCatalog merged = merge(base(), expansion().toString());
		var prices = new dev.shlomo.survivalmarket.price.PriceService();
		ProductDefinition charcoal = merged.find("expansion_minecraft_charcoal").orElseThrow();
		assertEquals(3, prices.buyPrice(charcoal, charcoal.initialStock()).orElseThrow());
		assertEquals(1, prices.sellPrice(charcoal, 0).orElseThrow());
		ProductDefinition diamond = merged.find("expansion_minecraft_diamond").orElseThrow();
		assertEquals(8, prices.buyPrice(diamond, 64).orElseThrow());
		assertEquals(9, prices.buyPrice(diamond, 32).orElseThrow());
		assertEquals(4, prices.sellPrice(diamond, 0).orElseThrow());
	}

	@Test
	void redstoneDyedAndDecorativeFamiliesAreCompleteAndNavigable() throws Exception {
		ProductCatalog merged = merge(base(), expansion().toString());
		for (String color : java.util.List.of(
			"white", "light_gray", "gray", "black", "brown", "red", "orange", "yellow",
			"lime", "green", "cyan", "light_blue", "blue", "purple", "magenta", "pink"
		)) {
			for (String suffix : java.util.List.of(
				"wool", "carpet", "terracotta", "glazed_terracotta",
				"concrete", "concrete_powder", "stained_glass", "stained_glass_pane"
			)) {
				assertTrue(merged.find("expansion_minecraft_" + color + "_" + suffix).isPresent());
			}
		}
		for (String item : java.util.List.of(
			"observer", "repeater", "comparator", "hopper", "crafter",
			"stone_brick_stairs", "smooth_quartz_slab", "prismarine_bricks", "oxidized_cut_copper"
		)) {
			assertTrue(merged.find("expansion_minecraft_" + item).isPresent(), item);
		}
		for (StallType stall : StallType.values()) {
			assertTrue(merged.visibleCategories(merged.forStall(stall)).size()
				<= dev.shlomo.survivalmarket.gui.GuiLayout.CATEGORY_SLOTS.size());
		}
	}

	@Test
	void duplicateProductIdRejectsWholeMerge() throws Exception {
		JsonObject extension = expansion();
		extension.getAsJsonArray("products").get(0).getAsJsonObject().addProperty(
			"productId", base().all().getFirst().productId()
		);
		ProductCatalog base = base();
		assertThrows(IllegalArgumentException.class, () -> merge(base, extension.toString()));
		assertEquals(125, base.size());
	}

	@Test
	void duplicateItemIdRejectsWholeMerge() throws Exception {
		JsonObject extension = expansion();
		extension.getAsJsonArray("products").get(0).getAsJsonObject().addProperty(
			"itemId", base().all().getFirst().itemId().toString()
		);
		assertThrows(IllegalArgumentException.class, () -> merge(base(), extension.toString()));
	}

	@Test
	void unknownCategoryRejectsWholeMerge() throws Exception {
		JsonObject extension = expansion();
		extension.getAsJsonArray("products").get(0).getAsJsonObject().addProperty("guiCategory", "MISSING");
		assertThrows(IllegalArgumentException.class, () -> merge(base(), extension.toString()));
	}

	@Test
	void malformedJsonRejectsWholeMerge() throws Exception {
		assertThrows(RuntimeException.class, () -> merge(base(), "{\"products\":["));
	}

	@Test
	void nonPositiveSpreadRejectsWholeMerge() throws Exception {
		JsonObject extension = expansion();
		JsonObject product = extension.getAsJsonArray("products").get(0).getAsJsonObject();
		product.getAsJsonArray("buyPriceTiers").get(0).getAsJsonObject().addProperty("price", 1);
		assertThrows(IllegalArgumentException.class, () -> merge(base(), extension.toString()));
	}

	@Test
	void buyableExtensionMustCoverHalfStackAtStartupAndRestock() throws Exception {
		JsonObject extension = expansion();
		extension.getAsJsonArray("products").get(0).getAsJsonObject().addProperty("initialStock", 0);
		String invalidInitial = extension.toString();
		assertThrows(IllegalArgumentException.class, () -> merge(base(), invalidInitial));
		extension = expansion();
		extension.getAsJsonArray("products").get(0).getAsJsonObject()
			.getAsJsonObject("restock").addProperty("amount", 1);
		String invalidRestock = extension.toString();
		assertThrows(IllegalArgumentException.class, () -> merge(base(), invalidRestock));
	}

	private static ProductCatalog base() throws Exception {
		return ProductConfigLoader.readResource("data/survivalmarket/market/integration-products.json");
	}

	private static ProductCatalog merge(ProductCatalog base, String json) {
		return ProductConfigLoader.merge(base, new StringReader(json));
	}

	private static JsonObject expansion() throws Exception {
		return JsonParser.parseReader(Files.newBufferedReader(EXPANSION, StandardCharsets.UTF_8)).getAsJsonObject();
	}

	private static java.util.List<ProductDefinition> expansionProducts(ProductCatalog catalog) {
		return catalog.all().stream().filter(product -> product.productId().startsWith("expansion_")).toList();
	}
}
