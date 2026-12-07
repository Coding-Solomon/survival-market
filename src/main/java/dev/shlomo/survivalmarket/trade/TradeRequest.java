package dev.shlomo.survivalmarket.trade;

import dev.shlomo.survivalmarket.stall.StallType;
import java.util.Objects;

public record TradeRequest(
	StallType stallType,
	String productId,
	TradeDirection direction,
	int requestedAmount,
	long expectedRevision
) {
	public TradeRequest {
		Objects.requireNonNull(stallType, "stallType");
		Objects.requireNonNull(direction, "direction");
		if (productId == null || productId.isBlank() || expectedRevision < 0) {
			throw new IllegalArgumentException("Invalid trade request");
		}
	}
}
