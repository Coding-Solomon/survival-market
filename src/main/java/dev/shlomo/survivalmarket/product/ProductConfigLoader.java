package dev.shlomo.survivalmarket.product;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.shlomo.survivalmarket.price.PriceTier;
import dev.shlomo.survivalmarket.stall.StallType;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.resources.Identifier;

public final class ProductConfigLoader {
	private ProductConfigLoader() {
	}

	public static ProductCatalog readResource(String resource) throws IOException {
		InputStream stream = ProductConfigLoader.class.getClassLoader().getResourceAsStream(resource);
		if (stream == null) {
			throw new IOException("Missing product resource: " + resource);
		}
		try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
			return read(reader);
		}
	}

	public static ProductCatalog read(Reader reader) {
		CatalogParts parts = parseRoot(JsonParser.parseReader(reader).getAsJsonObject(), null);
		ProductCatalog catalog = new ProductCatalog(parts.existingWorldStartEmpty(), parts.categories(), parts.products());
		validate(catalog, parts.products());
		return catalog;
	}

	public static ProductCatalog merge(ProductCatalog base, Reader reader) {
		JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
		if (root.has("existingWorldStartEmpty")
			&& root.get("existingWorldStartEmpty").getAsBoolean() != base.existingWorldStartEmpty()) {
			throw new IllegalArgumentException("Extension cannot change existingWorldStartEmpty");
		}
		CatalogParts extension = parseRoot(root, base);
		List<GuiCategory> categories = new java.util.ArrayList<>(base.allCategories());
		categories.addAll(extension.categories());
		List<ProductDefinition> products = new java.util.ArrayList<>(base.all());
		products.addAll(extension.products());
		ProductCatalog merged = new ProductCatalog(base.existingWorldStartEmpty(), categories, products);
		validate(merged, products);
		return merged;
	}

	private static CatalogParts parseRoot(JsonObject root, ProductCatalog base) {
		boolean existingWorldStartEmpty = base != null ? base.existingWorldStartEmpty()
			: root.get("existingWorldStartEmpty").getAsBoolean();
		List<GuiCategory> categories = root.has("guiCategories")
			? root.getAsJsonArray("guiCategories").asList().stream()
			.map(JsonElement::getAsJsonObject)
			.map(json -> new GuiCategory(
				json.get("id").getAsString(),
				json.get("title").getAsString(),
				json.get("order").getAsInt(),
				nullableString(json, "requiredMod")
			))
			.collect(java.util.stream.Collectors.toCollection(java.util.ArrayList::new))
			: new java.util.ArrayList<>();
		List<ProductDefinition> products = root.has("products")
			? root.getAsJsonArray("products").asList().stream()
			.map(JsonElement::getAsJsonObject)
			.map(ProductConfigLoader::product)
			.toList()
			: List.of();
		if (products.stream().anyMatch(product -> product.guiCategory().equals("GENERAL"))
			&& categories.stream().noneMatch(category -> category.id().equals("GENERAL"))
			&& (base == null || base.category("GENERAL") == null)) {
			categories.add(new GuiCategory("GENERAL", "通用商品", 0, null));
		}
		return new CatalogParts(existingWorldStartEmpty, List.copyOf(categories), products);
	}

	private record CatalogParts(
		boolean existingWorldStartEmpty,
		List<GuiCategory> categories,
		List<ProductDefinition> products
	) {
	}

	private static ProductDefinition product(JsonObject json) {
		String advancement = nullableString(json, "requiredAdvancement");
		JsonObject restock = json.getAsJsonObject("restock");
		return new ProductDefinition(
			json.get("productId").getAsString(),
			json.get("sourceMod").getAsString(),
			Identifier.parse(json.get("itemId").getAsString()),
			json.get("displayName").getAsString(),
			StallType.valueOf(json.get("stallType").getAsString()),
			json.get("productType").getAsString(),
			json.get("guiCategory").getAsString(),
			json.get("guiOrder").getAsInt(),
			advancement == null ? null : Identifier.parse(advancement),
			json.get("initialStock").getAsInt(),
			json.get("minimumStock").getAsInt(),
			json.get("maximumStock").getAsInt(),
			json.get("allowPlayerBuy").getAsBoolean(),
			json.get("allowPlayerSell").getAsBoolean(),
			json.get("stopBuyingStock").getAsInt(),
			tiers(json.getAsJsonArray("buyPriceTiers")),
			tiers(json.getAsJsonArray("sellPriceTiers")),
			new RestockDefinition(
				restock.get("policy").getAsString(),
				restock.get("interval").getAsLong(),
				restock.has("maximumInterval")
					? restock.get("maximumInterval").getAsLong() : restock.get("interval").getAsLong(),
				restock.get("amount").getAsLong()
			)
		);
	}

	private static List<PriceTier> tiers(JsonArray json) {
		return json.asList().stream().map(JsonElement::getAsJsonObject).map(tier -> new PriceTier(
			tier.get("minimumStock").getAsInt(),
			tier.get("maximumStock").getAsInt(),
			tier.get("price").getAsInt()
		)).toList();
	}

	private static String nullableString(JsonObject json, String name) {
		return !json.has(name) || json.get(name).isJsonNull() ? null : json.get(name).getAsString();
	}

	private static void validate(ProductCatalog catalog, List<ProductDefinition> products) {
		Set<String> itemIds = new HashSet<>();
		Set<String> guiPositions = new HashSet<>();
		for (ProductDefinition product : products) {
			if (Set.of("ganysnether", "ganysend").contains(product.sourceMod())) {
				throw new IllegalArgumentException("Excluded integration in product catalog: " + product.sourceMod());
			}
			if (!itemIds.add(product.itemId().toString())) {
				throw new IllegalArgumentException("Duplicate item ID: " + product.itemId());
			}
			if (!guiPositions.add(product.stallType() + ":" + product.guiCategory() + ":" + product.guiOrder())) {
				throw new IllegalArgumentException("Duplicate GUI position: " + product.productId());
			}
			if (product.cookedOrMeal()
				&& (!product.allowPlayerBuy() || product.allowPlayerSell() || !product.sellPriceTiers().isEmpty())) {
				throw new IllegalArgumentException("Cooked food and meals must be sell-to-player only: " + product.productId());
			}
			if (product.progressionMaterial()
				&& (product.allowPlayerBuy() || !product.allowPlayerSell() || !product.buyPriceTiers().isEmpty()
				|| !product.restock().policy().equals("NONE"))) {
				throw new IllegalArgumentException("Boss materials must be buyback-only: " + product.productId());
			}
			if (product.allowPlayerBuy() && product.initialStock() < product.tradeUnit()) {
			throw new IllegalArgumentException("Initial stock must cover one trading unit: " + product.productId());
		}
		if (product.restock().enabled() && product.restock().amount() < product.tradeUnit()) {
			throw new IllegalArgumentException("Restock amount must cover one trading unit: " + product.productId());
		}
		validatePrices(product);
		}
	}

	private static void validatePrices(ProductDefinition product) {
		for (int stock = 0; stock <= product.maximumStock(); stock++) {
			long currentStock = stock;
			List<PriceTier> buy = product.buyPriceTiers().stream().filter(tier -> tier.contains(currentStock)).toList();
			List<PriceTier> sell = product.sellPriceTiers().stream().filter(tier -> tier.contains(currentStock)).toList();
			int expectedBuy = product.allowPlayerBuy() && stock >= product.tradeUnit() ? 1 : 0;
			int expectedSell = product.allowPlayerSell()
				&& product.stopBuyingStock() - stock >= product.tradeUnit() ? 1 : 0;
			if ((expectedBuy == 1 && buy.size() != 1) || (expectedSell == 1 && sell.size() != 1)
				|| buy.size() > 1 || sell.size() > 1) {
				throw new IllegalArgumentException("Missing or overlapping price tier for " + product.productId() + " at " + stock);
			}
			if (!buy.isEmpty() && !sell.isEmpty() && buy.getFirst().price() <= sell.getFirst().price()) {
				throw new IllegalArgumentException("Buy/sell spread must be positive: " + product.productId());
			}
		}
	}
}
