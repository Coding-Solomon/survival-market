package dev.shlomo.survivalmarket.integration;

import java.util.List;
import java.util.Map;

public record IntegrationCatalogReport(
	int availableProducts,
	int hiddenProducts,
	Map<String, Integer> availableByMod,
	List<String> missingItems
) {
	public IntegrationCatalogReport {
		if (availableProducts < 0 || hiddenProducts < 0) {
			throw new IllegalArgumentException("Invalid integration catalog report");
		}
		availableByMod = Map.copyOf(availableByMod);
		missingItems = List.copyOf(missingItems);
	}
}
