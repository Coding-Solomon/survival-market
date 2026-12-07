package dev.shlomo.survivalmarket.trade;

import java.util.UUID;

public record TradeResult(UUID transactionId, TradeQuote quote) {
	public boolean success() {
		return this.transactionId != null && this.quote.executable();
	}

	public static TradeResult failure(TradeQuote quote) {
		return new TradeResult(null, quote);
	}
}
