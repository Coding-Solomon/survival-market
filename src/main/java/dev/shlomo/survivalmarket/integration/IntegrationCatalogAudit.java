package dev.shlomo.survivalmarket.integration;

import dev.shlomo.survivalmarket.product.ProductCatalog;
import dev.shlomo.survivalmarket.product.ProductDefinition;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;
import net.minecraft.resources.Identifier;

/** Audits the real mod-presence and item-presence rules without requiring a player or world. */
public final class IntegrationCatalogAudit {
	private IntegrationCatalogAudit() {
	}

	public static IntegrationCatalogReport audit(
		ProductCatalog catalog,
		Predicate<String> modLoaded,
		Predicate<Identifier> itemRegistered
	) {
		Objects.requireNonNull(catalog, "catalog");
		Objects.requireNonNull(modLoaded, "modLoaded");
		Objects.requireNonNull(itemRegistered, "itemRegistered");
		int available = 0;
		int hidden = 0;
		Map<String, Integer> byMod = new HashMap<>();
		List<String> missing = new ArrayList<>();
		for (ProductDefinition product : catalog.all()) {
			if (!modLoaded.test(product.sourceMod())) {
				hidden++;
			} else if (!itemRegistered.test(product.itemId())) {
				missing.add(product.itemId().toString());
			} else {
				available++;
				byMod.merge(product.sourceMod(), 1, Math::addExact);
			}
		}
		return new IntegrationCatalogReport(available, hidden, byMod, missing);
	}
}
