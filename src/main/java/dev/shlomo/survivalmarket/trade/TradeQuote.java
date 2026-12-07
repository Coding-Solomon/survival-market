package dev.shlomo.survivalmarket.trade;

public record TradeQuote(
	int requestedAmount,
	int executableAmount,
	long totalPrice,
	long stockBefore,
	long stockAfter,
	long principalBefore,
	long principalAfter,
	long expectedRevision,
	TradeFailure failure
) {
	public TradeQuote {
		java.util.Objects.requireNonNull(failure, "failure");
		if (requestedAmount < 0 || executableAmount < 0 || executableAmount > requestedAmount
			|| totalPrice < 0 || stockBefore < 0 || stockAfter < 0 || principalBefore < 0
			|| principalAfter < 0 || expectedRevision < 0) {
			throw new IllegalArgumentException("Invalid trade quote");
		}
	}

	public boolean executable() {
		return this.failure == TradeFailure.NONE && this.executableAmount > 0;
	}
}
