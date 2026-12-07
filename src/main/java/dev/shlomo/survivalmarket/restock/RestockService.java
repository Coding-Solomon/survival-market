package dev.shlomo.survivalmarket.restock;

import dev.shlomo.survivalmarket.product.ProductCatalog;
import dev.shlomo.survivalmarket.product.ProductDefinition;
import dev.shlomo.survivalmarket.stall.StallState;
import dev.shlomo.survivalmarket.storage.MarketState;
import java.util.Objects;
import java.util.Random;
import java.util.random.RandomGenerator;

/** Time-based product-only restocking. No coin service or ledger mutation is available here. */
public final class RestockService {
	private final ProductCatalog catalog;
	private final RandomGenerator random;

	public RestockService(ProductCatalog catalog) {
		this(catalog, new Random());
	}

	RestockService(ProductCatalog catalog, RandomGenerator random) {
		this.catalog = Objects.requireNonNull(catalog, "catalog");
		this.random = Objects.requireNonNull(random, "random");
	}

	public RestockReport run(MarketState state, long gameTime) {
		Objects.requireNonNull(state, "state");
		if (gameTime < 0) {
			throw new IllegalArgumentException("Game time must not be negative");
		}
		synchronized (state) {
			int scheduled = 0;
			int due = 0;
			int restocked = 0;
			long added = 0;
			for (ProductDefinition product : this.catalog.all()) {
				if (!product.restock().enabled() || state.stall(product.stallType()).isEmpty()) {
					continue;
				}
				RestockState current = state.restock(product.productId()).orElse(null);
				if (current == null) {
					state.scheduleRestock(RestockState.schedule(
						product.productId(), product.stallType(),
						Math.addExact(gameTime, nextInterval(product))
					));
					scheduled++;
					continue;
				}
				long maximumInterval = product.restock().maximumIntervalTicks();
				if (current.nextRestockGameTime() - gameTime > maximumInterval) {
					state.shortenRestockSchedule(
						new RestockState(product.productId(), product.stallType(), gameTime,
							Math.addExact(gameTime, nextInterval(product))),
						current.nextRestockGameTime()
					);
					scheduled++;
					continue;
				}
				if (gameTime < current.nextRestockGameTime()) {
					continue;
				}
				due++;
				long interval = product.restock().intervalTicks();
				long elapsedPeriods;
				long nextGameTime;
				if (interval == product.restock().maximumIntervalTicks()) {
					elapsedPeriods = (gameTime - current.nextRestockGameTime()) / interval + 1;
					nextGameTime = Math.addExact(
						current.nextRestockGameTime(), Math.multiplyExact(elapsedPeriods, interval)
					);
				} else {
					// Random intervals cannot be predicted for multi-period catch-up; settle one random refresh.
					elapsedPeriods = 1;
					nextGameTime = Math.addExact(gameTime, nextInterval(product));
				}
				StallState stall = state.stall(product.stallType()).orElseThrow();
				long stock = stall.stock(product.productId());
				long target = targetStock(product);
				long missing = Math.max(0, target - stock);
				long available = saturatedMultiply(
						Math.max(product.restock().amount(), product.tradeUnit()), elapsedPeriods
					);
				long newStock = stock + Math.min(missing, available);
				state.applyRestock(
					new RestockState(product.productId(), product.stallType(), gameTime, nextGameTime),
					current.nextRestockGameTime(), stock, newStock
				);
				if (newStock > stock) {
					restocked++;
					added = Math.addExact(added, newStock - stock);
				}
			}
			return new RestockReport(scheduled, due, restocked, added);
		}
	}

	private long nextInterval(ProductDefinition product) {
		long minimum = product.restock().intervalTicks();
		long maximum = product.restock().maximumIntervalTicks();
		return minimum == maximum ? minimum : minimum + this.random.nextLong(maximum - minimum + 1);
	}

	private static long targetStock(ProductDefinition product) {
		long configuredTarget = switch (product.restock().policy()) {
			case "BASIC" -> product.minimumStock();
			case "RARE_REFRESH" -> product.initialStock();
			default -> throw new IllegalArgumentException("Unsupported restock policy: " + product.restock().policy());
		};
		return product.allowPlayerBuy() ? Math.max(configuredTarget, product.tradeUnit()) : configuredTarget;
	}

	private static long saturatedMultiply(long left, long right) {
		if (left != 0 && right > Long.MAX_VALUE / left) {
			return Long.MAX_VALUE;
		}
		return left * right;
	}
}
