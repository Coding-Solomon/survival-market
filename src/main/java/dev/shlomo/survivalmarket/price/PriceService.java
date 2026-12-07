package dev.shlomo.survivalmarket.price;

import dev.shlomo.survivalmarket.product.ProductDefinition;
import java.util.OptionalInt;

/** Read-only quote lookup. No inventory, principal or ledger dependency. */
public final class PriceService {
	public OptionalInt buyPrice(ProductDefinition product, long stock) {
		if (!product.allowPlayerBuy() || stock < product.tradeUnit()) {
			return OptionalInt.empty();
		}
		return priceAt(product, product.buyPriceTiers(), stock);
	}

	public OptionalInt sellPrice(ProductDefinition product, long stock) {
		if (!product.allowPlayerSell() || product.stopBuyingStock() - stock < product.tradeUnit()) {
			return OptionalInt.empty();
		}
		return priceAt(product, product.sellPriceTiers(), stock);
	}

	private static OptionalInt priceAt(ProductDefinition product, java.util.List<PriceTier> tiers, long stock) {
		OptionalInt result = OptionalInt.empty();
		for (PriceTier tier : tiers) {
			if (tier.contains(stock)) {
				if (result.isPresent()) {
					throw new IllegalStateException("Overlapping price tiers for " + product.productId());
				}
				result = OptionalInt.of(tier.price());
			}
		}
		return result;
	}
}
