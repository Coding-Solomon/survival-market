package dev.shlomo.survivalmarket.product;

import dev.shlomo.survivalmarket.stall.StallType;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

public final class ProductCatalog {
	private final boolean existingWorldStartEmpty;
	private final Map<String, GuiCategory> categories;
	private final Map<String, ProductDefinition> products;
	private final List<ProductDefinition> orderedProducts;

	public ProductCatalog(boolean existingWorldStartEmpty, List<GuiCategory> categories, List<ProductDefinition> products) {
		this.existingWorldStartEmpty = existingWorldStartEmpty;
		Map<String, GuiCategory> categoryMap = new HashMap<>();
		for (GuiCategory category : categories) {
			if (categoryMap.putIfAbsent(category.id(), category) != null) {
				throw new IllegalArgumentException("Duplicate GUI category: " + category.id());
			}
		}
		this.categories = Map.copyOf(categoryMap);
		Map<String, ProductDefinition> productMap = new HashMap<>();
		for (ProductDefinition product : products) {
			if (!categoryMap.containsKey(product.guiCategory())) {
				throw new IllegalArgumentException("Unknown GUI category: " + product.guiCategory());
			}
			if (productMap.putIfAbsent(product.productId(), product) != null) {
				throw new IllegalArgumentException("Duplicate product ID: " + product.productId());
			}
		}
		this.products = Map.copyOf(productMap);
		this.orderedProducts = productMap.values().stream()
			.sorted(Comparator.comparingInt(ProductDefinition::guiOrder).thenComparing(ProductDefinition::productId))
			.toList();
	}

	public boolean existingWorldStartEmpty() {
		return this.existingWorldStartEmpty;
	}

	public Optional<ProductDefinition> find(String productId) {
		return Optional.ofNullable(this.products.get(productId));
	}

	public GuiCategory category(String id) {
		return this.categories.get(id);
	}

	public List<GuiCategory> allCategories() {
		return this.categories.values().stream()
			.sorted(Comparator.comparingInt(GuiCategory::order).thenComparing(GuiCategory::id))
			.toList();
	}

	public List<ProductDefinition> all() {
		return this.orderedProducts;
	}

	public List<ProductDefinition> forStall(StallType stall) {
		return this.orderedProducts.stream().filter(product -> product.stallType() == stall).toList();
	}

	public List<ProductDefinition> visibleFor(
		StallType stall,
		Predicate<ProductDefinition> availability
	) {
		return this.orderedProducts.stream()
			.filter(product -> product.stallType() == stall)
			.filter(availability)
			.toList();
	}

	public List<GuiCategory> visibleCategories(List<ProductDefinition> visibleProducts) {
		return visibleProducts.stream()
			.map(ProductDefinition::guiCategory)
			.distinct()
			.map(this.categories::get)
			.sorted(Comparator.comparingInt(GuiCategory::order).thenComparing(GuiCategory::id))
			.toList();
	}

	public List<ProductDefinition> inCategory(List<ProductDefinition> visibleProducts, String categoryId) {
		return visibleProducts.stream().filter(product -> product.guiCategory().equals(categoryId)).toList();
	}

	public int size() {
		return this.products.size();
	}
}
