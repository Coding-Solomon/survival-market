package dev.shlomo.survivalmarket.stall;

import dev.shlomo.survivalmarket.storage.MarketState;
import java.util.Objects;
import java.util.Optional;

/** The only write path for stall inventory; block lookups never initialize principal. */
public final class StallRepository {
	private final MarketState marketState;

	public StallRepository(MarketState marketState) {
		this.marketState = Objects.requireNonNull(marketState, "marketState");
	}

	public Optional<StallState> find(String stallId) {
		return this.marketState.stalls().values().stream()
			.filter(state -> state.stallId().equals(stallId))
			.findFirst();
	}

	public StallState require(StallType type) {
		return this.marketState.stall(type)
			.orElseThrow(() -> new IllegalStateException("Stall has not been initialized: " + type));
	}

	public StallState setStock(StallType type, long expectedRevision, String productId, long amount) {
		return this.marketState.setStallStock(type, expectedRevision, productId, amount);
	}
}
