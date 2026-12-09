package dev.shlomo.survivalmarket.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.shlomo.survivalmarket.product.ProductCatalog;
import dev.shlomo.survivalmarket.product.ProductConfigLoader;
import java.util.List;
import org.junit.jupiter.api.Test;

final class ProductSearchTest {
	@Test
	void searchesChineseNamesProductIdsAndItemIdsWithoutCaseSensitivity() throws Exception {
		ProductCatalog catalog = ProductConfigLoader.readResource(
			"data/survivalmarket/market/integration-products.json"
		);
		for (String query : List.of("茶叶", "ganyssurface_tea_leaves", "GANYSSURFACE:TEA_LEAVES")) {
			var matches = ProductSearch.filter(catalog.all(), query);
			assertEquals(1, matches.size(), query);
			assertEquals("ganyssurface_tea_leaves", matches.getFirst().productId());
		}
	}

	@Test
	void blankAndUnknownQueriesReturnNoResults() throws Exception {
		ProductCatalog catalog = ProductConfigLoader.readResource(
			"data/survivalmarket/market/integration-products.json"
		);
		assertTrue(ProductSearch.filter(catalog.all(), "").isEmpty());
		assertTrue(ProductSearch.filter(catalog.all(), "  ").isEmpty());
		assertTrue(ProductSearch.filter(catalog.all(), null).isEmpty());
		assertTrue(ProductSearch.filter(catalog.all(), "绝对不存在的商品").isEmpty());
		assertEquals("", ProductSearch.normalize(null));
		assertEquals("minecraft:observer", ProductSearch.normalize("  MINECRAFT:OBSERVER  "));
	}
}
