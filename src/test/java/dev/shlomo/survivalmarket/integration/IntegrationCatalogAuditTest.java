package dev.shlomo.survivalmarket.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.shlomo.survivalmarket.product.ProductCatalog;
import dev.shlomo.survivalmarket.product.ProductConfigLoader;
import dev.shlomo.survivalmarket.product.ProductDefinition;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class IntegrationCatalogAuditTest {
	private ProductCatalog catalog;

	@BeforeEach
	void loadCatalog() throws Exception {
		this.catalog = ProductConfigLoader.readResource(
			"data/survivalmarket/market/integration-products.json"
		);
	}

	@Test
	void vanillaAndAllThreeIntegrationsExposeExactly125RegisteredProducts() {
		IntegrationCatalogReport report = IntegrationCatalogAudit.audit(
			this.catalog, mod -> Set.of("minecraft", "ganyssurface", "farmersdelight", "twilightforest").contains(mod),
			item -> true
		);

		assertEquals(125, report.availableProducts());
		assertEquals(0, report.hiddenProducts());
		assertEquals(Map.of("minecraft", 28, "ganyssurface", 4, "farmersdelight", 71, "twilightforest", 22),
			report.availableByMod());
		assertTrue(report.missingItems().isEmpty());
	}

	@Test
	void missingModsHideProductsWithoutConsultingItemRegistry() {
		IntegrationCatalogReport report = IntegrationCatalogAudit.audit(
			this.catalog, mod -> false, item -> {
				throw new AssertionError("Hidden products must not require registered items");
			}
		);

		assertEquals(0, report.availableProducts());
		assertEquals(125, report.hiddenProducts());
		assertTrue(report.availableByMod().isEmpty());
		assertTrue(report.missingItems().isEmpty());
	}

	@Test
	void surfaceOnlyExposesFourAndHidesTheOther121() {
		IntegrationCatalogReport report = IntegrationCatalogAudit.audit(
			this.catalog, "ganyssurface"::equals, item -> true
		);

		assertEquals(4, report.availableProducts());
		assertEquals(121, report.hiddenProducts());
		assertEquals(Map.of("ganyssurface", 4), report.availableByMod());
	}

	@Test
	void farmersDelightWholePumpkinPieUsesItsVanillaRecipeOutput() {
		ProductDefinition pie = this.catalog.find("farmersdelight_pumpkin_pie").orElseThrow();

		assertEquals("farmersdelight", pie.sourceMod());
		assertEquals("minecraft:pumpkin_pie", pie.itemId().toString());
		assertEquals("南瓜派", pie.displayName());
	}

	@Test
	void loadedModWithMissingItemIsReportedExplicitly() {
		IntegrationCatalogReport report = IntegrationCatalogAudit.audit(
			this.catalog, mod -> true,
			item -> !item.toString().equals("ganyssurface:tea_leaves")
		);

		assertEquals(124, report.availableProducts());
		assertEquals(0, report.hiddenProducts());
		assertEquals(List.of("ganyssurface:tea_leaves"), report.missingItems());
		assertEquals(3, report.availableByMod().get("ganyssurface"));
	}
}
