package dev.shlomo.survivalmarket.product;

import dev.shlomo.survivalmarket.price.PriceTier;
import dev.shlomo.survivalmarket.stall.StallType;
import java.util.List;
import java.util.Objects;
import net.minecraft.resources.Identifier;

public record ProductDefinition(
	String productId,
	String sourceMod,
	Identifier itemId,
	String displayName,
	StallType stallType,
	String productType,
	String guiCategory,
	int guiOrder,
	Identifier requiredAdvancement,
	int initialStock,
	int minimumStock,
	int maximumStock,
	boolean allowPlayerBuy,
	boolean allowPlayerSell,
	int stopBuyingStock,
	List<PriceTier> buyPriceTiers,
	List<PriceTier> sellPriceTiers,
	RestockDefinition restock
) {
	public ProductDefinition {
		if (productId == null || productId.isBlank() || displayName == null || displayName.isBlank()) {
			throw new IllegalArgumentException("Product ID and display name are required");
		}
		Objects.requireNonNull(sourceMod, "sourceMod");
		Objects.requireNonNull(itemId, "itemId");
		Objects.requireNonNull(stallType, "stallType");
		Objects.requireNonNull(productType, "productType");
		Objects.requireNonNull(guiCategory, "guiCategory");
		if (initialStock < 0 || minimumStock < 0 || maximumStock < initialStock
			|| maximumStock < minimumStock || stopBuyingStock < 0 || stopBuyingStock > maximumStock) {
			throw new IllegalArgumentException("Invalid stock bounds for " + productId);
		}
		buyPriceTiers = List.copyOf(buyPriceTiers);
		sellPriceTiers = List.copyOf(sellPriceTiers);
		Objects.requireNonNull(restock, "restock");
		for (PriceTier tier : buyPriceTiers) {
			if (tier.maximumStock() > maximumStock) {
				throw new IllegalArgumentException("Buy tier exceeds stock limit for " + productId);
			}
		}
		for (PriceTier tier : sellPriceTiers) {
			if (tier.maximumStock() > maximumStock) {
				throw new IllegalArgumentException("Sell tier exceeds stock limit for " + productId);
			}
		}
	}

	public boolean cookedOrMeal() {
		return switch (this.productType) {
			case "COOKED_FOOD", "PREPARED_MEAL", "DESSERT_OR_FEAST", "PREPARED_DRINK" -> true;
			default -> false;
		};
	}

	public int tradeUnit() {
		if (this.stallType == StallType.DIAMOND_CRAFTER) {
			return 1;
		}
		return this.stallType == StallType.LOGGER ? 64 : 32;
	}

	public int priceUnit() {
		if (this.stallType == StallType.DIAMOND_CRAFTER) {
			return 1;
		}
		return this.stallType == StallType.LOGGER ? 64 : 32;
	}

	public boolean progressionMaterial() {
		return this.productType.equals("PROGRESSION_MATERIAL");
	}
}
