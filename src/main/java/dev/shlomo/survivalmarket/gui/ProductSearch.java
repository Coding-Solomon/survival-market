package dev.shlomo.survivalmarket.gui;

import dev.shlomo.survivalmarket.product.ProductDefinition;
import java.util.List;
import java.util.Locale;

/** Case-insensitive search across localized names and stable registry identifiers. */
public final class ProductSearch {
	private ProductSearch() {
	}

	public static String normalize(String query) {
		return query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
	}

	public static List<ProductDefinition> filter(List<ProductDefinition> products, String query) {
		String normalized = normalize(query);
		if (normalized.isEmpty()) {
			return List.of();
		}
		return products.stream().filter(product -> matches(product, normalized)).toList();
	}

	private static boolean matches(ProductDefinition product, String query) {
		return normalize(product.displayName()).contains(query)
			|| normalize(product.productId()).contains(query)
			|| normalize(product.itemId().toString()).contains(query);
	}
}
